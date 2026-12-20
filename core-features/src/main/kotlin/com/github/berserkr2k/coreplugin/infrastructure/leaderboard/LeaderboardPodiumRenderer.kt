package com.github.berserkr2k.coreplugin.infrastructure.leaderboard

import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory
import com.destroystokyo.paper.profile.PlayerProfile
import net.kyori.adventure.text.minimessage.MiniMessage
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Display
import org.bukkit.entity.EntityType
import org.bukkit.entity.TextDisplay
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.bukkit.util.EulerAngle

internal class LeaderboardPodiumRenderer(
    private val plugin: Plugin,
    private val itemBuilderFactory: ItemBuilderFactory,
    private val messageService: MessageService
) {
    private val leaderboardKey = NamespacedKey(plugin, "leaderboard_id")
    private val rankKey = NamespacedKey(plugin, "leaderboard_rank")
    private val displayTypeKey = NamespacedKey(plugin, "leaderboard_display_type")
    private val miniMessage = MiniMessage.miniMessage()

    fun spawnOrFindStand(location: Location, leaderboardId: String, rank: Int, config: CustomLeaderboardConfig): ArmorStand {
        val existing = location.world.getNearbyEntities(location, 1.5, 1.5, 1.5) { entity ->
            entity is ArmorStand &&
                entity.persistentDataContainer.get(leaderboardKey, PersistentDataType.STRING) == leaderboardId &&
                (entity.persistentDataContainer.get(rankKey, PersistentDataType.INTEGER) ?: 1) == rank
        }.firstOrNull() as? ArmorStand

        val stand = existing ?: spawnNewStand(location, leaderboardId, rank)
        stand.passengers.forEach { it.remove() }

        val loadingText = messageService.getRawTemplate(LeaderboardMessages.LEADERBOARD_LOADING)
        syncDisplays(stand.location, leaderboardId, rank, config.headerAboveRank, loadingText, loadingText)
        return stand
    }

    private fun spawnNewStand(location: Location, leaderboardId: String, rank: Int): ArmorStand {
        plugin.logger.info("Spawneando nuevo podio ArmorStand para '$leaderboardId' (Rank $rank)")
        return (location.world.spawnEntity(location, EntityType.ARMOR_STAND) as ArmorStand).also { s ->
            s.setArms(true)
            s.setBasePlate(true)
            s.setGravity(false)
            s.isCustomNameVisible = false
            s.persistentDataContainer.set(leaderboardKey, PersistentDataType.STRING, leaderboardId)
            s.persistentDataContainer.set(rankKey, PersistentDataType.INTEGER, rank)
            s.rightArmPose = EulerAngle(Math.toRadians(-15.0), 0.0, Math.toRadians(10.0))
            s.leftArmPose = EulerAngle(Math.toRadians(-15.0), 0.0, Math.toRadians(-10.0))
        }
    }

    fun updatePodiumVisuals(
        activePodium: ActivePodium,
        leaderboardId: String,
        rank: Int,
        config: CustomLeaderboardConfig,
        entry: Map.Entry<String, Double>?,
        profile: PlayerProfile?
    ) {
        val stand = Bukkit.getEntity(activePodium.uuid) as? ArmorStand ?: return
        val skull = profile?.let { itemBuilderFactory.createSkull().skullProfile(it).build() } ?: ItemStack(Material.AIR)
        stand.setItem(EquipmentSlot.HEAD, skull)
        stand.passengers.forEach { it.remove() }

        val entryText = if (entry != null) {
            val format = config.formats[rank.toString()] ?: config.formats["default"]
                ?: "<yellow>#<pos></yellow> <gray><player></gray> » <green>$<balance></green>"
            format.replace("<pos>", rank.toString())
                .replace("<player>", entry.key)
                .replace("<balance>", String.format("%.2f", entry.value))
        } else {
            messageService.getRawTemplate(LeaderboardMessages.LEADERBOARD_VACANT).replace("<pos>", rank.toString())
        }
        val headerText = config.header.replace("%top_id%", config.displayName)
        syncDisplays(stand.location, leaderboardId, rank, config.headerAboveRank, entryText, headerText)
    }

    fun removeStandAndDisplays(active: ActivePodium, leaderboardId: String, rank: Int, radiusX: Double = 2.0, radiusY: Double = 3.0) {
        (Bukkit.getEntity(active.uuid) as? ArmorStand)?.let { stand ->
            stand.passengers.forEach { it.remove() }
            stand.remove()
        }
        removeDisplaysAround(active.location, leaderboardId, rank, radiusX, radiusY)
    }

    fun removeDisplaysAround(location: Location, leaderboardId: String, rank: Int, radiusX: Double = 0.8, radiusY: Double = 3.5) {
        location.world.getNearbyEntities(location, radiusX, radiusY, radiusX) { entity ->
            entity is TextDisplay &&
                entity.persistentDataContainer.get(leaderboardKey, PersistentDataType.STRING) == leaderboardId &&
                (entity.persistentDataContainer.get(rankKey, PersistentDataType.INTEGER) ?: 1) == rank
        }.forEach { it.remove() }
    }

    private fun syncDisplays(
        baseLoc: Location,
        leaderboardId: String,
        rank: Int,
        headerAboveRank: Int,
        entryText: String,
        headerText: String
    ) {
        val nearby = baseLoc.world.getNearbyEntities(baseLoc, 0.8, 3.5, 0.8) { entity ->
            entity is TextDisplay && entity.persistentDataContainer.get(leaderboardKey, PersistentDataType.STRING) == leaderboardId
        }.filterIsInstance<TextDisplay>()

        nearby.filter { (it.persistentDataContainer.get(rankKey, PersistentDataType.INTEGER) ?: 1) != rank }.forEach { it.remove() }
        val matching = nearby.filter { (it.persistentDataContainer.get(rankKey, PersistentDataType.INTEGER) ?: 1) == rank }
        val entryDisplays = matching.filter { it.persistentDataContainer.get(displayTypeKey, PersistentDataType.STRING) == "entry" }
        val headerDisplays = matching.filter { it.persistentDataContainer.get(displayTypeKey, PersistentDataType.STRING) == "header" }

        val entryDisplay = ensureDisplay(entryDisplays, baseLoc, 2.1, leaderboardId, rank, "entry")
        entryDisplay.text(miniMessage.deserialize(entryText))

        if (rank <= headerAboveRank) {
            val headerDisplay = ensureDisplay(headerDisplays, baseLoc, 2.45, leaderboardId, rank, "header")
            headerDisplay.text(miniMessage.deserialize(headerText))
        } else {
            headerDisplays.forEach { it.remove() }
        }
    }

    private fun ensureDisplay(
        existing: List<TextDisplay>,
        baseLoc: Location,
        yOffset: Double,
        leaderboardId: String,
        rank: Int,
        type: String
    ): TextDisplay {
        if (existing.isNotEmpty()) {
            existing.drop(1).forEach { it.remove() }
            return existing.first()
        }
        return (baseLoc.world.spawnEntity(baseLoc.clone().add(0.0, yOffset, 0.0), EntityType.TEXT_DISPLAY) as TextDisplay).also {
            it.setGravity(false)
            it.billboard = Display.Billboard.CENTER
            it.persistentDataContainer.set(leaderboardKey, PersistentDataType.STRING, leaderboardId)
            it.persistentDataContainer.set(rankKey, PersistentDataType.INTEGER, rank)
            it.persistentDataContainer.set(displayTypeKey, PersistentDataType.STRING, type)
        }
    }
}
