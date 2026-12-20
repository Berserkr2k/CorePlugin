package com.github.berserkr2k.coreplugin.infrastructure.user

import com.github.berserkr2k.coreplugin.api.core.message.CoreMessages
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.state.PlayerStateService
import com.github.berserkr2k.coreplugin.api.text.ColorUtility
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.AsyncPlayerPreLoginEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.Plugin

class UserProfileListener(
    private val plugin: Plugin,
    private val profileRegistry: ProfileRegistry,
    private val stateService: PlayerStateService,
    private val messageService: MessageService
) : Listener {

    @EventHandler
    fun onPreLogin(event: AsyncPlayerPreLoginEvent) {
        val uuid = event.uniqueId
        val name = event.name

        var attempts = 0
        while (profileRegistry.isSyncLocked(uuid)) {
            attempts++
            if (attempts >= 50) {
                plugin.logger.warning("⚠️ Se expiró por tiempo límite el bloqueo de sincronización para $name ($uuid).")
                break
            }
            try {
                Thread.sleep(100)
            } catch (_: InterruptedException) {
                break
            }
        }

        try {
            profileRegistry.loadProfile(uuid, name).join()
        } catch (e: Exception) {
            plugin.logger.severe("❌ Fallo crítico al cargar el perfil de usuario para $name ($uuid): ${e.message}")
            val rawMsg = messageService.getRawTemplate(CoreMessages.PROFILE_LOAD_ERROR)
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, ColorUtility.parse(rawMsg))
        }
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        val player = event.player
        val uuid = player.uniqueId

        try {
            profileRegistry.unloadAndSave(uuid).join()
        } catch (e: Exception) {
            plugin.logger.severe("❌ Error al guardar perfil de salida para ${player.name}: ${e.message}")
        } finally {
            stateService.removeContainers(uuid)
        }
    }
}
