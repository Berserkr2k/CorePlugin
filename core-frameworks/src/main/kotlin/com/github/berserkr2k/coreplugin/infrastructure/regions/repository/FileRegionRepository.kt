package com.github.berserkr2k.coreplugin.infrastructure.regions.repository

import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.infrastructure.regions.RegionConfig
import java.nio.file.Files
import java.nio.file.Path
import kotlin.streams.toList

/**
 * Adaptador de persistencia exclusivo para cargar, guardar y eliminar regiones .conf
 * de la plataforma (ej. /spawn, /market, /pvp) guardadas bajo plugins/CorePlugin/features/regions/data/.
 */
class FileRegionRepository(
    private val dataDirectory: Path,
    private val configService: ConfigService
) {

    init {
        if (!Files.exists(dataDirectory)) {
            Files.createDirectories(dataDirectory)
        }
    }

    fun loadAll(): List<RegionConfig> {
        if (!Files.exists(dataDirectory)) return emptyList()
        val result = mutableListOf<RegionConfig>()

        Files.list(dataDirectory).use { stream ->
            val files = stream.filter { it.toString().endsWith(".conf") }.toList()
            for (file in files) {
                try {
                    val config = configService.loadConfig(file.toFile(), RegionConfig::class.java, RegionConfig())
                    if (config.id.isNotEmpty()) {
                        result.add(config)
                    }
                } catch (_: Exception) {
                    // Ignorar archivos corruptos o vacíos
                }
            }
        }
        return result
    }

    fun save(regionConfig: RegionConfig) {
        val file = dataDirectory.resolve("${regionConfig.id.lowercase()}.conf").toFile()
        configService.saveConfig(file, RegionConfig::class.java, regionConfig)
    }

    fun delete(regionId: String): Boolean {
        val file = dataDirectory.resolve("${regionId.lowercase()}.conf")
        if (Files.exists(file)) {
            Files.delete(file)
            return true
        }
        return false
    }
}
