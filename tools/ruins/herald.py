"""The Herald sanctum as a ruin complex (Ruins 2.0, R-2c): a sun temple of gilded stone with a cracked dais, on a sky island over
the Fallen Stars, the Sun Herald's arena in its middle (tools/ruins/sanctum.py builds the complex; this file its look).

  * arena: the old sanctum's floor, its six gold pillars with their crystals (the cover from its supernova: its hit needs
    a clear line from its core to a player's eyes), the raw gold dais and the altar. Its sun fire kindles in patches 5 to 11
    blocks round it, on air over full blocks: the floor there stays open;
  * the cracked dais: the outer ring is the temple's raised platform, sandstone split by cracks of blackstone that run out
    from the fight ring;
  * outer ring: sun pylons (sandstone obelisks with gilded caps and a sun lamp) round the platform, more cover for the
    supernova; a broken sun gate (a half disc of gilded stone) behind the altar in the north-east; craters with fragments;
  * debris islands: a crater with its fragment, a small sun shrine (one with an islet beyond it), the arrival landing;
  * the vault: antechamber, treasury and the sun chamber, in the island's rock; Ember Acolytes keep watch.
Run: python tools/ruins/herald.py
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

SAND = S.mix(('smooth_sandstone', 6), ('cut_sandstone', 3), ('sandstone', 1))
GILT = S.mix(('waxed_cut_copper', 5), ('waxed_copper_block', 2))
CRACK = S.mix(('blackstone', 3), ('polished_blackstone', 2), ('gilded_blackstone', 1))


def outer_ring(t, variant, rnd):
    hall = lambda x, z: abs(x - HALL[0]) <= 7 and HALL[1] - 7 <= z <= HALL[1] + 7  # noqa: E731
    # sun pylons: 2 x 2 sandstone obelisks with gilded caps and a sun lamp (shroomlight) at radius 21
    count = (8, 10, 9)[variant]
    for k in range(count):
        a = k * 360 / count + 11
        x, z = round(C + math.cos(math.radians(a)) * 21), round(C + math.sin(math.radians(a)) * 21)
        if near_axis(x, z, 12) or hall(x, z):
            continue
        broken = rnd.random() < 0.3
        h = rnd.randint(2, 4) if broken else rnd.randint(7, 9)
        for i in (0, 1):
            for j in (0, 1):
                for y in range(GL + 1, GL + 1 + h):
                    t.set(x + i, y, z + j, 'chiseled_sandstone' if y == GL + 1 + h // 2 else S.mat(SAND, x + i, y, z + j))
        if not broken:
            for i in (0, 1):
                for j in (0, 1):
                    t.set(x + i, GL + 1 + h, z + j, S.mat(GILT, x + i, GL + 1 + h, z + j))
            t.set(x, GL + 2 + h, z, 'shroomlight')
        else:
            S.rubble(t, x + 2, z + 1, GL + 1, 1, SAND, rnd, density=0.5, slabs='smooth_sandstone_slab',
                     keep=lambda xx, zz: dist(xx, zz) > SC.RING_R + 0.5 and not on_avenue(xx, zz, 3) and not hall(xx, zz))
    # the sun gate: a half disc of gilded stone standing behind the altar's north side, facing it, broken through
    gx, gz = ((C + 16, C - 19), (C - 16, C - 19), (C + 19, C - 15))[variant]
    for s in range(-5, 6):
        for y in range(0, 7):
            if math.hypot(s, y) > 5.6 or (abs(s) <= 1 and y <= 3):
                continue
            x, z = gx + s, gz
            if hall(x, z):
                continue
            t.set(x, GL + 1 + y, z, S.mat(GILT, x, y, z) if math.hypot(s, y) > 4.6 else S.mat(SAND, x, y, z))
    # the cracked dais: cracks of blackstone running out from the fight ring across the platform
    for k in range(7):
        a = rnd.uniform(0, 360)
        r0 = SC.RING_R + 0.5
        for step in range(14):
            r = r0 + step * 0.9
            a += rnd.uniform(-6, 6)
            x, z = round(C + math.cos(math.radians(a)) * r), round(C + math.sin(math.radians(a)) * r)
            if r > 27 or on_avenue(x, z, 2) or hall(x, z):
                break
            if t.get(x, GL + 1, z) is None or t.is_air(x, GL + 1, z):
                t.set(x, GL, z, S.mat(CRACK, x, GL, z))


def fragments(t, variant, rnd):
    spots = [((135, 24, 3.0, 2), (45, 23, 2.5, 1)), ((45, 24, 3.5, 2),), ((140, 23, 2.5, 1), (40, 24, 3.0, 2))][variant]
    for (a, r, cr, size) in spots:
        x, z = C + math.cos(math.radians(a)) * r, C + math.sin(math.radians(a)) * r
        L.crater(t, round(x), round(z), GL, cr, rnd, SAND, CRACK, depth=2, size=size,
                 keep=lambda xx, zz: SC.RING_R + 1 < dist(xx, zz) < 25 and not on_avenue(xx, zz, 3))


def isle_decor(t, floor, rnd, kind, variant):
    for (x, z, h) in ((2, t.d - 4, 3), (t.w - 3, t.d - 3, 2 + variant)):
        if t.get(x, floor, z) is not None:
            for y in range(floor + 1, floor + 1 + h):
                t.set(x, y, z, S.mat(SAND, x, y, z))
            t.set(x, floor + 1 + h, z, 'waxed_cut_copper')


def shrine(t, floor, rnd, variant):
    """A small sun shrine: a gilded sun disc on a sandstone plinth, four broken columns round it, a tablet before it."""
    cx, cz = 8, 9
    for x in range(cx - 4, cx + 5):
        for z in range(cz - 4, cz + 5):
            if t.get(x, floor, z) is not None:
                t.set(x, floor, z, 'smooth_sandstone' if (x + z) % 2 else 'cut_sandstone')
                for y in range(floor + 1, floor + 7):
                    t.set(x, y, z, 'air')
    for (x, z) in ((cx - 3, cz - 3), (cx + 3, cz - 3), (cx - 3, cz + 3), (cx + 3, cz + 3)):
        h = 5 if (x + z + variant) % 2 else 2
        for y in range(floor + 1, floor + 1 + h):
            t.set(x, y, z, 'chiseled_sandstone' if y == floor + 1 else S.mat(SAND, x, y, z))
        if h == 5:
            t.set(x, floor + 6, z, 'waxed_cut_copper')
    t.set(cx, floor + 1, cz + 2, 'chiseled_sandstone')
    for (dx, dy) in ((0, 2), (-1, 3), (0, 3), (1, 3), (0, 4)):
        t.set(cx + dx, floor + dy, cz + 2, 'waxed_copper_block')
    t.set(cx, floor + 3, cz + 1, 'shroomlight')
    t.tablet(cx, floor + 1, cz - 1, 'north', 'herald_sanctum/dawn')


def arrival(t, floor, rnd, variant):
    for x in (t.w // 2 - 3, t.w // 2 + 3):
        h = 6 if variant == 0 or x < t.w // 2 else 3
        for i in (0,):
            for y in range(floor + 1, floor + 1 + h):
                t.set(x, y, 4, S.mat(SAND, x, y, 4))
        t.set(x, floor + 1 + h, 4, 'waxed_copper_block')
        t.set(x, floor + 2 + h, 4, 'shroomlight')
    for (x, z) in ((t.w // 2 - 2, t.d - 5), (t.w // 2 + 2, t.d - 5)):
        t.set(x, floor + 1, z, 'chiseled_sandstone')
        t.lantern(x, floor + 2, z, soul=False)


def hall_walls(t, rnd, variant):
    hn = S.Noise1D(rnd.randrange(1 << 30), scale=2.0)
    for x in range(11):
        for z in range(11):
            if x in (0, 10) or z in (0, 10):
                corner = x in (0, 10) and z in (0, 10)
                h = 6 if corner else max(1, int(2 + hn(x + z * 1.3) * (5 if variant else 4)))
                for y in range(1, h + 1):
                    t.set(x, y, z, 'chiseled_sandstone' if corner and y % 3 == 0 else (S.mat(GILT, x, y, z) if y == 3 else S.mat(SAND, x, y, z)))
                if corner:
                    t.set(x, h + 1, z, 'waxed_cut_copper')


def hall_decor(t, rnd, variant):
    if variant == 1:
        t.set(9, 1, 8, 'cut_sandstone')
        t.tablet(8, 1, 8, 'west', 'herald_sanctum/dawn')
    t.lantern(1, 1, 1, soul=False)
    t.lantern(9, 1, 1, soul=False)


def chamber_decor(t):
    """The sun chamber: a sun of shroomlight in a gilded ring on the ceiling's middle, rays of copper in the floor."""
    for a in range(0, 360, 45):
        for k in range(1, 5):
            x, z = round(6 + k * math.cos(math.radians(a))), round(5 + k * math.sin(math.radians(a)))
            if 0 < x < 12 and 0 < z < 10:
                t.set(x, 0, z, 'waxed_cut_copper')
    for y in range(1, 4):
        t.set(6, y, 5, 'chiseled_sandstone')
    t.set(6, 4, 5, 'shroomlight')
    t.set(6, 5, 5, 'waxed_copper_block')


THEME = SC.Theme(
    sid='herald_sanctum', key='herald', seed=73000, fixed_y=222,
    altar='herald_altar', old_theme={'ring': 'orange_stained_glass', 'pillar': 'gold_block', 'dais': 'raw_gold_block'}, old_salt=715263103,
    ring_floor=S.mix(('smooth_sandstone', 5), ('cut_sandstone', 3), (L.STAR_BRICKS, 2), ('sandstone', 1)),
    paving=S.mix(('cut_sandstone', 5), ('smooth_sandstone', 4), ('chiseled_sandstone', 1)), trim='waxed_cut_copper', slab='smooth_sandstone_slab',
    rubble=SAND, edge_floor=S.mix((L.STARLIT, 3), (L.STARSTONE, 3), ('smooth_sandstone', 3), ('blackstone', 1)), under_accent=L.STARLIT,
    socket_block='minecraft:cut_sandstone', aging={'minecraft:smooth_sandstone': ('minecraft:sandstone', 0.05)},
    bridge_spine='polished_blackstone', bridge_deck=S.mix(('cut_sandstone', 4), ('smooth_sandstone', 3), ('polished_blackstone', 1)),
    post='chiseled_sandstone', post_top='lantern', post_top_props={'hanging': 'false', 'waterlogged': 'false'}, rail='sandstone_wall',
    isle_floor=S.mix((L.STARLIT, 3), (L.STARSTONE, 3), ('smooth_sandstone', 2), ('cut_sandstone', 1)), scorch=CRACK,
    vault_floor=S.mix(('cut_sandstone', 5), ('smooth_sandstone', 4), ('polished_blackstone', 1)),
    vault_wall=S.mix(('smooth_sandstone', 5), ('cut_sandstone', 3), (L.STAR_BRICKS, 2)), vault_ceiling='smooth_sandstone', vault_column='chiseled_sandstone',
    vault_ceiling_block='waxed_cut_copper', vault_floor_block='cut_sandstone', vault_pillar='chiseled_sandstone', vault_stairs_mat='smooth_sandstone_stairs',
    weathering=[('smooth_sandstone', 'sandstone', 0.05)], vault_weathering=[('smooth_sandstone', 'sandstone', 0.08)],
    loot=NS + ':chests/ruins/herald_vault', guardian=NS + ':ember_acolyte', chamber_name='sun_chamber',
    outer_ring=outer_ring, fragments=fragments, isle_decor=isle_decor, shrine=shrine, arrival=arrival, hall_walls=hall_walls,
    hall_decor=hall_decor, chamber_decor=chamber_decor)

if __name__ == '__main__':
    SC.build(THEME)
