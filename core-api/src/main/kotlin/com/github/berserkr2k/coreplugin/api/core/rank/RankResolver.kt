package com.github.berserkr2k.coreplugin.api.core.rank

interface RankResolver {
    /**
     * Resolves a permission string to a user-friendly formatted rank name.
     * Returns null if no rank is required for this permission.
     */
    fun getRequiredRank(permission: String): String?
}
