package com.github.berserkr2k.coreplugin.infrastructure.regions.event

/**
 * Redirección de compatibilidad. Los eventos oficiales residen en core-api.
 */
@Deprecated(
    "Usa com.github.berserkr2k.coreplugin.api.framework.regions.events.PlayerRegionEnterEvent desde core-api",
    ReplaceWith("com.github.berserkr2k.coreplugin.api.framework.regions.events.PlayerRegionEnterEvent", "com.github.berserkr2k.coreplugin.api.framework.regions.events.PlayerRegionEnterEvent")
)
typealias PlayerRegionEnterEvent = com.github.berserkr2k.coreplugin.api.framework.regions.events.PlayerRegionEnterEvent

@Deprecated(
    "Usa com.github.berserkr2k.coreplugin.api.framework.regions.events.PlayerRegionLeaveEvent desde core-api",
    ReplaceWith("com.github.berserkr2k.coreplugin.api.framework.regions.events.PlayerRegionLeaveEvent", "com.github.berserkr2k.coreplugin.api.framework.regions.events.PlayerRegionLeaveEvent")
)
typealias PlayerRegionLeaveEvent = com.github.berserkr2k.coreplugin.api.framework.regions.events.PlayerRegionLeaveEvent
