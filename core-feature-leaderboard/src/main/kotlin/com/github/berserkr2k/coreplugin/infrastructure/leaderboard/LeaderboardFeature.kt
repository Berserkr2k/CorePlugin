package com.github.berserkr2k.coreplugin.infrastructure.leaderboard

import com.github.berserkr2k.coreplugin.api.core.lifecycle.Feature
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureContext
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureDescriptor
import com.github.berserkr2k.coreplugin.api.di.ServiceRegistry
import com.github.berserkr2k.coreplugin.api.feature.leaderboard.LeaderboardService as APILeaderboardService
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuService
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory
import com.github.berserkr2k.coreplugin.api.core.state.PlayerStateService

class LeaderboardFeature : Feature {
    override val descriptor = FeatureDescriptor(
        id = "leaderboard",
        dependencies = setOf("database"),
        provides = setOf(APILeaderboardService::class.java)
    )

    private var leaderboardService: LeaderboardService? = null

    override fun registerServices(registry: ServiceRegistry) {
        val plugin = registry.get(org.bukkit.plugin.Plugin::class.java)
        val taskScheduler = registry.get(com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler::class.java)
        val databaseService = registry.get(com.github.berserkr2k.coreplugin.api.core.database.DatabaseService::class.java)
        val regionTaskScheduler = registry.get(com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler::class.java)
            ?: throw IllegalStateException("RegionTaskScheduler not found")
        val itemBuilderFactory = registry.get(ItemBuilderFactory::class.java)
            ?: throw IllegalStateException("ItemBuilderFactory not found")
        val folderProvider = registry.get(com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider::class.java)
            ?: throw IllegalStateException("FeatureFolderProvider not found")
        val messageService = registry.get(com.github.berserkr2k.coreplugin.api.core.message.MessageService::class.java)
            ?: throw IllegalStateException("MessageService not found")
        val profileRegistry = registry.get(com.github.berserkr2k.coreplugin.api.core.user.ProfileRegistry::class.java)
            ?: throw IllegalStateException("ProfileRegistry not found")
        val placeholderService = registry.get(com.github.berserkr2k.coreplugin.api.core.placeholder.PlaceholderService::class.java)
            ?: throw IllegalStateException("PlaceholderService not found")
        val configService = registry.get(com.github.berserkr2k.coreplugin.api.core.config.ConfigService::class.java)
            ?: throw IllegalStateException("ConfigService not found")

        val repository = LeaderboardRepository(databaseService)
        val service = LeaderboardService(
            plugin,
            taskScheduler,
            repository,
            regionTaskScheduler,
            itemBuilderFactory,
            folderProvider,
            messageService,
            profileRegistry,
            placeholderService,
            configService
        )
        this.leaderboardService = service
        registry.register(APILeaderboardService::class.java, service)
    }

    override fun onEnable(context: FeatureContext) {
        context.messageService.registerFeature("leaderboard", LeaderboardMessages.defaults)

        val service = leaderboardService ?: context.getService(APILeaderboardService::class.java) as LeaderboardService

        val menuService = context.getService(MenuService::class.java)
        val itemFactory = context.getService(ItemBuilderFactory::class.java)
        val stateService = context.getService(PlayerStateService::class.java)
        val folderProvider = context.getService(com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider::class.java)
        val configService = context.getService(com.github.berserkr2k.coreplugin.api.core.config.ConfigService::class.java)
        val regionTaskScheduler = context.getService(com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler::class.java)

        ArmorStandEditorGui.init(
            plugin = context._plugin,
            menuService = menuService,
            playerStateService = stateService,
            messageService = context.messageService,
            configService = configService,
            folderProvider = folderProvider
        )
        context.registerListener(
            ArmorStandEditorListener(
                leaderboardService = service,
                menuService = menuService,
                itemBuilderFactory = itemFactory,
                plugin = context._plugin,
                regionTaskScheduler = regionTaskScheduler,
                stateService = stateService,
                messageService = context.messageService
            )
        )

        val commandService = context.getService(com.github.berserkr2k.coreplugin.api.framework.command.CommandService::class.java)
        val reloadCoordinator = context.getOptionalService(com.github.berserkr2k.coreplugin.api.core.lifecycle.ReloadCoordinator::class.java)
        LeaderboardCommand(
            manager = commandService.manager,
            leaderboardService = service,
            messageService = context.messageService,
            plugin = context._plugin,
            regionTaskScheduler = regionTaskScheduler,
            reloadCoordinator = reloadCoordinator
        )
        ArmorStandEditorCommand(commandService.manager, service, context.messageService, menuService, itemFactory)

        reloadCoordinator?.register("leaderboard", service)
    }

    override fun onDisable(context: FeatureContext) {
        leaderboardService?.shutdown()
    }
}
