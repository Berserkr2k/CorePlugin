package com.github.berserkr2k.coreplugin.infrastructure.chat

import com.github.berserkr2k.coreplugin.api.core.user.FeatureDataSerializer

/**
 * Serializes [ChatProfileData] to/from a JSON blob stored in [core_feature_profile_data].
 *
 * Version history:
 *  - v1 (current): `{ "chatColor": "<gold>", "socialSpy": false }`
 */
class ChatProfileDataSerializer : FeatureDataSerializer<ChatProfileData> {

    override val featureId = ChatProfileData.TYPE.featureId  // "chat"
    override val version   = 1

    override fun serialize(data: ChatProfileData): String {
        val colorVal = if (data.chatColor != null)
            "\"${data.chatColor!!.replace("\"", "\\\"")}\""
        else "null"
        return "{\"chatColor\":$colorVal,\"socialSpy\":${data.socialSpy}}"
    }

    override fun deserialize(storedVersion: Int, serialized: String): ChatProfileData {
        return when (storedVersion) {
            1 -> {
                val chatColor = run {
                    val after = serialized.substringAfter("\"chatColor\":").trim()
                    if (after.startsWith("null")) null
                    else after.substringAfter("\"").substringBefore("\"").takeIf { it.isNotEmpty() }
                }
                val socialSpy = serialized.contains("\"socialSpy\":true")
                ChatProfileData(chatColor = chatColor, socialSpy = socialSpy)
            }
            else -> default()
        }
    }

    override fun default() = ChatProfileData()
}
