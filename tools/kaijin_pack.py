# -*- coding: utf-8 -*-
"""怪人 / 怪物扩充：参考《一拳超人》的「怪人 / 怪人协会 / 灾害等级」设定。

生成：
  * 12 个敌人 JSON：每个 E–S 等阶各 1 个「怪人」+ 1 个「怪物」；
  * 6 个怪人的 64×64 humanoid Bedrock box-UV 图集皮肤；
  * 6 个怪物由 kaijin_models.py 生成独立 geo 模型 + 256×256 图集；
  * 2 个新阵营：kaijin（怪人结社「回廊」）、mutant（异变兽）；
  * 1 个新秘境：kaijin（怪人回廊，E→S 六波连战）；
  * build/kaijin-roster-sheet.png 验收拼图。

已有 10 个「失控觉醒者」敌人保持原样；旧派系仅补上对新阵营的敌对/中立关系。
"""
import json
import os
import random
import sys

from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATA = os.path.join(ROOT, "src", "main", "resources", "data", "dushiyineng")
TEX = os.path.join(ROOT, "src", "main", "resources", "assets", "dushiyineng", "textures", "npc", "geo")
BUILD = os.path.join(ROOT, "build")
ID = "dushiyineng:"

# ---------------------------------------------------------------------------
# 皮肤：经典 64×64 人形布局（与 rogue_*.png 同一 UV）。
# ---------------------------------------------------------------------------
HEAD_FRONT = (8, 8, 8, 8)
HEAD_TOP = (8, 0, 8, 8)
HEAD_BOTTOM = (16, 0, 8, 8)
HEAD_RIGHT = (0, 8, 8, 8)
HEAD_LEFT = (16, 8, 8, 8)
HEAD_BACK = (24, 8, 8, 8)
HEAD_LAYERS = [(32, 0, 32, 32), (40, 0, 32, 32), (48, 0, 32, 32), (56, 0, 32, 32),
               (32, 8, 32, 32), (40, 8, 32, 32), (48, 8, 32, 32), (56, 8, 32, 32)]
BODY_FRONT = (20, 20, 8, 12)
BODY_BACK = (32, 20, 8, 12)
BODY_RIGHT = (16, 20, 4, 12)
BODY_LEFT = (28, 20, 4, 12)
ARM_R_FRONT = (44, 20, 4, 12)
ARM_R_BACK = (52, 20, 4, 12)
ARM_R_RIGHT = (40, 20, 4, 12)
ARM_R_LEFT = (48, 20, 4, 12)
ARM_L_FRONT = (36, 52, 4, 12)
ARM_L_BACK = (44, 52, 4, 12)
ARM_L_RIGHT = (32, 52, 4, 12)
ARM_L_LEFT = (40, 52, 4, 12)
LEG_R_FRONT = (4, 20, 4, 12)
LEG_R_BACK = (12, 20, 4, 12)
LEG_R_RIGHT = (0, 20, 4, 12)
LEG_R_LEFT = (8, 20, 4, 12)
LEG_L_FRONT = (20, 52, 4, 12)
LEG_L_BACK = (28, 52, 4, 12)
LEG_L_RIGHT = (16, 52, 4, 12)
LEG_L_LEFT = (24, 52, 4, 12)


def rect(d, box, color):
    x, y, w, h = box
    d.rectangle([x, y, x + w - 1, y + h - 1], fill=color)


def shade(color, f):
    return tuple(max(0, min(255, int(c * f))) for c in color[:3]) + ((color[3] if len(color) > 3 else 255),)


def make_skin(spec):
    """spec: dict(base, dark, accent, eye, glow, pattern)."""
    base = spec["base"] + (255,)
    dark = spec["dark"] + (255,)
    accent = spec["accent"] + (255,)
    eye = spec["eye"] + (255,)
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    # 全体填充主色；左右侧稍暗
    for box in (HEAD_FRONT, HEAD_TOP, HEAD_BOTTOM, HEAD_BACK, BODY_FRONT, BODY_BACK,
                ARM_R_FRONT, ARM_R_BACK, ARM_L_FRONT, ARM_L_BACK, LEG_R_FRONT, LEG_R_BACK,
                LEG_L_FRONT, LEG_L_BACK):
        rect(d, box, base)
    for box in (HEAD_RIGHT, HEAD_LEFT, BODY_RIGHT, BODY_LEFT, ARM_R_RIGHT, ARM_R_LEFT,
                ARM_L_RIGHT, ARM_L_LEFT, LEG_R_RIGHT, LEG_R_LEFT, LEG_L_RIGHT, LEG_L_LEFT):
        rect(d, box, shade(base, 0.78))

    pattern = spec.get("pattern", "moth")

    if pattern == "moth":
        # 灯蛾：灰褐底、胸腹绒毛、翅纹与大黄复眼、触角纹
        rect(d, BODY_FRONT, dark)
        for y in range(21, 30, 2):
            d.line([(20, y), (27, y)], fill=shade(base, 1.25), width=1)
        rect(d, (22, 21, 4, 7), shade(base, 1.15))
        rect(d, (8, 10, 8, 4), dark)
        rect(d, (9, 11, 2, 2), eye)
        rect(d, (13, 11, 2, 2), eye)
        rect(d, (8, 8, 8, 2), accent)
        for x in (9, 13, 17):
            d.line([(x, 18), (x, 23)], fill=accent, width=1)
        for x in (40, 48, 32, 44):
            d.line([(x, 20), (x - 1, 31)], fill=shade(accent, 0.8), width=1)
        for x in (0, 8):
            d.line([(x, 20), (x, 31)], fill=dark, width=1)
        for x in (20, 24):
            d.line([(x, 52), (x, 63)], fill=dark, width=1)
    elif pattern == "rat":
        # 鼠王：灰黑毛、红色小眼、破布条、尾巴纹
        for y in range(20, 32, 2):
            d.line([(20, y), (27, y)], fill=dark, width=1)
        for y in range(20, 32, 2):
            d.line([(32, y), (39, y)], fill=shade(base, 0.85), width=1)
        d.rectangle([10, 11, 13, 13], fill=eye)
        d.rectangle([10, 11, 11, 11], fill=(255, 130, 110, 255))
        d.rectangle([14, 11, 16, 13], fill=(24, 20, 20, 255))
        d.polygon([(8, 8), (11, 8), (8, 11)], fill=accent)
        d.polygon([(15, 8), (15, 11), (12, 8)], fill=accent)
        for x in (44, 52, 36, 44):
            d.line([(x, 23), (x, 31)], fill=accent, width=1)
        for x in (4, 12, 20, 28):
            d.line([(x, 27), (x + 2, 31)], fill=dark, width=1)
    elif pattern == "jelly":
        # 静海水母：青紫半透明感、伞盖斑点与电缆纹
        rect(d, HEAD_TOP, shade(accent, 0.6))
        rect(d, HEAD_FRONT, shade(base, 0.9))
        for x, y in ((9, 9), (14, 9), (11, 13), (15, 14), (8, 14)):
            d.rectangle([x, y, x + 1, y + 1], fill=eye)
        for y in range(20, 32, 2):
            d.line([(22, y), (25, y)], fill=accent, width=2)
        for x in (44, 48, 36, 40):
            d.line([(x, 21), (x, 30)], fill=accent, width=1)
        for x in (4, 8, 20, 24):
            d.line([(x, 54), (x, 62)], fill=shade(eye, 0.8), width=1)
        for y in range(8, 16, 3):
            d.line([(0, y), (7, y)], fill=accent, width=1)
        for y in range(8, 16, 3):
            d.line([(16, y), (23, y)], fill=accent, width=1)
    elif pattern == "slug":
        # 下水道蛞蝓：橄榄绿软体、浅绿黏液斑、两只小触角眼
        rect(d, BODY_FRONT, shade(base, 1.12))
        for x, y in ((21, 22), (24, 25), (22, 28), (26, 29), (21, 31)):
            d.rectangle([x, y, x + 1, y + 1], fill=accent)
        d.rectangle([10, 12, 13, 14], fill=(212, 232, 158, 255))
        d.rectangle([10, 12, 10, 13], fill=(32, 40, 18, 255))
        d.rectangle([8, 8, 8, 11], fill=accent)
        d.rectangle([15, 8, 15, 11], fill=accent)
        for x in (44, 52, 36, 44):
            for y in (23, 27, 31):
                d.point((x, y), fill=accent)
        for x in (4, 12, 20, 28):
            for y in (56, 60):
                d.point((x + 1, y), fill=accent)
    elif pattern == "mantis":
        # 百目螳螂：祖母绿甲壳、镰臂亮线、复眼红斑
        rect(d, BODY_FRONT, shade(base, 0.8))
        for y in range(21, 31, 3):
            d.line([(20, y), (27, y)], fill=accent, width=1)
        for x, y in ((9, 9), (13, 9), (11, 12), (15, 13), (9, 14)):
            d.rectangle([x, y, x + 1, y + 1], fill=eye)
        d.rectangle([8, 8, 15, 8], fill=dark)
        for x in (44, 52, 36, 44):
            d.line([(x, 21), (x + 2, 29)], fill=accent, width=2)
            d.line([(x + 2, 29), (x, 24)], fill=eye, width=1)
        for x in (0, 8, 16):
            d.line([(x, 30), (x + 3, 20)], fill=accent, width=1)
        for x in (20, 24):
            d.line([(x, 53), (x, 63)], fill=accent, width=1)
    elif pattern == "barnacle":
        # 沉船藤壶：灰白钙壳、橘色孔口、壳缝
        for cx, cy in ((24, 24), (33, 27), (30, 37), (38, 24), (23, 41), (37, 43)):
            d.ellipse([cx - 2, cy - 2, cx + 2, cy + 2], fill=shade(base, 1.15), outline=dark)
            d.ellipse([cx - 1, cy - 1, cx + 1, cy + 1], outline=accent)
        for cx, cy in ((12, 12), (20, 14), (17, 9)):
            d.ellipse([cx - 1, cy - 1, cx + 1, cy + 1], fill=accent)
        d.polygon([(8, 8), (15, 8), (12, 10)], fill=dark)
        for x in (44, 52, 36, 44):
            d.line([(x, 22), (x + 1, 28)], fill=dark, width=1)
            d.rectangle([x + 1, 29, x + 2, 31], fill=accent)
        for x in (0, 8, 16, 24):
            d.point((x + 1, 55), fill=accent)
            d.point((x + 2, 58), fill=accent)
    elif pattern == "painter":
        # 回廊画师：紫袍、白面具、金漆飞溅
        rect(d, BODY_FRONT, (42, 30, 68, 255))
        rect(d, BODY_BACK, (32, 22, 54, 255))
        rect(d, HEAD_FRONT, (232, 226, 214, 255))
        rect(d, (10, 10, 4, 4), (20, 16, 24, 255))
        rect(d, (11, 11, 1, 1), eye)
        rect(d, (12, 11, 1, 1), eye)
        d.line([(8, 14), (15, 14)], fill=(120, 60, 80, 255), width=1)
        for x, y, r in ((23, 23, 2), (26, 28, 1), (21, 30, 1), (34, 25, 2), (38, 29, 1),
                        (30, 35, 2), (24, 38, 1)):
            d.ellipse([x - r, y - r, x + r, y + r], fill=accent)
        for x in (44, 52, 36, 44):
            d.line([(x, 20), (x, 31)], fill=accent, width=1)
            d.rectangle([x, 20, x, 21], fill=(232, 226, 214, 255))
        for x in (0, 8, 16):
            d.line([(x, 20), (x + 2, 31)], fill=accent, width=1)
        for x in (20, 24):
            d.line([(x, 52), (x, 63)], fill=(42, 30, 68, 255), width=2)
    elif pattern == "emberbug":
        # 熔核臭虫：炭黑甲、熔岩裂纹、橙色复眼、背部熔核
        rect(d, BODY_FRONT, (34, 30, 32, 255))
        rect(d, BODY_BACK, (28, 24, 26, 255))
        d.ellipse([30, 26, 41, 39], fill=(92, 28, 20, 255), outline=(255, 96, 32, 255))
        d.ellipse([33, 30, 38, 36], fill=(255, 138, 42, 255))
        d.ellipse([35, 32, 36, 34], fill=(255, 238, 180, 255))
        for pts in ([(22, 21), (25, 26), (22, 30)], [(26, 21), (24, 25)],
                    [(44, 21), (47, 27), (45, 31)], [(52, 22), (50, 26)],
                    [(36, 54), (38, 58), (35, 63)], [(44, 55), (42, 59)]):
            d.line(pts, fill=(255, 120, 38, 255), width=1)
        d.rectangle([9, 10, 13, 12], fill=(255, 142, 48, 255))
        d.rectangle([10, 11, 11, 11], fill=(40, 20, 12, 255))
        d.rectangle([8, 8, 15, 8], fill=(20, 16, 16, 255))
    elif pattern == "tailor":
        # 无面裁缝：藏蓝礼服、绯红衬里、金线、空白面具
        rect(d, BODY_FRONT, (22, 38, 78, 255))
        rect(d, BODY_BACK, (16, 28, 58, 255))
        rect(d, (23, 20, 2, 10), (188, 48, 62, 255))
        d.line([(20, 21), (27, 21)], fill=accent, width=1)
        d.line([(20, 30), (20, 31)], fill=accent, width=1)
        d.line([(27, 30), (27, 31)], fill=accent, width=1)
        rect(d, HEAD_FRONT, (232, 228, 216, 255))
        d.rectangle([10, 12, 12, 12], fill=(48, 38, 52, 255))
        d.rectangle([13, 12, 14, 12], fill=(48, 38, 52, 255))
        for x, y in ((9, 9), (14, 9), (9, 14), (14, 14), (11, 8), (12, 15)):
            d.point((x, y), fill=accent)
        for x in (44, 52, 36, 44):
            d.line([(x, 21), (x, 30)], fill=(188, 48, 62, 255), width=1)
            d.line([(x, 21), (x + 2, 21)], fill=accent, width=1)
        for x in (0, 8, 16):
            d.line([(x, 20), (x, 31)], fill=(16, 28, 58, 255), width=1)
        for x in (20, 24):
            d.line([(x, 53), (x, 62)], fill=accent, width=1)
    elif pattern == "dragonfly":
        # 天坠龙虱：蓝绿金属甲、金翅脉、大复眼
        rect(d, HEAD_FRONT, shade(base, 0.85))
        rect(d, (8, 9, 3, 2), eye)
        rect(d, (13, 9, 3, 2), eye)
        rect(d, (8, 8, 2, 1), (240, 232, 160, 255))
        d.line([(12, 10), (12, 15)], fill=dark, width=1)
        for y in range(21, 31, 2):
            d.line([(22, y), (25, y)], fill=accent, width=1)
        for x in (44, 52, 36, 44):
            d.polygon([(x, 20), (x + 4, 20), (x + 2, 28)], fill=accent)
            d.line([(x + 2, 21), (x + 2, 31)], fill=dark, width=1)
            d.polygon([(x, 29), (x + 4, 29), (x + 2, 33)], fill=shade(eye, 0.8))
        for x in (0, 8, 16):
            d.line([(x, 21), (x + 4, 28)], fill=accent, width=1)
        for x in (20, 24):
            d.line([(x, 53), (x, 58)], fill=accent, width=1)
            d.line([(x, 60), (x, 63)], fill=dark, width=1)
    elif pattern == "thousand":
        # 千面怪人：黑金戏服、多张白色面具碎片、紫眼
        rect(d, BODY_FRONT, (26, 22, 36, 255))
        rect(d, BODY_BACK, (20, 16, 28, 255))
        for x, y in ((20, 30), (22, 29), (26, 30), (24, 29)):
            d.rectangle([x, y, x + 2, y + 2], fill=accent)
        d.line([(23, 21), (27, 26), (22, 30)], fill=accent, width=1)
        for cx, cy in ((8, 12), (14, 8), (20, 12), (24, 16)):
            d.ellipse([cx - 2, cy - 2, cx + 2, cy + 2], fill=(242, 236, 220, 255))
            d.point((cx, cy), fill=(72, 46, 110, 255))
        rect(d, HEAD_FRONT, (42, 34, 58, 255))
        rect(d, (9, 10, 2, 2), eye)
        rect(d, (13, 10, 2, 2), eye)
        d.line([(10, 13), (13, 15), (15, 13)], fill=(230, 196, 110, 255), width=1)
        for x in (44, 52, 36, 44):
            d.line([(x, 21), (x, 31)], fill=(78, 58, 96, 255), width=2)
            d.point((x + 1, 24), fill=accent)
            d.point((x + 2, 28), fill=accent)
        for x in (0, 8, 16, 24):
            d.line([(x, 21), (x + 2, 30)], fill=(58, 42, 76, 255), width=1)
        for x in (20, 24):
            d.line([(x, 53), (x, 63)], fill=(20, 16, 28, 255), width=2)
            d.point((x + 1, 56), fill=accent)
    elif pattern == "whale":
        # 渊鲸：深海蓝背、浅色腹、旧航图发光刻痕、巨眼
        rect(d, HEAD_FRONT, (28, 58, 92, 255))
        rect(d, BODY_FRONT, (34, 70, 106, 255))
        rect(d, (20, 26, 8, 6), (150, 196, 204, 255))
        for y in range(26, 32, 2):
            d.line([(20, y), (27, y)], fill=(86, 126, 146, 255), width=1)
        d.ellipse([8, 9, 15, 15], fill=(172, 226, 224, 255))
        d.ellipse([10, 11, 13, 13], fill=(16, 42, 72, 255))
        d.point((10, 11), fill=(232, 250, 240, 255))
        d.line([(8, 9), (15, 8)], fill=(18, 42, 68, 255), width=1)
        d.line([(20, 22), (24, 24), (22, 27), (26, 29)], fill=(96, 224, 220, 255), width=1)
        d.line([(33, 24), (36, 27), (34, 30)], fill=(96, 224, 220, 255), width=1)
        for x in (44, 52, 36, 44):
            d.line([(x, 21), (x + 2, 30)], fill=(24, 46, 78, 255), width=1)
            d.point((x + 1, 25), fill=(120, 222, 220, 255))
        for x in (0, 8, 16, 24):
            d.point((x + 2, 23), fill=(16, 42, 72, 255))
            d.line([(x, 28), (x + 3, 31)], fill=(90, 140, 160, 255), width=1)
    elif pattern == "hat":
        pass

    # 通用：脚底/手心用稍深色
    rect(d, (4, 16, 4, 4), dark)
    rect(d, (8, 16, 4, 4), dark)
    rect(d, (20, 48, 4, 4), dark)
    rect(d, (24, 48, 4, 4), dark)
    rect(d, (44, 16, 4, 4), dark)
    rect(d, (48, 16, 4, 4), dark)
    rect(d, (36, 48, 4, 4), dark)
    rect(d, (40, 48, 4, 4), dark)
    return img


# ---------------------------------------------------------------------------
# 12 个 E–S 怪人 / 怪物
# ---------------------------------------------------------------------------
ENEMIES = [
    {
        "id": "kaijin_moth_e", "name": "霓虹灯蛾·E", "rank": "E", "category": "kaijin",
        "threat": "wolf", "xp": 9, "bounty": 1, "scale": 0.95,
        "hp": 56, "armor": 2, "damage": 6, "speed": 0.32, "follow": 24, "energy": 110,
        "interval": 65, "skills": ["basic_strike", "gale_slash"],
        "ai": {"preferred_distance": 2.8, "skill_weights": {"basic_strike": 3, "gale_slash": 2}},
        "drops": [("minecraft:emerald", 1, 2, 0.7), ("minecraft:iron_ingot", 1, 2, 0.3),
                  ("carbon_fiber", 1, 2, 0.3)],
        "skin": {"base": (92, 82, 74), "dark": (48, 42, 44), "accent": (242, 210, 120),
                 "eye": (250, 236, 150), "pattern": "moth"},
        "lore": "旧城区夜班工人在裂隙粉尘里与趋光灯下的蛾群纠缠、融合成的下级怪人。扑向霓虹灯下的人，翅膀落下发光的鳞粉。",
    },
    {
        "id": "beast_ratking_e", "name": "垃圾桶鼠王·E", "rank": "E", "category": "mutant",
        "threat": "wolf", "xp": 10, "bounty": 1, "scale": 0.92,
        "hp": 64, "armor": 3, "damage": 7, "speed": 0.33, "follow": 24, "energy": 120,
        "interval": 68, "skills": ["basic_strike", "brute_jab"],
        "ai": {"preferred_distance": 2.5, "skill_weights": {"basic_strike": 3, "brute_jab": 2}},
        "drops": [("minecraft:emerald", 1, 3, 0.75), ("minecraft:rotten_flesh", 1, 2, 0.5),
                  ("carbon_fiber", 1, 2, 0.35)],
        "skin": {"base": (78, 72, 66), "dark": (36, 32, 34), "accent": (150, 118, 96),
                 "eye": (255, 86, 72), "pattern": "rat"},
        "lore": "旧城后巷的废弃垃圾站里，几十只老鼠被裂隙渗出的异质黏合成一体；尾巴缠成一只会走的“王冠”。护食、怕光，只威胁得到拾荒者。",
    },
    {
        "id": "kaijin_jelly_d", "name": "静海水母·D", "rank": "D", "category": "kaijin",
        "threat": "tiger", "xp": 17, "bounty": 2, "scale": 1.0,
        "hp": 76, "armor": 4, "damage": 8, "speed": 0.31, "follow": 26, "energy": 200,
        "interval": 50, "skills": ["electric_arc", "sonic_ray"],
        "ai": {"preferred_distance": 9.0,
               "skill_weights": {"electric_arc": 3, "sonic_ray": 2},
               "skill_conditions": {"electric_arc": {"max_distance": 7.0}}},
        "drops": [("minecraft:emerald", 3, 6, 1.0), ("minecraft:iron_ingot", 2, 4, 0.45),
                  ("carbon_fiber", 1, 3, 0.4), ("suppressor_fiber", 1, 1, 0.15)],
        "skin": {"base": (68, 106, 140), "dark": (30, 48, 80), "accent": (112, 208, 226),
                 "eye": (238, 248, 255), "pattern": "jelly"},
        "lore": "涨潮时在废弃变电所里浮肿的维修工，下半身化成半透明伞盖。它借电缆里的残余电流发声，走过积水的人会听见自己的名字。",
    },
    {
        "id": "beast_slug_d", "name": "下水道蛞蝓·D", "rank": "D", "category": "mutant",
        "threat": "tiger", "xp": 18, "bounty": 2, "scale": 1.02,
        "hp": 92, "armor": 5, "damage": 9, "speed": 0.28, "follow": 26, "energy": 190,
        "interval": 54, "skills": ["brute_jab", "gale_slash"],
        "ai": {"preferred_distance": 2.8, "skill_weights": {"brute_jab": 3, "gale_slash": 2}},
        "drops": [("minecraft:emerald", 3, 5, 1.0), ("minecraft:iron_ingot", 1, 3, 0.4),
                  ("carbon_fiber", 1, 3, 0.45), ("esper_crystal", 1, 1, 0.15)],
        "skin": {"base": (98, 112, 66), "dark": (54, 64, 38), "accent": (184, 206, 112),
                 "eye": (232, 238, 176), "pattern": "slug"},
        "lore": "在下水道与排水沟的油脂层里长到犬只大小，外壳沾满腐蚀性黏液。它爬过的地方会泛起酸味和一层蓝绿色水光。",
    },
    {
        "id": "kaijin_mantis_c", "name": "百目螳螂·C", "rank": "C", "category": "kaijin",
        "threat": "demon", "xp": 31, "bounty": 5, "scale": 1.05,
        "hp": 132, "armor": 6, "damage": 13, "speed": 0.36, "follow": 30, "energy": 240,
        "interval": 45, "skills": ["gale_slash", "gale_step", "gale_flurry"],
        "ai": {"evade": True,
               "skill_weights": {"gale_slash": 4, "gale_step": 2, "gale_flurry": 3}},
        "drops": [("minecraft:emerald", 6, 10, 1.0), ("minecraft:diamond", 1, 1, 0.35),
                  ("suppressor_fiber", 1, 1, 0.45), ("esper_crystal", 1, 2, 0.5)],
        "skin": {"base": (58, 134, 88), "dark": (24, 64, 46), "accent": (132, 240, 152),
                 "eye": (255, 96, 140), "pattern": "mantis"},
        "lore": "一个被废弃舞台的刀片道具割伤后，在旧剧场里长出复眼与镰臂的怪人。它喜欢在灯架间无声地跳来跳去，一双镰臂收拢时像合十。",
    },
    {
        "id": "beast_barnacle_c", "name": "沉船藤壶·C", "rank": "C", "category": "mutant",
        "threat": "demon", "xp": 32, "bounty": 5, "scale": 1.08,
        "hp": 160, "armor": 8, "damage": 12, "speed": 0.26, "follow": 30, "energy": 320,
        "interval": 48, "skills": ["brute_slam", "gale_wall", "harden_shock", "gale_bind"],
        "ai": {"guard": True, "guard_ticks": 26, "guard_cooldown": 60, "preferred_distance": 3.5,
               "skill_weights": {"brute_slam": 3, "gale_wall": 3, "harden_shock": 2, "gale_bind": 2},
               "skill_conditions": {"brute_slam": {"max_distance": 5.0},
                                    "harden_shock": {"max_hp_ratio": 0.8}}},
        "drops": [("minecraft:emerald", 6, 9, 1.0), ("minecraft:diamond", 1, 1, 0.3),
                  ("memory_alloy", 1, 1, 0.25), ("esper_crystal", 1, 2, 0.45)],
        "skin": {"base": (142, 136, 128), "dark": (68, 64, 62), "accent": (242, 162, 86),
                 "eye": (250, 222, 162), "pattern": "barnacle"},
        "lore": "从潮汐湾沉船的龙骨上剥落、爬上岸的藤壶群。它们分泌的钙质连成厚壳，壳缝里透出橘色荧光。",
    },
    {
        "id": "kaijin_painter_b", "name": "回廊画师·B", "rank": "B", "category": "kaijin",
        "threat": "demon", "xp": 52, "bounty": 7, "scale": 1.08,
        "hp": 220, "armor": 11, "damage": 19, "speed": 0.30, "follow": 34, "energy": 380,
        "interval": 40, "skills": ["gravity_hammer", "brute_slam", "brute_quake"],
        "ai": {"guard": True, "guard_ticks": 24, "guard_cooldown": 55,
               "skill_weights": {"gravity_hammer": 3, "brute_slam": 2, "brute_quake": 2},
               "skill_conditions": {"brute_quake": {"max_hp_ratio": 0.6, "chance": 0.7}}},
        "drops": [("minecraft:emerald", 12, 18, 1.0), ("minecraft:diamond", 2, 3, 0.6),
                  ("memory_alloy", 1, 2, 0.5), ("esper_crystal", 1, 3, 0.6)],
        "skin": {"base": (86, 48, 122), "dark": (40, 22, 66), "accent": (242, 198, 96),
                 "eye": (226, 148, 255), "pattern": "painter"},
        "lore": "「回廊」招来的落选画师，在自己的作品里给自己画了一张不会老的脸。他挥笔时会把画布上的重力带到现实，走廊里的灯会一盏盏熄灭。",
    },
    {
        "id": "beast_emberbug_b", "name": "熔核臭虫·B", "rank": "B", "category": "mutant",
        "threat": "demon", "xp": 58, "bounty": 8, "scale": 1.16,
        "hp": 250, "armor": 14, "damage": 18, "speed": 0.27, "follow": 34, "energy": 460,
        "interval": 44, "skills": ["brute_slam", "brute_sweep", "gravity_hammer", "gravity_crush"],
        "ai": {"guard": True, "guard_ticks": 30, "guard_cooldown": 50,
               "skill_weights": {"brute_slam": 3, "brute_sweep": 3, "gravity_hammer": 2,
                                 "gravity_crush": 2},
               "skill_conditions": {"brute_sweep": {"max_distance": 6.0},
                                    "gravity_crush": {"max_hp_ratio": 0.8}}},
        "drops": [("minecraft:emerald", 12, 18, 1.0), ("minecraft:diamond", 2, 4, 0.55),
                  ("memory_alloy", 1, 2, 0.5), ("phase_shard", 1, 1, 0.35)],
        "skin": {"base": (58, 46, 44), "dark": (28, 22, 24), "accent": (255, 118, 36),
                 "eye": (255, 160, 54), "pattern": "emberbug"},
        "lore": "栖身于城市供热管网的甲虫群，吃下裂隙残渣后在背壳里结成一颗暗红“熔核”。被打碎时熔核会漏出高温浆液。",
    },
    {
        "id": "kaijin_tailor_a", "name": "无面裁缝·A", "rank": "A", "category": "kaijin",
        "threat": "dragon", "xp": 105, "bounty": 10, "scale": 1.10,
        "hp": 342, "armor": 15, "damage": 25, "speed": 0.34, "follow": 38, "energy": 720,
        "interval": 33, "skills": ["space_lance", "brute_rift", "shadow_blades", "shadow_step"],
        "ai": {"evade": True, "preferred_distance": 7.0,
               "skill_weights": {"space_lance": 4, "brute_rift": 3, "shadow_blades": 2,
                                 "shadow_step": 1},
               "skill_conditions": {"brute_rift": {"max_hp_ratio": 0.85, "chance": 0.6},
                                    "shadow_blades": {"max_distance": 5.0}}},
        "drops": [("minecraft:emerald", 18, 28, 1.0), ("minecraft:diamond", 3, 6, 0.7),
                  ("phase_shard", 1, 2, 0.6), ("zero_core", 1, 1, 0.12),
                  ("esper_crystal", 2, 4, 0.75), ("memory_alloy", 2, 3, 0.5)],
        "skin": {"base": (34, 56, 106), "dark": (16, 26, 58), "accent": (230, 190, 92),
                 "eye": (140, 186, 255), "pattern": "tailor"},
        "lore": "「回廊」里最沉默的干部。他从被遗弃的婚纱与校服里收集“脸”，再一针一线缝到客人身上。没人记得他原本长什么样——只记得他手里的金线从不打结。",
    },
    {
        "id": "beast_dragonfly_a", "name": "天坠龙虱·A", "rank": "A", "category": "mutant",
        "threat": "dragon", "xp": 96, "bounty": 11, "scale": 1.22,
        "hp": 338, "armor": 14, "damage": 24, "speed": 0.36, "follow": 38, "energy": 700,
        "interval": 34, "skills": ["gale_vacuum", "gale_wall", "gale_sweep", "gale_step"],
        "ai": {"evade": True, "preferred_distance": 6.0,
               "skill_weights": {"gale_vacuum": 4, "gale_wall": 2, "gale_sweep": 3, "gale_step": 1},
               "skill_conditions": {"gale_vacuum": {"max_hp_ratio": 0.8, "chance": 0.65}}},
        "drops": [("minecraft:emerald", 20, 30, 1.0), ("minecraft:diamond", 3, 5, 0.7),
                  ("phase_shard", 1, 2, 0.55), ("zero_core", 1, 1, 0.1),
                  ("esper_crystal", 2, 4, 0.7)],
        "skin": {"base": (34, 120, 128), "dark": (16, 56, 72), "accent": (238, 206, 112),
                 "eye": (160, 236, 214), "pattern": "dragonfly"},
        "lore": "写字楼玻璃幕墙外悬着的一只翼展数米的“蜻蜓”。它从高空俯冲时会把周围的空气抽干，再一口气吐下——玻璃和雨伞一起碎成细线。",
    },
    {
        "id": "kaijin_thousand_face_s", "name": "千面怪人·S", "rank": "S", "category": "kaijin",
        "threat": "god", "xp": 280, "bounty": 16, "scale": 1.18,
        "hp": 396, "armor": 19, "damage": 32, "speed": 0.32, "follow": 44, "energy": 820,
        "interval": 28, "skills": ["space_cut", "electric_storm", "gale_vacuum", "brute_rift"],
        "ai": {"guard": True, "guard_ticks": 24, "guard_cooldown": 60, "preferred_distance": 9.0,
               "skill_weights": {"space_cut": 4, "electric_storm": 3, "gale_vacuum": 2,
                                 "brute_rift": 2}},
        "drops": [("minecraft:emerald", 30, 45, 1.0), ("minecraft:diamond", 5, 8, 0.85),
                  ("zero_core", 1, 2, 0.55), ("phase_shard", 2, 3, 0.7),
                  ("esper_crystal", 2, 5, 0.9), ("memory_alloy", 3, 5, 0.7)],
        "skin": {"base": (42, 34, 58), "dark": (18, 14, 28), "accent": (230, 184, 92),
                 "eye": (176, 122, 255), "pattern": "thousand"},
        "lore": "怪人结社「回廊」的支配者，曾经是湾岸都心的一名替身演员。他把每个曾给自己一句差评的人的脸都收进“面具”，如今已能在一座城里同时演完所有人。传说只要还看得见他的第一张脸，就能找到他的真身。",
    },
    {
        "id": "beast_abyss_whale_s", "name": "渊鲸·S", "rank": "S", "category": "mutant",
        "threat": "god", "xp": 300, "bounty": 18, "scale": 1.35,
        "hp": 430, "armor": 20, "damage": 34, "speed": 0.30, "follow": 44, "energy": 860,
        "interval": 28, "skills": ["gale_vacuum", "electric_storm", "gale_wall", "gale_bind"],
        "ai": {"guard": True, "guard_ticks": 26, "guard_cooldown": 65, "preferred_distance": 8.0,
               "skill_weights": {"gale_vacuum": 3, "electric_storm": 3, "gale_wall": 2,
                                 "gale_bind": 2}},
        "drops": [("minecraft:emerald", 34, 50, 1.0), ("minecraft:diamond", 5, 8, 0.85),
                  ("zero_core", 1, 2, 0.6), ("phase_shard", 2, 3, 0.7),
                  ("esper_crystal", 3, 6, 0.95), ("memory_alloy", 3, 5, 0.75)],
        "skin": {"base": (32, 70, 108), "dark": (16, 36, 64), "accent": (92, 224, 220),
                 "eye": (190, 238, 234), "pattern": "whale"},
        "lore": "潮汐湾港区外海曾沉没的一条白鲸，被裂隙底的旧时代潜艇残骸刺穿后重新游回岸上。它的皮肤上刻满会发光的航图，鸣叫时整片港区的水雾都会倒流进它的呼吸孔。",
    },
]

FACTION_RELATIONS = {
    "bureau": "hostile", "school": "hostile", "civilian": "hostile",
    "black_market": "neutral", "wild": "hostile", "kaijin": "hostile", "mutant": "hostile",
}


# ---------------------------------------------------------------------------
# 怪人皮肤：按 humanoid.geo.json 的 Bedrock box-UV 图集绘制（不是玩家 64×64 皮肤布局）。
#   body uv(0,0) 8x12x4 / head uv(24,0) 8x8x8 / rarm uv(0,20) / larm uv(16,20)
#   rleg uv(32,20) / lleg uv(48,20)，每个 box 占 2*(w+d) × (h+d) 的展开图集。
# JujutsuCraft 的怪物/人形同样坚持「每个模型一套匹配的图集」；复用 humanoid geo 时
# 必须按它的 UV 画，不能套玩家皮肤布局。
# ---------------------------------------------------------------------------
KAIJIN_FACES = {
    "body_front": (4, 4, 8, 12), "body_back": (16, 4, 8, 12),
    "body_right": (0, 4, 4, 12), "body_left": (12, 4, 4, 12),
    "body_top": (4, 0, 8, 4), "body_bottom": (12, 0, 8, 4),
    "head_front": (32, 8, 8, 8), "head_back": (48, 8, 8, 8),
    "head_right": (24, 8, 8, 8), "head_left": (40, 8, 8, 8),
    "head_top": (32, 0, 8, 8), "head_bottom": (40, 0, 8, 8),
    "rarm_front": (4, 24, 4, 12), "rarm_back": (12, 24, 4, 12),
    "rarm_right": (0, 24, 4, 12), "rarm_left": (8, 24, 4, 12),
    "rarm_top": (4, 20, 4, 4), "rarm_bottom": (8, 20, 4, 4),
    "larm_front": (20, 24, 4, 12), "larm_back": (28, 24, 4, 12),
    "larm_right": (16, 24, 4, 12), "larm_left": (24, 24, 4, 12),
    "larm_top": (20, 20, 4, 4), "larm_bottom": (24, 20, 4, 4),
    "rleg_front": (36, 24, 4, 12), "rleg_back": (44, 24, 4, 12),
    "rleg_right": (32, 24, 4, 12), "rleg_left": (40, 24, 4, 12),
    "rleg_top": (36, 20, 4, 4), "rleg_bottom": (40, 20, 4, 4),
    "lleg_front": (52, 24, 4, 12), "lleg_back": (60, 24, 4, 12),
    "lleg_right": (48, 24, 4, 12), "lleg_left": (56, 24, 4, 12),
    "lleg_top": (52, 20, 4, 4), "lleg_bottom": (56, 20, 4, 4),
}


def make_kaijin_skin(spec):
    base = spec["base"] + (255,)
    dark = spec["dark"] + (255,)
    accent = spec["accent"] + (255,)
    eye = spec["eye"] + (255,)

    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    def r(name, color, box=None):
        x, y, w, h = KAIJIN_FACES[name]
        if box is not None:
            ox, oy, ow, oh = box
            x, y, w, h = x + ox, y + oy, ow, oh
        d.rectangle([x, y, x + w - 1, y + h - 1], fill=color)

    def dot(name, ox, oy, color, size=1):
        x, y, _, _ = KAIJIN_FACES[name]
        d.rectangle([x + ox, y + oy, x + ox + size - 1, y + oy + size - 1], fill=color)

    def hline(name, oy, color, ox=0, w=None):
        x, y, fw, fh = KAIJIN_FACES[name]
        d.line([(x + ox, y + oy), (x + ox + (w if w is not None else fw) - 1, y + oy)], fill=color, width=1)

    def vline(name, ox, color, oy=0, h=None):
        x, y, fw, fh = KAIJIN_FACES[name]
        d.line([(x + ox, y + oy), (x + ox, y + oy + (h if h is not None else fh) - 1)], fill=color, width=1)

    # 统一底色：正面/顶面用主色，背面/侧面略暗
    for n in ("body_front", "body_top", "head_top", "head_front", "head_right", "head_left",
              "head_bottom", "head_back", "body_bottom"):
        r(n, base)
    for n in ("body_back", "body_right", "body_left"):
        r(n, shade(base, 0.72))
    for n in ("rarm_front", "larm_front", "rleg_front", "lleg_front"):
        r(n, base)
    for n in ("rarm_back", "larm_back", "rleg_back", "lleg_back",
              "rarm_right", "larm_right", "rleg_right", "lleg_right",
              "rarm_left", "larm_left", "rleg_left", "lleg_left"):
        r(n, shade(base, 0.75))
    for n in ("rarm_top", "larm_top", "rleg_top", "lleg_top"):
        if n in KAIJIN_FACES:
            r(n, base)
    # 手臂/腿的顶端/底端在 geo 里也有 UV，但在图集里没有独立空白块：用相邻侧面颜色兜底。

    pattern = spec.get("pattern", "moth")

    if pattern == "moth":
        r("body_front", dark)
        for oy in range(1, 11, 2):
            hline("body_front", oy, shade(base, 1.22), ox=1, w=6)
        vline("rarm_front", 1, accent, 1, 10)
        vline("larm_front", 2, accent, 1, 10)
        r("head_front", base)
        r("head_front", dark, box=(0, 0, 8, 2))
        d.rectangle([33, 11, 34, 12], fill=eye)
        d.rectangle([37, 11, 38, 12], fill=eye)
        d.point((33, 11), fill=(255, 255, 236, 255))
        d.point((37, 11), fill=(255, 255, 236, 255))
        d.line([(34, 14), (36, 14)], fill=shade(accent, 0.8), width=1)
        for x in (32, 36, 39):
            vline("head_top", x - 32, accent, 5, 3)
        for oy in (2, 6, 10):
            hline("rleg_front", oy, dark, w=4)
            hline("lleg_front", oy, dark, w=4)
    elif pattern == "jelly":
        r("body_front", dark)
        for x, y, s in ((22, 6, 2), (25, 9, 2), (23, 12, 2), (27, 5, 1)):
            d.rectangle([x, y, x + s, y + s], fill=accent)
        r("head_front", shade(base, 0.82))
        for x, y in ((33, 10), (36, 10), (35, 13), (38, 12), (32, 13)):
            d.rectangle([x, y, x + 1, y + 1], fill=eye)
        for oy in (1, 6, 11):
            hline("rarm_front", oy, accent, w=4)
            hline("larm_front", oy, accent, w=4)
        for oy in (3, 9):
            hline("rleg_front", oy, accent, ox=1, w=2)
            hline("lleg_front", oy, accent, ox=1, w=2)
        for x in (0, 4):
            vline("head_right", x, accent, 2, 4)
        for x in (2, 6):
            vline("head_left", x, accent, 2, 4)
    elif pattern == "mantis":
        r("body_front", shade(base, 0.82))
        for oy in (1, 5, 9):
            hline("body_front", oy, accent, ox=1, w=6)
        r("head_front", shade(base, 0.88))
        for x, y in ((33, 10), (36, 10), (34, 12), (37, 12), (32, 13), (38, 14)):
            d.rectangle([x, y, x + 1, y + 1], fill=eye)
        # 镰臂亮线：右臂内缘、左臂内缘
        vline("rarm_front", 2, accent, 1, 11)
        vline("larm_front", 1, accent, 1, 11)
        for oy in (2, 7):
            hline("rarm_front", oy, eye, ox=1, w=2)
            hline("larm_front", oy, eye, ox=1, w=2)
        for x in (0, 7):
            vline("head_top", x, accent, 6, 2)
        vline("head_top", 4, eye, 5, 3)
        for oy in (4, 9):
            hline("rleg_front", oy, accent, w=4)
            hline("lleg_front", oy, accent, w=4)
    elif pattern == "painter":
        r("body_front", (42, 30, 68, 255))
        for x, y, s in ((22, 6, 2), (25, 10, 2), (23, 13, 1), (26, 14, 1)):
            d.rectangle([x, y, x + s, y + s], fill=accent)
        r("head_front", (232, 226, 214, 255))
        d.rectangle([33, 10, 35, 12], fill=(24, 18, 30, 255))
        d.rectangle([37, 10, 39, 12], fill=(24, 18, 30, 255))
        d.point((34, 11), fill=eye)
        d.point((38, 11), fill=eye)
        d.line([(34, 14), (36, 14), (38, 14)], fill=(150, 96, 110, 255), width=1)
        r("head_top", (42, 30, 68, 255))
        for x, y in ((33, 3), (37, 5), (41, 2)):
            d.rectangle([x, y, x + 1, y + 1], fill=accent)
        for oy in (2, 7):
            hline("rarm_front", oy, accent, w=4)
            hline("larm_front", oy, accent, w=4)
        hline("rleg_front", 0, accent, w=4)
        hline("lleg_front", 0, accent, w=4)
    elif pattern == "tailor":
        r("body_front", (22, 38, 78, 255))
        r("body_front", (188, 48, 62, 255), box=(3, 0, 2, 12))
        hline("body_front", 0, accent, w=8)
        dot("body_front", 1, 10, accent)
        dot("body_front", 6, 10, accent)
        r("head_front", (232, 228, 216, 255))
        d.rectangle([33, 11, 34, 12], fill=(48, 38, 52, 255))
        d.rectangle([37, 11, 39, 12], fill=(48, 38, 52, 255))
        for x, y in ((32, 8), (39, 8), (32, 15), (39, 15), (35, 8)):
            d.point((x, y), fill=accent)
        r("head_top", (16, 26, 58, 255))
        r("head_back", (16, 26, 58, 255))
        r("rarm_front", (188, 48, 62, 255))
        r("larm_front", (188, 48, 62, 255))
        hline("rarm_front", 0, accent, w=4)
        hline("larm_front", 0, accent, w=4)
        for oy in (1, 6, 11):
            hline("rleg_front", oy, accent, w=4)
            hline("lleg_front", oy, accent, w=4)
    elif pattern == "thousand":
        r("body_front", (26, 22, 36, 255))
        for x, y, s in ((21, 7, 2), (24, 9, 2), (22, 12, 2), (26, 6, 1)):
            d.rectangle([x, y, x + s, y + s], fill=accent)
        d.line([(23, 10), (26, 13), (22, 15)], fill=(230, 184, 92, 255), width=1)
        r("head_front", (42, 34, 58, 255))
        d.rectangle([33, 11, 34, 12], fill=eye)
        d.rectangle([37, 11, 38, 12], fill=eye)
        d.line([(34, 14), (35, 13), (36, 14), (37, 13)], fill=(230, 196, 110, 255), width=1)
        for x, y in ((33, 2), (36, 4), (39, 2), (34, 6)):
            d.rectangle([x, y, x + 2, y + 2], fill=(242, 236, 220, 255))
        for x, y in ((34, 3), (36, 5), (40, 3)):
            d.point((x, y), fill=eye)
        r("head_back", (20, 16, 28, 255))
        for x, y in ((49, 10), (52, 11), (50, 14)):
            d.rectangle([x, y, x + 2, y + 2], fill=(242, 236, 220, 255))
        for oy in (1, 5, 9):
            hline("rarm_front", oy, accent, ox=1, w=2)
            hline("larm_front", oy, accent, ox=1, w=2)
        for oy in (2, 7):
            hline("rleg_front", oy, accent, ox=1, w=2)
            hline("lleg_front", oy, accent, ox=1, w=2)

    # 深色靴底/袖口：增强人形的“站地感”
    for n in ("rarm_bottom", "larm_bottom", "rleg_bottom", "lleg_bottom"):
        if n in KAIJIN_FACES:
            r(n, dark)
    for n in ("rleg_front", "lleg_front", "rleg_back", "lleg_back", "rleg_right", "lleg_right",
              "rleg_left", "lleg_left"):
        x, y, w, h = KAIJIN_FACES[n]
        d.rectangle([x, y + 10, x + w - 1, y + 11], fill=dark)
    return img


def skill_ref(s):
    return s if s.startswith("dushiyineng:") else ID + s


def enemy_json(e):
    return {
        "name": e["name"],
        "rank": e["rank"],
        "factions": {"primary": e["category"], "members": [e["category"]],
                     "attitude_override": "hostile"},
        "stats": {"health": e["hp"], "armor": e["armor"], "damage": e["damage"],
                  "speed": e["speed"], "follow_range": e["follow"]},
        "energy": e["energy"],
        "energy_regen": 2.0,
        "skills": [skill_ref(s) for s in e["skills"]],
        "skill_interval": e["interval"],
        "ai": {k: ({skill_ref(kk): vv for kk, vv in v.items()}
                   if k == "skill_weights" else
                   ({skill_ref(kk): vv for kk, vv in v.items()} if k == "skill_conditions" else v))
               for k, v in e["ai"].items()},
        "model": {
            "type": "gecko",
            **({"model": ID + "geo/kaijin/" + e["id"] + ".geo.json"}
               if e["category"] == "mutant" else {}),
            "texture": "dushiyineng:textures/npc/geo/" + e["id"] + ".png",
            "scale": e["scale"],
        },
        "drops": [{"item": (it if ":" in it else ID + it), "min": lo, "max": hi, "chance": ch}
                  for it, lo, hi, ch in e["drops"]],
        "xp": e["xp"],
        "bounty_faction": "bureau",
        "bounty_rep": e["bounty"],
        "threat": e["threat"],
        "lore": e["lore"],
    }


def write_json(path, obj, indent="\t"):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as fh:
        json.dump(obj, fh, ensure_ascii=False, indent=indent)
        fh.write("\n")


def main():
    os.makedirs(BUILD, exist_ok=True)
    # 1) 怪人：humanoid geo 的 Bedrock 图集皮肤；怪物：由 kaijin_models 生成独立 geo + 图集
    for e in ENEMIES:
        if e["category"] == "kaijin":
            img = make_kaijin_skin(e["skin"])
            img.save(os.path.join(TEX, e["id"] + ".png"))

    from kaijin_models import generate_beasts
    generate_beasts(ROOT, ENEMIES, TEX)

    # 2) enemy definitions
    for e in ENEMIES:
        write_json(os.path.join(DATA, "enemy", e["id"] + ".json"), enemy_json(e))

    # 3) factions
    kaijin = {
        "display": "怪人结社「回廊」",
        "color": "B56BFF",
        "default_attitude": "hostile",
        "joinable": False,
        "hostile_below": -10,
        "friendly_at": 30,
        "relations": {k: v for k, v in FACTION_RELATIONS.items() if k != "kaijin"},
        "tags": ["kaijin", "monster", "anomaly"],
    }
    mutant = {
        "display": "异变兽",
        "color": "E08A48",
        "default_attitude": "hostile",
        "joinable": False,
        "hostile_below": -10,
        "friendly_at": 30,
        "relations": {k: v for k, v in FACTION_RELATIONS.items() if k != "mutant"},
        "tags": ["mutant", "monster", "anomaly"],
    }
    write_json(os.path.join(DATA, "faction", "kaijin.json"), kaijin)
    write_json(os.path.join(DATA, "faction", "mutant.json"), mutant)

    # 旧派系：补上对新阵营的关系；其余关系保持原样。
    for old in ("bureau", "school", "civilian", "black_market", "wild"):
        p = os.path.join(DATA, "faction", old + ".json")
        data = json.load(open(p, encoding="utf-8"))
        rel = data.get("relations", {})
        if old in ("bureau", "school", "civilian", "wild"):
            rel["kaijin"] = "hostile"
            rel["mutant"] = "hostile"
        else:
            rel.setdefault("kaijin", "neutral")
            rel.setdefault("mutant", "neutral")
        data["relations"] = rel
        write_json(p, data)

    # 4) new realm
    realm = {
        "name": "怪人回廊",
        "description": "六波连战：从狼级怪人到「千面」与「渊鲸」，E→S 逐级升温；A 级起可进入。",
        "min_assessed": 4,
        "duration_seconds": 360,
        "waves": [
            ["kaijin_moth_e", "beast_ratking_e", "kaijin_moth_e"],
            ["kaijin_jelly_d", "beast_slug_d", "beast_ratking_e"],
            ["kaijin_mantis_c", "beast_barnacle_c", "kaijin_moth_e"],
            ["kaijin_painter_b", "beast_emberbug_b", "beast_slug_d"],
            ["kaijin_tailor_a", "beast_dragonfly_a", "kaijin_mantis_c"],
            ["kaijin_thousand_face_s", "beast_abyss_whale_s"],
        ],
        "rewards": [
            {"item": "minecraft:emerald", "amount": 24},
            {"item": "minecraft:diamond", "amount": 6},
            {"item": "dushiyineng:esper_crystal", "amount": 6},
            {"item": "dushiyineng:memory_alloy", "amount": 3},
            {"item": "dushiyineng:phase_shard", "amount": 2},
            {"item": "dushiyineng:zero_core", "amount": 1},
        ],
        "grade_progress": 200.0,
        "attribute_points": 4,
        "cooldown_seconds": 180,
    }
    write_json(os.path.join(DATA, "realm", "kaijin.json"), realm)

    # 5) 怪人人形皮肤验收拼图（怪物独立模型的截图另存）
    cell = 96
    cols = 4
    rows = 2
    sheet = Image.new("RGBA", (cols * cell + 16, rows * (cell + 18) + 12), (18, 25, 36, 255))
    d = ImageDraw.Draw(sheet)
    humanoids = [e for e in ENEMIES if e["category"] == "kaijin"]
    for i, e in enumerate(humanoids):
        img = Image.open(os.path.join(TEX, e["id"] + ".png")).resize((cell, cell), Image.NEAREST)
        x = 8 + (i % cols) * cell
        y = 8 + (i // cols) * (cell + 18)
        sheet.alpha_composite(img, (x, y))
        d.text((x + 2, y + cell + 2), e["id"], fill=(190, 212, 232, 255))
    sheet.save(os.path.join(BUILD, "kaijin-humanoid-sheet.png"))
    print("wrote", len(ENEMIES), "enemies, 1 realm, 2 factions, 6 humanoid skins + 6 beast geo models")


if __name__ == "__main__":
    main()
