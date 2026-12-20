package com.github.berserkr2k.coreplugin.infrastructure.hologram

import com.github.berserkr2k.coreplugin.api.core.lifecycle.Feature
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureContext
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureDescriptor
import com.github.berserkr2k.coreplugin.api.di.ServiceRegistry
import com.github.berserkr2k.coreplugin.api.core.placeholder.PlaceholderService
import com.github.berserkr2k.coreplugin.api.framework.hologram.HologramService as APIHologramService

class HologramFeature : Feature {
    override val descriptor = FeatureDescriptor(
        id = "holograms",
        provides = setOf(com.github.berserkr2k.coreplugin.api.framework.hologram.HologramService::class.java)
    )

    private var hologramService: HologramService? = null

    override fun registerServices(registry: ServiceRegistry) {
        val plugin = registry.get(org.bukkit.plugin.Plugin::class.java)
        val placeholderService = registry.get(PlaceholderService::class.java)
        val folderProvider = registry.get(com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider::class.java)
        val configService = registry.get(com.github.berserkr2k.coreplugin.api.core.config.ConfigService::class.java)
        val taskScheduler = registry.get(com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler::class.java)
        val regionTaskScheduler = registry.get(com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler::class.java)

        val service = HologramService(
            plugin,
            placeholderService,
            folderProvider,
            configService,
            taskScheduler,
            regionTaskScheduler
        )
        this.hologramService = service
        registry.register(APIHologramService::class.java, service)
    }

    override fun onEnable(context: FeatureContext) {
        context.messageService.registerFeature("holograms", HologramMessages.defaults)

        val service = hologramService ?: context.getService(APIHologramService::class.java) as HologramService
        val reloadCoordinator = context.getOptionalService(com.github.berserkr2k.coreplugin.api.core.lifecycle.ReloadCoordinator::class.java)

        // Inject the lifecycle tracker and start proximity scan tasks for online players.
        service.onFeatureEnabled(context)

        HologramCommand(
            context._plugin,
            context.getService(com.github.berserkr2k.coreplugin.api.framework.command.CommandService::class.java).manager,
            service,
            context.messageService,
            reloadCoordinator
        )

        reloadCoordinator?.register("holograms", service)
    }


    override fun onDisable(context: FeatureContext) {
        hologramService?.shutdown()
    }
}
