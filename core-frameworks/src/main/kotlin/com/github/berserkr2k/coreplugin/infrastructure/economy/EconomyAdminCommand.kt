package com.github.berserkr2k.coreplugin.infrastructure.economy

import com.github.berserkr2k.coreplugin.api.core.message.MessageKey
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.message.PlaceholderContext
import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler
import com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler
import com.github.berserkr2k.coreplugin.common.FancyLogger
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.incendo.cloud.CommandManager
import org.incendo.cloud.context.CommandContext
import org.incendo.cloud.parser.standard.StringParser.stringParser
import java.math.BigDecimal
import java.util.UUID

internal class EconomyAdminCommand(
    private val manager: CommandManager<CommandSourceStack>,
    private val economyService: EconomyService,
    private val messageService: MessageService,
    private val taskScheduler: TaskScheduler,
    private val regionTaskScheduler: RegionTaskScheduler
) {

    private enum class AdminOp(
        val literal: String,
        val dbType: String,
        val senderOk: MessageKey,
        val senderFail: MessageKey,
        val receiverOk: MessageKey,
        val allowZero: Boolean
    ) {
        GIVE(
            literal = "give",
            dbType = "ADMIN_GIVE",
            senderOk = EconomyMessages.ECO_GIVE_SENDER,
            senderFail = EconomyMessages.ECO_GIVE_FAILED,
            receiverOk = EconomyMessages.ECO_GIVE_RECEIVER,
            allowZero = false
        ),
        TAKE(
            literal = "take",
            dbType = "ADMIN_TAKE",
            senderOk = EconomyMessages.ECO_TAKE_SENDER,
            senderFail = EconomyMessages.ECO_TAKE_FAILED,
            receiverOk = EconomyMessages.ECO_TAKE_RECEIVER,
            allowZero = false
        ),
        SET(
            literal = "set",
            dbType = "ADMIN_SET",
            senderOk = EconomyMessages.ECO_SET_SENDER,
            senderFail = EconomyMessages.ECO_SET_FAILED,
            receiverOk = EconomyMessages.ECO_SET_RECEIVER,
            allowZero = true
        )
    }

    fun register() {
        val ecoBuilder = manager.commandBuilder("eco")
            .permission("core.economy.admin")

        AdminOp.entries.forEach { op ->
            manager.command(
                ecoBuilder.literal(op.literal)
                    .required("player", stringParser())
                    .required("amount", stringParser())
                    .required("currency", stringParser())
                    .handler { context -> handleAdminOp(context, op) }
            )
        }
    }

    private fun handleAdminOp(context: CommandContext<CommandSourceStack>, op: AdminOp) {
        val sender = context.sender().sender
        val targetName = context.get<String>("player")
        val amountStr = context.get<String>("amount")
        val currencyId = context.get<String>("currency")

        val currency = economyService.currencies[currencyId] ?: run {
            send(sender, EconomyMessages.CURRENCY_NOT_FOUND, "currency" to currencyId)
            return
        }

        val amount = economyService.parseShorthand(amountStr)
        val isInvalid = amount == null || if (op.allowZero) amount < BigDecimal.ZERO else amount <= BigDecimal.ZERO
        if (isInvalid) {
            send(sender, EconomyMessages.INVALID_ADMIN_AMOUNT)
            return
        }

        val targetPlayer = Bukkit.getPlayer(targetName)
        val uuid = targetPlayer?.uniqueId ?: Bukkit.getOfflinePlayer(targetName).uniqueId
        dispatchOperation(sender, targetPlayer, uuid, targetName, currency, amount, op)
    }

    private fun dispatchOperation(
        sender: CommandSender,
        targetPlayer: Player?,
        uuid: UUID,
        targetName: String,
        currency: CurrencyConfig,
        amount: BigDecimal,
        op: AdminOp
    ) {
        if (op == AdminOp.SET) {
            taskScheduler.runAsync {
                val diff = amount.subtract(economyService.getBalance(uuid, currency.id))
                economyService.modifyBalance(uuid, currency.id, diff, op.dbType).thenAccept { success ->
                    notifyAdminResult(sender, targetPlayer, targetName, currency, amount, op, success)
                }
            }
            return
        }

        val delta = if (op == AdminOp.TAKE) amount.negate() else amount
        economyService.modifyBalance(uuid, currency.id, delta, op.dbType).thenAccept { success ->
            notifyAdminResult(sender, targetPlayer, targetName, currency, amount, op, success)
        }
    }

    private fun notifyAdminResult(
        sender: CommandSender,
        targetPlayer: Player?,
        targetName: String,
        currency: CurrencyConfig,
        amount: BigDecimal,
        op: AdminOp,
        success: Boolean
    ) {
        val formatted = economyService.formatBalance(currency.id, amount)
        val sendSenderFeedback = {
            if (success) {
                send(sender, op.senderOk, "amount" to formatted, "target" to targetName)
                FancyLogger.logAdminAction("ECONOMY", formatAdminLog(op, sender.name, targetName, formatted))
            } else {
                send(sender, op.senderFail)
            }
        }

        if (sender is Player) {
            if (sender.isOnline) {
                regionTaskScheduler.runAtLocation(sender.location, Runnable { sendSenderFeedback() })
            }
        } else {
            sendSenderFeedback()
        }

        if (success && targetPlayer != null && targetPlayer.isOnline) {
            regionTaskScheduler.runAtLocation(targetPlayer.location, Runnable {
                send(targetPlayer, op.receiverOk, "amount" to formatted)
            })
        }
    }

    private fun formatAdminLog(op: AdminOp, actor: String, target: String, formatted: String): String = when (op) {
        AdminOp.GIVE -> "El administrador $actor ha dado $formatted a $target."
        AdminOp.TAKE -> "El administrador $actor ha retirado $formatted a $target."
        AdminOp.SET -> "El administrador $actor ha establecido el saldo de $target en $formatted."
    }

    private fun send(sender: CommandSender, key: MessageKey, vararg placeholders: Pair<String, String>) {
        messageService.send(sender, key, PlaceholderContext.of(*placeholders))
    }
}
