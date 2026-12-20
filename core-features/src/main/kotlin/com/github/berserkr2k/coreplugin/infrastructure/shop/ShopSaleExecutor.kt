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
import java.math.RoundingMode
import java.util.UUID

internal class ShopSaleExecutor(
    private val plugin: Plugin,
    private val shopManager: ShopManager,
    private val priceEngine: ShopPriceEngine,
    private val cache: ShopMarketCache,
    private val messageService: MessageService,
    private val economyService: EconomyService,
    private val regionTaskScheduler: RegionTaskScheduler,
    private val inventoryHelper: ShopInventoryHelper
) {

    fun executeSale(
        player: Player,
        shopId: String,
        itemConfig: ShopItemConfig,
        isAll: Boolean,
        qty: Int = 0,
        onComplete: (Player) -> Unit
    ) {
        val uuid = player.uniqueId
        if (!TransactionLockManager.acquire(uuid)) {
            messageService.send(player, ShopMessages.LOCKED)
            return
        }

        val baseItem = inventoryHelper.createBaseItem(itemConfig)
        val ownedCount = inventoryHelper.getPlayerItemCount(player, baseItem)
        val finalQty = if (isAll) ownedCount else qty
        if (ownedCount <= 0) {
            failAndRelease(player, ShopMessages.NO_ITEMS)
            return
        }
        if (finalQty <= 0 || (!isAll && ownedCount < qty)) {
            failAndRelease(player, ShopMessages.NO_ITEMS_QTY, PlaceholderContext.of("qty" to finalQty.toString()))
            return
        }

        val itemId = priceEngine.getItemId(itemConfig)
        if (!checkSellLimit(player, itemId, finalQty, itemConfig.dailySellLimit ?: shopManager.marketConfig.defaultDailySellLimit)) {
            TransactionLockManager.release(uuid)
            return
        }

        val (removedStacks, totalPayout) = removeItemsAndComputePayout(player, baseItem, itemConfig, finalQty)
        val txId = UUID.randomUUID()
        cache.reserveVolume(itemId, "SELL", finalQty)

        economyService.deposit(uuid, totalPayout, shopManager.marketConfig.currencyId).thenAccept { deposited ->
            regionTaskScheduler.runAtEntity(player, Runnable {
                handleDeposit(player, shopId, itemId, finalQty, totalPayout, removedStacks, txId, deposited, onComplete)
            })
        }
    }

    private fun removeItemsAndComputePayout(
        player: Player,
        baseItem: ItemStack,
        itemConfig: ShopItemConfig,
        finalQty: Int
    ): Pair<List<ItemStack>, BigDecimal> {
        val unitPrices = priceEngine.simulateBulkSell(itemConfig, finalQty, shopManager.marketConfig).second
        val inv = player.inventory
        val removed = mutableListOf<ItemStack>()
        val factors = mutableListOf<BigDecimal>()
        var remaining = finalQty

        for (slot in 0 until 36) {
            if (remaining <= 0) break
            val item = inv.getItem(slot) ?: continue
            if (!inventoryHelper.isMatch(item, baseItem) || inventoryHelper.isBlockedByPdc(item)) continue

            val toTake = minOf(item.amount, remaining)
            val factor = inventoryHelper.getDurabilityFactor(item)
            repeat(toTake) { factors.add(factor) }
            removed.add(item.clone().apply { amount = toTake })
            if (item.amount <= toTake) inv.setItem(slot, null) else item.amount -= toTake
            remaining -= toTake
        }

        var payout = BigDecimal.ZERO
        for (i in 0 until finalQty) {
            val factor = factors.getOrElse(i) { BigDecimal.ONE }
            payout = payout.add(unitPrices[i].multiply(factor).setScale(2, RoundingMode.HALF_UP))
        }
        return removed to payout
    }

    private fun handleDeposit(
        player: Player,
        shopId: String,
        itemId: String,
        qty: Int,
        payout: BigDecimal,
        removedStacks: List<ItemStack>,
        txId: UUID,
        deposited: Boolean,
        onComplete: (Player) -> Unit
    ) {
        val uuid = player.uniqueId
        try {
            if (!deposited) {
                cache.releaseVolume(itemId, "SELL", qty)
                returnRemovedItems(player, removedStacks)
                if (player.isOnline) {
                    messageService.send(player, ShopMessages.ERROR_DB)
                    onComplete(player)
                }
                TransactionLockManager.release(uuid)
                return
            }

            cache.recordDailyVolume(uuid, itemId, "SELL", qty, txId)
            priceEngine.recordTransaction(uuid, shopId, itemId, "SELL", qty, payout, txId).thenAccept { dbOk ->
                regionTaskScheduler.runAtEntity(player, Runnable {
                    finishSale(player, itemId, qty, payout, txId, dbOk, onComplete)
                })
            }
        } catch (e: Exception) {
            plugin.logger.severe("Unexpected error in executeSale pipeline: ${e.message}")
            cache.releaseVolume(itemId, "SELL", qty)
            TransactionLockManager.release(uuid)
        }
    }

    private fun finishSale(
        player: Player,
        itemId: String,
        qty: Int,
        payout: BigDecimal,
        txId: UUID,
        dbOk: Boolean,
        onComplete: (Player) -> Unit
    ) {
        cache.releaseVolume(itemId, "SELL", qty)
        if (!dbOk) cache.removeDailyVolume(txId)
        if (player.isOnline) {
            player.playSound(player.location, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f)
            val formatted = economyService.formatBalance(shopManager.marketConfig.currencyId, payout)
            messageService.send(player, ShopMessages.SELL_SUCCESS, PlaceholderContext.of("qty" to qty.toString(), "payout" to formatted))
            onComplete(player)
        }
        TransactionLockManager.release(player.uniqueId)
    }

    private fun returnRemovedItems(player: Player, removedStacks: List<ItemStack>) {
        if (player.isOnline) {
            removedStacks.forEach { stack ->
                player.inventory.addItem(stack).values.forEach { player.world.dropItemNaturally(player.location, it) }
            }
        } else {
            removedStacks.forEach { player.world.dropItemNaturally(player.location, it) }
        }
    }

    private fun checkSellLimit(player: Player, itemId: String, qty: Int, limit: Int): Boolean {
        if (limit <= 0) return true
        val current = cache.getDailyVolume(player.uniqueId, itemId, "SELL")
        if (current + qty <= limit) return true
        val remaining = (limit - current).coerceAtLeast(0)
        messageService.send(player, ShopMessages.SELL_LIMIT_EXCEEDED, PlaceholderContext.of("limit" to limit.toString(), "remaining" to remaining.toString()))
        return false
    }

    private fun failAndRelease(player: Player, key: MessageKey, placeholders: PlaceholderContext = PlaceholderContext.empty()) {
        messageService.send(player, key, placeholders)
        TransactionLockManager.release(player.uniqueId)
    }
}
