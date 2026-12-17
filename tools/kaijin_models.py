# -*- coding: utf-8 -*-
"""为 6 只「怪物」生成独立 GeckoLib geo 模型与 Bedrock box-UV 图集。

为什么不再复用 humanoid.geo.json：
  * JujutsuCraft 的怪物每个都有自己的 geo（159 个 geo）与匹配贴图，而不是把人类
    模型换张皮；人形角色也用专门的 biped/clothes 模型与三段动画控制器。
  * 我们原来的 12 只异常体全部套 humanoid geo，新画的皮肤却是「玩家 64×64 布局」，
    与 humanoid.geo.json 的 Bedrock box-UV 完全对不上 —— 这就是实机里怪物贴图错位的原因。

修正：
  * 6 个「怪人」继续用 humanoid.geo.json（人形），皮肤改按它的 box-UV 图集绘制
    （见 kaijin_pack.make_kaijin_skin）；
  * 6 个「怪物」改为各自独立的 geo 模型（鼠王 / 蛞蝓 / 藤壶蟹 / 熔核甲虫 / 龙虱 / 渊鲸），
    每只配有 256×256 的程序化图集；四肢骨骼沿用 right_arm/left_arm/right_leg/left_leg，
    这样 humanoid.animation.json 的 idle / walk / attack / cast / hurt / death 仍可直接驱动。

生成：assets/dushiyineng/geo/kaijin/<id>.geo.json + textures/npc/geo/<id>.png
"""
import json
import os
import random

from PIL import Image, ImageDraw

ID = "dushiyineng"


def shade(col, f):
    return tuple(max(0, min(255, int(c * f))) for c in col[:3]) + (255,)

# ---------------------------------------------------------------------------
# 通用 builder：积木 → 自动排 UV → 写 geo JSON + 画图集
# ---------------------------------------------------------------------------
class Beast:
    def __init__(self, name, palette, pattern, tex_size=256):
        self.name = name
        self.id = "geometry.dushiyineng." + name
        self.palette = palette
        self.pattern = pattern
        self.tex_size = tex_size
        self.bones = []
        self.bone_index = {}
        self.cubes = []
        self._bone("root", None, [0, 0, 0])

    def _bone(self, name, parent, pivot):
        if name in self.bone_index:
            return
        self.bone_index[name] = len(self.bones)
        self.bones.append({"name": name, "parent": parent, "pivot": pivot, "cubes": []})

    def cube(self, bone, origin, size, tone="body", marks=None, rotation=None, pivot=None,
             inflate=0.0, mirror=False, eyes=None):
        cube = {"bone": bone, "origin": list(origin), "size": list(size), "tone": tone,
                "marks": list(marks or []), "rotation": rotation, "pivot": pivot,
                "inflate": inflate, "mirror": mirror, "eyes": eyes or []}
        self.bones[self.bone_index[bone]]["cubes"].append(cube)
        self.cubes.append(cube)
        return cube

    def _pack(self):
        # shelf packing：按高度降序；每行之间留 1px，避免相邻 cube 的过滤串色。
        items = sorted(self.cubes, key=lambda c: -(c["size"][1] + c["size"][2]))
        x = y = row_h = 0
        T = self.tex_size
        for c in items:
            w, h, d = c["size"]
            cw, ch = 2 * (w + d), h + d
            if x + cw > T:
                x = 0
                y += row_h + 1
                row_h = 0
            if y + ch > T:
                raise RuntimeError(f"{self.name}: atlas {T} too small at cube {c['origin']} {c['size']}")
            c["uv"] = [x, y]
            x += cw + 1
            row_h = max(row_h, ch)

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

    def geo_json(self):
        self._pack()
        geo_bones = []
        for b in self.bones:
            cubes = []
            for c in b["cubes"]:
                out = {"origin": c["origin"], "size": c["size"], "uv": c["uv"]}
                if c["rotation"] is not None:
                    out["rotation"] = c["rotation"]
                if c["pivot"] is not None:
                    out["pivot"] = c["pivot"]
                if c["inflate"]:
                    out["inflate"] = c["inflate"]
                if c["mirror"]:
                    out["mirror"] = True
                cubes.append(out)
            block = {"name": b["name"], "pivot": b["pivot"]}
            if b["parent"] is not None:
                block["parent"] = b["parent"]
            if cubes:
                block["cubes"] = cubes
            geo_bones.append(block)
        height_units = max((c["origin"][1] + c["size"][1]) for c in self.cubes)
        return {
            "format_version": "1.12.0",
            "minecraft:geometry": [{
                "description": {
                    "identifier": self.id,
                    "texture_width": self.tex_size,
                    "texture_height": self.tex_size,
                    "visible_bounds_width": 8,
                    "visible_bounds_height": max(4, int(height_units / 8) + 2),
                    "visible_bounds_offset": [0, height_units / 16, 0],
                },
                "bones": geo_bones,
            }],
        }

    def texture(self):
        self._pack()
        pal = self.palette
        T = self.tex_size
        img = Image.new("RGBA", (T, T), (pal["base"][0] // 3, pal["base"][1] // 3, pal["base"][2] // 3, 255))
        d = ImageDraw.Draw(img)
        rng = random.Random(hash(self.name) & 0xFFFF)

        def tone(key):
            if key in pal:
                return pal[key] + (255,)
            return pal["base"] + (255,)

        def shade(col, f):
            return tuple(max(0, min(255, int(c * f))) for c in col[:3]) + (255,)

        for ci, c in enumerate(self.cubes):
            w, h, dep = c["size"]
            u, v = c["uv"]
            faces = self._faces(u, v, w, h, dep)
            base_col = tone(c["tone"])
            for fname, (fx, fy, fw, fh) in faces.items():
                if fw <= 0 or fh <= 0:
                    continue
                factor = {"top": 1.14, "front": 1.0, "back": 0.78, "left": 0.84,
                          "right": 0.84, "bottom": 0.62}.get(fname, 0.9)
                if c["tone"] == "eye" or c["tone"] == "glow":
                    factor = 1.0
                col = shade(base_col, factor)
                d.rectangle([fx, fy, fx + fw - 1, fy + fh - 1], fill=col)
                self._marks(d, fname, fx, fy, fw, fh, c, pal, rng)
                if fname == "top" and c["tone"] in ("body", "base"):
                    # 轻微高光
                    d.line([(fx, fy), (fx + fw - 1, fy)], fill=shade(col, 1.1), width=1)
            # eyes are specified in cube front-face coordinates (0,0 = top-left of front face)
            if c["eyes"]:
                fx, fy, fw, fh = faces["front"]
                for (ox, oy, ew, eh, ekey, pkey) in c["eyes"]:
                    col = tone(ekey)
                    d.rectangle([fx + ox, fy + oy, fx + ox + ew - 1, fy + oy + eh - 1], fill=col)
                    if pkey:
                        pcol = tone(pkey)
                        d.rectangle([fx + ox + ew // 3, fy + oy + eh // 3,
                                     fx + ox + ew - 1 - ew // 3, fy + oy + eh - 1 - eh // 3], fill=pcol)
        # 透明底的外侧保持深色；避免任何未覆盖 alpha=0 导致紫黑材质
        return img

    def _marks(self, d, fname, fx, fy, fw, fh, c, pal, rng):
        marks = c["marks"]
        if not marks:
            if c["tone"] == "eye":
                d.rectangle([fx + fw // 2 - 1, fy + fh // 2 - 1, fx + fw // 2, fy + fh // 2],
                            fill=(18, 18, 24, 255))
            return
        accent = pal.get("accent", pal["base"]) + (255,)
        dark = pal["dark"] + (255,)
        light = pal.get("light", pal["base"]) + (255,)
        eye = pal.get("eye", pal["accent"]) + (255,)

        def put(px, py, col):
            if fx <= px < fx + fw and fy <= py < fy + fh:
                d.point((px, py), fill=col)

        def rect(ox, oy, w, h, col):
            x0, y0 = fx + ox, fy + oy
            x1, y1 = min(fx + fw - 1, x0 + w - 1), min(fy + fh - 1, y0 + h - 1)
            if x1 >= x0 and y1 >= y0:
                d.rectangle([x0, y0, x1, y1], fill=col)

        if "fur" in marks or "spots" in marks:
            n = max(6, fw * fh // 14)
            for _ in range(n):
                put(fx + rng.randrange(fw), fy + rng.randrange(fh),
                    shade(light if rng.random() < 0.5 else dark, 1.0))
        if "bars" in marks:
            step = 3
            for oy in range(1, fh - 1, step):
                rect(0, oy, fw, 1, shade(dark, 1.05))
        if "rings" in marks:
            for cx, cy in ((fw // 2, fh // 2), (max(2, fw // 4), max(2, fh // 3)),
                           (fw - 3, fh - 4)):
                r = max(1, min(fw, fh) // 4)
                d.ellipse([fx + cx - r, fy + cy - r, fx + cx + r, fy + cy + r], outline=accent)
                d.ellipse([fx + cx - 1, fy + cy - 1, fx + cx + 1, fy + cy + 1], fill=dark)
        if "cracks" in marks:
            for i in range(2):
                x = fx + 1 + i * max(2, fw // 2)
                y = fy + 1
                pts = [(x, y)]
                for _ in range(max(2, fh // 3)):
                    x = min(fx + fw - 2, max(fx + 1, x + rng.choice((-1, 0, 1, 1))))
                    y = min(fy + fh - 2, y + 1)
                    pts.append((x, y))
                d.line(pts, fill=accent, width=1)
        if "maps" in marks:
            for _ in range(max(3, fw * fh // 42)):
                x, y = fx + rng.randrange(fw), fy + rng.randrange(fh)
                put(x, y, accent)
                if rng.random() < 0.4:
                    d.line([(x, y), (min(fx + fw - 1, x + 3), y)], fill=shade(accent, 0.75), width=1)
        if "barnacles" in marks:
            for _ in range(max(2, fw * fh // 55)):
                x, y = fx + rng.randrange(max(1, fw - 3)) + 1, fy + rng.randrange(max(1, fh - 3)) + 1
                d.ellipse([x - 2, y - 2, x + 2, y + 2], fill=light, outline=dark)
                d.ellipse([x - 1, y - 1, x + 1, y + 1], outline=accent)
        if "veins" in marks:
            for oy in range(3, fh - 1, 3):
                d.line([(fx + 1 + oy // 2, fy + oy), (fx + fw - 2, fy + oy - 2)], fill=accent, width=1)
            d.line([(fx + fw // 3, fy + 1), (fx + fw // 4, fy + fh - 1)], fill=light, width=1)
            d.line([(fx + fw * 2 // 3, fy + 1), (fx + fw * 3 // 4, fy + fh - 1)], fill=light, width=1)
        if "grooves" in marks:
            for oy in range(2, fh - 1, 3):
                d.line([(fx + 1, fy + oy), (fx + fw - 2, fy + oy)], fill=shade(light, 0.86), width=1)
        if "fins" in marks:
            for oy in range(1, fh, 3):
                d.line([(fx, fy + oy), (fx + fw - 1, fy + oy + 1)], fill=accent, width=1)
        if "glow" in marks:
            for oy in range(1, fh - 1, 2):
                x0 = fx + max(1, fw // 4)
                x1 = fx + fw - max(1, fw // 4)
                d.line([(x0, fy + oy), (x1, fy + oy)], fill=shade(accent, 1.1), width=1)
            rect(fw // 2 - 1, fh // 2 - 1, 3, 3, eye)
        if "pupil" in marks:
            d.rectangle([fx + fw // 2 - 1, fy + fh // 2 - 1, fx + fw // 2 + 1, fy + fh // 2 + 1], fill=dark)


# ---------------------------------------------------------------------------
# 6 只怪物
# ---------------------------------------------------------------------------
def _ratking():
    p = {"base": (72, 66, 62), "dark": (36, 32, 34), "accent": (160, 122, 98),
         "eye": (255, 86, 72), "light": (112, 102, 92)}
    b = Beast("beast_ratking_e", p, "rat")
    b._bone("body", "root", [0, 12, 0])
    b._bone("head", "body", [0, 13, -10])
    b._bone("crown", "head", [0, 17, -15])
    b._bone("tail", "body", [0, 8, 12])
    b._bone("right_arm", "body", [-7, 10, -6])
    b._bone("left_arm", "body", [7, 10, -6])
    b._bone("right_leg", "body", [-6, 10, 7])
    b._bone("left_leg", "body", [6, 10, 7])
    b.cube("body", [-7, 6, -10], [14, 9, 22], "body", ["fur"])
    b.cube("body", [-5, 6, -8], [10, 4, 17], "light", ["fur"])
    b.cube("body", [-8, 10, 2], [16, 6, 7], "dark", ["fur"])
    b.cube("head", [-6, 9, -21], [12, 8, 11], "body", ["fur"],
           eyes=[(2, 2, 2, 2, "eye", "dark"), (8, 2, 2, 2, "eye", "dark")])
    b.cube("head", [-3, 8, -26], [6, 4, 5], "dark", ["fur"])
    b.cube("head", [-1, 9, -27], [2, 2, 1], "eye")
    b.cube("head", [-5, 16, -20], [3, 4, 3], "dark")
    b.cube("head", [2, 16, -20], [3, 4, 3], "dark")
    b.cube("crown", [-4, 16, -17], [2, 5, 2], "accent")
    b.cube("crown", [2, 16, -17], [2, 5, 2], "accent")
    b.cube("crown", [-1, 16, -18], [2, 7, 2], "accent", ["glow"])
    b.cube("tail", [-2, 7, 12], [4, 4, 16], "body", ["bars"], rotation=[14, 0, 0], pivot=[0, 8, 12])
    b.cube("tail", [-2, 12, 25], [4, 3, 6], "accent", rotation=[20, 0, 0], pivot=[0, 8, 12])
    b.cube("right_arm", [-10, 0, -8], [3, 10, 4], "body", ["fur"])
    b.cube("left_arm", [7, 0, -8], [3, 10, 4], "body", ["fur"])
    b.cube("right_leg", [-8, 0, 6], [3, 10, 4], "dark", ["fur"])
    b.cube("left_leg", [5, 0, 6], [3, 10, 4], "dark", ["fur"])
    return b


def _slug():
    p = {"base": (96, 110, 72), "dark": (50, 60, 38), "accent": (184, 206, 112),
         "eye": (232, 238, 176), "light": (138, 150, 96), "glow": (204, 232, 128)}
    b = Beast("beast_slug_d", p, "slug")
    b._bone("body", "root", [0, 8, 0])
    b._bone("head", "body", [0, 10, -14])
    b._bone("tail", "body", [0, 8, 14])
    b._bone("right_arm", "body", [-4, 13, -16])
    b._bone("left_arm", "body", [4, 13, -16])
    b._bone("right_leg", "body", [-7, 4, 3])
    b._bone("left_leg", "body", [7, 4, 3])
    b.cube("body", [-7, 2, -14], [14, 10, 28], "body", ["spots"])
    b.cube("body", [-6, 1, -12], [12, 3, 24], "light", ["grooves"])
    b.cube("body", [-5, 11, -8], [10, 3, 14], "dark", ["spots"])
    b.cube("head", [-6, 4, -22], [12, 10, 10], "body", ["spots"],
           eyes=[(1, 3, 2, 2, "eye", "dark"), (9, 3, 2, 2, "eye", "dark")])
    b.cube("head", [-4, 3, -25], [8, 3, 4], "dark", ["spots"])
    b.cube("right_arm", [-5, 13, -18], [2, 7, 2], "accent")
    b.cube("right_arm", [-5.5, 20, -18.5], [3, 3, 3], "eye", ["pupil"])
    b.cube("left_arm", [3, 13, -18], [2, 7, 2], "accent")
    b.cube("left_arm", [3.5, 20, -18.5], [3, 3, 3], "eye", ["pupil"])
    b.cube("tail", [-4, 4, 14], [8, 6, 10], "body", ["spots"])
    b.cube("right_leg", [-9, 0, 1], [3, 4, 5], "dark")
    b.cube("left_leg", [6, 0, 1], [3, 4, 5], "dark")
    return b


def _barnacle():
    p = {"base": (140, 136, 130), "dark": (66, 62, 60), "accent": (242, 162, 86),
         "eye": (250, 222, 162), "light": (176, 170, 160)}
    b = Beast("beast_barnacle_c", p, "barnacle")
    b._bone("body", "root", [0, 12, 0])
    b._bone("head", "body", [0, 12, -9])
    b._bone("right_arm", "body", [-10, 13, -7])
    b._bone("left_arm", "body", [10, 13, -7])
    b._bone("right_leg", "body", [-8, 9, 6])
    b._bone("left_leg", "body", [8, 9, 6])
    b._bone("legs", "body", [0, 8, 0])
    b.cube("body", [-10, 7, -9], [20, 12, 22], "base", ["rings"])
    b.cube("body", [-8, 17, -5], [16, 4, 14], "light", ["rings"])
    b.cube("body", [-4, 20, -2], [5, 4, 5], "base", ["rings"])
    b.cube("body", [2, 20, 2], [4, 3, 4], "base", ["rings"])
    b.cube("body", [-7, 19, 4], [3, 3, 3], "accent")
    b.cube("body", [4, 19, -5], [3, 3, 3], "accent")
    b.cube("head", [-6, 8, -17], [12, 8, 8], "base", ["rings"],
           eyes=[(1, 2, 2, 2, "eye", "dark"), (5, 2, 2, 2, "eye", "dark"),
                 (2, 5, 2, 1, "eye", "dark"), (6, 5, 2, 1, "eye", "dark")])
    b.cube("head", [-5, 6, -19], [3, 3, 2], "accent")
    b.cube("head", [2, 6, -19], [3, 3, 2], "accent")
    b.cube("right_arm", [-15, 8, -11], [5, 6, 8], "base", ["rings"])
    b.cube("right_arm", [-17, 4, -17], [9, 5, 7], "dark", ["rings"])
    b.cube("right_arm", [-17, 4, -21], [4, 2, 4], "accent")
    b.cube("right_arm", [-12, 4, -22], [4, 2, 4], "accent")
    b.cube("left_arm", [10, 8, -11], [5, 6, 8], "base", ["rings"])
    b.cube("left_arm", [8, 4, -17], [9, 5, 7], "dark", ["rings"])
    b.cube("left_arm", [13, 4, -21], [4, 2, 4], "accent")
    b.cube("left_arm", [8, 4, -22], [4, 2, 4], "accent")
    b.cube("right_leg", [-11, 0, 4], [4, 9, 5], "dark")
    b.cube("left_leg", [7, 0, 4], [4, 9, 5], "dark")
    b.cube("legs", [-10, 0, -4], [3, 8, 4], "base", ["rings"])
    b.cube("legs", [7, 0, -4], [3, 8, 4], "base", ["rings"])
    return b


def _emberbug():
    p = {"base": (62, 48, 44), "dark": (30, 24, 26), "accent": (255, 118, 36),
         "eye": (255, 160, 54), "light": (100, 76, 66), "glow": (255, 206, 88)}
    b = Beast("beast_emberbug_b", p, "emberbug")
    b._bone("body", "root", [0, 11, 0])
    b._bone("head", "body", [0, 10, -10])
    b._bone("right_arm", "body", [-8, 8, -5])
    b._bone("left_arm", "body", [8, 8, -5])
    b._bone("right_leg", "body", [-8, 8, 8])
    b._bone("left_leg", "body", [8, 8, 8])
    b._bone("legs", "body", [0, 7, 1])
    b.cube("body", [-9, 6, -10], [18, 11, 24], "dark", ["cracks"])
    b.cube("body", [-8, 15, -6], [16, 4, 18], "base", ["cracks"])
    b.cube("body", [-4, 17, -3], [8, 5, 12], "glow", ["glow"])
    b.cube("body", [-10, 8, 3], [20, 5, 12], "base", ["cracks"])
    b.cube("head", [-6, 7, -18], [12, 8, 9], "dark", ["cracks"],
           eyes=[(1, 2, 2, 2, "eye", "dark"), (9, 2, 2, 2, "eye", "dark")])
    b.cube("head", [-2, 15, -23], [4, 7, 5], "accent", ["glow"], rotation=[-18, 0, 0])
    b.cube("head", [-6, 6, -20], [3, 3, 3], "accent")
    b.cube("head", [3, 6, -20], [3, 3, 3], "accent")
    b.cube("right_arm", [-11, 0, -8], [3, 9, 4], "dark", ["cracks"])
    b.cube("left_arm", [8, 0, -8], [3, 9, 4], "dark", ["cracks"])
    b.cube("right_leg", [-10, 0, 6], [3, 9, 4], "dark", ["cracks"])
    b.cube("left_leg", [7, 0, 6], [3, 9, 4], "dark", ["cracks"])
    b.cube("legs", [-10, 0, 0], [3, 8, 3], "base")
    b.cube("legs", [7, 0, 0], [3, 8, 3], "base")
    return b


def _dragonfly():
    p = {"base": (34, 120, 128), "dark": (16, 56, 72), "accent": (238, 206, 112),
         "eye": (160, 236, 214), "light": (84, 174, 174), "wing": (196, 238, 224)}
    b = Beast("beast_dragonfly_a", p, "dragonfly")
    b._bone("body", "root", [0, 16, 0])
    b._bone("head", "body", [0, 16, -8])
    b._bone("tail", "body", [0, 15, 10])
    b._bone("right_arm", "body", [-3, 17, -2])
    b._bone("left_arm", "body", [3, 17, -2])
    b._bone("right_leg", "body", [-3, 12, 6])
    b._bone("left_leg", "body", [3, 12, 6])
    b._bone("legs", "body", [0, 12, 0])
    b.cube("body", [-4, 12, -8], [8, 8, 18], "base", ["bars"])
    b.cube("body", [-3, 12, -8], [6, 7, 6], "dark", ["bars"])
    b.cube("head", [-6, 11, -18], [12, 10, 10], "base", ["spots"],
           eyes=[(1, 1, 4, 4, "eye", "dark"), (7, 1, 4, 4, "eye", "dark")])
    b.cube("head", [-6, 13, -19], [3, 4, 3], "eye", ["pupil"])
    b.cube("head", [3, 13, -19], [3, 4, 3], "eye", ["pupil"])
    b.cube("head", [-2, 10, -21], [4, 2, 3], "dark")
    b.cube("tail", [-3, 13, 10], [6, 6, 18], "base", ["bars"])
    b.cube("tail", [-2, 14, 27], [4, 4, 8], "dark", ["bars"])
    b.cube("right_arm", [-26, 17, -4], [22, 1, 10], "wing", ["veins"], rotation=[-8, 0, 6], pivot=[0, 17, -2])
    b.cube("right_arm", [-22, 17, 5], [18, 1, 8], "wing", ["veins"], rotation=[8, 0, -4], pivot=[0, 17, -2])
    b.cube("left_arm", [4, 17, -4], [22, 1, 10], "wing", ["veins"], rotation=[-8, 0, -6], pivot=[0, 17, -2])
    b.cube("left_arm", [4, 17, 5], [18, 1, 8], "wing", ["veins"], rotation=[8, 0, 4], pivot=[0, 17, -2])
    b.cube("right_leg", [-4, 4, 5], [2, 8, 2], "dark")
    b.cube("left_leg", [2, 4, 5], [2, 8, 2], "dark")
    b.cube("legs", [-5, 4, -2], [2, 7, 2], "dark")
    b.cube("legs", [3, 4, -2], [2, 7, 2], "dark")
    return b


def _whale():
    p = {"base": (34, 72, 108), "dark": (16, 36, 64), "accent": (92, 224, 220),
         "eye": (190, 238, 234), "light": (150, 196, 204), "belly": (170, 208, 212)}
    b = Beast("beast_abyss_whale_s", p, "whale")
    b._bone("body", "root", [0, 20, 0])
    b._bone("head", "body", [0, 20, -20])
    b._bone("tail", "body", [0, 20, 20])
    b._bone("right_arm", "body", [-13, 17, -2])
    b._bone("left_arm", "body", [13, 17, -2])
    b._bone("right_leg", "body", [-10, 13, 8])
    b._bone("left_leg", "body", [10, 13, 8])
    b.cube("body", [-13, 11, -20], [26, 19, 42], "base", ["barnacles", "maps"])
    b.cube("body", [-11, 8, -18], [22, 7, 38], "belly", ["grooves"])
    b.cube("body", [-2, 29, -2], [4, 8, 12], "dark", ["fins"])
    b.cube("head", [-11, 13, -36], [22, 17, 18], "base", ["maps", "barnacles"],
           eyes=[(2, 6, 4, 4, "eye", "dark"), (16, 6, 4, 4, "eye", "dark")])
    b.cube("head", [-9, 10, -35], [18, 5, 16], "belly", ["grooves"])
    b.cube("head", [-8, 10, -37], [4, 2, 2], "accent")
    b.cube("head", [4, 10, -37], [4, 2, 2], "accent")
    b.cube("right_arm", [-30, 13, -4], [17, 3, 12], "dark", ["fins"])
    b.cube("left_arm", [13, 13, -4], [17, 3, 12], "dark", ["fins"])
    b.cube("right_leg", [-16, 11, 8], [6, 2, 8], "dark", ["fins"])
    b.cube("left_leg", [10, 11, 8], [6, 2, 8], "dark", ["fins"])
    b.cube("tail", [-8, 16, 20], [16, 10, 14], "base", ["maps"])
    b.cube("tail", [-20, 18, 32], [16, 3, 12], "dark", ["fins"])
    b.cube("tail", [4, 18, 32], [16, 3, 12], "dark", ["fins"])
    return b


def generate_beasts(root, enemies, tex_dir):
    geo_dir = os.path.join(root, "src", "main", "resources", "assets", "dushiyineng", "geo", "kaijin")
    os.makedirs(geo_dir, exist_ok=True)
    builders = {
        "beast_ratking_e": _ratking,
        "beast_slug_d": _slug,
        "beast_barnacle_c": _barnacle,
        "beast_emberbug_b": _emberbug,
        "beast_dragonfly_a": _dragonfly,
        "beast_abyss_whale_s": _whale,
    }
    for e in enemies:
        if e["category"] != "mutant":
            continue
        b = builders[e["id"]]()
        with open(os.path.join(geo_dir, e["id"] + ".geo.json"), "w", encoding="utf-8", newline="\n") as fh:
            json.dump(b.geo_json(), fh, ensure_ascii=False, indent="\t")
            fh.write("\n")
        b.texture().save(os.path.join(tex_dir, e["id"] + ".png"))
    print("generated", len(builders), "beast geo models + textures ->", geo_dir)


if __name__ == "__main__":
    generate_beasts(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), [], "")
