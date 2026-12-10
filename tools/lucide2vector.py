#!/usr/bin/env python3
"""
Converts Lucide SVG icons (ISC licence, https://lucide.dev) into Android vector drawables for :core:designsystem.

Usage: python3 tools/lucide2vector.py <dir-with-lucide-svgs> <res/drawable output dir>

Lucide matches the prototype's placeholder style exactly: 24x24 grid, 2px stroke, round caps and joins.
Icons are drawn white and tinted at runtime by PodstashIcon.
"""
import math
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

LUCIDE_VERSION = "1.84.0"

# our name -> (lucide name, filled, stroke width)
ICONS = {
    "grid": ("layout-grid", False, 2),
    "search": ("search", False, 2),
    "upnext": ("list-video", False, 2),
    "user": ("user", False, 2),
    "back": ("arrow-left", False, 2),
    "more": ("ellipsis-vertical", False, 2),
    "play": ("play", True, 2),
    "pause": ("pause", True, 2),
    "rewind": ("rotate-ccw", False, 2),
    "forward": ("rotate-cw", False, 2),
    "rewind_thin": ("rotate-ccw", False, 1.6),
    "forward_thin": ("rotate-cw", False, 1.6),
    "chevron_down": ("chevron-down", False, 2),
    "chevron_up": ("chevron-up", False, 2),
    "chevron_right": ("chevron-right", False, 2),
    "sleep": ("moon", False, 2),
    "gauge": ("gauge", False, 2),
    "scissors": ("scissors", False, 2),
    "volume": ("volume-2", False, 2),
    "check": ("check", False, 2),
    "check_circle": ("circle-check", False, 2),
    "settings": ("settings", False, 2),
    "mic": ("mic", False, 2),
    "link": ("link", False, 2),
    "clock": ("clock", False, 2),
    "downloaded": ("arrow-down-to-line", False, 2),
    "archive": ("archive", False, 2),
    "close": ("x", False, 2),
    "list_plus": ("list-plus", False, 2),
    "chart": ("chart-line", False, 2),
    "download": ("download", False, 2),
    "file": ("file", False, 2),
    "plus": ("plus", False, 2),
    "minus": ("minus", False, 2),
    "grip": ("equal", False, 2),
    "info": ("info", False, 2),
    "shuffle": ("shuffle", False, 2),
    "refresh": ("refresh-cw", False, 2),
    "palette": ("palette", False, 2),
    "list": ("list", False, 2),
    "trash": ("trash-2", False, 2),
    "book": ("book-open", False, 2),
    "sort": ("arrow-down-up", False, 2),
    "move_top": ("arrow-up-to-line", False, 2),
    "move_bottom": ("arrow-down-to-line", False, 2),
}


def num(v):
    return float(v) if v is not None else 0.0


def fmt(x):
    s = f"{x:.3f}".rstrip("0").rstrip(".")
    return s if s not in ("-0", "") else "0"


def circle(cx, cy, r):
    return f"M{fmt(cx - r)},{fmt(cy)}a{fmt(r)},{fmt(r)} 0 1,0 {fmt(2 * r)},0a{fmt(r)},{fmt(r)} 0 1,0 {fmt(-2 * r)},0Z"


def ellipse(cx, cy, rx, ry):
    return f"M{fmt(cx - rx)},{fmt(cy)}a{fmt(rx)},{fmt(ry)} 0 1,0 {fmt(2 * rx)},0a{fmt(rx)},{fmt(ry)} 0 1,0 {fmt(-2 * rx)},0Z"


def rect(x, y, w, h, rx, ry):
    if rx == 0 and ry == 0:
        return f"M{fmt(x)},{fmt(y)}h{fmt(w)}v{fmt(h)}h{fmt(-w)}Z"
    rx = rx or ry
    ry = ry or rx
    rx, ry = min(rx, w / 2), min(ry, h / 2)
    return (
        f"M{fmt(x + rx)},{fmt(y)}h{fmt(w - 2 * rx)}a{fmt(rx)},{fmt(ry)} 0 0,1 {fmt(rx)},{fmt(ry)}"
        f"v{fmt(h - 2 * ry)}a{fmt(rx)},{fmt(ry)} 0 0,1 {fmt(-rx)},{fmt(ry)}"
        f"h{fmt(-(w - 2 * rx))}a{fmt(rx)},{fmt(ry)} 0 0,1 {fmt(-rx)},{fmt(-ry)}"
        f"v{fmt(-(h - 2 * ry))}a{fmt(rx)},{fmt(ry)} 0 0,1 {fmt(rx)},{fmt(-ry)}Z"
    )


def points(p, close):
    nums = [float(n) for n in re.findall(r"-?[\d.]+(?:e-?\d+)?", p)]
    pairs = list(zip(nums[::2], nums[1::2]))
    d = "M" + " L".join(f"{fmt(a)},{fmt(b)}" for a, b in pairs)
    return d + ("Z" if close else "")


def element_to_path(el):
    tag = el.tag.split("}")[-1]
    a = el.attrib
    if tag == "path":
        return a["d"]
    if tag == "circle":
        return circle(num(a.get("cx")), num(a.get("cy")), num(a.get("r")))
    if tag == "ellipse":
        return ellipse(num(a.get("cx")), num(a.get("cy")), num(a.get("rx")), num(a.get("ry")))
    if tag == "rect":
        return rect(num(a.get("x")), num(a.get("y")), num(a["width"]), num(a["height"]), num(a.get("rx")), num(a.get("ry")))
    if tag == "line":
        return f"M{a['x1']},{a['y1']}L{a['x2']},{a['y2']}"
    if tag == "polyline":
        return points(a["points"], False)
    if tag == "polygon":
        return points(a["points"], True)
    raise ValueError(f"unsupported element {tag}")


def convert(svg: Path, filled: bool, stroke: float) -> str:
    root = ET.parse(svg).getroot()
    paths = []
    for el in root.iter():
        tag = el.tag.split("}")[-1]
        if tag in ("svg", "title", "desc"):
            continue
        d = element_to_path(el)
        fill = ' android:fillColor="#FFFFFFFF"' if filled else ""
        paths.append(
            f'    <path\n        android:pathData="{d}"{fill}\n'
            f'        android:strokeColor="#FFFFFFFF"\n        android:strokeWidth="{fmt(stroke)}"\n'
            f'        android:strokeLineCap="round"\n        android:strokeLineJoin="round" />'
        )
    return (
        f'<?xml version="1.0" encoding="utf-8"?>\n<!-- Lucide "{svg.stem}" v{LUCIDE_VERSION} (ISC). Generated by tools/lucide2vector.py -->\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="24dp"\n    android:height="24dp"\n    android:viewportWidth="24"\n    android:viewportHeight="24">\n'
        + "\n".join(paths)
        + "\n</vector>\n"
    )


def main():
    src, out = Path(sys.argv[1]), Path(sys.argv[2])
    out.mkdir(parents=True, exist_ok=True)
    for name, (lucide, filled, stroke) in ICONS.items():
        (out / f"ps_ic_{name}.xml").write_text(convert(src / f"{lucide}.svg", filled, stroke))
    print(f"wrote {len(ICONS)} icons to {out}")


if __name__ == "__main__":
    main()
