"""Sprites of Fx 2.0 that vanilla has no texture for (block atlas, 16x16, tileable).

    python tools/art/fx/gen_fx_textures.py

fx_foam   white water foam with bubble holes (alpha), the band on water sheets (32x32)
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
    """32x32 (two blocks per repeat on the sheets): soft-edged foam patches, small round bubbles with bright rims."""
    n = 32
    big, mid, small = lattice(11, 4), lattice(12, 8), lattice(14, 16)
    rng = random.Random(13)
    im = Image.new('RGBA', (n, n))
    alpha = [[0.0] * n for _ in range(n)]
    for y in range(n):
        for x in range(n):
            v = (0.5 * value_noise(x, y, big, 4, 8) + 0.32 * value_noise(x, y, mid, 8, 4)
                 + 0.18 * value_noise(x, y, small, 16, 2) + (rng.random() - 0.5) * 0.1)
            alpha[y][x] = max(0.0, min(1.0, (v - 0.36) / 0.22))
    bubbles = []
    for _ in range(26):
        bubbles.append((rng.random() * n, rng.random() * n, 0.7 + rng.random() * 1.6))
    for y in range(n):
        for x in range(n):
            a = alpha[y][x]
            rim = 0.0
            for cx, cy, r in bubbles:
                dx = min(abs(x + 0.5 - cx), n - abs(x + 0.5 - cx))
                dy = min(abs(y + 0.5 - cy), n - abs(y + 0.5 - cy))
                d = math.hypot(dx, dy)
                if d < r:
                    a *= 0.15
                elif d < r + 1.0:
                    rim = max(rim, 1 - (d - r))
            a = max(a, rim * 0.95)
            if rng.random() < 0.04:
                a = max(a, 0.7)
            lum = int(228 + 27 * min(1.0, a + rim * 0.3))
            im.putpixel((x, y), (lum - 8, lum - 3, min(255, lum + 6), int(255 * a)))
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
