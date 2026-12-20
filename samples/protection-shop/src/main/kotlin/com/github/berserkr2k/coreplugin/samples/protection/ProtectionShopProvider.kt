package com.github.berserkr2k.coreplugin.samples.protection

import com.github.berserkr2k.coreplugin.api.framework.shop.ShopCategory
import com.github.berserkr2k.coreplugin.api.framework.shop.ShopEntry
import com.github.berserkr2k.coreplugin.api.framework.shop.ShopProvider
import com.github.berserkr2k.coreplugin.api.framework.shop.ShopService
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import java.math.BigDecimal

/**
 * Sample implementation of [ShopProvider] for protection block items.
 */
class ProtectionShopProvider(override val plugin: Plugin) : ShopProvider {

    override fun onRegister(shop: ShopService) {
        plugin.logger.info("ProtectionShopProvider initialized and registered.")
    }

    override fun onUnregister() {
        plugin.logger.info("ProtectionShopProvider unregistered.")
    }

    override fun getCategories(player: Player): Collection<ShopCategory> {
        return listOf(ProtectionCategory(plugin))
    }
}

class ProtectionCategory(private val plugin: Plugin) : ShopCategory {
    override val id: NamespacedKey = NamespacedKey(plugin, "protection_blocks")
    override val title: Component = Component.text("Bloques de Protección", NamedTextColor.YELLOW, TextDecoration.BOLD)
    override val icon: ItemStack = ItemStack(Material.SHIELD)
    override val order: Int = 15
    override val permission: String? = "protection.shop.use"

    override fun entries(player: Player): Collection<ShopEntry> {
        return listOf(
            ProtectionEntry(plugin, "iron_protection", Material.IRON_BLOCK, "Protección 16x16", 16, 500.0, 10),
            ProtectionEntry(plugin, "gold_protection", Material.GOLD_BLOCK, "Protección 32x32", 32, 1500.0, 20),
            ProtectionEntry(plugin, "diamond_protection", Material.DIAMOND_BLOCK, "Protección 64x64", 64, 5000.0, 30)
        )
    }
}

class ProtectionEntry(
    private val plugin: Plugin,
    val tierId: String,
    val material: Material,
    val displayNameStr: String,
    val radius: Int,
    val cost: Double,
    override val order: Int
) : ShopEntry {
    override val id: NamespacedKey = NamespacedKey(plugin, tierId)
    override val tags: Set<String> = setOf("protection", "land", "utility")

    override fun previewItem(player: Player): ItemStack {
        val stack = ItemStack(material)
        val meta = stack.itemMeta
        meta.displayName(Component.text(displayNameStr, NamedTextColor.GOLD, TextDecoration.BOLD))
        meta.lore(
            listOf(
                Component.text("Protege un radio de ${radius}x${radius} bloques", NamedTextColor.GRAY),
                Component.text("Colócalo en tu parcela para activar", NamedTextColor.GRAY)
            )
        )
        stack.itemMeta = meta
        return stack
    }

    override fun createPurchasedItem(player: Player, amount: Int): ItemStack {
        val stack = ItemStack(material, amount)
        val meta = stack.itemMeta
        meta.displayName(Component.text(displayNameStr, NamedTextColor.GOLD, TextDecoration.BOLD))
        val pdc = meta.persistentDataContainer
        pdc.set(NamespacedKey(plugin, "protection_tier"), PersistentDataType.STRING, tierId)
        pdc.set(NamespacedKey(plugin, "protection_radius"), PersistentDataType.INTEGER, radius)
        pdc.set(NamespacedKey(plugin, "owner_uuid"), PersistentDataType.STRING, player.uniqueId.toString())
        stack.itemMeta = meta
        return stack
    }

    override fun buyPrice(player: Player): BigDecimal = BigDecimal.valueOf(cost)
    override fun sellPrice(player: Player): BigDecimal? = null
}
