package com.github.berserkr2k.coreplugin.infrastructure.mechanics.shop

import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory
import com.github.berserkr2k.coreplugin.api.config.ItemConfig
import com.github.berserkr2k.coreplugin.api.framework.shop.ShopCategory
import com.github.berserkr2k.coreplugin.api.framework.shop.ShopEntry
import com.github.berserkr2k.coreplugin.api.framework.shop.ShopProvider
import com.github.berserkr2k.coreplugin.common.ColorUtility
import net.kyori.adventure.text.Component
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import java.math.BigDecimal

/**
 * Internal [ShopProvider] wrapping HOCON configuration files (blocks.conf, food.conf, etc.)
 * under the "core" namespace.
 */
class ConfigShopProvider(
    override val plugin: Plugin,
    private val shopManager: ShopManager,
    private val priceEngine: ShopPriceEngine,
    private val itemBuilderFactory: ItemBuilderFactory
) : ShopProvider {

    override val namespace: String = "core"

    override fun getCategories(player: Player): Collection<ShopCategory> {
        return shopManager.categories.values.map { shopCfg ->
            HoconShopCategory(
                plugin = plugin,
                shopConfig = shopCfg,
                shopManager = shopManager,
                priceEngine = priceEngine,
                itemBuilderFactory = itemBuilderFactory
            )
        }
    }

    private class HoconShopCategory(
        private val plugin: Plugin,
        private val shopConfig: ShopConfig,
        private val shopManager: ShopManager,
        private val priceEngine: ShopPriceEngine,
        private val itemBuilderFactory: ItemBuilderFactory
    ) : ShopCategory {

        override val id: NamespacedKey = NamespacedKey(plugin, shopConfig.shopId)
        override val title: Component = ColorUtility.parse(shopConfig.displayName)

        override val icon: ItemStack
            get() {
                val firstMat = shopConfig.items.firstOrNull()?.material ?: "STONE"
                val mat = Material.matchMaterial(firstMat) ?: Material.STONE
                return itemBuilderFactory.create(mat).name(title).build()
            }

        override val order: Int = shopConfig.items.firstOrNull()?.guiSlot ?: 0

        override fun entries(player: Player): Collection<ShopEntry> {
            return shopConfig.items.map { itemCfg ->
                HoconShopEntry(
                    plugin = plugin,
                    itemConfig = itemCfg,
                    shopConfig = shopConfig,
                    shopManager = shopManager,
                    priceEngine = priceEngine,
                    itemBuilderFactory = itemBuilderFactory
                )
            }
        }
    }

    private class HoconShopEntry(
        private val plugin: Plugin,
        val itemConfig: ShopItemConfig,
        val shopConfig: ShopConfig,
        private val shopManager: ShopManager,
        private val priceEngine: ShopPriceEngine,
        private val itemBuilderFactory: ItemBuilderFactory
    ) : ShopEntry {

        override val id: NamespacedKey = NamespacedKey(plugin, priceEngine.getItemId(itemConfig))
        override val order: Int = itemConfig.guiSlot
        override val isDynamic: Boolean = true

        override fun previewItem(player: Player): ItemStack {
            return itemBuilderFactory.create(
                ItemConfig(
                    material = itemConfig.material,
                    customModelData = itemConfig.customModelData,
                    enchantments = itemConfig.enchantments,
                    displayName = itemConfig.displayName,
                    lore = itemConfig.lore
                )
            ).build()
        }

        override fun createPurchasedItem(player: Player, amount: Int): ItemStack {
            val stack = itemBuilderFactory.create(
                ItemConfig(
                    material = itemConfig.material,
                    customModelData = itemConfig.customModelData,
                    enchantments = itemConfig.enchantments,
                    displayName = itemConfig.displayName,
                    lore = itemConfig.lore
                )
            ).build()
            stack.amount = amount
            return stack
        }

        override fun buyPrice(player: Player): BigDecimal? {
            if (!itemConfig.allowBuy) return null
            return priceEngine.getBuyPrice(itemConfig, shopManager.marketConfig)
        }

        override fun sellPrice(player: Player): BigDecimal? {
            if (!itemConfig.allowSell) return null
            return priceEngine.getSellPrice(itemConfig, shopManager.marketConfig)
        }
    }
}
