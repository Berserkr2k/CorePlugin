package com.github.berserkr2k.coreplugin.api

import com.github.berserkr2k.coreplugin.api.di.ServiceRegistry
import org.bukkit.Bukkit

/**
 * Fachada pública principal para que plugins externos accedan a los servicios compartidos de CorePlugin.
 */
object CorePluginAPI {

    @Volatile
    private var registryInstance: ServiceRegistry? = null

    /**
     * Inyecta la instancia global del ServiceRegistry (usado por CorePlugin durante el arranque).
     */
    @JvmStatic
    fun registerRegistry(serviceRegistry: ServiceRegistry) {
        this.registryInstance = serviceRegistry
    }

    /**
     * Obtiene el contenedor de inyección de dependencias (ServiceRegistry).
     */
    @JvmStatic
    fun getServiceRegistry(): ServiceRegistry {
        return registryInstance
            ?: Bukkit.getServicesManager().load(ServiceRegistry::class.java)
            ?: error("¡CorePlugin no está cargado o ServiceRegistry no se encuentra disponible!")
    }

    /**
     * Obtiene un servicio compartido de la plataforma.
     */
    @JvmStatic
    fun <T : Any> getService(serviceClass: Class<T>): T {
        return getServiceRegistry().get(serviceClass)
    }

    /**
     * Obtiene un servicio compartido opcional (o null si no está registrado).
     */
    @JvmStatic
    fun <T : Any> getOptionalService(serviceClass: Class<T>): T? {
        return try {
            getServiceRegistry().get(serviceClass)
        } catch (e: Exception) {
            null
        }
    }
}
