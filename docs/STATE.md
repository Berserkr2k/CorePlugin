# State (Fuente Única de Verdad)

- **Rama activa:** `main` (higiene Git activa vía `.githooks/commit-msg`).
- **Último hito cerrado:** **Hito 1** — ver `docs/milestones/M1.md`.
- **Fase actual:** **Hito 2 (Higiene Estructural, Configs Runtime y Cero God Objects)**.

## Hito 2 — Tareas

- [x] **H2-T1 — Limpieza de capas (`core-platform`/`core-infra`), `FeatureManager` unificado y paquetes normalizados:** Mover `tablist`, `anvil`, `chairs` a `core-features` y `UserProfileListener` a `core-infra` (dejando `core-platform` con solo 4 adaptadores Paper); registrar `tablist`, `anvil`, `chairs` y `regions` como `Feature` en `FeatureManager`/`features.conf`; eliminar `core-infra/.../common/SoundResolver.kt`, renombrar `LegacyPlaceholderBridge` -> `PlaceholderServiceImpl`, unificar raíces de paquete en `core-features`/`core-frameworks`/`core-infra` y actualizar `ArchitectureTest.kt`. *Criterio:* `scripts/verify.ps1 -Full` en `OK` y `core-platform` con 0 features de gameplay.
- [x] **H2-T2 — Rediseño de Configs Runtime (`plugins/CorePlugin/`):** Normalizar layout (`config.conf`, `lang/<locale>.conf`, `modules/<mod>/settings.conf`, `modules/<mod>/menus/`, `storage/`) con creación lazy; unificar `ConfigService` en una sola API tipada y centralizar rutas en `ConfigRegistry` en código (sin `CONFIGFILE_MAP.md` manual). *Criterio:* `0` carpetas vacías generadas en bootstrap, locale configurable y `scripts/verify.ps1 -Full` en `OK`.
- [x] **H2-T3 — Descomposición de God Objects (Tanda 1 — Top 5):** Trocear `ShopGuis.kt`, `ProtectionListener.kt`, `MenuServiceImpl.kt`, `LeaderboardService.kt` y `ArmorStandEditorGui.kt` a archivos `< 300L`, regenerando `config/detekt/baseline.xml` y `docs/CODEBASE_MAP.md`. *Criterio:* esos 5 archivos desaparecen de `[! >300L]` y baja el conteo en `baseline.xml`, con `verify.ps1 -Full` en `OK`.
- [ ] **H2-T4 — Descomposición de God Objects (Tanda 2 — restantes) y cierre de M2:** Trocear los 10 archivos restantes `> 300L` listados en `docs/CODEBASE_MAP.md`, regenerar `config/detekt/baseline.xml` (meta: `0` hallazgos `LargeClass`), cerrar `docs/milestones/M2.md` y limpiar `docs/STATE.md`. *Criterio:* `0` archivos `> 300L` en `CODEBASE_MAP.md` y `verify.ps1 -Full` en `OK`.

## Bloqueos / Notas activas

- Ninguno.
- `paperweight-userdev` queda aislado en `core-frameworks` con resolución de capacidad `org.spongepowered:configurate-core`.
