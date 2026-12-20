package com.github.berserkr2k.coreplugin.api.framework.data

import org.bukkit.NamespacedKey
import org.bukkit.persistence.PersistentDataType
import java.util.UUID

/**
 * Strongly typed key wrapper pairing a [NamespacedKey] with a Paper/Bukkit [PersistentDataType].
 */
class DataKey<T : Any>(
    val key: NamespacedKey,
    val type: PersistentDataType<*, T>
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DataKey<*>) return false
        return key == other.key
    }

    override fun hashCode(): Int = key.hashCode()

    override fun toString(): String = "DataKey($key)"

    companion object {
        fun string(namespace: String, key: String): DataKey<String> =
            DataKey(NamespacedKey(namespace.lowercase(), key.lowercase()), PersistentDataType.STRING)

        fun string(key: NamespacedKey): DataKey<String> =
            DataKey(key, PersistentDataType.STRING)

        fun int(namespace: String, key: String): DataKey<Int> =
            DataKey(NamespacedKey(namespace.lowercase(), key.lowercase()), PersistentDataType.INTEGER)

        fun int(key: NamespacedKey): DataKey<Int> =
            DataKey(key, PersistentDataType.INTEGER)

        fun long(namespace: String, key: String): DataKey<Long> =
            DataKey(NamespacedKey(namespace.lowercase(), key.lowercase()), PersistentDataType.LONG)

        fun long(key: NamespacedKey): DataKey<Long> =
            DataKey(key, PersistentDataType.LONG)

        fun float(namespace: String, key: String): DataKey<Float> =
            DataKey(NamespacedKey(namespace.lowercase(), key.lowercase()), PersistentDataType.FLOAT)

        fun float(key: NamespacedKey): DataKey<Float> =
            DataKey(key, PersistentDataType.FLOAT)

        fun double(namespace: String, key: String): DataKey<Double> =
            DataKey(NamespacedKey(namespace.lowercase(), key.lowercase()), PersistentDataType.DOUBLE)

        fun double(key: NamespacedKey): DataKey<Double> =
            DataKey(key, PersistentDataType.DOUBLE)

        fun boolean(namespace: String, key: String): DataKey<Boolean> =
            DataKey(NamespacedKey(namespace.lowercase(), key.lowercase()), PersistentDataType.BOOLEAN)

        fun boolean(key: NamespacedKey): DataKey<Boolean> =
            DataKey(key, PersistentDataType.BOOLEAN)

        fun byte(namespace: String, key: String): DataKey<Byte> =
            DataKey(NamespacedKey(namespace.lowercase(), key.lowercase()), PersistentDataType.BYTE)

        fun byte(key: NamespacedKey): DataKey<Byte> =
            DataKey(key, PersistentDataType.BYTE)

        fun uuid(namespace: String, key: String): DataKey<UUID> =
            DataKey(NamespacedKey(namespace.lowercase(), key.lowercase()), UUIDDataType)

        fun uuid(key: NamespacedKey): DataKey<UUID> =
            DataKey(key, UUIDDataType)

        fun namespacedKey(namespace: String, key: String): DataKey<NamespacedKey> =
            DataKey(NamespacedKey(namespace.lowercase(), key.lowercase()), NamespacedKeyDataType)

        fun namespacedKey(key: NamespacedKey): DataKey<NamespacedKey> =
            DataKey(key, NamespacedKeyDataType)
    }

    /**
     * Custom [PersistentDataType] for [UUID] serialization as a String.
     */
    private object UUIDDataType : PersistentDataType<String, UUID> {
        override fun getPrimitiveType(): Class<String> = String::class.java
        override fun getComplexType(): Class<UUID> = UUID::class.java
        override fun toPrimitive(complex: UUID, context: org.bukkit.persistence.PersistentDataAdapterContext): String = complex.toString()
        override fun fromPrimitive(primitive: String, context: org.bukkit.persistence.PersistentDataAdapterContext): UUID = UUID.fromString(primitive)
    }

    /**
     * Custom [PersistentDataType] for [NamespacedKey] serialization as a String.
     */
    private object NamespacedKeyDataType : PersistentDataType<String, NamespacedKey> {
        override fun getPrimitiveType(): Class<String> = String::class.java
        override fun getComplexType(): Class<NamespacedKey> = NamespacedKey::class.java
        override fun toPrimitive(complex: NamespacedKey, context: org.bukkit.persistence.PersistentDataAdapterContext): String = complex.toString()
        override fun fromPrimitive(primitive: String, context: org.bukkit.persistence.PersistentDataAdapterContext): NamespacedKey = NamespacedKey.fromString(primitive)!!
    }
}
