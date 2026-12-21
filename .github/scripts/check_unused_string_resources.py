#!/usr/bin/env python3
"""Fail when an Android string resource is defined but never referenced (#986).

The issue that drove this check found 30 of 100 keys in
`android/app/src/main/res/values/strings.xml` unreferenced — including 2FA copy
that meant translated text never reached the screen. This check parses every
`<string name="...">` key and verifies it is referenced as either
`R.string.<key>` (Kotlin) or `@string/<key>` (XML), or appears in a string name
lookup such as `getIdentifier("<key>", "string", ...)`.

Usage:
    python3 .github/scripts/check_unused_string_resources.py [--root <repo-root>]

Exit codes:
    0 - every string key is referenced
    1 - one or more string keys are unused
"""
from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

RES_DIR = Path("android/app/src/main/res")
VALUES_FILE = RES_DIR / "values" / "strings.xml"
SOURCE_ROOTS = (Path("android/app/src"),)
STRING_KEY_RE = re.compile(r'<string\s+name="([^"]+)"')
ALLOWLIST = {
    # AndroidManifest components may sit in the same module; no dynamic keys today.
}


def key_reference_pattern(key: str) -> re.Pattern[str]:
    return re.compile(
        rf"(?:R\.string\.{re.escape(key)}\b|@string/{re.escape(key)}\b|"
        rf"getIdentifier\(\s*\"{re.escape(key)}\"\s*,\s*\"string\")"
    )


def find_unused_strings(root: Path) -> list[tuple[Path, str]]:
    values_file = root / VALUES_FILE
    if not values_file.is_file():
        return []
    keys = STRING_KEY_RE.findall(values_file.read_text(encoding="utf-8"))

    texts: list[str] = []
    for base in SOURCE_ROOTS:
        directory = root / base
        if not directory.is_dir():
            continue
        for path in sorted(directory.rglob("*")):
            if not path.is_file() or path == values_file:
                continue
            if path.suffix not in (".kt", ".xml"):
                continue
            texts.append(path.read_text(encoding="utf-8", errors="replace"))

    unused: list[tuple[Path, str]] = []
    relative_values = values_file.relative_to(root)
    for key in keys:
        if key in ALLOWLIST:
            continue
        pattern = key_reference_pattern(key)
        if not any(pattern.search(text) for text in texts):
            unused.append((relative_values, key))
    return unused


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument(
        "--root",
        type=Path,
        default=Path(__file__).resolve().parents[2],
        help="repository root (default: the checkout containing this script)",
    )
    args = parser.parse_args(argv)
    root = args.root.resolve()

    unused = find_unused_strings(root)
    for path, key in unused:
        print(f"::error::{path}: string resource '{key}' is defined but never referenced")
    if unused:
        print(
            f"{len(unused)} Android string resource(s) are unused. "
            "Delete them or wire them into the UI."
        )
        return 1
    print("OK: every Android string resource is referenced.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
