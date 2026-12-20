package com.github.berserkr2k.coreplugin.infrastructure.leaderboard

import com.github.berserkr2k.coreplugin.api.core.database.DatabaseService
import java.util.UUID
import java.util.concurrent.CompletableFuture

/**
 * Isolates all SQL operations for the Leaderboard feature.
 *
 * Tables owned:
 * - [player_scores]  — per-player leaderboard score rows.
 * - [core_users]     — user ID lookup and optional insert.
 *
 * Thread contract:
 * - All methods return [CompletableFuture] resolved on the database thread-pool.
 * - Callers must never [CompletableFuture.join] on the main/region thread.
 *
 * Bukkit-free by design — no org.bukkit imports allowed in this class.
 */
class LeaderboardRepository(private val databaseService: DatabaseService) {

    // -------------------------------------------------------------------------
    // Score writes
    // -------------------------------------------------------------------------

    /**
     * Looks up the internal user ID for [uuid].
     * If the user is not yet registered, inserts a new row in [core_users] and returns the new ID.
     *
     * @return [CompletableFuture] resolving to the internal integer user ID.
     */
    fun findOrCreateUserId(uuid: UUID, username: String): CompletableFuture<Int> {
        val db = databaseService.getDatabase("leaderboard")

        return db.querySingle(
            "SELECT id FROM core_users WHERE uuid = ?",
            { rs -> rs.getInt("id") },
            uuid.toString()
        ).thenCompose { existingId ->
            if (existingId != null) {
                CompletableFuture.completedFuture(existingId)
            } else {
                val insertFuture = CompletableFuture<Int>()
                db.executeTransaction { conn ->
                    val insertSql = "INSERT INTO core_users (uuid, username) VALUES (?, ?)"
                    conn.prepareStatement(insertSql, java.sql.Statement.RETURN_GENERATED_KEYS).use { stmt ->
                        stmt.setString(1, uuid.toString())
                        stmt.setString(2, username)
                        stmt.executeUpdate()
                        stmt.generatedKeys.use { gk ->
                            if (gk.next()) {
                                insertFuture.complete(gk.getInt(1))
                            } else {
                                insertFuture.completeExceptionally(java.sql.SQLException("No generated key returned for user insert"))
                            }
                        }
                    }
                }.exceptionally { ex ->
                    insertFuture.completeExceptionally(ex)
                    null
                }
                insertFuture
            }
        }
    }

    /**
     * Upserts a score row for [userId] in [leaderboardId].
     * If a row already exists it is updated in-place (ON CONFLICT … DO UPDATE).
     */
    fun upsertScore(userId: Int, leaderboardId: String, score: Double): CompletableFuture<Int> {
        val sql = "INSERT INTO player_scores (user_id, leaderboard_id, score) VALUES (?, ?, ?) " +
            "ON CONFLICT(user_id, leaderboard_id) DO UPDATE SET score = excluded.score"
        val db = databaseService.getDatabase("leaderboard")
        return db.executeUpdate(sql, userId, leaderboardId, score)
    }

    // -------------------------------------------------------------------------
    // Score reads
    // -------------------------------------------------------------------------

    /**
     * Returns the top [limit] entries for [leaderboardId], ordered descending by score.
     *
     * @return List of (username, score) entries in rank order.
     */
    fun findTopEntries(leaderboardId: String, limit: Int = 10): CompletableFuture<List<Map.Entry<String, Double>>> {
        val sql = """
            SELECT u.username, s.score FROM player_scores s
            JOIN core_users u ON s.user_id = u.id
            WHERE s.leaderboard_id = ?
            ORDER BY s.score DESC
            LIMIT $limit
        """.trimIndent()
        val db = databaseService.getDatabase("leaderboard")
        return db.query(
            sql,
            { rs ->
                val username = rs.getString("username")
                val score = rs.getDouble("score")
                java.util.AbstractMap.SimpleEntry(username, score) as Map.Entry<String, Double>
            },
            leaderboardId
        )
    }
}
