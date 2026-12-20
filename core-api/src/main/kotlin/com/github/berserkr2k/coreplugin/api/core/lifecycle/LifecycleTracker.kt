package com.github.berserkr2k.coreplugin.api.core.lifecycle

import com.github.berserkr2k.coreplugin.api.core.scheduler.Task
import org.bukkit.event.Listener
import java.util.concurrent.CompletableFuture

/**
 * A strongly-typed, opaque identifier for the owner of a tracked resource.
 *
 * Prefer declaring owners as named constants to prevent typos across modules:
 * ```
 * val COMBAT_CLEANUP = ResourceOwner("CombatActiveAttacksCleanup")
 * ```
 */
@JvmInline
value class ResourceOwner(val value: String)

/**
 * Central contract for tracking the lifecycle of tasks, listeners, and asynchronous futures
 * that are spawned by a [Feature] during its active lifetime.
 *
 * All resources registered here are automatically cancelled/unregistered when the owning
 * feature is disabled via [FeatureManager.disableAll].
 *
 * ## Usage
 * Features receive a [FeatureContext] (which implements this interface) during [Feature.onEnable].
 * Register every repeating task, event listener, and long-running future:
 * ```kotlin
 * val task = context.taskScheduler.runAsyncTimer({ ... }, 20L, 20L)
 * context.registerTask(ResourceOwner("MyCoolFeatureCleanup"), task)
 * ```
 *
 * ## Lifecycle safety
 * Use [isActive] in asynchronous callbacks to guard against operations on a disposed context:
 * ```kotlin
 * future.thenAccept { result ->
 *     if (!context.isActive()) return@thenAccept
 *     // safe to mutate state here
 * }
 * ```
 */
interface LifecycleTracker {

    /**
     * Returns `true` while the owning feature is enabled; `false` once it has been
     * marked for shutdown. Async callbacks should check this before mutating state.
     */
    fun isActive(): Boolean

    // ── Tasks ─────────────────────────────────────────────────────────────────

    /**
     * Registers a [Task] under the given [owner] so it is cancelled automatically on feature disable.
     * Cancelling the task manually is still safe — [Task.cancel] must be idempotent.
     */
    fun registerTask(owner: ResourceOwner, task: Task)

    /**
     * Removes a [Task] from the registry without cancelling it.
     * Call this together with [Task.cancel] when stopping a task mid-lifecycle,
     * e.g. when a per-player task is no longer needed.
     */
    fun unregisterTask(task: Task)

    // ── Listeners ─────────────────────────────────────────────────────────────

    /**
     * Registers a Bukkit [Listener] with the server's plugin manager and tracks it for
     * automatic unregistration when the feature is disabled.
     */
    fun registerListener(owner: ResourceOwner, listener: Listener)

    /**
     * Unregisters a [Listener] from the server's plugin manager and removes it from the registry.
     * Use this when a listener is no longer needed before the feature is disabled.
     */
    fun unregisterListener(listener: Listener)

    // ── Futures ───────────────────────────────────────────────────────────────

    /**
     * Tracks a [CompletableFuture] and automatically removes it from the registry when it
     * completes (via `whenComplete`). The future is **not** cancelled on feature disable;
     * use [isActive] in callbacks to guard against stale operations.
     *
     * Returns the same future for convenient chaining.
     */
    fun <T> registerFuture(owner: ResourceOwner, future: CompletableFuture<T>): CompletableFuture<T>

    /**
     * Manually removes a [CompletableFuture] from the registry before it completes.
     */
    fun <T> unregisterFuture(future: CompletableFuture<T>)
}
