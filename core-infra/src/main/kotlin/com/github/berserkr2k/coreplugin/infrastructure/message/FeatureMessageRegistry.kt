package com.github.berserkr2k.coreplugin.infrastructure.message

import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.api.core.message.MessageKey
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.message.PlaceholderContext
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import org.spongepowered.configurate.ConfigurationNode
import org.spongepowered.configurate.hocon.HoconConfigurationLoader
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap

class FeatureMessageRegistry(
    private val folderProvider: FeatureFolderProvider,
    private val locale: String = "es"
) : MessageService {

    private val featureMessages = ConcurrentHashMap<String, Map<String, String>>()
    private val registeredDefaults = ConcurrentHashMap<String, Map<String, String>>()
    private val componentCache = ConcurrentHashMap<String, Component>()
    private val miniMessage = MiniMessage.miniMessage()

    private val fileLock = Any()

    fun getRegisteredFeatures(): Set<String> = featureMessages.keys

    fun getMessageCount(feature: String): Int = featureMessages[feature.lowercase()]?.size ?: 0

    fun getCachedComponentsCount(): Int = componentCache.size

    fun getActiveLocale(): String = locale

    /**
     * Registers a feature's messages inside the unified `lang/<locale>.conf` file,
     * non-destructively merging only missing keys.
     */
    override fun registerFeature(featureId: String, defaultMessages: Map<String, String>) {
        val normalizedId = featureId.lowercase()
        val effectiveDefaults = if (defaultMessages.isNotEmpty()) {
            registeredDefaults[normalizedId] = defaultMessages
            defaultMessages
        } else {
            registeredDefaults[normalizedId].orEmpty()
        }

        val file = folderProvider.getLanguageFile(locale)
        synchronized(fileLock) {
            mergeAndLoad(normalizedId, file, effectiveDefaults)
        }
    }

    private fun mergeAndLoad(featureId: String, file: Path, defaults: Map<String, String>) {
        val loader = HoconConfigurationLoader.builder().path(file).build()
        val existed = Files.exists(file)
        val root = if (existed) loader.load() else loader.createNode()
        val section = root.node(featureId)

        var modified = !existed
        for ((key, value) in defaults) {
            val targetNode = resolveNestedNode(section, key)
            if (targetNode.virtual()) {
                targetNode.raw(value)
                modified = true
            }
        }

        if (modified && (defaults.isNotEmpty() || !existed)) {
            file.parent?.let { Files.createDirectories(it) }
            loader.save(root)
        }

        val flatMap = ConcurrentHashMap<String, String>()
        flattenNode(section, "", flatMap)
        featureMessages[featureId] = flatMap
        componentCache.keys.removeIf { it.startsWith("$featureId:") }
    }

    override fun send(audience: Audience, key: MessageKey, placeholders: PlaceholderContext) {
        val template = getRawTemplate(key)
        if (template.isEmpty()) return

        val component = if (placeholders.resolver == TagResolver.empty()) {
            val cacheKey = "${key.feature.lowercase()}:${key.path.lowercase()}"
            componentCache.computeIfAbsent(cacheKey) { miniMessage.deserialize(template) }
        } else {
            miniMessage.deserialize(template, placeholders.resolver)
        }

        audience.sendMessage(component)
    }

    override fun sendRaw(audience: Audience, message: String) {
        if (message.isEmpty()) return
        audience.sendMessage(miniMessage.deserialize(message))
    }

    override fun getRawTemplate(key: MessageKey): String {
        val featureMap = featureMessages[key.feature.lowercase()] ?: return ""
        return featureMap[key.path] ?: ""
    }

    private fun flattenNode(node: ConfigurationNode, path: String, targetMap: MutableMap<String, String>) {
        if (node.isMap) {
            for ((k, v) in node.childrenMap()) {
                val childKey = k.toString()
                val childPath = if (path.isEmpty()) childKey else "$path.$childKey"
                flattenNode(v, childPath, targetMap)
            }
        } else {
            node.string?.let { targetMap[path] = it }
        }
    }

    private fun resolveNestedNode(root: ConfigurationNode, path: String): ConfigurationNode {
        var current = root
        for (part in path.split(".")) {
            current = current.node(part)
        }
        return current
    }
}
