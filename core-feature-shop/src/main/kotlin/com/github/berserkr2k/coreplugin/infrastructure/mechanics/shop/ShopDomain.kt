package com.github.berserkr2k.coreplugin.infrastructure.mechanics.shop

import java.math.BigDecimal
import java.util.UUID

// ---------------------------------------------------------------------------
// Domain value types shared across the shop sub-system
// ---------------------------------------------------------------------------

/**
 * Composite key identifying a player's daily trade quota for a specific item
 * and trade direction (BUY / SELL).
 */
data class PlayerDailyTradeKey(
    val playerUuid: UUID,
    val itemId: String,
    val type: String
)

/**
 * A single trade event stored in the daily-limit ring queue.
 * [timestamp] is epoch-millis; [qty] is the traded quantity.
 */
data class TradeRecord(
    val transactionId: UUID,
    val timestamp: Long,
    val qty: Int
)

/**
 * A historical transaction record returned from the repository for display in
 * the transaction-history GUI.
 */
data class MarketTransactionRecord(
    val shopId: String,
    val itemId: String,
    val type: String,
    val quantity: Int,
    val totalPrice: BigDecimal,
    val timestamp: Long
)
