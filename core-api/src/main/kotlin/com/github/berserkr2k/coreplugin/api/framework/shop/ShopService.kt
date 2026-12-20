package com.github.berserkr2k.coreplugin.api.framework.shop

import org.bukkit.NamespacedKey
import org.bukkit.entity.Player

/**
 * Public domain contract for managing external shop content providers and category queries.
 */
interface ShopService {
    /**
     * Registers a new [ShopProvider].
     * Throws [com.github.berserkr2k.coreplugin.api.framework.shop.exception.DuplicateShopCategoryException]
     * if any category provided by [provider] conflicts with an existing category ID.
     */
    fun registerProvider(provider: ShopProvider)

    /**
     * Unregisters an existing [ShopProvider] and removes its categories.
     */
    fun unregisterProvider(provider: ShopProvider)

    /**
     * Returns all accessible shop categories for [player], sorted by category order.
     */
    fun getCategories(player: Player): Collection<ShopCategory>

    /**
     * Finds a specific category by its [id] accessible to [player], or null if absent/inaccessible.
     */
    fun getCategory(player: Player, id: NamespacedKey): ShopCategory?
}
