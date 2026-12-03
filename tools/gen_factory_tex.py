# -*- coding: utf-8 -*-
"""The Ore Processing Plant (2026-12-03, concepts made with BroRouter): grey iron plates in the machines' style (bevel, rivets,
a seam), a vent grille, the controller's screen (dark - not built, green - working, amber - attention) with ore -> ingot on it,
the item hatch (a dark opening: white frame - auto, blue arrow in - input, orange arrow out - output) and the fluid hatch (a round
port with the same three colours), the power socket (a round dark recess, two copper contacts).

Writes textures/blocks factory_casing, factory_vent, factory_controller_off/on/warn, factory_itemHatch_auto/in/out,
factory_fluidHatch_auto/in/out, factory_socket (32 x 32, as the machines).

Usage: python tools/gen_factory_tex.py [project dir] [--preview file.png]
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
BLOCKS = os.path.join(PROJECT, 'src', 'main', 'resources', 'assets', 'siliconage', 'textures', 'blocks')

S = 32
BASE = (138, 142, 148)
LIGHT = (196, 200, 206)
DARK = (70, 73, 78)
EDGE = (44, 46, 50)
RIVET = (214, 218, 224)
RIVET_SH = (56, 58, 62)
MODE_COL = {'auto': (236, 240, 246), 'in': (70, 150, 255), 'out': (255, 150, 40)}


def clamp(v):
    return max(0, min(255, int(round(v))))


def shade(c, k):
    return tuple(clamp(v * k) for v in c[:3]) + (255,)


def put(im, x, y, c):
    if 0 <= x < S and 0 <= y < S:
        im.putpixel((x, y), tuple(c[:3]) + (255,))


def rect(im, x0, y0, x1, y1, c):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            put(im, x, y, c)


def plate(seed):
    """The iron plate: speckled grey, a bevel (light top-left, dark bottom-right), an outline, four rivets."""
    rnd = random.Random(seed)
    im = Image.new('RGBA', (S, S))
    for y in range(S):
        for x in range(S):
            k = 1.0 + rnd.uniform(-0.05, 0.05) + (0.03 if (x * 7 + y * 3) % 11 == 0 else 0)
            im.putpixel((x, y), shade(BASE, k))
    rect(im, 0, 0, S - 1, 0, EDGE)
    rect(im, 0, S - 1, S - 1, S - 1, EDGE)
    rect(im, 0, 0, 0, S - 1, EDGE)
    rect(im, S - 1, 0, S - 1, S - 1, EDGE)
    rect(im, 1, 1, S - 2, 2, LIGHT)
    rect(im, 1, 1, 2, S - 2, shade(LIGHT, 0.95))
    rect(im, 1, S - 3, S - 2, S - 2, DARK)
    rect(im, S - 3, 1, S - 2, S - 2, shade(DARK, 1.08))
    for (x, y) in ((5, 5), (S - 7, 5), (5, S - 7), (S - 7, S - 7)):
        rivet(im, x, y)
    return im


def rivet(im, x, y):
    put(im, x, y, RIVET)
    put(im, x + 1, y, shade(RIVET, 0.85))
    put(im, x, y + 1, shade(RIVET, 0.8))
    put(im, x + 1, y + 1, RIVET_SH)


def casing():
    im = plate(1)
    # a horizontal seam in the middle with a light lip under it
    rect(im, 3, 15, S - 4, 15, DARK)
    rect(im, 3, 16, S - 4, 16, shade(LIGHT, 0.9))
    for x in (9, 22):
        rivet(im, x, 11)
        rivet(im, x, 19)
    return im


def vent():
    im = plate(2)
    rect(im, 7, 7, S - 8, S - 8, shade(DARK, 0.9))
    for y in range(9, S - 9, 3):
        rect(im, 8, y, S - 9, y, (28, 30, 34))
        rect(im, 8, y + 1, S - 9, y + 1, shade(LIGHT, 0.85))
    return im


def frame_window(im, x0, y0, x1, y1):
    rect(im, x0 - 1, y0 - 1, x1 + 1, y0 - 1, DARK)
    rect(im, x0 - 1, y0 - 1, x0 - 1, y1 + 1, DARK)
    rect(im, x0 - 1, y1 + 1, x1 + 1, y1 + 1, LIGHT)
    rect(im, x1 + 1, y0 - 1, x1 + 1, y1 + 1, LIGHT)


def controller(state):
    im = plate(3)
    x0, y0, x1, y1 = 6, 6, S - 7, S - 9
    frame_window(im, x0, y0, x1, y1)
    bg = {'off': (14, 18, 24), 'on': (10, 34, 22), 'warn': (40, 30, 8)}[state]
    fg = {'off': (54, 62, 72), 'on': (90, 240, 120), 'warn': (255, 190, 60)}[state]
    rect(im, x0, y0, x1, y1, bg)
    for y in range(y0, y1 + 1, 2):
        for x in range(x0, x1 + 1):
            c = im.getpixel((x, y))
            im.putpixel((x, y), shade(c, 0.85))
    # ore (a lumpy block with specks) -> an arrow -> an ingot
    ore = [(8, 10), (9, 9), (10, 9), (11, 10), (11, 11), (10, 12), (9, 12), (8, 11), (9, 10), (10, 10), (9, 11), (10, 11)]
    for (x, y) in ore:
        put(im, x, y + 2, shade(fg, 0.7))
    put(im, 9, 12, fg)
    put(im, 10, 13, fg)
    for x in range(13, 18):
        put(im, x, 13, fg)
    put(im, 16, 12, fg)
    put(im, 16, 14, fg)
    rect(im, 19, 13, 23, 14, fg)
    rect(im, 20, 12, 22, 12, shade(fg, 1.15))
    # a progress bar under it
    rect(im, 8, 18, 23, 19, shade(bg, 1.6))
    if state != 'off':
        rect(im, 8, 18, 18 if state == 'on' else 12, 19, fg)
    # three lamps under the screen
    for i, c in enumerate(((90, 240, 120), (255, 190, 60), (230, 60, 60))):
        lit = state == 'on' and i == 0 or state == 'warn' and i == 1
        put(im, 10 + i * 5, S - 6, c if lit else shade(c, 0.35))
        put(im, 11 + i * 5, S - 6, c if lit else shade(c, 0.35))
    return im


def item_hatch(mode):
    im = plate(4)
    col = MODE_COL[mode]
    x0, y0, x1, y1 = 7, 7, S - 8, S - 8
    frame_window(im, x0, y0, x1, y1)
    rect(im, x0, y0, x1, y1, (22, 24, 28))
    # a coloured frame inside the opening
    rect(im, x0 + 1, y0 + 1, x1 - 1, y0 + 1, col)
    rect(im, x0 + 1, y1 - 1, x1 - 1, y1 - 1, col)
    rect(im, x0 + 1, y0 + 1, x0 + 1, y1 - 1, col)
    rect(im, x1 - 1, y0 + 1, x1 - 1, y1 - 1, col)
    cx, cy = S // 2, S // 2
    if mode == 'auto':
        # a small box: both ways
        rect(im, cx - 3, cy - 3, cx + 2, cy + 2, shade(col, 0.55))
        rect(im, cx - 2, cy - 2, cx + 1, cy + 1, shade(col, 0.85))
    else:
        inward = mode == 'in'
        # an arrow: in - pointing down into the plant, out - up out of it
        for i in range(5):
            y = cy - 3 + i if inward else cy + 2 - i
            rect(im, cx - 4 + i, y, cx + 3 - i, y, col)
        rect(im, cx - 1, cy - 7 if inward else cy + 3, cx, cy - 4 if inward else cy + 6, col)
    return im


def fluid_hatch(mode):
    im = plate(5)
    col = MODE_COL[mode]
    c0 = (S - 1) / 2.0
    for y in range(S):
        for x in range(S):
            d = ((x - c0) ** 2 + (y - c0) ** 2) ** 0.5
            if d <= 10.5:
                put(im, x, y, shade(DARK, 0.95) if d > 9.5 else shade(BASE, 0.8) if d > 7.5 else (20, 30, 44))
            if 7.5 < d <= 8.6:
                put(im, x, y, col)
    # the water inside: a blue wave
    for x in range(10, 22):
        y = 17 + (1 if (x // 2) % 2 else 0)
        put(im, x, y, (60, 120, 220))
        for yy in range(y + 1, 22):
            if ((x - c0) ** 2 + (yy - c0) ** 2) ** 0.5 < 7.4:
                put(im, x, yy, (40, 90, 190))
    if mode != 'auto':
        inward = mode == 'in'
        for i in range(3):
            y = 11 + i if inward else 13 - i
            rect(im, 15 - 2 + i, y, 16 + 2 - i, y, col)
    return im


def socket():
    im = plate(6)
    c0 = (S - 1) / 2.0
    for y in range(S):
        for x in range(S):
            d = ((x - c0) ** 2 + (y - c0) ** 2) ** 0.5
            if d <= 11:
                lit = (x - c0) + (y - c0) < 0
                put(im, x, y, EDGE if d > 10 else shade(LIGHT, 1.08 if lit else 0.85) if d > 7.8 else DARK if lit and d > 6.8 else (30, 32, 37))
    for x in (11, 18):                                      # the contacts' holes with copper inside
        rect(im, x, 14, x + 2, 17, (8, 9, 11))
        rect(im, x + 1, 15, x + 1, 16, (226, 138, 66))
    for y in (9, 21):                                       # the earth clips
        rect(im, 15, y, 16, y + 1, (226, 170, 80))
    return im


def main():
    out = {
        'factory_casing': casing(),
        'factory_vent': vent(),
        'factory_socket': socket(),
    }
    for st in ('off', 'on', 'warn'):
        out['factory_controller_' + st] = controller(st)
    for m in ('auto', 'in', 'out'):
        out['factory_itemHatch_' + m] = item_hatch(m)
        out['factory_fluidHatch_' + m] = fluid_hatch(m)
    for name, im in out.items():
        im.save(os.path.join(BLOCKS, name + '.png'))
    if PREVIEW:
        names = list(out)
        sheet = Image.new('RGBA', (len(names) * 6 * S // 2 + 10, 3 * S + 10), (40, 40, 40, 255))
        for i, n in enumerate(names):
            sheet.paste(out[n].resize((3 * S, 3 * S), Image.NEAREST), (i * (3 * S + 4), 5))
        sheet.save(PREVIEW)
    print('written', len(out))


if __name__ == '__main__':
    main()
