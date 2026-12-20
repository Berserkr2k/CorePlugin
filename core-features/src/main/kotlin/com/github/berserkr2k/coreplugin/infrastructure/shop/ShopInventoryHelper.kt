package com.github.berserkr2k.coreplugin.infrastructure.shop

import com.github.berserkr2k.coreplugin.api.config.ItemConfig
import com.github.berserkr2k.coreplugin.api.framework.economy.EconomyService
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory
import com.github.berserkr2k.coreplugin.api.text.ColorUtility
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.Damageable
import org.bukkit.persistence.PersistentDataType
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.round

internal class ShopInventoryHelper(
    private val shopManager: ShopManager,
    private val priceEngine: ShopPriceEngine,
    private val cache: ShopMarketCache,
    private val itemFactory: ItemBuilderFactory,
    private val economyService: EconomyService
) {

    fun createBaseItem(itemConfig: ShopItemConfig): ItemStack = itemFactory.create(
        ItemConfig(
            material = itemConfig.material,
            customModelData = itemConfig.customModelData,
            enchantments = itemConfig.enchantments,
            displayName = itemConfig.displayName,
            lore = itemConfig.lore
        )
    ).build()

    fun enrichItemLore(item: ShopItemConfig, itemStack: ItemStack): ItemStack {
        val meta = itemStack.itemMeta ?: return itemStack
        item.displayName?.let { meta.displayName(ColorUtility.parse(it)) }

        val market = shopManager.marketConfig
        val display = shopManager.displayConfig
        val buyPrice = priceEngine.getBuyPrice(item, market)
        val sellPrice = priceEngine.getSellPrice(item, market)
        val taxMultiplier = BigDecimal(market.taxRate)
        val taxDivisor = BigDecimal.ONE.add(taxMultiplier)
        val taxBuy = buyPrice.multiply(taxMultiplier).divide(taxDivisor, 2, RoundingMode.HALF_UP)
        val taxSell = sellPrice.multiply(taxMultiplier).divide(taxDivisor, 2, RoundingMode.HALF_UP)

        val itemId = priceEngine.getItemId(item)
        val buys = cache.buyVolumeCache[itemId] ?: 0
        val sells = cache.sellVolumeCache[itemId] ?: 0
        val netVolume = buys - sells
        val trend = when {
            netVolume > 0 -> display.trendUp
            netVolume < 0 -> display.trendDown
            else -> display.trendStable
        }

        val lines = buildList {
            addAll(item.lore)
            if (item.lore.isNotEmpty()) add("")
            add(display.loreSeparator)
            if (item.allowBuy) {
                add(display.buyPriceFormat.replace("<price>", economyService.formatBalance(market.currencyId, buyPrice)))
                add(display.buyTaxFormat.replace("<tax>", economyService.formatBalance(market.currencyId, taxBuy)))
            } else {
                add(display.buyDisabled)
            }
            if (item.allowSell) {
                add(display.sellPriceFormat.replace("<price>", economyService.formatBalance(market.currencyId, sellPrice)))
                add(display.sellTaxFormat.replace("<tax>", economyService.formatBalance(market.currencyId, taxSell)))
            } else {
                add(display.sellDisabled)
            }
            add(display.loreSeparator)
            add(display.loreVolume.replace("<volume>", (buys + sells).toString()))
            add(display.loreTrend.replace("<trend>", trend))
            add(display.loreSeparator)
            add(display.loreClick)
        }

        meta.lore(lines.map(ColorUtility::parse))
        itemStack.itemMeta = meta
        return itemStack
    }

    fun getInventorySpace(player: Player, item: ItemStack): Int {
        var space = 0
        for (i in 0 until 36) {
            val current = player.inventory.getItem(i)
            when {
                current == null || current.type == Material.AIR -> space += item.maxStackSize
                isMatch(current, item) -> space += (item.maxStackSize - current.amount).coerceAtLeast(0)
            }
        }
        return space
    }

    fun getPlayerItemCount(player: Player, item: ItemStack): Int {
        var count = 0
        for (i in 0 until 36) {
            val current = player.inventory.getItem(i)
            if (current != null && isMatch(current, item) && !isBlockedByPdc(current)) {
                count += current.amount
            }
        }
        return count
    }

    fun isMatch(playerItem: ItemStack, shopItem: ItemStack): Boolean {
        if (playerItem.type != shopItem.type) return false
        val playerMeta = playerItem.itemMeta ?: return shopItem.itemMeta == null
        val shopMeta = shopItem.itemMeta ?: return true

        val playerCmd = if (playerMeta.hasCustomModelDataComponent()) playerMeta.customModelDataComponent.floats else emptyList()
        val shopCmd = if (shopMeta.hasCustomModelDataComponent()) shopMeta.customModelDataComponent.floats else emptyList()
        if (playerCmd != shopCmd) return false

        return shopMeta.enchants.all { (enchant, level) -> playerMeta.getEnchantLevel(enchant) == level }
    }

    fun getDurabilityFactor(itemStack: ItemStack): BigDecimal {
        val meta = itemStack.itemMeta as? Damageable ?: return BigDecimal.ONE
        val maxDurability = itemStack.type.maxDurability.toInt()
        if (maxDurability <= 0) return BigDecimal.ONE
        val factor = (maxDurability - meta.damage).toDouble() / maxDurability.toDouble()
        return BigDecimal(factor).clamp(BigDecimal(shopManager.marketConfig.minDurabilityFactor), BigDecimal.ONE)
    }

    fun calculateMaxPurchase(player: Player, item: ShopItemConfig, playerBalance: BigDecimal): Pair<Int, BigDecimal> {
        val space = getInventorySpace(player, createBaseItem(item))
        if (space <= 0) return 0 to BigDecimal.ZERO

        val count = estimateAffordableCount(item, space, playerBalance.toDouble())
        if (count == 0) return 0 to BigDecimal.ZERO
        return refineExactAffordableCount(item, count, playerBalance)
    }

    private fun estimateAffordableCount(item: ShopItemConfig, space: Int, balanceDb: Double): Int {
        val market = shopManager.marketConfig
        val itemId = priceEngine.getItemId(item)
        val startDiff = (cache.getEffectiveBuyVolume(itemId) - cache.getEffectiveSellVolume(itemId)).toDouble()
        val basePriceDb = BigDecimal(item.basePrice).toDouble()
        val kDb = (item.saturationConstant ?: market.defaultSaturation).toDouble()
        val floorMultDb = (item.priceFloorPercent ?: market.defaultPriceFloorPercent) / 100.0
        val ceilingMultDb = (item.priceCeilingPercent ?: market.defaultPriceCeilingPercent) / 100.0

        var sum = 0.0
        var count = 0
        for (i in 0 until space) {
            val clamped = (1.0 + (startDiff + i) / kDb).coerceIn(floorMultDb, ceilingMultDb)
            val unitPrice = round(basePriceDb * clamped * 100.0) / 100.0
            if (sum + unitPrice > balanceDb) break
            sum += unitPrice
            count++
        }
        return count
    }

    private fun refineExactAffordableCount(item: ShopItemConfig, initialCount: Int, balance: BigDecimal): Pair<Int, BigDecimal> {
        var count = initialCount
        var exactPrice = priceEngine.simulateBulkBuy(item, count, shopManager.marketConfig).first
        while (exactPrice > balance && count > 0) {
            count--
            exactPrice = if (count == 0) BigDecimal.ZERO else priceEngine.simulateBulkBuy(item, count, shopManager.marketConfig).first
        }
        return count to exactPrice
    }

    fun isBlockedByPdc(itemStack: ItemStack): Boolean {
        val pdc = itemStack.itemMeta?.persistentDataContainer ?: return false
        return shopManager.marketConfig.blockedSellPdcKeys.any { rawKey ->
            val key = if (rawKey.contains(":")) {
                val parts = rawKey.split(":", limit = 2)
                NamespacedKey(parts[0].lowercase(), parts[1].lowercase())
            } else {
                NamespacedKey("coreplugin", rawKey.lowercase())
            }
            (pdc.has(key, PersistentDataType.BOOLEAN) && pdc.get(key, PersistentDataType.BOOLEAN) == true) ||
                (pdc.has(key, PersistentDataType.STRING) && pdc.get(key, PersistentDataType.STRING).equals("true", ignoreCase = true))
        }
    }

    private fun BigDecimal.clamp(min: BigDecimal, max: BigDecimal): BigDecimal = when {
        this < min -> min
        this > max -> max
        else -> this
    }
}
