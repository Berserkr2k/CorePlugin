package com.github.berserkr2k.coreplugin.infrastructure.utilitycommands

import io.papermc.paper.command.brigadier.CommandSourceStack
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.util.SoundResolver
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.inventory.MenuType
import org.bukkit.plugin.Plugin
import org.incendo.cloud.CommandManager

class AnvilCommand(
    private val plugin: Plugin,
    private val manager: CommandManager<CommandSourceStack>,
    private val utilityService: UtilityService,
    private val messageService: MessageService
) {

    init {
        manager.command(
            manager.commandBuilder("anvil")
                .permission("core.utility.anvil")
                .handler { context ->
                    val sender = context.sender().sender
                    if (sender !is Player) {
                        messageService.send(sender, UtilityMessages.ONLY_PLAYERS)
                        return@handler
                    }

                    MenuType.ANVIL.builder()
                        .location(sender.location)
                        .checkReachable(false)
                        .build(sender)
                        .open()

                    val sound = SoundResolver.resolve(utilityService.config.anvil.sound, Sound.BLOCK_ANVIL_PLACE)
                    sender.playSound(sender.location, sound, 1.0f, 1.0f)

                    messageService.send(sender, UtilityMessages.ANVIL_OPENED)
                }
        )
    }
}
