package com.github.berserkr2k.coreplugin.api.core.filesystem

import java.nio.file.Path

/**
 * Lazy resolver for the runtime layout under `plugins/CorePlugin/`.
 * Implementations must NOT create directories eagerly.
 */
interface FeatureFolderProvider {
    fun getRootFolder(): Path
    fun getFeatureFolder(featureId: String): Path
    fun getFeatureConfigFolder(featureId: String): Path
    fun getFeatureDataFolder(featureId: String): Path
    fun getStorageFolder(name: String): Path
    fun getLanguageFile(locale: String): Path
}
