"""把 MC item 模型 JSON 渲染成等距投影预览图，用于肉眼检查几何。

不是游戏渲染器，只画盒子轮廓 + 面朝向明暗，足够发现浮空零件、比例失调、
握柄过粗这类结构问题。

运行：python -I tools/preview_model.py bamboo_sword
输出：build/model-preview/<name>.png
"""

from __future__ import annotations

import json
import sys
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
MODELS = ROOT / "src/main/resources/assets/dushiyineng/models/item"
OUT = ROOT / "build/model-preview"

# 等距投影：x 向右下，z 向左下，y 向上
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
    path = MODELS / f"{name}.json"
    data = json.loads(path.read_text(encoding="utf-8"))
    elements = data.get("elements", [])
    if not elements:
        print(f"{name}: 没有 elements（平面物品），跳过")
        return

    pts = []
    for e in elements:
        x0, y0, z0 = e["from"]
        x1, y1, z1 = e["to"]
        for x in (x0, x1):
            for y in (y0, y1):
                for z in (z0, z1):
                    pts.append(project((x, y, z), 0, 0))
    minx = min(p[0] for p in pts)
    maxx = max(p[0] for p in pts)
    miny = min(p[1] for p in pts)
    maxy = max(p[1] for p in pts)
    w = int(maxx - minx) + PAD * 2
    h = int(maxy - miny) + PAD * 2
    cx = PAD - minx
    cy = PAD - miny

    im = Image.new("RGB", (w, h), (24, 24, 30))
    d = ImageDraw.Draw(im)

    # 按 y 从低到高画，靠后的盒子先画
    ordered = sorted(elements, key=lambda e: sum(e["from"]))
    shades = {(0, 1, 0): (150, 170, 190), (1, 0, 0): (110, 130, 150), (0, 0, 1): (90, 105, 125)}

    for idx, e in enumerate(ordered):
        x0, y0, z0 = e["from"]
        x1, y1, z1 = e["to"]
        corners = {
            (x, y, z): project((x, y, z), cx, cy)
            for x in (x0, x1) for y in (y0, y1) for z in (z0, z1)
        }
        # 只看可见的三个面：+x / +z / +y
        faces = [
            ([(x1, y0, z0), (x1, y1, z0), (x1, y1, z1), (x1, y0, z1)], (1, 0, 0)),
            ([(x0, y0, z1), (x0, y1, z1), (x1, y1, z1), (x1, y0, z1)], (0, 0, 1)),
            ([(x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)], (0, 1, 0)),
        ]
        for quad, key in faces:
            poly = [corners[p] for p in quad]
            d.polygon(poly, fill=shades[key], outline=(40, 44, 56))

    OUT.mkdir(parents=True, exist_ok=True)
    dest = OUT / f"{name}.png"
    im.save(dest)
    print(f"{name}: {len(elements)} 段 -> {dest} ({w}x{h})")


if __name__ == "__main__":
    args = sys.argv[1:]
    if not args:
        args = ["bamboo_sword", "zero_lance", "gravity_hammer", "folding_umbrella", "riot_baton"]
    for a in args:
        main(a)
