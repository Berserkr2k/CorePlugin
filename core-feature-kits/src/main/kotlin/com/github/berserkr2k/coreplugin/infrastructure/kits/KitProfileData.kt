package com.github.berserkr2k.coreplugin.infrastructure.kits

import com.github.berserkr2k.coreplugin.api.core.user.FeatureDataContainer
import com.github.berserkr2k.coreplugin.api.core.user.FeatureDataType
import java.util.concurrent.ConcurrentHashMap

/**
 * Persisted kit cooldown data for a single player.
 *
 * Serialized to [core_feature_profile_data] via [KitProfileDataSerializer].
 * Only [KitService] should call [profile.get(TYPE)] / [profile.set(TYPE, ...)].
 */
data class KitProfileData(
    val cooldowns: ConcurrentHashMap<String, Long> = ConcurrentHashMap()
) : FeatureDataContainer {

    companion object {
        val TYPE = FeatureDataType<KitProfileData>("kits")
    }

    fun getCooldown(kitId: String): Long =
        cooldowns[kitId.lowercase()] ?: 0L

    fun setCooldown(kitId: String, timestamp: Long) {
        cooldowns[kitId.lowercase()] = timestamp
    }
}
