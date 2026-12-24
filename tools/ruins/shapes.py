"""Piece builders for ruins: walls, ring walls, towers, arches, stairs, statues, rubble and decay masks.

Every builder takes a Tpl and a random.Random (or a seed), so a variant is reproducible. Materials are given as a
"palette": a function (x, y, z, rnd) -> block name, or a plain block name. ``mix([...weights...])`` builds a weighted
palette. Decay is gravity-safe: blocks are only taken from the top of a column down, so nothing is left floating.
"""
import math
import random

from tpl import STEP, OPP


# ---------------------------------------------------------------------- palettes and noise
def mix(*entries):
    """mix(('stone_bricks', 6), ('cracked_stone_bricks', 2)) -> palette choosing by weight, by position."""
    names = [e[0] for e in entries]
    weights = [e[1] for e in entries]
    total = float(sum(weights))

    def pick(x, y, z, rnd=None):
        h = ((x * 73856093) ^ (y * 19349663) ^ (z * 83492791) ^ 0x5bd1e995) & 0xffffffff
        v = ((h * 2654435761) & 0xffffffff) / 4294967296.0 * total
        for n, w in zip(names, weights):
            if v < w:
                return n
            v -= w
        return names[-1]
    return pick


def mat(p, x, y, z, rnd=None):
    return p(x, y, z, rnd) if callable(p) else p


class Noise1D:
    """Smooth value noise along a line, values 0..1; with ``period`` (in lattice steps) it wraps, for angles."""

    def __init__(self, seed, scale=4.0, period=None):
        self.seed = seed & 0xffffffff
        self.scale = scale
        self.period = period

    def _v(self, i):
        if self.period:
            i %= self.period
        h = (i * 374761393 + self.seed * 668265263) & 0xffffffff
        h = ((h ^ (h >> 13)) * 1274126177) & 0xffffffff
        return (h ^ (h >> 16)) / 4294967296.0

    def __call__(self, t):
        u = t / self.scale
        i = math.floor(u)
        f = u - i
        f = f * f * (3 - 2 * f)
        return self._v(i) * (1 - f) + self._v(i + 1) * f


# ---------------------------------------------------------------------- walls
def line(x0, z0, x1, z1):
    """Bresenham cells from (x0, z0) to (x1, z1)."""
    out = []
    dx, dz = abs(x1 - x0), -abs(z1 - z0)
    sx, sz = (1 if x0 < x1 else -1), (1 if z0 < z1 else -1)
    err = dx + dz
    x, z = x0, z0
    while True:
        out.append((x, z))
        if x == x1 and z == z1:
            break
        e2 = 2 * err
        if e2 >= dz:
            err += dz
            x += sx
        if e2 <= dx:
            err += dx
            z += sz
    return out


def wall_run(t, cells, y0, heights, palette, cap=None, rnd=None):
    """A wall along ``cells`` [(x, z)], each column ``heights[i]`` tall from y0 (0 = a gap), topped by ``cap`` where
    the next column is no taller (a crenel)."""
    for i, (x, z) in enumerate(cells):
        h = heights[i]
        for y in range(y0, y0 + h):
            t.set(x, y, z, mat(palette, x, y, z, rnd))
        if cap and h > 1:
            t.set(x, y0 + h, z, mat(cap, x, y0 + h, z, rnd))


def ring_wall(t, cx, cz, r_in, r_out, y0, height_at, palette, gaps=(), cap=None):
    """A circular wall between radius r_in and r_out around (cx, cz). height_at(angle_deg) -> height (0: collapsed to
    the ground). gaps: [(angle_deg, half_width_deg)] left open (gates)."""
    for x in range(int(cx - r_out - 1), int(cx + r_out + 2)):
        for z in range(int(cz - r_out - 1), int(cz + r_out + 2)):
            d = math.hypot(x - cx, z - cz)
            if not (r_in <= d < r_out):
                continue
            a = math.degrees(math.atan2(z - cz, x - cx)) % 360
            if any(abs((a - g + 180) % 360 - 180) <= w for g, w in gaps):
                continue
            h = int(height_at(a))
            for y in range(y0, y0 + max(h, 0)):
                t.set(x, y, z, mat(palette, x, y, z))
            if cap and h >= 2 and ((x + z) % 2 == 0):
                t.set(x, y0 + h, z, mat(cap, x, y0 + h, z))


# ---------------------------------------------------------------------- towers
def round_tower(t, cx, cz, radius, y0, height, palette, rnd, door=None, slits=True, floor_mat=None, top_noise=3,
                interior_floors=(), lantern=True):
    """A hollow round tower (wall 1 thick) whose top edge is broken by noise (up to ``top_noise`` lower), with an
    optional doorway toward ``door`` ('north', ...) and arrow slits. Returns the inner cells."""
    nz = Noise1D(rnd.randrange(1 << 30), scale=1.0, period=12)
    inner = []
    for x in range(cx - radius, cx + radius + 1):
        for z in range(cz - radius, cz + radius + 1):
            d = math.hypot(x - cx, z - cz)
            if d > radius + 0.5:
                continue
            if d > radius - 0.5:
                a = math.degrees(math.atan2(z - cz, x - cx)) % 360
                h = height - int(nz(a / 30.0) * top_noise * 2)
                for y in range(y0, y0 + max(1, h)):
                    t.set(x, y, z, mat(palette, x, y, z, rnd))
            else:
                inner.append((x, z))
                if floor_mat:
                    t.set(x, y0, z, mat(floor_mat, x, y0, z, rnd))
                for y in range(y0 + 1, y0 + height):
                    t.set(x, y, z, 'air')
                for y in range(y0 + height, t.h):
                    t.clear(x, y, z)  # nothing of what stood here before (a wall's caps) hangs over the open tower
    for fy in interior_floors:
        # A broken upper floor: three quarters of the inner cells, keeping only those joined to the wall (through floor
        # cells), so no piece of it hangs in the air.
        cells = {(x, z) for (x, z) in inner if rnd.random() < 0.75}
        keep = {(x, z) for (x, z) in cells if math.hypot(x - cx, z - cz) > radius - 1.5}
        grow = list(keep)
        while grow:
            x, z = grow.pop()
            for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                q = (x + dx, z + dz)
                if q in cells and q not in keep:
                    keep.add(q)
                    grow.append(q)
        for (x, z) in keep:
            t.set(x, y0 + fy, z, mat(floor_mat or palette, x, y0 + fy, z, rnd))
    if door:
        dx, dz = STEP[door]
        for k in range(radius - 1, radius + 1):
            x, z = cx + dx * k, cz + dz * k
            for y in range(y0 + 1, y0 + 4):
                for s in (-1, 0, 1):
                    sx, sz = (s, 0) if dz else (0, s)
                    if abs(s) == 1 and y == y0 + 3:
                        if t.empty(x + sx, y + 1, z + sz):
                            t.clear(x + sx, y, z + sz)  # a lintel corner with no wall over it would hang in the air
                        continue
                    t.set(x + sx, y, z + sz, 'air')
    if slits:
        for i, a in enumerate(range(20, 360, 70)):
            for yy in (y0 + 4, y0 + 8):
                if yy >= y0 + height - 2:
                    continue
                x = cx + round(math.cos(math.radians(a + i * 7)) * radius)
                z = cz + round(math.sin(math.radians(a + i * 7)) * radius)
                t.set(x, yy, z, 'air')
                t.set(x, yy + 1, z, 'air')
    if lantern:
        t.lantern(cx, y0 + 1, cz)
    return inner


def square_tower(t, x0, z0, size, y0, height, palette, rnd, door='north', top_noise=3, corner=None, floor_mat=None):
    """A hollow square tower ``size`` wide (wall 1 thick) with a broken top, corner pillars and a doorway."""
    x1, z1 = x0 + size - 1, z0 + size - 1
    nz = Noise1D(rnd.randrange(1 << 30), scale=2.5)
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            edge = x in (x0, x1) or z in (z0, z1)
            if edge:
                corner_cell = x in (x0, x1) and z in (z0, z1)
                h = height if corner_cell else height - int(nz(x * 1.7 + z * 2.3) * top_noise * 2)
                for y in range(y0, y0 + max(1, h)):
                    t.set(x, y, z, mat(corner if (corner and corner_cell) else palette, x, y, z, rnd))
            else:
                if floor_mat:
                    t.set(x, y0, z, mat(floor_mat, x, y0, z, rnd))
                for y in range(y0 + 1, y0 + height):
                    t.set(x, y, z, 'air')
    if door:
        dx, dz = STEP[door]
        mx, mz = (x0 + x1) // 2, (z0 + z1) // 2
        x, z = (mx, z0 if door == 'north' else z1) if dz else (x0 if door == 'west' else x1, mz)
        for y in range(y0 + 1, y0 + 4):
            t.set(x, y, z, 'air')


# ---------------------------------------------------------------------- arches and stairs
def arch(t, x0, x1, z, y0, rise, palette, stairs_mat, depth=1, axis='x'):
    """An arch spanning x0..x1 (both pillar columns included) at z, springing from y0, ``rise`` blocks high at the
    crown, ``depth`` blocks deep along z (axis 'z': spans z0..z1 at x instead)."""
    span = x1 - x0
    half = span / 2.0
    for i in range(span + 1):
        u = abs(i - half) / half if half else 0
        curve = rise * math.sqrt(max(0.0, 1 - u * u))
        for k in range(depth):
            if axis == 'x':
                x, zz = x0 + i, z + k
            else:
                x, zz = z + k, x0 + i
            top = y0 + rise + 1
            under = y0 + int(round(curve))
            for y in range(under, top + 1):
                t.set(x, y, zz, mat(palette, x, y, zz))
            if 0 < i < span and under > y0 and stairs_mat:
                facing = ('east' if i < half else 'west') if axis == 'x' else ('south' if i < half else 'north')
                if abs(i - half) > 0.6:
                    t.stairs(x, under, zz, stairs_mat, facing, 'top')


def stair_run(t, x, y, z, direction, steps, width, stairs_mat, fill=None, up=True):
    """A flight of stairs from (x, y, z) going ``direction``; each step rises (up) or falls by one. ``width`` blocks
    wide (to the right of the direction). Fills under the steps with ``fill``."""
    dx, dz = STEP[direction]
    rx, rz = -dz, dx  # right hand
    for s in range(steps):
        sy = y + s if up else y - s
        for w in range(width):
            px, pz = x + dx * s + rx * w, z + dz * s + rz * w
            t.stairs(px, sy, pz, stairs_mat, direction if up else OPP[direction])
            if fill:
                for fy in range(0, sy):
                    if t.empty(px, fy, pz):
                        t.set(px, fy, pz, mat(fill, px, fy, pz))


# ---------------------------------------------------------------------- statues
def statue(t, x, z, y0, facing, body, trim, accent, style='knight'):
    """A guardian statue about 8 blocks tall on a 3x3 plinth two blocks high, facing ``facing``. Styles: 'knight' (sword planted
    before it), 'priest' (staff and a raised hand), 'broken' (fallen to the knees, the head beside it)."""
    fx, fz = STEP[facing]
    rx, rz = -fz, fx
    # A plinth two blocks high, 3 x 3: the legs and the planted sword stand on it (nothing hovers over a gap).
    for i in (-1, 0, 1):
        for j in (-1, 0, 1):
            t.set(x + rx * i + fx * j, y0, z + rz * i + fz * j, trim)
            t.set(x + rx * i + fx * j, y0 + 1, z + rz * i + fz * j, trim)

    def at(side, fwd, y, name, **p):
        t.set(x + rx * side + fx * fwd, y0 + y, z + rz * side + fz * fwd, name, **p)

    if style == 'broken':
        at(-1, 0, 2, body), at(1, 0, 2, body), at(0, 0, 2, body), at(0, 0, 3, body), at(0, 0, 4, body)
        at(-1, 0, 4, body), at(1, 0, 4, body), at(-1, 0, 3, body)
        at(1, -1, 1, accent), at(2, 1, 0, trim), at(2, 1, 1, body)  # the head on the ground
        return
    # legs, hips, torso
    for y in (2, 3):
        at(-1, 0, y, body)
        at(1, 0, y, body)
    for side in (-1, 0, 1):
        at(side, 0, 4, body)
    for y in (5, 6):
        for side in (-1, 0, 1):
            at(side, 0, y, body)
    at(0, 0, 5, trim)
    # shoulders and arms
    at(-2, 0, 6, body)
    at(2, 0, 6, body)
    at(0, 0, 7, accent)  # the head: ice
    at(0, 0, 8, 'polished_diorite_slab', type='bottom', waterlogged='false')
    if style == 'knight':
        at(-2, 0, 5, body)
        at(2, 0, 5, body)
        # the sword planted before it, both hands on the pommel
        at(0, 1, 5, 'chain', axis='y')
        for y in (2, 3, 4):
            at(0, 1, y, accent)
        at(-1, 1, 5, body)
        at(1, 1, 5, body)
    else:
        # a staff on its right, standing on the ground beside the plinth, a raised left hand
        at(2, 0, 5, body)
        for y in range(1, 9):
            at(3, 0, y, 'diorite_wall' if y < 8 else accent)
        at(-2, 0, 7, body)
        at(-2, 0, 8, body)


# ---------------------------------------------------------------------- rubble and decay
def rubble(t, cx, cz, y, radius, palette, rnd, density=0.35, slabs=None, stairs=None, keep=lambda x, z: True, max_h=1):
    """Low rubble around (cx, cz) on layer y (the layer above the ground): blocks, slabs and fallen stairs, at most
    ``max_h`` high, only where the cell is empty and ``keep(x, z)``."""
    for x in range(cx - radius, cx + radius + 1):
        for z in range(cz - radius, cz + radius + 1):
            if math.hypot(x - cx, z - cz) > radius or not keep(x, z) or rnd.random() > density:
                continue
            if not t.empty(x, y, z):
                continue
            r = rnd.random()
            if slabs and r < 0.45:
                t.slab(x, y, z, slabs)
            elif stairs and r < 0.7:
                t.stairs(x, y, z, stairs, rnd.choice(('north', 'south', 'east', 'west')))
            else:
                t.set(x, y, z, mat(palette, x, y, z, rnd))
                if max_h > 1 and rnd.random() < 0.3 and t.empty(x, y + 1, z):
                    t.slab(x, y + 1, z, slabs) if slabs else t.set(x, y + 1, z, mat(palette, x, y + 1, z, rnd))


def crumble(t, x0, z0, x1, z1, y_min, rnd, chance=0.3, depth=2, only=None, y_max=None):
    """Takes up to ``depth`` blocks off the top of columns in the rectangle (gravity-safe decay: from the top down, so
    nothing floats), never at or below y_min, and with y_max not above it (leave a roof whole: a hole in a row of roof
    stairs would leave the rest of the row hanging). ``only``: block names that may go (default all)."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if rnd.random() > chance:
                continue
            y = t.top(x, z) if y_max is None else min(t.top(x, z), y_max)
            for _ in range(rnd.randint(1, depth)):
                n = t.get(x, y, z)
                if y <= y_min or n is None or n == 'minecraft:air' or (only and n not in only):
                    break
                t.clear(x, y, z)
                y -= 1
    prune(t, x0, z0, x1, z1)


def prune(t, x0, z0, x1, z1):
    """Removes the blocks in the rectangle that no longer touch the bottom layer through other blocks (a lintel whose
    wall crumbled away): decay leaves nothing hanging. Blocks marked with Tpl.allow_floating stay."""
    solid = {p for p, b in t.blocks.items() if b[0] != 'minecraft:air'}
    seen = {p for p in solid if p[1] == 0}
    stack = list(seen)
    while stack:
        x, y, z = stack.pop()
        for dx, dy, dz in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
            q = (x + dx, y + dy, z + dz)
            if q in solid and q not in seen:
                seen.add(q)
                stack.append(q)
    for p in solid - seen:
        if x0 <= p[0] <= x1 and z0 <= p[2] <= z1 and p not in t.floating_ok:
            t.clear(*p)


def decay_mask(w, d, seed, scale=5.0, threshold=0.5):
    """A 2D mask (dict (x, z) -> 0..1) of smooth noise: high values mark the most ruined parts."""
    n1, n2 = Noise1D(seed, scale), Noise1D(seed + 1, scale * 0.7)
    return {(x, z): (n1(x + z * 0.37) + n2(z - x * 0.21)) / 2 for x in range(w) for z in range(d)}
