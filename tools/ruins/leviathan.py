"""The Leviathan sanctum as a ruin complex (Ruins 2.0, R-2c): a nebula-stained observatory torn open, round the Nebula
Leviathan's arena island over the Fallen Stars (tools/ruins/sanctum.py has what the sanctums share; this file its layout and
look).

Layout (fixed_y 236):
  * the core (31 x 31): the arena alone on its own round island of the old size (radius 14: the old sanctum's floor, its
    six purpur pillars with their crystals, the dais and the altar), 3 to 13 blocks thick toward its edge, so that the
    leviathan's rim break (stage 3: every column within 2 of the void, 3 to 16 thick) runs all the way round it, as the boss
    was designed (docs/bosses2/LANE-NOTES-stars.md); jagged spikes hang under its middle;
  * four bridges leave it north, east, south and west, each starting a block or two off its edge (a jump: no bridge hangs
    on a rim column the break takes), with no post within the rim scan (26 from the altar: a post on the deck would make a
    column 3 thick, a rim column the break would take);
  * round it, beyond the rim scan (more than 26 from the altar), the torn observatory on its own islands: north the
    observatory (an arc of its ring wall with nebula glass, copper dome ribs reaching in, the vault hall; the vault: the
    antechamber, then the treasury or the orrery, a tall round room round a starlit orb), east a torn piece of the dome (its
    ribs ripped and fallen, a nebula-stained crater), west the great telescope on its mount, south the arrival landing with
    its stair down to the plain.
Materials: purpur (floors, walls, pillars), oxidized copper (the dome's ribs, the telescope), and accents of amethyst, purple
glass and crying obsidian.
Run: python tools/ruins/leviathan.py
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

W, C, GL = 31, 15, 18
H = GL + 12
ISLAND_R = 14.1

PURPUR = S.mix(('purpur_block', 9), ('purpur_pillar', 1))
NEBULA = S.mix(('purple_stained_glass', 3), ('magenta_stained_glass', 2), ('amethyst_block', 2))
RIB = S.mix(('waxed_oxidized_cut_copper', 6), ('waxed_weathered_cut_copper', 2))
# Floors: purpur, about 5 % purpur pillar and 3 % amethyst (no dark holes)
PAVING = S.mix(('purpur_block', 92), ('purpur_pillar', 5), ('amethyst_block', 3))
SCORCH = S.mix(('crying_obsidian', 1), ('amethyst_block', 2), ('purpur_block', 2))


def dist(x, z):
    return math.hypot(x - C, z - C)


def inside(x, z):
    """How far a column lies inside the arena island's round outline (radius 13.6 to 14.6: never under the fight floor)."""
    return ISLAND_R + 0.5 * (L.noise2(x, z, 4.0, 7201) - 0.5) * 2 - dist(x, z)


def depth(x, z, e):
    """18 deep under the middle, jagged spikes under it; toward the edge 3 to 13 (every column of the rim 3 to 16 thick)."""
    d = dist(x, z)
    deep = 18.0 * math.sqrt(max(0.0, 1 - (d / 17.0) ** 2))
    if d < 9 and L.hash01(x, 0, z, 7203) < 0.35:
        deep += 4 * L.hash01(x, 1, z, 7205)
    return max(3.0, min(GL, SC.profile(e, deep)))


def core(th, variant):
    rnd = random.Random(th.seed + 1000 + variant)
    t = Tpl(W, H, W)
    SC.fight_ring(t, th, C, GL, rnd, decor=0)
    # nebula stains in the ring's floor and amethyst at the island's edge (1 high at most: the fight ring)
    for k in range(10 + variant * 3):
        a = rnd.uniform(0, 360)
        r = rnd.uniform(SC.FIGHT + 0.2, 14.2)
        x, z = round(C + math.cos(math.radians(a)) * r), round(C + math.sin(math.radians(a)) * r)
        t.set(x, GL, z, rnd.choice(('amethyst_block', 'crying_obsidian', 'amethyst_block')))
        if rnd.random() < 0.5:
            t.set(x, GL + 1, z, rnd.choice(('amethyst_cluster', 'large_amethyst_bud')), facing='up', waterlogged='false')
    SC.old_sanctum(t, th, C, GL)
    SC.fill_island(t, GL, inside, depth, rnd, lambda x, z, e: S.mat(th.ring_floor if e > 0.8 else L.STARLIT, x, GL, z),
                   accent=L.STARLIT, accent_share=0.05)
    SC.hanging_crystals(t, th.seed + variant, every=17)
    for x in range(W):  # the cells round the sockets stay void: the bridges start a block off the island's edge
        for z in range(W):
            assert not (t.get(x, GL, z) is not None and dist(x, z) > 14.95), (x, z)
    t.jigsaw(C, GL, 0, 'north_up', SC.GATE, SC.BRIDGE_IN, th.pool('observatory_bridge'), 'minecraft:air')
    t.jigsaw(W - 1, GL, C, 'east_up', SC.GATE, SC.BRIDGE_IN, th.pool('rib_bridge'), 'minecraft:air')
    t.jigsaw(C, GL, W - 1, 'south_up', SC.GATE, SC.BRIDGE_IN, th.pool('approach'), 'minecraft:air')
    t.jigsaw(0, GL, C, 'west_up', SC.GATE, SC.BRIDGE_IN, th.pool('telescope_bridge'), 'minecraft:air')
    for (x, z) in ((C, 0), (W - 1, C), (C, W - 1), (0, C)):
        t.allow_floating(x, GL, z)  # in the void beside the island: they leave air
    return t


# ====================================================================== the observatory (the vault's island)
OW, OC, FL = 47, 23, 24  # its template 47 wide, its middle, its floor layer (the vault hangs under it)
OBS_R = 21.0
HOME = (OC, -29)  # where the arena's middle lies in its frame (north, beyond the bridge): its ring wall curves round it


def obs_inside(x, z):
    e = OBS_R + 0.6 * (L.noise2(x, z, 5.0, 7211) - 0.5) * 2 - math.hypot(x - OC, z - OC)
    if abs(x - OC) <= 2 and z <= OC:
        e = max(e, 2.5 - abs(x - OC))  # the way in from the bridge reaches the north side
    return e


OBS_E = {(x, z): obs_inside(x, z) for x in range(OW) for z in range(OW)}


def obs_e(x, z):
    return OBS_E.get((x, z), -99.0)


OBS_HALL, OBS_TOP, OBS_VAULT = SC.fit_hall(
    obs_e, None, [(x, z) for x in range(4, 43) for z in range(4, 43)], ('north', 'east', 'south', 'west'), 'east',
    [SC.TREASURY, (13, 13)], avoid=lambda x, z: abs(x - OC) <= 2 and z < 8,
    prefer=lambda s, top: math.hypot(SC.rot(top, 0, -2)[0] + s[0] - OC, SC.rot(top, 0, -2)[1] + s[1] - 12))
OBS_KEEL = SC.keel_map(OW, OW, OBS_VAULT)


def obs_depth(x, z, e):
    d = math.hypot(x - OC, z - OC)
    deep = 20.0 * math.sqrt(max(0.0, 1 - (d / 25.0) ** 2))
    if L.hash01(x, 0, z, 7213) < 0.3:
        deep += 3 * L.hash01(x, 1, z, 7215)
    return min(FL, SC.profile(e, max(deep, OBS_KEEL[(x, z)])))


def observatory(th, variant):
    """The observatory's island: an arc of its ring wall round the arena (purpur, nebula glass in its windows), copper ribs
    of the dome reaching in from it and broken off, the vault hall, nebula stains."""
    rnd = random.Random(th.seed + 9000 + variant)
    t = Tpl(OW, FL + 16, OW)
    t.over_void = True
    hall = SC.grow(SC.hall_cells(OBS_HALL, OBS_TOP), 1)
    way = lambda x, z: abs(x - OC) <= 2 and z < 14  # noqa: E731
    hn = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=36)
    r_wall = math.hypot(OC - HOME[0], 14 - HOME[1])
    for x in range(OW):
        for z in range(OW):
            r = math.hypot(x - HOME[0], z - HOME[1])
            if not (r_wall - 0.8 <= r < r_wall + 0.8) or obs_e(x, z) < 1.5 or (x, z) in hall or way(x, z):
                continue
            a = math.degrees(math.atan2(z - HOME[1], x - HOME[0]))
            h = 0 if hn(a) < 0.15 else int(2 + hn(a) * 6)
            for y in range(FL + 1, FL + 1 + h):
                t.set(x, y, z, S.mat(NEBULA, x, y, z) if (y == FL + 4 and (x + z) % 3 == 0) else S.mat(PURPUR, x, y, z))
            if h >= 2 and (x + z) % 2 == 0:
                t.set(x, FL + 1 + h, z, 'purpur_slab')
    # copper ribs: from the wall they curve up and in toward the arena, broken off
    for k, ax in enumerate((OC - 14, OC - 7, OC + 7, OC + 14)):
        if variant == 1 and k == 2:
            continue
        az = round(HOME[1] + math.sqrt(max(0.0, r_wall ** 2 - (ax - HOME[0]) ** 2)))
        if obs_e(ax, az) < 2 or (ax, az) in hall:
            continue
        reach = rnd.uniform(3.0, 6.0)
        last = None
        for i in range(40):
            u = i / 39.0
            x = ax + round((HOME[0] - ax) / r_wall * u * reach)
            z = az - round(u * reach)
            y = FL + 1 + round(u * 11)
            if last is not None and (x, z) != last[:2] and y != last[2]:
                t.set(x, last[2], z, S.mat(RIB, x, last[2], z))
            t.set(x, y, z, S.mat(RIB, x, y, z))
            last = (x, z, y)
        t.set(last[0], last[2] + 1, last[1], 'end_rod', facing='up')
    # nebula stains: amethyst and crying obsidian in the floor, a few clusters
    for i in range(16):
        x, z = rnd.randrange(OW), rnd.randrange(OW)
        if obs_e(x, z) < 3 or (x, z) in hall or way(x, z) or not t.empty(x, FL + 1, z):
            continue
        t.set(x, FL, z, rnd.choice(('amethyst_block', 'amethyst_block', 'crying_obsidian')))
        if rnd.random() < 0.6:
            t.set(x, FL + 1, z, rnd.choice(('amethyst_cluster', 'large_amethyst_bud')), facing='up', waterlogged='false')
    L.crater(t, OC + (9 if variant else -9), OC + 8, FL, 2.5, rnd, PURPUR, SCORCH, depth=2, size=1,
             keep=lambda xx, zz: obs_e(xx, zz) > 3 and (xx, zz) not in hall and not way(xx, zz))
    for z in range(0, 14):  # the way in
        for x in range(OC - 1, OC + 2):
            if obs_e(x, z) > 0:
                SC.paved(t, x, z, FL, 'purpur_pillar' if x != OC else PAVING, 4)
    SC.fill_island(t, FL, obs_e, obs_depth, rnd, lambda x, z, e: S.mat(PAVING if e > 2.0 else L.STARLIT, x, FL, z),
                   accent=L.STARLIT, accent_share=0.05)
    S.prune(t, 0, 0, OW - 1, OW - 1)
    SC.hanging_crystals(t, th.seed + 9 + variant, every=19)
    SC.check_vault_fits('leviathan observatory_' + 'ab'[variant], obs_e, OBS_VAULT, SC.hall_cells(OBS_HALL, OBS_TOP), FL, obs_depth)
    t.jigsaw(OBS_HALL[0], FL, OBS_HALL[1], 'up_' + OBS_TOP, SC.HALL_SOCKET, SC.HALL_BASE, th.pool('vault_hall'), th.socket_block)
    SC.isle_entry(t, FL, th)
    return t


# ====================================================================== the other islands of the torn observatory
def isle_ribs(th, variant):
    """A torn piece of the dome: copper ribs ripped off and fallen across the island, a nebula-stained crater with its
    fragment."""
    rnd = random.Random(th.seed + 9100 + variant)
    r, floor = 9, 9
    t, edge = SC.isle_base(th, r, floor, rnd)
    SC.clear_over(t, floor, 3)
    L.crater(t, r + (2 if variant else -2), r + 2, floor, 3.0, rnd, PURPUR, SCORCH, depth=2, size=2,
             keep=lambda x, z: t.get(x, floor, z) is not None and math.hypot(x - r, z - r) < edge(x, z) - 1.5)
    for k, ox in enumerate((r - 5, r, r + 5)):
        if variant == 1 and k == 1:
            continue
        h = (8, 5, 7)[k]
        last = None
        for i in range(30):  # an arch rising from the island and broken off over it
            u = i / 29.0
            z = 3 + round(u * (t.d - 8))
            y = floor + 1 + round(math.sin(u * math.pi * 0.75) * h)
            if t.get(ox, floor, 3) is None:
                break
            if last is not None and z != last[0] and y != last[1]:
                t.set(ox, last[1], z, S.mat(RIB, ox, last[1], z))
            t.set(ox, y, z, S.mat(RIB, ox, y, z))
            last = (z, y)
    S.prune(t, 0, 0, t.w - 1, t.d - 1)
    SC.isle_entry(t, floor, th)
    return t


def isle_telescope(th, variant):
    """The great telescope on its mount: a purpur plinth, the copper tube leaning up out of it (variant 1: fallen beside
    it), its eyepiece of tinted glass; the tablet of the night the dome tore at its foot."""
    rnd = random.Random(th.seed + 9200 + variant)
    r, floor = 10, 10
    t, edge = SC.isle_base(th, r, floor, rnd)
    SC.clear_over(t, floor, 4)
    mx, mz = r, r + 2
    for i in (-1, 0, 1):
        for j in (-1, 0, 1):
            t.set(mx + i, floor, mz + j, 'purpur_pillar')
            t.set(mx + i, floor + 1, mz + j, S.mat(PURPUR, mx + i, floor + 1, mz + j))
    t.set(mx, floor + 2, mz, 'purpur_pillar')
    if variant == 0:
        for k in range(10):
            x, y = mx + k // 2, floor + 3 + k
            t.set(x, y, mz, S.mat(RIB, x, y, mz))
            t.set(x + 1 if k % 2 else x, y, mz, S.mat(RIB, x + 1, y, mz))
        t.set(mx + 5, floor + 13, mz, 'tinted_glass')
    else:
        for k in range(9):
            x = mx + 2 + k
            if t.get(x, floor, mz) is None:
                break
            for (dy, dz) in ((1, 0), (2, 0), (1, 1), (1, -1)):
                t.set(x, floor + dy, mz + dz, S.mat(RIB, x, floor + dy, mz + dz))
        t.set(mx + 2, floor + 2, mz, 'tinted_glass')
    t.tablet(mx, floor + 1, mz - 3, 'north', 'leviathan_sanctum/torn')
    t.set(mx - 4, floor + 1, mz, 'amethyst_block')
    t.lantern(mx - 4, floor + 2, mz)
    S.prune(t, 0, 0, t.w - 1, t.d - 1)
    SC.isle_entry(t, floor, th)
    return t


def arrival(t, floor, rnd, variant):
    for x in (t.w // 2 - 3, t.w // 2 + 3):
        h = 5 if variant == 0 or x < t.w // 2 else 3
        for y in range(floor + 1, floor + 1 + h):
            t.set(x, y, 4, 'purpur_pillar' if y < floor + h else 'crying_obsidian')
        t.set(x, floor + 1 + h, 4, 'end_rod', facing='up')
    for (x, z) in ((t.w // 2 - 3, t.d - 5), (t.w // 2 + 3, t.d - 5)):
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
                    t.set(x, y, z, 'purpur_pillar' if corner else (S.mat(NEBULA, x, y, z) if y == 3 and (x + z) % 2 else 'purpur_block'))
                if corner:
                    t.set(x, h + 1, z, 'end_rod', facing='up')


def hall_decor(t, rnd, variant):
    if variant == 1:
        t.set(9, 1, 8, 'purpur_block')
        t.tablet(8, 1, 8, 'west', 'leviathan_sanctum/torn')
    t.lantern(1, 1, 1)
    t.lantern(9, 1, 1)


def chamber(th):
    """The orrery: a tall round room (13 across, 12 high), a starlit orb on a column of purple glass in its middle, copper
    rings round it at three heights, nebula glass in its floor; the boss's tablet, two chests, two starlings."""
    t = L.room(13, 12, 13, [], th.vault_floor, th.vault_wall, th.vault_ceiling)
    cx = cz = 6
    for x in range(13):
        for z in range(13):
            d = math.hypot(x - cx, z - cz)
            for y in range(1, 11):
                door = z <= 1 and 5 <= x <= 7 and y <= 3
                if d > 5.6 and not door:
                    t.set(x, y, z, S.mat(th.vault_wall, x, y, z))
            if 2.5 < d < 4.5 and (x + z) % 2 == 0:
                t.set(x, 0, z, 'purple_stained_glass' if (x * z) % 3 else 'amethyst_block')
    t.set(cx, 1, cz, 'purpur_pillar')
    for y in range(2, 5):
        t.set(cx, y, cz, 'purple_stained_glass')
    for (dx, dy, dz) in ((0, 5, 0), (1, 5, 0), (-1, 5, 0), (0, 5, 1), (0, 5, -1), (0, 6, 0), (0, 4, 1), (0, 4, -1), (1, 4, 0), (-1, 4, 0)):
        if (dx, dy, dz) != (0, 4, 0):
            t.set(cx + dx, dy, cz + dz, L.STARLIT)
    for (r, y, tilt) in ((3.5, 3, 0), (4.5, 6, 1), (3.0, 9, 2)):  # rings of copper slabs round the orb, hung from chains
        for a in range(0, 360, 10):
            x, z = round(cx + r * math.cos(math.radians(a))), round(cz + r * math.sin(math.radians(a)))
            yy = y + (round(math.sin(math.radians(a)) * 1) if tilt == 1 else 0)
            if t.get(x, yy, z) in (None, 'minecraft:air') and math.hypot(x - cx, z - cz) <= 5.4:
                t.slab(x, yy, z, 'waxed_oxidized_cut_copper_slab', 'top')
    for (x, z) in ((cx + 3, cz + 2), (cx - 3, cz - 2), (cx - 2, cz + 4)):
        for y in range(4, 11):
            if t.get(x, y, z) in (None, 'minecraft:air'):
                t.chain(x, y, z)
    t.tablet(cx, 1, 10, 'north', th.lore('boss'))
    t.chest(cx + 2, 1, 10, 'north', th.loot)
    t.chest(cx - 2, 1, 10, 'north', th.loot)
    t.guardian(cx - 2, 1, 8, th.guardian)
    t.guardian(cx + 2, 1, 8, th.guardian)
    S.prune(t, 0, 0, 12, 12)
    return t


def layout(th, save, pool):
    for v in range(3):
        save(core(th, v), 'core_%s' % 'abc'[v])
    save(SC.bridge(th, th.seed + 11, 11, exit_pool=th.pool('observatory'), bare=12), 'observatory_bridge_a')
    save(SC.bridge(th, th.seed + 12, 12, gap=(6, 6), exit_pool=th.pool('observatory'), bare=12), 'observatory_bridge_b')
    save(SC.bridge(th, th.seed + 13, 10, sway=1, exit_pool=th.pool('ribs'), bare=12), 'rib_bridge_a')
    save(SC.bridge(th, th.seed + 14, 12, gap=(5, 6), exit_pool=th.pool('ribs'), bare=12), 'rib_bridge_b')
    save(SC.bridge(th, th.seed + 15, 12, exit_pool=th.pool('telescopes'), bare=12), 'telescope_bridge_a')
    save(SC.bridge(th, th.seed + 16, 11, gap=(5, 5), exit_pool=th.pool('telescopes'), bare=12), 'telescope_bridge_b')
    save(SC.bridge(th, th.seed + 17, 12, exit_pool=th.pool('arrival'), bare=12), 'approach_bridge_a')
    save(SC.bridge(th, th.seed + 18, 14, gap=(7, 7), exit_pool=th.pool('arrival'), bare=12), 'approach_bridge_b')
    for v in range(2):
        save(observatory(th, v), 'isle_observatory_%s' % 'ab'[v])
        save(isle_ribs(th, v), 'isle_ribs_%s' % 'ab'[v])
        save(isle_telescope(th, v), 'isle_telescope_%s' % 'ab'[v])
    pool('core', [('core_' + v, 1, None) for v in 'abc'])
    pool('observatory_bridge', [('observatory_bridge_a', 1, 'ruin'), ('observatory_bridge_b', 1, 'ruin')])
    pool('rib_bridge', [('rib_bridge_a', 1, 'ruin'), ('rib_bridge_b', 1, 'ruin')])
    pool('telescope_bridge', [('telescope_bridge_a', 1, 'ruin'), ('telescope_bridge_b', 1, 'ruin')])
    pool('approach', [('approach_bridge_a', 1, 'ruin'), ('approach_bridge_b', 1, 'ruin')])
    pool('observatory', [('isle_observatory_a', 1, 'island'), ('isle_observatory_b', 1, 'island')])
    pool('ribs', [('isle_ribs_a', 1, 'island'), ('isle_ribs_b', 1, 'island')])
    pool('telescopes', [('isle_telescope_a', 1, 'island'), ('isle_telescope_b', 1, 'island')])


THEME = SC.Theme(
    sid='leviathan_sanctum', key='leviathan', seed=72000, fixed_y=236, GL=GL, size=9, reach=88,
    altar='leviathan_altar', old_theme={'ring': 'purple_stained_glass', 'pillar': 'purpur_pillar', 'dais': 'amethyst_block'}, old_salt=715263102,
    ring_floor=PAVING, paving=PAVING, slab='purpur_slab', rubble=PURPUR, scorch=SCORCH,
    edge_floor=S.mix((L.STARLIT, 3), ('purpur_block', 2)), isle_floor=PAVING,
    socket_block='minecraft:purpur_block',
    bridge_spine='purpur_pillar', bridge_deck=S.mix(('purpur_block', 9), ('purpur_pillar', 1)),
    post='purpur_pillar', post_top='end_rod', post_top_props={'facing': 'up'}, rail='purpur_slab',
    stair_stone=S.mix(('purpur_block', 8), ('purpur_pillar', 2)), stair_light='pearlescent_froglight',
    stair_head='minecraft:purpur_block', stair_soul=True,
    vault_floor=S.mix(('purpur_block', 9), ('purpur_pillar', 1)), vault_wall=S.mix(('purpur_block', 9), ('purpur_pillar', 1)),
    vault_ceiling='purpur_block', vault_column='purpur_pillar', vault_ceiling_block='crying_obsidian', vault_floor_block='purpur_block',
    vault_pillar='purpur_pillar', vault_stairs_mat='purpur_stairs', vault_exit='east',
    weathering=[('purpur_block', 'purpur_pillar', 0.05)], vault_weathering=[('purpur_block', 'purpur_pillar', 0.05)],
    loot=NS + ':chests/ruins/leviathan_vault', guardian=NS + ':starling', chamber_name='orrery',
    isle_decor=lambda *a: None, shrine=lambda *a: None, arrival=arrival, hall_walls=hall_walls, hall_decor=hall_decor, chamber=chamber,
    layout=layout)

if __name__ == '__main__':
    SC.build(THEME)
