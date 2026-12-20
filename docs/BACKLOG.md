# Backlog

No duplicar tareas activas de `docs/STATE.md` ni métricas autogeneradas de `docs/CODEBASE_MAP.md`.

## Pausado (WIP)

- *(Vacío)*

## Por hacer (To-Do)

### Hito 2 — Descomposición de God Objects (> 300L)

- Descomponer los archivos marcados con `[! >300L]` en `docs/CODEBASE_MAP.md` (priorizar los mayores primero: `ShopGuis.kt`, `ProtectionListener.kt`, `MenuServiceImpl.kt`, `LeaderboardService.kt`, `ArmorStandEditorGui.kt`, etc.).

### Hito 2 — Rediseño de Configs Runtime (tras T3)

- Unificar la estructura runtime bajo `plugins/CorePlugin/` (`config.conf`, `lang/<locale>.conf`, `modules/<mod>/settings.conf`, `modules/<mod>/menus/`, `storage/`) con creación lazy de carpetas.
- Unificar `ConfigService` en una sola API tipada (eliminando `getConfig`/`getCustomConfig` sin tipar) y centralizar rutas en un `ConfigRegistry` en código (sin mantener un `CONFIGFILE_MAP.md` manual; autogenerar solo si hace falta con un script).

### Mejoras futuras

- Evaluar migración de `PaperPacketSender` a `PacketEvents` si `paperweight` introduce fricción en actualizaciones menores de Paper 26.x.
- Ampliar cobertura de tests unitarios más allá de los 4 archivos actuales.

## Descartado

- Compatibilidad Spigot / Bukkit crudo, `plugin.yml` y `adventure-platform-bukkit`.
- `LegacyPaperCommandManager` (reemplazado por Cloud v2 `PaperCommandManager`).
- Módulo vacío `core-platform-api`.
- Estructura documental fragmentada de 44 `.md` (preservada en el historial de Git).
- Carpeta `.agents/workflows/` (consolidada en `.agents/skills/`).
