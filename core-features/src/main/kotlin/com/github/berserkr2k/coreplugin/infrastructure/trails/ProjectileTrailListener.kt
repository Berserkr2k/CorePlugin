package com.github.berserkr2k.coreplugin.infrastructure.trails

import com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.ProjectileLaunchEvent
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.bukkit.util.Vector

class ProjectileTrailListener(
    private val plugin: Plugin,
    private val trailManager: ProjectileTrailManager,
    private val taskScheduler: TaskScheduler
) : Listener {

    private val trailKey = NamespacedKey(plugin, "projectile_trail_id")

    private class FlightState(var prevLoc: Location, var angle: Double = 0.0, var tick: Int = 0)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onProjectileLaunch(event: ProjectileLaunchEvent) {
        val proj = event.entity
        if (proj !is AbstractArrow) return

        val shooter = proj.shooter as? Player
        val config = resolveTrailConfig(proj, shooter) ?: return
        val state = FlightState(proj.location.clone())

        proj.scheduler.runAtFixedRate(plugin, { task ->
            if (!tickProjectile(proj, shooter, config, state)) {
                task.cancel()
            }
        }, null, 1L, 1L)
    }

    private fun resolveTrailConfig(proj: Projectile, shooter: Player?): TrailConfig? {
        val pdcTrailId = proj.persistentDataContainer.get(trailKey, PersistentDataType.STRING)
        var playerTrailId = shooter?.let { trailManager.getActiveTrail(it.uniqueId) }

        if (shooter != null && playerTrailId != null) {
            val playerConfig = trailManager.trails[playerTrailId.lowercase()]
            if (playerConfig != null && !shooter.hasPermission(playerConfig.permission)) {
                trailManager.savePlayerTrail(shooter.uniqueId, null)
                playerTrailId = null
            }
        }

        val finalTrailId = pdcTrailId ?: playerTrailId ?: return null
        return trailManager.trails[finalTrailId.lowercase()]
    }

    private fun tickProjectile(proj: Projectile, shooter: Player?, config: TrailConfig, state: FlightState): Boolean {
        if (!proj.isValid || proj.isDead || proj.isOnGround || proj.location.y < proj.world.minHeight - 64.0 || state.tick > 600) {
            return false
        }

        state.tick++
        if (!checkConditions(shooter, proj, config.conditions)) return true

        val velocity = proj.velocity
        val velLength = velocity.length()
        val interval = trailManager.getDynamicInterval(config.baseInterval, velLength)
        if (state.tick % interval != 0) return true

        val activeCount = computeActiveCount(config, state.tick, interval)
        if (activeCount == 0) return true

        emitInterpolatedSamples(state, proj.location, velocity, velLength, config, activeCount)
        return true
    }

    private fun computeActiveCount(config: TrailConfig, tickCounter: Int, interval: Int): Int {
        if (!config.emissionMode.equals("BURST", ignoreCase = true)) {
            return config.particleCount
        }
        return if (tickCounter % (config.burstEvery * interval) == 0) config.burstCount else 0
    }

    private fun emitInterpolatedSamples(
        state: FlightState,
        currLoc: Location,
        velocity: Vector,
        velLength: Double,
        config: TrailConfig,
        activeCount: Int
    ) {
        val pPrev = state.prevLoc
        val currentAngle = state.angle
        state.prevLoc = currLoc
        state.angle += velLength * config.spiralSpeed

        val dir = if (velLength > 0.001) velocity.normalize() else Vector(0.0, 1.0, 0.0)
        val temp = if (Math.abs(dir.x) < 0.9) Vector(1.0, 0.0, 0.0) else Vector(0.0, 1.0, 0.0)
        val v = dir.getCrossProduct(temp).normalize()
        val w = dir.getCrossProduct(v).normalize()

        val dx = currLoc.x - pPrev.x
        val dy = currLoc.y - pPrev.y
        val dz = currLoc.z - pPrev.z
        val dist = Math.sqrt(dx * dx + dy * dy + dz * dz)

        if (dist < 0.05) {
            TrailParticleRenderer.spawnAt(TrailSample(currLoc.world, currLoc.x, currLoc.y, currLoc.z, currentAngle, v, w, velLength), config, activeCount)
            return
        }

        val steps = Math.max(1, (dist * config.density).toInt())
        for (i in 0 until steps) {
            val fraction = i.toDouble() / steps
            val sample = TrailSample(
                world = currLoc.world,
                x = pPrev.x + dx * fraction,
                y = pPrev.y + dy * fraction,
                z = pPrev.z + dz * fraction,
                angle = currentAngle + (dist * fraction * config.spiralSpeed),
                v = v,
                w = w,
                velLength = velLength
            )
            TrailParticleRenderer.spawnAt(sample, config, activeCount)
        }
    }

    private fun checkConditions(shooter: Player?, proj: Projectile, conditions: List<String>): Boolean {
        if (conditions.isEmpty()) return true
        return conditions.all { cond ->
            when (cond.uppercase()) {
                "SNEAKING" -> shooter?.isSneaking == true
                "IN_WATER" -> proj.location.block.isLiquid
                "ON_FIRE" -> proj.fireTicks > 0
                "GLIDING" -> shooter?.isGliding == true
                else -> true
            }
        }
    }
}
