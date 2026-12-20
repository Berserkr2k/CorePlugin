package com.github.berserkr2k.coreplugin.infrastructure.economy

import com.github.berserkr2k.coreplugin.api.core.database.DatabaseService
import java.math.BigDecimal
import java.sql.Connection
import java.util.UUID
import java.util.concurrent.CompletableFuture

/**
 * Isolates all SQL operations for the economy feature.
 *
 * Delegates multi-account transfers, audit logging, and maintenance purges to
 * [EconomyLedgerRepository]. Bukkit-free by design — no org.bukkit imports allowed.
 */
class EconomyRepository(private val databaseService: DatabaseService) {

    private val ledgerRepository = EconomyLedgerRepository(databaseService)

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

    /**
     * Persists [finalBal] for an offline player and records the audit entry in one transaction.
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

            ledgerRepository.writeTransactionLog(conn, senderUuid, uuid, currencyId, amount.abs(), type, initialBal, finalBal)
            resultFuture.complete(true)
        }.exceptionally { _ ->
            resultFuture.complete(false)
            null
        }

        return resultFuture
    }

    fun transferP2P(
        senderUuid: UUID,
        receiverUuid: UUID,
        currencyId: String,
        amount: BigDecimal,
        newSenderBal: BigDecimal,
        newReceiverBal: BigDecimal,
        senderInitial: BigDecimal
    ): CompletableFuture<Boolean> = ledgerRepository.transferP2P(
        senderUuid, receiverUuid, currencyId, amount, newSenderBal, newReceiverBal, senderInitial
    )

    fun insertTransactionLog(
        senderUuid: UUID?,
        receiverUuid: UUID,
        currencyId: String,
        amount: BigDecimal,
        type: String,
        initialBalance: BigDecimal,
        finalBalance: BigDecimal
    ): CompletableFuture<Int> = ledgerRepository.insertTransactionLog(
        senderUuid, receiverUuid, currencyId, amount, type, initialBalance, finalBalance
    )

    fun findTwoBalances(
        senderId: Int,
        receiverId: Int,
        currencyId: String,
        initialBalance: BigDecimal,
        isPostgreSQL: Boolean
    ): CompletableFuture<Pair<BigDecimal, BigDecimal>> = ledgerRepository.findTwoBalances(
        senderId, receiverId, currencyId, initialBalance, isPostgreSQL
    )

    fun purgeInactiveRecords(thresholdMillis: Long): CompletableFuture<Int> =
        ledgerRepository.purgeInactiveRecords(thresholdMillis)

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
     * Reads all currency balances for [userId] from [core_economies] within an already-open transaction [conn].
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
     * Upserts all balances in [balances] for [userId] into [core_economies] within an already-open transaction [conn].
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
