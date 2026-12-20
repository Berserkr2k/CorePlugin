package com.github.berserkr2k.coreplugin.infrastructure.filesystem

import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import java.nio.file.Path

/**
 * Pure lazy path resolver for `plugins/CorePlugin/`.
 * Never creates directories eagerly; files and parent directories are created on write.
 */
class RuntimeFolderBootstrapper(
    private val dataFolder: Path
) : FeatureFolderProvider {

    override fun getRootFolder(): Path = dataFolder

    override fun getFeatureFolder(featureId: String): Path =
        dataFolder.resolve("modules").resolve(featureId.lowercase())

    override fun getFeatureConfigFolder(featureId: String): Path =
        getFeatureFolder(featureId)

    override fun getFeatureDataFolder(featureId: String): Path =
        getFeatureFolder(featureId).resolve("items")

    override fun getStorageFolder(name: String): Path =
        dataFolder.resolve("storage").resolve(name)

    override fun getLanguageFile(locale: String): Path =
        dataFolder.resolve("lang").resolve("${locale.lowercase()}.conf")
}
