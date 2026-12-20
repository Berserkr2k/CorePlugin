package com.github.berserkr2k.coreplugin.infrastructure.hologram

import com.github.berserkr2k.coreplugin.api.core.placeholder.PlaceholderService
import com.github.berserkr2k.coreplugin.api.text.ColorUtility
import com.github.berserkr2k.coreplugin.infrastructure.hologram.packet.PacketSender
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.entity.Display
import org.bukkit.entity.Interaction
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.plugin.Plugin
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class ModernHologram(
    val id: String,
    initialLocation: Location,
    private val plugin: Plugin,
    private val placeholderService: PlaceholderService,
    private val packetSender: PacketSender
) {
    var location: Location = centerLocation(initialLocation)
    val textLines = CopyOnWriteArrayList<String>()
    val clickCommands = ConcurrentHashMap<Int, String>()

    val viewers = ConcurrentHashMap.newKeySet<UUID>()

    // Virtual entity IDs and UUIDs for dynamic per-player TextDisplays (PacketSender path)
    val textEntityIds = CopyOnWriteArrayList<Int>()
    val textUuids = CopyOnWriteArrayList<UUID>()

    // Non-persistent Paper API TextDisplays for static shared holograms
    val staticDisplayEntities = ConcurrentHashMap<Int, TextDisplay>()

    // Real server-side interaction entities for clickable lines
    val interactionEntities = ConcurrentHashMap<Int, Interaction>()

    var lineSpacing: Double = 0.28
    var backgroundColor: Int = 1073741824
    var renderDistance: Int = 48
    var updateStrategy: UpdateStrategy = UpdateStrategy.PERIODIC

    companion object {
        private val idCounter = AtomicInteger(200000000)
        fun nextEntityId(): Int = idCounter.incrementAndGet()

        private fun centerLocation(loc: Location): Location = Location(
            loc.world,
            loc.blockX + 0.5,
            loc.y,
            loc.blockZ + 0.5,
            loc.yaw,
            loc.pitch
        )
    }

    private fun isStaticMode(): Boolean =
        updateStrategy == UpdateStrategy.STATIC && textLines.none { it.contains('%') }

    private fun parseText(text: String, player: Player): Component =
        placeholderService.parseLegacyStringSecurely(player, text)

    /**
     * Sets up hologram lines using pure Paper [TextDisplay] entities for static content
     * or virtual packet-based displays for dynamic per-player content.
     */
    fun setup(textLines: List<String>, clickCommands: Map<Int, String> = emptyMap()) {
        clearInteractions()
        clearStaticDisplays()

        this.textLines.clear()
        this.textLines.addAll(textLines)

        this.clickCommands.clear()
        this.clickCommands.putAll(clickCommands)

        textEntityIds.clear()
        textUuids.clear()

        val world = location.world
        if (isStaticMode()) {
            if (world != null) {
                for (i in textLines.indices) {
                    val lineLoc = location.clone().add(0.0, -i * lineSpacing, 0.0)
                    val display = world.spawn(lineLoc, TextDisplay::class.java) { entity ->
                        entity.isPersistent = false
                        entity.billboard = Display.Billboard.CENTER
                        entity.backgroundColor = Color.fromARGB(backgroundColor)
                        entity.lineWidth = 3000
                        entity.isShadowed = true
                        entity.viewRange = (renderDistance / 64f).coerceIn(0.1f, 4f)
                        entity.isVisibleByDefault = false
                        entity.text(ColorUtility.parse(textLines[i]))
                    }
                    staticDisplayEntities[i] = display
                }
            }
        } else {
            for (i in textLines.indices) {
                textEntityIds.add(nextEntityId())
                textUuids.add(UUID.randomUUID())
            }
        }

        if (world != null) {
            for (i in textLines.indices) {
                clickCommands[i + 1] ?: continue
                val lineLoc = location.clone().add(0.0, -i * lineSpacing, 0.0)
                val interaction = world.spawn(lineLoc, Interaction::class.java) { entity ->
                    entity.interactionWidth = 1.6f
                    entity.interactionHeight = 0.3f
                    entity.isResponsive = true
                }
                interactionEntities[i] = interaction
            }
        }
    }

    /**
     * Shows the hologram text displays to a player.
     */
    fun showTo(player: Player) {
        if (!viewers.add(player.uniqueId)) return

        if (isStaticMode()) {
            staticDisplayEntities.values.forEach { display ->
                if (display.isValid) {
                    player.showEntity(plugin, display)
                }
            }
            return
        }

        var currentLoc = location.clone()
        for (i in textLines.indices) {
            if (i >= textEntityIds.size || i >= textUuids.size) break
            val entityId = textEntityIds[i]
            val uuid = textUuids[i]
            val lineText = textLines[i]

            packetSender.spawnTextDisplay(player, entityId, uuid, currentLoc)
            packetSender.updateMetadata(player, entityId, parseText(lineText, player), backgroundColor, true)
            currentLoc = currentLoc.add(0.0, -lineSpacing, 0.0)
        }
    }

    /**
     * Hides the hologram text displays from a player.
     */
    fun hideFrom(player: Player) {
        if (!viewers.remove(player.uniqueId)) return

        if (isStaticMode()) {
            staticDisplayEntities.values.forEach { display ->
                if (display.isValid) {
                    player.hideEntity(plugin, display)
                }
            }
            return
        }

        for (i in textLines.indices) {
            if (i < textEntityIds.size) {
                packetSender.destroyEntity(player, textEntityIds[i])
            }
        }
    }

    /**
     * Refreshes dynamic text displays for active viewers (e.g. updating placeholder values).
     */
    fun refreshForViewers() {
        if (isStaticMode()) return

        for (viewerUuid in viewers) {
            val player = Bukkit.getPlayer(viewerUuid) ?: continue
            if (!player.isOnline) continue

            for (i in textLines.indices) {
                if (i >= textEntityIds.size) break
                packetSender.updateMetadata(player, textEntityIds[i], parseText(textLines[i], player), backgroundColor, true)
            }
        }
    }

    /**
     * Teleports the hologram and all its display and interaction entities.
     */
    fun teleport(newLocation: Location) {
        val activeViewers = viewers.mapNotNull { Bukkit.getPlayer(it) }
        activeViewers.forEach { hideFrom(it) }

        val centered = centerLocation(newLocation)
        this.location = centered

        staticDisplayEntities.forEach { (i, display) ->
            if (display.isValid) {
                display.teleport(centered.clone().add(0.0, -i * lineSpacing, 0.0))
            }
        }
        interactionEntities.forEach { (i, interaction) ->
            interaction.teleport(centered.clone().add(0.0, -i * lineSpacing, 0.0))
        }

        activeViewers.forEach { showTo(it) }
    }

    /**
     * Updates text lines and click commands dynamically.
     */
    fun updateText(newLines: List<String>, clickCommands: Map<Int, String> = emptyMap()) {
        val activeViewers = viewers.mapNotNull { Bukkit.getPlayer(it) }
        activeViewers.forEach { hideFrom(it) }

        setup(newLines, clickCommands)

        activeViewers.forEach { showTo(it) }
    }

    /**
     * Deletes the hologram, removing all display and interaction entities.
     */
    fun delete() {
        val activeViewers = viewers.mapNotNull { Bukkit.getPlayer(it) }
        activeViewers.forEach { hideFrom(it) }
        viewers.clear()

        clearStaticDisplays()
        clearInteractions()
        textEntityIds.clear()
        textUuids.clear()
    }

    private fun clearStaticDisplays() {
        staticDisplayEntities.values.forEach { if (it.isValid) it.remove() }
        staticDisplayEntities.clear()
    }

    private fun clearInteractions() {
        interactionEntities.values.forEach { it.remove() }
        interactionEntities.clear()
    }
}
