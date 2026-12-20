package com.github.berserkr2k.coreplugin.bootstrap

import com.github.berserkr2k.coreplugin.CorePlugin
import com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable
import com.github.berserkr2k.coreplugin.infrastructure.commands.DebugCommand
import com.github.berserkr2k.coreplugin.infrastructure.user.UserProfileListener

object RuntimeModulesBootstrap {
    fun initialize(plugin: CorePlugin, services: CoreServices) {
        plugin.server.pluginManager.registerEvents(
            UserProfileListener(plugin, services.profileRegistry, services.stateService, services.messageRegistry),
            plugin
        )

        services.reloadCoordinator.register("core", object : Reloadable {
            override suspend fun prepare(): Result<Unit> = runCatching {
                services.rankResolver.prepare().getOrThrow()
            }

            override suspend fun commit() {
                for (featureId in services.messageRegistry.getRegisteredFeatures()) {
                    services.messageRegistry.registerFeature(featureId)
                }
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
    }
}
