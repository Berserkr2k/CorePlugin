package com.github.berserkr2k.coreplugin.infrastructure.hologram.packet

import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.world.phys.Vec3
import org.bukkit.Location
import org.bukkit.craftbukkit.CraftWorld
import org.bukkit.craftbukkit.entity.CraftEntityType
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.entity.Player
import java.util.UUID

class PaperPacketSender : PacketSender {

    override fun spawnTextDisplay(player: Player, entityId: Int, uuid: UUID, location: Location) {
        val craftWorld = location.world as CraftWorld
        
        val nmsEntityType = CraftEntityType.bukkitToMinecraft(org.bukkit.entity.EntityType.TEXT_DISPLAY)

        val packet = ClientboundAddEntityPacket(
            entityId,
            uuid,
            location.x,
            location.y,
            location.z,
            0f, // pitch
            0f, // yaw
            nmsEntityType,
            0,
            Vec3.ZERO,
            0.0
        )
        
        sendPacket(player, packet)
    }

    override fun destroyEntity(player: Player, entityId: Int) {
        val packet = ClientboundRemoveEntitiesPacket(entityId)
        sendPacket(player, packet)
    }

    override fun updateMetadata(player: Player, entityId: Int, text: net.kyori.adventure.text.Component, backgroundColor: Int, shadow: Boolean) {
        val values = TextDisplayMetadataBuilder.buildMetadata(player, text, backgroundColor, shadow)
        val packet = ClientboundSetEntityDataPacket(entityId, values)
        sendPacket(player, packet)
    }

    private fun sendPacket(player: Player, packet: net.minecraft.network.protocol.Packet<*>) {
        (player as CraftPlayer).handle.connection.send(packet)
    }
}
