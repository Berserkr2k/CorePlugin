package com.github.berserkr2k.coreplugin.infrastructure.economy

import com.github.berserkr2k.coreplugin.api.core.message.MessageKey
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.message.PlaceholderContext
import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler
import com.github.berserkr2k.coreplugin.common.TransactionLockManager
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.incendo.cloud.CommandManager
import org.incendo.cloud.context.CommandContext
import org.incendo.cloud.parser.standard.StringParser.stringParser
import java.math.BigDecimal
import java.math.RoundingMode

internal class EconomyPayCommand(
    private val manager: CommandManager<CommandSourceStack>,
    private val economyService: EconomyService,
    private val messageService: MessageService,
    private val regionTaskScheduler: RegionTaskScheduler
) {

    fun register() {
        manager.command(
            manager.commandBuilder("pay")
                .required("player", stringParser())
                .required("amount", stringParser())
                .optional("currency", stringParser())
                .permission("core.economy.pay")
                .handler(::handlePay)
        )
    }

    private fun handlePay(context: CommandContext<CommandSourceStack>) {
        val sender = context.sender().sender as? Player ?: run {
            send(context.sender().sender, EconomyMessages.ONLY_PLAYERS_PAY)
            return
        }

        val targetName = context.get<String>("player")
        val amountStr = context.get<String>("amount")
        val currencyId = context.optional<String>("currency").orElse("credits")

        val currency = economyService.currencies[currencyId] ?: run {
            send(sender, EconomyMessages.CURRENCY_NOT_FOUND, "currency" to currencyId)
            return
        }
        if (!currency.p2pEnabled) {
            send(sender, EconomyMessages.P2P_DISABLED)
            return
        }

        val amount = parseScaledAmount(sender, currency, amountStr) ?: return
        val targetPlayer = resolveValidTarget(sender, targetName) ?: return

        executeP2PTransfer(sender, targetPlayer, currency, amount)
    }

    private fun parseScaledAmount(sender: Player, currency: CurrencyConfig, amountStr: String): BigDecimal? {
        val rawAmount = economyService.parseShorthand(amountStr)
        if (rawAmount == null || rawAmount <= BigDecimal.ZERO) {
            send(sender, EconomyMessages.INVALID_AMOUNT)
            return null
        }

        val scale = if (currency.isDecimal) currency.maxDecimal?.length ?: 2 else 0
        val amount = rawAmount.setScale(scale, RoundingMode.HALF_UP)

        val minTransfer = BigDecimal(currency.minTransfer)
        if (amount < minTransfer) {
            val formattedMin = economyService.formatBalance(currency.id, minTransfer)
            send(sender, EconomyMessages.MIN_TRANSFER, "min_transfer" to formattedMin)
            return null
        }
        return amount
    }

    private fun resolveValidTarget(sender: Player, targetName: String): Player? {
        val targetPlayer = Bukkit.getPlayer(targetName)
        if (targetPlayer == null || !targetPlayer.isOnline) {
            send(sender, EconomyMessages.TARGET_OFFLINE)
            return null
        }
        if (targetPlayer.uniqueId == sender.uniqueId) {
            send(sender, EconomyMessages.CANNOT_PAY_SELF)
            return null
        }
        return targetPlayer
    }

    private fun executeP2PTransfer(
        sender: Player,
        targetPlayer: Player,
        currency: CurrencyConfig,
        amount: BigDecimal
    ) {
        if (!TransactionLockManager.acquire(sender.uniqueId)) {
            send(sender, EconomyMessages.TRANSACTION_IN_PROGRESS_SELF)
            return
        }
        if (!TransactionLockManager.acquire(targetPlayer.uniqueId)) {
            TransactionLockManager.release(sender.uniqueId)
            send(sender, EconomyMessages.TRANSACTION_IN_PROGRESS_TARGET)
            return
        }

        economyService.transferP2P(sender.uniqueId, targetPlayer.uniqueId, currency.id, amount).thenAccept { success ->
            val formatted = economyService.formatBalance(currency.id, amount)
            notifyParticipant(sender) {
                if (success) {
                    send(sender, EconomyMessages.PAY_SUCCESS_SENDER, "amount" to formatted, "target" to targetPlayer.name)
                } else {
                    send(sender, EconomyMessages.PAY_FAILED)
                }
            }
            notifyParticipant(targetPlayer) {
                if (success) {
                    send(targetPlayer, EconomyMessages.PAY_SUCCESS_RECEIVER, "amount" to formatted, "sender" to sender.name)
                }
            }
        }
    }

    private fun notifyParticipant(player: Player, action: () -> Unit) {
        if (!player.isOnline) {
            TransactionLockManager.release(player.uniqueId)
            return
        }
        regionTaskScheduler.runAtLocation(player.location, Runnable {
            action()
            TransactionLockManager.release(player.uniqueId)
        })
    }

    private fun send(sender: CommandSender, key: MessageKey, vararg placeholders: Pair<String, String>) {
        messageService.send(sender, key, PlaceholderContext.of(*placeholders))
    }
}
