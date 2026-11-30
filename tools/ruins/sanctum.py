"""The three celestial sanctums as ruin complexes (Ruins 2.0, R-2c): sky islands over the Fallen Stars' starstone plain.

What the three share lives here: the old arena block for block, the island body (outline, rounded edge, keel, the rock
round the vault), bridges, debris islands, the arrival landing with its stair of floating stepping stones down to the plain,
the vault pieces and the build (pieces, pools, processors, the structure, the shared set). Each sanctum's script (seraph.py,
leviathan.py, herald.py) gives its own layout (the core: island outline, keel, sockets, the vault hall's place, its ruins),
its debris islands and its vault chamber, and its look. Spec docs/superpowers/specs/2026-11-29-ruins-2-design.md section 2,
the fix round's brief (scratchpad r2c_fix_brief.md, items 2, 7, 8 and the look).

Where (measured with a terrain probe, docs/ruins/RUIN-NOTES-stars.md): the Fallen Stars are a sponge of starstone about half
solid from y 15 to 184 with a cratered plain on top at 184 to 193, holes through it to the void here and there. The sanctums
float over the plain at their fixed_y; every underside keeps at least 8 blocks over the plain's highest point (PLAIN_TOP).
"""
import json
import math
import os
import random
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.dirname(HERE))

import checks  # noqa: E402
import data as D  # noqa: E402
import shapes as S  # noqa: E402
import starlib as L  # noqa: E402
from tpl import NS, Tpl  # noqa: E402
import make_star_structures  # noqa: E402
import tpl  # noqa: E402

tpl.use_mod_full_blocks()  # starstone and the gate frame are full blocks (walls connect to them)

FIGHT = 13.5    # the old sanctum's floor (radius 13): the fight floor
RING_R = 17.5   # the fight ring: nothing over 1 block high inside this
PLAIN_TOP = 195  # the plain's highest top (193) and a crystal on it: undersides keep 8 clear over this
GAP = 8
STAIR_FOOT = 183  # the stair's lowest stone: under the plain's lowest top (184), so its foot always meets the plain
VAULT_FLOOR = 17  # the vault's rooms lie this far under the hall's floor (frost's spiral goes 16 down)
VAULT_ROCK = 20   # the island's depth under the vault (its rooms, a floor and rock under them)

# Sockets
GATE, BRIDGE_IN, BRIDGE_OUT, ISLE_IN = 'ruin/gate', 'ruin/bridge', 'ruin/bridge_end', 'ruin/isle'
HALL_SOCKET, HALL_BASE = 'ruin/hall_socket', 'ruin/hall_base'
STAIR_SOCKET, STAIR_TOP = 'ruin/stair_socket', 'ruin/stair_top'
DOWN, TOP, OUT, IN = L.DOWN, L.TOP, L.OUT, L.IN

# The sanctums share one structure set (they float in the same band over the plain: three sets would put two complexes into
# each other about half the time, and exclusion zones cannot cover all three pairs without a cycle). Spacing 11, separation 7:
# starts at least 8 chunks (128 blocks) apart, each sanctum about as frequent as before (1 in 363 chunks; before 1 in 324).
SET_ID = 'fallen_sanctums'
SANCTUMS = ('seraph_sanctum', 'leviathan_sanctum', 'herald_sanctum')
SET_SPACING, SET_SEPARATION, SET_SALT = 11, 7, 715263104


class Theme:
    """What one sanctum looks like and holds. Fields set by the ruin's script."""

    def __init__(self, **kw):
        self.__dict__.update(kw)


# ====================================================================== frames: where the vault goes under its hall
def rot(top, dx, dz):
    """A vector in the vault hall's own frame turned into its parent's: the hall attaches with a vertical joint whose top
    points to ``top`` (the hall's north goes there)."""
    return {'north': (dx, dz), 'west': (dz, -dx), 'south': (-dx, -dz), 'east': (-dz, dx)}[top]


def hall_cells(socket, top):
    """The parent's cells the 11 x 11 hall covers (its base socket at hall (5, 7) sits on ``socket``)."""
    out = set()
    for x in range(11):
        for z in range(11):
            dx, dz = rot(top, x - 5, z - 7)
            out.add((socket[0] + dx, socket[1] + dz))
    return out


def vault_cells(socket, top, exit_side, rooms):
    """The parent's cells the vault covers under a hall at ``socket`` turned to ``top``: frost's spiral under the hall,
    the antechamber beside it (its body to the hall's west), then a room through the antechamber's ``exit_side`` door
    ('south': further west in the hall's frame; 'east': to the hall's south), each of ``rooms`` [(w, d)] in turn."""
    cells = {(x, z) for x in range(2, 9) for z in range(3, 10)}  # the spiral
    cells |= {(x, z) for x in range(-9, 2) for z in range(1, 12)}  # the antechamber
    for (w, d) in rooms:
        if exit_side == 'south':
            cells |= {(x, z) for x in range(-9 - d, -9) for z in range(6 - w // 2, 6 - w // 2 + w)}
        else:
            cells |= {(x, z) for x in range(-4 - w // 2, -4 - w // 2 + w) for z in range(12, 12 + d)}
    out = set()
    for (x, z) in cells:
        dx, dz = rot(top, x - 5, z - 7)
        out.add((socket[0] + dx, socket[1] + dz))
    return out


def grow(cells, k):
    """The cells within k (Chebyshev) of a set of cells."""
    out = set()
    for (x, z) in cells:
        for dx in range(-k, k + 1):
            for dz in range(-k, k + 1):
                out.add((x + dx, z + dz))
    return out


# ====================================================================== the island body
def profile(e, deep, steep=3.5):
    """The depth under a column ``e`` blocks inside the outline, ``deep`` its depth away from the edge: rounded off toward
    the edge (a smooth steep slope, no cut face), never under 1."""
    return max(1.0, min(deep, 1.2 + steep * e + 0.35 * e * e))


def fill_island(t, floor_y, inside, depth, rnd, top, ore=0.025, accent=None, accent_share=0.0):
    """The island: every column whose ``inside(x, z)`` (blocks inside the outline) is over 0 gets its floor (``top(x, z, e)``
    where the template has nothing there yet) and its body down to ``depth(x, z, e)`` under the floor (starstone, some
    stardust ore and ``accent``); everything outside the outline is cleared (the void)."""
    deepest = None
    for x in range(t.w):
        for z in range(t.d):
            e = inside(x, z)
            if e <= 0:
                for y in range(t.h):
                    if t.get(x, y, z) is not None:
                        t.clear(x, y, z)
                continue
            if t.empty(x, floor_y, z):
                t.set(x, floor_y, z, top(x, z, e))
            bottom = floor_y - int(round(depth(x, z, e)))
            for y in range(max(0, bottom), floor_y):
                if t.get(x, y, z) is None:
                    v = rnd.random()
                    t.set(x, y, z, L.STARDUST_ORE if v < ore else (accent if accent and v < ore + accent_share else L.STARSTONE))
            if deepest is None or bottom < deepest[0]:
                deepest = (bottom, x, z)
    if deepest is not None and deepest[0] > 0:  # the bottom layer must hold something: the deepest point hangs down to it
        for y in range(0, deepest[0]):
            t.set(deepest[1], y, deepest[2], L.STARSTONE)


def hanging_crystals(t, seed, every=23):
    """Star crystals growing down from the island's underside (decor)."""
    for (x, y, z), b in sorted(t.blocks.items()):
        if y == 0 or b[0] != L.STARSTONE or t.get(x, y - 1, z) is not None:
            continue
        if hash((x, z, seed)) % every == 0:
            L.crystal(t, x, y - 1, z, 'down')


def keel_map(w, d, cells, deep=VAULT_ROCK + 2, falloff=1.6):
    """A keel of rock round the vault: ``deep`` under the vault's cells and the 2 round them, thinning by ``falloff`` per
    block away from them (a smooth lump under the island, no cut face). {(x, z): depth} over a w x d template."""
    core = grow(cells, 2)
    rim = [(a, b) for (a, b) in core if any((a + i, b + j) not in core for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1)))]
    reach = deep / falloff
    xs, zs = [a for a, _ in core], [b for _, b in core]
    out = {}
    for x in range(w):
        for z in range(d):
            if (x, z) in core:
                out[(x, z)] = deep
            elif min(xs) - reach <= x <= max(xs) + reach and min(zs) - reach <= z <= max(zs) + reach:
                out[(x, z)] = max(0.0, deep - falloff * min(math.hypot(x - a, z - b) for (a, b) in rim))
            else:
                out[(x, z)] = 0.0
    return out


def fit_hall(inside, depth_ok, sockets, tops, exit_side, rooms, avoid=lambda x, z: False, prefer=lambda s, top: 0):
    """The first (by ``prefer``, lowest first) hall socket and turn among ``sockets`` x ``tops`` whose hall stands on the
    island (and off ``avoid``) and whose vault, with 2 round it, lies at least 4.3 inside the outline. (socket, top, cells)."""
    best = None
    for s in sockets:
        for top in tops:
            hall = hall_cells(s, top)
            if any(inside(x, z) <= 0.5 or avoid(x, z) for (x, z) in hall):
                continue
            cells = vault_cells(s, top, exit_side, rooms)
            if any(inside(x, z) < 4.3 for (x, z) in grow(cells, 2)):  # 4.3 in: the rounded edge is VAULT_ROCK deep there
                continue
            score = prefer(s, top)
            if best is None or score < best[0]:
                best = (score, s, top, cells)
    assert best is not None, 'no place for the vault hall'
    return best[1], best[2], best[3]


def check_vault_fits(name, inside, cells, hall, floor_y, depth):
    """The vault's rock and the hall's floor (a build-time check: the vault must stay in the island's rock): every vault cell
    and the 2 round it at least 4 inside the outline and VAULT_ROCK deep, every hall cell on the island."""
    for (x, z) in grow(cells, 2):
        e = inside(x, z)
        assert e >= 3.5, '%s: the vault at %d %d lies %.1f inside the outline (4 wanted)' % (name, x, z, e)
        assert depth(x, z, e) >= VAULT_ROCK - 0.01, '%s: the island is %.1f deep over the vault at %d %d' % (name, depth(x, z, e), x, z)
        assert floor_y - VAULT_ROCK >= 0, name
    for (x, z) in hall:
        assert inside(x, z) > 0.5, '%s: the hall at %d %d stands off the island' % (name, x, z)


# ====================================================================== the old arena
def old_sanctum(t, th, c, gl):
    """The old sanctum's floor disc, pillars, dais and altar, block for block, centred on (c, c), its floor at gl (its
    cone under the floor is not copied: the island under it is bigger and deeper)."""
    b, fy, size, oc, R = make_star_structures.sanctum_blocks(th.altar, th.old_theme, th.old_salt)
    for (x, y, z), idx in b.blocks.items():
        if y < fy:
            continue
        e = b.palette[idx]
        t.set(x + c - oc, y - fy + gl, z + c - oc, e['Name'], **e.get('Properties', {}))


def fight_ring(t, th, c, gl, rnd, keep=lambda x, z: True, decor=12):
    """The fight ring (FIGHT < r <= RING_R) paved with the theme's ring floor, air over it, and a little decor 1 high at most."""
    for x in range(t.w):
        for z in range(t.d):
            d = math.hypot(x - c, z - c)
            if FIGHT < d <= RING_R + 0.5 and keep(x, z):
                t.set(x, gl, z, S.mat(th.ring_floor, x, gl, z))
                for y in range(gl + 1, gl + 8):
                    t.set(x, y, z, 'air')
    for i in range(decor):
        a = rnd.uniform(0, 360)
        r = rnd.uniform(FIGHT + 1, RING_R)
        x, z = round(c + math.cos(math.radians(a)) * r), round(c + math.sin(math.radians(a)) * r)
        if not keep(x, z) or not t.is_air(x, gl + 1, z) or not t.solid(x, gl, z):
            continue
        k = rnd.random()
        if k < 0.35:
            L.crystal(t, x, gl + 1, z)
        elif k < 0.75:
            t.slab(x, gl + 1, z, th.slab)
        else:
            t.set(x, gl + 1, z, 'end_rod', facing='up')


def paved(t, x, z, y, mat, clear=4):
    """A paving block with air over it (an avenue, a landing)."""
    t.set(x, y, z, S.mat(mat, x, y, z))
    for k in range(1, clear + 1):
        if t.get(x, y + k, z) is None or not t.solid(x, y + k, z):
            t.set(x, y + k, z, 'air')


# ====================================================================== bridges (rigid, over the void)
def bridge(th, seed, length, gap=None, exit_pool=None, sway=0, bare=0):
    """A broken bridge running north from its entry (south end, its deck at y = 1, a spine under it at y = 0) to its exit:
    a deck 3 wide with crumbling railings and missing slabs, posts with lights. ``gap``: (from, to) z rows with no deck (a
    jump of one or two blocks); ``sway``: its middle bends this far aside; ``bare``: the rows next to the entry carry no
    railing or post (the leviathan's: they lie in its fight ring, where nothing may stand over 1 high)."""
    rnd = random.Random(seed)
    t = Tpl(7, 5, length)
    t.over_void = True
    for z in range(length):
        cx = 3 + (round(sway * math.sin(math.pi * z / max(1, length - 1))) if sway else 0)
        if gap and gap[0] <= z <= gap[1]:
            continue
        end = z < 2 or z > length - 3
        t.set(cx, 0, z, S.mat(th.bridge_spine, cx, 0, z))
        for x in (cx - 1, cx, cx + 1):
            if x != cx and not end and rnd.random() < 0.1:
                continue  # a missing slab (the spine under the middle stays)
            t.set(x, 1, z, S.mat(th.bridge_deck, x, 1, z))
            t.set(x, 2, z, 'air')
            t.set(x, 3, z, 'air')
        if z >= length - bare:
            continue
        for side in (-2, 2):
            x = cx + side
            if rnd.random() < 0.55 and t.get(cx + (1 if side > 0 else -1), 1, z) is not None:
                t.set(x, 1, z, S.mat(th.bridge_deck, x, 1, z))
                if z % 4 == 0:
                    t.set(x, 2, z, th.post)
                    if rnd.random() < 0.6:
                        t.set(x, 3, z, th.post_top, **th.post_top_props)
                elif rnd.random() < 0.6:
                    t.set(x, 2, z, th.rail)
    t.jigsaw(3, 1, 0, 'north_up', BRIDGE_OUT, ISLE_IN, exit_pool, th.socket_block)
    t.jigsaw(3, 1, length - 1, 'south_up', BRIDGE_IN, GATE, 'minecraft:empty', th.socket_block)
    return t


# ====================================================================== debris islands (rigid, over the void)
def isle_base(th, r, floor, rnd, depth=None, floor_mat=None, exits=()):
    """A debris island: a template (2r + 1) wide, its floor at layer ``floor`` (the entry socket's layer), its outline a
    ragged disc of radius about r round the middle, reaching the north side at the entry and any side in ``exits``; its
    underside up to ``floor`` deep, rounded. Returns (template, edge)."""
    w = 2 * r + 1
    t = Tpl(w, floor + 18, w)
    t.over_void = True
    cx = cz = r
    n = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=12)
    reach = {'north': lambda x, z: abs(x - cx) <= 2 and z <= cz, 'south': lambda x, z: abs(x - cx) <= 2 and z >= cz,
             'east': lambda x, z: abs(z - cz) <= 2 and x >= cx, 'west': lambda x, z: abs(z - cz) <= 2 and x <= cx}

    def edge(x, z):
        a = math.degrees(math.atan2(z - cz, x - cx)) % 360
        e = r - 1.6 + 1.6 * n(a / 30.0)
        for side in ('north',) + tuple(exits):
            if reach[side](x, z):
                e = max(e, math.hypot(x - cx, z - cz) + 0.5)
        return e
    dep = depth or (lambda d, e: max(1.0, min(floor, 1 + 2.2 * (e - d)) * (1 - 0.35 * (d / max(e, 1)) ** 2)))
    for x in range(w):
        for z in range(w):
            d, e = math.hypot(x - cx, z - cz), edge(x, z)
            if d > e:
                continue
            t.set(x, floor, z, S.mat(floor_mat or th.isle_floor, x, floor, z) if d < e - 1.5 else S.mat(th.edge_floor, x, floor, z))
            bottom = floor - max(1, int(round(dep(d, e) + rnd.uniform(-0.6, 0.6))))
            for y in range(max(0, bottom), floor):
                t.set(x, y, z, L.STARDUST_ORE if rnd.random() < 0.03 else L.STARSTONE)
    if not any(y == 0 for (_, y, _) in t.blocks):  # the bottom layer must hold something: the deepest point
        for y in range(0, floor):
            t.set(cx, y, cz, L.STARSTONE)
    return t, edge


def clear_over(t, floor, k=4):
    """Air over the island's floor (nothing of the void's neighbours grows into the landing)."""
    for x in range(t.w):
        for z in range(t.d):
            if t.get(x, floor, z) is not None:
                for y in range(floor + 1, min(t.h, floor + 1 + k)):
                    if t.get(x, y, z) is None:
                        t.set(x, y, z, 'air')


def isle_entry(t, floor, th):
    t.jigsaw(t.w // 2, floor, 0, 'north_up', ISLE_IN, BRIDGE_OUT, 'minecraft:empty', th.socket_block)


def isle_exit(t, floor, th, side, pool):
    """A second socket on the island's ``side`` (east, south or west) leading on over a bridge from ``pool``."""
    x, z = {'east': (t.w - 1, t.d // 2), 'south': (t.w // 2, t.d - 1), 'west': (0, t.d // 2)}[side]
    t.jigsaw(x, floor, z, side + '_up', GATE, BRIDGE_IN, pool, th.socket_block)


def isle_fragment(th, variant):
    """A debris island with a fallen star fragment in its crater."""
    rnd = random.Random(th.seed + 2000 + variant)
    r, floor = (7, 8) if variant == 0 else (6, 7)
    t, edge = isle_base(th, r, floor, rnd)
    clear_over(t, floor, 3)
    L.crater(t, r, r + 1, floor, 3.0 if variant == 0 else 2.5, rnd, th.rubble, th.scorch, depth=2, size=2 if variant == 0 else 1,
             keep=lambda x, z: t.get(x, floor, z) is not None and math.hypot(x - r, z - r) < edge(x, z) - 1)
    th.isle_decor(t, floor, rnd, 'fragment', variant)
    isle_entry(t, floor, th)
    return t


def isle_shrine(th, variant, islet_pool=None):
    """A debris island with a small shrine of the theme; with ``islet_pool`` a second socket (east) to an islet."""
    rnd = random.Random(th.seed + 3000 + variant)
    r, floor = 8, 9
    t, edge = isle_base(th, r, floor, rnd, exits=('east',) if islet_pool else ())
    clear_over(t, floor, 2)
    th.shrine(t, floor, rnd, variant)
    if islet_pool:
        for x in range(r + 3, t.w):
            for z in (r - 1, r, r + 1):
                paved(t, x, z, floor, th.isle_floor, 3)
                t.set(x, floor - 1, z, L.STARSTONE)
        isle_exit(t, floor, th, 'east', islet_pool)
    isle_entry(t, floor, th)
    return t


def isle_arrival(th, variant):
    """The arrival landing at the approach's end: a paved platform with the theme's beacons, and on its far side the head
    of the stair down to the plain (its socket at the island's south edge, the stair's top stone level with the floor)."""
    rnd = random.Random(th.seed + 4000 + variant)
    r, floor = 7, 7
    t, edge = isle_base(th, r, floor, rnd, exits=('south',))
    clear_over(t, floor, 3)
    for x in range(t.w):
        for z in range(t.d):
            if t.get(x, floor, z) is not None and (math.hypot(x - r, z - r) < 4.5 or (abs(x - r) <= 1 and z > r)):
                t.set(x, floor, z, S.mat(th.paving, x, floor, z))
    th.arrival(t, floor, rnd, variant)
    for z in range(r + 1, t.d):  # the way to the stair's head stays open
        for x in (r - 1, r, r + 1):
            for y in range(floor + 1, floor + 4):
                if t.get(x, y, z) is not None and t.get(x, y, z) != 'minecraft:air':
                    t.set(x, y, z, 'air')
    t.jigsaw(r, floor, t.d - 1, 'south_up', STAIR_SOCKET, STAIR_TOP, th.pool('stair'), th.socket_block)
    isle_entry(t, floor, th)
    return t


def islet(th, variant):
    """A small islet: a lump of starstone with a fragment on it."""
    rnd = random.Random(th.seed + 5000 + variant)
    r, floor = 4, 5
    t, edge = isle_base(th, r, floor, rnd)
    L.fragment(t, r, r + 1, floor + 1, rnd, size=1)
    isle_entry(t, floor, th)
    return t


# ====================================================================== the stair down to the plain
def ring4(cx, cz, r):
    """A 4-connected ring of cells round (cx, cz) at radius r, clockwise from north, closed (no cell twice)."""
    pts = []
    for k in range(1440):
        a = -math.pi / 2 + 2 * math.pi * k / 1440
        p = (round(cx + r * math.cos(a)), round(cz + r * math.sin(a)))
        if not pts or p != pts[-1]:
            if pts and p[0] != pts[-1][0] and p[1] != pts[-1][1]:
                pts.append((p[0], pts[-1][1]))
            pts.append(p)
    while pts[-1] == pts[0] or pts[-1] in pts[:-1]:
        pts.pop()
    if pts[-1][0] != pts[0][0] and pts[-1][1] != pts[0][1]:
        pts.append((pts[0][0], pts[-1][1]))
    for a, b in zip(pts, pts[1:] + pts[:1]):
        assert abs(a[0] - b[0]) + abs(a[1] - b[1]) == 1, (a, b)
    return pts


STAIR_R = 6     # the spiral's radius (the stair template is 2 R + 1 wide)


def stair_path(height):
    """The stair's stones from its head (index 0, at the top layer, the template's north edge) down to its foot (layer 0):
    every 2nd cell of a 4-connected ring, each stone one lower than the one before (a jump of 1 up with one block between at
    most), every 7th a landing level with the last one, three cells on (a jump of 2 at most). [(x, y, z)]."""
    ring = ring4(STAIR_R, STAIR_R, STAIR_R)
    out, i, y, k = [], 0, height - 1, 0
    while True:
        x, z = ring[i % len(ring)]
        out.append((x, y, z))
        if y == 0:
            return out
        k += 1
        if k % 7 == 0:
            i += 3
        else:
            i += 2
            y -= 1


def stair(th, height):
    """The stair from the arrival landing down to the plain: a broken spiral of floating stepping stones (the theme's
    stone, a light block every 4th, a lantern under some), nothing else: structure void all round, so where its foot lies in
    the plain it only swaps those stones in, and no foundation (it hangs from nothing)."""
    w = 2 * STAIR_R + 1
    t = Tpl(w, height, w)
    t.over_void = True
    path = stair_path(height)
    for n, (x, y, z) in enumerate(path):
        light = n % 4 == 2
        t.set(x, y, z, th.stair_light if light else S.mat(th.stair_stone, x, y, z))
        t.allow_floating(x, y, z)
        if not light and n % 4 == 0 and y > 1 and n > 0:
            t.lantern(x, y - 1, z, hanging=True, soul=th.stair_soul)
            t.allow_floating(x, y - 1, z)
    x0, y0, z0 = path[0]
    assert (x0, z0) == (STAIR_R, 0) and y0 == height - 1, path[0]
    t.jigsaw(x0, y0, z0, 'north_up', STAIR_TOP, STAIR_SOCKET, 'minecraft:empty', th.stair_head)
    return t


# ====================================================================== the vault
def vault_hall(th, variant):
    """The hall over the vault: 11 x 11, its floor its bottom layer (it stands on the island's floor, a step up), the stair
    well over the spiral's first steps; attached to its island by a socket under its middle."""
    rnd = random.Random(th.seed + 6000 + variant)
    t = Tpl(11, 11, 11)
    for x in range(11):
        for z in range(11):
            t.set(x, 0, z, S.mat(th.paving if variant == 0 else th.vault_floor, x, 0, z))
            for y in range(1, 10):
                t.set(x, y, z, 'air')
    th.hall_walls(t, rnd, variant)
    for y in range(1, 4):  # the doorway (north)
        for x in (4, 5, 6):
            t.set(x, y, 0, 'air')
    for x in (3, 4, 5):  # the stair well: open over the first steps (the shaft lies under x 2..8, z 3..9)
        t.set(x, 0, 4, 'air')
    for x in range(2, 7):
        t.set(x, 1, 5, th.rail)
    for (x, z) in ((6, 4), (6, 3), (4, 3), (5, 3)):
        t.set(x, 1, z, th.rail)
    t.set(2, 1, 5, th.post)
    t.set(6, 1, 3, th.post)
    t.set(2, 2, 5, th.post_top, **th.post_top_props)
    t.set(6, 2, 3, th.post_top, **th.post_top_props)
    t.jigsaw(4, 0, 4, 'down_north', DOWN, TOP, th.pool('vault_stairs'), 'minecraft:air')
    t.jigsaw(5, 0, 7, 'down_north', HALL_BASE, HALL_SOCKET, 'minecraft:empty', th.socket_block)
    th.hall_decor(t, rnd, variant)
    S.prune(t, 0, 0, 10, 10)  # a lintel over the doorway with no wall left beside it
    return t


def stairs(th):
    return L.vault_stairs(th.pool('vault_entry'), th.vault_wall, th.vault_pillar, th.vault_floor_block, th.vault_stairs_mat)


def ante(th, variant):
    """The antechamber: chest, the tablet naming the stardust, a guardian; its exit on the theme's side (``vault_exit``)."""
    t = L.room(11, 7, 11, [(th.vault_exit, th.pool('vault_rooms'))], th.vault_floor, th.vault_wall, th.vault_ceiling)
    for (x, z) in ((2, 2), (8, 2), (2, 8), (8, 8)):
        for y in range(1, 6):
            t.set(x, y, z, th.vault_column if y < 5 else th.vault_ceiling_block)
    t.set(5, 5, 5, 'end_rod', facing='down')
    if th.vault_exit == 'south':
        t.tablet(9, 1, 5 + (variant * 2 - 1), 'west', th.lore('sigil'))
        t.chest(1, 1, 5, 'east', th.loot)
        t.guardian(5, 1, 7 - variant * 4, th.guardian)
    else:
        t.tablet(5 - variant, 1, 9, 'north', th.lore('sigil'))
        t.chest(1, 1, 8 - variant * 5, 'east', th.loot)
        t.guardian(3, 1, 5, th.guardian)
    return t


def treasury(th):
    t = L.room(11, 7, 11, [], th.vault_floor, th.vault_wall, th.vault_ceiling)
    for (x, z) in ((3, 3), (7, 3), (3, 7), (7, 7)):
        for y in range(1, 6):
            t.set(x, y, z, th.vault_column if y < 5 else th.vault_ceiling_block)
    t.chest(5, 1, 9, 'north', th.loot)
    t.chest(1, 1, 5, 'east', th.loot)
    t.tablet(9, 1, 5, 'west', th.lore('keepers'))
    t.set(5, 5, 5, 'end_rod', facing='down')
    t.guardian(4, 1, 5, th.guardian)
    t.guardian(6, 1, 6, th.guardian)
    return t


def vault_cap(th):
    return L.cap([th.vault_floor_block, th.vault_ceiling_block, L.STARSTONE])


TREASURY = (11, 11)


# ====================================================================== processors, pools, structure
def build(th):
    """Writes every piece, pool, processor list, the structure, the shared set and the tags of one sanctum, and checks them.
    The theme's ``layout(th, save, pool)`` writes its core, bridges and debris islands and their pools."""
    P = 'ruins/%s/' % th.key
    th.pool = lambda name: NS + ':' + P + name
    th.lore = lambda name: '%s/%s' % (th.sid, name)
    counts = {}

    def save(t, name):
        counts[name] = t.write(P + name)

    # No foundation anywhere: every piece hangs over the void or lies inside an island (RUIN-GUIDE "The End and the void").
    procs = {'island': P + 'island', 'ruin': P + 'ruin', 'vault': P + 'vault', None: None}
    D.processor_list(P + 'island', [D.rules(*[D.rule(a, b, p) for (a, b, p) in th.weathering])])
    D.processor_list(P + 'ruin', [D.rules(*[D.rule(a, b, p) for (a, b, p) in th.weathering]), D.block_rot(0.9, '#' + NS + ':ruin_fragile')])
    D.processor_list(P + 'vault', [D.rules(*[D.rule(a, b, p) for (a, b, p) in th.vault_weathering])])

    def pool(name, entries, fallback=None):
        """A pool of [(template, weight, processor kind)] ('island', 'ruin', 'vault' or None)."""
        if fallback:
            D.pool(P + name, [D.element(P + n, w, procs[k]) if procs[k] else D.element(P + n, w) for n, w, k in entries], fallback=P + fallback)
        else:
            D.pool(P + name, [D.element(P + n, w, procs[k]) if procs[k] else D.element(P + n, w) for n, w, k in entries])

    th.layout(th, save, pool)
    for v in range(2):
        save(isle_arrival(th, v), 'isle_arrival_%s' % 'ab'[v])
        save(vault_hall(th, v), 'vault_hall_%s' % 'ab'[v])
        save(ante(th, v), 'vault_ante_%s' % 'ab'[v])
    stair_h = th.fixed_y - STAIR_FOOT + 1
    save(stair(th, stair_h), 'stair_a')
    save(stairs(th), 'vault_stairs')
    save(treasury(th), 'vault_treasury')
    save(th.chamber(th), 'vault_' + th.chamber_name)
    save(vault_cap(th), 'vault_cap')
    pool('arrival', [('isle_arrival_a', 1, 'island'), ('isle_arrival_b', 1, 'island')])
    pool('stair', [('stair_a', 1, None)])
    pool('vault_hall', [('vault_hall_a', 1, 'ruin'), ('vault_hall_b', 1, 'ruin')])
    pool('vault_stairs', [('vault_stairs', 1, 'vault')])
    pool('vault_entry', [('vault_ante_a', 1, 'vault'), ('vault_ante_b', 1, 'vault')], fallback='vault_caps')
    pool('vault_rooms', [('vault_treasury', 1, 'vault'), ('vault_' + th.chamber_name, 1, 'vault')], fallback='vault_caps')
    pool('vault_caps', [('vault_cap', 1, 'vault')])

    # fixed_y over the plain (no terrain to sample, only the biome); no skirt (starstone is no skirt ground). The pieces reach
    # th.reach from the core's middle at most (the stair at the far end of the approach): max_distance_from_center, within 128.
    path = D.ruin_structure(th.sid, P + 'core', size=th.size, max_distance=th.reach, terrain='none', ground_level=th.GL, site={
        'search_radius': 0, 'search_step': 8, 'core_radius': 24, 'sample_step': 8, 'outer_radius': 24, 'water': 'any',
        'biome_share': 0.5, 'fixed_y': th.fixed_y})
    # sky_island (ruins.RuinStructure): the core's underside hangs by design (RuinAudit leaves it out), and the GameTests
    # place the sanctum at its fixed_y
    with open(path, encoding='utf-8') as f:
        obj = json.load(f)
    obj['sky_island'] = True
    D.dump('worldgen/structure/' + th.sid, obj)
    sanctum_set()
    D.tags(th.sid, ['%s:fallen_stars' % NS])
    print('%s ruin: %d templates, %d blocks' % (th.sid, len(counts), sum(counts.values())))
    for k, v in counts.items():
        print('  %-24s %6d' % (k, v))
    checks.run()


def sanctum_set():
    """The sanctums' one structure set (each sanctum's script writes the same file)."""
    D.dump('worldgen/structure_set/' + SET_ID, {'structures': [{'structure': NS + ':' + s, 'weight': 1} for s in SANCTUMS],
                                                'placement': {'type': 'minecraft:random_spread', 'spacing': SET_SPACING,
                                                              'separation': SET_SEPARATION, 'salt': SET_SALT}})
