package com.github.berserkr2k.coreplugin.api.framework.command

import io.papermc.paper.command.brigadier.CommandSourceStack
import org.incendo.cloud.CommandManager

interface CommandService {
    val manager: CommandManager<CommandSourceStack>
}
