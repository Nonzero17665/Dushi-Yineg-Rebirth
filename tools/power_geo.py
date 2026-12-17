# -*- coding: utf-8 -*-
"""发电系统：GeckoLib geo 动画模型 + 极简全息（Holo Clean）材质/动画/物品模型。

取代上一版“黄黑警示条 + 黄铜 + 玫红 + 徽章/文字面板”的繁复静态设计：
  * 形体：深海军蓝拉丝钢 + 浅冰蓝陶瓷 + 单一冷青全息光；无警示条、无黄铜、无大块徽章；
  * 每台设备只保留一个视觉焦点：风机的白青三叶转子、光伏的蓝色组件、电池的
    三段电量条、中继塔的菱形全息环、开发机的悬浮屏与环形扫描；
  * 运行时：GeckoLib GeoBlockRenderer + 每个方块独立 geo/图集/动画（idle）；
      wind_turbine     rotor 绕 Z 匀速转（8s / 圈）
      solar_array      panel 缓慢追踪（±3°，10s）
      battery_bank     ring 绕 Y 慢转 16s，顶珠轻微起伏
      grid_relay       halo 12s 慢转，光珠自转 + 浮沉
      ability_developer   ring 14s 慢转，屏幕轻浮
  * 物品栏：从同一 geo 生成静态 JSON（带 box-UV → 面 UV 映射），继承 block/block 的
    标准 display 变换；不依赖 GeoItem 渲染器。

输出：
  assets/dushiyineng/geo/power/<id>.geo.json
  assets/dushiyineng/textures/block/<id>.png              （256×256 box-UV 图集）
  assets/dushiyineng/animations/power/<id>.animation.json
  assets/dushiyineng/models/block/<id>.json               （物品/粒子用静态模型）
  assets/dushiyineng/blockstates/<id>.json                （facing 四变体）
  build/power-geo-atlases.png                             （图集总览）
"""
import json
import math
import os
import random

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "dushiyineng")
GEO_DIR = os.path.join(ASSETS, "geo", "power")
ANIM_DIR = os.path.join(ASSETS, "animations", "power")
TEX_DIR = os.path.join(ASSETS, "textures", "block")
MODEL_DIR = os.path.join(ASSETS, "models", "block")
STATE_DIR = os.path.join(ASSETS, "blockstates")
BUILD = os.path.join(ROOT, "build")
NS = "dushiyineng"

# ---------------------------------------------------------------------------
# 材质 / 色调（简洁全息）
#      name: (top, bottom, edge)
# ---------------------------------------------------------------------------
TONE = {
    "body":  ((46, 64, 84), (26, 40, 55), (96, 124, 146)),
    "metal": ((108, 128, 146), (62, 82, 100), (174, 194, 208)),
    "light": ((214, 228, 236), (158, 176, 190), (250, 252, 255)),
    "dark":  ((18, 30, 44), (8, 15, 25), (46, 68, 86)),
    "cushion": ((52, 76, 102), (28, 44, 62), (100, 132, 158)),
    "blade": ((230, 248, 255), (160, 208, 228), (248, 254, 255)),
    "glass": ((30, 70, 108), (15, 38, 66), (92, 142, 178)),
}


def lerp(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c)


class PowerGeo:
    def __init__(self, name, tex_size=256):
        self.name = name
        self.tex_size = tex_size
        self.bones = []
        self.bone_idx = {}
        self.cubes = []
        self._bone("root", None, [0, 0, 0])

    def _bone(self, name, parent, pivot):
        if name in self.bone_idx:
            return
        self.bone_idx[name] = len(self.bones)
        self.bones.append({"name": name, "parent": parent, "pivot": pivot, "cubes": []})

    def bone(self, name, parent, pivot):
        self._bone(name, parent, pivot)

    def cube(self, bone, origin, size, tone, rot=None, pivot=None):
        for v in size:
            if abs(v - round(v)) > 1e-6:
                raise ValueError(f"{self.name}: cube size must be integer, got {size}")
        c = {"bone": bone, "origin": [round(v, 3) for v in origin],
             "size": [int(round(v)) for v in size], "tone": tone,
             "rot": list(rot) if rot else None,
             "pivot": [round(v, 3) for v in pivot] if pivot else None}
        self.bones[self.bone_idx[bone]]["cubes"].append(c)
        self.cubes.append(c)
        return c

    # ---- box-UV face regions ------------------------------------------------
    @staticmethod
    def _faces(u, v, w, h, d):
        return {
            "top": (u + d, v, w, d),
            "bottom": (u + d + w, v, w, d),
            "right": (u, v + d, d, h),
            "front": (u + d, v + d, w, h),
            "left": (u + d + w, v + d, d, h),
            "back": (u + d + w + d, v + d, w, h),
        }

    def _pack(self):
        # shelf packing: 按 h+d 降序，尽量利用 256 宽；间隔 2px 防串色
        items = sorted(self.cubes, key=lambda c: -(c["size"][1] + c["size"][2]))
        x = y = row_h = 0
        T = self.tex_size
        for c in items:
            w, h, d = c["size"]
            cw, ch = 2 * (w + d), h + d
            if x + cw > T:
                x = 0
                y += row_h + 2
                row_h = 0
            if y + ch > T:
                raise RuntimeError(f"{self.name}: atlas {T} too small at {c['origin']} {c['size']}")
            c["uv"] = [x, y]
            x += cw + 2
            row_h = max(row_h, ch)

    # ---- geo JSON ------------------------------------------------------------
    def geo_json(self):
        self._pack()
        geo_bones = []
        for b in self.bones:
            out = {"name": b["name"], "pivot": b["pivot"]}
            if b["parent"] is not None:
                out["parent"] = b["parent"]
            cubes = []
            for c in b["cubes"]:
                e = {"origin": c["origin"], "size": c["size"], "uv": c["uv"]}
                if c["rot"]:
                    e["rotation"] = c["rot"]
                    e["pivot"] = c["pivot"]
                cubes.append(e)
            if cubes:
                out["cubes"] = cubes
            geo_bones.append(out)
        height_units = max(c["origin"][1] + c["size"][1] for c in self.cubes)
        return {
            "format_version": "1.12.0",
            "minecraft:geometry": [{
                "description": {
                    "identifier": f"geometry.{NS}.power.{self.name}",
                    "texture_width": self.tex_size,
                    "texture_height": self.tex_size,
                    "visible_bounds_width": 4,
                    "visible_bounds_height": max(2.0, height_units / 16 + 0.5),
                    "visible_bounds_offset": [0, height_units / 32, 0],
                },
                "bones": geo_bones,
            }],
        }

    # ---- clean atlas painting -------------------------------------------------
    def texture(self):
        self._pack()
        T = self.tex_size
        img = Image.new("RGBA", (T, T), (12, 18, 26, 255))
        d = ImageDraw.Draw(img)

        def vgrad(fx, fy, fw, fh, ctop, cbot):
            for yy in range(fh):
                t = yy / max(1, fh - 1)
                d.line([(fx, fy + yy), (fx + fw - 1, fy + yy)], fill=lerp(ctop, cbot, t))

        def border(fx, fy, fw, fh, top, bottom, left=None, right=None, w=1):
            # 1–2 像素的薄面不要描边：否则边框会把整个面盖成暗色线
            # （电池电量条 / 光伏板前缘 / 面板玻璃边等薄片最常见）。
            if fw < 3 or fh < 3:
                return
            d.line([(fx, fy), (fx + fw - 1, fy)], fill=top, width=w)
            d.line([(fx, fy), (fx, fy + fh - 1)], fill=left or top, width=w)
            d.line([(fx, fy + fh - 1), (fx + fw - 1, fy + fh - 1)], fill=bottom, width=w)
            d.line([(fx + fw - 1, fy), (fx + fw - 1, fy + fh - 1)], fill=right or bottom, width=w)

        fs = {"top": 1.12, "bottom": 0.62, "front": 1.0, "back": 0.80,
              "left": 0.86, "right": 0.92}

        for c in self.cubes:
            w, h, dep = c["size"]
            u, v = c["uv"]
            faces = self._faces(u, v, w, h, dep)
            tone = c["tone"]
            for fname, (fx, fy, fw, fh) in faces.items():
                if fw <= 0 or fh <= 0:
                    continue
                self._paint_face(d, tone, fname, fx, fy, fw, fh, fs, vgrad, border)
        return img

    def _paint_face(self, d, tone, fname, fx, fy, fw, fh, fs, vgrad, border):
        # holo / glass / screen / pad / cushion / blade have dedicated looks
        if tone == "holo":
            edge = (7, 38, 54)
            mid = (66, 196, 222)
            core = (196, 250, 255)
            if fh <= 2:
                d.rectangle([fx, fy, fx + fw - 1, fy + fh - 1], fill=(122, 236, 252))
                d.line([(fx, fy), (fx + fw - 1, fy)], fill=(220, 254, 255), width=1)
            else:
                for yy in range(fh):
                    t = abs((yy / max(1, fh - 1)) * 2 - 1)
                    if t < 0.45:
                        col = lerp(core, mid, t / 0.45)
                    else:
                        col = lerp(mid, edge, ((t - 0.45) / 0.55) ** 1.2)
                    d.line([(fx, fy + yy), (fx + fw - 1, fy + yy)], fill=col)
                d.line([(fx, fy + fh // 2), (fx + fw - 1, fy + fh // 2)], fill=(230, 254, 255), width=1)
            border(fx, fy, fw, fh, (160, 245, 255), (10, 46, 62), w=1)
            return
        if tone == "holo_soft":
            vgrad(fx, fy, fw, fh, (194, 248, 255), (88, 196, 220))
            d.line([(fx + 1, fy + 1), (fx + max(1, fw - 2), fy + 1)], fill=(238, 254, 255), width=1)
            border(fx, fy, fw, fh, (236, 254, 255), (30, 102, 126), w=1)
            return
        if tone == "holo_dim":
            vgrad(fx, fy, fw, fh, (46, 116, 140), (24, 72, 92))
            d.line([(fx, fy + fh // 2), (fx + fw - 1, fy + fh // 2)], fill=(94, 202, 224), width=1)
            border(fx, fy, fw, fh, (110, 208, 228), (10, 38, 52), w=1)
            return
        if tone == "glass":
            vgrad(fx, fy, fw, fh, (34, 76, 116), (15, 38, 66))
            if fname in ("top", "front", "back") and fw >= 4 and fh >= 4:
                nx = max(2, fw // 4)
                ny = max(2, fh // 3)
                for cxx in range(nx):
                    x0 = fx + 1 + cxx * (fw - 1) / nx
                    x1 = fx + 1 + (cxx + 1) * (fw - 1) / nx - 1
                    for cyy in range(ny):
                        y0 = fy + 1 + cyy * (fh - 1) / ny
                        y1 = fy + 1 + (cyy + 1) * (fh - 1) / ny - 1
                        if cxx % 2 == 0 and cyy % 2 == 0:
                            d.rectangle([int(x0), int(y0), int(x1), int(y1)], outline=(78, 136, 178))
                        elif cxx % 2 == 1 and cyy % 1 == 1:
                            d.rectangle([int(x0), int(y0), int(x1), int(y1)], outline=(64, 116, 156))
                # subtle diagonal sheen
                for k in range(0, fw, max(8, fw // 5)):
                    d.line([(fx + k, fy + 1), (min(fx + fw - 2, fx + k + fh), min(fy + fh - 2, fy + 1 + fh))],
                           fill=(52, 102, 144), width=1)
                # thin top highlight
                d.line([(fx + 1, fy + 1), (fx + fw - 2, fy + 1)], fill=(146, 204, 232), width=1)
            border(fx, fy, fw, fh, (138, 186, 214), (8, 24, 42), w=1)
            return
        if tone == "screen":
            if fname == "front":
                vgrad(fx, fy, fw, fh, (11, 30, 48), (6, 16, 28))
                border(fx, fy, fw, fh, (92, 206, 228), (24, 88, 110), w=1)
                # minimal UI: 3 soft bars, a small diamond, a spark line
                bar_cols = [(120, 224, 244), (92, 190, 214), (72, 152, 176)]
                for i, frac in enumerate((0.54, 0.42, 0.30)):
                    y0 = fy + max(2, int(fh * (0.18 + i * 0.16)))
                    d.line([(fx + 3, y0), (fx + 3 + int((fw - 6) * frac), y0)], fill=bar_cols[i], width=1)
                cx, cy = fx + int(fw * 0.80), fy + int(fh * 0.32)
                rr = max(2, int(min(fw, fh) * 0.14))
                d.polygon([(cx, cy - rr), (cx + rr, cy), (cx, cy + rr), (cx - rr, cy)],
                          outline=(108, 224, 244))
                d.line([(cx, cy - rr // 2), (cx, cy + rr // 2)], fill=(180, 244, 255), width=1)
                # spark line
                sy = fy + int(fh * 0.82)
                pts = [(fx + 3 + int((fw - 6) * i / 7),
                        sy + [-1, 1, 0, -2, 1, -1, 2, 0][i]) for i in range(8)]
                d.line(pts, fill=(88, 192, 216), width=1)
            else:
                vgrad(fx, fy, fw, fh, (14, 30, 46), (7, 16, 28))
                border(fx, fy, fw, fh, (52, 84, 108), (5, 12, 22), w=1)
            return
        if tone == "pad":
            if fname == "top":
                vgrad(fx, fy, fw, fh, (204, 222, 234), (152, 174, 192))
                cx, cy = fx + fw / 2, fy + fh / 2
                for rr, col, ww in ((min(fw, fh) * 0.36, (86, 200, 224), 2),
                                    (min(fw, fh) * 0.23, (120, 220, 240), 1)):
                    d.ellipse([cx - rr, cy - rr * (fh / fw if fw else 1), cx + rr, cy + rr * (fh / fw if fw else 1)],
                              outline=col, width=ww)
                d.ellipse([cx - 2, cy - 2, cx + 2, cy + 2], fill=(180, 246, 255))
                border(fx, fy, fw, fh, (250, 253, 255), (92, 114, 132), w=1)
            else:
                vgrad(fx, fy, fw, fh, (204, 222, 234), (150, 172, 190))
                border(fx, fy, fw, fh, (248, 252, 255), (86, 106, 124), w=1)
            return
        if tone == "cushion":
            vgrad(fx, fy, fw, fh, (58, 82, 108), (30, 48, 68))
            if fname == "top":
                d.line([(fx + 2, fy + 2), (fx + fw - 3, fy + 2)], fill=(104, 138, 166), width=1)
            border(fx, fy, fw, fh, (112, 146, 174), (20, 32, 48), w=1)
            return
        if tone == "blade":
            vgrad(fx, fy, fw, fh, (232, 250, 255), (112, 190, 216))
            if fw >= 4:
                d.line([(fx + fw // 2, fy + 1), (fx + fw // 2, fy + fh - 2)], fill=(184, 236, 250), width=1)
            d.line([(fx + 1, fy + 1), (fx + max(1, fw - 2), fy + 1)], fill=(252, 255, 255), width=1)
            border(fx, fy, fw, fh, (254, 255, 255), (48, 112, 140), w=1)
            return

        # ---- flat clean materials: body / metal / light / dark ----
        top, bot, edge = TONE[tone]
        f = fs.get(fname, 0.9)
        ct = shade(top, f)
        cb = shade(bot, f)
        vgrad(fx, fy, fw, fh, ct, cb)
        btop = shade(edge, f)
        bbot = shade(bot, 0.55)
        border(fx, fy, fw, fh, btop, bbot, left=shade(edge, f * 0.85), right=shade(bot, 0.8), w=1)
        # soft top-left sheen for larger faces
        if fw >= 9 and fh >= 5:
            d.line([(fx + 3, fy + 2), (fx + fw - 4, fy + 2)], fill=shade(ct, 1.08), width=1)
        if tone == "metal" and fw >= 12 and fh >= 8:
            # two subtle horizontal seams (no noise)
            for yy in (fy + fh // 3, fy + 2 * fh // 3):
                d.line([(fx + 2, yy), (fx + fw - 3, yy)], fill=shade(cb, 0.86), width=1)


# ---------------------------------------------------------------------------
# 五台设备的简洁全息造型（坐标：x/z 以方块中心为 0，范围 -8..8；y 0..16）
# ---------------------------------------------------------------------------
def build_wind():
    """五格高多块风机（底座 + 3 节塔杆 + 顶舱）的整体模型，由底座 BER 一次渲染。"""
    m = PowerGeo("wind_turbine")
    m.bone("rotor", "root", [0, 71.5, 6.3])
    # 底座：深色基座 → 拉丝钢台 → 浅钢顶层 + 细全息环
    m.cube("root", [-8, 0, -8], [16, 1, 16], "dark")
    m.cube("root", [-6, 1, -6], [12, 2, 12], "body")
    m.cube("root", [-5, 3, -5], [10, 1, 10], "metal")
    m.cube("root", [-4, 4, -4], [8, 1, 1], "holo")
    m.cube("root", [-4, 4, 3], [8, 1, 1], "holo")
    m.cube("root", [-4, 4, -3], [1, 1, 6], "holo")
    m.cube("root", [3, 4, -3], [1, 1, 6], "holo")
    # ---- 三节塔杆（y5..64，对应 3 个 wind_turbine_tower 方块）：拉丝钢 + 浅钢抱箍
    #      每 16 单位一圈抱箍，正好落在结构方块边界；正面贯穿一条极细冷青导光条
    m.cube("root", [-1.5, 5, -1.5], [3, 11, 3], "metal")
    m.cube("root", [-2, 16, -2], [4, 1, 4], "light")
    m.cube("root", [-1.5, 17, -1.5], [3, 15, 3], "metal")
    m.cube("root", [-2, 32, -2], [4, 1, 4], "light")
    m.cube("root", [-1.5, 33, -1.5], [3, 15, 3], "metal")
    m.cube("root", [-2, 48, -2], [4, 1, 4], "light")
    m.cube("root", [-1, 49, -1], [2, 15, 2], "body")
    m.cube("root", [-2, 64, -2], [4, 1, 4], "light")
    m.cube("root", [-0.5, 5.5, 1.5], [1, 10, 1], "holo_dim")
    m.cube("root", [-0.5, 17.5, 1.5], [1, 14, 1], "holo_dim")
    m.cube("root", [-0.5, 33.5, 1.5], [1, 14, 1], "holo_dim")
    m.cube("root", [-0.5, 49.5, 1], [1, 14, 1], "holo_dim")
    # ---- 顶舱（y64..80，对应 wind_turbine_top 方块）：与短版同语言的放大机舱
    m.cube("root", [-4, 68, -4], [8, 6, 8], "body")
    m.cube("root", [-3.5, 74, -3.5], [7, 2, 7], "metal")
    m.cube("root", [-2.5, 76, -0.5], [5, 1, 1], "holo_dim")
    m.cube("root", [-2, 69, -6], [4, 4, 2], "metal")
    m.cube("root", [-2, 69, 3], [4, 4, 1], "dark")
    # ---- 转子：轮毂中心 y71.5，z≈6；三片 1×15×1 白青细长叶，120° 分布
    #      转子半径 ≈ 0.94 格（比 V4 的 0.31 格大 3 倍），整体结构 5.4 格高
    m.cube("rotor", [-2.5, 68.5, 4], [5, 6, 3], "metal")
    m.cube("rotor", [-1.5, 70, 7], [3, 3, 2], "light")
    m.cube("rotor", [-0.5, 71, 9], [1, 1, 1], "holo_soft")
    for ang in (0, 120, -120):
        rot = [0, 0, ang]
        pv = [0, 71.5, 6.3]
        m.cube("rotor", [-1, 71.5, 5.8], [2, 15, 1], "blade", rot=rot, pivot=pv)
    return m


def build_solar():
    m = PowerGeo("solar_array")
    m.bone("panel", "root", [0, 6, 0])
    # 低矮基座 + 前缘冷光条
    m.cube("root", [-8, 0, -8], [16, 1, 16], "dark")
    m.cube("root", [-4, 1, -3], [8, 1, 6], "body")
    m.cube("root", [-2, 1, 3], [4, 1, 1], "holo_dim")
    # 单柱追踪支架
    m.cube("root", [-1, 2, -1], [2, 3, 2], "metal")
    m.cube("root", [-2, 4, -2], [4, 1, 4], "light")
    m.cube("root", [-1, 5, -1], [2, 1, 2], "metal")
    # 斜置双联光伏板（静止 -22.5°；动画只做 ±3° 缓慢追踪）
    pv = [0, 6, 0]
    rot = [-22.5, 0, 0]
    m.cube("panel", [-7, 6, -5], [14, 1, 10], "light", rot=rot, pivot=pv)
    m.cube("panel", [-6, 7, -4], [5, 1, 8], "glass", rot=rot, pivot=pv)
    m.cube("panel", [1, 7, -4], [5, 1, 8], "glass", rot=rot, pivot=pv)
    m.cube("panel", [-5, 6, 4], [10, 1, 1], "holo", rot=rot, pivot=pv)
    return m


def build_battery():
    m = PowerGeo("battery_bank")
    m.bone("ring", "root", [0, 12, 0])
    m.bone("orb", "root", [0, 13, 0])
    # 低基座
    m.cube("root", [-8, 0, -8], [16, 1, 16], "dark")
    m.cube("root", [-4, 1, -3], [8, 1, 6], "body")
    # 简洁电池柜：两段机身 + 深色腰线 + 顶盖 + 浅钢侧轨
    m.cube("root", [-4, 2, -2.5], [8, 3, 5], "body")
    m.cube("root", [-4.5, 5, -3], [9, 1, 6], "dark")
    m.cube("root", [-4, 6, -2.5], [8, 4, 5], "body")
    m.cube("root", [-4.5, 10, -3], [9, 1, 6], "metal")
    m.cube("root", [-5, 2, -3], [1, 8, 6], "light")
    m.cube("root", [4, 2, -3], [1, 8, 6], "light")
    # 前面三段电量条（下两段亮，顶段暗 = 约 2/3 电量）
    m.cube("root", [-2, 3, 2.5], [4, 1, 1], "holo")
    m.cube("root", [-2, 5, 2.5], [4, 1, 1], "holo")
    m.cube("root", [-2, 7, 2.5], [2, 1, 1], "holo_dim")
    # 顶部全息方环 + 中心光珠
    m.cube("ring", [-2.5, 12, -3], [5, 1, 1], "holo")
    m.cube("ring", [-2.5, 12, 2], [5, 1, 1], "holo")
    m.cube("ring", [-3, 12, -2], [1, 1, 4], "holo")
    m.cube("ring", [2, 12, -2], [1, 1, 4], "holo")
    m.cube("orb", [-1, 12, -1], [2, 2, 2], "holo_soft")
    m.cube("orb", [-0.5, 12.5, -0.5], [1, 1, 1], "holo")
    return m


def build_relay():
    m = PowerGeo("grid_relay")
    m.bone("orb", "root", [0, 14.6, 0])
    m.bone("halo", "root", [0, 15, 0])
    # 基座 + 冷青方环
    m.cube("root", [-8, 0, -8], [16, 1, 16], "dark")
    m.cube("root", [-4, 1, -4], [8, 1, 8], "body")
    m.cube("root", [-3, 2, -4], [6, 1, 1], "holo")
    m.cube("root", [-3, 2, 3], [6, 1, 1], "holo")
    m.cube("root", [-4, 2, -3], [1, 1, 6], "holo")
    m.cube("root", [3, 2, -3], [1, 1, 6], "holo")
    # 细杆 + 抱箍
    m.cube("root", [-1, 3, -1], [2, 5, 2], "metal")
    m.cube("root", [-2, 7, -2], [4, 1, 4], "light")
    # 绝缘线圈：三片薄盘 + 两段冷光间隙
    m.cube("root", [-2.5, 8, -2.5], [5, 1, 5], "metal")
    m.cube("root", [-1.5, 9, -1.5], [3, 1, 3], "holo_dim")
    m.cube("root", [-2, 10, -2], [4, 1, 4], "light")
    m.cube("root", [-1.5, 11, -1.5], [3, 1, 3], "metal")
    # 悬浮菱形光珠 + 菱形全息环
    m.cube("orb", [-1, 13.6, -1], [2, 2, 2], "holo_soft",
           rot=[0, 45, 0], pivot=[0, 14.6, 0])
    m.cube("orb", [-0.5, 14.1, -0.5], [1, 1, 1], "holo")
    for org, size in (([-4, 14.5, -4], [8, 1, 1]), ([-4, 14.5, 3], [8, 1, 1]),
                      ([-4, 14.5, -3], [1, 1, 6]), ([3, 14.5, -3], [1, 1, 6])):
        m.cube("halo", org, size, "holo", rot=[0, 45, 0], pivot=[0, 15, 0])
    return m


def build_developer():
    m = PowerGeo("ability_developer")
    m.bone("ring", "root", [0, 7.5, 0])
    m.bone("screen", "root", [0, 9.5, -3.5])
    # 圆角基座 + 轻瓷坐垫台 + 前缘冷光
    m.cube("root", [-8, 0, -8], [16, 1, 16], "dark")
    m.cube("root", [-5, 1, -5], [10, 1, 10], "body")
    m.cube("root", [-4, 2, -4], [8, 1, 8], "pad")
    m.cube("root", [-2, 1, 5], [4, 1, 1], "holo_dim")
    # 后拱：两根细柱 + 深色背板 + 顶梁
    m.cube("root", [-4, 3, -5], [1, 9, 1], "metal")
    m.cube("root", [3, 3, -5], [1, 9, 1], "metal")
    m.cube("root", [-3, 3, -5], [6, 9, 1], "dark")
    m.cube("root", [-4, 12, -5], [8, 1, 1], "body")
    m.cube("root", [-1.5, 12, -4], [3, 1, 1], "holo_dim")
    # 座椅：基柱 + 轻瓷座面 + 深蓝布垫 + 靠背 + 靠垫
    m.cube("root", [-1.5, 3, -0.5], [3, 1, 3], "metal")
    m.cube("root", [-2.5, 4, -1], [5, 1, 5], "light")
    m.cube("root", [-2, 5, -0.5], [4, 1, 4], "cushion")
    m.cube("root", [-2.5, 5, -2], [5, 4, 1], "light")
    m.cube("root", [-2, 5.5, -1], [4, 3, 1], "cushion")
    # 悬浮全息屏（背板前方；屏幕面朝南）
    m.cube("screen", [-2.5, 8.5, -4], [5, 3, 1], "screen")
    # 菱形扫描环
    for org, size in (([-4, 7, -4], [8, 1, 1]), ([-4, 7, 3], [8, 1, 1]),
                      ([-4, 7, -3], [1, 1, 6]), ([3, 7, -3], [1, 1, 6])):
        m.cube("ring", org, size, "holo", rot=[0, 45, 0], pivot=[0, 7.5, 0])
    return m


# ---------------------------------------------------------------------------
# 动画（idle）：keyframes 用 GeckoLib/Bedrock JSON（秒 → [x,y,z] 度或位移）
# ---------------------------------------------------------------------------
def build_anim(name):
    if name == "wind_turbine":
        return {"idle": {"loop": True, "animation_length": 8.0, "bones": {
            "rotor": {"rotation": {"0.0": [0, 0, 0], "8.0": [0, 0, 360]}}}}}
    if name == "solar_array":
        return {"idle": {"loop": True, "animation_length": 10.0, "bones": {
            "panel": {"rotation": {"0.0": [0, 0, 0], "5.0": [3, 0, 0], "10.0": [0, 0, 0]}}}}}
    if name == "battery_bank":
        orb_pos = {}
        for i in range(9):
            t = round(i * 2.0, 1)
            orb_pos[f"{t:.1f}"] = [0, 0.4 if i % 2 else 0, 0]
        return {"idle": {"loop": True, "animation_length": 16.0, "bones": {
            "ring": {"rotation": {"0.0": [0, 0, 0], "16.0": [0, 360, 0]}},
            "orb": {"position": orb_pos}}}}
    if name == "grid_relay":
        orb_pos = {}
        for i in range(9):
            t = round(i * 1.5, 1)
            orb_pos[f"{t:.1f}"] = [0, 0.4 if i % 2 else 0, 0]
        return {"idle": {"loop": True, "animation_length": 12.0, "bones": {
            "halo": {"rotation": {"0.0": [0, 0, 0], "12.0": [0, 360, 0]}},
            "orb": {"rotation": {"0.0": [0, 0, 0], "12.0": [0, 720, 0]}, "position": orb_pos}}}}
    if name == "ability_developer":
        screen_pos = {}
        for i in range(5):
            t = round(i * 3.5, 1)
            screen_pos[f"{t:.1f}"] = [0, 0.25 if i % 2 else 0, 0]
        return {"idle": {"loop": True, "animation_length": 14.0, "bones": {
            "ring": {"rotation": {"0.0": [0, 0, 0], "14.0": [0, 360, 0]}},
            "screen": {"position": screen_pos}}}}
    raise KeyError(name)


# ---------------------------------------------------------------------------
# 静态物品模型：由同一 geo 转换（box-UV → 面 UV）；旋转限制在 ±45°
# ---------------------------------------------------------------------------
GEO_TO_JSON_FACE = {"top": "up", "bottom": "down", "right": "east",
                    "left": "west", "front": "south", "back": "north"}
JSON_FACE_TO_GEO = {v: k for k, v in GEO_TO_JSON_FACE.items()}
JSON_FACES = ("north", "south", "east", "west", "up", "down")


def to_item_json(m):
    m._pack()
    T = m.tex_size
    atlas = f"{NS}:block/{m.name}"
    out = {"parent": "minecraft:block/block", "textures": {"particle": atlas, "atlas": atlas},
           "elements": []}
    for c in m.cubes:
        w, h, dep = c["size"]
        u, v = c["uv"]
        regions = m._faces(u, v, w, h, dep)
        x1, y1, z1 = c["origin"][0] + 8, c["origin"][1], c["origin"][2] + 8
        x2, y2, z2 = x1 + w, y1 + h, z1 + dep
        faces = {}
        for f in JSON_FACES:
            gname = JSON_FACE_TO_GEO[f]
            fx, fy, fw, fh = regions[gname]
            if fw <= 0 or fh <= 0:
                continue
            u1, v1 = fx * 16.0 / T, fy * 16.0 / T
            u2, v2 = (fx + fw) * 16.0 / T, (fy + fh) * 16.0 / T
            faces[f] = {"texture": "#atlas", "uv": [round(min(u1, u2), 3), round(min(v1, v2), 3),
                                                    round(max(u1, u2), 3), round(max(v1, v2), 3)]}
        e = {"from": [round(x1, 3), round(y1, 3), round(z1, 3)],
             "to": [round(x2, 3), round(y2, 3), round(z2, 3)], "faces": faces}
        if c["rot"]:
            rx, ry, rz = c["rot"]
            # 物品模型只支持单轴 ±45；风机的 ±120 叶片在物品里折成 ±45 的三叶扇形
            angles = [rx, ry, rz]
            axis = max(range(3), key=lambda i: abs(angles[i]))
            ang = angles[axis]
            if abs(ang) > 45.001:
                ang = math.copysign(45.0, ang)
            pv = c["pivot"] or [0, 0, 0]
            e["rotation"] = {"origin": [round(pv[0] + 8, 3), round(pv[1], 3), round(pv[2] + 8, 3)],
                             "axis": "xyz"[axis], "angle": round(ang, 3)}
        out["elements"].append(e)
    return out


def blockstate_json(name):
    return {"variants": {
        "facing=south": {"model": f"{NS}:block/{name}"},
        "facing=east": {"model": f"{NS}:block/{name}", "y": 90},
        "facing=north": {"model": f"{NS}:block/{name}", "y": 180},
        "facing=west": {"model": f"{NS}:block/{name}", "y": 270},
    }}


def make_wind_icon():
    """64×64 物品图标：五格高多块风机的 2D 全息徽标（item/generated）。"""
    S = 256
    ss = 4
    W = S * ss
    im = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    # 圆角深蓝玻璃底
    def rrect(box, r, fill=None, outline=None, width=1):
        d.rounded_rectangle([v * ss for v in box], radius=r * ss, fill=fill, outline=outline, width=width * ss)
    rrect([8, 8, 248, 248], 44, fill=(10, 22, 36, 255))
    # 内层渐变（逐行）
    for yy in range(28, 232, 4):
        t = (yy - 28) / 204.0
        col = lerp((18, 40, 62), (7, 16, 28), t)
        d.rectangle([28 * ss, yy * ss, 228 * ss, (yy + 4) * ss], fill=col + (255,))
    rrect([8, 8, 248, 248], 44, outline=(86, 214, 236, 235), width=4)
    rrect([18, 18, 238, 238], 36, outline=(36, 92, 118, 190), width=2)
    # 背后冷青圆环
    cx, cy = 128 * ss, 112 * ss
    for r, col, w in ((96, (44, 170, 198, 180), 3), (80, (92, 224, 244, 120), 2)):
        d.ellipse([cx - r * ss, cy - r * ss, cx + r * ss, cy + r * ss], outline=col, width=w * ss)
    # 三叶转子：白青渐变叶片
    hubx, huby = 128.0, 112.0
    for ang in (-90, 30, 150):
        rad = math.radians(ang)
        # 叶片局部坐标：从轮毂向上（长度 82、根宽 16、尖宽 5）
        def P(px, py):
            return (hubx + px * math.cos(rad) - py * math.sin(rad),
                    huby + px * math.sin(rad) + py * math.cos(rad))
        poly = [P(-8, 0), P(-9, 28), P(-5, 62), P(0, 88), P(5, 62), P(9, 28), P(8, 0)]
        d.polygon([(x * ss, y * ss) for x, y in poly], fill=(222, 245, 253, 255))
        # 青边 / 暗面
        d.line([(P(-8, 0)[0] * ss, P(-8, 0)[1] * ss), (P(-5, 62)[0] * ss, P(-5, 62)[1] * ss),
                (P(0, 88)[0] * ss, P(0, 88)[1] * ss)], fill=(132, 228, 246, 255), width=3 * ss)
        d.line([(P(8, 0)[0] * ss, P(8, 0)[1] * ss), (P(5, 62)[0] * ss, P(5, 62)[1] * ss),
                (P(0, 88)[0] * ss, P(0, 88)[1] * ss)], fill=(84, 164, 190, 255), width=3 * ss)
        d.line([(P(-2, 18)[0] * ss, P(-2, 18)[1] * ss), (P(-1, 62)[0] * ss, P(-1, 62)[1] * ss)],
               fill=(156, 232, 248, 255), width=2 * ss)
    # 轮毂
    for r, col in ((21, (56, 118, 140, 255)), (16, (190, 232, 242, 255)), (9, (255, 255, 255, 255)),
                   (5, (255, 210, 120, 255))):
        d.ellipse([hubx * ss - r * ss, huby * ss - r * ss, hubx * ss + r * ss, huby * ss + r * ss], fill=col)
    # 塔杆（细长）+ 浅钢抱箍 + 冷青导光
    d.polygon([(120 * ss, 204 * ss), (136 * ss, 204 * ss), (132 * ss, 118 * ss), (124 * ss, 118 * ss)],
              fill=(82, 108, 130, 255))
    d.line([(123 * ss, 118 * ss), (121 * ss, 204 * ss)], fill=(190, 230, 242, 255), width=3 * ss)
    for yy in (148, 175, 200):
        d.rectangle([115 * ss, yy * ss, 141 * ss, (yy + 5) * ss], fill=(222, 240, 248, 255),
                    outline=(86, 118, 140, 255), width=1 * ss)
    d.line([(128 * ss, 132 * ss), (128 * ss, 196 * ss)], fill=(122, 234, 250, 240), width=2 * ss)
    # 底座 + 冷青环
    d.polygon([(96 * ss, 208 * ss), (160 * ss, 208 * ss), (174 * ss, 226 * ss), (82 * ss, 226 * ss)],
              fill=(34, 60, 82, 255), outline=(130, 206, 226, 255))
    d.rectangle([92 * ss, 226 * ss, 164 * ss, 237 * ss], fill=(14, 28, 44, 255),
                outline=(70, 138, 164, 255), width=1 * ss)
    d.line([(104 * ss, 213 * ss), (152 * ss, 213 * ss)], fill=(122, 234, 250, 255), width=3 * ss)
    d.line([(112 * ss, 230 * ss), (144 * ss, 230 * ss)], fill=(122, 234, 250, 200), width=2 * ss)
    # 高光
    d.arc([36 * ss, 36 * ss, 220 * ss, 220 * ss], 200, 250, fill=(200, 248, 255, 120), width=2 * ss)
    out = im.resize((64, 64), Image.LANCZOS)
    return out


WIND_PARTICLE_MODEL = {
    "textures": {"particle": f"{NS}:item/wind_turbine_icon"},
}


def wind_blockstates():
    base = {"variants": {f"facing={f}": {"model": f"{NS}:block/wind_turbine"} for f in
                         ("south", "east", "north", "west")}}
    part = {"variants": {"": {"model": f"{NS}:block/wind_turbine"}}}
    return base, part


BUILDERS = {
    "wind_turbine": build_wind,
    "solar_array": build_solar,
    "battery_bank": build_battery,
    "grid_relay": build_relay,
    "ability_developer": build_developer,
}


def main():
    for d in (GEO_DIR, ANIM_DIR, TEX_DIR, MODEL_DIR, STATE_DIR, BUILD):
        os.makedirs(d, exist_ok=True)
    atlas_preview = []
    for name, fn in BUILDERS.items():
        m = fn()
        # geo
        with open(os.path.join(GEO_DIR, name + ".geo.json"), "w", encoding="utf-8", newline="\n") as f:
            json.dump(m.geo_json(), f, ensure_ascii=False, indent="\t")
            f.write("\n")
        tex = m.texture()
        tex.save(os.path.join(TEX_DIR, name + ".png"))
        anim = {"format_version": "1.8.0", "animations": build_anim(name)}
        with open(os.path.join(ANIM_DIR, name + ".animation.json"), "w", encoding="utf-8", newline="\n") as f:
            json.dump(anim, f, ensure_ascii=False, indent="\t")
            f.write("\n")
        if name == "wind_turbine":
            # 五格高多块风机：物品用 64×64 全息徽标（item/generated），
            # 原版方块模型只保留 particle 贴图；世界渲染完全由 geo + BER 负责。
            item_dir = os.path.join(ASSETS, "textures", "item")
            os.makedirs(item_dir, exist_ok=True)
            make_wind_icon().save(os.path.join(item_dir, "wind_turbine_icon.png"))
            for fname, data in (("models/block/wind_turbine.json", WIND_PARTICLE_MODEL),
                                ("models/item/wind_turbine.json",
                                 {"parent": "minecraft:item/generated",
                                  "textures": {"layer0": f"{NS}:item/wind_turbine_icon"}})):
                with open(os.path.join(ASSETS, fname), "w", encoding="utf-8", newline="\n") as f:
                    json.dump(data, f, ensure_ascii=False, indent="\t")
                    f.write("\n")
            base_bs, part_bs = wind_blockstates()
            for fname, data in (("blockstates/wind_turbine.json", base_bs),
                                ("blockstates/wind_turbine_tower.json", part_bs),
                                ("blockstates/wind_turbine_top.json", part_bs)):
                with open(os.path.join(ASSETS, fname), "w", encoding="utf-8", newline="\n") as f:
                    json.dump(data, f, ensure_ascii=False, indent="\t")
                    f.write("\n")
            atlas_preview.append((name, tex))
            print(f"{name}: {len(m.cubes)} cubes, atlas {m.tex_size}, tall multi-block (5 high)")
            continue
        item = to_item_json(m)
        with open(os.path.join(MODEL_DIR, name + ".json"), "w", encoding="utf-8", newline="\n") as f:
            json.dump(item, f, ensure_ascii=False, indent="\t")
            f.write("\n")
        with open(os.path.join(STATE_DIR, name + ".json"), "w", encoding="utf-8", newline="\n") as f:
            json.dump(blockstate_json(name), f, ensure_ascii=False, indent="\t")
            f.write("\n")
        atlas_preview.append((name, tex))
        print(f"{name}: {len(m.cubes)} cubes, atlas {m.tex_size}, item elements {len(item['elements'])}")

    # atlas preview
    cell = 300
    sheet = Image.new("RGB", (cell * len(atlas_preview), cell + 26), (16, 22, 31))
    d = ImageDraw.Draw(sheet)
    for i, (name, tex) in enumerate(atlas_preview):
        im = tex.convert("RGB").resize((cell - 12, cell - 12), Image.NEAREST)
        sheet.paste(im, (i * cell + 6, 6))
        d.text((i * cell + 10, cell + 2), name, fill=(190, 216, 230))
    sheet.save(os.path.join(BUILD, "power-geo-atlases.png"))
    print("wrote atlas preview build/power-geo-atlases.png")


if __name__ == "__main__":
    main()
