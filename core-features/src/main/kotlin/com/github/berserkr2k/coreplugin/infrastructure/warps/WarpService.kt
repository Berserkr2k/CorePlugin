package com.github.berserkr2k.coreplugin.infrastructure.warps

import com.github.berserkr2k.coreplugin.api.config.ItemConfig
import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.message.PlaceholderContext
import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler
import com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler
import com.github.berserkr2k.coreplugin.api.core.state.PlayerStateService
import com.github.berserkr2k.coreplugin.api.core.util.SoundResolver
import com.github.berserkr2k.coreplugin.api.framework.menu.MenuService
import com.github.berserkr2k.coreplugin.api.framework.warp.CompiledWarp
import com.github.berserkr2k.coreplugin.api.framework.warp.WarpService as APIWarpService
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap

class WarpService(
    private val plugin: Plugin,
    private val messageService: MessageService,
    private val taskScheduler: TaskScheduler,
    private val regionTaskScheduler: RegionTaskScheduler,
    private val stateService: PlayerStateService,
    private val folderProvider: FeatureFolderProvider,
    private val configService: ConfigService,
    private val menuService: MenuService
) : APIWarpService, Reloadable {

    private val warpsDir = folderProvider.getFeatureDataFolder("warps").toFile()
    private val warps = ConcurrentHashMap<String, WarpConfig>()
    private var tempMenuConfig: WarpsSelectorMenuConfig? = null
    private val tempWarps = ConcurrentHashMap<String, WarpConfig>()

    internal val teleportHandler = WarpTeleportHandler(messageService, regionTaskScheduler, stateService)

    var menuConfig = WarpsSelectorMenuConfig()
        private set

    init {
        loadAllWarps()
        loadMenuConfig()
    }

    private fun loadMenuConfig() {
        this.menuConfig = configService.loadModuleConfig("warps", "menus/selector.conf", WarpsSelectorMenuConfig::class.java, WarpsSelectorMenuConfig())
    }

    fun loadAllWarps() {
        warps.clear()
        val files = warpsDir.listFiles { _, name -> name.endsWith(".conf") } ?: return
        for (file in files) {
            val name = file.nameWithoutExtension.lowercase()
            warps[name] = configService.loadConfig(file, WarpConfig::class.java, WarpConfig(name = file.nameWithoutExtension))
        }
    }

    override suspend fun prepare(): Result<Unit> = runCatching {
        tempWarps.clear()
        val files = warpsDir.listFiles { _, name -> name.endsWith(".conf") } ?: emptyArray()
        for (file in files) {
            val name = file.nameWithoutExtension.lowercase()
            tempWarps[name] = configService.loadConfig(file, WarpConfig::class.java, WarpConfig(name = file.nameWithoutExtension))
        }
        tempMenuConfig = configService.loadModuleConfig("warps", "menus/selector.conf", WarpsSelectorMenuConfig::class.java, WarpsSelectorMenuConfig())
    }

    override suspend fun commit() {
        val tMenu = tempMenuConfig ?: return
        this.menuConfig = tMenu
        tempMenuConfig = null

        this.warps.clear()
        this.warps.putAll(tempWarps)
        tempWarps.clear()

        Bukkit.getOnlinePlayers().forEach { player ->
            if (menuService.getSession(player) != null) {
                player.closeInventory()
            }
        }
    }

    fun getWarpConfig(name: String): WarpConfig? = warps[name.lowercase()]

    fun getAllWarpConfigs(): Collection<WarpConfig> = warps.values

    override fun getWarp(name: String): CompiledWarp? {
        val w = warps[name.lowercase()] ?: return null
        val loc = resolveLocation(w) ?: return null
        return CompiledWarp(
            name = w.name,
            location = loc,
            permission = w.permission,
            warmupSeconds = w.warmupSeconds,
            cooldownSeconds = w.cooldownSeconds,
            guiSlot = w.guiSlot,
            displayName = w.item.displayName ?: w.name
        )
    }

    override fun getAllWarps(): List<CompiledWarp> = warps.values.mapNotNull { getWarp(it.name) }

    override fun teleport(player: Player, warp: CompiledWarp): CompletableFuture<Boolean> {
        val future = CompletableFuture<Boolean>()
        val wConfig = warps[warp.name.lowercase()]
        if (wConfig == null) {
            future.complete(false)
            return future
        }
        val loc = Location(Bukkit.getWorld(wConfig.world), wConfig.x, wConfig.y, wConfig.z, wConfig.yaw, wConfig.pitch)
        player.teleportAsync(loc).thenAccept { success ->
            if (success) {
                messageService.send(player, WarpMessages.SUCCESS, PlaceholderContext.of("name" to warp.name))
                val sound = SoundResolver.resolve(wConfig.teleportSound, Sound.ENTITY_ENDERMAN_TELEPORT)
                player.playSound(loc, sound, 1.0f, 1.0f)
                teleportHandler.recordCooldown(player.uniqueId, wConfig.name, wConfig.cooldownSeconds)
            }
            future.complete(success)
        }
        return future
    }

    override fun setWarp(name: String, world: String, x: Double, y: Double, z: Double, yaw: Float, pitch: Float) {
        val lowercaseName = name.lowercase()
        val existing = warps[lowercaseName]
        val warpConfig = WarpConfig(
            name = name,
            world = world,
            x = x,
            y = y,
            z = z,
            yaw = yaw,
            pitch = pitch,
            permission = existing?.permission ?: "core.warps.use.$lowercaseName",
            warmupSeconds = existing?.warmupSeconds ?: 0,
            cooldownSeconds = existing?.cooldownSeconds ?: 0,
            guiSlot = existing?.guiSlot ?: -1,
            item = existing?.item ?: ItemConfig(
                material = "ENDER_PEARL",
                displayName = "<green><bold>Warp $name</bold></green>",
                lore = listOf(
                    "<gray>Haz clic para viajar a este warp.</gray>",
                    " ",
                    "<yellow>▶ Click para viajar</yellow>"
                )
            )
        )

        warps[lowercaseName] = warpConfig
        taskScheduler.runAsync {
            configService.saveConfig(File(warpsDir, "$name.conf"), WarpConfig::class.java, warpConfig)
        }
    }

    override fun deleteWarp(name: String): Boolean {
        val config = warps.remove(name.lowercase()) ?: return false
        val file = File(warpsDir, "${config.name}.conf")
        if (file.exists()) {
            file.delete()
        }
        return true
    }

    fun handleTeleportRequest(player: Player, warp: WarpConfig) = teleportHandler.handleTeleportRequest(player, warp)

    private fun resolveLocation(config: WarpConfig): Location? {
        val world = Bukkit.getWorld(config.world) ?: return null
        return Location(world, config.x, config.y, config.z, config.yaw, config.pitch)
    }
}
