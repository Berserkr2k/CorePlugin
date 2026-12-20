package com.github.berserkr2k.coreplugin.api.core.util

import org.bukkit.NamespacedKey
import org.bukkit.Sound

/**
 * Utility for resolving Paper/Bukkit sounds safely without throwing [IllegalArgumentException]
 * on malformed or legacy sound names in configuration files.
 */
object SoundResolver {

    /**
     * Resolves a sound from [soundName] (e.g. "UI_BUTTON_CLICK", "entity.experience_orb.pickup", "BLOCK_ANVIL_USE").
     * Returns [fallback] if resolution fails.
     */
    fun resolve(soundName: String?, fallback: Sound = Sound.UI_BUTTON_CLICK): Sound {
        if (soundName == null || soundName.isBlank()) return fallback
        val trimmed = soundName.trim()

        // 1. Try exact enum match (e.g. "UI_BUTTON_CLICK")
        try {
            return Sound.valueOf(trimmed.uppercase())
        } catch (_: Exception) {
        }

        // 2. Try underscored enum match (e.g. "ui.button.click" -> "UI_BUTTON_CLICK")
        val underscored = trimmed.replace(".", "_").replace("-", "_").uppercase()
        try {
            return Sound.valueOf(underscored)
        } catch (_: Exception) {
        }

        // 3. Try NamespacedKey lookup if valid key format
        try {
            val key = if (trimmed.contains(":")) {
                NamespacedKey.fromString(trimmed.lowercase())
            } else {
                NamespacedKey.minecraft(trimmed.lowercase().replace("_", "."))
            }
            if (key != null) {
                return Sound.valueOf(key.key.replace(".", "_").uppercase())
            }
        } catch (_: Exception) {
        }

        return fallback
    }
}
