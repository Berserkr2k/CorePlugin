package com.github.berserkr2k.coreplugin.infrastructure.leaderboard

import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.Bukkit
import org.bukkit.Sound
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Player
import org.bukkit.util.EulerAngle
import java.util.Locale
import java.util.UUID

internal class ArmorStandPoseController(
    private val regionTaskScheduler: RegionTaskScheduler,
    private val messageService: MessageService
) {
    private val miniMessage = MiniMessage.miniMessage()

    fun applyPoseChange(
        player: Player,
        standUuid: UUID,
        part: String,
        axis: String,
        scale: ScaleMode,
        isIncrease: Boolean
    ) {
        val stand = Bukkit.getEntity(standUuid) as? ArmorStand ?: return
        val angleRad = Math.toRadians(scale.rotationAngle)

        regionTaskScheduler.runAtLocation(stand.location) {
            val currentPose = getPartPose(stand, part)
            val delta = if (isIncrease) angleRad else -angleRad
            val newPose = when (axis.uppercase()) {
                "X" -> EulerAngle(currentPose.x + delta, currentPose.y, currentPose.z)
                "Y" -> EulerAngle(currentPose.x, currentPose.y + delta, currentPose.z)
                "Z" -> EulerAngle(currentPose.x, currentPose.y, currentPose.z + delta)
                else -> currentPose
            }
            setPartPose(stand, part, newPose)

            val formattedAngle = String.format(Locale.US, "%.1f", Math.toDegrees(extractAxisAngle(newPose, axis)))
            val partLabel = resolvePartLabel(part)
            val scaleName = if (scale == ScaleMode.COARSE) {
                messageService.getRawTemplate(LeaderboardMessages.SCALE_COARSE_NAME)
            } else {
                messageService.getRawTemplate(LeaderboardMessages.SCALE_FINE_NAME)
            }

            val actionbarTemplate = messageService.getRawTemplate(LeaderboardMessages.LEADERBOARD_POSE_ACTIONBAR)
            player.sendActionBar(
                miniMessage.deserialize(
                    actionbarTemplate,
                    Placeholder.parsed("part", partLabel),
                    Placeholder.parsed("axis", axis),
                    Placeholder.parsed("angle", formattedAngle),
                    Placeholder.parsed("mode", scaleName)
                )
            )
            player.playSound(player.location, Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.5f)
        }
    }

    private fun extractAxisAngle(pose: EulerAngle, axis: String): Double = when (axis.uppercase()) {
        "X" -> pose.x
        "Y" -> pose.y
        "Z" -> pose.z
        else -> 0.0
    }

    private fun resolvePartLabel(part: String): String = when (part.uppercase()) {
        "HEAD" -> messageService.getRawTemplate(LeaderboardMessages.PART_HEAD)
        "BODY" -> messageService.getRawTemplate(LeaderboardMessages.PART_BODY)
        "LEFT_ARM" -> messageService.getRawTemplate(LeaderboardMessages.PART_LEFT_ARM)
        "RIGHT_ARM" -> messageService.getRawTemplate(LeaderboardMessages.PART_RIGHT_ARM)
        "LEFT_LEG" -> messageService.getRawTemplate(LeaderboardMessages.PART_LEFT_LEG)
        "RIGHT_LEG" -> messageService.getRawTemplate(LeaderboardMessages.PART_RIGHT_LEG)
        else -> part
    }

    private fun getPartPose(stand: ArmorStand, part: String): EulerAngle = when (part.uppercase()) {
        "HEAD" -> stand.headPose
        "BODY" -> stand.bodyPose
        "LEFT_ARM" -> stand.leftArmPose
        "RIGHT_ARM" -> stand.rightArmPose
        "LEFT_LEG" -> stand.leftLegPose
        "RIGHT_LEG" -> stand.rightLegPose
        else -> EulerAngle.ZERO
    }

    private fun setPartPose(stand: ArmorStand, part: String, pose: EulerAngle) {
        when (part.uppercase()) {
            "HEAD" -> stand.headPose = pose
            "BODY" -> stand.bodyPose = pose
            "LEFT_ARM" -> stand.leftArmPose = pose
            "RIGHT_ARM" -> stand.rightArmPose = pose
            "LEFT_LEG" -> stand.leftLegPose = pose
            "RIGHT_LEG" -> stand.rightLegPose = pose
        }
    }
}
