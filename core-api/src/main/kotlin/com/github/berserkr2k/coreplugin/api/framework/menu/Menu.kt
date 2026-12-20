package com.github.berserkr2k.coreplugin.api.framework.menu

import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

interface Menu {
    fun open(player: Player)
    @Deprecated("Use refresh(player) instead", ReplaceWith("refresh(player)"))
    fun update(player: Player) {
        refresh(player)
    }
    fun refresh(player: Player)
    fun getItem(slot: Int): ItemStack?
}
