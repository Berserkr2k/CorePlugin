package com.github.berserkr2k.coreplugin.infrastructure.hologram

import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.plugin.Plugin
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.entity.Interaction
import org.bukkit.event.Listener
import org.bukkit.event.EventHandler
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import java.util.concurrent.ConcurrentHashMap
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.api.core.lifecycle.LifecycleTracker
import com.github.berserkr2k.coreplugin.api.core.lifecycle.ResourceOwner
import com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler
import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler
import com.github.berserkr2k.coreplugin.api.core.scheduler.Task
import com.github.berserkr2k.coreplugin.infrastructure.hologram.packet.PaperPacketSender

class HologramService(
    private val plugin: Plugin,
    private val placeholderService: com.github.berserkr2k.coreplugin.api.core.placeholder.PlaceholderService,
    private val folderProvider: FeatureFolderProvider,
    private val configService: com.github.berserkr2k.coreplugin.api.core.config.ConfigService,
    private val taskScheduler: TaskScheduler,
    private val regionTaskScheduler: RegionTaskScheduler
) : com.github.berserkr2k.coreplugin.api.framework.hologram.HologramService, com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable, Listener {
    private val activeHolograms = ConcurrentHashMap<String, ModernHologram>()
    private val refreshTasks = ConcurrentHashMap<String, Task>()
    private val configs = ConcurrentHashMap<String, HologramConfig>()
    
    private val hologramsFolder = folderProvider.getFeatureDataFolder("holograms").toFile()
    private val packetSender = PaperPacketSender()

    private val playerTrackingTasks = ConcurrentHashMap<org.bukkit.entity.Player, Task>()

    /**
     * Lifecycle tracker injected by [HologramFeature.onEnable]. Available after [onFeatureEnabled].
     * Stored as nullable to allow safe construction before the feature context is live.
     */
    @Volatile
    private var lifecycleTracker: LifecycleTracker? = null

    init {
        // Load all holograms dynamically during bootstrap
        loadAllHolograms()

        // Register Bukkit interaction and damage listeners for clickable lines
        plugin.server.pluginManager.registerEvents(this, plugin)

        // Register player quit listener
        taskScheduler.runSync {
            plugin.server.pluginManager.registerEvents(HologramListener(plugin, this), plugin)
        }

        // Note: startTracking for already-online players is deferred to onFeatureEnabled()
        // because the LifecycleTracker is not available yet at construction time.
    }

    /**
     * Called from [HologramFeature.onEnable] once the feature context is live.
     * Injects the [LifecycleTracker] and starts proximity tracking for any players
     * already online (relevant for hot-reloads).
     */
    fun onFeatureEnabled(tracker: LifecycleTracker) {
        this.lifecycleTracker = tracker
        Bukkit.getOnlinePlayers().forEach { player ->
            startTracking(player)
        }
    }

    private val tempConfigs = ConcurrentHashMap<String, HologramConfig>()

    override suspend fun prepare(): Result<Unit> {
        return kotlin.runCatching {
            tempConfigs.clear()
            val files = hologramsFolder.listFiles { _, name -> name.endsWith(".conf") } ?: emptyArray()
            for (file in files) {
                val id = file.nameWithoutExtension.lowercase()
                val loadedConfig = loadConfig(file, id)
                tempConfigs[id] = loadedConfig
            }
        }
    }

    override suspend fun commit() {
        shutdown()
        configs.clear()
        configs.putAll(tempConfigs)
        tempConfigs.clear()

        configs.forEach { (id, loadedConfig) ->
            val world = Bukkit.getWorld(loadedConfig.world)
            if (world != null) {
                val loc = Location(world, loadedConfig.x, loadedConfig.y, loadedConfig.z)

                regionTaskScheduler.runAtLocation(loc) {
                    // Cleanup physical remnant entities from previous runs or crashes
                    world.getNearbyEntities(loc, 3.0, 5.0, 3.0) { entity ->
                        entity is TextDisplay || entity is Interaction
                    }.forEach { it.remove() }

                    // Initialize the virtual hologram
                    val holo = ModernHologram(id, loc, plugin, placeholderService, packetSender)
                    holo.lineSpacing = loadedConfig.lineSpacing
                    holo.backgroundColor = loadedConfig.backgroundColor
                    holo.renderDistance = loadedConfig.renderDistance
                    holo.updateStrategy = loadedConfig.updateStrategy
                    holo.setup(loadedConfig.lines, loadedConfig.clickCommands)
                    activeHolograms[id] = holo

                    // Schedule updates based on strategy
                    if (loadedConfig.updateStrategy == UpdateStrategy.PERIODIC) {
                        scheduleHologramUpdate(holo, loadedConfig.updateIntervalTicks)
                    }
                }
            }
        }
        
        // Re-start tracking for all players after reload
        Bukkit.getOnlinePlayers().forEach { player ->
            startTracking(player)
        }
        
        plugin.logger.info("Successfully reloaded ${activeHolograms.size} holograms from config.")
    }

    private fun loadConfig(file: java.io.File, id: String): HologramConfig {
        return configService.loadConfig(file, HologramConfig::class.java, HologramConfig(id = id))
    }

    private fun saveConfig(file: java.io.File, config: HologramConfig) {
        configService.saveConfig(file, HologramConfig::class.java, config)
    }

    fun loadAllHolograms() {
        shutdown()
        configs.clear()

        val files = hologramsFolder.listFiles { _, name -> name.endsWith(".conf") } ?: emptyArray()

        val futures = files.map { file ->
            val id = file.nameWithoutExtension.lowercase()
            java.util.concurrent.CompletableFuture.supplyAsync({
                loadConfig(file, id)
            }, { command -> taskScheduler.runAsync(command) }).thenAccept { loadedConfig ->
                configs[id] = loadedConfig

                val world = Bukkit.getWorld(loadedConfig.world)
                if (world != null) {
                    val loc = Location(world, loadedConfig.x, loadedConfig.y, loadedConfig.z)

                    regionTaskScheduler.runAtLocation(loc) {
                        // Cleanup physical remnant entities from previous runs or crashes
                        world.getNearbyEntities(loc, 3.0, 5.0, 3.0) { entity ->
                            entity is TextDisplay || entity is Interaction
                        }.forEach { it.remove() }

                        // Initialize the virtual hologram
                        val holo = ModernHologram(id, loc, plugin, placeholderService, packetSender)
                        holo.lineSpacing = loadedConfig.lineSpacing
                        holo.backgroundColor = loadedConfig.backgroundColor
                        holo.renderDistance = loadedConfig.renderDistance
                        holo.updateStrategy = loadedConfig.updateStrategy
                        holo.setup(loadedConfig.lines, loadedConfig.clickCommands)
                        activeHolograms[id] = holo

                        // Schedule updates based on strategy
                        if (loadedConfig.updateStrategy == UpdateStrategy.PERIODIC) {
                            scheduleHologramUpdate(holo, loadedConfig.updateIntervalTicks)
                        }
                    }
                }
            }
        }

        java.util.concurrent.CompletableFuture.allOf(*futures.toTypedArray()).join()
    }

    /**
     * Registers a player-specific repeating task on their entity scheduler to compute nearby holograms.
     * This avoids unsafe global queries and guarantees all updates run on the player's tick thread.
     *
     * Scalability Note: For environments with high player/hologram counts, partition holograms by
     * world/chunk/region to avoid doing O(players * holograms) distance checks every period.
     */
    fun startTracking(player: Player) {
        stopTracking(player)
        val task = regionTaskScheduler.runTimerAtEntity(player, Runnable {
            activeHolograms.values.forEach { holo ->
                val dist = holo.renderDistance.toDouble()
                val inRange = player.world == holo.location.world && player.location.distanceSquared(holo.location) <= dist * dist
                val isViewing = holo.viewers.contains(player.uniqueId)
                if (inRange && !isViewing) {
                    holo.showTo(player)
                } else if (!inRange && isViewing) {
                    holo.hideFrom(player)
                }
            }
        }, 20L, 20L)
        playerTrackingTasks[player] = task
        lifecycleTracker?.registerTask(ResourceOwner("HologramPlayerProximityScan[${player.name}]"), task)
    }

    fun stopTracking(player: Player) {
        val task = playerTrackingTasks.remove(player) ?: return
        task.cancel()
        lifecycleTracker?.unregisterTask(task)
    }

    @EventHandler
    fun onPlayerInteractEntity(event: PlayerInteractEntityEvent) {
        val clicked = event.rightClicked
        if (clicked is Interaction) {
            val actionCmd = findClickAction(clicked.uniqueId) ?: return
            executeClickCommand(event.player, actionCmd)
        }
    }

    @EventHandler
    fun onEntityDamageByEntity(event: EntityDamageByEntityEvent) {
        val clicked = event.entity
        val damager = event.damager
        if (clicked is Interaction && damager is Player) {
            val actionCmd = findClickAction(clicked.uniqueId) ?: return
            executeClickCommand(damager, actionCmd)
            event.isCancelled = true
        }
    }

    private fun findClickAction(uuid: java.util.UUID): String? {
        for (holo in activeHolograms.values) {
            for ((lineIndex, interaction) in holo.interactionEntities) {
                if (interaction.uniqueId == uuid) {
                    return holo.clickCommands[lineIndex + 1]
                }
            }
        }
        return null
    }

    private fun executeClickCommand(player: Player, cmd: String) {
        regionTaskScheduler.runAtLocation(player.location) {
            val parsedCmd = cmd.replace("%player%", player.name)
            player.performCommand(parsedCmd)
        }
    }

    override fun createHologram(id: String, location: Location, lines: List<String>) {
        createHologram(id, location, lines, emptyMap(), null, null, UpdateStrategy.PERIODIC, 1200L, null)
    }

    /**
     * Dynamically creates a hologram and enforces uniqueness.
     */
    fun createHologram(
        id: String,
        location: Location,
        lines: List<String>,
        clickCommands: Map<Int, String> = emptyMap(),
        lineSpacing: Double? = null,
        backgroundColor: Int? = null,
        updateStrategy: UpdateStrategy = UpdateStrategy.PERIODIC,
        updateIntervalTicks: Long = 1200L,
        renderDistance: Int? = null
    ): ModernHologram {
        // Enforce uniqueness
        deleteHologram(id)

        val holo = ModernHologram(id, location, plugin, placeholderService, packetSender)
        holo.lineSpacing = lineSpacing ?: 0.28
        holo.backgroundColor = backgroundColor ?: 1073741824
        holo.renderDistance = renderDistance ?: 48
        activeHolograms[id] = holo

        regionTaskScheduler.runAtLocation(location) {
            holo.setup(lines, clickCommands)

            // Instantly show to players in range
            Bukkit.getOnlinePlayers().forEach { player ->
                val dist = holo.renderDistance.toDouble()
                if (player.world == location.world && player.location.distanceSquared(location) <= dist * dist) {
                    holo.showTo(player)
                }
            }

            // Schedule periodic task if applicable
            if (updateStrategy == UpdateStrategy.PERIODIC) {
                scheduleHologramUpdate(holo, updateIntervalTicks)
            }
        }

        // Save configuration to disk
        val newConfig = HologramConfig(
            id = id,
            world = location.world.name,
            x = location.x,
            y = location.y,
            z = location.z,
            lines = lines,
            clickCommands = clickCommands,
            lineSpacing = lineSpacing ?: 0.28,
            backgroundColor = backgroundColor ?: 1073741824,
            updateStrategy = updateStrategy,
            updateIntervalTicks = updateIntervalTicks,
            renderDistance = renderDistance ?: 48
        )
        configs[id] = newConfig
        
        taskScheduler.runAsync {
            saveConfig(hologramsFolder.resolve("$id.conf"), newConfig)
        }

        return holo
    }

    /**
     * Dynamically edits the hologram text lines.
     */
    override fun editHologram(id: String, lines: List<String>): Boolean {
        val holo = activeHolograms[id] ?: return false
        val oldConfig = configs[id] ?: return false
        
        regionTaskScheduler.runAtLocation(holo.location) {
            holo.updateText(lines, oldConfig.clickCommands)
        }

        val newConfig = oldConfig.copy(lines = lines)
        configs[id] = newConfig
        
        taskScheduler.runAsync {
            saveConfig(hologramsFolder.resolve("$id.conf"), newConfig)
        }
        return true
    }

    /**
     * Teleports a hologram and relocates all visual lines and interaction entities.
     */
    override fun moveHologram(id: String, location: Location): Boolean {
        val holo = activeHolograms[id] ?: return false
        
        regionTaskScheduler.runAtLocation(location) {
            holo.teleport(location)
        }

        val oldConfig = configs[id] ?: return false
        val newConfig = oldConfig.copy(
            x = location.x,
            y = location.y,
            z = location.z,
            world = location.world.name
        )
        configs[id] = newConfig
        
        taskScheduler.runAsync {
            saveConfig(hologramsFolder.resolve("$id.conf"), newConfig)
        }
        return true
    }

    /**
     * Deletes a hologram from the world, cleaning up packet displays and interaction entities.
     */
    override fun deleteHologram(id: String): Boolean {
        refreshTasks.remove(id)?.cancel()
        val holo = activeHolograms.remove(id) ?: return false
        
        regionTaskScheduler.runAtLocation(holo.location) {
            holo.delete()
        }

        configs.remove(id)
        
        taskScheduler.runAsync {
            val file = hologramsFolder.resolve("$id.conf")
            if (file.exists()) {
                file.delete()
            }
        }
        return true
    }

    fun handleQuit(player: Player) {
        activeHolograms.values.forEach { holo ->
            holo.viewers.remove(player.uniqueId)
        }
    }

    override fun getActiveHolograms(): Map<String, Location> = activeHolograms.mapValues { it.value.location }
    fun getActiveHologramObjects(): Map<String, ModernHologram> = activeHolograms

    /**
     * Reloads all holograms from configurations.
     */
    override fun reloadHolograms(): java.util.concurrent.CompletableFuture<Void> {
        return java.util.concurrent.CompletableFuture.runAsync({
            loadAllHolograms()
            plugin.logger.info("Successfully reloaded ${activeHolograms.size} holograms from config.")
        }, { command -> taskScheduler.runAsync(command) })
    }

    private fun scheduleHologramUpdate(holo: ModernHologram, intervalTicks: Long) {
        refreshTasks.remove(holo.id)?.cancel()
        val task = taskScheduler.runAsyncTimer({
            if (activeHolograms.containsKey(holo.id)) {
                holo.refreshForViewers()
            }
        }, intervalTicks, intervalTicks)
        refreshTasks[holo.id] = task
    }

    fun shutdown() {
        playerTrackingTasks.values.forEach { it.cancel() }
        playerTrackingTasks.clear()
        refreshTasks.values.forEach { it.cancel() }
        refreshTasks.clear()
        val holograms = activeHolograms.values.toList()
        activeHolograms.clear()
        holograms.forEach { holo ->
            regionTaskScheduler.runAtLocation(holo.location) {
                holo.delete()
            }
        }
    }
}
