package com.github.berserkr2k.coreplugin.infrastructure.mechanics.combat

import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable
import java.io.File

/**
 * Loads and caches the death-message configuration from disk.
 *
 * Named "Provider" (not "Repository") because it reads from a config file,
 * not from a database. No SQL or persistence logic lives here.
 */
class DeathMessageProvider(
    private val folderProvider: FeatureFolderProvider,
    private val configService: ConfigService
) : Reloadable {

    @Volatile
    private var _deathConfig = DeathMessageConfig()

    val deathConfig: DeathMessageConfig
        get() = _deathConfig

    private val configFile = folderProvider.getFeatureConfigFolder("combat").resolve("death-messages.conf").toFile()

    init {
        loadConfig()
    }

    fun loadConfig() {
        _deathConfig = configService.loadConfig(configFile, DeathMessageConfig::class.java, DeathMessageConfig())
    }

    override suspend fun prepare(): Result<Unit> {
        return kotlin.runCatching {
            loadConfig()
        }
    }

    override suspend fun commit() {
        // Safe commit directly loaded
    }
}
