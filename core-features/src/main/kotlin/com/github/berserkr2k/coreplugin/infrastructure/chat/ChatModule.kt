package com.github.berserkr2k.coreplugin.infrastructure.chat

import com.github.berserkr2k.coreplugin.api.core.placeholder.PlaceholderService
import com.github.berserkr2k.coreplugin.api.core.user.ProfileRegistry
import com.github.berserkr2k.coreplugin.infrastructure.chat.ChatConfig
import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.infrastructure.chat.ColorMenuConfig
import com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler
import com.github.berserkr2k.coreplugin.api.core.message.MessageService
import com.github.berserkr2k.coreplugin.api.core.state.PlayerStateService
import org.bukkit.plugin.Plugin

class ChatModule(
    private val plugin: Plugin,
    private val configService: ConfigService,
    private val folderProvider: FeatureFolderProvider,
    private val papiBridge: PlaceholderService,
    private val profileRegistry: ProfileRegistry,
    private val messageService: MessageService,
    private val taskScheduler: TaskScheduler,
    private val stateService: PlayerStateService
) : com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable {
    lateinit var config: ChatConfig
        private set
    lateinit var colorMenuConfig: ColorMenuConfig
        private set
    private var listener: ModernChatModuleListener? = null

    private fun loadConfig() {
        val file = folderProvider.getFeatureConfigFolder("chat").resolve("config.conf").toFile()
        this.config = configService.loadConfig(file, ChatConfig::class.java, ChatConfig())
        
        val colorFile = folderProvider.getFeatureConfigFolder("chat").resolve("color-selector.conf").toFile()
        this.colorMenuConfig = configService.loadConfig(colorFile, ColorMenuConfig::class.java, ColorMenuConfig())
    }

    init {
        loadConfig()
        
        // Registro del listener en el planificador regional maestro
        taskScheduler.runSync {
            val chatListener = ModernChatModuleListener(config, colorMenuConfig, papiBridge, profileRegistry, stateService, messageService)
            plugin.server.pluginManager.registerEvents(chatListener, plugin)
            listener = chatListener
        }
    }

    private var tempConfig: ChatConfig? = null
    private var tempColorMenuConfig: ColorMenuConfig? = null

    override suspend fun prepare(): Result<Unit> {
        return kotlin.runCatching {
            val configFolder = folderProvider.getFeatureConfigFolder("chat").toFile()
            val file = configFolder.resolve("config.conf")
            val colorFile = configFolder.resolve("color-selector.conf")
            
            tempConfig = configService.loadConfig(file, ChatConfig::class.java, ChatConfig())
            tempColorMenuConfig = configService.loadConfig(colorFile, ColorMenuConfig::class.java, ColorMenuConfig())
        }
    }

    override suspend fun commit() {
        val tConfig = tempConfig ?: return
        val tColor = tempColorMenuConfig ?: return
        
        this.config = tConfig
        this.colorMenuConfig = tColor
        
        listener?.chatConfig = tConfig
        listener?.colorMenuConfig = tColor
        
        // Limpiar temporales
        tempConfig = null
        tempColorMenuConfig = null
    }
}
