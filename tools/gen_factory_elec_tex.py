# -*- coding: utf-8 -*-
"""The Electronics Plant (2026-12-04): gen_factory_tex.py's parts as clean-room panels - white plates with a cyan seam, a window with
the machines' silhouettes behind it, a radiator (fins on copper pipes), the controller with a wafer on its screen. Then the Improved
Electronics Plant's - the same parts on dark plates with gold tracks of a circuit board, and the Chemical Plant's (factoryChem_) - sea-green
plates with a yellow pipe, no radiator, flasks on the controller's screen.

Writes textures/blocks factoryElec_ (and factoryElecAdv_) casing, _vent (the window), _radiator, _socket, _controller_off/on/warn, _itemHatch_auto/in/out,
_fluidHatch_auto/in/out (32 x 32).

Usage: python tools/gen_factory_elec_tex.py [project dir]
"""
import math
import os

import gen_factory_tex as g

g.BASE, g.LIGHT, g.DARK, g.EDGE = (204, 213, 222), (246, 250, 253), (140, 154, 168), (78, 90, 104)
g.RIVET, g.RIVET_SH = (236, 242, 247), (120, 134, 148)
CYAN, CYAN_DARK = (52, 186, 222), (24, 118, 150)


def casing():
    im = g.plate(1)
    g.rect(im, 3, 15, 28, 15, CYAN)
    g.rect(im, 3, 16, 28, 16, CYAN_DARK)
    return im


def board():
    im = g.plate(1)
    gold, dark = (236, 184, 76), (150, 106, 34)
    g.rect(im, 3, 15, 28, 15, gold)
    g.rect(im, 3, 16, 28, 16, dark)
    for x, pad, y0, y1 in ((9, 9, 9, 14), (22, 22, 17, 22)):    # a track and its pad
        g.rect(im, x, y0, x, y1, gold)
        g.rect(im, x - 1, pad - 1, x + 1, pad + 1, gold)
        g.put(im, x, pad, dark)
    return im


def pipe():
    im = g.plate(1)
    light, mid, dark = (250, 214, 92), (222, 172, 48), (140, 100, 24)
    g.rect(im, 3, 14, 28, 14, light)
    g.rect(im, 3, 15, 28, 16, mid)
    g.rect(im, 3, 17, 28, 17, dark)
    for x in (8, 22):                                       # its flanges
        g.rect(im, x, 12, x + 1, 19, mid)
        g.rect(im, x + 2, 12, x + 2, 19, dark)
    return im


def window():
    im = g.plate(2)
    g.frame_window(im, 6, 6, 25, 25)
    for y in range(6, 26):
        for x in range(6, 26):
            g.put(im, x, y, g.shade((34, 74, 96), 1 + (y - 6) * 0.02))
    g.rect(im, 6, 20, 25, 25, (26, 50, 66))                 # the machines and their lamps
    g.rect(im, 8, 15, 14, 25, (58, 92, 112))
    g.rect(im, 17, 17, 23, 25, (50, 82, 102))
    g.rect(im, 10, 17, 12, 18, (96, 236, 255))
    g.rect(im, 19, 19, 20, 20, (110, 240, 130))
    for i in range(9):                                      # the glass shines
        for k in range(3):
            g.put(im, 16 - i + k, 7 + i, (126, 190, 212))
    for i in range(5):
        g.put(im, 23 - i, 8 + i, (104, 166, 190))
    return im


def radiator():
    im = g.plate(3)
    g.frame_window(im, 5, 5, 26, 26)
    g.rect(im, 5, 5, 26, 26, (36, 42, 50))
    for x in range(6, 26, 4):
        g.rect(im, x, 6, x, 25, (236, 242, 246))
        g.rect(im, x + 1, 6, x + 1, 25, (158, 170, 182))
    for y in (10, 20):
        g.rect(im, 5, y, 26, y, (240, 156, 88))
        g.rect(im, 5, y + 1, 26, y + 1, (170, 92, 46))
    return im


def controller(state):
    im = g.plate(4)
    g.frame_window(im, 6, 5, 25, 22)
    bg, ring, line, core = {'off': ((14, 18, 24), (64, 74, 84), (40, 48, 56), (80, 90, 100)),
                            'on': ((8, 26, 36), (96, 236, 255), (58, 158, 186), (190, 250, 255)),
                            'warn': ((40, 28, 8), (255, 196, 70), (180, 124, 40), (255, 236, 170))}[state]
    g.rect(im, 6, 5, 25, 22, bg)
    for y in range(g.S):
        for x in range(g.S):
            d = math.hypot(x - 15.5, y - 13.5)
            if d < 7.4:
                g.put(im, x, y, ring if d > 6.4 else g.shade(ring, 0.3))
            if d < 6.4 and ((x - 13) % 5 == 0 or (y - 11) % 5 == 0):
                g.put(im, x, y, line)
    g.rect(im, 14, 12, 17, 15, core)
    for i, c in enumerate(((90, 240, 120), (255, 190, 60), (230, 60, 60))):
        lit = state == 'on' and i == 0 or state == 'warn' and i == 1
        g.rect(im, 10 + i * 5, 26, 11 + i * 5, 26, c if lit else g.shade(c, 0.45))
    return im


def flasks(state):
    im = g.plate(4)
    g.frame_window(im, 6, 5, 25, 22)
    g.rect(im, 6, 5, 25, 22, {'off': (14, 18, 24), 'on': (8, 26, 30), 'warn': (40, 28, 8)}[state])
    for i, c in enumerate(((190, 140, 245), (214, 92, 36), (166, 226, 178), (190, 220, 60))):
        x = 8 + i * 4
        g.rect(im, x, 7, x + 2, 20, (34, 60, 64) if state != 'off' else (30, 36, 42))
        if state != 'off':
            g.rect(im, x, 10 + (i * 5) % 7, x + 2, 20, c if state == 'on' else (255, 196, 70))
    for i, c in enumerate(((90, 240, 120), (255, 190, 60), (230, 60, 60))):
        lit = state == 'on' and i == 0 or state == 'warn' and i == 1
        g.rect(im, 10 + i * 5, 26, 11 + i * 5, 26, c if lit else g.shade(c, 0.45))
    return im


def write(key, plate, screen=controller, sinks=True):
    out = {'casing': plate, 'vent': window(), 'socket': g.socket()}
    if sinks:
        out['radiator'] = radiator()
    for st in ('off', 'on', 'warn'):
        out['controller_' + st] = screen(st)
    for m in ('auto', 'in', 'out'):
        out['itemHatch_' + m] = g.item_hatch(m)
        out['fluidHatch_' + m] = g.fluid_hatch(m)
    for name, im in out.items():
        im.save(os.path.join(g.BLOCKS, key + '_' + name + '.png'))
    print('written', key, len(out))


def main():
    write('factoryElec', casing())
    g.BASE, g.LIGHT, g.DARK, g.EDGE = (58, 74, 92), (104, 124, 146), (34, 44, 58), (20, 26, 36)
    g.RIVET, g.RIVET_SH = (232, 186, 84), (120, 88, 30)
    write('factoryElecAdv', board())
    g.BASE, g.LIGHT, g.DARK, g.EDGE = (66, 112, 104), (112, 164, 152), (40, 72, 68), (22, 42, 40)
    g.RIVET, g.RIVET_SH = (206, 226, 214), (30, 54, 50)
    write('factoryChem', pipe(), flasks, False)


if __name__ == '__main__':
    main()
