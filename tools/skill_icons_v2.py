# -*- coding: utf-8 -*-
"""给 12 个 W3.1 远程技能补全 16×16 技能图标（与已有图标同：深色玻璃底 + 发光符号）。

另外生成 build/skill-icons-v2-sheet.png 供验收。
"""
import math
import os

from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "dushiyineng", "textures", "gui", "skill")
BUILD = os.path.join(ROOT, "build")

S = 64  # 先在 64×64 画，再降到 16×16

# name -> (primary colour, secondary colour, painter)
ICONS = {
    "arc_ray": ((110, 205, 255), (225, 248, 255), "arc_ray"),
    "wind_pierce": ((100, 230, 180), (225, 255, 242), "wind_pierce"),
    "spatial_line": ((130, 180, 255), (235, 245, 255), "spatial_line"),
    "sonic_ray": ((255, 135, 220), (255, 235, 250), "sonic_ray"),
    "shadow_lash": ((185, 125, 255), (245, 225, 255), "shadow_lash"),
    "gravity_lance": ((175, 135, 255), (245, 235, 255), "gravity_lance"),
    "space_lance": ((115, 215, 255), (240, 250, 255), "space_lance"),
    "umbra_bolt": ((160, 95, 245), (230, 210, 255), "umbra_bolt"),
    "brute_sweep": ((255, 155, 88), (255, 238, 215), "brute_sweep"),
    "sonic_sweep": ((255, 125, 205), (255, 230, 245), "sonic_sweep"),
    "gale_sweep": ((90, 225, 175), (225, 255, 240), "gale_sweep"),
    "gravity_drop": ((170, 125, 255), (240, 230, 255), "gravity_drop"),
}


def base():
    img = Image.new("RGBA", (S, S), (10, 18, 29, 255))
    d = ImageDraw.Draw(img)
    # 顶部微亮渐变 + 底部暗
    for y in range(S):
        t = y / (S - 1)
        c = (int(16 - 8 * t), int(28 - 12 * t), int(42 - 16 * t), 255)
        d.line([(0, y), (S, y)], fill=c)
    # 玻璃边
    d.rounded_rectangle([1, 1, S - 2, S - 2], radius=9, outline=(47, 67, 88, 255), width=2)
    d.line([(8, 3), (S - 9, 3)], fill=(80, 112, 140, 190), width=1)
    return img


def glow_layer(draw_fn, col):
    """在透明层画一次 -> 高斯模糊 -> 当发光。"""
    layer = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    draw_fn(d, col + (255,), 7, True)
    blur = layer.filter(ImageFilter.GaussianBlur(5))
    return blur


def painter(name, col, hi):
    """返回在 64 画布上的绘制函数：draw_fn(d, colour, width, glow)。"""
    def line(d, pts, colour, width, glow):
        d.line(pts, fill=colour, width=width, joint="curve")

    def arc(d, box, a0, a1, colour, width):
        d.arc(box, a0, a1, fill=colour, width=width)

    def fn(d, c, w, glow):
        if name == "arc_ray":
            pts = [(7, 38), (17, 31), (22, 40), (30, 26), (36, 37), (45, 25), (56, 31)]
            line(d, pts, c, w, glow)
            line(d, [(56, 31), (47, 24)], c, w, glow)
            line(d, [(56, 31), (48, 39)], c, w, glow)
            d.ellipse([9, 20, 15, 26], fill=c)
            d.ellipse([44, 44, 50, 50], fill=c)
        elif name == "wind_pierce":
            for yp in (20, 32, 44):
                line(d, [(7, yp), (34, yp + 2), (48, 32)], c, w - 1, glow)
            line(d, [(48, 32), (38, 22)], c, w - 1, glow)
            line(d, [(48, 32), (37, 44)], c, w - 1, glow)
            d.ellipse([53, 28, 59, 34], fill=c)
        elif name == "spatial_line":
            line(d, [(10, 54), (54, 10)], c, w + 1, glow)
            line(d, [(20, 54), (54, 20)], c, w - 2, glow)
            d.polygon([(54, 10), (44, 12), (52, 20)], fill=c)
            d.polygon([(10, 54), (20, 52), (12, 44)], fill=c)
            d.ellipse([29, 29, 35, 35], fill=(255, 255, 255, 255))
        elif name == "sonic_ray":
            for r in (12, 21, 30):
                arc(d, [20 - r, 32 - r, 20 + r, 32 + r], -52, 52, c, w)
            d.ellipse([10, 28, 18, 36], fill=c)
            line(d, [(50, 28), (58, 32), (50, 36)], c, w - 1, glow)
        elif name == "shadow_lash":
            pts = [(58, 10), (44, 14), (28, 20), (16, 32), (20, 44), (34, 52), (50, 50)]
            line(d, pts, c, w + 1, glow)
            line(d, [(50, 50), (57, 58)], c, w, glow)
            line(d, [(50, 50), (58, 45)], c, w, glow)
            d.ellipse([12, 44, 18, 50], fill=c)
        elif name == "gravity_lance":
            line(d, [(32, 6), (32, 54)], c, w + 1, glow)
            line(d, [(32, 54), (22, 42)], c, w + 1, glow)
            line(d, [(32, 54), (42, 42)], c, w + 1, glow)
            arc(d, [17, 20, 47, 46], 200, 340, c, w - 2)
            d.ellipse([28, 4, 36, 12], fill=c)
        elif name == "space_lance":
            line(d, [(6, 32), (58, 32)], c, w, glow)
            d.polygon([(32, 16), (46, 32), (32, 48), (18, 32)], outline=c, width=w)
            d.ellipse([27, 27, 37, 37], fill=c)
            line(d, [(58, 32), (49, 25)], c, w - 1, glow)
            line(d, [(58, 32), (49, 39)], c, w - 1, glow)
        elif name == "umbra_bolt":
            d.ellipse([16, 18, 36, 38], fill=c)
            d.ellipse([22, 24, 30, 32], fill=(18, 24, 38, 255))
            line(d, [(36, 30), (48, 38), (58, 48)], c, w, glow)
            d.ellipse([52, 42, 60, 50], fill=c)
            d.ellipse([44, 18, 50, 24], fill=c)
        elif name == "brute_sweep":
            arc(d, [6, 10, 58, 60], 195, 350, c, w + 3)
            arc(d, [16, 20, 48, 50], 200, 340, c, w - 1)
            d.polygon([(54, 20), (48, 32), (58, 34)], fill=c)
            d.ellipse([10, 38, 16, 44], fill=c)
        elif name == "sonic_sweep":
            arc(d, [17, 12, 47, 52], -55, 55, c, w + 1)
            arc(d, [17, 12, 47, 52], 125, 235, c, w + 1)
            arc(d, [8, 2, 56, 62], -40, 40, c, w - 2)
            arc(d, [8, 2, 56, 62], 140, 220, c, w - 2)
            d.ellipse([29, 29, 35, 35], fill=c)
        elif name == "gale_sweep":
            for dx, dy in ((0, 0), (8, 8)):
                pts = [(8 + dx, 42 - dy), (20 + dx, 18 - dy), (42 + dx, 12 - dy), (56, 24),
                       (48 + dx, 40 - dy), (28 + dx, 48 + dy // 2)]
                line(d, pts, c, w, glow)
            d.ellipse([22, 30, 28, 36], fill=c)
            d.ellipse([44, 48, 50, 54], fill=c)
        elif name == "gravity_drop":
            line(d, [(32, 5), (32, 38)], c, w + 2, glow)
            line(d, [(32, 44), (20, 30)], c, w + 2, glow)
            line(d, [(32, 44), (44, 30)], c, w + 2, glow)
            arc(d, [10, 44, 54, 60], 0, 180, c, w - 1)
            line(d, [(12, 52), (20, 58)], c, w - 2, glow)
            line(d, [(52, 52), (44, 58)], c, w - 2, glow)

    return fn


def make(name, col, hi):
    img = base()
    fn = painter(ICONS[name][2], col, hi)
    # 外发光
    gl = glow_layer(fn, col)
    img = Image.alpha_composite(img, gl)
    img = Image.alpha_composite(img, gl.filter(ImageFilter.GaussianBlur(1)))
    # 实线
    d = ImageDraw.Draw(img)
    fn(d, col + (255,), 5, False)
    # 高光细线
    fn(d, hi + (210,), 2, False)
    # 边框盖住溢出的光
    d.rounded_rectangle([1, 1, S - 2, S - 2], radius=9, outline=(47, 67, 88, 255), width=2)
    return img.resize((16, 16), Image.LANCZOS)


def main():
    os.makedirs(OUT, exist_ok=True)
    os.makedirs(BUILD, exist_ok=True)
    for name, (col, hi, _) in ICONS.items():
        img = make(name, col, hi)
        img.save(os.path.join(OUT, name + ".png"))
    # 验收：2×6 放大图
    names = list(ICONS)
    sheet = Image.new("RGBA", (6 * 72 + 10, 2 * 72 + 10), (20, 30, 42, 255))
    for i, n in enumerate(names):
        im = Image.open(os.path.join(OUT, n + ".png")).resize((64, 64), Image.NEAREST)
        sheet.alpha_composite(im, (10 + (i % 6) * 72, 10 + (i // 6) * 72))
    sheet.save(os.path.join(BUILD, "skill-icons-v2-sheet.png"))
    print("saved", len(names), "icons ->", OUT)


if __name__ == "__main__":
    main()
