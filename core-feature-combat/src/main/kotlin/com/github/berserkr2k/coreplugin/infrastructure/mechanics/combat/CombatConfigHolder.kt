package com.github.berserkr2k.coreplugin.infrastructure.mechanics.combat

import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable
import java.io.File

class CombatConfigHolder(
    private val folderProvider: FeatureFolderProvider,
    private val configService: ConfigService
) : Reloadable {

    @Volatile
    private var _config = CombatConfig()

    val config: CombatConfig
        get() = _config

    private val configFile = folderProvider.getFeatureConfigFolder("combat").resolve("config.conf").toFile()

    init {
        loadConfig()
    }

    fun loadConfig() {
        _config = configService.loadConfig(configFile, CombatConfig::class.java, CombatConfig())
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
