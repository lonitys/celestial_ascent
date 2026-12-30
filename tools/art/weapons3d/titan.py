"""The Titan bow and crossbow: carved stone bound with dark steel, crystals of the weapon's element growing out of it, the
string a line of the element. Steel, stone and crystal are the Titan armour's (tools/art/armor/titan_armor.py), the runes
too. What glows in the element's colour is painted grey and tinted in the game, its white edges lie on it untinted."""
import numpy as np

import elkit as K
from elkit import Parts
import mats as M
from armorlib import fbm, hash3, worley
from titan_armor import RUNES, THEMES

STEEL, STONE, CRYS = (THEMES[""][k] for k in ("steel", "stone", "crys"))
WRAP = M.pal("#15120f", "#1f1a16", "#2b241e", "#383028", "#473d33", "#584c3f", "#6b5d4d")
GREY = M.pal("#4c4c4c", "#626262", "#7a7a7a", "#929292", "#aaaaaa", "#c2c2c2", "#d8d8d8", "#ececec", "#ffffff")
CORD = M.pal("#4a4034", "#62553f", "#7d6d52", "#998769", "#b5a383", "#cfc0a1")
WOOD = M.pal("#2a1c12", "#3c2919", "#523921", "#6a4b2c", "#83603a", "#9d774b")
FEATHER = M.pal("#6d7480", "#8b93a0", "#abb3bf", "#cad0d9", "#e6eaef", "#fbfcfd")


# ============================================================================================ materials

def none(c):
    return np.zeros(c.N, bool)


def steel(c):
    extra = np.zeros(c.N)
    if c.params.get("panel", True):
        extra += M.panel(c, inset=2, min_size=11, depth=0.12)
    v, rgb = M.metal(c, STEEL, base=c.params.get("base", 0.56), noise=0.02, brush=0.035, extra=extra, sheen_amt=0.1)
    if c.params.get("rivets"):
        hi, lo = M.rivets(c, inset=1, min_size=6)
        rgb[lo], rgb[hi] = STEEL[2], STEEL[-1]
    return rgb, 255, none(c)


def stone(c):
    v, rgb = M.stone(c, STONE, base=0.60, cells=0.33, grain=0.025, cracks=0.56, ao=0.55)
    return rgb, 255, none(c)


def wrap(c):
    """A leather cord wound round the grip: slanting turns, each lit on its upper edge."""
    c = c.raw
    k = c.params.get("along", 1)
    nk = int(np.argmax(np.abs(c.n)))
    if nk == k:
        d = np.full(c.N, 1)
    else:
        o = 3 - k - nk
        a, b = ((c.p[:, i] - c.lo[i]) * K.DENSITY for i in (k, o))
        d = (np.floor(a + 0.01) + np.floor(b / 2 + 0.01)).astype(int) % 4
    v = 0.54 + np.choose(d, [-0.34, -0.06, 0.22, 0.10]) + (M.texel_hash(c, 4) - 0.5) * 0.08 - c.ao * 0.45
    v += {"up": 0.06, "south": 0.03}.get(c.face, 0.0)
    return M.ramp(WRAP, v), 255, none(c)


def rise(c, k, sign):
    """How far along its growth a texel is: 0 at the root, 1 at the tip; ``both``: a tip at each end, 0.3 in the middle."""
    r0, r1 = c.params.get("rise", (0.0, 1.0))
    q = (c.p[:, k] - c.lo[k]) / max(c.hi[k] - c.lo[k], 1e-6)
    if c.params.get("both"):
        return 0.3 + 0.7 * np.abs(2 * q - 1)
    return r0 + (q if sign > 0 else 1 - q) * (r1 - r0)


def crystal(c):
    """A crystal's faces in grey (the element tints them): dark where it leaves the stone, light toward the tip, a ridge
    down the middle with a lit and a shaded side."""
    c = c.raw
    k, sign = c.params.get("grow", (1, 1))
    q = rise(c, k, sign)
    nk = int(np.argmax(np.abs(c.n)))
    v = 0.37 + 0.42 * q
    if nk != k:
        a = 3 - k - nk
        side = (c.p[:, a] - c.lo[a]) / max(c.hi[a] - c.lo[a], 1e-6) - 0.5
        v += np.where(side < 0, 0.15, -0.13)
        v += {"north": 0.03, "south": 0.03, "west": -0.05, "east": 0.05, "up": 0.10, "down": -0.10}[c.face]
    else:
        v += 0.20
    v += (fbm(c.p, 0.9, 2, 31) - 0.5) * 0.2 - c.ao * 0.35
    return M.ramp(GREY, v, c, 0.3), 255, ~none(c)


def shine(c):
    """The white on a crystal: its lit edge, its tip, a sparkle. Clear everywhere else."""
    c = c.raw
    k, sign = c.params.get("grow", (1, 1))
    r1 = c.params.get("rise", (0.0, 1.0))[1]
    q = rise(c, k, sign)
    nk = int(np.argmax(np.abs(c.n)))
    dl, dr, dt, db = M.edist(c)
    a = np.zeros(c.N)
    if c.face in c.params.get("plain", ()):
        return np.full((c.N, 3), 255.0), a, none(c)
    if nk == k:
        a[:] = 150 if r1 > 0.99 else 60
        a[M.emin(c) == 0] = 235
    else:
        o = 3 - k - nk
        t = (c.p[:, o] - c.lo[o]) * K.DENSITY
        first = t < 1
        a[first] = 90 + 150 * q[first]
        a = np.maximum(a, np.clip((q - 0.62) / 0.38, 0, 1) * 215)
        a[(M.texel_hash(c, 91) > 0.95) & (q > 0.3)] = 190
    return np.full((c.N, 3), 255.0), a, ~none(c)


def gem(c):
    """A cut stone (grey): bright in the middle, a facet line to each corner, a dark rim."""
    x, y = np.abs(c.s - 0.5) * 2, np.abs(c.t - 0.5) * 2
    r = np.maximum(x, y)
    v = 0.98 - 0.50 * r + np.where(np.abs(x - y) < 1.4 / max(c.tw, c.th), 0.12, 0)
    v += np.where((c.s < 0.5) & (c.t < 0.5), 0.10, 0) - np.where((c.s > 0.5) & (c.t > 0.5), 0.12, 0)
    if min(c.tw, c.th) < 4:
        v = np.full(c.N, 0.72) + np.where(c.t < 0.5, 0.12, -0.06)
    return M.ramp(GREY, v), 255, ~none(c)


def gleam(c):
    a = np.zeros(c.N)
    if min(c.tw, c.th) >= 4:
        a[(c.i == 1) & (c.j == 1)] = 255
        a[((c.i == 2) & (c.j == 1)) | ((c.i == 1) & (c.j == 2))] = 150
        a[np.maximum(np.abs(c.s - 0.5), np.abs(c.t - 0.5)) < 0.17] = 120
    return np.full((c.N, 3), 255.0), a, ~none(c)


def rune(c):
    """Runes cut into the stone, glowing, spread over the face; clear around them."""
    m = none(c)
    runes = c.params["runes"]
    for n, which in enumerate(runes):
        g = RUNES[which % len(RUNES)]
        gh, gw = len(g), len(g[0])
        x0, y0 = round(c.tw * (n + 0.5) / len(runes) - gw / 2), (c.th - gh) // 2
        for r, row in enumerate(g):
            for k, ch in enumerate(row):
                if ch == "#":
                    m |= (c.i == x0 + k) & (c.j == y0 + r)
    return np.full((c.N, 3), 250.0), np.where(m, 255, 0), m


def vein(c):
    """A line of crystal let into the steel: bright in its middle."""
    c = c.raw
    k = int(np.argmax(c.hi - c.lo))
    o = [i for i in range(3) if i != k and i != int(np.argmax(np.abs(c.n)))]
    v = np.full(c.N, 0.82)
    if o:
        t = np.abs((c.p[:, o[0]] - c.lo[o[0]]) / max(c.hi[o[0]] - c.lo[o[0]], 1e-6) - 0.5)
        v = np.where(t < 0.26, 0.99, 0.62)
    v = v - np.where(hash3(np.floor(c.p[:, k] * 1.6), c.index, 0, 3) > 0.72, 0.18, 0)
    return M.ramp(GREY, v), 255, ~none(c)


def string(c):
    """A line of light with a slow pulse along it, its sides a little darker; nothing across it, so that the small steps of a
    slanting string do not show."""
    c = c.raw
    v = np.choose(np.floor((c.p[:, 1] - 8) * K.DENSITY + 0.01).astype(int) % 8, [0.99, 0.99, 0.99, 0.90, 0.72, 0.62, 0.72, 0.90])
    v -= 0.0 if abs(c.n[2]) > 0.5 else 0.13
    return M.ramp(GREY, v), 255, ~none(c)


def cord(c):
    """Stages I and II: a string of twisted sinew."""
    c = c.raw
    v = np.choose(np.floor((c.p[:, 1] - 8) * K.DENSITY + 0.01).astype(int) % 3, [0.85, 0.72, 0.50])
    return M.ramp(CORD, v - (0.0 if abs(c.n[2]) > 0.5 else 0.12)), 255, none(c)


def rim(c):
    """Stages IV and V: an edge that glows, a little brighter here and there."""
    c = c.raw
    v = 0.90 + (fbm(c.p, 0.8, 2, 17) - 0.5) * 0.25
    return M.ramp(GREY, v), 255, ~none(c)


def shaft(c):
    v = 0.62 + M.bevel(c, 0.2, 0.2) + (fbm(c.p * np.array([0.4, 2, 2]), 1.0, 2, 8) - 0.5) * 0.35 - c.ao * 0.4
    return M.ramp(WOOD, v), 255, none(c)


def feather(c):
    """A fletching: a slanted front, barbs, notched at the back."""
    c = c.raw
    k = 0
    q = (c.p[:, k] - c.lo[k]) / (c.hi[k] - c.lo[k])            # 0 at the front
    o = 3 - k - int(np.argmax(np.abs(c.n)))
    m = c.params.get("root", (c.lo[o] + c.hi[o]) / 2)         # where it sits on the shaft: its middle, or one edge
    r = np.abs(c.p[:, o] - m) / max(c.hi[o] - m, m - c.lo[o])
    on = (r < 0.35 + q * 1.1) & ~((q > 0.86) & (r > 0.75))
    v = 0.42 + 0.30 * r + np.where(np.floor((c.p[:, k] - r) * 2) % 2 == 0, 0.14, -0.12)
    return M.ramp(FEATHER, v), np.where(on, 255, 0), none(c)


SHADERS = dict(steel=steel, stone=stone, wrap=wrap, crystal=crystal, shine=shine, gem=gem, gleam=gleam, rune=rune, vein=vein,
               string=string, cord=cord, rim=rim, shaft=shaft, feather=feather)


# ============================================================================================ parts both share

def direction(deg):
    """A direction in the x-y plane, ``deg`` from +Y toward -X: the box's own axis and its turn."""
    if -45 <= deg <= 45:
        return (0, 1, 0), deg
    if 45 < deg <= 135:
        return (-1, 0, 0), deg - 90
    if -135 <= deg < -45:
        return (1, 0, 0), deg + 90
    return (0, -1, 0), deg - 180 if deg > 0 else deg + 180


def grow(P, base, deg, segs, name, plain=()):
    """A crystal in the x-y plane."""
    along, ang = direction(deg)
    return P.spike(base, segs, ang, "z", along, name=f"{name}{'xyz'[int(np.argmax(np.abs(along)))]}", plain=plain)


def shard(P, c, deg, length, w, name):
    """A crystal that floats, pointed at both ends, its middle at ``c``; it shines on its broad sides and its points."""
    along, ang = direction(deg)
    k = int(np.argmax(np.abs(along)))
    size = lambda long, wide: tuple(long if i == k else wide for i in range(3))
    name = f"{name}{'xyz'[k]}"
    P.mid(c, size(length * .5, w), "crystal", ang=ang, light=True, tint=1, name=name, grow=(k, along[k]), rise=(.3, .8))
    P.mid(c, size(length, w * .55), "crystal", ang=ang, light=True, tint=1, over="shine", name=name + " tip", grow=(k, along[k]),
          both=True, plain=("east", "west") if k == 1 else ("up", "down"))


def strung(P, stage, tips, nock, z, t):
    """The string's halves from each tip to (``nock``, 8) at height ``z``: sinew, from stage III on a line of the element round a
    thread of sinew."""
    mat, glow = ("string", dict(light=True, tint=1)) if stage >= 3 else ("cord", {})
    for k, a in zip("ud", tips):
        P.line(a, (nock, 8), z, t, mat, "string" + k, share="string", open=True, **glow)
    return stage >= 3


def thread(P, tips, nock, z, t):
    for k, a in zip("ud", tips):
        P.line(a, (nock, 8), z, t * .5, "cord", "thread" + k, share="thread", open=True, sides=("west",))


def arrow(P, nock, y, z, length, thin=.6, bolt=False, crystal=True):
    """An arrow flying to -X, its nock at x = ``nock``: a wooden shaft, a head of steel or of the element's ``crystal`` in a
    steel socket, two crossed feathers; on a ``bolt``, which lies in a groove, only their upper halves."""
    x, h = nock - length, thin / 2
    P.box((x, y - h, z - h), (nock + .1, y + h, z + h), "shaft", name="shaft", drop=("west",))
    P.mid((nock - .25, y, z), (.6, thin + .2, thin + .2), "steel", name="nock", panel=False)
    P.mid((x + .1, y, z), (.9, thin + .3, thin + .3), "steel", name="ferrule", panel=False)
    P.spike((x - .2, y, z), [(.8, 1.35, 1.35), (.7, .9, .9), (.6, .45, .45)], 45, "x", (-1, 0, 0), name="arrowhead", sink=.1,
            **({} if crystal else dict(mat="steel", lit=False, panel=False)))
    for a in (45, -45):
        lo, hi = (0 if a > 0 else -1.45, 0 if a < 0 else 1.45) if bolt else (-1.25, 1.25)
        P.box((nock - 3.6, y + lo, z), (nock - .5, y + hi, z), "feather", ang=a, org=(nock, y, z), axis="x", name="feather", root=y,
              drop=("up", "down", "east", "west"))


# ============================================================================================ the bow

BOW_STATES = ("idle", "pull0", "pull1", "pull2")
# each segment's angle (positive away from the string), from the riser out: drawn, they lean to the string one by one
BEND = {"idle": (-45, -22.5, -22.5, 0, 22.5), "pull0": (-45, -22.5, -22.5, 0, 22.5), "pull1": (-45, -22.5, -22.5, -22.5, 0),
        "pull2": (-45, -45, -45, -22.5, 0)}
NOCK = {"pull0": 3.7, "pull1": None, "pull2": None}               # how far behind the tips the arrow's nock is; None: 22.5 degrees


# each segment's length, the plates' share of stage III's size
LIMB = ((1.5, 1.4, 1.3, 1.1, .8), (1.7, 1.7, 1.6, 1.4, 1.1), (1.8, 1.8, 1.7, 1.5, 1.2), (1.8, 1.8, 1.7, 1.5, 1.2), (1.8, 1.8, 1.7, 1.5, 1.2))
PLATE = (.8, .9, 1, 1, 1)


def bow(stage, state, icon=False):
    """I: carved stone on a steel spring, one crystal on each shoulder, a string of sinew. II: the gem, the runes, the vein of
    crystal, a cluster on the shoulders, crystal points. III: the string is the element's, crystals along the limbs, tip
    blades. IV: a stone shield with a gem on each side of the shoulders, taller crystals, forked tips, a glowing edge. V: the
    limbs' crystals have broken loose and float before them in an arc, another in each fork; more edges glow.
    ``icon``: for the inventory, bent more, with a thicker string, and the crystals of IV and V larger, so that it reads as a bow
    of its stage at 16 pixels."""
    pick = lambda model, flat: flat if icon and stage >= 4 else model
    P = Parts()
    X = 5.0                                                       # the riser's middle
    half = Parts()                                                # the upper half; the lower is its mirror image
    # ---- the riser: a window for the arrow between two cheeks, a wound grip, a stone shoulder in steel
    half.box((X - 1.5, 9.25, 6.0), (X + 1.5, 9.8, 10.0), "steel", name="lintel", panel=False)
    half.box((X - 1.0, 9.7, 7.0), (X + 1.0, 11.2, 9.0), "wrap", name="grip", drop=("up", "down"))
    half.box((X - 1.8, 10.95, 5.9), (X + 1.8, 11.45, 10.1), "steel", name="band", panel=False)
    sh = half.box((X - 1.6, 11.4, 6.1), (X + 1.6, 13.3, 9.9), "stone", name="shoulder")
    if stage >= 2:
        half.decal(sh, ("east",), "rune", light=True, tint=1, runes=(1,))
    half.box((X - 1.75, 13.2, 6.0), (X + 1.75, 13.6, 10.0), "steel", name="cap", panel=False)
    half.box((X - 2.7, 11.7, 6.6), (X - 1.5, 14.3, 9.4), "stone", name="brow")
    # ---- the limb: a steel spring, stone plates on its back, a vein of crystal along its belly
    segs = list(zip(LIMB[stage - 1], BEND["pull2" if icon else state]))
    k = PLATE[stage - 1]
    wx, wz = (1.3, 1.2, 1.05, .9, .8), (1.7, 1.55, 1.4, 1.2, 1.0)
    px, pz = [v * k for v in (1.7, 1.4, 1.1, .8)], [v * k for v in (3.3, 2.9, 2.5, 2.1)]

    def make(i, p, L, a):
        x, y = p[0], p[1]
        o = (x, y, 8)
        half.box((x - wx[i] / 2, y - .35, 8 - wz[i] / 2), (x + wx[i] / 2, y + L + .1, 8 + wz[i] / 2), "steel", ang=a, org=o, name=f"limb{i}",
                 panel=False)
        if i < 4:
            half.box((x - wx[i] / 2 - px[i], y + .05, 8 - pz[i] / 2), (x - wx[i] / 2 + .25, y + L - .15, 8 + pz[i] / 2), "stone", ang=a, org=o,
                     name=f"plate{i}")
            if stage >= 2:
                half.box((x + wx[i] / 2 - .05, y, 7.625), (x + wx[i] / 2 + .12, y + L, 8.375), "vein", ang=a, org=o, light=True, tint=1,
                         name=f"vein{i}", drop=("west", "up", "down"))
    pts = half.limb((X + .1, 13.1), segs, 1, make)
    ang = [a for _, a in segs]
    for i in (1, 3):                                              # iron rings between the plates
        o, z = pts[i], pz[i - 1] / 2 + .15
        half.box((o[0] - wx[i] / 2 - px[i] - .22, o[1] - .4, 8 - z), (o[0] + wx[i] / 2 + .26, o[1] + .25, 8 + z), "steel",
                 ang=ang[i], org=tuple(o), name=f"ring{i}", panel=False)
    # ---- the tip: a hook for the string and a blade of crystal
    e = pts[4]
    half.box((e[0] - .75, e[1] - .42, 7.2), (e[0] + .7, e[1] + .35, 8.8), "steel", ang=ang[4], org=tuple(e), name="hook", panel=False)
    if stage == 1:
        along, turn = direction(ang[4])
        half.spike(tuple(pts[5]), [(.6, .9, .7), (.5, .5, .4)], turn, "z", along, mat="steel", lit=False, name="point", panel=False)
    elif stage == 2:
        grow(half, tuple(pts[5]), ang[4], [(.9, .9, .6), (.7, .5, .35)], "point")
    else:
        grow(half, tuple(pts[5]), ang[4], [(1.0, 1.15, .7), (.8, .8, .5), (.6, .4, .3)], "blade")
    # ---- crystals: a cluster out of each shoulder's brow, single ones along the limb's back
    if stage == 1:
        grow(half, (X - 2.2, 13.2, 8), 45, [(1.3, 1.4, 1.4), (.9, .8, .8)], "big")
    elif stage == 2:
        grow(half, (X - 2.2, 13.2, 8), 45, [(1.8, 1.7, 1.7), (1.4, 1.1, 1.1)], "big")
        grow(half, (X - 2.5, 12.2, 8), 67.5, [(1.1, 1.1, 1.1), (.8, .6, .6)], "low")
    else:
        tall = 1.0 if stage == 3 else 1.3
        if stage < 5:
            grow(half, (X - 2.2, 13.2, 8), 45, [(2.0 * tall, pick(2.0, 2.5), 2.0), (1.5 * tall, pick(1.4, 1.9), 1.4), (1.0, pick(.7, 1.0), .7)], "big")
        else:
            grow(half, (X - 2.2, 13.2, 8), 45, pick([(2.4, 2.0, 2.0), (1.0, 1.4, 1.4)], [(2.6, 3.4, 2.0), (1.0, 2.55, 1.4)]), "big")
            shard(half, tuple(np.array([X - 2.2, 13.2, 8]) + K.turn("z", 45) @ np.array([0, pick(5.8, 6.4), 0])), 45, pick(3.0, 3.6), pick(1.5, 3.0),
                  "loose")
        low, high = [(1.5, 1.3, 1.3), (1.1, .75, .75)], [(1.6 * tall, 1.2, 1.2), (1.1 * tall, .7, .7)]
        if stage >= 5:
            low, high = pick(low, [(2.0, 2.0, 1.3), (1.7, 1.3, .75)]), pick(high, [(2.2, 2.0, 1.2), (1.6, 1.3, .7)])
        grow(half, (X - 2.5, 12.2, 8), 67.5, low, "low", plain=("up", "down") if stage >= 5 else ())
        grow(half, (X - 1.9, 14.1, 8), 22.5, high, "high", plain=("east",) if stage >= 5 else ())
        if stage == 3:                                            # later the shields stand there
            for s in (1, -1):
                half.spike((X - 2.1, 13.9, 8 + s * .9), [(1.5, 1.0, 1.0), (1.0, .55, .55)], 45 * s, "x", (0, 1, 0), name=f"wing{s}")
        for i, (L1, w1) in ((1, pick((1.5, 1.1), (2.4, 1.5))), (2, pick((1.2, .9), (1.9, 1.25)))) if stage < 5 else ():
            o = (pts[i] + pts[i + 1]) / 2
            n = K.turn("z", ang[i]) @ np.array([-(wx[i] / 2 + px[i] - .1), 0, 0])
            grow(half, tuple(o + n), ang[i] + 67.5, [(L1, w1, w1), (L1 * .7, w1 * .6, w1 * .6)], f"bud{i}")
        if stage >= 5:
            shard(half, tuple(pts[3] + K.turn("z", ang[2]) @ np.array(pick([-3.5, -.3, 0], [-4.4, .3, 0]))), ang[2], pick(2.7, 3.8), pick(1.2, 2.6),
                  "float")
    if stage >= 4:
        # a shield of stone on either side of the shoulder, its gem, its lit edge; the tips fork
        side = Parts()
        side.box((X - 2.4, 10.7, 9.95), (X + 1.45, 14.1, 10.6), "stone", name="shield")
        side.box((X - 2.55, 13.95, 9.85), (X + 1.6, 14.45, 10.75), "steel", name="shield cap", panel=False)
        side.mid((X - .45, 12.35, 10.6), (1.35, 1.35, .5), "gem", ang=45, light=True, tint=1, over="gleam", name="shield gem", drop=("north",))
        half.extend(side)
        half.mirror(side, 2, twin=lambda e: True)
        half.box((X - 1.86, 11.12, 5.84), (X + 1.86, 11.28, 10.16), "rim", light=True, tint=1, name="lit band", drop=("up", "down"))
        o = pts[4] + K.turn("z", ang[4]) @ np.array([.35, .5, 0])
        f = pick(1, 1.5 if stage == 4 else 1.6)
        grow(half, tuple(o), ang[4] - 45, [(1.7 * f, .95 * f, .8), (1.4 * f, .6 * f, .5)], "fork")
    if stage >= 5:
        half.box((X - 2.5, 14.12, 5.19), (X + 1.55, 14.28, 10.81), "rim", light=True, tint=1, name="lit cap", drop=("up", "down", "east", "west"))
        o = pts[5] + K.turn("z", ang[4] - 22.5) @ np.array([0, pick(2.8, 2.6), 0])
        shard(half, tuple(o), ang[4] - 22.5, pick(1.9, 2.4), pick(.95, 1.8), "crown")
    # ---- both halves, and what crosses the middle
    P.extend(half.named())
    P.mirror(half, 1, twin=(lambda e: e.light) if stage <= 3 else (lambda e: True))
    for s in (1, -1):
        z = 8 + s * 1.4
        P.box((X - 1.3, 6.6, z - .45), (X + 1.3, 9.4, z + .45), "steel", name="cheek", drop=("up", "down"), panel=False)
        P.mid((X, 8, z + s * .4), (1.8, 1.8, .5), "stone", ang=45, name="setting")
        if stage >= 2:
            P.mid((X, 8, z + s * .6), (1.35, 1.35, .6), "gem", ang=45, light=True, tint=1, over="gleam", name="core")
        if stage >= 5:
            P.mid((X, 8, z + s * .4), (2.0, 2.0, .2), "rim", ang=45, light=True, tint=1, name="lit frame", drop=("north" if s > 0 else "south",))
    # ---- the string, and the arrow on it
    ax, ay = e[0] + .72, e[1]
    t = .9 if icon else .28
    if state == "idle":
        nock = ax
    else:
        nock = ax + (NOCK[state] if NOCK[state] else (ay - 8) * np.tan(22.5 * K.RAD))
    tips = ((ax, ay), (ax, 16 - ay))
    lit = strung(P, stage, tips, nock, 8, t)
    P.mid((nock, 8, 8), (.7, 1.3, .7), "wrap", name="serving", open=True)
    if state != "idle":
        arrow(P, nock, 8, 8, 13.2, crystal=stage >= 2)
    if lit and not icon:
        thread(P, tips, nock, 8, t)
    return P.named()


def bow_display(stage):
    return K.bow_display(K.middle(bow(stage, "idle")), first=(.68, .66, .62, .55, .52)[stage - 1])


# ============================================================================================ the crossbow

CROSSBOW_STATES = ("idle", "pull0", "pull1", "pull2", "arrow")
# each horn's segments (positive forward, away from the string): loading sweeps them back
SWEEP = {"idle": (22.5, -22.5, -22.5, -45, -45), "pull0": (22.5, -22.5, -45, -45, -45), "pull1": (0, -22.5, -45, -45, -45),
         "pull2": (0, -45, -45, -45, -45)}
SLACK = {"pull0": 2.4, "pull1": 2.95, "pull2": None}              # how far behind the tips the string's middle is; None: 22.5 degrees
TOP = 8.9                                                         # the height of the string and the bolt


# each horn segment's length, its thickness as a share of stage III's
HORN = ((1.6, 1.7, 1.6, 1.4, .9), (1.7, 1.8, 1.7, 1.5, .9), (1.8, 1.9, 1.8, 1.6, 1.0), (1.8, 1.9, 1.8, 1.6, 1.0), (1.8, 1.9, 1.8, 1.6, 1.0))
THICK = (.8, .9, 1, 1, 1)


def crossbow(stage, state, icon=False):
    """I: a stone block on a stone stock, horns of stone bound with steel, a crystal tooth on each side, a string of sinew.
    II: the gem, the runes, the horns' outer halves crystal. III: the string and the groove are the element's, the horns
    crystal, more of it out of the head. IV: a second pair of crystal horns behind the first, forked tips, crystals on the
    butt, lit rails. V: the horns' crystals have broken loose and float before them, another in each fork; lit frames."""
    P = Parts()
    half = Parts()                                                # the +Y side; the other is its mirror image
    # ---- the stock: a carved stone beam on a steel keel, rails on it, runes along its sides
    beam = P.box((-.4, 6.5, 6.1), (8.6, 9.5, 8.1), "stone", name="beam")
    if stage >= 2:
        P.decal(beam, ("up", "down"), "rune", light=True, tint=1, runes=(3, 1, 0, 2))
    P.box((.2, 7.2, 5.5), (8.9, 8.8, 6.2), "steel", name="keel", panel=False)
    if stage >= 3:
        P.box((-1.5, 7.7, 8.05), (4.6, 8.3, 8.25), "vein", name="groove", light=True, tint=1, drop=("north", "east", "west", "up", "down"))
    half.box((-3.2, 8.45, 7.95), (6.9, 9.25, 8.6), "steel", name="rail", panel=False, drop=("north",))
    same = (lambda name: name) if stage >= 4 else (lambda name: None)    # with more on it the texture has room for one of each pair
    for x in (.9, 6.4):
        P.box((x, 6.3, 5.8), (x + .7, 9.7, 8.35), "steel", name="band", share=same("band"), panel=False)
    # ---- the head: a block of stone in two iron frames, open on top for the bolt
    P.box((-3.7, 5.9, 5.9), (-.3, 10.1, 8.0), "stone", name="head")
    half.box((-3.7, 9.15, 7.8), (-.55, 10.7, 9.5), "stone", name="jaw")
    for x in (-3.95, -.95):
        P.box((x, 5.6, 5.6), (x + .6, 10.4, 7.9), "steel", name="frame", share=same("frame"), panel=False)
        half.box((x + .05, 9.05, 7.7), (x + .55, 10.95, 9.75), "steel", name="brace", share=same("brace"), panel=False)
    P.mid((-3.95, 8, 6.75), (.7, 1.9, 1.9), "stone", ang=45, axis="x", name="setting")
    if stage >= 2:
        P.mid((-4.2, 8, 6.75), (.7, 1.4, 1.4), "gem", ang=45, axis="x", light=True, tint=1, over="gleam", name="core")
    # ---- the horns
    sweep = SWEEP["pull2" if state == "arrow" else state]
    segs = list(zip(HORN[stage - 1], sweep))
    k = THICK[stage - 1]
    wx, wz = [v * k for v in (2.3, 2.0, 1.65, 1.3, .9)], [v * k for v in (2.2, 1.9, 1.6, 1.3, .8)]
    stone = {1: 4, 2: 2}.get(stage, 1)                            # how many of a horn's segments are stone
    mid = 8.3

    def make(i, p, L, a):
        x, y = p[0], p[1]
        lo, hi = (x - wx[i] / 2, y - .35, mid - wz[i] / 2), (x + wx[i] / 2, y + L + .12, mid + wz[i] / 2)
        if i == 0:
            half.box(lo, hi, "stone", ang=a, org=(x, y, mid), name="socket")
        elif i < stone:
            half.box(lo, hi, "stone", ang=a, org=(x, y, mid), name=f"horn{i}")
        elif i < 4:
            half.box(lo, hi, "crystal", ang=a, org=(x, y, mid), light=True, tint=1, name=f"horn{i}", grow=(1, 1), rise=((i - 1) * .3, i * .3))
    pts = half.limb((-2.1, 10.2), segs, 1, make)
    ang = [a for _, a in segs]
    for i in (1, 2, 3):
        o, g = pts[i], .28
        half.box((o[0] - wx[i] / 2 - g, o[1] - .42, mid - wz[i] / 2 - g), (o[0] + wx[i] / 2 + g, o[1] + g, mid + wz[i] / 2 + g), "steel",
                 ang=ang[i], org=(o[0], o[1], mid), name=f"ring{i}", panel=False)
    e = pts[4]
    half.box((e[0] - .7, e[1] - .4, mid - .75), (e[0] + .75, e[1] + .3, mid + .95), "steel", ang=ang[4], org=(e[0], e[1], mid), name="hook", panel=False)
    if stage == 1:
        along, turn = direction(ang[4])
        half.spike((e[0], e[1], mid), [(1.1, .8, .8), (.6, .45, .45)], turn, "z", along, mat="steel", lit=False, name="point", panel=False)
    else:
        grow(half, (e[0], e[1], mid), ang[4], [(1.3, .9, .9), (.9, .5, .5)], "point")
    # ---- crystals out of the head and along the horns
    if stage == 1:
        grow(half, (-3.2, 10.0, 7.2), 67.5, [(1.3, 1.2, 1.2), (.8, .65, .65)], "fang")
    elif stage == 2:
        grow(half, (-3.2, 10.2, 7.2), 67.5, [(1.7, 1.3, 1.3), (1.2, .85, .85)], "fang")
        grow(half, (-2.4, 10.4, 6.6), 45, [(1.0, .9, .9), (.7, .5, .5)], "tooth")
    else:
        grow(half, (-3.2, 10.3, 7.2), 67.5, [(1.9, 1.5, 1.5), (1.4, 1.05, 1.05), (.9, .55, .55)], "fang")
        grow(half, (-2.4, 10.4, 6.6), 45, [(1.3, 1.0, 1.0), (.9, .6, .6)], "tooth", plain=("north",) if stage >= 5 else ())
        half.spike((-2.4, 9.95, 9.4), [(1.2, .95, .95), (.8, .55, .55)], 22.5, "y", (0, 0, 1), name="crest")
        for i, (L1, w1) in ((1, (1.3, 1.0)), (2, (1.0, .8))) if stage < 5 else ():
            o = (pts[i] + pts[i + 1]) / 2
            n = K.turn("z", ang[i]) @ np.array([-(wx[i] / 2 - .1), 0, 0])
            grow(half, (o[0] + n[0], o[1] + n[1], mid), ang[i] + 67.5, [(L1, w1, w1), (L1 * .7, w1 * .6, w1 * .6)], f"bud{i}")
    if stage >= 4:
        # a second pair of horns, lower and behind the first; forked tips; a line of light along each rail
        half.box((1.7, 8.9, 6.15), (4.1, 10.2, 8.0), "stone", name="hip")
        grow(half, (3.0, 9.9, 7.05), -45, [(1.7, 1.45, 1.3), (1.6, 1.05, .95), (1.2, .6, .55)][:3 if stage == 4 else 2], "wing",
             plain=("down",) if stage >= 5 else ())
        o = pts[4] + K.turn("z", ang[4]) @ np.array([-.4, .3, 0])
        grow(half, (o[0], o[1], mid), ang[4] + 45, [(1.5, .8, .8), (1.2, .5, .45)], "fork")
        half.box((-3.0, 9.17, 8.2), (6.7, 9.31, 8.36), "rim", light=True, tint=1, name="lit rail", drop=("north", "south", "east", "west", "down"))
    if stage >= 5:
        o = pts[2] + K.turn("z", ang[2]) @ np.array([-3.0, 0, 0])
        shard(half, (o[0], o[1], mid), ang[2], 3.0, 1.35, "float")
        o = pts[4] + K.turn("z", ang[4] + 22.5) @ np.array([0, 3.9, 0])
        shard(half, (o[0], o[1], mid), ang[4] + 22.5, 2.2, 1.0, "crown")
        o = np.array([3.0, 9.9, 7.05]) + K.turn("z", -45) @ np.array([0, 5.2, 0])
        shard(half, tuple(o), -45, 2.8, 1.25, "loose")
        P.mid((-4.12, 8, 6.75), (.2, 2.05, 2.05), "rim", ang=45, axis="x", light=True, tint=1, name="lit frame", drop=("east",))
    # ---- the lock: two posts, the claw that holds the string, a sight stone; the trigger under it
    half.box((4.6, 8.5, 8.3), (6.6, 9.75, 9.35), "steel", name="post", rivets=True, panel=False)
    P.box((5.9, 7.3, 8.0), (6.7, 8.7, 9.15), "steel", name="lock", panel=False)
    P.mid((7.6, 8, 8.15), (1.5, 1.5, .7), "stone", ang=45, name="plinth")
    if stage >= 2:
        P.mid((7.6, 8, 8.3), (1.05, 1.05, .75), "gem", ang=45, light=True, tint=1, over="gleam", name="sight")
    P.box((6.6, 7.75, 3.7), (7.1, 8.25, 5.7), "steel", ang=-22.5, org=(6.9, 8, 5.6), axis="y", name="trigger", panel=False)
    P.box((5.2, 7.5, 3.3), (9.3, 8.5, 3.75), "steel", name="guard", panel=False)
    P.box((5.3, 7.6, 3.6), (5.8, 8.4, 5.6), "steel", name="guard front", panel=False)
    P.box((8.7, 7.6, 3.6), (9.2, 8.4, 5.9), "steel", name="guard back", panel=False)
    # ---- the grip and the butt
    P.box((8.5, 6.9, 5.7), (11.4, 9.1, 7.9), "wrap", name="grip", along=0)
    P.box((8.35, 6.6, 5.4), (8.95, 9.4, 8.2), "steel", name="collar", panel=False)
    P.box((11.0, 6.65, 5.2), (11.6, 9.35, 8.15), "steel", ang=22.5, org=(11.3, 8, 7.0), axis="y", name="collar back", panel=False)
    back = dict(ang=22.5, org=(11.3, 8, 7.0), axis="y")
    butt = P.box((11.5, 6.8, 5.0), (15.4, 9.2, 7.9), "stone", name="butt", **back)
    if stage >= 2:
        P.decal(butt, ("up", "down"), "rune", light=True, tint=1, runes=(4,))
        P.box((12.6, 7.35, 3.7), (15.3, 8.65, 5.1), "steel", name="toe", panel=False, **back)
    if stage >= 3:
        P.box((12.2, 7.6, 7.8), (14.9, 8.4, 8.02), "vein", light=True, tint=1, name="spine", drop=("north",), **back)
    P.box((15.2, 6.6, 3.5), (15.9, 9.4, 8.1), "steel", name="butt plate", **back)
    P.extend(half.named())
    P.mirror(half, 1, twin=lambda e: True)
    # ---- the string, and the bolt in the groove
    a = (e[0] + .55, e[1])
    if state == "idle":
        nock = a[0]
    else:
        s = SLACK["pull2" if state == "arrow" else state]
        nock = a[0] + (s if s else (a[1] - 8) * np.tan(22.5 * K.RAD))
    tips, t = (a, (a[0], 16 - a[1])), .8 if icon else .28
    lit = strung(P, stage, tips, nock, TOP, t)
    P.mid((nock, 8, TOP), (.62, 1.2, .62), "wrap", name="serving", open=True)
    if state == "arrow":
        arrow(P, nock - .2, 8, TOP + .06, 9.4, bolt=True, crystal=stage >= 2)
    if lit and not icon:
        thread(P, tips, nock, TOP, t)
    # ---- a steel spring through the crystal segments of the horns, seen where their light is not drawn
    core = Parts()
    for i in range(stone, 4) if not icon else ():
        o, w = pts[i], .22
        core.box((o[0] - wx[i] * w, o[1] - .3, mid - wz[i] * w), (o[0] + wx[i] * w, o[1] + segs[i][0] + .1, mid + wz[i] * w), "steel",
                 ang=ang[i], org=(o[0], o[1], mid), name=f"spring{i}", panel=False, drop=("up", "down"), open=True)
    P.extend(core)
    P.mirror(core, 1, twin=lambda e: True)
    return P.named()


def crossbow_display(stage):
    return K.crossbow_display(K.middle(crossbow(stage, "idle")), first=(.68, .68, .66, .63, .61)[stage - 1], low=(0, 0, 0, .3, .5)[stage - 1])


# ============================================================================================ what build.py draws

STAGES = (1, 2, 3, 4, 5)
KINDS = {
    "bow": dict(states=BOW_STATES, make=bow, display=bow_display, up="y", icons={"": "idle"}, yaw=18, fill=(.86, .93, 1, 1, 1)),
    "crossbow": dict(states=CROSSBOW_STATES, make=crossbow, display=crossbow_display, up="z", icons={"": "idle", "_arrow": "arrow"}, yaw=0, fill=(.86, .93, 1, 1, 1)),
}
