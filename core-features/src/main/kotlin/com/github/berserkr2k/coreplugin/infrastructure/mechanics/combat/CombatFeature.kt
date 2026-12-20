package com.github.berserkr2k.coreplugin.infrastructure.mechanics.combat

import com.github.berserkr2k.coreplugin.api.core.lifecycle.Feature
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureContext
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureDescriptor
import com.github.berserkr2k.coreplugin.api.di.ServiceRegistry
import com.github.berserkr2k.coreplugin.api.feature.combat.CombatService
import com.github.berserkr2k.coreplugin.api.feature.combat.HealthIndicatorService
import com.github.berserkr2k.coreplugin.api.feature.combat.DeathMessageService
import com.github.berserkr2k.coreplugin.api.core.notification.NotificationService
import com.github.berserkr2k.coreplugin.api.core.message.MessageService

class CombatFeature : Feature {
    override val descriptor = FeatureDescriptor(
        id = "combat",
        provides = setOf(
            CombatService::class.java,
            HealthIndicatorService::class.java,
            DeathMessageService::class.java
        )
    )

    private var combatService: CombatService? = null
    private var healthIndicatorService: HealthIndicatorService? = null
    private var deathMessageService: DeathMessageService? = null
    private var configHolder: CombatConfigHolder? = null
    private var deathMessageRepo: DeathMessageProvider? = null

    override fun registerServices(registry: ServiceRegistry) {
        val taskScheduler = registry.get(com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler::class.java)
        val notificationService = registry.get(NotificationService::class.java)
        val messageService = registry.get(MessageService::class.java)
        val folderProvider = registry.get(com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider::class.java)
        val configService = registry.get(com.github.berserkr2k.coreplugin.api.core.config.ConfigService::class.java)

        val cfgHolder = CombatConfigHolder(folderProvider, configService)
        val dmRepo = DeathMessageProvider(folderProvider, configService)

        val combat = CombatServiceImpl(taskScheduler)
        val health = HealthIndicatorServiceImpl(notificationService, messageService, cfgHolder, taskScheduler)
        val deathMessage = DeathMessageServiceImpl(dmRepo)

        this.combatService = combat
        this.healthIndicatorService = health
        this.deathMessageService = deathMessage
        this.configHolder = cfgHolder
        this.deathMessageRepo = dmRepo

        registry.register(CombatService::class.java, combat)
        registry.register(HealthIndicatorService::class.java, health)
        registry.register(DeathMessageService::class.java, deathMessage)
    }

    override fun onEnable(context: FeatureContext) {
        context.messageService.registerFeature("combat", CombatMessages.defaults)

        val combat = combatService ?: context.getService(CombatService::class.java)
        val health = healthIndicatorService ?: context.getService(HealthIndicatorService::class.java)
        val deathMessage = deathMessageService ?: context.getService(DeathMessageService::class.java)
        
        val folderProvider = context.getService(com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider::class.java)
        val configService = context.getService(com.github.berserkr2k.coreplugin.api.core.config.ConfigService::class.java)
        
        val cfgHolder = configHolder ?: CombatConfigHolder(folderProvider, configService)
        val dmRepo = deathMessageRepo ?: DeathMessageProvider(folderProvider, configService)

        // Register cleanup tasks with the lifecycle tracker so they are cancelled on feature disable.
        if (combat is CombatServiceImpl) {
            combat.startCleanup(context)
        }
        if (health is HealthIndicatorServiceImpl) {
            health.startCleanup(context)
        }

        context.registerListener(
            com.github.berserkr2k.coreplugin.api.core.lifecycle.ResourceOwner("CombatListener"),
            CombatListener(context._plugin, combat, health, deathMessage, cfgHolder)
        )

        val reloadCoordinator = context.getOptionalService(com.github.berserkr2k.coreplugin.api.core.lifecycle.ReloadCoordinator::class.java)
        
        // Wrap all three reloadables into a single composite reloadable to avoid overwriting maps
        if (health is HealthIndicatorServiceImpl) {
            val compositeReloadable = CombatCompositeReloadable(cfgHolder, dmRepo, health)
            reloadCoordinator?.register("combat", compositeReloadable)
        }
    }


    override fun onDisable(context: FeatureContext) {
        val combat = combatService
        val health = healthIndicatorService
        if (combat is CombatServiceImpl) combat.clear()
        if (health is HealthIndicatorServiceImpl) health.clear()
    }
}

private class CombatCompositeReloadable(
    private val configHolder: CombatConfigHolder,
    private val deathMessageRepo: DeathMessageProvider,
    private val healthIndicator: HealthIndicatorServiceImpl
) : com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable {
    override suspend fun prepare(): Result<Unit> {
        return kotlin.runCatching {
            configHolder.prepare().getOrThrow()
            deathMessageRepo.prepare().getOrThrow()
            healthIndicator.prepare().getOrThrow()
        }
    }

    override suspend fun commit() {
        configHolder.commit()
        deathMessageRepo.commit()
        healthIndicator.commit()
    }
}
