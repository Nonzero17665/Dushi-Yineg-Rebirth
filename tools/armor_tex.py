"""把六套护甲层贴图从 64x32 扩到 128x64。

geo 里造型件的 cube 比原版大一圈，unwrap 会超出 64x32；右半和下半用来放
造型件材质。扩展区取该套贴图的平均色做底，加同色系斜纹，保证和主体连续。

只读原图、只写扩展后的新文件，不改原 64x32 内容。
运行：python -I tools/armor_tex.py
"""

from __future__ import annotations

from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
ARMOR = ROOT / "src/main/resources/assets/dushiyineng/textures/models/armor"
SETS = ("school", "sports", "bureau", "lab", "night", "prototype")


def dominant(path):
	im = Image.open(path).convert("RGBA")
	pixels = [p for p in im.getdata() if p[3] > 8]
	if not pixels:
		return (90, 96, 110, 255)
	r = sum(p[0] for p in pixels) // len(pixels)
	g = sum(p[1] for p in pixels) // len(pixels)
	b = sum(p[2] for p in pixels) // len(pixels)
	return (r, g, b, 255)


def extend(path):
	base = Image.open(path).convert("RGBA")
	colour = dominant(path)
	dark = tuple(max(0, c - 26) for c in colour[:3]) + (255,)
	light = tuple(min(255, c + 22) for c in colour[:3]) + (255,)

	out = Image.new("RGBA", (128, 64), (0, 0, 0, 0))
	d = ImageDraw.Draw(out)

	# 右下三块空白区填底纹，供造型件采样
	for box in ((64, 0, 128, 64), (0, 32, 64, 64)):
		d.rectangle(box, fill=colour)
		x0, y0, x1, y1 = box
		for y in range(y0, y1, 4):
			d.line((x0, y, x1, y), fill=dark)
		for x in range(x0, x1, 6):
			d.line((x, y0, x, y1), fill=light)

	# 原 64x32 内容盖回左上，保持主体纹理不变
	out.alpha_composite(base, (0, 0))
	out.save(path)
	return len([p for p in base.getdata() if p[3] > 8])


def main():
	for name in SETS:
		for layer in ("1", "2"):
			path = ARMOR / f"{name}_layer_{layer}.png"
			if not path.exists():
				print("缺图", path.name)
				continue
			n = extend(path)
			print(f"{path.name}: 64x32 -> 128x64（原图 {n} 个不透明像素）")


if __name__ == "__main__":
	main()
