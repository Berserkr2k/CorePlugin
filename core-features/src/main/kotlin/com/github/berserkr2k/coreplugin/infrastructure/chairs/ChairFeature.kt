package com.github.berserkr2k.coreplugin.infrastructure.chairs

import com.github.berserkr2k.coreplugin.api.core.lifecycle.Feature
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureContext
import com.github.berserkr2k.coreplugin.api.core.lifecycle.FeatureDescriptor

class ChairFeature : Feature {
    override val descriptor = FeatureDescriptor(id = "chairs")

    private var chairListener: ChairListener? = null

    override fun onEnable(context: FeatureContext) {
        val listener = ChairListener(
            plugin = context._plugin,
            messageService = context.messageService,
            regionTaskScheduler = context.regionTaskScheduler,
            taskScheduler = context.taskScheduler
        )
        this.chairListener = listener
        context.registerListener(listener)
    }

    override fun onDisable(context: FeatureContext) {
        chairListener?.shutdown()
        chairListener = null
    }
}
