"""The frost shrine as a ruin complex (Ruins 2.0 pilot, spec docs/superpowers/specs/2026-11-29-ruins-2-design.md).

Layout (top view, the core 71 x 71 centred on the altar, its ground an irregular disc of radius 31..37):
  * arena core: the fight floor of the old frost shrine, block for block (radius 15, pillars at 12, dais and altar);
  * fight ring (15.5 < r <= 24.5): broken paving and snow, nothing over 1 block high, four paved avenues;
  * outer ring (r 26.5..28.5): a frozen ring wall with four gates, round towers on the diagonals, statues at the gates;
  * gates: north -> the vault wing (a path, then the vault hall with its stairwell), south -> the approach (a long
    terrain-following path, then an arrival gate), east and west -> wings (a path, then a watch post or shrine house);
  * vault: under the vault hall a stair goes down 12 blocks, back toward the core, into an antechamber (chest, the
    summoning tablet, a guardian), then corridors and up to three chambers (treasury, crypt, choir hall).

Every core, path, building and chamber comes in 2-3 variants. Run: python tools/ruins/frost.py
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
from tpl import NS, Tpl  # noqa: E402
import make_shrines  # noqa: E402

SID = 'frost_shrine'
P = 'ruins/frost/'
LOOT = NS + ':chests/ruins/frost_vault'
BIOMES = ['minecraft:frozen_peaks', 'minecraft:ice_spikes', 'minecraft:snowy_slopes', 'minecraft:snowy_plains', 'minecraft:grove']

# ---------------------------------------------------------------------- materials
BRICK = S.mix(('stone_bricks', 10), ('cracked_stone_bricks', 4), ('polished_diorite', 1))
ICEBRICK = S.mix(('stone_bricks', 10), ('cracked_stone_bricks', 4), ('packed_ice', 1))
DARK = S.mix(('polished_deepslate', 4), ('deepslate_tiles', 3), ('cracked_deepslate_tiles', 2))
PAVING = S.mix(('stone_bricks', 8), ('cracked_stone_bricks', 4), ('polished_andesite', 2), ('cobblestone', 2), ('packed_ice', 1))
# No snow blocks where the fight is: vanilla ice spikes (a feature, placed after structures) start on snow blocks.
# Snow layers (the cover processor, vanilla's freeze) make it look snowy all the same.
RING = S.mix(('calcite', 8), ('stone', 5), ('cobblestone', 2), ('stone_bricks', 2), ('cracked_stone_bricks', 2), ('packed_ice', 2),
             ('andesite', 2))
TERRACE = S.mix(('deepslate_tiles', 4), ('polished_deepslate', 3), ('cracked_deepslate_tiles', 3), ('calcite', 1))
ICE = S.mix(('packed_ice', 5), ('blue_ice', 1))
RUBBLE = S.mix(('cobblestone', 4), ('stone_bricks', 3), ('cracked_stone_bricks', 3), ('packed_ice', 2), ('calcite', 1))
VAULT_FLOOR = S.mix(('polished_deepslate', 5), ('deepslate_tiles', 4), ('cracked_deepslate_tiles', 2), ('polished_diorite', 1))
VAULT_WALL = S.mix(('stone_bricks', 7), ('cracked_stone_bricks', 3), ('packed_ice', 2), ('deepslate_bricks', 2))

# Sockets: core gate -> path entry; path end -> building door; hall stairwell -> stair top; vault exits -> entries.
GATE, PATH, PATH_END, DOOR = 'ruin/gate', 'ruin/path', 'ruin/path_end', 'ruin/door'
DOWN, TOP, OUT, IN = 'ruin/vault_down', 'ruin/vault_top', 'ruin/vault_out', 'ruin/vault_in'


def pool_id(name):
    return NS + ':' + P + name


# ====================================================================== the core
W = 71          # the core template is W x W: room for an irregular edge (no square outline)
C = 35          # its centre (the altar)
FIGHT = 15.5    # the fight floor (kept from the old shrine)
RING_R = 24.5   # the fight ring: nothing over 1 block high inside this
WALL_IN, WALL_OUT = 26.5, 28.5
GATE_HALF = 8.0  # degrees either side of a gate axis left open in the wall
AXES = {'east': 0, 'south': 90, 'west': 180, 'north': 270}


def dist(x, z):
    return math.hypot(x - C, z - C)


def on_avenue(x, z, half=2):
    """In one of the four paved avenues from the fight floor out through the gates."""
    return dist(x, z) > FIGHT and (abs(x - C) <= half or abs(z - C) <= half)


def lateral(x, z):
    """Distance from the middle of the avenue a cell lies on."""
    return abs(x - C) if abs(x - C) <= abs(z - C) else abs(z - C)


def old_arena(t):
    """The old frost shrine's fight floor, pillars, dais and altar, block for block (its floor layer to y = 0)."""
    b, fy = make_shrines.frost()
    for (x, y, z), idx in b.blocks.items():
        if y < fy:
            continue  # its foundation layers: the foundation processor builds what is needed
        e = b.palette[idx]
        name = 'minecraft:calcite' if e['Name'] == 'minecraft:snow_block' else e['Name']  # no ice spikes on the floor
        t.set(x + C - make_shrines.C, y - fy, z + C - make_shrines.C, name, **e.get('Properties', {}))


def core(variant):
    rnd = random.Random(1000 + variant)
    t = Tpl(W, 24, W)
    # -- the fight ring: a dark terrace round the floor, then snow and broken paving; air above (terrain bumps)
    for x in range(W):
        for z in range(W):
            d = dist(x, z)
            if d <= FIGHT:
                continue
            if d <= RING_R:
                t.set(x, 0, z, S.mat(TERRACE if d <= 17.5 else RING, x, 0, z))
                for y in range(1, 7):
                    t.set(x, y, z, 'air')
    # -- the avenues: paving from the floor's rim out to the template edge, edged with diorite
    for x in range(W):
        for z in range(W):
            if not on_avenue(x, z):
                continue
            t.set(x, 0, z, 'polished_diorite' if lateral(x, z) == 2 and rnd.random() < 0.8 else S.mat(PAVING, x, 0, z))
            if dist(x, z) > RING_R:
                for y in range(1, 5):
                    t.set(x, y, z, 'air')
    old_arena(t)
    # -- the ring wall, broken by noise, with four gates
    hn = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=24)

    def wall_h(a):
        v = hn(a / 15.0)
        if v < 0.22:
            return rnd.choice((0, 1, 1))
        return int(2 + v * 7)
    gaps = [(g, GATE_HALF) for g in AXES.values()]
    S.ring_wall(t, C, C, WALL_IN, WALL_OUT, 0, wall_h, lambda x, y, z, r=None: 'deepslate_bricks' if y == 0 else
                ('polished_diorite' if y == 4 else S.mat(ICEBRICK, x, y, z)), gaps=gaps, cap='stone_brick_wall')
    # rubble at the foot of the collapsed stretches (outside the fight ring only)
    for a in range(0, 360, 6):
        if hn(a / 15.0) < 0.3 and not any(abs((a - g + 180) % 360 - 180) <= GATE_HALF + 3 for g in AXES.values()):
            x = round(C + math.cos(math.radians(a)) * 25.5)
            z = round(C + math.sin(math.radians(a)) * 25.5)
            S.rubble(t, x, z, 1, 2, RUBBLE, rnd, density=0.5, slabs='cobblestone_slab', stairs='stone_brick_stairs',
                     keep=lambda xx, zz: dist(xx, zz) > RING_R + 0.5 and not on_avenue(xx, zz, 3))
    # -- gate pillars, arches over some gates, statues before the south and north gates
    arches = {0: ('south', 'north'), 1: ('south', 'east', 'west'), 2: ('south', 'north', 'west')}[variant % 3]
    for side, a in AXES.items():
        ux, uz = round(math.cos(math.radians(a))), round(math.sin(math.radians(a)))
        rx, rz = -uz, ux
        mid = 27.5
        tops = []
        for s in (-1, 1):
            px, pz = round(C + ux * mid + rx * 5 * s), round(C + uz * mid + rz * 5 * s)
            h = rnd.randint(6, 9) if side in arches else rnd.randint(3, 6)
            for i in (-1, 0, 1):
                for j in (-1, 0, 1):
                    for y in range(0, h):
                        name = 'deepslate_bricks' if y == 0 else ('chiseled_stone_bricks' if (i == 0 and j == 0 and y == h - 1) else S.mat(BRICK, px + i, y, pz + j))
                        t.set(px + i, y, pz + j, name)
            t.lantern(px, h, pz)
            tops.append(h)
        if side in arches:
            y0 = min(tops) - 3
            if ux:  # gate on the east-west axis: the arch spans along z
                xg = round(C + ux * mid)
                S.arch(t, C - 4, C + 4, xg - 1, y0, 3, BRICK, 'stone_brick_stairs', depth=3, axis='z')
                t.set(xg, y0 + 4, C, 'blue_ice')
            else:
                zg = round(C + uz * mid)
                S.arch(t, C - 4, C + 4, zg - 1, y0, 3, BRICK, 'stone_brick_stairs', depth=3, axis='x')
                t.set(C, y0 + 4, zg, 'blue_ice')
        else:
            # the arch lies broken in the snow before the gate
            S.rubble(t, round(C + ux * 30), round(C + uz * 30), 1, 3, RUBBLE, rnd, density=0.45, slabs='stone_brick_slab',
                     stairs='stone_brick_stairs', keep=lambda xx, zz: dist(xx, zz) > RING_R + 0.5 and not on_avenue(xx, zz, 2))
    styles = [('knight', 'knight'), ('priest', 'knight'), ('knight', 'broken')][variant % 3]
    for side, style in zip(('south', 'north'), styles):
        a = AXES[side]
        ux, uz = round(math.cos(math.radians(a))), round(math.sin(math.radians(a)))
        rx, rz = -uz, ux
        for s in (-1, 1):
            sx, sz = round(C + ux * 30 + rx * 9 * s), round(C + uz * 30 + rz * 9 * s)
            S.statue(t, sx, sz, 0, side, 'polished_diorite', 'stone_bricks', 'packed_ice', style if s < 0 else ('knight' if style != 'broken' else 'priest'))
    # -- round towers on the diagonals, each ruined differently
    heights = [15, 9, 13, 6]
    rnd.shuffle(heights)
    for k, (dx, dz) in enumerate(((1, 1), (-1, 1), (-1, -1), (1, -1))):
        cx, cz = round(C + dx * 21.5), round(C + dz * 21.5)
        door = ('west' if dx > 0 else 'east')
        S.round_tower(t, cx, cz, 4, 0, heights[k], lambda x, y, z, r=None: 'deepslate_bricks' if y == 0 else
                      ('polished_diorite' if y % 5 == 4 else S.mat(ICEBRICK, x, y, z)), rnd, door=door, floor_mat=PAVING,
                      top_noise=2 + k % 2, interior_floors=(6,) if heights[k] > 10 else ())
        # rubble round the lowest tower: its top lies in the snow (outside the fight ring)
        if heights[k] < 8:
            S.rubble(t, cx - dx * 5, cz - dz * 2, 1, 3, RUBBLE, rnd, density=0.4, slabs='cobblestone_slab',
                     keep=lambda xx, zz: dist(xx, zz) > RING_R + 0.5 and not on_avenue(xx, zz, 2))
    # -- the fight ring's low details (1 high at most): rubble, stumps, fallen pillar drums, ground lanterns
    for i in range(18):
        a = rnd.uniform(0, 360)
        r = rnd.uniform(18.5, 23.5)
        x, z = round(C + math.cos(math.radians(a)) * r), round(C + math.sin(math.radians(a)) * r)
        if on_avenue(x, z, 3) or not t.empty(x, 1, z):
            continue
        kind = rnd.random()
        if kind < 0.35:
            S.rubble(t, x, z, 1, 1, RUBBLE, rnd, density=0.5, slabs='cobblestone_slab', stairs='stone_brick_stairs',
                     keep=lambda xx, zz: FIGHT + 1 < dist(xx, zz) <= RING_R and not on_avenue(xx, zz, 2))
        elif kind < 0.55:
            t.set(x, 1, z, rnd.choice(('chiseled_stone_bricks', 'polished_diorite', 'packed_ice')))  # a stump
        elif kind < 0.8:
            # a fallen drum: three blocks lying along the ring
            ta = math.radians(a + 90)
            for k in (-1, 0, 1):
                xx, zz = round(x + math.cos(ta) * k), round(z + math.sin(ta) * k)
                if FIGHT + 1 < dist(xx, zz) <= RING_R and t.empty(xx, 1, zz) and not on_avenue(xx, zz, 2):
                    t.set(xx, 1, zz, 'polished_diorite' if k else 'chiseled_stone_bricks')
        else:
            t.lantern(x, 1, z)
    # -- the ground: an irregular footprint, not a square. Out to the ruin's edge (its radius wanders with the angle and
    #    always clears what stands there by a block and a half) the ground layer is paving and rubble ground; in its
    #    last blocks it breaks up into patches with the land showing between them (the skirt levels the land there to the
    #    floor, RuinSkirtPiece). Beyond it nothing: the land itself, sloped by the skirt. No snow blocks anywhere in the
    #    core (vanilla ice spikes start on them and would grow into the fight ring), no soil inside the walls.
    edge = footprint(t, rnd)
    for x in range(W):
        for z in range(W):
            if not t.empty(x, 0, z):
                continue
            d, r = dist(x, z), edge(x, z)
            if d > r:
                continue
            column_used = any(not t.empty(x, y, z) for y in range(1, t.h))
            if d > r - EDGE_BAND and not column_used and rnd.random() > (r - d) / EDGE_BAND:
                continue  # a gap in the broken edge: the land shows through
            t.set(x, 0, z, S.mat(EDGE if d > r - EDGE_BAND else RING, x, 0, z))
    age(t, rnd)
    # -- the four gates' sockets at the template edge
    t.jigsaw(C, 0, 0, 'north_up', GATE, PATH, pool_id('vault_wing'), 'minecraft:stone_bricks')
    t.jigsaw(C, 0, W - 1, 'south_up', GATE, PATH, pool_id('approach'), 'minecraft:stone_bricks')
    t.jigsaw(W - 1, 0, C, 'east_up', GATE, PATH, pool_id('wings'), 'minecraft:stone_bricks')
    t.jigsaw(0, 0, C, 'west_up', GATE, PATH, pool_id('wings'), 'minecraft:stone_bricks')
    return t


EDGE_BAND = 3.5
# The broken edge: grey ground the snow covers unevenly (no snow blocks: ice spikes; no soil: trees).
EDGE = S.mix(('cobblestone', 4), ('stone', 4), ('andesite', 3), ('calcite', 3), ('gravel', 1), ('packed_ice', 1), ('cracked_stone_bricks', 2))


def footprint(t, rnd):
    """The ruin's edge radius by angle: what is built (beyond the fight ring) plus 1.5 blocks at least, else about 31
    with a wandering noise, smoothed so the outline has no corners."""
    n1, n2 = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=10), S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=23)
    built = [0.0] * 360
    for (x, y, z), b in t.blocks.items():
        if b[0] == 'minecraft:air' or on_avenue(x, z, 2):
            continue
        d = dist(x, z)
        if d <= RING_R:
            continue
        a = int(math.degrees(math.atan2(z - C, x - C))) % 360
        for da in range(-3, 4):  # a block covers a few degrees at this distance
            built[(a + da) % 360] = max(built[(a + da) % 360], d)
    want = [max(built[a] + 1.5, 30.5 + 3.0 * n1(a / 36.0) + 1.5 * n2(a / 15.7)) for a in range(360)]
    smooth = [max(want[(a + k) % 360] for k in range(-6, 7)) for a in range(360)]  # no notch narrower than 13 degrees
    cap = C - 0.6  # stays inside the template on the axes

    def edge(x, z):
        a = math.degrees(math.atan2(z - C, x - C)) % 360
        i, f = int(a) % 360, a - int(a)
        return min(cap / max(abs(math.cos(math.radians(a))), abs(math.sin(math.radians(a)))), smooth[i] * (1 - f) + smooth[(i + 1) % 360] * f)
    return edge


# Cracking and weathering baked into the core's template (position-hashed, per variant): the core is placed into every
# chunk it touches, and a rule processor reads the world block for each of its 25 000 entries every time.
AGING = {'minecraft:stone_bricks': ('minecraft:cracked_stone_bricks', 0.12), 'minecraft:deepslate_tiles': ('minecraft:cracked_deepslate_tiles', 0.15),
         'minecraft:deepslate_bricks': ('minecraft:cracked_deepslate_bricks', 0.15), 'minecraft:polished_diorite': ('minecraft:diorite', 0.06)}


def age(t, rnd):
    salt = rnd.randrange(1 << 30)
    for (x, y, z), (name, props, tag) in list(t.blocks.items()):
        rule = AGING.get(name)
        if rule is None or props:
            continue
        h = ((x * 73856093) ^ (y * 19349663) ^ (z * 83492791) ^ salt) & 0xffffffff
        if ((h * 2654435761) & 0xffffffff) / 4294967296.0 < rule[1]:
            t.blocks[(x, y, z)] = (rule[0], props, tag)


# ====================================================================== paths (terrain matching)
def path(seed, length, exit_pool, bend=0.0, markers=True, width=5):
    """A paved path running north from its entry (the south end) to its exit; it follows the terrain block by block
    (the steps processor turns climbs into stairs). bend: an S-curve of this many blocks."""
    rnd = random.Random(seed)
    w = width + 6
    t = Tpl(w, 4, length)
    mid = w // 2

    def centre(z):
        return mid + round(bend * math.sin(2 * math.pi * (length - 1 - z) / (length - 1)))
    for z in range(length):
        c = centre(z)
        for x in range(c - width // 2, c + width // 2 + 1):
            end = z < 2 or z > length - 3
            if not end and rnd.random() < 0.1:
                continue  # a missing slab: the snow shows through
            edge = abs(x - c) == width // 2
            t.set(x, 0, z, 'cobblestone' if edge and rnd.random() < 0.5 else S.mat(PAVING, x, 0, z))
            t.set(x, 1, z, 'air')
            t.set(x, 2, z, 'air')
        if markers and 2 < z < length - 3 and z % 6 == 3:
            side = 1 if (z // 6) % 2 else -1
            x = c + side * (width // 2 + 1)
            t.set(x, 0, z, 'stone_bricks')
            t.set(x, 1, z, 'stone_brick_wall')
            if rnd.random() < 0.7:
                t.lantern(x, 2, z)
    t.jigsaw(mid, 0, length - 1, 'south_up', PATH, GATE, 'minecraft:empty', 'minecraft:stone_bricks')
    t.jigsaw(mid, 0, 0, 'north_up', PATH_END, DOOR, exit_pool, 'minecraft:stone_bricks')
    return t


# ====================================================================== buildings (rigid, front to the north)
def entry(t):
    t.jigsaw(t.w // 2, 1, 0, 'north_up', DOOR, PATH_END, 'minecraft:empty', 'minecraft:air')


def watch_post(variant):
    rnd = random.Random(2000 + variant)
    t = Tpl(11, 17, 11)
    # a porch of paving to the front, the tower behind
    for x in range(3, 8):
        for z in range(0, 3):
            t.set(x, 0, z, S.mat(PAVING, x, 0, z))
            for y in range(1, 4):
                t.set(x, y, z, 'air')
    height = 14 if variant == 0 else 8
    S.square_tower(t, 2, 3, 7, 0, height, ICEBRICK, rnd, door='north', top_noise=2 if variant == 0 else 4,
                   corner='deepslate_bricks', floor_mat=PAVING)
    # the stair inside: up the walls to a broken landing
    steps = [(3, 1, 8, 'east'), (4, 2, 8, 'east'), (5, 3, 8, 'east'), (6, 4, 8, 'east'), (7, 5, 8, 'north'), (7, 6, 7, 'north'), (7, 7, 6, 'north')]
    for (x, y, z, f) in steps[:7 if variant == 0 else 4]:
        t.stairs(x, y, z, 'stone_brick_stairs', f)
        for yy in range(1, y):
            t.set(x, yy, z, 'stone_bricks')
    if variant == 0:
        # the landing: slabs out from the walls (each one touches a wall or a slab that does), the lantern on its middle
        for x in range(3, 8):
            for z in range(4, 7):
                if rnd.random() < 0.7 or x in (3, 7) or (x, z) == (5, 5) or z == 5:
                    t.slab(x, 7, z, 'stone_brick_slab', 'top')
        t.lantern(5, 8, 5)
        for x, z in ((2, 3), (8, 3), (2, 9), (8, 9)):
            t.set(x, height, z, 'stone_brick_wall')
    else:
        # half of it has come down: a breach in the east wall and its stones in the snow
        for y in range(2, 8):
            for z in range(5, 9):
                if y > 2 + (z % 2):
                    t.clear(8, y, z)
        S.rubble(t, 9, 6, 1, 2, RUBBLE, rnd, density=0.7, slabs='stone_brick_slab', stairs='stone_brick_stairs', max_h=2)
        for x in range(9, 11):
            for z in range(4, 9):
                if t.empty(x, 0, z) and t.get(x, 1, z):
                    t.set(x, 0, z, 'calcite')
        t.lantern(4, 1, 7)
    S.crumble(t, 2, 3, 8, 9, 4, rnd, chance=0.25, depth=2)
    entry(t)
    return t


def shrine_house(variant):
    rnd = random.Random(3000 + variant)
    t = Tpl(13, 11, 12)
    x0, x1, z0, z1 = 1, 11, 3, 10
    # steps and portico at the front
    for x in range(3, 10):
        t.set(x, 0, 0, S.mat(PAVING, x, 0, 0))
        t.set(x, 0, 1, 'polished_diorite')
        t.set(x, 0, 2, 'polished_diorite')
        for y in range(1, 6):
            t.set(x, y, 0, 'air')
            t.set(x, y, 1, 'air')
            t.set(x, y, 2, 'air')
    for x in (3, 9):
        h = 5 if variant == 0 or x == 3 else 2
        for y in range(1, h + 1):
            t.set(x, y, 1, 'polished_diorite' if y < h else 'chiseled_stone_bricks')
    # floor and walls
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            t.set(x, 0, z, 'polished_diorite' if (x + z) % 3 == 0 else S.mat(PAVING, x, 0, z))
            for y in range(1, 8):
                t.set(x, y, z, 'air')
    wall_top = 5 if variant == 0 else 3
    for y in range(1, wall_top + 1):
        for x in range(x0, x1 + 1):
            for z in (z0, z1):
                t.set(x, y, z, 'polished_diorite' if x in (x0, x1, 6) else S.mat(ICEBRICK, x, y, z))
        for z in range(z0, z1 + 1):
            for x in (x0, x1):
                t.set(x, y, z, 'polished_diorite' if z in (z0, z1) else S.mat(ICEBRICK, x, y, z))
    # the doorway and windows
    for y in range(1, 4):
        for x in (5, 6, 7):
            t.set(x, y, z0, 'air')
    for z in (5, 8):
        for x in (x0, x1):
            if wall_top >= 3:
                t.set(x, 3, z, 'air')
    # a pitched roof of deepslate tiles, half of it fallen in (variant 0), or none (variant 1)
    if variant == 0:
        # Each roof row runs unbroken from the gable at the front to where it fell in (a ragged back, nothing hovering).
        for k in range(4):
            y = wall_top + 1 + k
            for side, x, f in ((0, x0 + k, 'east'), (1, x1 - k, 'west')):
                end = rnd.randint(z0 + 4, z1 + 1) if k else z1 + 1  # the eaves rest on the walls all along
                for z in range(z0 - 1, end + 1):
                    t.stairs(x, y, z, 'deepslate_tile_stairs', f)
        for z in range(z0 - 1, z0 + 4):
            t.slab(6, wall_top + 5, z, 'deepslate_tile_slab')
        for x in range(x0 + 1, x1):
            for k in range(4):
                if abs(x - 6) <= 4 - k:
                    t.set(x, wall_top + 1 + k, z0, 'stone_bricks')
        t.set(6, wall_top + 2, z0, 'blue_ice')
    # inside: an ice figure on a plinth, the inscription before it
    t.set(6, 1, 9, 'polished_diorite')
    t.set(6, 2, 9, 'packed_ice')
    t.set(6, 3, 9, 'packed_ice')
    t.set(6, 4, 9, 'blue_ice')
    t.set(5, 3, 9, 'packed_ice')
    t.set(7, 3, 9, 'packed_ice')
    t.tablet(6, 1, 7, 'north', 'frost_shrine/choir')
    t.lantern(4, 1, 8)
    t.lantern(8, 1, 8)
    S.rubble(t, 9, 5, 1, 1, RUBBLE, rnd, density=0.5, slabs='stone_brick_slab')
    S.crumble(t, x0, z0, x1, z1, 2, rnd, chance=0.2 if variant == 0 else 0.4, depth=2, y_max=wall_top)
    entry(t)
    return t


def vault_hall(variant):
    """The hall over the vault: a ruined hall with the stairwell at its back. The stair goes down toward the front."""
    rnd = random.Random(4000 + variant)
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
                h = 6 if (x in (0, 12) and z in (0, 12)) else max(1, int(2 + hn(x + z * 1.3) * (6 if variant else 4)))
                for y in range(1, h + 1):
                    t.set(x, y, z, 'deepslate_bricks' if (x in (0, 12) and z in (0, 12)) else S.mat(ICEBRICK, x, y, z))
    for y in range(1, 4):  # the doorway
        for x in (5, 6, 7):
            t.set(x, y, 0, 'air')
    # inner pillars, one of them fallen
    for (x, z) in ((3, 3), (9, 3), (3, 9), (9, 9)):
        h = 5 if (x, z) != (9, 3) else 1
        for y in range(1, h + 1):
            t.set(x, y, z, 'polished_diorite' if y < h else 'chiseled_stone_bricks')
    for x in range(4, 9) if variant == 0 else ():
        t.set(x, 1, 4, 'polished_diorite')  # the fallen pillar lies across the hall
    if variant == 1:
        # sarcophagi along the side walls and a partial vault of deepslate overhead
        for z in (4, 6):
            for x in (1, 2):
                t.set(x, 1, z, 'deepslate_tiles')
            t.slab(1, 2, z, 'deepslate_tile_slab')
            t.slab(2, 2, z, 'deepslate_tile_slab')
        # The north wall stands to the vault's height; what is left of the vault juts out from it, row by row, unbroken.
        for x in range(1, 12):
            for y in range(1, 8):
                if t.empty(x, y, 0) and not (5 <= x <= 7 and y <= 3):
                    t.set(x, y, 0, S.mat(ICEBRICK, x, y, 0))
            for z in range(1, rnd.randint(1, 5)):
                t.set(x, 7, z, 'deepslate_tiles')
    # the stairwell: open over the spiral's first three steps (the shaft lies under x 3..9, z 5..11); a low rail
    for x in (4, 5, 6):
        t.set(x, 0, 6, 'air')
    for x in range(3, 8):
        t.set(x, 1, 7, 'stone_brick_wall')
    for (x, z) in ((7, 6), (7, 5), (5, 5), (6, 5)):
        t.set(x, 1, z, 'stone_brick_wall')
    # the rail's end posts carry the lanterns (a lantern on a rail would float once the rail rots)
    t.set(3, 1, 7, 'chiseled_stone_bricks')
    t.set(7, 1, 5, 'chiseled_stone_bricks')
    t.lantern(3, 2, 7)
    t.lantern(7, 2, 5)
    t.jigsaw(5, 0, 6, 'down_north', DOWN, TOP, pool_id('vault_stairs'), 'minecraft:air')
    S.rubble(t, 10, 7, 1, 2, RUBBLE, rnd, density=0.4, slabs='stone_brick_slab', keep=lambda x, z: 0 < x < 12 and 0 < z < 12)
    entry(t)
    return t


def approach_gate(variant):
    """The arrival: a ruined gateway (variant 0) or two obelisks and a cairn (variant 1) where the approach begins."""
    rnd = random.Random(5000 + variant)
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
                        t.set(x, y, z, 'deepslate_bricks' if y == 0 else S.mat(BRICK, x, y, z))
        S.arch(t, 1, 11, 2, 5, 3, BRICK, 'stone_brick_stairs', depth=2, axis='x')
        t.set(6, 9, 2, 'blue_ice')
        t.set(6, 9, 3, 'blue_ice')
        for x in range(8, 12):
            if rnd.random() < 0.5:
                t.clear(x, 9, 2)
        t.lantern(1, 8, 2)
    else:
        for x0 in (1, 10):
            for x in (x0, x0 + 1):
                for z in (2, 3):
                    t.set(x, 0, z, 'deepslate_bricks')
                    t.set(x, 1, z, 'polished_diorite')
            h = 8 if x0 == 1 else 5
            for y in range(2, h):
                t.set(x0 if x0 == 1 else x0 + 1, y, 2, 'polished_diorite' if y % 3 else 'packed_ice')
            t.set(x0 if x0 == 1 else x0 + 1, h, 2, 'blue_ice')
        # a cairn beside the path, on stones of the ground layer (the foundation builds under the ground layer only)
        for (x, z) in ((11, 5), (12, 5), (11, 6), (10, 5), (12, 6)):
            t.set(x, 0, z, 'cobblestone' if (x + z) % 2 else 'stone')
        for (x, y, z) in ((11, 1, 5), (12, 1, 5), (11, 1, 6), (11, 2, 5)):
            t.set(x, y, z, 'cobblestone')
        t.lantern(11, 3, 5)
    entry(t)
    return t


# ====================================================================== the vault (rigid, underground)
SHAFT_RING = [(x, 1) for x in range(1, 6)] + [(5, z) for z in range(2, 6)] + [(x, 5) for x in range(4, 0, -1)] + \
    [(1, z) for z in range(4, 1, -1)]


def facing_to(a, b):
    """The horizontal direction from cell a to cell b (neighbours)."""
    dx, dz = b[0] - a[0], b[1] - a[1]
    return {(1, 0): 'east', (-1, 0): 'west', (0, 1): 'south', (0, -1): 'north'}[(dx, dz)]


def vault_stairs():
    """A spiral shaft 7 x 7 under the hall: 16 steps round a pillar, one turn, down 16 blocks; the doorway at the bottom
    in its west wall. Its top lies right under the hall's floor (the hall's stairwell is over its first steps)."""
    t = Tpl(7, 17, 7)
    for x in range(7):
        for y in range(17):
            for z in range(7):
                pillar = 2 <= x <= 4 and 2 <= z <= 4
                t.set(x, y, z, 'deepslate_bricks' if pillar else S.mat(VAULT_WALL, x, y, z))
    for i, (x, z) in enumerate(SHAFT_RING):
        y = 16 - i
        for yy in range(y + 1, 17):
            t.set(x, yy, z, 'air')
        if i == 0:
            t.set(x, y, z, 'polished_deepslate')  # the landing under the stairwell
        else:
            t.stairs(x, y, z, 'stone_brick_stairs', facing_to((x, z), SHAFT_RING[i - 1]))
    # the doorway out at the bottom, beside the last steps
    for z in (2, 3, 4):
        for y in (1, 2, 3):
            t.set(0, y, z, 'air')
    # soul lanterns in niches of the pillar
    for (x, y, z) in ((2, 4, 3), (3, 8, 4), (4, 12, 3)):
        t.lantern(x, y, z)
    t.jigsaw(2, 16, 1, 'up_north', TOP, DOWN, 'minecraft:empty', 'minecraft:air')
    t.jigsaw(0, 1, 3, 'west_up', OUT, IN, pool_id('vault_entry'), 'minecraft:air')
    return t


def room(w, h, d, exits, rnd, ceiling='stone_bricks'):
    """A vault chamber w x d (walls included), floor y = 0, ceiling y = h - 1; the entry in the north wall's middle,
    exits ('south', 'east', 'west') as doorways 3 wide and 3 high with their sockets."""
    t = Tpl(w, h, d)
    for x in range(w):
        for z in range(d):
            for y in range(h):
                edge = x in (0, w - 1) or z in (0, d - 1)
                if y == 0:
                    t.set(x, y, z, S.mat(VAULT_FLOOR, x, y, z))
                elif y == h - 1:
                    t.set(x, y, z, S.mat(VAULT_WALL, x, y, z) if edge else ceiling)
                elif edge:
                    t.set(x, y, z, S.mat(VAULT_WALL, x, y, z))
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


def frost_veins(t, rnd, n=6):
    """Ice breaking through the walls and floor."""
    for _ in range(n):
        x, z = rnd.randrange(t.w), rnd.randrange(t.d)
        for y in range(rnd.randint(1, 3)):
            if t.solid(x, y, z) and (x in (0, t.w - 1) or z in (0, t.d - 1) or y == 0):
                t.set(x, y, z, 'packed_ice' if rnd.random() < 0.7 else 'blue_ice')


def ante(variant):
    rnd = random.Random(6000 + variant)
    exits = [('south', pool_id('vault_rooms'))] if variant == 0 else [('east', pool_id('vault_rooms'))]
    t = room(11, 7, 11, exits, rnd)
    for (x, z) in ((2, 2), (8, 2), (2, 8), (8, 8)):
        for y in range(1, 6):
            t.set(x, y, z, 'polished_diorite' if y in (1, 5) else 'packed_ice')
    t.lantern(5, 5, 5, hanging=True)
    if variant == 0:
        t.tablet(9, 1, 5, 'west', 'frost_shrine/sigil')
        t.chest(1, 1, 5, 'east', LOOT)
        t.guardian(5, 1, 7, 'minecraft:stray')
        t.set(5, 1, 8, 'polished_deepslate')
        t.slab(5, 2, 8, 'deepslate_tile_slab')
    else:
        t.tablet(5, 1, 9, 'north', 'frost_shrine/sigil')
        t.chest(1, 1, 8, 'east', LOOT)
        t.guardian(3, 1, 5, 'minecraft:stray')
        for x in (1, 2):
            t.set(x, 1, 2, 'deepslate_tiles')
            t.slab(x, 2, 2, 'deepslate_tile_slab')
    frost_veins(t, rnd)
    return t


def corridor(variant):
    rnd = random.Random(7000 + variant)
    exit_side = ('south', 'east', 'west')[variant]
    t = room(5, 5, 7 if variant == 0 else 5, [(exit_side, pool_id('vault_rooms'))], rnd)
    t.lantern(2, 3, 3 if variant == 0 else 2, hanging=True)
    if variant == 0:
        t.set(1, 1, 2, 'cobblestone')
        t.slab(3, 1, 4, 'cobblestone_slab')
        t.set(1, 1, 3, 'cobweb')
    frost_veins(t, rnd, 3)
    return t


def treasury():
    rnd = random.Random(8001)
    t = room(11, 7, 11, [], rnd)
    for (x, z) in ((3, 3), (7, 3), (3, 7), (7, 7)):
        for y in range(1, 6):
            t.set(x, y, z, 'deepslate_bricks' if y < 5 else 'chiseled_stone_bricks')
    t.chest(5, 1, 9, 'north', LOOT)
    t.chest(1, 1, 5, 'east', LOOT)
    t.tablet(9, 1, 5, 'west', 'frost_shrine/keepers')
    t.lantern(5, 5, 5, hanging=True)
    t.guardian(4, 1, 5, NS + ':frost_shardling')
    t.guardian(6, 1, 6, NS + ':frost_shardling')
    frost_veins(t, rnd, 8)
    return t


def crypt():
    rnd = random.Random(8002)
    t = room(13, 6, 9, [('south', pool_id('vault_corridors'))], rnd)
    for x in (2, 4, 8, 10):
        for z in (2, 6):
            t.set(x, 1, z, 'deepslate_tiles')
            t.slab(x, 2, z, 'deepslate_tile_slab')
    t.tablet(6, 1, 2, 'south', 'frost_shrine/sleeper')
    t.chest(11, 1, 4, 'west', LOOT)
    t.guardian(3, 1, 4, 'minecraft:stray')
    t.guardian(9, 1, 4, 'minecraft:stray')
    t.lantern(6, 4, 4, hanging=True)
    t.set(1, 1, 7, 'cobweb')
    t.set(11, 4, 1, 'cobweb')
    frost_veins(t, rnd, 6)
    return t


def choir():
    rnd = random.Random(8003)
    t = room(11, 8, 11, [('east', pool_id('vault_corridors'))], rnd)
    # a crystal of blue ice in the middle, kneeling singers round it
    for y in range(1, 5):
        t.set(5, y, 5, 'blue_ice' if y != 4 else 'packed_ice')
    t.set(5, 0, 5, 'polished_diorite')
    for (x, z, f) in ((5, 2, 'south'), (2, 5, 'east'), (8, 5, 'west')):
        t.set(x, 1, z, 'polished_diorite')
        t.set(x, 2, z, 'packed_ice')
    t.tablet(5, 1, 8, 'north', 'frost_shrine/choir')
    t.chest(1, 1, 1, 'south', LOOT)
    t.guardian(7, 1, 7, NS + ':frost_shardling')
    t.lantern(2, 1, 2)
    t.lantern(8, 1, 8)
    frost_veins(t, rnd, 6)
    return t


def cap():
    t = Tpl(3, 4, 1)
    for x in range(3):
        for y in range(4):
            t.set(x, y, 0, ('cracked_stone_bricks', 'packed_ice', 'cobblestone')[(x + y) % 3])
    t.jigsaw(1, 1, 0, 'north_up', IN, OUT, 'minecraft:empty', 'minecraft:cracked_stone_bricks')
    return t


# ====================================================================== processors, pools, structure
def processors():
    snow = D.weighted((D.state('snow', layers=1), 6), (D.state('snow', layers=2), 3), (D.state('snow', layers=3), 1))
    stone_fill = D.weighted(('cobblestone', 5), ('stone', 4), ('andesite', 1))
    rubble_bottom = D.weighted(('cobblestone', 3), ('cobbled_deepslate', 2), ('tuff', 1))
    aging = D.rules(D.rule('stone_bricks', 'cracked_stone_bricks', 0.12), D.rule('deepslate_tiles', 'cracked_deepslate_tiles', 0.15),
                    D.rule('deepslate_bricks', 'cracked_deepslate_bricks', 0.15), D.rule('polished_diorite', 'diorite', 0.06))
    frost = D.rules(D.rule('stone_bricks', 'packed_ice', 0.04), D.rule('cobblestone', 'packed_ice', 0.05),
                    D.rule('cracked_stone_bricks', 'calcite', 0.04))
    D.processor_list(P + 'core', [  # the core's cracking is baked into its templates (age())
        D.foundation(D.weighted(('stone_bricks', 3), ('cobblestone', 2), ('packed_ice', 1)), stone_fill, rubble_bottom,
                     top_depth=1, max_depth=24, solid_depth=64),
        D.cover(snow, 0.3)])
    D.processor_list(P + 'ruin', [
        aging, frost,
        D.block_rot(0.9, '#' + NS + ':ruin_fragile'),
        D.foundation(D.weighted(('stone_bricks', 3), ('cobblestone', 2)), stone_fill, rubble_bottom,
                     D.weighted(('stone_bricks', 3), ('deepslate_bricks', 1)), top_depth=1, max_depth=32, solid_depth=5,
                     stilt_spacing=4),
        D.cover(snow, 0.35)])
    D.processor_list(P + 'path', [  # terrain_steps first (checks.run)
        D.steps({'stone_bricks': 'stone_brick_stairs', 'cracked_stone_bricks': 'stone_brick_stairs', 'cobblestone': 'cobblestone_stairs',
                 'polished_andesite': 'polished_andesite_stairs', 'stone': 'stone_stairs', 'andesite': 'andesite_stairs'}),
        D.rules(D.rule('stone_bricks', 'cobblestone', 0.12), D.rule('cracked_stone_bricks', 'packed_ice', 0.08))])
    D.processor_list(P + 'vault', [
        D.rules(D.rule('stone_bricks', 'cracked_stone_bricks', 0.2), D.rule('stone_bricks', 'packed_ice', 0.03),
                D.rule('deepslate_bricks', 'cracked_deepslate_bricks', 0.2), D.rule('deepslate_tiles', 'cracked_deepslate_tiles', 0.2))])


def common_processors():
    """Shared lists for the R-2 ruins (data-driven, vanilla where it suffices)."""
    D.processor_list('ruins/common/decay', [
        D.rules(D.rule('stone_bricks', 'cracked_stone_bricks', 0.15)),
        D.block_rot(0.85, '#' + NS + ':ruin_fragile')])
    D.processor_list('ruins/common/aged', [D.block_age(0.0)])
    D.processor_list('ruins/common/mossy', [D.block_age(0.5)])
    D.processor_list('ruins/common/overgrown', [
        D.block_age(0.5),
        D.cover(D.simple('moss_carpet'), 0.2, D.simple('vine'), 0.08)])
    D.processor_list('ruins/common/snowy', [
        D.cover(D.weighted((D.state('snow', layers=1), 6), (D.state('snow', layers=2), 3), (D.state('snow', layers=3), 1)), 0.35)])


def main():
    counts = {}

    def save(t, name):
        counts[name] = t.write(P + name)

    for v in range(3):
        save(core(v), 'core_%s' % 'abc'[v])
    save(path(11, 9, pool_id('buildings')), 'wing_path_a')
    save(path(12, 11, pool_id('buildings'), bend=1.5), 'wing_path_b')
    save(path(21, 10, pool_id('vault_hall')), 'vault_path_a')
    save(path(22, 12, pool_id('vault_hall'), bend=1.5), 'vault_path_b')
    save(path(31, 22, pool_id('approach_end')), 'approach_a')
    save(path(32, 24, pool_id('approach_end'), bend=2.0), 'approach_b')
    for v in range(2):
        save(watch_post(v), 'watch_post_%s' % 'ab'[v])
        save(shrine_house(v), 'shrine_house_%s' % 'ab'[v])
        save(vault_hall(v), 'vault_hall_%s' % 'ab'[v])
        save(approach_gate(v), 'approach_gate_%s' % 'ab'[v])
        save(ante(v), 'vault_ante_%s' % 'ab'[v])
    save(vault_stairs(), 'vault_stairs')
    for v in range(3):
        save(corridor(v), 'vault_corridor_%s' % 'abc'[v])
    save(treasury(), 'vault_treasury')
    save(crypt(), 'vault_crypt')
    save(choir(), 'vault_choir')
    save(cap(), 'vault_cap')

    processors()
    common_processors()
    core_p, ruin_p, path_p, vault_p = P + 'core', P + 'ruin', P + 'path', P + 'vault'
    D.pool(P + 'core', [D.element(P + 'core_' + v, 1, core_p) for v in 'abc'])
    D.pool(P + 'wings', [D.element(P + 'wing_path_a', 1, path_p, 'terrain_matching'), D.element(P + 'wing_path_b', 1, path_p, 'terrain_matching')])
    D.pool(P + 'vault_wing', [D.element(P + 'vault_path_a', 1, path_p, 'terrain_matching'), D.element(P + 'vault_path_b', 1, path_p, 'terrain_matching')])
    D.pool(P + 'approach', [D.element(P + 'approach_a', 1, path_p, 'terrain_matching'), D.element(P + 'approach_b', 1, path_p, 'terrain_matching')])
    D.pool(P + 'buildings', [D.element(P + n, 1, ruin_p) for n in ('watch_post_a', 'watch_post_b', 'shrine_house_a', 'shrine_house_b')])
    D.pool(P + 'vault_hall', [D.element(P + 'vault_hall_a', 1, ruin_p), D.element(P + 'vault_hall_b', 1, ruin_p)])
    D.pool(P + 'approach_end', [D.element(P + 'approach_gate_a', 1, ruin_p), D.element(P + 'approach_gate_b', 1, ruin_p)])
    D.pool(P + 'vault_stairs', [D.element(P + 'vault_stairs', 1, vault_p)])
    D.pool(P + 'vault_entry', [D.element(P + 'vault_ante_a', 1, vault_p), D.element(P + 'vault_ante_b', 1, vault_p)], fallback=P + 'vault_caps')
    D.pool(P + 'vault_corridors', [D.element(P + 'vault_corridor_a', 2, vault_p), D.element(P + 'vault_corridor_b', 1, vault_p),
                                   D.element(P + 'vault_corridor_c', 1, vault_p)], fallback=P + 'vault_caps')
    D.pool(P + 'vault_rooms', [D.element(P + n, 1, vault_p) for n in ('vault_treasury', 'vault_crypt', 'vault_choir')], fallback=P + 'vault_caps')
    D.pool(P + 'vault_caps', [D.element(P + 'vault_cap', 1, vault_p)])

    # No vanilla beard (it falls off within 4 blocks and leaves banks): the skirt blends the land over 16 blocks around the
    # core's irregular edge (12 around each outer building), cutting and filling with the local surface.
    D.ruin_structure(SID, P + 'core', size=10, max_distance=88, terrain='none', skirt={
        'margin': 16, 'building_margin': 12, 'max_cut': 16, 'max_fill': 16}, site={
        'search_radius': 24, 'search_step': 12, 'core_radius': 26, 'sample_step': 6, 'max_spread': 5,
        'outer_radius': 44, 'max_outer_rise': 8, 'max_outer_drop': 7, 'water': 'dry', 'biome_share': 0.75, 'min_y': 58})
    D.structure_set(SID, 24, 9, 715261001, exclusion=('minecraft:villages', 8))
    D.tags(SID, BIOMES)
    print('frost shrine ruin:', len(counts), 'templates,', sum(counts.values()), 'blocks')
    for k, v in counts.items():
        print('  %-22s %6d' % (k, v))
    checks.run()


if __name__ == '__main__':
    main()
