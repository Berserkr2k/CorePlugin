package com.github.berserkr2k.coreplugin.infrastructure.regions

import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.api.core.lifecycle.Feature
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureContext
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureDescriptor
import com.github.berserkr2k.coreplugin.api.core.lifecycle.ReloadCoordinator
import com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler
import com.github.berserkr2k.coreplugin.api.core.state.PlayerStateService
import com.github.berserkr2k.coreplugin.api.di.ServiceRegistry
import com.github.berserkr2k.coreplugin.api.framework.command.CommandService
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuService
import com.github.berserkr2k.coreplugin.api.framework.regions.RegionService
import com.github.berserkr2k.coreplugin.infrastructure.regions.command.RegionCommand
import com.github.berserkr2k.coreplugin.infrastructure.regions.listener.BlockProtectionListener
import com.github.berserkr2k.coreplugin.infrastructure.regions.listener.EntityProtectionListener
import com.github.berserkr2k.coreplugin.infrastructure.regions.listener.PlayerInteractionProtectionListener
import com.github.berserkr2k.coreplugin.infrastructure.regions.listener.ProtectionGuardHelper
import com.github.berserkr2k.coreplugin.infrastructure.regions.listener.RegionTrackingListener
import com.github.berserkr2k.coreplugin.infrastructure.regions.listener.SelectionListener
import com.github.berserkr2k.coreplugin.infrastructure.regions.service.RegionManager
import org.bukkit.plugin.Plugin

class RegionFeature : Feature {
    override val descriptor = FeatureDescriptor(
        id = "regions",
        provides = setOf(RegionService::class.java)
    )

    private var regionManager: RegionManager? = null

    override fun registerServices(registry: ServiceRegistry) {
        val plugin = registry.get(Plugin::class.java)
        val configService = registry.get(ConfigService::class.java)
        val taskScheduler = registry.get(TaskScheduler::class.java)
        val stateService = registry.get(PlayerStateService::class.java)
        val folderProvider = registry.get(FeatureFolderProvider::class.java)

        val manager = RegionManager(plugin, configService, taskScheduler, stateService, folderProvider)
        this.regionManager = manager
        registry.register(RegionService::class.java, manager)
    }

    override fun onEnable(context: FeatureContext) {
        context.messageService.registerFeature("regions", RegionMessages.defaults)

        val manager = regionManager
            ?: throw IllegalStateException("RegionManager not initialized during registerServices")
        val stateService = context.getService(PlayerStateService::class.java)
        val eventBus = context.getService(com.github.berserkr2k.coreplugin.api.core.event.CoreEventBus::class.java)
        val commandService = context.getService(CommandService::class.java)
        val menuService = context.getService(MenuService::class.java)
        val itemBuilderFactory = context.getService(ItemBuilderFactory::class.java)
        val reloadCoordinator = context.getService(ReloadCoordinator::class.java)

        reloadCoordinator.register("regions", manager)

        val guard = ProtectionGuardHelper(manager, context.messageService)
        context.registerListener(SelectionListener(manager, context.messageService))
        context.registerListener(BlockProtectionListener(guard))
        context.registerListener(EntityProtectionListener(guard))
        context.registerListener(PlayerInteractionProtectionListener(guard))
        context.registerListener(RegionTrackingListener(manager, stateService, eventBus))

        RegionCommand(
            plugin = context._plugin,
            commandManager = commandService.manager,
            regionManager = manager,
            messageService = context.messageService,
            regionTaskScheduler = context.regionTaskScheduler,
            menuService = menuService,
            itemBuilderFactory = itemBuilderFactory,
            reloadCoordinator = reloadCoordinator
        )
    }
}
