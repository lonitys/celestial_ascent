"""Sprites of Fx 2.0 that vanilla has no texture for (block atlas, 16x16, tileable).

    python tools/art/fx/gen_fx_textures.py

fx_foam   white water foam with bubble holes (alpha), the band on water sheets
fx_white  plain white, for glow ribbons and bands (lightning, hot lava crust)
fx_light  soft bright shimmer, the body of the light material (drawn additive, tinted gold)
fx_spark  a four-point glint, ice sparkles
Deterministic: the same files every run.
"""
import math
import os
import random

from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), '..', '..', '..', 'src', 'main', 'resources', 'assets', 'celestialascent',
                   'textures', 'block')
N = 16


def lattice(rng_seed, cells):
    rng = random.Random(rng_seed)
    return [[rng.random() for _ in range(cells)] for _ in range(cells)]


def value_noise(x, y, grid, cells, period):
    """Tileable smooth value noise in [0, 1]: x, y in pixels, one cell every period pixels."""
    gx, gy = x / period, y / period
    x0, y0 = int(math.floor(gx)), int(math.floor(gy))
    fx, fy = gx - x0, gy - y0
    wx, wy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)

    def g(i, j):
        return grid[j % cells][i % cells]
    a = g(x0, y0) + (g(x0 + 1, y0) - g(x0, y0)) * wx
    b = g(x0, y0 + 1) + (g(x0 + 1, y0 + 1) - g(x0, y0 + 1)) * wx
    return a + (b - a) * wy


def foam():
    big, small = lattice(11, 4), lattice(12, 8)
    rng = random.Random(13)
    im = Image.new('RGBA', (N, N))
    for y in range(N):
        for x in range(N):
            n = 0.65 * value_noise(x, y, big, 4, 4) + 0.35 * value_noise(x, y, small, 8, 2) + (rng.random() - 0.5) * 0.18
            if n > 0.52:
                a, lum = 255, 252
            elif n > 0.44:
                a, lum = 205, 238
            elif n > 0.36:
                a, lum = 120, 226
            else:
                a, lum = 0, 220
            im.putpixel((x, y), (lum - 6, lum - 2, 255 if lum > 240 else lum + 8, a))
    # bubbles: little round holes with a bright rim
    for cx, cy, r in [(3, 4, 1.6), (11, 3, 1.2), (7, 10, 1.9), (13, 12, 1.3), (1, 13, 1.1), (9, 6, 0.9)]:
        for y in range(N):
            for x in range(N):
                dx = min(abs(x - cx), N - abs(x - cx))
                dy = min(abs(y - cy), N - abs(y - cy))
                d = math.hypot(dx, dy)
                if d < r:
                    im.putpixel((x, y), (230, 240, 250, 0))
                elif d < r + 0.9:
                    im.putpixel((x, y), (255, 255, 255, 255))
    return im


def white():
    return Image.new('RGBA', (N, N), (255, 255, 255, 255))


def light():
    grid = lattice(21, 4)
    fine = lattice(22, 8)
    im = Image.new('RGBA', (N, N))
    for y in range(N):
        for x in range(N):
            n = 0.7 * value_noise(x, y, grid, 4, 4) + 0.3 * value_noise(x, y, fine, 8, 2)
            lum = int(150 + 105 * n)
            im.putpixel((x, y), (lum, lum, lum, 255))
    return im


def spark():
    im = Image.new('RGBA', (N, N), (255, 255, 255, 0))
    c = (N - 1) / 2
    for y in range(N):
        for x in range(N):
            dx, dy = abs(x - c), abs(y - c)
            d = math.hypot(dx, dy)
            core = max(0.0, 1 - d / 2.6)
            ray = max(0.0, 1 - min(dx, dy) / 0.9) * max(0.0, 1 - max(dx, dy) / 7.5)
            diag = max(0.0, 1 - abs(dx - dy) / 0.9) * max(0.0, 1 - d / 5.0) * 0.5
            a = min(1.0, core + ray + diag)
            im.putpixel((x, y), (255, 255, 255, int(255 * a)))
    return im


def main():
    os.makedirs(OUT, exist_ok=True)
    for name, make in [('fx_foam', foam), ('fx_white', white), ('fx_light', light), ('fx_spark', spark)]:
        path = os.path.join(OUT, name + '.png')
        make().save(path)
        print('wrote', os.path.normpath(path))


if __name__ == '__main__':
    main()
