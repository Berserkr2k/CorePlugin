package com.github.berserkr2k.coreplugin.feature.shop

import com.github.berserkr2k.coreplugin.api.framework.shop.ShopCategory
import com.github.berserkr2k.coreplugin.api.framework.shop.ShopEntry
import com.github.berserkr2k.coreplugin.api.framework.shop.ShopProvider
import com.github.berserkr2k.coreplugin.api.framework.shop.ShopService
import com.github.berserkr2k.coreplugin.api.framework.shop.exception.DuplicateShopCategoryException
import com.github.berserkr2k.coreplugin.infrastructure.mechanics.shop.ShopServiceImpl
import net.kyori.adventure.text.Component
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

class ExternalShopApiTest {

    private class MockShopProvider(
        override val plugin: Plugin,
        override val namespace: String,
        private val categoriesList: List<ShopCategory>
    ) : ShopProvider {
        var registeredCalled = false
        var unregisteredCalled = false

        override fun onRegister(shop: ShopService) {
            registeredCalled = true
        }

        override fun onUnregister() {
            unregisteredCalled = true
        }

        override fun getCategories(player: Player): Collection<ShopCategory> = categoriesList
    }

    private class MockShopCategory(
        override val id: NamespacedKey,
        override val title: Component = Component.text("Mock Category"),
        override val order: Int = 0,
        override val permission: String? = null
    ) : ShopCategory {
        override val icon: ItemStack get() = throw UnsupportedOperationException("Not needed for API test")
        override fun entries(player: Player): Collection<ShopEntry> = emptyList()
    }

    private fun createMockPlugin(name: String): Plugin {
        val p = mock(Plugin::class.java)
        `when`(p.name).thenReturn(name)
        `when`(p.getName()).thenReturn(name)
        return p
    }

    @Test
    fun `test provider lifecycle and category aggregation`() {
        val plugin1 = createMockPlugin("PluginOne")
        val key1 = NamespacedKey("pluginone", "blocks")
        val cat1 = MockShopCategory(key1, order = 10)
        val provider1 = MockShopProvider(plugin1, "pluginone", listOf(cat1))

        val service = ShopServiceImpl()
        service.registerProvider(provider1)

        assertTrue(provider1.registeredCalled)

        val player = mock(Player::class.java)
        val categories = service.getCategories(player)

        assertEquals(1, categories.size)
        assertEquals(key1, categories.first().id)

        service.unregisterProvider(provider1)
        assertTrue(provider1.unregisteredCalled)
        assertTrue(service.getCategories(player).isEmpty())
    }

    @Test
    fun `test category sorting by order`() {
        val plugin1 = createMockPlugin("PluginOne")

        val catHigh = MockShopCategory(NamespacedKey("pluginone", "high_order"), order = 100)
        val catLow = MockShopCategory(NamespacedKey("pluginone", "low_order"), order = 5)
        val provider = MockShopProvider(plugin1, "pluginone", listOf(catHigh, catLow))

        val service = ShopServiceImpl()
        service.registerProvider(provider)

        val player = mock(Player::class.java)
        val categories = service.getCategories(player).toList()

        assertEquals(2, categories.size)
        assertEquals("low_order", categories[0].id.key)
        assertEquals("high_order", categories[1].id.key)
    }

    @Test
    fun `test fail-fast duplicate category detection`() {
        val plugin1 = createMockPlugin("PluginOne")
        val plugin2 = createMockPlugin("PluginTwo")

        val sharedKey = NamespacedKey("shared", "blocks")

        val cat1 = MockShopCategory(sharedKey)
        val cat2 = MockShopCategory(sharedKey)

        val provider1 = MockShopProvider(plugin1, "pluginone", listOf(cat1))
        val provider2 = MockShopProvider(plugin2, "plugintwo", listOf(cat2))

        val service = ShopServiceImpl()
        service.registerProvider(provider1)
        service.registerProvider(provider2)

        val player = mock(Player::class.java)
        assertThrows(DuplicateShopCategoryException::class.java) {
            service.getCategories(player)
        }
    }

    @Test
    fun `test category permission filtering`() {
        val plugin1 = createMockPlugin("PluginOne")

        val publicCat = MockShopCategory(NamespacedKey("pluginone", "public"), permission = null)
        val adminCat = MockShopCategory(NamespacedKey("pluginone", "admin"), permission = "shop.admin")
        val provider = MockShopProvider(plugin1, "pluginone", listOf(publicCat, adminCat))

        val service = ShopServiceImpl()
        service.registerProvider(provider)

        val regularPlayer = mock(Player::class.java)
        `when`(regularPlayer.hasPermission("shop.admin")).thenReturn(false)

        val adminPlayer = mock(Player::class.java)
        `when`(adminPlayer.hasPermission("shop.admin")).thenReturn(true)

        val regularCategories = service.getCategories(regularPlayer)
        assertEquals(1, regularCategories.size)
        assertEquals("public", regularCategories.first().id.key)

        val adminCategories = service.getCategories(adminPlayer)
        assertEquals(2, adminCategories.size)
    }
}
