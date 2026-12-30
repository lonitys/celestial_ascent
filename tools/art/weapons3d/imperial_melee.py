"""The Imperial sword, battleaxe and multitool: the bow's purpur plates in gold rims on obsidian, end rods for lights, the ender
eye. The sword is a court blade of three storeys with a light for its fuller, its guard set with end rods; the battleaxe is a crown,
two blades that widen storey by storey away from a narrow waist, their upper horns its points; on the multitool a sentinel's gear
carries pick, axe and spade. At stage V the eye is open and what was built on has come loose, rods of light in the gaps."""
import numpy as np

import elkit as K
from elkit import Parts, slat
import imperial as S
import mats as M
import titan as T
from imperial import crystal, lamp, wheel
from armorlib import hash3
from imperial_armor import EYE, GOLD
from titan_melee import blade, outward, way, whet

GILT = M.pal("#7c4a0c", "#aa6c14", "#d28a1c", "#eda628", "#fbb830", "#ffc440", "#ffd054", "#ffdf7a")          # polished gold, for what cuts

HONED = M.pal("#ffc132", "#ffd85c", "#6e3f09")                    # its ground edge: the line, the line's outermost texel, the step inside


def eye(c):
    """The bow's ender eye; ``open``: the slit wide, a bright ring about it."""
    rgb, a, g = S.eye(c)
    if c.params.get("open") and min(c.tw, c.th) >= 7:
        x, y = np.abs(c.i - (c.tw - 1) / 2), np.abs(c.j - (c.th - 1) / 2)
        r = np.maximum(x + y * .55, y * .9)
        rgb = np.array(np.broadcast_to(rgb, (c.N, 3)), float)
        inside = M.emin(c) > 0
        rgb[inside & (r < 2.9)] = EYE[7]
        rgb[inside & (r < 1.9)] = (8, 26, 22)
    return rgb, a, g


def honed(c):
    """Polished gold with a ground edge on its broad sides, which the game shades to less than half: a bright line, a dark step inside
    it, then strokes of the stone across the edge; elsewhere the polished gold with a rim. ``inlaid``: a part laid into its neighbours;
    a side of it that does not cut is as dark as their broad sides look, or the step down to them would shine as a thread."""
    raw = c.raw
    k, sign = raw.params["grow"]
    corner = np.broadcast_to(raw.params.get("corner", 0), 2) * 1                             # a point's square: two edges meet there
    if corner.any():
        d = np.floor(np.min([raw.hi[a] - raw.p[:, a] if s > 0 else raw.p[:, a] - raw.lo[a] for a, s in enumerate(corner)], 0) * K.DENSITY)
    else:
        d = outward(raw)[1]
    along = np.floor(raw.p[:, 1 - k] * K.DENSITY)
    v = .50 + (hash3(along, 0, 0, 23) - .5) * .42 + (hash3(along, np.floor(d / 2), raw.index, 29) - .5) * .20
    if abs(raw.n[2]) > .5:
        line = raw.params.get("line", 1)
        rgb = M.ramp(GILT, v + .09 - .05 * np.clip(d - line, 0, 5))
        if line:
            rgb[d < line], rgb[d < 1], rgb[d == line] = HONED
        return rgb, 255, T.none(raw)
    if raw.params.get("inlaid") and max(raw.n[k] * sign, raw.n[:2] @ corner) < .5:
        return M.ramp(GILT, .35 + .3 * v) * .42, 255, T.none(raw)
    rgb = M.ramp(GILT, v + .22)
    rgb[M.emin(raw) == 0] = HONED[0]
    return rgb, 255, T.none(raw)


SHADERS = dict(S.SHADERS, eye=eye, gilt=K.recoloured(whet, T.STEEL, GILT), honed=honed)
LINE = (20, 10, 32)
FLUSH = np.sin(22.5 * K.RAD)                                   # a point's square whose corners lie on the edges of its slats
LIT = dict(light=True)


# ============================================================================================ parts

def haft(P, bottom, grip, top, stage, w=.7):
    """A haft at x = z = 8: a rod of obsidian, wound where the hands are (up to ``grip``), gold rings, a purpur stone in gold at its
    foot, from stage IV an eye."""
    X = Z = 8.0
    P.box((X - w, grip - .3, Z - w), (X + w, top, Z + w), "core", name="haft", alike=True)
    P.box((X - w - .1, bottom + 1.8, Z - w - .1), (X + w + .1, grip, Z + w + .1), "wrap", name="grip", drop=("up", "down"), alike=True)
    for i, y in enumerate((bottom + 1.4, grip - .2)):
        P.box((X - w - .35, y, Z - w - .35), (X + w + .35, y + .6, Z + w + .35), "gold", name=f"haft ring{i}", share="haft ring", alike=True, band=True)
    foot(P, bottom + .75, stage, 1.75, w * 2 + .32)


def foot(P, y, stage, r, z):
    """The stone in its gold square on its corner, ``z`` thick; from stage IV an eye."""
    P.mid((8, y, 8), (r, r, z), "gold", ang=45, name="foot")
    if stage >= 4:
        P.mid((8, y, 8), (r * .66, r * .66, z + .3), "eye", name="foot eye", **LIT)
    else:
        P.mid((8, y, 8), (r * .6, r * .6, z + .3), "purpur", ang=45, name="foot stone")


def gem(P, y, z, stage, r=1.0):
    """The ender eye in a gold square on its corner, on both broad sides at ``z`` from the middle: a gold stud on purpur at stage I,
    open at V, a lit line round the square."""
    for s in (1, -1):
        away = ("north" if s > 0 else "south",)
        c = lambda d: (8, y, 8 + s * (z + d))
        P.mid(c(.05 if stage >= 5 else 0), (2.35 * r, 2.35 * r, .55 if stage >= 5 else .5), "gold", ang=45, name="setting")
        if stage >= 2:
            e = 1.75 if stage < 5 else 2.25
            P.mid(c(.2), (e * r, e * r, .6), "eye", light=True, name="eye", drop=away, open=stage >= 5)
        else:
            P.mid(c(.1), (1.75 * r, 1.75 * r, .5), "purpur", ang=45, name="hub", drop=away)
            P.mid(c(.2), (1.0 * r, 1.0 * r, .5), "gold", ang=45, name="stud", drop=away)
        if stage >= 5:
            P.mid(c(.12), (2.75 * r, 2.75 * r, .3), "seam", ang=45, light=True, name="lit setting", drop=away)


def horn(P, q, deg, L, w, z, name):
    """A point of gold from ``q`` toward ``deg``, ``L`` long, thinner in three steps."""
    for i, (a, b, f) in enumerate(((-.4, .45, 1), (.4, .78, .66), (.74, 1, .34))):
        slat(P, q, deg, (a * (L if i else 1), b * L), (-w * f / 2, w * f / 2), (8 - z * f, 8 + z * f), "gold", name=name, grow=None)


def arc(P, q, segs, w, z, stage, icon, name, gap, mat):
    """A cutting edge of polished gold from ``q`` upward, ``segs`` = [(length, deg)], ``w`` wide, its light line outward (-X). From
    stage IV a line of the rods' light runs along it. ``gap``: how far it stands off. Returns its upper end."""
    q = np.array([q[0] - gap, q[1], 8.0])
    for i, (L, a) in enumerate(segs):
        t = .03 * (i % 3)
        slat(P, q, a, (0, L), (0, w), (8 - z + t, 8 + z - t), mat, name=f"{name}{i}", grow=(0, -1), rise=(.15, 1), line=3 if icon else 2)
        if stage >= 4:
            at, wide = (1.05, .36) if not icon else (.95, .8)
            slat(P, q, a, (.04 if i else at * .6, L - .04 * (1 + i % 3) if i < len(segs) - 1 else L - at * .6), (at, at + wide), (8 - z - .2 + t, 8 + z + .2 - t), "seam", name=f"{name} light{i}", grow=None, tone=.5, **LIT)
        q = q + way(a) * L
    return q


def barb(P, tip, deg, length, w, z, mat, name, square, **kw):
    """``K.point`` for any multiple of 45 degrees: two slats that run back 22.5 degrees to either side of ``deg`` and a square before
    them whose foremost corner is the ``tip``, half its diagonal ``square`` widths; each part has texels of its own."""
    c, s = np.cos(22.5 * K.RAD), np.sin(22.5 * K.RAD)
    tip = np.array([tip[0], tip[1], 8.0])
    root = tip + way(deg) * w * (c - s)
    for t, side in ((0, 1), (.04, -1)):
        g = deg + 180 + 22.5 * side
        along, _ = K.toward(g)
        a = 0 if along[0] else 1
        out = 1 if (along[a] > 0) == (side < 0) else -1
        slat(P, root, g, (w, length), (0, w) if side > 0 else (-w, 0), (z[0] + t, z[1] - t), mat, grow=(1 - a, out if a else -out),
             name=name + " b" * (side < 0), inlaid=True, **kw)
    r, ang = square * w, 0 if deg % 90 else 45                         # the square lies straight for a slanting point
    at = way(deg - ang)
    P.mid(tip - way(deg) * r, (r * 2 ** .5, r * 2 ** .5, z[1] - z[0] - .16), mat, ang=ang, name=name + " tip", grow=(1, 1 if at[1] > 0 else -1),
          corner=(1 if at[0] > 0 else -1, 1 if at[1] > 0 else -1), inlaid=True, **{**kw, "rise": (.5, 1)})


# ============================================================================================ the sword

def sword(stage, state, icon=False):
    """I: a blade of three storeys in gold rims, obsidian down its middle, a stud in the guard, one light at its root. II: the eye,
    the light runs up half the blade, an end rod on each end of the guard. III: the whole blade, a second pair of rods. IV: the
    edges are lit, a gold horn under each cornice's eaves, an eye in the pommel. V: the storeys have come apart, the light holds
    them; the point floats, an ender crystal over each end of the guard."""
    P, half = Parts(), Parts()
    X = Z = 8.0
    n = stage - 1
    pick = lambda model, flat: flat if icon else model
    gilt = pick("honed", "gilt")
    # ---- the pommel, the grip
    foot(P, -3.5, stage, 2.0, 1.6)
    P.box((X - 1.0, -2.7, Z - 1.0), (X + 1.0, -2.1, Z + 1.0), "gold", name="pommel band", band=True)
    P.box((X - .75, -2.3, Z - .7), (X + .75, 2.5, Z + .7), "wrap", name="grip", drop=("up", "down"))
    # ---- the guard: a housing with the eye, a beam to either side, its end a socket for the rods: a crown about the blade
    P.box((X - 1.6, 2.3, Z - 1.3), (X + 1.6, 5.2, Z + 1.3), "plate", name="housing", inlay=False, rim=pick(1, 0), bright=.6)
    P.box((X - 2.0, 4.95, Z - 1.5), (X + 2.0, 5.4, Z + 1.5), "gold", name="lintel", band=True)
    half.box((X + 1.5, 2.9, Z - .85), (X + 4.6, 4.3, Z + .85), "plate", name="beam", rim=pick(1, 0), bright=.6)
    half.box((X + 4.35, 2.55, Z - 1.1), (X + 5.6, 4.65, Z + 1.1), "gold", name="socket")
    if stage == 5:
        crystal(half, (X + 4.95, pick(7.0, 6.7), Z), 0, 1.3, "crystal", wide=pick(.3, .4))
        lamp(half, (X + 4.95, 4.6, Z), 0, .55, .7, "lamp0")
    elif stage >= 2:
        lamp(half, (X + 4.95, 4.6, Z), 0, (0, 1.6, 2.6, 3.0)[n], pick(.7, 1.1), "lamp0")
    else:
        half.box((X + 4.65, 4.6, Z - .5), (X + 5.25, 5.4, Z + .5), "gold", name="prong")
    if stage >= 3:
        lamp(half, (X + 3.3, 4.25, Z), 0, (0, 0, 1.5, 1.7, 1.7)[n], pick(.55, .9), "lamp1")
    # ---- the blade: three storeys of purpur, each narrower, gold along the edges, a cornice on each
    L, k, gap = (3.1, 3.5, 3.9, 4.0, 3.8)[n], (.9, .95, 1, 1, 1)[n], (0, 0, 0, 0, 1.0)[n]
    y0 = 5.4
    rows = [(y0 + gap * (i + 1) * (.6 if not i else .87) + i * L, w * k) for i, w in enumerate((1.5, 1.35, 1.2))]
    top = rows[2][0] + L
    for i, (y, w) in enumerate(rows):
        half.box((X + .3, y, Z - .6), (X + w, y + L, Z + .6), "plate", name=f"storey{i}", rim=pick(1, 0), bright=.62, inlay=False)
        half.box((X + w - .15, y + .05, Z - .24), (X + w + .5, y + L - .05, Z + .24), gilt, name=f"edge{i}", grow=(0, 1), rise=(.2, 1))
        if stage >= 4:
            half.box((X + w + .3, y + .3, Z - .34), (X + w + pick(.62, .8), y + L - .3, Z + .34), "seam", name=f"edge light{i}", tone=.5, open=True, **LIT)
        if i:
            half.box((X + .4, y - .25, Z - .85), (X + w + .8, y + .25, Z + .85), "gold", name=f"cornice{i}", band=True)
            if stage >= 4:                                                              # the eaves turn up
                horn(half, (X + w + .55, y, Z), -22.5, pick(2.5, 3.0), pick(.75, 1.0), .5, f"eaves{i}")
        if gap and i < 2:
            half.box((X + .4, y + L - .2, Z - .72), (X + w + .3, y + L + .15, Z + .72), "gold", name=f"broken{i}")
    P.extend(half.named())
    P.mirror(half, 0, twin=lambda e: True)
    # ---- the fuller: a light on a core of obsidian; at V the light alone goes through the gaps
    base = top + (.9 if gap else 0)
    if gap:
        for i, (y, w) in enumerate(rows):
            P.box((X - .5, y + .06, Z - .5), (X + .5, y + L - .06, Z + .5), "core", name=f"fuller{i}", panel=False)
        P.box((X - .3, y0 - .3, Z - .3), (X + .3, base, Z + .3), "rod", name="light within", grow=(1, -1), rise=(0, .8), drop=("up", "down"), **LIT)
    else:
        P.box((X - .5, 5.0, Z - .5), (X + .5, top, Z + .5), "core", name="fuller", panel=False)
    lit = (.9, 1.5 * L, 3 * L, 3 * L, 0)[n]
    for i, (y, long) in enumerate(((y0, lit),) if not gap else [(y, L) for y, w in rows]):
        for s in (1, -1):
            away = "north" if s > 0 else "south"
            z = sorted((Z + s * (.3 if gap else .45), Z + s * .68))      # as far as the light within
            P.box((X - pick(.26, .5), y, z[0]), (X + pick(.26, .5), y + long, z[1]), "rod", name=f"light{i}", grow=(1, -1), rise=(.8 * (1 - (i + 1) / 3), .8 * (1 - i / 3)) if gap else (0, .8),
                  drop=(away,), **LIT)
    # ---- the point: polished gold, a lozenge of purpur let into it
    tip = base + (3.6, 4.0, 4.4, 4.6, 4.6)[n]
    P.box((X - 1.2 * k - .72, base - .25, Z - .85), (X + 1.2 * k + .72, base + .25, Z + .85), "gold", name="crown", band=True)
    if gap:
        P.box((X - 1.45 * k, top - .2, Z - .72), (X + 1.45 * k, top + .12, Z + .72), "gold", name="broken top")
    K.point(P, (X, tip), 0, (3.9, 4.3, 4.7, 4.9, 4.9)[n], 1.3 * k, (Z - .34, Z + .34), gilt, "tip", fine=.6, square=pick(FLUSH, .6), rise=(0, 1),
            line=pick(2, 1), inlaid=True)
    P.box((X - .62, base, Z - .24), (X + .62, tip - 1.55, Z + .24), gilt, name="tip core", grow=(1, 1), rise=(0, .4), line=0, inlaid=True)
    P.mid((X, base + 1.55 * k, Z), (1.4 * k, 1.4 * k, .76), "purpur", ang=45, name="tip inlay")
    gem(P, 3.75, 1.3, stage)
    return P.named()


def sword_display(stage):
    return K.handheld_display(K.lying_middle(sword(stage, "idle")), .1, (.6, .59, .58, .56, .53)[stage - 1], lean=12,
                              move=((.5, .5, .5, .9, 1.5)[stage - 1], 0, 0))


# ============================================================================================ the battleaxe

# the storeys of one blade away from the housing: from, to, half as high; its edge from below
STOREYS = ((1.4, 3.0, 1.35), (3.0, 4.7, 2.35), (4.7, 6.3, 3.5))
FLARE = ((2.6, 45), (2.1, 22.5), (2.7, 0), (2.1, -22.5), (2.6, -45))


def battleaxe(stage, state, icon=False):
    """I: a double axe of purpur storeys that widen from a narrow waist to edges of polished gold, a stud, a short light on top. II: the
    eye, a gold horn on each blade's upper end. III: larger, horns below as well, two more rods. IV: a line of light along the edges, a
    second, slanting pair of horns below, a ring of gold points about the middle light: the crown; an eye in the foot. V: the edges have
    come off, rods of light hold them, the crown floats, the eye is open."""
    P, half = Parts(), Parts()
    X = Z = 8.0
    n = stage - 1
    pick = lambda model, flat: flat if icon else model
    gilt = pick("honed", "gilt")
    C, k = (12.6, 13.5, 14.4, 14.5, 14.3)[n], (.84, .92, 1, 1, 1)[n]
    haft(P, -5.4, 5.2, C + 1.2, stage)
    for i, y in enumerate((C - 6.4, C - 4.6)):
        P.box((X - 1.05, y, Z - 1.05), (X + 1.05, y + .5, Z + 1.05), "gold", name="haft band", share="haft band", band=True)
    # ---- one blade
    for i, (a, b, h) in enumerate(STOREYS):
        half.box((X - b * k, C - h * k, Z - .62 + .05 * i), (X - a * k + .1, C + h * k, Z + .62 - .05 * i), "plate", name=f"storey{i}", rim=pick(1, 0), bright=.62,
                 inlay=False)
        if i:
            half.box((X - a * k - .22, C - (h + .3) * k, Z - .86 + .04 * i), (X - a * k + .22, C + (h + .3) * k, Z + .86 - .04 * i), "gold", name=f"cornice{i}", band=True)
    rise, reach = sum(L * np.cos(a * K.RAD) for L, a in FLARE) / 2, sum(L * np.sin(a * K.RAD) for L, a in FLARE[:2])
    gap = pick(.8, .7) if stage >= 5 else 0
    start = np.array([X - (8.1 - reach) * k, C - rise * k])
    end = arc(half, start, [(L * k, a) for L, a in FLARE], 2.05 * k, .42, stage, icon, "edge", gap, gilt)
    if gap:
        for i, y in enumerate((2.3, 0, -2.3)):
            half.box((X - 7.4 * k, C + y - .22, Z - .22), (X - 6.2 * k, C + y + .22, Z + .22), "rod", name="bridge", share="bridge", drop=("east", "west"), grow=(0, -1), rise=(.2, .6), **LIT)
    # ---- the horns: the crown's outer points above, shorter ones below, of the edge's own gold
    def spike(q, deg, long, name):
        e = 1 if not deg else -1
        tip = np.array([q[0] + pick(.75, .5), q[1] + e * (long * .92 - 1.1)])
        barb(half, tip, deg, long, .95, (Z - .54, Z + .54), gilt, name, pick(FLUSH, .6), rise=(.1, 1), line=pick(2, 1))
        half.box((tip[0] - long * .2, min(tip[1] - e * long * .92, tip[1] - e * 1.45), Z - .46), (tip[0] + long * .2, max(tip[1] - e * long * .92, tip[1] - e * 1.45), Z + .46), gilt,
                 name=name + " core", grow=(1, e), rise=(0, .4), line=0, inlaid=True)

    if stage >= 2:
        spike(end, 0, (0, 2.6, 3.1, 3.6, 3.6)[n], "horn")
    if stage >= 3:
        spike(start - np.array([gap, 0]), 180, (0, 0, 2.3, 2.6, 2.6)[n], "spur")
    if stage >= 4:
        q = start + way(FLARE[0][1])[:2] * FLARE[0][0] * k * .8 - np.array([gap, 0])
        out = pick(2.7, 3.0)
        barb(half, q + way(135)[:2] * out, 135, 3.5, .95, (Z - .505, Z + .505), gilt, "outer spur", pick(FLUSH, .6), rise=(.1, 1), line=pick(2, 1))
        slat(half, tuple(q), 135, (-.9, out - .9), (-.6, .6), (Z - .325, Z + .325), gilt, name="outer spur core", rise=(0, .4), line=0, inlaid=True)
    if stage >= 3:
        lamp(half, (X - 3.85 * k, C + 2.3 * k, Z), 0, (0, 0, 1.0, 1.2, 1.2)[n], pick(.78, .95), "lamp0")
    P.extend(half.named())
    P.mirror(half, 0, twin=lambda e: True)
    # ---- the housing with the eye, a band above and below, the light on top
    P.box((X - 1.6, C - 2.0 * k, Z - 1.4), (X + 1.6, C + 2.0 * k, Z + 1.4), "plate", name="housing", rim=pick(1, 0), bright=.6, inlay=False)
    for i, y in enumerate((C - 2.25 * k, C + 1.8 * k)):
        P.box((X - 1.9, y, Z - 1.65), (X + 1.9, y + .5, Z + 1.65), "gold", name="housing band", share="housing band", band=True)
    lamp(P, (X, C + 2.2 * k, Z), 0, (.9, 1.3, 1.9, 2.2, .9)[n], pick(.9, 1.4), "spire")
    if stage >= 4:
        up = C + (2.9 if stage == 4 else 4.0)
        P.box((X - 1.6, up, Z - 1.6), (X + 1.6, up + .5, Z + 1.6), "gold", name="crown", band=True, alike=True)
        for i, x in enumerate((-1, 1)):
            for z in (-1, 1):
                P.box((X + x * 1.2 - .33, up + .4, Z + z * 1.2 - .33), (X + x * 1.2 + .33, up + 1.4, Z + z * 1.2 + .33), "gold", name="crown point", share="crown point", alike=True)
        if stage == 5:
            P.mid((X, up + 1.2, Z), (1.35, 1.35, 1.35), "pearl", ang=45, name="crown pearl", **LIT)
    gem(P, C, 1.45, stage, 1.1)
    return P.named()


def battleaxe_display(stage):
    return K.handheld_display(K.lying_middle(battleaxe(stage, "idle")), 0, (.52, .51, .5, .49, .47)[stage - 1], .8, turned=-5, lean=12,
                              move=((2.1, 2.1, 2.3, 2.8, 2.8)[stage - 1], 0, 0))


# ============================================================================================ the multitool

def multitool(stage, state, icon=False):
    """I: a gear with a stud, on it pick, axe and spade of purpur and gold, a light at the pick's point. II: the eye. III: larger, the pick's
    light longer. IV: a line of light along axe and spade, a second, smaller gear below, an eye in the foot. V: the axe's and the spade's edges
    and the gear's teeth have come loose, the eye is open."""
    P = Parts()
    X = Z = 8.0
    n = stage - 1
    pick = lambda model, flat: flat if icon else model
    gilt = pick("honed", "gilt")
    C, k = (12.2, 13.0, 13.8, 14.0, 14.0)[n], (.86, .93, 1, 1, 1)[n]
    haft(P, -4.6, 5.2, C, stage, .66)
    if stage < 4:
        P.box((X - 1.0, C - 5.2, Z - 1.0), (X + 1.0, C - 4.6, Z + 1.0), "gold", name="haft band", band=True)
    else:
        wheel(P, (X, C - 5.6), 1.9, 22.5, (Z - .95, Z + .95), "small gear", face="gold")
    # ---- the gear
    wheel(P, (X, C), 3.5 * k, 0, (Z - .85, Z + .85), "gear", face="purpur", disc=(.54, .49))
    if stage >= 5:
        for g in (45, 135, 225, 315):
            slat(P, (X, C, Z), g, (4.1, 5.0), (-.6, .6), (Z - .6, Z + .6), "gold", name="loose tooth", share="loose tooth", grow=None)
            slat(P, (X, C, Z), g, (3.4, 4.2), (-.2, .2), (Z - .2, Z + .2), "rod", name="tooth light", share="tooth light", grow=None, **LIT)
    gem(P, C, 1.05, stage, 1.0)
    # ---- the pick: three pieces that bend down, gold rings between, an end rod for its point
    q = np.array([X - 2.4 * k, C + .2, Z])
    for i, (L, g, w, d) in enumerate(((2.8, 90, 1.9, 1.5), (2.4, 112.5, 1.5, 1.2), (2.0, 135, 1.3 / k, .9))):
        L, w = L * k, w * k
        slat(P, q, g, (-.3, L), (-w / 2, w / 2), (Z - d / 2, Z + d / 2), "plate" if i < 2 else "gold", name=f"pick{i}", rim=pick(1, 0), bright=.62, inlay=False)
        q = q + way(g) * L
        if i < 2:
            slat(P, q, g, (-.45, .1), (-w / 2 - .25, w / 2 + .25), (Z - d / 2 - .22, Z + d / 2 + .22), "gold", name=f"pick ring{i}", band=True)
    lamp(P, tuple(q), 135, (.8, 1.2, 1.7, 2.2, 2.2)[n], pick(.55, .8), "pick light")
    # ---- the axe: an anchor of polished gold on a beam
    other, gap = Parts(), .9 if stage >= 5 else 0
    slat(other, (X, C, Z), 90, (1.8, pick(6.2, 6.9) * k), (-1.05 * k, 1.05 * k), (Z - .7, Z + .7), "plate", name="axe", rim=pick(1, 0), bright=.62, grow=None)
    arc(other, (X - pick(5.2, 5.9) * k, C - 4.1 * k), [(L * k, a) for L, a in ((2.4, 45), (1.1, 22.5), (2.7, 0), (1.1, -22.5), (2.4, -45))], pick(1.5, 1.7) * k, .4,
        stage, icon, "axe edge", gap, gilt)
    if gap:
        for y in (-.6, .6):
            other.box((X - 7.2, C + y - .2, Z - .2), (X - 6.0, C + y + .2, Z + .2), "rod", name="axe bridge", share="axe bridge", drop=("east", "west"), grow=(0, -1), rise=(.2, .6), **LIT)
    P.extend(e.mirrored(0, False) for e in other)
    # ---- the spade
    w, y = 5.0 * k, C + 4.3 * k
    top = y + 3.8 * k
    P.box((X - .7, C + 1.7, Z - .7), (X + .7, y + .3, Z + .7), "core", name="neck")
    P.box((X - w / 2 - .25, y, Z - .8), (X + w / 2 + .25, y + .6, Z + .8), "gold", name="shoulder", band=True)
    P.box((X - w / 2, y + .5, Z - .3), (X + w / 2, top, Z + .3), "plate", name="spade", rim=pick(1, 0), bright=.62, drop=() if gap else ("up",))
    if gap:
        for x in (-1.3, 1.3):
            P.box((X + x - .2, top - .1, Z - .16), (X + x + .2, top + gap + .2, Z + .16), "rod", name="spade bridge", share="spade bridge", drop=("up", "down"), rise=(.2, .6), **LIT)
    blade(P, X, top - pick(0, .1) + gap, w, 1.3 * k, (1.2 if gap or icon else 1.69) * k, (Z - .27, Z + .27), gilt, "spade edge", rise=(.3, 1), line=2)
    P[-3].drop |= {"west", "east"}                                # the straight piece's ends lie in the cut corners
    if stage >= 4:
        P.box((X - w / 2 + .1, top - .35 + gap * 1.2, Z - .4), (X + w / 2 - .1, top + .05 + gap * 1.2 + pick(0, .3), Z + .4), "seam", name="spade light", tone=.5, **LIT)
    return P.named()


def multitool_display(stage):
    return K.handheld_display(K.lying_middle(multitool(stage, "idle")), 0, (.52, .51, .5, .5, .49)[stage - 1], .8, turned=-6, lean=12,
                              move=((1.8, 1.8, 1.8, 2.0, 2.3)[stage - 1], 0, 0))


# ============================================================================================ what build.py draws

STAGES = (1, 2, 3, 4, 5)
IDLE = ("idle",)
KINDS = {
    "sword": dict(states=IDLE, make=sword, display=sword_display, up="y", icons={"": "idle"}, yaw=0, fill=(1, 1, 1, 1, 1), line=LINE, flush=True),
    "battleaxe": dict(states=IDLE, make=battleaxe, display=battleaxe_display, up="y", icons={"": "idle"}, yaw=0, fill=(1, 1, 1, 1, 1), line=LINE, flush=True),
    "multitool": dict(states=IDLE, make=multitool, display=multitool_display, up="y", icons={"": "idle"}, yaw=0, fill=(1, 1, 1, 1, 1), line=LINE, flush=True),
}
