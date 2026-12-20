package com.github.berserkr2k.coreplugin.infrastructure.config

import com.github.berserkr2k.coreplugin.api.core.message.MessageKey
import com.github.berserkr2k.coreplugin.infrastructure.filesystem.RuntimeFolderBootstrapper
import com.github.berserkr2k.coreplugin.infrastructure.message.FeatureMessageRegistry
import org.bukkit.plugin.Plugin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.spongepowered.configurate.objectmapping.ConfigSerializable
import java.nio.file.Files
import java.nio.file.Path
import java.util.logging.Logger

class RuntimeConfigLayoutTest {

    @ConfigSerializable
    data class SampleSettings(val enabled: Boolean = true, val limit: Int = 5)

    private data class TestKey(override val feature: String, override val path: String) : MessageKey

    private fun mockPlugin(): Plugin {
        val plugin = mock(Plugin::class.java)
        `when`(plugin.logger).thenReturn(Logger.getLogger("RuntimeConfigLayoutTest"))
        return plugin
    }

    @Test
    fun `bootstrapper is strictly lazy and creates zero directories`(@TempDir tempDir: Path) {
        val provider = RuntimeFolderBootstrapper(tempDir)
        assertEquals(tempDir.resolve("modules/chat"), provider.getFeatureConfigFolder("chat"))
        assertEquals(tempDir.resolve("modules/chat/items"), provider.getFeatureDataFolder("chat"))
        assertEquals(tempDir.resolve("storage/regions"), provider.getStorageFolder("regions"))
        assertEquals(tempDir.resolve("lang/es.conf"), provider.getLanguageFile("es"))
        assertTrue(Files.list(tempDir).use { it.count() == 0L })
    }

    @Test
    fun `config service creates module settings lazily and registers descriptor`(@TempDir tempDir: Path) {
        val service = ConfigServiceImpl(tempDir, mockPlugin())
        val loaded = service.loadModuleConfig("chat", "settings.conf", SampleSettings::class.java, SampleSettings())

        val expectedFile = tempDir.resolve("modules/chat/settings.conf")
        assertTrue(Files.exists(expectedFile))
        assertTrue(loaded.enabled)
        assertEquals(5, loaded.limit)

        val entries = service.registry.getByModule("chat")
        assertEquals(1, entries.size)
        assertEquals("modules/chat/settings.conf", entries.first().relativePath)
    }

    @Test
    fun `global config round-trips nested database and feature toggles`(@TempDir tempDir: Path) {
        val service = ConfigServiceImpl(tempDir, mockPlugin())
        val globalFile = tempDir.resolve("config.conf").toFile()
        val loaded = service.loadConfig(globalFile, CoreGlobalConfig::class.java, CoreGlobalConfig())

        assertTrue(Files.exists(globalFile.toPath()))
        assertEquals("es", loaded.language)
        assertEquals("sqlite", loaded.database.driver)
        assertEquals(true, loaded.features["regions"])
        assertEquals(true, loaded.features["shop"])
    }

    @Test
    fun `message registry merges features into single locale file non-destructively`(@TempDir tempDir: Path) {
        val provider = RuntimeFolderBootstrapper(tempDir)
        val registry = FeatureMessageRegistry(provider, "en")

        registry.registerFeature("chat", mapOf("prefix" to "<gray>[Chat]", "muted" to "You are muted"))
        registry.registerFeature("spawn", mapOf("teleported" to "Welcome home"))

        val langFile = tempDir.resolve("lang/en.conf")
        assertTrue(Files.exists(langFile))
        assertFalse(Files.exists(tempDir.resolve("lang/chat")))

        val updatedContent = Files.readString(langFile).replace("You are muted", "Custom muted")
        Files.writeString(langFile, updatedContent)

        registry.registerFeature("chat", mapOf("prefix" to "<gray>[Chat]", "muted" to "You are muted", "slow" to "Slow down"))

        assertEquals("Custom muted", registry.getRawTemplate(TestKey("chat", "muted")))
        assertEquals("Slow down", registry.getRawTemplate(TestKey("chat", "slow")))
        assertEquals("Welcome home", registry.getRawTemplate(TestKey("spawn", "teleported")))
    }
}
