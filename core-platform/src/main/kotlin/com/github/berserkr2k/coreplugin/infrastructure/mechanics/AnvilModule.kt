package com.github.berserkr2k.coreplugin.infrastructure.mechanics

import org.spongepowered.configurate.hocon.HoconConfigurationLoader
import org.spongepowered.configurate.objectmapping.ObjectMapper
import org.spongepowered.configurate.util.NamingSchemes
import org.bukkit.Bukkit
import org.bukkit.plugin.Plugin

import com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider

class AnvilModule(
    private val plugin: Plugin,
    private val taskScheduler: TaskScheduler,
    private val folderProvider: FeatureFolderProvider,
    private val configService: com.github.berserkr2k.coreplugin.api.core.config.ConfigService
) : com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable {
    lateinit var config: AnvilConfig
        private set
    private var listener: AnvilListener? = null

    init {
        this.config = loadConfig()
        taskScheduler.runSync {
            val anvilListener = AnvilListener(config)
            plugin.server.pluginManager.registerEvents(anvilListener, plugin)
            listener = anvilListener
        }
    }

    private fun loadConfig(): AnvilConfig {
        val file = folderProvider.getFeatureConfigFolder("anvil").resolve("config.conf").toFile()
        return configService.loadConfig(file, AnvilConfig::class.java, AnvilConfig())
    }

    private var tempAnvilConfig: AnvilConfig? = null

    override suspend fun prepare(): Result<Unit> {
        return kotlin.runCatching {
            tempAnvilConfig = loadConfig()
        }
    }

    override suspend fun commit() {
        val tConf = tempAnvilConfig ?: return
        this.config = tConf
        listener?.config = tConf
        tempAnvilConfig = null
    }
}
