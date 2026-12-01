"""The magma shrine as a ruin complex (Ruins 2.0, R-2a; spec docs/superpowers/specs/2026-11-29-ruins-2-design.md).

A sunken forge-temple of the titans out on the Nether's lava sea: blackstone and basalt, magma veins, gilded traces, broken
anvils, chains over the lava. The Nether has a ceiling, so: a fixed floor height (site fixed_y 31, the lava sea's top), no
skirt, no terrain matching pieces and no terrain steps; every piece is rigid and joins the next jigsaw to jigsaw, and the
foundations stand on purpose (basalt stilts down through the lava to its bed, only their top layer where it is too deep).
The site wants the lava sea (the 'open' rule: the floor's height a fluid or air with air over it, not netherrack).

Layout (top view, the core 71 x 71 centred on the altar; its floor an irregular disc of radius 31..37 at the lava's top):
  * arena core: the old magma shrine's fight floor, block for block (radius 15: polished blackstone, its bricks, gilded
    blackstone and magma rings; basalt pillars at 12 with their lava cauldrons, dais and altar). The Magma Titan's stage-2
    cracks turn the shrine's own floor (polished blackstone and its bricks, gilded blackstone) within 16 blocks of home
    into magma, natural ground anywhere: the terrace round the floor is shrine floor to 16, the ring beyond it natural
    blackstone, basalt and netherrack. Its fist charge needs solid ground to run on and land beside: the floor is solid to
    31 blocks and more, a rim knockback lands on;
  * fight ring (15.5 < r <= 24.5): nothing over 1 block high (broken anvils, basalt stumps, gilded chunks), four avenues;
  * outer ring (r 26.5..28.5): a broken wall of blackstone bricks with gilded traces and magma veins, four gates topped
    with lava cauldrons, forge towers on the diagonals, titan statues with magma heads at the north and south gates, and
    broken beams reaching out over the lava with chains hanging from them;
  * gates: north -> the vault wing (a causeway, then the crucible hall with its stairwell), south -> the approach (a long
    causeway, then an arrival gate), east and west -> wings (a causeway, then a forge tower or a forge shrine). The
    causeways are rigid, level with the floor, on basalt stilts over the lava (where they meet the shore they cut through
    it as a passage);
  * vault: under the crucible hall a stair goes down 16 blocks into a sealed antechamber (chest, the summoning tablet, a
    brood on watch), then corridors and up to three chambers (treasury, forge hall, the crucible with its lava basin).

Every core, path, building and chamber comes in 2-3 variants. Run: python tools/ruins/magma.py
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
import titan_kit as K  # noqa: E402
from tpl import NS, Tpl  # noqa: E402
import make_shrines  # noqa: E402

SID = 'magma_shrine'
P = 'ruins/magma/'
LOOT = NS + ':chests/ruins/magma_vault'
# The nether wastes only: in the basalt deltas the biome's own features (basalt columns and deltas, placed after the
# structures) grew up through the fight ring (one find: 4144 blocks in it); the wastes hold the big lava seas.
BIOMES = ['minecraft:nether_wastes']
FIXED_Y = 31    # the lava sea's top: the floor replaces it

# ---------------------------------------------------------------------- materials
BRICK = S.mix(('polished_blackstone_bricks', 8), ('cracked_polished_blackstone_bricks', 3), ('blackstone', 2))
DARK = S.mix(('blackstone', 5), ('polished_blackstone', 3), ('basalt', 2))
PAVING = S.mix(('polished_blackstone_bricks', 6), ('blackstone', 3), ('polished_blackstone', 2), ('cracked_polished_blackstone_bricks', 2),
               ('polished_basalt', 1))
# Within 16 blocks of the altar the Magma Titan cracks its shrine's floor: polished blackstone, its bricks, gilded blackstone.
TERRACE = S.mix(('polished_blackstone_bricks', 5), ('polished_blackstone', 3), ('cracked_polished_blackstone_bricks', 2), ('gilded_blackstone', 1))
# Beyond 16 only natural ground cracks (#minecraft:base_stone_nether: netherrack, basalt, blackstone) and magma counts as done.
# Magma blocks burn whoever stands on them: about 2 % in the fight ring (second fix round; 8 % before), 8 % beyond (EDGE).
RING = S.mix(('blackstone', 30), ('basalt', 15), ('netherrack', 10), ('magma_block', 1))
RUBBLE = S.mix(('blackstone', 4), ('polished_blackstone_bricks', 3), ('basalt', 2), ('cracked_polished_blackstone_bricks', 2), ('gilded_blackstone', 1))
EDGE = S.mix(('blackstone', 5), ('basalt', 3), ('netherrack', 3), ('magma_block', 1), ('cracked_polished_blackstone_bricks', 2))
VAULT_FLOOR = S.mix(('polished_blackstone', 5), ('polished_blackstone_bricks', 4), ('cracked_polished_blackstone_bricks', 2), ('polished_basalt', 1))
VAULT_WALL = S.mix(('polished_blackstone_bricks', 7), ('cracked_polished_blackstone_bricks', 3), ('blackstone', 2), ('gilded_blackstone', 1))


def pool_id(name):
    return K.pool_id(P, name)


# ====================================================================== the core
W = 71
C = 35
FIGHT = 15.5
SHRINE_R = 16.0  # MagmaTitan.SHRINE_RADIUS: its own floor cracks within this of home
RING_R = 24.5
WALL_IN, WALL_OUT = 26.5, 28.5
GATE_HALF = 8.0
EDGE_BAND = 3.5
HEADROOM = 14   # RuinArena.core's headroom: the fight ring is clear up to here


DISC = K.Disc(C, FIGHT)
dist, on_avenue, lateral = DISC.dist, DISC.on_avenue, DISC.lateral


def old_arena(t):
    """The old magma shrine's fight floor, pillars (with their lava cauldrons and shroomlights), dais and altar, block for
    block (its floor layer to y = 0; its basalt foundation under the floor: the stilts carry the floor now)."""
    K.old_arena(t, make_shrines.magma(), make_shrines.C, C, 0)


def core(variant):
    rnd = random.Random(1300 + variant)
    t = Tpl(W, 24, W)
    for x in range(W):
        for z in range(W):
            d = dist(x, z)
            if FIGHT < d <= RING_R:
                t.set(x, 0, z, S.mat(TERRACE if d <= SHRINE_R else RING, x, 0, z))
                # Under the Nether's ceiling an overhang of netherrack can reach over the sea: the whole fight ring is
                # kept open to the arena's headroom (14 over the floor), the rest of the disc to 8 (walls and towers go
                # in afterwards). On the open sea this changes nothing (air for air).
                for y in range(1, HEADROOM + 2):
                    t.set(x, y, z, 'air')
            elif RING_R < d <= 30.5:
                for y in range(1, 9):
                    t.set(x, y, z, 'air')
    for x in range(W):
        for z in range(W):
            if not on_avenue(x, z):
                continue
            # the avenues: shrine floor where it cracks (to 16), natural blackstone beyond, edged with polished blackstone
            if dist(x, z) <= SHRINE_R:
                name = S.mat(TERRACE, x, 0, z)
            else:
                name = 'polished_blackstone' if lateral(x, z) == 2 and rnd.random() < 0.8 else S.mat(PAVING, x, 0, z)
                if dist(x, z) <= RING_R and name not in ('blackstone', 'basalt', 'netherrack', 'magma_block'):
                    name = 'blackstone'  # the fight ring cracks: natural ground there
            t.set(x, 0, z, name)
            if dist(x, z) > RING_R:
                for y in range(1, 5):
                    t.set(x, y, z, 'air')
    old_arena(t)
    hn = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=24)

    def wall_h(a):
        v = hn(a / 15.0)
        if v < 0.24:
            return rnd.choice((0, 1, 1))
        return int(2 + v * 6)
    gaps = [(g, GATE_HALF) for g in K.AXES.values()]
    S.ring_wall(t, C, C, WALL_IN, WALL_OUT, 0, wall_h, lambda x, y, z, r=None: 'polished_blackstone' if y == 0 else
                ('gilded_blackstone' if y == 3 and (x * 3 + z) % 5 == 0 else ('magma_block' if (x + 2 * z) % 11 == 0 else S.mat(BRICK, x, y, z))),
                gaps=gaps, cap='polished_blackstone_brick_wall')
    for a in range(0, 360, 6):
        if hn(a / 15.0) < 0.3 and not any(abs((a - g + 180) % 360 - 180) <= GATE_HALF + 3 for g in K.AXES.values()):
            x = round(C + math.cos(math.radians(a)) * 25.5)
            z = round(C + math.sin(math.radians(a)) * 25.5)
            S.rubble(t, x, z, 1, 2, RUBBLE, rnd, density=0.5, slabs='polished_blackstone_brick_slab', stairs='polished_blackstone_brick_stairs',
                     keep=lambda xx, zz: dist(xx, zz) > RING_R + 0.5 and not on_avenue(xx, zz, 3))
    arches = {0: ('south', 'north'), 1: ('south', 'east', 'west'), 2: ('south', 'north', 'east')}[variant % 3]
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
                        name = 'polished_blackstone' if y == 0 else ('gilded_blackstone' if (i == 0 and j == 0 and y == h - 1) else
                                                                     ('basalt' if (i, j) == (0, 0) else S.mat(BRICK, px + i, y, pz + j)))
                        t.set(px + i, y, pz + j, name)
            t.set(px, h, pz, 'lava_cauldron')
            tops.append(h)
        if side in arches:
            y0 = min(tops) - 3
            if ux:
                xg = round(C + ux * mid)
                S.arch(t, C - 4, C + 4, xg - 1, y0, 3, BRICK, 'polished_blackstone_brick_stairs', depth=3, axis='z')
                K.open_arch(t, C, 'z', xg - 1, y0, 0)
                t.set(xg, y0 + 4, C, 'gilded_blackstone')
                for k in (1, 2):
                    t.chain(xg, y0 + 3 - k, C)  # a chain from the keystone, over the avenue
            else:
                zg = round(C + uz * mid)
                S.arch(t, C - 4, C + 4, zg - 1, y0, 3, BRICK, 'polished_blackstone_brick_stairs', depth=3, axis='x')
                K.open_arch(t, C, 'x', zg - 1, y0, 0)
                t.set(C, y0 + 4, zg, 'gilded_blackstone')
                for k in (1, 2):
                    t.chain(C, y0 + 3 - k, zg)
        else:
            S.rubble(t, round(C + ux * 30), round(C + uz * 30), 1, 3, RUBBLE, rnd, density=0.45, slabs='blackstone_slab',
                     stairs='blackstone_stairs', keep=lambda xx, zz: dist(xx, zz) > RING_R + 0.5 and not on_avenue(xx, zz, 2))
    styles = [('priest', 'knight'), ('knight', 'priest'), ('priest', 'broken')][variant % 3]
    for side, style in zip(('south', 'north'), styles):
        ux, uz = K.axis_vec(side)
        rx, rz = -uz, ux
        for s in (-1, 1):
            sx, sz = round(C + ux * 30 + rx * 9 * s), round(C + uz * 30 + rz * 9 * s)
            st = style if s < 0 else ('priest' if style != 'priest' else 'knight')
            K.statue(t, sx, sz, 0, side, 'polished_blackstone', 'polished_blackstone_bricks', 'magma_block', st,
                     'polished_blackstone_slab', 'polished_blackstone_wall')
    # -- forge towers on the diagonals: blackstone banded with magma, a hearth inside the tallest
    heights = [14, 9, 12, 5]
    rnd.shuffle(heights)
    for k, (dx, dz) in enumerate(((1, 1), (-1, 1), (-1, -1), (1, -1))):
        cx, cz = round(C + dx * 21.5), round(C + dz * 21.5)
        door = 'west' if dx > 0 else 'east'
        h = heights[k]
        S.round_tower(t, cx, cz, 4, 0, h, lambda x, y, z, r=None: 'polished_blackstone' if y == 0 else
                      ('magma_block' if y % 5 == 4 else S.mat(BRICK, x, y, z)), rnd, door=door, floor_mat=PAVING,
                      top_noise=2 + k % 2, interior_floors=(6,) if h > 10 else (), lantern=False)
        t.set(cx, 1, cz, 'lava_cauldron')  # the hearth
        t.set(cx + dx, 1, cz, 'chipped_anvil', facing='north')
        if h < 8:
            S.rubble(t, cx - dx * 5, cz - dz * 2, 1, 3, RUBBLE, rnd, density=0.4, slabs='blackstone_slab',
                     keep=lambda xx, zz: dist(xx, zz) > RING_R + 0.5 and not on_avenue(xx, zz, 2))
    # -- the fight ring's low details (1 high at most): broken anvils, basalt stumps, gilded chunks
    for i in range(18):
        a = rnd.uniform(0, 360)
        r = rnd.uniform(18.5, 23.5)
        x, z = round(C + math.cos(math.radians(a)) * r), round(C + math.sin(math.radians(a)) * r)
        if on_avenue(x, z, 3) or not t.empty(x, 1, z):
            continue
        kind = rnd.random()
        if kind < 0.3:
            S.rubble(t, x, z, 1, 1, RUBBLE, rnd, density=0.5, slabs='polished_blackstone_brick_slab', stairs='polished_blackstone_brick_stairs',
                     keep=lambda xx, zz: FIGHT + 1 < dist(xx, zz) <= RING_R and not on_avenue(xx, zz, 2))
        elif kind < 0.5:
            t.set(x, 1, z, 'damaged_anvil', facing=rnd.choice(('north', 'east')))
        elif kind < 0.7:
            t.set(x, 1, z, rnd.choice(('basalt', 'gilded_blackstone', 'polished_blackstone', 'crying_obsidian')))
        else:
            ta = math.radians(a + 90)
            for k in (-1, 0, 1):
                xx, zz = round(x + math.cos(ta) * k), round(z + math.sin(ta) * k)
                if FIGHT + 1 < dist(xx, zz) <= RING_R and t.empty(xx, 1, zz) and not on_avenue(xx, zz, 2):
                    t.set(xx, 1, zz, 'basalt', axis=('x' if abs(math.cos(ta)) > abs(math.sin(ta)) else 'z'))
    edge = K.footprint(t, rnd, C, RING_R, lambda x, z: on_avenue(x, z, 2), base=31.5)
    for x in range(W):
        for z in range(W):
            if not t.empty(x, 0, z):
                continue
            d, r = dist(x, z), edge(x, z)
            if d > r:
                continue
            used = any(not t.empty(x, y, z) for y in range(1, t.h))
            if d > r - EDGE_BAND and not used and rnd.random() > (r - d) / EDGE_BAND:
                continue
            t.set(x, 0, z, S.mat(EDGE if d > r - EDGE_BAND else RING, x, 0, z))
    beams(t, rnd, edge)
    S.prune(t, 0, 0, W - 1, W - 1)
    K.clear_above(t, C, RING_R, 0)  # hills higher than the walls are carved off them
    K.clear_disc(t, C, edge, RING_R, 0)  # and the land inside the disc down to its floor
    K.age(t, rnd, AGING)
    t.jigsaw(C, 0, 0, 'north_up', K.GATE, K.PATH, pool_id('vault_wing'), 'minecraft:polished_blackstone_bricks')
    t.jigsaw(C, 0, W - 1, 'south_up', K.GATE, K.PATH, pool_id('approach'), 'minecraft:polished_blackstone_bricks')
    t.jigsaw(W - 1, 0, C, 'east_up', K.GATE, K.PATH, pool_id('wings'), 'minecraft:polished_blackstone_bricks')
    t.jigsaw(0, 0, C, 'west_up', K.GATE, K.PATH, pool_id('wings'), 'minecraft:polished_blackstone_bricks')
    return t


AGING = {'minecraft:polished_blackstone_bricks': ('minecraft:cracked_polished_blackstone_bricks', 0.1)}


def beams(t, rnd, edge):
    """Broken beams of the old forge cranes: from the ring wall's foot out past the floor's edge on the diagonals between
    the towers and the gates, a chain hanging from each end (over the lava, where the sea comes up to the floor)."""
    for a in (22, 68, 112, 158, 202, 248, 292, 338):
        if rnd.random() < 0.4:
            continue
        ca, sa = math.cos(math.radians(a)), math.sin(math.radians(a))
        r0 = WALL_OUT
        r1 = min(edge(round(C + ca * 34), round(C + sa * 34)) + rnd.uniform(2, 4.5), C - 3)
        y = 3
        cells = []
        r = r0
        while r <= r1:
            x, z = round(C + ca * r), round(C + sa * r)
            if (x, z) not in cells:
                cells.append((x, z))
            r += 0.5
        if len(cells) < 4:
            continue
        # a post at the wall's outer foot carries the beam
        x0, z0 = cells[0]
        for yy in range(0, y):
            t.set(x0, yy, z0, 'polished_blackstone_bricks')
        for (x, z) in cells:
            t.set(x, y, z, 'polished_blackstone_bricks' if t.empty(x, y, z) else t.get(x, y, z))
        xe, ze = cells[-1]
        for k in range(1, rnd.randint(2, 3) + 1):
            t.chain(xe, y - k, ze)


# ====================================================================== causeways (rigid, level with the floor)
def marker(t, x, z, rnd):
    t.set(x, 0, z, 'polished_blackstone')
    t.set(x, 1, z, 'polished_blackstone_wall')
    if rnd.random() < 0.7:
        t.lantern(x, 2, z, soul=False)


def causeway(seed, length, exit_pool, bend=0.0):
    """A causeway of blackstone, 5 wide, level (rigid): its edges broken here and there (never its middle), waymarks with
    lanterns, three blocks of air over it (a passage where it meets the shore)."""
    return K.path(seed, length, exit_pool, PAVING, 'polished_blackstone', marker, bend=bend, gaps=0.12, gap_ok=lambda lat: abs(lat) == 2,
                  final='minecraft:polished_blackstone_bricks', height=5, clear=3)


# ====================================================================== buildings (rigid, front to the north, door socket at y = 0)
def entry(t):
    """The door socket of a building on a rigid causeway: at the floor's height (y = 0), so the floors line up."""
    t.jigsaw(t.w // 2, 0, 0, 'north_up', K.DOOR, K.PATH_END, 'minecraft:empty', 'minecraft:polished_blackstone_bricks')


def forge_tower(variant):
    """A forge tower of blackstone with a stair up its walls: variant 0 stands, a lava cauldron burning on its landing,
    variant 1 lost its top and its east wall."""
    rnd = random.Random(2300 + variant)
    t = Tpl(11, 18, 11)
    for x in range(3, 8):
        for z in range(0, 3):
            t.set(x, 0, z, S.mat(PAVING, x, 0, z))
            for y in range(1, 4):
                t.set(x, y, z, 'air')
    height = 14 if variant == 0 else 8
    S.square_tower(t, 2, 3, 7, 0, height, BRICK, rnd, door='north', top_noise=2 if variant == 0 else 4, corner='basalt', floor_mat=PAVING)
    steps = [(3, 1, 8, 'east'), (4, 2, 8, 'east'), (5, 3, 8, 'east'), (6, 4, 8, 'east'), (7, 5, 8, 'north'), (7, 6, 7, 'north'), (7, 7, 6, 'north')]
    for (x, y, z, f) in steps[:7 if variant == 0 else 4]:
        t.stairs(x, y, z, 'polished_blackstone_brick_stairs', f)
        for yy in range(1, y):
            t.set(x, yy, z, 'polished_blackstone_bricks')
    if variant == 0:
        for x in range(3, 8):
            for z in range(4, 7):
                if rnd.random() < 0.7 or x in (3, 7) or (x, z) == (5, 5) or z == 5:
                    t.slab(x, 7, z, 'polished_blackstone_brick_slab', 'top')
        t.set(5, 7, 5, 'polished_blackstone_bricks')
        t.set(5, 8, 5, 'lava_cauldron')
        for x, z in ((2, 3), (8, 3), (2, 9), (8, 9)):
            t.set(x, height, z, 'gilded_blackstone')
    else:
        for y in range(2, 8):
            for z in range(5, 9):
                if y > 2 + (z % 2):
                    t.clear(8, y, z)
        S.rubble(t, 9, 6, 1, 2, RUBBLE, rnd, density=0.7, slabs='polished_blackstone_brick_slab', stairs='polished_blackstone_brick_stairs', max_h=2)
        for x in range(9, 11):
            for z in range(4, 9):
                if t.empty(x, 0, z) and t.get(x, 1, z):
                    t.set(x, 0, z, 'blackstone')
        t.set(4, 1, 7, 'lava_cauldron')
    t.set(6, 1, 4, 'damaged_anvil', facing='east')
    S.crumble(t, 2, 3, 8, 9, 4, rnd, chance=0.25, depth=2)
    entry(t)
    return t


def forge_shrine(variant):
    """The smiths' shrine: a portico of basalt, a roof of blackstone (variant 0, half of it fallen in) or none (variant 1), a
    titan's figure holding a hammer over an anvil, the inscription before it."""
    rnd = random.Random(3300 + variant)
    t = Tpl(13, 11, 12)
    x0, x1, z0, z1 = 1, 11, 3, 10
    for x in range(3, 10):
        t.set(x, 0, 0, S.mat(PAVING, x, 0, 0))
        t.set(x, 0, 1, 'polished_blackstone')
        t.set(x, 0, 2, 'polished_blackstone')
        for y in range(1, 6):
            for z in (0, 1, 2):
                t.set(x, y, z, 'air')
    for x in (3, 9):
        h = 5 if variant == 0 or x == 3 else 2
        for y in range(1, h + 1):
            t.set(x, y, 1, 'basalt' if y < h else 'gilded_blackstone')
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            t.set(x, 0, z, 'polished_blackstone' if (x + z) % 3 == 0 else S.mat(PAVING, x, 0, z))
            for y in range(1, 8):
                t.set(x, y, z, 'air')
    wall_top = 5 if variant == 0 else 3
    for y in range(1, wall_top + 1):
        for x in range(x0, x1 + 1):
            for z in (z0, z1):
                t.set(x, y, z, 'basalt' if x in (x0, x1, 6) else S.mat(BRICK, x, y, z))
        for z in range(z0, z1 + 1):
            for x in (x0, x1):
                t.set(x, y, z, 'basalt' if z in (z0, z1) else S.mat(BRICK, x, y, z))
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
                    t.stairs(x, y, z, 'blackstone_stairs', f)
        for z in range(z0 - 1, z0 + 4):
            t.slab(6, wall_top + 5, z, 'blackstone_slab')
        for x in range(x0 + 1, x1):
            for k in range(4):
                if abs(x - 6) <= 4 - k:
                    t.set(x, wall_top + 1 + k, z0, 'polished_blackstone_bricks')
        t.set(6, wall_top + 2, z0, 'gilded_blackstone')
    # inside: a titan's figure raising its hammer over an anvil, a hearth, the inscription before it
    t.set(6, 1, 9, 'polished_blackstone_bricks')
    t.set(6, 2, 9, 'basalt')
    t.set(6, 3, 9, 'basalt')
    t.set(5, 3, 9, 'basalt')
    t.set(7, 3, 9, 'basalt')
    t.set(6, 4, 9, 'magma_block')
    t.set(7, 4, 9, 'basalt')
    t.set(7, 5, 9, 'polished_blackstone_bricks')
    t.set(8, 5, 9, 'polished_blackstone_bricks')
    t.set(6, 1, 8, 'chipped_anvil', facing='east')
    t.set(4, 1, 9, 'lava_cauldron')
    t.set(8, 1, 9, 'lava_cauldron')
    t.tablet(6, 1, 6, 'north', 'magma_shrine/smiths')
    S.rubble(t, 9, 5, 1, 1, RUBBLE, rnd, density=0.5, slabs='polished_blackstone_brick_slab')
    S.crumble(t, x0, z0, x1, z1, 2, rnd, chance=0.2 if variant == 0 else 0.4, depth=2, y_max=wall_top)
    entry(t)
    return t


def crucible_hall(variant):
    """The hall over the vault, its stairwell at the back (variant 0: a fallen basalt pillar; variant 1: biers of the smiths
    along the walls and a broken vault of blackstone overhead)."""
    rnd = random.Random(4300 + variant)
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
                    t.set(x, y, z, 'basalt' if corner else S.mat(BRICK, x, y, z))
    for y in range(1, 4):
        for x in (5, 6, 7):
            t.set(x, y, 0, 'air')
    for (x, z) in ((3, 3), (9, 3), (3, 9), (9, 9)):
        h = 5 if (x, z) != (9, 3) else 1
        for y in range(1, h + 1):
            t.set(x, y, z, 'basalt' if y < h else 'shroomlight')
    for x in range(4, 9) if variant == 0 else ():
        t.set(x, 1, 4, 'basalt', axis='x')
    if variant == 1:
        for z in (4, 6):
            for x in (1, 2):
                t.set(x, 1, z, 'polished_blackstone')
            t.slab(1, 2, z, 'polished_blackstone_slab')
            t.slab(2, 2, z, 'polished_blackstone_slab')
        for x in range(1, 12):
            for y in range(1, 8):
                if t.empty(x, y, 0) and not (5 <= x <= 7 and y <= 3):
                    t.set(x, y, 0, S.mat(BRICK, x, y, 0))
            for z in range(1, rnd.randint(1, 5)):
                t.set(x, 7, z, 'blackstone')
    for x in (4, 5, 6):
        t.set(x, 0, 6, 'air')
    for x in range(3, 8):
        t.set(x, 1, 7, 'polished_blackstone_wall')
    for (x, z) in ((7, 6), (7, 5), (5, 5), (6, 5)):
        t.set(x, 1, z, 'polished_blackstone_wall')
    t.set(3, 1, 7, 'gilded_blackstone')
    t.set(7, 1, 5, 'gilded_blackstone')
    t.lantern(3, 2, 7, soul=False)
    t.lantern(7, 2, 5, soul=False)
    t.jigsaw(5, 0, 6, 'down_north', K.DOWN, K.TOP, pool_id('vault_stairs'), 'minecraft:air')
    S.rubble(t, 10, 7, 1, 2, RUBBLE, rnd, density=0.4, slabs='polished_blackstone_brick_slab', keep=lambda x, z: 0 < x < 12 and 0 < z < 12)
    entry(t)
    return t


def magma_gate(variant):
    """The arrival at the causeway's far end: a ruined arch with a gilded keystone and a chain (variant 0), or two basalt
    obelisks crowned with lava cauldrons and a cairn with a broken anvil (variant 1)."""
    rnd = random.Random(5300 + variant)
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
                        t.set(x, y, z, 'polished_blackstone' if y == 0 else S.mat(BRICK, x, y, z))
        S.arch(t, 1, 11, 2, 5, 3, BRICK, 'polished_blackstone_brick_stairs', depth=2, axis='x')
        t.set(6, 9, 2, 'gilded_blackstone')
        t.set(6, 9, 3, 'gilded_blackstone')
        t.chain(6, 7, 3)
        for x in range(8, 12):
            if rnd.random() < 0.5 and x != 6:
                t.clear(x, 9, 2)
    else:
        for x0 in (1, 10):
            for x in (x0, x0 + 1):
                for z in (2, 3):
                    t.set(x, 0, z, 'polished_blackstone')
                    t.set(x, 1, z, 'polished_blackstone_bricks')
            h = 8 if x0 == 1 else 5
            xo = x0 if x0 == 1 else x0 + 1
            for y in range(2, h):
                t.set(xo, y, 2, 'basalt' if y % 3 else 'magma_block')
            t.set(xo, h, 2, 'lava_cauldron')
        for (x, z) in ((11, 5), (12, 5), (11, 6), (10, 5), (12, 6)):
            t.set(x, 0, z, 'blackstone' if (x + z) % 2 else 'basalt')
        for (x, y, z) in ((11, 1, 5), (12, 1, 5), (11, 1, 6)):
            t.set(x, y, z, 'blackstone')
        t.set(11, 2, 5, 'damaged_anvil', facing='north')
    entry(t)
    return t


# ====================================================================== the vault (sealed: no structure void in its shell)
lantern_niche = K.niche('shroomlight')


vroom = K.vault_room(VAULT_FLOOR, VAULT_WALL, 'polished_blackstone_bricks')


VEINS = ('magma_block', 'gilded_blackstone', 'crying_obsidian', 'basalt')


def brood(t, x, y, z):
    t.guardian(x, y, z, NS + ':magma_brood')


def cube(t, x, y, z, size=1):
    t.guardian(x, y, z, 'minecraft:magma_cube')
    t.entities[-1][3]['Size'] = nbt.Int(size)


def ante(variant):
    rnd = random.Random(6300 + variant)
    exits = [('south', pool_id('vault_rooms'))] if variant == 0 else [('east', pool_id('vault_rooms'))]
    t = vroom(11, 7, 11, exits)
    for (x, z) in ((2, 2), (8, 2), (2, 8), (8, 8)):
        for y in range(1, 6):
            t.set(x, y, z, 'polished_blackstone' if y in (1, 5) else ('shroomlight' if y == 3 else 'basalt'))
    t.lantern(5, 5, 5, hanging=True, soul=False)
    if variant == 0:
        t.tablet(9, 1, 5, 'west', 'magma_shrine/sigil')
        t.chest(1, 1, 5, 'east', LOOT)
        brood(t, 5, 1, 7)
        t.set(5, 1, 8, 'polished_blackstone')
        t.slab(5, 2, 8, 'polished_blackstone_slab')
    else:
        t.tablet(5, 1, 9, 'north', 'magma_shrine/sigil')
        t.chest(1, 1, 8, 'east', LOOT)
        brood(t, 3, 1, 5)
        for x in (1, 2):
            t.set(x, 1, 2, 'polished_blackstone')
            t.slab(x, 2, 2, 'polished_blackstone_slab')
    K.veins(t, rnd, VEINS)
    return t


def corridor(variant):
    rnd = random.Random(7300 + variant)
    exit_side = ('south', 'east', 'west')[variant]
    t = vroom(5, 5, 7 if variant == 0 else 5, [(exit_side, pool_id('vault_rooms'))])
    t.lantern(2, 3, 3 if variant == 0 else 2, hanging=True, soul=False)
    if variant == 0:
        t.set(1, 1, 2, 'blackstone')
        t.slab(3, 1, 4, 'blackstone_slab')
        t.chain(1, 3, 4)
    K.veins(t, rnd, VEINS, 3)
    return t


def treasury():
    rnd = random.Random(8301)
    t = vroom(11, 7, 11, [])
    for (x, z) in ((3, 3), (7, 3), (3, 7), (7, 7)):
        for y in range(1, 6):
            t.set(x, y, z, 'basalt' if y < 5 else 'gilded_blackstone')
    t.chest(5, 1, 9, 'north', LOOT)
    t.chest(1, 1, 5, 'east', LOOT)
    t.tablet(9, 1, 5, 'west', 'magma_shrine/keepers')
    t.lantern(5, 5, 5, hanging=True, soul=False)
    cube(t, 4, 1, 5)
    cube(t, 6, 1, 6)
    K.veins(t, rnd, VEINS, 8)
    return t


def forge_hall():
    """The forge hall: anvils on blackstone, hearths of lava cauldrons, chains from the ceiling; a brood and a blaze."""
    rnd = random.Random(8302)
    t = vroom(13, 7, 9, [('south', pool_id('vault_corridors'))])
    for x in (2, 4, 8, 10):
        t.set(x, 1, 2, 'polished_blackstone')
        t.set(x, 1, 6, 'polished_blackstone')
        t.set(x, 2, 2, rnd.choice(('anvil', 'chipped_anvil', 'damaged_anvil')), facing='east')
        t.set(x, 1, 6, 'lava_cauldron')
    for x in (3, 9):
        for k in (1, 2):
            t.chain(x, 6 - k, 4)
    t.tablet(6, 1, 2, 'south', 'magma_shrine/sleeper')
    t.chest(11, 1, 4, 'west', LOOT)
    brood(t, 3, 1, 4)
    t.guardian(9, 2, 4, 'minecraft:blaze')
    t.lantern(6, 5, 4, hanging=True, soul=False)
    K.veins(t, rnd, VEINS, 6)
    return t


def crucible():
    """The crucible: a basin of lava two blocks deep sunk into the floor (solid round and under it), a kerb of gilded
    blackstone with shroomlights at its corners, magma cubes in the lava. Sealed like every chamber."""
    rnd = random.Random(8303)
    base = 2
    t = vroom(11, base + 7, 11, [('east', pool_id('vault_corridors'))], base=base)
    for x in range(3, 8):
        for z in range(3, 8):
            t.set(x, 0, z, 'magma_block')
            for y in (1, 2):
                t.set(x, y, z, 'lava', level=0)
    for x in range(2, 9):
        for z in range(2, 9):
            if x in (2, 8) or z in (2, 8):
                t.set(x, base, z, 'shroomlight' if (x, z) in ((2, 2), (8, 2), (2, 8), (8, 8)) else 'gilded_blackstone')
    t.tablet(5, base + 1, 9, 'north', 'magma_shrine/smiths')
    t.chest(1, base + 1, 1, 'south', LOOT)
    cube(t, 4, 1, 4, 0)
    cube(t, 6, 1, 6, 1)
    t.lantern(5, base + 5, 5, hanging=True, soul=False)
    K.veins(t, rnd, VEINS, 6)
    return t


# ====================================================================== processors, pools, structure
def seal(margin):
    """celestialascent:seal_springs: the springs over a piece and ``margin`` blocks round it sealed with netherrack (fix round:
    falls poured beside the outer buildings)."""
    return {'processor_type': NS + ':seal_springs', 'plug': D.simple('netherrack'), 'from': 2, 'to': 96, 'margin': margin}


def processors():
    pillar = D.simple('basalt', axis='y')
    fill = D.weighted(('blackstone', 4), ('basalt', 2), ('netherrack', 1))
    bottom = D.weighted(('blackstone', 2), ('netherrack', 2), ('magma_block', 1))
    # Basalt stilts down through the lava to its bed: every 4 blocks, arches between; where the bed lies deeper than
    # max_depth only the top layer (a column never ends in the lava).
    # The Nether's lava springs pour from the ceiling onto the floor (a lava puddle in the arena, seen at two of the first
    # three finds): every spring over the core is sealed with netherrack (the ruin's step comes after the fluid springs).
    K.write_lists(D, P, core=[
        D.foundation(D.weighted(('blackstone', 3), ('polished_blackstone_bricks', 1)), fill, bottom, pillar, top_depth=1, max_depth=24,
                     solid_depth=2, stilt_spacing=4),
        seal(6)])
    K.write_lists(D, P, ruin=[
        D.rules(D.rule('polished_blackstone_bricks', 'cracked_polished_blackstone_bricks', 0.1), D.rule('blackstone', 'gilded_blackstone', 0.02)),
        D.block_rot(0.9, '#' + NS + ':ruin_fragile'),
        D.foundation(D.weighted(('blackstone', 3), ('polished_blackstone_bricks', 1)), fill, bottom, pillar, top_depth=1, max_depth=24,
                     solid_depth=2, stilt_spacing=4),
        seal(6)])
    K.write_lists(D, P, causeway=[
        D.rules(D.rule('polished_blackstone_bricks', 'cracked_polished_blackstone_bricks', 0.12)),
        D.foundation(D.simple('blackstone'), fill, bottom, pillar, top_depth=1, max_depth=24, solid_depth=2, stilt_spacing=4),
        seal(4)])
    K.write_lists(D, P, vault=[
        D.rules(D.rule('polished_blackstone_bricks', 'cracked_polished_blackstone_bricks', 0.2), D.rule('blackstone', 'gilded_blackstone', 0.02))])


def main():
    counts = {}

    def save(t, name):
        counts[name] = t.write(P + name)

    for v in range(3):
        save(core(v), 'core_%s' % 'abc'[v])
    save(causeway(311, 9, pool_id('buildings')), 'wing_causeway_a')
    save(causeway(312, 11, pool_id('buildings'), bend=1.5), 'wing_causeway_b')
    save(causeway(321, 10, pool_id('vault_hall')), 'vault_causeway_a')
    save(causeway(322, 12, pool_id('vault_hall'), bend=1.5), 'vault_causeway_b')
    save(causeway(331, 22, pool_id('approach_end')), 'approach_a')
    save(causeway(332, 24, pool_id('approach_end'), bend=2.0), 'approach_b')
    # The buildings in carved niches: where a causeway reaches the netherrack shore they stand in the rock's hollow, not
    # half buried in it (seen at the first and second tours); over the lava sea the envelope is air for air.
    for v in range(2):
        save(K.envelope(forge_tower(v)), 'forge_tower_%s' % 'ab'[v])
        save(K.envelope(forge_shrine(v)), 'forge_shrine_%s' % 'ab'[v])
        save(K.envelope(crucible_hall(v)), 'crucible_hall_%s' % 'ab'[v])
        save(K.envelope(magma_gate(v)), 'magma_gate_%s' % 'ab'[v])
        save(ante(v), 'vault_ante_%s' % 'ab'[v])
    save(K.vault_stairs(VAULT_WALL, 'basalt', 'polished_blackstone', 'polished_blackstone_brick_stairs', lantern_niche, pool_id('vault_entry')),
         'vault_stairs')
    for v in range(3):
        save(corridor(v), 'vault_corridor_%s' % 'abc'[v])
    save(treasury(), 'vault_treasury')
    save(forge_hall(), 'vault_forge')
    save(crucible(), 'vault_crucible')
    save(K.cap(('polished_blackstone_bricks', 'blackstone', 'basalt'), 'minecraft:polished_blackstone_bricks'), 'vault_cap')

    processors()
    core_p, ruin_p, way_p, vault_p = P + 'core', P + 'ruin', P + 'causeway', P + 'vault'
    D.pool(P + 'core', [D.element(P + 'core_' + v, 1, core_p) for v in 'abc'])
    D.pool(P + 'wings', [D.element(P + 'wing_causeway_a', 1, way_p), D.element(P + 'wing_causeway_b', 1, way_p)])
    D.pool(P + 'vault_wing', [D.element(P + 'vault_causeway_a', 1, way_p), D.element(P + 'vault_causeway_b', 1, way_p)])
    D.pool(P + 'approach', [D.element(P + 'approach_a', 1, way_p), D.element(P + 'approach_b', 1, way_p)])
    D.pool(P + 'buildings', [D.element(P + n, 1, ruin_p) for n in ('forge_tower_a', 'forge_tower_b', 'forge_shrine_a', 'forge_shrine_b')])
    D.pool(P + 'vault_hall', [D.element(P + 'crucible_hall_a', 1, ruin_p), D.element(P + 'crucible_hall_b', 1, ruin_p)])
    D.pool(P + 'approach_end', [D.element(P + 'magma_gate_a', 1, ruin_p), D.element(P + 'magma_gate_b', 1, ruin_p)])
    D.pool(P + 'vault_stairs', [D.element(P + 'vault_stairs', 1, vault_p)])
    D.pool(P + 'vault_entry', [D.element(P + 'vault_ante_a', 1, vault_p), D.element(P + 'vault_ante_b', 1, vault_p)], fallback=P + 'vault_caps')
    D.pool(P + 'vault_corridors', [D.element(P + 'vault_corridor_a', 2, vault_p), D.element(P + 'vault_corridor_b', 1, vault_p),
                                   D.element(P + 'vault_corridor_c', 1, vault_p)], fallback=P + 'vault_caps')
    D.pool(P + 'vault_rooms', [D.element(P + n, 1, vault_p) for n in ('vault_treasury', 'vault_forge', 'vault_crucible')], fallback=P + 'vault_caps')
    D.pool(P + 'vault_caps', [D.element(P + 'vault_cap', 1, vault_p)])

    # A ceiling dimension: no skirt (terrain 'none'), every piece rigid. The floor at the lava sea's top (fixed_y), the
    # site out on the open sea: the floor's height lava or air with air over it on most of the core and of the ring out to 64
    # (the causeways' buildings stand out to about 60: an outer building found in the netherrack shore at the first tour).
    D.ruin_structure(SID, P + 'core', size=10, max_distance=88, terrain='none', step='top_layer_modification', site={
        'search_radius': 24, 'search_step': 12, 'core_radius': 30, 'sample_step': 6, 'outer_radius': 64, 'fixed_y': FIXED_Y,
        'biome_share': 0.7, 'water': 'any', 'open': {'above': 8, 'core_share': 0.85, 'outer_share': 0.7}})
    # Bastions and fortresses: the ruin is placed after every vanilla structure (its step), its air would slice through them.
    # 8 chunks (second fix round): at 7 a fortress's bridge still crossed a core's box (the pieces, not only the starts).
    D.structure_set(SID, 24, 9, 715261004, exclusion=('minecraft:nether_complexes', 8))
    D.tags(SID, BIOMES)
    print('magma shrine ruin:', len(counts), 'templates,', sum(counts.values()), 'blocks')
    for k, v in counts.items():
        print('  %-22s %6d' % (k, v))
    checks.run()


if __name__ == '__main__':
    main()
