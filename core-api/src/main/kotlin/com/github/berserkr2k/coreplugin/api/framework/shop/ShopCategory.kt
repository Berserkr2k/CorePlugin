package com.github.berserkr2k.coreplugin.api.framework.shop

import net.kyori.adventure.text.Component
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

/**
 * Domain interface representing a shop category descriptor.
 */
interface ShopCategory {

    /**
     * Unique namespaced key for this category (e.g. `core:blocks`, `protection:protection_blocks`).
     */
    val id: NamespacedKey

    /**
     * Title component rendered in the category GUI header.
     */
    val title: Component

    /**
     * Display icon representing this category in the main shop GUI.
     */
    val icon: ItemStack

    /**
     * Relative ordering weight. Lower values render earlier.
     */
    val order: Int
        get() = 0

    /**
     * Optional permission node required to view/access this category.
     */
    val permission: String?
        get() = null

    /**
     * Lazy context-aware generator returning all shop entries available to [player].
     */
    fun entries(player: Player): Collection<ShopEntry>
}
