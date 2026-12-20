package com.github.berserkr2k.coreplugin.infrastructure.mechanics.trails

import com.github.berserkr2k.coreplugin.api.core.lifecycle.Feature
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureContext
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureDescriptor
import com.github.berserkr2k.coreplugin.api.di.ServiceRegistry
import com.github.berserkr2k.coreplugin.api.feature.trails.ProjectileTrailService
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuService
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory

class ProjectileTrailFeature : Feature {
    override val descriptor = FeatureDescriptor(
        id = "projectile-trails",
        dependencies = setOf("database"),
        provides = setOf(ProjectileTrailService::class.java)
    )

    private var trailManager: ProjectileTrailManager? = null

    override fun registerServices(registry: ServiceRegistry) {
        val plugin = registry.get(org.bukkit.plugin.Plugin::class.java)
        val taskScheduler = registry.get(com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler::class.java)
        val messageService = registry.get(com.github.berserkr2k.coreplugin.api.core.message.MessageService::class.java)
        val databaseService = registry.get(com.github.berserkr2k.coreplugin.api.core.database.DatabaseService::class.java)
            ?: throw IllegalStateException("DatabaseService not found")
        val profileRegistry = registry.get(com.github.berserkr2k.coreplugin.api.core.user.ProfileRegistry::class.java)
            ?: throw IllegalStateException("ProfileRegistry not found")
        val folderProvider = registry.get(com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider::class.java)
            ?: throw IllegalStateException("FeatureFolderProvider not found")
        val configService = registry.get(com.github.berserkr2k.coreplugin.api.core.config.ConfigService::class.java)
            ?: throw IllegalStateException("ConfigService not found")
        val menuService = registry.get(com.github.berserkr2k.coreplugin.api.framework.menu.MenuService::class.java)
            ?: throw IllegalStateException("MenuService not found")

        val repository = ProjectileTrailRepository(databaseService)
        val manager = ProjectileTrailManager(
            plugin,
            taskScheduler,
            messageService,
            repository,
            profileRegistry,
            folderProvider,
            configService,
            menuService
        )
        this.trailManager = manager
        registry.register(ProjectileTrailService::class.java, manager)
    }

    override fun onEnable(context: FeatureContext) {
        context.messageService.registerFeature("projectile-trails", TrailMessages.defaults)

        val manager = trailManager ?: context.getService(ProjectileTrailService::class.java) as ProjectileTrailManager

        // Start the TPS caching task and register it with the lifecycle tracker.
        manager.startTpsCaching(context)

        val menuService = context.getService(MenuService::class.java)
        val itemFactory = context.getService(ItemBuilderFactory::class.java)
        val regionTaskScheduler = context.getService(com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler::class.java)
        val reloadCoordinator = context.getOptionalService(com.github.berserkr2k.coreplugin.api.core.lifecycle.ReloadCoordinator::class.java)
        val rankResolver = context.getOptionalService(com.github.berserkr2k.coreplugin.api.core.rank.RankResolver::class.java)

        context.registerListener(
            com.github.berserkr2k.coreplugin.api.core.lifecycle.ResourceOwner("ProjectileTrailListener"),
            ProjectileTrailListener(context._plugin, manager, context.taskScheduler)
        )

        val commandService = context.getService(com.github.berserkr2k.coreplugin.api.framework.command.CommandService::class.java)
        ProjectileTrailCommand(
            manager = commandService.manager,
            trailManager = manager,
            messageService = context.messageService,
            menuService = menuService,
            itemBuilderFactory = itemFactory,
            regionTaskScheduler = regionTaskScheduler,
            reloadCoordinator = reloadCoordinator,
            rankResolver = rankResolver
        )

        reloadCoordinator?.register("trails", manager)
    }


    override fun onDisable(context: FeatureContext) {
        // Safe lifecycle teardown
    }
}
