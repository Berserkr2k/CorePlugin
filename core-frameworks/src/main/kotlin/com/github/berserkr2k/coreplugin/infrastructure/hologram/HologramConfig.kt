package com.github.berserkr2k.coreplugin.infrastructure.hologram

import org.spongepowered.configurate.objectmapping.ConfigSerializable

@ConfigSerializable
data class HologramConfig(
    val id: String = "default",
    val world: String = "world",
    val x: Double = 0.0,
    val y: Double = 0.0,
    val z: Double = 0.0,
    val lines: List<String> = emptyList(),
    val clickCommands: Map<Int, String> = emptyMap(),
    val lineSpacing: Double = 0.28,
    val backgroundColor: Int = 1073741824, // 0x40000000
    val updateStrategy: UpdateStrategy = UpdateStrategy.PERIODIC,
    val updateIntervalTicks: Long = 1200L, // in ticks
    val renderDistance: Int = 48
)
