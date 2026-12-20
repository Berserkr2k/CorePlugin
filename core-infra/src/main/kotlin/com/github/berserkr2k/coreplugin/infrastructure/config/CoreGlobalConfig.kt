package com.github.berserkr2k.coreplugin.infrastructure.config

import com.github.berserkr2k.coreplugin.infrastructure.database.DatabaseConfig
import org.spongepowered.configurate.objectmapping.ConfigSerializable

@ConfigSerializable
data class CoreGlobalConfig(
    val language: String = "es",
    val database: DatabaseConfig = DatabaseConfig(),
    val features: Map<String, Boolean> = defaultFeatures()
) {
    companion object {
        fun defaultFeatures(): Map<String, Boolean> = linkedMapOf(
            "regions" to true,
            "tablist" to true,
            "anvil" to true,
            "chairs" to true,
            "spawn" to true,
            "warps" to true,
            "kits" to true,
            "chat" to true,
            "economy" to true,
            "projectile-trails" to true,
            "holograms" to true,
            "scoreboard" to true,
            "utility-commands" to true,
            "leaderboard" to true,
            "shop" to true,
            "combat" to true
        )
    }
}
