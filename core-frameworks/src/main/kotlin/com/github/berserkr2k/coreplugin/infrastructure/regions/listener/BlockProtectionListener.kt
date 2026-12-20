package com.github.berserkr2k.coreplugin.infrastructure.regions.listener

import com.destroystokyo.paper.event.block.AnvilDamagedEvent
import com.github.berserkr2k.coreplugin.api.framework.regions.RegionFlags
import com.github.berserkr2k.coreplugin.infrastructure.regions.RegionMessages
import org.bukkit.Material
import org.bukkit.TreeType
import org.bukkit.entity.Creeper
import org.bukkit.entity.Enderman
import org.bukkit.entity.Fireball
import org.bukkit.entity.LargeFireball
import org.bukkit.entity.TNTPrimed
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockBurnEvent
import org.bukkit.event.block.BlockExplodeEvent
import org.bukkit.event.block.BlockFadeEvent
import org.bukkit.event.block.BlockFormEvent
import org.bukkit.event.block.BlockFromToEvent
import org.bukkit.event.block.BlockGrowEvent
import org.bukkit.event.block.BlockIgniteEvent
import org.bukkit.event.block.BlockPhysicsEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.block.BlockSpreadEvent
import org.bukkit.event.block.LeavesDecayEvent
import org.bukkit.event.entity.EntityChangeBlockEvent
import org.bukkit.event.entity.EntityExplodeEvent
import org.bukkit.event.world.StructureGrowEvent

internal class BlockProtectionListener(
    private val guard: ProtectionGuardHelper
) : Listener {

    @EventHandler
    fun onBlockBreak(event: BlockBreakEvent) {
        if (!guard.isAllowed(event.block.location, RegionFlags.BLOCK_BREAK, event.player)) {
            event.isCancelled = true
            guard.notifyDenied(event.player, RegionFlags.BLOCK_BREAK, RegionMessages.NO_BREAK)
        }
    }

    @EventHandler
    fun onBlockPlace(event: BlockPlaceEvent) {
        if (!guard.isAllowed(event.block.location, RegionFlags.BLOCK_PLACE, event.player)) {
            event.isCancelled = true
            guard.notifyDenied(event.player, RegionFlags.BLOCK_PLACE, RegionMessages.NO_PLACE)
        }
    }

    @EventHandler
    fun onAnvilDamaged(event: AnvilDamagedEvent) {
        val loc = event.inventory.location ?: return
        if (guard.isAllowed(loc, RegionFlags.USE_WITHOUT_BREAK)) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onBlockPhysics(event: BlockPhysicsEvent) {
        if (!guard.isAllowed(event.block.location, RegionFlags.BUILD)) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onBlockFromTo(event: BlockFromToEvent) {
        val flag = when (event.block.type) {
            Material.WATER -> RegionFlags.WATER_FLOW
            Material.LAVA -> RegionFlags.LAVA_FLOW
            else -> return
        }
        if (!guard.isAllowed(event.toBlock.location, flag)) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onBlockBurn(event: BlockBurnEvent) {
        if (!guard.isAllowed(event.block.location, RegionFlags.FIRE_SPREAD)) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onBlockSpread(event: BlockSpreadEvent) {
        val flag = when (event.source.type) {
            Material.FIRE -> RegionFlags.FIRE_SPREAD
            Material.GRASS_BLOCK -> RegionFlags.GRASS_GROWTH
            Material.MYCELIUM -> RegionFlags.MYCELIUM_SPREAD
            else -> return
        }
        if (!guard.isAllowed(event.block.location, flag)) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onBlockIgnite(event: BlockIgniteEvent) {
        if (event.cause == BlockIgniteEvent.IgniteCause.LAVA &&
            !guard.isAllowed(event.block.location, RegionFlags.LAVA_FIRE)
        ) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onBlockForm(event: BlockFormEvent) {
        val flag = when (event.newState.type) {
            Material.SNOW, Material.SNOW_BLOCK -> RegionFlags.SNOW_FALL
            Material.ICE -> RegionFlags.ICE_FORM
            else -> return
        }
        if (!guard.isAllowed(event.block.location, flag)) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onBlockFade(event: BlockFadeEvent) {
        val flag = when (event.block.type) {
            Material.SNOW, Material.SNOW_BLOCK -> RegionFlags.SNOW_MELT
            Material.ICE, Material.PACKED_ICE, Material.FROSTED_ICE -> RegionFlags.ICE_MELT
            else -> return
        }
        if (!guard.isAllowed(event.block.location, flag)) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onLeavesDecay(event: LeavesDecayEvent) {
        if (!guard.isAllowed(event.block.location, RegionFlags.LEAF_DECAY)) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onBlockGrow(event: BlockGrowEvent) {
        val mat = event.newState.type
        if ((mat == Material.BROWN_MUSHROOM || mat == Material.RED_MUSHROOM) &&
            !guard.isAllowed(event.block.location, RegionFlags.MUSHROOM_GROWTH)
        ) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onStructureGrow(event: StructureGrowEvent) {
        val type = event.species
        if ((type == TreeType.BROWN_MUSHROOM || type == TreeType.RED_MUSHROOM) &&
            !guard.isAllowed(event.location, RegionFlags.MUSHROOM_GROWTH)
        ) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onEntityExplode(event: EntityExplodeEvent) {
        val flag = when (event.entity) {
            is TNTPrimed -> RegionFlags.TNT
            is Creeper -> RegionFlags.CREEPER_EXPLOSION
            is Fireball, is LargeFireball -> RegionFlags.GHAST_FIREBALL
            else -> RegionFlags.OTHER_EXPLOSION
        }
        if (!guard.isAllowed(event.location, flag)) {
            event.blockList().clear()
            event.yield = 0.0f
        }
    }

    @EventHandler
    fun onBlockExplode(event: BlockExplodeEvent) {
        if (!guard.isAllowed(event.block.location, RegionFlags.OTHER_EXPLOSION)) {
            event.blockList().clear()
            event.yield = 0.0f
        }
    }

    @EventHandler
    fun onEntityChangeBlock(event: EntityChangeBlockEvent) {
        if (event.entity is Enderman && !guard.isAllowed(event.block.location, RegionFlags.ENDERMAN_GRIEF)) {
            event.isCancelled = true
        }
    }
}
