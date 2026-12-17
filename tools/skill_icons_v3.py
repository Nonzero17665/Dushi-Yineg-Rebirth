# -*- coding: utf-8 -*-
"""异能扩充 v3 的 28 个 16×16 技能图标：与旧图标同一套深色玻璃底 + 发光符号。

调用：ability_pack_v3.py → generate_icons(ABILITIES)；也可直接运行本文件生成验收拼图。
"""
import math
import os
import sys

from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "tools"))

from skill_icons_v2 import S, base, glow_layer  # noqa: E402

OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "dushiyineng", "textures", "gui", "skill")
BUILD = os.path.join(ROOT, "build")


def _painter(name):
    def fn(d, c, w, glow):
        def ln(pts, width=None, color=None):
            d.line(pts, fill=color or c, width=width or w, joint="curve")

        def ring(cx, cy, r, width=None, color=None, a0=0, a1=360):
            d.arc([cx - r, cy - r, cx + r, cy + r], a0, a1, fill=color or c, width=width or w)

        def dot(x, y, r):
            d.ellipse([x - r, y - r, x + r, y + r], fill=c)

        def dia(cx, cy, rx, ry):
            d.polygon([(cx, cy - ry), (cx + rx, cy), (cx, cy + ry), (cx - rx, cy)], fill=c)

        # ---------------- vector ----------------
        if name == "impact":
            d.polygon([(32, 17), (47, 32), (32, 47), (17, 32)], outline=c, width=w)
            for a in range(0, 360, 45):
                r0, r1 = 24, 31
                x0, y0 = 32 + r0 * math.cos(math.radians(a)), 32 + r0 * math.sin(math.radians(a))
                x1, y1 = 32 + r1 * math.cos(math.radians(a)), 32 + r1 * math.sin(math.radians(a))
                ln([(x0, y0), (x1, y1)], max(2, w - 2))
            dot(32, 32, 5)
        elif name == "repel":
            for r in (12, 22, 32):
                d.arc([22 - r, 32 - r, 22 + r, 32 + r], -52, 52, fill=c, width=w)
            d.ellipse([8, 25, 22, 39], fill=c)
            ln([(46, 20), (44, 32), (46, 44)], max(2, w - 2))
        elif name == "charge":
            ln([(8, 24), (24, 24)], max(2, w - 2))
            ln([(5, 32), (24, 32)], w)
            ln([(8, 40), (24, 40)], max(2, w - 2))
            ln([(26, 17), (44, 32), (26, 47)], w + 1)
            ln([(40, 17), (58, 32), (40, 47)], w + 1)
        elif name == "field":
            for r in (9, 18, 27):
                d.ellipse([32 - r, 32 - r, 32 + r, 32 + r], outline=c, width=max(2, w - 2))
            for dx, dy in ((0, -1), (0, 1), (-1, 0), (1, 0)):
                tx, ty = 32 + dx * 22, 32 + dy * 22
                bx, by = 32 + dx * 17, 32 + dy * 17
                px, py = -dy, dx
                d.polygon([(tx, ty), (bx + px * 4, by + py * 4), (bx - px * 4, by - py * 4)], fill=c)
            dot(32, 32, 4)
        elif name == "deflect":
            ln([(8, 48), (25, 31), (39, 43), (55, 20)], w + 1)
            d.polygon([(55, 20), (43, 24), (51, 33)], fill=c)
            d.polygon([(32, 9), (47, 18), (47, 36), (32, 45), (17, 36), (17, 18)], outline=c,
                      width=max(2, w - 2))
            dot(18, 48, 4)
        elif name == "overdrive":
            for a in range(0, 360, 45):
                r0, r1 = (8 if a % 90 else 6), (30 if a % 90 == 0 else 25)
                ln([(32 + r0 * math.cos(math.radians(a)), 32 + r0 * math.sin(math.radians(a))),
                    (32 + r1 * math.cos(math.radians(a)), 32 + r1 * math.sin(math.radians(a)))], w)
            d.ellipse([20, 20, 44, 44], outline=c, width=max(2, w - 2))
            dot(32, 32, 8)
        elif name == "collapse":
            for a in range(0, 360, 90):
                ca, sa = math.cos(math.radians(a + 45)), math.sin(math.radians(a + 45))
                px, py = 32 + ca * 27, 32 + sa * 27
                bx, by = 32 + ca * 14, 32 + sa * 14
                tt = (px + py) / 2
                d.polygon([(px, py), (bx - 6, by + 1), (bx + 1, by - 6)], fill=c)
            ring(32, 32, 9, w)
            dot(32, 32, 4)

        # ---------------- meltdowner ----------------
        elif name == "beam":
            ln([(6, 32), (52, 32)], w + 3)
            ln([(52, 32), (43, 23)], w)
            ln([(52, 32), (43, 41)], w)
            dot(58, 32, 5)
            dot(50, 18, 3)
            dot(49, 47, 3)
        elif name == "scatter":
            for ty in (14, 32, 50):
                ln([(9, 32), (54, ty)], w)
                dot(56, ty, 4)
            dot(9, 32, 5)
        elif name == "mine":
            ln([(5, 32), (34, 32)], w + 2)
            d.rectangle([37, 16, 57, 48], outline=c, width=w)
            ln([(39, 18), (48, 32), (40, 39)], max(2, w - 2))
            ln([(56, 24), (47, 34), (55, 44)], max(2, w - 2))
            dot(58, 53, 3)
        elif name == "aegis":
            pts = [(32 + 24 * math.cos(math.radians(a)), 32 + 24 * math.sin(math.radians(a)))
                   for a in range(30, 391, 60)]
            ln(pts + [pts[0]], w)
            ring(32, 32, 14, w)
            dot(32, 32, 7)
            for a in (30, 150, 270):
                x, y = 32 + 24 * math.cos(math.radians(a)), 32 + 24 * math.sin(math.radians(a))
                dot(x, y, 4)
        elif name == "wave":
            for off in (-10, 0, 10):
                pts = [(x, 32 + off + 5 * math.sin(x / 7.0)) for x in range(6, 55, 3)]
                ln(pts, w if off == 0 else max(2, w - 2))
            d.polygon([(53, 20), (61, 32), (53, 44)], fill=c)
        elif name == "disintegrate":
            ln([(5, 32), (36, 32)], w + 2)
            for x, y, r in ((42, 20, 3), (51, 15, 2), (46, 30, 4), (56, 30, 2),
                            (43, 42, 3), (52, 46, 2), (58, 39, 3), (39, 52, 2)):
                d.polygon([(x, y - r), (x + r, y), (x, y + r), (x - r, y)], fill=c)
        elif name == "burst":
            ring(32, 32, 23, w)
            ring(32, 32, 12, max(2, w - 2))
            for a in range(0, 360, 60):
                r0, r1 = 25, 31
                ln([(32 + r0 * math.cos(math.radians(a)), 32 + r0 * math.sin(math.radians(a))),
                    (32 + r1 * math.cos(math.radians(a)), 32 + r1 * math.sin(math.radians(a)))], w)
            dot(32, 32, 6)

        # ---------------- darkmatter ----------------
        elif name == "edge":
            pts = [(8, 56), (16, 37), (24, 43), (32, 25), (40, 30), (48, 13), (57, 8)]
            ln(pts, w + 2)
            ln([(14, 20), (22, 28)], max(2, w - 2))
            ln([(46, 48), (55, 39)], max(2, w - 2))
            dot(58, 55, 3)
        elif name == "shard":
            d.polygon([(32, 5), (48, 29), (32, 59), (16, 29)], outline=c, width=w)
            ln([(32, 5), (32, 59)], max(2, w - 2))
            ln([(16, 29), (48, 29)], max(2, w - 2))
            dot(32, 29, 4)
            dot(53, 14, 3)
            dot(11, 47, 3)
        elif name == "bloom":
            for a in range(0, 360, 90):
                cx, cy = 32 + 17 * math.cos(math.radians(a)), 32 + 17 * math.sin(math.radians(a))
                d.polygon([(32, 32), (cx + 9 * math.cos(math.radians(a + 45)), cy + 9 * math.sin(math.radians(a + 45))),
                           (32 + 31 * math.cos(math.radians(a)), 32 + 31 * math.sin(math.radians(a))),
                           (cx - 9 * math.cos(math.radians(a + 45)), cy - 9 * math.sin(math.radians(a + 45)))],
                          outline=c, width=max(2, w - 2))
            dot(32, 32, 8)
        elif name == "mend":
            ln([(32, 9), (32, 55)], w + 2)
            ln([(9, 32), (55, 32)], w + 2)
            ring(32, 32, 22, max(2, w - 2))
            for x, y in ((14, 14), (50, 14), (14, 50), (50, 50)):
                dia(x, y, 5, 5)
        elif name == "ray":
            for tx, ty in ((58, 8), (60, 25), (59, 42), (52, 57), (34, 60)):
                ln([(13, 18), (tx, ty)], w if tx in (8, 60) else max(2, w - 2))
                dot(tx, ty, 4)
            dot(13, 18, 7)
        elif name == "six_wings":
            for a in (205, 155, 125, 55, 25, -25):
                rad = math.radians(a)
                ex, ey = 32 + 30 * math.cos(rad), 32 + 30 * math.sin(rad)
                mx, my = 32 + 16 * math.cos(rad - 0.35), 32 + 16 * math.sin(rad - 0.35) - 5
                ln([(32, 40), (mx, my), (ex, ey)], w)
                ln([(mx, my), (32 + 24 * math.cos(rad), 32 + 24 * math.sin(rad) + 8)], max(2, w - 2))
            d.polygon([(32, 22), (40, 36), (32, 52), (24, 36)], fill=c)
        elif name == "domain":
            ring(32, 32, 25, w)
            ring(32, 32, 15, max(2, w - 2))
            for a in range(0, 360, 60):
                px, py = 32 + 20 * math.cos(math.radians(a)), 32 + 20 * math.sin(math.radians(a))
                bx, by = 32 + 11 * math.cos(math.radians(a)), 32 + 11 * math.sin(math.radians(a))
                qx, qy = -math.sin(math.radians(a)), math.cos(math.radians(a))
                d.polygon([(px, py), (bx + qx * 4, by + qy * 4), (bx - qx * 4, by - qy * 4)], fill=c)
            dot(32, 32, 5)

        # ---------------- mentalout ----------------
        elif name == "probe":
            d.arc([8, 12, 56, 52], 200, 340, fill=c, width=w)
            d.arc([8, 12, 56, 52], 20, 160, fill=c, width=w)
            d.polygon([(32, 20), (44, 32), (32, 44), (20, 32)], outline=c, width=max(2, w - 2))
            dot(32, 32, 5)
            ln([(4, 32), (18, 32)], max(2, w - 2))
            ln([(46, 32), (60, 32)], max(2, w - 2))
        elif name == "dread":
            for r, y in ((24, 26), (17, 34), (10, 42)):
                d.arc([32 - r, y - r, 32 + r, y + r], 20, 160, fill=c, width=w)
            d.polygon([(32, 42), (40, 51), (32, 60), (24, 51)], fill=c)
            dot(32, 22, 4)
        elif name == "stupor":
            for r in (6, 12, 18, 24):
                d.arc([32 - r, 32 - r, 32 + r, 32 + r], -30 + r * 6, 210 + r * 6,
                      fill=c, width=w if r in (12, 18) else max(2, w - 2))
            dot(32, 32, 6)
            dot(54, 10, 4)
        elif name == "vertigo":
            ring(30, 34, 21, w)
            ring(38, 28, 13, max(2, w - 2))
            ring(30, 34, 6, max(2, w - 2))
            for x, y in ((52, 14), (9, 20), (48, 50)):
                dia(x, y, 5, 5)
        elif name == "puppet":
            for x in (17, 32, 47):
                ln([(x, 5), (x, 25)], max(2, w - 2))
            ln([(10, 13), (54, 13)], w)
            ln([(17, 13), (15, 44)], w)
            ln([(32, 13), (32, 50)], w)
            ln([(47, 13), (49, 44)], w)
            dia(15, 48, 6, 6)
            dia(32, 54, 6, 6)
            dia(49, 48, 6, 6)
            dot(32, 36, 5)
        elif name == "shatter":
            ring(32, 32, 24, w)
            ln([(32, 8), (27, 23), (36, 32), (24, 41), (30, 56)], w)
            ln([(36, 32), (54, 26)], max(2, w - 2))
            ln([(24, 41), (10, 47)], max(2, w - 2))
            dia(54, 48, 5, 5)
            dia(8, 18, 5, 5)
            dia(52, 10, 4, 4)
        elif name == "requiem":
            for r in (24, 17, 10):
                d.arc([32 - r, 30 - r, 32 + r, 30 + r], 200, 340, fill=c, width=w)
            ln([(8, 48), (56, 48)], w)
            d.polygon([(32, 20), (42, 32), (32, 44), (22, 32)], fill=c)
            for x in (10, 32, 54):
                ln([(x, 38), (x, 57)], max(2, w - 2))
            dot(32, 32, 4)

    return fn


def make_icon(name, col, hi):
    img = base()
    fn = _painter(name)
    gl = glow_layer(fn, col)
    img = Image.alpha_composite(img, gl)
    img = Image.alpha_composite(img, gl.filter(ImageFilter.GaussianBlur(1)))
    d = ImageDraw.Draw(img)
    fn(d, col + (255,), 5, False)
    fn(d, hi + (210,), 2, False)
    d.rounded_rectangle([1, 1, S - 2, S - 2], radius=9, outline=(47, 67, 88, 255), width=2)
    return img.resize((16, 16), Image.LANCZOS)


def generate_icons(abilities):
    os.makedirs(OUT, exist_ok=True)
    os.makedirs(BUILD, exist_ok=True)
    count = 0
    all_names = []
    for a in abilities:
        col, hi = a["palette"]
        for sk in a["skills"]:
            img = make_icon(sk["icon"], col, hi)
            img.save(os.path.join(OUT, sk["id"] + ".png"))
            all_names.append(sk["id"])
            count += 1
    # 验收拼图：4 行 × 7 列（每行一个本源）
    cell = 72
    sheet = Image.new("RGBA", (7 * cell + 12, 4 * cell + 12), (20, 30, 42, 255))
    for i, n in enumerate(all_names):
        im = Image.open(os.path.join(OUT, n + ".png")).resize((64, 64), Image.NEAREST)
        sheet.alpha_composite(im, (8 + (i % 7) * cell, 8 + (i // 7) * cell))
    sheet.save(os.path.join(BUILD, "skill-icons-v3-sheet.png"))
    return count


if __name__ == "__main__":
    # 仅生成拼图需要的能力表；直接运行请先执行 ability_pack_v3.py
    print("run ability_pack_v3.py (it calls generate_icons)")
