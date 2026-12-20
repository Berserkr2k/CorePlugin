package com.github.berserkr2k.coreplugin.infrastructure.mechanics.trails

import com.github.berserkr2k.coreplugin.api.framework.menu.MenuConfig
import com.github.berserkr2k.coreplugin.api.framework.menu.FillerConfig
import com.github.berserkr2k.coreplugin.api.config.ItemConfig
import com.github.berserkr2k.coreplugin.api.core.lifecycle.LifecycleTracker
import com.github.berserkr2k.coreplugin.api.core.lifecycle.ResourceOwner
import org.bukkit.Bukkit
import org.bukkit.plugin.Plugin
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CompletableFuture

import com.github.berserkr2k.coreplugin.api.framework.menu.MenuItemConfig
import com.github.berserkr2k.coreplugin.api.core.user.ProfileRegistry
import com.github.berserkr2k.coreplugin.api.core.user.UserProfile

class ProjectileTrailManager(
    private val plugin: Plugin,
    private val taskScheduler: com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler,
    private val messageService: com.github.berserkr2k.coreplugin.api.core.message.MessageService,
    private val trailRepository: ProjectileTrailRepository,
    private val profileRegistry: ProfileRegistry,
    private val folderProvider: com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider,
    private val configService: com.github.berserkr2k.coreplugin.api.core.config.ConfigService,
    private val menuService: com.github.berserkr2k.coreplugin.api.framework.menu.MenuService
) : com.github.berserkr2k.coreplugin.api.feature.trails.ProjectileTrailService, com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable {

    val trails = ConcurrentHashMap<String, TrailConfig>()
    
    private val trailsFolder = folderProvider.getFeatureDataFolder("projectile-trails").toFile()

    var selectorConfig = TrailSelectorMenuConfig()
        private set

    var displayConfig = TrailDisplayConfig()
        private set

    private val selectorConfigFile = folderProvider.getFeatureConfigFolder("projectile-trails").resolve("menus/selector.conf").toFile()
    private val displayConfigFile = folderProvider.getFeatureConfigFolder("projectile-trails").resolve("display.conf").toFile()

    @Volatile
    private var cachedTps: Double = 20.0

    @Volatile
    private var cachedMspt: Double = 25.0

    init {
        setupTrailsFolder()
        loadAllTrails()
        this.selectorConfig = configService.loadConfig(selectorConfigFile, TrailSelectorMenuConfig::class.java, TrailSelectorMenuConfig())
        this.displayConfig = configService.loadConfig(displayConfigFile, TrailDisplayConfig::class.java, TrailDisplayConfig())
    }

    /**
     * Schedules the TPS/MSPT caching task and registers it with the [tracker].
     *
     * Must be called once from [ProjectileTrailFeature.onEnable] after the feature context is live,
     * so the task is bound to the feature lifecycle and automatically cancelled on disable.
     *
     * The task runs every second (20 ticks) and caches server performance metrics used by
     * [getDynamicInterval] to throttle particle emission under server load.
     */
    fun startTpsCaching(tracker: LifecycleTracker) {
        val task = taskScheduler.runSyncTimer({
            cachedTps = try {
                org.bukkit.Bukkit.getTPS()[0]
            } catch (e: Exception) {
                20.0
            }
            cachedMspt = try {
                org.bukkit.Bukkit.getAverageTickTime()
            } catch (e: Exception) {
                25.0
            }
        }, 0L, 20L)
        tracker.registerTask(ResourceOwner("ProjectileTrailTpsCaching"), task)
    }

    private var tempSelectorConfig: TrailSelectorMenuConfig? = null
    private var tempDisplayConfig: TrailDisplayConfig? = null
    private val tempTrails = ConcurrentHashMap<String, TrailConfig>()

    override suspend fun prepare(): Result<Unit> {
        return kotlin.runCatching {
            val nextTrails = loadAllTrailsFromDisk()
            tempTrails.clear()
            tempTrails.putAll(nextTrails)
            
            tempSelectorConfig = configService.loadConfig(selectorConfigFile, TrailSelectorMenuConfig::class.java, TrailSelectorMenuConfig())
            tempDisplayConfig = configService.loadConfig(displayConfigFile, TrailDisplayConfig::class.java, TrailDisplayConfig())
        }
    }

    override suspend fun commit() {
        val tSel = tempSelectorConfig ?: return
        val tDisp = tempDisplayConfig ?: return
        
        this.selectorConfig = tSel
        this.displayConfig = tDisp
        
        this.trails.clear()
        this.trails.putAll(tempTrails)
        
        tempSelectorConfig = null
        tempDisplayConfig = null
        tempTrails.clear()

        org.bukkit.Bukkit.getOnlinePlayers().forEach { player ->
            if (menuService.getSession(player) != null) {
                player.closeInventory()
            }
        }
    }

    private fun setupTrailsFolder() {
        if (!trailsFolder.exists()) {
            trailsFolder.mkdirs()
        }
        plugin.logger.info("Trails folder resolved: ${trailsFolder.absolutePath}")
        
        val filesBefore = trailsFolder.listFiles()
        plugin.logger.info("Trail files found before setup: ${filesBefore?.size ?: 0}")
        filesBefore?.forEach {
            plugin.logger.info(" - ${it.name}")
        }

        val hasConfFiles = filesBefore?.any { it.name.endsWith(".conf") } ?: false
        if (!hasConfFiles) {
            plugin.logger.info("No trail configuration files found. Copying 21 default trails from plugin resources...")
            val defaultFiles = listOf(
                "1_dust_trail.conf",
                "2_bubble_flow.conf",
                "3_simple_spark.conf",
                "4_leaf_fall.conf",
                "5_note_trail.conf",
                "6_cloud_wisps.conf",
                "7_slime_drip.conf",
                "8_prism_hologram.conf",
                "9_copper_fire.conf",
                "10_sculk_pulse.conf",
                "11_cherry_vortex.conf",
                "12_cosmic_dust.conf",
                "13_electric_flux.conf",
                "14_firefly_essence.conf",
                "15_void_collapse.conf",
                "16_divine_judgment.conf",
                "17_sonic_cyclone.conf",
                "18_ominous_curse.conf",
                "19_infernal_nebula.conf",
                "20_quantum_matrix.conf",
                "21_glitch_abyss.conf"
            )
            defaultFiles.forEach { filename ->
                try {
                    val resourcePath = "defaults/projectile-trails/$filename"
                    val input = plugin.getResource(resourcePath)
                    if (input != null) {
                        val destFile = File(trailsFolder, filename)
                        input.use { inStream ->
                            destFile.outputStream().use { outStream ->
                                inStream.copyTo(outStream)
                            }
                        }
                        plugin.logger.info("Copied default trail config from resources: $filename")
                    } else {
                        plugin.logger.severe("Default trail resource not found in jar: $resourcePath")
                    }
                } catch (e: Exception) {
                    plugin.logger.severe("Fallo al copiar estela $filename desde recursos: ${e.message}")
                }
            }
        }
    }

    override fun loadAllTrails() {
        val loaded = loadAllTrailsFromDisk()
        trails.clear()
        trails.putAll(loaded)
        plugin.logger.info("Loaded ${trails.size} trails in memory.")
    }

    private fun loadAllTrailsFromDisk(): Map<String, TrailConfig> {
        val loaded = mutableMapOf<String, TrailConfig>()
        val files = trailsFolder.listFiles { _, name -> name.endsWith(".conf") } ?: emptyArray()
        for (file in files) {
            val id = file.nameWithoutExtension.lowercase()
            try {
                val loadedConfig = configService.loadConfig(file, TrailConfig::class.java, TrailConfig(id = id))
                val finalId = if (loadedConfig.id.isNotEmpty() && (loadedConfig.id != "fire" || id == "fire")) {
                    loadedConfig.id.lowercase()
                } else {
                    id
                }
                val finalConfig = if (loadedConfig.id != finalId) {
                    loadedConfig.copy(id = finalId)
                } else {
                    loadedConfig
                }
                finalConfig.initCache()
                loaded[finalId] = finalConfig
            } catch (e: Exception) {
                plugin.logger.severe("Error al cargar la estela desde ${file.name}: ${e.message}")
            }
        }
        return loaded
    }





    override fun getActiveTrail(uuid: UUID): String? {
        return profileRegistry.getProfile(uuid)
            ?.get(TrailProfileData.TYPE)?.activeTrailId
    }

    // Cargar estela de base de datos de manera asíncrona
    override fun loadPlayerTrail(uuid: UUID): CompletableFuture<String?> {
        return trailRepository.findTrailId(uuid).thenApply { trailId ->
            if (trailId != null) {
                val profile = profileRegistry.getProfile(uuid)
                if (profile != null) {
                    val data = profile.getOrDefault(TrailProfileData.TYPE) { TrailProfileData() }
                    data.activeTrailId = trailId
                    profile.markDirty()
                }
            }
            trailId
        }.exceptionally { e ->
            plugin.logger.severe("Error al cargar la estela del jugador $uuid de la DB: ${e.message}")
            null
        }
    }

    // Guardar estela de base de datos de manera asíncrona
    override fun savePlayerTrail(uuid: UUID, trailId: String?): CompletableFuture<Void> {
        val profile = profileRegistry.getProfile(uuid)
        if (profile != null) {
            val data = profile.getOrDefault(TrailProfileData.TYPE) { TrailProfileData() }
            data.activeTrailId = trailId
            profile.markDirty()
            return CompletableFuture.completedFuture(null)
        }

        return trailRepository.saveTrailId(uuid, trailId).exceptionally { e ->
            plugin.logger.severe("Error al guardar la estela del jugador $uuid en la DB: ${e.message}")
            null
        }
    }

    // Calcula el intervalo óptimo de emisión dinámicamente según el lag del servidor
    fun getDynamicInterval(baseInterval: Int, velocityLength: Double): Int {
        if (velocityLength < 0.05) {
            return 8 // Si el proyectil está estático, reducir masivamente la frecuencia
        }

        val tps = cachedTps
        val mspt = cachedMspt

        return when {
            mspt > 50.0 || tps < 16.0 -> 8
            mspt > 45.0 || tps < 17.5 -> 6
            mspt > 40.0 || tps < 18.5 -> 4
            else -> baseInterval
        }
    }
}
