package com.github.berserkr2k.coreplugin.infrastructure.mechanics.combat

import com.github.berserkr2k.coreplugin.api.feature.combat.HealthIndicatorService
import com.github.berserkr2k.coreplugin.api.core.notification.NotificationService
import com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.lifecycle.LifecycleTracker
import com.github.berserkr2k.coreplugin.api.core.lifecycle.ResourceOwner
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Player
import org.bukkit.entity.LivingEntity
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import net.kyori.adventure.text.minimessage.MiniMessage

class HealthIndicatorServiceImpl(
    private val notificationService: NotificationService,
    private val messageService: MessageService,
    private val configHolder: CombatConfigHolder,
    private val taskScheduler: TaskScheduler
) : HealthIndicatorService, com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable {

    private val lastShown = ConcurrentHashMap<ViewerTargetKey, Long>()
    private val miniMessage = MiniMessage.miniMessage()

    val config: CombatConfig
        get() = configHolder.config

    /**
     * Schedules the periodic stale-entry cleanup task and registers it with the [tracker].
     *
     * Must be called once from [CombatFeature.onEnable] after the feature context is live,
     * so the task is bound to the feature lifecycle and automatically cancelled on disable.
     *
     * The task runs every 5 minutes (6 000 ticks) and evicts stale [ViewerTargetKey] entries.
     */
    fun startCleanup(tracker: LifecycleTracker) {
        val task = taskScheduler.runAsyncTimer({
            val now = System.currentTimeMillis()
            lastShown.entries.removeIf { now - it.value > 300_000L }
        }, 6000L, 6000L)
        tracker.registerTask(ResourceOwner("CombatHealthIndicatorCleanup"), task)
    }

    /**
     * Clears all viewer-target cooldown state.
     *
     * Called from [CombatFeature.onDisable] to prevent stale [ViewerTargetKey] entries
     * from leaking across feature reloads. Safe to call from any thread.
     */
    fun clear() {
        lastShown.clear()
    }

    override fun showHealth(viewer: Player, target: LivingEntity) {
        val now = System.currentTimeMillis()
        val key = ViewerTargetKey(viewer.uniqueId, target.uniqueId)
        val lastShow = lastShown[key] ?: 0L
        if (now - lastShow < config.cooldownDurationMs) {
            return
        }
        lastShown[key] = now

        val maxHealth = target.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
        val currentHealth = target.health.coerceIn(0.0, maxHealth)

        // Calculate all dynamic placeholders for max configuration flexibility
        val hearts = currentHealth / 2.0
        val roundedHearts = (hearts * 2.0).roundToInt() / 2.0
        val maxHearts = maxHealth / 2.0
        val roundedMaxHearts = (maxHearts * 2.0).roundToInt() / 2.0

        val roundedCurrent = (currentHealth * 2.0).roundToInt() / 2.0
        val roundedMax = (maxHealth * 2.0).roundToInt() / 2.0
        val currentStr = if (roundedCurrent % 1.0 == 0.0) roundedCurrent.toInt().toString() else roundedCurrent.toString()
        val maxStr = if (roundedMax % 1.0 == 0.0) roundedMax.toInt().toString() else roundedMax.toString()

        val targetName = if (target is Player) target.name else getPrettifiedMobName(target)

        val template = if (target is Player) {
            getTemplate(CombatMessages.HEALTH_BAR_PLAYER)
        } else {
            getTemplate(CombatMessages.HEALTH_BAR_ENTITY)
        }

        val formatMessage = template
            .replace("<target>", targetName)
            .replace("<hearts>", roundedHearts.toString())
            .replace("<max_hearts>", roundedMaxHearts.toString())
            .replace("<current>", currentStr)
            .replace("<max>", maxStr)

        if (config.debug) {
            org.bukkit.Bukkit.getLogger().info("[CombatDebug] Sending ActionBar to ${viewer.name}. formatMessage='$formatMessage'")
        }

        notificationService.sendActionBar(viewer, miniMessage.deserialize(formatMessage))
    }

    override fun showLethal(viewer: Player, targetName: String, isPlayer: Boolean) {
        val key = if (isPlayer) CombatMessages.LETHAL_PLAYER else CombatMessages.LETHAL_ENTITY
        val formatMessage = getTemplate(key).replace("<target>", targetName)
        notificationService.sendActionBar(viewer, miniMessage.deserialize(formatMessage))
    }

    private fun getTemplate(key: CombatMessages): String {
        val template = messageService.getRawTemplate(key)
        return if (template.isNotEmpty()) template else CombatMessages.defaults[key.path] ?: ""
    }

    override suspend fun prepare(): Result<Unit> {
        return kotlin.runCatching {
            messageService.registerFeature("combat", CombatMessages.defaults)
        }
    }

    override suspend fun commit() {
        // Safe commit directly loaded
    }

    private fun getPrettifiedMobName(entity: LivingEntity): String {
        val customName = entity.customName()
        if (customName != null) {
            return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(customName)
        }
        return entity.type.name.split("_")
            .joinToString(" ") { it.lowercase().replaceFirstChar { char -> char.uppercase() } }
    }
}
