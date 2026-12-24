"""Checks every template and pool a ruin script wrote (call checks.run() at the end of main()). It exits with a report
when anything fails, so a ruin with floaters or a broken processor order never ships.

Checks
  grounded      every block is connected (face to face, through blocks) to the template's bottom layer: nothing hovers
                over a gap or stands on nothing (allow an exception with Tpl.allow_floating(x, y, z)).
  supported     blocks that hang on another one (lanterns, torches, chains, carpets, snow layers, buttons, ladders, vines,
                signs, amethyst) have a block where they hang from.
  rot-safe      for pieces whose processor list has block_rot: nothing that needs support stands on a block the rot may
                take (#celestialascent:ruin_fragile), and with every such block gone the rest is still grounded (no
                lantern on a wall rail, no roof held up by a rail).
  path order    terrain_matching pieces have celestialascent:terrain_steps first in their processor list (it pairs blocks
                with their template positions and puts the path on the real ground).
  gravity       sand, gravel, concrete powder, anvils, scaffolding and dragon eggs have a block right under them (water,
                air, structure void, a plant, snow layers, roots or sprouts there let them fall: every block 1.21 calls
                replaceable); pointed dripstone has its support (under a standing one, over a hanging one: the supported
                check). A block on the bottom layer stands on the world's ground, except in a piece marked over_void.
  fluids        water, lava and waterlogged blocks cannot spill: nothing beside or under them is template air, a plant or
                a block the flow washes away (torches, flowers, rails, buttons, redstone, carpets, snow layers), and none
                touches structure void or the template's edge (the world's block, likely air there), unless the template is
                marked open_water (a piece placed in the sea, which keeps it). Lava has no flammable block (wood, leaves,
                wool, hay, ...) beside it or up to 3 above it within a block (its random ticks set fire there).
  over void     in a piece marked over_void (Tpl.over_void: a bridge between sky islands) the bottom layer stands on
                nothing: no gravity block, fluid or block that needs a block under it on that layer.
  jigsaws       every jigsaw with a pool names a pool this run wrote (or one on disk), that pool (or its fallback) holds a
                jigsaw named like its target, and vertical jigsaws meet one facing the other way (down onto up).
  core edge     a core (an element of a ruin's start pool) keeps its bottom layer off the template's sides, except at its
                sockets (3 blocks either side of a jigsaw on that side): no square outline.
  Hanging signs hang from the block above (wall hanging signs from a block beside them), they are not standing signs.
  legacy pools  a ruin never writes a pool id the one-piece generators still write for old worlds (make_shrines.py,
                make_capital.py, make_star_structures.py: LEGACY_POOLS): its new starts get new ids under ruins/<key>/.
"""
import json
import os
import sys

import data as D
from tpl import NS, WRITTEN

H = {'north': (0, 0, -1), 'south': (0, 0, 1), 'east': (1, 0, 0), 'west': (-1, 0, 0), 'up': (0, 1, 0), 'down': (0, -1, 0)}
OPPOSITE = {'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east', 'up': 'down', 'down': 'up'}


def _air(name):
    return name is None or name == 'minecraft:air' or name == 'minecraft:cave_air' or name == 'minecraft:structure_void'


def fragile_names():
    """The name tests of #celestialascent:ruin_fragile, read from the generated tag (tags resolved by name)."""
    path = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src', 'generated', 'resources',
                                         'data', NS, 'tags', 'block', 'ruin_fragile.json'))
    with open(path, encoding='utf-8') as f:
        values = json.load(f)['values']
    tests = []
    for v in values:
        if v == '#minecraft:stairs':
            tests.append(lambda n: n.endswith('_stairs'))
        elif v == '#minecraft:slabs':
            tests.append(lambda n: n.endswith('_slab'))
        elif v == '#minecraft:walls':
            tests.append(lambda n: n.endswith('_wall') and not any(k in n for k in ('torch', 'sign', 'banner', 'head', 'skull', 'fan')))
        elif v.startswith('#'):
            raise SystemExit('checks: unknown tag in ruin_fragile: ' + v)
        else:
            tests.append(lambda n, v=v: n == v)
    return lambda n: n is not None and any(t(n) for t in tests)


def supports_of(name, props):
    """Where a block hangs from (offsets), all of which must hold a block; None for blocks that need no support. A list of
    alternatives ('any') is returned as ('any', [offsets])."""
    n = name.split(':', 1)[1] if ':' in name else name
    facing = props.get('facing')
    if n in ('lantern', 'soul_lantern'):
        return [H['up']] if props.get('hanging') == 'true' else [H['down']]
    if n == 'chain':
        axis = props.get('axis', 'y')
        if axis == 'y':
            return ('any', [H['up'], H['down']])
        return ('any', [H['east'], H['west']] if axis == 'x' else [H['north'], H['south']])
    if n.endswith('_wall_hanging_sign'):
        # hangs from a block on either end of its board (WallHangingSignBlock: clockwise or counterclockwise of facing)
        if not facing:
            return None
        cw = {'north': 'east', 'east': 'south', 'south': 'west', 'west': 'north'}
        return ('any', [H[cw[facing]], H[OPPOSITE[cw[facing]]]])
    if n.endswith('_hanging_sign'):
        return [H['up']]  # hangs from the block above: not a standing sign
    if n == 'pointed_dripstone':
        return [H['up']] if props.get('vertical_direction', 'up') == 'down' else [H['down']]
    if n in ('torch', 'soul_torch', 'redstone_torch') or n.endswith('_carpet') or n == 'snow' or n.endswith('candle') \
            or n.endswith('_pressure_plate') or n == 'flower_pot' or n.startswith('potted_') or n.endswith('_sign') and 'wall' not in n \
            or n.endswith('_banner') and 'wall' not in n or n in ('rail', 'powered_rail', 'detector_rail', 'activator_rail'):
        return [H['down']]
    if n in ('wall_torch', 'soul_wall_torch', 'redstone_wall_torch', 'ladder') or n.endswith('_wall_sign') or n.endswith('_wall_banner'):
        return [H[OPPOSITE[facing]]] if facing else None
    if n.endswith('_button') or n == 'lever':
        face = props.get('face', 'wall')
        if face == 'floor':
            return [H['down']]
        if face == 'ceiling':
            return [H['up']]
        return [H[OPPOSITE[facing]]] if facing else None
    if n.endswith('amethyst_cluster') or n.endswith('amethyst_bud') or n == 'star_crystal':
        return [H[OPPOSITE[facing]]] if facing else None  # the Fallen Stars' star crystal is an amethyst cluster block
    if n in ('vine', 'glow_lichen'):
        faces = [d for d in ('north', 'south', 'east', 'west', 'up', 'down') if props.get(d) == 'true']
        return ('any', [H[d] for d in faces]) if faces else None
    return None


def grounded(t, removed=lambda n: False):
    """Positions of blocks not connected to the bottom layer (with the blocks for which removed(name) is true taken out)."""
    solid = {p for p, b in t.blocks.items() if not _air(b[0]) and not removed(b[0])}
    seen = {p for p in solid if p[1] == 0}
    stack = list(seen)
    while stack:
        x, y, z = stack.pop()
        for dx, dy, dz in H.values():
            q = (x + dx, y + dy, z + dz)
            if q in solid and q not in seen:
                seen.add(q)
                stack.append(q)
    return sorted(p for p in solid - seen if p not in t.floating_ok)


def rot_floaters(t, fragile):
    """Blocks that could float when the rot takes any of the fragile blocks: with every fragile block gone the rest must
    still be grounded, and each fragile block must touch that rest (or stand on the bottom layer), so no fragile block
    hangs on another fragile one."""
    bad = grounded(t, fragile)
    solid = {p for p, b in t.blocks.items() if not _air(b[0]) and not fragile(b[0])}
    held = solid - set(bad)
    for (x, y, z), (name, _, _) in t.blocks.items():
        if _air(name) or not fragile(name) or y == 0 or (x, y, z) in t.floating_ok:
            continue
        if not any((x + dx, y + dy, z + dz) in held for dx, dy, dz in H.values()):
            bad.append((x, y, z))
    return sorted(bad)


def unsupported(t, fragile=None):
    """Blocks that hang on nothing (or, with fragile, on a block the rot may take)."""
    bad = []
    for (x, y, z), (name, props, _) in t.blocks.items():
        if _air(name):
            continue
        need = supports_of(name, props)
        if need is None:
            continue
        alternatives = need[1] if isinstance(need, tuple) else None
        offsets = alternatives if alternatives is not None else need

        def ok(o):
            other = t.get(x + o[0], y + o[1], z + o[2])
            if _air(other):
                return False
            return fragile is None or not fragile(other)
        if alternatives is not None:
            if not any(ok(o) for o in offsets):
                bad.append((x, y, z, name))
        elif not all(ok(o) for o in offsets):
            bad.append((x, y, z, name))
    return sorted(bad)


# ---------------------------------------------------------------------- gravity
GRAVITY = ('sand', 'red_sand', 'gravel', 'suspicious_sand', 'suspicious_gravel', 'anvil', 'chipped_anvil', 'damaged_anvil',
           'scaffolding', 'dragon_egg')
# What a falling block falls through: FallingBlock.isFree is air, fire, fluids and BlockState.canBeReplaced(), the
# replaceable flag, which 1.21.1 sets for these blocks (Blocks.java: .replaceable()). Snow layers have it at every height.
FREE = ('minecraft:water', 'minecraft:lava', 'minecraft:fire', 'minecraft:soul_fire', 'minecraft:short_grass', 'minecraft:tall_grass',
        'minecraft:fern', 'minecraft:large_fern', 'minecraft:dead_bush', 'minecraft:seagrass', 'minecraft:tall_seagrass',
        'minecraft:vine', 'minecraft:glow_lichen', 'minecraft:bubble_column', 'minecraft:light', 'minecraft:snow',
        'minecraft:hanging_roots', 'minecraft:crimson_roots', 'minecraft:warped_roots', 'minecraft:nether_sprouts')


def falls(name):
    n = name.split(':', 1)[1] if ':' in name else name
    return n in GRAVITY or n.endswith('_concrete_powder')


def _free(block):
    """Whether a falling block would fall through this template entry (None: structure void, the world's block)."""
    if block is None or _air(block[0]):
        return True
    return block[0] in FREE


def unsupported_gravity(t):
    """Gravity blocks with nothing to rest on right under them (structure void counts as nothing: the world's block there
    is likely air). Scaffolding may lean on scaffolding beside it instead."""
    bad = []
    for (x, y, z), (name, props, _) in t.blocks.items():
        if _air(name) or not falls(name) or y == 0 and not t.over_void:
            continue
        if not _free(t.getp(x, y - 1, z)):  # under the bottom layer of an over_void piece: nothing (None)
            continue
        if name == 'minecraft:scaffolding' and any(t.get(x + dx, y, z + dz) == 'minecraft:scaffolding'
                                                    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            continue
        bad.append((x, y, z, name))
    return sorted(bad)


# ---------------------------------------------------------------------- fluids
ALWAYS_WET = ('minecraft:water', 'minecraft:lava', 'minecraft:bubble_column', 'minecraft:seagrass', 'minecraft:tall_seagrass',
              'minecraft:kelp', 'minecraft:kelp_plant')


def wet(name, props):
    return name in ALWAYS_WET or props.get('waterlogged') == 'true'


def washed(name):
    """Blocks a flow washes away (they do not block motion and hold no fluid): torches, flowers, saplings, crops, rails,
    buttons, levers, redstone, pressure plates, carpets, snow layers, cobwebs, mushrooms, flower pots."""
    n = name.split(':', 1)[1] if ':' in name else name
    return (n.endswith('torch') or n.endswith('_sapling') or n.endswith('_button') or n.endswith('_pressure_plate') or n.endswith('_carpet')
            or n.endswith('_tulip') or n.startswith('potted_') or n.endswith('rail') or n.endswith('_fungus') or n.endswith('_mushroom')
            or n in ('dandelion', 'poppy', 'blue_orchid', 'allium', 'azure_bluet', 'oxeye_daisy', 'cornflower', 'lily_of_the_valley',
                     'wither_rose', 'torchflower', 'pink_petals', 'sunflower', 'lilac', 'rose_bush', 'peony', 'pitcher_plant', 'spore_blossom',
                     'wheat', 'carrots', 'potatoes', 'beetroots', 'sweet_berry_bush', 'nether_wart', 'lever', 'redstone_wire', 'repeater',
                     'comparator', 'tripwire', 'tripwire_hook', 'snow', 'cobweb', 'flower_pot', 'mangrove_propagule', 'cave_vines',
                     'cave_vines_plant', 'twisting_vines', 'weeping_vines', 'sugar_cane', 'bamboo_sapling'))


WOODS = ('oak', 'spruce', 'birch', 'jungle', 'acacia', 'dark_oak', 'mangrove', 'cherry', 'bamboo')


def flammable(name):
    """Blocks fire burns (lava's random ticks set fire next to them): overworld wood, leaves, wool, hay and the like (not
    crimson or warped wood)."""
    n = name.split(':', 1)[1] if ':' in name else name
    bare = n[len('stripped_'):] if n.startswith('stripped_') else n
    not_burning = ('_sapling', '_button', '_door', '_trapdoor', '_pressure_plate', '_sign', '_propagule')
    return (any(bare.startswith(w + '_') for w in WOODS) and not bare.endswith(not_burning)
            or n.endswith('_leaves') or n.endswith('_wool') or n.endswith('_carpet')
            or n in ('bookshelf', 'chiseled_bookshelf', 'hay_block', 'scaffolding', 'tnt', 'vine', 'dried_kelp_block', 'target', 'lectern',
                     'composter', 'beehive', 'bee_nest', 'barrel', 'loom', 'cartography_table', 'fletching_table', 'smithing_table',
                     'crafting_table', 'coal_block', 'azalea', 'flowering_azalea', 'moss_block', 'glow_lichen', 'short_grass', 'tall_grass',
                     'fern', 'large_fern', 'dead_bush'))


def lava_fire(t):
    """Lava with a flammable block beside it or up to 3 above it within a block (LavaFluid.randomTick lights fire on air
    there and over flammable blocks round the lava)."""
    bad = []
    for (x, y, z), (name, props, _) in t.blocks.items():
        if name != 'minecraft:lava':
            continue
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                for dy in range(-1, 4):
                    other = t.get(x + dx, y + dy, z + dz)
                    if other is not None and flammable(other):
                        bad.append((x, y, z, other, (x + dx, y + dy, z + dz)))
                        break
                else:
                    continue
                break
            else:
                continue
            break
    return sorted(bad)


def spills(t):
    """Fluids that can run out: into template air or a plant beside or under them (always), or into structure void or past
    the template's edge, where the world's block decides (unless the template is open_water). The bottom layer rests on
    the world's ground, so nothing is checked under it."""
    bad = []
    for (x, y, z), (name, props, _) in t.blocks.items():
        if not wet(name, props):
            continue
        for d in ('north', 'south', 'east', 'west', 'down'):
            if d == 'down' and y == 0 and not t.over_void:
                continue
            dx, dy, dz = H[d]
            q = (x + dx, y + dy, z + dz)
            other = t.blocks.get(q)
            if not t.inside(*q) or other is None or other[0] == 'minecraft:structure_void':
                if t.open_water and not (t.over_void and q[1] < 0):
                    continue
                bad.append((x, y, z, name, d, 'open'))
                break
            if other[0] in ('minecraft:air', 'minecraft:cave_air') or (other[0] in FREE and not wet(other[0], other[1])):
                bad.append((x, y, z, name, d, 'into ' + other[0].split(':')[1]))
                break
            if washed(other[0]) and not wet(other[0], other[1]):
                bad.append((x, y, z, name, d, 'washes out ' + other[0].split(':')[1]))
                break
    return sorted(bad)


def void_floor(t):
    """In a piece over the void: bottom-layer blocks that need a block under them (torches, carpets, standing lanterns,
    snow layers): nothing is there."""
    if not t.over_void:
        return []
    bad = []
    for (x, y, z), (name, props, _) in t.blocks.items():
        if y != 0 or _air(name):
            continue
        need = supports_of(name, props)
        offsets = need[1] if isinstance(need, tuple) else (need or [])
        if offsets and all(o == H['down'] for o in offsets):
            bad.append((x, y, z, name))
    return sorted(bad)


# ---------------------------------------------------------------------- jigsaws
def _front(orientation):
    return orientation.split('_', 1)[0]


def _pool_on_disk(pool):
    import tpl
    ns, path = pool.split(':', 1)
    return os.path.exists(os.path.join(tpl.DATA, ns, 'worldgen', 'template_pool', path + '.json'))


def jigsaw_errors(written, pools):
    """Jigsaws whose pool is missing, whose target name no jigsaw of that pool (or its fallback) carries, or whose vertical
    connection can never meet (a down jigsaw needs an up one, and the other way round)."""
    errors = []

    def sockets(pool, seen):
        """(name, front) of every jigsaw in the templates of a pool and its fallback; None if a template is unknown."""
        if pool in seen or pool == 'minecraft:empty':
            return []
        seen.add(pool)
        p = pools.get(pool)
        if p is None:
            return None
        out = []
        for loc in p['elements']:
            t = written.get(loc)
            if t is None:
                return None  # a template this run did not write: its jigsaws cannot be read here
            out += [(tag['name'], _front(orient)) for _, orient, tag in t.jigsaws()]
        more = sockets(p['fallback'], seen)
        return None if more is None else out + more

    for location, t in sorted(written.items()):
        short = location.split(':', 1)[1]
        for (x, y, z), orient, tag in sorted(t.jigsaws(), key=lambda j: j[0]):
            pool, target, front = tag['pool'], tag['target'], _front(orient)
            if pool == 'minecraft:empty':
                continue
            where = '%s jigsaw at %d %d %d' % (short, x, y, z)
            if pool not in pools and not _pool_on_disk(pool):
                errors.append('%s: pool %s does not exist' % (where, pool))
                continue
            if target == 'minecraft:empty':
                errors.append('%s: pool %s but no target name (nothing can attach)' % (where, pool))
                continue
            found = sockets(pool, set()) if pool in pools else None
            if found is None:
                continue  # a pool from another run: its templates are not known here
            named = [f for n, f in found if n == target]
            if not named:
                errors.append('%s: no jigsaw named %s in pool %s (or its fallback)' % (where, target, pool))
            elif front in ('up', 'down'):
                if OPPOSITE[front] not in named:
                    errors.append('%s: faces %s, but every %s in %s faces %s (a vertical joint needs one facing %s)'
                                  % (where, front, target, pool, '/'.join(sorted(set(named))), OPPOSITE[front]))
            elif all(f in ('up', 'down') for f in named):
                errors.append('%s: faces %s, but every %s in %s is vertical' % (where, front, target, pool))
    return errors


# ---------------------------------------------------------------------- core edge
SOCKET_HALF = 3


def core_edge(t):
    """Bottom-layer blocks of a core on the template's sides, other than at its sockets (within SOCKET_HALF of a jigsaw on
    the same side, along that side)."""
    sockets = [(x, z) for (x, y, z), _, _ in t.jigsaws()]
    bad = []
    for (x, y, z), (name, _, _) in t.blocks.items():
        if y != 0 or _air(name):
            continue
        sides = [s for s, on in (('w', x == 0), ('e', x == t.w - 1), ('n', z == 0), ('s', z == t.d - 1)) if on]
        if not sides:
            continue
        ok = any((s in 'we' and jx == x and abs(jz - z) <= SOCKET_HALF) or (s in 'ns' and jz == z and abs(jx - x) <= SOCKET_HALF)
                 for jx, jz in sockets for s in sides)
        if not ok:
            bad.append((x, z))
    return sorted(bad)


def cores(starts, pools):
    """Template locations of every core: the elements of the ruins' start pools."""
    out = set()
    for s in starts:
        out.update(pools.get(s, {}).get('elements', []))
    return out


# ---------------------------------------------------------------------- legacy pools
def legacy_pools():
    """The pool ids the one-piece generators keep writing for worlds from before Ruins 2.0 (their LEGACY_POOLS)."""
    import make_capital
    import make_shrines
    import make_star_structures
    return set(make_shrines.LEGACY_POOLS) | set(make_capital.LEGACY_POOLS) | set(make_star_structures.LEGACY_POOLS)


def legacy_errors(pools, legacy):
    """Pools this run wrote under a legacy id: the generator and the ruin script would overwrite each other's file."""
    return ['pool %s is a legacy pool (written for old worlds by the one-piece generator): give the ruin\'s new starts new '
            'pool ids under ruins/<key>/' % p for p in sorted(pools) if p in legacy]


def run():
    """Runs every check over what this script wrote; exits with a report on failure."""
    errors = []
    fragile = fragile_names()
    rot_lists = {name for name, procs in D.LISTS.items() if any(p.get('processor_type') == 'minecraft:block_rot' for p in procs)}
    used_with = {}
    for location, plist, projection in D.ELEMENTS:
        used_with.setdefault(location, set()).add((plist, projection))
    for location, t in sorted(WRITTEN.items()):
        short = location.split(':', 1)[1]
        floaters = grounded(t)
        if floaters:
            errors.append('%s: %d blocks not grounded, e.g. %s' % (short, len(floaters), floaters[:6]))
        hanging = unsupported(t)
        if hanging:
            errors.append('%s: %d blocks hang on nothing, e.g. %s' % (short, len(hanging), hanging[:6]))
        loose = unsupported_gravity(t)
        if loose:
            errors.append('%s: %d gravity blocks with nothing under them, e.g. %s' % (short, len(loose), loose[:6]))
        leaks = spills(t)
        if leaks:
            errors.append('%s: %d fluids can spill, e.g. %s' % (short, len(leaks), leaks[:4]))
        fire = lava_fire(t)
        if fire:
            errors.append('%s: %d lava blocks can set fire to flammable blocks, e.g. %s' % (short, len(fire), fire[:4]))
        void = void_floor(t)
        if void:
            errors.append('%s (over_void): %d bottom-layer blocks stand on nothing, e.g. %s' % (short, len(void), void[:6]))
        lists = used_with.get(location, set())
        if any(pl in rot_lists for pl, _ in lists):
            on_fragile = unsupported(t, fragile)
            if on_fragile:
                errors.append('%s (block_rot): %d blocks hang on blocks the rot may take, e.g. %s' % (short, len(on_fragile), on_fragile[:6]))
            after_rot = rot_floaters(t, fragile)
            if after_rot:
                errors.append('%s (block_rot): %d blocks could float when the rot takes fragile blocks, e.g. %s' % (short, len(after_rot), after_rot[:6]))
    for location, plist, projection in D.ELEMENTS:
        if projection != 'terrain_matching':
            continue
        procs = D.LISTS.get(plist)
        if procs is None:
            errors.append('%s: terrain_matching with processor list %s, which this run did not write' % (location, plist))
        elif not procs or procs[0].get('processor_type') != NS + ':terrain_steps':
            errors.append('%s: terrain_matching, but %s does not start with %s:terrain_steps' % (location, plist, NS))
    errors += jigsaw_errors(WRITTEN, D.POOLS)
    errors += legacy_errors(D.POOLS, legacy_pools())
    core_set = cores(D.STARTS, D.POOLS)
    for location in sorted(core_set):
        t = WRITTEN.get(location)
        touching = core_edge(t) if t is not None else []
        if touching:
            errors.append('%s (core): %d bottom-layer blocks on the template sides outside the sockets, e.g. %s'
                          % (location.split(':', 1)[1], len(touching), touching[:6]))
    if errors:
        print('ruin checks FAILED:')
        for e in errors:
            print('  ' + e)
        sys.exit(1)
    print('ruin checks passed: %d templates (grounded, supported, gravity, fluids), %d with block_rot (rot-safe), %d path elements '
          '(terrain_steps first), %d jigsaws (paired), %d cores (edge)'
          % (len(WRITTEN), sum(1 for l in WRITTEN if any(pl in rot_lists for pl, _ in used_with.get(l, set()))),
             sum(1 for e in D.ELEMENTS if e[2] == 'terrain_matching'), sum(len(t.jigsaws()) for t in WRITTEN.values()), len(core_set)))
