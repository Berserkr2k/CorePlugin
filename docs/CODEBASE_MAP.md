# Codebase Map

> Autogenerado por `scripts/gen_codebase_map.py`. No editar a mano.

Totales: 17 módulos | 279 archivos | 25788 líneas | 17 archivos >300L
God Objects (>300L): `ShopGuis.kt` (1050L), `ProtectionListener.kt` (665L), `MenuServiceImpl.kt` (629L), `LeaderboardService.kt` (623L), `ArmorStandEditorGui.kt` (511L), `WalletCommand.kt` (468L), `ProjectileTrailListener.kt` (429L), `HologramService.kt` (426L), `RegionCommand.kt` (387L), `ShopManager.kt` (385L), `EconomyService.kt` (383L), `ArmorStandEditorListener.kt` (376L), `EconomyRepository.kt` (368L), `FeatureManager.kt` (357L), `WarpService.kt` (333L), `ScoreboardService.kt` (302L), `CorePlugin.kt` (302L)

## core-api (86 files, 2526L)
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/CorePluginAPI.kt (51L): CorePluginAPI
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/config/ItemConfig.kt (20L): ItemConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/config/ConfigDefinition.kt (7L): ConfigDefinition
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/config/ConfigService.kt (26L): ConfigService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/config/FeatureConfig.kt (15L): FeatureConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/database/DatabaseService.kt (8L): DatabaseService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/database/FeatureDatabase.kt (28L): FeatureDatabase
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/event/EventAnnotations.kt (15L): PublicEvent, InternalEvent
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/event/Events.kt (64L): EventPriority, CancellableEvent, RegisteredHandler, CoreEventBus
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/filesystem/FeatureFolderProvider.kt (32L): FeatureFolderProvider
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/health/HealthCheck.kt (22L): HealthStatus, HealthResult, HealthCheck, HealthCheckRegistry
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/lifecycle/Feature.kt (20L): Feature
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/lifecycle/FeatureContext.kt (144L): TrackedListener, TrackedTask, TrackedFuture, FeatureContext
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/lifecycle/FeatureDescriptor.kt (35L): ReloadSupport, FeatureDescriptor, FeatureState, FeatureStatus
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/lifecycle/Lifecycle.kt (16L): Reloadable
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/lifecycle/LifecycleTracker.kt (94L): ResourceOwner, LifecycleTracker
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/lifecycle/ReloadCoordinator.kt (7L): ReloadCoordinator
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/message/ChairMessages.kt (20L): ChairMessages
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/message/CoreMessages.kt (24L): CoreMessages
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/message/MessageKey.kt (6L): MessageKey
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/message/MessageService.kt (29L): MessageService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/message/PlaceholderContext.kt (19L): PlaceholderContext
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/notification/NotificationService.kt (36L): NotificationService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/placeholder/PlaceholderService.kt (16L): PlaceholderService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/rank/RankResolver.kt (9L): RankResolver
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/scheduler/Schedulers.kt (49L): Task, TaskScheduler, RegionTaskScheduler, ThreadAssertion
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/state/PlayerState.kt (14L): StateContainer, StateContainerType, PlayerStateService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/user/FeatureDataContainer.kt (6L): FeatureDataContainer
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/user/FeatureDataSerializer.kt (47L): FeatureDataSerializer
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/user/FeatureDataType.kt (19L): FeatureDataType
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/user/ProfileRegistry.kt (25L): ProfileRegistry
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/user/TransactionalFeatureLoader.kt (36L): TransactionalFeatureLoader
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/user/UserProfile.kt (91L): UserProfile
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/util/SoundResolver.kt (48L): SoundResolver
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/core/validation/ValidationRegistry.kt (9L): ConfigValidator, ValidationRegistry
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/di/Annotations.kt (16L): PublicAPI, InternalService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/di/ServiceRegistry.kt (8L): ServiceRegistry
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/feature/combat/CombatEntry.kt (8L): CombatEntry
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/feature/combat/CombatService.kt (10L): CombatService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/feature/combat/DeathMessageService.kt (13L): DeathMessageService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/feature/combat/HealthIndicatorService.kt (16L): HealthIndicatorService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/feature/kits/KitService.kt (17L): ClaimResult, KitService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/feature/leaderboard/LeaderboardService.kt (14L): LeaderboardService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/feature/trails/ProjectileTrailService.kt (11L): ProjectileTrailService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/command/CommandService.kt (8L): CommandService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/data/CustomDataService.kt (25L): CustomDataService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/data/DataKey.kt (99L): DataKey
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/economy/CurrencyInfo.kt (19L): CurrencyInfo
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/economy/EconomyService.kt (14L): EconomyService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/hologram/HologramService.kt (12L): HologramService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/item/CustomItemDefinition.kt (19L): CustomItemDefinition
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/item/ItemBuilder.kt (67L): ItemBuilder, lore, ItemFlagSelector, ItemBuilderFactory
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/item/ItemCreationContext.kt (17L): ItemCreationContext
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/item/ItemService.kt (58L): ItemService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/item/exception/DuplicateCustomItemException.kt (9L): DuplicateCustomItemException
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/menu/Button.kt (35L): Button
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/menu/Menu.kt (14L): Menu
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/menu/MenuBuilder.kt (33L): MenuBuilder
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/menu/MenuClickContext.kt (15L): MenuClickContext
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/menu/MenuCloseReason.kt (7L): MenuCloseReason
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/menu/MenuConfig.kt (32L): FillerConfig, MenuItemConfig, MenuConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/menu/MenuService.kt (8L): MenuService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/menu/MenuSession.kt (3L): MenuSession
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/regions/Region.kt (14L): Region
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/regions/RegionFlags.kt (153L): RegionFlag, RegionCategory, RegionFlags
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/regions/RegionQueryContext.kt (10L): RegionQueryContext
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/regions/RegionService.kt (31L): RegionService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/regions/RegionType.kt (6L): RegionType
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/regions/events/PlayerRegionEnterEvent.kt (24L): PlayerRegionEnterEvent
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/regions/events/PlayerRegionLeaveEvent.kt (24L): PlayerRegionLeaveEvent
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/shop/ShopCategory.kt (44L): ShopCategory
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/shop/ShopEntry.kt (58L): ShopEntry
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/shop/ShopProvider.kt (34L): ShopProvider
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/shop/ShopService.kt (31L): ShopService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/shop/event/ShopCategoryOpenEvent.kt (33L): ShopCategoryOpenEvent
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/shop/event/ShopPurchaseEvent.kt (42L): ShopPurchaseEvent
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/shop/event/ShopSellEvent.kt (42L): ShopSellEvent
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/shop/exception/ShopExceptions.kt (13L): ShopRegistrationException, DuplicateShopCategoryException
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/framework/warp/WarpService.kt (23L): CompiledWarp, WarpService
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/platform/PluginHandle.kt (24L): PluginHandle
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/protection/permissions/Permissions.kt (43L): Permissions
- src/main/kotlin/com/github/berserkr2k/coreplugin/api/text/ColorUtility.kt (74L): ColorUtility, toComponent, toComponents
- src/main/kotlin/com/github/berserkr2k/coreplugin/common/ColorUtility.kt (8L): ColorUtility
- src/main/kotlin/com/github/berserkr2k/coreplugin/common/FancyLogger.kt (30L): FancyLogger
- src/main/kotlin/com/github/berserkr2k/coreplugin/common/TransactionLockManager.kt (30L): TransactionLockManager
- src/main/kotlin/com/github/berserkr2k/coreplugin/common/gui/MenuActionRegistry.kt (21L): MenuActionRegistry

## core-feature-chat (10 files, 932L)
- src/main/kotlin/com/github/berserkr2k/coreplugin/domain/chat/ChatConfig.kt (37L): ChatConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/chat/ChatFeature.kt (70L): ChatFeature
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/chat/ChatMessages.kt (61L): ChatMessages
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/chat/ChatModule.kt (77L): ChatModule
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/chat/ChatProfileData.kt (21L): ChatProfileData
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/chat/ChatProfileDataSerializer.kt (39L): ChatProfileDataSerializer
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/chat/ColorCommand.kt (181L): ColorCommand
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/chat/ColorMenuConfig.kt (54L): ColorOptionConfig, ColorMenuConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/chat/ModernChatModuleListener.kt (217L): ChatStateContainer, ModernChatModuleListener
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/chat/PrivateMessageCommand.kt (175L): PrivateMessageCommand

## core-feature-combat (12 files, 804L)
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/combat/CombatConfig.kt (25L): CombatConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/combat/CombatConfigHolder.kt (38L): CombatConfigHolder
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/combat/CombatFeature.kt (116L): CombatFeature
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/combat/CombatListener.kt (183L): CombatListener
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/combat/CombatMessages.kt (21L): CombatMessages
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/combat/CombatServiceImpl.kt (58L): CombatServiceImpl
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/combat/DeathCategory.kt (9L): DeathCategory
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/combat/DeathMessageConfig.kt (54L): DeathMessageConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/combat/DeathMessageProvider.kt (44L): DeathMessageProvider
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/combat/DeathMessageServiceImpl.kt (119L): DeathMessageServiceImpl
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/combat/HealthIndicatorServiceImpl.kt (129L): HealthIndicatorServiceImpl
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/combat/ViewerTargetKey.kt (8L): ViewerTargetKey

## core-feature-kits (10 files, 1055L)
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/kits/KitCommand.kt (160L): KitCommand
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/kits/KitConfig.kt (55L): KitConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/kits/KitFeature.kt (65L): KitFeature
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/kits/KitGuis.kt (278L): KitGuis
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/kits/KitMessages.kt (37L): KitMessages
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/kits/KitProfileData.kt (27L): KitProfileData
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/kits/KitProfileDataSerializer.kt (50L): KitProfileDataSerializer
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/kits/KitService.kt (300L): KitStateContainer, KitService
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/kits/KitsSelectorMenuConfig.kt (33L): KitsSelectorMenuConfig, KitsSelectorMenuConfigDefinition
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/kits/KitsShowcaseMenuConfig.kt (50L): KitsShowcaseMenuConfig, KitsShowcaseMenuConfigDefinition

## core-feature-leaderboard (10 files, 2081L)
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/leaderboard/ArmorStandEditorCommand.kt (46L): ArmorStandEditorCommand
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/leaderboard/ArmorStandEditorGui.kt (511L) [! >300L]: ArmorStandEditorGuiConfig, ArmorStandEditorGui
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/leaderboard/ArmorStandEditorListener.kt (376L) [! >300L]: ArmorStandEditorStateContainer, ArmorStandEditorListener, ScaleMode, CopiedSettings
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/leaderboard/EditorConfig.kt (24L): EditorConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/leaderboard/LeaderboardCommand.kt (181L): LeaderboardCommand
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/leaderboard/LeaderboardConfig.kt (30L): PersistedPodium, CustomLeaderboardConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/leaderboard/LeaderboardFeature.kt (107L): LeaderboardFeature
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/leaderboard/LeaderboardMessages.kt (77L): LeaderboardMessages
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/leaderboard/LeaderboardRepository.kt (106L): LeaderboardRepository
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/leaderboard/LeaderboardService.kt (623L) [! >300L]: ActivePodium, LeaderboardService

## core-feature-scoreboard (5 files, 535L)
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/scoreboard/ScoreboardCommand.kt (106L): ScoreboardCommand
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/scoreboard/ScoreboardConfig.kt (48L): ScoreboardLayoutConfig, ScoreboardModuleConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/scoreboard/ScoreboardFeature.kt (60L): ScoreboardFeature
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/scoreboard/ScoreboardMessages.kt (19L): ScoreboardMessages
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/scoreboard/ScoreboardService.kt (302L) [! >300L]: ScoreboardStateContainer, ScoreboardService

## core-feature-shop (17 files, 3147L)
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/shop/ConfigShopProvider.kt (125L): ConfigShopProvider
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/shop/MarketConfig.kt (27L): MarketConfig, MarketConfigDefinition
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/shop/MarketDisplayConfig.kt (45L): MarketDisplayConfig, MarketDisplayConfigDefinition
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/shop/QuantityMenuConfig.kt (64L): QuantityMenuConfig, QuantityMenuConfigDefinition
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/shop/ShopCommand.kt (140L): ShopCommand
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/shop/ShopConfig.kt (40L): ShopItemConfig, ShopConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/shop/ShopDeliveryQueue.kt (153L): ShopDeliveryQueue
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/shop/ShopDomain.kt (41L): PlayerDailyTradeKey, TradeRecord, MarketTransactionRecord
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/shop/ShopFeature.kt (163L): ShopFeature, ShopConfigValidator, MarketConfigValidator
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/shop/ShopGuis.kt (1050L) [! >300L]: ShopGuis
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/shop/ShopManager.kt (385L) [! >300L]: ShopManager
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/shop/ShopMarketCache.kt (162L): ShopMarketCache
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/shop/ShopMessages.kt (51L): ShopMessages
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/shop/ShopPriceEngine.kt (249L): ShopPriceEngine
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/shop/ShopRepository.kt (249L): ShopRepository
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/shop/ShopServiceImpl.kt (57L): ShopServiceImpl
- src/test/kotlin/com/github/berserkr2k/coreplugin/feature/shop/ExternalShopApiTest.kt (146L): ExternalShopApiTest

## core-feature-spawn (6 files, 486L)
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/spawn/SpawnConfig.kt (33L): PersistedLocation, WorldSpawnSettings, SpawnConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/spawn/SpawnFeature.kt (53L): SpawnFeature
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/spawn/SpawnMessages.kt (27L): SpawnMessages
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/spawn/command/SpawnCommand.kt (56L): SpawnCommand
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/spawn/listener/SpawnListener.kt (137L): SpawnListener
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/spawn/service/SpawnService.kt (180L): SpawnStateContainer, SpawnService

## core-feature-trails (13 files, 1557L)
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/trails/ProjectileTrailCommand.kt (187L): ProjectileTrailCommand
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/trails/ProjectileTrailFeature.kt (88L): ProjectileTrailFeature
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/trails/ProjectileTrailListener.kt (429L) [! >300L]: ProjectileTrailListener
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/trails/ProjectileTrailManager.kt (269L): ProjectileTrailManager
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/trails/ProjectileTrailRepository.kt (78L): ProjectileTrailRepository
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/trails/TrailConfig.kt (141L): TrailLayerConfig, TrailConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/trails/TrailDisplayConfig.kt (29L): TrailDisplayConfig, TrailDisplayConfigDefinition
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/trails/TrailGuis.kt (183L): TrailGuis
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/trails/TrailMessages.kt (33L): TrailMessages
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/trails/TrailProfileData.kt (19L): TrailProfileData
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/trails/TrailProfileDataSerializer.kt (36L): TrailProfileDataSerializer
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/trails/TrailSelectorMenuConfig.kt (42L): TrailSelectorMenuConfig, TrailSelectorMenuConfigDefinition
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/trails/TrailStyle.kt (23L): TrailStyle, CachedParticleDataType

## core-feature-utility (14 files, 1509L)
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/utilitycommands/AnvilCommand.kt (45L): AnvilCommand
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/utilitycommands/BroadcastCommand.kt (154L): BroadcastCommand
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/utilitycommands/EnchantCommand.kt (252L): EnchantCommand
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/utilitycommands/EnderChestCommand.kt (62L): EnderChestCommand
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/utilitycommands/ExpCommand.kt (228L): ExpCommand, ExperienceMath
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/utilitycommands/FeedCommand.kt (57L): FeedCommand
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/utilitycommands/FlyCommand.kt (71L): FlyCommand
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/utilitycommands/HatCommand.kt (50L): HatCommand
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/utilitycommands/HealCommand.kt (72L): HealCommand
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/utilitycommands/SendTitleCommand.kt (42L): SendTitleCommand
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/utilitycommands/SpeedCommand.kt (156L): SpeedCommand
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/utilitycommands/UtilityFeature.kt (57L): UtilityFeature
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/utilitycommands/UtilityMessages.kt (111L): UtilityMessages
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/utilitycommands/UtilityService.kt (152L): UtilityService, UtilityConfig

## core-feature-warps (6 files, 709L)
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/warps/WarpCommand.kt (222L): WarpCommand
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/warps/WarpConfig.kt (32L): WarpConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/warps/WarpFeature.kt (57L): WarpFeature
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/warps/WarpMessages.kt (37L): WarpMessages
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/warps/WarpService.kt (333L) [! >300L]: WarpStateContainer, WarpService
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/warps/WarpsSelectorMenuConfig.kt (28L): WarpsSelectorMenuConfig, WarpsSelectorMenuConfigDefinition

## core-framework-economy (13 files, 1978L)
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/economy/CurrencyConfig.kt (23L): CurrencyConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/economy/EconomyFeature.kt (84L): EconomyFeature
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/economy/EconomyMessages.kt (77L): EconomyMessages
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/economy/EconomyPlaceholderExpansion.kt (54L): EconomyPlaceholderExpansion
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/economy/EconomyProfileData.kt (31L): EconomyProfileData
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/economy/EconomyProfileLoader.kt (54L): EconomyProfileLoader
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/economy/EconomyRepository.kt (368L) [! >300L]: EconomyRepository
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/economy/EconomyService.kt (383L) [! >300L]: EconomyService
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/economy/LegacyVaultRegisterHelper.kt (15L): LegacyVaultRegisterHelper
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/economy/Vault2EconomyHook.kt (241L): DummyCurrencyInfo, Vault2EconomyHook
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/economy/Vault2RegisterHelper.kt (15L): Vault2RegisterHelper
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/economy/VaultEconomyHook.kt (165L): VaultEconomyHook
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/economy/WalletCommand.kt (468L) [! >300L]: WalletCommand

## core-framework-hologram (11 files, 1104L)
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/hologram/HologramCommand.kt (228L): HologramCommand
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/hologram/HologramConfig.kt (19L): HologramConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/hologram/HologramFeature.kt (62L): HologramFeature
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/hologram/HologramListener.kt (24L): HologramListener
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/hologram/HologramMessages.kt (41L): HologramMessages
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/hologram/HologramService.kt (426L) [! >300L]: HologramService
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/hologram/ModernHologram.kt (201L): ModernHologram
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/hologram/UpdateStrategy.kt (8L): UpdateStrategy
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/hologram/packet/PacketSender.kt (12L): PacketSender
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/hologram/packet/PaperPacketSender.kt (52L): PaperPacketSender
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/hologram/packet/TextDisplayMetadataBuilder.kt (31L): TextDisplayMetadataBuilder

## core-framework-regions (17 files, 2172L)
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/regions/CompiledRegion.kt (63L): WorldIndexRegistry, CompiledRegion
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/regions/GlobalRegionConfig.kt (14L): GlobalRegionConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/regions/RegionConfig.kt (16L): RegionConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/regions/RegionMessages.kt (85L): RegionMessages
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/regions/command/PlayerSelectionSession.kt (27L): PlayerSelectionSession
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/regions/command/RegionCommand.kt (387L) [! >300L]: RegionCommand
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/regions/compiler/RegionCompiler.kt (56L): RegionCompiler
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/regions/event/PlayerRegionEvents.kt (16L): PlayerRegionEnterEvent, PlayerRegionLeaveEvent
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/regions/gui/RegionFlagEditorGui.kt (256L): RegionFlagEditorGui
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/regions/listener/ProtectionListener.kt (665L) [! >300L]: ProtectionListener
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/regions/listener/RegionTrackingListener.kt (102L): RegionTrackingListener
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/regions/listener/SelectionListener.kt (54L): SelectionListener
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/regions/repository/FileRegionRepository.kt (57L): FileRegionRepository
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/regions/resolver/RegionRuleResolver.kt (68L): RegionRuleResolver
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/regions/service/RegionManager.kt (253L): RegionManager
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/regions/spatial/SpatialRegionIndex.kt (39L): SpatialRegionIndex
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/regions/state/PlayerRegionStateContainer.kt (14L): PlayerRegionStateContainer, PlayerRegionState

## core-infra (34 files, 3412L)
- src/main/kotlin/com/github/berserkr2k/coreplugin/common/LegacyPlaceholderBridge.kt (40L): LegacyPlaceholderBridge
- src/main/kotlin/com/github/berserkr2k/coreplugin/common/SoundResolver.kt (3L): SoundResolver
- src/main/kotlin/com/github/berserkr2k/coreplugin/common/gui/MenuServiceImpl.kt (629L) [! >300L]: ButtonImpl, ButtonBuilderImpl, MenuSessionImpl, MenuImpl, MenuBuilderImpl, MenuServiceImpl, toItemStack, CustomMenu, MenuManager
- src/main/kotlin/com/github/berserkr2k/coreplugin/domain/user/ProfileRegistry.kt (80L): ProfileRegistry
- src/main/kotlin/com/github/berserkr2k/coreplugin/domain/user/ProfileRepository.kt (238L): ProfileRepository
- src/main/kotlin/com/github/berserkr2k/coreplugin/infra/di/ScopedServiceRegistry.kt (30L): ScopedServiceRegistry
- src/main/kotlin/com/github/berserkr2k/coreplugin/infra/di/SimpleServiceRegistry.kt (43L): SimpleServiceRegistry
- src/main/kotlin/com/github/berserkr2k/coreplugin/infra/state/SimplePlayerStateService.kt (21L): SimplePlayerStateService
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/commands/CommandServiceImpl.kt (9L): CommandServiceImpl
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/config/ConfigServiceImpl.kt (104L): ConfigServiceImpl
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/config/CoreConfigurateModule.kt (17L): CoreConfigurateModule
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/config/HoconFeatureConfig.kt (60L): HoconFeatureConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/config/HoconLoaderFactory.kt (24L): HoconLoaderFactory
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/config/dto/MenuConfigDTOs.kt (103L): FillerConfigNode, MenuItemConfigNode, MenuConfigNode
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/config/serializer/ItemConfigSerializer.kt (89L): ItemConfigSerializer
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/config/serializer/MenuDelegatingSerializers.kt (56L): FillerConfigSerializer, MenuItemConfigSerializer, MenuConfigSerializer
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/data/CustomDataServiceImpl.kt (57L): CustomDataServiceImpl
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/database/DatabaseConfig.kt (15L): DatabaseConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/database/DatabaseServiceImpl.kt (104L): DatabaseServiceImpl
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/database/HikariFeatureDatabase.kt (101L): HikariFeatureDatabase
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/database/MigrationManager.kt (221L): MigrationManager
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/filesystem/RuntimeFolderBootstrapper.kt (77L): RuntimeFolderBootstrapper
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/item/ItemServiceImpl.kt (57L): ItemServiceImpl
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/lifecycle/BootReporter.kt (165L): BootReporter
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/lifecycle/DependencyVerifier.kt (37L): DependencyVerifier
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/lifecycle/FeatureManager.kt (357L) [! >300L]: FeatureManager
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/lifecycle/ReloadCoordinator.kt (97L): ReloadCoordinator
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/message/FeatureMessageRegistry.kt (116L): FeatureMessageRegistry
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/notification/NotificationServiceImpl.kt (129L): NotificationServiceImpl
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/rank/RankConfig.kt (21L): RankConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/rank/RankResolverImpl.kt (76L): RankResolverImpl
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/validation/ValidationEngine.kt (69L): ValidationEngine
- src/test/kotlin/com/github/berserkr2k/coreplugin/infrastructure/data/CustomDataServiceTest.kt (100L): CustomDataServiceTest
- src/test/kotlin/com/github/berserkr2k/coreplugin/infrastructure/item/ItemServiceTest.kt (67L): ItemServiceTest

## core-platform-paper (11 files, 1091L)
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/listeners/UserProfileListener.kt (66L): UserProfileListener
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/AnvilConfig.kt (12L): AnvilConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/AnvilListener.kt (76L): AnvilListener
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/AnvilModule.kt (50L): AnvilModule
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/mechanics/ChairListener.kt (156L): ChairListener
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/ui/TablistConfig.kt (25L): TablistConfig
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/ui/TablistService.kt (131L): TablistService
- src/main/kotlin/com/github/berserkr2k/coreplugin/platform/paper/ItemBuilderFactoryImpl.kt (147L): ItemBuilderFactoryImpl
- src/main/kotlin/com/github/berserkr2k/coreplugin/platform/paper/ItemBuilderImpl.kt (263L): ItemBuilderImpl
- src/main/kotlin/com/github/berserkr2k/coreplugin/platform/paper/PaperPluginHandle.kt (18L): PaperPluginHandle
- src/main/kotlin/com/github/berserkr2k/coreplugin/platform/paper/PaperScheduler.kt (147L): FoliaTask, PaperTaskScheduler, PaperRegionTaskScheduler, PaperThreadAssertion

## plugin (4 files, 690L)
- src/main/kotlin/com/github/berserkr2k/coreplugin/CorePlugin.kt (302L) [! >300L]: CorePlugin
- src/main/kotlin/com/github/berserkr2k/coreplugin/PluginBootstrap.kt (17L): PluginBootstrap
- src/main/kotlin/com/github/berserkr2k/coreplugin/infrastructure/commands/DebugCommand.kt (111L): DebugCommand
- src/test/kotlin/com/github/berserkr2k/coreplugin/architecture/ArchitectureTest.kt (260L): ArchitectureTest
