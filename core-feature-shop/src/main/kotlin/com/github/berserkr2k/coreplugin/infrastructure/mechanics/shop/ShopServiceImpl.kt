package com.github.berserkr2k.coreplugin.infrastructure.mechanics.shop

import com.github.berserkr2k.coreplugin.api.framework.shop.ShopCategory
import com.github.berserkr2k.coreplugin.api.framework.shop.ShopProvider
import com.github.berserkr2k.coreplugin.api.framework.shop.ShopService
import com.github.berserkr2k.coreplugin.api.framework.shop.exception.DuplicateShopCategoryException
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Implementation of public [ShopService] API contract managing dynamic provider registries.
 */
class ShopServiceImpl : ShopService {

    private val providers = CopyOnWriteArrayList<ShopProvider>()
    private val categoryOwners = ConcurrentHashMap<NamespacedKey, String>()

    override fun registerProvider(provider: ShopProvider) {
        providers.addIfAbsent(provider)
        provider.onRegister(this)
    }

    override fun unregisterProvider(provider: ShopProvider) {
        if (providers.remove(provider)) {
            categoryOwners.entries.removeIf { it.value == provider.namespace }
            provider.onUnregister()
        }
    }

    override fun getCategories(player: Player): Collection<ShopCategory> {
        val aggregated = mutableMapOf<NamespacedKey, ShopCategory>()

        for (provider in providers) {
            val categories = provider.getCategories(player)
            for (category in categories) {
                val key = category.id
                val existingNamespace = categoryOwners[key]
                if (existingNamespace != null && existingNamespace != provider.namespace) {
                    throw DuplicateShopCategoryException(key, existingNamespace, provider.namespace)
                }
                categoryOwners[key] = provider.namespace

                if (category.permission == null || player.hasPermission(category.permission!!)) {
                    aggregated[key] = category
                }
            }
        }

        return aggregated.values.sortedBy { it.order }
    }

    override fun getCategory(player: Player, id: NamespacedKey): ShopCategory? {
        return getCategories(player).firstOrNull { it.id == id }
    }
}
