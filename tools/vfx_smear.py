"""生成挥击抹痕贴图：一道从"头亮"到"尾淡"的弧形光带。

为什么不用现成的 slash.png：那张是"一道细月牙"，适合命中时点在目标身上；
挥击需要的是"从手上扫过去的一条面"，头宽尾窄、带扇形展开，才能在
跟着镜头旋转时不显得像一根细线。

输出：assets/dushiyineng/textures/vfx/swing_smear.png（128×128，白 alpha，
运行时用顶点色上色，一张贴图服务所有元素家族）。

用法：python -I tools/vfx_smear.py
"""
from __future__ import annotations

import math
import pathlib

import numpy as np
from PIL import Image

SIZE = 128
RADIUS_IN = 26.0
RADIUS_OUT = 62.0
SWEEP = math.radians(118.0)  # 总扫角：太窄像刀片，太宽像圆环
HEAD_FRACTION = 0.72  # 弧尾比例：0.72 = 头亮区占 72%，尾 28% 渐隐


def build() -> Image.Image:
    yy, xx = np.mgrid[0:SIZE, 0:SIZE].astype(np.float64)
    # 以图像中心为圆心，+X 为 0 角，弧线关于 +X 对称
    dx = xx - (SIZE - 1) / 2.0
    dy = yy - (SIZE - 1) / 2.0
    radius = np.sqrt(dx * dx + dy * dy)
    angle = np.arctan2(-dy, dx)  # 屏幕 y 向下，翻过来让"上"是正角

    # 径向：内缘软、外缘利；中段最厚
    inner = np.clip((radius - RADIUS_IN) / 5.0, 0.0, 1.0)
    outer = np.clip((RADIUS_OUT - radius) / 9.0, 0.0, 1.0)
    radial = inner * outer

    # 扫角：约在 ±SWEEP/2 之间，超出的直接归零
    half = SWEEP / 2.0
    along = np.clip((half - np.abs(angle)) / math.radians(6.0), 0.0, 1.0)

    # 头尾：u=0 是弧尾（-half，几乎透明），u=1 是弧头（+half，最亮）。
    # 用单向渐隐而不是两端收尖：挥击的方向感来自"尾被甩在身后"。
    u = np.clip((angle + half) / SWEEP, 0.0, 1.0)
    head = u ** 0.85
    taper = np.clip(u / 0.10, 0.0, 1.0)

    # 亮芯：贴在中线上的一条更亮的带
    core_r = (RADIUS_IN + RADIUS_OUT) / 2.0
    core = np.exp(-((radius - core_r) / 5.0) ** 2) * 0.55

    alpha = radial * along * head * taper
    alpha = np.clip(alpha * (0.72 + core), 0.0, 1.0)
    # 轻微过曝，让加法混合叠起来更像"光"
    alpha = np.clip(alpha * 1.15, 0.0, 1.0)

    rgb = np.full((SIZE, SIZE, 3), 255, dtype=np.uint8)
    a = (alpha * 255.0).astype(np.uint8)
    return Image.fromarray(np.dstack([rgb, a]), mode="RGBA")


def main() -> None:
    out = pathlib.Path(
        "src/main/resources/assets/dushiyineng/textures/vfx/swing_smear.png"
    )
    out.parent.mkdir(parents=True, exist_ok=True)
    image = build()
    image.save(out)
    preview = pathlib.Path("build/vfx-preview/swing_smear.png")
    preview.parent.mkdir(parents=True, exist_ok=True)
    image.save(preview)
    print(f"wrote {out} ({out.stat().st_size} bytes)")


if __name__ == "__main__":
    main()
