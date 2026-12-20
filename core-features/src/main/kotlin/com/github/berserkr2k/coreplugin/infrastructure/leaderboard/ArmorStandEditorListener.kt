package com.github.berserkr2k.coreplugin.infrastructure.leaderboard

import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler
import com.github.berserkr2k.coreplugin.api.core.state.PlayerStateService
import com.github.berserkr2k.coreplugin.api.core.state.StateContainerType
import com.github.berserkr2k.coreplugin.api.feature.leaderboard.LeaderboardService
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuService
import io.papermc.paper.event.player.AsyncChatEvent
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerInteractAtEntityEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import java.util.UUID

class ArmorStandEditorListener(
    private val leaderboardService: LeaderboardService,
    private val menuService: MenuService,
    private val itemBuilderFactory: ItemBuilderFactory,
    private val plugin: Plugin,
    private val regionTaskScheduler: RegionTaskScheduler,
    private val stateService: PlayerStateService,
    private val messageService: MessageService
) : Listener {

    private val editorKey = NamespacedKey(plugin, "stand_editor_tool")
    private val poseController = ArmorStandPoseController(regionTaskScheduler, messageService)

    private fun getEditorState(uuid: UUID): ArmorStandEditorStateContainer =
        stateService.getContainer(uuid, ARMOR_STAND_EDITOR_STATE)

    companion object {
        val ARMOR_STAND_EDITOR_STATE = StateContainerType { ArmorStandEditorStateContainer() }
        lateinit var poseToolKey: NamespacedKey
    }

    init {
        poseToolKey = NamespacedKey(plugin, "stand_pose_tool")
    }

    private fun getToolData(item: ItemStack?): Triple<UUID, String, String>? {
        if (item == null || item.type.isAir) return null
        val meta = item.itemMeta ?: return null
        val dataStr = meta.persistentDataContainer.get(poseToolKey, PersistentDataType.STRING) ?: return null
        val parts = dataStr.split(":")
        if (parts.size < 3) return null
        val uuid = try { UUID.fromString(parts[0]) } catch (_: Exception) { return null }
        return Triple(uuid, parts[1], parts[2])
    }

    private fun returnToEditorMenu(player: Player, standUuid: UUID?) {
        cleanupPoseTool(player)
        val stand = standUuid?.let { Bukkit.getEntity(it) as? ArmorStand }
        if (stand != null) {
            ArmorStandEditorGui.open(plugin, player, stand)
        } else {
            messageService.send(player, LeaderboardMessages.LEADERBOARD_ARMORSTAND_NOT_FOUND)
        }
    }

    @EventHandler
    fun onPlayerInteractEntity(event: PlayerInteractEntityEvent) {
        val player = event.player
        val target = event.rightClicked as? ArmorStand ?: return
        val item = player.inventory.itemInMainHand
        if (item.type.isAir) return
        val meta = item.itemMeta ?: return

        if (meta.persistentDataContainer.has(editorKey, PersistentDataType.BOOLEAN)) {
            event.isCancelled = true
            getEditorState(player.uniqueId).editingStandUuid = target.uniqueId
            ArmorStandEditorGui.open(plugin, player, target)
            return
        }

        val (standUuid, part, axis) = getToolData(item) ?: return
        event.isCancelled = true
        if (player.isSneaking) {
            returnToEditorMenu(player, standUuid)
        } else {
            poseController.applyPoseChange(player, standUuid, part, axis, getEditorState(player.uniqueId).scaleMode, isIncrease = false)
        }
    }

    @EventHandler
    fun onPlayerInteractAtEntity(event: PlayerInteractAtEntityEvent) {
        val player = event.player
        val (standUuid, part, axis) = getToolData(player.inventory.itemInMainHand) ?: return
        event.isCancelled = true

        if (player.isSneaking) {
            returnToEditorMenu(player, standUuid)
        } else {
            poseController.applyPoseChange(player, standUuid, part, axis, getEditorState(player.uniqueId).scaleMode, isIncrease = false)
        }
    }

    @EventHandler
    fun onPlayerInteract(event: PlayerInteractEvent) {
        val player = event.player
        val (standUuid, part, axis) = getToolData(player.inventory.itemInMainHand) ?: return
        event.isCancelled = true

        val isRightClick = event.action == Action.RIGHT_CLICK_AIR || event.action == Action.RIGHT_CLICK_BLOCK
        if (player.isSneaking && isRightClick) {
            returnToEditorMenu(player, standUuid)
            return
        }

        val isIncrease = when (event.action) {
            Action.LEFT_CLICK_AIR, Action.LEFT_CLICK_BLOCK -> true
            Action.RIGHT_CLICK_AIR, Action.RIGHT_CLICK_BLOCK -> false
            else -> return
        }
        poseController.applyPoseChange(player, standUuid, part, axis, getEditorState(player.uniqueId).scaleMode, isIncrease)
    }

    @EventHandler
    fun onEntityDamageByEntity(event: EntityDamageByEntityEvent) {
        val player = event.damager as? Player ?: return
        val (standUuid, part, axis) = getToolData(player.inventory.itemInMainHand) ?: return
        event.isCancelled = true
        poseController.applyPoseChange(player, standUuid, part, axis, getEditorState(player.uniqueId).scaleMode, isIncrease = true)
    }

    @EventHandler
    fun onPlayerDropItem(event: PlayerDropItemEvent) {
        val player = event.player
        val item = event.itemDrop.itemStack
        if (item.type.isAir) return
        val meta = item.itemMeta ?: return
        if (!meta.persistentDataContainer.has(poseToolKey, PersistentDataType.STRING)) return

        event.isCancelled = true
        val dataStr = meta.persistentDataContainer.get(poseToolKey, PersistentDataType.STRING) ?: ""
        val firstPart = dataStr.split(":").firstOrNull()
        val standUuid = firstPart?.let { try { UUID.fromString(it) } catch (_: Exception) { null } }
        returnToEditorMenu(player, standUuid)
    }

    @EventHandler
    fun onInventoryClick(event: InventoryClickEvent) {
        val item = event.currentItem ?: return
        if (item.type.isAir) return
        val meta = item.itemMeta ?: return
        if (meta.persistentDataContainer.has(poseToolKey, PersistentDataType.STRING)) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onPlayerQuit(event: PlayerQuitEvent) = cleanupPoseTool(event.player)

    @EventHandler
    fun onPlayerDeath(event: PlayerDeathEvent) = cleanupPoseTool(event.entity)

    private fun cleanupPoseTool(player: Player) {
        val state = getEditorState(player.uniqueId)
        val backup = state.originalHandItem
        state.originalHandItem = null
        val mainHand = player.inventory.itemInMainHand
        if (mainHand.type == Material.AIR) return
        val meta = mainHand.itemMeta ?: return
        if (!meta.persistentDataContainer.has(poseToolKey, PersistentDataType.STRING)) return

        val restored = if (backup != null && backup.type != Material.AIR) backup else ItemStack(Material.AIR)
        player.inventory.setItemInMainHand(restored)
    }

    @EventHandler
    fun onPlayerChat(event: AsyncChatEvent) {
        val player = event.player
        val state = getEditorState(player.uniqueId)
        val targetStandUuid = state.renamingStandUuid
        state.renamingStandUuid = null
        if (targetStandUuid == null) return

        event.isCancelled = true
        val rawText = PlainTextComponentSerializer.plainText().serialize(event.message())
        val deserialized = LegacyComponentSerializer.legacyAmpersand().deserialize(rawText)
        val stand = Bukkit.getEntity(targetStandUuid) as? ArmorStand
        if (stand == null) {
            messageService.send(player, LeaderboardMessages.LEADERBOARD_ARMORSTAND_NOT_FOUND)
            return
        }

        regionTaskScheduler.runAtLocation(stand.location) {
            stand.customName(deserialized)
            stand.isCustomNameVisible = true
            messageService.send(player, LeaderboardMessages.LEADERBOARD_NAME_ASSIGNED)
        }
    }
}
