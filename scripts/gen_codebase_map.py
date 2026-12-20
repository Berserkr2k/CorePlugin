#!/usr/bin/env python3
"""Generate a compact, deterministic codebase map for Kotlin/Java sources."""

from __future__ import annotations

import argparse
import os
import re
import sys
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUTPUT_PATH = ROOT / "docs" / "CODEBASE_MAP.md"

EXCLUDED_DIRS = {
    ".git",
    ".gradle",
    ".idea",
    ".kotlin",
    ".vscode",
    ".agents",
    "build",
    "bin",
    "out",
    "docs",
    "samples",
    "scripts",
    "gradle",
    "run",
    "__pycache__",
}

SOURCE_EXTS = {".kt", ".java"}
GOD_OBJECT_THRESHOLD = 300

# Matches top-level (unindented) non-private declarations after comment stripping.
DECL_RE = re.compile(
    r"^(?P<mods>(?:(?:public|internal|protected|private|abstract|open|final|sealed|data|value|enum|annotation|inline|noinline|crossinline|suspend|operator|infix|tailrec|external|const|expect|actual|static|default)\s+)*)"
    r"(?:fun\s+interface|interface|class|object|typealias|fun|record)\s+"
    r"(?:<[^>]*>\s+)?"
    r"(?:[A-Za-z_][A-Za-z0-9_?.<>*,\s]*\.)?"
    r"(?P<name>[A-Za-z_][A-Za-z0-9_]*)\b"
)

BLOCK_COMMENT_RE = re.compile(r"/\*.*?\*/", re.DOTALL)


def strip_comments(text: str) -> str:
    """Remove block and line comments while preserving line structure."""
    def _replace_block(match: re.Match[str]) -> str:
        return "\n" * match.group(0).count("\n")

    no_block = BLOCK_COMMENT_RE.sub(_replace_block, text)
    lines = []
    for line in no_block.splitlines():
        in_str = False
        escaped = False
        cut = len(line)
        i = 0
        while i < len(line):
            ch = line[i]
            if escaped:
                escaped = False
                i += 1
                continue
            if ch == "\\":
                escaped = True
                i += 1
                continue
            if ch == '"':
                in_str = not in_str
                i += 1
                continue
            if not in_str and ch == "/" and i + 1 < len(line) and line[i + 1] == "/":
                cut = i
                break
            i += 1
        lines.append(line[:cut])
    return "\n".join(lines)


def extract_symbols(text: str) -> list[str]:
    """Extract top-level non-private symbols in declaration order (deduplicated)."""
    cleaned = strip_comments(text)
    symbols: list[str] = []
    seen: set[str] = set()
    brace_depth = 0

    for line in cleaned.splitlines():
        if brace_depth == 0:
            if line and not line[0].isspace():
                match = DECL_RE.match(line)
                if match:
                    mods = set(match.group("mods").split())
                    name = match.group("name")
                    if "private" not in mods and name not in seen and name != "companion":
                        symbols.append(name)
                        seen.add(name)
        brace_depth += line.count("{") - line.count("}")
        if brace_depth < 0:
            brace_depth = 0

    return symbols


def iter_source_files() -> list[Path]:
    """Walk the repository and return sorted Kotlin/Java source file paths."""
    found: list[Path] = []
    for dirpath, dirnames, filenames in os.walk(ROOT):
        dirnames[:] = sorted(d for d in dirnames if d not in EXCLUDED_DIRS)
        for filename in sorted(filenames):
            path = Path(dirpath) / filename
            if path.suffix in SOURCE_EXTS:
                found.append(path)
    found.sort(key=lambda p: p.relative_to(ROOT).as_posix())
    return found


def build_map() -> str:
    """Build the markdown representation of the repository codebase map."""
    modules: dict[str, list[tuple[str, int, list[str]]]] = defaultdict(list)
    total_files = 0
    total_lines = 0
    god_objects: list[tuple[str, int]] = []

    for path in iter_source_files():
        rel = path.relative_to(ROOT).as_posix()
        parts = rel.split("/", 1)
        module = parts[0] if len(parts) > 1 else "(root)"
        sub_path = parts[1] if len(parts) > 1 else rel

        content = path.read_text(encoding="utf-8", errors="replace")
        line_count = len(content.splitlines())
        symbols = extract_symbols(content)

        modules[module].append((sub_path, line_count, symbols))
        total_files += 1
        total_lines += line_count
        if line_count > GOD_OBJECT_THRESHOLD:
            god_objects.append((rel, line_count))

    lines: list[str] = [
        "# Codebase Map",
        "",
        "> Autogenerado por `scripts/gen_codebase_map.py`. No editar a mano.",
        "",
        f"Totales: {len(modules)} módulos | {total_files} archivos | {total_lines} líneas | {len(god_objects)} archivos >{GOD_OBJECT_THRESHOLD}L",
    ]

    if god_objects:
        god_summary = ", ".join(f"`{Path(p).name}` ({n}L)" for p, n in sorted(god_objects, key=lambda x: -x[1]))
        lines.append(f"God Objects (>{GOD_OBJECT_THRESHOLD}L): {god_summary}")

    for module in sorted(modules):
        entries = modules[module]
        mod_lines = sum(item[1] for item in entries)
        lines.extend(["", f"## {module} ({len(entries)} files, {mod_lines}L)"])
        for sub_path, line_count, symbols in entries:
            flag = f" [! >{GOD_OBJECT_THRESHOLD}L]" if line_count > GOD_OBJECT_THRESHOLD else ""
            sym_text = ", ".join(symbols) if symbols else "-"
            lines.append(f"- {sub_path} ({line_count}L){flag}: {sym_text}")

    return "\n".join(lines) + "\n"


def main() -> int:
    parser = argparse.ArgumentParser(description="Generate or verify docs/CODEBASE_MAP.md")
    parser.add_argument("--check", action="store_true", help="Fail if docs/CODEBASE_MAP.md is missing or stale")
    args = parser.parse_args()

    rendered = build_map()

    if args.check:
        if not OUTPUT_PATH.exists():
            print("STALE: docs/CODEBASE_MAP.md missing. Run: python scripts/gen_codebase_map.py")
            return 1
        current = OUTPUT_PATH.read_text(encoding="utf-8", errors="replace").replace("\r\n", "\n")
        if current != rendered:
            print("STALE: docs/CODEBASE_MAP.md out of date. Run: python scripts/gen_codebase_map.py")
            return 1
        return 0

    OUTPUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT_PATH.write_text(rendered, encoding="utf-8", newline="\n")
    return 0


if __name__ == "__main__":
    sys.exit(main())
