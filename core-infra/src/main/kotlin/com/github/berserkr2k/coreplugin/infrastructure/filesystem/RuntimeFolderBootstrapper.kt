package com.github.berserkr2k.coreplugin.infrastructure.filesystem

import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import org.spongepowered.configurate.hocon.HoconConfigurationLoader
import org.spongepowered.configurate.CommentedConfigurationNode
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap
import java.util.logging.Logger

class RuntimeFolderBootstrapper(
    private val dataFolder: Path,
    private val logger: Logger
) : FeatureFolderProvider {

    private val folderCache = ConcurrentHashMap<String, Path>()

    init {
        bootstrap()
    }

    override fun initializeFeatureFolders(featureId: String) {
        val folder = dataFolder.resolve("features").resolve(featureId.lowercase())
        Files.createDirectories(folder.resolve("config"))
        Files.createDirectories(folder.resolve("data"))
    }

    override fun getFeatureFolder(featureId: String): Path {
        return folderCache.computeIfAbsent(featureId.lowercase()) { id ->
            dataFolder.resolve("features").resolve(id)
        }
    }

    override fun getFeatureConfigFolder(featureId: String): Path {
        return getFeatureFolder(featureId).resolve("config")
    }

    override fun getFeatureDataFolder(featureId: String): Path {
        return getFeatureFolder(featureId).resolve("data")
    }

    override fun getLanguageFolder(featureId: String): Path {
        val folder = dataFolder.resolve("lang").resolve(featureId.lowercase())
        if (Files.notExists(folder)) {
            Files.createDirectories(folder)
        }
        return folder
    }

    private fun bootstrap() {
        try {
            // 1. Crear directorios runtime oficiales
            val folders = listOf(
                "config",
                "lang",
                "features",
                "data",
                "data/database",
                "data/cache",
                "data/backups",
                "logs"
            )

            for (f in folders) {
                val path = dataFolder.resolve(f)
                if (Files.notExists(path)) {
                    Files.createDirectories(path)
                }
            }
        } catch (e: Exception) {
            logger.severe("Error al inicializar la estructura de carpetas: ${e.message}")
            e.printStackTrace()
        }
    }
}
