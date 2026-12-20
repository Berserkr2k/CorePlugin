package com.github.berserkr2k.coreplugin.api.core.lifecycle

interface Reloadable {
    /**
     * Phase 1: Load configurations, validate schemas, prep resources.
     * MUST NOT mutate any active runtime state.
     * @return Result.success(Unit) if successful, or Result.failure(Exception) indicating the error.
     */
    suspend fun prepare(): Result<Unit>

    /**
     * Phase 2: Apply the new configurations, swap active references, restart/adjust
     * active background schedulers. Must not fail silently.
     */
    suspend fun commit()
}
