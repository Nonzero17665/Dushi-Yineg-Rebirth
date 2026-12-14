"""渲染 geo 模型为等距预览，检查 cube 形状。

geo 的 cube 只有 origin/size（不像 vanilla JSON 有 from/to），
用同一套等距投影画出来，判断模型是立体还是薄片。

运行：python -I tools/preview_geo.py training_wood_sword
"""

from __future__ import annotations

import json
import sys
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
GEO = ROOT / "src/main/resources/assets/dushiyineng/geo"
OUT = ROOT / "build/model-preview"

AX = (1.0, 0.5)
AZ = (-1.0, 0.5)
AY = (0.0, -1.0)
SCALE = 14
PAD = 90


def project(p, cx, cy):
    x, y, z = p
    return (cx + (x * AX[0] + z * AZ[0]) * SCALE,
            cy + (x * AX[1] + z * AZ[1] + y * AY[1]) * SCALE)


def main(name):
    data = json.loads((GEO / f"{name}.geo.json").read_text(encoding="utf-8"))
    geo = data["minecraft:geometry"][0]
    cubes = []
    for bone in geo.get("bones", []):
        px, py, pz = bone.get("pivot", [0, 0, 0])
        for c in bone.get("cubes", []):
            ox, oy, oz = c["origin"]
            sx, sy, sz = c["size"]
            cubes.append((ox, oy, oz, ox + sx, oy + sy, oz + sz))

    if not cubes:
        print(f"{name}: 没有 cube")
        return

    pts = []
    for c in cubes:
        for x in (c[0], c[3]):
            for y in (c[1], c[4]):
                for z in (c[2], c[5]):
                    pts.append(project((x, y, z), 0, 0))
    minx, maxx = min(p[0] for p in pts), max(p[0] for p in pts)
    miny, maxy = min(p[1] for p in pts), max(p[1] for p in pts)
    w, h = int(maxx - minx) + PAD * 2, int(maxy - miny) + PAD * 2
    cx, cy = PAD - minx, PAD - miny

    im = Image.new("RGB", (w, h), (24, 24, 30))
    d = ImageDraw.Draw(im)
    shades = {(1, 0, 0): (150, 170, 190), (0, 0, 1): (95, 110, 130), (0, 1, 0): (175, 190, 205)}

    for c in sorted(cubes, key=lambda c: (c[1], c[2])):
        x0, y0, z0, x1, y1, z1 = c
        corners = {(x, y, z): project((x, y, z), cx, cy)
                   for x in (x0, x1) for y in (y0, y1) for z in (z0, z1)}
        for quad, key in (
            ([(x1, y0, z0), (x1, y1, z0), (x1, y1, z1), (x1, y0, z1)], (1, 0, 0)),
            ([(x0, y0, z1), (x0, y1, z1), (x1, y1, z1), (x1, y0, z1)], (0, 0, 1)),
            ([(x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)], (0, 1, 0)),
        ):
            d.polygon([corners[p] for p in quad], fill=shades[key], outline=(45, 50, 62))

    OUT.mkdir(parents=True, exist_ok=True)
    dest = OUT / f"geo-{name}.png"
    im.save(dest)
    print(f"{name}: {len(cubes)} cube -> {dest} ({w}x{h})")


if __name__ == "__main__":
    for a in (sys.argv[1:] or ["training_wood_sword", "zero_lance", "gravity_hammer"]):
        main(a)
