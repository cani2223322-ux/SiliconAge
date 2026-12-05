# -*- coding: utf-8 -*-
"""The Autofarm's front (2026-12-05): a field seen from the side on the dark screen - farmland, rows of wheat, carrots and potatoes,
a water cell in the middle and a hoe in the corner - on the water pump's frame, as the Livestock Controller. Writes autofarmFront.png."""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_livestock_tex import BLOCKS, rect, screen  # noqa: E402

SOIL, SOIL2 = (96, 62, 36, 255), (74, 46, 26, 255)
WHEAT, WHEAT2 = (214, 190, 80, 255), (170, 140, 50, 255)
LEAF, LEAF2 = (84, 170, 64, 255), (56, 128, 48, 255)
CARROT = (236, 132, 40, 255)
POTATO = (200, 168, 96, 255)
WATER, WATER2 = (52, 96, 220, 255), (80, 130, 240, 255)
IRON, STICK = (200, 205, 210, 255), (120, 86, 48, 255)


def front():
    im = screen()
    rect(im, 8, 21, 23, 23, SOIL)                   # the farmland
    for x in range(8, 24):
        im.putpixel((x, 21), SOIL2 if x % 2 else SOIL)
    rect(im, 15, 21, 16, 21, WATER)                  # the water cell
    im.putpixel((15, 21), WATER2)
    for x in (9, 11, 13):                            # wheat
        rect(im, x, 15, x, 20, WHEAT2)
        rect(im, x, 13, x, 15, WHEAT)
    for x in (18, 20):                               # carrots: leaves, an orange top
        rect(im, x, 17, x, 20, LEAF)
        im.putpixel((x - 1, 18), LEAF2)
        im.putpixel((x, 20), CARROT)
    for x in (22,):                                  # potatoes
        rect(im, x, 18, x, 20, LEAF2)
        im.putpixel((x + 1, 19), LEAF)
        im.putpixel((x, 21), POTATO)
    for i in range(5):                               # the hoe, top right
        im.putpixel((22 - i, 9 + i), STICK)
    rect(im, 21, 8, 23, 8, IRON)
    im.putpixel((23, 9), IRON)
    return im


if __name__ == '__main__':
    front().save(os.path.join(BLOCKS, 'autofarmFront.png'))
    print('autofarmFront.png')
