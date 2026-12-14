"""五套都市异能护甲：独立几何 + 专属 256x256 贴图 + 等距预览。

为什么一套一套建：六套设定（校服 / 运动服 / 防暴背心 / 研究服 / 隐蔽装 / 实验体战斗服）
的身形与造型件完全不同。共用一套骨骼只换颜色 = 六套造型只有一套。

硬约束（违反必穿模或错位）：
  1. 骨骼 pivot 必须等于 GeckoLib 绑定的玩家骨骼 pivot：
     head (0,24) / body (0,24) / arm (±5,22) / leg (±2,12) / boot (±2,12)。
     靴子用腿的 rotation，pivot 必须和腿同轴（髋部），不是脚底。
  2. MC 实体正面 = -Z。正面件（脸/面罩/护目镜/插板/徽章/鞋头/护膝）一律负 z。
  3. 精度预算：单套 cube <= 120、贴图 <= 256x256（与 build.gradle 契约一致）。

UV 布局按原版 box unwrap（与皮肤/原版护甲同构）：
  [x-][z-][x+][z+]  上方分别是 +Y 与 -Y
  所以 col2 是正面，col1/col3 是两侧，col4 是背面。

运行：
  python -I tools/armor_sets.py                # 生成五套 geo + 贴图
  python -I tools/armor_sets.py --preview      # 另出等距预览图
"""

from __future__ import annotations

import json
import math
import random
import sys
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/dushiyineng"
GEO = ASSETS / "geo"
TEX = ASSETS / "textures/models/armor"
OUT = ROOT / "build/armor-preview"

CANVAS = 256
CUBE_BUDGET = 120

FACES = ("left", "front", "right", "back", "top", "bottom")
FACE_INDEX = {f: i for i, f in enumerate(FACES)}
# 烘焙明暗：MC 自己有方向光，这里只做很轻的层次，避免二次打光过脏。
FACE_TONE = {"front": 1.00, "back": 0.94, "left": 0.90, "right": 0.86, "top": 1.07, "bottom": 0.74}


def tone(color, k):
	return tuple(max(0, min(255, int(round(c * k)))) for c in color)


def blend(a, b, t):
	return tuple(max(0, min(255, int(round(a[i] + (b[i] - a[i]) * t)))) for i in range(3))


class Mat:
	"""材质：底 / 暗 / 亮 / 中间色 + 纹理类型 + 徽记色。"""

	def __init__(self, base, dark, light, mid, pattern="cloth", accent=None):
		self.base = base
		self.dark = dark
		self.light = light
		self.mid = mid
		self.pattern = pattern
		self.accent = accent or light


class Cube:
	__slots__ = ("mn", "mx", "mat", "emblem", "decals", "uv")

	def __init__(self, a, b, mat, emblem=None, decals=()):
		self.mn = tuple(float(min(a[i], b[i])) for i in range(3))
		self.mx = tuple(float(max(a[i], b[i])) for i in range(3))
		self.mat = mat
		self.emblem = emblem
		self.decals = tuple(decals)
		self.uv = [0, 0]

	@property
	def size(self):
		return tuple(self.mx[i] - self.mn[i] for i in range(3))


def box(x0, y0, z0, x1, y1, z1, mat, emblem=None, decals=()):
	return Cube((x0, y0, z0), (x1, y1, z1), mat, emblem, decals)


def mirror_x(cubes):
	out = []
	for c in cubes:
		mn, mx = c.mn, c.mx
		out.append(Cube((-mx[0], mn[1], mn[2]), (-mn[0], mx[1], mx[2]),
						c.mat, c.emblem, c.decals))
	return out


# ---------------------------------------------------------------- 材质表

def mats_school():
	return {
		"navy": Mat((58, 66, 98), (30, 34, 50), (94, 106, 144), (74, 84, 116), "cloth"),
		"navy_dark": Mat((42, 48, 68), (22, 25, 36), (64, 72, 98), (54, 60, 82), "cloth"),
		"navy_light": Mat((78, 90, 126), (42, 48, 68), (112, 126, 160), (94, 106, 138), "cloth"),
		"shirt": Mat((236, 240, 246), (190, 196, 206), (253, 255, 255), (218, 224, 234), "cloth"),
		"tie": Mat((38, 40, 50), (18, 19, 25), (64, 68, 82), (50, 53, 65), "knit"),
		"silver": Mat((198, 204, 214), (112, 118, 130), (250, 252, 255), (226, 232, 240), "metal"),
		"crest": Mat((188, 196, 208), (96, 104, 116), (236, 242, 250), (150, 158, 172), "metal",
					 accent=(246, 250, 255)),
		"leather": Mat((86, 72, 58), (44, 36, 29), (120, 102, 82), (102, 86, 68), "leather"),
		"sole": Mat((40, 38, 40), (20, 19, 21), (64, 62, 64), (50, 48, 50), "rubber"),
	}


def mats_sports():
	return {
		"fabric": Mat((44, 48, 56), (24, 26, 31), (68, 74, 86), (56, 61, 72), "cloth"),
		"fabric_light": Mat((62, 67, 78), (34, 37, 44), (90, 97, 110), (76, 82, 95), "cloth"),
		"fabric_dark": Mat((30, 33, 39), (15, 16, 20), (50, 54, 64), (39, 42, 50), "cloth"),
		"knit": Mat((38, 42, 49), (19, 21, 25), (62, 67, 77), (50, 54, 63), "knit"),
		"accent": Mat((44, 196, 214), (20, 104, 116), (140, 244, 252), (78, 222, 236), "paint"),
		"white": Mat((236, 242, 246), (188, 194, 200), (255, 255, 255), (218, 226, 232), "cloth"),
		"metal": Mat((168, 176, 186), (88, 94, 104), (232, 238, 246), (202, 210, 220), "metal"),
		"rubber": Mat((40, 42, 47), (20, 21, 25), (66, 68, 75), (52, 54, 60), "rubber"),
		"foam": Mat((208, 212, 210), (162, 166, 164), (238, 242, 240), (188, 194, 190), "sole"),
		"lace": Mat((232, 236, 240), (182, 188, 196), (254, 255, 255), (214, 220, 228), "cloth"),
	}


def mats_lab():
	return {
		"coat": Mat((234, 236, 232), (188, 192, 186), (252, 253, 250), (214, 218, 212), "cloth"),
		"coat_shadow": Mat((204, 208, 202), (160, 164, 158), (230, 234, 228), (188, 192, 186), "cloth"),
		"coat_light": Mat((246, 248, 244), (200, 204, 198), (255, 255, 255), (228, 232, 226), "cloth"),
		"shirt": Mat((48, 58, 64), (24, 30, 34), (74, 86, 94), (60, 72, 80), "cloth"),
		"pants": Mat((44, 46, 52), (22, 23, 27), (68, 72, 80), (56, 58, 66), "cloth"),
		"strap": Mat((52, 54, 60), (26, 27, 31), (78, 80, 88), (64, 66, 74), "knit"),
		"steel": Mat((156, 164, 172), (80, 86, 94), (232, 238, 244), (198, 206, 214), "metal"),
		"steel_dark": Mat((96, 102, 110), (48, 52, 58), (140, 148, 158), (118, 124, 132), "metal"),
		"glass": Mat((150, 220, 232), (58, 120, 132), (226, 250, 254), (180, 240, 248), "glass"),
		"pen": Mat((40, 90, 150), (18, 44, 76), (90, 150, 210), (64, 120, 180), "metal"),
		"card": Mat((216, 220, 224), (168, 172, 178), (244, 248, 252), (196, 200, 206), "card"),
		"shoe": Mat((206, 210, 208), (160, 164, 162), (238, 242, 240), (186, 190, 188), "leather"),
		"shoe_dark": Mat((166, 170, 168), (124, 128, 126), (198, 202, 200), (148, 152, 150), "leather"),
		"rubber_l": Mat((188, 192, 190), (146, 150, 148), (218, 222, 220), (168, 172, 170), "rubber"),
	}


def mats_night():
	return {
		"jacket": Mat((48, 46, 58), (28, 27, 36), (72, 69, 86), (60, 58, 72), "cloth"),
		"jacket_dark": Mat((36, 35, 44), (20, 19, 26), (58, 55, 70), (48, 46, 58), "cloth"),
		"jacket_light": Mat((62, 59, 76), (38, 36, 48), (88, 84, 104), (76, 72, 90), "cloth"),
		"pants": Mat((42, 41, 50), (24, 23, 30), (64, 61, 74), (53, 51, 62), "cloth"),
		"mask": Mat((60, 57, 72), (32, 30, 40), (88, 82, 104), (74, 70, 88), "leather"),
		"filter": Mat((74, 72, 82), (36, 35, 42), (112, 110, 122), (94, 92, 104), "metal"),
		"strap": Mat((42, 40, 50), (24, 23, 29), (62, 59, 72), (52, 50, 61), "knit"),
		"accent": Mat((124, 84, 184), (58, 36, 96), (176, 136, 232), (146, 104, 210), "paint"),
		"steel": Mat((150, 150, 162), (78, 78, 88), (214, 214, 226), (182, 182, 194), "metal"),
		"steel_dark": Mat((96, 96, 108), (48, 48, 56), (142, 142, 154), (118, 118, 130), "metal"),
		"rubber_s": Mat((36, 36, 42), (20, 20, 24), (58, 58, 65), (46, 46, 53), "rubber"),
		"leather": Mat((54, 48, 60), (28, 25, 33), (80, 72, 88), (66, 60, 74), "leather"),
	}


def mats_prototype():
	return {
		"suit": Mat((38, 42, 50), (18, 20, 25), (62, 68, 80), (50, 55, 66), "paint"),
		"suit_dark": Mat((28, 31, 38), (13, 14, 18), (48, 52, 62), (37, 41, 49), "paint"),
		"ceramic": Mat((202, 210, 216), (152, 158, 166), (238, 244, 248), (222, 228, 234), "paint"),
		"steel": Mat((126, 136, 152), (60, 66, 76), (200, 210, 224), (160, 170, 186), "metal"),
		"steel_dark": Mat((74, 82, 94), (34, 38, 44), (116, 126, 140), (92, 102, 116), "metal"),
		"glow": Mat((86, 240, 232), (24, 116, 116), (214, 255, 252), (150, 250, 244), "glow"),
		"glow_strip": Mat((70, 220, 214), (18, 96, 96), (196, 255, 250), (124, 238, 232), "glow"),
		"rubber": Mat((30, 32, 36), (14, 15, 18), (52, 54, 60), (40, 42, 48), "rubber"),
	}


# ---------------------------------------------------------------- UV / 贴图

def cube_px(c):
	sx, sy, sz = (int(math.ceil(v)) for v in c.size)
	return sx, sy, sz


def unwrap_px(c):
	sx, sy, sz = cube_px(c)
	return 2 * (sx + sz), sy + sz


def face_rect(c, face):
	"""原版 box unwrap 的六面矩形（与皮肤布局一致）。"""
	u, v = c.uv
	sx, sy, sz = cube_px(c)
	if face == "left":
		return (u, v + sz, u + sz, v + sz + sy)
	if face == "front":
		return (u + sz, v + sz, u + sz + sx, v + sz + sy)
	if face == "right":
		return (u + sz + sx, v + sz, u + sz + sx + sz, v + sz + sy)
	if face == "back":
		return (u + sz + sx + sz, v + sz, u + sz + sx + sz + sx, v + sz + sy)
	if face == "top":
		return (u + sz, v, u + sz + sx, v + sz)
	return (u + sz + sx, v, u + sz + sx + sx, v + sz)


def pack(cubes, width=CANVAS, height=CANVAS):
	"""shelf 打包 + 重叠断言。UV 越界在构建期就报错，不留到游戏里看。"""
	decorated = []
	for c in cubes:
		w, h = unwrap_px(c)
		decorated.append((h, w, c))
	decorated.sort(key=lambda t: (-t[0], -t[1]))
	x = y = 0
	row_h = 0
	placed = []
	for h, w, c in decorated:
		if x + w > width:
			x = 0
			y += row_h + 1
			row_h = 0
		if y + h > height:
			raise SystemExit(f"UV 打包溢出画布：{y + h} > {height}（减少 cube 或加大画布）")
		c.uv = [x, y]
		placed.append((x, y, x + w - 1, y + h - 1, c))
		x += w + 1
		row_h = max(row_h, h)
	for i in range(len(placed)):
		ax0, ay0, ax1, ay1, _ = placed[i]
		for j in range(i + 1, len(placed)):
			bx0, by0, bx1, by1, _ = placed[j]
			if ax0 <= bx1 and bx0 <= ax1 and ay0 <= by1 and by0 <= ay1:
				raise SystemExit(f"UV 重叠：{placed[i][4].mat} 与 {placed[j][4].mat}")


def rnd(rng, a, b):
	return rng.randint(a, max(a, b))


def paint_face(d, c, face, mats, rng):
	x0, y0, x1, y1 = face_rect(c, face)
	if x1 <= x0 or y1 <= y0:
		return
	m = mats[c.mat]
	k = FACE_TONE[face]
	base, mid, dark, light = (tone(m.base, k), tone(m.mid, k), tone(m.dark, k), tone(m.light, k))
	soft = blend(base, mid, 0.45)
	deep = blend(base, dark, 0.55)
	d.rectangle((x0, y0, x1 - 1, y1 - 1), fill=base)
	w, h = x1 - x0, y1 - y0
	pat = m.pattern

	if w <= 1 or h <= 1:
		if pat == "glow":
			d.rectangle((x0, y0, x1 - 1, y1 - 1), fill=light)
		d.rectangle((x0, y0, x1 - 1, y1 - 1), outline=deep)
		return

	if pat == "cloth":
		# 细斜纹：比整行横条更像织物，1:1 像素下也不会变成斑马线
		for yy in range(y0 + 1, y1 - 1, 2):
			for xx in range(x0 + (1 if yy % 4 == 0 else 0), x1 - 1, 4):
				d.point((xx, yy), fill=soft)
		for _ in range(max(1, w * h // 60)):
			d.point((rnd(rng, x0, x1 - 1), rnd(rng, y0 + 1, y1 - 2)), fill=deep)
	elif pat == "knit":
		for xx in range(x0, x1, 2):
			d.line((xx, y0 + 1, xx, y1 - 2), fill=soft if ((xx - x0) // 2) % 2 == 0 else deep)
	elif pat == "metal":
		for xx in range(x0 + 1, x1 - 1, 3):
			d.line((xx, y0 + 1, xx, y1 - 2), fill=blend(base, light, 0.35) if xx % 2 else soft)
		if w >= 4 and h >= 4:
			for rx, ry in ((x0 + 1, y0 + 1), (x1 - 2, y0 + 1), (x0 + 1, y1 - 2), (x1 - 2, y1 - 2)):
				d.point((rx, ry), fill=blend(base, light, 0.65))
	elif pat == "plate":
		d.line((x0 + 1, y0 + 1, x1 - 2, y0 + 1), fill=blend(base, light, 0.45))
		d.line((x0 + 1, y1 - 2, x1 - 2, y1 - 2), fill=deep)
		if h >= 5:
			d.line((x0 + 1, y0 + h // 2, x1 - 2, y0 + h // 2), fill=soft)
	elif pat == "glass":
		for i in range(-h, w, 4):
			d.line((x0 + i, y1 - 1, x0 + i + h, y0), fill=blend(base, light, 0.75))
	elif pat == "glow":
		if w >= 4 and h >= 4:
			d.rectangle((x0 + 1, y0 + 1, x1 - 2, y1 - 2), fill=light)
			d.line((x0 + 2, y1 - 2, x1 - 2, y0 + 2), fill=(255, 255, 255))
			d.line((x0 + 1, y1 - 2, x1 - 2, y0 + 1), fill=mid)
		else:
			d.rectangle((x0, y0, x1 - 1, y1 - 1), fill=light)
	elif pat == "rubber":
		for yy in range(y0, y1, 2):
			for xx in range(x0, x1, 2):
				if (xx + yy) % 4 == 0:
					d.point((xx, yy), fill=deep)
	elif pat == "leather":
		for _ in range(max(1, w * h // 16)):
			d.point((rnd(rng, x0, x1 - 1), rnd(rng, y0, y1 - 1)), fill=soft)
		d.line((x0 + 1, y0 + 1, x1 - 2, y0 + 1), fill=blend(base, light, 0.55))
	elif pat == "sole":
		for yy in range(y0 + 2, y1, 3):
			d.line((x0 + 1, yy, x1 - 2, yy), fill=soft)
	elif pat == "card":
		for yy in range(y0 + 2, y1 - 1, 2):
			d.line((x0 + 1, yy, x1 - 2, yy), fill=soft)
	elif pat == "paint":
		for _ in range(max(0, w * h // 90)):
			d.point((rnd(rng, x0, x1 - 1), rnd(rng, y0, y1 - 1)), fill=soft)

	# 1px 倒角：明暗都只走基色的一部分，避免每个小件都像贴了黑边
	if w >= 3 and h >= 3:
		d.line((x0, y0, x1 - 1, y0), fill=blend(base, light, 0.45))
		d.line((x0, y0, x0, y1 - 1), fill=blend(base, light, 0.30))
		d.line((x0, y1 - 1, x1 - 1, y1 - 1), fill=deep)
		d.line((x1 - 1, y0, x1 - 1, y1 - 1), fill=blend(base, dark, 0.35))
	d.rectangle((x0, y0, x1 - 1, y1 - 1), outline=blend(base, dark, 0.30))

	for face_name, kind in c.decals:
		if face_name == face:
			draw_decal(d, (x0, y0, x1, y1), kind, m)

	if face == "front" and c.emblem:
		draw_emblem(d, (x0, y0, x1, y1), c.emblem, m)


def draw_decal(d, rect, kind, m):
	x0, y0, x1, y1 = rect
	w, h = x1 - x0, y1 - y0
	if w < 3 or h < 3:
		return
	if kind == "zipper":
		cx = (x0 + x1) // 2
		d.line((cx, y0 + 1, cx, y1 - 2), fill=m.dark)
		for yy in range(y0 + 1, y1 - 1, 2):
			d.point((cx, yy), fill=m.light)
		d.rectangle((cx - 1, y0 + h // 3, cx + 1, y0 + h // 3 + 2), fill=m.light)
	elif kind == "laces":
		for i in range(3):
			yy = y0 + 2 + i * 2
			if yy + 1 >= y1:
				break
			d.line((x0 + 1, yy + 1, x1 - 2, yy), fill=m.light)
			d.line((x0 + 1, yy, x1 - 2, yy + 1), fill=m.dark)
	elif kind == "tread":
		for yy in range(y0 + 2, y1 - 1, 2):
			d.line((x0 + 1, yy, x1 - 2, yy), fill=m.dark)
	elif kind == "rib":
		for xx in range(x0, x1, 2):
			d.line((xx, y0 + 1, xx, y1 - 2), fill=m.mid)
	elif kind == "stitch":
		for xx in range(x0 + 1, x1 - 1, 3):
			d.point((xx, y0 + 1), fill=m.light)
			d.point((xx, y1 - 2), fill=m.light)
	elif kind == "vent":
		for i in range(3):
			yy = y0 + h // 4 + i * 2
			if yy >= y1 - 1:
				break
			d.line((x0 + 1, yy, x1 - 2, yy), fill=m.dark)
	elif kind == "glow_line":
		cx = (x0 + x1) // 2
		d.line((cx, y0 + 1, cx, y1 - 2), fill=m.light)
		d.line((cx + 1, y0 + 1, cx + 1, y1 - 2), fill=m.mid)
	elif kind == "seam":
		cx = (x0 + x1) // 2
		d.line((cx, y0, cx, y1 - 1), fill=m.dark)
	elif kind == "border":
		d.rectangle((x0 + 1, y0 + 1, x1 - 2, y1 - 2), outline=m.light)
	elif kind == "panel":
		if h >= 4:
			d.line((x0 + 1, y0 + (h * 2) // 3, x1 - 2, y0 + (h * 2) // 3), fill=m.dark)
		d.point((x0 + 1, y0 + 1), fill=m.light)
		d.point((x1 - 2, y0 + 1), fill=m.light)


def draw_emblem(d, rect, kind, m):
	x0, y0, x1, y1 = rect
	w, h = x1 - x0, y1 - y0
	if w < 2 or h < 2:
		return
	cx, cy = (x0 + x1) // 2, (y0 + y1) // 2
	col, dark, base = m.accent, m.dark, m.base

	# 2~4px 的小徽记：只画能辨认的 1px 记号，不硬塞复杂图形
	if w < 5 or h < 5:
		if kind in ("crow", "wing"):
			d.point((cx - 1, cy), fill=col)
			d.point((cx + 1, cy), fill=col)
			d.point((cx, cy + 1), fill=col)
		elif kind == "chevron":
			d.point((cx - 1, cy), fill=col)
			d.point((cx, cy + 1), fill=col)
			d.point((cx + 1, cy), fill=col)
		elif kind == "tower":
			d.line((cx, cy - 1, cx, cy + 1), fill=col)
			d.point((cx, cy), fill=dark)
		elif kind == "zero":
			d.point((cx - 1, cy), fill=col)
			d.point((cx + 1, cy), fill=col)
			d.point((cx, cy - 1), fill=col)
			d.point((cx, cy + 1), fill=col)
		elif kind in ("badge", "filter"):
			d.point((cx, cy), fill=dark)
			d.point((cx, cy - 1), fill=col)
		elif kind == "photo":
			d.rectangle((cx - 1, cy - 1, cx, cy), fill=dark)
		return

	if kind == "crow":
		span = max(2, w // 2 - 1)
		d.line((cx - span, cy - 2, cx, cy, cx + span, cy - 2), fill=col)
		d.line((cx - span + 1, cy, cx, cy + 2, cx + span - 1, cy), fill=col)
		d.rectangle((cx, cy - 2, cx + 1, cy + 2), fill=col)
		d.point((cx, cy - 3), fill=col)
	elif kind == "chevron":
		for i in range(2):
			ox = cx - 2 + i * 3
			d.line((ox, cy - 2, ox + 2, cy, ox, cy + 2), fill=col)
	elif kind == "tower":
		d.rectangle((cx - 2, cy - 3, cx + 2, cy + 3), fill=col)
		d.rectangle((cx - 2, cy - 3, cx - 1, cy - 2), fill=base)
		d.rectangle((cx + 1, cy - 3, cx + 2, cy - 2), fill=base)
		d.rectangle((cx - 1, cy, cx + 1, cy + 2), fill=dark)
	elif kind == "wing":
		for i in range(3):
			d.line((cx - 2 + i, cy + 2, cx + 1 + i, cy - 2), fill=col)
		d.line((cx - 3, cy + 2, cx, cy + 2), fill=col)
	elif kind == "zero":
		d.ellipse((cx - 3, cy - 3, cx + 2, cy + 2), outline=col)
		d.point((cx, cy), fill=col)
		d.line((cx - 3, cy + 3, cx + 3, cy - 3), fill=dark)
	elif kind == "badge":
		d.ellipse((cx - 3, cy - 3, cx + 3, cy + 3), fill=dark)
		d.ellipse((cx - 2, cy - 2, cx + 2, cy + 2), fill=col)
		d.ellipse((cx - 1, cy - 1, cx + 1, cy + 1), fill=dark)
	elif kind == "filter":
		d.ellipse((cx - 3, cy - 3, cx + 3, cy + 3), fill=dark)
		d.ellipse((cx - 2, cy - 2, cx + 2, cy + 2), fill=col)
		d.ellipse((cx - 1, cy - 1, cx + 1, cy + 1), fill=dark)
	elif kind == "photo":
		d.rectangle((cx - 3, cy - 2, cx + 1, cy + 2), fill=dark)
		d.rectangle((cx - 2, cy - 1, cx, cy + 1), fill=m.light)
		for yy in range(cy - 1, cy + 3, 2):
			d.line((cx + 2, yy, x1 - 2, yy), fill=dark)
	elif kind == "lens":
		d.ellipse((x0 + 1, y0 + 1, x1 - 2, y1 - 2), fill=m.light)
		d.line((x0 + 2, y1 - 2, x1 - 2, y0 + 2), fill=(255, 255, 255))


def paint_texture(cubes, mats):
	im = Image.new("RGBA", (CANVAS, CANVAS), (0, 0, 0, 0))
	d = ImageDraw.Draw(im)
	for c in cubes:
		for face in FACES:
			rng = random.Random(c.uv[0] * 7919 + c.uv[1] * 104729 + FACE_INDEX[face] * 31)
			paint_face(d, c, face, mats, rng)
	return im


# ---------------------------------------------------------------- 白鸦学院制服

def school():
	head = [
		box(-4.70, 29.40, -4.75, 4.70, 30.75, -4.25, "navy_dark"),          # 帽箍前
		box(-4.70, 29.40, 4.25, 4.70, 30.75, 4.75, "navy_dark"),            # 帽箍后
		box(-4.75, 29.40, -4.25, -4.25, 30.75, 4.25, "navy_dark"),          # 帽箍左
		box(4.25, 29.40, -4.25, 4.75, 30.75, 4.25, "navy_dark"),            # 帽箍右
		box(-4.60, 30.72, -4.60, 4.60, 31.62, 4.60, "navy"),                # 冠下层
		box(-5.25, 30.55, -3.30, -4.45, 31.85, 3.30, "navy"),               # 左侧软塌
		box(-4.55, 30.45, -3.35, -4.35, 30.80, 3.35, "navy_dark"),          # 软塌折痕
		box(-3.90, 31.62, -4.30, 4.40, 32.30, 4.00, "navy"),                # 冠中层（微斜）
		box(-3.20, 32.30, -3.60, 3.60, 32.76, 3.20, "navy_light"),          # 冠顶
		box(-4.65, 30.52, -4.78, 4.65, 30.88, -4.55, "navy_light"),         # 帽檐压条
		box(-0.30, 32.66, 0.10, 0.30, 33.00, 0.70, "navy_dark"),            # 帽茎
		box(-0.16, 32.94, 0.26, 0.16, 33.22, 0.56, "silver"),               # 帽茎顶
		box(-2.60, 30.84, -4.74, -0.80, 32.50, -4.52, "crest", "crow"),     # 鸦徽
		box(-4.72, 30.60, -4.60, -4.40, 30.82, 4.60, "silver"),             # 左缘银线
		box(4.40, 30.60, -4.60, 4.72, 30.82, 4.60, "silver"),               # 右缘银线
	]

	body = [
		box(-4.50, 11.90, -2.60, 4.50, 24.10, 2.60, "navy"),                # 外套主体
		box(-3.40, 22.80, -2.90, -0.35, 24.35, -2.20, "navy_dark"),         # 翻领左
		box(0.35, 22.80, -2.90, 3.40, 24.35, -2.20, "navy_dark"),           # 翻领右
		box(-3.40, 22.80, 2.20, 3.40, 24.35, 2.90, "navy_dark"),            # 后领
		# 衬衫只露 V 区：上宽下窄，避免变成一块白围裙
		box(-1.70, 22.60, -2.72, 1.70, 23.40, -2.62, "shirt"),
		box(-1.40, 21.60, -2.72, 1.40, 22.60, -2.62, "shirt"),
		box(-1.10, 20.60, -2.72, 1.10, 21.60, -2.62, "shirt"),
		box(-0.80, 19.60, -2.72, 0.80, 20.60, -2.62, "shirt"),
		box(-0.50, 18.80, -2.72, 0.50, 19.60, -2.62, "shirt"),
		box(-1.90, 22.60, -2.82, -0.50, 23.60, -2.66, "shirt"),             # 衬衫领尖左
		box(0.50, 22.60, -2.82, 1.90, 23.60, -2.66, "shirt"),               # 衬衫领尖右
		# 驳头：每侧 4 级台阶，内缘随高度收成 V
		box(-4.00, 22.60, -2.90, -1.70, 23.90, -2.66, "navy"),
		box(-3.80, 21.20, -2.90, -1.40, 22.60, -2.66, "navy"),
		box(-3.60, 19.80, -2.90, -1.10, 21.20, -2.66, "navy"),
		box(-3.40, 18.40, -2.90, -0.80, 19.80, -2.66, "navy"),
		box(1.70, 22.60, -2.90, 4.00, 23.90, -2.66, "navy"),
		box(1.40, 21.20, -2.90, 3.80, 22.60, -2.66, "navy"),
		box(1.10, 19.80, -2.90, 3.60, 21.20, -2.66, "navy"),
		box(0.80, 18.40, -2.90, 3.40, 19.80, -2.66, "navy"),
		# 驳头内缘亮边：白衬衫与深外套之间需要一条可读分界
		box(-1.82, 22.60, -2.94, -1.70, 23.90, -2.86, "navy_light"),
		box(-1.52, 21.20, -2.94, -1.40, 22.60, -2.86, "navy_light"),
		box(-1.22, 19.80, -2.94, -1.10, 21.20, -2.86, "navy_light"),
		box(-0.92, 18.40, -2.94, -0.80, 19.80, -2.86, "navy_light"),
		box(1.70, 22.60, -2.94, 1.82, 23.90, -2.86, "navy_light"),
		box(1.40, 21.20, -2.94, 1.52, 22.60, -2.86, "navy_light"),
		box(1.10, 19.80, -2.94, 1.22, 21.20, -2.86, "navy_light"),
		box(0.80, 18.40, -2.94, 0.92, 19.80, -2.86, "navy_light"),
		box(-0.50, 22.40, -2.98, 0.50, 23.30, -2.70, "tie"),                # 领带结
		box(-0.42, 18.80, -2.94, 0.42, 22.40, -2.72, "tie"),                # 领带
		box(-0.55, 20.30, -3.01, 0.55, 20.62, -2.90, "silver"),             # 领带夹
		box(-0.25, 17.60, -2.98, 0.25, 18.10, -2.76, "silver"),             # 纽扣上
		box(-0.25, 15.40, -2.98, 0.25, 15.90, -2.76, "silver"),             # 纽扣下
		box(-3.55, 20.40, -2.96, -2.15, 21.80, -2.84, "crest", "crow"),     # 学院徽
		box(-4.15, 14.20, -2.79, -1.70, 15.20, -2.61, "navy_light"),        # 左袋盖
		box(1.70, 14.20, -2.79, 4.15, 15.20, -2.61, "navy_light"),          # 右袋盖
		box(-0.90, 12.00, 2.58, 0.90, 17.50, 2.72, "navy_dark"),            # 后开衩
		box(-4.55, 11.85, -2.65, 4.55, 12.60, 2.65, "navy_dark"),           # 下摆
		box(-4.20, 23.90, -2.50, -2.20, 24.14, 2.50, "navy_light"),         # 肩缝左
		box(2.20, 23.90, -2.50, 4.20, 24.14, 2.50, "navy_light"),           # 肩缝右
	]

	def arm(side):
		return [
			box(side * 4.0, 11.90, -2.50, side * 8.40, 24.10, 2.50, "navy"),
			box(side * 4.0, 12.00, -2.56, side * 8.45, 13.00, 2.56, "navy_dark"),     # 袖口
			box(side * 8.40, 12.30, -0.95, side * 8.56, 12.66, -0.55, "silver"),       # 袖扣 1
			box(side * 8.40, 12.30, 0.55, side * 8.56, 12.66, 0.95, "silver"),         # 袖扣 2
			box(side * 4.0, 24.12, -2.45, side * 8.30, 24.26, 2.45, "navy_light"),    # 肩缝
			box(side * 8.28, 17.15, -2.30, side * 8.50, 17.48, 2.30, "navy_dark"),     # 肘部横向
			box(side * 8.40, 13.20, -0.15, side * 8.54, 23.60, 0.15, "navy_light"),    # 外侧缝线
		]

	def leg(side):
		cx = side * 2.0
		# 内缘固定在 x=0，只向外扩：两条裤腿不会互相插进去
		x0, x1 = (cx - 2.05, 0.0) if side < 0 else (0.0, cx + 2.05)
		c0, c1 = (cx - 2.10, 0.0) if side < 0 else (0.0, cx + 2.10)
		return [
			box(x0, 0.00, -2.40, x1, 12.00, 2.40, "navy"),
			box(cx - 0.16, 2.00, -2.50, cx + 0.16, 10.50, -2.36, "navy_light"),        # 前裤线
			box(c0, 0.00, -2.46, c1, 0.90, 2.46, "navy_dark"),                         # 裤脚
			box(side * 4.03, 1.00, -1.90, side * 4.17, 11.00, 1.90, "navy_dark"),      # 侧缝
			box(cx - 1.50, 9.40, -2.50, cx + 1.20, 9.75, -2.38, "navy_dark"),          # 袋口
		]

	def boot(side):
		cx = side * 2.0

		def xr(w):
			return (cx - w, 0.0) if side < 0 else (0.0, cx + w)

		u0, u1 = xr(2.25)
		t0, t1 = xr(2.15)
		s0, s1 = xr(2.30)
		h0, h1 = xr(2.20)
		p0, p1 = xr(1.60)
		return [
			box(u0, 0.55, -2.80, u1, 2.45, 2.55, "leather"),                           # 鞋面
			box(t0, 0.55, -3.35, t1, 2.05, -2.40, "leather"),                          # 鞋头
			box(s0, 0.00, -3.40, s1, 0.55, 2.65, "sole", decals=(("bottom", "tread"),)),
			box(h0, 0.55, 1.65, h1, 1.30, 2.60, "leather"),                            # 鞋跟
			box(p0, 2.05, -3.05, p1, 2.45, -2.60, "leather"),                          # 横饰带
		]

	return head, body, arm, leg, boot


# ---------------------------------------------------------------- 疾走运动服

def sports():
	head = [
		box(-4.55, 30.00, -4.60, 4.55, 31.05, -4.15, "knit"),                       # 发带前
		box(-4.55, 30.00, 4.15, 4.55, 31.05, 4.60, "knit"),                         # 发带后
		box(-4.60, 30.00, -4.15, -4.15, 31.05, 4.15, "knit"),                       # 发带左
		box(4.15, 30.00, -4.15, 4.60, 31.05, 4.15, "knit"),                         # 发带右
		box(-1.30, 30.15, -4.69, 1.30, 30.90, -4.52, "accent", "chevron"),          # 正面标
		box(4.00, 29.90, 4.40, 4.75, 30.65, 5.05, "knit"),                          # 结
		box(4.35, 28.70, 4.55, 4.90, 29.95, 5.00, "accent"),                        # 飘带 1
		box(4.55, 28.90, 4.95, 5.05, 29.80, 5.35, "fabric_dark"),                   # 飘带 2
	]

	body = [
		box(-4.60, 11.90, -2.65, 4.60, 24.10, 2.65, "fabric"),                      # 外套
		box(-3.20, 23.00, -2.88, 3.20, 24.55, -2.35, "fabric_dark"),                # 领前
		box(-3.20, 23.00, 2.35, 3.20, 24.55, 2.88, "fabric_dark"),                  # 领后
		box(-3.78, 23.00, -2.40, -3.20, 24.55, 2.40, "fabric_dark"),                # 领左
		box(3.20, 23.00, -2.40, 3.78, 24.55, 2.40, "fabric_dark"),                  # 领右
		box(-0.17, 12.20, -2.79, 0.17, 23.40, -2.60, "metal", decals=(("front", "zipper"),)),
		box(-0.36, 19.60, -2.87, 0.36, 20.60, -2.70, "metal"),                      # 拉链头
		box(-4.65, 23.85, -2.60, -3.00, 24.20, 2.60, "accent"),                     # 肩条 A 左
		box(3.00, 23.85, -2.60, 4.65, 24.20, 2.60, "accent"),                       # 肩条 A 右
		box(-4.65, 23.55, -2.60, -3.75, 23.85, 2.60, "white"),                      # 肩条 B 左
		box(3.75, 23.55, -2.60, 4.65, 23.85, 2.60, "white"),                        # 肩条 B 右
		box(-3.70, 19.80, -2.80, -1.10, 21.90, -2.62, "accent", "chevron"),         # 胸前标
		box(-4.65, 11.90, -2.70, 4.65, 12.90, 2.70, "knit", decals=(("front", "rib"), ("back", "rib"))),
		box(-4.30, 15.20, -2.79, -1.70, 15.45, -2.62, "metal"),                     # 左袋拉链
		box(1.70, 15.20, -2.79, 4.30, 15.45, -2.62, "metal"),                       # 右袋拉链
		box(-4.00, 18.50, 2.62, 4.00, 19.10, 2.76, "white"),                        # 后背反光
		box(-0.12, 13.00, 2.62, 0.12, 23.00, 2.76, "fabric_dark"),                  # 后背缝
	]

	def arm(side):
		return [
			box(side * 4.0, 11.90, -2.55, side * 8.35, 24.10, 2.55, "fabric"),
			box(side * 8.35, 12.20, -0.90, side * 8.50, 23.80, -0.10, "accent"),      # 外袖条 A
			box(side * 8.35, 12.20, 0.10, side * 8.50, 23.80, 0.90, "white"),         # 外袖条 B
			box(side * 4.0, 12.00, -2.60, side * 8.40, 13.20, 2.60, "knit",
				decals=(("front", "rib"), ("back", "rib"))),                          # 袖口
			box(side * 8.15, 16.60, -1.90, side * 8.46, 18.20, 1.90, "fabric_dark"),  # 肘部耐磨
			box(side * 4.0, 24.12, -2.50, side * 8.30, 24.26, 2.50, "fabric_light"),
		]

	def leg(side):
		cx = side * 2.0
		x0, x1 = (cx - 2.10, 0.0) if side < 0 else (0.0, cx + 2.10)
		c0, c1 = (cx - 2.15, 0.0) if side < 0 else (0.0, cx + 2.15)
		return [
			box(x0, 0.00, -2.40, x1, 12.00, 2.40, "fabric"),
			box(side * 4.10, 1.00, -0.85, side * 4.25, 11.60, -0.10, "accent"),       # 侧条 A
			box(side * 4.10, 1.00, 0.10, side * 4.25, 11.60, 0.85, "white"),          # 侧条 B
			box(c0, 0.00, -2.45, c1, 1.30, 2.45, "knit",
				decals=(("front", "rib"), ("back", "rib"))),                          # 脚口
			box(cx - 1.60, 6.60, -2.49, cx + 1.60, 6.95, -2.36, "fabric_light"),      # 膝褶
			box(cx - 0.12, 1.20, 2.38, cx + 0.12, 10.80, 2.52, "fabric_dark"),        # 后缝
		]

	def boot(side):
		cx = side * 2.0

		def xr(w):
			return (cx - w, 0.0) if side < 0 else (0.0, cx + w)

		o0, o1 = xr(2.30)
		m0, m1 = xr(2.20)
		w0, w1 = xr(2.15)
		u0, u1 = xr(2.25)
		t0, t1 = xr(2.15)
		h0, h1 = xr(2.20)
		return [
			box(o0, 0.00, -3.10, o1, 0.45, 2.60, "rubber",
				decals=(("bottom", "tread"),)),                                       # 外底
			box(m0, 0.45, -3.05, m1, 1.15, 2.55, "foam"),                             # 中底
			box(w0, 0.45, 1.20, w1, 1.45, 2.55, "accent"),                            # 后跟楔
			box(u0, 1.15, -2.90, u1, 2.75, 2.45, "fabric_light"),                     # 鞋面
			box(t0, 1.15, -3.20, t1, 2.50, -2.20, "foam"),                            # 鞋头包
			box(h0, 1.30, 1.90, h1, 2.85, 2.50, "fabric_dark"),                       # 后跟稳定片
			box(side * 4.25, 1.50, -1.60, side * 4.40, 1.90, 1.60, "accent"),         # 外侧饰条
			box(cx - 0.60, 2.85, 2.10, cx + 0.60, 3.30, 2.45, "accent"),              # 后提环
		]

	return head, body, arm, leg, boot


# ---------------------------------------------------------------- 白塔研究服

def lab():
	head = [
		box(-3.50, 29.90, -4.38, -1.10, 31.80, -4.22, "steel"),                     # 镜框左
		box(1.10, 29.90, -4.38, 3.50, 31.80, -4.22, "steel"),                       # 镜框右
		box(-3.35, 30.05, -4.45, -1.25, 31.65, -4.34, "glass", None, (("front", "lens"),)),
		box(1.25, 30.05, -4.45, 3.35, 31.65, -4.34, "glass", None, (("front", "lens"),)),
		box(-1.20, 30.60, -4.36, 1.20, 31.10, -4.18, "steel"),                      # 鼻梁
		box(-4.22, 30.15, -4.00, -4.02, 31.00, 4.20, "strap"),                      # 头带左
		box(4.02, 30.15, -4.00, 4.22, 31.00, 4.20, "strap"),                        # 头带右
		box(-4.20, 30.15, 4.15, 4.20, 31.00, 4.38, "strap"),                        # 头带后
		box(-0.90, 30.10, 4.33, 0.90, 31.05, 4.52, "steel"),                        # 调节扣
		box(-3.40, 31.70, -4.32, 3.40, 31.95, -4.12, "steel"),                      # 上缘
	]

	body = [
		box(-4.60, 11.90, -2.55, 4.60, 24.10, 2.55, "coat"),                        # 大衣
		box(-4.55, 11.40, -2.85, -0.28, 12.40, -2.42, "coat"),                       # 前摆上左
		box(0.28, 11.40, -2.85, 4.55, 12.40, -2.42, "coat"),                         # 前摆上右
		box(-4.55, 10.40, -3.35, -0.28, 11.40, -2.95, "coat"),                       # 前摆下左
		box(0.28, 10.40, -3.35, 4.55, 11.40, -2.95, "coat"),                         # 前摆下右
		box(-4.55, 11.40, 2.42, 4.55, 12.40, 2.85, "coat"),                          # 后摆上
		box(-4.55, 10.40, 2.95, 4.55, 11.40, 3.35, "coat"),                          # 后摆下
		box(-4.90, 10.40, -2.45, -4.42, 12.40, 2.45, "coat_shadow"),                 # 侧摆左
		box(4.42, 10.40, -2.45, 4.90, 12.40, 2.45, "coat_shadow"),                   # 侧摆右
		box(-0.12, 10.50, -2.92, 0.12, 12.35, -2.50, "coat_shadow"),                 # 前摆中缝
		box(-4.10, 22.80, -2.83, -1.70, 23.90, -2.62, "coat"),                      # 驳头 1 左
		box(-3.90, 21.40, -2.83, -1.40, 22.80, -2.62, "coat"),                      # 驳头 2 左
		box(-3.70, 20.00, -2.83, -1.10, 21.40, -2.62, "coat"),                      # 驳头 3 左
		box(-3.50, 18.60, -2.83, -0.80, 20.00, -2.62, "coat"),                      # 驳头 4 左
		box(1.70, 22.80, -2.83, 4.10, 23.90, -2.62, "coat"),                        # 驳头 1 右
		box(1.40, 21.40, -2.83, 3.90, 22.80, -2.62, "coat"),                        # 驳头 2 右
		box(1.10, 20.00, -2.83, 3.70, 21.40, -2.62, "coat"),                        # 驳头 3 右
		box(0.80, 18.60, -2.83, 3.50, 20.00, -2.62, "coat"),                        # 驳头 4 右
		# 驳头内缘：白大衣上的白驳头，没有这条阴影就完全读不出来
		box(-1.84, 22.80, -2.87, -1.70, 23.90, -2.80, "coat_shadow"),
		box(-1.54, 21.40, -2.87, -1.40, 22.80, -2.80, "coat_shadow"),
		box(-1.24, 20.00, -2.87, -1.10, 21.40, -2.80, "coat_shadow"),
		box(-0.94, 18.60, -2.87, -0.80, 20.00, -2.80, "coat_shadow"),
		box(1.70, 22.80, -2.87, 1.84, 23.90, -2.80, "coat_shadow"),
		box(1.40, 21.40, -2.87, 1.54, 22.80, -2.80, "coat_shadow"),
		box(1.10, 20.00, -2.87, 1.24, 21.40, -2.80, "coat_shadow"),
		box(0.80, 18.60, -2.87, 0.94, 20.00, -2.80, "coat_shadow"),
		# 内衬 V：只露衣领到第四级驳头之间
		box(-1.70, 22.80, -2.72, 1.70, 23.90, -2.60, "shirt"),
		box(-1.40, 21.40, -2.72, 1.40, 22.80, -2.60, "shirt"),
		box(-1.10, 20.00, -2.72, 1.10, 21.40, -2.60, "shirt"),
		box(-0.80, 18.60, -2.72, 0.80, 20.00, -2.60, "shirt"),
		box(-2.40, 23.50, -2.86, 2.40, 24.30, -2.50, "coat_light"),                 # 立领
		box(-0.22, 13.00, -2.87, 0.22, 18.60, -2.64, "coat_light"),                 # 门襟
		box(-0.35, 14.80, -2.96, 0.35, 15.20, -2.78, "steel"),                      # 纽扣 1
		box(-0.35, 17.00, -2.96, 0.35, 17.40, -2.78, "steel"),                      # 纽扣 2
		box(-3.95, 16.90, -2.88, -2.45, 18.20, -2.70, "coat_light"),                # 胸袋
		box(-3.60, 17.20, -3.02, -3.30, 18.50, -2.82, "pen"),                       # 笔杆
		box(-3.55, 18.30, -3.04, -3.25, 18.60, -2.86, "steel"),                     # 笔夹
		box(-3.98, 19.32, -2.90, -2.62, 21.58, -2.80, "steel_dark"),                # 工牌框
		box(-3.90, 19.40, -2.98, -2.70, 21.50, -2.90, "card", "photo"),             # 工牌
		box(-3.40, 21.50, -2.96, -3.20, 21.90, -2.80, "steel"),                     # 卡扣
		box(-4.15, 13.40, -2.81, -2.60, 14.20, -2.60, "coat_light"),                # 下袋左
		box(-4.15, 14.20, -2.83, -2.60, 14.55, -2.58, "coat_shadow"),               # 袋盖左
		box(2.60, 13.40, -2.81, 4.15, 14.20, -2.60, "coat_light"),                  # 下袋右
		box(2.60, 14.20, -2.83, 4.15, 14.55, -2.58, "coat_shadow"),                 # 袋盖右
		box(-3.40, 14.60, 2.55, 3.40, 15.30, 2.72, "coat_shadow"),                  # 后腰带
		box(-0.35, 15.30, 2.55, 0.35, 15.95, 2.74, "steel"),                        # 后腰扣
	]

	def arm(side):
		return [
			box(side * 4.0, 11.90, -2.50, side * 8.35, 24.10, 2.50, "coat"),
			box(side * 4.0, 12.00, -2.56, side * 8.40, 13.10, 2.56, "coat_light"),   # 袖口
			box(side * 8.25, 12.30, -0.90, side * 8.45, 12.65, -0.55, "steel"),       # 袖扣
			box(side * 8.20, 17.00, -2.20, side * 8.44, 17.35, 2.20, "coat_shadow"),  # 肘褶
			box(side * 4.0, 24.12, -2.45, side * 8.30, 24.26, 2.45, "coat_shadow"),   # 肩缝
		]

	def leg(side):
		cx = side * 2.0
		x0, x1 = (cx - 2.10, 0.0) if side < 0 else (0.0, cx + 2.10)
		c0, c1 = (cx - 2.15, 0.0) if side < 0 else (0.0, cx + 2.15)
		return [
			box(x0, 0.00, -2.35, x1, 12.00, 2.35, "pants"),
			box(cx - 0.14, 1.50, -2.45, cx + 0.14, 10.80, -2.32, "pants"),
			box(c0, 0.00, -2.40, c1, 0.90, 2.40, "pants"),
			box(side * 4.10, 1.00, -2.20, side * 4.24, 11.00, 2.20, "pants"),
			box(cx - 0.10, 1.00, 2.33, cx + 0.10, 10.50, 2.47, "pants"),
		]

	def boot(side):
		cx = side * 2.0

		def xr(w):
			return (cx - w, 0.0) if side < 0 else (0.0, cx + w)

		u0, u1 = xr(2.15)
		s0, s1 = xr(2.20)
		t0, t1 = xr(2.00)
		h0, h1 = xr(2.00)
		return [
			box(u0, 0.50, -2.65, u1, 2.35, 2.50, "shoe"),
			box(s0, 0.00, -2.85, s1, 0.50, 2.55, "rubber_l", decals=(("bottom", "tread"),)),
			box(t0, 0.50, -3.05, t1, 2.05, -2.30, "shoe"),
			box(h0, 0.50, 2.50, h1, 1.45, 2.70, "shoe_dark"),                        # 后跟
		]

	return head, body, arm, leg, boot


# ---------------------------------------------------------------- 夜莺黑市装

def night():
	head = [
		box(-2.70, 24.10, -4.58, 2.70, 26.90, -4.22, "mask"),                       # 下颌罩
		box(-2.75, 26.85, -4.64, 2.75, 27.10, -4.44, "steel"),                      # 罩上缘
		box(-4.10, 24.60, -4.42, -2.50, 26.60, -3.98, "mask"),                      # 面颊左
		box(2.50, 24.60, -4.42, 4.10, 26.60, -3.98, "mask"),                        # 面颊右
		box(-0.55, 26.70, -4.64, 0.55, 27.60, -4.16, "mask"),                       # 鼻梁
		box(-2.00, 24.30, -4.48, 2.00, 25.00, -4.08, "mask"),                       # 下颌护
		box(-3.95, 25.00, -5.01, -2.55, 26.25, -4.89, "steel"),                     # 滤罐框
		box(-3.90, 24.90, -4.82, -2.60, 26.30, -4.28, "filter"),                    # 滤罐
		box(-3.75, 25.15, -5.07, -2.75, 26.05, -4.79, "filter", "filter"),          # 滤罐盖
		box(-4.30, 25.00, -4.20, -4.05, 25.70, 4.10, "strap"),                      # 头带左
		box(4.05, 25.00, -4.20, 4.30, 25.70, 4.10, "strap"),                        # 头带右
		box(-4.05, 25.00, 3.95, 4.05, 25.70, 4.25, "strap"),                        # 头带后
		box(-0.15, 24.20, -4.63, 0.15, 26.80, -4.53, "mask"),                       # 中缝
		box(-1.60, 24.45, -4.63, -0.70, 24.85, -4.49, "mask"),                      # 通气口左
		box(0.70, 24.45, -4.63, 1.60, 24.85, -4.49, "mask"),                        # 通气口右
		box(-1.35, 24.75, -4.66, 1.35, 24.88, -4.57, "steel"),                      # 面罩栅条 1
		box(-1.35, 25.05, -4.66, 1.35, 25.18, -4.57, "steel"),                      # 面罩栅条 2
		box(-1.10, 25.35, -4.66, 1.10, 25.48, -4.57, "steel"),                      # 面罩栅条 3
	]

	body = [
		box(-4.60, 11.80, -2.70, 4.60, 24.20, 2.70, "jacket"),                      # 夹克
		box(-3.60, 23.00, 2.10, 3.60, 25.00, 2.92, "jacket_dark"),                  # 后领
		box(-4.30, 23.00, -2.20, -3.50, 25.00, 2.20, "jacket_dark"),                # 领左
		box(3.50, 23.00, -2.20, 4.30, 25.00, 2.20, "jacket_dark"),                  # 领右
		box(-3.50, 23.20, -2.22, 3.50, 24.55, -2.02, "accent"),                     # 领内衬
		box(-3.60, 22.40, 2.70, 3.60, 25.40, 3.70, "jacket_dark"),                  # 兜帽主体
		box(-3.90, 21.60, 3.10, 3.90, 23.00, 3.90, "jacket"),                       # 兜帽翻折
		box(-2.72, 21.60, -2.86, -2.40, 23.40, -2.78, "steel"),                     # 斜拉链 1
		box(-2.10, 19.30, -2.86, -1.78, 21.70, -2.78, "steel"),                     # 斜拉链 2
		box(-1.20, 17.00, -2.86, -0.88, 19.40, -2.78, "steel"),                     # 斜拉链 3
		box(-0.30, 14.70, -2.86, 0.02, 17.10, -2.78, "steel"),                      # 斜拉链 4
		box(0.35, 16.90, -2.94, 0.95, 17.65, -2.80, "steel"),                       # 拉链头
		box(-4.30, 19.70, -2.79, 4.30, 20.50, -2.61, "strap"),                      # 胸带
		box(2.10, 19.60, -2.87, 3.10, 20.60, -2.70, "steel"),                       # 胸带扣
		box(-4.20, 17.40, -2.81, -2.70, 19.20, -2.55, "jacket_dark"),               # 胸袋左
		box(2.70, 17.40, -2.81, 4.20, 19.20, -2.55, "jacket_dark"),                 # 胸袋右
		box(-1.50, 15.00, 2.70, 1.50, 20.00, 2.87, "jacket_dark"),                  # 背板
		box(-3.00, 20.00, 2.70, -1.30, 21.40, 2.88, "strap"),                       # 背带左
		box(1.30, 21.40, 2.70, 3.00, 20.00, 2.88, "strap"),                         # 背带右
		box(-4.65, 11.80, -2.76, 4.65, 12.50, 2.76, "jacket_dark"),                 # 下摆
		box(-4.66, 12.50, -2.77, 4.66, 12.85, -2.62, "accent"),                     # 下摆紫线
		box(-0.35, 11.50, -2.70, 0.05, 12.35, -2.55, "strap"),                      # 抽绳左
		box(-0.05, 11.50, 2.55, 0.35, 12.35, 2.70, "strap"),                        # 抽绳右
	]

	def arm(side):
		base = [
			box(side * 4.0, 11.80, -2.60, side * 8.40, 24.20, 2.60, "jacket"),
			box(side * 8.40, 12.00, -2.65, side * 8.55, 13.00, 2.65, "strap"),       # 袖口束带
			box(side * 8.35, 16.40, -2.00, side * 8.60, 18.00, 2.00, "jacket_dark"), # 肘垫
			box(side * 4.0, 21.40, -2.20, side * 8.45, 22.20, 2.20, "jacket_dark"),  # 臂环
			box(side * 4.0, 13.20, 2.52, side * 8.40, 23.80, 2.68, "jacket_dark"),  # 后缝
		]
		return base

	arm_left_extra = [
		box(8.40, 13.40, -2.70, 8.76, 17.60, 2.70, "jacket_dark"),                  # 前臂护板
		box(8.36, 14.40, -2.78, 8.82, 15.00, 2.78, "strap"),                        # 护板带 1
		box(8.36, 16.20, -2.78, 8.82, 16.80, 2.78, "strap"),                        # 护板带 2
		box(8.42, 19.20, -1.50, 8.58, 20.60, 1.50, "accent", "wing"),               # 夜莺臂章
	]

	def leg(side):
		cx = side * 2.0
		x0, x1 = (cx - 2.15, 0.0) if side < 0 else (0.0, cx + 2.15)
		if side < 0:
			return [
				box(x0, 0.00, -2.45, x1, 12.00, 2.45, "pants"),
				box(-4.55, 6.40, -1.40, -4.15, 9.60, 2.00, "leather"),               # 腿挂枪套
				box(-4.60, 7.00, -2.20, -4.40, 7.60, 2.40, "strap"),                 # 枪套带 1
				box(-4.60, 8.80, -2.20, -4.40, 9.40, 2.40, "strap"),                 # 枪套带 2
				box(-4.22, 3.40, -2.55, -2.40, 5.00, -2.30, "jacket_dark"),          # 侧袋
				box(-4.22, 5.00, -2.58, -2.40, 5.60, -2.28, "jacket_dark"),          # 袋盖
				box(x0, 1.00, -2.50, x1, 1.60, 2.50, "strap"),                       # 踝带
			]
		return [
			box(x0, 0.00, -2.45, x1, 12.00, 2.45, "pants"),
			box(0.35, 5.80, -2.72, 3.80, 8.60, -2.35, "leather"),                   # 护膝
			box(0.10, 6.40, -2.58, 4.15, 7.00, -2.30, "strap"),                      # 膝带 1
			box(0.10, 7.60, -2.58, 4.15, 8.20, -2.30, "strap"),                      # 膝带 2
			box(0.05, 1.20, 2.40, 4.15, 10.80, 2.55, "jacket_dark"),                 # 后缝
		]

	def boot(side):
		cx = side * 2.0

		def xr(w):
			return (cx - w, 0.0) if side < 0 else (0.0, cx + w)

		u0, u1 = xr(2.25)
		s0, s1 = xr(2.30)
		r0, r1 = xr(2.25)
		t0, t1 = xr(2.00)
		h0, h1 = xr(1.95)
		a0, a1 = xr(2.30)
		b0, b1 = xr(2.40)
		return [
			box(u0, 0.50, -2.60, u1, 2.90, 2.40, "leather"),
			box(s0, 0.00, -2.95, s1, 0.55, 2.50, "rubber_s",
				decals=(("bottom", "tread"),)),                                       # 软底
			box(r0, 0.45, -2.92, r1, 0.60, 2.46, "steel_dark"),                      # 底沿
			box(t0, 0.55, -3.00, t1, 1.90, -2.45, "leather"),                        # 鞋头包
			box(h0, 0.60, 2.45, h1, 2.20, 2.65, "leather"),                          # 后跟
			box(a0, 2.00, -2.30, a1, 2.75, 2.30, "jacket_dark"),                     # 踝围
			box(b0, 1.35, -2.55, b1, 1.75, 2.35, "strap"),                           # 绑带 1
			box(b0, 2.75, -2.20, b1, 3.10, 2.20, "strap"),                           # 绑带 2
			box(side * 4.25, 1.40, -0.45, side * 4.40, 1.80, 0.45, "steel"),         # 外侧扣
		]

	return head, body, arm, leg, boot


# ---------------------------------------------------------------- 零号原型战斗服

def prototype():
	head = [
		box(-4.30, 28.80, -4.55, 4.30, 29.70, -4.15, "steel"),                      # 头环前
		box(-4.30, 28.80, 4.15, 4.30, 29.70, 4.55, "steel"),                        # 头环后
		box(-4.55, 28.80, -4.15, -4.15, 29.70, 4.15, "steel"),                      # 头环左
		box(4.15, 28.80, -4.15, 4.55, 29.70, 4.15, "steel"),                        # 头环右
		box(-1.35, 29.35, -4.68, 1.35, 30.30, -4.40, "steel"),                      # 传感器壳
		box(-0.85, 29.50, -4.78, 0.85, 30.15, -4.55, "glow"),                       # 传感器
		box(-4.75, 29.00, -0.60, -4.50, 30.00, 0.60, "steel"),                      # 侧节点左
		box(-4.82, 29.25, -0.30, -4.58, 29.75, 0.30, "glow"),                       # 侧灯左
		box(4.50, 29.00, -0.60, 4.75, 30.00, 0.60, "steel"),                        # 侧节点右
		box(4.58, 29.25, -0.30, 4.82, 29.75, 0.30, "glow"),                         # 侧灯右
		box(-1.00, 28.90, 4.45, 1.00, 29.80, 4.70, "steel"),                        # 后扣
	]

	body = [
		box(-4.60, 11.90, -2.70, 4.60, 24.10, 2.70, "suit"),                        # 底衣
		# 胸甲：左右胸板 + 中央发光缝，不再是一整块白板
		box(0.55, 19.60, -2.96, 4.05, 23.25, -2.56, "ceramic",
			decals=(("front", "panel"),)),                                           # 左胸板
		box(-4.05, 19.60, -2.96, -0.55, 23.25, -2.56, "ceramic",
			decals=(("front", "panel"),)),                                           # 右胸板
		box(-0.55, 19.60, -2.86, 0.55, 23.25, -2.60, "suit_dark"),                  # 胸中缝
		box(-0.16, 19.75, -2.94, 0.16, 23.10, -2.80, "glow_strip"),                 # 胸灯
		box(-3.60, 22.85, -3.00, 3.60, 23.40, -2.55, "steel"),                      # 胸甲上缘
		box(-4.10, 19.25, -3.02, 4.10, 19.65, -2.55, "steel"),                      # 胸甲下缘
		box(-3.40, 16.90, -2.95, 3.40, 19.20, -2.55, "ceramic",
			decals=(("front", "panel"),)),                                           # 腹甲 1
		box(-3.00, 14.50, -2.90, 3.00, 16.80, -2.55, "ceramic",
			decals=(("front", "panel"),)),                                           # 腹甲 2
		box(-1.50, 17.40, -3.02, 1.50, 19.10, -2.90, "steel_dark"),                 # 核心座
		box(-1.10, 17.70, -3.10, 1.10, 18.80, -2.98, "glow"),                       # 核心
		box(-3.95, 14.60, -2.88, -3.55, 19.10, -2.68, "glow_strip"),                # 导管左
		box(3.55, 14.60, -2.88, 3.95, 19.10, -2.68, "glow_strip"),                  # 导管右
		box(-3.05, 23.30, -2.50, 3.05, 24.30, 2.50, "steel_dark"),                  # 颈环
		box(-1.60, 23.90, -2.55, 1.60, 24.20, -2.40, "glow"),                       # 颈灯
		# 肩甲：外移 + 二级台阶，和手臂之间留出结构缝
		box(3.45, 21.80, -2.90, 4.90, 23.60, 2.90, "ceramic"),                      # 肩甲左
		box(-4.90, 21.80, -2.90, -3.45, 23.60, 2.90, "ceramic"),                    # 肩甲右
		box(3.70, 21.10, -2.70, 4.80, 21.85, 2.70, "ceramic"),                      # 肩甲下阶左
		box(-4.80, 21.10, -2.70, -3.70, 21.85, 2.70, "ceramic"),                    # 肩甲下阶右
		box(3.40, 21.55, -2.95, 4.95, 22.05, 2.95, "steel"),                        # 肩甲缘左
		box(-4.95, 21.55, -2.95, -3.40, 22.05, 2.95, "steel"),                      # 肩甲缘右
		box(-4.70, 12.00, -2.75, 4.70, 13.30, 2.75, "suit_dark"),                   # 腰带
		box(-0.90, 12.10, -2.90, 0.90, 13.20, -2.70, "steel"),                      # 带扣
		box(-1.90, 20.40, 2.70, 1.90, 23.40, 2.95, "ceramic"),                      # 背甲 1
		box(-1.70, 17.20, 2.70, 1.70, 20.20, 2.95, "ceramic"),                      # 背甲 2
		box(-1.50, 14.20, 2.70, 1.50, 17.00, 2.95, "ceramic"),                      # 背甲 3
		box(-0.90, 23.40, 2.70, 0.90, 24.20, 3.00, "glow"),                         # 背节点
	]

	def arm(side):
		return [
			box(side * 4.0, 11.90, -2.60, side * 8.40, 24.10, 2.60, "suit"),
			box(side * 4.0, 22.50, -2.70, side * 8.50, 23.60, 2.70, "steel"),       # 肩关节
			box(side * 8.35, 18.60, -2.40, side * 8.62, 21.80, 2.40, "ceramic"),     # 上臂板
			box(side * 8.30, 16.40, -2.10, side * 8.66, 18.20, 2.10, "steel_dark"),  # 肘关节
			box(side * 8.32, 17.00, -2.15, side * 8.68, 17.60, 2.15, "glow"),        # 肘灯
			box(side * 8.35, 13.00, -2.40, side * 8.66, 16.20, 2.40, "ceramic"),     # 前臂板
			box(side * 8.66, 13.40, -0.30, side * 8.80, 15.80, 0.30, "glow"),        # 前臂灯
			box(side * 4.0, 12.00, -2.65, side * 8.45, 13.00, 2.65, "steel"),       # 腕环
			box(side * 3.95, 13.20, 2.55, side * 8.40, 23.80, 2.72, "suit_dark"),    # 后缝
		]

	def leg(side):
		cx = side * 2.0
		x0, x1 = (cx - 2.15, 0.0) if side < 0 else (0.0, cx + 2.15)
		h0, h1 = (cx - 2.20, 0.0) if side < 0 else (0.0, cx + 2.20)
		return [
			box(x0, 0.00, -2.50, x1, 12.00, 2.50, "suit"),
			box(h0, 10.80, -2.60, h1, 12.00, 2.60, "steel"),                         # 髋环
			box(cx - 1.90, 7.35, -2.76, cx - 0.12, 9.80, -2.46, "ceramic",
				decals=(("front", "panel"),)),                                        # 大腿板上左
			box(cx + 0.12, 7.35, -2.76, cx + 1.90, 9.80, -2.46, "ceramic",
				decals=(("front", "panel"),)),                                        # 大腿板上右
			box(cx - 2.00, 5.75, -2.76, cx - 0.12, 7.20, -2.46, "ceramic"),          # 大腿板下左
			box(cx + 0.12, 5.75, -2.76, cx + 2.00, 7.20, -2.46, "ceramic"),          # 大腿板下右
			box(cx - 2.10 if side < 0 else cx, 6.65, -2.58,
				cx if side < 0 else cx + 2.10, 7.15, 2.52, "steel_dark"),            # 腿带
			box(cx - 1.40, 3.60, -2.95, cx + 1.40, 5.50, -2.40, "steel"),            # 膝机构
			box(cx - 0.70, 4.10, -3.02, cx + 0.70, 4.90, -2.90, "glow"),             # 膝灯
			box(cx - 1.90, 1.20, 2.45, cx + 1.90, 4.20, 2.70, "ceramic"),            # 腓甲
		]

	def boot(side):
		cx = side * 2.0

		def xr(w):
			return (cx - w, 0.0) if side < 0 else (0.0, cx + w)

		s0, s1 = xr(2.30)
		b0, b1 = xr(2.20)
		g0, g1 = (-3.90, -0.10) if side < 0 else (0.10, 3.90)
		gl0, gl1 = (-1.10, -0.50) if side < 0 else (0.50, 1.10)
		a0, a1 = xr(2.20)
		k0, k1 = xr(2.25)
		return [
			box(b0, 0.50, -2.90, b1, 3.20, 2.50, "suit_dark"),
			box(s0, 0.00, -3.50, s1, 0.55, 2.60, "rubber",
				decals=(("bottom", "tread"),)),                                       # 鞋底
			box(cx - 1.90, 0.55, -3.40, cx + 1.90, 2.40, -2.45, "ceramic"),          # 鞋头板
			box(cx - 2.00, 0.55, -3.45, cx + 2.00, 0.95, -2.55, "steel"),            # 包头缘
			box(cx - 0.12, 0.95, -3.42, cx + 0.12, 2.30, -3.36, "steel"),            # 鞋头中脊
			box(cx - 1.80, 1.95, -3.47, cx + 1.80, 2.05, -3.38, "glow"),             # 鞋头灯
			box(g0, 2.45, -3.05, g1, 3.55, -2.85, "ceramic"),                        # 靴前胫甲
			box(gl0, 2.55, -3.08, gl1, 3.45, -2.98, "glow"),                         # 胫甲灯
			box(cx - 1.80, 0.50, 2.00, cx + 1.80, 2.60, 2.75, "steel_dark"),         # 后跟机构
			box(cx - 1.20, 0.90, 2.70, cx + 1.20, 2.20, 2.90, "glow"),               # 后跟灯
			box(a0, 3.00, -2.70, a1, 3.70, 2.60, "steel"),                           # 踝环
			box(k0, 3.15, -0.40, k1, 3.55, 0.40, "glow"),                            # 踝灯
		]

	return head, body, arm, leg, boot


SETS = {
	"school": (school, mats_school),
	"sports": (sports, mats_sports),
	"lab": (lab, mats_lab),
	"night": (night, mats_night),
	"prototype": (prototype, mats_prototype),
}


def assemble(name):
	builder, mat_fn = SETS[name]
	head, body, arm, leg, boot = builder()
	bones = [
		("armorHead", [0, 24, 0], head),
		("armorBody", [0, 24, 0], body),
		("armorRightArm", [-5, 22, 0], arm(-1)),
		("armorLeftArm", [5, 22, 0], arm(1)),
		("armorRightLeg", [-2, 12, 0], leg(-1)),
		("armorRightBoot", [-2, 12, 0], boot(-1)),
		("armorLeftLeg", [2, 12, 0], leg(1)),
		("armorLeftBoot", [2, 12, 0], boot(1)),
	]
	# 左臂不对称件（塔徽 / 护板 / 臂章）
	if name == "lab":
		bones[3][2].extend(lab_arm_left_extra())
	if name == "night":
		bones[3][2].extend(night_arm_left_extra())
	return bones, mat_fn()


# 供 assemble 调用的独立件（定义在函数外，避免每次重建整个套装）
def lab_arm_left_extra():
	return [
		box(8.35, 20.60, -1.40, 8.54, 22.00, 1.40, "coat_light", "tower"),
	]


def night_arm_left_extra():
	return [
		box(8.40, 13.40, -2.70, 8.76, 17.60, 2.70, "jacket_dark"),
		box(8.36, 14.40, -2.78, 8.82, 15.00, 2.78, "strap"),
		box(8.36, 16.20, -2.78, 8.82, 16.80, 2.78, "strap"),
		box(8.42, 19.20, -1.50, 8.58, 20.60, 1.50, "accent", "wing"),
	]


def emit(name):
	bones, mats = assemble(name)
	return emit_bones(name, bones, mats)


def emit_bones(name, bones, mats):
	cubes = [c for _, _, cs in bones for c in cs]
	if len(cubes) > CUBE_BUDGET:
		raise SystemExit(f"{name}: {len(cubes)} cube 超出精度预算 {CUBE_BUDGET}")
	for c in cubes:
		if not all(c.size[i] > 0 for i in range(3)):
			raise SystemExit(f"{name}: 非法 cube 尺寸 {c.mn}..{c.mx}")
		if c.mx[1] > 34.2 or c.mn[1] < -0.05:
			raise SystemExit(f"{name}: cube 超出人体高度 {c.mn}..{c.mx}")
		if abs(c.mn[0]) > 9.6 or abs(c.mx[0]) > 9.6:
			raise SystemExit(f"{name}: cube 横向越界 {c.mn}..{c.mx}")
	pack(cubes)
	tex = paint_texture(cubes, mats)
	tex.save(TEX / f"{name}_layer_1.png")
	tex.save(TEX / f"{name}_layer_2.png")

	geo = {
		"format_version": "1.12.0",
		"minecraft:geometry": [{
			"description": {
				"identifier": f"geometry.dushiyineng.armor_{name}",
				"texture_width": CANVAS,
				"texture_height": CANVAS,
				"visible_bounds_width": 6,
				"visible_bounds_height": 20,
				"visible_bounds_offset": [0, 8, 0],
			},
			"bones": [{
				"name": n,
				"pivot": p,
				"cubes": [{"origin": [round(v, 3) for v in c.mn],
						   "size": [round(v, 3) for v in c.size],
						   "uv": c.uv} for c in cs],
			} for n, p, cs in bones],
		}],
	}
	(GEO / f"armor_{name}.geo.json").write_text(
		json.dumps(geo, ensure_ascii=False, indent="\t") + "\n", encoding="utf-8")
	print(f"{name}: {len(cubes)} cube / {len(cubes) * 12} 三角形 / {CANVAS}x{CANVAS} 贴图")
	return bones, tex


def bureau():
	"""第七分局沿用 armor_bureau.py 的几何，只换成同一套画笔重绘贴图。

	几何（88 cube / 骨骼 pivot）已被实机验证过，这里不动；只把 UV 重新打包，
	让贴图风格与另外五套一致。
	"""
	sys.path.insert(0, str(Path(__file__).resolve().parent))
	import armor_bureau as B

	groups = B.build()
	flat = [c for _, _, cs in groups for c in cs]
	B.mirror_z(flat)

	patterns = {
		"uniform": "cloth", "plate": "metal", "edge": "metal", "strap": "knit",
		"buckle": "metal", "glass": "glass", "glow": "glow", "badge": "metal",
		"reflect": "paint", "rubber": "rubber", "stitch": "knit", "inner": "cloth",
	}
	mats = {}
	for key, (base, dark, light, mid) in B.MATERIAL.items():
		accent = (255, 238, 168) if key == "badge" else light
		mats[key] = Mat(base, dark, light, mid, patterns.get(key, "cloth"), accent)

	bones = []
	for name, pivot, cs in groups:
		out = []
		for c in cs:
			decals = ()
			emblem = None
			if c.detail == "badge":
				emblem = "badge"
			elif c.detail == "stitch":
				decals = (("front", "stitch"),)
			elif c.detail == "glass":
				decals = (("front", "lens"),)
			o = c.origin
			out.append(Cube((o[0], o[1], o[2]),
							(o[0] + c.size[0], o[1] + c.size[1], o[2] + c.size[2]),
							c.material, emblem, decals))
		bones.append((name, pivot, out))
	return bones, mats


# ---------------------------------------------------------------- 预览

MANNEQUIN_BONES = [
	("head", (0, 24, 0), [(-4.0, 24.0, -4.0, 4.0, 32.0, 4.0)]),
	("body", (0, 24, 0), [(-4.0, 12.0, -2.0, 4.0, 24.0, 2.0)]),
	("armR", (-5, 22, 0), [(-8.0, 12.0, -2.0, -4.0, 24.0, 2.0)]),
	("armL", (5, 22, 0), [(4.0, 12.0, -2.0, 8.0, 24.0, 2.0)]),
	("legR", (-2, 12, 0), [(-4.0, 0.0, -2.0, 0.0, 12.0, 2.0)]),
	("legL", (2, 12, 0), [(0.0, 0.0, -2.0, 4.0, 12.0, 2.0)]),
]

PART_OF_BONE = {
	"armorHead": "head", "armorBody": "body",
	"armorRightArm": "armR", "armorLeftArm": "armL",
	"armorRightLeg": "legR", "armorLeftLeg": "legL",
	"armorRightBoot": "bootR", "armorLeftBoot": "bootL",
}


def axis_rot(axis, deg):
	c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
	if axis == "x":
		return ((1, 0, 0), (0, c, -s), (0, s, c))
	if axis == "y":
		return ((c, 0, s), (0, 1, 0), (-s, 0, c))
	return ((c, -s, 0), (s, c, 0), (0, 0, 1))


def apply_rot(p, pivot, R):
	x, y, z = p[0] - pivot[0], p[1] - pivot[1], p[2] - pivot[2]
	return (pivot[0] + R[0][0] * x + R[0][1] * y + R[0][2] * z,
			pivot[1] + R[1][0] * x + R[1][1] * y + R[1][2] * z,
			pivot[2] + R[2][0] * x + R[2][1] * y + R[2][2] * z)


def apply_vec(v, R):
	return (R[0][0] * v[0] + R[0][1] * v[1] + R[0][2] * v[2],
			R[1][0] * v[0] + R[1][1] * v[1] + R[1][2] * v[2],
			R[2][0] * v[0] + R[2][1] * v[1] + R[2][2] * v[2])


def face_quad(c, face):
	x0, y0, z0 = c.mn
	x1, y1, z1 = c.mx
	if face == "front":
		return [(x0, y1, z0), (x0, y0, z0), (x1, y0, z0), (x1, y1, z0)], (0, 0, -1)
	if face == "back":
		return [(x1, y1, z1), (x1, y0, z1), (x0, y0, z1), (x0, y1, z1)], (0, 0, 1)
	if face == "left":
		return [(x0, y1, z1), (x0, y0, z1), (x0, y0, z0), (x0, y1, z0)], (-1, 0, 0)
	if face == "right":
		return [(x1, y1, z0), (x1, y0, z0), (x1, y0, z1), (x1, y1, z1)], (1, 0, 0)
	if face == "top":
		return [(x0, y1, z1), (x0, y1, z0), (x1, y1, z0), (x1, y1, z1)], (0, 1, 0)
	return [(x1, y0, z0), (x1, y0, z1), (x0, y0, z1), (x0, y0, z0)], (0, -1, 0)


def rot(p, yaw, pitch):
	x, y, z = p
	cy, sy = math.cos(yaw), math.sin(yaw)
	x1 = x * cy - z * sy
	z1 = x * sy + z * cy
	cp, sp = math.cos(pitch), math.sin(pitch)
	y2 = y * cp - z1 * sp
	z2 = y * sp + z1 * cp
	return x1, y2, z2


def render(bones, tex, dest, yaw_deg, pitch_deg=-14.0, scale=26.0, mannequin=True, rots=None):
	yaw, pitch = math.radians(yaw_deg), math.radians(pitch_deg)
	faces = []
	all_pts = []

	def bone_matrix(part):
		spec = (rots or {}).get(part)
		if not spec:
			return None
		return axis_rot(spec[0], spec[1])

	def add_cube(cube, textured, R=None, pivot=(0.0, 0.0, 0.0)):
		for face in FACES:
			quad, normal = face_quad(cube, face)
			if R:
				quad = [apply_rot(p, pivot, R) for p in quad]
				normal = apply_vec(normal, R)
			all_pts.extend(quad)
			n = rot(normal, yaw, pitch)
			if n[2] > -1e-6:
				continue
			pts = [rot(p, yaw, pitch) for p in quad]
			u0, v0, u1, v1 = face_rect(cube, face)
			# 大面切成 2px 小块再排序：整面用一个平均深度会让长腿/人台盖住鞋头
			su = max(1, int(math.ceil(abs(u1 - u0) / 2)))
			sv = max(1, int(math.ceil(abs(v1 - v0) / 2)))
			for i in range(su):
				for j in range(sv):
					a, b = i / su, (i + 1) / su
					c, e = j / sv, (j + 1) / sv

					def at(uu, vv, UL=pts[0], LL=pts[1], UR=pts[3]):
						return (UL[0] + uu * (UR[0] - UL[0]) + vv * (LL[0] - UL[0]),
								UL[1] + uu * (UR[1] - UL[1]) + vv * (LL[1] - UL[1]),
								UL[2] + uu * (UR[2] - UL[2]) + vv * (LL[2] - UL[2]))

					tile = [at(a, c), at(a, e), at(b, e), at(b, c)]
					src = (u0 + (u1 - u0) * a, v0 + (v1 - v0) * c,
						   u0 + (u1 - u0) * b, v0 + (v1 - v0) * e)
					faces.append((sum(p[2] for p in tile) / 4.0, tile,
								  (cube, face, src) if textured else None))

	if mannequin:
		for name, pivot, boxes in MANNEQUIN_BONES:
			R = bone_matrix(name)
			for x0, y0, z0, x1, y1, z1 in boxes:
				add_cube(Cube((x0, y0, z0), (x1, y1, z1), "mannequin"), False, R, pivot)
	for bone_name, pivot, cubes in bones:
		R = bone_matrix(PART_OF_BONE.get(bone_name, bone_name))
		for c in cubes:
			add_cube(c, True, R, pivot)

	faces.sort(key=lambda t: -t[0])

	pts_all = [rot(p, yaw, pitch) for p in all_pts]
	minx = min(p[0] for p in pts_all)
	maxx = max(p[0] for p in pts_all)
	miny = min(p[1] for p in pts_all)
	maxy = max(p[1] for p in pts_all)
	pad = 26
	w = int((maxx - minx) * scale) + pad * 2
	h = int((maxy - miny) * scale) + pad * 2
	cx = pad - minx * scale
	cy = pad + maxy * scale
	im = Image.new("RGB", (w, h), (26, 27, 33))
	d = ImageDraw.Draw(im)

	for depth, pts, tag in faces:
		poly = [(cx + p[0] * scale, cy - p[1] * scale) for p in pts]
		if tag is None:
			d.polygon(poly, fill=(64, 66, 76))
			d.line(poly + [poly[0]], fill=(64, 66, 76))
			continue
		cube, face, src = tag
		bx0 = int(math.floor(min(p[0] for p in poly))) - 1
		by0 = int(math.floor(min(p[1] for p in poly))) - 1
		bx1 = int(math.ceil(max(p[0] for p in poly))) + 1
		by1 = int(math.ceil(max(p[1] for p in poly))) + 1
		bw, bh = bx1 - bx0, by1 - by0
		if bw <= 0 or bh <= 0:
			continue
		u0, v0, u1, v1 = src
		sx = u1 - u0
		sy = v1 - v0
		if sx <= 0 or sy <= 0:
			continue
		# 源 -> 屏幕 的仿射：p = P_UL + A*(u-u0) + B*(v-v0)
		p_ul, p_ll, p_lr, p_ur = poly
		ax = (p_ur[0] - p_ul[0]) / sx
		ay = (p_ur[1] - p_ul[1]) / sx
		bx = (p_ll[0] - p_ul[0]) / sy
		by = (p_ll[1] - p_ul[1]) / sy
		det = ax * by - bx * ay
		if abs(det) < 1e-6:
			continue
		# 逆仿射（PIL 用输出->输入）：q 为相对 bbox 的屏幕坐标
		dx = p_ul[0] - bx0
		dy = p_ul[1] - by0
		ia = by / det
		ib = -bx / det
		ic = u0 + (by * dx - bx * dy) / det
		id_ = -ay / det
		ie = ax / det
		if_ = v0 + (ay * dx - ax * dy) / det
		try:
			patch = tex.transform((bw, bh), Image.AFFINE, (ia, ib, ic, id_, ie, if_), Image.NEAREST)
		except ValueError:
			continue
		mask = Image.new("L", (bw, bh), 0)
		ImageDraw.Draw(mask).polygon([(p[0] - bx0, p[1] - by0) for p in poly], fill=255)
		im.paste(patch.convert("RGB"), (bx0, by0), mask)

	d.text((10, 8), f"yaw {yaw_deg}  pitch {pitch_deg}", fill=(120, 200, 210))
	dest.parent.mkdir(parents=True, exist_ok=True)
	im.save(dest)
	return dest


def emit_name(name):
	if name == "bureau":
		return emit_bones("bureau", *bureau())
	return emit(name)


def preview():
	OUT.mkdir(parents=True, exist_ok=True)
	for name in list(SETS) + ["bureau"]:
		geo_path = GEO / f"armor_{name}.geo.json"
		if not geo_path.exists():
			raise SystemExit(f"缺 {geo_path}，先不带 --preview 跑一遍")
		bones = []
		data = json.loads(geo_path.read_text(encoding="utf-8"))
		for b in data["minecraft:geometry"][0]["bones"]:
			cubes = []
			for q in b["cubes"]:
				c = Cube(q["origin"], [q["origin"][i] + q["size"][i] for i in range(3)], "x")
				c.uv = list(q["uv"])
				cubes.append(c)
			bones.append((b["name"], b["pivot"], cubes))
		tex = Image.open(TEX / f"{name}_layer_1.png").convert("RGBA")
		for yaw, label in ((0, "front"), (34, "threequarter"), (180, "back")):
			dest = OUT / f"{name}-{label}.png"
			render(bones, tex, dest, yaw, -14.0, 26.0)
			print(f"预览 {dest.relative_to(ROOT)}")
		atlas = OUT / f"{name}-atlas.png"
		tex.resize((CANVAS * 2, CANVAS * 2), Image.NEAREST).convert("RGB").save(atlas)
		print(f"贴图 {atlas.relative_to(ROOT)}")


def main():
	naked = [a for a in sys.argv[1:] if not a.startswith("-")]
	names = naked or (list(SETS) + ["bureau"])
	for name in names:
		if name != "bureau" and name not in SETS:
			raise SystemExit(f"未知套装：{name}（可选 {', '.join(list(SETS) + ['bureau'])}）")
		emit_name(name)
	if "--preview" in sys.argv:
		preview()


if __name__ == "__main__":
	main()
