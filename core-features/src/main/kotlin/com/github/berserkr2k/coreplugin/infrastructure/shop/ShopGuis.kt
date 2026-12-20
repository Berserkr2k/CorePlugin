package com.github.berserkr2k.coreplugin.infrastructure.shop

import com.github.berserkr2k.coreplugin.api.config.ItemConfig
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler
import com.github.berserkr2k.coreplugin.api.framework.economy.EconomyService
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory
import com.github.berserkr2k.coreplugin.api.framework.menu.Button
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuBuilder
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuConfig
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuItemConfig
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuService
import com.github.berserkr2k.coreplugin.api.framework.shop.ShopService
import com.github.berserkr2k.coreplugin.api.framework.shop.event.ShopCategoryOpenEvent
import com.github.berserkr2k.coreplugin.api.text.ColorUtility
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ShopGuis(
    private val plugin: Plugin,
    private val shopManager: ShopManager,
    private val priceEngine: ShopPriceEngine,
    private val shopService: ShopService,
    cache: ShopMarketCache,
    deliveryQueue: ShopDeliveryQueue,
    private val messageService: MessageService,
    private val menuService: MenuService,
    private val itemFactory: ItemBuilderFactory,
    private val economyService: EconomyService,
    private val regionTaskScheduler: RegionTaskScheduler
) {
    private val inventoryHelper = ShopInventoryHelper(shopManager, priceEngine, cache, itemFactory, economyService)
    private val purchaseExecutor = ShopPurchaseExecutor(
        plugin, shopManager, priceEngine, cache, deliveryQueue, messageService, economyService, regionTaskScheduler, inventoryHelper
    )
    private val saleExecutor = ShopSaleExecutor(
        plugin, shopManager, priceEngine, cache, messageService, economyService, regionTaskScheduler, inventoryHelper
    )
    private val quantityGui = ShopQuantityGui(
        shopManager, priceEngine, menuService, itemFactory, economyService, inventoryHelper, purchaseExecutor, saleExecutor
    )

    fun openCategoriesMenu(player: Player) {
        if (!shopManager.marketReady) {
            messageService.send(player, ShopMessages.MARKET_REGULATING)
            return
        }

        val config = shopManager.categoriesMenu
        val size = config.size
        val builder = menuService.createBuilder().title(ColorUtility.parse(config.title)).slots(size)
        if (config.filler.enabled) {
            builder.fill(Button.builder().icon(itemFactory.create(config.filler.item).build()).build())
        }

        shopService.getCategories(player).forEachIndexed { index, category ->
            val slot = if (category.order in 0 until size) category.order else (10 + index)
            if (slot in 0 until size) {
                val btn = Button.builder().icon(category.icon).onClick { p ->
                    val openEvent = ShopCategoryOpenEvent(p, category)
                    Bukkit.getPluginManager().callEvent(openEvent)
                    if (!openEvent.isCancelled) openCategoryMenu(p, category.id.key)
                }.build()
                builder.button(slot, btn)
            }
        }

        val historyItem = itemFactory.create(ItemConfig(material = "BOOK", displayName = "<gray><bold>📜 Historial de Transacciones</bold></gray>")).build()
        builder.button(size - 5, Button.builder().icon(historyItem).onClick(::openHistoryMenu).build())
        builder.build().open(player)
    }

    fun openHistoryMenu(player: Player) {
        if (!shopManager.marketReady) {
            messageService.send(player, ShopMessages.MARKET_REGULATING)
            return
        }

        priceEngine.getPlayerTransactionHistory(player.uniqueId).thenAccept { history ->
            regionTaskScheduler.runAtEntity(player, Runnable {
                if (!player.isOnline) return@Runnable
                renderHistoryMenu(player, history)
            })
        }.exceptionally { ex ->
            plugin.logger.severe("Fallo al abrir historial de transacciones para ${player.name}: ${ex.message}")
            regionTaskScheduler.runAtEntity(player, Runnable {
                if (player.isOnline) messageService.send(player, ShopMessages.HISTORY_ERROR)
            })
            null
        }
    }

    private fun renderHistoryMenu(player: Player, history: List<MarketTransactionRecord>) {
        val config = shopManager.historyMenu
        val display = shopManager.displayConfig
        val builder = menuService.createBuilder().title(ColorUtility.parse(config.title)).slots(config.size)
        if (config.filler.enabled) {
            builder.fill(Button.builder().icon(itemFactory.create(config.filler.item).build()).build())
        }

        val backMat = Material.matchMaterial(display.backItemMaterial) ?: Material.BARRIER
        val backItem = itemFactory.create(backMat)
            .name(ColorUtility.parse(display.backItemName))
            .lore(display.backItemLore.map(ColorUtility::parse))
            .build()
        builder.button(config.size - 5, Button.builder().icon(backItem).onClick(::openCategoriesMenu).build())

        val sdf = runCatching { SimpleDateFormat(display.historyDateFormat, Locale.US) }
            .getOrDefault(SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US))

        builder.placePaginatedItems(config, history, config.previousPageItem, config.nextPageItem) { record, slot ->
            val mat = Material.matchMaterial(record.itemId.substringBefore("_").uppercase()) ?: Material.PAPER
            val nameFormat = if (record.type.equals("BUY", ignoreCase = true)) display.historyItemBuyFormat else display.historyItemSellFormat
            val totalFormatted = economyService.formatBalance(shopManager.marketConfig.currencyId, record.totalPrice)
            val lore = display.historyItemLoreFormat.map {
                it.replace("<category>", record.shopId)
                    .replace("<quantity>", record.quantity.toString())
                    .replace("<total>", totalFormatted)
                    .replace("<date>", sdf.format(Date(record.timestamp)))
            }
            val item = itemFactory.create(mat)
                .name(ColorUtility.parse(nameFormat.replace("<material>", mat.name.replace("_", " "))))
                .lore(lore.map(ColorUtility::parse))
                .build()
            builder.button(slot, Button.builder().icon(item).build())
        }
        builder.build().open(player)
    }

    fun openCategoryMenu(player: Player, shopId: String) {
        if (!shopManager.marketReady) {
            messageService.send(player, ShopMessages.MARKET_REGULATING)
            return
        }
        val categoryConfig = shopManager.categories[shopId] ?: return
        val size = categoryConfig.guiSize
        val backSlot = size - 5

        val builder = menuService.createBuilder().title(ColorUtility.parse(categoryConfig.displayName)).slots(size)
        val filler = itemFactory.create(ItemConfig(material = "GRAY_STAINED_GLASS_PANE", displayName = " ")).build()
        builder.fill(Button.builder().icon(filler).build())

        val display = shopManager.displayConfig
        val backMat = Material.matchMaterial(categoryConfig.backItemMaterial ?: display.backItemMaterial) ?: Material.BARRIER
        val backItem = itemFactory.create(
            ItemConfig(
                material = backMat.name,
                displayName = categoryConfig.backItemName ?: display.backItemName,
                lore = categoryConfig.backItemLore.ifEmpty { display.backItemLore }
            )
        ).build()
        builder.button(backSlot, Button.builder().icon(backItem).onClick(::openCategoriesMenu).build())

        if (categoryConfig.paginated) {
            populatePaginatedCategory(builder, shopId, categoryConfig, backSlot)
        } else {
            populateStaticCategory(builder, shopId, categoryConfig, backSlot)
        }
        builder.build().open(player)
    }

    private fun populatePaginatedCategory(builder: MenuBuilder, shopId: String, categoryConfig: ShopConfig, backSlot: Int) {
        val menuConfig = MenuConfig(
            title = categoryConfig.displayName,
            size = categoryConfig.guiSize,
            paginated = true,
            dynamicSlots = categoryConfig.dynamicSlots,
            previousPageSlot = categoryConfig.previousPageSlot,
            nextPageSlot = categoryConfig.nextPageSlot,
            previousPageItem = categoryConfig.previousPageItem,
            nextPageItem = categoryConfig.nextPageItem,
            items = mapOf("back" to MenuItemConfig(slots = listOf(backSlot)))
        )
        builder.placePaginatedItems(menuConfig, categoryConfig.items, categoryConfig.previousPageItem, categoryConfig.nextPageItem) { itemConfig, slot ->
            val icon = inventoryHelper.enrichItemLore(itemConfig, inventoryHelper.createBaseItem(itemConfig))
            builder.button(slot, Button.builder().icon(icon).onClick { p -> openQuantitySubGui(p, shopId, itemConfig) }.build())
        }
    }

    private fun populateStaticCategory(builder: MenuBuilder, shopId: String, categoryConfig: ShopConfig, backSlot: Int) {
        val occupied = mutableSetOf(backSlot)
        val size = categoryConfig.guiSize
        categoryConfig.items.forEach { itemConfig ->
            val targetSlot = if (itemConfig.guiSlot in 0 until size && itemConfig.guiSlot != backSlot) {
                itemConfig.guiSlot
            } else {
                (10 until size - 9).firstOrNull { it != backSlot && it !in occupied } ?: -1
            }
            if (targetSlot != -1) {
                occupied.add(targetSlot)
                val icon = inventoryHelper.enrichItemLore(itemConfig, inventoryHelper.createBaseItem(itemConfig))
                builder.button(targetSlot, Button.builder().icon(icon).onClick { p -> openQuantitySubGui(p, shopId, itemConfig) }.build())
            }
        }
    }

    fun openQuantitySubGui(player: Player, shopId: String, itemConfig: ShopItemConfig) =
        quantityGui.open(player, shopId, itemConfig, ::openCategoryMenu)
}
