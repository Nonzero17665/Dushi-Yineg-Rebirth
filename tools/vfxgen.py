"""生成技能序列帧贴图（仅用于本项目的美术资源，不参与运行时构建）。

四张已有的 4×4 序列帧是先前的产物；这里补上暗影、极速、共振三系，
统一 256×256、16 帧、4×4 排布，风格与现有电弧/空间序列保持一致：
低分辨率像素画 + 多层柔光，方便在 2～4 格的世界尺寸里仍保留轮廓。

用法：python tools/vfxgen.py
"""

from __future__ import annotations

import math
import random
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "src" / "main" / "resources" / "assets" / "dushiyineng" / "textures" / "vfx"
SIZE = 64
SS = 4  # 超采样倍数
FRAMES = 16
COLS = 4


def _canvas() -> tuple[Image.Image, ImageDraw.ImageDraw]:
    image = Image.new("RGBA", (SIZE * SS, SIZE * SS), (0, 0, 0, 0))
    return image, ImageDraw.Draw(image)


def _down(image: Image.Image) -> Image.Image:
    return image.resize((SIZE, SIZE), Image.Resampling.LANCZOS)


def _radial(size: int, color: tuple[int, int, int], power: float = 1.0) -> Image.Image:
    """中心亮、边缘透明的径向渐变。"""
    image = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    pixels = image.load()
    half = size / 2
    for y in range(size):
        for x in range(size):
            distance = math.hypot(x - half + 0.5, y - half + 0.5) / half
            alpha = max(0.0, 1.0 - distance) ** power
            pixels[x, y] = (*color, int(255 * alpha))
    return image


def _shadow_frame(frame: int) -> Image.Image:
    image, draw = _canvas()
    cx = cy = SIZE * SS / 2
    # 暗紫底色：外圈有光，中心是真正压暗的核。
    glow = _radial(SIZE * SS, (82, 38, 138), 2.5)
    image.alpha_composite(glow)
    phase = frame / FRAMES * math.tau
    for index in range(5):
        base_angle = math.tau * index / 5 + phase * 0.55
        points = []
        for step in range(34):
            t = step / 33
            radius = (SIZE * SS * 0.06) + (SIZE * SS * 0.36) * t
            angle = base_angle + t * 1.55
            # 越靠外越散，形成被拖拽的烟尾。
            jitter = math.sin(t * 9.0 + index * 1.7 + phase) * (SIZE * SS * 0.012) * t
            points.append((cx + math.cos(angle) * (radius + jitter),
                           cy + math.sin(angle) * (radius + jitter)))
        draw.line(points, fill=(18, 7, 30, 220), width=7 * SS, joint="curve")
        draw.line(points, fill=(118, 62, 184, 210), width=2 * SS, joint="curve")
    # 中心压黑，边缘留一圈紫色亮边。
    core = _radial(SIZE * SS, (8, 2, 16), 1.4)
    core = core.resize((int(SIZE * SS * 0.55), int(SIZE * SS * 0.55)), Image.Resampling.LANCZOS)
    image.alpha_composite(core, (int(cx - core.width / 2), int(cy - core.height / 2)))
    image = image.filter(ImageFilter.GaussianBlur(0.65 * SS))
    # 只保留中心区域，避免方形切边。
    mask = _radial(SIZE * SS, (255, 255, 255), 1.0)
    image.putalpha(Image.composite(image.getchannel("A"), Image.new("L", image.size, 0), mask.getchannel("A")))
    return _down(image)


def _speed_frame(frame: int) -> Image.Image:
    image, draw = _canvas()
    cx = cy = SIZE * SS / 2
    phase = frame / FRAMES * math.tau
    glow = _radial(SIZE * SS, (40, 132, 200), 3.0)
    image.alpha_composite(glow)
    random.seed(731 + frame)
    for index in range(24):
        angle = phase + math.tau * index / 24 + random.uniform(-0.08, 0.08)
        inner = SIZE * SS * (0.035 + random.random() * 0.06)
        outer = SIZE * SS * (0.28 + random.random() * 0.14)
        width = max(1, int((1.0 + (index % 3)) * SS // 2))
        start = (cx + math.cos(angle) * inner, cy + math.sin(angle) * inner)
        end = (cx + math.cos(angle) * outer, cy + math.sin(angle) * outer)
        draw.line((start, end), fill=(220, 250, 255, 220), width=max(1, width))
    # 前缘更亮的几道细线。
    for index in range(6):
        angle = phase + math.tau * index / 6 + 0.2
        draw.line((cx + math.cos(angle) * SIZE * SS * 0.02, cy + math.sin(angle) * SIZE * SS * 0.02,
                   cx + math.cos(angle) * SIZE * SS * 0.44, cy + math.sin(angle) * SIZE * SS * 0.44),
                  fill=(255, 255, 255, 230), width=SS)
    core = _radial(SIZE * SS, (235, 255, 255), 1.4).resize(
        (int(SIZE * SS * 0.35), int(SIZE * SS * 0.35)), Image.Resampling.LANCZOS)
    image.alpha_composite(core, (int(cx - core.width / 2), int(cy - core.height / 2)))
    image = image.filter(ImageFilter.GaussianBlur(0.65 * SS))
    mask = _radial(SIZE * SS, (255, 255, 255), 1.2)
    image.putalpha(Image.composite(image.getchannel("A"), Image.new("L", image.size, 0), mask.getchannel("A")))
    return _down(image)


def _sonic_frame(frame: int) -> Image.Image:
    image, draw = _canvas()
    cx = cy = SIZE * SS / 2
    phase = frame / FRAMES * math.tau
    glow = _radial(SIZE * SS, (92, 52, 178), 2.2)
    image.alpha_composite(glow)
    # 三圈被声压压扁的环，随帧向外推。
    for ring in range(3):
        radius = SIZE * SS * (0.08 + ring * 0.115) * (1.0 + 0.08 * math.sin(phase + ring))
        squash = 1.0 - ring * 0.08
        box = [cx - radius, cy - radius * squash, cx + radius, cy + radius * squash]
        draw.ellipse(box, outline=(202, 166, 255, 225 - ring * 24), width=max(1, (3 - ring) * SS))
    # 外侧声刺：从中心往外抽出的短线。
    for index in range(10):
        angle = phase * 1.4 + math.tau * index / 10
        outer = SIZE * SS * (0.30 + 0.10 * math.sin(phase + index))
        draw.line((cx + math.cos(angle) * SIZE * SS * 0.05,
                   cy + math.sin(angle) * SIZE * SS * 0.05,
                   cx + math.cos(angle) * outer,
                   cy + math.sin(angle) * outer),
                  fill=(225, 205, 255, 130), width=SS)
    core = _radial(SIZE * SS, (245, 235, 255), 1.2).resize(
        (int(SIZE * SS * 0.28), int(SIZE * SS * 0.28)), Image.Resampling.LANCZOS)
    image.alpha_composite(core, (int(cx - core.width / 2), int(cy - core.height / 2)))
    image = image.filter(ImageFilter.GaussianBlur(0.8 * SS))
    mask = _radial(SIZE * SS, (255, 255, 255), 1.1)
    image.putalpha(Image.composite(image.getchannel("A"), Image.new("L", image.size, 0), mask.getchannel("A")))
    return _down(image)


def build(name: str, make_frame) -> None:
    sheet = Image.new("RGBA", (SIZE * COLS, SIZE * COLS), (0, 0, 0, 0))
    for frame in range(FRAMES):
        tile = make_frame(frame)
        column = frame % COLS
        row = frame // COLS
        sheet.alpha_composite(tile, (column * SIZE, row * SIZE))
    path = OUT / f"{name}.png"
    sheet.save(path)
    print(path)


if __name__ == "__main__":
    build("shadow_sheet", _shadow_frame)
    build("speed_sheet", _speed_frame)
    build("sonic_sheet", _sonic_frame)
