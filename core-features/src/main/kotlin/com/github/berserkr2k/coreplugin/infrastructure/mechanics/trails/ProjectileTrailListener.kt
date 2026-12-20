package com.github.berserkr2k.coreplugin.infrastructure.mechanics.trails

import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import com.destroystokyo.paper.ParticleBuilder
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.ProjectileLaunchEvent
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.bukkit.util.Vector

import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import com.github.berserkr2k.coreplugin.api.core.scheduler.TaskScheduler

class ProjectileTrailListener(
    private val plugin: Plugin,
    private val trailManager: ProjectileTrailManager,
    private val taskScheduler: TaskScheduler
) : Listener {
 
    private val trailKey = NamespacedKey(plugin, "projectile_trail_id")

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onProjectileLaunch(event: ProjectileLaunchEvent) {
        val proj = event.entity
        
        // Solo aplicar estelas a proyectiles de armas (Bows, Crossbows, Tridents), no huevos, bolas de nieve, etc.
        if (proj !is org.bukkit.entity.AbstractArrow) {
            return
        }

        val shooter = proj.shooter as? Player

        // 1. Resolver qué estela aplicar (prioridad: PDC del proyectil > cosmético del jugador)
        val pdcTrailId = proj.persistentDataContainer.get(trailKey, PersistentDataType.STRING)
        var playerTrailId = if (shooter != null) trailManager.getActiveTrail(shooter.uniqueId) else null
        
        // Auto-reparación dinámica de permisos
        if (shooter != null && playerTrailId != null) {
            val playerConfig = trailManager.trails[playerTrailId.lowercase()]
            if (playerConfig != null && !shooter.hasPermission(playerConfig.permission)) {
                // El jugador ya no tiene permiso. Limpiar su perfil y dejar dirty.
                trailManager.savePlayerTrail(shooter.uniqueId, null)
                playerTrailId = null
            }
        }

        val finalTrailId = pdcTrailId ?: playerTrailId ?: return
        val config = trailManager.trails[finalTrailId.lowercase()] ?: return

        // 2. Iniciar seguimiento regional seguro (Folia-ready)
        var prevLoc = proj.location.clone()
        var angleState = 0.0
        var tickCounter = 0

        // El planificador de la entidad garantiza que se ejecute en el hilo regional correcto
        proj.scheduler.runAtFixedRate(plugin, { task ->
            if (!proj.isValid || proj.isDead || proj.isOnGround || proj.location.y < proj.world.minHeight - 64.0 || tickCounter > 600) {
                task.cancel()
                return@runAtFixedRate
            }

            tickCounter++
            val currLoc = proj.location
            val velocity = proj.velocity
            val velLength = velocity.length()

            // 2.2. Verificar condiciones dinámicas antes de emitir partículas
            if (!checkConditions(shooter, proj, config.conditions)) {
                return@runAtFixedRate
            }

            // Calcular intervalo de ticks adaptativo según MSPT y velocidad
            val interval = trailManager.getDynamicInterval(config.baseInterval, velLength)

            if (tickCounter % interval != 0) {
                return@runAtFixedRate
            }

            // Evaluar emisión en ráfagas (BURST)
            val isBurstMode = config.emissionMode.uppercase() == "BURST"
            val activeBurstCount = if (isBurstMode) {
                if (tickCounter % (config.burstEvery * interval) == 0) {
                    config.burstCount
                } else {
                    0
                }
            } else {
                config.particleCount
            }

            // Si es modo ráfaga y este tick no toca ráfaga, saltar
            if (isBurstMode && activeBurstCount == 0) {
                return@runAtFixedRate
            }

            val pPrev = prevLoc
            val pCurr = currLoc
            val dir = if (velLength > 0.001) velocity.normalize() else Vector(0.0, 1.0, 0.0)
            val currentAngle = angleState

            // Actualizar referencias regionales
            prevLoc = pCurr
            angleState += velLength * config.spiralSpeed

            // Pre-calcular base ortonormal perpendicular a la trayectoria
            val temp = if (Math.abs(dir.x) < 0.9) Vector(1.0, 0.0, 0.0) else Vector(0.0, 1.0, 0.0)
            val v = dir.getCrossProduct(temp).normalize()
            val w = dir.getCrossProduct(v).normalize()

            val x1 = pPrev.x
            val y1 = pPrev.y
            val z1 = pPrev.z

            val x2 = pCurr.x
            val y2 = pCurr.y
            val z2 = pCurr.z

            val dx = x2 - x1
            val dy = y2 - y1
            val dz = z2 - z1

            val dist = Math.sqrt(dx * dx + dy * dy + dz * dz)
            val world = pCurr.world

            if (dist < 0.05) {
                spawnParticleAt(world, x2, y2, z2, config, currentAngle, v, w, activeBurstCount, velLength)
            } else {
                // Interpolación espacial basada en la densidad (partículas por bloque)
                val particleSteps = Math.max(1, (dist * config.density).toInt())
                for (i in 0 until particleSteps) {
                    val fraction = i.toDouble() / particleSteps
                    val ix = x1 + dx * fraction
                    val iy = y1 + dy * fraction
                    val iz = z1 + dz * fraction
                    val stepDist = dist * fraction
                    val interpolatedAngle = currentAngle + (stepDist * config.spiralSpeed)
                    
                    spawnParticleAt(world, ix, iy, iz, config, interpolatedAngle, v, w, activeBurstCount, velLength)
                }
            }
        }, null, 1L, 1L)
    }

    private fun spawnParticleAt(
        world: org.bukkit.World,
        x: Double,
        y: Double,
        z: Double,
        config: TrailConfig,
        angle: Double,
        v: Vector,
        w: Vector,
        activeCount: Int,
        velLength: Double
    ) {
        // 1. Renderizar partícula base
        spawnSingleParticle(
            world, x, y, z, config, angle, v, w,
            config.cachedParticle, config.cachedDataType, activeCount, config.speed,
            config.spiralRadius, config.offsetX, config.offsetY, config.offsetZ, velLength
        )

        // 2. Renderizar capas adicionales configuradas (layers)
        config.layers.forEach { layer ->
            val layerCount = if (config.emissionMode.uppercase() == "BURST") {
                // Escalar proporcionalmente al tamaño de ráfaga activo
                ((layer.count.toDouble() / config.particleCount.coerceAtLeast(1)) * activeCount).toInt().coerceAtLeast(1)
            } else {
                layer.count
            }

            spawnSingleParticle(
                world, x, y, z, config, angle, v, w,
                layer.cachedParticle, layer.cachedDataType, layerCount, layer.speed,
                layer.radius, layer.offsetX, layer.offsetY, layer.offsetZ, velLength
            )
        }
    }

    private fun spawnSingleParticle(
        world: org.bukkit.World,
        x: Double,
        y: Double,
        z: Double,
        config: TrailConfig,
        angle: Double,
        v: Vector,
        w: Vector,
        particleType: Particle,
        cachedDataType: CachedParticleDataType,
        count: Int,
        speed: Double,
        radius: Double,
        offsetX: Double,
        offsetY: Double,
        offsetZ: Double,
        velLength: Double
    ) {
        // --- APLICACIÓN DE MODIFICADORES ---

        // 1. randomness: añadir ruido de dispersión aleatoria sin reservar vectores
        val randX: Double
        val randY: Double
        val randZ: Double
        if (config.randomness > 0.0) {
            randX = (Math.random() - 0.5) * config.randomness
            randY = (Math.random() - 0.5) * config.randomness
            randZ = (Math.random() - 0.5) * config.randomness
        } else {
            randX = 0.0
            randY = 0.0
            randZ = 0.0
        }

        // 2. pulse: oscilar el radio en función del ángulo tridimensional
        val pulseScale = if (config.pulse) {
            (Math.sin(angle * 2.0) + 1.2) / 1.5
        } else {
            1.0
        }
        val activeRadius = radius * pulseScale

        // 3. speedScaling: escalar el spread físico de partículas según la inercia del proyectil
        val activeSpeed = if (config.speedScaling) {
            speed * (velLength / 1.5).coerceIn(0.5, 2.5)
        } else {
            speed
        }

        // 4. lifetimeFade & colorGradients
        val parsedColors = config.cachedColors
        val activeColor = if (parsedColors.isNotEmpty()) {
            val factor = ((angle % (2.0 * Math.PI)) / (2.0 * Math.PI)).toFloat()
            getGradientColor(parsedColors, factor)
        } else {
            org.bukkit.Color.fromRGB(config.colorR, config.colorG, config.colorB)
        }

        val builder = ParticleBuilder(particleType)
            .count(count)
            .offset(offsetX + randX, offsetY + randY, offsetZ + randZ)
            .speed(activeSpeed)

        if (cachedDataType != CachedParticleDataType.NONE) {
            try {
                when (cachedDataType) {
                    CachedParticleDataType.FLOAT -> {
                        builder.data(1.0f)
                    }
                    CachedParticleDataType.COLOR -> {
                        builder.data(activeColor)
                    }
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
                        builder.data(org.bukkit.Particle.DustTransition(activeColor, org.bukkit.Color.WHITE, size))
                    }
                    CachedParticleDataType.BLOCK -> {
                        builder.data(org.bukkit.Bukkit.createBlockData(org.bukkit.Material.AMETHYST_BLOCK))
                    }
                    CachedParticleDataType.ITEM -> {
                        builder.data(org.bukkit.inventory.ItemStack(org.bukkit.Material.AMETHYST_SHARD))
                    }
                    else -> {}
                }
            } catch (e: Exception) {
                // Silenciosamente capturar y reaccionar si ocurre algún problema con la inyección
            }
        }

        // --- MATEMÁTICAS 3D Y EFECTOS GEOMÉTRICOS ---
        when (config.cachedStyle) {
            TrailStyle.LINEAR -> {
                val fx = x + randX
                val fy = y + randY
                val fz = z + randZ

                val finalLoc = org.bukkit.Location(world, fx, fy, fz)
                builder.location(finalLoc)
                builder.spawn()
            }
            TrailStyle.SPIRAL, TrailStyle.HELIX -> {
                val cos = Math.cos(angle) * activeRadius
                val sin = Math.sin(angle) * activeRadius
                val fx = x + (v.x * cos + w.x * sin) + randX
                val fy = y + (v.y * cos + w.y * sin) + randY
                val fz = z + (v.z * cos + w.z * sin) + randZ

                val finalLoc = org.bukkit.Location(world, fx, fy, fz)
                builder.location(finalLoc)
                builder.spawn()
            }
            TrailStyle.DOUBLE_HELIX -> {
                // Hélice A
                val cosA = Math.cos(angle) * activeRadius
                val sinA = Math.sin(angle) * activeRadius
                val fxA = x + (v.x * cosA + w.x * sinA) + randX
                val fyA = y + (v.y * cosA + w.y * sinA) + randY
                val fzA = z + (v.z * cosA + w.z * sinA) + randZ

                builder.location(org.bukkit.Location(world, fxA, fyA, fzA))
                builder.spawn()

                // Hélice B (Rotada 180° / PI)
                val cosB = Math.cos(angle + Math.PI) * activeRadius
                val sinB = Math.sin(angle + Math.PI) * activeRadius
                val fxB = x + (v.x * cosB + w.x * sinB) + randX
                val fyB = y + (v.y * cosB + w.y * sinB) + randY
                val fzB = z + (v.z * cosB + w.z * sinB) + randZ

                val finalLoc = org.bukkit.Location(world, fxB, fyB, fzB)
                builder.location(finalLoc)
                builder.spawn()
            }
            TrailStyle.ORBIT -> {
                val cos = Math.cos(angle * 2.0) * activeRadius
                val sin = Math.sin(angle * 2.0) * activeRadius
                val fx = x + (v.x * cos + w.x * sin) + randX
                val fy = y + (v.y * cos + w.y * sin) + randY
                val fz = z + (v.z * cos + w.z * sin) + randZ

                val finalLoc = org.bukkit.Location(world, fx, fy, fz)
                builder.location(finalLoc)
                builder.spawn()
            }
            TrailStyle.RIBBON, TrailStyle.WAVE -> {
                val waveOffset = Math.sin(angle * config.waveSpeed) * config.waveAmplitude
                val fx = x + (v.x * waveOffset) + randX
                val fy = y + (v.y * waveOffset) + randY
                val fz = z + (v.z * waveOffset) + randZ

                val finalLoc = org.bukkit.Location(world, fx, fy, fz)
                builder.location(finalLoc)
                builder.spawn()
            }
            TrailStyle.CHAOS -> {
                val chaosScale = activeRadius * (1.0 + config.randomness * (Math.random() - 0.5))
                val randAngle = Math.random() * 2.0 * Math.PI
                val cos = Math.cos(randAngle) * chaosScale
                val sin = Math.sin(randAngle) * chaosScale
                val fx = x + (v.x * cos + w.x * sin) + randX
                val fy = y + (v.y * cos + w.y * sin) + randY
                val fz = z + (v.z * cos + w.z * sin) + randZ

                val finalLoc = org.bukkit.Location(world, fx, fy, fz)
                builder.location(finalLoc)
                builder.spawn()
            }
            TrailStyle.VORTEX -> {
                val arms = 3
                for (arm in 0 until arms) {
                    val armOffsetAngle = arm * (2.0 * Math.PI / arms)
                    val currentRadius = activeRadius * (0.3 + 0.7 * Math.sin(angle + armOffsetAngle))
                    val cos = Math.cos(angle + armOffsetAngle) * currentRadius
                    val sin = Math.sin(angle + armOffsetAngle) * currentRadius

                    val fx = x + (v.x * cos + w.x * sin) + randX
                    val fy = y + (v.y * cos + w.y * sin) + randY
                    val fz = z + (v.z * cos + w.z * sin) + randZ

                    val armLoc = org.bukkit.Location(world, fx, fy, fz)
                    val armBuilder = builder.clone().location(armLoc)

                    if (cachedDataType == CachedParticleDataType.DUST) {
                        armBuilder.data(builder.data())
                    }
                    armBuilder.spawn()
                }
            }
        }
    }

    // --- SISTEMA DE CONDICIONES COMPATIBLE Y SEGURO ---
    private fun checkConditions(shooter: Player?, proj: Projectile, conditions: List<String>): Boolean {
        if (conditions.isEmpty()) return true
        for (cond in conditions) {
            when (cond.uppercase()) {
                "SNEAKING" -> {
                    if (shooter == null || !shooter.isSneaking) return false
                }
                "IN_WATER" -> {
                    if (!proj.location.block.isLiquid) return false
                }
                "ON_FIRE" -> {
                    if (proj.fireTicks <= 0) return false
                }
                "GLIDING" -> {
                    if (shooter == null || !shooter.isGliding) return false
                }
            }
        }
        return true
    }

    // --- UTILIDADES DE TRATAMIENTO DE COLOR Y GRADIENTES ---
    private fun interpolateColor(c1: org.bukkit.Color, c2: org.bukkit.Color, ratio: Float): org.bukkit.Color {
        val r = (c1.red + ratio * (c2.red - c1.red)).toInt().coerceIn(0, 255)
        val g = (c1.green + ratio * (c2.green - c1.green)).toInt().coerceIn(0, 255)
        val b = (c1.blue + ratio * (c2.blue - c1.blue)).toInt().coerceIn(0, 255)
        return org.bukkit.Color.fromRGB(r, g, b)
    }

    private fun getGradientColor(colors: List<org.bukkit.Color>, factor: Float): org.bukkit.Color {
        if (colors.isEmpty()) return org.bukkit.Color.WHITE
        if (colors.size == 1) return colors[0]

        val size = colors.size
        val scaledFactor = factor.coerceIn(0.0f, 1.0f) * (size - 1)
        val index = scaledFactor.toInt()
        val nextIndex = (index + 1).coerceAtMost(size - 1)
        val ratio = scaledFactor - index

        return interpolateColor(colors[index], colors[nextIndex], ratio)
    }
}
