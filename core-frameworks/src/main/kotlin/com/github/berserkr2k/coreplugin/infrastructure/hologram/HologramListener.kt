package com.github.berserkr2k.coreplugin.infrastructure.hologram

import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.Plugin

class HologramListener(
    private val plugin: Plugin,
    private val hologramService: HologramService
) : Listener {

    @EventHandler
    fun onPlayerJoin(event: PlayerJoinEvent) {
        hologramService.startTracking(event.player)
    }

    @EventHandler
    fun onPlayerQuit(event: PlayerQuitEvent) {
        hologramService.stopTracking(event.player)
        hologramService.handleQuit(event.player)
    }
}
