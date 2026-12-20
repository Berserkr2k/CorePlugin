package com.github.berserkr2k.coreplugin.infrastructure.anvil

import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.api.core.lifecycle.Feature
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureContext
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureDescriptor
import com.github.berserkr2k.coreplugin.api.core.lifecycle.ReloadCoordinator

class AnvilFeature : Feature {
    override val descriptor = FeatureDescriptor(id = "anvil")

    override fun onEnable(context: FeatureContext) {
        val folderProvider = context.getService(FeatureFolderProvider::class.java)
        val module = AnvilModule(
            plugin = context._plugin,
            taskScheduler = context.taskScheduler,
            folderProvider = folderProvider,
            configService = context.configService
        )
        context.getOptionalService(ReloadCoordinator::class.java)?.register("anvil", module)
    }
}
