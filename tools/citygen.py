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
        "floor": "minecraft:light_gray_concrete",
        "roof": "minecraft:smooth_stone",
        "wall": "minecraft:white_concrete",
        "spandrel": "minecraft:light_gray_concrete",
        "mullion": "minecraft:polished_diorite",
        "glass": "minecraft:glass",
        "dark_glass": "minecraft:tinted_glass",
        "accent": "minecraft:cyan_concrete",
        "carpet": "minecraft:light_gray_carpet",
        "interior": "minecraft:smooth_quartz",
    },
    "hotel": {
        "floor": "minecraft:smooth_stone",
        "roof": "minecraft:polished_diorite",
        "wall": "minecraft:quartz_block",
        "spandrel": "minecraft:white_concrete",
        "mullion": "minecraft:polished_diorite",
        "glass": "minecraft:glass",
        "dark_glass": "minecraft:tinted_glass",
        "accent": "minecraft:gold_block",
        "carpet": "minecraft:white_carpet",
        "interior": "minecraft:smooth_quartz",
    },
    "apartment": {
        "floor": "minecraft:light_gray_concrete",
        "roof": "minecraft:smooth_stone",
        "wall": "minecraft:white_concrete",
        "spandrel": "minecraft:light_gray_concrete",
        "mullion": "minecraft:birch_planks",
        "glass": "minecraft:glass",
        "dark_glass": "minecraft:tinted_glass",
        "accent": "minecraft:oak_planks",
        "carpet": "minecraft:light_gray_carpet",
        "interior": "minecraft:birch_planks",
    },
    "hospital": {
        "floor": "minecraft:smooth_quartz",
        "roof": "minecraft:polished_diorite",
        "wall": "minecraft:white_concrete",
        "spandrel": "minecraft:light_blue_concrete",
        "mullion": "minecraft:white_concrete",
        "glass": "minecraft:glass",
        "dark_glass": "minecraft:tinted_glass",
        "accent": "minecraft:red_concrete",
        "carpet": "minecraft:light_blue_carpet",
        "interior": "minecraft:smooth_quartz",
    },
    "civic": {
        "floor": "minecraft:polished_diorite",
        "roof": "minecraft:polished_deepslate",
        "wall": "minecraft:polished_diorite",
        "spandrel": "minecraft:white_concrete",
        "mullion": "minecraft:polished_blackstone",
        "glass": "minecraft:glass",
        "dark_glass": "minecraft:tinted_glass",
        "accent": "minecraft:gold_block",
        "carpet": "minecraft:gray_carpet",
        "interior": "minecraft:smooth_quartz",
    },
    "mall": {
        "floor": "minecraft:polished_diorite",
        "roof": "minecraft:smooth_stone",
        "wall": "minecraft:white_concrete",
        "spandrel": "minecraft:white_concrete",
        "mullion": "minecraft:polished_diorite",
        "glass": "minecraft:glass",
        "dark_glass": "minecraft:glass",
        "accent": "minecraft:cyan_concrete",
        "carpet": "minecraft:white_carpet",
        "interior": "minecraft:smooth_quartz",
    },
    "transit": {
        "floor": "minecraft:polished_andesite",
        "roof": "minecraft:smooth_stone",
        "wall": "minecraft:light_gray_concrete",
        "spandrel": "minecraft:gray_concrete",
        "mullion": "minecraft:polished_blackstone",
        "glass": "minecraft:glass",
        "dark_glass": "minecraft:tinted_glass",
        "accent": "minecraft:yellow_concrete",
        "carpet": "minecraft:gray_carpet",
        "interior": "minecraft:smooth_stone",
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
        colors = ("cyan", "magenta", "yellow", "red")
        self.set(x, y, z, "dushiyineng:city_neon_" + colors[abs(seed) % 4])

    def billboard(self, x, y, z, ad=0, facing="north"):
        tag = Compound({
            "id": String("dushiyineng:city_billboard"),
            "ad": Int(ad),
        })
        self.set(x, y, z, "dushiyineng:city_billboard",
                 {"facing": facing}, tag)


def is_core(x, z):
    return 7 <= x <= 9 and 7 <= z <= 9


def is_stair(x, z):
    return 3 <= x <= 5 and 3 <= z <= 7


def reserved_floor(x, z):
    return is_core(x, z) or is_stair(x, z)


def stairs(c: Canvas, y: int):
    """Build one straight flight from the floor at y to the next level."""
    if y < 4:
        return
    stair_props = {"facing": "north", "half": "bottom", "shape": "straight", "waterlogged": "false"}
    c.air(4, y, 4)
    c.set(4, y - 3, 6, "minecraft:polished_andesite_stairs", stair_props)
    c.set(4, y - 2, 5, "minecraft:polished_andesite_stairs", stair_props)
    c.set(4, y - 1, 4, "minecraft:polished_andesite_stairs", stair_props)
    # 楼梯井侧墙与顶部照明
    for yy in range(y - 3, y):
        c.set(3, yy, 5, c.style["wall"])
        c.set(5, yy, 5, c.style["wall"])
    c.set(4, y + 1, 4, AIR)


def floor_slab(c: Canvas, y: int, x0: int, z0: int, x1: int, z1: int, skip=None):
    skip = set(skip or set())
    skip.add((4, 4))
    mats = c.style["floor"]
    c.fill(x0, y, z0, x1, y, z1, mats, skip=skip)
    # 天花板灯：嵌在楼板上，给下一层提供照明，也形成亮窗节奏。
    for x in range(x0 + 3, x1, 6):
        for z in range(z0 + 3, z1, 6):
            if (x, z) not in skip and not reserved_floor(x, z):
                c.set(x, y, z, "minecraft:sea_lantern")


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
    c.set(x, y, z, "minecraft:smooth_quartz_block")
    if width > 1:
        c.set(x + 1, y, z, "minecraft:smooth_quartz_block")
    c.set(x, y + 1, z, "minecraft:black_concrete")
    c.set(x + 1, y + 1, z, "minecraft:black_concrete")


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


def office_floor(c: Canvas, y: int, x0: int, z0: int, x1: int, z1: int, level: int):
    st = c.style
    # 环形走廊，核心筒和楼梯间周围留空。
    c.fill(x0 + 1, y + 1, z0 + 7, x1 - 1, y + 1, z1 - 7, st["carpet"])
    c.partition(y, x0 + 1, z0 + 7, x1 - 1, z0 + 7)
    c.partition(y, x0 + 1, z1 - 7, x1 - 1, z1 - 7)
    # 北侧会议室 / 茶水间
    if level % 2 == 0:
        c.partition(y, x0 + 11, z0 + 1, x0 + 11, z0 + 6)
        c.partition(y, x0 + 11, z0 + 6, x1 - 1, z0 + 6)
        c.set(x0 + 15, y + 1, z0 + 3, "minecraft:smooth_quartz_block")
        c.set(x0 + 16, y + 1, z0 + 3, "minecraft:smooth_quartz_block")
        for x in range(x0 + 14, x0 + 18):
            chair(c, x, y + 1, z0 + 2, "south")
            chair(c, x, y + 1, z0 + 4, "north")
        c.sign(x0 + 12, y + 1, z0 + 2, ["会议室", "MEETING"], 8)
    # 办公工位，避开核心筒。
    for x in range(x0 + 11, x1 - 2, 4):
        for z in (z0 + 11, z0 + 16, z1 - 6):
            if reserved_floor(x, z):
                continue
            desk(c, x, y + 1, z)
            chair(c, x, y + 1, z - 1, "south")
    # 茶水间
    c.set(x0 + 2, y + 1, z0 + 2, "minecraft:barrel")
    c.set(x0 + 3, y + 1, z0 + 2, "minecraft:barrel")
    c.set(x0 + 4, y + 1, z0 + 2, "minecraft:water_cauldron")
    c.sign(x0 + 2, y + 1, z0 + 4, ["茶水间", "PANTRY"], 8)
    # 卫生间与绿植
    c.set(x0 + 2, y + 1, z1 - 5, "minecraft:cauldron")
    c.set(x0 + 3, y + 1, z1 - 5, "minecraft:cauldron")
    plant(c, x0 + 2, y + 1, z1 - 7)
    c.sign(x0 + 2, y + 1, z1 - 6, ["卫生间", "WC"], 8)


def hotel_floor(c: Canvas, y: int, x0: int, z0: int, x1: int, z1: int, level: int):
    st = c.style
    c.fill(x0 + 1, y + 1, z0 + 10, x1 - 1, y + 1, z1 - 10, st["carpet"])
    # 客房沿两侧排列，中央走廊。
    c.partition(y, x0 + 1, z0 + 9, x1 - 1, z0 + 9)
    c.partition(y, x0 + 1, z1 - 9, x1 - 1, z1 - 9)
    for x in range(x0 + 2, x1 - 1, 5):
        c.partition(y, x, z0 + 1, x, z0 + 8)
        bed(c, x + 1, y + 1, z0 + 5)
        c.set(x + 1, y + 1, z0 + 3, "minecraft:smooth_quartz_slab",
              {"type": "bottom", "waterlogged": "false"})
        c.set(x + 2, y + 1, z0 + 3, "minecraft:black_concrete")
        plant(c, x + 3, y + 1, z0 + 2)
    for x in range(x0 + 2, x1 - 1, 5):
        c.partition(y, x, z1 - 8, x, z1 - 1)
        bed(c, x + 1, y + 1, z1 - 5, "north")
        c.set(x + 1, y + 1, z1 - 3, "minecraft:smooth_quartz_slab",
              {"type": "bottom", "waterlogged": "false"})
    c.sign(x0 + 2, y + 1, z0 + 10, ["客房区", f"FLOOR {level}"], 8)


def apartment_floor(c: Canvas, y: int, x0: int, z0: int, x1: int, z1: int, level: int):
    st = c.style
    c.fill(x0 + 1, y + 1, z0 + 10, x1 - 1, y + 1, z1 - 10, st["carpet"])
    c.partition(y, x0 + 1, z0 + 9, x1 - 1, z0 + 9)
    c.partition(y, x0 + 1, z1 - 9, x1 - 1, z1 - 9)
    for x in range(x0 + 1, x1 - 2, 6):
        c.partition(y, x, z0 + 1, x, z0 + 8)
        bed(c, x + 1, y + 1, z0 + 5)
        c.set(x + 1, y + 1, z0 + 2, "minecraft:barrel")
        c.set(x + 2, y + 1, z0 + 2, "minecraft:smoker")
        plant(c, x + 4, y + 1, z0 + 2)
    for x in range(x0 + 1, x1 - 2, 6):
        c.partition(y, x, z1 - 8, x, z1 - 1)
        bed(c, x + 1, y + 1, z1 - 5, "north")
        c.set(x + 2, y + 1, z1 - 3, "minecraft:white_wool")
    c.sign(x0 + 1, y + 1, z0 + 10, ["住宅层", f"FLOOR {level}"], 8)


def hospital_floor(c: Canvas, y: int, x0: int, z0: int, x1: int, z1: int, level: int):
    st = c.style
    c.fill(x0 + 1, y + 1, z0 + 10, x1 - 1, y + 1, z1 - 10, st["carpet"])
    c.partition(y, x0 + 1, z0 + 9, x1 - 1, z0 + 9)
    c.partition(y, x0 + 1, z1 - 9, x1 - 1, z1 - 9)
    for x in range(x0 + 2, x1 - 2, 5):
        c.partition(y, x, z0 + 1, x, z0 + 8)
        bed(c, x + 1, y + 1, z0 + 5)
        c.set(x + 2, y + 1, z0 + 2, "minecraft:cauldron")
        c.set(x + 3, y + 1, z0 + 2, "minecraft:white_concrete")
        c.sign(x + 1, y + 1, z0 + 2, ["病房", f"WARD {level}"], 8)
    for x in range(x0 + 2, x1 - 2, 5):
        c.partition(y, x, z1 - 8, x, z1 - 1)
        bed(c, x + 1, y + 1, z1 - 5, "north")
        c.set(x + 2, y + 1, z1 - 3, "minecraft:cauldron")


def civic_floor(c: Canvas, y: int, x0: int, z0: int, x1: int, z1: int, level: int):
    st = c.style
    c.fill(x0 + 1, y + 1, z0 + 10, x1 - 1, y + 1, z1 - 10, st["carpet"])
    c.partition(y, x0 + 1, z0 + 9, x1 - 1, z0 + 9)
    c.partition(y, x0 + 1, z1 - 9, x1 - 1, z1 - 9)
    for x in range(x0 + 2, x1 - 2, 5):
        c.partition(y, x, z0 + 1, x, z0 + 8)
        c.set(x + 1, y + 1, z0 + 4, "minecraft:bookshelf")
        c.set(x + 2, y + 1, z0 + 4, "minecraft:bookshelf")
        c.set(x + 2, y + 1, z0 + 2, "minecraft:smooth_quartz_slab",
              {"type": "bottom", "waterlogged": "false"})
    for x in range(x0 + 2, x1 - 2, 5):
        c.partition(y, x, z1 - 8, x, z1 - 1)
        c.set(x + 1, y + 1, z1 - 4, "minecraft:bookshelf")
        c.set(x + 2, y + 1, z1 - 4, "minecraft:bookshelf")
        c.sign(x + 1, y + 1, z1 - 6, ["办公室", "OFFICE"], 8)


def lobby(c: Canvas, y: int, x0: int, z0: int, x1: int, z1: int, style: str):
    st = c.style
    # 先铺地毯，再放家具/导视，避免填充覆盖告示牌和绿植。
    c.fill(x0 + 1, y + 1, z0 + 1, x1 - 1, y + 1, z0 + 7, st["carpet"])
    c.set(x0 + 5, y + 1, z0 + 3, "minecraft:smooth_quartz_slab",
          {"type": "bottom", "waterlogged": "false"})
    c.set(x0 + 6, y + 1, z0 + 3, "minecraft:smooth_quartz_slab",
          {"type": "bottom", "waterlogged": "false"})
    c.set(x0 + 7, y + 1, z0 + 3, "minecraft:black_concrete")
    c.sign(x0 + 5, y + 1, z0 + 2, ["接待", "RECEPTION"], 8)
    c.sign(x0 + 14, y + 1, z0 + 3, ["电梯厅", "ELEVATOR"], 8)
    c.set(x0 + 2, y + 1, z0 + 5, "minecraft:barrel")
    plant(c, x0 + 2, y + 1, z0 + 7)
    plant(c, x1 - 2, y + 1, z0 + 7)


def roof(c: Canvas, y: int, x0: int, z0: int, x1: int, z1: int, style: str, skip=None):
    st = c.style
    c.fill(x0, y, z0, x1, y, z1, st["roof"], skip=skip)
    for x in range(x0, x1 + 1):
        for z in (z0, z1):
            c.set(x, y + 1, z, st["mullion"])
            c.set(x, y + 2, z, st["mullion"])
    for z in range(z0 + 1, z1):
        for x in (x0, x1):
            c.set(x, y + 1, z, st["mullion"])
            c.set(x, y + 2, z, st["mullion"])
    # 屋顶设备与天线
    if x1 - x0 >= 12:
        c.fill(x0 + 3, y + 1, z0 + 3, x0 + 7, y + 2, z0 + 7, "minecraft:iron_block")
        c.set(x0 + 5, y + 3, z0 + 5, "minecraft:lightning_rod")
    # 顶部灯带
    for x in range(x0 + 2, x1 - 1, 5):
        c.set(x, y + 1, z0 + 1, "minecraft:sea_lantern")


def compact_lobby(c: Canvas, y: int):
    """32×32 地块的首层大堂：入口、接待、电梯厅和绿植。"""
    c.fill(1, y + 1, 1, 30, y + 1, 7, c.style["carpet"])
    c.set(6, y + 1, 3, "minecraft:smooth_quartz_slab",
          {"type": "bottom", "waterlogged": "false"})
    c.set(7, y + 1, 3, "minecraft:smooth_quartz_slab",
          {"type": "bottom", "waterlogged": "false"})
    c.set(8, y + 1, 3, "minecraft:black_concrete")
    c.sign(6, y + 1, 2, ["接待", "RECEPTION"], 8)
    c.sign(24, y + 1, 3, ["电梯厅", "ELEVATOR"], 8)
    c.set(1, y + 1, 5, "minecraft:barrel")
    plant(c, 1, y + 1, 6)
    plant(c, 30, y + 1, 6)


def compact_floor(c: Canvas, y: int, x0: int, z0: int, x1: int, z1: int, style: str, level: int):
    """16×16 标准层：中间走廊 + 南北房间 + 核心筒/楼梯。"""
    carpet = c.style["carpet"]
    c.fill(x0 + 1, y + 1, z0 + 6, x1 - 1, y + 1, z0 + 9, carpet)
    c.partition(y, x0 + 1, z0 + 6, x1 - 1, z0 + 6)
    c.partition(y, x0 + 1, z0 + 9, x1 - 1, z0 + 9)
    if style == "office":
        # 北侧会议室 + 茶水，南侧开放办公。
        c.partition(y, x0 + 9, z0 + 1, x0 + 9, z0 + 5)
        c.partition(y, x0 + 9, z0 + 5, x1 - 1, z0 + 5)
        c.set(x0 + 11, y + 1, z0 + 3, "minecraft:smooth_quartz_block")
        c.set(x0 + 12, y + 1, z0 + 3, "minecraft:smooth_quartz_block")
        for x in range(x0 + 10, x0 + 14):
            chair(c, x, y + 1, z0 + 2, "south")
            chair(c, x, y + 1, z0 + 4, "north")
        c.sign(x0 + 10, y + 1, z0 + 2, ["会议室", "MEETING"], 8)
        c.set(x0 + 2, y + 1, z0 + 2, "minecraft:barrel")
        c.set(x0 + 3, y + 1, z0 + 2, "minecraft:water_cauldron")
        c.sign(x0 + 2, y + 1, z0 + 4, ["茶水间", "PANTRY"], 8)
        for x in range(x0 + 2, x1 - 1, 4):
            if x in (4, 8, 12) or reserved_floor(x, 11):
                continue
            desk(c, x, y + 1, 11, width=2)
            chair(c, x, y + 1, 10, "south")
        c.set(x0 + 2, y + 1, z0 + 12, "minecraft:cauldron")
        plant(c, x0 + 1, y + 1, z0 + 10)
    elif style == "hotel":
        for x in range(x0 + 2, x1 - 1, 4):
            c.partition(y, x, z0 + 1, x, z0 + 5)
            bed(c, x + 1, y + 1, z0 + 3)
            c.set(x + 2, y + 1, z0 + 1, "minecraft:smooth_quartz_slab",
                  {"type": "bottom", "waterlogged": "false"})
        for x in range(x0 + 2, x1 - 1, 4):
            c.partition(y, x, z0 + 10, x, z0 + 14)
            bed(c, x + 1, y + 1, z0 + 12, "north")
            plant(c, x + 2, y + 1, z0 + 14)
        c.sign(x0 + 1, y + 1, z0 + 7, ["客房区", f"F{level}"], 8)
    elif style == "apartment":
        for x in range(x0 + 1, x1 - 2, 4):
            c.partition(y, x, z0 + 1, x, z0 + 5)
            bed(c, x + 1, y + 1, z0 + 3)
            c.set(x + 1, y + 1, z0 + 1, "minecraft:smoker")
            c.set(x + 2, y + 1, z0 + 1, "minecraft:barrel")
        for x in range(x0 + 1, x1 - 2, 4):
            c.partition(y, x, z0 + 10, x, z0 + 14)
            bed(c, x + 1, y + 1, z0 + 12, "north")
            plant(c, x + 2, y + 1, z0 + 14)
        c.sign(x0 + 1, y + 1, z0 + 7, ["住宅层", f"F{level}"], 8)
    elif style == "hospital":
        for x in range(x0 + 2, x1 - 1, 4):
            c.partition(y, x, z0 + 1, x, z0 + 5)
            bed(c, x + 1, y + 1, z0 + 3)
            c.set(x + 2, y + 1, z0 + 1, "minecraft:cauldron")
        for x in range(x0 + 2, x1 - 1, 4):
            c.partition(y, x, z0 + 10, x, z0 + 14)
            bed(c, x + 1, y + 1, z0 + 12, "north")
            c.set(x + 2, y + 1, z0 + 14, "minecraft:cauldron")
        c.sign(x0 + 1, y + 1, z0 + 7, ["病房", f"F{level}"], 8)
    else:
        for x in range(x0 + 2, x1 - 1, 5):
            c.partition(y, x, z0 + 1, x, z0 + 5)
            c.set(x + 1, y + 1, z0 + 3, "minecraft:bookshelf")
            c.set(x + 2, y + 1, z0 + 3, "minecraft:bookshelf")
        for x in range(x0 + 2, x1 - 1, 5):
            c.partition(y, x, z0 + 10, x, z0 + 14)
            c.set(x + 1, y + 1, z0 + 12, "minecraft:bookshelf")
            c.set(x + 2, y + 1, z0 + 12, "minecraft:bookshelf")
        c.sign(x0 + 1, y + 1, z0 + 7, ["办公室", f"F{level}"], 8)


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
}


def style_variant(base: str, **overrides):
    style = dict(STYLES[base])
    style.update(overrides)
    return style


def add_standard(name, style, floors, podium=0, tower_margin=0, ground_lobby=True, ground_fn=None, seed=0):
    w = d = 32
    height = floors * 4 + 3
    c = Canvas(w, d, height, style)
    c.seed = seed
    full = (0, 0, w - 1, d - 1)
    tower = (tower_margin, tower_margin, w - 1 - tower_margin, d - 1 - tower_margin)
    for level in range(floors):
        y = level * 4
        rect = full if level < podium else tower
        x0, z0, x1, z1 = rect
        floor_slab(c, y, x0, z0, x1, z1)
        facade(c, y, x0, z0, x1, z1, ground=(level == 0), level=level)
        stairs(c, y)
        if level == 0 and ground_lobby:
            compact_lobby(c, y)
            label = BUILDING_LABELS.get(name, name)
            c.sign(16, y + 1, z0 + 2, [label, "DUSHIYINENG"], 8)
            if ground_fn:
                ground_fn(c, y, x0, z0, x1, z1)
        elif level > 0:
            compact_floor(c, y, x0, z0, x1, z1, style, level)
    # 裙楼屋顶环
    if podium and tower_margin:
        ring_skip = {(x, z) for x in range(tower[0], tower[2] + 1)
                     for z in range(tower[1], tower[3] + 1)}
        c.slab(podium * 4, 0, 0, w - 1, d - 1, c.style["roof"], skip=ring_skip)
        # 裙楼屋顶绿化与设备
        for x in (2, w - 3):
            for z in (2, d - 3):
                plant(c, x, podium * 4 + 1, z)
    roof(c, floors * 4, tower[0], tower[1], tower[2], tower[3], style)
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
                 ground_fn=lambda c, y, x0, z0, x1, z1: emergency_canopy(c, y, x0, z0, x1, z1))
    add_standard("clinic", "hospital", floors=6,
                 ground_fn=lambda c, y, x0, z0, x1, z1: emergency_canopy(c, y, x0, z0, x1, z1))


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
    add_standard("police_station", style_variant("civic", wall="minecraft:light_gray_concrete",
                 mullion="minecraft:polished_blackstone", accent="minecraft:blue_concrete"),
                 floors=5, seed=2)
    add_standard("fire_station", style_variant("civic", wall="minecraft:red_concrete",
                 spandrel="minecraft:light_gray_concrete", accent="minecraft:white_concrete"),
                 floors=4, seed=3)
    add_standard("bank", style_variant("civic", wall="minecraft:white_concrete",
                 accent="minecraft:gold_block", glass="minecraft:glass"), floors=6, seed=4)
    add_standard("library", style_variant("civic", wall="minecraft:oak_planks",
                 mullion="minecraft:birch_planks", accent="minecraft:bookshelf",
                 floor="minecraft:birch_planks", interior="minecraft:bookshelf"),
                 floors=5, seed=5)
    add_standard("academy", style_variant("civic", wall="minecraft:stone_bricks",
                 mullion="minecraft:stone_bricks", accent="minecraft:black_concrete"),
                 floors=6, seed=6)
    add_standard("training_hall", style_variant("civic", wall="minecraft:smooth_stone",
                 accent="minecraft:orange_concrete"), floors=5, seed=7)
    add_standard("dormitory", "apartment", floors=6, seed=8)
    add_standard("cafeteria", style_variant("mall", wall="minecraft:oak_planks",
                 mullion="minecraft:bricks", floor="minecraft:oak_planks",
                 accent="minecraft:orange_concrete"), floors=3, seed=9)
    add_standard("community_center", style_variant("civic", wall="minecraft:light_gray_concrete",
                 accent="minecraft:green_concrete"), floors=3, seed=10)


def build_retail():
    add_standard("market", style_variant("mall", wall="minecraft:deepslate_tiles",
                 mullion="minecraft:polished_blackstone", floor="minecraft:polished_andesite"),
                 floors=4, seed=11)
    add_standard("convenience", style_variant("mall", wall="minecraft:white_concrete",
                 accent="minecraft:green_concrete"), floors=2, seed=12)
    add_standard("shop", style_variant("mall", wall="minecraft:bricks",
                 mullion="minecraft:bricks", accent="minecraft:red_concrete"), floors=3, seed=13)


def build_industrial():
    add_standard("power_station", style_variant("transit", accent="minecraft:yellow_concrete"),
                 floors=3, seed=14)
    add_standard("water_tower", style_variant("transit", wall="minecraft:light_gray_concrete",
                 floor="minecraft:smooth_stone"), floors=5, seed=15)
    add_standard("warehouse", style_variant("transit", wall="minecraft:gray_concrete",
                 mullion="minecraft:polished_deepslate"), floors=4, seed=16)




def build_infill():
    """现代都市的低层/中层街区建筑，用于避免全城只有高层塔楼。"""
    add_standard("rowhouse", style_variant("apartment", wall="minecraft:white_concrete",
                 mullion="minecraft:oak_planks", accent="minecraft:orange_concrete"),
                 floors=4, seed=21)
    add_standard("rowhouse_b", style_variant("apartment", wall="minecraft:light_gray_concrete",
                 mullion="minecraft:birch_planks", accent="minecraft:cyan_concrete"),
                 floors=4, seed=22)
    add_standard("corner_shop", style_variant("mall", wall="minecraft:bricks",
                 mullion="minecraft:bricks", accent="minecraft:red_concrete"),
                 floors=2, seed=23)
    add_standard("low_office", style_variant("office", wall="minecraft:white_concrete",
                 mullion="minecraft:polished_diorite", accent="minecraft:cyan_concrete"),
                 floors=4, seed=24)
    add_standard("workshop", style_variant("transit", wall="minecraft:gray_concrete",
                 mullion="minecraft:polished_deepslate", accent="minecraft:orange_concrete"),
                 floors=3, seed=25)
    add_standard("parking_garage", style_variant("transit", wall="minecraft:light_gray_concrete",
                 mullion="minecraft:gray_concrete", accent="minecraft:yellow_concrete"),
                 floors=2, seed=26)
    add_standard("residential_block", "apartment", floors=6, seed=27)
    add_standard("civic_hall", style_variant("civic", wall="minecraft:light_gray_concrete",
                 accent="minecraft:green_concrete"), floors=3, seed=28)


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
                    c.set(x, y + 1, z, "minecraft:glass")
                    c.set(x, y + 2, z, "minecraft:glass")
            for z in range(21, 36):
                for x in (20, 36):
                    c.set(x, y + 1, z, "minecraft:glass")
                    c.set(x, y + 2, z, "minecraft:glass")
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
    c.fill(20, 16, 20, 36, 16, 36, "minecraft:glass")
    for x in range(20, 37, 4):
        c.fill(x, 16, 20, x, 16, 36, "minecraft:light_gray_concrete")
    for z in range(20, 37, 4):
        c.fill(20, 16, z, 36, 16, z, "minecraft:light_gray_concrete")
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
    c.set(8, 1, 5, "minecraft:black_concrete")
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
        c.set(22, 4, z, "minecraft:light_gray_concrete")
        c.set(23, 4, z, "minecraft:light_gray_concrete")
        c.set(22, 1, z, "minecraft:iron_bars")
    c.set(22, 1, 3, "minecraft:light_gray_concrete")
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
    c.fill(0, 22, 0, 24, 22, 24, "minecraft:smooth_stone")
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
        c.set(x, 20, 8, "minecraft:black_concrete")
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
    # 传送门框：门框在室内后墙，方块只出现在门框内部。
    for y in range(1, 5):
        c.set(13, y, 4, "minecraft:polished_blackstone")
        c.set(17, y, 4, "minecraft:polished_blackstone")
    for x in range(13, 18):
        c.set(x, 4, 4, "minecraft:polished_blackstone")
    for x in range(14, 17):
        for y in range(1, 4):
            c.set(x, y, 4, "dushiyineng:city_portal")
    c.sign(12, 1, 1, ["第七区", "空间枢纽"], 8)
    c.sign(12, 1, 5, ["传送门", "GATEWAY"], 8)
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
    """LostCities 式楼层模块：lobby + 标准层 + 屋顶，运行时按层数堆叠。"""
    def part_floor(name, style, variant):
        c = Canvas(32, 32, 4, style)
        c.fill(0, 0, 0, 31, 0, 31, c.style["floor"])
        c.facade(0, 0, 0, 31, 31, ground=False, level=variant)
        compact_floor(c, 0, 0, 0, 31, 31, style, variant + 1)
        c.export(os.path.join(OUT, name + ".nbt"))

    def part_lobby(name, style):
        c = Canvas(32, 32, 4, style)
        c.fill(0, 0, 0, 31, 0, 31, c.style["floor"])
        c.facade(0, 0, 0, 31, 31, ground=True, level=0)
        compact_lobby(c, 0)
        c.sign(16, 1, 2, ["第七区", "DISTRICT 7"], 8)
        c.export(os.path.join(OUT, name + ".nbt"))

    def part_roof(name, style):
        c = Canvas(32, 32, 4, style)
        roof(c, 0, 0, 0, 31, 31, style)
        c.export(os.path.join(OUT, name + ".nbt"))

    part_lobby("part_lobby_a", "office")
    part_lobby("part_lobby_b", "apartment")

    # 临街商铺首层：货架、收银台、橱窗。
    c = Canvas(32, 32, 4, "mall")
    c.fill(0, 0, 0, 31, 0, 31, c.style["floor"])
    c.facade(0, 0, 0, 31, 31, ground=True, level=0)
    compact_lobby(c, 0)
    for x in range(6, 27, 4):
        c.set(x, 1, 5, "minecraft:barrel")
        c.set(x + 1, 1, 5, "minecraft:chest")
    c.set(16, 1, 8, "minecraft:smooth_quartz_slab",
          {"type": "bottom", "waterlogged": "false"})
    c.set(17, 1, 8, "minecraft:black_concrete")
    c.sign(14, 1, 4, ["临街商铺", "RETAIL"], 8)
    c.export(os.path.join(OUT, "part_lobby_shop.nbt"))
    part_floor("part_office_floor_a", "office", 0)
    part_floor("part_office_floor_b", "office", 1)
    part_floor("part_apartment_floor_a", "apartment", 0)
    part_floor("part_apartment_floor_b", "apartment", 1)
    part_floor("part_hotel_floor_a", "hotel", 0)
    part_floor("part_hotel_floor_b", "hotel", 1)
    part_floor("part_retail_floor", "mall", 0)
    part_floor("part_civic_floor", "civic", 0)
    part_roof("part_roof_a", "office")
    part_roof("part_roof_b", "apartment")
    part_roof("part_roof_c", "mall")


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
                c.set(x, y, z, "minecraft:yellow_concrete" if y == 2 else "minecraft:gray_concrete")
    for z in range(2, 30):
        for x in (1, 30):
            for y in range(1, 4):
                c.set(x, y, z, "minecraft:yellow_concrete" if y == 2 else "minecraft:gray_concrete")
    # 基础坑与钢筋
    c.fill(5, 2, 5, 18, 2, 18, "minecraft:smooth_stone")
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
    c.fill(23, 2, 6, 28, 3, 11, "minecraft:white_concrete")
    c.fill(24, 4, 7, 27, 4, 10, "minecraft:light_gray_concrete")
    c.sign(24, 1, 12, ["施工重地", "CONSTRUCTION"], 8)
    c.set(5, 1, 26, "minecraft:barrel")
    c.set(6, 1, 26, "minecraft:barrel")
    c.export(os.path.join(OUT, "construction_site.nbt"))


if __name__ == "__main__":
    build_construction()
