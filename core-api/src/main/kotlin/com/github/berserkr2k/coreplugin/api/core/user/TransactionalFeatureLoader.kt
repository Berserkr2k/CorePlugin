package com.github.berserkr2k.coreplugin.api.core.user

import java.sql.Connection

/**
 * Extension of [FeatureDataSerializer] for feature data that bypasses the generic
 * blob table and reads/writes its own SQL tables directly within a transaction.
 *
 * **When to implement this interface:**
 * Use this when a feature's data must remain queryable from SQL (e.g. for
 * leaderboards, audit logs, or cross-feature joins). The canonical example is
 * Economy, whose balances live in [core_economies] rather than [core_feature_profile_data].
 *
 * **Contract:**
 * - [loadInTransaction] is called inside the profile-load transaction; it must populate
 *   the profile via [UserProfile.initFeatureData] (no dirty marking).
 * - [flushInTransaction] is called inside the profile-flush transaction; it must write
 *   the profile's in-memory state back to its SQL table(s).
 * - [serialize] and [deserialize] from [FeatureDataSerializer] are NOT called by
 *   [ProfileRepository] for implementors of this interface — they may throw
 *   [UnsupportedOperationException].
 */
interface TransactionalFeatureLoader<T : FeatureDataContainer> : FeatureDataSerializer<T> {

    /**
     * Loads feature data for [userId] from its SQL table(s) and populates [profile]
     * via [UserProfile.initFeatureData]. Must be called inside an open transaction [conn].
     */
    fun loadInTransaction(userId: Int, profile: UserProfile, conn: Connection)

    /**
     * Flushes feature data from [profile] back to its SQL table(s).
     * Must be called inside an open transaction [conn].
     */
    fun flushInTransaction(userId: Int, profile: UserProfile, conn: Connection)
}
