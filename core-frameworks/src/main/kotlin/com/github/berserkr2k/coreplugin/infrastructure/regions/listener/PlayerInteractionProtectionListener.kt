package com.github.berserkr2k.coreplugin.infrastructure.regions.listener

import com.github.berserkr2k.coreplugin.api.framework.regions.RegionFlags
import com.github.berserkr2k.coreplugin.infrastructure.regions.RegionMessages
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.Container
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.event.player.PlayerBedEnterEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerInteractAtEntityEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerItemDamageEvent
import org.bukkit.event.player.PlayerTeleportEvent

internal class PlayerInteractionProtectionListener(
    private val guard: ProtectionGuardHelper
) : Listener {

    @EventHandler
    fun onPlayerInteractAtEntity(event: PlayerInteractAtEntityEvent) {
        val stand = event.rightClicked as? ArmorStand ?: return
        if (!guard.isAllowed(stand.location, RegionFlags.INTERACT, event.player)) {
            event.isCancelled = true
            guard.notifyDenied(event.player, RegionFlags.INTERACT, RegionMessages.NO_INTERACT)
        }
    }

    @EventHandler
    fun onPlayerInteractEntity(event: PlayerInteractEntityEvent) {
        if (!guard.isAllowed(event.rightClicked.location, RegionFlags.INTERACT, event.player)) {
            event.isCancelled = true
            guard.notifyDenied(event.player, RegionFlags.INTERACT, RegionMessages.NO_INTERACT)
        }
    }

    @EventHandler
    fun onPlayerInteract(event: PlayerInteractEvent) {
        if (handleItemInteract(event)) return
        val block = event.clickedBlock ?: return
        if (event.action != Action.RIGHT_CLICK_BLOCK) return

        val flag = when (block.type) {
            Material.RESPAWN_ANCHOR -> RegionFlags.RESPAWN_ANCHORS
            else -> if (isUseBlock(block)) RegionFlags.USE else RegionFlags.INTERACT
        }
        if (!guard.isAllowed(block.location, flag, event.player)) {
            event.isCancelled = true
            guard.notifyDenied(event.player, flag, RegionMessages.NO_INTERACT)
        }
    }

    private fun handleItemInteract(event: PlayerInteractEvent): Boolean {
        val item = event.item ?: return false
        val player = event.player
        val toolMaterial = Material.matchMaterial(guard.regionManager.config.selectionTool) ?: Material.STICK
        if (item.type == toolMaterial && player.hasPermission("core.region.setup")) return true

        val isVehicleItem = item.type.name.contains("MINECART") || item.type.name.contains("BOAT")
        if (event.action != Action.RIGHT_CLICK_BLOCK || !isVehicleItem) return false

        val loc = event.clickedBlock?.location ?: player.location
        if (!guard.isAllowed(loc, RegionFlags.VEHICLE_PLACE, player)) {
            event.isCancelled = true
            guard.notifyDenied(player, RegionFlags.VEHICLE_PLACE, RegionMessages.NO_VEHICLE_PLACE)
        }
        return true
    }

    private fun isUseBlock(block: Block): Boolean {
        val mat = block.type
        val name = mat.name
        return mat in USE_MATERIALS || block.state is Container || USE_NAME_TOKENS.any { name.contains(it) }
    }

    @EventHandler
    fun onPlayerItemDamage(event: PlayerItemDamageEvent) {
        if (guard.isAllowed(event.player.location, RegionFlags.USE_WITHOUT_BREAK, event.player)) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onPlayerDropItem(event: PlayerDropItemEvent) {
        if (!guard.isAllowed(event.player.location, RegionFlags.INTERACT, event.player)) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onEntityPickupItem(event: EntityPickupItemEvent) {
        val player = event.entity as? Player ?: return
        if (!guard.isAllowed(player.location, RegionFlags.INTERACT, player)) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onPlayerTeleport(event: PlayerTeleportEvent) {
        val flag = when (event.cause) {
            PlayerTeleportEvent.TeleportCause.ENDER_PEARL -> RegionFlags.ENDERPEARL
            PlayerTeleportEvent.TeleportCause.CONSUMABLE_EFFECT -> RegionFlags.CHORUS_FRUIT_TELEPORT
            else -> return
        }
        if (!guard.isAllowed(event.to, flag, event.player)) {
            event.isCancelled = true
            val key = if (flag == RegionFlags.ENDERPEARL) RegionMessages.NO_ENDERPEARL else RegionMessages.NO_CHORUS_FRUIT
            guard.notifyDenied(event.player, flag, key)
        }
    }

    @EventHandler
    fun onPlayerBedEnter(event: PlayerBedEnterEvent) {
        if (!guard.isAllowed(event.bed.location, RegionFlags.SLEEP, event.player)) {
            event.isCancelled = true
            guard.messageService.send(event.player, RegionMessages.NO_SLEEP)
        }
    }

    private companion object {
        val USE_MATERIALS = setOf(
            Material.LEVER, Material.TRIPWIRE_HOOK, Material.DAYLIGHT_DETECTOR,
            Material.CHEST, Material.TRAPPED_CHEST, Material.BARREL, Material.ENDER_CHEST,
            Material.ENCHANTING_TABLE, Material.LECTERN, Material.REPEATER, Material.COMPARATOR,
            Material.DISPENSER, Material.DROPPER, Material.HOPPER, Material.BREWING_STAND,
            Material.BELL, Material.JUKEBOX, Material.NOTE_BLOCK, Material.BEACON, Material.CAULDRON
        )
        val USE_NAME_TOKENS = listOf(
            "DOOR", "GATE", "TRAPDOOR", "BUTTON", "PRESSURE_PLATE",
            "SHULKER_BOX", "ANVIL", "FURNACE", "BED"
        )
    }
}
