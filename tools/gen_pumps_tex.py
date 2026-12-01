"""Textures for the water intake and the Electric Water Pump (LV), 2026-12-01.

machineWaterPumpFront: the LV machine frame (taken from machineFluidCellFillerFront) with a new
20x20 window - a pump housing with its impeller, water coming in from the left and out at the top.
waterIntakeSide / Top / Bottom: a steel box with intake slots showing water behind them, a grate on
top and below. Run from the repo root: py -3 tools/gen_pumps_tex.py
"""
import math
import os

from PIL import Image

BLOCKS = os.path.join("src", "main", "resources", "assets", "siliconage", "textures", "blocks")

WATER = [(0x2a, 0x5f, 0xb0), (0x35, 0x74, 0xc8), (0x48, 0x8c, 0xdc), (0x6a, 0xaa, 0xee)]
STEEL = [(0x2c, 0x31, 0x38), (0x3a, 0x41, 0x4a), (0x4c, 0x55, 0x60), (0x63, 0x6d, 0x79), (0x82, 0x8c, 0x98), (0xa8, 0xb1, 0xbc), (0xd0, 0xd6, 0xde)]


def px(im, x, y, c):
    if 0 <= x < im.width and 0 <= y < im.height:
        im.putpixel((x, y), c + (255,) if len(c) == 3 else c)


def rect(im, x, y, w, h, c):
    for j in range(h):
        for i in range(w):
            px(im, x + i, y + j, c)


def pump_front():
    im = Image.open(os.path.join(BLOCKS, "machineFluidCellFillerFront.png")).convert("RGBA")
    ox, oy = 6, 6
    # the window: dark steel
    for y in range(20):
        for x in range(20):
            c = STEEL[1] if (x + y) % 7 else STEEL[0]
            px(im, ox + x, oy + y, c)
    # inlet pipe from the left (rows 11-14), outlet up (cols 14-17)
    for x in range(0, 8):
        rect(im, ox + x, oy + 10, 1, 1, STEEL[4])
        rect(im, ox + x, oy + 15, 1, 1, STEEL[2])
        for y in range(11, 15):
            px(im, ox + x, oy + y, WATER[1] if (x + y) % 3 else WATER[2])
    for y in range(0, 6):
        px(im, ox + 13, oy + y, STEEL[4])
        px(im, ox + 18, oy + y, STEEL[2])
        for x in range(14, 18):
            px(im, ox + x, oy + y, WATER[2] if (x + y) % 3 else WATER[3])
    # the housing: a ring, radius 6.5, centre (12.5, 12.5) of the window
    cx, cy = 12.0, 12.0
    for y in range(20):
        for x in range(20):
            d = math.hypot(x - cx, y - cy)
            if d <= 7.2:
                if d > 6.0:
                    shade = STEEL[5] if (x - cx) + (y - cy) < 0 else STEEL[3]
                    px(im, ox + x, oy + y, shade)
                elif d > 5.2:
                    px(im, ox + x, oy + y, STEEL[2])
                else:
                    px(im, ox + x, oy + y, WATER[0] if (x + 2 * y) % 5 else WATER[1])
    # the impeller: four curved blades and a bolt
    for k in range(4):
        a0 = k * math.pi / 2 + 0.3
        for t in range(0, 6):
            r = 1.2 + t * 0.75
            a = a0 + t * 0.18
            x, y = int(round(cx + r * math.cos(a))), int(round(cy + r * math.sin(a)))
            px(im, ox + x, oy + y, STEEL[6] if t < 3 else STEEL[5])
    rect(im, ox + 11, oy + 11, 2, 2, STEEL[4])
    px(im, ox + 11, oy + 11, STEEL[6])
    # two droplets in the outlet stream
    px(im, ox + 15, oy + 1, (0xd8, 0xee, 0xff))
    px(im, ox + 16, oy + 4, (0xd8, 0xee, 0xff))
    im.save(os.path.join(BLOCKS, "machineWaterPumpFront.png"))


def plate(im):
    for y in range(32):
        for x in range(32):
            c = STEEL[3] if (x * 7 + y * 3) % 11 else STEEL[2]
            px(im, x, y, c)
    for i in range(32):
        px(im, i, 0, STEEL[5]); px(im, 0, i, STEEL[5])
        px(im, i, 31, STEEL[1]); px(im, 31, i, STEEL[1])
        px(im, i, 1, STEEL[4]); px(im, 1, i, STEEL[4])
        px(im, i, 30, STEEL[2]); px(im, 30, i, STEEL[2])


def rivets(im):
    for (x, y) in [(3, 3), (27, 3), (3, 27), (27, 27)]:
        rect(im, x, y, 2, 2, STEEL[1])
        px(im, x, y, STEEL[6])


def intake_side():
    im = Image.new("RGBA", (32, 32))
    plate(im)
    rivets(im)
    # three intake slots with water behind them
    for k, y0 in enumerate((7, 14, 21)):
        rect(im, 6, y0, 20, 4, STEEL[0])
        for x in range(7, 25):
            for y in range(y0 + 1, y0 + 3):
                px(im, x, y, WATER[(x + y + k) % 3])
        rect(im, 6, y0 + 4, 20, 1, STEEL[4])
    # the blue band at the foot: the water line
    for x in range(2, 30):
        px(im, x, 28, WATER[1])
        px(im, x, 29, WATER[0])
    im.save(os.path.join(BLOCKS, "waterIntakeSide.png"))


def grate(name, outlet):
    im = Image.new("RGBA", (32, 32))
    plate(im)
    rect(im, 4, 4, 24, 24, STEEL[0])
    for y in range(5, 27):
        for x in range(5, 27):
            px(im, x, y, WATER[(x * 3 + y) % 4 // 2])
    for x in range(5, 27, 4):
        rect(im, x, 4, 2, 24, STEEL[3])
        rect(im, x, 4, 1, 24, STEEL[4])
    if outlet:                                   # the outlet flange in the middle of the top
        for y in range(11, 21):
            for x in range(11, 21):
                d = math.hypot(x - 15.5, y - 15.5)
                if d <= 5:
                    px(im, x, y, STEEL[5] if d > 3.6 else STEEL[1] if d > 2.6 else WATER[2])
    rivets(im)
    im.save(os.path.join(BLOCKS, name))


if __name__ == "__main__":
    pump_front()
    intake_side()
    grate("waterIntakeTop.png", True)
    grate("waterIntakeBottom.png", False)
    print("ok")
