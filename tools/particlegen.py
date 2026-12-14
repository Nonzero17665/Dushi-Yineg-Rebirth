"""生成 P0 粒子贴图：血滴 / 碎片 / 火花 / 烟 / 光点 / 暴击星。

全部是白灰贴图 + alpha，具体颜色由粒子代码 setColor 上色。
输出到 assets/dushiyineng/textures/particle/，并写 particles/*.json。
运行：python -I tools/particlegen.py
"""

from __future__ import annotations

import json
import math
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[1]
TEX = ROOT / "src/main/resources/assets/dushiyineng/textures/particle"
JSON = ROOT / "src/main/resources/assets/dushiyineng/particles"


def save(im, name):
	im.save(TEX / f"{name}.png")


def blood(i):
	im = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
	d = ImageDraw.Draw(im)
	rng = np.random.default_rng(100 + i)
	cx = 3 + int(rng.integers(0, 2))
	d.ellipse((cx - 1, 2, cx + 1, 6), fill=(255, 255, 255, 255))
	d.line((cx, 0, cx, 3), fill=(230, 230, 230, 220))
	d.point((cx - 2, 5), fill=(220, 220, 220, 200))
	d.point((cx + 2, 4), fill=(210, 210, 210, 180))
	return im


def shard(i):
	im = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
	d = ImageDraw.Draw(im)
	rng = np.random.default_rng(200 + i)
	for _ in range(2):
		x = int(rng.integers(1, 5))
		y = int(rng.integers(1, 5))
		pts = [(x, y), (x + 3, y + 1), (x + 2, y + 4), (x, y + 3)]
		d.polygon(pts, fill=(255, 255, 255, 235))
		d.line((x + 1, y + 1, x + 2, y + 3), fill=(190, 190, 190, 220))
	return im


def spark(i):
	im = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
	d = ImageDraw.Draw(im)
	c = 3 + i
	d.line((c - 3, 3, c + 3, 3), fill=(255, 255, 255, 240))
	d.line((c, 0, c, 6), fill=(255, 255, 255, 240))
	d.ellipse((c - 1, 2, c + 1, 4), fill=(255, 255, 255, 255))
	d.point((c - 2, 1), fill=(220, 220, 220, 180))
	d.point((c + 2, 5), fill=(220, 220, 220, 180))
	return im


def star():
	im = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
	d = ImageDraw.Draw(im)
	d.line((0, 3, 7, 3), fill=(255, 255, 255, 235))
	d.line((3, 0, 3, 7), fill=(255, 255, 255, 235))
	d.line((1, 1, 6, 6), fill=(240, 240, 240, 190))
	d.line((6, 1, 1, 6), fill=(240, 240, 240, 190))
	d.ellipse((2, 2, 5, 5), fill=(255, 255, 255, 255))
	return im


def smoke(i):
	# 16x16 软团：两层径向梯度 + 少量噪声，整体压成灰白 alpha
	rng = np.random.default_rng(300 + i)
	size = 16
	yy, xx = np.mgrid[0:size, 0:size]
	cx = 7.5 + rng.normal(0, 1.2)
	cy = 7.5 + rng.normal(0, 1.2)
	r = np.sqrt((xx - cx) ** 2 + (yy - cy) ** 2) / (6.0 + rng.random())
	alpha = np.clip(1.0 - r, 0.0, 1.0) ** 1.6
	alpha *= 0.75 + rng.random() * 0.25
	noise = rng.random((size, size)) * 0.25 + 0.75
	alpha *= noise
	arr = np.zeros((size, size, 4), dtype=np.uint8)
	arr[..., :3] = 255
	arr[..., 3] = (alpha * 255).astype(np.uint8)
	im = Image.fromarray(arr, "RGBA").filter(ImageFilter.GaussianBlur(0.6))
	return im


def mote(i):
	im = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
	d = ImageDraw.Draw(im)
	d.ellipse((2, 2, 5, 5), fill=(255, 255, 255, 235))
	d.ellipse((3, 3, 4, 4), fill=(255, 255, 255, 255))
	d.point((1, 3), fill=(220, 220, 220, 150))
	d.point((6, 4), fill=(220, 220, 220, 150))
	return im


def main():
	TEX.mkdir(parents=True, exist_ok=True)
	JSON.mkdir(parents=True, exist_ok=True)
	for i in range(3):
		save(blood(i), f"particle_blood_{i}")
		save(shard(i), f"particle_shard_{i}")
	for i in range(2):
		save(spark(i), f"particle_spark_{i}")
		save(mote(i), f"particle_mote_{i}")
	for i in range(4):
		save(smoke(i), f"particle_smoke_{i}")
	save(star(), "particle_star")

	groups = {
		"blood_drop": ["particle_blood_0", "particle_blood_1", "particle_blood_2"],
		"glass_shard": ["particle_shard_0", "particle_shard_1", "particle_shard_2"],
		"impact_spark": ["particle_spark_0", "particle_spark_1"],
		"guard_spark": ["particle_spark_0", "particle_spark_1"],
		"crit_star": ["particle_star"],
		"smoke_puff": ["particle_smoke_0", "particle_smoke_1", "particle_smoke_2", "particle_smoke_3"],
		"curse_mote_cyan": ["particle_mote_0", "particle_mote_1"],
		"curse_mote_violet": ["particle_mote_0", "particle_mote_1"],
		"curse_mote_dark": ["particle_mote_0", "particle_mote_1"],
	}
	for name, textures in groups.items():
		(JSON / f"{name}.json").write_text(
			json.dumps({"textures": [f"dushiyineng:{t}" for t in textures]}, indent="\t") + "\n",
			encoding="utf-8")
	print(f"粒子贴图 {len(list(TEX.glob('particle_*.png')))} 张 / 定义 {len(groups)} 个")


if __name__ == "__main__":
	main()
