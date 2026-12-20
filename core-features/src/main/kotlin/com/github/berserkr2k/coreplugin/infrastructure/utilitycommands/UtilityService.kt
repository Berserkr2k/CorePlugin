package com.github.berserkr2k.coreplugin.infrastructure.utilitycommands

import com.github.berserkr2k.coreplugin.api.core.message.PlaceholderContext
import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.Plugin
import java.util.concurrent.CompletableFuture

class UtilityService(
    private val plugin: Plugin,
    private val configService: com.github.berserkr2k.coreplugin.api.core.config.ConfigService,
    private val folderProvider: com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider,
    val taskScheduler: com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler,
    val regionTaskScheduler: com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler,
    private val messageService: com.github.berserkr2k.coreplugin.api.core.message.MessageService
) : Listener, com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable {

    lateinit var config: UtilityConfig
        private set

    private fun loadConfig() {
        val file = folderProvider.getFeatureConfigFolder("utility-commands").resolve("config.conf").toFile()
        this.config = configService.loadConfig(file, UtilityConfig::class.java, UtilityConfig())
    }

    init {
        loadConfig()
        plugin.server.pluginManager.registerEvents(this, plugin)
    }

    private var tempUtilityConfig: UtilityConfig? = null

    override suspend fun prepare(): Result<Unit> {
        return kotlin.runCatching {
            val file = folderProvider.getFeatureConfigFolder("utility-commands").resolve("config.conf").toFile()
            tempUtilityConfig = configService.loadConfig(file, UtilityConfig::class.java, UtilityConfig())
        }
    }

    override suspend fun commit() {
        val tConf = tempUtilityConfig ?: return
        this.config = tConf
        tempUtilityConfig = null
    }

    fun reloadConfig(): CompletableFuture<Void> {
        return CompletableFuture.runAsync({
            loadConfig()
            plugin.logger.info("¡Configuración de Utilidades recargada con éxito!")
        }, { taskScheduler.runAsync(it) })
    }

    /**
     * Verifica si el vuelo está permitido para un jugador en su mundo actual.
     */
    fun isFlyAllowed(player: Player): Boolean {
        if (player.hasPermission("core.utility.fly.bypass")) return true
        val worldName = player.world.name
        return config.fly.allowedWorlds.contains(worldName)
    }

    /**
     * Comprobación de seguridad de vuelo al cambiar de mundo.
     */
    @EventHandler
    fun onPlayerChangedWorld(event: PlayerChangedWorldEvent) {
        checkFlightSecurity(event.player)
    }

    /**
     * Comprobación de seguridad al teletransportarse.
     */
    @EventHandler
    fun onPlayerTeleport(event: PlayerTeleportEvent) {
        // Retrasamos la comprobación 1 tick para que el jugador se encuentre en la posición destino
        taskScheduler.runSyncLater({
            regionTaskScheduler.runAtLocation(event.to) {
                checkFlightSecurity(event.player)
            }
        }, 1L)
    }

    /**
     * Comprobación al unirse al servidor.
     */
    @EventHandler
    fun onPlayerJoin(event: PlayerJoinEvent) {
        checkFlightSecurity(event.player)
    }

    /**
     * Resetea la velocidad al valor por defecto cuando el jugador se desconecta.
     */
    @EventHandler
    fun onPlayerQuit(event: PlayerQuitEvent) {
        val player = event.player
        player.flySpeed = 0.1f
        player.walkSpeed = 0.2f
    }

    private fun checkFlightSecurity(player: Player) {
        if (!player.allowFlight) return
        if (isFlyAllowed(player)) return

        // Ejecutar de forma segura en la región del jugador
        regionTaskScheduler.runAtLocation(player.location) {
            player.allowFlight = false
            player.isFlying = false
            
            messageService.send(player, UtilityMessages.FLY_WORLD_LEFT)
        }
    }
}

@ConfigSerializable
data class UtilityConfig(
    val fly: FlySettings = FlySettings(),
    val anvil: AnvilSettings = AnvilSettings(),
    val bossbar: BossBarSettings = BossBarSettings(),
    val title: TitleSettings = TitleSettings()
) {
    @ConfigSerializable
    data class TitleSettings(
        val fadeInTicks: Int = 10,
        val stayTicks: Int = 70,
        val fadeOutTicks: Int = 20
    )

    @ConfigSerializable
    data class FlySettings(
        val allowedWorlds: List<String> = listOf("world", "world_nether", "world_the_end")
    )

    @ConfigSerializable
    data class AnvilSettings(
        val sound: String = "BLOCK_ANVIL_PLACE"
    )

    @ConfigSerializable
    data class BossBarSettings(
        val defaultColor: String = "PURPLE",
        val defaultOverlay: String = "PROGRESS",
        val defaultDurationSeconds: Int = 10
    )
}
