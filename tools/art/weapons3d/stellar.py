"""The Stellar bow and crossbow: midnight star metal and pale light. Navy, white gold, the blue-white blades, stars and gems are the
Stellar armour's (tools/art/armor/stellar_armor.py). The bow is a crescent moon, dark on its back and lit along its inner edge,
a star on each horn; the crossbow is a comet, its head before the bow, its arms and its tails streaming back."""
import numpy as np

import elkit as K
from elkit import Parts, slat, toward
import mats as M
import titan as T
from armorlib import fbm, hash3
from stellar_armor import BLADE, NAVY, WGOLD
from titan import none

STAR = M.pal("#a8842f", "#cba550", "#e8cb80", "#f8e6b4", "#fff8e0", "#ffffff")
MOON = M.pal("#4f80da", "#74a2ee", "#a3c6fa", "#c4dcfd", "#e2f0ff", "#ffffff")
GEM = M.pal("#4a5fb0", "#7d93dc", "#b6c8f6", "#e4ecff", "#fffaf0", "#ffffff")


# ============================================================================================ materials

def navy(c):
    """Star metal: dark blue plate strewn with stars, the larger ones crosses as on the armour; ``trim``: a white gold rim."""
    v, rgb = M.metal(c, NAVY, base=0.50, noise=0.02, brush=0.03, hi=0.30, lo=0.16, sheen_amt=0.10, ao=0.6)
    far = M.emin(c) > 0
    rgb[(hash3(c.i, c.j, c.index, 23) > 0.975) & far] = (126, 146, 214)
    if min(c.tw, c.th) >= 6:
        for n in range(max(1, round(c.tw * c.th / 110))):
            at = [2 + int(hash3(np.array([n]), np.array([k]), c.index, len(c.face))[0] * (size - 4)) for k, size in enumerate((c.tw, c.th))]
            d = np.abs(c.i - at[0]) + np.abs(c.j - at[1])
            rgb[d == 1] = (176, 194, 240)
            rgb[d == 0] = (255, 250, 232)
    if c.params.get("trim") and min(c.tw, c.th) >= 4:
        _, g = M.gold(c, WGOLD, engrave=False, base=0.55)
        e = M.emin(c) == 0
        rgb[e] = g[e]
    return rgb, 255, none(c)


def wgold(c):
    _, rgb = M.gold(c, WGOLD, engrave=False, base=0.56)
    return rgb, 255, none(c)


def moon(c):
    """The lit edge of the crescent, a comet's tail: pale at its bright end, blue where it fades (``fade``: from, to)."""
    c = c.raw
    k, sign = c.params.get("grow", (1, 1))
    a, b = c.params.get("fade", (0.85, 0.85))
    q = T.rise(c, k, sign)
    s = np.full(3, 1.1)
    s[k] = 0.28                                                   # streaks along it
    v = a + (b - a) * q + (fbm(c.p * s, 1.0, 2, 19) - 0.5) * 0.5
    nk = int(np.argmax(np.abs(c.n)))
    if nk != k:
        o = 3 - k - nk
        d = np.abs((c.p[:, o] - c.lo[o]) / max(c.hi[o] - c.lo[o], 1e-6) - 0.5) * 2
        v = v + 0.16 - 0.42 * d ** 2 if (c.hi[o] - c.lo[o]) * K.DENSITY > 3.5 else v
    return M.ramp(MOON, np.clip(v, 0.02, 0.99)), 255, ~none(c)


def star(c):
    """A star's rays: white in the middle, the set's gold toward the points (``pale``: so much whiter, for one far off)."""
    c = c.raw
    r = np.linalg.norm(c.p - np.array(c.params["middle"]), axis=1) / c.params["reach"]
    side = 0.0 if abs(c.n[2]) > 0.5 else (-0.06 if c.n[1] > 0.5 or c.n[0] < -0.5 else -0.24)
    return M.ramp(STAR, np.clip(1.10 - 0.95 * r ** 0.85 + side + c.params.get("pale", 0), 0.03, 1)), 255, ~none(c)


def halo(c):
    """A piece of a ring of starlight: warm white, golden along its edges."""
    return M.ramp(STAR, 0.78 - 0.30 * (M.emin(c) == 0) * (min(c.tw, c.th) > 2) - 0.08 * (c.N < 3)), 255, ~none(c)


def gem(c):
    x, y = np.abs(c.s - 0.5) * 2, np.abs(c.t - 0.5) * 2
    r = np.maximum(x, y)
    v = 1.0 - 0.46 * r + np.where((c.s < 0.5) & (c.t < 0.5), 0.10, 0) - np.where((c.s > 0.5) & (c.t > 0.5), 0.14, 0)
    if min(c.tw, c.th) < 4:
        v = np.full(c.N, 0.62) + np.where(c.t < 0.5, 0.15, -0.08)
    rgb = M.ramp(GEM, v)
    if min(c.tw, c.th) >= 4:
        rgb[(c.i == 1) & (c.j == 1)] = 255
    return rgb, 255, ~none(c)


def ray(c):
    """The string: a line of light with a slow pulse along it."""
    c = c.raw
    v = np.choose(np.floor((c.p[:, 1] - 8) * K.DENSITY + 0.01).astype(int) % 8, [0.99, 0.99, 0.99, 0.80, 0.62, 0.55, 0.62, 0.80])
    return M.ramp(MOON, v - (0.0 if abs(c.n[2]) > 0.5 else 0.13)), 255, ~none(c)


GRIP = M.pal("#060917", "#0a0f22", "#0e152f", "#131b3c", "#1e2a59", "#2d3f78", "#43589a")
SHAFT = M.pal("#0e152f", "#131b3c", "#1e2a59", "#253468", "#374b89", "#5467ac")
QUILL = M.pal("#2546a3", "#4f80da", "#74a2ee", "#a3c6fa", "#d6e8ff", "#ffffff")
SILVER = M.pal("#43589a", "#5467ac", "#6a7cbd", "#8c9bd0", "#aab6de", "#c8d0ea")
SHADERS = dict(navy=navy, wgold=wgold, moon=moon, star=star, halo=halo, gem=gem, ray=ray,
               wrap=K.recoloured(T.wrap, T.WRAP, GRIP), cord=K.recoloured(T.cord, T.CORD, SILVER), shaft=K.recoloured(T.shaft, T.WOOD, SHAFT),
               feather=K.recoloured(T.feather, T.FEATHER, QUILL))


# ============================================================================================ parts both share

def sparkle(P, c, r, deg, name, w=.8, short=.7, core=.34, body=True, **kw):
    """A star of four points in the x-y plane, the first toward ``deg``: each ray a wide half and a thin point, a square on its corner
    in the middle; the rays across are ``short`` as long. ``body``: a plain middle, what is left of it where its light is not drawn."""
    kw = dict(light=True, grow=None, middle=tuple(c), reach=r, **kw)
    n = 0
    for a, q in ((deg, 1), (deg + 90, short)):
        for long, wide in ((1, .55), (.58, 1)):
            h = w * (.34 + .05 * n)
            slat(P, c, a, (-r * q * long, r * q * long), (-w * wide / 2, w * wide / 2), (c[2] - h, c[2] + h), "star", name=f"{name} ray{n}", **kw)
            n += 1
    h = w * .58
    slat(P, c, deg + 45, (-r * core, r * core), (-r * core, r * core), (c[2] - h, c[2] + h), "star", name=name + " core", **kw)
    if body and r >= 1.9:
        slat(P, c, deg + 45, (-r * .24, r * .24), (-r * .24, r * .24), (c[2] - w * .27, c[2] + w * .27), "wgold", name=name + " body", grow=None, open=True)


def arrow(P, nock, y, z, length, thin=.6, bolt=False):
    """An arrow flying to -X, its nock at x = ``nock``: a dark shaft, a head of light in white gold, blue feathers."""
    x, h = nock - length, thin / 2
    P.box((x, y - h, z - h), (nock + .1, y + h, z + h), "shaft", name="shaft", drop=("west",))
    P.mid((nock - .25, y, z), (.6, thin + .2, thin + .2), "wgold", name="nock")
    P.mid((x + .1, y, z), (.9, thin + .3, thin + .3), "wgold", name="ferrule")
    P.spike((x - .2, y, z), [(.7, 1.2, 1.2), (.9, .75, .75), (.8, .4, .4)], 45, "x", (-1, 0, 0), mat="moon", over=None, tint=None, name="arrowhead", sink=.1,
            fade=(.5, 1))
    for a in (45, -45):
        lo, hi = (0 if a > 0 else -1.45, 0 if a < 0 else 1.45) if bolt else (-1.25, 1.25)
        P.box((nock - 3.6, y + lo, z), (nock - .5, y + hi, z), "feather", ang=a, org=(nock, y, z), axis="x", name="feather", root=y,
              drop=("up", "down", "east", "west"))


def strung(P, stage, tips, nock, z, icon):
    """The string from each tip to (``nock``, 8): a silver cord; from III on a line of light, the cord within, from IV a thicker one."""
    lit = stage >= 3
    t = (.7 if icon else .28) if stage < 4 else (.8 if icon else .34)
    for k, a in zip("ud", tips):
        P.line(a, (nock, 8), z, t, "ray" if lit else "cord", "string" + k, share="string", open=True, light=lit)
    if lit and not icon:
        for k, a in zip("ud", tips):
            P.line(a, (nock, 8), z, .14, "cord", "thread" + k, share="thread", open=True, sides=("west",))


def dash(P, c, r, deg, long, w, z, name, mat="halo", **kw):
    """A piece of a ring about ``c`` (radius ``r``) lying across the direction ``deg``."""
    slat(P, c, deg, (r - w / 2, r + w / 2), (-long / 2, long / 2), (z - w / 2, z + w / 2), mat, name=name, grow=None, **kw)


def blade(P, base, deg, long, w, name, z=.5, fade=(.95, .15)):
    """A feather of the armour's star wings: a blade of blue light, white at its root."""
    along, t = toward(deg)
    return P.spike(base, [(long * .5, w, z), (long * .3, w * .68, z * .8), (long * .2, w * .36, z * .6)], t, "z", along, mat="moon", over=None, tint=None,
                   name=name, fade=fade)


# ============================================================================================ the bow

BOW_STATES = ("idle", "pull0", "pull1", "pull2")
BEND = {"idle": (0, -22.5, -22.5, -45, -45, -67.5), "pull0": (0, -22.5, -22.5, -45, -45, -67.5), "pull1": (0, -22.5, -45, -45, -67.5, -67.5),
        "pull2": (0, -22.5, -45, -67.5, -67.5, -67.5)}
NOCK = {"pull0": 3.2, "pull1": None, "pull2": None}
# by stage: the segments' lengths as a share of stage III's, their thickness, the horn's star
GROW = ((.76, .74, 0), (.88, .88, 2.0), (1, 1, 2.9), (1, 1.04, 3.3), (1, 1.04, 3.0))


def bow(stage, state, icon=False):
    """I: a crescent of star metal, its inner edge alight, points of white gold, a silver string. II: the gem in its octagram, a
    star on each horn. III: the string is light, stars on the back, a ridge of white gold. IV: the star wings' blades about the
    riser, a great star behind the gem, stars let into the inner edge. V: a ring of stars goes round the riser, a star has left
    each horn."""
    P, half = Parts(), Parts()
    X = 3.6
    pick = lambda model, flat: flat if icon else model
    k, w, tip = GROW[stage - 1]
    # ---- the riser: the moon's middle, a window for the arrow, a wound grip
    half.box((X - 2.0 * w, 9.2, 6.35), (X + 1.65 * w, 9.65, 9.65), "wgold", name="lintel")
    segs = list(zip([L * k for L in (1.6, 2.7, 2.5, 2.4, 2.1, 1.7)], BEND[state]))
    ang = [a for _, a in segs]
    back, front, deep = [v * w for v in (2.05, 2.0, 1.75, 1.4, .95, .5)], [v * w for v in (1.5, 1.35, 1.1, .8, .5, .25)], (1.35, 1.3, 1.2, 1.0, .8, .55)

    def make(i, p, L, a):
        lap = [0 if n < 0 or n > 5 or ang[n] == a else .32 * back[i] for n in (i - 1, i + 1)]
        slat(half, p, a, (-lap[0] * .8, L + lap[1] * .8), (-back[i], front[i]), (8 - deep[i], 8 + deep[i]), "wrap" if i == 0 else "navy", name=f"moon{i}")
        if i:
            slat(half, p, a, (-.2, L + .1), (front[i] - .1, front[i] + .35), (8 - deep[i] * .45, 8 + deep[i] * .45), "moon", name=f"edge{i}", light=True,
                 fade=(.60 - i * .11, .49 - i * .11))
            if i < 5 and stage >= 3:
                slat(half, p, a, (-lap[0] * .8 - .07, L + lap[1] * .8 + .07), (-back[i] - .25, -back[i] + .2),
                     (8 - deep[i] * .34, 8 + deep[i] * .34), "wgold", name=f"ridge{i}")
            if i == 1 and stage >= 4 and not icon:                      # a star let into it, toward the hand
                for n, (up, wide) in enumerate(((.85, .24), (.24, .85))):
                    slat(half, p, a, (1.35 - up, 1.35 + up), (front[i] + .3, front[i] + .62 - n * .06), (8 - wide, 8 + wide), "wgold", name=f"inlay{n}",
                         grow=None, drop=("west",))
                slat(half, p, a, (.95, 1.75), (front[i] + .4, front[i] + .74), (7.6, 8.4), "gem", name="inlay gem", light=True, grow=None, drop=("west",))
    pts = half.limb((X, 9.6), segs, 1, make)
    # ---- a star on the horn, the hook of the string at its root; a smaller one on the back
    a = pts[6] + K.turn("z", ang[5]) @ np.array([.3, -.5, 0])
    slat(half, pts[6], ang[5], (-.9, -.15), (-.75, .65), (7.35, 8.65), "wgold", name="hook")
    e = pts[6] + K.turn("z", ang[5]) @ np.array([-.2, .9, 0])
    if tip:
        sparkle(half, tuple(e), pick(tip, tip + .4), pick(0, 45), "tip star", w=pick(.8, 1.1), short=pick(.7, 1))
    else:
        slat(half, pts[6], ang[5], (-.25, 1.2), (-.4, .35), (7.6, 8.4), "wgold", name="point")
        slat(half, pts[6], ang[5], (1.1, 2.1), (-.1, .3), (7.75, 8.25), "wgold", name="point end")
    if stage >= 3:
        o = pts[3] + K.turn("z", ang[2]) @ np.array([-back[2] - .55, -.4, 0])
        sparkle(half, tuple(o), pick(1.7, 2.2), pick(ang[2] - 45, 45), "back star", w=pick(.6, 1.0), core=.4)
    if stage >= 4:
        # the wings: three blades of light from behind the riser, the middle one the longest
        for n, (y, g, L) in enumerate(((10.2, 90, 2.6), (11.0, 67.5, 4.4), (12.3, 45, 3.4))):
            x = X - 1.7
            blade(half, (x, y, 8), g, L * pick(1, 1.15), pick(.95, 1.5), f"wing{n}", z=(.5, .66, .44)[n], fade=(.8, .1))
        half.box((X - 2.35, 9.75, 7.4), (X - 1.7, 13.0, 8.6), "wgold", name="wing root")
    if stage >= 5:
        # a star that has left the horn; the ring about the riser, open before the arrow, a star on each side of the gap
        f = e + K.turn("z", -45) @ np.array([0, 4.4, 0])
        if not icon:
            sparkle(half, tuple(f), 1.6, 45, "loose star", w=.6, short=1)
        r, c = pick(7.5, 7.2), np.array([X, 8, 8])
        for n, g in enumerate((45,) if icon else (45, 22.5)):
            dash(half, c, r, g, pick(1.9, 2.4), pick(.48, .8), 8, f"orbit{n}", light=True)
        o = c + K.turn("z", 67.5) @ np.array([0, r, 0])
        sparkle(half, tuple(o), pick(1.7, 2.3), pick(67.5, 45), "orbit star", w=pick(.7, 1.1), short=pick(.8, 1))
    P.extend(half.named())
    P.mirror(half, 1, twin=lambda e: True)
    for s in (1, -1):
        z = 8 + s * 1.3
        P.box((X - 1.9 * w, 6.5, z - .45), (X + 1.45 * w, 9.5, z + .45), "navy", name="cheek", drop=("up", "down"))
        c = (X - .1, 8)
        if stage >= 4:
            for n, (L, wide) in enumerate(((2.9, .75), (2.1, .65))):          # the great star behind the gem
                for g in (0, 90):
                    slat(P, c, g + n * 45, (-L, L), (-wide / 2, wide / 2),
                         sorted((z + s * (.47 + n * .06 + g / 90 * .03), z + s * (.78 - n * .06 - g / 90 * .03))), "wgold",
                         name=f"great star{n}", grow=None)
        P.mid((*c, z + s * .4), (2.0 if stage > 1 else 1.4, 2.0 if stage > 1 else 1.4, .5 if stage < 4 else 1.0), "wgold", ang=0 if stage > 1 else 45, name="octagram")
        if stage >= 2:
            P.mid((*c, z + s * .44), (2.0, 2.0, .5 if stage < 4 else 1.0), "wgold", ang=45, name="octagram turned")
            P.mid((*c, z + s * (.6 if stage < 4 else .85)), (1.4, 1.4, .6), "gem", ang=45, light=True, name="heart", drop=("north" if s > 0 else "south",))
    ax, ay = a[0], a[1]
    nock = ax if state == "idle" else ax + (NOCK[state] or (ay - 8) * np.tan(22.5 * K.RAD))
    strung(P, stage, ((ax, ay), (ax, 16 - ay)), nock, 8, icon)
    P.mid((nock, 8, 8), (.7, 1.3, .7), "wgold", name="serving", open=True)
    if state != "idle":
        arrow(P, nock, 8, 8, 14.6)
    return P.named()


def bow_display(stage):
    return K.bow_display(K.middle(bow(stage, "idle")), first=(.68, .66, .62, .58, .54)[stage - 1])


# ============================================================================================ the crossbow

CROSSBOW_STATES = ("idle", "pull0", "pull1", "pull2", "arrow")
SWEEP = {"idle": (-22.5, -45, -45, -67.5), "pull0": (-22.5, -45, -45, -67.5), "pull1": (-22.5, -45, -67.5, -67.5), "pull2": (-45, -45, -67.5, -67.5)}
SLACK = {"pull0": 2.6, "pull1": 3.6, "pull2": 5.2}
TOP = 8.9
# by stage: the arms' lengths as a share of stage III's, the head's star
REACH = ((.8, 2.6), (.9, 3.6), (1, 4.6), (1, 5.0), (1, 5.0))


def crossbow(stage, state, icon=False):
    """I: a comet, plain: a gem for a head, the arms swept back from it, a short tail. II: the head a star, stars at the arms' ends,
    a gem for a sight. III: more rays about the head, a second tail, a crescent for a butt. IV: a second pair of arms, of light,
    behind the first, a star in the crescent, lit rails. V: a ring of stars, open before it, goes round the head, the tails have broken into
    pieces that follow behind."""
    P, half = Parts(), Parts()
    held = "pull2" if state == "arrow" else state
    mid, (k, ray) = 7.9, REACH[stage - 1]
    pick = lambda model, flat: flat if icon else model
    # ---- the stock
    P.box((-4.2, 6.7, 6.2), (9.2, 9.3, 8.05), "navy", name="beam", trim=True)
    P.box((-3.0, 7.3, 5.5), (8.8, 8.7, 6.3), "wgold", name="keel")
    half.box((-2.6, 8.5, 7.9), (8.0, 9.15, 8.5), "navy", name="rail", drop=("north",))
    # ---- the comet's head: a star of eight points in a collar of white gold, the four between shorter and blue
    H = (-6.7, 8, 7.3)
    P.box((-5.2, 6.3, 5.8), (-4.2, 9.7, 8.3), "wgold", name="collar")
    P.mid(H, (1.7, 1.7, 1.7), "wgold", ang=45, name="head core", open=True)
    P.mid(H, (2.3, 2.3, 2.3), "gem", ang=45, name="head", light=True)
    P.mid(H, (1.9, 2.0, 2.0), "gem", ang=45, axis="x", name="head turned", light=True)
    if stage >= 2:
        sparkle(P, H, pick(ray, ray + .4), pick(90, 45), "head star", w=1.3, short=pick(.8, 1), core=.2, body=False)
        P.mid(H, (.64, .64, 5.0 * min(ray, 4.6) / 4.6), "star", name="head upright", light=True, middle=H, reach=4.6)
    else:
        along, t = toward(90)
        P.spike(H, [(2.0, 1.1, 1.1), (.9, .6, .6)], t, "z", along, mat="wgold", lit=False, name="lead", sink=0)
    if stage >= 3:
        for n, g in enumerate((45, -45)):
            slat(P, H, g, (-2.2, 2.2), (-.26, .26), (H[2] - .35 + n * .04, H[2] + .35 - n * .04), "moon", name=f"head ray{n}", light=True, both=True, fade=(.9, .2))
    # ---- the arms: star metal, its trailing edge alight, a star at the tip
    segs = list(zip([L * k for L in (1.8, 2.5, 2.4, 1.8)], SWEEP[held]))
    ang = [a for _, a in segs]
    w, h = [v * (.8, .9, 1, 1, 1)[stage - 1] for v in (1.25, 1.05, .8, .5)], (1.1, .95, .75, .55)

    def make(i, p, L, a):
        slat(half, p, a, (-.4, L + .2), (-w[i], w[i] * .7), (mid - h[i], mid + h[i]), "navy", name=f"arm{i}")
        slat(half, p, a, (-.2, L + .15), (w[i] * .7 - .1, w[i] * .7 + .4), (mid - h[i] * .5, mid + h[i] * .5), "moon", name=f"edge{i}", light=True,
             fade=(.80 - i * .06, .76 - i * .06))
    pts = half.limb((-4.0, 9.4), segs, 1, make)
    e = pts[4] + K.turn("z", ang[3]) @ np.array([0, .7, 0])
    if stage >= 2:
        r = (0, 1.6, 2.1, 2.5, 2.5)[stage - 1]
        sparkle(half, (e[0], e[1], mid), pick(r, r + .5), pick(90, 45), "tip star", w=pick(.7, 1.0), short=pick(.7, 1), body=False)
    else:
        slat(half, pts[4], ang[3], (-.1, 1.5), (-.34, .24), (mid - .4, mid + .4), "wgold", name="point")
    # ---- the tails between the arms and the stock
    tails = (((-67.5, 5.0, 1.0, -3.6, 9.4),), ((-67.5, 6.2, 1.1, -3.6, 9.4),), ((-67.5, 7.2, 1.1, -3.6, 9.4), (-90, 8.0, .9, -3.6, 9.65)))[min(stage, 3) - 1]
    for n, (deg, L, wide, x, y) in enumerate(() if icon and stage < 4 else tails):
        along, t = toward(deg)
        half.spike((x, y, 6.95 + n * .07), [(L * .42, wide, .8), (L * .33, wide * .65, .6), (L * .25, wide * .35, .4)], t, "z", along, mat="moon", over=None, tint=None,
                   name=f"tail{n}", fade=(1.0, .12))
    if stage >= 4:
        # blades of the star wings out of the arms' backs, following them
        for n, (i, g, L) in enumerate(((1, -67.5, 4.6), (2, -67.5, 5.4), (3, -90, 4.4))[slice(1, 2) if icon else slice(0, 3)]):
            o = pts[i] + K.turn("z", ang[i]) @ np.array([w[i] * .5, .8, 0])
            blade(half, (o[0], o[1], mid - (.64, .47, .27)[n]), g, L, pick(.9, 1.3), f"wing{n}")
        half.box((-2.4, 8.74, 8.32), (7.8, 8.9, 8.56), "ray", name="lit rail", light=True, along=0, drop=("north", "east", "west"))
        sparkle(P, (17.0, 8, 6.2), pick(1.6, 2.2), pick(90, 45), "moon star", w=.7, short=pick(.8, 1))
    if stage >= 5:
        r = pick(6.0, 5.6)
        for n, g in enumerate(pick((45, 0), (45, 22.5))):
            dash(half, H, r, g, pick(1.9, 2.2), pick(.36, .8), H[2], f"orbit{n}", light=True)
        o = np.array(H) + K.turn("z", pick(22.5, 67.5)) @ np.array([0, r, 0])
        sparkle(half, tuple(o), pick(1.7, 1.9), pick(22.5, 45), "orbit star", w=pick(.6, 1.0), short=1)
        for n, (x, y, L) in enumerate(() if icon else ((5.6, 14.6, 1.8), (8.4, 15.4, 1.3))):
            slat(half, (x, y, 0), -90, (0, L), (-.3 + n * .06, .3 - n * .06), (mid - .9, mid - .4 - n * .1), "moon", name=f"trail{n}", light=True, fade=(.7, .1))
    # ---- the lock, the sight, trigger, grip; the butt a second, smaller moon
    half.box((6.6, 8.55, 8.2), (8.2, 9.45, 9.2), "wgold", name="claw")
    P.mid((9.2, 8, 8.15), (1.7, 1.7, .6), "wgold", ang=45, name="sight")
    if stage >= 2:
        P.mid((9.2, 8, 8.35), (1.1, 1.1, .6), "gem", ang=45, light=True, name="sight gem", drop=("north",))
    P.box((7.6, 7.75, 3.7), (8.1, 8.25, 5.7), "wgold", ang=-22.5, org=(7.9, 8, 5.6), axis="y", name="trigger")
    P.box((6.2, 7.4, 3.3), (10.3, 8.6, 3.75), "wgold", name="guard")
    P.box((6.3, 7.6, 3.6), (6.8, 8.4, 5.6), "wgold", name="guard front")
    P.box((9.7, 7.6, 3.6), (10.2, 8.4, 5.9), "wgold", name="guard back")
    P.box((9.1, 6.95, 5.7), (12.4, 9.05, 7.8), "wrap", name="grip", along=0)
    P.box((8.9, 6.6, 5.45), (9.5, 9.4, 8.15), "wgold", name="band", share="band")
    P.box((12.2, 6.6, 5.45), (12.8, 9.4, 8.15), "wgold", name="band back", share="band")
    P.box((12.6, 7.0, 5.0), (14.3, 9.0, 7.8), "navy", name="butt", trim=True)
    P.box((13.9, 6.9, 4.4), (15.1, 9.1, 8.0), "navy", name="horn mid")
    P.box((15.0, 7.1, 4.9), (15.35, 8.9, 7.5), "moon", name="horn mid edge", light=True, grow=(2, 1), fade=(.6, .8))
    q = np.array([14.5, 8.9, 6.2])
    for i, (g, L, b, f, d) in enumerate(((-22.5, 1.5, .6, .55, 1.65), (-45, 1.4, .5, .4, 1.4), (-67.5, 1.3, .35, .25, 1.1))[:(1, 2, 3, 3, 3)[stage - 1]]):
        slat(half, q, g, (-.15, L + .15), (-b, f), (6.2 - d, 6.2 + d), "navy", name=f"horn{i}")
        slat(half, q, g, (-.1, L + .1), (f - .1, f + .3), (6.2 - d * .7, 6.2 + d * .7), "moon", name=f"horn edge{i}", light=True, fade=(.7, .6))
        q = q + K.turn("z", g) @ np.array([0, L, 0])
    P.extend(half.named())
    P.mirror(half, 1, twin=lambda e: True)
    # ---- the string, and the bolt in the groove
    a = pts[4] + K.turn("z", ang[3]) @ np.array([.4, -.2, 0])
    nock = a[0] if state == "idle" else a[0] + SLACK[held]
    strung(P, stage, ((a[0], a[1]), (a[0], 16 - a[1])), nock, TOP, icon)
    P.mid((nock, 8, TOP), (.62, 1.2, .62), "wgold", name="serving", open=True)
    if state == "arrow":
        arrow(P, nock - .2, 8, TOP + .06, 9.4, bolt=True)
    return P.named()


def crossbow_display(stage):
    return K.crossbow_display(K.middle(crossbow(stage, "idle")), first=(.68, .67, .66, .62, .58)[stage - 1], low=(0, 0, 0, .2, .3)[stage - 1])


# ============================================================================================ what build.py draws

STAGES = (1, 2, 3, 4, 5)
LINE = (7, 12, 36)                                                # round the icons, as on the set's other weapons
KINDS = {
    "bow": dict(states=BOW_STATES, make=bow, display=bow_display, up="y", icons={"": "idle"}, line=LINE, yaw=18, fill=(.82, .91, 1, 1, 1)),
    "crossbow": dict(states=CROSSBOW_STATES, make=crossbow, display=crossbow_display, up="z", icons={"": "idle", "_arrow": "arrow"}, line=LINE, yaw=0, fill=(.86, .93, 1, 1, 1)),
}
