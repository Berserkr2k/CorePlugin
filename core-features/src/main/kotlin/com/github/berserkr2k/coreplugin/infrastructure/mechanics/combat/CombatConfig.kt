package com.github.berserkr2k.coreplugin.infrastructure.mechanics.combat

import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.spongepowered.configurate.objectmapping.meta.Setting

@ConfigSerializable
class CombatConfig {
    @Setting("cooldown-duration-ms")
    val cooldownDurationMs: Long = 250L

    @Setting("debug")
    val debug: Boolean = false

    @Setting("combat-tag-duration-ms")
    val combatTagDurationMs: Long = 30000L

    @Setting("disable-death-messages")
    val disableDeathMessages: Boolean = true

    @Setting("disable-join-messages")
    val disableJoinMessages: Boolean = true

    @Setting("disable-quit-messages")
    val disableQuitMessages: Boolean = true
}
