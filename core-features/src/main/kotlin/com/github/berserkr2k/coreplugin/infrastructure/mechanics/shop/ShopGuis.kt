package com.github.berserkr2k.coreplugin.infrastructure.mechanics.shop

import com.github.berserkr2k.coreplugin.common.ColorUtility
import com.github.berserkr2k.coreplugin.api.core.message.PlaceholderContext
import com.github.berserkr2k.coreplugin.api.framework.menu.*
import com.github.berserkr2k.coreplugin.api.framework.item.*
import com.github.berserkr2k.coreplugin.api.config.ItemConfig
import com.github.berserkr2k.coreplugin.api.framework.economy.EconomyService
import com.github.berserkr2k.coreplugin.common.TransactionLockManager
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.NamespacedKey
import org.bukkit.persistence.PersistentDataType
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.Damageable
import org.bukkit.plugin.Plugin
import java.math.BigDecimal
import java.math.RoundingMode

import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler

class ShopGuis(
    private val plugin: Plugin,
    private val shopManager: ShopManager,
    private val priceEngine: ShopPriceEngine,
    private val shopService: com.github.berserkr2k.coreplugin.api.framework.shop.ShopService,
    private val cache: ShopMarketCache,
    private val deliveryQueue: ShopDeliveryQueue,
    private val messageService: MessageService,
    private val menuService: MenuService,
    private val itemFactory: ItemBuilderFactory,
    private val economyService: EconomyService,
    private val regionTaskScheduler: RegionTaskScheduler
) {
    private val itemBuilderFactory = itemFactory

    init {
        // Registrar acciones dinámicas para abrir las tiendas de forma local al instanciar el menú
    }




    fun openCategoriesMenu(player: Player) {
        if (!shopManager.marketReady) {
            messageService.send(player, ShopMessages.MARKET_REGULATING)
            return
        }

        val config = shopManager.categoriesMenu
        val title = ColorUtility.parse(config.title)
        val size = config.size

        val builder = menuService.createBuilder()
            .title(title)
            .slots(size)

        if (config.filler.enabled) {
            val filler = itemBuilderFactory.create(config.filler.item).build()
            builder.fill(Button.builder().icon(filler).build())
        }

        val categories = shopService.getCategories(player)
        categories.forEachIndexed { index, category ->
            val slot = if (category.order in 0 until size) category.order else (10 + index)
            if (slot in 0 until size) {
                val btn = Button.builder()
                    .icon(category.icon)
                    .onClick { p ->
                        val openEvent = com.github.berserkr2k.coreplugin.api.framework.shop.event.ShopCategoryOpenEvent(p, category)
                        Bukkit.getPluginManager().callEvent(openEvent)
                        if (!openEvent.isCancelled) {
                            openCategoryMenu(p, category.id.key)
                        }
                    }
                    .build()
                builder.button(slot, btn)
            }
        }

        val historySlot = size - 5
        val historyItem = itemBuilderFactory.create(
            ItemConfig(material = "BOOK", displayName = "<gray><bold>📜 Historial de Transacciones</bold></gray>")
        ).build()
        builder.button(historySlot, Button.builder().icon(historyItem).onClick { p -> openHistoryMenu(p) }.build())

        builder.build().open(player)
    }

    fun openHistoryMenu(player: Player) {
        if (!shopManager.marketReady) {
            messageService.send(player, ShopMessages.MARKET_REGULATING)
            return
        }

        priceEngine.getPlayerTransactionHistory(player.uniqueId).thenAccept { history ->
            regionTaskScheduler.runAtEntity(player, Runnable {
                if (!player.isOnline) return@Runnable

                val config = shopManager.historyMenu
                val title = ColorUtility.parse(config.title)
                val size = config.size
                val builder = menuService.createBuilder()
                    .title(title)
                    .slots(size)

                // Fondo de cristal gris (o el configurado en filler)
                if (config.filler.enabled) {
                    val filler = itemBuilderFactory.create(config.filler.item).build()
                    val fillerBtn = Button.builder().icon(filler).build()
                    builder.fill(fillerBtn)
                }

                // Botón de retorno al selector
                val backMatStr = shopManager.displayConfig.backItemMaterial
                val backMat = Material.matchMaterial(backMatStr) ?: Material.BARRIER
                val backName = shopManager.displayConfig.backItemName
                val backLore = shopManager.displayConfig.backItemLore

                val backItem = itemFactory.create(backMat)
                    .name(ColorUtility.parse(backName))
                    .lore(backLore.map { ColorUtility.parse(it) })
                    .build()

                val backSlot = size - 5
                val backBtn = Button.builder()
                    .icon(backItem)
                    .onClick { p -> openCategoriesMenu(p) }
                    .build()
                builder.button(backSlot, backBtn)

                // Elementos paginados
                builder.placePaginatedItems(
                    config,
                    history,
                    config.previousPageItem,
                    config.nextPageItem
                ) { record, slot ->
                    val matName = record.itemId.substringBefore("_").uppercase()
                    val mat = Material.matchMaterial(matName) ?: org.bukkit.Material.PAPER
                    
                    val nameFormat = if (record.type.equals("BUY", ignoreCase = true)) {
                        shopManager.displayConfig.historyItemBuyFormat
                    } else {
                        shopManager.displayConfig.historyItemSellFormat
                    }
                    val displayName = nameFormat.replace("<material>", mat.name.replace("_", " "))

                    val datePattern = shopManager.displayConfig.historyDateFormat
                    val sdf = try {
                        java.text.SimpleDateFormat(datePattern, java.util.Locale.US)
                    } catch (e: Exception) {
                        java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss", java.util.Locale.US)
                    }
                    val dateStr = sdf.format(java.util.Date(record.timestamp))

                    val totalFormatted = economyService.formatBalance(shopManager.marketConfig.currencyId, record.totalPrice)
                    val lore = shopManager.displayConfig.historyItemLoreFormat.map { line ->
                        line.replace("<category>", record.shopId)
                            .replace("<quantity>", record.quantity.toString())
                            .replace("<total>", totalFormatted)
                            .replace("<date>", dateStr)
                    }

                    val item = itemFactory.create(mat)
                        .name(ColorUtility.parse(displayName))
                        .lore(lore.map { ColorUtility.parse(it) })
                        .build()

                    val btn = Button.builder().icon(item).build()
                    builder.button(slot, btn)
                }

                builder.build().open(player)
            })
        }.exceptionally { ex ->
            plugin.logger.severe("Fallo al abrir historial de transacciones para ${player.name}: ${ex.message}")
            regionTaskScheduler.runAtEntity(player, Runnable {
                if (player.isOnline) {
                    messageService.send(player, ShopMessages.HISTORY_ERROR)
                }
            })
            null
        }
    }

    fun openCategoryMenu(player: Player, shopId: String) {
        if (!shopManager.marketReady) {
            messageService.send(player, ShopMessages.MARKET_REGULATING)
            return
        }
 
        val categoryConfig = shopManager.categories[shopId] ?: return
        val size = categoryConfig.guiSize
        val title = ColorUtility.parse(categoryConfig.displayName)
 
        val builder = menuService.createBuilder()
            .title(title)
            .slots(size)
 
        // Fondo de cristal gris
        val filler = itemBuilderFactory.create(
            ItemConfig(material = "GRAY_STAINED_GLASS_PANE", displayName = " ")
        ).build()
        val fillerBtn = Button.builder().icon(filler).build()
        builder.fill(fillerBtn)
 
        // Botón de retorno al selector configurable
        val backMatStr = categoryConfig.backItemMaterial ?: shopManager.displayConfig.backItemMaterial
        val backMat = Material.matchMaterial(backMatStr) ?: Material.BARRIER
        val backName = categoryConfig.backItemName ?: shopManager.displayConfig.backItemName
        val backLoreStr = if (categoryConfig.backItemLore.isNotEmpty()) categoryConfig.backItemLore else shopManager.displayConfig.backItemLore
 
        val backItem = itemBuilderFactory.create(
            ItemConfig(
                material = backMat.name,
                displayName = backName,
                lore = backLoreStr
            )
        ).build()
 
        val backSlot = size - 5
        val backBtn = Button.builder()
            .icon(backItem)
            .onClick { p -> openCategoriesMenu(p) }
            .build()
        builder.button(backSlot, backBtn)
 
        if (categoryConfig.paginated) {
            // Utilizar el sistema de paginación de CustomMenu mapeando los parámetros de ShopConfig
            val dummyMenuConfig = MenuConfig(
                title = categoryConfig.displayName,
                size = categoryConfig.guiSize,
                paginated = true,
                dynamicSlots = categoryConfig.dynamicSlots,
                previousPageSlot = categoryConfig.previousPageSlot,
                nextPageSlot = categoryConfig.nextPageSlot,
                previousPageItem = categoryConfig.previousPageItem,
                nextPageItem = categoryConfig.nextPageItem,
                items = mapOf("back" to MenuItemConfig(slots = listOf(backSlot))) // Proteger el slot de volver
            )
 
            builder.placePaginatedItems(
                dummyMenuConfig,
                categoryConfig.items,
                categoryConfig.previousPageItem,
                categoryConfig.nextPageItem
            ) { itemConfig, slot ->
                val baseItem = itemBuilderFactory.create(
                    ItemConfig(
                        material = itemConfig.material,
                        customModelData = itemConfig.customModelData,
                        enchantments = itemConfig.enchantments,
                        displayName = itemConfig.displayName,
                        lore = itemConfig.lore
                    )
                ).build()
 
                val enrichedItem = enrichItemLore(itemConfig, baseItem)
                val btn = Button.builder()
                    .icon(enrichedItem)
                    .onClick { p -> openQuantitySubGui(p, shopId, itemConfig) }
                    .build()
                builder.button(slot, btn)
            }
        } else {
            // Cargar ítems de la categoría de forma clásica
            val occupiedSlots = mutableSetOf<Int>()
            occupiedSlots.add(backSlot)
 
            categoryConfig.items.forEach { itemConfig ->
                val baseItem = itemBuilderFactory.create(
                    ItemConfig(
                        material = itemConfig.material,
                        customModelData = itemConfig.customModelData,
                        enchantments = itemConfig.enchantments,
                        displayName = itemConfig.displayName,
                        lore = itemConfig.lore
                    )
                ).build()
 
                val enrichedItem = enrichItemLore(itemConfig, baseItem)
                val suggestedSlot = itemConfig.guiSlot
 
                val targetSlot = if (suggestedSlot in 0 until size && suggestedSlot != backSlot) {
                    suggestedSlot
                } else {
                    var foundSlot = -1
                    for (s in 10 until size - 9) {
                        if (s == backSlot || s in occupiedSlots) continue
                        foundSlot = s
                        break
                    }
                    foundSlot
                }
 
                if (targetSlot != -1) {
                    occupiedSlots.add(targetSlot)
                    val btn = Button.builder()
                        .icon(enrichedItem)
                        .onClick { p -> openQuantitySubGui(p, shopId, itemConfig) }
                        .build()
                    builder.button(targetSlot, btn)
                }
            }
        }
 
        builder.build().open(player)
    }

    private fun enrichItemLore(item: ShopItemConfig, itemStack: ItemStack): ItemStack {
        val meta = itemStack.itemMeta ?: return itemStack
        
        // Sobrescribir displayName con la identidad específica si está configurada
        if (item.displayName != null) {
            meta.displayName(ColorUtility.parse(item.displayName))
        }

        val buyPrice = priceEngine.getBuyPrice(item, shopManager.marketConfig)
        val sellPrice = priceEngine.getSellPrice(item, shopManager.marketConfig)

        val taxRate = shopManager.marketConfig.taxRate
        val taxBuy = buyPrice.multiply(BigDecimal(taxRate)).divide(BigDecimal.ONE.add(BigDecimal(taxRate)), 2, RoundingMode.HALF_UP)
        val taxSell = sellPrice.multiply(BigDecimal(taxRate)).divide(BigDecimal.ONE.add(BigDecimal(taxRate)), 2, RoundingMode.HALF_UP)

        val itemId = priceEngine.getItemId(item)
        val buys = cache.buyVolumeCache[itemId] ?: 0
        val sells = cache.sellVolumeCache[itemId] ?: 0
        val netVolume = buys - sells

        val trend = if (netVolume > 0) shopManager.displayConfig.trendUp else if (netVolume < 0) shopManager.displayConfig.trendDown else shopManager.displayConfig.trendStable

        val newLore = mutableListOf<String>()

        // 1. Agregar descripción estética/histórica exclusiva del ítem (Identidad Específica)
        item.lore.forEach { line ->
            newLore.add(line)
        }
        if (item.lore.isNotEmpty()) {
            newLore.add("") // Separador estético
        }

        // 2. Agregar formato transaccional genérico reutilizable (Estructura Genérica de messages.conf)
        newLore.add(shopManager.displayConfig.loreSeparator)
        if (item.allowBuy) {
            newLore.add(shopManager.displayConfig.buyPriceFormat.replace("<price>", economyService.formatBalance(shopManager.marketConfig.currencyId, buyPrice)))
            newLore.add(shopManager.displayConfig.buyTaxFormat.replace("<tax>", economyService.formatBalance(shopManager.marketConfig.currencyId, taxBuy)))
        } else {
            newLore.add(shopManager.displayConfig.buyDisabled)
        }
        if (item.allowSell) {
            newLore.add(shopManager.displayConfig.sellPriceFormat.replace("<price>", economyService.formatBalance(shopManager.marketConfig.currencyId, sellPrice)))
            newLore.add(shopManager.displayConfig.sellTaxFormat.replace("<tax>", economyService.formatBalance(shopManager.marketConfig.currencyId, taxSell)))
        } else {
            newLore.add(shopManager.displayConfig.sellDisabled)
        }
        newLore.add(shopManager.displayConfig.loreSeparator)
        newLore.add(shopManager.displayConfig.loreVolume.replace("<volume>", (buys + sells).toString()))
        newLore.add(shopManager.displayConfig.loreTrend.replace("<trend>", trend))
        newLore.add(shopManager.displayConfig.loreSeparator)
        newLore.add(shopManager.displayConfig.loreClick)

        val combinedLore = ArrayList<net.kyori.adventure.text.Component>()
        newLore.forEach { combinedLore.add(ColorUtility.parse(it)) }
        meta.lore(combinedLore)
        itemStack.itemMeta = meta
        return itemStack
    }

    fun openQuantitySubGui(player: Player, shopId: String, itemConfig: ShopItemConfig) {
        val title = ColorUtility.parse(shopManager.quantityMenu.title)
        val builder = menuService.createBuilder()
            .title(title)
            .slots(27)
 
        // Rellenar fondo decorativo
        val filler = itemBuilderFactory.create(
            ItemConfig(material = shopManager.quantityMenu.backgroundMaterial, displayName = " ")
        ).build()
        builder.fill(Button.builder().icon(filler).build())
 
        // Slot 4: Item previsualizador inerte con su lore de identidad enriquecido
        val baseItem = itemBuilderFactory.create(
            ItemConfig(
                material = itemConfig.material,
                customModelData = itemConfig.customModelData,
                enchantments = itemConfig.enchantments,
                displayName = itemConfig.displayName,
                lore = itemConfig.lore
            )
        ).build()
        val previewItem = enrichItemLore(itemConfig, baseItem.clone())
        builder.button(4, Button.builder().icon(previewItem).build())
 
        // Slot 13: Divisor Central Tintado
        val divisor = itemBuilderFactory.create(
            ItemConfig(material = shopManager.quantityMenu.divisorMaterial, displayName = " ")
        ).build()
        builder.button(13, Button.builder().icon(divisor).build())
 
        // Slot 22: Botón de Volver configurable
        val backMatStr = shopManager.displayConfig.backItemMaterial
        val backMat = Material.matchMaterial(backMatStr) ?: Material.BARRIER
        val backName = shopManager.displayConfig.backItemName
        val backLoreStr = shopManager.displayConfig.backItemLore
 
        val backItem = itemBuilderFactory.create(
            ItemConfig(
                material = backMat.name,
                displayName = backName,
                lore = backLoreStr
            )
        ).build()
 
        val backBtn = Button.builder()
            .icon(backItem)
            .onClick { p -> openCategoryMenu(p, shopId) }
            .build()
        builder.button(22, backBtn)
 
        // --- COMPRAS ( Slots 10, 11, 12 ) ---
        setupBuyButton(builder, 10, 1, itemConfig, shopId)
        setupBuyButton(builder, 11, 32, itemConfig, shopId)
        setupBuyButton(builder, 12, 64, itemConfig, shopId)
 
        // --- VENTAS ( Slots 16, 15, 14 ) ---
        setupSellButton(builder, 16, 1, itemConfig, shopId)
        setupSellButton(builder, 15, 32, itemConfig, shopId)
        setupSellButton(builder, 14, 64, itemConfig, shopId)
 
        // --- COMPRAR MÁXIMO ( Slot 21 ) ---
        if (itemConfig.allowBuy) {
            val playerBal = economyService.getBalance(player.uniqueId, shopManager.marketConfig.currencyId)
            val maxBuyRes = calculateMaxPurchase(player, itemConfig, playerBal)
            val count = maxBuyRes.first
            val totalCost = maxBuyRes.second
            
            val formattedPrice = economyService.formatBalance(shopManager.marketConfig.currencyId, totalCost)
            val resolvedLore = shopManager.quantityMenu.buyMaxLore.map { line ->
                line.replace("<qty>", count.toString())
                    .replace("<price>", formattedPrice)
            }
            val maxBuyItem = itemBuilderFactory.create(
                ItemConfig(
                    material = shopManager.quantityMenu.buyMaxMaterial,
                    displayName = shopManager.quantityMenu.buyMaxName,
                    lore = resolvedLore
                )
            ).build()
            
            val maxBuyBtn = Button.builder()
                .icon(maxBuyItem)
                .onClick { p -> executePurchase(p, shopId, itemConfig, true) }
                .build()
            builder.button(21, maxBuyBtn)
        }
 
        // --- VENDER TODO ( Slot 23 ) ---
        if (itemConfig.allowSell) {
            val itemsCount = getPlayerItemCount(player, baseItem)
            val sellRes = priceEngine.simulateBulkSell(itemConfig, itemsCount, shopManager.marketConfig)
            val totalVal = sellRes.first
 
            val formattedPrice = economyService.formatBalance(shopManager.marketConfig.currencyId, totalVal)
            val resolvedLore = shopManager.quantityMenu.sellAllLore.map { line ->
                line.replace("<qty>", itemsCount.toString())
                    .replace("<price>", formattedPrice)
            }
            val sellAllItem = itemBuilderFactory.create(
                ItemConfig(
                    material = shopManager.quantityMenu.sellAllMaterial,
                    displayName = shopManager.quantityMenu.sellAllName,
                    lore = resolvedLore
                )
            ).build()
 
            val sellAllBtn = Button.builder()
                .icon(sellAllItem)
                .onClick { p -> executeSale(p, shopId, itemConfig, true) }
                .build()
            builder.button(23, sellAllBtn)
        }
 
        builder.build().open(player)
    }
 
    private fun setupBuyButton(builder: MenuBuilder, slot: Int, qty: Int, item: ShopItemConfig, shopId: String) {
        if (!item.allowBuy) {
            val disabled = itemBuilderFactory.create(
                ItemConfig(material = shopManager.quantityMenu.disabledMaterial, displayName = shopManager.quantityMenu.buyDisabledName)
            ).build()
            builder.button(slot, Button.builder().icon(disabled).build())
            return
        }
 
        val sim = priceEngine.simulateBulkBuy(item, qty, shopManager.marketConfig)
        val totalCost = sim.first
 
        val formattedPrice = economyService.formatBalance(shopManager.marketConfig.currencyId, totalCost)
        val resolvedLore = shopManager.quantityMenu.buyQtyLore.map { line ->
            line.replace("<qty>", qty.toString())
                .replace("<price>", formattedPrice)
        }
        val btn = itemBuilderFactory.create(
            ItemConfig(
                material = shopManager.quantityMenu.buyQtyMaterial,
                displayName = shopManager.quantityMenu.buyQtyName.replace("<qty>", qty.toString()),
                lore = resolvedLore
            )
        ).build()
 
        val button = Button.builder()
            .icon(btn)
            .onClick { p -> executePurchase(p, shopId, item, false, qty) }
            .build()
        builder.button(slot, button)
    }
 
    private fun setupSellButton(builder: MenuBuilder, slot: Int, qty: Int, item: ShopItemConfig, shopId: String) {
        if (!item.allowSell) {
            val disabled = itemBuilderFactory.create(
                ItemConfig(material = shopManager.quantityMenu.disabledMaterial, displayName = shopManager.quantityMenu.sellDisabledName)
            ).build()
            builder.button(slot, Button.builder().icon(disabled).build())
            return
        }
 
        val sim = priceEngine.simulateBulkSell(item, qty, shopManager.marketConfig)
        val totalVal = sim.first
 
        val formattedPrice = economyService.formatBalance(shopManager.marketConfig.currencyId, totalVal)
        val resolvedLore = shopManager.quantityMenu.sellQtyLore.map { line ->
            line.replace("<qty>", qty.toString())
                .replace("<price>", formattedPrice)
        }
        val btn = itemBuilderFactory.create(
            ItemConfig(
                material = shopManager.quantityMenu.sellQtyMaterial,
                displayName = shopManager.quantityMenu.sellQtyName.replace("<qty>", qty.toString()),
                lore = resolvedLore
            )
        ).build()
 
        val button = Button.builder()
            .icon(btn)
            .onClick { p -> executeSale(p, shopId, item, false, qty) }
            .build()
        builder.button(slot, button)
    }

    // --- PIPELINE DE TRANSACCIÓN DE COMPRA COMPLETO Y SEGURO ---
    private fun executePurchase(player: Player, shopId: String, itemConfig: ShopItemConfig, isMax: Boolean, qty: Int = 0) {
        val uuid = player.uniqueId
        if (!TransactionLockManager.acquire(uuid)) {
            messageService.send(player, ShopMessages.LOCKED)
            return
        }

        val baseItem = itemBuilderFactory.create(
            ItemConfig(
                material = itemConfig.material,
                customModelData = itemConfig.customModelData,
                enchantments = itemConfig.enchantments,
                displayName = itemConfig.displayName,
                lore = itemConfig.lore
            )
        ).build()

        // 1. Validar Espacio en Inventario (Main Thread)
        val space = getInventorySpace(player, baseItem)
        if (space <= 0) {
            messageService.send(player, ShopMessages.NO_SPACE)
            TransactionLockManager.release(uuid)
            return
        }

        val finalQty = if (isMax) space else qty
        if (finalQty <= 0 || (!isMax && space < qty)) {
            messageService.send(player, ShopMessages.NO_SPACE_QTY, PlaceholderContext.of("qty" to finalQty.toString()))
            TransactionLockManager.release(uuid)
            return
        }

        val itemId = priceEngine.getItemId(itemConfig)

        // 2. Validar límite diario de compra (in-memory)
        val limit = itemConfig.dailyBuyLimit ?: shopManager.marketConfig.defaultDailyBuyLimit
        if (limit > 0) {
            val dailyVolume = cache.getDailyVolume(uuid, itemId, "BUY")
            if (dailyVolume + finalQty > limit) {
                val remaining = (limit - dailyVolume).coerceAtLeast(0)
                messageService.send(
                    player,
                    ShopMessages.BUY_LIMIT_EXCEEDED,
                    PlaceholderContext.of("limit" to limit.toString(), "remaining" to remaining.toString())
                )
                TransactionLockManager.release(uuid)
                return
            }
        }

        // 3. Simular Compra y Validar Fondos (Main Thread)
        val playerBal = economyService.getBalance(uuid, shopManager.marketConfig.currencyId)
        val simRes = priceEngine.simulateBulkBuy(itemConfig, finalQty, shopManager.marketConfig)
        var totalCost = simRes.first
        var actualQty = finalQty

        if (playerBal < totalCost) {
            if (isMax) {
                // Ajustar al máximo que puede costear
                val adjMax = calculateMaxPurchase(player, itemConfig, playerBal)
                actualQty = adjMax.first
                totalCost = adjMax.second
                if (actualQty <= 0) {
                    messageService.send(player, ShopMessages.NO_FUNDS)
                    TransactionLockManager.release(uuid)
                    return
                }
            } else {
                messageService.send(player, ShopMessages.NO_FUNDS)
                TransactionLockManager.release(uuid)
                return
            }
        }

        // Generar transactionId único al inicio
        val transactionId = java.util.UUID.randomUUID()

        // 4. Reservar volumen de compra antes de la llamada asíncrona
        cache.reserveVolume(itemId, "BUY", actualQty)

        // 5. Modificar balance en Caché y Delegar base de datos de forma asíncrona
        economyService.withdraw(uuid, totalCost, shopManager.marketConfig.currencyId)
            .thenAccept { withdrawSuccess ->
                regionTaskScheduler.runAtEntity(player, Runnable {
                    if (withdrawSuccess) {
                        if (!player.isOnline) {
                            // Si el jugador se desconecta después del withdraw exitoso, liberamos la reserva y reembolsamos
                            cache.releaseVolume(itemId, "BUY", actualQty)
                            economyService.deposit(uuid, totalCost, shopManager.marketConfig.currencyId)
                                .exceptionally { ex ->
                                    plugin.logger.severe("CRITICAL TRANSACTION ERROR: Refund failed for offline player!\nPlayer UUID: $uuid\nTransaction ID: $transactionId\nAction: BUY OFFLINE REFUND FAILED\nItem ID: $itemId\nQuantity: $actualQty\nCost: $totalCost\nMANUAL INTERVENTION REQUIRED.")
                                    null
                                }
                            TransactionLockManager.release(uuid)
                            return@Runnable
                        }

                        // Registrar límite diario inmediatamente
                        cache.recordDailyVolume(uuid, itemId, "BUY", actualQty, transactionId)

                        // Intentar registrar la transacción en la base de datos antes de dar el ítem
                        priceEngine.recordTransaction(uuid, shopId, itemId, "BUY", actualQty, totalCost, transactionId)
                            .thenAccept { dbSuccess ->
                                regionTaskScheduler.runAtEntity(player, Runnable {
                                    try {
                                        cache.releaseVolume(itemId, "BUY", actualQty)
                                        if (dbSuccess) {
                                            if (player.isOnline) {
                                                val itemStack = baseItem.clone()
                                                itemStack.amount = actualQty
                                                player.inventory.addItem(itemStack)
                                                player.playSound(player.location, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f)
                                                messageService.send(
                                                    player,
                                                    ShopMessages.BUY_SUCCESS,
                                                    PlaceholderContext.of(
                                                        "qty" to actualQty.toString(),
                                                        "price" to economyService.formatBalance(shopManager.marketConfig.currencyId, totalCost)
                                                    )
                                                )
                                            } else {
                                                // Si el jugador se desconectó exactamente entre el SQL success y la entrega física
                                                val itemStack = baseItem.clone()
                                                deliveryQueue.savePendingDelivery(uuid, itemStack, actualQty, transactionId)
                                            }
                                        } else {
                                            // Falló el insert SQL -> Revertir límite diario y reembolsar dinero
                                            cache.removeDailyVolume(transactionId)
                                            economyService.deposit(uuid, totalCost, shopManager.marketConfig.currencyId)
                                                .thenAccept { refundSuccess ->
                                                    if (!refundSuccess) {
                                                        plugin.logger.severe("CRITICAL TRANSACTION ERROR: Refund failed!\nPlayer UUID: $uuid\nTransaction ID: $transactionId\nAction: BUY REFUND FAILED\nItem ID: $itemId\nQuantity: $actualQty\nCost: $totalCost\nMANUAL INTERVENTION REQUIRED.")
                                                    }
                                                }.exceptionally { ex ->
                                                    plugin.logger.severe("CRITICAL TRANSACTION ERROR: Refund failed with exception: ${ex.message}!\nPlayer UUID: $uuid\nTransaction ID: $transactionId\nAction: BUY REFUND FAILED\nItem ID: $itemId\nQuantity: $actualQty\nCost: $totalCost\nMANUAL INTERVENTION REQUIRED.")
                                                    null
                                                }
                                            if (player.isOnline) {
                                                messageService.send(player, ShopMessages.ERROR_DB)
                                            }
                                        }
                                    } finally {
                                        TransactionLockManager.release(uuid)
                                        if (player.isOnline) {
                                            openQuantitySubGui(player, shopId, itemConfig)
                                        }
                                    }
                                })
                            }
                    } else {
                        // Withdraw fallido
                        cache.releaseVolume(itemId, "BUY", actualQty)
                        if (player.isOnline) {
                            messageService.send(player, ShopMessages.ERROR_DB)
                        }
                        TransactionLockManager.release(uuid)
                    }
                })
            }
    }

    // --- PIPELINE DE TRANSACCIÓN DE VENTA COMPLETO Y SEGURO ---
    private fun executeSale(player: Player, shopId: String, itemConfig: ShopItemConfig, isAll: Boolean, qty: Int = 0) {
        val uuid = player.uniqueId
        if (!TransactionLockManager.acquire(uuid)) {
            messageService.send(player, ShopMessages.LOCKED)
            return
        }

        val baseItem = itemBuilderFactory.create(
            ItemConfig(
                material = itemConfig.material,
                customModelData = itemConfig.customModelData,
                enchantments = itemConfig.enchantments,
                displayName = itemConfig.displayName,
                lore = itemConfig.lore
            )
        ).build()

        // 1. Obtener y Validar ítems físicos que posee en Inventario (Main Thread)
        val ownedItems = mutableListOf<Pair<ItemStack, BigDecimal>>() // stack to durability factor
        val inv = player.inventory
        for (i in 0 until 36) {
            val item = inv.getItem(i)
            if (item != null && isMatch(item, baseItem) && !isBlockedByPdc(item)) {
                ownedItems.add(Pair(item, getDurabilityFactor(item)))
            }
        }

        val totalOwnedCount = ownedItems.sumOf { it.first.amount }
        if (totalOwnedCount <= 0) {
            messageService.send(player, ShopMessages.NO_ITEMS)
            TransactionLockManager.release(uuid)
            return
        }

        val finalQty = if (isAll) totalOwnedCount else qty
        if (finalQty <= 0 || (!isAll && totalOwnedCount < qty)) {
            messageService.send(player, ShopMessages.NO_ITEMS_QTY, PlaceholderContext.of("qty" to finalQty.toString()))
            TransactionLockManager.release(uuid)
            return
        }

        val itemId = priceEngine.getItemId(itemConfig)

        // 2. Validar límite diario de venta (in-memory)
        val limit = itemConfig.dailySellLimit ?: shopManager.marketConfig.defaultDailySellLimit
        if (limit > 0) {
            val dailyVolume = cache.getDailyVolume(uuid, itemId, "SELL")
            if (dailyVolume + finalQty > limit) {
                val remaining = (limit - dailyVolume).coerceAtLeast(0)
                messageService.send(
                    player,
                    ShopMessages.SELL_LIMIT_EXCEEDED,
                    PlaceholderContext.of("limit" to limit.toString(), "remaining" to remaining.toString())
                )
                TransactionLockManager.release(uuid)
                return
            }
        }

        // 3. Simular Venta progresiva aplicando durabilidad individual (Main Thread)
        val simRes = priceEngine.simulateBulkSell(itemConfig, finalQty, shopManager.marketConfig)
        val unitPrices = simRes.second

        // Distribuir el descuento por durabilidad para cada ítem vendido
        var totalPayout = BigDecimal.ZERO
        
        // Determinar plan de remoción de ítems
        val removePlan = mutableListOf<Pair<Int, Int>>() // slot to amount to remove
        val durabilityFactors = mutableListOf<BigDecimal>()

        var remainingToSell = finalQty
        for (i in 0 until 36) {
            if (remainingToSell <= 0) break
            val item = inv.getItem(i)
            if (item != null && isMatch(item, baseItem) && !isBlockedByPdc(item)) {
                val toTake = minOf(item.amount, remainingToSell)
                removePlan.add(Pair(i, toTake))
                
                val factor = getDurabilityFactor(item)
                for (j in 0 until toTake) {
                    durabilityFactors.add(factor)
                }
                
                remainingToSell -= toTake
            }
        }

        // Calcular el valor final escalado por durabilidad
        for (i in 0 until finalQty) {
            val factor = durabilityFactors.getOrElse(i) { BigDecimal.ONE }
            val unitPrice = unitPrices[i]
            val scaledPrice = unitPrice.multiply(factor).setScale(2, RoundingMode.HALF_UP)
            totalPayout = totalPayout.add(scaledPrice)
        }

        // 4. Remover items del inventario inmediatamente para evitar exploits de duplicación client-side
        val removedStacks = mutableListOf<ItemStack>()
        removePlan.forEach { (slot, amount) ->
            val item = inv.getItem(slot)
            if (item != null) {
                val clone = item.clone()
                clone.amount = amount
                removedStacks.add(clone)
                if (item.amount <= amount) {
                    inv.setItem(slot, null)
                } else {
                    item.amount -= amount
                }
            }
        }

        val transactionId = java.util.UUID.randomUUID()

        // 5. Reservar volumen de venta antes de la llamada asíncrona
        cache.reserveVolume(itemId, "SELL", finalQty)

        // 6. Depositar fondos de forma asíncrona
        economyService.deposit(uuid, totalPayout, shopManager.marketConfig.currencyId)
            .thenAccept { depositSuccess ->
                regionTaskScheduler.runAtEntity(player, Runnable {
                    try {
                        if (depositSuccess) {
                            // Registrar límite diario inmediatamente
                            cache.recordDailyVolume(uuid, itemId, "SELL", finalQty, transactionId)

                            // Registrar transacción en base de datos
                            priceEngine.recordTransaction(uuid, shopId, itemId, "SELL", finalQty, totalPayout, transactionId)
                                .thenAccept { dbSuccess ->
                                    regionTaskScheduler.runAtEntity(player, Runnable {
                                        cache.releaseVolume(itemId, "SELL", finalQty)
                                        if (!dbSuccess) {
                                            // Si falló el insert SQL, revertimos el límite diario del cache en memoria
                                            // No reembolsamos los ítems removidos puesto que el depósito de dinero ya fue exitoso
                                            cache.removeDailyVolume(transactionId)
                                        }
                                        if (player.isOnline) {
                                            player.playSound(player.location, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f)
                                            messageService.send(
                                                player,
                                                ShopMessages.SELL_SUCCESS,
                                                PlaceholderContext.of(
                                                    "qty" to finalQty.toString(),
                                                    "payout" to economyService.formatBalance(shopManager.marketConfig.currencyId, totalPayout)
                                                )
                                            )
                                            openQuantitySubGui(player, shopId, itemConfig)
                                        }
                                        TransactionLockManager.release(uuid)
                                    })
                                }
                        } else {
                            // Si el depósito falló, devolvemos exactamente los mismos ítems que removemos
                            cache.releaseVolume(itemId, "SELL", finalQty)
                            if (player.isOnline) {
                                removedStacks.forEach { stack ->
                                    val left = player.inventory.addItem(stack)
                                    left.values.forEach { player.world.dropItemNaturally(player.location, it) }
                                }
                                messageService.send(player, ShopMessages.ERROR_DB)
                                openQuantitySubGui(player, shopId, itemConfig)
                            } else {
                                // Si el jugador se desconectó y el depósito falló, drop natural en su última localización
                                removedStacks.forEach { stack ->
                                    player.world.dropItemNaturally(player.location, stack)
                                }
                            }
                            TransactionLockManager.release(uuid)
                        }
                    } catch (e: Exception) {
                        // En caso de error inesperado, nos aseguramos de liberar todo y registrar el SEVERE log
                        plugin.logger.severe("Unexpected error in executeSale pipeline: ${e.message}")
                        e.printStackTrace()
                        cache.releaseVolume(itemId, "SELL", finalQty)
                        TransactionLockManager.release(uuid)
                    }
                })
            }
    }

    // --- MÉTODOS UTILITARIOS DE INVENTARIO Y NBT ---
    private fun getInventorySpace(player: Player, item: ItemStack): Int {
        var space = 0
        val inv = player.inventory
        for (i in 0 until 36) {
            val current = inv.getItem(i)
            if (current == null || current.type == Material.AIR) {
                space += item.maxStackSize
            } else if (isMatch(current, item)) {
                space += (item.maxStackSize - current.amount).coerceAtLeast(0)
            }
        }
        return space
    }

    private fun getPlayerItemCount(player: Player, item: ItemStack): Int {
        var count = 0
        val inv = player.inventory
        for (i in 0 until 36) {
            val current = inv.getItem(i)
            if (current != null && isMatch(current, item) && !isBlockedByPdc(current)) {
                count += current.amount
            }
        }
        return count
    }

    private fun isMatch(playerItem: ItemStack, shopItem: ItemStack): Boolean {
        if (playerItem.type != shopItem.type) return false

        val playerMeta = playerItem.itemMeta ?: return shopItem.itemMeta == null
        val shopMeta = shopItem.itemMeta ?: return true

        // Comparar CustomModelData
        val playerCmd = if (playerMeta.hasCustomModelDataComponent()) playerMeta.customModelDataComponent.floats else emptyList()
        val shopCmd = if (shopMeta.hasCustomModelDataComponent()) shopMeta.customModelDataComponent.floats else emptyList()
        if (playerCmd != shopCmd) return false

        // Comparar Encantamientos
        for ((enchant, level) in shopMeta.enchants) {
            if (playerMeta.getEnchantLevel(enchant) != level) return false
        }

        return true
    }

    private fun getDurabilityFactor(itemStack: ItemStack): BigDecimal {
        val meta = itemStack.itemMeta
        if (meta is Damageable) {
            val maxDurability = itemStack.type.maxDurability.toInt()
            if (maxDurability > 0) {
                val remaining = maxDurability - meta.damage
                val factor = remaining.toDouble() / maxDurability.toDouble()
                val minFactor = shopManager.marketConfig.minDurabilityFactor
                return BigDecimal(factor).coerceIn(BigDecimal(minFactor), BigDecimal.ONE)
            }
        }
        return BigDecimal.ONE
    }

    private fun BigDecimal.coerceIn(min: BigDecimal, max: BigDecimal): BigDecimal {
        if (this < min) return min
        if (this > max) return max
        return this
    }

    private fun calculateMaxPurchase(player: Player, item: ShopItemConfig, playerBalance: BigDecimal): Pair<Int, BigDecimal> {
        val baseItem = itemBuilderFactory.create(
            ItemConfig(
                material = item.material,
                customModelData = item.customModelData,
                enchantments = item.enchantments,
                displayName = item.displayName,
                lore = item.lore
            )
        ).build()
        
        val space = getInventorySpace(player, baseItem)
        if (space <= 0) return Pair(0, BigDecimal.ZERO)

        val itemId = priceEngine.getItemId(item)
        val buys = cache.getEffectiveBuyVolume(itemId)
        val sells = cache.getEffectiveSellVolume(itemId)
        val basePrice = BigDecimal(item.basePrice)
        val k = item.saturationConstant ?: shopManager.marketConfig.defaultSaturation
        val floorPct = item.priceFloorPercent ?: shopManager.marketConfig.defaultPriceFloorPercent
        val ceilingPct = item.priceCeilingPercent ?: shopManager.marketConfig.defaultPriceCeilingPercent

        val floorMultiplier = BigDecimal(floorPct).divide(BigDecimal("100"), 4, RoundingMode.HALF_UP)
        val ceilingMultiplier = BigDecimal(ceilingPct).divide(BigDecimal("100"), 4, RoundingMode.HALF_UP)

        val basePriceDb = basePrice.toDouble()
        val floorMultDb = floorMultiplier.toDouble()
        val ceilingMultDb = ceilingMultiplier.toDouble()
        val kDb = k.toDouble()
        val startDiff = (buys - sells).toDouble()
        val playerBalanceDb = playerBalance.toDouble()

        var tempSum = 0.0
        var count = 0

        for (i in 0 until space) {
            val multiplier = 1.0 + (startDiff + i) / kDb
            val clamped = multiplier.coerceIn(floorMultDb, ceilingMultDb)
            val unitPrice = Math.round(basePriceDb * clamped * 100.0) / 100.0
            if (tempSum + unitPrice > playerBalanceDb) {
                break
            }
            tempSum += unitPrice
            count++
        }

        if (count == 0) return Pair(0, BigDecimal.ZERO)

        // Validate with exact BigDecimal math
        var exactRes = priceEngine.simulateBulkBuy(item, count, shopManager.marketConfig)
        var exactPrice = exactRes.first
        while (exactPrice > playerBalance && count > 0) {
            count--
            if (count == 0) {
                exactPrice = BigDecimal.ZERO
                break
            }
            exactRes = priceEngine.simulateBulkBuy(item, count, shopManager.marketConfig)
            exactPrice = exactRes.first
        }

        return Pair(count, exactPrice)
    }

    private fun isBlockedByPdc(itemStack: ItemStack): Boolean {
        val meta = itemStack.itemMeta ?: return false
        val pdc = meta.persistentDataContainer
        for (blockedKeyStr in shopManager.marketConfig.blockedSellPdcKeys) {
            val namespacedKey = if (blockedKeyStr.contains(":")) {
                val parts = blockedKeyStr.split(":", limit = 2)
                NamespacedKey(parts[0].lowercase(), parts[1].lowercase())
            } else {
                NamespacedKey("coreplugin", blockedKeyStr.lowercase())
            }
            if (pdc.has(namespacedKey, PersistentDataType.BOOLEAN)) {
                if (pdc.get(namespacedKey, PersistentDataType.BOOLEAN) == true) {
                    return true
                }
            }
            if (pdc.has(namespacedKey, PersistentDataType.STRING)) {
                val valStr = pdc.get(namespacedKey, PersistentDataType.STRING)
                if (valStr.equals("true", ignoreCase = true)) {
                    return true
                }
            }
        }
        return false
    }
}
