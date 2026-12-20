package com.github.berserkr2k.coreplugin.platform.paper

import com.destroystokyo.paper.profile.PlayerProfile
import com.destroystokyo.paper.profile.ProfileProperty
import com.github.berserkr2k.coreplugin.api.framework.data.DataKey
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilder
import com.github.berserkr2k.coreplugin.api.framework.item.ItemFlagSelector
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.enchantments.Enchantment
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.Damageable
import org.bukkit.inventory.meta.ItemMeta
import org.bukkit.inventory.meta.LeatherArmorMeta
import org.bukkit.inventory.meta.PotionMeta
import org.bukkit.inventory.meta.SkullMeta
import org.bukkit.persistence.PersistentDataType
import org.bukkit.potion.PotionType
import java.util.UUID

class ItemBuilderImpl(private var itemStack: ItemStack) : ItemBuilder, ItemFlagSelector {

    private inline fun updateMeta(block: (ItemMeta) -> Unit) {
        val meta = itemStack.itemMeta ?: return
        block(meta)
        itemStack.itemMeta = meta
    }

    override fun type(material: Material): ItemBuilder {
        itemStack = itemStack.withType(material)
        return this
    }

    override fun amount(amount: Int): ItemBuilder {
        itemStack.amount = amount
        return this
    }

    override fun name(name: Component): ItemBuilder {
        updateMeta { meta ->
            var comp = name
            if (comp.decoration(TextDecoration.ITALIC) == TextDecoration.State.NOT_SET) {
                comp = comp.decoration(TextDecoration.ITALIC, TextDecoration.State.FALSE)
            }
            meta.displayName(comp)
        }
        return this
    }

    override fun lore(lines: List<Component>): ItemBuilder {
        updateMeta { meta ->
            meta.lore(lines.map { line ->
                var comp = line
                if (comp.decoration(TextDecoration.ITALIC) == TextDecoration.State.NOT_SET) {
                    comp = comp.decoration(TextDecoration.ITALIC, TextDecoration.State.FALSE)
                }
                comp
            })
        }
        return this
    }

    override fun lore(vararg lines: Component): ItemBuilder = lore(lines.toList())

    override fun enchant(enchantment: Enchantment, level: Int): ItemBuilder {
        updateMeta { meta ->
            meta.addEnchant(enchantment, level, true)
        }
        return this
    }

    override fun flag(vararg flags: ItemFlag): ItemFlagSelector {
        updateMeta { meta ->
            meta.addItemFlags(*flags)
        }
        return this
    }

    override fun customModelData(data: Int): ItemBuilder {
        updateMeta { meta ->
            val component = meta.customModelDataComponent
            component.floats = listOf(data.toFloat())
            meta.setCustomModelDataComponent(component)
        }
        return this
    }

    override fun skullTexture(base64: String): ItemBuilder {
        updateMeta { meta ->
            if (meta is SkullMeta) {
                try {
                    val profile = Bukkit.createProfile(UUID.randomUUID(), null)
                    profile.setProperty(ProfileProperty("textures", base64))
                    meta.playerProfile = profile
                } catch (_: Exception) {
                }
            }
        }
        return this
    }

    override fun skullProfile(profile: PlayerProfile): ItemBuilder {
        updateMeta { meta ->
            if (meta is SkullMeta) {
                meta.playerProfile = profile
            }
        }
        return this
    }

    override fun glint(enabled: Boolean): ItemBuilder {
        updateMeta { meta ->
            meta.setEnchantmentGlintOverride(enabled)
        }
        return this
    }

    override fun <T, Z : Any> writeNBT(key: NamespacedKey, type: PersistentDataType<T, Z>, value: Z): ItemBuilder {
        updateMeta { meta ->
            meta.persistentDataContainer.set(key, type, value)
        }
        return this
    }

    override fun <T : Any> data(key: DataKey<T>, value: T): ItemBuilder {
        updateMeta { meta ->
            meta.persistentDataContainer.set(key.key, key.type, value)
        }
        return this
    }

    override fun itemId(id: NamespacedKey): ItemBuilder {
        return data(DataKey.namespacedKey("core", "item_id"), id)
    }

    override fun build(): ItemStack = itemStack

    internal fun applySkullOwner(playerName: String): ItemBuilder {
        updateMeta { meta ->
            if (meta is SkullMeta) {
                try {
                    val profile = Bukkit.createProfile(playerName)
                    profile.complete()
                    meta.playerProfile = profile
                } catch (_: Exception) {
                    meta.owningPlayer = Bukkit.getOfflinePlayer(playerName)
                }
            }
        }
        return this
    }

    fun unbreakable(unbreakable: Boolean): ItemBuilder {
        updateMeta { it.isUnbreakable = unbreakable }
        return this
    }

    fun potionType(type: String?): ItemBuilder {
        if (type != null) {
            updateMeta { meta ->
                if (meta is PotionMeta) {
                    try {
                        meta.basePotionType = PotionType.valueOf(type.uppercase())
                    } catch (_: Exception) {
                    }
                }
            }
        }
        return this
    }

    fun leatherColor(hexColor: String?): ItemBuilder {
        if (hexColor != null) {
            updateMeta { meta ->
                if (meta is LeatherArmorMeta) {
                    try {
                        val colorStr = hexColor.replace("#", "")
                        meta.setColor(Color.fromRGB(colorStr.toInt(16)))
                    } catch (_: Exception) {
                    }
                }
            }
        }
        return this
    }

    fun leatherColor(color: Color?): ItemBuilder {
        if (color != null) {
            updateMeta { meta ->
                if (meta is LeatherArmorMeta) {
                    meta.setColor(color)
                }
            }
        }
        return this
    }

    fun damage(dmg: Int?): ItemBuilder {
        if (dmg != null) {
            updateMeta { meta ->
                if (meta is Damageable) {
                    meta.damage = dmg
                }
            }
        }
        return this
    }
}
