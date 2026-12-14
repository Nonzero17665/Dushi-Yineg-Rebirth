"""按 gui display 变换把模型投影成 16x16 图标预览。

不是 MC 渲染器，只做正交投影 + 面朝向明暗，用来判断"图标里能不能看出兵器形状"。
这是提交前唯一能自查 GUI 观感的手段。

运行：python -I tools/preview_icon.py training_wood_sword
"""

from __future__ import annotations

import json
import math
import sys
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
MODELS = ROOT / "src/main/resources/assets/dushiyineng/models/item"
OUT = ROOT / "build/model-preview"
ICON = 16
ZOOM = 16


def rot_point(p, deg, axis):
    x, y, z = p
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    if axis == "x":
        return (x, y * c - z * s, y * s + z * c)
    if axis == "y":
        return (x * c + z * s, y, -x * s + z * c)
    return (x * c - y * s, x * s + y * c, z)


def main(name):
    data = json.loads((MODELS / f"{name}.json").read_text(encoding="utf-8"))
    elements = data.get("elements", [])
    if not elements:
        print(f"{name}: 无 elements")
        return
    gui = data.get("display", {}).get("gui", {})
    rx, ry, rz = gui.get("rotation", [0, 0, 0])
    tx, ty, tz = gui.get("translation", [0, 0, 0])
    scale = gui.get("scale", [1, 1, 1])[0]

    # 模型坐标 0..16 居中到原点
    def tf(p):
        x = (p[0] - 8) * scale + tx * scale
        y = (p[1] - 8) * scale + ty * scale
        z = (p[2] - 8) * scale + tz * scale
        for ang, axis in ((rx, "x"), (ry, "y"), (rz, "z")):
            x, y, z = rot_point((x, y, z), ang, axis)
        return (x, y, z)

    polys = []
    for e in elements:
        a, b = e["from"], e["to"]
        corners = {
            (i, j, k): tf((a[0] if i == 0 else b[0],
                           a[1] if j == 0 else b[1],
                           a[2] if k == 0 else b[2]))
            for i in (0, 1) for j in (0, 1) for k in (0, 1)
        }
        faces = [
            ([(0, 0, 1), (0, 1, 1), (1, 1, 1), (1, 0, 1)], 0.95),
            ([(0, 0, 0), (0, 1, 0), (1, 1, 0), (1, 0, 0)], 0.55),
            ([(1, 0, 0), (1, 1, 0), (1, 1, 1), (1, 0, 1)], 0.78),
            ([(0, 0, 0), (0, 1, 0), (0, 1, 1), (0, 0, 1)], 0.68),
            ([(0, 1, 0), (1, 1, 0), (1, 1, 1), (0, 1, 1)], 1.0),
            ([(0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1)], 0.45),
        ]
        for quad, shade in faces:
            pts = [corners[c] for c in quad]
            # 背面剔除：法线朝 +z 才画
            (x1, y1, z1), (x2, y2, z2), (x3, y3, z3) = pts[0], pts[1], pts[2]
            nx = (y2 - y1) * (z3 - z1) - (z2 - z1) * (y3 - y1)
            ny = (z2 - z1) * (x3 - x1) - (x2 - x1) * (z3 - z1)
            nz = (x2 - x1) * (y3 - y1) - (y2 - y1) * (x3 - x1)
            if nz <= 0:
                continue
            depth = sum(p[2] for p in pts) / 4.0
            polys.append((depth, pts, shade))

    polys.sort(key=lambda t: t[0])
    im = Image.new("RGBA", (ICON * ZOOM, ICON * ZOOM), (26, 26, 32, 255))
    d = ImageDraw.Draw(im)
    cx = cy = ICON * ZOOM / 2
    for depth, pts, shade in polys:
        poly = [(cx + p[0] * (ZOOM / 16 * 16) / 2, cy - p[1] * (ZOOM / 16 * 16) / 2) for p in pts]
        v = int(120 * shade)
        d.polygon(poly, fill=(v, v + 14, v + 26, 255), outline=(30, 34, 44, 255))

    OUT.mkdir(parents=True, exist_ok=True)
    dest = OUT / f"icon-{name}.png"
    im.save(dest)
    print(f"{name}: {len(polys)} 面 -> {dest}")


if __name__ == "__main__":
    for a in (sys.argv[1:] or ["training_wood_sword", "zero_lance", "gravity_hammer"]):
        main(a)
