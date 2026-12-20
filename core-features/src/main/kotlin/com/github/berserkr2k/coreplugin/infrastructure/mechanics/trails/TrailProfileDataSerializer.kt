package com.github.berserkr2k.coreplugin.infrastructure.mechanics.trails

import com.github.berserkr2k.coreplugin.api.core.user.FeatureDataSerializer

/**
 * Serializes [TrailProfileData] to/from a JSON blob stored in [core_feature_profile_data].
 *
 * Version history:
 *  - v1 (current): `{ "activeTrailId": "1_dust_trail" }` or `{ "activeTrailId": null }`
 */
class TrailProfileDataSerializer : FeatureDataSerializer<TrailProfileData> {

    override val featureId = TrailProfileData.TYPE.featureId  // "projectile-trails"
    override val version   = 1

    override fun serialize(data: TrailProfileData): String {
        val escaped = data.activeTrailId?.replace("\"", "\\\"")
        return if (escaped != null) "{\"activeTrailId\":\"$escaped\"}" else "{\"activeTrailId\":null}"
    }

    override fun deserialize(storedVersion: Int, serialized: String): TrailProfileData {
        return when (storedVersion) {
            1 -> {
                val raw = serialized
                    .substringAfter("\"activeTrailId\":")
                    .trim()
                val trailId = if (raw.startsWith("null")) null
                              else raw.trim('"', '}', ' ', '\n')
                TrailProfileData(activeTrailId = trailId.takeIf { !it.isNullOrBlank() })
            }
            else -> default()
        }
    }

    override fun default() = TrailProfileData()
}
