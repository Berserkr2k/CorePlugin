package com.github.berserkr2k.coreplugin

import com.github.berserkr2k.coreplugin.api.core.lifecycle.ReloadCoordinator
import com.github.berserkr2k.coreplugin.api.di.ServiceRegistry
import com.github.berserkr2k.coreplugin.bootstrap.CoreServices
import com.github.berserkr2k.coreplugin.bootstrap.CoreServicesBootstrap
import com.github.berserkr2k.coreplugin.bootstrap.FeatureRegistryBootstrap
import com.github.berserkr2k.coreplugin.bootstrap.RuntimeModulesBootstrap
import com.github.berserkr2k.coreplugin.common.LegacyPlaceholderBridge
import com.github.berserkr2k.coreplugin.common.gui.MenuManager
import com.github.berserkr2k.coreplugin.infrastructure.lifecycle.FeatureManager
import com.github.berserkr2k.coreplugin.infrastructure.ui.TablistService
import io.papermc.paper.command.brigadier.CommandSourceStack
import net.kyori.adventure.text.logger.slf4j.ComponentLogger
import net.kyori.adventure.text.minimessage.MiniMessage
import org.bukkit.plugin.java.JavaPlugin
import org.incendo.cloud.paper.PaperCommandManager
import java.nio.file.Path

class CorePlugin(
    private val paperLogger: ComponentLogger,
    private val dataFolderPath: Path
) : JavaPlugin() {

    lateinit var serviceRegistry: ServiceRegistry
        private set
    lateinit var placeholderBridge: LegacyPlaceholderBridge
        private set
    lateinit var commandManager: PaperCommandManager<CommandSourceStack>
        private set
    lateinit var reloadCoordinator: ReloadCoordinator
        private set

    private var services: CoreServices? = null
    private var tablistService: TablistService? = null
    private var featureManager: FeatureManager? = null

    override fun onEnable() {
        val coreServices = CoreServicesBootstrap.initialize(this, dataFolderPath)
        services = coreServices
        serviceRegistry = coreServices.registry
        placeholderBridge = coreServices.placeholderBridge
        commandManager = coreServices.commandManager
        reloadCoordinator = coreServices.reloadCoordinator

        tablistService = RuntimeModulesBootstrap.initialize(this, coreServices).tablistService

        try {
            featureManager = FeatureRegistryBootstrap.initialize(this, coreServices)
        } catch (e: Exception) {
            paperLogger.error("Error crítico al inicializar el CorePlugin: ${e.message}", e)
            server.pluginManager.disablePlugin(this)
        }
    }

    override fun onDisable() {
        val mm = MiniMessage.miniMessage()
        val shutdownList = mutableListOf<String>()

        MenuManager.shutdown()
        tablistService?.shutdown()

        services?.let { core ->
            core.profileRegistry.flushAllActive().join()
            shutdownList.add(" <gray>🔌 <red>Perfiles</red>        : <gold>[ PERSISTIDO ]</gold> (Guardando caché...)</gray>")
            core.databaseService.shutdown()
            shutdownList.add(" <gray>🔌 <red>Base de Datos</red>   : <gold>[ CERRADO ]</gold> (Pool Hikari...)</gray>")
        }
        shutdownList.add(" <gray>🔌 <red>Configuraciones</red> : <gold>[ CERRADO ]</gold> (Deteniendo hilos...)</gray>")
        featureManager?.let {
            it.disableAll()
            shutdownList.add(" <gray>🔌 <red>Features</red>        : <gold>[ DESACTIVADO ]</gold> (Lifecycle shutdown...)</gray>")
        }

        val summary = buildString {
            append("\n<dark_gray>======================================================</dark_gray>\n")
            append("<red><bold>          COREPLUGIN SHUTTING DOWN</bold></red>\n")
            append("<dark_gray>======================================================</dark_gray>\n")
            shutdownList.forEach { append(it).append('\n') }
            append("<dark_gray>======================================================</dark_gray>\n")
            append("<red>¡CorePlugin desactivado y datos persistidos con éxito!</red>\n")
            append("<dark_gray>======================================================</dark_gray>")
        }
        paperLogger.info(mm.deserialize(summary))
    }
}
