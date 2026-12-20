package com.github.berserkr2k.coreplugin.infrastructure.regions.command

import com.github.berserkr2k.coreplugin.api.core.lifecycle.ReloadCoordinator
import com.github.berserkr2k.coreplugin.api.core.message.CoreMessages
import com.github.berserkr2k.coreplugin.api.core.message.MessageKey
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.message.PlaceholderContext
import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuService
import com.github.berserkr2k.coreplugin.api.protection.permissions.Permissions
import com.github.berserkr2k.coreplugin.infrastructure.regions.RegionMessages
import com.github.berserkr2k.coreplugin.infrastructure.regions.WorldIndexRegistry
import com.github.berserkr2k.coreplugin.infrastructure.regions.gui.RegionFlagEditorGui
import com.github.berserkr2k.coreplugin.infrastructure.regions.service.RegionManager
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.incendo.cloud.Command
import org.incendo.cloud.CommandManager
import org.incendo.cloud.context.CommandContext
import org.incendo.cloud.parser.standard.StringParser

class RegionCommand(
    private val plugin: Plugin,
    private val commandManager: CommandManager<CommandSourceStack>,
    private val regionManager: RegionManager,
    private val messageService: MessageService,
    private val regionTaskScheduler: RegionTaskScheduler,
    private val menuService: MenuService,
    private val itemBuilderFactory: ItemBuilderFactory,
    private val reloadCoordinator: ReloadCoordinator?
) {
    private val session = regionManager.selectionSession
    private val resolver = regionManager.resolver

    init {
        val regionBuilder = commandManager.commandBuilder("region")
            .permission(Permissions.REGION_SETUP)

        registerSelectionCommands(regionBuilder)
        RegionAdminCommands(
            commandManager = commandManager,
            regionManager = regionManager,
            messageService = messageService,
            reloadCoordinator = reloadCoordinator,
            replyOnSenderThread = ::replyOnSenderThread
        ).register(regionBuilder)
        registerEditCommands(regionBuilder)
        registerDebugCommands(regionBuilder)
    }

    private fun registerSelectionCommands(regionBuilder: Command.Builder<CommandSourceStack>) {
        val pos1Handler = { context: CommandContext<CommandSourceStack> ->
            setSelectionPoint(context, isPos1 = true, RegionMessages.SELECTION_POS1)
        }
        val pos2Handler = { context: CommandContext<CommandSourceStack> ->
            setSelectionPoint(context, isPos1 = false, RegionMessages.SELECTION_POS2)
        }

        commandManager.command(regionBuilder.literal("pos1").handler(pos1Handler))
        commandManager.command(commandManager.commandBuilder("pos1").permission(Permissions.REGION_SETUP).handler(pos1Handler))
        commandManager.command(regionBuilder.literal("pos2").handler(pos2Handler))
        commandManager.command(commandManager.commandBuilder("pos2").permission(Permissions.REGION_SETUP).handler(pos2Handler))
    }

    private fun setSelectionPoint(context: CommandContext<CommandSourceStack>, isPos1: Boolean, key: MessageKey) {
        val sender = context.sender().sender
        if (sender !is Player) {
            messageService.send(sender, CoreMessages.ONLY_PLAYERS)
            return
        }
        val block = sender.location.block
        val sel = session.getSelection(sender.uniqueId)
        if (isPos1) sel.pos1 = block.location else sel.pos2 = block.location
        messageService.send(
            sender,
            key,
            PlaceholderContext.of(
                "x" to block.x.toString(),
                "y" to block.y.toString(),
                "z" to block.z.toString()
            )
        )
    }

    private fun registerEditCommands(regionBuilder: Command.Builder<CommandSourceStack>) {
        val editHandler = { context: CommandContext<CommandSourceStack> ->
            val sender = context.sender().sender
            if (sender !is Player) {
                messageService.send(sender, CoreMessages.ONLY_PLAYERS)
            } else {
                val id = context.get<String>("id").lowercase()
                if (regionManager.getRegionDTO(id) == null) {
                    messageService.send(sender, RegionMessages.REGION_NOT_FOUND, PlaceholderContext.of("id" to id))
                } else {
                    val gui = RegionFlagEditorGui(plugin, regionManager, regionTaskScheduler, menuService, itemBuilderFactory, messageService)
                    gui.openCategorySelection(sender, id)
                }
            }
        }

        commandManager.command(regionBuilder.literal("flag").required("id", StringParser.stringParser()).handler(editHandler))
        commandManager.command(regionBuilder.literal("edit").required("id", StringParser.stringParser()).handler(editHandler))
    }

    private fun registerDebugCommands(regionBuilder: Command.Builder<CommandSourceStack>) {
        commandManager.command(
            regionBuilder.literal("debug")
                .literal("here")
                .handler { context ->
                    val sender = context.sender().sender
                    if (sender !is Player) {
                        messageService.send(sender, CoreMessages.ONLY_PLAYERS)
                        return@handler
                    }
                    val loc = sender.location
                    val worldIndex = WorldIndexRegistry.getIndex(loc.world.uid)
                    val active = resolver.resolveActiveRegions(worldIndex, loc.blockX, loc.blockY, loc.blockZ)
                    messageService.send(sender, RegionMessages.DEBUG_HERE_HEADER, PlaceholderContext.of("count" to active.size.toString()))
                    for (reg in active) {
                        messageService.send(
                            sender,
                            RegionMessages.DEBUG_HERE_ITEM,
                            PlaceholderContext.of("id" to reg.id, "priority" to reg.priority.toString())
                        )
                    }
                }
        )

        commandManager.command(
            regionBuilder.literal("debug")
                .literal("flags")
                .handler { context ->
                    val sender = context.sender().sender
                    if (sender !is Player) return@handler
                    messageService.send(
                        sender,
                        RegionMessages.DEBUG_FLAGS,
                        PlaceholderContext.of(
                            "bypass" to sender.hasPermission(Permissions.REGION_BYPASS).toString(),
                            "gamemode" to sender.gameMode.name
                        )
                    )
                }
        )
    }

    private fun replyOnSenderThread(sender: CommandSender, block: () -> Unit) {
        if (sender is Player) {
            if (sender.isOnline) {
                regionTaskScheduler.runAtEntity(sender, Runnable { block() })
            }
        } else {
            block()
        }
    }
}
