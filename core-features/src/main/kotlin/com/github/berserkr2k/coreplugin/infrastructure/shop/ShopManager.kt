package com.github.berserkr2k.coreplugin.infrastructure.shop

import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable
import com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuConfig
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuService
import org.bukkit.Bukkit
import org.bukkit.plugin.Plugin
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap

/**
 * Config-loading shell and reload coordinator for the Shop feature.
 */
class ShopManager(
    val plugin: Plugin,
    private val priceEngine: ShopPriceEngine,
    private val cache: ShopMarketCache,
    private val taskScheduler: TaskScheduler,
    private val folderProvider: FeatureFolderProvider,
    private val configService: ConfigService,
    private val menuService: MenuService,
    private val deliveryQueue: ShopDeliveryQueue
) : Reloadable {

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

    private var tempMarketConfig: MarketConfig? = null
    private var tempDisplayConfig: MarketDisplayConfig? = null
    private var tempCategoriesMenu: MenuConfig? = null
    private var tempHistoryMenu: MenuConfig? = null
    private var tempQuantityMenu: QuantityMenuConfig? = null
    private val tempCategories = ConcurrentHashMap<String, ShopConfig>()

    val initFuture = CompletableFuture<Void>()

    init {
        priceEngine.purgeOldMarketTransactions().thenCompose {
            loadConfigurationsAsync()
        }.thenCompose {
            priceEngine.loadMarketVolumes(marketConfig)
        }.thenCompose {
            deliveryQueue.recoverCorruptedPendingDeliveries()
        }.thenRun {
            Bukkit.getOnlinePlayers().forEach { player ->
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

    override suspend fun prepare(): Result<Unit> = runCatching {
        val snapshot = loadFromDisk()
        tempMarketConfig = snapshot.marketConfig
        tempDisplayConfig = snapshot.displayConfig
        tempCategoriesMenu = snapshot.categoriesMenu
        tempHistoryMenu = snapshot.historyMenu
        tempQuantityMenu = snapshot.quantityMenu
        tempCategories.clear()
        tempCategories.putAll(snapshot.categories)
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

        Bukkit.getOnlinePlayers().forEach { player ->
            if (menuService.getSession(player) != null) {
                player.closeInventory()
            }
        }

        priceEngine.refreshMarketCache(marketConfig)
    }

    private fun loadConfigurationsAsync(): CompletableFuture<Void> {
        val future = CompletableFuture<Void>()
        taskScheduler.runAsync {
            try {
                val snapshot = loadFromDisk()
                marketConfig = snapshot.marketConfig
                displayConfig = snapshot.displayConfig
                categoriesMenu = snapshot.categoriesMenu
                historyMenu = snapshot.historyMenu
                quantityMenu = snapshot.quantityMenu
                categories.clear()
                categories.putAll(snapshot.categories)
                future.complete(null)
            } catch (ex: Exception) {
                future.completeExceptionally(ex)
            }
        }
        return future
    }

    private fun loadFromDisk(): ConfigSnapshot {
        val marketCfg = configService.loadModuleConfig("shop", "settings.conf", MarketConfig::class.java, MarketConfig())
        val displayCfg = configService.loadModuleConfig("shop", "display.conf", MarketDisplayConfig::class.java, MarketDisplayConfig())
        val catMenuCfg = configService.loadModuleConfig("shop", "menus/categories.conf", MenuConfig::class.java, ShopDefaults.categoriesMenu)
        val histMenuCfg = configService.loadModuleConfig("shop", "menus/history.conf", MenuConfig::class.java, ShopDefaults.historyMenu)
        val qtyMenuCfg = configService.loadModuleConfig("shop", "menus/quantity.conf", QuantityMenuConfig::class.java, QuantityMenuConfig())

        val categoriesDir = folderProvider.getFeatureDataFolder("shop").toFile()
        ShopDefaults.seedDefaultCategoryFiles(categoriesDir, configService)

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

    private fun startSchedulers() {
        taskScheduler.runAsyncTimer({
            priceEngine.refreshMarketCache(marketConfig)
        }, 72000L, 72000L)

        taskScheduler.runAsyncTimer({
            priceEngine.purgeOldMarketTransactions()
        }, 1728000L, 1728000L)
    }

    private data class ConfigSnapshot(
        val marketConfig: MarketConfig,
        val displayConfig: MarketDisplayConfig,
        val categoriesMenu: MenuConfig,
        val historyMenu: MenuConfig,
        val quantityMenu: QuantityMenuConfig,
        val categories: ConcurrentHashMap<String, ShopConfig>
    )
}
