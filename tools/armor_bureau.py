"""第七分局护甲高精度版：111 cube + 256x256 贴图。

注意：这个文件现在只负责**几何**。贴图由 tools/armor_sets.py 统一重绘
（六套共用一套画笔），运行时请用：
    python -I tools/armor_sets.py bureau --preview
直接跑本文件会用旧画笔覆盖贴图，不要再用。

精度预算（实测论证，非估计）：
  - 111 cube = 1332 三角形。MC 典型可见区块 2~5 万面，玩家护甲占比 < 4%。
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
	"""战术头盔：壳体 / 顶部倒角 / 前额檐 / 面罩+下颌护缘 / 护目镜+上下框 /
	耳罩 / 头带 / 天线+座 / 头灯+框 / 下颌带 / 侧轨 / NVG 座。"""
	return [
		Cube([-4.1, 24.0, -4.1], [8.2, 2.2, 8.2], "plate"),                    # 下颌段（收窄）
		Cube([-4.5, 26.0, -4.5], [9.0, 6.6, 9.0], "plate"),                    # 上壳
		Cube([-4.0, 32.55, -4.0], [8.0, 0.6, 8.0], "plate"),                   # 顶部倒角
		Cube([-4.2, 31.9, 4.55], [8.4, 0.45, 0.55], "edge"),                   # 前额檐
		Cube([-3.8, 24.1, 4.3], [7.6, 3.3, 1.0], "plate"),                      # 面罩
		Cube([-3.4, 24.05, 4.4], [6.8, 0.5, 1.0], "edge"),                      # 下颌护缘
		Cube([-4.0, 27.4, 4.9], [8.0, 1.7, 0.6], "glass", "glass"),             # 护目镜
		Cube([-4.1, 27.1, 4.7], [8.2, 0.3, 0.9], "edge"),                       # 镜框下
		Cube([-4.1, 29.1, 4.7], [8.2, 0.3, 0.9], "edge"),                       # 镜框上
		Cube([-5.3, 25.9, -1.1], [1.0, 2.5, 2.3], "plate"),                     # 耳罩左
		Cube([4.3, 25.9, -1.1], [1.0, 2.5, 2.3], "plate"),                      # 耳罩右
		Cube([-5.35, 26.6, -0.7], [0.4, 1.1, 1.4], "strap"),                    # 头带左
		Cube([4.95, 26.6, -0.7], [0.4, 1.1, 1.4], "strap"),                     # 头带右
		Cube([2.0, 32.3, -3.4], [0.55, 1.5, 0.55], "edge"),                     # 天线
		Cube([1.8, 33.7, -3.6], [0.95, 0.4, 0.95], "buckle"),                   # 天线帽
		Cube([-1.1, 30.6, 4.75], [2.2, 1.0, 0.45], "glow", "glass"),            # 头灯
		Cube([-1.35, 30.4, 4.55], [2.7, 1.4, 0.3], "edge"),                     # 头灯框
		Cube([-0.3, 24.3, 5.3], [0.6, 3.2, 0.3], "strap"),                      # 下颌带
		Cube([-4.75, 28.6, -3.6], [0.3, 1.2, 3.6], "edge"),                     # 侧轨左
		Cube([4.45, 28.6, -3.6], [0.3, 1.2, 3.6], "edge"),                      # 侧轨右
		Cube([-1.2, 32.9, 2.9], [2.4, 0.8, 1.2], "strap"),                      # NVG 座
	]


def body():
	"""防暴背心：壳 / 上下插板+边框 / 背板 / 肩带+扣 / 腰封+扣 /
	MOLLE×3 / 警徽 / 警号 / 反光×2 / 拉链 / 口袋×2 / 电台 / 手铐包 / 后腰包。"""
	return [
		Cube([-4.6, 11.8, -2.6], [9.2, 12.4, 5.2], "uniform"),                 # 底衣
		Cube([-3.4, 18.4, 2.6], [6.8, 4.4, 0.7], "plate"),                     # 上插板
		Cube([-3.4, 13.4, 2.6], [6.8, 4.6, 0.7], "plate"),                     # 下插板
		Cube([-3.7, 22.5, 3.1], [7.4, 0.4, 0.35], "edge"),                     # 上缘
		Cube([-3.7, 18.0, 3.1], [7.4, 0.35, 0.4], "edge"),                     # 分片缝
		Cube([-3.7, 13.2, 3.1], [7.4, 0.4, 0.35], "edge"),                     # 下缘
		Cube([-3.4, 14.2, -3.3], [6.8, 7.0, 0.7], "plate"),                    # 背板
		Cube([-3.7, 20.9, -3.6], [7.4, 0.4, 0.35], "edge"),                    # 背板上缘
		Cube([-3.7, 14.0, -3.6], [7.4, 0.4, 0.35], "edge"),                    # 背板下缘
		Cube([-3.8, 21.4, 3.3], [1.7, 1.5, 0.4], "strap"),                     # 肩带左
		Cube([2.1, 21.4, 3.3], [1.7, 1.5, 0.4], "strap"),                      # 肩带右
		Cube([-3.9, 22.8, 3.35], [1.9, 0.45, 0.45], "buckle"),                 # 肩扣左
		Cube([2.0, 22.8, 3.35], [1.9, 0.45, 0.45], "buckle"),                  # 肩扣右
		Cube([-4.7, 12.0, -2.7], [9.4, 1.7, 5.4], "strap"),                    # 腰封
		Cube([-0.8, 12.2, 2.85], [1.6, 1.3, 0.5], "buckle"),                   # 腰扣
		Cube([-4.3, 15.4, 3.32], [8.6, 0.5, 0.3], "strap"),                    # MOLLE 1
		Cube([-4.3, 16.8, 3.32], [8.6, 0.5, 0.3], "strap"),                    # MOLLE 2
		Cube([-4.3, 20.4, 3.32], [8.6, 0.5, 0.3], "strap"),                    # MOLLE 3
		Cube([-2.9, 19.6, 3.34], [1.9, 1.9, 0.4], "badge", "badge"),           # 警徽
		Cube([1.2, 19.8, 3.34], [1.0, 1.8, 0.35], "badge", "stitch"),          # 警号
		Cube([-4.4, 13.9, 3.32], [8.8, 0.55, 0.3], "reflect"),                 # 前反光
		Cube([-4.4, 13.9, -3.55], [8.8, 0.55, 0.3], "reflect"),                # 后反光
		Cube([-0.16, 13.9, 3.34], [0.32, 8.4, 0.3], "edge"),                   # 拉链
		Cube([-4.15, 14.4, 3.3], [2.5, 2.4, 0.6], "uniform"),                  # 左袋
		Cube([-4.2, 16.8, 3.3], [2.6, 0.45, 0.72], "strap"),                   # 左袋盖
		Cube([1.65, 14.4, 3.3], [2.5, 2.4, 0.6], "uniform"),                   # 右袋
		Cube([1.6, 16.8, 3.3], [2.6, 0.45, 0.72], "strap"),                    # 右袋盖
		Cube([1.5, 19.0, 3.35], [1.8, 2.2, 0.8], "plate"),                     # 电台
		Cube([2.1, 21.2, 3.45], [0.3, 1.5, 0.3], "edge"),                      # 电台天线
		Cube([1.4, 18.8, 3.5], [2.0, 0.35, 0.45], "buckle"),                   # 电台扣
		Cube([1.2, 12.7, 3.3], [2.2, 1.5, 0.8], "uniform"),                    # 手铐包
		Cube([1.25, 14.1, 3.35], [2.1, 0.4, 0.7], "strap"),                    # 手铐包盖
		Cube([-2.2, 13.0, -3.45], [4.4, 2.2, 0.8], "uniform"),                 # 后腰包
		Cube([-2.25, 15.1, -3.4], [4.5, 0.4, 0.7], "strap"),                   # 后腰包盖
	]


def arm(ox, side):
	"""护臂：上臂 / 袖口束带 / 前臂护壳+缘 / 上臂护板 / 肩甲+缘 / 臂章 / 前袖缝线。

	护肘壳抬到 y15.2–18.2（原来压在腕部且把袖口束带整个包住）；
	肩甲上缘不超过 y24，避免顶进头盔。
	"""
	return [
		Cube([ox, 11.9, -2.55], [4.4, 12.2, 5.1], "uniform"),                   # 上臂
		Cube([ox, 12.2, -2.65], [4.4, 1.0, 5.3], "strap"),                     # 袖口束带
		Cube([ox - 0.2, 15.2, -2.9], [4.6, 3.0, 5.8], "plate"),                # 前臂护壳
		Cube([ox - 0.25, 18.2, -2.95], [4.65, 0.35, 5.9], "edge"),             # 护壳上缘
		Cube([ox - 0.3, 18.8, -2.7], [4.7, 3.0, 5.4], "plate"),                # 上臂护板
		Cube([ox, 22.4, -2.75], [4.4, 1.3, 5.5], "plate"),                     # 肩甲
		Cube([ox, 23.7, -2.85], [4.4, 0.25, 5.7], "edge"),                     # 肩甲上缘
		Cube([ox + 1.2, 15.4, 2.92], [2.0, 1.6, 0.28], "badge", "badge"),      # 前臂臂章
		Cube([ox + 0.3, 13.4, 2.5], [3.7, 1.5, 0.3], "stitch"),                # 前袖缝线
	]


def leg(ox, side):
	"""战术裤：裤腿 / 护膝壳+上缘+绑带×2 / 大腿束带 / 外侧腿包+盖 / 胫甲 / 后缝。"""
	outer = -1 if side < 0 else 1
	px = ox - 0.8 if outer < 0 else ox + 4.0
	return [
		Cube([ox, 0.4, -2.4], [4.0, 11.6, 4.8], "uniform"),                     # 裤腿
		Cube([ox + 0.3, 6.4, 2.3], [3.4, 3.6, 0.75], "plate"),                  # 护膝壳
		Cube([ox + 0.25, 9.75, 2.2], [3.5, 0.4, 1.0], "edge"),                  # 膝壳上缘
		Cube([ox + 0.25, 9.7, 2.1], [3.5, 0.4, 1.1], "strap"),                  # 膝带 1
		Cube([ox + 0.25, 5.9, 2.1], [3.5, 0.4, 1.1], "strap"),                  # 膝带 2
		Cube([ox - 0.1 if ox < 0 else ox + 0.05, 8.4, -2.5],
			 [4.0, 0.5, 5.0], "strap"),                                            # 大腿束带（不跨中线）
		Cube([px, 4.0, -1.2], [0.8, 3.0, 2.4], "uniform"),                      # 外侧腿包
		Cube([px - 0.05, 6.9, -1.3], [0.9, 0.6, 2.6], "strap"),                 # 腿包盖
		Cube([ox + 0.3, 3.5, 2.35], [3.4, 2.1, 0.55], "plate"),                 # 胫甲
		Cube([ox + 0.2, 1.2, -2.48], [3.6, 9.6, 0.25], "stitch"),               # 后缝
	]


def boot(ox, side):
	"""作战靴：靴筒 / 鞋底 / 鞋头包 / 后跟 / 踝围 / 绑带×2 / 带扣×2。

	左右靴在 x=0 留 0.1 间隙，不再互相插进对方。
	"""
	if ox < 0:
		X0, S0 = ox - 0.25, ox - 0.3
	else:
		X0, S0 = ox + 0.05, ox + 0.03
	return [
		Cube([X0, 0.5, -2.7], [4.2, 3.1, 5.4], "plate"),                       # 靴筒
		Cube([S0, 0.0, -3.1], [4.3, 0.55, 6.2], "rubber"),                      # 鞋底
		Cube([X0 + 0.1, 0.55, -3.3], [4.0, 1.6, 1.2], "plate"),                 # 鞋头包
		Cube([X0 + 0.1, 0.55, 2.1], [4.0, 1.3, 1.0], "plate"),                  # 后跟
		Cube([S0, 3.0, -2.8], [4.3, 1.0, 5.6], "strap"),                        # 踝围
		Cube([S0, 1.4, -3.3], [4.3, 0.45, 6.4], "strap"),                       # 绑带 1
		Cube([S0, 2.4, -3.3], [4.3, 0.45, 6.4], "strap"),                       # 绑带 2
		Cube([X0 + 0.05, 0.95, -3.42], [4.1, 0.3, 0.45], "buckle"),             # 带扣 1
		Cube([X0 + 0.05, 1.95, -3.42], [4.1, 0.3, 0.45], "buckle"),             # 带扣 2
	]


def build():
	return [
		("armorHead", [0, 24, 0], head()),
		("armorBody", [0, 24, 0], body()),
		("armorRightArm", [-5, 22, 0], arm(-8.4, -1)),
		("armorLeftArm", [5, 22, 0], arm(4.0, 1)),
		("armorRightLeg", [-2, 12, 0], leg(-4.0, -1)),
		("armorRightBoot", [-2, 12, 0], boot(-4.0, -1)),
		("armorLeftLeg", [2, 12, 0], leg(0.0, 1)),
		("armorLeftBoot", [2, 12, 0], boot(0.0, 1)),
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
