"""The Seraph sanctum as a ruin complex (Ruins 2.0, R-2c): a white and gold celestial cloister on a sky island over the Fallen
Stars, the Astral Seraph's arena in its middle (tools/ruins/sanctum.py builds the complex; this file gives its look).

  * arena: the old sanctum's floor, its six quartz pillars with their crystals (the seraph's own crystal pillars rise at
    radius 8 round it in stage 2: the floor there stays open), the dais and the altar;
  * outer ring: a cloister colonnade of quartz pillars with gilded (fresh copper) capitals, lintels broken here and there,
    a low cloister wall behind it, two choir statues at the approach, craters with fallen fragments in the south-west
    and south-east;
  * debris islands: a crater with its fragment, a small chapel (one with an islet beyond it), the arrival landing;
  * the vault: antechamber, treasury and the crystal choir, in the island's rock; Crystal Wardens keep watch.
Run: python tools/ruins/seraph.py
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
from sanctum import C, GL, HALL, dist, near_axis, on_avenue  # noqa: E402
from tpl import NS  # noqa: E402

WHITE = S.mix(('smooth_quartz', 6), ('quartz_bricks', 4), ('calcite', 3))
GILT = S.mix(('waxed_cut_copper', 5), ('waxed_copper_block', 2))


def outer_ring(t, variant, rnd):
    """The cloister: a colonnade at radius 21, a low wall at 26, statues at the approach."""
    hall = lambda x, z: abs(x - HALL[0]) <= 7 and HALL[1] - 7 <= z <= HALL[1] + 7  # noqa: E731
    pillars = []
    for k in range(24):
        a = k * 15 + (7.5 if variant == 1 else 0)
        x, z = round(C + math.cos(math.radians(a)) * 21), round(C + math.sin(math.radians(a)) * 21)
        if near_axis(x, z, 10) or hall(x, z):
            continue
        broken = rnd.random() < (0.25, 0.35, 0.3)[variant]
        h = rnd.randint(1, 3) if broken else 6
        for y in range(GL + 1, GL + 1 + h):
            t.set(x, y, z, 'quartz_pillar')
        if not broken:
            t.set(x, GL + 7, z, S.mat(GILT, x, GL + 7, z))  # the gilded capital
            pillars.append((a, x, z))
        else:
            S.rubble(t, x + rnd.choice((-1, 1)), z + rnd.choice((-1, 1)), GL + 1, 1, WHITE, rnd, density=0.5, slabs='smooth_quartz_slab',
                     keep=lambda xx, zz: dist(xx, zz) > SC.RING_R + 0.5 and not on_avenue(xx, zz, 3) and not hall(xx, zz))
    # lintels between neighbouring standing pillars (some fell): smooth quartz at the capitals' height
    for (a1, x1, z1), (a2, x2, z2) in zip(pillars, pillars[1:] + pillars[:1]):
        if (a2 - a1) % 360 > 16 or rnd.random() < 0.3:
            continue
        for (x, z) in L.line4(x1, z1, x2, z2)[1:-1]:
            t.set(x, GL + 7, z, 'smooth_quartz')
    # the cloister wall: low, broken, white with a gilded course
    hn = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=24)
    gaps = [(g, 11.0) for g in SC.AXES.values()] + [(270, 16.0)]
    S.ring_wall(t, C, C, 25.5, 26.8, GL + 1, lambda a: 0 if hn(a / 15.0) < 0.2 else int(1 + hn(a / 15.0) * 4),
                lambda x, y, z, r=None: S.mat(GILT, x, y, z) if y == GL + 3 else S.mat(WHITE, x, y, z), gaps=gaps, cap='diorite_wall')
    # choir statues flanking the approach (south), end rods for halos
    for s in (-1, 1):
        sx, sz = C + 6 * s, C + 23
        S.statue(t, sx, sz, GL + 1, 'south', 'quartz_block', 'smooth_quartz', 'waxed_cut_copper', 'priest' if (variant + (s > 0)) % 2 else 'knight')
        t.set(sx, GL + 10, sz, 'end_rod', facing='up') if t.get(sx, GL + 9, sz) else None
    # lanterns at the foot of the colonnade
    for (a, x, z) in pillars[::3]:
        ix, iz = round(C + math.cos(math.radians(a)) * 19.5), round(C + math.sin(math.radians(a)) * 19.5)
        if t.empty(ix, GL + 1, iz) and not on_avenue(ix, iz, 3):
            t.set(ix, GL, iz, 'chiseled_quartz_block')
            t.lantern(ix, GL + 1, iz, soul=False)


def fragments(t, variant, rnd):
    spots = [((135, 24, 3.0, 2), (45, 23, 2.5, 1)), ((140, 23, 3.5, 2),), ((130, 24, 2.5, 1), (50, 24, 3.0, 2))][variant]
    for (a, r, cr, size) in spots:
        x, z = C + math.cos(math.radians(a)) * r, C + math.sin(math.radians(a)) * r
        L.crater(t, round(x), round(z), GL, cr, rnd, WHITE, SCORCH, depth=2, size=size,
                 keep=lambda xx, zz: SC.RING_R + 1 < dist(xx, zz) < 25 and not on_avenue(xx, zz, 3))


def isle_decor(t, floor, rnd, kind, variant):
    # two broken quartz pillars at the island's back
    for (x, z, h) in ((2, t.d - 4, 3 + variant), (t.w - 3, t.d - 3, 2)):
        if t.get(x, floor, z) is not None:
            for y in range(floor + 1, floor + 1 + h):
                t.set(x, y, z, 'quartz_pillar')


def shrine(t, floor, rnd, variant):
    """A small chapel: quartz walls, a gilded altar with a tablet before it, a broken dome (variant 0) or roofless (1)."""
    x0, x1, z0, z1 = 4, 12, 4, 12
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            t.set(x, floor, z, 'smooth_quartz' if (x + z) % 2 else 'quartz_bricks')
            for y in range(floor + 1, floor + 8):
                t.set(x, y, z, 'air')
    top = floor + (5 if variant == 0 else 3)
    for y in range(floor + 1, top + 1):
        for x in range(x0, x1 + 1):
            for z in (z0, z1):
                t.set(x, y, z, 'quartz_pillar' if x in (x0, x1) else S.mat(WHITE, x, y, z))
        for z in range(z0, z1 + 1):
            for x in (x0, x1):
                t.set(x, y, z, 'quartz_pillar' if z in (z0, z1) else S.mat(WHITE, x, y, z))
    for y in range(floor + 1, floor + 4):
        for x in (7, 8, 9):
            t.set(x, y, z0, 'air')
    if variant == 0:
        for x in range(x0 + 1, x1):  # the dome's first ring, broken
            for z in range(z0 + 1, z1):
                if (x in (x0 + 1, x1 - 1) or z in (z0 + 1, z1 - 1)) and rnd.random() < 0.7:
                    t.set(x, top, z, 'smooth_quartz_slab', type='bottom', waterlogged='false')
    t.set(8, floor + 1, z1 - 1, 'waxed_copper_block')
    t.set(8, floor + 2, z1 - 1, 'chiseled_quartz_block')
    L.crystal(t, 8, floor + 3, z1 - 1)
    t.tablet(8, floor + 1, z1 - 3, 'north', 'seraph_sanctum/hymn')
    t.lantern(5, floor + 1, 5, soul=False)
    t.lantern(11, floor + 1, 11, soul=False)
    S.crumble(t, x0, z0, x1, z1, floor + 2, rnd, chance=0.2, depth=2, y_max=top - 1)


def arrival(t, floor, rnd, variant):
    """Two quartz pillars with gilded tops and halos (end rods), and lanterns on the landing."""
    for x in (t.w // 2 - 3, t.w // 2 + 3):
        h = 6 if variant == 0 else (6 if x < t.w // 2 else 3)
        for y in range(floor + 1, floor + 1 + h):
            t.set(x, y, 4, 'quartz_pillar')
        t.set(x, floor + 1 + h, 4, 'waxed_copper_block')
        t.set(x, floor + 2 + h, 4, 'end_rod', facing='up')
    for (x, z) in ((t.w // 2 - 2, t.d - 5), (t.w // 2 + 2, t.d - 5)):
        t.set(x, floor + 1, z, 'chiseled_quartz_block')
        t.lantern(x, floor + 2, z, soul=False)


def hall_walls(t, rnd, variant):
    hn = S.Noise1D(rnd.randrange(1 << 30), scale=2.0)
    for x in range(11):
        for z in range(11):
            if x in (0, 10) or z in (0, 10):
                corner = x in (0, 10) and z in (0, 10)
                h = 6 if corner else max(1, int(2 + hn(x + z * 1.3) * (5 if variant else 4)))
                for y in range(1, h + 1):
                    t.set(x, y, z, 'quartz_pillar' if corner else (S.mat(GILT, x, y, z) if y == 3 else S.mat(WHITE, x, y, z)))
                if corner:
                    t.set(x, h + 1, z, 'end_rod', facing='up')


def hall_decor(t, rnd, variant):
    if variant == 1:
        t.set(9, 1, 8, 'quartz_bricks')
        t.tablet(8, 1, 8, 'west', 'seraph_sanctum/hymn')
    for (x, z) in ((1, 1), (9, 1)):
        t.lantern(x, 1, z, soul=False)


def chamber_decor(t):
    """The crystal choir: pedestals of starlit starstone in a circle, a crystal on each, round a quartz pillar of light."""
    for k in range(6):
        a = math.radians(k * 60)
        x, z = round(6 + 3.5 * math.cos(a)), round(5 + 3 * math.sin(a))
        t.set(x, 1, z, L.STARLIT)
        L.crystal(t, x, 2, z)
    for y in range(1, 6):
        t.set(6, y, 5, 'quartz_pillar' if y < 5 else 'glowstone')


SCORCH = S.mix(('blackstone', 3), ('basalt', 2), ('obsidian', 2), (L.STARSTONE, 2), ('calcite', 1))

THEME = SC.Theme(
    sid='seraph_sanctum', key='seraph', seed=71000, fixed_y=228,
    altar='seraph_altar', old_theme={'ring': 'white_stained_glass', 'pillar': 'quartz_pillar', 'dais': 'smooth_quartz'}, old_salt=715263101,
    ring_floor=S.mix(('quartz_bricks', 5), ('smooth_quartz', 3), ('calcite', 3), (L.STAR_BRICKS, 2)),
    paving=S.mix(('smooth_quartz', 6), ('quartz_bricks', 3), ('calcite', 2)), trim='chiseled_quartz_block', slab='smooth_quartz_slab',
    rubble=WHITE, edge_floor=S.mix(('calcite', 4), (L.STARLIT, 3), (L.STARSTONE, 3), ('quartz_bricks', 2)), under_accent=L.STARLIT,
    socket_block='minecraft:quartz_bricks', aging={'minecraft:quartz_bricks': ('minecraft:calcite', 0.04)},
    bridge_spine='smooth_quartz', bridge_deck=S.mix(('quartz_bricks', 5), ('smooth_quartz', 3), ('calcite', 2)),
    post='quartz_pillar', post_top='end_rod', post_top_props={'facing': 'up'}, rail='diorite_wall',
    isle_floor=S.mix(('calcite', 4), (L.STARLIT, 2), ('quartz_bricks', 2), (L.STARSTONE, 2)), scorch=SCORCH,
    vault_floor=S.mix(('smooth_quartz', 5), ('quartz_bricks', 4), ('polished_diorite', 1)),
    vault_wall=S.mix(('quartz_bricks', 6), ('calcite', 2), (L.STAR_BRICKS, 2)), vault_ceiling='smooth_quartz', vault_column='quartz_pillar',
    vault_ceiling_block='chiseled_quartz_block', vault_floor_block='smooth_quartz', vault_pillar='quartz_pillar', vault_stairs_mat='quartz_stairs',
    weathering=[('quartz_bricks', 'calcite', 0.04)], vault_weathering=[('quartz_bricks', 'calcite', 0.06)],
    loot=NS + ':chests/ruins/seraph_vault', guardian=NS + ':crystal_warden', chamber_name='choir',
    outer_ring=outer_ring, fragments=fragments, isle_decor=isle_decor, shrine=shrine, arrival=arrival, hall_walls=hall_walls,
    hall_decor=hall_decor, chamber_decor=chamber_decor)

if __name__ == '__main__':
    SC.build(THEME)
