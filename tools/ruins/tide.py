"""The tide shrine as a ruin complex (Ruins 2.0, R-2a; spec docs/superpowers/specs/2026-11-29-ruins-2-design.md).

A sunken temple of the tide on a sea shore: its arena platform lies at the water's top (site level 'surface', water
'shore': a quarter to three quarters of the core in the sea), so the sea laps at one side of it and the land at the other.

Layout (top view, the core 77 x 77 centred on the altar; its floor, the template's ground_level layer G = 2, an irregular
disc of radius 31..37):
  * arena core: the old tide shrine's fight floor, block for block (radius 15, prismarine pillars at 12, dais and altar);
    the Tide Titan's rising tide needs that floor dry, whole and of full blocks: its pool and reef wall go on it;
  * under the floor (layers 0..1): an arcade of piers every 5 blocks with arches between them, solid under walls, towers
    and the broken edge. On land it stands in the ground; at sea it is the sunken substructure the water shows (structure
    void between the piers keeps the sea there); the foundation carries the piers on down to the sea bed;
  * fight ring (15.5 < r <= 24.5): a dark terrace, then paving of prismarine and sandstone, nothing over 1 block high, four
    paved avenues; only full blocks within 22 blocks (a waterloggable block next to the tide would only shrink its pool);
  * outer ring (r 26.5..28.5): a broken ring wall with four gates, round towers on the diagonals, drowned statues at the
    north and south gates;
  * beyond the floor's broken edge: a sunken terrace (template layers 0..1) with broken columns, coral and sea lanterns:
    under water on the sea side (it grows kelp and seagrass there), buried on the land side, where only the column stumps
    show;
  * gates: north -> the vault wing (a path, then the cistern hall with its stairwell), south -> the approach (a long path,
    then an arrival gate), east and west -> wings (a path, then a lighthouse or a sea shrine). The paths follow the land,
    and where they cross the sea their piers ('celestialascent:piers') carry them as causeways;
  * vault: under the cistern hall a stair goes down 16 blocks into a sealed, dry antechamber (chest, the summoning tablet, a
    drowned), then corridors and up to three chambers (treasury, drowned crypt, flooded cistern with guardians).

Every core, path, building and chamber comes in 2-3 variants. Run: python tools/ruins/tide.py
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
import shapes as S  # noqa: E402
import titan_kit as K  # noqa: E402
from tpl import NS, Tpl  # noqa: E402
import make_shrines  # noqa: E402

SID = 'tide_shrine'
P = 'ruins/tide/'
LOOT = NS + ':chests/ruins/tide_vault'
# Warm and temperate coasts: a cold coast's land is snowy beach or taiga, where the titan's tide would freeze (it refuses to
# rise in a biome cold enough to snow and stands in as a field).
BIOMES = ['minecraft:beach', 'minecraft:ocean', 'minecraft:lukewarm_ocean', 'minecraft:warm_ocean', 'minecraft:deep_ocean',
          'minecraft:deep_lukewarm_ocean']

# ---------------------------------------------------------------------- materials
BRICK = S.mix(('prismarine_bricks', 8), ('prismarine', 4), ('dark_prismarine', 2))
DARK = S.mix(('dark_prismarine', 6), ('prismarine_bricks', 2))
# The fight ring and the paving calm (second fix round: the old mixes were 74 % off their base, salt and pepper): about 8 %
# variants, no coral and no sandstone in the paving (coral stays in the rubble beyond FULL_R); a ring of sea lanterns on
# the circle at 21 (ring_floor()).
PAVING = S.mix(('prismarine_bricks', 12), ('prismarine', 1), ('dark_prismarine', 1))
RING = S.mix(('prismarine_bricks', 46), ('prismarine', 2), ('dark_prismarine', 1), ('smooth_sandstone', 1))
TERRACE = S.mix(('dark_prismarine', 24), ('prismarine_bricks', 1))
RUBBLE = S.mix(('prismarine', 4), ('prismarine_bricks', 3), ('dark_prismarine', 2), ('sandstone', 2), ('dead_horn_coral_block', 1))
EDGE = S.mix(('sandstone', 4), ('smooth_sandstone', 3), ('prismarine', 3), ('mossy_cobblestone', 2), ('dead_fire_coral_block', 1),
             ('dead_bubble_coral_block', 1), ('prismarine_bricks', 2))
GAPS = S.mix(('sand', 5), ('sandstone', 1))
UNDER = S.mix(('prismarine_bricks', 5), ('prismarine', 4), ('dark_prismarine', 2), ('mossy_cobblestone', 1))
SUNKEN = S.mix(('prismarine', 4), ('prismarine_bricks', 3), ('dark_prismarine', 2), ('sandstone', 2), ('mossy_cobblestone', 1))
VAULT_FLOOR = S.mix(('dark_prismarine', 5), ('prismarine_bricks', 4), ('prismarine', 2))
VAULT_WALL = S.mix(('prismarine_bricks', 7), ('prismarine', 3), ('dark_prismarine', 2), ('mossy_stone_bricks', 1))
CORALS = ('brain', 'tube', 'horn', 'fire', 'bubble')


def pool_id(name):
    return K.pool_id(P, name)


# ====================================================================== the core
W = 77          # the core template: room for the irregular edge and the sunken terrace beyond it
C = 38          # its centre (the altar)
G = 2           # ground_level: the floor's layer (the site's height, the water's top at sea); the arcade below
FIGHT = 15.5    # the fight floor (kept from the old shrine)
RING_R = 24.5   # the fight ring: nothing over 1 block high inside this
FULL_R = 22.0   # within this, the fight ring's low details are full blocks only (room for the tide's pool)
WALL_IN, WALL_OUT = 26.5, 28.5
GATE_HALF = 8.0
EDGE_BAND = 3.5
SPAN = 5        # the arcade's piers every SPAN blocks


DISC = K.Disc(C, FIGHT)
dist, on_avenue, lateral = DISC.dist, DISC.on_avenue, DISC.lateral


def old_arena(t):
    """The old tide shrine's fight floor, pillars, dais and altar, block for block (its floor layer to y = G). Its legs and
    foundation under the floor are left out: the arcade and the foundation processor carry the floor now."""
    K.old_arena(t, make_shrines.tide(), make_shrines.C, C, G)


def coral(rnd, kind='block'):
    """Dead coral, bleached grey: live coral dies within moments out of water (a change the land side would show, and the
    arena's restore check would see), and the sea side gets its living green from the cover (sea grass, kelp, pickles)."""
    c = rnd.choice(CORALS)
    return 'dead_' + c + ('_coral_block' if kind == 'block' else '_coral_fan')


# The cells of the ring's accents: every 20 degrees on the circle at 21 (the two on the east and west avenues give way to
# their paving).
ACCENTS = {(round(C + math.cos(math.radians(a)) * 21), round(C + math.sin(math.radians(a)) * 21)) for a in range(10, 360, 20)}


def ring_floor(x, z, d):
    """The fight ring's floor: the dark terrace to 17.5, prismarine bricks beyond, a sea lantern every 20 degrees on the
    circle at 21 (second fix round, like the storm ring's copper)."""
    if d <= 17.5:
        return S.mat(TERRACE, x, G, z)
    if (x, z) in ACCENTS:
        return 'sea_lantern'
    return S.mat(RING, x, G, z)


def core(variant, compact=False):
    """A core variant; compact: the fallback shrine's (second fix round): no wings and no approach, its cistern hall right
    at the north gate (no path: the whole ruin within 64 of the altar), its vault under the hall."""
    rnd = random.Random(1100 + variant)
    t = Tpl(W, G + 26, W)
    # -- the fight ring: a dark terrace round the floor, then paving; air above (the land's bumps)
    for x in range(W):
        for z in range(W):
            d = dist(x, z)
            if FIGHT < d <= RING_R:
                t.set(x, G, z, ring_floor(x, z, d))
                for y in range(G + 1, G + 7):
                    t.set(x, y, z, 'air')
    # -- the avenues: paving from the floor's rim out to the template edge, edged with dark prismarine
    for x in range(W):
        for z in range(W):
            if not on_avenue(x, z):
                continue
            if compact and dist(x, z) > 30.5 and not (abs(x - C) <= 2 and z < C):
                continue  # the compact shrine: its avenues end in the disc, the north one leads to the hall
            t.set(x, G, z, 'dark_prismarine' if lateral(x, z) == 2 and rnd.random() < 0.8 else S.mat(PAVING, x, G, z))
            if dist(x, z) > RING_R:
                for y in range(G + 1, G + 5):
                    t.set(x, y, z, 'air')
    old_arena(t)
    # -- the ring wall, broken by noise, with four gates
    hn = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=24)

    def wall_h(a):
        v = hn(a / 15.0)
        if v < 0.25:
            return rnd.choice((0, 1, 1))
        return int(2 + v * 6)
    gaps = [(g, GATE_HALF) for g in K.AXES.values()]
    S.ring_wall(t, C, C, WALL_IN, WALL_OUT, G, wall_h, lambda x, y, z, r=None: 'dark_prismarine' if y == G else
                ('sea_lantern' if y == G + 4 and (x + z) % 7 == 0 else S.mat(BRICK, x, y, z)), gaps=gaps, cap='prismarine_wall')
    for a in range(0, 360, 6):
        if hn(a / 15.0) < 0.32 and not any(abs((a - g + 180) % 360 - 180) <= GATE_HALF + 3 for g in K.AXES.values()):
            x = round(C + math.cos(math.radians(a)) * 25.5)
            z = round(C + math.sin(math.radians(a)) * 25.5)
            S.rubble(t, x, z, G + 1, 2, RUBBLE, rnd, density=0.5, slabs='prismarine_brick_slab', stairs='prismarine_brick_stairs',
                     keep=lambda xx, zz: dist(xx, zz) > RING_R + 0.5 and not on_avenue(xx, zz, 3))
    # -- gate pillars topped with sea lanterns, arches over some gates, drowned statues before the south and north gates
    arches = {0: ('south', 'north'), 1: ('south', 'east', 'west'), 2: ('south', 'west')}[variant % 3]
    for side in K.AXES:
        ux, uz = K.axis_vec(side)
        rx, rz = -uz, ux
        mid = 27.5
        tops = []
        for s in (-1, 1):
            px, pz = round(C + ux * mid + rx * 5 * s), round(C + uz * mid + rz * 5 * s)
            h = rnd.randint(7, 9) if side in arches else rnd.randint(3, 6)
            for i in (-1, 0, 1):
                for j in (-1, 0, 1):
                    for y in range(G, G + h):
                        name = 'dark_prismarine' if y == G or (i == 0 and j == 0 and y == G + h - 1) else S.mat(BRICK, px + i, y, pz + j)
                        t.set(px + i, y, pz + j, name)
            t.set(px, G + h, pz, 'sea_lantern')
            tops.append(h)
        if side in arches:
            y0 = G + min(tops) - 3
            if ux:
                xg = round(C + ux * mid)
                S.arch(t, C - 4, C + 4, xg - 1, y0, 3, BRICK, 'prismarine_brick_stairs', depth=3, axis='z')
                K.open_arch(t, C, 'z', xg - 1, y0, G)
                t.set(xg, y0 + 4, C, 'sea_lantern')
            else:
                zg = round(C + uz * mid)
                S.arch(t, C - 4, C + 4, zg - 1, y0, 3, BRICK, 'prismarine_brick_stairs', depth=3, axis='x')
                K.open_arch(t, C, 'x', zg - 1, y0, G)
                t.set(C, y0 + 4, zg, 'sea_lantern')
        else:
            S.rubble(t, round(C + ux * 30), round(C + uz * 30), G + 1, 3, RUBBLE, rnd, density=0.45, slabs='prismarine_slab',
                     stairs='prismarine_stairs', keep=lambda xx, zz: dist(xx, zz) > RING_R + 0.5 and not on_avenue(xx, zz, 2))
    styles = [('trident', 'knight'), ('knight', 'trident'), ('trident', 'broken')][variant % 3]
    for side, style in zip(('south', 'north'), styles):
        ux, uz = K.axis_vec(side)
        rx, rz = -uz, ux
        for s in (-1, 1):
            sx, sz = round(C + ux * 30 + rx * 9 * s), round(C + uz * 30 + rz * 9 * s)
            st = style if s < 0 else ('trident' if style != 'trident' else 'knight')
            K.statue(t, sx, sz, G, side, 'prismarine', 'dark_prismarine', 'sea_lantern', st, 'prismarine_slab', 'prismarine_wall')
    # -- round towers on the diagonals, each ruined differently; the tallest carries a beacon of sea lanterns
    heights = [16, 9, 13, 6]
    rnd.shuffle(heights)
    for k, (dx, dz) in enumerate(((1, 1), (-1, 1), (-1, -1), (1, -1))):
        cx, cz = round(C + dx * 21.5), round(C + dz * 21.5)
        door = 'west' if dx > 0 else 'east'
        S.round_tower(t, cx, cz, 4, G, heights[k], lambda x, y, z, r=None: 'dark_prismarine' if y == G else
                      ('dark_prismarine' if (y - G) % 5 == 4 else S.mat(BRICK, x, y, z)), rnd, door=door, floor_mat=PAVING,
                      top_noise=2 + k % 2, interior_floors=(7,) if heights[k] > 11 else (), lantern=False)
        t.set(cx, G + 1, cz, 'sea_lantern')
        if heights[k] < 8:
            S.rubble(t, cx - dx * 5, cz - dz * 2, G + 1, 3, RUBBLE, rnd, density=0.4, slabs='prismarine_brick_slab',
                     keep=lambda xx, zz: dist(xx, zz) > RING_R + 0.5 and not on_avenue(xx, zz, 2))
    # -- the fight ring's low details (1 high at most; full blocks only within FULL_R)
    for i in range(20):
        a = rnd.uniform(0, 360)
        r = rnd.uniform(18.5, 23.5)
        x, z = round(C + math.cos(math.radians(a)) * r), round(C + math.sin(math.radians(a)) * r)
        if on_avenue(x, z, 3) or not t.empty(x, G + 1, z):
            continue
        full_only = dist(x, z) <= FULL_R
        kind = rnd.random()
        if kind < 0.35:
            S.rubble(t, x, z, G + 1, 1, RUBBLE, rnd, density=0.5, slabs=None if full_only else 'prismarine_brick_slab',
                     stairs=None if full_only else 'prismarine_brick_stairs',
                     keep=lambda xx, zz: FIGHT + 1 < dist(xx, zz) <= RING_R and not on_avenue(xx, zz, 2))
        elif kind < 0.55:
            # (coral only beyond FULL_R: the paving near the tide's pool stays prismarine)
            t.set(x, G + 1, z, rnd.choice(('dark_prismarine', 'sea_lantern', 'prismarine' if full_only else 'dead_brain_coral_block',
                                           'prismarine_bricks')))
        elif kind < 0.85:
            ta = math.radians(a + 90)  # a fallen drum along the ring
            for k in (-1, 0, 1):
                xx, zz = round(x + math.cos(ta) * k), round(z + math.sin(ta) * k)
                if FIGHT + 1 < dist(xx, zz) <= RING_R and t.empty(xx, G + 1, zz) and not on_avenue(xx, zz, 2):
                    t.set(xx, G + 1, zz, 'prismarine_bricks' if k else 'dark_prismarine')
        elif not full_only:
            t.set(x, G + 1, z, coral(rnd, 'fan'), waterlogged='false')  # a dead fan, far from the tide's pool
    # -- the floor's broken edge (an irregular footprint, never a square)
    edge = K.footprint(t, rnd, C, RING_R, lambda x, z: on_avenue(x, z, 2), base=30.5, layer=G)
    for x in range(W):
        for z in range(W):
            if not t.empty(x, G, z):
                continue
            d, r = dist(x, z), edge(x, z)
            if d > r:
                continue
            used = any(not t.empty(x, y, z) for y in range(G + 1, t.h))
            if d > r - EDGE_BAND and not used and rnd.random() > (r - d) / EDGE_BAND:
                # sand in the broken edge's gaps, level with the floor (fix round): the skirt levels the whole disc as its
                # pad, so no lumps of the land side's soil stand up between the paving
                t.set(x, G, z, S.mat(GAPS, x, G, z))
                continue
            t.set(x, G, z, S.mat(EDGE if d > r - EDGE_BAND else RING, x, G, z))
    arcade(t, edge)
    sunken_terrace(t, rnd, edge)
    S.prune(t, 0, 0, W - 1, W - 1)  # what the towers' doorways left hanging over them (a wall cap)
    K.clear_above(t, C, RING_R, G)  # hills higher than the walls are carved off them
    K.clear_disc(t, C, edge, RING_R, G)  # and the land inside the disc down to its floor
    K.age(t, rnd, AGING)
    if compact:
        # the hall's door straight onto the north gate (as a path's end would meet it)
        t.jigsaw(C, G, 0, 'north_up', K.PATH_END, K.DOOR, pool_id('vault_hall'), 'minecraft:prismarine_bricks')
        return t
    t.jigsaw(C, G, 0, 'north_up', K.GATE, K.PATH, pool_id('vault_wing'), 'minecraft:prismarine_bricks')
    t.jigsaw(C, G, W - 1, 'south_up', K.GATE, K.PATH, pool_id('approach'), 'minecraft:prismarine_bricks')
    t.jigsaw(W - 1, G, C, 'east_up', K.GATE, K.PATH, pool_id('wings'), 'minecraft:prismarine_bricks')
    t.jigsaw(0, G, C, 'west_up', K.GATE, K.PATH, pool_id('wings'), 'minecraft:prismarine_bricks')
    return t


AGING = {'minecraft:prismarine_bricks': ('minecraft:prismarine', 0.02), 'minecraft:smooth_sandstone': ('minecraft:sandstone', 0.12),
         'minecraft:cut_sandstone': ('minecraft:sandstone', 0.1)}


def arcade(t, edge):
    """Under the floor (layers 0..G-1): piers every SPAN blocks with arches between them; solid under what stands two or
    more blocks high (walls, towers, pillars, the dais, statues) and under the floor's broken edge."""
    floor = {(x, z) for (x, y, z), b in t.blocks.items() if y == G and b[0] != 'minecraft:air' and b[0] != 'minecraft:jigsaw'}
    for (x, z) in floor:
        d, r = dist(x, z), edge(x, z)
        tall = any(not t.empty(x, y, z) for y in range(G + 2, t.h))
        gx, gz = (x - C) % SPAN == 0, (z - C) % SPAN == 0
        if tall or d > r - EDGE_BAND or d > r:
            for y in range(G):
                t.set(x, y, z, S.mat(UNDER, x, y, z))
        elif gx and gz:
            for y in range(G):
                t.set(x, y, z, 'dark_prismarine')
        elif gx or gz:
            t.set(x, G - 1, z, S.mat(BRICK, x, G - 1, z))  # an arch's crown between two piers


def sunken_terrace(t, rnd, edge):
    """Beyond the floor's edge: a lower terrace (layers 0..1, one or two under the floor) that the sea covers on the sea
    side, with broken columns, coral and sea lanterns. On land it lies in the ground; its column stumps show above the
    grass."""
    margin = 2
    tops = {}
    reach = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=14)  # how far it reaches out, by angle: a ragged, round outline
    for x in range(margin, W - margin):
        for z in range(margin, W - margin):
            d, r = dist(x, z), edge(x, z)
            if d <= r or not t.empty(x, G, z) or on_avenue(x, z, 3):
                continue
            a = math.degrees(math.atan2(z - C, x - C)) % 360
            if d > min(r + 3 + 6 * reach(a / 25.7), C - 2.5):
                continue  # never out to the template's sides: no square outline under the water
            out = d - r
            if out <= 3 and rnd.random() < 0.85:
                top = 1
            elif out <= 6 and rnd.random() < 0.6:
                top = 0
            elif out <= 8.5 and rnd.random() < 0.25:
                top = 0
            else:
                continue
            for y in range(top + 1):
                t.set(x, y, z, S.mat(SUNKEN, x, y, z))
            tops[(x, z)] = top
    cells = sorted(tops)
    rnd.shuffle(cells)
    columns = 0
    for (x, z) in cells:
        top = tops[(x, z)]
        roll = rnd.random()
        if roll < 0.035 and columns < 9:
            # a broken column of the old colonnade: stumps on land, standing in the water at sea
            h = rnd.randint(G + 1, G + 6)
            for y in range(top + 1, h):
                t.set(x, y, z, 'dark_prismarine' if (y - top) % 4 == 0 else 'prismarine_bricks')
            columns += 1
        elif roll < 0.10:
            t.set(x, top + 1, z, coral(rnd))
            if rnd.random() < 0.5:
                t.set(x, top + 2, z, coral(rnd, 'fan'), waterlogged='false')
        elif roll < 0.16:
            t.set(x, top, z, 'sea_lantern')


# ====================================================================== paths (terrain matching; piers over water)
def marker(t, x, z, rnd):
    t.set(x, 0, z, 'dark_prismarine')
    t.set(x, 1, z, 'prismarine_wall')
    if rnd.random() < 0.7:
        t.set(x, 2, z, 'sea_lantern')


def path(seed, length, exit_pool, bend=0.0):
    return K.path(seed, length, exit_pool, PAVING, 'dark_prismarine', marker, bend=bend, final='minecraft:prismarine_bricks')


# ====================================================================== buildings (rigid, front to the north)
def lighthouse(variant):
    """A watch light of the shrine: a square tower with a stair up the walls; variant 0 stands with its beacon of sea
    lanterns on a broken landing, variant 1 has lost its top and its east wall to the storms."""
    rnd = random.Random(2100 + variant)
    t = Tpl(11, 18, 11)
    for x in range(3, 8):
        for z in range(0, 3):
            t.set(x, 0, z, S.mat(PAVING, x, 0, z))
            for y in range(1, 4):
                t.set(x, y, z, 'air')
    height = 15 if variant == 0 else 8
    S.square_tower(t, 2, 3, 7, 0, height, BRICK, rnd, door='north', top_noise=2 if variant == 0 else 4, corner='dark_prismarine',
                   floor_mat=PAVING)
    steps = [(3, 1, 8, 'east'), (4, 2, 8, 'east'), (5, 3, 8, 'east'), (6, 4, 8, 'east'), (7, 5, 8, 'north'), (7, 6, 7, 'north'), (7, 7, 6, 'north')]
    for (x, y, z, f) in steps[:7 if variant == 0 else 4]:
        t.stairs(x, y, z, 'prismarine_brick_stairs', f)
        for yy in range(1, y):
            t.set(x, yy, z, 'prismarine_bricks')
    if variant == 0:
        for x in range(3, 8):
            for z in range(4, 7):
                if rnd.random() < 0.7 or x in (3, 7) or (x, z) == (5, 5) or z == 5:
                    t.slab(x, 7, z, 'prismarine_brick_slab', 'top')
        # the beacon: a cage of prismarine walls round a sea lantern on the landing's middle
        t.set(5, 8, 5, 'sea_lantern')
        t.set(5, 9, 5, 'sea_lantern')
        for x, z in ((2, 3), (8, 3), (2, 9), (8, 9)):
            t.set(x, height, z, 'sea_lantern')
    else:
        for y in range(2, 8):
            for z in range(5, 9):
                if y > 2 + (z % 2):
                    t.clear(8, y, z)
        S.rubble(t, 9, 6, 1, 2, RUBBLE, rnd, density=0.7, slabs='prismarine_brick_slab', stairs='prismarine_brick_stairs', max_h=2)
        for x in range(9, 11):
            for z in range(4, 9):
                if t.empty(x, 0, z) and t.get(x, 1, z):
                    t.set(x, 0, z, 'sandstone')
        t.lantern(4, 1, 7, soul=False)
    S.crumble(t, 2, 3, 8, 9, 4, rnd, chance=0.25, depth=2)
    K.entry(t)
    return t


def sea_shrine(variant):
    """A small temple of the tide callers: a portico of prismarine, a figure holding the tide's lantern, an inscription;
    variant 0 keeps half its roof, variant 1 none."""
    rnd = random.Random(3100 + variant)
    t = Tpl(13, 11, 12)
    x0, x1, z0, z1 = 1, 11, 3, 10
    for x in range(3, 10):
        t.set(x, 0, 0, S.mat(PAVING, x, 0, 0))
        t.set(x, 0, 1, 'dark_prismarine')
        t.set(x, 0, 2, 'dark_prismarine')
        for y in range(1, 6):
            for z in (0, 1, 2):
                t.set(x, y, z, 'air')
    for x in (3, 9):
        h = 5 if variant == 0 or x == 3 else 2
        for y in range(1, h + 1):
            t.set(x, y, 1, 'prismarine' if y < h else 'sea_lantern')
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            t.set(x, 0, z, 'dark_prismarine' if (x + z) % 3 == 0 else S.mat(PAVING, x, 0, z))
            for y in range(1, 8):
                t.set(x, y, z, 'air')
    wall_top = 5 if variant == 0 else 3
    for y in range(1, wall_top + 1):
        for x in range(x0, x1 + 1):
            for z in (z0, z1):
                t.set(x, y, z, 'dark_prismarine' if x in (x0, x1, 6) else S.mat(BRICK, x, y, z))
        for z in range(z0, z1 + 1):
            for x in (x0, x1):
                t.set(x, y, z, 'dark_prismarine' if z in (z0, z1) else S.mat(BRICK, x, y, z))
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
            for side, x, f in ((0, x0 + k, 'east'), (1, x1 - k, 'west')):
                end = rnd.randint(z0 + 4, z1 + 1) if k else z1 + 1
                for z in range(z0 - 1, end + 1):
                    t.stairs(x, y, z, 'prismarine_brick_stairs', f)
        for z in range(z0 - 1, z0 + 4):
            t.slab(6, wall_top + 5, z, 'prismarine_brick_slab')
        for x in range(x0 + 1, x1):
            for k in range(4):
                if abs(x - 6) <= 4 - k:
                    t.set(x, wall_top + 1 + k, z0, 'prismarine_bricks')
        t.set(6, wall_top + 2, z0, 'sea_lantern')
    # inside: a figure of the tide raising its lantern, the inscription before it
    t.set(6, 1, 9, 'dark_prismarine')
    t.set(6, 2, 9, 'prismarine')
    t.set(6, 3, 9, 'prismarine')
    t.set(5, 3, 9, 'prismarine')
    t.set(7, 3, 9, 'prismarine')
    t.set(7, 4, 9, 'dark_prismarine')  # its raised arm (no wall block: the rot would leave the lantern hanging)
    t.set(7, 5, 9, 'sea_lantern')
    t.set(6, 4, 9, 'dark_prismarine')
    t.tablet(6, 1, 7, 'north', 'tide_shrine/tidecallers')
    t.lantern(4, 1, 8, soul=False)
    t.lantern(8, 1, 8, soul=False)
    S.rubble(t, 9, 5, 1, 1, RUBBLE, rnd, density=0.5, slabs='prismarine_brick_slab')
    S.crumble(t, x0, z0, x1, z1, 2, rnd, chance=0.2 if variant == 0 else 0.4, depth=2, y_max=wall_top)
    K.entry(t)
    return t


def cistern_hall(variant):
    """The hall over the vault, its stairwell at the back: a ruined hall of prismarine (variant 0: a fallen pillar across
    it; variant 1: sarcophagi of the drowned along its walls and a broken vault overhead)."""
    rnd = random.Random(4100 + variant)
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
                h = 6 if corner else max(1, int(2 + hn(x + z * 1.3) * (6 if variant else 4)))
                for y in range(1, h + 1):
                    t.set(x, y, z, 'dark_prismarine' if corner else S.mat(BRICK, x, y, z))
    for y in range(1, 4):
        for x in (5, 6, 7):
            t.set(x, y, 0, 'air')
    for (x, z) in ((3, 3), (9, 3), (3, 9), (9, 9)):
        h = 5 if (x, z) != (9, 3) else 1
        for y in range(1, h + 1):
            t.set(x, y, z, 'prismarine' if y < h else 'sea_lantern')
    for x in range(4, 9) if variant == 0 else ():
        t.set(x, 1, 4, 'prismarine')
    if variant == 1:
        for z in (4, 6):
            for x in (1, 2):
                t.set(x, 1, z, 'dark_prismarine')
            t.slab(1, 2, z, 'prismarine_brick_slab')
            t.slab(2, 2, z, 'prismarine_brick_slab')
        for x in range(1, 12):
            for y in range(1, 8):
                if t.empty(x, y, 0) and not (5 <= x <= 7 and y <= 3):
                    t.set(x, y, 0, S.mat(BRICK, x, y, 0))
            for z in range(1, rnd.randint(1, 5)):
                t.set(x, 7, z, 'dark_prismarine')
    for x in (4, 5, 6):
        t.set(x, 0, 6, 'air')
    for x in range(3, 8):
        t.set(x, 1, 7, 'prismarine_wall')
    for (x, z) in ((7, 6), (7, 5), (5, 5), (6, 5)):
        t.set(x, 1, z, 'prismarine_wall')
    t.set(3, 1, 7, 'dark_prismarine')
    t.set(7, 1, 5, 'dark_prismarine')
    t.set(3, 2, 7, 'sea_lantern')
    t.set(7, 2, 5, 'sea_lantern')
    t.jigsaw(5, 0, 6, 'down_north', K.DOWN, K.TOP, pool_id('vault_stairs'), 'minecraft:air')
    S.rubble(t, 10, 7, 1, 2, RUBBLE, rnd, density=0.4, slabs='prismarine_brick_slab', keep=lambda x, z: 0 < x < 12 and 0 < z < 12)
    K.entry(t)
    return t


def tide_gate(variant):
    """The arrival: a ruined arch with the tide's lantern (variant 0), or two obelisks and a cairn of coral (variant 1)."""
    rnd = random.Random(5100 + variant)
    t = Tpl(13, 12, 7)
    for x in range(3, 10):
        for z in range(7):
            t.set(x, 0, z, S.mat(PAVING, x, 0, z))
            for y in range(1, 4):
                t.set(x, y, z, 'air')
    if variant == 0:
        for x0 in (1, 10):
            for x in (x0, x0 + 1):
                for z in (2, 3):
                    for y in range(0, 8):
                        t.set(x, y, z, 'dark_prismarine' if y == 0 else S.mat(BRICK, x, y, z))
        S.arch(t, 1, 11, 2, 5, 3, BRICK, 'prismarine_brick_stairs', depth=2, axis='x')
        t.set(6, 9, 2, 'sea_lantern')
        t.set(6, 9, 3, 'sea_lantern')
        for x in range(8, 12):
            if rnd.random() < 0.5:
                t.clear(x, 9, 2)
    else:
        for x0 in (1, 10):
            for x in (x0, x0 + 1):
                for z in (2, 3):
                    t.set(x, 0, z, 'dark_prismarine')
                    t.set(x, 1, z, 'prismarine')
            h = 8 if x0 == 1 else 5
            for y in range(2, h):
                t.set(x0 if x0 == 1 else x0 + 1, y, 2, 'prismarine_bricks' if y % 3 else 'dark_prismarine')
            t.set(x0 if x0 == 1 else x0 + 1, h, 2, 'sea_lantern')
        for (x, z) in ((11, 5), (12, 5), (11, 6), (10, 5), (12, 6)):
            t.set(x, 0, z, 'sandstone' if (x + z) % 2 else 'prismarine')
        for (x, y, z) in ((11, 1, 5), (12, 1, 5), (11, 1, 6)):
            t.set(x, y, z, coral(rnd))
        t.set(11, 2, 5, 'dark_prismarine')
        t.set(11, 3, 5, 'sea_lantern')
    K.entry(t)
    return t


# ====================================================================== the vault (rigid, underground, sealed)
lantern_niche = K.niche('sea_lantern')


vroom = K.vault_room(VAULT_FLOOR, VAULT_WALL, 'prismarine_bricks')


VEINS = ('wet_sponge', 'dark_prismarine', 'prismarine', 'sea_lantern')


def ante(variant):
    rnd = random.Random(6100 + variant)
    exits = [('south', pool_id('vault_rooms'))] if variant == 0 else [('east', pool_id('vault_rooms'))]
    t = vroom(11, 7, 11, exits)
    for (x, z) in ((2, 2), (8, 2), (2, 8), (8, 8)):
        for y in range(1, 6):
            t.set(x, y, z, 'dark_prismarine' if y in (1, 5) else ('sea_lantern' if y == 3 else 'prismarine'))
    t.lantern(5, 5, 5, hanging=True, soul=False)
    if variant == 0:
        t.tablet(9, 1, 5, 'west', 'tide_shrine/sigil')
        t.chest(1, 1, 5, 'east', LOOT)
        t.guardian(5, 1, 7, 'minecraft:drowned')
        t.set(5, 1, 8, 'dark_prismarine')
        t.slab(5, 2, 8, 'prismarine_brick_slab')
    else:
        t.tablet(5, 1, 9, 'north', 'tide_shrine/sigil')
        t.chest(1, 1, 8, 'east', LOOT)
        t.guardian(3, 1, 5, 'minecraft:drowned')
        for x in (1, 2):
            t.set(x, 1, 2, 'dark_prismarine')
            t.slab(x, 2, 2, 'prismarine_brick_slab')
    K.veins(t, rnd, VEINS)
    return t


def corridor(variant):
    rnd = random.Random(7100 + variant)
    exit_side = ('south', 'east', 'west')[variant]
    t = vroom(5, 5, 7 if variant == 0 else 5, [(exit_side, pool_id('vault_rooms'))])
    t.lantern(2, 3, 3 if variant == 0 else 2, hanging=True, soul=False)
    if variant == 0:
        t.set(1, 1, 2, 'prismarine')
        t.slab(3, 1, 4, 'prismarine_slab')
        t.set(1, 1, 3, 'cobweb')
    K.veins(t, rnd, VEINS, 3)
    return t


def treasury():
    rnd = random.Random(8101)
    t = vroom(11, 7, 11, [])
    for (x, z) in ((3, 3), (7, 3), (3, 7), (7, 7)):
        for y in range(1, 6):
            t.set(x, y, z, 'dark_prismarine' if y < 5 else 'sea_lantern')
    t.chest(5, 1, 9, 'north', LOOT)
    t.chest(1, 1, 5, 'east', LOOT)
    t.tablet(9, 1, 5, 'west', 'tide_shrine/keepers')
    t.lantern(5, 5, 5, hanging=True, soul=False)
    t.guardian(4, 1, 5, NS + ':brine_crawler')
    t.guardian(6, 1, 6, NS + ':brine_crawler')
    K.veins(t, rnd, VEINS, 8)
    return t


def crypt():
    """The drowned crypt: sarcophagi of the drowned priests, two of them up again."""
    rnd = random.Random(8102)
    t = vroom(13, 6, 9, [('south', pool_id('vault_corridors'))])
    for x in (2, 4, 8, 10):
        for z in (2, 6):
            t.set(x, 1, z, 'dark_prismarine')
            t.slab(x, 2, z, 'prismarine_brick_slab')
    t.tablet(6, 1, 2, 'south', 'tide_shrine/sleeper')
    t.chest(11, 1, 4, 'west', LOOT)
    t.guardian(3, 1, 4, 'minecraft:drowned')
    t.guardian(9, 1, 4, 'minecraft:drowned')
    t.lantern(6, 4, 4, hanging=True, soul=False)
    t.set(1, 1, 7, 'cobweb')
    t.set(11, 4, 1, 'cobweb')
    K.veins(t, rnd, VEINS, 6)
    return t


def cistern():
    """The flooded cistern: a basin two blocks deep sunk into the floor (the room's two bottom layers are solid round it),
    sea grass and sea pickles on its sand, two guardians in its water. Sealed like every chamber."""
    rnd = random.Random(8103)
    base = 2
    t = vroom(11, base + 7, 11, [('east', pool_id('vault_corridors'))], base=base)
    for x in range(3, 8):
        for z in range(3, 8):
            t.set(x, 0, z, 'sand' if (x + z) % 3 else 'prismarine')
            for y in (1, 2):
                t.set(x, y, z, 'water', level=0)
            if (x * 5 + z * 3) % 4 == 0:
                t.set(x, 1, z, 'seagrass')
            elif (x + 2 * z) % 7 == 0:
                t.set(x, 1, z, 'sea_pickle', pickles=rnd.randint(1, 4), waterlogged='true')
    # a kerb of dark prismarine round the basin, sea lanterns at its corners
    for x in range(2, 9):
        for z in range(2, 9):
            if x in (2, 8) or z in (2, 8):
                t.set(x, base, z, 'sea_lantern' if (x, z) in ((2, 2), (8, 2), (2, 8), (8, 8)) else 'dark_prismarine')
    t.tablet(5, base + 1, 9, 'north', 'tide_shrine/tidecallers')
    t.chest(1, base + 1, 1, 'south', LOOT)
    t.guardian(4, 1, 4, 'minecraft:guardian')
    t.guardian(6, 1, 6, 'minecraft:guardian')
    t.lantern(5, base + 5, 5, hanging=True, soul=False)
    K.veins(t, rnd, VEINS, 6)
    return t


# ====================================================================== processors, pools, structure
def processors():
    sea = D.weighted(('seagrass', 6), (D.state('sea_pickle', pickles=2), 1), ('kelp', 2))
    under_fill = D.weighted(('prismarine_bricks', 4), ('prismarine', 3), ('dark_prismarine', 1))
    rubble_bottom = D.weighted(('prismarine', 2), ('mossy_cobblestone', 2), ('sandstone', 1))
    K.write_lists(D, P, core=[  # the core's weathering is baked into its templates (K.age)
        D.foundation(D.simple('dark_prismarine'), under_fill, rubble_bottom, top_depth=1, max_depth=40, solid_depth=64),
        D.cover(sea, 0.35, medium='water')])
    K.write_lists(D, P, ruin=[
        D.rules(D.rule('prismarine_bricks', 'prismarine', 0.08), D.rule('smooth_sandstone', 'sandstone', 0.12),
                D.rule('dark_prismarine', 'prismarine_bricks', 0.04)),
        D.block_rot(0.9, '#' + NS + ':ruin_fragile'),
        D.foundation(D.weighted(('prismarine_bricks', 3), ('dark_prismarine', 1)), under_fill, rubble_bottom,
                     D.weighted(('dark_prismarine', 3), ('prismarine_bricks', 1)), top_depth=1, max_depth=32, solid_depth=5,
                     stilt_spacing=4),
        D.cover(sea, 0.4, medium='water')])
    K.write_lists(D, P, path=[  # terrain_steps first (checks.run), then the piers (they pair blocks by index too)
        D.steps({'prismarine_bricks': 'prismarine_brick_stairs', 'prismarine': 'prismarine_stairs', 'dark_prismarine': 'dark_prismarine_stairs',
                 'smooth_sandstone': 'smooth_sandstone_stairs', 'cut_sandstone': 'sandstone_stairs', 'sandstone': 'sandstone_stairs'}),
        K.piers(D.weighted(('dark_prismarine', 3), ('prismarine_bricks', 1)), D.weighted(('prismarine_bricks', 3), ('prismarine', 2))),
        D.rules(D.rule('prismarine_bricks', 'prismarine', 0.1), D.rule('smooth_sandstone', 'sandstone', 0.12))])
    K.write_lists(D, P, vault=[
        D.rules(D.rule('prismarine_bricks', 'prismarine', 0.15), D.rule('prismarine_bricks', 'mossy_stone_bricks', 0.03),
                D.rule('dark_prismarine', 'prismarine_bricks', 0.06))])


def main():
    counts = {}

    def save(t, name):
        counts[name] = t.write(P + name)

    for v in range(3):
        save(core(v), 'core_%s' % 'abc'[v])
        save(core(v, compact=True), 'compact_core_%s' % 'abc'[v])
    save(path(111, 9, pool_id('buildings')), 'wing_path_a')
    save(path(112, 11, pool_id('buildings'), bend=1.5), 'wing_path_b')
    save(path(121, 10, pool_id('vault_hall')), 'vault_path_a')
    save(path(122, 12, pool_id('vault_hall'), bend=1.5), 'vault_path_b')
    save(path(131, 22, pool_id('approach_end')), 'approach_a')
    save(path(132, 24, pool_id('approach_end'), bend=2.0), 'approach_b')
    for v in range(2):
        save(lighthouse(v), 'lighthouse_%s' % 'ab'[v])
        save(sea_shrine(v), 'sea_shrine_%s' % 'ab'[v])
        save(cistern_hall(v), 'cistern_hall_%s' % 'ab'[v])
        save(tide_gate(v), 'tide_gate_%s' % 'ab'[v])
        save(ante(v), 'vault_ante_%s' % 'ab'[v])
    save(K.vault_stairs(VAULT_WALL, 'dark_prismarine', 'dark_prismarine', 'prismarine_brick_stairs', lantern_niche, pool_id('vault_entry')),
         'vault_stairs')
    for v in range(3):
        save(corridor(v), 'vault_corridor_%s' % 'abc'[v])
    save(treasury(), 'vault_treasury')
    save(crypt(), 'vault_crypt')
    save(cistern(), 'vault_cistern')
    save(K.cap(('prismarine_bricks', 'dark_prismarine', 'mossy_cobblestone'), 'minecraft:prismarine_bricks'), 'vault_cap')

    processors()
    core_p, ruin_p, path_p, vault_p = P + 'core', P + 'ruin', P + 'path', P + 'vault'
    D.pool(P + 'core', [D.element(P + 'core_' + v, 1, core_p) for v in 'abc'])
    D.pool(P + 'compact_core', [D.element(P + 'compact_core_' + v, 1, core_p) for v in 'abc'])
    D.pool(P + 'wings', [D.element(P + 'wing_path_a', 1, path_p, 'terrain_matching'), D.element(P + 'wing_path_b', 1, path_p, 'terrain_matching')])
    D.pool(P + 'vault_wing', [D.element(P + 'vault_path_a', 1, path_p, 'terrain_matching'), D.element(P + 'vault_path_b', 1, path_p, 'terrain_matching')])
    D.pool(P + 'approach', [D.element(P + 'approach_a', 1, path_p, 'terrain_matching'), D.element(P + 'approach_b', 1, path_p, 'terrain_matching')])
    D.pool(P + 'buildings', [D.element(P + n, 1, ruin_p) for n in ('lighthouse_a', 'lighthouse_b', 'sea_shrine_a', 'sea_shrine_b')])
    D.pool(P + 'vault_hall', [D.element(P + 'cistern_hall_a', 1, ruin_p), D.element(P + 'cistern_hall_b', 1, ruin_p)])
    D.pool(P + 'approach_end', [D.element(P + 'tide_gate_a', 1, ruin_p), D.element(P + 'tide_gate_b', 1, ruin_p)])
    D.pool(P + 'vault_stairs', [D.element(P + 'vault_stairs', 1, vault_p)])
    D.pool(P + 'vault_entry', [D.element(P + 'vault_ante_a', 1, vault_p), D.element(P + 'vault_ante_b', 1, vault_p)], fallback=P + 'vault_caps')
    D.pool(P + 'vault_corridors', [D.element(P + 'vault_corridor_a', 2, vault_p), D.element(P + 'vault_corridor_b', 1, vault_p),
                                   D.element(P + 'vault_corridor_c', 1, vault_p)], fallback=P + 'vault_caps')
    D.pool(P + 'vault_rooms', [D.element(P + n, 1, vault_p) for n in ('vault_treasury', 'vault_crypt', 'vault_cistern')], fallback=P + 'vault_caps')
    D.pool(P + 'vault_caps', [D.element(P + 'vault_cap', 1, vault_p)])

    # The skirt blends the land side into the core and the buildings (it fills only above the water and never cuts below
    # the sea's level); the site wants a shore: a quarter to three quarters of the core's samples under water, the floor at
    # the median of the water's top and the land's.
    # The buildings stand in the water on their foundations where the sea reaches them (no shore: in an ocean biome the
    # shore would be grass, islets of it round each building). The vault can lie in the open sea: no template block is
    # waterlogged by the world's water (a chest or lantern placed where the sea was would pour it into the sealed rooms).
    # The land side graded wide (fix round: a sheer bank behind the ring wall, a building in a terraced crater): margins of 24
    # and 20, and the land round the core rising at most 6 within 50.
    skirt = {'margin': 24, 'building_margin': 20, 'max_cut': 16, 'max_fill': 16, 'no_shore': ['ruins/tide/']}
    D.ruin_structure(SID, P + 'core', size=10, max_distance=80, terrain='none', ground_level=G, liquid_settings='ignore_waterlogging',
                     skirt=skirt, site=SITE, avoid=AVOID)
    # The compact fallback (second fix round: the tide was the rarest titan, about 3 % of cells): the same core without its
    # wings and approach, its cistern hall at the north gate; the same rules with more reach (the main refusal is no coast
    # within reach), the whole ruin within 64 of the altar, so it stays within 128 blocks of its chunk (40 + 64 + 8).
    D.ruin_structure(COMPACT, P + 'compact_core', size=10, max_distance=64, terrain='none', ground_level=G,
                     liquid_settings='ignore_waterlogging', skirt=skirt, site=dict(SITE, search_radius=40), avoid=AVOID)
    # Villages by the ruin's own 'avoid' (only village cells whose biome takes a village; vanilla's zone took 58 of 243 cells
    # whatever their biome). 19 to 1: vanilla draws by weight and tries the other when the drawn one finds no site, so the
    # compact is a fallback only; a cell where both fit gets the full shrine 19 times in 20.
    D.dump('worldgen/structure_set/' + SID, {
        'structures': [{'structure': NS + ':' + SID, 'weight': 19}, {'structure': NS + ':' + COMPACT, 'weight': 1}],
        'placement': {'type': 'minecraft:random_spread', 'spacing': 24, 'separation': 9, 'salt': 715261002}})
    D.dump('tags/worldgen/biome/has_structure/' + SID, {'values': BIOMES})
    D.dump('tags/worldgen/biome/has_structure/' + COMPACT, {'values': BIOMES})
    # The maps and the compass find either (ShrineMaps and StructureSurvey look the tag up).
    D.dump('tags/worldgen/structure/' + SID, {'values': [NS + ':' + SID, NS + ':' + COMPACT]})
    print('tide shrine ruin:', len(counts), 'templates,', sum(counts.values()), 'blocks')
    for k, v in counts.items():
        print('  %-22s %6d' % (k, v))
    checks.run()


SITE = {'search_radius': 24, 'search_step': 12, 'core_radius': 26, 'sample_step': 6, 'max_spread': 5,
        'outer_radius': 50, 'max_outer_rise': 6, 'max_outer_drop': 5, 'water': 'shore', 'level': 'surface', 'biome_share': 0.3,
        'min_y': 61, 'max_y': 68}
COMPACT = 'tide_shrine_compact'
AVOID = [('minecraft:villages', 8)]

if __name__ == '__main__':
    main()
