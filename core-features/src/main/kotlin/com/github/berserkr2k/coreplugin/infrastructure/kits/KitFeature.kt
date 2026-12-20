package com.github.berserkr2k.coreplugin.infrastructure.kits

import com.github.berserkr2k.coreplugin.api.core.lifecycle.Feature
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureContext
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureDescriptor
import com.github.berserkr2k.coreplugin.api.di.ServiceRegistry
import com.github.berserkr2k.coreplugin.api.core.state.PlayerStateService
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuService
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory

class KitFeature : Feature {
    override val descriptor = FeatureDescriptor(
        id = "kits",
        dependencies = setOf("economy"),
        provides = setOf(com.github.berserkr2k.coreplugin.api.feature.kits.KitService::class.java)
    )

    private var kitService: KitService? = null

    override fun registerServices(registry: ServiceRegistry) {
        val plugin = registry.get(org.bukkit.plugin.Plugin::class.java)
        val messageService = registry.get(com.github.berserkr2k.coreplugin.api.core.message.MessageService::class.java)
        val taskScheduler = registry.get(com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler::class.java)
        val playerStateService = registry.get(PlayerStateService::class.java)
        val folderProvider = registry.get(com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider::class.java)
        val regionTaskScheduler = registry.get(com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler::class.java)
        val itemBuilderFactory = registry.get(com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory::class.java)
        val economyService = registry.get(com.github.berserkr2k.coreplugin.api.framework.economy.EconomyService::class.java)
        val profileRegistry = registry.get(com.github.berserkr2k.coreplugin.api.core.user.ProfileRegistry::class.java)
        val configService = registry.get(com.github.berserkr2k.coreplugin.api.core.config.ConfigService::class.java)
        val menuService = registry.get(com.github.berserkr2k.coreplugin.api.framework.menu.MenuService::class.java)

        val service = KitService(
            plugin,
            messageService,
            taskScheduler,
            playerStateService,
            folderProvider,
            regionTaskScheduler,
            itemBuilderFactory,
            economyService,
            profileRegistry,
            configService,
            menuService
        )
        this.kitService = service
        registry.register(com.github.berserkr2k.coreplugin.api.feature.kits.KitService::class.java, service)
    }

    override fun onEnable(context: FeatureContext) {
        context.messageService.registerFeature("kits", KitMessages.defaults)

        val service = kitService ?: context.getService(com.github.berserkr2k.coreplugin.api.feature.kits.KitService::class.java) as KitService

        context.registerListener(service)
        
        val menuService = context.getService(MenuService::class.java)
        val itemFactory = context.getService(ItemBuilderFactory::class.java)
        val commandService = context.getService(com.github.berserkr2k.coreplugin.api.framework.command.CommandService::class.java)
        val rankResolver = context.getOptionalService(com.github.berserkr2k.coreplugin.api.core.rank.RankResolver::class.java)
        val reloadCoordinator = context.getOptionalService(com.github.berserkr2k.coreplugin.api.core.lifecycle.ReloadCoordinator::class.java)
        KitCommand(context._plugin, commandService.manager, service, context.messageService, menuService, itemFactory, rankResolver, reloadCoordinator)
        reloadCoordinator?.register("kits", service)
    }
}
