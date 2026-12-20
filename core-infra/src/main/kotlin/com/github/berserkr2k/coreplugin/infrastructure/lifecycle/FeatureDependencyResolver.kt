package com.github.berserkr2k.coreplugin.infrastructure.lifecycle

import com.github.berserkr2k.coreplugin.api.core.lifecycle.Feature
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureState
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureStatus

internal object FeatureDependencyResolver {

    fun resolveStartupOrder(featuresList: Collection<Feature>): List<Feature> {
        val result = mutableListOf<Feature>()
        val visited = mutableMapOf<String, Boolean>()
        val featuresMap = featuresList.associateBy { it.id.lowercase() }

        fun visit(feature: Feature) {
            val featureIdLower = feature.id.lowercase()
            val state = visited[featureIdLower]
            if (state == true) {
                throw IllegalStateException("Circular dependency detected involving feature: ${feature.id}")
            }
            if (state != null) return

            visited[featureIdLower] = true
            for (depId in feature.dependencies) {
                if (depId.equals("database", ignoreCase = true)) continue
                val depFeature = featuresMap[depId.lowercase()]
                    ?: throw IllegalStateException("Missing dependency: '$depId' required by '${feature.id}'")
                visit(depFeature)
            }
            visited[featureIdLower] = false
            result.add(feature)
        }

        for (feature in featuresList) {
            visit(feature)
        }
        return result
    }

    fun findMissingDependency(
        feature: Feature,
        features: Map<String, Feature>,
        statuses: Map<String, FeatureStatus>,
        hasDatabase: Boolean
    ): String? {
        for (depId in feature.dependencies) {
            if (depId.equals("database", ignoreCase = true)) {
                if (!hasDatabase) return "Database service not active"
                continue
            }
            val depFeature = features[depId.lowercase()]
                ?: return "Dependency '$depId' not registered"
            if (statuses[depFeature.id.lowercase()]?.state != FeatureState.ENABLED) {
                return "Dependency '$depId' is not ENABLED"
            }
        }
        return null
    }
}
