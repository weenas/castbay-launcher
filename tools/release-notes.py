#!/usr/bin/env python3
"""Render curated release notes for GitHub Releases and the TV update client.

The source of truth is site/changelog-notes.json. GitHub-generated release bodies
contain pull-request titles, author handles, and repository links, so they must
never be used for customer-facing release notes.
"""
import argparse
import json
from pathlib import Path
import re
import sys

KEEP = 12


def version_key(tag: str) -> str:
    return tag.removeprefix("v")


def load_curated():
    path = Path(__file__).resolve().parents[1] / "site" / "changelog-notes.json"
    data = json.loads(path.read_text(encoding="utf-8"))
    releases = {}
    for release in data.get("releases", []):
        version = version_key(str(release.get("v", "")))
        if version:
            releases[version] = release
    return releases


def github_body(version: str, curated: dict) -> str:
    release = curated.get(version_key(version))
    if not release or not release.get("zh"):
        raise SystemExit(f"No curated Chinese release notes for {version}; refusing to publish generated notes")
    lines = ["## 更新内容", ""]
    lines.extend(f"- {item}" for item in release["zh"])
    return "\n".join(lines) + "\n"


def published_releases(raw):
    if isinstance(raw, list) and raw and isinstance(raw[0], list):
        raw = [release for page in raw for release in page]
    return [
        release for release in raw
        if not release.get("draft") and not release.get("prerelease")
        and re.fullmatch(r"v?[0-9]+(?:[.][0-9]+)+", release.get("tag_name", ""))
    ]


def runtime_notes(raw, curated):
    published = published_releases(raw)
    if not published:
        raise SystemExit("No published stable releases found")
    latest = published[0]
    latest_version = version_key(latest["tag_name"])
    latest_note = curated.get(latest_version)
    if not latest_note or not latest_note.get("zh"):
        raise SystemExit(f"Latest published release {latest['tag_name']} has no curated Chinese notes")
    results = []
    for release in published[:KEEP]:
        version = version_key(release["tag_name"])
        note = curated.get(version)
        if not note or not note.get("zh"):
            continue
        item = {"v": version, "zh": note["zh"], "en": note.get("en", [])}
        published_at = release.get("published_at") or note.get("date") or ""
        if published_at:
            item["date"] = published_at[:10]
        results.append(item)
    return {"releases": results}


def main():
    parser = argparse.ArgumentParser()
    mode = parser.add_mutually_exclusive_group(required=True)
    mode.add_argument("--version", help="Render the curated body for a release tag")
    mode.add_argument("--published", action="store_true", help="Convert GitHub releases JSON from stdin to runtime notes JSON")
    parser.add_argument("--format", choices=["github"], help="Output format for --version")
    args = parser.parse_args()
    curated = load_curated()
    if args.version:
        if args.format != "github":
            parser.error("--version requires --format github")
        sys.stdout.write(github_body(args.version, curated))
    else:
        if args.format:
            parser.error("--format is only valid with --version")
        json.dump(runtime_notes(json.load(sys.stdin), curated), sys.stdout,
                  ensure_ascii=False, separators=(",", ":"))
        sys.stdout.write("\n")


if __name__ == "__main__":
    main()
