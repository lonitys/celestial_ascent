"""The Leviathan sanctum as a ruin complex (Ruins 2.0, R-2c): a nebula-stained observatory torn open, on a sky island over the
Fallen Stars, the Nebula Leviathan's arena in its middle (tools/ruins/sanctum.py builds the complex; this file its look).

  * arena: the old sanctum's floor, its six purpur pillars with their crystals, the amethyst dais and the altar;
  * the torn side (south-east): the island ends 4 blocks past the fight floor, thinning to its edge. The leviathan's rim
    break (stage 3) needs exactly that: island columns 3 to 16 thick within 2 blocks of the void, within 24 of its home
    (NebulaLeviathan.rimColumns). Elsewhere the island reaches 28 to 31 out, beyond its scan, so the outer ruins and the
    vault hall never break;
  * outer ring: the observatory's ring wall of purpur and deepslate stained with nebula glass, its copper dome ribs broken
    off over the ring, the great telescope on its mount in the west, a crater with a fragment in the south-west;
  * debris islands: a crater with its fragment, a broken telescope platform (one with an islet beyond it), the arrival;
  * the vault: antechamber, treasury and the orrery, in the island's rock; Starlings keep watch.
Run: python tools/ruins/leviathan.py
"""
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.dirname(HERE))

import sanctum as SC  # noqa: E402
import shapes as S  # noqa: E402
import starlib as L  # noqa: E402
from sanctum import C, GL, HALL, dist, angle, near_axis, on_avenue  # noqa: E402
from tpl import NS  # noqa: E402

NOTCH = (45.0, 26.0, 17.5)  # the torn side: centred south-east, 26 degrees either side, the island's edge at 17.5
PURPLE = S.mix(('purpur_block', 6), ('purpur_pillar', 1), (L.STAR_BRICKS, 3), ('deepslate_tiles', 2))
NEBULA = S.mix(('purple_stained_glass', 3), ('magenta_stained_glass', 2), ('amethyst_block', 2), ('crying_obsidian', 1))
RIB = S.mix(('waxed_oxidized_cut_copper', 6), ('waxed_weathered_cut_copper', 2))


def torn(x, z, pad=10.0):
    """In or near the torn side's sector (nothing is built there: it breaks away)."""
    off = abs((angle(x, z) - NOTCH[0] + 180) % 360 - 180)
    return off <= NOTCH[1] + pad


def outer_ring(t, variant, rnd):
    hall = lambda x, z: abs(x - HALL[0]) <= 7 and HALL[1] - 7 <= z <= HALL[1] + 7  # noqa: E731
    # the observatory's ring wall at 23..25, broken, stained with nebula glass in its windows
    hn = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=24)
    gaps = [(g, 11.0) for g in SC.AXES.values()] + [(270, 16.0), (NOTCH[0], NOTCH[1] + 10)]

    def wall_mat(x, y, z, r=None):
        if y == GL + 1:
            return 'deepslate_tiles'
        return S.mat(NEBULA, x, y, z) if (y == GL + 4 and (x + z) % 3 == 0) else S.mat(PURPLE, x, y, z)
    S.ring_wall(t, C, C, 23.0, 24.6, GL + 1, lambda a: 0 if hn(a / 15.0) < 0.18 else int(2 + hn(a / 15.0) * 6), wall_mat,
                gaps=gaps, cap='purpur_slab')
    # copper dome ribs: from the wall they curve up and in over the outer ring, broken off before the fight ring
    ribs = [a for a in range(10, 360, 40) if not torn(C + math.cos(math.radians(a)) * 24, C + math.sin(math.radians(a)) * 24)
            and not hall(round(C + math.cos(math.radians(a)) * 24), round(C + math.sin(math.radians(a)) * 24))
            and not near_axis(round(C + math.cos(math.radians(a)) * 24), round(C + math.sin(math.radians(a)) * 24), 12)]
    for a in ribs:
        reach = rnd.uniform(2.5, 5.5)
        last = None
        for k in range(0, 40):
            u = k / 39.0
            rr = 24 - u * reach
            y = GL + 1 + round(u * 11)
            x, z = round(C + math.cos(math.radians(a)) * rr), round(C + math.sin(math.radians(a)) * rr)
            if last is not None and (x, z) != last[:2] and y != last[2]:
                t.set(x, last[2], z, S.mat(RIB, x, last[2], z))
            t.set(x, y, z, S.mat(RIB, x, y, z))
            last = (x, z, y)
        t.set(last[0], last[2] + 1, last[1], 'end_rod', facing='up')
    # the great telescope in the west, on its mount (variant: pointing north-west or fallen)
    mx, mz = C - 21, C - 9 if variant != 1 else C + 9
    for i in (-1, 0, 1):
        for j in (-1, 0, 1):
            t.set(mx + i, GL + 1, mz + j, 'deepslate_tiles')
            t.set(mx + i, GL + 2, mz + j, S.mat(PURPLE, mx + i, GL + 2, mz + j))
    if variant == 2:
        for k in range(8):  # fallen: the tube lies along the ring
            x = mx + 2 + k
            for (dy, dz) in ((1, 0), (2, 0), (1, 1), (1, -1)):
                if t.empty(x, GL + dy, mz + dz):
                    t.set(x, GL + dy, mz + dz, S.mat(RIB, x, GL + dy, mz + dz))
        t.set(mx + 2, GL + 2, mz, 'tinted_glass')
    else:
        for k in range(8):
            x, y = mx + k // 2, GL + 3 + k
            t.set(x, y, mz, S.mat(RIB, x, y, mz))
            t.set(x + 1 if k % 2 else x, y, mz, S.mat(RIB, x + 1, y, mz))
        t.set(mx + 4, GL + 11, mz, 'tinted_glass')
    # nebula shards: glass and amethyst stuck in the floor of the outer ring
    for i in range(14):
        a = rnd.uniform(0, 360)
        r = rnd.uniform(18.5, 22.5)
        x, z = round(C + math.cos(math.radians(a)) * r), round(C + math.sin(math.radians(a)) * r)
        if torn(x, z, 4) or on_avenue(x, z, 3) or hall(x, z) or not t.empty(x, GL + 1, z):
            continue
        t.set(x, GL, z, 'amethyst_block')
        t.set(x, GL + 1, z, rnd.choice(('amethyst_cluster', 'large_amethyst_bud')), facing='up', waterlogged='false')


def fragments(t, variant, rnd):
    spots = [((135, 23, 3.0, 2),), ((140, 22, 3.5, 2), (225, 24, 2.5, 1)), ((130, 23, 2.5, 1),)][variant]
    for (a, r, cr, size) in spots:
        x, z = C + math.cos(math.radians(a)) * r, C + math.sin(math.radians(a)) * r
        L.crater(t, round(x), round(z), GL, cr, rnd, PURPLE, SCORCH, depth=2, size=size,
                 keep=lambda xx, zz: SC.RING_R + 1 < dist(xx, zz) < 22.5 and not on_avenue(xx, zz, 3) and not torn(xx, zz, 4))


def isle_decor(t, floor, rnd, kind, variant):
    for (x, z, h) in ((2, t.d - 4, 2 + variant), (t.w - 3, t.d - 3, 3)):
        if t.get(x, floor, z) is not None:
            for y in range(floor + 1, floor + 1 + h):
                t.set(x, y, z, 'purpur_pillar')
            t.set(x, floor + 1 + h, z, 'amethyst_cluster', facing='up', waterlogged='false')


def shrine(t, floor, rnd, variant):
    """A broken telescope platform: a round deck of deepslate tiles, a low purpur parapet, the mount and its tube; nebula
    glass in the parapet; the tablet at the mount's foot."""
    cx, cz = 8, 8
    for x in range(t.w):
        for z in range(t.d):
            d = math.hypot(x - cx, z - cz)
            if d <= 5.5 and t.get(x, floor, z) is not None:
                t.set(x, floor, z, 'deepslate_tiles' if d > 1.5 else 'purpur_block')
                for y in range(floor + 1, floor + 6):
                    t.set(x, y, z, 'air')
            if 5.5 < d <= 6.5 and t.get(x, floor, z) is not None and not (abs(x - cx) <= 1 and z < cz):
                h = 1 + (hash((x, z)) % 3 if variant == 0 else hash((x, z)) % 2)
                for y in range(floor + 1, floor + 1 + h):
                    t.set(x, y, z, S.mat(NEBULA if y == floor + 2 else PURPLE, x, y, z))
    for y in range(floor + 1, floor + 3):
        t.set(cx, y, cz, 'purpur_pillar')
    for k in range(5 if variant == 0 else 3):  # the tube leans up out of the mount, each block on the one before
        x = cx + k // 2
        t.set(x, floor + 3 + k, cz, S.mat(RIB, x, floor + 3 + k, cz))
        if k % 2:
            t.set(x + 1, floor + 3 + k, cz, S.mat(RIB, x + 1, floor + 3 + k, cz))
    t.tablet(cx, floor + 1, cz - 2, 'north', 'leviathan_sanctum/torn')
    t.set(cx - 3, floor + 1, cz + 2, 'amethyst_block')
    t.lantern(cx - 3, floor + 2, cz + 2)


def arrival(t, floor, rnd, variant):
    for x in (t.w // 2 - 3, t.w // 2 + 3):
        h = 5 if variant == 0 or x < t.w // 2 else 3
        for y in range(floor + 1, floor + 1 + h):
            t.set(x, y, 4, 'purpur_pillar' if y < floor + h else 'crying_obsidian')
        t.set(x, floor + 1 + h, 4, 'end_rod', facing='up')
    for (x, z) in ((t.w // 2 - 2, t.d - 5), (t.w // 2 + 2, t.d - 5)):
        t.set(x, floor + 1, z, 'amethyst_block')
        t.lantern(x, floor + 2, z)


def hall_walls(t, rnd, variant):
    hn = S.Noise1D(rnd.randrange(1 << 30), scale=2.0)
    for x in range(11):
        for z in range(11):
            if x in (0, 10) or z in (0, 10):
                corner = x in (0, 10) and z in (0, 10)
                h = 6 if corner else max(1, int(2 + hn(x + z * 1.3) * (5 if variant else 4)))
                for y in range(1, h + 1):
                    t.set(x, y, z, 'purpur_pillar' if corner else (S.mat(NEBULA, x, y, z) if y == 3 and (x + z) % 2 else S.mat(PURPLE, x, y, z)))
                if corner:
                    t.set(x, h + 1, z, 'end_rod', facing='up')


def hall_decor(t, rnd, variant):
    if variant == 1:
        t.set(9, 1, 8, 'purpur_block')
        t.tablet(8, 1, 8, 'west', 'leviathan_sanctum/torn')
    t.lantern(1, 1, 1)
    t.lantern(9, 1, 1)


def chamber_decor(t):
    """The orrery: copper rings round a starlit orb on a purpur column, a floor of nebula glass over starstone."""
    for x in range(3, 10):
        for z in range(2, 9):
            if (x + z) % 3 == 0:
                t.set(x, 0, z, 'purple_stained_glass' if (x * z) % 2 else 'amethyst_block')
    for y in range(1, 4):
        t.set(6, y, 5, 'purpur_pillar')
    t.set(6, 4, 5, L.STARLIT)
    for a in range(0, 360, 30):
        x, z = round(6 + 3 * math.cos(math.radians(a))), round(5 + 3 * math.sin(math.radians(a)))
        t.slab(x, 1, z, 'waxed_oxidized_cut_copper_slab')


SCORCH = S.mix(('blackstone', 3), ('obsidian', 3), ('crying_obsidian', 1), (L.STARSTONE, 2))

THEME = SC.Theme(
    sid='leviathan_sanctum', key='leviathan', seed=72000, fixed_y=234, notch=NOTCH,
    altar='leviathan_altar', old_theme={'ring': 'purple_stained_glass', 'pillar': 'purpur_pillar', 'dais': 'amethyst_block'}, old_salt=715263102,
    ring_floor=S.mix((L.STAR_BRICKS, 5), ('purpur_block', 3), ('deepslate_tiles', 2), (L.STARSTONE, 2)),
    paving=S.mix(('purpur_block', 5), (L.STAR_BRICKS, 4), ('deepslate_tiles', 2)), trim='purpur_pillar', slab='purpur_slab',
    rubble=PURPLE, edge_floor=S.mix((L.STARLIT, 4), (L.STARSTONE, 4), ('purpur_block', 1), ('deepslate_tiles', 1)), under_accent=L.STARLIT,
    socket_block='minecraft:purpur_block', aging={'minecraft:purpur_block': ('minecraft:purpur_pillar', 0.03)},
    bridge_spine='deepslate_tiles', bridge_deck=S.mix(('purpur_block', 4), (L.STAR_BRICKS, 3), ('deepslate_tiles', 2)),
    post='purpur_pillar', post_top='end_rod', post_top_props={'facing': 'up'}, rail='deepslate_tile_wall',
    isle_floor=S.mix((L.STARLIT, 3), (L.STARSTONE, 3), ('purpur_block', 2), ('deepslate_tiles', 1)), scorch=SCORCH,
    vault_floor=S.mix(('deepslate_tiles', 5), ('purpur_block', 4), ('polished_deepslate', 1)),
    vault_wall=S.mix(('purpur_block', 5), (L.STAR_BRICKS, 3), ('deepslate_tiles', 2)), vault_ceiling='polished_deepslate', vault_column='purpur_pillar',
    vault_ceiling_block='crying_obsidian', vault_floor_block='deepslate_tiles', vault_pillar='purpur_pillar', vault_stairs_mat='purpur_stairs',
    weathering=[('purpur_block', 'purpur_pillar', 0.03), ('deepslate_tiles', 'cracked_deepslate_tiles', 0.1)],
    vault_weathering=[('deepslate_tiles', 'cracked_deepslate_tiles', 0.15)],
    loot=NS + ':chests/ruins/leviathan_vault', guardian=NS + ':starling', chamber_name='orrery',
    outer_ring=outer_ring, fragments=fragments, isle_decor=isle_decor, shrine=shrine, arrival=arrival, hall_walls=hall_walls,
    hall_decor=hall_decor, chamber_decor=chamber_decor)

if __name__ == '__main__':
    SC.build(THEME)
