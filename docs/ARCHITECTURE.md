# Architecture

Invariantes estables del sistema. Las versiones exactas viven en `gradle/libs.versions.toml`, el hito activo en `docs/STATE.md` y el inventario de archivos en `docs/CODEBASE_MAP.md`.

## Stack objetivo

- **Plataforma:** Paper API `26.4.1` (`26.4.1.build.79-alpha`, `paper-plugin.yml`, `PluginBootstrap`).
- **Lenguaje / JVM:** Kotlin `2.3.x`, JDK `25 LTS` (`jvmToolchain(25)`).
- **Build / Packaging:** Gradle `9.x` (Wrapper reproducible + Kotlin DSL + `libs.versions.toml`) y Shadow `9.x`.
- **UI / Texto:** Adventure y MiniMessage nativos de Paper.
- **Comandos:** Cloud v2 `PaperCommandManager` nativo (sin capa legacy).
- **Datos / Config:** Configurate HOCON, HikariCP (SQLite / PostgreSQL) y Kotlin Coroutines.
- **Calidad:** JUnit 5, Mockito, ArchUnit y Detekt.

## Topología objetivo (6 módulos)

La consolidación desde los 18 submódulos actuales se ejecuta en el Hito 1 (`docs/STATE.md`).

- `core-api`: Contratos públicos puros, eventos sobre Bukkit `PlayerEvent` y DTOs. Sin implementaciones, sin shading y sin filtrar Cloud/Hikari.
- `core-platform`: Adaptadores Paper `26.4.1` (schedulers Folia-safe, items, hooks PlaceholderAPI / VaultUnlocked).
- `core-infra`: DI, Configurate, Hikari/repositorios, menús, mensajería, perfiles y reload coordinator.
- `core-frameworks`: Sub-paquetes aislados por ArchUnit (`economy`, `hologram`, `regions`).
- `core-features`: Sub-paquetes aislados por ArchUnit (`chat`, `combat`, `kits`, `leaderboard`, `scoreboard`, `shop`, `spawn`, `trails`, `utility`, `warps`).
- `plugin`: Composition root delgado (`< 100L`), `PluginBootstrap`, `paper-plugin.yml` y `ArchitectureTest`.

## Flujo de datos y dependencias

```text
plugin (bootstrap + wiring)
  -> core-features / core-frameworks
       -> core-api (contratos, eventos, modelos)
            <- core-infra (persistencia, servicios)
            <- core-platform (adaptadores Paper 26.4.1)
```

Ningún feature o framework puede depender directamente de la implementación de otro; toda comunicación pasa por contratos en `core-api`.

## Invariantes arquitectónicos

1. **API limpia:** `core-api` no incluye implementaciones, no se relocaliza en ShadowJar y no expone dependencias internas (Cloud, Hikari, drivers JDBC).
2. **Propiedad del dato (Data Ownership):** Cada dominio posee su estado y persiste únicamente mediante repositorios en `core-infra`.
3. **Concurrencia Folia/Paper-safe:** Toda programación de tareas pasa por `TaskScheduler` / `RegionTaskScheduler`. Prohibido `Bukkit.getScheduler`, `BukkitRunnable` y mutar estado Bukkit desde coroutines fuera de hilo válido.
4. **Mensajería centralizada:** Todo texto visible usa `MessageService` con Adventure `Component` y MiniMessage.
5. **Regiones y eventos:** El motor de regiones permanece agnóstico en memoria; los eventos públicos extienden `PlayerEvent` en `core-api`.
6. **Límite anti-God-Object:** Referencia `300L` por archivo y `50L` por método, auditada por Detekt y marcada en `docs/CODEBASE_MAP.md`.

## Decisiones y descartes técnicos

- **Hologramas (decisión explícita):** Interfaz `PacketSender` aislada en `hologram`. Los hologramas estáticos/compartidos usan Paper API puro (`TextDisplay` no persistente + `viewRange` + `hideEntity`/`showEntity`). Los hologramas dinámicos per-player (texto distinto por jugador sin multiplicar entidades) usan el adaptador aislado `PaperPacketSender` (`paperweight-userdev` sin `reobfJar`, al ser Minecraft 26.1+ desofuscado, acotado únicamente a ese adaptador).
- **Higiene Git:** Rama principal `main` con Conventional Commits validados por `.githooks/commit-msg` y verificación automática de archivos prohibidos en `scripts/verify.ps1`.
- **Comandos:** Cloud v2 `PaperCommandManager` nativo en lugar de `LegacyPaperCommandManager` para mantener compatibilidad con Brigadier sin capa Spigot.
- **Descartado:** Spigot / CraftBukkit crudo, `plugin.yml`, `LegacyPaperCommandManager`, `adventure-platform-bukkit`, módulo vacío `core-platform-api` y `@Deprecated` internos.
