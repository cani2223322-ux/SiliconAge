# -*- coding: utf-8 -*-
"""The Livestock Controller's front (2026-12-05, the user's variant C): a fenced pen with a sheep and a pig behind the fence,
shears in the corner - on the water pump's frame with a dark screen, as the Plantation Controller. Writes livestockFront.png."""
import os
from PIL import Image

BLOCKS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'siliconage',
                      'textures', 'blocks')

WOOL, WOOL2, SKIN, DARK = (236, 236, 228, 255), (200, 200, 192, 255), (214, 170, 140, 255), (60, 50, 44, 255)
GRASS, GRASS2 = (70, 150, 70, 255), (52, 118, 56, 255)
PIG, PIG2 = (240, 160, 170, 255), (206, 120, 134, 255)
WOOD, WOOD2 = (150, 110, 64, 255), (112, 80, 46, 255)


def rect(im, x0, y0, x1, y1, c):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            im.putpixel((x, y), c)


def screen():
    im = Image.open(os.path.join(BLOCKS, 'machineWaterPumpFront.png')).convert('RGBA')
    for y in range(7, 25):
        for x in range(7, 25):
            im.putpixel((x, y), (26, 34, 36, 255) if (x + y) % 2 else (30, 40, 42, 255))
    for x in range(7, 25):
        im.putpixel((x, 7), (54, 70, 72, 255))
    return im


def sheep(im, x, y):
    rect(im, x + 1, y, x + 7, y + 3, WOOL)
    for (dx, dy) in ((2, 0), (5, 1), (3, 2), (6, 3)):
        im.putpixel((x + dx, y + dy), WOOL2)
    rect(im, x + 7, y, x + 9, y + 2, SKIN)
    im.putpixel((x + 8, y + 1), DARK)
    for fx in (x + 2, x + 6):
        im.putpixel((fx, y + 4), SKIN)
        im.putpixel((fx, y + 5), SKIN)


def pig(im, x, y):
    rect(im, x + 1, y + 1, x + 7, y + 3, PIG)
    rect(im, x + 7, y, x + 9, y + 2, PIG)
    im.putpixel((x + 9, y + 2), PIG2)
    im.putpixel((x + 8, y), DARK)
    for fx in (x + 2, x + 6):
        im.putpixel((fx, y + 4), PIG2)


def shears(im, x, y, c=(200, 205, 210, 255), h=(170, 60, 50, 255)):
    for i in range(4):
        im.putpixel((x + i, y + i), c)
        im.putpixel((x + 3 - i, y + i), c)
    for dx in (-1, 0, 3, 4):
        im.putpixel((x + dx, y + 4), h)


def front():
    im = screen()
    sheep(im, 8, 11)
    pig(im, 14, 14)
    for x in (8, 13, 18, 23):
        for y in range(15, 22):
            im.putpixel((x, y), WOOD)
    for x in range(8, 24):
        im.putpixel((x, 17), WOOD2)
        im.putpixel((x, 20), WOOD2)
    for x in range(8, 24):
        im.putpixel((x, 22), GRASS if x % 3 else GRASS2)
    shears(im, 19, 8)
    return im


if __name__ == '__main__':
    front().save(os.path.join(BLOCKS, 'livestockFront.png'))
    print('livestockFront.png')
