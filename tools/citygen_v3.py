# -*- coding: utf-8 -*-
"""湾岸都心 v3 / P4 新建筑模板。

只生成新增模板，不改动既有 v2 的 100 个 NBT（避免随机广告牌 hash 变化）：
  - 天际线副塔：aurora_tower（136）/ helios_tower（124）/ terra_tower（116）
  - 小尺度街坊：garden_court / studio_walkup / townhouse_c / small_workshop / pocket_cafe
  - 港区：harbor_terminal（64×40×26）/ gantry_crane（24×24×46）

运行：  python tools/citygen_v3.py
生成后跑 `python tools/city_blueprint_v3.py` 重新生成蓝图。
"""
from __future__ import annotations

import math
import os

from citygen import (
    AIR, Canvas, OUT, bed, chair, facade, floor_slab, roof, stairs, style_variant,
    _coffee_table, _desk_station, _glass_shell, _lamp, _plant, _ring, _sign, _sofa,
    _stairwell_shell,
)

V3_LABELS = {
    "aurora_tower": "晨星塔",
    "helios_tower": "曜日塔",
    "terra_tower": "叠翠塔",
    "townhouse_c": "梧桐联排",
    "brick_walkup": "红砖公寓",
    "alley_house": "里巷小楼",
    "corner_office": "街角写字楼",
    "bookstore": "街角书店",
    "flower_kiosk": "花漾小铺",
    "corner_bakery": "转角烘焙",
    "studio_walkup": "创客公寓",
    "garden_court": "栖绿公寓",
    "small_workshop": "社区工坊",
    "pocket_cafe": "街角咖啡",
    "harbor_terminal": "潮汐湾客运码头",
    "gantry_crane": "港区岸桥",
}

# ---------------------------------------------------------------------------
# 小尺度街坊（24×24 / 16×16）：补密、补生活感
# ---------------------------------------------------------------------------


def _compact_lobby(c: Canvas, y: int, w: int, d: int, kind: str, label: str, seed: int):
    b = y + 1
    cx = w // 2
    _stairwell_shell(c, y)
    if kind == "retail":
        for z in range(4, min(d - 3, 18)):
            c.set(w - 4, b, z, "minecraft:smooth_quartz")
            c.set(w - 3, b, z, "minecraft:smooth_quartz")
            c.set(w - 4, y + 2, z, "minecraft:polished_blackstone")
        for z in range(2, min(9, d - 4)):
            c.set(2, b, z, "minecraft:bookshelf")
            c.set(2, y + 2, z, "minecraft:bookshelf")
        _sign(c, y, w - 7, 2, ["吧台", "COUNTER"])
        if w >= 24:
            for tx, tz in ((8, 6), (15, 7)):
                c.set(tx, b, tz, "minecraft:dark_oak_slab",
                      {"type": "top", "waterlogged": "false"})
                c.set(tx + 1, b, tz, "minecraft:dark_oak_slab",
                      {"type": "top", "waterlogged": "false"})
                chair(c, tx, b, tz + 1, "north")
                chair(c, tx + 1, b, tz - 1, "south")
        else:
            c.set(10, b, 7, "minecraft:dark_oak_slab",
                  {"type": "top", "waterlogged": "false"})
            c.set(11, b, 7, "minecraft:dark_oak_slab",
                  {"type": "top", "waterlogged": "false"})
        _plant(c, y, w - 2, d - 3)
        _lamp(c, y, w - 3, 6)
    elif kind == "apartment":
        for z in range(2, min(9, d - 4)):
            c.set(w - 2, b, z, "minecraft:barrel")
        _sign(c, y, w - 4, 2, ["信箱", "MAIL"])
        if w >= 24:
            _sofa(c, y, 3, min(d - 6, 18), width=3, facing="north")
            _coffee_table(c, y, 4, min(d - 4, 20), width=2)
        _plant(c, y, 2, 2)
        _plant(c, y, w - 2, d - 3)
        _lamp(c, y, w - 3, 4)
        _sign(c, y, w - 8, 3, ["公寓大堂", "LOBBY"])
    elif kind == "industrial":
        for z in range(3, min(10, d - 4)):
            c.set(2, b, z, "minecraft:barrel")
            c.set(3, b, z, "minecraft:iron_block")
        c.set(w - 4, b, 4, "minecraft:smithing_table")
        c.set(w - 3, b, 4, "minecraft:chest")
        c.set(w - 4, b, 6, "minecraft:barrel")
        c.set(w - 3, b, 6, "minecraft:iron_block")
        _sign(c, y, w - 8, 2, ["装卸区", "LOADING"])
        _lamp(c, y, w - 4, d - 4)
    else:  # office / studio
        for x in range(w - 9, w - 5):
            c.set(x, b, 4, "minecraft:smooth_quartz")
            c.set(x, y + 2, 4, "minecraft:polished_blackstone")
        chair(c, w - 7, b, 5, "north")
        if w >= 24:
            _sofa(c, y, 3, min(d - 6, 18), width=3, facing="north")
            _coffee_table(c, y, 4, min(d - 4, 20), width=2)
        _sign(c, y, w - 10, 2, ["前台", "RECEPTION"])
        _plant(c, y, 2, 2)
        _plant(c, y, w - 2, d - 3)
        _lamp(c, y, w - 4, 8)
    # 入口地垫
    for x in range(max(0, cx - 2), min(w, cx + 3)):
        c.set(x, b, 1, "minecraft:light_gray_carpet")


def _compact_floor(c: Canvas, y: int, w: int, d: int, kind: str, level: int, seed: int):
    b = y + 1
    _stairwell_shell(c, y)
    if kind == "apartment":
        if w >= 24:
            # 东侧卧室：一段带门洞的隔墙
            for yy in range(y + 1, y + 4):
                for z in range(1, 11):
                    if z not in (5, 6):
                        c.set(w - 9, yy, z, c.style["wall"])
            bed(c, w - 6, b, 3, "south")
            c.set(w - 5, b, 3, "minecraft:oak_planks")
            c.set(w - 5, b, 4, "minecraft:oak_planks")  # 床头柜
            c.set(w - 5, y + 2, 3, "minecraft:sea_lantern")
            # 南侧第二张床与起居角
            bed(c, w - 6, b, d - 5, "north")
            c.set(w - 5, b, d - 5, "minecraft:oak_planks")
            _sofa(c, y, 3, d - 6, width=3, facing="north")
            _coffee_table(c, y, 4, d - 4, width=2)
            _desk_station(c, y, 8, 5, "south")
            _plant(c, y, w - 2, d - 3)
            _lamp(c, y, 8, d - 4)
        else:
            bed(c, w - 6, b, 4, "south")
            c.set(w - 5, b, 4, "minecraft:oak_planks")
            _plant(c, y, 2, d - 3)
            _lamp(c, y, w - 3, 6)
    elif kind == "office":
        for z in (5, 17):
            for x in range(8, w - 3, 4):
                _desk_station(c, y, x, z, "south")
        _plant(c, y, 2, d - 3)
        _plant(c, y, w - 2, d - 3)
        _lamp(c, y, w - 3, 8)
    elif kind == "retail":
        for z in range(3, min(d - 3, 12)):
            c.set(w - 3, b, z, "minecraft:bookshelf")
            c.set(w - 3, y + 2, z, "minecraft:bookshelf")
            c.set(2, b, z, "minecraft:barrel")
        for tx in (7, 13):
            c.set(tx, b, 14, "minecraft:dark_oak_slab",
                  {"type": "top", "waterlogged": "false"})
        _plant(c, y, w - 3, d - 3)
        _lamp(c, y, w - 4, 12)
    else:  # industrial
        for x in range(8, w - 4, 4):
            for z in (4, 8, 16):
                c.set(x, b, z, "minecraft:barrel")
                c.set(x, y + 2, z, "minecraft:iron_block")
        c.set(w - 4, b, 12, "minecraft:smithing_table")
        _lamp(c, y, w - 4, d - 4)


def add_compact(name: str, style, floors: int, kind: str, w: int = 24, d: int = 24, seed: int = 0):
    height = floors * 4 + 5
    c = Canvas(w, d, height, style)
    c.seed = seed
    label = V3_LABELS.get(name, name)
    for level in range(floors):
        y = level * 4
        floor_slab(c, y, 0, 0, w - 1, d - 1)
        facade(c, y, 0, 0, w - 1, d - 1, ground=(level == 0), level=level)
        if level == 0:
            _compact_lobby(c, y, w, d, kind, label, seed)
        else:
            _compact_floor(c, y, w, d, kind, level, seed)
        stairs(c, y)
    roof(c, floors * 4, 0, 0, w - 1, d - 1, kind)
    for x in range(2, w - 2, 5):
        c.building_neon(x, floors * 4 + 1, 0, seed + x)
    for y in range(1, 4):
        c.building_neon(2, y, 0, seed + 1)
        c.building_neon(w - 3, y, 0, seed + 2)
    c.sign(w // 2, 1, 2, [label, "DUSHIYINENG"], 8)
    # 零售/咖啡：门外加一道小遮雨棚
    if kind == "retail":
        for x in range(max(1, w // 2 - 4), min(w - 1, w // 2 + 5)):
            c.set(x, 3, 0, "minecraft:orange_concrete")
            c.set(x, 2, 0, "minecraft:orange_concrete")
    c.export(os.path.join(OUT, name + ".nbt"))


def build_p4_small():
    add_compact("townhouse_c",
                style_variant("apartment", wall="minecraft:smooth_quartz",
                              mullion="minecraft:dark_oak_planks",
                              accent="minecraft:orange_concrete"),
                4, "apartment", 24, 24, seed=301)
    add_compact("studio_walkup",
                style_variant("office", wall="minecraft:white_concrete",
                              glass="minecraft:light_blue_stained_glass",
                              mullion="minecraft:polished_blackstone",
                              accent="minecraft:purple_concrete"),
                5, "office", 24, 24, seed=302)
    add_compact("garden_court",
                style_variant("apartment", wall="minecraft:quartz_block",
                              mullion="minecraft:birch_planks",
                              accent="minecraft:lime_concrete"),
                6, "apartment", 24, 24, seed=303)
    add_compact("small_workshop",
                style_variant("transit", wall="minecraft:polished_deepslate",
                              mullion="minecraft:polished_blackstone",
                              glass="minecraft:light_blue_stained_glass",
                              accent="minecraft:orange_concrete"),
                3, "industrial", 24, 24, seed=304)
    add_compact("pocket_cafe",
                style_variant("mall", wall="minecraft:dark_oak_planks",
                              mullion="minecraft:polished_blackstone",
                              glass="minecraft:light_blue_stained_glass",
                              accent="minecraft:orange_concrete"),
                2, "retail", 16, 16, seed=305)
    add_compact("brick_walkup",
                style_variant("apartment", wall="minecraft:bricks",
                              mullion="minecraft:polished_blackstone",
                              accent="minecraft:orange_concrete"),
                4, "apartment", 24, 24, seed=306)
    add_compact("corner_office",
                style_variant("office", wall="minecraft:sandstone",
                              glass="minecraft:light_blue_stained_glass",
                              mullion="minecraft:polished_blackstone",
                              accent="minecraft:cyan_concrete"),
                6, "office", 24, 24, seed=307)
    add_compact("alley_house",
                style_variant("apartment", wall="minecraft:terracotta",
                              mullion="minecraft:dark_oak_planks",
                              accent="minecraft:orange_concrete"),
                3, "apartment", 24, 24, seed=308)
    add_compact("bookstore",
                style_variant("mall", wall="minecraft:bricks",
                              mullion="minecraft:dark_oak_planks",
                              accent="minecraft:yellow_concrete"),
                3, "retail", 24, 24, seed=309)
    add_compact("flower_kiosk",
                style_variant("mall", wall="minecraft:smooth_quartz",
                              mullion="minecraft:dark_oak_planks",
                              glass="minecraft:pink_stained_glass",
                              accent="minecraft:pink_concrete"),
                1, "retail", 16, 16, seed=310)
    add_compact("corner_bakery",
                style_variant("mall", wall="minecraft:light_gray_concrete",
                              mullion="minecraft:polished_blackstone",
                              accent="minecraft:orange_concrete"),
                2, "retail", 16, 16, seed=311)


# ---------------------------------------------------------------------------
# 天际线副塔：阶梯玻璃塔 + 空中花园带
# ---------------------------------------------------------------------------


def _leaf(c: Canvas, x: int, y: int, z: int, kind: str = "minecraft:oak_leaves"):
    c.set(x, y, z, kind, {"persistent": "true"})


def _hedge_ring(c: Canvas, x0: int, z0: int, x1: int, z1: int, y: int,
                kind: str = "minecraft:oak_leaves", step: int = 2):
    for x in range(x0, x1 + 1, step):
        _leaf(c, x, y, z0, kind)
        _leaf(c, x, y, z1, kind)
    for z in range(z0, z1 + 1, step):
        _leaf(c, x0, y, z, kind)
        _leaf(c, x1, y, z, kind)


def build_aurora_tower():
    """晨星塔：136 格，冷青玻璃 + 双层观景冠 + 空中花园挑台。"""
    W = "minecraft:smooth_quartz"
    G = "minecraft:light_blue_stained_glass"
    LG = "minecraft:cyan_stained_glass"
    M = "minecraft:polished_blackstone"
    SL = "minecraft:sea_lantern"
    CY = "minecraft:cyan_concrete"
    VI = "minecraft:purple_concrete"
    st = style_variant("office", wall=W, glass=G, mullion=M, accent=CY,
                       roof="minecraft:polished_andesite")
    c = Canvas(32, 32, 136, st)
    c.fill(0, 0, 0, 31, 0, 31, "minecraft:polished_andesite")
    c.fill(7, 0, 2, 24, 0, 3, "minecraft:smooth_quartz")
    _glass_shell(c, 4, 4, 27, 27, 1, 8, W, G, M, bay=4, band_every=4)
    _ring(c, 4, 4, 27, 27, 1, M)
    _ring(c, 4, 4, 27, 27, 8, M)
    for x in range(13, 19):
        for y in range(1, 5):
            c.set(x, y, 4, AIR)
    c.fill(11, 5, 1, 20, 5, 4, M)
    c.set(12, 5, 2, SL)
    c.set(19, 5, 2, SL)
    c.sign(15, 6, 4, ["晨星塔", "AURORA TOWER", "云湾 · CBD"], 8)
    # 主塔身 y9..68（22×22）
    _glass_shell(c, 5, 5, 26, 26, 9, 68, W, G, M, bay=4, band_every=8)
    _ring(c, 5, 5, 26, 26, 9, M)
    _ring(c, 5, 5, 26, 26, 68, M)
    for y in range(10, 68):
        c.set(15, y, 5, CY)
        c.set(16, y, 5, CY)
        c.set(15, y, 26, CY)
        c.set(16, y, 26, CY)
        c.set(5, y, 15, CY)
        c.set(5, y, 16, CY)
        c.set(26, y, 15, CY)
        c.set(26, y, 16, CY)
    for y in (19, 32, 45, 58):
        _ring(c, 5, 5, 26, 26, y, SL)
    # 空中花园挑台 y69
    c.fill(3, 69, 3, 28, 69, 28, "minecraft:polished_andesite")
    _hedge_ring(c, 4, 4, 27, 27, 70, "minecraft:oak_leaves", 2)
    for x, z in ((3, 3), (28, 3), (3, 28), (28, 28)):
        c.set(x, 70, z, SL)
    # 观景段 y70..102（16×16）
    _glass_shell(c, 8, 8, 23, 23, 70, 102, W, LG, M, bay=4, band_every=7)
    _ring(c, 8, 8, 23, 23, 70, M)
    _ring(c, 8, 8, 23, 23, 102, M)
    for y in range(71, 102):
        c.set(15, y, 8, VI)
        c.set(16, y, 8, VI)
        c.set(15, y, 23, VI)
        c.set(16, y, 23, VI)
        c.set(8, y, 15, VI)
        c.set(8, y, 16, VI)
        c.set(23, y, 15, VI)
        c.set(23, y, 16, VI)
    for y in (81, 91):
        _ring(c, 8, 8, 23, 23, y, SL)
    # 冠部：12×12 灯环 → 8×8 → 4×4 + 桅杆
    _glass_shell(c, 10, 10, 21, 21, 103, 112, W, G, M, bay=3, band_every=4)
    _ring(c, 10, 10, 21, 21, 103, CY)
    _ring(c, 10, 10, 21, 21, 112, CY)
    _ring(c, 10, 10, 21, 21, 111, SL)
    _glass_shell(c, 12, 12, 19, 19, 113, 119, W, LG, M, bay=3, band_every=3)
    _ring(c, 12, 12, 19, 19, 119, CY)
    _glass_shell(c, 14, 14, 17, 17, 120, 126, W, G, M, bay=2, band_every=2)
    _ring(c, 14, 14, 17, 17, 126, CY)
    c.fill(15, 127, 15, 16, 133, 16, M)
    c.set(15, 134, 15, SL)
    c.set(16, 134, 16, SL)
    c.set(15, 135, 15, "minecraft:redstone_lamp", {"lit": "true"})
    for x, z in ((4, 4), (27, 4), (4, 27), (27, 27)):
        c.set(x, 2, z, SL)
    c.export(os.path.join(OUT, "aurora_tower.nbt"))


def build_helios_tower():
    """曜日塔：124 格，暖金竖肋 + 阶梯冠 + 空中花园。"""
    W = "minecraft:quartz_block"
    G = "minecraft:light_blue_stained_glass"
    YG = "minecraft:yellow_stained_glass"
    M = "minecraft:polished_blackstone"
    SL = "minecraft:sea_lantern"
    GD = "minecraft:gold_block"
    OR = "minecraft:orange_concrete"
    st = style_variant("office", wall=W, glass=G, mullion=M, accent=GD,
                       roof="minecraft:polished_andesite")
    c = Canvas(32, 32, 124, st)
    c.fill(0, 0, 0, 31, 0, 31, "minecraft:polished_andesite")
    c.fill(7, 0, 2, 24, 0, 3, "minecraft:smooth_quartz")
    _glass_shell(c, 3, 3, 28, 28, 1, 9, W, YG, M, bay=5, band_every=5)
    _ring(c, 3, 3, 28, 28, 1, M)
    _ring(c, 3, 3, 28, 28, 9, M)
    for x in range(13, 19):
        for y in range(1, 5):
            c.set(x, y, 3, AIR)
    c.fill(11, 5, 0, 20, 5, 3, M)
    c.set(12, 5, 1, SL)
    c.set(19, 5, 1, SL)
    c.sign(15, 6, 3, ["曜日塔", "HELIOS TOWER", "湾岸金融"], 8)
    _glass_shell(c, 5, 5, 26, 26, 10, 72, W, G, M, bay=4, band_every=8)
    _ring(c, 5, 5, 26, 26, 10, GD)
    _ring(c, 5, 5, 26, 26, 72, GD)
    for y in range(11, 72):
        c.set(15, y, 5, GD)
        c.set(16, y, 5, GD)
        c.set(15, y, 26, GD)
        c.set(16, y, 26, GD)
        c.set(5, y, 15, GD)
        c.set(5, y, 16, GD)
        c.set(26, y, 15, GD)
        c.set(26, y, 16, GD)
    for y in (20, 34, 48, 62):
        _ring(c, 5, 5, 26, 26, y, SL)
    c.fill(3, 73, 3, 28, 73, 28, "minecraft:polished_andesite")
    _hedge_ring(c, 4, 4, 27, 27, 74, "minecraft:flowering_azalea_leaves", 2)
    _glass_shell(c, 8, 8, 23, 23, 74, 98, W, YG, M, bay=4, band_every=6)
    _ring(c, 8, 8, 23, 23, 74, GD)
    _ring(c, 8, 8, 23, 23, 98, GD)
    for y in range(75, 98):
        c.set(15, y, 8, OR)
        c.set(16, y, 8, OR)
        c.set(15, y, 23, OR)
        c.set(16, y, 23, OR)
        c.set(8, y, 15, OR)
        c.set(8, y, 16, OR)
        c.set(23, y, 15, OR)
        c.set(23, y, 16, OR)
    for y in (84, 94):
        _ring(c, 8, 8, 23, 23, y, SL)
    _glass_shell(c, 11, 11, 20, 20, 99, 113, W, G, M, bay=3, band_every=5)
    _ring(c, 11, 11, 20, 20, 99, GD)
    _ring(c, 11, 11, 20, 20, 113, GD)
    _ring(c, 11, 11, 20, 20, 112, SL)
    _glass_shell(c, 13, 13, 18, 18, 114, 120, W, YG, M, bay=2, band_every=3)
    _ring(c, 13, 13, 18, 18, 120, GD)
    c.fill(15, 121, 15, 16, 122, 16, M)
    c.set(15, 123, 15, SL)
    c.set(16, 123, 16, SL)
    for x, z in ((4, 4), (27, 4), (4, 27), (27, 27)):
        c.set(x, 2, z, SL)
    c.export(os.path.join(OUT, "helios_tower.nbt"))


def build_terra_tower():
    """叠翠塔：116 格，四重退台 + 真绿篱空中花园。"""
    W = "minecraft:smooth_quartz"
    G = "minecraft:light_blue_stained_glass"
    M = "minecraft:polished_blackstone"
    DK = "minecraft:dark_oak_planks"
    SL = "minecraft:sea_lantern"
    LG = "minecraft:lime_concrete"
    st = style_variant("office", wall=W, glass=G, mullion=DK, accent=LG,
                       roof="minecraft:polished_andesite")
    c = Canvas(32, 32, 116, st)
    c.fill(0, 0, 0, 31, 0, 31, "minecraft:polished_andesite")
    c.fill(7, 0, 2, 24, 0, 3, "minecraft:smooth_quartz")
    __glass_tower_floor(c, 3, 3, 28, 28, 1, 22, W, G, DK, 4, 5)
    for x in range(13, 19):
        for y in range(1, 5):
            c.set(x, y, 3, AIR)
    c.fill(11, 5, 0, 20, 5, 3, DK)
    c.set(12, 5, 1, SL)
    c.set(19, 5, 1, SL)
    c.sign(15, 6, 3, ["叠翠塔", "TERRA TOWER", "垂直森林"], 8)
    # terrace 1
    _terrace(c, 2, 2, 29, 29, 23, 3, 3, 28, 28, 24)
    __glass_tower_floor(c, 5, 5, 26, 26, 25, 58, W, G, DK, 4, 8)
    # terrace 2
    _terrace(c, 4, 4, 27, 27, 59, 5, 5, 26, 26, 60)
    __glass_tower_floor(c, 8, 8, 23, 23, 61, 82, W, G, DK, 4, 7)
    # terrace 3
    _terrace(c, 7, 7, 24, 24, 83, 8, 8, 23, 23, 84)
    __glass_tower_floor(c, 11, 11, 20, 20, 85, 98, W, G, DK, 3, 6)
    # terrace 4
    _terrace(c, 10, 10, 21, 21, 99, 11, 11, 20, 20, 100)
    __glass_tower_floor(c, 13, 13, 18, 18, 101, 110, W, G, DK, 2, 5)
    c.fill(15, 111, 15, 16, 114, 16, "minecraft:oak_log")
    c.set(15, 115, 15, SL)
    c.set(16, 115, 16, SL)
    for x, z in ((4, 4), (27, 4), (4, 27), (27, 27)):
        c.set(x, 2, z, SL)
    c.export(os.path.join(OUT, "terra_tower.nbt"))


def __glass_tower_floor(c: Canvas, x0: int, z0: int, x1: int, z1: int, y0: int, y1: int,
                        wall: str, glass: str, mullion: str, bay: int, band_every: int):
    _glass_shell(c, x0, z0, x1, z1, y0, y1, wall, glass, mullion, bay=bay, band_every=band_every)
    _ring(c, x0, z0, x1, z1, y0, mullion)
    _ring(c, x0, z0, x1, z1, y1, mullion)
    for y in range(y0 + 3, y1, 9):
        _ring(c, x0, z0, x1, z1, y, "minecraft:sea_lantern")


def _terrace(c: Canvas, px0: int, pz0: int, px1: int, pz1: int, py: int,
             nx0: int, nz0: int, nx1: int, nz1: int, leaf_y: int):
    c.fill(px0, py, pz0, px1, py, pz1, "minecraft:polished_andesite")
    _hedge_ring(c, px0 + 1, pz0 + 1, px1 - 1, pz1 - 1, leaf_y,
                "minecraft:oak_leaves", 2)
    for x, z in ((px0 + 1, pz0 + 1), (px1 - 1, pz0 + 1),
                 (px0 + 1, pz1 - 1), (px1 - 1, pz1 - 1)):
        c.set(x, leaf_y, z, "minecraft:sea_lantern")


# ---------------------------------------------------------------------------
# 港区：客运码头 + 岸桥
# ---------------------------------------------------------------------------


def build_harbor_terminal():
    """潮汐湾客运码头：64×40×26，弧顶候船大厅 + 集装箱堆场 + 售票厅。"""
    W = "minecraft:smooth_quartz"
    G = "minecraft:light_blue_stained_glass"
    M = "minecraft:polished_blackstone"
    DP = "minecraft:polished_deepslate"
    SL = "minecraft:sea_lantern"
    OR = "minecraft:orange_concrete"
    BL = "minecraft:blue_concrete"
    YL = "minecraft:yellow_concrete"
    WH = "minecraft:white_concrete"
    st = style_variant("transit", wall=W, glass=G, mullion=M, accent=YL, roof=DP)
    c = Canvas(64, 40, 26, st)
    c.fill(0, 0, 0, 63, 0, 39, "minecraft:polished_andesite")
    c.fill(0, 0, 0, 63, 0, 5, "minecraft:gray_concrete")
    for x in range(2, 62, 6):
        c.set(x, 0, 2, M)
        c.set(x, 0, 4, M)
    _glass_shell(c, 4, 6, 59, 33, 1, 16, W, G, M, bay=5, band_every=8)
    # 北侧主入口（候船大厅）
    for x in range(26, 38):
        for y in range(1, 6):
            c.set(x, y, 6, AIR)
    for x in (25, 38):
        for y in range(1, 7):
            c.set(x, y, 6, M)
    c.fill(23, 7, 1, 40, 7, 6, M)
    for x in (24, 31, 38):
        c.set(x, 7, 2, SL)
    c.sign(29, 8, 4, ["潮汐湾客运码头", "TIDE BAY TERMINAL"], 8)
    c.sign(33, 8, 4, ["候船厅 · 售票", "WAITING HALL · TICKETS"], 8)
    # 南侧三个装卸门
    for xa in (9, 27, 45):
        for x in range(xa, xa + 11):
            for y in range(1, 8):
                c.set(x, y, 33, AIR)
        for x in (xa - 1, xa + 11):
            for y in range(1, 9):
                c.set(x, y, 33, YL)
        c.fill(xa, 8, 33, xa + 10, 8, 33, YL)
    # 大厅内部：地砖 + 柱列
    c.fill(5, 0, 7, 58, 0, 32, "minecraft:polished_diorite")
    for x in (14, 24, 44, 54):
        for z in (12, 27):
            c.fill(x, 1, z, x + 1, 16, z + 1, M)
            c.set(x, 3, z, SL)
    # 售票台 + 导视
    for x in range(7, 20):
        c.set(x, 1, 10, "minecraft:smooth_quartz")
        c.set(x, 2, 10, "minecraft:polished_blackstone")
    _sign(c, 0, 7, 11, ["售票 / TICKETS"])
    _sofa(c, 0, 23, 14, width=5, facing="south")
    _sofa(c, 0, 30, 14, width=5, facing="south")
    _sofa(c, 0, 40, 14, width=5, facing="south")
    _plant(c, 0, 6, 8)
    _plant(c, 0, 56, 30)
    # 集装箱堆：蓝/橙/绿三组
    c.fill(8, 1, 20, 15, 4, 24, BL)
    c.fill(18, 1, 21, 24, 4, 24, OR)
    c.fill(45, 1, 20, 52, 4, 24, "minecraft:green_concrete")
    c.fill(48, 5, 20, 55, 7, 24, OR)
    c.fill(8, 1, 26, 13, 3, 29, "minecraft:light_gray_concrete")
    for x in (8, 15, 45, 52):
        c.set(x, 5, 20, SL)
    # 弧顶：沿 z 方向起拱，y17 起，最高 y22
    def arch_y(z: int) -> int:
        t = (z - 19.5) / 13.5
        return 17 + int(round(5.0 * math.sqrt(max(0.0, 1.0 - t * t))))

    for z in range(6, 34):
        yy = arch_y(z)
        for x in range(4, 60):
            glass = (10 <= x <= 17) or (27 <= x <= 36) or (46 <= x <= 53)
            c.set(x, yy, z, G if glass else DP)
        # 侧山墙封到屋面
        for y in range(17, yy + 1):
            c.set(4, y, z, M if y == yy else W)
            c.set(59, y, z, M if y == yy else W)
    # 屋脊灯与四角航标
    for x in (9, 20, 31, 42, 53):
        c.set(x, 23, 19, SL)
        c.set(x, 23, 20, SL)
    for x, z in ((4, 6), (59, 6), (4, 33), (59, 33)):
        c.set(x, 18, z, "minecraft:redstone_lamp", {"lit": "true"})
    c.export(os.path.join(OUT, "harbor_terminal.nbt"))


def build_gantry_crane():
    """港区岸桥：24×24×46，红白格构腿 + 橙色桁架吊臂 + 悬挂集装箱。"""
    M = "minecraft:polished_blackstone"
    RD = "minecraft:red_concrete"
    WH = "minecraft:white_concrete"
    YL = "minecraft:yellow_concrete"
    OR = "minecraft:orange_concrete"
    SL = "minecraft:sea_lantern"
    IR = "minecraft:iron_block"
    GL = "minecraft:light_blue_stained_glass"
    st = style_variant("transit", wall=M, accent=OR)
    c = Canvas(24, 24, 46, st)
    c.fill(0, 0, 0, 23, 0, 23, "minecraft:polished_andesite")
    c.fill(1, 0, 1, 22, 0, 22, "minecraft:gray_concrete")
    for z in (5, 18):
        c.fill(1, 1, z, 22, 1, z, IR)
    # 四条红白格构腿
    for xa, xb in ((3, 5), (18, 20)):
        for za, zb in ((4, 6), (17, 19)):
            for y in range(1, 29):
                block = RD if ((y - 1) // 4) % 2 == 0 else WH
                c.fill(xa, y, za, xb, y, zb, block)
            for x in range(xa, xb + 1):
                c.set(x, 1, za, YL)
                c.set(x, 1, zb, YL)
    # 门架横梁
    for xa, xb in ((3, 5), (18, 20)):
        c.fill(xa, 29, 4, xb, 30, 19, M)
    for za, zb in ((4, 6), (17, 19)):
        c.fill(1, 31, za, 22, 32, zb, YL)
    # 吊臂：沿 x 的全宽桁架
    c.fill(1, 31, 10, 22, 32, 13, OR)
    for x in range(2, 22, 3):
        c.set(x, 30, 10, M)
        c.set(x, 30, 13, M)
    # 操作室
    c.fill(16, 25, 9, 20, 28, 13, M)
    c.fill(17, 26, 9, 20, 28, 9, GL)
    c.fill(17, 26, 13, 20, 28, 13, GL)
    c.set(19, 29, 11, SL)
    # 塔顶 + 拉索 + 航空灯
    c.fill(11, 33, 11, 12, 41, 12, OR)
    for i in range(1, 8):
        c.set(12 + i, 41 - i, 11, IR)
        c.set(11 - i, 41 - i, 11, IR)
        c.set(11, 41 - i, 12 + i, IR)
    c.set(11, 42, 11, SL)
    c.set(12, 42, 12, SL)
    c.set(11, 43, 11, "minecraft:redstone_lamp", {"lit": "true"})
    # 吊具与悬挂集装箱
    for x in (10, 13):
        for z in (10, 13):
            for y in range(15, 31):
                c.set(x, y, z, "minecraft:iron_bars")
    c.fill(9, 13, 9, 14, 14, 14, YL)
    c.fill(10, 8, 10, 13, 12, 13, OR)
    c.set(9, 14, 9, SL)
    c.set(14, 14, 14, SL)
    # 地面警示带与标牌
    for x in range(2, 22):
        c.set(x, 1, 2, YL if x % 4 < 2 else M)
    c.export(os.path.join(OUT, "gantry_crane.nbt"))


def build_p4():
    build_p4_small()
    build_aurora_tower()
    build_helios_tower()
    build_terra_tower()
    build_harbor_terminal()
    build_gantry_crane()


if __name__ == "__main__":
    build_p4()
