package com.github.berserkr2k.coreplugin.infrastructure.mechanics.combat

import com.github.berserkr2k.coreplugin.api.feature.combat.CombatService
import com.github.berserkr2k.coreplugin.api.feature.combat.CombatEntry
import com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler
import com.github.berserkr2k.coreplugin.api.core.lifecycle.LifecycleTracker
import com.github.berserkr2k.coreplugin.api.core.lifecycle.ResourceOwner
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class CombatServiceImpl(
    private val taskScheduler: TaskScheduler
) : CombatService {
    private val activeAttacks = ConcurrentHashMap<UUID, CombatEntry>()

    /**
     * Schedules the periodic stale-entry cleanup task and registers it with the [tracker].
     *
     * Must be called once from [CombatFeature.onEnable] after the feature context is live,
     * so the task is bound to the feature lifecycle and automatically cancelled on disable.
     *
     * The task runs every 5 minutes (6 000 ticks) and evicts combat entries older than 5 minutes.
     */
    fun startCleanup(tracker: LifecycleTracker) {
        val task = taskScheduler.runAsyncTimer({
            val now = System.currentTimeMillis()
            activeAttacks.entries.removeIf { now - it.value.timestamp > 300_000L }
        }, 6000L, 6000L)
        tracker.registerTask(ResourceOwner("CombatActiveAttacksCleanup"), task)
    }

    override fun getLastAttacker(entity: UUID): UUID? {
        return activeAttacks[entity]?.attacker
    }

    override fun getLastCombatEntry(entity: UUID): CombatEntry? {
        return activeAttacks[entity]
    }

    override fun recordHit(victim: UUID, attacker: UUID) {
        activeAttacks[victim] = CombatEntry(attacker, System.currentTimeMillis())
    }

    override fun removeTracking(entity: UUID) {
        activeAttacks.remove(entity)
        activeAttacks.entries.removeIf { it.value.attacker == entity }
    }

    /**
     * Clears all combat state.
     *
     * Called from [CombatFeature.onDisable] to prevent stale entries from leaking
     * across feature reloads. Safe to call from any thread.
     */
    fun clear() {
        activeAttacks.clear()
    }
}
