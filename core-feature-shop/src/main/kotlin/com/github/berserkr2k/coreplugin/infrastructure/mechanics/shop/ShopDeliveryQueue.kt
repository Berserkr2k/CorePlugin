package com.github.berserkr2k.coreplugin.infrastructure.mechanics.shop

import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.util.io.BukkitObjectInputStream
import org.bukkit.util.io.BukkitObjectOutputStream
import org.bukkit.plugin.Plugin
import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.UUID
import java.util.concurrent.CompletableFuture

/**
 * Workflow engine for offline / deferred item deliveries.
 *
 * Responsibilities (workflow only – NO business rules):
 * - Listen to join/quit events to trigger [ShopService.loadPlayerDailyVolumes] and claim deliveries
 * - Serialize / deserialize [ItemStack] for DB storage
 * - Orchestrate the claim-then-deliver-then-delete lifecycle via [ShopRepository]
 *
 * Dependency flow:
 *   ShopDeliveryQueue ➔ ShopService (for daily-volume loading)
 *   ShopDeliveryQueue ➔ ShopRepository (for pending-delivery CRUD)
 *   ShopDeliveryQueue has NO access to price logic, MenuService, or EconomyService.
 */
class ShopDeliveryQueue(
    private val plugin: Plugin,
    private val priceEngine: ShopPriceEngine,
    private val shopRepository: ShopRepository,
    private val cache: ShopMarketCache,
    private val regionTaskScheduler: RegionTaskScheduler
) : Listener {

    // =========================================================================
    // Player lifecycle events
    // =========================================================================

    @EventHandler
    fun onPlayerJoin(event: PlayerJoinEvent) {
        val player = event.player
        val uuid = player.uniqueId
        cache.activePlayers.add(uuid)
        priceEngine.loadPlayerDailyVolumes(uuid)
        claimPendingDeliveries(player)
    }

    @EventHandler
    fun onPlayerQuit(event: PlayerQuitEvent) {
        val uuid = event.player.uniqueId
        cache.activePlayers.remove(uuid)
        cache.evictPlayerVolumes(uuid)
    }

    // =========================================================================
    // Pending delivery pipeline
    // =========================================================================

    /**
     * Saves an item that could not be given immediately (e.g. player went offline)
     * into the pending-delivery table for later delivery on [PlayerJoinEvent].
     */
    fun savePendingDelivery(
        playerUuid: UUID,
        item: ItemStack,
        quantity: Int,
        transactionId: UUID
    ): CompletableFuture<Void> {
        val base64 = serializeItemStack(item)
        return shopRepository.savePendingDelivery(playerUuid, base64, quantity, transactionId)
            .thenAccept { }
    }

    /**
     * Claims all pending deliveries for [player] and gives them the items.
     * The lifecycle is:
     *   1. Mark rows as CLAIMING (atomic)
     *   2. If any rows were claimed, load them on the player's region thread
     *   3. Add items to inventory; drop overflows at player location
     *   4. Delete the delivered rows
     *
     * If the player goes offline between steps 1 and 2, rows are reverted to PENDING.
     */
    fun claimPendingDeliveries(player: Player): CompletableFuture<Void> {
        return shopRepository.claimPendingDeliveries(player.uniqueId).thenCompose { affectedRows ->
            if (affectedRows > 0) {
                shopRepository.findClaimingDeliveries(player.uniqueId).thenAccept { pendingItems ->
                    if (pendingItems.isNotEmpty()) {
                        regionTaskScheduler.runAtEntity(player, Runnable {
                            if (!player.isOnline) {
                                shopRepository.revertClaimingDeliveries(player.uniqueId)
                                return@Runnable
                            }

                            pendingItems.forEach { (_, base64, qty) ->
                                val item = deserializeItemStack(base64)
                                item.amount = qty
                                val overflow = player.inventory.addItem(item)
                                overflow.values.forEach { player.world.dropItemNaturally(player.location, it) }
                            }

                            shopRepository.deleteClaimedDeliveries(player.uniqueId)
                        })
                    }
                }
            } else {
                CompletableFuture.completedFuture(null)
            }
        }.thenAccept { }
    }

    /**
     * Resets any deliveries that got stuck in CLAIMING state (e.g. after a server crash)
     * back to PENDING so they are re-delivered on the next player join.
     */
    fun recoverCorruptedPendingDeliveries(): CompletableFuture<Void> =
        shopRepository.recoverStuckDeliveries().thenAccept { }

    // =========================================================================
    // ItemStack serialization helpers (internal to delivery pipeline)
    // =========================================================================

    private fun serializeItemStack(item: ItemStack): String {
        try {
            ByteArrayOutputStream().use { byteStream ->
                BukkitObjectOutputStream(byteStream).use { bukkitStream ->
                    bukkitStream.writeObject(item)
                    return Base64.getEncoder().encodeToString(byteStream.toByteArray())
                }
            }
        } catch (e: Exception) {
            throw RuntimeException("Failed to serialize ItemStack", e)
        }
    }

    private fun deserializeItemStack(base64: String): ItemStack {
        try {
            val bytes = Base64.getDecoder().decode(base64)
            ByteArrayInputStream(bytes).use { byteStream ->
                BukkitObjectInputStream(byteStream).use { bukkitStream ->
                    return bukkitStream.readObject() as ItemStack
                }
            }
        } catch (e: Exception) {
            throw RuntimeException("Failed to deserialize ItemStack", e)
        }
    }
}
