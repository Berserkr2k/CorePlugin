# State (Fuente Única de Verdad)

- **Rama activa:** `main` (historial limpio e higiene Git activa vía `.githooks/commit-msg`).
- **Fase:** **Hito 1 (MVP Paper 26.4.1 + Consolidación Enterprise)**.

## Hito 1 — Tareas

- [x] **T1 — Baseline Paper 26.4.1 y Toolchain JDK 25:** Actualizar `gradle/libs.versions.toml` (Paper `26.4.1.build.79-alpha`, Kotlin `2.3.x`, sin Adventure legacy ni versiones hardcodeadas), `paper-plugin.yml` (`api-version: "26.4.1"`) y `build.gradle.kts` (`jvmToolchain(25)` sin hack de atributo JVM). *Criterio:* `.\gradlew.bat compileKotlin` en verde.
- [ ] **T2 — Purga de deprecados, Cloud v2 nativo y Hologramas:** Eliminar los 33 `@Deprecated`/`@Suppress("DEPRECATION")` internos, migrar `LegacyPaperCommandManager` a Cloud v2 `PaperCommandManager`, sacar `cloud-paper` de `core-api`, y aislar/actualizar `hologram` a Paper `26.4.1` (Paper puro para estáticos + `PacketSender` aislado para dinámicos per-player). *Criterio:* `0` usos de `LegacyPaperCommandManager`, `org.spigotmc` y `@Suppress("DEPRECATION")` en `src/main`.
- [ ] **T3 — Consolidación a 6 módulos y Composition Root delgado:** Consolidar los 18 submódulos a `core-api`, `core-platform`, `core-infra`, `core-frameworks`, `core-features` y `plugin`; extraer el wiring de `CorePlugin.kt` (`302L` -> `< 100L`); actualizar `ArchitectureTest.kt` con fronteras de paquetes y prohibiciones anti-Spigot. *Criterio:* `.\gradlew.bat test` (incluido ArchUnit) en verde y Fat-JAR generado.
- [ ] **T4 — Guardrails ejecutables (Detekt + verify.ps1):** Configurar Detekt (reglas anti-God-Object con baseline inicial para Hito 2) e integrarlo en `scripts/verify.ps1`; regenerar `docs/CODEBASE_MAP.md`. *Criterio:* `powershell -File scripts/verify.ps1` imprime `OK`.

## Bloqueos / Notas activas

- `paperweight-userdev 2.0.0-beta.24` funciona con Paper `26.4.1.build.79-alpha` y Gradle `9.8.1`; en `core-framework-hologram` se resuelve el conflicto de capacidad `org.spongepowered:configurate-core` (`4.2.0` vs `org.geysermc.configurate:4.3.0`).
