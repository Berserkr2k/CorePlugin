package com.github.berserkr2k.coreplugin.infrastructure.chat

import com.github.berserkr2k.coreplugin.api.core.user.FeatureDataContainer
import com.github.berserkr2k.coreplugin.api.core.user.FeatureDataType

/**
 * Persisted chat preferences for a single player.
 *
 * Serialized to [core_feature_profile_data] via [ChatProfileDataSerializer].
 * Only [ModernChatModuleListener] and [PrivateMessageCommand] should call
 * [profile.get(TYPE)] / [profile.set(TYPE, ...)].
 */
data class ChatProfileData(
    var chatColor: String? = null,
    var socialSpy: Boolean = false
) : FeatureDataContainer {

    companion object {
        val TYPE = FeatureDataType<ChatProfileData>("chat")
    }
}
