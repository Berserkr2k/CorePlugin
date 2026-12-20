package com.github.berserkr2k.coreplugin.api.framework.regions

import org.bukkit.Location

interface RegionService {
    fun hasFlag(location: Location, flag: RegionFlag): Boolean
    fun getRegion(location: Location): Region?
    fun getRegions(location: Location): List<Region>
    fun getHighestPriorityRegion(location: Location): Region?

    /**
     * Registra una región en tiempo de ejecución en el motor espacial in-memory.
     * Cero operaciones de disco o persistencia.
     */
    fun registerRegion(
        id: String,
        worldName: String,
        priority: Int,
        minX: Int, minY: Int, minZ: Int,
        maxX: Int, maxY: Int, maxZ: Int,
        allowFlags: List<String>,
        denyFlags: List<String>,
        tags: Map<String, String>,
        type: RegionType
    ): Boolean

    /**
     * Elimina una región del motor espacial in-memory en tiempo de ejecución.
     */
    fun unregisterRegion(id: String): Boolean
}
