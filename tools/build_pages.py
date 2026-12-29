#!/usr/bin/env python3
"""Prepare site/ for Cloudflare Pages builds from a clean Git checkout."""

import json
import os
import re
import shutil
import subprocess
import sys
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
SITE = ROOT / "site"
REPO = "weenas/castbay-launcher"
API = f"https://api.github.com/repos/{REPO}"
PUBLIC_ICON_BASE = "https://launcher.weenas.com/icons"


def github_headers(accept="application/vnd.github+json"):
    token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
    headers = {
        "User-Agent": "weenas-tv-pages-build",
        "Accept": accept,
        "X-GitHub-Api-Version": "2022-11-28",
    }
    if token:
        headers["Authorization"] = f"Bearer {token}"
    return headers


def get_json(url):
    request = urllib.request.Request(url, headers=github_headers())
    with urllib.request.urlopen(request, timeout=30) as response:
        return json.load(response)


def get_public_json(url):
    request = urllib.request.Request(url, headers={"User-Agent": "weenas-tv-pages-build", "Accept": "application/json"})
    with urllib.request.urlopen(request, timeout=30) as response:
        return json.load(response)


def download(url, path):
    request = urllib.request.Request(url, headers=github_headers("application/octet-stream"))
    with urllib.request.urlopen(request, timeout=120) as response, path.open("wb") as output:
        shutil.copyfileobj(response, output)


def download_public(url, path):
    request = urllib.request.Request(url, headers={"User-Agent": "weenas-tv-pages-build"})
    with urllib.request.urlopen(request, timeout=120) as response, path.open("wb") as output:
        shutil.copyfileobj(response, output)


def main():
    subprocess.run([sys.executable, str(ROOT / "tools" / "build_legal.py")], check=True)
    branch = os.environ.get("CF_PAGES_BRANCH")
    if branch and branch != "main":
        print(f"Preparing static Pages preview for branch {branch}; production-only release assets are omitted")
        return

    releases = get_json(f"{API}/releases?per_page=12")
    releases = [release for release in releases if not release.get("draft") and not release.get("prerelease")]
    latest = releases[0] if releases else None
    download_dir = SITE / "download"
    shutil.rmtree(download_dir, ignore_errors=True)
    download_dir.mkdir(parents=True)
    apk_assets = [asset for asset in latest.get("assets", []) if asset.get("name") == "castbay-launcher.apk"] if latest else []
    if latest and not apk_assets:
        version = latest.get("tag_name", "").lstrip("v")
        apk_assets = [asset for asset in latest.get("assets", []) if asset.get("name") in {"castbay-tv.apk", f"castbay-launcher-{version}.apk"}]
    if latest and not apk_assets:
        raise SystemExit(f"Release {latest.get('tag_name')} has no castbay-tv.apk asset")
    # The public changelog is curated separately. Never publish GitHub release bodies here:
    # they can contain operational details that do not belong on the product site.
    curated_path = SITE / "changelog-notes.json"
    curated_data = {"releases": []}
    if curated_path.exists():
        curated_data = json.loads(curated_path.read_text(encoding="utf-8"))
    published_versions = {
        release["tag_name"].lstrip("v")
        for release in releases
        if release.get("tag_name")
    }
    # Zero means there is no published release yet.
    version = latest["tag_name"] if latest else "0"
    (download_dir / "version.txt").write_text(version, encoding="utf-8")

    notes_data = {
        "releases": [
            release for release in curated_data.get("releases", [])
            if release.get("v") in published_versions
        ]
    }
    (download_dir / "notes.json").write_text(
        json.dumps(notes_data, ensure_ascii=False, separators=(",", ":")) + "\n",
        encoding="utf-8",
    )
    stars = get_json(API)
    (download_dir / "stars.json").write_text(json.dumps({"stars": stars["stargazers_count"]}), encoding="utf-8")

    tools_dir = SITE / "tools"
    shutil.rmtree(tools_dir, ignore_errors=True)
    tools_dir.mkdir(parents=True)
    for name in ("install.sh", "restore.sh", "report.sh", "selftest.sh"):
        shutil.copy2(ROOT / "tools" / name, tools_dir / name)
    shutil.copy2(ROOT / "tools" / "get.sh", SITE / "install.sh")

    # These public icon assets were previously assembled for tv.weenas.com from local sources.
    # The local source collections are intentionally excluded from Git, so mirror the existing
    # public catalog and its images during Pages builds instead of publishing a partial catalog.
    icons_dir = SITE / "icons"
    shutil.rmtree(icons_dir, ignore_errors=True)
    icons_dir.mkdir(parents=True)
    icon_index = get_public_json(f"{PUBLIC_ICON_BASE}/index.json")
    icon_paths = sorted({
        entry["p"]
        for choices in icon_index.get("choices", {}).values()
        for entry in choices
        if isinstance(entry, dict) and isinstance(entry.get("p"), str)
        and re.fullmatch(r"p/[A-Za-z0-9._-]+\.(?:png|jpe?g|webp)", entry["p"], re.I)
    })
    (icons_dir / "index.json").write_text(json.dumps(icon_index, ensure_ascii=False), encoding="utf-8")
    (icons_dir / "p").mkdir()

    def fetch_icon(relative_path):
        download_public(f"{PUBLIC_ICON_BASE}/{relative_path}", icons_dir / relative_path)

    with ThreadPoolExecutor(max_workers=12) as pool:
        list(pool.map(fetch_icon, icon_paths))

    release_status = latest["tag_name"] if latest else "no published release"
    print(f"Prepared Pages output for {release_status} ({len(apk_assets)} R2-backed release APKs, {len(icon_paths)} icons)")


if __name__ == "__main__":
    main()
