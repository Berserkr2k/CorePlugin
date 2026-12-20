package com.github.berserkr2k.coreplugin.infrastructure.hologram

import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler
import java.io.File
import java.util.concurrent.CompletableFuture

internal class HologramConfigStore(
    folderProvider: FeatureFolderProvider,
    private val configService: ConfigService,
    private val taskScheduler: TaskScheduler
) {

    private val hologramsFolder: File = folderProvider.getFeatureDataFolder("holograms").toFile()

    fun loadAll(): Map<String, HologramConfig> {
        val loaded = LinkedHashMap<String, HologramConfig>()
        val files = hologramsFolder.listFiles { _, name -> name.endsWith(".conf") } ?: return loaded
        for (file in files) {
            val id = file.nameWithoutExtension.lowercase()
            loaded[id] = configService.loadConfig(file, HologramConfig::class.java, HologramConfig(id = id))
        }
        return loaded
    }

    fun loadAllAsync(): CompletableFuture<Map<String, HologramConfig>> {
        val files = hologramsFolder.listFiles { _, name -> name.endsWith(".conf") } ?: emptyArray()
        val loaded = java.util.concurrent.ConcurrentHashMap<String, HologramConfig>()
        val futures = files.map { file ->
            val id = file.nameWithoutExtension.lowercase()
            CompletableFuture.supplyAsync({
                configService.loadConfig(file, HologramConfig::class.java, HologramConfig(id = id))
            }, { command -> taskScheduler.runAsync(command) }).thenAccept { config ->
                loaded[id] = config
            }
        }
        return CompletableFuture.allOf(*futures.toTypedArray()).thenApply { loaded }
    }

    fun saveAsync(config: HologramConfig) {
        taskScheduler.runAsync {
            configService.saveConfig(hologramsFolder.resolve("${config.id}.conf"), HologramConfig::class.java, config)
        }
    }

    fun deleteAsync(id: String) {
        taskScheduler.runAsync {
            val file = hologramsFolder.resolve("$id.conf")
            if (file.exists()) {
                file.delete()
            }
        }
    }
}
