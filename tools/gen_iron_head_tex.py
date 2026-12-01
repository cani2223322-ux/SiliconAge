"""The Iron Drill Head (2026-12-01): the steel head recoloured to plain iron - warmer and lighter, a few rust specks.
Run from the repo root: py -3 tools/gen_iron_head_tex.py"""
import os

from PIL import Image

ITEMS = os.path.join("src", "main", "resources", "assets", "siliconage", "textures", "items")
src = Image.open(os.path.join(ITEMS, "drillHeadSteel.png")).convert("RGBA")
out = src.copy()
for y in range(src.height):
    for x in range(src.width):
        r, g, b, a = src.getpixel((x, y))
        if a == 0 or max(r, g, b) < 40:          # transparency and the black outline stay
            continue
        lum = (r * 3 + g * 6 + b) / 10.0
        k = min(1.0, lum / 200.0)
        c = (int(58 + 162 * k), int(57 + 158 * k), int(55 + 152 * k))   # iron grey, a touch warm
        if y > 10 and (x * 7 + y * 13) % 23 == 0:                      # rust specks on the cone
            c = (0x9a, 0x5a, 0x34)
        out.putpixel((x, y), c + (a,))
out.save(os.path.join(ITEMS, "drillHeadIron.png"))
print("ok")
