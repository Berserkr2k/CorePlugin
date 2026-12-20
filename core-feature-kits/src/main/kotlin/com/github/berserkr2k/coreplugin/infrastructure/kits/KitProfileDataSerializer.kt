package com.github.berserkr2k.coreplugin.infrastructure.kits

import com.github.berserkr2k.coreplugin.api.core.user.FeatureDataSerializer
import java.util.concurrent.ConcurrentHashMap

/**
 * Serializes [KitProfileData] to/from a JSON blob stored in [core_feature_profile_data].
 *
 * Version history:
 *  - v1 (current): `{ "cooldowns": { "starter": 1720000000000 } }`
 */
class KitProfileDataSerializer : FeatureDataSerializer<KitProfileData> {

    override val featureId = KitProfileData.TYPE.featureId  // "kits"
    override val version   = 1

    override fun serialize(data: KitProfileData): String {
        val sb = StringBuilder("{\"cooldowns\":{")
        val entries = data.cooldowns.entries.toList()
        entries.forEachIndexed { idx, (k, v) ->
            sb.append("\"${k.replace("\"", "\\\"")}\": $v")
            if (idx < entries.size - 1) sb.append(',')
        }
        sb.append("}}")
        return sb.toString()
    }

    override fun deserialize(storedVersion: Int, serialized: String): KitProfileData {
        return when (storedVersion) {
            1 -> {
                val map = ConcurrentHashMap<String, Long>()
                // Simple hand-rolled parse to avoid pulling in a JSON library dependency
                val inner = serialized
                    .substringAfter("\"cooldowns\":{")
                    .substringBefore("}")
                    .trim()
                if (inner.isNotEmpty()) {
                    inner.split(",").forEach { pair ->
                        val (rawKey, rawVal) = pair.split(":").map { it.trim().trim('"') }
                        rawVal.toLongOrNull()?.let { map[rawKey] = it }
                    }
                }
                KitProfileData(map)
            }
            else -> default()
        }
    }

    override fun default() = KitProfileData()
}
