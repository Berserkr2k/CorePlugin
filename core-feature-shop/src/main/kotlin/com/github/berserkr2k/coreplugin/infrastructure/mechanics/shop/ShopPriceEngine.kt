package com.github.berserkr2k.coreplugin.infrastructure.mechanics.shop

import org.bukkit.plugin.Plugin
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID
import java.util.concurrent.CompletableFuture

/**
 * Internal business-logic layer for dynamic pricing and volume calculations.
 *
 * Responsibilities:
 * - Dynamic price calculation (buy / sell) using the saturation model
 * - Bulk-buy / bulk-sell simulation
 * - Persisting completed transactions via [ShopRepository] and updating [ShopMarketCache]
 * - Loading / purging market volumes from the DB
 */
class ShopPriceEngine(
    private val plugin: Plugin,
    private val shopRepository: ShopRepository,
    private val cache: ShopMarketCache
) {

    // =========================================================================
    // Price engine
    // =========================================================================

    fun getItemId(item: ShopItemConfig): String =
        item.material.lowercase() + (if (item.customModelData != null) "_${item.customModelData}" else "")

    /**
     * Returns the current dynamic buy price for [item] based on the volume difference
     * stored in [cache] (including any reserved volumes).
     */
    fun getBuyPrice(item: ShopItemConfig, marketConfig: MarketConfig): BigDecimal {
        val itemId = getItemId(item)
        val buys = cache.getEffectiveBuyVolume(itemId)
        val sells = cache.getEffectiveSellVolume(itemId)
        return computeBuyPrice(item, marketConfig, buys, sells)
    }

    fun getSellPrice(item: ShopItemConfig, marketConfig: MarketConfig): BigDecimal {
        val buyPrice = getBuyPrice(item, marketConfig)
        return computeSellPrice(item, marketConfig, buyPrice)
    }

    /**
     * Simulates the total cost of buying [quantity] units of [item] one by one,
     * accounting for the progressive price increase with each additional unit purchased.
     * Returns a pair of (totalCost, perUnitPriceList).
     */
    fun simulateBulkBuy(item: ShopItemConfig, quantity: Int, marketConfig: MarketConfig): Pair<BigDecimal, List<BigDecimal>> {
        val itemId = getItemId(item)
        val buys = cache.getEffectiveBuyVolume(itemId)
        val sells = cache.getEffectiveSellVolume(itemId)
        val basePrice = BigDecimal(item.basePrice)

        val k = item.saturationConstant ?: marketConfig.defaultSaturation
        val floorPct = item.priceFloorPercent ?: marketConfig.defaultPriceFloorPercent
        val ceilingPct = item.priceCeilingPercent ?: marketConfig.defaultPriceCeilingPercent

        val floorMult = floorPct.toDouble() / 100.0
        val ceilingMult = ceilingPct.toDouble() / 100.0
        val kDb = k.toDouble()
        val startDiff = (buys - sells).toDouble()

        var totalPrice = BigDecimal.ZERO
        val unitPrices = ArrayList<BigDecimal>(quantity)

        for (i in 0 until quantity) {
            val multiplier = (1.0 + (startDiff + i) / kDb).coerceIn(floorMult, ceilingMult)
            val unitPrice = basePrice.multiply(BigDecimal(multiplier)).setScale(2, RoundingMode.HALF_UP)
            totalPrice = totalPrice.add(unitPrice)
            unitPrices.add(unitPrice)
        }
        return Pair(totalPrice, unitPrices)
    }

    /**
     * Simulates the total value of selling [quantity] units of [item] one by one,
     * accounting for the progressive price decrease with each additional unit sold.
     * Returns a pair of (totalValue, perUnitPriceList).
     */
    fun simulateBulkSell(item: ShopItemConfig, quantity: Int, marketConfig: MarketConfig): Pair<BigDecimal, List<BigDecimal>> {
        val itemId = getItemId(item)
        val buys = cache.getEffectiveBuyVolume(itemId)
        val sells = cache.getEffectiveSellVolume(itemId)
        val basePrice = BigDecimal(item.basePrice)

        val k = item.saturationConstant ?: marketConfig.defaultSaturation
        val floorPct = item.priceFloorPercent ?: marketConfig.defaultPriceFloorPercent
        val ceilingPct = item.priceCeilingPercent ?: marketConfig.defaultPriceCeilingPercent
        val spread = item.spread ?: marketConfig.defaultSpread

        val floorMult = floorPct.toDouble() / 100.0
        val ceilingMult = ceilingPct.toDouble() / 100.0
        val kDb = k.toDouble()
        val startDiff = (buys - sells).toDouble()
        val minDiff = BigDecimal("0.01")

        var totalValue = BigDecimal.ZERO
        val unitPrices = ArrayList<BigDecimal>(quantity)

        for (i in 0 until quantity) {
            val multiplier = (1.0 + (startDiff - i) / kDb).coerceIn(floorMult, ceilingMult)
            val buyPrice = basePrice.multiply(BigDecimal(multiplier)).setScale(2, RoundingMode.HALF_UP)
            val rawSell = buyPrice.multiply(BigDecimal.ONE.subtract(BigDecimal(spread)))
            val maxSell = buyPrice.subtract(minDiff)
            val unitSell = (if (rawSell > maxSell) maxSell else rawSell)
                .let { if (it < BigDecimal.ZERO) BigDecimal.ZERO else it.setScale(2, RoundingMode.HALF_UP) }
            totalValue = totalValue.add(unitSell)
            unitPrices.add(unitSell)
        }
        return Pair(totalValue, unitPrices)
    }

    // =========================================================================
    // Transaction persistence
    // =========================================================================

    /**
     * Persists a completed trade to the DB and, on success, updates the in-memory volume cache.
     * This is the canonical entry point for completing a shop trade.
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
        return shopRepository.recordTransaction(playerUuid, shopId, itemId, type, quantity, totalPrice, transactionId)
            .thenApply { success ->
                if (success) {
                    cache.incrementVolume(itemId, type, quantity)
                }
                success
            }
    }

    fun getPlayerTransactionHistory(uuid: UUID): CompletableFuture<List<MarketTransactionRecord>> =
        shopRepository.findTransactionHistory(uuid)

    // =========================================================================
    // Volume management (startup + refresh)
    // =========================================================================

    fun loadMarketVolumes(marketConfig: MarketConfig): CompletableFuture<Void> {
        val threshold = windowThreshold(marketConfig.historyWindowHours)
        return shopRepository.findMarketVolumes(threshold).thenAccept { results ->
            val newBuy = mutableMapOf<String, Int>()
            val newSell = mutableMapOf<String, Int>()
            results.forEach { (itemId, type, sum) ->
                if (type.equals("BUY", ignoreCase = true)) newBuy[itemId] = sum
                else if (type.equals("SELL", ignoreCase = true)) newSell[itemId] = sum
            }
            cache.updateVolumes(newBuy, newSell)
            plugin.logger.info("¡Caché de volumen de mercado dinámico cargado con éxito! El mercado está listo.")
        }.exceptionally { e ->
            plugin.logger.severe("Fallo crítico al precargar volúmenes de mercado: ${e.message}")
            null
        }
    }

    fun refreshMarketCache(marketConfig: MarketConfig): CompletableFuture<Void> {
        val threshold = windowThreshold(marketConfig.historyWindowHours)
        return shopRepository.findMarketVolumes(threshold).thenAccept { results ->
            val newBuy = mutableMapOf<String, Int>()
            val newSell = mutableMapOf<String, Int>()
            results.forEach { (itemId, type, sum) ->
                if (type.equals("BUY", ignoreCase = true)) newBuy[itemId] = sum
                else if (type.equals("SELL", ignoreCase = true)) newSell[itemId] = sum
            }
            cache.updateVolumes(newBuy, newSell)
            plugin.logger.fine("Dynamic market cache updated asynchronously.")
        }.exceptionally { e ->
            plugin.logger.severe("Failed to update market volumes cache: ${e.message}")
            null
        }
    }

    fun purgeOldMarketTransactions(): CompletableFuture<Void> {
        val sevenDaysAgo = System.currentTimeMillis() - (7L * 24L * 60L * 60L * 1000L)
        return shopRepository.purgeOldTransactions(sevenDaysAgo).thenRun {
            plugin.logger.info("✔ Market transactions database purge completed. Deleted records older than 7 days.")
        }.exceptionally { e ->
            plugin.logger.severe("Failed to purge old market transactions: ${e.message}")
            null
        }
    }

    fun loadPlayerDailyVolumes(playerUuid: UUID): CompletableFuture<Void> {
        val oneDayAgo = System.currentTimeMillis() - (24L * 60L * 60L * 1000L)
        return shopRepository.findPlayerDailyVolumes(playerUuid, oneDayAgo).thenAccept { results ->
            cache.hydratePlayerVolumes(playerUuid, results)
        }
    }

    // =========================================================================
    // Private helpers
    // =========================================================================

    private fun windowThreshold(historyWindowHours: Int): Long {
        val windowMillis = historyWindowHours * 60L * 60L * 1000L
        return System.currentTimeMillis() - windowMillis
    }

    private fun computeBuyPrice(
        item: ShopItemConfig,
        marketConfig: MarketConfig,
        buys: Int,
        sells: Int
    ): BigDecimal {
        val basePrice = BigDecimal(item.basePrice)
        val k = item.saturationConstant ?: marketConfig.defaultSaturation
        val floorPct = item.priceFloorPercent ?: marketConfig.defaultPriceFloorPercent
        val ceilingPct = item.priceCeilingPercent ?: marketConfig.defaultPriceCeilingPercent

        val diff = buys - sells
        val multiplier = BigDecimal.ONE.add(BigDecimal(diff).divide(BigDecimal(k), 4, RoundingMode.HALF_UP))

        val floorMultiplier = BigDecimal(floorPct).divide(BigDecimal("100"), 4, RoundingMode.HALF_UP)
        val ceilingMultiplier = BigDecimal(ceilingPct).divide(BigDecimal("100"), 4, RoundingMode.HALF_UP)

        val clampedMultiplier = multiplier.coerceIn(floorMultiplier, ceilingMultiplier)
        return basePrice.multiply(clampedMultiplier).setScale(2, RoundingMode.HALF_UP)
    }

    private fun computeSellPrice(
        item: ShopItemConfig,
        marketConfig: MarketConfig,
        buyPrice: BigDecimal
    ): BigDecimal {
        val spread = item.spread ?: marketConfig.defaultSpread
        val rawSell = buyPrice.multiply(BigDecimal.ONE.subtract(BigDecimal(spread)))
        val minDiff = BigDecimal("0.01")
        val maxSell = buyPrice.subtract(minDiff)
        val finalSell = if (rawSell > maxSell) maxSell else rawSell
        return if (finalSell < BigDecimal.ZERO) BigDecimal.ZERO else finalSell.setScale(2, RoundingMode.HALF_UP)
    }

    private fun BigDecimal.coerceIn(min: BigDecimal, max: BigDecimal): BigDecimal {
        if (this < min) return min
        if (this > max) return max
        return this
    }
}
