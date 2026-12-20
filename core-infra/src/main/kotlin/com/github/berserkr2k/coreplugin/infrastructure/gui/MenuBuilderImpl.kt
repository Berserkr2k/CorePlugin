package com.github.berserkr2k.coreplugin.infrastructure.gui

import com.github.berserkr2k.coreplugin.api.config.ItemConfig
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory
import com.github.berserkr2k.coreplugin.api.framework.menu.Button
import com.github.berserkr2k.coreplugin.api.framework.menu.Menu
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuBuilder
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuCloseReason
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuConfig
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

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
    private var dynamicRunner: ((CustomMenu) -> Unit)? = null
    private var configLoader: ((CustomMenu) -> Unit)? = null
    private var activeMenu: CustomMenu? = null

    override fun title(title: Component) = apply { this.title = title }

    override fun slots(slots: Int) = apply { this.slots = slots }

    override fun rows(rows: Int) = apply { this.slots = rows * 9 }

    override fun button(slot: Int, button: Button) = apply {
        this.buttons[slot] = button
        activeMenu?.setItem(slot, button.icon) { context -> button.onClick(context) }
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
        this.configLoader = { customMenu -> customMenu.loadFromConfig(config, placeholders, ignoreSlots) }
    }

    override fun <T> placePaginatedItems(
        config: MenuConfig,
        items: List<T>,
        previousPageItem: ItemConfig,
        nextPageItem: ItemConfig,
        render: (T, Int) -> Unit
    ) = apply {
        this.paginatedRunner = { customMenu ->
            customMenu.placePaginatedItems(
                config,
                items,
                previousPageItem.toItemStack(itemBuilderFactory),
                nextPageItem.toItemStack(itemBuilderFactory),
                render
            )
        }
    }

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

        fillerButton?.let { filler ->
            for (i in 0 until slots) {
                customMenu.setItem(i, filler.icon.clone()) { context -> filler.onClick(context) }
            }
        }
        localActions.forEach { (name, handler) ->
            customMenu.registerLocalAction(name) { context -> handler(context.player) }
        }
        configLoader?.invoke(customMenu)
        customMenu.interactableSlots.addAll(interactableSlots)
        buttons.forEach { (slot, button) ->
            customMenu.setItem(slot, button.icon) { context -> button.onClick(context) }
        }
        paginatedRunner?.invoke(customMenu)
        dynamicRunner?.invoke(customMenu)
        customMenu.onCloseWithReason = { player, reason ->
            closeActionWithReason?.invoke(player, reason)
            legacyCloseAction?.invoke(player)
            this.activeMenu = null
        }
        return MenuImpl(customMenu)
    }
}
