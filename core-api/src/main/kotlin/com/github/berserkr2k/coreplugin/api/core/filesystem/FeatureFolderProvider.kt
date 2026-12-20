package com.github.berserkr2k.coreplugin.api.core.filesystem

import java.nio.file.Path

interface FeatureFolderProvider {
    /**
     * Crea la estructura de carpetas de una feature físicamente. Debe llamarse una sola vez en inicialización.
     */
    fun initializeFeatureFolders(featureId: String)

    /**
     * Devuelve la ruta (Path) del directorio de datos de una feature específica.
     * Si el directorio no existe, se crea automáticamente.
     */
    fun getFeatureFolder(featureId: String): Path

    /**
     * Devuelve la ruta (Path) del subdirectorio de configuración de una feature específica.
     */
    fun getFeatureConfigFolder(featureId: String): Path

    /**
     * Devuelve la ruta (Path) del subdirectorio de datos (contenido generado) de una feature específica.
     */
    fun getFeatureDataFolder(featureId: String): Path

    /**
     * Devuelve la ruta (Path) del directorio de idiomas (i18n) para una feature o plugin externo.
     * Ejemplo: plugins/CorePlugin/lang/<featureId>/
     */
    fun getLanguageFolder(featureId: String): Path
}
