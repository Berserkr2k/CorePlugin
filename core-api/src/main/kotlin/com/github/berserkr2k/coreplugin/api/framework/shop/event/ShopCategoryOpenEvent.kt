package com.github.berserkr2k.coreplugin.api.framework.shop.event

import com.github.berserkr2k.coreplugin.api.framework.shop.ShopCategory
import org.bukkit.entity.Player
import org.bukkit.event.Cancellable
import org.bukkit.event.Event
import org.bukkit.event.HandlerList

/**
 * Dispatched when a player opens a shop category GUI.
 */
class ShopCategoryOpenEvent(
    val player: Player,
    val category: ShopCategory
) : Event(), Cancellable {

    private var cancelled = false

    override fun isCancelled(): Boolean = cancelled

    override fun setCancelled(cancel: Boolean) {
        this.cancelled = cancel
    }

    override fun getHandlers(): HandlerList = HANDLERS

    companion object {
        private val HANDLERS = HandlerList()

        @JvmStatic
        fun getHandlerList(): HandlerList = HANDLERS
    }
}
