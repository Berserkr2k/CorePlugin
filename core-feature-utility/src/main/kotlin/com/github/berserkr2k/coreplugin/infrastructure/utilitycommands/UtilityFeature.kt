package com.github.berserkr2k.coreplugin.infrastructure.utilitycommands

import com.github.berserkr2k.coreplugin.api.core.lifecycle.Feature
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureContext
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureDescriptor
import com.github.berserkr2k.coreplugin.api.di.ServiceRegistry
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider

class UtilityFeature : Feature {
    override val descriptor = FeatureDescriptor(
        id = "utility-commands",
        provides = emptySet()
    )

    private var utilityService: UtilityService? = null

    override fun registerServices(registry: ServiceRegistry) {
        val plugin = registry.get(org.bukkit.plugin.Plugin::class.java)
        val configService = registry.get(com.github.berserkr2k.coreplugin.api.core.config.ConfigService::class.java)
        val folderProvider = registry.get(FeatureFolderProvider::class.java)
        val taskScheduler = registry.get(com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler::class.java)
            ?: throw IllegalStateException("TaskScheduler not found")
        val regionTaskScheduler = registry.get(com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler::class.java)
            ?: throw IllegalStateException("RegionTaskScheduler not found")
        val messageService = registry.get(com.github.berserkr2k.coreplugin.api.core.message.MessageService::class.java)
            ?: throw IllegalStateException("MessageService not found")

        val service = UtilityService(plugin, configService, folderProvider, taskScheduler, regionTaskScheduler, messageService)
        this.utilityService = service
    }

    override fun onEnable(context: FeatureContext) {
        context.messageService.registerFeature("utility-commands", UtilityMessages.defaults)

        val service = utilityService ?: throw IllegalStateException("UtilityService not initialized during registerServices")

        val commandService = context.getService(com.github.berserkr2k.coreplugin.api.framework.command.CommandService::class.java)
        val manager = commandService.manager

        val notificationService = context.getService(com.github.berserkr2k.coreplugin.api.core.notification.NotificationService::class.java)

        AnvilCommand(context._plugin, manager, service, context.messageService)
        BroadcastCommand(context._plugin, manager, service, context.messageService, notificationService)
        EnderChestCommand(context._plugin, manager, context.messageService)
        ExpCommand(context._plugin, manager, context.messageService)
        FeedCommand(context._plugin, manager, context.messageService)
        FlyCommand(context._plugin, manager, service, context.messageService)
        HatCommand(context._plugin, manager, context.messageService)
        HealCommand(context._plugin, manager, context.messageService)
        SendTitleCommand(context._plugin, manager, service, context.messageService, notificationService)
        SpeedCommand(context._plugin, manager, context.messageService)
        EnchantCommand(context._plugin, manager, context.messageService)

        val reloadCoordinator = context.getOptionalService(com.github.berserkr2k.coreplugin.api.core.lifecycle.ReloadCoordinator::class.java)
        reloadCoordinator?.register("utility-commands", service)
    }
}
