package com.github.berserkr2k.coreplugin.infrastructure.hologram

import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.api.core.lifecycle.LifecycleTracker
import com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable
import com.github.berserkr2k.coreplugin.api.core.placeholder.PlaceholderService
import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler
import com.github.berserkr2k.coreplugin.api.core.scheduler.Task
import com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler
import com.github.berserkr2k.coreplugin.api.framework.hologram.HologramService as APIHologramService
import com.github.berserkr2k.coreplugin.infrastructure.hologram.packet.PaperPacketSender
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.entity.Interaction
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.plugin.Plugin
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap

class HologramService(
    private val plugin: Plugin,
    private val placeholderService: PlaceholderService,
    private val folderProvider: FeatureFolderProvider,
    private val configService: ConfigService,
    private val taskScheduler: TaskScheduler,
    private val regionTaskScheduler: RegionTaskScheduler
) : APIHologramService, Reloadable {

    private val activeHolograms = ConcurrentHashMap<String, ModernHologram>()
    private val refreshTasks = ConcurrentHashMap<String, Task>()
    private val configs = ConcurrentHashMap<String, HologramConfig>()
    private val tempConfigs = ConcurrentHashMap<String, HologramConfig>()

    private val packetSender = PaperPacketSender()
    private val configStore = HologramConfigStore(folderProvider, configService, taskScheduler)
    private val proximityTracker = HologramProximityTracker(activeHolograms, regionTaskScheduler)

    init {
        loadAllHolograms()
        plugin.server.pluginManager.registerEvents(proximityTracker, plugin)
        taskScheduler.runSync {
            plugin.server.pluginManager.registerEvents(HologramListener(plugin, this), plugin)
        }
    }

    /**
     * Called from [HologramFeature.onEnable] once the feature context is live.
     */
    fun onFeatureEnabled(tracker: LifecycleTracker) {
        proximityTracker.onFeatureEnabled(tracker)
    }

    override suspend fun prepare(): Result<Unit> = runCatching {
        tempConfigs.clear()
        tempConfigs.putAll(configStore.loadAll())
    }

    override suspend fun commit() {
        shutdown()
        configs.clear()
        configs.putAll(tempConfigs)
        tempConfigs.clear()

        configs.forEach { (id, loadedConfig) ->
            spawnFromConfig(id, loadedConfig)
        }
        proximityTracker.startTrackingOnlinePlayers()
        plugin.logger.info("Successfully reloaded ${activeHolograms.size} holograms from config.")
    }

    fun loadAllHolograms() {
        shutdown()
        configs.clear()

        configStore.loadAllAsync().thenAccept { loadedMap ->
            loadedMap.forEach { (id, loadedConfig) ->
                configs[id] = loadedConfig
                spawnFromConfig(id, loadedConfig)
            }
        }.join()
    }

    private fun spawnFromConfig(id: String, loadedConfig: HologramConfig) {
        val world = Bukkit.getWorld(loadedConfig.world) ?: return
        val loc = Location(world, loadedConfig.x, loadedConfig.y, loadedConfig.z)

        regionTaskScheduler.runAtLocation(loc) {
            world.getNearbyEntities(loc, 3.0, 5.0, 3.0) { entity ->
                entity is TextDisplay || entity is Interaction
            }.forEach { it.remove() }

            val holo = ModernHologram(id, loc, plugin, placeholderService, packetSender)
            holo.lineSpacing = loadedConfig.lineSpacing
            holo.backgroundColor = loadedConfig.backgroundColor
            holo.renderDistance = loadedConfig.renderDistance
            holo.updateStrategy = loadedConfig.updateStrategy
            holo.setup(loadedConfig.lines, loadedConfig.clickCommands)
            activeHolograms[id] = holo

            if (loadedConfig.updateStrategy == UpdateStrategy.PERIODIC) {
                scheduleHologramUpdate(holo, loadedConfig.updateIntervalTicks)
            }
        }
    }

    fun startTracking(player: Player) = proximityTracker.startTracking(player)

    fun stopTracking(player: Player) = proximityTracker.stopTracking(player)

    fun handleQuit(player: Player) = proximityTracker.handleQuit(player)

    override fun createHologram(id: String, location: Location, lines: List<String>) {
        createHologram(id, location, lines, emptyMap(), null, null, UpdateStrategy.PERIODIC, 1200L, null)
    }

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
        deleteHologram(id)

        val resolvedSpacing = lineSpacing ?: 0.28
        val resolvedBg = backgroundColor ?: 1073741824
        val resolvedDistance = renderDistance ?: 48

        val holo = ModernHologram(id, location, plugin, placeholderService, packetSender)
        holo.lineSpacing = resolvedSpacing
        holo.backgroundColor = resolvedBg
        holo.renderDistance = resolvedDistance
        activeHolograms[id] = holo

        regionTaskScheduler.runAtLocation(location) {
            holo.setup(lines, clickCommands)
            showToPlayersInRange(holo, location)
            if (updateStrategy == UpdateStrategy.PERIODIC) {
                scheduleHologramUpdate(holo, updateIntervalTicks)
            }
        }

        val newConfig = HologramConfig(
            id = id,
            world = location.world.name,
            x = location.x,
            y = location.y,
            z = location.z,
            lines = lines,
            clickCommands = clickCommands,
            lineSpacing = resolvedSpacing,
            backgroundColor = resolvedBg,
            updateStrategy = updateStrategy,
            updateIntervalTicks = updateIntervalTicks,
            renderDistance = resolvedDistance
        )
        configs[id] = newConfig
        configStore.saveAsync(newConfig)
        return holo
    }

    private fun showToPlayersInRange(holo: ModernHologram, location: Location) {
        val distSq = holo.renderDistance.toDouble() * holo.renderDistance.toDouble()
        Bukkit.getOnlinePlayers().forEach { player ->
            if (player.world == location.world && player.location.distanceSquared(location) <= distSq) {
                holo.showTo(player)
            }
        }
    }

    override fun editHologram(id: String, lines: List<String>): Boolean {
        val holo = activeHolograms[id] ?: return false
        val oldConfig = configs[id] ?: return false

        regionTaskScheduler.runAtLocation(holo.location) {
            holo.updateText(lines, oldConfig.clickCommands)
        }

        val newConfig = oldConfig.copy(lines = lines)
        configs[id] = newConfig
        configStore.saveAsync(newConfig)
        return true
    }

    override fun moveHologram(id: String, location: Location): Boolean {
        val holo = activeHolograms[id] ?: return false
        val oldConfig = configs[id] ?: return false

        regionTaskScheduler.runAtLocation(location) {
            holo.teleport(location)
        }

        val newConfig = oldConfig.copy(
            x = location.x,
            y = location.y,
            z = location.z,
            world = location.world.name
        )
        configs[id] = newConfig
        configStore.saveAsync(newConfig)
        return true
    }

    override fun deleteHologram(id: String): Boolean {
        refreshTasks.remove(id)?.cancel()
        val holo = activeHolograms.remove(id) ?: return false

        regionTaskScheduler.runAtLocation(holo.location) {
            holo.delete()
        }

        configs.remove(id)
        configStore.deleteAsync(id)
        return true
    }

    override fun getActiveHolograms(): Map<String, Location> = activeHolograms.mapValues { it.value.location }

    fun getActiveHologramObjects(): Map<String, ModernHologram> = activeHolograms

    override fun reloadHolograms(): CompletableFuture<Void> =
        CompletableFuture.runAsync({
            loadAllHolograms()
            plugin.logger.info("Successfully reloaded ${activeHolograms.size} holograms from config.")
        }, { command -> taskScheduler.runAsync(command) })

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
        proximityTracker.shutdown()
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
