package com.github.berserkr2k.coreplugin.infrastructure.leaderboard

import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.placeholder.PlaceholderService
import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler
import com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler
import com.github.berserkr2k.coreplugin.api.core.user.ProfileRegistry
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.Plugin
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor

data class ActivePodium(val uuid: UUID, val location: Location)

class LeaderboardService(
    val plugin: Plugin,
    private val taskScheduler: TaskScheduler,
    private val leaderboardRepository: LeaderboardRepository,
    private val regionTaskScheduler: RegionTaskScheduler,
    itemBuilderFactory: ItemBuilderFactory,
    folderProvider: FeatureFolderProvider,
    messageService: MessageService,
    private val profileRegistry: ProfileRegistry,
    private val placeholderBridge: PlaceholderService,
    configService: ConfigService
) : Listener, com.github.berserkr2k.coreplugin.api.feature.leaderboard.LeaderboardService, Reloadable {

    private val asyncExecutor = Executor { command -> taskScheduler.runAsync(command) }
    private val configStore = LeaderboardConfigStore(folderProvider.getFeatureDataFolder("leaderboard").toFile(), configService, plugin.logger)
    private val renderer = LeaderboardPodiumRenderer(plugin, itemBuilderFactory, messageService)

    val leaderboards = ConcurrentHashMap<String, CustomLeaderboardConfig>()
    val activePodiums = ConcurrentHashMap<String, ActivePodium>()
    private val tempLeaderboards = ConcurrentHashMap<String, CustomLeaderboardConfig>()

    init {
        configStore.ensureDefaults()
        loadAllLeaderboards()
        taskScheduler.runAsync { spawnAllPersistedLeaderboards() }
        taskScheduler.runAsyncTimer({
            Bukkit.getOnlinePlayers().forEach(::updatePlayerStats)
            refreshAllLeaderboards()
        }, 100L, 1200L)
        Bukkit.getPluginManager().registerEvents(this, plugin)
    }

    override suspend fun prepare(): Result<Unit> = runCatching {
        tempLeaderboards.clear()
        tempLeaderboards.putAll(configStore.loadAll())
    }

    override suspend fun commit() {
        leaderboards.clear()
        leaderboards.putAll(tempLeaderboards)
        tempLeaderboards.clear()
        reloadLeaderboards().join()
    }

    fun loadAllLeaderboards() {
        leaderboards.clear()
        leaderboards.putAll(configStore.loadAll())
    }

    fun spawnAllPersistedLeaderboards() {
        leaderboards.forEach { (id, config) ->
            config.podiums.forEach { (rankStr, persisted) ->
                val world = Bukkit.getWorld(persisted.world) ?: return@forEach
                val loc = Location(world, persisted.x, persisted.y, persisted.z, persisted.yaw, persisted.pitch)
                spawnOrFindLeaderboard(loc, id, rankStr.toIntOrNull() ?: 1)
            }
        }
    }

    override fun spawnOrFindLeaderboard(location: Location, leaderboardId: String, rank: Int) {
        val config = leaderboards[leaderboardId.lowercase()] ?: CustomLeaderboardConfig(id = leaderboardId)
        regionTaskScheduler.runAtLocation(location) {
            val stand = renderer.spawnOrFindStand(location, leaderboardId, rank, config)
            activePodiums["${leaderboardId}_$rank"] = ActivePodium(stand.uniqueId, location.clone())
        }
    }

    override fun registerLeaderboard(id: String, rank: Int, loc: Location): CompletableFuture<Void> {
        val leaderboardId = id.lowercase()
        return CompletableFuture.runAsync({
            val current = leaderboards[leaderboardId] ?: CustomLeaderboardConfig(id = leaderboardId)
            val updated = current.copy(
                podiums = current.podiums + (rank.toString() to PersistedPodium(loc.world.name, loc.x, loc.y, loc.z, loc.yaw, loc.pitch))
            )
            leaderboards[leaderboardId] = updated
            configStore.save(leaderboardId, updated)
            spawnOrFindLeaderboard(loc, leaderboardId, rank)
        }, asyncExecutor)
    }

    override fun unregisterLeaderboard(id: String, rank: Int): CompletableFuture<Boolean> {
        val leaderboardId = id.lowercase()
        val activePodium = activePodiums.remove("${leaderboardId}_$rank")
        return CompletableFuture.supplyAsync({
            val current = leaderboards[leaderboardId] ?: return@supplyAsync false
            val updatedPodiums = current.podiums.toMutableMap()
            if (updatedPodiums.remove(rank.toString()) == null) return@supplyAsync false
            val updated = current.copy(podiums = updatedPodiums)
            leaderboards[leaderboardId] = updated
            configStore.save(leaderboardId, updated)
            activePodium?.let { regionTaskScheduler.runAtLocation(it.location) { renderer.removeStandAndDisplays(it, leaderboardId, rank) } }
            true
        }, asyncExecutor)
    }

    override fun updatePlayerStats(player: Player) {
        leaderboards.forEach { (id, config) ->
            if (config.placeholder.isNotEmpty()) {
                val score = placeholderBridge.parsePlaceholder(player, config.placeholder).replace(",", "").toDoubleOrNull() ?: 0.0
                saveScore(player.uniqueId, player.name, id, score)
            }
        }
    }

    private fun saveScore(uuid: UUID, username: String, leaderboardId: String, score: Double) {
        val userIdFuture = profileRegistry.getProfile(uuid)?.let { CompletableFuture.completedFuture(it.internalId) }
            ?: leaderboardRepository.findOrCreateUserId(uuid, username)
        userIdFuture.thenCompose { leaderboardRepository.upsertScore(it, leaderboardId, score) }
            .exceptionally { e -> plugin.logger.severe("Error al guardar puntuación en la base de datos: ${e.message}"); null }
    }

    fun getTop10(leaderboardId: String): CompletableFuture<List<Map.Entry<String, Double>>> =
        leaderboardRepository.findTopEntries(leaderboardId, 10).exceptionally { e ->
            plugin.logger.severe("Error al consultar el top 10 en la base de datos: ${e.message}")
            emptyList()
        }

    override fun refreshAllLeaderboards() {
        leaderboards.keys.forEach { id -> getTop10(id).thenAccept { refreshLeaderboard(id, it) } }
    }

    fun refreshLeaderboard(leaderboardId: String, topData: List<Map.Entry<String, Double>>): CompletableFuture<Void> {
        val config = leaderboards[leaderboardId.lowercase()] ?: CustomLeaderboardConfig(id = leaderboardId)
        val futures = activePodiums.entries
            .filter { it.key.startsWith("${leaderboardId}_") }
            .mapNotNull { (key, activePodium) ->
                val rank = key.substringAfter("${leaderboardId}_").toIntOrNull() ?: return@mapNotNull null
                val entry = topData.getOrNull(rank - 1)
                CompletableFuture.runAsync({
                    val profile = entry?.key?.let { name -> runCatching { Bukkit.createProfile(name).apply { complete() } }.getOrNull() }
                    regionTaskScheduler.runAtLocation(activePodium.location) {
                        renderer.updatePodiumVisuals(activePodium, leaderboardId, rank, config, entry, profile)
                    }
                }, asyncExecutor)
            }
        return CompletableFuture.allOf(*futures.toTypedArray())
    }

    @EventHandler
    fun onPlayerJoin(event: PlayerJoinEvent) = updatePlayerStats(event.player)

    @EventHandler
    fun onPlayerQuit(event: PlayerQuitEvent) = updatePlayerStats(event.player)

    override fun reloadLeaderboards(): CompletableFuture<Void> = CompletableFuture.runAsync({
        val configuredKeys = leaderboards.flatMapTo(mutableSetOf()) { (id, cfg) ->
            cfg.podiums.keys.map { "${id}_${it.toIntOrNull() ?: 1}" }
        }
        val futures = mutableListOf<CompletableFuture<Void>>()
        activePodiums.keys.filter { it !in configuredKeys }.forEach { key ->
            activePodiums.remove(key)?.let { active ->
                val id = key.substringBefore("_")
                val rank = key.substringAfter("_").toIntOrNull() ?: 1
                futures.add(runRegionalAsync(active.location) { renderer.removeStandAndDisplays(active, id, rank, 0.8, 3.5) })
            }
        }
        leaderboards.forEach { (id, cfg) ->
            cfg.podiums.forEach { (rankStr, persisted) ->
                val world = Bukkit.getWorld(persisted.world) ?: return@forEach
                val newLoc = Location(world, persisted.x, persisted.y, persisted.z, persisted.yaw, persisted.pitch)
                val rank = rankStr.toIntOrNull() ?: 1
                futures.add(syncPodiumAtLocation(id, rank, newLoc, activePodiums["${id}_$rank"]))
            }
        }
        CompletableFuture.allOf(*futures.toTypedArray()).thenRun(::refreshAllLeaderboards).join()
    }, asyncExecutor)

    private fun syncPodiumAtLocation(id: String, rank: Int, newLoc: Location, active: ActivePodium?): CompletableFuture<Void> =
        CompletableFuture.runAsync({
            val moved = active != null && (active.location.world.name != newLoc.world.name || active.location.distanceSquared(newLoc) > 0.01)
            if (active != null && moved) {
                runRegionalAsync(active.location) {
                    (Bukkit.getEntity(active.uuid) as? ArmorStand)?.teleport(newLoc)
                    renderer.removeDisplaysAround(active.location, id, rank)
                }.join()
            }
            val cfg = leaderboards[id.lowercase()] ?: CustomLeaderboardConfig(id = id)
            runRegionalAsync(newLoc) {
                val stand = renderer.spawnOrFindStand(newLoc, id, rank, cfg)
                activePodiums["${id}_$rank"] = ActivePodium(stand.uniqueId, newLoc.clone())
            }.join()
        }, asyncExecutor)

    private fun runRegionalAsync(location: Location, action: () -> Unit): CompletableFuture<Void> {
        val done = CompletableFuture<Void>()
        regionTaskScheduler.runAtLocation(location) { action(); done.complete(null) }
        return done
    }

    fun shutdown() {
        activePodiums.clear()
    }
}
