package com.github.berserkr2k.coreplugin.infrastructure.user

import com.github.berserkr2k.coreplugin.api.core.user.FeatureDataContainer
import com.github.berserkr2k.coreplugin.api.core.user.FeatureDataSerializer
import com.github.berserkr2k.coreplugin.api.core.user.UserProfile
import com.github.berserkr2k.coreplugin.api.core.user.ProfileRegistry
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CompletableFuture

/**
 * In-memory cache and lifecycle owner for [UserProfile] instances.
 *
 * Owns: the profiles map, dirty-flush scheduling, and unload lifecycle.
 * Does NOT own: SQL. All persistence is delegated to [ProfileRepository].
 */
class ProfileRegistry(
    private val repository: ProfileRepository
) : ProfileRegistry {

    private val profiles = ConcurrentHashMap<UUID, UserProfile>()

    override fun getProfile(uuid: UUID): UserProfile? = profiles[uuid]

    override fun getActiveProfiles(): Collection<UserProfile> = profiles.values

    /**
     * Forwards serializer registration to [ProfileRepository].
     * Features call this during [Feature.registerServices] before any player joins.
     */
    override fun <T : FeatureDataContainer> registerSerializer(serializer: FeatureDataSerializer<T>) {
        repository.registerSerializer(serializer)
    }

    /**
     * Loads a profile asynchronously. Returns the cached instance immediately if present.
     * Otherwise delegates to [ProfileRepository.loadProfile], then stores the result in memory.
     */
    override fun loadProfile(uuid: UUID, username: String): CompletableFuture<UserProfile> {
        val cached = profiles[uuid]
        if (cached != null) return CompletableFuture.completedFuture(cached)

        return repository.loadProfile(uuid, username).thenApply { profile ->
            profiles[uuid] = profile
            profile
        }
    }

    override fun acquireSyncLock(uuid: UUID) = repository.acquireSyncLock(uuid)
    override fun releaseSyncLock(uuid: UUID) = repository.releaseSyncLock(uuid)
    override fun isSyncLocked(uuid: UUID): Boolean = repository.isSyncLocked(uuid)

    /**
     * Persists and evicts a single profile. Acquires a cross-server sync lock around the save.
     */
    override fun unloadAndSave(uuid: UUID): CompletableFuture<Void> {
        val profile = profiles.remove(uuid) ?: return CompletableFuture.completedFuture(null)

        repository.acquireSyncLock(uuid)

        val saveFuture = if (profile.isDirty) {
            repository.flushProfiles(listOf(profile))
        } else {
            CompletableFuture.completedFuture(null)
        }

        return saveFuture.thenRun {
            repository.releaseSyncLock(uuid)
        }
    }

    /**
     * Batch-saves all in-memory profiles that have pending changes, without evicting them.
     */
    override fun flushAllActive(): CompletableFuture<Void> {
        val dirtyProfiles = profiles.values.filter { it.isDirty }
        if (dirtyProfiles.isEmpty()) return CompletableFuture.completedFuture(null)
        return repository.flushProfiles(dirtyProfiles)
    }
}
