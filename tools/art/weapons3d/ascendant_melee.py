"""The Ascendant sword, battleaxe and multitool. The sword is a blade of light in a golden frame, its guard two wings, a halo round its
root; the battleaxe has two wings for blades and the seal between them; the multitool's pick is one wing, its hammer a prism, its spade
gold. Pearl, gold, feathers, halo and gems are the bow's and the crossbow's (ascendant.py)."""
import numpy as np

import elkit as K
from elkit import Parts
import mats as M
import shapes as S
from armorlib import fbm, hash3
import ascendant as A
from ascendant import ELEMENTS, ELEMENT_RGB, GILT, GOLD, LIGHT, LINE, LIT, quill
from titan import none
from titan_melee import blade, outward


# ============================================================================================ materials

WARM = np.array([1.0, .93, .76])                                  # over the bow's feathers: these are larger on the screen, white burns out


def plume(c):
    rgb, a, g = A.plume(c)
    return rgb * WARM, a, g


def glint(c):
    """The light along a cutting edge, ``line`` texels wide (a decal's: clear where there is none)."""
    c = c.raw
    k, _ = c.params["grow"]
    if int(np.argmax(np.abs(c.n))) == k:
        return np.tile(LIGHT[4], (c.N, 1)), 255, ~none(c)
    on = outward(c)[1] < c.params.get("line", 1)
    return np.tile(LIGHT[5], (c.N, 1)), np.where(on, 255, 0), on


def glow(c):
    """A line of the same light on gold."""
    return M.ramp(LIGHT, .70 + (fbm(c.p, .9, 2, 23) - .5) * .3 - (0 if abs(c.raw.n[2]) > .5 else .12)), 255, ~none(c)


DAWN = (ELEMENT_RGB["frost"], LIGHT[4], LIGHT[2], ELEMENT_RGB["magma"])


def hues(q, cols=tuple(ELEMENT_RGB[e] for e in ELEMENTS)):
    """Four colours (the elements') one after the other, ``q`` from 0 to 1, soft from each to the next."""
    cols = np.array(cols, float)
    x = np.clip(q, 0, 1) * 3
    i = np.minimum(np.floor(x).astype(int), 2)
    return cols[i] * (1 - (x - i))[:, None] + cols[i + 1] * (x - i)[:, None]


def beam(c):
    """The light a blade is made of: a white line up its middle, warm gold beside it, a sky at dawn along it."""
    a = np.abs(A.across(c))
    wide = max(min(c.tw, c.th), 1)
    v = .74 - .30 * a + (fbm(c.pw * np.array([1, .35, 1]), .9, 2, 23) - .5) * .22
    rgb = M.ramp(LIGHT[:6], v)
    k = .5 * np.clip(a * 1.6, 0, 1)[:, None]
    rgb = rgb * (1 - k) + hues(A.rise(c), DAWN) * k
    if abs(c.raw.n[2]) > .5:
        rgb[a < c.params.get("vein", 1.2) / wide] = LIGHT[5]
    return rgb, 255, ~none(c)


def honed(c):
    """Ground gold: brighter toward its cutting edge, a pale line along it."""
    c = c.raw
    k, _ = c.params["grow"]
    q, d = outward(c)
    v = c.params.get("base", .62) + .30 * q + (fbm(c.pw * np.array([1, 1, .3]), .8, 2, 47) - .5) * .16 - c.ao * .25
    rgb = M.ramp(GILT, v)
    line = c.params.get("line", 1)
    if int(np.argmax(np.abs(c.n))) == k:
        rgb[:] = GOLD[7]
    elif abs(c.n[2]) > .5 and line:
        rgb[d < line], rgb[d == line] = GOLD[8], GOLD[6]
    return rgb, 255, none(c)


def prism(c):
    """A bar of crystal that breaks the light: slanting bands of the four elements, a white line along its corners."""
    c = c.raw
    nk = int(np.argmax(np.abs(c.n)))
    x = (c.p[:, 0] - c.lo[0]) / (c.hi[0] - c.lo[0])
    o = 1 if nk == 2 else 2
    y = (c.p[:, o] - c.lo[o]) / (c.hi[o] - c.lo[o])
    rgb = hues(np.floor((x * .8 + y * .25) * 8) / 7.5)
    rgb = rgb * (.80 + .16 * (hash3(np.floor((x * .8 + y * .25) * 8), 0, 0, 7) - .5))[:, None]
    if nk != 0:
        rgb = np.where((M.emin(c) < 1)[:, None], rgb * .35 + 165, rgb)
        rgb[np.abs(y - .5) < .13] = rgb[np.abs(y - .5) < .13] * .5 + 120
    return np.clip(rgb, 0, 255), 255, ~none(c)


SHADERS = dict(A.SHADERS, plume=plume, down=A.plume, glint=glint, glow=glow, beam=beam, honed=honed, prism=prism)


# ============================================================================================ parts

def haft(P, bottom, grip, top, w=.65, stage=3):
    """A haft at x = z = 8: a rod of pearl between gold rings, wound with gold wire where the hands are, a gold sun at its foot, from IV
    on with a prism in it."""
    X = Z = 8.0
    P.box((X - w, grip - .3, Z - w), (X + w, top, Z + w), "pearl", name="haft", alike=True, trim=("left", "right"))
    P.box((X - w - .1, bottom + 1.8, Z - w - .1), (X + w + .1, grip, Z + w + .1), "grip", name="grip", drop=("up", "down"), alike=True)
    for i, y in enumerate((bottom + 1.4, grip - .2)):
        P.box((X - w - .35, y, Z - w - .35), (X + w + .35, y + .65, Z + w + .35), "gold", name=f"haft ring{i}", share="haft ring", alike=True)
    P.mid((X, bottom + .8, Z), (1.6, 1.6, 1.7), "gold", ang=45, name="foot")
    if stage >= 4:
        P.mid((X, bottom + .8, Z), (1.05, 1.05, 2.1), "gem", ang=45, name="foot gem", **LIT)
    S.point(P, (X, bottom + .2, Z), [((.9, 1.1, 1.3, 1.5, 1.5)[stage - 1], .8, .7, 180, "gold")], "ferrule")


def whiten(P):
    """The feathers for the inventory: the bow's white ones, which the icons tell the set by."""
    for e in P:
        if e.mat == "plume":
            e.mat = "down"


def sun(P, y, z, r, stage, half=.5):
    """The prism in its gold sun on both broad sides, at ``z`` from the middle."""
    for s in (1, -1):
        P.mid((8, y, 8 + s * z), (1.35 * r, 1.35 * r, half), "gold", ang=45, name="sun")
        if stage >= 2:
            P.mid((8, y, 8 + s * (z + .22)), (r, r, half), "gem", ang=45, name="prism", **LIT)


# ============================================================================================ the sword

LONG = (.82, .9, 1, 1.12, 1.12)                                   # of the feathers, by stage


def sword(stage, state, icon=False):
    """I: a blade of pearl in the gold frame, wings of three pearl feathers, a thin halo. II: the prism, a vein of light in the blade, the
    feathers' tips glow. III: the blade is light, the feathers too, the elements' gems on the halo. IV: light along the frame, small
    gold wings on the blade's shoulders, rays from the halo, longer feathers. V: the ground edges and the point have come off and float before the
    frame's light, arcs of a second halo, a loose feather on each side.
    ``icon``: white feathers, fewer and broader and lying lower, of the halo only its gems, so that the cross reads."""
    P = Parts()
    X = Z = 8.0
    n = stage - 1
    # ---- the pommel: a gold sun; the grip, wound with wire
    P.mid((X, -3.5, Z), (1.8, 1.8, 1.7), "gold", ang=45, name="pommel")
    if stage >= 2:
        P.mid((X, -3.5, Z), (1.05, 1.05, 2.05), "gem", ang=45, name="pommel gem", **LIT)
    if stage >= 4:
        S.point(P, (X, -4.4, Z), [(1.0, .8, .7, 180, "gold")], "ferrule")
    P.box((X - 1.05, -2.7, Z - 1.0), (X + 1.05, -2.1, Z + 1.0), "gold", name="collar")
    P.box((X - .75, -2.3, Z - .7), (X + .75, 2.6, Z + .7), "grip", name="grip", drop=("up", "down"))
    # ---- the cross: pearl between gold rims, the prism on it
    P.box((X - 1.5, 2.7, Z - 1.2), (X + 1.5, 4.8, Z + 1.2), "pearl", name="cross")
    for i, y in enumerate((2.3, 4.6)):
        P.box((X - 1.7, y, Z - 1.4), (X + 1.7, y + .5, Z + 1.4), "gold", name=f"rim{i}", share="cross rim")
    sun(P, 3.7, 1.2, 2.1 if icon else 1.5, stage)
    # ---- the guard: two wings, feather behind feather, gold over their roots
    half = Parts()
    segs = [(1.3, 90), (1.4, 67.5), (1.0, 45)]
    wing = (((0, .4, 112.5, 3.2), (1, .2, 90, 3.8), (1, 1.2, 67.5, 3.6)) if icon else
            ((0, .5, 112.5, 2.8), (0, 1.1, 90, 3.3), (1, .6, 67.5, 3.6), (2, .0, 45, 3.6), (2, .8, 22.5, 3.2)))
    pts = S.chain((X - 1.2, 3.8, Z), segs)
    for i, (L, a) in enumerate(segs):
        S.bar(half, pts[i], a, -.2, L + .12, (.45, .4, .32)[i], (.65, .55, .45)[i], (1.0, .85, .7)[i], "gold", f"bone{i}")
    for m, (i, at, d, long) in enumerate(wing):
        if icon or m in ((1, 2, 3), (0, 1, 2, 3), range(5), range(5), range(5))[n]:
            quill(half, pts[i] + S.ahead(segs[i][1], at), d, max(long * LONG[n], 2.6), 1.8 if icon else 1.45, .24 + .07 * (m % 3), m % 4, f"quill{m}", stage)
    for m, (i, at, d, long) in enumerate(((0, .7, 112.5, 1.7), (1, .4, 90, 1.8), (1, 1.2, 67.5, 1.8), (2, .7, 45, 1.6))):
        if m in ((1, 2), (1, 2, 3), range(4), range(4), range(4))[n]:
            S.bar(half, pts[i] + S.ahead(segs[i][1], at), d, -.2, long, .6, .6, .45 + .07 * m, "covert", f"covert{m}", share=f"covert {S.lies(d)}")
    # ---- the blade: a leaf of light in a gold frame, narrow where the halo is; the frame's outer side is ground
    k = (.80, .90, 1, 1.05, 1.05)[n]
    segs = [(4.4 - (1 - k) * 4, 0), (1.9, 22.5), (7.0 * k - (1 - k) * 4, 0), (2.6, -22.5)]
    pts = S.chain((X - 1.35, 4.8, Z), segs)
    free = .5 if stage == 5 else 0                                # how far the edge has floated off
    for i, (L, a) in enumerate(segs):
        t = .035 * (i % 2)
        a0, a1 = (-.06, L + .06) if not free else (.3 if i in (1, 3) else .1, L - (.1 if i in (1, 3) else .3))
        S.bar(half, pts[i], a, a0, a1, .1 + free, .95 if not free else .65 - free, .27 - t, "honed", f"edge{i}", grow=(0, -1))
        S.bar(half, pts[i], a, -.02, L + .02, -.42, (.9, 1.0, 1.15, 1.0)[i], .60 - t, "gold", f"rail{i}")
        if stage >= 4:
            S.bar(half, pts[i], a, .04, L - .04, -.52 if i < 3 else -.57, .74 if i < 3 else .79, .66 - t, "glow", f"lit rail{i}", share=f"lit rail{i}", **LIT)
        if free:
            S.bar(half, pts[i], a, .1, L - .1, -.1, .95, .20 - t, "gold", f"bed{i}")
    if stage >= 4:                                                # small gold wings on its shoulders
        for m, (y, d, long, hue) in enumerate(((-.9, 45, 3.0, 3), (.3, 22.5, 3.3, 1))):
            quill(half, pts[2] + S.ahead(0, y, -.5), d, long * (1.1 if icon else 1), 1.6 if icon else 1.2, .44 + .07 * m, hue, f"shoulder{m}")
    # ---- the halo round its root, the elements' gems on it
    c, r = (X, 7.2, Z), 3.0
    if stage >= 4 and not icon:
        for d in (67.5, 112.5):
            S.bar(half, np.array(c) + S.ahead(d, r + .3), d, 0, 1.5, .3, .3, .2, "ray", f"ray{d}", share=f"ray {S.lies(d)}", drop=(S.ends(d)[0],), **LIT)
    if stage == 5 and not icon:
        for d in (45, 67.5):
            S.bar(half, np.array(c) + S.ahead(d, 5.0), d + 90, -1.05, 1.05, .28, .28, .28 - .04 * (d == 45), "halo", f"outer{d}", share=f"outer {S.lies(d + 90)[0]}{d == 45}", **LIT)
        A.loose(half, (X - 3.9, 15.4, Z), 22.5, 3.2, 1.5, .24, 0, "loose")
    if stage == 5 and icon:
        A.loose(half, (X - 7.3, 14.1, Z), 22.5, 3.6, 1.9, .24, 0, "loose")
    P.extend(half.named())
    P.mirror(half, 0, twin=lambda e: True)
    top, w = pts[-1][1], X - pts[-1][0] + .1
    if stage >= 3:
        P.box((X - 1.0, 4.8, Z - .36), (X + 1.0, top - 1.0, Z + .36), "pearl", name="bed", open=True)
        P.box((X - .88, 4.8, Z - .44), (X + .88, top - .7, Z + .44), "beam", name="beam", rise=(0, .85), **LIT)
    else:
        P.box((X - 1.0, 4.8, Z - .44), (X + 1.0, top - (.8 if icon else .92), Z + .44), "pearl", name="bed")   # its corners end within the rails
        if stage == 2:
            P.box((X - (.6 if icon else .36), 4.8, Z - .50), (X + (.6 if icon else .36), top - .3, Z + .50), "beam", name="beam", rise=(0, .85), **LIT)
    sin, cos = np.sin(22.5 * K.RAD), np.cos(22.5 * K.RAD)
    tip = top + w * (cos / sin - cos + sin)                        # its flanks run on where the blade's end
    up = 1.0 if stage == 5 else 0                                 # the point has come off
    P.box((X - .5, top - 1.1, Z - .19), (X + .5, top + 1.0, Z + .19), "gold", name="tip bed", open=stage >= 3)
    K.point(P, (X, tip + up), 0, w / sin + .1, .75, (Z - .31, Z + .31), "honed", "tip")
    if stage < 3:
        P.box((X - .62, top - (.9 if icon else 1.0), Z - .40), (X + .62, top + .4, Z + .40), "gold", name="tip rib")
    else:
        P.box((X - .62, top - .8, Z - .40), (X + .62, top + .4, Z + .40), "beam", name="tip light", rise=(.85, .95), **LIT)
        P.box((X - .36, top + .3, Z - .36), (X + .36, tip - .9 + up, Z + .36), "beam", name="tip vein", rise=(.95, 1), **LIT)
    if not icon:
        S.ring(P, c, r, (.5, .56, .62, .62, .62)[n], .38, "halo", "halo", skip=(180, 157.5, -157.5), share="halo", **LIT)
    if stage >= 3:
        for d, el in zip((90, 45, -45, -90), ELEMENTS):
            q = (X + (-1 if d > 0 else 1) * (2.0 if abs(d) > 45 else 2.3), 6.4 if abs(d) > 45 else 9.4, Z) if icon else np.array(c) + S.ahead(d, r + .05)
            P.mid(q, (1.9, 1.9, 1.9) if icon else (1.05, 1.05, 1.0), "gem", ang=45, name=f"gem {el}", element=el, **LIT)
    if icon:
        whiten(P)
    return P.named()


def sword_display(stage):
    return K.handheld_display(K.lying_middle(sword(stage, "idle")), .1, (.6, .59, .58, .56, .53)[stage - 1], lean=12, move=((1.05, 1.05, 1.05, 1.15, 1.25)[stage - 1], 0, 0))


# ============================================================================================ the battleaxe

EDGE = ((1.9, 45), (2.2, 22.5), (2.4, 0), (2.3, -22.5), (2.4, -22.5))


def battleaxe(stage, state, icon=False):
    """I: three feathers of pearl on each blade, a thin line of light in the seal. II: the prism, the feathers' tips glow. III: five feathers, all
    light. IV: longer feathers and horns, light along the cutting edge, the elements' gems on the seal, a prism in the foot. V: the
    cutting edge has come off and floats before the blade's own light, a loose feather over each.
    ``icon``: white feathers, a larger prism, no point on top, so that the notch between the two blades shows."""
    P = Parts()
    X = Z = 8.0
    n = stage - 1
    C = (12.8, 13.7, 14.6, 14.7, 14.7)[n]
    k = (.82, .91, 1, 1.05, 1.05)[n]
    O = np.array([X, C, Z])
    haft(P, -5.6, 5.2, C + (2.4 if icon else 4.6 * k), stage=stage)
    for i, y in enumerate((C - 6.9, C - 5.4)):
        P.box((X - .95, y, Z - .95), (X + .95, y + .5, Z + .95), "gold", name="haft band", share="haft band", alike=True)
    # ---- the seal in the middle: a gold ring with light in it, the prism on the haft
    r = 2.6 * k
    S.ring(P, O, r, 1.0, 1.0, "gold", "seal", share="seal")
    S.ring(P, O, r, .44, 1.08, "halo", "lit seal", share="lit seal", **LIT)
    P.box((X - 1.1, C - 1.1, Z - .85), (X + 1.1, C + 1.1, Z + .85), "pearl", name="heart")
    sun(P, C, .95, 2.3 if icon else 1.6, stage)
    if stage >= 4:
        for d, el in zip((67.5, 112.5, -67.5, -112.5), ELEMENTS):
            P.mid(O + S.ahead(d, r + (.3 if icon else 0)), (1.8, 1.8, 2.5) if icon else (1.0, 1.0, 2.5), "gem", ang=45, name=f"gem {el}", element=el, **LIT)
    # ---- the blades: two wings; gold ground at its edge behind the feathers
    half = Parts()
    edge = [(L * k, a) for L, a in EDGE]
    if stage >= 4:
        edge[-1] = (2.9 * k, EDGE[-1][1])
    pts = S.chain((X - 3.7 * k, C - 3.9 * k, Z), edge)
    free = .62 if stage == 5 else 0                               # how far the cutting edge has floated off
    for i, (L, a) in enumerate(edge):
        z, out, inn = (.30, .22, .34, .26, .15)[i], .75 if i < 4 else .71, 2.4 if i < 4 else 1.3
        el = S.bar(half, pts[i], a, -.05, L + .05, out - (.75 if free else 0), inn, z, "honed", f"edge{i}", grow=(0, -1))
        if free:
            half.decal(el, ("north", "south"), "glint", **LIT)
            el = S.bar(half, pts[i], a, .12, L - .12, out + free, -.12 - free, z - .02, "honed", f"loose edge{i}", grow=(0, -1))
        if stage >= 4:
            half.decal(el, ("north", "south"), "glint", line=2 if icon else 1, **LIT)
    a = EDGE[-1][1]                                               # the upper end runs out to a point, cut off at 45 degrees
    S.bar(half, pts[-1], a, 0, 1.2, .67 - (.75 if free else 0), 0, .11, "honed", "horn", grow=(0, -1))
    S.bar(half, pts[-1] + S.ahead(a, 0, -1.3), a + 45, 0, 2.3 - free, .75, 0, .37, "honed", "horn cut", grow=(0, 1))
    for m, (d, long) in enumerate(((135, 3.4), (112.5, 3.9), (90, 4.0), (67.5, 4.4), (45, 4.8))):
        if stage > 2 or m % 2 == 0:
            quill(half, O + S.ahead(d, r - .2), d, max(long * k * (1.08 if stage >= 4 else 1), 2.6), 2.3 if icon else 1.9, (.43, .50, .60, .535, .43)[m], m % 4, f"quill{m}", stage, bend=0)
    for m, d in enumerate((135, 112.5, 90, 67.5) if stage > 2 else (112.5, 67.5)):
        S.bar(half, O + S.ahead(d, r + .1), d, 0, 1.9 * k, .7, .7, .64 + .07 * (m % 2), "covert", f"covert{m}", share=f"covert {S.lies(d)}")
    if stage == 5:
        A.loose(half, (X - 2.7, C + (7.4 if icon else 8.6), Z), 22.5, 3.6 if icon else 3.2, 1.9 if icon else 1.5, .24, 2, "loose")
    P.extend(half.named())
    P.mirror(half, 0, twin=lambda e: True)
    # ---- a point of gold on top
    if not icon:
        P.box((X - 1.0, C + 4.4 * k, Z - 1.0), (X + 1.0, C + 4.4 * k + .6, Z + 1.0), "gold", name="crest ring", alike=True)
        K.point(P, (X, C + 7.9 * k), 0, 2.9 * k, 1.0, (Z - .4, Z + .4), "honed", "crest")
        P.box((X - .45, C + 4.8 * k, Z - .5), (X + .45, C + 6.6 * k, Z + .5), "gold", name="crest rib")
    else:
        whiten(P)
    return P.named()


def battleaxe_display(stage):
    return K.handheld_display(K.lying_middle(battleaxe(stage, "idle")), 0, (.52, .51, .5, .5, .5)[stage - 1], .8, turned=-5, lean=12, move=(2.0, 0, 0))


# ============================================================================================ the multitool

def multitool(stage, state, icon=False):
    """I: a wing of two pearl feathers, a hammer of pearl, a spade of gold, a spark in the sun. II: the prism in the head and as the hammer, a line of light in the
    spade, three feathers with lit tips. III: four feathers of light. IV: a longer wing of five, the beak is light, light along the
    spade's edge and on the hammer's caps, a prism in the foot. V: beak, spade's edge and hammer's face have come off and float, loose
    feathers under the wing.
    ``icon``: white feathers, a larger prism."""
    P = Parts()
    X = Z = 8.0
    n = stage - 1
    C = (12.5, 13.4, 14.2, 14.4, 14.4)[n]
    k = (.86, .93, 1, 1.04, 1.04)[n]
    haft(P, -4.6, 5.2, C, .6, stage=stage)
    P.box((X - .95, C - 4.6, Z - .95), (X + .95, C - 4.1, Z + .95), "gold", name="haft band", alike=True)
    # ---- the head: pearl between gold rims, the prism on it
    P.box((X - 1.5, C - 1.6, Z - 1.4), (X + 1.5, C + 1.6, Z + 1.4), "pearl", name="block")
    for i, y in enumerate((C - 2.1, C + 1.5)):
        P.box((X - 1.75, y, Z - 1.6), (X + 1.75, y + .6, Z + 1.6), "gold", name=f"rim{i}", share="block rim")
    sun(P, C, 1.45, 2.1 if icon else 1.6, stage)
    if stage == 1:
        for s in (1, -1):                                         # the first spark, where the prism will be
            P.mid((X, C, Z + s * 1.67), (.75, .75, .5), "glow", ang=45, name="spark", **LIT)
    # ---- the pick: one wing, its bone the pick
    grown = stage >= 4
    segs = [((2.5, 2.9)[grown] * k, 90), ((2.4, 3.2)[grown] * k, 112.5), ((2.0, 2.4)[grown] * k, 135)]
    pts = S.chain((X - 1.4, C + .6, Z), segs)
    for i, (L, a) in enumerate(segs):
        S.bar(P, pts[i], a, -.2, L + .15, (.8, .65, .5)[i], (.8, .65, .5)[i], (.95, .8, .65)[i], "gold", f"bone{i}")
    beak = "ray" if stage >= 4 else "gold"
    lit = LIT if stage >= 4 else {}
    q = pts[3] + S.ahead(135, .5 if stage == 5 else 0)
    if stage == 4:
        S.bar(P, pts[3], 135, -.3, .9, .2, .2, .22, "gold", "beak core", open=True)
    S.point(P, q, [(1.2 * k, .75, .8, 135, beak), (.9 * k, .4, .45, 157.5, beak)], "beak", sink=.35 if stage < 5 else 0, **lit)
    feathers = ((0, 1.1, 157.5, 3.3), (0, 2.4, 157.5, 3.7), (1, .9, 157.5, 3.8), (1, 2.3, 157.5, 3.5), (2, .7, 157.5, 2.9)) if grown else (
        (0, 1.0, 157.5, 3.3), (0, 2.2, 157.5, 3.6), (1, 1.2, 157.5, 3.3), (2, .2, 157.5, 2.8))
    for m, (i, at, d, long) in enumerate(feathers):
        if m in ((1, 2), (1, 2) if icon else (0, 1, 2), range(4), range(5), range(5))[n]:
            root = pts[i] + S.ahead(segs[i][1], at * k) + S.ahead(d, (.8 if icon else .45 if i == 2 else 0) if grown else 0)   # not over the bone
            quill(P, root, d, max(long * LONG[n], 2.6) * ((1, 1, 1, 1.25, 1.1)[n] if icon else 1), 1.9 if icon else 1.6, .24 + .07 * (m % 3), m % 4, f"quill{m}", stage)
    if stage == 5:
        for m, (x, y, hue) in enumerate(((-4.0, -9.8, 1), (-8.3, -9.2, 2)) if icon else ((-3.6, -6.3, 1), (-6.2, -7.0, 2))):
            A.loose(P, (X + x, C + y, Z), 157.5, 3.4 if icon else 2.8, 1.9 if icon else 1.5, .24, hue, f"loose{m}")
    # ---- the hammer: a prism between two caps of gold, gold in it
    a, b, r = X + 1.4, X + 1.4 + 4.0 * k, 1.45 * k
    out = .6 if stage == 5 else 0                                 # how far its face has come off
    if stage >= 2:
        P.box((a, C - .8, Z - .8), (b - (.5 if out else 0), C + .8, Z + .8), "gold", name="hammer core", open=True)
        P.box((a + .3, C - r, Z - r), (b - .3, C + r, Z + r), "prism", name="hammer", drop=("west",) if out else ("east", "west"), **LIT)
    else:
        P.box((a + .3, C - r, Z - r), (b - .3, C + r, Z + r), "pearl", name="hammer", drop=("east", "west"))
    for i, (x, w) in enumerate(((a, .7), (b - .4 + out, 1.0))):
        P.box((x, C - r - .4, Z - r - .4), (x + w, C + r + .4, Z + r + .4), "gold", name=f"cap{i}", engrave=i > 0)
        if stage >= 4 and not icon:
            P.box((x + w / 2 - .1, C - r - .47, Z - r - .47), (x + w / 2 + .1, C + r + .47, Z + r + .47), "glow", name=f"lit cap{i}", share="lit cap", drop=("east", "west"), **LIT)
    # ---- the spade: gold, pearl let into it, its edge ground pale
    w, y, top = 5.8 * k, C + 2.6, C + 2.6 + 4.0 * k
    up = (1.25 if icon else .5) if stage == 5 else 0               # how far its edge has come off
    P.box((X - (2.4 if icon else .8), C + (1.2 if icon else 1.7), Z - .8), (X + (2.4 if icon else .8), y + .5, Z + .8), "gold", name="neck")
    P.box((X - w / 2 - .2, y, Z - .6), (X + w / 2 + .2, y + .6, Z + .6), "gold", name="shoulder")
    P.box((X - w / 2, y + .5, Z - .16), (X + w / 2, top, Z + .16), "honed", name="spade", drop=("up", "down") if not up else ("down",), grow=(1, 1), line=0, base=.55)
    m = len(P)
    if up:                                                        # a whole piece with a straight foot: with legs it would look like an arch
        c, foot = 1.9 * k, top + up
        P.box((X - w / 2 + c, foot + c - .9, Z - .26), (X + w / 2 - c, foot + c, Z + .26), "honed", name="spade edge", grow=(1, 1), base=.6)
        for s in (1, -1):
            K.slat(P, (X + s * w / 2, foot), 45 * s, (.3, c * 2 ** .5), (-.55, 0) if s > 0 else (0, .55), (Z - .23, Z + .23), "honed", grow=(0, s), base=.6,
                   name="spade edge cut" + (" b" if s < 0 else ""), twin=None if s > 0 else ("spade edge cut", (0,)))
    else:
        blade(P, X, top, w, 1.9 * k, 1.35 * k - .05, (Z - .26, Z + .26), "honed", "spade edge", base=.6)
    if stage >= 4:
        for j, e in enumerate(P[m:]):
            e.lo[2], e.hi[2] = Z - (.31, .22, .22)[j], Z + (.31, .22, .22)[j]
            P.decal(e, ("north", "south"), "glint", line=2 if icon else 1, **LIT)
    if up:
        for i, (a, h, z) in enumerate(((.62, .6, .16), (1.3, 1.25, .19))):
            P.box((X - w / 2 + a, foot + .05 * i, Z - z), (X + w / 2 - a, foot + h, Z + z), "honed", name=f"spade tip{i}", grow=(1, 1), line=0, base=.55)
        if not icon:
            P.box((X - w / 2 + .2, top - .1, Z - .19), (X + w / 2 - .2, top + .12, Z + .19), "glow", name="spade light", **LIT)
    P.box((X - 1.1, y + .5, Z - .4), (X + 1.1, top + (.7 * k if not up else .05), Z + .4), "pearl", name="spade inlay", trim=("left", "right"))
    if stage >= (3 if icon else 2):
        P.box((X - (.7 if icon else .35), y + .5, Z - .5), (X + (.7 if icon else .35), top + .4 * k + up * 1.3, Z + .5), "beam", name="spade vein", vein=.5, **LIT)
    if icon:
        whiten(P)
    return P.named()


def multitool_display(stage):
    move = (1.8, 1.8, 1.8, 2.0, 2.0)[stage - 1]
    return K.handheld_display(K.lying_middle(multitool(stage, "idle")), 0, (.52, .51, .5, .5, .49)[stage - 1], .8, turned=-6, lean=12, move=(move, 0, 0))


# ============================================================================================ what build.py draws

STAGES = (1, 2, 3, 4, 5)
IDLE = ("idle",)
KINDS = {
    "sword": dict(states=IDLE, make=sword, display=sword_display, up="y", icons={"": "idle"}, line=LINE, yaw=0, fill=(1, 1, 1, 1, 1), flush=True),
    "battleaxe": dict(states=IDLE, make=battleaxe, display=battleaxe_display, up="y", icons={"": "idle"}, line=LINE, yaw=0, fill=(1, 1, 1, 1, 1), flush=True),
    "multitool": dict(states=IDLE, make=multitool, display=multitool_display, up="y", icons={"": "idle"}, line=LINE, yaw=0, fill=(1, 1, 1, 1, 1)),
}
