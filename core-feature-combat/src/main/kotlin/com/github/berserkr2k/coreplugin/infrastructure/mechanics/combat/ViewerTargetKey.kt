package com.github.berserkr2k.coreplugin.infrastructure.mechanics.combat

import java.util.UUID

data class ViewerTargetKey(
    val viewer: UUID,
    val target: UUID
)
