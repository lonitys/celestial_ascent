"""The ruined capital of the Lost Ender Empire as a ruin complex (Ruins 2.0, R-2b; spec
docs/superpowers/specs/2026-11-29-ruins-2-design.md, RUIN-GUIDE "More than one arena" and "The End and the void").

Layout (top view, north up; the core is 103 x 103, centred on the Throne pylon, its ground an irregular disc of radius
38..44 that runs out to the template's edge along the three avenues; its floor is layer 6, an end stone keel under it
tapering from 6 deep to 2 at its rim, so an edge over the void is a broken-off lip, never a hanging sheet):
  * the Sentinel's plaza (the main arena): the Pylon of the Throne on a dais in the middle, a fight floor of radius 11.5
    (an inlaid mosaic), a fight ring to 15.5 with nothing over one block high (its pylons rise 9 out: 9 + 4 and room);
  * the throne hall (the Ender Colossus's arena), north of the plaza and part of the core: a roofless hall, interior
    31 x 31, walls 9 to 13 high with deep breaches, the Empty Throne on its dais in the middle facing the gate, the ring
    of portal frames where the Colossus climbs out (7 blocks before the throne), its fight ring to 14.5 (its pillars rise
    10 out: 10 + 4), its gate sealed by the Imperial Barrier until the Pylon of the Throne is restored (that pylon's
    restore clears barriers within 48 blocks: the gate is 16 from it); the site search requires ground under all of it
    (the structure's solid_zones);
  * the city quarter round both: three avenues (east, west, south) out to the template's edge; the Pylons of Craft and
    Trade on raised plazas west and east, each with a clear ring of 11.5 for its Sentinel's pylons (arenas too); the forge
    ruin and the market stalls beyond those rings; purpur towers (standing and fallen), ruined houses, guard statues at the
    avenues' mouths, shulker-box rubble and chorus;
  * outer pieces: broken bridges off the avenues' ends (the only pieces beyond the island's land: RUIN-GUIDE "The End and
    the void"; rigid, no foundation, over_void);
  * the vault: from the treasury (south-west) a ladder drops into the treasury gate (the sigil tablet), a spiral stair
    goes down 13 blocks, then an antechamber and up to three chambers run north under the city.

Two arenas share the core (capital.CapitalSite: the plaza's measured from the Pylon of the Throne, the hall's from the
Empty Throne); everything else stays within 56 blocks of the core's middle (the star gate's exclusion zone, RUIN-GUIDE
"Overlap and spacing"). Run: python tools/ruins/capital.py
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
from tpl import NS, Tpl, STEP  # noqa: E402

SID = 'ruined_capital'
P = 'ruins/capital/'
LOOT = NS + ':chests/ruins/capital_vault'
BIOMES = ['minecraft:end_highlands', 'minecraft:end_midlands']

# ---------------------------------------------------------------------- materials
BRICK = S.mix(('end_stone_bricks', 10), ('purpur_block', 2))
PURPUR = S.mix(('purpur_block', 10), ('purpur_pillar', 1))
STREET = S.mix(('end_stone_bricks', 23), ('purpur_block', 2))
PAVING = S.mix(('end_stone_bricks', 23), ('purpur_block', 1), ('purpur_pillar', 1))
EDGE = S.mix(('end_stone_bricks', 6), ('end_stone', 6), ('purpur_block', 1))
RUBBLE = S.mix(('purpur_block', 5), ('end_stone_bricks', 4), ('purpur_pillar', 2), ('obsidian', 1))
VAULT_FLOOR = S.mix(('purpur_block', 6), ('end_stone_bricks', 4), ('obsidian', 1))
VAULT_WALL = S.mix(('end_stone_bricks', 8), ('purpur_block', 4), ('obsidian', 1))

GATE, BRIDGE = 'ruin/gate', 'ruin/bridge'
DOWN, TOP, OUT, IN = 'ruin/vault_down', 'ruin/vault_top', 'ruin/vault_out', 'ruin/vault_in'


def pool_id(name):
    return NS + ':' + P + name


# ====================================================================== the core
W = 103         # the core template is W x W, centred on the Pylon of the Throne
C = 51
G = 6           # ground_level: the floor's layer; the keel under it
SH = 24         # the height of the part over the floor (built as a template of its own, then stamped on the keel)
H = G + SH
FIGHT_S, RING_S = 11.5, 15.5    # the Sentinel's plaza: fight floor and fight ring (nothing over 1 high in the ring)
TX, TZ = C, C - 33              # the Empty Throne, in the middle of the hall's interior
HALL = 15                       # the hall's interior: |dx|, |dz| <= HALL round the throne
FIGHT_T, RING_T = 13.5, 14.5    # the throne hall's fight floor and ring (its walls stand beyond)
HX0, HX1, HZ0, HZ1 = TX - HALL, TX + HALL, TZ - HALL, TZ + HALL   # interior 36..66 x 3..33
GATE_X = (C - 3, C + 3)         # the hall's gate in its front wall (z = HZ1 + 1 .. HZ1 + 2)
CRAFT, TRADE = (C - 28, C + 11), (C + 28, C + 11)
PYLON_FIGHT, PYLON_RING = 4.5, 11.5   # the craft and trade plazas' fight floor and clear ring (their Sentinels' pylons)
TREASURY = (C - 15, C + 31)     # the vault's entrance (south-west)
# The hall (walls and buttresses), in the core's frame: the site search wants ground under all of it (solid_zones).
HALL_ZONE = {'x0': HX0 - 4 - C, 'z0': HZ0 - 2 - C, 'x1': HX1 + 4 - C, 'z1': HZ1 + 2 - C}


def dp(x, z):
    return math.hypot(x - C, z - C)


def on_avenue(x, z, half=2):
    """In one of the three avenues (east, west, south) from the plaza's ring out to the template's edge."""
    if dp(x, z) <= RING_S + 0.5:
        return False
    return (abs(z - C) <= half and (x > C + RING_S or x < C - RING_S)) or (abs(x - C) <= half and z > C + RING_S)


def in_hall(x, z, pad=0):
    """Inside the throne hall's walls (pad: and that far round them)."""
    return HX0 - 2 - pad <= x <= HX1 + 2 + pad and HZ0 - 2 - pad <= z <= HZ1 + 2 + pad


def in_pylon_ring(x, z, pad=0):
    """Within the clear ring of the Pylon of Craft or Trade (nothing over a block high: its Sentinel's pylons rise there)."""
    return any(math.hypot(x - px, z - pz) <= PYLON_RING + pad for (px, pz) in (CRAFT, TRADE))


class Lots:
    """Columns taken by what stands in the core, so buildings never overlap each other, the arenas or the avenues."""

    def __init__(self):
        self.taken = set()

    def free(self, x0, z0, x1, z1, pad=1):
        for x in range(x0 - pad, x1 + pad + 1):
            for z in range(z0 - pad, z1 + pad + 1):
                if (x, z) in self.taken or not (2 <= x < W - 2 and 2 <= z < W - 2):
                    return False
                if dp(x, z) <= RING_S + 1.5 or on_avenue(x, z, 3) or in_hall(x, z, 1) or in_pylon_ring(x, z, 1):
                    return False
        return True

    def take(self, x0, z0, x1, z1):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                self.taken.add((x, z))


# ---------------------------------------------------------------------- small pieces of the city
def end_rod(t, x, y, z, facing='up'):
    t.set(x, y, z, 'end_rod', facing=facing)


def shulker(t, x, y, z, rnd=None, color='purple'):
    t.set(x, y, z, color + '_shulker_box', facing=rnd.choice(('up', 'north', 'east', 'south', 'west')) if rnd else 'up')


def chorus(t, x, z, y0, rnd, height=None):
    """A small chorus plant on end stone at (x, y0 - 1, z): a stalk, a branch or two, dead flowers (age 5: they never grow
    into the paths). Its connections are worked out from its neighbours (template placement makes no shape updates)."""
    t.set(x, y0 - 1, z, 'end_stone')
    h = height or rnd.randint(2, 4)
    cells = [(x, y0 + k, z) for k in range(h)]
    flowers = [(x, y0 + h, z)]
    for _ in range(rnd.randint(0, 2)):
        bx, bz = rnd.choice(((1, 0), (-1, 0), (0, 1), (0, -1)))
        by = y0 + rnd.randint(1, max(1, h - 1))
        if (x + bx, by, z + bz) in cells or not t.empty(x + bx, by, z + bz) or not t.empty(x + bx, by - 1, z + bz):
            continue
        up = rnd.randint(1, 2)
        branch = [(x + bx, by + k, z + bz) for k in range(up)]
        if any(not t.empty(*c) for c in branch) or not t.empty(x + bx, by + up, z + bz):
            continue
        cells += branch
        flowers.append((x + bx, by + up, z + bz))
    if any(not t.empty(*c) for c in cells + flowers):
        t.clear(x, y0 - 1, z)
        return
    for c in cells:
        t.set(c[0], c[1], c[2], 'chorus_plant')
    for f in flowers:
        t.set(f[0], f[1], f[2], 'chorus_flower', age=5)
    plants = set(cells)
    for (cx, cy, cz) in cells:
        props = {}
        for d, (dx, dy, dz) in (('north', (0, 0, -1)), ('south', (0, 0, 1)), ('east', (1, 0, 0)), ('west', (-1, 0, 0)),
                                ('up', (0, 1, 0)), ('down', (0, -1, 0))):
            n = t.get(cx + dx, cy + dy, cz + dz)
            on = n in ('minecraft:chorus_plant', 'minecraft:chorus_flower') or (d == 'down' and n == 'minecraft:end_stone')
            props[d] = 'true' if on else 'false'
        t.set(cx, cy, cz, 'chorus_plant', **props)
    return plants


def rubble(t, cx, cz, radius, rnd, density=0.4, keep=lambda x, z: True, max_h=1, shulkers=0.08):
    """Low purpur rubble: blocks, slabs, fallen stairs and now and then a shulker box."""
    for x in range(cx - radius, cx + radius + 1):
        for z in range(cz - radius, cz + radius + 1):
            if math.hypot(x - cx, z - cz) > radius or not keep(x, z) or rnd.random() > density or not t.empty(x, 1, z):
                continue
            if t.empty(x, 0, z):
                t.set(x, 0, z, S.mat(STREET, x, 0, z))
            r = rnd.random()
            if r < shulkers:
                shulker(t, x, 1, z, rnd)
            elif r < 0.45:
                t.slab(x, 1, z, rnd.choice(('purpur_slab', 'end_stone_brick_slab')))
            elif r < 0.7:
                t.stairs(x, 1, z, rnd.choice(('purpur_stairs', 'end_stone_brick_stairs')), rnd.choice(('north', 'south', 'east', 'west')))
            else:
                t.set(x, 1, z, S.mat(RUBBLE, x, 1, z))
                if max_h > 1 and rnd.random() < 0.3 and t.empty(x, 2, z):
                    t.slab(x, 2, z, 'purpur_slab')


def tower(t, cx, cz, half, height, rnd, door='south', broken=0, windows=True, crown=True):
    """An ender-city tower: purpur walls, purpur pillar corners, an end stone brick base course, magenta windows and a
    crown of end rods; its top broken by up to ``broken`` blocks (gravity-safe: whole columns, from the top)."""
    x0, x1, z0, z1 = cx - half, cx + half, cz - half, cz + half
    nz = S.Noise1D(rnd.randrange(1 << 30), scale=2.2)
    tops = {}
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            edge = x in (x0, x1) or z in (z0, z1)
            corner = x in (x0, x1) and z in (z0, z1)
            t.set(x, 0, z, 'end_stone_bricks' if edge else 'purpur_block')
            if not edge:
                for y in range(1, height):
                    t.set(x, y, z, 'air')
                continue
            h = height - (int(nz(x * 1.9 + z * 2.7) * broken * 2) if broken and not corner else 0)
            if corner and broken:
                h = height - rnd.randint(0, broken)
            tops[(x, z)] = h
            for y in range(1, h):
                name = 'purpur_pillar' if corner else ('end_stone_bricks' if y == 1 else ('purpur_slab' if False else S.mat(PURPUR, x, y, z)))
                t.set(x, y, z, name)
    # windows: two-high slits of magenta glass in each wall's middle, every 5 levels
    if windows:
        for y0 in range(3, height - 2, 5):
            for (x, z) in ((cx, z0), (cx, z1), (x0, cz), (x1, cz)):
                if tops.get((x, z), 0) > y0 + 2:
                    t.set(x, y0, z, 'magenta_stained_glass_pane')
                    t.set(x, y0 + 1, z, 'magenta_stained_glass_pane')
    # the doorway
    dx, dz = STEP[door]
    x, z = (cx, z1 if door == 'south' else z0) if dz else (x1 if door == 'east' else x0, cz)
    for y in (1, 2, 3):
        if tops.get((x, z), 0) > y:
            t.set(x, y, z, 'air')
    if tops.get((x, z), 0) > 4:
        t.set(x, 4, z, 'purpur_pillar')
    # the crown: end rods on the corners that still stand to the full height
    if crown:
        for (x, z), h in tops.items():
            if x in (x0, x1) and z in (z0, z1) and h == height:
                end_rod(t, x, h, z)
    t.set(cx, 1, cz, 'end_rod', facing='up')
    return tops


def fallen_tower(t, cx, cz, half, rnd, toward, length, keep):
    """A tower's stump (2-4 high) and its upper part lying broken on the ground toward ``toward``: a line of purpur pillars
    on their sides, blocks and shulker boxes."""
    tower(t, cx, cz, half, rnd.randint(3, 5), rnd, door=rnd.choice(('north', 'south', 'east', 'west')), broken=1, windows=False, crown=False)
    dx, dz = STEP[toward]
    axis = 'x' if dx else 'z'
    for k in range(half + 2, half + 2 + length):
        for s in (-1, 1):
            x, z = cx + dx * k + (s if dz else 0), cz + dz * k + (s if dx else 0)
            if not keep(x, z) or not t.empty(x, 1, z) or rnd.random() < 0.25:
                continue
            if t.empty(x, 0, z):
                t.set(x, 0, z, S.mat(STREET, x, 0, z))
            t.set(x, 1, z, 'purpur_pillar', axis=axis)
        x, z = cx + dx * k, cz + dz * k
        if keep(x, z) and t.empty(x, 1, z):
            if t.empty(x, 0, z):
                t.set(x, 0, z, S.mat(STREET, x, 0, z))
            t.set(x, 1, z, S.mat(PURPUR, x, 1, z))
            if rnd.random() < 0.5 and t.empty(x, 2, z):
                t.set(x, 2, z, 'purpur_block' if rnd.random() < 0.7 else 'magenta_stained_glass')
    rubble(t, cx + dx * (half + 2 + length // 2), cz + dz * (half + 2 + length // 2), 3, rnd, density=0.35, keep=keep, shulkers=0.15)


def house(t, x0, z0, w, d, rnd, door='south', height=None, roof=True):
    """A ruined house of the quarter: end stone brick walls on purpur pillar corners, magenta windows, a purpur floor and
    a flat purpur roof that has partly fallen in."""
    x1, z1 = x0 + w - 1, z0 + d - 1
    h = height or rnd.randint(4, 6)
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            edge = x in (x0, x1) or z in (z0, z1)
            corner = x in (x0, x1) and z in (z0, z1)
            t.set(x, 0, z, 'end_stone_bricks' if edge else S.mat(PURPUR, x, 0, z))
            for y in range(1, h + 1):
                if corner:
                    t.set(x, y, z, 'purpur_pillar')
                elif edge:
                    t.set(x, y, z, 'end_stone_bricks' if y < h else 'purpur_block')
                else:
                    t.set(x, y, z, 'air')
            if roof and not edge:
                t.slab(x, h + 1, z, 'purpur_slab')
            if roof and edge:
                t.slab(x, h + 1, z, 'purpur_slab')
    # windows
    for y in (2, 3):
        for x in range(x0 + 2, x1 - 1, 3):
            for z in (z0, z1):
                t.set(x, y, z, 'magenta_stained_glass_pane')
        for z in range(z0 + 2, z1 - 1, 3):
            for x in (x0, x1):
                t.set(x, y, z, 'magenta_stained_glass_pane')
    # the door
    mx, mz = (x0 + x1) // 2, (z0 + z1) // 2
    dx, dz = STEP[door]
    x, z = (mx, z1 if door == 'south' else z0) if dz else (x1 if door == 'east' else x0, mz)
    for y in (1, 2, 3):
        t.set(x, y, z, 'air')
    t.set(x, 0, z, 'purpur_block')
    end_rod(t, mx, 1, mz)
    if rnd.random() < 0.6:
        shulker(t, x0 + 1, 1, z0 + 1, rnd)
    # decay: the roof falls in, the walls lose their tops (gravity-safe), then whatever hangs is pruned
    S.crumble(t, x0, z0, x1, z1, 1, rnd, chance=0.45, depth=3)


def statue(t, x, z, facing, style, rnd):
    """An imperial guard: a robed figure of purpur on a plinth of end stone bricks, an end rod spear, a dragon's head for a
    helm; 'broken' has lost its upper half (its head lies beside the plinth)."""
    fx, fz = STEP[facing]
    rx, rz = -fz, fx

    def at(side, fwd, y, name, **p):
        t.set(x + rx * side + fx * fwd, y, z + rz * side + fz * fwd, name, **p)
    for i in (-1, 0, 1):
        for j in (-1, 0, 1):
            at(i, j, 0, 'end_stone_bricks')
            at(i, j, 1, 'end_stone_bricks' if (i, j) != (0, 0) else 'purpur_pillar')
    rot = {'south': 0, 'west': 4, 'north': 8, 'east': 12}[facing]
    for y in (2, 3):
        at(-1, 0, y, 'purpur_pillar')
        at(1, 0, y, 'purpur_pillar')
    at(0, 0, 2, 'purpur_block')
    at(0, 0, 3, 'purpur_block')
    if style == 'broken':
        at(0, 0, 4, 'purpur_block')
        at(-1, 0, 4, 'purpur_stairs', facing=facing, half='bottom', shape='straight', waterlogged='false')
        side_x, side_z = x + rx * 2 + fx * 1, z + rz * 2 + fz * 1
        t.set(side_x, 0, side_z, 'end_stone_bricks')
        t.set(side_x, 1, side_z, 'dragon_head', rotation=(rot + 3) % 16)
        return
    for y in (4, 5, 6):
        for side in (-1, 0, 1):
            at(side, 0, y, 'purpur_block')
    at(-2, 0, 6, 'purpur_block')
    at(2, 0, 6, 'purpur_block')
    at(0, 1, 5, 'end_stone_bricks')  # the clasp of the robe
    at(0, 0, 7, 'dragon_head', rotation=rot)
    if style == 'spear':
        # an end rod spear held before its right arm, standing on the plinth's front corner
        at(-2, 0, 5, 'purpur_block')
        at(-2, 1, 0, 'end_stone_bricks')
        at(-2, 1, 1, 'end_stone_bricks')
        for y in range(2, 9):
            at(-2, 1, y, 'end_rod', facing='up')
    else:  # 'orb': both hands round a crying obsidian orb before its chest
        at(-2, 0, 5, 'purpur_block')
        at(2, 0, 5, 'purpur_block')
        at(0, 1, 4, 'crying_obsidian')
        at(-1, 1, 4, 'purpur_stairs', facing=STEP_FACING[(rx, rz)], half='bottom', shape='straight', waterlogged='false')
        at(1, 1, 4, 'purpur_stairs', facing=STEP_FACING[(-rx, -rz)], half='bottom', shape='straight', waterlogged='false')


STEP_FACING = {(1, 0): 'east', (-1, 0): 'west', (0, 1): 'south', (0, -1): 'north'}


def pylon_plaza(t, px, pz, kind, rnd, pedestal=False):
    """A pylon's plaza as in the old capital: a 9 x 9 base, a raised 7 x 7 floor of obsidian in a purpur rim, the
    Imperial Pylon in its middle, purpur pillars with end rods at its corners."""
    for x in range(px - 4, px + 5):
        for z in range(pz - 4, pz + 5):
            edge = abs(x - px) == 4 or abs(z - pz) == 4
            t.set(x, 0, z, 'purpur_block' if edge else 'end_stone_bricks')
            if abs(x - px) <= 3 and abs(z - pz) <= 3:
                rim = abs(x - px) == 3 or abs(z - pz) == 3
                t.set(x, 1, z, 'purpur_block' if rim else 'obsidian')
                for y in range(2, 5):
                    t.set(x, y, z, 'air')
    t.set(px, 2, pz, NS + ':imperial_pylon', kind=kind, restored='false')
    for (cx, cz) in ((px - 3, pz - 3), (px + 3, pz - 3), (px - 3, pz + 3), (px + 3, pz + 3)):
        h = rnd.randint(2, 5)
        for y in range(2, 2 + h):
            t.set(cx, y, cz, 'purpur_pillar')
        if rnd.random() < 0.75:
            end_rod(t, cx, 2 + h, cz)
    if pedestal:
        t.set(px + 2, 2, pz - 2, NS + ':relic_pedestal', facing='north')


# ---------------------------------------------------------------------- the two arenas
def plaza(t, rnd):
    """The Sentinel's plaza round the Pylon of the Throne: a dais 5 x 5, an inlaid mosaic floor to 11.5, the fight ring to
    15.5 paved and strewn with low rubble (one block high at most), a purpur curb round it."""
    for x in range(W):
        for z in range(W):
            d = dp(x, z)
            if d > RING_S + 1.0:
                continue
            a = math.degrees(math.atan2(z - C, x - C)) % 360
            spoke = min(abs((a - k * 45 + 180) % 360 - 180) for k in range(8)) * math.pi / 180 * d < 0.7
            if d <= 3.5:
                name = 'obsidian'
            elif d <= 4.5:
                name = 'purpur_block'
            elif d <= 5.5:
                name = 'crying_obsidian' if int(a) % 30 < 4 else 'obsidian'
            elif d <= FIGHT_S - 1:
                name = 'purpur_pillar' if spoke else ('purpur_block' if int(d) == 8 else 'end_stone_bricks')
            elif d <= FIGHT_S:
                name = 'purpur_block'
            elif d <= RING_S:
                name = S.mat(PAVING, x, 0, z)
            else:
                name = 'purpur_block'
            t.set(x, 0, z, name)
            if d <= RING_S:
                for y in range(1, AIR_ARENA + 1):
                    t.set(x, y, z, 'air')
    # the dais and its four obelisks
    for x in range(C - 2, C + 3):
        for z in range(C - 2, C + 3):
            t.set(x, 1, z, 'purpur_block' if abs(x - C) == 2 or abs(z - C) == 2 else 'obsidian')
    t.set(C, 2, C, NS + ':imperial_pylon', kind='throne', restored='false')
    for (x, z) in ((C - 2, C - 2), (C + 2, C - 2), (C - 2, C + 2), (C + 2, C + 2)):
        for y in (2, 3):
            t.set(x, y, z, 'purpur_pillar')
        end_rod(t, x, 4, z)
    # the ring's low details: rubble, shulker boxes, fallen end rods, stumps; never on the avenues
    for i in range(20):
        a = rnd.uniform(0, 360)
        r = rnd.uniform(FIGHT_S + 1.2, RING_S - 0.6)
        x, z = round(C + math.cos(math.radians(a)) * r), round(C + math.sin(math.radians(a)) * r)
        if not t.empty(x, 1, z) or abs(x - C) <= 3 or abs(z - C) <= 3:
            continue
        k = rnd.random()
        if k < 0.3:
            t.slab(x, 1, z, rnd.choice(('purpur_slab', 'end_stone_brick_slab')))
        elif k < 0.45:
            shulker(t, x, 1, z, rnd)
        elif k < 0.6:
            t.set(x, 1, z, 'end_rod', facing=rnd.choice(('north', 'east', 'south', 'west')))
        elif k < 0.8:
            t.stairs(x, 1, z, 'purpur_stairs', rnd.choice(('north', 'east', 'south', 'west')))
        else:
            t.set(x, 1, z, rnd.choice(('purpur_block', 'purpur_pillar', 'end_stone_bricks')))


def throne_hall(t, rnd, variant):
    """The throne hall, north of the plaza: walls of purpur over end stone brick (an outer skin), 2 thick, 9 to 13 high and
    broken, with two or three deep breaches in the side and back walls (the front with its gate stays whole to 9); corner
    piers and pilasters; no roof over the fight floor (broken ribs from the piers only, over its headroom); the Empty
    Throne on its dais in the middle facing the gate; the ring of portal frames where the Colossus climbs out; the gate
    sealed by the Imperial Barrier."""
    xa, xb, za, zb = HX0 - 2, HX1 + 2, HZ0 - 2, HZ1 + 2
    hn = S.Noise1D(rnd.randrange(1 << 30), scale=3.0)
    # floor: the old capital's checker of purpur and obsidian, a magenta carpet aisle to the throne
    for x in range(xa, xb + 1):
        for z in range(za, zb + 1):
            inner = HX0 <= x <= HX1 and HZ0 <= z <= HZ1
            if inner:
                t.set(x, 0, z, 'purpur_block' if (x + z) % 2 else 'obsidian')
                for y in range(1, AIR_ARENA + 1):
                    t.set(x, y, z, 'air')
            else:
                t.set(x, 0, z, 'obsidian')
    # walls: inner course purpur, outer end stone bricks; the top broken between 9 and 13 (14 at the corners); breaches
    breaches = [((HX0 - 1, TZ - 5), 'x'), ((HX1 + 1, TZ + 4), 'x'), ((TX + 6, HZ0 - 1), 'z')][:2 + variant % 2] if variant != 1 else \
        [((HX1 + 1, TZ - 7), 'x'), ((TX - 7, HZ0 - 1), 'z'), ((HX0 - 1, TZ + 6), 'x')]
    tops = {}
    for x in range(xa, xb + 1):
        for z in range(za, zb + 1):
            if HX0 <= x <= HX1 and HZ0 <= z <= HZ1:
                continue
            outer = x in (xa, xb) or z in (za, zb)
            corner = (x <= HX0 - 1 or x >= HX1 + 1) and (z <= HZ0 - 1 or z >= HZ1 + 1)
            u = (x - xa) + (z - za) * 1.37
            h = 14 if corner else int(9 + hn(u) * 4.9)
            front = z >= HZ1 + 1
            if not front and not corner:
                for (bx, bz), axis in breaches:
                    along = abs(z - bz) if axis == 'x' else abs(x - bx)
                    near = abs(x - bx) <= 1 if axis == 'x' else abs(z - bz) <= 1
                    if near and along <= 3:
                        h = min(h, 4 + along)  # a breach: down to 4, its sides stepping up
            tops[(x, z)] = h
            for y in range(1, h + 1):
                if y == 1:
                    name = 'obsidian'
                elif outer:
                    name = 'end_stone_bricks' if y % 6 else 'purpur_block'
                else:
                    name = 'purpur_block' if y % 6 else 'purpur_pillar'
                t.set(x, y, z, name)
    # windows of magenta glass in the inner and outer course, every 4 along the side and back walls
    for k in range(-12, 13, 4):
        for y in (6, 7):
            for (x, z) in ((xa, TZ + k), (xa + 1, TZ + k), (xb, TZ + k), (xb - 1, TZ + k), (TX + k, za), (TX + k, za + 1)):
                if tops.get((x, z), 0) > y + 1:
                    t.set(x, y, z, 'magenta_stained_glass_pane')
    # pilasters on the inner face (beyond the ring), purpur pillars to the wall's top, an end rod on each that stands high
    for k in range(-12, 13, 4):
        for (x, z) in ((HX0, TZ + k), (HX1, TZ + k), (TX + k, HZ0)):
            if abs(x - TX) <= 1 and z == HZ0:
                continue
            top = tops.get((x + (1 if x == HX1 else -1 if x == HX0 else 0), z + (-1 if z == HZ0 else 0)), 9)
            if top < 9:
                continue  # in a breach
            for y in range(1, top + 1):
                t.set(x, y, z, 'purpur_pillar')
            if top >= 11:
                end_rod(t, x, top + 1, z)
    # corner piers inside, 2 x 2, rising to 16 under end rods, a broken rib from each (over the headroom of 14), soul
    # lanterns on chains from the ribs' ends (all beyond the fight ring)
    for sx in (-1, 1):
        for sz in (-1, 1):
            cx, cz = TX + sx * 14, TZ + sz * 14
            for x in (cx, cx + sx):
                for z in (cz, cz + sz):
                    for y in range(1, 17):
                        t.set(x, y, z, 'purpur_pillar' if (x, z) == (cx, cz) else 'purpur_block')
            end_rod(t, cx, 17, cz)
            # (a staircase of cells joined face to face, toward the middle in x and z by turns)
            reach = rnd.randint(2, 4) if variant != 1 else rnd.randint(1, 3)
            x, z = cx - sx, cz
            for k in range(reach):
                t.set(x, 15, z, 'purpur_block')
                if k % 2 == 0:
                    t.slab(x, 16, z, 'purpur_slab')
                if k < reach - 1:
                    if k % 2 == 0:
                        z -= sz
                    else:
                        x -= sx
            if variant == 0:
                t.chain(x, 14, z)
                t.lantern(x, 13, z, hanging=True)
    # the gate: 7 wide, 8 high, in the front wall; the Imperial Barrier fills it (inner course), an arch over it
    for x in range(GATE_X[0], GATE_X[1] + 1):
        for y in range(1, 9):
            t.set(x, y, HZ1 + 1, NS + ':imperial_barrier')
            t.set(x, y, HZ1 + 2, 'air')
        t.set(x, 0, HZ1 + 1, 'obsidian')
        t.set(x, 0, HZ1 + 2, 'purpur_block')
    for x in range(GATE_X[0] - 1, GATE_X[1] + 2):
        for y in range(9, 13):
            for z in (HZ1 + 1, HZ1 + 2):
                if y <= tops.get((x, z), 0) + 3:
                    t.set(x, y, z, 'purpur_block' if y != 11 else 'purpur_pillar')
    t.set(TX, 13, HZ1 + 2, 'dragon_wall_head', facing='south')
    for x in (GATE_X[0] - 1, GATE_X[1] + 1):
        for y in range(1, 13):
            t.set(x, y, HZ1 + 2, 'purpur_pillar')
            t.set(x, y, HZ1 + 1, 'purpur_pillar')
    # the throne: on a 5 x 5 dais of obsidian with steps before it, its high back of purpur pillars and end rods
    for x in range(TX - 2, TX + 3):
        for z in range(TZ - 2, TZ + 3):
            t.set(x, 1, z, 'purpur_block' if abs(x - TX) == 2 or abs(z - TZ) == 2 else 'obsidian')
    for x in range(TX - 1, TX + 2):
        t.stairs(x, 1, TZ + 3, 'purpur_stairs', 'north')
    t.set(TX, 2, TZ, NS + ':empty_throne', facing='south')
    for x in range(TX - 2, TX + 3):
        h = 6 if abs(x - TX) == 2 else (5 if abs(x - TX) == 1 else 7)
        for y in range(2, h + 1):
            t.set(x, y, TZ - 3, 'purpur_pillar' if abs(x - TX) != 1 else 'purpur_block')
        t.set(x, 1, TZ - 3, 'obsidian')
        if abs(x - TX) != 1:
            end_rod(t, x, h + 1, TZ - 3)
    t.set(TX, 6, TZ - 2, 'dragon_wall_head', facing='south')
    # the portal ring 7 blocks before the throne, inlaid in the floor: a star of obsidian (two squares 45 degrees apart),
    # its rim of crying obsidian, twelve End portal frames round it (half of them with their eyes)
    sx_, sz_ = TX, TZ + 7
    for dx in range(-4, 5):
        for dz in range(-4, 5):
            x, z = sx_ + dx, sz_ + dz
            star = max(abs(dx), abs(dz)) <= 2 or abs(dx) + abs(dz) <= 3
            rim = not star and (max(abs(dx), abs(dz)) <= 3 and abs(dx) + abs(dz) <= 4)
            if star:
                t.set(x, 0, z, 'obsidian')
            elif rim:
                t.set(x, 0, z, 'crying_obsidian')
    for k in range(12):
        a = math.radians(k * 30 + 15)
        x, z = round(sx_ + math.cos(a) * 3.6), round(sz_ + math.sin(a) * 3.6)
        f = STEP_FACING[(0, 1) if z < sz_ - 1 else (0, -1) if z > sz_ + 1 else (1, 0) if x < sx_ else (-1, 0)]
        t.set(x, 0, z, 'end_portal_frame', facing=f, eye='true' if k % 2 == 0 else 'false')
    # a magenta carpet from the gate to the steps
    for z in range(TZ + 4, HZ1 + 1):
        if t.get(TX, 0, z) in ('minecraft:purpur_block', 'minecraft:obsidian'):
            t.set(TX, 1, z, 'magenta_carpet')
    # buttresses outside the side walls, every 6 (where the wall stands whole)
    for k in range(-12, 13, 6):
        for (x, z, ox, oz) in ((xa - 1, TZ + k, -1, 0), (xb + 1, TZ + k, 1, 0)):
            if tops.get((x - ox, z), 0) < 9:
                continue
            for j in range(2):
                bx, bz = x + ox * j, z + oz * j
                for y in range(0, 8 - j * 3):
                    t.set(bx, y, bz, 'end_stone_bricks' if y else 'obsidian')
                t.stairs(bx, 8 - j * 3, bz, 'end_stone_brick_stairs', {(-1, 0): 'east', (1, 0): 'west'}[(ox, oz)])
    return tops


# ---------------------------------------------------------------------- the city quarter
def avenues(t, rnd):
    """The avenues out to the template's edge: end stone bricks between purpur kerbs, a few slabs missing."""
    for x in range(W):
        for z in range(W):
            if not on_avenue(x, z):
                continue
            lat = abs(z - C) if abs(z - C) <= 2 and (x > C + RING_S or x < C - RING_S) else abs(x - C)
            t.set(x, 0, z, 'purpur_block' if lat == 2 else S.mat(STREET, x, 0, z))


def city(t, rnd, variant, lots):
    """The buildings round the plaza and the hall: pylon plazas, the forge, the market, the treasury, towers, houses,
    statues, rubble and chorus. Each variant places them a little differently."""
    keep_out = lambda x, z: dp(x, z) > RING_S + 1.5 and not on_avenue(x, z, 2) and not in_hall(x, z) and not in_pylon_ring(x, z, 1)
    # the pylons of craft and trade
    for (px, pz), kind in ((CRAFT, 'craft'), (TRADE, 'trade')):
        pylon_plaza(t, px, pz, kind, rnd, pedestal=(kind == 'trade'))
        lots.take(px - 4, pz - 4, px + 4, pz + 4)
    # the forge north-west of the Pylon of Craft (beyond its ring): a hall with a great chimney, anvils and a cold hearth
    fx, fz = C - 36, C - 10
    house(t, fx - 4, fz - 3, 9, 7, rnd, door='north', height=5, roof=False)
    for y in range(1, 11 if variant != 2 else 7):
        for (x, z) in ((fx + 2, fz + 1), (fx + 3, fz + 1), (fx + 2, fz + 2), (fx + 3, fz + 2)):
            t.set(x, y, z, 'end_stone_bricks' if y % 4 else 'purpur_block')
    t.set(fx - 1, 1, fz + 1, 'damaged_anvil', facing='east')
    t.set(fx, 1, fz - 1, 'chipped_anvil', facing='north')
    t.set(fx + 1, 1, fz + 2, 'blast_furnace', facing='west', lit='false')
    t.set(fx - 2, 1, fz - 1, 'soul_campfire', lit='false', facing='north', signal_fire='false', waterlogged='false')
    lots.take(fx - 4, fz - 3, fx + 4, fz + 3)
    # the market round the Pylon of Trade (beyond its ring): stalls of purpur slabs on pillars, shulker boxes as their wares
    for (sx, sz) in ((C + 36, C - 9), (C + 41, C + 18), (C + 30, C + 27)):
        if not lots.free(sx - 1, sz - 1, sx + 2, sz + 2, pad=0):
            continue
        for x in (sx - 1, sx + 2):
            for z in (sz - 1, sz + 2):
                t.set(x, 0, z, 'end_stone_bricks')
                for y in (1, 2):
                    t.set(x, y, z, 'purpur_pillar')
        for x in range(sx - 1, sx + 3):
            for z in range(sz - 1, sz + 3):
                if t.empty(x, 0, z):
                    t.set(x, 0, z, 'end_stone_bricks')
                if rnd.random() < 0.75 or (x in (sx - 1, sx + 2) and z in (sz - 1, sz + 2)):
                    t.slab(x, 3, z, 'purpur_slab')
        prune_slabs(t, sx - 1, sz - 1, sx + 2, sz + 2, 3)
        shulker(t, sx, 1, sz, rnd, rnd.choice(('purple', 'magenta', 'black')))
        if rnd.random() < 0.6:
            shulker(t, sx + 1, 1, sz + 1, rnd, rnd.choice(('purple', 'magenta')))
        lots.take(sx - 1, sz - 1, sx + 2, sz + 2)
    # the treasury over the vault: a house whose floor opens on a ladder down (the vault's socket)
    tx_, tz_ = TREASURY
    house(t, tx_ - 4, tz_ - 4, 9, 9, rnd, door='north', height=6, roof=True)
    t.clear(tx_, 1, tz_)  # no end rod over the ladder
    t.set(tx_, 1, tz_, 'air')
    t.set(tx_, 0, tz_ - 3, 'ladder', facing='south', waterlogged='false')  # the shaft down through the keel (compose())
    t.set(tx_, 1, tz_ - 3, 'air')
    t.set(tx_, 2, tz_ - 3, 'air')
    t.set(tx_ - 1, 1, tz_ - 3, 'purpur_pillar')
    t.set(tx_ + 1, 1, tz_ - 3, 'purpur_pillar')
    end_rod(t, tx_ - 1, 2, tz_ - 3)
    end_rod(t, tx_ + 1, 2, tz_ - 3)
    lots.take(tx_ - 4, tz_ - 4, tx_ + 4, tz_ + 4)
    # statues at the avenues' mouths, facing out along them
    styles = [('spear', 'orb'), ('orb', 'broken'), ('spear', 'spear')][variant]
    for (x, z, f), st in zip(((C - 7, C + 19, 'south'), (C + 7, C + 19, 'south'), (C + 19, C - 7, 'east'), (C - 19, C - 7, 'west')),
                             styles * 2):
        if lots.free(x - 2, z - 2, x + 2, z + 2, pad=0):
            statue(t, x, z, f, st, rnd)
            lots.take(x - 3, z - 3, x + 3, z + 3)
    # towers: two standing tall and one or two fallen, their places by variant
    spots = [(C - 27, C - 20), (C + 27, C - 20), (C + 22, C + 34), (C - 33, C + 31), (C + 40, C + 3), (C - 40, C + 3)]
    rnd.shuffle(spots)
    tall = [24, 17][:]
    placed = 0
    for (cx, cz) in spots:
        if placed >= 4:
            break
        half = 3 if placed < 2 else 2
        if not lots.free(cx - half - 1, cz - half - 1, cx + half + 1, cz + half + 1):
            continue
        door = 'south' if cz < C else 'north'
        if placed < 2 and variant != 2 or placed == 0:
            tower(t, cx, cz, half, tall[placed % 2] - variant * 2, rnd, door=door, broken=2)
        else:
            toward = rnd.choice([d for d in ('north', 'south', 'east', 'west')])
            fallen_tower(t, cx, cz, half, rnd, toward, rnd.randint(5, 8), keep=lambda x, z: keep_out(x, z) and (x, z) not in lots.taken)
        lots.take(cx - half - 1, cz - half - 1, cx + half + 1, cz + half + 1)
        placed += 1
    # houses wherever they fit within the quarter's radius
    tries, built = 0, 0
    while built < 9 + variant and tries < 400:
        tries += 1
        w, d = rnd.randint(6, 9), rnd.randint(6, 8)
        a = rnd.uniform(0, 2 * math.pi)
        r = rnd.uniform(RING_S + 6, 39)
        x0, z0 = round(C + math.cos(a) * r - w / 2), round(C + math.sin(a) * r - d / 2)
        if math.hypot(x0 + w / 2 - C, z0 + d / 2 - C) > 39 or not lots.free(x0, z0, x0 + w - 1, z0 + d - 1, pad=2):
            continue
        # the door toward the nearest avenue or the plaza
        cxh, czh = x0 + w / 2, z0 + d / 2
        door = ('east' if cxh < C else 'west') if abs(cxh - C) > abs(czh - C) else ('south' if czh < C else 'north')
        house(t, x0, z0, w, d, rnd, door=door, roof=rnd.random() < 0.8)
        lots.take(x0, z0, x0 + w - 1, z0 + d - 1)
        built += 1
    # rubble along the streets and round the ruins; chorus on bare end stone at the quarter's edge
    for _ in range(40):
        a = rnd.uniform(0, 2 * math.pi)
        r = rnd.uniform(RING_S + 3, 40)
        x, z = round(C + math.cos(a) * r), round(C + math.sin(a) * r)
        rubble(t, x, z, rnd.randint(1, 2), rnd, density=0.4, keep=lambda xx, zz: keep_out(xx, zz) and (xx, zz) not in lots.taken)
    return keep_out


def prune_slabs(t, x0, z0, x1, z1, y):
    """Removes the slabs of a stall roof that touch no other roof slab or post (they would hang alone)."""
    S.prune(t, x0, z0, x1, z1)


EDGE_BAND = 3.5
AIR_ARENA = 14   # both arenas are cleared to their headroom (the land over a fight floor never stays)
AIR_BUILT = 12   # over every column with something built on the floor, the core clears the land itself to this height


def carve(t):
    """Air over every column the core builds on, up to AIR_BUILT (where its template has nothing): the skirt cuts the land
    only over the core's bare floor and leaves a column with anything on it alone (RuinSkirtPiece: the core's own blocks
    must not be cut), so a hill over rubble, a statue or a wall would stay as a floating cap over the core's blocks."""
    cols = {}
    for (x, y, z), b in t.blocks.items():
        if y >= 1 and b[0] != 'minecraft:air':
            cols[(x, z)] = True
    for (x, z) in cols:
        if t.empty(x, 0, z) and t.get(x, 0, z) is None:
            continue
        for y in range(1, AIR_BUILT + 1):
            if t.get(x, y, z) is None:
                t.set(x, y, z, 'air')


def footprint(t, rnd):
    """The quarter's edge radius by angle: what is built plus 1.5 blocks at least, else about 41 with a wandering noise,
    smoothed (no corners), never beyond the template (it stays inside on the axes; the avenues run out to the edge)."""
    n1, n2 = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=10), S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=23)
    built = [0.0] * 360
    for (x, y, z), b in t.blocks.items():
        if b[0] == 'minecraft:air' or on_avenue(x, z, 2):
            continue
        d = dp(x, z)
        a = int(math.degrees(math.atan2(z - C, x - C))) % 360
        for da in range(-3, 4):
            built[(a + da) % 360] = max(built[(a + da) % 360], d)
    want = [max(built[a] + 1.5, 39.0 + 3.0 * n1(a / 36.0) + 1.5 * n2(a / 15.7)) for a in range(360)]
    smooth = [max(want[(a + k) % 360] for k in range(-6, 7)) for a in range(360)]
    cap = C - 1.6

    def edge(x, z):
        a = math.degrees(math.atan2(z - C, x - C)) % 360
        i, f = int(a) % 360, a - int(a)
        return min(cap / max(abs(math.cos(math.radians(a))), abs(math.sin(math.radians(a)))), smooth[i] * (1 - f) + smooth[(i + 1) % 360] * f)
    return edge


def surface(variant):
    """Everything from the floor up, as a template whose layer 0 is the floor (stamped onto the keel by core())."""
    rnd = random.Random(1100 + variant)
    t = Tpl(W, SH, W)
    lots = Lots()
    plaza(t, rnd)
    throne_hall(t, rnd, variant)
    avenues(t, rnd)
    keep_out = city(t, rnd, variant, lots)
    # the ground: street paving through the quarter, the land breaking through at its edge; nothing beyond
    edge = footprint(t, rnd)
    for x in range(W):
        for z in range(W):
            if not t.empty(x, 0, z):
                continue
            d, r = dp(x, z), edge(x, z)
            if d > r:
                continue
            column_used = any(not t.empty(x, y, z) for y in range(1, t.h))
            if d > r - EDGE_BAND and not column_used and rnd.random() > (r - d) / EDGE_BAND:
                continue
            t.set(x, 0, z, S.mat(EDGE if d > r - EDGE_BAND - 2 else STREET, x, 0, z))
    # no loose patches: the broken edge stays joined to the quarter (its keel hangs from the rest; a lone patch would float)
    floor = {(x, z) for (x, y, z), b in t.blocks.items() if y == 0 and b[0] != 'minecraft:air'}
    joined, stack = {(C, C)}, [(C, C)]
    while stack:
        x, z = stack.pop()
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            q = (x + dx, z + dz)
            if q in floor and q not in joined:
                joined.add(q)
                stack.append(q)
    for (x, z) in floor - joined:
        if all(t.empty(x, y, z) for y in range(1, t.h)):
            t.clear(x, 0, z)
    # chorus on end stone patches near the edge (never in the arenas, the avenues or against the hall)
    for _ in range(26):
        a = rnd.uniform(0, 2 * math.pi)
        r = rnd.uniform(30, 42)
        x, z = round(C + math.cos(a) * r), round(C + math.sin(a) * r)
        if not (2 <= x < W - 2 and 2 <= z < W - 2) or not keep_out(x, z) or (x, z) in lots.taken or in_hall(x, z, 3):
            continue
        if t.get(x, 0, z) is None or any(not t.empty(x + dx, 1, z + dz) for dx in (-1, 0, 1) for dz in (-1, 0, 1)):
            continue
        t.clear(x, 0, z)
        chorus(t, x, z, 1, rnd)
        if t.get(x, 0, z) is None:
            t.set(x, 0, z, 'end_stone')
    carve(t)
    # the avenues' sockets at the template's edge, toward the bridges
    t.jigsaw(W - 1, 0, C, 'east_up', GATE, BRIDGE, pool_id('bridges'), 'minecraft:end_stone_bricks')
    t.jigsaw(0, 0, C, 'west_up', GATE, BRIDGE, pool_id('bridges'), 'minecraft:end_stone_bricks')
    t.jigsaw(C, 0, W - 1, 'south_up', GATE, BRIDGE, pool_id('bridges'), 'minecraft:end_stone_bricks')
    return t


def keel_depth(e, x, z):
    """How deep the keel reaches under a floor column (blocks, 2 to G) that lies e steps inside the footprint's edge."""
    h = ((x * 73856093) ^ (z * 19349663) ^ 0x51ED27) & 0xffff
    return max(2, min(G, int(2 + e * 1.3 + (h / 65535.0) * 1.6)))


def core(variant):
    """The core: the part over the floor (surface()) on its keel of end stone. Over the island the keel replaces the
    island's own end stone; where an edge reaches over the void it is a lip that thickens inward (2 deep at the rim, the
    full 6 within a few blocks), never a single hanging layer. The vault's ladder goes down through it to the core's
    bottom, where the vault's socket is."""
    s = surface(variant)
    t = Tpl(W, H, W)
    t.stamp(s, 0, G, 0, keep_jigsaws=True)
    floor = {(x, z) for (x, y, z), b in t.blocks.items() if y == G and b[0] != 'minecraft:air'}
    # steps from each floor column to the nearest column outside the floor (the template's edge counts as outside)
    dist = {}
    frontier = []
    for (x, z) in floor:
        if any((x + dx, z + dz) not in floor for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            dist[(x, z)] = 1
            frontier.append((x, z))
    while frontier:
        nxt = []
        for (x, z) in frontier:
            for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                q = (x + dx, z + dz)
                if q in floor and q not in dist:
                    dist[q] = dist[(x, z)] + 1
                    nxt.append(q)
        frontier = nxt
    for (x, z) in floor:
        for y in range(G - keel_depth(dist.get((x, z), 1), x, z), G):
            if t.get(x, y, z) is None:
                t.set(x, y, z, 'end_stone')
    # the treasury's ladder down through the keel; the vault's socket at the core's bottom (the vault hangs below the box)
    lx, lz = TREASURY[0], TREASURY[1] - 3
    for y in range(1, G):
        t.set(lx, y, lz, 'ladder', facing='south', waterlogged='false')
        t.set(lx, y, lz - 1, 'end_stone') if t.get(lx, y, lz - 1) is None else None
    t.jigsaw(lx, 0, lz, 'down_north', DOWN, TOP, pool_id('vault_gate'), 'minecraft:ladder[facing=south,waterlogged=false]')
    return t


# ====================================================================== broken bridges (rigid, over the void)
BRIDGE_DECK = 4   # the deck's layer: piers hang this far below it


def bridge(variant):
    """A broken bridge off an avenue's end, 7 wide, its deck at the avenue's height, a pier under its root (the land takes it
    where there is land; over the void it hangs), parapets of end stone brick walls, its far end broken off."""
    rnd = random.Random(2100 + variant)
    length = 5
    y0 = BRIDGE_DECK
    t = Tpl(7, y0 + 12, length)
    t.over_void = True
    ragged = {}
    for z in range(length):
        for x in range(1, 6):
            gone = z >= length - 2 and rnd.random() < (z - (length - 3)) * 0.35
            if variant == 1 and z >= length - 2:
                # its end sags: the deck steps down a block (a stair on a block), then breaks
                if z == length - 2:
                    t.set(x, y0 - 1, z, 'end_stone_bricks')
                    t.stairs(x, y0, z, 'end_stone_brick_stairs', 'north')
                elif not gone:
                    t.set(x, y0 - 1, z, 'end_stone_bricks')
                continue
            if gone:
                ragged[(x, z)] = True
                continue
            t.set(x, y0, z, 'purpur_block' if x in (1, 5) else S.mat(STREET, x, y0, z))
    # the pier under the root: down to the template's bottom, tapering
    for z in range(0, 3):
        for x in range(1, 6):
            for y in range(0, y0):
                if z == 2 and y < y0 - 2 or (x in (1, 5) and y < 1):
                    continue
                t.set(x, y, z, 'end_stone_bricks' if (x + y + z) % 5 else 'purpur_block')
    # an arch from the pier toward the broken end, under the deck
    for z in range(3, min(length - 2, 7)):
        t.stairs(1, y0 - 1, z, 'end_stone_brick_stairs', 'east', 'top')
        t.stairs(5, y0 - 1, z, 'end_stone_brick_stairs', 'west', 'top')
    # parapets: low walls with purpur posts and end rods; broken toward the end
    for z in range(length):
        for x in (0, 6):
            if z >= length - 1 - rnd.randint(0, 1):
                continue
            if z % 4 == 0:
                t.set(x, y0, z, 'purpur_pillar')
                t.set(x, y0 + 1, z, 'purpur_pillar')
                if rnd.random() < 0.7:
                    end_rod(t, x, y0 + 2, z)
            else:
                t.set(x, y0, z, 'end_stone_bricks')
                t.set(x, y0 + 1, z, 'end_stone_brick_wall')
    # the far end: a lantern hanging under the last stones, rubble on the deck
    last = max((z for z in range(length) if t.get(3, y0, z) is not None), default=None)
    if last is not None and t.empty(3, y0 - 1, last):
        t.lantern(3, y0 - 1, last, hanging=True)
    if variant == 2:
        # a gate over the root: two purpur pillars and an arch, an end rod on top
        for x in (0, 6):
            for y in range(y0 + 1, y0 + 9):
                t.set(x, y, 1, 'purpur_pillar')
        for x in range(0, 7):
            t.set(x, y0 + 9, 1, 'purpur_block')
        for x in (1, 5):
            t.stairs(x, y0 + 8, 1, 'purpur_stairs', 'east' if x == 1 else 'west', 'top')
        end_rod(t, 3, y0 + 10, 1)
        t.set(3, y0 + 8, 1, 'dragon_wall_head', facing='south')
    for (x, z) in ((2, 3), (4, 4), (3, 2)):
        if t.get(x, y0, z) and t.empty(x, y0 + 1, z) and rnd.random() < 0.7:
            t.slab(x, y0 + 1, z, 'purpur_slab')
    if variant == 0 and t.get(2, y0, 5) and t.empty(2, y0 + 1, 5):
        shulker(t, 2, y0 + 1, 5, rnd)
    t.jigsaw(3, y0, 0, 'north_up', BRIDGE, GATE, 'minecraft:empty', 'minecraft:end_stone_bricks')
    S.prune(t, 0, 0, 6, length - 1)
    return t


# ====================================================================== the vault (rigid, under the city)
def room(w, h, d, exits, rnd, ceiling=None):
    """A vault chamber w x d (walls included), floor y = 0, ceiling y = h - 1, its entry in the north wall's middle, exits
    ('south', 'east', 'west') 3 wide and 3 high with their sockets."""
    t = Tpl(w, h, d)
    for x in range(w):
        for z in range(d):
            for y in range(h):
                edge = x in (0, w - 1) or z in (0, d - 1)
                if y == 0:
                    t.set(x, y, z, S.mat(VAULT_FLOOR, x, y, z))
                elif y == h - 1:
                    t.set(x, y, z, S.mat(VAULT_WALL, x, y, z) if edge else (ceiling or 'purpur_block'))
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


def gate_room(variant):
    """The treasury gate, right under the treasury's floor: the ladder comes down its north wall; the summoning tablet, a
    reliquary niche; the spiral stair goes down from its floor (its first steps lie under the opening at (6, 6) and the
    socket at (6, 7))."""
    rnd = random.Random(6100 + variant)
    t = Tpl(9, 6, 9)
    for x in range(9):
        for z in range(9):
            for y in range(6):
                edge = x in (0, 8) or z in (0, 8)
                if y == 0:
                    t.set(x, y, z, S.mat(VAULT_FLOOR, x, y, z))
                elif y == 5 or edge:
                    t.set(x, y, z, S.mat(VAULT_WALL, x, y, z))
                else:
                    t.set(x, y, z, 'air')
    # the ladder from the treasury above, down the north wall
    for y in range(1, 5):
        t.set(4, y, 1, 'ladder', facing='south', waterlogged='false')
    t.jigsaw(4, 5, 1, 'up_north', TOP, DOWN, 'minecraft:empty', 'minecraft:ladder[facing=south,waterlogged=false]')
    # the stair down: the opening over the spiral's landing, a rail of end stone brick walls round it (open to the north)
    t.set(6, 0, 6, 'air')
    t.jigsaw(6, 0, 7, 'down_east', DOWN, TOP, pool_id('vault_stairs'), 'minecraft:air')
    for (x, z) in ((5, 6), (5, 7), (7, 6), (7, 7)):
        t.set(x, 1, z, 'end_stone_brick_wall')
    t.set(5, 1, 5, 'purpur_pillar')
    t.set(7, 1, 5, 'purpur_pillar')
    end_rod(t, 5, 2, 5)
    end_rod(t, 7, 2, 5)
    # the summoning tablet, a reliquary niche with a shulker box, end rod lamps
    if variant == 0:
        t.tablet(1, 1, 4, 'east', 'ruined_capital/sigil')
        t.set(7, 1, 1, 'obsidian')
        end_rod(t, 7, 2, 1)
        shulker(t, 1, 1, 7, rnd, 'black')
    else:
        t.tablet(2, 1, 1, 'south', 'ruined_capital/sigil')
        t.set(1, 1, 7, 'crying_obsidian')
        end_rod(t, 1, 2, 7)
        t.set(1, 1, 4, 'purpur_pillar')
        end_rod(t, 1, 2, 4)
    t.set(3, 4, 4, 'end_rod', facing='down')
    return t


SHAFT_RING = [(x, 1) for x in range(1, 6)] + [(5, z) for z in range(2, 6)] + [(x, 5) for x in range(4, 0, -1)] + \
    [(1, z) for z in range(4, 1, -1)]


def facing_to(a, b):
    dx, dz = b[0] - a[0], b[1] - a[1]
    return {(1, 0): 'east', (-1, 0): 'west', (0, 1): 'south', (0, -1): 'north'}[(dx, dz)]


def vault_stairs():
    """A spiral shaft 7 x 7: 14 steps round a purpur pillar core, down 13 blocks; the doorway at the bottom in its west
    wall. Its top lies right under the gate room's floor (the opening is over its first steps)."""
    t = Tpl(7, 15, 7)
    top = 14
    for x in range(7):
        for y in range(15):
            for z in range(7):
                pillar = 2 <= x <= 4 and 2 <= z <= 4
                t.set(x, y, z, 'purpur_pillar' if pillar else S.mat(VAULT_WALL, x, y, z))
    ring = SHAFT_RING[:14]
    for i, (x, z) in enumerate(ring):
        y = top - i
        for yy in range(y + 1, top + 1):
            t.set(x, yy, z, 'air')
        if i == 0:
            t.set(x, y, z, 'purpur_block')
        else:
            t.stairs(x, y, z, 'purpur_stairs', facing_to((x, z), ring[i - 1]))
    # the doorway out at the bottom: the last step is at (1, 3), y 1
    for z in (2, 3, 4):
        for y in (1, 2, 3):
            t.set(0, y, z, 'air')
    for (x, y, z) in ((2, 4, 3), (3, 8, 4), (4, 12, 3)):
        t.set(x, y, z, 'end_rod', facing='up')
    t.jigsaw(2, top, 1, 'up_north', TOP, DOWN, 'minecraft:empty', 'minecraft:air')
    t.jigsaw(0, 1, 3, 'west_up', OUT, IN, pool_id('vault_entry'), 'minecraft:air')
    return t


def void_veins(t, rnd, n=5):
    """Obsidian and crying obsidian breaking through the walls and floor."""
    for _ in range(n):
        x, z = rnd.randrange(t.w), rnd.randrange(t.d)
        for y in range(rnd.randint(1, 3)):
            if t.solid(x, y, z) and (x in (0, t.w - 1) or z in (0, t.d - 1) or y == 0):
                t.set(x, y, z, 'obsidian' if rnd.random() < 0.7 else 'crying_obsidian')


def ante(variant):
    rnd = random.Random(6200 + variant)
    exits = [('south', pool_id('vault_rooms'))] if variant == 0 else [('east', pool_id('vault_rooms'))]
    t = room(11, 7, 11, exits, rnd)
    for (x, z) in ((2, 2), (8, 2), (2, 8), (8, 8)):
        for y in range(1, 6):
            t.set(x, y, z, 'purpur_pillar')
    t.set(5, 5, 5, 'end_rod', facing='down')
    if variant == 0:
        t.tablet(9, 1, 5, 'west', 'ruined_capital/pylons')
        t.chest(1, 1, 5, 'east', LOOT)
        t.chest(1, 1, 6, 'east', LOOT)
        t.guardian(5, 1, 7, 'minecraft:enderman')
        shulker(t, 8, 1, 7, rnd)
    else:
        t.tablet(5, 1, 9, 'north', 'ruined_capital/pylons')
        t.chest(1, 1, 8, 'east', LOOT)
        t.chest(1, 1, 2, 'east', LOOT)
        t.guardian(3, 1, 5, 'minecraft:enderman')
        shulker(t, 7, 1, 8, rnd)
    void_veins(t, rnd)
    return t


def corridor(variant):
    rnd = random.Random(6300 + variant)
    exit_side = ('south', 'east', 'west')[variant]
    t = room(5, 5, 7 if variant == 0 else 5, [(exit_side, pool_id('vault_rooms'))], rnd)
    t.set(2, 3, 3 if variant == 0 else 2, 'end_rod', facing='down')
    if variant == 0:
        shulker(t, 1, 1, 2, rnd)
        t.slab(3, 1, 4, 'purpur_slab')
    void_veins(t, rnd, 3)
    return t


def hoard():
    """The emperor's hoard: two chests among heaps of shulker boxes; an enderman and a Riftling keep it."""
    rnd = random.Random(6401)
    t = room(11, 7, 11, [], rnd)
    for (x, z) in ((3, 3), (7, 3), (3, 7), (7, 7)):
        for y in range(1, 6):
            t.set(x, y, z, 'purpur_pillar' if y < 5 else 'purpur_block')
    t.chest(5, 1, 9, 'north', LOOT)
    t.chest(1, 1, 5, 'east', LOOT)
    for (x, z) in ((8, 8), (9, 8), (9, 9), (8, 9), (1, 9), (1, 8)):
        shulker(t, x, 1, z, rnd, rnd.choice(('purple', 'magenta', 'black')))
    shulker(t, 9, 2, 9, rnd)
    t.tablet(9, 1, 5, 'west', 'ruined_capital/fall')
    t.set(5, 5, 5, 'end_rod', facing='down')
    t.guardian(4, 1, 5, 'minecraft:enderman')
    t.guardian(6, 1, 6, NS + ':riftling')
    void_veins(t, rnd, 7)
    return t


def archive():
    """The archive of the Empire: shelves of purpur, the tablet about the Colossus; shulkers cling to the walls."""
    rnd = random.Random(6402)
    t = room(13, 7, 9, [('south', pool_id('vault_corridors'))], rnd)
    for x in (2, 4, 8, 10):
        for z in (2, 6):
            for y in (1, 2, 3):
                t.set(x, y, z, 'purpur_block' if y != 2 else 'magenta_stained_glass')
    t.tablet(6, 1, 1, 'south', 'ruined_capital/colossus')
    t.chest(11, 1, 4, 'west', LOOT)
    t.guardian(3, 1, 4, 'minecraft:shulker')
    t.guardian(9, 1, 4, 'minecraft:shulker')
    t.set(6, 5, 4, 'end_rod', facing='down')
    void_veins(t, rnd, 5)
    return t


def armory():
    """The guard's armory: racks of end rods, a chest, the tablet about the emperor; a Riftling and a shulker."""
    rnd = random.Random(6403)
    t = room(11, 8, 11, [('east', pool_id('vault_corridors'))], rnd)
    for y in range(1, 5):
        t.set(5, y, 5, 'obsidian' if y < 4 else 'crying_obsidian')
    for (x, z) in ((2, 2), (8, 2), (2, 8), (8, 8)):
        t.set(x, 1, z, 'end_stone_bricks')
        t.set(x, 2, z, 'end_rod', facing='up')
    t.tablet(5, 1, 8, 'north', 'ruined_capital/emperor')
    t.chest(1, 1, 1, 'south', LOOT)
    t.guardian(7, 1, 7, NS + ':riftling')
    t.guardian(3, 1, 6, 'minecraft:shulker')
    t.set(5, 6, 2, 'end_rod', facing='down')
    void_veins(t, rnd, 6)
    return t


def cap():
    t = Tpl(3, 4, 1)
    for x in range(3):
        for y in range(4):
            t.set(x, y, 0, ('end_stone_bricks', 'purpur_block', 'obsidian')[(x + y) % 3])
    t.jigsaw(1, 1, 0, 'north_up', IN, OUT, 'minecraft:empty', 'minecraft:end_stone_bricks')
    return t


# ====================================================================== processors, pools, structure
def processors():
    D.processor_list(P + 'core', [
        # No cover (nothing grows on purpur); the aging is baked into the templates. The foundation fills dips under the
        # floor as the core is placed (the skirt levels the land round it after).
        D.foundation(D.simple('end_stone'), D.simple('end_stone'), D.simple('end_stone'), top_depth=1, max_depth=16, solid_depth=64)])
    # No foundation over the void (RUIN-GUIDE): its pier hangs as built. Where the island's land reaches into a bridge (a
    # bridge off an avenue that ends on land, not at the island's edge), every block of it inside the land becomes end
    # stone: it shows only where it stands over the void or over lower land (a causeway on piers), never cut into a hill.
    buried = {'input_predicate': {'predicate_type': 'minecraft:always_true'},
              'location_predicate': {'predicate_type': 'minecraft:block_match', 'block': 'minecraft:end_stone'},
              'output_state': D.state('end_stone')}
    D.processor_list(P + 'bridge', [
        D.rules(buried),
        D.rules(D.rule('end_stone_bricks', 'end_stone', 0.08)),
        D.block_rot(0.9, '#' + NS + ':ruin_fragile')])
    D.processor_list(P + 'vault', [
        D.rules(D.rule('end_stone_bricks', 'end_stone', 0.1), D.rule('purpur_block', 'purpur_pillar', 0.04))])


SITE = {'search_radius': 24, 'search_step': 8, 'core_radius': 42, 'sample_step': 6, 'max_spread': 8, 'outer_radius': 56,
        'max_outer_rise': 8, 'max_outer_drop': 12, 'water': 'any', 'biome_share': 0.7, 'min_y': 30,
        'void': {'mode': 'ignore', 'depth': 24, 'min_solid': 0.95}}


def main():
    import make_capital
    assert SID in make_capital.MIGRATED, 'put ruined_capital into make_capital.MIGRATED (the legacy template stays for old worlds)'
    counts = {}

    def save(t, name):
        counts[name] = t.write(P + name)

    for v in range(3):
        save(core(v), 'core_%s' % 'abc'[v])
        save(bridge(v), 'bridge_%s' % 'abc'[v])
    for v in range(2):
        save(gate_room(v), 'vault_gate_%s' % 'ab'[v])
        save(ante(v), 'vault_ante_%s' % 'ab'[v])
    save(vault_stairs(), 'vault_stairs')
    for v in range(3):
        save(corridor(v), 'vault_corridor_%s' % 'abc'[v])
    save(hoard(), 'vault_hoard')
    save(archive(), 'vault_archive')
    save(armory(), 'vault_armory')
    save(cap(), 'vault_cap')

    processors()
    core_p, bridge_p, vault_p = P + 'core', P + 'bridge', P + 'vault'
    D.pool(P + 'core', [D.element(P + 'core_' + v, 1, core_p) for v in 'abc'])
    D.pool(P + 'bridges', [D.element(P + 'bridge_' + v, 1, bridge_p) for v in 'abc'])
    D.pool(P + 'vault_gate', [D.element(P + 'vault_gate_' + v, 1, vault_p) for v in 'ab'])
    D.pool(P + 'vault_stairs', [D.element(P + 'vault_stairs', 1, vault_p)])
    D.pool(P + 'vault_entry', [D.element(P + 'vault_ante_' + v, 1, vault_p) for v in 'ab'], fallback=P + 'vault_caps')
    D.pool(P + 'vault_corridors', [D.element(P + 'vault_corridor_a', 2, vault_p), D.element(P + 'vault_corridor_b', 1, vault_p),
                                   D.element(P + 'vault_corridor_c', 1, vault_p)], fallback=P + 'vault_caps')
    D.pool(P + 'vault_rooms', [D.element(P + n, 1, vault_p) for n in ('vault_hoard', 'vault_archive', 'vault_armory')], fallback=P + 'vault_caps')
    D.pool(P + 'vault_caps', [D.element(P + 'vault_cap', 1, vault_p)])

    # The skirt blends the island's end stone into the quarter (end stone is skirt ground); over the void it does nothing.
    # max_distance 56 keeps every piece within 56 blocks of the core's middle (the star gate's exclusion zone); 56 + 24 +
    # 14 <= 128. The throne hall reaches beyond the sampled core radius: its zone must stand on ground (solid_zones).
    D.ruin_structure(SID, P + 'core', size=8, max_distance=56, terrain='none', ground_level=G, skirt={
        'margin': 14, 'building_margin': 10, 'max_cut': 16, 'max_fill': 16}, site=SITE, solid_zones=[HALL_ZONE],
        # Off vanilla end cities (R-2a's avoid; its set has no zone of its own), measured between the boxes: no end city's box
        # within 16 blocks of the capital's (every end city start within 12 chunks generated). The start-chunk rule left an
        # end city's box overlapping 2 of 45 capitals' boxes at 4 chunks and 1 of 38 at 6 (both are large).
        avoid=[('minecraft:end_cities', 12, 16)])
    D.structure_set(SID, 28, 12, 715262001)  # the old grid; no exclusion zone (the star gate's names this set)
    D.tags(SID, BIOMES)
    print('ruined capital:', len(counts), 'templates,', sum(counts.values()), 'blocks')
    for k, v in counts.items():
        print('  %-22s %6d' % (k, v))
    checks.run()


if __name__ == '__main__':
    main()
