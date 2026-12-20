package com.github.berserkr2k.coreplugin.api.framework.regions.events

import com.github.berserkr2k.coreplugin.api.framework.regions.Region
import org.bukkit.entity.Player
import org.bukkit.event.HandlerList
import org.bukkit.event.player.PlayerEvent

/**
 * Evento de notificación pública disparado cuando un jugador entra a una región.
 */
class PlayerRegionEnterEvent(
    who: Player,
    val region: Region
) : PlayerEvent(who) {

    override fun getHandlers(): HandlerList = HANDLERS

    companion object {
        private val HANDLERS = HandlerList()

        @JvmStatic
        fun getHandlerList(): HandlerList = HANDLERS
    }
}
