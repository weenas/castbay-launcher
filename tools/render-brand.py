#!/usr/bin/env python3
"""Copy the canonical Weenas TV launcher assets into Android resource slots.

Run from the repository root with Python 3.
"""
from pathlib import Path
import shutil

ROOT = Path(__file__).resolve().parent.parent
BRAND = ROOT / "branding/launcher"
APP = ROOT / "app/src/main/res"

for density in ("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"):
    src = BRAND / "android" / f"mipmap-{density}" / "weenas_launcher.png"
    dst = APP / f"mipmap-{density}" / "weenas_launcher.png"
    dst.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(src, dst)
    print(dst.relative_to(ROOT))

for density in ("xhdpi", "zh-xhdpi"):
    src = BRAND / "banners" / ("dark-zh-640.png" if density == "zh-xhdpi" else "dark-en-640.png")
    dst = APP / f"drawable-{density}" / "weenas_banner.png"
    dst.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(src, dst)
    print(dst.relative_to(ROOT))
