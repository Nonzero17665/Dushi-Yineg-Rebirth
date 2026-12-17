# -*- coding: utf-8 -*-
"""异能扩充 v3：参考 AcademyCraft-Reborn，新增 4 个本源 × 7 个主动技能。

来源与选型见 design/ability-expansion-v3.md：
  * vector      矢量操作（A） —— 冲击、斥力、突进、矢量井、偏转、过载、坍缩
  * meltdowner  原子崩坏（S） —— 高速电子束、散射、熔穿、光盾、波形炮、解离、临界熔毁
  * darkmatter  未元物质（B） —— 切割、枪刺、绽放、修补、照射、六翼崩落、蚀界
  * mentalout   心理掌握（A） —— 探针、威压、呆然、感官扭曲、提线木偶、心智崩坏、全知镇压

本脚本是幂等的：生成 4 个 ability JSON、28 个 skill JSON、28 个技能图标、32 个
player_animations（4 个蓄力姿态 + 28 个释放动作）、以及 zh_cn / en_us 的 32 条名称。
不改动已有 9 个本源的任何文件。
"""
import json
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "tools"))

from skill_anims_v2 import _rel, _stance, write_anim  # noqa: E402
from skill_icons_v3 import generate_icons  # noqa: E402

DATA = os.path.join(ROOT, "src", "main", "resources", "data", "dushiyineng")
LANG = os.path.join(ROOT, "src", "main", "resources", "assets", "dushiyineng", "lang")

# ---------------------------------------------------------------------------
# 26 个释放动作姿态（a=起手, b=命中峰值, c=收势）；e 归位由 _rel 自动补。
# 只列有旋转的骨骼；未列出的骨骼回到中立。
# ---------------------------------------------------------------------------
POSES = {
    # 右拳直冲：拧肩收臂 → 送肩贯通 → 缓收
    "punch_r": {
        "a": {"body": [8, 24, 0], "torso": [6, 16, 0], "head": [-4, -10, 0],
              "right_arm": [-52, -34, 28], "left_arm": [-58, 26, -30],
              "right_leg": [8, 8, 0], "left_leg": [-8, -8, 0]},
        "b": {"body": [10, -20, 0], "torso": [8, -14, 0], "head": [-6, 6, 0],
              "right_arm": [-102, -8, 4], "left_arm": [-48, 18, -22],
              "right_leg": [-14, 6, 0], "left_leg": [12, -6, 0]},
        "c": {"body": [5, -8, 0], "torso": [4, -5, 0], "head": [-3, 2, 0],
              "right_arm": [-78, -14, 8], "left_arm": [-38, 10, -14],
              "right_leg": [-6, 2, 0], "left_leg": [6, -2, 0]},
    },
    # 双掌向前推出 / 张开：合掌蓄力 → 前推 → 回落
    "push_both": {
        "a": {"body": [-4, 8, 0], "torso": [-2, 4, 0], "head": [2, -2, 0],
              "right_arm": [-52, -24, 36], "left_arm": [-52, 24, -36],
              "right_leg": [-8, 4, 0], "left_leg": [8, -4, 0]},
        "b": {"body": [10, -4, 0], "torso": [8, -2, 0], "head": [-6, 0, 0],
              "right_arm": [-96, -8, 8], "left_arm": [-96, 8, -8],
              "right_leg": [-14, 4, 0], "left_leg": [14, -4, 0]},
        "c": {"body": [6, -2, 0], "torso": [5, -1, 0], "head": [-3, 0, 0],
              "right_arm": [-84, -4, 4], "left_arm": [-84, 4, -4],
              "right_leg": [-5, 2, 0], "left_leg": [6, -2, 0]},
    },
    # 前冲突进：压低重心、后腿蹬直、前臂探出 → 余势前倾
    "dash": {
        "a": {"body": [24, 8, 0], "torso": [12, 6, 0], "head": [-16, -4, 0],
              "right_arm": [-48, 4, 12], "left_arm": [42, 0, -14],
              "right_leg": [-30, 6, 0], "left_leg": [28, -6, 0]},
        "b": {"body": [34, -8, 0], "torso": [16, -4, 0], "head": [-22, 2, 0],
              "right_arm": [-92, -10, 4], "left_arm": [54, 0, -16],
              "right_leg": [-42, 4, 0], "left_leg": [38, -4, 0]},
        "c": {"body": [16, -2, 0], "torso": [8, 0, 0], "head": [-10, 0, 0],
              "right_arm": [-72, -6, 8], "left_arm": [26, 0, -10],
              "right_leg": [-16, 2, 0], "left_leg": [16, -2, 0]},
    },
    # 双臂交叉护在身前 → 向外撑开光盾
    "guard": {
        "a": {"body": [12, 0, 0], "torso": [8, 0, 0], "head": [-6, 0, 0],
              "right_arm": [-88, -34, -24], "left_arm": [-88, 34, 24],
              "right_leg": [-14, 10, 0], "left_leg": [-14, -10, 0]},
        "b": {"body": [-2, 0, 0], "torso": [-2, 0, 0], "head": [2, 0, 0],
              "right_arm": [-80, -10, 38], "left_arm": [-80, 10, -38],
              "right_leg": [-10, 12, 0], "left_leg": [-10, -12, 0]},
        "c": {"body": [6, 0, 0], "torso": [4, 0, 0], "head": [-2, 0, 0],
              "right_arm": [-64, -22, 24], "left_arm": [-64, 22, -24],
              "right_leg": [-6, 8, 0], "left_leg": [-6, -8, 0]},
    },
    # 双手拢在胸前聚拢 → 向两侧/上方展开
    "gather": {
        "a": {"body": [10, 0, 0], "torso": [8, 0, 0], "head": [4, 0, 0],
              "right_arm": [-62, -20, 34], "left_arm": [-62, 20, -34],
              "right_leg": [-12, 8, 0], "left_leg": [-12, -8, 0]},
        "b": {"body": [-4, 0, 0], "torso": [-4, 0, 0], "head": [-8, 0, 0],
              "right_arm": [-128, -22, 48], "left_arm": [-128, 22, -48],
              "right_leg": [0, 10, 0], "left_leg": [0, -10, 0]},
        "c": {"body": [4, 0, 0], "torso": [2, 0, 0], "head": [-2, 0, 0],
              "right_arm": [-86, -18, 34], "left_arm": [-86, 18, -34],
              "right_leg": [-4, 6, 0], "left_leg": [-4, -6, 0]},
    },
    # 双臂画圆、躯干旋转 → 收束成一点（领域 / 坍缩）
    "vortex": {
        "a": {"body": [6, 26, 0], "torso": [4, 18, 0], "head": [-2, -12, 0],
              "right_arm": [-70, -44, 42], "left_arm": [-40, 28, -44],
              "right_leg": [8, 10, 0], "left_leg": [-8, -10, 0]},
        "b": {"body": [8, -28, 0], "torso": [6, -20, 0], "head": [-4, 14, 0],
              "right_arm": [-92, 36, -36], "left_arm": [-80, -34, 40],
              "right_leg": [-12, -8, 0], "left_leg": [12, 8, 0]},
        "c": {"body": [4, -8, 0], "torso": [3, -4, 0], "head": [-2, 4, 0],
              "right_arm": [-80, 10, -12], "left_arm": [-74, -8, 14],
              "right_leg": [-4, -2, 0], "left_leg": [4, 2, 0]},
    },
    # 单臂平举瞄准（右臂），左手扶在右腕附近
    "beam": {
        "a": {"body": [-2, 14, 0], "torso": [-2, 8, 0], "head": [2, -8, 0],
              "right_arm": [-63, -14, 22], "left_arm": [-60, 22, -26],
              "right_leg": [8, 6, 0], "left_leg": [-8, -6, 0]},
        "b": {"body": [8, -18, 0], "torso": [6, -12, 0], "head": [-4, 8, 0],
              "right_arm": [-98, -6, 2], "left_arm": [-80, 10, -10],
              "right_leg": [-14, 4, 0], "left_leg": [14, -4, 0]},
        "c": {"body": [5, -10, 0], "torso": [4, -6, 0], "head": [-3, 4, 0],
              "right_arm": [-90, -4, 2], "left_arm": [-62, 8, -8],
              "right_leg": [-5, 2, 0], "left_leg": [6, -2, 0]},
    },
    # 横向挥斩：右臂从侧后上方抡到身前
    "sweep": {
        "a": {"body": [2, 28, 0], "torso": [2, 18, 0], "head": [2, 10, 0],
              "right_arm": [-120, -34, 38], "left_arm": [-36, 12, -20],
              "right_leg": [8, 10, 0], "left_leg": [-8, -10, 0]},
        "b": {"body": [8, -28, 0], "torso": [6, -18, 0], "head": [-4, -12, 0],
              "right_arm": [-62, 38, -42], "left_arm": [-28, -12, -10],
              "right_leg": [-14, -8, 0], "left_leg": [12, 8, 0]},
        "c": {"body": [4, -10, 0], "torso": [3, -6, 0], "head": [-2, -5, 0],
              "right_arm": [-48, 20, -22], "left_arm": [-22, -4, -8],
              "right_leg": [-5, -2, 0], "left_leg": [5, 2, 0]},
    },
    # 下蹲蓄势 → 腾空展翼下压（六翼崩落）
    "leap": {
        "a": {"body": [22, 0, 0], "torso": [12, 0, 0], "head": [-12, 0, 0],
              "right_arm": [-28, -44, 56], "left_arm": [-28, 44, -56],
              "right_leg": [-34, 6, 0], "left_leg": [-34, -6, 0]},
        "b": {"body": [-18, 0, 0], "torso": [-10, 0, 0], "head": [12, 0, 0],
              "right_arm": [-104, -30, 46], "left_arm": [-104, 30, -46],
              "right_leg": [18, 10, 0], "left_leg": [18, -10, 0]},
        "c": {"body": [8, 0, 0], "torso": [4, 0, 0], "head": [-4, 0, 0],
              "right_arm": [-52, -18, 26], "left_arm": [-52, 18, -26],
              "right_leg": [-10, 4, 0], "left_leg": [-10, -4, 0]},
    },
    # 一手按太阳穴、一手向前“拨动”感知（心理掌握）
    "temple": {
        "a": {"body": [0, -10, 0], "torso": [2, -6, 0], "head": [-8, 6, 0],
              "right_arm": [-128, -34, 46], "left_arm": [-54, 18, -26],
              "right_leg": [-10, 4, 0], "left_leg": [8, -4, 0]},
        "b": {"body": [2, -14, 0], "torso": [4, -8, 0], "head": [-10, 8, 0],
              "right_arm": [-134, -30, 42], "left_arm": [-92, 14, -8],
              "right_leg": [-12, 4, 0], "left_leg": [10, -4, 0]},
        "c": {"body": [1, -6, 0], "torso": [2, -3, 0], "head": [-5, 4, 0],
              "right_arm": [-118, -30, 40], "left_arm": [-64, 10, -14],
              "right_leg": [-5, 2, 0], "left_leg": [5, -2, 0]},
    },
    # 左手高举如提线、右臂向前拉扯（提线木偶）
    "puppet": {
        "a": {"body": [-2, 10, 0], "torso": [-2, 6, 0], "head": [4, -4, 0],
              "right_arm": [-46, -24, 28], "left_arm": [-142, -18, 20],
              "right_leg": [-8, 4, 0], "left_leg": [8, -4, 0]},
        "b": {"body": [8, -12, 0], "torso": [5, -8, 0], "head": [-8, 4, 0],
              "right_arm": [-94, 16, 14], "left_arm": [-154, -12, 12],
              "right_leg": [-14, 4, 0], "left_leg": [12, -4, 0]},
        "c": {"body": [4, -4, 0], "torso": [3, -2, 0], "head": [-3, 0, 0],
              "right_arm": [-68, 4, 12], "left_arm": [-110, -10, 16],
              "right_leg": [-5, 2, 0], "left_leg": [5, -2, 0]},
    },
    # 双臂收拢 → 向外炸开（大范围爆发）
    "explode": {
        "a": {"body": [14, 0, 0], "torso": [10, 0, 0], "head": [2, 0, 0],
              "right_arm": [-72, -36, -28], "left_arm": [-72, 36, 28],
              "right_leg": [-16, 10, 0], "left_leg": [-16, -10, 0]},
        "b": {"body": [-10, 0, 0], "torso": [-8, 0, 0], "head": [-10, 0, 0],
              "right_arm": [-58, -60, 86], "left_arm": [-58, 60, -86],
              "right_leg": [8, 12, 0], "left_leg": [8, -12, 0]},
        "c": {"body": [6, 0, 0], "torso": [4, 0, 0], "head": [-2, 0, 0],
              "right_arm": [-64, -24, 46], "left_arm": [-64, 24, -46],
              "right_leg": [-4, 6, 0], "left_leg": [-4, -6, 0]},
    },
}

# 4 个新本源的蓄力姿态（循环 1.2s；非体术，不沿用蓄拳）
CHARGE_STANCES = [
    _stance("charge_vector",
            {"body": [10, 22, 0], "torso": [8, 16, 0], "head": [-4, -12, 0],
             "right_arm": [-60, -36, 20], "left_arm": [20, 30, -30],
             "right_leg": [-14, 8, 0], "left_leg": [12, -8, 0]},
            positions={"body": [0, -1, -1], "torso": [0, -1, -1], "head": [0, -1, -2],
                       "right_arm": [0, 1, 1], "left_arm": [0, -1, 1],
                       "right_leg": [-1, 0, 0], "left_leg": [1, 0, 0]},
            sway={"body": [12, 24, 0], "torso": [9, 17, 0], "right_arm": [-56, -38, 24],
                  "left_arm": [24, 32, -32]},
            sway_pos={"body": [0, -1.3, -1], "right_arm": [0, 1.4, 1]},
            length=1.2),
    _stance("charge_meltdowner",
            {"body": [-4, 10, 0], "torso": [-2, 6, 0], "head": [2, -4, 0],
             "right_arm": [-84, -10, 6], "left_arm": [-78, 16, -12],
             "right_leg": [-12, 6, 0], "left_leg": [10, -6, 0]},
            positions={"body": [0, 0, -1], "torso": [0, -1, -1], "head": [0, -1, -2],
                       "right_arm": [0, 1, 1], "left_arm": [0, 1, 1],
                       "right_leg": [-1, 0, 0], "left_leg": [1, 0, 0]},
            sway={"right_arm": [-88, -8, 3], "left_arm": [-80, 14, -10],
                  "body": [-2, 12, 0], "head": [1, -2, 0]},
            sway_pos={"right_arm": [0, 1.3, 1], "head": [0, -1.2, -2]},
            length=1.2),
    _stance("charge_darkmatter",
            {"body": [12, 0, 0], "torso": [8, 0, 0], "head": [2, 0, 0],
             "right_arm": [-64, -18, 30], "left_arm": [-64, 18, -30],
             "right_leg": [-14, 8, 0], "left_leg": [-14, -8, 0]},
            positions={"body": [0, -1, -1], "torso": [0, 0, -1], "head": [0, -1, -1],
                       "right_arm": [0, 1, 1], "left_arm": [0, 1, 1],
                       "right_leg": [-1, 0, 0], "left_leg": [1, 0, 0]},
            sway={"right_arm": [-68, -16, 34], "left_arm": [-68, 16, -34],
                  "body": [14, 0, 0], "torso": [10, 0, 0]},
            sway_pos={"body": [0, -1.4, -1], "right_arm": [0, 1.2, 1], "left_arm": [0, 1.2, 1]},
            length=1.2),
    _stance("charge_mentalout",
            {"body": [0, -8, 0], "torso": [2, -4, 0], "head": [-6, 6, 0],
             "right_arm": [-128, -34, 46], "left_arm": [-70, 20, -22],
             "right_leg": [-10, 4, 0], "left_leg": [8, -4, 0]},
            positions={"body": [0, 0, -1], "torso": [0, -1, -1], "head": [0, -1, -2],
                       "right_arm": [0, -1, 2], "left_arm": [0, -1, 1]},
            sway={"right_arm": [-132, -30, 42], "left_arm": [-66, 22, -24],
                  "body": [1, -10, 0], "head": [-8, 8, 0]},
            sway_pos={"head": [0, -1.4, -2], "left_arm": [0, -1.3, 1]},
            length=1.2),
]

# ---------------------------------------------------------------------------
# 四套技能表
# ---------------------------------------------------------------------------
ABILITIES = [
    {
        "id": "vector", "rarity": "a", "zh": "矢量操作", "en": "Vector Control",
        "fx": "vector", "palette": ((255, 107, 82), (255, 228, 214)),
        "skills": [
            {"id": "vector_impact", "zh": "矢量冲击", "en": "Vector Impact", "tier": 0,
             "w": 2, "i": 2, "r": 6, "shape": "forward_box", "range": 4.2, "angle": 100.0,
             "damage": 16.0, "cost": 30.0, "cooldown": 12, "knockback": 1.35, "launch": 0.3,
             "fx": "vector", "pose": "punch_r", "icon": "impact",
             "hit": {"id": "minecraft:slowness", "duration": 30, "amplifier": 0}},
            {"id": "vector_repel", "zh": "斥力脉冲", "en": "Repulse Pulse", "tier": 1,
             "w": 3, "i": 3, "r": 8, "shape": "forward_box", "range": 6.0, "angle": 130.0,
             "damage": 24.0, "cost": 48.0, "cooldown": 22, "knockback": 2.0, "launch": 0.55,
             "fx": "vector", "pose": "push_both", "icon": "repel",
             "hit": {"id": "minecraft:slowness", "duration": 40, "amplifier": 1}},
            {"id": "vector_charge", "zh": "矢量突进", "en": "Vector Rush", "tier": 2,
             "w": 3, "i": 3, "r": 8, "shape": "forward_box", "range": 4.2, "angle": 110.0,
             "damage": 22.0, "cost": 42.0, "cooldown": 22, "knockback": 0.8, "launch": 0.25,
             "fx": "vector", "pose": "dash", "icon": "charge",
             "motion": {"type": "dash", "distance": 7.5, "speed": 1.25, "during": "windup"},
             "iframe": 8,
             "hit": {"id": "minecraft:slowness", "duration": 30, "amplifier": 0}},
            {"id": "vector_field", "zh": "矢量井", "en": "Vector Well", "tier": 3,
             "w": 2, "i": 2, "r": 5, "shape": "forward_box", "range": 7.0, "angle": 90.0,
             "damage": 0.0, "cost": 0.0, "cooldown": 20, "knockback": 0.0, "launch": 0.0,
             "fx": "vector", "pose": "gather", "icon": "field",
             "gravity_well": True},
            {"id": "vector_deflect", "zh": "矢量偏转", "en": "Vector Deflection", "tier": 4,
             "w": 2, "i": 2, "r": 6, "shape": "forward_box", "range": 1.0, "angle": 360.0,
             "damage": 0.0, "cost": 46.0, "cooldown": 42, "knockback": 0.0, "launch": 0.0,
             "fx": "vector", "pose": "guard", "icon": "deflect",
             "iframe": 16,
             "self": {"id": "minecraft:resistance", "duration": 70, "amplifier": 1}},
            {"id": "vector_overdrive", "zh": "过载冲拳", "en": "Overdrive Impact", "tier": 5,
             "w": 6, "i": 4, "r": 14, "shape": "forward_box", "range": 7.0, "angle": 360.0,
             "damage": 58.0, "cost": 140.0, "cooldown": 58, "knockback": 1.6, "launch": 0.9,
             "fx": "vector", "pose": "punch_r", "icon": "overdrive",
             "destruction": {"radius": 2.6, "hardness": 2.8, "debris": 0.6},
             "hit": {"id": "minecraft:slowness", "duration": 80, "amplifier": 2}},
            {"id": "vector_collapse", "zh": "矢量坍缩", "en": "Vector Collapse", "tier": 5,
             "w": 5, "i": 2, "r": 12, "shape": "forward_box", "range": 9.0, "angle": 90.0,
             "damage": 0.0, "cost": 130.0, "cooldown": 180, "knockback": 0.0, "launch": 0.0,
             "fx": "vector", "pose": "vortex", "icon": "collapse",
             "gravity_collapse": True, "gravity_ticks": 40,
             "destruction": {"radius": 2.8, "hardness": 3.0, "crater": "cylinder"}},
        ],
    },
    {
        "id": "meltdowner", "rarity": "s", "zh": "原子崩坏", "en": "Meltdowner",
        "fx": "meltdowner", "palette": ((158, 255, 92), (235, 255, 208)),
        "skills": [
            {"id": "meltdown_beam", "zh": "粒机波形高速炮", "en": "Electron Wave Cannon", "tier": 0,
             "w": 3, "i": 3, "r": 8, "shape": "line", "range": 20.0, "angle": 20.0,
             "damage": 24.0, "cost": 46.0, "cooldown": 18, "knockback": 0.25, "launch": 0.1,
             "fx": "meltdowner", "pose": "beam", "icon": "beam",
             "hit": {"id": "minecraft:glowing", "duration": 80, "amplifier": 0}},
            {"id": "meltdown_scatter", "zh": "电子弹散射", "en": "Electron Scatter", "tier": 1,
             "w": 4, "i": 8, "r": 8, "shape": "forward_box", "range": 8.5, "angle": 75.0,
             "damage": 11.0, "cost": 58.0, "cooldown": 26, "knockback": 0.12, "launch": 0.05,
             "fx": "meltdowner", "pose": "push_both", "icon": "scatter",
             "hit_ticks": [0, 3, 6],
             "hit": {"id": "minecraft:weakness", "duration": 60, "amplifier": 0}},
            {"id": "meltdown_mine", "zh": "采矿光束", "en": "Mining Beam", "tier": 2,
             "w": 3, "i": 3, "r": 8, "shape": "line", "range": 14.0, "angle": 16.0,
             "damage": 18.0, "cost": 38.0, "cooldown": 22, "knockback": 0.1, "launch": 0.0,
             "fx": "meltdowner", "pose": "beam", "icon": "mine",
             "destruction": {"radius": 1.6, "hardness": 2.0, "debris": 0.6},
             "hit": {"id": "minecraft:glowing", "duration": 60, "amplifier": 0}},
            {"id": "meltdown_aegis", "zh": "光盾", "en": "Light Aegis", "tier": 3,
             "w": 4, "i": 4, "r": 10, "shape": "forward_box", "range": 4.8, "angle": 360.0,
             "damage": 20.0, "cost": 70.0, "cooldown": 40, "knockback": 1.0, "launch": 0.2,
             "fx": "meltdowner", "pose": "guard", "icon": "aegis",
             "self": {"id": "minecraft:resistance", "duration": 80, "amplifier": 1},
             "hit": {"id": "minecraft:glowing", "duration": 40, "amplifier": 0}},
            {"id": "meltdown_wave", "zh": "波形粒子炮", "en": "Wave Particle Cannon", "tier": 4,
             "w": 5, "i": 4, "r": 12, "shape": "line", "range": 24.0, "angle": 28.0,
             "damage": 44.0, "cost": 96.0, "cooldown": 44, "knockback": 0.4, "launch": 0.15,
             "fx": "meltdowner", "pose": "beam", "icon": "wave",
             "destruction": {"radius": 2.0, "hardness": 2.6, "debris": 0.5},
             "hit": {"id": "minecraft:weakness", "duration": 60, "amplifier": 1}},
            {"id": "meltdown_disintegrate", "zh": "解离射线", "en": "Disintegration Ray", "tier": 5,
             "w": 6, "i": 4, "r": 14, "shape": "line", "range": 26.0, "angle": 22.0,
             "damage": 58.0, "cost": 135.0, "cooldown": 62, "knockback": 0.3, "launch": 0.1,
             "fx": "meltdowner", "pose": "beam", "icon": "disintegrate",
             "destruction": {"radius": 2.2, "hardness": 3.0, "debris": 0.5},
             "hit": {"id": "minecraft:wither", "duration": 60, "amplifier": 0}},
            {"id": "meltdown_burst", "zh": "临界熔毁", "en": "Critical Meltdown", "tier": 5,
             "w": 7, "i": 5, "r": 15, "shape": "forward_box", "range": 8.0, "angle": 360.0,
             "damage": 62.0, "cost": 160.0, "cooldown": 78, "knockback": 0.9, "launch": 0.5,
             "fx": "meltdowner", "pose": "explode", "icon": "burst",
             "destruction": {"radius": 3.0, "hardness": 3.0, "debris": 0.8},
             "hit": {"id": "minecraft:glowing", "duration": 100, "amplifier": 0}},
        ],
    },
    {
        "id": "darkmatter", "rarity": "b", "zh": "未元物质", "en": "Darkmatter",
        "fx": "darkmatter", "palette": ((246, 96, 214), (255, 228, 250)),
        "skills": [
            {"id": "darkmatter_edge", "zh": "未元物质切割", "en": "Darkmatter Edge", "tier": 0,
             "w": 2, "i": 2, "r": 6, "shape": "forward_box", "range": 5.2, "angle": 105.0,
             "damage": 18.0, "cost": 30.0, "cooldown": 12, "knockback": 0.5, "launch": 0.15,
             "fx": "darkmatter", "pose": "sweep", "icon": "edge",
             "hit": {"id": "minecraft:weakness", "duration": 40, "amplifier": 0}},
            {"id": "darkmatter_shard", "zh": "未元物质枪刺", "en": "Darkmatter Shard", "tier": 1,
             "w": 3, "i": 3, "r": 8, "shape": "line", "range": 14.0, "angle": 18.0,
             "damage": 20.0, "cost": 40.0, "cooldown": 20, "knockback": 0.25, "launch": 0.0,
             "fx": "darkmatter", "pose": "beam", "icon": "shard",
             "hit": {"id": "minecraft:glowing", "duration": 60, "amplifier": 0}},
            {"id": "darkmatter_bloom", "zh": "未元物质绽放", "en": "Darkmatter Bloom", "tier": 2,
             "w": 4, "i": 4, "r": 9, "shape": "forward_box", "range": 6.2, "angle": 150.0,
             "damage": 27.0, "cost": 55.0, "cooldown": 28, "knockback": 0.9, "launch": 0.45,
             "fx": "darkmatter", "pose": "explode", "icon": "bloom",
             "destruction": {"radius": 1.8, "hardness": 2.2, "debris": 0.5},
             "hit": {"id": "minecraft:slowness", "duration": 50, "amplifier": 1}},
            {"id": "darkmatter_mend", "zh": "未元物质修补", "en": "Darkmatter Mend", "tier": 3,
             "w": 3, "i": 2, "r": 6, "shape": "forward_box", "range": 1.0, "angle": 360.0,
             "damage": 0.0, "cost": 55.0, "cooldown": 70, "knockback": 0.0, "launch": 0.0,
             "fx": "darkmatter", "pose": "gather", "icon": "mend",
             "self": {"id": "minecraft:regeneration", "duration": 90, "amplifier": 1}},
            {"id": "darkmatter_ray", "zh": "未元物质照射", "en": "Darkmatter Irradiation", "tier": 4,
             "w": 5, "i": 7, "r": 10, "shape": "line", "range": 18.0, "angle": 26.0,
             "damage": 16.0, "cost": 88.0, "cooldown": 42, "knockback": 0.15, "launch": 0.0,
             "fx": "darkmatter", "pose": "push_both", "icon": "ray",
             "hit_ticks": [0, 3, 6],
             "hit": {"id": "minecraft:wither", "duration": 40, "amplifier": 0}},
            {"id": "darkmatter_six_wings", "zh": "六翼崩落", "en": "Six-Wing Descent", "tier": 5,
             "w": 5, "i": 5, "r": 12, "shape": "vertical_plane", "range": 5.5, "angle": 120.0,
             "damage": 46.0, "cost": 120.0, "cooldown": 55, "knockback": 0.8, "launch": 0.8,
             "fx": "darkmatter", "pose": "leap", "icon": "six_wings",
             "motion": {"type": "leap", "distance": 4.5, "speed": 0.85, "vertical": 0.72, "during": "windup"},
             "destruction": {"radius": 2.4, "hardness": 2.8, "crater": "cylinder"},
             "hit": {"id": "minecraft:slowness", "duration": 60, "amplifier": 1}},
            {"id": "darkmatter_domain", "zh": "未元物质·蚀界", "en": "Darkmatter Domain", "tier": 5,
             "w": 3, "i": 2, "r": 6, "shape": "forward_box", "range": 8.0, "angle": 90.0,
             "damage": 0.0, "cost": 0.0, "cooldown": 20, "knockback": 0.0, "launch": 0.0,
             "fx": "darkmatter", "pose": "vortex", "icon": "domain",
             "shadow_domain": True},
        ],
    },
    {
        "id": "mentalout", "rarity": "a", "zh": "心理掌握", "en": "Mentalout",
        "fx": "mentalout", "palette": ((132, 170, 255), (228, 238, 255)),
        "skills": [
            {"id": "mental_probe", "zh": "心灵探针", "en": "Mental Probe", "tier": 0,
             "w": 3, "i": 2, "r": 6, "shape": "line", "range": 16.0, "angle": 22.0,
             "damage": 14.0, "cost": 30.0, "cooldown": 14, "knockback": 0.05, "launch": 0.0,
             "fx": "mentalout", "pose": "temple", "icon": "probe",
             "hit": {"id": "minecraft:weakness", "duration": 60, "amplifier": 0}},
            {"id": "mental_dread", "zh": "威压低语", "en": "Dread Whisper", "tier": 1,
             "w": 3, "i": 3, "r": 7, "shape": "forward_box", "range": 6.0, "angle": 100.0,
             "damage": 18.0, "cost": 40.0, "cooldown": 22, "knockback": 0.35, "launch": 0.05,
             "fx": "mentalout", "pose": "temple", "icon": "dread",
             "hit": {"id": "minecraft:slowness", "duration": 60, "amplifier": 1}},
            {"id": "mental_stupor", "zh": "呆然自失", "en": "Mental Stupor", "tier": 2,
             "w": 4, "i": 3, "r": 8, "shape": "forward_box", "range": 5.5, "angle": 90.0,
             "damage": 12.0, "cost": 55.0, "cooldown": 32, "knockback": 0.1, "launch": 0.0,
             "fx": "mentalout", "pose": "temple", "icon": "stupor",
             "hit": {"id": "minecraft:slowness", "duration": 100, "amplifier": 2}},
            {"id": "mental_vertigo", "zh": "感官扭曲", "en": "Sensory Vertigo", "tier": 3,
             "w": 4, "i": 4, "r": 9, "shape": "forward_box", "range": 6.5, "angle": 120.0,
             "damage": 20.0, "cost": 64.0, "cooldown": 34, "knockback": 0.2, "launch": 0.0,
             "fx": "mentalout", "pose": "temple", "icon": "vertigo",
             "hit": {"id": "minecraft:nausea", "duration": 100, "amplifier": 1}},
            {"id": "mental_puppet", "zh": "提线木偶", "en": "Puppet Strings", "tier": 4,
             "w": 4, "i": 4, "r": 10, "shape": "forward_box", "range": 6.2, "angle": 80.0,
             "damage": 24.0, "cost": 80.0, "cooldown": 42, "knockback": 0.0, "launch": 0.2,
             "fx": "mentalout", "pose": "puppet", "icon": "puppet",
             "hit": {"id": "minecraft:levitation", "duration": 60, "amplifier": 1}},
            {"id": "mental_shatter", "zh": "心智崩坏", "en": "Mind Shatter", "tier": 5,
             "w": 5, "i": 4, "r": 12, "shape": "line", "range": 18.0, "angle": 28.0,
             "damage": 46.0, "cost": 135.0, "cooldown": 55, "knockback": 0.1, "launch": 0.0,
             "fx": "mentalout", "pose": "push_both", "icon": "shatter",
             "hit": {"id": "minecraft:wither", "duration": 80, "amplifier": 0}},
            {"id": "mental_requiem", "zh": "全知镇压", "en": "Omniscient Requiem", "tier": 5,
             "w": 6, "i": 5, "r": 13, "shape": "horizontal_plane", "range": 7.0, "angle": 180.0,
             "damage": 34.0, "cost": 150.0, "cooldown": 65, "knockback": 0.6, "launch": 0.2,
             "fx": "mentalout", "pose": "explode", "icon": "requiem",
             "hit": {"id": "minecraft:darkness", "duration": 140, "amplifier": 0}},
        ],
    },
]


def build_skill_json(a, sk):
    out = {}
    out["windup"] = sk["w"]
    out["impact_window"] = sk["i"]
    out["recovery"] = sk["r"]
    out["shape"] = sk["shape"]
    out["range"] = float(sk["range"])
    out["angle"] = float(sk["angle"])
    out["damage"] = float(sk["damage"])
    out["cost"] = float(sk["cost"])
    out["cooldown"] = int(sk["cooldown"])
    out["knockback"] = float(sk["knockback"])
    out["launch"] = float(sk["launch"])
    out["fx"] = sk["fx"]
    for flag in ("gravity_well", "gravity_collapse", "gravity_ticks", "shadow_domain",
                 "iframe"):
        if flag in sk:
            out[flag] = sk[flag]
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
    abl_dir = os.path.join(DATA, "ability")
    skill_dir = os.path.join(DATA, "skill")
    os.makedirs(abl_dir, exist_ok=True)
    os.makedirs(skill_dir, exist_ok=True)

    skill_total = 0
    charge_skills = 0
    for a in ABILITIES:
        # ability json
        unlocks = {}
        starters = []
        for sk in a["skills"]:
            if sk["tier"] == 0:
                starters.append("dushiyineng:" + sk["id"])
            else:
                unlocks.setdefault(str(sk["tier"]), []).append("dushiyineng:" + sk["id"])
        ability_json = {"rarity": a["rarity"], "skills": starters,
                         "unlocks": {k: unlocks[k] for k in sorted(unlocks)}}
        with open(os.path.join(abl_dir, a["id"] + ".json"), "w", encoding="utf-8") as fh:
            json.dump(ability_json, fh, ensure_ascii=False, indent="\t")
            fh.write("\n")
        # skill jsons + animations
        for sk in a["skills"]:
            skill_total += 1
            with open(os.path.join(skill_dir, sk["id"] + ".json"), "w", encoding="utf-8") as fh:
                json.dump(build_skill_json(a, sk), fh, ensure_ascii=False, indent="\t")
                fh.write("\n")
            pose = POSES[sk["pose"]]
            write_anim(*_rel(sk["id"], sk["w"], sk["i"], sk["r"], pose))
            if sk["damage"] > 0:
                charge_skills += 1

    # charge stances
    for name, payload in CHARGE_STANCES:
        write_anim(name, payload)

    # lang
    for lang, key in (("zh_cn.json", "zh"), ("en_us.json", "en")):
        path = os.path.join(LANG, lang)
        data = json.load(open(path, encoding="utf-8"))
        for a in ABILITIES:
            data["ability.dushiyineng." + a["id"]] = a[key]
            for sk in a["skills"]:
                data["skill.dushiyineng." + sk["id"]] = sk[key]
        with open(path, "w", encoding="utf-8", newline="\n") as fh:
            json.dump(data, fh, ensure_ascii=False, indent=2)
            fh.write("\n")

    # icons
    count = generate_icons(ABILITIES)

    print("abilities:", len(ABILITIES), "skills:", skill_total, "chargeable:", charge_skills)
    print("icons:", count)


if __name__ == "__main__":
    main()
