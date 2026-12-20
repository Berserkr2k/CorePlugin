package com.github.berserkr2k.coreplugin.infrastructure.mechanics.trails

import com.github.berserkr2k.coreplugin.api.core.user.FeatureDataContainer
import com.github.berserkr2k.coreplugin.api.core.user.FeatureDataType

/**
 * Persisted trail selection data for a single player.
 *
 * Serialized to [core_feature_profile_data] via [TrailProfileDataSerializer].
 * Only [ProjectileTrailManager] should call [profile.get(TYPE)] / [profile.set(TYPE, ...)].
 */
data class TrailProfileData(
    var activeTrailId: String? = null
) : FeatureDataContainer {

    companion object {
        val TYPE = FeatureDataType<TrailProfileData>("projectile-trails")
    }
}
