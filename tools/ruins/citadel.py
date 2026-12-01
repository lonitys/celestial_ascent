"""The Abyss citadel (Void Sovereign) as a ruin complex (Ruins 2.0, R-2b; spec docs/superpowers/specs/2026-11-29-ruins-2-design.md,
RUIN-GUIDE "Dimensions with a ceiling" and "The Abyss"). New in 2.0: the Sovereign keeps its "summon anywhere in the Abyss"
rule (its beacon works below height 40); the citadel is a themed place to find and a recommended arena.

The citadel carves its own cave hall at fixed_y (the hall's floor at y 16): the template's air carves the hall out of the
rock, a closed shell of abyssal stone (dome, walls, floor) keeps the Abyss's random caverns from breaking in, and structure
void lies only outside the shell (the rock stays). No skirt, no terrain matching pieces (the ceiling).

Layout (top view; the core is 75 x 75, centred on the throne; its floor layer is ground_level 8, the chasm and the shell's
floor lie under it):
  * the throne floor (the arena): a flat disc of radius 19.5, full blocks with full blocks under it (the abyssal throne
    crumbles rings from 18 down to 6, one block deep, only where a full block lies under the floor); a dais inlaid flush in
    the middle (a throne cast there still crumbles: CRUMBLE_BELOW) with the anchor (a lodestone inlaid in it, a hidden
    light over it that the arena is measured from: nothing to stand on) and the Sovereign's seat; nothing over one block
    high from 5.5 out to 20.5;
  * eight void-crystal braziers on a ring at 22.6 (a crying obsidian basin, an amethyst crystal, a hidden light; no fire);
  * a chasm round it (radius 24 to 27.5, 6 deep) crossed by two causeways (south: the gate; north: the vault wing) and two
    broken bridges (east, west);
  * the outer terrace under the falling dome: a broken curtain wall, four towers, obsidian columns rising into the dome;
  * the dome: an ellipsoid of radius 32.5, 26 high over the middle, its shell two to three blocks of abyssal stone with two
    of blackstone over its upper part (a player on it from a cavern above cannot crack through), amethyst growing from it;
  * outer pieces, rigid, carved and shelled like the hall: galleries through the rock from the four gates (straight, a
    chasm with a broken bridge, half fallen in), outposts at their ends (a guard hall, a shrine) whose exits run out to the
    template's edge, lit, and open into whatever lies there (the rock or a cavern); north the reliquary, from which a
    spiral stair goes down to the vault.
Abyssal stone (it cracks under a standing player) is only in the shells, never where anyone walks.

Run: python tools/ruins/citadel.py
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

SID = 'abyss_citadel'
P = 'ruins/citadel/'
LOOT = NS + ':chests/ruins/citadel_vault'
BIOMES = [NS + ':abyss']
FIXED_Y = 16

ABYSSAL = NS + ':abyssal_stone'
# ---------------------------------------------------------------------- materials
SHELL = S.mix((ABYSSAL, 12), ('blackstone', 2), ('obsidian', 1))
WALL = S.mix(('polished_blackstone_bricks', 8), ('cracked_polished_blackstone_bricks', 4), ('blackstone', 2), ('obsidian', 1))
FLOOR = S.mix(('polished_blackstone_bricks', 8), ('cracked_polished_blackstone_bricks', 3), ('polished_blackstone', 3), ('obsidian', 1))
DARK = S.mix(('obsidian', 6), ('crying_obsidian', 1))
TILE = S.mix(('deepslate_tiles', 6), ('cracked_deepslate_tiles', 3), ('polished_deepslate', 2))
RUBBLE = S.mix(('blackstone', 6), ('polished_blackstone_bricks', 3), ('cracked_polished_blackstone_bricks', 3), ('obsidian', 1))

GATE, PATH, PATH_END, DOOR = 'ruin/gate', 'ruin/path', 'ruin/path_end', 'ruin/door'
DOWN, TOP, OUT, IN = 'ruin/vault_down', 'ruin/vault_top', 'ruin/vault_out', 'ruin/vault_in'


def pool_id(name):
    return NS + ':' + P + name


# ====================================================================== the core: the cave hall
W = 75
C = 37
G = 8                 # ground_level: the floor's layer (the chasm and the shell's floor under it)
H = G + 33
FIGHT, RING = 19.5, 20.5          # the throne floor and the ring with nothing over 1 high (from 5.5 out)
BRAZIERS = 22.6
CHASM_IN, CHASM_OUT, CHASM_DEPTH = 24.0, 27.5, 6
DOME_R, DOME_H = 32.5, 26.0
TUNNEL = 2            # tunnels: |lateral| <= 2 (5 wide), 5 high
ANCHOR_LIGHT = 13     # the anchor's hidden light (the braziers' are 15): what CitadelSite.THRONE_FLOOR is measured from


def dist(x, z):
    return math.hypot(x - C, z - C)


def dome_h(r, inner=DOME_R):
    """The dome's inner height over the floor at radius r (an ellipsoid), 0 beyond it."""
    if r >= inner:
        return 0
    return DOME_H * math.sqrt(1 - (r / inner) ** 2)


def on_axis(x, z, half=TUNNEL):
    return abs(x - C) <= half or abs(z - C) <= half


def causeway(x, z):
    """On the south or north causeway over the chasm (the east and west bridges are broken)."""
    return abs(x - C) <= 2


def seal(t, mat, thickness=1):
    """Closes every air space of a piece: each structure void cell within ``thickness`` face steps of its air (through
    the piece's own blocks too) becomes ``mat`` (the shell, so the Abyss's random caverns never break in). Air at the
    template's edge stays open there."""
    seen = {p for p, b in t.blocks.items() if b[0] == 'minecraft:air'}
    frontier = list(seen)
    for _ in range(thickness):
        nxt = []
        for (x, y, z) in frontier:
            for dx, dy, dz in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
                q = (x + dx, y + dy, z + dz)
                if q in seen or not t.inside(*q):
                    continue
                seen.add(q)
                b = t.blocks.get(q)
                if b is None:
                    t.set(q[0], q[1], q[2], S.mat(mat, *q))
                nxt.append(q)
        frontier = nxt


def core(variant):
    rnd = random.Random(3100 + variant)
    t = Tpl(W, H, W)
    noise = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=40)
    inner_at = {}
    # -- the dome's air, the floor, the full blocks under it, the shell's floor (layer 0) under the whole hall
    for x in range(W):
        for z in range(W):
            r = dist(x, z)
            a = math.degrees(math.atan2(z - C, x - C)) % 360
            inner = DOME_R - 0.8 + noise(a / 9.0) * 1.6      # the cave's wall wanders a little with the angle
            if r > inner:
                continue
            inner_at[(x, z)] = inner
            ceil = G + max(2, int(round(dome_h(r, inner))))
            # the rock under the hall: solid to the shell's floor (a cavern of the Abyss under the hall meets a closed
            # block, never a plate hanging under the floor)
            for y in range(0, G - 2):
                t.set(x, y, z, S.mat(SHELL, x, y, z))
            t.set(x, G - 2, z, S.mat(TILE, x, G - 2, z))
            t.set(x, G - 1, z, 'polished_blackstone' if (x + z) % 3 else 'obsidian')
            t.set(x, G, z, S.mat(FLOOR, x, G, z))
            for y in range(G + 1, ceil):
                t.set(x, y, z, 'air')
    # -- the throne floor: concentric bands of obsidian (the rings the abyssal throne crumbles, 6 to 18), blackstone, and
    #    crying obsidian veins along eight spokes
    for x in range(W):
        for z in range(W):
            r = dist(x, z)
            if r > FIGHT + 0.5:
                continue
            a = math.degrees(math.atan2(z - C, x - C)) % 360
            spoke = min(abs((a - k * 45 + 22.5 + 180) % 360 - 180) for k in range(8)) * math.pi / 180 * r < 0.6
            if r <= 3.5 or int(r) in (6, 12, 18):
                name = 'obsidian'
            elif spoke and r > 5:
                name = 'crying_obsidian'
            elif int(r) % 6 in (1, 5):
                name = 'polished_blackstone'
            else:
                name = S.mat(FLOOR, x, G, z)
            t.set(x, G, z, name)
    # -- the dais, inlaid flush in the floor (a throne the Sovereign casts standing on it still crumbles the rings: it
    #    measures from the floor), the anchor stone on it (a lodestone: what the arena is measured from), the Sovereign's
    #    seat a low back of obsidian behind it, amethyst at the dais's corners
    for x in range(C - 2, C + 3):
        for z in range(C - 2, C + 3):
            if abs(x - C) == 2 and abs(z - C) == 2:
                continue
            t.set(x, G, z, 'obsidian' if abs(x - C) < 2 and abs(z - C) < 2 else 'polished_blackstone_bricks')
    # The anchor: a lodestone inlaid in the dais, and over it a hidden light (level 13) that the arena is measured from:
    # nothing there to stand on (the Sovereign steps 2 high: on a block it would cast its throne from too high to crumble).
    t.set(C, G, C, 'lodestone')
    t.set(C, G + 1, C, 'light', level=ANCHOR_LIGHT, waterlogged='false')
    # the seat: an obsidian back behind the anchor, 3 high (no step up onto it), a crying obsidian crest
    for y in (G + 1, G + 2, G + 3):
        t.set(C, y, C - 2, 'obsidian')
    t.set(C, G + 4, C - 2, 'crying_obsidian' if variant != 1 else 'obsidian')
    for (x, z) in ((C - 2, C - 1), (C + 2, C - 1), (C - 2, C + 1), (C + 2, C + 1)):
        t.set(x, G + 1, z, 'amethyst_cluster', facing='up', waterlogged='false')
    # -- the terrace round the floor (to the chasm), the braziers on it
    for (x, z), inner in inner_at.items():
        r = dist(x, z)
        if FIGHT + 0.5 < r < CHASM_IN:
            t.set(x, G, z, 'obsidian' if r < FIGHT + 1.5 else S.mat(FLOOR, x, G, z))
    for k in range(8):
        a = math.radians(k * 45 + 22.5)
        brazier(t, round(C + math.cos(a) * BRAZIERS), round(C + math.sin(a) * BRAZIERS), G, rnd)
    # -- the chasm, cut into the layers under the floor (its bottom of rubble, the shell's floor under it); the causeways
    #    north and south cross it whole, the bridges east and west are broken in the middle
    mid = (CHASM_IN + CHASM_OUT) / 2
    for (x, z) in list(inner_at):
        r = dist(x, z)
        if not (CHASM_IN <= r < CHASM_OUT) or causeway(x, z):
            continue
        bridge = abs(z - C) <= 1
        for y in range(G - CHASM_DEPTH + 1, G + (0 if bridge else 1)):
            t.set(x, y, z, 'air')
        t.set(x, G - CHASM_DEPTH, z, S.mat(RUBBLE, x, G - CHASM_DEPTH, z))
        if bridge:
            if abs(r - mid) <= 0.7:
                t.set(x, G, z, 'air')       # the break
            elif z == C:
                t.set(x, G, z, 'polished_blackstone_bricks')
            else:
                t.slab(x, G, z, 'polished_blackstone_brick_slab', 'top')
    # crystals on the chasm's walls, glow at its bottom
    seal(t, SHELL, 1)
    for _ in range(70):
        a = rnd.uniform(0, 2 * math.pi)
        r = rnd.choice((CHASM_IN + 0.3, CHASM_OUT - 0.7))
        x, z = round(C + math.cos(a) * r), round(C + math.sin(a) * r)
        y = rnd.randint(G - CHASM_DEPTH + 1, G - 1)
        if not t.is_air(x, y, z):
            continue
        for d, (dx, dz) in STEP.items():
            if t.solid(x + dx, y, z + dz):
                t.set(x, y, z, 'amethyst_cluster', facing={'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east'}[d], waterlogged='false')
                break
    for _ in range(16):
        a = rnd.uniform(0, 2 * math.pi)
        r = rnd.uniform(CHASM_IN + 0.5, CHASM_OUT - 1)
        x, z = round(C + math.cos(a) * r), round(C + math.sin(a) * r)
        if t.is_air(x, G - CHASM_DEPTH + 1, z):
            t.set(x, G - CHASM_DEPTH, z, 'crying_obsidian')
    # -- the outer terrace: the curtain wall (broken, never higher than the dome lets it), towers, columns into the dome
    hn = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=30)
    for (x, z), inner in inner_at.items():
        r = dist(x, z)
        if not (29.0 <= r < 30.4) or on_axis(x, z, 3):
            continue
        a = math.degrees(math.atan2(z - C, x - C)) % 360
        v = hn(a / 12.0)
        h = 0 if v < 0.25 else int(2 + v * 8)
        h = min(h, int(dome_h(r, inner)) - 1)
        for y in range(G + 1, G + 1 + max(0, h)):
            if t.is_air(x, y, z):
                t.set(x, y, z, S.mat(WALL, x, y, z))
        if h <= 1 and rnd.random() < 0.4:
            rubble(t, x, z, 1, rnd, keep=lambda xx, zz: dist(xx, zz) > CHASM_OUT + 0.5 and not on_axis(xx, zz, 3))
    for k, (dx, dz) in enumerate(((1, 1), (-1, 1), (-1, -1), (1, -1))):
        tower(t, round(C + dx * 20.9), round(C + dz * 20.9), rnd, variant, k)
    for k in range(12):
        a = math.radians(k * 30 + 15)
        column(t, round(C + math.cos(a) * 31.2), round(C + math.sin(a) * 31.2))
    # -- the four tunnels through the shell to the template's edge, the gatehouse at the south one's mouth
    for (ux, uz) in ((0, 1), (0, -1), (1, 0), (-1, 0)):
        tunnel(t, ux, uz)
    gatehouse(t, rnd, variant)
    # amethyst hanging from the dome over the terrace and the chasm (never over the fight)
    seal(t, SHELL, 2)
    for _ in range(110):
        a = rnd.uniform(0, 2 * math.pi)
        r = rnd.uniform(RING + 1, DOME_R - 2)
        x, z = round(C + math.cos(a) * r), round(C + math.sin(a) * r)
        for y in range(H - 2, G, -1):
            if t.is_air(x, y, z) and t.solid(x, y + 1, z):
                t.set(x, y, z, 'amethyst_cluster', facing='down', waterlogged='false')
                break
    age(t, rnd)
    prune_to_air(t)  # a lintel left over a tower's doorway with no wall beside it
    # the shell stands on the shell's floor: under every column built at the floor's layer the rock is closed down to the
    # bottom layer (the dome's foot, the tunnels' sides), so nothing of the hall stands on whatever the Abyss holds below
    for (x, z) in inner_cols(t):
        for y in range(0, G):
            if t.get(x, y, z) is None:
                t.set(x, y, z, S.mat(SHELL, x, y, z))
    # two blocks of blackstone over the upper dome's abyssal stone (a player standing on the dome from a cavern above
    # cracks abyssal stone: through two of it and two of blackstone they never fall into the hall)
    for (x, z) in list(inner_cols(t)):
        top = max((y for y in range(H) if t.get(x, y, z) not in (None, 'minecraft:air')), default=-1)
        if top < G + 8:
            continue
        for y in (top + 1, top + 2):
            if y < H and t.get(x, y, z) is None:
                t.set(x, y, z, 'blackstone')
    # the sockets: four tunnels, at the floor's level, at the template's edge
    t.jigsaw(C, G, W - 1, 'south_up', GATE, PATH, pool_id('wings'), 'minecraft:polished_blackstone_bricks')
    t.jigsaw(W - 1, G, C, 'east_up', GATE, PATH, pool_id('wings'), 'minecraft:polished_blackstone_bricks')
    t.jigsaw(0, G, C, 'west_up', GATE, PATH, pool_id('wings'), 'minecraft:polished_blackstone_bricks')
    t.jigsaw(C, G, 0, 'north_up', GATE, PATH, pool_id('vault_wing'), 'minecraft:polished_blackstone_bricks')
    return t


def inner_cols(t):
    """The columns of the hall's dome (its floor at layer G is the hall's)."""
    return {(x, z) for (x, y, z), b in t.blocks.items() if y == G}


def prune_to_air(t):
    """Blocks that no longer touch the bottom layer (a lintel left over a doorway) become air, not structure void: inside
    the carved hall the Abyss's rock would stay in their place, floating."""
    solid = {p for p, b in t.blocks.items() if b[0] != 'minecraft:air'}
    seen = {p for p in solid if p[1] == 0}
    stack = list(seen)
    while stack:
        x, y, z = stack.pop()
        for dx, dy, dz in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
            q = (x + dx, y + dy, z + dz)
            if q in solid and q not in seen:
                seen.add(q)
                stack.append(q)
    for p in solid - seen:
        t.set(p[0], p[1], p[2], 'air')


def brazier(t, x, z, g, rnd):
    """A void-crystal brazier: a 3 x 3 plinth of polished blackstone, low walls round a basin of crying obsidian (its purple
    drips), the void crystal on it (an amethyst cluster), lit by a hidden light over it; no fire, no smoke."""
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            t.set(x + dx, g + 1, z + dz, 'polished_blackstone_bricks' if abs(dx) + abs(dz) == 2 else 'polished_blackstone')
            if abs(dx) + abs(dz) == 1:
                t.set(x + dx, g + 2, z + dz, 'polished_blackstone_brick_wall')
    t.set(x, g + 2, z, 'crying_obsidian')
    t.set(x, g + 3, z, 'amethyst_cluster', facing='up', waterlogged='false')
    t.set(x, g + 4, z, 'light', level=15, waterlogged='false')
    for (dx, dz, f) in ((-1, -1, 'up'), (1, 1, 'up')):
        t.set(x + dx, g + 2, z + dz, 'amethyst_cluster', facing=f, waterlogged='false')


def rubble(t, cx, cz, radius, rnd, keep=lambda x, z: True, density=0.45):
    for x in range(cx - radius, cx + radius + 1):
        for z in range(cz - radius, cz + radius + 1):
            if math.hypot(x - cx, z - cz) > radius or not keep(x, z) or rnd.random() > density:
                continue
            if not t.is_air(x, G + 1, z) or t.get(x, G, z) in (None, 'minecraft:air'):
                continue
            r = rnd.random()
            if r < 0.4:
                t.slab(x, G + 1, z, 'polished_blackstone_brick_slab')
            elif r < 0.65:
                t.stairs(x, G + 1, z, 'polished_blackstone_brick_stairs', rnd.choice(('north', 'south', 'east', 'west')))
            else:
                t.set(x, G + 1, z, S.mat(RUBBLE, x, G + 1, z))


def tower(t, cx, cz, rnd, variant, k):
    """A round tower of blackstone on the terrace, its top broken (lower where the dome comes down), a soul lantern inside;
    the chasm has taken its inner side where it reaches it."""
    radius = 3
    nz = S.Noise1D(rnd.randrange(1 << 30), scale=1.0, period=12)
    height = (9, 12, 7, 11)[(k + variant) % 4]
    for x in range(cx - radius, cx + radius + 1):
        for z in range(cz - radius, cz + radius + 1):
            d = math.hypot(x - cx, z - cz)
            if d > radius + 0.5 or t.get(x, G, z) in (None, 'minecraft:air') or not t.is_air(x, G + 1, z):
                continue
            if d > radius - 0.5:
                a = math.degrees(math.atan2(z - cz, x - cx)) % 360
                h = height - int(nz(a / 30.0) * 4)
                for y in range(G + 1, G + 1 + max(1, h)):
                    if not t.is_air(x, y, z):
                        break
                    t.set(x, y, z, S.mat(WALL, x, y, z) if (y - G) % 5 else 'obsidian')
            else:
                t.set(x, G, z, S.mat(TILE, x, G, z))
    # its doorway toward the middle
    dx = 1 if cx < C else -1
    for k2 in range(radius - 1, radius + 1):
        x = cx + dx * k2
        for y in (G + 1, G + 2, G + 3):
            if t.get(x, y, cz) not in (None, 'minecraft:air') and t.get(x, G, cz) not in (None, 'minecraft:air'):
                t.set(x, y, cz, 'air')
    if t.is_air(cx, G + 1, cz) and t.solid(cx, G, cz):
        t.lantern(cx, G + 1, cz)


def column(t, x, z):
    """An obsidian column from the terrace into the dome (it joins the shell)."""
    if t.get(x, G, z) in (None, 'minecraft:air') or on_axis(x, z, 3) or not t.is_air(x, G + 1, z):
        return
    for y in range(G + 1, H):
        if not t.is_air(x, y, z):
            break
        t.set(x, y, z, 'obsidian' if (y - G) % 6 else 'crying_obsidian')


def tunnel(t, ux, uz):
    """A tunnel from the terrace through the shell to the template's edge: 5 wide, 5 high, its floor at the hall's."""
    for k in range(int(CHASM_OUT) + 1, C + 1):
        x0, z0 = C + ux * k, C + uz * k
        for s in range(-TUNNEL, TUNNEL + 1):
            x, z = (x0 + s, z0) if uz else (x0, z0 + s)
            if not (0 <= x < W and 0 <= z < W):
                continue
            if t.get(x, G, z) is None or not t.is_air(x, G + 1, z):
                t.set(x, G, z, S.mat(FLOOR, x, G, z))
            for y in range(G + 1, G + 6):
                t.set(x, y, z, 'air')
            for y in (G - 1, G - 2):
                if t.get(x, y, z) is None:
                    t.set(x, y, z, S.mat(SHELL, x, y, z))


def gatehouse(t, rnd, variant):
    """The citadel's gate at the south tunnel's mouth: two square towers of blackstone and an arch over the way, a pair
    of soul lanterns on chains under it."""
    zg = C + int(DOME_R) - 4
    for sx in (-1, 1):
        x0 = C + sx * 4
        for x in range(x0 - 1, x0 + 2):
            for z in range(zg - 1, zg + 2):
                for y in range(G + 1, G + 11):
                    if not t.is_air(x, y, z):
                        break
                    t.set(x, y, z, S.mat(WALL, x, y, z) if (y - G) % 4 else 'obsidian')
    for x in range(C - 3, C + 4):
        for y in (G + 6, G + 7):
            if t.is_air(x, y, zg):
                t.set(x, y, zg, S.mat(WALL, x, y, zg))
    for x, f in ((C - 2, 'east'), (C + 2, 'west')):
        if t.is_air(x, G + 5, zg):
            t.stairs(x, G + 5, zg, 'polished_blackstone_brick_stairs', f, 'top')
    for x in (C - 1, C + 1):
        if t.is_air(x, G + 5, zg) and t.solid(x, G + 6, zg):
            t.chain(x, G + 5, zg)
            t.lantern(x, G + 4, zg, hanging=True)


AGING = {'minecraft:polished_blackstone_bricks': ('minecraft:cracked_polished_blackstone_bricks', 0.12),
         'minecraft:deepslate_tiles': ('minecraft:cracked_deepslate_tiles', 0.12)}


def age(t, rnd):
    salt = rnd.randrange(1 << 30)
    for (x, y, z), (name, props, tag) in list(t.blocks.items()):
        rule = AGING.get(name)
        if rule is None or props:
            continue
        h = ((x * 73856093) ^ (y * 19349663) ^ (z * 83492791) ^ salt) & 0xffffffff
        if ((h * 2654435761) & 0xffffffff) / 4294967296.0 < rule[1]:
            t.blocks[(x, y, z)] = (rule[0], props, tag)


# ====================================================================== galleries and outposts (rigid, carved, shelled)
def tube(t, z0, z1, floor_y=0, rnd=None, lanterns=True):
    """A gallery tube along z: floor at floor_y, 5 wide and 5 high inside, a shell of one block (walls of blackstone
    bricks, the rock's abyssal stone over them)."""
    for z in range(z0, z1 + 1):
        for x in range(0, 7):
            side = x in (0, 6)
            for y in range(floor_y, floor_y + 7):
                if y == floor_y:
                    t.set(x, y, z, S.mat(FLOOR, x, y, z) if not side else S.mat(SHELL, x, y, z))
                elif y == floor_y + 6:
                    t.set(x, y, z, S.mat(SHELL, x, y, z))
                elif side:
                    t.set(x, y, z, S.mat(WALL, x, y, z))
                else:
                    t.set(x, y, z, 'air')
        if z % 4 == 2:
            # an obsidian rib round the tube, a soul lantern hanging from it
            for y in range(floor_y + 1, floor_y + 6):
                t.set(1, y, z, 'obsidian')
                t.set(5, y, z, 'obsidian')
            for x in range(1, 6):
                t.set(x, floor_y + 5, z, 'obsidian')
            if lanterns:
                t.lantern(3, floor_y + 4, z, hanging=True)


def gallery(variant):
    """A gallery through the rock from a gate: (a) straight with a side niche, (b) across a chasm on a broken bridge, (c)
    half fallen in (a slope of rubble and a broken rib)."""
    rnd = random.Random(4100 + variant)
    length = (13, 15, 14)[variant]
    base = 6 if variant == 1 else 0
    t = Tpl(7, 7 + base, length)
    tube(t, 0, length - 1, base, rnd)
    if variant == 1:
        # a chasm across the gallery, 4 long and 6 deep; a bridge of slabs from the near side, broken a block short
        for z in range(5, 9):
            for x in range(1, 6):
                for y in range(1, base + 1):
                    t.set(x, y, z, 'air')
                t.set(x, 0, z, S.mat(RUBBLE, x, 0, z))
        for x in (2, 3, 4):
            for z in (5, 6):
                t.slab(x, base, z, 'polished_blackstone_brick_slab', 'top')
        t.set(3, 0, 7, 'crying_obsidian')
        for z in range(length):
            for x in range(7):
                for y in range(0, base):
                    if t.get(x, y, z) is None:
                        t.set(x, y, z, S.mat(SHELL, x, y, z))
        t.set(1, 1, 7, 'amethyst_cluster', facing='east', waterlogged='false')
        t.set(5, 2, 6, 'amethyst_cluster', facing='west', waterlogged='false')
    elif variant == 0:
        # a niche in the west wall with a seat of stairs, rubble along the walls
        for y in (1, 2):
            t.set(0, y, 8, 'air')
        t.stairs(0, 1, 8, 'polished_blackstone_brick_stairs', 'west')
        rubble_line(t, base, rnd)
    else:
        # the gallery half fallen in: a slope of rubble up the east wall, a fallen rib
        for z in range(4, 10):
            for x in range(3, 6):
                hh = max(0, (x - 2) - abs(z - 7) // 2)
                for y in range(1, 1 + hh):
                    t.set(x, y, z, S.mat(RUBBLE, x, y, z))
        for x in range(1, 4):
            t.set(x, 1, 11, 'obsidian')
        t.slab(2, 1, 3, 'polished_blackstone_brick_slab')
    seal(t, SHELL, 1)
    t.jigsaw(3, base, 0, 'north_up', PATH, GATE, 'minecraft:empty', 'minecraft:polished_blackstone_bricks')
    t.jigsaw(3, base, length - 1, 'south_up', PATH_END, DOOR, pool_id('outposts'), 'minecraft:polished_blackstone_bricks')
    return t


def rubble_line(t, base, rnd):
    for z in range(2, t.d - 2):
        for x in (1, 5):
            if rnd.random() < 0.25 and t.is_air(x, base + 1, z):
                t.slab(x, base + 1, z, 'polished_blackstone_brick_slab')


def vault_gallery(variant):
    """The north gallery to the reliquary (the vault's hall): as a straight gallery, its end socket to the reliquary."""
    t = gallery(variant)
    for (pos, orient, tag) in t.jigsaws():
        if tag['name'].endswith('path_end'):
            x, y, z = pos
            t.jigsaw(x, y, z, orient, PATH_END, DOOR, pool_id('vault_hall'), 'minecraft:polished_blackstone_bricks')
    return t


def room_shell(t, x0, x1, z0, z1, y0, y1, open_sides=()):
    """A carved room: floor at y0, ceiling at y1, walls round it; its inside air."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            edge = x in (x0, x1) or z in (z0, z1)
            for y in range(y0, y1 + 1):
                if y == y0:
                    t.set(x, y, z, S.mat(FLOOR, x, y, z) if not edge else S.mat(SHELL, x, y, z))
                elif y == y1:
                    t.set(x, y, z, S.mat(SHELL, x, y, z))
                elif edge:
                    t.set(x, y, z, S.mat(WALL, x, y, z))
                else:
                    t.set(x, y, z, 'air')


def exit_stub(t, x_mid, y0):
    """The outpost's far exit: a doorway in its south wall and a short passage to the template's edge, open at its end into
    whatever lies there: a cavern of the Abyss, or the rock, where it is a deliberate dead end (a soul lantern at its
    end, a slope of rubble against the rock: dug out this far and no farther)."""
    for z in range(t.d - 3, t.d):
        for x in range(x_mid - 2, x_mid + 3):
            side = abs(x - x_mid) == 2
            for y in range(y0, y0 + 5):
                if y == y0:
                    t.set(x, y, z, S.mat(FLOOR, x, y, z) if not side else S.mat(SHELL, x, y, z))
                elif y == y0 + 4 or side:
                    t.set(x, y, z, S.mat(WALL, x, y, z))
                else:
                    t.set(x, y, z, 'air')
    t.lantern(x_mid - 1, y0 + 1, t.d - 2)
    t.slab(x_mid + 1, y0 + 1, t.d - 1, 'polished_blackstone_brick_slab')
    t.set(x_mid, y0 + 1, t.d - 1, 'blackstone')


def guard_hall(variant):
    """An outpost: the wardens' guard hall, 13 x 13, columns of obsidian, a fallen rack, a tablet; two Void Wraiths."""
    rnd = random.Random(5100 + variant)
    t = Tpl(13, 9, 16)
    room_shell(t, 0, 12, 0, 12, 0, 8)
    for (x, z) in ((3, 3), (9, 3), (3, 9), (9, 9)):
        for y in range(1, 8):
            t.set(x, y, z, 'obsidian' if y % 3 else 'crying_obsidian')
    for x in (5, 6, 7):
        for y in (1, 2, 3):
            t.set(x, y, 0, 'air')
    t.tablet(11, 1, 6, 'west', 'abyss_citadel/wardens' if variant == 0 else 'abyss_citadel/chains')
    t.set(6, 1, 6, 'polished_blackstone')
    t.lantern(6, 2, 6)
    for (x, z) in ((2, 10), (10, 10), (2, 2)):
        t.set(x, 1, z, 'polished_blackstone_brick_wall')
    t.guardian(4, 1, 7, NS + ':void_wraith')
    t.guardian(8, 1, 5, NS + ':void_wraith')
    for z in range(2, 11):
        if rnd.random() < 0.3:
            t.slab(1, 1, z, 'polished_blackstone_brick_slab')
    exit_stub(t, 6, 0)
    for x in (5, 6, 7):
        for y in (1, 2, 3):
            t.set(x, y, 12, 'air')
    seal(t, SHELL, 1)
    t.jigsaw(6, 0, 0, 'north_up', DOOR, PATH_END, 'minecraft:empty', 'minecraft:polished_blackstone_bricks')
    return t


def shrine(variant):
    """An outpost: the shrine of the void, a round room with a great brazier and a tablet; a Void Wraith."""
    rnd = random.Random(5200 + variant)
    t = Tpl(13, 10, 16)
    for x in range(13):
        for z in range(13):
            d = math.hypot(x - 6, z - 6)
            if d > 6.5:
                continue
            for y in range(0, 10):
                if y == 0:
                    t.set(x, y, z, S.mat(FLOOR, x, y, z) if d < 5.5 else S.mat(SHELL, x, y, z))
                elif d >= 5.5 or y >= 8 - (1 if d > 4 else 0):
                    t.set(x, y, z, S.mat(WALL if y < 7 else SHELL, x, y, z))
                else:
                    t.set(x, y, z, 'air')
    for x in (5, 6, 7):
        for y in (1, 2, 3):
            t.set(x, y, 0, 'air')
            t.set(x, y, 1, 'air')
    for x in (5, 6, 7):
        t.set(x, 0, 0, S.mat(FLOOR, x, 0, 0))
        t.set(x, 0, 1, S.mat(FLOOR, x, 0, 1))
        t.set(x, 4, 0, S.mat(WALL, x, 4, 0))
        t.set(x, 4, 1, S.mat(WALL, x, 4, 1))
    brazier_big(t, 6, 6)
    t.tablet(6, 1, 10, 'north', 'abyss_citadel/throne' if variant == 0 else 'abyss_citadel/collapse')
    t.guardian(3, 1, 6, NS + ':void_wraith')
    exit_stub(t, 6, 0)
    for x in (5, 6, 7):
        for y in (1, 2, 3):
            t.set(x, y, 12, 'air')
            t.set(x, y, 11, 'air')
        t.set(x, 0, 11, S.mat(FLOOR, x, 0, 11))
        t.set(x, 0, 12, S.mat(FLOOR, x, 0, 12))
        t.set(x, 4, 11, S.mat(WALL, x, 4, 11))
        t.set(x, 4, 12, S.mat(WALL, x, 4, 12))
    seal(t, SHELL, 1)
    t.jigsaw(6, 0, 0, 'north_up', DOOR, PATH_END, 'minecraft:empty', 'minecraft:polished_blackstone_bricks')
    return t


def brazier_big(t, x, z):
    """The shrine's great brazier: a plinth, a ring of slabs, a void crystal (amethyst) on crying obsidian lit by a hidden
    light, amethyst round its foot."""
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            t.set(x + dx, 1, z + dz, 'polished_blackstone_bricks')
            if (dx, dz) != (0, 0):
                t.slab(x + dx, 2, z + dz, 'polished_blackstone_brick_slab')
    t.set(x, 2, z, 'crying_obsidian')
    t.set(x, 3, z, 'amethyst_cluster', facing='up', waterlogged='false')
    t.set(x, 4, z, 'light', level=15, waterlogged='false')
    for (dx, dz) in ((-2, 0), (2, 0), (0, -2), (0, 2)):
        t.set(x + dx, 1, z + dz, 'amethyst_cluster', facing='up', waterlogged='false')


def reliquary(variant):
    """The vault's hall: a room 13 x 13 with a stairwell at its back going down to the vault (a spiral shaft under it); the
    summoning tablet; a Void Wraith. Its floor is y 1 over a shell layer (y 0), through which the stair goes down."""
    rnd = random.Random(5300 + variant)
    t = Tpl(13, 9, 13)
    room_shell(t, 0, 12, 0, 12, 0, 8)
    for x in range(1, 12):
        for z in range(1, 12):
            t.set(x, 1, z, S.mat(TILE, x, 1, z))
            for y in range(2, 8):
                t.set(x, y, z, 'air')
    for x in (5, 6, 7):
        for y in (2, 3, 4):
            t.set(x, y, 0, 'air')
        t.set(x, 1, 0, S.mat(FLOOR, x, 1, 0))
    # the stairwell over the spiral's first steps (the shaft lies under x 3..9, z 5..11), a rail round it
    for x in (4, 5, 6):
        t.set(x, 1, 6, 'air')
        t.set(x, 0, 6, 'air')
    for x in range(3, 8):
        t.set(x, 2, 7, 'polished_blackstone_brick_wall')
    for (x, z) in ((7, 6), (7, 5), (3, 6), (3, 5)):
        t.set(x, 2, z, 'polished_blackstone_brick_wall')
    t.set(3, 2, 7, 'obsidian')
    t.set(7, 2, 5, 'obsidian')
    t.lantern(3, 3, 7)
    t.lantern(7, 3, 5)
    t.jigsaw(5, 0, 6, 'down_north', DOWN, TOP, pool_id('vault_stairs'), 'minecraft:air')
    t.tablet(1, 2, 3, 'east', 'abyss_citadel/sigil') if variant == 0 else t.tablet(11, 2, 3, 'west', 'abyss_citadel/sigil')
    for (x, z) in ((2, 10), (10, 10)):
        for y in range(2, 7):
            t.set(x, y, z, 'obsidian' if y < 6 else 'crying_obsidian')
    t.guardian(9, 2, 9, NS + ':void_wraith')
    seal(t, SHELL, 1)
    t.jigsaw(6, 1, 0, 'north_up', DOOR, PATH_END, 'minecraft:empty', 'minecraft:polished_blackstone_bricks')
    return t


# ====================================================================== the vault
SHAFT_RING = [(x, 1) for x in range(1, 6)] + [(5, z) for z in range(2, 6)] + [(x, 5) for x in range(4, 0, -1)] + \
    [(1, z) for z in range(4, 1, -1)]
VAULT_FLOOR = S.mix(('polished_deepslate', 5), ('deepslate_tiles', 4), ('cracked_deepslate_tiles', 2), ('obsidian', 1))
VAULT_WALL = S.mix(('polished_blackstone_bricks', 7), ('cracked_polished_blackstone_bricks', 3), ('blackstone', 2), ('obsidian', 1))


def facing_to(a, b):
    dx, dz = b[0] - a[0], b[1] - a[1]
    return {(1, 0): 'east', (-1, 0): 'west', (0, 1): 'south', (0, -1): 'north'}[(dx, dz)]


def vault_stairs():
    """A spiral shaft 7 x 7 under the reliquary: 16 steps round an obsidian core, down 16; the doorway at the bottom in its
    west wall."""
    t = Tpl(7, 17, 7)
    for x in range(7):
        for y in range(17):
            for z in range(7):
                core = 2 <= x <= 4 and 2 <= z <= 4
                t.set(x, y, z, 'obsidian' if core else S.mat(VAULT_WALL, x, y, z))
    for i, (x, z) in enumerate(SHAFT_RING):
        y = 16 - i
        for yy in range(y + 1, 17):
            t.set(x, yy, z, 'air')
        if i == 0:
            t.set(x, y, z, 'polished_deepslate')
        else:
            t.stairs(x, y, z, 'polished_deepslate_stairs', facing_to((x, z), SHAFT_RING[i - 1]))
    for z in (2, 3, 4):
        for y in (1, 2, 3):
            t.set(0, y, z, 'air')
    for (x, y, z) in ((2, 4, 3), (3, 8, 4), (4, 12, 3)):
        t.set(x, y, z, 'crying_obsidian')
    t.jigsaw(2, 16, 1, 'up_north', TOP, DOWN, 'minecraft:empty', 'minecraft:air')
    t.jigsaw(0, 1, 3, 'west_up', OUT, IN, pool_id('vault_entry'), 'minecraft:air')
    return t


def room(w, h, d, exits, rnd, ceiling='polished_blackstone_bricks'):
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


def void_veins(t, rnd, n=6):
    for _ in range(n):
        x, z = rnd.randrange(t.w), rnd.randrange(t.d)
        for y in range(rnd.randint(1, 3)):
            if t.solid(x, y, z) and (x in (0, t.w - 1) or z in (0, t.d - 1) or y == 0):
                t.set(x, y, z, 'crying_obsidian' if rnd.random() < 0.35 else 'obsidian')


def ante(variant):
    rnd = random.Random(6100 + variant)
    exits = [('south', pool_id('vault_rooms'))] if variant == 0 else [('east', pool_id('vault_rooms'))]
    t = room(11, 7, 11, exits, rnd)
    for (x, z) in ((2, 2), (8, 2), (2, 8), (8, 8)):
        for y in range(1, 6):
            t.set(x, y, z, 'obsidian' if y % 4 else 'crying_obsidian')
    t.lantern(5, 5, 5, hanging=True)
    if variant == 0:
        t.tablet(9, 1, 5, 'west', 'abyss_citadel/wardens')
        t.chest(1, 1, 5, 'east', LOOT)
        t.chest(1, 1, 6, 'east', LOOT)
        t.guardian(5, 1, 7, NS + ':void_wraith')
    else:
        t.tablet(5, 1, 9, 'north', 'abyss_citadel/wardens')
        t.chest(1, 1, 8, 'east', LOOT)
        t.chest(1, 1, 2, 'east', LOOT)
        t.guardian(3, 1, 5, NS + ':void_wraith')
    void_veins(t, rnd)
    return t


def corridor(variant):
    rnd = random.Random(6200 + variant)
    exit_side = ('south', 'east', 'west')[variant]
    t = room(5, 5, 7 if variant == 0 else 5, [(exit_side, pool_id('vault_rooms'))], rnd)
    t.lantern(2, 3, 3 if variant == 0 else 2, hanging=True)
    if variant == 0:
        t.set(1, 1, 2, 'blackstone')
        t.slab(3, 1, 4, 'polished_blackstone_brick_slab')
    void_veins(t, rnd, 3)
    return t


def ossuary():
    """The wardens' ossuary: niches with skulls, two chests; two Void Wraiths."""
    rnd = random.Random(6301)
    t = room(11, 7, 11, [], rnd)
    for x in (2, 4, 6, 8):
        for z in (1, 9):
            t.set(x, 2, z, 'skeleton_skull', rotation=0 if z == 1 else 8)
            t.set(x, 1, z, 'polished_blackstone_bricks')
    t.chest(5, 1, 9, 'north', LOOT)
    t.chest(9, 1, 5, 'west', LOOT)
    t.tablet(1, 1, 5, 'east', 'abyss_citadel/throne')
    t.lantern(5, 5, 5, hanging=True)
    t.guardian(4, 1, 5, NS + ':void_wraith')
    t.guardian(6, 1, 6, NS + ':void_wraith')
    void_veins(t, rnd, 8)
    return t


def chain_hall():
    """The chain hall: chains hanging from the ceiling over an empty cage of obsidian (it held something once)."""
    rnd = random.Random(6302)
    t = room(13, 8, 9, [('south', pool_id('vault_corridors'))], rnd)
    for x in (4, 8):
        for z in (3, 5):
            for y in (1, 2, 3):
                t.set(x, y, z, 'iron_bars' if y < 3 else 'obsidian')
    for x in range(4, 9):
        for z in range(3, 6):
            t.set(x, 4, z, 'obsidian')
    for (x, z) in ((2, 2), (10, 2), (2, 6), (10, 6)):
        for y in range(4, 7):
            t.chain(x, y, z)
        t.lantern(x, 3, z, hanging=True)
    t.tablet(6, 1, 1, 'south', 'abyss_citadel/chains')
    t.chest(11, 1, 4, 'west', LOOT)
    t.guardian(3, 1, 4, NS + ':void_wraith')
    void_veins(t, rnd, 6)
    return t


def scriptorium():
    """The wardens' scriptorium: lecterns of blackstone, a chest, a tablet; a Void Wraith."""
    rnd = random.Random(6303)
    t = room(11, 8, 11, [('east', pool_id('vault_corridors'))], rnd)
    for (x, z) in ((3, 3), (7, 3), (3, 7), (7, 7)):
        t.set(x, 1, z, 'polished_blackstone_brick_wall')
        t.slab(x, 2, z, 'polished_blackstone_slab')
    for y in range(1, 5):
        t.set(5, y, 5, 'obsidian' if y < 4 else 'crying_obsidian')
    t.tablet(5, 1, 8, 'north', 'abyss_citadel/collapse')
    t.chest(1, 1, 1, 'south', LOOT)
    t.guardian(7, 1, 5, NS + ':void_wraith')
    t.lantern(2, 1, 8)
    t.lantern(8, 1, 2)
    void_veins(t, rnd, 6)
    return t


def cap():
    t = Tpl(3, 4, 1)
    for x in range(3):
        for y in range(4):
            t.set(x, y, 0, ('polished_blackstone_bricks', ABYSSAL, 'obsidian')[(x + y) % 3])
    t.jigsaw(1, 1, 0, 'north_up', IN, OUT, 'minecraft:empty', 'minecraft:polished_blackstone_bricks')
    return t


# ====================================================================== processors, pools, structure
def processors():
    # No foundation (the hall carves its own space in the rock, its shell is its foundation), no cover, no skirt, no
    # terrain matching (the ceiling: RUIN-GUIDE "Dimensions with a ceiling"). The cracking is baked in (age()).
    D.processor_list(P + 'core', [])
    D.processor_list(P + 'ruin', [D.rules(D.rule('polished_blackstone_bricks', 'cracked_polished_blackstone_bricks', 0.12))])
    D.processor_list(P + 'vault', [D.rules(D.rule('polished_blackstone_bricks', 'cracked_polished_blackstone_bricks', 0.15),
                                           D.rule('deepslate_tiles', 'cracked_deepslate_tiles', 0.15))])


def main():
    counts = {}

    def save(t, name):
        counts[name] = t.write(P + name)

    for v in range(3):
        save(core(v), 'core_%s' % 'abc'[v])
        save(gallery(v), 'gallery_%s' % 'abc'[v])
    for v in range(2):
        save(vault_gallery(v), 'vault_gallery_%s' % 'ab'[v])
        save(guard_hall(v), 'guard_hall_%s' % 'ab'[v])
        save(shrine(v), 'shrine_%s' % 'ab'[v])
        save(reliquary(v), 'reliquary_%s' % 'ab'[v])
        save(ante(v), 'vault_ante_%s' % 'ab'[v])
    save(vault_stairs(), 'vault_stairs')
    for v in range(3):
        save(corridor(v), 'vault_corridor_%s' % 'abc'[v])
    save(ossuary(), 'vault_ossuary')
    save(chain_hall(), 'vault_chain_hall')
    save(scriptorium(), 'vault_scriptorium')
    save(cap(), 'vault_cap')

    processors()
    core_p, ruin_p, vault_p = P + 'core', P + 'ruin', P + 'vault'
    D.pool(P + 'core', [D.element(P + 'core_' + v, 1, core_p) for v in 'abc'])
    D.pool(P + 'wings', [D.element(P + 'gallery_' + v, 1, ruin_p) for v in 'abc'])
    D.pool(P + 'vault_wing', [D.element(P + 'vault_gallery_' + v, 1, ruin_p) for v in 'ab'])
    D.pool(P + 'outposts', [D.element(P + n, 1, ruin_p) for n in ('guard_hall_a', 'guard_hall_b', 'shrine_a', 'shrine_b')])
    D.pool(P + 'vault_hall', [D.element(P + 'reliquary_' + v, 1, ruin_p) for v in 'ab'])
    D.pool(P + 'vault_stairs', [D.element(P + 'vault_stairs', 1, vault_p)])
    D.pool(P + 'vault_entry', [D.element(P + 'vault_ante_' + v, 1, vault_p) for v in 'ab'], fallback=P + 'vault_caps')
    D.pool(P + 'vault_corridors', [D.element(P + 'vault_corridor_a', 2, vault_p), D.element(P + 'vault_corridor_b', 1, vault_p),
                                   D.element(P + 'vault_corridor_c', 1, vault_p)], fallback=P + 'vault_caps')
    D.pool(P + 'vault_rooms', [D.element(P + n, 1, vault_p) for n in ('vault_ossuary', 'vault_chain_hall', 'vault_scriptorium')],
           fallback=P + 'vault_caps')
    D.pool(P + 'vault_caps', [D.element(P + 'vault_cap', 1, vault_p)])

    # fixed_y: the hall's floor at y 16 (the Abyss: caverns from -40 to 104, bedrock under -59 and over 122; the hall's
    # dome reaches 46, its vault about -10). The biome is the Abyss everywhere: only the biome counts at a fixed height.
    D.ruin_structure(SID, P + 'core', size=9, max_distance=80, terrain='none', ground_level=G, site={
        'search_radius': 0, 'search_step': 8, 'fixed_y': FIXED_Y, 'water': 'any', 'biome_share': 0.9, 'core_radius': 24, 'outer_radius': 0})
    D.structure_set(SID, 32, 12, 715265001)
    D.tags(SID, BIOMES)
    print('abyss citadel:', len(counts), 'templates,', sum(counts.values()), 'blocks')
    for k, v in counts.items():
        print('  %-22s %6d' % (k, v))
    checks.run()


if __name__ == '__main__':
    main()
