package com.github.berserkr2k.coreplugin.infrastructure.placeholder

import com.github.berserkr2k.coreplugin.api.core.placeholder.PlaceholderService
import com.github.berserkr2k.coreplugin.api.text.ColorUtility
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.entity.Player

class PlaceholderServiceImpl : PlaceholderService {

    private val isPapiEnabled = Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")

    override fun parseLegacyStringSecurely(player: Player, text: String): Component {
        val resolvedText = parsePlaceholder(player, text)
        return ColorUtility.parse(resolvedText)
    }

    override fun parsePlaceholder(player: Player, text: String): String {
        return if (isPapiEnabled) {
            PapiHook.setPlaceholders(player, text)
        } else {
            text.replace("%player_name%", player.name)
                .replace("%player_displayname%", player.name)
        }
    }

    private object PapiHook {
        fun setPlaceholders(player: Player, text: String): String {
            return me.clip.placeholderapi.PlaceholderAPI.setPlaceholders(player, text)
        }
    }
}
