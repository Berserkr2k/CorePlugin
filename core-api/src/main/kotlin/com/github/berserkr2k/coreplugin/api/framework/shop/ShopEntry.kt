package com.github.berserkr2k.coreplugin.api.framework.shop

import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import java.math.BigDecimal

/**
 * Domain interface representing an individual buyable or sellable shop entry.
 */
interface ShopEntry {

    /**
     * Unique namespaced key for this entry.
     */
    val id: NamespacedKey

    /**
     * Relative ordering weight. Lower values render earlier in the GUI.
     */
    val order: Int
        get() = 0

    /**
     * Whether this item uses Core's dynamic market pricing model.
     */
    val isDynamic: Boolean
        get() = false

    /**
     * Metadata tags (e.g. "food", "ore", "protection", "cosmetic") for search/filter/analytics.
     */
    val tags: Set<String>
        get() = emptySet()

    /**
     * Icon displayed in the GUI for [player] (may include lore, price previews, etc.).
     */
    fun previewItem(player: Player): ItemStack

    /**
     * Manufactures the final [ItemStack] delivered to [player] upon purchase (e.g. with PDC, NBT data).
     */
    fun createPurchasedItem(player: Player, amount: Int): ItemStack

    /**
     * Unit buy price for [player], or null if purchasing is disabled.
     */
    fun buyPrice(player: Player): BigDecimal?

    /**
     * Unit sell price for [player], or null if selling is disabled.
     */
    fun sellPrice(player: Player): BigDecimal?

    fun canBuy(player: Player): Boolean = buyPrice(player) != null
    fun canSell(player: Player): Boolean = sellPrice(player) != null
}
