package com.github.berserkr2k.coreplugin.infrastructure.economy

import com.github.berserkr2k.coreplugin.api.core.user.TransactionalFeatureLoader
import com.github.berserkr2k.coreplugin.api.core.user.UserProfile
import java.util.concurrent.ConcurrentHashMap

/**
 * Custom loader/flusher for [EconomyProfileData].
 *
 * Economy is exempt from the generic blob table because balances must remain
 * queryable (leaderboards, shop pricing, audit logs). This loader delegates all
 * SQL to [EconomyRepository] which is the single owner of economy SQL.
 *
 * [serialize] and [deserialize] are intentionally unsupported — ProfileRepository
 * must skip Economy when processing the generic blob table and call
 * [loadInTransaction] / [flushInTransaction] instead.
 */
class EconomyProfileLoader(
    private val economyRepository: EconomyRepository
) : TransactionalFeatureLoader<EconomyProfileData> {

    override val featureId = EconomyProfileData.TYPE.featureId   // "economy"
    override val version   = 1

    /** Not used — economy bypasses the blob table. */
    override fun serialize(data: EconomyProfileData): String =
        throw UnsupportedOperationException("EconomyProfileLoader does not use the blob table")

    /** Not used — economy bypasses the blob table. */
    override fun deserialize(storedVersion: Int, serialized: String): EconomyProfileData =
        throw UnsupportedOperationException("EconomyProfileLoader does not use the blob table")

    override fun default(): EconomyProfileData = EconomyProfileData()

    // ── TransactionalFeatureLoader hooks ─────────────────────────────────────

    /**
     * Loads all balances for [userId] from [core_economies] and populates [profile].
     * Called inside the profile-load transaction by ProfileRepository.
     */
    override fun loadInTransaction(userId: Int, profile: UserProfile, conn: java.sql.Connection) {
        val balances = ConcurrentHashMap(economyRepository.loadBalancesInTransaction(userId, conn))
        profile.initFeatureData(EconomyProfileData.TYPE, EconomyProfileData(balances))
    }

    /**
     * Flushes all balances from [profile] to [core_economies].
     * Called inside the profile-flush transaction by ProfileRepository.
     */
    override fun flushInTransaction(userId: Int, profile: UserProfile, conn: java.sql.Connection) {
        val data = profile.get(EconomyProfileData.TYPE) ?: return
        economyRepository.flushBalancesInTransaction(userId, data.balances, conn)
    }
}
