"""The Herald sanctum as a ruin complex (Ruins 2.0, R-2c): a gilded sun temple on a sky island over the Fallen Stars, the Sun
Herald's arena in its middle (tools/ruins/sanctum.py has what the sanctums share; this file its layout and look).

Layout (the core 65 x 65 centred on the altar, fixed_y 228):
  * the island: a sun, a disc of radius 23 with twelve rays out to 30 and a temple terrace on its north side, its underside
    an inverted stepped pyramid (terraces 3 high) with a keel under the vault, at least 8 blocks over the plain;
  * the arena: the old sanctum's floor, its six gold pillars with their crystals (cover from the supernova), the dais and
    the altar; its sun fire kindles round it on the open ring; cracks of gilded blackstone run out from the dais;
  * sun pylons (sandstone obelisks with gold caps and a shroomlight sun) on the rays' tips, some broken; on the terrace the
    temple: the vault hall before a great broken sun gate;
  * the vault runs south from the hall under the arena: antechamber, then the treasury or the sun chamber (a long vaulted
    hall, a sun on its end wall, rays in its floor);
  * the sun road: south from the arena a causeway, then two small pylon islands in a row over bridges, then the arrival
    landing with its stair down to the plain; east a causeway and a bridge to a sun shrine's island.
Run: python tools/ruins/herald.py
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

W, C, GL = 65, 32, 24
H = GL + 15
DISC_R, RAY_TIP, RAY_HALF = 23.0, 30.0, 9.0
RAYS = [15 + 30 * k for k in range(12)]
TERRACE = (C - 12.5, C + 12.5, -0.5)  # x from, x to, z from (the north side); it runs south into the disc
HALL = (C + 2, C - 23)  # the hall's base socket on the terrace, its north to the core's west: the vault runs south
HALL_TOP = 'west'
SOCKETS = {'east': (W - 1, C), 'south': (C, W - 1)}

SAND = S.mix(('smooth_sandstone', 6), ('cut_sandstone', 3), ('sandstone', 1))
GOLD_CAP = S.mix(('raw_gold_block', 3), ('gold_block', 1))
RAY_TRIM = 'waxed_cut_copper'
CRACK = S.mix(('polished_blackstone', 3), ('gilded_blackstone', 2), ('blackstone', 1))
# Floors: sandstone, weathered at about 7 % into rough sandstone (no dark holes)
PAVING = S.mix(('smooth_sandstone', 55), ('cut_sandstone', 38), ('sandstone', 7))
RING_FLOOR = S.mix(('cut_sandstone', 55), ('smooth_sandstone', 38), ('sandstone', 7))
SCORCH = S.mix(('sandstone', 3), ('smooth_red_sandstone', 2), ('gilded_blackstone', 1))


def dist(x, z):
    return math.hypot(x - C, z - C)


def ray_reach(x, z):
    """The sun's radius at a column's angle: the disc, or a ray's point out to RAY_TIP."""
    a = math.degrees(math.atan2(z - C, x - C)) % 360
    off = min(abs((a - r + 180) % 360 - 180) for r in RAYS)
    return DISC_R + (RAY_TIP - DISC_R) * max(0.0, 1 - off / RAY_HALF)


def terrace(x, z):
    return min(x - TERRACE[0], TERRACE[1] - x, z - TERRACE[2]) if z <= C else -99.0


def inside(x, z):
    """How far a column lies inside the sun's outline (the terrace and the causeways to the sockets included)."""
    e = max(ray_reach(x, z) - dist(x, z), terrace(x, z))
    if x > C:
        e = max(e, 2.5 - abs(z - C))  # the east causeway
    if z > C:
        e = max(e, 2.5 - abs(x - C))  # the south causeway
    return e + 0.7 * (L.noise2(x, z, 4.0, 7301) - 0.5)


VAULT = SC.vault_cells(HALL, HALL_TOP, 'south', [SC.TREASURY, (9, 19)])
KEEL = SC.keel_map(W, W, VAULT)


def depth(x, z, e):
    """An inverted stepped pyramid: terraces 3 high under the sun, the keel under the vault, rounded off at the edge."""
    d = dist(x, z)
    body = 23.0 * math.sqrt(max(0.0, 1 - (d / 32.0) ** 2))
    stepped = 3 * math.ceil(max(body, KEEL[(x, z)]) / 3.0)
    return min(GL, SC.profile(e, stepped, steep=3.0))


def on_avenue(x, z, half=2):
    """In a paved avenue from the fight floor: south and east along the causeways, north to the temple."""
    if dist(x, z) <= SC.FIGHT:
        return False
    return (abs(x - C) <= half and (z > C or z > C - 19)) or (abs(z - C) <= half and x > C)


def core(th, variant):
    rnd = random.Random(th.seed + 1000 + variant)
    t = Tpl(W, H, W)
    hall = SC.hall_cells(HALL, HALL_TOP)
    near_hall = SC.grow(hall, 2)
    # sun pylons on the rays' tips (not on the terrace)
    for k, a in enumerate(RAYS):
        x, z = round(C + math.cos(math.radians(a)) * 26.5), round(C + math.sin(math.radians(a)) * 26.5)
        if terrace(x, z) > -2 or (x, z) in near_hall or (variant == 2 and k % 4 == 1):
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
                    t.set(x + i, GL + 1 + h, z + j, S.mat(GOLD_CAP, x + i, GL + 1 + h, z + j))
            t.set(x, GL + 2 + h, z, 'shroomlight')
        else:
            S.rubble(t, x + 2, z + 1, GL + 1, 1, SAND, rnd, density=0.5, slabs='smooth_sandstone_slab',
                     keep=lambda xx, zz: dist(xx, zz) > SC.RING_R + 0.5 and not on_avenue(xx, zz, 3) and inside(xx, zz) > 1.5)
    # the sun gate on the terrace's north end, behind the hall: a half disc of sandstone with a gold rim, broken through
    gz = 2
    for s in range(-9, 10):
        for y in range(0, 10):
            r = math.hypot(s, y)
            if r > 9.6 or (abs(s) <= 2 and y <= 4) or (variant == 1 and s > 4 and y > 3) or (variant == 2 and s < -5 and y > 2):
                continue
            x = C + s
            t.set(x, GL + 1 + y, gz, S.mat(GOLD_CAP, x, y, gz) if r > 8.4 else ('shroomlight' if r < 1.5 else S.mat(SAND, x, y, gz)))
    # rays of copper in the floor from the fight ring out along the rays
    for a in RAYS:
        for k in range(19, 26):
            x, z = round(C + math.cos(math.radians(a)) * k), round(C + math.sin(math.radians(a)) * k)
            if t.empty(x, GL + 1, z) and terrace(x, z) < -1 and (x, z) not in near_hall:
                t.set(x, GL, z, RAY_TRIM)
    # craters with fallen fragments between the rays
    for (a, r, cr, size) in [((135, 21, 3.0, 2), (45, 20, 2.5, 1)), ((45, 21, 3.5, 2),), ((140, 20, 2.5, 1), (60, 21, 3.0, 2))][variant]:
        x, z = C + math.cos(math.radians(a)) * r, C + math.sin(math.radians(a)) * r
        L.crater(t, round(x), round(z), GL, cr, rnd, SAND, SCORCH, depth=2, size=size,
                 keep=lambda xx, zz: SC.RING_R + 1 < dist(xx, zz) and inside(xx, zz) > 2.5 and not on_avenue(xx, zz, 3))
    SC.fight_ring(t, th, C, GL, rnd)
    # the cracked dais: cracks of gilded blackstone running out from the dais across the fight ring
    for k in range(6):
        a = rnd.uniform(0, 360)
        for step in range(6):
            r = 12.5 + step * 0.9
            a += rnd.uniform(-7, 7)
            x, z = round(C + math.cos(math.radians(a)) * r), round(C + math.sin(math.radians(a)) * r)
            if r > SC.RING_R or not t.is_air(x, GL + 1, z):
                break
            if SC.FIGHT < dist(x, z):
                t.set(x, GL, z, S.mat(CRACK, x, GL, z))
    for x in range(W):
        for z in range(W):
            if on_avenue(x, z) and inside(x, z) > 0:
                lat = min(abs(x - C) if abs(x - C) <= 2 else 9, abs(z - C) if abs(z - C) <= 2 else 9)
                SC.paved(t, x, z, GL, RAY_TRIM if lat == 2 else PAVING)
    SC.old_sanctum(t, th, C, GL)
    SC.fill_island(t, GL, inside, depth, rnd, lambda x, z, e: S.mat(PAVING if e > 2.0 else ('sandstone' if e > 1.0 else L.STARLIT), x, GL, z),
                   accent=L.STARLIT, accent_share=0.04)
    S.prune(t, C - 10, gz, C + 10, gz)  # the gate's broken parts: nothing left hanging
    SC.hanging_crystals(t, th.seed + variant)
    SC.check_vault_fits('herald core_' + 'abc'[variant], inside, VAULT, hall, GL, depth)
    t.jigsaw(W - 1, GL, C, 'east_up', SC.GATE, SC.BRIDGE_IN, th.pool('shrine_bridge'), th.socket_block)
    t.jigsaw(C, GL, W - 1, 'south_up', SC.GATE, SC.BRIDGE_IN, th.pool('sun_road'), th.socket_block)
    t.jigsaw(HALL[0], GL, HALL[1], 'up_' + HALL_TOP, SC.HALL_SOCKET, SC.HALL_BASE, th.pool('vault_hall'), th.socket_block)
    return t


def isle_pylon(th, variant, next_pool):
    """A small island of the sun road: two sandstone pylons with gold caps flanking the way, a socket on to the next bridge."""
    rnd = random.Random(th.seed + 8000 + variant)
    r, floor = 5, 6
    t, edge = SC.isle_base(th, r, floor, rnd, exits=('south',))
    SC.clear_over(t, floor, 3)
    for z in range(t.d):
        for x in (r - 1, r, r + 1):
            if t.get(x, floor, z) is not None:
                t.set(x, floor, z, RAY_TRIM if x != r else S.mat(PAVING, x, floor, z))
    for x in (r - 3, r + 3):
        z = r
        if t.get(x, floor, z) is None:
            continue
        h = 6 if (variant + (x > r)) % 3 else 3
        for y in range(floor + 1, floor + 1 + h):
            t.set(x, y, z, 'chiseled_sandstone' if y == floor + 1 else S.mat(SAND, x, y, z))
        t.set(x, floor + 1 + h, z, S.mat(GOLD_CAP, x, floor + 1 + h, z))
        if h == 6:
            t.set(x, floor + 2 + h, z, 'shroomlight')
    SC.isle_exit(t, floor, th, 'south', next_pool)
    SC.isle_entry(t, floor, th)
    return t


def isle_decor(t, floor, rnd, kind, variant):
    for (x, z, h) in ((2, t.d - 4, 3), (t.w - 3, t.d - 3, 2 + variant)):
        if t.get(x, floor, z) is not None:
            for y in range(floor + 1, floor + 1 + h):
                t.set(x, y, z, S.mat(SAND, x, y, z))
            t.set(x, floor + 1 + h, z, 'raw_gold_block')


def shrine(t, floor, rnd, variant):
    """A small sun shrine: a gold sun disc on a sandstone plinth, four broken columns round it, a tablet before it."""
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
            t.set(x, floor + 6, z, 'raw_gold_block')
    t.set(cx, floor + 1, cz + 2, 'chiseled_sandstone')
    for (dx, dy) in ((0, 2), (-1, 3), (0, 3), (1, 3), (0, 4)):
        t.set(cx + dx, floor + dy, cz + 2, 'gold_block')
    t.set(cx, floor + 3, cz + 1, 'shroomlight')
    t.tablet(cx, floor + 1, cz - 1, 'north', 'herald_sanctum/dawn')


def arrival(t, floor, rnd, variant):
    for x in (t.w // 2 - 3, t.w // 2 + 3):
        h = 6 if variant == 0 or x < t.w // 2 else 3
        for y in range(floor + 1, floor + 1 + h):
            t.set(x, y, 4, S.mat(SAND, x, y, 4))
        t.set(x, floor + 1 + h, 4, 'raw_gold_block')
        t.set(x, floor + 2 + h, 4, 'shroomlight')
    for (x, z) in ((t.w // 2 - 3, t.d - 5), (t.w // 2 + 3, t.d - 5)):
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
                    t.set(x, y, z, 'chiseled_sandstone' if corner and y % 3 == 0 else (RAY_TRIM if y == 3 else S.mat(SAND, x, y, z)))
                if corner:
                    t.set(x, h + 1, z, 'raw_gold_block')


def hall_decor(t, rnd, variant):
    if variant == 1:
        t.set(9, 1, 8, 'cut_sandstone')
        t.tablet(8, 1, 8, 'west', 'herald_sanctum/dawn')
    t.lantern(1, 1, 1, soul=False)
    t.lantern(9, 1, 1, soul=False)


def chamber(th):
    """The sun chamber: a long vaulted hall (9 wide, 19 long), sandstone columns along its sides, a sun of gold and
    shroomlight on its far wall, rays of copper in its floor; the boss's tablet, two chests, two acolytes."""
    w, h, d = 9, 9, 19
    t = L.room(w, h, d, [], th.vault_floor, th.vault_wall, th.vault_ceiling)
    for z in range(1, d - 1):  # the vault: the ceiling steps down toward the walls
        for x in (1, w - 2):
            t.set(x, h - 2, z, S.mat(th.vault_wall, x, h - 2, z))
        for x in (2, w - 3):
            t.stairs(x, h - 2, z, 'smooth_sandstone_stairs', 'east' if x < w // 2 else 'west', half='top')
    for z in range(3, d - 2, 4):  # columns along the sides
        for x in (1, w - 2):
            for y in range(1, h - 3):
                t.set(x, y, z, 'chiseled_sandstone' if y in (1, h - 4) else 'cut_sandstone')
    cz = d - 2  # the sun on the far wall (z = d - 1): a disc of gold round a shroomlight core
    for s in range(-3, 4):
        for y in range(1, 8):
            r = math.hypot(s, y - 4)
            if r <= 3.2:
                t.set(w // 2 + s, y, d - 1, 'shroomlight' if r < 1.2 else ('gold_block' if r > 2.2 else 'raw_gold_block'))
    for k in range(1, d - 3):  # rays in the floor from the sun
        for s in (-2, 0, 2):
            x = w // 2 + round(s * k / (d - 3))
            if 0 < x < w - 1:
                t.set(x, 0, cz - k, RAY_TRIM)
    t.set(w // 2, 1, cz - 1, 'chiseled_sandstone')
    t.tablet(w // 2, 1, cz - 2, 'north', th.lore('boss'))
    t.chest(1, 1, cz - 1, 'east', th.loot)
    t.chest(w - 2, 1, cz - 1, 'west', th.loot)
    t.guardian(w // 2 + 2, 1, 8, th.guardian)
    t.guardian(w // 2 - 2, 1, 6, th.guardian)
    for (x, z) in ((2, 1), (w - 3, 1)):
        t.lantern(x, 1, z, soul=False)
    return t


def layout(th, save, pool):
    for v in range(3):
        save(core(th, v), 'core_%s' % 'abc'[v])
    save(SC.bridge(th, th.seed + 11, 8, exit_pool=th.pool('pylons')), 'road_bridge_a')
    save(SC.bridge(th, th.seed + 12, 9, gap=(4, 4), exit_pool=th.pool('pylons')), 'road_bridge_b')
    save(SC.bridge(th, th.seed + 13, 7, exit_pool=th.pool('pylons_2')), 'road2_bridge_a')
    save(SC.bridge(th, th.seed + 14, 8, sway=1, exit_pool=th.pool('pylons_2')), 'road2_bridge_b')
    save(SC.bridge(th, th.seed + 15, 9, exit_pool=th.pool('arrival')), 'approach_bridge_a')
    save(SC.bridge(th, th.seed + 16, 10, gap=(5, 5), exit_pool=th.pool('arrival')), 'approach_bridge_b')
    save(SC.bridge(th, th.seed + 17, 12, exit_pool=th.pool('shrines')), 'shrine_bridge_a')
    save(SC.bridge(th, th.seed + 18, 13, gap=(6, 7), exit_pool=th.pool('shrines')), 'shrine_bridge_b')
    save(isle_pylon(th, 0, th.pool('road_2')), 'isle_pylon_a')
    save(isle_pylon(th, 1, th.pool('road_2')), 'isle_pylon_b')
    save(isle_pylon(th, 2, th.pool('approach')), 'isle_pylon_c')
    save(isle_pylon(th, 3, th.pool('approach')), 'isle_pylon_d')
    for v in range(2):
        save(SC.isle_shrine(th, v), 'isle_shrine_%s' % 'ab'[v])
    pool('core', [('core_' + v, 1, None) for v in 'abc'])
    pool('sun_road', [('road_bridge_a', 1, 'ruin'), ('road_bridge_b', 1, 'ruin')])
    pool('road_2', [('road2_bridge_a', 1, 'ruin'), ('road2_bridge_b', 1, 'ruin')])
    pool('approach', [('approach_bridge_a', 1, 'ruin'), ('approach_bridge_b', 1, 'ruin')])
    pool('shrine_bridge', [('shrine_bridge_a', 1, 'ruin'), ('shrine_bridge_b', 1, 'ruin')])
    pool('pylons', [('isle_pylon_a', 1, 'island'), ('isle_pylon_b', 1, 'island')])
    pool('pylons_2', [('isle_pylon_c', 1, 'island'), ('isle_pylon_d', 1, 'island')])
    pool('shrines', [('isle_shrine_a', 1, 'island'), ('isle_shrine_b', 1, 'island')])


THEME = SC.Theme(
    sid='herald_sanctum', key='herald', seed=73000, fixed_y=228, GL=GL, size=9, reach=112,
    altar='herald_altar', old_theme={'ring': 'orange_stained_glass', 'pillar': 'gold_block', 'dais': 'raw_gold_block'}, old_salt=715263103,
    ring_floor=RING_FLOOR, paving=PAVING, slab='smooth_sandstone_slab', rubble=SAND, scorch=SCORCH,
    edge_floor=S.mix(('sandstone', 5), (L.STARLIT, 2)), isle_floor=S.mix(('smooth_sandstone', 6), ('cut_sandstone', 3), ('sandstone', 1)),
    socket_block='minecraft:cut_sandstone',
    bridge_spine='smooth_sandstone', bridge_deck=S.mix(('cut_sandstone', 6), ('smooth_sandstone', 4)),
    post='chiseled_sandstone', post_top='lantern', post_top_props={'hanging': 'false', 'waterlogged': 'false'}, rail='sandstone_wall',
    stair_stone=S.mix(('smooth_sandstone', 5), ('cut_sandstone', 4), ('chiseled_sandstone', 1)), stair_light='shroomlight',
    stair_head='minecraft:cut_sandstone', stair_soul=False,
    vault_floor=S.mix(('smooth_sandstone', 5), ('cut_sandstone', 4), ('sandstone', 1)),
    vault_wall=S.mix(('cut_sandstone', 6), ('smooth_sandstone', 3), ('sandstone', 1)), vault_ceiling='smooth_sandstone',
    vault_column='cut_sandstone', vault_ceiling_block='chiseled_sandstone', vault_floor_block='smooth_sandstone', vault_pillar='cut_sandstone',
    vault_stairs_mat='sandstone_stairs', vault_exit='south',
    weathering=[('cut_sandstone', 'sandstone', 0.06)], vault_weathering=[('cut_sandstone', 'sandstone', 0.06)],
    loot=NS + ':chests/ruins/herald_vault', guardian=NS + ':ember_acolyte', chamber_name='sun_chamber',
    isle_decor=isle_decor, shrine=shrine, arrival=arrival, hall_walls=hall_walls, hall_decor=hall_decor, chamber=chamber, layout=layout)

if __name__ == '__main__':
    SC.build(THEME)
