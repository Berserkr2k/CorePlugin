# Core Agent Rules

## Stack y qué no tocar
- Stack objetivo: Paper `26.4.1` puro (`paper-plugin.yml`), Kotlin `2.3.x`, JDK `25 LTS`, Adventure nativo, Cloud v2 `PaperCommandManager`.
- Prohibido: Spigot/CraftBukkit crudo, `plugin.yml`, `LegacyPaperCommandManager`, `adventure-platform-bukkit`, `Bukkit.getScheduler`, `@Deprecated` nuevos y God Objects (`> 300L`).
- Excepción controlada: NMS/`paperweight-userdev` (sin `reobfJar`) únicamente dentro del adaptador aislado de hologramas (`PaperPacketSender`).
- No crear `GEMINI.md` ni editar `docs/CODEBASE_MAP.md` a mano.

## Flujo de sesión y contexto
- Al iniciar sesiones nuevas, leer `docs/STATE.md` primero.
- Ignorar `docs/milestones/` y `docs/BACKLOG.md` salvo indicación explícita del usuario.
- Leer `docs/CODEBASE_MAP.md` antes de búsquedas amplias o cambios en más de 2 archivos.
- Ejecutar `python scripts/gen_codebase_map.py` al crear, mover o eliminar archivos de código.

## Evidencia obligatoria
- Nunca asumir firmas, rutas, dependencias o APIs: verificarlas siempre en el código o en `docs/CODEBASE_MAP.md`.
- Usar `git log` para consultar contexto histórico.

## Cero solapamiento documental
- `docs/STATE.md`: solo hito activo y sus tareas.
- `docs/ARCHITECTURE.md`: solo invariantes, capas y decisiones estables.
- `docs/BACKLOG.md`: solo pausado, futuro y descartado (ítems concisos con criterios claros, sin prompts largos).
- `gradle/libs.versions.toml`: única fuente de versiones exactas.

## Higiene Git
- Commits en formato Conventional Commits (`<type>(<scope>): <summary>`), validado por `.githooks/commit-msg`.
- 1 tarea = 1 commit atómico; ejecutar `scripts/verify.ps1` antes de commitear.
- Prohibido trackear `plugin/logs/`, `*.log*`, `build/`, `bin/`, secretos o `.jar` fuera de `gradle/wrapper/`.
- Prohibido `git push --force` sin confirmación explícita del usuario.

## Verificación
- Ejecutar `powershell -File scripts/verify.ps1` antes de dar por terminada cualquier tarea de código.
- Si falla, corregir únicamente la causa real reportada por la salida compacta.

## Errores conocidos / No hacer
- *(Vacío al inicio — registrar aquí fallos evitables a medida que ocurran)*
