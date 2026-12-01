"""Quick previews of ruin templates without the game: a top view (the highest block per column, shaded by height) and a
cut-away side view, written to tools/ruins/preview/<name>.png. A rough check of layout and decay before a showcase run.

usage: python tools/ruins/preview.py ruins/frost/core_a [ruins/frost/vault_hall_a ...]
"""
import gzip
import os
import struct
import sys

from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
DATA = os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'data', 'celestialascent', 'structure')
OUT = os.path.join(HERE, 'preview')

COLORS = [('blue_ice', (90, 140, 240)), ('packed_ice', (140, 175, 245)), ('ice', (170, 200, 255)), ('snow', (245, 248, 252)),
          ('deepslate', (60, 60, 68)), ('diorite', (205, 205, 200)), ('cracked_stone', (120, 120, 120)), ('stone_brick', (135, 135, 135)),
          ('cobble', (110, 110, 110)), ('andesite', (140, 140, 138)), ('stone', (125, 125, 125)), ('lantern', (255, 200, 90)),
          ('chest', (160, 110, 40)), ('lore_tablet', (90, 230, 240)), ('jigsaw', (200, 60, 200)), ('altar', (120, 220, 255)),
          ('tuff', (100, 100, 90)), ('wall', (150, 150, 150)), ('slab', (150, 150, 150)), ('stairs', (150, 150, 150)), ('cobweb', (230, 230, 230))]
# R-2c: the End and the Fallen Stars (checked before the names above: 'end_stone_brick' would match 'stone_brick').
_STARS = [('end_stone', (225, 222, 160)), ('purpur', (170, 120, 170)), ('obsidian', (30, 20, 45)), ('copper', (80, 160, 140)),
          ('end_rod', (255, 255, 230)), ('starlit', (120, 140, 230)), ('stardust', (200, 220, 255)), ('starstone', (55, 60, 95)),
          ('star_crystal', (180, 240, 255)), ('star_gate', (40, 30, 70)), ('crying', (90, 30, 150)), ('blackstone', (45, 40, 45)),
          ('basalt', (80, 80, 85)), ('quartz', (235, 230, 225)), ('gold', (240, 200, 60)), ('glass', (200, 220, 240)),
          ('amethyst', (150, 100, 210)), ('calcite', (225, 225, 220))]
# R-2a (titan shrines): their materials.
_TITANS = [('sea_lantern', (230, 245, 235)), ('dark_prismarine', (40, 90, 75)), ('prismarine', (95, 165, 150)), ('sandstone', (215, 200, 150)),
           ('coral', (160, 150, 150)), ('copper', (80, 160, 130)), ('calcite', (225, 225, 220)), ('basalt', (75, 75, 80)),
           ('magma', (200, 90, 30)), ('gilded', (190, 150, 60)), ('blackstone', (45, 40, 48)), ('netherrack', (110, 45, 45)),
           ('lava', (255, 120, 20)), ('water', (40, 80, 200)), ('rod', (200, 120, 80))]
# Looked up first, R-2c's before R-2a's (the merge: both lists, concatenated).
COLORS = _STARS + _TITANS + COLORS


def color(name):
    for k, c in COLORS:
        if k in name:
            return c
    return (200, 80, 80)


def read_nbt(path):
    data = gzip.open(path).read()
    pos = [0]

    def rd(fmt):
        v = struct.unpack_from('>' + fmt, data, pos[0])
        pos[0] += struct.calcsize('>' + fmt)
        return v[0]

    def payload(t):
        if t == 1:
            return rd('b')
        if t == 2:
            return rd('h')
        if t == 3:
            return rd('i')
        if t == 4:
            return rd('q')
        if t == 5:
            return rd('f')
        if t == 6:
            return rd('d')
        if t == 8:
            n = rd('H')
            s = data[pos[0]:pos[0] + n].decode('utf-8')
            pos[0] += n
            return s
        if t == 9:
            et, n = rd('b'), rd('i')
            return [payload(et) for _ in range(n)]
        if t == 10:
            out = {}
            while True:
                tt = rd('b')
                if tt == 0:
                    return out
                n = rd('H')
                k = data[pos[0]:pos[0] + n].decode('utf-8')
                pos[0] += n
                out[k] = payload(tt)
        if t == 11:
            n = rd('i')
            return [rd('i') for _ in range(n)]
        if t == 7:
            n = rd('i')
            pos[0] += n
            return None
        raise ValueError(t)
    rd('b')
    rd('H')
    pos[0] += 0
    return payload(10)


def render(rel, scale=6):
    root = read_nbt(os.path.join(DATA, rel + '.nbt'))
    w, h, d = root['size']
    pal = [p['Name'].split(':')[1] for p in root['palette']]
    cols = {}
    for b in root['blocks']:
        x, y, z = b['pos']
        n = pal[b['state']]
        if n == 'air':
            continue
        if (x, z) not in cols or cols[(x, z)][0] < y:
            cols[(x, z)] = (y, n)
    top = Image.new('RGB', (w * scale, d * scale), (40, 70, 40))
    dr = ImageDraw.Draw(top)
    for (x, z), (y, n) in cols.items():
        c = color(n)
        f = 0.55 + 0.45 * (y / max(1, h - 1))
        dr.rectangle([x * scale, z * scale, x * scale + scale - 1, z * scale + scale - 1], fill=tuple(int(v * f) for v in c))
    for e in root.get('entities', []):
        x, y, z = e['blockPos']
        dr.ellipse([x * scale + 1, z * scale + 1, x * scale + scale - 2, z * scale + scale - 2], fill=(255, 40, 40))
    side = Image.new('RGB', (w * scale, h * scale), (30, 30, 40))
    ds = ImageDraw.Draw(side)
    front = {}
    for b in root['blocks']:
        x, y, z = b['pos']
        n = pal[b['state']]
        if n == 'air':
            continue
        if (x, y) not in front or front[(x, y)][0] > z:
            front[(x, y)] = (z, n)
    for (x, y), (z, n) in front.items():
        c = color(n)
        f = 1.0 - 0.5 * z / max(1, d - 1)
        ds.rectangle([x * scale, (h - 1 - y) * scale, x * scale + scale - 1, (h - 1 - y) * scale + scale - 1], fill=tuple(int(v * f) for v in c))
    out = Image.new('RGB', (w * scale, (d + h) * scale + 4), (0, 0, 0))
    out.paste(top, (0, 0))
    out.paste(side, (0, d * scale + 4))
    os.makedirs(OUT, exist_ok=True)
    path = os.path.join(OUT, rel.replace('/', '_') + '.png')
    out.save(path)
    return path


if __name__ == '__main__':
    for a in sys.argv[1:]:
        print(render(a))
