package com.github.berserkr2k.coreplugin.infrastructure.economy

import com.github.berserkr2k.coreplugin.api.core.database.DatabaseService
import java.math.BigDecimal
import java.sql.Connection
import java.util.UUID
import java.util.concurrent.CompletableFuture

/**
 * Isolates all SQL operations for the economy feature.
 *
 * Responsibilities:
 * - Read/write player balances ([core_economies]).
 * - Write transaction audit log ([economy_transactions]).
 * - Offline user lookup ([core_users]).
 * - Inactive-record purge.
 *
 * Thread contract:
 * - Every method returns a [CompletableFuture] that resolves on the database thread-pool.
 * - Callers must never call [java.util.concurrent.CompletableFuture.join] on the main/region thread.
 *
 * Bukkit-free by design — no org.bukkit imports allowed in this class.
 */
class EconomyRepository(private val databaseService: DatabaseService) {

    // -------------------------------------------------------------------------
    // Balance reads
    // -------------------------------------------------------------------------

    /**
     * Reads the current balance for [uuid] / [currencyId] directly from the database.
     * Returns null when the row does not exist yet (first-time user, use initialBalance instead).
     */
    fun findBalance(uuid: UUID, currencyId: String): CompletableFuture<BigDecimal?> {
        val sql = """
            SELECT e.balance FROM core_economies e
            JOIN core_users u ON e.user_id = u.id
            WHERE u.uuid = ? AND e.currency_id = ?
        """.trimIndent()
        val db = databaseService.getDatabase("economy")
        return db.querySingle(
            sql,
            { rs -> rs.getBigDecimal("balance") },
            uuid.toString(),
            currencyId.lowercase()
        )
    }

    // -------------------------------------------------------------------------
    // Balance writes (offline player path)
    // -------------------------------------------------------------------------

    /**
     * Applies a delta [amount] (positive = credit, negative = debit) to the stored balance
     * for an offline player in a single atomic transaction.
     *
     * Business rule validation (floor/ceiling) must be performed by the caller before
     * invoking this method. This repository method only persists the values it receives.
     *
     * @param uuid        Player UUID.
     * @param currencyId  Currency identifier (lowercased internally).
     * @param initialBal  Balance before the operation, for the audit log.
     * @param finalBal    Balance after the operation, persisted to [core_economies].
     * @param amount      Absolute amount of the operation, written to [economy_transactions].
     * @param type        Transaction type label (e.g. "API_DEPOSIT", "P2P").
     * @param senderUuid  Nullable sender UUID for P2P transactions.
     *
     * @return [CompletableFuture] resolving to true on success, completing exceptionally on failure.
     */
    fun upsertBalance(
        uuid: UUID,
        currencyId: String,
        initialBal: BigDecimal,
        finalBal: BigDecimal,
        amount: BigDecimal,
        type: String,
        senderUuid: UUID? = null
    ): CompletableFuture<Boolean> {
        val resultFuture = CompletableFuture<Boolean>()
        val db = databaseService.getDatabase("economy")

        db.executeTransaction { conn ->
            val userId = requireUserId(conn, uuid)
            if (userId == -1) {
                resultFuture.complete(false)
                return@executeTransaction
            }

            val upsertSql = "INSERT INTO core_economies (user_id, currency_id, balance) " +
                "VALUES (?, ?, ?) ON CONFLICT(user_id, currency_id) DO UPDATE SET balance = excluded.balance"
            conn.prepareStatement(upsertSql).use { stmt ->
                stmt.setInt(1, userId)
                stmt.setString(2, currencyId.lowercase())
                stmt.setBigDecimal(3, finalBal)
                stmt.executeUpdate()
            }

            writeTransactionLog(conn, senderUuid, uuid, currencyId, amount.abs(), type, initialBal, finalBal)
            resultFuture.complete(true)
        }.exceptionally { e ->
            resultFuture.complete(false)
            null
        }

        return resultFuture
    }

    /**
     * Transfers [amount] between [senderUuid] and [receiverUuid] in a single atomic transaction.
     * Called when at least one participant is offline (the all-online path is handled in-memory
     * by [EconomyService]).
     *
     * @return [CompletableFuture] resolving to true on success.
     */
    fun transferP2P(
        senderUuid: UUID,
        receiverUuid: UUID,
        currencyId: String,
        amount: BigDecimal,
        newSenderBal: BigDecimal,
        newReceiverBal: BigDecimal,
        senderInitial: BigDecimal
    ): CompletableFuture<Boolean> {
        val resultFuture = CompletableFuture<Boolean>()
        val db = databaseService.getDatabase("economy")

        db.executeTransaction { conn ->
            var senderId = -1
            var receiverId = -1

            conn.prepareStatement("SELECT id, uuid FROM core_users WHERE uuid IN (?, ?)").use { stmt ->
                stmt.setString(1, senderUuid.toString())
                stmt.setString(2, receiverUuid.toString())
                stmt.executeQuery().use { rs ->
                    while (rs.next()) {
                        val rUuid = rs.getString("uuid")
                        val rId = rs.getInt("id")
                        if (rUuid == senderUuid.toString()) senderId = rId
                        else if (rUuid == receiverUuid.toString()) receiverId = rId
                    }
                }
            }

            if (senderId == -1 || receiverId == -1) {
                throw IllegalStateException("El emisor o receptor no están registrados en el sistema.")
            }

            val upsertSql = "INSERT INTO core_economies (user_id, currency_id, balance) " +
                "VALUES (?, ?, ?) ON CONFLICT(user_id, currency_id) DO UPDATE SET balance = excluded.balance"
            conn.prepareStatement(upsertSql).use { stmt ->
                stmt.setInt(1, senderId)
                stmt.setString(2, currencyId.lowercase())
                stmt.setBigDecimal(3, newSenderBal)
                stmt.addBatch()

                stmt.setInt(1, receiverId)
                stmt.setString(2, currencyId.lowercase())
                stmt.setBigDecimal(3, newReceiverBal)
                stmt.addBatch()

                stmt.executeBatch()
            }

            writeTransactionLog(conn, senderUuid, receiverUuid, currencyId, amount, "P2P", senderInitial, newSenderBal)
            resultFuture.complete(true)
        }.exceptionally { e ->
            resultFuture.complete(false)
            null
        }

        return resultFuture
    }

    // -------------------------------------------------------------------------
    // Audit log (online player path — fire-and-forget)
    // -------------------------------------------------------------------------

    /**
     * Writes a single row to [economy_transactions] without opening a new transaction.
     * Used for the online-player path where balance mutations happen in-memory and only
     * the audit record needs to reach the database.
     */
    fun insertTransactionLog(
        senderUuid: UUID?,
        receiverUuid: UUID,
        currencyId: String,
        amount: BigDecimal,
        type: String,
        initialBalance: BigDecimal,
        finalBalance: BigDecimal
    ): CompletableFuture<Int> {
        val db = databaseService.getDatabase("economy")
        return db.executeUpdate(
            "INSERT INTO economy_transactions (sender_uuid, receiver_uuid, currency_id, amount, transaction_type, initial_balance, final_balance, timestamp) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
            senderUuid?.toString() ?: "System",
            receiverUuid.toString(),
            currencyId,
            amount.abs(),
            type,
            initialBalance,
            finalBalance,
            System.currentTimeMillis()
        )
    }

    // -------------------------------------------------------------------------
    // Offline two-balance read (P2P when at least one player is offline)
    // -------------------------------------------------------------------------

    /**
     * Reads stored balances for two users in a single query.
     * Returns a pair of (senderBalance, receiverBalance). Falls back to [initialBalance] for
     * any user whose row does not yet exist.
     */
    fun findTwoBalances(
        senderId: Int,
        receiverId: Int,
        currencyId: String,
        initialBalance: BigDecimal,
        isPostgreSQL: Boolean
    ): CompletableFuture<Pair<BigDecimal, BigDecimal>> {
        val db = databaseService.getDatabase("economy")
        val resultFuture = CompletableFuture<Pair<BigDecimal, BigDecimal>>()

        db.executeTransaction { conn ->
            var senderBal = initialBalance
            var receiverBal = initialBalance

            val forUpdate = if (isPostgreSQL) " FOR UPDATE" else ""
            val selectSql = "SELECT user_id, balance FROM core_economies WHERE user_id IN (?, ?) AND currency_id = ?$forUpdate"
            conn.prepareStatement(selectSql).use { stmt ->
                stmt.setInt(1, senderId)
                stmt.setInt(2, receiverId)
                stmt.setString(3, currencyId.lowercase())
                stmt.executeQuery().use { rs ->
                    while (rs.next()) {
                        val uid = rs.getInt("user_id")
                        val bal = rs.getBigDecimal("balance")
                        if (uid == senderId) senderBal = bal
                        else if (uid == receiverId) receiverBal = bal
                    }
                }
            }
            resultFuture.complete(Pair(senderBal, receiverBal))
        }.exceptionally { e ->
            resultFuture.completeExceptionally(e)
            null
        }

        return resultFuture
    }

    // -------------------------------------------------------------------------
    // Maintenance
    // -------------------------------------------------------------------------

    /**
     * Purges [core_users] rows that have not logged in since [thresholdMillis].
     * Cascade deletes remove related economy, cooldown, and trail rows automatically.
     *
     * @return Number of rows deleted.
     */
    fun purgeInactiveRecords(thresholdMillis: Long): CompletableFuture<Int> {
        val db = databaseService.getDatabase("economy")
        return db.executeUpdate(
            "DELETE FROM core_users WHERE last_login < ?",
            java.sql.Timestamp(thresholdMillis)
        )
    }

    // -------------------------------------------------------------------------
    // Internal helpers
    // -------------------------------------------------------------------------

    /**
     * Looks up the internal integer PK for [uuid] within an already-open [conn].
     * Returns -1 if the user is not registered.
     */
    private fun requireUserId(conn: Connection, uuid: UUID): Int {
        var userId = -1
        conn.prepareStatement("SELECT id FROM core_users WHERE uuid = ?").use { stmt ->
            stmt.setString(1, uuid.toString())
            stmt.executeQuery().use { rs ->
                if (rs.next()) userId = rs.getInt("id")
            }
        }
        return userId
    }

    /**
     * Writes a row to [economy_transactions] within an already-open [conn].
     * Used for both offline balance mutations and P2P transfers.
     */
    private fun writeTransactionLog(
        conn: Connection,
        sender: UUID?,
        receiver: UUID,
        currencyId: String,
        amount: BigDecimal,
        type: String,
        initial: BigDecimal,
        final: BigDecimal
    ) {
        conn.prepareStatement("""
            INSERT INTO economy_transactions (sender_uuid, receiver_uuid, currency_id, amount, transaction_type, initial_balance, final_balance, timestamp)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
        """.trimIndent()).use { ps ->
            if (sender != null) ps.setString(1, sender.toString()) else ps.setNull(1, java.sql.Types.VARCHAR)
            ps.setString(2, receiver.toString())
            ps.setString(3, currencyId)
            ps.setBigDecimal(4, amount)
            ps.setString(5, type)
            ps.setBigDecimal(6, initial)
            ps.setBigDecimal(7, final)
            ps.setLong(8, System.currentTimeMillis())
            ps.executeUpdate()
        }
    }

    // -------------------------------------------------------------------------
    // Transactional profile load / flush (called inside an existing transaction)
    // -------------------------------------------------------------------------

    /**
     * Reads all currency balances for [userId] from [core_economies] within an already-open
     * transaction [conn]. Used by [EconomyProfileLoader] during the profile-load phase.
     *
     * @return Map of lowercase currencyId → balance (may be empty for new players).
     */
    fun loadBalancesInTransaction(userId: Int, conn: Connection): Map<String, BigDecimal> {
        val balances = mutableMapOf<String, BigDecimal>()
        conn.prepareStatement(
            "SELECT currency_id, balance FROM core_economies WHERE user_id = ?"
        ).use { stmt ->
            stmt.setInt(1, userId)
            stmt.executeQuery().use { rs ->
                while (rs.next()) {
                    balances[rs.getString("currency_id").lowercase()] = rs.getBigDecimal("balance")
                }
            }
        }
        return balances
    }

    /**
     * Upserts all balances in [balances] for [userId] into [core_economies] within an
     * already-open transaction [conn]. Used by [EconomyProfileLoader] during the flush phase.
     *
     * Does nothing when [balances] is empty.
     */
    fun flushBalancesInTransaction(userId: Int, balances: Map<String, BigDecimal>, conn: Connection) {
        if (balances.isEmpty()) return
        val sql = """
            INSERT INTO core_economies (user_id, currency_id, balance)
            VALUES (?, ?, ?)
            ON CONFLICT(user_id, currency_id) DO UPDATE SET balance = excluded.balance
        """.trimIndent()
        conn.prepareStatement(sql).use { stmt ->
            for ((currencyId, balance) in balances) {
                stmt.setInt(1, userId)
                stmt.setString(2, currencyId)
                stmt.setBigDecimal(3, balance)
                stmt.addBatch()
            }
            stmt.executeBatch()
        }
    }
}
