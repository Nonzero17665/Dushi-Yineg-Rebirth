"""Realistic 2D weapon sprites for the urban-fantasy gear set.

Reference architecture (BleedZone7, inspected locally):
  * ordinary weapons are high-resolution 2D sprites in `item/handheld` models;
  * every weapon has its own `display` table for first/third/GUI/ground/fixed;
  * the weapon item class stays a normal SwordItem, with no custom item renderer.

This generator draws the 17 sprites at 4x supersampling, shades them with
layered metal/fabric/grip passes, adds wear and small energy details, then
downsamples to 128x128. It also writes the `item/handheld` JSON with the
reference display values.

Run: python -I tools/weapon_sprites.py
"""
from __future__ import annotations

import json
import math
import random
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/dushiyineng"
TEX = ASSETS / "textures/item"
MODELS = ASSETS / "models/item"

SS = 4                 # drawing scale: logical 128-unit canvas -> 512px working image
SIZE = 128             # custom sprite renderer samples the full texture
N = 512

# diagonal weapon axis: handle lower-left, tip upper-right
ORIGIN = (14.0, 114.0)
TIP = (114.0, 14.0)
U_SCALE = 2.55          # realistic chunky silhouettes at held/GUI scale
DIRX, DIRY = TIP[0] - ORIGIN[0], TIP[1] - ORIGIN[1]
LEN = math.hypot(DIRX, DIRY)
UX, UY = -DIRY / LEN, DIRX / LEN       # perpendicular, positive toward upper-left

PAL = {
    "steel":    {"out": (16, 19, 23), "dark": (52, 59, 66), "base": (111, 121, 128),
                 "mid": (157, 168, 173), "light": (207, 217, 219), "glint": (244, 249, 248)},
    "gunmetal": {"out": (11, 14, 18), "dark": (39, 45, 52), "base": (82, 92, 102),
                 "mid": (126, 137, 146), "light": (184, 194, 198), "glint": (235, 241, 241)},
    "darksteel": {"out": (7, 9, 12), "dark": (24, 29, 35), "base": (55, 64, 73),
                  "mid": (91, 103, 112), "light": (151, 161, 167), "glint": (219, 226, 226)},
    "carbon":   {"out": (5, 6, 8), "dark": (19, 22, 27), "base": (43, 49, 56),
                 "mid": (70, 79, 88), "light": (118, 130, 138), "glint": (187, 198, 199)},
    "wood":     {"out": (36, 22, 13), "dark": (82, 51, 29), "base": (132, 87, 48),
                 "mid": (174, 124, 74), "light": (214, 173, 113), "glint": (243, 216, 167)},
    "bamboo":   {"out": (24, 34, 18), "dark": (61, 84, 45), "base": (108, 139, 74),
                 "mid": (151, 178, 106), "light": (199, 216, 145), "glint": (238, 246, 188)},
    "leather":  {"out": (22, 15, 18), "dark": (56, 37, 36), "base": (93, 64, 57),
                 "mid": (129, 95, 80), "light": (170, 135, 111), "glint": (205, 175, 148)},
    "rubber":   {"out": (9, 10, 12), "dark": (27, 29, 32), "base": (46, 49, 53),
                 "mid": (67, 71, 75), "light": (101, 106, 109), "glint": (148, 154, 156)},
    "navy":     {"out": (9, 15, 25), "dark": (27, 42, 62), "base": (51, 72, 98),
                 "mid": (86, 108, 133), "light": (134, 155, 176), "glint": (203, 215, 218)},
    "ceramic":  {"out": (30, 33, 34), "dark": (101, 107, 106), "base": (170, 177, 171),
                 "mid": (207, 214, 204), "light": (238, 242, 231), "glint": (255, 255, 249)},
    "brass":    {"out": (50, 34, 12), "dark": (105, 72, 27), "base": (169, 121, 53),
                 "mid": (214, 171, 88), "light": (246, 216, 142), "glint": (255, 246, 190)},
    "red":      {"out": (31, 8, 12), "dark": (75, 21, 28), "base": (129, 40, 49),
                 "mid": (177, 78, 75), "light": (218, 133, 113), "glint": (250, 209, 177)},
    "green":    {"out": (8, 17, 12), "dark": (27, 47, 30), "base": (54, 82, 55),
                 "mid": (97, 124, 84), "light": (154, 174, 119), "glint": (220, 232, 173)},
    "violet":   {"out": (17, 9, 25), "dark": (44, 28, 59), "base": (79, 57, 97),
                 "mid": (116, 91, 134), "light": (165, 142, 178), "glint": (227, 212, 238)},
    "cyan":     {"out": (6, 22, 29), "dark": (18, 75, 87), "base": (44, 145, 157),
                 "mid": (103, 211, 211), "light": (188, 250, 242), "glint": (239, 255, 252)},
    "fabric":   {"out": (15, 16, 22), "dark": (41, 45, 56), "base": (76, 83, 99),
                 "mid": (111, 121, 136), "light": (161, 171, 181), "glint": (222, 226, 218)},
}


def p(t, u):
    u *= U_SCALE
    return (ORIGIN[0] + DIRX * t + UX * u, ORIGIN[1] + DIRY * t + UY * u)


def quad(t0, t1, u0, u1):
    return [p(t0, u0), p(t0, u1), p(t1, u1), p(t1, u0)]


def poly(d, pts, color, outline=None, width=1.4):
    pts = [(x * SS, y * SS) for x, y in pts]
    d.polygon(pts, fill=color)
    if outline is not None:
        d.line(pts + [pts[0]], fill=outline, width=max(1, int(width * SS)))


def line(d, pts, color, width=1.0):
    d.line([(x * SS, y * SS) for x, y in pts], fill=color, width=max(1, int(width * SS)))


def shade(region, t0, t1, u0, u1, mat, horizontal=False):
    """A four-layer metal/wood/fabric pass, not a flat colour block."""
    c = PAL[mat]
    # dark body
    poly(region, quad(t0, t1, u0, u1), c["base"], c["out"])
    # light upper/side half
    if horizontal:
        poly(region, quad(t0, (t0 + t1) / 2, u0, u1), c["mid"])
        line(region, [p(t0, u1 - 0.4), p(t1, u1 - 0.4)], c["light"], 0.9)
    else:
        poly(region, quad(t0, t1, u0, u0 + (u1 - u0) * 0.42), c["dark"])
        poly(region, quad(t0, t1, u0 + (u1 - u0) * 0.72, u1), c["mid"])
        line(region, [p(t0, u1 - 0.5), p(t1, u1 - 0.5)], c["light"], 1.0)
    # hard edge
    line(region, [p(t0, u0), p(t1, u0)], c["out"], 1.2)
    line(region, [p(t0, u1), p(t1, u1)], c["out"], 1.2)


def grip(region, t0=0.02, t1=0.29, u=1.6, mat="leather", wraps=5, pommel=True):
    shade(region, t0, t1, -u, u, mat)
    for i in range(wraps):
        tt = t0 + (t1 - t0) * (i + 0.5) / wraps
        line(region, [p(tt, -u - 0.2), p(tt, u + 0.2)], PAL[mat]["dark"], 1.5)
        line(region, [p(tt + 0.006, -u - 0.2), p(tt + 0.006, u + 0.2)], PAL[mat]["light"], 0.7)
    if pommel:
        poly(region, quad(t0 - 0.025, t0 + 0.01, -u - 0.8, u + 0.8), PAL["darksteel"]["base"],
             PAL["darksteel"]["out"])
        poly(region, quad(t0 - 0.02, t0, -u - 0.3, u + 0.3), PAL["darksteel"]["light"])


def guard(region, t=0.30, half=7.5, thick=0.022, mat="darksteel"):
    c = PAL[mat]
    poly(region, [p(t, -half), p(t + thick, -half + 2.2), p(t + thick, half - 2.2), p(t, half)],
         c["base"], c["out"], 1.4)
    line(region, [p(t + 0.004, -half + 1.4), p(t + 0.004, half - 1.4)], c["light"], 1.0)
    # small side ferrules
    poly(region, quad(t - 0.01, t + thick + 0.01, -half - 0.8, -half + 1.8), c["mid"], c["out"], 1)
    poly(region, quad(t - 0.01, t + thick + 0.01, half - 1.8, half + 0.8), c["mid"], c["out"], 1)
    rivet(region, t + thick * 0.5, -half + 2.0, "brass", 1.0)
    rivet(region, t + thick * 0.5, half - 2.0, "brass", 1.0)
    rivet(region, t + thick * 0.5, 0, "steel", 1.2)


def blade(region, t0, t1, w0, w1, mat="steel", curve=0.0, edge=True, fuller=True):
    """Tapered blade with a curved centreline."""
    c = PAL[mat]
    steps = 18
    left, right = [], []
    for i in range(steps + 1):
        q = i / steps
        t = t0 + (t1 - t0) * q
        w = w0 + (w1 - w0) * q
        off = curve * (q * q) * 7.0
        left.append(p(t, off - w))
        right.append(p(t, off + w))
    poly(region, left + right[::-1], c["base"], c["out"], 1.6)
    # broad dark/light bands so the blade has volume instead of one flat colour
    dark_pts, light_pts = [], []
    for i in range(steps + 1):
        q = i / steps
        t = t0 + (t1 - t0) * q
        w = w0 + (w1 - w0) * q
        off = curve * (q * q) * 7.0
        dark_pts.append(p(t, off - w * 0.96))
        light_pts.append(p(t, off + w * 0.18))
    for pts, col in ((dark_pts, c["dark"]), (light_pts, c["mid"])):
        if col is c["dark"]:
            band = [p(t0 + (t1 - t0) * q / steps,
                       curve * (q / steps) ** 2 * 7.0 - (w0 + (w1 - w0) * q / steps) * 0.96)
                    for q in range(steps + 1)]
            band2 = [p(t0 + (t1 - t0) * q / steps,
                        curve * (q / steps) ** 2 * 7.0 - (w0 + (w1 - w0) * q / steps) * 0.25)
                     for q in range(steps + 1)]
        else:
            band = [p(t0 + (t1 - t0) * q / steps,
                       curve * (q / steps) ** 2 * 7.0 + (w0 + (w1 - w0) * q / steps) * 0.15)
                    for q in range(steps + 1)]
            band2 = [p(t0 + (t1 - t0) * q / steps,
                        curve * (q / steps) ** 2 * 7.0 + (w0 + (w1 - w0) * q / steps) * 0.78)
                     for q in range(steps + 1)]
        poly(region, band + band2[::-1], col)
    # dark spine / light cutting edge
    tip_t = t1 - 0.035
    spine = [p(t0 + (tip_t - t0) * q / steps,
              curve * ((t0 + (tip_t - t0) * q / steps - t0) / max(0.001, t1 - t0)) ** 2 * 7.0
              - (w0 + (w1 - w0) * q / steps) * 0.78)
             for q in range(steps + 1)]
    edge_pts = [p(t0 + (tip_t - t0) * q / steps,
                 curve * ((t0 + (tip_t - t0) * q / steps - t0) / max(0.001, t1 - t0)) ** 2 * 7.0
                 + (w0 + (w1 - w0) * q / steps) * 0.64)
                for q in range(steps + 1)]
    line(region, spine, c["dark"], 2.4)
    line(region, edge_pts, c["light"], 1.3)
    spec = [p(t0 + (tip_t - t0) * q / steps,
              curve * ((t0 + (tip_t - t0) * q / steps - t0) / max(0.001, t1 - t0)) ** 2 * 7.0
              + (w0 + (w1 - w0) * q / steps) * 0.30)
            for q in range(steps + 1)]
    line(region, spec, c["glint"], 0.7)
    if fuller:
        full = [p(t0 + (t1 - t0) * q / steps, curve * (q / steps) ** 2 * 7.0 - w0 * 0.2)
                for q in range(steps + 1)]
        line(region, full, c["mid"], 1.1)
    if edge:
        poly(region, [p(t1 - 0.05, curve * 0.65 - w1 * 0.8), p(t1 + 0.005, curve * 0.8),
                      p(t1 - 0.05, curve * 0.65 + w1 * 0.8)], c["glint"], c["out"], 1)


def wear(region, mat, seed, amount=45):
    rng = random.Random(seed)
    c = PAL[mat]
    for _ in range(amount):
        t = rng.uniform(0.05, 0.95)
        u = rng.uniform(-5, 5)
        x, y = p(t, u)
        length = rng.uniform(0.4, 2.0)
        line(region, [(x, y), (x + length, y + rng.uniform(-0.5, 0.5))],
             c["light"] if rng.random() < 0.35 else c["out"], 0.45)


def glow(region, pts, color, width=1.0):
    line(region, pts, color, width)


def rivet(d, t, u, mat="brass", radius=1.1):
    x, y = p(t, u)
    c = PAL[mat]
    d.ellipse(((x - radius) * SS, (y - radius) * SS,
               (x + radius) * SS, (y + radius) * SS),
              fill=c["out"])
    d.ellipse(((x - radius * 0.45) * SS, (y - radius * 0.45) * SS,
               (x + radius * 0.45) * SS, (y + radius * 0.45) * SS),
              fill=c["light"])


def surface_detail(im, name):
    """Fine grain/brushing/scratches clipped to the weapon alpha."""
    mask = im.getchannel("A")
    det = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    d = ImageDraw.Draw(det)
    rng = random.Random(sum((i + 1) * ord(c) for i, c in enumerate(name)))
    metal_names = {"training_wood_sword": "wood", "bamboo_sword": "bamboo",
                   "aluminum_bat": "steel", "folding_umbrella": "fabric",
                   "long_umbrella": "fabric", "riot_baton": "gunmetal",
                   "carbon_baton": "carbon", "stun_baton": "gunmetal",
                   "memory_pole": "gunmetal", "reflex_blade": "steel",
                   "piezo_blade": "ceramic", "suppressor_rod": "gunmetal",
                   "highfreq_blade": "gunmetal", "inertia_lance": "steel",
                   "gravity_hammer": "darksteel", "phase_blade": "gunmetal",
                   "zero_lance": "darksteel"}
    mat = metal_names.get(name, "steel")
    c = PAL[mat]
    if mat in ("wood", "bamboo"):
        for _ in range(70):
            t = rng.uniform(0.03, 0.95); u = rng.uniform(-5, 5)
            length = rng.uniform(0.015, 0.05)
            line(d, [p(t, u), p(min(1, t + length), u + rng.uniform(-0.2, 0.2))],
                 c["dark"] if rng.random() < 0.65 else c["light"], 0.45)
    elif mat in ("carbon", "fabric"):
        for _ in range(130):
            t = rng.uniform(0.02, 0.97); u = rng.uniform(-5, 5)
            line(d, [p(t, u), p(t + 0.012, u + 0.018)], c["light"], 0.35)
            line(d, [p(t, u), p(t + 0.012, u - 0.018)], c["dark"], 0.35)
    else:
        for _ in range(120):
            t = rng.uniform(0.02, 0.97); u = rng.uniform(-6, 6)
            length = rng.uniform(0.01, 0.07)
            line(d, [p(t, u), p(min(1, t + length), u + rng.uniform(-0.1, 0.1))],
                 c["light"] if rng.random() < 0.32 else c["dark"], 0.35)
    # sparse bright scratches
    for _ in range(18):
        t = rng.uniform(0.1, 0.9); u = rng.uniform(-4, 4)
        line(d, [p(t, u), p(min(1, t + 0.02), u + 0.012)], (230, 236, 236, 190), 0.4)
    # Clip to silhouette.
    from PIL import ImageChops
    det.putalpha(ImageChops.multiply(det.getchannel("A"), mask))
    im.alpha_composite(det)


def finish(im, name):
    surface_detail(im, name)
    # subtle vertical canvas shadow, then downsample
    im = im.resize((SIZE, SIZE), Image.LANCZOS)
    # keep alpha crisp at edges
    alpha = im.getchannel("A").point(lambda a: 255 if a > 90 else 0)
    im.putalpha(alpha)
    # One-pixel silhouette ink: hides vector anti-alias fringe and makes the
    # sprite read like a hand-authored item at 16/32px GUI sizes.
    expanded = alpha.filter(ImageFilter.MaxFilter(3))
    out = Image.new("RGBA", (SIZE, SIZE), (11, 12, 16, 0))
    out.putalpha(expanded)
    out.alpha_composite(im)
    return out


# ---------------------------------------------------------------- 17 weapons

def wood_sword(im, d):
    grip(d, 0.025, 0.28, 1.7, "leather", 5)
    guard(d, 0.285, 7.2, 0.04, "wood")
    # Steel-capped wooden tsuba: a solid guard face, not a thin stick.
    poly(d, quad(0.292, 0.318, -6.6, 6.6), PAL["wood"]["mid"], PAL["wood"]["out"], 1.0)
    line(d, [p(0.296, -6.2), p(0.296, 6.2)], PAL["wood"]["light"], 0.9)
    line(d, [p(0.315, -6.2), p(0.315, 6.2)], PAL["wood"]["dark"], 0.8)
    rivet(d, 0.303, -5.9, "brass", 0.9)
    rivet(d, 0.303, 5.9, "brass", 0.9)
    blade(d, 0.31, 0.93, 4.2, 0.7, "wood", fuller=False)
    line(d, [p(0.315, -3.7), p(0.315, 3.7)], PAL["wood"]["out"], 2.2)
    wear(d, "wood", 1)
    glow(d, [p(0.40, 3.4), p(0.88, 0.7)], PAL["wood"]["glint"], 0.7)


def bamboo_sword(im, d):
    grip(d, 0.025, 0.27, 1.7, "leather", 4)
    guard(d, 0.275, 6.2, 0.03, "darksteel")
    for u0, u1 in ((-3.3, -2.1), (-1.7, -0.5), (-0.1, 1.1), (1.5, 2.7)):
        shade(d, 0.31, 0.92, u0, u1, "bamboo")
    for tt in (0.44, 0.58, 0.72, 0.86):
        line(d, [p(tt, -3.8), p(tt, 3.2)], PAL["darksteel"]["base"], 2.0)
        line(d, [p(tt + 0.006, -3.8), p(tt + 0.006, 3.2)], PAL["darksteel"]["light"], 0.8)
    poly(d, quad(0.92, 0.955, -2.0, 2.0), PAL["darksteel"]["base"], PAL["darksteel"]["out"])


def aluminum_bat(im, d):
    grip(d, 0.02, 0.32, 1.5, "rubber", 4)
    poly(d, quad(0.0, 0.035, -3.2, 3.2), PAL["gunmetal"]["base"], PAL["gunmetal"]["out"])
    # tapered barrel with highlight and end cap
    steps = 14
    left, right = [], []
    for i in range(steps + 1):
        q = i / steps
        t = 0.32 + 0.58 * q
        w = 2.4 + 4.0 * q
        left.append(p(t, -w)); right.append(p(t, w))
    poly(d, left + right[::-1], PAL["steel"]["base"], PAL["steel"]["out"], 1.5)
    poly(d, [p(0.34, -1.2), p(0.90, -4.4), p(0.90, -2.2), p(0.34, 0.8)],
         PAL["steel"]["mid"])
    poly(d, [p(0.34, 2.3), p(0.90, 6.0), p(0.90, 5.0), p(0.34, 1.8)],
         PAL["steel"]["dark"])
    line(d, [p(0.35, -1.4), p(0.88, -3.6)], PAL["steel"]["light"], 1.6)
    line(d, [p(0.35, 2.1), p(0.88, 5.8)], PAL["steel"]["dark"], 1.2)
    poly(d, quad(0.90, 0.945, -6.0, 6.0), PAL["gunmetal"]["mid"], PAL["gunmetal"]["out"])
    for tt in (0.46, 0.66, 0.84):
        line(d, [p(tt, -3.5), p(tt, 5.0)], PAL["darksteel"]["dark"], 1.2)
    for u in (-4.4, 0, 4.4):
        rivet(d, 0.925, u, "brass", 1.1)
    line(d, [p(0.38, -2.0), p(0.86, -4.6)], PAL["steel"]["glint"], 0.7)
    wear(d, "steel", 2)


def umbrella(im, d, long=False):
    # J hook
    line(d, [(14, 111), (15, 104), (20, 98), (27, 97)], PAL["gunmetal"]["out"], 2.0)
    line(d, [(15, 110), (17, 103), (22, 99), (27, 99)], PAL["gunmetal"]["mid"], 0.9)
    grip(d, 0.10, 0.28, 1.2, "leather", 3, False)
    if long:
        shade(d, 0.28, 0.68, -1.0, 1.0, "gunmetal")
        # open canopy: dome + ribs, drawn as a broad polygon around the shaft
        left = [p(0.68, -15), p(0.73, -12), p(0.80, -7), p(0.85, -2)]
        right = [p(0.85, 2), p(0.80, 7), p(0.73, 12), p(0.68, 15)]
        poly(d, left + right[::-1], PAL["fabric"]["base"], PAL["navy"]["out"], 1.5)
        poly(d, [p(0.70, -13), p(0.76, -8), p(0.82, -2), p(0.82, 2), p(0.76, 8), p(0.70, 13)],
             PAL["fabric"]["mid"])
        for j, (u0, u1) in enumerate(((-15, -10), (-9, -4), (-3, 2), (3, 8), (9, 15))):
            poly(d, [p(0.686, u0), p(0.686, u1),
                     p(0.815, u1 * 0.28), p(0.815, u0 * 0.28)],
                 PAL["fabric"]["base"] if j % 2 else PAL["fabric"]["mid"])
        line(d, [p(0.683, -14.6), p(0.683, 14.6)], PAL["fabric"]["light"], 1.2)
        line(d, [p(0.690, -14.2), p(0.690, 14.2)], PAL["fabric"]["dark"], 0.8)
        line(d, [p(0.68, -15), p(0.73, -12), p(0.80, -7), p(0.85, -2)], PAL["fabric"]["light"], 1.3)
        line(d, [p(0.68, 15), p(0.73, 12), p(0.80, 7), p(0.85, 2)], PAL["fabric"]["light"], 1.3)
        for u in (-12, -8, -4, 0, 4, 8, 12):
            line(d, [p(0.69, u), p(0.83, u * 0.25)], PAL["navy"]["dark"], 0.8)
            line(d, [p(0.69, u + 0.8), p(0.83, u * 0.25 + 0.4)], PAL["navy"]["mid"], 0.5)
        line(d, [p(0.72, 0), p(0.88, 0)], PAL["steel"]["base"], 2.0)
        poly(d, quad(0.85, 0.96, -1.3, 1.3), PAL["steel"]["light"], PAL["steel"]["out"])
        rivet(d, 0.70, -12.5, "brass", 1.2)
        rivet(d, 0.70, 12.5, "brass", 1.2)
    else:
        shade(d, 0.28, 0.78, -1.0, 1.0, "gunmetal")
        # closed canopy: long ribbed bundle
        poly(d, quad(0.50, 0.88, -3.0, 3.0), PAL["fabric"]["base"], PAL["navy"]["out"], 1.3)
        poly(d, quad(0.55, 0.86, -2.4, 1.5), PAL["fabric"]["mid"])
        for u in (-2.2, -0.8, 0.6, 2.0):
            line(d, [p(0.52, u), p(0.86, u * 0.35)], PAL["navy"]["dark"], 0.9)
        line(d, [p(0.50, -3.0), p(0.88, -1.1)], PAL["navy"]["light"], 1.2)
        poly(d, quad(0.88, 0.95, -1.0, 1.0), PAL["steel"]["base"], PAL["steel"]["out"])
        rivet(d, 0.60, -2.5, "brass", 1.0)
        rivet(d, 0.80, 1.1, "brass", 1.0)
    line(d, [p(0.0, 0), p(0.1, 0)], PAL["gunmetal"]["out"], 1.0)
    wear(d, "navy", 4, 25)


def riot_baton(im, d):
    grip(d, 0.02, 0.30, 1.5, "rubber", 5)
    guard(d, 0.30, 6.5, 0.025, "darksteel")
    shade(d, 0.33, 0.88, -2.1, 2.1, "gunmetal")
    for tt in (0.50, 0.72):
        line(d, [p(tt, -2.5), p(tt, 2.5)], PAL["navy"]["base"], 1.3)
    poly(d, quad(0.88, 0.95, -2.1, 2.1), PAL["steel"]["base"], PAL["steel"]["out"])
    rivet(d, 0.32, -4.8, "brass", 1.0)
    rivet(d, 0.32, 4.8, "brass", 1.0)
    rivet(d, 0.915, 0, "brass", 1.1)
    wear(d, "gunmetal", 7)


def carbon_baton(im, d):
    grip(d, 0.02, 0.28, 1.35, "rubber", 4)
    shade(d, 0.28, 0.88, -1.6, 1.6, "carbon")
    for tt in (0.40, 0.56, 0.72, 0.84):
        line(d, [p(tt, -1.8), p(tt, 1.8)], PAL["carbon"]["dark"], 1.0)
    line(d, [p(0.29, -0.5), p(0.86, -0.5)], PAL["steel"]["mid"], 0.8)
    poly(d, quad(0.88, 0.95, -1.4, 1.4), PAL["steel"]["base"], PAL["steel"]["out"])


def stun_baton(im, d):
    grip(d, 0.02, 0.30, 1.45, "rubber", 4)
    guard(d, 0.30, 5.8, 0.025, "darksteel")
    shade(d, 0.33, 0.80, -2.0, 2.0, "gunmetal")
    # split fork and energy arcs
    shade(d, 0.80, 0.985, -4.2, -2.2, "gunmetal")
    shade(d, 0.80, 0.985, 2.2, 4.2, "gunmetal")
    for yy in (0.84, 0.90, 0.96):
        line(d, [p(yy, -2.2), p(yy, 2.2)], PAL["cyan"]["light"], 1.0)
    poly(d, quad(0.975, 1.0, -5.0, -2.2), PAL["cyan"]["light"], PAL["gunmetal"]["out"])
    poly(d, quad(0.975, 1.0, 2.2, 5.0), PAL["cyan"]["light"], PAL["gunmetal"]["out"])
    rivet(d, 0.32, -4.4, "brass", 1.0)
    rivet(d, 0.32, 4.4, "brass", 1.0)


def memory_pole(im, d):
    grip(d, 0.01, 0.25, 1.5, "leather", 4)
    shade(d, 0.25, 0.86, -1.7, 1.7, "gunmetal")
    for tt in (0.36, 0.55, 0.73):
        line(d, [p(tt, -2.3), p(tt, 2.3)], PAL["brass"]["base"], 2.0)
        line(d, [p(tt + 0.006, -2.3), p(tt + 0.006, 2.3)], PAL["brass"]["light"], 0.8)
    poly(d, quad(0.86, 0.95, -2.8, 2.8), PAL["brass"]["base"], PAL["brass"]["out"])
    poly(d, quad(0.90, 0.945, -1.2, 1.2), PAL["cyan"]["light"], PAL["cyan"]["out"])
    wear(d, "gunmetal", 8)


def reflex_blade(im, d):
    grip(d, 0.025, 0.28, 1.5, "leather", 4)
    guard(d, 0.28, 7.0, 0.025, "violet")
    blade(d, 0.31, 0.96, 3.6, 0.6, "steel", curve=0.65)
    glow(d, [p(0.40, 2.2), p(0.88, 1.0)], PAL["violet"]["light"], 1.0)
    wear(d, "steel", 9)


def piezo_blade(im, d):
    grip(d, 0.02, 0.27, 1.4, "rubber", 4)
    guard(d, 0.27, 5.4, 0.022, "darksteel")
    blade(d, 0.30, 0.95, 2.8, 0.5, "ceramic", fuller=False)
    for tt in (0.42, 0.56, 0.70, 0.84):
        poly(d, quad(tt - 0.010, tt + 0.016, -3.3, 3.0),
             PAL["gunmetal"]["base"], PAL["gunmetal"]["out"], 0.8)
        line(d, [p(tt + 0.002, -2.9), p(tt + 0.002, 2.6)], PAL["cyan"]["light"], 0.9)
    line(d, [p(0.315, 2.5), p(0.90, 0.5)], PAL["cyan"]["mid"], 0.9)
    line(d, [p(0.315, -2.7), p(0.90, -0.6)], PAL["ceramic"]["glint"], 0.8)
    line(d, [p(0.31, -1.0), p(0.31, 1.0)], PAL["darksteel"]["out"], 1.8)
    wear(d, "ceramic", 10, 20)


def highfreq_blade(im, d):
    grip(d, 0.02, 0.27, 1.6, "leather", 4)
    guard(d, 0.27, 5.8, 0.035, "brass")
    blade(d, 0.31, 0.88, 4.6, 1.3, "gunmetal", fuller=False)
    # serrated cutting edge
    for i in range(4):
        t = 0.36 + i * 0.12
        poly(d, [p(t, 4.3), p(t + 0.05, 6.2), p(t + 0.10, 4.0)],
             PAL["gunmetal"]["mid"], PAL["gunmetal"]["out"], 1)
    line(d, [p(0.33, -3.6), p(0.84, -1.2)], PAL["brass"]["light"], 1.1)
    wear(d, "gunmetal", 11)


def suppressor_rod(im, d):
    grip(d, 0.01, 0.25, 1.5, "rubber", 4)
    shade(d, 0.25, 0.80, -1.6, 1.6, "gunmetal")
    for tt in (0.44, 0.55, 0.66):
        poly(d, quad(tt, tt + 0.025, -6.0, 6.0), PAL["darksteel"]["base"], PAL["darksteel"]["out"])
        line(d, [p(tt + 0.005, -5.4), p(tt + 0.005, 5.4)], PAL["green"]["mid"], 0.9)
    shade(d, 0.80, 0.97, -4.0, -1.8, "gunmetal")
    shade(d, 0.80, 0.97, 1.8, 4.0, "gunmetal")
    line(d, [p(0.82, 0), p(0.96, 0)], PAL["green"]["light"], 1.4)


def inertia_lance(im, d):
    poly(d, quad(0.0, 0.045, -4.5, 4.5), PAL["darksteel"]["base"], PAL["darksteel"]["out"])
    grip(d, 0.04, 0.20, 1.4, "leather", 4, False)
    shade(d, 0.20, 0.78, -1.5, 1.5, "steel")
    for tt in (0.34, 0.50, 0.66):
        line(d, [p(tt, -2.1), p(tt, 2.1)], PAL["brass"]["base"], 1.5)
    # spearhead with barbs
    poly(d, [p(0.78, -2.8), p(0.88, -5.2), p(0.94, -1.0),
             p(1.0, 0), p(0.94, 1.0), p(0.88, 5.2), p(0.78, 2.8)],
         PAL["steel"]["base"], PAL["steel"]["out"], 1.4)
    line(d, [p(0.82, -1.0), p(0.97, 0)], PAL["steel"]["light"], 1.1)
    wear(d, "steel", 12, 25)


def gravity_hammer(im, d):
    grip(d, 0.02, 0.30, 1.7, "leather", 5)
    shade(d, 0.30, 0.64, -1.8, 1.8, "gunmetal")
    # broad head across the shaft, with bevels and side weights
    poly(d, [p(0.62, -13), p(0.68, -15), p(0.82, -14), p(0.86, -8),
             p(0.86, 8), p(0.82, 14), p(0.68, 15), p(0.62, 13)],
         PAL["darksteel"]["base"], PAL["darksteel"]["out"], 1.6)
    poly(d, quad(0.64, 0.84, -14, -8), PAL["gunmetal"]["mid"])
    poly(d, quad(0.64, 0.84, 8, 14), PAL["darksteel"]["dark"])
    poly(d, quad(0.68, 0.80, -6, 6), PAL["gunmetal"]["base"])
    line(d, [p(0.65, -12), p(0.65, 12)], PAL["gunmetal"]["light"], 1.1)
    line(d, [p(0.655, -11), p(0.845, -11)], PAL["gunmetal"]["dark"], 1.0)
    line(d, [p(0.655, 11), p(0.845, 11)], PAL["gunmetal"]["dark"], 1.0)
    line(d, [p(0.655, -11), p(0.655, 11)], PAL["gunmetal"]["light"], 0.8)
    line(d, [p(0.845, -11), p(0.845, 11)], PAL["gunmetal"]["dark"], 1.2)
    poly(d, [p(0.63, -13), p(0.66, -16), p(0.70, -13)], PAL["violet"]["base"], PAL["violet"]["out"])
    poly(d, [p(0.63, 13), p(0.66, 16), p(0.70, 13)], PAL["violet"]["base"], PAL["violet"]["out"])
    poly(d, quad(0.70, 0.78, -3.6, 3.6), PAL["carbon"]["base"], PAL["violet"]["out"], 1.1)
    poly(d, quad(0.715, 0.765, -2.8, 2.8), PAL["violet"]["base"], PAL["violet"]["out"], 0.9)
    poly(d, quad(0.728, 0.752, -1.8, 1.8), PAL["violet"]["light"], PAL["violet"]["out"], 0.8)
    line(d, [p(0.735, -1.2), p(0.735, 1.2)], PAL["violet"]["glint"], 0.7)
    rivet(d, 0.66, -11.5, "brass", 1.4)
    rivet(d, 0.66, 11.5, "brass", 1.4)
    rivet(d, 0.74, -7.0, "steel", 1.2)
    rivet(d, 0.74, 7.0, "steel", 1.2)
    for tt in (0.35, 0.52):
        line(d, [p(tt, -2.4), p(tt, 2.4)], PAL["brass"]["base"], 1.3)
    wear(d, "darksteel", 13)


def phase_blade(im, d):
    grip(d, 0.02, 0.27, 1.4, "rubber", 4)
    guard(d, 0.27, 6.0, 0.028, "darksteel")
    blade(d, 0.30, 0.56, 3.8, 2.3, "gunmetal", fuller=False)
    blade(d, 0.66, 0.94, 2.8, 0.5, "gunmetal", fuller=False)
    # phase gap energy and side shards
    line(d, [p(0.57, 0), p(0.65, 0)], PAL["cyan"]["light"], 2.0)
    for u in (-3.7, 3.7):
        poly(d, [p(0.57, u), p(0.62, u * 1.5), p(0.66, u)], PAL["cyan"]["light"], PAL["cyan"]["out"])
    for u in (-4.4, 4.2):
        poly(d, [p(0.58, u), p(0.61, u * 1.4), p(0.65, u)], PAL["gunmetal"]["mid"])
    wear(d, "gunmetal", 14)


def zero_lance(im, d):
    grip(d, 0.02, 0.25, 1.5, "rubber", 4)
    shade(d, 0.25, 0.74, -1.5, 1.5, "darksteel")
    line(d, [p(0.35, -2.0), p(0.35, 2.0)], PAL["red"]["base"], 1.4)
    # split fork
    shade(d, 0.74, 0.97, -4.2, -1.8, "darksteel")
    shade(d, 0.74, 0.97, 1.8, 4.2, "darksteel")
    poly(d, [p(0.74, -1.4), p(0.80, -0.6), p(0.98, -1.4), p(0.98, -2.6), p(0.80, -2.2)],
         PAL["red"]["base"], PAL["red"]["out"])
    poly(d, [p(0.74, 1.4), p(0.80, 0.6), p(0.98, 1.4), p(0.98, 2.6), p(0.80, 2.2)],
         PAL["red"]["base"], PAL["red"]["out"])
    line(d, [p(0.76, 0), p(0.98, 0)], PAL["red"]["light"], 1.2)
    rivet(d, 0.26, -0.9, "brass", 1.0)
    rivet(d, 0.26, 0.9, "brass", 1.0)
    wear(d, "darksteel", 15, 20)


BUILDERS = {
    "training_wood_sword": wood_sword,
    "bamboo_sword": bamboo_sword,
    "aluminum_bat": aluminum_bat,
    "folding_umbrella": lambda im, d: umbrella(im, d, False),
    "long_umbrella": lambda im, d: umbrella(im, d, True),
    "riot_baton": riot_baton,
    "carbon_baton": carbon_baton,
    "stun_baton": stun_baton,
    "memory_pole": memory_pole,
    "reflex_blade": reflex_blade,
    "piezo_blade": piezo_blade,
    "suppressor_rod": suppressor_rod,
    "highfreq_blade": highfreq_blade,
    "inertia_lance": inertia_lance,
    "gravity_hammer": gravity_hammer,
    "phase_blade": phase_blade,
    "zero_lance": zero_lance,
}

# Reference project display values; 2D plane + item/handheld.
DISPLAY = {
    # Custom BEWLR quad has its normal on +Z (not the vanilla generated-item
    # plane), so third-person needs the opposite 90-degree yaw to face the camera.
    "thirdperson_righthand": {"rotation": [0, 90, 55], "translation": [0, 4.359, 0.437],
                               "scale": [1.75, 1.75, 0.5]},
    "thirdperson_lefthand": {"rotation": [0, -90, -55], "translation": [0, 4.359, 0.437],
                              "scale": [1.75, 1.75, 0.5]},
    "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.474, 1.23],
                               "scale": [0.78, 0.78, 0.5]},
    "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.13, 3.474, 1.23],
                              "scale": [0.78, 0.78, 0.5]},
    "ground": {"translation": [0, 1.982, 0], "scale": [0.495, 0.495, 0.5]},
    "gui": {"translation": [0, 0, 0], "scale": [1.0, 1.0, 0.75]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [0.991, 0.991, 0.75]},
}


def main():
    for name, builder in BUILDERS.items():
        im = Image.new("RGBA", (N, N), (0, 0, 0, 0))
        d = ImageDraw.Draw(im)
        builder(im, d)
        im = finish(im, name)
        im.save(TEX / f"{name}.png")
        model = {
            "parent": "builtin/entity",
            "textures": {"layer0": f"dushiyineng:item/{name}",
                         "particle": f"dushiyineng:item/{name}"},
            "gui_light": "front",
            "display": DISPLAY,
        }
        (MODELS / f"{name}.json").write_text(
            json.dumps(model, ensure_ascii=False, indent="\t") + "\n", encoding="utf-8")
        print(f"{name}: 2D sprite 128x128")


if __name__ == "__main__":
    main()
