package com.github.berserkr2k.coreplugin.api.core.config

import java.io.File

interface ConfigService {
    val registry: ConfigRegistry

    /**
     * Loads and maps a module configuration under `modules/<moduleId>/<relativePath>`.
     */
    fun <T : Any> loadModuleConfig(
        moduleId: String,
        relativePath: String = "settings.conf",
        configClass: Class<T>,
        defaultInstance: T
    ): T

    /**
     * Saves a module configuration instance under `modules/<moduleId>/<relativePath>`.
     */
    fun <T : Any> saveModuleConfig(
        moduleId: String,
        relativePath: String = "settings.conf",
        configClass: Class<T>,
        instance: T
    )

    /**
     * Loads and maps an arbitrary HOCON configuration file.
     */
    fun <T : Any> loadConfig(file: File, configClass: Class<T>, defaultInstance: T): T

    /**
     * Saves a typed configuration instance to an arbitrary HOCON file.
     */
    fun <T : Any> saveConfig(file: File, configClass: Class<T>, instance: T)
}
