"""The Ascendant bow and crossbow. The bow's limbs are wings, feather by feather, with a halo round its grip; the crossbow has the
wings as its prod and a seal ring over the groove. Pearl, gold, the light of the feathers and the halo, the prism and the four
elements' gems are the Ascendant armour's (tools/art/armor/ascendant_armor.py)."""
import numpy as np

import elkit as K
from elkit import Parts
import mats as M
import shapes as S
from armorlib import fbm, hash3
from ascendant_armor import ELEMENT_RGB, GEMS, GOLD, IRIDESCENT, LIGHT, LUMEN, PEARL
from titan import feather, none

ELEMENTS = ("frost", "tide", "storm", "magma")
GILT = GOLD[:8]                                                   # without its palest tones, which turn grey on a side in shade
LIT = dict(light=True)


# ============================================================================================ materials

def gilded(c, base=0.80, engrave=False):
    v, rgb = M.gold(c, GILT, engrave=engrave, base=base)
    return rgb


def pearl(c):
    """The armour's pearl plate: white with a breath of colour, a gold rim (``trim``: which edges, or "all")."""
    v, rgb = M.metal(c, PEARL, base=c.params.get("base", 0.86), sheen_amt=0.12, noise=0.015, brush=0.015, grad=0.20)
    n1, n2 = fbm(c.p, 0.25, 2, seed=61), np.clip(fbm(c.p, 0.3, 2, seed=67) - 0.4, 0, 1)
    tint = IRIDESCENT[0] * (1 - n1)[:, None] + IRIDESCENT[1] * n1[:, None]
    tint = tint * (1 - n2)[:, None] + IRIDESCENT[2] * n2[:, None]
    rgb = np.clip(rgb * 0.60 + tint * 0.40 * (rgb / 255.0) * 1.12, 0, 255)
    if c.params.get("inlay") and min(c.tw, c.th) >= 7:
        d = star(c)
        for far, tone in ((8, 7), (3, 5), (1, 7), (0, 8)):
            rgb[d <= far] = GOLD[tone] * (0.86 if abs(c.nw[1]) < 0.5 else 1)
    trim = c.params.get("trim")
    if trim:
        edge = M.emin(c) < 1 if trim == "all" else M.trim_band(c, 1, trim)
        rgb[edge] = gilded(c)[edge]
    return rgb, 255, none(c)


def star(c):
    """The armour's four-pointed star, let into the middle of a pearl face: how far out a texel lies on it, 9 beside it."""
    x, y = np.abs(c.i - (c.tw - 1) // 2), np.abs(c.j - (c.th - 1) // 2)
    long, tall = min((c.tw - 1) // 2 - 1, 5), min((c.th - 1) // 2 - 1, 5)
    return np.where((x + y <= 3) & (x <= long) & (y <= tall) | (y == 0) & (x <= long) | (x == 0) & (y <= tall), x + y, 9)


def gold(c):
    rgb = gilded(c, c.params.get("base", 0.80), c.params.get("engrave", False))
    return rgb, 255, none(c)


def grip(c):
    """The grip: gold wire wound over pearl."""
    r = c.raw
    k = r.params.get("along", 1)
    nk = int(np.argmax(np.abs(r.n)))
    if nk == k:
        return gilded(c), 255, none(c)
    x, y = ((r.p[:, i] - r.lo[i]) * K.DENSITY for i in (k, 3 - k - nk))
    d = (np.floor(x + 0.01) + np.floor(y / 3 + 0.01)).astype(int) % 4
    rgb = M.ramp(GILT, 0.55 + np.choose(d, [-0.28, 0.0, 0.22, 0.10]) - c.ao * 0.4)
    white = d == 3
    rgb[white] = M.ramp(PEARL, 0.62 - c.ao * 0.4)[white]
    return rgb, 255, none(c)


def rise(c):
    r = c.raw
    k, sign = r.params.get("grow", (1, 1))
    r0, r1 = r.params.get("rise", (0.0, 1.0))
    q = (r.p[:, k] - r.lo[k]) / max(r.hi[k] - r.lo[k], 1e-6)
    return r0 + (q if sign > 0 else 1 - q) * (r1 - r0)


def across(c):
    """Where a texel lies across a feather, -1 on its front edge to 1 on its back; 0 on the faces at its ends."""
    r = c.raw
    k = r.params.get("grow", (1, 1))[0]
    nk = int(np.argmax(np.abs(r.n)))
    if nk == k:
        return np.zeros(c.N)
    o = 3 - k - nk
    return ((r.p[:, o] - r.lo[o]) / max(r.hi[o] - r.lo[o], 1e-6) - 0.5) * 2


def lies_flat(r):
    """Whether a face is one of a feather's two broad sides, and how many texels its texels are from the feather's long edges and
    from its tip."""
    k, sign = r.params.get("grow", (1, 1))
    flat = r.params.get("flat", 2)                                # the axis its broad sides look along
    o = 3 - k - flat
    side = np.floor(np.minimum(r.p[:, o] - r.lo[o], r.hi[o] - r.p[:, o]) * K.DENSITY + 0.01)
    end = (r.hi[k] - r.p[:, k] if sign > 0 else r.p[:, k] - r.lo[k]) * K.DENSITY
    return abs(r.n[flat]) > 0.5, side, end


def plume(c):
    """A feather of light: a white shaft, barbs, a gold line along its edges, a breath of an element at its tip (``hue``)."""
    r = c.raw
    q, a = rise(c), across(c)
    k = r.params.get("grow", (1, 1))[0]
    broad, side, end = lies_flat(r)
    n = np.floor((r.p[:, k] - 8) * K.DENSITY + 0.01)
    v = 0.60 + 0.36 * np.clip(q * 1.3, 0, 1) - 0.10 * np.abs(a)
    if broad:
        v -= np.where(np.floor(n - np.abs(a) * 3).astype(int) % 4 == 0, 0.13, 0)
    else:
        v -= 0.18
    rgb = M.ramp(LIGHT, v)
    tip = np.clip((q - 0.52) / 0.40, 0, 1)[:, None] * 0.62
    rgb = rgb * (1 - tip) + np.array(ELEMENT_RGB[ELEMENTS[c.params["hue"]]], float) * tip
    alpha = np.full(c.N, 255)
    if not broad:                                                 # its edges; a tip is cut round, so they end sooner there
        rgb = rgb * 0.3 + LIGHT[1] * 0.7
        if r.params.get("tip"):
            alpha[end < 2] = 0
        if r.params.get("loose"):
            alpha[end > (r.hi[k] - r.lo[k]) * K.DENSITY - 2] = 0
    else:
        rim = side == 0
        rgb[rim] = rgb[rim] * 0.35 + LIGHT[1] * 0.65
        rgb[(np.abs(a) < 1.2 / max(min(c.tw, c.th), 1)) & (q < 0.9)] = (255, 255, 255)
        if r.params.get("loose"):                                 # one that floats free is round at both ends
            end = np.minimum(end, (r.hi[k] - r.lo[k]) * K.DENSITY - end)
        if r.params.get("tip"):
            rgb[side + end < 3.4] = LIGHT[1]
            alpha[side + end < 2.2] = 0
    return rgb, alpha, ~none(c)


def vane(c):
    """The same feather before it glows: pearl, a white shaft, its edges gold."""
    r = c.raw
    q, a = rise(c), across(c)
    k = r.params.get("grow", (1, 1))[0]
    broad, side, end = lies_flat(r)
    n = np.floor((r.p[:, k] - 8) * K.DENSITY + 0.01)
    v = 0.88 + 0.16 * q - 0.08 * np.abs(a) - c.ao * 0.3
    if broad:
        v -= np.where(np.floor(n - np.abs(a) * 3).astype(int) % 4 == 0, 0.14, 0)
    rgb = M.ramp(PEARL, v)
    alpha = np.full(c.N, 255)
    if broad:
        rgb[(np.abs(a) < 1.2 / max(min(c.tw, c.th), 1)) & (q < 0.9)] = PEARL[10]
        rgb[side == 0] = GOLD[6]
        if r.params.get("tip"):
            rgb[side + end < 3.4] = GOLD[5]
            alpha[side + end < 2.2] = 0
    else:
        rgb = np.tile(GOLD[6], (c.N, 1))
        if r.params.get("tip"):
            alpha[end < 2] = 0
    return rgb, alpha, none(c)


def covert(c):
    """A small feather over the roots of the great ones: gold, as on the helmet's wings, a pale shaft, a bright rim round its end."""
    r = c.raw
    q, a = rise(c), across(c)
    k = r.params.get("grow", (1, 1))[0]
    broad, side, end = lies_flat(r)
    v = 0.70 + 0.20 * q - 0.16 * np.abs(a) + M.face_tone(c, 0.10, -0.2) - c.ao * 0.45
    if broad:
        v -= np.where(np.floor(end + np.abs(a) * 2) % 3 == 1, 0.10, 0)
        v = np.where(side == 0, 0.34, v)
        rim = (end < 1) | (side + end < 2.4)
        v = np.where(rim, 0.95, v)
        v = np.where((np.abs(a) < 1.2 / max(min(c.tw, c.th), 1)) & ~rim & (q > 0.2), 0.86, v)
    elif int(np.argmax(np.abs(r.n))) == k:
        v = np.full(c.N, 0.9)
    return M.ramp(GILT, v), 255, none(c)


def gem(c):
    """A cut gem: four facets round a bright table. ``element``: one of the four, or the prism, which breaks all of them."""
    el = c.params.get("element", "prism")
    x, y = (c.s - 0.5) * 2, (c.t - 0.5) * 2
    r = np.maximum(np.abs(x), np.abs(y))
    side = np.where(np.abs(x) > np.abs(y), np.where(x < 0, 1, 2), np.where(y < 0, 0, 3))       # up, left, right, down
    v = 0.94 - 0.42 * r + np.choose(side, [0.12, 0.05, -0.08, -0.16])
    rgb = M.ramp(GEMS[el], v)
    if el == "prism":
        cols = np.array([ELEMENT_RGB[e] for e in ("storm", "frost", "magma", "tide")], float)
        mix = np.clip((r - 0.25) * 1.1, 0, 0.72)[:, None]
        rgb = rgb * (1 - mix) + cols[side] * mix
        rgb[(r > 0.45) & (np.abs(np.abs(x) - np.abs(y)) < 1.4 / max(c.tw, 1))] = (255, 255, 255)
    if min(c.tw, c.th) >= 4:
        rgb[r < 0.30] = (255, 255, 255)
        rgb[(c.i == 1) & (c.j == 1)] = (255, 255, 255)
    return rgb, 255, ~none(c)


def halo(c):
    """The halo's light: gold with a white line round it."""
    r = c.raw
    a = across(c)
    rgb = np.clip(gilded(c, 0.90) * 1.05 + 10, 0, 255)
    if abs(r.n[2]) > 0.5:
        rgb[np.abs(a) < 0.45] = LIGHT[5]
        rgb[a > 0.7] = GOLD[4]
    else:                                                         # its inner and outer side: a white line between gold rims
        z = (r.p[:, 2] - r.lo[2]) / max(r.hi[2] - r.lo[2], 1e-6)
        rgb = np.where((np.abs(z - 0.5) < 0.26)[:, None], LIGHT[5], rgb)
    return rgb, 255, ~none(c)


def ray(c):
    """A ray of light: white at its root, gold at its end."""
    v = 1 - 0.75 * rise(c) - (0 if abs(c.raw.n[2]) > 0.5 else 0.12)
    return M.ramp(LIGHT, v), 255, ~none(c)


def string(c):
    """A line of light, a slow pulse of the feathers' blue in it."""
    r = c.raw
    k = r.params.get("grow", (1, 1))[0]
    n = np.floor((r.p[:, k] - 8) * K.DENSITY + 0.01).astype(int) % 12
    v = np.choose(n, [0.99, 0.99, 0.99, 0.99, 0.80, 0.62, 0.45, 0.30, 0.30, 0.45, 0.62, 0.80])
    return M.ramp(LUMEN, v - (0 if abs(r.n[2]) > 0.5 else 0.16)), 255, ~none(c)


def shaft(c):
    """The arrow's shaft: pearl, a gold wire wound round it."""
    r = c.raw
    o = 3 - int(np.argmax(np.abs(r.n))) if abs(r.n[0]) < 0.5 else 1
    turn = np.floor((r.p[:, 0] - 8) * K.DENSITY + 0.01) + np.floor((r.p[:, o] - r.lo[o]) * K.DENSITY + 0.01)
    rgb = M.ramp(LIGHT, 0.62 + M.bevel(c, 0.20, 0.16) - c.ao * 0.3)             # its cream: pearl turns grey in the shade
    wire = turn % 6 < 2
    rgb[wire] = M.ramp(GILT, 0.66 + M.bevel(c, 0.2, 0.2) - c.ao * 0.3)[wire]
    return rgb, 255, none(c)


def fletch(c):
    """The arrow's feathers, cut as every set's: pearl, a line of the great feathers' light along their edges."""
    grey, a, g = feather(c)
    r = c.raw
    o = 3 - int(np.argmax(np.abs(r.n)))
    m = r.params["root"]
    far = np.abs(r.p[:, o] - m) / max(r.hi[o] - m, m - r.lo[o])
    rgb = M.ramp(PEARL, 0.45 + (np.mean(grey, 1) - 115) / 260)
    rgb[far > 0.78] = LIGHT[4]
    return rgb, a, g


def cord(c):
    """What stands where a light is not drawn: a thread of gold (``tone``: how bright)."""
    return np.tile(GOLD[c.params.get("tone", 5)], (c.N, 1)), 255, none(c)


SHADERS = dict(pearl=pearl, gold=gold, grip=grip, plume=plume, vane=vane, covert=covert, gem=gem, halo=halo, ray=ray, string=string, cord=cord, shaft=shaft,
               feather=fletch)


# ============================================================================================ parts both share

def quill(P, p, deg, length, w, z, hue, name, stage=3, bend=22.5):
    """A feather: it leaves the wing at ``bend`` more than ``deg`` and turns into it; its last piece is as long on every
    feather, so all of one ``hue`` show the same texels. At stage I it is pearl, at II its last piece glows, then all of it."""
    tip = 2.3
    root = length - tip
    light, glow = [("plume", dict(hue=hue, **LIT)) if stage >= n else ("vane", {}) for n in (3, 2)]
    S.bar(P, p, deg + bend, -.4, root, w / 2, w / 2, z, light[0], name, rise=(0, root / length), drop=(S.ends(deg + bend)[0],),
          share=f"plume{hue if stage >= 3 else ''} {S.lies(deg + bend)}", **light[1])
    p = p + S.ahead(deg + bend, root)
    S.bar(P, p, deg, -.42, tip, w * .46, w * .46, z - .035, glow[0], name + " tip", rise=(root / length, 1), tip=True,
          drop=S.ends(deg)[:2], share=f"tip{hue if stage >= 2 else ''} {S.lies(deg)}", **glow[1])


def loose(P, p, deg, length, w, z, hue, name):
    """A feather of light that floats free."""
    S.bar(P, p, deg, -length / 2, length / 2, w / 2, w / 2, z, "plume", name, hue=hue, rise=(.25, 1), tip=True, loose=True, drop=S.ends(deg)[:2],
          share=f"loose{hue} {S.lies(deg)}", **LIT)


def arrow(P, nock, y, z, length, stage, thin=.6, bolt=False):
    """An arrow flying to -X: a gold shaft, a head of light in a gold socket, two crossed feathers of pearl."""
    x, h = nock - length, thin / 2
    P.box((x, y - h, z - h), (nock + .1, y + h, z + h), "shaft", name="shaft", drop=("west",))
    P.mid((nock - .25, y, z), (.6, thin + .2, thin + .2), "gold", name="nock")
    P.mid((x + .1, y, z), (.9, thin + .3, thin + .3), "gold", name="ferrule")
    P.spike((x - .2, y, z), [(.9, 1.4, 1.4)], 45, "x", (-1, 0, 0), mat="gold", lit=False, name="arrowhead", sink=.1)
    P.spike((x - 1.1, y, z), [(.8, .95, .95), (.7, .45, .45)], 45, "x", (-1, 0, 0), name="arrow light", sink=.1,
            **(dict(mat="halo", over=None, tint=None) if stage >= 2 else dict(mat="gold", lit=False)))
    for a in (45, -45):
        lo, hi = (0 if a > 0 else -1.45, 0 if a < 0 else 1.45) if bolt else (-1.25, 1.25)
        P.box((nock - 3.6, y + lo, z), (nock - .5, y + hi, z), "feather", ang=a, org=(nock, y, z), axis="x", name="feather", root=y,
              drop=("up", "down", "east", "west"))


def icon_bolt(P, nock, y, z, length):
    """The bolt as the loaded icon shows it: a line of light, dark round it, its head out before the wings."""
    tip = nock - length
    P.box((tip, y - 1.6, z), (nock, y + 1.6, z + .1), "cord", name="shade", tone=0)
    P.mid((tip, y, z), (3.3, 3.3, .3), "cord", ang=45, name="head's shade", tone=0)
    P.box((tip, y - .6, z + 1), (nock, y + .6, z + 1.4), "halo", name="shaft", grow=(0, 1), **LIT)
    P.mid((tip, y, z + 1.3), (2.1, 2.1, .6), "halo", ang=45, name="head", **LIT)
    P.box((tip - 1.7, y - .55, z + 1), (tip, y + .55, z + 1.6), "halo", name="point", grow=(0, 1), **LIT)


# ============================================================================================ the bow

BOW_STATES = ("idle", "pull0", "pull1", "pull2")
ARM = {"idle": (0, -45, -67.5, -22.5), "pull0": (0, -45, -67.5, -22.5), "pull1": (0, -45, -67.5, -45), "pull2": (0, -67.5, -67.5, -45)}
BONE = (1.2, 2.1, 2.1, 1.6)
SIZE = (.9, .95, 1, 1, 1)                                         # of the arm, by stage
# the great feathers, by stage: the arm's piece they grow from, where on it, their lean from it, their length
QUILLS = (((0, .8, 67.5, 3.3), (1, .9, 90, 3.8), (2, .5, 90, 4.2), (3, .4, 45, 4.0)),
          ((0, .9, 67.5, 3.8), (1, .85, 90, 4.4), (1, 1.8, 90, 4.8), (2, .9, 90, 5.0), (3, .3, 45, 4.8), (3, 1.2, 22.5, 4.2)),
          ((0, .9, 67.5, 4.2), (1, .3, 90, 4.9), (1, 1.3, 90, 5.3), (2, .2, 90, 5.7), (2, 1.3, 90, 5.8), (3, .2, 45, 5.4), (3, 1.2, 22.5, 4.9)),
          ((0, .9, 67.5, 4.9), (1, .3, 90, 5.7), (1, 1.3, 90, 6.2), (2, .2, 90, 6.5), (2, 1.3, 90, 6.4), (3, .2, 45, 6.2), (3, 1.2, 22.5, 5.6)),
          ((0, .9, 67.5, 4.9), (1, .3, 90, 5.7), (1, 1.3, 90, 6.2), (2, .2, 90, 6.5), (2, 1.3, 90, 6.4), (3, .2, 45, 6.2), (3, 1.2, 22.5, 5.6)))
COVERTS = ((0, .6, 67.5, 2.0), (1, .6, 90, 2.2), (1, 1.7, 90, 2.3), (2, .7, 90, 2.3), (2, 1.8, 67.5, 2.3), (3, .9, 45, 2.0))
SMALL = ((1, 3, 5), (0, 1, 3, 5), range(6), range(6), range(6))
FEW = ((0, .5, 67.5, 5.2), (1, 1.1, 90, 6.4), (2, .9, 90, 6.8), (3, .9, 45, 6.4))              # for the inventory
LONG = (.62, .8, 1, 1.14, 1.05)


def bow(stage, state, icon=False):
    """I: short wings of pearl on a gold arm, a thin halo. II: the prism between small gold wings, more feathers, their tips glow.
    III: all of them light, the elements' gems on the halo, the string glows. IV: longer feathers, rays before the halo, bands of
    light on the shoulders. V: arcs of a second, outer ring, loose feathers over the wings."""
    P = Parts()
    X = 4.8
    half = Parts()
    # ---- the grip in the waist, the shoulder in its gold rims
    half.box((X - .85, 9.2, 7.15), (X + .85, 11.2, 8.85), "grip", name="grip", drop=("up", "down"))
    half.box((X - 1.25, 10.75, 6.6), (X + 1.15, 11.2, 9.4), "gold", name="band")
    half.box((X - 1.6, 11.1, 6.2), (X + 1.65, 13.35, 9.8), "pearl", name="shoulder", inlay=True)
    half.box((X - 1.8, 13.2, 6.0), (X + 1.8, 13.6, 10.0), "gold", name="cap")
    if stage >= 4:
        half.box((X - 1.68, 11.3, 6.12), (X + 1.73, 11.5, 9.88), "halo", name="lit band", drop=("up", "down"), grow=(0, 1), **LIT)
    # ---- the wing's arm: a gold bone
    ang = ARM["idle" if icon else state]
    segs = list(zip([v * SIZE[stage - 1] for v in BONE], ang))
    pts = S.chain((X + .3, 13.4, 8), segs)
    wide, deep = (1.0, .9, .75, .6), (1.3, 1.15, 1.0, .8)
    for i, (L, a) in enumerate(segs):
        S.bar(half, pts[i], a, -.3, L + .15, wide[i] * .5, wide[i] * .75, deep[i], "gold", f"bone{i}")
    # ---- the great feathers, each behind the next
    for n, (i, at, lean, long) in enumerate([(i, at, lean, long * LONG[stage - 1]) for i, at, lean, long in FEW] if icon else QUILLS[stage - 1]):
        a = segs[i][1]
        p = pts[i] + S.ahead(a, at, .2 + .06 * (n % 2))
        quill(half, p, a + lean - 22.5, long, 2.0 if icon else 1.75, .22 + .07 * (n % 3), n % 4, f"quill{n}", max(stage, 2) if icon else stage)
    # ---- small gold feathers over their roots
    for n in SMALL[stage - 1]:
        i, at, lean, long = COVERTS[n]
        a = segs[i][1]
        S.bar(half, pts[i] + S.ahead(a, at, .1), a + lean, -.2, long, .75, .75, (.68, .74, .87)[n % 3], "covert", f"covert{n}", share=f"covert {S.lies(a + lean)}")
    # ---- V: feathers that have come off float beyond the wing's edge
    if stage == 5:
        for n, (x, y, d, hue) in enumerate(((-12.0, 11.8, 67.5, 2), (-9.8, 17.4, 45, 0)) if icon else ((-7.4, 15.2, 67.5, 2), (-5.2, 20.0, 22.5, 0), (7.4, 20.6, -22.5, 1))):
            drift = 1.9 if x > 0 and state in ("pull1", "pull2") else 0      # out of the way of the drawn wing
            loose(half, (X + x + drift, y, 8), d, 4.4 if icon else 3.4, 2.0 if icon else 1.75, .24, hue, f"loose{n}")
    # ---- the hook for the string
    e = pts[4]
    S.bar(half, e, -90, -.5, 1.55, .35, .45, .6, "gold", "hook")
    # ---- the crest: gold feathers on each side of the prism, up and down
    if stage >= 2:
        side = Parts()
        for d, long, w, z in ((0, 3.05, .5, 9.56), (45, 2.6, .42, 9.42), (-45, 2.6, .42, 9.42)):
            S.bar(side, (X - .02, 8, z), d, .7, long, w, w, .2, "covert", f"crest{d}", share=f"crest{d != 0}")
        half.extend(side)
        half.mirror(side, 2, twin=lambda e: True)
    P.extend(half.named())
    P.mirror(half, 1, twin=lambda e: True)
    # ---- the middle: two slim cheeks, a gold sun with the prism on each
    for s in (1, -1):
        z = 8 + s * 1.3
        P.box((X - 1.0, 6.6, z - .4), (X + .95, 9.4, z + .4), "pearl", name="cheek", trim=("left", "right"), drop=("up", "down"))
        P.mid((X, 8, z + s * .5), (2.0, 2.0, .7), "gold", ang=45, name="sun")
        if stage >= 2:
            P.mid((X, 8, z + s * .75), (1.55, 1.55, .6), "gem", ang=45, name="prism", **LIT)
    # ---- the halo, open where the arrow flies, the elements' gems on it
    c, r = (X, 8, 8), 4.6
    w = (.5, .66, .75, .75, .75)[stage - 1]
    S.ring(P, c, r, w, .45, "halo", "halo", skip=(0, 180, 90, -90), share="halo", **LIT)
    for z in (.62, -.62):                                         # split in two where the arrow flies through it
        S.ring(P, (X, 8, 8 + z), r, w, .2, "halo", f"halo {z}", skip=[v * 22.5 for v in range(-8, 9) if abs(v) != 4], share="split", **LIT)
    if stage >= 3:
        for k, el in zip((45, -45, 135, -135), ELEMENTS):
            P.mid(np.array(c) + S.ahead(k, r + .15), (2.0, 2.0, 1.5) if icon else (1.25, 1.25, 1.35), "gem", ang=45, name=f"gem {el}", element=el, **LIT)
    if stage >= 4:                                                # rays where the arrow leaves
        for k, long in ((67.5, 1.9), (112.5, 1.9), (45, 1.5), (135, 1.5)):
            S.bar(P, np.array(c) + S.ahead(k, r + (.3 if k % 45 else .7)), k, 0, long, .3, .3, .2, "ray", f"ray{k}", share=f"ray {S.lies(k)}", drop=(S.ends(k)[0],), **LIT)
    # ---- V: the outer ring, two arcs of it at the ends of the rays; the string's side stays free
    if stage == 5:
        for k in (45, 67.5, 112.5, 135):
            S.bar(P, (X, 8, 8) + S.ahead(k, 6.7), k + 90, -1.52, 1.52, .3, .3, .3 - .04 * (k % 45 > 0), "halo", f"outer{k}", share=f"outer {S.lies(k + 90)[0]}{k % 45 > 0}", **LIT)
    # ---- the string and the arrow
    ax, ay = e[0] + 1.25, e[1]
    nock = ax if state == "idle" else ax + {"pull0": 2.4, "pull1": 3.0, "pull2": 3.5}[state]
    t = 1.1 if icon else .28
    for k, y in (("u", ay), ("d", 16 - ay)):
        if stage >= 3:
            S.cord(P, (ax, y), (nock, 8), 8, t, "string", "string" + k, share="string", open=True, **LIT)
        if not icon or stage < 3:
            S.cord(P, (ax, y), (nock, 8), 8, t / 2 if stage >= 3 else t * .8, "cord", "thread" + k, share="thread", open=True)
    P.mid((nock, 8, 8), (.7, 1.3, .7), "grip", name="serving", open=True)
    if state != "idle":
        arrow(P, nock, 8, 8, 13.6, stage)
    return P.named()


def bow_display(stage):
    return K.bow_display(K.middle(bow(stage, "idle")), first=(.68, .66, .60, .55, .52)[stage - 1])


# ============================================================================================ the crossbow

CROSSBOW_STATES = ("idle", "pull0", "pull1", "pull2", "arrow")
# each wing's arm from the head out (positive forward, away from the string): loading sweeps it back
SWEEP = {"idle": (45, 0, -22.5, -45), "pull0": (45, 0, -45, -45), "pull1": (22.5, -22.5, -45, -45), "pull2": (22.5, -22.5, -45, -67.5)}
SLACK = {"pull0": 2.6, "pull1": 3.2, "pull2": 3.9}
WING = (1.3, 2.2, 2.2, 1.6)
FANS = (((0, 1.0, 45, 3.4), (1, 1.2, 67.5, 3.9), (2, .9, 67.5, 4.2), (3, .8, 67.5, 3.9)),
        ((0, .9, 45, 3.9), (1, .7, 67.5, 4.5), (1, 1.9, 67.5, 4.9), (2, 1.0, 67.5, 5.0), (3, .5, 67.5, 4.8), (3, 1.4, 45, 4.4)),
        ((0, .9, 45, 4.0), (1, .5, 67.5, 4.9), (1, 1.6, 67.5, 5.4), (2, .5, 67.5, 5.8), (2, 1.6, 67.5, 5.8), (3, .7, 67.5, 5.5), (3, 1.5, 45, 5.0)),
        ((0, .9, 45, 4.4), (1, .5, 67.5, 5.5), (1, 1.6, 67.5, 6.1), (2, .5, 67.5, 6.5), (2, 1.7, 67.5, 6.5), (3, .7, 67.5, 6.2), (3, 1.5, 45, 5.6)),
        ((0, .9, 45, 4.4), (1, .5, 67.5, 5.5), (1, 1.6, 67.5, 6.1), (2, .5, 67.5, 6.5), (2, 1.7, 67.5, 6.5), (3, .7, 67.5, 6.2), (3, 1.5, 45, 5.6)))
OPEN = ((0, .6, 45, 4.2), (1, 1.0, 67.5, 6.0), (2, 1.0, 67.5, 6.6), (3, 1.2, 67.5, 6.2))              # for the inventory
TOP = 8.9                                                         # the height of the string and the bolt


def crossbow(stage, state, icon=False):
    """I: short wings of pearl, a thin seal over the groove. II: the prism in front and as the sight, more feathers, their tips
    glow. III: all of them light, the elements' gems on the seal, small feathers along the stock, the string glows. IV: longer
    feathers, rays round the seal, lines of light on the rails. V: a second, outer ring in pieces, loose feathers before the
    wings."""
    P = Parts()
    half = Parts()                                                # the +Y side; the other is its mirror image
    held = "pull2" if state == "arrow" else state
    # ---- the stock: a slim waist of pearl on a gold keel, a broader hip behind it; gold rails, a line of light in the groove
    P.box((-.4, 6.95, 6.2), (5.2, 9.05, 8.1), "pearl", name="waist", trim=("top", "bottom"))
    P.box((5.1, 6.5, 5.9), (8.6, 9.5, 8.2), "pearl", name="hip", trim=("top", "bottom"), inlay=True)
    P.box((.2, 7.2, 5.5), (8.9, 8.8, 6.3), "gold", name="keel")
    P.box((-1.5, 7.7, 8.05), (4.6, 8.3, 8.25), "string", name="groove", drop=("north", "east", "west", "up", "down"), grow=(0, 1), **LIT)
    half.box((-3.2, 8.45, 7.95), (6.9, 9.15, 8.6), "gold", name="rail", drop=("north",))
    if stage >= 4:
        half.box((-3.0, 8.72, 8.3), (4.5, 8.88, 8.68), "halo", name="lit rail", drop=("north", "east", "west", "up", "down"), grow=(0, 1), **LIT)
    P.box((4.7, 6.3, 5.7), (5.4, 9.7, 8.35), "gold", name="band")
    for n, x in enumerate(((), (3.0, .4), (3.4, 1.7, 0), (3.2, .8), (3.2, .8))[stage - 1]):      # small feathers along its sides
        half.box((x - .3, 8.9, 6.4), (x + 2.1, 9.44 - .07 * n, 7.75), "covert", ang=-22.5, org=(x, 9, 7.1), axis="y", name=f"scale{n}", grow=(0, 1), flat=1, share="scale")
    # ---- the head: pearl between gold rims, a prow of gold with the prism in it
    P.box((-3.7, 5.9, 5.9), (-.3, 10.1, 8.0), "pearl", name="head")
    for x in (-3.95, -.95):
        P.box((x, 5.6, 5.6), (x + .6, 10.4, 7.9), "gold", name="frame", share="frame")
    half.box((-3.6, 9.0, 7.68), (-.6, 10.3, 9.3), "pearl", name="cheek", trim="all")
    P.mid((-4.0, 8, 6.75), (.7, 2.3, 2.3), "gold", ang=45, axis="x", name="sun")
    if stage >= 2:
        P.mid((-4.2, 8, 6.75), (.8, 1.6, 1.6), "gem", ang=45, axis="x", name="prism", **LIT)
    # ---- the wings
    mid = 8.1
    segs = list(zip([v * SIZE[stage - 1] for v in WING], SWEEP[held]))
    pts = S.chain((-2.2, 10.1, mid), segs)
    wide, deep = (1.1, .95, .8, .65), (1.0, .9, .75, .6)
    for i, (L, a) in enumerate(segs):
        S.bar(half, pts[i], a, -.3, L + .15, wide[i] * .5, wide[i] * .75, (mid - deep[i] - .03 - .04 * i, min(mid + deep[i], 8.74 - .06 * i)), "gold", f"bone{i}")
    for n, (i, at, lean, long) in enumerate([(i, at, lean, long * LONG[stage - 1]) for i, at, lean, long in OPEN] if icon else FANS[stage - 1]):
        a = segs[i][1]
        quill(half, pts[i] + S.ahead(a, at, .2 + .06 * (n % 2)), a + lean - 22.5, long, 2.0 if icon else 1.75, .22 + .07 * (n % 3), n % 4, f"quill{n}", max(stage, 2) if icon else stage)
    for n in ((1, 3, 5), (0, 1, 3, 5), range(6), (0, 1, 2, 3, 5), (0, 1, 2, 3, 5))[stage - 1]:
        i, at, lean, long = COVERTS[n]
        a = segs[i][1]
        S.bar(half, pts[i] + S.ahead(a, at, .1), a + lean, -.2, long, .75, .75, .49 + .06 * (n % 3), "covert", f"covert{n}", share=f"covert {S.lies(a + lean)}")
    if stage == 5:                                                # feathers that have come off float before the wings
        for n, (x, y, d, hue) in enumerate(((-12.6, 10.3, 67.5, 2), (-11.4, 15.0, 45, 0)) if icon else ((-10.2, 12.0, 67.5, 2), (-8.8, 20.6, 45, 0))):
            loose(half, (x, y, mid), d, 4.4 if icon else 3.4, 2.0 if icon else 1.75, .24, hue, f"loose{n}")
    e = pts[4]
    S.bar(half, e, -90, -.5, 1.0, .35, .45, (mid - .5, 9.2), "gold", "hook")
    # ---- the lock, the prism on it, the trigger under it
    half.box((4.6, 8.5, 8.3), (6.4, 9.6, 9.35), "gold", name="post")
    P.box((5.9, 7.3, 8.0), (6.7, 8.7, 9.15), "gold", name="lock")
    P.mid((7.7, 8, 8.1), (1.9, 1.9, .7), "gold", ang=45, name="plinth")
    if stage >= 2:
        P.mid((7.7, 8, 8.3), (1.4, 1.4, .8), "gem", ang=45, name="sight", **LIT)
    P.box((6.6, 7.75, 3.7), (7.1, 8.25, 5.7), "gold", ang=-22.5, org=(6.9, 8, 5.6), axis="y", name="trigger")
    P.box((5.2, 7.5, 3.3), (9.3, 8.5, 3.75), "gold", name="guard")
    P.box((5.3, 7.6, 3.6), (5.8, 8.4, 5.8), "gold", name="guard front")
    P.box((8.7, 7.6, 3.6), (9.2, 8.4, 5.9), "gold", name="guard back")
    # ---- the grip and the butt
    back = dict(ang=22.5, org=(11.3, 8, 7.0), axis="y")
    P.box((8.5, 7.05, 5.8), (11.4, 8.95, 7.9), "grip", name="grip", along=0)
    P.box((8.35, 6.35, 5.4), (8.95, 9.65, 8.35), "gold", name="collar")
    P.box((11.0, 6.65, 5.2), (11.6, 9.35, 8.15), "gold", name="collar back", **back)
    P.box((11.5, 6.8, 5.0), (15.0, 9.2, 7.9), "pearl", name="butt", trim=("top", "bottom"), inlay=True, **back)
    P.box((12.6, 7.35, 3.7), (14.9, 8.65, 5.1), "gold", name="toe", **back)
    P.box((14.8, 6.6, 3.5), (15.6, 9.4, 8.15), "gold", name="butt plate", **back)
    P.extend(half.named())
    P.mirror(half, 1, twin=lambda e: True)
    # ---- the seal: a ring of light over the groove, the four elements on it
    c, r = (1.7, 8, 10.45), 3.5 if icon else 3.1
    S.ring(P, c, r, 1.0 if icon else (.5, .66, .75, .75, .75)[stage - 1], .3, "halo", "seal", share="seal", **LIT)
    if stage >= 3:
        for k, el in zip((90, 0, 180, -90), ELEMENTS):
            P.mid(np.array(c) + S.ahead(k, r), (1.9, 1.9, 1.2) if icon else (1.0, 1.0, .95), "gem", ang=0, name=f"gem {el}", element=el, **LIT)
    if stage >= 4:
        for k in (45, 135, -45, -135):
            S.bar(P, np.array(c) + S.ahead(k, r + .2), k, 0, 1.75, .28, .28, .17, "ray", f"ray{k}", share=f"ray {S.lies(k)}", drop=(S.ends(k)[0],), **LIT)
    if stage == 5 and not icon:                                   # the outer ring, four arcs of it before the rays
        S.ring(P, c, 5.15, .5, .24, "halo", "outer", skip=(0, 90, 180, -90), share="outer", **LIT)
    # ---- the string, and the bolt in the groove
    ax, ay = e[0] + .8, e[1]
    nock = ax if state == "idle" else ax + SLACK[held]
    t = 1.1 if icon else .28
    for k, y in (("u", ay), ("d", 16 - ay)):
        if stage >= 3:
            S.cord(P, (ax, y), (nock, 8), TOP, t, "string", "string" + k, share="string", open=True, **LIT)
        if not icon or stage < 3:
            S.cord(P, (ax, y), (nock, 8), TOP, t / 2 if stage >= 3 else t * .8, "cord", "thread" + k, share="thread", open=True)
    P.mid((nock, 8, TOP), (.62, 1.2, .62), "grip", name="serving", open=True)
    if state == "arrow" and icon:
        icon_bolt(P, nock - .2, 8, TOP + .1, 11.9 if stage == 5 else 13.9)
    elif state == "arrow":
        arrow(P, nock - .2, 8, TOP + .06, 9.4, stage, bolt=True)
    return P.named()


def crossbow_display(stage):
    d = K.crossbow_display(K.middle(crossbow(stage, "idle")), first=(.67, .64, .61, .59, .56)[stage - 1], third=.8, low=(2.4, 2.5, 2.7, 2.7, 1.9)[stage - 1])
    last = stage == 5                                                   # flatter, higher and a little farther: its stock shows when loaded
    for side in ("firstperson_righthand", "firstperson_lefthand"):      # its nose up a little: one looks onto the wings and through
        d[side]["rotation"][0] += 7 if last else 14                     # the seal; rolled a little: the wing toward the crosshair is lower
        d[side]["rotation"][1] -= 7 if last else 4
        if last:
            d[side]["translation"] = [round(v + w, 2) for v, w in zip(d[side]["translation"], (.1, 0, -.5))]
    return d


STAGES = (1, 2, 3, 4, 5)
LINE = (90, 66, 24)                                               # round the icons, as on the set's other weapons
KINDS = {
    "bow": dict(states=BOW_STATES, make=bow, display=bow_display, up="y", icons={"": "idle"}, line=LINE, yaw=0, fill=(.86, .93, 1, 1, 1)),
    "crossbow": dict(states=CROSSBOW_STATES, make=crossbow, display=crossbow_display, up="z", icons={"": "idle", "_arrow": "arrow"}, line=LINE, yaw=0, fill=(.86, .93, 1, 1, 1)),
}
