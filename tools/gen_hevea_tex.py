# -*- coding: utf-8 -*-
"""The hevea (rubber tree) and its plantation (2026-12-02, concepts made with BroRouter): a smooth grey-brown bark with
lenticels, a tapping cut leaking latex (fresh) or a dried scar, pale rings on top, glossy dark leaves, the sapling; the
latex cup; the latex, the tap; the Plantation Controller's front and its two modules.

Writes: textures/blocks heveaLog_side, heveaLog_top, heveaTap_fresh, heveaTap_dry, heveaLeaves, heveaLeaves_opaque,
heveaSapling, latexCup_side, latexCup_empty, latexCup_full (16 x 16, as the vanilla wood); machinePlantationFront (32 x 32,
from the water pump's frame); textures/items latex, heveaTap, upgradeFarmRange, upgradeFarmFelling (32 x 32).

Usage: python tools/gen_hevea_tex.py [project dir] [--preview file.png]
"""
import os
import random
import sys

from PIL import Image

ARGS = sys.argv[1:]
PREVIEW = None
if '--preview' in ARGS:
    i = ARGS.index('--preview')
    PREVIEW = ARGS[i + 1]
    del ARGS[i:i + 2]
PROJECT = ARGS[0] if ARGS else os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
TEX = os.path.join(PROJECT, 'src', 'main', 'resources', 'assets', 'siliconage', 'textures')
BLOCKS, ITEMS = os.path.join(TEX, 'blocks'), os.path.join(TEX, 'items')
CLEAR = (0, 0, 0, 0)


def clamp(v):
    return max(0, min(255, int(round(v))))


def shade(c, k):
    return tuple(clamp(v * k) for v in c[:3]) + (255,)


def px(im, x, y, c):
    if 0 <= x < im.size[0] and 0 <= y < im.size[1]:
        im.putpixel((x, y), c if len(c) == 4 else c + (255,))


# ---------------------------------------------------------------------------------------------------- bark and wood
BARK = (124, 114, 100)


def bark(seed=11):
    r = random.Random(seed)
    im = Image.new('RGBA', (16, 16))
    cols = [r.uniform(0.9, 1.08) for _ in range(16)]        # vertical streaks of a smooth bark
    for y in range(16):
        for x in range(16):
            k = cols[x] * r.uniform(0.95, 1.05)
            im.putpixel((x, y), shade(BARK, k))
    for x in (2, 7, 12):                                     # the darker furrows
        for y in range(16):
            if r.random() < 0.8:
                im.putpixel((x, y), shade(BARK, 0.82))
    for _ in range(7):                                       # lenticels: short pale dashes across
        x, y = r.randrange(0, 15), r.randrange(0, 16)
        im.putpixel((x, y), shade(BARK, 1.3))
        im.putpixel((x + 1, y), shade(BARK, 1.22))
    return im


def log_top():
    im = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            d = max(abs(x - 7.5), abs(y - 7.5))
            if d > 6.6:
                c = shade(BARK, 0.9 if (x + y) % 3 else 0.8)
            else:
                ring = int(((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5)
                c = (214, 196, 150, 255) if ring % 2 else (190, 168, 120, 255)
            im.putpixel((x, y), c)
    for p in ((7, 7), (8, 8), (7, 8), (8, 7)):
        im.putpixel(p, (150, 120, 80, 255))
    return im


CUT = [(4, 4), (5, 5), (6, 5), (7, 6), (8, 7), (9, 7), (10, 8), (11, 9)]      # the diagonal tapping cut


def tap(fresh):
    im = bark()
    for x, y in CUT:
        px(im, x, y, (58, 34, 20) if fresh else (96, 56, 30))
        px(im, x, y - 1, (92, 60, 38) if fresh else (128, 80, 46))                # the cut's upper lip
    if fresh:
        for x, y in CUT[1::2]:                                                     # latex beading on the lower edge
            px(im, x, y + 1, (246, 244, 236))
        for y in range(10, 15):                                                    # and running down to a drop
            px(im, 11, y, (238, 236, 228) if y % 2 else (252, 252, 248))
        px(im, 11, 15, (255, 255, 255))
        px(im, 12, 9, (255, 255, 255))
    else:
        for x, y in CUT:                                                           # a dried brown crust
            if (x + y) % 2:
                px(im, x, y + 1, (140, 88, 52))
    return im


# ---------------------------------------------------------------------------------------------------- leaves, sapling
LEAF = [(30, 78, 34), (40, 102, 42), (58, 128, 54), (92, 160, 74)]


def leaves(opaque, seed=21):
    r = random.Random(seed)
    im = Image.new('RGBA', (16, 16), CLEAR if not opaque else (22, 54, 24, 255))
    for _ in range(46):                                       # glossy leaves: a 3 x 2 blade, a lit edge
        x, y = r.randrange(-1, 16), r.randrange(-1, 16)
        tone = r.randrange(0, 3)
        for dx, dy in ((0, 0), (1, 0), (2, 0), (0, 1), (1, 1)):
            px(im, (x + dx) % 16, (y + dy) % 16, LEAF[tone])
        px(im, (x + 2) % 16, y % 16, LEAF[min(3, tone + 1)])
    if not opaque:
        for y in range(16):                                   # a few holes so the crown reads as leaves
            for x in range(16):
                if im.getpixel((x, y))[3] and r.random() < 0.03:
                    im.putpixel((x, y), CLEAR)
    return im


def sapling():
    im = Image.new('RGBA', (16, 16), CLEAR)
    for y in range(5, 16):
        px(im, 7, y, (150, 140, 122) if y % 3 else (122, 112, 98))
    for y in range(9, 16):
        px(im, 8, y, (112, 102, 88))
    for (x, y, t) in ((4, 4, 1), (5, 4, 2), (6, 5, 1), (9, 3, 2), (10, 3, 3), (8, 4, 1), (5, 8, 1), (4, 8, 2), (6, 9, 1),
                      (10, 7, 2), (11, 7, 1), (9, 8, 1), (7, 2, 2), (7, 3, 1), (6, 3, 3), (8, 1, 3)):
        px(im, x, y, LEAF[t])
    return im


# ---------------------------------------------------------------------------------------------------- the cup
CLAY = (160, 84, 52)


def cup_side():
    im = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            k = 1.0 + (0.08 if (x * 7 + y * 3) % 5 == 0 else 0) - (0.1 if y % 6 == 0 else 0)
            im.putpixel((x, y), shade(CLAY, k))
    return im


def cup_top(full):
    im = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            if full:
                c = (246, 244, 236, 255) if (x + y) % 4 else (226, 222, 210, 255)
            else:
                c = shade(CLAY, 0.55 if (x + y) % 3 else 0.48)
            im.putpixel((x, y), c)
    return im


# ---------------------------------------------------------------------------------------------------- items, 32 x 32
def latex_item():
    im = Image.new('RGBA', (32, 32), CLEAR)
    cx, cy = 16, 18
    for y in range(32):
        for x in range(32):
            d = ((x - cx) / 10.5) ** 2 + ((y - cy) / 8.5) ** 2
            top = ((x - 14) / 6.5) ** 2 + ((y - 10) / 5.5) ** 2  # a softer lump on top
            if d <= 1 or top <= 1:
                light = 1.0 - 0.25 * max(0, (x - cx) / 10.5 + (y - cy) / 8.5)
                c = shade((236, 230, 206), light)
                im.putpixel((x, y), c)
    out = im.copy()
    for y in range(32):                                       # a dark outline as the mod's items have
        for x in range(32):
            if im.getpixel((x, y))[3]:
                continue
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                xx, yy = x + dx, y + dy
                if 0 <= xx < 32 and 0 <= yy < 32 and im.getpixel((xx, yy))[3]:
                    out.putpixel((x, y), (60, 54, 44, 255))
                    break
    for p in ((11, 13), (12, 12), (12, 13), (13, 12), (18, 9), (19, 9)):
        out.putpixel(p, (255, 255, 255, 255))
    return out


def tap_item():
    im = Image.new('RGBA', (32, 32), CLEAR)
    for i in range(14):                                       # the wooden handle, a diagonal
        for w in range(3):
            px(im, 4 + i + w, 27 - i, (126, 88, 50) if w else (96, 64, 34))
    for y in range(8, 17):                                    # the iron spout - a short trough
        for x in range(16, 28):
            if y == 8 or y == 16 or x == 16:
                px(im, x, y, (70, 74, 82))
            elif y < 11:
                px(im, x, y, (214, 218, 226))
            else:
                px(im, x, y, (160, 166, 176) if y < 14 else (122, 128, 138))
    for x in range(28, 31):                                   # the lip
        px(im, x, 15, (70, 74, 82))
        px(im, x, 14, (190, 196, 206))
    px(im, 30, 17, (246, 244, 236))                           # a drop of latex
    px(im, 30, 18, (226, 222, 210))
    return im


def upgrade(base_name, band, icon):
    """An upgrade card of the mod's (upgradeEjector's) with its band recoloured and a new picture."""
    im = Image.open(os.path.join(ITEMS, base_name)).convert('RGBA')
    src = im.copy()
    # the band: the ejector's gold top - recolour every strongly yellow pixel
    for y in range(32):
        for x in range(32):
            r, g, b, a = src.getpixel((x, y))
            if a and r > 150 and g > 100 and b < 90 and y < 12:
                k = (r + g) / 2 / 210
                im.putpixel((x, y), shade(band, k))
    # the face: clear the old picture (rows 12..25 inside the card) to the card's own colour
    face = src.getpixel((16, 24))
    for y in range(12, 26):
        for x in range(7, 25):
            im.putpixel((x, y), face)
    icon(im)
    return im


def range_icon(im):
    g = (110, 220, 110, 255)
    d = (40, 120, 50, 255)
    for x in range(10, 22):                                   # a square plot
        px(im, x, 14, d)
        px(im, x, 23, d)
    for y in range(14, 24):
        px(im, 10, y, d)
        px(im, 21, y, d)
    for (x, y) in ((15, 18), (16, 18), (15, 19), (16, 19)):  # the sapling in the middle
        px(im, x, y, g)
    for i in range(3):                                        # four arrows outwards
        px(im, 8 - i, 18 - i, g)
        px(im, 8 - i, 19 + i, g)
        px(im, 23 + i, 18 - i, g)
        px(im, 23 + i, 19 + i, g)
    for y in range(17, 21):
        px(im, 6, y, g)
        px(im, 25, y, g)


def felling_icon(im):
    wood = (126, 88, 50, 255)
    steel = (200, 206, 216, 255)
    dark = (70, 74, 82, 255)
    for i in range(11):                                       # the handle
        px(im, 10 + i, 24 - i, wood)
        px(im, 11 + i, 24 - i, wood)
    for y in range(12, 19):                                   # the blade
        for x in range(17, 24):
            if (x - 17) + (y - 12) < 10 and (x - 17) >= (y - 12) - 3:
                px(im, x, y, steel)
    for i in range(7):
        px(im, 23, 12 + i, dark)
    for (x, y) in ((8, 17), (9, 17), (8, 18), (9, 18), (8, 19), (9, 19)):   # a stump
        px(im, x, y, (150, 120, 80, 255))


def plantation_front():
    im = Image.open(os.path.join(BLOCKS, 'machineWaterPumpFront.png')).convert('RGBA')
    for y in range(7, 25):                                    # the pump's inner panel becomes a dark screen
        for x in range(7, 25):
            im.putpixel((x, y), (26, 34, 36, 255) if (x + y) % 2 else (30, 40, 42, 255))
    for x in range(7, 25):
        im.putpixel((x, 7), (54, 70, 72, 255))
    lg, dg, tr = (96, 200, 96, 255), (50, 140, 60, 255), (150, 120, 80, 255)
    crown = [(15, 9), (16, 9), (14, 10), (15, 10), (16, 10), (17, 10), (13, 11), (14, 11), (15, 11), (16, 11), (17, 11), (18, 11),
             (13, 12), (14, 12), (15, 12), (16, 12), (17, 12), (18, 12), (14, 13), (15, 13), (16, 13), (17, 13)]
    for x, y in crown:
        im.putpixel((x, y), lg if (x + y) % 3 else dg)
    for y in range(14, 21):
        im.putpixel((15, y), tr)
        im.putpixel((16, y), tr)
    im.putpixel((17, 16), (246, 244, 236, 255))               # a tapping cut with latex
    im.putpixel((17, 17), (246, 244, 236, 255))
    for x in range(10, 22):                                   # the ground line
        im.putpixel((x, 21), (60, 110, 60, 255))
    for x in range(10, 22):                                   # a progress strip
        im.putpixel((x, 23), (90, 200, 220, 255) if x < 17 else (40, 70, 80, 255))
    return im


def main():
    blocks = {'heveaLog_side': bark(), 'heveaLog_top': log_top(), 'heveaTap_fresh': tap(True), 'heveaTap_dry': tap(False),
              'heveaLeaves': leaves(False), 'heveaLeaves_opaque': leaves(True), 'heveaSapling': sapling(),
              'latexCup_side': cup_side(), 'latexCup_empty': cup_top(False), 'latexCup_full': cup_top(True)}
    items = {'latex': latex_item(), 'heveaTap': tap_item(),
             'upgradeFarmRange': upgrade('upgradeEjector.png', (80, 190, 80), range_icon),
             'upgradeFarmFelling': upgrade('upgradeEjector.png', (60, 150, 70), felling_icon)}
    front = plantation_front()
    for n, im in blocks.items():
        im.save(os.path.join(BLOCKS, n + '.png'))
    front.save(os.path.join(BLOCKS, 'machinePlantationFront.png'))
    for n, im in items.items():
        im.save(os.path.join(ITEMS, n + '.png'))
    if PREVIEW:
        allim = [(n, im.resize((128, 128), Image.NEAREST)) for n, im in list(blocks.items()) + [('front', front)] + list(items.items())]
        cols = 8
        rows = (len(allim) + cols - 1) // cols
        sheet = Image.new('RGBA', (cols * 136 + 8, rows * 136 + 8), (40, 40, 40, 255))
        for i, (n, im) in enumerate(allim):
            sheet.alpha_composite(im, (8 + (i % cols) * 136, 8 + (i // cols) * 136))
        sheet.save(PREVIEW)


if __name__ == '__main__':
    main()
