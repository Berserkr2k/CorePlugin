package com.github.berserkr2k.coreplugin.infrastructure.mechanics.trails

import io.papermc.paper.command.brigadier.CommandSourceStack
import com.github.berserkr2k.coreplugin.common.ColorUtility
import com.github.berserkr2k.coreplugin.api.core.message.PlaceholderContext
import org.bukkit.entity.Player
import org.incendo.cloud.CommandManager
import org.incendo.cloud.bukkit.parser.PlayerParser.playerParser
import org.incendo.cloud.parser.standard.StringParser.stringParser
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers

class ProjectileTrailCommand(
    private val manager: CommandManager<CommandSourceStack>,
    private val trailManager: ProjectileTrailManager,
    private val messageService: com.github.berserkr2k.coreplugin.api.core.message.MessageService,
    private val menuService: com.github.berserkr2k.coreplugin.api.framework.menu.MenuService,
    private val itemBuilderFactory: com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory,
    private val regionTaskScheduler: com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler,
    private val reloadCoordinator: com.github.berserkr2k.coreplugin.api.core.lifecycle.ReloadCoordinator?,
    private val rankResolver: com.github.berserkr2k.coreplugin.api.core.rank.RankResolver?
) {
    private val guis: TrailGuis

    init {
        this.guis = TrailGuis(trailManager, regionTaskScheduler, menuService, itemBuilderFactory, messageService, rankResolver)
        // 1. /trail (Abrir selector gráfico)
        manager.command(
            manager.commandBuilder("trail")
                .handler { context ->
                    val sender = context.sender().sender
                    if (sender !is Player) {
                        messageService.send(sender, TrailMessages.ONLY_PLAYERS)
                        return@handler
                    }
                    guis.openTrailSelector(sender)
                }
        )

        // 2. /trails (Alias para abrir selector gráfico)
        manager.command(
            manager.commandBuilder("trails")
                .handler { context ->
                    val sender = context.sender().sender
                    if (sender !is Player) {
                        messageService.send(sender, TrailMessages.ONLY_PLAYERS)
                        return@handler
                    }
                    guis.openTrailSelector(sender)
                }
        )

        // 3. /core trail reload (Administración: Recargar archivos de estelas)
        manager.command(
            manager.commandBuilder("core")
                .literal("trail")
                .literal("reload")
                .permission("core.trail.admin")
                .handler { context ->
                    val sender = context.sender().sender
                     if (reloadCoordinator != null) {
                        @Suppress("OPT_IN_USAGE")
                        GlobalScope.launch(Dispatchers.Default) {
                            try {
                                reloadCoordinator.reloadFeature("trails")
                                if (sender is Player) {
                                    if (sender.isOnline) {
                                        regionTaskScheduler.runAtEntity(sender, Runnable {
                                            messageService.send(sender, TrailMessages.RELOADED)
                                        })
                                    }
                                } else {
                                    messageService.send(sender, TrailMessages.RELOADED)
                                }
                            } catch (e: Exception) {
                                if (sender is Player) {
                                    if (sender.isOnline) {
                                        regionTaskScheduler.runAtEntity(sender, Runnable {
                                            messageService.sendRaw(sender, "<red>Error reloading trails: ${e.message}</red>")
                                        })
                                    }
                                } else {
                                    messageService.sendRaw(sender, "<red>Error reloading trails: ${e.message}</red>")
                                }
                            }
                        }
                    } else {
                        @Suppress("OPT_IN_USAGE")
                        GlobalScope.launch(Dispatchers.Default) {
                            try {
                                trailManager.prepare().getOrThrow()
                                trailManager.commit()
                                if (sender is Player) {
                                    if (sender.isOnline) {
                                        regionTaskScheduler.runAtEntity(sender, Runnable {
                                            messageService.send(sender, TrailMessages.RELOADED)
                                        })
                                    }
                                } else {
                                    messageService.send(sender, TrailMessages.RELOADED)
                                }
                            } catch (e: Exception) {
                                if (sender is Player) {
                                    if (sender.isOnline) {
                                        regionTaskScheduler.runAtEntity(sender, Runnable {
                                            messageService.sendRaw(sender, "<red>Error reloading trails: ${e.message}</red>")
                                        })
                                    }
                                } else {
                                    messageService.sendRaw(sender, "<red>Error reloading trails: ${e.message}</red>")
                                }
                            }
                        }
                    }
                }
        )

        // 4. /core trail set <player> <trailId> (Administración: Forzar estela a un jugador)
        manager.command(
            manager.commandBuilder("core")
                .literal("trail")
                .literal("set")
                .required("target", playerParser())
                .required("trailId", stringParser())
                .permission("core.trail.admin")
                .handler { context ->
                    val sender = context.sender().sender
                    val target = context.get<Player>("target")
                    val trailId = context.get<String>("trailId").lowercase()

                    val config = trailManager.trails[trailId]
                    if (config == null) {
                        messageService.send(sender, TrailMessages.NOT_FOUND, PlaceholderContext.of("id" to trailId))
                        return@handler
                    }

                    trailManager.savePlayerTrail(target.uniqueId, trailId).thenRun {
                        if (sender is Player) {
                            if (sender.isOnline) {
                                regionTaskScheduler.runAtEntity(sender, Runnable {
                                    messageService.send(sender, TrailMessages.ADMIN_EQUIPPED_SENDER, PlaceholderContext.of("name" to config.displayName, "target" to target.name))
                                })
                            }
                        } else {
                            messageService.send(sender, TrailMessages.ADMIN_EQUIPPED_SENDER, PlaceholderContext.of("name" to config.displayName, "target" to target.name))
                        }
                        if (target.isOnline) {
                            regionTaskScheduler.runAtEntity(target, Runnable {
                                messageService.send(target, TrailMessages.ADMIN_EQUIPPED_TARGET, PlaceholderContext.of("name" to config.displayName))
                            })
                        }
                    }
                }
        )

        // 5. /core trail clear <player> (Administración: Remover estela a un jugador)
        manager.command(
            manager.commandBuilder("core")
                .literal("trail")
                .literal("clear")
                .required("target", playerParser())
                .permission("core.trail.admin")
                .handler { context ->
                    val sender = context.sender().sender
                    val target = context.get<Player>("target")

                    trailManager.savePlayerTrail(target.uniqueId, null).thenRun {
                        if (sender is Player) {
                            if (sender.isOnline) {
                                regionTaskScheduler.runAtEntity(sender, Runnable {
                                    messageService.send(sender, TrailMessages.ADMIN_CLEARED_SENDER, PlaceholderContext.of("target" to target.name))
                                })
                            }
                        } else {
                            messageService.send(sender, TrailMessages.ADMIN_CLEARED_SENDER, PlaceholderContext.of("target" to target.name))
                        }
                        if (target.isOnline) {
                            regionTaskScheduler.runAtEntity(target, Runnable {
                                messageService.send(target, TrailMessages.ADMIN_CLEARED_TARGET)
                            })
                        }
                    }
                }
        )
    }
}
