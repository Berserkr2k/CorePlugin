package com.github.berserkr2k.coreplugin.infrastructure.mechanics.trails

import com.github.berserkr2k.coreplugin.api.config.ItemConfig
import org.spongepowered.configurate.objectmapping.ConfigSerializable

@ConfigSerializable
data class TrailLayerConfig(
    val particle: String = "FLAME",
    val count: Int = 1,
    val speed: Double = 0.015,
    val radius: Double = 0.28,
    val offsetX: Double = 0.0,
    val offsetY: Double = 0.0,
    val offsetZ: Double = 0.0
) {
    @Transient
    lateinit var cachedParticle: org.bukkit.Particle

    @Transient
    var cachedDataType: CachedParticleDataType = CachedParticleDataType.NONE

    fun initCache() {
        cachedParticle = try {
            org.bukkit.Particle.valueOf(particle.uppercase())
        } catch (e: Exception) {
            org.bukkit.Particle.FLAME
        }
        val dataTypeClass = try {
            cachedParticle.dataType
        } catch (e: Exception) {
            Void::class.java
        }
        cachedDataType = when (dataTypeClass) {
            java.lang.Float::class.java -> CachedParticleDataType.FLOAT
            org.bukkit.Color::class.java -> CachedParticleDataType.COLOR
            org.bukkit.Particle.DustOptions::class.java -> CachedParticleDataType.DUST
            org.bukkit.Particle.DustTransition::class.java -> CachedParticleDataType.DUST_TRANSITION
            org.bukkit.block.data.BlockData::class.java -> CachedParticleDataType.BLOCK
            org.bukkit.inventory.ItemStack::class.java -> CachedParticleDataType.ITEM
            else -> CachedParticleDataType.NONE
        }
    }
}

@ConfigSerializable
data class TrailConfig(
    val id: String = "fire",
    val permission: String = "core.trail.use.fire",
    val particleType: String = "FLAME",
    val particleCount: Int = 1,
    val baseInterval: Int = 2,
    val density: Double = 3.0,
    val speed: Double = 0.02,
    val offsetX: Double = 0.05,
    val offsetY: Double = 0.05,
    val offsetZ: Double = 0.05,
    val colorR: Int = 255,
    val colorG: Int = 255,
    val colorB: Int = 255,
    val dustSize: Float = 1.0f,
    val style: String = "LINEAR", // LINEAR, SPIRAL, DOUBLE_HELIX, ORBIT, RIBBON, CHAOS, HELIX, VORTEX
    val spiralRadius: Double = 0.35,
    val spiralSpeed: Double = 2.5,
    val waveAmplitude: Double = 0.35,
    val waveSpeed: Double = 3.0,
    val randomness: Double = 0.0,
    val pulse: Boolean = false,
    val speedScaling: Boolean = false,
    val lifetimeFade: Boolean = false,
    val emissionMode: String = "CONTINUOUS", // CONTINUOUS, BURST
    val burstEvery: Int = 3,
    val burstCount: Int = 10,
    val layers: List<TrailLayerConfig> = emptyList(),
    val modifiers: List<String> = emptyList(),
    val conditions: List<String> = emptyList(),
    val animations: List<String> = emptyList(),
    val gradient: List<String> = emptyList(),
    val gradients: List<String> = emptyList(),
    val guiSlot: Int = -1,
    val item: ItemConfig = ItemConfig(
        material = "FLINT_AND_STEEL",
        displayName = "<red><bold>Estela de Fuego</bold></red>",
        lore = listOf("<gray>Una ardiente estela de fuego</gray>", "<gray>que rodea tus proyectiles.</gray>")
    )
) {
    val displayName: String
        get() = item.displayName ?: "<red><bold>Estela $id</bold></red>"

    @Transient
    lateinit var cachedParticle: org.bukkit.Particle

    @Transient
    var cachedColors: List<org.bukkit.Color> = emptyList()

    @Transient
    lateinit var cachedStyle: TrailStyle

    @Transient
    var cachedDataType: CachedParticleDataType = CachedParticleDataType.NONE

    fun initCache() {
        cachedParticle = try {
            org.bukkit.Particle.valueOf(particleType.uppercase())
        } catch (e: Exception) {
            org.bukkit.Particle.FLAME
        }
        cachedStyle = try {
            TrailStyle.valueOf(style.uppercase())
        } catch (e: Exception) {
            TrailStyle.LINEAR
        }
        val parsed = mutableListOf<org.bukkit.Color>()
        (gradient + gradients).forEach { hex ->
            val cleanHex = hex.replace("#", "")
            try {
                val r = cleanHex.substring(0, 2).toInt(16)
                val g = cleanHex.substring(2, 4).toInt(16)
                val b = cleanHex.substring(4, 6).toInt(16)
                parsed.add(org.bukkit.Color.fromRGB(r, g, b))
            } catch (_: Exception) {}
        }
        cachedColors = parsed
        
        val dataTypeClass = try {
            cachedParticle.dataType
        } catch (e: Exception) {
            Void::class.java
        }
        cachedDataType = when (dataTypeClass) {
            java.lang.Float::class.java -> CachedParticleDataType.FLOAT
            org.bukkit.Color::class.java -> CachedParticleDataType.COLOR
            org.bukkit.Particle.DustOptions::class.java -> CachedParticleDataType.DUST
            org.bukkit.Particle.DustTransition::class.java -> CachedParticleDataType.DUST_TRANSITION
            org.bukkit.block.data.BlockData::class.java -> CachedParticleDataType.BLOCK
            org.bukkit.inventory.ItemStack::class.java -> CachedParticleDataType.ITEM
            else -> CachedParticleDataType.NONE
        }

        layers.forEach { it.initCache() }
    }
}
