package com.github.berserkr2k.coreplugin.api.core.scheduler

import org.bukkit.Location
import org.bukkit.entity.Entity

interface Task {
    val isCancelled: Boolean

    /**
     * Cancels this task. Implementations **must** be idempotent:
     * calling [cancel] multiple times must never throw an exception,
     * regardless of whether the task has already been cancelled or completed.
     *
     * This contract is relied upon by [FeatureContext] / [FeatureManager],
     * which may call [cancel] on tasks that were already stopped by a feature's
     * own [Feature.onDisable] teardown.
     */
    fun cancel()
}

interface TaskScheduler {
    fun runSync(runnable: Runnable): Task
    fun runAsync(runnable: Runnable): Task
    fun runSyncLater(runnable: Runnable, delayTicks: Long): Task
    fun runAsyncLater(runnable: Runnable, delayTicks: Long): Task
    fun runSyncTimer(runnable: Runnable, delayTicks: Long, periodTicks: Long): Task
    fun runAsyncTimer(runnable: Runnable, delayTicks: Long, periodTicks: Long): Task
}

interface RegionTaskScheduler {
    fun runAtLocation(location: Location, runnable: Runnable): Task
    fun runAtEntity(entity: Entity, runnable: Runnable): Task
    fun runDelayedAtLocation(location: Location, runnable: Runnable, delayTicks: Long): Task
    fun runDelayedAtEntity(entity: Entity, runnable: Runnable, retired: Runnable?, delayTicks: Long): Task
    fun runDelayedAtEntity(entity: Entity, runnable: Runnable, delayTicks: Long): Task {
        return runDelayedAtEntity(entity, runnable, null, delayTicks)
    }
    fun runTimerAtLocation(location: Location, runnable: Runnable, delayTicks: Long, periodTicks: Long): Task
    fun runTimerAtEntity(entity: Entity, runnable: Runnable, retired: Runnable?, delayTicks: Long, periodTicks: Long): Task
    fun runTimerAtEntity(entity: Entity, runnable: Runnable, delayTicks: Long, periodTicks: Long): Task {
        return runTimerAtEntity(entity, runnable, null, delayTicks, periodTicks)
    }
}

interface ThreadAssertion {
    fun ensureMainThread()
    fun ensureRegionThread(location: Location)
    fun ensureAsyncThread()
}
