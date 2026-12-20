package com.github.berserkr2k.coreplugin.samples.protection

import com.github.berserkr2k.coreplugin.api.di.ServiceRegistry
import com.github.berserkr2k.coreplugin.api.framework.shop.ShopService
import org.bukkit.plugin.java.JavaPlugin

/**
 * Sample plugin demonstrating external Shop API provider registration.
 * Note: Purpose: Reference implementation demonstrating the recommended integration pattern for third-party plugins. It is not used by CorePlugin itself.
 */
class ProtectionShopPlugin : JavaPlugin() {

    private var provider: ProtectionShopProvider? = null

    override fun onEnable() {
        val registry = server.servicesManager.load(ServiceRegistry::class.java)
        val shopService = registry?.get(ShopService::class.java)

        if (shopService != null) {
            val provider = ProtectionShopProvider(this)
            shopService.registerProvider(provider)
            this.provider = provider
            logger.info("ProtectionShopProvider successfully registered with CorePlugin ShopService.")
        } else {
            logger.warning("CorePlugin ShopService not found in ServicesManager!")
        }
    }

    override fun onDisable() {
        val registry = server.servicesManager.load(ServiceRegistry::class.java)
        val shopService = registry?.get(ShopService::class.java)
        provider?.let { shopService?.unregisterProvider(it) }
    }
}
