"""生成精细护甲 geo 模型。

现状是 8 个方块壳（每部位 1 个 cube），没有造型。这版给每个部位加造型件：
头盔面罩/护耳/顶脊、胸甲肩甲/领口/前襟、护肘、护膝、靴筒/鞋底。

UV 约束：原版 64x32 护甲贴图已占满主体区域，装饰件只能落在空白区
—— head 占 (0,0)-(32,16)，body (16,16)-(40,32)，rightArm (40,16)-(52,32)，
rightLeg (0,16)-(12,32)。空白：(52,0)-(64,16) 和 (52,16)-(64,32)、(12,16)-(16,32)。

运行：python -I tools/armor_geo.py
"""

from __future__ import annotations

import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
GEO = ROOT / "src/main/resources/assets/dushiyineng/geo"

# 原版护甲 UV 起点（主体）
UV_HEAD = [0, 0]
UV_BODY = [16, 16]
UV_ARM = [40, 16]
UV_LEG = [0, 16]
UV_BOOT = [0, 16]
# 贴图扩到 128x32：左半 0-64 是原版主体，右半 64-128 专供造型件。
# 每个装饰件独占一块 unwrap 区，避免互相采样。
UV_TRIM_A = [64, 0]
UV_TRIM_B = [64, 8]
UV_TRIM_C = [64, 32]
UV_TRIM_D = [64, 40]
UV_TRIM_E = [96, 0]
UV_TRIM_F = [96, 8]
UV_TRIM_G = [96, 32]
UV_TRIM_H = [96, 40]


def cube(origin, size, uv):
    return {"origin": origin, "size": size, "uv": uv}


def bone(name, pivot, cubes):
    return {"name": name, "pivot": pivot, "cubes": cubes}


def build():
    bones = []

    # 头盔：壳 + 面罩（前脸 1 单位厚）+ 两侧护耳 + 顶脊
    bones.append(bone("armorHead", [0, 24, 0], [
        cube([-4.6, 24, -4.6], [9.2, 8.6, 9.2], UV_HEAD),
        cube([-3.6, 25.4, 4.5], [7.2, 3.2, 0.9], UV_TRIM_A),      # 面罩
        cube([-4.0, 26.2, 5.38], [2.4, 0.5, 0.3], UV_TRIM_B),    # 面罩上缘高光
        cube([-4.9, 25.2, -3.0], [0.5, 4.6, 6.0], UV_TRIM_C),    # 左护耳
        cube([4.4, 25.2, -3.0], [0.5, 4.6, 6.0], UV_TRIM_C),     # 右护耳
        cube([-0.9, 32.4, -4.2], [1.8, 0.7, 8.4], UV_TRIM_D),    # 顶脊
    ]))

    # 胸甲：主壳 + 左右肩甲（外扩一圈）+ 领口 + 前襟竖带 + 背甲脊
    bones.append(bone("armorBody", [0, 24, 0], [
        cube([-4.6, 11.8, -2.6], [9.2, 12.4, 5.2], UV_BODY),
        cube([-6.4, 20.6, -3.0], [2.6, 3.6, 6.0], UV_TRIM_E),    # 左肩甲
        cube([3.8, 20.6, -3.0], [2.6, 3.6, 6.0], UV_TRIM_E),     # 右肩甲
        cube([-3.2, 23.2, -2.2], [6.4, 1.2, 4.4], UV_TRIM_F),    # 领口
        cube([-1.0, 12.6, 2.6], [2.0, 10.0, 0.6], UV_TRIM_G),    # 前襟竖带
        cube([-0.6, 13.0, -3.1], [1.2, 9.2, 0.5], UV_TRIM_H),    # 背脊
    ]))

    # 手臂：上臂甲 + 护肘（下端加粗）
    for side, pivot_x, ox in ((("Right"), -5, -8.6), ("Left", 5, 4.0)):
        bones.append(bone(f"armor{side}Arm", [pivot_x, 22, 0], [
            cube([ox, 11.8, -2.6], [4.6, 12.4, 5.2], UV_ARM),
            cube([ox - 0.3, 11.6, -2.9], [5.2, 3.4, 5.8], UV_TRIM_E),  # 护肘
        ]))

    # 腿：护腿 + 护膝（前凸）
    for side, pivot_x, ox in (("Right", -2, -4.3), ("Left", 2, -0.1)):
        bones.append(bone(f"armor{side}Leg", [pivot_x, 12, 0], [
            cube([ox, 0.2, -2.6], [4.4, 12.0, 5.2], UV_LEG),
            cube([ox + 0.2, 6.4, 2.5], [4.0, 3.8, 0.8], UV_TRIM_F),    # 护膝
        ]))

    # 靴：靴筒 + 鞋底 + 脚踝护片
    for side, pivot_x, ox in (("Right", -2, -4.3), ("Left", 2, -0.1)):
        bones.append(bone(f"armor{side}Boot", [pivot_x, 0, 0], [
            cube([ox, 0.0, -3.0], [4.4, 3.6, 6.2], UV_BOOT),
            cube([ox - 0.2, -0.5, -3.3], [4.8, 0.7, 6.8], UV_TRIM_G),  # 鞋底
            cube([ox + 0.3, 3.0, -3.2], [3.8, 1.0, 0.6], UV_TRIM_H),   # 脚踝护片
        ]))

    return {
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": "geometry.dushiyineng.gear_armor",
                "texture_width": 128,
                "texture_height": 64,
                "visible_bounds_width": 6,
                "visible_bounds_height": 20,
                "visible_bounds_offset": [0, 8, 0],
            },
            "bones": bones,
        }],
    }


def main():
    data = build()
    path = GEO / "gear_armor.geo.json"
    path.write_text(json.dumps(data, ensure_ascii=False, indent="\t") + "\n", encoding="utf-8")
    total = sum(len(b["cubes"]) for b in data["minecraft:geometry"][0]["bones"])
    print(f"护甲 geo：{len(data['minecraft:geometry'][0]['bones'])} 骨骼 / {total} cube")


if __name__ == "__main__":
    main()
