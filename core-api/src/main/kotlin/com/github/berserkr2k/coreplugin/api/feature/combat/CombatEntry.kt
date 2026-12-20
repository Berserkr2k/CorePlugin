package com.github.berserkr2k.coreplugin.api.feature.combat

import java.util.UUID

data class CombatEntry(
    val attacker: UUID,
    val timestamp: Long
)
