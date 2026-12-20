# Backlog

No duplicar tareas activas de `docs/STATE.md` ni métricas de `docs/CODEBASE_MAP.md`. Registrar solo ítems concisos con criterios claros (nunca prompts largos).

## Pausado (WIP)

- *(Vacío)*

## Por hacer (To-Do)

### Hito 2 — Descomposición de God Objects (> 300L)

- Descomponer los archivos marcados con `[! >300L]` en `docs/CODEBASE_MAP.md` y quemar entradas de `config/detekt/baseline.xml` (priorizar los mayores: `ShopGuis.kt`, `ProtectionListener.kt`, `MenuServiceImpl.kt`, `LeaderboardService.kt`, `ArmorStandEditorGui.kt`, etc.).

### Hito 2 — Rediseño de Configs Runtime

- Normalizar layout runtime bajo `plugins/CorePlugin/`: `config.conf`, `lang/<locale>.conf`, `modules/<mod>/settings.conf`, `modules/<mod>/menus/` y `storage/` (creación lazy de carpetas, sin directorios vacíos).
- Unificar `ConfigService` en una sola API tipada (eliminar `getConfig`/`getCustomConfig` sin tipar).
- Centralizar rutas en un `ConfigRegistry` único en código (no mantener `CONFIGFILE_MAP.md` manual; autogenerar solo con script si hace falta).

### Hito 2 — Normalización de estructura interna de paquetes

- Unificar la convención de paquetes dentro de `core-features` y `core-frameworks` (eliminar la mezcla `infrastructure/<feature>` vs `infrastructure/mechanics/<feature>` y el solitario `domain/chat/`).
- Actualizar `ArchitectureTest.kt` en el mismo commit para reflejar los paquetes normalizados sin romper aislamiento entre slices.

### Mejoras futuras

- Evaluar migración de `PaperPacketSender` a `PacketEvents` si `paperweight` introduce fricción en actualizaciones menores de Paper 26.x.
- Ampliar cobertura de tests unitarios más allá de los 4 archivos actuales.

## Descartado

- Compatibilidad Spigot / Bukkit crudo, `plugin.yml` y `adventure-platform-bukkit`.
- `LegacyPaperCommandManager` (reemplazado por Cloud v2 `PaperCommandManager`).
- Módulo vacío `core-platform-api`.
- Estructura documental fragmentada de 44 `.md` (preservada en el historial de Git).
- Carpeta `.agents/workflows/` (consolidada en `.agents/skills/`).
