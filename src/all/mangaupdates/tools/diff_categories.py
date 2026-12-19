#!/usr/bin/env python3
"""
Compares categories.txt (your full MangaUpdates tag list, from export_categories.py)
against CategoryAssignments.kt (the tags you've already sorted into groups), and
prints every tag that's in categories.txt but missing from CategoryAssignments.kt.

Usage:
    python diff_categories.py
    python diff_categories.py --categories path/to/categories.txt --assignments path/to/CategoryAssignments.kt

By default it looks for categories.txt next to this script, and for
CategoryAssignments.kt in ../src/eu/kanade/tachiyomi/extension/all/mangaupdates/
(i.e. assumes you're running it from tools/ in the mangaupdates extension, same
place export_categories.py lives).

Matching is exact-name only, the same as the extension itself: lowercased, with
runs of spaces/dashes/underscores collapsed to one space. Nothing fuzzy.
"""
import argparse
import re
import sys
from pathlib import Path

NAME_SEPARATORS = re.compile(r"[\s_-]+")


def normalize(name: str) -> str:
    return NAME_SEPARATORS.sub(" ", name.strip().lower()).strip()


def read_categories_txt(path: Path) -> list[str]:
    names = []
    for line in path.read_text(encoding="utf-8").splitlines():
        # export_categories.py writes "Name" or "Name\tusage"; keep just the name.
        name = line.split("\t", 1)[0].strip()
        if name:
            names.append(name)
    return names


def read_assigned_names(path: Path) -> set[str]:
    assigned = set()
    in_group = False
    for raw in path.read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        if line.startswith("[") and line.endswith("]"):
            in_group = line[1:-1].strip() != ""
            continue
        if in_group:
            assigned.add(normalize(line))
    return assigned


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    here = Path(__file__).parent
    parser.add_argument("--categories", type=Path, default=here / "categories.txt")
    parser.add_argument(
        "--assignments",
        type=Path,
        default=here.parent / "src/eu/kanade/tachiyomi/extension/all/mangaupdates/CategoryAssignments.kt",
    )
    args = parser.parse_args()

    if not args.categories.exists():
        sys.exit(f"Can't find {args.categories} — run export_categories.py first, or pass --categories.")
    if not args.assignments.exists():
        sys.exit(f"Can't find {args.assignments} — pass --assignments path/to/CategoryAssignments.kt.")

    all_tags = read_categories_txt(args.categories)
    assigned = read_assigned_names(args.assignments)

    seen = set()
    missing = []
    for name in all_tags:
        key = normalize(name)
        if key not in assigned and key not in seen:
            seen.add(key)
            missing.append(name)

    out = here / "missing_categories.txt"
    out.write_text("\n".join(missing) + ("\n" if missing else ""), encoding="utf-8")

    print(f"{len(all_tags)} tags in {args.categories.name}")
    print(f"{len(assigned)} tags already assigned to a group in {args.assignments.name}")
    print(f"{len(missing)} tags not yet assigned (these end up in \"Other\")")
    print(f"Wrote the missing ones to {out}")


if __name__ == "__main__":
    main()
