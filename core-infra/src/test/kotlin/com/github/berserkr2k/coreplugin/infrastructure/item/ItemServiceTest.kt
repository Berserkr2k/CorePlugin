package com.github.berserkr2k.coreplugin.infrastructure.item

import com.github.berserkr2k.coreplugin.api.framework.data.CustomDataService
import com.github.berserkr2k.coreplugin.api.framework.data.DataKey
import com.github.berserkr2k.coreplugin.api.framework.item.CustomItemDefinition
import com.github.berserkr2k.coreplugin.api.framework.item.ItemCreationContext
import com.github.berserkr2k.coreplugin.api.framework.item.exception.DuplicateCustomItemException
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataHolder
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock

class ItemServiceTest {

    private class FakeCustomDataService : CustomDataService {
        private val map = mutableMapOf<Pair<Any, DataKey<*>>, Any>()

        override fun <T : Any> set(holder: PersistentDataHolder, key: DataKey<T>, value: T) { map[holder to key] = value }
        @Suppress("UNCHECKED_CAST")
        override fun <T : Any> get(holder: PersistentDataHolder, key: DataKey<T>): T? = map[holder to key] as? T
        override fun <T : Any> getOrDefault(holder: PersistentDataHolder, key: DataKey<T>, default: T): T = get(holder, key) ?: default
        override fun <T : Any> has(holder: PersistentDataHolder, key: DataKey<T>): Boolean = map.containsKey(holder to key)
        override fun <T : Any> remove(holder: PersistentDataHolder, key: DataKey<T>) { map.remove(holder to key) }

        override fun <T : Any> set(item: ItemStack, key: DataKey<T>, value: T): ItemStack { map[item to key] = value; return item }
        @Suppress("UNCHECKED_CAST")
        override fun <T : Any> get(item: ItemStack, key: DataKey<T>): T? = map[item to key] as? T
        override fun <T : Any> getOrDefault(item: ItemStack, key: DataKey<T>, default: T): T = get(item, key) ?: default
        override fun <T : Any> has(item: ItemStack, key: DataKey<T>): Boolean = map.containsKey(item to key)
        override fun <T : Any> remove(item: ItemStack, key: DataKey<T>): ItemStack { map.remove(item to key); return item }
    }

    private class TestItemDefinition(override val id: NamespacedKey, val stack: ItemStack) : CustomItemDefinition {
        override fun create(context: ItemCreationContext): ItemStack = stack
    }

    @Test
    fun `test item service registration and item creation`() {
        val dataService = FakeCustomDataService()
        val itemService = ItemServiceImpl(dataService)

        val key = NamespacedKey("libpb", "diamond_block")
        val dummyStack = mock(ItemStack::class.java)
        val def = TestItemDefinition(key, dummyStack)

        itemService.register(def)
        assertEquals(def, itemService.getDefinition(key))

        // Fail-fast duplicate registration check
        assertThrows(DuplicateCustomItemException::class.java) {
            itemService.register(def)
        }

        val created = itemService.create(key, 1)
        assertNotNull(created)
        assertEquals(dummyStack, created)

        assertTrue(itemService.isRegisteredItem(created!!))
        assertEquals(key, itemService.getRegisteredId(created))
        assertTrue(itemService.matches(created, key))

        itemService.unregister(key)
        assertNull(itemService.getDefinition(key))
    }
}
