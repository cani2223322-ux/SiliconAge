# -*- coding: utf-8 -*-
"""The mod's 16 ores, crystal style (2026-12-02, concept "Б" made with BroRouter): faceted crystals with a dark rim, a
highlight and a sparkle pixel, much easier to see than the old thin specks.

Writes into src/main/resources/assets/siliconage/textures/blocks:
  ore_<name>.png      - the block (its own stone kept: the old ore pixels are filled from the stone beside them);
  ore_<name>_glow.png - the same crystals without their rim on a transparent ground: drawn at full brightness over the
                        block (OreGlowRendererSC), so the ore shows in a dark cave without lighting it up.
Then run gen_substrate_tex.py: the Substrate's ores take the new crystals (every non-stone pixel of ore_<name>.png).

Usage: python tools/gen_ore_tex.py [project dir] [--preview file.png]
"""
import os
import sys

from PIL import Image

ARGS = sys.argv[1:]
PREVIEW = None
if '--preview' in ARGS:
    i = ARGS.index('--preview')
    PREVIEW = ARGS[i + 1]
    del ARGS[i:i + 2]
PROJECT = ARGS[0] if ARGS else os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
OUT = os.path.join(PROJECT, 'src', 'main', 'resources', 'assets', 'siliconage', 'textures', 'blocks')
S = 16

# stamps: O rim, D dark, M mid, L light, S sparkle, . nothing
STAMPS = {
    'cube4': ['OOOO',
              'OLMO',
              'OMDO',
              'OOOO'],
    'cube5': ['OOOOO',
              'OSLMO',
              'OLMDO',
              'OMDDO',
              'OOOOO'],
    'cube3': ['OOO',
              'OLO',
              'OOO'],
    'gem4': ['.OO.',
             'OLMO',
             'OMDO',
             '.OO.'],
    'gem5': ['.OOO.',
             'OSLMO',
             'OLMDO',
             'OMDDO',
             '.OOO.'],
    'grain3': ['.O.',
               'OLO',
               '.O.'],
    'shard': ['....OO',
              '...OSO',
              '..OLMO',
              '.OLMO.',
              'OMDO..',
              'OOO...'],
    'shardL': ['OO....',
               'OSO...',
               'OMLO..',
               '.OMLO.',
               '..ODMO',
               '...OOO'],
    'blade': ['.O.',
              'OSO',
              'OLO',
              'OMO',
              'OMO',
              'ODO',
              '.O.'],
    'bladeS': ['.O.',
               'OLO',
               'OMO',
               'ODO',
               '.O.'],
    'bladeH': ['.OOOOO.',
               'OSLMMDO',
               '.OOOOO.'],
    'mass': ['.OOO..',
             'OSLMO.',
             'OLMMDO',
             'OMMDDO',
             '.ODDO.',
             '..OO..'],
}

# (rim, dark, mid, light, sparkle)
PAL = {
    'argyrodite': ((40, 62, 74), (105, 140, 158), (160, 200, 214), (205, 238, 246), (255, 255, 255)),
    'baddeleyite': ((58, 52, 12), (135, 124, 30), (185, 174, 46), (228, 218, 92), (255, 252, 196)),
    'bauxite': ((82, 24, 8), (165, 56, 20), (214, 92, 36), (246, 142, 72), (255, 214, 166)),
    'cassiterite': ((32, 18, 10), (84, 50, 26), (128, 78, 42), (196, 134, 78), (255, 222, 156)),
    'chalcopyrite': ((66, 52, 12), (152, 116, 30), (208, 168, 50), (242, 214, 104), (118, 234, 206)),
    'galena': ((36, 44, 60), (96, 110, 132), (142, 158, 182), (192, 208, 228), (244, 250, 255)),
    'halite': ((118, 66, 78), (214, 156, 168), (240, 194, 202), (255, 226, 230), (255, 255, 255)),
    'ilmenite': ((12, 10, 18), (38, 32, 52), (70, 56, 100), (140, 102, 206), (212, 182, 255)),
    'magnesite': ((70, 66, 62), (198, 194, 186), (226, 222, 216), (244, 242, 238), (255, 255, 255)),
    'monazite': ((88, 28, 14), (172, 62, 26), (222, 104, 48), (250, 154, 84), (255, 224, 176)),
    'quartzite': ((84, 70, 48), (204, 188, 158), (232, 220, 196), (248, 240, 224), (255, 255, 255)),
    'sperrylite': ((48, 56, 70), (168, 176, 190), (210, 216, 226), (238, 242, 250), (255, 255, 255)),
    'sphalerite': ((78, 42, 8), (162, 96, 20), (212, 142, 40), (246, 192, 82), (255, 242, 174)),
    'spodumene': ((76, 52, 106), (162, 122, 204), (196, 162, 232), (226, 204, 252), (255, 246, 255)),
    'tantalite': ((18, 8, 34), (64, 36, 108), (98, 60, 162), (152, 108, 228), (220, 192, 255)),
    'wolframite': ((28, 10, 8), (80, 30, 24), (124, 50, 38), (192, 78, 60), (255, 150, 118)),
}

# where the crystals go: (stamp, x, y) - each ore its own habit
LAYOUT = {
    'argyrodite': [('mass', 1, 1), ('gem4', 10, 2), ('cube4', 8, 9), ('gem5', 2, 10), ('grain3', 13, 12)],
    'baddeleyite': [('gem4', 1, 2), ('gem5', 7, 1), ('grain3', 13, 4), ('gem4', 3, 9), ('gem5', 9, 9), ('grain3', 1, 13)],
    'bauxite': [('gem5', 1, 1), ('grain3', 7, 2), ('gem4', 11, 1), ('gem4', 6, 7), ('gem5', 10, 10), ('grain3', 2, 11),
                ('grain3', 4, 7)],
    'cassiterite': [('gem5', 2, 1), ('gem5', 10, 3), ('gem4', 5, 9), ('gem5', 10, 10), ('grain3', 1, 12)],
    'chalcopyrite': [('mass', 1, 2), ('mass', 9, 1), ('mass', 6, 9), ('grain3', 1, 11), ('grain3', 13, 9)],
    'galena': [('cube5', 1, 1), ('cube4', 8, 2), ('cube3', 13, 1), ('cube5', 9, 9), ('cube4', 2, 10), ('cube3', 6, 7)],
    'halite': [('cube5', 2, 2), ('cube5', 9, 1), ('cube4', 6, 8), ('cube5', 11, 10), ('cube3', 1, 12)],
    'ilmenite': [('shard', 1, 1), ('blade', 9, 1), ('shardL', 9, 8), ('bladeS', 3, 9), ('grain3', 13, 2)],
    'magnesite': [('mass', 2, 1), ('mass', 9, 6), ('gem4', 2, 10), ('grain3', 11, 1), ('grain3', 7, 13)],
    'monazite': [('gem5', 1, 2), ('gem4', 8, 1), ('grain3', 13, 2), ('gem5', 6, 8), ('gem4', 12, 10), ('grain3', 1, 12)],
    'quartzite': [('shard', 1, 1), ('shardL', 8, 1), ('shard', 7, 9), ('bladeS', 2, 9), ('grain3', 13, 12)],
    'sperrylite': [('cube4', 1, 1), ('cube3', 7, 2), ('cube5', 10, 1), ('cube4', 5, 7), ('cube3', 1, 12),
                   ('cube5', 10, 10)],
    'sphalerite': [('gem5', 1, 1), ('gem5', 9, 2), ('gem4', 4, 8), ('gem5', 10, 10), ('grain3', 1, 13)],
    'spodumene': [('blade', 1, 1), ('blade', 5, 4), ('bladeH', 8, 1), ('blade', 12, 6), ('bladeH', 2, 12)],
    'tantalite': [('shardL', 1, 1), ('shard', 9, 1), ('gem5', 5, 9), ('bladeS', 12, 9), ('grain3', 1, 11)],
    'wolframite': [('blade', 2, 1), ('bladeH', 7, 2), ('blade', 9, 6), ('bladeS', 4, 10), ('bladeH', 8, 13)],
}

SLOT = {'O': 0, 'D': 1, 'M': 2, 'L': 3, 'S': 4}


def is_stone(c):
    """The old textures' stone: r == g, b == r + 3 (as gen_substrate_tex.is_stone)."""
    r, g, b = c[:3]
    return r == g and b - r == 3 and 105 <= r <= 145


def stone_of(name):
    """The ore's own stone, its old specks filled from the nearest stone pixel."""
    im = Image.open(os.path.join(OUT, 'ore_' + name + '.png')).convert('RGBA').crop((0, 0, S, S))
    st = [[is_stone(im.getpixel((x, y))) for x in range(S)] for y in range(S)]
    out = im.copy()
    for y in range(S):
        for x in range(S):
            if st[y][x]:
                continue
            best = None
            for r in range(1, S):
                for dy in range(-r, r + 1):
                    for dx in range(-r, r + 1):
                        xx, yy = (x + dx) % S, (y + dy) % S
                        if st[yy][xx]:
                            best = im.getpixel((xx, yy))
                            break
                    if best:
                        break
                if best:
                    break
            out.putpixel((x, y), best)
    return out


def make(name):
    base = stone_of(name)
    glow = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    pal = PAL[name]
    for stamp, sx, sy in LAYOUT[name]:
        for j, row in enumerate(STAMPS[stamp]):
            for i, ch in enumerate(row):
                if ch == '.':
                    continue
                x, y = sx + i, sy + j
                if not (0 <= x < S and 0 <= y < S):
                    continue
                if ch == 'O' and glow.getpixel((x, y))[3]:
                    continue                      # a rim never covers another crystal's body
                c = pal[SLOT[ch]]
                base.putpixel((x, y), c + (255,))
                if ch != 'O':
                    glow.putpixel((x, y), c + (255,))
                else:
                    glow.putpixel((x, y), (0, 0, 0, 0))
    # the old is_stone test must still tell stone from ore: no crystal pixel may look like stone
    for y in range(S):
        for x in range(S):
            c = base.getpixel((x, y))
            if glow.getpixel((x, y))[3] and is_stone(c):
                base.putpixel((x, y), (c[0], c[1], c[2] + 1, 255))
    return base, glow


def main():
    out = {}
    for name in sorted(LAYOUT):
        base, glow = make(name)
        base.save(os.path.join(OUT, 'ore_' + name + '.png'))
        glow.save(os.path.join(OUT, 'ore_' + name + '_glow.png'))
        out[name] = (base, glow)
    if PREVIEW:
        k, cols = 10, 8
        names = sorted(out)
        rows = (len(names) + cols - 1) // cols
        sheet = Image.new('RGBA', (cols * (S * k + 8) + 8, rows * 2 * (S * k + 8) + 8), (24, 24, 24, 255))
        for i, name in enumerate(names):
            base, glow = out[name]
            x = 8 + (i % cols) * (S * k + 8)
            y = 8 + (i // cols) * 2 * (S * k + 8)
            sheet.paste(base.resize((S * k, S * k), Image.NEAREST), (x, y))
            dark = Image.eval(base.convert('RGB'), lambda v: v // 6).convert('RGBA')   # a dark cave: the block dim,
            dark.alpha_composite(glow)                                                    # the crystals at full light
            sheet.paste(dark.resize((S * k, S * k), Image.NEAREST), (x, y + S * k + 8))
        sheet.save(PREVIEW)


if __name__ == '__main__':
    main()
