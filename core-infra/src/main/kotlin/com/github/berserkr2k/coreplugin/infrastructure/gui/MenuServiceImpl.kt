package com.github.berserkr2k.coreplugin.infrastructure.gui

import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory
import com.github.berserkr2k.coreplugin.api.framework.menu.Button
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuBuilder
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuService
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuSession
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

class MenuServiceImpl(
    private val plugin: Plugin,
    private val itemBuilderFactory: ItemBuilderFactory,
    private val messageService: MessageService
) : MenuService {
    init {
        Button.setFactory { ButtonBuilderImpl() }
    }

    override fun createBuilder(): MenuBuilder = MenuBuilderImpl(plugin, itemBuilderFactory, messageService)

    override fun getSession(player: Player): MenuSession? = MenuManager.getSession(player)
}
