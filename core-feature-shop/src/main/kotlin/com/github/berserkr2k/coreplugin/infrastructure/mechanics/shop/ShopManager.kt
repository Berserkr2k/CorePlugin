package com.github.berserkr2k.coreplugin.infrastructure.mechanics.shop

import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.core.config.FeatureConfig
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuConfig
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuService
import com.github.berserkr2k.coreplugin.api.config.ItemConfig
import com.github.berserkr2k.coreplugin.api.framework.menu.FillerConfig
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuItemConfig
import org.bukkit.plugin.Plugin
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap

/**
 * Config-loading shell and reload coordinator for the Shop feature.
 *
 * Responsibilities (after decomposition):
 * - Load / hot-reload all shop config files (market, display, menus, categories)
 * - Implement the [Reloadable] two-phase prepare/commit protocol
 * - Start and own the periodic refresh / purge schedulers
 * - Close player menus on reload commit
 *
 * What it NO LONGER does (delegated to focused classes):
 * - Price logic  ➔  [ShopService]
 * - Volume caches ➔  [ShopMarketCache]
 * - Delivery pipeline ➔  [ShopDeliveryQueue]
 */
class ShopManager(
    val plugin: Plugin,
    private val config: FeatureConfig,
    private val priceEngine: ShopPriceEngine,
    private val cache: ShopMarketCache,
    private val taskScheduler: TaskScheduler,
    private val folderProvider: FeatureFolderProvider,
    private val configService: ConfigService,
    private val menuService: MenuService,
    private val deliveryQueue: ShopDeliveryQueue
) : com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable {

    // -------------------------------------------------------------------------
    // Public live state (used by ShopGuis and ShopCommand)
    // -------------------------------------------------------------------------

    lateinit var marketConfig: MarketConfig
        private set

    lateinit var displayConfig: MarketDisplayConfig
        private set

    lateinit var categoriesMenu: MenuConfig
        private set

    lateinit var historyMenu: MenuConfig
        private set

    lateinit var quantityMenu: QuantityMenuConfig
        private set

    val categories = ConcurrentHashMap<String, ShopConfig>()

    @Volatile
    var marketReady = false
        private set

    // -------------------------------------------------------------------------
    // Staging fields for two-phase prepare/commit
    // -------------------------------------------------------------------------

    private var tempMarketConfig: MarketConfig? = null
    private var tempDisplayConfig: MarketDisplayConfig? = null
    private var tempCategoriesMenu: MenuConfig? = null
    private var tempHistoryMenu: MenuConfig? = null
    private var tempQuantityMenu: QuantityMenuConfig? = null
    private val tempCategories = ConcurrentHashMap<String, ShopConfig>()

    // -------------------------------------------------------------------------
    // Default menu configurations (written to disk on first run)
    // -------------------------------------------------------------------------

    private val defaultCategoriesMenu = MenuConfig(
        title = "<gold><bold>Mercado Dinámico</bold></gold>",
        size = 27,
        filler = FillerConfig(
            enabled = true,
            item = ItemConfig(
                material = "GRAY_STAINED_GLASS_PANE",
                displayName = " "
            )
        ),
        items = mapOf(
            "blocks" to MenuItemConfig(
                slots = listOf(11),
                item = ItemConfig(
                    material = "BRICKS",
                    displayName = "<yellow><bold>Bloques de Construcción</bold></yellow>",
                    lore = listOf(
                        "<gray>Explora y comercia con bloques</gray>",
                        "<gray>estructurales y decorativos.</gray>",
                        "",
                        "<yellow>▶ Haz clic para abrir</yellow>"
                    )
                ),
                action = "open_shop_blocks"
            ),
            "food" to MenuItemConfig(
                slots = listOf(13),
                item = ItemConfig(
                    material = "COOKED_BEEF",
                    displayName = "<gold><bold>Alimentos y Comida</bold></gold>",
                    lore = listOf(
                        "<gray>Compra raciones de comida o vende</gray>",
                        "<gray>los excedentes de tus granjas.</gray>",
                        "",
                        "<yellow>▶ Haz clic para abrir</yellow>"
                    )
                ),
                action = "open_shop_food"
            ),
            "minerals" to MenuItemConfig(
                slots = listOf(15),
                item = ItemConfig(
                    material = "DIAMOND",
                    displayName = "<aqua><bold>Minerales y Materiales</bold></aqua>",
                    lore = listOf(
                        "<gray>El corazón de la economía.</gray>",
                        "<gray>Fluctuaciones constantes de precios.</gray>",
                        "",
                        "<yellow>▶ Haz clic para abrir</yellow>"
                    )
                ),
                action = "open_shop_minerals"
            ),
            "history" to MenuItemConfig(
                slots = listOf(22),
                item = ItemConfig(
                    material = "BOOK",
                    displayName = "<gray><bold>📜 Historial de Transacciones</bold></gray>",
                    lore = listOf(
                        "<gray>Ver tus compras y ventas</gray>",
                        "<gray>realizadas en los últimos 7 días.</gray>",
                        "",
                        "<yellow>▶ Haz clic para abrir historial</yellow>"
                    )
                ),
                action = "open_shop_history"
            )
        )
    )

    private val defaultHistoryMenu = MenuConfig(
        title = "<dark_gray><bold>Historial (7 días)</bold></dark_gray>",
        size = 54,
        paginated = true,
        dynamicSlots = (9..44).toList(),
        previousPageSlot = 45,
        nextPageSlot = 53,
        previousPageItem = ItemConfig(material = "ARROW", displayName = "<yellow>◀ Página Anterior</yellow>"),
        nextPageItem = ItemConfig(material = "ARROW", displayName = "<yellow>Siguiente Página ▶</yellow>"),
        filler = FillerConfig(
            enabled = true,
            item = ItemConfig(
                material = "GRAY_STAINED_GLASS_PANE",
                displayName = " "
            )
        )
    )

    // -------------------------------------------------------------------------
    // Startup
    // -------------------------------------------------------------------------

    val initFuture = CompletableFuture<Void>()

    init {
        priceEngine.purgeOldMarketTransactions().thenCompose {
            loadConfigurationsAsync()
        }.thenCompose {
            priceEngine.loadMarketVolumes(marketConfig)
        }.thenCompose {
            deliveryQueue.recoverCorruptedPendingDeliveries()
        }.thenRun {
            org.bukkit.Bukkit.getOnlinePlayers().forEach { player ->
                cache.activePlayers.add(player.uniqueId)
                priceEngine.loadPlayerDailyVolumes(player.uniqueId)
                deliveryQueue.claimPendingDeliveries(player)
            }
            marketReady = true
            startSchedulers()
            initFuture.complete(null)
        }.exceptionally { ex ->
            initFuture.completeExceptionally(ex)
            null
        }
    }

    // =========================================================================
    // Reloadable – two-phase prepare / commit
    // =========================================================================

    override suspend fun prepare(): Result<Unit> {
        return kotlin.runCatching {
            val (tMarket, tDisplay, tCatMenu, tHistMenu, tQtyMenu, tCategories) = loadFromDisk()
            tempMarketConfig = tMarket
            tempDisplayConfig = tDisplay
            tempCategoriesMenu = tCatMenu
            tempHistoryMenu = tHistMenu
            tempQuantityMenu = tQtyMenu
            tempCategories.clear()
            tempCategories.putAll(tCategories)
        }
    }

    override suspend fun commit() {
        val tMarket = tempMarketConfig ?: return
        val tDisplay = tempDisplayConfig ?: return
        val tCatMenu = tempCategoriesMenu ?: return
        val tHistMenu = tempHistoryMenu ?: return
        val tQtyMenu = tempQuantityMenu ?: return

        marketConfig = tMarket
        displayConfig = tDisplay
        categoriesMenu = tCatMenu
        historyMenu = tHistMenu
        quantityMenu = tQtyMenu

        categories.clear()
        categories.putAll(tempCategories)
        tempCategories.clear()

        tempMarketConfig = null
        tempDisplayConfig = null
        tempCategoriesMenu = null
        tempHistoryMenu = null
        tempQuantityMenu = null

        // Close shop menus for online players so they see the fresh config
        org.bukkit.Bukkit.getOnlinePlayers().forEach { player ->
            if (menuService.getSession(player) != null) {
                player.closeInventory()
            }
        }

        priceEngine.refreshMarketCache(marketConfig)
    }

    // =========================================================================
    // Config loading helpers
    // =========================================================================

    /** Async config load used during init. Sets live fields directly (called once at startup). */
    private fun loadConfigurationsAsync(): CompletableFuture<Void> {
        val future = CompletableFuture<Void>()
        taskScheduler.runAsync {
            try {
                val (tMarket, tDisplay, tCatMenu, tHistMenu, tQtyMenu, tCategories) = loadFromDisk()
                marketConfig = tMarket
                displayConfig = tDisplay
                categoriesMenu = tCatMenu
                historyMenu = tHistMenu
                quantityMenu = tQtyMenu
                categories.clear()
                categories.putAll(tCategories)
                future.complete(null)
            } catch (ex: Exception) {
                future.completeExceptionally(ex)
            }
        }
        return future
    }

    /** Pure synchronous disk load. Returns a data tuple for both startup and prepare(). */
    private fun loadFromDisk(): ConfigSnapshot {
        val configFolder = folderProvider.getFeatureConfigFolder("shop").toFile()

        val marketCfg = configService.loadConfig(
            File(configFolder, "config.conf"), MarketConfig::class.java, MarketConfig()
        )
        val displayCfg = configService.loadConfig(
            File(configFolder, "display.conf"), MarketDisplayConfig::class.java, MarketDisplayConfig()
        )

        val categoriesFile = File(configFolder, "menus/categories.conf")
        if (!categoriesFile.exists()) configService.saveConfig(categoriesFile, MenuConfig::class.java, defaultCategoriesMenu)
        val catMenuCfg = configService.loadConfig(categoriesFile, MenuConfig::class.java, defaultCategoriesMenu)

        val historyFile = File(configFolder, "menus/history.conf")
        if (!historyFile.exists()) configService.saveConfig(historyFile, MenuConfig::class.java, defaultHistoryMenu)
        val histMenuCfg = configService.loadConfig(historyFile, MenuConfig::class.java, defaultHistoryMenu)

        val quantityFile = File(configFolder, "menus/quantity.conf")
        val qtyMenuCfg = configService.loadConfig(quantityFile, QuantityMenuConfig::class.java, QuantityMenuConfig())

        // ---- Shop categories ----
        val categoriesDir = folderProvider.getFeatureDataFolder("shop").toFile()
        seedDefaultCategoryFiles(categoriesDir)

        val categoryMap = ConcurrentHashMap<String, ShopConfig>()
        val files = categoriesDir.listFiles { _, name -> name.endsWith(".conf") } ?: emptyArray()
        for (file in files) {
            try {
                val category = configService.loadConfig(file, ShopConfig::class.java, ShopConfig())
                if (category.shopId.isNotEmpty()) categoryMap[category.shopId] = category
            } catch (e: Exception) {
                plugin.logger.severe("Error al cargar la categoría desde el archivo ${file.name}: ${e.message}")
            }
        }

        return ConfigSnapshot(marketCfg, displayCfg, catMenuCfg, histMenuCfg, qtyMenuCfg, categoryMap)
    }

    private fun seedDefaultCategoryFiles(categoriesDir: File) {
        fun seedIfAbsent(name: String, shopConfig: ShopConfig) {
            val file = File(categoriesDir, name)
            if (!file.exists()) configService.saveConfig(file, ShopConfig::class.java, shopConfig)
        }

        seedIfAbsent("blocks.conf", ShopConfig(
            shopId = "blocks",
            displayName = "<yellow>Tienda de Bloques</yellow>",
            guiSize = 45,
            items = listOf(
                ShopItemConfig("STONE", "2.0", guiSlot = 10),
                ShopItemConfig("COBBLESTONE", "1.0", guiSlot = 11),
                ShopItemConfig("OAK_LOG", "5.0", guiSlot = 12),
                ShopItemConfig("OAK_PLANKS", "1.5", guiSlot = 13),
                ShopItemConfig("GLASS", "3.0", guiSlot = 14)
            )
        ))
        seedIfAbsent("food.conf", ShopConfig(
            shopId = "food",
            displayName = "<gold>Tienda de Comida</gold>",
            guiSize = 45,
            items = listOf(
                ShopItemConfig("BREAD", "4.0", guiSlot = 11),
                ShopItemConfig("COOKED_BEEF", "8.0", guiSlot = 13),
                ShopItemConfig("GOLDEN_APPLE", "50.0", guiSlot = 15)
            )
        ))
        seedIfAbsent("minerals.conf", ShopConfig(
            shopId = "minerals",
            displayName = "<aqua>Tienda de Minerales</aqua>",
            guiSize = 45,
            items = listOf(
                ShopItemConfig("COAL", "5.0", guiSlot = 10),
                ShopItemConfig("IRON_INGOT", "15.0", guiSlot = 11),
                ShopItemConfig("GOLD_INGOT", "35.0", guiSlot = 12),
                ShopItemConfig("DIAMOND", "120.0", guiSlot = 14),
                ShopItemConfig("EMERALD", "150.0", guiSlot = 15),
                ShopItemConfig("NETHERITE_INGOT", "800.0", guiSlot = 16)
            )
        ))
    }

    // =========================================================================
    // Periodic schedulers
    // =========================================================================

    private fun startSchedulers() {
        // Refresh market volumes every 1 hour (72 000 ticks)
        taskScheduler.runAsyncTimer({
            priceEngine.refreshMarketCache(marketConfig)
        }, 72000L, 72000L)

        // Purge old transactions every 24 hours (1 728 000 ticks)
        taskScheduler.runAsyncTimer({
            priceEngine.purgeOldMarketTransactions()
        }, 1728000L, 1728000L)
    }

    // =========================================================================
    // Internal data class for config snapshot
    // =========================================================================

    private data class ConfigSnapshot(
        val marketConfig: MarketConfig,
        val displayConfig: MarketDisplayConfig,
        val categoriesMenu: MenuConfig,
        val historyMenu: MenuConfig,
        val quantityMenu: QuantityMenuConfig,
        val categories: ConcurrentHashMap<String, ShopConfig>
    )
}
