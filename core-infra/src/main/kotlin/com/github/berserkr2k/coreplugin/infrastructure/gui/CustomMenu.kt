package com.github.berserkr2k.coreplugin.infrastructure.gui

import com.github.berserkr2k.coreplugin.api.config.ItemConfig
import com.github.berserkr2k.coreplugin.api.core.message.CoreMessages
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.util.SoundResolver
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory
import com.github.berserkr2k.coreplugin.api.framework.menu.Menu
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuClickContext
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuCloseReason
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuConfig
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuItemConfig
import com.github.berserkr2k.coreplugin.common.gui.MenuActionRegistry
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryType
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

class CustomMenu(
    val title: Component,
    val slots: Int,
    private val plugin: Plugin,
    val itemBuilderFactory: ItemBuilderFactory,
    val messageService: MessageService
) {
    val inventory: Inventory = Bukkit.createInventory(null, slots, title)
    private val clickHandlers = ConcurrentHashMap<Int, (MenuClickContext) -> Unit>()
    val interactableSlots = ConcurrentHashMap.newKeySet<Int>()
    var onCloseWithReason: ((Player, MenuCloseReason) -> Unit)? = null
    private val localActions = ConcurrentHashMap<String, (MenuClickContext) -> Unit>()

    var currentPage: Int = 0
    var totalPages: Int = 1
    private var pageRedrawer: (() -> Unit)? = null

    fun setPageRedrawer(redrawer: () -> Unit) {
        this.pageRedrawer = redrawer
    }

    fun nextPage() {
        if (currentPage < totalPages - 1) {
            currentPage++
            pageRedrawer?.invoke()
        }
    }

    fun previousPage() {
        if (currentPage > 0) {
            currentPage--
            pageRedrawer?.invoke()
        }
    }

    fun registerLocalAction(actionName: String, handler: (MenuClickContext) -> Unit) {
        localActions[actionName.lowercase()] = handler
    }

    fun getActionHandler(actionName: String): ((MenuClickContext) -> Unit)? {
        localActions[actionName.lowercase()]?.let { return it }
        val global = MenuActionRegistry.getAction(actionName) ?: return null
        return { context ->
            val event = InventoryClickEvent(
                context.player.openInventory,
                InventoryType.SlotType.CONTAINER,
                context.slot,
                context.clickType,
                context.action
            )
            global(context.player, event)
        }
    }

    fun setItem(slot: Int, item: ItemStack, onClick: ((MenuClickContext) -> Unit)? = null) {
        if (slot !in 0 until slots) return
        inventory.setItem(slot, item)
        if (onClick != null) clickHandlers[slot] = onClick else clickHandlers.remove(slot)
    }

    fun loadFromConfig(config: MenuConfig, placeholders: Map<String, String> = emptyMap(), ignoreSlots: List<Int> = emptyList()) {
        if (config.filler.enabled) {
            val fillerItem = config.filler.item.toItemStack(itemBuilderFactory)
            for (i in 0 until slots) {
                if (i !in ignoreSlots) setItem(i, fillerItem.clone())
            }
        }
        config.items.values.forEach { menuItemConfig ->
            val itemStack = applyPlaceholders(menuItemConfig.item, placeholders).toItemStack(itemBuilderFactory)
            menuItemConfig.slots.forEach { slot ->
                if (slot in 0 until slots) {
                    setItem(slot, itemStack.clone()) { ctx -> handleConfigItemClick(menuItemConfig, ctx) }
                }
            }
        }
    }

    private fun handleConfigItemClick(menuItemConfig: MenuItemConfig, context: MenuClickContext) {
        val player = context.player
        val permission = menuItemConfig.permission
        if (permission != null && !player.hasPermission(permission)) {
            messageService.send(player, CoreMessages.NO_PERMISSION)
            return
        }
        menuItemConfig.sound?.let { player.playSound(player.location, SoundResolver.resolve(it), 1.0f, 1.0f) }
        menuItemConfig.action?.let { getActionHandler(it)?.invoke(context) }
    }

    private fun applyPlaceholders(config: ItemConfig, placeholders: Map<String, String>): ItemConfig {
        if (placeholders.isEmpty()) return config
        val display = config.displayName?.let { raw -> placeholders.entries.fold(raw) { acc, (k, v) -> acc.replace(k, v) } }
        val processedLore = config.lore.map { line -> placeholders.entries.fold(line) { acc, (k, v) -> acc.replace(k, v) } }
        return config.copy(displayName = display, lore = processedLore)
    }

    fun open(player: Player, menu: Menu) {
        player.openInventory(inventory)
        MenuManager.registerActiveMenu(inventory, this, player, MenuSessionImpl(player, menu))
    }

    fun refresh(player: Player) = player.updateInventory()

    fun handleInventoryClick(event: InventoryClickEvent) {
        event.isCancelled = true
        val player = event.whoClicked as? Player ?: return
        val handler = clickHandlers[event.rawSlot] ?: return
        handler(MenuClickContext(player, event.click, event.action, event.rawSlot, event.currentItem, event.cursor))
    }

    fun <T> placeDynamicItems(
        config: MenuConfig,
        items: List<T>,
        getGuiSlot: (T) -> Int,
        startSlot: Int = 10,
        render: (T, Int) -> Unit
    ) {
        val occupiedSlots = config.items.values.flatMapTo(mutableSetOf()) { it.slots }
        val placedSlots = mutableSetOf<Int>()

        items.forEach { item ->
            val suggested = getGuiSlot(item)
            if (suggested in 0 until slots) {
                if (suggested !in occupiedSlots) {
                    placedSlots.add(suggested)
                    render(item, suggested)
                } else {
                    plugin.logger.warning("Dynamic item fixed slot $suggested collides with config items in menu!")
                }
            }
        }

        var nextFree = startSlot
        items.forEach { item ->
            if (getGuiSlot(item) !in 0 until slots) {
                while (nextFree in occupiedSlots || nextFree in placedSlots) nextFree++
                if (nextFree !in 0 until slots) return@forEach
                placedSlots.add(nextFree)
                render(item, nextFree)
            }
        }
    }

    fun <T> placePaginatedItems(
        config: MenuConfig,
        items: List<T>,
        previousPageItem: ItemStack,
        nextPageItem: ItemStack,
        render: (T, Int) -> Unit
    ) {
        val dynamicSlots = resolveDynamicSlots(config)
        if (dynamicSlots.isEmpty()) return
        totalPages = maxOf(1, ceil(items.size.toDouble() / dynamicSlots.size).toInt())

        val redraw = {
            clearPaginatedSlots(config, dynamicSlots)
            val start = currentPage * dynamicSlots.size
            val end = minOf(start + dynamicSlots.size, items.size)
            if (start < items.size) {
                items.subList(start, end).forEachIndexed { idx, item -> render(item, dynamicSlots[idx]) }
            }
            placeNavButton(config.previousPageSlot, currentPage > 0, previousPageItem) { previousPage() }
            placeNavButton(config.nextPageSlot, currentPage < totalPages - 1, nextPageItem) { nextPage() }
        }
        setPageRedrawer(redraw)
        redraw()
    }

    private fun resolveDynamicSlots(config: MenuConfig): List<Int> = config.dynamicSlots.ifEmpty {
        val occupied = config.items.values.flatMapTo(mutableSetOf()) { it.slots }
        (0 until slots).filter { it !in occupied && it != config.previousPageSlot && it != config.nextPageSlot }
    }

    private fun clearPaginatedSlots(config: MenuConfig, dynamicSlots: List<Int>) {
        val empty = ItemStack(Material.AIR)
        dynamicSlots.forEach { setItem(it, empty.clone(), null) }
        config.previousPageSlot?.takeIf { it in 0 until slots }?.let { setItem(it, empty.clone(), null) }
        config.nextPageSlot?.takeIf { it in 0 until slots }?.let { setItem(it, empty.clone(), null) }
    }

    private fun placeNavButton(slot: Int?, visible: Boolean, item: ItemStack, action: () -> Unit) {
        if (slot != null && slot in 0 until slots && visible) {
            setItem(slot, item) { action() }
        }
    }
}
