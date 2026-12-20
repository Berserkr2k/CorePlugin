package com.github.berserkr2k.coreplugin.infrastructure.leaderboard

import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.message.PlaceholderContext
import com.github.berserkr2k.coreplugin.api.core.state.PlayerStateService
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuService
import com.github.berserkr2k.coreplugin.api.text.ColorUtility
import org.bukkit.GameMode
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Player
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin

object ArmorStandEditorGui {

    private lateinit var plugin: Plugin
    private lateinit var playerStateService: PlayerStateService
    private lateinit var messageService: MessageService
    private lateinit var configService: ConfigService
    private lateinit var menuService: MenuService
    private lateinit var folderProvider: FeatureFolderProvider

    lateinit var editorConfig: EditorConfig
        private set
    lateinit var guiConfig: ArmorStandEditorGuiConfig

    fun init(
        plugin: Plugin,
        menuService: MenuService,
        playerStateService: PlayerStateService,
        messageService: MessageService,
        configService: ConfigService,
        folderProvider: FeatureFolderProvider
    ) {
        this.plugin = plugin
        this.menuService = menuService
        this.playerStateService = playerStateService
        this.messageService = messageService
        this.configService = configService
        this.folderProvider = folderProvider
        reloadConfigs()
    }

    fun reloadConfigs() {
        this.editorConfig = configService.loadModuleConfig("leaderboard", "settings.conf", EditorConfig::class.java, EditorConfig())
        this.guiConfig = configService.loadModuleConfig(
            "leaderboard",
            "menus/armorstand-editor.conf",
            ArmorStandEditorGuiConfig::class.java,
            createDefaultArmorStandEditorGuiConfig()
        )
    }

    private fun getEditorState(player: Player): ArmorStandEditorStateContainer =
        playerStateService.getContainer(player.uniqueId, ArmorStandEditorListener.ARMOR_STAND_EDITOR_STATE)

    fun open(plugin: Plugin, player: Player, stand: ArmorStand) {
        val state = getEditorState(player)
        val scale = state.scaleMode
        val scaleLore = messageService.getRawTemplate(
            if (scale == ScaleMode.COARSE) LeaderboardMessages.GUI_SCALE_COARSE else LeaderboardMessages.GUI_SCALE_FINE
        )
        val builder = menuService.createBuilder()
            .title(ColorUtility.parse(guiConfig.main.title))
            .slots(guiConfig.main.size)

        builder.registerAction("pose") { p ->
            ArmorStandEditorSubMenus.openPoseMenu(plugin, p, stand, menuService, messageService, guiConfig, editorConfig, ::getEditorState, ::open)
        }
        builder.registerAction("position") { p ->
            ArmorStandEditorSubMenus.openPositionMenu(plugin, p, stand, menuService, guiConfig, scale, ::open)
        }
        builder.registerAction("properties") { p ->
            ArmorStandEditorSubMenus.openPropertiesMenu(plugin, p, stand, menuService, messageService, guiConfig, ::open)
        }
        builder.registerAction("equipment") { p ->
            ArmorStandEditorSubMenus.openEquipmentMenu(p, stand, menuService, messageService, guiConfig)
        }
        builder.registerAction("copy") { p -> copySettings(p, stand) }
        builder.registerAction("paste") { p -> pasteSettings(p, stand) }
        builder.registerAction("rename") { p -> startRename(p, stand) }
        builder.registerAction("scale") { p -> toggleScale(plugin, p, stand, scale) }

        builder.loadFromConfig(guiConfig.main, mapOf("%scale_status%" to scaleLore))
        builder.build().open(player)
    }

    private fun copySettings(player: Player, stand: ArmorStand) {
        val equipMap = EquipmentSlot.values().associateWith<EquipmentSlot, ItemStack?> { stand.equipment.getItem(it) }
        getEditorState(player).copiedSettings = CopiedSettings(
            headPose = stand.headPose,
            bodyPose = stand.bodyPose,
            leftArmPose = stand.leftArmPose,
            rightArmPose = stand.rightArmPose,
            leftLegPose = stand.leftLegPose,
            rightLegPose = stand.rightLegPose,
            isSmall = stand.isSmall,
            hasArms = stand.hasArms(),
            hasBasePlate = stand.hasBasePlate(),
            isVisible = stand.isVisible,
            hasGravity = stand.hasGravity(),
            isInvulnerable = stand.isMarkedInvulnerable,
            equipment = equipMap
        )
        messageService.send(player, LeaderboardMessages.COPIED)
    }

    private fun pasteSettings(player: Player, stand: ArmorStand) {
        val copied = getEditorState(player).copiedSettings ?: run {
            messageService.send(player, LeaderboardMessages.NO_CLIPBOARD)
            return
        }
        stand.headPose = copied.headPose
        stand.bodyPose = copied.bodyPose
        stand.leftArmPose = copied.leftArmPose
        stand.rightArmPose = copied.rightArmPose
        stand.leftLegPose = copied.leftLegPose
        stand.rightLegPose = copied.rightLegPose
        stand.isSmall = copied.isSmall
        stand.setArms(copied.hasArms)
        stand.setBasePlate(copied.hasBasePlate)
        stand.isVisible = copied.isVisible
        stand.setGravity(copied.hasGravity)
        stand.isInvulnerable = copied.isInvulnerable

        if (player.gameMode == GameMode.CREATIVE && copied.equipment != null) {
            copied.equipment.forEach { (slot, item) -> stand.equipment.setItem(slot, item) }
            messageService.send(player, LeaderboardMessages.PASTED_ALL)
        } else {
            messageService.send(player, LeaderboardMessages.PASTED_POSE)
        }
    }

    private fun startRename(player: Player, stand: ArmorStand) {
        player.closeInventory()
        getEditorState(player).renamingStandUuid = stand.uniqueId
        messageService.send(player, LeaderboardMessages.WRITE_NAME)
    }

    private fun toggleScale(plugin: Plugin, player: Player, stand: ArmorStand, current: ScaleMode) {
        val nextScale = if (current == ScaleMode.COARSE) ScaleMode.FINE else ScaleMode.COARSE
        getEditorState(player).scaleMode = nextScale
        messageService.send(player, LeaderboardMessages.SCALE_CHANGED, PlaceholderContext.of("scale" to nextScale.name))
        open(plugin, player, stand)
    }
}
