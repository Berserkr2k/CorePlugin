package com.github.berserkr2k.coreplugin.infrastructure.user

import com.github.berserkr2k.coreplugin.api.core.database.DatabaseService
import com.github.berserkr2k.coreplugin.api.core.user.FeatureDataContainer
import com.github.berserkr2k.coreplugin.api.core.user.FeatureDataSerializer
import com.github.berserkr2k.coreplugin.api.core.user.TransactionalFeatureLoader
import com.github.berserkr2k.coreplugin.api.core.user.UserProfile
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CompletableFuture
import java.util.logging.Logger

/**
 * Owns all raw SQL for the profile/user domain.
 *
 * Responsibilities:
 *  - Upsert and read [core_users] rows (login, username sync)
 *  - Load all feature data on login via registered serializers
 *  - Batch-flush dirty profile feature data on quit/periodic save
 *  - Manage cross-server [player_sync_locks]
 *
 * Does NOT own: in-memory caching, dirty-tracking, or any Bukkit/lifecycle logic.
 * Those belong to [ProfileRegistry].
 *
 * Feature data is loaded and flushed through [FeatureDataSerializer] instances registered
 * via [registerSerializer]. Economy is special-cased through [EconomyProfileLoader] which
 * uses [core_economies] directly rather than the generic blob table.
 */
class ProfileRepository(
    private val databaseService: DatabaseService,
    private val logger: Logger
) {
    private val serializers = ConcurrentHashMap<String, FeatureDataSerializer<*>>()

    /** Called by each feature's [Feature.registerServices] to declare its persistence contract. */
    fun <T : FeatureDataContainer> registerSerializer(serializer: FeatureDataSerializer<T>) {
        serializers[serializer.featureId] = serializer
    }

    /** Convenience accessor for any registered [TransactionalFeatureLoader]s (e.g. Economy). */
    private val transactionalLoaders: List<TransactionalFeatureLoader<*>>
        get() = serializers.values.filterIsInstance<TransactionalFeatureLoader<*>>()

    // ── Profile load ──────────────────────────────────────────────────────────

    /**
     * Loads a full profile within a single transaction.
     * 1. Upserts [core_users] and obtains [internalId].
     * 2. Calls [EconomyProfileLoader.load] for balances.
     * 3. Reads all rows from [core_feature_profile_data] and dispatches to registered serializers.
     */
    fun loadProfile(uuid: UUID, username: String): CompletableFuture<UserProfile> {
        val db = databaseService.getDatabase("core")
        var profile: UserProfile? = null

        return db.executeTransaction { conn ->
            var internalId = -1

            // 1. Lookup or insert core_users row (identity only)
            conn.prepareStatement(
                "SELECT id, username FROM core_users WHERE uuid = ?"
            ).use { stmt ->
                stmt.setString(1, uuid.toString())
                stmt.executeQuery().use { rs ->
                    if (rs.next()) {
                        internalId = rs.getInt("id")
                        val dbUsername = rs.getString("username")
                        if (dbUsername != username) {
                            conn.prepareStatement(
                                "UPDATE core_users SET username = ?, last_login = CURRENT_TIMESTAMP WHERE id = ?"
                            ).use { upd ->
                                upd.setString(1, username)
                                upd.setInt(2, internalId)
                                upd.executeUpdate()
                            }
                        } else {
                            conn.prepareStatement(
                                "UPDATE core_users SET last_login = CURRENT_TIMESTAMP WHERE id = ?"
                            ).use { upd ->
                                upd.setInt(1, internalId)
                                upd.executeUpdate()
                            }
                        }
                    }
                }
            }

            if (internalId == -1) {
                conn.prepareStatement(
                    "INSERT INTO core_users (uuid, username) VALUES (?, ?)",
                    java.sql.Statement.RETURN_GENERATED_KEYS
                ).use { stmt ->
                    stmt.setString(1, uuid.toString())
                    stmt.setString(2, username)
                    stmt.executeUpdate()
                    stmt.generatedKeys.use { gk ->
                        if (gk.next()) internalId = gk.getInt(1)
                        else throw java.sql.SQLException("No se pudo obtener el ID autogenerado para el nuevo usuario.")
                    }
                }
            }

            val result = UserProfile(internalId, uuid, username)

            // 2. Transactional loaders (e.g. Economy — custom SQL tables)
            for (loader in transactionalLoaders) {
                loader.loadInTransaction(internalId, result, conn)
            }

            // 3. Generic feature blob table
            conn.prepareStatement(
                "SELECT feature_id, version, data FROM core_feature_profile_data WHERE user_id = ?"
            ).use { stmt ->
                stmt.setInt(1, internalId)
                stmt.executeQuery().use { rs ->
                    while (rs.next()) {
                        val featureId     = rs.getString("feature_id")
                        val storedVersion = rs.getInt("version")
                        val data          = rs.getString("data")
                        val serializer    = serializers[featureId] ?: continue
                        @Suppress("UNCHECKED_CAST")
                        val s = serializer as FeatureDataSerializer<FeatureDataContainer>
                        try {
                            val container = s.deserialize(storedVersion, data)
                            result.initFeatureData(
                                com.github.berserkr2k.coreplugin.api.core.user.FeatureDataType(featureId),
                                container
                            )
                        } catch (e: Exception) {
                            logger.warning("Error deserializando feature '$featureId' para $uuid: ${e.message}")
                        }
                    }
                }
            }

            profile = result
        }.thenApply {
            profile ?: throw IllegalStateException("UserProfile no fue construido durante la transacción")
        }
    }

    // ── Profile flush ─────────────────────────────────────────────────────────

    /**
     * Batch-flushes all dirty fields for a list of profiles in a single transaction.
     * Clears the dirty flag on each profile after a successful flush.
     */
    fun flushProfiles(profilesToFlush: List<UserProfile>): CompletableFuture<Void> {
        val db = databaseService.getDatabase("core")

        return db.executeTransaction { conn ->
            // 0. Update username / last_login (identity only — no feature columns)
            conn.prepareStatement(
                "UPDATE core_users SET username = ?, last_login = CURRENT_TIMESTAMP WHERE id = ?"
            ).use { stmt ->
                for (profile in profilesToFlush) {
                    stmt.setString(1, profile.username)
                    stmt.setInt(2, profile.internalId)
                    stmt.addBatch()
                }
                stmt.executeBatch()
            }

            // 1. Transactional loaders (e.g. Economy — custom SQL tables)
            for (loader in transactionalLoaders) {
                for (profile in profilesToFlush) {
                    loader.flushInTransaction(profile.internalId, profile, conn)
                }
            }

            // 2. Generic feature blob table (all serializers except economy)
            val blobSql = """
                INSERT INTO core_feature_profile_data (user_id, feature_id, version, data)
                VALUES (?, ?, ?, ?)
                ON CONFLICT(user_id, feature_id)
                DO UPDATE SET version = excluded.version, data = excluded.data,
                              updated_at = CURRENT_TIMESTAMP
            """.trimIndent()

            conn.prepareStatement(blobSql).use { stmt ->
                for (profile in profilesToFlush) {
                    for ((featureId, container) in profile.allFeatureEntries()) {
                        val serializer = serializers[featureId] ?: continue
                        if (serializer is TransactionalFeatureLoader<*>) continue  // handled above
                        @Suppress("UNCHECKED_CAST")
                        val s = serializer as FeatureDataSerializer<FeatureDataContainer>
                        try {
                            val blob = s.serialize(container)
                            stmt.setInt(1, profile.internalId)
                            stmt.setString(2, featureId)
                            stmt.setInt(3, s.version)
                            stmt.setString(4, blob)
                            stmt.addBatch()
                        } catch (e: Exception) {
                            logger.warning("Error serializando feature '$featureId' para ${profile.uuid}: ${e.message}")
                        }
                    }
                }
                stmt.executeBatch()
            }
        }.thenRun {
            profilesToFlush.forEach { it.clearDirty() }
        }.exceptionally { e ->
            logger.severe("Error durante flush de perfiles: ${e.message}")
            e.printStackTrace()
            throw e
        }
    }

    // ── Cross-server sync locks ────────────────────────────────────────────────

    fun acquireSyncLock(uuid: UUID) {
        val sql = "INSERT INTO player_sync_locks (uuid, locked_at) VALUES (?, ?) " +
                  "ON CONFLICT(uuid) DO UPDATE SET locked_at = excluded.locked_at"
        databaseService.getDatabase("core")
            .executeUpdate(sql, uuid.toString(), System.currentTimeMillis()).join()
    }

    fun releaseSyncLock(uuid: UUID) {
        databaseService.getDatabase("core")
            .executeUpdate("DELETE FROM player_sync_locks WHERE uuid = ?", uuid.toString()).join()
    }

    fun isSyncLocked(uuid: UUID): Boolean {
        val lockedAt = databaseService.getDatabase("core").querySingle(
            "SELECT locked_at FROM player_sync_locks WHERE uuid = ?",
            { rs -> rs.getLong("locked_at") },
            uuid.toString()
        ).join() ?: return false

        return if (System.currentTimeMillis() - lockedAt < 5000L) {
            true
        } else {
            releaseSyncLock(uuid)
            false
        }
    }
}
