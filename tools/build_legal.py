#!/usr/bin/env python3
"""Render the public legal pages from the same text packaged in the Android app."""

import argparse
import html
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "legal" / "legal_content.json"
BASE = "https://launcher.weenas.com"


def render(locale, key, document, data):
    is_zh = locale == "zh"
    title = document["title"]
    h1 = html.escape(title)
    description = "映湾桌面隐私政策。" if is_zh and key == "privacy" else (
        "CastBay Launcher privacy policy." if key == "privacy" else
        "映湾桌面用户协议。" if is_zh else "CastBay Launcher user agreement."
    )
    date = f"更新日期：{data['updated']}" if is_zh else f"Last updated: {data['updated']}"
    home = "/zh/" if is_zh else "/"
    home_name = "映湾桌面" if is_zh else "CastBay Launcher"
    suffix = "terms" if key == "terms" else "privacy"
    current_path = f"/{'zh/' if is_zh else ''}{suffix}/"
    other = f"/{'' if is_zh else 'zh/'}{suffix}/"
    other_label = "English" if is_zh else "中文"
    font_line = "1.8" if is_zh else "1.7"
    header_nav = [
        ("功能" if is_zh else "Features", home + "#features"),
        ("常见问题" if is_zh else "FAQ", home + "#faq"),
        ("更新日志" if is_zh else "Changelog", "/zh/changelog/" if is_zh else "/changelog/"),
        ("GitHub", "https://github.com/weenas/castbay-launcher"),
    ]
    nav_html = "".join(f'<a href="{href}">{label}</a>' for label, href in header_nav)
    brand_svg = '''<svg width="32" height="32" viewBox="0 0 256 256" aria-hidden="true"><rect width="256" height="256" rx="49" fill="#211638"/><rect x="52" y="52" width="92" height="70" rx="16" fill="#79D9F7"/><rect x="155" y="52" width="49" height="70" rx="14" fill="#E8F7FF"/><rect x="52" y="134" width="70" height="70" rx="15" fill="#E8F7FF"/><rect x="134" y="134" width="70" height="70" rx="15" fill="#FFB36B"/></svg>'''
    brand = "映湾桌面" if is_zh else "CastBay Launcher"
    download = "下载" if is_zh else "Download"
    footer_links = (
        f'<a href="/{"zh/" if is_zh else ""}terms/">{"用户协议" if is_zh else "User Agreement"}</a>'
        f'<a href="/{"zh/" if is_zh else ""}privacy/">{"隐私政策" if is_zh else "Privacy Policy"}</a>'
        f'<a href="https://castbay.app">{"映湾投屏" if is_zh else "CastBay"}</a>'
    )
    mit = (
        '基于 pengchujin 的 <a href="https://github.com/pengchujin/aerial-tv">Aerial</a> 开源项目，遵循 MIT 许可。'
        if is_zh else
        'Based on the <a href="https://github.com/pengchujin/aerial-tv">Aerial</a> open-source project by pengchujin (MIT License).'
    )
    attribution = (
        "映湾桌面是独立项目，与 Apple、小米、TCL、海尔、OPPO、索尼均无关联。每日精选图片来自必应，版权归原作者所有。"
        if is_zh else
        "CastBay Launcher is independent and not affiliated with Apple, Xiaomi, TCL, Haier, OPPO or Sony. Bing daily photos belong to their respective owners."
    )
    sections = []
    for section in document["sections"]:
        sections.append(f"<h2>{html.escape(section['heading'])}</h2>")
        sections.extend(f"<p>{html.escape(paragraph)}</p>" for paragraph in section["paragraphs"])
    return f'''<!doctype html>
<html lang="{'zh-CN' if is_zh else 'en'}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="description" content="{html.escape(description, quote=True)}">
<link rel="canonical" href="{BASE}{current_path}">
<link rel="alternate" hreflang="{'zh-CN' if is_zh else 'en'}" href="{BASE}{current_path}">
<link rel="alternate" hreflang="{'en' if is_zh else 'zh-CN'}" href="{BASE}{other}">
<title>{h1} · {html.escape(home_name)}</title>
<link rel="stylesheet" href="/site-shell.css?v=1">
<style>
body{{font:16px/{font_line} system-ui,sans-serif}}main.legal-content{{max-width:760px;margin:0 auto;padding:48px 24px 80px}}h1,h2{{line-height:1.3}}h1{{font-size:clamp(36px,8vw,58px)}}.legal-content p{{color:var(--shell-muted)}}
</style>
<script src="https://static.weenas.com/v3/hide-on-scroll.js" defer></script>
</head>
<body>
<header class="site-header" data-hide-on-scroll><div class="site-shell"><a class="site-brand" href="{home}" aria-label="{brand}">{brand_svg}<span>{brand}</span></a><nav class="site-nav" id="site-nav">{nav_html}<a class="site-nav-download" href="https://github.com/weenas/castbay-launcher/releases/latest/download/castbay-launcher.apk">{download}</a></nav><a class="site-language" href="{other}" data-lang="{'en' if is_zh else 'zh'}" hreflang="{'en' if is_zh else 'zh-CN'}" lang="{'en' if is_zh else 'zh-CN'}">{other_label}</a><a class="site-download" href="https://github.com/weenas/castbay-launcher/releases/latest/download/castbay-launcher.apk">{download}</a><button class="site-menu-button" type="button" aria-label="{'打开导航' if is_zh else 'Open navigation'}" aria-controls="site-nav" aria-expanded="false"><span></span><span></span><span></span></button></div></header>
<main class="legal-content">
<h1>{h1}</h1>
<p>{date}</p>
{''.join(sections)}
</main>
<footer class="site-footer"><div class="site-shell"><div class="site-footer-main"><p class="site-copyright">© 2026 {brand} · {"映湾科技" if is_zh else "Yingwan"}</p><p class="site-mit">{mit}</p><p class="site-attribution">{attribution}</p></div><nav class="site-footer-links" aria-label="{"页脚导航" if is_zh else "Footer navigation"}">{footer_links}</nav></div></footer>
<script src="/site-shell.js" defer></script>
</body></html>
'''


def outputs(data):
    result = {}
    for locale, translations in data["locales"].items():
        for key, document in translations.items():
            folder = "zh/" if locale == "zh" else ""
            result[ROOT / "site" / folder / key / "index.html"] = render(locale, key, document, data)
    return result


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--check", action="store_true", help="fail if generated pages are out of date")
    args = parser.parse_args()
    data = json.loads(SOURCE.read_text(encoding="utf-8"))
    for path, content in outputs(data).items():
        if args.check:
            if not path.exists() or path.read_text(encoding="utf-8") != content:
                raise SystemExit(f"Generated legal page is out of date: {path.relative_to(ROOT)}")
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content, encoding="utf-8")
    print("Legal pages are up to date" if args.check else "Rendered bilingual legal pages")


if __name__ == "__main__":
    main()
