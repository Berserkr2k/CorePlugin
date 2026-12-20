package com.github.berserkr2k.coreplugin.infrastructure.gui

import com.github.berserkr2k.coreplugin.api.framework.menu.*
import com.github.berserkr2k.coreplugin.common.gui.*
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.inventory.InventoryAction
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.Inventory
import com.github.berserkr2k.coreplugin.api.config.ItemConfig
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory
import com.github.berserkr2k.coreplugin.common.ColorUtility
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.message.CoreMessages
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class ButtonImpl(
    override val icon: ItemStack,
    private val clickAction: (MenuClickContext) -> Unit
) : Button {
    override fun onClick(player: Player) {
        val context = MenuClickContext(
            player = player,
            clickType = org.bukkit.event.inventory.ClickType.LEFT,
            action = InventoryAction.NOTHING,
            slot = -1,
            currentItem = icon,
            cursorItem = null
        )
        clickAction(context)
    }

    override fun onClick(player: Player, clickType: org.bukkit.event.inventory.ClickType) {
        val context = MenuClickContext(
            player = player,
            clickType = clickType,
            action = InventoryAction.NOTHING,
            slot = -1,
            currentItem = icon,
            cursorItem = null
        )
        clickAction(context)
    }

    override fun onClick(context: MenuClickContext) {
        clickAction(context)
    }
}

class ButtonBuilderImpl : Button.Builder {
    private var icon: ItemStack? = null
    private var clickAction: (MenuClickContext) -> Unit = { _ -> }

    override fun icon(item: ItemStack): Button.Builder = apply { this.icon = item }
    
    override fun onClick(action: (Player) -> Unit): Button.Builder = apply {
        this.clickAction = { context -> action(context.player) }
    }

    override fun onClick(action: (Player, org.bukkit.event.inventory.ClickType) -> Unit): Button.Builder = apply {
        this.clickAction = { context -> action(context.player, context.clickType) }
    }

    override fun onClickContext(action: (MenuClickContext) -> Unit): Button.Builder = apply {
        this.clickAction = action
    }

    override fun build(): Button {
        val finalIcon = icon ?: throw IllegalStateException("Button must have an icon!")
        return ButtonImpl(finalIcon, clickAction)
    }
}

class MenuSessionImpl(
    val player: Player,
    val menu: Menu
) : MenuSession

class MenuImpl(private val customMenu: CustomMenu) : Menu {
    override fun open(player: Player) {
        check(Bukkit.isPrimaryThread()) { "Menu.open must be called on the primary thread!" }
        customMenu.open(player, this)
    }

    override fun refresh(player: Player) {
        check(Bukkit.isPrimaryThread()) { "Menu.refresh must be called on the primary thread!" }
        customMenu.refresh(player)
    }

    override fun getItem(slot: Int): ItemStack? {
        return customMenu.inventory.getItem(slot)
    }
}

class MenuBuilderImpl(
    private val plugin: Plugin,
    private val itemBuilderFactory: ItemBuilderFactory,
    private val messageService: MessageService
) : MenuBuilder {
    private var title: Component = Component.empty()
    private var slots: Int = 27
    private val buttons = mutableMapOf<Int, Button>()
    private var fillerButton: Button? = null
    private var legacyCloseAction: ((Player) -> Unit)? = null
    private var closeActionWithReason: ((Player, MenuCloseReason) -> Unit)? = null
    private val interactableSlots = mutableSetOf<Int>()
    private val localActions = mutableMapOf<String, (Player) -> Unit>()
    
    private var paginatedRunner: ((CustomMenu) -> Unit)? = null
    private var configLoader: ((CustomMenu) -> Unit)? = null
    private var activeMenu: CustomMenu? = null

    override fun title(title: Component) = apply { this.title = title }
    
    override fun slots(slots: Int) = apply { this.slots = slots }

    override fun rows(rows: Int) = apply { this.slots = rows * 9 }
    
    override fun button(slot: Int, button: Button) = apply {
        this.buttons[slot] = button
        activeMenu?.let { menu ->
            menu.setItem(slot, button.icon) { context ->
                button.onClick(context)
            }
        }
    }
    
    override fun fill(button: Button) = apply { this.fillerButton = button }
    
    override fun closeAction(action: (Player) -> Unit) = apply { this.legacyCloseAction = action }

    override fun closeAction(action: (Player, MenuCloseReason) -> Unit) = apply { this.closeActionWithReason = action }
    
    override fun interactableSlots(slots: Collection<Int>) = apply {
        this.interactableSlots.clear()
        this.interactableSlots.addAll(slots)
    }
    
    override fun registerAction(actionName: String, handler: (Player) -> Unit) = apply {
        this.localActions[actionName.lowercase()] = handler
    }
    
    override fun loadFromConfig(
        config: MenuConfig,
        placeholders: Map<String, String>,
        ignoreSlots: List<Int>
    ) = apply {
        this.configLoader = { customMenu ->
            customMenu.loadFromConfig(config, placeholders, ignoreSlots)
        }
    }
    
    override fun <T> placePaginatedItems(
        config: MenuConfig,
        items: List<T>,
        previousPageItem: ItemConfig,
        nextPageItem: ItemConfig,
        render: (T, Int) -> Unit
    ) = apply {
        this.paginatedRunner = { customMenu ->
            customMenu.placePaginatedItems(config, items, previousPageItem.toItemStack(itemBuilderFactory), nextPageItem.toItemStack(itemBuilderFactory), render)
        }
    }

    private var dynamicRunner: ((CustomMenu) -> Unit)? = null

    override fun <T> placeDynamicItems(
        config: MenuConfig,
        items: List<T>,
        getGuiSlot: (T) -> Int,
        startSlot: Int,
        render: (T, Int) -> Unit
    ) = apply {
        this.dynamicRunner = { customMenu ->
            customMenu.placeDynamicItems(config, items, getGuiSlot, startSlot, render)
        }
    }

    override fun build(): Menu {
        check(Bukkit.isPrimaryThread()) { "MenuBuilder.build must be called on the primary thread!" }
        val customMenu = CustomMenu(title, slots, plugin, itemBuilderFactory, messageService)
        this.activeMenu = customMenu
        
        // 1. Cargar relleno si existe
        fillerButton?.let { filler ->
            for (i in 0 until slots) {
                customMenu.setItem(i, filler.icon.clone()) { context ->
                    filler.onClick(context)
                }
            }
        }

        // 2. Registrar acciones locales
        localActions.forEach { (actionName, handler) ->
            customMenu.registerLocalAction(actionName) { context ->
                handler(context.player)
            }
        }

        // 3. Cargar configuración si existe
        configLoader?.invoke(customMenu)

        // 4. Registrar interactable slots
        customMenu.interactableSlots.addAll(interactableSlots)

        // 5. Cargar botones definidos
        buttons.forEach { (slot, button) ->
            customMenu.setItem(slot, button.icon) { context ->
                button.onClick(context)
            }
        }

        // 6. Cargar paginados si existen
        paginatedRunner?.invoke(customMenu)
        dynamicRunner?.invoke(customMenu)

        // 7. Cargar acción de cierre
        customMenu.onCloseWithReason = { player, reason ->
            closeActionWithReason?.invoke(player, reason)
            legacyCloseAction?.invoke(player)
            this.activeMenu = null
        }

        return MenuImpl(customMenu)
    }
}

class MenuServiceImpl(
    private val plugin: Plugin,
    private val itemBuilderFactory: ItemBuilderFactory,
    private val messageService: MessageService
) : MenuService {
    init {
        Button.setFactory { ButtonBuilderImpl() }
    }
    
    override fun createBuilder(): MenuBuilder = MenuBuilderImpl(plugin, itemBuilderFactory, messageService)

    override fun getSession(player: Player): MenuSession? {
        return MenuManager.getSession(player)
    }
}

fun ItemConfig.toItemStack(factory: ItemBuilderFactory): ItemStack {
    return factory.create(this).build()
}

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
        val local = localActions[actionName.lowercase()]
        if (local != null) return local
        
        val global = MenuActionRegistry.getAction(actionName) ?: return null
        return { context ->
            // Convert to InventoryClickEvent for global legacy actions
            val event = Bukkit.getPluginManager().let { pm ->
                InventoryClickEvent(
                    context.player.openInventory,
                    org.bukkit.event.inventory.InventoryType.SlotType.CONTAINER,
                    context.slot,
                    context.clickType,
                    context.action
                )
            }
            global(context.player, event)
        }
    }

    fun setItem(slot: Int, item: ItemStack, onClick: ((MenuClickContext) -> Unit)? = null) {
        if (slot in 0 until slots) {
            inventory.setItem(slot, item)
            if (onClick != null) {
                clickHandlers[slot] = onClick
            } else {
                clickHandlers.remove(slot)
            }
        }
    }

    fun loadFromConfig(config: MenuConfig, placeholders: Map<String, String> = emptyMap(), ignoreSlots: List<Int> = emptyList()) {
        if (config.filler.enabled) {
            val fillerItem = config.filler.item.toItemStack(itemBuilderFactory)
            for (i in 0 until slots) {
                if (i !in ignoreSlots) {
                    setItem(i, fillerItem.clone())
                }
            }
        }

        config.items.forEach { (_, menuItemConfig) ->
            val processedItemConfig = applyPlaceholders(menuItemConfig.item, placeholders)
            val itemStack = processedItemConfig.toItemStack(itemBuilderFactory)

            menuItemConfig.slots.forEach { slot ->
                if (slot in 0 until slots) {
                    setItem(slot, itemStack.clone()) { context ->
                        val player = context.player
                        val permission = menuItemConfig.permission
                        val sound = menuItemConfig.sound
                        val action = menuItemConfig.action
                        if (permission != null && !player.hasPermission(permission)) {
                            messageService.send(player, CoreMessages.NO_PERMISSION)
                            return@setItem
                        }

                        if (sound != null) {
                            val soundEnum = com.github.berserkr2k.coreplugin.api.core.util.SoundResolver.resolve(sound)
                            player.playSound(player.location, soundEnum, 1.0f, 1.0f)
                        }

                        if (action != null) {
                            val handler = getActionHandler(action)
                            if (handler != null) {
                                handler(context)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun applyPlaceholders(config: ItemConfig, placeholders: Map<String, String>): ItemConfig {
        if (placeholders.isEmpty()) return config
        
        var display = config.displayName
        if (display != null) {
            placeholders.forEach { (k, v) ->
                display = display!!.replace(k, v)
            }
        }
        
        val processedLore = config.lore.map { line ->
            var temp = line
            placeholders.forEach { (k, v) ->
                temp = temp.replace(k, v)
            }
            temp
        }

        return config.copy(
            displayName = display,
            lore = processedLore
        )
    }

    fun open(player: Player, menu: Menu) {
        player.openInventory(inventory)
        val session = MenuSessionImpl(player, menu)
        MenuManager.registerActiveMenu(inventory, this, player, session)
    }

    fun refresh(player: Player) {
        player.updateInventory()
    }

    fun handleInventoryClick(event: InventoryClickEvent) {
        event.isCancelled = true
        val player = event.whoClicked as? Player ?: return
        val slot = event.rawSlot
        val handler = clickHandlers[slot]
        if (handler != null) {
            val context = MenuClickContext(
                player = player,
                clickType = event.click,
                action = event.action,
                slot = slot,
                currentItem = event.currentItem,
                cursorItem = event.cursor
            )
            handler(context)
        }
    }

    fun <T> placeDynamicItems(
        config: MenuConfig,
        items: List<T>,
        getGuiSlot: (T) -> Int,
        startSlot: Int = 10,
        render: (T, Int) -> Unit
    ) {
        val occupiedSlots = mutableSetOf<Int>()
        config.items.values.forEach { occupiedSlots.addAll(it.slots) }

        val placedSlots = mutableSetOf<Int>()

        // Pass 1: Reserve and place items with fixed slots (order >= 0)
        items.forEach { item ->
            val suggestedSlot = getGuiSlot(item)
            if (suggestedSlot in 0 until slots) {
                if (!occupiedSlots.contains(suggestedSlot)) {
                    placedSlots.add(suggestedSlot)
                    render(item, suggestedSlot)
                } else {
                    plugin.logger.warning("Dynamic item fixed slot $suggestedSlot collides with config items in menu!")
                }
            }
        }

        // Pass 2: Assign slots to auto-placed items (order < 0)
        var nextFreeSlot = startSlot
        items.forEach { item ->
            val suggestedSlot = getGuiSlot(item)
            if (suggestedSlot !in 0 until slots) {
                while (nextFreeSlot in occupiedSlots || placedSlots.contains(nextFreeSlot)) {
                    nextFreeSlot++
                }
                if (nextFreeSlot >= slots || nextFreeSlot < 0) {
                    return@forEach
                }
                placedSlots.add(nextFreeSlot)
                render(item, nextFreeSlot)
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
        val dynamicSlots = config.dynamicSlots.ifEmpty {
            val occupied = mutableSetOf<Int>()
            config.items.values.forEach { occupied.addAll(it.slots) }
            (0 until slots).filter { 
                it !in occupied && 
                it != config.previousPageSlot && 
                it != config.nextPageSlot
            }
        }

        val pageSize = dynamicSlots.size
        if (pageSize <= 0) return

        totalPages = maxOf(1, java.lang.Math.ceil(items.size.toDouble() / pageSize).toInt())

        val redraw = {
            val emptyItem = ItemStack(org.bukkit.Material.AIR)
            dynamicSlots.forEach { setItem(it, emptyItem.clone(), null) }
            config.previousPageSlot?.let { if (it in 0 until slots) setItem(it, emptyItem.clone(), null) }
            config.nextPageSlot?.let { if (it in 0 until slots) setItem(it, emptyItem.clone(), null) }

            val start = currentPage * pageSize
            val end = minOf(start + pageSize, items.size)
            val pageItems = if (start < items.size) items.subList(start, end) else emptyList()

            pageItems.forEachIndexed { idx, item ->
                val slot = dynamicSlots[idx]
                render(item, slot)
            }

            config.previousPageSlot?.let { prevSlot ->
                if (prevSlot in 0 until slots && currentPage > 0) {
                    val prevBtn = previousPageItem
                    setItem(prevSlot, prevBtn) { context ->
                        previousPage()
                    }
                }
            }

            config.nextPageSlot?.let { nextSlot ->
                if (nextSlot in 0 until slots && currentPage < totalPages - 1) {
                    val nextBtn = nextPageItem
                    setItem(nextSlot, nextBtn) { context ->
                        nextPage()
                    }
                }
            }
            Unit
        }

        setPageRedrawer(redraw)
        redraw()
    }
}

object MenuManager : Listener {
    private val activeMenus = ConcurrentHashMap<Inventory, CustomMenu>()
    private val activeSessions = ConcurrentHashMap<UUID, MenuSession>()

    fun registerActiveMenu(inventory: Inventory, menu: CustomMenu, player: Player, session: MenuSession) {
        activeMenus[inventory] = menu
        activeSessions[player.uniqueId] = session
    }

    fun getSession(player: Player): MenuSession? {
        return activeSessions[player.uniqueId]
    }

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
        val player = event.whoClicked as? Player ?: return

        if (event.rawSlot < 0) return

        // Explicitly block COLLECT_TO_CURSOR double-clicks inside our custom menus
        if (event.action == InventoryAction.COLLECT_TO_CURSOR) {
            event.isCancelled = true
            return
        }

        // Block MOVE_TO_OTHER_INVENTORY (shift-clicking) inside custom menus
        if (event.action == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
            event.isCancelled = true
            return
        }

        // Cancel hotbar swap and key clicks if targeted at restricted slots
        if (event.action == InventoryAction.HOTBAR_SWAP || event.action == InventoryAction.HOTBAR_MOVE_AND_READD) {
            val targetedSlot = event.rawSlot
            if (targetedSlot < inventory.size && !menu.interactableSlots.contains(targetedSlot)) {
                event.isCancelled = true
                return
            }
        }

        if (event.rawSlot < inventory.size) {
            if (menu.interactableSlots.contains(event.rawSlot)) {
                event.isCancelled = false
            } else {
                event.isCancelled = true
                menu.handleInventoryClick(event)
            }
        } else {
            if (event.isShiftClick) {
                // If it is a shift click from player's inventory trying to move to custom menu, block it
                event.isCancelled = true
            } else {
                event.isCancelled = false
            }
        }
    }

    @EventHandler
    fun onInventoryDrag(event: InventoryDragEvent) {
        val inventory = event.inventory
        val menu = activeMenus[inventory] ?: return
        
        // Prevent items from being dragged into restricted slots of our menu
        val hasNonInteractableDrag = event.rawSlots.any { it < inventory.size && !menu.interactableSlots.contains(it) }
        if (hasNonInteractableDrag) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onInventoryClose(event: InventoryCloseEvent) {
        val player = event.player as? Player ?: return
        val menu = activeMenus.remove(event.inventory)
        if (menu != null) {
            activeSessions.remove(player.uniqueId)
            val mappedReason = try {
                when (event.reason) {
                    InventoryCloseEvent.Reason.PLAYER -> MenuCloseReason.PLAYER
                    InventoryCloseEvent.Reason.PLUGIN -> MenuCloseReason.PLUGIN
                    else -> MenuCloseReason.UNKNOWN
                }
            } catch (ignored: Throwable) {
                MenuCloseReason.UNKNOWN
            }
            menu.onCloseWithReason?.invoke(player, mappedReason)
        }
    }

    @EventHandler
    fun onPlayerQuit(event: PlayerQuitEvent) {
        activeSessions.remove(event.player.uniqueId)
    }
}
