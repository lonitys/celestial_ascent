"""Shared builders of the three titan ruins (R-2a: tide, storm, magma), parametrised versions of frost.py's own helpers.

frost.py keeps its own copies (the pilot stays as it was reviewed); tide.py, storm.py and magma.py build their footprints,
paths, vault rooms, stair shafts, caps and statues from here, each with its own materials.
"""
import math
import random

import shapes as S
from tpl import Tpl, STEP

# Sockets shared by the titan ruins (the same names as the frost shrine's: pools never mix, the names only pair jigsaws).
GATE, PATH, PATH_END, DOOR = 'ruin/gate', 'ruin/path', 'ruin/path_end', 'ruin/door'
DOWN, TOP, OUT, IN = 'ruin/vault_down', 'ruin/vault_top', 'ruin/vault_out', 'ruin/vault_in'
AXES = {'east': 0, 'south': 90, 'west': 180, 'north': 270}


def facing_to(a, b):
    """The horizontal direction from cell a to cell b (neighbours)."""
    dx, dz = b[0] - a[0], b[1] - a[1]
    return {(1, 0): 'east', (-1, 0): 'west', (0, 1): 'south', (0, -1): 'north'}[(dx, dz)]


def axis_vec(side):
    a = AXES[side]
    return round(math.cos(math.radians(a))), round(math.sin(math.radians(a)))


def age(t, rnd, rules):
    """Cracking baked into a template (position-hashed): rules {name: (aged name, chance)} for blocks without properties."""
    salt = rnd.randrange(1 << 30)
    for (x, y, z), (name, props, tag) in list(t.blocks.items()):
        rule = rules.get(name)
        if rule is None or props:
            continue
        h = ((x * 73856093) ^ (y * 19349663) ^ (z * 83492791) ^ salt) & 0xffffffff
        if ((h * 2654435761) & 0xffffffff) / 4294967296.0 < rule[1]:
            t.blocks[(x, y, z)] = (rule[0], props, tag)


def footprint(t, rnd, c, ring_r, skip, base=30.5, layer=0):
    """The ruin's edge radius by angle (frost.footprint): what is built beyond the fight ring (from ``layer`` up, cells
    where ``skip(x, z)`` is false) plus 1.5 blocks at least, else about ``base`` with a wandering noise, smoothed so the
    outline has no corners; capped inside the template."""
    n1, n2 = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=10), S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=23)
    built = [0.0] * 360
    for (x, y, z), b in t.blocks.items():
        if y < layer or b[0] == 'minecraft:air' or skip(x, z):
            continue
        d = math.hypot(x - c, z - c)
        if d <= ring_r:
            continue
        a = int(math.degrees(math.atan2(z - c, x - c))) % 360
        for da in range(-3, 4):
            built[(a + da) % 360] = max(built[(a + da) % 360], d)
    want = [max(built[a] + 1.5, base + 3.0 * n1(a / 36.0) + 1.5 * n2(a / 15.7)) for a in range(360)]
    smooth = [max(want[(a + k) % 360] for k in range(-6, 7)) for a in range(360)]
    cap = c - 0.6

    def edge(x, z):
        a = math.degrees(math.atan2(z - c, x - c)) % 360
        i, f = int(a) % 360, a - int(a)
        return min(cap / max(abs(math.cos(math.radians(a))), abs(math.sin(math.radians(a)))), smooth[i] * (1 - f) + smooth[(i + 1) % 360] * f)
    return edge


def path(seed, length, exit_pool, paving, edge_block, marker, width=5, bend=0.0, gaps=0.1, gap_ok=None, final='minecraft:stone_bricks',
         height=4, clear=2):
    """A paved path running north from its entry (the south end) to its exit (frost.path), its own materials: paving
    (palette), edge_block (the kerb, half the time), marker(t, x, z, rnd) to set a waymark beside it (or None). gaps: the
    share of missing paving (structure void: the land, or the sea, shows through)."""
    rnd = random.Random(seed)
    w = width + 6
    t = Tpl(w, height, length)
    mid = w // 2

    def centre(z):
        return mid + round(bend * math.sin(2 * math.pi * (length - 1 - z) / (length - 1)))
    for z in range(length):
        c = centre(z)
        for x in range(c - width // 2, c + width // 2 + 1):
            end = z < 2 or z > length - 3
            if not end and rnd.random() < gaps and (gap_ok is None or gap_ok(x - c)):
                continue
            edge = abs(x - c) == width // 2
            t.set(x, 0, z, edge_block if edge and rnd.random() < 0.5 else S.mat(paving, x, 0, z))
            for y in range(1, 1 + clear):
                t.set(x, y, z, 'air')
        if marker and 2 < z < length - 3 and z % 6 == 3:
            side = 1 if (z // 6) % 2 else -1
            marker(t, c + side * (width // 2 + 1), z, rnd)
    t.jigsaw(mid, 0, length - 1, 'south_up', PATH, GATE, 'minecraft:empty', final)
    t.jigsaw(mid, 0, 0, 'north_up', PATH_END, DOOR, exit_pool, final)
    return t


def open_arch(t, c, along, at, y0, floor, rise=3, half=4, depth=3):
    """Template air under a gate arch (shapes.arch spanning c - half .. c + half across the gate, ``depth`` deep from ``at``
    along the gate's axis, springing from y0): the land is carved out of the whole opening, from the floor up to the
    arch's underside. Without it a hill reaching into a gate kept its dirt under the arch (the skirt cuts down to a buried
    block, not past it). along: 'x' when the arch spans x (a north or south gate), 'z' when it spans z."""
    for i in range(-half + 1, half):
        u = abs(i) / float(half)
        under = y0 + int(round(rise * math.sqrt(max(0.0, 1 - u * u))))
        for k in range(depth):
            for y in range(floor + 1, under):
                x, z = (c + i, at + k) if along == 'x' else (at + k, c + i)
                if t.get(x, y, z) is None:
                    t.set(x, y, z, 'air')


def clear_above(t, c, ring_r, floor, up=16):
    """Template air over everything that stands beyond the fight ring (walls, towers, statues, rubble), from each column's
    top up to ``up`` over the floor: on a hillside the land higher than a wall is carved off it. Without it the skirt's cut
    stopped a block above the buried wall (it never cuts into a build) and left grass caps on the wall's stumps."""
    tops = {}
    for (x, y, z), b in t.blocks.items():
        if b[0] != 'minecraft:air' and y > floor:
            tops[(x, z)] = max(tops.get((x, z), floor), y)
    for (x, z), top in tops.items():
        if math.hypot(x - c, z - c) <= ring_r:
            continue
        for y in range(top + 1, min(t.h, floor + up + 1)):
            if t.get(x, y, z) is None:
                t.set(x, y, z, 'air')


def clear_disc(t, c, edge, ring_r, floor, up=8):
    """Template air over the whole floor disc beyond the fight ring (every column within edge(x, z), the broken edge's gaps
    too), from the floor up to ``up`` over it, where nothing is set: on a hillside the land inside the ruin is carved down
    to its floor (the second tour still showed lumps of a hill's dirt standing in the ring wall's gaps)."""
    for x in range(t.w):
        for z in range(t.d):
            d = math.hypot(x - c, z - c)
            if d <= ring_r or d > edge(x, z):
                continue
            for y in range(floor + 1, min(t.h, floor + up + 1)):
                if t.get(x, y, z) is None:
                    t.set(x, y, z, 'air')


def envelope(t, margin=2, up=3, floor=0):
    """The building t in a carved niche: a copy widened by ``margin`` on both sides and at the back (not the front: its door
    socket stays on the front face, where the path or causeway meets it), with template air in every unset cell from over
    the floor up to ``up`` over its top. On open ground or over the lava sea it is air for air; where a building of a rigid
    ruin lands in rock (the magma shrine's netherrack shore) it stands in a niche instead of half buried."""
    n = Tpl(t.w + 2 * margin, t.h + up, t.d + margin)
    for (x, y, z), b in t.blocks.items():
        n.put(x + margin, y, z, b)
    for (x, y, z, tag) in t.entities:
        n.entities.append((x + margin, y, z, tag))
    n.floating_ok = {(x + margin, y, z) for (x, y, z) in t.floating_ok}
    n.open_water, n.over_void = t.open_water, t.over_void
    top = max(y for (x, y, z), b in t.blocks.items() if b[0] != 'minecraft:air')
    for x in range(n.w):
        for z in range(n.d):
            for y in range(floor + 1, min(n.h, top + up + 1)):
                if n.get(x, y, z) is None:
                    n.set(x, y, z, 'air')
    return n


def entry(t, final='minecraft:air'):
    """A building's door socket: front middle, y = 1."""
    t.jigsaw(t.w // 2, 1, 0, 'north_up', DOOR, PATH_END, 'minecraft:empty', final)


# ---------------------------------------------------------------------- the vault
SHAFT_RING = [(x, 1) for x in range(1, 6)] + [(5, z) for z in range(2, 6)] + [(x, 5) for x in range(4, 0, -1)] + \
    [(1, z) for z in range(4, 1, -1)]


def vault_stairs(wall, core, landing, stair, lantern, exit_pool):
    """A spiral shaft 7 x 7 x 17 (frost.vault_stairs): 16 steps round a pillar, down 16 blocks; the doorway at the bottom in
    its west wall. wall: palette of the shell, core: the pillar, landing: the top step's block, stair: stairs block,
    lantern(t, x, y, z): a light in a niche of the pillar."""
    t = Tpl(7, 17, 7)
    for x in range(7):
        for y in range(17):
            for z in range(7):
                pillar = 2 <= x <= 4 and 2 <= z <= 4
                t.set(x, y, z, core if pillar else S.mat(wall, x, y, z))
    for i, (x, z) in enumerate(SHAFT_RING):
        y = 16 - i
        for yy in range(y + 1, 17):
            t.set(x, yy, z, 'air')
        if i == 0:
            t.set(x, y, z, landing)
        else:
            t.stairs(x, y, z, stair, facing_to((x, z), SHAFT_RING[i - 1]))
    for z in (2, 3, 4):
        for y in (1, 2, 3):
            t.set(0, y, z, 'air')
    for (x, y, z) in ((2, 4, 3), (3, 8, 4), (4, 12, 3)):
        lantern(t, x, y, z)
    t.jigsaw(2, 16, 1, 'up_north', TOP, DOWN, 'minecraft:empty', 'minecraft:air')
    t.jigsaw(0, 1, 3, 'west_up', OUT, IN, exit_pool, 'minecraft:air')
    return t


def room(w, h, d, exits, floor, wall, ceiling, base=0):
    """A vault chamber w x d (walls included), its floor at y = base, its ceiling at y = h - 1; a complete shell (no
    structure void: dry under the sea or the lava). The entry in the north wall's middle; exits [(side, pool)] as
    doorways 3 wide and 3 high with their sockets. Layers under the floor (base > 0) are solid: a basin can be sunk there."""
    t = Tpl(w, h, d)
    for x in range(w):
        for z in range(d):
            for y in range(h):
                edge = x in (0, w - 1) or z in (0, d - 1)
                if y <= base:
                    t.set(x, y, z, S.mat(floor if y == base else wall, x, y, z))
                elif y == h - 1:
                    t.set(x, y, z, S.mat(wall, x, y, z) if edge else S.mat(ceiling, x, y, z))
                elif edge:
                    t.set(x, y, z, S.mat(wall, x, y, z))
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
            for y in (base + 1, base + 2, base + 3):
                t.set(x, y, z, 'air')
        return cells[1]
    x, z = door('north')
    t.jigsaw(x, base + 1, z, 'north_up', IN, OUT, 'minecraft:empty', 'minecraft:air')
    for side, pool in exits:
        x, z = door(side)
        t.jigsaw(x, base + 1, z, side + '_up', OUT, IN, pool, 'minecraft:air')
    return t


def cap(blocks, final):
    """The fallback for an exit nothing fits: a plug 3 x 4 of rubble."""
    t = Tpl(3, 4, 1)
    for x in range(3):
        for y in range(4):
            t.set(x, y, 0, blocks[(x + y) % len(blocks)])
    t.jigsaw(1, 1, 0, 'north_up', IN, OUT, 'minecraft:empty', final)
    return t


def veins(t, rnd, blocks, n=6):
    """Theme blocks breaking through a room's walls and floor (frost_veins): only on the shell, never inside."""
    for _ in range(n):
        x, z = rnd.randrange(t.w), rnd.randrange(t.d)
        for y in range(rnd.randint(1, 3)):
            if t.solid(x, y, z) and (x in (0, t.w - 1) or z in (0, t.d - 1) or y == 0):
                t.set(x, y, z, rnd.choice(blocks))


# ---------------------------------------------------------------------- statues
def statue(t, x, z, y0, facing, body, trim, accent, style, slab, staff):
    """shapes.statue with its own slab (the head's cap) and staff (a wall block): about 8 high on a 3 x 3 plinth two
    blocks high. Styles 'knight', 'priest', 'broken'; 'trident': a staff topped by three prongs (tide)."""
    fx, fz = STEP[facing]
    rx, rz = -fz, fx
    for i in (-1, 0, 1):
        for j in (-1, 0, 1):
            t.set(x + rx * i + fx * j, y0, z + rz * i + fz * j, trim)
            t.set(x + rx * i + fx * j, y0 + 1, z + rz * i + fz * j, trim)

    def at(side, fwd, y, name, **p):
        t.set(x + rx * side + fx * fwd, y0 + y, z + rz * side + fz * fwd, name, **p)

    if style == 'broken':
        at(-1, 0, 2, body), at(1, 0, 2, body), at(0, 0, 2, body), at(0, 0, 3, body), at(0, 0, 4, body)
        at(-1, 0, 4, body), at(1, 0, 4, body), at(-1, 0, 3, body)
        at(1, -1, 1, accent), at(2, 1, 0, trim), at(2, 1, 1, body)
        return
    for y in (2, 3):
        at(-1, 0, y, body)
        at(1, 0, y, body)
    for side in (-1, 0, 1):
        at(side, 0, 4, body)
    for y in (5, 6):
        for side in (-1, 0, 1):
            at(side, 0, y, body)
    at(0, 0, 5, trim)
    at(-2, 0, 6, body)
    at(2, 0, 6, body)
    at(0, 0, 7, accent)
    at(0, 0, 8, slab, type='bottom', waterlogged='false')
    if style == 'knight':
        at(-2, 0, 5, body)
        at(2, 0, 5, body)
        at(0, 1, 5, 'chain', axis='y', waterlogged='false')
        for y in (2, 3, 4):
            at(0, 1, y, accent)
        at(-1, 1, 5, body)
        at(1, 1, 5, body)
    else:
        at(2, 0, 5, body)
        top = 8
        for y in range(1, top):
            at(3, 0, y, staff)
        if style == 'trident':
            # three prongs: the middle one up the staff's line, the outer two on a cross bar
            at(3, 0, top, staff)
            at(3, 0, top + 1, staff)
            at(3, -1, top, staff)
            at(3, 1, top, staff)
            at(3, -1, top + 1, staff)
            at(3, 1, top + 1, staff)
        else:
            at(3, 0, top, accent)
        at(-2, 0, 7, body)
        at(-2, 0, 8, body)


# ---------------------------------------------------------------------- the core's geometry, shared by the three scripts
def pool_id(prefix, name):
    """A pool id of a ruin: celestialascent:<prefix><name> (prefix 'ruins/<key>/')."""
    return 'celestialascent:' + prefix + name


class Disc:
    """The core's round layout about its centre (c, c): distances, the fight floor's radius, the four avenues."""

    def __init__(self, c, fight):
        self.c, self.fight = c, fight

    def dist(self, x, z):
        return math.hypot(x - self.c, z - self.c)

    def on_avenue(self, x, z, half=2):
        """In one of the four paved avenues from the fight floor out through the gates."""
        return self.dist(x, z) > self.fight and (abs(x - self.c) <= half or abs(z - self.c) <= half)

    def lateral(self, x, z):
        """Distance from the middle of the avenue a cell lies on."""
        c = self.c
        return abs(x - c) if abs(x - c) <= abs(z - c) else abs(z - c)


def old_arena(t, built, old_c, c, floor):
    """An old one-piece shrine's arena (make_shrines: built = (builder, its floor layer), old_c its centre) block for block,
    its floor layer at template layer ``floor``, centred on (c, c); the layers under its floor are left out."""
    b, fy = built
    for (x, y, z), idx in b.blocks.items():
        if y < fy:
            continue
        e = b.palette[idx]
        t.set(x + c - old_c, y - fy + floor, z + c - old_c, e['Name'], **e.get('Properties', {}))


def niche(block, **props):
    """A light set into the stair shaft's pillar (vault_stairs' lantern argument): one block."""
    def put(t, x, y, z):
        t.set(x, y, z, block, **props)
    return put


def vault_room(floor, wall, ceiling):
    """room() with a ruin's vault materials: vroom(w, h, d, exits, base=0)."""
    def vroom(w, h, d, exits, base=0):
        return room(w, h, d, exits, floor, wall, ceiling, base=base)
    return vroom


# ---------------------------------------------------------------------- processor lists
def piers(pillar, deck, max_depth=24, spacing=4, layer=0):
    """celestialascent:piers (ruins.PierProcessor): piers under a terrain matching path where it crosses water."""
    return {'processor_type': 'celestialascent:piers', 'pillar': pillar, 'deck': deck, 'max_depth': max_depth, 'spacing': spacing,
            'layer': layer}


def write_lists(D, prefix, **lists):
    """Writes a ruin's processor lists (core, ruin, path or causeway, vault, ...) as worldgen/processor_list/<prefix><name>."""
    for name, procs in lists.items():
        D.processor_list(prefix + name, procs)
