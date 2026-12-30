"""The Void sword, battleaxe and multitool. The sword is one blade torn in two, its halves held together by the rift between them;
the battleaxe is a jaw of void bone, its teeth the edge; the multitool's fangs and hooks grow out of a ring round a rift. Plate, bone,
thorns, cloth, cracks and the eye are the bow's and the crossbow's (void.py)."""
import numpy as np

import elkit as K
from elkit import Parts
import armorlib as al
import mats as M
import shapes as S
from armorlib import fbm, hash3
from titan import none
from titan_melee import outward
import void as V
from void import BONE, CRACK, LINE, LIT, SHARD, spine, splinter


# ============================================================================================ materials

def crystal(c):
    """A cutting edge of void crystal: near black at its root, violet outward, chipped into slanting facets."""
    c = c.raw
    k, _ = c.params["grow"]
    q, d = outward(c)
    if int(np.argmax(np.abs(c.n))) == k:
        return np.tile(SHARD[8], (c.N, 1)), 255, none(c)
    a = 1 - k if abs(c.n[2]) > .5 else 2
    v = .30 + .55 * q + (hash3(np.floor((c.p[:, a] + .8 * c.p[:, k]) / .9), 0, c.index, 5) - .5) * .24 - c.ao * .2
    rgb = M.ramp(SHARD[:10], v)
    line = c.params.get("line", 1)
    rgb[d < line] = SHARD[10]
    return rgb, 255, none(c)


def keen(c):
    """The light along a cutting edge, ``line`` texels wide (a decal's: clear where there is none)."""
    c = c.raw
    k, _ = c.params["grow"]
    if int(np.argmax(np.abs(c.n))) == k:
        return np.tile(CRACK[3], (c.N, 1)), 255, ~none(c)
    on = outward(c)[1] < c.params.get("line", 1)
    return np.tile(CRACK[4], (c.N, 1)), np.where(on, 255, 0), on


def rim(c):
    """The light of the void where something has broken off."""
    return M.ramp(CRACK, .62 + (fbm(c.p, .9, 2, 17) - .5) * .5), 255, ~none(c)


def ivory(c):
    """A tooth that cuts: dark at its root, pale at its edge, a line of light in the grain."""
    c = c.raw
    q, d = outward(c)
    k, _ = c.params["grow"]
    v = .24 + .56 * q + M.face_tone(c, .06, -.12) - c.ao * .3 + (fbm(c.p * np.array([1.6, .5, 1]), .9, 2, 41) - .5) * .22
    rgb = M.ramp(BONE, v)
    if int(np.argmax(np.abs(c.n))) == k:
        rgb[:] = BONE[8]
    elif abs(c.n[2]) > .5:
        rgb[d < c.params.get("line", 1)] = BONE[8]
    return rgb, 255, none(c)


def abyss(c):
    """The bow's rift about any point: ``at`` is its middle's height."""
    r = al.Ctx()
    r.__dict__.update(c.raw.__dict__)
    r.p = r.p - np.array([0, c.params["at"] - 8, 0])
    r.raw = r
    return V.rift(r)


def tear(c):
    """The rift between two halves: white-hot along its middle, magenta at its sides, brighter toward ``rise``'s end. ``deep``: it has
    opened, one sees the abyss in it. ``dull``: how bright it is while it has only begun to glow."""
    a = np.abs(V.across(c))
    v = .30 + .16 * V.rise(c) + np.select([a < .13, a < .3], [.46, .16], -.06) + (fbm(c.p, .9, 2, 17) - .5) * .30
    if c.params.get("dull"):
        v = v * c.params["dull"]
    rgb = M.ramp(CRACK, v)
    if c.params.get("deep"):
        rgb[a < .13] = SHARD[1]
        rgb[(a >= .13) & (a < .26)] = CRACK[5]
    return rgb, 255, ~none(c)


def toward(c):
    """How near a texel of a square is to the corner ``tip`` (its signs in x and y): 0 at the far one, 1 at it."""
    r = c.raw
    q = (r.p - r.lo) / np.maximum(r.hi - r.lo, 1e-6)
    x, y = (q[:, i] if s > 0 else 1 - q[:, i] for i, s in enumerate(r.params["tip"]))
    return (x + y) / 2


def cusp(c):
    """A tooth of the edge, a square on its corner: dark where it comes out of the bone, pale at its point."""
    v = -.10 + 1.05 * toward(c) + M.face_tone(c, .06, -.12) + (fbm(c.p, .9, 2, 41) - .5) * .14
    return M.ramp(BONE, v), 255, none(c)


def bite(c):
    """The same tooth alight, white-hot at its point; its root is left to the bone under it."""
    q = toward(c)
    on = q > .42
    return M.ramp(CRACK, (q - .42) * 1.7 + (M.texel_hash(c, 5) - .5) * .10), np.where(on, 255, 0), on


SHADERS = dict(V.SHADERS, crystal=crystal, ivory=ivory, abyss=abyss, tear=tear, keen=keen, rim=rim, cusp=cusp, bite=bite)


# ============================================================================================ parts

def haft(P, bottom, grip, top, w=.7, stage=3):
    """A haft at x = z = 8: a rod of plate, cloth where the hands are, rings of bone at its ends, a thorn out of its foot; from IV on
    an eye in the foot."""
    X = Z = 8.0
    P.box((X - w, grip - .3, Z - w), (X + w, top, Z + w), "plate", name="haft", alike=True, cracked=3)
    P.box((X - w - .1, bottom + 1.2, Z - w - .1), (X + w + .1, grip, Z + w + .1), "cloth", name="grip", drop=("up", "down"), alike=True)
    for i, y in enumerate((bottom + .7, grip - .2)):
        P.box((X - w - .4, y, Z - w - .4), (X + w + .4, y + .75, Z + w + .4), "bone", name=f"haft ring{i}", share="haft ring", alike=True)
    if stage >= 4:
        P.mid((X, bottom + .3, Z), (1.7, 1.7, 1.74), "plate", ang=45, name="foot stone")
        eye(P, bottom + .3, .74, 1.05, stage)
    tail(P, bottom + (.8 if stage < 4 else -.3), stage)


def tail(P, y, stage):
    """The thorn out of a foot: its tip alight from II on, loose at V."""
    horn(P, (8, y, 8), [(.9, 1.3, 180), ((.8, .9, 1.2, 1.3, 1.3)[stage - 1], .7, 180)], "foot", stage)


def horn(P, p, segs, name, stage, gap=.6, big=None):
    """A thorn that grows with its weapon: dull at I, its last piece alight from II on; at V that piece has broken off and floats."""
    if stage < 5:
        return spine(P, p, segs, name, lit=stage >= 2)
    p = spine(P, p, segs[:-1], name, lit=False)
    L, w, d = segs[-1]
    splinter(P, p + S.ahead(d, gap), d, L * 1.15, big or max(w * 1.35, .62), name + " loose")


def eye(P, y, z, r, stage):
    """The void eye in its socket, on both broad sides at ``z`` from the middle."""
    for s in (1, -1):
        P.mid((8, y, 8 + s * z), (1.38 * r, 1.38 * r, .5), "dark", ang=45, name="socket")
        if stage >= 2:
            P.mid((8, y, 8 + s * (z + .22)), (r, r, .5), "eye", ang=45, name="eye", **LIT)


# ============================================================================================ the sword

def sword(stage, state, icon=False):
    """I: the halves lie close, a dull line between them, edges of bone, no eye. II: the eye, the rift glows, the thorns' tips too. III: the
    edges are crystal, barbs under the guard. IV: light along the edges and in the cracks, thorns at the rift's bends, a second pair on
    the guard, an eye in the pommel. V: the rift has opened and one sees the abyss in it; edges, point and thorns have broken off and
    float.
    ``icon``: one great bend instead of three small ones, a narrow blade, the guard's thorns straight across and apart from it."""
    P = Parts()
    X = Z = 8.0
    n = stage - 1
    # ---- the pommel, the grip
    P.mid((X, -3.4, Z), (1.9, 1.9, 1.8), "plate", ang=45, name="pommel", base=.62)
    if stage >= 4:
        eye(P, -3.4, .86, 1.1, stage)
    horn(P, (X, -4.3, Z), [((.7, .9, 1.0, 1.1, 1.0)[n], 1.1, 180), ((.6, .8, 1.2, 1.4, 1.3)[n], .55, 180)], "tail", stage)
    P.box((X - .75, -2.4, Z - .7), (X + .75, 2.5, Z + .7), "cloth", name="grip", drop=("up", "down"))
    P.box((X - 1.1, -2.7, Z - 1.05), (X + 1.1, -2.05, Z + 1.05), "bone", name="collar")
    # ---- the guard: thorns out of a knot of plate, the eye in its middle
    P.box((X - 1.6, 2.3, Z - 1.25), (X + 1.6, 4.9, Z + 1.25), "plate", name="knot", base=.6)
    eye(P, 3.7, 1.2, 1.65 if not icon else 1.9, stage)
    k = (.82, .92, 1, 1.06, 1.0)[n]
    for s in (1, -1):
        o = lambda x, y: (X + s * x, y, Z)
        if icon:
            horn(P, o(1.2, 3.5), [(2.4 * k, 1.8, -90 * s), (2.2 * k, 1.4, -90 * s), (1.6 * k, 1.1, -67.5 * s)], f"horn{s}", stage, .8, 1.5)
            continue
        horn(P, o(1.2, 3.7), [(1.9 * k, 1.8, -90 * s), (1.9 * k, 1.25, -67.5 * s), (1.5 * k, .55, -45 * s)], f"horn{s}", stage)
        if stage >= 3:
            horn(P, o(1.2, 2.9), [(1.4, 1.1, -112.5 * s), (1.5, .5, -135 * s)], f"barb{s}", min(stage, 4))
        if stage >= 4:
            spine(P, o(1.5, 4.3), [(1.3, 1.1, -45 * s), (1.5, .5, -45 * s)], f"thorn{s}")
    # ---- the blade: plates on both sides of a jagged rift, edges along their outer sides
    k = (.78, .89, 1, 1.05, 1.07)[n]
    segs = [(5.6, 22.5), (4.9, -45), (4.4, 22.5)] if icon else [(3.5, 22.5), (3.8, -22.5), (3.6, 22.5), (3.2, -22.5)]
    segs = [(L * k, a) for L, a in segs]
    pts = S.chain((X + (.4 if icon else .65), 5.6 if icon else 4.7, Z), segs)
    g, m = ((.36, .45, .5, .5, .6) if icon else (.26, .40, .50, .58, .74))[n], len(segs)          # half the rift; how many pieces
    lit = dict(dull=(.55, .72 if icon else 0, 0, 0, 0)[n], deep=stage == 5 and not icon, **LIT)
    free = .42 if stage == 5 else 0                               # how far the edges have floated off
    edge = "crystal" if stage >= 3 else "ivory"
    if icon:
        P.box((X - .7, 4.6, Z - .5), (X + .7, 6.2, Z + .5), "dark", name="neck")
    for i, (L, a) in enumerate(segs):
        t = .07 * (i % 2)
        S.bar(P, pts[i], a, -.25, L + .25, g + .12, g + .12, .36 - t, "dark", f"core{i}", open=True)
        S.bar(P, pts[i], a, -.2, L + .2, g + .02, g + .02, .47 - t, "tear", f"tear{i}", rise=(i / m, (i + 1) / m), drop=S.ends(a)[:2], **lit)
        for s, name in ((1, "left"), (-1, "right")):
            wide = (1.25, 1.2, 1.1, .95)[i] * (.9, .95, 1, 1, .92)[n] * (.45 if icon else 1)
            side = lambda u, v: (v, -u) if s > 0 else (-u, v)      # from u to v off the rift, on this half's side
            el = S.bar(P, pts[i], a, .12, L - .12, *side(g, g + wide), .72 - t, "plate", f"{name}{i}", cracked=i + 1 + 5 * (s > 0), base=.62)
            if stage >= 4 and not icon and (i + (s > 0)) % 2:
                P.decal(el, ("north", "south"), "crack", **LIT)
            out = (s > 0) == (a > 0)                               # on this side the blade bends outward at the piece's end, inward at its start
            u = g + wide + free
            a0, a1 = (.05, L) if icon else (.6 if out and i else .05, L + (.63 if out else -.12 if i == m - 1 else -.6))
            el = S.bar(P, pts[i], a, a0, a1, *side(u - (.15 if not free else 0), u + (.4 if icon else .85)), .30 - t, edge, f"{name} edge{i}", grow=(0, -s),
                       rise=(0, 1), line=0 if icon and stage < 3 else 1)
            if stage >= 4:
                P.decal(el, ("north", "south"), "keen", **LIT)
            if free:
                S.bar(P, pts[i], a, .2, L - .2, *side(g + wide - .1, g + wide + .14), .50 - t, "rim", f"{name} rim{i}", **LIT)
    # ---- the two points: the right half's long, the left one's short and hooked away
    end = pts[-1]
    if icon:
        up = 1.2 if stage == 5 else 0
        K.point(P, (end[0] + .25, end[1] + (4.2, 4.6, 5.0, 5.2, 5.4)[n] + up), 0, 4.6, 1.2, (Z - .3, Z + .3), edge, "tip", rise=(0, .8), line=0)
        P.box((end[0] - .3, end[1] - .4 + up, Z - .5), (end[0] + .8, end[1] + 2.4 + up, Z + .5), "tear", name="tip vein", rise=(.6, 1), grow=(1, 1), **lit)
    else:
        x, long = end[0] + .75, (3.8, 4.3, 4.7, 4.9, 4.9)[n]
        top = end[1] + long - .1
        up = 1.0 if stage == 5 else 0                             # its crystal has come off
        i = len(P)
        K.point(P, (x, top + up), 0, long - (1.0 if up else 0), 1.2, (Z - .3, Z + .3), edge, "tip")
        if stage >= 4:
            for j, e in enumerate(P[i:]):
                e.lo[2], e.hi[2] = e.lo[2] + .03 * j, e.hi[2] - .03 * j            # room for the light on each
                P.decal(e, ("north", "south"), "keen", **LIT)
        K.point(P, (x, top - 1.7 + up * .4), 0, long - 1.4, 1.1, (Z - .62, Z + .62), "plate", "tip bed", base=.62)
        P.box((x - .8, end[1] - .9, Z - .5), (x + .9, top - 2.8, Z + .5), "plate", name="tip heart", base=.5)
        if stage >= 2:
            P.box((x - .375, end[1] - .2, Z - .7), (x + .375, top - 2.9 + up, Z + .7), "tear", name="tip vein", rise=(.6, .9), grow=(1, 1), **LIT)
        if stage >= 3:
            P.box((x - .125, top - 3.0 + up, Z - .67), (x + .125, top - 1.6 + up, Z + .67), "tear", name="tip vein b", rise=(.2, 0), grow=(1, 1), **LIT)
        p = end + S.ahead(22.5, -.7, 1.35 * (.85, .92, 1, 1, 1.05)[n])
        parts = [(1.7 * k, 1.7, 1.2, 22.5, "plate"), (1.5 * k, 1.1, .8, 22.5, "thorn"), (1.3 * k, .5, .45, 45, "spark")]
        if stage in (2, 3, 4):
            S.point(P, p, parts, "tip b", last=LIT)
        else:
            q = S.point(P, p, parts[:2], "tip b")
            if stage == 5:
                splinter(P, q + S.ahead(45, .6), 45, 1.6, .7, "tip loose")
    # ---- what grows out of the rift's bends
    if stage >= 4:
        for i, s in ((1, 1), (2, -1)) if icon else ((1, 1), (2, -1), (3, 1)):
            p = pts[i] + S.ahead(0, 0, s * (g + (.6 if icon else 1.75)))
            if icon:
                S.bar(P, p, 67.5 * s, 0, 2.0 if stage == 4 else 2.4, .6, .6, .5, "spark", f"bend{i}", **LIT)
            else:
                horn(P, p, [(1.0, 1.0, 67.5 * s), (1.15, .5, 45 * s)], f"bend{i}", stage, .45)
    return P.named()


def sword_display(stage):
    return K.handheld_display(K.lying_middle(sword(stage, "idle")), .1, (.6, .59, .58, .56, .53)[stage - 1], lean=12, move=((.5, .5, .5, .85, 1.05)[stage - 1], 0, 0))


# ============================================================================================ the battleaxe

ARC = ((2.6, 45), (2.7, 22.5), (2.8, 0), (2.7, -22.5), (2.6, -45))


def battleaxe(stage, state, icon=False):
    """I: a small jaw, five blunt teeth, a slit of light. II: the eye, ten teeth, the rift opens. III: the teeth are alight, a thorn on the skull.
    IV: great teeth, the jaw's ends run out into fangs, light in the cracks, an eye in the foot. V: the teeth have broken loose and float
    before the jaw's lit edge, the rift stands wide open, the thorns' tips are gone from them.
    ``icon``: a narrow skull, five large teeth, black void behind the rift, so that the jaw is one shape."""
    P = Parts()
    X = Z = 8.0
    n = stage - 1
    C = (13.0, 14.1, 15.0, 15.1, 15.1)[n]
    k = (.80, .90, 1, 1.05, 1.08)[n]
    haft(P, -5.6 + ((1.4, 1.8)[n - 3] if icon and stage >= 4 else 0), 5.2, C + 3.4 * k, stage=stage)
    for i, y in enumerate((C - 7.2, C - 5.6)):
        P.box((X - 1.05, y, Z - 1.05), (X + 1.05, y + .6, Z + 1.05), "bone", name="haft rib", share="haft rib", alike=True)
    # ---- the skull on the haft, the eye in it
    P.box((X - (1.2 if icon else 1.9 * k), C - 3.0 * k, Z - 1.6), (X + 1.7, C + 3.0 * k, Z + 1.6), "plate", name="skull", cracked=2, base=.6)
    eye(P, C, 1.55, 1.7, stage)
    # ---- the jaw: two arms out of the skull, an arc of bone, its cutting edge
    for s in (1, -1):
        d = 90 - 22.5 * s
        el = S.bar(P, (X - .6, C + s * 2.9 * k, Z), d, 0, 4.1 * k, .95 * k, .95 * k, 1.05, "plate", f"arm{s}", cracked=4, base=.6)
        if stage >= 4 and not icon:
            P.decal(el, ("north", "south", "up", "down"), "crack", rim=True, **LIT)
    arc = [(L * k, a) for L, a in ARC]
    h = sum(L * np.cos(a * K.RAD) for L, a in arc) / 2
    pts = S.chain((X - 4.2 * k, C - h, Z), arc)
    for i, (L, a) in enumerate(arc):
        t = .04 * (i % 2)
        ends = [f for f, at in (("down", i), ("up", 4 - i)) if at and not t]   # inside the next piece but for a hair, which would shine
        S.bar(P, pts[i], a, -.1, L + .1, .3, 1.0, .95 - t, "bone", f"gum{i}", base=.56, drop=ends)
        S.bar(P, pts[i], a, 0, L, 1.6, .2, .56 - t, "ivory", f"blade{i}", grow=(0, -1), rise=(0, .8), line=0)
        if stage == 5:
            S.bar(P, pts[i], a, .1, L - .1, 1.76, -1.5, .30 - t, "rim", f"gum light{i}", **LIT)
    # ---- its teeth: squares on their corners along the edge; between them it is notched
    free = (1.7 if icon else 1.5) if stage == 5 else 0
    for i, (L, a) in enumerate(arc):
        for j in (0,) if icon or stage == 1 else (0, 1):
            one = icon or stage == 1
            r = ((1.9, 2.2, 2.4, 2.7, 2.7) if icon else (1.9, 1.45, 1.7, 2.1, 1.75))[n]
            if not one and not (i + j) % 2:
                r *= .72
            p = pts[i] + S.ahead(a, L * (.5 if one else .25 + .5 * j), 1.35 + free)
            turn, tip = (a + 45, (-1, 1)) if a <= 0 else (a - 45, (-1, -1))
            for z, q, mat, more in ((.34, r - .1, "cusp", {}), (.43, r, "bite", LIT))[:2 if stage >= 3 else 1]:
                z += .04 * ((2 * i + j) % 2)
                P.mid(p, (q, q, 2 * z), mat, ang=turn, name=f"{mat}{i}{j}", tip=tip, **more)
    if stage >= 4:                                                # the ends of the jaw
        for s, q in ((1, pts[-1]), (-1, pts[0])):                 # they curl outward
            d = 90 - 90 * s
            p = q + np.array([-.45, -s * .1, 0])
            if stage == 5:
                p = S.point(P, p, [(1.7, 1.7, 1.24, d - 22.5 * s, "tooth"), (1.4, 1.1, .9, d, "tooth")], f"fang{s}")
                splinter(P, p + S.ahead(d + 22.5 * s, .5), d + 22.5 * s, 1.5 if icon else 1.8, 1.3 if icon else .8, f"fang loose{s}")
            else:
                S.point(P, p, [(1.7, 1.7, 1.24, d - 22.5 * s, "tooth"), (1.4, 1.1, .9, d, "tooth"), (1.8, 1.2 if icon else .6, .6, d + 22.5 * s, "spark")], f"fang{s}", last=LIT)
    # ---- the rift it closes on
    x = X - 4.3 * k
    w = (.75, .9, 1, 1.12, 1.3)[n]
    if icon:
        P.box((x - .4, C - 3.2 * k, Z - .22), (X - 1.0, C + 3.2 * k, Z + .22), "dark", name="void")
        P.mid((x + .5, C, Z), (2.2 * w, 5.6 * k, .7), "abyss", name="rift0", lens=(3.6 * k, 1.1 * w, x + .5), at=C, **LIT)
    else:
        for i, (y, q, d) in enumerate((((2.2, .45, .14), (1.2, 1.0, .22)), ((3.0, .35, .14), (1.8, 1.0, .22)))[n] if stage < 3 else ((3.4, .3, .14), (2.5, .7, .22), (1.4, 1.0, .3))):
            P.mid((x, C, Z), (2 * q * w * 1.35, 2 * y * k, 2 * d), "abyss", name=f"rift{i}", lens=(3.8 * k * (1 if stage > 2 else .85), 1.35 * w, x), at=C, **LIT)
    # ---- a hook on its back, a thorn on top
    b = (.8, .9, 1, 1.12, 1.12)[n]
    horn(P, (X + 1.5, C + .4, Z), [(1.9 * b, 2.0, -90), (2.0 * b, 1.4, -112.5), (1.7 * b, .65, -135)], "hook", stage, big=1.1 if icon else .85)
    if stage >= 3:
        horn(P, (X + .2, C + 3.0 * k, Z), [(1.3 * b, 1.6, 0), (1.6 * b, 1.0, -22.5), (1.3 * b, .45, -22.5)], "crest", stage)
    return P.named()


def battleaxe_display(stage):
    return K.handheld_display(K.lying_middle(battleaxe(stage, "idle")), 0, (.52, .51, .5, .5, .5)[stage - 1], .8, turned=-5, lean=12, move=((2.8, 2.8, 2.8, 3.0, 3.6)[stage - 1], 0, 0))


# ============================================================================================ the multitool

def octagon(P, c, r, w, z, mat, name, **kw):
    """A ring of eight bars about ``c``: ``r`` to its middle, ``w`` wide."""
    side = (r + w / 2) * np.tan(np.pi / 8)
    for i in range(8):
        S.bar(P, np.array(c) + S.ahead(i * 45, r), i * 45 + 90, -side, side, w / 2, w / 2, z - .08 * (i % 2), mat, f"{name}{i}", drop=S.ends(i * 45 + 90)[:2], **kw)


def multitool(stage, state, icon=False):
    """I: pick, spade and axe of bone round a ring with a spark of the void in it. II: the rift opens, the pick's tip glows, the spade's cleft
    faintly. III: a long lit fang, light in the cleft and along the axe's edge. IV: light along all edges and on the ring, thorns on the
    pick's back, an eye in the foot. V: the edges of spade and axe and the pieces of the pick have come apart, the void between them; splinters fly off.
    ``icon``: a narrower axe, so that it stands apart from spade and haft."""
    P = Parts()
    X = Z = 8.0
    n = stage - 1
    C = (12.5, 13.4, 14.2, 14.4, 14.4)[n]
    k = (.85, .93, 1, 1.03, 1.03)[n]
    haft(P, -4.6, 5.2, C - 2.4, .62, stage=stage)
    # ---- the head: a ring of plate round a rift
    P.box((X - 1.2, C - 4.6 * k, Z - 1.23), (X + 1.2, C - 2.6 * k, Z + 1.23), "bone", name="neck")
    i = len(P)
    octagon(P, (X, C, Z), 2.55 * k, 1.1, 1.15, "plate", "ring", base=.62)
    if stage >= 4 and not icon:
        for e in P[i:]:                                           # light on its inner side, toward the rift
            q = 1 - e.params["grow"][0]
            P.decal(e, ("north", "south"), "keen", grow=(q, 1 if (X, C)[q] > e.org[q] else -1), **LIT)
    h, w = (1.45, 1.8, 2.1, 2.1, 2.2)[n], (.7, 1.0, 1.3, 1.45, 1.65)[n]
    for i, (y, q, d) in enumerate(((.92, .45, .3), (.62, 1.0, .45))):
        P.mid((X, C, Z), (2 * w * q, 2 * h * y, 2 * d), "abyss", name=f"rift{i}", lens=(h, w, X), at=C, **LIT)
    # ---- the pick: a long fang that hooks down
    parts = [(2.6 * k, 2.1, 1.6, 90, "bone"), (2.4 * k, 1.6, 1.3, 112.5, "tooth"), ((1.9, 2.0, 1.6, 1.7, 1.7)[n], 1.1, .95, 135, "tooth"), ((.6, .9, 2.0, 2.2, 2.2)[n] * (1.4 if icon and stage == 3 else 1), .5 if stage < 3 else 1.1 if icon else .75, .5 if stage < 3 else .62, 135, "spark" if stage >= 2 else "tooth")]
    p = np.array([X - 2.6 * k, C + .5, Z])
    if stage < 5:
        S.point(P, p, parts, "pick", last=LIT if stage >= 2 else None)
    for i, (L, w, d, a, mat) in enumerate(parts[:3]):
        if stage == 5:
            q = p + S.ahead(a, .5 if i else 0)
            S.bar(P, q, a, -.3 if not i else 0, L, w / 2, w / 2, d / 2, mat, f"pick{i}", rise=(i * .28, i * .28 + .28))
            S.bar(P, q, a, L - .4, L + .75, w * .22, w * .22, d * .2, "vein", f"pick void{i}", **LIT)
            p = p + S.ahead(a, .5 if i else 0)
        if stage >= 4 and i < 2:                                  # a thorn on its back
            spine(P, p + S.ahead(a, L * .75, -w / 2 + .1), [(1.1, 1.0, a - 67.5), (1.4, 1.0 if icon else .5, a - 45)], f"pick thorn{i}")
        p = p + S.ahead(a, L)
    if stage == 5:
        splinter(P, p + S.ahead(135, .5), 135, 1.8, .8, "pick loose")
    # ---- the spade: two broad incisors side by side, the rift between them
    y, top, w = C + 3.0 * k, C + 7.4 * k, 2.9 * k
    up = .75 if stage == 5 else 0                                 # how far their edge has come off
    P.box((X - w + .3, y - .5, Z - .8), (X + w - .3, y + .5, Z + .8), "bone", name="gum")
    for s in (1, -1):
        a, b = X + s * .375, X + s * w
        P.box((min(a, b), y, Z - .4), (max(a, b), top - 1.0, Z + .4), "ivory", name=f"spade{s}", grow=(1, 1), rise=(0, .75), line=0, drop=("up",) if not up else ())
        a, c = a + s * .06, X + s * (w - 1.15)
        i = len(P)
        P.box((min(a, c), top - 1.1 + up, Z - .30), (max(a, c), top + up, Z + .30), "ivory", name=f"spade edge{s}", grow=(1, 1), rise=(.7, 1))
        K.slat(P, (b, top - 1.15 + up), 45 * s, (0, 1.63), (-1.6, 0) if s > 0 else (0, 1.6), (Z - .23, Z + .23), "ivory", grow=(0, s), name=f"spade cut{s}", rise=(.7, 1))
        if stage >= 4:
            for e in P[i:]:
                P.decal(e, ("north", "south"), "keen", line=2 if icon else 1, **LIT)
        if up:
            P.box((min(a, b) + .15, top - 1.1, Z - .35), (max(a, b) - .15, top - .84, Z + .35), "rim", name=f"spade light{s}", **LIT)
    P.box((X - .375, y, Z - .2), (X + .375, top - .5, Z + .2), "tear" if stage >= 2 else "dark", name="cleft", grow=(1, 1), dull=(0, .6, 0, 0, 0)[n], **(LIT if stage >= 2 else {}))
    # ---- the axe: a claw's crescent on the other side
    arc = ((1.5, -22.5), (1.6, 0), (1.5, 22.5)) if icon else ((1.4, -45), (1.5, -22.5), (1.6, 0), (1.5, 22.5), (1.4, 45))
    arc = [(L * k, a) for L, a in arc]
    h = sum(L * np.cos(a * K.RAD) for L, a in arc) / 2
    S.bar(P, (X + 2.6 * k, C, Z), -90, 0, 1.7, 1.2, 1.2, .8, "bone", "axe root")
    pts = S.chain((X + 3.9 * k, C - h, Z), arc)
    free = .5 if stage == 5 else 0
    for i, (L, a) in enumerate(arc):
        t = .04 * (i % 2)
        S.bar(P, pts[i], a, 0, L, 1.5, 0, .55 - t, "plate", f"axe{i}", base=.6)
        el = S.bar(P, pts[i], a, .05, L - .05, .3 - free * 1.3, .8 + free, .28 - t, "crystal" if stage >= 3 else "ivory", f"axe edge{i}", grow=(0, 1), rise=(0, 1))
        if stage >= 3:
            P.decal(el, ("north", "south"), "keen", line=2 if icon else 1, **LIT)
        if free:
            S.bar(P, pts[i], a, .1, L - .1, .1, .16, .40 - t, "rim", f"axe light{i}", **LIT)
    if stage == 5 and not icon:                                   # splinters off the ring, between the three
        for d in (45, -45):
            splinter(P, np.array([X, C, Z]) + S.ahead(d, 5.0), d, 1.8, .85, f"mote{d}")
    return P.named()


def multitool_display(stage):
    return K.handheld_display(K.lying_middle(multitool(stage, "idle")), 0, (.52, .51, .5, .5, .49)[stage - 1], .8, turned=-6, lean=12, move=((1.8, 1.8, 1.8, 1.95, 2.1)[stage - 1], 0, 0))


# ============================================================================================ what build.py draws

STAGES = (1, 2, 3, 4, 5)
IDLE = ("idle",)
KINDS = {
    "sword": dict(states=IDLE, make=sword, display=sword_display, up="y", icons={"": "idle"}, line=LINE, yaw=0, fill=(1, 1, 1, 1, 1), flush=True),
    "battleaxe": dict(states=IDLE, make=battleaxe, display=battleaxe_display, up="y", icons={"": "idle"}, line=LINE, yaw=0, fill=(1, 1, 1, 1, 1)),
    "multitool": dict(states=IDLE, make=multitool, display=multitool_display, up="y", icons={"": "idle"}, line=LINE, yaw=0, fill=(1, 1, 1, 1, 1)),
}
