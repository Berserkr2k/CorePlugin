package com.github.berserkr2k.coreplugin.infrastructure.economy

import com.github.berserkr2k.coreplugin.api.core.message.MessageKey
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.message.PlaceholderContext
import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler
import com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.incendo.cloud.CommandManager
import org.incendo.cloud.parser.standard.StringParser.stringParser
import java.util.UUID

class WalletCommand(
    private val plugin: Plugin,
    private val manager: CommandManager<CommandSourceStack>,
    private val economyService: EconomyService,
    private val messageService: MessageService,
    private val taskScheduler: TaskScheduler,
    private val regionTaskScheduler: RegionTaskScheduler
) {

    init {
        registerWalletCommands()
        EconomyPayCommand(manager, economyService, messageService, regionTaskScheduler).register()
        EconomyAdminCommand(manager, economyService, messageService, taskScheduler, regionTaskScheduler).register()
        registerDynamicCurrencyCommands()
    }

    private fun send(sender: CommandSender, key: MessageKey, vararg placeholders: Pair<String, String>) {
        messageService.send(sender, key, PlaceholderContext.of(*placeholders))
    }

    private fun resolveOfflineTarget(targetName: String): Pair<UUID, String> {
        val targetPlayer = Bukkit.getPlayer(targetName)
        if (targetPlayer != null) {
            return targetPlayer.uniqueId to targetPlayer.name
        }
        val targetOffline = Bukkit.getOfflinePlayer(targetName)
        return targetOffline.uniqueId to (targetOffline.name ?: targetName)
    }

    private fun registerWalletCommands() {
        val walletBuilder = manager.commandBuilder("wallet")
            .optional("player", stringParser())
            .permission("core.economy.wallet")
            .handler { context ->
                val sender = context.sender().sender
                val targetName = context.optional<String>("player").orElse(null)

                if (targetName != null) {
                    if (!sender.hasPermission("core.economy.wallet.other")) {
                        send(sender, EconomyMessages.NO_PERMISSION_OTHER)
                        return@handler
                    }
                    val (uuid, name) = resolveOfflineTarget(targetName)
                    showWallet(sender, uuid, name)
                } else {
                    if (sender !is Player) {
                        send(sender, EconomyMessages.USAGE_WALLET)
                        return@handler
                    }
                    showWallet(sender, sender.uniqueId, sender.name)
                }
            }

        manager.command(walletBuilder)
        manager.command(
            manager.commandBuilder("bal")
                .optional("player", stringParser())
                .permission("core.economy.wallet")
                .handler(walletBuilder.handler())
        )
    }

    private fun showWallet(sender: CommandSender, uuid: UUID, targetName: String) {
        taskScheduler.runAsync {
            val headerTemplate = messageService.getRawTemplate(EconomyMessages.WALLET_HEADER)
            val builder = StringBuilder(headerTemplate.replace("<top_id>", targetName))
            var hasAny = false

            for (currency in economyService.currencies.values) {
                if (currency.permissionRequired != null && !sender.hasPermission(currency.permissionRequired)) {
                    continue
                }
                val bal = economyService.getBalance(uuid, currency.id)
                val formatted = economyService.formatBalance(currency.id, bal)
                val lineTemplate = messageService.getRawTemplate(EconomyMessages.WALLET_LINE)
                val resolvedLine = lineTemplate
                    .replace("<display_name>", currency.displayName)
                    .replace("<balance>", formatted)
                builder.append(resolvedLine).append("\n")
                hasAny = true
            }

            if (!hasAny) {
                send(sender, EconomyMessages.NO_PERMISSION_VIEW)
            } else {
                messageService.sendRaw(sender, builder.toString().trimEnd())
            }
        }
    }

    private fun registerDynamicCurrencyCommands() {
        for (currency in economyService.currencies.values) {
            for (alias in currency.commands) {
                manager.command(
                    manager.commandBuilder(alias)
                        .optional("player", stringParser())
                        .permission("core.economy.wallet")
                        .handler { context ->
                            val sender = context.sender().sender
                            val targetName = context.optional<String>("player").orElse(null)

                            if (targetName != null) {
                                if (!sender.hasPermission("core.economy.wallet.other")) {
                                    send(sender, EconomyMessages.ALIAS_NO_PERMISSION_OTHER)
                                    return@handler
                                }
                                val (uuid, name) = resolveOfflineTarget(targetName)
                                showSingleBalance(sender, uuid, name, currency)
                            } else {
                                if (sender !is Player) {
                                    send(sender, EconomyMessages.ALIAS_USAGE, "alias" to alias)
                                    return@handler
                                }
                                showSingleBalance(sender, sender.uniqueId, sender.name, currency)
                            }
                        }
                )
            }
        }
    }

    private fun showSingleBalance(sender: CommandSender, uuid: UUID, targetName: String, currency: CurrencyConfig) {
        if (currency.permissionRequired != null && !sender.hasPermission(currency.permissionRequired)) {
            send(sender, EconomyMessages.NO_PERMISSION_CURRENCY)
            return
        }
        taskScheduler.runAsync {
            val bal = economyService.getBalance(uuid, currency.id)
            val formatted = economyService.formatBalance(currency.id, bal)
            send(sender, EconomyMessages.BALANCE_DISPLAY, "player" to targetName, "currency" to currency.displayName, "amount" to formatted)
        }
    }
}
