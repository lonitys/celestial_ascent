"""The Imperial bow and crossbow: plates of purpur in gold rims on a core of obsidian, end rods for lights, the ender eye. Purpur,
gold, eye and violet light are the Imperial armour's (tools/art/armor/imperial_armor.py). The bow stands straight as a tower and
turns to its string only at the top; the crossbow is a machine, its gear a notch further in every draw."""
import numpy as np

import elkit as K
from elkit import Parts, slat, toward
import mats as M
import titan as T
from armorlib import fbm
from imperial_armor import CAPE, DARK, ECORE, EYE, GOLD, PURPUR
from titan import none

CORE = M.pal("#0b0610", "#160a24", "#200f31", "#2b1540", "#371b50", "#4a245d")
LIGHT = M.pal("#a45ae2", "#bf7ff0", "#d6a4fa", "#e8c8ff", "#f5e4ff", "#ffffff")          # the end rods', the cape's violet to white


# ============================================================================================ materials

def plate(c):
    """A plate of purpur: a gold rim (``rim`` texels), a lilac line set in it, and in the middle of a large one an inlay: a gold
    cross with a bright heart, or along a long one a line of gold (``inlay`` False: none). ``rim`` 0: purpur alone, for the icon."""
    small, rim = min(c.tw, c.th), c.params.get("rim", 1)
    v, rgb = M.metal(c, PURPUR, base=0.50 if rim else c.params.get("bright", 0.50), noise=0.02, sheen_amt=0.12, extra=M.panel(c, 2, 12, 0.10))
    if small >= 4 and rim:
        e = M.emin(c)
        _, gold_ = M.gold(c, GOLD, engrave=False, base=0.66)
        rgb[e < rim] = gold_[e < rim]
        if small >= 7:
            rgb[e == rim] = np.where((c.j < c.th / 2)[e == rim][:, None], PURPUR[2], PURPUR[3])
        if small >= 10:
            line = e == rim + 1
            rgb[line] = np.where((c.j < c.th / 2)[line][:, None], PURPUR[10], PURPUR[8])
        if small >= 9 and c.params.get("inlay", True):
            if max(c.tw, c.th) < small * 1.4:
                r = np.abs(c.i - (c.tw - 1) / 2) + np.abs(c.j - (c.th - 1) / 2)
                rgb[r < 3.2] = GOLD[7]
                rgb[(r < 3.2) & (c.j > (c.th - 1) / 2)] = GOLD[5]
                rgb[r < 1.2] = GOLD[8]
            else:
                u, n, w, m = (c.i, c.tw, c.j, c.th) if c.tw < c.th else (c.j, c.th, c.i, c.tw)
                run = (np.abs(u - (n - 1) / 2) < (1.1 if n % 2 == 0 else 0.6)) & (w > rim + 2) & (w < m - rim - 3)
                rgb[run] = GOLD[8]
                rgb[run & ((w == rim + 3) | (w == m - rim - 4))] = GOLD[6]
    return rgb, 255, none(c)


def gold(c):
    v, rgb = M.gold(c, GOLD, engrave=False)
    if c.params.get("band") and min(c.tw, c.th) >= 2:
        u = c.i if c.tw >= c.th else c.j
        rgb[(u % 4 == 1) & (M.emin(c) >= (1 if min(c.tw, c.th) > 2 else 0))] = GOLD[3]
    return rgb, 255, none(c)


def purpur(c):
    v, rgb = M.metal(c, PURPUR, base=0.46, noise=0.03, sheen_amt=0.08, extra=M.panel(c, 2, 9, 0.14))
    return rgb, 255, none(c)


def core(c):
    """What the plates lie on: obsidian, nearly black, with a violet sheen."""
    v, rgb = M.metal(c, CORE, base=0.42, noise=0.05, hi=0.35, lo=0.15, sheen_amt=0.18, ao=0.5)
    return rgb, 255, none(c)


def dark(c):
    v = 0.55 + M.bevel(c, 0.25, 0.2) - c.ao * 0.4 + (fbm(c.p, 0.9, 2, 41) - 0.5) * 0.3
    return M.ramp(DARK, v, c, 0.4), 255, none(c)


def eye(c):
    """The ender eye: a square in a dark lid, its slit upright (``slit``: the axis of the picture it runs along, 1 is up)."""
    if min(c.tw, c.th) < 5:
        return M.ramp(EYE, np.where(c.t < 0.5, 0.75, 0.5)), 255, ~none(c)
    x, y = (c.s - 0.5) * 2, (c.t - 0.5) * 2
    along, n = (np.abs(y), c.tw) if c.params.get("slit", 1) else (np.abs(x), c.th)
    across = np.abs(x) if c.params.get("slit", 1) else np.abs(y)
    rgb = M.ramp(EYE, 1.06 - np.maximum(np.abs(x), np.abs(y)) * 0.62 - np.where(y > 0.2, 0.14, 0))
    rgb[(across * n < 1.3) & (along < 0.72)] = (8, 26, 22)
    rgb[M.emin(c) == 0] = EYE[1]
    rgb[(c.i == 1) & (c.j == 1)] = (235, 255, 248)
    return rgb, 255, ~none(c)


def rod(c):
    """An end rod's light: violet where it leaves its socket, white from its middle on."""
    c = c.raw
    k, sign = c.params.get("grow", (1, 1))
    q = T.rise(c, k, sign)
    v = 0.34 + 0.75 * q
    nk = int(np.argmax(np.abs(c.n)))
    if nk != k:
        o = 3 - k - nk
        at = (c.p[:, o] - c.lo[o]) * K.DENSITY
        v = v - np.where((at < 1) | (at > (c.hi[o] - c.lo[o]) * K.DENSITY - 1), 0.16, 0)
    return M.ramp(LIGHT, v), 255, ~none(c)


def wire(c):
    """A string of twisted gold wire."""
    c = c.raw
    v = np.choose(np.floor((c.p[:, 1] - 8) * K.DENSITY + 0.01).astype(int) % 3, [0.95, 0.80, 0.55])
    return M.ramp(GOLD, v - (0.0 if abs(c.n[2]) > 0.5 else 0.12)), 255, none(c)


def seam(c):
    """A line of the rods' light let into a plate or run along a rim (``tone``: how white)."""
    c = c.raw
    side = 0.0 if abs(c.n[2]) > 0.5 or abs(c.n[0]) > 0.5 else -0.1
    return M.ramp(LIGHT, np.full(c.N, c.params.get("tone", 0.55) + side) + (fbm(c.p, 0.6, 2, 5) - 0.5) * 0.2), 255, ~none(c)


def pearl(c):
    """The heart of an ender crystal: rose, white where the light falls."""
    r = np.maximum(np.abs(c.s - 0.5), np.abs(c.t - 0.5)) * 2
    return M.ramp(ECORE, 1.0 - 0.6 * r + np.where((c.s < 0.5) & (c.t < 0.5), 0.15, -0.05)), 255, ~none(c)


def beam(c):
    """The string of light: the rods' white, a violet pulse along it."""
    c = c.raw
    v = np.choose(np.floor((c.p[:, 1] - 8) * K.DENSITY + 0.01).astype(int) % 8, [0.99, 0.99, 0.95, 0.75, 0.5, 0.35, 0.5, 0.75])
    return M.ramp(LIGHT, v - (0.0 if abs(c.n[2]) > 0.5 else 0.12)), 255, ~none(c)


GRIP = M.pal("#14072a", "#1f0b3c", "#2c1052", "#3b166a", "#4c1d84", "#5f259e", "#7430b8")
SHAFT = M.pal("#1f0f2a", "#2c1539", "#3a1c4a", "#4a245d", "#5b2d71", "#6d3785")
QUILL = M.pal("#8b6fb0", "#a98dcb", "#c4abe0", "#dcc8f0", "#efe2fa", "#ffffff")
SHADERS = dict(plate=plate, gold=gold, purpur=purpur, core=core, dark=dark, eye=eye, rod=rod, wire=wire, seam=seam, pearl=pearl, beam=beam,
               wrap=K.recoloured(T.wrap, T.WRAP, GRIP), shaft=K.recoloured(T.shaft, T.WOOD, SHAFT),
               feather=K.recoloured(T.feather, T.FEATHER, QUILL))


# ============================================================================================ parts both share

def lamp(P, base, deg, long, w, name, axis="z"):
    """An end rod: a gold socket and the light standing in it."""
    along, ang = toward(deg)
    P.spike(base, [(.45, w + .45, w + .45)], ang, axis, along, mat="gold", lit=False, name=name + " socket", sink=.15)
    return P.spike(base, [(long, w, w)], ang, axis, along, mat="rod", over=None, tint=None, name=name, sink=-.4)


def wheel(P, c, r, deg, z, name, teeth=8, mat="gold", face="gold", disc=(.66, .60)):
    """A gear lying flat, its first tooth toward ``deg``: bars through its middle, each a hair lower than the last, all with the
    same texels, and a disc of two squares on them."""
    for n in range(teeth // 2):
        a = deg + n * 360 / teeth
        slat(P, c, a, (-r, r), (-r * .17, r * .17), (z[0] + n * .03, z[1] - n * .03), mat, name=f"{name} teeth{n}", share=name + " teeth", grow=None)
    for n in range(2):
        s = r * disc[n]
        slat(P, c, deg + n * 45, (-s, s), (-s, s), (z[0] - .12 + n * .04, z[1] + .12 - n * .04), face, name=f"{name} disc{n}", grow=None)


def crystal(P, c, deg, r, name, wide=.34):
    """An ender crystal: a heart of rose light in a loose square of gold rods, the square's corner toward ``deg``."""
    P.mid(c, (r * .8,) * 3, "pearl", ang=45, name=name + " heart", light=True)
    P.mid(c, (r * .68, r * 1.0, r * .68), "pearl", ang=45, axis="y", name=name + " facet", light=True)
    P.mid(c, (r * .5,) * 3, "purpur", ang=45, name=name + " core", open=True)
    for n in range(4):
        a = deg + 45 + n * 90
        slat(P, c, a, (r * .72, r * .72 + wide), (-r * .72 - .1 * (n % 2), r * .72 + .1 * (n % 2)), (c[2] - .22 - .04 * (n % 2), c[2] + .22 + .04 * (n % 2)), "gold",
             name=f"{name} frame{n}", share=f"{name} frame{n % 2}", grow=None)


def arrow(P, nock, y, z, length, thin=.6, bolt=False):
    """An arrow flying to -X, its nock at x = ``nock``: a dark shaft, a gold head, violet feathers."""
    x, h = nock - length, thin / 2
    P.box((x, y - h, z - h), (nock + .1, y + h, z + h), "shaft", name="shaft", drop=("west",))
    P.mid((nock - .25, y, z), (.6, thin + .2, thin + .2), "gold", name="nock")
    P.mid((x + .1, y, z), (.9, thin + .3, thin + .3), "gold", name="ferrule")
    P.spike((x - .2, y, z), [(.7, 1.3, 1.3), (.9, .8, .8), (.7, .4, .4)], 45, "x", (-1, 0, 0), mat="gold", lit=False, name="arrowhead", sink=.1)
    for a in (45, -45):
        lo, hi = (0 if a > 0 else -1.45, 0 if a < 0 else 1.45) if bolt else (-1.25, 1.25)
        P.box((nock - 3.6, y + lo, z), (nock - .5, y + hi, z), "feather", ang=a, org=(nock, y, z), axis="x", name="feather", root=y,
              drop=("up", "down", "east", "west"))


def strung(P, stage, tips, nock, z, icon):
    """The string from each tip to (``nock``, 8): gold wire; from IV on a line of light with the wire within."""
    lit = stage >= 4
    for k, a in zip("ud", tips):
        P.line(a, (nock, 8), z, (.8 if icon else .3) if lit else (.7 if icon else .28), "beam" if lit else "wire", "string" + k, share="string", open=True,
               light=lit)
    if lit and not icon:
        for k, a in zip("ud", tips):
            P.line(a, (nock, 8), z, .16, "wire", "thread" + k, share="thread", open=True, sides=("west",))


# ============================================================================================ the bow

BOW_STATES = ("idle", "pull0", "pull1", "pull2")
# each segment's angle from the shoulder out: two straight ones, the turn to the string, the tip
BEND = {"idle": (0, 0, -45, 0), "pull0": (0, 0, -45, 0), "pull1": (0, -22.5, -45, 0), "pull2": (-22.5, -45, -67.5, -22.5)}
NOCK = {"pull0": 3.7, "pull1": None, "pull2": None}               # how far behind the tips the arrow's nock is; None: 22.5 degrees
# by stage: how high the shoulder's plate reaches, the segments' lengths, the blade's
TALL = ((13.4, (1.1, 1.0, 2.3, 1.5), .6), (13.8, (1.4, 1.35, 2.8, 1.5), .8), (14.2, (1.75, 1.7, 3.2, 1.5), 1), (14.2, (1.75, 1.7, 3.2, 1.5), 1),
        (14.2, (2.4, 2.4, 2.9, 1.5), 1))


def bow(stage, state, icon=False):
    """I: a tower of plates, a short light on each turn. II: the eye, a storey's cornice more, a light before each shoulder.
    III: two lights in a bracket, a seam of light toward the string, a taller blade. IV: the string is light, three lights in the
    bracket, eyes on the shoulders, a horn at each tip. V: the storeys have come apart, rods of light hold them; an ender crystal
    floats before each shoulder, the tips float, the cornices are lit."""
    P, half = Parts(), Parts()
    X = 4.6
    top, long, k = TALL[stage - 1]
    pick = lambda model, flat: flat if icon else model
    # ---- the riser: an eye on each cheek, a wound grip between gold bands, the shoulder a tall plate under a cornice
    half.box((X - 1.4, 9.2, 6.1), (X + 1.4, 9.75, 9.9), "gold", name="lintel", band=True)
    half.box((X - .95, 9.65, 7.05), (X + .95, 11.0, 8.95), "wrap", name="grip", drop=("up", "down"))
    half.box((X - 1.5, 10.85, 6.35), (X + 1.5, 11.4, 9.65), "gold", name="band", band=True)
    half.box((X - 1.7, 11.35, 6.5), (X + pick(1.25, .7), top, 9.5), "plate", name="shoulder", rim=pick(1, 0), bright=.7)
    half.box((X - 2.05, top - .15, 6.15), (X + 1.55, top + .35, 9.85), "gold", name="cornice", band=True)
    # ---- the limb, two storeys and the turn to the string: a core of obsidian in purpur plates, a cornice on each storey
    segs = list(zip((long[0] * .8, long[1] * .8, long[2] * 1.37, long[3]) if icon else long, BEND[state]))
    ang = [a for _, a in segs]
    cx, cz = (.8, .75, .65), (.95, .85, .7)                       # the core's half width and half depth
    px, pz = pick((.85, .75, .6), (1.2, 1.1, .9)), (1.3, 1.15, .95)                     # how far the plate stands out behind it, its half depth
    gap = 1.15 if stage >= 5 and not icon else 0                                # the storeys apart: a rod where the core was

    def make(i, p, L, a):
        if i == 3:
            return
        lo, hi = (gap, L) if i < 2 else (0, L)
        if gap and i < 2:
            slat(half, p, a, (-.3, L + .15), (-.22, .22), (7.78, 8.22), "core", name=f"pin{i}", share="pin", open=True)
            slat(half, p, a, (.1, gap + .1), (-.42, .42), (7.58, 8.42), "rod", name=f"held{i}", light=True, open=True, grow=None)
        slat(half, p, a, (lo - (.3 if not gap or i == 2 else 0), hi + (0 if gap and i < 2 else .15)), (-cx[i], pick(cx[i], -.3)),
             (8 - cz[i], 8 + cz[i]), "core", name=f"core{i}")
        slat(half, p, a, (lo + .05, hi - .05), (-cx[i] - px[i], cx[i] - pick(.35, .7)), (8 - pz[i], 8 + pz[i]), "plate", name=f"plate{i}", rim=pick(1, 0), bright=.7)
        if stage >= 3 and not icon:
            slat(half, p, a, (lo + .3, hi - .3), (cx[i] - .1, cx[i] + .09), (7.74, 8.26), "seam", name=f"seam{i}", light=True,
                 drop=("west",) if toward(a)[0][1] else ())
    pts = half.limb((X + .1, top + .15), segs, 1, make)
    for i, (d, g) in ((1, (.12, .22)), (2, (.24, .32))):
        if i == 2 or stage > 1 and not icon:
            slat(half, pts[i], ang[i - 1], (-.2, .25 + .1 * (i - 1)), (-cx[i - 1] - px[i - 1] - g, cx[i - 1] + g), (8 - pz[i - 1] - d, 8 + pz[i - 1] + d), "gold",
                 name=f"ring{i}", band=True)
    # ---- a light on the turn, as on a tower; the tip: a hook for the string, a blade turned up
    spire = pts[2] + K.turn("z", ang[2] + 45) @ np.array([-1.0, .3, 0])
    lamp(half, tuple(spire), ang[2] + 45, (1.3, 2.0, 2.7, 2.9, 2.9)[stage - 1], .7, "spire")
    e = pts[3]
    slat(half, e, ang[2], (-.45, .4), (-.95, .9), (7.0, 9.0), "gold", name="hook")
    o = e + (K.turn("z", ang[3]) @ np.array([0, 1.0, 0]) if stage >= 5 else 0)      # it floats
    if stage >= 5:
        slat(half, e, ang[3], (.2, 1.3), (-.3, .3), (7.7, 8.3), "rod", name="held tip", light=True)
    slat(half, o, ang[3], (.1, 1.5 * k), (-.7, .55), (7.5, 8.5), "plate", name="blade", edge=True)
    slat(half, o, ang[3], (1.5 * k - .1, 2.3 * k), (-.35, .5), (7.65, 8.35), "gold", name="blade point")
    slat(half, o, ang[3], (2.3 * k - .1, 2.9 * k), (.05, .4), (7.8, 8.2), "gold", name="blade end")
    # ---- the lights before the shoulder: one, two, three in a bracket, the inner the taller
    if stage >= 2:
        rods = ((-2.75, 1.7),) if stage == 2 else ((-2.75, 2.7), (-3.85, 1.6)) if stage == 3 else ((-2.75, 3.9), (-3.85, 2.8), (-4.95, 1.7))
        out = rods[-1][0] - .75
        half.box((X + out, 11.75, 7.4), (X - 1.55, 12.25, 8.6), "gold", name="bracket")
        half.box((X - 2.15, 11.95, 7.55), (X - 1.6, min(13.6, top - .2), 8.45), "gold", name="bracket back")
        for n, (x, h) in enumerate(rods):
            lamp(half, (X + x, 12.2, 8), 0, h, .6, f"lamp{n}")
    if stage >= 4:
        # eyes on the shoulders' sides in turned gold; a horn of gold from the tip back over the turn
        side = Parts()
        if not icon:
            side.mid((X - .2, 12.8, 9.55), (1.75, 1.75, .5), "gold", ang=45, name="brooch")
        side.mid((X - .2, 12.8, 9.72), (pick(1.25, 2.1), pick(1.25, 2.1), .5), "eye", light=True, name="brooch eye", drop=("north",))
        half.extend(side)
        half.mirror(side, 2, twin=lambda e: True)
        h = e + K.turn("z", ang[3]) @ np.array([-.4, .3, 0])
        slat(half, h, ang[3] + 45, (.1, pick(1.9, 2.6)), (-.5, .4), (7.55, 8.45), "gold", name="horn")
        slat(half, h, ang[3] + 45, (pick(1.8, 2.5), pick(2.9, 3.8)), (-.1, .33), (7.7, 8.3), "gold", name="horn point")
        half.box((X - 1.9, top - .27, 6.3), (X + 1.4, top - .13, 9.7), "seam", name="lit cornice", light=True, drop=("up", "down"))
    if stage >= 5:
        crystal(half, (X - pick(5.0, 5.6), 17.3, 8), 0, pick(1.7, 2.0), "crystal", wide=pick(.34, .8))
        slat(half, pts[2], ang[1], (-.33, -.17), (-cx[1] - px[1] - .22, cx[1] + .22), (8 - pz[1] - .14, 8 + pz[1] + .14), "seam", name="lit ring", light=True)
    # ---- both halves, and what crosses the middle
    P.extend(half.named())
    P.mirror(half, 1, twin=lambda e: e.light or stage >= 4)
    for s in (1, -1):
        z = 8 + s * 1.35
        P.box((X - 1.25, 6.6, z - .45), (X + 1.25, 9.4, z + .45), "plate", name="cheek", drop=("up", "down"), inlay=False)
        P.mid((X, 8, z + s * .4), (2.35, 2.35, .5), "gold", ang=45, name="setting")
        if stage >= 2:
            P.mid((X, 8, z + s * .6), (1.75, 1.75, .6), "eye", light=True, name="eye", drop=("north" if s > 0 else "south",))
        else:
            P.mid((X, 8, z + s * .5), (1.75, 1.75, .5), "purpur", ang=45, name="hub", drop=("north" if s > 0 else "south",))
            P.mid((X, 8, z + s * .6), (1.0, 1.0, .5), "gold", ang=45, name="stud", drop=("north" if s > 0 else "south",))
        if stage >= 5:
            P.mid((X, 8, z + s * .44), (2.6, 2.6, .3), "seam", ang=45, light=True, name="lit setting", drop=("north" if s > 0 else "south",))
    # ---- the string, and the arrow on it
    a = e + K.turn("z", ang[2]) @ np.array([.7, 0, 0])
    ax, ay = a[0], a[1]
    nock = ax if state == "idle" else ax + (NOCK[state] or (ay - 8) * np.tan(22.5 * K.RAD))
    strung(P, stage, ((ax, ay), (ax, 16 - ay)), nock, 8, icon)
    P.mid((nock, 8, 8), (.7, 1.3, .7), "wrap", name="serving", open=True)
    if state != "idle":
        arrow(P, nock, 8, 8, 13.2)
    return P.named()


def bow_display(stage):
    return K.bow_display(K.middle(bow(stage, "idle")), first=(.68, .66, .62, .58, .53)[stage - 1])


# ============================================================================================ the crossbow

CROSSBOW_STATES = ("idle", "pull0", "pull1", "pull2", "arrow")
# each arm's segments (positive forward, away from the string): loading sweeps them back
SWEEP = {"idle": (0, 0, -22.5), "pull0": (0, -22.5, -22.5), "pull1": (0, -22.5, -45), "pull2": (-22.5, -22.5, -45)}
SLACK = {"pull0": 2.4, "pull1": 2.95, "pull2": None}              # how far behind the tips the string's middle is; None: 22.5 degrees
TURN = {"idle": 0, "pull0": 67.5, "pull1": 135, "pull2": 202.5}   # the gear: a tooth and a half a notch
TOP = 8.9                                                         # the height of the string and the bolt
ARM = ((1.7, 1.8, 1.5), (1.9, 2.0, 1.8), (2.0, 2.2, 2.0), (2.0, 2.2, 2.0), (2.0, 2.2, 3.1))


def crossbow(stage, state, icon=False):
    """I: a plain stock of purpur, the gear at its latch with one tooth a light, a disc at each arm's end. II: the eye in the
    gear, toothed wheels at the arms, lights at the rails' ends. III: the wheels larger, a sentinel's long barrel. IV: a smaller
    gear on either side turns against the great one, the string is light, lights along the arms, lit rails. V: the arms' ends
    have come loose, rods of light hold them; an ender crystal floats before the barrel; lit frames."""
    P, half = Parts(), Parts()
    held = "pull2" if state == "arrow" else state
    n, mid = CROSSBOW_STATES.index(held), 7.9
    pick = lambda model, flat: flat if icon else model
    # ---- the stock: a purpur beam on a keel of obsidian, gold rails that run on before the bow
    fore = (1.6, .8, 0, 0, 0)[stage - 1]                          # how much shorter the barrel is
    P.box((-.6, 6.6, 6.2), (9.4, 9.4, 8.05), "plate", name="beam", rim=pick(1, 0))
    P.box((-5.4 + fore, 7.25, 5.5), (9.0, 8.75, 6.3), "core", name="keel")
    P.box((-6.3 + fore, 7.15, 6.25), (-3.2, 8.85, 7.9), "dark", name="barrel")
    half.box((-7.2 + fore, 8.5, 7.75), (5.4, 9.15, 8.45), "gold", name="rail", drop=("north",))
    half.box((-7.6 + fore, 8.35, 6.9), (-6.9 + fore, 9.3, 8.6), "gold", name="rail end")
    if stage >= 2:
        lamp(half, (-7.5 + fore, 8.82, 7.75), 90, (0, .9, 1.7, 2.1, 2.1)[stage - 1], .6, "muzzle")
    # ---- the head: a housing between two gold frames
    P.box((-3.4, 5.7, 5.9), (-.4, 10.3, 8.0), "plate", name="head", rim=pick(1, 0))
    for x in (-3.65, -.8):
        P.box((x, 5.35, 5.6), (x + .6, 10.65, 7.95), "gold", name="frame", share="frame", band=True)
        if stage >= 2:
            half.box((x + .05, 9.05, 7.8), (x + .55, 10.5, 9.3), "gold", name="jaw", share="jaw")
    # ---- the arms: a leaf of purpur before a spring of obsidian, a wheel at the end
    segs = list(zip(ARM[stage - 1], SWEEP[held]))
    ang = [a for _, a in segs]
    w, h = pick((.8, .7, .6), (.5, .45, .4)), (1.1, .95, .8)
    apart = 1.2 if stage >= 5 else 0

    def make(i, p, L, a):
        lo = apart if i == 2 else 0
        slat(half, p, a, (lo - (.25 if not lo else 0), L + .15), (-w[i] - .4, .1 + .04 * i), (mid - h[i], mid + h[i]), "plate", name=f"leaf{i}", rim=pick(1, 0))
        if not icon:
            slat(half, p, a, (lo - (.2 + .04 * i if not lo else -.1), L + .15), (.45 - .04 * i, .45 + w[i] * .7),
                 (mid - h[i] * .6, mid + h[i] * .6), "core", name=f"spring{i}")
        if lo:
            slat(half, p, a, (-.2, lo + .3), (-.17, .11), (mid - .15, mid + .15), "core", name="pin", open=True)
            slat(half, p, a, (.2, lo + .05), (-.4, .4), (mid - .4, mid + .4), "rod", name="held", light=True, open=True, grow=None)
    pts = half.limb((-2.1, 10.4), segs, 1, make)
    slat(half, pts[2], ang[2] if not apart else ang[1], (-.35, .3), (-w[1] - .65, w[1] * .7 + .7), (mid - h[1] - .2, mid + h[1] + .2), "gold", name="ring", band=True)
    if stage >= 3:
        # a gilded fin on either side of the barrel, as on the armour's shoulders
        half.spike((-3.3, 9.9, 7.0), [(1.9, 1.7, 1.2), (1.2, 1.0, .9), (.9, .45, .6)], -22.5, "z", (-1, 0, 0), mat="plate", lit=False, name="fin",
                   sink=.2, rim=pick(1, 0), inlay=False)
    e = pts[3] + K.turn("z", ang[2]) @ np.array([0, 1.0, 0])
    r = (1.5, 1.75, 2.0, 2.1, 2.1)[stage - 1] * pick(1, 1.15)
    if stage == 1:
        for q in range(2):
            slat(half, e, q * 45, (-r * .8 + q * .06, r * .8 - q * .06), (-r * .8 + q * .06, r * .8 - q * .06),
                 (mid - .6 + q * .04, mid + .65 - q * .04), "gold", name=f"pulley{q}", grow=None)
    else:
        wheel(half, e, r, 22.5 * n, (mid - .6, mid + .65), "pulley", face="purpur")
    half.mid((e[0], e[1], mid + .05), (1.1, 1.1, 1.9), "gold", ang=45, name="axle")
    # ---- the gear at the latch, one tooth a light
    G, turn = (7.5, 8), TURN[held]
    g = (2.5, 2.75, 3.0, 3.0, 3.0)[stage - 1]
    wheel(P, G, g * pick(1, 1.3), turn, (8.1, 8.6), "gear")
    slat(P, G, turn, (g * .67, (g + .25) * pick(1, 1.3)), (-.3, .3), (8.3, 8.85), "rod", name="lit tooth", light=True)
    P.mid((*G, 8.7), (2.3, 2.3, .5), "purpur", ang=45, name="hub")
    if stage >= 2:
        P.mid((*G, 8.93), (1.75, 1.75, .5), "eye", light=True, name="eye", slit=0, drop=("north",))
    else:
        P.mid((*G, 8.9), (1.2, 1.2, .5), "gold", ang=45, name="stud", drop=("north",))
    half.box((5.1, 8.55, 8.35), (5.9, 9.35, 9.35), "gold", name="claw")
    if stage >= 4:
        # a gear on either side, turning against the great one, on an arm of the stock; lights along the arms, along the rails
        half.box((6.9, 9.3, 7.1), (8.1, 12.3, 7.85), "core", name="gear arm")
        wheel(half, (7.5, 12.0), 1.6, 22.5 - TURN[held], (7.9, 8.35), "pinion", face="purpur")
        half.mid((7.5, 12.0, 8.4), (.9, .9, .8), "gold", ang=45, name="pinion axle")
        for q, i in enumerate((1, 2)):
            o = pts[i] + K.turn("z", ang[i - 1]) @ np.array([-w[i - 1] - .3, -.9, 0])
            lamp(half, (o[0], o[1], mid), ang[i - 1] + 90, (2.0, 1.4)[q], .6, f"arm light{q}")
        half.box((-6.6, 8.75, 8.3), (5.2, 8.9, 8.5), "seam", name="lit rail", light=True, drop=("north", "east", "west"))
    if stage >= 5:
        crystal(P, (-9.6, 8, 7.75), 90, pick(1.8, 2.4), "crystal", wide=pick(.34, .6))
        half.mid((e[0], e[1], mid + .86), (1.6, 1.6, .16), "seam", ang=45, name="lit axle", light=True, drop=("north",))
        for x in (-3.65, -.8):
            P.box((x + .22, 5.27, 5.8), (x + .38, 10.73, 7.75), "seam", name="lit frame", share="lit frame", light=True, drop=("east", "west"))
    # ---- trigger, grip, an open butt
    P.box((6.6, 7.75, 3.7), (7.1, 8.25, 5.7), "gold", ang=-22.5, org=(6.9, 8, 5.6), axis="y", name="trigger")
    P.box((5.2, 7.5, 3.3), (9.3, 8.5, 3.75), "gold", name="guard")
    P.box((5.3, 7.6, 3.6), (5.8, 8.4, 5.6), "gold", name="guard front")
    P.box((8.7, 7.6, 3.6), (9.2, 8.4, 5.9), "gold", name="guard back")
    P.box((9.2, 6.95, 5.8), (11.6, 9.05, 7.8), "wrap", name="grip", along=0)
    P.box((9.0, 6.4, 5.5), (9.6, 9.6, 8.25), "gold", name="collar", band=True)
    P.box((11.3, 6.6, 5.5), (11.9, 9.4, 8.1), "gold", name="collar back", band=True)
    P.box((11.8, 7.0, 6.8), (15.6, 9.0, 8.0), "plate", name="comb", rim=pick(1, 0))
    if stage >= 2:
        P.box((11.8, 7.5, 5.3), (15.9, 8.5, 5.95), "core", ang=-22.5, org=(11.8, 8, 5.9), axis="y", name="strut")
    P.box((15.4, 6.6, 4.5), (16.0, 9.4, 8.35), "gold", name="butt plate", band=True)
    P.extend(half.named())
    P.mirror(half, 1, twin=lambda e: True)
    # ---- the string, and the bolt in the groove
    a = (e[0] + pick(1.15, 2.0) * r / 2 / pick(1, 1.15), e[1])
    for y in (a[1], 16 - a[1]):
        P.mid((a[0], y, 8.65), (.46, .46, 1.0), "gold", name="cleat", share="cleat")
    nock = a[0] if state == "idle" else a[0] + (SLACK[held] or (a[1] - 8) * np.tan(22.5 * K.RAD))
    strung(P, stage, (a, (a[0], 16 - a[1])), nock, TOP, icon)
    P.mid((nock, 8, TOP), (.62, 1.2, .62), "wrap", name="serving", open=True)
    if state == "arrow":
        arrow(P, nock - .2, 8, TOP + .06, 9.4, bolt=True)
    return P.named()


def crossbow_display(stage):
    return K.crossbow_display(K.middle(crossbow(stage, "idle")), first=(.68, .66, .63, .62, .58)[stage - 1], low=(0, .2, .45, .5, .6)[stage - 1])


# ============================================================================================ what build.py draws

STAGES = (1, 2, 3, 4, 5)
LINE = (20, 10, 32)                                               # round the icons, as on the set's other weapons
KINDS = {
    "bow": dict(states=BOW_STATES, make=bow, display=bow_display, up="y", icons={"": "idle"}, line=LINE, yaw=0, fill=(.82, .91, 1, 1, 1)),
    "crossbow": dict(states=CROSSBOW_STATES, make=crossbow, display=crossbow_display, up="z", icons={"": "idle", "_arrow": "arrow"}, line=LINE, yaw=0, fill=(.86, .93, 1, 1, 1)),
}
