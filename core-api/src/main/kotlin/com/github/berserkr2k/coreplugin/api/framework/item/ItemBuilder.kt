package com.github.berserkr2k.coreplugin.api.framework.item

import com.destroystokyo.paper.profile.PlayerProfile
import com.github.berserkr2k.coreplugin.api.config.ItemConfig
import com.github.berserkr2k.coreplugin.api.framework.data.DataKey
import net.kyori.adventure.text.Component
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.enchantments.Enchantment
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

interface ItemBuilder {
    fun type(material: Material): ItemBuilder
    fun amount(amount: Int): ItemBuilder
    fun name(name: Component): ItemBuilder
    fun lore(lines: List<Component>): ItemBuilder
    fun lore(vararg lines: Component): ItemBuilder
    fun enchant(enchantment: Enchantment, level: Int): ItemBuilder
    fun flag(vararg flags: ItemFlag): ItemFlagSelector
    fun customModelData(data: Int): ItemBuilder
    fun skullTexture(base64: String): ItemBuilder
    fun skullProfile(profile: PlayerProfile): ItemBuilder
    fun glint(enabled: Boolean): ItemBuilder

    fun <T, Z : Any> writeNBT(key: NamespacedKey, type: PersistentDataType<T, Z>, value: Z): ItemBuilder
    fun <T : Any> data(key: DataKey<T>, value: T): ItemBuilder
    fun itemId(id: NamespacedKey): ItemBuilder

    fun build(): ItemStack
}

interface ItemFlagSelector : ItemBuilder

interface ItemBuilderFactory {
    fun create(material: Material): ItemBuilder
    fun create(config: ItemConfig): ItemBuilder
    fun createSkull(): ItemBuilder
    fun fromItemStack(item: ItemStack): ItemBuilder
}
