package com.github.berserkr2k.coreplugin.bootstrap

import com.github.berserkr2k.coreplugin.CorePlugin
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureContext
import com.github.berserkr2k.coreplugin.infrastructure.anvil.AnvilFeature
import com.github.berserkr2k.coreplugin.infrastructure.chairs.ChairFeature
import com.github.berserkr2k.coreplugin.infrastructure.chat.ChatFeature
import com.github.berserkr2k.coreplugin.infrastructure.combat.CombatFeature
import com.github.berserkr2k.coreplugin.infrastructure.economy.EconomyFeature
import com.github.berserkr2k.coreplugin.infrastructure.hologram.HologramFeature
import com.github.berserkr2k.coreplugin.infrastructure.kits.KitFeature
import com.github.berserkr2k.coreplugin.infrastructure.leaderboard.LeaderboardFeature
import com.github.berserkr2k.coreplugin.infrastructure.lifecycle.FeatureManager
import com.github.berserkr2k.coreplugin.infrastructure.regions.RegionFeature
import com.github.berserkr2k.coreplugin.infrastructure.scoreboard.ScoreboardFeature
import com.github.berserkr2k.coreplugin.infrastructure.shop.ShopFeature
import com.github.berserkr2k.coreplugin.infrastructure.spawn.SpawnFeature
import com.github.berserkr2k.coreplugin.infrastructure.tablist.TablistFeature
import com.github.berserkr2k.coreplugin.infrastructure.trails.ProjectileTrailFeature
import com.github.berserkr2k.coreplugin.infrastructure.utilitycommands.UtilityFeature
import com.github.berserkr2k.coreplugin.infrastructure.warps.WarpFeature

object FeatureRegistryBootstrap {
    fun initialize(plugin: CorePlugin, services: CoreServices): FeatureManager {
        val context = FeatureContext(
            platform = services.pluginHandle,
            registry = services.registry,
            taskScheduler = services.taskScheduler,
            regionTaskScheduler = services.regionTaskScheduler,
            messageService = services.messageRegistry,
            configService = services.configService,
            databaseService = services.databaseService,
            _plugin = plugin
        )

        val manager = FeatureManager(context, services.globalConfig.features)
        services.reloadCoordinator.featureManager = manager

        listOf(
            RegionFeature(),
            TablistFeature(),
            AnvilFeature(),
            ChairFeature(),
            SpawnFeature(),
            WarpFeature(),
            KitFeature(),
            ChatFeature(),
            EconomyFeature(),
            ProjectileTrailFeature(),
            HologramFeature(),
            ScoreboardFeature(),
            UtilityFeature(),
            LeaderboardFeature(),
            ShopFeature(),
            CombatFeature()
        ).forEach(manager::register)

        manager.enableAll()
        return manager
    }
}
