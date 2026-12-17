# -*- coding: utf-8 -*-
"""学园都市 · 湾岸都心 —— 生成 v3 世界生成蓝图（P4：绿环 / 生态林带 / 口袋公园 / 新建筑）。

输出（同时写入 mod 资源与 build 调试图）：
  src/main/resources/data/dushiyineng/city/bayfront_surface.bin.gz  2048×2048 地表类别（1 格 = 1 字节）
  src/main/resources/data/dushiyineng/city/bayfront_buildings.json  建筑放置表（模板 / 原点 / 类别）
  build/bayfront-blueprint-preview.png                              蓝图缩略图（校验用）

地表码（与 Java BayfrontPlan 保持一致）：
  0  城市铺地（浅灰混凝土）      1  水面（y63 水、y64 空气）
  2  公园草地                   3  沙滩
  4  老城铺地（石砖）            5  学园城铺地（平滑石头）
  6  CBD 铺地（磨制安山岩）       7  广场（磨制安山岩）
  8  人行道（平滑石头）           9  公园步道（土径）
  10 支路（灰色混凝土）          11 次干道（黑色混凝土）
  12 主干道（黑色混凝土）         13 环海高速（黑色混凝土）
  14 白色标线（白色混凝土）       15 黄色标线（黄色混凝土）
  16 桥面（下方仍是水）           17 桥栏（磨制安山岩，下方水）
  18 木栈道（深色橡木木板）       19 停车场（灰色混凝土）
  20 市民广场（平滑石英）         22 滨水步道（平滑石头）
"""
import gzip
import json
import math
import os
import random
import zlib

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "src", "main", "resources", "data", "dushiyineng", "city")
BUILD = os.path.join(ROOT, "build")
N = 2048
HALF = 1024
CELL = 128


def stable_hash(value) -> int:
    """跨进程稳定的哈希（替代 Python 进程随机化的内置 hash，蓝图必须可复现）。"""
    return zlib.crc32(repr(value).encode("utf-8")) & 0xFFFFFFFF

# ---------------------------------------------------------------------------
# 与 city_map_v2_concept.py 相同的地理骨架
# ---------------------------------------------------------------------------
SHORE = [(-1024, 870), (-900, 842), (-800, 818), (-700, 795), (-600, 774), (-500, 754),
         (-400, 736), (-300, 718), (-200, 700), (-100, 686), (0, 678), (100, 682),
         (200, 694), (300, 712), (400, 738), (500, 770), (580, 802), (640, 836),
         (720, 868), (800, 896), (900, 930), (1000, 968), (1024, 980)]
SHORE_Z = [p[0] for p in SHORE]
SHORE_X = [p[1] for p in SHORE]


def shore_x(z):
    return float(np.interp(z, SHORE_Z, SHORE_X))


RIVER = [(-1024, 470), (-900, 495), (-800, 518), (-700, 542), (-600, 562), (-500, 580),
         (-410, 592), (-330, 602), (-250, 620), (-160, 646), (-60, 668), (40, 684),
         (160, 694), (290, 698), (420, 700), (540, 692), (640, 678), (730, 664),
         (790, 650), (850, 640), (900, 632)]

# 片区：rect = (x0, z0, x1, z1)；local = 支路网间距；ground = 默认地面码；
# step / pool / margin 用于程序化建筑填充。
DISTRICTS = {
    "cbd": dict(name="云湾 CBD", rect=(300, -340, 760, 300), local=84, ground=6,
                step=26, margin=3, dens=0.90,
                pool=["tower_b", "tower_a", "office_a", "hotel", "office_b", "low_office",
                      "bank", "tower_a", "office_a", "office_b", "hotel"]),
    "culture": dict(name="中央公园 · 文化区", rect=(-360, -340, 300, 140), local=94, ground=0,
                    step=38, margin=3, dens=0.80,
                    pool=["civic_hall", "community_center", "library", "low_office", "civic_hall",
                          "community_center", "office_b"]),
    "station": dict(name="中央车站 · 枢纽新城", rect=(-360, -1024, 760, -340), local=88, ground=0,
                    step=26, margin=2, dens=0.90,
                    pool=["office_b", "hotel", "tower_a", "apartment_b", "low_office", "office_a",
                          "office_b", "apartment", "low_office", "tower_b"]),
    "univ": dict(name="学园城 · 大学城", rect=(-1024, -1024, -360, -340), local=100, ground=5,
                 step=32, margin=3, dens=0.80,
                 pool=["academy", "dormitory", "training_hall", "cafeteria", "library", "academy",
                       "dormitory", "training_hall", "apartment_b"]),
    "tech": dict(name="光子谷 · 科创园", rect=(-1024, -340, -360, 120), local=88, ground=0,
                 step=28, margin=2, dens=0.90,
                 pool=["institute", "office_b", "low_office", "workshop", "office_a", "institute",
                       "low_office", "office_b"]),
    "old": dict(name="河埠 · 老城", rect=(-1024, 120, 300, 600), local=54, ground=4,
                step=20, margin=1, dens=0.80,
                pool=["rowhouse", "rowhouse_b", "shop", "market", "corner_shop", "convenience",
                      "rowhouse", "rowhouse_b", "rowhouse", "shop", "rowhouse_b", "market",
                      "community_center", "clinic"]),
    "res": dict(name="梧桐里 · 居住新城", rect=(-1024, 600, 300, 1024), local=94, ground=0,
                step=26, margin=2, dens=0.90,
                pool=["apartment", "apartment_b", "apartment_c", "residential_block", "apartment",
                      "apartment_b", "apartment_c", "rowhouse", "rowhouse_b", "community_center",
                      "convenience", "shop", "clinic", "parking_garage", "apartment"]),
    "wf": dict(name="星海 · 滨海休闲区", rect=(300, 300, 760, 660), local=86, ground=22,
               step=30, margin=3, dens=0.80,
               pool=["hotel", "low_office", "civic_hall", "library", "community_center", "hotel",
                     "low_office", "apartment_b", "office_b"]),
    "port": dict(name="潮汐湾 · 港区", rect=(300, 660, 1024, 1024), local=104, ground=0,
                 step=36, margin=3, dens=0.85,
                 pool=["warehouse", "workshop", "warehouse", "warehouse", "workshop",
                       "construction_site", "power_station", "water_tower"]),
}
DISTRICT_ORDER = ["cbd", "culture", "station", "univ", "tech", "old", "res", "wf", "port"]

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
    # 公园环
    "PARK_RING",
    [(-860, -1024), (-860, -340)], [(-540, -1024), (-540, -340)],
    [(-1024, -850), (-360, -850)],
    [(-100, -1024), (-100, -340)], [(300, -1024), (300, -340)],
    [(-360, -840), (760, -840)], [(-360, -520), (760, -520)],
    [(-860, -340), (-860, 120)], [(-540, -340), (-540, 120)], [(-1024, -160), (-360, -160)],
    [(560, -340), (560, 300)], [(300, -130), (678, -130)], [(300, 130), (690, 130)], [(300, 260), (700, 260)],
    [(360, 300), (360, 660)], [(600, 300), (600, 660)],
    [(300, 430), (770, 430)], [(300, 560), (770, 560)],
    [(-820, 600), (-820, 1024)], [(-500, 600), (-500, 1024)], [(-200, 600), (-200, 1024)],
    [(60, 600), (60, 1024)], [(-1024, 940), (300, 940)],
    [(-860, 120), (-860, 600)], [(-580, 120), (-580, 600)], [(-1024, 360), (-240, 360)],
    [(560, 660), (560, 1024)], [(720, 660), (720, 1024)],
    [(300, 760), (1024, 760)], [(300, 940), (1024, 940)],
]

# 翡翠绿环（P4）：16 格宽的连续慢行绿道，闭合串联
#   中央公园 → 学园城草坪 → 体育场绿 → 光子谷绿轴 → 澄川绿岸 → 梧桐公园 →
#   滨海公园 → 云湾 CBD 绿廊 → 中央公园。
# 过澄川时贴着西城大道桥（x≈-620）过桥；桥面由路网生成，绿道在桥头两侧接回。
GREEN_RING = [
    (-330, -230), (-410, -275), (-480, -345), (-530, -430), (-560, -530), (-560, -640),
    (-630, -680), (-690, -625), (-745, -550),
    (-735, -475), (-710, -380), (-680, -270),
    (-675, -225), (-550, -225),
    (-580, -160), (-630, -60), (-640, 100), (-628, 300), (-612, 460), (-612, 540),
    (-625, 575), (-640, 610), (-640, 800), (-650, 860),
    (-640, 895), (-560, 900), (-400, 910), (-300, 915), (-170, 935), (60, 915),
    (150, 860), (180, 810), (250, 780), (350, 750), (446, 735),
    # 从东城大道桥（x=450）跨过澄川，再沿北岸接滨海绿道
    (450, 665), (520, 652), (620, 650),
    (640, 640), (670, 635), (700, 630), (730, 624), (755, 622), (777, 620),
]
GREEN_RING += [(shore_x(z) - 48, z) for z in range(620, 129, -30)]
GREEN_RING += [(480, 118), (380, 100), (280, 80), (190, 50), (140, 0)]

# 环城生态林带：环海高速外侧的连续林带（宽度 60，位于高速桥/人行道之外）。
OUTER_BELT_BOUNDS = (-984, -984, 984, 984, 186)
OUTER_BELT_WIDTH = 68

# 这些方块的 NBT 还没生成（下一步 citygen 补上）——先给出计划尺寸。
EXPECTED_SIZES = {
    "yunta": (32, 170, 32),
    "central_station": (64, 32, 64),
    "grand_theater": (48, 28, 48),
    "ferris_wheel": (48, 68, 48),
    "lighthouse": (34, 48, 34),
    "academy_gate": (20, 24, 44),
}


# ---------------------------------------------------------------------------
# 工具
# ---------------------------------------------------------------------------
def npx(x, z):
    return (x + HALF, z + HALF)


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


def smooth_line(points, subdiv=8):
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


def mask():
    return Image.new("L", (N, N), 0)


def draw_line(m, pts, width):
    d = ImageDraw.Draw(m)
    pp = [npx(x, z) for x, z in pts]
    d.line(pp, fill=255, width=width, joint="curve")
    for q in (pp[0], pp[-1]):
        d.ellipse([q[0] - width / 2, q[1] - width / 2, q[0] + width / 2, q[1] + width / 2], fill=255)


def draw_poly(m, pts):
    ImageDraw.Draw(m).polygon([npx(x, z) for x, z in pts], fill=255)


def draw_ellipse(m, cx, cz, rx, rz, outline=None, width=1):
    ImageDraw.Draw(m).ellipse([npx(cx - rx, cz - rz), npx(cx + rx, cz + rz)],
                              fill=None if outline else 255,
                              outline=outline, width=width)


def dashed(m, pts, width, dash=9, gap=8):
    """按世界坐标画虚线（用于标线）。"""
    d = ImageDraw.Draw(m)
    px = [npx(x, z) for x, z in pts]
    for i in range(len(px) - 1):
        x0, y0 = px[i]
        x1, y1 = px[i + 1]
        dist = math.hypot(x1 - x0, y1 - y0)
        if dist < 0.01:
            continue
        ux, uy = (x1 - x0) / dist, (y1 - y0) / dist
        t = 0.0
        while t < dist:
            a, b = t, min(dist, t + dash)
            d.line([(x0 + ux * a, y0 + uy * a), (x0 + ux * b, y0 + uy * b)], fill=255, width=width)
            t += dash + gap


def offset_path(pts, off):
    out = []
    n = len(pts)
    for i in range(n):
        x, z = pts[i]
        xa, za = pts[max(0, i - 1)]
        xb, zb = pts[min(n - 1, i + 1)]
        dx, dz = xb - xa, zb - za
        ln = math.hypot(dx, dz) or 1.0
        out.append((x - dz / ln * off, z + dx / ln * off))
    return out


# ---------------------------------------------------------------------------
# 1) 片区底色 + 分区表
# ---------------------------------------------------------------------------
surface = np.zeros((N, N), np.uint8)
zone = np.full((N, N), 255, np.uint8)
for zi, key in enumerate(DISTRICT_ORDER):
    x0, z0, x1, z1 = DISTRICTS[key]["rect"]
    ix0, iz0, ix1, iz1 = x0 + HALF, z0 + HALF, x1 + HALF, z1 + HALF
    surface[iz0:iz1, ix0:ix1] = DISTRICTS[key]["ground"]
    zone[iz0:iz1, ix0:ix1] = zi

# ---------------------------------------------------------------------------
# 2) 公园 / 水面 / 沙滩
# ---------------------------------------------------------------------------
park_mask = mask()
# 澄川两岸绿带
river_sm = smooth_line(RIVER, 6)
draw_line(park_mask, river_sm, 124)
# 中央公园
draw_poly(park_mask, rounded_rect_path(-340, -260, 140, 40, 34))
# 滨海公园带
band_inner = [(shore_x(z) - 84, z) for z in range(120, 661, 12)]
band_outer = [(shore_x(z) - 14, z) for z in range(660, 119, -12)]
draw_poly(park_mask, band_inner + band_outer)
# 学园城草坪、体育场绿地
for rect, r in [((-800, -800, -520, -640), 26), ((-880, -560, -700, -400), 22)]:
    draw_poly(park_mask, rounded_rect_path(*rect, r))
# 光子谷绿轴
draw_poly(park_mask, rounded_rect_path(-760, -260, -460, -190, 16))
# 居住区公园
for rect, r in [((-310, 840, -120, 960), 22), ((-700, 880, -600, 960), 16), ((150, 700, 250, 800), 16)]:
    draw_poly(park_mask, rounded_rect_path(*rect, r))
# 环城生态林带：高速外侧连续 60 格林带，作为城市与郊野的边界；东侧会被澄湾水面切断。
draw_line(park_mask, rounded_rect_path(*OUTER_BELT_BOUNDS), OUTER_BELT_WIDTH)
# 翡翠绿环：16 格宽的连续绿道（步道在后面的 path_mask 中再叠 4 格）。
draw_line(park_mask, GREEN_RING, 16)

water_mask = mask()
bay = [(shore_x(z), z) for z in range(-1024, 1025, 10)] + [(1024, 1024), (1024, -1024)]
draw_poly(water_mask, bay)
draw_line(water_mask, river_sm, 46)
POND = (18, 92)
pond_c = (-120, -130)
lake_pts = [(pond_c[0] + math.cos(a) * POND[0] * (1 + 0.12 * math.sin(3 * a + 1)),
             pond_c[1] + math.sin(a) * POND[1] * (1 + 0.1 * math.cos(2 * a)))
            for a in [i * math.pi / 36 for i in range(72)]]
draw_poly(water_mask, lake_pts)
# 月牙岛（水面里的公园岛）
ISLAND = (860, -260, 46, 74)
im = mask()
draw_ellipse(im, ISLAND[0], ISLAND[1], ISLAND[2], ISLAND[3])
island = np.array(im) > 0
water_mask_img = water_mask.copy()
ImageDraw.Draw(water_mask_img).ellipse(
    [npx(ISLAND[0] - ISLAND[2], ISLAND[1] - ISLAND[3]),
     npx(ISLAND[0] + ISLAND[2], ISLAND[1] + ISLAND[3])], fill=0)
water = np.array(water_mask_img) > 0
park = (np.array(park_mask) > 0) | island
park &= ~water

# 沙滩：滨海公园与海之间留一条细沙带
sand = np.zeros((N, N), bool)
for z in range(-1024, 1024):
    zz = z + HALF
    a = int(shore_x(z) - 12) + HALF
    b = int(shore_x(z) - 2) + HALF
    a, b = max(0, a), min(N, b)
    if b > a:
        sand[zz, a:b] = True
sand &= ~water & ~park

surface[park] = 2
surface[water] = 1
surface[sand] = 3

# ---------------------------------------------------------------------------
# 3) 公园步道 / 广场
# ---------------------------------------------------------------------------
path_mask = mask()
# 中央公园：环湖 + 十字步道
draw_ellipse(path_mask, -120, -130, 150, 104, outline=255, width=6)
draw_ellipse(path_mask, -120, -130, 70, 48, outline=255, width=5)
draw_line(path_mask, [(-330, -110), (130, -110)], 5)
draw_line(path_mask, [(-100, -250), (-100, 30)], 5)
# 滨海公园：一条沿海步道
draw_line(path_mask, [(shore_x(z) - 48, z) for z in range(122, 660, 12)], 5)
# 滨河步道（北岸）
draw_line(path_mask, [(x, z - 40) for x, z in river_sm[::4] if -840 <= x <= 240], 4)
# 学园城两条林荫道
draw_line(path_mask, [(-800, -600), (-520, -600)], 4)
draw_line(path_mask, [(-620, -800), (-620, -400)], 4)
# 翡翠绿环的 4 格慢行路径（与 16 格绿带同线；被水/路面打断处由桥面或街道接续）
draw_line(path_mask, GREEN_RING, 4)
paths = np.array(path_mask) > 0
paths &= park
surface[paths] = 9

# 市民广场（中央公园北侧，学园大道南）
plaza_mask = mask()
draw_ellipse(plaza_mask, -100, -232, 60, 20)
# 云塔广场：目标塔脚周围（最终塔位置可能微调，这里先给一块圆形广场）
draw_ellipse(plaza_mask, 600, 0, 58, 58)
plazas = np.array(plaza_mask) > 0
plazas &= ~water
surface[plazas] = 7
# 中央公园内广场不种树
park &= ~plazas

# ---------------------------------------------------------------------------
# 4) 道路
# ---------------------------------------------------------------------------
road_class = np.zeros((N, N), np.uint8)

# 支路（每区一套局部网格）
local_mask = mask()
ld = ImageDraw.Draw(local_mask)
for key in DISTRICT_ORDER:
    d = DISTRICTS[key]
    x0, z0, x1, z1 = d["rect"]
    sp = d["local"]
    for z in range(z0 + sp // 2, z1, sp):
        ld.line([npx(x0, z), npx(x1, z)], fill=255, width=5)
    for x in range(x0 + sp // 2, x1, sp):
        ld.line([npx(x, z0), npx(x, z1)], fill=255, width=5)
local_arr = (np.array(local_mask) > 0)
# 支路只在可建的街坊里走：不切公园、不横穿水面（跨水只留主干道大桥）。
local_arr &= ~(water | park | plazas)
road_class[local_arr] = 10

coll_mask = mask()
for pts in COLLECTORS:
    if pts == "PARK_RING":
        pts = rounded_rect_path(-360, -290, 170, 70, 30)
    draw_line(coll_mask, pts, 15)
road_class[np.array(coll_mask) > 0] = 11

art_mask = mask()
for name, pts, w in ARTERIALS:
    draw_line(art_mask, smooth_line(pts, 6), w)
road_class[np.array(art_mask) > 0] = 12

ring_mask = mask()
ring_pts = rounded_rect_path(-930, -930, 930, 930, 170)
draw_line(ring_mask, ring_pts, 30)
road_class[np.array(ring_mask) > 0] = 13

road_bool = road_class > 0

# 人行道：路面外扩 4 格（过水则变成桥栏）
dil = np.array(Image.fromarray((road_bool * 255).astype(np.uint8)).filter(ImageFilter.MaxFilter(9))) > 0
sidewalk = dil & ~road_bool
# 水上的路是桥面；水上的 sidewalk 是桥栏
surface[road_bool & ~water] = road_class[road_bool & ~water]
surface[road_bool & water] = 16
surface[sidewalk & ~water] = 8
surface[sidewalk & water] = 17

# 标线
paint_w = mask()
paint_y = mask()
for name, pts, w in ARTERIALS:
    sp = smooth_line(pts, 6)
    dashed(paint_y, sp, 2, dash=8, gap=9)
    if w >= 20:
        for off in (-5, 5):
            dashed(paint_w, offset_path(sp, off), 1, dash=6, gap=10)
# 环海高速：黄中线，白车道线
dashed(paint_y, ring_pts, 2, dash=9, gap=10)
for off in (-8, 8):
    dashed(paint_w, offset_path(ring_pts, off), 1, dash=6, gap=10)
# 次干道：白色虚线中线
for pts in COLLECTORS:
    if pts == "PARK_RING":
        pts = rounded_rect_path(-360, -290, 170, 70, 30)
    dashed(paint_w, smooth_line(pts, 4), 1, dash=5, gap=10)
py = np.array(paint_y) > 0
pw = np.array(paint_w) > 0
surface[py & road_bool] = 15
surface[pw & road_bool & ~py] = 14

# 桥栏：与水相邻的桥面外沿（简单用 sidewalk-over-water 已经处理）

# ---------------------------------------------------------------------------
# 5) 可建地 & 占用
# ---------------------------------------------------------------------------
buildable = (~water) & (~park) & (road_class == 0) & (~sidewalk)
buildable &= surface != 9
buildable &= surface != 7
occupied = np.zeros((N, N), bool)
# 已有地标/广场周边保留一些缓冲
occupied |= plazas


def load_sizes():
    import glob
    try:
        import nbtlib
    except Exception as exc:  # pragma: no cover
        print("nbtlib unavailable:", exc)
        return dict(EXPECTED_SIZES)
    out = {}
    for p in glob.glob(os.path.join(ROOT, "src/main/resources/data/dushiyineng/structures/city/*.nbt")):
        name = os.path.basename(p)[:-4]
        if name.startswith("part_"):
            continue
        f = nbtlib.load(p)
        s = f["size"] if "size" in f else f.get("size")
        out[name] = (int(s[0]), int(s[1]), int(s[2]))
    out.update(EXPECTED_SIZES)  # 新模板还没建好时，先用计划尺寸
    return out


SIZES = load_sizes()


def fits(x, z, w, d, margin=2, allowed=None):
    if x < -HALF or z < -HALF or x + w > HALF or z + d > HALF:
        return False
    ix0, iz0, ix1, iz1 = x + HALF, z + HALF, x + w + HALF, z + d + HALF
    if margin:
        mx0, mz0 = max(0, ix0 - margin), max(0, iz0 - margin)
        mx1, mz1 = min(N, ix1 + margin), min(N, iz1 + margin)
        if occupied[mz0:mz1, mx0:mx1].any():
            return False
    if allowed is None:
        allowed = buildable
    return bool(allowed[iz0:iz1, ix0:ix1].all())


def mark(x, z, w, d, margin=2):
    ix0, iz0, ix1, iz1 = x + HALF, z + HALF, x + w + HALF, z + d + HALF
    mx0, mz0 = max(0, ix0 - margin), max(0, iz0 - margin)
    mx1, mz1 = min(N, ix1 + margin), min(N, iz1 + margin)
    occupied[mz0:mz1, mx0:mx1] = True


buildings = []


def add_building(template, x, z, kind, name="", rotation=0):
    w, h, d = SIZES[template]
    buildings.append({"template": template, "x": int(x), "z": int(z), "kind": kind,
                      "name": name, "rotation": rotation, "w": int(w), "h": int(h), "d": int(d)})


def place_named(template, tx, tz, kind="service", name="", margin=2, search=180,
                allowed=None, force=False):
    """在 (tx,tz) 附近找一块能放下模板的地方（中心坐标）。返回实际中心或 None。"""
    w, h, d = SIZES[template]
    if force:
        x, z = int(round(tx - w / 2)), int(round(tz - d / 2))
        add_building(template, x, z, kind, name)
        mark(x, z, w, d, margin)
        return (x + w / 2, z + d / 2)
    for rad in range(0, search + 1, 4):
        candidates = [(0, 0)] if rad == 0 else [(dx, dz) for dx in range(-rad, rad + 1, 4)
                                                for dz in (-rad, rad)] + \
                      [(dx, dz) for dz in range(-rad, rad + 1, 4) for dx in (-rad, rad)]
        random.Random(stable_hash((template, rad)) & 0xFFFF).shuffle(candidates)
        for dx, dz in candidates:
            cx, cz = tx + dx, tz + dz
            x, z = int(round(cx - w / 2)), int(round(cz - d / 2))
            if fits(x, z, w, d, margin, allowed):
                add_building(template, x, z, kind, name)
                mark(x, z, w, d, margin)
                return (x + w / 2, z + d / 2)
    print("  !! 放不下:", template, "target", (tx, tz))
    return None


# ---------------------------------------------------------------------------
# 6) 十二景 & 命名设施
# ---------------------------------------------------------------------------
# 12 景（按概念图编号）
landmarks = [
    # P4：以 v2 验收时的最终落位为中心（先试旧位，再 40 格小范围微调），保持已验收的天际线与导览坐标。
    (1, "云塔 · 观景台", "yunta", (656, -68), 40, dict(margin=4)),
    (2, "中央车站 · 站前广场", "central_station", (252, -668), 40, dict(margin=4)),
    (4, "学园都市大学", "academy", (-728, -620), 40, dict(margin=3)),
    (5, "市立图书馆 · 博物馆", "library", (224, -140), 40, dict(margin=3)),
    (6, "滨海大剧院", "grand_theater", (396, 382), 40, dict(margin=3)),
    (7, "国际会展中心", "expo_center", (556, 474), 40, dict(margin=3)),
    (8, "学园都市体育馆", "gymnasium", (-790, -500), 40, dict(margin=3, allowed=buildable | park)),
    (9, "星海摩天轮 · 游艇码头", "ferris_wheel", (682, 388), 40, dict(margin=3, allowed=buildable | park)),
    (10, "河埠老街 · 钟楼", "clock_tower", (-536, 444), 40, dict(margin=2)),
    (11, "潮汐灯塔 · 港区", "lighthouse", (812, 872), 40, dict(margin=2)),
]
landmark_pos = {}
for num, name, tpl, target, search, kw in landmarks:
    got = place_named(tpl, target[0], target[1], kind="landmark", name=name, search=search, **kw)
    if got:
        landmark_pos[num] = got
        print(f"landmark {num:2d} {name}: {got}")
# 12 学园之门：特意跨在学园大道上（在 x=-360 处，大门沿 z 方向跨路）
learn_gate = place_named("academy_gate", -360, -300, kind="landmark", name="学园之门 · 钟楼",
                         force=True, margin=3)
landmark_pos[12] = learn_gate

# 公园 / 广场类地标：地形由蓝图直接生成
landmark_pos[3] = (-100, -110)

# P4 天际线副塔：三座 110–140 格的次级地标（编号 13–15，不属于十二景，但按 landmark 管理）。
EXTRA_LANDMARKS = [
    (13, "晨星塔", "aurora_tower", (500, -250), 180, dict(margin=4)),
    (14, "曜日塔", "helios_tower", (520, 190), 180, dict(margin=4)),
    (15, "叠翠塔", "terra_tower", (610, 230), 180, dict(margin=4)),
]
for num, name, tpl, target, search, kw in EXTRA_LANDMARKS:
    got = place_named(tpl, target[0], target[1], kind="landmark", name=name, search=search, **kw)
    if got:
        landmark_pos[num] = got
        print(f"extra landmark {num:2d} {name}: {got}")

# 命名设施（服务建筑，锚点与之绑定）
NAMED = [
    ("bureau_hq", (360, -700), 140, "管理局总部"),
    ("police_station", (470, -740), 120, "治安警局"),
    ("fire_station", (560, -560), 140, "消防站"),
    ("hospital", (300, -440), 140, "中心医院"),
    ("bank", (610, -220), 120, "学园都市银行"),
    ("mall", (420, -160), 170, "蓝马商城"),
    ("hotel", (620, 200), 240, "湾岸大酒店"),
    ("training_hall", (-520, -560), 100, "训练馆"),
    ("dormitory", (-720, -650), 100, "学生宿舍"),
    ("cafeteria", (-520, -470), 100, "学园食堂"),
    ("market", (-300, 300), 120, "河埠市场"),
    ("bus_terminal", (250, -640), 140, "公交总站"),
    ("power_station", (760, 760), 140, "潮汐电站"),
    ("water_tower", (-300, 700), 120, "梧桐水塔"),
    ("warehouse", (500, 720), 140, "港区仓库"),
    ("shop", (-150, 700), 120, "梧桐商店"),
    ("clinic", (-260, 760), 120, "社区诊所"),
    ("convenience", (-80, 980), 120, "便利店"),
    ("community_center", (-500, 700), 140, "社区中心"),
    ("tv_station", (600, 160), 160, "学园都市电视台"),
    ("hub", (215, -500), 120, "换乘枢纽"),
    ("institute", (-700, -240), 120, "光子谷研究所"),
    ("health_station", (-180, 860), 130, "社区卫生站"),
    ("old_town_gate", (-360, 520), 120, "河埠老街牌楼"),
    ("observatory", (-760, -150), 120, "光子谷天文台"),
    ("ruin_a", (70, 470), 120, "旧城废墟A"),
    ("ruin_b", (140, 470), 120, "旧城废墟B"),
    ("ruin_c", (210, 470), 120, "旧城废墟C"),
    ("harbor_terminal", (620, 750), 220, "潮汐湾客运码头"),
    ("gantry_crane", (760, 900), 160, "港区岸桥"),
]
named_pos = {}
for tpl, target, search, name in NAMED:
    got = place_named(tpl, target[0], target[1], kind="service", name=name, search=search,
                      margin=2 if SIZES[tpl][0] <= 32 else 4)
    if got:
        named_pos[tpl] = got
        print(f"named {tpl:16s} {name}: {got}")

# 学园城配套：图书馆/博物馆双子（#5 是图书馆；旁边再放 civic_hall 做博物馆）
extra_museum = place_named("civic_hall", 250, -152, kind="service", name="市立博物馆", search=50, margin=2)
if extra_museum:
    named_pos["museum"] = extra_museum

# 城市入口（空间枢纽）与出生点：放在中央车站南侧 / 学园大道一带
# gateway 是一个 32×32 的小型传送/枢纽亭，放在中央车站附近
gw = place_named("gateway", 100, -520, kind="service", name="空间枢纽", search=140, margin=2)
if gw:
    named_pos["gateway"] = gw

# ---------------------------------------------------------------------------
# 6.5) 口袋公园：在尚未占用的街坊空地里插入 20–32 格见方的小公园，
#      带十字步道与中心小广场。既补蓝绿比例，也让高密度街区有真正的“转角绿地”。
# ---------------------------------------------------------------------------
def add_pocket_parks(limit=88):
    rng = random.Random(20261218)
    candidates = [(gx, gz) for gx in range(-920, 921, 46) for gz in range(-920, 921, 46)]
    rng.shuffle(candidates)
    sizes = (20, 24, 24, 28, 28, 32)
    added = 0
    for cx, cz in candidates:
        if added >= limit:
            break
        size = rng.choice(sizes)
        x = int(cx - size // 2)
        z = int(cz - size // 2)
        # 只用完全空置的可建地，避开已有地标、广场与建筑缓冲区
        if not fits(x, z, size, size, 5):
            continue
        ix0, iz0 = x + HALF, z + HALF
        surface[iz0:iz0 + size, ix0:ix0 + size] = 2
        midx, midz = ix0 + size // 2, iz0 + size // 2
        # 十字步道（3 格宽）+ 中心 5×5 小广场
        surface[iz0:iz0 + size, midx - 1:midx + 2] = 9
        surface[midz - 1:midz + 2, ix0:ix0 + size] = 9
        surface[midz - 2:midz + 3, midx - 2:midx + 3] = 7
        buildable[iz0:iz0 + size, ix0:ix0 + size] = False
        mark(x, z, size, size, 5)
        added += 1
    print("pocket parks:", added)
    return added


add_pocket_parks()

# ---------------------------------------------------------------------------
# 7) 程序化街坊填充
# ---------------------------------------------------------------------------
def scatter(key):
    d = DISTRICTS[key]
    x0, z0, x1, z1 = d["rect"]
    pool = d["pool"]
    margin = d["margin"]
    dens = d.get("dens", 0.85)
    rng = random.Random(20261217 + (stable_hash(key) & 0xFFFF))
    placed = 0
    # 在片区里按 8 格步长收集候选点，打乱后做「随机序列吸附」：
    # 每个点试几个模板，放得下就占住并扩一圈 margin。这样能塞满不规则街区。
    cands = [(gx, gz) for gx in range(x0 + 8, x1 - 8, 8)
             for gz in range(z0 + 8, z1 - 8, 8)
             if buildable[gz + HALF, gx + HALF]]
    rng.shuffle(cands)
    for gx, gz in cands:
        if rng.random() > dens:
            continue
        for _ in range(4):
            tpl = pool[rng.randrange(len(pool))]
            w, h, dd = SIZES[tpl]
            cx = gx + rng.randint(-5, 5)
            cz = gz + rng.randint(-5, 5)
            x, z = int(round(cx - w / 2)), int(round(cz - dd / 2))
            if fits(x, z, w, dd, margin):
                add_building(tpl, x, z, "fill", "")
                mark(x, z, w, dd, margin)
                placed += 1
                break
    print(f"scatter {key:8s}: {placed}")


for key in DISTRICT_ORDER:
    scatter(key)

# ---------------------------------------------------------------------------
# 7.5) P4 小尺度补密：24×24 的公寓/创客楼/工坊与 16×16 的转角咖啡，
#      用来填 32×32 大模板放不下的碎片地，提升街区密度与生活感。
# ---------------------------------------------------------------------------
SMALL_POOLS = {
    "cbd": ["studio_walkup", "corner_office", "garden_court", "brick_walkup"],
    "culture": ["garden_court", "townhouse_c", "bookstore", "brick_walkup", "alley_house"],
    "station": ["studio_walkup", "garden_court", "corner_office", "townhouse_c", "brick_walkup", "bookstore"],
    "univ": ["garden_court", "townhouse_c", "studio_walkup", "brick_walkup", "alley_house"],
    "tech": ["studio_walkup", "corner_office", "small_workshop", "garden_court", "brick_walkup"],
    "old": ["townhouse_c", "brick_walkup", "alley_house", "bookstore", "garden_court"],
    "res": ["garden_court", "townhouse_c", "brick_walkup", "alley_house", "corner_office"],
    "wf": ["garden_court", "studio_walkup", "bookstore"],
    "port": ["small_workshop", "studio_walkup", "brick_walkup"],
}
TINY_POOL = ["pocket_cafe", "flower_kiosk", "corner_bakery"]
TINY_CAP = {"cbd": 1, "culture": 2, "station": 3, "univ": 2, "tech": 2,
            "old": 5, "res": 4, "wf": 3, "port": 1}
SMALL_LIMIT = {"cbd": 16, "culture": 18, "station": 40, "univ": 26, "tech": 24,
               "old": 30, "res": 40, "wf": 14, "port": 16}


def scatter_small(key):
    d = DISTRICTS[key]
    x0, z0, x1, z1 = d["rect"]
    pool = SMALL_POOLS[key]
    rng = random.Random(20261219 + (stable_hash(key) & 0xFFFF))
    cands = [(gx, gz) for gx in range(x0 + 6, x1 - 6, 6)
             for gz in range(z0 + 6, z1 - 6, 6)
             if buildable[gz + HALF, gx + HALF]]
    rng.shuffle(cands)
    placed = 0
    tiny_placed = 0
    limit = SMALL_LIMIT.get(key, 20)
    tiny_cap = TINY_CAP.get(key, 3)
    for gx, gz in cands:
        if placed >= limit:
            break
        if rng.random() > 0.96:
            continue
        done = False
        for tpl in rng.sample(pool, min(5, len(pool))):
            w, h, dd = SIZES[tpl]
            cx = gx + rng.randint(-4, 4)
            cz = gz + rng.randint(-4, 4)
            x, z = int(round(cx - w / 2)), int(round(cz - dd / 2))
            if fits(x, z, w, dd, 1):
                add_building(tpl, x, z, "fill", "")
                mark(x, z, w, dd, 1)
                placed += 1
                done = True
                break
        if done or tiny_placed >= tiny_cap or rng.random() > 0.55:
            continue
        # 24×24 放不下的碎片地，再用 16×16 的咖啡/花店/烘焙店补一份转角生活感（每区限额）。
        tpl = rng.choice(TINY_POOL)
        w, h, dd = SIZES[tpl]
        cx = gx + rng.randint(-3, 3)
        cz = gz + rng.randint(-3, 3)
        x, z = int(round(cx - w / 2)), int(round(cz - dd / 2))
        if fits(x, z, w, dd, 1):
            add_building(tpl, x, z, "fill", "")
            mark(x, z, w, dd, 1)
            placed += 1
            tiny_placed += 1
    print(f"scatter-small {key:8s}: {placed} (tiny {tiny_placed})")


for key in DISTRICT_ORDER:
    scatter_small(key)

# ---------------------------------------------------------------------------
# 8) 输出
# ---------------------------------------------------------------------------
os.makedirs(RES, exist_ok=True)
os.makedirs(BUILD, exist_ok=True)

with open(os.path.join(RES, "bayfront_surface.bin.gz"), "wb") as raw_surface:
    # mtime=0：连 gzip 头都固定，重跑两次哈希一致。
    with gzip.GzipFile(filename="bayfront_surface.bin", mode="wb", compresslevel=9,
                       fileobj=raw_surface, mtime=0) as f:
        f.write(surface.tobytes())

data = {"version": 3, "world": 2048, "half": HALF, "base_y": 64,
        "landmarks": {str(k): {"x": v[0], "z": v[1]} for k, v in landmark_pos.items() if v},
        "buildings": buildings}
with open(os.path.join(RES, "bayfront_buildings.json"), "w", encoding="utf-8") as f:
    json.dump(data, f, ensure_ascii=False, separators=(",", ":"))

# 调试预览图（颜色 = 地表码；建筑用深色矩形）
PALETTE = {
    0: (236, 232, 224), 1: (168, 207, 228), 2: (196, 225, 178), 3: (238, 224, 190),
    4: (232, 210, 196), 5: (224, 230, 226), 6: (248, 228, 210), 7: (214, 220, 216),
    8: (250, 248, 242), 9: (222, 202, 170), 10: (150, 153, 158), 11: (95, 100, 108),
    12: (72, 78, 86), 13: (238, 176, 70), 14: (252, 252, 252), 15: (250, 222, 96),
    16: (80, 86, 94), 17: (210, 210, 210), 18: (168, 132, 92), 19: (140, 144, 150),
    20: (238, 238, 228), 22: (224, 230, 226),
}
rgb = np.zeros((N, N, 3), np.uint8)
for code, col in PALETTE.items():
    rgb[surface == code] = col
prev = Image.fromarray(rgb)
pd = ImageDraw.Draw(prev, "RGBA")
for b in buildings:
    w, dd = b["w"], b["d"]
    x, z = b["x"] + HALF, b["z"] + HALF
    col = (24, 34, 43, 190) if b["kind"] == "landmark" else (110, 100, 88, 115)
    pd.rectangle([x, z, x + w - 1, z + dd - 1], fill=col)
# 在缩略图上标 12 景编号
for num, xy in landmark_pos.items():
    if xy:
        px, py = xy[0] + HALF, xy[1] + HALF
        pd.ellipse([px - 16, py - 16, px + 16, py + 16], fill=(13, 122, 138, 255))
        pd.text((px, py), str(num), anchor="mm", fill=(255, 255, 255, 255))
prev = prev.resize((1024, 1024), Image.LANCZOS)
prev.save(os.path.join(BUILD, "bayfront-blueprint-preview.png"))
print("total buildings:", len(buildings), " surface bytes:", surface.size)
