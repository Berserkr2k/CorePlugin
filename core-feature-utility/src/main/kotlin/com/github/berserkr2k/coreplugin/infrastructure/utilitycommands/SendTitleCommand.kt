package com.github.berserkr2k.coreplugin.infrastructure.utilitycommands

import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.incendo.cloud.CommandManager
import org.incendo.cloud.bukkit.parser.PlayerParser.playerParser
import org.incendo.cloud.parser.standard.StringParser.greedyStringParser
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.notification.NotificationService

class SendTitleCommand(
    private val plugin: Plugin,
    private val manager: CommandManager<CommandSourceStack>,
    private val utilityService: UtilityService,
    private val messageService: MessageService,
    private val notificationService: NotificationService
) {

    init {
        manager.command(
            manager.commandBuilder("sendtitle")
                .required("target", playerParser())
                .required("message", greedyStringParser())
                .permission("core.utility.sendtitle")
                .handler { context ->
                    val target = context.get<Player>("target")
                    val message = context.get<String>("message")

                    val parts = message.split("|", limit = 2)
                    val mainTitleText = parts[0].trim()
                    val subtitleText = if (parts.size > 1) parts[1].trim() else ""

                    val fadeIn = utilityService.config.title.fadeInTicks
                    val stay = utilityService.config.title.stayTicks
                    val fadeOut = utilityService.config.title.fadeOutTicks

                    notificationService.sendTitle(target, mainTitleText, subtitleText, fadeIn, stay, fadeOut)
                }
        )
    }
}
