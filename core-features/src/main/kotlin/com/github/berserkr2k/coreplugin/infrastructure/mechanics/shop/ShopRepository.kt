package com.github.berserkr2k.coreplugin.infrastructure.mechanics.shop

import com.github.berserkr2k.coreplugin.api.core.database.DatabaseService
import java.math.BigDecimal
import java.util.UUID
import java.util.concurrent.CompletableFuture

/**
 * Isolates all SQL operations for the Shop / Dynamic Market feature.
 *
 * Tables owned:
 * - [market_transactions]       — buy/sell audit log and volume source.
 * - [shop_pending_deliveries]   — offline item delivery queue.
 * - [core_users]                — read-only user ID lookup.
 *
 * Thread contract:
 * - All methods return [CompletableFuture] resolved on the database thread-pool.
 * - Callers are responsible for rescheduling to main/region threads when touching Bukkit API.
 *
 * Bukkit-free by design — no org.bukkit imports allowed in this class.
 */
class ShopRepository(private val databaseService: DatabaseService) {

    // -------------------------------------------------------------------------
    // Market volume
    // -------------------------------------------------------------------------

    /**
     * Loads aggregate buy/sell volumes for all items within the active history window
     * ([threshold] is an epoch-millis cutoff — rows older than this are excluded).
     *
     * @return List of triples: (itemId, transactionType, totalQuantity).
     */
    fun findMarketVolumes(threshold: Long): CompletableFuture<List<Triple<String, String, Int>>> {
        val query = "SELECT item_id, transaction_type, SUM(quantity) FROM market_transactions " +
            "WHERE timestamp >= ? GROUP BY item_id, transaction_type"
        val db = databaseService.getDatabase("shop")
        return db.query(
            query,
            { rs -> Triple(rs.getString(1), rs.getString(2), rs.getInt(3)) },
            threshold
        )
    }

    // -------------------------------------------------------------------------
    // Transaction recording
    // -------------------------------------------------------------------------

    /**
     * Records a completed buy/sell transaction for [playerUuid].
     *
     * Performs a user-ID lookup and an INSERT into [market_transactions] in a single
     * atomic transaction. Does not mutate any in-memory caches — that is the caller's
     * responsibility.
     *
     * @return [CompletableFuture] resolving to true on success.
     */
    fun recordTransaction(
        playerUuid: UUID,
        shopId: String,
        itemId: String,
        type: String,
        quantity: Int,
        totalPrice: BigDecimal,
        transactionId: UUID
    ): CompletableFuture<Boolean> {
        val db = databaseService.getDatabase("shop")
        return db.executeTransaction { conn ->
            var userId = -1
            conn.prepareStatement("SELECT id FROM core_users WHERE uuid = ?").use { ps ->
                ps.setString(1, playerUuid.toString())
                ps.executeQuery().use { rs ->
                    if (rs.next()) userId = rs.getInt(1)
                }
            }

            if (userId != -1) {
                val sql = "INSERT INTO market_transactions (user_id, shop_id, item_id, transaction_type, " +
                    "quantity, total_price, timestamp, transaction_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?)"
                conn.prepareStatement(sql).use { ps ->
                    ps.setInt(1, userId)
                    ps.setString(2, shopId)
                    ps.setString(3, itemId)
                    ps.setString(4, type.uppercase())
                    ps.setInt(5, quantity)
                    ps.setBigDecimal(6, totalPrice)
                    ps.setLong(7, System.currentTimeMillis())
                    ps.setString(8, transactionId.toString())
                    ps.executeUpdate()
                }
            }
        }.thenApply { true }
            .exceptionally { false }
    }

    // -------------------------------------------------------------------------
    // Transaction history
    // -------------------------------------------------------------------------

    /**
     * Returns the full transaction history for [uuid], most-recent first.
     */
    fun findTransactionHistory(uuid: UUID): CompletableFuture<List<MarketTransactionRecord>> {
        val sql = """
            SELECT t.shop_id, t.item_id, t.transaction_type, t.quantity, t.total_price, t.timestamp
            FROM market_transactions t
            JOIN core_users u ON t.user_id = u.id
            WHERE u.uuid = ?
            ORDER BY t.timestamp DESC
        """.trimIndent()
        val db = databaseService.getDatabase("shop")
        return db.query(
            sql,
            { rs ->
                MarketTransactionRecord(
                    shopId    = rs.getString(1),
                    itemId    = rs.getString(2),
                    type      = rs.getString(3),
                    quantity  = rs.getInt(4),
                    totalPrice = rs.getBigDecimal(5),
                    timestamp = rs.getLong(6)
                )
            },
            uuid.toString()
        )
    }

    // -------------------------------------------------------------------------
    // Daily player volumes
    // -------------------------------------------------------------------------

    /**
     * Returns all transactions for [playerUuid] within the last 24 h.
     * Used to reconstruct the [dailyTradeVolumeCache] on player login.
     *
     * @return List of triples: (itemId, transactionType, (quantity, timestamp)).
     */
    fun findPlayerDailyVolumes(playerUuid: UUID, sinceMillis: Long): CompletableFuture<List<Triple<String, String, Pair<Int, Long>>>> {
        val sql = """
            SELECT t.item_id, t.transaction_type, t.quantity, t.timestamp
            FROM market_transactions t
            JOIN core_users u ON t.user_id = u.id
            WHERE u.uuid = ? AND t.timestamp >= ?
        """.trimIndent()
        val db = databaseService.getDatabase("shop")
        return db.query(
            sql,
            { rs -> Triple(rs.getString(1), rs.getString(2), Pair(rs.getInt(3), rs.getLong(4))) },
            playerUuid.toString(),
            sinceMillis
        )
    }

    // -------------------------------------------------------------------------
    // Maintenance
    // -------------------------------------------------------------------------

    /**
     * Deletes [market_transactions] rows older than [beforeMillis] (epoch ms).
     *
     * @return Number of rows deleted.
     */
    fun purgeOldTransactions(beforeMillis: Long): CompletableFuture<Int> {
        val db = databaseService.getDatabase("shop")
        return db.executeUpdate("DELETE FROM market_transactions WHERE timestamp < ?", beforeMillis)
    }

    // -------------------------------------------------------------------------
    // Pending deliveries
    // -------------------------------------------------------------------------

    /**
     * Persists an item delivery for an offline player.
     * ON CONFLICT(transaction_id) DO NOTHING makes this idempotent.
     */
    fun savePendingDelivery(
        playerUuid: UUID,
        itemDataBase64: String,
        quantity: Int,
        transactionId: UUID
    ): CompletableFuture<Int> {
        val sql = "INSERT INTO shop_pending_deliveries (player_uuid, item_data, quantity, status, transaction_id) " +
            "VALUES (?, ?, ?, 'PENDING', ?) ON CONFLICT(transaction_id) DO NOTHING"
        val db = databaseService.getDatabase("shop")
        return db.executeUpdate(sql, playerUuid.toString(), itemDataBase64, quantity, transactionId.toString())
    }

    /**
     * Atomically marks all PENDING deliveries for [playerUuid] as CLAIMING.
     *
     * @return Number of rows updated (0 = nothing pending, >0 = items to deliver).
     */
    fun claimPendingDeliveries(playerUuid: UUID): CompletableFuture<Int> {
        val sql = "UPDATE shop_pending_deliveries SET status = 'CLAIMING' " +
            "WHERE player_uuid = ? AND status = 'PENDING'"
        val db = databaseService.getDatabase("shop")
        return db.executeUpdate(sql, playerUuid.toString())
    }

    /**
     * Reads all rows currently in CLAIMING state for [playerUuid].
     *
     * @return List of triples: (rowId, itemDataBase64, quantity).
     */
    fun findClaimingDeliveries(playerUuid: UUID): CompletableFuture<List<Triple<Int, String, Int>>> {
        val sql = "SELECT id, item_data, quantity FROM shop_pending_deliveries " +
            "WHERE player_uuid = ? AND status = 'CLAIMING'"
        val db = databaseService.getDatabase("shop")
        return db.query(
            sql,
            { rs -> Triple(rs.getInt(1), rs.getString(2), rs.getInt(3)) },
            playerUuid.toString()
        )
    }

    /**
     * Deletes all CLAIMING rows for [playerUuid] after successful delivery.
     */
    fun deleteClaimedDeliveries(playerUuid: UUID): CompletableFuture<Int> {
        val db = databaseService.getDatabase("shop")
        return db.executeUpdate(
            "DELETE FROM shop_pending_deliveries WHERE player_uuid = ? AND status = 'CLAIMING'",
            playerUuid.toString()
        )
    }

    /**
     * Reverts all rows stuck in CLAIMING back to PENDING (called on startup to recover
     * from a previous crash or unclean shutdown).
     */
    fun recoverStuckDeliveries(): CompletableFuture<Int> {
        val db = databaseService.getDatabase("shop")
        return db.executeUpdate(
            "UPDATE shop_pending_deliveries SET status = 'PENDING' WHERE status = 'CLAIMING'"
        )
    }

    /**
     * Reverts CLAIMING deliveries for a specific [playerUuid] back to PENDING
     * (called when the player disconnects before delivery completes).
     */
    fun revertClaimingDeliveries(playerUuid: UUID): CompletableFuture<Int> {
        val db = databaseService.getDatabase("shop")
        return db.executeUpdate(
            "UPDATE shop_pending_deliveries SET status = 'PENDING' WHERE player_uuid = ? AND status = 'CLAIMING'",
            playerUuid.toString()
        )
    }
}
