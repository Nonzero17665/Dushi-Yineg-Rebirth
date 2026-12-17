#!/usr/bin/env python3
"""Generate the modern city building NBT prototypes.

This is an authoring tool, not a runtime dependency.  The generated NBT files are
plain vanilla block structures consumed by CityGridFeature; Litematica/WorldEdit
are not required at runtime.
"""
from __future__ import annotations

import json
import math
import os
import random
import sys

import nbtlib
from nbtlib.tag import Byte, Compound, Int, List as NList, String

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src/main/resources/data/dushiyineng/structures/city")

AIR = "minecraft:air"

STYLES = {
    "office": {
        "floor": "minecraft:polished_andesite",
        "roof": "minecraft:polished_andesite",
        "wall": "minecraft:quartz_block",
        "spandrel": "minecraft:polished_andesite",
        "mullion": "minecraft:polished_diorite",
        "glass": "minecraft:light_blue_stained_glass",
        "dark_glass": "minecraft:tinted_glass",
        "accent": "minecraft:cyan_concrete",
        "carpet": "minecraft:light_gray_carpet",
        "interior": "minecraft:smooth_quartz",
    },
    "hotel": {
        "floor": "minecraft:polished_andesite",
        "roof": "minecraft:polished_diorite",
        "wall": "minecraft:quartz_block",
        "spandrel": "minecraft:quartz_block",
        "mullion": "minecraft:polished_diorite",
        "glass": "minecraft:light_blue_stained_glass",
        "dark_glass": "minecraft:tinted_glass",
        "accent": "minecraft:gold_block",
        "carpet": "minecraft:white_carpet",
        "interior": "minecraft:smooth_quartz",
    },
    "apartment": {
        "floor": "minecraft:polished_andesite",
        "roof": "minecraft:polished_andesite",
        "wall": "minecraft:quartz_block",
        "spandrel": "minecraft:polished_andesite",
        "mullion": "minecraft:birch_planks",
        "glass": "minecraft:light_blue_stained_glass",
        "dark_glass": "minecraft:tinted_glass",
        "accent": "minecraft:oak_planks",
        "carpet": "minecraft:light_gray_carpet",
        "interior": "minecraft:birch_planks",
    },
    "hospital": {
        "floor": "minecraft:smooth_quartz",
        "roof": "minecraft:polished_diorite",
        "wall": "minecraft:quartz_block",
        "spandrel": "minecraft:light_blue_concrete",
        "mullion": "minecraft:quartz_block",
        "glass": "minecraft:light_blue_stained_glass",
        "dark_glass": "minecraft:tinted_glass",
        "accent": "minecraft:red_concrete",
        "carpet": "minecraft:light_blue_carpet",
        "interior": "minecraft:smooth_quartz",
    },
    "civic": {
        "floor": "minecraft:polished_diorite",
        "roof": "minecraft:polished_deepslate",
        "wall": "minecraft:polished_diorite",
        "spandrel": "minecraft:quartz_block",
        "mullion": "minecraft:polished_blackstone",
        "glass": "minecraft:light_blue_stained_glass",
        "dark_glass": "minecraft:tinted_glass",
        "accent": "minecraft:gold_block",
        "carpet": "minecraft:gray_carpet",
        "interior": "minecraft:smooth_quartz",
    },
    "mall": {
        "floor": "minecraft:polished_diorite",
        "roof": "minecraft:polished_andesite",
        "wall": "minecraft:quartz_block",
        "spandrel": "minecraft:quartz_block",
        "mullion": "minecraft:polished_diorite",
        "glass": "minecraft:light_blue_stained_glass",
        "dark_glass": "minecraft:light_blue_stained_glass",
        "accent": "minecraft:cyan_concrete",
        "carpet": "minecraft:white_carpet",
        "interior": "minecraft:smooth_quartz",
    },
    "transit": {
        "floor": "minecraft:polished_andesite",
        "roof": "minecraft:polished_andesite",
        "wall": "minecraft:polished_andesite",
        "spandrel": "minecraft:polished_deepslate",
        "mullion": "minecraft:polished_blackstone",
        "glass": "minecraft:light_blue_stained_glass",
        "dark_glass": "minecraft:tinted_glass",
        "accent": "minecraft:yellow_concrete",
        "carpet": "minecraft:gray_carpet",
        "interior": "minecraft:polished_andesite",
    },
    "lab": {
        "floor": "minecraft:smooth_quartz",
        "roof": "minecraft:polished_andesite",
        "wall": "minecraft:quartz_block",
        "spandrel": "minecraft:light_blue_concrete",
        "mullion": "minecraft:polished_diorite",
        "glass": "minecraft:light_blue_stained_glass",
        "dark_glass": "minecraft:light_blue_stained_glass",
        "accent": "minecraft:cyan_concrete",
        "carpet": "minecraft:light_gray_carpet",
        "interior": "minecraft:smooth_quartz",
    },
}


def jtext(text: str) -> str:
    return json.dumps({"text": text}, ensure_ascii=False, separators=(",", ":"))


class Canvas:
    def __init__(self, width: int, depth: int, height: int, style):
        self.width = width
        self.depth = depth
        self.height = height
        self.style = STYLES[style] if isinstance(style, str) else dict(style)
        self.seed = 0
        self.blocks: dict[tuple[int, int, int], tuple[str, dict[str, str], Compound | None]] = {}
        self.reserved: set[tuple[int, int]] = set()

    def set(self, x, y, z, name, props=None, nbt=None):
        if 0 <= x < self.width and 0 <= z < self.depth and 0 <= y < self.height:
            self.blocks[(x, y, z)] = (name, props or {}, nbt)

    def air(self, x, y, z):
        self.set(x, y, z, AIR)

    def fill(self, x0, y0, z0, x1, y1, z1, name, props=None, skip=None):
        skip = skip or set()
        for y in range(min(y0, y1), max(y0, y1) + 1):
            for x in range(min(x0, x1), max(x0, x1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    if (x, z) in skip or (x, y, z) in skip:
                        continue
                    self.set(x, y, z, name, props)

    def slab(self, y, x0, z0, x1, z1, name, skip=None):
        self.fill(x0, y, z0, x1, y, z1, name, skip=skip)

    def wall_line(self, y0, x0, z0, x1, z1, name, height=3):
        for y in range(y0, y0 + height):
            for x in range(min(x0, x1), max(x0, x1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    if x0 == x1 or z0 == z1:
                        self.set(x, y, z, name)

    def sign(self, x, y, z, lines, rotation=8):
        messages = [jtext(line) for line in lines[:4]]
        while len(messages) < 4:
            messages.append(jtext(""))
        front = Compound({
            "messages": NList[String]([String(msg) for msg in messages]),
            "color": String("black"),
            "has_glowing_text": Byte(0),
        })
        back = Compound({
            "messages": NList[String]([String(jtext(""))] * 4),
            "color": String("black"),
            "has_glowing_text": Byte(0),
        })
        tag = Compound({
            "id": String("minecraft:sign"),
            "is_waxed": Byte(1),
            "front_text": front,
            "back_text": back,
        })
        self.set(x, y, z, "minecraft:oak_sign",
                 {"rotation": str(rotation % 16), "waterlogged": "false"}, tag)

    def export(self, path, data_version=3955):
        palette = []
        state_ids = {}
        entries = []
        for (x, y, z), (name, props, nbt) in sorted(self.blocks.items(), key=lambda item: item[0]):
            key = (name, tuple(sorted(props.items())))
            if key not in state_ids:
                state_ids[key] = len(palette)
                palette_entry = {"Name": name}
                if props:
                    palette_entry["Properties"] = props
                palette.append(palette_entry)
            entry = {
                "pos": [x, y, z],
                "state": state_ids[key],
            }
            if nbt is not None:
                entry["nbt"] = nbt
            entries.append(entry)
        root = Compound({
            "size": NList[Int]([Int(self.width), Int(self.height), Int(self.depth)]),
            "palette": NList[Compound]([
                Compound({
                    "Name": String(p["Name"]),
                    **({"Properties": Compound({k: String(v) for k, v in p["Properties"].items()})}
                       if "Properties" in p else {}),
                }) for p in palette
            ]),
            "blocks": NList[Compound]([Compound({
                "pos": NList[Int]([Int(v) for v in b["pos"]]),
                "state": Int(b["state"]),
                **({"nbt": b["nbt"]} if "nbt" in b else {}),
            }) for b in entries]),
            "entities": NList[Compound]([]),
            "DataVersion": Int(data_version),
        })
        os.makedirs(os.path.dirname(path), exist_ok=True)
        nbtlib.File(root).save(path, gzipped=True)
        print(f"{os.path.basename(path):24s} {self.width}x{self.depth}x{self.height}  {len(entries):6d} blocks")

    def facade(self, *args, **kwargs):
        facade(self, *args, **kwargs)

    def partition(self, *args, **kwargs):
        partition(self, *args, **kwargs)

    def building_neon(self, x, y, z, seed=0):
        # 原版光源替代自定义霓虹方块：冷青、珠光、暖金、林绿四色。
        colors = ("minecraft:sea_lantern", "minecraft:pearlescent_froglight",
                  "minecraft:ochre_froglight", "minecraft:shroomlight")
        self.set(x, y, z, colors[abs(seed) % 4])

    def billboard(self, x, y, z, ad=0, facing="north"):
        tag = Compound({
            "id": String("dushiyineng:city_billboard"),
            "ad": Int(ad),
        })
        self.set(x, y, z, "dushiyineng:city_billboard",
                 {"facing": facing}, tag)


def is_core(x, z):
    return 13 <= x <= 17 and 14 <= z <= 17


def is_stair(x, z):
    return 2 <= x <= 6 and 9 <= z <= 13


def reserved_floor(x, z):
    return is_core(x, z) or is_stair(x, z)


def stairs(c: Canvas, y: int):
    """Build one straight flight from the floor at y-4 to the floor at y.

    楼梯井在西北角 (x=2..6, z=9..13)，门开向中央走廊 (z=13, x=4)。
    旧的 3 步直跑只有 3m 升 4m，配合 32x32 模块统一使用。
    """
    if y < 4:
        return
    stair_props = {"facing": "north", "half": "bottom", "shape": "straight", "waterlogged": "false"}
    c.air(4, y, 11)
    c.set(4, y - 3, 13, "minecraft:polished_andesite_stairs", stair_props)
    c.set(4, y - 2, 12, "minecraft:polished_andesite_stairs", stair_props)
    c.set(4, y - 1, 11, "minecraft:polished_andesite_stairs", stair_props)
    # 楼梯井侧墙与顶部照明
    for yy in range(y - 3, y):
        c.set(3, yy, 12, c.style["wall"])
        c.set(5, yy, 12, c.style["wall"])
    c.air(4, y + 1, 11)


def floor_slab(c: Canvas, y: int, x0: int, z0: int, x1: int, z1: int, skip=None):
    skip = set(skip or set())
    mats = c.style["floor"]
    c.fill(x0, y, z0, x1, y, z1, mats, skip=skip)
    # 吊顶灯：放在本层天花板下方（y+3），更接近现实办公/酒店的嵌入式灯盘；
    # 室内隔墙后画会覆盖落在墙里的那一盏，留下的灯正好在房间/走廊上。
    for x in range(x0 + 3, x1, 6):
        for z in range(z0 + 3, z1, 6):
            if (x, z) not in skip and not reserved_floor(x, z):
                c.set(x, y + 3, z, "minecraft:sea_lantern")


def facade(c: Canvas, y: int, x0: int, z0: int, x1: int, z1: int, ground=False, level=0):
    st = c.style
    entrance = ground and level == 0
    for x in range(x0, x1 + 1):
        for z in (z0, z1):
            _facade_cell(c, x, y, z, x0, z0, x1, z1, ground, entrance, level)
    for z in range(z0 + 1, z1):
        for x in (x0, x1):
            _facade_cell(c, x, y, z, x0, z0, x1, z1, ground, entrance, level)


def _facade_cell(c: Canvas, x, y, z, x0, z0, x1, z1, ground, entrance, level):
    st = c.style
    corner = x in (x0, x1) and z in (z0, z1)
    if corner:
        for yy in range(y + 1, y + 4):
            c.set(x, yy, z, st["mullion"])
        return
    # 入口开口：北立面中间 5 格，保持 3 格通高。
    if entrance and z == z0 and abs(x - (x0 + x1) // 2) <= 2:
        for yy in range(y + 1, y + 4):
            c.set(x, yy, z, AIR)
        c.set(x, y + 3, z + 1, "minecraft:smooth_quartz_slab",
              {"type": "bottom", "waterlogged": "false"})
        return
    along_x = z in (z0, z1)
    coordinate = x if along_x else z
    mullion = coordinate % 4 == 0
    for yy in range(y + 1, y + 4):
        offset = yy - y
        if mullion or (not ground and offset == 1):
            c.set(x, yy, z, st["mullion"] if mullion else st["spandrel"])
        else:
            c.set(x, yy, z, st["dark_glass"] if (level + coordinate + c.seed) % 5 == 0 else st["glass"])


def partition(c: Canvas, y: int, x0: int, z0: int, x1: int, z1: int, mat=None, height=3):
    mat = mat or c.style["wall"]
    for yy in range(y + 1, y + 1 + height):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for z in range(min(z0, z1), max(z0, z1) + 1):
                if x0 == x1 or z0 == z1:
                    c.set(x, yy, z, mat)


def desk(c: Canvas, x, y, z, width=2):
    c.set(x, y, z, "minecraft:smooth_quartz")
    if width > 1:
        c.set(x + 1, y, z, "minecraft:smooth_quartz")
    c.set(x, y + 1, z, "minecraft:polished_blackstone")
    c.set(x + 1, y + 1, z, "minecraft:polished_blackstone")


def chair(c: Canvas, x, y, z, facing="south"):
    c.set(x, y, z, "minecraft:oak_stairs",
          {"facing": facing, "half": "bottom", "shape": "straight", "waterlogged": "false"})


def plant(c: Canvas, x, y, z, kind="minecraft:potted_fern"):
    c.set(x, y, z, kind)


def bed(c: Canvas, x, y, z, facing="south"):
    dx, dz = {"south": (0, 1), "north": (0, -1), "east": (1, 0), "west": (-1, 0)}[facing]
    c.set(x, y, z, "minecraft:white_bed",
          {"facing": facing, "part": "foot", "occupied": "false"})
    c.set(x + dx, y, z + dz, "minecraft:white_bed",
          {"facing": facing, "part": "head", "occupied": "false"})


def roof(c: Canvas, y: int, x0: int, z0: int, x1: int, z1: int, style: str, skip=None):
    st = c.style
    c.fill(x0, y, z0, x1, y, z1, st["roof"], skip=skip)
    # 女儿墙：2m 高，压住屋面轮廓
    for x in range(x0, x1 + 1):
        for z in (z0, z1):
            c.set(x, y + 1, z, st["mullion"])
            c.set(x, y + 2, z, st["mullion"])
    for z in range(z0 + 1, z1):
        for x in (x0, x1):
            c.set(x, y + 1, z, st["mullion"])
            c.set(x, y + 2, z, st["mullion"])
    # 顶部灯带
    for x in range(x0 + 2, x1 - 1, 5):
        c.set(x, y + 1, z0 + 1, "minecraft:sea_lantern")
    if x1 - x0 < 12:
        return
    # 设备间/机房：所有类型都有，放在西北角
    c.fill(x0 + 2, y + 1, z0 + 2, x0 + 9, y + 2, z0 + 8, "minecraft:iron_block")
    c.fill(x0 + 3, y + 3, z0 + 3, x0 + 8, y + 3, z0 + 7, "minecraft:polished_andesite")
    for x in (x0 + 3, x0 + 6, x0 + 8):
        c.set(x, y + 1, z0 + 8, "minecraft:iron_trapdoor",
              {"facing": "north", "half": "bottom", "open": "false", "waterlogged": "false"})
    c.set(x0 + 2, y + 3, z0 + 2, "minecraft:lightning_rod")
    c.set(x0 + 9, y + 3, z0 + 8, "minecraft:sea_lantern")
    # 太阳能板阵列：现代办公楼/实验室/商场的屋顶标配
    if style in ("office", "hotel", "hospital", "civic", "bank", "lab", "retail", "mall"):
        for x in range(x0 + 12, x1 - 1, 4):
            for z in range(z0 + 2, z0 + 9, 3):
                c.set(x, y + 1, z, "minecraft:blue_concrete")
                c.set(x + 1, y + 1, z, "minecraft:blue_concrete")
                c.set(x, y + 1, z + 1, "minecraft:blue_concrete")
                c.set(x + 1, y + 1, z + 1, "minecraft:blue_concrete")
                c.set(x, y + 2, z, "minecraft:iron_block")
                c.set(x + 1, y + 2, z + 1, "minecraft:iron_block")
    if style in ("apartment", "academy", "library"):
        # 屋顶花园：树池、花箱、长椅、廊架
        for x in range(x0 + 13, x1 - 1, 5):
            for z in (z0 + 4, z0 + 9, z0 + 14):
                c.set(x, y + 1, z, "minecraft:oak_log")
                c.set(x, y + 2, z, "minecraft:oak_leaves")
                c.set(x, y + 3, z, "minecraft:oak_leaves")
                c.set(x + 2, y + 1, z + 2, "minecraft:quartz_block")
                c.set(x + 2, y + 2, z + 2, "minecraft:potted_bamboo")
        for x in range(x0 + 14, x1 - 2, 6):
            c.set(x, y + 1, z0 + 6, "minecraft:spruce_stairs",
                  {"facing": "south", "half": "bottom", "shape": "straight", "waterlogged": "false"})
            c.set(x + 1, y + 1, z0 + 6, "minecraft:spruce_stairs",
                  {"facing": "south", "half": "bottom", "shape": "straight", "waterlogged": "false"})
        for x in range(x0 + 12, x1 - 2, 4):
            for z in range(z0 + 12, z0 + 16):
                c.set(x, y + 2, z, "minecraft:oak_fence")
                if z == z0 + 12:
                    c.set(x, y + 3, z, "minecraft:oak_log")
    if style == "hospital":
        # 停机坪：红白方格 + H 标识
        hx0, hx1 = x0 + 13, x0 + 27
        hz0, hz1 = z0 + 17, z0 + 27
        for x in range(hx0, hx1 + 1):
            for z in range(hz0, hz1 + 1):
                edge = x in (hx0, hx1) or z in (hz0, hz1)
                c.set(x, y + 1, z, "minecraft:red_concrete" if edge else "minecraft:polished_andesite")
        for x in (x0 + 17, x0 + 23):
            for z in range(hz0 + 3, hz1 - 2):
                c.set(x, y + 2, z, "minecraft:quartz_block")
        for z in range(hz0 + 4, hz0 + 6):
            for x in range(x0 + 19, x0 + 22):
                c.set(x, y + 2, z, "minecraft:quartz_block")
    if style == "hotel":
        # 屋顶酒吧：木平台 + 吧台 + 沙发
        for x in range(x0 + 12, x1 - 1):
            for z in range(z0 + 12, z0 + 20):
                c.set(x, y + 1, z, "minecraft:spruce_planks")
        for x in range(x0 + 14, x0 + 22):
            c.set(x, y + 1, z0 + 13, "minecraft:smooth_quartz")
        c.set(x0 + 18, y + 2, z0 + 13, "minecraft:sea_lantern")
        for x in (x0 + 24, x0 + 26):
            for z in (z0 + 15, z0 + 18):
                c.set(x, y + 1, z, "minecraft:light_gray_wool")
                c.set(x + 1, y + 1, z, "minecraft:light_gray_wool")
    if style == "industrial":
        # 水塔与排风机
        for x in range(x0 + 13, x0 + 19):
            for z in range(z0 + 12, z0 + 18):
                c.set(x, y + 1, z, "minecraft:iron_block")
        c.set(x0 + 16, y + 2, z0 + 15, "minecraft:cauldron")
        for x in (x0 + 22, x0 + 25):
            c.set(x, y + 2, z0 + 8, "minecraft:iron_bars")


def part_stairs(c: Canvas, clear_floor: bool = True):
    """Parts 楼层模块的楼梯：本层地面 +1..+3，通往上一层；并打穿本层落脚口。"""
    stairs(c, 4)
    if clear_floor:
        c.air(4, 0, 11)


# ============================================================================
# 32×32 现代楼层模块（层高 4m）
#
# 参考现实办公/酒店/住宅平面：
# - 楼层 32m × 32m（约 1024㎡），层高 4m（符合办公 3.8–4.5m slab-to-slab）
# - 中央 4m 走廊 + 南北各约 12m 进深房间（窗到核心筒 ≤ 12m）
# - 电梯厅固定在 (15,15)，楼梯井在西北角 (4,11..13)，走廊门朝向 z=13/z=18
# - 所有家具都在 y+1（地面层），吊顶灯在 y+3
# ============================================================================
def _wall_x(c: Canvas, y: int, z: int, x0: int, x1: int, gaps=(), mat=None):
    """沿 x 方向的隔墙（固定 z），gaps 里的 x 是门洞。"""
    mat = mat or c.style["wall"]
    gaps = set(gaps)
    for yy in range(y + 1, y + 4):
        for x in range(x0, x1 + 1):
            if x in gaps:
                continue
            c.set(x, yy, z, mat)


def _wall_z(c: Canvas, y: int, x: int, z0: int, z1: int, gaps=(), mat=None):
    """沿 z 方向的隔墙（固定 x），gaps 里的 z 是门洞。"""
    mat = mat or c.style["wall"]
    gaps = set(gaps)
    for yy in range(y + 1, y + 4):
        for z in range(z0, z1 + 1):
            if z in gaps:
                continue
            c.set(x, yy, z, mat)


def _stairwell_shell(c: Canvas, y: int):
    mat = c.style["wall"]
    for yy in range(y + 1, y + 4):
        for z in range(9, 13):
            c.set(2, yy, z, mat)
            c.set(6, yy, z, mat)
        for x in range(2, 7):
            c.set(x, yy, 9, mat)
    # 头顶照明，让楼梯井不至于漆黑
    c.set(4, y + 3, 10, "minecraft:sea_lantern")


def _corridor(c: Canvas, y: int, mat=None):
    """中央走廊：z=14..17，x=1..30；两端与核心筒留出通行宽度。"""
    c.fill(1, y + 1, 14, 30, y + 1, 17, mat or c.style["carpet"])
    for x in range(3, 30, 5):
        c.set(x, y + 3, 16, "minecraft:sea_lantern")


def _lamp(c: Canvas, y: int, x: int, z: int):
    c.set(x, y + 3, z, "minecraft:sea_lantern")


def _ceiling_grid(c: Canvas, y: int):
    """模块楼层的吊顶灯网格；室内隔墙后画会覆盖落在墙上的灯。"""
    for x in range(3, 31, 6):
        for z in range(3, 31, 6):
            if not reserved_floor(x, z):
                c.set(x, y + 3, z, "minecraft:sea_lantern")


def _desk_station(c: Canvas, y: int, x: int, z: int, facing="south"):
    """工位：2m 桌面 + 显示器 + 椅子。facing 表示椅子在桌子哪一侧。"""
    desk(c, x, y + 1, z, width=2)
    if facing == "south":
        chair(c, x, y + 1, z - 1, "south")
    elif facing == "north":
        chair(c, x, y + 1, z + 1, "north")
    elif facing == "west":
        c.set(x + 2, y + 1, z, "minecraft:oak_stairs",
              {"facing": "west", "half": "bottom", "shape": "straight", "waterlogged": "false"})
    else:
        c.set(x - 1, y + 1, z, "minecraft:oak_stairs",
              {"facing": "east", "half": "bottom", "shape": "straight", "waterlogged": "false"})


def _sofa(c: Canvas, y: int, x: int, z: int, width=3, facing="south",
          mat="minecraft:light_gray_wool"):
    for i in range(width):
        c.set(x + i, y + 1, z, mat)
    if facing == "south":
        for i in range(width):
            c.set(x + i, y + 2, z + 1, mat)
    elif facing == "north":
        for i in range(width):
            c.set(x + i, y + 2, z - 1, mat)


def _coffee_table(c: Canvas, y: int, x: int, z: int, width=2, depth=1):
    for i in range(width):
        for j in range(depth):
            c.set(x + i, y + 1, z + j, "minecraft:smooth_quartz_slab",
                  {"type": "bottom", "waterlogged": "false"})


def _tv(c: Canvas, y: int, x: int, z: int):
    c.set(x, y + 1, z, "minecraft:polished_blackstone")
    c.set(x, y + 2, z, "minecraft:black_stained_glass")


def _kitchen_counter(c: Canvas, y: int, x0: int, z0: int, x1: int, z1: int, sink=False):
    """L 形操作台；白色柜体 + 水槽/炉灶。"""
    for x in range(min(x0, x1), max(x0, x1) + 1):
        for z in range(min(z0, z1), max(z0, z1) + 1):
            c.set(x, y + 1, z, "minecraft:quartz_block")
    if sink:
        c.set(x0, y + 1, z0, "minecraft:water_cauldron")
    c.set(x1, y + 1, z1, "minecraft:smoker")


def _sign(c: Canvas, y: int, x: int, z: int, lines, rotation=8):
    c.sign(x, y + 1, z, lines, rotation)


def _plant(c: Canvas, y: int, x: int, z: int, kind="minecraft:potted_fern"):
    c.set(x, y + 1, z, kind)


def _office_floor(c: Canvas, y: int, level: int):
    b = y + 1
    mode = level % 3
    _corridor(c, y)
    _stairwell_shell(c, y)
    _wall_x(c, y, 13, 1, 30, gaps=(4, 13, 25))
    _wall_x(c, y, 18, 1, 30, gaps=(4, 14, 25))
    c.fill(1, b, 1, 30, b, 12, "minecraft:light_gray_carpet")
    c.fill(1, b, 19, 30, b, 30, "minecraft:light_gray_carpet")

    # 北侧东端：玻璃会议室（x=20..30）。玻璃隔断 + 长桌 + 白板。
    _wall_z(c, y, 19, 1, 12, gaps=(5,), mat="minecraft:light_blue_stained_glass")
    for x in range(22, 29):
        c.set(x, b, 5, "minecraft:smooth_quartz")
        if x % 2 == 0:
            c.set(x, b, 6, "minecraft:smooth_quartz")
            chair(c, x, b, 4, "south")
            chair(c, x, b, 7, "north")
    board = "minecraft:polished_blackstone" if mode == 2 else "minecraft:quartz_block"
    for x in range(22, 29):
        c.set(x, y + 2, 1, board)
        c.set(x, y + 3, 1, board)
    _sign(c, y, 20, 3, ["会议室", "MEETING"])
    _lamp(c, y, 25, 6)
    _plant(c, y, 29, 11)

    # 北侧主办公区：x=7..18 开放工位 + 西北角设备/打印区（x=1..6）
    if mode == 1:
        # 协作层：中间留出沙发区，只保留两列工位
        for x in (8, 16):
            for z in (3, 7, 11):
                _desk_station(c, y, x, z, "south")
        _sofa(c, y, 11, 6, width=4, facing="south")
        _coffee_table(c, y, 12, 8, width=2)
        _tv(c, y, 13, 3)
    else:
        for x in (8, 12, 16):
            for z in (3, 7, 11):
                if is_stair(x, z):
                    continue
                _desk_station(c, y, x, z, "south")
    _sign(c, y, 7, 2, ["办公区", f"OFFICE F{level}"])
    _desk_station(c, y, 3, 2, "south")
    c.set(1, b, 1, "minecraft:bookshelf")
    c.set(1, b, 2, "minecraft:bookshelf")
    _plant(c, y, 1, 8)
    _plant(c, y, 18, 1)
    _sofa(c, y, 14, 10, width=3, facing="north")

    # 南侧西端：茶水间（x=1..8）
    _wall_z(c, y, 9, 19, 30, gaps=(24,))
    _kitchen_counter(c, y, 1, 30, 8, 30, sink=True)
    c.set(4, b, 30, "minecraft:smoker")
    c.set(6, b, 30, "minecraft:barrel")
    c.set(8, b, 30, "minecraft:quartz_block")
    c.set(8, y + 2, 30, "minecraft:quartz_block")
    for x in (2, 3, 4, 5):
        c.set(x, b, 24, "minecraft:smooth_quartz")
    for x in (2, 4):
        chair(c, x, b, 23, "south")
        chair(c, x, b, 25, "north")
    _sign(c, y, 2, 20, ["茶水间", "PANTRY"])
    _plant(c, y, 1, 29)
    _lamp(c, y, 5, 26)

    # 南侧中部：开放工位（x=10..20）
    for x in (10, 14, 18):
        for z in (21, 25, 29):
            _desk_station(c, y, x, z, "south")
    _sign(c, y, 11, 20, ["开放办公", "OPEN OFFICE"])

    # 南侧东端：打印储藏 + 洗手间（x=21..30）
    _wall_z(c, y, 20, 19, 30, gaps=(27,))
    _wall_x(c, y, 23, 21, 30, gaps=(25,))
    for x in range(22, 30):
        c.set(x, b, 20, "minecraft:barrel")
    c.set(23, b, 21, "minecraft:chest")
    _sign(c, y, 22, 21, ["储藏 / 打印", "STORAGE"])
    for x in (23, 27):
        _wall_z(c, y, x, 25, 30, gaps=(26,), mat="minecraft:quartz_block")
    for x in (21, 22, 28, 29):
        c.set(x, b, 30, "minecraft:cauldron")
    _sign(c, y, 21, 29, ["洗手间", "RESTROOM"])
    _plant(c, y, 30, 24)

    # 走廊：电梯厅标识、长椅、绿植
    _sign(c, y, 13, 14, ["电梯厅", "ELEVATOR"])
    _sign(c, y, 2, 16, [f"F{level}", "DISTRICT 7"])
    for x in (9, 10, 20, 21):
        c.set(x, b, 16, "minecraft:spruce_stairs",
              {"facing": "south", "half": "bottom", "shape": "straight", "waterlogged": "false"})
    _plant(c, y, 28, 16)
    _plant(c, y, 1, 16)


def _hotel_room(c: Canvas, y: int, xa: int, xb: int, north: bool, level: int, index: int):
    """一间酒店客房：入口/卫浴带 + 卧室区，窗在南/北立面。"""
    b = y + 1
    def zz(rel):
        return (1 + rel) if north else (30 - rel)
    # 房内墙：与邻居之间；门洞朝走廊在更外层由 _wall_x 负责。
    # 卫浴/玄关带（rel 9..11）与卧室（rel 0..8）之间隔墙在 rel=9，留门洞。
    _wall_x(c, y, zz(9), xa, xb, gaps={(xa + xb) // 2})
    # 客房主体：浅色地毯
    c.fill(xa, b, min(zz(0), zz(11)), xb, b, max(zz(0), zz(11)), "minecraft:white_carpet")
    # 床（偶数层大床，奇数层双床）
    center = (xa + xb) // 2
    if level % 2 == 0:
        bed(c, center - 1, b, zz(2), "south" if north else "north")
        bed(c, center, b, zz(2), "south" if north else "north")
    else:
        bed(c, xa + 1, b, zz(2), "south" if north else "north")
        bed(c, xa + 3, b, zz(2), "south" if north else "north")
    # 窗边书桌 + 椅子
    c.set(xb - 1, b, zz(1), "minecraft:smooth_quartz")
    c.set(xb - 2, b, zz(1), "minecraft:smooth_quartz")
    c.set(xb - 1, y + 2, zz(1), "minecraft:polished_blackstone")
    chair(c, xb - 1, b, zz(2), "north" if north else "south")
    # 行李架 / 迷你吧 / 电视
    c.set(xa, b, zz(8), "minecraft:barrel")
    _tv(c, y, xa, zz(6))
    _plant(c, y, xb, zz(8))
    if level % 3 == 2:
        # 套房布局：多一组沙发
        _sofa(c, y, xa + 1, zz(6), width=2, facing="south" if north else "north")
    # 卫浴带：玻璃隔断、洗手池、淋浴、马桶
    _wall_z(c, y, xb, zz(9), zz(11), gaps=(zz(10),), mat="minecraft:light_blue_stained_glass")
    c.set(xa + 1, b, zz(11), "minecraft:water_cauldron")
    c.set(xb - 1, b, zz(11), "minecraft:cauldron")
    c.set(xa + 1, b, zz(10), "minecraft:iron_trapdoor",
          {"facing": "north" if north else "south", "half": "bottom", "open": "false", "waterlogged": "false"})
    _sign(c, y, xa + 1, zz(10), ["客房", f"ROOM {level}{index:02d}"])


def _hotel_floor(c: Canvas, y: int, level: int):
    b = y + 1
    _corridor(c, y)
    _stairwell_shell(c, y)
    # 北侧 4 间（避开西北角楼梯井/布草间），南侧 5 间
    north_spans = [(7, 12), (14, 19), (21, 25), (27, 30)]
    south_spans = [(1, 5), (7, 11), (13, 17), (19, 23), (25, 30)]
    north_doors = tuple((a + b_) // 2 for a, b_ in north_spans)
    south_doors = tuple((a + b_) // 2 for a, b_ in south_spans)
    _wall_x(c, y, 13, 1, 30, gaps=(4,) + north_doors)
    _wall_x(c, y, 18, 1, 30, gaps=south_doors)
    c.fill(1, b, 1, 30, b, 12, "minecraft:white_carpet")
    c.fill(1, b, 19, 30, b, 30, "minecraft:white_carpet")
    for index, (a, b_) in enumerate(north_spans):
        if index > 0:
            _wall_z(c, y, a - 1, 1, 12)
        _hotel_room(c, y, a, b_, True, level, index + 1)
    for index, (a, b_) in enumerate(south_spans):
        if index > 0:
            _wall_z(c, y, a - 1, 19, 30)
        _hotel_room(c, y, a, b_, False, level, index + 5)
    # 西北角布草/服务间（楼梯井北侧）
    _wall_z(c, y, 6, 1, 8, gaps=(5,))
    for x in range(1, 6):
        c.set(x, b, 8, "minecraft:quartz_block")
    for x in (1, 2, 3):
        c.set(x, b, 1, "minecraft:barrel")
    _sign(c, y, 2, 5, ["布草间", "LINEN"])
    _sign(c, y, 2, 15, ["客房区", f"GUEST FLOORS F{level}"])
    _sign(c, y, 24, 15, ["电梯厅", "ELEVATOR"])
    _plant(c, y, 29, 16)
    _plant(c, y, 1, 16)
    for x in (10, 11, 20, 21):
        c.set(x, b, 17, "minecraft:spruce_stairs",
              {"facing": "north", "half": "bottom", "shape": "straight", "waterlogged": "false"})


def _apartment_unit(c: Canvas, y: int, xa: int, xb: int, north: bool, level: int, index: int,
                    extra_study: bool = False):
    """一套住宅：卧室靠窗，客餐厅居中，厨房/卫浴靠走廊。"""
    b = y + 1
    def zz(rel):
        return (1 + rel) if north else (30 - rel)
    center = (xa + xb) // 2
    c.fill(xa, y, min(zz(0), zz(11)), xb, y, max(zz(0), zz(11)), "minecraft:birch_planks")
    # 卧室：两间/一张大床，靠窗有自然光
    if xb - xa >= 10:
        bed(c, xa + 1, b, zz(2), "south" if north else "north")
        bed(c, xa + 4, b, zz(2), "south" if north else "north")
    else:
        bed(c, center - 1, b, zz(2), "south" if north else "north")
    # 衣柜
    c.set(xb, b, zz(2), "minecraft:barrel")
    c.set(xb, b, zz(3), "minecraft:barrel")
    # 客餐厅：沙发 + 茶几 + 电视
    _sofa(c, y, xa + 1, zz(6), width=3, facing="south" if north else "north")
    _coffee_table(c, y, xa + 2, zz(7), width=2)
    _tv(c, y, xa + 4, zz(5))
    # 餐桌
    c.set(center + 2, b, zz(8), "minecraft:smooth_quartz_slab",
          {"type": "bottom", "waterlogged": "false"})
    c.set(center + 3, b, zz(8), "minecraft:smooth_quartz_slab",
          {"type": "bottom", "waterlogged": "false"})
    chair(c, center + 2, b, zz(9), "north" if north else "south")
    # 厨房：沿右墙操作台 + 冰箱
    for z in range(zz(8), zz(11) + 1, -1 if not north else 1):
        c.set(xb, b, z, "minecraft:quartz_block")
    c.set(xb, b, zz(8), "minecraft:smoker")
    c.set(xb, b, zz(11), "minecraft:barrel")
    # 卫浴：靠走廊的封闭小间
    _wall_x(c, y, zz(10), xa, min(xa + 3, xb), gaps=(xa + 1,))
    if xa + 3 <= xb:
        _wall_z(c, y, xa + 3, zz(10), zz(11), gaps=(zz(11),))
    c.set(xa + 2, b, zz(11), "minecraft:cauldron")
    c.set(xa + 1, b, zz(11), "minecraft:water_cauldron")
    mode = level % 3
    if mode == 1:
        # 书桌/书架版本
        c.set(xa, b, zz(4), "minecraft:bookshelf")
        c.set(xa, b, zz(5), "minecraft:bookshelf")
        desk(c, xa, b, zz(8), width=2)
    elif mode == 2:
        # 绿植/阅读角版本
        _plant(c, y, xa, zz(4))
        c.set(xb, b, zz(4), "minecraft:bookshelf")
        c.set(xb, b, zz(5), "minecraft:bookshelf")
    _sign(c, y, min(xb, center + 1), zz(11), ["住宅", f"UNIT {level}{index:02d}"])
    if extra_study:
        # 给 A 户附加的西北角书房（原本会被楼梯井浪费掉的一块）
        c.fill(1, y, 1, 6, y, 8, "minecraft:oak_planks")
        c.set(1, b, 1, "minecraft:bookshelf")
        c.set(2, b, 1, "minecraft:bookshelf")
        c.set(3, b, 1, "minecraft:bookshelf")
        desk(c, 1, b, 4, width=2)
        chair(c, 2, b, 5, "north")


def _apartment_floor(c: Canvas, y: int, level: int):
    b = y + 1
    _corridor(c, y)
    _stairwell_shell(c, y)
    # 北侧两户（x=7..18、20..30），南侧三户（x=1..9、11..19、21..30）
    north_units = [(7, 18, 12), (20, 30, 25)]
    south_units = [(1, 9, 5), (11, 19, 15), (21, 30, 25)]
    _wall_x(c, y, 13, 1, 30, gaps=(4, 12, 25))
    _wall_x(c, y, 18, 1, 30, gaps=(5, 15, 25))
    c.fill(1, y, 1, 30, y, 12, "minecraft:birch_planks")
    c.fill(1, y, 19, 30, y, 30, "minecraft:birch_planks")
    _wall_z(c, y, 19, 1, 12)
    for index, (a, b_, _door) in enumerate(north_units):
        _apartment_unit(c, y, a, b_, True, level, index + 1, extra_study=(index == 0))
    _wall_z(c, y, 10, 19, 30)
    _wall_z(c, y, 20, 19, 30)
    for index, (a, b_, _door) in enumerate(south_units):
        _apartment_unit(c, y, a, b_, False, level, index + 3)
    # 西北角服务间（楼梯井北侧）：洗衣房/储物
    for x in range(1, 7):
        c.set(x, b, 8, "minecraft:barrel")
    _sign(c, y, 2, 7, ["洗衣/储物", "LAUNDRY"])
    _sign(c, y, 2, 15, ["住宅层", f"RESIDENCES F{level}"])
    _sign(c, y, 22, 15, ["电梯厅", "ELEVATOR"])
    _plant(c, y, 29, 16)
    for x in (10, 11, 20, 21):
        c.set(x, b, 16, "minecraft:spruce_stairs",
              {"facing": "south", "half": "bottom", "shape": "straight", "waterlogged": "false"})


def _hospital_ward(c: Canvas, y: int, xa: int, xb: int, north: bool, level: int, index: int):
    b = y + 1
    def zz(rel):
        return (1 + rel) if north else (30 - rel)
    c.fill(xa, y, min(zz(0), zz(11)), xb, y, max(zz(0), zz(11)), "minecraft:smooth_quartz")
    # 三张病床靠窗
    for i, x in enumerate((xa + 1, xa + 4, xa + 7)):
        if x > xb - 1:
            continue
        bed(c, x, b, zz(2), "south" if north else "north")
        c.set(x + 1, b, zz(1), "minecraft:light_blue_concrete")
        c.set(x + 1, y + 2, zz(1), "minecraft:quartz_block")
        # 吊帘杆（白色玻璃作隔断）
        if i < 2 and x + 2 < xb:
            _wall_z(c, y, x + 2, zz(0), zz(4), gaps=(zz(2),), mat="minecraft:white_stained_glass")
    # 护士/医疗设备
    c.set(xb, b, zz(8), "minecraft:barrel")
    c.set(xb - 1, b, zz(8), "minecraft:cauldron")
    _sign(c, y, xa + 1, zz(10), ["病房", f"WARD {level}{index:02d}"])


def _hospital_clinic(c: Canvas, y: int, xa: int, xb: int, north: bool, level: int, index: int):
    b = y + 1
    def zz(rel):
        return (1 + rel) if north else (30 - rel)
    c.fill(xa, b, min(zz(0), zz(11)), xb, b, max(zz(0), zz(11)), "minecraft:light_blue_carpet")
    # 诊桌 + 医患椅
    desk(c, xa + 1, b, zz(6), width=2)
    chair(c, xa + 1, b, zz(7), "north" if north else "south")
    chair(c, xa + 3, b, zz(5), "south" if north else "north")
    # 检查床 + 柜子
    bed(c, xb - 2, b, zz(2), "south" if north else "north")
    c.set(xb, b, zz(2), "minecraft:quartz_block")
    c.set(xa + 1, b, zz(2), "minecraft:cauldron")
    _sign(c, y, xa + 1, zz(10), ["诊室", f"CLINIC {level}{index:02d}"])


def _hospital_floor(c: Canvas, y: int, level: int):
    b = y + 1
    _corridor(c, y)
    _stairwell_shell(c, y)
    # 北侧三间病房（x=7..16 避开楼梯井、18..23、25..30）
    north_wards = [(7, 16), (18, 23), (25, 30)]
    _wall_x(c, y, 13, 1, 30, gaps=(4, 11, 20, 27))
    _wall_x(c, y, 18, 1, 30, gaps=(5, 13, 21, 28))
    c.fill(1, y, 1, 30, y, 12, "minecraft:smooth_quartz")
    c.fill(1, y, 19, 30, y, 30, "minecraft:smooth_quartz")
    for index, (a, b_) in enumerate(north_wards):
        if index > 0:
            _wall_z(c, y, a - 1, 1, 12)
        _hospital_ward(c, y, a, b_, True, level, index + 1)
    # 南侧四间诊室
    south_clinics = [(1, 7), (9, 15), (17, 23), (25, 30)]
    for index, (a, b_) in enumerate(south_clinics):
        if index > 0:
            _wall_z(c, y, a - 1, 19, 30)
        _hospital_clinic(c, y, a, b_, False, level, index + 1)
    # 走廊护士站
    for x in range(13, 18):
        c.set(x, b, 14, "minecraft:smooth_quartz")
    _sign(c, y, 13, 15, ["护士站", "NURSE STATION"])
    _sign(c, y, 2, 16, ["住院部", f"INPATIENT F{level}"])
    _plant(c, y, 29, 16)
    _plant(c, y, 1, 16)


def _civic_floor(c: Canvas, y: int, level: int):
    b = y + 1
    _corridor(c, y)
    _stairwell_shell(c, y)
    _wall_x(c, y, 13, 1, 30, gaps=(4, 12, 25))
    _wall_x(c, y, 18, 1, 30, gaps=(8, 17, 26))
    c.fill(1, b, 1, 30, b, 12, "minecraft:gray_carpet")
    c.fill(1, b, 19, 30, b, 30, "minecraft:gray_carpet")
    # 北侧东端会议室
    _wall_z(c, y, 19, 1, 12, gaps=(5,), mat="minecraft:light_blue_stained_glass")
    for x in range(22, 29):
        c.set(x, b, 5, "minecraft:smooth_quartz")
        if x % 2 == 0:
            c.set(x, b, 6, "minecraft:smooth_quartz")
            chair(c, x, b, 4, "south")
            chair(c, x, b, 7, "north")
    _sign(c, y, 20, 3, ["会议室", "MEETING"])
    # 北侧档案/阅览区
    for x in (8, 12, 16):
        for z in (2, 5, 8):
            if not is_stair(x, z):
                c.set(x, b, z, "minecraft:bookshelf")
                c.set(x, b, z + 1, "minecraft:bookshelf")
    for x in (10, 14):
        c.set(x, b, 11, "minecraft:smooth_quartz")
        c.set(x + 1, b, 11, "minecraft:smooth_quartz")
        chair(c, x, b, 10, "south")
    _sign(c, y, 7, 2, ["档案 / 阅览", "ARCHIVE"])
    # 西北服务间（x=1..6,z=1..8）
    _wall_z(c, y, 6, 1, 8, gaps=(5,))
    for x in (1, 2, 3):
        c.set(x, b, 1, "minecraft:barrel")
    _sign(c, y, 2, 5, ["设备间", "SERVICE"])
    # 南侧窗口服务
    for x in range(2, 15, 3):
        c.set(x, b, 24, "minecraft:smooth_quartz")
        c.set(x + 1, b, 24, "minecraft:smooth_quartz")
        c.set(x, y + 2, 24, "minecraft:polished_blackstone")
        chair(c, x, b, 25, "north")
    _sign(c, y, 2, 20, ["窗口服务", "SERVICE"])
    # 南侧东端办公室
    _wall_z(c, y, 16, 19, 30, gaps=(24,))
    _wall_z(c, y, 23, 19, 30, gaps=(24,))
    for x in (18, 21):
        desk(c, x, b, 21, width=2)
        chair(c, x, b, 22, "north")
    for x in (25, 28):
        desk(c, x, b, 21, width=2)
        chair(c, x, b, 22, "north")
    _sign(c, y, 2, 15, ["政务服务", f"CIVIC F{level}"])
    _plant(c, y, 29, 16)
    _plant(c, y, 1, 16)
    for x in (10, 11):
        c.set(x, b, 16, "minecraft:spruce_stairs",
              {"facing": "south", "half": "bottom", "shape": "straight", "waterlogged": "false"})


def _library_floor(c: Canvas, y: int, level: int):
    b = y + 1
    _corridor(c, y)
    _stairwell_shell(c, y)
    _wall_x(c, y, 13, 1, 30, gaps=(4, 10, 20, 26))
    _wall_x(c, y, 18, 1, 30, gaps=(9, 18, 27))
    c.fill(1, y, 1, 30, y, 12, "minecraft:birch_planks")
    c.fill(1, y, 19, 30, y, 30, "minecraft:birch_planks")
    # 西北角馆员办公室/采编室
    _wall_z(c, y, 6, 1, 8, gaps=(5,))
    desk(c, 2, b, 2, width=2)
    chair(c, 2, b, 3, "north")
    c.set(1, b, 1, "minecraft:bookshelf")
    c.set(2, b, 1, "minecraft:bookshelf")
    c.set(3, b, 1, "minecraft:bookshelf")
    _sign(c, y, 2, 5, ["馆员室", "LIBRARY OFFICE"])
    # 北侧阅览大厅：长桌 + 椅子
    for z in (4, 8):
        for x in range(9, 27, 4):
            c.set(x, b, z, "minecraft:smooth_quartz")
            c.set(x + 1, b, z, "minecraft:smooth_quartz")
            chair(c, x, b, z - 1, "south")
            chair(c, x, b, z + 1, "north")
            c.set(x, y + 2, z, "minecraft:lantern")
    _sign(c, y, 8, 2, ["阅览大厅", "READING HALL"])
    # 南侧书库：双排书架阵列
    for z in (21, 24, 27, 30):
        for x in range(2, 29, 3):
            c.set(x, b, z, "minecraft:bookshelf")
            c.set(x, y + 2, z, "minecraft:bookshelf")
    _sign(c, y, 2, 20, ["藏书区", "STACKS"])
    _sign(c, y, 2, 15, ["阅览层", f"LIBRARY F{level}"])
    _plant(c, y, 29, 16)
    _plant(c, y, 1, 16)


def _classroom(c: Canvas, y: int, xa: int, xb: int, north: bool, level: int, index: int):
    b = y + 1
    def zz(rel):
        return (1 + rel) if north else (30 - rel)
    c.fill(xa, y, min(zz(0), zz(11)), xb, y, max(zz(0), zz(11)), "minecraft:birch_planks")
    # 黑板在靠走廊一侧，讲台在前
    for x in range(xa + 1, xb):
        c.set(x, y + 2, zz(11), "minecraft:polished_blackstone")
        c.set(x, y + 3, zz(11), "minecraft:polished_blackstone")
    desk(c, xa + 2, b, zz(10), width=2)
    chair(c, xa + 2, b, zz(9), "south" if north else "north")
    # 学生课桌三列四排
    for rel in (2, 4, 6, 8):
        for x in range(xa + 1, xb - 1, 4):
            if x + 1 >= xb:
                continue
            desk(c, x, b, zz(rel), width=2)
            cz = zz(rel - 1) if north else zz(rel + 1)
            chair(c, x, b, cz, "south" if north else "north")
    _sign(c, y, xa + 1, zz(7), ["教室", f"CLASS {level}{index:02d}"])


def _academy_floor(c: Canvas, y: int, level: int):
    b = y + 1
    _corridor(c, y)
    _stairwell_shell(c, y)
    _wall_x(c, y, 13, 1, 30, gaps=(4, 12, 25))
    _wall_x(c, y, 18, 1, 30, gaps=(7, 23))
    c.fill(1, y, 1, 30, y, 12, "minecraft:birch_planks")
    c.fill(1, y, 19, 30, y, 30, "minecraft:birch_planks")
    # 北侧两间教室
    _wall_z(c, y, 6, 1, 8, gaps=(5,))
    _wall_z(c, y, 19, 1, 12)
    _classroom(c, y, 7, 18, True, level, 1)
    _classroom(c, y, 20, 30, True, level, 2)
    for x in (1, 2, 3):
        c.set(x, b, 1, "minecraft:bookshelf")
    _sign(c, y, 2, 5, ["教具室", "STAFF"])
    # 南侧两间教室
    _wall_z(c, y, 15, 19, 30)
    _classroom(c, y, 1, 14, False, level, 3)
    _classroom(c, y, 16, 30, False, level, 4)
    _sign(c, y, 2, 15, ["教学楼", f"ACADEMY F{level}"])
    _plant(c, y, 29, 16)
    _plant(c, y, 1, 16)


def _retail_store(c: Canvas, y: int, xa: int, xb: int, north: bool, level: int, shop: int):
    b = y + 1
    def zz(rel):
        return (1 + rel) if north else (30 - rel)
    c.fill(xa, y, min(zz(0), zz(11)), xb, y, max(zz(0), zz(11)), "minecraft:polished_diorite")
    kind = (level + shop) % 4
    for rel in (2, 5, 8):
        for x in range(xa + 1, xb - 1, 2):
            if kind == 0:
                c.set(x, b, zz(rel), "minecraft:oak_fence")
                c.set(x, y + 2, zz(rel), "minecraft:white_wool")
            elif kind == 1:
                c.set(x, b, zz(rel), "minecraft:bookshelf")
            elif kind == 2:
                c.set(x, b, zz(rel), "minecraft:polished_blackstone")
                c.set(x, y + 2, zz(rel), "minecraft:cyan_stained_glass")
            else:
                c.set(x, b, zz(rel), "minecraft:barrel")
    # 收银台沿一侧布置，不挡入口
    for rel in range(5, 10):
        c.set(xb, b, zz(rel), "minecraft:smooth_quartz")
    c.set(xb, b, zz(7), "minecraft:polished_blackstone")
    _sign(c, y, xa + 1, zz(10), ["店铺", f"SHOP {level}{shop:02d}"])


def _retail_floor(c: Canvas, y: int, level: int):
    b = y + 1
    _corridor(c, y)
    _stairwell_shell(c, y)
    _wall_x(c, y, 13, 1, 30, gaps=(4, 12, 25), mat="minecraft:light_blue_stained_glass")
    _wall_x(c, y, 18, 1, 30, gaps=(5, 15, 25), mat="minecraft:light_blue_stained_glass")
    c.fill(1, y, 1, 30, y, 12, "minecraft:polished_diorite")
    c.fill(1, y, 19, 30, y, 30, "minecraft:polished_diorite")
    # 北侧两间大店（避开楼梯井），南侧三间店
    _wall_z(c, y, 19, 1, 12)
    _wall_z(c, y, 6, 1, 8, gaps=(5,))
    _retail_store(c, y, 7, 18, True, level, 1)
    _retail_store(c, y, 20, 30, True, level, 2)
    _wall_z(c, y, 10, 19, 30)
    _wall_z(c, y, 20, 19, 30)
    _retail_store(c, y, 1, 9, False, level, 3)
    _retail_store(c, y, 11, 19, False, level, 4)
    _retail_store(c, y, 21, 30, False, level, 5)
    # 西北角仓储
    for x in (1, 2, 3, 4):
        c.set(x, b, 1, "minecraft:barrel")
    _sign(c, y, 2, 5, ["仓储", "STOCK"])
    _sign(c, y, 2, 15, ["商铺", f"RETAIL F{level}"])
    _plant(c, y, 29, 16)
    _plant(c, y, 1, 16)


def _lab_floor(c: Canvas, y: int, level: int):
    b = y + 1
    _corridor(c, y)
    _stairwell_shell(c, y)
    _wall_x(c, y, 13, 1, 30, gaps=(4, 12, 25))
    _wall_x(c, y, 18, 1, 30, gaps=(6, 16, 26))
    c.fill(1, b, 1, 30, b, 12, "minecraft:light_gray_carpet")
    c.fill(1, b, 19, 30, b, 30, "minecraft:light_gray_carpet")
    # 北侧两间实验室
    _wall_z(c, y, 6, 1, 8, gaps=(5,))
    _wall_z(c, y, 19, 1, 12, gaps=(5,), mat="minecraft:light_blue_stained_glass")
    for xa, xb in ((7, 18), (20, 30)):
        c.fill(xa, y, 1, xb, y, 12, "minecraft:smooth_quartz")
        for z in (4, 8):
            for x in range(xa + 1, xb - 1, 3):
                c.set(x, b, z, "minecraft:smooth_quartz")
                c.set(x + 1, b, z, "minecraft:smooth_quartz")
                if (x + z) % 3 == 0:
                    c.set(x, b, z, "minecraft:cauldron")
            c.set(xa + 2, y + 2, 11, "minecraft:light_blue_stained_glass")
        _sign(c, y, xa + 1, 10, ["实验室", f"LAB {level}"])
    # 西北角准备间
    for x in (1, 2, 3):
        c.set(x, b, 1, "minecraft:barrel")
    _sign(c, y, 2, 5, ["准备间", "PREP"])
    # 南侧服务器机房 + 研究办公室
    _wall_z(c, y, 11, 19, 30, gaps=(24,), mat="minecraft:light_blue_stained_glass")
    _wall_z(c, y, 22, 19, 30, gaps=(24,))
    for z in (21, 24, 27, 30):
        for x in (2, 5, 8):
            c.set(x, b, z, "minecraft:polished_blackstone")
            c.set(x, y + 2, z, "minecraft:light_blue_stained_glass")
    _sign(c, y, 2, 20, ["机房", "SERVER"])
    for x in (13, 17):
        for z in (21, 25):
            desk(c, x, b, z, width=2)
            chair(c, x, b, z + 1, "north")
    _sign(c, y, 12, 20, ["研究办公", "RESEARCH"])
    for x in (24, 28):
        desk(c, x, b, 21, width=2)
        chair(c, x, b, 22, "north")
    for x in range(23, 29):
        c.set(x, b, 29, "minecraft:smooth_quartz")
    _sign(c, y, 23, 20, ["会议室", "MEETING"])
    _sign(c, y, 2, 15, ["实验层", f"LAB F{level}"])
    _plant(c, y, 29, 16)
    _plant(c, y, 1, 16)


def _industrial_floor(c: Canvas, y: int, level: int):
    b = y + 1
    _corridor(c, y)
    _stairwell_shell(c, y)
    _wall_x(c, y, 13, 1, 30, gaps=(4, 14, 24))
    _wall_x(c, y, 18, 1, 30, gaps=(9, 24))
    c.fill(1, y, 1, 30, y, 12, "minecraft:polished_andesite")
    c.fill(1, y, 19, 30, y, 30, "minecraft:polished_andesite")
    # 北侧仓储货架
    for z in (3, 6, 9):
        for x in range(7, 29, 2):
            c.set(x, b, z, "minecraft:barrel")
            c.set(x + 1, b, z, "minecraft:iron_block")
            c.set(x, y + 2, z, "minecraft:iron_bars")
    _sign(c, y, 8, 2, ["仓储区", "WAREHOUSE"])
    # 南侧车间/控制室
    _wall_z(c, y, 15, 19, 30, gaps=(24,))
    for z in (21, 24, 27):
        for x in range(2, 13, 3):
            c.set(x, b, z, "minecraft:smithing_table")
            c.set(x + 1, b, z, "minecraft:stonecutter")
    _sign(c, y, 2, 20, ["车间", "WORKSHOP"])
    for x in (17, 21, 25):
        desk(c, x, b, 21, width=2)
        chair(c, x, b, 22, "north")
    _sign(c, y, 16, 20, ["控制室", "CONTROL"])
    _sign(c, y, 2, 15, ["工业层", f"UTILITY F{level}"])
    _plant(c, y, 29, 16)


def _canteen_floor(c: Canvas, y: int, level: int):
    """食堂：北侧就餐区（长桌/卡座），南侧取餐口 + 后厨。"""
    b = y + 1
    _corridor(c, y)
    _stairwell_shell(c, y)
    _wall_x(c, y, 13, 1, 30, gaps=(4, 12))
    _wall_x(c, y, 18, 1, 30, gaps=(12, 24))
    c.fill(1, y, 1, 30, y, 12, "minecraft:oak_planks")
    c.fill(1, b, 19, 30, b, 30, "minecraft:light_gray_carpet")
    # 北侧就餐区
    for x in (8, 13, 18, 23):
        for z in (4, 8):
            for i in range(3):
                c.set(x + i, b, z, "minecraft:smooth_quartz")
                chair(c, x + i, b, z - 1, "south")
                chair(c, x + i, b, z + 1, "north")
    _sign(c, y, 2, 2, ["就餐区", "DINING"])
    # 南侧取餐口 + 后厨
    _wall_z(c, y, 13, 19, 30, gaps=(24,))
    for x in range(2, 12):
        c.set(x, b, 21, "minecraft:smooth_quartz")
    for x in range(2, 12, 3):
        c.set(x, b, 21, "minecraft:smoker")
    for x in range(2, 12, 2):
        c.set(x, b, 29, "minecraft:quartz_block")
    c.set(3, b, 29, "minecraft:water_cauldron")
    c.set(7, b, 29, "minecraft:barrel")
    _sign(c, y, 2, 20, ["取餐口", "SERVING"])
    _sign(c, y, 15, 20, ["后厨", "KITCHEN"])
    for x in (15, 20):
        for z in (23, 27):
            c.set(x, b, z, "minecraft:smooth_quartz")
            c.set(x + 1, b, z, "minecraft:smooth_quartz")
            chair(c, x, b, z - 1, "south")
            chair(c, x, b, z + 1, "north")
    _sign(c, y, 2, 15, ["食堂", f"CANTEEN F{level}"])
    _plant(c, y, 29, 16)


def _retail_lobby(c: Canvas, y: int):
    """临街便利店/商铺首层：入口、货架、收银、橱窗。"""
    b = y + 1
    st = c.style
    c.fill(1, y, 1, 30, y, 30, "minecraft:polished_diorite")
    _stairwell_shell(c, y)
    _wall_x(c, y, 13, 2, 6, gaps=(4,))
    # 收银台靠东侧
    for z in range(4, 10):
        c.set(27, b, z, "minecraft:smooth_quartz")
    c.set(27, b, 6, "minecraft:polished_blackstone")
    for z in range(4, 10):
        c.set(28, b, z, "minecraft:quartz_block")
    _sign(c, y, 26, 3, ["收银", "CHECKOUT"])
    # 货架通道
    for z in (5, 8, 11, 20, 23, 26):
        for x in range(2, 19, 2):
            if 2 <= x <= 6 and z >= 9:
                continue
            c.set(x, b, z, "minecraft:barrel")
            if (x + z) % 5 == 0:
                c.set(x, y + 2, z, "minecraft:chest")
    _sign(c, y, 8, 18, ["商品区", "SALES FLOOR"])
    _sign(c, y, 12, 29, ["便利店", "CONVENIENCE"])
    _plant(c, y, 29, 29)
    _lamp(c, y, 15, 15)


def _lab_lobby(c: Canvas, y: int):
    b = y + 1
    c.fill(1, y, 1, 30, y, 30, "minecraft:smooth_quartz")
    _stairwell_shell(c, y)
    _wall_x(c, y, 13, 2, 6, gaps=(4,))
    for x in range(19, 25):
        c.set(x, b, 3, "minecraft:smooth_quartz")
        c.set(x, y + 2, 3, "minecraft:polished_blackstone")
    _sign(c, y, 18, 2, ["安检 / 登记", "SECURITY"])
    for x in (26, 27, 28, 29):
        c.set(x, b, 8, "minecraft:barrel")
        c.set(x, b, 9, "minecraft:barrel")
    _sign(c, y, 25, 10, ["样品柜", "SAMPLES"])
    _plant(c, y, 2, 2)
    _plant(c, y, 29, 29)
    _lamp(c, y, 15, 15)


def _industrial_lobby(c: Canvas, y: int):
    b = y + 1
    c.fill(1, y, 1, 30, y, 30, "minecraft:polished_andesite")
    _stairwell_shell(c, y)
    _wall_x(c, y, 13, 2, 6, gaps=(4,))
    for x in range(2, 10):
        for z in range(20, 29, 2):
            c.set(x, b, z, "minecraft:barrel")
            c.set(x + 1, b, z, "minecraft:iron_block")
    _sign(c, y, 2, 19, ["货物暂存", "LOADING"])
    for z in range(4, 10, 2):
        c.set(27, b, z, "minecraft:smithing_table")
    _sign(c, y, 26, 3, ["设备检修", "MAINTENANCE"])
    _plant(c, y, 29, 29)
    _lamp(c, y, 15, 15)


def compact_lobby(c: Canvas, y: int, kind: str = "civic"):
    """32×32 首层大堂。按建筑类型换接待方式，但入口-电梯轴保持畅通。"""
    b = y + 1
    st = c.style
    _ceiling_grid(c, y)
    if kind == "retail":
        _retail_lobby(c, y)
        return
    if kind == "lab":
        _lab_lobby(c, y)
        return
    if kind == "industrial":
        _industrial_lobby(c, y)
        return
    c.fill(1, y, 1, 30, y, 30, "minecraft:smooth_quartz")
    _stairwell_shell(c, y)
    _wall_x(c, y, 13, 2, 6, gaps=(4,))
    # 接待台在东侧，保留中央入口到电梯的通道
    for x in range(19, 26):
        c.set(x, b, 3, "minecraft:smooth_quartz")
    for x in range(19, 26, 2):
        c.set(x, y + 2, 3, "minecraft:polished_blackstone")
        chair(c, x, b, 4, "south")
    _sign(c, y, 18, 2, ["接待", "RECEPTION"])
    # 电梯厅导视
    _sign(c, y, 13, 14, ["电梯厅", "ELEVATOR"])
    _plant(c, y, 2, 2)
    _plant(c, y, 29, 2)
    _plant(c, y, 1, 29)
    _plant(c, y, 29, 29)
    # 等候区
    _sofa(c, y, 8, 23, width=4, facing="south")
    _coffee_table(c, y, 9, 26, width=2)
    _sofa(c, y, 14, 27, width=4, facing="north")
    _lamp(c, y, 26, 26)
    _lamp(c, y, 6, 26)
    _lamp(c, y, 15, 15)
    if kind == "apartment":
        for z in range(4, 9):
            c.set(28, b, z, "minecraft:barrel")
            c.set(29, b, z, "minecraft:barrel")
        _sign(c, y, 27, 3, ["信箱 / 快递", "MAIL"])
        _sign(c, y, 4, 15, ["公寓大堂", "RESIDENCE LOBBY"])
    elif kind == "hotel":
        for x in range(19, 27):
            c.set(x, b, 3, "minecraft:smooth_quartz")
            c.set(x, y + 2, 3, "minecraft:gold_block")
        _sign(c, y, 18, 2, ["前台", "CHECK-IN"])
        c.set(26, b, 24, "minecraft:chest")
        _sign(c, y, 25, 23, ["行李", "BELL DESK"])
        _sign(c, y, 4, 15, ["酒店大堂", "HOTEL LOBBY"])
    elif kind == "hospital":
        for x in range(8, 19, 2):
            chair(c, x, b, 22, "north")
            chair(c, x, b, 25, "south")
        _sign(c, y, 6, 20, ["候诊区", "WAITING"])
        _sign(c, y, 18, 2, ["挂号 / 分诊", "TRIAGE"])
        _sign(c, y, 4, 15, ["门诊大厅", "OUTPATIENT"])
    elif kind == "office":
        _sign(c, y, 18, 2, ["前台", "RECEPTION"])
        _sign(c, y, 4, 15, ["大堂", "LOBBY"])
    elif kind == "academy":
        _sign(c, y, 18, 2, ["报到处", "REGISTRAR"])
        _sign(c, y, 4, 15, ["学院大厅", "ACADEMY HALL"])
    elif kind == "library":
        for x in range(19, 27):
            c.set(x, b, 3, "minecraft:bookshelf")
        _sign(c, y, 18, 2, ["服务台", "LIBRARY DESK"])
        _sign(c, y, 4, 15, ["图书馆大厅", "LIBRARY"])
    elif kind == "canteen":
        for x in range(19, 27):
            c.set(x, b, 3, "minecraft:smoker" if x % 2 == 0 else "minecraft:quartz_block")
        _sign(c, y, 18, 2, ["取餐口", "SERVING"])
        _sign(c, y, 4, 15, ["食堂", "CANTEEN"])
    else:
        _sign(c, y, 18, 2, ["前台", "RECEPTION"])
        _sign(c, y, 4, 15, ["大堂", "LOBBY"])


def compact_floor(c: Canvas, y: int, x0: int, z0: int, x1: int, z1: int, style: str, level: int,
                  kind: str | None = None):
    """32×32 楼层模块的总入口，按 kind 分派到各业态的平面。"""
    kind = kind or style
    _ceiling_grid(c, y)
    if kind == "office":
        _office_floor(c, y, level)
    elif kind == "hotel":
        _hotel_floor(c, y, level)
    elif kind == "apartment":
        _apartment_floor(c, y, level)
    elif kind == "hospital":
        _hospital_floor(c, y, level)
    elif kind == "library":
        _library_floor(c, y, level)
    elif kind == "academy":
        _academy_floor(c, y, level)
    elif kind == "retail":
        _retail_floor(c, y, level)
    elif kind == "lab":
        _lab_floor(c, y, level)
    elif kind == "industrial":
        _industrial_floor(c, y, level)
    elif kind == "canteen":
        _canteen_floor(c, y, level)
    else:
        _civic_floor(c, y, level)


BUILDING_LABELS = {
    "bureau_hq": "管理局总部",
    "police_station": "第七区警局",
    "hospital": "中心医院",
    "fire_station": "消防站",
    "bank": "联合银行",
    "academy": "异能学院",
    "library": "市立图书馆",
    "training_hall": "训练馆",
    "dormitory": "学院宿舍",
    "cafeteria": "学院食堂",
    "market": "综合市场",
    "mall": "蓝马商城",
    "hotel": "云顶酒店",
    "office_a": "A 座写字楼",
    "office_b": "B 座写字楼",
    "tower_a": "东塔",
    "tower_b": "西塔",
    "apartment": "公寓 A",
    "apartment_b": "公寓 B",
    "apartment_c": "公寓 C",
    "apartment_b": "公寓 B",
    "apartment_c": "公寓 C",
    "convenience": "便利店",
    "community_center": "社区中心",
    "bus_terminal": "公交总站",
    "subway": "地铁站",
    "power_station": "城市电站",
    "water_tower": "水塔",
    "warehouse": "仓储中心",
    "shop": "街角商店",
    "clinic": "社区诊所",
    "clock_tower": "学舍之门·钟楼",
    "gymnasium": "学园体育馆",
    "expo_center": "国际会展中心",
    "tv_station": "学园都市电视台",
    "observatory": "学园天文台",
    "hub": "中央换乘枢纽",
    "old_town_gate": "旧城闸门",
    "institute": "素粒子研究所",
    "health_station": "社区卫生站",
}


def style_variant(base: str, **overrides):
    style = dict(STYLES[base])
    style.update(overrides)
    return style


def add_standard(name, style, floors, podium=0, tower_margin=0, ground_lobby=True, ground_fn=None,
                 seed=0, interior=None):
    """标准 32×32 模块楼。

    为了让每层都完整用上 32×32 的室内平面，podium/tower_margin 不再做退台；
    保留参数是为了不破坏现有调用。层高 4m，屋顶留到 floors*4，高度多留 2 格给设备。
    """
    w = d = 32
    height = floors * 4 + 5
    c = Canvas(w, d, height, style)
    c.seed = seed
    x0, z0, x1, z1 = 0, 0, w - 1, d - 1
    kind = interior or (style if isinstance(style, str) else "civic")
    kind = {"mall": "retail", "transit": "industrial"}.get(kind, kind)
    for level in range(floors):
        y = level * 4
        floor_slab(c, y, x0, z0, x1, z1)
        facade(c, y, x0, z0, x1, z1, ground=(level == 0), level=level)
        if level == 0 and ground_lobby:
            compact_lobby(c, y, kind)
            label = BUILDING_LABELS.get(name, name)
            c.sign(16, y + 1, z0 + 2, [label, "DUSHIYINENG"], 8)
            if ground_fn:
                ground_fn(c, y, x0, z0, x1, z1)
        elif level > 0:
            compact_floor(c, y, x0, z0, x1, z1, style, level, kind)
        # 楼梯在室内之后画：stairs(c, y) 会把 y-4 那层的梯段补上，并打穿本层落脚口
        stairs(c, y)
    roof(c, floors * 4, x0, z0, x1, z1, kind)
    # 冠部霓虹灯带与广告牌必须最后放，避免被后续楼层覆盖。
    for x in range(2, w - 2, 6):
        c.building_neon(x, floors * 4 + 1, 0, seed + x)
    for y in range(1, 4):
        c.building_neon(8, y, 0, seed + 1)
        c.building_neon(24, y, 0, seed + 2)
    c.billboard(16, 5, 0, (abs(hash(name)) + seed) % 4, "north")
    c.export(os.path.join(OUT, name + ".nbt"))


def build_office():
    add_standard("office_a", "office", floors=18, podium=2, tower_margin=4, seed=1)
    add_standard("office_b", "office", floors=12, podium=2, tower_margin=4, seed=2)
    add_standard("tower_a", "office", floors=22, podium=2, tower_margin=4, seed=3)
    add_standard("tower_b", "office", floors=32, podium=2, tower_margin=4, seed=4)


def build_hotel():
    add_standard("hotel", "hotel", floors=16, podium=1, tower_margin=3, seed=5)


def build_apartment():
    add_standard("apartment", "apartment", floors=8, seed=6)
    add_standard("apartment_b", "apartment", floors=7, seed=7)
    add_standard("apartment_c", "apartment", floors=6, seed=8)


def build_hospital():
    add_standard("hospital", "hospital", floors=7,
                 ground_fn=lambda c, y, x0, z0, x1, z1: emergency_canopy(c, y, x0, z0, x1, z1),
                 interior="hospital")
    add_standard("clinic", "hospital", floors=6,
                 ground_fn=lambda c, y, x0, z0, x1, z1: emergency_canopy(c, y, x0, z0, x1, z1),
                 interior="hospital")


def emergency_canopy(c, y, x0, z0, x1, z1):
    # 急诊入口上的雨棚和红色标识
    for x in range(x0 + 9, x0 + 16):
        for z in range(z0, z0 + 3):
            c.set(x, y + 3, z, "minecraft:smooth_quartz_slab",
                  {"type": "top", "waterlogged": "false"})
    c.sign(x0 + 11, y + 1, z0 + 2, ["急诊", "EMERGENCY"], 8)
    for x in range(x0 + 1, x0 + 4):
        for z in range(z0 + 1, z0 + 4):
            c.set(x, y + 2, z, "minecraft:red_concrete")


def build_civic():
    add_standard("bureau_hq", "civic", floors=7, seed=1)
    add_standard("police_station", style_variant("civic", wall="minecraft:polished_andesite",
                 mullion="minecraft:polished_blackstone", accent="minecraft:blue_concrete"),
                 floors=5, seed=2, interior="civic")
    add_standard("fire_station", style_variant("civic", wall="minecraft:red_concrete",
                 spandrel="minecraft:polished_andesite", accent="minecraft:quartz_block"),
                 floors=4, seed=3, interior="industrial")
    add_standard("bank", style_variant("civic", wall="minecraft:quartz_block",
                 accent="minecraft:gold_block", glass="minecraft:light_blue_stained_glass"), floors=6, seed=4,
                 interior="civic")
    add_standard("library", style_variant("civic", wall="minecraft:oak_planks",
                 mullion="minecraft:birch_planks", accent="minecraft:bookshelf",
                 floor="minecraft:birch_planks", interior="minecraft:bookshelf"),
                 floors=5, seed=5, interior="library")
    add_standard("academy", style_variant("civic", wall="minecraft:stone_bricks",
                 mullion="minecraft:stone_bricks", accent="minecraft:polished_blackstone"),
                 floors=6, seed=6, interior="academy")
    add_standard("training_hall", style_variant("civic", wall="minecraft:polished_andesite",
                 accent="minecraft:orange_concrete"), floors=5, seed=7, interior="academy")
    add_standard("dormitory", "apartment", floors=6, seed=8, interior="apartment")
    add_standard("cafeteria", style_variant("mall", wall="minecraft:oak_planks",
                 mullion="minecraft:bricks", floor="minecraft:oak_planks",
                 accent="minecraft:orange_concrete"), floors=3, seed=9, interior="canteen")
    add_standard("community_center", style_variant("civic", wall="minecraft:polished_andesite",
                 accent="minecraft:green_concrete"), floors=3, seed=10, interior="civic")


def build_retail():
    add_standard("market", style_variant("mall", wall="minecraft:deepslate_tiles",
                 mullion="minecraft:polished_blackstone", floor="minecraft:polished_andesite"),
                 floors=4, seed=11, interior="retail")
    add_standard("convenience", style_variant("mall", wall="minecraft:quartz_block",
                 accent="minecraft:green_concrete"), floors=2, seed=12, interior="retail")
    add_standard("shop", style_variant("mall", wall="minecraft:bricks",
                 mullion="minecraft:bricks", accent="minecraft:red_concrete"), floors=3, seed=13,
                 interior="retail")


def build_industrial():
    add_standard("power_station", style_variant("transit", accent="minecraft:yellow_concrete"),
                 floors=3, seed=14, interior="industrial")
    add_standard("water_tower", style_variant("transit", wall="minecraft:polished_andesite",
                 floor="minecraft:polished_andesite"), floors=5, seed=15, interior="industrial")
    add_standard("warehouse", style_variant("transit", wall="minecraft:polished_deepslate",
                 mullion="minecraft:polished_deepslate"), floors=4, seed=16, interior="industrial")




def build_infill():
    """现代都市的低层/中层街区建筑，用于避免全城只有高层塔楼。"""
    add_standard("rowhouse", style_variant("apartment", wall="minecraft:quartz_block",
                 mullion="minecraft:oak_planks", accent="minecraft:orange_concrete"),
                 floors=4, seed=21, interior="apartment")
    add_standard("rowhouse_b", style_variant("apartment", wall="minecraft:polished_andesite",
                 mullion="minecraft:birch_planks", accent="minecraft:cyan_concrete"),
                 floors=4, seed=22, interior="apartment")
    add_standard("corner_shop", style_variant("mall", wall="minecraft:bricks",
                 mullion="minecraft:bricks", accent="minecraft:red_concrete"),
                 floors=2, seed=23, interior="retail")
    add_standard("low_office", style_variant("office", wall="minecraft:quartz_block",
                 mullion="minecraft:polished_diorite", accent="minecraft:cyan_concrete"),
                 floors=4, seed=24, interior="office")
    add_standard("workshop", style_variant("transit", wall="minecraft:polished_deepslate",
                 mullion="minecraft:polished_deepslate", accent="minecraft:orange_concrete"),
                 floors=3, seed=25, interior="industrial")
    add_standard("parking_garage", style_variant("transit", wall="minecraft:polished_andesite",
                 mullion="minecraft:polished_deepslate", accent="minecraft:yellow_concrete"),
                 floors=2, seed=26, interior="industrial")
    add_standard("residential_block", "apartment", floors=6, seed=27, interior="apartment")
    add_standard("civic_hall", style_variant("civic", wall="minecraft:polished_andesite",
                 accent="minecraft:green_concrete"), floors=3, seed=28, interior="civic")


def build_mall():
    w = d = 57
    h = 21
    c = Canvas(w, d, h, "mall")
    st = c.style
    atrium = {(x, z) for x in range(20, 37) for z in range(20, 37)}
    for level, y in enumerate((0, 4, 8, 12)):
        skip = set(atrium) if level > 0 else set()
        c.fill(0, y, 0, w - 1, y, d - 1, st["floor"], skip=skip)
        c.facade(y, 0, 0, w - 1, d - 1, ground=(level == 0), level=level)
        if level > 0:
            for x in (4, 12, 44, 52):
                for z in (4, 12, 44, 52):
                    c.set(x, y, z, "minecraft:sea_lantern")
        if level == 0:
            # 环形店铺 + 中庭
            for x in range(2, w - 2, 7):
                c.partition(y, x, 1, x, 8)
                c.partition(y, x, d - 8, x, d - 2)
                c.set(x + 2, y + 1, 3, "minecraft:barrel")
                c.set(x + 3, y + 1, 3, "minecraft:chest")
                c.sign(x + 1, y + 1, 2, ["店铺", "SHOP"], 8)
            for z in range(10, d - 10, 7):
                c.partition(y, 1, z, 8, z)
                c.partition(y, w - 8, z, w - 2, z)
            c.sign(27, y + 1, 20, ["蓝马商城", "LANMA MALL"], 8)
            # 服务台
            c.set(19, y + 1, 19, "minecraft:smooth_quartz_slab",
                  {"type": "bottom", "waterlogged": "false"})
            c.set(18, y + 1, 19, "minecraft:smooth_quartz_slab",
                  {"type": "bottom", "waterlogged": "false"})
            c.set(20, y + 1, 18, "minecraft:sea_lantern")
        else:
            # 上层环绕中庭的玻璃栏板、店铺与休息区
            for x in range(20, 37):
                for z in (20, 36):
                    c.set(x, y + 1, z, "minecraft:light_blue_stained_glass")
                    c.set(x, y + 2, z, "minecraft:light_blue_stained_glass")
            for z in range(21, 36):
                for x in (20, 36):
                    c.set(x, y + 1, z, "minecraft:light_blue_stained_glass")
                    c.set(x, y + 2, z, "minecraft:light_blue_stained_glass")
            for x in range(2, w - 2, 8):
                c.partition(y, x, 1, x, 10)
                c.partition(y, x, d - 10, x, d - 2)
                c.set(x + 1, y + 1, 3, "minecraft:barrel")
                c.set(x + 1, y + 1, d - 4, "minecraft:barrel")
                c.sign(x + 1, y + 1, 2, [f"商场 F{level + 1}", "RETAIL"], 8)
            for z in range(14, d - 14, 10):
                c.set(3, y + 1, z, "minecraft:smooth_quartz_slab",
                      {"type": "bottom", "waterlogged": "false"})
                c.set(w - 4, y + 1, z, "minecraft:smooth_quartz_slab",
                      {"type": "bottom", "waterlogged": "false"})
                plant(c, 4, y + 1, z)
        # 自动扶梯：每层中庭边缘一组
        for i in range(4):
            c.set(20 + i, y + i, 21, "minecraft:polished_andesite_stairs",
                  {"facing": "south", "half": "bottom", "shape": "straight", "waterlogged": "false"})
        stairs(c, y)
    # 中庭玻璃顶与结构梁
    c.fill(20, 16, 20, 36, 16, 36, "minecraft:light_blue_stained_glass")
    for x in range(20, 37, 4):
        c.fill(x, 16, 20, x, 16, 36, "minecraft:polished_andesite")
    for z in range(20, 37, 4):
        c.fill(20, 16, z, 36, 16, z, "minecraft:polished_andesite")
    c.set(28, 16, 28, "minecraft:sea_lantern")
    c.billboard(28, 6, 0, 2, "north")
    for x in range(2, w - 2, 8):
        c.building_neon(x, 18, 0, x)
    roof(c, 17, 0, 0, w - 1, d - 1, "mall", skip=atrium)
    c.export(os.path.join(OUT, "mall.nbt"))


def build_bus_terminal():
    c = Canvas(25, 25, 11, "transit")
    st = c.style
    # 大厅地面
    c.slab(0, 0, 0, 24, 24, st["floor"])
    # 外墙与入口
    c.facade(0, 0, 0, 24, 24, ground=True, level=0)
    # 候车大厅：售票台、座椅、发车牌
    c.set(6, 1, 5, "minecraft:smooth_quartz_slab",
          {"type": "bottom", "waterlogged": "false"})
    c.set(7, 1, 5, "minecraft:smooth_quartz_slab",
          {"type": "bottom", "waterlogged": "false"})
    c.set(8, 1, 5, "minecraft:polished_blackstone")
    c.sign(6, 1, 4, ["售票", "TICKETS"], 8)
    for x in range(3, 9, 3):
        chair(c, x, 1, 8, "north")
        chair(c, x, 1, 9, "north")
    c.sign(12, 1, 3, ["公交总站", "BUS TERMINAL"], 8)
    c.set(12, 1, 8, "minecraft:iron_block")
    c.set(13, 1, 8, "minecraft:iron_block")
    c.sign(12, 1, 7, ["发车信息", "DEPARTURES"], 8)
    # 东侧候车雨棚
    for z in range(3, 21):
        c.set(22, 4, z, "minecraft:polished_andesite")
        c.set(23, 4, z, "minecraft:polished_andesite")
        c.set(22, 1, z, "minecraft:iron_bars")
    c.set(22, 1, 3, "minecraft:polished_andesite")
    # 大厅上部玻璃与高窗
    for y in (4, 5):
        for x in range(0, 25):
            for z in (0, 24):
                c.set(x, y, z, st["mullion"] if x % 4 == 0 else st["glass"])
        for z in range(1, 24):
            for x in (0, 24):
                c.set(x, y, z, st["mullion"] if z % 4 == 0 else st["glass"])
    # 候车长椅与行李区
    for z in (12, 16):
        for x in range(4, 9):
            chair(c, x, 1, z, "north")
    c.set(4, 1, 18, "minecraft:barrel")
    c.set(5, 1, 18, "minecraft:barrel")
    for x in (6, 12, 18):
        for z in (4, 12, 20):
            c.set(x, 5, z, "minecraft:sea_lantern")
    c.sign(4, 1, 17, ["行李寄存", "LUGGAGE"], 8)
    # 屋顶与设备
    c.fill(0, 6, 0, 24, 6, 24, st["roof"])
    for x in range(1, 24):
        for z in (0, 24):
            c.set(x, 7, z, st["mullion"])
    for z in range(1, 24):
        for x in (0, 24):
            c.set(x, 7, z, st["mullion"])
    c.fill(3, 7, 3, 7, 8, 7, "minecraft:iron_block")
    c.set(5, 9, 5, "minecraft:lightning_rod")
    c.billboard(12, 4, 0, 3, "north")
    for x in range(2, 23, 7):
        c.building_neon(x, 7, 0, x)
    c.export(os.path.join(OUT, "bus_terminal.nbt"))


def build_subway():
    # base_y = 46，所以 y18 = 主世界地面 64。
    c = Canvas(25, 25, 24, "transit")
    st = c.style
    # 地下站厅：先整体挖空，再放结构。
    c.fill(2, 1, 2, 22, 8, 22, AIR)
    c.fill(2, 0, 2, 22, 0, 22, "minecraft:polished_deepslate")
    for x in range(2, 23):
        for z in (2, 22):
            for y in range(1, 9):
                c.set(x, y, z, "minecraft:deepslate_tiles")
    for z in range(3, 22):
        for x in (2, 22):
            for y in range(1, 9):
                c.set(x, y, z, "minecraft:deepslate_tiles")
    c.fill(2, 9, 2, 22, 9, 22, "minecraft:polished_deepslate",
           skip={(x, z) for x in range(11, 14) for z in range(4, 24)})
    # 站台两侧的座椅和导视
    for x in (4, 7, 17, 20):
        for z in (5, 8, 11, 14, 17, 20):
            if (x + z) % 2 == 0:
                chair(c, x, 1, z, "north")
    c.sign(4, 1, 4, ["地铁 1 号线", "LINE 1"], 8)
    c.sign(4, 1, 20, ["站台", "PLATFORM"], 8)
    for x in (7, 17):
        c.set(x, 8, 8, "minecraft:sea_lantern")
        c.set(x, 8, 16, "minecraft:sea_lantern")
    # 下行楼梯：从地面 z22 到地下 z5，宽度 3。
    for i, y in enumerate(range(17, 0, -1)):
        z = 22 - i
        for x in (11, 12, 13):
            c.set(x, y, z, "minecraft:polished_deepslate_stairs",
                  {"facing": "south", "half": "bottom", "shape": "straight",
                   "waterlogged": "false"})
        if i % 4 == 0:
            for x in (10, 14):
                c.set(x, y, z, "minecraft:iron_bars")
    # 楼梯井上方挖空，同时穿过站厅顶板。
    for y in range(1, 19):
        for x in range(10, 15):
            for z in range(4, 24):
                if x in (11, 12, 13) and y <= 17:
                    continue
                if y >= 9 and y != 18:
                    c.set(x, y, z, AIR)
    # 地面站房
    c.slab(18, 0, 0, 24, 24, st["floor"],
           skip={(x, z) for x in range(11, 14) for z in range(4, 24)})
    for x in range(0, 25):
        for z in (0, 24):
            for y in range(19, 22):
                c.set(x, y, z, st["mullion"] if (x % 4 == 0 or z == 0 and abs(x - 12) <= 3) else st["glass"])
    for z in range(1, 24):
        for x in (0, 24):
            for y in range(19, 22):
                c.set(x, y, z, st["mullion"] if z % 4 == 0 else st["glass"])
    # 入口
    for x in range(9, 16):
        for y in range(19, 22):
            c.set(x, y, 0, AIR)
    c.fill(0, 22, 0, 24, 22, 24, "minecraft:polished_andesite")
    for x in range(1, 24):
        for z in (0, 24):
            c.set(x, 23, z, st["mullion"])
    for z in range(1, 24):
        for x in (0, 24):
            c.set(x, 23, z, st["mullion"])
    c.sign(11, 19, 2, ["地铁站", "METRO"], 8)
    c.sign(5, 19, 12, ["站厅", "CONCOURSE"], 8)
    c.set(8, 19, 3, "minecraft:sea_lantern")
    c.set(16, 19, 3, "minecraft:sea_lantern")
    c.billboard(5, 19, 0, 1, "north")
    # 地面售票厅：自动售票机、闸机、候车座椅
    for x in (5, 8):
        c.set(x, 19, 8, "minecraft:polished_andesite")
        c.set(x, 20, 8, "minecraft:polished_blackstone")
        c.sign(x, 19, 7, ["自动售票", "TICKETS"], 8)
    for x in (17, 20):
        chair(c, x, 19, 8, "north")
        chair(c, x, 19, 9, "north")
    for z in (15, 16):
        c.set(5, 19, z, "minecraft:iron_bars")
        c.set(20, 19, z, "minecraft:iron_bars")
    c.export(os.path.join(OUT, "subway.nbt"))


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    build_office()
    build_hotel()
    build_apartment()
    build_hospital()
    build_civic()
    build_retail()
    build_industrial()
    build_mall()
    build_bus_terminal()
    build_subway()


def build_gateway():
    """中央空间枢纽：把城市返回传送门收进有门厅/门框/安检的建筑。"""
    c = Canvas(32, 32, 13, "transit")
    st = c.style
    c.slab(0, 0, 0, 31, 31, "minecraft:polished_andesite")
    c.facade(0, 0, 0, 31, 31, ground=True, level=0)
    # 大厅上部玻璃与结构柱
    for y in (4, 5):
        for x in range(32):
            for z in (0, 31):
                c.set(x, y, z, st["mullion"] if x % 4 == 0 else st["glass"])
        for z in range(1, 31):
            for x in (0, 31):
                c.set(x, y, z, st["mullion"] if z % 4 == 0 else st["glass"])
    # 地面与导视
    c.fill(1, 1, 1, 30, 1, 10, "minecraft:light_gray_carpet")
    # 通勤站信息屏与闸机：不再放置任何实体传送门。
    for y in range(1, 5):
        c.set(13, y, 4, "minecraft:polished_blackstone")
        c.set(17, y, 4, "minecraft:polished_blackstone")
    for x in range(13, 18):
        c.set(x, 4, 4, "minecraft:polished_blackstone")
    for x in range(14, 17):
        for y in range(1, 4):
            c.set(x, y, 4, "minecraft:sea_lantern" if y == 2 else "minecraft:light_blue_stained_glass")
    for x in (12, 18):
        c.set(x, 1, 4, "minecraft:polished_deepslate")
        c.set(x, 2, 4, "minecraft:sea_lantern")
    c.sign(12, 1, 1, ["第七区", "空间枢纽"], 8)
    c.sign(12, 1, 5, ["通勤站", "COMMUTER"], 8)
    for x in (5, 26):
        chair(c, x, 1, 8, "north")
        c.set(x, 1, 9, "minecraft:sea_lantern")
    c.set(15, 6, 1, "minecraft:sea_lantern")
    # 屋顶与霓虹
    c.fill(0, 6, 0, 31, 6, 31, st["roof"])
    for x in range(2, 30, 6):
        c.building_neon(x, 7, 0, x)
    c.billboard(16, 4, 0, 0, "north")
    c.export(os.path.join(OUT, "gateway.nbt"))

if __name__ == "__main__":
    build_gateway()

if __name__ == "__main__":
    build_infill()


def build_parts():
    """LostCities 式楼层模块：lobby + 标准层 + 屋顶，运行时按层数堆叠。

    每层 32×32×4，层高 4m；楼梯井在西北角，电梯在 (15,15)，中央走廊 z=14..17。
    所有楼层模块都自带一圈完整室内（走廊、核心筒、南北房间），不再只有半层。
    """

    def part_floor(name, style, variant, kind=None, label=None):
        c = Canvas(32, 32, 4, style)
        c.fill(0, 0, 0, 31, 0, 31, c.style["floor"])
        c.facade(0, 0, 0, 31, 31, ground=False, level=variant)
        compact_floor(c, 0, 0, 0, 31, 31, style, variant + 1, kind)
        part_stairs(c)
        if label:
            c.sign(16, 3, 2, label, 8)
        c.export(os.path.join(OUT, name + ".nbt"))

    def part_lobby(name, style, kind, label=None):
        c = Canvas(32, 32, 4, style)
        c.fill(0, 0, 0, 31, 0, 31, c.style["floor"])
        c.facade(0, 0, 0, 31, 31, ground=True, level=0)
        compact_lobby(c, 0, kind)
        part_stairs(c, clear_floor=False)
        c.sign(16, 1, 2, label or ["第七区", "DISTRICT 7"], 8)
        c.export(os.path.join(OUT, name + ".nbt"))

    def part_roof(name, style, roof_kind=None):
        c = Canvas(32, 32, 4, style)
        roof(c, 0, 0, 0, 31, 31, roof_kind or style)
        c.export(os.path.join(OUT, name + ".nbt"))

    part_lobby("part_lobby_a", "office", "office", ["写字楼大堂", "OFFICE LOBBY"])
    part_lobby("part_lobby_b", "apartment", "apartment", ["公寓大堂", "RESIDENCE LOBBY"])
    part_lobby("part_lobby_shop", "mall", "retail", ["临街商铺", "RETAIL"])
    part_lobby("part_lobby_hotel", "hotel", "hotel", ["酒店大堂", "HOTEL LOBBY"])
    part_lobby("part_lobby_hospital", "hospital", "hospital", ["门诊大厅", "OUTPATIENT"])
    part_lobby("part_lobby_lab", "lab", "lab", ["实验楼大厅", "RESEARCH LOBBY"])
    part_lobby("part_lobby_civic", "civic", "civic", ["政务服务", "CIVIC HALL"])
    part_lobby("part_lobby_academy", "civic", "academy", ["学院大厅", "ACADEMY HALL"])
    part_lobby("part_lobby_library", "civic", "library", ["图书馆大厅", "LIBRARY LOBBY"])

    part_floor("part_office_floor_a", "office", 0, "office")
    part_floor("part_office_floor_b", "office", 1, "office")
    part_floor("part_office_floor_c", "office", 2, "office")
    part_floor("part_apartment_floor_a", "apartment", 0, "apartment")
    part_floor("part_apartment_floor_b", "apartment", 1, "apartment")
    part_floor("part_apartment_floor_c", "apartment", 2, "apartment")
    part_floor("part_hotel_floor_a", "hotel", 0, "hotel")
    part_floor("part_hotel_floor_b", "hotel", 1, "hotel")
    part_floor("part_hotel_floor_c", "hotel", 2, "hotel")
    part_floor("part_retail_floor_a", "mall", 0, "retail")
    part_floor("part_retail_floor_b", "mall", 1, "retail")
    part_floor("part_civic_floor_a", "civic", 0, "civic")
    part_floor("part_civic_floor_b", "civic", 1, "civic")
    part_floor("part_hospital_floor_a", "hospital", 0, "hospital")
    part_floor("part_hospital_floor_b", "hospital", 1, "hospital")
    part_floor("part_lab_floor_a", "lab", 0, "lab")
    part_floor("part_lab_floor_b", "lab", 1, "lab")
    part_floor("part_academy_floor_a", "civic", 0, "academy")
    part_floor("part_academy_floor_b", "civic", 1, "academy")
    part_floor("part_library_floor_a", "civic", 0, "library")

    part_roof("part_roof_a", "office", "office")
    part_roof("part_roof_b", "apartment", "apartment")
    part_roof("part_roof_c", "mall", "mall")
    part_roof("part_roof_hotel", "hotel", "hotel")
    part_roof("part_roof_hospital", "hospital", "hospital")
    part_roof("part_roof_lab", "lab", "lab")
    part_roof("part_roof_civic", "civic", "civic")
    part_roof("part_roof_academy", "civic", "academy")
    part_roof("part_roof_library", "civic", "library")


if __name__ == "__main__":
    build_parts()


def build_park():
    c = Canvas(32, 32, 12, "apartment")
    st = c.style
    # 公园地面与十字步道
    c.fill(0, 0, 0, 31, 0, 31, "minecraft:grass_block")
    for x in range(0, 32):
        for z in (14, 15, 16, 17):
            c.set(x, 0, z, "minecraft:polished_andesite")
    for z in range(0, 32):
        for x in (14, 15, 16, 17):
            c.set(x, 0, z, "minecraft:polished_andesite")
    # 长椅、花坛、树池
    for x in (6, 24):
        for z in (6, 24):
            c.set(x, 1, z, "minecraft:polished_andesite")
            c.set(x, 2, z, "minecraft:oak_leaves")
            c.set(x, 3, z, "minecraft:oak_leaves")
    for x, z in ((10, 14), (21, 14), (10, 17), (21, 17)):
        chair(c, x, 1, z, "north")
    for x in (7, 12, 19, 24):
        c.set(x, 1, 7, "minecraft:potted_fern")
        c.set(x, 1, 24, "minecraft:potted_fern")
    c.set(16, 1, 16, "minecraft:sea_lantern")
    c.export(os.path.join(OUT, "park.nbt"))


if __name__ == "__main__":
    build_park()


def build_construction():
    """城市施工地块：围挡、地基、脚手架、塔吊与临时办公。"""
    c = Canvas(32, 32, 24, "transit")
    # 场地
    c.fill(0, 0, 0, 31, 0, 31, "minecraft:gravel")
    c.fill(3, 1, 3, 28, 1, 28, "minecraft:polished_andesite")
    # 围挡
    for x in range(1, 31):
        for z in (1, 30):
            for y in range(1, 4):
                c.set(x, y, z, "minecraft:yellow_concrete" if y == 2 else "minecraft:polished_deepslate")
    for z in range(2, 30):
        for x in (1, 30):
            for y in range(1, 4):
                c.set(x, y, z, "minecraft:yellow_concrete" if y == 2 else "minecraft:polished_deepslate")
    # 基础坑与钢筋
    c.fill(5, 2, 5, 18, 2, 18, "minecraft:polished_andesite")
    for x in range(6, 18, 3):
        for z in range(6, 18, 3):
            c.set(x, 3, z, "minecraft:iron_bars")
            c.set(x, 4, z, "minecraft:iron_bars")
    # 脚手架
    for x in range(8, 15):
        for z in (8, 12):
            for y in range(3, 13):
                c.set(x, y, z, "minecraft:iron_bars" if y % 2 == 0 else "minecraft:oak_fence")
    # 塔吊
    for y in range(2, 20):
        c.set(23, y, 23, "minecraft:iron_block")
    c.fill(18, 19, 23, 23, 19, 23, "minecraft:iron_block")
    c.set(23, 20, 23, "minecraft:redstone_lamp", {"lit": "true"})
    # 临时办公与告示
    c.fill(23, 2, 6, 28, 3, 11, "minecraft:quartz_block")
    c.fill(24, 4, 7, 27, 4, 10, "minecraft:polished_andesite")
    c.sign(24, 1, 12, ["施工重地", "CONSTRUCTION"], 8)
    c.set(5, 1, 26, "minecraft:barrel")
    c.set(6, 1, 26, "minecraft:barrel")
    c.export(os.path.join(OUT, "construction_site.nbt"))


if __name__ == "__main__":
    build_construction()


# ==========================================================================
# 城市总体规划 v1.0 的新增地标与公共空间模板
# 坐标与名称见 design/city-map-masterplan.md；所有方块均为原版。
# ==========================================================================

def _tree(c: Canvas, cx: int, cz: int, base_y: int = 0, trunk: int = 5, rad: int = 2,
          wood: str = "minecraft:oak_log", leaf: str = "minecraft:oak_leaves"):
    """一棵方块树：树干 + 近球形树冠。越界由 Canvas.set 自己忽略。"""
    for i in range(trunk):
        c.set(cx, base_y + i + 1, cz, wood)
    top = base_y + trunk + 2
    for dy in range(-2, 3):
        r = rad if dy == 0 else (rad if dy == -1 else max(1, rad - 1))
        for dx in range(-r, r + 1):
            for dz in range(-r, r + 1):
                if dx * dx + dz * dz > r * r + 1:
                    continue
                if dy == 2 and abs(dx) + abs(dz) > 1:
                    continue
                c.set(cx + dx, top + dy, cz + dz, leaf, {"persistent": "true"})


def _lamp(c: Canvas, x: int, z: int, base_y: int = 0, height: int = 3):
    for i in range(height):
        c.set(x, base_y + 1 + i, z, "minecraft:polished_blackstone")
    c.set(x, base_y + 1 + height, z, "minecraft:sea_lantern")


def build_clock_tower():
    """学舍之门 · 钟楼：跨在学园大道西入口的拱门钟楼（32×32×30）。"""
    st = style_variant("civic", wall="minecraft:quartz_block",
                       mullion="minecraft:polished_blackstone",
                       spandrel="minecraft:polished_andesite",
                       accent="minecraft:gold_block")
    c = Canvas(32, 32, 30, st)
    c.fill(0, 0, 0, 31, 0, 31, "minecraft:polished_andesite")
    c.fill(13, 0, 3, 18, 0, 28, "minecraft:smooth_quartz")
    # 两侧门墩
    for x0, x1 in ((6, 11), (20, 25)):
        c.fill(x0, 1, 8, x1, 15, 23, "minecraft:quartz_block")
        c.fill(x0, 6, 8, x1, 6, 23, "minecraft:polished_blackstone")
        c.fill(x0, 13, 8, x1, 13, 23, "minecraft:polished_blackstone")
        for z in (11, 20):
            c.fill(x0 + 1, 8, z, x1 - 1, 11, z + 1, "minecraft:light_blue_stained_glass")
        c.set(x0, 1, 8, "minecraft:sea_lantern")
        c.set(x1, 1, 23, "minecraft:sea_lantern")
    # 门洞上方的过梁
    c.fill(12, 12, 8, 19, 15, 23, "minecraft:quartz_block")
    c.fill(12, 15, 8, 19, 15, 23, "minecraft:polished_deepslate")
    c.fill(12, 12, 8, 19, 12, 8, "minecraft:polished_blackstone")
    c.fill(12, 12, 23, 19, 12, 23, "minecraft:polished_blackstone")
    for x in range(13, 19, 2):
        c.set(x, 11, 8, "minecraft:sea_lantern")
        c.set(x, 11, 23, "minecraft:sea_lantern")
    # 上部钟楼
    c.fill(10, 16, 10, 21, 25, 21, "minecraft:quartz_block")
    for z in (10, 21):
        c.fill(10, 16, z, 21, 16, z, "minecraft:polished_blackstone")
    # 四面钟盘
    for y in range(18, 25):
        for x in range(12, 20):
            edge = x in (12, 19) or y in (18, 24)
            c.set(x, y, 10, "minecraft:polished_blackstone" if edge else "minecraft:light_blue_stained_glass")
            c.set(x, y, 21, "minecraft:polished_blackstone" if edge else "minecraft:light_blue_stained_glass")
        for z in range(12, 20):
            edge = z in (12, 19) or y in (18, 24)
            c.set(10, y, z, "minecraft:polished_blackstone" if edge else "minecraft:light_blue_stained_glass")
            c.set(21, y, z, "minecraft:polished_blackstone" if edge else "minecraft:light_blue_stained_glass")
    for face in ((15, 10, 15), (15, 21, 15)):
        for y in range(19, 24):
            c.set(face[0], y, face[1], "minecraft:gold_block")
        c.set(16, 21, face[1], "minecraft:gold_block")
        c.set(17, 21, face[1], "minecraft:gold_block")
    for y in range(19, 24):
        c.set(10, y, 15, "minecraft:gold_block")
        c.set(21, y, 15, "minecraft:gold_block")
    c.set(10, 21, 16, "minecraft:gold_block")
    c.set(21, 21, 16, "minecraft:gold_block")
    # 冠顶
    c.fill(9, 26, 9, 22, 26, 22, "minecraft:polished_deepslate")
    c.fill(12, 27, 12, 19, 27, 19, "minecraft:polished_deepslate")
    c.fill(14, 28, 14, 17, 28, 17, "minecraft:polished_deepslate")
    c.set(15, 29, 15, "minecraft:gold_block")
    c.set(16, 29, 16, "minecraft:gold_block")
    c.sign(15, 12, 8, ["学舍之门", "ACADEMY GATE"], 8)
    # 两侧花池与长椅
    for x, z in ((3, 3), (28, 3), (3, 28), (28, 28)):
        c.set(x, 1, z, "minecraft:polished_blackstone")
        c.set(x, 2, z, "minecraft:oak_leaves", {"persistent": "true"})
    c.export(os.path.join(OUT, "clock_tower.nbt"))


def build_gymnasium():
    """学园体育馆：玻璃幕墙球馆 + 室内木地板球场（32×32×17）。"""
    st = style_variant("transit", wall="minecraft:quartz_block",
                       mullion="minecraft:polished_blackstone",
                       spandrel="minecraft:light_blue_concrete",
                       glass="minecraft:light_blue_stained_glass",
                       accent="minecraft:cyan_concrete",
                       roof="minecraft:polished_andesite")
    c = Canvas(32, 32, 18, st)
    c.fill(0, 0, 0, 31, 0, 31, "minecraft:polished_andesite")
    c.fill(4, 0, 4, 27, 0, 27, "minecraft:birch_planks")
    for i in range(5, 27):
        for z in (5, 26):
            c.set(i, 0, z, "minecraft:white_concrete")
        for x in (5, 26):
            c.set(x, 0, i, "minecraft:white_concrete")
    for z in range(6, 26):
        c.set(15, 0, z, "minecraft:white_concrete")
        c.set(16, 0, z, "minecraft:white_concrete")
    for dx in range(-4, 5):
        for dz in range(-4, 5):
            d2 = dx * dx + dz * dz
            if 13 <= d2 <= 26:
                c.set(15 + dx, 0, 15 + dz, "minecraft:white_concrete")
    # 两侧篮架
    for hx in (4, 27):
        c.set(hx, 1, 15, "minecraft:polished_blackstone")
        c.set(hx, 2, 15, "minecraft:polished_blackstone")
        c.set(hx, 3, 15, "minecraft:white_concrete")
        c.set(hx, 4, 15, "minecraft:iron_bars")
    # 玻璃幕墙（北侧正中留门）
    for y in range(1, 10):
        for x in range(32):
            for z in (0, 31):
                if z == 0 and 13 <= x <= 18 and y <= 4:
                    continue
                if y in (4, 9):
                    c.set(x, y, z, st["spandrel"])
                elif x % 4 == 0:
                    c.set(x, y, z, st["mullion"])
                else:
                    c.set(x, y, z, st["glass"])
        for z in range(1, 31):
            for x in (0, 31):
                if y in (4, 9):
                    c.set(x, y, z, st["spandrel"])
                elif z % 4 == 0:
                    c.set(x, y, z, st["mullion"])
                else:
                    c.set(x, y, z, st["glass"])
    # 门头
    c.fill(11, 5, 0, 20, 6, 1, "minecraft:quartz_block")
    c.fill(11, 6, 0, 20, 6, 0, "minecraft:cyan_concrete")
    c.sign(15, 5, 0, ["学园体育馆", "GYMNASIUM"], 8)
    for x in (11, 20):
        c.set(x, 1, 1, "minecraft:sea_lantern")
    roof(c, 10, 0, 0, 31, 31, "transit")
    # 中央天窗（盖掉一部分屋面）
    for x in range(10, 22):
        for z in range(14, 20):
            c.set(x, 11, z, "minecraft:light_blue_stained_glass")
    for x in (10, 16, 21):
        for z in range(14, 20):
            c.set(x, 11, z, "minecraft:polished_blackstone")
    c.export(os.path.join(OUT, "gymnasium.nbt"))


def build_expo_center():
    """国际会展中心：2×2 街区的玻璃展馆（64×64×24），占 (6,-3) footprint 2。"""
    st = style_variant("transit", wall="minecraft:quartz_block",
                       mullion="minecraft:polished_blackstone",
                       spandrel="minecraft:light_blue_concrete",
                       glass="minecraft:light_blue_stained_glass",
                       accent="minecraft:cyan_concrete",
                       roof="minecraft:polished_andesite")
    c = Canvas(64, 64, 24, st)
    c.fill(0, 0, 0, 63, 0, 63, "minecraft:polished_andesite")
    c.fill(4, 0, 4, 59, 0, 59, "minecraft:smooth_quartz")
    c.fill(24, 0, 2, 39, 0, 12, "minecraft:light_gray_concrete")
    for y in range(1, 16):
        for x in range(64):
            for z in (0, 63):
                if z == 0 and 26 <= x <= 37 and y <= 5:
                    continue
                if y in (8, 15):
                    c.set(x, y, z, st["spandrel"])
                elif x % 4 == 0:
                    c.set(x, y, z, st["mullion"])
                else:
                    c.set(x, y, z, st["glass"])
        for z in range(1, 63):
            for x in (0, 63):
                if y in (8, 15):
                    c.set(x, y, z, st["spandrel"])
                elif z % 4 == 0:
                    c.set(x, y, z, st["mullion"])
                else:
                    c.set(x, y, z, st["glass"])
    # 入口雨棚 + 灯带
    c.fill(22, 7, 0, 41, 7, 5, "minecraft:polished_deepslate")
    c.fill(22, 8, 0, 41, 8, 0, "minecraft:cyan_concrete")
    for x in range(22, 42, 2):
        c.set(x, 6, 5, "minecraft:sea_lantern")
    for x in (22, 41):
        c.fill(x, 1, 4, x, 6, 4, "minecraft:polished_blackstone")
    c.sign(31, 9, 0, ["国际会展中心", "INTERNATIONAL EXPO CENTER"], 8)
    # 室内柱网
    for x in range(10, 60, 10):
        for z in range(12, 60, 10):
            for y in range(1, 15):
                c.set(x, y, z, "minecraft:quartz_block")
            c.set(x, 14, z, "minecraft:sea_lantern")
    roof(c, 16, 0, 0, 63, 63, "transit")
    # 中央抬升天窗
    c.fill(22, 17, 22, 41, 17, 41, "minecraft:light_blue_stained_glass")
    c.fill(26, 18, 26, 37, 18, 37, "minecraft:light_blue_stained_glass")
    c.fill(30, 19, 30, 33, 19, 33, "minecraft:light_blue_stained_glass")
    for v in (22, 41):
        c.fill(v, 17, 22, v, 17, 41, "minecraft:polished_blackstone")
        c.fill(22, 17, v, 41, 17, v, "minecraft:polished_blackstone")
    for x in (26, 37):
        c.fill(x, 18, 26, x, 18, 37, "minecraft:polished_blackstone")
        c.fill(26, 18, x, 37, 18, x, "minecraft:polished_blackstone")
    c.export(os.path.join(OUT, "expo_center.nbt"))


def build_tv_station():
    """学园都市电视台：11 层塔楼 + 红色识别灯带 + 天线桅杆（32×32×56）。"""
    st = style_variant("office", accent="minecraft:red_concrete",
                       glass="minecraft:light_blue_stained_glass")
    c = Canvas(32, 32, 56, st)
    c.seed = 42
    floors = 11
    for level in range(floors):
        y = level * 4
        floor_slab(c, y, 0, 0, 31, 31)
        facade(c, y, 0, 0, 31, 31, ground=(level == 0), level=level)
        if level == 0:
            compact_lobby(c, y, "office")
            c.sign(16, y + 1, 2, ["学园都市电视台", "ACADEMY TV"], 8)
        else:
            compact_floor(c, y, 0, 0, 31, 31, st, level, "office")
        stairs(c, y)
    roof(c, floors * 4, 0, 0, 31, 31, "office")
    for y in range(46, 53):
        c.set(15, y, 15, "minecraft:iron_block" if y % 3 == 0 else "minecraft:polished_blackstone")
    c.set(15, 53, 15, "minecraft:red_concrete")
    c.set(15, 54, 15, "minecraft:redstone_lamp", {"lit": "true"})
    for d in range(-3, 4):
        c.set(15 + d, 49, 15, "minecraft:iron_bars")
    for x in range(2, 30, 4):
        c.building_neon(x, floors * 4 + 1, 0, x)
    c.billboard(16, 8, 0, 1, "north")
    c.export(os.path.join(OUT, "tv_station.nbt"))


def build_observatory():
    """学园天文台：圆形观测大厅 + 阶梯穹顶 + 望远镜（32×32×22）。"""
    st = style_variant("lab", wall="minecraft:quartz_block",
                       mullion="minecraft:polished_blackstone",
                       spandrel="minecraft:light_blue_concrete",
                       glass="minecraft:light_blue_stained_glass",
                       accent="minecraft:cyan_concrete",
                       roof="minecraft:polished_andesite")
    c = Canvas(32, 32, 22, st)
    c.fill(0, 0, 0, 31, 0, 31, "minecraft:polished_andesite")
    c.fill(14, 0, 0, 17, 0, 8, "minecraft:smooth_quartz")
    for x in range(6, 26):
        for z in range(7, 25):
            edge = x in (6, 25) or z in (7, 24)
            for y in range(1, 8):
                if edge:
                    if y in (4, 7):
                        c.set(x, y, z, st["spandrel"])
                    elif (x + z + y) % 5 == 0:
                        c.set(x, y, z, st["glass"])
                    elif x % 4 == 0 or z % 4 == 0:
                        c.set(x, y, z, st["mullion"])
                    else:
                        c.set(x, y, z, "minecraft:quartz_block")
    c.fill(7, 0, 8, 24, 0, 23, "minecraft:smooth_quartz")
    c.fill(7, 7, 8, 24, 7, 23, "minecraft:polished_andesite")
    for x in range(14, 18):
        for y in range(1, 4):
            c.set(x, y, 7, AIR)
    c.sign(13, 5, 7, ["学园天文台", "OBSERVATORY"], 8)
    # 室内展台与星空灯
    c.fill(14, 1, 12, 17, 1, 13, "minecraft:polished_blackstone")
    c.set(15, 2, 12, "minecraft:sea_lantern")
    c.set(16, 2, 13, "minecraft:sea_lantern")
    # 阶梯穹顶
    for i in range(10, 0, -1):
        y = 8 + (10 - i)
        x0, x1 = 16 - i, 15 + i
        z0, z1 = 16 - i, 15 + i
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if i in (10, 6):
                    c.set(x, y, z, st["mullion"])
                elif i in (8, 4):
                    c.set(x, y, z, st["glass"])
                else:
                    c.set(x, y, z, "minecraft:smooth_quartz")
    # 星空灯
    for x, z in ((10, 14), (21, 17), (14, 22), (17, 9)):
        c.set(x, 9, z, "minecraft:sea_lantern")
    # 望远镜
    for y in range(18, 21):
        c.set(15, y, 15, "minecraft:polished_blackstone")
    c.set(15, 21, 15, "minecraft:gold_block")
    c.set(16, 21, 15, "minecraft:gold_block")
    c.set(15, 20, 16, "minecraft:light_blue_stained_glass")
    # 外部花池与长椅
    for x, z in ((3, 4), (28, 4), (3, 27), (28, 27)):
        c.set(x, 1, z, "minecraft:polished_blackstone")
        c.set(x, 2, z, "minecraft:sea_lantern")
    chair(c, 12, 1, 4, "south")
    chair(c, 19, 1, 4, "south")
    c.export(os.path.join(OUT, "observatory.nbt"))


def build_hub():
    """中央换乘枢纽：玻璃换乘大厅 + 公交/地铁双标识（32×32×15）。"""
    st = style_variant("transit", wall="minecraft:quartz_block",
                       mullion="minecraft:polished_blackstone",
                       spandrel="minecraft:polished_deepslate",
                       glass="minecraft:light_blue_stained_glass",
                       accent="minecraft:cyan_concrete",
                       roof="minecraft:polished_deepslate")
    c = Canvas(32, 32, 15, st)
    c.fill(0, 0, 0, 31, 0, 31, "minecraft:polished_andesite")
    c.fill(4, 0, 4, 27, 0, 27, "minecraft:polished_diorite")
    c.fill(10, 0, 10, 21, 0, 21, "minecraft:light_gray_carpet")
    for y in range(1, 9):
        for x in range(32):
            for z in (0, 31):
                if 12 <= x <= 19 and y <= 5:
                    continue
                if y == 8:
                    c.set(x, y, z, st["spandrel"])
                elif x % 4 == 0:
                    c.set(x, y, z, st["mullion"])
                else:
                    c.set(x, y, z, st["glass"])
        for z in range(1, 31):
            for x in (0, 31):
                if 12 <= z <= 19 and y <= 5:
                    continue
                if y == 8:
                    c.set(x, y, z, st["spandrel"])
                elif z % 4 == 0:
                    c.set(x, y, z, st["mullion"])
                else:
                    c.set(x, y, z, st["glass"])
    # 顶棚
    c.fill(0, 9, 0, 31, 9, 31, "minecraft:polished_deepslate")
    c.fill(4, 10, 4, 27, 10, 27, "minecraft:light_blue_stained_glass")
    for x in range(4, 28, 6):
        c.fill(x, 10, 4, x, 10, 27, "minecraft:polished_blackstone")
    for z in range(4, 28, 6):
        c.fill(4, 10, z, 27, 10, z, "minecraft:polished_blackstone")
    c.fill(4, 11, 4, 27, 11, 4, "minecraft:cyan_concrete")
    # 标识
    c.sign(15, 6, 0, ["中央换乘枢纽", "TRANSFER HUB"], 8)
    c.sign(9, 7, 0, ["公交 BUS"], 8)
    c.sign(22, 7, 0, ["地铁 METRO"], 8)
    # 闸机
    for x in range(8, 24, 3):
        c.fill(x, 1, 12, x, 2, 12, "minecraft:polished_blackstone")
        c.set(x, 3, 12, "minecraft:sea_lantern")
    # 候车长椅
    for z in (4, 24):
        chair(c, 4, 1, z, "east" if z == 4 else "west")
        chair(c, 27, 1, z, "west" if z == 4 else "east")
    for x in (6, 14, 18, 26):
        c.set(x, 1, 28, "minecraft:sea_lantern")
    c.export(os.path.join(OUT, "hub.nbt"))


def build_old_town_gate():
    """旧城闸门：黄黑警示门架 + 登记岗亭（32×32×15）。"""
    st = style_variant("transit", wall="minecraft:polished_deepslate",
                       mullion="minecraft:polished_blackstone",
                       spandrel="minecraft:polished_blackstone",
                       glass="minecraft:light_blue_stained_glass",
                       accent="minecraft:yellow_concrete",
                       roof="minecraft:polished_deepslate")
    c = Canvas(32, 32, 15, st)
    c.fill(0, 0, 0, 31, 0, 31, "minecraft:polished_andesite")
    c.fill(14, 0, 11, 17, 0, 20, "minecraft:gray_concrete")
    # 双门墩（沿 z 方向留出中间 8 格通道）
    for z0, z1 in ((3, 11), (20, 28)):
        c.fill(12, 1, z0, 19, 9, z1, "minecraft:polished_deepslate")
        c.fill(12, 5, z0, 19, 5, z1, "minecraft:yellow_concrete")
        c.fill(12, 10, z0, 19, 10, z1, "minecraft:polished_blackstone")
        c.fill(12, 11, z0 + 1, 19, 11, z1 - 1, "minecraft:polished_deepslate")
        c.set(12, 2 + 4, z0 + 1, "minecraft:sea_lantern")
        c.set(19, 7, z1 - 1, "minecraft:sea_lantern")
    # 过梁
    c.fill(12, 8, 11, 19, 13, 20, "minecraft:polished_deepslate")
    c.fill(12, 13, 11, 19, 13, 20, "minecraft:polished_blackstone")
    c.fill(14, 10, 11, 17, 11, 11, "minecraft:yellow_concrete")
    c.sign(15, 11, 11, ["旧城管制区", "B 级登记"], 8)
    # 登记岗亭
    c.fill(3, 1, 3, 10, 4, 10, "minecraft:quartz_block")
    for x in range(4, 10):
        c.set(x, 2, 3, "minecraft:polished_blackstone" if x % 2 == 0 else "minecraft:light_blue_stained_glass")
    c.fill(3, 5, 3, 10, 5, 10, "minecraft:polished_deepslate")
    c.set(6, 6, 6, "minecraft:sea_lantern")
    c.sign(6, 1, 2, ["登记处", "CHECK-IN"], 8)
    # 路障
    for x in (8, 23):
        c.set(x, 1, 16, "minecraft:polished_blackstone")
        c.set(x, 2, 16, "minecraft:yellow_concrete")
    for x, z in ((2, 15), (29, 15), (2, 24), (29, 24)):
        c.set(x, 1, z, "minecraft:polished_blackstone")
        c.set(x, 2, z, "minecraft:redstone_lamp", {"lit": "true"})
    c.export(os.path.join(OUT, "old_town_gate.nbt"))


def build_central_park():
    """中央公园：环形步道 + 喷泉 + 花坛 + 树阵（100×100）。"""
    c = Canvas(100, 100, 10, "apartment")
    cx = cz = 49.5
    for x in range(100):
        for z in range(100):
            dx, dz = x - cx, z - cz
            d = math.hypot(dx, dz)
            if abs(dx) <= 2.5 or abs(dz) <= 2.5:
                c.set(x, 0, z, "minecraft:polished_andesite")
            if 29.0 <= d <= 33.5:
                c.set(x, 0, z, "minecraft:polished_andesite")
            if 37.0 <= d <= 38.2 and (int(dx * dx + dz * dz) % 7 < 4):
                c.set(x, 0, z, "minecraft:polished_diorite")
    for x in range(100):
        for z in range(100):
            dx, dz = x - cx, z - cz
            d = math.hypot(dx, dz)
            if d <= 4.2:
                c.set(x, 0, z, "minecraft:water")
            elif d <= 5.6:
                c.set(x, 0, z, "minecraft:smooth_quartz")
    c.fill(49, 1, 49, 50, 1, 50, "minecraft:smooth_quartz")
    c.set(49, 2, 49, "minecraft:sea_lantern")
    c.set(50, 2, 50, "minecraft:sea_lantern")
    for i in range(12):
        a = math.radians(15 + i * 30)
        tx = int(round(cx + math.cos(a) * 43))
        tz = int(round(cz + math.sin(a) * 43))
        _tree(c, tx, tz, 0, 4 + (i % 2), 2)
    for a in (45, 135, 225, 315):
        ar = math.radians(a)
        px = int(round(cx + math.cos(ar) * 27))
        pz = int(round(cz + math.sin(ar) * 27))
        for dx in range(-1, 2):
            for dz in range(-1, 2):
                c.set(px + dx, 1, pz + dz, "minecraft:poppy" if (dx + dz) % 2 == 0 else "minecraft:dandelion")
    for facing, x, z in (("south", 49, 16), ("north", 49, 83), ("west", 16, 49), ("east", 83, 49)):
        chair(c, x, 1, z, facing)
        chair(c, x + (1 if facing in ("north", "south") else 0), 1, z + (1 if facing in ("east", "west") else 0), facing)
    for a in (45, 135, 225, 315):
        ar = math.radians(a)
        _lamp(c, int(round(cx + math.cos(ar) * 35)), int(round(cz + math.sin(ar) * 35)), 0, 3)
    c.export(os.path.join(OUT, "central_park.nbt"))


def build_forest_glade():
    """学园之森中心林间空地：池塘 + 栈桥 + 环湖步道 + 密林（100×100）。"""
    c = Canvas(100, 100, 14, "apartment")
    cx = cz = 49.5
    for x in range(100):
        for z in range(100):
            dx, dz = x - cx, z - cz
            d = math.hypot(dx, dz)
            if 21.0 <= d <= 25.5:
                c.set(x, 0, z, "minecraft:gravel")
            if abs(dx) <= 1.5 and dz > 24:
                c.set(x, 0, z, "minecraft:gravel")
            if 14.0 <= d <= 17.0:
                c.set(x, 0, z, "minecraft:andesite")
    for x in range(100):
        for z in range(100):
            dx, dz = x - cx, z - cz
            d = math.hypot(dx, dz)
            if d <= 14.0:
                c.set(x, 0, z, "minecraft:water")
    # 木栈桥
    c.fill(46, 1, 64, 53, 1, 70, "minecraft:oak_planks")
    for x in (46, 53):
        for z in (66, 69):
            c.set(x, 2, z, "minecraft:oak_fence")
            c.set(x, 3, z, "minecraft:sea_lantern")
    for i in range(16):
        a = math.radians(i * 22.5 + 10)
        r = 33 + (i % 3) * 4
        tx = int(round(cx + math.cos(a) * r))
        tz = int(round(cz + math.sin(a) * r))
        _tree(c, tx, tz, 0, 5 + (i % 3), 3 if i % 3 == 0 else 2)
    for a in (30, 150, 270):
        ar = math.radians(a)
        px = int(round(cx + math.cos(ar) * 28))
        pz = int(round(cz + math.sin(ar) * 28))
        chair(c, px, 1, pz, "north" if a == 270 else "south")
    for a in (90, 180, 0, 270):
        ar = math.radians(a)
        _lamp(c, int(round(cx + math.cos(ar) * 29)), int(round(cz + math.sin(ar) * 29)), 0, 3)
    # 林间石块与蘑菇
    for i in range(18):
        a = math.radians(i * 37 + 11)
        r = 27 + (i % 4) * 5
        c.set(int(round(cx + math.cos(a) * r)), 1, int(round(cz + math.sin(a) * r)),
              "minecraft:mossy_cobblestone" if i % 2 == 0 else "minecraft:poppy")
    c.export(os.path.join(OUT, "forest_glade.nbt"))


def build_sports_field():
    """学园操场：4 道红色跑道 + 草地足球场 + 角旗（100×100，落在 128 格地块内）。"""
    c = Canvas(100, 100, 10, "transit")
    cx = cz = 49.5
    for x in range(100):
        for z in range(100):
            dx, dz = x - cx, z - cz
            d = max(abs(dx), abs(dz))
            if 29.5 < d <= 47.0:
                line = abs(d - 47.0) < 0.6 or abs(d - 42.5) < 0.6 or abs(d - 38.0) < 0.6 or abs(d - 33.5) < 0.6 or abs(d - 29.5) < 0.6
                c.set(x, 0, z, "minecraft:white_concrete" if line else "minecraft:red_concrete")
            elif d <= 29.5:
                c.set(x, 0, z, "minecraft:grass_block")
                rr = math.hypot(dx, dz)
                if abs(rr - 8.5) < 0.8:
                    c.set(x, 0, z, "minecraft:white_concrete")
                if (x == 49 or x == 50) and 29 <= z <= 70:
                    c.set(x, 0, z, "minecraft:white_concrete")
                if 20 <= abs(dx) <= 29 and abs(dz) <= 10:
                    if abs(abs(dz) - 10) < 0.8 or abs(abs(dx) - 20) < 0.8:
                        c.set(x, 0, z, "minecraft:white_concrete")
    for x, z in ((4, 4), (95, 4), (4, 95), (95, 95)):
        c.fill(x, 1, z, x, 3, z, "minecraft:polished_blackstone")
        c.set(x, 4, z, "minecraft:yellow_concrete")
    c.sign(48, 1, 2, ["学园操场", "SPORTS FIELD"], 8)
    for x in (30, 69):
        chair(c, x, 1, 3, "south")
    c.export(os.path.join(OUT, "sports_field.nbt"))


def build_forecourt():
    """行政前庭：行政大道东侧的仪式广场（96×96）。"""
    c = Canvas(96, 96, 10, "civic")
    cx = cz = 47.5
    for x in range(96):
        for z in range(96):
            dx, dz = x - cx, z - cz
            d = math.hypot(dx, dz)
            if abs(dx) <= 2.5 or abs(dz) <= 2.5:
                c.set(x, 0, z, "minecraft:smooth_quartz")
            if abs(abs(dx) - abs(dz)) <= 1.0 and 12 <= d <= 34:
                c.set(x, 0, z, "minecraft:smooth_quartz")
            if 19.0 <= d <= 23.0:
                c.set(x, 0, z, "minecraft:smooth_quartz")
            if d <= 6.5:
                c.set(x, 0, z, "minecraft:smooth_quartz")
            if 2.0 <= d <= 3.5:
                c.set(x, 0, z, "minecraft:gold_block")
            if 4.5 <= d <= 6.0:
                c.set(x, 0, z, "minecraft:polished_blackstone")
    c.fill(47, 1, 47, 48, 1, 48, "minecraft:polished_blackstone")
    c.set(47, 2, 47, "minecraft:sea_lantern")
    c.set(48, 2, 48, "minecraft:sea_lantern")
    for a in (45, 135, 225, 315):
        ar = math.radians(a)
        px = int(round(cx + math.cos(ar) * 33))
        pz = int(round(cz + math.sin(ar) * 33))
        _tree(c, px, pz, 0, 3, 1)
    for a in (0, 90, 180, 270):
        ar = math.radians(a)
        _lamp(c, int(round(cx + math.cos(ar) * 26)), int(round(cz + math.sin(ar) * 26)), 0, 3)
    for a in (0, 90, 180, 270):
        ar = math.radians(a)
        px = int(round(cx + math.cos(ar) * 12))
        pz = int(round(cz + math.sin(ar) * 12))
        chair(c, px, 1, pz, {0: "west", 90: "north", 180: "east", 270: "south"}[a])
    c.export(os.path.join(OUT, "forecourt.nbt"))


# ==========================================================================
# 城市总体规划 v2「湾岸都心」的 6 个新地标模板
# 对应 design/city-map-v2-proposal.md 的十二景：
#   yunta 云塔 / central_station 中央车站 / grand_theater 滨海大剧院
#   ferris_wheel 星海摩天轮 / lighthouse 潮汐灯塔 / academy_gate 学园之门
# ==========================================================================


def _ring(c: Canvas, x0, z0, x1, z1, y, block):
    for x in range(x0, x1 + 1):
        c.set(x, y, z0, block)
        c.set(x, y, z1, block)
    for z in range(z0, z1 + 1):
        c.set(x0, y, z, block)
        c.set(x1, y, z, block)


def _glass_shell(c: Canvas, x0, z0, x1, z1, y0, y1, wall, glass, mullion,
                 bay=5, band_every=8):
    """矩形玻璃幕墙外壳：角柱、竖梃、每 N 层腰线、其余玻璃。内部保持空。"""
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if x not in (x0, x1) and z not in (z0, z1):
                    continue
                corner = x in (x0, x1) and z in (z0, z1)
                if corner:
                    c.set(x, y, z, mullion)
                    continue
                if y == y0 or y == y1:
                    c.set(x, y, z, wall)
                    continue
                along = (z - z0) if x in (x0, x1) else (x - x0)
                if along % bay == 0:
                    c.set(x, y, z, mullion)
                elif y % band_every == 0:
                    c.set(x, y, z, wall)
                else:
                    c.set(x, y, z, glass)


def _disc(c: Canvas, cx: float, cz: float, radius: float, y: int, block: str,
          hollow: bool = False, inner: float = -1.0):
    for x in range(int(math.floor(cx - radius)) - 1, int(math.ceil(cx + radius)) + 2):
        for z in range(int(math.floor(cz - radius)) - 1, int(math.ceil(cz + radius)) + 2):
            d = math.hypot(x - cx, z - cz)
            if d <= radius and (not hollow or d >= inner):
                c.set(x, y, z, block)


def build_yunta():
    """云塔 · 观景台：170 格高的阶梯玻璃塔（32×32×170），湾岸天际线的主峰。"""
    st = style_variant("transit", wall="minecraft:smooth_quartz",
                       mullion="minecraft:polished_blackstone",
                       glass="minecraft:light_blue_stained_glass",
                       accent="minecraft:cyan_concrete", roof="minecraft:polished_andesite")
    c = Canvas(32, 32, 170, st)
    W, G, M = "minecraft:smooth_quartz", "minecraft:light_blue_stained_glass", "minecraft:polished_blackstone"
    CY, GD, SL = "minecraft:cyan_concrete", "minecraft:gold_block", "minecraft:sea_lantern"
    # 基座广场 + 裙楼大厅
    c.fill(0, 0, 0, 31, 0, 31, "minecraft:polished_andesite")
    c.fill(7, 0, 2, 24, 0, 3, "minecraft:smooth_quartz")
    _glass_shell(c, 4, 4, 27, 27, 1, 10, W, G, M, bay=4, band_every=5)
    _ring(c, 4, 4, 27, 27, 1, M)
    # 入口（北侧 z=4）
    for x in range(13, 19):
        for y in range(1, 5):
            c.set(x, y, 4, AIR)
    c.fill(12, 6, 1, 19, 6, 4, "minecraft:polished_blackstone")
    c.set(13, 6, 2, SL)
    c.set(18, 6, 2, SL)
    c.sign(15, 7, 4, ["云塔", "YUNTA TOWER", "观景台 · OBSERVATION"], 8)
    # 裙楼顶：退台过渡层
    _glass_shell(c, 5, 5, 26, 26, 11, 14, W, G, M, bay=4, band_every=4)
    _ring(c, 5, 5, 26, 26, 14, M)
    # 主塔身 20×20，y15..94
    _glass_shell(c, 6, 6, 25, 25, 15, 94, W, G, M, bay=4, band_every=10)
    for y in range(16, 94):
        c.set(15, y, 6, CY)
        c.set(15, y, 25, CY)
        c.set(6, y, 15, CY)
        c.set(25, y, 15, CY)
    for y in (24, 44, 64, 84):
        _ring(c, 6, 6, 25, 25, y, SL)
    # 观景层（26×26）y95..106
    _glass_shell(c, 3, 3, 28, 28, 95, 106, W, G, M, bay=4, band_every=6)
    _ring(c, 3, 3, 28, 28, 95, M)
    _ring(c, 3, 3, 28, 28, 96, SL)
    _ring(c, 3, 3, 28, 28, 105, SL)
    _ring(c, 3, 3, 28, 28, 106, M)
    for x, z in ((0, 15), (31, 15), (15, 0), (15, 31)):
        c.set(x, 96, z, SL)
    # 冠部 18×18 → 12×12 → 8×8
    _glass_shell(c, 7, 7, 24, 24, 107, 122, W, G, M, bay=4, band_every=8)
    _ring(c, 7, 7, 24, 24, 122, M)
    _glass_shell(c, 10, 10, 21, 21, 123, 136, W, G, M, bay=4, band_every=7)
    _ring(c, 10, 10, 21, 21, 136, M)
    _glass_shell(c, 12, 12, 19, 19, 137, 146, W, G, M, bay=4, band_every=5)
    c.fill(12, 147, 12, 19, 147, 19, M)
    c.fill(14, 148, 14, 17, 157, 17, "minecraft:polished_blackstone")
    c.fill(15, 158, 15, 16, 164, 16, "minecraft:iron_bars")
    c.set(15, 165, 15, "minecraft:redstone_lamp", {"lit": "true"})
    c.set(16, 165, 16, "minecraft:redstone_lamp", {"lit": "true"})
    c.set(15, 166, 15, "minecraft:gold_block")
    # 塔基四角花池与灯柱
    for x, z in ((1, 1), (30, 1), (1, 30), (30, 30)):
        c.set(x, 1, z, M)
        c.set(x, 2, z, SL)
    c.export(os.path.join(OUT, "yunta.nbt"))


def build_central_station():
    """中央车站：石英大拱厅 + 玻璃穹顶 + 双钟楼（64×64×32）。"""
    st = style_variant("transit", wall="minecraft:quartz_block",
                       mullion="minecraft:polished_blackstone",
                       spandrel="minecraft:light_blue_concrete",
                       glass="minecraft:light_blue_stained_glass",
                       accent="minecraft:gold_block", roof="minecraft:polished_andesite")
    c = Canvas(64, 64, 32, st)
    W, G, M = "minecraft:quartz_block", "minecraft:light_blue_stained_glass", "minecraft:polished_blackstone"
    SL, GD = "minecraft:sea_lantern", "minecraft:gold_block"
    # 站前广场铺地
    c.fill(0, 0, 0, 63, 0, 63, "minecraft:polished_andesite")
    c.fill(0, 0, 0, 63, 0, 9, "minecraft:smooth_stone")
    for x in range(2, 62, 6):
        c.set(x, 0, 4, "minecraft:polished_blackstone")
        c.set(x, 0, 6, "minecraft:polished_blackstone")
    # 大厅：x8..55, z14..52；墙 y1..18
    c.fill(8, 0, 14, 55, 0, 52, "minecraft:smooth_stone")
    _glass_shell(c, 8, 14, 55, 52, 1, 18, W, G, M, bay=6, band_every=6)
    _ring(c, 8, 14, 55, 52, 1, M)
    # 北入口：x26..37, y1..5
    for x in range(26, 38):
        for y in range(1, 6):
            c.set(x, y, 14, AIR)
    for x in (25, 38):
        for y in range(1, 7):
            c.set(x, y, 14, M)
    c.fill(24, 6, 12, 39, 6, 14, M)
    c.set(25, 6, 12, SL)
    c.set(38, 6, 12, SL)
    # 山花 + 大钟
    c.fill(22, 19, 14, 41, 28, 16, W)
    c.fill(22, 19, 14, 41, 19, 14, M)
    cx, cy = 31.5, 23.5
    for x in range(26, 38):
        for y in range(18, 29):
            d = math.hypot(x - cx, y - cy)
            if d <= 5.2:
                if d > 4.0:
                    c.set(x, y, 14, GD)
                else:
                    c.set(x, y, 14, "minecraft:light_blue_stained_glass")
    for i in range(4):
        c.set(int(round(cx)), 20 + i, 14, M)
        c.set(int(round(cx)) + 1, 23, 14, M)
    c.set(int(round(cx)), 24, 14, GD)
    # 站名
    c.sign(30, 8, 14, ["中央车站", "CENTRAL STATION"], 8)
    c.sign(33, 8, 14, ["CENTRAL STATION", "学园都市 · 湾岸都心"], 8)
    c.billboard(31, 10, 14, 0, "north")
    c.billboard(40, 10, 14, 1, "north")
    c.billboard(23, 10, 14, 2, "north")
    # 前部双钟楼：x2..12 & 51..61, z8..18, y1..26
    for xa, xb in ((2, 12), (51, 61)):
        c.fill(xa, 1, 8, xb, 25, 18, W)
        c.fill(xa, 1, 8, xb, 3, 18, M)
        c.fill(xa, 25, 8, xb, 25, 18, M)
        for y in (8, 12, 16, 20):
            c.fill(xa, y, 8, xb, y, 8, M)
            c.fill(xa, y, 18, xb, y, 18, M)
            c.fill(xa, y, 8, xa, y, 18, M)
            c.fill(xb, y, 8, xb, y, 18, M)
        for y in (5, 6, 10, 11, 14, 15, 18, 19, 22, 23):
            for x in range(xa + 2, xb - 1, 3):
                c.set(x, y, 8, G)
                c.set(x, y, 18, G)
            for z in range(10, 18, 3):
                c.set(xa, y, z, G)
                c.set(xb, y, z, G)
        c.fill(xa + 1, 26, 9, xb - 1, 26, 17, M)
        # 钟面（朝北 z=8）
        for x in range(xa + 2, xb - 1):
            for y in range(20, 25):
                c.set(x, y, 8, GD if (x + y) % 3 else "minecraft:light_blue_stained_glass")
            c.set(x, 23, 8, M)
    # 玻璃桶拱屋顶：沿 z 方向起拱，跨 x9..54
    for z in range(15, 52):
        t = (z - 33.0) / 18.5
        if abs(t) >= 1.0:
            continue
        h = 7.0 * math.sqrt(max(0.0, 1.0 - t * t))
        yy = 18 + int(round(h))
        for x in range(9, 55):
            if (x - 9) % 5 == 0:
                c.set(x, yy, z, M)
            elif z == 33:
                c.set(x, yy, z, "minecraft:cyan_concrete")
            else:
                c.set(x, yy, z, G)
    # 端墙封边
    for xx in (9, 54):
        for z in range(15, 52):
            t = (z - 33.0) / 18.5
            if abs(t) < 1.0:
                h = 18 + int(round(7.0 * math.sqrt(1.0 - t * t)))
                c.set(xx, h + 1, z, W)
    # 屋顶脊灯与入口灯柱
    for x in range(14, 52, 6):
        c.set(x, 26, 33, SL)
    for x in (24, 39):
        c.set(x, 1, 11, M)
        c.set(x, 2, 11, SL)
        c.set(x, 3, 11, M)
    c.export(os.path.join(OUT, "central_station.nbt"))


def build_grand_theater():
    """滨海大剧院：玻璃门厅 + 椭圆壳体穹顶 + 金色雨棚（48×48×28）。"""
    st = style_variant("transit", wall="minecraft:smooth_quartz",
                       mullion="minecraft:polished_blackstone",
                       glass="minecraft:light_blue_stained_glass",
                       accent="minecraft:gold_block")
    c = Canvas(48, 48, 28, st)
    Q, G, M = "minecraft:smooth_quartz", "minecraft:light_blue_stained_glass", "minecraft:polished_blackstone"
    GD, SL = "minecraft:gold_block", "minecraft:sea_lantern"
    c.fill(0, 0, 0, 47, 0, 47, "minecraft:polished_andesite")
    c.fill(0, 0, 0, 47, 0, 12, "minecraft:smooth_stone")
    _glass_shell(c, 8, 14, 39, 43, 1, 16, Q, G, M, bay=5, band_every=8)
    _ring(c, 8, 14, 39, 43, 1, M)
    for x in range(21, 27):
        for y in range(1, 6):
            c.set(x, y, 14, AIR)
    c.fill(18, 6, 12, 29, 6, 14, GD)
    c.sign(23, 7, 14, ["滨海大剧院", "GRAND THEATER"], 8)
    c.billboard(32, 9, 14, 3, "north")
    c.billboard(15, 9, 14, 4, "north")
    # 壳形穹顶
    for x in range(8, 40):
        for z in range(14, 44):
            nx = (x - 23.5) / 16.0
            nz = (z - 28.5) / 15.0
            d = nx * nx + nz * nz
            if d > 1.0:
                continue
            y = 16 + int(round(9.0 * math.sqrt(1.0 - d)))
            if (x - 8) % 5 == 0:
                col = M
            elif abs(nx) < 0.18:
                col = GD if z % 4 == 0 else G
            elif d > 0.78:
                col = "minecraft:quartz_block"
            else:
                col = Q
            c.set(x, y, z, col)
            if d > 0.68:
                for yy in range(17, y):
                    c.set(x, yy, z, Q)
    # 穹顶脊灯 / 入口灯
    for z in range(16, 44, 3):
        c.set(23, 26, z, SL)
        c.set(24, 26, z, SL)
    for x in (20, 27):
        c.set(x, 1, 11, M)
        c.set(x, 2, 11, SL)
    # 两侧金色立柱
    for z in (14, 43):
        for x in (8, 39):
            c.set(x, 1, z, GD)
            c.set(x, 2, z, GD)
    c.export(os.path.join(OUT, "grand_theater.nbt"))


def build_ferris_wheel():
    """星海摩天轮 · 游艇码头：48×48 木栈台 + 20 格半径的观景轮（48×48×68）。"""
    st = style_variant("transit", accent="minecraft:gold_block")
    c = Canvas(48, 48, 68, st)
    WH, CY, IR, GD, SL = ("minecraft:white_concrete", "minecraft:cyan_concrete",
                          "minecraft:iron_bars", "minecraft:gold_block", "minecraft:sea_lantern")
    G = "minecraft:light_blue_stained_glass"
    M = "minecraft:polished_blackstone"
    DECK = "minecraft:dark_oak_planks"
    c.fill(0, 0, 0, 47, 0, 47, DECK)
    _ring(c, 0, 0, 47, 47, 1, "minecraft:polished_blackstone")
    # 码头边缘系缆桩
    for x in range(4, 47, 6):
        c.set(x, 1, 1, "minecraft:polished_blackstone")
        c.set(x, 1, 46, "minecraft:polished_blackstone")
    cx, cy, zc, R = 24.0, 38.0, 24, 20.0
    # 轮缘（两层厚）
    for x in range(0, 48):
        for y in range(0, 68):
            d = math.hypot(x - cx, y - cy)
            if abs(d - R) < 0.9:
                ang = math.atan2(y - cy, x - cx)
                col = CY if int(math.floor((ang + math.pi) / (math.pi / 10))) % 2 == 0 else WH
                c.set(x, y, 23, col)
                c.set(x, y, 24, col)
    # 辐条
    for k in range(12):
        ang = k * math.pi / 6.0
        for t in range(1, int(R)):
            x = int(round(cx + math.cos(ang) * t))
            y = int(round(cy + math.sin(ang) * t))
            c.set(x, y, 23, IR)
            c.set(x, y, 24, IR)
    # 轮毂
    for dx in range(-2, 3):
        for dy in range(-2, 3):
            if dx * dx + dy * dy <= 5:
                for z in (22, 23, 24, 25):
                    c.set(int(cx) + dx, int(cy) + dy, z, GD)
    # 8 个观景舱（悬在轮缘外侧）
    cabin_cols = ["minecraft:red_concrete", "minecraft:yellow_concrete", "minecraft:cyan_concrete",
                  "minecraft:lime_concrete", "minecraft:orange_concrete", "minecraft:light_blue_concrete",
                  "minecraft:magenta_concrete", "minecraft:white_concrete"]
    for k in range(8):
        ang = k * math.pi / 4.0 + math.pi / 8.0
        px = int(round(cx + math.cos(ang) * (R + 2.5)))
        py = int(round(cy + math.sin(ang) * (R + 2.5)))
        col = cabin_cols[k]
        for dx in range(-1, 2):
            for dy in range(-1, 2):
                for dz in range(22, 27):
                    c.set(px + dx, py + 1 + dy, dz, SL if dz in (22, 26) else G)
        c.fill(px - 1, py + 2, 22, px + 1, py + 2, 26, col)
        c.set(px, py + 3, 24, col)
    # A 字支架（沿 x 方向两条腿，z=22/26 各一组）
    for zz in (22, 26):
        for t in range(0, 101, 2):
            f = t / 100.0
            x = int(round(cx + (16 - cx) * f))
            y = int(round(cy * (1 - f)))
            c.set(x, y, zz, WH)
            c.set(x, y + 1, zz, WH)
            c.set(x, y + 2, zz, WH)
            x2 = int(round(cx + (32 - cx) * f))
            c.set(x2, y, zz, WH)
            c.set(x2, y + 1, zz, WH)
            c.set(x2, y + 2, zz, WH)
    # 底座基脚
    for x in (16, 32):
        c.fill(x - 2, 1, 21, x + 2, 2, 27, "minecraft:polished_blackstone")
    # 售票亭
    c.fill(2, 1, 2, 8, 5, 8, "minecraft:smooth_quartz")
    c.fill(3, 2, 2, 7, 4, 2, G)
    c.fill(2, 6, 2, 8, 6, 8, M)
    c.set(5, 7, 5, SL)
    c.sign(5, 2, 1, ["星海摩天轮", "STARSEA WHEEL"], 8)
    c.sign(24, 2, 5, ["游艇码头", "YACHT PIER"], 8)
    for x in (22, 26):
        c.set(x, 1, 5, M)
        c.set(x, 2, 5, SL)
    c.export(os.path.join(OUT, "ferris_wheel.nbt"))


def build_lighthouse():
    """潮汐灯塔：红白相间圆塔 + 玻璃灯室 + 海晶灯（34×34×48）。"""
    st = style_variant("transit", accent="minecraft:gold_block")
    c = Canvas(34, 34, 48, st)
    WH, RD, M = "minecraft:white_concrete", "minecraft:red_concrete", "minecraft:polished_blackstone"
    SL, GD, G = "minecraft:sea_lantern", "minecraft:gold_block", "minecraft:light_blue_stained_glass"
    # 礁石基座
    c.fill(0, 0, 0, 33, 0, 33, "minecraft:stone_bricks")
    for x in range(34):
        for z in range(34):
            if (x + z) % 4 == 0:
                c.set(x, 0, z, "minecraft:polished_andesite")
    c.fill(4, 1, 4, 29, 1, 29, "minecraft:polished_andesite")
    cx = cz = 16.5
    for y in range(2, 36):
        radius = 10.5 - 5.5 * (y - 2) / 33.0
        for x in range(34):
            for z in range(34):
                d = math.hypot(x - cx, z - cz)
                if abs(d - radius) <= 0.8:
                    c.set(x, y, z, RD if (y // 6) % 2 == 0 else WH)
    # 塔门（北侧）
    for x in range(15, 19):
        for y in range(2, 6):
            c.set(x, y, 6, AIR)
    c.fill(14, 6, 6, 19, 6, 7, M)
    c.sign(16, 4, 5, ["潮汐灯塔", "TIDE LIGHTHOUSE"], 8)
    # 观景台 y36..38
    for y, rad, col in ((36, 7.2, WH), (37, 7.2, WH), (38, 7.2, M)):
        for x in range(34):
            for z in range(34):
                if math.hypot(x - cx, z - cz) <= rad:
                    c.set(x, y, z, col)
    _ring(c, 10, 10, 23, 23, 39, M)
    # 玻璃灯室 y39..44
    for y in range(39, 45):
        for x in range(10, 24):
            for z in range(10, 24):
                boundary = x in (10, 23) or z in (10, 23)
                if boundary:
                    c.set(x, y, z, M if (x + z) % 3 == 0 else G)
    c.fill(15, 40, 15, 17, 43, 17, SL)
    # 穹顶 + 风标
    for i, rad in enumerate((6.5, 5.2, 3.7, 2.1, 0.9)):
        y = 45 + i
        for x in range(34):
            for z in range(34):
                if math.hypot(x - cx, z - cz) <= rad:
                    c.set(x, y, z, RD if i % 2 == 0 else M)
    c.set(16, 50 - 1, 16, GD)
    # 灯室外的 8 盏警示灯
    for x, z in ((10, 10), (23, 10), (10, 23), (23, 23)):
        c.set(x, 39, z, SL)
    c.export(os.path.join(OUT, "lighthouse.nbt"))


def build_academy_gate():
    """学园之门：跨在学园大道上的 20×44 拱门钟楼（20×24×44）。"""
    st = style_variant("civic", wall="minecraft:smooth_quartz",
                       mullion="minecraft:polished_blackstone",
                       spandrel="minecraft:light_blue_concrete",
                       accent="minecraft:gold_block")
    c = Canvas(20, 44, 24, st)
    Q, M, G, GD, SL = ("minecraft:smooth_quartz", "minecraft:polished_blackstone",
                       "minecraft:light_blue_stained_glass", "minecraft:gold_block",
                       "minecraft:sea_lantern")
    c.fill(0, 0, 0, 19, 0, 43, "minecraft:polished_andesite")
    # 两侧门墩：z 0..6 与 37..43，x 0..19，y1..18
    for z0, z1 in ((0, 6), (37, 43)):
        c.fill(0, 1, z0, 19, 18, z1, Q)
        c.fill(0, 1, z0, 19, 3, z1, M)
        c.fill(0, 17, z0, 19, 18, z1, M)
        # 竖窗
        for zz in (z0 + 2, z1 - 2):
            for y in range(6, 16, 4):
                for x in range(2, 18, 4):
                    c.fill(x, y, zz, x + 1, y + 2, zz, G)
        # 墩顶灯
        for x in (4, 15):
            c.set(x, 19, (z0 + z1) // 2, SL)
    # 过梁：y19..23 横跨整座门（z0..43）
    c.fill(0, 19, 0, 19, 23, 43, Q)
    c.fill(0, 19, 0, 19, 19, 43, M)
    c.fill(0, 23, 0, 19, 23, 43, M)
    for x in range(20):
        for z in range(0, 44, 4):
            c.set(x, 22, z, SL if (x + z) % 8 == 0 else "minecraft:cyan_concrete")
    # 朝东 / 朝西的大钟（x=0 与 x=19 面，z 中心 22，y 中心 21）
    for xf in (0, 19):
        for dz in range(-4, 5):
            for dy in range(-3, 4):
                d = math.hypot(dz, dy)
                if d <= 4.2:
                    col = GD if d > 3.2 else "minecraft:light_blue_stained_glass"
                    c.set(xf, 21 + dy, 22 + dz, col)
        for i in range(3):
            c.set(xf, 21 + i, 22, M)
        c.set(xf, 21, 23, M)
        c.set(xf, 21, 24, GD)
        c.set(xf, 22, 22, GD)
    # 朝北 / 朝南的小钟
    for zf, rot in ((0, 8), (43, 0)):
        for dx in range(-3, 4):
            for dy in range(-3, 4):
                d = math.hypot(dx, dy)
                if d <= 3.2:
                    c.set(9 + dx, 14 + dy, zf, GD if d > 2.2 else "minecraft:light_blue_stained_glass")
        c.set(9, 14, zf, M)
        c.sign(9, 5, zf, ["学园之门", "ACADEMY GATE"], rot)
    # 顶部中央金冠
    c.fill(8, 24, 21, 11, 24, 23, GD)
    c.set(9, 25, 22, SL)
    # 门前花池灯
    for x in (2, 17):
        for z in (8, 35):
            c.set(x, 1, z, M)
            c.set(x, 2, z, SL)
    c.export(os.path.join(OUT, "academy_gate.nbt"))


def build_landmarks():
    build_yunta()
    build_central_station()
    build_grand_theater()
    build_ferris_wheel()
    build_lighthouse()
    build_academy_gate()
    build_clock_tower()
    build_gymnasium()
    build_expo_center()
    build_tv_station()
    build_observatory()
    build_hub()
    build_old_town_gate()
    build_central_park()
    build_forest_glade()
    build_sports_field()
    build_forecourt()
    add_standard("institute", style_variant("lab", accent="minecraft:cyan_concrete"),
                 floors=8, seed=43, interior="lab")
    add_standard("health_station", style_variant("hospital", accent="minecraft:lime_concrete"),
                 floors=3, seed=44, interior="hospital")


if __name__ == "__main__":
    build_landmarks()
