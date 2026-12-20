package com.github.berserkr2k.coreplugin.infrastructure.ui

import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler
import com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler
import com.github.berserkr2k.coreplugin.api.core.scheduler.Task
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.common.LegacyPlaceholderBridge
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class TablistService(
    private val plugin: Plugin,
    private val papiBridge: LegacyPlaceholderBridge,
    private val taskScheduler: TaskScheduler,
    private val regionTaskScheduler: RegionTaskScheduler,
    private val folderProvider: FeatureFolderProvider,
    private val configService: com.github.berserkr2k.coreplugin.api.core.config.ConfigService
) : com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable, org.bukkit.event.Listener {
    private var tablistConfig = TablistConfig()
    private val playerTasks = ConcurrentHashMap<UUID, Task>()

    init {
        this.tablistConfig = loadConfig()
        plugin.server.pluginManager.registerEvents(this, plugin)
        // Schedule for already online players (e.g. if plugin is reloaded)
        Bukkit.getOnlinePlayers().forEach { player ->
            startPlayerTablist(player)
        }
    }

    private fun loadConfig(): TablistConfig {
        val file = folderProvider.getFeatureConfigFolder("tablist").resolve("config.conf").toFile()
        return configService.loadConfig(file, TablistConfig::class.java, TablistConfig())
    }

    private var tempTablistConfig: TablistConfig? = null

    override suspend fun prepare(): Result<Unit> {
        return kotlin.runCatching {
            tempTablistConfig = loadConfig()
        }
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
        
        // Initial setup synchronously in regional context
        updatePlayerNameAndPriority(player)
        updatePlayerHeaderFooter(player)

        var counter = 0
        val task = regionTaskScheduler.runTimerAtEntity(player, Runnable {
            // Update header and footer (dynamic placeholders)
            updatePlayerHeaderFooter(player)

            // Update tablist name and order every 10 runs (e.g. 10 * 20 ticks = 200 ticks / 10 seconds)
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
        val coloredName = com.github.berserkr2k.coreplugin.common.ColorUtility.parse("$color${player.name}")
        player.playerListName(coloredName)
    }

    private fun updatePlayerHeaderFooter(player: Player) {
        val header = papiBridge.parseLegacyStringSecurely(player, tablistConfig.tablistHeader)
        val footer = papiBridge.parseLegacyStringSecurely(player, tablistConfig.tablistFooter)
        player.sendPlayerListHeaderAndFooter(header, footer)
    }

    @org.bukkit.event.EventHandler
    fun onPlayerJoin(event: org.bukkit.event.player.PlayerJoinEvent) {
        startPlayerTablist(event.player)
    }

    @org.bukkit.event.EventHandler
    fun onPlayerQuit(event: org.bukkit.event.player.PlayerQuitEvent) {
        stopPlayerTablist(event.player.uniqueId)
    }

    @org.bukkit.event.EventHandler
    fun onPlayerChangedWorld(event: org.bukkit.event.player.PlayerChangedWorldEvent) {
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
        // Recorrido dinámico por permisos inyectados desde la configuración (Zero Hardcoding)
        return tablistConfig.tablistPriorities.asSequence()
           .filter { player.hasPermission(it.permission) }
           .minByOrNull { it.priority }
    }
}
