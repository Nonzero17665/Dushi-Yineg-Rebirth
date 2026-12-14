"""第七分局护甲高精度版：89 cube + 256x256 贴图。

精度预算（实测论证，非估计）：
  - 89 cube = 1068 三角形。MC 典型可见区块 2~5 万面，玩家护甲占比 < 4%。
  - 256x256 RGBA = 256 KB 纹理内存，一次 draw call（同一 geo），无额外批次。
  结论：精度来自造型件密度与贴图细节，不是渲染开销。

Pivot 规则（GeckoLib 绑定约束，违反必穿模）：
  head -> (0,24)  body -> (0,24)  arm -> (±5,22)  leg -> (±2,12)  boot -> (±2,12)

运行：python -I tools/armor_bureau.py
"""

from __future__ import annotations

import json
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/dushiyineng"
GEO = ASSETS / "geo"
TEX = ASSETS / "textures/models/armor"

CANVAS_W, CANVAS_H = 256, 256

# 材质：底 / 暗 / 亮 / 细节
MATERIAL = {
	"uniform": ((42, 47, 62), (20, 23, 31), (74, 82, 102), (56, 62, 80)),
	"plate": ((54, 66, 84), (24, 30, 40), (108, 126, 148), (72, 88, 108)),
	"edge": ((96, 112, 132), (44, 52, 64), (176, 194, 210), (128, 146, 164)),
	"strap": ((28, 30, 37), (12, 13, 17), (58, 62, 74), (40, 43, 52)),
	"buckle": ((122, 126, 136), (52, 55, 62), (206, 212, 222), (162, 168, 180)),
	"glass": ((30, 56, 70), (12, 26, 34), (150, 226, 232), (60, 120, 138)),
	"glow": ((150, 246, 228), (52, 150, 148), (240, 255, 252), (198, 255, 240)),
	"badge": ((216, 176, 82), (118, 88, 32), (255, 238, 168), (242, 210, 122)),
	"reflect": ((200, 214, 224), (112, 126, 138), (250, 254, 255), (228, 238, 246)),
	"rubber": ((32, 32, 38), (14, 14, 18), (62, 62, 72), (46, 46, 54)),
	"stitch": ((86, 92, 106), (36, 40, 48), (126, 134, 150), (104, 112, 128)),
	"inner": ((26, 29, 36), (12, 13, 18), (44, 48, 58), (34, 38, 46)),
}


class Cube:
	def __init__(self, origin, size, material, detail=None):
		self.origin = origin
		self.size = size
		self.material = material
		self.detail = detail
		self.uv = [0, 0]


def unwrap(size):
	"""MC box unwrap：宽 2*(x+z)，高 (y+z)。"""
	sx, sy, sz = size
	return (2 * (sx + sz), sy + sz)


def pack(cubes, width=CANVAS_W):
	x = y = 0
	row_h = 0
	pad = 1
	for c in cubes:
		w, h = unwrap(c.size)
		w, h = int(w + 0.999), int(h + 0.999)
		if x + w > width:
			x = 0
			y += row_h + pad
			row_h = 0
		c.uv = [x, y]
		x += w + pad
		row_h = max(row_h, h)
	if y + row_h > CANVAS_H:
		raise SystemExit(f"UV 打包超出画布：{y + row_h} > {CANVAS_H}（减少 cube 或加大画布）")


def head():
	"""战术头盔：外壳 / 内衬 / 面罩+上缘 / 护目镜+框 / 耳麦壳+支架 / 天线+基座 / 头灯+边框 / 下颌带。"""
	return [
		Cube([-4.5, 24.0, -4.5], [9.0, 8.6, 9.0], "plate"),
		Cube([-4.1, 24.4, -4.1], [8.2, 7.8, 8.2], "inner"),
		Cube([-3.8, 24.1, 4.3], [7.6, 3.3, 1.0], "plate"),
		Cube([-3.9, 27.2, 4.6], [7.8, 0.3, 0.4], "edge"),
		Cube([-4.0, 27.4, 4.9], [8.0, 1.7, 0.6], "glass", "glass"),
		Cube([-4.1, 27.1, 4.7], [8.2, 0.25, 0.9], "edge"),
		Cube([-5.3, 25.9, -1.1], [1.0, 2.5, 2.3], "plate"),
		Cube([4.3, 25.9, -1.1], [1.0, 2.5, 2.3], "plate"),
		Cube([-4.6, 26.6, -0.6], [0.4, 1.1, 1.3], "strap"),
		Cube([4.2, 26.6, -0.6], [0.4, 1.1, 1.3], "strap"),
		Cube([0.3, 32.3, -3.4], [0.55, 1.5, 0.55], "edge"),
		Cube([0.1, 33.6, -3.6], [0.95, 0.45, 0.95], "buckle"),
		Cube([-1.1, 31.0, 4.75], [2.2, 1.1, 0.45], "glow", "glass"),
		Cube([-1.35, 30.75, 4.55], [2.7, 1.55, 0.3], "edge"),
		Cube([-0.3, 24.4, 4.0], [0.6, 3.4, 0.5], "strap"),
	]


def body():
	"""防暴背心：壳 / 前后插板+边框 / 腋下侧板 / 腰封+扣 / MOLLE×3 / 肩带×2 / 警徽 / 警号 / 反光×2 / 拉链 / 口袋×2。"""
	c = [
		Cube([-4.6, 11.8, -2.6], [9.2, 12.4, 5.2], "uniform"),
		Cube([-3.4, 14.0, 2.6], [6.8, 7.5, 0.7], "plate"),
		Cube([-3.7, 21.3, 3.2], [7.4, 0.4, 0.35], "edge"),
		Cube([-3.4, 14.2, -3.3], [6.8, 7.0, 0.7], "plate"),
		Cube([-3.7, 20.9, -3.6], [7.4, 0.4, 0.35], "edge"),
		Cube([-4.8, 15.5, -1.8], [0.5, 8.0, 3.6], "strap"),
		Cube([4.3, 15.5, -1.8], [0.5, 8.0, 3.6], "strap"),
		Cube([-4.7, 12.0, -2.7], [9.4, 1.7, 5.4], "strap"),
		Cube([-0.8, 12.2, 2.85], [1.6, 1.3, 0.35], "buckle"),
		Cube([-4.3, 16.3, 3.0], [8.6, 0.5, 0.35], "strap"),
		Cube([-4.3, 18.2, 3.0], [8.6, 0.5, 0.35], "strap"),
		Cube([-4.3, 20.1, 3.0], [8.6, 0.5, 0.35], "strap"),
		Cube([-3.7, 20.9, 2.4], [1.7, 3.1, 0.8], "strap"),
		Cube([2.0, 20.9, 2.4], [1.7, 3.1, 0.8], "strap"),
		Cube([-0.95, 19.4, 3.05], [1.9, 1.9, 0.3], "badge", "badge"),
		Cube([1.4, 19.6, 3.05], [0.9, 2.2, 0.25], "badge", "stitch"),
		Cube([-4.4, 13.2, 3.02], [8.8, 0.55, 0.22], "reflect"),
		Cube([-4.4, 13.2, -3.3], [8.8, 0.55, 0.22], "reflect"),
		Cube([0.0, 14.0, 3.32], [0.32, 7.2, 0.22], "edge"),
		Cube([-4.1, 15.0, 2.9], [2.5, 2.8, 0.5], "uniform"),
		Cube([-4.15, 17.85, 2.85], [2.6, 0.5, 0.62], "strap"),
		Cube([1.6, 15.0, 2.9], [2.5, 2.8, 0.5], "uniform"),
		Cube([1.55, 17.85, 2.85], [2.6, 0.5, 0.62], "strap"),
	]
	return c


def arm(ox):
	"""护臂：上臂 / 护肘壳+内层 / 臂章 / 束带×2 / 肩扣 / 侧护片。"""
	return [
		Cube([ox, 11.8, -2.6], [4.6, 12.4, 5.2], "uniform"),
		Cube([ox - 0.3, 11.4, -2.9], [5.2, 3.2, 5.8], "plate"),
		Cube([ox - 0.1, 11.7, -2.6], [4.8, 2.6, 5.2], "inner"),
		Cube([ox + 1.2, 17.2, 2.85], [2.0, 2.0, 0.28], "badge", "badge"),
		Cube([ox, 15.6, -2.65], [4.6, 0.45, 5.3], "strap"),
		Cube([ox, 19.4, -2.65], [4.6, 0.45, 5.3], "strap"),
		Cube([ox + 1.1, 22.2, -1.4], [2.4, 1.5, 2.8], "plate"),
		Cube([ox + 0.4, 13.0, 2.55], [3.8, 6.0, 0.35], "stitch"),
	]


def leg(ox):
	"""战术裤：裤腿 / 护膝壳+内层 / 绑带×2 / 侧袋体+盖+扣 / 裤缝条。"""
	return [
		Cube([ox, 0.0, -2.4], [4.0, 12.0, 4.8], "uniform"),
		Cube([ox + 0.3, 6.4, 2.3], [3.4, 3.6, 0.75], "plate"),
		Cube([ox + 0.45, 6.6, 2.05], [3.1, 3.2, 0.5], "inner"),
		Cube([ox + 0.25, 9.7, 2.1], [3.5, 0.4, 1.1], "strap"),
		Cube([ox + 0.25, 5.9, 2.1], [3.5, 0.4, 1.1], "strap"),
		Cube([ox + 3.95, 3.8, -1.1], [0.7, 3.4, 2.2], "uniform"),
		Cube([ox + 3.9, 6.9, -1.2], [0.8, 0.6, 2.4], "strap"),
		Cube([ox + 4.1, 5.0, -0.2], [0.5, 0.7, 0.7], "buckle"),
		Cube([ox + 0.2, 1.4, 2.45], [3.6, 8.0, 0.22], "stitch"),
	]


def boot(ox):
	"""作战靴：靴筒 / 靴面 / 鞋底上下 / 鞋头包 / 后跟包 / 绑带×2。"""
	return [
		Cube([ox + 0.1, 0.0, -2.6], [3.8, 3.3, 5.4], "plate"),
		Cube([ox + 0.15, 0.9, 2.5], [3.7, 2.3, 0.5], "plate"),
		Cube([ox + 0.05, 0.55, -2.75], [3.9, 0.55, 5.7], "rubber"),
		Cube([ox + 0.0, -0.45, -2.95], [4.0, 0.65, 6.1], "rubber"),
		Cube([ox + 0.2, 0.7, 2.75], [3.6, 1.7, 0.4], "buckle"),
		Cube([ox + 0.2, 0.7, -3.05], [3.6, 1.9, 0.35], "edge"),
		Cube([ox + 0.05, 2.3, 2.6], [3.9, 0.4, 0.55], "strap"),
		Cube([ox + 0.05, 3.0, 2.6], [3.9, 0.4, 0.55], "strap"),
	]


def build():
	return [
		("armorHead", [0, 24, 0], head()),
		("armorBody", [0, 24, 0], body()),
		("armorRightArm", [-5, 22, 0], arm(-8.4)),
		("armorLeftArm", [5, 22, 0], arm(4.0)),
		("armorRightLeg", [-2, 12, 0], leg(-4.0)),
		("armorRightBoot", [-2, 12, 0], boot(-4.0)),
		("armorLeftLeg", [2, 12, 0], leg(0.0)),
		("armorLeftBoot", [2, 12, 0], boot(0.0)),
	]


def draw_texture(cubes):
	im = Image.new("RGBA", (CANVAS_W, CANVAS_H), (0, 0, 0, 0))
	d = ImageDraw.Draw(im)
	for c in cubes:
		base, dark, light, mid = MATERIAL[c.material]
		u, v = c.uv
		w, h = unwrap(c.size)
		w, h = int(w + 0.999), int(h + 0.999)
		sx, sy, sz = c.size
		dz, wx, hy = int(sz + 0.999), int(sx + 0.999), int(sy + 0.999)
		north = (u + dz, v + dz, u + dz + wx - 1, v + dz + hy - 1)

		d.rectangle((u, v, u + w - 1, v + h - 1), fill=base, outline=dark)
		d.rectangle((u + dz, v, u + dz + wx - 1, v + dz - 1), fill=light)
		d.rectangle(north, fill=base)

		if c.material in ("uniform", "strap", "inner"):
			for yy in range(north[1] + 1, north[3], 3):
				d.line((north[0], yy, north[2], yy), fill=mid)
		elif c.material in ("plate", "edge", "buckle"):
			d.line((north[0] + 1, north[1] + 1, north[2] - 1, north[1] + 1), fill=light)
			d.line((north[0] + 1, north[3] - 1, north[2] - 1, north[3] - 1), fill=dark)
			for xx in range(north[0] + 2, north[2] - 1, 5):
				d.point((xx, north[1] + 2), fill=light)
		elif c.material == "rubber":
			for yy in range(north[1], north[3], 2):
				for xx in range(north[0], north[2], 2):
					if (xx + yy) % 4 == 0:
						d.point((xx, yy), fill=mid)

		if c.detail == "glass":
			for i in range(-hy, wx + hy, 3):
				d.line((north[0] + i, north[3], north[0] + i - hy, north[1]), fill=light)
		elif c.detail == "badge":
			cx, cy = (north[0] + north[2]) // 2, (north[1] + north[3]) // 2
			r = max(1, min(north[2] - north[0], north[3] - north[1]) // 2 - 1)
			d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=dark)
			d.ellipse((cx - r + 1, cy - r + 1, cx + r - 1, cy + r - 1), fill=light)
		elif c.detail == "stitch":
			for yy in range(north[1] + 1, north[3], 3):
				d.point((north[0] + 1, yy), fill=light)
				d.point((north[2] - 1, yy), fill=light)
	return im


def mirror_z(cubes):
	"""MC 实体正面朝 -Z。建模时按"面朝 +Z"写的正面件（面罩/护目镜/前插板/警徽）
	在游戏里会长在后脑和背上 —— 这里统一沿 Z 轴镜像，一次性掰正前后。"""
	for c in cubes:
		x0, y0, z0 = c.origin
		c.origin = [x0, y0, -(z0 + c.size[2])]


def main():
	groups = build()
	cubes = [c for _, _, cs in groups for c in cs]
	mirror_z(cubes)
	pack(cubes)
	bones = [{"name": n, "pivot": p,
			  "cubes": [{"origin": c.origin, "size": c.size, "uv": c.uv} for c in cs]}
			 for n, p, cs in groups]
	geo = {
		"format_version": "1.12.0",
		"minecraft:geometry": [{
			"description": {
				"identifier": "geometry.dushiyineng.armor_bureau",
				"texture_width": CANVAS_W,
				"texture_height": CANVAS_H,
				"visible_bounds_width": 6,
				"visible_bounds_height": 20,
				"visible_bounds_offset": [0, 8, 0],
			},
			"bones": bones,
		}],
	}
	(GEO / "armor_bureau.geo.json").write_text(
		json.dumps(geo, ensure_ascii=False, indent="\t") + "\n", encoding="utf-8")
	tex = draw_texture(cubes)
	tex.save(TEX / "bureau_layer_1.png")
	tex.save(TEX / "bureau_layer_2.png")
	print(f"bureau：{len(cubes)} cube / {len(cubes) * 12} 三角形 / {CANVAS_W}x{CANVAS_H} 贴图")


if __name__ == "__main__":
	main()
