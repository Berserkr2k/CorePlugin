package com.github.berserkr2k.coreplugin.infrastructure.gui

import com.github.berserkr2k.coreplugin.api.framework.menu.MenuCloseReason
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuSession
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryAction
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.Inventory
import org.bukkit.plugin.Plugin
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

object MenuManager : Listener {
    private val activeMenus = ConcurrentHashMap<Inventory, CustomMenu>()
    private val activeSessions = ConcurrentHashMap<UUID, MenuSession>()

    fun registerActiveMenu(inventory: Inventory, menu: CustomMenu, player: Player, session: MenuSession) {
        activeMenus[inventory] = menu
        activeSessions[player.uniqueId] = session
    }

    fun getSession(player: Player): MenuSession? = activeSessions[player.uniqueId]

    fun init(plugin: Plugin) {
        plugin.server.pluginManager.registerEvents(this, plugin)
    }

    fun shutdown() {
        activeMenus.clear()
        activeSessions.clear()
    }

    @EventHandler
    fun onInventoryClick(event: InventoryClickEvent) {
        val inventory = event.inventory
        val menu = activeMenus[inventory] ?: return
        if (event.whoClicked !is Player || event.rawSlot < 0) return

        if (isBlockedAction(event, inventory.size, menu)) {
            event.isCancelled = true
            return
        }

        if (event.rawSlot < inventory.size) {
            handleTopInventoryClick(event, menu)
        } else {
            event.isCancelled = event.isShiftClick
        }
    }

    private fun isBlockedAction(event: InventoryClickEvent, topSize: Int, menu: CustomMenu): Boolean =
        when (event.action) {
            InventoryAction.COLLECT_TO_CURSOR,
            InventoryAction.MOVE_TO_OTHER_INVENTORY -> true
            InventoryAction.HOTBAR_SWAP,
            InventoryAction.HOTBAR_MOVE_AND_READD ->
                event.rawSlot < topSize && !menu.interactableSlots.contains(event.rawSlot)
            else -> false
        }

    private fun handleTopInventoryClick(event: InventoryClickEvent, menu: CustomMenu) {
        if (menu.interactableSlots.contains(event.rawSlot)) {
            event.isCancelled = false
        } else {
            event.isCancelled = true
            menu.handleInventoryClick(event)
        }
    }

    @EventHandler
    fun onInventoryDrag(event: InventoryDragEvent) {
        val inventory = event.inventory
        val menu = activeMenus[inventory] ?: return
        if (event.rawSlots.any { it < inventory.size && !menu.interactableSlots.contains(it) }) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onInventoryClose(event: InventoryCloseEvent) {
        val player = event.player as? Player ?: return
        val menu = activeMenus.remove(event.inventory) ?: return
        activeSessions.remove(player.uniqueId)
        val mappedReason = runCatching {
            when (event.reason) {
                InventoryCloseEvent.Reason.PLAYER -> MenuCloseReason.PLAYER
                InventoryCloseEvent.Reason.PLUGIN -> MenuCloseReason.PLUGIN
                else -> MenuCloseReason.UNKNOWN
            }
        }.getOrDefault(MenuCloseReason.UNKNOWN)
        menu.onCloseWithReason?.invoke(player, mappedReason)
    }

    @EventHandler
    fun onPlayerQuit(event: PlayerQuitEvent) {
        activeSessions.remove(event.player.uniqueId)
    }
}
