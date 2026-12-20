package com.github.berserkr2k.coreplugin.bootstrap

import com.github.berserkr2k.coreplugin.CorePlugin
import com.github.berserkr2k.coreplugin.api.CorePluginAPI
import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.core.database.DatabaseService
import com.github.berserkr2k.coreplugin.api.core.event.CoreEventBus
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.api.core.lifecycle.ReloadCoordinator
import com.github.berserkr2k.coreplugin.api.core.message.ChairMessages
import com.github.berserkr2k.coreplugin.api.core.message.CoreMessages
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.notification.NotificationService
import com.github.berserkr2k.coreplugin.api.core.placeholder.PlaceholderService
import com.github.berserkr2k.coreplugin.api.core.rank.RankResolver
import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler
import com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler
import com.github.berserkr2k.coreplugin.api.core.scheduler.ThreadAssertion
import com.github.berserkr2k.coreplugin.api.core.state.PlayerStateService
import com.github.berserkr2k.coreplugin.api.core.user.ProfileRegistry as ApiProfileRegistry
import com.github.berserkr2k.coreplugin.api.core.validation.ValidationRegistry
import com.github.berserkr2k.coreplugin.api.di.ServiceRegistry
import com.github.berserkr2k.coreplugin.api.framework.command.CommandService
import com.github.berserkr2k.coreplugin.api.framework.data.CustomDataService
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory
import com.github.berserkr2k.coreplugin.api.framework.item.ItemService
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuService
import com.github.berserkr2k.coreplugin.api.platform.PluginHandle
import com.github.berserkr2k.coreplugin.common.LegacyPlaceholderBridge
import com.github.berserkr2k.coreplugin.common.gui.MenuManager
import com.github.berserkr2k.coreplugin.common.gui.MenuServiceImpl
import com.github.berserkr2k.coreplugin.domain.user.ProfileRegistry
import com.github.berserkr2k.coreplugin.domain.user.ProfileRepository
import com.github.berserkr2k.coreplugin.infra.di.SimpleServiceRegistry
import com.github.berserkr2k.coreplugin.infra.state.SimplePlayerStateService
import com.github.berserkr2k.coreplugin.infrastructure.commands.CommandServiceImpl
import com.github.berserkr2k.coreplugin.infrastructure.config.ConfigServiceImpl
import com.github.berserkr2k.coreplugin.infrastructure.data.CustomDataServiceImpl
import com.github.berserkr2k.coreplugin.infrastructure.database.DatabaseServiceImpl
import com.github.berserkr2k.coreplugin.infrastructure.filesystem.RuntimeFolderBootstrapper
import com.github.berserkr2k.coreplugin.infrastructure.item.ItemServiceImpl
import com.github.berserkr2k.coreplugin.infrastructure.lifecycle.ReloadCoordinator as ReloadCoordinatorImpl
import com.github.berserkr2k.coreplugin.infrastructure.message.FeatureMessageRegistry
import com.github.berserkr2k.coreplugin.infrastructure.notification.NotificationServiceImpl
import com.github.berserkr2k.coreplugin.infrastructure.rank.RankResolverImpl
import com.github.berserkr2k.coreplugin.infrastructure.regions.RegionMessages
import com.github.berserkr2k.coreplugin.infrastructure.validation.ValidationEngine
import com.github.berserkr2k.coreplugin.platform.paper.ItemBuilderFactoryImpl
import com.github.berserkr2k.coreplugin.platform.paper.PaperPluginHandle
import com.github.berserkr2k.coreplugin.platform.paper.PaperRegionTaskScheduler
import com.github.berserkr2k.coreplugin.platform.paper.PaperTaskScheduler
import com.github.berserkr2k.coreplugin.platform.paper.PaperThreadAssertion
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.plugin.Plugin
import org.bukkit.plugin.ServicePriority
import org.bukkit.plugin.java.JavaPlugin
import org.incendo.cloud.execution.ExecutionCoordinator
import org.incendo.cloud.paper.PaperCommandManager
import java.nio.file.Path

data class CoreServices(
    val registry: ServiceRegistry,
    val pluginHandle: PluginHandle,
    val taskScheduler: TaskScheduler,
    val regionTaskScheduler: RegionTaskScheduler,
    val eventBus: CoreEventBus,
    val stateService: PlayerStateService,
    val bootstrapper: RuntimeFolderBootstrapper,
    val messageRegistry: FeatureMessageRegistry,
    val reloadCoordinator: ReloadCoordinatorImpl,
    val placeholderBridge: LegacyPlaceholderBridge,
    val commandManager: PaperCommandManager<CommandSourceStack>,
    val configService: ConfigServiceImpl,
    val itemBuilderFactory: ItemBuilderFactoryImpl,
    val menuService: MenuServiceImpl,
    val rankResolver: RankResolverImpl,
    val databaseService: DatabaseServiceImpl,
    val profileRegistry: ProfileRegistry
)

object CoreServicesBootstrap {
    fun initialize(plugin: CorePlugin, dataFolderPath: Path): CoreServices {
        val registry = SimpleServiceRegistry()
        val pluginHandle = PaperPluginHandle(plugin)
        val taskScheduler = PaperTaskScheduler(plugin)
        val regionTaskScheduler = PaperRegionTaskScheduler(plugin)
        val threadAssertion = PaperThreadAssertion()
        val eventBus = CoreEventBus()
        val stateService = SimplePlayerStateService()

        val customDataService = CustomDataServiceImpl()
        val itemService = ItemServiceImpl(customDataService)

        registry.register(CustomDataService::class.java, customDataService)
        registry.register(ItemService::class.java, itemService)
        registry.register(ServiceRegistry::class.java, registry)
        CorePluginAPI.registerRegistry(registry)
        plugin.server.servicesManager.register(ServiceRegistry::class.java, registry, plugin, ServicePriority.Normal)

        registry.register(TaskScheduler::class.java, taskScheduler)
        registry.register(RegionTaskScheduler::class.java, regionTaskScheduler)
        registry.register(ThreadAssertion::class.java, threadAssertion)
        registry.register(CoreEventBus::class.java, eventBus)
        registry.register(PlayerStateService::class.java, stateService)
        registry.register(Plugin::class.java, plugin)
        registry.register(JavaPlugin::class.java, plugin)
        registry.register(CorePlugin::class.java, plugin)
        registry.register(PluginHandle::class.java, pluginHandle)

        val bootstrapper = RuntimeFolderBootstrapper(dataFolderPath, plugin.logger)
        registry.register(FeatureFolderProvider::class.java, bootstrapper)

        val messageRegistry = FeatureMessageRegistry(bootstrapper)
        registry.register(MessageService::class.java, messageRegistry)

        val reloadCoordinator = ReloadCoordinatorImpl(registry, plugin.logger)
        registry.register(ReloadCoordinator::class.java, reloadCoordinator)

        messageRegistry.registerFeature("core", CoreMessages.defaults + ChairMessages.defaults)
        messageRegistry.registerFeature("regions", RegionMessages.defaults)

        val placeholderBridge = LegacyPlaceholderBridge()
        registry.register(LegacyPlaceholderBridge::class.java, placeholderBridge)
        registry.register(PlaceholderService::class.java, placeholderBridge)

        MenuManager.init(plugin)

        val commandManager = PaperCommandManager.builder()
            .executionCoordinator(ExecutionCoordinator.simpleCoordinator())
            .buildOnEnable(plugin)

        val validationEngine = ValidationEngine()
        val configService = ConfigServiceImpl(plugin.dataFolder.toPath(), plugin, taskScheduler, validationEngine)
        val itemBuilderFactory = ItemBuilderFactoryImpl()
        val menuService = MenuServiceImpl(plugin, itemBuilderFactory, messageRegistry)
        val commandService = CommandServiceImpl(commandManager)
        val notificationService = NotificationServiceImpl(plugin, taskScheduler)
        val rankResolver = RankResolverImpl(bootstrapper, configService)

        registry.register(ConfigService::class.java, configService)
        registry.register(NotificationService::class.java, notificationService)
        registry.register(RankResolver::class.java, rankResolver)
        registry.register(MenuService::class.java, menuService)
        registry.register(CommandService::class.java, commandService)
        registry.register(ItemBuilderFactory::class.java, itemBuilderFactory)
        registry.register(ValidationEngine::class.java, validationEngine)
        registry.register(ValidationRegistry::class.java, validationEngine)

        val databaseService = DatabaseServiceImpl(plugin.dataFolder, taskScheduler, plugin.logger, configService)
        val profileRepo = ProfileRepository(databaseService, plugin.logger)
        val profileRegistry = ProfileRegistry(profileRepo)

        registry.register(DatabaseService::class.java, databaseService)
        registry.register(ApiProfileRegistry::class.java, profileRegistry)
        registry.register(ProfileRegistry::class.java, profileRegistry)

        return CoreServices(
            registry, pluginHandle, taskScheduler, regionTaskScheduler, eventBus, stateService,
            bootstrapper, messageRegistry, reloadCoordinator, placeholderBridge, commandManager,
            configService, itemBuilderFactory, menuService, rankResolver, databaseService, profileRegistry
        )
    }
}
