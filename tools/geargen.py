"""Author sharp, readable, Minecraft-style gear sprites; legacy armor-layer mode is retired.

Run from the project root:
    python -I tools/geargen.py

Non-weapon item sprites are drawn directly on their final 32x32 pixel grid.
Weapons are owned by ``weapon_sprites.py`` (128x128 realistic 2D sprites +
per-weapon display tables); the weapon branches here are intentionally skipped.
3D armor geometry/256x256 layers are owned by ``armor_sets.py``. Do not run the
legacy armor-layer stage against the current 256x256 files.
"""

from __future__ import annotations

import json
import os
import shutil
import tempfile
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "dushiyineng"
ITEM_TEX = ASSETS / "textures" / "item"
MODELS = ASSETS / "models" / "item"
ARMOR_TEX = ASSETS / "textures" / "models" / "armor"
SIZE = 32

# Palette ramps are ordered outline/shadow/base/light/highlight. Shared ramps
# communicate set affiliation; individual items get a material ramp as well.
RAMPS = {
    "wood": ((22, 16, 13, 255), (83, 49, 27, 255), (151, 99, 52, 255), (207, 158, 83, 255), (247, 218, 141, 255)),
    "steel": ((14, 20, 27, 255), (54, 70, 84, 255), (119, 143, 156, 255), (196, 216, 220, 255), (245, 255, 249, 255)),
    "gold": ((32, 20, 10, 255), (115, 66, 23, 255), (196, 132, 43, 255), (244, 199, 88, 255), (255, 241, 166, 255)),
    "cyan": ((6, 24, 32, 255), (15, 81, 99, 255), (31, 164, 183, 255), (108, 231, 226, 255), (220, 255, 239, 255)),
    "violet": ((20, 9, 31, 255), (66, 35, 106, 255), (130, 78, 183, 255), (200, 139, 250, 255), (247, 218, 255, 255)),
    "red": ((32, 8, 14, 255), (103, 21, 35, 255), (177, 36, 58, 255), (232, 79, 83, 255), (255, 196, 139, 255)),
    "green": ((12, 27, 20, 255), (40, 83, 55, 255), (88, 150, 94, 255), (171, 214, 126, 255), (234, 249, 184, 255)),
    "navy": ((8, 14, 27, 255), (20, 34, 61, 255), (42, 69, 113, 255), (112, 150, 195, 255), (230, 232, 222, 255)),
    "fabric": ((19, 20, 27, 255), (55, 61, 76, 255), (104, 115, 133, 255), (178, 190, 199, 255), (236, 239, 224, 255)),
    "leather": ((25, 17, 23, 255), (76, 48, 48, 255), (134, 83, 67, 255), (194, 135, 99, 255), (235, 198, 148, 255)),
    "crystal": ((27, 16, 42, 255), (73, 50, 112, 255), (133, 103, 195, 255), (205, 183, 255, 255), (246, 243, 255, 255)),
}

SET_RAMPS = {
    "school": ((13, 20, 32, 255), (24, 42, 72, 255), (44, 70, 116, 255), (219, 216, 201, 255), (240, 172, 57, 255)),
    "sports": ((9, 28, 31, 255), (18, 80, 77, 255), (36, 169, 149, 255), (133, 228, 196, 255), (249, 158, 61, 255)),
    "bureau": ((11, 21, 27, 255), (28, 46, 52, 255), (59, 91, 94, 255), (139, 178, 169, 255), (229, 188, 90, 255)),
    "lab": ((22, 38, 45, 255), (97, 127, 132, 255), (205, 224, 222, 255), (241, 249, 240, 255), (54, 197, 222, 255)),
    "night": ((10, 8, 17, 255), (33, 21, 48, 255), (77, 43, 99, 255), (153, 93, 194, 255), (230, 179, 255, 255)),
    "prototype": ((7, 15, 23, 255), (19, 37, 50, 255), (47, 81, 94, 255), (103, 206, 186, 255), (232, 255, 217, 255)),
}

ITEMS = {
    "training_wood_sword": ("katana", "wood", "wrap"), "aluminum_bat": ("bat", "steel", "tape"),
    "folding_umbrella": ("umbrella", "navy", "hook"), "bamboo_sword": ("shinai", "wood", "nodes"),
    "riot_baton": ("baton", "steel", "guard"), "long_umbrella": ("long_umbrella", "navy", "hook"),
    "carbon_baton": ("baton", "fabric", "carbon"), "piezo_blade": ("ceramic_blade", "cyan", "electrodes"),
    "memory_pole": ("staff", "gold", "collar"), "reflex_blade": ("curved_blade", "violet", "prism"),
    "stun_baton": ("stun_baton", "steel", "arcs"), "suppressor_rod": ("suppressor", "green", "runes"),
    "highfreq_blade": ("serrated_blade", "gold", "teeth"), "inertia_lance": ("lance", "steel", "rings"),
    "gravity_hammer": ("hammer", "violet", "core"), "phase_blade": ("phase_blade", "cyan", "rift"),
    "zero_lance": ("zero_lance", "red", "split"),

    "school_beret": ("beret", "school", "badge"), "school_blazer": ("blazer", "school", "tie"),
    "school_trousers": ("trousers", "school", "seam"), "school_loafers": ("shoes", "school", "sole"),
    "sports_headband": ("headband", "sports", "stripe"), "sports_jacket": ("track_jacket", "sports", "chevron"),
    "sports_pants": ("track_pants", "sports", "stripe"), "sports_shoes": ("runner", "sports", "sole"),
    "bureau_helmet": ("helmet", "bureau", "visor"), "bureau_vest": ("vest", "bureau", "plates"),
    "bureau_pants": ("cargo", "bureau", "pockets"), "bureau_boots": ("combat_boots", "bureau", "tread"),
    # B/A/S 高等级套装统一读作“装甲”：头盔、胸甲、腿甲、战靴，而不是外套/面具/头环
    "lab_goggles": ("helmet", "lab", "visor"), "lab_coat": ("armor_suit", "lab", "core"),
    "lab_pants": ("greaves", "lab", "glow"), "lab_shoes": ("armor_boots", "lab", "glow"),
    "night_mask": ("helmet", "night", "visor"), "night_jacket": ("armor_suit", "night", "core"),
    "night_pants": ("greaves", "night", "glow"), "night_boots": ("armor_boots", "night", "glow"),
    "prototype_circlet": ("helmet", "prototype", "visor"), "prototype_suit": ("armor_suit", "prototype", "core"),
    "prototype_greaves": ("greaves", "prototype", "glow"), "prototype_boots": ("armor_boots", "prototype", "glow"),

    "student_id": ("id_card", "navy", "seal"), "club_card": ("card", "gold", "seal"),
    "bureau_temp_badge": ("badge", "steel", "serial"), "bureau_badge": ("badge", "gold", "star"),
    "council_blackcard": ("black_card", "red", "seal"), "sports_band": ("wristband", "sports", "stripe"),
    "energy_band": ("wristband", "cyan", "meter"), "piezo_band": ("cuff", "cyan", "nodes"),
    "suppressor_cuff": ("cuff", "green", "lock"), "phase_anchor": ("bracelet", "violet", "prism"),
    "zero_core": ("reactor", "prototype", "core"), "noise_cancel": ("headphones", "steel", "cups"),
    "club_headset": ("headphones", "navy", "mic"), "tactical_headset": ("headset", "bureau", "mic"),
    "sonar_stud": ("earring", "cyan", "wave"), "observer_earring": ("lens", "violet", "eye"),
    "omamori": ("talisman", "red", "cord"), "metal_tag": ("dogtag", "steel", "serial"),
    "crystal_pendant": ("pendant", "crystal", "facet"), "counter_charm": ("shield_charm", "gold", "seal"),
    "district_pass": ("pass", "prototype", "seal"),

    "esper_crystal": ("crystal", "crystal", "facet"), "carbon_fiber": ("fiber_roll", "fabric", "weave"),
    "memory_alloy": ("ingot", "gold", "fold"), "piezo_ceramic": ("ceramic", "cyan", "nodes"),
    "suppressor_fiber": ("fiber_roll", "green", "weave"), "phase_shard": ("shard", "violet", "rift"),
    "black_market_module": ("module", "red", "circuit"),
}

WEAPONS = {item_id for item_id in ITEMS if item_id in {
    "training_wood_sword", "aluminum_bat", "folding_umbrella", "bamboo_sword", "riot_baton",
    "long_umbrella", "carbon_baton", "piezo_blade", "memory_pole", "reflex_blade", "stun_baton",
    "suppressor_rod", "highfreq_blade", "inertia_lance", "gravity_hammer", "phase_blade", "zero_lance"
}}
ARMOR = {item_id for item_id, (shape, _, _) in ITEMS.items()
         if shape in {"beret", "blazer", "trousers", "shoes", "headband", "track_jacket", "track_pants",
                      "runner", "helmet", "vest", "cargo", "combat_boots", "goggles", "labcoat", "mask",
                      "hood_jacket", "circlet", "armor_suit", "greaves", "armor_boots"}}
TRINKETS = set(ITEMS) - WEAPONS - ARMOR - {
    "esper_crystal", "carbon_fiber", "memory_alloy", "piezo_ceramic", "suppressor_fiber", "phase_shard", "black_market_module"
}
MATERIALS = {"esper_crystal", "carbon_fiber", "memory_alloy", "piezo_ceramic", "suppressor_fiber", "phase_shard", "black_market_module"}

# Per-item silhouette coordinates are discrete pixels. Every entry below is a
# small authored recipe, not a generic category silhouette recolored by rarity.
WEAPON_RECIPE = {
    "katana": [("poly", [(5, 25), (8, 28), (26, 6), (29, 2), (25, 4), (6, 23)], 2), ("rect", (3, 24, 9, 29), 1)],
    "bat": [("poly", [(11, 4), (20, 3), (22, 8), (18, 23), (13, 24), (9, 9)], 2), ("rect", (12, 23, 17, 29), 1)],
    "umbrella": [("poly", [(8, 3), (13, 1), (20, 4), (24, 10), (18, 8), (13, 12)], 2), ("line", ((14, 9), (17, 27), 3), 1)],
    "shinai": [("poly", [(13, 3), (19, 4), (17, 24), (14, 27), (11, 23)], 2), ("line", ((12, 10), (18, 10), 1), 1)],
    "baton": [("line", ((7, 26), (25, 6), 5), 2), ("rect", (4, 25, 10, 29), 1)],
    "long_umbrella": [("line", ((10, 28), (19, 6), 4), 2), ("poly", [(16, 8), (19, 2), (24, 7), (19, 11)], 1)],
    "ceramic_blade": [("poly", [(5, 27), (9, 27), (25, 7), (29, 2), (23, 5)], 2), ("rect", (4, 23, 11, 26), 1)],
    "staff": [("line", ((6, 27), (26, 5), 4), 2), ("rect", (20, 8, 29, 11), 1)],
    "curved_blade": [("poly", [(4, 26), (7, 29), (17, 21), (27, 8), (30, 3), (25, 6), (15, 17)], 2), ("poly", [(2, 24), (7, 22), (11, 27), (7, 31)], 1)],
    "stun_baton": [("line", ((7, 28), (23, 7), 5), 2), ("rect", (20, 3, 27, 9), 1)],
    "suppressor": [("line", ((7, 27), (24, 6), 4), 2), ("rect", (3, 24, 11, 30), 1)],
    "serrated_blade": [("poly", [(4, 28), (8, 29), (11, 22), (14, 24), (17, 17), (20, 19), (27, 6), (29, 2), (23, 5)], 2)],
    "lance": [("line", ((5, 29), (25, 6), 3), 2), ("poly", [(22, 8), (28, 1), (29, 9), (25, 11)], 1)],
    "hammer": [("line", ((9, 27), (18, 14), 4), 2), ("rect", (10, 4, 27, 14), 1)],
    "phase_blade": [("poly", [(4, 27), (8, 29), (26, 7), (28, 2), (23, 5), (12, 18)], 2), ("poly", [(12, 18), (17, 14), (15, 21)], 3)],
    "zero_lance": [("line", ((5, 28), (24, 7), 3), 2), ("poly", [(21, 8), (28, 1), (29, 10), (25, 12)], 1)],
}

# Built-in Minecraft 1.21 armor-layer UV silhouette masks as explicit alpha
# islands. These are authored topology masks, no external /tmp files required.
# Region tuples are (x0,y0,x1,y1,mask pattern category).
ARMOR_UV = {
    "1": [(0, 0, 32, 16, "head"), (16, 16, 40, 32, "torso"),
          (40, 16, 56, 32, "arm"), (32, 0, 48, 16, "arm")],
    "2": [(0, 0, 16, 16, "waist"), (16, 0, 40, 16, "waist"),
          (0, 16, 16, 32, "leg"), (16, 16, 32, 32, "leg")],
}


def c(ramp: str, index: int):
    return RAMPS[ramp][index]


def draw_item_glyph(d, shape, outline, shadow, base, light, glint, motif):
    def rect(box, fill, outline_color=None):
        d.rectangle(box, fill=fill, outline=outline_color or outline)
    if shape in ("beret", "headband", "helmet", "goggles", "mask", "circlet"):
        if shape != "headband":
            rect((5, 7, 26, 24), shadow)
        if shape == "beret":
            d.ellipse((4,4,27,20),fill=base,outline=outline); d.rectangle((5,14,26,21),fill=shadow)
        elif shape == "headband":
            rect((4,11,27,17),base); rect((23,13,30,18),glint); rect((8,8,23,10),light)
        elif shape == "helmet":
            d.polygon([(5,19),(7,8),(13,4),(22,6),(27,13),(27,21)],fill=base,outline=outline)
            rect((7,15,25,18),shadow); rect((10,11,23,13),glint)
        elif shape == "goggles":
            rect((4,10,27,19),outline); rect((7,12,14,17),base); rect((18,12,25,17),base)
            rect((9,12,11,13),glint); rect((20,12,22,13),glint)
        elif shape == "mask":
            d.polygon([(5,12),(26,12),(23,24),(16,28),(8,23)],fill=base,outline=outline)
            rect((8,15,13,17),glint); rect((19,15,24,17),glint)
        else:
            d.arc((5,4,27,26),195,345,fill=glint,width=3); rect((5,14,8,20),base); rect((24,14,27,20),base)
    elif shape in ("chest","blazer","track_jacket","vest","labcoat","hood_jacket","armor_suit"):
        d.polygon([(10,4),(14,3),(18,3),(22,4),(28,9),(25,15),(23,13),(25,28),(7,28),(9,13),(6,15),(3,9)],fill=base,outline=outline)
        rect((10,8,22,25),shadow)
        d.line((15,8,15,25),fill=light,width=1)
        if motif in ("tie","zipper"):
            d.polygon([(14,8),(18,8),(17,14),(16,22),(14,14)],fill=glint,outline=outline)
        elif motif in ("plates","chevron"):
            rect((8,11,12,16),glint); rect((20,11,24,16),glint)
            if motif == "chevron": d.line((10,19,16,23,22,19),fill=light,width=2)
        elif motif == "pocket":
            rect((18,16,23,21),light); rect((19,16,22,17),glint)
        elif motif == "core":
            d.polygon([(16,11),(21,16),(16,22),(11,16)],fill=glint,outline=outline)
    elif shape in ("legs","trousers","track_pants","cargo","greaves"):
        d.polygon([(8,4),(24,4),(23,15),(21,28),(16,28),(15,16),(12,28),(7,28)],fill=base,outline=outline)
        d.line((16,7,16,15),fill=light,width=1)
        if motif in ("pockets","glow"):
            rect((7,13,12,18),shadow); rect((20,13,24,18),shadow)
            if motif == "glow": d.point((10,15),fill=glint); d.point((22,15),fill=glint)
        else:
            d.line((9,9,13,9),fill=glint,width=1); d.line((19,9,23,9),fill=glint,width=1)
    elif shape in ("boots","shoes","runner","combat_boots","armor_boots"):
        d.polygon([(7,4),(14,4),(15,19),(23,20),(28,24),(28,28),(6,28),(5,24)],fill=base,outline=outline)
        rect((8,22,25,25),shadow)
        d.line((9,26,25,26),fill=glint,width=1)
        if motif == "tread":
            for x in (10,14,18,22): d.line((x,27,x+1,28),fill=light,width=1)
    elif shape in ("badge","id_card","card","black_card","pass"):
        rect((4,5,27,26),outline); rect((6,7,25,24),base)
        rect((8,9,21,11),glint); rect((8,14,19,15),light); rect((8,17,17,18),light)
        d.polygon([(22,17),(24,20),(22,23),(20,20)],fill=glint,outline=outline)
        if motif == "star":
            d.polygon([(16,13),(18,16),(22,16),(19,18),(20,22),(16,20),(12,22),(13,18),(10,16),(14,16)],fill=glint)
        elif motif == "serial":
            for x in (9,12,15,18): d.point((x,21),fill=glint)
    elif shape in ("wristband","cuff","bracelet","reactor"):
        d.ellipse((4,6,27,26),fill=outline); d.ellipse((8,10,23,22),fill=base)
        d.ellipse((11,12,20,20),fill=shadow)
        if shape == "reactor" or motif == "core":
            d.polygon([(16,10),(21,16),(16,22),(11,16)],fill=glint,outline=outline)
        elif motif == "meter":
            for x,h in ((11,3),(14,6),(17,4),(20,7)): rect((x,16-h,x+1,16),glint)
        else:
            d.line((8,11,22,11),fill=glint,width=2)
            if motif == "lock": rect((14,14,18,18),glint)
    elif shape in ("headphones","headset","earring","lens"):
        d.arc((5,3,27,28),185,355,fill=outline,width=5)
        d.arc((7,4,25,25),190,350,fill=base,width=3)
        rect((5,15,11,23),shadow); rect((22,15,28,23),shadow)
        rect((6,16,10,21),glint); rect((23,16,27,21),glint)
        if motif == "mic": d.line((24,22,19,26),fill=light,width=2)
        if shape == "lens":
            d.ellipse((11,9,21,19),fill=glint,outline=outline); d.point((16,14),fill=outline)
        if shape == "earring": d.arc((13,17,21,27),0,180,fill=glint,width=2)
    elif shape in ("talisman","dogtag","pendant","shield_charm"):
        d.line((15,2,15,7),fill=glint,width=2)
        if shape == "dogtag":
            d.polygon([(9,7),(22,7),(23,24),(16,29),(8,24)],fill=base,outline=outline)
            rect((11,11,20,13),light); rect((11,16,18,17),glint)
        elif shape == "shield_charm":
            d.polygon([(6,8),(24,8),(22,20),(15,28),(8,20)],fill=base,outline=outline)
            d.line((9,12,15,17,21,12),fill=glint,width=2)
        else:
            d.polygon([(16,6),(24,14),(16,27),(8,14)],fill=base,outline=outline)
            if shape == "pendant" or motif == "facet":
                d.polygon([(16,9),(21,14),(16,23),(12,14)],fill=glint,outline=light)
            else:
                rect((13,11,19,20),glint); d.point((16,14),fill=light)
    elif shape in ("crystal","shard"):
        d.polygon([(15,2),(24,9),(22,21),(16,29),(8,22),(6,10)],fill=base,outline=outline)
        d.polygon([(15,5),(18,11),(15,24),(10,20),(9,11)],fill=light)
        d.polygon([(17,7),(22,10),(20,19),(16,23)],fill=glint)
    elif shape in ("fiber_roll","ingot","ceramic","module"):
        rect((5,8,26,24),shadow); rect((7,6,24,22),base)
        if shape == "fiber_roll":
            for y in (9,13,17,21): d.line((8,y,23,y),fill=glint,width=1)
        elif shape == "ingot":
            d.polygon([(8,9),(21,8),(24,12),(10,18)],fill=light)
        elif shape == "ceramic":
            for y in (10,14,18): d.line((4,y,7,y),fill=glint,width=1); d.line((24,y,28,y),fill=glint,width=1)
        else:
            for x in (10,14,18,22): d.line((x,9,x,19),fill=glint,width=1)
    else:
        d.ellipse((6,6,26,26),fill=base,outline=outline)
        d.point((16,10),fill=glint); d.point((16,16),fill=light); d.point((16,22),fill=glint)


def draw_icon(item_id: str, recipe) -> Image.Image:
    shape, ramp_name, motif = recipe
    outline, shadow, base, light, glint = RAMPS.get(ramp_name, SET_RAMPS.get(ramp_name, RAMPS["steel"]))
    image = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)
    if shape in WEAPON_RECIPE:
        for kind, data, color_id in WEAPON_RECIPE[shape]:
            color = (shadow, base, light, glint)[color_id]
            if kind == "line":
                p1, p2, width = data
                draw.line((p1, p2), fill=outline, width=width + 2)
                draw.line((p1, p2), fill=color, width=width)
            elif kind == "poly":
                draw.polygon(data, fill=outline)
                inner = [(x + (1 if x < 16 else -1), y + (1 if y < 16 else -1)) for x, y in data]
                draw.polygon(inner, fill=color)
            elif kind == "rect":
                draw.rectangle(data, fill=outline)
                x0, y0, x1, y1 = data
                draw.rectangle((x0 + 1, y0 + 1, x1 - 1, y1 - 1), fill=color)
        # Distinct, intentional pixel signatures for high-readability variants.
        if "wood" in item_id or "bamboo" in item_id:
            for offset in (12, 18):
                draw.line((13, offset, 18, offset - 5), fill=glint, width=1)
        if "piezo" in item_id or "stun" in item_id:
            for x, y in ((8, 23), (15, 15), (22, 8)):
                draw.point((x, y), fill=glint)
                draw.point((x + 1, y - 1), fill=light)
        if "highfreq" in item_id:
            for x, y in ((14, 16), (18, 12), (22, 8)):
                draw.point((x, y), fill=glint)
        if "phase" in item_id or "zero" in item_id:
            draw.point((15, 14), fill=glint)
            draw.point((16, 13), fill=glint)
    else:
        draw_item_glyph(draw, shape, outline, shadow, base, light, glint, motif)
    # Black pixel-outline, kept fully discrete at 32px.
    mask = image.getchannel("A").point(lambda px: 255 if px else 0)
    expanded = mask.filter(ImageFilter.MaxFilter(3))
    border = Image.new("RGBA", (SIZE, SIZE), outline)
    border.putalpha(expanded)
    border.alpha_composite(image)
    return border


def armor_mask_from_existing(set_name: str, layer: str) -> Image.Image:
    """Keep the vanilla 64x32 UV silhouette mask from the current resource."""
    path = ARMOR_TEX / f"{set_name}_layer_{layer}.png"
    if not path.is_file():
        raise RuntimeError(f"missing checked-in armor UV mask: {path}")
    mask = Image.open(path).convert("RGBA")
    if mask.size != (64, 32):
        raise RuntimeError(f"unexpected armor UV dimensions {mask.size}: {path}")
    return mask.getchannel("A")


def islands(layer: str):
    # Canonical 64x32 player armor UV regions: head/body/arms for layer 1;
    # waist/legs for layer 2. Each is split into front/back/side panels.
    if layer == "1":
        return {
            "helmet": [(0,0,8,8),(8,0,16,8),(16,0,24,8),(24,0,32,8),
                       (0,8,8,16),(8,8,16,16),(16,8,24,16),(24,8,32,16)],
            "torso": [(16,16,20,20),(20,16,28,20),(28,16,32,20),(32,16,36,20),
                      (20,20,28,32),(32,20,36,32),(36,20,40,32),(16,20,20,32)],
            "arm": [(40,16,44,20),(44,16,48,20),(48,16,52,20),(52,16,56,20),
                    (40,20,44,32),(44,20,48,32),(48,20,52,32),(52,20,56,32),
                    (32,0,36,4),(36,0,40,4),(40,0,44,4),(44,0,48,4),
                    (32,4,36,16),(36,4,40,16),(40,4,44,16),(44,4,48,16)]
        }
    return {
        "waist": [(16,0,20,4),(20,0,28,4),(28,0,32,4),(32,0,36,4),
                  (16,4,20,16),(20,4,28,16),(28,4,32,16),(32,4,36,16)],
        "leg": [(0,16,4,20),(4,16,8,20),(8,16,12,20),(12,16,16,20),
                (0,20,4,32),(4,20,8,32),(8,20,12,32),(12,20,16,32),
                (16,16,20,20),(20,16,24,20),(24,16,28,20),(28,16,32,20),
                (16,20,20,32),(20,20,24,32),(24,20,28,32),(28,20,32,32)]
    }


def pixel_pattern(tile, region, color, accent, set_name, part, layer):
    x0, y0, x1, y1 = region
    w, h = x1 - x0, y1 - y0
    # Dark seam and set identity are painted to designated UV islands, never
    # as global scan-lines crossing unrelated faces.
    if part == "torso":
        # Vertical placket/zipper and two compact, asymmetric identifiers.
        cx = x0 + w // 2
        tile.line((cx, y0 + 1, cx, y1 - 2), fill=accent, width=1)
        tile.point((x0 + 2, y0 + 3), fill=accent)
        if set_name in ("bureau", "prototype"):
            tile.rectangle((x0 + 2, y0 + 2, min(x1 - 2, x0 + 4), y0 + 4), fill=accent)
        elif set_name == "school":
            tile.polygon([(cx - 1, y0 + 2),(cx + 1,y0 + 2),(cx,y0 + 6)], fill=accent)
        elif set_name == "sports":
            tile.line((x0 + 2, y0 + 3, x0 + 5, y0 + 5), fill=accent, width=1)
        elif set_name == "lab":
            tile.rectangle((x1 - 5, y0 + 2, x1 - 2, y0 + 5), outline=accent)
        else:
            tile.point((x1 - 3, y0 + 3), fill=accent)
    elif part in ("arm", "leg"):
        # Sewn seams on side/front panels, and a small ID stripe on the outer edge.
        if w <= 4:
            tile.line((x0 + 1, y0 + 1, x0 + 1, y1 - 2), fill=accent, width=1)
        else:
            tile.line((x0 + 1, y0 + 2, x1 - 2, y0 + 2), fill=accent, width=1)
            if set_name == "bureau":
                tile.rectangle((x1 - 3, y0 + 4, x1 - 2, min(y1 - 2, y0 + 7)), fill=accent)
            elif set_name == "sports":
                tile.line((x0 + 1, y0 + 4, x0 + 3, y0 + 6), fill=accent, width=1)
            elif set_name == "night":
                tile.point((x1 - 2, y1 - 3), fill=accent)
    elif part == "helmet":
        if w >= 8 and h >= 8:
            tile.point((x0 + w // 2, y0 + h // 2), fill=accent)
            tile.point((x0 + w // 2 - 1, y0 + h // 2), fill=color)
        if set_name == "lab" and w >= 8:
            tile.rectangle((x0 + 1, y1 - 3, x1 - 2, y1 - 2), fill=accent)
    elif part == "waist":
        tile.line((x0 + 1, y0 + 1, x1 - 2, y0 + 1), fill=accent, width=1)


def create_armor_layer(set_name: str, layer: str) -> Image.Image:
    mask = armor_mask_from_existing(set_name, layer)
    palette = SET_RAMPS[set_name]
    outline, shadow, base, light, accent = palette
    im = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    p = im.load()
    a = mask.load()
    for y in range(32):
        for x in range(64):
            if a[x, y] == 0:
                continue
            # Small block-based fabric shading: face panels light, seams/shadows
            # dark; avoids sampling/tinting from an external vanilla file.
            seam = (x % 4 == 0) or (y % 8 == 0)
            checker = ((x // 2) + (y // 3)) % 5 == 0
            color = shadow if seam else (light if checker else base)
            p[x, y] = color
    draw = ImageDraw.Draw(im)
    for part, regions in islands(layer).items():
        for region in regions:
            x0,y0,x1,y1=region
            # Paint only pixels belonging to the vanilla UV alpha islands.
            tile = ImageDraw.Draw(im)
            pixel_pattern(tile, region, base, accent, set_name, part, layer)
            for y in range(y0,y1):
                for x in range(x0,x1):
                    if a[x,y] == 0:
                        p[x,y]=(0,0,0,0)
    # Restore original alpha after painting trim: no accidental UV bleed.
    im.putalpha(mask)
    return im


def face(region, texture="#layer0"):
    return {side: {"uv": region, "texture": texture} for side in
            ("north", "south", "east", "west", "up", "down")}


def box(x0, y0, z0, x1, y1, z1, region, rotation=None):
    element = {"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": face(region)}
    if rotation:
        element["rotation"] = rotation
    return element


def weapon_elements(shape: str):
    """Low-poly, vanilla item-model geometry. All elements stay near a 16-unit grid."""
    handle = (0, 0, 4, 8)
    metal = (4, 0, 12, 16)
    accent = (12, 0, 16, 8)
    dark = (0, 8, 4, 16)
    h = box(7, 0, 7, 9, 5, 9, handle)
    guard = box(5.5, 4.5, 6.5, 10.5, 6, 9.5, accent)
    blade = box(7.2, 6, 7.2, 8.8, 16, 8.8, metal)
    if shape == "katana":
        return [h, guard, blade]
    if shape == "shinai":
        return [h, box(7.1, 4, 7.1, 8.9, 16, 8.9, metal), box(5.8, 3.5, 6.5, 10.2, 5, 9.5, dark)]
    if shape == "curved_blade":
        return [h, guard, box(7.2, 6, 7.2, 8.8, 16, 8.8, metal,
                              {"origin": [8, 6, 8], "axis": "z", "angle": -10, "rescale": False})]
    if shape == "ceramic_blade":
        return [h, guard, blade, box(7.1, 14.5, 7.1, 8.9, 16, 8.9, accent)]
    if shape == "serrated_blade":
        return [h, guard, blade, box(8.7, 12, 7.2, 10.2, 13, 8.8, accent),
                box(8.7, 9, 7.2, 10.2, 10, 8.8, accent)]
    if shape == "phase_blade":
        return [h, guard, blade, box(7.0, 15, 7.0, 9, 16, 9, accent),
                box(8.8, 14.5, 7.2, 10.2, 15.2, 8.8, accent)]
    if shape == "bat":
        return [box(7, 0, 7, 9, 6, 9, handle), box(5.5, 5, 6.5, 10.5, 16, 9.5, metal),
                box(4.8, 14, 6, 11.2, 16, 10, accent)]
    if shape == "baton":
        return [box(7, 0, 7, 9, 4, 9, handle), box(7.1, 4, 7.1, 8.9, 16, 8.9, metal)]
    if shape == "stun_baton":
        return [box(7, 0, 7, 9, 4, 9, handle), box(7.1, 4, 7.1, 8.9, 15, 8.9, metal),
                box(6.5, 14.5, 6.5, 9.5, 16, 9.5, accent)]
    if shape == "suppressor":
        return [box(7, 0, 7, 9, 4, 9, handle), box(7.1, 4, 7.1, 8.9, 16, 8.9, metal),
                box(6.2, 7, 6.2, 9.8, 8, 9.8, accent), box(6.2, 11, 6.2, 9.8, 12, 9.8, accent)]
    if shape == "staff":
        return [box(7, 0, 7, 9, 16, 9, metal), box(5.5, 14, 5.5, 10.5, 16, 10.5, accent)]
    if shape == "long_umbrella":
        return [box(7, 0, 7, 9, 16, 9, metal), box(3.5, 12, 6, 8, 16, 10, accent),
                box(8, 12, 6, 12.5, 16, 10, accent), box(6, 15, 6, 10, 16, 10, metal)]
    if shape == "umbrella":
        return [box(7, 0, 7, 9, 5, 9, handle), box(7.1, 4, 7.1, 8.9, 16, 8.9, metal),
                box(6.5, 13, 6.5, 9.5, 16, 9.5, accent)]
    if shape == "lance":
        return [box(7, 0, 7, 9, 16, 9, metal), box(6, 15, 6, 10, 16, 10, accent)]
    if shape == "inertia_lance":
        return [box(7, 0, 7, 9, 16, 9, metal), box(6, 14, 6, 10, 16, 10, accent),
                box(7.5, 15, 7.5, 8.5, 16, 8.5, dark)]
    if shape == "zero_lance":
        return [box(7, 0, 7, 9, 16, 9, metal), box(5.5, 14, 6, 8, 16, 10, accent),
                box(8, 14, 6, 10.5, 16, 10, accent)]
    if shape == "hammer":
        return [box(7, 0, 7, 9, 13, 9, handle), box(4, 11, 5, 12, 16, 11, metal),
                box(5, 12, 5.5, 11, 15, 10.5, accent)]
    return [h, guard, blade]


def weapon_atlas(ramp) -> Image.Image:
    """32x32 material atlas split into handle, metal, accent, and dark regions."""
    outline, shadow, base, light, glint = ramp
    accent = light
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rectangle((0, 0, 7, 15), fill=outline)
    d.rectangle((1, 1, 6, 14), fill=shadow)
    for y in range(2, 15, 3):
        d.line((1, y, 6, y), fill=base, width=1)
    d.rectangle((8, 0, 23, 31), fill=outline)
    d.rectangle((9, 1, 22, 30), fill=base)
    for i in range(10):
        d.line((10 + i, 1, 20 + i, 30), fill=light if i % 2 == 0 else base, width=1)
    d.rectangle((24, 0, 31, 15), fill=outline)
    d.rectangle((25, 1, 30, 14), fill=accent)
    for i in range(4):
        d.line((26, 3 + i * 3, 29, 3 + i * 3), fill=glint, width=1)
    d.rectangle((0, 16, 7, 31), fill=outline)
    d.rectangle((1, 17, 6, 30), fill=shadow)
    return im


def model_json(item_id: str, category: str) -> dict:
    if category == "weapon":
        style = "blade"
        if item_id in {"aluminum_bat", "riot_baton", "carbon_baton", "stun_baton", "suppressor_rod", "gravity_hammer"}:
            style = "blunt"
        elif item_id in {"long_umbrella", "memory_pole", "inertia_lance", "zero_lance"}:
            style = "polearm"
        scale = 0.82 if item_id in {"training_wood_sword", "bamboo_sword", "riot_baton"} else 1.0
        gui_scale = 0.90 if style == "blade" else 0.82
        # Keep vanilla block/item geometry for maximum compatibility, but tune
        # the render transforms so slender weapons read in both hands and GUI.
        return {
            "parent": "minecraft:item/handheld",
            "textures": {"layer0": f"dushiyineng:item/{item_id}_model",
                         "particle": f"dushiyineng:item/{item_id}_model"},
            "gui_light": "front",
            "elements": weapon_elements(ITEMS[item_id][0]),
            "display": {
                "thirdperson_righthand": {"rotation": [0, -90, 55], "translation": [0, 4, 1], "scale": [scale, scale, scale]},
                "thirdperson_lefthand": {"rotation": [0, 90, -55], "translation": [0, 4, 1], "scale": [scale, scale, scale]},
                "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1, 3.2, 1], "scale": [scale * 0.90, scale * 0.90, scale * 0.90]},
                "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1, 3.2, 1], "scale": [scale * 0.90, scale * 0.90, scale * 0.90]},
                "gui": {"rotation": [15, -25, -5], "translation": [0, 0, 0], "scale": [gui_scale, gui_scale, gui_scale]},
                "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.55, 0.55, 0.55]},
                "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.78, 0.78, 0.78]}
            }
        }
    return {"parent": "minecraft:item/generated", "textures": {"layer0": f"dushiyineng:item/{item_id}"}}


def validate(stage: Path) -> None:
	for item_id in ITEMS:
		if item_id in WEAPONS:
			continue
		icon = Image.open(stage / "textures" / "item" / f"{item_id}.png")
        if icon.size != (32, 32) or icon.mode != "RGBA":
            raise RuntimeError(f"invalid item icon {item_id}: {icon.size} {icon.mode}")
        model = json.loads((stage / "models" / "item" / f"{item_id}.json").read_text(encoding="utf-8"))
        expected = f"dushiyineng:item/{item_id}_model" if item_id in WEAPONS else f"dushiyineng:item/{item_id}"
        if model.get("textures", {}).get("layer0") != expected:
            raise RuntimeError(f"item model texture mismatch: {item_id}")
        if item_id in WEAPONS:
            if not model.get("elements"):
                raise RuntimeError(f"weapon model has no 3D elements: {item_id}")
            atlas = Image.open(stage / "textures" / "item" / f"{item_id}_model.png")
            if atlas.size != (32, 32) or atlas.mode != "RGBA":
                raise RuntimeError(f"bad weapon atlas {item_id}: {atlas.size} {atlas.mode}")
    for set_name in SET_RAMPS:
        for layer in ("1", "2"):
            tex = Image.open(stage / "textures" / "models" / "armor" / f"{set_name}_layer_{layer}.png")
            if tex.size != (64, 32) or tex.mode != "RGBA":
                raise RuntimeError(f"invalid armor UV {set_name} {layer}: {tex.size} {tex.mode}")
    for set_name in ("bureau", "night", "prototype"):
        tex = Image.open(stage / "textures" / "armor" / f"{set_name}_3d.png")
        if tex.size != (64, 64) or tex.mode != "RGBA":
            raise RuntimeError(f"invalid geo armor texture {set_name}: {tex.size} {tex.mode}")


def geo_armor_texture(set_name: str) -> Image.Image:
    """64x64 player-skin-UV texture for the three Geo-style armour shells."""
    outline, shadow, base, light, accent = SET_RAMPS[set_name]
    im = Image.new("RGBA", (64, 64), outline)
    d = ImageDraw.Draw(im)
    # Standard player-skin UV islands are filled with a readable two-tone cloth/metal pattern.
    for box in ((8, 8, 16, 16), (16, 16, 40, 32), (40, 16, 56, 32),
                (0, 16, 16, 32), (16, 32, 24, 48), (24, 32, 32, 48)):
        x0, y0, x1, y1 = box
        d.rectangle(box, fill=base)
        for y in range(y0 + 1, y1, 4):
            d.line((x0 + 1, y, x1 - 1, y), fill=shadow, width=1)
        d.line((x0 + 1, y0 + 1, x1 - 1, y0 + 1), fill=light, width=1)
    # Helmet face/visor and chest emblem.
    d.rectangle((8, 8, 16, 12), fill=shadow)
    d.rectangle((10, 10, 14, 11), fill=accent)
    d.rectangle((20, 20, 28, 22), fill=accent)
    d.rectangle((22, 24, 26, 28), fill=light)
    d.rectangle((42, 18, 46, 30), fill=accent)
    # Set-specific seam color; not just a tier tint.
    if set_name == "bureau":
        d.rectangle((18, 26, 30, 28), fill=accent)
    elif set_name == "night":
        d.line((18, 18, 30, 28), fill=accent, width=1)
    else:
        d.rectangle((22, 16, 26, 20), fill=accent)
    return im


def write_staged() -> None:
    # Read all existing alpha masks before creating/replacing outputs.
    masks = {(s, layer): armor_mask_from_existing(s, layer) for s in SET_RAMPS for layer in ("1", "2")}
    with tempfile.TemporaryDirectory(prefix="gear-art-", dir=ROOT) as tmp:
        stage = Path(tmp)
        (stage / "textures" / "item").mkdir(parents=True)
        (stage / "textures" / "models" / "armor").mkdir(parents=True)
        (stage / "models" / "item").mkdir(parents=True)
		for item_id, recipe in ITEMS.items():
			if item_id in WEAPONS:
				continue
			draw_icon(item_id, recipe).save(stage / "textures" / "item" / f"{item_id}.png")
            category = "weapon" if item_id in WEAPONS else "gear"
            if category == "weapon":
                weapon_atlas(RAMPS[recipe[1]]).save(stage / "textures" / "item" / f"{item_id}_model.png")
            data = model_json(item_id, category)
            (stage / "models" / "item" / f"{item_id}.json").write_text(
                json.dumps(data, ensure_ascii=False, indent="\t") + "\n", encoding="utf-8")
        for set_name in ("bureau", "night", "prototype"):
            (stage / "textures" / "armor").mkdir(parents=True, exist_ok=True)
            geo_armor_texture(set_name).save(stage / "textures" / "armor" / f"{set_name}_3d.png")
        for set_name in SET_RAMPS:
            for layer in ("1", "2"):
                # Use the preserved alpha masks loaded above, then author each UV pass.
                original = ARMOR_TEX / f"{set_name}_layer_{layer}.png"
                mask = masks[(set_name, layer)]
                palette = SET_RAMPS[set_name]
                outline, shadow, base, light, accent = palette
                im = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
                p = im.load(); a = mask.load()
                for y in range(32):
                    for x in range(64):
                        if a[x,y] == 0: continue
                        seam = (x % 4 == 0) or (y % 8 == 0)
                        checker = ((x // 2) + (y // 3)) % 5 == 0
                        p[x,y] = shadow if seam else (light if checker else base)
                draw = ImageDraw.Draw(im)
                for part, regions in islands(layer).items():
                    for region in regions:
                        pixel_pattern(draw, region, base, accent, set_name, part, layer)
                im.putalpha(mask)
                im.save(stage / "textures" / "models" / "armor" / f"{set_name}_layer_{layer}.png")
        validate(stage)
        # Commit only after every item/model/UV validates. Existing non-gear assets are untouched.
        for sub in ("textures/item", "textures/models/armor", "textures/armor", "models/item"):
            source = stage / sub
            target = ASSETS / sub
            target.mkdir(parents=True, exist_ok=True)
            for file in source.iterdir():
                os.replace(file, target / file.name)


if __name__ == "__main__":
    write_staged()
    print(f"authored {len(ITEMS)} gear sprites and {len(SET_RAMPS) * 2} armor UV layers")
