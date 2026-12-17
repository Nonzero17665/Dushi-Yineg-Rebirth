# -*- coding: utf-8 -*-
"""学园都市 · 湾岸都心 — 城市总体规划 v2 概念图生成脚本。

设计取向：现代滨海都市地图（浅色制图风）：
  · 澄湾 + 澄川的水系、中央公园 + 滨海公园的蓝绿网络
  · 环海高速 + 4 条城市干道 + 次干路 / 支路路网的三级道路
  · 9 个功能片区（按真实城市密度梯度，不是均质网格）
  · 3 条地铁 + 1 条滨海观光电车；12 个地标

输出： design/city-map-v2-concept.png
"""
import math
import os
import random

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DESIGN = os.path.join(ROOT, "design")

# ---------------------------------------------------------------------------
# 画布
# ---------------------------------------------------------------------------
W, H = 3360, 2050
MAP_X, MAP_Y, SZ = 82, 196, 1760
N = 2048                      # 制图栅格：1 px = 1 格
SCALE = SZ / float(N)

BG = (247, 244, 237)
PAPER = (252, 250, 245)
INK = (24, 34, 43)
SUB = (90, 102, 112)
MUTED = (140, 148, 154)
RULE = (216, 210, 198)
ACCENT = (13, 122, 138)
PARK = (196, 225, 178)
PARK_DARK = (150, 196, 134)
WATER = (168, 207, 228)
WATER_DEEP = (132, 183, 210)
BEACH = (238, 224, 190)

FONT_DIR = "C:/Windows/Fonts/"


def F(weight, size):
    return ImageFont.truetype(FONT_DIR + ("msyhbd.ttf" if weight == "b" else "msyh.ttc"), size)


# ---------------------------------------------------------------------------
# 地理数据
# ---------------------------------------------------------------------------
SHORE = [(-1024, 870), (-900, 842), (-800, 818), (-700, 795), (-600, 774), (-500, 754),
         (-400, 736), (-300, 718), (-200, 700), (-100, 686), (0, 678), (100, 682),
         (200, 694), (300, 712), (400, 738), (500, 770), (580, 802), (640, 836),
         (720, 868), (800, 896), (900, 930), (1000, 968), (1024, 980)]


def shore_x(z):
    return float(np.interp(z, [p[0] for p in SHORE], [p[1] for p in SHORE]))


RIVER = [(-1024, 470), (-900, 495), (-800, 518), (-700, 542), (-600, 562), (-500, 580),
         (-410, 592), (-330, 602), (-250, 620), (-160, 646), (-60, 668), (40, 684),
         (160, 694), (290, 698), (420, 700), (540, 692), (640, 678), (730, 664),
         (790, 650), (850, 640), (900, 632)]

DISTRICTS = {
    "cbd": dict(name="云湾 CBD", en="CLOUD BAY CBD", color=(255, 229, 207),
                rect=(300, -340, 760, 300), local=84, step=36, w=(22, 32), h=(18, 28), dens=0.98,
                desc="总部楼群 · 云塔 · 金融 · 酒店"),
    "culture": dict(name="中央公园 · 文化区", en="CENTRAL PARK & CULTURE", color=(241, 240, 205),
                    rect=(-360, -340, 300, 140), local=94, step=46, w=(24, 42), h=(20, 30), dens=0.68,
                    desc="中央公园 · 图书馆 · 博物馆 · 大剧院"),
    "station": dict(name="中央车站 · 枢纽新城", en="CENTRAL STATION TOD", color=(225, 236, 249),
                    rect=(-360, -1024, 760, -340), local=88, step=42, w=(24, 38), h=(18, 30), dens=0.90,
                    desc="高铁站 · 地铁枢纽 · 站前商业 · 写字楼"),
    "univ": dict(name="学园城 · 大学城", en="ACADEMY UNIVERSITY", color=(237, 228, 247),
                 rect=(-1024, -1024, -360, -340), local=100, step=56, w=(30, 58), h=(20, 32), dens=0.68,
                 desc="大学 · 学院 · 宿舍 · 体育场 · 学生街"),
    "tech": dict(name="光子谷 · 科创园", en="PHOTON VALLEY", color=(220, 241, 234),
                 rect=(-1024, -340, -360, 120), local=88, step=44, w=(24, 40), h=(16, 28), dens=0.86,
                 desc="研究所 · 孵化器 · 数据中心 · 中试基地"),
    "old": dict(name="河埠 · 老城", en="RIVERPORT OLD TOWN", color=(248, 227, 214),
                rect=(-1024, 120, 300, 600), local=54, step=24, w=(11, 20), h=(9, 15), dens=0.95,
                desc="历史街区 · 老街夜市 · 钟楼 · 河埠码头"),
    "res": dict(name="梧桐里 · 居住新城", en="WUTONG RESIDENTIAL", color=(244, 239, 210),
                rect=(-1024, 600, 300, 1024), local=94, step=42, w=(22, 34), h=(12, 20), dens=0.90,
                desc="公寓 · 社区中心 · 学校 · 社区公园"),
    "wf": dict(name="星海 · 滨海休闲区", en="STARSEA WATERFRONT", color=(219, 238, 246),
               rect=(300, 300, 760, 660), local=86, step=44, w=(20, 34), h=(14, 24), dens=0.62,
               desc="会展 · 大剧院 · 滨海公园 · 摩天轮 · 游艇码头"),
    "port": dict(name="潮汐湾 · 港区", en="TIDE BAY PORT", color=(232, 230, 224),
                 rect=(300, 660, 1024, 1024), local=104, step=58, w=(34, 58), h=(20, 30), dens=0.80,
                 desc="集装箱码头 · 灯塔 · 保税物流 · 海员市场"),
}

# 地标 12 景
LANDMARKS = [
    (1, "云塔 · 观景台", "云湾CBD", 656, -68),
    (2, "中央车站 · 站前广场", "station", 252, -668),
    (3, "中央公园 · 市民广场", "culture", -100, -110),
    (4, "学园都市大学", "univ", -728, -620),
    (5, "市立图书馆 · 博物馆", "culture", 224, -140),
    (6, "滨海大剧院", "wf", 396, 382),
    (7, "国际会展中心", "wf", 556, 474),
    (8, "学园都市体育馆", "univ", -790, -500),
    (9, "星海摩天轮 · 游艇码头", "wf", 682, 388),
    (10, "河埠老街 · 钟楼", "old", -536, 444),
    (11, "潮汐灯塔 · 港区", "port", 812, 872),
    (12, "学园之门 · 钟楼", "univ", -360, -300),
]
# 注：第 12 景在学园大道/大学城边界；第 11 景在地图东南港区。

# 封面：标题、每区一句话等见右栏。

# ---------------------------------------------------------------------------
# 工具
# ---------------------------------------------------------------------------
def p2(wx, wz):
    return (wx + 1024, wz + 1024)


def p(wx, wz):
    return (MAP_X + (wx + 1024) * SCALE, MAP_Y + (wz + 1024) * SCALE)


def rounded_rect_path(x0, z0, x1, z1, r, steps=10):
    pts = []
    corners = [(x1 - r, z0 + r, -90, 0), (x1 - r, z1 - r, 0, 90),
               (x0 + r, z1 - r, 90, 180), (x0 + r, z0 + r, 180, 270)]
    for cx, cz, a0, a1 in corners:
        for i in range(steps + 1):
            a = math.radians(a0 + (a1 - a0) * i / steps)
            pts.append((cx + math.cos(a) * r, cz + math.sin(a) * r))
    pts.append(pts[0])
    return pts


def draw_mask_line(mask_img, pts, width):
    d = ImageDraw.Draw(mask_img)
    pp = [p2(x, z) for x, z in pts]
    d.line(pp, fill=255, width=width, joint="curve")
    for q in (pp[0], pp[-1]):
        d.ellipse([q[0] - width / 2, q[1] - width / 2, q[0] + width / 2, q[1] + width / 2], fill=255)


def smooth_line(points, subdiv=8):
    """Catmull-Rom 平滑一条折线（2D）。"""
    pts = [points[0]] + list(points) + [points[-1]]
    out = []
    for i in range(1, len(pts) - 2):
        p0, p1, p2, p3 = pts[i - 1], pts[i], pts[i + 1], pts[i + 2]
        for j in range(subdiv):
            t = j / subdiv
            t2, t3 = t * t, t * t * t
            x = 0.5 * ((2 * p1[0]) + (-p0[0] + p2[0]) * t + (2 * p0[0] - 5 * p1[0] + 4 * p2[0] - p3[0]) * t2
                       + (-p0[0] + 3 * p1[0] - 3 * p2[0] + p3[0]) * t3)
            z = 0.5 * ((2 * p1[1]) + (-p0[1] + p2[1]) * t + (2 * p0[1] - 5 * p1[1] + 4 * p2[1] - p3[1]) * t2
                       + (-p0[1] + 3 * p1[1] - 3 * p2[1] + p3[1]) * t3)
            out.append((x, z))
    out.append(points[-1])
    return out


# ---------------------------------------------------------------------------
# 1) 底图：片区色块
# ---------------------------------------------------------------------------
base = Image.new("RGB", (N, N), (244, 240, 231))
d = ImageDraw.Draw(base)
for key, dis in DISTRICTS.items():
    x0, z0, x1, z1 = dis["rect"]
    d.rectangle([p2(x0, z0), p2(x1 - 1, z1 - 1)], fill=dis["color"])

# 海岸带（沙滩细边）
rng = random.Random(7)
zs = list(range(-1024, 1025, 8))
shore_pts = [(shore_x(z), z) for z in zs]

# ---------------------------------------------------------------------------
# 2) 公园 / 蓝绿
# ---------------------------------------------------------------------------
park_mask = Image.new("L", (N, N), 0)
pd = ImageDraw.Draw(park_mask)

# 河的绿岸（宽 84；中间会被水面覆盖）
river_sm = smooth_line(RIVER, 6)
draw_mask_line(park_mask, river_sm, 86)

# 中央公园
park_rect = rounded_rect_path(-340, -260, 140, 40, 34)
pd.polygon([p2(x, z) for x, z in park_rect], fill=255)

# 滨海公园带（shore-80 .. shore-16, z 120..660）
band_inner = [(shore_x(z) - 84, z) for z in range(120, 661, 12)]
band_outer = [(shore_x(z) - 14, z) for z in range(660, 119, -12)]
pd.polygon([p2(x, z) for x, z in band_inner + band_outer], fill=255)

# 大学城草坪 / 体育场绿
for rect, r in [((-800, -800, -520, -640), 26), ((-880, -560, -700, -400), 22)]:
    pd.polygon([p2(x, z) for x, z in rounded_rect_path(*rect, r)], fill=255)

# 光子谷绿轴
pd.polygon([p2(x, z) for x, z in rounded_rect_path(-760, -260, -460, -190, 16)], fill=255)

# 居住区公园
for rect, r in [((-310, 840, -120, 960), 22), ((-700, 880, -600, 960), 16), ((150, 700, 250, 800), 16)]:
    pd.polygon([p2(x, z) for x, z in rounded_rect_path(*rect, r)], fill=255)

# 中央公园里的小湖
POND = (18, 92)  # 半径
pond_c = (-120, -130)

# ---------------------------------------------------------------------------
# 3) 水面：澄湾 + 澄川 + 公园湖
# ---------------------------------------------------------------------------
water_mask = Image.new("L", (N, N), 0)
wd = ImageDraw.Draw(water_mask)
bay_poly = [(shore_x(z), z) for z in range(-1024, 1025, 10)] + [(1024, 1024), (1024, -1024)]
wd.polygon([p2(x, z) for x, z in bay_poly], fill=255)
draw_mask_line(water_mask, river_sm, 46)
# 湖
lake_pts = [(pond_c[0] + math.cos(a) * POND[0] * (1 + 0.12 * math.sin(3 * a + 1)),
             pond_c[1] + math.sin(a) * POND[1] * (1 + 0.1 * math.cos(2 * a))) for a in
            [i * math.pi / 36 for i in range(72)]]
wd.polygon([p2(x, z) for x, z in lake_pts], fill=255)

# 小岛（月牙岛，纯公园，人工岛）
ISLAND = (860, -260, 46, 74)  # cx, cz, rx, rz
wd.ellipse([p2(ISLAND[0] - ISLAND[2], ISLAND[1] - ISLAND[3]),
            p2(ISLAND[0] + ISLAND[2], ISLAND[1] + ISLAND[3])], fill=0)

# 组合掩码
park_arr = np.array(park_mask) > 0
water_arr = np.array(water_mask) > 0
island_arr = np.zeros_like(water_arr)
island_mask = Image.new("L", (N, N), 0)
ImageDraw.Draw(island_mask).ellipse(
    [p2(ISLAND[0] - ISLAND[2], ISLAND[1] - ISLAND[3]), p2(ISLAND[0] + ISLAND[2], ISLAND[1] + ISLAND[3])], fill=255)
island_arr = np.array(island_mask) > 0
park_arr = park_arr & (~island_arr)
water_arr = water_arr & (~island_arr)

# 上色
arr = np.array(base).copy()
arr[park_arr] = PARK
arr[island_arr] = PARK
arr[water_arr] = WATER
# 岛边绿带
base = Image.fromarray(arr)
d = ImageDraw.Draw(base)

# 海岸描边（浅深海线）
d.line([p2(shore_x(z), z) for z in zs], fill=WATER_DEEP, width=3)
# 河岸线
for w1, w2, col in [(46, 0, None)]:
    pass

# ---------------------------------------------------------------------------
# 4) 道路几何
# ---------------------------------------------------------------------------
ARTERIALS = [
    ("中央大道", [(190, -1024), (190, 1024)], 22),
    ("学园大道", [(-1024, -300), (700, -300)], 24),
    ("迎宾大道", [(110, -650), (200, -540), (320, -420), (430, -290), (510, -160), (570, -50), (600, 20)], 20),
    ("东城大道", [(450, -1024), (450, 1024)], 20),
    ("西城大道", [(-620, -1024), (-620, 1024)], 20),
    ("滨海大道", [(shore_x(z) - 100, z) for z in range(-760, 861, 40)], 20),
    ("梧桐大道", [(-1024, 800), (760, 800)], 20),
    ("创智大道", [(-1024, 100), (-350, 100)], 18),
]

COLLECTORS = [
    rounded_rect_path(-360, -290, 170, 70, 30),
    # 学园城
    [(-860, -1024), (-860, -340)], [(-540, -1024), (-540, -340)],
    [(-1024, -850), (-360, -850)], [(-1024, -620), (-360, -620)],
    # 中央车站
    [(-100, -1024), (-100, -340)], [(300, -1024), (300, -340)],
    [(-360, -840), (760, -840)], [(-360, -520), (760, -520)],
    # 光子谷
    [(-860, -340), (-860, 120)], [(-540, -340), (-540, 120)], [(-1024, -160), (-360, -160)],
    # CBD
    [(560, -340), (560, 300)], [(300, -130), (678, -130)], [(300, 130), (690, 130)], [(300, 260), (700, 260)],
    # 滨海
    [(360, 300), (360, 660)], [(600, 300), (600, 660)],
    [(300, 430), (770, 430)], [(300, 560), (770, 560)],
    # 居住
    [(-820, 600), (-820, 1024)], [(-500, 600), (-500, 1024)], [(-200, 600), (-200, 1024)],
    [(60, 600), (60, 1024)], [(-1024, 940), (300, 940)],
    # 老城
    [(-860, 120), (-860, 600)], [(-580, 120), (-580, 600)], [(-1024, 360), (-240, 360)],
    # 港区
    [(560, 660), (560, 1024)], [(720, 660), (720, 1024)],
    [(300, 760), (1024, 760)], [(300, 940), (1024, 940)],
]

RING = rounded_rect_path(-930, -930, 930, 930, 170)

# local streets
local_mask = Image.new("L", (N, N), 0)
ld = ImageDraw.Draw(local_mask)
for key, dis in DISTRICTS.items():
    x0, z0, x1, z1 = dis["rect"]
    sp = dis["local"]
    # 水平 / 垂直
    for z in range(z0 + sp // 2, z1, sp):
        ld.line([p2(x0, z), p2(x1, z)], fill=255, width=5)
    for x in range(x0 + sp // 2, x1, sp):
        ld.line([p2(x, z0), p2(x, z1)], fill=255, width=5)
local_arr = (np.array(local_mask) > 0)
valid_ground = (~water_arr) & (~park_arr)
local_arr = local_arr & valid_ground

main_road_mask = Image.new("L", (N, N), 0)
md = ImageDraw.Draw(main_road_mask)
for pts in COLLECTORS:
    draw_mask_line(main_road_mask, pts, 15)
for _, pts, w in ARTERIALS:
    draw_mask_line(main_road_mask, smooth_line(pts, 6), w + 2)
draw_mask_line(main_road_mask, RING, 34)
main_arr = (np.array(main_road_mask) > 0)
road_all = Image.fromarray(((local_arr | main_arr) * 255).astype("uint8"))
road_dil = np.array(road_all.filter(ImageFilter.MaxFilter(9))) > 0
buildable = valid_ground & (~road_dil)

# ---------------------------------------------------------------------------
# 5) 建筑肌理（街区内的小矩形；浅灰，只做质感）
# ---------------------------------------------------------------------------
bld = Image.new("RGBA", (N, N), (0, 0, 0, 0))
bd = ImageDraw.Draw(bld)
rx, rz = np.meshgrid(np.arange(N), np.arange(N))
# 把 buildable 包装成可快速查的函数
buildable_bool = buildable

def ok_building(x0, z0, x1, z1):
    for x, z in ((x0, z0), (x1, z0), (x0, z1), (x1, z1), ((x0 + x1) // 2, (z0 + z1) // 2)):
        ix, iz = int(x + 1024), int(z + 1024)
        if ix < 0 or iz < 0 or ix >= N or iz >= N or not buildable_bool[iz, ix]:
            return False
    return True

buildings = []
for key, dis in DISTRICTS.items():
    x0, z0, x1, z1 = dis["rect"]
    step = dis["step"]
    rngd = random.Random(hash(key) & 0xFFFF)
    for gx in range(x0 + step // 2, x1 - 2, step):
        for gz in range(z0 + step // 2, z1 - 2, step):
            if rngd.random() > dis["dens"]:
                continue
            bw = rngd.randint(*dis["w"])
            bh = rngd.randint(*dis["h"])
            j = int(step * 0.32)
            bx = max(x0 + 2, min(x1 - bw - 2, gx + rngd.randint(-j, j) - bw // 2))
            bz = max(z0 + 2, min(z1 - bh - 2, gz + rngd.randint(-j, j) - bh // 2))
            if not ok_building(bx, bz, bx + bw, bz + bh):
                continue
            buildings.append((bx, bz, bx + bw, bz + bh))
            col = (120, 110, 98, 58 if key not in ("cbd", "station") else 86)
            bd.rectangle([p2(bx, bz), p2(bx + bw, bz + bh)], fill=col)
            if bw > 20 and bh > 14:
                edge = (92, 84, 74, 60)
                bd.rectangle([p2(bx, bz), p2(bx + bw, bz + bh)], outline=edge, width=1)
print("buildings:", len(buildings))
print("water %.1f%%  green %.1f%%" % (water_arr.mean() * 100, park_arr.mean() * 100))
base = base.convert("RGBA")
base.alpha_composite(bld)
base = base.convert("RGB")
d = ImageDraw.Draw(base)

# ---------------------------------------------------------------------------
# 6) 画道路（先支路、再次干路、再主干道、最后高速）
# ---------------------------------------------------------------------------
def paste_mask(mask_arr, color, dilate=0):
    global base
    m = Image.fromarray((mask_arr * 255).astype("uint8"))
    if dilate:
        m = m.filter(ImageFilter.MaxFilter(dilate))
    base.paste(Image.new("RGB", (N, N), color), (0, 0), m)


# 支路：先浅灰描边，再白色路面
local_dil = np.array(Image.fromarray((local_arr * 255).astype("uint8")).filter(ImageFilter.MaxFilter(5))) > 0
base.paste(Image.new("RGB", (N, N), (206, 198, 186)), (0, 0), Image.fromarray((local_dil * 255).astype("uint8")))
base.paste(Image.new("RGB", (N, N), (253, 251, 246)), (0, 0), Image.fromarray((local_arr * 255).astype("uint8")))
d = ImageDraw.Draw(base)

# 用图层化方式画主干路：casing 宽 +2、fill 宽
def road_layer(pts, width, casing_col, fill_col, smooth=False, casing_extra=4):
    if smooth:
        pts = smooth_line(pts, 6)
    pp = [p2(x, z) for x, z in pts]
    d.line(pp, fill=casing_col, width=width + casing_extra, joint="curve")
    d.line(pp, fill=fill_col, width=width, joint="curve")
    for q in (pp[0], pp[-1]):
        rr = (width + casing_extra) / 2
        d.ellipse([q[0] - rr, q[1] - rr, q[0] + rr, q[1] + rr], fill=casing_col)
        rr2 = width / 2
        d.ellipse([q[0] - rr2, q[1] - rr2, q[0] + rr2, q[1] + rr2], fill=fill_col)


for pts in COLLECTORS:
    road_layer(pts, 13, (196, 188, 174), (252, 250, 245), casing_extra=4)

for name, pts, w in ARTERIALS:
    road_layer(pts, w - 2, (172, 162, 146), (255, 255, 255), smooth=True, casing_extra=6)

# 环海高速（琥珀色）
road_layer(RING, 28, (156, 116, 46), (242, 184, 82), casing_extra=8)

# 桥的提示：跨水段上画白色栏杆虚线？先省略，待看效果。

# 滨水步道（画在滨海公园内侧的虚线）
for z in range(-760, 861, 40):
    pass

# ---------------------------------------------------------------------------
# 7) 缩放到主画布
# ---------------------------------------------------------------------------
map_final = base.resize((SZ, SZ), Image.LANCZOS)
# 暖色纸底 + 地图阴影
import numpy as np  # noqa: E402

canvas = Image.new("RGB", (W, H), BG)
cd = ImageDraw.Draw(canvas)
cd.rectangle([0, 0, W, 10], fill=ACCENT)
# 页眉
cd.text((82, 40), "学园都市", font=F("b", 54), fill=INK)
cd.text((82 + 254, 58), "湾岸都心 · 城市总体规划", font=F("b", 38), fill=INK)
cd.text((84, 118), "ACADEMY CITY  ·  BAYFRONT MASTERPLAN  v3.0", font=F("b", 18), fill=ACCENT)
tag = "一湾三心 · 两环四轴 · 九区十二景"
cd.text((W - 82 - cd.textlength(tag, font=F("b", 30)), 58), tag, font=F("b", 30), fill=INK)
sub = "2048 × 2048 格  ·  现代滨海都市  ·  1 格 ≈ 1 米  ·  上北下南"
cd.text((W - 82 - cd.textlength(sub, font=F("", 20)), 108), sub, font=F("", 20), fill=SUB)
cd.line([82, 162, W - 82, 162], fill=RULE, width=2)

# 地图投影 + 外框
cd.rectangle([MAP_X - 2, MAP_Y - 2, MAP_X + SZ + 2, MAP_Y + SZ + 2], outline=(190, 184, 172), width=2)
canvas.paste(map_final, (MAP_X, MAP_Y))


def q(wx, wz):
    return (MAP_X + (wx + 1024) * SCALE, MAP_Y + (wz + 1024) * SCALE)


def dashed_path(pts, color, width=3, dash=12, gap=9):
    """在最终画布上画虚线折线（pts 为世界坐标）。"""
    for i in range(len(pts) - 1):
        x0, y0 = q(*pts[i])
        x1, y1 = q(*pts[i + 1])
        dist = math.hypot(x1 - x0, y1 - y0)
        if dist < 1:
            continue
        ux, uy = (x1 - x0) / dist, (y1 - y0) / dist
        t = 0.0
        while t < dist:
            a, b = t, min(dist, t + dash)
            cd.line([(x0 + ux * a, y0 + uy * a), (x0 + ux * b, y0 + uy * b)], fill=color, width=width)
            t += dash + gap


# 翡翠绿环（P4 已落地：16 格宽绿道 + 4 格步道，按 v3 蓝图实际折线绘制）
GREENWAY = [(-330, -230), (-410, -275), (-480, -345), (-530, -430), (-560, -530), (-560, -640),
            (-630, -680), (-690, -625), (-745, -550), (-735, -475), (-710, -380), (-680, -270),
            (-675, -225), (-550, -225), (-580, -160), (-630, -60), (-640, 100), (-628, 300),
            (-612, 460), (-612, 540), (-640, 610), (-640, 800), (-650, 860), (-640, 895),
            (-560, 900), (-400, 910), (-300, 915), (-170, 935), (60, 915), (150, 860),
            (180, 810), (250, 780), (350, 750), (446, 735), (450, 665), (520, 652),
            (620, 650), (700, 630), (760, 622), (777, 620), (760, 560), (722, 440),
            (697, 350), (684, 200), (480, 118), (380, 100), (280, 80), (190, 50), (140, 0)]
dashed_path(smooth_line(GREENWAY, 8), (92, 158, 96), width=3, dash=10, gap=8)


# ---------------------------------------------------------------------------
# 8) 地铁 / 有轨电车
# ---------------------------------------------------------------------------
M1 = ("M1 学园线", (228, 87, 86),
      [(150, -620), (60, -300), (-100, -110), (480, -80), (600, 300), (450, 520), (600, 830)])
M2 = ("M2 中央线", (58, 111, 176),
      [(-640, -880), (-620, -650), (150, -620), (190, -300), (190, 60), (0, 600), (60, 800), (60, 980)])
M3 = ("M3 湾环线", (63, 157, 107),
      [(150, -620), (-620, -650), (-600, -80), (-420, 360), (-420, 800), (60, 800), (600, 830),
       (450, 520), (600, 300), (480, -80), (150, -620)])
T1 = ("T1 滨海观光电车", (222, 160, 40),
      [(642, 150), (600, 300), (630, 420), (450, 520), (560, 640), (600, 830)])


def draw_transit(line, width=5, dash=False):
    name, color, pts = line
    pp = [q(x, z) for x, z in pts]
    cd.line(pp, fill=(255, 255, 255), width=width + 6, joint="curve")
    cd.line(pp, fill=color, width=width, joint="curve")
    for x, z in pts:
        sx, sy = q(x, z)
        cd.ellipse([sx - 7, sy - 7, sx + 7, sy + 7], fill=(255, 255, 255), outline=color, width=3)


for line in (T1, M3, M2, M1):
    draw_transit(line)

# 换乘大站（中央车站、学园城、梧桐里、潮汐湾、星海广场、云湾CBD、国际会展、学园城等）
TRANSFERS = [(150, -620), (-620, -650), (60, 800), (600, 830), (600, 300), (480, -80), (450, 520)]
for x, z in TRANSFERS:
    sx, sy = q(x, z)
    cd.ellipse([sx - 10, sy - 10, sx + 10, sy + 10], fill=(255, 255, 255), outline=INK, width=3)
    cd.ellipse([sx - 3, sy - 3, sx + 3, sy + 3], fill=INK)

# 站名（关键的几个）
STATION_LABELS = [
    ("中央车站", 150, -620, 0, 22),
    ("学园城", -620, -650, 0, 22),
    ("光子谷", -600, -80, -6, 22),
    ("河埠", -420, 360, -4, 22),
    ("梧桐里", 60, 800, 0, 22),
    ("潮汐湾", 600, 830, 0, 22),
    ("国际会展", 450, 520, 0, 22),
    ("星海广场", 600, 300, 0, 22),
    ("云湾站", 480, -80, 0, 22),
    ("中央公园", -100, -110, 0, 22),
    ("市民中心", 60, -300, 0, -18),
    ("学园城北", -640, -880, 0, -18),
    ("南城", 60, 980, 0, 20),
]
for name, x, z, dx, dy in STATION_LABELS:
    sx, sy = q(x, z)
    f = F("b", 15)
    tw = cd.textlength(name, font=f)
    cd.text((sx + dx - tw / 2 + 2, sy + dy + 1), name, font=f, fill=(255, 255, 255))
    cd.text((sx + dx - tw / 2, sy + dy), name, font=f, fill=(42, 48, 56))

# ---------------------------------------------------------------------------
# 9) 地标图钉
# ---------------------------------------------------------------------------
for num, name, zone, wx, wz in LANDMARKS:
    sx, sy = q(wx, wz)
    r = 15
    cd.ellipse([sx - r - 2, sy - r - 2, sx + r + 2, sy + r + 2], fill=(255, 255, 255))
    cd.ellipse([sx - r, sy - r, sx + r, sy + r], fill=ACCENT)
    cd.text((sx, sy - 1), str(num), font=F("b", 17), fill=(255, 255, 255), anchor="mm")

# P4 天际线副塔：13 晨星塔 / 14 曜日塔 / 15 叠翠塔
P4_TOWERS = [
    (13, "晨星塔", 404, -158),
    (14, "曜日塔", 488, 182),
    (15, "叠翠塔", 486, 318),
]
for num, name, wx, wz in P4_TOWERS:
    sx, sy = q(wx, wz)
    r = 13
    col = (214, 104, 58)
    cd.ellipse([sx - r - 2, sy - r - 2, sx + r + 2, sy + r + 2], fill=(255, 255, 255))
    cd.ellipse([sx - r, sy - r, sx + r, sy + r], fill=col)
    cd.text((sx, sy - 1), str(num), font=F("b", 15), fill=(255, 255, 255), anchor="mm")

# ---------------------------------------------------------------------------
# 10) 片区名（深色粗体 + 白色描边）
# ---------------------------------------------------------------------------
DIST_LABELS = [
    ("云湾 CBD", "CLOUD BAY CBD", 545, -210, 31),
    ("中央公园 · 文化区", "CENTRAL PARK & CULTURE", -110, -208, 27),
    ("中央车站 · 枢纽新城", "CENTRAL STATION TOD", 440, -800, 28),
    ("学园城 · 大学城", "ACADEMY UNIVERSITY", -700, -800, 29),
    ("光子谷 · 科创园", "PHOTON VALLEY", -690, -70, 26),
    ("河埠 · 老城", "RIVERPORT OLD TOWN", -670, 250, 27),
    ("梧桐里 · 居住新城", "WUTONG RESIDENTIAL", -240, 880, 28),
    ("星海 · 滨海休闲区", "STARSEA WATERFRONT", 470, 610, 24),
    ("潮汐湾 · 港区", "TIDE BAY PORT", 760, 730, 26),
]
for zh, en, wx, wz, fs in DIST_LABELS:
    sx, sy = q(wx, wz)
    f = F("b", fs)
    tw = cd.textlength(zh, font=f)
    # 白色底衬：半透明圆角牌
    bw = tw + 26
    cd.rounded_rectangle([sx - bw / 2, sy - fs * 0.78, sx + bw / 2, sy + fs * 0.74], radius=8,
                         fill=(252, 250, 245), outline=(210, 203, 190), width=1)
    cd.text((sx - tw / 2, sy - fs * 0.72), zh, font=f, fill=INK)
    f2 = F("b", 12)
    tw2 = cd.textlength(en, font=f2)
    cd.text((sx - tw2 / 2, sy + fs * 0.36), en, font=f2, fill=SUB)

# 水体与道路名
def label_text(text, wx, wz, fs=18, color=(52, 86, 108), bold=True, anchor="mm"):
    sx, sy = q(wx, wz)
    f = F("b" if bold else "", fs)
    cd.text((sx, sy), text, font=f, fill=color, anchor=anchor)

label_text("澄    湾", 880, -520, 44, (72, 132, 164))
label_text("CHENG BAY", 880, -468, 16, (110, 160, 185))
label_text("澄  川", -250, 545, 24, (72, 132, 164))
label_text("学 园 大 道", -540, -300, 18, (72, 78, 84))
label_text("中 央 大 道", 190, 390, 17, (72, 78, 84))
label_text("梧 桐 大 道", -560, 800, 18, (72, 78, 84))
label_text("环 海 高 速", 972, -380, 17, (126, 92, 30))
label_text("滨 海 大 道", 706, 80, 16, (76, 82, 88))
label_text("迎 宾 大 道", 420, -380, 16, (76, 82, 88))
label_text("创 智 大 道", -700, 100, 16, (76, 82, 88))

# 码头 / 说明性小字
label_text("星海游艇码头", 690, 458, 13, (70, 108, 130), bold=True)
label_text("集装箱码头", 900, 820, 13, (70, 96, 108), bold=True)
label_text("月牙岛", 860, -260, 13, (52, 86, 60), bold=True)

# 指北针 + 比例尺
nx, ny = MAP_X + SZ - 54, MAP_Y + 56
cd.ellipse([nx - 30, ny - 30, nx + 30, ny + 30], fill=(255, 255, 255, 232), outline=INK, width=2)
cd.polygon([(nx, ny - 22), (nx - 8, ny + 8), (nx, ny + 2)], fill=ACCENT)
cd.polygon([(nx, ny - 22), (nx + 8, ny + 8), (nx, ny + 2)], fill=(150, 170, 178))
cd.text((nx, ny - 48), "N", font=F("b", 20), fill=INK, anchor="mm")

# 比例尺
barx, bary = MAP_X + 30, MAP_Y + SZ + 24
for i in range(4):
    cd.rectangle([barx + i * 160, bary, barx + (i + 1) * 160, bary + 8],
                 fill=INK if i % 2 == 0 else (255, 255, 255), outline=INK, width=1)
for i, lab in enumerate(["0", "256", "512", "768", "1024 格"]):
    cd.text((barx + i * 160, bary + 12), lab, font=F("", 13), fill=SUB, anchor="ma")
cd.text((barx + 700, bary - 4), "约 1 格 = 1 米  ·  整城 2048 格 ≈ 8 分钟跑动", font=F("", 14), fill=SUB)

# ---------------------------------------------------------------------------
# 11) 右侧信息栏
# ---------------------------------------------------------------------------
RX = 1900
RW = W - RX - 70
cd.text((RX, 44), "ACADEMY CITY  /  BAYFRONT MASTERPLAN", font=F("b", 17), fill=ACCENT)
cd.text((RX, 70), "学园都市 · 湾岸都心", font=F("b", 50), fill=INK)
cd.text((RX, 136), "一湾三心 · 两环四轴 · 九区十二景", font=F("b", 28), fill=ACCENT)
cd.text((RX, 180), "2048 × 2048 格 · 9 个功能片区 · 12 地标 · 3 条地铁 + 1 条观光电车", font=F("", 16), fill=SUB)
cd.line([RX, 214, RX + RW, 214], fill=RULE, width=2)

y = 230


def section(y, zh, en):
    cd.rounded_rectangle([RX, y + 4, RX + 4, y + 24], radius=2, fill=ACCENT)
    cd.text((RX + 14, y), zh, font=F("b", 22), fill=INK)
    tw = cd.textlength(zh, font=F("b", 22))
    cd.text((RX + 14 + tw + 12, y + 5), en, font=F("b", 13), fill=MUTED)
    cd.line([RX, y + 32, RX + RW, y + 32], fill=RULE, width=1)
    return y + 44


y = section(y, "一湾 · 三心 · 两环 · 四轴", "STRUCTURE")
structure = [
    ("一湾", "澄湾：东侧月牙形海湾。滨海公园 + 滨海大道 + 观光电车沿湾展开，岸线由陆入海。"),
    ("三心", "云湾 CBD（商务） · 中央车站（TOD 枢纽） · 学园城（大学 / 科创）。"),
    ("两环", "环海高速（含跨海段）＋ 翡翠绿环（中央公园—河流绿带—滨海公园慢行环）。"),
    ("四轴", "中央活力轴（N–S） · 学园大道（E–W） · 迎宾大道（斜轴） · 滨海大道（湾区弧线）。"),
]
for k, txt in structure:
    cd.text((RX, y), k, font=F("b", 17), fill=ACCENT)
    cd.text((RX + 54, y), txt, font=F("", 15), fill=(48, 58, 66))
    y += 25
y += 6

y = section(y, "九区", "NINE DISTRICTS")
for key, dis in DISTRICTS.items():
    cd.rounded_rectangle([RX, y + 3, RX + 18, y + 21], radius=4, fill=dis["color"], outline=(160, 154, 142), width=1)
    cd.text((RX + 30, y), dis["name"], font=F("b", 18), fill=INK)
    tw = cd.textlength(dis["name"], font=F("b", 18))
    cd.text((RX + 30 + tw + 10, y + 4), dis["en"], font=F("b", 11), fill=MUTED)
    cd.text((RX + 30, y + 21), dis["desc"], font=F("", 13), fill=SUB)
    y += 43
y += 4

y = section(y, "交通", "TRANSIT")
for nm, col, sub in [
    ("M1 学园线", (228, 87, 86), "中央车站 — 市民中心 — 中央公园 — 云湾 CBD — 星海广场 — 国际会展 — 潮汐湾"),
    ("M2 中央线", (58, 111, 176), "学园城北 — 学园城 — 中央车站 — 学园大道 — 中央公园南 — 河埠 — 梧桐里 — 南城"),
    ("M3 湾环线", (63, 157, 107), "中央车站 — 学园城 — 光子谷 — 河埠 — 梧桐里 — 潮汐湾 — 国际会展 — 星海广场 — 云湾 CBD"),
    ("T1 滨海观光电车", (222, 160, 40), "滨海公园北 — 星海广场 — 游艇码头 — 国际会展 — 渔人码头 — 潮汐湾"),
]:
    cd.line([RX, y + 9, RX + 34, y + 9], fill=col, width=5)
    cd.ellipse([RX + 12, y + 5, RX + 20, y + 13], fill=(255, 255, 255), outline=col, width=2)
    cd.text((RX + 44, y), nm, font=F("b", 16), fill=INK)
    cd.text((RX + 44, y + 19), sub, font=F("", 12), fill=SUB)
    y += 42
cd.text((RX, y), "另有：环海高速（跨海段）· 城际铁路（中央车站向北出城 / 规划机场支线）。", font=F("", 13), fill=SUB)
y += 28

y = section(y, "十二景", "TWELVE LANDMARKS")
for i, (num, name, zone, wx, wz) in enumerate(LANDMARKS):
    cx2 = RX + (i % 2) * (RW // 2)
    cy2 = y + (i // 2) * 27
    cd.ellipse([cx2, cy2 + 1, cx2 + 20, cy2 + 21], fill=ACCENT)
    cd.text((cx2 + 10, cy2 + 10), str(num), font=F("b", 12), fill=(255, 255, 255), anchor="mm")
    cd.text((cx2 + 27, cy2 + 2), name, font=F("", 16), fill=INK)
y += 6 * 27 + 12

# P4 新增一句话（不占十二景编号）
cd.text((RX, y), "P4 新增：晨星塔 13 · 曜日塔 14 · 叠翠塔 15 · 潮汐湾客运码头 · 港区岸桥", font=F("", 13), fill=SUB)
cd.text((RX, y + 19), "翡翠绿环 16 格 · 环城林带 68 格 · 88 个口袋公园 · 蓝绿空间 31.45%", font=F("", 13), fill=SUB)
y += 48

y = section(y, "参考要点（GitHub）", "WHAT WE BORROW")
items = [
    ("Arnis", "OSM 真实数据 → 路网分级 / 建筑轮廓与高度 / 用地；用「数据驱动」取代手摆坐标。"),
    ("MapGenerator", "分阶段生成：地形水系 → 高速 → 主干 → 街区 → 分区 → 绿地 → 标注。"),
    ("CyberWorld · CityGen", "城市噪声分区 + 三档建筑体量 + 手作模板拼装；高低楼混在同一条街。"),
    ("Strata City", "多层立体城市与换乘塔：垂直方向也是城市设计的一部分（远期）。"),
    ("minecraft-builder-skill", "蓝图 → 预览 → 校验 → 建设 → 复核 → 回滚；比例、街道家具与负空间。"),
    ("transit-map-generator", "线路 / 站点 / 换乘的图形规范：地铁图是城市地图的第二层语言。"),
]
for k, txt in items:
    cd.text((RX, y), k, font=F("b", 14), fill=ACCENT)
    cd.text((RX + 188, y), txt, font=F("", 13), fill=(48, 58, 66))
    y += 24
y += 8
cd.text((RX, y), "github.com/louis-e/arnis · TheAndreyZakharov/Cartopia · kuohsuanlo/CyberWorld · chengmarc/minecraft-citygen",
        font=F("", 12), fill=MUTED)
y += 18
cd.text((RX, y), "ProbableTrain/MapGenerator · enjolras15/strata-city · RacherMaykii/transit-map-generator · wzhaoMS/minecraft-builder-skill",
        font=F("", 12), fill=MUTED)
y += 20
cd.text((RX, y), "完整对标、数据格式与实施路线：design/city-map-v2-proposal.md", font=F("", 12), fill=SUB)

# 页脚
cd.line([RX, H - 70, RX + RW, H - 70], fill=RULE, width=1)
cd.text((RX, H - 58), "v3.0 P4 CONCEPT  ·  2026-12-17  ·  Academy City Bayfront Masterplan  ·  light cartographic style",
        font=F("", 13), fill=MUTED)

os.makedirs(DESIGN, exist_ok=True)
out = os.path.join(DESIGN, "city-map-v3-concept.png")
canvas.save(out, optimize=True)
print("saved", out, canvas.size)
