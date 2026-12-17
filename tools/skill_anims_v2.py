# -*- coding: utf-8 -*-
"""技能动作 v2：给「非体术」技能独立蓄力姿态、给 12 个新增技能补全专属释放动作，
并把所有主动技能释放动作的时长对齐到技能总帧数。

参考 AcademyCraft-Reborn：
  * 不同本源的蓄力/引导是各自的动作（电磁炮、气流蓄力、等离子聚能……），
    不存在“所有技能都摆同一个蓄拳姿势”；
  * 技能动作和释放节奏按时间轴走完（windup → impact → recovery）。

输出（原地更新 assets/dushiyineng/player_animations/）：
  charge_electricity / charge_gale / charge_gravity / charge_hardening /
  charge_resonance / charge_spatial / charge_speedster / charge_umbra   （循环姿态）
  12 个新技能同名释放动作（arc_ray ... wind_pierce）
  其余 52 个技能释放动作按 total/20 重新对齐时长。

可重复执行；运行后请 git diff 检查。
"""
import json
import os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ANIM = os.path.join(ROOT, "src", "main", "resources", "assets", "dushiyineng", "player_animations")
SKILL = os.path.join(ROOT, "src", "main", "resources", "data", "dushiyineng", "skill")

BONES = ["body", "torso", "head", "right_arm", "left_arm", "right_leg", "left_leg"]


# ---------------------------------------------------------------------------
# 蓄力姿态（循环；1.2s，0 / 0.6 / 1.2 三个关键帧。非体术不用蓄拳！）
# ---------------------------------------------------------------------------
def _stance(name, base, positions=None, sway=None, sway_pos=None, length=1.2):
    """base: bone -> [x,y,z] 旋转；sway 是 0.6s 处的细微偏移（默认自动给 ±2）。"""
    sway = sway or {}
    positions = positions or {}
    sway_pos = sway_pos or {}
    bones = {}
    for bone in BONES:
        rot = base.get(bone, [0, 0, 0])
        if bone in sway:
            mid = sway[bone]
        else:
            mid = [rot[0], rot[1] + (2 if bone == "torso" else 0), rot[2]]
        bone_obj = {
            "rotation": {"0.0": rot, "0.6": mid, "1.2": rot},
        }
        if bone in positions:
            p = positions[bone]
            mp = sway_pos.get(bone, p)
            bone_obj["position"] = {"0.0": p, "0.6": mp, "1.2": p}
        bones[bone] = bone_obj
    return name, {
        "animation_length": length,
        "loop": True,
        "bones": bones,
    }


CHARGE_STANCES = [
    # 电气：单臂高举聚电，另一手在身前引导；身体微侧，不握拳。
    _stance("charge_electricity",
            {"body": [-4, 14, 0], "torso": [-2, -10, 0], "head": [-8, -10, 0],
             "right_arm": [-134, -18, 16], "left_arm": [-64, 24, -30],
             "right_leg": [-12, 6, 0], "left_leg": [10, -6, 0]},
            positions={"body": [0, -1, -1], "torso": [0, -1, -1], "head": [0, -1, -2],
                       "right_arm": [0, 1, 1], "left_arm": [0, -1, 1],
                       "right_leg": [-1, 0, 0], "left_leg": [1, 0, 0]},
            sway={"right_arm": [-130, -20, 20], "left_arm": [-58, 26, -33],
                  "body": [-3, 16, 0], "torso": [-1, -8, 0]},
            sway_pos={"body": [0, -1.3, -1], "right_arm": [0, 1.4, 1]},
            length=1.2),
    # 气流：双臂张开如揽风，重心后坐，头微低。
    _stance("charge_gale",
            {"body": [6, -12, 0], "torso": [4, 8, 0], "head": [-4, 4, 0],
             "right_arm": [-44, -30, 66], "left_arm": [-44, 30, -66],
             "right_leg": [-16, 8, 0], "left_leg": [14, -8, 0]},
            positions={"body": [0, 1, 1], "torso": [0, 0, 1], "head": [0, -1, -1],
                       "right_arm": [0, 1, 0], "left_arm": [0, 1, 0]},
            sway={"right_arm": [-48, -34, 71], "left_arm": [-48, 34, -71],
                  "body": [5, -15, 0], "torso": [6, 10, 0]},
            sway_pos={"body": [0, 0.4, 1.4], "head": [0, -0.4, -1]},
            length=1.2),
    # 重力：双掌托举过头，身体后仰，脚下扎稳。
    _stance("charge_gravity",
            {"body": [-8, 0, 0], "torso": [-6, 0, 0], "head": [12, 0, 0],
             "right_arm": [-154, 4, 16], "left_arm": [-154, -4, -16],
             "right_leg": [8, 8, 0], "left_leg": [8, -8, 0]},
            positions={"body": [0, 1, 0], "torso": [0, 1, 0], "head": [0, 1, 0],
                       "right_arm": [0, 2, 0], "left_arm": [0, 2, 0]},
            sway={"right_arm": [-149, 6, 19], "left_arm": [-149, -6, -19],
                  "body": [-6, 0, 0], "head": [10, 0, 0]},
            sway_pos={"body": [0, 1.8, 0], "right_arm": [0, 2.6, 0], "left_arm": [0, 2.6, 0]},
            length=1.2),
    # 硬化：双臂交叠护在胸前，屈膝沉腰。
    _stance("charge_hardening",
            {"body": [14, 0, 0], "torso": [10, 0, 0], "head": [-6, 0, 0],
             "right_arm": [-92, -34, -26], "left_arm": [-92, 34, 26],
             "right_leg": [-16, 12, 0], "left_leg": [-16, -12, 0]},
            positions={"body": [0, -2, -1], "torso": [0, -1, -1], "head": [0, -1, -1],
                       "right_arm": [0, -1, 2], "left_arm": [0, -1, 2],
                       "right_leg": [-1, 0, 0], "left_leg": [1, 0, 0]},
            sway={"body": [17, 0, 0], "torso": [13, 0, 0], "right_arm": [-88, -33, -24],
                  "left_arm": [-88, 33, 24]},
            sway_pos={"body": [0, -2.5, -1]},
            length=1.2),
    # 共振：一手按在太阳穴/耳侧，另一手托在胸前“调频”。
    _stance("charge_resonance",
            {"body": [0, -10, 0], "torso": [2, -6, 0], "head": [-8, 6, 0],
             "right_arm": [-128, -34, 46], "left_arm": [-54, 18, -26],
             "right_leg": [-10, 4, 0], "left_leg": [8, -4, 0]},
            positions={"body": [0, 0, -1], "torso": [0, -1, -1], "head": [0, -1, -2],
                       "right_arm": [0, -1, 2], "left_arm": [0, -1, 1]},
            sway={"right_arm": [-132, -30, 42], "left_arm": [-50, 20, -28],
                  "body": [1, -12, 0], "head": [-10, 8, 0]},
            sway_pos={"head": [0, -1.4, -2], "left_arm": [0, -1.3, 1]},
            length=1.2),
    # 空间：侧身、单手向前切出一道“缝”，另一手在侧后定形。
    _stance("charge_spatial",
            {"body": [6, 22, 0], "torso": [4, 12, 0], "head": [-2, -12, 0],
             "right_arm": [-78, -38, 26], "left_arm": [-30, 28, -48],
             "right_leg": [-14, 8, 0], "left_leg": [12, -8, 0]},
            positions={"body": [0, 0, -1], "torso": [0, 0, -1], "head": [0, 0, 1],
                       "right_arm": [0, 1, 1], "left_arm": [0, 0, 0]},
            sway={"right_arm": [-74, -42, 30], "left_arm": [-34, 30, -51],
                  "body": [7, 24, 0], "torso": [5, 13, 0]},
            sway_pos={"right_arm": [0, 1.3, 1]},
            length=1.2),
    # 极速：压低重心的起跑姿势——一臂前探、一臂后摆、单膝微屈。
    _stance("charge_speedster",
            {"body": [22, 0, 0], "torso": [10, 0, 0], "head": [-16, 0, 0],
             "right_arm": [-52, 0, 14], "left_arm": [48, 0, -14],
             "right_leg": [-34, 0, 0], "left_leg": [30, 0, 0]},
            positions={"body": [0, -1, -1], "torso": [0, 0, -1], "head": [0, 1, 0],
                       "right_leg": [0, 0, 0], "left_leg": [0, 0, 0]},
            sway={"body": [26, 0, 0], "torso": [12, 0, 0], "head": [-18, 0, 0],
                  "right_arm": [-58, 0, 16], "left_arm": [54, 0, -16]},
            sway_pos={"body": [0, -1.5, -1.3]},
            length=1.2),
    # 暗影：身体蜷低，双臂收在身前，头压低。
    _stance("charge_umbra",
            {"body": [20, 0, 0], "torso": [12, 0, 0], "head": [12, 0, 0],
             "right_arm": [-46, -30, -18], "left_arm": [-46, 30, 18],
             "right_leg": [-16, 6, 0], "left_leg": [-16, -6, 0]},
            positions={"body": [0, -2, -1], "torso": [0, -1, -1], "head": [0, -1, -1],
                       "right_arm": [0, -1, 1], "left_arm": [0, -1, 1]},
            sway={"body": [23, 0, 0], "torso": [14, 0, 0], "head": [14, 0, 0],
                  "right_arm": [-50, -32, -20], "left_arm": [-50, 32, 20]},
            sway_pos={"body": [0, -2.4, -1]},
            length=1.2),
]


# ---------------------------------------------------------------------------
# 12 个新增技能的专属释放动作
# 每个技能： (名字, 前摇/命中/后摇 tick, {阶段: {骨骼: 旋转}})
# 阶段: a=起手预备, b=打击峰值, c=收势, e=归位（由 total 自动算时间）
# ---------------------------------------------------------------------------
def _rel(name, windup, impact, recovery, poses):
    """poses = {'a': {...}, 'b': {...}, 'c': {...}}；e 自动归零。"""
    total = (windup + impact + recovery) / 20.0
    t_a = round(max(0.025, windup * 0.62 / 20.0), 3)
    t_b = round((windup + impact * 0.28) / 20.0, 3)
    t_c = round((windup + impact + recovery * 0.42) / 20.0, 3)
    t_e = round(total, 3)
    if t_a <= 0.02:
        t_a = 0.04
    if t_b <= t_a:
        t_b = round(t_a + 0.03, 3)
    if t_c <= t_b:
        t_c = round(t_b + 0.03, 3)
    if t_e <= t_c:
        t_c = round(t_e - 0.02, 3)
    neutral = [0, 0, 0]
    bones = {}
    for bone in BONES:
        rot = {
            "0.0": neutral,
            f"{t_a:.3f}": poses.get("a", {}).get(bone, neutral),
            f"{t_b:.3f}": poses.get("b", {}).get(bone, neutral),
            f"{t_c:.3f}": poses.get("c", {}).get(bone, poses.get("b", {}).get(bone, neutral)),
            f"{t_e:.3f}": neutral,
        }
        bones[bone] = {"rotation": rot}
    return name, {"animation_length": t_e, "bones": bones}


NEW_RELEASES = [
    # arc_ray：双手并拢向前推出一道笔直电弧（0.70s）
    _rel("arc_ray", 4, 3, 7, {
        "a": {"body": [-6, 10, 0], "torso": [2, 6, 0], "head": [2, -4, 0],
              "right_arm": [-70, -14, 26], "left_arm": [-70, 14, -26],
              "right_leg": [-8, 4, 0], "left_leg": [8, -4, 0]},
        "b": {"body": [10, -4, 0], "torso": [8, -6, 0], "head": [-6, 0, 0],
              "right_arm": [-96, -8, 4], "left_arm": [-96, 8, -4],
              "right_leg": [-12, 4, 0], "left_leg": [14, -4, 0]},
        "c": {"body": [6, -2, 0], "torso": [5, -3, 0], "head": [-3, 0, 0],
              "right_arm": [-86, -6, 4], "left_arm": [-86, 6, -4],
              "right_leg": [-4, 2, 0], "left_leg": [6, -2, 0]},
    }),
    # brute_sweep：扭腰大摆臂，横扫 170°（0.80s）
    _rel("brute_sweep", 4, 4, 8, {
        "a": {"body": [4, 30, 0], "torso": [2, 22, 0], "head": [2, 18, 0],
              "right_arm": [-96, -40, 42], "left_arm": [-64, 22, -18],
              "right_leg": [8, 12, 0], "left_leg": [-8, -12, 0]},
        "b": {"body": [10, -32, 0], "torso": [8, -24, 0], "head": [-4, -14, 0],
              "right_arm": [-88, 34, -44], "left_arm": [-42, -18, -28],
              "right_leg": [-16, -10, 0], "left_leg": [14, 10, 0]},
        "c": {"body": [6, -18, 0], "torso": [5, -12, 0], "head": [-2, -8, 0],
              "right_arm": [-62, 22, -28], "left_arm": [-32, -8, -18],
              "right_leg": [-8, -4, 0], "left_leg": [8, 4, 0]},
    }),
    # gale_sweep：双臂如风车横扫（0.55s）
    _rel("gale_sweep", 3, 2, 6, {
        "a": {"body": [2, 24, 0], "torso": [2, 16, 0], "head": [2, 12, 0],
              "right_arm": [-62, -40, 58], "left_arm": [-55, 38, -50],
              "right_leg": [8, 10, 0], "left_leg": [-8, -10, 0]},
        "b": {"body": [6, -26, 0], "torso": [5, -18, 0], "head": [-4, -14, 0],
              "right_arm": [-80, 30, -44], "left_arm": [-80, -30, 44],
              "right_leg": [-12, -8, 0], "left_leg": [12, 8, 0]},
        "c": {"body": [3, -12, 0], "torso": [2, -8, 0], "head": [-2, -6, 0],
              "right_arm": [-58, 18, -28], "left_arm": [-58, -18, 28],
              "right_leg": [-4, -4, 0], "left_leg": [4, 4, 0]},
    }),
    # gravity_drop：双掌举顶后猛然下压（0.95s）
    _rel("gravity_drop", 5, 4, 10, {
        "a": {"body": [-16, 0, 0], "torso": [-12, 0, 0], "head": [12, 0, 0],
              "right_arm": [-152, 0, 14], "left_arm": [-152, 0, -14],
              "right_leg": [8, 0, 0], "left_leg": [8, 0, 0]},
        "b": {"body": [22, 0, 0], "torso": [16, 0, 0], "head": [-14, 0, 0],
              "right_arm": [-26, 0, 4], "left_arm": [-26, 0, -4],
              "right_leg": [-18, 4, 0], "left_leg": [-18, -4, 0]},
        "c": {"body": [10, 0, 0], "torso": [7, 0, 0], "head": [-6, 0, 0],
              "right_arm": [-42, 0, 4], "left_arm": [-42, 0, -4],
              "right_leg": [-6, 0, 0], "left_leg": [-6, 0, 0]},
    }),
    # gravity_lance：右掌推出重力枪，左手收在腰侧（0.90s）
    _rel("gravity_lance", 5, 4, 9, {
        "a": {"body": [-6, 10, 0], "torso": [-4, 6, 0], "head": [4, -4, 0],
              "right_arm": [-66, -10, 22], "left_arm": [-45, 16, -22],
              "right_leg": [-8, 4, 0], "left_leg": [8, -4, 0]},
        "b": {"body": [10, -8, 0], "torso": [8, -6, 0], "head": [-6, 2, 0],
              "right_arm": [-97, -4, 2], "left_arm": [-30, 8, -10],
              "right_leg": [-14, 4, 0], "left_leg": [14, -4, 0]},
        "c": {"body": [6, -4, 0], "torso": [5, -3, 0], "head": [-3, 0, 0],
              "right_arm": [-88, -4, 2], "left_arm": [-26, 4, -8],
              "right_leg": [-5, 2, 0], "left_leg": [6, -2, 0]},
    }),
    # shadow_lash：手臂从后上方甩出一条影鞭（0.65s）
    _rel("shadow_lash", 3, 3, 7, {
        "a": {"body": [2, 22, 0], "torso": [2, 14, 0], "head": [2, 10, 0],
              "right_arm": [-122, -30, 36], "left_arm": [-35, 10, -20],
              "right_leg": [8, 10, 0], "left_leg": [-8, -10, 0]},
        "b": {"body": [8, -24, 0], "torso": [6, -16, 0], "head": [-4, -12, 0],
              "right_arm": [-60, 34, -40], "left_arm": [-28, -12, -10],
              "right_leg": [-14, -8, 0], "left_leg": [12, 8, 0]},
        "c": {"body": [4, -10, 0], "torso": [3, -6, 0], "head": [-2, -5, 0],
              "right_arm": [-46, 20, -20], "left_arm": [-22, -4, -8],
              "right_leg": [-5, -2, 0], "left_leg": [5, 2, 0]},
    }),
    # sonic_ray：双掌合拢成喇叭口，向前发出声波射线（0.55s）
    _rel("sonic_ray", 3, 2, 6, {
        "a": {"body": [-4, 8, 0], "torso": [-2, 4, 0], "head": [2, -2, 0],
              "right_arm": [-55, -28, 36], "left_arm": [-55, 28, -36],
              "right_leg": [-8, 4, 0], "left_leg": [8, -4, 0]},
        "b": {"body": [10, -4, 0], "torso": [8, -2, 0], "head": [-6, 0, 0],
              "right_arm": [-94, -4, 4], "left_arm": [-94, 4, -4],
              "right_leg": [-14, 4, 0], "left_leg": [14, -4, 0]},
        "c": {"body": [6, -2, 0], "torso": [5, -1, 0], "head": [-3, 0, 0],
              "right_arm": [-86, -2, 4], "left_arm": [-86, 2, -4],
              "right_leg": [-4, 2, 0], "left_leg": [5, -2, 0]},
    }),
    # sonic_sweep：双臂由内向外撑开一圈音爆（0.65s）
    _rel("sonic_sweep", 3, 3, 7, {
        "a": {"body": [-4, 12, 0], "torso": [-2, 8, 0], "head": [2, -4, 0],
              "right_arm": [-52, -28, 36], "left_arm": [-52, 28, -36],
              "right_leg": [-8, 4, 0], "left_leg": [8, -4, 0]},
        "b": {"body": [8, -8, 0], "torso": [5, -4, 0], "head": [-4, -4, 0],
              "right_arm": [-78, -42, 62], "left_arm": [-78, 42, -62],
              "right_leg": [-14, 4, 0], "left_leg": [14, -4, 0]},
        "c": {"body": [4, -4, 0], "torso": [3, -2, 0], "head": [-2, -2, 0],
              "right_arm": [-62, -34, 50], "left_arm": [-62, 34, -50],
              "right_leg": [-6, 2, 0], "left_leg": [6, -2, 0]},
    }),
    # space_lance：左手扶腕、右掌直刺，像把空间钉成一条线（0.75s）
    _rel("space_lance", 4, 3, 8, {
        "a": {"body": [-4, 18, 0], "torso": [-2, 12, 0], "head": [2, -10, 0],
              "right_arm": [-60, -30, 30], "left_arm": [-70, 26, -30],
              "right_leg": [8, 8, 0], "left_leg": [-8, -8, 0]},
        "b": {"body": [8, -14, 0], "torso": [6, -10, 0], "head": [-6, 4, 0],
              "right_arm": [-97, -12, 0], "left_arm": [-70, 24, -30],
              "right_leg": [-14, 6, 0], "left_leg": [12, -6, 0]},
        "c": {"body": [5, -8, 0], "torso": [4, -5, 0], "head": [-3, 2, 0],
              "right_arm": [-90, -10, 0], "left_arm": [-56, 16, -22],
              "right_leg": [-6, 2, 0], "left_leg": [6, -2, 0]},
    }),
    # spatial_line：双手交叉划出一道贯穿空间的长线（0.85s）
    _rel("spatial_line", 5, 3, 9, {
        "a": {"body": [2, 26, 0], "torso": [2, 18, 0], "head": [2, 12, 0],
              "right_arm": [-100, -30, 34], "left_arm": [-55, 20, -34],
              "right_leg": [8, 10, 0], "left_leg": [-8, -10, 0]},
        "b": {"body": [8, -30, 0], "torso": [6, -20, 0], "head": [-4, -14, 0],
              "right_arm": [-58, 40, -34], "left_arm": [-100, -30, 26],
              "right_leg": [-14, -8, 0], "left_leg": [12, 8, 0]},
        "c": {"body": [5, -14, 0], "torso": [4, -8, 0], "head": [-2, -6, 0],
              "right_arm": [-62, 22, -22], "left_arm": [-70, -12, 12],
              "right_leg": [-6, -4, 0], "left_leg": [6, 4, 0]},
    }),
    # umbra_bolt：低身、右手从胸前推出暗影弹（0.60s）
    _rel("umbra_bolt", 3, 3, 6, {
        "a": {"body": [14, 8, 0], "torso": [8, 6, 0], "head": [-4, -2, 0],
              "right_arm": [-50, -20, 28], "left_arm": [-66, 20, -24],
              "right_leg": [-10, 4, 0], "left_leg": [8, -4, 0]},
        "b": {"body": [6, -8, 0], "torso": [6, -6, 0], "head": [-6, 2, 0],
              "right_arm": [-92, -6, 4], "left_arm": [-36, 10, -10],
              "right_leg": [-12, 4, 0], "left_leg": [12, -4, 0]},
        "c": {"body": [4, -4, 0], "torso": [4, -3, 0], "head": [-3, 0, 0],
              "right_arm": [-84, -6, 4], "left_arm": [-28, 6, -8],
              "right_leg": [-4, 2, 0], "left_leg": [5, -2, 0]},
    }),
    # wind_pierce：拧腰送肩，右掌像枪一样刺穿前方（0.55s）
    _rel("wind_pierce", 3, 2, 6, {
        "a": {"body": [-6, 18, 0], "torso": [-4, 12, 0], "head": [2, -8, 0],
              "right_arm": [-58, -24, 34], "left_arm": [-55, 26, -30],
              "right_leg": [8, 8, 0], "left_leg": [-8, -8, 0]},
        "b": {"body": [12, -16, 0], "torso": [8, -10, 0], "head": [-6, 4, 0],
              "right_arm": [-100, -10, 0], "left_arm": [-30, 14, -10],
              "right_leg": [-14, 6, 0], "left_leg": [12, -6, 0]},
        "c": {"body": [6, -8, 0], "torso": [4, -5, 0], "head": [-3, 2, 0],
              "right_arm": [-88, -8, 0], "left_arm": [-24, 8, -8],
              "right_leg": [-5, 2, 0], "left_leg": [6, -2, 0]},
    }),
]

SKILL_TO_ANIM = {
    "arc_ray": "arc_ray", "brute_sweep": "brute_sweep", "gale_sweep": "gale_sweep",
    "gravity_drop": "gravity_drop", "gravity_lance": "gravity_lance",
    "shadow_lash": "shadow_lash", "sonic_ray": "sonic_ray", "sonic_sweep": "sonic_sweep",
    "space_lance": "space_lance", "spatial_line": "spatial_line",
    "umbra_bolt": "umbra_bolt", "wind_pierce": "wind_pierce",
}


def write_anim(name, payload):
    path = os.path.join(ANIM, name + ".json")
    data = {"format_version": "1.8.0", "animations": {name: payload}}
    with open(path, "w", encoding="utf-8") as fh:
        json.dump(data, fh, ensure_ascii=False, indent=2)
        fh.write("\n")
    print("wrote animation", name, "len", payload.get("animation_length"))


def main():
    # 1) 8 个非体术蓄力姿态
    for name, payload in CHARGE_STANCES:
        write_anim(name, payload)
    # 2) 12 个新技能专属释放动作
    for name, payload in NEW_RELEASES:
        write_anim(name, payload)

    # 3) 12 个新技能的 animations 指向自己的动作
    for skill, anim in SKILL_TO_ANIM.items():
        path = os.path.join(SKILL, skill + ".json")
        data = json.load(open(path, encoding="utf-8"))
        data["animations"] = ["dushiyineng:" + anim]
        with open(path, "w", encoding="utf-8") as fh:
            json.dump(data, fh, ensure_ascii=False, indent="\t")
            fh.write("\n")
    print("repointed", len(SKILL_TO_ANIM), "skills")

    # 4) 将每个技能的主动作时长对齐到 total/20
    targets = {}
    for fn in os.listdir(SKILL):
        if not fn.endswith(".json"):
            continue
        data = json.load(open(os.path.join(SKILL, fn), encoding="utf-8"))
        total = (data["windup"] + data["impact_window"] + data["recovery"]) / 20.0
        for ref in data.get("animations", []):
            anim = ref.split(":")[-1]
            old = targets.get(anim)
            if old is not None and abs(old - total) > 1e-6:
                raise SystemExit(f"animation {anim} shared by skills with different totals: {old} vs {total}")
            targets[anim] = total
    scaled = 0
    for anim, target in sorted(targets.items()):
        path = os.path.join(ANIM, anim + ".json")
        data = json.load(open(path, encoding="utf-8"))
        payload = data["animations"][anim]
        old_len = float(payload.get("animation_length", 0))
        if old_len <= 0:
            print("skip (no length)", anim)
            continue
        factor = target / old_len
        if abs(factor - 1.0) > 0.002:
            payload["animation_length"] = round(target, 4)
            for bone, channels in payload.get("bones", {}).items():
                for channel_name in ("rotation", "position"):
                    channel = channels.get(channel_name)
                    if not isinstance(channel, dict):
                        continue
                    new = {}
                    for k, v in channel.items():
                        new[f"{float(k) * factor:.4f}".rstrip("0").rstrip(".")] = v
                    channels[channel_name] = new
            with open(path, "w", encoding="utf-8") as fh:
                json.dump(data, fh, ensure_ascii=False, indent=2)
                fh.write("\n")
            scaled += 1
    print("retimed", scaled, "of", len(targets), "skill release animations to total/20")
    print("charge stances:", [n for n, _ in CHARGE_STANCES])


if __name__ == "__main__":
    main()
