package com.github.berserkr2k.coreplugin.api.core.user

/**
 * A typed registry key that identifies a specific [FeatureDataContainer] type.
 *
 * Uses `data class` semantics so that two instances with the same [featureId]
 * are considered equal — safe to use as a `Map` key without reference-equality risks.
 *
 * Each feature declares a singleton companion TYPE:
 * ```kotlin
 * companion object {
 *     val TYPE = FeatureDataType<KitProfileData>("kits")
 * }
 * ```
 *
 * @param featureId A stable, unique identifier for this feature's profile slot.
 *                  Must match the value used in [FeatureDataSerializer.featureId].
 */
data class FeatureDataType<T : FeatureDataContainer>(val featureId: String)
