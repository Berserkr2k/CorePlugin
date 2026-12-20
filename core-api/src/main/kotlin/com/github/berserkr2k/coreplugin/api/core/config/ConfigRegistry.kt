package com.github.berserkr2k.coreplugin.api.core.config

/**
 * Metadata entry for a runtime configuration file registered in [ConfigRegistry].
 */
data class ConfigDescriptor(
    val id: String,
    val moduleId: String,
    val relativePath: String,
    val configClass: Class<*>
)

/**
 * Runtime source of truth for all configuration files loaded or saved by CorePlugin.
 */
interface ConfigRegistry {
    fun register(descriptor: ConfigDescriptor)
    fun getAll(): Collection<ConfigDescriptor>
    fun getByModule(moduleId: String): List<ConfigDescriptor>
}
