"""Weapons and tools: sword, battleaxe and multitool for the five tiers, five evolution stages each.

Shapes are built in diagonal coordinates so every blade and haft is a clean 45-degree band:
s = x + y (across the blade, small = upper-left = lit side) and t = x - y (along it, towards the
top-right tip). Parts paint material *roles* into a 16x16 grid; an outline is added around the
interior, then each tier maps the roles to its armor set's palette and adds its own ornament
(titan shard facets, imperial gold inlay, stellar stars, void cracks, ascendant rainbow).

Titan swords and battleaxes get a second, grey layer (gem + fuller) that the game tints with the
element colour, so one sprite set serves all four elements.

Stage IV adds glowing parts by kind (the sword a second edge line on its dark side and gems at the guard's tips, the
battleaxe a second line inside its cutting edge and a glowing edge on its back spike, the multitool a glowing pick point
and spade tip), a fourth sparkle and stronger tier ornaments (a fourth Stellar star, a third Titan facet, the Imperial
inlay in glowing gold, the Void cracks' bright cores), which from IV on may lie on the glowing lines too (a Stellar star
there in the set's gold); stage V a bright tip (the sword's point, the battleaxe's spike, a spot on the multitool's
spade) and a soft glow ring hugging the silhouette (Roles.halo: a light, translucent tint of the tier's aura colour, so
it reads as light on a dark background and stays soft on a light one; on titan blades it sits white on the tinted layer,
so it takes the element's colour at full brightness). Stages I-III are drawn exactly as before.

Outputs textures/item/weapons/<tier>_<kind>_<stage>.png (+ _gem_<stage> for titan sword/battleaxe) for the weapons that have no
3D look yet (weapons3d/build.py writes the others' icons, from their models), textures/item/celestial_oil.png,
textures/mob_effect/steadfast.png and preview/weapons.png.
"""
import math
import sys

from common import *

sys.path.append(os.path.join(HERE, 'weapons3d'))
import build  # noqa: E402

AXIS = 15  # s of the weapon's axis: the diagonal from (1,14) to (14,1)
TIERS = ['titan', 'imperial', 'stellar', 'void', 'ascendant']
KINDS = ['sword', 'battleaxe', 'multitool']
STAGES = (1, 2, 3, 4, 5)


def by_stage(stage, *values):
    """A stage's value from a row that starts at stage I, its last value carried on to stage V: by_stage(4, 3, 4, 5) is 5.
    A stage outside STAGES raises."""
    if stage not in STAGES:
        raise ValueError(f"no stage {stage}")
    return values[min(stage, len(values)) - 1]


def st(x, y):
    return x + y, x - y


class Roles:
    """16x16 grid of role characters (None = empty)."""

    def __init__(self):
        self.r = [[None] * 16 for _ in range(16)]

    def get(self, x, y):
        return self.r[y][x] if 0 <= x < 16 and 0 <= y < 16 else None

    def set(self, x, y, role):
        if 0 <= x < 16 and 0 <= y < 16:
            self.r[y][x] = role

    def at(self, s, t, role):
        """Set (or clear, role None) the pixel at diagonal coordinates (s, t) if it exists (s and t of equal parity)."""
        if (s + t) % 2:
            return
        x, y = (s + t) // 2, (s - t) // 2
        if 0 <= x < 16 and 0 <= y < 16:
            self.r[y][x] = role

    def role_st(self, s, t):
        if (s + t) % 2:
            return None
        return self.get((s + t) // 2, (s - t) // 2)

    def paint(self, fn):
        """fn(s, t) -> role or None for every pixel; None leaves the pixel as it is."""
        for y in range(16):
            for x in range(16):
                s, t = st(x, y)
                role = fn(s, t)
                if role is not None:
                    self.r[y][x] = role

    def outline(self, role='o'):
        adds = []
        for y in range(16):
            for x in range(16):
                if self.r[y][x] is not None:
                    continue
                for dx, dy in N4:
                    v = self.get(x + dx, y + dy)
                    if v is not None and v not in ('o', 'w', 'a'):
                        adds.append((x, y))
                        break
        for x, y in adds:
            self.r[y][x] = role

    def halo(self, role='a', soft='A'):
        """Soft glow ring outside the outline (stage V): beside it the ring (``role``), at its corners only a fainter
        pixel (``soft``), so the ring stays continuous along diagonal edges and hugs the silhouette."""
        adds = []
        for y in range(16):
            for x in range(16):
                if self.r[y][x] is not None:
                    continue
                if any(self.get(x + dx, y + dy) == 'o' for dx, dy in N4):
                    adds.append((x, y, role))
                elif any(self.get(x + dx, y + dy) == 'o' for dx, dy in N8):
                    adds.append((x, y, soft))
        for x, y, r in adds:
            self.r[y][x] = r


# ----------------------------------------------------------------------------- shapes

def sword(stage, tier):
    R = Roles()
    blade_top = 11

    def blade(s, t):
        if -1 <= t <= blade_top and AXIS - 1 <= s <= AXIS + 1:
            if s == AXIS - 1:
                return 'l' if t <= 1 else 'e'
            if s == AXIS:
                return 'm' if t <= 3 else 'l'
            return 'd'
        if t == blade_top + 1 and s in (AXIS - 1, AXIS + 1):
            return 'e' if s == AXIS - 1 else 'l'
        if t == blade_top + 2 and s == AXIS:
            return 'e'
        return None

    R.paint(blade)
    if tier == 'void':
        # a jagged notch near the tip and a serrated back edge
        for t in (4, 8):
            R.at(AXIS + 2, t, 'd')
    if tier == 'ascendant' and stage >= 2:
        for t in range(1, blade_top):
            if t % 3 == 0:
                R.at(AXIS - 2, t, 'e')

    # crossguard (perpendicular band), wider with each stage
    gl = by_stage(stage, 3, 4, 5)

    def guard(s, t):
        if t in (-3, -2) and abs(s - AXIS) <= gl:
            return 'T' if t == -2 else 't'
        return None

    R.paint(guard)
    if stage >= 2 or tier in ('imperial', 'ascendant'):
        # wing tips swept towards the blade
        for side in (-1, 1):
            s = AXIS + side * gl
            R.at(s, -1, 'T')
            if stage >= 3:
                R.at(s + side * -1, 0, 'T') if tier != 'void' else R.at(s, -4, 't')
    if tier == 'stellar':
        # star-shaped guard: points along the axis
        R.at(AXIS, -1, 'T')
        R.at(AXIS, -5, 't')
    # grip and pommel
    R.paint(lambda s, t: ('h' if s == AXIS else 'k') if -10 <= t <= -4 and s in (AXIS, AXIS + 1) else None)
    if tier == 'imperial' or stage >= 2:
        for t in (-5, -8):
            R.at(AXIS + (t % 2 == 0), t, 'T')  # wrap bands on the grip
    R.paint(lambda s, t: ('T' if s <= AXIS else 't') if t in (-12, -11) and AXIS - 1 <= s <= AXIS + 2 else None)

    if tier == 'titan' and stage == 1:
        R.at(AXIS, -3, 'g')  # the titan core gem, from the start
        R.at(AXIS - 1, -2, 'G')
    if stage >= 2:
        # fuller: a glowing line down the middle of the blade, longer at stage III
        top = blade_top - 2 if stage == 2 else blade_top
        R.paint(lambda s, t: 'f' if s == AXIS and 1 <= t <= top else None)
        # gem in the guard
        R.at(AXIS, -3, 'g')
        R.at(AXIS - 1, -2, 'G')
        R.at(AXIS + 1, -2, 'g')
    if stage >= 3:
        R.paint(lambda s, t: 'E' if s == AXIS - 1 and 2 <= t <= blade_top else None)
        R.at(AXIS - 1, -12, 'g')  # pommel gem
        R.at(AXIS, -11, 'G')
    if stage >= 4:
        # a second glowing edge line on the dark side, gems at the guard's tips
        R.paint(lambda s, t: 'E' if s == AXIS + 1 and 3 <= t <= blade_top - 1 else None)
        R.at(AXIS - gl, -2, 'g')
        R.at(AXIS + gl, -2, 'g')
    if stage >= 5:
        R.at(AXIS, blade_top + 2, 'G')  # a bright tip
    R.outline()
    return R


def battleaxe(stage, tier):
    R = Roles()
    haft_top = 9 if stage < 3 else 10
    R.paint(lambda s, t: ('h' if s == AXIS else 'k') if -12 <= t <= haft_top and s in (AXIS, AXIS + 1) else None)
    R.paint(lambda s, t: ('T' if s <= AXIS else 't') if t in (-13, -12) and AXIS - 1 <= s <= AXIS + 2 else None)
    # spike on top of the haft
    R.paint(lambda s, t: ('l' if s == AXIS else 'm') if haft_top - 1 <= t <= haft_top and s in (AXIS, AXIS + 1) else None)
    R.at(AXIS, haft_top + 1, 'e')

    # the head fans out from a narrow neck at the haft to a long curved cutting edge (upper-left)
    span = {14: (3, 6), 13: (2, 7), 12: (1, 8), 11: (0, 8), 10: (-1, 8), 9: (-1, 7)}
    if stage >= 2:
        span.update({11: (-1, 9), 10: (-2, 8), 9: (-2, 8)})  # horns
    if stage >= 3:
        span.update({8: (0, 5)})
    edge_s = min(span)

    def blade(s, t):
        if s not in span:
            return None
        lo, hi = span[s]
        if not lo <= t <= hi:
            return None
        # the cutting edge: outermost pixel of each t column
        outer = min(ss for ss, (a, b) in span.items() if a <= t <= b)
        if s == outer:
            return 'e'
        if s == outer + 1:
            return 'l'
        if s >= AXIS - 1:
            return 'd'
        return 'm' if t <= 3 else 'l' if t >= hi - 1 else 'm'

    R.paint(blade)
    if tier == 'void':
        R.at(edge_s + 1, 3, None)  # notch in the edge
        R.at(edge_s, 4, None)
    # collar where the head meets the haft
    for t in range(2, 8):
        R.at(AXIS + 2, t, 'T' if t % 2 == 0 else 't')
    if tier == 'titan' and stage == 1:
        R.at(AXIS, 5, 'g')
        R.at(AXIS + 1, 4, 'G')
    if stage >= 2:
        # back spike, a second smaller bit at stage III
        spike = {3: 1, 4: 2, 5: 3, 6: 2, 7: 1} if stage == 2 else {2: 1, 3: 2, 4: 3, 5: 4, 6: 4, 7: 2, 8: 1}

        def back(s, t):
            if t not in spike or s <= AXIS + 2:
                return None
            far = AXIS + 2 + spike[t]
            if s > far:
                return None
            return ('E' if stage >= 4 else 'e') if s == far else 'm' if s == far - 1 else 'd'

        R.paint(back)
        R.at(AXIS, 5, 'g')
        R.at(AXIS + 1, 4, 'G')
        R.at(AXIS + 1, 6, 'g')
    if stage >= 3:
        def edge(s, t):
            if s in span and span[s][0] <= t <= span[s][1]:
                outer = min(ss for ss, (a, b) in span.items() if a <= t <= b)
                if s == outer + 1 and 0 <= t <= 7:
                    return 'E'
            return None

        R.paint(edge)
        for t in (-6, -9):
            R.at(AXIS + (t % 2 == 0), t, 'T')
    if stage >= 4:
        # a second glowing line inside the cutting edge
        def inner(s, t):
            if s in span and span[s][0] <= t <= span[s][1]:
                outer = min(ss for ss, (a, b) in span.items() if a <= t <= b)
                if s == outer + 3 and 1 <= t <= 6:
                    return 'E'
            return None

        R.paint(inner)
    if stage >= 5:
        R.at(AXIS, haft_top + 1, 'G')  # a bright spike tip
    R.outline()
    return R


def multitool(stage, tier):
    R = Roles()
    R.paint(lambda s, t: ('h' if s == AXIS else 'k') if -12 <= t <= 8 and s in (AXIS, AXIS + 1) else None)
    R.paint(lambda s, t: ('T' if s <= AXIS else 't') if t in (-13, -12) and AXIS - 1 <= s <= AXIS + 2 else None)

    # pick: a long thin point on the upper-left, bending towards the handle
    pick = {14: (4, 6), 13: (4, 6), 12: (4, 5), 11: (3, 5), 10: (3, 4), 9: (2, 3), 8: (2, 2)}
    if stage == 1:
        pick.pop(8)
    # axe bit on the lower-right, widening to its edge
    bit = {17: (3, 6), 18: (2, 7), 19: (1, 7), 20: (1, 8)} if stage < 3 else {17: (3, 6), 18: (2, 7), 19: (1, 8), 20: (0, 8), 21: (1, 7)}

    def head(s, t):
        if s in pick and pick[s][0] <= t <= pick[s][1]:
            lo, hi = pick[s]
            return 'e' if t == hi else 'l' if t == hi - 1 else 'm'
        if s in bit and bit[s][0] <= t <= bit[s][1]:
            lo, hi = bit[s]
            if s == max(bit):
                return 'e'
            return 'l' if t >= hi - 1 else 'm' if s >= max(bit) - 1 else 'd'
        return None

    R.paint(head)
    R.paint(lambda s, t: ('T' if t % 2 == 0 else 't') if AXIS <= s <= AXIS + 1 and 3 <= t <= 7 else None)

    # shovel spade on top, on a short neck: wide shoulders, rounded point
    rows = {10: (AXIS - 2, AXIS + 3), 11: (AXIS - 2, AXIS + 2), 12: (AXIS - 1, AXIS + 1), 13: (AXIS, AXIS)}

    def spade(s, t):
        if t in rows and rows[t][0] <= s <= rows[t][1]:
            lo, hi = rows[t]
            if s == lo or t == 13:
                return 'e'
            return 'd' if s == hi else 'l' if t >= 12 else 'm'
        return None

    R.paint(spade)
    if tier == 'titan' and stage == 1:
        R.at(AXIS, 5, 'g')
        R.at(AXIS + 1, 4, 'G')
    if stage >= 2:
        R.at(AXIS, 5, 'g')
        R.at(AXIS + 1, 4, 'G')
        R.at(AXIS + 1, 6, 'g')
        R.paint(lambda s, t: 'T' if t == 10 and s in (AXIS, AXIS + 1) else None)
    if stage >= 3:
        R.paint(lambda s, t: 'E' if (s == max(bit) - 1 and 1 <= t <= 7) or (t == 12 and s == AXIS) else None)
        R.at(9, 3, 'E')
        R.at(10, 4, 'E')
        for t in (-6, -9):
            R.at(AXIS + (t % 2 == 0), t, 'T')
    if stage >= 4:
        # the pick's point and the spade's tip glow
        R.at(14, 6, 'E')
        R.at(13, 5, 'E')
        R.at(AXIS, 13, 'E')
    if stage >= 5:
        R.at(AXIS - 1, 12, 'G')
    R.outline()
    return R


SHAPES = {'sword': sword, 'battleaxe': battleaxe, 'multitool': multitool}

# ----------------------------------------------------------------------------- palettes

# The stage V glow ring's opacity (role 'a'): its colour is a light tint of the tier's aura, so the ring reads as light on
# a dark background and stays soft on a light one or the inventory slot's grey.
HALO_ALPHA = 160
# The ring's fainter corner pixels (role 'A': touching the outline only diagonally), on every tier and on the element layer.
HALO_DIAG_ALPHA = 60

PAL = {
    'titan': dict(o='#1a2036', e='#ffffff', l='#cfe6f8', m='#9cc0e0', d='#6286b4', E='#ffffff',
                  T='#9aa6bc', t='#5a6680', h='#56607a', k='#343c52', g='#d8eeff', G='#ffffff', f='#bfe4ff',
                  x='#e690f0', y='#8ff0ff', w='#ffffff', a=(217, 241, 255, HALO_ALPHA)),
    'imperial': dict(o='#140a20', e='#c9a8f4', l='#7c58b8', m='#5a3e90', d='#3a2662', E='#f0d8ff',
                     T='#f2c84a', t='#b07c1c', h='#3a2856', k='#24183a', g='#c47cff', G='#f4dcff', f='#ffd860',
                     x='#ffe890', y='#e8b0ff', w='#fff4c0', a=(233, 209, 255, HALO_ALPHA)),
    'stellar': dict(o='#070c24', e='#a8d0ff', l='#4676d8', m='#2c50a8', d='#1a3070', E='#e8f6ff',
                    T='#f0cc60', t='#b08a2c', h='#22306a', k='#141c46', g='#9fd8ff', G='#ffffff', f='#cfeaff',
                    x='#ffffff', y='#ffe9a0', w='#ffffff', a=(213, 233, 255, HALO_ALPHA)),
    'void': dict(o='#060309', e='#6a4890', l='#3e2858', m='#2a1a3e', d='#1a0f28', E='#ff7cf0',
                 T='#6e3a96', t='#40205c', h='#2a1838', k='#180c22', g='#ff40e0', G='#ffc0f6', f='#ff48e8',
                 x='#ff3ce0', y='#ffb0f4', w='#ffd0fa', a=(255, 181, 245, HALO_ALPHA)),
    'ascendant': dict(o='#5a4218', e='#ffffff', l='#fff4d6', m='#f2dca8', d='#d0aa64', E='#ffffff',
                      T='#ffd860', t='#c8902a', h='#f0e2c0', k='#c8a870', g='#7ff0ff', G='#ffffff', f='#ff9ce8',
                      x='#7ff0ff', y='#ff9ce8', w='#ffffff', a=(255, 245, 213, HALO_ALPHA)),
}
RAINBOW = ['#ff7f9c', '#ffb86c', '#fff07a', '#8cff9a', '#7ff0ff', '#9cb4ff', '#d49cff']


def colour(tier, role, s, t, stage):
    p = PAL[tier]
    if tier == 'ascendant' and role in ('f', 'E', 'g'):
        # every colour: a rainbow running along the blade
        return hexc(RAINBOW[(t + (s if role == 'g' else 0)) % len(RAINBOW)])
    if tier == 'titan' and role == 'e' and stage >= 2 and t % 4 == 1:
        return hexc(p['y'])  # shard iridescence on the edge
    if role == 'A':
        return p['a'][:3] + (HALO_DIAG_ALPHA,)  # the glow ring's fainter corner
    return hexc(p[role])


# ----------------------------------------------------------------------------- tier ornament

# The role of a Stellar star on a glowing line (stage IV on): the set's gold.
STAR_ON_LINE = 'T'


def check_even(coords):
    """Stage IV's ornament coordinates, each of even parity (Roles.at draws no pixel at an odd one)."""
    for s, t in coords:
        if (s + t) % 2:
            raise ValueError(f"ornament at ({s}, {t}): odd parity, no pixel")
    return coords


def ornament(R, tier, kind, stage, log=None):
    """Tier-specific details painted over the shape (blade pixels only). ``log``, if given, collects the spots the
    ornament tries ('tried') and the (s, t) of every pixel it draws ('landed': its Roles.at call drew a pixel, whatever
    role lay there before), for check_ornaments."""
    blade = {'e', 'l', 'm', 'd'}

    def on_blade(s, t):
        # from stage IV the blade's glowing lines carry the ornament too (they cover most of a sword's blade)
        return R.role_st(s, t) in (blade | {'E', 'f'} if stage >= 4 else blade)

    def tried(s, t):
        if log is not None:
            log['tried'].add((s, t))

    def draw(s, t, role):
        R.at(s, t, role)
        if log is not None and R.role_st(s, t) == role:
            log['landed'].add((s, t))

    if tier == 'stellar':
        stars = {'sword': [(AXIS, 4), (AXIS + 1, 8), (AXIS - 1, 6)], 'battleaxe': [(11, 4), (12, 7), (10, 6)],
                 'multitool': [(AXIS + 4, 4), (12, 4), (AXIS - 1, 9)]}[kind]
        if stage >= 4:
            stars = stars + check_even({'sword': [(AXIS + 1, 10)], 'battleaxe': [(11, 3)], 'multitool': [(18, 6)]}[kind])
        for i, (s, t) in enumerate(stars[:stage + 1]):
            tried(s, t)
            if on_blade(s, t):
                # a white star on a glowing line would vanish: there it is the set's gold
                draw(s, t, STAR_ON_LINE if R.role_st(s, t) in ('E', 'f') else 'x')
    if tier == 'void':
        cracks = {'sword': [(AXIS + 1, 3), (AXIS, 4), (AXIS + 1, 5), (AXIS - 1, 8), (AXIS, 9), (AXIS + 1, 10)],
                  'battleaxe': [(13, 3), (12, 4), (11, 5), (12, 6), (11, 7), (10, 8)],
                  'multitool': [(AXIS + 3, 5), (AXIS + 4, 6), (AXIS + 5, 5), (12, 4), (11, 3)]}[kind]
        n = by_stage(stage, 3, 5, 6)
        for s, t in cracks[:n]:
            tried(s, t)
            if on_blade(s, t) or R.role_st(s, t) == 'f':
                draw(s, t, 'x')
        if stage >= 3:
            for s, t in cracks[:2 if stage == 3 else 4]:
                tried(s, t)
                draw(s, t, 'y')
    if tier == 'imperial':
        # gold inlay along the spine
        inlay = {'sword': [(AXIS + 1, t) for t in range(0, 10, 2)], 'battleaxe': [(AXIS - 2, t) for t in range(1, 9, 2)],
                 'multitool': [(AXIS + 3, t) for t in range(2, 8, 2)]}[kind]
        for s, t in inlay[: by_stage(stage, 2, 4, 5)]:
            tried(s, t)
            if on_blade(s, t):
                draw(s, t, 'f' if stage >= 4 else 'T')
    if tier == 'titan' and stage >= 2:
        facets = {'sword': [(AXIS, 3), (AXIS, 7)], 'battleaxe': [(11, 5), (12, 3)], 'multitool': [(AXIS + 4, 3), (11, 4)]}[kind]
        if stage >= 4:
            facets = facets + check_even({'sword': [(AXIS, 11)], 'battleaxe': [(11, 7)], 'multitool': [(12, 4)]}[kind])
        for s, t in facets[: stage - 1]:
            tried(s, t)
            if on_blade(s, t):
                draw(s, t, 'x')


def ornament_log(tier, kind, stage):
    """Where a weapon's tier ornament tries and draws at a stage, over its shape (ornament's ``log``)."""
    log = {'tried': set(), 'landed': set()}
    ornament(SHAPES[kind](stage, tier), tier, kind, stage, log)
    return log


def check_ornaments():
    """Self-check by where each ornament pixel lands, not by how many pixels change (a repaint onto the role already
    there lands too): every pixel stage III's ornament draws is drawn at stage IV and V as well (stage III's features
    stay), and every spot a later stage adds to an ornament's list draws a pixel there (none lands nowhere)."""
    for tier in TIERS:
        for kind in KINDS:
            three = ornament_log(tier, kind, 3)
            for stage in STAGES[3:]:
                later = ornament_log(tier, kind, stage)
                lost = three['landed'] - later['landed']
                if lost:
                    raise ValueError(f"{tier} {kind}: stage III's ornament pixels {sorted(lost)} not drawn at stage {stage}")
                nowhere = (later['tried'] - three['tried']) - later['landed']
                if nowhere:
                    raise ValueError(f"{tier} {kind}: stage {stage}'s added ornament spots {sorted(nowhere)} land nowhere")


def sparkles(R, tier, kind, stage):
    """From stage III: a few sparkle pixels outside the silhouette, near the business end (a fourth from IV)."""
    if stage < 3:
        return
    spots = {'sword': [(11, 0), (15, 4), (9, 3)], 'battleaxe': [(4, 1), (2, 5), (8, 0)], 'multitool': [(5, 1), (15, 10), (6, 4)]}[kind]
    if stage >= 4:
        spots = spots + {'sword': [(14, 7)], 'battleaxe': [(1, 9)], 'multitool': [(12, 14)]}[kind]
    for x, y in spots:
        if R.get(x, y) is None:
            R.set(x, y, 'w')


# ----------------------------------------------------------------------------- rendering

# Grey values of the element layer: gem, gem highlight, fuller, and the cutting edge (the infusion shows along it).
GEM_ROLES = {'g': 205, 'G': 255, 'f': 225, 'e': 245, 'E': 255}
# The stage V glow ring on the element layer: white, so the element's tint comes out at full brightness, and a little
# more opaque than the other tiers' ring (HALO_ALPHA), whose colour is already light.
GEM_HALO_ALPHA = 180
GEM_HALO = (255, 255, 255, GEM_HALO_ALPHA)


def render(tier, kind, stage):
    R = SHAPES[kind](stage, tier)
    ornament(R, tier, kind, stage)
    sparkles(R, tier, kind, stage)
    if stage >= 5:
        R.halo()
    base, gem = Canvas(), Canvas()
    tinted = tier == 'titan' and kind != 'multitool'
    for y in range(16):
        for x in range(16):
            role = R.get(x, y)
            if role is None:
                continue
            s, t = st(x, y)
            c = colour(tier, role, s, t, stage)
            if tinted and role in ('a', 'A'):
                # the glow ring takes the element's colour
                gem.put(x, y, GEM_HALO if role == 'a' else GEM_HALO[:3] + (HALO_DIAG_ALPHA,))
                continue
            if tinted and role in GEM_ROLES:
                v = GEM_ROLES[role]
                gem.put(x, y, (v, v, v, 255))
                c = mix(c, '#ffffff', 0.3)
            base.put(x, y, c)
    return base, (gem if tinted else None)


# ----------------------------------------------------------------------------- oil and effect icon

def celestial_oil():
    """A round flask of glowing golden oil with a titan-shard stopper."""
    rows = [
        "................",
        "......ss........",
        ".....sSSs.......",
        "......cc........",
        ".....nGGn.......",
        "......GG........",
        ".....GGGG.......",
        "....GoOOoG......",
        "...GoOYYOoG.....",
        "...GOYWYYOG.....",
        "...GOYYYYOG.....",
        "...GoOYYOoG.....",
        "....GoOOoG......",
        ".....GGGG.......",
        "................",
        "................",
    ]
    pal = {'s': '#6fe0fa', 'S': '#e8fdff', 'c': '#8a6a3c', 'n': '#c8a060', 'G': '#cfe8f4', 'o': '#e89a20',
           'O': '#ffc23c', 'Y': '#ffe070', 'W': '#ffffff'}
    cv = Canvas()
    cv.grid(rows, pal, 4, 0)
    cv.put(9, 9, '#fff8d0')
    outline(cv, '#2a2040', '#1a1430')
    return cv


def steadfast_icon():
    """18x18 effect icon: a gold-rimmed blue shield with a white star, readable at half size."""
    cv = Canvas(18, 18)
    shield = [
        "..................",
        "...YYYYYYYYYYYY...",
        "...YOBBBBBBBBOY...",
        "...YBBBBBBBBBBY...",
        "...YBBBBBBBBBBY...",
        "...YBBBBBBBBBBY...",
        "...YBBBBBBBBBBY...",
        "...YbbbbbbbbbbY...",
        "...YbbbbbbbbbbY...",
        "....YbbbbbbbbY....",
        "....YbbbbbbbbY....",
        ".....YbbbbbbY.....",
        "......YbbbbY......",
        ".......YbbY.......",
        "........YY........",
        "..................",
        "..................",
        "..................",
    ]
    cv.grid(shield, {'Y': '#ffd860', 'O': '#ffe9a0', 'B': '#3060c0', 'b': '#1f3f8a'})
    star = [
        "...W...",
        "...W...",
        "WWWWWWW",
        ".WWWWW.",
        "..WWW..",
        ".WW.WW.",
        "W.....W",
    ]
    cv.grid(star, {'W': '#ffffff'}, 5, 3)
    cv.put(8, 5, '#fff4c0')
    outline(cv, '#3a2408', '#22160a')
    return cv


# ----------------------------------------------------------------------------- main

# The preview's backgrounds: dark, light, and the inventory slot's grey (#8B8B8B), where items are seen most.
PREVIEW_BANDS = [(34, 36, 46), (198, 198, 204), (0x8B, 0x8B, 0x8B)]


def preview(sprites, extra):
    """All sprites at 8x on each of PREVIEW_BANDS' backgrounds, one row per tier, stages side by side."""
    S = 8
    cell = 16 * S + 8
    cols = len(KINDS) * 5
    w = max(cols * cell + 16 + 3 * 12, 8 * (16 * S + 8) + 2 * 16 * S + 18 * S + 40)
    h = (len(TIERS) * cell + 40) * len(PREVIEW_BANDS) + cell
    sheet = Image.new('RGBA', (w, h), (0, 0, 0, 255))
    d = ImageDraw.Draw(sheet)
    f = ImageFont.load_default()
    for half, bg in enumerate(PREVIEW_BANDS):
        y0 = half * (len(TIERS) * cell + 40)
        d.rectangle([0, y0, w, y0 + len(TIERS) * cell + 40], fill=bg + (255,))
        label = (128, 128, 128, 255) if abs(sum(bg) / 3 - 128) > 40 else (40, 40, 40, 255)
        for ki, kind in enumerate(KINDS):
            d.text((8 + ki * (5 * cell + 12), y0 + 6), kind + "  I / II / III / IV / V", fill=label, font=f)
        for ti, tier in enumerate(TIERS):
            for ki, kind in enumerate(KINDS):
                for stg in STAGES:
                    im = sprites[(tier, kind, stg)]
                    x = 8 + ki * (5 * cell + 12) + (stg - 1) * cell
                    y = y0 + 24 + ti * cell
                    sheet.alpha_composite(im.resize((16 * S, 16 * S), Image.NEAREST), (x, y))
    # element tints of the titan sword and battleaxe (stage III), oil and effect icon
    y = len(PREVIEW_BANDS) * (len(TIERS) * cell + 40)
    d.rectangle([0, y, w, h], fill=(34, 36, 46, 255))
    x = 8
    for im in extra:
        sheet.alpha_composite(im.resize((im.width * S // 2 * 2 // 2 * 1, im.height * S // 2 * 2 // 2 * 1), Image.NEAREST)
                              if False else im.resize((im.width * S, im.height * S), Image.NEAREST), (x, y + 4))
        x += im.width * S + 8
    os.makedirs(PREVIEW, exist_ok=True)
    path = os.path.join(PREVIEW, 'weapons.png')
    sheet.save(path)
    return path


def tint(base, gem, rgb):
    out = base.pil().copy()
    if gem is None:
        return out
    g = np.array(gem.pil()).astype(float)
    col = np.array(rgb, dtype=float)
    layer = np.zeros_like(g)
    layer[..., :3] = g[..., :3] * col / 255.0
    layer[..., 3] = g[..., 3]
    out.alpha_composite(Image.fromarray(layer.astype(np.uint8), 'RGBA'))
    return out


ELEMENTS = {'frost': (0x9F, 0xE8, 0xFF), 'tide': (0x3F, 0xA9, 0xFF), 'storm': (0xE6, 0xE2, 0x7A), 'magma': (0xFF, 0x7A, 0x2E)}
NEUTRAL = (0xCF, 0xE8, 0xFF)


def main():
    """A weapon that has a 3D look takes its icon from its model (weapons3d/build.py): its sprite is only drawn on the sheet here."""
    check_ornaments()
    from_models = build.drawn()
    sprites = {}
    extra = []
    for tier in TIERS:
        for kind in KINDS:
            for stg in STAGES:
                base, gem = render(tier, kind, stg)
                name = f'{tier}_{kind}'
                if name not in from_models:
                    base.save(f'textures/item/weapons/{name}_{stg}.png')
                    if gem is not None:
                        gem.save(f'textures/item/weapons/{name}_gem_{stg}.png')
                sprites[(tier, kind, stg)] = tint(base, gem, NEUTRAL)
                if tier == 'titan' and stg == 3 and gem is not None:
                    extra += [tint(base, gem, rgb) for rgb in ELEMENTS.values()]
    oil = celestial_oil()
    oil.save('textures/item/celestial_oil.png')
    icon = steadfast_icon()
    icon.save('textures/mob_effect/steadfast.png')
    extra += [oil.pil(), icon.pil()]
    print(preview(sprites, extra))


if __name__ == '__main__':
    main()
