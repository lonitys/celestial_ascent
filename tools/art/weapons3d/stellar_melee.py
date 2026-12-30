"""The Stellar sword, battleaxe and multitool: the bow's midnight metal strewn with stars, white gold, moonlight along the edges.
The sword is a slim blade that bends forward as the moon's inner edge does, its guard a crescent; the battleaxe is the crescent
itself, a star at its back; the multitool is a comet, its star in the bend of a small moon, the axe, the tail its pick, a half moon
the spade."""
import numpy as np

import elkit as K
from elkit import Parts, slat
import mats as M
import stellar as S
import titan as T
from armorlib import fbm, hash3
from stellar import NAVY
from titan_melee import way


def night(c):
    """The disc of the moon, night sky in its light: blue where the lit edge is near, dark within; no rim, so that its pieces are
    one; their narrow sides are as dark as the broad ones look, or the steps between them would shine as threads. ``deep``: how far from
    the edge the element begins and ends, in units."""
    a, b = c.params["deep"]
    d = a + (b - a) * T.rise(c, *c.params["grow"])
    broad = abs(c.n[2]) > .5
    v = .30 + .42 * np.exp(-np.maximum(d, 0) / 1.1) + (fbm(c.p, 1.0, 2, 31) - .5) * .10 + (hash3(c.i, c.j, c.index, 7) - .5) * .07
    rgb = M.ramp(NAVY, np.clip(v, .05, .95)) * (1 if broad else .42)
    if broad and min(c.tw, c.th) >= 2:
        u = hash3(c.i, c.j, c.index, 23)
        rgb[u > .965] = (126, 146, 214)
        rgb[u > .992] = (255, 250, 232)
    if broad and min(c.tw, c.th) >= 7:
        x, y = (2 + int(hash3(np.array([3]), np.array([k]), c.index, 5)[0] * (size - 4)) for k, size in enumerate((c.tw, c.th)))
        far = np.abs(c.i - x) + np.abs(c.j - y)
        rgb[far == 1] = (176, 194, 240)
        rgb[far == 0] = (255, 250, 232)
    return rgb, 255, S.none(c)


# the gem a shade bluer than the bow's, white in its corner only: a broad lit face burns out under a shader pack by day
HEART = M.pal("#3f55ab", "#6680d4", "#93abee", "#bccefb", "#e6edff", "#ffffff")
SHADERS = dict(S.SHADERS, night=night, gem=K.recoloured(S.gem, S.GEM, HEART))
LINE = (7, 12, 36)
LIT = dict(light=True)


# ============================================================================================ parts

def sparkle(P, *args, **kw):
    """The set's star, golden down to its heart (see ``HEART``)."""
    S.sparkle(P, *args, pale=-.16, **kw)


def turned(P, c, r, deg, name, w=1.0):
    """Four shorter rays between those of the star at ``c``."""
    for i, (a, long, wide, h) in enumerate(((deg, 1, .42, .305), (deg, .66, .72, .235), (deg + 90, 1, .42, .2), (deg + 90, .66, .72, .17))):
        slat(P, c, a, (-r * long, r * long), (-w * wide / 2, w * wide / 2), (c[2] - w * h, c[2] + w * h), "star", name=f"{name}{i}", light=True, grow=None, middle=tuple(c), reach=r, pale=-.16)


def glow(stage, a, b):
    """The moonlight of a cutting edge that fades from ``a`` to ``b``: dim at stage I, whole from III."""
    f = (.5, .78, 1, 1, 1)[stage - 1]
    return dict(mat="moon", light=True, fade=(a * f, b * f), open=True)


def ridge(P, p, deg, run, side, z, stage, icon, name, thin=.36):
    """White gold along a back, ``side`` = (inside, outside) with the outside toward +X at 0 degrees, ``z`` half as thick; from stage IV a
    line of starlight, ``thin`` as thick, runs along its middle (the icon, which sees it from the broad side, shows it all alight)."""
    lit = stage >= 4
    slat(P, p, deg, run, side, (8 - z, 8 + z), "halo" if lit and icon else "wgold", name=name, light=lit and icon)
    if lit and not icon:
        a, b = side if abs(side[1]) > abs(side[0]) else side[::-1]
        slat(P, p, deg, (run[0] + .12, run[1] - .12), sorted(((a + b) / 2, b + np.sign(b) * .07)), (8 - z * thin, 8 + z * thin), "halo", name=name + " light", grow=None, **LIT)


def foot(P, y, r, z, stage, lit):
    """The square of white gold at the end of a grip, in it a stone of star metal, the gem from the stage ``lit``."""
    P.mid((8, y, 8), (r, r, z), "wgold", ang=45, name="foot")
    P.mid((8, y, 8), (r * .62, r * .62, z + .35), "gem" if stage >= lit else "navy", ang=45, name="foot stone", light=stage >= lit)


def haft(P, bottom, grip, top, stage, w=.65):
    """A haft at x = z = 8: star metal, wound where the hands are (up to ``grip``), rings of white gold, from stage IV a gem at its foot."""
    X = Z = 8.0
    P.box((X - w, grip - .3, Z - w), (X + w, top, Z + w), "navy", name="haft", alike=True)
    P.box((X - w - .1, bottom + 1.8, Z - w - .1), (X + w + .1, grip, Z + w + .1), "wrap", name="grip", drop=("up", "down"), alike=True)
    for i, y in enumerate((bottom + 1.4, grip - .2)):
        P.box((X - w - .3, y, Z - w - .3), (X + w + .3, y + .55, Z + w + .3), "wgold", name=f"haft ring{i}", share="haft ring", alike=True)
    foot(P, bottom + .7, 1.6, 1.4, stage, 4)


def gem(P, y, z, stage, r=1.0, great=0):
    """The gem in its octagram on both broad sides at ``z`` from the middle, plain white gold at stage I; from IV the great star behind it."""
    for s in (1, -1):
        away = ("north" if s > 0 else "south",)
        x, c = 8.0, lambda d: (8, y, 8 + s * (z + d))
        if stage >= 4 and great:
            for n, (L, wide) in enumerate(((great, .75), (great * .72, .65))):
                for g in (0, 90):
                    slat(P, (x, y, 8), g + n * 45, (-L, L), (-wide / 2, wide / 2), sorted(8 + s * (z + d) for d in (-.2, .16 - n * .06 - g / 90 * .03)), "wgold", name=f"great star{n}", grow=None, drop=away)
        P.mid(c(0), (2.0 * r, 2.0 * r, .5), "wgold", name="octagram")
        P.mid(c(.05), (2.0 * r, 2.0 * r, .5), "wgold", ang=45, name="octagram turned")
        if stage >= 2:
            P.mid(c(.22), (1.4 * r, 1.4 * r, .6), "gem", ang=45, light=True, name="heart", drop=away)
        else:
            P.mid(c(.15), (1.1 * r, 1.1 * r, .5), "navy", ang=45, name="hub", drop=away)


def inlay(P, c, z, r, name):
    """A star let into both broad sides at (x, y): four rays of white gold and a spark in the middle."""
    for s in (1, -1):
        away = ("north" if s > 0 else "south",)
        for n, (up, wide) in enumerate(((r, .22), (.22, r * .75))):
            a, b = sorted((8 + s * (z - .1), 8 + s * (z + .1 - .03 * n)))
            P.box((c[0] - wide, c[1] - up, a), (c[0] + wide, c[1] + up, b), "wgold", name=f"{name} ray{n}", share="inlay ray" + str(n), drop=away)
        P.mid((*c, 8 + s * (z + .04)), (.7, .7, .3), "gem", ang=45, name=name + " spark", share="inlay spark", drop=away, **LIT)


def across(deg, side=1):
    """The way across a slat that runs toward ``deg``, to its +X side (1) or its -X side (-1), as its box counts it (``grow``)."""
    t = K.toward(deg)[0]
    return (1, -t[0] * side) if t[0] else (0, t[1] * side)


def crescent(P, o, R, s, d, stage, icon, lit=.45, rim=.3, name="moon"):
    """A crescent moon about ``o`` whose back, the lit edge, looks toward -X (``s`` = -1) or +X (1): seven pieces along the outer
    circle of the radius ``R``, three along the flatter inner one, each as wide as the two circles let it be; a rim of white gold
    along the inner side (``ridge``). ``d``: half its thickness, ``lit``: how far the light stands out. Returns the two horns' points."""
    o = np.array([o[0], o[1], 8.0])
    out = lambda a: np.array([s * np.cos(a * K.RAD), np.sin(a * K.RAD), 0])
    along = lambda a: np.array([-s * np.sin(a * K.RAD), np.cos(a * K.RAD), 0])
    outer, inside = (-67.5, -45, -22.5, 0, 22.5, 45, 67.5), (-22.5, 0, 22.5)
    end, r = 78.75 * K.RAD, R * 1.76
    c = o + np.array([s * (R * np.cos(end) - r * np.cos(33.75 * K.RAD)), 0, 0])
    hole = lambda p: all((p - c) @ out(b) < r - 1e-6 for b in inside)
    round_ = lambda p: all((p - o) @ out(b) < R + 1e-6 for b in outer)
    side = lambda lo, hi: (lo, hi) if s < 0 else (-hi, -lo)                  # from the outer side inward
    for i, a in enumerate(outer):
        m, h = o + out(a) * R, R * np.tan(11.25 * K.RAD)
        t = .03 * (i % 2)
        cuts = (-1, 1) if abs(a) < 45 else tuple(np.sign(a) * v for v in ((-1, 0, .5, 1) if abs(a) == 45 else (-1, -.5, 0, .4, .8)))   # shorter toward the horns, to fill the corners
        for n, (lo, hi) in enumerate(zip(cuts, cuts[1:])):
            lo, hi = min(lo, hi), max(lo, hi)
            w = max([w for w in np.arange(.2, 6, .05) if not any(hole(m - out(a) * w + along(a) * h * e) for e in (lo, hi))] or [.2])
            slat(P, tuple(m), s * a, (h * lo, h * hi), side(-.02, w - .05), (8 - d + t, 8 + d - t), "night", name=f"{name}{i}" + " b" * n, grow=across(s * a, -s), deep=(0, w))
        e = d * (.55 if abs(a) < 60 else .38)
        slat(P, tuple(m), s * a, (-h - lit * .2, h + lit * .2), side(-lit, .12), (8 - e + t, 8 + e - t), name=f"{name} edge{i}", **glow(stage, .40, .40))
    for i, a in enumerate(inside):
        m, h = c + out(a) * r, r * np.tan(11.25 * K.RAD)
        t = .06 + .03 * (i % 2)
        cuts = (-1, 1) if a == 0 else tuple(np.sign(a) * v for v in (-1, 0, .4, .7, .95))
        for n, (lo, hi) in enumerate(zip(cuts, cuts[1:])):
            lo, hi = min(lo, hi), max(lo, hi)
            w = max([w for w in np.arange(.2, 6, .05) if all(round_(m + out(a) * w + along(a) * h * e * .98) for e in (lo, hi))] or [.2])
            slat(P, tuple(m), s * a, (h * lo, h * hi), side(-w, .02), (8 - d + t, 8 + d - t), "night", name=f"{name} inside{i}" + " b" * n, grow=across(s * a, -s), deep=(0, w))
        ridge(P, tuple(m), s * a, (-h - rim * .15, h + rim * .15), side(-.12, rim), d * .8 - t, stage, icon, f"{name} rim{i}", (.36, .52)[i % 2])
    return [tuple(o + np.array([s * R * np.cos(end), e * R * np.sin(end), 0])) for e in (1, -1)]


def sabre(P, corner, deg, W, z, stage, icon, name, edge=.5):
    """The point of the blade, ``W`` wide: its inner edge, alight, runs on toward ``deg``, its back turns 22.5 degrees toward it from
    ``corner`` (the back's end); the light alone runs out into the tip."""
    corner = np.array([corner[0], corner[1], 8.0])
    sin, tan = np.sin(22.5 * K.RAD), np.tan(22.5 * K.RAD)
    leg, back = W / sin, deg + 22.5
    for n, b in enumerate((W * .52, W * .26, W * .13)):                      # narrower toward the tip
        a = (-.15, leg * .5, leg * .72)[n]
        slat(P, tuple(corner), back, (a, leg - b / tan), (-b, -.03 * n), (z[0] + .12 + .03 * n, z[1] - .12 - .03 * n), "night", name=f"{name} back{n}", grow=across(back), deep=(.7, .7 + b))
    ridge(P, tuple(corner), back, (-.1, leg - .7), (-.12, .28), (z[1] - 8) * .42, stage, icon, f"{name} rim")
    root = corner + way(deg + 90) * W                                       # where the inner edge goes on
    for n, (to, w) in enumerate(((.46, .5), (.73, .24), (.88, .1))):        # over the backs' corners, so that the line along the edge is straight
        slat(P, tuple(root), deg, (-.2 - .03 * n, W / tan * to), (-.03 - .03 * n, W * w), (z[0] + .03 + .03 * n, z[1] - .03 - .03 * n), "night", name=f"{name} fill{n}", grow=across(deg), deep=(0, W * w))
    e = edge - .03
    end = (W + e) / tan                                                     # where the edge's outer line and the back's meet
    slat(P, tuple(root), deg, (-.05, end - (e + .14) / tan), (-e, .14), (8 - .17, 8 + .17), name=f"{name} edge", **glow(stage, .36, .48))
    last = end - (e + .14) / tan
    for n, w in enumerate((.30, .15, .075)):                                # pairs, one along the edge and one along the back, each half as wide: a wedge
        t = .144 - .052 * n
        slat(P, tuple(root), deg, (last, end - w / tan), (-e, w - e), (8 - t, 8 + t), name=f"{name} tip{n}", **glow(stage, .50, .54))
        t -= .026
        slat(P, tuple(corner), back, ((W + e) / sin - (4.9 if n else 5.6) * w - .1, (W + e) / sin - w / tan), (-w, -.027 * (n % 2)), (8 - t, 8 + t), name=f"{name} tip back{n}", **glow(stage, .50, .54))
        last = end - w / tan


# ============================================================================================ the sword

def sword(stage, state, icon=False):
    """I: a slim blade that bends as the moon does, its inner edge faintly alight, a star let in at its root; its guard a crescent with points
    of white gold. II: the gem, a second star, a star on each horn. III: the edge bright, the guard's too, a third star. IV: the great star
    behind the gem, feathers of blue light at the blade's root, its back alight. V: the stars have left the blade and the horns
    and stand about it."""
    P, half = Parts(), Parts()
    X = Z = 8.0
    n = stage - 1
    pick = lambda model, flat: flat if icon else model
    # ---- the pommel, the grip
    foot(P, -3.4, 1.7, 1.5, stage, 2)
    P.box((X - .95, -2.65, Z - .95), (X + .95, -2.1, Z + .95), "wgold", name="pommel band")
    P.box((X - .7, -2.3, Z - .65), (X + .7, 2.4, Z + .65), "wrap", name="grip", drop=("up", "down"))
    # ---- the guard: a crescent with its horns up, its inner edge alight, a star on each horn
    p = np.array([X, 3.3, Z])
    for i, (L, a, w, d) in enumerate(((2.2, -90, .95, 1.0), (1.5, -67.5, .8, .9), (1.4, -45, .62, .75), (1.1, -22.5, .42, .6))):
        slat(half, p, a, (0 if not i else -.25, L + .1), (-w, w * .9), (Z - d, Z + d), "navy", name=f"horn{i}")
        if stage >= 3:
            slat(half, p, a, (1.2 if not i else -.1, L + .05), (-w - .3, -w + .1), (Z - d * .5, Z + d * .5), "moon", name=f"horn edge{i}", fade=(.55 - .1 * i, .45 - .1 * i), **LIT)
        slat(half, p, a, (0 if not i else -.3, L + .15), (w * .9 - .15, w * .9 + .25), (Z - d * .42, Z + d * .42), "wgold", name=f"horn ridge{i}")
        p = p + way(a) * L
    if stage in (1, 5):
        slat(half, p, -22.5, (-.1, .9), (-.3, .25), (Z - .35, Z + .35), "wgold", name="horn point")
    if stage >= 2:
        sparkle(half, tuple(p + way(-22.5) * (.5 if stage < 5 else 2.6)), (0, 1.2, 1.6, 1.8, 1.6)[n] + pick(0, .4), 0, "horn star", w=pick(.55, .95), short=.75)
    P.extend(half.named())
    P.mirror(half, 0, twin=lambda e: True)
    # ---- the blade: three pieces, the first a little back, the last forward; white gold on its back, moonlight along its inner edge
    k = (.84, .92, 1, 1, 1)[n]
    q = np.array([X - .25, 4.4, Z])
    pts = [q]
    for i, (L, a, w, d) in enumerate(((4.4, -22.5, 1.05, .62), (8.0, 0, 1.0, .56), (3.0, 22.5, .92, .5))):
        L = L * k
        slat(P, q, a, (-.2, L + (.2 if i < 2 else .02)), (-w, w), (Z - d, Z + d), "night", name=f"blade{i}", grow=across(a), deep=(0, 2 * w))
        ridge(P, q, a, (-.1, L + .15), (w - .15, w + .3), d * .55, stage, icon, f"back{i}")
        slat(P, q, a, (.3 if not i else -.05 - .03 * i, L + .08), (-w - pick(.5, .75), -w + .1), (Z - .26 + .03 * i, Z + .26 - .03 * i), name=f"edge{i}",
             **glow(stage, .46 - .04 * i, .42 - .04 * i))
        q = q + way(a) * L
        pts.append(q)
    sabre(P, q + way(22.5 - 90) * .92, 22.5, 1.84, (Z - .46, Z + .46), stage, icon, "point", pick(.5, .75))
    # ---- stars let into it, the largest at its root; at V they stand beside it
    if stage < 5:
        for i, (c, r) in enumerate(((pts[1] + way(0) * .5, 1.5), (pts[1] + way(0) * 4.3, 1.1), (pts[2] - way(0) * .4, .9))[:min(stage, 3)]):
            inlay(P, (c[0], c[1]), .58, r, f"star{i}")
    else:
        for i, (x, y, r) in enumerate(((3.6, 4.4, 1.5), (3.2, 8.3, 1.2), (1.9, 11.6, .9), (-3.2, 3.6, 1.1))[:3 if icon else 4]):
            sparkle(P, (pts[1][0] + x + pick(0, .4), pts[1][1] + y, Z), r, pick(0, 45), f"free star{i}", w=pick(.55, .8), short=pick(.8, 1))
    if stage >= 4:                                                          # feathers of light at its root, longer on the back
        for i, (x, y, g, L) in enumerate(((1.0, 5.2, -45, 4.0), (1.2, 4.6, -67.5, 2.8), (-1.3, 5.2, 22.5, 3.4), (-1.3, 4.7, 45, 2.4))):
            S.blade(P, (X + x, y, Z), g, L * pick(1, .75), pick(.8, 1.0), f"feather{i}", z=.44 - .09 * (i % 2), fade=(.55, .1))
    P.box((X - 1.4, 2.3, Z - 1.15), (X + 1.4, 4.6, Z + 1.15), "navy", name="housing", trim=True)
    gem(P, 3.45, 1.15, stage, .95, great=2.7)
    return P.named()


def sword_display(stage):
    return K.handheld_display(K.lying_middle(sword(stage, "idle")), .1, (.6, .59, .58, .56, .54)[stage - 1], lean=12,
                              move=((.8, .8, .8, 1.2, 1.5)[stage - 1], 0, 0))


# ============================================================================================ the battleaxe

def battleaxe(stage, state, icon=False):
    """I: the crescent moon for its blade, its edge faintly alight, a small star of gold at its back. II: the gem, the star larger. III: the
    edge bright, a star on each horn. IV: a star of eight points at its back, the crescent's inner rim alight, a gem in the foot. V: the
    stars have left horns and haft, arcs of light run before the edge and round the great star."""
    P = Parts()
    X = Z = 8.0
    n = stage - 1
    pick = lambda model, flat: flat if icon else model
    C, k = (13.0, 13.8, 14.6, 14.6, 14.4)[n], (.84, .92, 1, 1, 1)[n]
    haft(P, -5.4, 5.2, C + 3.4, stage)
    for i, y in enumerate((C - 6.4, C - 4.6)):
        P.box((X - .95, y, Z - .95), (X + .95, y + .45, Z + .95), "wgold", name="haft band", share="haft band")
    # ---- the crescent; a star on each of its horns, at V before them
    o = (X - 1.2, C)
    horns = crescent(P, o, 6.6 * k, -1, .5, stage, icon, lit=pick(.55, .75), rim=pick(.3, .5))
    if stage >= 3:
        for i, h in enumerate(horns):
            x, y = (.3, 0) if stage < 5 else ((1.4, 1.1), (-.1, -2.0))[i]
            sparkle(P, (h[0] + x, h[1] + y, Z), (0, 0, 1.5, 1.8, 1.5)[n], 0, f"horn star{i}", w=pick(.64, .95), short=.8)
    if stage >= 5:
        for i, g in enumerate((45, 67.5, 90, 112.5, 135)):
            S.dash(P, (*o, Z), 8.1, g, (1.6, 2.4, 2.6, 2.4, 1.6)[i], pick(.36, .7), Z, f"arc{i}", mat="moon", light=True, fade=(.5, .5))
    # ---- the arm that holds it, the housing with the gem
    P.box((X - 4.9 * k, C - .95, Z - .7), (X - 1.0, C + .95, Z + .7), "navy", name="arm", trim=True)
    P.box((X - 1.5, C - 2.1 * k, Z - 1.35), (X + 1.5, C + 2.1 * k, Z + 1.35), "navy", name="housing", trim=True)
    for y in (C - 2.35 * k, C + 1.95 * k):
        P.box((X - 1.75, y, Z - 1.55), (X + 1.75, y + .45, Z + 1.55), "wgold", name="housing band", share="housing band")
    gem(P, C, 1.35, stage, 1.1)
    # ---- the star at its back, of eight points from IV, at V free in a broken ring
    c = (X + (4.3 if stage < 5 else 5.0), C, Z)
    P.box((X + 1.4, C - .55, Z - .55), (X + (3.2 if stage < 5 else 2.1), C + .55, Z + .55), "wgold", name="stem")
    fine = icon and stage == 4                                     # longer and thinner there, or its eight points melt into a square
    sparkle(P, c, 4.4 if fine else (2.0, 2.6, 3.2, 3.5, 3.1)[n], pick(0, 45), "back star", w=1.0 if fine else pick(1.0, 1.4), short=1, core=.3 if fine else .36)
    if stage >= 4:
        turned(P, c, 3.4 if fine else (2.6, 2.3)[n - 3], 0 if icon else 45, "back star turned", pick(1, 1.0 if fine else 1.4))
    if stage >= 5:
        for i, g in enumerate((-22.5, -67.5, -112.5, -157.5)):
            S.dash(P, c, 3.5, g, pick(1.5, 1.8), pick(.4, .7), Z, f"ring{i}", light=True)
    P.mid((X, C + 3.5, Z), (1.3, 1.3, 1.5), "wgold", ang=45, name="top")
    return P.named()


def battleaxe_display(stage):
    return K.handheld_display(K.lying_middle(battleaxe(stage, "idle")), 0, (.52, .51, .5, .5, .5)[stage - 1], .8, turned=-5, lean=12,
                              move=((2.4, 2.4, 2.4, 2.8, 3.0)[stage - 1], 0, 0))


# ============================================================================================ the multitool

def multitool(stage, state, icon=False):
    """I: a comet: a star of gold in the bend of a small moon, the axe; the tail, bent down, the pick, faintly alight; a half moon on top, the spade.
    II: the gem. III: the light whole, a star in the spade. IV: a star of eight points, two more streaks in the tail, the spade's rim alight,
    a gem in the foot. V: star and moon float before the block, the tail's end breaks into pieces, two stars beside the spade."""
    P = Parts()
    X = Z = 8.0
    n = stage - 1
    pick = lambda model, flat: flat if icon else model
    C, k = (12.2, 13.0, 13.8, 14.0, 14.0)[n], (.86, .93, 1, 1, 1)[n]
    haft(P, -4.6, 5.2, C, stage, .6)
    P.box((X - .95, C - 5.2, Z - .95), (X + .95, C - 4.7, Z + .95), "wgold", name="haft band")
    P.box((X - 1.5, C - 1.6, Z - 1.4), (X + 1.5, C + 1.6, Z + 1.4), "navy", name="block", trim=True)
    gem(P, C, 1.4, stage, 1.0)
    # ---- the comet's head, a star, in the bend of a small moon, the axe
    gap = 1.0 if stage >= 5 else 0
    if gap:
        P.box((X + 1.3, C - .5, Z - .28), (X + 2.1, C + .5, Z + .28), "wgold", name="stem")
    else:
        P.box((X + 1.3, C - .62, Z - .165), (X + 7.0 * k, C + .62, Z + .165), "navy", name="axe neck")
    crescent(P, (X + 4.0 * k + gap, C), 4.0 * k, 1, .42, stage, icon, lit=pick(.45, .7), rim=pick(.25, .4), name="axe")
    c = (X + 4.1 * k + gap * .7, C, Z)
    sparkle(P, c, (1.5, 1.9, 2.3, 2.6, 2.4)[n], 0, "comet", w=pick(1.15, 1.4), short=1, core=.36)
    if stage >= 4:
        turned(P, c, 2.0, 45, "comet turned", pick(1.15, 1.4))
    # ---- the pick: the comet's tail, metal on its back, light below, thinner and bluer toward its end
    q = np.array([X - 1.3, C + .3, Z])
    for i, (L, g, w, d) in enumerate(((3.1, 90, 1.7, 1.3), (2.6, 112.5, 1.25, 1.0), (2.2, 135, .85, .7))):
        L, w = L * k, w * k
        slat(P, q, g, (-.3, L + .1), (-w * .35, w * .65), (Z - d / 2, Z + d / 2), "navy", name=f"tail{i}")
        slat(P, q, g, (-.2, L + .05), (-w * .35 - .5, -w * .35 + .1), (Z - d * .3, Z + d * .3), name=f"tail light{i}", **glow(stage, .62 - .12 * i, .5 - .12 * i))
        if stage >= 4 and i < 2:                                            # a streak that leaves the tail on its back
            S.blade(P, tuple(q + way(g) * L * .7 + way(g - 90) * w * .6), g - 22.5 * (1 - i), (3.0, 2.6)[i], pick(.6, 1.0), f"streak{i}", z=.4, fade=(.5, .1))
        q = q + way(g) * L
    if gap:
        for i, (a, L, w) in enumerate(((.2, .9, .8), (1.5, .75, .62), (2.6, .6, .46))):
            slat(P, q, 135, (a, a + L), (-w * .55, w * .45), (Z - w * .32, Z + w * .32), "moon", name=f"tail piece{i}", fade=(.42 - .1 * i, .34 - .1 * i), **LIT)
    else:
        slat(P, q, 135, (-.1, 1.7 * k), (-.45, .35), (Z - .26, Z + .26), name="tail end", **glow(stage, .35, .1))
    # ---- the spade: a half moon
    y = C + 3.0
    P.box((X - .65, C + 1.4, Z - .65), (X + .65, y + .3, Z + .65), "navy", name="neck")
    r = 2.7 * k
    rim = dict(mat="wgold") if stage < 4 else dict(mat="halo", light=True)
    P.box((X - r - .15, y, Z - .6), (X + r + .15, y + .55, Z + .6), "wgold", name="shoulder")
    P.box((X - r, y + .5, Z - .34), (X + r, y + 2.0 * k, Z + .34), "night", name="spade", grow=(1, 1), deep=(2.2, 1.6))
    for e in (-1, 1):
        a, b = sorted((X + e * (r - .12), X + e * (r + .42)))
        P.box((a, y + .5, Z - .2), (b, y + 2.45 * k, Z + .2), name="spade side", share="spade side", **rim)
    c = np.array([X, y + 1.9 * k, Z])
    wide = 2 * r * np.tan(11.25 * K.RAD)
    P.mid(tuple(c), (r * 1.3, r * 1.3, .4), "night", ang=45, name="spade middle", grow=(0, 1), deep=(1.6, 1.6))
    for i, g in enumerate((-67.5, -45, -22.5, 0, 22.5, 45, 67.5)):
        t = .03 * (i % 2)
        slat(P, tuple(c), g, (r * .5, r), (-wide / 2, wide / 2), (Z - .28 + t, Z + .28 - t), "night", name=f"half moon{i}", deep=(r * .5, 0))
        slat(P, tuple(c), g, (r - .15, r + .45), (-wide / 2 - .1, wide / 2 + .1), (Z - .155 + t, Z + .155 - t), name=f"rim{i}", grow=None, share=f"rim{i % 2}",
             drop=("up",) if abs(g) > 60 else ("west", "east"), **rim)      # the ends that lie in the next piece
    if stage >= 3:
        inlay(P, (X, y + 2.4 * k), .36, 1.3, "spade star")
    if gap:
        for e in (-1, 1)[:pick(2, 1)]:                                       # the icon has no room for the second
            sparkle(P, (X + e * (r + 1.9), y + 2.6, Z), (1.1, 1.3)[e > 0] + pick(0, .3), 0, f"spade star free{max(e, 0)}", w=pick(.55, .9), short=.8)
    return P.named()


def multitool_display(stage):
    return K.handheld_display(K.lying_middle(multitool(stage, "idle")), 0, (.52, .51, .5, .5, .49)[stage - 1], .8, turned=-6, lean=12,
                              move=((1.8, 1.8, 1.8, 1.8, 2.3)[stage - 1], 0, 0))


# ============================================================================================ what build.py draws

STAGES = (1, 2, 3, 4, 5)
IDLE = ("idle",)
KINDS = {
    "sword": dict(states=IDLE, make=sword, display=sword_display, up="y", icons={"": "idle"}, yaw=0, fill=(1, 1, 1, 1, 1), line=LINE, flush=True),
    "battleaxe": dict(states=IDLE, make=battleaxe, display=battleaxe_display, up="y", icons={"": "idle"}, yaw=0, fill=(1, 1, 1, 1, 1), line=LINE, flush=True),
    "multitool": dict(states=IDLE, make=multitool, display=multitool_display, up="y", icons={"": "idle"}, yaw=0, fill=(1, 1, 1, 1, 1), line=LINE, flush=True),
}
