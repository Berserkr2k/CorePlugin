package com.github.berserkr2k.coreplugin.infrastructure.regions.command

import com.github.berserkr2k.coreplugin.api.core.lifecycle.ReloadCoordinator
import com.github.berserkr2k.coreplugin.api.core.message.CoreMessages
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.message.PlaceholderContext
import com.github.berserkr2k.coreplugin.infrastructure.regions.RegionConfig
import com.github.berserkr2k.coreplugin.infrastructure.regions.RegionMessages
import com.github.berserkr2k.coreplugin.infrastructure.regions.WorldIndexRegistry
import com.github.berserkr2k.coreplugin.infrastructure.regions.service.RegionManager
import io.papermc.paper.command.brigadier.CommandSourceStack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.incendo.cloud.Command
import org.incendo.cloud.CommandManager
import org.incendo.cloud.context.CommandContext
import org.incendo.cloud.parser.standard.IntegerParser
import org.incendo.cloud.parser.standard.StringParser

internal class RegionAdminCommands(
    private val commandManager: CommandManager<CommandSourceStack>,
    private val regionManager: RegionManager,
    private val messageService: MessageService,
    private val reloadCoordinator: ReloadCoordinator?,
    private val replyOnSenderThread: (CommandSender, () -> Unit) -> Unit
) {
    private val session = regionManager.selectionSession
    private val resolver = regionManager.resolver

    fun register(regionBuilder: Command.Builder<CommandSourceStack>) {
        commandManager.command(
            regionBuilder.literal("create")
                .required("id", StringParser.stringParser())
                .required("priority", IntegerParser.integerParser())
                .handler(::handleCreate)
        )
        commandManager.command(
            regionBuilder.literal("delete")
                .required("id", StringParser.stringParser())
                .handler(::handleDelete)
        )
        commandManager.command(
            regionBuilder.literal("reload")
                .handler(::handleReload)
        )
        commandManager.command(
            regionBuilder.literal("info")
                .optional("id", StringParser.stringParser())
                .handler(::handleInfo)
        )
    }

    private fun handleCreate(context: CommandContext<CommandSourceStack>) {
        val sender = context.sender().sender
        if (sender !is Player) {
            messageService.send(sender, CoreMessages.ONLY_PLAYERS)
            return
        }

        val id = context.get<String>("id").lowercase()
        val priority = context.get<Int>("priority")
        val selection = session.getSelection(sender.uniqueId)
        val pos1 = selection.pos1
        val pos2 = selection.pos2
        if (pos1 == null || pos2 == null) {
            messageService.send(sender, RegionMessages.SELECTION_INCOMPLETE)
            return
        }

        messageService.send(sender, RegionMessages.COMPILING)
        val dto = RegionConfig(
            id = id,
            world = pos1.world.name,
            priority = priority,
            minX = minOf(pos1.blockX, pos2.blockX),
            minY = minOf(pos1.blockY, pos2.blockY),
            minZ = minOf(pos1.blockZ, pos2.blockZ),
            maxX = maxOf(pos1.blockX, pos2.blockX),
            maxY = maxOf(pos1.blockY, pos2.blockY),
            maxZ = maxOf(pos1.blockZ, pos2.blockZ),
            allowFlags = emptyList(),
            denyFlags = DEFAULT_DENY_FLAGS
        )

        regionManager.createPlatformRegion(dto).thenRun {
            replyOnSenderThread(sender) {
                messageService.send(sender, RegionMessages.CREATED, PlaceholderContext.of("id" to id))
            }
        }
    }

    private fun handleDelete(context: CommandContext<CommandSourceStack>) {
        val sender = context.sender().sender
        val id = context.get<String>("id").lowercase()

        regionManager.removePlatformRegion(id).thenAccept { success ->
            replyOnSenderThread(sender) {
                val key = if (success) RegionMessages.DELETED else RegionMessages.REGION_NOT_FOUND
                messageService.send(sender, key, PlaceholderContext.of("id" to id))
            }
        }
    }

    private fun handleReload(context: CommandContext<CommandSourceStack>) {
        val sender = context.sender().sender
        @Suppress("OPT_IN_USAGE")
        GlobalScope.launch(Dispatchers.Default) {
            try {
                if (reloadCoordinator != null) {
                    reloadCoordinator.reloadFeature("regions")
                } else {
                    regionManager.prepare().getOrThrow()
                    regionManager.commit()
                }
                replyOnSenderThread(sender) {
                    messageService.send(sender, RegionMessages.RELOADED)
                }
            } catch (e: Exception) {
                replyOnSenderThread(sender) {
                    messageService.sendRaw(sender, "<red>Error reloading regions: ${e.message}</red>")
                }
            }
        }
    }

    private fun handleInfo(context: CommandContext<CommandSourceStack>) {
        val sender = context.sender().sender
        val idOpt = context.optional<String>("id")
        val dto = resolveInfoTarget(sender, idOpt.orElse(null)) ?: return

        messageService.send(
            sender,
            RegionMessages.REGION_INFO,
            PlaceholderContext.of(
                "id" to dto.id,
                "priority" to dto.priority.toString(),
                "world" to dto.world,
                "min_x" to dto.minX.toString(),
                "min_y" to dto.minY.toString(),
                "min_z" to dto.minZ.toString(),
                "max_x" to dto.maxX.toString(),
                "max_y" to dto.maxY.toString(),
                "max_z" to dto.maxZ.toString(),
                "allow_flags" to dto.allowFlags.joinToString(", ").ifEmpty { "Ninguna" },
                "deny_flags" to dto.denyFlags.joinToString(", ").ifEmpty { "Ninguna" }
            )
        )
    }

    private fun resolveInfoTarget(sender: CommandSender, id: String?): RegionConfig? {
        if (id != null) {
            val dto = regionManager.getRegionDTO(id.lowercase())
            if (dto == null) {
                messageService.send(sender, RegionMessages.REGION_NOT_FOUND, PlaceholderContext.of("id" to id))
            }
            return dto
        }
        if (sender !is Player) {
            messageService.send(sender, RegionMessages.CONSOLE_ONLY_ID)
            return null
        }
        val loc = sender.location
        val worldIndex = WorldIndexRegistry.getIndex(loc.world.uid)
        val active = resolver.resolveActiveRegions(worldIndex, loc.blockX, loc.blockY, loc.blockZ)
        val dto = active.maxByOrNull { it.priority }?.let { regionManager.getRegionDTO(it.id) }
        if (dto == null) {
            messageService.send(sender, RegionMessages.NOT_IN_REGION)
        }
        return dto
    }

    companion object {
        private val DEFAULT_DENY_FLAGS = listOf(
            "build", "use", "interact", "pvp", "vehicle-place", "vehicle-destroy",
            "tnt", "creeper-explosion", "ghast-fireball", "other-explosion",
            "enderman-grief", "fire-spread", "lava-fire"
        )
    }
}
