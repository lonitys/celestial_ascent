"""The three celestial sanctums as ruin complexes (Ruins 2.0, R-2c): sky islands over the Fallen Stars' starstone plain.

Shared by seraph.py, leviathan.py and herald.py, which give the theme (materials, the outer ring's look, the debris islands'
buildings, guardians, lore ids). Spec docs/superpowers/specs/2026-11-29-ruins-2-design.md section 2: "a main island with the
arena, plus 3-6 small floating debris islands linked by broken bridges, with fallen star fragments".

Where (measured with a terrain probe, docs/ruins/RUIN-NOTES-stars.md): the Fallen Stars are not open sky. Its noise is a
sponge of starstone about half solid from y 32 to 184, with a cratered plain on top at 184 to 193; the old sanctums' heights
(100 to 140) lie inside that sponge. The sanctums float over the plain instead, their floors at 222 to 234 (fixed_y), their
islands' undersides at least 3 blocks over its highest point.

Layout (top view, the core 65 x 65 centred on the altar):
  * the main island: the old sanctum's floor, pillars, dais and altar block for block (radius 13, pillars at 10), on an
    island of radius about 29 whose underside hangs 25 deep under the arena and thins to 2 at its edge (rounded, ragged);
    a keel under the vault hall holds the vault's stair;
  * the fight ring (13.5 < r <= 17.5): the theme's paving, crystals and rubble, nothing over 1 block high;
  * the outer ring (r 18..29): the theme's ruins (a cloister, a torn observatory, a sun temple), the vault hall in the north;
  * sockets east, south and west at the island's edge: broken bridges out to debris islands (a fragment in its crater, a
    small shrine, the arrival landing in the south), one of them with a further islet;
  * the vault: from the hall a stair winds 16 down into the island's keel, then an antechamber (chest, the tablet naming
    the stardust, a guardian) and one or two chambers under the arena, all inside the main island's rock.
"""
import json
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
import starlib as L  # noqa: E402
from tpl import NS, Tpl  # noqa: E402
import make_star_structures  # noqa: E402
import tpl  # noqa: E402

tpl.use_mod_full_blocks()  # starstone and the gate frame are full blocks (walls connect to them)

# ---------------------------------------------------------------------- the core's frame
W = 65          # the core template is W x W
C = 32          # its centre: the altar
GL = 26         # the floor layer (ground_level): the island's underside hangs under it
H = GL + 21
FIGHT = 13.5    # the old sanctum's floor (radius 13): the fight floor
RING_R = 17.5   # the fight ring: nothing over 1 block high inside this
D0 = 25         # the island's depth under the arena
HALL = (C, C - 23)  # the vault hall's socket (north; the hall reaches from 18 to 28 out, outside the ring), its keel under it
AXES = {'east': 0, 'south': 90, 'west': 180}
SOCKET_HALF = 9.0  # degrees either side of a socket's axis kept open in the outer ring

# Sockets
GATE, BRIDGE_IN, BRIDGE_OUT, ISLE_IN = 'ruin/gate', 'ruin/bridge', 'ruin/bridge_end', 'ruin/isle'
HALL_SOCKET, HALL_BASE = 'ruin/hall_socket', 'ruin/hall_base'
DOWN, TOP, OUT, IN = L.DOWN, L.TOP, L.OUT, L.IN

# The sanctums share one structure set (they float in the same band over the plain: three sets would put two complexes into
# each other about half the time, and exclusion zones cannot cover all three pairs without a cycle). Spacing 11, separation 7:
# starts at least 8 chunks (128 blocks) apart, each sanctum about as frequent as before (1 in 363 chunks; before 1 in 324).
SET_ID = 'fallen_sanctums'
SANCTUMS = ('seraph_sanctum', 'leviathan_sanctum', 'herald_sanctum')
SET_SPACING, SET_SEPARATION, SET_SALT = 11, 7, 715263104


def dist(x, z):
    return math.hypot(x - C, z - C)


def angle(x, z):
    return math.degrees(math.atan2(z - C, x - C)) % 360


def near_axis(x, z, half=SOCKET_HALF, axes=AXES):
    a = angle(x, z)
    return any(abs((a - g + 180) % 360 - 180) <= half for g in axes.values())


def on_avenue(x, z, half=2):
    """In one of the three paved avenues from the fight floor out to the sockets (east, south, west)."""
    if dist(x, z) <= FIGHT:
        return False
    return (abs(z - C) <= half and x != C) or (abs(x - C) <= half and z > C)


class Theme:
    """What one sanctum looks like and holds. Fields set by the ruin's script."""

    def __init__(self, **kw):
        self.__dict__.update(kw)


# ====================================================================== the core
def old_sanctum(t, th):
    """The old sanctum's floor disc, pillars, dais and altar, block for block, its floor at GL (its cone under the floor is
    not copied: the main island under the core is bigger and deeper)."""
    b, fy, size, c, R = make_star_structures.sanctum_blocks(th.altar, th.old_theme, th.old_salt)
    for (x, y, z), idx in b.blocks.items():
        if y < fy:
            continue
        e = b.palette[idx]
        t.set(x + C - c, y - fy + GL, z + C - c, e['Name'], **e.get('Properties', {}))


def island_depth(edge, keel):
    """The main island's depth under a column: half an ellipsoid D0 deep (flattened, so the vault's rooms under the arena
    stay in the rock), thinning to 2 over its last blocks (a rounded edge: 3 per block in from the outline), and the keel
    under the vault hall."""
    def depth(x, z):
        d = dist(x, z)
        r = edge(x, z)
        # lumpy, not a bowl: two octaves of noise round the ellipsoid (deep lumps and shallow bays under the rim)
        lump = 0.9 + 0.24 * L.noise2(x, z, 7.0, 911) + 0.1 * L.noise2(x, z, 3.0, 913)
        body = D0 * math.sqrt(max(0.0, 1 - (d / 31.0) ** 3)) * lump
        # the keel wins over the thinning edge (a deep lump under the vault), rounded off only right at the edge: the first
        # tour showed the stair's outer wall through the underside where the keel thinned with the edge
        return max(1.0, min(body, 2 + 3 * (r - d)), min(keel(x, z), 12 + 4 * (r - d)))
    return depth


KEEL = (C, C - 16)  # the keel's middle: between the vault hall and the arena


def keel(x, z):
    """A keel of rock under the vault: the hall's stair goes 16 down under the hall (north, 19 to 29 out), its antechamber
    lies toward the middle and its chamber beyond it or beside it; within 20 of KEEL the island is 18 to 23 deep."""
    d = math.hypot(x - KEEL[0], z - KEEL[1])
    return 0.0 if d > 20 else 23.0 - (d / 20.0) ** 2 * 5.0


def core(th, variant):
    rnd = random.Random(th.seed + 1000 + variant)
    t = Tpl(W, H, W)
    # -- the outline: what the outer ring builds decides it (below); first build, then cut the island to it
    th.outer_ring(t, variant, rnd)
    # -- the fight ring: the theme's paving, then crystals and rubble, 1 high at most; air over it
    for x in range(W):
        for z in range(W):
            d = dist(x, z)
            if FIGHT < d <= RING_R + 0.5:
                t.set(x, GL, z, S.mat(th.ring_floor, x, GL, z))
                for y in range(GL + 1, GL + 8):
                    t.set(x, y, z, 'air')
    # -- the avenues: paving from the floor out to the sockets
    for x in range(W):
        for z in range(W):
            if on_avenue(x, z):
                lat = abs(z - C) if abs(z - C) <= 2 and x != C else abs(x - C)
                t.set(x, GL, z, S.mat(th.trim if lat == 2 else th.paving, x, GL, z))
                for y in range(GL + 1, GL + 5):
                    if t.get(x, y, z) is None or not t.solid(x, y, z):
                        t.set(x, y, z, 'air')
    old_sanctum(t, th)
    for i in range(16):
        a = rnd.uniform(0, 360)
        r = rnd.uniform(FIGHT + 1, RING_R)
        x, z = round(C + math.cos(math.radians(a)) * r), round(C + math.sin(math.radians(a)) * r)
        if on_avenue(x, z, 3) or not t.is_air(x, GL + 1, z) or not t.solid(x, GL, z):
            continue
        k = rnd.random()
        if k < 0.3:
            L.crystal(t, x, GL + 1, z)
        elif k < 0.65:
            t.slab(x, GL + 1, z, th.slab)
        elif k < 0.85:
            t.set(x, GL + 1, z, S.mat(th.rubble, x, GL + 1, z))
        else:
            t.set(x, GL + 1, z, 'end_rod', facing='up')
    # -- the outline and the island under it
    built = L.built_radii(t, C, C, lambda x, z, d: d <= RING_R or on_avenue(x, z, 2))
    edge = L.edge_function(C, C, built, 28.0, rnd, L.square_cap(C), amp=(2.0, 1.0))
    notch = getattr(th, 'notch', None)

    def outline(x, z):
        r = edge(x, z)
        if notch is not None:
            a = angle(x, z)
            off = abs((a - notch[0] + 180) % 360 - 180)
            if off <= notch[1]:
                # the torn side: the island ends a few blocks past the fight ring, its edge ragged
                r = min(r, notch[2] + 1.2 * S.Noise1D(th.seed, scale=1.0, period=360)(a / 6.0))
            elif off <= notch[1] + 8:
                f = (off - notch[1]) / 8.0
                r = min(r, notch[2] + (r - notch[2]) * f * f)
        return r
    depth = island_depth(outline, keel)
    for x in range(W):
        for z in range(W):
            d, r = dist(x, z), outline(x, z)
            if d > r:
                for y in range(H):
                    if t.get(x, y, z) is not None:
                        t.clear(x, y, z)  # nothing past the edge: the void
                continue
            if t.empty(x, GL, z):
                t.set(x, GL, z, S.mat(th.edge_floor if d > r - 2.5 else th.ring_floor, x, GL, z))
            bottom = GL - int(round(depth(x, z) + rnd.uniform(-0.7, 0.7)))
            for y in range(max(0, bottom), GL):
                if t.get(x, y, z) is None:
                    v = rnd.random()
                    t.set(x, y, z, L.STARDUST_ORE if v < 0.025 else (th.under_accent if v < 0.06 else L.STARSTONE))
    # tongues of island out to the sockets at the template's edge (the outline stops short of the sides)
    for x in range(W):
        for z in range(W):
            if on_avenue(x, z) and dist(x, z) > outline(x, z):
                lat = abs(z - C) if abs(z - C) <= 2 and x != C else abs(x - C)
                t.set(x, GL, z, S.mat(th.trim if lat == 2 else th.paving, x, GL, z))
                for y in range(GL - 3 + lat // 2, GL):
                    t.set(x, y, z, L.STARSTONE)
    # crystals hanging from the underside (decor: they grow down from the rock)
    for (x, y, z), b in sorted(t.blocks.items()):
        if y == 0 or b[0] != L.STARSTONE or t.get(x, y - 1, z) is not None:
            continue
        if hash((x, z, th.seed)) % 23 == 0:
            L.crystal(t, x, y - 1, z, 'down')
    th.fragments(t, variant, rnd)
    L.age(t, rnd, th.aging)
    # -- sockets: east, south, west at the template's edge (bridges); the vault hall's on the floor in the north
    t.jigsaw(W - 1, GL, C, 'east_up', GATE, BRIDGE_IN, th.pool('wings'), th.socket_block)
    t.jigsaw(C, GL, W - 1, 'south_up', GATE, BRIDGE_IN, th.pool('approach'), th.socket_block)
    t.jigsaw(0, GL, C, 'west_up', GATE, BRIDGE_IN, th.pool('wings'), th.socket_block)
    # The hall turns so that its stair's doorway faces the island's middle: the hall is turned a quarter counterclockwise
    # against the core (its "north" to the core's west; vertical joints are aligned: their tops must match).
    t.jigsaw(HALL[0], GL, HALL[1], 'up_west', HALL_SOCKET, HALL_BASE, th.pool('vault_hall'), th.socket_block)
    return t


# ====================================================================== bridges (rigid, over the void)
def bridge(th, seed, length, gap=None, exit_pool=None, sway=0):
    """A broken bridge running north from its entry (south end, its deck at y = 1, a spine under it at y = 0) to its exit:
    a deck 3 wide with crumbling railings and missing slabs, posts with lights. ``gap``: (from, to) z rows with no deck (a
    jump of one or two blocks); ``sway``: its middle bends this far aside."""
    rnd = random.Random(seed)
    t = Tpl(7, 5, length)
    t.over_void = True
    for z in range(length):
        cx = 3 + (round(sway * math.sin(math.pi * z / max(1, length - 1))) if sway else 0)
        if gap and gap[0] <= z <= gap[1]:
            continue
        end = z < 2 or z > length - 3
        t.set(cx, 0, z, S.mat(th.bridge_spine, cx, 0, z))
        for x in (cx - 1, cx, cx + 1):
            if x != cx and not end and rnd.random() < 0.12:
                continue  # a missing slab (the spine under the middle stays)
            t.set(x, 1, z, S.mat(th.bridge_deck, x, 1, z))
            t.set(x, 2, z, 'air')
            t.set(x, 3, z, 'air')
        for side in (-2, 2):
            x = cx + side
            if rnd.random() < 0.55 and t.get(cx + (1 if side > 0 else -1), 1, z) is not None:
                t.set(x, 1, z, S.mat(th.bridge_deck, x, 1, z))
                if z % 4 == 0:
                    t.set(x, 2, z, th.post)
                    if rnd.random() < 0.6:
                        t.set(x, 3, z, th.post_top, **th.post_top_props)
                elif rnd.random() < 0.6:
                    t.set(x, 2, z, th.rail)
    t.jigsaw(3, 1, 0, 'north_up', BRIDGE_OUT, ISLE_IN, exit_pool, th.socket_block)
    t.jigsaw(3, 1, length - 1, 'south_up', BRIDGE_IN, GATE, 'minecraft:empty', th.socket_block)
    return t


# ====================================================================== debris islands (rigid, over the void)
def isle_base(th, r, floor, rnd, depth=None):
    """A debris island: a template (2r + 1) wide, its floor at layer ``floor`` (the entry socket's layer), its outline a
    ragged disc of radius about r round the middle, reaching the north side at the socket; its underside up to ``floor``
    deep, rounded. Returns (template, outline)."""
    w = 2 * r + 1
    t = Tpl(w, floor + 16, w)
    t.over_void = True
    cx = cz = r
    n = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=12)

    def edge(x, z):
        a = math.degrees(math.atan2(z - cz, x - cx)) % 360
        e = r - 1.6 + 1.6 * n(a / 30.0)
        if abs(x - cx) <= 2 and z <= cz:  # the entry's side reaches the template's north edge
            e = max(e, cz - z + 0.5) if z == 0 else max(e, math.hypot(x - cx, z - cz) + 0.5)
        return min(e, r - 0.01 + (1 if z == 0 and abs(x - cx) <= 2 else 0))
    dep = depth or (lambda d, e: max(1.0, min(floor, 1 + 2.2 * (e - d)) * (1 - 0.35 * (d / max(e, 1)) ** 2)))
    for x in range(w):
        for z in range(w):
            d, e = math.hypot(x - cx, z - cz), edge(x, z)
            if d > e:
                continue
            t.set(x, floor, z, S.mat(th.isle_floor if d < e - 1.5 else th.edge_floor, x, floor, z))
            bottom = floor - max(1, int(round(dep(d, e) + rnd.uniform(-0.6, 0.6))))
            for y in range(max(0, bottom), floor):
                t.set(x, y, z, L.STARDUST_ORE if rnd.random() < 0.03 else L.STARSTONE)
    # the bottom layer must hold something: the deepest point under the middle
    if not any(y == 0 for (_, y, _) in t.blocks):
        for y in range(0, floor):
            t.set(cx, y, cz, L.STARSTONE)
    return t, edge


def isle_entry(t, floor, th):
    t.jigsaw(t.w // 2, floor, 0, 'north_up', ISLE_IN, BRIDGE_OUT, 'minecraft:empty', th.socket_block)


def isle_fragment(th, variant):
    """A debris island with a fallen star fragment in its crater."""
    rnd = random.Random(th.seed + 2000 + variant)
    r, floor = (7, 8) if variant == 0 else (6, 7)
    t, edge = isle_base(th, r, floor, rnd)
    for x in range(t.w):
        for z in range(t.d):
            if t.get(x, floor, z) is not None:
                for y in range(floor + 1, floor + 4):
                    t.set(x, y, z, 'air')
    L.crater(t, r, r + 1, floor, 3.0 if variant == 0 else 2.5, rnd, th.rubble, th.scorch, depth=2, size=2 if variant == 0 else 1,
             keep=lambda x, z: t.get(x, floor, z) is not None and math.hypot(x - r, z - r) < edge(x, z) - 1)
    th.isle_decor(t, floor, rnd, 'fragment', variant)
    isle_entry(t, floor, th)
    return t


def isle_shrine(th, variant):
    """A debris island with a small shrine of the theme (its building comes from the theme); variant 0 has a second socket
    (east) to an islet."""
    rnd = random.Random(th.seed + 3000 + variant)
    r, floor = 8, 9
    t, edge = isle_base(th, r, floor, rnd)
    for x in range(t.w):
        for z in range(t.d):
            if t.get(x, floor, z) is not None:
                for y in range(floor + 1, floor + 3):
                    t.set(x, y, z, 'air')
    th.shrine(t, floor, rnd, variant)
    if variant == 0:
        # the east side reaches the template's edge at the islet's socket
        for x in range(r + 3, t.w):
            for z in (r - 1, r, r + 1):
                t.set(x, floor, z, S.mat(th.isle_floor, x, floor, z))
                t.set(x, floor - 1, z, L.STARSTONE)
                for y in range(floor + 1, floor + 4):
                    if t.get(x, y, z) is None:
                        t.set(x, y, z, 'air')
        t.jigsaw(t.w - 1, floor, r, 'east_up', GATE, BRIDGE_IN, th.pool('islet_bridge'), th.socket_block)
    isle_entry(t, floor, th)
    return t


def isle_arrival(th, variant):
    """The arrival landing at the approach's end: a paved platform with the theme's beacons (pillars with end rods or its
    light) and a marker."""
    rnd = random.Random(th.seed + 4000 + variant)
    r, floor = 7, 7
    t, edge = isle_base(th, r, floor, rnd)
    for x in range(t.w):
        for z in range(t.d):
            if t.get(x, floor, z) is not None:
                for y in range(floor + 1, floor + 4):
                    t.set(x, y, z, 'air')
                if math.hypot(x - r, z - r) < 4.5:
                    t.set(x, floor, z, S.mat(th.paving, x, floor, z))
    th.arrival(t, floor, rnd, variant)
    isle_entry(t, floor, th)
    return t


def islet(th, variant):
    """A small islet: a lump of starstone with a fragment on it (at the end of a short bridge from a shrine island)."""
    rnd = random.Random(th.seed + 5000 + variant)
    r, floor = 4, 5
    t, edge = isle_base(th, r, floor, rnd)
    L.fragment(t, r, r + 1, floor + 1, rnd, size=1)
    isle_entry(t, floor, th)
    return t


# ====================================================================== the vault (inside the main island)
def vault_hall(th, variant):
    """The hall over the vault: 11 x 11, its floor its bottom layer (it stands on the island's floor, a step up), the stair
    well over the spiral's first steps; attached to the core by a socket under its middle."""
    rnd = random.Random(th.seed + 6000 + variant)
    t = Tpl(11, 11, 11)
    for x in range(11):
        for z in range(11):
            t.set(x, 0, z, S.mat(th.paving if variant == 0 else th.vault_floor, x, 0, z))
            for y in range(1, 10):
                t.set(x, y, z, 'air')
    th.hall_walls(t, rnd, variant)
    # the doorway (north) and a step down to the island's floor in front of it
    for y in range(1, 4):
        for x in (4, 5, 6):
            t.set(x, y, 0, 'air')
    # the stair well: open over the first steps (the shaft lies under x 2..8, z 3..9)
    for x in (3, 4, 5):
        t.set(x, 0, 4, 'air')
    for x in range(2, 7):
        t.set(x, 1, 5, th.rail)
    for (x, z) in ((6, 4), (6, 3), (4, 3), (5, 3)):
        t.set(x, 1, z, th.rail)
    t.set(2, 1, 5, th.post)
    t.set(6, 1, 3, th.post)
    t.set(2, 2, 5, th.post_top, **th.post_top_props)
    t.set(6, 2, 3, th.post_top, **th.post_top_props)
    t.jigsaw(4, 0, 4, 'down_north', DOWN, TOP, th.pool('vault_stairs'), 'minecraft:air')
    t.jigsaw(5, 0, 7, 'down_north', HALL_BASE, HALL_SOCKET, 'minecraft:empty', th.socket_block)
    th.hall_decor(t, rnd, variant)
    S.prune(t, 0, 0, 10, 10)  # a lintel over the doorway with no wall left beside it
    return t


def stairs(th):
    return L.vault_stairs(th.pool('vault_entry'), th.vault_wall, th.vault_pillar, th.vault_floor_block, th.vault_stairs_mat)


def ante(th, variant):
    exits = [('south', th.pool('vault_rooms'))] if variant == 0 else [('east', th.pool('vault_rooms'))]
    t = L.room(11, 7, 11, exits, th.vault_floor, th.vault_wall, th.vault_ceiling)
    for (x, z) in ((2, 2), (8, 2), (2, 8), (8, 8)):
        for y in range(1, 6):
            t.set(x, y, z, th.vault_column if y < 5 else th.vault_ceiling_block)
    t.set(5, 5, 5, 'end_rod', facing='down')
    if variant == 0:
        t.tablet(9, 1, 5, 'west', th.lore('sigil'))
        t.chest(1, 1, 5, 'east', th.loot)
        t.guardian(5, 1, 7, th.guardian)
        t.set(5, 1, 8, th.vault_column)
    else:
        t.tablet(5, 1, 9, 'north', th.lore('sigil'))
        t.chest(1, 1, 8, 'east', th.loot)
        t.guardian(3, 1, 5, th.guardian)
        t.set(1, 1, 2, th.vault_column)
    return t


def treasury(th):
    t = L.room(11, 7, 11, [], th.vault_floor, th.vault_wall, th.vault_ceiling)
    for (x, z) in ((3, 3), (7, 3), (3, 7), (7, 7)):
        for y in range(1, 6):
            t.set(x, y, z, th.vault_column if y < 5 else th.vault_ceiling_block)
    t.chest(5, 1, 9, 'north', th.loot)
    t.chest(1, 1, 5, 'east', th.loot)
    t.tablet(9, 1, 5, 'west', th.lore('keepers'))
    t.set(5, 5, 5, 'end_rod', facing='down')
    t.guardian(4, 1, 5, th.guardian)
    t.guardian(6, 1, 6, th.guardian)
    return t


def chamber(th):
    """The theme's second chamber (its look from the theme): a tablet about the boss, a chest, a guardian."""
    t = L.room(13, 7, 11, [], th.vault_floor, th.vault_wall, th.vault_ceiling)
    th.chamber_decor(t)
    t.tablet(6, 1, 9, 'north', th.lore('boss'))
    t.chest(2, 1, 9, 'north', th.loot)
    t.guardian(9, 1, 3, th.guardian)
    return t


def vault_cap(th):
    return L.cap([th.vault_floor_block, th.vault_ceiling_block, L.STARSTONE])


# ====================================================================== processors, pools, structure
def build(th):
    """Writes every piece, pool, processor list, the structure, the shared set and the tags of one sanctum, and checks them."""
    P = 'ruins/%s/' % th.key
    th.pool = lambda name: NS + ':' + P + name
    th.lore = lambda name: '%s/%s' % (th.sid, name)
    counts = {}

    def save(t, name):
        counts[name] = t.write(P + name)

    for v in range(3):
        save(core(th, v), 'core_%s' % 'abc'[v])
    save(bridge(th, th.seed + 11, 11, exit_pool=th.pool('isles')), 'bridge_a')
    save(bridge(th, th.seed + 12, 13, gap=(6, 6), exit_pool=th.pool('isles')), 'bridge_b')
    save(bridge(th, th.seed + 13, 12, sway=1, exit_pool=th.pool('isles')), 'bridge_c')
    save(bridge(th, th.seed + 14, 12, exit_pool=th.pool('arrival')), 'approach_bridge_a')
    save(bridge(th, th.seed + 15, 14, gap=(7, 8), exit_pool=th.pool('arrival')), 'approach_bridge_b')
    save(bridge(th, th.seed + 16, 7, exit_pool=th.pool('islets')), 'islet_bridge_a')
    save(bridge(th, th.seed + 17, 8, gap=(4, 4), exit_pool=th.pool('islets')), 'islet_bridge_b')
    for v in range(2):
        save(isle_fragment(th, v), 'isle_fragment_%s' % 'ab'[v])
        save(isle_shrine(th, v), 'isle_shrine_%s' % 'ab'[v])
        save(isle_arrival(th, v), 'isle_arrival_%s' % 'ab'[v])
        save(islet(th, v), 'islet_%s' % 'ab'[v])
        save(vault_hall(th, v), 'vault_hall_%s' % 'ab'[v])
        save(ante(th, v), 'vault_ante_%s' % 'ab'[v])
    save(stairs(th), 'vault_stairs')
    save(treasury(th), 'vault_treasury')
    save(chamber(th), 'vault_' + th.chamber_name)
    save(vault_cap(th), 'vault_cap')

    # No foundation anywhere: every piece hangs over the void or lies inside the island (RUIN-GUIDE "The End and the void").
    D.processor_list(P + 'island', [D.rules(*[D.rule(a, b, p) for (a, b, p) in th.weathering])])
    D.processor_list(P + 'ruin', [D.rules(*[D.rule(a, b, p) for (a, b, p) in th.weathering]), D.block_rot(0.9, '#' + NS + ':ruin_fragile')])
    D.processor_list(P + 'vault', [D.rules(*[D.rule(a, b, p) for (a, b, p) in th.vault_weathering])])
    isl, ruin_p, vault_p = P + 'island', P + 'ruin', P + 'vault'
    D.pool(P + 'core', [D.element(P + 'core_' + v, 1) for v in 'abc'])
    D.pool(P + 'wings', [D.element(P + n, 1, ruin_p) for n in ('bridge_a', 'bridge_b', 'bridge_c')])
    D.pool(P + 'approach', [D.element(P + n, 1, ruin_p) for n in ('approach_bridge_a', 'approach_bridge_b')])
    D.pool(P + 'islet_bridge', [D.element(P + n, 1, ruin_p) for n in ('islet_bridge_a', 'islet_bridge_b')])
    D.pool(P + 'isles', [D.element(P + n, 1, isl) for n in ('isle_fragment_a', 'isle_fragment_b', 'isle_shrine_a', 'isle_shrine_b')])
    D.pool(P + 'arrival', [D.element(P + n, 1, isl) for n in ('isle_arrival_a', 'isle_arrival_b')])
    D.pool(P + 'islets', [D.element(P + n, 1, isl) for n in ('islet_a', 'islet_b')])
    D.pool(P + 'vault_hall', [D.element(P + 'vault_hall_a', 1, ruin_p), D.element(P + 'vault_hall_b', 1, ruin_p)])
    D.pool(P + 'vault_stairs', [D.element(P + 'vault_stairs', 1, vault_p)])
    D.pool(P + 'vault_entry', [D.element(P + 'vault_ante_a', 1, vault_p), D.element(P + 'vault_ante_b', 1, vault_p)], fallback=P + 'vault_caps')
    D.pool(P + 'vault_rooms', [D.element(P + 'vault_treasury', 1, vault_p), D.element(P + 'vault_' + th.chamber_name, 1, vault_p)],
           fallback=P + 'vault_caps')
    D.pool(P + 'vault_caps', [D.element(P + 'vault_cap', 1, vault_p)])

    # fixed_y over the plain (no terrain to sample, only the biome); no skirt (starstone is no skirt ground); the island and
    # its debris bring their own undersides (ground_level: the floor's layer, the underside under it).
    path = D.ruin_structure(th.sid, P + 'core', size=9, max_distance=72, terrain='none', ground_level=GL, site={
        'search_radius': 0, 'search_step': 8, 'core_radius': 24, 'sample_step': 8, 'outer_radius': 24, 'water': 'any',
        'biome_share': 0.5, 'fixed_y': th.fixed_y})
    # sky_island (ruins.RuinStructure): the core's underside hangs by design (RuinAudit leaves it out), and the GameTests
    # place the sanctum at its fixed_y
    with open(path, encoding='utf-8') as f:
        obj = json.load(f)
    obj['sky_island'] = True
    D.dump('worldgen/structure/' + th.sid, obj)
    sanctum_set()
    D.tags(th.sid, ['%s:fallen_stars' % NS])
    print('%s ruin: %d templates, %d blocks' % (th.sid, len(counts), sum(counts.values())))
    for k, v in counts.items():
        print('  %-24s %6d' % (k, v))
    checks.run()


def sanctum_set():
    """The sanctums' one structure set (each sanctum's script writes the same file)."""
    D.dump('worldgen/structure_set/' + SET_ID, {'structures': [{'structure': NS + ':' + s, 'weight': 1} for s in SANCTUMS],
                                                'placement': {'type': 'minecraft:random_spread', 'spacing': SET_SPACING,
                                                              'separation': SET_SEPARATION, 'salt': SET_SALT}})
