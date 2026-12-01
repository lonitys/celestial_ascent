"""The Seraph sanctum as a ruin complex (Ruins 2.0, R-2c): a white and gold celestial cloister on a sky island over the Fallen
Stars, the Astral Seraph's arena in its middle (tools/ruins/sanctum.py has what the sanctums share; this file its layout and
look).

Layout (the core 65 x 65 centred on the altar, fixed_y 232):
  * the island: a quatrefoil, a cross of four round lobes (the cloister's wings) round a disc of radius 22, its underside a
    smooth deep bowl with a keel under the vault;
  * the arena: the old sanctum's floor, its six quartz pillars with their crystals (the seraph's own crystal pillars rise at
    radius 8 round it in stage 2: that floor stays open), the dais and the altar;
  * round it a colonnade of quartz pillars with gold capitals and lintels, some fallen; low cloister walls with a gold course
    round the north, south and west wings; two choir statues at the south nave;
  * the east wing holds the vault hall (the vault runs west under the arena: antechamber, then the treasury or the crystal
    choir, a round domed room);
  * three bridges: south along the nave to the arrival landing and its stair down to the plain, north to a chapel island (with
    an islet beyond it), west to a fragment's crater island.
Run: python tools/ruins/seraph.py
"""
import math
import os
import random
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.dirname(HERE))

import sanctum as SC  # noqa: E402
import shapes as S  # noqa: E402
import starlib as L  # noqa: E402
from tpl import NS, Tpl  # noqa: E402

W, C, GL = 65, 32, 26
H = GL + 13
LOBES = {'north': (C, C - 21), 'east': (C + 21, C), 'south': (C, C + 21), 'west': (C - 21, C)}
LOBE_R = {'north': 11.0, 'east': 13.5, 'south': 11.0, 'west': 11.0}  # the east wing, the widest, holds the vault hall
HALL = (C + 23, C + 2)  # the hall's base socket (east wing), its north to the core's north: the vault runs west
HALL_TOP = 'north'
SOCKETS = {'north': (C, 0), 'south': (C, W - 1), 'west': (0, C)}

WHITE = S.mix(('smooth_quartz', 6), ('quartz_bricks', 4), ('calcite', 1))
GOLD = 'gold_block'
GOLD_COURSE = S.mix(('raw_gold_block', 3), ('gold_block', 1))
# Floors: white, weathered at about 6 % into calcite (no dark holes)
PAVING = S.mix(('smooth_quartz', 55), ('quartz_bricks', 39), ('calcite', 6))
RING_FLOOR = S.mix(('quartz_bricks', 60), ('smooth_quartz', 34), ('calcite', 6))
SCORCH = S.mix(('calcite', 3), ('diorite', 2), ('smooth_basalt', 1))


def dist(x, z):
    return math.hypot(x - C, z - C)


def inside(x, z):
    """How far (blocks) a column lies inside the quatrefoil's outline (the sockets' ends reach the template's side)."""
    e = 22.0 - dist(x, z)
    for side, (lx, lz) in LOBES.items():
        e = max(e, LOBE_R[side] - math.hypot(x - lx, z - lz))
    e += 0.9 * (L.noise2(x, z, 5.0, 7101) - 0.5)
    for (sx, sz) in SOCKETS.values():
        if (sx == C and abs(x - C) <= 2 and abs(z - sz) <= 4) or (sz == C and abs(z - C) <= 2 and abs(x - sx) <= 4):
            e = max(e, 3.0 - max(abs(x - C) if sx == C else abs(z - C), 0))
    return e


VAULT = SC.vault_cells(HALL, HALL_TOP, 'south', [SC.TREASURY, (13, 13)])
KEEL = SC.keel_map(W, W, VAULT)


def depth(x, z, e):
    """A smooth deep bowl (lumpy), the keel under the vault, rounded off toward the edge."""
    d = dist(x, z)
    bowl = 24.0 * math.sqrt(max(0.0, 1 - (d / 34.0) ** 2)) * (0.9 + 0.2 * L.noise2(x, z, 7.0, 7103))
    return min(GL, SC.profile(e, max(bowl, KEEL[(x, z)])))


def on_avenue(x, z, half=2):
    """In a paved avenue from the fight floor: north, south and west to the sockets, east to the hall."""
    if dist(x, z) <= SC.FIGHT:
        return False
    return (abs(x - C) <= half) or (abs(z - C) <= half and x < C) or (abs(z - C) <= half and C < x < HALL[0] - 4)


def core(th, variant):
    rnd = random.Random(th.seed + 1000 + variant)
    t = Tpl(W, H, W)
    hall = SC.hall_cells(HALL, HALL_TOP)
    near_hall = SC.grow(hall, 1)
    # the colonnade at radius 20: quartz pillars with gold capitals, lintels between standing neighbours, some fallen
    pillars = []
    for k in range(24):
        a = k * 15 + (7.5 if variant == 1 else 0)
        x, z = round(C + math.cos(math.radians(a)) * 20), round(C + math.sin(math.radians(a)) * 20)
        if on_avenue(x, z, 3) or (x, z) in near_hall:
            continue
        broken = rnd.random() < (0.25, 0.35, 0.3)[variant]
        h = rnd.randint(1, 3) if broken else 6
        for y in range(GL + 1, GL + 1 + h):
            t.set(x, y, z, 'quartz_pillar')
        if not broken:
            t.set(x, GL + 7, z, GOLD)
            pillars.append((a, x, z))
        else:
            S.rubble(t, x + rnd.choice((-1, 1)), z + rnd.choice((-1, 1)), GL + 1, 1, WHITE, rnd, density=0.5, slabs='smooth_quartz_slab',
                     keep=lambda xx, zz: dist(xx, zz) > SC.RING_R + 0.5 and not on_avenue(xx, zz, 3) and (xx, zz) not in near_hall)
    for (a1, x1, z1), (a2, x2, z2) in zip(pillars, pillars[1:] + pillars[:1]):
        if (a2 - a1) % 360 > 16 or rnd.random() < 0.3:
            continue
        for (x, z) in L.line4(x1, z1, x2, z2)[1:-1]:
            t.set(x, GL + 7, z, 'smooth_quartz')
    # the cloister walls: round the north, south and west wings, low, broken, white with a gold course; open toward the
    # middle and at the wing's end (the bridge)
    for side in ('north', 'south', 'west'):
        lx, lz = LOBES[side]
        out = math.degrees(math.atan2(lz - C, lx - C)) % 360
        hn = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=24)
        S.ring_wall(t, lx, lz, 7.6, 8.8, GL + 1, lambda a: 0 if hn(a / 15.0) < 0.2 else int(1 + hn(a / 15.0) * 3),
                    lambda x, y, z, r=None: S.mat(GOLD_COURSE, x, y, z) if y == GL + 3 else S.mat(WHITE, x, y, z),
                    gaps=[(out, 16.0), ((out + 180) % 360, 70.0)], cap='diorite_wall')
    # choir statues flanking the south nave, halos of end rods
    for s in (-1, 1):
        sx, sz = C + 5 * s, C + 24
        S.statue(t, sx, sz, GL + 1, 'south', 'quartz_block', 'smooth_quartz', GOLD, 'priest' if (variant + (s > 0)) % 2 else 'knight')
        if t.get(sx, GL + 9, sz):
            t.set(sx, GL + 10, sz, 'end_rod', facing='up')
    # lanterns on chiseled quartz at the colonnade's foot
    for (a, x, z) in pillars[::3]:
        ix, iz = round(C + math.cos(math.radians(a)) * 18.6), round(C + math.sin(math.radians(a)) * 18.6)
        if t.empty(ix, GL + 1, iz) and not on_avenue(ix, iz, 3):
            t.set(ix, GL, iz, 'chiseled_quartz_block')
            t.lantern(ix, GL + 1, iz, soul=False)
    # craters with fallen fragments between the wings
    for (a, r, cr, size) in [((135, 24, 3.0, 2), (45, 23, 2.5, 1)), ((140, 23, 3.5, 2),), ((130, 24, 2.5, 1), (225, 24, 3.0, 2))][variant]:
        x, z = C + math.cos(math.radians(a)) * r, C + math.sin(math.radians(a)) * r
        L.crater(t, round(x), round(z), GL, cr, rnd, WHITE, SCORCH, depth=2, size=size,
                 keep=lambda xx, zz: SC.RING_R + 1 < dist(xx, zz) and inside(xx, zz) > 2.5 and not on_avenue(xx, zz, 3))
    SC.fight_ring(t, th, C, GL, rnd)
    for x in range(W):
        for z in range(W):
            if on_avenue(x, z) and inside(x, z) > 0:
                lat = min(abs(x - C) if abs(x - C) <= 2 else 9, abs(z - C) if abs(z - C) <= 2 else 9)
                SC.paved(t, x, z, GL, 'chiseled_quartz_block' if lat == 2 else PAVING)
    SC.old_sanctum(t, th, C, GL)
    SC.fill_island(t, GL, inside, depth, rnd, lambda x, z, e: S.mat(PAVING if e > 2.2 else (L.STARLIT if e > 1.0 else 'calcite'), x, GL, z),
                   accent=L.STARLIT, accent_share=0.04)
    SC.hanging_crystals(t, th.seed + variant)
    SC.check_vault_fits('seraph core_' + 'abc'[variant], inside, VAULT, hall, GL, depth)
    t.jigsaw(C, GL, 0, 'north_up', SC.GATE, SC.BRIDGE_IN, th.pool('chapel_bridge'), th.socket_block)
    t.jigsaw(C, GL, W - 1, 'south_up', SC.GATE, SC.BRIDGE_IN, th.pool('approach'), th.socket_block)
    t.jigsaw(0, GL, C, 'west_up', SC.GATE, SC.BRIDGE_IN, th.pool('fragment_bridge'), th.socket_block)
    t.jigsaw(HALL[0], GL, HALL[1], 'up_' + HALL_TOP, SC.HALL_SOCKET, SC.HALL_BASE, th.pool('vault_hall'), th.socket_block)
    return t


def isle_decor(t, floor, rnd, kind, variant):
    """Two broken quartz pillars at the island's back."""
    for (x, z, h) in ((2, t.d - 4, 3 + variant), (t.w - 3, t.d - 3, 2)):
        if t.get(x, floor, z) is not None:
            for y in range(floor + 1, floor + 1 + h):
                t.set(x, y, z, 'quartz_pillar')


def shrine(t, floor, rnd, variant):
    """A small chapel: quartz walls, a gold altar with a tablet before it, a broken dome (variant 0) or roofless (1)."""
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
                t.set(x, y, z, 'quartz_pillar' if x in (x0, x1) else (S.mat(GOLD_COURSE, x, y, z) if y == floor + 3 else S.mat(WHITE, x, y, z)))
        for z in range(z0, z1 + 1):
            for x in (x0, x1):
                t.set(x, y, z, 'quartz_pillar' if z in (z0, z1) else (S.mat(GOLD_COURSE, x, y, z) if y == floor + 3 else S.mat(WHITE, x, y, z)))
    for y in range(floor + 1, floor + 4):
        for x in (7, 8, 9):
            t.set(x, y, z0, 'air')
    if variant == 0:
        for x in range(x0 + 1, x1):  # the dome's first ring, broken
            for z in range(z0 + 1, z1):
                if (x in (x0 + 1, x1 - 1) or z in (z0 + 1, z1 - 1)) and rnd.random() < 0.7:
                    t.set(x, top, z, 'smooth_quartz_slab', type='bottom', waterlogged='false')
    t.set(8, floor + 1, z1 - 1, GOLD)
    t.set(8, floor + 2, z1 - 1, 'chiseled_quartz_block')
    L.crystal(t, 8, floor + 3, z1 - 1)
    t.tablet(8, floor + 1, z1 - 3, 'north', 'seraph_sanctum/hymn')
    t.lantern(5, floor + 1, 5, soul=False)
    t.lantern(11, floor + 1, 11, soul=False)
    S.crumble(t, x0, z0, x1, z1, floor + 2, rnd, chance=0.2, depth=2, y_max=top - 1)


def arrival(t, floor, rnd, variant):
    """Two quartz pillars with gold tops and halos (end rods), lanterns on the landing."""
    for x in (t.w // 2 - 3, t.w // 2 + 3):
        h = 6 if variant == 0 else (6 if x < t.w // 2 else 3)
        for y in range(floor + 1, floor + 1 + h):
            t.set(x, y, 4, 'quartz_pillar')
        t.set(x, floor + 1 + h, 4, GOLD)
        t.set(x, floor + 2 + h, 4, 'end_rod', facing='up')
    for (x, z) in ((t.w // 2 - 3, t.d - 5), (t.w // 2 + 3, t.d - 5)):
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
                    t.set(x, y, z, 'quartz_pillar' if corner else (S.mat(GOLD_COURSE, x, y, z) if y == 3 else S.mat(WHITE, x, y, z)))
                if corner:
                    t.set(x, h + 1, z, 'end_rod', facing='up')


def hall_decor(t, rnd, variant):
    if variant == 1:
        t.set(9, 1, 8, 'quartz_bricks')
        t.tablet(8, 1, 8, 'west', 'seraph_sanctum/hymn')
    for (x, z) in ((1, 1), (9, 1)):
        t.lantern(x, 1, z, soul=False)


def chamber(th):
    """The crystal choir: a round domed room (13 across, 11 high), tiers of quartz seats round its wall, six crystals on
    starlit pedestals round a pillar of light (white glass over chiseled quartz, glowstone and gold at the dome); the boss's
    tablet, two chests, two wardens."""
    t = L.room(13, 11, 13, [], th.vault_floor, th.vault_wall, th.vault_ceiling)
    cx = cz = 6
    for x in range(13):
        for z in range(13):
            d = math.hypot(x - cx, z - cz)
            for y in range(1, 10):
                r = 5.6 if y <= 6 else math.sqrt(max(0.0, 5.6 ** 2 - 2.2 * (y - 6) ** 2))
                door = z <= 1 and 5 <= x <= 7 and y <= 3
                if d > r and not door:
                    t.set(x, y, z, S.mat(th.vault_wall, x, y, z))
            if 4.6 < d <= 5.6 and not (z <= 2 and 4 <= x <= 8):  # the seats: quartz stairs facing the middle
                fx, fz = cx - x, cz - z
                facing = ('east' if fx > 0 else 'west') if abs(fx) >= abs(fz) else ('south' if fz > 0 else 'north')
                t.stairs(x, 1, z, 'quartz_stairs', facing)
    for k in range(6):  # (off the room's north-south axis: the tour's camera looks along it)
        a = math.radians(k * 60)
        x, z = round(cx + 3.2 * math.cos(a)), round(cz + 3.2 * math.sin(a))
        t.set(x, 1, z, L.STARLIT)
        L.crystal(t, x, 2, z)
    t.set(cx, 1, cz, 'chiseled_quartz_block')
    for y in range(2, 9):
        t.set(cx, y, cz, 'white_stained_glass' if y < 8 else 'glowstone')
    t.set(cx, 9, cz, 'gold_block')
    t.tablet(cx, 1, 10, 'north', th.lore('boss'))
    t.chest(cx - 2, 1, 10, 'north', th.loot)
    t.chest(cx + 2, 1, 10, 'north', th.loot)
    t.guardian(cx + 2, 1, 8, th.guardian)
    t.guardian(cx - 2, 1, 8, th.guardian)
    return t


def layout(th, save, pool):
    for v in range(3):
        save(core(th, v), 'core_%s' % 'abc'[v])
    save(SC.bridge(th, th.seed + 11, 15, exit_pool=th.pool('arrival')), 'approach_bridge_a')
    save(SC.bridge(th, th.seed + 12, 16, gap=(8, 8), exit_pool=th.pool('arrival')), 'approach_bridge_b')
    save(SC.bridge(th, th.seed + 13, 12, exit_pool=th.pool('chapels')), 'chapel_bridge_a')
    save(SC.bridge(th, th.seed + 14, 11, sway=1, exit_pool=th.pool('chapels')), 'chapel_bridge_b')
    save(SC.bridge(th, th.seed + 15, 11, gap=(5, 5), exit_pool=th.pool('fragments')), 'fragment_bridge_a')
    save(SC.bridge(th, th.seed + 16, 12, sway=1, exit_pool=th.pool('fragments')), 'fragment_bridge_b')
    save(SC.bridge(th, th.seed + 17, 7, exit_pool=th.pool('islets')), 'islet_bridge_a')
    save(SC.bridge(th, th.seed + 18, 8, gap=(4, 4), exit_pool=th.pool('islets')), 'islet_bridge_b')
    save(SC.isle_shrine(th, 0, th.pool('islet_bridge')), 'isle_shrine_a')
    save(SC.isle_shrine(th, 1), 'isle_shrine_b')
    for v in range(2):
        save(SC.isle_fragment(th, v), 'isle_fragment_%s' % 'ab'[v])
        save(SC.islet(th, v), 'islet_%s' % 'ab'[v])
    pool('core', [('core_' + v, 1, None) for v in 'abc'])
    pool('approach', [('approach_bridge_a', 1, 'ruin'), ('approach_bridge_b', 1, 'ruin')])
    pool('chapel_bridge', [('chapel_bridge_a', 1, 'ruin'), ('chapel_bridge_b', 1, 'ruin')])
    pool('fragment_bridge', [('fragment_bridge_a', 1, 'ruin'), ('fragment_bridge_b', 1, 'ruin')])
    pool('islet_bridge', [('islet_bridge_a', 1, 'ruin'), ('islet_bridge_b', 1, 'ruin')])
    pool('chapels', [('isle_shrine_a', 1, 'island'), ('isle_shrine_b', 1, 'island')])
    pool('fragments', [('isle_fragment_a', 1, 'island'), ('isle_fragment_b', 1, 'island')])
    pool('islets', [('islet_a', 1, 'island'), ('islet_b', 1, 'island')])


THEME = SC.Theme(
    sid='seraph_sanctum', key='seraph', seed=71000, fixed_y=232, GL=GL, size=7, reach=88,
    altar='seraph_altar', old_theme={'ring': 'white_stained_glass', 'pillar': 'quartz_pillar', 'dais': 'smooth_quartz'}, old_salt=715263101,
    ring_floor=RING_FLOOR, paving=PAVING, slab='smooth_quartz_slab', rubble=WHITE, scorch=SCORCH,
    edge_floor=S.mix(('calcite', 5), (L.STARLIT, 3)), isle_floor=S.mix(('smooth_quartz', 5), ('quartz_bricks', 4), ('calcite', 1)),
    socket_block='minecraft:quartz_bricks',
    bridge_spine='smooth_quartz', bridge_deck=S.mix(('quartz_bricks', 6), ('smooth_quartz', 4)),
    post='quartz_pillar', post_top='end_rod', post_top_props={'facing': 'up'}, rail='diorite_wall',
    stair_stone=S.mix(('smooth_quartz', 5), ('quartz_bricks', 4), ('calcite', 1)), stair_light='glowstone',
    stair_head='minecraft:smooth_quartz', stair_soul=False,
    vault_floor=S.mix(('smooth_quartz', 5), ('quartz_bricks', 4), ('polished_diorite', 1)),
    vault_wall=S.mix(('quartz_bricks', 7), ('calcite', 2), ('smooth_quartz', 1)), vault_ceiling='smooth_quartz', vault_column='quartz_pillar',
    vault_ceiling_block='chiseled_quartz_block', vault_floor_block='smooth_quartz', vault_pillar='quartz_pillar', vault_stairs_mat='quartz_stairs',
    vault_exit='south',
    weathering=[('quartz_bricks', 'calcite', 0.06)], vault_weathering=[('quartz_bricks', 'calcite', 0.06)],
    loot=NS + ':chests/ruins/seraph_vault', guardian=NS + ':crystal_warden', chamber_name='choir',
    isle_decor=isle_decor, shrine=shrine, arrival=arrival, hall_walls=hall_walls, hall_decor=hall_decor, chamber=chamber, layout=layout)

if __name__ == '__main__':
    SC.build(THEME)
