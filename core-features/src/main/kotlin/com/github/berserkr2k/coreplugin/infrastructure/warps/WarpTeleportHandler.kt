package com.github.berserkr2k.coreplugin.infrastructure.warps

import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.message.PlaceholderContext
import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler
import com.github.berserkr2k.coreplugin.api.core.scheduler.Task
import com.github.berserkr2k.coreplugin.api.core.state.PlayerStateService
import com.github.berserkr2k.coreplugin.api.core.state.StateContainer
import com.github.berserkr2k.coreplugin.api.core.state.StateContainerType
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class WarpStateContainer(
    val cooldowns: ConcurrentHashMap<String, Long> = ConcurrentHashMap(),
    var activeWarmup: Task? = null
) : StateContainer

val WARP_STATE = StateContainerType { WarpStateContainer() }

internal class WarpTeleportHandler(
    private val messageService: MessageService,
    private val regionTaskScheduler: RegionTaskScheduler,
    private val stateService: PlayerStateService
) : Listener {

    private fun getWarpState(uuid: UUID): WarpStateContainer =
        stateService.getContainer(uuid, WARP_STATE)

    fun recordCooldown(playerUuid: UUID, warpName: String, cooldownSeconds: Int) {
        if (cooldownSeconds <= 0) return
        val expireTime = System.currentTimeMillis() + (cooldownSeconds * 1000L)
        getWarpState(playerUuid).cooldowns[warpName.lowercase()] = expireTime
    }

    fun handleTeleportRequest(player: Player, warp: WarpConfig) {
        if (warp.permission.isNotEmpty() && !player.hasPermission(warp.permission)) {
            messageService.send(player, WarpMessages.NO_PERMISSION, PlaceholderContext.of("name" to warp.name))
            return
        }

        val now = System.currentTimeMillis()
        val warpState = getWarpState(player.uniqueId)
        if (!player.hasPermission("core.warps.bypass.cooldown")) {
            val exp = warpState.cooldowns[warp.name.lowercase()]
            if (exp != null && exp > now) {
                val remaining = (exp - now + 999) / 1000
                messageService.send(player, WarpMessages.COOLDOWN_ACTIVE, PlaceholderContext.of("time" to remaining.toString()))
                return
            }
        }

        val warmup = warp.warmupSeconds
        if (warmup > 0 && !player.hasPermission("core.warps.bypass.warmup")) {
            warpState.activeWarmup?.cancel()
            warpState.activeWarmup = null
            messageService.send(player, WarpMessages.WARMUP, PlaceholderContext.of("time" to warmup.toString()))

            val task = regionTaskScheduler.runDelayedAtEntity(player, Runnable {
                getWarpState(player.uniqueId).activeWarmup = null
                performTeleport(player, warp)
            }, warmup * 20L)
            warpState.activeWarmup = task
        } else {
            performTeleport(player, warp)
        }
    }

    private fun performTeleport(player: Player, warp: WarpConfig) {
        val world = Bukkit.getWorld(warp.world)
        if (world == null) {
            messageService.send(player, WarpMessages.WORLD_NOT_LOADED, PlaceholderContext.of("world" to warp.world))
            return
        }

        val loc = Location(world, warp.x, warp.y, warp.z, warp.yaw, warp.pitch)
        player.teleportAsync(loc).thenAccept { success ->
            regionTaskScheduler.runAtLocation(loc, Runnable {
                if (!player.isOnline) return@Runnable
                if (success) {
                    messageService.send(player, WarpMessages.SUCCESS, PlaceholderContext.of("name" to warp.name))
                    player.playSound(loc, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 1.0f)
                    recordCooldown(player.uniqueId, warp.name, warp.cooldownSeconds)
                } else {
                    messageService.send(player, WarpMessages.TELEPORT_FAILED)
                }
            })
        }
    }

    private fun cancelWarmup(player: Player, messageKey: WarpMessages) {
        val warpState = getWarpState(player.uniqueId)
        val task = warpState.activeWarmup ?: return
        task.cancel()
        warpState.activeWarmup = null
        messageService.send(player, messageKey)
    }

    @EventHandler
    fun onPlayerMove(event: PlayerMoveEvent) {
        val player = event.player
        if (getWarpState(player.uniqueId).activeWarmup == null) return
        val from = event.from
        val to = event.to
        if (from.blockX != to.blockX || from.blockY != to.blockY || from.blockZ != to.blockZ) {
            cancelWarmup(player, WarpMessages.CANCELLED_MOVEMENT)
        }
    }

    @EventHandler
    fun onPlayerDamage(event: EntityDamageEvent) {
        val player = event.entity as? Player ?: return
        if (getWarpState(player.uniqueId).activeWarmup != null) {
            cancelWarmup(player, WarpMessages.CANCELLED_DAMAGE)
        }
    }

    @EventHandler
    fun onPlayerQuit(event: PlayerQuitEvent) {
        val warpState = getWarpState(event.player.uniqueId)
        warpState.activeWarmup?.cancel()
        warpState.activeWarmup = null
    }
}
