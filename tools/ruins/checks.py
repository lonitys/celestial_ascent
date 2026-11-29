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
    if n.endswith('amethyst_cluster') or n.endswith('amethyst_bud'):
        return [H[OPPOSITE[facing]]] if facing else None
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
    if errors:
        print('ruin checks FAILED:')
        for e in errors:
            print('  ' + e)
        sys.exit(1)
    print('ruin checks passed: %d templates (grounded, supported), %d with block_rot (rot-safe), %d path elements (terrain_steps first)'
          % (len(WRITTEN), sum(1 for l in WRITTEN if any(pl in rot_lists for pl, _ in used_with.get(l, set()))),
             sum(1 for e in D.ELEMENTS if e[2] == 'terrain_matching')))
