package com.github.berserkr2k.coreplugin.api.framework.item

import org.bukkit.entity.Player

/**
 * Contextual metadata passed when manufacturing custom item stacks.
 */
data class ItemCreationContext(
    val player: Player? = null,
    val amount: Int = 1,
    val attributes: Map<String, String> = emptyMap()
) {
    companion object {
        val EMPTY = ItemCreationContext()
        fun ofPlayer(player: Player, amount: Int = 1) = ItemCreationContext(player = player, amount = amount)
    }
}
