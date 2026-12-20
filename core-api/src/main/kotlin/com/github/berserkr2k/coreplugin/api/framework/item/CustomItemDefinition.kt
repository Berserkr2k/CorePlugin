package com.github.berserkr2k.coreplugin.api.framework.item

import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack

/**
 * Descriptor interface for a custom item definition registered in [ItemService].
 */
interface CustomItemDefinition {
    /**
     * Unique namespaced identifier for this custom item definition (e.g. "libpb:diamond_block").
     */
    val id: NamespacedKey

    /**
     * Manufactures the custom [ItemStack] according to the given [context].
     */
    fun create(context: ItemCreationContext): ItemStack
}
