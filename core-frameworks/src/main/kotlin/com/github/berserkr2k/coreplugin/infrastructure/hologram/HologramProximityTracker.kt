package com.github.berserkr2k.coreplugin.infrastructure.hologram

import com.github.berserkr2k.coreplugin.api.core.lifecycle.LifecycleTracker
import com.github.berserkr2k.coreplugin.api.core.lifecycle.ResourceOwner
import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler
import com.github.berserkr2k.coreplugin.api.core.scheduler.Task
import org.bukkit.Bukkit
import org.bukkit.entity.Interaction
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

internal class HologramProximityTracker(
    private val activeHolograms: ConcurrentHashMap<String, ModernHologram>,
    private val regionTaskScheduler: RegionTaskScheduler
) : Listener {

    private val playerTrackingTasks = ConcurrentHashMap<Player, Task>()

    @Volatile
    private var lifecycleTracker: LifecycleTracker? = null

    fun onFeatureEnabled(tracker: LifecycleTracker) {
        this.lifecycleTracker = tracker
        startTrackingOnlinePlayers()
    }

    fun startTrackingOnlinePlayers() {
        Bukkit.getOnlinePlayers().forEach { player ->
            startTracking(player)
        }
    }

    fun startTracking(player: Player) {
        stopTracking(player)
        val task = regionTaskScheduler.runTimerAtEntity(player, Runnable {
            activeHolograms.values.forEach { holo ->
                val dist = holo.renderDistance.toDouble()
                val inRange = player.world == holo.location.world && player.location.distanceSquared(holo.location) <= dist * dist
                val isViewing = holo.viewers.contains(player.uniqueId)
                if (inRange && !isViewing) {
                    holo.showTo(player)
                } else if (!inRange && isViewing) {
                    holo.hideFrom(player)
                }
            }
        }, 20L, 20L)
        playerTrackingTasks[player] = task
        lifecycleTracker?.registerTask(ResourceOwner("HologramPlayerProximityScan[${player.name}]"), task)
    }

    fun stopTracking(player: Player) {
        val task = playerTrackingTasks.remove(player) ?: return
        task.cancel()
        lifecycleTracker?.unregisterTask(task)
    }

    fun handleQuit(player: Player) {
        activeHolograms.values.forEach { holo ->
            holo.viewers.remove(player.uniqueId)
        }
    }

    fun shutdown() {
        playerTrackingTasks.values.forEach { it.cancel() }
        playerTrackingTasks.clear()
    }

    @EventHandler
    fun onPlayerInteractEntity(event: PlayerInteractEntityEvent) {
        val clicked = event.rightClicked
        if (clicked is Interaction) {
            val actionCmd = findClickAction(clicked.uniqueId) ?: return
            executeClickCommand(event.player, actionCmd)
        }
    }

    @EventHandler
    fun onEntityDamageByEntity(event: EntityDamageByEntityEvent) {
        val clicked = event.entity
        val damager = event.damager
        if (clicked is Interaction && damager is Player) {
            val actionCmd = findClickAction(clicked.uniqueId) ?: return
            executeClickCommand(damager, actionCmd)
            event.isCancelled = true
        }
    }

    private fun findClickAction(uuid: UUID): String? {
        for (holo in activeHolograms.values) {
            for ((lineIndex, interaction) in holo.interactionEntities) {
                if (interaction.uniqueId == uuid) {
                    return holo.clickCommands[lineIndex + 1]
                }
            }
        }
        return null
    }

    private fun executeClickCommand(player: Player, cmd: String) {
        regionTaskScheduler.runAtLocation(player.location) {
            val parsedCmd = cmd.replace("%player%", player.name)
            player.performCommand(parsedCmd)
        }
    }
}
