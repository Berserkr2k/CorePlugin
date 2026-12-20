package com.github.berserkr2k.coreplugin.api.feature.combat

import org.bukkit.entity.Player
import org.bukkit.entity.LivingEntity

interface HealthIndicatorService {
    fun showHealth(
        viewer: Player,
        target: LivingEntity
    )
    fun showLethal(
        viewer: Player,
        targetName: String,
        isPlayer: Boolean
    )
}
