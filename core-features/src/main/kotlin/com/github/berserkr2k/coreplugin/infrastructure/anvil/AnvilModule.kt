package com.github.berserkr2k.coreplugin.infrastructure.anvil

import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable
import com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler
import org.bukkit.plugin.Plugin

class AnvilModule(
    private val plugin: Plugin,
    taskScheduler: TaskScheduler,
    private val folderProvider: FeatureFolderProvider,
    private val configService: ConfigService
) : Reloadable {
    var config: AnvilConfig = loadConfig()
        private set
    private var listener: AnvilListener? = null

    init {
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

    override suspend fun prepare(): Result<Unit> = runCatching {
        tempAnvilConfig = loadConfig()
    }

    override suspend fun commit() {
        val tConf = tempAnvilConfig ?: return
        this.config = tConf
        listener?.config = tConf
        tempAnvilConfig = null
    }
}
