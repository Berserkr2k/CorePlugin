package com.github.berserkr2k.coreplugin.infrastructure.mechanics.combat

import com.github.berserkr2k.coreplugin.api.core.message.MessageKey

enum class CombatMessages(override val path: String) : MessageKey {
    HEALTH_BAR_PLAYER("health-bar.player"),
    HEALTH_BAR_ENTITY("health-bar.entity"),
    LETHAL_PLAYER("lethal.player"),
    LETHAL_ENTITY("lethal.entity");

    override val feature: String = "combat"

    companion object {
        val defaults = mapOf(
            "health-bar.player" to "<gray>⚔ <yellow><target></yellow>: <red><hearts> ❤</red></gray>",
            "health-bar.entity" to "<gray>🏹 <yellow><target></yellow>: <red><current>/<max> ❤</red></gray>",
            "lethal.player" to "<gray>☠ <red><bold><target></bold> eliminado</red></gray>",
            "lethal.entity" to "<gray>☠ <red><target> eliminado</red></gray>"
        )
    }
}
