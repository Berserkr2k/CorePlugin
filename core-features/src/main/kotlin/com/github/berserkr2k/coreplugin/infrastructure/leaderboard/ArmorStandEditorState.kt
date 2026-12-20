package com.github.berserkr2k.coreplugin.infrastructure.leaderboard

import com.github.berserkr2k.coreplugin.api.core.state.StateContainer
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.util.EulerAngle
import java.util.UUID

class ArmorStandEditorStateContainer(
    var editingStandUuid: UUID? = null,
    var scaleMode: ScaleMode = ScaleMode.COARSE,
    var copiedSettings: CopiedSettings? = null,
    var renamingStandUuid: UUID? = null,
    var originalHandItem: ItemStack? = null
) : StateContainer

enum class ScaleMode(val rotationAngle: Double, val moveDistance: Double) {
    COARSE(15.0, 0.5),
    FINE(1.0, 0.05)
}

data class CopiedSettings(
    val headPose: EulerAngle,
    val bodyPose: EulerAngle,
    val leftArmPose: EulerAngle,
    val rightArmPose: EulerAngle,
    val leftLegPose: EulerAngle,
    val rightLegPose: EulerAngle,
    val isSmall: Boolean,
    val hasArms: Boolean,
    val hasBasePlate: Boolean,
    val isVisible: Boolean,
    val hasGravity: Boolean,
    val isInvulnerable: Boolean,
    val equipment: Map<EquipmentSlot, ItemStack?>? = null
)
