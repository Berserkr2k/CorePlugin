package com.github.berserkr2k.coreplugin.infrastructure.lifecycle

import com.github.berserkr2k.coreplugin.api.core.lifecycle.Feature
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureContext
import org.bukkit.event.HandlerList
import java.util.logging.Logger

internal object FeatureTeardownHelper {

    fun teardown(feature: Feature, scopedContext: FeatureContext, logger: Logger) {
        scopedContext.markInactive()
        feature.onDisable(scopedContext)
        warnPendingFutures(feature.id, scopedContext, logger)
        cancelTrackedTasks(scopedContext, logger)
        unregisterTrackedListeners(scopedContext, logger)
    }

    private fun warnPendingFutures(featureId: String, scopedContext: FeatureContext, logger: Logger) {
        val pendingFutures = scopedContext.getRegisteredFutures()
        if (pendingFutures.isEmpty()) return

        val sb = StringBuilder()
        sb.append("⚠️ Feature '$featureId' disabled with ${pendingFutures.size} pending async operation(s):\n")
        pendingFutures.forEach { tracked ->
            val elapsedSec = (System.currentTimeMillis() - tracked.registeredAt) / 1000.0
            sb.append("  - ${tracked.owner.value} (running ${String.format("%.1f", elapsedSec)}s)\n")
        }
        logger.warning(sb.toString())
    }

    private fun cancelTrackedTasks(scopedContext: FeatureContext, logger: Logger) {
        scopedContext.getRegisteredTasks().forEach { tracked ->
            runCatching { tracked.task.cancel() }
                .onFailure { logger.warning("Failed to cancel task '${tracked.owner.value}': ${it.message}") }
        }
    }

    private fun unregisterTrackedListeners(scopedContext: FeatureContext, logger: Logger) {
        scopedContext.getRegisteredListeners().forEach { tracked ->
            runCatching { HandlerList.unregisterAll(tracked.listener) }
                .onFailure { logger.warning("Failed to unregister listener '${tracked.owner.value}': ${it.message}") }
        }
    }
}
