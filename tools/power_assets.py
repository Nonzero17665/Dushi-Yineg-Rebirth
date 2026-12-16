"""Generate power-grid block textures, models, loot tables and recipes."""
from __future__ import annotations

import json
import math
import random
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/dushiyineng"
DATA = ROOT / "src/main/resources/data/dushiyineng"
KINDS = ["wind_turbine", "solar_array", "battery_bank", "grid_relay", "ability_developer"]

NAVY = (7, 21, 34, 255)
STEEL = (32, 54, 72, 255)
CYAN = (69, 230, 255, 255)
MAGENTA = (255, 61, 110, 255)
GOLD = (255, 200, 87, 255)
GREEN = (84, 255, 176, 255)


def texture(name: str) -> Image.Image:
    size = 64
    im = Image.new("RGBA", (size, size), NAVY)
    d = ImageDraw.Draw(im)
    rng = random.Random(name)
    # panel seams and rivets
    for y in range(0, size, 16):
        d.line((0, y, size, y), fill=STEEL, width=1)
    for x in range(0, size, 16):
        d.line((x, 0, x, size), fill=(14, 38, 54, 255), width=1)
    for _ in range(26):
        x = rng.randrange(2, 61)
        y = rng.randrange(2, 61)
        d.point((x, y), fill=(60, 92, 112, 255))
    for cx, cy in ((5, 5), (58, 5), (5, 58), (58, 58)):
        d.ellipse((cx - 1, cy - 1, cx + 1, cy + 1), fill=CYAN)

    if name == "wind_turbine":
        d.rectangle((4, 50, 60, 61), fill=(22, 42, 58, 255))
        d.rectangle((27, 22, 37, 52), fill=(40, 68, 86, 255), outline=CYAN)
        d.rectangle((24, 17, 40, 25), fill=STEEL, outline=CYAN)
        for a in range(0, 360, 120):
            ang = math.radians(a - 90)
            d.line((32, 20, 32 + math.cos(ang) * 22, 20 + math.sin(ang) * 22), fill=CYAN, width=3)
        d.ellipse((29, 17, 35, 23), fill=GOLD)
        d.rectangle((10, 46, 18, 50), fill=CYAN)
        d.rectangle((46, 46, 54, 50), fill=MAGENTA)
    elif name == "solar_array":
        d.rectangle((3, 14, 61, 55), fill=(5, 22, 42, 255), outline=CYAN, width=2)
        for x in range(8, 61, 12):
            d.line((x, 15, x, 54), fill=(28, 76, 110, 255), width=1)
        for y in range(20, 55, 10):
            d.line((4, y, 60, y), fill=(28, 76, 110, 255), width=1)
        # diagonal reflection
        d.polygon([(8, 52), (30, 16), (42, 16), (20, 52)], fill=(70, 150, 190, 110))
        d.rectangle((20, 55, 44, 61), fill=STEEL, outline=GOLD)
        d.ellipse((53, 6, 58, 11), fill=GOLD)
    elif name == "battery_bank":
        d.rectangle((6, 8, 58, 58), fill=(12, 30, 44, 255), outline=CYAN, width=2)
        for i, color in enumerate((GREEN, CYAN, CYAN, GOLD)):
            y = 16 + i * 9
            d.rectangle((13, y, 51, y + 5), fill=(8, 20, 30, 255), outline=STEEL)
            d.rectangle((15, y + 1, 15 + int(31 * (0.85 - i * 0.15)), y + 4), fill=color)
        d.rectangle((25, 2, 31, 8), fill=GOLD)
        d.rectangle((38, 2, 44, 8), fill=MAGENTA)
        d.line((13, 52, 52, 52), fill=MAGENTA, width=2)
    elif name == "grid_relay":
        d.rectangle((6, 52, 58, 62), fill=(18, 38, 54, 255), outline=STEEL)
        d.rectangle((28, 20, 36, 54), fill=STEEL, outline=CYAN)
        for r in (16, 10, 5):
            d.arc((32 - r, 18 - r, 32 + r, 18 + r), 200, 340, fill=CYAN, width=2)
        d.ellipse((29, 15, 35, 21), fill=MAGENTA)
        for x in (14, 50):
            d.rectangle((x - 3, 44, x + 3, 53), fill=STEEL, outline=CYAN)
            d.ellipse((x - 3, 40, x + 3, 46), fill=GOLD)
    elif name == "ability_developer":
        d.rectangle((4, 6, 60, 42), fill=(4, 16, 28, 255), outline=CYAN, width=2)
        for i in range(6):
            x = 9 + i * 8
            d.rectangle((x, 11 + (i % 3) * 3, x + 6, 13 + (i % 3) * 3), fill=CYAN if i % 2 else GREEN)
        d.rectangle((8, 24, 38, 38), fill=(12, 50, 70, 255), outline=(30, 150, 180, 255))
        for x in range(11, 36, 6):
            d.line((x, 28, x + 2, 34), fill=GOLD, width=1)
        d.rectangle((43, 24, 57, 38), fill=MAGENTA)
        d.rectangle((8, 46, 59, 60), fill=STEEL, outline=(22, 50, 68, 255))
        for i in range(8):
            d.rectangle((12 + i * 6, 49, 15 + i * 6, 53), fill=CYAN if i % 3 else MAGENTA)
        d.rectangle((16, 2, 52, 6), fill=(24, 62, 80, 255), outline=GOLD)

    im = im.filter(ImageFilter.SMOOTH)
    return im


def model(name: str) -> dict:
    if name == "wind_turbine":
        elements = [
            {"from": [1, 0, 1], "to": [15, 3, 15], "faces": {f: {"texture": "#all"} for f in "north south east west up down".split()}},
            {"from": [6, 3, 6], "to": [10, 11, 10], "faces": {f: {"texture": "#all"} for f in "north south east west up down".split()}},
            {"from": [4, 10, 5], "to": [12, 14, 11], "faces": {f: {"texture": "#all"} for f in "north south east west up down".split()}},
            {"from": [0, 11, 7], "to": [16, 13, 9], "faces": {f: {"texture": "#all"} for f in "north south east west up down".split()}},
            {"from": [7, 11, 4], "to": [9, 13, 12], "faces": {f: {"texture": "#all"} for f in "north south east west up down".split()}},
        ]
    elif name == "solar_array":
        elements = [
            {"from": [1, 0, 1], "to": [15, 4, 15], "faces": {f: {"texture": "#all"} for f in "north south east west up down".split()}},
            {"from": [5, 14, 1], "to": [7, 16, 15], "faces": {f: {"texture": "#all"} for f in "north south east west up down".split()}},
            {"from": [1, 16, 2], "to": [15, 18, 14], "rotation": {"origin": [8, 17, 8], "axis": "z", "angle": -22.5},
             "faces": {f: {"texture": "#all"} for f in "north south east west up down".split()}},
        ]
    elif name == "battery_bank":
        elements = [
            {"from": [1, 0, 1], "to": [15, 15, 15], "faces": {f: {"texture": "#all"} for f in "north south east west up down".split()}},
            {"from": [4, 15, 5], "to": [6, 17, 7], "faces": {f: {"texture": "#all"} for f in "north south east west up down".split()}},
            {"from": [10, 15, 5], "to": [12, 17, 7], "faces": {f: {"texture": "#all"} for f in "north south east west up down".split()}},
        ]
    elif name == "grid_relay":
        elements = [
            {"from": [1, 0, 1], "to": [15, 3, 15], "faces": {f: {"texture": "#all"} for f in "north south east west up down".split()}},
            {"from": [6, 3, 6], "to": [10, 12, 10], "faces": {f: {"texture": "#all"} for f in "north south east west up down".split()}},
        ]
    else:
        elements = [
            {"from": [1, 0, 1], "to": [15, 14, 15], "faces": {f: {"texture": "#all"} for f in "north south east west up down".split()}},
        ]
    return {"textures": {"all": f"dushiyineng:block/{name}", "particle": f"dushiyineng:block/{name}"}, "elements": elements}


def write_json(path: Path, obj: dict):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def main():
    for name in KINDS:
        texture(name).save(ASSETS / "textures/block" / f"{name}.png")
        write_json(ASSETS / "blockstates" / f"{name}.json", {"variants": {"": {"model": f"dushiyineng:block/{name}"}}})
        write_json(ASSETS / "models/block" / f"{name}.json", model(name))
        write_json(ASSETS / "models/item" / f"{name}.json", {"parent": f"dushiyineng:block/{name}"})
        write_json(DATA / "loot_table/blocks" / f"{name}.json", {
            "type": "minecraft:block",
            "pools": [{"rolls": 1, "bonus_rolls": 0, "entries": [{"type": "minecraft:item", "name": f"dushiyineng:{name}"}],
                       "conditions": [{"condition": "minecraft:survives_explosion"}]}],
            "random_sequence": f"dushiyineng:blocks/{name}",
        })
    recipes = {
        "wind_turbine": ([" I ", "ICI", " R "], {"I": "minecraft:iron_ingot", "C": "minecraft:copper_ingot", "R": "minecraft:redstone"}),
        "solar_array": (["GGG", "SCS", " R "], {"G": "minecraft:glass", "S": "minecraft:copper_ingot", "C": "minecraft:glass_pane", "R": "minecraft:redstone"}),
        "battery_bank": (["ICI", "RLR", "ICI"], {"I": "minecraft:iron_ingot", "C": "minecraft:copper_ingot", "R": "minecraft:redstone_block", "L": "minecraft:redstone"}),
        "grid_relay": ([" C ", "IRI", " R "], {"C": "minecraft:copper_ingot", "I": "minecraft:iron_ingot", "R": "minecraft:redstone"}),
        "ability_developer": (["III", "GLG", " R "], {"I": "minecraft:iron_ingot", "G": "minecraft:gold_ingot", "L": "minecraft:lapis_lazuli", "R": "minecraft:redstone"}),
    }
    for name, (pattern, raw_key) in recipes.items():
        key = {letter: {"item": item} for letter, item in raw_key.items()}
        write_json(DATA / "recipe" / f"power_{name}.json", {
            "type": "minecraft:crafting_shaped",
            "category": "misc",
            "pattern": pattern,
            "key": key,
            "result": {"id": f"dushiyineng:{name}", "count": 1},
        })
    print("power assets generated")


if __name__ == "__main__":
    main()
