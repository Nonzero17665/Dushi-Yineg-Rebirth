# -*- coding: utf-8 -*-
"""矢量操作 v4（S 级）—— 参考 AcademyCraft-Reborn 的 Accelerator 技能组重做。

背景：v3 的 7 个矢量技能（A 级、近身拳击 + 引力井/坍缩）只是"披着矢量皮的动能近战"，
既没有一方通行标志性的**反射**，也没有原作里 64 格矢量冲击、黑翼、等离子体这些表现。
本脚本把 `data/dushiyineng/ability/vector.json` 与 7 个技能整体替换为：

  vector_blast        E  矢量冲击   —— 24 格直线矢量炮（AC: vector_blast）
  vector_accel        D  矢量加速   —— 蓄力矢量冲刺（AC: vector_accel）
  dir_strike          C  导向踏击   —— 半径 8.5 环形动能冲击 + 地形破坏（AC: dir_strike）
  vector_deviation    B  矢量偏移   —— 开关型减速/减速场，削弱生物、拖慢投射物（AC: vector_deviation）
  vector_reflection   A  矢量反射   —— 开关型反射场：反弹伤害/投射物、过滤负面状态（AC: vector_reflection）
  black_wing          S  黑翼       —— 黑翼展开，360° 两段翼斩 + 大范围破坏（AC: black_wing）
  plasma_generation   S  等离子体   —— 按住 R 蓄力时头顶聚能 → 松手扔向视线目标 → 落点大爆炸（AC: plasma_generation）

另外：稀有度 A → **S**；旧 7 个技能的文件（skill/icon/animation/lang）一并清理，
存档迁移见 `core/VectorLegacyMigration`（同档位一一对应，v3 老玩家进度不丢）。

本脚本幂等，可重复运行。v3 的其它三系（原子崩坏 / 未元物质 / 心理掌握）仍由
`ability_pack_v3.py` 生成，本脚本不碰它们。
"""
import json
import math
import os
import sys

from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "tools"))

from skill_anims_v2 import _rel, write_anim  # noqa: E402
from skill_icons_v2 import S, base, glow_layer  # noqa: E402

DATA = os.path.join(ROOT, "src", "main", "resources", "data", "dushiyineng")
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "dushiyineng")
LANG = os.path.join(ASSETS, "lang")
ICON_DIR = os.path.join(ASSETS, "textures", "gui", "skill")
ANIM_DIR = os.path.join(ASSETS, "player_animations")
BUILD = os.path.join(ROOT, "build")

ABILITY_ID = "vector"
ABILITY_ZH = "矢量操作"
ABILITY_EN = "Vector Control"
PALETTE = ((255, 107, 82), (255, 228, 214))

# 旧 v3 技能 id：重做后文件要删干净（技能表按目录扫描，残留会变成幽灵技能）。
OLD_IDS = ["vector_impact", "vector_repel", "vector_charge", "vector_field",
           "vector_deflect", "vector_overdrive", "vector_collapse"]

# 新 7 技能。w/i/r = windup / impact_window / recovery（tick）。
SKILLS = [
    {
        "id": "vector_blast", "zh": "矢量冲击", "en": "Vector Blast", "tier": 0,
        "w": 4, "i": 3, "r": 8, "shape": "line", "range": 24.0, "angle": 30.0,
        "damage": 26.0, "cost": 36.0, "cooldown": 16, "knockback": 1.55, "launch": 0.22,
        "hitstop": 2, "fx": "vector", "pose": "push_both", "icon": "blast",
        "hit": {"id": "minecraft:slowness", "duration": 40, "amplifier": 1},
    },
    {
        "id": "vector_accel", "zh": "矢量加速", "en": "Vector Accel", "tier": 1,
        "w": 4, "i": 2, "r": 8, "shape": "forward_box", "range": 6.0, "angle": 90.0,
        "damage": 22.0, "cost": 40.0, "cooldown": 20, "knockback": 1.2, "launch": 0.15,
        "hitstop": 1, "fx": "vector", "pose": "dash", "icon": "accel",
        "motion": {"type": "dash", "distance": 8.0, "speed": 1.4, "during": "windup"},
        "iframe": 10,
        "hit": {"id": "minecraft:slowness", "duration": 30, "amplifier": 0},
    },
    {
        "id": "dir_strike", "zh": "导向踏击", "en": "Directed Stomp", "tier": 2,
        "w": 5, "i": 2, "r": 10, "shape": "forward_box", "range": 8.5, "angle": 360.0,
        "damage": 26.0, "cost": 46.0, "cooldown": 24, "knockback": 1.45, "launch": 0.5,
        "hitstop": 2, "fx": "vector", "pose": "leap", "icon": "stomp",
        "destruction": {"radius": 1.5, "hardness": 2.4, "crater": "cylinder", "debris": 0.7},
        "hit": {"id": "minecraft:slowness", "duration": 40, "amplifier": 1},
    },
    {
        "id": "vector_deviation", "zh": "矢量偏移", "en": "Vector Deviation", "tier": 3,
        "w": 3, "i": 2, "r": 6, "shape": "forward_box", "range": 8.0, "angle": 360.0,
        "damage": 0.0, "cost": 0.0, "cooldown": 8, "knockback": 0.0, "launch": 0.0,
        "fx": "vector", "pose": "gather", "icon": "deviation",
        "vector_deviation": True,
    },
    {
        "id": "vector_reflection", "zh": "矢量反射", "en": "Vector Reflection", "tier": 4,
        "w": 3, "i": 2, "r": 6, "shape": "forward_box", "range": 4.0, "angle": 360.0,
        "damage": 0.0, "cost": 0.0, "cooldown": 8, "knockback": 0.0, "launch": 0.0,
        "fx": "vector", "pose": "guard", "icon": "reflection",
        "vector_reflection": True,
    },
    {
        "id": "black_wing", "zh": "黑翼", "en": "Black Wing", "tier": 5,
        "w": 8, "i": 6, "r": 14, "shape": "forward_box", "range": 10.0, "angle": 360.0,
        "damage": 30.0, "cost": 120.0, "cooldown": 60, "knockback": 2.0, "launch": 1.05,
        "hitstop": 3, "fx": "vector", "pose": "sweep", "icon": "black_wing",
        "hit_ticks": [0, 3],
        "destruction": {"radius": 2.2, "hardness": 2.8, "crater": "sphere", "debris": 0.8},
        "hit": {"id": "minecraft:slowness", "duration": 60, "amplifier": 2},
    },
    {
        # 等离子体（v4.2）：走本模组既有的「按住 R 蓄力三档」体系 —— 蓄力期间客户端在头顶上空聚核心
        # （PlasmaChargeFx，随蓄力比例长大）；松手后只有 4 tick 出手前摇，命中帧把核心「扔」向
        # 视线目标（range=32 是瞄准射线长度），落点由 PlasmaStrike 爆炸（伤害半径 10）。
        "id": "plasma_generation", "zh": "等离子体", "en": "Plasma Generation", "tier": 5,
        "w": 4, "i": 2, "r": 16, "shape": "forward_box", "range": 32.0, "angle": 360.0,
        "damage": 78.0, "cost": 150.0, "cooldown": 85, "knockback": 1.8, "launch": 1.3,
        "hitstop": 4, "fx": "vector", "pose": "explode", "icon": "plasma",
        "destruction": {"radius": 3.0, "hardness": 3.2, "crater": "sphere", "debris": 0.9},
        "hit": {"id": "minecraft:weakness", "duration": 100, "amplifier": 2},
    },
]


# ---------------------------------------------------------------------------
# 7 个新图标（64×64 画布 → 16×16；与 v3 图标同一套深色玻璃底 + 发光符号）
# ---------------------------------------------------------------------------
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

        if name == "blast":
            # 风眼冲击：左侧收束环 → 右侧贯通的矢量轴线
            for i, r in enumerate((20, 13, 6)):
                d.arc([22 - r, 32 - r, 22 + r, 32 + r], -62, 62, fill=c, width=max(2, w - i))
            ln([(26, 32), (56, 32)], w + 1)
            d.polygon([(58, 32), (47, 25), (47, 39)], fill=c)
            ln([(34, 20), (44, 20)], max(2, w - 2))
            ln([(34, 44), (44, 44)], max(2, w - 2))
        elif name == "accel":
            # 三连加速箭头 + 速度线
            for x in (18, 30, 42):
                ln([(x, 18), (x + 12, 32), (x, 46)], w + 1)
            ln([(8, 26), (15, 26)], max(2, w - 2))
            ln([(6, 38), (15, 38)], max(2, w - 2))
            dot(54, 32, 4)
        elif name == "stomp":
            # 向下踏击：上方箭头 + 地面爆开的同心弧
            ln([(32, 8), (32, 28)], w)
            d.polygon([(32, 30), (22, 17), (42, 17)], fill=c)
            for r in (14, 24, 34):
                d.arc([32 - r, 46 - r, 32 + r, 46 + r], 20, 160, fill=c, width=max(2, w - 1))
            ln([(8, 48), (56, 48)], max(2, w - 2))
        elif name == "deviation":
            # 向内收束的偏移场：三圈环 + 四向内箭头
            for r in (10, 20, 30):
                d.ellipse([32 - r, 32 - r, 32 + r, 32 + r], outline=c, width=max(2, w - 2))
            for dx, dy in ((0, -1), (0, 1), (-1, 0), (1, 0)):
                tx, ty = 32 + dx * 24, 32 + dy * 24
                bx, by = 32 + dx * 14, 32 + dy * 14
                px, py = -dy, dx
                d.polygon([(tx, ty), (bx + px * 5, by + py * 5), (bx - px * 5, by - py * 5)], fill=c)
            dot(32, 32, 4)
        elif name == "reflection":
            # 六边反射盾 + 折返箭头
            d.polygon([(32, 9), (48, 18), (48, 38), (32, 48), (16, 38), (16, 18)],
                      outline=c, width=max(2, w - 2))
            ln([(8, 44), (22, 34), (30, 34)], w + 1)
            ln([(30, 34), (52, 22)], w + 1)
            d.polygon([(55, 20), (43, 21), (50, 31)], fill=c)
            dot(32, 33, 4)
        elif name == "black_wing":
            # 一对张开的黑翼：中脊 + 五片羽刃
            ln([(32, 54), (32, 26)], w + 1)
            for i in range(5):
                y = 20 + i * 7
                ln([(32, 30 + i * 4), (10 + i * 2, y)], max(2, w - 1))
                ln([(32, 30 + i * 4), (54 - i * 2, y)], max(2, w - 1))
            dia(32, 24, 4, 6)
            dot(32, 54, 4)
        elif name == "plasma":
            # 等离子球：核心 + 椭圆电子轨道 + 放射弧
            for r, ry in ((22, 9), (10, 22)):
                d.ellipse([32 - r, 32 - ry, 32 + r, 32 + ry], outline=c, width=max(2, w - 2))
            dot(32, 32, 7)
            for a in range(0, 360, 45):
                x0 = 32 + 25 * math.cos(math.radians(a))
                y0 = 32 + 25 * math.sin(math.radians(a))
                x1 = 32 + 30 * math.cos(math.radians(a))
                y1 = 32 + 30 * math.sin(math.radians(a))
                ln([(x0, y0), (x1, y1)], max(2, w - 2))
        return fn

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


# ---------------------------------------------------------------------------
def build_skill_json(sk):
    out = {
        "windup": sk["w"], "impact_window": sk["i"], "recovery": sk["r"],
        "shape": sk["shape"], "range": float(sk["range"]), "angle": float(sk["angle"]),
        "damage": float(sk["damage"]), "cost": float(sk["cost"]), "cooldown": int(sk["cooldown"]),
        "knockback": float(sk["knockback"]), "launch": float(sk["launch"]), "fx": sk["fx"],
    }
    # 矢量偏移 / 矢量反射是开关型场：和空间系 swap / 阴影域一样按技能 id 触发
    # （见 SkillCaster.startSegment 的 VectorFieldService 分支），不额外占 SkillType 字段。
    if "iframe" in sk:
        out["iframe"] = sk["iframe"]
    if "hitstop" in sk:
        out["hitstop"] = int(sk["hitstop"])
    if "motion" in sk:
        out["motion"] = dict(sk["motion"])
    if "destruction" in sk:
        out["destruction"] = dict(sk["destruction"])
    if "hit_ticks" in sk:
        out["hit_ticks"] = list(sk["hit_ticks"])
    eff = {}
    if "self" in sk:
        eff["self"] = dict(sk["self"])
    if "hit" in sk:
        eff["hit"] = dict(sk["hit"])
    if eff:
        out["effects"] = eff
    out["animations"] = ["dushiyineng:" + sk["id"]]
    return out


def main():
    from ability_pack_v3 import POSES  # 复用同一套姿态定义

    skill_dir = os.path.join(DATA, "skill")
    os.makedirs(skill_dir, exist_ok=True)
    os.makedirs(ICON_DIR, exist_ok=True)
    os.makedirs(ANIM_DIR, exist_ok=True)

    # 1) 清掉旧 v3 矢量技能的全部产物
    for old in OLD_IDS:
        for path in (os.path.join(skill_dir, old + ".json"),
                     os.path.join(ICON_DIR, old + ".png"),
                     os.path.join(ANIM_DIR, old + ".json")):
            if os.path.exists(path):
                os.remove(path)
                print("removed", os.path.relpath(path, ROOT))

    # 2) 能力表：稀有度 A → S，7 个新技能
    unlocks = {}
    starters = []
    for sk in SKILLS:
        if sk["tier"] == 0:
            starters.append("dushiyineng:" + sk["id"])
        else:
            unlocks.setdefault(str(sk["tier"]), []).append("dushiyineng:" + sk["id"])
    ability_json = {"rarity": "s", "skills": starters,
                    "unlocks": {k: unlocks[k] for k in sorted(unlocks)}}
    with open(os.path.join(DATA, "ability", ABILITY_ID + ".json"), "w", encoding="utf-8") as fh:
        json.dump(ability_json, fh, ensure_ascii=False, indent="\t")
        fh.write("\n")

    # 3) 技能 JSON + 释放动作
    for sk in SKILLS:
        with open(os.path.join(skill_dir, sk["id"] + ".json"), "w", encoding="utf-8") as fh:
            json.dump(build_skill_json(sk), fh, ensure_ascii=False, indent="\t")
            fh.write("\n")
        write_anim(*_rel(sk["id"], sk["w"], sk["i"], sk["r"], POSES[sk["pose"]]))

    # 4) 图标
    for sk in SKILLS:
        make_icon(sk["icon"], PALETTE[0], PALETTE[1]).save(os.path.join(ICON_DIR, sk["id"] + ".png"))
    # 验收拼图（1 行 × 7）
    cell = 72
    sheet = Image.new("RGBA", (7 * cell + 12, cell + 12), (20, 30, 42, 255))
    for i, sk in enumerate(SKILLS):
        im = Image.open(os.path.join(ICON_DIR, sk["id"] + ".png")).resize((64, 64), Image.NEAREST)
        sheet.alpha_composite(im, (8 + i * cell, 8))
    os.makedirs(BUILD, exist_ok=True)
    sheet.save(os.path.join(BUILD, "skill-icons-v4-vector-sheet.png"))

    # 5) lang：删旧 key、写新 key
    old_keys = ["skill.dushiyineng." + old for old in OLD_IDS]
    for lang, key in (("zh_cn.json", "zh"), ("en_us.json", "en")):
        path = os.path.join(LANG, lang)
        data = json.load(open(path, encoding="utf-8"))
        for k in old_keys:
            data.pop(k, None)
        data["ability.dushiyineng." + ABILITY_ID] = ABILITY_ZH if key == "zh" else ABILITY_EN
        for sk in SKILLS:
            data["skill.dushiyineng." + sk["id"]] = sk[key]
        with open(path, "w", encoding="utf-8", newline="\n") as fh:
            json.dump(data, fh, ensure_ascii=False, indent=2)
            fh.write("\n")

    print("vector v4: rarity=s skills=%d chargeable=%d" % (
        len(SKILLS), sum(1 for sk in SKILLS if sk["damage"] > 0)))


if __name__ == "__main__":
    main()
