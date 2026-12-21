#!/usr/bin/env python3
"""Fail when an Android main-source class/object/interface has no caller (#983).

A class that is declared but never referenced looks like a protection that is
in effect when it is not. This check scans top-level non-private `class`,
`object`, and `interface` declarations under
`android/app/src/main/java/**/*.kt` and verifies each name is referenced at
least once outside its own declaration.

Scope and limits:
- Data classes, enums, sealed classes, annotations, and `private` declarations
  are skipped: they are commonly used through serialization, `when` exhaustiveness,
  or generated code rather than by name.
- References are counted as whole-word matches in Kotlin sources across
  `android/app/src` (main, test, androidTest) and XML resources/manifest under
  `android/app/src/main`. Comments and string literals are not stripped.
- Classes resolved by reflection (manifest components, WorkManager/Hilt workers,
  etc.) are listed in the allowlist file, one per line, as `Name # rationale`.

Usage:
    python3 .github/scripts/check_unused_kotlin_classes.py [--root <repo-root>]
        [--allowlist <path>]

Exit codes:
    0 - every checked class is referenced or allowlisted
    1 - one or more classes are declared but never referenced
"""
from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

MAIN_SOURCE = Path("android/app/src/main/java")
KOTLIN_ROOTS = (Path("android/app/src"),)
XML_ROOTS = (Path("android/app/src/main"),)
DEFAULT_ALLOWLIST = Path(".github/unused-kotlin-classes-allowlist.txt")

# Anchored at column 0 so nested/local declarations are not reported.
DECLARATION_RE = re.compile(
    r"^(?:(?:public|internal|open|abstract|expect|actual)\s+)*"
    r"(class|object|interface)\s+([A-Z][A-Za-z0-9_]*)"
)


def load_allowlist(path: Path) -> set[str]:
    if not path.is_file():
        return set()
    names: set[str] = set()
    for raw in path.read_text(encoding="utf-8").splitlines():
        line = raw.split("#", 1)[0].strip()
        if line:
            names.add(line.split()[0])
    return names


def reference_files(root: Path) -> list[Path]:
    files: list[Path] = []
    for base in KOTLIN_ROOTS:
        directory = root / base
        if directory.is_dir():
            files.extend(sorted(directory.rglob("*.kt")))
    for base in XML_ROOTS:
        directory = root / base
        if directory.is_dir():
            files.extend(sorted(directory.rglob("*.xml")))
    return files


def find_unused_classes(root: Path, allowlist: set[str]) -> list[tuple[Path, int, str]]:
    main_java = root / MAIN_SOURCE
    if not main_java.is_dir():
        return []

    files = reference_files(root)
    texts: dict[Path, str] = {
        path: path.read_text(encoding="utf-8", errors="replace") for path in files
    }

    problems: list[tuple[Path, int, str]] = []
    for path in sorted(main_java.rglob("*.kt")):
        text = texts.get(path) or path.read_text(encoding="utf-8", errors="replace")
        for line_no, line in enumerate(text.splitlines(), start=1):
            match = DECLARATION_RE.match(line)
            if not match:
                continue
            if line.lstrip().startswith("private "):
                continue
            name = match.group(2)
            if name in allowlist:
                continue
            pattern = re.compile(rf"\b{re.escape(name)}\b")
            occurrences = sum(len(pattern.findall(other)) for other in texts.values())
            if occurrences <= 1:
                problems.append((path.relative_to(root), line_no, name))
    return problems


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument(
        "--root",
        type=Path,
        default=Path(__file__).resolve().parents[2],
        help="repository root (default: the checkout containing this script)",
    )
    parser.add_argument(
        "--allowlist",
        type=Path,
        default=None,
        help=f"reflection allowlist (default: <root>/{DEFAULT_ALLOWLIST})",
    )
    args = parser.parse_args(argv)
    root = args.root.resolve()
    allowlist_path = args.allowlist.resolve() if args.allowlist else root / DEFAULT_ALLOWLIST

    allowlist = load_allowlist(allowlist_path)
    problems = find_unused_classes(root, allowlist)
    for path, line_no, name in problems:
        print(f"::error::{path}:{line_no}: '{name}' is declared but never referenced")
    if problems:
        print(
            f"{len(problems)} class(es) are declared but never referenced. "
            "Delete them, wire them up, or add them to "
            f"{DEFAULT_ALLOWLIST} with a rationale if they are resolved dynamically."
        )
        return 1
    print("OK: every checked Kotlin class/object/interface is referenced.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
