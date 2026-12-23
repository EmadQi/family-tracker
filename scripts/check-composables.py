#!/usr/bin/env python3
"""Fail on an early `return` in the body of a Unit @Composable function (it crashed Compose on dispose; see CLAUDE.md)."""
import re
import sys
from pathlib import Path

bad = []
for f in sorted(Path("native/app/src/main/java").rglob("*.kt")):
    lines = f.read_text(encoding="utf-8").split("\n")
    composable = inside = False
    for i, line in enumerate(lines, 1):
        if not line.startswith((" ", "}", ")")):
            if line.startswith("@"):
                composable = composable or "@Composable" in line
            elif re.match(r"(private |internal )?fun ", line):
                inside, composable = composable, False
            elif line.strip():
                composable = inside = False
        elif line.startswith("}"):
            inside = False
        code = line.split("//")[0]
        # A bare return (no value, no label) leaves the composable itself
        if inside and re.search(r"\breturn\s*(\}|;|$)", code):
            bad.append(f"{f}:{i}: {line.strip()}")
print("\n".join(bad))
sys.exit(1 if bad else 0)
