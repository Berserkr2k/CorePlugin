package com.github.berserkr2k.coreplugin.infrastructure.commands

import com.github.berserkr2k.coreplugin.api.framework.command.CommandService
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.incendo.cloud.CommandManager

class CommandServiceImpl(
    override val manager: CommandManager<CommandSourceStack>
) : CommandService
