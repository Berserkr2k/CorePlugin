package com.github.berserkr2k.coreplugin.api.framework.shop

import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

/**
 * Interface implemented by external plugins (or internal Core feature components)
 * to provide shop categories and items dynamically.
 */
interface ShopProvider {

    /**
     * Owning plugin reference. The default namespace is derived from [plugin.name.lowercase()].
     */
    val plugin: Plugin

    val namespace: String
        get() = plugin.name.lowercase()

    /**
     * Called when this provider is registered with [ShopService].
     */
    fun onRegister(shop: ShopService) {}

    /**
     * Called when this provider is unregistered from [ShopService].
     */
    fun onUnregister() {}

    /**
     * Returns the collection of categories provided for [player].
     */
    fun getCategories(player: Player): Collection<ShopCategory>
}
