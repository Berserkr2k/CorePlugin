package com.github.berserkr2k.coreplugin.infrastructure.mechanics.shop

import io.papermc.paper.command.brigadier.CommandSourceStack
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.message.PlaceholderContext
import com.github.berserkr2k.coreplugin.common.ColorUtility
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuService
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory
import org.bukkit.entity.Player
import org.incendo.cloud.CommandManager
import org.incendo.cloud.parser.standard.StringParser.stringParser
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope

class ShopCommand(
    private val commandManager: CommandManager<CommandSourceStack>,
    private val shopManager: ShopManager,
    private val priceEngine: ShopPriceEngine,
    private val shopService: com.github.berserkr2k.coreplugin.api.framework.shop.ShopService,
    private val cache: ShopMarketCache,
    private val deliveryQueue: ShopDeliveryQueue,
    private val messageService: MessageService,
    private val menuService: MenuService,
    private val itemFactory: ItemBuilderFactory,
    private val economyService: com.github.berserkr2k.coreplugin.api.framework.economy.EconomyService,
    private val taskScheduler: com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler,
    private val regionTaskScheduler: com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler,
    private val reloadCoordinator: com.github.berserkr2k.coreplugin.api.core.lifecycle.ReloadCoordinator?
) {
    private val manager = commandManager
    private val shopGuis = ShopGuis(
        plugin = shopManager.plugin,
        shopManager = shopManager,
        priceEngine = priceEngine,
        shopService = shopService,
        cache = cache,
        deliveryQueue = deliveryQueue,
        messageService = messageService,
        menuService = menuService,
        itemFactory = itemFactory,
        economyService = economyService,
        regionTaskScheduler = regionTaskScheduler
    )

    init {
        registerShopCommand()
        registerAdminReloadCommand()
        
        shopManager.initFuture.thenRun {
            registerGlobalActions()
        }
    }

    private fun registerGlobalActions() {
        shopManager.categoriesMenu.items.forEach { (shopId, _) ->
            try {
                com.github.berserkr2k.coreplugin.common.gui.MenuActionRegistry.register("open_shop_$shopId") { player, _ ->
                    if (shopId == "history") {
                        shopGuis.openHistoryMenu(player)
                    } else {
                        shopGuis.openCategoryMenu(player, shopId)
                    }
                }
            } catch (e: Exception) {}
        }
    }

    private fun registerShopCommand() {
        val shopBuilder = manager.commandBuilder("shop")
            .optional("category", stringParser())
            .permission("core.shop.use")
            .handler { context ->
                val sender = context.sender().sender
                if (sender !is Player) {
                    messageService.send(sender, ShopMessages.ONLY_PLAYERS)
                    return@handler
                }

                val category = context.optional<String>("category").orElse(null)
                if (category != null) {
                    val catId = category.lowercase()
                    if (catId == "history" || catId == "historial") {
                        shopGuis.openHistoryMenu(sender)
                    } else if (shopManager.categories.containsKey(catId)) {
                        shopGuis.openCategoryMenu(sender, catId)
                    } else {
                        messageService.send(sender, ShopMessages.CATEGORY_NOT_FOUND, PlaceholderContext.of("category" to category))
                        messageService.send(sender, ShopMessages.CATEGORY_USAGE)
                    }
                } else {
                    shopGuis.openCategoriesMenu(sender)
                }
            }

        manager.command(shopBuilder)
    }

    private fun registerAdminReloadCommand() {
        val reloadBuilder = manager.commandBuilder("core")
            .literal("shop")
            .literal("reload")
            .permission("core.shop.admin")
            .handler { context ->
                val sender = context.sender().sender
                messageService.send(sender, ShopMessages.RELOAD_STARTING)
                
                if (reloadCoordinator != null) {
                    @Suppress("OPT_IN_USAGE")
                    kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Default) {
                        try {
                            reloadCoordinator.reloadFeature("shop")
                            taskScheduler.runSync(Runnable {
                                registerGlobalActions()
                            })
                            messageService.send(sender, ShopMessages.RELOAD_SUCCESS)
                        } catch (e: Exception) {
                            messageService.send(sender, ShopMessages.RELOAD_FAILED, PlaceholderContext.of("error" to (e.message ?: e.toString())))
                        }
                    }
                } else {
                    @Suppress("OPT_IN_USAGE")
                    kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Default) {
                        try {
                            shopManager.prepare().getOrThrow()
                            shopManager.commit()
                            taskScheduler.runSync(Runnable {
                                registerGlobalActions()
                            })
                            messageService.send(sender, ShopMessages.RELOAD_SUCCESS)
                        } catch (e: Exception) {
                            messageService.send(sender, ShopMessages.RELOAD_FAILED, PlaceholderContext.of("error" to (e.message ?: e.toString())))
                        }
                    }
                }
            }

        manager.command(reloadBuilder)
    }
}
