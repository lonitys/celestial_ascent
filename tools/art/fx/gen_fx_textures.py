"""Sprites of Fx 2.0 that vanilla has no texture for (block atlas, tileable where they tile).

    python tools/art/fx/gen_fx_textures.py

fx_foam        sea-foam lace: soft white bubbles and their network, round holes, alpha falling off; even at a large
               scale (the sheets lay their own patches over it, so no repeat shows) (64x64, tiles)
fx_foam_puff   a lump of white water: soft bubbly blob fading out at its edge (64x64, white water and spray billows)
fx_spray       a few soft droplets (32x32)
fx_lava_crust  cooled crust plates (basalt dark, a dull red near their edges), cracks between them clear (64x64, tiles)
fx_lava_cracks the glow in those cracks: bright in the crack, falling off onto the plates (64x64, tiles, drawn additive)
fx_ember       a soft round spark (16x16)
fx_white       plain white, for glow ribbons and bands (lightning, hot lava crust)
fx_light       soft bright shimmer, the body of the light material (drawn additive, tinted gold)
fx_spark       a four-point glint, ice sparkles
Deterministic: the same files every run. Soft edges throughout (no hard pixel blocks): the sprites are mipmapped in the
block atlas and drawn over several blocks, so they still sit with the 16x textures around them.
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


def fbm(x, y, n, seed, octaves=(4, 8, 16), weights=(0.5, 0.3, 0.2)):
    """Tileable fractal noise over an n-pixel square, cells per octave as given."""
    v = 0.0
    for i, (cells, wgt) in enumerate(zip(octaves, weights)):
        v += wgt * value_noise(x, y, lattice(seed * 31 + i, cells), cells, n / cells)
    return v


def smooth(e0, e1, x):
    if e1 == e0:
        return 0.0 if x < e0 else 1.0
    t = max(0.0, min(1.0, (x - e0) / (e1 - e0)))
    return t * t * (3 - 2 * t)


def wrap_d(a, b, n):
    d = abs(a - b) % n
    return min(d, n - d)


def voronoi(n, points, x, y):
    """Distances to the nearest and second nearest point on an n-pixel torus, and the nearest's index."""
    f1 = f2 = 1e9
    idx = -1
    for i, (px, py) in enumerate(points):
        d = math.hypot(wrap_d(x, px, n), wrap_d(y, py, n))
        if d < f1:
            f2, f1, idx = f1, d, i
        elif d < f2:
            f2 = d
    return f1, f2, idx


def save_cache(fn):
    cache = {}

    def inner(*a):
        if a not in cache:
            cache[a] = fn(*a)
        return cache[a]
    return inner


def foam():
    """Sea foam as an even lace: soft bubble walls round cells of two sizes, a thin film inside them, small round holes.

    Even at every scale above a few pixels (the sheets lay their own patches over it), so its repeat does not show.
    """
    n = 64
    rng = random.Random(13)
    big = [(rng.random() * n, rng.random() * n) for _ in range(34)]
    small = [(rng.random() * n, rng.random() * n) for _ in range(110)]
    holes = [(rng.random() * n, rng.random() * n, 0.6 + rng.random() ** 2 * 1.6) for _ in range(70)]
    im = Image.new('RGBA', (n, n))
    for y in range(n):
        for x in range(n):
            px, py = x + 0.5, y + 0.5
            wx = (fbm(px, py, n, 16, (8, 16), (0.6, 0.4)) - 0.5) * 6
            wy = (fbm(px + 17, py + 5, n, 17, (8, 16), (0.6, 0.4)) - 0.5) * 6
            f1, f2, _ = voronoi(n, big, px + wx, py + wy)
            g1, g2, _ = voronoi(n, small, px - wy * 0.5, py + wx * 0.5)
            wall = max(1 - smooth(0.25, 1.6, f2 - f1), 0.75 * (1 - smooth(0.2, 1.1, g2 - g1)))
            film = 0.32 + 0.2 * fbm(px, py, n, 18, (16, 32), (0.6, 0.4))
            a = max(wall * 0.95, film)
            for cx, cy, r in holes:
                d = math.hypot(wrap_d(px, cx, n), wrap_d(py, cy, n))
                if d < r + 0.8:
                    a *= 1 - 0.8 * (1 - smooth(r - 0.7, r + 0.5, d))
            a = max(0.0, min(1.0, a))
            lum = 0.92 + 0.08 * a
            im.putpixel((x, y), (int(255 * lum * 0.98), int(255 * lum * 0.995), int(255 * lum), int(255 * a)))
    return im


def foam_puff():
    """A clump of white water: overlapping round lumps (cauliflower), dense, its edge soft but short, lit from above."""
    n = 64
    rng = random.Random(41)
    lumps = [(32, 34, 17)]
    for _ in range(9):
        ang = rng.random() * 2 * math.pi
        dist = 7 + rng.random() * 9
        lumps.append((32 + math.cos(ang) * dist, 34 + math.sin(ang) * dist * 0.8, 7 + rng.random() * 6))
    im = Image.new('RGBA', (n, n))
    for y in range(n):
        for x in range(n):
            a = 0.0
            lit = 0.0
            for cx, cy, r in lumps:
                d = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
                cov = 1 - smooth(r - 3.5, r, d)
                if cov > a:
                    a = cov
                    # each lump lit from its top: brighter up, greyer down
                    lit = 0.5 + 0.5 * max(-1.0, min(1.0, (cy - (y + 0.5)) / max(r, 1)))
            inner = fbm(x, y, n, 43)
            lum = 0.8 + 0.2 * lit + 0.08 * (inner - 0.5)
            lum = max(0.0, min(1.0, lum))
            im.putpixel((x, y), (int(255 * lum * 0.97), int(255 * lum * 0.99), int(255 * lum), int(255 * max(0.0, min(1.0, a)))))
    return im


def spray():
    """A few soft droplets of different sizes."""
    n = 32
    drops = [(16, 15, 4.2), (8, 9, 2.4), (24, 8, 2.0), (9, 24, 2.6), (24, 23, 1.8), (17, 4, 1.4), (3, 16, 1.3), (28, 15, 1.2)]
    im = Image.new('RGBA', (n, n))
    for y in range(n):
        for x in range(n):
            a = 0.0
            for cx, cy, r in drops:
                d = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
                a = max(a, 1 - smooth(r * 0.45, r, d))
            im.putpixel((x, y), (250, 253, 255, int(255 * a)))
    return im


@save_cache
def crust_cells():
    rng = random.Random(61)
    pts = []
    while len(pts) < 13:  # plates of a similar size, not too close
        p = (rng.random() * 64, rng.random() * 64)
        if all(math.hypot(wrap_d(p[0], q[0], 64), wrap_d(p[1], q[1], 64)) > 10 for q in pts):
            pts.append(p)
    return pts


def crack_field(x, y):
    """Distance from the crack between plates (pixels), wobbly, and the plate's index."""
    n = 64
    wob = lattice(62, 8)
    jx = (value_noise(x, y, wob, 8, 8) - 0.5) * 3.0
    jy = (value_noise(x + 21, y + 13, wob, 8, 8) - 0.5) * 3.0
    f1, f2, idx = voronoi(n, crust_cells(), x + jx, y + jy)
    return (f2 - f1) * 0.5, f1, idx


def lava_crust():
    """Cooled plates: dark basalt with a rough top, lighter where raised, dull red near the cracks; cracks clear."""
    n = 64
    rng = random.Random(63)
    tone = [0.85 + 0.3 * rng.random() for _ in range(32)]
    im = Image.new('RGBA', (n, n))
    for y in range(n):
        for x in range(n):
            d, f1, idx = crack_field(x + 0.5, y + 0.5)
            a = smooth(0.35, 1.25, d)
            rough = fbm(x, y, n, 64, (8, 16, 32), (0.45, 0.35, 0.2))
            raised = smooth(1, 9, d)
            base = (0.16 + 0.07 * raised + 0.09 * (rough - 0.5)) * tone[idx % len(tone)]
            hot = (1 - smooth(0.8, 3.2, d)) * 0.7
            r = base + 0.42 * hot
            g = base * 0.9 + 0.07 * hot
            b = base * 0.92 + 0.02 * hot
            im.putpixel((x, y), (int(255 * min(1, r)), int(255 * min(1, g)), int(255 * min(1, b)), int(255 * a)))
    return im


def lava_cracks():
    """The cracks' glow: full in the crack, falling off over the plates' edges (white, tinted where it is drawn)."""
    n = 64
    im = Image.new('RGBA', (n, n))
    for y in range(n):
        for x in range(n):
            d, _, _ = crack_field(x + 0.5, y + 0.5)
            a = (1 - smooth(0.0, 2.4, d)) ** 1.3
            im.putpixel((x, y), (255, 255, 255, int(255 * a)))
    return im


def ember():
    im = Image.new('RGBA', (N, N))
    c = (N - 1) / 2
    for y in range(N):
        for x in range(N):
            d = math.hypot(x - c, y - c) / c
            a = (1 - smooth(0.0, 1.0, d)) ** 1.5
            im.putpixel((x, y), (255, 255, 255, int(255 * a)))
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
    for name, make in [('fx_foam', foam), ('fx_foam_puff', foam_puff), ('fx_spray', spray), ('fx_lava_crust', lava_crust),
                       ('fx_lava_cracks', lava_cracks), ('fx_ember', ember), ('fx_white', white), ('fx_light', light),
                       ('fx_spark', spark)]:
        path = os.path.join(OUT, name + '.png')
        make().save(path)
        print('wrote', os.path.normpath(path))


if __name__ == '__main__':
    main()
