#!/usr/bin/env python3
"""Resolve only the fork/upstream release-number conflict in app/build.gradle.kts."""

import re
import sys
from pathlib import Path
from typing import Dict, List, Optional, Set


def parse_assignments(section: List[str]) -> Optional[Dict[str, str]]:
    assignments: Dict[str, str] = {}
    for line in section:
        value = line.strip()
        if not value:
            continue
        if re.fullmatch(r"versionCode\s*=\s*\d+", value):
            key = "versionCode"
        elif re.fullmatch(r'versionName\s*=\s*"[^"]+"', value):
            key = "versionName"
        else:
            return None
        if key in assignments:
            return None
        assignments[key] = line
    return assignments


def resolve(path: Path) -> None:
    lines = path.read_text().splitlines(keepends=True)
    output: List[str] = []
    ours_keys: Set[str] = set()
    theirs_keys: Set[str] = set()
    i = 0
    blocks = 0

    while i < len(lines):
        if not lines[i].startswith("<<<<<<< "):
            output.append(lines[i])
            i += 1
            continue

        blocks += 1
        i += 1
        ours: List[str] = []
        while i < len(lines) and not lines[i].startswith(("||||||| ", "=======", ">>>>>>> ")):
            ours.append(lines[i])
            i += 1

        if i < len(lines) and lines[i].startswith("||||||| "):
            i += 1
            while i < len(lines) and not lines[i].startswith(("=======", ">>>>>>> ")):
                i += 1
        if i >= len(lines) or not lines[i].startswith("======="):
            raise ValueError("Unsupported conflict marker layout")

        i += 1
        theirs: List[str] = []
        while i < len(lines) and not lines[i].startswith(">>>>>>> "):
            theirs.append(lines[i])
            i += 1
        if i >= len(lines):
            raise ValueError("Unclosed conflict marker")
        i += 1

        ours_assignments = parse_assignments(ours)
        theirs_assignments = parse_assignments(theirs)
        if ours_assignments is None or theirs_assignments is None:
            raise ValueError("Conflict includes more than versionCode/versionName")
        ours_keys.update(ours_assignments)
        theirs_keys.update(theirs_assignments)
        # Keep this fork's release numbering; preserve all non-conflicting upstream edits.
        output.extend(ours)

    expected = {"versionCode", "versionName"}
    if blocks == 0 or ours_keys != expected or theirs_keys != expected:
        raise ValueError("Conflict is not limited to the expected fork/upstream version fields")

    path.write_text("".join(output))


if __name__ == "__main__":
    try:
        resolve(Path(sys.argv[1]))
    except (IndexError, OSError, ValueError) as error:
        print(f"Cannot safely resolve version conflict: {error}", file=sys.stderr)
        sys.exit(1)
