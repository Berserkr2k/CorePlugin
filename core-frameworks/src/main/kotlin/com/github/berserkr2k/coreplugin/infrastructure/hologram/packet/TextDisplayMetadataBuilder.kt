package com.github.berserkr2k.coreplugin.infrastructure.hologram.packet

import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.world.entity.Display
import org.bukkit.Bukkit
import org.bukkit.craftbukkit.CraftServer
import org.bukkit.craftbukkit.CraftWorld
import org.bukkit.craftbukkit.entity.CraftEntityType
import org.bukkit.craftbukkit.entity.CraftTextDisplay
import org.bukkit.entity.Player

object TextDisplayMetadataBuilder {
    fun buildMetadata(player: Player, text: net.kyori.adventure.text.Component, backgroundColor: Int, shadow: Boolean): List<SynchedEntityData.DataValue<*>> {
        val craftServer = Bukkit.getServer() as CraftServer
        val craftWorld = player.world as CraftWorld
        val level = craftWorld.handle
        
        val nmsEntityType = CraftEntityType.bukkitToMinecraft(org.bukkit.entity.EntityType.TEXT_DISPLAY)

        val display = Display.TextDisplay(nmsEntityType, level)
        val craftDisplay = CraftTextDisplay(craftServer, display)
        
        craftDisplay.text(text)
        craftDisplay.billboard = org.bukkit.entity.Display.Billboard.CENTER
        craftDisplay.backgroundColor = org.bukkit.Color.fromARGB(backgroundColor)
        craftDisplay.lineWidth = 3000
        craftDisplay.isShadowed = shadow
        
        return display.entityData.nonDefaultValues ?: emptyList()
    }
}
