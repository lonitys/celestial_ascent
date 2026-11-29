"""Sprites of Fx 2.0 that vanilla has no texture for (block atlas, tileable where they tile).

    python tools/art/fx/gen_fx_textures.py   (numpy and Pillow as pinned in requirements.txt next to it)

fx_foam        sea-foam lace: soft white bubbles and their network, round holes, alpha falling off; even at a large
               scale (the sheets lay their own patches over it, so no repeat shows) (64x64, tiles)
fx_foam_puff   a lump of white water: soft bubbly blob fading out at its edge (64x64, white water and spray billows)
fx_spray       a few soft droplets (32x32)
fx_whitewater  a tumbling clump of white water: lumpy, frayed edge, bubbly inside with grey-blue shaded hollows (64x64)
fx_mist        a wisp of spindrift: thin streaky haze, densest low in the middle, frayed at its edges (64x64)
fx_lava_crust  cooled crust plates of very different sizes, stretched along the flow (v), warped outlines; basalt dark,
               faintly ropy, a dull red rim at the cracks; the cracks clear, from hairlines to rifts (256x256, tiles)
fx_lava_crust_broken  the same plates torn into ragged fragments with wide gaps (the crust where it is hotter)
fx_lava_cracks the glow in those cracks: bright in the crack, spilling onto the plates, wider for wider cracks (additive)
fx_ember       a soft round spark (16x16)
fx_white       plain white, for glow ribbons and bands (lightning, hot lava crust)
fx_light       soft bright shimmer, the body of the light material (drawn additive, tinted gold)
fx_spark       a four-point glint, ice sparkles
fx_ice         clear crystal ice: faint blue, cloudy veils and trapped bubbles, a few sharp internal fracture planes seen
               edge-on as bright lines (no blocks or tiles in it) (64x64, tiles)
Deterministic: the same files every run. Soft edges throughout (no hard pixel blocks): the sprites are mipmapped in the
block atlas and drawn over several blocks, so they still sit with the 16x textures around them.
"""
import math
import os
import random

import numpy as np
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


def whitewater():
    """A clump of churning white water: overlapping lumps whose edge frays into spray, bubbly inside (a network of bubble
    walls, darker hollows between the lumps), lit from above."""
    n = 64
    rng = random.Random(121)
    lumps = [(32, 36, 15)]
    for _ in range(12):
        ang = rng.random() * 2 * math.pi
        dist = 6 + rng.random() * 13
        lumps.append((32 + math.cos(ang) * dist, 36 + math.sin(ang) * dist * 0.75, 5 + rng.random() * 7))
    cells = [(rng.random() * n, rng.random() * n) for _ in range(170)]
    im = Image.new('RGBA', (n, n))
    for y in range(n):
        for x in range(n):
            px, py = x + 0.5, y + 0.5
            fray = fbm(px, py, n, 122, (8, 16, 32), (0.45, 0.35, 0.2))
            cov, lit, hollow = 0.0, 0.0, 1.0
            for cx, cy, r in lumps:
                d = math.hypot(px - cx, py - cy)
                c = 1 - smooth(r - 4.5, r + 1.5, d + (fray - 0.5) * 7)
                if c > cov:
                    cov = c
                    lit = 0.5 + 0.5 * max(-1.0, min(1.0, (cy - py) / max(r, 1)))
                hollow = min(hollow, smooth(0.0, r * 0.9, d))
            f1, f2, _ = voronoi(n, cells, px, py)
            bubbles = 1 - smooth(0.15, 0.9, f2 - f1)  # bubble walls bright, their insides a touch darker
            holes = smooth(0.62, 0.72, fbm(px * 1.5, py * 1.5, n, 123, (8, 16), (0.6, 0.4)))  # water showing through
            lum = 0.72 + 0.2 * lit + 0.06 * bubbles - 0.14 * hollow * (1 - lit)
            a = max(0.0, min(1.0, cov * (0.85 + 0.15 * bubbles) * (1 - 0.65 * holes)))
            lum = max(0.0, min(1.0, lum))
            im.putpixel((x, y), (int(255 * lum * 0.95), int(255 * lum * 0.98), int(255 * lum), int(255 * a)))
    return im


def mist():
    """Spindrift: a thin, streaky veil of fine spray (streaks along x), soft all round, frayed rather than round."""
    n = 64
    im = Image.new('RGBA', (n, n))
    for y in range(n):
        for x in range(n):
            px, py = (x + 0.5) / n * 2 - 1, (y + 0.5) / n * 2 - 1
            # streaks along x: noise stretched four times along x, warped a little
            wy = (fbm(x * 0.5, y, n, 71, (4, 8), (0.6, 0.4)) - 0.5) * 10
            streak = fbm(x * 0.25, y + wy, n, 72, (8, 16, 32), (0.45, 0.35, 0.2))
            body = (1 - smooth(0.25, 1.0, math.hypot(px * 0.85, py * 1.25)))
            fray = fbm(x, y, n, 73, (8, 16), (0.6, 0.4))
            a = body * smooth(0.3, 0.75, streak * 0.75 + fray * 0.35) * (0.55 + 0.45 * (1 - (py + 1) / 2))
            a = max(0.0, min(1.0, a * 1.9))
            im.putpixel((x, y), (248, 252, 255, int(255 * a)))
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


# ---------------------------------------------------------------- lava crust (numpy: 256 x 256, one repeat per 8 blocks)
LAVA_N = 256
LAVA_STRETCH = 1.7  # plates this much longer along y (the texture's v: the flow) than across


def _np_value_noise(xs, ys, cells, seed):
    """Tileable value noise in [0, 1] over a LAVA_N square: xs, ys pixel arrays, cells lattice cells across."""
    rng = np.random.default_rng(seed)
    grid = rng.random((cells, cells))
    gx, gy = xs / LAVA_N * cells, ys / LAVA_N * cells
    x0, y0 = np.floor(gx).astype(int), np.floor(gy).astype(int)
    fx, fy = gx - x0, gy - y0
    wx, wy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    x0, y0 = x0 % cells, y0 % cells
    x1, y1 = (x0 + 1) % cells, (y0 + 1) % cells
    a = grid[y0, x0] + (grid[y0, x1] - grid[y0, x0]) * wx
    b = grid[y1, x0] + (grid[y1, x1] - grid[y1, x0]) * wx
    return a + (b - a) * wy


def _np_fbm(xs, ys, seed, octaves=(4, 8, 16), weights=(0.5, 0.3, 0.2)):
    v = np.zeros_like(xs, dtype=float)
    for i, (c, w) in enumerate(zip(octaves, weights)):
        v += w * _np_value_noise(xs, ys, c, seed * 31 + i)
    return v


def _np_smooth(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0, 1)
    return t * t * (3 - 2 * t)


@save_cache
def lava_field():
    """The crust's layout, shared by its three sprites: plates of very different sizes (small ones crowding where a slow
    noise says so, big slabs elsewhere), stretched along the flow, their outlines warped; per pixel the distance to the
    crack (pixels), the plate, the crack's half width there (it varies along each crack), and the wide gaps of the broken
    crust (ragged)."""
    n = LAVA_N
    rng = random.Random(97)
    dens = lambda x, y: float(_np_fbm(np.array([x]), np.array([y]), 98, (2, 4), (0.65, 0.35))[0])
    pts = []
    tries = 0
    while tries < 40000:
        tries += 1
        p = (rng.random() * n, rng.random() * n)
        rmin = 15 + 64 * smooth(0.22, 0.7, dens(*p)) ** 1.1  # half a block to two and a half apart
        ok = True
        for q in pts:
            dx, dy = wrap_d(p[0], q[0], n), wrap_d(p[1], q[1], n) / LAVA_STRETCH
            if dx * dx + dy * dy < (0.5 * (rmin + q[2])) ** 2:
                ok = False
                break
        if ok:
            pts.append((p[0], p[1], rmin))
    ys, xs = np.mgrid[0:n, 0:n].astype(float) + 0.5
    wx = (_np_fbm(xs, ys, 91, (4, 8, 16), (0.5, 0.3, 0.2)) - 0.5) * 22
    wy = (_np_fbm(xs + 37, ys + 11, 92, (4, 8, 16), (0.5, 0.3, 0.2)) - 0.5) * 22 * LAVA_STRETCH
    qx, qy = xs + wx, ys + wy
    f1 = np.full((n, n), 1e9)
    f2 = np.full((n, n), 1e9)
    idx = np.zeros((n, n), dtype=int)
    idx2 = np.zeros((n, n), dtype=int)
    for i, (px, py, _) in enumerate(pts):
        dx = np.abs(qx - px) % n
        dx = np.minimum(dx, n - dx)
        dy = np.abs(qy - py) % n
        dy = np.minimum(dy, n - dy) / LAVA_STRETCH
        d = np.sqrt(dx * dx + dy * dy)
        closer = d < f1
        second = ~closer & (d < f2)
        f2 = np.where(closer, f1, np.where(second, d, f2))
        idx2 = np.where(closer, idx, np.where(second, i, idx2))
        idx = np.where(closer, i, idx)
        f1 = np.where(closer, d, f1)
    dist = (f2 - f1) * 0.5
    # some boundaries have fused again (a dark seam, no glow): the cracks do not close into a net
    lo, hi = np.minimum(idx, idx2), np.maximum(idx, idx2)
    fused = ((lo * 7919 + hi * 104729) % 1000) / 1000.0 < 0.38
    dist = np.where(fused, dist + 6, dist)
    width = 0.35 + 2.6 * _np_fbm(xs, ys, 93, (4, 8), (0.7, 0.3)) ** 2.6  # mostly hairlines, here and there a rift
    gap = width * 1.3 + 2.2 + 6 * _np_fbm(xs, ys, 94, (8, 16, 32), (0.5, 0.3, 0.2)) ** 1.5  # ragged, much wider
    big = np.array([p[2] for p in pts])[idx]
    return dist, idx, width, gap, big, len(pts), xs, ys, fused


def lava_crust():
    """Cooled crust: dark basalt plates, each its own tone, with a rough, faintly ropy top (pahoehoe folds across the
    flow) and a dull red rim where it is still hot at the crack; the cracks clear (thin or wide, varying along them)."""
    dist, idx, width, gap, big, count, xs, ys, fused = lava_field()
    rng = np.random.default_rng(63)
    tone = (0.78 + 0.44 * rng.random(count))[idx]
    rough = _np_fbm(xs, ys, 64, (16, 32, 64), (0.45, 0.35, 0.2))
    warp = (_np_fbm(xs, ys, 65, (4, 8), (0.6, 0.4)) - 0.5) * 40
    ropes = 0.5 + 0.5 * np.sin((ys + warp + 6 * np.sin(xs / 19)) / 3.1)  # folds across the flow
    ropy = ropes * _np_smooth(30, 52, big) * _np_smooth(4, 12, dist)
    raised = _np_smooth(1, 12, dist)
    base = (0.12 + 0.07 * raised + 0.1 * (rough - 0.5) + 0.035 * ropy) * tone
    base = base * (1 - 0.35 * fused * (1 - _np_smooth(5.5, 8, dist)))  # the fused seams: darker lines
    hot = (1 - _np_smooth(width, width + 3.2, dist)) * 0.7
    r = base + 0.5 * hot
    g = base * 0.88 + 0.08 * hot
    b = base * 0.9 + 0.02 * hot
    a = _np_smooth(width, width + 1.1, dist)
    return _np_image(r, g, b, a)


def lava_crust_broken():
    """The same crust torn apart where it is hotter: each plate shrunk to a ragged fragment with wide molten gaps, the small
    plates gone; drawn under the whole plates where the lava is warm, so the cracks widen as it heats."""
    dist, idx, width, gap, big, count, xs, ys, fused = lava_field()
    rng = np.random.default_rng(66)
    keep = (rng.random(count) > 0.25)[idx] | (big > 26)
    tone = (0.78 + 0.44 * np.random.default_rng(63).random(count))[idx]
    rough = _np_fbm(xs, ys, 64, (16, 32, 64), (0.45, 0.35, 0.2))
    raised = _np_smooth(gap, gap + 10, dist)
    base = (0.12 + 0.06 * raised + 0.1 * (rough - 0.5)) * tone
    hot = (1 - _np_smooth(gap, gap + 5, dist)) * 0.9
    r = base + 0.55 * hot
    g = base * 0.88 + 0.12 * hot
    b = base * 0.9 + 0.03 * hot
    a = _np_smooth(gap, gap + 1.2, dist) * keep
    return _np_image(r, g, b, a)


def lava_cracks():
    """The cracks' glow: full in the crack, spilling over the plates' edges, the wider the crack the wider and brighter
    (white, tinted where it is drawn)."""
    dist, idx, width, gap, big, count, xs, ys, fused = lava_field()
    reach = width * 1.5 + 2.2
    a = (1 - _np_smooth(0, reach, dist)) ** 1.3 * (0.55 + 0.45 * _np_smooth(0.6, 3.2, width))
    one = np.ones_like(a)
    return _np_image(one, one, one, a)


def _np_image(r, g, b, a):
    arr = np.stack([r, g, b, a], axis=-1)
    arr = (np.clip(arr, 0, 1) * 255 + 0.5).astype(np.uint8)
    return Image.fromarray(arr, 'RGBA')


def ice():
    """Crystal ice: mostly clear and pale blue, a cloudy veil drifting through it, a few trapped bubbles, and fracture
    planes seen edge-on: straight bright lines at a few angles, each fading along its length (tileable)."""
    n = 64
    ys, xs = np.mgrid[0:n, 0:n].astype(float) + 0.5
    veil = _np_fbm(xs * 4, ys * 4, 111, (4, 8, 16), (0.5, 0.3, 0.2))
    lum = 0.8 + 0.12 * veil
    a = 0.5 + 0.22 * _np_smooth(0.45, 0.75, veil)
    rng = random.Random(112)
    for _ in range(4):  # fracture planes: lines on the torus
        ang = rng.choice([0.35, 1.1, 2.0, 2.7]) + rng.uniform(-0.15, 0.15)
        cx, cy = rng.random() * n, rng.random() * n
        nx, ny = -math.sin(ang), math.cos(ang)
        length = 14 + rng.random() * 30
        for ox in (-n, 0, n):
            for oy in (-n, 0, n):
                dx, dy = xs - (cx + ox), ys - (cy + oy)
                across = np.abs(dx * nx + dy * ny)
                along = dx * math.cos(ang) + dy * math.sin(ang)
                line = (1 - _np_smooth(0.0, 1.4, across)) * (1 - _np_smooth(length * 0.3, length * 0.5, np.abs(along)))
                lum = np.maximum(lum, 0.8 + 0.16 * line)
                a = np.maximum(a, 0.5 + 0.25 * line)
    for _ in range(14):  # bubbles
        cx, cy, r = rng.random() * n, rng.random() * n, 0.6 + rng.random() * 1.4
        for ox in (-n, 0, n):
            for oy in (-n, 0, n):
                d = np.hypot(xs - cx - ox, ys - cy - oy)
                ring = (1 - _np_smooth(0.0, 0.7, np.abs(d - r)))
                lum = np.maximum(lum, 0.8 + 0.2 * ring)
                a = np.maximum(a, 0.5 + 0.3 * ring)
    return _np_image(lum * 0.9, lum * 0.97, lum, a)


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
    for name, make in [('fx_foam', foam), ('fx_foam_puff', foam_puff), ('fx_spray', spray), ('fx_mist', mist),
                       ('fx_whitewater', whitewater),
                       ('fx_lava_crust', lava_crust), ('fx_lava_crust_broken', lava_crust_broken),
                       ('fx_lava_cracks', lava_cracks), ('fx_ember', ember), ('fx_white', white), ('fx_light', light),
                       ('fx_spark', spark), ('fx_ice', ice)]:
        path = os.path.join(OUT, name + '.png')
        make().save(path)
        print('wrote', os.path.normpath(path))


if __name__ == '__main__':
    main()
