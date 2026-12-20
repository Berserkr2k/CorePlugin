package com.github.berserkr2k.coreplugin.infrastructure.regions.service

import com.github.berserkr2k.coreplugin.infrastructure.regions.CompiledRegion
import com.github.berserkr2k.coreplugin.infrastructure.regions.GlobalRegionConfig
import com.github.berserkr2k.coreplugin.infrastructure.regions.RegionConfig
import com.github.berserkr2k.coreplugin.infrastructure.regions.compiler.RegionCompiler
import com.github.berserkr2k.coreplugin.infrastructure.regions.spatial.SpatialRegionIndex
import com.github.berserkr2k.coreplugin.api.core.state.PlayerStateService
import org.bukkit.plugin.Plugin
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap

class RegionManager(
    private val plugin: Plugin,
    private val configService: com.github.berserkr2k.coreplugin.api.core.config.ConfigService,
    private val taskScheduler: com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler,
    private val playerStateService: PlayerStateService,
    private val folderProvider: com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
) : com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable,
    com.github.berserkr2k.coreplugin.api.framework.regions.RegionService {

    val resolver = com.github.berserkr2k.coreplugin.infrastructure.regions.resolver.RegionRuleResolver(this)

    val selectionSession by lazy {
        com.github.berserkr2k.coreplugin.infrastructure.regions.command.PlayerSelectionSession(playerStateService)
    }

    override fun hasFlag(location: org.bukkit.Location, flag: com.github.berserkr2k.coreplugin.api.framework.regions.RegionFlag): Boolean {
        val worldIdx = com.github.berserkr2k.coreplugin.infrastructure.regions.WorldIndexRegistry.getIndex(location.world.uid)
        val x = location.blockX
        val y = location.blockY
        val z = location.blockZ
        val candidates = getCurrentIndex().getRegionsInChunk(worldIdx, x shr 4, z shr 4) ?: return com.github.berserkr2k.coreplugin.api.framework.regions.RegionFlags.isAllowedByDefault(flag.mask)
        
        for (i in candidates.indices.reversed()) {
            val region = candidates[i]
            if (region.worldIndex == worldIdx && region.contains(x, y, z) && region.hasFlag(flag)) {
                return region.isAllowed(flag)
            }
        }
        
        val fallbackMask = when (flag.mask) {
            com.github.berserkr2k.coreplugin.api.framework.regions.RegionFlags.BLOCK_BREAK,
            com.github.berserkr2k.coreplugin.api.framework.regions.RegionFlags.BLOCK_PLACE -> com.github.berserkr2k.coreplugin.api.framework.regions.RegionFlags.BUILD
            else -> 0L
        }
        
        if (fallbackMask != 0L) {
            val fallbackFlag = com.github.berserkr2k.coreplugin.api.framework.regions.RegionFlags.getFlagByMask(fallbackMask)
            if (fallbackFlag != null) {
                for (i in candidates.indices.reversed()) {
                    val region = candidates[i]
                    if (region.worldIndex == worldIdx && region.contains(x, y, z) && region.hasFlag(fallbackFlag)) {
                        return region.isAllowed(fallbackFlag)
                    }
                }
            }
        }
        
        return com.github.berserkr2k.coreplugin.api.framework.regions.RegionFlags.isAllowedByDefault(flag.mask)
    }

    override fun getRegion(location: org.bukkit.Location): com.github.berserkr2k.coreplugin.api.framework.regions.Region? {
        val worldIdx = com.github.berserkr2k.coreplugin.infrastructure.regions.WorldIndexRegistry.getIndex(location.world.uid)
        val x = location.blockX
        val y = location.blockY
        val z = location.blockZ
        val candidates = getCurrentIndex().getRegionsInChunk(worldIdx, x shr 4, z shr 4) ?: return null
        
        for (i in candidates.indices.reversed()) {
            val region = candidates[i]
            if (region.worldIndex == worldIdx && region.contains(x, y, z)) {
                return region
            }
        }
        return null
    }

    override fun getRegions(location: org.bukkit.Location): List<com.github.berserkr2k.coreplugin.api.framework.regions.Region> {
        val worldIdx = com.github.berserkr2k.coreplugin.infrastructure.regions.WorldIndexRegistry.getIndex(location.world.uid)
        val x = location.blockX
        val y = location.blockY
        val z = location.blockZ
        val candidates = getCurrentIndex().getRegionsInChunk(worldIdx, x shr 4, z shr 4) ?: return emptyList()
        
        val active = mutableListOf<com.github.berserkr2k.coreplugin.api.framework.regions.Region>()
        for (region in candidates) {
            if (region.worldIndex == worldIdx && region.contains(x, y, z)) {
                active.add(region)
            }
        }
        return active
    }

    override fun getHighestPriorityRegion(location: org.bukkit.Location): com.github.berserkr2k.coreplugin.api.framework.regions.Region? {
        val regions = getRegions(location)
        return regions.maxByOrNull { it.priority }
    }

    lateinit var config: GlobalRegionConfig
        private set

    private val currentIndex = AtomicReference(SpatialRegionIndex())
    private val regionsMap = ConcurrentHashMap<String, RegionConfig>()

    private fun loadConfig() {
        try {
            val file = folderProvider.getFeatureConfigFolder("regions").resolve("config.conf").toFile()
            this.config = configService.loadConfig(file, GlobalRegionConfig::class.java, GlobalRegionConfig())
        } catch (e: Exception) {
            plugin.logger.severe("Error al cargar la configuración global de regiones: ${e.message}")
            this.config = GlobalRegionConfig()
        }
    }

    init {
        taskScheduler.runAsync {
            loadConfig()
            loadAllRegions()
        }
    }

    private var tempConfig: GlobalRegionConfig? = null
    private val tempRegionsMap = ConcurrentHashMap<String, RegionConfig>()

    override suspend fun prepare(): Result<Unit> {
        return kotlin.runCatching {
            val file = folderProvider.getFeatureConfigFolder("regions").resolve("config.conf").toFile()
            tempConfig = configService.loadConfig(file, GlobalRegionConfig::class.java, GlobalRegionConfig())

            tempRegionsMap.clear()
            val configs = fileRepository.loadAll()
            for (region in configs) {
                if (region.id.isNotEmpty()) {
                    tempRegionsMap[region.id.lowercase()] = region
                }
            }
        }
    }

    override suspend fun commit() {
        val tConf = tempConfig ?: return
        this.config = tConf
        tempConfig = null

        this.regionsMap.clear()
        this.regionsMap.putAll(tempRegionsMap)
        tempRegionsMap.clear()

        rebuildIndex()
        plugin.logger.info("¡Se cargaron con éxito ${regionsMap.size} regiones y se reconstruyó el índice espacial!")
    }

    fun getCurrentIndex(): SpatialRegionIndex = currentIndex.get()

    fun swapIndex(newIndex: SpatialRegionIndex) {
        currentIndex.set(newIndex)
    }

    fun getRegionDTO(id: String): RegionConfig? {
        return regionsMap[id.lowercase()]
    }

    fun registerRegion(region: RegionConfig): Boolean {
        regionsMap[region.id.lowercase()] = region
        rebuildIndex()
        return true
    }

    override fun registerRegion(
        id: String,
        worldName: String,
        priority: Int,
        minX: Int, minY: Int, minZ: Int,
        maxX: Int, maxY: Int, maxZ: Int,
        allowFlags: List<String>,
        denyFlags: List<String>,
        tags: Map<String, String>,
        type: com.github.berserkr2k.coreplugin.api.framework.regions.RegionType
    ): Boolean {
        val region = RegionConfig(
            id = id,
            world = worldName,
            priority = priority,
            minX = minX, minY = minY, minZ = minZ,
            maxX = maxX, maxY = maxY, maxZ = maxZ,
            allowFlags = allowFlags,
            denyFlags = denyFlags,
            tags = tags,
            type = type
        )
        return registerRegion(region)
    }

    override fun unregisterRegion(id: String): Boolean {
        val removed = regionsMap.remove(id.lowercase()) != null
        if (removed) {
            rebuildIndex()
        }
        return removed
    }

    private val fileRepository by lazy {
        com.github.berserkr2k.coreplugin.infrastructure.regions.repository.FileRegionRepository(folderProvider.getFeatureDataFolder("regions"), configService)
    }

    /**
     * Helper de persistencia exclusivo para regiones administrativas de la plataforma (Core).
     */
    fun createPlatformRegion(region: RegionConfig): CompletableFuture<Void> {
        return CompletableFuture.runAsync({
            fileRepository.save(region)
            registerRegion(region)
        }, { taskScheduler.runAsync(it) })
    }

    fun removePlatformRegion(id: String): CompletableFuture<Boolean> {
        return CompletableFuture.supplyAsync({
            val deleted = fileRepository.delete(id)
            unregisterRegion(id)
            deleted
        }, { taskScheduler.runAsync(it) })
    }

    fun rebuildIndex() {
        val newIndex = SpatialRegionIndex()
        val compiledRegions = ArrayList<CompiledRegion>()
        for (dto in regionsMap.values) {
            try {
                val compiled = RegionCompiler.compile(dto)
                compiledRegions.add(compiled)
            } catch (e: Exception) {
                plugin.logger.warning("No se pudo compilar la región '${dto.id}': ${e.message}")
            }
        }
        newIndex.buildFrom(compiledRegions)
        swapIndex(newIndex)
    }

    fun loadAllRegions() {
        val configs = fileRepository.loadAll()
        regionsMap.clear()
        for (region in configs) {
            if (region.id.isNotEmpty()) {
                regionsMap[region.id.lowercase()] = region
            }
        }
        rebuildIndex()
        plugin.logger.info("¡Se cargaron con éxito ${regionsMap.size} regiones desde la carpeta data/regions!")
    }
}
