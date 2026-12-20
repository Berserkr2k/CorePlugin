package com.github.berserkr2k.coreplugin.infrastructure.regions.listener

import com.github.berserkr2k.coreplugin.api.framework.regions.RegionFlags
import com.github.berserkr2k.coreplugin.infrastructure.regions.RegionMessages
import org.bukkit.entity.Ambient
import org.bukkit.entity.Animals
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Fish
import org.bukkit.entity.GlowItemFrame
import org.bukkit.entity.ItemFrame
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.CreatureSpawnEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.vehicle.VehicleCreateEvent
import org.bukkit.event.vehicle.VehicleDamageEvent
import org.bukkit.event.vehicle.VehicleEnterEvent

internal class EntityProtectionListener(
    private val guard: ProtectionGuardHelper
) : Listener {

    @EventHandler
    fun onEntityDamageByEntity(event: EntityDamageByEntityEvent) {
        val victim = event.entity
        when {
            victim is Player -> handlePlayerDamage(event, victim)
            victim is Animals || victim is Ambient || victim is Fish ->
                handleProtectedEntityDamage(event, RegionFlags.DAMAGE_ANIMALS, RegionMessages.NO_DAMAGE_ANIMALS)
            guard.isHostile(victim) -> handleProtectedEntityDamage(event, RegionFlags.MOB_DAMAGE, null)
            victim is ArmorStand || victim is ItemFrame || victim is GlowItemFrame ->
                handleProtectedEntityDamage(event, RegionFlags.INTERACT, RegionMessages.NO_INTERACT)
        }
    }

    private fun handlePlayerDamage(event: EntityDamageByEntityEvent, victim: Player) {
        val damager = event.damager
        val shooter = if (damager is Projectile) damager.shooter as? Player else damager as? Player
        if (damager !is Projectile && damager !is Player) return
        if (!guard.isAllowed(victim.location, RegionFlags.PVP, victim)) {
            event.isCancelled = true
            shooter?.let { guard.notifyDenied(it, RegionFlags.PVP, RegionMessages.NO_PVP) }
        }
    }

    private fun handleProtectedEntityDamage(
        event: EntityDamageByEntityEvent,
        flag: Long,
        deniedKey: com.github.berserkr2k.coreplugin.api.core.message.MessageKey?
    ) {
        val playerDamager = guard.extractPlayerDamager(event.damager)
        val context = playerDamager?.let(guard::playerContext) ?: guard.anonymousContext()
        if (!guard.isAllowed(event.entity.location, flag, context)) {
            event.isCancelled = true
            if (playerDamager != null && deniedKey != null) {
                guard.notifyDenied(playerDamager, flag, deniedKey)
            }
        }
    }

    @EventHandler
    fun onEntityDamage(event: EntityDamageEvent) {
        val victim = event.entity
        if (victim is Player) {
            val ctx = guard.playerContext(victim)
            if (guard.isAllowed(victim.location, RegionFlags.INVINCIBLE, ctx) ||
                (event.cause == EntityDamageEvent.DamageCause.FALL &&
                    !guard.isAllowed(victim.location, RegionFlags.FALL_DAMAGE, ctx))
            ) {
                event.isCancelled = true
            }
            return
        }

        val flag = when {
            victim is Animals || victim is Ambient || victim is Fish -> RegionFlags.DAMAGE_ANIMALS
            guard.isHostile(victim) -> RegionFlags.MOB_DAMAGE
            else -> return
        }
        if (!guard.isAllowed(victim.location, flag)) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onVehicleCreate(event: VehicleCreateEvent) {
        if (!guard.isAllowed(event.vehicle.location, RegionFlags.VEHICLE_PLACE)) {
            event.vehicle.remove()
        }
    }

    @EventHandler
    fun onVehicleEnter(event: VehicleEnterEvent) {
        val player = event.entered as? Player ?: return
        if (!guard.isAllowed(event.vehicle.location, RegionFlags.USE, player)) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onVehicleDamage(event: VehicleDamageEvent) {
        val attacker = event.attacker as? Player
        val context = attacker?.let(guard::playerContext) ?: guard.anonymousContext()
        if (!guard.isAllowed(event.vehicle.location, RegionFlags.VEHICLE_DESTROY, context)) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onCreatureSpawn(event: CreatureSpawnEvent) {
        if (!guard.isAllowed(event.location, RegionFlags.MOB_SPAWNING)) {
            event.isCancelled = true
        }
    }
}
