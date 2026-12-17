# -*- coding: utf-8 -*-
"""学园都市 城市总体规划图 (City Masterplan Map) 生成脚本。

数据来源：layout.json（现有 33 栋建筑）、CityGridFeature 的道路分级、CityTransitService.STOPS、
CityService.ANCHORS、zone/old_town_b.json。输出：
  design/city-map-masterplan.png   总规图
  design/city-map-cells.csv        16×16 街区用地表
"""
import csv
import json
import math
import os
import random

from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DESIGN = os.path.join(ROOT, "design")
LAYOUT = os.path.join(ROOT, "src/main/resources/data/dushiyineng/city/layout.json")

W, H = 3200, 2010
MAP_X, MAP_Y, SZ = 64, 170, 1760
HALF = 1040.0          # 地图显示范围 [-1040, 1040]（含外环 32 格全宽）
UNIT = SZ / (HALF * 2)  # px per world block
CELL = 128

BG = (5, 10, 18)
PANEL = (8, 18, 30)
PAPER = (242, 250, 255)
CYAN = (82, 230, 255)
PINK = (255, 77, 122)
GOLD = (255, 200, 87)
GREEN = (88, 240, 176)
VIOLET = (169, 139, 255)
GRAY = (154, 176, 196)
DIM = (95, 123, 148)

FONT_DIR = "C:/Windows/Fonts/"


def F(weight, size):
    name = "msyhbd.ttf" if weight == "b" else "msyh.ttc"
    return ImageFont.truetype(FONT_DIR + name, size)


F_H1 = F("b", 58)
F_H2 = F("", 22)
F_KICK = F("b", 18)
F_TAG = F("b", 30)
F_SECTION = F("b", 25)
F_ZONE = F("b", 24)
F_ZD = F("", 16)
F_LM = F("", 19)
F_LMB = F("b", 19)
F_TINY = F("", 15)
F_DIST = F("b", 36)
F_DIST_EN = F("b", 14)
F_BUILD = F("b", 18)
F_PROP = F("b", 17)
F_PARK = F("b", 21)
F_BADGE = F("b", 18)


def mix(a, b, t):
    return tuple(int(round(a[i] * (1 - t) + b[i] * t)) for i in range(3))


ZONES = {
    "CORE": dict(name="中央学园核", en="CENTRAL CAMPUS CORE", accent=CYAN, fill=(13, 40, 58),
                 desc="原点 · 空间枢纽 · 中央广场 · 生活服务"),
    "WEST": dict(name="学舍文教区", en="ACADEMY BELT", accent=VIOLET, fill=(34, 30, 66),
                 desc="学院 · 图书馆 · 训练馆 · 宿舍 · 食堂"),
    "ADMIN": dict(name="行政·公共安全区", en="CIVIC & SECURITY", accent=GOLD, fill=(50, 43, 22),
                  desc="管理局 · 警局 · 消防 · 中心医院"),
    "NIND": dict(name="北产业研发带", en="NORTH R&D / INDUSTRY", accent=(126, 164, 190), fill=(18, 34, 48),
                 desc="产业研发 · 北翼拓展（远期）"),
    "EAST": dict(name="商业会展区", en="COMMERCE & EXPO", accent=PINK, fill=(54, 24, 42),
                 desc="蓝马商城 · 市场 · 酒店 · 会展"),
    "SOUTH": dict(name="居住社区区", en="RESIDENTIAL", accent=GREEN, fill=(16, 45, 36),
                  desc="公寓 · 社区中心 · 街头生活"),
    "SE": dict(name="产业能源带", en="UTILITY & OLD TOWN", accent=(255, 155, 90), fill=(52, 33, 20),
               desc="电站 · 仓库 · 旧城管制区（B 级）"),
    "SW": dict(name="水源绿带", en="WATER & GREEN", accent=(78, 223, 175), fill=(12, 39, 33),
               desc="学园之森 · 水塔 · 天文台"),
}
ZONE_ORDER = ["CORE", "WEST", "ADMIN", "NIND", "EAST", "SOUTH", "SE", "SW"]


def zone_of(cx, cz):
    if -3 <= cx <= 2 and -3 <= cz <= 2:
        return "CORE"
    if cx <= -4 and -5 <= cz <= 4:
        return "WEST"
    if -3 <= cx <= 5 and -5 <= cz <= -4:
        return "ADMIN"
    if cz <= -4:
        return "NIND"
    if cx >= 3 and -3 <= cz <= 2:
        return "EAST"
    if -3 <= cx <= 1 and cz >= 3:
        return "SOUTH"
    if cx >= 2 and cz >= 3:
        return "SE"
    if cx <= -4 and cz >= 5:
        return "SW"
    raise AssertionError((cx, cz))


def P(wx, wz):
    return (MAP_X + (wx + HALF) * UNIT, MAP_Y + (wz + HALF) * UNIT)


# --------------------------------------------------------------------------
# 现状建筑
# --------------------------------------------------------------------------
SHORT = {
    "bureau_hq": "管理局", "police_station": "警局", "hospital": "医院", "fire_station": "消防",
    "bank": "银行", "academy": "学院", "library": "图书馆", "training_hall": "训练馆",
    "dormitory": "宿舍", "cafeteria": "食堂", "market": "市场", "mall": "蓝马商城",
    "hotel": "酒店", "office_a": "写字楼A", "office_b": "写字楼B", "apartment": "公寓",
    "apartment_b": "公寓B", "apartment_c": "公寓C", "convenience": "便利店",
    "community_center": "社区中心", "bus_terminal": "公交总站", "subway": "地铁入口",
    "power_station": "电站", "water_tower": "水塔", "warehouse": "仓库", "tower_a": "学园塔A",
    "tower_b": "学园塔B", "shop": "商店", "gateway": "空间枢纽", "clinic": "诊所",
    "ruin_a": "废墟A", "ruin_b": "废墟B", "ruin_c": "废墟C",
}

# 新增 / 规划节点：(中心世界坐标, 短名, 类型)
PROPOSED = [
    ("clock", -448, 192, "＋ 学舍之门", "building"),
    ("gym", -704, 192, "＋ 学园体育馆", "building"),
    ("field", -832, 192, "操场", "field"),
    ("cenpark", 64, 576, "中央公园", "park"),
    ("expo", 896, -320, "＋ 国际会展中心", "building"),
    ("foodst", 704, 192, "＋ 繁华街 · 夜市", "street"),
    ("tv", 960, 64, "＋ 电视台", "building"),
    ("observatory", -960, 704, "＋ 天文台", "building"),
    ("hub", 192, 192, "＋ 换乘枢纽", "building"),
    ("institute", 256, -704, "＋ 素粒子研究所", "building"),
    ("clinic2", -320, 576, "＋ 卫生站", "building"),
    ("forecourt", 256, -448, "行政前庭", "plaza"),
    ("gate", 352, 832, "旧城闸门", "gate"),
    ("airport", 896, 896, "实验空港 · 远期", "future"),
]

PARK_CELLS = set()
for cx in range(-8, -5):
    for cz in range(5, 8):
        PARK_CELLS.add((cx, cz))
PARK_CELLS |= {(-7, 1), (-1, 4), (0, 4), (1, 4)}

EXIST_BY_CELL = {}
LAYOUT_BUILDINGS = []
with open(LAYOUT, encoding="utf-8") as fh:
    for b in json.load(fh)["buildings"]:
        short = b["template"].split("/")[-1]
        span = b.get("footprint", 1)
        LAYOUT_BUILDINGS.append((short, b["cell_x"], b["cell_z"], span))
        for dx in range(span):
            for dz in range(span):
                EXIST_BY_CELL[(b["cell_x"] + dx, b["cell_z"] + dz)] = short

PROP_BY_CELL = {}
PROP_CELL_OVERRIDES = {
    "cenpark": [(-1, 4), (0, 4), (1, 4)],
    "field": [(-7, 1)],
    "forecourt": [(1, -4), (2, -4)],
    "gate": [(2, 6)],
    "airport": [(6, 6), (7, 6), (6, 7), (7, 7)],
    "expo": [(6, -3), (7, -3)],
    "foodst": [(4, 1), (5, 1), (6, 1)],
    "institute": [(1, -6), (2, -6)],
}
for key, wx, wz, label, kind in PROPOSED:
    cells = PROP_CELL_OVERRIDES.get(key)
    if cells is None:
        cells = [(math.floor(wx / 128), math.floor(wz / 128))]
    for cell in cells:
        PROP_BY_CELL.setdefault(cell, []).append(label.replace("＋ ", "").replace(" · 远期", ""))

# --------------------------------------------------------------------------
# 画布
# --------------------------------------------------------------------------
img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img, "RGBA")

# 顶部渐隐 + 点阵
for i in range(18):
    a = max(0, 20 - i)
    d.rectangle([0, i * 10, W, i * 10 + 10], fill=(30, 92, 120, a))
for gx in range(0, W, 28):
    for gy in range(0, H, 28):
        d.point((gx, gy), fill=(74, 124, 152, 60))

# 顶栏
d.rounded_rectangle([MAP_X, 48, MAP_X + 5, 118], radius=2, fill=CYAN)
d.text((MAP_X + 22, 42), "学园都市", font=F_H1, fill=PAPER)
d.text((MAP_X + 22 + 260, 68), "城市总体规划", font=F("b", 38), fill=PAPER)
d.text((MAP_X + 24, 118), "ACADEMY CITY  ·  URBAN MASTERPLAN  v1.0", font=F_KICK, fill=CYAN)
tag = "一核 · 双轴 · 三环 · 七区 · 十二景"
tw = d.textlength(tag, font=F_TAG)
d.text((MAP_X + SZ - tw, 60), tag, font=F_TAG, fill=PAPER)
sub2 = "2048 × 2048 格  ·  16 × 16 个 128 格街区  ·  基准面 Y = 64  ·  上北下南"
tw2 = d.textlength(sub2, font=F_H2)
d.text((MAP_X + SZ - tw2, 108), sub2, font=F_H2, fill=GRAY)
d.line([MAP_X, 156, MAP_X + SZ, 156], fill=(40, 70, 92), width=2)

# --------------------------------------------------------------------------
# 地图
# --------------------------------------------------------------------------
cell_px = CELL * UNIT

# 1) 街区底色
for cx in range(-8, 8):
    for cz in range(-8, 8):
        z = zone_of(cx, cz)
        col = ZONES[z]["fill"]
        x0, y0 = P(cx * CELL, cz * CELL)
        x1, y1 = P((cx + 1) * CELL, (cz + 1) * CELL)
        # 轻微明暗差，像地籍图
        shade = ((cx * 7 + cz * 13) % 5 - 2) * 2
        col2 = tuple(max(0, min(255, c + shade)) for c in col)
        d.rectangle([x0, y0, x1, y1], fill=col2)

# 2) 公园 / 绿地 / 操场 / 前庭 / 远期
TREES = []
for (cx, cz) in PARK_CELLS:
    x0, y0 = P(cx * CELL, cz * CELL)
    x1, y1 = P((cx + 1) * CELL, (cz + 1) * CELL)
    d.rectangle([x0, y0, x1, y1], fill=(19, 50, 40))
    random.seed(cx * 131 + cz * 17)
    for _ in range(10):
        TREES.append((random.uniform(x0 + 10, x1 - 10), random.uniform(y0 + 10, y1 - 10)))
# 行政前庭（中央大道东侧两块地，避开大道）
for cx in (1, 2):
    x0, y0 = P(cx * CELL, -4 * CELL)
    x1, y1 = P((cx + 1) * CELL, -3 * CELL)
    d.rectangle([x0, y0, x1, y1], fill=(30, 40, 44))
# 机场预留（虚线）
ax0, ay0 = P(6 * CELL, 6 * CELL)
ax1, ay1 = P(8 * CELL, 8 * CELL)
d.rounded_rectangle([ax0 + 6, ay0 + 6, ax1 - 6, ay1 - 6], radius=14, outline=(255, 155, 90, 150), width=3)

# 3) 道路
ROAD = (9, 15, 24)
ROAD2 = (12, 20, 30)
EDGE = (38, 62, 82)


def road_band(cx, cz, width_blocks, fill=ROAD):
    half_px = width_blocks / 2.0 * UNIT
    if cx == 0 or cx == 16:
        pass
    # 竖带
    if cx is not None:
        px, _ = P((-HALF + cx) * 0 + cx * 0, 0)  # placeholder
    return half_px


# 全部街区边界路（10 格）
for i in range(17):
    c = -1024 + i * 128
    hw = 10 / 2 * UNIT
    x, _ = P(c, 0)
    d.rectangle([x - hw, MAP_Y, x + hw, MAP_Y + SZ], fill=ROAD)
    _, y = P(0, c)
    d.rectangle([MAP_X, y - hw, MAP_X + SZ, y + hw], fill=ROAD)

# 中央十字大道（24 格）
hw = 24 / 2 * UNIT
x, _ = P(0, 0)
d.rectangle([x - hw, MAP_Y, x + hw, MAP_Y + SZ], fill=ROAD2)
_, y = P(0, 0)
d.rectangle([MAP_X, y - hw, MAP_X + SZ, y + hw], fill=ROAD2)
# 次干道 / 内环（±512，16 格）
hw16 = 16 / 2 * UNIT
for c in (-512, 512):
    x, _ = P(c, 0)
    d.rectangle([x - hw16, MAP_Y, x + hw16, MAP_Y + SZ], fill=ROAD2)
    _, y = P(0, c)
    d.rectangle([MAP_X, y - hw16, MAP_X + SZ, y + hw16], fill=ROAD2)
# 外环（±1024，32 格，地图已含全宽）
hw32 = 32 / 2 * UNIT
for c in (-1024, 1024):
    x, _ = P(c, 0)
    d.rectangle([x - hw32, MAP_Y, x + hw32, MAP_Y + SZ], fill=ROAD2)
    _, y = P(0, c)
    d.rectangle([MAP_X, y - hw32, MAP_X + SZ, y + hw32], fill=ROAD2)

# 道路边线（主要道路两侧细线）
def road_edges_x(c, w):
    x, _ = P(c, 0)
    hw = w / 2 * UNIT
    for e in (x - hw, x + hw):
        d.line([e, MAP_Y, e, MAP_Y + SZ], fill=(46, 74, 96), width=1)


def road_edges_y(c, w):
    _, y = P(0, c)
    hw = w / 2 * UNIT
    for e in (y - hw, y + hw):
        d.line([MAP_X, e, MAP_X + SZ, e], fill=(46, 74, 96), width=1)


road_edges_x(0, 24)
road_edges_y(0, 24)
for c in (-512, 512):
    road_edges_x(c, 16)
    road_edges_y(c, 16)

# 车道中线（中央大道：琥珀色虚线）
def dashes_line(p0, p1, dash=16, gap=14, color=(190, 160, 90), width=2):
    x0, y0 = p0
    x1, y1 = p1
    dist = math.hypot(x1 - x0, y1 - y0)
    if dist <= 0:
        return
    ux, uy = (x1 - x0) / dist, (y1 - y0) / dist
    t = 0.0
    while t < dist:
        a = t
        b = min(dist, t + dash)
        d.line([(x0 + ux * a, y0 + uy * a), (x0 + ux * b, y0 + uy * b)], fill=color, width=width)
        t += dash + gap


xc, yc = P(0, 0)
dashes_line((xc, MAP_Y + 4), (xc, MAP_Y + SZ - 4))
dashes_line((MAP_X + 4, yc), (MAP_X + SZ - 4, yc))


def dashed_rect(x0, y0, x1, y1, color, dash=18, gap=12, width=3):
    for (a, b, c2, e) in [(x0, y0, x1, y0), (x1, y0, x1, y1), (x1, y1, x0, y1), (x0, y1, x0, y0)]:
        dashes_line((a, b), (c2, e), dash=dash, gap=gap, color=color, width=width)


# 中环绿道 ±768（虚线）
gx0, gy0 = P(-768, -768)
gx1, gy1 = P(768, 768)
dashed_rect(gx0, gy0, gx1, gy1, (88, 240, 176, 190), dash=20, gap=14, width=3)

# 4) 区界描边（跨区边界亮线）
for cx in range(-8, 8):
    for cz in range(-8, 8):
        z = zone_of(cx, cz)
        x0, y0 = P(cx * CELL, cz * CELL)
        x1, y1 = P((cx + 1) * CELL, (cz + 1) * CELL)
        if cx + 1 < 8:
            if zone_of(cx + 1, cz) != z:
                d.line([x1, y0, x1, y1], fill=ZONES[z]["accent"] + (120,), width=2)
            else:
                pass
        if cz + 1 < 8 and zone_of(cx, cz + 1) != z:
            d.line([x0, y1, x1, y1], fill=ZONES[z]["accent"] + (120,), width=2)

# 5) 中央广场
px0, py0 = P(-48.5, -48.5)
px1, py1 = P(48.5, 48.5)
d.rounded_rectangle([px0, py0, px1, py1], radius=10, fill=(18, 50, 68), outline=CYAN, width=3)
cx, cy = P(0, 0)
d.ellipse([cx - 17, cy - 17, cx + 17, cy + 17], fill=(26, 86, 112), outline=CYAN, width=3)
d.ellipse([cx - 7, cy - 7, cx + 7, cy + 7], fill=(92, 222, 246))
for (dx, dz) in [(0, -34), (0, 34), (-34, 0), (34, 0)]:
    qx, qy = P(dx, dz)
    d.ellipse([qx - 3, qy - 3, qx + 3, qy + 3], fill=GREEN)

# 6) 现状建筑卡片
MARK = {}


def draw_marker(px, py, label, w=None, h=30, size=None, accent=(70, 104, 130), fill=(12, 25, 39),
                text_col=PAPER, dashed=False, font_obj=None):
    f = font_obj or F_BUILD
    if size and not font_obj:
        f = F("b", size)
    tw = d.textlength(label, font=f)
    ww = int(w if w else max(46, tw + 24))
    x0, y0 = px - ww / 2.0, py - h / 2.0
    d.rounded_rectangle([x0, y0, x0 + ww, y0 + h], radius=7, fill=fill, outline=accent, width=2)
    d.text((px, py - 1), label, font=f, fill=text_col, anchor="mm")
    return (px, py, ww, h)


for short, cx0, cz0, span in LAYOUT_BUILDINGS:
    if short in ("ruin_a", "ruin_b", "ruin_c"):
        continue
    wx = (cx0 + span / 2.0) * CELL
    wz = (cz0 + span / 2.0) * CELL
    px, py = P(wx, wz)
    label = SHORT.get(short, short)
    z = zone_of(int(math.floor(wx / 128)), int(math.floor(wz / 128)))
    acc = mix(ZONES[z]["accent"], (10, 20, 32), 0.35)
    if short == "mall":
        MARK[short] = draw_marker(px, py, label, w=150, h=38, size=22, accent=acc, fill=(18, 22, 34))
    elif short == "gateway":
        # 空间枢纽：放到广场东侧，避免压住喷泉与广场名
        gx, gy = P(104, 72)
        MARK[short] = draw_marker(gx, gy, label, w=92, h=28, size=17, accent=CYAN, fill=(14, 34, 48))
    else:
        MARK[short] = draw_marker(px, py, label, accent=acc)

# 废墟三连：小一点
for i, short in enumerate(("ruin_a", "ruin_b", "ruin_c")):
    px, py = P((3 + i) * CELL + 64, 6 * CELL + 64)
    MARK[short] = draw_marker(px, py, SHORT[short], w=48, h=24, size=15, accent=(150, 100, 70),
                              fill=(28, 20, 15), text_col=(230, 190, 150))

# 7) 公园 / 绿化符号与名称
for (tx, ty) in TREES:
    d.ellipse([tx - 2.6, ty - 2.6, tx + 2.6, ty + 2.6], fill=(44, 110, 82))
    d.ellipse([tx - 1.2, ty - 1.2, tx + 1.2, ty + 1.2], fill=(70, 150, 110))

# 8) 规划建筑 / 节点
PROP_STYLE = dict(accent=CYAN, fill=(8, 22, 34), text_col=(180, 240, 255))

for key, wx, wz, label, kind in PROPOSED:
    px, py = P(wx, wz)
    if kind == "park":
        f = F_PARK
        d.text((px, py), "中央公园", font=f, fill=(150, 240, 200), anchor="mm", stroke_width=3,
               stroke_fill=(4, 12, 14))
        d.text((px, py + 26), "COMMUNITY PARK", font=F_DIST_EN, fill=(90, 170, 140), anchor="mm")
    elif kind == "field":
        d.text((px, py), "操场", font=F("b", 22), fill=(150, 240, 200), anchor="mm", stroke_width=3,
               stroke_fill=(4, 12, 14))
    elif kind == "plaza":
        d.text((px, py), "行政前庭", font=F("b", 18), fill=GOLD, anchor="mm", stroke_width=3,
               stroke_fill=(8, 10, 14))
    elif kind == "gate":
        gb = (54, 4, 12)
        d.rounded_rectangle([px - 30, py - 12, px + 30, py + 12], radius=5, fill=(60, 16, 22), outline=PINK,
                            width=2)
        d.text((px, py - 1), "旧城闸门", font=F("b", 16), fill=(255, 195, 205), anchor="mm")
    elif kind == "future":
        d.text((px, py - 8), "实验空港", font=F("b", 22), fill=(255, 180, 120), anchor="mm", stroke_width=3,
               stroke_fill=(10, 8, 6))
        d.text((px, py + 16), "第二十三学区 · 远期预留", font=F_TINY, fill=(200, 140, 90), anchor="mm")
    elif kind == "street":
        # 繁华街用一条发光带表示
        x0, y0 = P(4 * CELL + 8, 1 * CELL + 40)
        x1, y1 = P(7 * CELL - 8, 1 * CELL + 88)
        d.rounded_rectangle([x0, y0, x1, y1], radius=8, fill=(44, 20, 34), outline=(255, 130, 160), width=2)
        d.text((px, py - 1), label, font=F_PROP, fill=(255, 210, 220), anchor="mm")
    else:
        f = F_PROP
        tw = d.textlength(label, font=f)
        ww = max(54, tw + 22)
        h = 28
        x0, y0 = px - ww / 2, py - h / 2
        # 虚线感：外框 + 角标
        d.rounded_rectangle([x0, y0, x0 + ww, y0 + h], radius=6, fill=(8, 22, 34), outline=CYAN, width=2)
        for ex, ey in ((x0, y0), (x0 + ww, y0), (x0, y0 + h), (x0 + ww, y0 + h)):
            pass
        d.text((px, py - 1), label, font=f, fill=(190, 243, 255), anchor="mm")
        MARK[key] = (px, py, ww, h)

# 9) 旧城管制区
ox0, oy0 = P(384, 768)
ox1, oy1 = P(768, 896)
d.rectangle([ox0, oy0, ox1, oy1], fill=(255, 77, 122, 18))
dashed_rect(ox0 + 2, oy0 + 2, ox1 - 2, oy1 - 2, (255, 77, 122, 230), dash=14, gap=10, width=3)
d.text(((ox0 + ox1) / 2, oy0 + 14), "旧城管制区 · 需 B 级登记", font=F("b", 18), fill=(255, 142, 164),
       anchor="mm", stroke_width=3, stroke_fill=(24, 8, 12))

# 10) 交通线路
BUS = [(69.5, 185.5), (32.5, 30.5), (641.5, -128.5), (324.5, -585.5), (-571.5, -201.5), (-187.5, 438.5)]
SUB = [(325.5, 185.5), (40.5, 30.5), (451.5, 834.5), (-571.5, -585.5)]


def dashed_poly(points_px, color, dash=15, gap=11, width=4):
    for i in range(len(points_px) - 1):
        dashes_line(points_px[i], points_px[i + 1], dash=dash, gap=gap, color=color, width=width)


bus_px = [P(x, z) for x, z in BUS]
bus_px.append(bus_px[0])
sub_px = [P(x, z) for x, z in SUB]
sub_px.append(sub_px[0])
dashed_poly(bus_px, (82, 230, 255, 210), dash=15, gap=12, width=4)
dashed_poly(sub_px, (255, 200, 87, 220), dash=15, gap=12, width=4)

# 站点：除中央广场换乘点外，其余站点与同名建筑标记重合 —— 线路直接穿过建筑卡片，
# 站点顺序列在右侧图例里，避免站点符号压住建筑文字。
for x, z, kind in ((32.5, 30.5, "bus"), (40.5, 30.5, "sub")):
    px, py = P(x, z)
    if kind == "bus":
        d.ellipse([px - 6, py - 6, px + 6, py + 6], fill=(8, 22, 34), outline=CYAN, width=2)
        d.ellipse([px - 2, py - 2, px + 2, py + 2], fill=CYAN)
    else:
        d.polygon([(px, py - 7), (px + 7, py), (px, py + 7), (px - 7, py)], fill=(30, 22, 6), outline=GOLD)
        d.ellipse([px - 2, py - 2, px + 2, py + 2], fill=GOLD)


def tag_pill(px, py, text, fg, bg, border):
    f = F("b", 16)
    tw = d.textlength(text, font=f)
    ww = tw + 18
    d.rounded_rectangle([px - ww / 2, py - 12, px + ww / 2, py + 12], radius=12, fill=bg, outline=border,
                        width=2)
    d.text((px, py - 1), text, font=f, fill=fg, anchor="mm")


# 线路标签（站点名称放到右侧图例，避免与建筑标签叠字）
bx, by = P(470, -410)
tag_pill(bx, by, "公交 1 号线", (10, 24, 34), (32, 110, 130), CYAN)
sx, sy = P(160, 330)
tag_pill(sx, sy, "地铁 1 号线", (30, 22, 6), (86, 68, 24), GOLD)
gx, gy = P(-330, -780)
d.text((gx, gy), "中环绿道 ±768（规划）", font=F("b", 16), fill=(110, 230, 180), anchor="mm", stroke_width=3,
       stroke_fill=(4, 14, 12))

# 11) 站点只画符号（文字在右侧图例「站点」里列出）

# 12) 地标编号
BADGES = [
    (1, -58, -55, "中央广场"),
    (2, 64, 76, "空间枢纽"),
    (3, -448, 64, "学舍之门·钟楼"),
    (4, -576, -192, "学舍之园"),
    (5, -704, 192, "学园体育馆"),
    (6, -192, -576, "管理局"),
    (7, 320, -576, "中心医院"),
    (8, 640, -128, "蓝马商城"),
    (9, 896, -320, "国际会展中心"),
    (10, 960, 64, "学园都市电视台"),
    (11, -832, 832, "学园之森"),
    (12, 384, 832, "旧城闸门"),
]


def draw_badge(n, px, py):
    r = 15
    d.ellipse([px - r, py - r, px + r, py + r], fill=(8, 18, 28), outline=PAPER, width=2)
    d.text((px, py - 1), str(n), font=F_BADGE, fill=PAPER, anchor="mm")


for n, wx, wz, _ in BADGES:
    px, py = P(wx, wz)
    # 放到对应标记的左上角外沿
    if n == 1:
        px, py = P(-58, -55)
        draw_badge(n, px, py)
    elif n == 2:
        # gateway marker at (64,76)
        mx, my, mw, mh = MARK["gateway"]
        draw_badge(n, mx - mw / 2 - 2, my - mh / 2 - 2)
    elif n == 3:
        mx, my, mw, mh = MARK["clock"]
        draw_badge(n, mx - mw / 2 - 2, my - mh / 2 - 2)
    elif n == 4:
        mx, my, mw, mh = MARK["academy"]
        draw_badge(n, mx - mw / 2 - 2, my - mh / 2 - 2)
    elif n == 5:
        mx, my, mw, mh = MARK["gym"]
        draw_badge(n, mx - mw / 2 - 2, my - mh / 2 - 2)
    elif n == 6:
        mx, my, mw, mh = MARK["bureau_hq"]
        draw_badge(n, mx - mw / 2 - 2, my - mh / 2 - 2)
    elif n == 7:
        mx, my, mw, mh = MARK["hospital"]
        draw_badge(n, mx - mw / 2 - 2, my - mh / 2 - 2)
    elif n == 8:
        mx, my, mw, mh = MARK["mall"]
        draw_badge(n, mx - mw / 2 - 2, my - mh / 2 - 2)
    elif n == 9:
        mx, my, mw, mh = MARK["expo"]
        draw_badge(n, mx - mw / 2 - 2, my - mh / 2 - 2)
    elif n == 10:
        mx, my, mw, mh = MARK["tv"]
        draw_badge(n, mx - mw / 2 - 2, my - mh / 2 - 2)
    elif n == 11:
        px, py = P(-936, 780)
        draw_badge(n, px, py)
    elif n == 12:
        px, py = P(352, 832)
        draw_badge(n, px - 38, py - 24)

# 13) 片区大字
DIST_LABELS = [
    ("CORE", -64, -300, "中央学园核", "CENTRAL CAMPUS CORE", (150, 230, 250)),
    ("WEST", -832, -64, "学舍文教区", "ACADEMY BELT", (200, 180, 255)),
    ("ADMIN", -210, -449, "行政·公共安全区", "CIVIC & SECURITY", (255, 215, 130)),
    ("NIND", -64, -900, "北产业研发带", "NORTH R&D / INDUSTRY", (160, 190, 210)),
    ("EAST", 850, -76, "商业会展区", "COMMERCE & EXPO", (255, 160, 185)),
    ("SOUTH", -320, 722, "居住社区区", "RESIDENTIAL", (150, 240, 195)),
    ("SE", 832, 560, "产业能源带", "UTILITY & OLD TOWN", (255, 190, 140)),
    ("SW", -832, 650, "水源绿带", "WATER & GREEN", (135, 235, 200)),
]
for zkey, wx, wz, zh, en, col in DIST_LABELS:
    px, py = P(wx, wz)
    if zkey == "SW":
        px, py = P(-832, 930)
    # 背板（半透明）
    tw = d.textlength(zh, font=F_DIST)
    ew = d.textlength(en, font=F_DIST_EN)
    bw = max(tw, ew) + 26
    d.rounded_rectangle([px - bw / 2, py - 30, px + bw / 2, py + 30], radius=10, fill=(5, 12, 20, 165),
                        outline=col + (130,), width=2)
    d.text((px, py - 9), zh, font=F_DIST, fill=col, anchor="mm")
    d.text((px, py + 19), en, font=F_DIST_EN, fill=mix(col, (20, 40, 50), 0.45), anchor="mm")

# 14) 广场名称 + 双轴名
d.text((cx, cy - 29), "零号广场", font=F("b", 15), fill=(215, 246, 255), anchor="mm",
       stroke_width=3, stroke_fill=(6, 20, 28))

# 学园大道（东西向，写在中央大道西段路面上）
ax, ay = P(-252, 0)
d.text((ax, ay - 1), "学 园 大 道", font=F("b", 17), fill=(238, 220, 160), anchor="mm",
       stroke_width=3, stroke_fill=(6, 10, 16))
# 中央大道（南北向，竖排）
tx, ty = P(0, -205)
for i, ch in enumerate("中央大道"):
    d.text((tx, ty + i * 23), ch, font=F("b", 17), fill=(238, 220, 160), anchor="mm",
           stroke_width=3, stroke_fill=(6, 10, 16))

# 学园之森
pfx, pfy = P(-832, 712)
d.text((pfx, pfy), "学园之森", font=F("b", 21), fill=(150, 245, 205), anchor="mm",
       stroke_width=3, stroke_fill=(4, 14, 12))

# 方向与比例
# 指南针
ncx, ncy = MAP_X + SZ - 60, MAP_Y + 64
d.ellipse([ncx - 30, ncy - 30, ncx + 30, ncy + 30], fill=(7, 15, 24), outline=(110, 160, 185), width=2)
d.polygon([(ncx, ncy - 20), (ncx - 8, ncy + 8), (ncx, ncy + 2)], fill=CYAN)
d.polygon([(ncx, ncy - 20), (ncx + 8, ncy + 8), (ncx, ncy + 2)], fill=(30, 100, 120))
d.text((ncx, ncy - 42), "N", font=F("b", 20), fill=PAPER, anchor="mm")

# 比例尺
sx0, sy0 = MAP_X + 20, MAP_Y + SZ + 16
seg = 128 * UNIT
for i in range(2):
    x0 = sx0 + i * seg
    d.rectangle([x0, sy0, x0 + seg, sy0 + 8], fill=PAPER if i % 2 == 0 else (120, 140, 155))
d.rectangle([sx0, sy0, sx0 + seg * 2, sy0 + 8], outline=(150, 170, 190), width=1)
for i, lab in enumerate(["0", "128", "256 格"]):
    d.text((sx0 + i * seg, sy0 + 14), lab, font=F_TINY, fill=GRAY)
d.text((sx0 + seg * 2 + 140, sy0 - 2), "1 格 = 128 方块 ≈ 30 秒跑动  ·  整城横穿 ≈ 8 分钟", font=F_TINY,
       fill=DIM)

# --------------------------------------------------------------------------
# 右侧信息面板
# --------------------------------------------------------------------------
RX = 1974
RW = W - RX - 64


def section(y, zh, en):
    d.rounded_rectangle([RX, y + 4, RX + 4, y + 26], radius=2, fill=CYAN)
    d.text((RX + 16, y), zh, font=F_SECTION, fill=PAPER)
    tw = d.textlength(zh, font=F_SECTION)
    d.text((RX + 16 + tw + 14, y + 6), en, font=F_KICK, fill=DIM)
    d.line([RX, y + 36, RX + RW, y + 36], fill=(32, 58, 78), width=1)
    return y + 50


# 标题
d.text((RX, 52), "ACADEMY CITY  /  MASTERPLAN", font=F_KICK, fill=CYAN)
d.text((RX, 82), "学园都市 · 城市总体规划", font=F_H1, fill=PAPER)
d.text((RX, 158), "一核 · 双轴 · 三环 · 七区 · 十二景", font=F_TAG, fill=CYAN)
d.text((RX, 204), "2048 × 2048 格 · 16 × 16 街区 · 128 格 / 街区 · 基准面 Y=64", font=F_ZD, fill=GRAY)
d.line([RX, 238, RX + RW, 238], fill=(40, 70, 92), width=2)

y = 258
y = section(y, "片区", "ZONES")
# 一核
core = ZONES["CORE"]
d.rounded_rectangle([RX, y + 2, RX + 26, y + 28], radius=6, fill=core["accent"])
d.text((RX + 40, y), "一核 · " + core["name"], font=F_ZONE, fill=PAPER)
d.text((RX + 40, y + 30), core["desc"], font=F_ZD, fill=GRAY)
y += 62
for zk in ["WEST", "ADMIN", "NIND", "EAST", "SOUTH", "SE", "SW"]:
    z = ZONES[zk]
    d.rounded_rectangle([RX, y + 3, RX + 20, y + 23], radius=5, fill=z["accent"])
    d.text((RX + 34, y), z["name"], font=F_ZONE, fill=PAPER)
    nw = d.textlength(z["name"], font=F_ZONE)
    d.text((RX + 34 + nw + 14, y + 6), z["en"], font=F_DIST_EN, fill=mix(z["accent"], GRAY, 0.35))
    d.text((RX + 34, y + 30), z["desc"], font=F_ZD, fill=GRAY)
    y += 56
y += 6

y = section(y, "地标", "TWELVE LANDMARKS")
LMS = [
    (1, "零号广场 · 中央喷泉", "现有"),
    (2, "空间枢纽", "现有"),
    (3, "学舍之门 · 钟楼", "新增"),
    (4, "学舍之园（学院·图书馆·训练馆）", "现有"),
    (5, "学园体育馆 · 操场", "新增"),
    (6, "管理局总部 · 公共安全中心", "现有"),
    (7, "中心医院", "现有"),
    (8, "蓝马商城 · 繁华街", "现有+新增"),
    (9, "国际会展中心", "新增"),
    (10, "学园都市电视台", "新增"),
    (11, "学园之森 · 水塔 · 天文台", "现有+新增"),
    (12, "旧城闸门 · 废墟群", "现有+新增"),
]
colw = RW // 2
for i, (n, name, st) in enumerate(LMS):
    cx2 = RX + (i % 2) * colw
    cy2 = y + (i // 2) * 38
    d.ellipse([cx2, cy2 + 1, cx2 + 28, cy2 + 29], fill=(10, 22, 34), outline=(120, 160, 185), width=2)
    d.text((cx2 + 14, cy2 + 14), str(n), font=F_LMB, fill=PAPER, anchor="mm")
    d.text((cx2 + 38, cy2 + 2), name, font=F_LM, fill=PAPER)
    col = GREEN if st == "现有" else (CYAN if st == "新增" else GOLD)
    tw = d.textlength(name, font=F_LM)
    d.text((cx2 + 38 + tw + 12, cy2 + 6), st, font=F_TINY, fill=col)
y += 6 * 38 + 10

y = section(y, "交通", "TRANSIT")
# 图例线
def line_swatch(x, y, color, label, sub):
    for k in range(3):
        d.line([x + k * 15, y + 12, x + k * 15 + 9, y + 12], fill=color, width=4)
    d.text((x + 60, y), label, font=F_LM, fill=PAPER)
    d.text((x + 60 + d.textlength(label, font=F_LM) + 12, y + 3), sub, font=F_TINY, fill=DIM)


line_swatch(RX, y, CYAN, "公交 1 号线 · 学园环线", "6 站 · 现有")
y += 32
line_swatch(RX, y, GOLD, "地铁 1 号线 · 中央线", "4 站 · 现有")
y += 32
line_swatch(RX, y, (88, 240, 176), "中环绿道 ±768", "慢行环 · 规划")
y += 32
line_swatch(RX, y, (126, 164, 190), "内环 ±512 / 外环 ±1024", "16 格 / 32 格 · 现有")
y += 28
d.text((RX, y), "公交：公交总站 → 中央广场 → 蓝马商城 → 中心医院 → 学院 → 住宅区", font=F_TINY, fill=DIM)
y += 22
d.text((RX, y), "地铁：地铁入口 → 中央广场 → 旧城区站 → 银行站", font=F_TINY, fill=DIM)
y += 26
d.text((RX, y), "双轴：学园大道（东西，z=0） × 中央大道（南北，x=0） — 24 格宽，双向四车道", font=F_ZD, fill=GRAY)
y += 34

y = section(y, "补位配套", "INFILL")
infill = "中央公园 · 中央交通枢纽 · 行政前庭 · 社区卫生站 · 素粒子研究所 · 实验空港（远期）"
d.text((RX, y), infill, font=F_ZD, fill=GRAY)
y += 28
d.text((RX, y), "每个片区 384 格（≈90 秒）内配齐：车站 / 餐饮便利店 / 医疗或社区中心 / 绿地", font=F_ZD, fill=DIM)
y += 36

y = section(y, "实施节奏", "PHASES")
phases = [
    ("P0", "命名 + 导览：片区名 / 路牌 / 广场导览图", "数据 & UI"),
    ("P1", "绿地优先：中央公园、学园之森、操场、行政前庭", "地形 overrides"),
    ("P2", "地标补齐：钟楼、体育馆、会展、电视台、繁华街", "新 NBT + layout.json"),
    ("P3", "交通与远期：换乘枢纽、绿道升级、空港 / 地下街", "后续迭代"),
]
for k, txt, scope in phases:
    f = F("b", 18)
    tw = d.textlength(k, font=f)
    d.rounded_rectangle([RX, y - 2, RX + 34, y + 22], radius=5, fill=(20, 56, 72), outline=CYAN, width=1)
    d.text((RX + 17, y + 9), k, font=f, fill=CYAN, anchor="mm")
    d.text((RX + 46, y), txt, font=F_LM, fill=PAPER)
    sw = d.textlength(scope, font=F_TINY)
    d.text((RX + RW - sw, y + 4), scope, font=F_TINY, fill=DIM)
    y += 32

# 底栏
d.line([RX, H - 96, RX + RW, H - 96], fill=(32, 58, 78), width=1)
d.text((RX, H - 84), "研究参考：とあるプロジェクト「学園都市マップ」23 学区 · BIG / Toyota Woven City · CNU 15-minute city",
       font=F_TINY, fill=DIM)
d.text((RX, H - 58), "PLAN v1.0  ·  2026-12-17  ·  以现有 33 栋建筑与 16 条公交/地铁站坐标为准，不移动既有 NPC / 站点",
       font=F_TINY, fill=DIM)

os.makedirs(DESIGN, exist_ok=True)
img.save(os.path.join(DESIGN, "city-map-masterplan.png"), optimize=True)

# --------------------------------------------------------------------------
# 用地表 CSV
# --------------------------------------------------------------------------
with open(os.path.join(DESIGN, "city-map-cells.csv"), "w", newline="", encoding="utf-8-sig") as fh:
    w = csv.writer(fh)
    w.writerow(["cell_x", "cell_z", "x0", "x1", "z0", "z1", "zone_code", "zone_name", "existing_buildings",
                "proposed"])
    for cz in range(-8, 8):
        for cx in range(-8, 8):
            zk = zone_of(cx, cz)
            exist = EXIST_BY_CELL.get((cx, cz), "")
            prop = "；".join(PROP_BY_CELL.get((cx, cz), []))
            w.writerow([cx, cz, cx * 128, cx * 128 + 127, cz * 128, cz * 128 + 127, zk, ZONES[zk]["name"],
                        exist, prop])

print("saved", os.path.join(DESIGN, "city-map-masterplan.png"))
