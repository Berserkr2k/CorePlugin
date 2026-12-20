package com.github.berserkr2k.coreplugin.infrastructure.rank

import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable
import com.github.berserkr2k.coreplugin.api.core.rank.RankResolver
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

class RankResolverImpl(
    private val configService: ConfigService
) : RankResolver, Reloadable {

    private var config = RankConfig()
    private val lock = ReentrantReadWriteLock()

    init {
        load()
    }

    private fun load() {
        lock.write {
            config = try {
                configService.loadModuleConfig("core", "ranks.conf", RankConfig::class.java, RankConfig())
            } catch (_: Exception) {
                RankConfig()
            }
        }
    }

    private var tempConfig: RankConfig? = null

    override suspend fun prepare(): Result<Unit> = runCatching {
        tempConfig = configService.loadModuleConfig("core", "ranks.conf", RankConfig::class.java, RankConfig())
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

            var rankKey = config.permissionToRank[cleanPerm]
            if (rankKey == null) {
                val matchingKey = config.permissionToRank.keys
                    .filter { cleanPerm.startsWith(it.lowercase()) }
                    .maxByOrNull { it.length }
                if (matchingKey != null) {
                    rankKey = config.permissionToRank[matchingKey]
                }
            }

            if (rankKey == null) return null
            return config.rankDisplayNames[rankKey] ?: rankKey
        }
    }
}
