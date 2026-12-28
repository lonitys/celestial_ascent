"""The Void bow and crossbow. The bow is a broken ring of thorns round a rift: at rest there is no string, drawing it makes one
appear. The crossbow is a jaw of void bone: open when it is empty, it closes tooth by tooth as it loads. Plate, shards, cracks
and the void eye are the Void armour's (tools/art/armor/void_armor.py)."""
import numpy as np

import elkit as K
from elkit import Parts
import mats as M
import shapes as S
from armorlib import fbm, hash3, worley
from titan import feather, none
from void_armor import CRACK, HOOD, SHARD, VOIDP

BONE = M.pal("#180c22", "#2a1838", "#40285a", "#553a78", "#6a4890", "#8460ac", "#a07cc6", "#bd9cdc", "#dac4ee")   # the violet of the set's blades, paled


# ============================================================================================ materials

def glassy(c, base, grad=0.30, hi=0.26):
    """The armour's polished void crystal: a sweep from light to dark across the face, a sharp lit rim, one reflection."""
    sx, sy = c.i / max(c.tw - 1, 1), c.j / max(c.th - 1, 1)
    flip = hash3(c.index, M.FACE_ID[c.face], 3, 9)[0] > 0.5
    diag = ((1 - sx if flip else sx) + sy) / 2
    dl, dr, dt, db = M.edist(c)
    v = base + (0.5 - diag) * grad + M.face_tone(c, 0.12, -0.22)
    v += np.where(dt == 0, hi, 0) + np.where((dl == 0) & (dt > 0), hi * 0.5, 0)
    v -= np.where(db == 0, 0.16, 0) + np.where((dr == 0) & (db > 0), 0.09, 0)
    if min(c.tw, c.th) >= 5:
        band = np.abs((c.i + c.j * (-1 if flip else 1)) - (c.tw * 0.35 + (c.th if flip else 0))) < 0.8
        v += np.where(band & (diag < 0.6), 0.14, 0)
    return v + (fbm(c.p, 0.9, 2, 3) - 0.5) * 0.08 - c.ao * 0.45


def plate(c):
    """Void plate, near black, with dull cracks where no light comes out."""
    rgb = M.ramp(VOIDP, glassy(c, c.params.get("base", 0.55), hi=0.34), c, 0.5)
    if c.params.get("cracked"):
        d = rent(c)
        rgb[d < 1.6] = rgb[d < 1.6] * 0.7 + CRACK[0] * 0.16
        rgb[d < 0.6] = CRACK[1] * 0.8
    return rgb, 255, none(c)


def rent(c):
    """How many texels a texel is from the crack that runs along its plate's face, a jagged line with one branch."""
    c = c.raw
    if min(c.tw, c.th) < 5:
        return np.full(c.N, 9.0)
    x, y, w, h = (c.i, c.j, c.tw, c.th) if c.th >= c.tw else (c.j, c.i, c.th, c.tw)
    pick = lambda k, n: hash3(c.params["cracked"], M.FACE_ID[c.face], k, n)[0]
    ys = np.arange(0, h + 5, 5.0)
    xs = np.array([w * (0.5 + 0.4 * (pick(k, 5) - 0.5)) + (w * 0.2 if k % 2 else -w * 0.2) for k in range(len(ys))]).clip(1.2, w - 2.2)
    d = np.abs(x - np.interp(y, ys, xs)) / np.maximum(np.abs(np.interp(y + 0.5, ys, xs) - np.interp(y - 0.5, ys, xs)) * 1.1, 1)      # unbroken where it runs flat
    k = 1 + int(pick(1, 9) * max(len(ys) - 2, 1))                    # where the branch leaves it, and to which side
    side = 1 if xs[k] < w / 2 else -1
    along = (x - xs[k]) * side
    d = np.where((along > 0) & (along < w * 0.45) & (w >= 8), np.minimum(d, np.abs(y - ys[k] - along * 0.8)), d)
    return np.where(y > h * (0.88 + 0.12 * pick(2, 9)), 9.0, d)


def rise(c):
    """How far along its growth a texel is, 0 at the root and 1 at the tip."""
    r = c.raw
    k, sign = r.params.get("grow", (1, 1))
    r0, r1 = r.params.get("rise", (0.0, 1.0))
    q = (r.p[:, k] - r.lo[k]) / max(r.hi[k] - r.lo[k], 1e-6)
    return r0 + (q if sign > 0 else 1 - q) * (r1 - r0)


def across(c):
    """Where a texel lies across a growth, -0.5 to 0.5; 0 on the faces at its ends."""
    r = c.raw
    k = r.params.get("grow", (1, 1))[0]
    nk = int(np.argmax(np.abs(r.n)))
    if nk == k:
        return np.zeros(c.N)
    o = 3 - k - nk
    return (r.p[:, o] - r.lo[o]) / max(r.hi[o] - r.lo[o], 1e-6) - 0.5


def thorn(c):
    """A thorn of void crystal: black at its root, violet toward the tip, one side lit, a ridge of magenta."""
    q, a = rise(c), across(c)
    v = 0.20 + 0.46 * q + np.where(a < 0, 0.14, -0.08) + M.face_tone(c, 0.10, -0.16) - c.ao * 0.35
    v += np.where(M.edist(c)[0] == 0, 0.08, 0) + (fbm(c.p, 0.9, 2, 31) - 0.5) * 0.12
    rgb = M.ramp(SHARD[:9], v, c, 0.5)
    ridge = (np.abs(a) < 0.5 / max(min(c.tw, c.th), 1) + 0.02) & (q > 0.32) & (min(c.tw, c.th) >= 3)
    rgb[ridge] = CRACK[1]
    return rgb, 255, none(c)


def spark(c):
    """A thorn's lit tip."""
    r0, r1 = c.raw.params.get("rise", (0.0, 1.0))
    q = 0.36 + 0.46 * (rise(c) - r0) / max(r1 - r0, 1e-6) + np.where(across(c) < 0, 0.10, -0.06)
    return M.ramp(CRACK, q), 255, ~none(c)


def bone(c):
    """Void bone: pale on its ridges, dark in its pores, darker toward the root of what grows out of it."""
    v = c.params.get("base", 0.52) + M.bevel(c, 0.20, 0.20, 0.08) + M.face_tone(c, 0.12, -0.20) + M.vgrad(c, 0.10) - c.ao * 0.55
    v += (fbm(c.p, 0.7, 2, 21) - 0.5) * 0.22
    f1, f2, _ = worley(c.p, 0.55, seed=17)
    v -= np.where((f1 < 0.16) & (M.emin(c) > 0), 0.22, 0)
    return M.ramp(BONE, v, c, 0.4), 255, none(c)


def tooth(c):
    """A tooth: a dark root, ivory with a violet cast toward the tip, a lit edge."""
    q, a = rise(c), across(c)
    v = 0.26 + 0.60 * q + np.where(a < 0, 0.10, -0.08) + M.face_tone(c, 0.08, -0.16) - c.ao * 0.3
    v += (fbm(c.p, 0.9, 2, 41) - 0.5) * 0.10
    return M.ramp(BONE, v, c, 0.4), 255, none(c)


def cloth(c):
    """The grip: a band of the hood's cloth wound round it, a violet edge on each turn."""
    r = c.raw
    k = r.params.get("along", 1)
    nk = int(np.argmax(np.abs(r.n)))
    if nk == k:
        d = np.full(c.N, 1)
    else:
        x, y = ((r.p[:, i] - r.lo[i]) * K.DENSITY for i in (k, 3 - k - nk))
        d = (np.floor(x + 0.01) + np.floor(y / 3 + 0.01)).astype(int) % 5
    v = 0.52 + np.choose(d, [-0.40, -0.10, 0.10, 0.22, 0.44]) + (M.texel_hash(c, 4) - 0.5) * 0.10 - c.ao * 0.35
    rgb = M.ramp(HOOD, v)
    rgb[(d == 4) & (v > 0.7)] = VOIDP[8]
    return rgb, 255, none(c)


def vein(c):
    """The void that holds the broken pieces together: seen in the gaps between them."""
    v = 0.46 + (fbm(c.p, 0.9, 2, 17) - 0.5) * 0.5 + np.where(np.abs(across(c)) < 0.2, 0.22, -0.06)
    return M.ramp(CRACK, v), 255, ~none(c)


def crack(c):
    """The glowing cracks in a plate, clear around them (a decal). ``rim``: a line of light along its long edges as well."""
    d = rent(c) if c.params.get("cracked") else np.full(c.N, 9.0)
    on = d < 0.6
    rgb = np.tile(CRACK[2], (c.N, 1))
    rgb[on & (fbm(c.p, 0.6, 2, 13) > 0.56)] = CRACK[3]
    if c.params.get("rim"):
        r = c.raw
        side = np.minimum(r.i, r.tw - 1 - r.i) if r.th >= r.tw else np.minimum(r.j, r.th - 1 - r.j)
        edge = side == 0
        rgb[edge] = CRACK[3]
        on = on | edge
    return rgb, np.where(on, 255, 0), on


def eye(c):
    """The void eye: a pupil, a white ring round it, a magenta rim."""
    r = np.maximum(np.abs(c.s - 0.5), np.abs(c.t - 0.5)) * 2
    rgb = M.ramp(CRACK, 0.98 - r * 0.62)
    if min(c.tw, c.th) >= 5:
        rgb[(r > 0.30) & (r < 0.62)] = CRACK[5]
        rgb[r <= 0.30] = (10, 3, 16)
        rgb[(r > 0.84) & (c.t > 0.5)] = CRACK[1]
    return rgb, 255, ~none(c)


def rift(c):
    """The rift: the abyss in its middle, with a few stars in it, a white-hot edge round that, magenta out to its rim. Its form
    is a lens (``lens``: its half height and half width about (x, 8))."""
    r = c.raw
    h, w, x = r.params["lens"]
    y = np.abs(r.p[:, 1] - 8) / h
    half = w * np.clip(1 - y ** 1.6, 0.02, 1)
    wave = (fbm(r.p, 0.8, 2, 5) - 0.5) * 0.5
    q = np.abs(r.p[:, 0] - x) / half if abs(r.n[2]) > 0.5 else np.full(c.N, 0.86)
    q = q + wave * 0.4 + np.where(y > 0.72, 0.35, 0)
    rgb = M.ramp(CRACK, 0.99 - (q - 0.45) * 1.05)
    deep = q < 0.40
    rgb[deep] = SHARD[1]
    rgb[deep & (q > 0.24)] = SHARD[4]
    rgb[deep & (hash3(np.floor(r.p[:, 0] * 4), np.floor(r.p[:, 1] * 4), 1, 7) > 0.93)] = CRACK[4]
    return rgb, 255, ~none(c)


def string(c):
    """The string that comes out of the void: magenta with a pulse of white along it."""
    r = c.raw
    k = r.params.get("grow", (1, 1))[0]
    n = np.floor((r.p[:, k] - 8) * K.DENSITY + 0.01).astype(int) % 10
    v = np.choose(n, [0.95, 0.95, 0.78, 0.78, 0.60, 0.42, 0.42, 0.60, 0.78, 0.78])
    return M.ramp(CRACK, v - (0 if abs(r.n[2]) > 0.5 else 0.12)), 255, ~none(c)


def sinew(c):
    """A string before it glows: twisted, of the thorns' violet."""
    r = c.raw
    k = r.params.get("grow", (1, 1))[0]
    n = np.floor((r.p[:, k] - 8) * K.DENSITY + 0.01).astype(int) % 4
    return M.ramp(SHARD[:9], np.choose(n, [0.72, 0.60, 0.46, 0.60])), 255, none(c)


def shaft(c):
    """The arrow's shaft: a thorn's crystal, near black, one edge of it violet."""
    v = 0.12 + M.bevel(c, 0.42, 0.06) + (fbm(c.p * np.array([0.4, 2, 2]), 1.0, 2, 8) - 0.5) * 0.25 - c.ao * 0.2
    return M.ramp(SHARD[:8], v), 255, none(c)


def fletch(c):
    """The arrow's feathers, cut as every set's: violet, pale at their barbs."""
    grey, a, g = feather(c)
    return M.ramp(SHARD[4:], (np.mean(grey, 1) - 115) / 140), a, g


def dark(c):
    """What stands where a light is not drawn."""
    return M.ramp(VOIDP, 0.55 + M.bevel(c, 0.2, 0.2) - c.ao * 0.3), 255, none(c)


SHADERS = dict(plate=plate, thorn=thorn, spark=spark, bone=bone, tooth=tooth, cloth=cloth, vein=vein, crack=crack, eye=eye, rift=rift,
               string=string, sinew=sinew, dark=dark, shaft=shaft, feather=fletch)
LIT = dict(light=True)


# ============================================================================================ parts both share

def spine(P, p, segs, name, share=None, lit=True):
    """A thorn: ``segs`` = [(length, width, direction)], its last piece ``lit``."""
    mats = ["thorn"] * len(segs)
    if lit:
        mats[-1] = "spark"
    return S.point(P, p, [(l, w, w, d, m) for (l, w, d), m in zip(segs, mats)], name, last=LIT if lit else None, share=share)


def splinter(P, p, deg, length, wide, name, **kw):
    """A thorn's tip that has broken off and floats: a lit body, a thinner point ahead."""
    S.bar(P, p, deg, 0, length * .62, wide / 2, wide / 2, wide / 2, "spark", name, rise=(0, .6), **LIT, **kw)
    S.bar(P, p, deg, length * .56, length, wide * .27, wide * .27, wide * .27, "spark", name + " tip", rise=(.6, 1), drop=(S.ends(deg)[0],), **LIT, **kw)


def arrow(P, nock, y, z, length, stage, thin=.6, bolt=False):
    """An arrow flying to -X: a dark shaft, a head of void crystal with a lit point, two crossed feathers, violet."""
    x, h = nock - length, thin / 2
    P.box((x, y - h, z - h), (nock + .1, y + h, z + h), "shaft", name="shaft", drop=("west",))
    P.mid((nock - .25, y, z), (.6, thin + .2, thin + .2), "dark", name="nock")
    P.mid((x + .1, y, z), (.9, thin + .3, thin + .3), "dark", name="ferrule")
    P.spike((x - .2, y, z), [(.9, 1.35, 1.35), (.8, .85, .85)], 45, "x", (-1, 0, 0), mat="thorn", lit=False, name="arrowhead", sink=.1)
    P.spike((x - 1.9, y, z), [(.7, .45, .45)], 45, "x", (-1, 0, 0), name="arrow point", sink=.1,
            **(dict(mat="spark", over=None, tint=None) if stage >= 2 else dict(mat="thorn", lit=False)))
    for a in (45, -45):
        lo, hi = (0 if a > 0 else -1.45, 0 if a < 0 else 1.45) if bolt else (-1.25, 1.25)
        P.box((nock - 3.6, y + lo, z), (nock - .5, y + hi, z), "feather", ang=a, org=(nock, y, z), axis="x", name="feather", root=y,
              drop=("up", "down", "east", "west"))


def icon_bolt(P, nock, y, z, length, stage):
    """The bolt as the loaded icon shows it: a black line on the pale stock, its head bright in the middle of the mouth."""
    tip, head = nock - length, dict(mat="spark", **LIT) if stage >= 2 else dict(mat="tooth", base=.9)
    P.box((tip, y - .8, z), (nock, y + .8, z + .4), "shaft", name="shaft")
    P.mid((tip, y, z + .3), (2.1, 2.1, .6), ang=45, name="head", rise=(.8, 1), **head)
    P.box((tip - 1.7, y - .55, z), (tip, y + .55, z + .6), name="point", rise=(.8, 1), **head)
    for s in (1, -1):
        P.box((nock - 2.6, min(y, y + s * 1.9), z + .1), (nock - .2, max(y, y + s * 1.9), z + .3), "thorn", name="feather", rise=(.8, 1))


# ============================================================================================ the bow

BOW_STATES = ("idle", "pull0", "pull1", "pull2")
# the ring's upper half from the grip on: (length, direction) of each piece, by state; drawn, it closes further
RING = {"idle": (-22.5, -45, -67.5, -90), "pull0": (-22.5, -45, -67.5, -90), "pull1": (-22.5, -45, -67.5, -112.5),
        "pull2": (-45, -45, -67.5, -112.5)}
SPAN = (3.7, 3.1, 2.5, 1.9)
SIZE = (.94, .97, 1, 1, 1)                                        # of the ring and its plates, by stage
# the thorns on the ring's back: the piece they grow from, where on it, how big, their lean from it
THORNS = (((0, 1.4, .7, 67.5), (1, 1.2, .95, 67.5), (2, 1.0, .75, 67.5)),
          ((0, 1.1, .85, 67.5), (1, 1.0, 1.1, 67.5), (2, .9, .9, 67.5), (3, .8, .55, 67.5)),
          ((0, .7, 1.1, 67.5), (1, .8, 1.3, 67.5), (1, 2.3, .65, 45), (2, .7, 1.05, 67.5), (2, 1.9, .6, 45), (3, .8, .7, 67.5)),
          ((0, .9, 1.3, 67.5), (1, .7, 1.65, 67.5), (1, 2.25, .72, 45), (2, .8, 1.4, 67.5), (3, .5, 1.0, 67.5), (3, 1.5, .65, 45)),
          ((0, .9, 1.35, 67.5), (1, .7, 1.7, 67.5), (1, 2.25, .74, 45), (2, .8, 1.45, 67.5), (3, .5, 1.05, 67.5), (3, 1.5, .7, 45)))
STUBS = (((1, .8, 1.05, 67.5), (2, .9, .8, 67.5)), ((0, 1.2, .7, 67.5), (1, 1.1, 1.0, 67.5), (2, 1.2, .8, 67.5)),       # for the inventory
         ((0, .9, 1.2, 67.5), (1, 1.1, 1.3, 67.5), (2, 1.3, 1.2, 67.5)), ((0, .7, 1.45, 67.5), (1, 1.0, 1.75, 67.5), (2, 1.2, 1.55, 67.5)),
         ((0, .7, 1.45, 67.5), (1, 1.0, 1.75, 67.5), (2, 1.2, 1.55, 67.5)))
# the rift's nested lenses: (half height, share of its width, half depth); its half width at rest
RIFT = (((4.2, .40, .12), (2.9, .75, .20), (1.4, 1.0, .27)), ((5.0, .30, .12), (3.8, .65, .20), (2.1, 1.0, .27)),
        ((5.6, .22, .12), (4.4, .55, .20), (3.0, .85, .26), (1.5, 1.0, .36)), ((6.0, .22, .12), (4.9, .55, .20), (3.4, .85, .26), (1.7, 1.0, .36)),
        ((6.2, .22, .12), (5.1, .55, .20), (3.6, .85, .26), (1.8, 1.0, .36)))
WIDE = (.75, 1.0, 1.25, 1.45, 1.6)


def bow(stage, state, icon=False):
    """I: the bare ring, dull, short thorns, a thin rift. II: the eye opens, the cracks beside it glow and the thorns have short
    lit tips. III: light in all the cracks and gaps, long lit tips, a second row of thorns. IV: great thorns, forked claws, edges of light, a wider rift. V: the thorns' tips have
    broken loose, and the ring's missing pieces float in its gap; drawing the bow drives them apart."""
    P = Parts()
    X = 4.8                                                       # the grip's middle
    half = Parts()                                                # the upper half; the lower is its mirror image
    tips = 1.5 if stage >= 3 else .7                              # how long the thorns' lit tips are
    half.box((X - 1.0, 9.3, 7.0), (X + 1.0, 11.0, 9.0), "cloth", name="grip", drop=("up", "down"))
    half.box((X - 1.45, 9.0, 6.35), (X + 1.35, 9.5, 9.65), "plate", name="lintel", base=.6)
    # ---- the ring: broken plates on a line of void
    size = SIZE[stage - 1]
    ang = RING[state]
    segs = list(zip([v * size * (1.15 if icon else 1) for v in SPAN], ang))
    pts = S.chain((X, 10.7, 8), segs)
    wide, deep = (1.3, 1.1, 1.0, .85) if icon else (1.45, 1.3, 1.1, .85), (1.65, 1.5, 1.25, .95)     # half the plates' width in the plane, and their half thickness
    wide, deep = [[v * size for v in w] for w in (wide, deep)]
    for i, (L, a) in enumerate(segs):
        el = S.bar(half, pts[i], a, .2 if i else -.5, L * .60, wide[i], wide[i] * .85, deep[i], "plate", f"plate{i}", cracked=i + 1 if i < 3 else 0, base=.80 if icon else .55)
        S.bar(half, pts[i], a, L * .5, L - .1, wide[i] * .66 if i < 3 else .70, wide[i] * .55 if i < 3 else .62, deep[i] * (.62 if i == 1 else .66), "plate", f"neck{i}", base=.68 if icon else .42)
        lit = i < (0, 1, 4, 4, 4)[stage - 1]
        S.bar(half, pts[i], a, -.35, L + .35, .42, .42, deep[i] * .42, "vein" if lit else "dark", f"vein{i}", drop=S.ends(a)[:2], **(LIT if lit else {}))
        if i < (0, 1, 3, 4, 4)[stage - 1]:
            half.decal(el, ("north", "south", S.ends(a)[2], S.ends(a)[3]), "crack", rim=stage >= 4, **LIT)
    # ---- thorns along the ring's back: thick at the root, needles at the end, great and small by turns, raked toward the tips
    #      (for the inventory fewer and thicker)
    fat = 1.5 if icon else 1.0
    for i, at, big, lean in (STUBS if icon else THORNS)[stage - 1]:
        L, a = segs[i]
        p = pts[i] + S.ahead(a, at, wide[i] * (.85 if at < L * .6 else .6) - .1)
        parts = [(1.3 * big, 1.5 * min(big, 1.4), a + lean), (1.5 * big, .95 * min(big, 1.4) * fat, a + lean - 22.5), (tips * big, .42 * big * fat * fat, a + lean - 22.5)]
        if stage == 1:
            S.point(half, p, [(l * 1.1, w, w, d, "thorn") for l, w, d in parts[:2]], f"thorn{i}{int(at)}")
        elif stage == 5 and big > 1.2:                              # its tip has come off and floats before it
            end = spine(half, p, parts[:2], f"thorn{i}{int(at)}", lit=False)
            splinter(half, end + S.ahead(a + lean - 22.5, .7), a + lean - 22.5, 1.5 * big, .62 * big * fat, f"loose{i}")
        else:
            spine(half, p, parts, f"thorn{i}{int(at)}", share="small" if big < 1 and stage >= 4 else None)
    # ---- the claw at the end
    L, a = segs[3]
    k = (.8, .9, 1, 1.15, 1.15)[stage - 1]
    claw = [(.9 * k, 1.15 * k, a), (1.4 * k, .75 * k * fat, a - 22.5), (tips * k, .36 * k * fat * fat, a - 45)]
    if stage == 1:
        S.point(half, pts[4], [(l, w, w, d, "thorn") for l, w, d in claw[:2]], "claw")
    else:
        spine(half, pts[4], claw, "claw")
    if stage >= 4:
        spine(half, pts[4] + S.ahead(a, -.2, .3), [(1.3, 1.12 * fat, a + 22.5), (1.4, .42 * fat, a + 45)], "fork")
    # ---- V: what is missing of the ring floats where it was; the draw drives it outward
    if stage == 5:
        far = {"idle": 0, "pull0": 1.0, "pull1": 1.6, "pull2": 2.1}[state]
        for i, (x, y, d, L) in enumerate(((15.5, 15.6, -135, 2.7), (17.7, 12.3, -157.5, 2.1))):
            q = np.array([x + far * .3, y + far * (1.4 - .1 * i), 8])
            el = S.bar(half, q, d, -L / 2, L / 2, 1.05 - .15 * i, .95 - .15 * i, .85 - .15 * i, "plate", f"shard{i}", cracked=0 if i else 11, base=.80 if icon else .6)
            half.decal(el, ("north", "south", S.ends(d)[2], S.ends(d)[3]), "crack", rim=True, **LIT)
    P.extend(half.named())
    P.mirror(half, 1, twin=lambda e: True)
    # ---- the middle: two cheeks, the void eye on each
    for s in (1, -1):
        z = 8 + s * 1.45
        P.box((X - 1.25, 6.9, z - .4), (X + 1.15, 9.1, z + .4), "plate", name="cheek", drop=("up", "down"))
        P.mid((X, 8, z + s * .35), (2.1, 2.1, .5), "dark", ang=45, name="socket")
        if stage >= 2:
            P.mid((X, 8, z + s * .55), (1.6, 1.6, .5), "eye", ang=45, name="eye", **LIT)
    # ---- the rift in the ring
    rx = X + (5.7 if icon else 3.4)
    w = WIDE[stage - 1] * {"idle": (1.2, .95, 1.16, 1.25, 1.3)[stage - 1] if icon else 1, "pull0": 1, "pull1": 1.18, "pull2": 1.36}[state]
    form = "" if state in ("idle", "pull0") else state
    lenses = RIFT[stage - 1]
    for i, (y, x, d) in enumerate(lenses):
        P.mid((rx, 8, 8), (2 * x * w, 2 * y, 2 * d), "rift", name=f"rift{i} {form}", lens=(lenses[0][0] + .4, w, rx), **LIT)
    if stage == 5:                                                # sparks above and below it
        for s in (1, -1):
            P.mid((rx, 8 + s * 7.0, 8), (.8, .8, .42), "spark", ang=45, name="mote", grow=(0, 1), **LIT)
    # ---- the string and the arrow
    tip = pts[3] + S.ahead(segs[3][1], .5, -.6)
    if state != "idle":
        nock = tip[0] + {"pull0": 1.9, "pull1": 2.7, "pull2": 3.4}[state]
        for k, y in (("u", tip[1]), ("d", 16 - tip[1])):
            S.cord(P, (tip[0], y), (nock, 8), 8, .3, "string", "string" + k, share="string", open=True, **LIT)
            S.cord(P, (tip[0], y), (nock, 8), 8, .15, "dark", "thread" + k, share="thread", open=True)
        P.mid((nock, 8, 8), (.7, 1.3, .7), "cloth", name="serving", open=True)
        arrow(P, nock, 8, 8, 14.4, stage)
    return P.named()


def bow_display(stage):
    return K.bow_display(K.middle(bow(stage, "idle")), first=(.68, .66, .62, .55, .52)[stage - 1])


# ============================================================================================ the crossbow

CROSSBOW_STATES = ("idle", "pull0", "pull1", "pull2", "arrow")
# the jaw's upper half from its hinge on: directions (0 straight out, 90 where the bolt flies), and how many of its teeth have
# closed over the groove
JAW = {"idle": (22.5, 45, 67.5, 90, 112.5), "pull0": (22.5, 45, 67.5, 112.5, 135), "pull1": (45, 67.5, 67.5, 112.5, 135),
       "pull2": (67.5, 67.5, 90, 112.5, 135)}
SHUT = {"idle": 0, "pull0": 1, "pull1": 3, "pull2": 4}
NOCK = {"pull0": -1.2, "pull1": 1.9, "pull2": 4.7}
REACH = (2.3, 2.4, 2.3, 2.0, 1.4)
TOP = 8.9                                                         # the height of the string and the bolt
# the teeth: the jaw's piece they stand on, where on it, their length; by stage, how many of them there are
TEETH = ((1, .6, 3.4), (2, .5, 3.3), (2, 1.85, 2.7), (3, 1.4, 1.9))
SOME = ((0, 2), (0, 1, 3), (0, 1, 2, 3), (0, 1, 2, 3), (0, 1, 2, 3))
SPURS = ((), ((1, 1.2, .9),), ((0, 1.4, 1.0), (1, 1.2, 1.15), (2, 1.2, .9)), ((0, 1.5, 1.35), (1, 1.4, 1.65)), ((0, 1.5, 1.35), (1, 1.4, 1.65)))


def crossbow(stage, state, icon=False):
    """I: a bare jaw with two teeth a side, blind, a string of sinew. II: its eyes open, the cracks and the teeth's tips glow,
    more teeth, a spur. III: ribs of bone, burning brows, spurs along the jaw, the string glows. IV: great spurs, a second
    fang on each side, horns on the brow, edges of light. V: the spurs' tips have broken loose, splinters of its shell float beside
    it."""
    P = Parts()
    half = Parts()                                                # the +Y side; the other is its mirror image
    held = "pull2" if state == "arrow" else state
    lit = LIT if stage >= 2 else {}
    glow = "spark" if stage >= 2 else "tooth"
    # ---- the stock: void plate on a keel, ribs of bone round it, bone rails, the groove a line of void
    beam = P.box((-.6, 6.6, 6.1), (8.6, 9.4, 8.1), "plate", name="beam", cracked=5)
    if stage >= 2:
        P.decal(beam, ("up", "down"), "crack", **LIT)
    P.box((.2, 7.3, 5.4), (8.9, 8.7, 6.2), "dark", name="keel")
    P.box((-1.5, 7.7, 8.05), (4.9, 8.3, 8.25), "vein", name="groove", drop=("north", "east", "west", "up", "down"), grow=(0, 1), **LIT)
    half.box((-1.0, 8.5, 7.95), (6.9, 9.15, 8.6), "bone", name="rail", drop=("north",))
    for i, x in enumerate(((2.7,), (.7, 4.7), (.7, 2.7, 4.7), (4.7,), (4.7,))[stage - 1]):
        P.box((x, 6.25, 5.75), (x + .75, 9.75, 8.3), "bone", name=f"rib{i}", share="rib")
    # ---- the head: a skull, two burning eyes on its brow, the jaw hinged at its sides
    P.box((-4.0, 6.1, 5.9), (-.3, 9.9, 8.05), "plate", name="skull", base=.6)
    half.box((-3.7, 8.7, 7.9), (-.7, 10.15, 8.65), "bone", name="brow")
    if stage >= 3:
        S.bar(half, (-2.5, 9.4, 8.7), 67.5, -.95, .95, .3, .3, .14, "spark", "glare", rise=(0, 1), **LIT)
    if stage >= 4:                                                # horns on it, back and out
        spine(half, (-1.1, 9.9, 7.9), [(1.6, 1.1, -22.5), (1.8, .5, -45)], "horn", share="horn")
    P.mid((-4.0, 8, 7.0), (.6, 1.9, 1.9), "dark", ang=45, axis="x", name="socket")
    if stage >= 2:
        P.mid((-4.2, 8, 7.0), (.6, 1.4, 1.4), "eye", ang=45, axis="x", name="maw", **LIT)
    # ---- the jaw: bone within, void plate over its back, a line of void between the pieces
    #      (all of it below the string, which runs over it when it is drawn)
    mid, ang, fat = 7.55, JAW[held], 1.35 if icon else 1.0
    segs = list(zip([v * (.94, .97, 1, 1, 1)[stage - 1] for v in REACH], ang))
    pts = S.chain((-2.1, 10.9, mid), segs)
    half.mid((-1.9, 10.8, mid), (1.8, 1.8, 2.1), "bone", ang=45, name="hinge", base=.44)
    gum, shell, deep = (1.0, .95, .85, .7, .5), (1.1, 1.0, .85, .65, .45), (1.35, 1.25, 1.1, .9, .65)
    level = lambda i, k: (mid - deep[i] * k, mid + min(deep[i], 1.13 - .06 * i) * k)
    for i, (L, a) in enumerate(segs):
        S.bar(half, pts[i], a, .15, L - .05, gum[i], .1, level(i, .86), "bone", f"gum{i}", base=.66 if icon else .52, drop=(S.ends(a)[3],))
        el = S.bar(half, pts[i], a, -.05, L - .2, .15, shell[i], level(i, 1), "plate", f"shell{i}", cracked=i + 1 if i < 3 else 0, base=.75 if icon else .55)
        if stage >= 4 and i < 3:                                  # edges of light on its back
            half.decal(el, ("south", S.ends(a)[3]), "crack", rim=True, **LIT)
    # ---- teeth: open they lie along the jaw, shut they stand across the groove
    for i in SOME[stage - 1]:
        n, at, long = TEETH[i]
        a = segs[n][1]
        lean = a + (90 if i < SHUT[held] else 22.5)
        p = pts[n] + S.ahead(a, at, gum[n] - .15) + np.array([0, 0, .28])
        if icon and (i in (0, 3) or state == "arrow"):
            continue
        thick = ((1.52, .86, .44), (1.12, .80, .38), (1.05, .68, .32), (.92, .62, .26))[i]       # none as deep as the jaw's own pieces
        parts = [(long * .35, 1.2, thick[0], lean, "tooth"), (long * .35, .85, thick[1], lean, "tooth"), (long * .3, .42 * fat, thick[2], lean, glow)]
        S.point(half, p, parts if i < 3 or stage < 4 else parts[1:], f"tooth{i}", last=lit, share="tooth" if i < 3 or stage < 4 else "last tooth")
    a = segs[4][1]
    S.point(half, pts[5], [(1.0, .8 * fat, .8, a, "tooth"), (.9, .6 * fat, .6, a + 22.5, "tooth"), (.8, .32 * fat * fat, .32, a + 22.5, glow)], "fang", last=lit)
    if stage >= 4:
        S.point(half, pts[4] + S.ahead(a, .5, -.3), [(1.1, .75 * fat, .75, a - 22.5, "tooth"), (1.4, .38 * fat, .38, a - 22.5, "spark")], "second fang", last=LIT, share="second fang")
    # ---- spurs on the jaw's back
    for n, at, big in SPURS[stage - 1][:2 if icon else 3]:
        a = segs[n][1]
        p = pts[n] + S.ahead(a, at, -shell[n] + .1)
        thick = min(big, 1.3)
        parts = [(1.1 * big, 1.25 * thick, a - 67.5), (1.2 * big, .8 * thick * fat, a - 45), (1.1 * big, .4 * big * fat * fat, a - 45)]
        if stage == 5 and big > 1.22:
            end = spine(half, p, parts[:2], f"spur{n}", lit=False)
            splinter(half, end + S.ahead(a - 45, .6), a - 45, 1.4 * big, .62 * big * fat, f"loose{n}", share="loose")
        else:
            spine(half, p, parts, f"spur{n}", share="spur")
    # ---- V: splinters of its shell float off the jaw's outer half
    if stage == 5:
        for i, (n, at, far, L) in enumerate(((3, .6, 2.6, 2.4), (4, 1.0, 2.3, 1.9))[:1 if icon else 2]):
            a = segs[n][1]
            q = pts[n] + S.ahead(a, at, -far)
            el = S.bar(half, q, a, -L / 2, L / 2, .45, .6 - .1 * i, .7 - .12 * i, "plate", f"shard{i}", base=.8 if icon else .6, share="shard")
            half.decal(el, ("north", "south", S.ends(a)[2], S.ends(a)[3]), "crack", rim=True, **LIT)
    # ---- the lock: two claws of bone that hold the string, the void eye behind them; the trigger under it
    half.box((4.9, 8.6, 8.3), (6.5, 9.6, 9.4), "bone", name="claw", base=.6)
    P.box((5.9, 7.3, 8.0), (6.7, 8.7, 9.1), "dark", name="lock")
    P.mid((7.7, 8, 8.1), (1.9, 1.9, .7), "dark", ang=45, name="plinth")
    if stage >= 2:
        P.mid((7.7, 8, 8.3), (1.45, 1.45, .7), "eye", ang=45, name="sight", **LIT)
    P.box((6.6, 7.75, 3.7), (7.1, 8.25, 5.7), "bone", ang=-22.5, org=(6.9, 8, 5.6), axis="y", name="trigger")
    P.box((5.2, 7.5, 3.3), (9.3, 8.5, 3.75), "dark", name="guard")
    P.box((5.3, 7.6, 3.6), (5.8, 8.4, 5.6), "dark", name="guard front")
    P.box((8.7, 7.6, 3.6), (9.2, 8.4, 5.9), "dark", name="guard back")
    # ---- the grip and the butt
    back = dict(ang=22.5, org=(11.3, 8, 7.0), axis="y")
    P.box((8.5, 6.9, 5.7), (11.4, 9.1, 7.9), "cloth", name="grip", along=0)
    P.box((8.35, 6.5, 5.3), (8.95, 9.5, 8.25), "bone", name="collar")
    P.box((11.0, 6.65, 5.2), (11.6, 9.35, 8.15), "bone", name="collar back", **back)
    butt = P.box((11.5, 6.8, 5.0), (15.0, 9.2, 7.9), "plate", name="butt", cracked=7, **back)
    if stage >= 2:
        P.decal(butt, ("up", "down", "south"), "crack", rim=stage >= 4, **LIT)
        P.box((12.6, 7.35, 3.7), (14.9, 8.65, 5.1), "dark", name="toe", **back)
    P.box((14.8, 6.55, 3.4), (15.6, 9.45, 8.2), "bone", name="butt plate", **back)
    P.extend(half.named())
    P.mirror(half, 1, twin=lambda e: True)
    # ---- the string, and the bolt in the groove (the loaded icon goes without: mouth and bolt are what it shows)
    at = pts[2] + S.ahead(segs[1][1], -.2, .3)
    t = .9 if icon else .3
    half = Parts()
    if not icon:                                                  # the hook it hangs on
        S.bar(half, pts[2], segs[1][1], -.6, .2, .62, -.02, (8.2, 9.25), "bone", "hook")
        P.extend(half)
        P.mirror(half, 1, twin=lambda e: True)
    nock = at[0] if state == "idle" else NOCK[held]
    for k, y in (("u", at[1]), ("d", 16 - at[1])) if not (icon and state == "arrow") else ():
        if stage >= 3:
            S.cord(P, (at[0], y), (nock, 8), TOP, t, "string", "string" + k, share="string", open=True, **LIT)
        if not icon or stage < 3:
            S.cord(P, (at[0], y), (nock, 8), TOP, t / 2 if stage >= 3 else t * .9, "dark" if stage >= 3 else "sinew", "thread" + k, share="thread", open=True)
    P.mid((nock, 8, TOP), (.62, 1.2, .62), "cloth", name="serving", open=True)
    if state == "arrow" and icon:
        icon_bolt(P, nock - .2, 8, TOP + 1.1, 11.0, stage)
    elif state == "arrow":
        arrow(P, nock - .2, 8, TOP + .06, 9.0, stage, bolt=True)
    return P.named()


def crossbow_display(stage):
    d = K.crossbow_display(K.middle(crossbow(stage, "idle")), first=(.68, .68, .64, .62, .60)[stage - 1], third=.8, low=(2.9, 3.0, 2.7, 2.6, 2.8)[stage - 1])
    for side in ("firstperson_righthand", "firstperson_lefthand"):      # its nose up: one looks into the closing jaw
        d[side]["rotation"][0] += 16
    return d


STAGES = (1, 2, 3, 4, 5)
LINE = (6, 3, 9)                                                  # round the icons, as on the set's other weapons
KINDS = {
    "bow": dict(states=BOW_STATES, make=bow, display=bow_display, up="y", icons={"": "idle"}, line=LINE, yaw=0, fill=(.86, .93, 1, 1, 1)),
    "crossbow": dict(states=CROSSBOW_STATES, make=crossbow, display=crossbow_display, up="z", icons={"": "idle", "_arrow": "arrow"}, line=LINE, yaw=0, fill=(.86, .93, 1, 1, 1)),
}
