"""Generate the core skill-VFX textures at higher resolution.

All textures are white RGB + alpha so the runtime vertex tint decides the
element colour. Shapes are drawn at 4x and downsampled, with layered falloff,
filaments, cracks and facets rather than a single blurred blob.
"""
from __future__ import annotations

import math
import random
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "src/main/resources/assets/dushiyineng/textures/vfx"
SS = 4


def canvas(w: int, h: int):
    return Image.new("RGBA", (w * SS, h * SS), (0, 0, 0, 0)), (w, h)


def down(im, size):
    return im.resize(size, Image.LANCZOS)


def white(im):
    """Keep the silhouette, force RGB white so vertex colour tints it."""
    alpha = im.getchannel("A")
    out = Image.new("RGBA", im.size, (255, 255, 255, 0))
    out.putalpha(alpha)
    return out


def radial(size, power=2.0, lobes=0.0, seed=0):
    w = h = size * SS
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px = im.load()
    rng = random.Random(seed)
    phase = rng.random() * math.tau
    half = w / 2.0
    for y in range(h):
        for x in range(w):
            dx = (x - half + 0.5) / half
            dy = (y - half + 0.5) / half
            r = math.hypot(dx, dy)
            if r >= 1.0:
                continue
            a = (1.0 - r) ** power
            if lobes:
                angle = math.atan2(dy, dx)
                a *= 1.0 - lobes * (0.5 + 0.5 * math.cos(angle * 4.0 + phase))
            px[x, y] = (255, 255, 255, int(255 * max(0.0, min(1.0, a))))
    return down(im, (size, size))


def soft_glow():
    base = radial(128, 2.1, 0.20, 3)
    d = ImageDraw.Draw(base)
    # tiny inner core and four very soft anamorphic rays
    d.ellipse((52, 52, 76, 76), fill=(255, 255, 255, 220))
    return white(base)


def ring_strip():
    w, h = 256, 64
    im = Image.new("RGBA", (w * SS, h * SS), (0, 0, 0, 0))
    px = im.load()
    for y in range(h * SS):
        v = y / (h * SS - 1)
        # Radial profile only. Angular modulation belongs to RingFx.turbulence;
        # baking bright/dark lobes into the strip makes one side of every
        # shockwave read as larger than the other.
        radial_profile = math.exp(-((v - 0.52) / 0.22) ** 2)
        for x in range(w * SS):
            a = radial_profile * 0.94
            px[x, y] = (255, 255, 255, int(255 * max(0.0, min(1.0, a))))
    return down(im, (w, h))


def streak():
    w, h = 256, 32
    im = Image.new("RGBA", (w * SS, h * SS), (0, 0, 0, 0))
    px = im.load()
    rng = random.Random(11)
    fibers = [rng.uniform(0.25, 0.75) for _ in range(9)]
    for y in range(h * SS):
        v = y / (h * SS - 1)
        for x in range(w * SS):
            u = x / (w * SS - 1)
            core = math.exp(-((v - 0.5) / (0.10 + 0.10 * (1.0 - u))) ** 2)
            tail = (1.0 - u) ** 1.4
            fiber = 1.0 if any(abs(v - f) < 0.022 for f in fibers) else 0.55
            head = 0.85 + 0.15 * math.exp(-u * 8.0)
            a = core * tail * fiber * head
            px[x, y] = (255, 255, 255, int(255 * max(0.0, min(1.0, a))))
    return down(im, (w, h))


def slash():
    size = 128
    im = Image.new("RGBA", (size * SS, size * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    # crescent: outer and inner ellipse differ, only the narrow band remains
    box = (10 * SS, 6 * SS, 118 * SS, 126 * SS)
    d.ellipse(box, fill=(255, 255, 255, 255))
    d.ellipse((26 * SS, 22 * SS, 134 * SS, 110 * SS), fill=(0, 0, 0, 0))
    # bright cutting edge and a wispy tail
    d.arc((15 * SS, 11 * SS, 110 * SS, 121 * SS), 205, 330, fill=(255, 255, 255, 255), width=3 * SS)
    for i in range(9):
        a = math.radians(210 + i * 13)
        x = 64 + math.cos(a) * (43 + i * 0.3)
        y = 64 + math.sin(a) * (43 + i * 0.3)
        d.ellipse(((x - 1) * SS, (y - 1) * SS, (x + 1) * SS, (y + 1) * SS), fill=(255, 255, 255, 220))
    im = im.filter(ImageFilter.GaussianBlur(0.65 * SS))
    return white(down(im, (size, size)))


def flash():
    size = 128
    im = radial(size, 2.8, 0.0, 4)
    d = ImageDraw.Draw(im)
    cx = cy = 64
    for angle in range(0, 360, 45):
        a = math.radians(angle)
        length = 48 if angle % 90 == 0 else 32
        d.line((cx, cy, cx + math.cos(a) * length, cy + math.sin(a) * length),
               fill=(255, 255, 255, 210), width=2)
    d.ellipse((58, 58, 70, 70), fill=(255, 255, 255, 255))
    return white(down(im, (size, size)))


def smoke():
    size = 128
    im = Image.new("RGBA", (size * SS, size * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    rng = random.Random(19)
    for _ in range(55):
        x = rng.uniform(20, 108)
        y = rng.uniform(20, 108)
        r = rng.uniform(5, 19)
        d.ellipse(((x - r) * SS, (y - r) * SS, (x + r) * SS, (y + r) * SS),
                  fill=(255, 255, 255, rng.randint(20, 60)))
    im = im.filter(ImageFilter.GaussianBlur(3.0 * SS))
    # keep the core denser, edges dissipate
    mask = radial(size, 1.3, 0.18, 23)
    im.putalpha(Image.composite(mask.getchannel("A"), im.getchannel("A"), mask.getchannel("A")))
    return white(down(im, (size, size)))


def shield():
    size = 128
    im = Image.new("RGBA", (size * SS, size * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    cx = cy = 64
    outer = [(cx, 8), (110, 30), (110, 90), (cx, 120), (18, 90), (18, 30)]
    inner = [(cx, 20), (96, 36), (96, 84), (cx, 108), (32, 84), (32, 36)]
    d.polygon([(x * SS, y * SS) for x, y in outer], fill=(255, 255, 255, 210))
    d.polygon([(x * SS, y * SS) for x, y in inner], fill=(255, 255, 255, 90))
    d.line([(x * SS, y * SS) for x, y in outer + [outer[0]]], fill=(255, 255, 255, 255), width=3 * SS)
    for i in range(1, 3):
        y = 30 + i * 18
        d.line((30 * SS, y * SS, 98 * SS, y * SS), fill=(255, 255, 255, 70), width=1 * SS)
    return white(down(im, (size, size)))


def crack():
    size = 256
    im = Image.new("RGBA", (size * SS, size * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    rng = random.Random(31)
    cx = cy = 128

    def branch(x, y, angle, length, width, depth):
        if depth <= 0 or length < 3:
            return
        x2 = x + math.cos(angle) * length
        y2 = y + math.sin(angle) * length
        d.line((x * SS, y * SS, x2 * SS, y2 * SS), fill=(255, 255, 255, 180), width=max(1, int(width * SS)))
        if depth > 1:
            branch(x2, y2, angle + rng.uniform(-0.55, 0.55), length * rng.uniform(0.55, 0.82), width * 0.70, depth - 1)
            if rng.random() < 0.55:
                branch(x2, y2, angle + rng.uniform(-1.1, 1.1), length * rng.uniform(0.35, 0.65), width * 0.55, depth - 2)

    for i in range(9):
        branch(cx, cy, math.tau * i / 9 + rng.uniform(-0.2, 0.2), rng.uniform(28, 55), 2.1, 5)
    glow = im.filter(ImageFilter.GaussianBlur(2.4 * SS))
    im = Image.alpha_composite(glow, im)
    return white(down(im, (size, size)))


def glass_shard():
    size = 128
    im = Image.new("RGBA", (size * SS, size * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    pts = [(64, 10), (108, 50), (88, 116), (34, 96), (20, 38)]
    d.polygon([(x * SS, y * SS) for x, y in pts], fill=(255, 255, 255, 170))
    # internal facets
    d.polygon([(64 * SS, 10 * SS), (108 * SS, 50 * SS), (66 * SS, 72 * SS)], fill=(255, 255, 255, 235))
    d.polygon([(66 * SS, 72 * SS), (34 * SS, 96 * SS), (20 * SS, 38 * SS)], fill=(255, 255, 255, 110))
    d.line([(x * SS, y * SS) for x, y in pts + [pts[0]]], fill=(255, 255, 255, 255), width=2 * SS)
    return white(down(im, (size, size)))


def space_slash():
    size = 128
    im = Image.new("RGBA", (size * SS, size * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.polygon([(58 * SS, 8 * SS), (70 * SS, 8 * SS), (66 * SS, 120 * SS), (54 * SS, 120 * SS)],
              fill=(255, 255, 255, 40))
    d.line((64 * SS, 8 * SS, 64 * SS, 120 * SS), fill=(255, 255, 255, 250), width=3 * SS)
    d.line((58 * SS, 18 * SS, 58 * SS, 110 * SS), fill=(255, 255, 255, 110), width=1 * SS)
    d.line((70 * SS, 18 * SS, 70 * SS, 110 * SS), fill=(255, 255, 255, 110), width=1 * SS)
    for y in (24, 46, 74, 98):
        d.line((44 * SS, y * SS, 84 * SS, (y + 6) * SS), fill=(255, 255, 255, 170), width=1 * SS)
    return white(down(im, (size, size)))


def swing_smear():
    size = 256
    im = Image.new("RGBA", (size * SS, size * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    # a crescent band with a bright leading edge
    d.arc((20 * SS, 18 * SS, 236 * SS, 238 * SS), 205, 345, fill=(255, 255, 255, 130), width=24 * SS)
    d.arc((26 * SS, 24 * SS, 230 * SS, 232 * SS), 208, 340, fill=(255, 255, 255, 250), width=4 * SS)
    for i in range(18):
        a = math.radians(210 + i * 7.2)
        x = 128 + math.cos(a) * (90 + i * 0.7)
        y = 128 + math.sin(a) * (90 + i * 0.7)
        d.ellipse(((x - 1) * SS, (y - 1) * SS, (x + 1) * SS, (y + 1) * SS), fill=(255, 255, 255, 170))
    return white(down(im, (size, size)))


def sigil(variant: int):
    size = 128
    im = Image.new("RGBA", (size * SS, size * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    cx = cy = 64
    rng = random.Random(40 + variant)
    spokes = (5, 7, 9, 12)[variant]
    for ring in (44, 36, 24):
        d.ellipse(((cx - ring) * SS, (cy - ring) * SS, (cx + ring) * SS, (cy + ring) * SS),
                  outline=(255, 255, 255, 150 if ring != 36 else 80), width=1 * SS)
    for i in range(spokes):
        a = math.tau * i / spokes
        r0 = 19 if variant % 2 == 0 else 24
        r1 = 43 if i % 3 else 34
        d.line((cx + math.cos(a) * r0, cy + math.sin(a) * r0,
                cx + math.cos(a) * r1, cy + math.sin(a) * r1),
               fill=(255, 255, 255, 220), width=2 * SS)
        if variant == 3:
            d.ellipse((cx + math.cos(a) * 44 - 2, cy + math.sin(a) * 44 - 2,
                       cx + math.cos(a) * 44 + 2, cy + math.sin(a) * 44 + 2),
                      fill=(255, 255, 255, 230))
    if variant in (1, 3):
        for i in range(4):
            a = math.tau * i / 4 + 0.4
            d.polygon([(cx + math.cos(a) * 30, cy + math.sin(a) * 30),
                       (cx + math.cos(a + 0.22) * 44, cy + math.sin(a + 0.22) * 44),
                       (cx + math.cos(a) * 46, cy + math.sin(a) * 46)],
                      fill=(255, 255, 255, 180))
    return white(down(im, (size, size)))


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    assets = {
        "soft_glow.png": soft_glow,
        "ring_strip.png": ring_strip,
        "streak.png": streak,
        "slash.png": slash,
        "flash.png": flash,
        "smoke.png": smoke,
        "shield.png": shield,
        "crack.png": crack,
        "glass_shard.png": glass_shard,
        "space_slash.png": space_slash,
        "swing_smear.png": swing_smear,
    }
    for name, maker in assets.items():
        maker().save(OUT / name)
        print("vfx", name)
    for i in range(4):
        sigil(i).save(OUT / f"sigil_{chr(97 + i)}.png")
        print("vfx sigil", chr(97 + i))


if __name__ == "__main__":
    main()
