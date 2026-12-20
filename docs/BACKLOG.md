# Backlog

No duplicar tareas activas de `docs/STATE.md` ni métricas de `docs/CODEBASE_MAP.md`. Registrar solo ítems concisos con criterios claros (nunca prompts largos).

## Pausado (WIP)

- *(Vacío)*

## Por hacer (To-Do)

- Evaluar migración de `PaperPacketSender` a `PacketEvents` si `paperweight` introduce fricción en futuras versiones de Paper 26.x.
- Ampliar cobertura de tests unitarios (configs, repositorios y servicios críticos).
- Evaluar extracción opcional de `shop`, `regions` o `trails`/`leaderboard` a plugins independientes solo si requieren ciclos de release separados.

## Descartado

- Compatibilidad Spigot / Bukkit crudo, `plugin.yml` y `adventure-platform-bukkit`.
- `LegacyPaperCommandManager` (reemplazado por Cloud v2 `PaperCommandManager`).
- Módulo vacío `core-platform-api`.
- Estructura documental fragmentada de 44 `.md` (preservada en el historial de Git).
- Carpeta `.agents/workflows/` (consolidada en `.agents/skills/`).
