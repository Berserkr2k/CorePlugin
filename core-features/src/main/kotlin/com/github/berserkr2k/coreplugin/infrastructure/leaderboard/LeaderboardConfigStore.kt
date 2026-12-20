package com.github.berserkr2k.coreplugin.infrastructure.leaderboard

import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import java.io.File
import java.util.logging.Logger

internal class LeaderboardConfigStore(
    private val folder: File,
    private val configService: ConfigService,
    private val logger: Logger
) {

    fun ensureDefaults() {
        val creditsFile = folder.resolve("credits.conf")
        if (!creditsFile.exists()) {
            configService.loadConfig(
                creditsFile,
                CustomLeaderboardConfig::class.java,
                CustomLeaderboardConfig(
                    id = "credits",
                    placeholder = "%coreplugin_balance_credits%",
                    displayName = "<gold><bold>TOP CRÉDITOS</bold></gold>"
                )
            )
        }

        val killsFile = folder.resolve("kills.conf")
        if (!killsFile.exists()) {
            configService.loadConfig(
                killsFile,
                CustomLeaderboardConfig::class.java,
                CustomLeaderboardConfig(
                    id = "kills",
                    placeholder = "%statistic_player_kills%",
                    displayName = "<red><bold>TOP KILLS</bold></gold>"
                )
            )
        }
    }

    fun loadAll(): Map<String, CustomLeaderboardConfig> {
        val files = folder.listFiles { _, name -> name.endsWith(".conf") } ?: return emptyMap()
        val loaded = LinkedHashMap<String, CustomLeaderboardConfig>()
        for (file in files) {
            val id = file.nameWithoutExtension.lowercase()
            try {
                loaded[id] = configService.loadConfig(file, CustomLeaderboardConfig::class.java, CustomLeaderboardConfig(id = id))
            } catch (e: Exception) {
                logger.severe("Error al cargar la clasificación desde ${file.name}: ${e.message}")
            }
        }
        return loaded
    }

    fun save(id: String, config: CustomLeaderboardConfig) {
        try {
            configService.saveConfig(folder.resolve("${id.lowercase()}.conf"), CustomLeaderboardConfig::class.java, config)
        } catch (e: Exception) {
            logger.severe("Fallo al guardar clasificación $id: ${e.message}")
        }
    }
}
