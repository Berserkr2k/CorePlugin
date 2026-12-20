package com.github.berserkr2k.coreplugin.infrastructure.mechanics.shop

import com.github.berserkr2k.coreplugin.api.core.lifecycle.Feature
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureContext
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureDescriptor
import com.github.berserkr2k.coreplugin.api.di.ServiceRegistry
import com.github.berserkr2k.coreplugin.api.framework.economy.EconomyService
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuService
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory
import com.github.berserkr2k.coreplugin.api.framework.command.CommandService
import com.github.berserkr2k.coreplugin.api.framework.shop.ShopService

class ShopFeature : Feature {
    override val descriptor = FeatureDescriptor(
        id = "shop",
        dependencies = setOf("database", "economy"),
        provides = setOf(ShopService::class.java)
    )

    private var shopManager: ShopManager? = null
    private var priceEngine: ShopPriceEngine? = null
    private var publicShopService: ShopServiceImpl? = null
    private var shopMarketCache: ShopMarketCache? = null
    private var shopDeliveryQueue: ShopDeliveryQueue? = null

    override fun registerServices(registry: ServiceRegistry) {
        val plugin = registry.get(org.bukkit.plugin.Plugin::class.java)
        val configService = registry.get(com.github.berserkr2k.coreplugin.api.core.config.ConfigService::class.java)
        val databaseService = registry.get(com.github.berserkr2k.coreplugin.api.core.database.DatabaseService::class.java)
            ?: throw IllegalStateException("DatabaseService not found")
        val taskScheduler = registry.get(com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler::class.java)
            ?: throw IllegalStateException("TaskScheduler not found")
        val regionTaskScheduler = registry.get(com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler::class.java)
            ?: throw IllegalStateException("RegionTaskScheduler not found")
        val folderProvider = registry.get(com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider::class.java)
            ?: throw IllegalStateException("FeatureFolderProvider not found")
        val menuService = registry.get(MenuService::class.java)
            ?: throw IllegalStateException("MenuService not found")

        val config = configService.getConfig("shop")
        val repository = ShopRepository(databaseService)

        val cache = ShopMarketCache()
        val priceEngine = ShopPriceEngine(plugin, repository, cache)
        val deliveryQueue = ShopDeliveryQueue(plugin, priceEngine, repository, cache, regionTaskScheduler)

        val manager = ShopManager(
            plugin = plugin,
            config = config,
            priceEngine = priceEngine,
            cache = cache,
            taskScheduler = taskScheduler,
            folderProvider = folderProvider,
            configService = configService,
            menuService = menuService,
            deliveryQueue = deliveryQueue
        )

        val publicShopService = ShopServiceImpl()
        registry.register(ShopService::class.java, publicShopService)

        this.shopManager = manager
        this.priceEngine = priceEngine
        this.publicShopService = publicShopService
        this.shopMarketCache = cache
        this.shopDeliveryQueue = deliveryQueue
    }

    override fun onEnable(context: FeatureContext) {
        context.messageService.registerFeature("shop", ShopMessages.defaults)

        val plugin = context.getService(org.bukkit.plugin.Plugin::class.java)
        val manager = shopManager ?: throw IllegalStateException("ShopManager not initialized during registerServices")
        val priceEngine = priceEngine ?: throw IllegalStateException("ShopPriceEngine not initialized during registerServices")
        val publicShopService = publicShopService ?: throw IllegalStateException("ShopServiceImpl not initialized during registerServices")
        val cache = shopMarketCache ?: throw IllegalStateException("ShopMarketCache not initialized during registerServices")
        val deliveryQueue = shopDeliveryQueue ?: throw IllegalStateException("ShopDeliveryQueue not initialized during registerServices")

        val menuService = context.getService(MenuService::class.java)
        val itemFactory = context.getService(ItemBuilderFactory::class.java)
        val commandService = context.getService(CommandService::class.java)
        val economyService = context.getService(EconomyService::class.java)
        val taskScheduler = context.getService(com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler::class.java)
        val regionTaskScheduler = context.getService(com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler::class.java)
        val reloadCoordinator = context.getOptionalService(com.github.berserkr2k.coreplugin.api.core.lifecycle.ReloadCoordinator::class.java)

        // Register default ConfigShopProvider
        val configProvider = ConfigShopProvider(plugin, manager, priceEngine, itemFactory)
        publicShopService.registerProvider(configProvider)

        context.registerListener(deliveryQueue)

        ShopCommand(
            commandManager = commandService.manager,
            shopManager = manager,
            priceEngine = priceEngine,
            shopService = publicShopService,
            cache = cache,
            deliveryQueue = deliveryQueue,
            messageService = context.messageService,
            menuService = menuService,
            itemFactory = itemFactory,
            economyService = economyService,
            taskScheduler = taskScheduler,
            regionTaskScheduler = regionTaskScheduler,
            reloadCoordinator = reloadCoordinator
        )

        reloadCoordinator?.register("shop", manager)
    }

    override fun registerValidators(registry: com.github.berserkr2k.coreplugin.api.core.validation.ValidationRegistry) {
        registry.register(ShopConfigValidator())
        registry.register(MarketConfigValidator())
    }

    override fun onDisable(context: FeatureContext) {
        // Teardown
    }
}

class ShopConfigValidator : com.github.berserkr2k.coreplugin.api.core.validation.ConfigValidator<ShopConfig> {
    override fun validate(config: ShopConfig): List<String> {
        val errors = mutableListOf<String>()
        if (config.shopId.isBlank()) {
            errors.add("shopId cannot be empty or blank")
        }
        if (config.guiSize % 9 != 0 || config.guiSize !in 9..54) {
            errors.add("guiSize must be a multiple of 9 between 9 and 54 (got ${config.guiSize})")
        }
        for (item in config.items) {
            val mat = org.bukkit.Material.matchMaterial(item.material)
            if (mat == null) {
                errors.add("Invalid material '${item.material}' for shop item in category '${config.shopId}'")
            }
            val price = try {
                java.math.BigDecimal(item.basePrice)
            } catch (e: Exception) {
                null
            }
            if (price == null || price < java.math.BigDecimal.ZERO) {
                errors.add("Invalid basePrice '${item.basePrice}' for shop item '${item.material}'")
            }
        }
        return errors
    }
}

class MarketConfigValidator : com.github.berserkr2k.coreplugin.api.core.validation.ConfigValidator<MarketConfig> {
    override fun validate(config: MarketConfig): List<String> {
        val errors = mutableListOf<String>()
        if (config.taxRate < 0.0 || config.taxRate > 1.0) {
            errors.add("taxRate must be between 0.0 and 1.0 (got ${config.taxRate})")
        }
        if (config.purgeIntervalMinutes <= 0) {
            errors.add("purgeIntervalMinutes must be positive (got ${config.purgeIntervalMinutes})")
        }
        if (config.historyWindowHours <= 0) {
            errors.add("historyWindowHours must be positive (got ${config.historyWindowHours})")
        }
        return errors
    }
}
