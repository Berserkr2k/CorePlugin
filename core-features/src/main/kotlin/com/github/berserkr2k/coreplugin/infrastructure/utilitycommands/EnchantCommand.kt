package com.github.berserkr2k.coreplugin.infrastructure.utilitycommands

import io.papermc.paper.command.brigadier.CommandSourceStack
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.message.PlaceholderContext
import io.papermc.paper.registry.RegistryAccess
import io.papermc.paper.registry.RegistryKey
import org.bukkit.NamespacedKey
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.incendo.cloud.CommandManager
import org.incendo.cloud.parser.standard.IntegerParser.integerParser
import org.incendo.cloud.parser.standard.StringParser.greedyStringParser
import org.incendo.cloud.parser.standard.StringParser.stringParser
import org.incendo.cloud.component.CommandComponent
import org.incendo.cloud.suggestion.SuggestionProvider
import org.incendo.cloud.suggestion.Suggestion

class EnchantCommand(
    private val plugin: Plugin,
    private val manager: CommandManager<CommandSourceStack>,
    private val messageService: MessageService
) {
    private val enchantmentRegistry = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT)

    init {
        val enchantBuilder = manager.commandBuilder("enchant")
            .permission("core.utility.enchant")

        // 1. /enchant clear
        manager.command(
            enchantBuilder.literal("clear")
                .handler { context ->
                    val sender = context.sender().sender
                    if (sender !is Player) {
                        messageService.send(sender, UtilityMessages.ONLY_PLAYERS)
                        return@handler
                    }
                    val item = sender.inventory.itemInMainHand
                    if (item.type.isAir) {
                        messageService.send(sender, UtilityMessages.ENCHANT_NO_ITEM)
                        return@handler
                    }
                    val meta = item.itemMeta ?: return@handler
                    meta.enchants.keys.forEach { meta.removeEnchant(it) }
                    item.itemMeta = meta
                    messageService.send(sender, UtilityMessages.ENCHANT_CLEAR_SUCCESS)
                }
        )

        // 2. /enchant max
        manager.command(
            enchantBuilder.literal("max")
                .handler { context ->
                    val sender = context.sender().sender
                    if (sender !is Player) {
                        messageService.send(sender, UtilityMessages.ONLY_PLAYERS)
                        return@handler
                    }
                    val item = sender.inventory.itemInMainHand
                    if (item.type.isAir) {
                        messageService.send(sender, UtilityMessages.ENCHANT_NO_ITEM)
                        return@handler
                    }
                    val meta = item.itemMeta ?: return@handler
                    for (enchant in enchantmentRegistry) {
                        if (enchant.canEnchantItem(item)) {
                            meta.addEnchant(enchant, enchant.maxLevel, true)
                        }
                    }
                    item.itemMeta = meta
                    messageService.send(sender, UtilityMessages.ENCHANT_MAX_SUCCESS)
                }
        )

        // Component for /enchant remove <enchantment>
        val enchantmentComponent = CommandComponent.builder<CommandSourceStack, String>()
            .name("enchantment")
            .parser(stringParser())
            .suggestionProvider(SuggestionProvider.blocking { _, _ ->
                enchantmentRegistry.map { Suggestion.suggestion(it.key.key) }
            })
            .required()
            .build()

        // 3. /enchant remove <enchantment>
        manager.command(
            enchantBuilder.literal("remove")
                .argument(enchantmentComponent)
                .handler { context ->
                    val sender = context.sender().sender
                    if (sender !is Player) {
                        messageService.send(sender, UtilityMessages.ONLY_PLAYERS)
                        return@handler
                    }
                    val item = sender.inventory.itemInMainHand
                    if (item.type.isAir) {
                        messageService.send(sender, UtilityMessages.ENCHANT_NO_ITEM)
                        return@handler
                    }
                    val enchantName = context.get<String>("enchantment")
                    val enchantment = resolveEnchantment(enchantName)
                    if (enchantment == null) {
                        messageService.send(sender, UtilityMessages.ENCHANT_NOT_FOUND, PlaceholderContext.of("name" to enchantName))
                        return@handler
                    }
                    val meta = item.itemMeta ?: return@handler
                    if (!meta.hasEnchant(enchantment)) {
                        messageService.send(sender, UtilityMessages.ENCHANT_NOT_FOUND, PlaceholderContext.of("name" to enchantName))
                        return@handler
                    }
                    meta.removeEnchant(enchantment)
                    item.itemMeta = meta
                    messageService.send(sender, UtilityMessages.ENCHANT_REMOVE_SUCCESS, PlaceholderContext.of("enchantment" to enchantment.key.key))
                }
        )

        // 4. /enchant all <level>
        manager.command(
            enchantBuilder.literal("all")
                .required("level", integerParser(0))
                .handler { context ->
                    val sender = context.sender().sender
                    if (sender !is Player) {
                        messageService.send(sender, UtilityMessages.ONLY_PLAYERS)
                        return@handler
                    }
                    val item = sender.inventory.itemInMainHand
                    if (item.type.isAir) {
                        messageService.send(sender, UtilityMessages.ENCHANT_NO_ITEM)
                        return@handler
                    }
                    val level = context.get<Int>("level")
                    val meta = item.itemMeta ?: return@handler
                    for (enchant in enchantmentRegistry) {
                        meta.addEnchant(enchant, level, true)
                    }
                    item.itemMeta = meta
                    messageService.send(sender, UtilityMessages.ENCHANT_ALL_SUCCESS, PlaceholderContext.of("level" to level.toString()))
                }
        )

        // Component for /enchant <args>
        val argsComponent = CommandComponent.builder<CommandSourceStack, String>()
            .name("args")
            .parser(greedyStringParser())
            .suggestionProvider(SuggestionProvider.blocking { _, _ ->
                enchantmentRegistry.map { Suggestion.suggestion(it.key.key) }
            })
            .required()
            .build()

        // 5. /enchant <args> (greedy string for multiple enchantments or single enchantment + level)
        manager.command(
            enchantBuilder
                .argument(argsComponent)
                .handler { context ->
                    val sender = context.sender().sender
                    if (sender !is Player) {
                        messageService.send(sender, UtilityMessages.ONLY_PLAYERS)
                        return@handler
                    }
                    val item = sender.inventory.itemInMainHand
                    if (item.type.isAir) {
                        messageService.send(sender, UtilityMessages.ENCHANT_NO_ITEM)
                        return@handler
                    }
                    val argsStr = context.get<String>("args").trim()
                    val tokens = argsStr.split(Regex("\\s+"))
                    if (tokens.size % 2 != 0) {
                        messageService.send(sender, UtilityMessages.ENCHANT_INVALID_PAIRS)
                        return@handler
                    }
                    val enchantsToApply = mutableListOf<Pair<Enchantment, Int>>()
                    for (i in 0 until tokens.size step 2) {
                        val name = tokens[i]
                        val levelStr = tokens[i+1]
                        val level = levelStr.toIntOrNull()
                        if (level == null || level < 0) {
                            messageService.send(sender, UtilityMessages.ENCHANT_INVALID_LEVEL)
                            return@handler
                        }
                        val enchantment = resolveEnchantment(name)
                        if (enchantment == null) {
                            messageService.send(sender, UtilityMessages.ENCHANT_NOT_FOUND, PlaceholderContext.of("name" to name))
                            return@handler
                        }
                        enchantsToApply.add(enchantment to level)
                    }
                    val meta = item.itemMeta ?: return@handler
                    for ((enchant, level) in enchantsToApply) {
                        meta.addEnchant(enchant, level, true)
                    }
                    item.itemMeta = meta
                    val details = enchantsToApply.joinToString(", ") { "${it.first.key.key} ${it.second}" }
                    messageService.send(sender, UtilityMessages.ENCHANT_SUCCESS, PlaceholderContext.of("details" to details))
                }
        )
    }

    private fun resolveEnchantment(input: String): Enchantment? {
        val clean = input.lowercase().replace(" ", "_").replace("-", "_")
        
        val aliasMap = mapOf(
            "sharp" to "sharpness",
            "damage" to "sharpness",
            "durable" to "unbreaking",
            "eff" to "efficiency",
            "silk" to "silk_touch",
            "prot" to "protection",
            "fireprot" to "fire_protection",
            "feather" to "feather_falling",
            "falling" to "feather_falling",
            "blastprot" to "blast_protection",
            "projprot" to "projectile_protection",
            "aqua" to "aqua_affinity",
            "depth" to "depth_strider",
            "frost" to "frost_walker",
            "swift" to "swift_sneak",
            "kb" to "knockback",
            "fireaspect" to "fire_aspect",
            "loot" to "looting",
            "sweeping" to "sweeping_edge",
            "inf" to "infinity",
            "luck" to "luck_of_the_sea",
            "quick" to "quick_charge",
            "bane" to "bane_of_arthropods"
        )
        val target = aliasMap[clean] ?: clean

        val key = try {
            if (target.contains(":")) {
                NamespacedKey.fromString(target)
            } else {
                NamespacedKey.minecraft(target)
            }
        } catch (e: Exception) {
            null
        }
        
        if (key != null) {
            val enchant = enchantmentRegistry.get(key)
            if (enchant != null) return enchant
        }

        for (enchant in enchantmentRegistry) {
            val nameKey = enchant.key.key.lowercase()
            if (nameKey == target || nameKey.replace("_", "") == target.replace("_", "")) {
                return enchant
            }
        }
        return null
    }
}
