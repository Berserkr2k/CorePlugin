package com.github.berserkr2k.coreplugin.infrastructure.scoreboard

import io.papermc.paper.command.brigadier.CommandSourceStack
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.message.CoreMessages
import com.github.berserkr2k.coreplugin.infrastructure.scoreboard.ScoreboardMessages
import com.github.berserkr2k.coreplugin.common.ColorUtility
import org.bukkit.entity.Player
import org.incendo.cloud.CommandManager
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers

class ScoreboardCommand(
    private val manager: CommandManager<CommandSourceStack>,
    private val scoreboardService: ScoreboardService,
    private val messageService: MessageService,
    private val reloadCoordinator: com.github.berserkr2k.coreplugin.api.core.lifecycle.ReloadCoordinator?
) {

    init {
        registerSidebarCommands()
        registerAdminCommands()
    }

    private fun registerSidebarCommands() {
        val sidebarBuilder = manager.commandBuilder("sidebar")
            .permission("core.scoreboard.use")

        // 1. /sidebar -> toggles visibility
        manager.command(
            sidebarBuilder.handler { context ->
                val sender = context.sender().sender
                if (sender !is Player) {
                    messageService.send(sender, CoreMessages.ONLY_PLAYERS)
                    return@handler
                }

                val state = scoreboardService.getScoreboardState(sender.uniqueId)
                state.visible = !state.visible
                
                if (state.visible) {
                    messageService.send(sender, ScoreboardMessages.SCOREBOARD_TOGGLE_ON)
                } else {
                    messageService.send(sender, ScoreboardMessages.SCOREBOARD_TOGGLE_OFF)
                }
            }
        )

        // 2. /sidebar toggle -> toggles visibility (explicit sub-command)
        manager.command(
            sidebarBuilder.literal("toggle")
                .handler { context ->
                    val sender = context.sender().sender
                    if (sender !is Player) {
                        messageService.send(sender, CoreMessages.ONLY_PLAYERS)
                        return@handler
                    }

                    val state = scoreboardService.getScoreboardState(sender.uniqueId)
                    state.visible = !state.visible
                    
                    if (state.visible) {
                        messageService.send(sender, ScoreboardMessages.SCOREBOARD_TOGGLE_ON)
                    } else {
                        messageService.send(sender, ScoreboardMessages.SCOREBOARD_TOGGLE_OFF)
                    }
                }
        )
    }

    private fun registerAdminCommands() {
        // /core scoreboard reload
        manager.command(
            manager.commandBuilder("core")
                .literal("scoreboard")
                .literal("reload")
                .permission("core.scoreboard.admin")
                .handler { context ->
                    val sender = context.sender().sender
                    if (reloadCoordinator != null) {
                        @Suppress("OPT_IN_USAGE")
                        GlobalScope.launch(Dispatchers.Default) {
                            try {
                                reloadCoordinator.reloadFeature("scoreboard")
                                messageService.send(sender, ScoreboardMessages.SCOREBOARD_RELOADED)
                            } catch (e: Exception) {
                                messageService.sendRaw(sender, "<red>Error reloading scoreboard: ${e.message}</red>")
                            }
                        }
                    } else {
                        @Suppress("OPT_IN_USAGE")
                        GlobalScope.launch(Dispatchers.Default) {
                            try {
                                scoreboardService.prepare().getOrThrow()
                                scoreboardService.commit()
                                messageService.send(sender, ScoreboardMessages.SCOREBOARD_RELOADED)
                            } catch (e: Exception) {
                                messageService.sendRaw(sender, "<red>Error reloading scoreboard: ${e.message}</red>")
                            }
                        }
                    }
                }
        )
    }
}
