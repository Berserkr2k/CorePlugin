package com.github.berserkr2k.coreplugin.infrastructure.mechanics.trails

import com.github.berserkr2k.coreplugin.api.core.database.DatabaseService
import java.util.UUID
import java.util.concurrent.CompletableFuture

/**
 * Isolates all SQL operations for the Projectile Trails feature.
 *
 * Tables owned:
 * - [core_player_projectile_trails] — stores the active trail selection per user.
 * - [core_users]                    — read-only user ID lookup.
 *
 * Thread contract:
 * - All methods return [CompletableFuture] resolved on the database thread-pool.
 * - Callers must never [CompletableFuture.join] on the main/region thread.
 *
 * Bukkit-free by design — no org.bukkit imports allowed in this class.
 */
class ProjectileTrailRepository(private val databaseService: DatabaseService) {

    /**
     * Loads the trail ID currently stored in the database for [uuid].
     * Returns null if no trail has been saved for this player yet.
     */
    fun findTrailId(uuid: UUID): CompletableFuture<String?> {
        val sql = """
            SELECT t.trail_id FROM core_player_projectile_trails t
            JOIN core_users u ON t.user_id = u.id
            WHERE u.uuid = ?
        """.trimIndent()
        val db = databaseService.getDatabase("trails")
        return db.querySingle(
            sql,
            { rs -> rs.getString("trail_id") },
            uuid.toString()
        )
    }

    /**
     * Persists the trail selection for [uuid] in the database.
     *
     * - If [trailId] is null, any existing row is deleted (trail deselected).
     * - If [trailId] is non-null, an upsert is performed (insert or update).
     *
     * @return [CompletableFuture<Void>] completing normally on success, exceptionally on failure.
     */
    fun saveTrailId(uuid: UUID, trailId: String?): CompletableFuture<Void> {
        val db = databaseService.getDatabase("trails")
        return db.executeTransaction { conn ->
            var userId = -1
            conn.prepareStatement("SELECT id FROM core_users WHERE uuid = ?").use { stmt ->
                stmt.setString(1, uuid.toString())
                stmt.executeQuery().use { rs ->
                    if (rs.next()) userId = rs.getInt("id")
                }
            }
            if (userId == -1) return@executeTransaction

            if (trailId == null) {
                conn.prepareStatement("DELETE FROM core_player_projectile_trails WHERE user_id = ?").use { stmt ->
                    stmt.setInt(1, userId)
                    stmt.executeUpdate()
                }
            } else {
                val upsertSql = "INSERT INTO core_player_projectile_trails (user_id, trail_id) VALUES (?, ?) " +
                    "ON CONFLICT(user_id) DO UPDATE SET trail_id = excluded.trail_id"
                conn.prepareStatement(upsertSql).use { stmt ->
                    stmt.setInt(1, userId)
                    stmt.setString(2, trailId)
                    stmt.executeUpdate()
                }
            }
        }.exceptionally { e ->
            null
        }
    }
}
