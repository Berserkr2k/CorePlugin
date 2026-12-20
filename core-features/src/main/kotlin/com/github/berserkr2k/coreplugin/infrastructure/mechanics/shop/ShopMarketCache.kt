package com.github.berserkr2k.coreplugin.infrastructure.mechanics.shop

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Pure in-memory market state.
 *
 * Owns:
 * - Global buy / sell volume caches (populated from DB on startup and refreshed periodically)
 * - Reserved volume counters (held during an in-flight transaction to prevent double-spend)
 * - Per-player daily trade ring-queues (used by daily limit enforcement)
 *
 * This class has **no I/O, no Bukkit, no business rules** – it is a pure data container.
 * Callers that need persistence should use [ShopRepository] directly.
 */
class ShopMarketCache {

    // -------------------------------------------------------------------------
    // Global market volumes (populated from DB)
    // -------------------------------------------------------------------------

    val buyVolumeCache = ConcurrentHashMap<String, Int>()
    val sellVolumeCache = ConcurrentHashMap<String, Int>()

    private val reservedBuyVolume = ConcurrentHashMap<String, Int>()
    private val reservedSellVolume = ConcurrentHashMap<String, Int>()

    // -------------------------------------------------------------------------
    // Per-player daily trade queues
    // -------------------------------------------------------------------------

    val dailyTradeVolumeCache = ConcurrentHashMap<PlayerDailyTradeKey, ConcurrentLinkedQueue<TradeRecord>>()
    private val transactionKeyIndex = ConcurrentHashMap<UUID, PlayerDailyTradeKey>()

    /** Set of online player UUIDs whose daily volumes are loaded into [dailyTradeVolumeCache]. */
    val activePlayers: MutableSet<UUID> = ConcurrentHashMap.newKeySet()

    // =========================================================================
    // Global volume helpers
    // =========================================================================

    fun updateVolumes(newBuy: Map<String, Int>, newSell: Map<String, Int>) {
        buyVolumeCache.clear()
        buyVolumeCache.putAll(newBuy)
        sellVolumeCache.clear()
        sellVolumeCache.putAll(newSell)
    }

    fun incrementVolume(itemId: String, type: String, quantity: Int) {
        if (type.equals("BUY", ignoreCase = true)) {
            buyVolumeCache.merge(itemId, quantity) { old, new -> old + new }
        } else {
            sellVolumeCache.merge(itemId, quantity) { old, new -> old + new }
        }
    }

    // =========================================================================
    // Volume reservation (optimistic locking during in-flight transactions)
    // =========================================================================

    fun reserveVolume(itemId: String, type: String, quantity: Int) {
        val map = if (type.equals("BUY", ignoreCase = true)) reservedBuyVolume else reservedSellVolume
        map.merge(itemId, quantity) { old, new -> old + new }
    }

    fun releaseVolume(itemId: String, type: String, quantity: Int) {
        val map = if (type.equals("BUY", ignoreCase = true)) reservedBuyVolume else reservedSellVolume
        map.merge(itemId, -quantity) { old, new ->
            val res = old + new
            if (res <= 0) null else res
        }
    }

    fun getEffectiveBuyVolume(itemId: String): Int =
        (buyVolumeCache[itemId] ?: 0) + (reservedBuyVolume[itemId] ?: 0)

    fun getEffectiveSellVolume(itemId: String): Int =
        (sellVolumeCache[itemId] ?: 0) + (reservedSellVolume[itemId] ?: 0)

    fun getReservedBuyVolume(itemId: String): Int = reservedBuyVolume[itemId] ?: 0
    fun getReservedSellVolume(itemId: String): Int = reservedSellVolume[itemId] ?: 0

    // =========================================================================
    // Per-player daily trade queues
    // =========================================================================

    /**
     * Loads a batch of historical trade records for [playerUuid] into the in-memory queue.
     * Called on player join and after DB hydration.
     */
    fun hydratePlayerVolumes(
        playerUuid: UUID,
        records: List<Triple<String, String, Pair<Int, Long>>>
    ) {
        if (!activePlayers.contains(playerUuid)) return

        records.forEach { (itemId, type, qtyTime) ->
            val key = PlayerDailyTradeKey(playerUuid, itemId, type.uppercase())
            val queue = dailyTradeVolumeCache.computeIfAbsent(key) { ConcurrentLinkedQueue() }
            val transactionId = UUID.randomUUID()
            queue.add(TradeRecord(transactionId, qtyTime.second, qtyTime.first))
            transactionKeyIndex[transactionId] = key
        }
    }

    /** Removes all daily-volume data for [playerUuid]. Called on player quit. */
    fun evictPlayerVolumes(playerUuid: UUID) {
        val keysToRemove = dailyTradeVolumeCache.keys.filter { it.playerUuid == playerUuid }
        keysToRemove.forEach { key ->
            val queue = dailyTradeVolumeCache.remove(key)
            queue?.forEach { record -> transactionKeyIndex.remove(record.transactionId) }
        }
    }

    /**
     * Returns the total quantity traded by [playerUuid] for [itemId] / [type] in the last 24 h,
     * evicting expired records lazily as a side-effect.
     */
    fun getDailyVolume(playerUuid: UUID, itemId: String, type: String): Int {
        val key = PlayerDailyTradeKey(playerUuid, itemId, type.uppercase())
        val queue = dailyTradeVolumeCache[key] ?: return 0
        val limitTime = System.currentTimeMillis() - (24L * 60L * 60L * 1000L)

        // Purge expired records from the front of the queue (records are insertion-ordered)
        while (true) {
            val record = queue.peek() ?: break
            if (record.timestamp < limitTime) {
                queue.poll()
                transactionKeyIndex.remove(record.transactionId)
            } else {
                break
            }
        }

        if (queue.isEmpty()) {
            dailyTradeVolumeCache.remove(key)
            return 0
        }

        return queue.sumOf { it.qty }
    }

    /** Records a new trade entry in the daily queue. */
    fun recordDailyVolume(playerUuid: UUID, itemId: String, type: String, quantity: Int, transactionId: UUID) {
        val key = PlayerDailyTradeKey(playerUuid, itemId, type.uppercase())
        val queue = dailyTradeVolumeCache.computeIfAbsent(key) { ConcurrentLinkedQueue() }
        queue.add(TradeRecord(transactionId, System.currentTimeMillis(), quantity))
        transactionKeyIndex[transactionId] = key
    }

    /** Removes a specific trade entry by its [transactionId]. Used on refund / rollback. */
    fun removeDailyVolume(transactionId: UUID) {
        val key = transactionKeyIndex.remove(transactionId) ?: return
        val queue = dailyTradeVolumeCache[key] ?: return
        queue.removeIf { it.transactionId == transactionId }
        if (queue.isEmpty()) {
            dailyTradeVolumeCache.remove(key)
        }
    }
}
