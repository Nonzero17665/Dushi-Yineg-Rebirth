"""把武器剪影转成 GeckoLib geo 模型。

复用 weapons_hd.py 的 weapon_elements()：同一套剪影，输出两种格式——
vanilla JSON（备选）和 geo（主用）。geo 支持 cube rotation，后续加斜面更容易。

运行：python -I tools/weapons_geo.py
"""

from __future__ import annotations

import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import weapons_hd as hd

ROOT = Path(__file__).resolve().parents[1]
GEO = ROOT / "src/main/resources/assets/dushiyineng/geo"

# geo 的 uv 是各面展开的起点，按材质分区给起点
UV_START = {
    "handle": (2, 34),
    "metal": (18, 2),
    "accent": (50, 2),
    "dark": (2, 2),
}

REGION_KEY = {
    "handle": "handle",
    "metal": "metal",
    "accent": "accent",
    "dark": "dark",
}


def region_of(uv_rect):
    """反查这个 uv 矩形属于哪个分区。"""
    u = uv_rect[0]
    if u >= 48:
        return "accent"
    if u >= 16:
        return "metal"
    if uv_rect[1] >= 32:
        return "dark"
    return "handle"


def to_geo(item_id, elements, kind):
    cubes = []
    for e in elements:
        a, b = e["from"], e["to"]
        uv_rect = e["faces"]["north"]["uv"]
        key = region_of(uv_rect)
        cubes.append({
            "origin": [round(v, 3) for v in a],
            "size": [round(b[i] - a[i], 3) for i in range(3)],
            "uv": list(UV_START[key]),
        })
    return {
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": f"geometry.dushiyineng.{item_id}",
                "texture_width": 64,
                "texture_height": 64,
                "visible_bounds_width": 6,
                "visible_bounds_height": 20,
                "visible_bounds_offset": [0, 8, 0],
            },
            "bones": [{
                "name": "item",
                "pivot": [0, 0, 0],
                "cubes": cubes,
            }],
        }],
    }


def main():
    GEO.mkdir(parents=True, exist_ok=True)
    count = 0
    for item_id, kind in hd.KIND.items():
        elements = hd.weapon_elements(kind)
        data = to_geo(item_id, elements, kind)
        (GEO / f"{item_id}.geo.json").write_text(
            json.dumps(data, ensure_ascii=False, indent="\t") + "\n", encoding="utf-8")
        count += 1
        print(f"{item_id}: {len(elements)} cube")
    print(f"共 {count} 个 geo")


if __name__ == "__main__":
    main()
