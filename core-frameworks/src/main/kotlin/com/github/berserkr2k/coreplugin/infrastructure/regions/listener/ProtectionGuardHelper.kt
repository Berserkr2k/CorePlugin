package com.github.berserkr2k.coreplugin.infrastructure.regions.listener

import com.github.berserkr2k.coreplugin.api.core.message.MessageKey
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.framework.regions.RegionFlags
import com.github.berserkr2k.coreplugin.api.framework.regions.RegionQueryContext
import com.github.berserkr2k.coreplugin.infrastructure.regions.WorldIndexRegistry
import com.github.berserkr2k.coreplugin.infrastructure.regions.service.RegionManager
import org.bukkit.Location
import org.bukkit.entity.Boss
import org.bukkit.entity.Enemy
import org.bukkit.entity.Entity
import org.bukkit.entity.Ghast
import org.bukkit.entity.Monster
import org.bukkit.entity.Phantom
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.entity.Shulker
import org.bukkit.entity.Slime

internal class ProtectionGuardHelper(
    val regionManager: RegionManager,
    val messageService: MessageService
) {
    private val resolver = regionManager.resolver

    fun playerContext(player: Player): RegionQueryContext =
        RegionQueryContext(player, player.gameMode, player.hasPermission("core.region.bypass"))

    fun anonymousContext(): RegionQueryContext = RegionQueryContext(null, null, false)

    fun isAllowed(location: Location, flag: Long, context: RegionQueryContext = anonymousContext()): Boolean {
        val worldIndex = WorldIndexRegistry.getIndex(location.world.uid)
        return resolver.isActionAllowed(worldIndex, location.blockX, location.blockY, location.blockZ, flag, context)
    }

    fun isAllowed(location: Location, flag: Long, player: Player): Boolean =
        isAllowed(location, flag, playerContext(player))

    fun notifyDenied(player: Player, flag: Long, key: MessageKey) {
        if (shouldSendMessage(flag)) {
            messageService.send(player, key)
        }
    }

    fun shouldSendMessage(flag: Long): Boolean {
        val category = RegionFlags.getCategoryOfFlag(flag) ?: return true
        val config = regionManager.config
        return when (category) {
            "COMBAT" -> config.enableCombatMessages
            "BUILDING", "ENVIRONMENT" -> config.enableWorldMessages
            "INTERACTIONS" -> config.enableInteractionMessages
            "ENTITIES" -> config.enableEntityMessages
            else -> true
        }
    }

    fun extractPlayerDamager(damager: Entity): Player? = when (damager) {
        is Player -> damager
        is Projectile -> damager.shooter as? Player
        else -> null
    }

    fun isHostile(entity: Entity): Boolean =
        entity is Monster ||
            entity is Enemy ||
            entity is Slime ||
            entity is Ghast ||
            entity is Phantom ||
            entity is Shulker ||
            entity is Boss ||
            entity.javaClass.simpleName.contains("Dragon") ||
            entity.javaClass.simpleName.contains("Wither")
}
