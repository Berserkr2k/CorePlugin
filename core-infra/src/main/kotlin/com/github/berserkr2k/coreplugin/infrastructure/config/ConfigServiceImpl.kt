package com.github.berserkr2k.coreplugin.infrastructure.config

import com.github.berserkr2k.coreplugin.api.core.config.ConfigDescriptor
import com.github.berserkr2k.coreplugin.api.core.config.ConfigRegistry
import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.core.validation.ValidationRegistry
import com.github.berserkr2k.coreplugin.infrastructure.validation.ValidationEngine
import org.bukkit.plugin.Plugin
import java.io.File
import java.nio.file.Path

class ConfigServiceImpl(
    private val basePath: Path,
    private val plugin: Plugin,
    private val validationRegistry: ValidationRegistry? = null
) : ConfigService {

    override val registry: ConfigRegistry = ConfigRegistryImpl()

    override fun <T : Any> loadModuleConfig(
        moduleId: String,
        relativePath: String,
        configClass: Class<T>,
        defaultInstance: T
    ): T {
        val normalizedModule = moduleId.lowercase()
        val file = basePath.resolve("modules").resolve(normalizedModule).resolve(relativePath).toFile()
        val loaded = loadConfigInternal(file, configClass, defaultInstance)
        registerDescriptor(file, normalizedModule, configClass)
        return loaded
    }

    override fun <T : Any> saveModuleConfig(
        moduleId: String,
        relativePath: String,
        configClass: Class<T>,
        instance: T
    ) {
        val normalizedModule = moduleId.lowercase()
        val file = basePath.resolve("modules").resolve(normalizedModule).resolve(relativePath).toFile()
        saveConfigInternal(file, configClass, instance)
        registerDescriptor(file, normalizedModule, configClass)
    }

    override fun <T : Any> loadConfig(file: File, configClass: Class<T>, defaultInstance: T): T {
        val loaded = loadConfigInternal(file, configClass, defaultInstance)
        registerDescriptor(file, inferModuleId(file), configClass)
        return loaded
    }

    override fun <T : Any> saveConfig(file: File, configClass: Class<T>, instance: T) {
        saveConfigInternal(file, configClass, instance)
        registerDescriptor(file, inferModuleId(file), configClass)
    }

    private fun <T : Any> loadConfigInternal(file: File, configClass: Class<T>, defaultInstance: T): T {
        file.parentFile?.mkdirs()
        val loader = HoconLoaderFactory.create(file)
        val root = loader.load()
        val mapper = HoconLoaderFactory.mapperFactory.get(configClass)
        val instance = if (root.empty()) {
            mapper.save(defaultInstance, root)
            loader.save(root)
            defaultInstance
        } else {
            mapper.load(root) ?: defaultInstance
        }

        validateSchemaVersion(file, configClass, defaultInstance, instance)
        validateWithEngine(file, instance)
        return instance
    }

    private fun <T : Any> saveConfigInternal(file: File, configClass: Class<T>, instance: T) {
        file.parentFile?.mkdirs()
        if (!file.exists()) {
            file.createNewFile()
        }
        val loader = HoconLoaderFactory.create(file)
        val root = loader.createNode()
        val mapper = HoconLoaderFactory.mapperFactory.get(configClass)
        mapper.save(instance, root)
        loader.save(root)
    }

    private fun <T : Any> validateSchemaVersion(
        file: File,
        configClass: Class<T>,
        defaultInstance: T,
        instance: T
    ) {
        val field = runCatching { configClass.getDeclaredField("schemaVersion").apply { isAccessible = true } }.getOrNull()
            ?: return
        val expected = field.get(defaultInstance) as? Int ?: 1
        val loaded = field.get(instance) as? Int ?: 0
        if (loaded != expected) {
            throw IllegalStateException(
                "Configuration file '${file.name}' schema version '$loaded' does not match expected version '$expected'!"
            )
        }
    }

    private fun validateWithEngine(file: File, instance: Any) {
        val engine = validationRegistry as? ValidationEngine ?: return
        val errors = engine.validate(instance)
        if (errors.isEmpty()) return

        val warnings = errors.filter { it.startsWith("[WARNING]") || it.startsWith("[WARN]") }
        val fatals = errors.filterNot { it.startsWith("[WARNING]") || it.startsWith("[WARN]") }

        warnings.forEach { warn ->
            plugin.logger.warning("Configuration warning in ${file.name}: $warn")
            engine.recordWarning(file.name, warn)
        }
        if (fatals.isNotEmpty()) {
            throw IllegalStateException("Configuration validation failed for ${file.name}:\n" + fatals.joinToString("\n"))
        }
    }

    private fun registerDescriptor(file: File, moduleId: String, configClass: Class<*>) {
        val relPath = relativeToBase(file)
        registry.register(ConfigDescriptor(id = relPath, moduleId = moduleId, relativePath = relPath, configClass = configClass))
    }

    private fun relativeToBase(file: File): String {
        val base = basePath.toAbsolutePath().normalize()
        val target = file.toPath().toAbsolutePath().normalize()
        return if (target.startsWith(base)) {
            base.relativize(target).toString().replace('\\', '/')
        } else {
            file.name
        }
    }

    private fun inferModuleId(file: File): String {
        val parts = relativeToBase(file).split('/')
        return if (parts.size >= 2 && (parts[0] == "modules" || parts[0] == "storage")) parts[1] else "core"
    }
}
