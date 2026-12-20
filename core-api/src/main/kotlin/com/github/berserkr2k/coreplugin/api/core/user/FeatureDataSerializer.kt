package com.github.berserkr2k.coreplugin.api.core.user

/**
 * Versioned serializer contract for a [FeatureDataContainer] type.
 *
 * Each feature implements this interface and registers it with [ProfileRegistry]
 * during `Feature.registerServices()`. The [ProfileRepository] dispatches load
 * and flush operations to registered serializers.
 *
 * **Versioning**: When a data schema changes, increment [version] and add a
 * migration branch in [deserialize] for the old version number:
 * ```kotlin
 * override fun deserialize(storedVersion: Int, serialized: String): T = when (storedVersion) {
 *     1    -> migratev1(serialized)
 *     2    -> deserializeV2(serialized)
 *     else -> default()
 * }
 * ```
 *
 * **Economy exception**: Economy does not use the generic blob table.
 * Its loader reads/writes [core_economies] directly; [serialize] and [deserialize]
 * are not called by ProfileRepository for that type.
 */
interface FeatureDataSerializer<T : FeatureDataContainer> {
    /** Must match [FeatureDataType.featureId] for this type. */
    val featureId: String

    /** Schema version of the current [serialize] output. */
    val version: Int

    /**
     * Serializes [data] to a string blob (e.g. JSON).
     * Must produce output compatible with [deserialize] at the same [version].
     */
    fun serialize(data: T): String

    /**
     * Deserializes a stored blob.
     *
     * @param storedVersion the version that was in effect when the blob was written.
     * @param serialized    the raw blob string.
     */
    fun deserialize(storedVersion: Int, serialized: String): T

    /** Returns a zero-state instance used when no stored data exists for a player. */
    fun default(): T
}
