"""Shared builders for the R-2c ruins (the star gate in the End, the three sanctums over the Fallen Stars).

  * fallen star fragments and their craters;
  * an irregular ground disc (the core's edge, no square outline), 2D noise and baked-in weathering;
  * vault pieces in any palette: the spiral stair, chambers with sockets, the cap.

Every builder takes a Tpl and a random.Random (or seeds one), so each variant is reproducible.
"""
import math
import random

import shapes as S
from tpl import NS

# Sockets (as frost's): core gate -> path/bridge entry; path end -> building door; hall stairwell -> stair top; vault exits.
GATE, PATH, PATH_END, DOOR = 'ruin/gate', 'ruin/path', 'ruin/path_end', 'ruin/door'
DOWN, TOP, OUT, IN = 'ruin/vault_down', 'ruin/vault_top', 'ruin/vault_out', 'ruin/vault_in'

STARSTONE, STARLIT, STAR_BRICKS = NS + ':starstone', NS + ':starlit_starstone', NS + ':starstone_bricks'
STARDUST_ORE, CRYSTAL = NS + ':stardust_ore', NS + ':star_crystal'


def facing_to(a, b):
    """The horizontal direction from cell a to cell b (neighbours)."""
    dx, dz = b[0] - a[0], b[1] - a[1]
    return {(1, 0): 'east', (-1, 0): 'west', (0, 1): 'south', (0, -1): 'north'}[(dx, dz)]


def crystal(t, x, y, z, facing='up'):
    """A star crystal (an amethyst-cluster block: it needs the block behind its facing; checks.py checks that)."""
    t.set(x, y, z, CRYSTAL, facing=facing, waterlogged='false')


def hash01(x, y, z, salt):
    h = ((x * 73856093) ^ (y * 19349663) ^ (z * 83492791) ^ salt) & 0xffffffff
    return ((h * 2654435761) & 0xffffffff) / 4294967296.0


def noise2(x, z, scale, seed):
    """Smooth 2D value noise, 0..1 (bilinear over a lattice of ``scale`` blocks, smoothstep)."""
    u, v = x / scale, z / scale
    i, j = math.floor(u), math.floor(v)
    fu, fv = u - i, v - j
    fu, fv = fu * fu * (3 - 2 * fu), fv * fv * (3 - 2 * fv)

    def h(a, b):
        return hash01(a, 0, b, seed)
    top = h(i, j) * (1 - fu) + h(i + 1, j) * fu
    bot = h(i, j + 1) * (1 - fu) + h(i + 1, j + 1) * fu
    return top * (1 - fv) + bot * fv


def age(t, rnd, rules):
    """Weathering baked into a template (position-hashed): rules {block: (replacement, share)}. A core is placed into every
    chunk it touches, and a rule processor would read the world block for each of its entries every time."""
    salt = rnd.randrange(1 << 30)
    for (x, y, z), (name, props, tag) in list(t.blocks.items()):
        rule = rules.get(name)
        if rule is None or props:
            continue
        if hash01(x, y, z, salt) < rule[1]:
            t.blocks[(x, y, z)] = (rule[0], props, tag)


def edge_function(cx, cz, built, base, rnd, cap, amp=(3.0, 1.5), margin=1.5):
    """An irregular outline round (cx, cz): radius by angle = what is built at that angle plus ``margin`` at least, else
    ``base`` with a wandering noise, smoothed (no notch narrower than 13 degrees) and capped by ``cap`` (a function of the
    angle in degrees: the template's sides). ``built`` is a list of 360 radii."""
    n1, n2 = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=10), S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=23)
    want = [max(built[a] + margin, base + amp[0] * n1(a / 36.0) + amp[1] * n2(a / 15.7)) for a in range(360)]
    smooth = [max(want[(a + k) % 360] for k in range(-6, 7)) for a in range(360)]

    def edge(x, z):
        a = math.degrees(math.atan2(z - cz, x - cx)) % 360
        i, f = int(a) % 360, a - int(a)
        return min(cap(a), smooth[i] * (1 - f) + smooth[(i + 1) % 360] * f)
    return edge


def line4(x0, z0, x1, z1):
    """Cells from (x0, z0) to (x1, z1), each sharing a face with the one before (a diagonal step gets a corner cell): a lintel
    or a beam along them holds together."""
    out = []
    for (x, z) in S.line(x0, z0, x1, z1):
        if out and out[-1][0] != x and out[-1][1] != z:
            out.append((x, out[-1][1]))
        out.append((x, z))
    return out


def built_radii(t, cx, cz, skip):
    """For each degree round (cx, cz), the farthest block of the template (not air) for which skip(x, z, d) is false."""
    built = [0.0] * 360
    for (x, y, z), b in t.blocks.items():
        if b[0] == 'minecraft:air':
            continue
        d = math.hypot(x - cx, z - cz)
        if skip(x, z, d):
            continue
        a = int(math.degrees(math.atan2(z - cz, x - cx))) % 360
        for da in range(-3, 4):
            built[(a + da) % 360] = max(built[(a + da) % 360], d)
    return built


def square_cap(c):
    """The template's sides as a cap on the outline's radius (a square template, centre index c)."""
    lim = c - 0.6

    def cap(a):
        return lim / max(abs(math.cos(math.radians(a))), abs(math.sin(math.radians(a))))
    return cap


# ---------------------------------------------------------------------- fallen star fragments
def fragment(t, cx, cz, y0, rnd, size=2, crystals=True, glow=True):
    """A fallen star fragment standing on layer y0 (the blocks under it must be there): a lumpy mass of starstone with
    starlit starstone and stardust ore in its broken faces, about size * 2 + 1 across and size * 2 + 2 high, crystals on
    its top and in its sides. Returns the cells it covers."""
    cells = []
    top_h = size * 2 + 1 + rnd.randint(0, 1)
    lean = (rnd.uniform(-0.5, 0.5), rnd.uniform(-0.5, 0.5))
    for y in range(top_h):
        r = (size + 0.6) * (1 - (y / (top_h + 0.5)) ** 1.6)
        ox, oz = cx + lean[0] * y * 0.4, cz + lean[1] * y * 0.4
        for x in range(int(cx - size - 2), int(cx + size + 3)):
            for z in range(int(cz - size - 2), int(cz + size + 3)):
                if math.hypot(x - ox, z - oz) > r + rnd.uniform(-0.3, 0.3):
                    continue
                v = rnd.random()
                name = STARDUST_ORE if v < 0.1 else (STARLIT if v < 0.35 and glow else STARSTONE)
                if y == 0 and (x, z) not in cells:
                    cells.append((x, z))
                t.set(x, y0 + y, z, name)
    S.prune(t, int(cx - size - 2), int(cz - size - 2), int(cx + size + 3), int(cz + size + 3))
    if crystals:
        # Crystals on open tops (facing up) and on open sides (facing out from the block they grow from).
        rock = (STARSTONE, STARLIT, STARDUST_ORE)
        mine = [p for p, b in sorted(t.blocks.items()) if b[0] in rock and abs(p[0] - cx) <= size + 2 and abs(p[2] - cz) <= size + 2
                and p[1] >= y0]
        placed = 0
        for (x, y, z) in mine:
            if t.empty(x, y + 1, z) and rnd.random() < 0.35:
                crystal(t, x, y + 1, z, 'up')
                placed += 1
            elif y > y0 and rnd.random() < 0.12:
                for f, (dx, dz) in (('north', (0, -1)), ('south', (0, 1)), ('east', (1, 0)), ('west', (-1, 0))):
                    if t.empty(x + dx, y, z + dz) and t.get(x + dx, y - 1, z + dz) not in rock:
                        crystal(t, x + dx, y, z + dz, f)
                        placed += 1
                        break
        if placed == 0 and mine:
            x, y, z = max(mine, key=lambda p: (p[1], -abs(p[0] - cx) - abs(p[2] - cz)))
            if t.empty(x, y + 1, z):
                crystal(t, x, y + 1, z, 'up')
    return cells


def crater(t, cx, cz, floor_y, radius, rnd, rim, scorch, depth=2, keep=lambda x, z: True, size=None):
    """A crater round (cx, cz) with a fragment in it: a bowl dug ``depth`` layers into the layers under the floor (the template
    must have them), lined with scorched blocks, a broken rim raised a block over the floor (rubble, 1 high at most), and
    the fragment in the middle. ``keep(x, z)``: where it may change anything."""
    for x in range(int(cx - radius - 2), int(cx + radius + 3)):
        for z in range(int(cz - radius - 2), int(cz + radius + 3)):
            if not keep(x, z):
                continue
            d = math.hypot(x - cx, z - cz) + rnd.uniform(-0.4, 0.4)
            if d <= radius:
                bowl = int(round(depth * (1 - (d / (radius + 0.5)) ** 2)))
                for y in range(floor_y - bowl + 1, floor_y + 4):
                    t.set(x, y, z, 'air')
                t.set(x, floor_y - bowl, z, S.mat(scorch, x, floor_y - bowl, z))
                for y in range(floor_y - depth - 1, floor_y - bowl):
                    if t.get(x, y, z) is None:
                        t.set(x, y, z, S.mat(scorch, x, y, z))
            elif d <= radius + 1.6 and rnd.random() < 0.75:
                t.set(x, floor_y, z, S.mat(scorch if rnd.random() < 0.4 else rim, x, floor_y, z))
                if rnd.random() < 0.55:
                    t.set(x, floor_y + 1, z, S.mat(rim, x, floor_y + 1, z))
    cy = floor_y - depth
    return fragment(t, cx, cz, cy + 1, rnd, size=size if size is not None else max(1, int(radius / 2)))


# ---------------------------------------------------------------------- vault pieces (any palette)
SHAFT_RING = [(x, 1) for x in range(1, 6)] + [(5, z) for z in range(2, 6)] + [(x, 5) for x in range(4, 0, -1)] + \
    [(1, z) for z in range(4, 1, -1)]


def _tpl(w, h, d):
    from tpl import Tpl
    return Tpl(w, h, d)


def vault_stairs(pool_entry, wall, pillar, landing, stairs):
    """A spiral shaft 7 x 7 under the hall (frost's): 16 steps round a pillar, down 16 blocks; the doorway at the bottom in
    its west wall, its socket leading to ``pool_entry``."""
    t = _tpl(7, 17, 7)
    for x in range(7):
        for y in range(17):
            for z in range(7):
                inner = 2 <= x <= 4 and 2 <= z <= 4
                t.set(x, y, z, pillar if inner else S.mat(wall, x, y, z))
    for i, (x, z) in enumerate(SHAFT_RING):
        y = 16 - i
        for yy in range(y + 1, 17):
            t.set(x, yy, z, 'air')
        if i == 0:
            t.set(x, y, z, landing)
        else:
            t.stairs(x, y, z, stairs, facing_to((x, z), SHAFT_RING[i - 1]))
    for z in (2, 3, 4):
        for y in (1, 2, 3):
            t.set(0, y, z, 'air')
    for (x, y, z) in ((2, 4, 3), (3, 8, 4), (4, 12, 3)):
        t.lantern(x, y, z)
    t.jigsaw(2, 16, 1, 'up_north', TOP, DOWN, 'minecraft:empty', 'minecraft:air')
    t.jigsaw(0, 1, 3, 'west_up', OUT, IN, pool_entry, 'minecraft:air')
    return t


def room(w, h, d, exits, floor, wall, ceiling):
    """A vault chamber w x d (walls included), floor y = 0, ceiling y = h - 1; the entry in the north wall's middle, exits
    ('south', 'east', 'west') as doorways 3 wide and 3 high with their sockets ([(side, pool)])."""
    t = _tpl(w, h, d)
    for x in range(w):
        for z in range(d):
            for y in range(h):
                edge = x in (0, w - 1) or z in (0, d - 1)
                if y == 0:
                    t.set(x, y, z, S.mat(floor, x, y, z))
                elif y == h - 1:
                    t.set(x, y, z, S.mat(wall, x, y, z) if edge else S.mat(ceiling, x, y, z))
                elif edge:
                    t.set(x, y, z, S.mat(wall, x, y, z))
                else:
                    t.set(x, y, z, 'air')

    def door(side):
        if side == 'north':
            cells = [(w // 2 + k, 0) for k in (-1, 0, 1)]
        elif side == 'south':
            cells = [(w // 2 + k, d - 1) for k in (-1, 0, 1)]
        elif side == 'east':
            cells = [(w - 1, d // 2 + k) for k in (-1, 0, 1)]
        else:
            cells = [(0, d // 2 + k) for k in (-1, 0, 1)]
        for (x, z) in cells:
            for y in (1, 2, 3):
                t.set(x, y, z, 'air')
        return cells[1]
    x, z = door('north')
    t.jigsaw(x, 1, z, 'north_up', IN, OUT, 'minecraft:empty', 'minecraft:air')
    for side, pool in exits:
        x, z = door(side)
        t.jigsaw(x, 1, z, side + '_up', OUT, IN, pool, 'minecraft:air')
    return t


def cap(mats):
    """A doorway's blocking wall (the vault pools' fallback)."""
    t = _tpl(3, 4, 1)
    for x in range(3):
        for y in range(4):
            t.set(x, y, 0, mats[(x + y) % len(mats)])
    t.jigsaw(1, 1, 0, 'north_up', IN, OUT, 'minecraft:empty', mats[0])
    return t


_STEP = {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}


def shell(t, k=2, top=1, mat='end_stone'):
    """A vault piece wrapped in rock (R-2c second fix round: a vault under a thin island or beside a ravine showed its walls):
    a new template ``k`` wider on every side and under it and ``top`` over it, the piece in its middle, ``mat`` in every
    cell round it the piece leaves empty. Each horizontal socket moves out through the rock to the new outer face, a doorway
    3 wide and 3 high carved to it; vertical sockets keep their layer (use ``top`` 0 for a piece with a socket on its top)."""
    from tpl import Tpl
    out = Tpl(t.w + 2 * k, t.h + k + top, t.d + 2 * k)
    out.over_void = t.over_void
    out.stamp(t, k, k, k, keep_jigsaws=True)
    for x in range(out.w):
        for y in range(out.h):
            for z in range(out.d):
                if out.get(x, y, z) is None:
                    out.set(x, y, z, mat)
    for (x, y, z), orient, tag in out.jigsaws():
        front = orient.split('_', 1)[0]
        if front not in _STEP:
            continue
        dx, dz = _STEP[front]
        rx, rz = -dz, dx
        block = out.getp(x, y, z)
        for n in range(0, k + 1):
            for s in (-1, 0, 1):
                for h in range(3):
                    out.set(x + dx * n + rx * s, y + h, z + dz * n + rz * s, 'air')
        out.put(x + dx * k, y, z + dz * k, block)
    return out
