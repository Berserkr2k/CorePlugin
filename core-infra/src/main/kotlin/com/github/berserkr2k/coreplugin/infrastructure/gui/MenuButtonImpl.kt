package com.github.berserkr2k.coreplugin.infrastructure.gui

import com.github.berserkr2k.coreplugin.api.config.ItemConfig
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory
import com.github.berserkr2k.coreplugin.api.framework.menu.Button
import com.github.berserkr2k.coreplugin.api.framework.menu.Menu
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuClickContext
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuSession
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.inventory.InventoryAction
import org.bukkit.inventory.ItemStack

class ButtonImpl(
    override val icon: ItemStack,
    private val clickAction: (MenuClickContext) -> Unit
) : Button {
    override fun onClick(player: Player) = clickAction(
        MenuClickContext(player, ClickType.LEFT, InventoryAction.NOTHING, -1, icon, null)
    )

    override fun onClick(player: Player, clickType: ClickType) = clickAction(
        MenuClickContext(player, clickType, InventoryAction.NOTHING, -1, icon, null)
    )

    override fun onClick(context: MenuClickContext) = clickAction(context)
}

class ButtonBuilderImpl : Button.Builder {
    private var icon: ItemStack? = null
    private var clickAction: (MenuClickContext) -> Unit = { _ -> }

    override fun icon(item: ItemStack): Button.Builder = apply { this.icon = item }

    override fun onClick(action: (Player) -> Unit): Button.Builder = apply {
        this.clickAction = { context -> action(context.player) }
    }

    override fun onClick(action: (Player, ClickType) -> Unit): Button.Builder = apply {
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

    override fun getItem(slot: Int): ItemStack? = customMenu.inventory.getItem(slot)
}

fun ItemConfig.toItemStack(factory: ItemBuilderFactory): ItemStack = factory.create(this).build()
