package com.github.berserkr2k.coreplugin.infrastructure.hologram.packet

import org.bukkit.Location
import org.bukkit.entity.Player
import net.kyori.adventure.text.Component
import java.util.UUID

interface PacketSender {
    fun spawnTextDisplay(player: Player, entityId: Int, uuid: UUID, location: Location)
    fun destroyEntity(player: Player, entityId: Int)
    fun updateMetadata(player: Player, entityId: Int, text: Component, backgroundColor: Int, shadow: Boolean)
}
