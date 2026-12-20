package com.github.berserkr2k.coreplugin.infrastructure.mechanics.combat

import com.github.berserkr2k.coreplugin.api.feature.combat.DeathMessageService
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import org.bukkit.event.entity.EntityDamageEvent.DamageCause

class DeathMessageServiceImpl(
    private val repository: DeathMessageProvider
) : DeathMessageService {

    private val miniMessage = MiniMessage.miniMessage()

    override fun buildMessage(
        victimName: String,
        killerName: String?,
        isPlayerKiller: Boolean,
        cause: DamageCause
    ): Component {
        val category = determineCategory(killerName, isPlayerKiller, cause)
        val causeString = resolveCauseKey(cause)

        // Match templates from specific to general fallbacks
        val keys = mutableListOf<String>()
        if (category == DeathCategory.PLAYER_ASSISTED_ENVIRONMENT) {
            keys.add("player-assisted-$causeString")
            keys.add("player-assisted-environment")
        }
        if (category == DeathCategory.ENVIRONMENT) {
            keys.add(causeString)
            keys.add("environment")
        }
        if (category == DeathCategory.PLAYER_KILL) {
            keys.add("player-kill")
        }
        if (category == DeathCategory.MOB_KILL) {
            keys.add("mob-kill")
        }
        keys.add("other")

        val templates = keys.firstNotNullOfOrNull { key ->
            repository.deathConfig.messages[key]?.takeIf { it.isNotEmpty() }
        } ?: listOf("<red><victim></red> falleció.")

        val template = templates.randomOrNull() ?: "<red><victim></red> murió."

        // Escape names to prevent tag injection/collisions
        val escVictim = miniMessage.escapeTags(victimName)
        val escKiller = miniMessage.escapeTags(killerName ?: "Misterio")
        val escCause = miniMessage.escapeTags(getFriendlyCauseName(cause))

        val placeholders = mapOf(
            "victim" to escVictim,
            "killer" to escKiller,
            "cause" to escCause
        )

        val parsedText = applyPlaceholders(template, placeholders)

        return miniMessage.deserialize(parsedText)
    }

    private fun applyPlaceholders(template: String, placeholders: Map<String, String>): String {
        var result = template
        for ((key, value) in placeholders) {
            result = result.replace("<$key>", value)
        }
        return result
    }

    private fun determineCategory(killerName: String?, isPlayerKiller: Boolean, cause: DamageCause): DeathCategory {
        if (killerName != null) {
            return if (isPlayerKiller) {
                when (cause) {
                    DamageCause.ENTITY_ATTACK, DamageCause.ENTITY_SWEEP_ATTACK, DamageCause.PROJECTILE, DamageCause.THORNS -> DeathCategory.PLAYER_KILL
                    else -> DeathCategory.PLAYER_ASSISTED_ENVIRONMENT
                }
            } else {
                DeathCategory.MOB_KILL
            }
        }

        return when (cause) {
            DamageCause.ENTITY_ATTACK, DamageCause.ENTITY_SWEEP_ATTACK, DamageCause.PROJECTILE, DamageCause.THORNS -> DeathCategory.OTHER
            else -> DeathCategory.ENVIRONMENT
        }
    }

    private fun resolveCauseKey(cause: DamageCause): String {
        return when (cause) {
            DamageCause.FALL -> "fall"
            DamageCause.LAVA, DamageCause.FIRE, DamageCause.FIRE_TICK, DamageCause.HOT_FLOOR -> "fire"
            DamageCause.VOID -> "void"
            DamageCause.BLOCK_EXPLOSION, DamageCause.ENTITY_EXPLOSION -> "explosion"
            DamageCause.DROWNING -> "drowning"
            DamageCause.FREEZE -> "freeze"
            DamageCause.MAGIC, DamageCause.POISON, DamageCause.WITHER, DamageCause.SONIC_BOOM -> "magic"
            else -> "other"
        }
    }

    private fun getFriendlyCauseName(cause: DamageCause): String {
        return when (cause) {
            DamageCause.FALL -> "una caída"
            DamageCause.LAVA, DamageCause.FIRE, DamageCause.FIRE_TICK -> "fuego"
            DamageCause.HOT_FLOOR -> "un bloque caliente"
            DamageCause.VOID -> "el vacío"
            DamageCause.BLOCK_EXPLOSION, DamageCause.ENTITY_EXPLOSION -> "una explosión"
            DamageCause.DROWNING -> "ahogamiento"
            DamageCause.MAGIC, DamageCause.POISON, DamageCause.WITHER -> "magia"
            DamageCause.CONTACT -> "un cactus"
            DamageCause.LIGHTNING -> "un rayo"
            DamageCause.STARVATION -> "hambre"
            DamageCause.FREEZE -> "congelamiento"
            DamageCause.SONIC_BOOM -> "un ataque sónico"
            else -> "causas misteriosas"
        }
    }
}
