package com.github.berserkr2k.coreplugin.infrastructure.shop

import com.github.berserkr2k.coreplugin.api.config.ItemConfig
import com.github.berserkr2k.coreplugin.api.framework.economy.EconomyService
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory
import com.github.berserkr2k.coreplugin.api.framework.menu.Button
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuBuilder
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuService
import com.github.berserkr2k.coreplugin.api.text.ColorUtility
import org.bukkit.Material
import org.bukkit.entity.Player

internal class ShopQuantityGui(
    private val shopManager: ShopManager,
    private val priceEngine: ShopPriceEngine,
    private val menuService: MenuService,
    private val itemFactory: ItemBuilderFactory,
    private val economyService: EconomyService,
    private val inventoryHelper: ShopInventoryHelper,
    private val purchaseExecutor: ShopPurchaseExecutor,
    private val saleExecutor: ShopSaleExecutor
) {

    fun open(player: Player, shopId: String, itemConfig: ShopItemConfig, onBack: (Player, String) -> Unit) {
        val qtyCfg = shopManager.quantityMenu
        val builder = menuService.createBuilder()
            .title(ColorUtility.parse(qtyCfg.title))
            .slots(27)

        val filler = itemFactory.create(ItemConfig(material = qtyCfg.backgroundMaterial, displayName = " ")).build()
        builder.fill(Button.builder().icon(filler).build())

        val baseItem = inventoryHelper.createBaseItem(itemConfig)
        builder.button(4, Button.builder().icon(inventoryHelper.enrichItemLore(itemConfig, baseItem.clone())).build())

        val divisor = itemFactory.create(ItemConfig(material = qtyCfg.divisorMaterial, displayName = " ")).build()
        builder.button(13, Button.builder().icon(divisor).build())

        val display = shopManager.displayConfig
        val backMat = Material.matchMaterial(display.backItemMaterial) ?: Material.BARRIER
        val backItem = itemFactory.create(ItemConfig(material = backMat.name, displayName = display.backItemName, lore = display.backItemLore)).build()
        builder.button(22, Button.builder().icon(backItem).onClick { p -> onBack(p, shopId) }.build())

        val refresh: (Player) -> Unit = { p -> open(p, shopId, itemConfig, onBack) }
        listOf(10 to 1, 11 to 32, 12 to 64).forEach { (slot, qty) -> setupBuyButton(builder, slot, qty, itemConfig, shopId, refresh) }
        listOf(16 to 1, 15 to 32, 14 to 64).forEach { (slot, qty) -> setupSellButton(builder, slot, qty, itemConfig, shopId, refresh) }

        if (itemConfig.allowBuy) setupBuyMaxButton(builder, player, shopId, itemConfig, refresh)
        if (itemConfig.allowSell) setupSellAllButton(builder, player, baseItem, shopId, itemConfig, refresh)

        builder.build().open(player)
    }

    private fun setupBuyButton(
        builder: MenuBuilder,
        slot: Int,
        qty: Int,
        item: ShopItemConfig,
        shopId: String,
        refresh: (Player) -> Unit
    ) {
        val qtyCfg = shopManager.quantityMenu
        if (!item.allowBuy) {
            val disabled = itemFactory.create(ItemConfig(material = qtyCfg.disabledMaterial, displayName = qtyCfg.buyDisabledName)).build()
            builder.button(slot, Button.builder().icon(disabled).build())
            return
        }
        val totalCost = priceEngine.simulateBulkBuy(item, qty, shopManager.marketConfig).first
        val formattedPrice = economyService.formatBalance(shopManager.marketConfig.currencyId, totalCost)
        val icon = itemFactory.create(
            ItemConfig(
                material = qtyCfg.buyQtyMaterial,
                displayName = qtyCfg.buyQtyName.replace("<qty>", qty.toString()),
                lore = qtyCfg.buyQtyLore.map { it.replace("<qty>", qty.toString()).replace("<price>", formattedPrice) }
            )
        ).build()
        builder.button(slot, Button.builder().icon(icon).onClick { p -> purchaseExecutor.executePurchase(p, shopId, item, false, qty, refresh) }.build())
    }

    private fun setupSellButton(
        builder: MenuBuilder,
        slot: Int,
        qty: Int,
        item: ShopItemConfig,
        shopId: String,
        refresh: (Player) -> Unit
    ) {
        val qtyCfg = shopManager.quantityMenu
        if (!item.allowSell) {
            val disabled = itemFactory.create(ItemConfig(material = qtyCfg.disabledMaterial, displayName = qtyCfg.sellDisabledName)).build()
            builder.button(slot, Button.builder().icon(disabled).build())
            return
        }
        val totalVal = priceEngine.simulateBulkSell(item, qty, shopManager.marketConfig).first
        val formattedPrice = economyService.formatBalance(shopManager.marketConfig.currencyId, totalVal)
        val icon = itemFactory.create(
            ItemConfig(
                material = qtyCfg.sellQtyMaterial,
                displayName = qtyCfg.sellQtyName.replace("<qty>", qty.toString()),
                lore = qtyCfg.sellQtyLore.map { it.replace("<qty>", qty.toString()).replace("<price>", formattedPrice) }
            )
        ).build()
        builder.button(slot, Button.builder().icon(icon).onClick { p -> saleExecutor.executeSale(p, shopId, item, false, qty, refresh) }.build())
    }

    private fun setupBuyMaxButton(
        builder: MenuBuilder,
        player: Player,
        shopId: String,
        itemConfig: ShopItemConfig,
        refresh: (Player) -> Unit
    ) {
        val qtyCfg = shopManager.quantityMenu
        val balance = economyService.getBalance(player.uniqueId, shopManager.marketConfig.currencyId)
        val (count, totalCost) = inventoryHelper.calculateMaxPurchase(player, itemConfig, balance)
        val formattedPrice = economyService.formatBalance(shopManager.marketConfig.currencyId, totalCost)
        val icon = itemFactory.create(
            ItemConfig(
                material = qtyCfg.buyMaxMaterial,
                displayName = qtyCfg.buyMaxName,
                lore = qtyCfg.buyMaxLore.map { it.replace("<qty>", count.toString()).replace("<price>", formattedPrice) }
            )
        ).build()
        builder.button(21, Button.builder().icon(icon).onClick { p -> purchaseExecutor.executePurchase(p, shopId, itemConfig, true, onComplete = refresh) }.build())
    }

    private fun setupSellAllButton(
        builder: MenuBuilder,
        player: Player,
        baseItem: org.bukkit.inventory.ItemStack,
        shopId: String,
        itemConfig: ShopItemConfig,
        refresh: (Player) -> Unit
    ) {
        val qtyCfg = shopManager.quantityMenu
        val count = inventoryHelper.getPlayerItemCount(player, baseItem)
        val totalVal = priceEngine.simulateBulkSell(itemConfig, count, shopManager.marketConfig).first
        val formattedPrice = economyService.formatBalance(shopManager.marketConfig.currencyId, totalVal)
        val icon = itemFactory.create(
            ItemConfig(
                material = qtyCfg.sellAllMaterial,
                displayName = qtyCfg.sellAllName,
                lore = qtyCfg.sellAllLore.map { it.replace("<qty>", count.toString()).replace("<price>", formattedPrice) }
            )
        ).build()
        builder.button(23, Button.builder().icon(icon).onClick { p -> saleExecutor.executeSale(p, shopId, itemConfig, true, onComplete = refresh) }.build())
    }
}
