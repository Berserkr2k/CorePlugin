package com.github.berserkr2k.coreplugin.infrastructure.tablist

import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.api.core.lifecycle.Feature
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureContext
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureDescriptor
import com.github.berserkr2k.coreplugin.api.core.lifecycle.ReloadCoordinator
import com.github.berserkr2k.coreplugin.api.core.placeholder.PlaceholderService

class TablistFeature : Feature {
    override val descriptor = FeatureDescriptor(id = "tablist")

    private var tablistService: TablistService? = null

    override fun onEnable(context: FeatureContext) {
        val placeholderService = context.getService(PlaceholderService::class.java)
        val folderProvider = context.getService(FeatureFolderProvider::class.java)
        val service = TablistService(
            placeholderService = placeholderService,
            regionTaskScheduler = context.regionTaskScheduler,
            folderProvider = folderProvider,
            configService = context.configService
        )
        this.tablistService = service

        context.registerListener(service)
        context.getOptionalService(ReloadCoordinator::class.java)?.register("tablist", service)
    }

    override fun onDisable(context: FeatureContext) {
        tablistService?.shutdown()
        tablistService = null
    }
}
