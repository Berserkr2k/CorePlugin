package com.github.berserkr2k.coreplugin.api.framework.menu

import org.bukkit.entity.Player
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.inventory.InventoryAction
import org.bukkit.inventory.ItemStack

data class MenuClickContext(
    val player: Player,
    val clickType: ClickType,
    val action: InventoryAction,
    val slot: Int,
    val currentItem: ItemStack?,
    val cursorItem: ItemStack?
)
