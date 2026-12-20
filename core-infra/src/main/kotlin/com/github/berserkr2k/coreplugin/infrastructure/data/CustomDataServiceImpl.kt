package com.github.berserkr2k.coreplugin.infrastructure.data

import com.github.berserkr2k.coreplugin.api.framework.data.CustomDataService
import com.github.berserkr2k.coreplugin.api.framework.data.DataKey
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataHolder

class CustomDataServiceImpl : CustomDataService {

    override fun <T : Any> set(holder: PersistentDataHolder, key: DataKey<T>, value: T) {
        holder.persistentDataContainer.set(key.key, key.type, value)
    }

    override fun <T : Any> get(holder: PersistentDataHolder, key: DataKey<T>): T? {
        return holder.persistentDataContainer.get(key.key, key.type)
    }

    override fun <T : Any> getOrDefault(holder: PersistentDataHolder, key: DataKey<T>, default: T): T {
        return get(holder, key) ?: default
    }

    override fun <T : Any> has(holder: PersistentDataHolder, key: DataKey<T>): Boolean {
        return holder.persistentDataContainer.has(key.key, key.type)
    }

    override fun <T : Any> remove(holder: PersistentDataHolder, key: DataKey<T>) {
        holder.persistentDataContainer.remove(key.key)
    }

    override fun <T : Any> set(item: ItemStack, key: DataKey<T>, value: T): ItemStack {
        val meta = item.itemMeta ?: return item
        meta.persistentDataContainer.set(key.key, key.type, value)
        item.itemMeta = meta
        return item
    }

    override fun <T : Any> get(item: ItemStack, key: DataKey<T>): T? {
        val meta = item.itemMeta ?: return null
        return meta.persistentDataContainer.get(key.key, key.type)
    }

    override fun <T : Any> getOrDefault(item: ItemStack, key: DataKey<T>, default: T): T {
        return get(item, key) ?: default
    }

    override fun <T : Any> has(item: ItemStack, key: DataKey<T>): Boolean {
        val meta = item.itemMeta ?: return false
        return meta.persistentDataContainer.has(key.key, key.type)
    }

    override fun <T : Any> remove(item: ItemStack, key: DataKey<T>): ItemStack {
        val meta = item.itemMeta ?: return item
        meta.persistentDataContainer.remove(key.key)
        item.itemMeta = meta
        return item
    }
}
