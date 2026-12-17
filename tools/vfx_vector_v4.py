# -*- coding: utf-8 -*-
"""矢量操作 v4 的 4 张专属特效贴图（`assets/dushiyineng/textures/vfx/`）。

  plasma_core.png     256×256  等离子体：白热核心 → 冰蓝 → 紫的电离光球 + 放射丝
  vector_wing.png     256×128  黑翼羽刃：炭黑羽片 + 赤红羽缘 + 白热羽脊（非叠加，带透明度）
  vector_funnel.png   256×256  矢量冲击的「风眼」：白灰云雾漏斗的同心环 + 螺旋风带（加法）
  vector_lattice.png  256×256  矢量反射场：六边晶格环 + 外圈导轨（加法）

一次性生成，之后由 VectorFx.java 按需绑定。全部 RGBA、透明底、无 premultiply 依赖。
"""
import math
import os
import random

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "dushiyineng", "textures", "vfx")


def _save(arr, name):
    """arr: HxWx4 float 0..1 → RGBA PNG。"""
    arr = np.clip(arr, 0.0, 1.0)
    im = Image.fromarray((arr * 255.0 + 0.5).astype(np.uint8), "RGBA")
    im.save(os.path.join(OUT, name))
    print("wrote", name, im.size)


def plasma_core():
    n = 512
    yy, xx = np.mgrid[0:n, 0:n].astype(np.float32)
    dx = (xx - (n - 1) / 2.0) / (n / 2.0)
    dy = (yy - (n - 1) / 2.0) / (n / 2.0)
    r = np.sqrt(dx * dx + dy * dy)
    th = np.arctan2(dy, dx)
    rng = np.random.default_rng(20261218)
    # 放射丝：多个角向频率的细丝，径向衰减
    filaments = np.zeros_like(r)
    for k, amp, phase in ((7, 0.50, 0.3), (11, 0.35, 1.4), (17, 0.25, 2.2), (23, 0.16, 0.7)):
        filaments += amp * np.exp(-((np.sin(th * k + phase + r * 5.0)) ** 2) / 0.035)
    filaments *= np.exp(-((r - 0.42) ** 2) / 0.10) * (r > 0.05)
    # 云状噪声：低频正弦场的乘积
    noise = (0.5 + 0.5 * np.sin(dx * 9.0 + 1.3) * np.sin(dy * 8.0 - 0.6)
             * np.sin((dx + dy) * 6.0 + 0.9))
    core = np.exp(-(r / 0.17) ** 2)
    body = np.exp(-(r / 0.40) ** 2)
    halo = np.exp(-(r / 0.72) ** 2) * 0.55
    alpha = np.clip(core * 1.0 + body * 0.75 + halo * (0.45 + 0.55 * noise) + filaments * 0.75, 0.0, 1.0)
    alpha *= np.clip((1.0 - r) / 0.18, 0.0, 1.0)
    # 颜色：核心白热 → 冰蓝 → 边缘紫
    cr = 1.0 * core + 0.62 * body * (1 - core) + 0.52 * halo * (1 - body)
    cg = 0.98 * core + 0.86 * body * (1 - core) + 0.46 * halo * (1 - body)
    cb = 1.0 * core + 1.0 * body * (1 - core) + 0.98 * halo * (1 - body)
    fr = 0.95 * filaments
    fg = 0.80 * filaments
    fb = 1.0 * filaments
    rgb = np.stack([np.clip(cr + fr, 0, 1), np.clip(cg + fg, 0, 1), np.clip(cb + fb, 0, 1)], axis=-1)
    _save(np.dstack([rgb, alpha]), "plasma_core.png")


def vector_wing():
    """炭黑羽刃（非加法）。画在 512×256 上再缩到 256×128 取平滑边。"""
    w, h = 1024, 512
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    # 羽片轮廓：根在左，尖向右上；上下两条弧线收尖
    top = []
    bottom = []
    for i in range(0, 101):
        t = i / 100.0
        x = 26 + t * (w - 60)
        # 脊柱曲线：先扬后收
        spine = h * 0.52 - h * 0.10 * math.sin(t * math.pi) - h * 0.06 * t
        half = h * 0.26 * (math.sin(min(1.0, t * 1.08) * math.pi) ** 0.62) * (1.0 - 0.28 * t)
        top.append((x, spine - half))
        bottom.append((x, spine + half))
    poly = top + bottom[::-1]
    d.polygon(poly, fill=(16, 13, 24, 255))
    # 羽片内的分叉暗纹
    rnd = random.Random(7)
    for i in range(26):
        t = 0.08 + 0.86 * i / 25.0
        x = 26 + t * (w - 60)
        spine = h * 0.52 - h * 0.10 * math.sin(t * math.pi) - h * 0.06 * t
        half = h * 0.26 * (math.sin(min(1.0, t * 1.08) * math.pi) ** 0.62) * (1.0 - 0.28 * t)
        for sgn in (-1, 1):
            d.line([(x, spine), (x + w * 0.075, spine + sgn * half * 0.94)], fill=(34, 24, 46, 255),
                   width=max(2, int(10 * (1.0 - t * 0.6))))
    # 羽缘：赤红
    d.line(top, fill=(255, 72, 58, 255), width=14)
    d.line(bottom, fill=(255, 72, 58, 255), width=14)
    d.line(top, fill=(255, 190, 168, 220), width=5)
    d.line(bottom, fill=(255, 190, 168, 220), width=5)
    # 羽脊：白热
    spine_pts = []
    for i in range(0, 101):
        t = i / 100.0
        x = 26 + t * (w - 60)
        spine = h * 0.52 - h * 0.10 * math.sin(t * math.pi) - h * 0.06 * t
        spine_pts.append((x, spine))
    d.line(spine_pts, fill=(255, 236, 226, 255), width=9)
    d.line(spine_pts, fill=(255, 120, 96, 255), width=20)
    # 重新盖一层白热芯，保证脊线最亮
    d.line(spine_pts, fill=(255, 246, 240, 255), width=6)
    img = img.resize((256, 128), Image.LANCZOS)
    # 轻微发光：给赤红边加一层极淡的外扩
    glow = img.filter(ImageFilter.GaussianBlur(2.2))
    img = Image.alpha_composite(glow, img)
    img.save(os.path.join(OUT, "vector_wing.png"))
    print("wrote vector_wing.png", img.size)


def vector_funnel():
    """白灰云雾漏斗的风眼：同心环 + 螺旋风带；中心留空（eye_ratio≈0.34）。"""
    n = 512
    yy, xx = np.mgrid[0:n, 0:n].astype(np.float32)
    dx = (xx - (n - 1) / 2.0) / (n / 2.0)
    dy = (yy - (n - 1) / 2.0) / (n / 2.0)
    r = np.sqrt(dx * dx + dy * dy)
    th = np.arctan2(dy, dx)
    rng = np.random.default_rng(424242)
    # 多层同心云环（风眼的壁）
    rings = np.zeros_like(r)
    for center, width, amp in ((0.46, 0.055, 0.55), (0.62, 0.050, 0.85), (0.78, 0.060, 0.70), (0.93, 0.05, 0.40)):
        rings += amp * np.exp(-((r - center) ** 2) / (width * width))
    # 螺旋风带：角度随半径扭转
    arms = np.zeros_like(r)
    for k, amp in ((3, 0.50), (5, 0.34), (8, 0.20)):
        arms += amp * (0.5 + 0.5 * np.sin(th * k + r * 15.0 + 0.7 * k)) ** 3
    arms *= np.clip((r - 0.25) / 0.30, 0.0, 1.0) * np.clip((1.05 - r) / 0.12, 0.0, 1.0)
    # 细碎云噪声
    noise = (0.5 + 0.5 * np.sin(dx * 17.0 + 0.4) * np.sin(dy * 19.0 - 1.1)
             * np.sin((dx - dy) * 23.0 + 2.0))
    alpha = np.clip(rings * (0.55 + 0.55 * noise) + arms * (0.35 + 0.45 * noise), 0.0, 1.0)
    # 风眼：中心挖空（保留极淡的雾）
    eye = np.clip((r - 0.20) / 0.14, 0.0, 1.0)
    alpha *= eye
    alpha *= np.clip((1.02 - r) / 0.16, 0.0, 1.0)
    # 冷白 → 浅灰蓝
    grey = 0.80 + 0.20 * rings
    rgb = np.stack([0.96 * grey, 0.97 * grey, 1.0 * grey], axis=-1)
    _save(np.dstack([rgb, alpha]), "vector_funnel.png")


def vector_lattice():
    """矢量反射场的六边晶格环：外圈导轨 + 环带内六边蜂窝（白线，加法着色）。"""
    w = 1024
    img = Image.new("RGBA", (w, w), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    cx = cy = w / 2.0
    R = w * 0.48
    # 外圈双导轨
    d.ellipse([cx - R, cy - R, cx + R, cy + R], outline=(255, 255, 255, 235), width=7)
    d.ellipse([cx - R * 0.93, cy - R * 0.93, cx + R * 0.93, cy + R * 0.93],
              outline=(255, 255, 255, 150), width=3)
    # 六边蜂窝：在环带 0.60R..0.90R 内画正六边形网格
    a = R * 0.115  # 六边形外接半径（像素）
    dxs = a * 1.5
    dys = a * math.sqrt(3.0)
    rmin, rmax = R * 0.62, R * 0.90
    for col in range(-16, 17):
        for row in range(-16, 17):
            hx = cx + col * dxs
            hy = cy + row * dys + (dys / 2.0 if col % 2 else 0.0)
            rr = math.hypot(hx - cx, hy - cy)
            if rr < rmin - a or rr > rmax + a:
                continue
            pts = [(hx + a * math.cos(math.radians(60 * k + 30)),
                    hy + a * math.sin(math.radians(60 * k + 30))) for k in range(6)]
            d.line(pts + [pts[0]], fill=(255, 255, 255, 205), width=4)
    # 内圈 6 个导轨节点
    for k in range(6):
        ang = math.radians(60 * k + 30)
        px, py = cx + R * 0.93 * math.cos(ang), cy + R * 0.93 * math.sin(ang)
        d.ellipse([px - 11, py - 11, px + 11, py + 11], fill=(255, 255, 255, 245))
    img = img.filter(ImageFilter.GaussianBlur(0.7))
    img = img.resize((512, 512), Image.LANCZOS)
    # 柔光叠加
    glow = img.filter(ImageFilter.GaussianBlur(2.0))
    img = Image.alpha_composite(glow, img)
    img.save(os.path.join(OUT, "vector_lattice.png"))
    print("wrote vector_lattice.png", img.size)


def main():
    os.makedirs(OUT, exist_ok=True)
    plasma_core()
    vector_wing()
    vector_funnel()
    vector_lattice()


if __name__ == "__main__":
    main()
