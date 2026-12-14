"""升级只有两段几何的武器模型。

从原模型继承 display（视角变换），只重建 elements。UV 取自 geargen.py 的
32x32 材质图集分区：握柄 0..8 / 金属 8..24 / 高光 24..32。
直接运行：python -I tools/weaponmodels.py
"""

from __future__ import annotations

import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MODELS = ROOT / "src/main/resources/assets/dushiyineng/models/item"

HANDLE = [0, 16, 8, 32]
METAL = [8, 0, 24, 32]
ACCENT = [24, 0, 32, 16]


def box(x0, y0, z0, x1, y1, z1, uv):
    return {
        "from": [x0, y0, z0],
        "to": [x1, y1, z1],
        "faces": {
            face: {"uv": uv, "texture": "#layer0"}
            for face in ("north", "south", "east", "west", "up", "down")
        },
    }


def baton(shaft_top=13.0):
    """警棍：尾锤 → 缠带握柄 → 装饰环 → 主杆 → 头部。"""
    return [
        box(6.8, 0, 6.8, 9.2, 1.8, 9.2, HANDLE),
        box(7.2, 1.8, 7.2, 8.8, 5.2, 8.8, HANDLE),
        box(6.4, 4.4, 6.4, 9.6, 5.2, 9.6, ACCENT),
        box(7.1, 5.2, 7.1, 8.9, shaft_top, 8.9, METAL),
        box(6.6, shaft_top, 6.6, 9.4, shaft_top + 1.0, 9.4, ACCENT),
        box(7.4, shaft_top + 1.0, 7.4, 8.6, 16, 8.6, METAL),
    ]


def pole():
    """长棍：主杆 + 两道缠带 + 顶端横挡。"""
    return [
        box(7.0, 0, 7.0, 9.0, 13.4, 9.0, METAL),
        box(6.6, 3.0, 6.6, 9.4, 3.8, 9.4, HANDLE),
        box(6.6, 8.0, 6.6, 9.4, 8.8, 9.4, HANDLE),
        box(6.2, 13.4, 6.2, 9.8, 14.2, 9.8, ACCENT),
        box(4.8, 14.2, 6.8, 11.2, 15.2, 9.2, METAL),
        box(5.6, 15.2, 7.0, 10.4, 16, 9.0, ACCENT),
    ]


def sword(blade_top=16.0):
    """练习剑/刀：尾锤 → 握柄 → 护手 → 刀身 → 刀脊高光。"""
    return [
        box(7.0, 0, 7.0, 9.0, 1.6, 9.0, HANDLE),
        box(7.2, 1.6, 7.2, 8.8, 4.8, 8.8, HANDLE),
        box(5.4, 4.8, 6.6, 10.6, 5.6, 9.4, ACCENT),
        box(7.2, 5.6, 7.2, 8.8, 12.4, 8.8, METAL),
        box(7.5, 12.4, 7.5, 8.5, blade_top, 8.5, METAL),
        box(8.0, 6.0, 8.75, 8.6, 12.0, 8.95, ACCENT),
    ]


def bat():
    """铝棒球棍：细握柄 + 加粗棒身 + 顶端收口。"""
    return [
        box(7.4, 0, 7.4, 8.6, 4.0, 8.6, HANDLE),
        box(7.0, 4.0, 7.0, 9.0, 5.0, 9.0, ACCENT),
        box(6.9, 5.0, 6.9, 9.1, 13.0, 9.1, METAL),
        box(6.5, 13.0, 6.5, 9.5, 15.2, 9.5, METAL),
        box(6.8, 15.2, 6.8, 9.2, 16, 9.2, ACCENT),
    ]


def umbrella(long=False):
    """伞：直杆 + 握把弯钩 + 伞骨。长伞骨更长。"""
    top = 16.0
    ribs = 11.5 if long else 9.5
    return [
        box(7.3, 0, 7.3, 8.7, 3.0, 8.7, HANDLE),
        box(6.4, 1.0, 6.4, 9.6, 2.0, 9.6, HANDLE),
        box(7.4, 3.0, 7.4, 8.6, ribs, 8.6, METAL),
        box(5.6, ribs, 5.6, 10.4, ribs + 0.8, 10.4, ACCENT),
        box(7.0, ribs + 0.8, 7.0, 9.0, top, 9.0, METAL),
        box(7.8, top - 0.8, 7.8, 8.2, top, 8.2, ACCENT),
    ]


def hammer():
    """重力锤：握柄 + 双箍 + 大锤头。"""
    return [
        box(7.2, 0, 7.2, 8.8, 9.4, 8.8, HANDLE),
        box(6.6, 3.0, 6.6, 9.4, 3.8, 9.4, ACCENT),
        box(6.6, 7.8, 6.6, 9.4, 8.6, 9.4, ACCENT),
        box(4.6, 9.4, 6.0, 11.4, 13.6, 10.0, METAL),
        box(5.2, 13.6, 6.4, 10.8, 14.4, 9.6, ACCENT),
        box(6.8, 14.4, 7.2, 9.2, 16, 9.0, METAL),
    ]


def lance():
    """长枪：主杆 + 缠带 + 箍 + 双侧翼 + 锥形枪尖。"""
    return [
        box(7.2, 0, 7.2, 8.8, 12.0, 8.8, METAL),
        box(6.8, 2.4, 6.8, 9.2, 3.2, 9.2, HANDLE),
        box(6.6, 12.0, 6.6, 9.4, 12.8, 9.4, ACCENT),
        box(5.4, 12.8, 7.0, 6.8, 14.8, 9.0, METAL),
        box(9.2, 12.8, 7.0, 10.6, 14.8, 9.0, METAL),
        box(7.3, 12.8, 7.3, 8.7, 15.4, 8.7, METAL),
        box(7.6, 15.4, 7.6, 8.4, 16, 8.4, ACCENT),
    ]


RECIPES = {
    "training_wood_sword.json": lambda: sword(15.2),
    "bamboo_sword.json": lambda: sword(16.0),
    "reflex_blade.json": lambda: sword(16.0),
    "aluminum_bat.json": bat,
    "folding_umbrella.json": lambda: umbrella(False),
    "long_umbrella.json": lambda: umbrella(True),
    "gravity_hammer.json": hammer,
    "riot_baton.json": baton,
    "carbon_baton.json": lambda: baton(12.6),
    "stun_baton.json": lambda: baton(12.2),
    "memory_pole.json": pole,
    "inertia_lance.json": lance,
    "zero_lance.json": lance,
}


def main():
    for name, recipe in RECIPES.items():
        path = MODELS / name
        data = json.loads(path.read_text(encoding="utf-8"))
        # display / parent / textures 全部保留，只换几何
        data["elements"] = recipe()
        path.write_text(json.dumps(data, ensure_ascii=False, indent="\t") + "\n", encoding="utf-8")
        print(f"{name}: {len(data['elements'])} 个几何段")


if __name__ == "__main__":
    main()
