package com.github.berserkr2k.coreplugin.api.core.lifecycle

import com.github.berserkr2k.coreplugin.api.core.scheduler.Task
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CopyOnWriteArrayList

// ── Tracked wrappers ─────────────────────────────────────────────────────────

/**
 * A [Listener] that is tracked by a [FeatureContext] for automatic unregistration.
 *
 * @param owner   Identifies who registered this listener (for debug logging).
 * @param registeredAt Epoch-millis timestamp of registration (used to compute running duration in warnings).
 */
data class TrackedListener(
    val owner: ResourceOwner,
    val listener: Listener,
    val registeredAt: Long = System.currentTimeMillis()
)

/**
 * A [Task] that is tracked by a [FeatureContext] for automatic cancellation.
 *
 * @param owner   Identifies who registered this task (for debug logging).
 * @param registeredAt Epoch-millis timestamp of registration.
 */
data class TrackedTask(
    val owner: ResourceOwner,
    val task: Task,
    val registeredAt: Long = System.currentTimeMillis()
)

/**
 * A [CompletableFuture] that is tracked by a [FeatureContext].
 * Futures are **not** cancelled on disable — the context is marked inactive
 * instead so callbacks can use [LifecycleTracker.isActive] to guard themselves.
 *
 * @param owner   Identifies who registered this future (for debug logging, e.g. "running 12.3s").
 * @param registeredAt Epoch-millis timestamp of registration.
 */
data class TrackedFuture(
    val owner: ResourceOwner,
    val future: CompletableFuture<*>,
    val registeredAt: Long = System.currentTimeMillis()
)

// ── FeatureContext ────────────────────────────────────────────────────────────

/**
 * Scoped dependency container and lifecycle manager for a single [Feature].
 *
 * Passed into [Feature.onLoad] and [Feature.onEnable]; provides access to
 * core platform services and implements [LifecycleTracker] so features can
 * register tasks, listeners, and futures for automatic cleanup on disable.
 *
 * ## Important constraints
 * - Do **not** store `_plugin` beyond listener registration.
 *   Use [platform] for everything else.
 * - Do **not** cancel [CompletableFuture]s on disable. Instead check [isActive]
 *   inside async callbacks to prevent mutating state after shutdown.
 */
class FeatureContext(
    val platform: com.github.berserkr2k.coreplugin.api.platform.PluginHandle,
    val registry: com.github.berserkr2k.coreplugin.api.di.ServiceRegistry,
    val taskScheduler: com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler,
    val regionTaskScheduler: com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler,
    val messageService: com.github.berserkr2k.coreplugin.api.core.message.MessageService,
    val configService: com.github.berserkr2k.coreplugin.api.core.config.ConfigService,
    val databaseService: com.github.berserkr2k.coreplugin.api.core.database.DatabaseService?,
    // Internal Paper plugin reference — kept for listener registration only.
    // Features must NOT store or expose this reference; use platform for everything else.
    val _plugin: org.bukkit.plugin.Plugin
) : LifecycleTracker {

    private val registeredListeners = CopyOnWriteArrayList<TrackedListener>()
    private val registeredTasks     = CopyOnWriteArrayList<TrackedTask>()
    private val registeredFutures   = CopyOnWriteArrayList<TrackedFuture>()

    @Volatile
    private var active = true

    // ── LifecycleTracker ──────────────────────────────────────────────────────

    override fun isActive(): Boolean = active

    /**
     * Marks this context as inactive. Called by [FeatureManager] before invoking [Feature.onDisable].
     * After this point [isActive] returns `false` and async callbacks should abort gracefully.
     */
    fun markInactive() {
        active = false
    }

    override fun registerTask(owner: ResourceOwner, task: Task) {
        registeredTasks.add(TrackedTask(owner, task))
    }

    override fun unregisterTask(task: Task) {
        registeredTasks.removeIf { it.task == task }
    }

    override fun registerListener(owner: ResourceOwner, listener: Listener) {
        _plugin.server.pluginManager.registerEvents(listener, _plugin)
        registeredListeners.add(TrackedListener(owner, listener))
    }

    override fun unregisterListener(listener: Listener) {
        HandlerList.unregisterAll(listener)
        registeredListeners.removeIf { it.listener == listener }
    }

    override fun <T> registerFuture(owner: ResourceOwner, future: CompletableFuture<T>): CompletableFuture<T> {
        registeredFutures.add(TrackedFuture(owner, future))
        future.whenComplete { _, _ -> unregisterFuture(future) }
        return future
    }

    override fun <T> unregisterFuture(future: CompletableFuture<T>) {
        registeredFutures.removeIf { it.future == future }
    }

    // ── Legacy helper kept for backward compatibility ──────────────────────────

    /**
     * Convenience overload for callers that do not need lifecycle tracking.
     * Prefer [registerListener] with an explicit [ResourceOwner] for all new code.
     */
    fun registerListener(listener: Listener) {
        _plugin.server.pluginManager.registerEvents(listener, _plugin)
    }

    // ── Service accessors ─────────────────────────────────────────────────────

    fun <T : Any> getService(clazz: Class<T>): T = registry.get(clazz)
    fun <T : Any> getOptionalService(clazz: Class<T>): T? = registry.getOptional(clazz)

    // ── Snapshot accessors (intended for FeatureManager use only — do not call from features) ──

    fun getRegisteredListeners(): List<TrackedListener> = registeredListeners.toList()
    fun getRegisteredTasks(): List<TrackedTask>         = registeredTasks.toList()
    fun getRegisteredFutures(): List<TrackedFuture>     = registeredFutures.toList()
}
