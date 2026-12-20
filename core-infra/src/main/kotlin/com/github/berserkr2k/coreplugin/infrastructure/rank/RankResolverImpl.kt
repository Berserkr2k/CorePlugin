package com.github.berserkr2k.coreplugin.infrastructure.rank

import com.github.berserkr2k.coreplugin.api.core.rank.RankResolver
import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable
import java.io.File
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

class RankResolverImpl(
    private val folderProvider: FeatureFolderProvider,
    private val configService: ConfigService
) : RankResolver, Reloadable {

    private val file: File = folderProvider.getFeatureConfigFolder("core").resolve("ranks.conf").toFile()
    private var config = RankConfig()
    private val lock = ReentrantReadWriteLock()

    init {
        load()
    }

    private fun load() {
        lock.write {
            try {
                config = configService.loadConfig(file, RankConfig::class.java, RankConfig())
            } catch (e: Exception) {
                // If it fails to load, fallback to default RankConfig
                config = RankConfig()
            }
        }
    }

    private var tempConfig: RankConfig? = null

    override suspend fun prepare(): Result<Unit> {
        return kotlin.runCatching {
            tempConfig = configService.loadConfig(file, RankConfig::class.java, RankConfig())
        }
    }

    override suspend fun commit() {
        val tConf = tempConfig ?: return
        lock.write {
            config = tConf
        }
        tempConfig = null
    }

    override fun getRequiredRank(permission: String): String? {
        lock.read {
            val cleanPerm = permission.trim().lowercase()
            
            // 1. Exact match search
            var rankKey = config.permissionToRank[cleanPerm]
            
            // 2. Prefix match search if not found
            if (rankKey == null) {
                val matchingKey = config.permissionToRank.keys
                    .filter { cleanPerm.startsWith(it.lowercase()) }
                    .maxByOrNull { it.length } // Match the most specific (longest) prefix
                
                if (matchingKey != null) {
                    rankKey = config.permissionToRank[matchingKey]
                }
            }
            
            if (rankKey == null) return null
            
            // 3. Resolve formatted display name or fallback to raw name
            return config.rankDisplayNames[rankKey] ?: rankKey
        }
    }
}
