package com.github.berserkr2k.coreplugin.infrastructure.notification

import com.github.berserkr2k.coreplugin.api.core.notification.NotificationService
import com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler
import com.github.berserkr2k.coreplugin.common.ColorUtility
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.bossbar.BossBar
import net.kyori.adventure.text.Component
import net.kyori.adventure.title.Title
import net.kyori.adventure.util.Ticks
import org.bukkit.Bukkit
import org.bukkit.Sound
import org.bukkit.plugin.Plugin

class NotificationServiceImpl(
    private val plugin: Plugin,
    private val taskScheduler: TaskScheduler
) : NotificationService {

    override fun sendChat(audience: Audience, message: String) {
        audience.sendMessage(ColorUtility.parse(message))
    }

    override fun sendChat(audience: Audience, component: Component) {
        audience.sendMessage(component)
    }

    override fun sendActionBar(audience: Audience, message: String) {
        audience.sendActionBar(ColorUtility.parse(message))
    }

    override fun sendActionBar(audience: Audience, component: Component) {
        audience.sendActionBar(component)
    }

    override fun sendTitle(audience: Audience, title: String, subtitle: String, fadeInTicks: Int, stayTicks: Int, fadeOutTicks: Int) {
        val titleComp = ColorUtility.parse(title)
        val subtitleComp = if (subtitle.isNotEmpty()) ColorUtility.parse(subtitle) else Component.empty()
        sendTitle(audience, titleComp, subtitleComp, fadeInTicks, stayTicks, fadeOutTicks)
    }

    override fun sendTitle(audience: Audience, title: Component, subtitle: Component, fadeInTicks: Int, stayTicks: Int, fadeOutTicks: Int) {
        val times = Title.Times.times(
            Ticks.duration(fadeInTicks.toLong()),
            Ticks.duration(stayTicks.toLong()),
            Ticks.duration(fadeOutTicks.toLong())
        )
        audience.showTitle(Title.title(title, subtitle, times))
    }

    override fun sendBossBar(audience: Audience, message: String, color: BossBar.Color, overlay: BossBar.Overlay, durationSeconds: Int): BossBar {
        return sendBossBar(audience, ColorUtility.parse(message), color, overlay, durationSeconds)
    }

    override fun sendBossBar(audience: Audience, component: Component, color: BossBar.Color, overlay: BossBar.Overlay, durationSeconds: Int): BossBar {
        val bossBar = BossBar.bossBar(component, 1.0f, color, overlay)
        audience.showBossBar(bossBar)
        if (durationSeconds > 0) {
            taskScheduler.runSyncLater({
                audience.hideBossBar(bossBar)
            }, durationSeconds * 20L)
        }
        return bossBar
    }

    override fun playSound(audience: Audience, sound: Sound, volume: Float, pitch: Float) {
        val adventureSound = net.kyori.adventure.sound.Sound.sound(
            org.bukkit.NamespacedKey.minecraft(sound.name().lowercase()),
            net.kyori.adventure.sound.Sound.Source.MASTER,
            volume,
            pitch
        )
        audience.playSound(adventureSound)
    }

    override fun playSound(audience: Audience, soundName: String, volume: Float, pitch: Float) {
        val sound = com.github.berserkr2k.coreplugin.api.core.util.SoundResolver.resolve(soundName, fallback = org.bukkit.Sound.UI_BUTTON_CLICK)
        playSound(audience, sound, volume, pitch)
    }

    override fun broadcastChat(message: String) {
        val parsed = ColorUtility.parse(message)
        Bukkit.broadcast(parsed)
    }

    override fun broadcastChat(component: Component) {
        Bukkit.broadcast(component)
    }

    override fun broadcastActionBar(message: String) {
        val parsed = ColorUtility.parse(message)
        Bukkit.getOnlinePlayers().forEach { it.sendActionBar(parsed) }
    }

    override fun broadcastActionBar(component: Component) {
        Bukkit.getOnlinePlayers().forEach { it.sendActionBar(component) }
    }

    override fun broadcastTitle(title: String, subtitle: String, fadeInTicks: Int, stayTicks: Int, fadeOutTicks: Int) {
        val titleComp = ColorUtility.parse(title)
        val subtitleComp = if (subtitle.isNotEmpty()) ColorUtility.parse(subtitle) else Component.empty()
        broadcastTitle(titleComp, subtitleComp, fadeInTicks, stayTicks, fadeOutTicks)
    }

    override fun broadcastTitle(title: Component, subtitle: Component, fadeInTicks: Int, stayTicks: Int, fadeOutTicks: Int) {
        val times = Title.Times.times(
            Ticks.duration(fadeInTicks.toLong()),
            Ticks.duration(stayTicks.toLong()),
            Ticks.duration(fadeOutTicks.toLong())
        )
        val adventureTitle = Title.title(title, subtitle, times)
        Bukkit.getOnlinePlayers().forEach { it.showTitle(adventureTitle) }
    }

    override fun broadcastBossBar(message: String, color: BossBar.Color, overlay: BossBar.Overlay, durationSeconds: Int): BossBar {
        return broadcastBossBar(ColorUtility.parse(message), color, overlay, durationSeconds)
    }

    override fun broadcastBossBar(component: Component, color: BossBar.Color, overlay: BossBar.Overlay, durationSeconds: Int): BossBar {
        val bossBar = BossBar.bossBar(component, 1.0f, color, overlay)
        Bukkit.getOnlinePlayers().forEach { it.showBossBar(bossBar) }
        if (durationSeconds > 0) {
            taskScheduler.runSyncLater({
                Bukkit.getOnlinePlayers().forEach { it.hideBossBar(bossBar) }
            }, durationSeconds * 20L)
        }
        return bossBar
    }
}
