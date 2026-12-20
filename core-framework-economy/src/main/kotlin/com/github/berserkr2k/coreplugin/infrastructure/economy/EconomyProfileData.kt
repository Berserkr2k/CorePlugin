package com.github.berserkr2k.coreplugin.infrastructure.economy

import com.github.berserkr2k.coreplugin.api.core.user.FeatureDataContainer
import com.github.berserkr2k.coreplugin.api.core.user.FeatureDataType
import java.math.BigDecimal
import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory cache for a player's economy balances.
 *
 * This is NOT persisted through the generic blob table.
 * [EconomyProfileLoader] reads and writes [core_economies] directly,
 * populating this cache on login and flushing it on logout/dirty-flush.
 *
 * Only [EconomyService] should call [profile.get(TYPE)] / [profile.set(TYPE, ...)].
 */
data class EconomyProfileData(
    val balances: ConcurrentHashMap<String, BigDecimal> = ConcurrentHashMap()
) : FeatureDataContainer {

    companion object {
        val TYPE = FeatureDataType<EconomyProfileData>("economy")
    }

    fun getBalance(currencyId: String): BigDecimal =
        balances[currencyId.lowercase()] ?: BigDecimal.ZERO

    fun setBalance(currencyId: String, amount: BigDecimal) {
        balances[currencyId.lowercase()] = amount
    }
}
