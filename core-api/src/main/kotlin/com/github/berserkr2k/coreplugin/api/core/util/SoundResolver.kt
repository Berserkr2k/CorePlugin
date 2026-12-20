package com.github.berserkr2k.coreplugin.api.core.util

import io.papermc.paper.registry.RegistryAccess
import io.papermc.paper.registry.RegistryKey
import org.bukkit.NamespacedKey
import org.bukkit.Sound

/**
 * Utility for resolving Paper sounds via [RegistryKey.SOUND_EVENT] without throwing
 * on malformed or legacy sound names in configuration files.
 */
object SoundResolver {

    /**
     * Resolves a sound from [soundName] (e.g. "UI_BUTTON_CLICK", "entity.experience_orb.pickup", "minecraft:block.anvil.use").
     * Returns [fallback] if resolution fails.
     */
    fun resolve(soundName: String?, fallback: Sound = Sound.UI_BUTTON_CLICK): Sound {
        if (soundName.isNullOrBlank()) return fallback
        val trimmed = soundName.trim().lowercase()
        val registry = try {
            RegistryAccess.registryAccess().getRegistry(RegistryKey.SOUND_EVENT)
        } catch (_: Exception) {
            return fallback
        }

        // 1. Direct NamespacedKey lookup when already in key format (contains '.' or ':')
        val directKey = try {
            when {
                trimmed.contains(":") -> NamespacedKey.fromString(trimmed)
                trimmed.contains(".") -> NamespacedKey.minecraft(trimmed)
                else -> NamespacedKey.minecraft(trimmed.replace("_", ".").replace("-", "."))
            }
        } catch (_: Exception) {
            null
        }
        if (directKey != null) {
            registry.get(directKey)?.let { return it }
        }

        // 2. Legacy enum-style fallback (handles multi-word segments like ENTITY_EXPERIENCE_ORB_PICKUP)
        val normalized = trimmed.removePrefix("minecraft:").replace(".", "_").replace("-", "_")
        return registry.firstOrNull { sound ->
            registry.getKey(sound)?.key?.replace(".", "_") == normalized
        } ?: fallback
    }
}
