package com.github.berserkr2k.coreplugin.infrastructure.utilitycommands

import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.plugin.Plugin
import org.incendo.cloud.CommandManager
import org.incendo.cloud.parser.standard.StringParser.greedyStringParser
import net.kyori.adventure.bossbar.BossBar
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.notification.NotificationService

class BroadcastCommand(
    private val plugin: Plugin,
    private val manager: CommandManager<CommandSourceStack>,
    private val utilityService: UtilityService,
    private val messageService: MessageService,
    private val notificationService: NotificationService
) {

    init {
        val broadcastBuilder = manager.commandBuilder("broadcast")
            .permission("core.utility.broadcast")

        // 1. /broadcast chat <message>
        manager.command(
            broadcastBuilder.literal("chat")
                .required("message", greedyStringParser())
                .handler { context ->
                    val message = context.get<String>("message")
                    notificationService.broadcastChat(message)
                }
        )

        // 2. /broadcast actionbar <message>
        manager.command(
            broadcastBuilder.literal("actionbar")
                .required("message", greedyStringParser())
                .handler { context ->
                    val message = context.get<String>("message")
                    notificationService.broadcastActionBar(message)
                }
        )

        // 3. /broadcast title <message>
        manager.command(
            broadcastBuilder.literal("title")
                .required("message", greedyStringParser())
                .handler { context ->
                    val message = context.get<String>("message")
                    sendTitleBroadcast(message)
                }
        )

        // 4. /broadcast bossbar <arguments>
        manager.command(
            broadcastBuilder.literal("bossbar")
                .required("arguments", greedyStringParser())
                .handler { context ->
                    val arguments = context.get<String>("arguments")
                    val input = arguments.trim()
                    val parts = input.split(Regex("\\s+"))

                    var parsedColor: String? = null
                    var parsedDuration: Int? = null
                    var messageStartIndex = 0

                    if (parts.isNotEmpty()) {
                        val firstWord = parts[0]
                        val colorEnum = try {
                            BossBar.Color.valueOf(firstWord.uppercase())
                        } catch (e: Exception) {
                            null
                        }

                        if (colorEnum != null) {
                            parsedColor = firstWord
                            messageStartIndex += firstWord.length

                            // Consumir espacios después del color
                            while (messageStartIndex < input.length && input[messageStartIndex].isWhitespace()) {
                                messageStartIndex++
                            }

                            val secondWord = parts.getOrNull(1)
                            if (secondWord != null) {
                                val durationVal = secondWord.toIntOrNull()
                                if (durationVal != null) {
                                    parsedDuration = durationVal
                                    messageStartIndex += secondWord.length

                                    // Consumir espacios después de la duración
                                    while (messageStartIndex < input.length && input[messageStartIndex].isWhitespace()) {
                                        messageStartIndex++
                                    }
                                }
                            }
                        } else {
                            // Si la primera palabra no es un color, verificar si es duración
                            val durationVal = firstWord.toIntOrNull()
                            if (durationVal != null) {
                                parsedDuration = durationVal
                                messageStartIndex += firstWord.length

                                // Consumir espacios después de la duración
                                while (messageStartIndex < input.length && input[messageStartIndex].isWhitespace()) {
                                    messageStartIndex++
                                }
                            }
                        }
                    }

                    val finalMessage = if (messageStartIndex < input.length) {
                        val msg = input.substring(messageStartIndex)
                        if (msg.trim().isEmpty()) input else msg
                    } else {
                        input
                    }

                    sendBossBarBroadcast(finalMessage, parsedColor, parsedDuration)
                }
        )
    }

    private fun sendTitleBroadcast(message: String) {
        val parts = message.split("|", limit = 2)
        val mainTitleText = parts[0].trim()
        val subtitleText = if (parts.size > 1) parts[1].trim() else ""

        notificationService.broadcastTitle(mainTitleText, subtitleText)
    }

    private fun sendBossBarBroadcast(
        message: String,
        customColorStr: String?,
        customDuration: Int?
    ) {
        val config = utilityService.config.bossbar
        val colorStr = customColorStr ?: config.defaultColor
        val durationSeconds = customDuration ?: config.defaultDurationSeconds

        val color = try {
            BossBar.Color.valueOf(colorStr.uppercase())
        } catch (e: Exception) {
            BossBar.Color.PURPLE
        }

        val overlay = try {
            BossBar.Overlay.valueOf(config.defaultOverlay.uppercase())
        } catch (e: Exception) {
            BossBar.Overlay.PROGRESS
        }

        notificationService.broadcastBossBar(message, color, overlay, durationSeconds)
    }
}
