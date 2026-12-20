package com.github.berserkr2k.coreplugin.infrastructure.rank

import org.spongepowered.configurate.objectmapping.ConfigSerializable

@ConfigSerializable
data class RankConfig(
    val permissionToRank: Map<String, String> = mapOf(
        "core.trail.use.slime_drip" to "Iron",
        "core.trail.use.fire" to "Iron",
        "core.trail.use.frost" to "Iron",
        "core.trail.use.arcane" to "Gold",
        "core.trail.use.thunder" to "Gold",
        "core.trail.use.void" to "Diamond"
    ),
    val rankDisplayNames: Map<String, String> = mapOf(
        "Iron" to "<gray><obf>|</obf>Iron<obf>|</obf></gray>",
        "Gold" to "<yellow><obf>|</obf>Gold<obf>|</obf></yellow>",
        "Diamond" to "<aqua><obf>|</obf>Diamond<obf>|</obf></aqua>",
        "Staff" to "<red><bold>STAFF</bold></red>"
    )
)
