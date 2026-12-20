package com.github.berserkr2k.coreplugin.api.framework.menu

import org.bukkit.entity.Player

interface MenuService {
    fun createBuilder(): MenuBuilder
    fun getSession(player: Player): MenuSession?
}
