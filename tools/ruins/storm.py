"""The storm shrine as a ruin complex (Ruins 2.0, R-2a; spec docs/superpowers/specs/2026-11-29-ruins-2-design.md).

A wind-scoured mountaintop sanctum on the peaks and highlands: copper gone green, stone the lightning scarred black, broken
rods, wind-torn banners, a long stair up the slope.

Layout (top view, the core 71 x 71 centred on the altar; its ground an irregular disc of radius 31..37 at the floor's
height, the template's bottom layer):
  * arena core: the old storm shrine's fight floor, block for block (radius 15, calcite and copper pillars at 12 with
    their rods and amethyst, dais and altar). The Storm Titan's stage 2 drives six lightning rods into the floor in a ring
    7 blocks round it: that ring (2..12 blocks from the altar) holds nothing but floor, open to the sky;
  * fight ring (15.5 < r <= 24.5): scorched paving of tuff and deepslate, nothing over 1 block high (broken rods lying
    on the ground, scorch marks, fallen drums), four paved avenues;
  * outer ring (r 26.5..28.5): a broken wall of tuff bricks banded with copper, four gates with banner posts, rod towers
    on the diagonals (one struck to a stump), storm-caller statues at the north and south gates;
  * gates: north -> the vault wing (a path, then the conductor hall with its stairwell), south -> the approach (a long
    stair along the slope, then an arrival gate), east and west -> wings (a path, then a rod tower or a weather chapel);
  * vault: under the conductor hall a stair goes down 16 blocks into an antechamber (chest, the summoning tablet, a
    wisp), then corridors and up to three chambers (treasury, the capacitor hall of copper bulbs, the callers' crypt).
    Its guardians are storm wisps on watch (Guardian: no titan, they keep their post).

Every core, path, building and chamber comes in 2-3 variants. Run: python tools/ruins/storm.py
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

SID = 'storm_shrine'
P = 'ruins/storm/'
LOOT = NS + ':chests/ruins/storm_vault'
# The highlands (fix round: the shrines were too rare, and the Storm Titan is summoned only here): the peaks and windswept
# lands, meadows, savanna plateaus and cherry groves; frost's snowy peaks, slopes and groves are left to frost.
BIOMES = ['minecraft:jagged_peaks', 'minecraft:stony_peaks', 'minecraft:windswept_hills', 'minecraft:windswept_gravelly_hills',
          'minecraft:windswept_forest', 'minecraft:windswept_savanna', 'minecraft:savanna_plateau', 'minecraft:meadow',
          'minecraft:cherry_grove']

# ---------------------------------------------------------------------- materials
TUFF = S.mix(('tuff_bricks', 8), ('polished_tuff', 4), ('tuff', 2), ('cobbled_deepslate', 1))
COPPER = S.mix(('waxed_oxidized_cut_copper', 6), ('waxed_weathered_cut_copper', 3), ('waxed_oxidized_copper', 2))
WALL = S.mix(('tuff_bricks', 8), ('polished_tuff', 3), ('cracked_deepslate_bricks', 2), ('calcite', 1))
DARK = S.mix(('polished_deepslate', 4), ('deepslate_tiles', 3), ('cracked_deepslate_tiles', 2))
PAVING = S.mix(('tuff_bricks', 12), ('polished_tuff', 1), ('cobbled_deepslate', 1))
# The fight ring, calm (fix round): tuff bricks with a few polished ones (variants under 8 %), the terrace polished
# deepslate with a few tiles; a ring of weathered copper accents at 21 (ring()).
RING = S.mix(('tuff_bricks', 60), ('polished_tuff', 1))
TERRACE = S.mix(('polished_deepslate', 24), ('deepslate_tiles', 1))
# Bare rock in the broken edge's gaps (part of the floor, so the skirt levels them with it; no soil, so no tree grows
# there: a cherry tree in a gap reached into the fight ring, seen in the fix round's re-tour).
GAPS = S.mix(('stone', 5), ('andesite', 3), ('gravel', 2), ('tuff', 1))
SCORCH = S.mix(('smooth_basalt', 4), ('blackstone', 3), ('basalt', 2), ('cobbled_deepslate', 2))
RUBBLE = S.mix(('tuff', 4), ('tuff_bricks', 3), ('cobbled_deepslate', 3), ('calcite', 1), ('waxed_oxidized_cut_copper', 1))
EDGE = S.mix(('stone', 5), ('andesite', 4), ('tuff', 3), ('calcite', 2), ('cobblestone', 3), ('gravel', 1), ('cobbled_deepslate', 2))
VAULT_FLOOR = S.mix(('polished_deepslate', 5), ('deepslate_tiles', 4), ('cracked_deepslate_tiles', 2), ('polished_tuff', 2))
VAULT_WALL = S.mix(('tuff_bricks', 7), ('polished_tuff', 3), ('deepslate_bricks', 2), ('waxed_oxidized_cut_copper', 1))
BANNERS = ('cyan_wall_banner', 'light_gray_wall_banner', 'white_wall_banner', 'gray_wall_banner')


def pool_id(name):
    return K.pool_id(P, name)


# ====================================================================== the core
W = 71
C = 35
FIGHT = 15.5
RING_R = 24.5
WALL_IN, WALL_OUT = 26.5, 28.5
GATE_HALF = 8.0
EDGE_BAND = 3.5
ROD_RING = 7    # the Storm Titan's rods (StormTitan.ROD_RING): this ring, two blocks either way, stays open floor


DISC = K.Disc(C, FIGHT)
dist, on_avenue, lateral = DISC.dist, DISC.on_avenue, DISC.lateral


def old_arena(t):
    """The old storm shrine's fight floor, pillars (with their rods and amethyst), dais and altar, block for block (its
    floor layer to y = 0; its foundation layers: the foundation processor builds what is needed)."""
    K.old_arena(t, make_shrines.storm(), make_shrines.C, C, 0)


def broken_rod(t, x, y, z, rnd):
    """A lightning rod lying on the ground (snapped off a pillar)."""
    t.set(x, y, z, 'lightning_rod', facing=rnd.choice(('north', 'south', 'east', 'west')), powered='false', waterlogged='false')


def ring_floor(x, z, d):
    """The fight ring's floor: the terrace to 17.5, tuff bricks beyond, a copper accent every 20 degrees on the circle at 21."""
    if d <= 17.5:
        return S.mat(TERRACE, x, 0, z)
    if 20.5 < d <= 21.5 and round(math.degrees(math.atan2(z - C, x - C))) % 20 == 0:
        return 'waxed_weathered_cut_copper'
    return S.mat(RING, x, 0, z)


def core(variant, compact=False):
    """A core variant; compact: the fallback shrine's (fix round): no wings and no approach, the vault wing alone."""
    rnd = random.Random(1200 + variant)
    t = Tpl(W, 26, W)
    for x in range(W):
        for z in range(W):
            d = dist(x, z)
            if FIGHT < d <= RING_R:
                t.set(x, 0, z, ring_floor(x, z, d))
                # open to the arena's headroom (14) and one more: on a high, rough site no land is left in the ring
                for y in range(1, 16):
                    t.set(x, y, z, 'air')
    for x in range(W):
        for z in range(W):
            if not on_avenue(x, z):
                continue
            if compact and dist(x, z) > 30.5 and not (abs(x - C) <= 2 and z < C):
                continue  # the compact shrine: no wing or approach, its avenues end in the disc (the north one leads to the vault)
            t.set(x, 0, z, 'polished_deepslate' if lateral(x, z) == 2 and rnd.random() < 0.8 else S.mat(PAVING, x, 0, z))
            if dist(x, z) > RING_R:
                for y in range(1, 5):
                    t.set(x, y, z, 'air')
    # scorch marks: where the sky struck the ring, black stone in star-shaped splashes
    for i in range(3):
        a = rnd.uniform(0, 360)
        r = rnd.uniform(18, 23.5)
        cx, cz = C + math.cos(math.radians(a)) * r, C + math.sin(math.radians(a)) * r
        for x in range(int(cx) - 3, int(cx) + 4):
            for z in range(int(cz) - 3, int(cz) + 4):
                dd = math.hypot(x - cx, z - cz)
                ray = abs(math.sin(math.atan2(z - cz, x - cx) * 3 + i)) * 1.1
                if dd <= 0.9 + ray and FIGHT < dist(x, z) <= RING_R and not on_avenue(x, z, 2):
                    t.set(x, 0, z, S.mat(SCORCH, x, 0, z))
    old_arena(t)
    # -- the ring wall, broken by the wind, banded with copper, four gates
    hn = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=24)

    def wall_h(a):
        v = hn(a / 15.0)
        if v < 0.24:
            return rnd.choice((0, 1, 1))
        return int(2 + v * 6)
    gaps = [(g, GATE_HALF) for g in K.AXES.values()]
    S.ring_wall(t, C, C, WALL_IN, WALL_OUT, 0, wall_h, lambda x, y, z, r=None: 'polished_deepslate' if y == 0 else
                (S.mat(COPPER, x, y, z) if y == 3 else S.mat(WALL, x, y, z)), gaps=gaps, cap='tuff_brick_wall')
    for a in range(0, 360, 6):
        if hn(a / 15.0) < 0.3 and not any(abs((a - g + 180) % 360 - 180) <= GATE_HALF + 3 for g in K.AXES.values()):
            x = round(C + math.cos(math.radians(a)) * 25.5)
            z = round(C + math.sin(math.radians(a)) * 25.5)
            S.rubble(t, x, z, 1, 2, RUBBLE, rnd, density=0.5, slabs='tuff_brick_slab', stairs='tuff_brick_stairs',
                     keep=lambda xx, zz: dist(xx, zz) > RING_R + 0.5 and not on_avenue(xx, zz, 3))
    # -- gate pillars with banners and rods, arches over some gates, statues at the south and north gates
    arches = {0: ('south', 'north'), 1: ('south', 'east', 'west'), 2: ('south', 'north', 'west')}[variant % 3]
    for side in K.AXES:
        ux, uz = K.axis_vec(side)
        rx, rz = -uz, ux
        mid = 27.5
        tops = []
        for s in (-1, 1):
            px, pz = round(C + ux * mid + rx * 5 * s), round(C + uz * mid + rz * 5 * s)
            h = rnd.randint(6, 9) if side in arches else rnd.randint(3, 6)
            for i in (-1, 0, 1):
                for j in (-1, 0, 1):
                    for y in range(0, h):
                        name = 'polished_deepslate' if y == 0 else ('chiseled_tuff_bricks' if (i == 0 and j == 0 and y == h - 1) else
                                                                    (S.mat(COPPER, px + i, y, pz + j) if y == 2 else S.mat(TUFF, px + i, y, pz + j)))
                        t.set(px + i, y, pz + j, name)
            t.set(px, h, pz, 'lightning_rod', facing='up', powered='false', waterlogged='false')
            # a torn banner on the pillar's outer face, toward the gate's way out
            bx, bz = px + ux * 2, pz + uz * 2
            if h >= 4 and rnd.random() < 0.8:
                t.set(bx, h - 2, bz, rnd.choice(BANNERS), facing=side)
            tops.append(h)
        if side in arches:
            y0 = min(tops) - 3
            if ux:
                xg = round(C + ux * mid)
                S.arch(t, C - 4, C + 4, xg - 1, y0, 3, TUFF, 'tuff_brick_stairs', depth=3, axis='z')
                K.open_arch(t, C, 'z', xg - 1, y0, 0)
                t.set(xg, y0 + 4, C, 'waxed_weathered_chiseled_copper')
            else:
                zg = round(C + uz * mid)
                S.arch(t, C - 4, C + 4, zg - 1, y0, 3, TUFF, 'tuff_brick_stairs', depth=3, axis='x')
                K.open_arch(t, C, 'x', zg - 1, y0, 0)
                t.set(C, y0 + 4, zg, 'waxed_weathered_chiseled_copper')
        else:
            S.rubble(t, round(C + ux * 30), round(C + uz * 30), 1, 3, RUBBLE, rnd, density=0.45, slabs='tuff_slab',
                     stairs='tuff_stairs', keep=lambda xx, zz: dist(xx, zz) > RING_R + 0.5 and not on_avenue(xx, zz, 2))
    styles = [('priest', 'knight'), ('knight', 'priest'), ('priest', 'broken')][variant % 3]
    for side, style in zip(('south', 'north'), styles):
        ux, uz = K.axis_vec(side)
        rx, rz = -uz, ux
        for s in (-1, 1):
            sx, sz = round(C + ux * 30 + rx * 9 * s), round(C + uz * 30 + rz * 9 * s)
            st = style if s < 0 else ('priest' if style != 'priest' else 'knight')
            K.statue(t, sx, sz, 0, side, 'polished_tuff', 'polished_deepslate', 'waxed_oxidized_copper', st, 'tuff_brick_slab', 'tuff_brick_wall')
    # -- rod towers on the diagonals: hollow towers of tuff with a copper crown and a rod; one struck down to a stump
    heights = [15, 10, 13, 5]
    rnd.shuffle(heights)
    for k, (dx, dz) in enumerate(((1, 1), (-1, 1), (-1, -1), (1, -1))):
        cx, cz = round(C + dx * 21.5), round(C + dz * 21.5)
        door = 'west' if dx > 0 else 'east'
        h = heights[k]
        S.round_tower(t, cx, cz, 4, 0, h, lambda x, y, z, r=None: 'polished_deepslate' if y == 0 else
                      (S.mat(COPPER, x, y, z) if y % 5 == 4 else S.mat(WALL, x, y, z)), rnd, door=door, floor_mat=PAVING,
                      top_noise=2 + k % 2, interior_floors=(6,) if h > 10 else ())
        if h < 8:
            # struck: its top lies scattered, black with the strike
            S.rubble(t, cx - dx * 5, cz - dz * 2, 1, 3, SCORCH, rnd, density=0.4, slabs='tuff_slab',
                     keep=lambda xx, zz: dist(xx, zz) > RING_R + 0.5 and not on_avenue(xx, zz, 2))
    # -- the fight ring's low details (1 high at most): broken rods, stumps, fallen drums, copper bulbs in the ground
    for i in range(20):
        a = rnd.uniform(0, 360)
        r = rnd.uniform(18.5, 23.5)
        x, z = round(C + math.cos(math.radians(a)) * r), round(C + math.sin(math.radians(a)) * r)
        if on_avenue(x, z, 3) or not t.empty(x, 1, z):
            continue
        kind = rnd.random()
        if kind < 0.3:
            S.rubble(t, x, z, 1, 1, RUBBLE, rnd, density=0.5, slabs='tuff_brick_slab', stairs='tuff_brick_stairs',
                     keep=lambda xx, zz: FIGHT + 1 < dist(xx, zz) <= RING_R and not on_avenue(xx, zz, 2))
        elif kind < 0.55:
            broken_rod(t, x, 1, z, rnd)
        elif kind < 0.7:
            t.set(x, 1, z, rnd.choice(('chiseled_tuff', 'waxed_oxidized_copper', 'polished_deepslate')))
        elif kind < 0.9:
            ta = math.radians(a + 90)
            for k in (-1, 0, 1):
                xx, zz = round(x + math.cos(ta) * k), round(z + math.sin(ta) * k)
                if FIGHT + 1 < dist(xx, zz) <= RING_R and t.empty(xx, 1, zz) and not on_avenue(xx, zz, 2):
                    t.set(xx, 1, zz, 'calcite' if k else 'waxed_oxidized_cut_copper')
        else:
            t.set(x, 0, z, 'waxed_copper_bulb', lit='true', powered='false')  # a lamp sunk in the floor, still glowing
    edge = K.footprint(t, rnd, C, RING_R, lambda x, z: on_avenue(x, z, 2), base=30.5)
    for x in range(W):
        for z in range(W):
            if not t.empty(x, 0, z):
                continue
            d, r = dist(x, z), edge(x, z)
            if d > r:
                continue
            used = any(not t.empty(x, y, z) for y in range(1, t.h))
            if d > r - EDGE_BAND and not used and rnd.random() > (r - d) / EDGE_BAND:
                t.set(x, 0, z, S.mat(GAPS, x, 0, z))  # bare rock in the gaps, level with the floor (fix round)
                continue
            t.set(x, 0, z, S.mat(EDGE if d > r - EDGE_BAND else RING, x, 0, z))
    S.prune(t, 0, 0, W - 1, W - 1)
    K.age(t, rnd, AGING)
    K.clear_above(t, C, RING_R, 0)  # hills higher than the walls are carved off them
    K.clear_disc(t, C, edge, RING_R, 0)  # and the land inside the disc down to its floor
    t.jigsaw(C, 0, 0, 'north_up', K.GATE, K.PATH, pool_id('vault_wing'), 'minecraft:tuff_bricks')
    if not compact:
        t.jigsaw(C, 0, W - 1, 'south_up', K.GATE, K.PATH, pool_id('approach'), 'minecraft:tuff_bricks')
        t.jigsaw(W - 1, 0, C, 'east_up', K.GATE, K.PATH, pool_id('wings'), 'minecraft:tuff_bricks')
        t.jigsaw(0, 0, C, 'west_up', K.GATE, K.PATH, pool_id('wings'), 'minecraft:tuff_bricks')
    return t


AGING = {'minecraft:tuff_bricks': ('minecraft:polished_tuff', 0.02), 'minecraft:deepslate_tiles': ('minecraft:cracked_deepslate_tiles', 0.15),
         'minecraft:polished_deepslate': ('minecraft:cobbled_deepslate', 0.02), 'minecraft:calcite': ('minecraft:diorite', 0.04)}


# ====================================================================== paths (terrain matching)
def marker(t, x, z, rnd):
    t.set(x, 0, z, 'polished_deepslate')
    t.set(x, 1, z, 'tuff_brick_wall')
    if rnd.random() < 0.75:
        t.set(x, 2, z, 'lightning_rod', facing='up', powered='false', waterlogged='false')


def path(seed, length, exit_pool, bend=0.0):
    return K.path(seed, length, exit_pool, PAVING, 'polished_deepslate', marker, bend=bend, final='minecraft:tuff_bricks')


# ====================================================================== buildings (rigid, front to the north)
def rod_tower(variant):
    """A square tower of tuff with a stair up its walls: variant 0 stands with its copper crown and its rod, variant 1 was
    struck, its top blown off and its east wall burst."""
    rnd = random.Random(2200 + variant)
    t = Tpl(11, 19, 11)
    for x in range(3, 8):
        for z in range(0, 3):
            t.set(x, 0, z, S.mat(PAVING, x, 0, z))
            for y in range(1, 4):
                t.set(x, y, z, 'air')
    height = 14 if variant == 0 else 8
    S.square_tower(t, 2, 3, 7, 0, height, WALL, rnd, door='north', top_noise=2 if variant == 0 else 4, corner='polished_deepslate',
                   floor_mat=PAVING)
    steps = [(3, 1, 8, 'east'), (4, 2, 8, 'east'), (5, 3, 8, 'east'), (6, 4, 8, 'east'), (7, 5, 8, 'north'), (7, 6, 7, 'north'), (7, 7, 6, 'north')]
    for (x, y, z, f) in steps[:7 if variant == 0 else 4]:
        t.stairs(x, y, z, 'tuff_brick_stairs', f)
        for yy in range(1, y):
            t.set(x, yy, z, 'tuff_bricks')
    if variant == 0:
        for x in range(3, 8):
            for z in range(4, 7):
                if rnd.random() < 0.7 or x in (3, 7) or (x, z) == (5, 5) or z == 5:
                    t.slab(x, 7, z, 'tuff_brick_slab', 'top')
        t.lantern(5, 8, 5)
        # the copper crown on its corners and the rod on its tallest corner
        for x, z in ((2, 3), (8, 3), (2, 9), (8, 9)):
            t.set(x, height, z, 'waxed_oxidized_cut_copper')
        t.set(2, height + 1, 3, 'lightning_rod', facing='up', powered='false', waterlogged='false')
    else:
        for y in range(2, 8):
            for z in range(5, 9):
                if y > 2 + (z % 2):
                    t.clear(8, y, z)
        S.rubble(t, 9, 6, 1, 2, SCORCH, rnd, density=0.7, slabs='tuff_brick_slab', stairs='tuff_brick_stairs', max_h=2)
        for x in range(9, 11):
            for z in range(4, 9):
                if t.empty(x, 0, z) and t.get(x, 1, z):
                    t.set(x, 0, z, 'tuff')
        for (x, z) in ((3, 4), (4, 5), (6, 7)):
            t.set(x, 0, z, 'smooth_basalt')  # the strike's black mark on the floor
        broken_rod(t, 5, 1, 5, rnd)
        t.lantern(4, 1, 7)
    S.crumble(t, 2, 3, 8, 9, 4, rnd, chance=0.25, depth=2)
    if variant == 0:
        t.set(9, 5, 5, BANNERS[0], facing='east')  # torn, on the east wall
    K.entry(t)
    return t


def weather_chapel(variant):
    """The rod keepers' chapel: a portico, a copper roof (variant 0, half of it fallen in) or none (variant 1), a figure
    with a rod raised to the sky inside, the inscription before it."""
    rnd = random.Random(3200 + variant)
    t = Tpl(13, 11, 12)
    x0, x1, z0, z1 = 1, 11, 3, 10
    for x in range(3, 10):
        t.set(x, 0, 0, S.mat(PAVING, x, 0, 0))
        t.set(x, 0, 1, 'polished_deepslate')
        t.set(x, 0, 2, 'polished_deepslate')
        for y in range(1, 6):
            for z in (0, 1, 2):
                t.set(x, y, z, 'air')
    for x in (3, 9):
        h = 5 if variant == 0 or x == 3 else 2
        for y in range(1, h + 1):
            t.set(x, y, 1, 'polished_tuff' if y < h else 'waxed_weathered_chiseled_copper')
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            t.set(x, 0, z, 'polished_deepslate' if (x + z) % 3 == 0 else S.mat(PAVING, x, 0, z))
            for y in range(1, 8):
                t.set(x, y, z, 'air')
    wall_top = 5 if variant == 0 else 3
    for y in range(1, wall_top + 1):
        for x in range(x0, x1 + 1):
            for z in (z0, z1):
                t.set(x, y, z, 'polished_deepslate' if x in (x0, x1, 6) else (S.mat(COPPER, x, y, z) if y == 3 else S.mat(WALL, x, y, z)))
        for z in range(z0, z1 + 1):
            for x in (x0, x1):
                t.set(x, y, z, 'polished_deepslate' if z in (z0, z1) else (S.mat(COPPER, x, y, z) if y == 3 else S.mat(WALL, x, y, z)))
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
                    t.stairs(x, y, z, 'waxed_oxidized_cut_copper_stairs', f)
        for z in range(z0 - 1, z0 + 4):
            t.slab(6, wall_top + 5, z, 'waxed_oxidized_cut_copper_slab')
        for x in range(x0 + 1, x1):
            for k in range(4):
                if abs(x - 6) <= 4 - k:
                    t.set(x, wall_top + 1 + k, z0, 'tuff_bricks')
        t.set(6, wall_top + 2, z0, 'waxed_weathered_chiseled_copper')
    # inside: a figure raising a rod to the sky, the inscription before it
    t.set(6, 1, 9, 'polished_deepslate')
    t.set(6, 2, 9, 'polished_tuff')
    t.set(6, 3, 9, 'polished_tuff')
    t.set(5, 3, 9, 'polished_tuff')
    t.set(7, 3, 9, 'polished_tuff')
    t.set(6, 4, 9, 'waxed_oxidized_copper')
    t.set(7, 4, 9, 'polished_tuff')
    t.set(7, 5, 9, 'lightning_rod', facing='up', powered='false', waterlogged='false')
    t.tablet(6, 1, 7, 'north', 'storm_shrine/rodkeepers')
    t.lantern(4, 1, 8)
    t.lantern(8, 1, 8)
    t.set(x0 + 1, 2, 6, BANNERS[2], facing='east')  # on the west wall, inside
    S.rubble(t, 9, 5, 1, 1, RUBBLE, rnd, density=0.5, slabs='tuff_brick_slab')
    S.crumble(t, x0, z0, x1, z1, 2, rnd, chance=0.2 if variant == 0 else 0.4, depth=2, y_max=wall_top)
    K.entry(t)
    return t


def conductor_hall(variant):
    """The hall over the vault: copper grates in its floor, its stairwell at the back (variant 0: a fallen pillar; variant 1:
    the callers' biers along the walls and a broken vault of deepslate overhead)."""
    rnd = random.Random(4200 + variant)
    t = Tpl(13, 10, 13)
    for x in range(13):
        for z in range(13):
            t.set(x, 0, z, S.mat(PAVING if variant == 0 else VAULT_FLOOR, x, 0, z))
            for y in range(1, 9):
                t.set(x, y, z, 'air')
    for (x, z) in ((2, 2), (10, 2), (2, 10), (10, 10), (6, 2), (2, 6), (10, 6)):
        t.set(x, 0, z, 'waxed_oxidized_cut_copper')
    hn = S.Noise1D(rnd.randrange(1 << 30), scale=2.0)
    for x in range(13):
        for z in range(13):
            if x in (0, 12) or z in (0, 12):
                corner = x in (0, 12) and z in (0, 12)
                h = 6 if corner else max(1, int(2 + hn(x + z * 1.3) * (6 if variant else 4)))
                for y in range(1, h + 1):
                    t.set(x, y, z, 'polished_deepslate' if corner else (S.mat(COPPER, x, y, z) if y == 4 else S.mat(WALL, x, y, z)))
    for y in range(1, 4):
        for x in (5, 6, 7):
            t.set(x, y, 0, 'air')
    for (x, z) in ((3, 3), (9, 3), (3, 9), (9, 9)):
        h = 5 if (x, z) != (9, 3) else 1
        for y in range(1, h + 1):
            t.set(x, y, z, 'calcite' if y < h else 'waxed_weathered_chiseled_copper')
    for x in range(4, 9) if variant == 0 else ():
        t.set(x, 1, 4, 'calcite')
    if variant == 1:
        for z in (4, 6):
            for x in (1, 2):
                t.set(x, 1, z, 'deepslate_tiles')
            t.slab(1, 2, z, 'waxed_oxidized_cut_copper_slab')
            t.slab(2, 2, z, 'waxed_oxidized_cut_copper_slab')
        for x in range(1, 12):
            for y in range(1, 8):
                if t.empty(x, y, 0) and not (5 <= x <= 7 and y <= 3):
                    t.set(x, y, 0, S.mat(WALL, x, y, 0))
            for z in range(1, rnd.randint(1, 5)):
                t.set(x, 7, z, 'deepslate_tiles')
    for x in (4, 5, 6):
        t.set(x, 0, 6, 'air')
    for x in range(3, 8):
        t.set(x, 1, 7, 'tuff_brick_wall')
    for (x, z) in ((7, 6), (7, 5), (5, 5), (6, 5)):
        t.set(x, 1, z, 'tuff_brick_wall')
    t.set(3, 1, 7, 'chiseled_tuff_bricks')
    t.set(7, 1, 5, 'chiseled_tuff_bricks')
    t.lantern(3, 2, 7)
    t.lantern(7, 2, 5)
    t.jigsaw(5, 0, 6, 'down_north', K.DOWN, K.TOP, pool_id('vault_stairs'), 'minecraft:air')
    S.rubble(t, 10, 7, 1, 2, RUBBLE, rnd, density=0.4, slabs='tuff_brick_slab', keep=lambda x, z: 0 < x < 12 and 0 < z < 12)
    K.entry(t)
    return t


def storm_gate(variant):
    """The arrival at the top of the stair: a ruined arch with a copper keystone (variant 0), or two rod obelisks with a
    cairn and a banner (variant 1)."""
    rnd = random.Random(5200 + variant)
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
                        t.set(x, y, z, 'polished_deepslate' if y == 0 else S.mat(TUFF, x, y, z))
        S.arch(t, 1, 11, 2, 5, 3, TUFF, 'tuff_brick_stairs', depth=2, axis='x')
        t.set(6, 9, 2, 'waxed_weathered_chiseled_copper')
        t.set(6, 9, 3, 'waxed_weathered_chiseled_copper')
        for x in range(8, 12):
            if rnd.random() < 0.5:
                t.clear(x, 9, 2)
        t.set(1, 8, 2, 'lightning_rod', facing='up', powered='false', waterlogged='false')
        t.set(1, 6, 1, BANNERS[0], facing='north')
    else:
        for x0 in (1, 10):
            for x in (x0, x0 + 1):
                for z in (2, 3):
                    t.set(x, 0, z, 'polished_deepslate')
                    t.set(x, 1, z, 'polished_tuff')
            h = 8 if x0 == 1 else 5
            xo = x0 if x0 == 1 else x0 + 1
            for y in range(2, h):
                t.set(xo, y, 2, 'waxed_oxidized_copper' if y % 3 == 0 else 'tuff_bricks')
            t.set(xo, h, 2, 'lightning_rod', facing='up', powered='false', waterlogged='false')
        t.set(1, 5, 1, BANNERS[1], facing='north')
        for (x, z) in ((11, 5), (12, 5), (11, 6), (10, 5), (12, 6)):
            t.set(x, 0, z, 'cobbled_deepslate' if (x + z) % 2 else 'tuff')
        for (x, y, z) in ((11, 1, 5), (12, 1, 5), (11, 1, 6), (11, 2, 5)):
            t.set(x, y, z, 'cobbled_deepslate')
        t.lantern(11, 3, 5)
    K.entry(t)
    return t


# ====================================================================== the vault
lantern_niche = K.niche('waxed_copper_bulb', lit='true', powered='false')


vroom = K.vault_room(VAULT_FLOOR, VAULT_WALL, 'tuff_bricks')


VEINS = ('waxed_oxidized_copper', 'waxed_weathered_copper', 'amethyst_block', 'smooth_basalt')


def wisp(t, x, y, z):
    t.guardian(x, y, z, NS + ':storm_wisp')


def ante(variant):
    rnd = random.Random(6200 + variant)
    exits = [('south', pool_id('vault_rooms'))] if variant == 0 else [('east', pool_id('vault_rooms'))]
    t = vroom(11, 7, 11, exits)
    for (x, z) in ((2, 2), (8, 2), (2, 8), (8, 8)):
        for y in range(1, 6):
            t.set(x, y, z, 'polished_deepslate' if y in (1, 5) else ('waxed_oxidized_copper' if y == 3 else 'calcite'))
    t.lantern(5, 5, 5, hanging=True)
    if variant == 0:
        t.tablet(9, 1, 5, 'west', 'storm_shrine/sigil')
        t.chest(1, 1, 5, 'east', LOOT)
        wisp(t, 5, 2, 7)
        t.set(5, 1, 8, 'polished_deepslate')
        t.slab(5, 2, 8, 'waxed_oxidized_cut_copper_slab')
    else:
        t.tablet(5, 1, 9, 'north', 'storm_shrine/sigil')
        t.chest(1, 1, 8, 'east', LOOT)
        wisp(t, 3, 2, 5)
        for x in (1, 2):
            t.set(x, 1, 2, 'deepslate_tiles')
            t.slab(x, 2, 2, 'waxed_oxidized_cut_copper_slab')
    K.veins(t, rnd, VEINS)
    return t


def corridor(variant):
    rnd = random.Random(7200 + variant)
    exit_side = ('south', 'east', 'west')[variant]
    t = vroom(5, 5, 7 if variant == 0 else 5, [(exit_side, pool_id('vault_rooms'))])
    t.lantern(2, 3, 3 if variant == 0 else 2, hanging=True)
    if variant == 0:
        t.set(1, 1, 2, 'cobbled_deepslate')
        t.slab(3, 1, 4, 'tuff_slab')
        broken_rod(t, 2, 1, 5, rnd)
    K.veins(t, rnd, VEINS, 3)
    return t


def treasury():
    rnd = random.Random(8201)
    t = vroom(11, 7, 11, [])
    for (x, z) in ((3, 3), (7, 3), (3, 7), (7, 7)):
        for y in range(1, 6):
            t.set(x, y, z, 'polished_deepslate' if y < 5 else 'waxed_weathered_chiseled_copper')
    t.chest(5, 1, 9, 'north', LOOT)
    t.chest(1, 1, 5, 'east', LOOT)
    t.tablet(9, 1, 5, 'west', 'storm_shrine/keepers')
    t.lantern(5, 5, 5, hanging=True)
    wisp(t, 4, 2, 5)
    wisp(t, 6, 2, 6)
    K.veins(t, rnd, VEINS, 8)
    return t


def capacitor():
    """The capacitor hall: rows of copper bulbs that still glow, amethyst growing from its floor, two wisps."""
    rnd = random.Random(8202)
    t = vroom(11, 8, 11, [('east', pool_id('vault_corridors'))])
    for x in (2, 4, 6, 8):
        for z in (2, 8):
            t.set(x, 1, z, 'polished_deepslate')
            t.set(x, 2, z, 'waxed_copper_bulb', lit='true', powered='false')
            t.set(x, 3, z, 'waxed_oxidized_cut_copper_slab', type='bottom', waterlogged='false')
    t.set(5, 1, 5, 'amethyst_block')
    t.set(5, 2, 5, 'amethyst_cluster', facing='up', waterlogged='false')
    t.set(3, 1, 5, 'budding_amethyst')
    t.set(3, 2, 5, 'large_amethyst_bud', facing='up', waterlogged='false')
    t.tablet(5, 1, 9, 'north', 'storm_shrine/rodkeepers')
    t.chest(1, 1, 1, 'south', LOOT)
    wisp(t, 7, 2, 6)
    wisp(t, 3, 2, 3)
    K.veins(t, rnd, VEINS, 6)
    return t


def crypt():
    rnd = random.Random(8203)
    t = vroom(13, 6, 9, [('south', pool_id('vault_corridors'))])
    for x in (2, 4, 8, 10):
        for z in (2, 6):
            t.set(x, 1, z, 'deepslate_tiles')
            t.slab(x, 2, z, 'waxed_oxidized_cut_copper_slab')
    t.tablet(6, 1, 2, 'south', 'storm_shrine/sleeper')
    t.chest(11, 1, 4, 'west', LOOT)
    wisp(t, 3, 2, 4)
    wisp(t, 9, 2, 4)
    t.lantern(6, 4, 4, hanging=True)
    t.set(1, 1, 7, 'cobweb')
    t.set(11, 4, 1, 'cobweb')
    K.veins(t, rnd, VEINS, 6)
    return t


# ====================================================================== processors, pools, structure
def processors():
    stone_fill = D.weighted(('cobblestone', 5), ('stone', 4), ('andesite', 1))
    rubble_bottom = D.weighted(('cobblestone', 3), ('cobbled_deepslate', 2), ('tuff', 1))
    K.write_lists(D, P, core=[
        D.foundation(D.weighted(('tuff_bricks', 3), ('cobbled_deepslate', 2), ('polished_tuff', 1)), stone_fill, rubble_bottom,
                     top_depth=1, max_depth=24, solid_depth=64)])
    K.write_lists(D, P, ruin=[
        D.rules(D.rule('tuff_bricks', 'polished_tuff', 0.08), D.rule('deepslate_tiles', 'cracked_deepslate_tiles', 0.15),
                D.rule('waxed_oxidized_cut_copper', 'waxed_weathered_cut_copper', 0.15)),
        D.block_rot(0.9, '#' + NS + ':ruin_fragile'),
        D.foundation(D.weighted(('tuff_bricks', 3), ('cobbled_deepslate', 2)), stone_fill, rubble_bottom,
                     D.weighted(('tuff_bricks', 3), ('polished_deepslate', 1)), top_depth=1, max_depth=32, solid_depth=5,
                     stilt_spacing=4)])
    K.write_lists(D, P, path=[
        D.steps({'tuff_bricks': 'tuff_brick_stairs', 'polished_tuff': 'polished_tuff_stairs', 'deepslate_tiles': 'deepslate_tile_stairs',
                 'cobbled_deepslate': 'cobbled_deepslate_stairs', 'calcite': 'diorite_stairs', 'polished_deepslate': 'polished_deepslate_stairs'}),
        D.rules(D.rule('tuff_bricks', 'cobbled_deepslate', 0.1), D.rule('deepslate_tiles', 'cracked_deepslate_tiles', 0.12))])
    K.write_lists(D, P, vault=[
        D.rules(D.rule('tuff_bricks', 'polished_tuff', 0.15), D.rule('deepslate_tiles', 'cracked_deepslate_tiles', 0.2),
                D.rule('deepslate_bricks', 'cracked_deepslate_bricks', 0.2))])


def main():
    counts = {}

    def save(t, name):
        counts[name] = t.write(P + name)

    for v in range(3):
        save(core(v), 'core_%s' % 'abc'[v])
    for v in range(3):
        save(core(v, compact=True), 'compact_core_%s' % 'abc'[v])
    save(path(211, 9, pool_id('buildings')), 'wing_path_a')
    save(path(212, 11, pool_id('buildings'), bend=1.5), 'wing_path_b')
    save(path(221, 10, pool_id('vault_hall')), 'vault_path_a')
    save(path(222, 12, pool_id('vault_hall'), bend=1.5), 'vault_path_b')
    save(path(231, 24, pool_id('approach_end'), bend=1.0), 'approach_a')
    save(path(232, 27, pool_id('approach_end'), bend=2.5), 'approach_b')
    for v in range(2):
        save(rod_tower(v), 'rod_tower_%s' % 'ab'[v])
        save(weather_chapel(v), 'weather_chapel_%s' % 'ab'[v])
        save(conductor_hall(v), 'conductor_hall_%s' % 'ab'[v])
        save(storm_gate(v), 'storm_gate_%s' % 'ab'[v])
        save(ante(v), 'vault_ante_%s' % 'ab'[v])
    save(K.vault_stairs(VAULT_WALL, 'polished_deepslate', 'polished_deepslate', 'tuff_brick_stairs', lantern_niche, pool_id('vault_entry')),
         'vault_stairs')
    for v in range(3):
        save(corridor(v), 'vault_corridor_%s' % 'abc'[v])
    save(treasury(), 'vault_treasury')
    save(capacitor(), 'vault_capacitor')
    save(crypt(), 'vault_crypt')
    save(K.cap(('tuff_bricks', 'cobbled_deepslate', 'waxed_oxidized_copper'), 'minecraft:tuff_bricks'), 'vault_cap')

    processors()
    core_p, ruin_p, path_p, vault_p = P + 'core', P + 'ruin', P + 'path', P + 'vault'
    D.pool(P + 'core', [D.element(P + 'core_' + v, 1, core_p) for v in 'abc'])
    D.pool(P + 'compact_core', [D.element(P + 'compact_core_' + v, 1, core_p) for v in 'abc'])
    D.pool(P + 'wings', [D.element(P + 'wing_path_a', 1, path_p, 'terrain_matching'), D.element(P + 'wing_path_b', 1, path_p, 'terrain_matching')])
    D.pool(P + 'vault_wing', [D.element(P + 'vault_path_a', 1, path_p, 'terrain_matching'), D.element(P + 'vault_path_b', 1, path_p, 'terrain_matching')])
    D.pool(P + 'approach', [D.element(P + 'approach_a', 1, path_p, 'terrain_matching'), D.element(P + 'approach_b', 1, path_p, 'terrain_matching')])
    D.pool(P + 'buildings', [D.element(P + n, 1, ruin_p) for n in ('rod_tower_a', 'rod_tower_b', 'weather_chapel_a', 'weather_chapel_b')])
    D.pool(P + 'vault_hall', [D.element(P + 'conductor_hall_a', 1, ruin_p), D.element(P + 'conductor_hall_b', 1, ruin_p)])
    D.pool(P + 'approach_end', [D.element(P + 'storm_gate_a', 1, ruin_p), D.element(P + 'storm_gate_b', 1, ruin_p)])
    D.pool(P + 'vault_stairs', [D.element(P + 'vault_stairs', 1, vault_p)])
    D.pool(P + 'vault_entry', [D.element(P + 'vault_ante_a', 1, vault_p), D.element(P + 'vault_ante_b', 1, vault_p)], fallback=P + 'vault_caps')
    D.pool(P + 'vault_corridors', [D.element(P + 'vault_corridor_a', 2, vault_p), D.element(P + 'vault_corridor_b', 1, vault_p),
                                   D.element(P + 'vault_corridor_c', 1, vault_p)], fallback=P + 'vault_caps')
    D.pool(P + 'vault_rooms', [D.element(P + n, 1, vault_p) for n in ('vault_treasury', 'vault_capacitor', 'vault_crypt')], fallback=P + 'vault_caps')
    D.pool(P + 'vault_caps', [D.element(P + 'vault_cap', 1, vault_p)])

    # The set's frost and village zones are the ruin's own 'avoid' (ruins.RuinStructure.Avoid: only cells whose biome takes
    # a frost shrine or a village count; vanilla's exclusion zone took 102 of 243 mountain cells whatever their biome).
    skirt = {'margin': 16, 'building_margin': 16, 'max_cut': 16, 'max_fill': 16}
    # a wider search (40) finds the storm biomes' patches; the 128-block range: 72 + 40 + 16 (the vault needs the 72)
    D.ruin_structure(SID, P + 'core', size=10, max_distance=72, terrain='none', skirt=skirt, site=SITE, avoid=AVOID)
    # The compact fallback (fix round): the same core without its wings and approach, its vault wing alone, on rougher land.
    # Vanilla tries the set's structures in turn (by weight, ChunkGenerator.createStructures), so where the full shrine
    # finds no site the compact one gets its chance.
    D.ruin_structure(COMPACT, P + 'compact_core', size=10, max_distance=72, terrain='none', skirt=skirt, site=COMPACT_SITE, avoid=AVOID)
    # 19 to 1 (second fix round): vanilla draws by weight and tries the other when the drawn one finds no site, so the
    # compact is a fallback only; a cell where both fit gets the full shrine 19 times in 20.
    D.dump('worldgen/structure_set/' + SID, {
        'structures': [{'structure': NS + ':' + SID, 'weight': 19}, {'structure': NS + ':' + COMPACT, 'weight': 1}],
        'placement': {'type': 'minecraft:random_spread', 'spacing': 24, 'separation': 9, 'salt': 715261003}})
    D.dump('tags/worldgen/biome/has_structure/' + SID, {'values': BIOMES})
    D.dump('tags/worldgen/biome/has_structure/' + COMPACT, {'values': BIOMES})
    # The maps and the compass find either (ShrineMaps and StructureSurvey look the tag up).
    D.dump('tags/worldgen/structure/' + SID, {'values': [NS + ':' + SID, NS + ':' + COMPACT]})
    print('storm shrine ruin:', len(counts), 'templates,', sum(counts.values()), 'blocks')
    for k, v in counts.items():
        print('  %-22s %6d' % (k, v))
    checks.run()


# On high ground (fix round: all three first sites were rolling meadows): the core at most a block under the median of the
# land round it, the higher candidates first; the land may fall away round it (a ridge, a shoulder), the approach climbs.
SITE = {'search_radius': 40, 'search_step': 12, 'core_radius': 26, 'sample_step': 6, 'max_spread': 6, 'outer_radius': 44,
        'max_outer_rise': 10, 'max_outer_drop': 14, 'water': 'dry', 'biome_share': 0.5, 'min_y': 78,
        'high_ground': {'max_below': 1, 'weight': 1.5}}
COMPACT = 'storm_shrine_compact'
COMPACT_SITE = {'search_radius': 40, 'search_step': 12, 'core_radius': 26, 'sample_step': 6, 'max_spread': 13, 'outer_radius': 44,
                'max_outer_rise': 20, 'max_outer_drop': 20, 'water': 'dry', 'biome_share': 0.2, 'min_y': 70}
AVOID = [(NS + ':frost_shrine', 6), ('minecraft:villages', 8)]

if __name__ == '__main__':
    main()
