package com.github.berserkr2k.coreplugin.infrastructure.tablist

import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable
import com.github.berserkr2k.coreplugin.api.core.placeholder.PlaceholderService
import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler
import com.github.berserkr2k.coreplugin.api.core.scheduler.Task
import com.github.berserkr2k.coreplugin.api.text.ColorUtility
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class TablistService(
    private val placeholderService: PlaceholderService,
    private val regionTaskScheduler: RegionTaskScheduler,
    private val folderProvider: FeatureFolderProvider,
    private val configService: ConfigService
) : Reloadable, Listener {
    private var tablistConfig = TablistConfig()
    private val playerTasks = ConcurrentHashMap<UUID, Task>()

    init {
        this.tablistConfig = loadConfig()
        Bukkit.getOnlinePlayers().forEach { player ->
            startPlayerTablist(player)
        }
    }

    private fun loadConfig(): TablistConfig {
        val file = folderProvider.getFeatureConfigFolder("tablist").resolve("config.conf").toFile()
        return configService.loadConfig(file, TablistConfig::class.java, TablistConfig())
    }

    private var tempTablistConfig: TablistConfig? = null

    override suspend fun prepare(): Result<Unit> = runCatching {
        tempTablistConfig = loadConfig()
    }

    override suspend fun commit() {
        val tConf = tempTablistConfig ?: return
        this.tablistConfig = tConf
        tempTablistConfig = null

        stopAllTasks()
        Bukkit.getOnlinePlayers().forEach { player ->
            startPlayerTablist(player)
        }
    }

    private fun startPlayerTablist(player: Player) {
        stopPlayerTablist(player.uniqueId)
        updatePlayerNameAndPriority(player)
        updatePlayerHeaderFooter(player)

        var counter = 0
        val task = regionTaskScheduler.runTimerAtEntity(player, Runnable {
            updatePlayerHeaderFooter(player)
            counter++
            if (counter >= 10) {
                counter = 0
                updatePlayerNameAndPriority(player)
            }
        }, tablistConfig.updateIntervalTicks, tablistConfig.updateIntervalTicks)

        playerTasks[player.uniqueId] = task
    }

    private fun updatePlayerNameAndPriority(player: Player) {
        val group = resolvePlayerPriorityGroup(player)
        val priority = group?.priority ?: 100
        player.playerListOrder = priority

        val color = group?.color ?: "<white>"
        player.playerListName(ColorUtility.parse("$color${player.name}"))
    }

    private fun updatePlayerHeaderFooter(player: Player) {
        val header = placeholderService.parseLegacyStringSecurely(player, tablistConfig.tablistHeader)
        val footer = placeholderService.parseLegacyStringSecurely(player, tablistConfig.tablistFooter)
        player.sendPlayerListHeaderAndFooter(header, footer)
    }

    @EventHandler
    fun onPlayerJoin(event: PlayerJoinEvent) {
        startPlayerTablist(event.player)
    }

    @EventHandler
    fun onPlayerQuit(event: PlayerQuitEvent) {
        stopPlayerTablist(event.player.uniqueId)
    }

    @EventHandler
    fun onPlayerChangedWorld(event: PlayerChangedWorldEvent) {
        updatePlayerNameAndPriority(event.player)
    }

    private fun stopPlayerTablist(uuid: UUID) {
        playerTasks.remove(uuid)?.cancel()
    }

    private fun stopAllTasks() {
        playerTasks.values.forEach { it.cancel() }
        playerTasks.clear()
    }

    fun shutdown() {
        stopAllTasks()
    }

    private fun resolvePlayerPriorityGroup(player: Player): TablistConfig.TablistPriorityGroup? {
        return tablistConfig.tablistPriorities.asSequence()
            .filter { player.hasPermission(it.permission) }
            .minByOrNull { it.priority }
    }
}
