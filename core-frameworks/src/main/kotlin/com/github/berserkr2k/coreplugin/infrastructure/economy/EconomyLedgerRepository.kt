package com.github.berserkr2k.coreplugin.infrastructure.economy

import com.github.berserkr2k.coreplugin.api.core.database.DatabaseService
import java.math.BigDecimal
import java.sql.Connection
import java.sql.Timestamp
import java.sql.Types
import java.util.UUID
import java.util.concurrent.CompletableFuture

/**
 * Handles multi-account P2P transfers, transaction audit logging, and maintenance purges.
 * Named *Repository to comply with ArchUnit JDBC guardrails. Bukkit-free by design.
 */
internal class EconomyLedgerRepository(private val databaseService: DatabaseService) {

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
            val (senderId, receiverId) = findUserIds(conn, senderUuid, receiverUuid)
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
        }.exceptionally { _ ->
            resultFuture.complete(false)
            null
        }

        return resultFuture
    }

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

    fun purgeInactiveRecords(thresholdMillis: Long): CompletableFuture<Int> {
        val db = databaseService.getDatabase("economy")
        return db.executeUpdate(
            "DELETE FROM core_users WHERE last_login < ?",
            Timestamp(thresholdMillis)
        )
    }

    internal fun writeTransactionLog(
        conn: Connection,
        sender: UUID?,
        receiver: UUID,
        currencyId: String,
        amount: BigDecimal,
        type: String,
        initial: BigDecimal,
        final: BigDecimal
    ) {
        conn.prepareStatement(
            """
            INSERT INTO economy_transactions (sender_uuid, receiver_uuid, currency_id, amount, transaction_type, initial_balance, final_balance, timestamp)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent()
        ).use { ps ->
            if (sender != null) ps.setString(1, sender.toString()) else ps.setNull(1, Types.VARCHAR)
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

    private fun findUserIds(conn: Connection, senderUuid: UUID, receiverUuid: UUID): Pair<Int, Int> {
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
        return Pair(senderId, receiverId)
    }
}
