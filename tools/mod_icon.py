# -*- coding: utf-8 -*-
"""都市异能：新生 模组图标（都市夜景版）。

构图：夜幕下的湾岸都心 —— 巨日/全息环从三座主塔背后升起，一束觉醒光柱贯穿天际，
霓虹窗格、广告牌、高架光轨与屋顶上的异能者剪影共同构成「都市异能」；底部是
「都市异能 / 新生」字标。延续游戏 UI 的深海军蓝 + 青 / 品红 / 金全息语言。

输出：
  src/main/resources/assets/dushiyineng/icon.png  512×512
  design/mod-icon-1024.png                        1024 母版
  design/mod-icon-preview.png                     深浅底 + 多尺寸预览
  design/mod-icon-urban-512.png                   商店用 512（同 icon）
"""
import math
import os
import random
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT_ICON = os.path.join(ROOT, "src", "main", "resources", "assets", "dushiyineng", "icon.png")
DESIGN = os.path.join(ROOT, "design")
W = 1024
CX = 512
SUN_CX, SUN_CY, SUN_R = 512, 452, 252

INK0 = (4, 8, 16)
INK1 = (7, 18, 34)
WHITE = (242, 250, 255)
CYAN = (82, 230, 255)
CYAN_DEEP = (32, 132, 200)
ROSE = (255, 77, 122)
ROSE_LIGHT = (255, 145, 173)
VIOLET = (169, 139, 255)
GOLD = (255, 200, 87)
GOLD_LIGHT = (255, 236, 180)

FONT_ZH = r"C:\Windows\Fonts\msyhbd.ttc"
FONT_EN = r"C:\Windows\Fonts\segoeuib.ttf"
FONT_TECH = r"C:\Windows\Fonts\bahnschrift.ttf"


def font(path, size, index=0):
    return ImageFont.truetype(path, size, index=index)


def rgba(c, a=255):
    return (c[0], c[1], c[2], a)


def alpha_layer(layer, factor):
    if factor >= 0.999:
        return layer
    out = layer.copy()
    out.putalpha(layer.getchannel("A").point(lambda v: int(v * factor)))
    return out


def add_glow(img, layer, blur=18, gain=1.0, passes=2):
    for i in range(passes):
        gl = layer.filter(ImageFilter.GaussianBlur(blur * (i + 1)))
        img = Image.alpha_composite(img, alpha_layer(gl, min(1.0, gain / (i + 1.7))))
    return img


def add(img, layer, glow=None, glow_gain=1.0):
    if glow:
        img = add_glow(img, layer, blur=glow, gain=glow_gain)
    return Image.alpha_composite(img, layer)


def grad_vertical(size, stops):
    w, h = size
    arr = np.zeros((h, w, 3), np.float32)
    ys = [s[0] for s in stops]
    for i in range(3):
        vals = [s[1][i] for s in stops]
        arr[:, :, i] = np.interp(np.arange(h, dtype=np.float32), ys, vals)[:, None]
    return Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGB")


def fill_poly_gradient(img, poly, c0, c1, horizontal=True, alpha=255):
    mask = Image.new("L", (W, W), 0)
    ImageDraw.Draw(mask).polygon(poly, fill=255)
    xs = [p[0] for p in poly]
    ys = [p[1] for p in poly]
    x0, x1, y0, y1 = min(xs), max(xs), min(ys), max(ys)
    if horizontal:
        t = np.clip((np.arange(W, dtype=np.float32) - x0) / max(1.0, (x1 - x0)), 0, 1)
        arr = np.zeros((W, W, 3), np.float32)
        for i in range(3):
            arr[:, :, i] = c0[i] + (c1[i] - c0[i]) * t[None, :]
    else:
        t = np.clip((np.arange(W, dtype=np.float32) - y0) / max(1.0, (y1 - y0)), 0, 1)
        arr = np.zeros((W, W, 3), np.float32)
        for i in range(3):
            arr[:, :, i] = c0[i] + (c1[i] - c0[i]) * t[:, None]
    grad = Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGB").convert("RGBA")
    grad.putalpha(alpha)
    img.alpha_composite(Image.composite(grad, Image.new("RGBA", (W, W), (0, 0, 0, 0)), mask))


def text_mask(text, fnt, spacing=0, pos=(512, 900)):
    m = Image.new("L", (W, W), 0)
    d = ImageDraw.Draw(m)
    if spacing == 0:
        d.text(pos, text, font=fnt, fill=255, anchor="mm")
        return m
    widths = [d.textlength(ch, font=fnt) for ch in text]
    total = sum(widths) + spacing * max(0, len(text) - 1)
    bb = d.textbbox((0, 0), text, font=fnt)
    top, bottom = bb[1], bb[3]
    x = pos[0] - total / 2
    y = pos[1] - (top + bottom) / 2
    for ch, w in zip(text, widths):
        d.text((x, y), ch, font=fnt, fill=255, anchor="la")
        x += w + spacing
    return m


def draw_text_layer(mask, color, offset=(0, 0), alpha=255):
    layer = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    shifted = Image.new("L", (W, W), 0)
    shifted.paste(mask, offset)
    col = Image.new("RGBA", (W, W), rgba(color, 255))
    layer.paste(col, mask=shifted)
    if alpha < 255:
        layer = alpha_layer(layer, alpha / 255.0)
    return layer


def paste_mask_gradient(img, mask, c0, c1, horizontal=False, alpha=255):
    if horizontal:
        grad = np.zeros((W, W, 3), np.float32)
        t = np.linspace(0, 1, W, dtype=np.float32)
        for i in range(3):
            grad[:, :, i] = c0[i] + (c1[i] - c0[i]) * t[None, :]
    else:
        grad = np.zeros((W, W, 3), np.float32)
        t = np.linspace(0, 1, W, dtype=np.float32)
        for i in range(3):
            grad[:, :, i] = c0[i] + (c1[i] - c0[i]) * t[:, None]
    g = Image.fromarray(np.clip(grad, 0, 255).astype(np.uint8), "RGB").convert("RGBA")
    g.putalpha(alpha)
    layer = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    layer.paste(g, mask=mask)
    return Image.alpha_composite(img, layer)


# ---------------------------------------------------------------------------
# skyline helpers
# ---------------------------------------------------------------------------
def windows(d, x, y, w, h, rng, palette, density=0.45, cell=(12, 15), size=(5, 7), alpha=(130, 235)):
    """fill a building face with lit windows."""
    cols = max(1, int((w - 10) / cell[0]))
    rows = max(1, int((h - 18) / cell[1]))
    ox = x + (w - cols * cell[0]) // 2 + 2
    for rr in range(rows):
        for cc in range(cols):
            if rng.random() > density:
                continue
            wx = ox + cc * cell[0]
            wy = y + 14 + rr * cell[1]
            if wy + size[1] > y + h - 6:
                continue
            col = rng.choices(palette, weights=[p[1] for p in palette], k=1)[0][0]
            d.rectangle([wx, wy, wx + size[0], wy + size[1]], fill=rgba(col, rng.randrange(*alpha)))


def tower(d, x, w, top, bottom, rng, tone="mid", edge=None, density=0.45, cap=True, spires=0):
    """draw a generic tower silhouette + windows."""
    palettes = {
        "mid": [((110, 225, 250), 5), ((255, 200, 110), 2), ((255, 120, 150), 1), ((160, 150, 255), 1)],
        "warm": [((255, 200, 110), 5), ((255, 145, 120), 2), ((110, 225, 250), 1)],
        "cool": [((110, 225, 250), 6), ((160, 240, 255), 2), ((255, 200, 110), 1)],
        "rose": [((255, 120, 150), 4), ((255, 190, 210), 2), ((110, 225, 250), 1), ((255, 210, 120), 1)],
    }
    body = {"mid": (8, 20, 35), "warm": (10, 19, 30), "cool": (7, 18, 33), "rose": (12, 17, 32)}.get(tone, (8, 20, 35))
    d.rectangle([x, top, x + w, bottom], fill=rgba(body, 255))
    # side shading + top / rim
    d.rectangle([x, top, x + max(2, w // 9), bottom], fill=rgba((3, 8, 16), 120))
    d.rectangle([x + w - max(2, w // 12), top, x + w, bottom], fill=rgba((22, 44, 66), 120))
    d.line([(x, top), (x + w, top)], fill=(44, 86, 112, 215), width=3)
    if edge:
        d.line([(x + 2, top + 12), (x + 2, bottom)], fill=rgba(edge, 210), width=3)
    if cap:
        cw = max(12, int(w * 0.42))
        ch = rng.randrange(10, 26)
        d.rectangle([x + (w - cw) // 2, top - ch, x + (w + cw) // 2, top], fill=rgba(body, 255))
        d.line([(x + (w - cw) // 2, top - ch), (x + (w + cw) // 2, top - ch)], fill=(48, 94, 120, 200), width=2)
        if rng.random() < 0.55:
            ax = x + w // 2
            ah = rng.randrange(18, 60)
            d.line([(ax, top - ch), (ax, top - ch - ah)], fill=(80, 130, 160, 235), width=3)
            d.ellipse([ax - 4, top - ch - ah - 4, ax + 4, top - ch - ah + 4], fill=(255, 100, 126, 245))
    # main windows
    wh = max(20, bottom - top - 20)
    windows(d, x + 4, top + 8, w - 8, wh, rng, palettes.get(tone, palettes["mid"]), density=density)
    # horizontal floor lines (faint)
    for fy in range(top + 16, min(bottom, 816), 30):
        d.line([(x + 3, fy), (x + w - 3, fy)], fill=(30, 58, 82, 70), width=1)
    return body


# ---------------------------------------------------------------------------
def build():
    rng = random.Random(20261218)
    yy, xx = np.mgrid[0:W, 0:W].astype(np.float32)

    # ---------------- sky: dusk-to-midnight gradient + glow --------------------
    sky = np.zeros((W, W, 3), np.float32)
    stops = [(0, (4, 8, 17)), (170, (6, 14, 28)), (360, (10, 22, 44)),
             (520, (20, 26, 54)), (620, (44, 28, 64)), (700, (62, 31, 66)),
             (790, (14, 20, 34)), (1024, (4, 8, 16))]
    for i in range(3):
        sky[:, :, i] = np.interp(yy[:, 0], [s[0] for s in stops], [s[1][i] for s in stops])[:, None]

    # sun aura
    d = np.sqrt((xx - SUN_CX) ** 2 + (yy - SUN_CY) ** 2)
    aura = np.clip(1.0 - d / 500.0, 0, 1) ** 2.0
    sky[:, :, 0] += 48 * aura
    sky[:, :, 1] += 25 * aura
    sky[:, :, 2] += 20 * aura
    # left cyan haze, right rose haze
    dl = np.sqrt((xx - 190) ** 2 + (yy - 470) ** 2)
    cl = np.clip(1.0 - dl / 430.0, 0, 1) ** 2.2
    sky[:, :, 1] += 22 * cl
    sky[:, :, 2] += 30 * cl
    dr = np.sqrt((xx - 830) ** 2 + (yy - 500) ** 2)
    cr = np.clip(1.0 - dr / 420.0, 0, 1) ** 2.3
    sky[:, :, 0] += 30 * cr
    sky[:, :, 2] += 20 * cr
    # stars
    stars = np.zeros((W, W), np.float32)
    for _ in range(230):
        sx, sy = rng.randrange(40, W - 40), rng.randrange(34, 560)
        if math.hypot(sx - SUN_CX, sy - SUN_CY) < SUN_R + 40:
            continue
        r = rng.choice([1, 1, 1, 2, 2, 3])
        a = rng.uniform(0.15, 0.6)
        stars[max(0, sy - r):sy + r + 1, max(0, sx - r):sx + r + 1] = np.maximum(
            stars[max(0, sy - r):sy + r + 1, max(0, sx - r):sx + r + 1], a)
    for i in range(3):
        sky[:, :, i] += stars * (155 if i == 2 else 135)
    # dotted holo grid in sky corners
    for gy in range(40, W, 36):
        for gx in range(40, W, 36):
            if math.hypot(gx - 512, gy - 452) < 380:
                continue
            if gy > 600:
                continue
            stars[gy:gy + 2, gx:gx + 2] = 0.2
    for i in range(3):
        sky[:, :, i] += stars * 26
    # scanlines + vignette + grain
    sky[::4, :, :] *= 0.955
    vd = np.sqrt(((xx - 512) / 640) ** 2 + ((yy - 512) / 640) ** 2)
    sky *= np.clip(1.10 - vd * 0.40, 0.36, 1.0)[:, :, None]
    sky += np.random.default_rng(11).normal(0, 1.5, (W, W, 1)).astype(np.float32)
    sky = np.clip(sky, 0, 255).astype(np.uint8)
    img = Image.fromarray(sky, "RGB").convert("RGBA")

    # ---------------- rising sun / holo portal --------------------------------
    dx = xx - SUN_CX
    dy = yy - SUN_CY
    rr = np.sqrt(dx * dx + dy * dy)
    t = np.clip(rr / SUN_R, 0, 1)
    # radial colour table: gold core -> coral -> rose -> violet rim
    c0 = np.array((255, 246, 205), np.float32)
    c1 = np.array((255, 190, 120), np.float32)
    c2 = np.array((255, 106, 130), np.float32)
    c3 = np.array((128, 82, 180), np.float32)
    sun = np.zeros((W, W, 3), np.float32)
    t1 = np.clip(t / 0.48, 0, 1)[:, :, None]
    t2 = np.clip((t - 0.48) / 0.32, 0, 1)[:, :, None]
    t3 = np.clip((t - 0.80) / 0.20, 0, 1)[:, :, None]
    sun = c0 * (1 - t1) + c1 * t1
    sun = sun * (1 - t2) + c2 * t2
    sun = sun * (1 - t3) + c3 * t3
    # retro sun stripes in lower part
    stripe = ((yy - (SUN_CY - 40)) // 26) % 2 == 0
    band = (yy > SUN_CY - 40) & stripe
    sun[band] *= 0.72
    sa = (t < 1.0).astype(np.float32)
    # soft anti-aliased rim
    sa = np.clip((1.0 - t) * SUN_R, 0, 1) * sa
    sun_rgba = np.dstack([np.clip(sun, 0, 255).astype(np.uint8), (sa * 255).astype(np.uint8)])
    sun_layer = Image.fromarray(sun_rgba, "RGBA")
    img = add(img, sun_layer, glow=46, glow_gain=0.95)

    # portal rings + 13 ticks around the sun
    ring = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    rd = ImageDraw.Draw(ring)
    for R, width, gap, a0 in ((300, 6, 9, 6), (336, 3, 4, 0), (372, 2, 2, 0)):
        seg = 8 if R == 300 else 24
        step = 360.0 / seg
        for k in range(seg):
            aa0 = k * step + gap
            aa1 = (k + 1) * step - gap
            mid = math.radians((aa0 + aa1) / 2 - 90)
            bx = SUN_CX + R * math.cos(mid)
            tt = max(0.0, min(1.0, (bx - 180) / (840 - 180)))
            col = (int(CYAN[0] + (ROSE[0] - CYAN[0]) * tt), int(CYAN[1] + (ROSE[1] - CYAN[1]) * tt),
                   int(CYAN[2] + (ROSE[2] - CYAN[2]) * tt))
            if R == 372:
                col = (170, 220, 245)
            rd.arc([SUN_CX - R, SUN_CY - R, SUN_CX + R, SUN_CY + R], aa0, aa1,
                   fill=rgba(col, 200 if R == 300 else 130), width=width)
    for i in range(13):
        ang = math.radians(-90 + i * 360 / 13)
        r0, r1 = 388, (430 if i % 3 == 0 else 410)
        x0, y0 = SUN_CX + r0 * math.cos(ang), SUN_CY + r0 * math.sin(ang)
        x1, y1 = SUN_CX + r1 * math.cos(ang), SUN_CY + r1 * math.sin(ang)
        tt = max(0.0, min(1.0, (x1 - 180) / 660))
        col = (int(CYAN[0] + (ROSE[0] - CYAN[0]) * tt), int(CYAN[1] + (ROSE[1] - CYAN[1]) * tt),
               int(CYAN[2] + (ROSE[2] - CYAN[2]) * tt))
        rd.line([(x0, y0), (x1, y1)], fill=rgba(col, 220), width=4 if i % 3 == 0 else 3)
        if i % 3 == 0:
            rd.ellipse([x1 - 5, y1 - 5, x1 + 5, y1 + 5], fill=(242, 250, 255, 240))
    img = add(img, ring, glow=12, glow_gain=0.55)

    # ---------------- rising beam from the central spire ----------------------
    beam = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    bd = ImageDraw.Draw(beam)
    for y in range(120, 470):
        f = (y - 120) / 350.0
        half = 2 + 16 * f ** 1.6
        a = int(40 + 150 * f)
        bd.line([(512 - half, y), (512 + half, y)], fill=(180, 244, 255, a))
        if f > 0.5:
            bd.line([(512 - half + 2, y), (512 + half - 2, y)], fill=(255, 255, 255, int(a * 0.55)))
    img = add(img, beam, glow=28, glow_gain=1.0)

    # floating shards in the sky
    shard = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    shd = ImageDraw.Draw(shard)
    for (sx, sy, r, col) in [(170, 190, 13, CYAN), (250, 115, 8, CYAN), (744, 135, 11, ROSE_LIGHT),
                              (824, 232, 14, ROSE_LIGHT), (880, 360, 8, VIOLET), (124, 355, 9, VIOLET),
                              (322, 150, 6, GOLD), (676, 190, 7, GOLD)]:
        shd.polygon([(sx, sy - r * 1.7), (sx + r, sy), (sx, sy + r * 1.7), (sx - r, sy)], fill=rgba(col, 190))
        shd.line([(sx, sy - r * 1.7), (sx + r, sy), (sx, sy + r * 1.7)], fill=(244, 252, 255, 220), width=2)
    img = add(img, shard, glow=10, glow_gain=0.65)

    # =======================================================================
    # SKYLINE — far / mid / landmark / front
    # =======================================================================
    floor = 846

    # --- far layer ---------------------------------------------------------
    far = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    fd = ImageDraw.Draw(far)
    for (bx, bw, top) in [(56, 74, 640), (142, 60, 606), (222, 84, 590), (318, 60, 600),
                           (392, 72, 628), (560, 80, 610), (640, 78, 590), (730, 62, 602),
                           (806, 78, 630), (880, 84, 598), (952, 60, 636)]:
        fd.rectangle([bx, top, bx + bw, floor], fill=(10, 25, 43, 230))
        # dim windows
        for _ in range(8):
            wx = bx + rng.randrange(4, max(5, bw - 6))
            wy = top + rng.randrange(10, 90)
            fd.rectangle([wx, wy, wx + 4, wy + 5],
                         fill=rgba(rng.choice([(110, 200, 230), (230, 186, 110)]), rng.randrange(50, 110)))
        if rng.random() < 0.5:
            fd.line([(bx + bw // 2, top), (bx + bw // 2, top - rng.randrange(16, 44))],
                    fill=(70, 110, 140, 190), width=2)
    img = add(img, far, glow=8, glow_gain=0.25)

    # --- mid layer ---------------------------------------------------------
    mid = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    md = ImageDraw.Draw(mid)
    mid_towers = [
        (28, 66, 592, "cool"), (92, 56, 552, "mid"), (150, 44, 612, "warm"),
        (246, 42, 560, "cool"), (366, 54, 522, "mid"), (424, 46, 574, "warm"),
        (572, 50, 536, "rose"), (620, 40, 592, "cool"), (742, 56, 542, "cool"),
        (804, 44, 590, "rose"), (856, 56, 512, "mid"), (922, 58, 572, "warm"),
    ]
    for (bx, bw, top, tone) in mid_towers:
        tower(md, bx, bw, top, floor, rng, tone=tone, edge=None, density=0.40)
    img = add(img, mid, glow=7, glow_gain=0.25)

    # --- landmark towers ---------------------------------------------------
    main_layer = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    md = ImageDraw.Draw(main_layer)

    # left: Helios-like stepped gold tower
    tower(md, 296, 70, 388, floor, rng, tone="warm", edge=CYAN, density=0.5)
    md.rectangle([310, 340, 352, 390], fill=(10, 20, 32, 255))
    md.rectangle([318, 310, 344, 342], fill=(11, 22, 35, 255))
    md.line([(331, 310), (331, 248)], fill=(255, 212, 130, 255), width=4)
    md.ellipse([326, 241, 336, 251], fill=(255, 120, 140, 255))
    md.rectangle([302, 360, 304, 500], fill=rgba(GOLD, 235))
    md.rectangle([354, 388, 364, 398], fill=rgba(GOLD, 230))
    # decorative rings
    md.arc([296 - 6, 392, 366 + 6, 420], 0, 180, fill=rgba(GOLD_LIGHT, 220), width=3)

    # right: Terra-like stepped rose/violet tower
    tower(md, 660, 72, 404, floor, rng, tone="rose", edge=ROSE_LIGHT, density=0.5)
    md.rectangle([648, 424, 746, 458], fill=(12, 17, 32, 255))
    md.rectangle([672, 366, 720, 406], fill=(12, 18, 34, 255))
    md.rectangle([684, 336, 708, 368], fill=(12, 18, 34, 255))
    md.line([(696, 336), (696, 286)], fill=(255, 130, 160, 255), width=4)
    md.ellipse([691, 280, 701, 290], fill=(255, 210, 130, 255))
    md.rectangle([662, 410, 664, 540], fill=rgba(ROSE_LIGHT, 230))
    md.line([(648, 426), (746, 426)], fill=(255, 148, 176, 230), width=4)
    # greenery terraces
    for gy in (470, 510):
        md.rectangle([650, gy, 744, gy + 5], fill=(32, 104, 92, 255))
        md.rectangle([650, gy, 744, gy + 2], fill=(92, 206, 150, 230))

    # centre: Aurora-like twin-ring spire
    # base / shaft / crown / spire
    md.rectangle([448, 690, 576, floor], fill=(7, 17, 31, 255))
    md.rectangle([462, 440, 562, 692], fill=(8, 19, 35, 255))
    md.rectangle([476, 350, 548, 442], fill=(9, 21, 38, 255))
    md.rectangle([488, 306, 536, 352], fill=(10, 23, 40, 255))
    md.polygon([(512, 178), (532, 306), (492, 306)], fill=(12, 26, 44, 255))
    md.line([(512, 110), (512, 182)], fill=(220, 248, 255, 255), width=4)
    md.ellipse([504, 102, 520, 118], fill=(255, 236, 180, 255))
    # trim strips
    md.rectangle([466, 440, 469, 810], fill=rgba(CYAN, 235))
    md.rectangle([556, 440, 559, 810], fill=rgba(ROSE_LIGHT, 230))
    md.rectangle([452, 692, 500, 695], fill=rgba(CYAN, 220))
    md.rectangle([524, 692, 572, 695], fill=rgba(ROSE_LIGHT, 220))
    md.line([(490, 350), (490, 440)], fill=(110, 224, 244, 200), width=3)
    md.line([(534, 350), (534, 440)], fill=(255, 148, 176, 200), width=3)
    # Aurora double ring at crown
    for ry, rx in ((324, 50), (350, 64)):
        md.arc([512 - rx, ry - 10, 512 + rx, ry + 10], 190, 350, fill=rgba(GOLD_LIGHT, 230), width=4)
        md.arc([512 - rx, ry - 10, 512 + rx, ry + 10], 10, 170, fill=rgba(CYAN, 190), width=3)
    # windows on central shaft
    for base_y in (452, 500, 548, 596, 644, 700, 748):
        for cc in range(3):
            wx = 494 + cc * 13
            col = (120, 232, 252) if cc != 1 else (255, 214, 136)
            md.rectangle([wx, base_y, wx + 8, base_y + 15], fill=rgba(col, rng.randrange(150, 240)))
        md.line([(492, base_y + 24), (532, base_y + 24)], fill=(80, 150, 180, 100), width=2)
    # upper crown lights
    for cc in range(3):
        md.rectangle([492 + cc * 14, 370, 498 + cc * 14, 420], fill=rgba((255, 232, 170), 210))
    md.rectangle([488, 318, 536, 321], fill=rgba((255, 220, 150), 240))

    img = add(img, main_layer, glow=10, glow_gain=0.42)

    # --- front darker towers at the sides ----------------------------------
    front = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    fd = ImageDraw.Draw(front)
    tower(fd, -18, 86, 690, floor, rng, tone="cool", density=0.35, cap=False)
    tower(fd, 66, 58, 724, floor, rng, tone="mid", density=0.3, cap=False)
    tower(fd, 906, 72, 674, floor, rng, tone="rose", density=0.38, cap=False)
    tower(fd, 970, 68, 716, floor, rng, tone="cool", density=0.3, cap=False)
    img = add(img, front, glow=6, glow_gain=0.2)

    # ---------------- neon signs / billboards ------------------------------
    signs = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    sd = ImageDraw.Draw(signs)
    f_sign = font(FONT_EN, 26)
    f_sign_small = font(FONT_TECH, 19)
    f_zh = font(FONT_ZH, 30)
    # ESPER billboard on left mid tower
    sd.rectangle([196, 500, 274, 532], fill=(5, 13, 24, 235), outline=rgba(CYAN, 200), width=2)
    sd.text((235, 516), "ESPER", font=f_sign, fill=(160, 244, 255, 245), anchor="mm")
    # 13 billboard on right
    sd.rectangle([782, 486, 850, 528], fill=(5, 13, 24, 235), outline=rgba(ROSE_LIGHT, 200), width=2)
    sd.text((816, 506), "13", font=font(FONT_EN, 32), fill=(255, 200, 190, 250), anchor="mm")
    # vertical neon sign on left tower
    sd.rectangle([306, 480, 338, 580], fill=(6, 14, 27, 235), outline=rgba(GOLD, 160), width=2)
    for i, ch in enumerate("新生"):
        sd.text((322, 504 + i * 42), ch, font=f_zh, fill=(255, 226, 168, 250), anchor="mm")
    # small bar codes / tech tags
    for (x, y) in ((372, 546), (624, 566), (744, 434), (150, 630)):
        for i in range(4):
            sd.line([(x + i * 5, y), (x + i * 5, y + 12)], fill=(140, 220, 240, 110), width=2)
    img = add(img, signs, glow=10, glow_gain=0.62)

    # ---------------- elevated light trails (urban motion) ------------------
    trails = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    td = ImageDraw.Draw(trails)
    # a dark viaduct running across, with light streaks
    pts_top = [(30, 704), (250, 680), (512, 674), (780, 682), (994, 706)]
    pts_bottom = [(30, 732), (250, 710), (512, 704), (780, 712), (994, 736)]
    td.polygon(pts_top + pts_bottom[::-1], fill=(5, 11, 21, 250))
    td.line(pts_top, fill=(42, 84, 110, 220), width=4)
    # guard rail glow
    td.line([(p[0], p[1] + 6) for p in pts_top], fill=(70, 170, 200, 110), width=2)
    # light streaks (short dashes along the deck)
    for i in range(34):
        t0 = i / 34.0
        x = 36 + t0 * 950
        y = 714 + int(10 * math.sin(t0 * math.pi))
        col = rng.choice([CYAN, WHITE, ROSE_LIGHT, GOLD_LIGHT])
        ln = rng.randrange(8, 42)
        td.line([(x, y), (x + ln, y)], fill=rgba(col, rng.randrange(150, 240)), width=rng.choice([2, 3, 4]))
    # pillars
    for px in (160, 380, 650, 870):
        ty = 724 + int(6 * math.sin((px - 36) / 950 * math.pi))
        td.rectangle([px, ty, px + 10, 790], fill=(5, 11, 21, 245))
        td.line([(px, ty), (px, 790)], fill=(28, 60, 82, 160), width=2)
    img = add(img, trails, glow=12, glow_gain=0.45)

    # ---------------- rooftop esper silhouette (left foreground) ------------
    fig = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    fgd = ImageDraw.Draw(fig)
    # rooftop slab
    fgd.polygon([(58, 720), (236, 712), (252, 728), (252, 780), (58, 780)], fill=(4, 10, 20, 255))
    fgd.line([(58, 720), (236, 712), (252, 728)], fill=(82, 168, 198, 220), width=4)
    # silhouette: coat / body / head / raised arm
    body_col = (3, 8, 16, 255)
    fgd.polygon([(146, 646), (164, 646), (178, 710), (162, 710), (155, 690), (148, 710), (132, 710)],
                fill=body_col)
    # coat tails
    fgd.polygon([(134, 678), (156, 676), (148, 708), (126, 704)], fill=body_col)
    fgd.ellipse([142, 616, 168, 646], fill=body_col)
    # raised arm with a spark
    fgd.line([(164, 654), (184, 616), (188, 590)], fill=body_col, width=9)
    fgd.line([(148, 658), (132, 698)], fill=(3, 8, 16, 255), width=8)
    # rim light on the city-facing side
    fgd.line([(166, 618), (172, 640), (168, 660)], fill=(92, 224, 246, 230), width=3)
    fgd.line([(134, 680), (152, 674), (168, 682)], fill=(92, 224, 246, 150), width=2)
    fgd.line([(186, 616), (190, 592)], fill=(255, 190, 210, 220), width=2)
    # tiny energy diamond above the hand
    spark = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    spd = ImageDraw.Draw(spark)
    spd.polygon([(190, 552), (202, 578), (190, 604), (178, 578)], fill=(200, 248, 255, 245))
    spd.polygon([(190, 564), (197, 578), (190, 592), (183, 578)], fill=(255, 222, 140, 255))
    # thin arc from spark toward sun
    for i in range(16):
        t0 = i / 16.0
        ax = 190 + 60 * t0
        ay = 578 - 44 * t0 + 18 * math.sin(t0 * math.pi)
        spd.ellipse([ax - 1.5, ay - 1.5, ax + 1.5, ay + 1.5], fill=(160, 240, 255, 160))
    img = add(img, fig, glow=8, glow_gain=0.35)
    img = add(img, spark, glow=16, glow_gain=0.9)

    # =======================================================================
    # bottom fade + wordmark
    # =======================================================================
    fade = np.zeros((W, W, 4), np.uint8)
    y0, y1 = 690, 860
    tt = np.clip((np.arange(W, dtype=np.float32) - y0) / (y1 - y0), 0, 1)
    tt = tt * tt * (3 - 2 * tt)
    fade[:, :, 0] = 4
    fade[:, :, 1] = 8
    fade[:, :, 2] = 16
    fade[:, :, 3] = (tt * 250).astype(np.uint8)[:, None]
    img = Image.alpha_composite(img, Image.fromarray(fade, "RGBA"))

    # top tech labels
    tech = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    tdd = ImageDraw.Draw(tech)
    f_tech = font(FONT_TECH, 22)
    tdd.text((62, 50), "PROJECT // REBIRTH", font=f_tech, fill=(190, 232, 245, 200))
    tdd.text((W - 62, 50), "E—S // 13 ORIGINS", font=f_tech, fill=(190, 232, 245, 200), anchor="ra")
    tdd.text((512, 58), "BAYFRONT  //  NEO ESPER CITY", font=font(FONT_TECH, 19),
             fill=(186, 228, 242, 170), anchor="mm")
    for x in (48, W - 48):
        tdd.polygon([(x, 55), (x + 5, 60), (x, 65), (x - 5, 60)], fill=(82, 230, 255, 210))
    img = add(img, tech, glow=4, glow_gain=0.35)

    # 都市异能
    zh_small = text_mask("都市异能", font(FONT_ZH, 48), spacing=20, pos=(512, 768))
    img = add(img, draw_text_layer(zh_small, (222, 247, 255), alpha=240), glow=8, glow_gain=0.35)
    rule = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    rdd = ImageDraw.Draw(rule)
    for sgn in (-1, 1):
        x0 = 512 + sgn * 212
        x1 = 512 + sgn * 360
        rdd.line([(x0, 768), (x1, 768)], fill=(110, 210, 235, 130), width=2)
        rdd.ellipse([x1 - 4 if sgn > 0 else x0 - 4, 764, x1 + 4 if sgn > 0 else x0 + 4, 772],
                    fill=(255, 118, 150, 230))
    img = add(img, rule, glow=5, glow_gain=0.4)

    # 新生
    big_font = font(FONT_ZH, 140)
    big_mask = text_mask("新生", big_font, spacing=24, pos=(512, 884))
    img = add(img, draw_text_layer(big_mask, CYAN, offset=(-6, 0), alpha=120), glow=10, glow_gain=0.55)
    img = add(img, draw_text_layer(big_mask, ROSE, offset=(6, 0), alpha=110), glow=10, glow_gain=0.55)
    img = add(img, draw_text_layer(big_mask, (240, 250, 255), alpha=255), glow=16, glow_gain=0.75)
    img = paste_mask_gradient(img, big_mask, (247, 253, 255), (168, 235, 255), horizontal=False)

    # ornament + bottom tag
    fresh = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    fd = ImageDraw.Draw(fresh)
    fd.line([(322, 957), (702, 957)], fill=(92, 206, 235, 110), width=2)
    fd.polygon([(512, 951), (518, 957), (512, 963), (506, 957)], fill=(255, 200, 87, 235))
    for x, col in ((300, CYAN), (724, ROSE)):
        fd.line([(x, 953), (x, 961)], fill=rgba(col, 220), width=3)
    img = add(img, fresh, glow=5, glow_gain=0.45)
    tag = text_mask("DUSHI YINEG  //  REBIRTH  //  AWAKEN YOUR POWER", font(FONT_TECH, 19), spacing=2, pos=(512, 979))
    img = add(img, draw_text_layer(tag, (176, 224, 238), alpha=205), glow=4, glow_gain=0.3)

    # frame
    frame = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    fd = ImageDraw.Draw(frame)
    fd.rounded_rectangle([26, 26, W - 27, W - 27], radius=162, outline=(90, 160, 190, 110), width=2)
    ins, L = 48, 54
    for sx, sy in ((1, 1), (-1, 1), (1, -1), (-1, -1)):
        x = ins if sx > 0 else W - ins
        y = ins if sy > 0 else W - ins
        col = CYAN if sx > 0 else ROSE_LIGHT
        fd.line([(x + sx * L, y), (x, y), (x, y + sy * L)], fill=(col[0], col[1], col[2], 200), width=5, joint="curve")
    img = add(img, frame, glow=7, glow_gain=0.45)

    # rounded square mask
    mask = Image.new("L", (W, W), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, W - 1, W - 1], radius=180, fill=255)
    img.putalpha(mask)
    return img


def main():
    os.makedirs(DESIGN, exist_ok=True)
    img = build()
    img.save(os.path.join(DESIGN, "mod-icon-1024.png"))
    icon = img.resize((512, 512), Image.LANCZOS)
    icon.save(OUT_ICON, optimize=True)
    icon.save(os.path.join(DESIGN, "mod-icon-urban-512.png"), optimize=True)

    # preview sheet
    sheet = Image.new("RGB", (1100, 760), (12, 17, 24))
    d = ImageDraw.Draw(sheet)
    d.rectangle([0, 0, 540, 760], fill=(8, 13, 20))
    d.rectangle([540, 0, 1100, 760], fill=(226, 232, 238))
    sheet.paste(icon, (14, 24), icon)
    sheet.paste(icon, (568, 24), icon)
    f = font(FONT_TECH, 20)
    d.text((20, 560), "512 / dark", font=f, fill=(170, 210, 230))
    d.text((570, 560), "512 / light", font=f, fill=(30, 44, 58))
    for i, size in enumerate((128, 96, 64, 48, 32)):
        small = img.resize((size, size), Image.LANCZOS)
        x = 24 + i * 150
        sheet.paste(small, (x, 606), small)
        sheet.paste(small, (570 + i * 150, 606), small)
        d.text((x, 606 + 132), f"{size}px", font=font(FONT_TECH, 16), fill=(150, 180, 200))
        d.text((570 + i * 150, 606 + 132), f"{size}px", font=font(FONT_TECH, 16), fill=(60, 76, 92))
    sheet.save(os.path.join(DESIGN, "mod-icon-preview.png"))
    print("saved urban icon ->", OUT_ICON)
    print("saved master 1024 -> design/mod-icon-1024.png")


if __name__ == "__main__":
    main()
