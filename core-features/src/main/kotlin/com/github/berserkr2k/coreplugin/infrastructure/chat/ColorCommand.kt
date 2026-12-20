package com.github.berserkr2k.coreplugin.infrastructure.chat

import io.papermc.paper.command.brigadier.CommandSourceStack
import com.github.berserkr2k.coreplugin.common.ColorUtility
import com.github.berserkr2k.coreplugin.api.framework.menu.*
import com.github.berserkr2k.coreplugin.api.framework.item.*
import com.github.berserkr2k.coreplugin.api.config.ItemConfig
import com.github.berserkr2k.coreplugin.api.core.user.ProfileRegistry
import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.message.CoreMessages
import com.github.berserkr2k.coreplugin.api.core.message.PlaceholderContext
import com.github.berserkr2k.coreplugin.infrastructure.chat.ChatMessages
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.incendo.cloud.CommandManager
import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler

class ColorCommand(
    private val plugin: Plugin,
    private val manager: CommandManager<CommandSourceStack>,
    private val profileRegistry: ProfileRegistry,
    private val chatModule: ChatModule,
    private val messageService: MessageService,
    private val menuService: MenuService,
    private val itemBuilderFactory: ItemBuilderFactory,
    private val regionTaskScheduler: RegionTaskScheduler,
    private val rankResolver: com.github.berserkr2k.coreplugin.api.core.rank.RankResolver? = null
) {

    init {
        manager.command(
            manager.commandBuilder("color")
                .permission("core.chat.color.use")
                .handler { context ->
                    val sender = context.sender().sender
                    if (sender !is Player) {
                        messageService.send(sender, CoreMessages.ONLY_PLAYERS)
                        return@handler
                     }

                     openColorMenu(sender)
                }
        )
    }

    private fun openColorMenu(player: Player) {
        val profile = profileRegistry.getProfile(player.uniqueId)
        if (profile == null) {
            messageService.send(player, ChatMessages.CHAT_PROFILE_ERROR)
            return
        }
        val chatData = profile.getOrDefault(ChatProfileData.TYPE) { ChatProfileData() }

        val menuTitle = ColorUtility.parse(chatModule.colorMenuConfig.title)
        val builder = menuService.createBuilder()
            .title(menuTitle)
            .slots(chatModule.colorMenuConfig.size)

        // 1. Relleno de fondo si está activo
        if (chatModule.colorMenuConfig.filler.enabled) {
            val fillerItem = itemBuilderFactory.create(chatModule.colorMenuConfig.filler.item).build()
            val fillerButton = Button.builder().icon(fillerItem).build()
            builder.fill(fillerButton)
        }

        // 2. Registrar ítems de color
        for (option in chatModule.colorMenuConfig.colors) {
            val hasPerm = player.hasPermission("core.chat.color.${option.id}") || player.hasPermission("core.chat.color.all")
            val isActive = chatData.chatColor == option.format

            val materialEnum = Material.matchMaterial(option.material) ?: Material.STONE

            val loreLines = mutableListOf<String>()
            if (isActive) {
                loreLines.add(" ")
                loreLines.add(messageService.getRawTemplate(ChatMessages.GUI_COLOR_EQUIPPED))
                loreLines.add(messageService.getRawTemplate(ChatMessages.GUI_COLOR_EQUIPPED_LORE))
            } else if (hasPerm) {
                loreLines.add(messageService.getRawTemplate(ChatMessages.GUI_COLOR_SELECT))
            } else {
                loreLines.add(messageService.getRawTemplate(ChatMessages.GUI_COLOR_LOCKED))
                val permission = "core.chat.color.${option.id}"
                val requiredRank = rankResolver?.getRequiredRank(permission) ?: "VIP"
                val rawLockedLore = messageService.getRawTemplate(ChatMessages.GUI_COLOR_LOCKED_LORE)
                loreLines.add(
                    rawLockedLore
                        .replace("<permission>", permission)
                        .replace("<required_rank>", requiredRank)
                        .replace("<id>", option.id)
                )
            }

            val item = itemBuilderFactory.create(materialEnum)
                .name(ColorUtility.parse(option.displayName))
                .lore(loreLines.map { ColorUtility.parse(it) })
                .apply {
                    if (isActive) {
                        enchant(org.bukkit.enchantments.Enchantment.UNBREAKING, 1)
                        flag(org.bukkit.inventory.ItemFlag.HIDE_ENCHANTS)
                    }
                }
                .build()

            if (option.slot in 0 until chatModule.colorMenuConfig.size) {
                val btn = Button.builder()
                    .icon(item)
                    .onClick { p ->
                        if (isActive) {
                            p.playSound(p.location, Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 0.5f)
                            return@onClick
                        }

                        if (hasPerm) {
                            chatData.chatColor = option.format
                            profile.markDirty()
                            p.playSound(p.location, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.2f)
                            
                            messageService.send(
                                p,
                                ChatMessages.CHAT_COLOR_CHANGED,
                                PlaceholderContext.of(Placeholder.parsed("color", option.displayName))
                            )
                            
                            // Reabrir regionalmente para refrescar estado en el mismo tick regional
                            regionTaskScheduler.runAtLocation(p.location, Runnable {
                                openColorMenu(p)
                            })
                        } else {
                            p.playSound(p.location, Sound.ENTITY_ITEM_BREAK, 1.0f, 0.8f)
                            messageService.send(p, ChatMessages.CHAT_COLOR_NO_PERMISSION)
                        }
                    }
                    .build()
                builder.button(option.slot, btn)
            }
        }

        // 3. Botón de restablecer
        val isResetActive = chatData.chatColor == null || chatData.chatColor!!.isEmpty()
        val resetSlot = chatModule.colorMenuConfig.resetItemSlot
        
        val finalLore = chatModule.colorMenuConfig.resetItem.lore.toMutableList()
        if (finalLore.isNotEmpty()) {
            val resetActiveMsg = messageService.getRawTemplate(ChatMessages.GUI_COLOR_RESET_ACTIVE)
            val resetClickMsg = messageService.getRawTemplate(ChatMessages.GUI_COLOR_RESET_CLICK)
            finalLore.add(if (isResetActive) resetActiveMsg else resetClickMsg)
        }
        val finalResetItem = itemBuilderFactory.create(chatModule.colorMenuConfig.resetItem)
            .lore(finalLore.map { ColorUtility.parse(it) })
            .build()

        if (resetSlot in 0 until chatModule.colorMenuConfig.size) {
            val resetBtn = Button.builder()
                .icon(finalResetItem)
                .onClick { p ->
                    if (isResetActive) {
                        p.playSound(p.location, Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 0.5f)
                        return@onClick
                    }

                    chatData.chatColor = null
                    profile.markDirty()
                    p.playSound(p.location, Sound.BLOCK_LAVA_EXTINGUISH, 1.0f, 1.5f)
                    messageService.send(p, ChatMessages.CHAT_COLOR_RESET)
                    
                    regionTaskScheduler.runAtLocation(p.location, Runnable {
                        openColorMenu(p)
                    })
                }
                .build()
            builder.button(resetSlot, resetBtn)
        }

        builder.build().open(player)
    }
}
