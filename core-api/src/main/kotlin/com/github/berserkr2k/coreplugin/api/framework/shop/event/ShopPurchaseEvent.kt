package com.github.berserkr2k.coreplugin.api.framework.shop.event

import com.github.berserkr2k.coreplugin.api.framework.shop.ShopCategory
import com.github.berserkr2k.coreplugin.api.framework.shop.ShopEntry
import org.bukkit.entity.Player
import org.bukkit.event.Cancellable
import org.bukkit.event.Event
import org.bukkit.event.HandlerList
import org.bukkit.inventory.ItemStack
import java.math.BigDecimal

/**
 * Dispatched when a player completes a shop purchase.
 */
class ShopPurchaseEvent(
    val player: Player,
    val category: ShopCategory,
    val entry: ShopEntry,
    val quantity: Int,
    val unitPrice: BigDecimal,
    val totalPrice: BigDecimal,
    val taxes: BigDecimal,
    val finalItem: ItemStack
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
