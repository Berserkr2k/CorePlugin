package com.github.berserkr2k.coreplugin.api.feature.combat

import java.util.UUID

interface CombatService {
    fun getLastAttacker(entity: UUID): UUID?
    fun getLastCombatEntry(entity: UUID): CombatEntry?
    fun recordHit(victim: UUID, attacker: UUID)
    fun removeTracking(entity: UUID)
}
