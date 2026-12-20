package com.github.berserkr2k.coreplugin.infrastructure.shop

import com.github.berserkr2k.coreplugin.api.config.ItemConfig
import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.framework.menu.FillerConfig
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuConfig
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuItemConfig
import java.io.File

internal object ShopDefaults {

    val categoriesMenu = MenuConfig(
        title = "<gold><bold>Mercado Dinámico</bold></gold>",
        size = 27,
        filler = FillerConfig(
            enabled = true,
            item = ItemConfig(
                material = "GRAY_STAINED_GLASS_PANE",
                displayName = " "
            )
        ),
        items = mapOf(
            "blocks" to MenuItemConfig(
                slots = listOf(11),
                item = ItemConfig(
                    material = "BRICKS",
                    displayName = "<yellow><bold>Bloques de Construcción</bold></yellow>",
                    lore = listOf(
                        "<gray>Explora y comercia con bloques</gray>",
                        "<gray>estructurales y decorativos.</gray>",
                        "",
                        "<yellow>▶ Haz clic para abrir</yellow>"
                    )
                ),
                action = "open_shop_blocks"
            ),
            "food" to MenuItemConfig(
                slots = listOf(13),
                item = ItemConfig(
                    material = "COOKED_BEEF",
                    displayName = "<gold><bold>Alimentos y Comida</bold></gold>",
                    lore = listOf(
                        "<gray>Compra raciones de comida o vende</gray>",
                        "<gray>los excedentes de tus granjas.</gray>",
                        "",
                        "<yellow>▶ Haz clic para abrir</yellow>"
                    )
                ),
                action = "open_shop_food"
            ),
            "minerals" to MenuItemConfig(
                slots = listOf(15),
                item = ItemConfig(
                    material = "DIAMOND",
                    displayName = "<aqua><bold>Minerales y Materiales</bold></aqua>",
                    lore = listOf(
                        "<gray>El corazón de la economía.</gray>",
                        "<gray>Fluctuaciones constantes de precios.</gray>",
                        "",
                        "<yellow>▶ Haz clic para abrir</yellow>"
                    )
                ),
                action = "open_shop_minerals"
            ),
            "history" to MenuItemConfig(
                slots = listOf(22),
                item = ItemConfig(
                    material = "BOOK",
                    displayName = "<gray><bold>📜 Historial de Transacciones</bold></gray>",
                    lore = listOf(
                        "<gray>Ver tus compras y ventas</gray>",
                        "<gray>realizadas en los últimos 7 días.</gray>",
                        "",
                        "<yellow>▶ Haz clic para abrir historial</yellow>"
                    )
                ),
                action = "open_shop_history"
            )
        )
    )

    val historyMenu = MenuConfig(
        title = "<dark_gray><bold>Historial (7 días)</bold></dark_gray>",
        size = 54,
        paginated = true,
        dynamicSlots = (9..44).toList(),
        previousPageSlot = 45,
        nextPageSlot = 53,
        previousPageItem = ItemConfig(material = "ARROW", displayName = "<yellow>◀ Página Anterior</yellow>"),
        nextPageItem = ItemConfig(material = "ARROW", displayName = "<yellow>Siguiente Página ▶</yellow>"),
        filler = FillerConfig(
            enabled = true,
            item = ItemConfig(
                material = "GRAY_STAINED_GLASS_PANE",
                displayName = " "
            )
        )
    )

    fun seedDefaultCategoryFiles(categoriesDir: File, configService: ConfigService) {
        seedIfAbsent(
            categoriesDir, "blocks.conf", configService,
            ShopConfig(
                shopId = "blocks",
                displayName = "<yellow>Tienda de Bloques</yellow>",
                guiSize = 45,
                items = listOf(
                    ShopItemConfig("STONE", "2.0", guiSlot = 10),
                    ShopItemConfig("COBBLESTONE", "1.0", guiSlot = 11),
                    ShopItemConfig("OAK_LOG", "5.0", guiSlot = 12),
                    ShopItemConfig("OAK_PLANKS", "1.5", guiSlot = 13),
                    ShopItemConfig("GLASS", "3.0", guiSlot = 14)
                )
            )
        )
        seedIfAbsent(
            categoriesDir, "food.conf", configService,
            ShopConfig(
                shopId = "food",
                displayName = "<gold>Tienda de Comida</gold>",
                guiSize = 45,
                items = listOf(
                    ShopItemConfig("BREAD", "4.0", guiSlot = 11),
                    ShopItemConfig("COOKED_BEEF", "8.0", guiSlot = 13),
                    ShopItemConfig("GOLDEN_APPLE", "50.0", guiSlot = 15)
                )
            )
        )
        seedIfAbsent(
            categoriesDir, "minerals.conf", configService,
            ShopConfig(
                shopId = "minerals",
                displayName = "<aqua>Tienda de Minerales</aqua>",
                guiSize = 45,
                items = listOf(
                    ShopItemConfig("COAL", "5.0", guiSlot = 10),
                    ShopItemConfig("IRON_INGOT", "15.0", guiSlot = 11),
                    ShopItemConfig("GOLD_INGOT", "35.0", guiSlot = 12),
                    ShopItemConfig("DIAMOND", "120.0", guiSlot = 14),
                    ShopItemConfig("EMERALD", "150.0", guiSlot = 15),
                    ShopItemConfig("NETHERITE_INGOT", "800.0", guiSlot = 16)
                )
            )
        )
    }

    private fun seedIfAbsent(categoriesDir: File, name: String, configService: ConfigService, shopConfig: ShopConfig) {
        val file = File(categoriesDir, name)
        if (!file.exists()) configService.saveConfig(file, ShopConfig::class.java, shopConfig)
    }
}
