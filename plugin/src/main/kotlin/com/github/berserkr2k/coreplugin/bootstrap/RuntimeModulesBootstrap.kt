package com.github.berserkr2k.coreplugin.bootstrap

import com.github.berserkr2k.coreplugin.CorePlugin
import com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable
import com.github.berserkr2k.coreplugin.api.framework.regions.RegionService
import com.github.berserkr2k.coreplugin.infrastructure.commands.DebugCommand
import com.github.berserkr2k.coreplugin.infrastructure.listeners.UserProfileListener
import com.github.berserkr2k.coreplugin.infrastructure.mechanics.AnvilModule
import com.github.berserkr2k.coreplugin.infrastructure.mechanics.ChairListener
import com.github.berserkr2k.coreplugin.infrastructure.regions.command.RegionCommand
import com.github.berserkr2k.coreplugin.infrastructure.regions.listener.ProtectionListener
import com.github.berserkr2k.coreplugin.infrastructure.regions.listener.RegionTrackingListener
import com.github.berserkr2k.coreplugin.infrastructure.regions.listener.SelectionListener
import com.github.berserkr2k.coreplugin.infrastructure.regions.service.RegionManager
import com.github.berserkr2k.coreplugin.infrastructure.ui.TablistService

data class RuntimeModules(
    val tablistService: TablistService
)

object RuntimeModulesBootstrap {
    fun initialize(plugin: CorePlugin, services: CoreServices): RuntimeModules {
        val pm = plugin.server.pluginManager

        val regionManager = RegionManager(
            plugin,
            services.configService,
            services.taskScheduler,
            services.stateService,
            services.bootstrapper
        )
        services.registry.register(RegionService::class.java, regionManager)
        services.reloadCoordinator.register("regions", regionManager)

        pm.registerEvents(SelectionListener(regionManager, services.messageRegistry), plugin)
        pm.registerEvents(ProtectionListener(regionManager, services.messageRegistry), plugin)
        pm.registerEvents(RegionTrackingListener(regionManager, services.stateService, services.eventBus), plugin)

        RegionCommand(
            plugin = plugin,
            commandManager = services.commandManager,
            regionManager = regionManager,
            messageService = services.messageRegistry,
            regionTaskScheduler = services.regionTaskScheduler,
            menuService = services.menuService,
            itemBuilderFactory = services.itemBuilderFactory,
            reloadCoordinator = services.reloadCoordinator
        )

        pm.registerEvents(
            UserProfileListener(plugin, services.profileRegistry, services.stateService, services.messageRegistry),
            plugin
        )

        val tablist = TablistService(
            plugin,
            services.placeholderBridge,
            services.taskScheduler,
            services.regionTaskScheduler,
            services.bootstrapper,
            services.configService
        )
        pm.registerEvents(tablist, plugin)

        val anvil = AnvilModule(plugin, services.taskScheduler, services.bootstrapper, services.configService)
        val chairs = ChairListener(plugin, services.messageRegistry, services.regionTaskScheduler, services.taskScheduler)
        pm.registerEvents(chairs, plugin)

        services.reloadCoordinator.register("core", object : Reloadable {
            override suspend fun prepare(): Result<Unit> = runCatching {
                anvil.prepare().getOrThrow()
                tablist.prepare().getOrThrow()
                services.rankResolver.prepare().getOrThrow()
            }

            override suspend fun commit() {
                for (featureId in services.messageRegistry.getRegisteredFeatures()) {
                    services.messageRegistry.registerFeature(featureId)
                }
                anvil.commit()
                tablist.commit()
                services.rankResolver.commit()
            }
        })

        DebugCommand(
            plugin,
            services.commandManager,
            services.reloadCoordinator,
            services.messageRegistry,
            services.configService,
            services.messageRegistry
        )

        services.taskScheduler.runAsyncTimer({
            services.profileRegistry.flushAllActive()
        }, 6000L, 6000L)

        return RuntimeModules(tablist)
    }
}
