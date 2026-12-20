package com.github.berserkr2k.coreplugin.infrastructure.mechanics.combat

import com.github.berserkr2k.coreplugin.api.feature.combat.CombatService
import com.github.berserkr2k.coreplugin.api.feature.combat.HealthIndicatorService
import com.github.berserkr2k.coreplugin.api.feature.combat.DeathMessageService
import org.bukkit.entity.Player
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Entity
import org.bukkit.entity.EntityType
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.plugin.Plugin

class CombatListener(
    private val plugin: Plugin,
    private val combatService: CombatService,
    private val healthIndicatorService: HealthIndicatorService,
    private val deathMessageService: DeathMessageService,
    private val configHolder: CombatConfigHolder
) : Listener {

    @EventHandler(priority = EventPriority.LOWEST)
    fun onPlayerJoin(event: PlayerJoinEvent) {
        if (configHolder.config.disableJoinMessages) {
            event.joinMessage(null)
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onPlayerQuit(event: PlayerQuitEvent) {
        if (configHolder.config.disableQuitMessages) {
            event.quitMessage(null)
        }
        combatService.removeTracking(event.player.uniqueId)
    }

    @EventHandler(priority = EventPriority.NORMAL)
    fun onPlayerDeath(event: PlayerDeathEvent) {
        if (!configHolder.config.disableDeathMessages) {
            return
        }
        event.deathMessage(null)

        val victim = event.entity
        val lastDamageEvent = victim.lastDamageCause
        val cause = lastDamageEvent?.cause ?: org.bukkit.event.entity.EntityDamageEvent.DamageCause.CUSTOM

        // Retrieve killer from Bukkit or fallback to CombatService tracking within configured window
        var killerEntity: Entity? = victim.killer
        var isPlayerKiller = killerEntity is Player

        if (killerEntity == null) {
            val lastEntry = combatService.getLastCombatEntry(victim.uniqueId)
            if (lastEntry != null && System.currentTimeMillis() - lastEntry.timestamp <= configHolder.config.combatTagDurationMs) {
                killerEntity = org.bukkit.Bukkit.getPlayer(lastEntry.attacker)
                isPlayerKiller = true
            }
        }

        if (killerEntity == null && lastDamageEvent is EntityDamageByEntityEvent) {
            killerEntity = getAttackingEntity(lastDamageEvent.damager)
            isPlayerKiller = killerEntity is Player
        }

        val killerName = when (killerEntity) {
            is Player -> killerEntity.name
            is Entity -> getSpanishEntityName(killerEntity.type)
            else -> null
        }

        val formatted = deathMessageService.buildMessage(
            victimName = victim.name,
            killerName = killerName,
            isPlayerKiller = isPlayerKiller,
            cause = cause
        )

        event.deathMessage(formatted)

        // Prune the deceased player tracking records immediately
        combatService.removeTracking(victim.uniqueId)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onEntityDamage(event: EntityDamageByEntityEvent) {
        val victim = event.entity as? LivingEntity ?: return
        val attacker = getAttackingPlayer(event.damager) ?: return

        // 1. Record hit in CombatService (every valid hit)
        combatService.recordHit(victim.uniqueId, attacker.uniqueId)

        // 2. Health Indicator Check
        // Only show indicator for actual weapons (melee player hit, or projectile abstract arrow weapon)
        val isWeapon = event.damager is Player || event.damager is org.bukkit.entity.AbstractArrow
        if (isWeapon) {
            val isLethal = victim.health - event.finalDamage <= 0.0
            val isPlayer = victim is Player
            val targetName = if (isPlayer) {
                victim.name
            } else {
                val customName = victim.customName()
                if (customName != null) {
                    net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(customName)
                } else {
                    victim.type.name.split("_")
                        .joinToString(" ") { it.lowercase().replaceFirstChar { char -> char.uppercase() } }
                }
            }

            val isDebug = configHolder.config.debug
            if (isDebug) {
                plugin.logger.info("[CombatDebug] Damage Event: Attacker=${attacker.name}, Victim=${victim.type.name}, " +
                        "VictimHealthBefore=${victim.health}, FinalDamage=${event.finalDamage}, isLethal=$isLethal")
            }

            victim.scheduler.runDelayed(plugin, { _ ->
                if (isDebug) {
                    plugin.logger.info("[CombatDebug] Delayed Task (1 tick later): Victim=${victim.type.name}, " +
                            "VictimHealthAfter=${victim.health}, isValid=${victim.isValid}, isDead=${victim.isDead}")
                }
                if (!isLethal && victim.isValid && !victim.isDead) {
                    healthIndicatorService.showHealth(attacker, victim)
                } else {
                    healthIndicatorService.showLethal(attacker, targetName, isPlayer)
                }
            }, null, 1L)
        }
    }

    private fun getAttackingEntity(damager: Entity): Entity? {
        if (damager is org.bukkit.entity.Projectile) {
            val shooter = damager.shooter
            if (shooter is Entity) return shooter
        }
        return damager
    }

    private fun getAttackingPlayer(damager: Entity): Player? {
        if (damager is Player) return damager
        if (damager is org.bukkit.entity.Projectile) {
            if (damager is org.bukkit.entity.AbstractArrow) {
                return damager.shooter as? Player
            }
        }
        return null
    }

    private fun getSpanishEntityName(type: EntityType): String {
        return when (type) {
            EntityType.ZOMBIE -> "Zombi"
            EntityType.SKELETON -> "Esqueleto"
            EntityType.CREEPER -> "Creeper"
            EntityType.SPIDER -> "Araña"
            EntityType.CAVE_SPIDER -> "Araña de Cueva"
            EntityType.ENDERMAN -> "Enderman"
            EntityType.WITHER_SKELETON -> "Esqueleto Wither"
            EntityType.PIGLIN -> "Piglin"
            EntityType.PIGLIN_BRUTE -> "Piglin Brutal"
            EntityType.ZOMBIFIED_PIGLIN -> "Piglin Zombificado"
            EntityType.BLAZE -> "Blaze"
            EntityType.GHAST -> "Ghast"
            EntityType.MAGMA_CUBE -> "Cubo de Magma"
            EntityType.SLIME -> "Slime"
            EntityType.WITCH -> "Bruja"
            EntityType.EVOKER -> "Invocador"
            EntityType.VINDICATOR -> "Vindicador"
            EntityType.PILLAGER -> "Saqueador"
            EntityType.RAVAGER -> "Devastador"
            EntityType.WITHER -> "Wither"
            EntityType.ENDER_DRAGON -> "Dragón del End"
            EntityType.WARDEN -> "Warden"
            EntityType.IRON_GOLEM -> "Gólem de Hierro"
            EntityType.WOLF -> "Lobo"
            else -> type.name.split("_")
                .joinToString(" ") { it.lowercase().replaceFirstChar { c -> c.uppercase() } }
        }
    }
}
