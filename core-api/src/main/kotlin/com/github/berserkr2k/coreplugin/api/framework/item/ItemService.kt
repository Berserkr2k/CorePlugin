package com.github.berserkr2k.coreplugin.api.framework.item

import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack

/**
 * Centralized item service and registry for custom item definitions.
 */
interface ItemService {

    /**
     * Registers a custom item definition.
     * @throws com.github.berserkr2k.coreplugin.api.framework.item.exception.DuplicateCustomItemException if [definition.id] is already registered.
     */
    fun register(definition: CustomItemDefinition)

    /**
     * Unregisters a custom item definition by [id].
     */
    fun unregister(id: NamespacedKey)

    /**
     * Returns the registered [CustomItemDefinition] by [id], or `null` if not found.
     */
    fun getDefinition(id: NamespacedKey): CustomItemDefinition?

    /**
     * Manufactures an [ItemStack] for registered item [id] with the given [context].
     * Stamps `core:item_id` PDC tag automatically. Returns `null` if [id] is not registered.
     */
    fun create(id: NamespacedKey, context: ItemCreationContext = ItemCreationContext.EMPTY): ItemStack?

    /**
     * Manufactures an [ItemStack] for registered item [id] with the given [amount].
     */
    fun create(id: NamespacedKey, amount: Int): ItemStack? = create(id, ItemCreationContext(amount = amount))

    /**
     * Manufactures an [ItemStack] directly from a [definition] with the given [context].
     * Stamps `core:item_id` PDC tag automatically.
     */
    fun create(definition: CustomItemDefinition, context: ItemCreationContext = ItemCreationContext.EMPTY): ItemStack

    /**
     * Checks if [stack] has a `core:item_id` PDC tag corresponding to any registered item.
     */
    fun isRegisteredItem(stack: ItemStack): Boolean

    /**
     * Gets the `core:item_id` [NamespacedKey] stamped on [stack], or `null` if not stamped.
     */
    fun getRegisteredId(stack: ItemStack): NamespacedKey?

    /**
     * Checks if [stack] has a `core:item_id` matching [id].
     */
    fun matches(stack: ItemStack, id: NamespacedKey): Boolean = getRegisteredId(stack) == id
}
