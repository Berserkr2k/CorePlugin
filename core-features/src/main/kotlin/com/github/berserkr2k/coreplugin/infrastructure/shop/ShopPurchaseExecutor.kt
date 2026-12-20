package com.github.berserkr2k.coreplugin.infrastructure.shop

import com.github.berserkr2k.coreplugin.api.core.message.MessageKey
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.message.PlaceholderContext
import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler
import com.github.berserkr2k.coreplugin.api.framework.economy.EconomyService
import com.github.berserkr2k.coreplugin.common.TransactionLockManager
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import java.math.BigDecimal
import java.util.UUID

internal class ShopPurchaseExecutor(
    private val plugin: Plugin,
    private val shopManager: ShopManager,
    private val priceEngine: ShopPriceEngine,
    private val cache: ShopMarketCache,
    private val deliveryQueue: ShopDeliveryQueue,
    private val messageService: MessageService,
    private val economyService: EconomyService,
    private val regionTaskScheduler: RegionTaskScheduler,
    private val inventoryHelper: ShopInventoryHelper
) {

    fun executePurchase(
        player: Player,
        shopId: String,
        itemConfig: ShopItemConfig,
        isMax: Boolean,
        qty: Int = 0,
        onComplete: (Player) -> Unit
    ) {
        val uuid = player.uniqueId
        if (!TransactionLockManager.acquire(uuid)) {
            messageService.send(player, ShopMessages.LOCKED)
            return
        }

        val baseItem = inventoryHelper.createBaseItem(itemConfig)
        val space = inventoryHelper.getInventorySpace(player, baseItem)
        val requestedQty = if (isMax) space else qty
        if (space <= 0) {
            failAndRelease(player, ShopMessages.NO_SPACE)
            return
        }
        if (requestedQty <= 0 || (!isMax && space < qty)) {
            failAndRelease(player, ShopMessages.NO_SPACE_QTY, PlaceholderContext.of("qty" to requestedQty.toString()))
            return
        }

        val itemId = priceEngine.getItemId(itemConfig)
        if (!checkBuyLimit(player, itemId, requestedQty, itemConfig.dailyBuyLimit ?: shopManager.marketConfig.defaultDailyBuyLimit)) {
            TransactionLockManager.release(uuid)
            return
        }

        val (actualQty, totalCost) = resolveAffordablePurchase(player, itemConfig, requestedQty, isMax) ?: run {
            failAndRelease(player, ShopMessages.NO_FUNDS)
            return
        }

        val txId = UUID.randomUUID()
        val currencyId = shopManager.marketConfig.currencyId
        cache.reserveVolume(itemId, "BUY", actualQty)

        economyService.withdraw(uuid, totalCost, currencyId).thenAccept { withdrawn ->
            regionTaskScheduler.runAtEntity(player, Runnable {
                handleWithdraw(player, shopId, baseItem, itemId, actualQty, totalCost, txId, withdrawn, onComplete)
            })
        }
    }

    private fun resolveAffordablePurchase(
        player: Player,
        itemConfig: ShopItemConfig,
        requestedQty: Int,
        isMax: Boolean
    ): Pair<Int, BigDecimal>? {
        val balance = economyService.getBalance(player.uniqueId, shopManager.marketConfig.currencyId)
        val totalCost = priceEngine.simulateBulkBuy(itemConfig, requestedQty, shopManager.marketConfig).first
        if (balance >= totalCost) return requestedQty to totalCost
        if (!isMax) return null
        return inventoryHelper.calculateMaxPurchase(player, itemConfig, balance).takeIf { it.first > 0 }
    }

    private fun handleWithdraw(
        player: Player,
        shopId: String,
        baseItem: ItemStack,
        itemId: String,
        qty: Int,
        totalCost: BigDecimal,
        txId: UUID,
        withdrawn: Boolean,
        onComplete: (Player) -> Unit
    ) {
        val uuid = player.uniqueId
        val currencyId = shopManager.marketConfig.currencyId
        if (!withdrawn) {
            cache.releaseVolume(itemId, "BUY", qty)
            if (player.isOnline) messageService.send(player, ShopMessages.ERROR_DB)
            TransactionLockManager.release(uuid)
            return
        }
        if (!player.isOnline) {
            cache.releaseVolume(itemId, "BUY", qty)
            refundBuy(uuid, currencyId, itemId, qty, totalCost, txId, "BUY OFFLINE REFUND FAILED")
            TransactionLockManager.release(uuid)
            return
        }

        cache.recordDailyVolume(uuid, itemId, "BUY", qty, txId)
        priceEngine.recordTransaction(uuid, shopId, itemId, "BUY", qty, totalCost, txId).thenAccept { dbOk ->
            regionTaskScheduler.runAtEntity(player, Runnable {
                finishPurchase(player, baseItem, itemId, qty, totalCost, txId, dbOk, onComplete)
            })
        }
    }

    private fun finishPurchase(
        player: Player,
        baseItem: ItemStack,
        itemId: String,
        qty: Int,
        totalCost: BigDecimal,
        txId: UUID,
        dbOk: Boolean,
        onComplete: (Player) -> Unit
    ) {
        val uuid = player.uniqueId
        val currencyId = shopManager.marketConfig.currencyId
        try {
            cache.releaseVolume(itemId, "BUY", qty)
            if (dbOk) {
                deliverOrQueue(player, baseItem, qty, totalCost, currencyId, txId)
            } else {
                cache.removeDailyVolume(txId)
                refundBuy(uuid, currencyId, itemId, qty, totalCost, txId, "BUY REFUND FAILED")
                if (player.isOnline) messageService.send(player, ShopMessages.ERROR_DB)
            }
        } finally {
            TransactionLockManager.release(uuid)
            if (player.isOnline) onComplete(player)
        }
    }

    private fun deliverOrQueue(player: Player, baseItem: ItemStack, qty: Int, totalCost: BigDecimal, currencyId: String, txId: UUID) {
        if (player.isOnline) {
            player.inventory.addItem(baseItem.clone().apply { amount = qty })
            player.playSound(player.location, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f)
            messageService.send(
                player,
                ShopMessages.BUY_SUCCESS,
                PlaceholderContext.of("qty" to qty.toString(), "price" to economyService.formatBalance(currencyId, totalCost))
            )
        } else {
            deliveryQueue.savePendingDelivery(player.uniqueId, baseItem.clone(), qty, txId)
        }
    }

    private fun refundBuy(uuid: UUID, currencyId: String, itemId: String, qty: Int, cost: BigDecimal, txId: UUID, action: String) {
        economyService.deposit(uuid, cost, currencyId)
            .thenAccept { ok -> if (!ok) logCriticalRefund(uuid, txId, action, itemId, qty, cost) }
            .exceptionally { ex -> logCriticalRefund(uuid, txId, "$action (${ex.message})", itemId, qty, cost); null }
    }

    private fun logCriticalRefund(uuid: UUID, txId: UUID, action: String, itemId: String, qty: Int, cost: BigDecimal) {
        plugin.logger.severe(
            "CRITICAL TRANSACTION ERROR: $action!\nPlayer UUID: $uuid\nTransaction ID: $txId\n" +
                "Item ID: $itemId\nQuantity: $qty\nCost: $cost\nMANUAL INTERVENTION REQUIRED."
        )
    }

    private fun checkBuyLimit(player: Player, itemId: String, qty: Int, limit: Int): Boolean {
        if (limit <= 0) return true
        val current = cache.getDailyVolume(player.uniqueId, itemId, "BUY")
        if (current + qty <= limit) return true
        val remaining = (limit - current).coerceAtLeast(0)
        messageService.send(player, ShopMessages.BUY_LIMIT_EXCEEDED, PlaceholderContext.of("limit" to limit.toString(), "remaining" to remaining.toString()))
        return false
    }

    private fun failAndRelease(player: Player, key: MessageKey, placeholders: PlaceholderContext = PlaceholderContext.empty()) {
        messageService.send(player, key, placeholders)
        TransactionLockManager.release(player.uniqueId)
    }
}
