package com.github.berserkr2k.coreplugin.infrastructure.data

import com.github.berserkr2k.coreplugin.api.framework.data.DataKey
import net.kyori.adventure.key.Key
import org.bukkit.NamespacedKey
import org.bukkit.persistence.PersistentDataAdapterContext
import org.bukkit.persistence.PersistentDataContainer
import org.bukkit.persistence.PersistentDataHolder
import org.bukkit.persistence.PersistentDataType
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.UUID

class CustomDataServiceTest {

    private class DummyAdapterContext : PersistentDataAdapterContext {
        override fun newPersistentDataContainer(): PersistentDataContainer = FakePDC()
    }

    private class FakePDC : PersistentDataContainer {
        private val storage = mutableMapOf<NamespacedKey, Any>()
        private val adapterContext = DummyAdapterContext()

        @Suppress("UNCHECKED_CAST")
        override fun <T : Any, Z : Any> set(key: NamespacedKey, type: PersistentDataType<T, Z>, value: Z) {
            val prim = type.toPrimitive(value, adapterContext)
            storage[key] = prim
        }

        override fun has(key: NamespacedKey): Boolean {
            return storage.containsKey(key)
        }

        override fun <T : Any, Z : Any> has(key: NamespacedKey, type: PersistentDataType<T, Z>): Boolean {
            return storage.containsKey(key)
        }

        override fun getSize(): Int = storage.size

        override fun getPrimitiveStorageType(key: Key): PersistentDataType<*, *>? = null

        @Suppress("UNCHECKED_CAST")
        override fun <T : Any, Z : Any> get(key: NamespacedKey, type: PersistentDataType<T, Z>): Z? {
            val prim = storage[key] as? T ?: return null
            return type.fromPrimitive(prim, adapterContext)
        }

        override fun <T : Any, Z : Any> getOrDefault(key: NamespacedKey, type: PersistentDataType<T, Z>, defaultValue: Z): Z {
            return get(key, type) ?: defaultValue
        }

        override fun getKeys(): Set<NamespacedKey> = storage.keys
        override fun remove(key: NamespacedKey) { storage.remove(key) }
        override fun isEmpty(): Boolean = storage.isEmpty()
        override fun copyTo(other: PersistentDataContainer, replace: Boolean) {}
        override fun getAdapterContext(): PersistentDataAdapterContext = adapterContext
        override fun serializeToBytes(): ByteArray = byteArrayOf()
        override fun readFromBytes(bytes: ByteArray, clearExisting: Boolean) {}
    }

    private class FakeHolder(val pdc: PersistentDataContainer = FakePDC()) : PersistentDataHolder {
        override fun getPersistentDataContainer(): PersistentDataContainer = pdc
    }

    @Test
    fun `test custom data service CRUD operations on holder`() {
        val service = CustomDataServiceImpl()
        val holder = FakeHolder()

        val stringKey = DataKey.string("test", "name")
        val intKey = DataKey.int("test", "amount")
        val uuidKey = DataKey.uuid("test", "user_id")
        val longKey = DataKey.long("test", "timestamp")
        val boolKey = DataKey.boolean("test", "active")
        val byteKey = DataKey.byte("test", "flag")

        assertNull(service.get(holder, stringKey))
        assertEquals("default", service.getOrDefault(holder, stringKey, "default"))

        service.set(holder, stringKey, "Alice")
        service.set(holder, intKey, 42)
        service.set(holder, longKey, 100L)
        service.set(holder, boolKey, true)
        service.set(holder, byteKey, 1.toByte())

        val uid = UUID.randomUUID()
        service.set(holder, uuidKey, uid)

        assertTrue(service.has(holder, stringKey))
        assertEquals("Alice", service.get(holder, stringKey))
        assertEquals(42, service.get(holder, intKey))
        assertEquals(100L, service.get(holder, longKey))
        assertEquals(true, service.get(holder, boolKey))
        assertEquals(1.toByte(), service.get(holder, byteKey))
        assertEquals(uid, service.get(holder, uuidKey))

        service.remove(holder, stringKey)
        assertFalse(service.has(holder, stringKey))
    }
}
