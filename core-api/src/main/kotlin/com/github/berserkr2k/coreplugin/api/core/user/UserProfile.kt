package com.github.berserkr2k.coreplugin.api.core.user

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Carries core identity and a typed feature-data registry for a single player session.
 *
 * Feature-specific data (balances, cooldowns, chat settings, trail selection, etc.) is
 * stored in [FeatureDataContainer] instances keyed by [FeatureDataType.featureId].
 *
 * Rules:
 * - `profile.get(TYPE)` / `profile.set(TYPE, data)` must only be called from the owning service.
 * - Business callers should go through the owning service API, not reach into the profile directly.
 * - [internalId], [uuid], and [username] are identity fields — visible to all components.
 */
class UserProfile(
    val internalId: Int,
    val uuid: UUID,
    var username: String
) {
    @Volatile
    var isDirty: Boolean = false
        private set

    // String-keyed internally (by featureId) — no reference-equality risk
    private val featureData = ConcurrentHashMap<String, FeatureDataContainer>()

    // ── Typed access API ──────────────────────────────────────────────────────

    /**
     * Returns the [FeatureDataContainer] registered for [type], or `null` if none is present.
     */
    @Suppress("UNCHECKED_CAST")
    fun <T : FeatureDataContainer> get(type: FeatureDataType<T>): T? =
        featureData[type.featureId] as? T

    /**
     * Stores [data] for [type] and marks the profile dirty.
     */
    fun <T : FeatureDataContainer> set(type: FeatureDataType<T>, data: T) {
        featureData[type.featureId] = data
        markDirty()
    }

    /**
     * Returns the existing container for [type], or stores and returns [default] if absent.
     * Does NOT mark dirty when returning the default — dirty is only set on explicit [set] calls.
     */
    @Suppress("UNCHECKED_CAST")
    fun <T : FeatureDataContainer> getOrDefault(
        type: FeatureDataType<T>,
        default: () -> T
    ): T {
        val existing = featureData[type.featureId] as? T
        if (existing != null) return existing
        val created = default()
        featureData[type.featureId] = created
        return created
    }

    // ── Dirty tracking ────────────────────────────────────────────────────────

    fun markDirty() {
        isDirty = true
    }

    fun clearDirty() {
        isDirty = false
    }

    // ── Persistence hooks (for ProfileRepository and feature loaders only) ─────

    /**
     * Stores [data] for [type] WITHOUT marking the profile dirty.
     *
     * **Only call this from [ProfileRepository] or feature-specific loaders
     * during the profile load phase.** For normal runtime mutations, use [set].
     */
    fun <T : FeatureDataContainer> initFeatureData(type: FeatureDataType<T>, data: T) {
        featureData[type.featureId] = data
    }

    /**
     * Returns a snapshot of all feature data entries for use by [ProfileRepository] during flush.
     * Keyed by [FeatureDataType.featureId].
     *
     * **Do not call outside of persistence infrastructure.**
     */
    fun allFeatureEntries(): Map<String, FeatureDataContainer> = featureData.toMap()
}
