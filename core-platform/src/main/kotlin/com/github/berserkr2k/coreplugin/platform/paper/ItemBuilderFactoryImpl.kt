package com.github.berserkr2k.coreplugin.platform.paper

import com.github.berserkr2k.coreplugin.api.config.ItemConfig
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilder
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory
import com.github.berserkr2k.coreplugin.api.text.ColorUtility
import io.papermc.paper.registry.RegistryAccess
import io.papermc.paper.registry.RegistryKey
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import java.util.UUID

class ItemBuilderFactoryImpl : ItemBuilderFactory {

    private val enchantmentRegistry = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT)

    override fun create(material: Material): ItemBuilder = ItemBuilderImpl(ItemStack(material))

    override fun createSkull(): ItemBuilder = ItemBuilderImpl(ItemStack(Material.PLAYER_HEAD))

    override fun fromItemStack(item: ItemStack): ItemBuilder = ItemBuilderImpl(item.clone())

    override fun create(config: ItemConfig): ItemBuilder {
        val material = Material.matchMaterial(config.material) ?: Material.STONE
        val builder = if (material == Material.PLAYER_HEAD) createSkull() else create(material)

        builder.amount(config.amount)

        config.displayName?.let { builder.name(ColorUtility.parse(it)) }
        if (config.lore.isNotEmpty()) {
            builder.lore(ColorUtility.parse(config.lore))
        }

        config.enchantments.forEach { (name, level) ->
            val key = NamespacedKey.fromString(name.lowercase()) ?: NamespacedKey.minecraft(name.lowercase())
            enchantmentRegistry.get(key)?.let { builder.enchant(it, level) }
        }

        config.itemFlags.forEach { flagName ->
            try {
                builder.flag(ItemFlag.valueOf(flagName.uppercase()))
            } catch (_: Exception) {
            }
        }

        config.customModelData?.let { builder.customModelData(it) }
        config.skullTexture?.let { builder.skullTexture(it) }
        if (config.glow) {
            builder.glint(true)
        }

        if (builder is ItemBuilderImpl) {
            builder.unbreakable(config.unbreakable)
            config.potionType?.let { builder.potionType(it) }
            config.leatherColor?.let { builder.leatherColor(it) }
            config.damage?.let { builder.damage(it) }

            val skullOwner = config.skullOwner
            val skullUuid = config.skullUuid
            if (skullOwner != null && config.skullTexture == null) {
                builder.applySkullOwner(skullOwner)
            } else if (skullUuid != null && config.skullTexture == null) {
                try {
                    val uuid = UUID.fromString(skullUuid)
                    builder.writeNBT(
                        NamespacedKey("coreplugin", "skull_uuid"),
                        PersistentDataType.STRING,
                        uuid.toString()
                    )
                } catch (_: Exception) {
                }
            }
        }

        config.pdc.forEach { (key, value) ->
            val namespacedKey = if (key.contains(":")) {
                val parts = key.split(":", limit = 2)
                NamespacedKey(parts[0], parts[1])
            } else {
                NamespacedKey("coreplugin", key)
            }
            builder.writeNBT(namespacedKey, PersistentDataType.STRING, value)
        }

        return builder
    }
}
