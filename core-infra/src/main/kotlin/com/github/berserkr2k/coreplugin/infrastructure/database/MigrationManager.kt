package com.github.berserkr2k.coreplugin.infrastructure.database

import java.sql.Connection
import java.util.logging.Logger

class MigrationManager(
    private val connectionProvider: () -> Connection,
    private val driver: String,
    private val logger: Logger
) {

    fun runMigrations() {
        val isPostgreSQL = driver.equals("postgresql", ignoreCase = true)
        val isSQLite = !isPostgreSQL

        val idType = if (isPostgreSQL) {
            "SERIAL PRIMARY KEY"
        } else {
            "INTEGER PRIMARY KEY AUTOINCREMENT"
        }

        // En SQLite e PostgreSQL 'INTEGER' es el tipo estándar para llaves primarias/foráneas
        val fkType = "INTEGER"

        val migrations = listOf(
            // 1. Tabla Maestra de Usuarios
            """
            CREATE TABLE IF NOT EXISTS core_users (
                id $idType,
                uuid VARCHAR(36) NOT NULL UNIQUE,
                username VARCHAR(16) NOT NULL,
                chat_color VARCHAR(16) DEFAULT NULL,
                social_spy INT NOT NULL DEFAULT 0,
                first_login TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                last_login TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent(),

            // 1b. Tabla de Datos de Perfil de Features (JSON/HOCON Blob Desacoplado)
            """
            CREATE TABLE IF NOT EXISTS core_feature_profile_data (
                user_id $fkType NOT NULL,
                feature_id VARCHAR(32) NOT NULL,
                version INT NOT NULL DEFAULT 1,
                data TEXT NOT NULL,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                PRIMARY KEY (user_id, feature_id),
                FOREIGN KEY (user_id) REFERENCES core_users(id) ON DELETE CASCADE
            )
            """.trimIndent(),

            // 1c. Índice para búsquedas rápidas en datos de perfil por usuario y feature
            "CREATE INDEX IF NOT EXISTS idx_feature_profile_lookup ON core_feature_profile_data (user_id, feature_id)",

            // 2. Tabla de Economías Múltiples (Estructura Vertical)
            """
            CREATE TABLE IF NOT EXISTS core_economies (
                user_id $fkType NOT NULL,
                currency_id VARCHAR(32) NOT NULL,
                balance DECIMAL(20,4) NOT NULL DEFAULT 0.0000,
                PRIMARY KEY (user_id, currency_id),
                FOREIGN KEY (user_id) REFERENCES core_users(id) ON DELETE CASCADE
            )
            """.trimIndent(),

            // 3. Tabla de Cooldowns de Kits
            """
            CREATE TABLE IF NOT EXISTS core_kits_cooldowns (
                user_id $fkType NOT NULL,
                kit_id VARCHAR(32) NOT NULL,
                last_claimed BIGINT NOT NULL,
                PRIMARY KEY (user_id, kit_id),
                FOREIGN KEY (user_id) REFERENCES core_users(id) ON DELETE CASCADE
            )
            """.trimIndent(),

            // 4. Tabla de Clasificaciones (Leaderboards)
            """
            CREATE TABLE IF NOT EXISTS player_scores (
                user_id $fkType NOT NULL,
                leaderboard_id VARCHAR(32) NOT NULL,
                score DOUBLE NOT NULL DEFAULT 0.0,
                PRIMARY KEY (user_id, leaderboard_id),
                FOREIGN KEY (user_id) REFERENCES core_users(id) ON DELETE CASCADE
            )
            """.trimIndent(),

            // 5. Tabla de Estelas de Proyectil
            """
            CREATE TABLE IF NOT EXISTS core_player_projectile_trails (
                user_id $fkType PRIMARY KEY,
                trail_id VARCHAR(32) NOT NULL,
                FOREIGN KEY (user_id) REFERENCES core_users(id) ON DELETE CASCADE
            )
            """.trimIndent(),

            // 6. Tabla de Bloqueo de Sincronización (Cross-Server)
            """
            CREATE TABLE IF NOT EXISTS player_sync_locks (
                uuid VARCHAR(36) PRIMARY KEY,
                locked_at BIGINT NOT NULL
            )
            """.trimIndent(),

            // 7. Tabla de Logs de Transacciones de Economía
            """
            CREATE TABLE IF NOT EXISTS economy_transactions (
                id $idType,
                sender_uuid VARCHAR(36),
                receiver_uuid VARCHAR(36) NOT NULL,
                currency_id VARCHAR(32) NOT NULL,
                amount DECIMAL(20,4) NOT NULL,
                transaction_type VARCHAR(16) NOT NULL,
                initial_balance DECIMAL(20,4) NOT NULL,
                final_balance DECIMAL(20,4) NOT NULL,
                timestamp BIGINT NOT NULL
            )
            """.trimIndent(),

            // 8. Tabla de Transacciones del Mercado Dinámico (Tienda)
            """
            CREATE TABLE IF NOT EXISTS market_transactions (
                id $idType,
                user_id $fkType NOT NULL,
                shop_id VARCHAR(32) NOT NULL,
                item_id VARCHAR(64) NOT NULL,
                transaction_type VARCHAR(8) NOT NULL,
                quantity INT NOT NULL,
                total_price DECIMAL(20,4) NOT NULL DEFAULT 0.0000,
                timestamp BIGINT NOT NULL,
                transaction_id CHAR(36) DEFAULT NULL,
                FOREIGN KEY (user_id) REFERENCES core_users(id) ON DELETE CASCADE
            )
            """.trimIndent(),

            // 9. Índice para búsquedas rápidas en transacciones de mercado
            "CREATE INDEX IF NOT EXISTS idx_market_lookup ON market_transactions (item_id, timestamp)",

            // 10. Índice único de transacción
            "CREATE UNIQUE INDEX IF NOT EXISTS idx_market_transaction_id ON market_transactions (transaction_id)",

            // 11. Tabla de Entregas Pendientes para Compras Offline
            """
            CREATE TABLE IF NOT EXISTS shop_pending_deliveries (
                id $idType,
                player_uuid VARCHAR(36) NOT NULL,
                item_data TEXT NOT NULL,
                quantity INT NOT NULL,
                status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
                transaction_id CHAR(36) DEFAULT NULL
            )
            """.trimIndent(),

            // 12. Índice para búsquedas rápidas en entregas pendientes
            "CREATE INDEX IF NOT EXISTS idx_shop_pending_lookup ON shop_pending_deliveries (player_uuid, status)",

            // 13. Índice único para entregas pendientes por id de transacción (idempotencia)
            "CREATE UNIQUE INDEX IF NOT EXISTS idx_shop_pending_transaction_id ON shop_pending_deliveries (transaction_id)",

            // 14. Índices compuestos para optimización de consultas
            "CREATE INDEX IF NOT EXISTS idx_market_user_time ON market_transactions (user_id, timestamp)",
            "CREATE INDEX IF NOT EXISTS idx_economy_sender ON economy_transactions (sender_uuid, timestamp)",
            "CREATE INDEX IF NOT EXISTS idx_economy_receiver ON economy_transactions (receiver_uuid, timestamp)"
        )

        try {
            connectionProvider().use { conn ->
                val originalAutoCommit = conn.autoCommit
                conn.autoCommit = false
                try {
                    conn.createStatement().use { stmt ->
                        // Desactivar temporalmente foreign key checks si es SQLite para evitar errores de dependencias circulares
                        if (isSQLite) {
                            stmt.execute("PRAGMA foreign_keys = OFF;")
                        }

                        // Migración para añadir columna transaction_id a bases de datos existentes de forma segura
                        try {
                            stmt.execute("ALTER TABLE market_transactions ADD COLUMN transaction_id CHAR(36) DEFAULT NULL;")
                        } catch (e: java.sql.SQLException) {
                            val msg = e.message ?: ""
                            val state = e.sqlState ?: ""
                            val isDuplicate = msg.contains("duplicate column", ignoreCase = true) || state == "42701"
                            if (!isDuplicate) throw e
                        }

                        try {
                            stmt.execute("ALTER TABLE shop_pending_deliveries ADD COLUMN transaction_id CHAR(36) DEFAULT NULL;")
                        } catch (e: java.sql.SQLException) {
                            val msg = e.message ?: ""
                            val state = e.sqlState ?: ""
                            val isDuplicate = msg.contains("duplicate column", ignoreCase = true) || state == "42701"
                            if (!isDuplicate) throw e
                        }

                        for (query in migrations) {
                            stmt.execute(query)
                        }

                        if (isSQLite) {
                            stmt.execute("PRAGMA foreign_keys = ON;")
                        }
                    }
                    conn.commit()
                    logger.info("✔ ¡Tablas de la base de datos inicializadas exitosamente ($driver)!")
                } catch (e: Exception) {
                    conn.rollback()
                    throw e
                } finally {
                    try {
                        conn.autoCommit = originalAutoCommit
                    } catch (ignored: Exception) {}
                }
            }
        } catch (e: Exception) {
            logger.severe("❌ Falló la inicialización de la base de datos: ${e.message}")
            e.printStackTrace()
            throw e
        }
    }
}
