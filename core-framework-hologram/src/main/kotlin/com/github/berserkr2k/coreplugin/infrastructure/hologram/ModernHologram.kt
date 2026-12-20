package com.github.berserkr2k.coreplugin.infrastructure.hologram

import com.github.berserkr2k.coreplugin.api.core.placeholder.PlaceholderService
import com.github.berserkr2k.coreplugin.infrastructure.hologram.packet.PacketSender
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.Bukkit
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

class ModernHologram(
    val id: String,
    initialLocation: Location,
    private val plugin: Plugin,
    private val placeholderService: PlaceholderService,
    private val packetSender: PacketSender
) {
    var location: Location = Location(
        initialLocation.world,
        initialLocation.blockX + 0.5,
        initialLocation.y,
        initialLocation.blockZ + 0.5,
        initialLocation.yaw,
        initialLocation.pitch
    )
    val textLines = CopyOnWriteArrayList<String>()
    val clickCommands = ConcurrentHashMap<Int, String>()
    
    val viewers = ConcurrentHashMap.newKeySet<UUID>()
    
    // Virtual entity IDs and UUIDs for TextDisplays
    val textEntityIds = CopyOnWriteArrayList<Int>()
    val textUuids = CopyOnWriteArrayList<UUID>()
    
    // Real server-side interaction entities for clickable lines
    val interactionEntities = ConcurrentHashMap<Int, org.bukkit.entity.Interaction>()
    
    var lineSpacing: Double = 0.28
    var backgroundColor: Int = 1073741824
    var renderDistance: Int = 48

    companion object {
        private val idCounter = java.util.concurrent.atomic.AtomicInteger(200000000)
        fun nextEntityId(): Int = idCounter.incrementAndGet()
    }

    private fun parseText(text: String, player: Player): net.kyori.adventure.text.Component {
        return placeholderService.parseLegacyStringSecurely(player, text)
    }

    /**
     * Sets up the lines, updates virtual display lists, and spawns real Interaction entities for clickable lines.
     */
    fun setup(textLines: List<String>, clickCommands: Map<Int, String> = emptyMap()) {
        // Remove existing interaction entities
        clearInteractions()
        
        this.textLines.clear()
        this.textLines.addAll(textLines)
        
        this.clickCommands.clear()
        this.clickCommands.putAll(clickCommands)
        
        // Generate new entity IDs and UUIDs for virtual text displays
        textEntityIds.clear()
        textUuids.clear()
        for (i in textLines.indices) {
            textEntityIds.add(nextEntityId())
            textUuids.add(UUID.randomUUID())
        }
        
        // Spawn interaction entities ONLY for lines that have click commands
        val world = location.world
        if (world != null) {
            for (i in textLines.indices) {
                clickCommands[i + 1] ?: continue
                
                val lineLoc = location.clone().add(0.0, -i * lineSpacing, 0.0)
                // Spawn the Interaction entity on the server
                val interaction = world.spawn(lineLoc, org.bukkit.entity.Interaction::class.java) { entity ->
                    entity.interactionWidth = 1.6f
                    entity.interactionHeight = 0.3f
                    entity.isResponsive = true
                }
                interactionEntities[i] = interaction
            }
        }
    }

    /**
     * Shows the virtual text displays to a player.
     */
    fun showTo(player: Player) {
        if (!viewers.add(player.uniqueId)) return
        
        var currentLoc = location.clone()
        for (i in textLines.indices) {
            val entityId = textEntityIds[i]
            val uuid = textUuids[i]
            val lineText = textLines[i]
            
            packetSender.spawnTextDisplay(player, entityId, uuid, currentLoc)
            
            val textComp = parseText(lineText, player)
            packetSender.updateMetadata(player, entityId, textComp, backgroundColor, true)
            
            currentLoc = currentLoc.add(0.0, -lineSpacing, 0.0)
        }
    }

    /**
     * Hides the virtual text displays from a player.
     */
    fun hideFrom(player: Player) {
        if (!viewers.remove(player.uniqueId)) return
        
        for (i in textLines.indices) {
            if (i < textEntityIds.size) {
                packetSender.destroyEntity(player, textEntityIds[i])
            }
        }
    }

    /**
     * Refreshes the text displays for active viewers (e.g. updating placeholder values).
     */
    fun refreshForViewers() {
        for (viewerUuid in viewers) {
            val player = Bukkit.getPlayer(viewerUuid) ?: continue
            if (!player.isOnline) continue

            for (i in textLines.indices) {
                if (i >= textEntityIds.size) break
                val entityId = textEntityIds[i]
                val lineText = textLines[i]

                val textComp = parseText(lineText, player)
                packetSender.updateMetadata(player, entityId, textComp, backgroundColor, true)
            }
        }
    }

    /**
     * Teleports the hologram and all its virtual lines & real interaction entities.
     */
    fun teleport(newLocation: Location) {
        val activeViewers = viewers.mapNotNull { Bukkit.getPlayer(it) }
        activeViewers.forEach { hideFrom(it) }
        
        val centered = Location(
            newLocation.world,
            newLocation.blockX + 0.5,
            newLocation.y,
            newLocation.blockZ + 0.5,
            newLocation.yaw,
            newLocation.pitch
        )
        this.location = centered
        
        // Relocate real interaction entities
        interactionEntities.forEach { (i, interaction) ->
            val lineLoc = centered.clone().add(0.0, -i * lineSpacing, 0.0)
            interaction.teleport(lineLoc)
        }
        
        // Re-spawn virtual displays for active viewers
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
     * Deletes the hologram, removing all virtual text displays and real interaction entities.
     */
    fun delete() {
        val activeViewers = viewers.mapNotNull { Bukkit.getPlayer(it) }
        activeViewers.forEach { hideFrom(it) }
        viewers.clear()
        
        clearInteractions()
        textEntityIds.clear()
        textUuids.clear()
    }
    
    private fun clearInteractions() {
        interactionEntities.values.forEach { it.remove() }
        interactionEntities.clear()
    }
}
