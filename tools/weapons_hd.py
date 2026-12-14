"""按更高标准重绘武器图集并重建武器模型。

与旧版的区别：
  - 材质图集 32x32 -> 64x64，四个分区各自有斜面、刻纹、高光，不再是色块。
  - 几何从 5~7 段提升到 10~14 段：握柄缠带、尾锤镶件、护手侧翼、刀身血槽、尖端高光。
  - 保留每个原模型的 display（第一人称/第三人称/GUI 变换），不改手感视角。

从项目根目录运行：python -I tools/weapons_hd.py
"""

from __future__ import annotations

import json
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/dushiyineng"
TEX = ASSETS / "textures/item"
MODELS = ASSETS / "models/item"

# 64x64 图集分区：握柄 / 金属 / 高光镶件 / 深色握把
HANDLE = (0, 0, 16, 32)
METAL = (16, 0, 48, 64)
ACCENT = (48, 0, 64, 32)
DARK = (0, 32, 16, 64)

RAMPS = {
    "wood": ((60, 34, 19), (124, 76, 39), (184, 128, 70), (231, 189, 121)),
    "steel": ((35, 44, 54), (82, 100, 113), (145, 171, 181), (221, 238, 240)),
    "gold": ((74, 43, 16), (148, 91, 30), (216, 154, 55), (255, 224, 137)),
    "cyan": ((12, 48, 60), (24, 108, 126), (63, 191, 199), (173, 246, 238)),
    "violet": ((48, 24, 70), (94, 53, 139), (153, 99, 204), (224, 179, 249)),
    "red": ((62, 17, 28), (126, 32, 50), (200, 62, 78), (250, 145, 132)),
    "navy": ((18, 27, 46), (39, 60, 99), (79, 116, 166), (174, 198, 227)),
}

# 每把武器的材质配色，沿用 geargen 的设定归属，不抄任何参考项目的具体资源
PALETTE = {
    "training_wood_sword": "wood", "bamboo_sword": "wood",
    "aluminum_bat": "steel", "folding_umbrella": "navy", "long_umbrella": "navy",
    "riot_baton": "navy", "carbon_baton": "steel", "stun_baton": "cyan",
    "piezo_blade": "cyan", "highfreq_blade": "cyan", "memory_pole": "violet",
    "reflex_blade": "steel", "suppressor_rod": "navy", "phase_blade": "violet",
    "inertia_lance": "gold", "gravity_hammer": "red", "zero_lance": "cyan",
}


def uv(rect, x0, y0, x1, y1):
    """在分区内取子矩形，转成模型 UV。"""
    rx0, ry0, rx1, ry1 = rect
    return [rx0 + x0, ry0 + y0, rx0 + x1, ry0 + y1]


def face_uvs(a, b, region):
    """按面实际尺寸取 UV，而不是每个面都铺满整块材质区。

    参考项目用 block model 的核心优势就在这里：1.6 格宽的窄刃不能吃满 32 像素的
    金属纹理，否则拉丝纹被压成竖条。这里按 2 像素/格取 UV，铺到分区内的子矩形。
    """
    rx0, ry0, rx1, ry1 = region
    x0, y0, z0 = a
    x1, y1, z1 = b
    w, h, dep = x1 - x0, y1 - y0, z1 - z0
    px_per_unit = 2.0

    def rect(uw, uh):
        # 从分区左上角起铺，超出则收回（不越界到别的材质区）
        uw = min(uw, rx1 - rx0)
        uh = min(uh, ry1 - ry0)
        return [rx0, ry0, rx0 + uw, ry0 + uh]

    return {
        "north": rect(w * px_per_unit, h * px_per_unit),
        "south": rect(w * px_per_unit, h * px_per_unit),
        "east":  rect(dep * px_per_unit, h * px_per_unit),
        "west":  rect(dep * px_per_unit, h * px_per_unit),
        "up":    rect(w * px_per_unit, dep * px_per_unit),
        "down":  rect(w * px_per_unit, dep * px_per_unit),
    }


def box(a, b, region):
    return {
        "from": list(a), "to": list(b),
        "faces": {f: {"uv": uv_rect, "texture": "#layer0"}
                  for f, uv_rect in face_uvs(a, b, region).items()},
    }


def metal_region():
    return uv(METAL, 0, 0, 32, 64)


def accent_region():
    return uv(ACCENT, 0, 0, 16, 32)


def handle_region():
    return uv(HANDLE, 0, 0, 16, 32)


def dark_region():
    return uv(DARK, 0, 0, 16, 32)


def detail_wraps(y0, y1, x=7.0, w=2.0):
    """等距缠带：四次，略宽于握柄即可，不要做成大底座。"""
    out = []
    for i in range(4):
        y = y0 + (y1 - y0) * (i + 0.5) / 4.0
        out.append(box((x - 0.12, y, x - 0.12), (x + w + 0.12, y + 0.38, x + w + 0.12),
                       uv(DARK, 2, 2, 14, 6)))
    return out


def pommel_gem(y=1.2):
    return box((7.55, y, 7.55), (8.45, y + 1.4, 8.45), accent_region())


def fuller(y0, y1):
    """刀身血槽：一条窄高光。"""
    return box((7.7, y0, 8.86), (8.3, y1, 9.0), uv(ACCENT, 2, 4, 12, 28))


def weapon_elements(kind, top=16.0):
    """按兵器真实剪影建模。

    原则：主体形状优先，细节其次。之前把 13 段全堆在握柄缠带上，
    刀身仍是方柱 —— 那是"堆细节掩盖形状错误"，这版反过来。
    """
    m, a, h, d = metal_region(), accent_region(), handle_region(), dark_region()
    grip = [
        box((6.9, 0, 6.9), (9.1, 1.5, 9.1), d),
        box((7.4, 1.5, 7.4), (8.6, 4.8, 8.6), h),
        pommel_gem(),
    ]
    grip += detail_wraps(1.9, 4.6)

    if kind == "blade":
        # 剑：横向护手 + 扁平且逐段收窄的刀身 + 尖端，不是方柱
        return grip + [
            box((4.9, 4.8, 7.1), (11.1, 5.6, 8.9), a),          # 护手横梁
            box((4.9, 5.6, 7.1), (5.7, 6.4, 8.9), a),            # 护手左翘
            box((10.3, 5.6, 7.1), (11.1, 6.4, 8.9), a),          # 护手右翘
            box((7.1, 5.6, 7.62), (8.9, 9.6, 8.38), m),          # 刃根（宽1.8 厚0.76）
            box((7.3, 9.6, 7.68), (8.7, 12.6, 8.32), m),         # 刃中（宽1.4）
            box((7.5, 12.6, 7.74), (8.5, 14.8, 8.26), m),        # 刃前（宽1.0）
            box((7.85, 14.8, 7.85), (8.15, top, 8.15), m),       # 尖
            box((7.88, 6.2, 8.38), (8.12, 12.0, 8.45), a),       # 血槽
        ]

    if kind == "lance":
        # 枪：细杆 + 带倒刺的锥形枪尖，不是方块十字
        return grip + [
            box((7.5, 4.8, 7.5), (8.5, 11.4, 8.5), m),
            box((6.9, 11.4, 6.9), (9.1, 12.1, 9.1), a),           # 箍
            box((7.3, 12.1, 7.3), (8.7, 13.7, 8.7), m),           # 尖一段
            box((7.5, 13.7, 7.5), (8.5, 15.0, 8.5), m),           # 尖二段
            box((7.8, 15.0, 7.8), (8.2, top, 8.2), a),            # 尖
            box((5.9, 12.2, 7.6), (7.2, 13.0, 8.4), a),           # 左倒刺
            box((8.8, 12.2, 7.6), (10.1, 13.0, 8.4), a),          # 右倒刺
        ]

    if kind == "hammer":
        # 锤：细柄 + 横向配重锤头（中间窄、两端加宽），不是一整块砖
        return grip + [
            box((7.4, 4.8, 7.4), (8.6, 10.3, 8.6), m),
            box((7.0, 10.3, 7.0), (9.0, 11.0, 9.0), a),
            box((5.6, 11.0, 6.9), (10.4, 14.4, 9.1), m),         # 锤头主体
            box((4.3, 11.7, 6.5), (5.6, 13.8, 9.5), m),          # 左配重
            box((10.4, 11.7, 6.5), (11.7, 13.8, 9.5), m),        # 右配重
            box((5.6, 14.4, 7.4), (10.4, 15.1, 8.6), a),         # 顶脊
            box((5.8, 12.0, 9.1), (10.2, 13.6, 9.3), a),         # 侧面镶条
        ]

    if kind == "umbrella":
        # 伞：弯钩柄 + 四层递缩伞骨（半收拢锥台），不是十字平台
        return grip + [
            box((6.4, 0, 7.4), (8.6, 1.0, 8.6), d),              # 弯钩
            box((7.5, 4.8, 7.5), (8.5, 12.0, 8.5), m),
            box((4.9, 12.0, 4.9), (11.1, 12.6, 11.1), m),        # 伞沿
            box((5.7, 12.8, 5.7), (10.3, 13.4, 10.3), a),
            box((6.5, 13.6, 6.5), (9.5, 14.2, 9.5), m),
            box((7.2, 14.4, 7.2), (8.8, 15.0, 8.8), a),
            box((7.7, 15.0, 7.7), (8.3, top, 8.3), m),           # 伞尖
        ]

    if kind == "pole":
        # 长棍：细长杆 + 两端金属箍
        return grip + [
            box((7.4, 4.8, 7.4), (8.6, 15.0, 8.6), m),
            box((7.0, 5.2, 7.0), (9.0, 5.8, 9.0), a),
            box((7.0, 13.6, 7.0), (9.0, 14.2, 9.0), a),
            box((7.7, 15.0, 7.7), (8.3, top, 8.3), m),
        ]

    # baton / bat：明确递粗，末端略膨
    if kind == "bat":
        return grip + [
            box((7.3, 4.8, 7.3), (8.7, 6.6, 8.7), m),
            box((6.7, 6.6, 6.7), (9.3, 12.4, 9.3), m),
            box((6.9, 12.4, 6.9), (9.1, 15.2, 9.1), a),
            box((7.2, 15.2, 7.2), (8.8, top, 8.8), m),
        ]
    return grip + [
        box((7.3, 4.8, 7.3), (8.7, 11.8, 8.7), m),
        box((6.9, 11.8, 6.9), (9.1, 13.4, 9.1), a),
        box((7.4, 13.4, 7.4), (8.6, top, 8.6), m),
    ]


KIND = {
    "training_wood_sword": "blade", "bamboo_sword": "blade", "reflex_blade": "blade",
    "piezo_blade": "blade", "highfreq_blade": "blade", "phase_blade": "blade",
    "aluminum_bat": "bat", "riot_baton": "baton", "carbon_baton": "baton",
    "stun_baton": "baton", "memory_pole": "pole", "inertia_lance": "lance",
    "zero_lance": "lance", "gravity_hammer": "hammer",
    "folding_umbrella": "umbrella", "long_umbrella": "umbrella",
}


def draw_atlas(palette):
    ramp = RAMPS[palette]
    outline = tuple(max(0, c - 28) for c in ramp[0]) + (255,)
    shadow, base, light = [tuple(c) + (255,) for c in ramp[:3]]
    glint = tuple(min(255, c + 25) for c in ramp[3]) + (255,)

    im = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)

    # 金属区：底色 + 斜向刻纹 + 纵向高光
    d.rectangle(METAL, fill=outline)
    d.rectangle((METAL[0] + 1, METAL[1] + 1, METAL[2] - 1, METAL[3] - 1), fill=base)
    for i in range(0, 48, 6):
        d.line((16 + i, 2, 26 + i, 62), fill=shadow, width=2)
        d.line((18 + i, 2, 28 + i, 62), fill=light, width=1)
    d.rectangle((21, 2, 24, 62), fill=glint)

    # 握柄区：横向缠带
    d.rectangle(HANDLE, fill=outline)
    d.rectangle((1, 1, 14, 30), fill=shadow)
    for y in range(2, 31, 5):
        d.rectangle((1, y, 14, y + 2), fill=base)
    d.rectangle((2, 2, 3, 30), fill=light)

    # 镶件区：菱形高光
    d.rectangle(ACCENT, fill=outline)
    d.rectangle((49, 1, 62, 30), fill=base)
    for y in range(4, 30, 8):
        d.polygon([(55, y), (59, y + 2), (55, y + 4), (51, y + 2)], fill=glint)

    # 深色区：交叉纹
    d.rectangle(DARK, fill=outline)
    d.rectangle((1, 33, 14, 62), fill=shadow)
    for y in range(34, 63, 6):
        d.line((2, y, 13, y + 3), fill=base, width=1)
        d.line((2, y + 3, 13, y), fill=base, width=1)
    return im


def main():
    for name, kind in KIND.items():
        tex_path = TEX / f"{name}_model.png"
        model_path = MODELS / f"{name}.json"
        if not tex_path.exists() or not model_path.exists():
            print("跳过（缺资源）", name)
            continue
        draw_atlas(PALETTE[name]).save(tex_path)
        data = json.loads(model_path.read_text(encoding="utf-8"))
        data["elements"] = weapon_elements(kind)
        # GUI 视角必须斜置：模型是沿 Y 轴竖着建的，轻微旋转只会看到刀身侧面（一根板）。
        # 原版剑的图标来自平面贴图，我们没有，所以靠 display 把宽面转向镜头。
        display = data.setdefault("display", {})
        display["gui"] = {
            "rotation": [12, -45, -28],
            "translation": [0, 1.5, 0],
            "scale": [0.85, 0.85, 0.85],
        }
        model_path.write_text(json.dumps(data, ensure_ascii=False, indent="\t") + "\n", encoding="utf-8")
        print(f"{name}: {len(data['elements'])} 段 / 64x64 图集")


if __name__ == "__main__":
    main()
