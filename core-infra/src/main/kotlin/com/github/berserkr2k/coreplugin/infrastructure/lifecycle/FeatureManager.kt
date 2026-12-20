package com.github.berserkr2k.coreplugin.infrastructure.lifecycle

import com.github.berserkr2k.coreplugin.api.core.lifecycle.Feature
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureContext
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureState
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureStatus
import com.github.berserkr2k.coreplugin.api.core.validation.ValidationRegistry
import com.github.berserkr2k.coreplugin.api.di.InternalService
import com.github.berserkr2k.coreplugin.infrastructure.di.ScopedServiceRegistry
import com.github.berserkr2k.coreplugin.infrastructure.validation.ValidationEngine

@InternalService
class FeatureManager(
    private val context: FeatureContext,
    private val featureToggles: Map<String, Boolean> = emptyMap()
) {
    private val features = mutableMapOf<String, Feature>()
    private val enabledFeatures = mutableListOf<Feature>()
    private val statuses = mutableMapOf<String, FeatureStatus>()
    private val activeContexts = mutableMapOf<String, FeatureContext>()

    fun register(feature: Feature) {
        val key = feature.id.lowercase()
        features[key] = feature
        statuses[key] = FeatureStatus(feature.id, FeatureState.DISCOVERED)
    }

    fun getEnabledFeaturesInOrder(): List<Feature> = enabledFeatures.toList()

    fun getFeatureStatus(featureId: String): FeatureStatus? = statuses[featureId.lowercase()]

    fun getFeatureStatuses(): Map<String, FeatureStatus> = statuses.toMap()

    fun enableAll() {
        registerAllDependencies()
        val enabledInConfig = features.values.filter(::isFeatureEnabled)
        val fatalErrors = mutableListOf<String>()

        try {
            val sortedFeatures = resolveEnabledFeatures(enabledInConfig)
            registerServicesPhase(sortedFeatures)
            registerValidatorsPhase(sortedFeatures)
            sortedFeatures.forEach(::enableSingleFeature)
            reportBoot(emptyList())
        } catch (t: Throwable) {
            fatalErrors.add(t.message ?: t.javaClass.simpleName)
            reportBoot(fatalErrors)
            throw t
        }
    }

    fun disableAll() {
        for (feature in enabledFeatures.reversed()) {
            runCatching {
                val scopedContext = activeContexts.remove(feature.id.lowercase())
                    ?: createScopedContext(feature.id)
                FeatureTeardownHelper.teardown(feature, scopedContext, context.platform.logger)
                statuses[feature.id.lowercase()] = FeatureStatus(feature.id, FeatureState.DISABLED)
            }
        }
        enabledFeatures.clear()
        activeContexts.clear()
    }

    private fun isFeatureEnabled(feature: Feature): Boolean =
        featureToggles[feature.id.lowercase()] ?: featureToggles[feature.id] ?: true

    private fun registerAllDependencies() {
        for (feature in features.values) {
            DependencyVerifier.registerFeatureDependencies(
                feature.id,
                feature.descriptor.dependencies,
                feature.descriptor.optionalDependencies
            )
            if (!isFeatureEnabled(feature)) {
                statuses[feature.id.lowercase()] = FeatureStatus(feature.id, FeatureState.DISABLED)
            }
        }
    }

    private fun resolveEnabledFeatures(enabledInConfig: List<Feature>): List<Feature> {
        enabledInConfig.forEach {
            statuses[it.id.lowercase()] = FeatureStatus(it.id, FeatureState.RESOLVING_DEPENDENCIES)
        }
        return try {
            FeatureDependencyResolver.resolveStartupOrder(enabledInConfig)
        } catch (e: Exception) {
            val errMsg = e.message ?: "Dependency resolution failed"
            context.platform.logger.severe("❌ Error al resolver dependencias de módulos: $errMsg")
            enabledInConfig.forEach { feature ->
                if (statuses[feature.id.lowercase()]?.state == FeatureState.RESOLVING_DEPENDENCIES) {
                    statuses[feature.id.lowercase()] = FeatureStatus(feature.id, FeatureState.FAILED, error = e)
                }
            }
            throw e
        }
    }

    private fun registerServicesPhase(sortedFeatures: List<Feature>) {
        for (feature in sortedFeatures) {
            val key = feature.id.lowercase()
            statuses[key] = FeatureStatus(feature.id, FeatureState.REGISTERING_SERVICES)
            val scopedRegistry = ScopedServiceRegistry(feature.id, context.registry)
            try {
                feature.registerServices(scopedRegistry)
                val expectedProvides = feature.descriptor.provides.toSet()
                val actualProvides = DependencyVerifier.getProvidedServices(feature.id)
                if (expectedProvides != actualProvides) {
                    throw IllegalStateException(
                        "Feature '${feature.id}' registered services $actualProvides, " +
                            "but its descriptor declared $expectedProvides"
                    )
                }
            } catch (t: Throwable) {
                statuses[key] = FeatureStatus(feature.id, FeatureState.FAILED, error = t)
                context.platform.logger.severe("❌ Error crítico en registro de servicios del módulo [${feature.id}]: ${t.message}")
                throw t
            }
        }
    }

    private fun registerValidatorsPhase(sortedFeatures: List<Feature>) {
        val validationRegistry = context.registry.getOptional(ValidationRegistry::class.java) ?: return
        sortedFeatures.forEach { it.registerValidators(validationRegistry) }
    }

    private fun enableSingleFeature(feature: Feature) {
        val key = feature.id.lowercase()
        val missingReason = FeatureDependencyResolver.findMissingDependency(
            feature = feature,
            features = features,
            statuses = statuses,
            hasDatabase = context.databaseService != null
        )
        if (missingReason != null) {
            val error = IllegalStateException("Unsatisfied dependency: $missingReason")
            statuses[key] = FeatureStatus(feature.id, FeatureState.FAILED, error = error)
            context.platform.logger.warning("⚠️ Módulo [${feature.id}] DESACTIVADO: $missingReason.")
            throw IllegalStateException("Unsatisfied dependency for feature '${feature.id}': $missingReason")
        }

        val start = System.currentTimeMillis()
        try {
            statuses[key] = FeatureStatus(feature.id, FeatureState.LOADING_CONFIG)
            statuses[key] = FeatureStatus(feature.id, FeatureState.VALIDATING)

            val scopedContext = createScopedContext(feature.id)
            feature.onLoad(scopedContext)
            feature.onEnable(scopedContext)

            activeContexts[key] = scopedContext
            enabledFeatures.add(feature)
            statuses[key] = FeatureStatus(feature.id, FeatureState.ENABLED, startupTimeMs = System.currentTimeMillis() - start)
            context.platform.logger.info("⚡ Módulo [${feature.id}] cargado exitosamente.")
        } catch (t: Throwable) {
            statuses[key] = FeatureStatus(feature.id, FeatureState.FAILED, startupTimeMs = System.currentTimeMillis() - start, error = t)
            context.platform.logger.severe("❌ Error crítico al inicializar el módulo [${feature.id}]: ${t.message}")
            t.printStackTrace()
            throw t
        }
    }

    private fun createScopedContext(featureId: String): FeatureContext = FeatureContext(
        platform = context.platform,
        registry = ScopedServiceRegistry(featureId, context.registry),
        taskScheduler = context.taskScheduler,
        regionTaskScheduler = context.regionTaskScheduler,
        messageService = context.messageService,
        configService = context.configService,
        databaseService = context.databaseService,
        _plugin = context._plugin
    )

    private fun reportBoot(fatalErrors: List<String>) {
        val validationEngine = context.registry.getOptional(ValidationRegistry::class.java) as? ValidationEngine
        BootReporter.generateAndReport(
            dataFolder = context.platform.dataFolder,
            features = features.values,
            statuses = statuses,
            validationEngine = validationEngine,
            fatalErrors = fatalErrors
        )
    }
}
