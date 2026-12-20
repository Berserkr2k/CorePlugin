package com.github.berserkr2k.coreplugin.infrastructure.config

import com.github.berserkr2k.coreplugin.api.core.config.ConfigDescriptor
import com.github.berserkr2k.coreplugin.api.core.config.ConfigRegistry
import java.util.concurrent.ConcurrentHashMap

class ConfigRegistryImpl : ConfigRegistry {
    private val entries = ConcurrentHashMap<String, ConfigDescriptor>()

    override fun register(descriptor: ConfigDescriptor) {
        entries[descriptor.id.lowercase()] = descriptor
    }

    override fun getAll(): Collection<ConfigDescriptor> =
        entries.values.sortedBy { it.relativePath }

    override fun getByModule(moduleId: String): List<ConfigDescriptor> {
        val target = moduleId.lowercase()
        return entries.values.filter { it.moduleId.equals(target, ignoreCase = true) }.sortedBy { it.relativePath }
    }
}
