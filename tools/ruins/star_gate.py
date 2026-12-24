"""The star gate as a ruin complex (Ruins 2.0, R-2c): a fallen observatory round the gate to the Fallen Stars, on an island of
the outer End (spec docs/superpowers/specs/2026-11-29-ruins-2-design.md, RUIN-GUIDE "The End and the void").

Layout (top view, the core 55 x 55 centred on the gate's pedestal, its ground an irregular disc of radius about 23..26):
  * the gate plaza: the old star gate's disc, gate, frame pillars, pedestal and purpur pillars, block for block, its gate
    centre 5 blocks north of the pedestal (the pedestal faces it: a dragon head, then the Imperial Seal, turn the 3 x 3
    floor five blocks in front of it, one lower, into the portal; StarGatePedestalBlock);
  * the observatory: two great arcs of star metal (verdigris copper) cross over the gate, one whole, one broken off over
    the pedestal, its fallen half in the forecourt; a low broken ring wall with four gaps; fallen star fragments in craters
    round the plaza (never on it), a fallen telescope or an orrery's broken rings;
  * gaps: north -> the vault wing (a path, then the archive with the vault's stairwell), south -> the approach (a path,
    then the arrival arch), east and west -> wings (a path, then an observatory tower or a star chart house);
  * the vault: under the archive a stair goes down 16 blocks into an antechamber (chest, the tablet naming the Imperial
    Seal, a guardian), then a corridor and one or two chambers (the treasury, the star archive).

The whole complex stays within about 44 blocks of the pedestal (the capital's exclusion zone keeps the two 96 blocks apart
beyond their search radii: RUIN-GUIDE "Overlap and spacing"). Every core, path, building and chamber comes in 2-3 variants.
Run: python tools/ruins/star_gate.py
"""
import math
import os
import random
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.dirname(HERE))

import checks  # noqa: E402
import data as D  # noqa: E402
import nbt  # noqa: E402
import shapes as S  # noqa: E402
import starlib as L  # noqa: E402
from tpl import NS, Tpl  # noqa: E402
import make_star_structures  # noqa: E402
import tpl  # noqa: E402

tpl.use_mod_full_blocks()  # starstone and the gate frame are full blocks (walls connect to them)

SID = 'star_gate'
P = 'ruins/star_gate/'
LOOT = NS + ':chests/ruins/star_gate_vault'
BIOMES = ['minecraft:end_highlands', 'minecraft:end_midlands']

# ---------------------------------------------------------------------- materials
# No bare end stone on any surface of the ruin: chorus (a feature placed after structures) grows on end stone, and grew
# against the walls and out of the paths in the first tour. End stone only under the floor.
BRICK = S.mix(('end_stone_bricks', 10), ('purpur_block', 2))
PURPUR = S.mix(('purpur_block', 8), ('purpur_pillar', 1), ('end_stone_bricks', 2))
# Floors (R-2c second fix round: obsidian, blackstone and starstone in them read as black holes in End light): end stone
# bricks with a few purpur accents, worn at 4 to 8 % into end stone brick slabs and purpur pillars. Obsidian stays only in
# deliberate courses (the ring wall's foot, plinths, the chart house's pattern is purpur now).
PAVING = S.mix(('end_stone_bricks', 92), ('purpur_block', 4), ('end_stone_brick_slab', 2), ('purpur_pillar', 2))
RING = S.mix(('end_stone_bricks', 90), ('purpur_block', 5), ('end_stone_brick_slab', 3), ('purpur_pillar', 2))
EDGE = S.mix(('end_stone_bricks', 88), ('purpur_block', 4), ('end_stone_brick_slab', 6), ('purpur_pillar', 2))
RUBBLE = S.mix(('end_stone_bricks', 6), ('purpur_block', 3), ('purpur_pillar', 1))
BORDER = S.mix(('end_stone_bricks', 93), ('end_stone_brick_slab', 4), ('purpur_block', 3))  # the worn band round paths and buildings
METAL = S.mix(('waxed_oxidized_cut_copper', 8), ('waxed_weathered_cut_copper', 3), ('waxed_oxidized_copper', 2))
SCORCH = S.mix(('blackstone', 4), ('obsidian', 3), ('basalt', 2), (L.STARSTONE, 2))
VAULT_FLOOR = S.mix(('purpur_block', 5), ('end_stone_bricks', 4), ('purpur_pillar', 1))
VAULT_WALL = S.mix(('end_stone_bricks', 8), ('purpur_block', 3), ('obsidian', 1), (L.STAR_BRICKS, 1))

GATE, PATH, PATH_END, DOOR = L.GATE, L.PATH, L.PATH_END, L.DOOR
DOWN, TOP, OUT, IN = L.DOWN, L.TOP, L.OUT, L.IN


# The compact gate's site (R-2c fix round, measured: docs/ruins/RUIN-NOTES-stars.md): the island solid under its whole
# footprint (20 round the pedestal, min_solid 1.0: nothing hangs over the void), searched 24 round the cell's middle.
COMPACT_SITE = {'search_radius': 24, 'search_step': 8, 'core_radius': 20, 'sample_step': 4, 'max_spread': 7, 'outer_radius': 28,
                'max_outer_rise': 9, 'max_outer_drop': 8, 'water': 'any', 'biome_share': 0.7, 'min_y': 40,
                'void': {'mode': 'ignore', 'depth': 24, 'min_solid': 1.0}}


# The medium gate's site (R-2c second fix round): its slim archive's far corners reach 38 from the pedestal; the island
# solid out to 38 (min_solid 1.0), searched 16 round the cell's middle; the compact gate's spread, rise and drop.
MEDIUM_SITE = {'search_radius': 16, 'search_step': 8, 'core_radius': 38, 'sample_step': 5, 'max_spread': 7, 'outer_radius': 46,
               'max_outer_rise': 9, 'max_outer_drop': 8, 'water': 'any', 'biome_share': 0.7, 'min_y': 40,
               'void': {'mode': 'ignore', 'depth': 24, 'min_solid': 1.0}}
MEDIUM_SID = 'star_gate_medium'
# Every gate keeps 4 chunks off a vanilla end city cell whose biome takes one (R-2a's avoid, the merge's decision): the
# set's one exclusion zone is the capital's, and end cities share the gates' biomes (2 of 110 gates touched one).
END_CITIES = [('minecraft:end_cities', 4)]
MW = 47            # the medium core: the main core cut to 47 x 47 round the pedestal (its ring wall ends at 23)
MC = MW // 2


def pool_id(name):
    return NS + ':' + P + name


# ====================================================================== the core
W = 55          # the core template is W x W: room for an irregular edge (no square outline)
C = 27          # its centre: the pedestal (the arena's "altar": the gate is measured from it)
GL = 2          # the floor layer (ground_level): two layers of end stone under it, room for the craters' bowls
H = GL + 24
GX, GZ = C, C - 5   # the gate's centre: five blocks north of the pedestal, which faces it
PLAZA = 12.4    # the old disc's radius round the gate
WALL_IN, WALL_OUT = 21.5, 23.0
GATE_HALF = 9.0
AXES = {'east': 0, 'south': 90, 'west': 180, 'north': 270}


def dist(x, z):
    return math.hypot(x - C, z - C)


def dgate(x, z):
    return math.hypot(x - GX, z - GZ)


def on_avenue(x, z, half=2):
    """In one of the four paved avenues from the plaza out through the gaps."""
    return dgate(x, z) > PLAZA and (abs(x - C) <= half or abs(z - C) <= half)


def old_gate(t):
    """The old star gate's disc, gate, frame pillars, pedestal and pillars, block for block (its floor to y = GL)."""
    b, fy, size, c = make_star_structures.star_gate_blocks()
    for (x, y, z), idx in b.blocks.items():
        if y < fy:
            continue  # its end stone cone: the core has its own layers under the floor
        e = b.palette[idx]
        t.set(x + GX - c, y - fy + GL, z + GZ - c, e['Name'], **e.get('Properties', {}))


def arc(t, axis, span, apex, rnd, broken=None, thick=1):
    """A great arc of star metal over the gate along ``axis`` ('x': from west to east through the gate's centre, 'z': north
    to south), its feet ``span`` blocks either side on plinths, its crown ``apex`` over the floor. ``broken``: the arc
    ends there (an offset along the axis from the gate's centre), its tip a jagged stump with an end rod. Returns its cells
    (offset, y)."""
    yc = GL + apex - span
    cells = []
    for k in range(-span - 1, span + 2):
        if broken is not None and k > broken:
            continue
        for y in range(GL + 1, H):
            d = math.hypot(k, y - yc)
            if span - 0.75 <= d <= span + 0.75 + (thick - 1) and (y >= yc or abs(k) >= span - 0.75):
                cells.append((k, y))
    # the feet: straight down from where the curve starts to the floor
    for s in (-1, 1):
        if broken is not None and s * span > broken:
            continue
        for y in range(GL + 1, yc + 1):
            cells.append((s * span, y))
    out = []
    for (k, y) in cells:
        x, z = (GX + k, GZ) if axis == 'x' else (GX, GZ + k)
        t.set(x, y, z, S.mat(METAL, x, y, z))
        out.append((k, y))
    # plinths at the feet: obsidian and purpur, two high, 3 x 3
    for s in (-1, 1):
        if broken is not None and s * span > broken:
            continue
        fx, fz = (GX + s * span, GZ) if axis == 'x' else (GX, GZ + s * span)
        for i in (-1, 0, 1):
            for j in (-1, 0, 1):
                for y in (GL + 1, GL + 2):
                    t.set(fx + i, y, fz + j, 'obsidian' if y == GL + 1 else S.mat(PURPUR, fx + i, y, fz + j))
    if broken is not None:
        # the jagged tip: the topmost cell at the break gets an end rod pointing on along the arc
        tip = max((y for (k, y) in cells if k == broken), default=None)
        if tip is not None:
            x, z = (GX + broken, GZ) if axis == 'x' else (GX, GZ + broken)
            if t.get(x, tip + 1, z) is None:
                t.set(x, tip + 1, z, 'end_rod', facing='up')
    return out


def core(variant):
    rnd = random.Random(61000 + variant)
    t = Tpl(W, H, W)
    # -- the forecourt and the ring: paving round the plaza, then worn end stone; air above (bumps in the land)
    for x in range(W):
        for z in range(W):
            if dgate(x, z) <= PLAZA:
                continue
            d = dist(x, z)
            if d <= WALL_IN + 0.5:
                t.set(x, GL, z, S.mat(PAVING if d <= 16.5 else RING, x, GL, z))
                for y in range(GL + 1, GL + 4):
                    t.set(x, y, z, 'air')
    # -- the avenues: paving from the plaza out to the template's edge, edged with purpur
    for x in range(W):
        for z in range(W):
            if not on_avenue(x, z):
                continue
            lat = abs(x - C) if abs(x - C) <= abs(z - C) else abs(z - C)
            t.set(x, GL, z, 'purpur_block' if lat == 2 and rnd.random() < 0.75 else S.mat(PAVING, x, GL, z))
            if dist(x, z) > WALL_IN:
                for y in range(GL + 1, GL + 4):
                    t.set(x, y, z, 'air')
    old_gate(t)
    # -- the ring wall: low, broken, purpur over an obsidian course, with four gaps
    hn = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=24)

    def wall_h(a):
        v = hn(a / 15.0)
        return rnd.choice((0, 1, 1)) if v < 0.25 else int(2 + v * 4)
    S.ring_wall(t, C, C, WALL_IN, WALL_OUT, GL, wall_h, lambda x, y, z, r=None: 'obsidian' if y == GL else
                ('purpur_pillar' if (x + z) % 7 == 0 else S.mat(BRICK, x, y, z)), gaps=[(g, GATE_HALF) for g in AXES.values()],
                cap='end_stone_brick_wall')
    # -- gate posts at the four gaps: purpur pillars with end rods
    for side, a in AXES.items():
        ux, uz = round(math.cos(math.radians(a))), round(math.sin(math.radians(a)))
        rx, rz = -uz, ux
        for s in (-1, 1):
            px, pz = round(C + ux * 22.2 + rx * 4 * s), round(C + uz * 22.2 + rz * 4 * s)
            h = rnd.randint(3, 6)
            for y in range(GL, GL + h):
                t.set(px, y, pz, 'obsidian' if y == GL else 'purpur_pillar')
            t.set(px, GL + h, pz, 'end_rod', facing='up')
    # -- the great arcs over the gate: one whole (east-west), one broken off over the pedestal (north-south)
    span = 14
    arc(t, 'x', span, 18, rnd, broken=None if variant != 2 else 9)
    arc(t, 'z', span, 19, rnd, broken=(3, 2, 4)[variant])
    # the broken arc's fallen half lies in the forecourt (1 high: blocks and slabs along the avenue's side)
    side = (1, -1, 1)[variant]
    for k in range(6, 15):
        x, z = C + side * (5 + (k % 3 == 0)), C + 6 + k
        if dist(x, z) < WALL_IN - 0.5 and t.empty(x, GL + 1, z):
            if rnd.random() < 0.8:
                t.set(x, GL + 1, z, S.mat(METAL, x, GL + 1, z)) if k % 4 else t.slab(x, GL + 1, z, 'waxed_oxidized_cut_copper_slab')
    # -- fallen star fragments in their craters, round the plaza, never on it
    craters = [((C + 13, C + 11, 3.5, 2), (C - 13, C + 11, 3.0, 1), (C + 15, C - 6, 2.5, 1)),
               ((C - 14, C + 9, 4.0, 2), (C + 12, C + 13, 2.5, 1)),
               ((C + 14, C + 8, 3.0, 1), (C - 12, C + 13, 3.5, 2), (C - 16, C - 4, 2.5, 1))][variant]
    for (cx, cz, r, size) in craters:
        L.crater(t, cx, cz, GL, r, rnd, RUBBLE, SCORCH, depth=2, size=size,
                 keep=lambda x, z: dgate(x, z) > PLAZA + 1.5 and not on_avenue(x, z, 2) and dist(x, z) < WALL_IN - 0.5)
    # -- the telescope (fallen, a), the orrery's broken rings (b), a standing telescope on its mount (c)
    if variant == 0:
        telescope_fallen(t, C - 9, C + 17, rnd)
    elif variant == 1:
        orrery(t, C + 12, C - 8, rnd)
    else:
        telescope_mount(t, C + 10, C + 15, rnd)
    # -- low rubble round the forecourt
    for i in range(22):
        a = rnd.uniform(0, 360)
        r = rnd.uniform(13.5, 20.5)
        x, z = round(C + math.cos(math.radians(a)) * r), round(C + math.sin(math.radians(a)) * r)
        if on_avenue(x, z, 3) or dgate(x, z) <= PLAZA + 1 or not t.empty(x, GL + 1, z) or not t.solid(x, GL, z):
            continue
        k = rnd.random()
        if k < 0.45:
            t.slab(x, GL + 1, z, rnd.choice(('purpur_slab', 'end_stone_brick_slab', 'waxed_oxidized_cut_copper_slab')))
        elif k < 0.7:
            t.set(x, GL + 1, z, S.mat(RUBBLE, x, GL + 1, z))
        elif k < 0.85:
            t.stairs(x, GL + 1, z, rnd.choice(('purpur_stairs', 'end_stone_brick_stairs')), rnd.choice(('north', 'south', 'east', 'west')))
        else:
            t.set(x, GL + 1, z, 'end_rod', facing='up')
    # -- the ground: an irregular disc; its last blocks break into patches with the island's end stone between them
    built = L.built_radii(t, C, C, lambda x, z, d: on_avenue(x, z, 2) or d <= 16)
    edge = L.edge_function(C, C, built, 23.5, rnd, L.square_cap(C))
    for x in range(W):
        for z in range(W):
            d, r = dist(x, z), edge(x, z)
            if d > r:
                for y in range(0, H):
                    if t.get(x, y, z) is not None and not on_avenue(x, z, 2):
                        t.clear(x, y, z)  # nothing beyond the outline (the land itself)
                continue
            column_used = any(not t.empty(x, y, z) for y in range(GL + 1, t.h))
            if t.empty(x, GL, z):
                if d > r - 3.5 and d > WALL_OUT + 2 and not column_used and rnd.random() > (r - d) / 3.5:
                    pass  # a gap in the broken edge: the land shows through (levelled by the skirt), never by the wall
                else:
                    t.set(x, GL, z, S.mat(EDGE if d > r - 3.5 else RING, x, GL, z))
    # every floor block (the avenues out to the sockets too) has the island's end stone under it, down to the bottom layer
    for x in range(W):
        for z in range(W):
            if not t.empty(x, GL, z):
                for y in range(0, GL):
                    if t.get(x, y, z) is None:
                        t.set(x, y, z, 'end_stone')
    L.age(t, rnd, {'minecraft:purpur_block': ('minecraft:purpur_pillar', 0.03)})
    t.jigsaw(C, GL, 0, 'north_up', GATE, PATH, pool_id('vault_wing'), 'minecraft:end_stone_bricks')
    t.jigsaw(C, GL, W - 1, 'south_up', GATE, PATH, pool_id('approach'), 'minecraft:end_stone_bricks')
    t.jigsaw(W - 1, GL, C, 'east_up', GATE, PATH, pool_id('wings'), 'minecraft:end_stone_bricks')
    t.jigsaw(0, GL, C, 'west_up', GATE, PATH, pool_id('wings'), 'minecraft:end_stone_bricks')
    return t


# ====================================================================== the medium gate (the second fix round)
def medium_core(variant):
    """The medium star gate (R-2c second fix round): the main core (the old gate, the arcs, the ring wall, its craters and
    its telescope or orrery) cut round the pedestal to the ring wall's outer face, its east and west gaps closed by fallen
    wall, a slim archive (the vault under it) right at the north gap, the arrival arch at the south gap; no paths, no
    outlying buildings. Its pieces reach about 38 from the pedestal (the main gate 48)."""
    rnd = random.Random(61700 + variant)
    t = core(variant)
    for (x, y, z), orient, tag in t.jigsaws():  # the main core's four sockets go: paving there
        t.set(x, y, z, S.mat(PAVING, x, y, z))
    hn = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=24)
    S.ring_wall(t, C, C, WALL_IN, WALL_OUT, GL, lambda a: 1 + int(hn(a / 15.0) * 3), lambda x, y, z, r=None: 'obsidian' if y == GL else
                ('purpur_pillar' if (x + z) % 7 == 0 else S.mat(BRICK, x, y, z)), gaps=[(90, 90 - GATE_HALF - 0.5), (270, 90 - GATE_HALF - 0.5)],
                cap='end_stone_brick_wall')
    for x in range(W):  # rubble of the fallen wall inside the closed gaps (1 high)
        for z in range(W):
            d = dist(x, z)
            a = math.degrees(math.atan2(z - C, x - C)) % 360
            near = min(abs((a - g + 180) % 360 - 180) for g in (0, 180))
            if WALL_IN - 2.5 < d < WALL_IN - 0.5 and near <= GATE_HALF and t.empty(x, GL + 1, z) and t.solid(x, GL, z) and L.hash01(x, 1, z, 6171) < 0.35:
                t.set(x, GL + 1, z, S.mat(RUBBLE, x, GL + 1, z))
    out = Tpl(MW, t.h, MW)
    off = C - MC
    for (x, y, z), b in t.blocks.items():
        if dist(x, z) <= 23.4 and abs(x - C) <= MC - 1 and (abs(z - C) < MC or abs(x - C) <= 3):
            out.put(x - off, y, z - off, b)
    for y in (GL + 1, GL + 2, GL + 3):  # the doorways: air over the avenue's end at the north and south sides
        for dx in (-1, 0, 1):
            for z in (0, MW - 1):
                if out.get(MC + dx, GL, z) is not None:
                    out.set(MC + dx, y, z, 'air')
    out.jigsaw(MC, GL + 1, 0, 'north_up', PATH_END, DOOR, pool_id('medium_hall'), 'minecraft:air')
    out.jigsaw(MC, GL + 1, MW - 1, 'south_up', PATH_END, DOOR, pool_id('approach_end'), 'minecraft:air')
    S.prune(out, 0, 0, MW - 1, MW - 1)
    return out


# ====================================================================== the compact gate (the fix round's fallback)
COMPACT_SID = 'star_gate_compact'
CW = 41            # its core: 41 x 41, centred on the pedestal like the main one's (the gate's disc reaches 17.4 north of it)
CC = CW // 2
CRIM = 15.8        # its forecourt round the gate's centre, under its broken ring wall (14.4 to 15.4) too, cut at 19.2
HUT = (C - 4, C + 8)  # the vault's hut (9 x 9, its door north to the plaza) in the main frame: its north-west corner
KG = 19            # the compact core's floor layer: its vault and the rock round it lie in the 19 layers under it
REACH = 19.2       # every block of the compact gate's surface within this of the pedestal (its site samples out to 20)


def vault_hut(variant):
    """The hut over the compact gate's vault, 9 x 9: low broken walls of end stone brick and purpur, a doorway north, the
    stairwell over the spiral (the stair winds down under the hut's floor, frost's spiral as under the archive)."""
    rnd = random.Random(64500 + variant)
    t = Tpl(9, 7, 9)
    for x in range(9):
        for z in range(9):
            t.set(x, 0, z, S.mat(PAVING if variant == 0 else VAULT_FLOOR, x, 0, z))
            for y in range(1, 6):
                t.set(x, y, z, 'air')
    hn = S.Noise1D(rnd.randrange(1 << 30), scale=2.0)
    for x in range(9):
        for z in range(9):
            if x in (0, 8) or z in (0, 8):
                corner = x in (0, 8) and z in (0, 8)
                h = 4 if corner else max(1, int(1 + hn(x + z * 1.3) * 3))
                for y in range(1, h + 1):
                    t.set(x, y, z, 'purpur_pillar' if corner else S.mat(BRICK, x, y, z))
                if corner:
                    t.set(x, h + 1, z, 'end_rod', facing='up')
    for y in range(1, 4):  # the doorway
        for x in (3, 4, 5):
            t.set(x, y, 0, 'air')
    # the stairwell: open over the spiral's first steps (the shaft lies under x 1..7, z 1..7), a low rail round it
    for x in (2, 3, 4):
        t.set(x, 0, 2, 'air')
    for x in range(1, 6):
        t.set(x, 1, 3, 'end_stone_brick_wall')
    for (x, z) in ((5, 2), (5, 1)):
        t.set(x, 1, z, 'end_stone_brick_wall')
    t.set(1, 1, 3, 'purpur_pillar')
    t.set(1, 2, 3, 'end_rod', facing='up')
    t.jigsaw(3, 0, 2, 'down_north', DOWN, TOP, pool_id('vault_stairs'), 'minecraft:air')
    if variant == 1:
        t.tablet(7, 1, 6, 'west', 'star_gate/beyond')
    t.lantern(7, 1, 1, soul=False)
    S.prune(t, 0, 0, 8, 8)
    return t


def compact_core(variant):
    """The compact star gate (R-2c fix round): where no island holds the whole complex, a smaller one stands in the same
    grid cell. The old gate's disc, gate, frame, pedestal and pillars block for block (the portal opens exactly as on the
    main one), a paved forecourt round it with broken pillar stumps, the great arc east to west over the gate, two fragments,
    and south of the plaza the hut over the same vault as the archive's. Its floor is its bottom layer (ground_level 0): it
    lies on the island like the main gate's paths; every block of it within 19 of the pedestal (the site wants the island
    solid out to 18). Built in the main core's frame, then cut out round the pedestal."""
    rnd = random.Random(61500 + variant)
    t = Tpl(W, H, W)
    hx, hz = HUT
    hut = lambda x, z: hx - 2 <= x <= hx + 10 and hz - 1 <= z <= hz + 10  # noqa: E731 (the hut and its paved rim)
    stub = lambda x, z: abs(z - C) <= 1 and 0 < abs(x - C) <= CC - 1  # noqa: E731 (broken walks east and west to the edge)
    rim = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=24)
    edge = lambda x, z: CRIM - 0.4 + 0.8 * rim((math.degrees(math.atan2(z - GZ, x - GX)) % 360) / 15.0)  # noqa: E731
    within = lambda x, z: dist(x, z) <= REACH  # noqa: E731
    old_gate(t)
    for x in range(W):  # the forecourt round the disc (any cell the old disc leaves empty too), the hut's rim
        for z in range(W):
            if not t.empty(x, GL, z) or not within(x, z) or not (dgate(x, z) <= edge(x, z) or hut(x, z) or stub(x, z)):
                continue
            t.set(x, GL, z, S.mat(PAVING, x, GL, z))
            for y in range(GL + 1, GL + 4):
                if t.get(x, y, z) is None:
                    t.set(x, y, z, 'air')
    # a broken ring wall round the forecourt (the main gate's, smaller, standing on the paving), open at the walks and
    # toward the pedestal and the hut, cut at 19.2 round the pedestal
    wn = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=24)
    S.ring_wall(t, GX, GZ, 14.4, 15.4, GL + 1, lambda a: 0 if wn(a / 12.0) < 0.3 else int(1 + wn(a / 12.0) * 3),
                lambda x, y, z, r=None: 'purpur_pillar' if (x + z) % 7 == 0 else S.mat(BRICK, x, y, z),
                gaps=[(0, 9.0), (180, 9.0), (90, 40.0)], cap='end_stone_brick_wall')
    for (x, y, z) in [p for p in t.blocks if not within(p[0], p[2])]:
        t.clear(x, y, z)
    for k in range(8):  # broken pillar stumps inside the wall (none in front of the hut's door)
        a = k * 45 + (22 if variant == 1 else 0) + rnd.uniform(-6, 6)
        if 50 < a % 360 < 130:
            continue
        x, z = round(GX + math.cos(math.radians(a)) * 13.3), round(GZ + math.sin(math.radians(a)) * 13.3)
        if within(x, z) and t.empty(x, GL + 1, z) and not t.empty(x, GL, z):
            for y in range(GL + 1, GL + 1 + rnd.randint(1, 3)):
                t.set(x, y, z, 'purpur_pillar')
    arc(t, 'x', 12, 16, rnd, broken=None if variant != 1 else 7)
    # west of the pedestal a telescope on its mount (variant b: an orrery's stump instead)
    if variant == 1:
        for (dx, dz) in ((0, 0), (1, 0), (0, 1), (1, 1)):
            t.set(C - 11 + dx, GL + 1, C + 3 + dz, 'obsidian')
        t.set(C - 11, GL + 2, C + 3, 'purpur_pillar')
        t.set(C - 11, GL + 3, C + 3, L.STARLIT)
        for a in range(0, 360, 30):  # the fallen ring of copper round the stump, on the paving only
            x, z = round(C - 10.5 + 2.6 * math.cos(math.radians(a))), round(C + 3.5 + 2.6 * math.sin(math.radians(a)))
            if t.solid(x, GL, z) and t.empty(x, GL + 1, z) and L.hash01(x, 2, z, 6173) < 0.7:
                t.slab(x, GL + 1, z, 'waxed_oxidized_cut_copper_slab')
    else:
        telescope_mount(t, C - 11, C + 3, rnd)
    t.stamp(vault_hut(variant), hx, GL, hz, keep_jigsaws=True)
    L.age(t, rnd, {'minecraft:purpur_block': ('minecraft:purpur_pillar', 0.03)})
    out = Tpl(CW, H - GL, CW)
    off = C - CC
    for (x, y, z), b in t.blocks.items():
        if y >= GL:
            out.put(x - off, y - GL, z - off, b)
    for (x, z) in ((0, 0), (CW - 1, 0), (0, CW - 1), (CW - 1, CW - 1)):
        assert out.get(x, 0, z) is None
    assert all(math.hypot(x - CC, z - CC) <= REACH + 0.05 for (x, y, z) in out.blocks), 'the compact gate reaches past 19.2'
    full = Tpl(CW, KG + out.h, CW)
    full.stamp(out, 0, KG, 0)  # (the hut's stair socket becomes the open well)
    compact_vault(full, rnd)
    # east of the pedestal a small crater with its fallen fragment, dug into the layers under the floor
    cx, cz = CC + 11, CC + 3
    L.crater(full, cx, cz, KG, 2.5, rnd, RUBBLE, SCORCH, depth=2, size=1,
             keep=lambda x, z: full.get(x, KG, z) is not None and math.hypot(x - CC, z - CC) <= REACH - 1 and dgate(x + off, z + off) > PLAZA + 0.5)
    assert all(math.hypot(x - CC, z - CC) <= REACH + 0.05 for (x, y, z) in full.blocks if y >= KG), 'the compact gate reaches past 19.2'
    return full


def compact_vault(t, rnd):
    """The compact gate's vault, built into its core (R-2c fix round: the first tour saw a compact gate's vault, hung off
    its hut by jigsaw, poke out of a thin island's underside and out of a ravine's wall): frost's spiral under the hut, the
    antechamber west of it (the chest, the tablet naming the Imperial Seal, an enderman), the treasury north of that (two
    chests, the keepers' tablet, an enderman and a shulker), all in a block of end stone down to the template's bottom (the
    island's own rock round them; where the island is thinner, a lump of rock under it, never a room's wall)."""
    sx, sz = HUT[0] - (C - CC) + 1, HUT[1] - (C - CC) + 1  # the spiral under the hut (hut x 1..7, z 1..7)
    t.stamp(L.vault_stairs('minecraft:empty', VAULT_WALL, 'obsidian', 'purpur_block', 'purpur_stairs'), sx, KG - 17, sz)
    y0, y1 = KG - 17, KG - 11  # the rooms' floor and ceiling

    def room(x0, z0, x1, z1, doors):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                for y in range(y0, y1 + 1):
                    edge = x in (x0, x1) or z in (z0, z1)
                    if y == y0:
                        t.set(x, y, z, S.mat(VAULT_FLOOR, x, y, z))
                    elif y == y1:
                        t.set(x, y, z, S.mat(VAULT_WALL, x, y, z) if edge else 'end_stone_bricks')
                    else:
                        t.set(x, y, z, S.mat(VAULT_WALL, x, y, z) if edge else 'air')
        for (x, z) in doors:
            for y in range(y0 + 1, y0 + 4):
                t.set(x, y, z, 'air')
    ax0, ax1, az0, az1 = sx - 11, sx - 1, sz - 2, sz + 8  # the antechamber, west of the spiral (its door at the spiral's)
    room(ax0, az0, ax1, az1, [(ax1, sz + 3 + k) for k in (-1, 0, 1)] + [(ax0 + 4 + k, az0) for k in (0, 1, 2)])
    tz0, tz1 = az0 - 11, az0 - 1  # the treasury, north of it
    room(ax0, tz0, ax1, tz1, [(ax0 + 4 + k, tz1) for k in (0, 1, 2)])
    for (x, z) in ((ax0 + 2, az0 + 2), (ax1 - 2, az0 + 2), (ax0 + 2, az1 - 2), (ax1 - 2, az1 - 2)):
        for y in range(y0 + 1, y1):
            t.set(x, y, z, 'purpur_pillar' if y < y1 - 1 else 'purpur_block')
    t.set(ax0 + 5, y1 - 1, az0 + 5, 'end_rod', facing='down')
    t.tablet(ax0 + 1, y0 + 1, az0 + 5, 'east', 'star_gate/sigil')
    t.chest(ax0 + 5, y0 + 1, az1 - 1, 'north', LOOT)
    guard(t, ax0 + 5, y0 + 1, az0 + 6, 'enderman')
    for (x, z) in ((ax0 + 3, tz0 + 3), (ax1 - 3, tz0 + 3), (ax0 + 3, tz1 - 3), (ax1 - 3, tz1 - 3)):
        for y in range(y0 + 1, y1):
            t.set(x, y, z, 'obsidian' if y < y1 - 1 else 'purpur_block')
    t.set(ax0 + 5, y1 - 1, tz0 + 5, 'end_rod', facing='down')
    t.chest(ax0 + 5, y0 + 1, tz0 + 1, 'south', LOOT)
    t.chest(ax0 + 1, y0 + 1, tz0 + 5, 'east', LOOT)
    t.tablet(ax1 - 1, y0 + 1, tz0 + 5, 'west', 'star_gate/keepers')
    guard(t, ax0 + 4, y0 + 1, tz0 + 5, 'enderman')
    guard(t, ax0 + 5, y1 - 1, tz0 + 2, 'shulker')
    # the rock: end stone round all of it, 2 wide, down to the bottom layer; a ragged ring beyond, shallower
    # (under the floor up to it; elsewhere up to 4 over the rooms' ceilings, so the land round the gate covers it)
    bx0, bx1, bz0, bz1 = ax0 - 2, sx + 6 + 2, tz0 - 2, max(az1, sz + 6) + 2
    for x in range(bx0 - 2, bx1 + 3):
        for z in range(bz0 - 2, bz1 + 3):
            inner = bx0 <= x <= bx1 and bz0 <= z <= bz1
            bottom = 0 if inner else 4 + int(L.hash01(x, 0, z, 6151) * 6)
            top = KG if not t.empty(x, KG, z) else y1 + 5
            for y in range(bottom, top):
                if t.get(x, y, z) is None:
                    t.set(x, y, z, 'end_stone')


def telescope_fallen(t, x0, z0, rnd):
    """A great telescope fallen from its mount: a copper tube 3 x 3 lying east to west on the ground, its lens (tinted glass)
    cracked, the broken mount beside it."""
    for k in range(10):
        x = x0 + k
        for (dy, dz) in ((1, 0), (2, 0), (1, 1), (1, -1), (2, 1), (2, -1), (3, 0)):
            if k > 7 and dy == 3:
                continue
            name = 'tinted_glass' if k == 0 and (dy, dz) == (2, 0) else S.mat(METAL, x, GL + dy, z0 + dz)
            if dist(x, z0 + dz) < WALL_IN - 0.5:
                t.set(x, GL + dy, z0 + dz, name)
    for (x, z) in ((x0 + 4, z0 - 3), (x0 + 5, z0 - 3)):
        t.set(x, GL + 1, z, 'obsidian')
        t.set(x, GL + 2, z, 'purpur_pillar')
    t.slab(x0 + 6, GL + 1, z0 - 3, 'purpur_slab')


def orrery(t, cx, cz, rnd):
    """An orrery's broken rings: two copper rings, one standing on edge, one fallen flat, round a starstone orb on a plinth."""
    for (dx, dz) in ((0, 0),):
        t.set(cx + dx, GL + 1, cz + dz, 'obsidian')
        t.set(cx + dx, GL + 2, cz + dz, 'purpur_pillar')
        t.set(cx + dx, GL + 3, cz + dz, L.STARLIT)
    last = None
    for a in range(-60, 200, 3):  # the standing ring, broken off on its west side (4-connected, so it holds together)
        x = round(cx + 3.5 * math.cos(math.radians(a)))
        y = round(GL + 3 + 3.5 * math.sin(math.radians(a)))
        if y < GL + 1:
            continue
        if last is not None and last[0] != x and last[1] != y:
            t.set(x, last[1], cz, S.mat(METAL, x, last[1], cz))
        t.set(x, y, cz, S.mat(METAL, x, y, cz))
        last = (x, y)
    S.prune(t, cx - 5, cz - 1, cx + 5, cz + 1)
    for a in range(0, 360, 10):
        x = round(cx + 4.5 * math.cos(math.radians(a)))
        z = round(cz + 4.5 * math.sin(math.radians(a)))
        if rnd.random() < 0.8 and dgate(x, z) > PLAZA + 1 and t.empty(x, GL + 1, z):
            t.slab(x, GL + 1, z, 'waxed_oxidized_cut_copper_slab')


def telescope_mount(t, cx, cz, rnd):
    """A telescope still on its mount, pointed at the sky: a purpur plinth, a copper tube leaning up out of it."""
    for i in (-1, 0, 1):
        for j in (-1, 0, 1):
            t.set(cx + i, GL + 1, cz + j, 'obsidian')
            t.set(cx + i, GL + 2, cz + j, S.mat(PURPUR, cx + i, GL + 2, cz + j))
    for k in range(7):
        x, y = cx - k // 2, GL + 3 + k
        t.set(x, y, cz, S.mat(METAL, x, y, cz))
        t.set(x - 1 if k % 2 else x, y, cz, S.mat(METAL, x - 1, y, cz))
    t.set(cx - 3, GL + 10, cz, 'tinted_glass')


# ====================================================================== paths (terrain matching)
def path(seed, length, exit_pool, bend=0.0, markers=True, width=5):
    """A paved path running north from its entry (south end) to its exit; it follows the land block by block. A worn band
    of brick 3 wide runs along each side (chorus, a feature placed after the ruin, grows only on end stone: it hung into
    the paths)."""
    rnd = random.Random(seed)
    w = width + 6
    t = Tpl(w, 4, length)
    mid = w // 2

    def centre(z):
        return mid + round(bend * math.sin(2 * math.pi * (length - 1 - z) / max(1, length - 1)))
    for z in range(length):
        c = centre(z)
        for x in list(range(c - width // 2 - 3, c - width // 2)) + list(range(c + width // 2 + 1, c + width // 2 + 4)):
            t.set(x, 0, z, S.mat(BORDER, x, 0, z))  # a worn band 3 wide each side: no chorus grows against the path
        for x in range(c - width // 2, c + width // 2 + 1):
            end = z < 2 or z > length - 3
            edge = abs(x - c) == width // 2
            if not end and rnd.random() < 0.04:
                t.set(x, 0, z, 'end_stone_brick_slab')  # a worn slab (no bare end stone: chorus; no black hole)
            else:
                t.set(x, 0, z, 'purpur_block' if edge and rnd.random() < 0.5 else S.mat(PAVING, x, 0, z))
            t.set(x, 1, z, 'air')
            t.set(x, 2, z, 'air')
        if markers and 2 < z < length - 3 and z % 5 == 2:
            side = 1 if (z // 5) % 2 else -1
            x = c + side * (width // 2 + 1)
            t.set(x, 0, z, 'obsidian')
            t.set(x, 1, z, 'purpur_pillar')
            if rnd.random() < 0.8:
                t.set(x, 2, z, 'end_rod', facing='up')
    t.jigsaw(mid, 0, length - 1, 'south_up', PATH, GATE, 'minecraft:empty', 'minecraft:end_stone_bricks')
    t.jigsaw(mid, 0, 0, 'north_up', PATH_END, DOOR, exit_pool, 'minecraft:end_stone_bricks')
    return t


# ====================================================================== buildings (rigid, front to the north)
def entry(t):
    t.jigsaw(t.w // 2, 1, 0, 'north_up', DOOR, PATH_END, 'minecraft:empty', 'minecraft:air')


def rimmed(t, k=2):
    """A building with a worn band k wide round its sides and back (its door, at the front, stays on the template's edge):
    no chorus grows against its walls."""
    out = Tpl(t.w + 2 * k, t.h, t.d + k)
    out.stamp(t, k, 0, 0, keep_jigsaws=True)
    apron(out, 0, 0, out.w - 1, out.d - 1, BORDER)
    return out


def apron(t, x0, z0, x1, z1, mat=PAVING):
    """A paved apron round a building's walls on its bottom layer: no bare end stone (chorus) against a wall."""
    for x in range(max(0, x0), min(t.w, x1 + 1)):
        for z in range(max(0, z0), min(t.d, z1 + 1)):
            if t.get(x, 0, z) is None:
                t.set(x, 0, z, S.mat(mat, x, 0, z))


def tower(variant):
    """An observatory tower: a round purpur tower, its copper dome broken open (a), or fallen to a stump with its dome's ribs
    in the dust (b)."""
    rnd = random.Random(62000 + variant)
    t = Tpl(13, 20, 13)
    for x in range(4, 9):
        for z in range(0, 3):
            t.set(x, 0, z, S.mat(PAVING, x, 0, z))
            for y in range(1, 4):
                t.set(x, y, z, 'air')
    height = 15 if variant == 0 else 7
    S.round_tower(t, 6, 7, 4, 0, height, lambda x, y, z, r=None: 'obsidian' if y == 0 else
                  ('purpur_pillar' if y % 5 == 4 else S.mat(PURPUR, x, y, z)), rnd, door='north', floor_mat=PAVING,
                  top_noise=1 if variant == 0 else 3, interior_floors=(7,) if variant == 0 else (), lantern=False)
    t.set(6, 1, 7, 'end_rod', facing='up')
    if variant == 0:
        # the dome: copper ribs from the rim curving in, broken off before they meet
        for a in range(0, 360, 45):
            if a in (90, 225):
                continue
            for k in range(4):
                x = round(6 + (4 - k * 0.9) * math.cos(math.radians(a)))
                z = round(7 + (4 - k * 0.9) * math.sin(math.radians(a)))
                y = height - 1 + k if k < 3 else height + 2
                if k == 0 or not t.empty(x, y - 1, z) or any(not t.empty(x + dx, y, z + dz) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    t.set(x, y, z, S.mat(METAL, x, y, z))
        S.prune(t, 0, 0, 12, 12)
    else:
        for (x, z) in ((10, 3), (11, 4), (11, 5), (2, 11), (1, 10)):
            t.set(x, 0, z, S.mat(PAVING, x, 0, z))
            t.set(x, 1, z, S.mat(METAL, x, 1, z))
        t.slab(10, 1, 4, 'waxed_oxidized_cut_copper_slab')
    t.tablet(6, 1, 10, 'north', 'star_gate/falling')
    apron(t, 1, 2, 11, 12)
    S.crumble(t, 2, 3, 10, 11, 3, rnd, chance=0.2, depth=2)
    entry(t)
    return rimmed(t)


def chart_house(variant):
    """A star chart house: a small hall of end stone bricks, its roof of purpur half fallen in (a) or gone (b); inside, a
    chart table (a lore tablet before a starstone map on the floor) and a telescope stand at its window."""
    rnd = random.Random(63000 + variant)
    t = Tpl(13, 11, 12)
    x0, x1, z0, z1 = 1, 11, 3, 10
    for x in range(3, 10):
        for z in range(0, 3):
            t.set(x, 0, z, 'purpur_block' if z else S.mat(PAVING, x, 0, z))
            for y in range(1, 6):
                t.set(x, y, z, 'air')
    for x in (3, 9):
        h = 5 if variant == 0 or x == 3 else 2
        for y in range(1, h + 1):
            t.set(x, y, 1, 'purpur_pillar' if y < h else 'purpur_block')
        t.set(x, h + 1, 1, 'end_rod', facing='up')
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            t.set(x, 0, z, 'purpur_block' if (x + z) % 4 == 0 else S.mat(PAVING, x, 0, z))
            for y in range(1, 8):
                t.set(x, y, z, 'air')
    wall_top = 5 if variant == 0 else 3
    for y in range(1, wall_top + 1):
        for x in range(x0, x1 + 1):
            for z in (z0, z1):
                t.set(x, y, z, 'purpur_pillar' if x in (x0, x1, 6) else S.mat(BRICK, x, y, z))
        for z in range(z0, z1 + 1):
            for x in (x0, x1):
                t.set(x, y, z, 'purpur_pillar' if z in (z0, z1) else S.mat(BRICK, x, y, z))
    for y in range(1, 4):
        for x in (5, 6, 7):
            t.set(x, y, z0, 'air')
    for z in (5, 8):
        for x in (x0, x1):
            if wall_top >= 3:
                t.set(x, 3, z, 'air')
    if variant == 0:
        for k in range(4):
            y = wall_top + 1 + k
            for x, f in ((x0 + k, 'east'), (x1 - k, 'west')):
                end = rnd.randint(z0 + 4, z1 + 1) if k else z1 + 1
                for z in range(z0 - 1, end + 1):
                    t.stairs(x, y, z, 'purpur_stairs', f)
        for x in range(x0 + 1, x1):
            for k in range(4):
                if abs(x - 6) <= 4 - k:
                    t.set(x, wall_top + 1 + k, z0, 'end_stone_bricks')
        t.set(6, wall_top + 2, z0, L.STARLIT)
    # the star map on the floor: starstone with starlit points, the tablet before it
    for x in range(4, 9):
        for z in range(6, 10):
            t.set(x, 0, z, L.STARLIT if (x * 3 + z * 5) % 7 == 0 else L.STARSTONE)
    t.tablet(6, 1, 5, 'north', 'star_gate/watchers')
    # the telescope stand at the east window
    t.set(10, 1, 6, 'obsidian')
    t.set(10, 2, 6, S.mat(METAL, 10, 2, 6))
    t.set(10, 3, 6, S.mat(METAL, 10, 3, 6))
    t.set(2, 1, 9, 'end_rod', facing='up')
    S.rubble(t, 9, 8, 1, 1, RUBBLE, rnd, density=0.4, slabs='purpur_slab', keep=lambda x, z: x0 < x < x1 and z0 < z < z1 and not (4 <= x <= 8 and 5 <= z <= 9))
    S.crumble(t, x0, z0, x1, z1, 2, rnd, chance=0.2 if variant == 0 else 0.4, depth=2, y_max=wall_top)
    apron(t, 0, 2, 12, 11)
    entry(t)
    return rimmed(t)


def archive_hall(variant):
    """The archive's hall over the vault, 13 x 13: a ruined hall with the stairwell at its back (the vault's stair winds down
    under it), its door in the north wall."""
    rnd = random.Random(64000 + variant)
    t = Tpl(13, 10, 13)
    for x in range(13):
        for z in range(13):
            t.set(x, 0, z, S.mat(PAVING if variant == 0 else VAULT_FLOOR, x, 0, z))
            for y in range(1, 9):
                t.set(x, y, z, 'air')
    hn = S.Noise1D(rnd.randrange(1 << 30), scale=2.0)
    for x in range(13):
        for z in range(13):
            if x in (0, 12) or z in (0, 12):
                corner = x in (0, 12) and z in (0, 12)
                h = 6 if corner else max(1, int(2 + hn(x + z * 1.3) * (5 if variant else 4)))
                for y in range(1, h + 1):
                    t.set(x, y, z, 'purpur_pillar' if corner else S.mat(BRICK, x, y, z))
                if corner:
                    t.set(x, h + 1, z, 'end_rod', facing='up')
    for y in range(1, 4):
        for x in (5, 6, 7):
            t.set(x, y, 0, 'air')
    # shelves of the archive: purpur rows along the side walls, some fallen
    for z in range(2, 11, 2):
        for x in (1, 11):
            if rnd.random() < 0.75:
                t.set(x, 1, z, 'purpur_block')
                if rnd.random() < 0.6:
                    t.slab(x, 2, z, 'purpur_slab')
    # the stairwell: open over the spiral's first steps (the shaft lies under x 3..9, z 5..11), a low rail
    for x in (4, 5, 6):
        t.set(x, 0, 6, 'air')
    for x in range(3, 8):
        t.set(x, 1, 7, 'end_stone_brick_wall')
    for (x, z) in ((7, 6), (7, 5), (5, 5), (6, 5)):
        t.set(x, 1, z, 'end_stone_brick_wall')
    t.set(3, 1, 7, 'purpur_pillar')
    t.set(7, 1, 5, 'purpur_pillar')
    t.set(3, 2, 7, 'end_rod', facing='up')
    t.set(7, 2, 5, 'end_rod', facing='up')
    t.jigsaw(5, 0, 6, 'down_north', DOWN, TOP, pool_id('vault_stairs'), 'minecraft:air')
    if variant == 1:
        t.tablet(9, 1, 2, 'west', 'star_gate/beyond')
        t.set(10, 1, 2, 'purpur_block')
    S.rubble(t, 10, 8, 1, 2, RUBBLE, rnd, density=0.4, slabs='end_stone_brick_slab', keep=lambda x, z: 0 < x < 12 and 0 < z < 12 and z > 8)
    return t


def archive(variant):
    """The archive over the vault, with a paved rim round its walls, 3 wide at its sides and back, 2 in front (its walls
    stood on the template's sides: chorus grew against them)."""
    out = Tpl(19, 10, 18)
    out.stamp(archive_hall(variant), 3, 0, 2, keep_jigsaws=True)
    apron(out, 0, 0, 18, 17)
    entry(out)
    return out


def medium_archive(variant):
    """The medium gate's archive: the archive's hall with a worn band 1 wide at its sides and back (none in front: the
    core's paving meets its door), 15 x 14: the medium gate's reach stays at 38."""
    out = Tpl(15, 10, 14)
    out.stamp(archive_hall(variant), 1, 0, 0, keep_jigsaws=True)
    apron(out, 0, 0, 14, 13, BORDER)
    entry(out)
    return out


def arrival(variant):
    """The arrival: a copper arch over the path's start (a), or two obsidian obelisks with a fragment beside them (b)."""
    rnd = random.Random(65000 + variant)
    t = Tpl(13, 12, 10)
    for x in range(3, 10):
        for z in range(7):
            t.set(x, 0, z, S.mat(PAVING, x, 0, z))
            for y in range(1, 4):
                t.set(x, y, z, 'air')
    if variant == 0:
        for x0 in (1, 10):
            for x in (x0, x0 + 1):
                for z in (2, 3):
                    t.set(x, 0, z, 'obsidian')
                    for y in range(1, 7):
                        t.set(x, y, z, 'purpur_pillar' if y < 3 else S.mat(METAL, x, y, z))
        S.arch(t, 1, 11, 2, 5, 3, METAL, 'waxed_oxidized_cut_copper_stairs', depth=2, axis='x')
        t.set(6, 9, 2, 'end_rod', facing='up')
        for x in range(8, 12):
            if rnd.random() < 0.5:
                t.clear(x, 9, 3)
        S.prune(t, 0, 0, 12, 6)
    else:
        for x0 in (1, 10):
            for x in (x0, x0 + 1):
                for z in (2, 3):
                    t.set(x, 0, z, 'obsidian')
                    t.set(x, 1, z, 'obsidian')
            h = 8 if x0 == 1 else 6
            col = x0 if x0 == 1 else x0 + 1
            for y in range(2, h):
                t.set(col, y, 2, 'obsidian' if y % 3 else 'crying_obsidian')
            t.set(col, h, 2, 'end_rod', facing='up')
        for (x, z) in ((11, 5), (12, 5), (11, 6), (10, 5), (12, 6), (10, 6)):
            t.set(x, 0, z, S.mat(SCORCH, x, 0, z))
        L.fragment(t, 11, 5, 1, rnd, size=1)
    apron(t, 0, 0, 12, 6, EDGE)
    apron(t, 0, 7, 12, 9, BORDER)  # behind the arch: no chorus hangs into the way out
    entry(t)
    return t


# ====================================================================== the vault (rigid, under the island)
def guard(t, x, y, z, kind):
    if kind == 'shulker':
        t.mob(x, y, z, 'minecraft:shulker', Color=nbt.Byte(10))
    else:
        t.guardian(x, y, z, 'minecraft:enderman')


def ante(variant):
    rnd = random.Random(66000 + variant)
    exits = [('south', pool_id('vault_rooms'))] if variant == 0 else [('east', pool_id('vault_rooms'))]
    t = L.room(11, 7, 11, exits, VAULT_FLOOR, VAULT_WALL, 'end_stone_bricks')
    for (x, z) in ((2, 2), (8, 2), (2, 8), (8, 8)):
        for y in range(1, 6):
            t.set(x, y, z, 'purpur_pillar' if y < 5 else 'purpur_block')
    t.set(5, 5, 5, 'end_rod', facing='down')
    if variant == 0:
        t.tablet(9, 1, 5, 'west', 'star_gate/sigil')
        t.chest(1, 1, 5, 'east', LOOT)
        guard(t, 5, 1, 7, 'enderman')
        t.set(5, 1, 8, 'obsidian')
    else:
        t.tablet(5, 1, 9, 'north', 'star_gate/sigil')
        t.chest(1, 1, 8, 'east', LOOT)
        guard(t, 3, 1, 5, 'enderman')
        t.set(1, 1, 2, 'obsidian')
    return t


def corridor(variant):
    exit_side = ('south', 'east')[variant]
    t = L.room(5, 5, 7 if variant == 0 else 5, [(exit_side, pool_id('vault_rooms'))], VAULT_FLOOR, VAULT_WALL, 'end_stone_bricks')
    t.set(2, 3, 3 if variant == 0 else 2, 'end_rod', facing='down')
    return t


def treasury():
    t = L.room(11, 7, 11, [], VAULT_FLOOR, VAULT_WALL, 'end_stone_bricks')
    for (x, z) in ((3, 3), (7, 3), (3, 7), (7, 7)):
        for y in range(1, 6):
            t.set(x, y, z, 'obsidian' if y < 5 else 'purpur_block')
    t.chest(5, 1, 9, 'north', LOOT)
    t.chest(1, 1, 5, 'east', LOOT)
    t.tablet(9, 1, 5, 'west', 'star_gate/keepers')
    t.set(5, 5, 5, 'end_rod', facing='down')
    guard(t, 4, 1, 5, 'enderman')
    guard(t, 5, 4, 1, 'shulker')
    return t


def star_archive():
    """The star archive: shelves of purpur round a starstone floor map, an orb of starlit starstone over it."""
    t = L.room(13, 7, 11, [('east', pool_id('vault_corridors'))], VAULT_FLOOR, VAULT_WALL, 'end_stone_bricks')
    for x in range(4, 9):
        for z in range(3, 8):
            t.set(x, 0, z, L.STARLIT if (x + 2 * z) % 5 == 0 else L.STARSTONE)
    for x in (1, 11):
        for z in range(2, 9):
            t.set(x, 1, z, 'purpur_block')
            t.slab(x, 2, z, 'purpur_slab')
    t.set(6, 5, 5, L.STARLIT)
    t.chain(6, 4, 5)
    t.tablet(6, 1, 9, 'north', 'star_gate/falling')
    t.chest(2, 1, 9, 'north', LOOT)
    guard(t, 9, 1, 3, 'enderman')
    return t


def vault_cap():
    return L.cap(['end_stone_bricks', 'purpur_block', 'obsidian'])


# ====================================================================== processors, pools, structure
def processors():
    fill = D.weighted(('end_stone', 1))
    D.processor_list(P + 'core', [
        D.foundation(D.weighted(('end_stone_bricks', 3), ('end_stone', 2)), fill, fill, top_depth=1, max_depth=24, solid_depth=64)])
    D.processor_list(P + 'ruin', [
        D.rules(D.rule('purpur_block', 'purpur_pillar', 0.03)),
        D.block_rot(0.9, '#' + NS + ':ruin_fragile'),
        D.foundation(D.weighted(('end_stone_bricks', 3), ('end_stone', 2)), fill, fill, D.weighted(('purpur_pillar', 2), ('obsidian', 1)),
                     top_depth=1, max_depth=24, solid_depth=5, stilt_spacing=4)])
    D.processor_list(P + 'path', [
        D.steps({'end_stone_bricks': 'end_stone_brick_stairs', 'purpur_block': 'purpur_stairs', 'end_stone': 'end_stone_brick_stairs',
                 'obsidian': 'end_stone_brick_stairs'}),
        D.rules(D.rule('end_stone_bricks', 'purpur_block', 0.02))])
    D.processor_list(P + 'vault', [
        D.rules(D.rule('end_stone_bricks', 'end_stone', 0.08), D.rule('purpur_block', 'purpur_pillar', 0.04))])


def main():
    counts = {}

    def save(t, name):
        counts[name] = t.write(P + name)

    for v in range(3):
        save(core(v), 'core_%s' % 'abc'[v])
        save(compact_core(v), 'compact_core_%s' % 'abc'[v])
        save(medium_core(v), 'medium_core_%s' % 'abc'[v])
    # Short paths: with the buildings' worn bands every piece stays within 48 of the pedestal (the capital's zone: 144 - 24
    # - 16 = 104 = 56 + 48)
    save(path(71, 4, pool_id('buildings')), 'wing_path_a')
    save(path(72, 6, pool_id('buildings'), bend=1.0), 'wing_path_b')
    save(path(73, 3, pool_id('vault_hall')), 'vault_path_a')  # short: the archive is 18 deep (its paved rim)
    save(path(74, 3, pool_id('vault_hall'), bend=0.5), 'vault_path_b')
    save(path(75, 9, pool_id('approach_end')), 'approach_a')
    save(path(76, 11, pool_id('approach_end'), bend=1.5), 'approach_b')
    for v in range(2):
        save(tower(v), 'tower_%s' % 'ab'[v])
        save(chart_house(v), 'chart_house_%s' % 'ab'[v])
        save(archive(v), 'vault_hall_%s' % 'ab'[v])
        save(medium_archive(v), 'medium_hall_%s' % 'ab'[v])
        save(arrival(v), 'approach_gate_%s' % 'ab'[v])
        save(L.shell(ante(v)), 'vault_ante_%s' % 'ab'[v])
        save(L.shell(corridor(v)), 'vault_corridor_%s' % 'ab'[v])
    # (R-2c second fix round: every vault piece in a shell of end stone, 2 thick at its sides and under it: under a thin
    # island or beside a cliff the island's own stone shows, never a room's wall; measured: 4 vaults in 30 hung out)
    save(L.shell(L.vault_stairs(pool_id('vault_entry'), VAULT_WALL, 'obsidian', 'purpur_block', 'purpur_stairs'), top=0), 'vault_stairs')
    save(L.shell(treasury()), 'vault_treasury')
    save(L.shell(star_archive()), 'vault_archive')
    save(vault_cap(), 'vault_cap')

    processors()
    core_p, ruin_p, path_p, vault_p = P + 'core', P + 'ruin', P + 'path', P + 'vault'
    D.pool(P + 'core', [D.element(P + 'core_' + v, 1, core_p) for v in 'abc'])
    D.pool(P + 'compact_core', [D.element(P + 'compact_core_' + v, 1, core_p) for v in 'abc'])
    D.pool(P + 'medium_core', [D.element(P + 'medium_core_' + v, 1, core_p) for v in 'abc'])
    D.pool(P + 'wings', [D.element(P + 'wing_path_a', 1, path_p, 'terrain_matching'), D.element(P + 'wing_path_b', 1, path_p, 'terrain_matching')])
    D.pool(P + 'vault_wing', [D.element(P + 'vault_path_a', 1, path_p, 'terrain_matching'), D.element(P + 'vault_path_b', 1, path_p, 'terrain_matching')])
    D.pool(P + 'approach', [D.element(P + 'approach_a', 1, path_p, 'terrain_matching'), D.element(P + 'approach_b', 1, path_p, 'terrain_matching')])
    D.pool(P + 'buildings', [D.element(P + n, 1, ruin_p) for n in ('tower_a', 'tower_b', 'chart_house_a', 'chart_house_b')])
    D.pool(P + 'vault_hall', [D.element(P + 'vault_hall_a', 1, ruin_p), D.element(P + 'vault_hall_b', 1, ruin_p)])
    D.pool(P + 'medium_hall', [D.element(P + 'medium_hall_a', 1, ruin_p), D.element(P + 'medium_hall_b', 1, ruin_p)])
    D.pool(P + 'approach_end', [D.element(P + 'approach_gate_a', 1, ruin_p), D.element(P + 'approach_gate_b', 1, ruin_p)])
    D.pool(P + 'vault_stairs', [D.element(P + 'vault_stairs', 1, vault_p)])
    D.pool(P + 'vault_entry', [D.element(P + 'vault_ante_a', 1, vault_p), D.element(P + 'vault_ante_b', 1, vault_p)], fallback=P + 'vault_caps')
    D.pool(P + 'vault_corridors', [D.element(P + 'vault_corridor_a', 1, vault_p), D.element(P + 'vault_corridor_b', 1, vault_p)],
           fallback=P + 'vault_caps')
    D.pool(P + 'vault_rooms', [D.element(P + n, 1, vault_p) for n in ('vault_treasury', 'vault_archive')], fallback=P + 'vault_caps')
    D.pool(P + 'vault_caps', [D.element(P + 'vault_cap', 1, vault_p)])

    # The whole complex (paths and buildings, up to 48 from the pedestal) must stand on the island: a terrain matching path
    # over the void would drop to the world's bottom (RUIN-GUIDE "The End and the void"), a building would hang over it. So
    # every core sample out to 52 must be solid (void: ignore, min_solid 1.0; R-2c fix round: out to 36 left a tower over
    # the void at some sites); the void beyond is no cliff. The skirt blends the island's end stone. Where this finds no
    # site, the set tries the compact gate.
    D.ruin_structure(SID, P + 'core', size=8, max_distance=64, terrain='none', ground_level=GL, skirt={
        'margin': 12, 'building_margin': 10, 'max_cut': 16, 'max_fill': 16}, site={
        'search_radius': 16, 'search_step': 8, 'core_radius': 52, 'sample_step': 6, 'max_spread': 6,
        'outer_radius': 60, 'max_outer_rise': 8, 'max_outer_drop': 7, 'water': 'any', 'biome_share': 0.7, 'min_y': 40,
        'void': {'mode': 'ignore', 'depth': 24, 'min_solid': 1.0}}, avoid=END_CITIES)
    # The compact gate (R-2c fix round): its whole surface within 19.2 of the pedestal, the island solid out to 20; it stands
    # where the main one finds no island big enough. Same biomes, the main gate's vault rooms and loot, built into its core.
    D.ruin_structure(COMPACT_SID, P + 'compact_core', size=1, max_distance=56, terrain='none', ground_level=KG,
                     biomes_tag='#%s:has_structure/%s' % (NS, SID), skirt={'margin': 16, 'building_margin': 8, 'max_cut': 16, 'max_fill': 16},
                     site=COMPACT_SITE, avoid=END_CITIES)
    # The medium gate (R-2c second fix round): the main core cut to its ring wall, the archive and the vault north, the
    # arrival arch south; reach about 38 (capital zone: 144 - 24 - 16 = 104 >= 56 + 38).
    D.ruin_structure(MEDIUM_SID, P + 'medium_core', size=7, max_distance=56, terrain='none', ground_level=GL,
                     biomes_tag='#%s:has_structure/%s' % (NS, SID), skirt={'margin': 12, 'building_margin': 10, 'max_cut': 16, 'max_fill': 16},
                     site=MEDIUM_SITE, avoid=END_CITIES)
    # One set, three gates (vanilla draws one by weight and tries the others when it finds no site: ChunkGenerator
    # .createStructures): the main gate first nine times in ten, the medium one most other times.
    set_obj = {'structures': [{'structure': NS + ':' + SID, 'weight': 90}, {'structure': NS + ':' + MEDIUM_SID, 'weight': 9},
                              {'structure': NS + ':' + COMPACT_SID, 'weight': 1}],
               'placement': {'type': 'minecraft:random_spread', 'spacing': 26, 'separation': 10, 'salt': 715263001,
                             'exclusion_zone': {'other_set': make_star_structures.STAR_GATE_EXCLUSION[0],
                                                'chunk_count': make_star_structures.STAR_GATE_EXCLUSION[1]}}}
    D.dump('worldgen/structure_set/' + SID, set_obj)
    D.tags(SID, BIOMES)
    D.dump('tags/worldgen/structure/' + SID, {'values': [NS + ':' + SID, NS + ':' + MEDIUM_SID, NS + ':' + COMPACT_SID]})  # the compass
    print('star gate ruin:', len(counts), 'templates,', sum(counts.values()), 'blocks')
    for k, v in counts.items():
        print('  %-22s %6d' % (k, v))
    checks.run()


if __name__ == '__main__':
    main()
