package com.github.berserkr2k.coreplugin.api.core.notification

import net.kyori.adventure.audience.Audience
import net.kyori.adventure.bossbar.BossBar
import net.kyori.adventure.text.Component
import org.bukkit.Sound

interface NotificationService {
    fun sendChat(audience: Audience, message: String)
    fun sendChat(audience: Audience, component: Component)
    
    fun sendActionBar(audience: Audience, message: String)
    fun sendActionBar(audience: Audience, component: Component)
    
    fun sendTitle(audience: Audience, title: String, subtitle: String = "", fadeInTicks: Int = 10, stayTicks: Int = 70, fadeOutTicks: Int = 20)
    fun sendTitle(audience: Audience, title: Component, subtitle: Component = Component.empty(), fadeInTicks: Int = 10, stayTicks: Int = 70, fadeOutTicks: Int = 20)
    
    fun sendBossBar(audience: Audience, message: String, color: BossBar.Color, overlay: BossBar.Overlay, durationSeconds: Int): BossBar
    fun sendBossBar(audience: Audience, component: Component, color: BossBar.Color, overlay: BossBar.Overlay, durationSeconds: Int): BossBar
    
    fun playSound(audience: Audience, sound: Sound, volume: Float = 1.0f, pitch: Float = 1.0f)
    fun playSound(audience: Audience, soundName: String, volume: Float = 1.0f, pitch: Float = 1.0f)
    
    // Global Broadcast Helpers
    fun broadcastChat(message: String)
    fun broadcastChat(component: Component)
    
    fun broadcastActionBar(message: String)
    fun broadcastActionBar(component: Component)
    
    fun broadcastTitle(title: String, subtitle: String = "", fadeInTicks: Int = 10, stayTicks: Int = 70, fadeOutTicks: Int = 20)
    fun broadcastTitle(title: Component, subtitle: Component = Component.empty(), fadeInTicks: Int = 10, stayTicks: Int = 70, fadeOutTicks: Int = 20)
    
    fun broadcastBossBar(message: String, color: BossBar.Color, overlay: BossBar.Overlay, durationSeconds: Int): BossBar
    fun broadcastBossBar(component: Component, color: BossBar.Color, overlay: BossBar.Overlay, durationSeconds: Int): BossBar
}
