package com.github.berserkr2k.coreplugin.infrastructure.kits

import com.github.berserkr2k.coreplugin.api.core.state.PlayerStateService
import com.github.berserkr2k.coreplugin.api.core.state.StateContainer
import com.github.berserkr2k.coreplugin.api.core.state.StateContainerType
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.message.PlaceholderContext
import com.github.berserkr2k.coreplugin.api.core.config.FeatureConfig
import com.github.berserkr2k.coreplugin.api.feature.kits.ClaimResult
import com.github.berserkr2k.coreplugin.api.framework.economy.EconomyService
import com.github.berserkr2k.coreplugin.api.config.ItemConfig
import com.github.berserkr2k.coreplugin.api.framework.item.ItemBuilderFactory
import com.github.berserkr2k.coreplugin.api.core.user.ProfileRegistry
import com.github.berserkr2k.coreplugin.api.core.user.UserProfile
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.Particle
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
// Configurate imports decoupled
import java.io.File
import java.math.BigDecimal
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CompletableFuture
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler
import com.github.berserkr2k.coreplugin.api.core.scheduler.RegionTaskScheduler
import com.github.berserkr2k.coreplugin.api.core.scheduler.Task

class KitStateContainer(
    var activeWarmup: Task? = null
) : StateContainer

val KIT_STATE = StateContainerType { KitStateContainer() }

class KitService(
    private val plugin: Plugin,
    private val messageService: MessageService,
    private val taskScheduler: TaskScheduler,
    private val stateService: PlayerStateService,
    private val folderProvider: FeatureFolderProvider,
    private val regionTaskScheduler: RegionTaskScheduler,
    private val itemBuilderFactory: ItemBuilderFactory,
    private val economyService: EconomyService,
    private val profileRegistry: ProfileRegistry,
    private val configService: com.github.berserkr2k.coreplugin.api.core.config.ConfigService,
    private val menuService: com.github.berserkr2k.coreplugin.api.framework.menu.MenuService
) : org.bukkit.event.Listener, com.github.berserkr2k.coreplugin.api.feature.kits.KitService, com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable {
    val kits = ConcurrentHashMap<String, KitConfig>()
    
    lateinit var selectorConfig: KitsSelectorMenuConfig
        private set
    
    lateinit var showcaseConfig: KitsShowcaseMenuConfig
        private set
    
    private val kitsFolder = folderProvider.getFeatureDataFolder("kits").toFile()

    init {
        loadAllKits()
    }

    private var tempSelectorConfig: KitsSelectorMenuConfig? = null
    private var tempShowcaseConfig: KitsShowcaseMenuConfig? = null
    private val tempKits = ConcurrentHashMap<String, KitConfig>()

    override suspend fun prepare(): Result<Unit> {
        return kotlin.runCatching {
            tempKits.clear()
            val configFolder = folderProvider.getFeatureConfigFolder("kits").toFile()
            
            val selectorFile = File(configFolder, "menus/selector.conf")
            val showcaseFile = File(configFolder, "menus/showcase.conf")
            
            tempSelectorConfig = configService.loadConfig(selectorFile, KitsSelectorMenuConfig::class.java, KitsSelectorMenuConfig())
            tempShowcaseConfig = configService.loadConfig(showcaseFile, KitsShowcaseMenuConfig::class.java, KitsShowcaseMenuConfig())

            val starterFile = kitsFolder.resolve("starter.conf")
            if (!starterFile.exists()) {
                configService.loadConfig(starterFile, KitConfig::class.java, KitConfig())
            }

            val confFiles = kitsFolder.listFiles { _, name -> name.endsWith(".conf") } ?: emptyArray()
            for (file in confFiles) {
                val kitId = file.nameWithoutExtension.lowercase()
                val kitConfig = configService.loadConfig(file, KitConfig::class.java, KitConfig())
                tempKits[kitId] = kitConfig
            }
        }
    }

    override suspend fun commit() {
        val tSel = tempSelectorConfig ?: return
        val tShow = tempShowcaseConfig ?: return
        
        this.selectorConfig = tSel
        this.showcaseConfig = tShow
        
        this.kits.clear()
        this.kits.putAll(tempKits)
        
        tempSelectorConfig = null
        tempShowcaseConfig = null
        tempKits.clear()

        org.bukkit.Bukkit.getOnlinePlayers().forEach { player ->
            if (menuService.getSession(player) != null) {
                player.closeInventory()
            }
        }
    }

    override fun loadAllKits() {
        kits.clear()

        val configFolder = folderProvider.getFeatureConfigFolder("kits").toFile()
        
        // Cargar selector
        val selectorFile = File(configFolder, "menus/selector.conf")
        this.selectorConfig = configService.loadConfig(selectorFile, KitsSelectorMenuConfig::class.java, KitsSelectorMenuConfig())
        
        // Cargar showcase
        val showcaseFile = File(configFolder, "menus/showcase.conf")
        this.showcaseConfig = configService.loadConfig(showcaseFile, KitsShowcaseMenuConfig::class.java, KitsShowcaseMenuConfig())

        val starterFile = kitsFolder.resolve("starter.conf")
        if (!starterFile.exists()) {
            configService.loadConfig(starterFile, KitConfig::class.java, KitConfig())
        }

        val confFiles = kitsFolder.listFiles { _, name -> name.endsWith(".conf") } ?: emptyArray()

        for (file in confFiles) {
            val kitId = file.nameWithoutExtension.lowercase()
            try {
                val kitConfig = configService.loadConfig(file, KitConfig::class.java, KitConfig())
                kits[kitId] = kitConfig
            } catch (e: Exception) {
                plugin.logger.severe("Error al cargar el kit desde ${file.name}: ${e.message}")
            }
        }
        plugin.logger.info("¡Se han cargado ${kits.size} kits con éxito!")
    }

    override fun getRemainingCooldown(uuid: UUID, kitId: String): Long {
        val config = kits[kitId.lowercase()] ?: return 0L
        val profile = profileRegistry.getProfile(uuid) ?: return 0L
        val kitData = profile.getOrDefault(KitProfileData.TYPE) { KitProfileData() }
        val lastClaimed = kitData.getCooldown(kitId)
        val elapsed = (System.currentTimeMillis() - lastClaimed) / 1000L
        val remaining = config.cooldownSeconds - elapsed
        return if (remaining > 0) remaining else 0L
    }

    override fun formatTime(seconds: Long): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return when {
            h > 0 -> "${h}h ${m}m ${s}s"
            m > 0 -> "${m}m ${s}s"
            else -> "${s}s"
        }
    }

    fun buildItemStack(config: ItemConfig): ItemStack? {
        return try {
            itemBuilderFactory.create(config).build()
        } catch (e: Exception) {
            null
        }
    }

    private fun calculateRequiredSlots(player: Player, items: List<ItemStack>): Int {
        val tempInv = Bukkit.createInventory(null, 36)
        player.inventory.storageContents.forEachIndexed { i, stack ->
            if (stack != null && stack.type != Material.AIR) {
                tempInv.setItem(i, stack.clone())
            }
        }
        
        var neededSlots = 0
        for (item in items) {
            val leftovers = tempInv.addItem(item.clone())
            if (leftovers.isNotEmpty()) {
                neededSlots += 999 
            }
        }
        
        val playerEmpty = player.inventory.storageContents.count { it == null || it.type == Material.AIR }
        val tempEmpty = tempInv.storageContents.count { it == null || it.type == Material.AIR }
        val slotsUsed = playerEmpty - tempEmpty
        return maxOf(0, slotsUsed + neededSlots)
    }

    override fun claimKit(player: Player, kitId: String, isGift: Boolean): CompletableFuture<ClaimResult> {
        val future = CompletableFuture<ClaimResult>()

        regionTaskScheduler.runAtLocation(player.location, Runnable {
            val config = kits[kitId.lowercase()]
            if (config == null) {
                future.complete(ClaimResult.Failure(messageService.getRawTemplate(KitMessages.NOT_FOUND)))
                return@Runnable
            }
            val profile = profileRegistry.getProfile(player.uniqueId)
            if (profile == null) {
                future.complete(ClaimResult.Failure(messageService.getRawTemplate(KitMessages.PROFILE_ERROR)))
                return@Runnable
            }

            if (!isGift) {
                if (!player.hasPermission(config.permission)) {
                    future.complete(ClaimResult.Failure(messageService.getRawTemplate(KitMessages.NO_PERMISSION)))
                    return@Runnable
                }

                val remaining = getRemainingCooldown(player.uniqueId, kitId)
                val hasBypass = player.hasPermission("core.kits.bypass.cooldown") || 
                                player.hasPermission("core.kits.bypass.cooldown.${kitId.lowercase()}")
                if (remaining > 0 && !hasBypass) {
                    val formattedTime = formatTime(remaining)
                    val msg = messageService.getRawTemplate(KitMessages.COOLDOWN).replace("<time>", formattedTime)
                    future.complete(ClaimResult.Failure(msg))
                    return@Runnable
                }

                if (config.cost > 0.0) {
                    val costBD = BigDecimal(config.cost)
                    val currentBal = economyService.getBalance(player.uniqueId, config.currency)
                    if (currentBal < costBD) {
                        future.complete(ClaimResult.Failure(messageService.getRawTemplate(KitMessages.INSUFFICIENT_FUNDS)))
                        return@Runnable
                    }
                }
            }

            val itemStacks = config.items.mapNotNull { buildItemStack(it) }
            val requiredSlots = calculateRequiredSlots(player, itemStacks)

            val emptySlots = player.inventory.storageContents.count { it == null || it.type == Material.AIR }
            if (emptySlots < requiredSlots) {
                future.complete(ClaimResult.Failure(messageService.getRawTemplate(KitMessages.NO_SPACE).replace("<required>", requiredSlots.toString())))
                return@Runnable
            }

            if (!isGift && config.cost > 0.0) {
                val costBD = BigDecimal(config.cost)
                economyService.withdraw(player.uniqueId, costBD, config.currency).thenAccept { success ->
                    regionTaskScheduler.runAtLocation(player.location, Runnable {
                        if (!success) {
                            future.complete(ClaimResult.Failure(messageService.getRawTemplate(KitMessages.PURCHASE_FAILED)))
                        } else {
                            applyKit(player, config, itemStacks, profile, kitId)
                            future.complete(ClaimResult.Success(messageService.getRawTemplate(KitMessages.CLAIMED)))
                        }
                    })
                }
            } else {
                applyKit(player, config, itemStacks, profile, kitId)
                future.complete(ClaimResult.Success(messageService.getRawTemplate(KitMessages.CLAIMED)))
            }
        })

        return future
    }

    private fun applyKit(player: Player, config: KitConfig, itemStacks: List<ItemStack>, profile: UserProfile, kitId: String) {
        val now = System.currentTimeMillis()
        val kitData = profile.getOrDefault(KitProfileData.TYPE) { KitProfileData() }
        kitData.setCooldown(kitId, now)
        profile.markDirty()

        itemStacks.forEach { item ->
            player.inventory.addItem(item)
        }

        config.commands.forEach { cmdTemplate ->
            val resolvedCmd = cmdTemplate.replace("%player_name%", player.name)
            if (resolvedCmd.startsWith("console:", ignoreCase = true)) {
                val command = resolvedCmd.substring("console:".length).trim()
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command)
            } else if (resolvedCmd.startsWith("player:", ignoreCase = true)) {
                val command = resolvedCmd.substring("player:".length).trim()
                player.performCommand(command)
            }
        }

        val sound = com.github.berserkr2k.coreplugin.api.core.util.SoundResolver.resolve(config.effects.sound, Sound.ENTITY_ITEM_PICKUP)
        player.playSound(player.location, sound, 1.0f, 1.0f)

        try {
            val particle = Particle.valueOf(config.effects.particle.uppercase())
            player.spawnParticle(particle, player.location.add(0.0, 1.0, 0.0), 15, 0.5, 0.5, 0.5, 0.05)
        } catch (e: Exception) {
        }
    }
}
