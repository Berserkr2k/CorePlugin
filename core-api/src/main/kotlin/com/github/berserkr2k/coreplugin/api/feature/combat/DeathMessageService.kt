package com.github.berserkr2k.coreplugin.api.feature.combat

import org.bukkit.event.entity.EntityDamageEvent.DamageCause
import net.kyori.adventure.text.Component

interface DeathMessageService {
    fun buildMessage(
        victimName: String,
        killerName: String?,
        isPlayerKiller: Boolean,
        cause: DamageCause
    ): Component
}
