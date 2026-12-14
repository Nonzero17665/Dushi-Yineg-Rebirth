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


def box(a, b, region):
    return {
        "from": list(a), "to": list(b),
        "faces": {f: {"uv": region, "texture": "#layer0"}
                  for f in ("north", "south", "east", "west", "up", "down")},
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
    """等距缠带：五次，细而亮。"""
    out = []
    for i in range(5):
        y = y0 + (y1 - y0) * (i + 0.5) / 5.0
        out.append(box((x - 0.35, y, x - 0.35), (x + w + 0.35, y + 0.55, x + w + 0.35),
                       uv(DARK, 2, 2, 14, 6)))
    return out


def pommel_gem(y=1.2):
    return box((7.55, y, 7.55), (8.45, y + 1.4, 8.45), accent_region())


def fuller(y0, y1):
    """刀身血槽：一条窄高光。"""
    return box((7.7, y0, 8.86), (8.3, y1, 9.0), uv(ACCENT, 2, 4, 12, 28))


def weapon_elements(kind, top=16.0):
    m, a, h, d = metal_region(), accent_region(), handle_region(), dark_region()
    base = [box((6.8, 0, 6.8), (9.2, 1.8, 9.2), h), pommel_gem(),
            box((7.2, 1.8, 7.2), (8.8, 5.2, 8.8), h)]
    base += detail_wraps(2.2, 5.0)
    base.append(box((6.3, 4.8, 6.3), (9.7, 5.6, 9.7), a))

    if kind == "blade":
        base += [box((7.2, 5.6, 7.2), (8.8, 12.8, 8.8), m), fuller(6.2, 12.2),
                 box((7.4, 12.8, 7.4), (8.6, top, 8.6), m),
                 box((8.0, 13.2, 8.55), (8.5, top - 0.6, 8.75), a),
                 box((5.6, 5.0, 6.8), (6.4, 6.2, 9.2), a),
                 box((9.6, 5.0, 6.8), (10.4, 6.2, 9.2), a)]
    elif kind == "baton":
        base += [box((7.1, 5.6, 7.1), (8.9, 12.8, 8.9), m),
                 box((6.5, 12.8, 6.5), (9.5, 13.7, 9.5), a),
                 box((7.4, 13.7, 7.4), (8.6, top, 8.6), m),
                 box((7.8, 14.2, 8.55), (8.3, top - 0.4, 8.75), a),
                 box((6.7, 6.2, 7.6), (7.0, 11.6, 8.4), a)]
    elif kind == "pole":
        base += [box((7.0, 5.6, 7.0), (9.0, 13.2, 9.0), m),
                 box((6.2, 13.2, 6.2), (9.8, 14.0, 9.8), a),
                 box((4.8, 14.0, 6.8), (11.2, 15.0, 9.2), m),
                 box((5.6, 15.0, 7.0), (10.4, top, 9.0), a),
                 box((7.6, 6.4, 8.85), (8.3, 12.8, 9.05), a)]
    elif kind == "lance":
        base += [box((7.2, 5.6, 7.2), (8.8, 11.8, 8.8), m),
                 box((6.4, 11.8, 6.4), (9.6, 12.6, 9.6), a),
                 box((5.2, 12.6, 7.0), (6.6, 14.8, 9.0), m),
                 box((9.4, 12.6, 7.0), (10.8, 14.8, 9.0), m),
                 box((7.3, 12.6, 7.3), (8.7, 15.4, 8.7), m),
                 box((7.6, 15.4, 7.6), (8.4, top, 8.4), a)]
    elif kind == "hammer":
        base += [box((7.2, 5.6, 7.2), (8.8, 9.2, 8.8), m),
                 box((4.4, 9.2, 6.0), (11.6, 13.4, 10.0), m),
                 box((5.0, 13.4, 6.4), (11.0, 14.2, 9.6), a),
                 box((6.8, 14.2, 7.2), (9.2, top, 9.0), m),
                 box((5.0, 10.0, 9.9), (11.0, 11.0, 10.15), a)]
    elif kind == "umbrella":
        base += [box((7.4, 5.6, 7.4), (8.6, 10.6, 8.6), m),
                 box((5.6, 10.6, 5.6), (10.4, 11.4, 10.4), a),
                 box((7.0, 11.4, 7.0), (9.0, top, 9.0), m),
                 box((7.6, 12.0, 8.85), (8.3, top - 0.6, 9.05), a),
                 box((5.2, 10.6, 7.4), (5.8, 11.4, 8.6), m),
                 box((10.2, 10.6, 7.4), (10.8, 11.4, 8.6), m)]
    else:  # bat
        base += [box((7.0, 5.6, 7.0), (9.0, 12.8, 9.0), m),
                 box((6.6, 12.8, 6.6), (9.4, 14.6, 9.4), m),
                 box((6.8, 14.6, 6.8), (9.2, top, 9.2), a),
                 box((7.6, 6.4, 8.85), (8.4, 12.2, 9.05), a)]
    return base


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
        model_path.write_text(json.dumps(data, ensure_ascii=False, indent="\t") + "\n", encoding="utf-8")
        print(f"{name}: {len(data['elements'])} 段 / 64x64 图集")


if __name__ == "__main__":
    main()
