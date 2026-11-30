"""Structure templates for the ruins: a block grid with jigsaws, chests, tablets and entities, written as NBT.

Conventions: x = east, z = south, y = up; y = 0 is a piece's bottom layer. Pieces are authored facing NORTH (their
front, where the jigsaw that attaches them sits, is the z = 0 side). Block names may omit "minecraft:"; properties are
keyword arguments (``t.set(1, 0, 1, 'stone_brick_stairs', facing='north')``). Fence, wall and pane connections are
computed when the template is written (structure placement skips shape updates).
"""
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))
import nbt  # noqa: E402

NS = 'celestialascent'
DATA = os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'data')

H4 = ('north', 'east', 'south', 'west')
CW = {'north': 'east', 'east': 'south', 'south': 'west', 'west': 'north', 'up': 'up', 'down': 'down'}
OPP = {'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east', 'up': 'down', 'down': 'up'}
STEP = {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}


def full(name):
    return name if ':' in name else 'minecraft:' + name


def rot_facing(f, r):
    for _ in range(r % 4):
        f = CW[f]
    return f


def rot_xz(x, z, w, d, r):
    """A position in a w x d footprint turned r quarter turns clockwise (the footprint becomes d x w for odd r)."""
    for _ in range(r % 4):
        x, z, w, d = d - 1 - z, x, d, w
    return x, z


# Every template this run wrote (location 'celestialascent:ruins/frost/core_a' -> Tpl), for checks.run().
WRITTEN = {}


class Tpl:
    """A template of w x h x d blocks. Unset positions are structure void (they keep the world's block)."""

    def __init__(self, w, h, d):
        self.w, self.h, self.d = w, h, d
        self.blocks = {}      # (x, y, z) -> (name, props, nbt or None)
        self.entities = []    # (x, y, z, nbt)
        self.floating_ok = set()  # positions checks.run accepts as not grounded (explicit exceptions)
        # True for a piece placed in water (a submerged tide room): its fluids may touch structure void and the template's
        # edge, where the sea around it keeps them. Fluids next to template air spill all the same (checks.run).
        self.open_water = False
        # True for a piece placed over the void (a sky island's bridge, a debris island, an island rim): its bottom layer
        # stands on nothing, so checks.run treats under it as open (no gravity block, fluid or block standing on what is
        # under the bottom layer).
        self.over_void = False

    def allow_floating(self, x, y, z):
        """Marks a block that may stand unconnected to the bottom layer (checks.run reports every other one)."""
        self.floating_ok.add((x, y, z))

    # ------------------------------------------------------------------ basic edits
    def inside(self, x, y, z):
        return 0 <= x < self.w and 0 <= y < self.h and 0 <= z < self.d

    def set(self, x, y, z, name, nbt_=None, **props):
        if self.inside(x, y, z):
            self.blocks[(x, y, z)] = (full(name), {k: str(v).lower() for k, v in props.items()}, nbt_)

    def put(self, x, y, z, block):
        """Sets a (name, props, nbt) triple as returned by getp."""
        if self.inside(x, y, z) and block is not None:
            self.blocks[(x, y, z)] = block

    def get(self, x, y, z):
        b = self.blocks.get((x, y, z))
        return b[0] if b else None

    def getp(self, x, y, z):
        return self.blocks.get((x, y, z))

    def clear(self, x, y, z):
        self.blocks.pop((x, y, z), None)

    def is_air(self, x, y, z):
        return self.get(x, y, z) == 'minecraft:air'

    def empty(self, x, y, z):
        """Air or structure void."""
        n = self.get(x, y, z)
        return n is None or n == 'minecraft:air'

    def solid(self, x, y, z):
        n = self.get(x, y, z)
        return n is not None and is_full(n)

    def box(self, x0, y0, z0, x1, y1, z1, name, **props):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    self.set(x, y, z, name, **props)

    def air(self, x0, y0, z0, x1, y1, z1):
        self.box(x0, y0, z0, x1, y1, z1, 'air')

    def walls(self, x0, y0, z0, x1, y1, z1, name, **props):
        """The sides of a box (no top or bottom)."""
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.set(x, y, z0, name, **props)
                self.set(x, y, z1, name, **props)
            for z in range(z0, z1 + 1):
                self.set(x0, y, z, name, **props)
                self.set(x1, y, z, name, **props)

    def column(self, x, z, y0, y1, name, **props):
        for y in range(y0, y1 + 1):
            self.set(x, y, z, name, **props)

    def top(self, x, z):
        """Height of the highest non-air block of a column, or -1."""
        for y in range(self.h - 1, -1, -1):
            if not self.empty(x, y, z):
                return y
        return -1

    # ------------------------------------------------------------------ common blocks
    def stairs(self, x, y, z, name, facing, half='bottom'):
        self.set(x, y, z, name, facing=facing, half=half, shape='straight', waterlogged='false')

    def slab(self, x, y, z, name, kind='bottom'):
        self.set(x, y, z, name, type=kind, waterlogged='false')

    def lantern(self, x, y, z, hanging=False, soul=True):
        self.set(x, y, z, 'soul_lantern' if soul else 'lantern', hanging=hanging, waterlogged='false')

    def chain(self, x, y, z):
        self.set(x, y, z, 'chain', axis='y', waterlogged='false')

    def chest(self, x, y, z, facing, loot):
        """A chest that rolls loot table ``loot`` (a resource location) when first opened."""
        self.set(x, y, z, 'chest', nbt_={'id': 'minecraft:chest', 'LootTable': loot}, facing=facing, type='single', waterlogged='false')

    def tablet(self, x, y, z, facing, lore):
        """A lore tablet whose inscription is ``lore`` (an id of guide.LoreEntries); its face toward ``facing``."""
        self.set(x, y, z, NS + ':lore_tablet', nbt_={'id': NS + ':lore_tablet', 'Lore': lore}, facing=facing)

    def mob(self, x, y, z, eid, **extra):
        """A persistent mob standing at the block (x, y, z) (y: the block its feet are in)."""
        tag = {'id': full(eid), 'PersistenceRequired': nbt.Byte(1)}
        tag.update(extra)
        self.entities.append((x, y, z, tag))

    def guardian(self, x, y, z, eid):
        """A vault guardian: a persistent mob; mod minions get "Guardian" (no boss, keeps watch where placed)."""
        extra = {'Guardian': nbt.Byte(1)} if full(eid).startswith(NS + ':') else {}
        self.mob(x, y, z, eid, **extra)

    def jigsaw(self, x, y, z, orientation, name, target, pool, final='minecraft:air', joint='aligned'):
        """A jigsaw connector. orientation: '<facing>_up' for horizontal ones, 'down_<top>' / 'up_<top>' for vertical
        ones. name and target are short socket names ('ruin/gate' -> celestialascent:ruin/gate); pool a full id or
        'minecraft:empty'; final the block left in its place (a block state string)."""
        def rl(s):
            return s if ':' in s else NS + ':' + s
        self.set(x, y, z, 'jigsaw', nbt_={
            'id': 'minecraft:jigsaw', 'name': rl(name), 'target': rl(target) if target != 'empty' else 'minecraft:empty',
            'pool': pool, 'final_state': final, 'joint': joint, 'placement_priority': 0, 'selection_priority': 0},
            orientation=orientation)

    # ------------------------------------------------------------------ composition
    def stamp(self, sub, ox, oy, oz, r=0, keep_jigsaws=False, over_air=True):
        """Copies a sub-template in, turned r quarter turns clockwise, its corner at (ox, oy, oz). Its structure void
        keeps what is here; with over_air False its air does too."""
        for (x, y, z), (name, props, tag) in sub.blocks.items():
            if name == 'minecraft:jigsaw' and not keep_jigsaws:
                fs = tag['final_state']
                name, props, tag = full(fs.split('[')[0]), {}, None
            if name == 'minecraft:air' and not over_air:
                continue
            nx, nz = rot_xz(x, z, sub.w, sub.d, r)
            p = dict(props)
            if 'facing' in p:
                p['facing'] = rot_facing(p['facing'], r)
            if 'axis' in p and r % 2 == 1 and p['axis'] in ('x', 'z'):
                p['axis'] = 'z' if p['axis'] == 'x' else 'x'
            if 'orientation' in p:
                a, b = p['orientation'].split('_')
                p['orientation'] = rot_facing(a, r) + '_' + rot_facing(b, r)
            self.put(ox + nx, oy + y, oz + nz, (name, p, tag))
        for (x, y, z, tag) in sub.entities:
            nx, nz = rot_xz(x, z, sub.w, sub.d, r)
            self.entities.append((ox + nx, oy + y, oz + nz, tag))

    # ------------------------------------------------------------------ queries for tests and reports
    def count(self, name):
        return sum(1 for b in self.blocks.values() if b[0] == full(name))

    def jigsaws(self):
        return [(p, b[1]['orientation'], b[2]) for p, b in self.blocks.items() if b[0] == 'minecraft:jigsaw']

    # ------------------------------------------------------------------ output
    def write(self, rel):
        """Writes data/celestialascent/structure/<rel>.nbt. Returns the number of blocks."""
        real = {}
        for pos, (name, props, tag) in self.blocks.items():
            if (name.endswith('_log') or name.endswith('_wood') or 'pillar' in name or name.endswith('basalt')
                    or name.endswith('hay_block') or name.endswith('bone_block')) and 'axis' not in props:
                props = dict(props, axis='y')
            real[pos] = (name, props, tag)
        connect(real)
        palette, index, bl = [], {}, []
        for (x, y, z), (r, props, tag) in sorted(real.items(), key=lambda kv: (kv[0][1], kv[0][2], kv[0][0])):
            key = (r, tuple(sorted(props.items())))
            if key not in index:
                e = {'Name': r}
                if props:
                    e['Properties'] = dict(props)
                index[key] = len(palette)
                palette.append(e)
            bl.append((x, y, z, index[key], tag))
        WRITTEN[NS + ':' + rel] = self
        path = os.path.join(DATA, NS, 'structure', rel + '.nbt')
        os.makedirs(os.path.dirname(path), exist_ok=True)
        write_nbt(path, nbt.structure((self.w, self.h, self.d), palette, bl, entities=list(self.entities)))
        return len(bl)


def write_nbt(path, root):
    """nbt.write, but reproducible: no timestamp in the gzip header, so unchanged templates stay byte-identical."""
    import gzip
    import struct
    out = bytearray()
    out += struct.pack('>bH', nbt.TAG_COMPOUND, 0)
    nbt._payload(root, out)
    with open(path, 'wb') as f, gzip.GzipFile(fileobj=f, mode='wb', mtime=0, filename='') as g:
        g.write(bytes(out))


# ---------------------------------------------------------------------- connections
NON_FULL = ('stairs', 'slab', 'fence', '_wall', 'pane', 'iron_bars', 'door', 'trapdoor', ':air', 'water', 'lava', 'lantern',
            'torch', 'leaves', 'short_grass', 'fern', 'bush', '_bed', 'chest', 'carpet', 'banner', 'rod', 'chain', 'campfire',
            'cluster', 'bud', 'anvil', 'bell', 'ladder', 'potted', 'jigsaw', 'button', 'plate', 'sign', 'cauldron', 'lectern',
            'candle', 'celestialascent:', 'pickle', 'kelp', 'vine', 'gate', 'snow', 'skull', 'head', 'pot', 'grindstone')


# The mod's own full blocks (every other celestialascent block counts as not full: tablets, altars, crystals). Opt-in per
# generator (use_mod_full_blocks(); R-2c's star ruins): walls connect to them and solid() counts them, which changes the
# output of a generator that uses them without knowing (lane B's Abyss citadel stays as it was).
FULL_MOD = ('celestialascent:starstone', 'celestialascent:starlit_starstone', 'celestialascent:starstone_bricks',
            'celestialascent:stardust_ore', 'celestialascent:star_gate_frame', 'celestialascent:abyssal_stone',
            'celestialascent:void_essence_ore')
_full_mod = False


def use_mod_full_blocks(on=True):
    """Count FULL_MOD as full blocks from now on in this process (a generator calls it before it builds)."""
    global _full_mod
    _full_mod = on


def is_full(real):
    if real is None:
        return False
    if _full_mod and real in FULL_MOD:
        return True
    if real in ('minecraft:snow_block', 'minecraft:powder_snow'):
        return real == 'minecraft:snow_block'
    return not any(k in real for k in NON_FULL)


def kind(real):
    if real is None:
        return None
    if real.endswith('_fence'):
        return 'fence'
    if real.endswith('_fence_gate'):
        return 'gate'
    if real.endswith('_wall') and 'banner' not in real and 'sign' not in real and 'torch' not in real:
        return 'wall'
    if real.endswith('_pane') or real.endswith('iron_bars'):
        return 'pane'
    return None


def connect(real_blocks):
    """Fence, wall and pane connections from the neighbours."""
    for (x, y, z), (real, props, tag) in list(real_blocks.items()):
        k = kind(real)
        if k not in ('fence', 'wall', 'pane'):
            continue
        n = {}
        for d, (dx, dz) in STEP.items():
            other = real_blocks.get((x + dx, y, z + dz))
            o = other[0] if other else None
            ok = kind(o)
            if k == 'fence':
                c = ok in ('fence', 'gate') or (is_full(o) and ok is None)
            elif k == 'wall':
                c = ok in ('wall', 'pane', 'gate') or (is_full(o) and ok is None)
            else:
                c = ok in ('pane', 'wall') or (is_full(o) and ok is None)
            n[d] = c
        props = dict(props)
        if k == 'wall':
            above = real_blocks.get((x, y + 1, z))
            straight = (n['north'] and n['south'] and not n['east'] and not n['west']) or \
                       (n['east'] and n['west'] and not n['north'] and not n['south'])
            for d in H4:
                props[d] = 'low' if n[d] else 'none'
            props['up'] = 'false' if straight and not (above and above[0] != 'minecraft:air') else 'true'
        else:
            for d in H4:
                props[d] = 'true' if n[d] else 'false'
        props['waterlogged'] = 'false'
        real_blocks[(x, y, z)] = (real, props, tag)
