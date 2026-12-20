package com.github.berserkr2k.coreplugin.infrastructure.lifecycle

import com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable
import com.github.berserkr2k.coreplugin.api.di.ServiceRegistry
import java.util.concurrent.ConcurrentHashMap
import java.util.logging.Logger
import kotlin.system.measureTimeMillis

class ReloadCoordinator(
    private val registry: ServiceRegistry,
    private val logger: Logger
) : com.github.berserkr2k.coreplugin.api.core.lifecycle.ReloadCoordinator {
    private val reloadables = ConcurrentHashMap<String, Reloadable>()

    var featureManager: FeatureManager? = null

    /**
     * Registra una feature recargable en el coordinador.
     */
    override fun register(featureId: String, reloadable: Reloadable) {
        reloadables[featureId.lowercase()] = reloadable
    }

    /**
     * Recarga una feature específica de forma asíncrona.
     */
    override suspend fun reloadFeature(featureId: String): Long {
        val fid = featureId.lowercase()
        val reloadable = reloadables[fid] ?: throw IllegalArgumentException("La feature '$featureId' no está registrada o no es recargable.")
        
        var duration: Long = 0
        try {
            val prepareResult = reloadable.prepare()
            if (prepareResult.isFailure) {
                val error = prepareResult.exceptionOrNull() ?: Exception("Prepare phase failed for feature: $featureId")
                throw error
            }
            duration = measureTimeMillis {
                reloadable.commit()
            }
        } catch (e: Exception) {
            logger.severe("❌ Error crítico durante la recarga de '$featureId': ${e.message}")
            throw e
        }
        return duration
    }

    /**
     * Recarga todas las features registradas respetando el orden de dependencias.
     */
    override suspend fun reloadAll(): Map<String, Long> {
        val metrics = mutableMapOf<String, Long>()
        
        // 1. Obtener el orden de dependencias de la base de datos de características activas
        val sortedFeatures = featureManager?.getEnabledFeaturesInOrder() ?: emptyList()
        val sortedFeatureIds = sortedFeatures.map { it.id.lowercase() }
        
        // 2. Identificar recargables a nivel de sistema/framework que no son features tradicionales (ej. core, regions)
        val systemReloadables = reloadables.keys.filter { it !in sortedFeatureIds }
        
        // Unir todo en el orden de ejecución para el prepare
        val allOrder = systemReloadables + sortedFeatureIds.filter { reloadables.containsKey(it) }

        // --- PHASE 1: PREPARE ---
        for (featureId in allOrder) {
            val reloadable = reloadables[featureId] ?: continue
            try {
                val result = reloadable.prepare()
                if (result.isFailure) {
                    val err = result.exceptionOrNull() ?: Exception("Prepare phase failed")
                    logger.severe("❌ Falló la preparación del módulo '$featureId': ${err.message}")
                    throw err
                }
            } catch (e: Exception) {
                logger.severe("❌ Transacción de recarga abortada por fallo en '$featureId'. Ningún cambio fue aplicado.")
                throw e
            }
        }

        // --- PHASE 2: COMMIT (Best Effort, Must Not Fail Silently) ---
        for (featureId in allOrder) {
            val reloadable = reloadables[featureId] ?: continue
            try {
                val duration = measureTimeMillis {
                    reloadable.commit()
                }
                metrics[featureId] = duration
            } catch (e: Exception) {
                logger.severe("❌ ERROR CRÍTICO: Falló el commit del módulo '$featureId': ${e.message}")
                e.printStackTrace()
                // Continuar con los demás módulos (best effort) para no dejar el resto a medias
            }
        }

        return metrics
    }
}
