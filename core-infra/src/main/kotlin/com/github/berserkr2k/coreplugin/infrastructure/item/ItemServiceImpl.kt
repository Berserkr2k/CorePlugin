package com.github.berserkr2k.coreplugin.infrastructure.item

import com.github.berserkr2k.coreplugin.api.framework.data.CustomDataService
import com.github.berserkr2k.coreplugin.api.framework.data.DataKey
import com.github.berserkr2k.coreplugin.api.framework.item.CustomItemDefinition
import com.github.berserkr2k.coreplugin.api.framework.item.ItemCreationContext
import com.github.berserkr2k.coreplugin.api.framework.item.ItemService
import com.github.berserkr2k.coreplugin.api.framework.item.exception.DuplicateCustomItemException
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import java.util.concurrent.ConcurrentHashMap

class ItemServiceImpl(
    private val customDataService: CustomDataService
) : ItemService {

    private val definitions = ConcurrentHashMap<NamespacedKey, CustomItemDefinition>()

    companion object {
        val ITEM_ID_KEY = DataKey.namespacedKey("core", "item_id")
    }

    override fun register(definition: CustomItemDefinition) {
        val previous = definitions.putIfAbsent(definition.id, definition)
        if (previous != null) {
            throw DuplicateCustomItemException(definition.id)
        }
    }

    override fun unregister(id: NamespacedKey) {
        definitions.remove(id)
    }

    override fun getDefinition(id: NamespacedKey): CustomItemDefinition? {
        return definitions[id]
    }

    override fun create(id: NamespacedKey, context: ItemCreationContext): ItemStack? {
        val definition = definitions[id] ?: return null
        return create(definition, context)
    }

    override fun create(definition: CustomItemDefinition, context: ItemCreationContext): ItemStack {
        val stack = definition.create(context)
        customDataService.set(stack, ITEM_ID_KEY, definition.id)
        return stack
    }

    override fun isRegisteredItem(stack: ItemStack): Boolean {
        val registeredId = getRegisteredId(stack) ?: return false
        return definitions.containsKey(registeredId)
    }

    override fun getRegisteredId(stack: ItemStack): NamespacedKey? {
        return customDataService.get(stack, ITEM_ID_KEY)
    }
}
