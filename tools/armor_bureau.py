"""第七分局（bureau）专属护甲 geo + 贴图。

设计定位：警用战术——战术头盔（护目镜/耳麦/头灯）、防暴背心（前后插板/MOLLE 带/肩带/
警徽/反光条）、护臂（护肘/臂章）、战术裤（护膝/侧袋）、作战靴（厚底/绑带）。

与之前的关键区别：
  - 独立 geo（geo/armor_bureau.geo.json），不和其他五套共用骨骼。
  - UV 由脚本按 box unwrap 自动打包到 128x128 画布，贴图按同一份布局绘制，
    几何与贴图由同一份数据生成 —— 不会再出现"贴图尺寸和模型脱节"。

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

CANVAS_W, CANVAS_H = 128, 128

# 材质：底色 / 暗边 / 高光
MATERIAL = {
    "plate": ((52, 64, 82), (26, 32, 42), (96, 112, 132)),
    "cloth": ((40, 44, 58), (20, 22, 30), (68, 74, 92)),
    "strap": ((26, 28, 34), (12, 13, 17), (52, 56, 66)),
    "glass": ((28, 58, 70), (10, 24, 32), (128, 220, 224)),
    "glow":  ((120, 240, 224), (40, 140, 140), (236, 255, 250)),
    "badge": ((214, 172, 78), (110, 82, 30), (255, 232, 156)),
    "reflect": ((198, 212, 222), (108, 122, 132), (246, 252, 255)),
    "rubber": ((30, 30, 36), (14, 14, 18), (58, 58, 68)),
}


class Cube:
    def __init__(self, origin, size, material, accent=False):
        self.origin = origin
        self.size = size
        self.material = material
        self.accent = accent      # 北面画识别符号（警徽/臂章）
        self.uv = None


def unwrap_size(size):
    """MC box unwrap：宽 2*(x+z)，高 (y+z)。"""
    sx, sy, sz = size
    return (2 * (sx + sz), sy + sz)


def pack(cubes, width=CANVAS_W):
    """简单 shelf 打包：按 unwrap 尺寸分行排列。"""
    x = y = 0
    row_h = 0
    for c in cubes:
        w, h = unwrap_size(c.size)
        w, h = int(w + 0.999), int(h + 0.999)
        if x + w > width:
            x = 0
            y += row_h
            row_h = 0
        c.uv = [x, y]
        x += w
        row_h = max(row_h, h)
    total_h = y + row_h
    if total_h > CANVAS_H:
        raise SystemExit(f"UV 打包超出画布高度：{total_h} > {CANVAS_H}")


def build_cubes():
    cubes = []

    # ---- 头盔 ----
    cubes.append(Cube([-4.5, 24.0, -4.5], [9.0, 8.6, 9.0], "plate", True))
    cubes.append(Cube([-3.8, 24.2, 4.3], [7.6, 3.4, 1.0], "plate"))
    cubes.append(Cube([-4.0, 27.0, 4.9], [8.0, 1.8, 0.6], "glass", True))
    cubes.append(Cube([-5.3, 26.0, -1.0], [0.9, 2.6, 2.2], "strap"))
    cubes.append(Cube([4.4, 26.0, -1.0], [0.9, 2.6, 2.2], "strap"))
    cubes.append(Cube([0.2, 32.4, -3.6], [0.6, 1.6, 0.6], "strap"))
    cubes.append(Cube([-1.0, 31.0, 4.7], [2.0, 1.0, 0.5], "glow"))

    # ---- 背心 ----
    cubes.append(Cube([-4.6, 11.8, -2.6], [9.2, 12.4, 5.2], "cloth"))
    cubes.append(Cube([-3.4, 14.0, 2.6], [6.8, 7.6, 0.7], "plate", True))
    cubes.append(Cube([-3.4, 14.0, -3.3], [6.8, 7.0, 0.7], "plate"))
    cubes.append(Cube([-4.2, 16.2, 2.9], [8.4, 0.5, 0.4], "strap"))
    cubes.append(Cube([-4.2, 18.0, 2.9], [8.4, 0.5, 0.4], "strap"))
    cubes.append(Cube([-3.6, 20.6, 2.4], [1.6, 3.2, 0.8], "strap"))
    cubes.append(Cube([2.0, 20.6, 2.4], [1.6, 3.2, 0.8], "strap"))
    cubes.append(Cube([-0.9, 19.4, 3.05], [1.8, 1.8, 0.3], "badge", True))
    cubes.append(Cube([-4.4, 13.0, 2.95], [8.8, 0.6, 0.25], "reflect"))

    # ---- 手臂 ----
    for ox in (-8.4, 4.0):
        cubes.append(Cube([ox, 11.8, -2.6], [4.6, 12.4, 5.2], "cloth"))
        cubes.append(Cube([ox - 0.3, 11.4, -2.9], [5.2, 3.2, 5.8], "plate"))
        cubes.append(Cube([ox + 1.1, 17.4, 2.9], [2.0, 2.0, 0.25], "badge", True))

    # ---- 腿 + 靴 ----
    for ox in (-4.0, 0.0):
        cubes.append(Cube([ox, 0.0, -2.4], [4.0, 12.0, 4.8], "cloth"))
        cubes.append(Cube([ox + 0.3, 6.4, 2.35], [3.4, 3.6, 0.7], "plate"))
        cubes.append(Cube([ox + 4.0, 4.0, 0.0], [0.7, 3.4, 2.4], "cloth"))
        # 靴筒跟着腿摆动：pivot 必须与腿同轴（髋部），否则绕脚底转会错位穿模
        cubes.append(Cube([ox + 0.1, 0.0, -2.6], [3.8, 3.4, 5.4], "plate"))
        cubes.append(Cube([ox + 0.0, -0.4, -2.9], [4.0, 0.7, 6.0], "rubber"))
        cubes.append(Cube([ox + 0.3, 2.2, 2.7], [3.4, 0.6, 0.5], "strap"))

    return cubes


def group_bones(cubes):
    """按部位分组（cube 顺序与 build_cubes 一致）。"""
    spec = [
        ("armorHead", [0, 24, 0], range(0, 7)),
        ("armorBody", [0, 24, 0], range(7, 16)),
        ("armorRightArm", [-5, 22, 0], range(16, 19)),
        ("armorLeftArm", [5, 22, 0], range(19, 22)),
        ("armorRightLeg", [-2, 12, 0], range(22, 25)),
        # 靴子 pivot 必须和腿同轴：GeoArmorRenderer 用腿的 rotation 驱动靴子
        ("armorRightBoot", [-2, 12, 0], range(25, 28)),
        ("armorLeftLeg", [2, 12, 0], range(28, 31)),
        ("armorLeftBoot", [2, 12, 0], range(31, 34)),
    ]
    bones = []
    for name, pivot, idx in spec:
        bones.append({
            "name": name,
            "pivot": pivot,
            "cubes": [{"origin": c.origin, "size": c.size, "uv": c.uv}
                      for c in (cubes[i] for i in idx)],
        })
    return bones


def draw_texture(cubes):
    """按同一份 UV 打包结果绘制贴图。"""
    im = Image.new("RGBA", (CANVAS_W, CANVAS_H), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)

    for c in cubes:
        base, dark, light = MATERIAL[c.material]
        u, v = c.uv
        w, h = unwrap_size(c.size)
        w, h = int(w + 0.999), int(h + 0.999)
        d.rectangle((u, v, u + w - 1, v + h - 1), fill=base)

        sx, sy, sz = c.size
        d_ = int(sz + 0.999)
        w_ = int(sx + 0.999)
        h_ = int(sy + 0.999)

        # 边缘压暗，形成体积
        d.rectangle((u, v, u + w - 1, v + h - 1), outline=dark)
        # 顶部/底部面（+Y / -Y）
        d.rectangle((u + d_, v, u + d_ + w_ - 1, v + d_ - 1), fill=light)
        # 北/南面：画材质细节
        north = (u + d_, v + d_, u + d_ + w_ - 1, v + d_ + h_ - 1)
        d.rectangle(north, fill=base)
        if c.material == "cloth":
            for yy in range(north[1], north[3], 2):
                d.line((north[0], yy, north[2], yy), fill=dark)
        elif c.material == "plate":
            d.line((north[0] + 1, north[1] + 1, north[2] - 1, north[1] + 1), fill=light)
            d.line((north[0] + 1, north[3] - 1, north[2] - 1, north[3] - 1), fill=dark)
        elif c.material == "glass":
            for i in range(-h_, w_ + h_, 4):
                d.line((north[0] + i, north[1], north[0] + i - h_, north[3]), fill=light)
        elif c.material == "strap":
            for yy in range(north[1] + 1, north[3], 3):
                d.line((north[0], yy, north[2], yy), fill=light)
        if c.accent and c.material == "badge":
            cx, cy = (north[0] + north[2]) // 2, (north[1] + north[3]) // 2
            d.ellipse((cx - 2, cy - 2, cx + 2, cy + 2), fill=dark)
            d.ellipse((cx - 1, cy - 1, cx + 1, cy + 1), fill=light)

    return im


def main():
    cubes = build_cubes()
    pack(cubes)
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
            "bones": group_bones(cubes),
        }],
    }
    (GEO / "armor_bureau.geo.json").write_text(
        json.dumps(geo, ensure_ascii=False, indent="\t") + "\n", encoding="utf-8")
    draw_texture(cubes).save(TEX / "bureau_layer_1.png")
    draw_texture(cubes).save(TEX / "bureau_layer_2.png")
    print(f"bureau：{len(cubes)} cube / {CANVAS_W}x{CANVAS_H}，geo + 两张贴图已生成")


if __name__ == "__main__":
    main()
