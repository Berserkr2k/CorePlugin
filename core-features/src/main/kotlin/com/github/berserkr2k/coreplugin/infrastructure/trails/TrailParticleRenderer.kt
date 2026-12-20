package com.github.berserkr2k.coreplugin.infrastructure.trails

import com.destroystokyo.paper.ParticleBuilder
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.World
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Vector

internal data class TrailSample(
    val world: World,
    val x: Double,
    val y: Double,
    val z: Double,
    val angle: Double,
    val v: Vector,
    val w: Vector,
    val velLength: Double
)

private data class LayerRenderSpec(
    val particle: Particle,
    val dataType: CachedParticleDataType,
    val count: Int,
    val speed: Double,
    val radius: Double,
    val offsetX: Double,
    val offsetY: Double,
    val offsetZ: Double
)

internal object TrailParticleRenderer {

    fun spawnAt(sample: TrailSample, config: TrailConfig, activeCount: Int) {
        val baseSpec = LayerRenderSpec(
            particle = config.cachedParticle,
            dataType = config.cachedDataType,
            count = activeCount,
            speed = config.speed,
            radius = config.spiralRadius,
            offsetX = config.offsetX,
            offsetY = config.offsetY,
            offsetZ = config.offsetZ
        )
        spawnSingle(sample, config, baseSpec)

        val isBurst = config.emissionMode.equals("BURST", ignoreCase = true)
        config.layers.forEach { layer ->
            val layerCount = if (isBurst) {
                ((layer.count.toDouble() / config.particleCount.coerceAtLeast(1)) * activeCount).toInt().coerceAtLeast(1)
            } else {
                layer.count
            }
            val layerSpec = LayerRenderSpec(
                particle = layer.cachedParticle,
                dataType = layer.cachedDataType,
                count = layerCount,
                speed = layer.speed,
                radius = layer.radius,
                offsetX = layer.offsetX,
                offsetY = layer.offsetY,
                offsetZ = layer.offsetZ
            )
            spawnSingle(sample, config, layerSpec)
        }
    }

    private fun spawnSingle(sample: TrailSample, config: TrailConfig, spec: LayerRenderSpec) {
        val randX = if (config.randomness > 0.0) (Math.random() - 0.5) * config.randomness else 0.0
        val randY = if (config.randomness > 0.0) (Math.random() - 0.5) * config.randomness else 0.0
        val randZ = if (config.randomness > 0.0) (Math.random() - 0.5) * config.randomness else 0.0
        val activeRadius = if (config.pulse) spec.radius * ((Math.sin(sample.angle * 2.0) + 1.2) / 1.5) else spec.radius

        val builder = buildParticleBuilder(sample, config, spec, randX, randY, randZ)
        spawnByStyle(builder, sample, config, spec.dataType, activeRadius, randX, randY, randZ)
    }

    private fun buildParticleBuilder(
        sample: TrailSample,
        config: TrailConfig,
        spec: LayerRenderSpec,
        randX: Double,
        randY: Double,
        randZ: Double
    ): ParticleBuilder {
        val activeSpeed = if (config.speedScaling) spec.speed * (sample.velLength / 1.5).coerceIn(0.5, 2.5) else spec.speed
        val activeColor = resolveActiveColor(config, sample.angle)
        val builder = ParticleBuilder(spec.particle)
            .count(spec.count)
            .offset(spec.offsetX + randX, spec.offsetY + randY, spec.offsetZ + randZ)
            .speed(activeSpeed)

        applyParticleData(builder, spec.dataType, config, activeColor, sample.angle)
        return builder
    }

    private fun resolveActiveColor(config: TrailConfig, angle: Double): Color {
        val parsedColors = config.cachedColors
        if (parsedColors.isEmpty()) {
            return Color.fromRGB(config.colorR, config.colorG, config.colorB)
        }
        val factor = ((angle % (2.0 * Math.PI)) / (2.0 * Math.PI)).toFloat()
        return getGradientColor(parsedColors, factor)
    }

    private fun applyParticleData(
        builder: ParticleBuilder,
        dataType: CachedParticleDataType,
        config: TrailConfig,
        activeColor: Color,
        angle: Double
    ) {
        if (dataType == CachedParticleDataType.NONE) return
        try {
            when (dataType) {
                CachedParticleDataType.FLOAT -> builder.data(1.0f)
                CachedParticleDataType.COLOR -> builder.data(activeColor)
                CachedParticleDataType.DUST -> {
                    val size = if (config.lifetimeFade) {
                        config.dustSize * (1.0f - ((angle % (4.0 * Math.PI)) / (5.0 * Math.PI)).toFloat().coerceIn(0.0f, 0.5f))
                    } else {
                        config.dustSize
                    }
                    builder.data(Particle.DustOptions(activeColor, size))
                }
                CachedParticleDataType.DUST_TRANSITION -> {
                    val size = if (config.lifetimeFade) config.dustSize * 0.8f else config.dustSize
                    builder.data(Particle.DustTransition(activeColor, Color.WHITE, size))
                }
                CachedParticleDataType.BLOCK -> builder.data(Bukkit.createBlockData(Material.AMETHYST_BLOCK))
                CachedParticleDataType.ITEM -> builder.data(ItemStack(Material.AMETHYST_SHARD))
                else -> Unit
            }
        } catch (_: Exception) {
            // Ignored when a particle rejects optional data payload
        }
    }

    private fun spawnByStyle(
        builder: ParticleBuilder,
        sample: TrailSample,
        config: TrailConfig,
        dataType: CachedParticleDataType,
        activeRadius: Double,
        randX: Double,
        randY: Double,
        randZ: Double
    ) {
        when (config.cachedStyle) {
            TrailStyle.LINEAR -> spawnAtOffset(builder, sample, 0.0, 0.0, randX, randY, randZ)
            TrailStyle.SPIRAL, TrailStyle.HELIX -> spawnPolar(builder, sample, sample.angle, activeRadius, randX, randY, randZ)
            TrailStyle.DOUBLE_HELIX -> {
                spawnPolar(builder, sample, sample.angle, activeRadius, randX, randY, randZ)
                spawnPolar(builder, sample, sample.angle + Math.PI, activeRadius, randX, randY, randZ)
            }
            TrailStyle.ORBIT -> spawnPolar(builder, sample, sample.angle * 2.0, activeRadius, randX, randY, randZ)
            TrailStyle.RIBBON, TrailStyle.WAVE -> {
                val waveOffset = Math.sin(sample.angle * config.waveSpeed) * config.waveAmplitude
                spawnAtOffset(builder, sample, sample.v.x * waveOffset, sample.v.z * waveOffset, randX, randY, randZ, sample.v.y * waveOffset)
            }
            TrailStyle.CHAOS -> {
                val chaosScale = activeRadius * (1.0 + config.randomness * (Math.random() - 0.5))
                spawnPolar(builder, sample, Math.random() * 2.0 * Math.PI, chaosScale, randX, randY, randZ)
            }
            TrailStyle.VORTEX -> spawnVortex(builder, sample, dataType, activeRadius, randX, randY, randZ)
        }
    }

    private fun spawnPolar(
        builder: ParticleBuilder,
        sample: TrailSample,
        theta: Double,
        radius: Double,
        randX: Double,
        randY: Double,
        randZ: Double
    ) {
        val cos = Math.cos(theta) * radius
        val sin = Math.sin(theta) * radius
        val loc = Location(
            sample.world,
            sample.x + (sample.v.x * cos + sample.w.x * sin) + randX,
            sample.y + (sample.v.y * cos + sample.w.y * sin) + randY,
            sample.z + (sample.v.z * cos + sample.w.z * sin) + randZ
        )
        builder.location(loc).spawn()
    }

    private fun spawnAtOffset(
        builder: ParticleBuilder,
        sample: TrailSample,
        ox: Double,
        oz: Double,
        randX: Double,
        randY: Double,
        randZ: Double,
        oy: Double = 0.0
    ) {
        builder.location(Location(sample.world, sample.x + ox + randX, sample.y + oy + randY, sample.z + oz + randZ)).spawn()
    }

    private fun spawnVortex(
        builder: ParticleBuilder,
        sample: TrailSample,
        dataType: CachedParticleDataType,
        activeRadius: Double,
        randX: Double,
        randY: Double,
        randZ: Double
    ) {
        val arms = 3
        for (arm in 0 until arms) {
            val armOffsetAngle = arm * (2.0 * Math.PI / arms)
            val currentRadius = activeRadius * (0.3 + 0.7 * Math.sin(sample.angle + armOffsetAngle))
            val cos = Math.cos(sample.angle + armOffsetAngle) * currentRadius
            val sin = Math.sin(sample.angle + armOffsetAngle) * currentRadius
            val armLoc = Location(
                sample.world,
                sample.x + (sample.v.x * cos + sample.w.x * sin) + randX,
                sample.y + (sample.v.y * cos + sample.w.y * sin) + randY,
                sample.z + (sample.v.z * cos + sample.w.z * sin) + randZ
            )
            val armBuilder = builder.clone().location(armLoc)
            if (dataType == CachedParticleDataType.DUST) {
                armBuilder.data(builder.data())
            }
            armBuilder.spawn()
        }
    }

    private fun interpolateColor(c1: Color, c2: Color, ratio: Float): Color {
        val r = (c1.red + ratio * (c2.red - c1.red)).toInt().coerceIn(0, 255)
        val g = (c1.green + ratio * (c2.green - c1.green)).toInt().coerceIn(0, 255)
        val b = (c1.blue + ratio * (c2.blue - c1.blue)).toInt().coerceIn(0, 255)
        return Color.fromRGB(r, g, b)
    }

    private fun getGradientColor(colors: List<Color>, factor: Float): Color {
        if (colors.isEmpty()) return Color.WHITE
        if (colors.size == 1) return colors[0]

        val size = colors.size
        val scaledFactor = factor.coerceIn(0.0f, 1.0f) * (size - 1)
        val index = scaledFactor.toInt()
        val nextIndex = (index + 1).coerceAtMost(size - 1)
        val ratio = scaledFactor - index
        return interpolateColor(colors[index], colors[nextIndex], ratio)
    }
}
