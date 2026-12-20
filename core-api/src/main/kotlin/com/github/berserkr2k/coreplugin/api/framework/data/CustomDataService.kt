package com.github.berserkr2k.coreplugin.api.framework.data

import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataHolder

/**
 * Service providing type-safe, zero-boilerplate access to Bukkit's [PersistentDataHolder]
 * (Entities, TileStates, Chunks, Worlds, ItemMetas) and [ItemStack]s.
 */
interface CustomDataService {

    // PersistentDataHolder overloads
    fun <T : Any> set(holder: PersistentDataHolder, key: DataKey<T>, value: T)
    fun <T : Any> get(holder: PersistentDataHolder, key: DataKey<T>): T?
    fun <T : Any> getOrDefault(holder: PersistentDataHolder, key: DataKey<T>, default: T): T
    fun <T : Any> has(holder: PersistentDataHolder, key: DataKey<T>): Boolean
    fun <T : Any> remove(holder: PersistentDataHolder, key: DataKey<T>)

    // Direct ItemStack overloads (automatically manages ItemMeta)
    fun <T : Any> set(item: ItemStack, key: DataKey<T>, value: T): ItemStack
    fun <T : Any> get(item: ItemStack, key: DataKey<T>): T?
    fun <T : Any> getOrDefault(item: ItemStack, key: DataKey<T>, default: T): T
    fun <T : Any> has(item: ItemStack, key: DataKey<T>): Boolean
    fun <T : Any> remove(item: ItemStack, key: DataKey<T>): ItemStack
}
