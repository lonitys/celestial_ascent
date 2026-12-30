"""The Titan sword, battleaxe and multitool: the bow's carved stone and dark steel, its iron bands and wound grips. The sword's
two edges are rows of crystal, a crystal wedge splits the boulder of the battleaxe's head. The multitool takes no element: its
crystal is clear ice in its own colour."""
import numpy as np

import elkit as K
from elkit import Parts
import mats as M
from armorlib import fbm, hash3
import titan as T
from titan import grow, shard


# ============================================================================================ materials

GROUND = M.pal("#c3cedd", "#7d8aa0")                             # the steel's line where it is ground


def outward(c):
    """How far out on a cutting edge a texel lies: (0 at its root to 1, texels from the edge)."""
    k, sign = c.params["grow"]
    q = T.rise(c, k, sign)
    d = (c.hi[k] - c.p[:, k]) if sign > 0 else (c.p[:, k] - c.lo[k])
    if c.params.get("corner"):                                    # a point's square: two edges meet at its corner
        q, d = np.maximum(q, T.rise(c, 1 - k, sign)), np.minimum(d, c.hi[1 - k] - c.p[:, 1 - k])
    return q, np.floor(d * K.DENSITY)


def edge(c):
    """A cutting edge of crystal (grey): it grows outward and gets lighter that way, chipped into slanting facets."""
    c = c.raw
    k, _ = c.params["grow"]
    q, _ = outward(c)
    if int(np.argmax(np.abs(c.n))) == k:
        v = np.full(c.N, .95)
    else:
        a = 1 - k if abs(c.n[2]) > .5 else 2
        v = .34 + .5 * q + (hash3(np.floor((c.p[:, a] + .7 * c.p[:, k]) / .8), 0, c.index, 5) - .5) * .26
    return M.ramp(T.GREY, v, c, .3), 255, ~T.none(c)


def keen(c):
    """The white line along a cutting edge, ``line`` texels wide."""
    c = c.raw
    k, _ = c.params["grow"]
    a = np.zeros(c.N)
    if int(np.argmax(np.abs(c.n))) == k:
        a[:] = np.where(c.t * c.th < 1, 200, 60) if c.tw > c.th else np.where(c.s * c.tw < 1, 200, 60)
    else:
        _, d = outward(c)
        line = c.params.get("line", 1)
        a[d < line] = 240
        a[d == line] = 110
        a[(M.texel_hash(c, 91) > .96) & (d > line)] = 150
    return np.full((c.N, 3), 255.0), a, ~T.none(c)


def whet(c):
    """Ground steel: brighter toward its cutting edge, a bright line along it. It has no bevel, so that the parts of one edge run into
    each other. ``inlaid``: a part laid into its neighbours; a side of it that does not cut is as dark as their broad sides look, or
    the step down to them would shine as a thread."""
    c = c.raw
    k, sign = c.params["grow"]
    q, d = outward(c)
    v = c.params.get("base", .44) + .24 * q + (fbm(c.pw * np.array([1, 1, .3]), .8, 2, 47) - .5) * .22 + (M.texel_hash(c, 13) - .5) * .05 - c.ao * .25
    rgb = M.ramp(T.STEEL, v)
    broad = abs(c.n[2]) > .5
    dark = c.params.get("inlaid") and not broad and max(c.n[k] * sign, c.n[1 - k] if c.params.get("corner") else 0) < .5
    line = c.params.get("line", 1)
    if (broad or dark) and line:
        rgb[d < line], rgb[d == line] = GROUND
    elif not (broad or dark) and int(np.argmax(np.abs(c.n))) == k:
        rgb[:] = GROUND[0]
    return rgb * (.42 if dark else 1), 255, T.none(c)


ICE = M.pal("#3d6a8e", "#5a8bb2", "#7daed1", "#9ccae6", "#b8def3", "#cfecfa", "#e2f5fd", "#f2fbff", "#ffffff")


def wedge(c):
    """A body of crystal split into facets that run out from the point ``root`` (x, y), dark there and lighter outward. The parts of
    one body share their facets."""
    c = c.raw
    x, y = (c.pw[:, i] - c.params["root"][i] for i in (0, 1))
    far, way = np.hypot(x, y) / c.params["far"], np.arctan2(y, np.abs(x))
    n = np.floor(way / .17 + 40)
    v = .36 + .46 * far + (hash3(n, 0, 0, 7) - .5) * .30 + (hash3(n, np.floor(far * 3 + hash3(n, 0, 0, 3)), 0, 9) - .5) * .16
    if abs(c.n[2]) < .5:
        v += .22 if c.nw[1] > 0 else -.08
    return M.ramp(T.GREY, v - c.ao * .2, c, .3), 255, ~T.none(c)


def claw(c):
    """A bent tooth of crystal: a lit back, a shaded belly, lighter toward its tip."""
    c = c.raw
    k, sign = c.params.get("grow", (1, 1))
    v = .40 + .34 * T.rise(c, k, sign)
    if int(np.argmax(np.abs(c.n))) == k:
        v += .15
    elif abs(c.n[2]) > .5:
        t = (c.p[:, 1] - c.lo[1]) / (c.hi[1] - c.lo[1])
        v += np.select([t > .72, t < .34], [.22, -.16], .02)
    else:
        v += .24 if c.n[1] > 0 else -.2
    v += (fbm(c.p, .9, 2, 31) - .5) * .16 - c.ao * .3
    return M.ramp(T.GREY, v, c, .3), 255, ~T.none(c)


def iced(shader, last=9):
    """A crystal shader in the multitool's own colour."""
    return K.recoloured(shader, T.GREY, ICE[:last])


def ice_rune(c):
    _, a, m = T.rune(c)
    return np.full((c.N, 3), ICE[4]), a, m


SHADERS = dict(T.SHADERS, edge=edge, keen=keen, whet=whet, wedge=wedge, forged=K.recoloured(wedge, T.GREY, T.STEEL), ice=iced(claw, 8), ice_gem=iced(T.gem), ice_vein=iced(T.vein, 6),
               ice_rune=ice_rune, ice_rim=iced(T.rim, 7), ice_edge=iced(edge, 8), ice_crystal=iced(T.crystal))


# ============================================================================================ parts

FLUSH = np.sin(22.5 * K.RAD)                                   # a point's square whose corners lie on the edges of its slats
LIT = dict(light=True, tint=1)
ICY = dict(light=True)


def way(deg):
    """The direction ``deg`` from +Y toward -X, as a vector."""
    return K.turn("z", deg) @ np.array([0.0, 1, 0])


def cold(P, make, *args):
    """What ``make`` (grow or shard) adds, of ice in its own colour."""
    some = Parts()
    make(some, *args)
    for e in some:
        e.mat, e.tint = "ice_crystal", None
    P.extend(some)


def haft(P, bottom, grip, top, w=.75, gem=None, **lit):
    """A haft at x = z = 8: a steel rod, wound where the hands are (up to ``grip``), iron rings at the ends of the winding, a
    stone in iron at its foot, with a ``gem`` in it."""
    X = Z = 8.0
    P.box((X - w, grip - .3, Z - w), (X + w, top, Z + w), "steel", name="haft", alike=True)
    P.box((X - w - .1, bottom + 1.9, Z - w - .1), (X + w + .1, grip, Z + w + .1), "wrap", name="grip", drop=("up", "down"), alike=True)
    for i, y in enumerate((bottom + 1.5, grip - .2)):
        P.box((X - w - .3, y, Z - w - .3), (X + w + .3, y + .6, Z + w + .3), "steel", name=f"haft ring{i}", share="haft ring", alike=True, panel=False)
    P.mid((X, bottom + .85, Z), (1.7, 1.7, 1.8), "stone", ang=45, name="foot")
    if gem:
        for s in (1, -1):
            P.mid((X, bottom + .8, Z + s * .95), (.95, .95, .3), gem, ang=45, name="foot gem", over="gleam", drop=("north" if s > 0 else "south",), **lit)


def core(P, y, z, r, stage, gem="gem", rim="rim", **lit):
    """The gem in its stone, on its corner, on both broad sides at ``z`` from the middle: the stone alone at stage I, a lit frame
    round it at V."""
    for s in (1, -1):
        P.mid((8, y, 8 + s * z), (1.35 * r, 1.35 * r, .5 if stage < 5 else .62), "stone", ang=45, name="setting")
        if stage >= 2:
            P.mid((8, y, 8 + s * (z + .25)), (r, r, .6), gem, ang=45, over="gleam", name="core", **lit)
        if stage >= 5:
            P.mid((8, y, 8 + s * (z + .14)), (1.5 * r, 1.5 * r, .2), rim, ang=45, name="lit frame", drop=("north" if s > 0 else "south",), **lit)


# ============================================================================================ the sword

def sword(stage, state, icon=False):
    """I: slabs of stone on a steel blade, its teeth and its point steel, a crystal at each end of the guard. II: the gems, the
    runes, the vein, the point is crystal. III: the teeth are crystal too. IV: lit bands, barbs between the teeth, a second pair of
    crystals on the guard, another under the pommel. V: teeth and point have broken loose and float before the steel ones' lit
    edges, a shard before each end of the guard.
    ``icon``: its guard straight across and longer, bare steel between it and the first stones, so that the cross reads at 16 pixels;
    the vein and the white of the edges wider, the thin bands and the runes left out."""
    P = Parts()
    X = Z = 8.0
    n = stage - 1
    line = dict(line=3 if icon else 1)
    flush = {} if icon else dict(square=FLUSH, inlaid=True)
    # ---- the pommel: a stone set on its corner, in iron
    P.mid((X, -3.55, Z), (2.0, 2.0, 1.9), "stone", ang=45, name="pommel")
    P.box((X - 1.05, -2.75, Z - 1.1), (X + 1.05, -2.1, Z + 1.1), "steel", name="pommel band", panel=False)
    if stage >= 2:
        P.mid((X, -3.65, Z), (1.1, 1.1, 2.3), "gem", ang=45, name="pommel gem", over="gleam", **LIT)
    # ---- the grip
    P.box((X - .8, -2.3, Z - .7), (X + .8, 2.6, Z + .7), "wrap", name="grip", drop=("up", "down"))
    # ---- the guard: two stone blocks bound in iron on a steel cross, a point of crystal out of each, the core in the middle
    P.box((X - 1.55, 2.4, Z - 1.4), (X + 1.55, 5.0, Z + 1.4), "steel", name="cross", panel=False)
    half = Parts()
    o, up = (X + 1.2, 3.6, Z), 0 if icon else 22.5
    block = half.box((X + 1.2, 2.5, Z - 1.3), (X + 4.4, 4.7, Z + 1.3), "stone", ang=up, org=o, name="block")
    if not icon and stage >= 2:
        half.decal(block, ("north", "south"), "rune", runes=(1,), **LIT)
    for x in (1.95, 3.75):
        half.box((X + x, 2.3, Z - 1.5), (X + x + .5, 4.9, Z + 1.5), "steel", ang=up, org=o, name="block band", panel=False)
    out = lambda x, y=0.0: tuple(np.array(o) + K.turn("z", up) @ np.array([x, y, 0]))
    horn = ([(.8, 1.2, 1.2), (.6, .65, .65)], [(1.0, 1.35, 1.35), (.75, .75, .75)], [(1.1, 1.5, 1.5), (.9, .85, .85)],
            [(1.4, 1.6, 1.5), (1.1, 1.05, 1.05), (.7, .55, .55)], [(1.0, 1.6, 1.5), (.8, .95, .95)])[n]
    if icon:
        horn = [(1.5, 1.8, 1.5), (1.2, 1.1, .85)]
    grow(half, out(3.1), up - 90, horn, "horn")
    # ---- the blade's half: stone laid on steel, a tooth beside each stone
    L, k = (2.7, 3.1, 3.5, 3.6, 3.6)[n], (.88, .94, 1, 1, 1)[n]
    top = 5.1 + 3 * (L + .2)
    first = 7.0 if icon else 5.1
    L = (top - first) / 3 - .2
    rows = [(first + i * (L + .2), w * k) for i, w in enumerate((1.45, 1.35, 1.25))]
    for i, (y, w) in enumerate(rows):
        half.box((X + .5, y, Z - .9), (X + w, y + L, Z + .9), "stone", name=f"slab{i}")
        half.box((X + .4, y - .1, Z - .5 + i * .03), (X + w + .45, y + L + .15, Z + .5 - i * .03), "steel", name=f"bed{i}", panel=False)
        a, run, wide = ((.7, L + .1, 1.3), (.7, L + .1, 1.3), (.7, L + .1, 1.3), (.95, L + .1, 1.5), (1.7 if icon else 2.15, L - .3, 1.2))[n]
        K.tooth(half, (X + w + a, y + L / 2), run, wide, (Z - .32, Z + .32), "edge" if stage >= 3 else "whet", f"edge{i}", rise=(.1, 1),
                **(dict(over="keen", **line, **LIT) if stage >= 3 else line))
    P.extend(half.named())
    P.mirror(half, 0, twin=lambda e: True)
    # ---- its middle: a steel spine with a vein of crystal, iron bands across; the point
    P.box((X - .6, 4.6, Z - .7), (X + .6, top + (.4, .4, .4, 1.4, 1.9)[n], Z + .7), "steel", name="spine", panel=False)
    tip = top + (4.9, 5.6, 6.2, 6.7, 7.6)[n]
    long = (4.8, 5.5, 6.1, 6.6, 6.0)[n]
    K.point(P, (X, tip), 0, long, 1.5 * k, (Z - .36, Z + .36), "edge" if stage >= 2 else "whet", "tip", fine=.6, rise=(.1, 1),
            **flush, **(dict(over="keen", **line, **LIT) if stage >= 2 else line))
    K.point(P, (X, top + (3.0, 3.3, 3.6, 3.9, 4.6)[n]), 0, (3.8, 4.1, 4.4, 4.6, 5.0)[n], 1.45 * k, (Z - .6, Z + .6), "whet", "tip bed", line=0, rise=(0, .5), **flush)
    v = .45 if icon else .25
    for s in (1, -1):
        away = "north" if s > 0 else "south"
        z = sorted((Z + s * .6, Z + s * .82))
        if stage >= 2:
            P.box((X - v, 5.3, z[0]), (X + v, top + (0, 3.6, 4.5, 4.9, 3.6)[n], z[1]), "vein", name="vein", drop=(away, "down"), **LIT)
        z = Z + s * 1.4
        P.mid((X, 3.7, z + s * .1), (1.9, 1.9, .5), "stone", ang=45, name="setting")
        if stage >= 2:
            P.mid((X, 3.7, z + s * .35), (1.4, 1.4, .6), "gem", ang=45, over="gleam", name="core", **LIT)
    for i, (y, w) in enumerate(((rows[1][0], 1.45), (rows[2][0], 1.35), (top, 1.25))) if not icon else ():
        P.box((X - w * k - .3, y - .3, Z - 1.05), (X + w * k + .3, y + .12, Z + 1.05), "steel", name=f"band{i}", panel=False)
        if stage >= 4:
            P.box((X - w - .4, y - .18, Z - 1.13), (X + w + .4, y, Z + 1.13), "rim", name=f"lit band{i}", drop=("up", "down"), **LIT)
    # ---- what grows beside that
    if stage >= 4:
        more = Parts()
        if not icon:
            for x in (1.95, 3.75):
                more.box((X + x + .16, 2.22, Z - 1.58), (X + x + .34, 4.98, Z + 1.58), "rim", ang=up, org=o, name="lit block", drop=("east", "west"), **LIT)
        if not icon:
            grow(more, out(2.6, -.9), -112.5, [(1.4, 1.1, 1.1), (1.1, .6, .6)], "wing")
        if stage == 4:
            for i, (y, w) in enumerate(rows[1:]):
                grow(more, (X + w + .5, y - .1, Z), -45, [(1.9, .9, .8), (1.1, .5, .45)], f"barb{i}")
        else:
            shard(more, out(6.3), up - 90, *((2.4, 1.6) if icon else (2.0, 1.1)), "loose")
            for i, (y, w) in enumerate(rows):
                more.box((X + w + .36, y + .1, Z - .2), (X + w + .6, y + L - .1, Z + .2), "rim", name=f"lit edge{i}", **LIT)
        P.extend(more.named())
        P.mirror(more, 0, twin=lambda e: True)
        grow(P, (X, -4.6, Z), 180, [(.9, 1.1, 1.1), (.8, .6, .6)], "tail")
    if stage >= 5:
        for s in (1, -1):
            P.mid((X, 3.7, Z + s * 1.5), (2.12, 2.12, .2), "rim", ang=45, name="lit frame", drop=("north" if s > 0 else "south",), **LIT)
    return P.named()


def sword_display(stage):
    return K.handheld_display(K.lying_middle(sword(stage, "idle")), .1, (.6, .59, .58, .56, .54)[stage - 1], lean=12,
                              move=((.5, .5, .5, .9, 1.3)[stage - 1], 0, 0))


# ============================================================================================ the battleaxe

ARC = ((2.6, 45), (2.7, 22.5), (2.8, 0), (2.7, -22.5), (2.6, -45))


def battleaxe(stage, state, icon=False):
    """I: a steel wedge driven into a boulder, its edge ground, one crystal on top. II: the gem, the runes, the wedge is crystal,
    a spur of it behind. III: the edge is crystal too, three spurs. IV: lit bands, a horn at each end of the edge, a gem in the foot.
    V: the edge has broken into five pieces that float before the steel's lit one, shards before its ends, behind and above.
    ``icon``: from IV on a shorter haft and what the edge ends in close to it, or they make the head smaller than stage III's."""
    P = Parts()
    X = Z = 8.0
    n = stage - 1
    C = (13.0, 14.0, 15.0, 15.3, 15.3)[n]                         # the height of the head's middle
    k = (.84, .92, 1, 1, 1)[n]
    near = icon and stage >= 4
    haft(P, -5.6 + ((1.6, 2.7)[n - 3] if near else 0), 5.2, C + 4.4 * k, gem="gem" if stage >= 4 else None, **LIT)
    for i, y in enumerate((C - 7.4, C - 5.4)):
        P.box((X - 1.05, y, Z - 1.05), (X + 1.05, y + .5, Z + 1.05), "steel", name="haft band", share="haft band", panel=False)
    # ---- the head: two halves of a boulder, a wedge of crystal driven in between
    o = np.array([X - .2, C, Z])
    sided = lambda s, a, b: (a * k, b * k) if s > 0 else (-b * k, -a * k)
    for s, name in ((1, "over"), (-1, "under")):
        d = 90 - 22.5 * s
        rock = K.slat(P, o, d, (.6 * k, 5.2 * k), sided(s, 0, 3.3), (Z - 1.75, Z + 1.75), "stone", name=name)
        K.slat(P, o, d, (5.0 * k, 6.3 * k), sided(s, .35, 2.9), (Z - 1.35, Z + 1.35), "stone", name=name + " front")
        K.slat(P, o, d, (3.7 * k, 3.7 * k + .6), sided(s, -.12, 3.55), (Z - 1.98, Z + 1.98), "steel", name=name + " band", panel=False, grow=None,
               twin=None if s > 0 else ("over band", (1,)))
        if stage >= 2:
            P.decal(rock, ("north", "south"), "rune", runes=(0 if s > 0 else 3,), **LIT)
    split = dict(root=(X - 1.0, C), far=7.6 * k, **(LIT if stage >= 2 else {}))
    mat = "wedge" if stage >= 2 else "forged"
    K.point(P, (X - 1.05, C), -90, 7.6 * k, 1.6 * k, (Z - 1.2, Z + 1.2), mat, "wedge", **split)
    P.box((X - 7.7 * k, C - 1.75 * k, Z - 1.13), (X - 3.4 * k, C + 1.75 * k, Z + 1.13), mat, name="wedge heart", **split)
    if stage >= 2:
        K.point(P, (X - 1.3, C), -90, 6.9 * k, 1.3 * k, (Z - .55, Z + .55), "steel", "wedge core", panel=False, open=True)
        P.box((X - 7.5 * k, C - 1.9 * k, Z - .48), (X - 3.0 * k, C + 1.9 * k, Z + .48), "steel", name="wedge plate", panel=False, open=True)
    # the cutting edge: an arc of steel, before it one of crystal
    h = sum(L * k * np.cos(a * K.RAD) for L, a in ARC) / 2
    q = np.array([X - 6.6 * k, C - h, Z])
    ends = [q]
    for i, (L, a) in enumerate(ARC):                              # its upper half shows the lower one's texels
        L, t = L * k, .03 * (i % 2)
        twin = lambda name: (f"{name}{4 - i}", (1,)) if i > 2 else None
        if stage >= 3:
            run, side = ((0, L), (0, 1.9)) if stage < 5 else ((.12, L - .12), (-1.35, .3))
            K.slat(P, q, a, run, side, (Z - .45 + t, Z + .45 - t), "edge", grow=(0, -1), name=f"edge{i}", over="keen", rise=(.1, 1),
                   line=4 if icon else 1, twin=twin("edge"), **LIT)
            K.slat(P, q, a, (.2, L - .2), (1.55 if stage < 5 else 1.05, 3.9), (Z - .36 - t, Z + .36 + t), "steel", grow=None, name=f"bed{i}", twin=twin("bed"), panel=False)
        else:
            t = .03 * min(i, 4 - i)
            K.slat(P, q, a, (0, L), (0, 3.3 * k), (Z - .45 + t, Z + .45 - t), "whet", grow=(0, -1), name=f"edge{i}", rise=(.1, 1), line=3 if icon else 1,
                   twin=twin("edge"))
        q = q + way(a) * L
        ends.append(q)
    # ---- the collar on the haft, the core; the boulder's back
    P.box((X - 1.5, C - 3.3 * k, Z - 1.6), (X + 1.5, C + 3.3 * k, Z + 1.6), "steel", name="collar", panel=False, alike=True)
    P.box((X + 1.3, C - 2.5 * k, Z - 1.8), (X + 3.9 * k, C + 2.5 * k, Z + 1.8), "stone", name="back", alike=True)
    P.box((X + 2.1 * k, C - 2.75 * k, Z - 2.05), (X + 2.1 * k + .6, C + 2.75 * k, Z + 2.05), "steel", name="back band", panel=False, alike=True)
    spur = (None, [(1.1, 1.3, 1.3), (.9, .75, .75)], [(1.4, 1.4, 1.4), (1.1, .8, .8)], [(1.5, 1.4, 1.4), (1.2, 1.0, 1.0), (.9, .55, .55)],
            [(1.0, 1.4, 1.4), (.8, .8, .8)])[n]
    for a, y in ((-90, 0), (-67.5, 1.5), (-112.5, -1.5))[:(0, 1, 3, 3, 3)[n]]:
        grow(P, (X + 3.6 * k, C + y, Z), a, spur, "spur")
    for e in P:
        if e.name.startswith("spur"):
            e.share = e.name
    core(P, C, 1.6, 1.5, stage, **LIT)
    grow(P, (X, C + 4.2 * k, Z), 0, ([(.8, 1.1, 1.1), (.7, .6, .6)], [(1.0, 1.3, 1.3), (.8, .7, .7)], [(1.2, 1.4, 1.4), (1.0, .8, .8)],
                                     [(1.4, 1.4, 1.4), (1.2, 1.0, 1.0), (.9, .55, .55)], [(1.0, 1.4, 1.4), (.8, .8, .8)])[n], "top")
    # ---- what grows beside that
    if stage >= 4:
        for e, a, name in ((ends[-1], 22.5, "horn"), (ends[0], 157.5, "horn b")):
            if near:
                a = 90 - (90 if stage == 4 else 112.5) * (1 if name == "horn" else -1)
            if stage == 4:
                grow(P, tuple(e + (.5, 0, 0)), a, [(1.1, 1.5, .8), (.6, .9, .5)] if near else [(1.7, 1.2, .8), (1.3, .65, .5)], name)
            else:
                shard(P, tuple(e + (-.3, 0, 0) + way(a) * (2.1 if near else 2.5)), a, 1.8 if near else 2.2, 1.3 if near else 1.0, name)
        for e in P:                                               # the lower one shows the upper one's texels
            if e.name.startswith("horn b"):
                e.twin = ("horn" + e.name[6:], (1,))
        if not icon:
            for s, name in ((1, "over"), (-1, "under")):
                K.slat(P, o, 90 - 22.5 * s, (3.91, 4.09), sided(s, -.2, 3.63), (Z - 2.06, Z + 2.06), "rim", name="lit " + name, grow=None, share="lit rock",
                       **LIT)
            P.box((X + 2.31, C - 2.83, Z - 2.13), (X + 2.49, C + 2.83, Z + 2.13), "rim", name="lit back", drop=("east", "west"), **LIT)
    if stage >= 5:
        for i, (q, (L, a)) in enumerate(zip(ends, ARC)):
            K.slat(P, q, a, (.25, L - .25), (.95, 1.2), (Z - .42, Z + .42), "rim", name=f"lit bed{i}", grow=None, share="lit bed", **LIT)
        shard(P, (X + 7.3, C, Z), -90, 2.2, 1.15, "behind")
        shard(P, (X, C + 7.6, Z), 0, 2.4, 1.15, "above")
    return P.named()


def battleaxe_display(stage):
    return K.handheld_display(K.lying_middle(battleaxe(stage, "idle")), 0, (.52, .51, .5, .5, .5)[stage - 1], .8, turned=-5, lean=12,
                              move=((2.8, 2.8, 2.8, 3.6, 3.3)[stage - 1], 0, 0))


# ============================================================================================ the multitool

def blade(P, x, y, w, c, depth, z, mat, name, **kw):
    """The edge of a spade that is ``w`` wide and looks to +Y: straight across, its two corners cut off by ``c`` at 45 degrees; the
    cuts begin at the height ``y``. ``depth``: how far it reaches back from the edge."""
    P.box((x - w / 2 + c, y + c - depth, z[0]), (x + w / 2 - c, y + c, z[1]), mat, name=name, grow=(1, 1), **kw)
    for s in (1, -1):
        K.slat(P, (x + s * w / 2, y), 45 * s, (0, c * 2 ** .5), (-depth, 0) if s > 0 else (0, depth), (z[0] + .03, z[1] - .03), mat, grow=(0, s),
               name=name + (" cut" if s > 0 else " cut b"), twin=None if s > 0 else (name + " cut", (0,)), **kw)


def multitool(stage, state, icon=False):
    """I: a pick, a hammer of stone and a spade of steel, the pick's tip ice. II: the gem, the rune, the vein in the spade, half the
    pick is ice. III: all of it. IV: lit bands, thorns on the pick's back and on the hammer, an edge of ice on the spade, a gem in
    the foot. V: the pick, held by its steel core, and the spade's edge have broken loose, shards float over the hammer."""
    P = Parts()
    X = Z = 8.0
    n = stage - 1
    C = (12.4, 13.3, 14.2, 14.4, 14.4)[n]
    k = (.86, .93, 1, 1, 1)[n]
    haft(P, -4.6, 5.2, C, .65, gem="ice_gem" if stage >= 4 else None, **ICY)
    # ---- the head: a steel block with the core
    P.box((X - 1.0, C - 5.0, Z - 1.0), (X + 1.0, C - 4.4, Z + 1.0), "steel", name="haft band", panel=False)
    P.box((X - 1.7, C - 1.9, Z - 1.6), (X + 1.7, C + 1.9, Z + 1.6), "steel", name="block", rivets=True, panel=False)
    core(P, C, 1.6, 1.5, stage, "ice_gem", "ice_rim", **ICY)
    # ---- the hammer: a stone in two iron frames
    a, b, r = X + 1.6, X + 6.0 * k, 2.1 * k
    block = P.box((a, C - r, Z - 2.0 * k), (b, C + r, Z + 2.0 * k), "stone", name="hammer")
    if stage >= 2:
        P.decal(block, ("north", "south"), "ice_rune", runes=(1,), **ICY)
    for i, x in enumerate((a + .3, b - 1.1)):
        P.box((x, C - r - .25, Z - 2.0 * k - .25), (x + .6, C + r + .25, Z + 2.0 * k + .25), "steel", name="hammer band", share="hammer band", panel=False)
        if stage >= 4 and not icon:
            P.box((x + .21, C - r - .33, Z - 2.33), (x + .39, C + r + .33, Z + 2.33), "ice_rim", name="lit band", share="lit band", drop=("east", "west"), **ICY)
    P.box((b - .1, C - 1.5 * k, Z - 1.4 * k), (b + .35, C + 1.5 * k, Z + 1.4 * k), "steel", name="hammer face", base=.7, rivets=True, panel=False)
    # ---- the pick: a steel socket, a claw of ice that bends down, a steel core in it
    P.box((X - 3.0, C - 1.45 * k, Z - 1.3), (X - 1.5, C + 1.45 * k, Z + 1.3), "steel", name="socket", panel=False)
    q = np.array([X - 2.6, C + .1, Z])
    ice = 3 - min(stage, 3)                                       # how many of its three parts are still steel
    for i, (L, g, w, d) in enumerate(((2.6, 90, 2.0, 1.7), (2.4, 112.5, 1.6, 1.4), (2.2, 135, 1.2, 1.0))):
        L, w = L * k, w * k
        gap = .6 if stage >= 5 else 0
        if i < ice:
            K.slat(P, q, g, (-.3, L), (-w / 2, w / 2), (Z - d / 2, Z + d / 2), "steel", name=f"pick{i}", panel=False)
        else:
            K.slat(P, q, g, (gap if gap else -.3, L + gap * .4), (-w / 2, w / 2), (Z - d / 2, Z + d / 2), "ice", name=f"pick{i}", rise=(i * .28, i * .28 + .28), **ICY)
            K.slat(P, q, g, (-.2, L + gap + (.1 if i < 2 else -.1)), (-w * .36, w * .36), (Z - d * .33, Z + d * .33), "steel", name=f"pick core{i}", panel=False, open=True)
        if stage >= 4 and i < 2:                                  # a thorn on its back; loose, it floats over it
            at = q + way(g) * (gap + L * .7) + way(g - 90) * (w / 2 - .1)
            if stage == 4:
                cold(P, grow, tuple(at), g - 45, [(1.3 - .2 * i, .9, .8), (1.0 - .1 * i, .5, .45)], f"thorn{i}")
            else:
                cold(P, shard, tuple(at + way(g - 45) * 1.7), g - 45, 2.1 - .2 * i, .95 - .1 * i, f"thorn{i}")
        q = q + way(g) * (L + gap)
    along, turn = T.direction(135)
    P.spike(tuple(q + way(135) * (.5 if stage >= 5 else 0)), [(1.1 * k, .75 * k, .54), (.8 * k, .4 * k, .36)], turn, "z", along, mat="ice", tint=None, name="pick tip")
    # ---- the spade: a steel blade on a short neck, broad and blunt, ground bright at its edge
    w, y, top = 5.8 * k, C + 3.1, C + 3.1 + 4.0 * k
    ground = dict(base=.8, line=2) if icon else dict(base=.6)
    P.box((X - .85, C + 1.7, Z - .85), (X + .85, y + .2, Z + .85), "steel", name="neck", panel=False)
    P.box((X - w / 2 - .2, y, Z - .65), (X + w / 2 + .2, y + .65, Z + .65), "steel", name="shoulder", panel=False)
    P.box((X - w / 2, y + .5, Z - .2), (X + w / 2, top, Z + .2), "whet", name="spade", drop=("up", "down"), grow=(1, 1), rise=(0, .5), **{**ground, "line": 0})
    P.box((X - .8, y + .5, Z - .45), (X + .8, top - .9 * k, Z + .45), "steel", name="spade rib", panel=False)
    blade(P, X, top, w, 1.5 * k, 1.7 * k, (Z - .26, Z + .26), "whet", "spade edge", rise=(.5, 1), **ground)
    if stage >= 2:
        P.box((X - .3, C + 3.5, Z - .54), (X + .3, top + .6 * k, Z + .54), "ice_vein", name="spade vein", **ICY)
    if stage >= 4:
        up = 0.35 if stage == 4 else 1.4
        blade(P, X, top + up, w + (.5 if stage == 4 else .2), 1.6, .8, (Z - .32, Z + .32), "ice_edge", "ice edge", over="keen", rise=(.1, 1), line=3 if icon else 1, **ICY)
    if stage >= 4:
        for s in (1, -1):
            if stage == 4:
                cold(P, grow, ((a + b) / 2 + .1, C + s * (r - .1), Z), 90 - 90 * s, [(1.0, 1.5, 1.5), (.9, .85, .85)], f"stud{s}")
            else:
                cold(P, shard, (b + 1.5, C + s * (r + 1.2), Z), -45 if s > 0 else -135, 2.3, 1.1, f"stud{s}")
    return P.named()


def multitool_display(stage):
    return K.handheld_display(K.lying_middle(multitool(stage, "idle")), 0, (.52, .51, .5, .5, .49)[stage - 1], .8, turned=-6, lean=12,
                              move=((1.8, 1.8, 1.8, 1.8, 2.3)[stage - 1], 0, 0))


# ============================================================================================ what build.py draws

STAGES = (1, 2, 3, 4, 5)
IDLE = ("idle",)
KINDS = {
    "sword": dict(states=IDLE, make=sword, display=sword_display, up="y", icons={"": "idle"}, yaw=0, fill=(1, 1, 1, 1, 1), flush=True),
    "battleaxe": dict(states=IDLE, make=battleaxe, display=battleaxe_display, up="y", icons={"": "idle"}, yaw=0, fill=(1, 1, 1, 1, 1)),
    "multitool": dict(states=IDLE, make=multitool, display=multitool_display, up="y", icons={"": "idle"}, yaw=0, fill=(1, 1, 1, 1, 1), flush=True),
}
