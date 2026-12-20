package com.github.berserkr2k.coreplugin.infrastructure.leaderboard

import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.framework.menu.Button
import com.github.berserkr2k.coreplugin.api.framework.menu.Menu
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuService
import com.github.berserkr2k.coreplugin.api.text.ColorUtility
import org.bukkit.Material
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin

internal object ArmorStandEditorSubMenus {

    private fun partDisplayName(messageService: MessageService, part: String): String = when (part.uppercase()) {
        "HEAD" -> messageService.getRawTemplate(LeaderboardMessages.PART_HEAD)
        "BODY" -> messageService.getRawTemplate(LeaderboardMessages.PART_BODY)
        "LEFT_ARM" -> messageService.getRawTemplate(LeaderboardMessages.PART_LEFT_ARM)
        "RIGHT_ARM" -> messageService.getRawTemplate(LeaderboardMessages.PART_RIGHT_ARM)
        "LEFT_LEG" -> messageService.getRawTemplate(LeaderboardMessages.PART_LEFT_LEG)
        "RIGHT_LEG" -> messageService.getRawTemplate(LeaderboardMessages.PART_RIGHT_LEG)
        else -> part
    }

    fun openPoseMenu(
        plugin: Plugin,
        player: Player,
        stand: ArmorStand,
        menuService: MenuService,
        messageService: MessageService,
        guiConfig: ArmorStandEditorGuiConfig,
        editorConfig: EditorConfig,
        getState: (Player) -> ArmorStandEditorStateContainer,
        onBackToMain: (Plugin, Player, ArmorStand) -> Unit
    ) {
        val builder = menuService.createBuilder()
            .title(ColorUtility.parse(guiConfig.pose.title))
            .slots(guiConfig.pose.size)

        listOf("HEAD", "BODY", "LEFT_ARM", "RIGHT_ARM", "LEFT_LEG", "RIGHT_LEG").forEach { part ->
            builder.registerAction("pose_${part.lowercase()}") { p ->
                openPartRotationMenu(plugin, p, stand, part, menuService, messageService, guiConfig, editorConfig, getState, onBackToMain)
            }
        }
        builder.registerAction("back_to_main") { p -> onBackToMain(plugin, p, stand) }
        builder.loadFromConfig(guiConfig.pose)
        builder.build().open(player)
    }

    private fun openPartRotationMenu(
        plugin: Plugin,
        player: Player,
        stand: ArmorStand,
        part: String,
        menuService: MenuService,
        messageService: MessageService,
        guiConfig: ArmorStandEditorGuiConfig,
        editorConfig: EditorConfig,
        getState: (Player) -> ArmorStandEditorStateContainer,
        onBackToMain: (Plugin, Player, ArmorStand) -> Unit
    ) {
        val partName = partDisplayName(messageService, part)
        val builder = menuService.createBuilder()
            .title(ColorUtility.parse(guiConfig.rotation.title.replace("%part_name%", partName)))
            .slots(guiConfig.rotation.size)

        listOf("X", "Y", "Z").forEach { axis ->
            builder.registerAction("adjust_${axis.lowercase()}") { p ->
                givePoseTool(p, stand, part, axis, messageService, editorConfig, getState(p))
            }
        }
        builder.registerAction("back_to_pose") { p ->
            openPoseMenu(plugin, p, stand, menuService, messageService, guiConfig, editorConfig, getState, onBackToMain)
        }
        builder.loadFromConfig(guiConfig.rotation, mapOf("%part_name%" to partName))
        builder.build().open(player)
    }

    private fun givePoseTool(
        player: Player,
        stand: ArmorStand,
        part: String,
        axis: String,
        messageService: MessageService,
        editorConfig: EditorConfig,
        state: ArmorStandEditorStateContainer
    ) {
        player.closeInventory()
        state.originalHandItem = player.inventory.itemInMainHand.clone()

        val tool = ItemStack(Material.valueOf(editorConfig.poseToolMaterial))
        val meta = tool.itemMeta ?: return
        val partName = partDisplayName(messageService, part)

        meta.displayName(ColorUtility.parse(editorConfig.poseToolName.replace("%part%", partName).replace("%axis%", axis)))
        meta.lore(editorConfig.poseToolLore.map { ColorUtility.parse(it.replace("%part%", partName).replace("%axis%", axis)) })
        meta.persistentDataContainer.set(ArmorStandEditorListener.poseToolKey, PersistentDataType.STRING, "${stand.uniqueId}:$part:$axis")
        tool.itemMeta = meta

        player.inventory.setItemInMainHand(tool)
        messageService.send(player, LeaderboardMessages.POSE_TOOL)
    }

    fun openPositionMenu(
        plugin: Plugin,
        player: Player,
        stand: ArmorStand,
        menuService: MenuService,
        guiConfig: ArmorStandEditorGuiConfig,
        scale: ScaleMode,
        onBackToMain: (Plugin, Player, ArmorStand) -> Unit
    ) {
        val dist = scale.moveDistance
        val deg = scale.rotationAngle
        val placeholders = mapOf("%dist%" to dist.toString(), "%deg%" to deg.toString())

        val builder = menuService.createBuilder()
            .title(ColorUtility.parse(guiConfig.position.title))
            .slots(guiConfig.position.size)

        val moves = mapOf(
            "move_x_plus" to Triple(dist, 0.0, 0.0),
            "move_x_minus" to Triple(-dist, 0.0, 0.0),
            "move_y_plus" to Triple(0.0, dist, 0.0),
            "move_y_minus" to Triple(0.0, -dist, 0.0),
            "move_z_plus" to Triple(0.0, 0.0, dist),
            "move_z_minus" to Triple(0.0, 0.0, -dist)
        )
        moves.forEach { (action, offset) ->
            builder.registerAction(action) { _ ->
                stand.teleport(stand.location.clone().add(offset.first, offset.second, offset.third))
            }
        }
        builder.registerAction("yaw_plus") { _ -> stand.teleport(stand.location.clone().apply { yaw += deg.toFloat() }) }
        builder.registerAction("yaw_minus") { _ -> stand.teleport(stand.location.clone().apply { yaw -= deg.toFloat() }) }
        builder.registerAction("back_to_main") { p -> onBackToMain(plugin, p, stand) }

        builder.loadFromConfig(guiConfig.position, placeholders)
        builder.build().open(player)
    }

    fun openPropertiesMenu(
        plugin: Plugin,
        player: Player,
        stand: ArmorStand,
        menuService: MenuService,
        messageService: MessageService,
        guiConfig: ArmorStandEditorGuiConfig,
        onBackToMain: (Plugin, Player, ArmorStand) -> Unit
    ) {
        val yes = messageService.getRawTemplate(LeaderboardMessages.GUI_STATUS_YES)
        val no = messageService.getRawTemplate(LeaderboardMessages.GUI_STATUS_NO)
        val placeholders = mapOf(
            "%arms_status%" to if (stand.hasArms()) yes else no,
            "%visibility_status%" to if (stand.isVisible) yes else no,
            "%baseplate_status%" to if (stand.hasBasePlate()) yes else no,
            "%small_status%" to if (stand.isSmall) yes else no,
            "%gravity_status%" to if (stand.hasGravity()) yes else no,
            "%invulnerable_status%" to if (stand.isMarkedInvulnerable) yes else no
        )

        val builder = menuService.createBuilder()
            .title(ColorUtility.parse(guiConfig.properties.title))
            .slots(guiConfig.properties.size)

        val reopen: (Player) -> Unit = { p ->
            openPropertiesMenu(plugin, p, stand, menuService, messageService, guiConfig, onBackToMain)
        }
        builder.registerAction("toggle_arms") { p -> stand.setArms(!stand.hasArms()); reopen(p) }
        builder.registerAction("toggle_visibility") { p -> stand.isVisible = !stand.isVisible; reopen(p) }
        builder.registerAction("toggle_baseplate") { p -> stand.setBasePlate(!stand.hasBasePlate()); reopen(p) }
        builder.registerAction("toggle_small") { p -> stand.isSmall = !stand.isSmall; reopen(p) }
        builder.registerAction("toggle_gravity") { p -> stand.setGravity(!stand.hasGravity()); reopen(p) }
        builder.registerAction("toggle_invulnerable") { p -> stand.isInvulnerable = !stand.isMarkedInvulnerable; reopen(p) }
        builder.registerAction("back_to_main") { p -> onBackToMain(plugin, p, stand) }

        builder.loadFromConfig(guiConfig.properties, placeholders)
        builder.build().open(player)
    }

    fun openEquipmentMenu(
        player: Player,
        stand: ArmorStand,
        menuService: MenuService,
        messageService: MessageService,
        guiConfig: ArmorStandEditorGuiConfig
    ) {
        val equipment = stand.equipment
        val itemsSlots = mapOf(
            10 to (equipment.helmet ?: ItemStack(Material.AIR)),
            11 to (equipment.chestplate ?: ItemStack(Material.AIR)),
            12 to (equipment.leggings ?: ItemStack(Material.AIR)),
            13 to (equipment.boots ?: ItemStack(Material.AIR)),
            14 to equipment.itemInMainHand,
            15 to equipment.itemInOffHand
        )

        lateinit var menu: Menu
        val builder = menuService.createBuilder()
            .title(ColorUtility.parse(guiConfig.equipment.title))
            .slots(guiConfig.equipment.size)

        itemsSlots.forEach { (slot, item) -> builder.button(slot, Button.builder().icon(item).build()) }
        val interactable = listOf(10, 11, 12, 13, 14, 15)
        builder.interactableSlots(interactable)
        builder.closeAction { p ->
            equipment.setHelmet(menu.getItem(10) ?: ItemStack(Material.AIR))
            equipment.setChestplate(menu.getItem(11) ?: ItemStack(Material.AIR))
            equipment.setLeggings(menu.getItem(12) ?: ItemStack(Material.AIR))
            equipment.setBoots(menu.getItem(13) ?: ItemStack(Material.AIR))
            equipment.setItemInMainHand(menu.getItem(14) ?: ItemStack(Material.AIR))
            equipment.setItemInOffHand(menu.getItem(15) ?: ItemStack(Material.AIR))
            messageService.send(p, LeaderboardMessages.EQUIP_SYNCED)
        }
        builder.loadFromConfig(guiConfig.equipment, ignoreSlots = interactable)
        menu = builder.build()
        menu.open(player)
    }
}
