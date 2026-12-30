"""Toolkit for 3D weapons as vanilla JSON element models (bows and crossbows, one module per set beside this file).

The frame every weapon is built in, upright (the display transforms turn it): the arrow flies to -X, the limbs run along
+-Y, the string lies on the +X side, the middle is (8, 8, 8) and the thickness runs along Z. A crossbow's top (its groove
and bolt) faces +Z. Vanilla's sprites lie on the diagonal instead, so a display rotation here is vanilla's with 45 less
about z.

What vanilla's format allows (1.21.1, and every later version): coordinates -16..32, a rotation of 0, +-22.5 or +-45
degrees about one axis for each element. Everything else is built from that:
- ``limb``, a chain of boxes, each starting where the last ended;
- ``line``, a thin line (a string half): at an angle that is not legal, two pieces at the legal ones on either side of it;
- ``spike``, a crystal: boxes that taper toward the tip.

Light. The game lights an item's faces by direction (0.4 plus two lights from above) and never by its own shape, so ambient
occlusion is painted into the texture. ``light`` marks an element that glows. Every state is written as two files, its body
and its glow (``<state>_glow``): where the loader can (NeoForge's composite model), the glow is drawn without the light by
direction, as the armour's glow layer is; drawn plainly it is only as bright as the night lets a lit face be. Its light
stands in both forms: ``light_emission`` (vanilla's key since 1.21.3) and ``neoforge_data`` (NeoForge 1.21.1).
The two files are two draws, the glow the first of them: nothing glowing may lie in a body face's plane (``decal`` stands
0.04 off it), and what glows is opaque where the body lies behind it.

Colour. A tinted element (``tint=1``) is painted grey and gets the weapon's element colour in the game, so one model
serves all four elements. A product can only darken, so a tinted face alone never reaches white; ``over`` lays a second,
untinted face exactly on the first (the same corners, so the same depth: the later one wins, as an item sprite's layers do)
that carries the white edges and sparkles.

Texture. All draw states of a weapon's stage share one square texture. A part keeps its name in every state, and with it
its place on the texture; a part that changes its length (a string) shows a piece of its longest form. What is the same
twice is painted once: the two sides of a part that lies evenly about the middle (a bow's north and south, a crossbow's up
and down), and the mirror image of a part that asks for it (``twin``).

Shaders are the armour's (mats.py): they get an armorlib ``Ctx``, whose light falls from +Y. A crossbow's top is +Z, so its
sheet turns the Ctx first (``up="z"``); ``c.raw`` is the Ctx in the model's own frame, for what follows a part's growth."""
import io
import json
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [os.path.join(HERE, "..", "armor")]
import armorlib as al  # noqa: E402

ROOT = os.path.abspath(os.path.join(HERE, "..", "..", ".."))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "celestialascent")
PREVIEW = os.path.join(HERE, "preview")

DENSITY = 4                       # texels for each model pixel
ANGLES = (-45, -22.5, 0, 22.5, 45)
BUDGET = {5: (140, 720)}            # the most elements and quads of a state, by stage
BUDGET_ELSE = (125, 650)
RAD = math.pi / 180

# A face's corners in vanilla's order (FaceInfo): the first is (s 0, t 0) on the texture, the second (0, 1), the last (1, 0).
CORNERS = {
    "down": lambda a, b: [(a[0], a[1], b[2]), (a[0], a[1], a[2]), (b[0], a[1], a[2]), (b[0], a[1], b[2])],
    "up": lambda a, b: [(a[0], b[1], a[2]), (a[0], b[1], b[2]), (b[0], b[1], b[2]), (b[0], b[1], a[2])],
    "north": lambda a, b: [(b[0], b[1], a[2]), (b[0], a[1], a[2]), (a[0], a[1], a[2]), (a[0], b[1], a[2])],
    "south": lambda a, b: [(a[0], b[1], b[2]), (a[0], a[1], b[2]), (b[0], a[1], b[2]), (b[0], b[1], b[2])],
    "west": lambda a, b: [(a[0], b[1], a[2]), (a[0], a[1], a[2]), (a[0], a[1], b[2]), (a[0], b[1], b[2])],
    "east": lambda a, b: [(b[0], b[1], b[2]), (b[0], a[1], b[2]), (b[0], a[1], a[2]), (b[0], b[1], a[2])]}
NORMALS = {"up": (0, 1, 0), "down": (0, -1, 0), "north": (0, 0, -1), "south": (0, 0, 1), "west": (-1, 0, 0),
           "east": (1, 0, 0)}
FACES = tuple(NORMALS)
SWAP = tuple({a: b, b: a} for a, b in (("west", "east"), ("down", "up"), ("north", "south")))    # by mirrored axis


def turn(axis, deg):
    """The rotation matrix of ``deg`` degrees about an axis, as a model element turns."""
    c, s = math.cos(deg * RAD), math.sin(deg * RAD)
    return np.array({"x": [[1, 0, 0], [0, c, -s], [0, s, c]], "y": [[c, 0, s], [0, 1, 0], [-s, 0, c]],
                     "z": [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[axis])


# ============================================================================================ elements

class El:
    """One element. ``mat`` names its shader, ``over`` (or None) the shader of the untinted face laid exactly on it.
    ``drop``: the faces it does not draw. ``share``: parts of one such name show the same texels (the pieces of a line).
    ``twin``: whose mirror image it is (part, axes), if it shows that part's texels."""

    def __init__(self, lo, hi, mat, ang=0.0, org=(8, 8, 8), axis="z", light=False, tint=None, over=None, drop=(), name=None,
                 share=None, twin=None, **params):
        self.lo, self.hi = np.minimum(lo, hi).astype(float), np.maximum(lo, hi).astype(float)
        self.mat, self.ang, self.org, self.axis = mat, float(ang), np.array(org, float), axis
        self.light, self.tint, self.over, self.drop = light, tint, over, set(drop)
        self.name, self.share, self.twin, self.params = name or mat, share, twin, params
        assert self.ang in ANGLES, (self.name, ang)
        assert self.lo.min() >= -16 and self.hi.max() <= 32, (self.name, self.lo, self.hi)

    def matrix(self):
        """4x4: the element's turn about its origin."""
        r = turn(self.axis, self.ang)
        m = np.eye(4)
        m[:3, :3], m[:3, 3] = r, self.org - r @ self.org
        return m

    def world(self, p):
        return (np.asarray(p, float) - self.org) @ turn(self.axis, self.ang).T + self.org

    def corners(self):
        return self.world([(x, y, z) for x in (self.lo[0], self.hi[0]) for y in (self.lo[1], self.hi[1])
                           for z in (self.lo[2], self.hi[2])])

    def faces(self):
        """The faces drawn: not dropped, and with an area."""
        for f in FACES:
            if f in self.drop:
                continue
            c = [np.array(q, float) for q in CORNERS[f](self.lo, self.hi)]
            if np.linalg.norm(c[3] - c[0]) > 1e-6 and np.linalg.norm(c[1] - c[0]) > 1e-6:
                yield f, c

    def mirrored(self, axis, twin):
        """Its mirror image about the plane 8 of an axis (0 x, 1 y, 2 z); ``twin``: with its texels, mirrored too."""
        lo, hi, org = self.lo.copy(), self.hi.copy(), self.org.copy()
        lo[axis], hi[axis], org[axis] = 16 - self.hi[axis], 16 - self.lo[axis], 16 - self.org[axis]
        ang = self.ang if "xyz"[axis] == self.axis else -self.ang
        swap = SWAP[axis]
        params = dict(self.params)
        if "grow" in params and params["grow"][0] == axis:
            params["grow"] = (axis, -params["grow"][1])
        of, axes = self.twin or (self.share or self.name, ())
        return El(lo, hi, self.mat, ang + 0.0, org, self.axis, self.light, self.tint, self.over,
                  {swap.get(f, f) for f in self.drop}, f"{self.name}~{'xyz'[axis]}", self.share,
                  (of, (*axes, axis)) if twin else None, **params)


class Parts(list):
    """The elements of one state, in drawing order."""

    def box(self, lo, hi, mat, **kw):
        self.append(El(lo, hi, mat, **kw))
        return self[-1]

    def mid(self, c, size, mat, **kw):
        """A box by its middle; it turns about its middle unless told otherwise."""
        c, h = np.array(c, float), np.array(size, float) / 2
        kw.setdefault("org", c)
        return self.box(c - h, c + h, mat, **kw)

    def decal(self, el, faces, mat, **kw):
        """Paint on some faces of an element (a rune), a hair off them: transparent where it shows nothing."""
        kw.setdefault("name", el.name + "/" + mat)
        self.append(El(el.lo - 0.04, el.hi + 0.04, mat, el.ang, el.org, el.axis, drop=set(FACES) - set(faces), open=True,
                       **{**el.params, **kw}))
        return self[-1]

    def limb(self, p, segs, up, make):
        """A chain in the x-y plane from ``p``: ``segs`` = [(length, angle)], the angle from straight up (or down, for
        ``up`` = -1), positive away from the string. ``make(i, start, length, angle)`` adds one segment's boxes. Returns
        the end of every segment, the start first."""
        p = np.array([p[0], p[1], 8.0])
        pts = [p]
        for i, (length, ang) in enumerate(segs):
            make(i, p, length, ang * up)
            p = p + turn("z", ang * up) @ np.array([0, length * up, 0])
            pts.append(p)
        return pts

    def spike(self, base, segs, ang, axis="z", along=(0, 1, 0), mat="crystal", over="shine", name="spike", sink=0.4, lit=True, tint=1, **kw):
        """A crystal growing from ``base``: ``segs`` = [(length, width, depth)], each on top of the last. ``along`` is the
        box's own direction (a unit axis), turned by ``ang`` about ``axis``. The last one carries the overlay ``over``.
        ``tint`` None: it glows in its material's own colour. ``lit`` False: a point of the material ``mat`` that neither glows
        nor is tinted."""
        glow = dict(light=True, tint=tint) if lit else {}
        over = over if lit else None
        a = np.array(along, float)
        k = int(np.argmax(np.abs(a)))
        u, v = [i for i in range(3) if i != k]
        at = -sink
        whole = sum(s[0] for s in segs)
        done = 0.0
        for i, (length, w, d) in enumerate(segs):
            lo, hi = np.array(base, float), np.array(base, float)
            lo[u] -= w / 2
            hi[u] += w / 2
            lo[v] -= d / 2
            hi[v] += d / 2
            e0, e1 = at, done + length
            lo[k] += min(a[k] * e0, a[k] * e1)
            hi[k] += max(a[k] * e0, a[k] * e1)
            back = {(1, 1): "down", (1, -1): "up", (0, 1): "west", (0, -1): "east", (2, 1): "north", (2, -1): "south"}[(k, int(a[k]))]
            self.box(lo, hi, mat, ang=ang, org=base, axis=axis, over=over if i == len(segs) - 1 else None, drop=(back,),
                     name=f"{name}{i}", grow=(k, int(a[k])), rise=(max(done, 0) / whole, (done + length) / whole), **glow, **kw)
            done += length
            at = done
        end = np.array(base, float) + a * whole
        return (end - base) @ turn(axis, ang).T + base

    def line(self, a, b, z, t, mat, name, sides=(), **kw):
        """A thin line from a to b (x, y) at depth z, ``t`` thick. At an angle the format does not have it takes two pieces, the
        flatter one first: from a it runs along the nearest legal angle below, then along the next one to b. ``sides``: faces it does
        not draw."""
        a, b = np.array(a, float), np.array(b, float)
        d = b - a
        up = 1 if d[1] >= 0 else -1
        true = -math.degrees(math.atan2(d[0], d[1])) if up > 0 else math.degrees(math.atan2(d[0], -d[1]))
        run = lambda g: (turn("z", g) @ np.array([0, up, 0]))[:2]
        near = min(ANGLES, key=lambda g: abs(g - true))
        if abs(near - true) < 1e-3:
            legs = [(near, float(np.linalg.norm(d)))]
        else:
            g0, g1 = sorted(sorted(ANGLES, key=lambda g: abs(g - true))[:2], key=abs)
            l0, l1 = np.linalg.solve(np.stack([run(g0), run(g1)], 1), d)
            legs = [(g0, float(l0)), (g1, float(l1))]
        p = a
        for i, (g, length) in enumerate(legs):
            lap = 0.06 if len(legs) > 1 else 0.0                    # no gap at the bend
            y0, y1 = sorted((p[1] - lap * up, p[1] + (length + lap) * up))
            self.box((p[0] - t / 2, y0, z - t / 2), (p[0] + t / 2, y1, z + t / 2), mat, ang=g, org=(p[0], p[1], z), name=f"{name}{i}",
                     drop=("up", "down", *sides), **kw)
            p = p + run(g) * length

    def mirror(self, parts, axis, twin=lambda e: e.light):
        """Adds the mirror images of some parts (0 x, 1 y, 2 z). ``twin``: which of them show their original's texels
        mirrored (a crystal's light follows its growth; a plate's falls from above, so its image is painted on its own)."""
        self.extend([e.mirrored(axis, bool(twin(e))) for e in parts])

    def named(self):
        """Every part's name once: a name used again gets a number, so the states of a weapon agree on it. (Name the parts
        of a half before it is mirrored: a twin asks for its original by name.)"""
        seen = {}
        for e in self:
            n = seen.get(e.name, 0)
            seen[e.name] = n + 1
            if n:
                e.name = f"{e.name}#{n}"
        return self


# ============================================================================================ texture

class Sheet:
    """The one texture of all states of a weapon at a stage, and the place of every face on it."""

    def __init__(self, states, shaders, density=DENSITY, ao=0.8, size=128, up="y"):
        self.states, self.shaders, self.d, self.size, self.up = states, shaders, density, size, up
        self.even = 2 if up == "y" else 1                         # the axis across the weapon: its two sides look the same
        self.master = {}                                          # (part, face) -> (state, element) of its longest form
        for st, parts in states.items():
            for e in parts:
                for f, c in e.faces():
                    k, turned = self.place(e, f)
                    if turned:
                        continue
                    area = np.linalg.norm(c[3] - c[0]) * np.linalg.norm(c[1] - c[0])
                    if k not in self.master or area > self.master[k][2] + 1e-9:
                        self.master[k] = (st, e, area)
        self.boxes = {st: self._boxes(parts) for st, parts in states.items()}
        self._hidden()
        self._pack()
        self._paint(ao)

    def place(self, e, f):
        """Whose texels a face shows: ((part, face), the axes it is mirrored about on the way there)."""
        part, turned = e.share or e.name, []
        if e.twin:
            part, axes = e.twin
            for axis in axes:
                f = SWAP[axis].get(f, f)
                turned.append(axis)
        k = self.even
        if f == ("north" if k == 2 else "down") and (not e.ang or e.axis == "xyz"[k]) and abs(e.lo[k] + e.hi[k] - 16) < 1e-6:
            f = SWAP[k][f]
            turned.append(k)
        if f == "west" and e.params.get("alike"):                 # a haft: its back looks as its front does
            f = "east"
            turned.append(0)
        return (part, f), turned

    @staticmethod
    def _boxes(parts):
        out = []
        for e in parts:
            m = e.matrix()
            w = e.corners()
            out.append((e, m, np.linalg.inv(m), e.lo, e.hi, w.min(0), w.max(0)))
        return out

    def _hidden(self):
        """A face that lies whole inside other parts is not drawn. What glows hides nothing of the body: that file has no holes
        when it is drawn alone."""
        for st, parts in self.states.items():
            solid = [b for b in self.boxes[st] if min(b[4] - b[3]) > 0.05 and not b[0].params.get("open")]
            for e in parts:
                m = e.matrix()
                for f, c in list(e.faces()):
                    n = m[:3, :3] @ np.array(NORMALS[f], float)
                    s, t = np.meshgrid(np.linspace(0.02, 0.98, 9), np.linspace(0.02, 0.98, 9))
                    p = c[0] + s.reshape(-1, 1) * (c[3] - c[0]) + t.reshape(-1, 1) * (c[1] - c[0])
                    p = e.world(p) + n * 0.03
                    left = np.ones(len(p), bool)
                    for o, _, inv, lo, hi, _, _ in solid:
                        if o is e or o.light and not e.light:
                            continue
                        q = p @ inv[:3, :3].T + inv[:3, 3]
                        left &= ~np.all((q > lo) & (q < hi), axis=1)
                    if not left.any():
                        e.drop.add(f)
        drawn = {self.place(e, f)[0] for parts in self.states.values() for e in parts for f, _ in e.faces()}
        self.master = {k: v for k, v in self.master.items() if k in drawn}

    def flush(self, hair=0.05, deep=4):
        """For parts that meet at an angle: they differ a hair in thickness, or their broad sides would share a plane, and the end
        face of the thicker one shows along the joint as a bright thread. Leaves out such faces of the body: whole inside other
        parts but for a rim of at most ``hair``, under which the neighbour reaches ``deep`` times as far as the rim is high, so that
        nobody looks through (but for a third of a unit: on the outside of a bend two parts only touch). The texture stays as it
        is. A weapon asks for it (``flush`` in its KINDS) once it has been looked at from all sides."""
        for st, parts in self.states.items():
            solid = [b for b in self.boxes[st] if min(b[4] - b[3]) > 0.05 and not b[0].params.get("open") and not b[0].light]
            for e in (e for e in parts if not e.light):
                for f, c in list(e.faces()):
                    size = np.array([np.linalg.norm(c[3] - c[0]), np.linalg.norm(c[1] - c[0])])
                    grid = np.meshgrid(*(np.linspace(0.01, 0.99, max(9, int(v / 0.08) + 1)) for v in size))
                    at = np.stack([g.ravel() for g in grid], 1)

                    def inside(at, depth=0.0):
                        p = e.world(c[0] + at[:, :1] * (c[3] - c[0]) + at[:, 1:] * (c[1] - c[0]) + np.array(NORMALS[f]) * (0.03 - depth))
                        hit = np.zeros(len(p), bool)
                        for o, _, inv, lo, hi, _, _ in solid:
                            if o is not e:
                                q = p @ inv[:3, :3].T + inv[:3, 3]
                                hit |= np.all((q > lo) & (q < hi), axis=1)
                        return hit

                    left, shallow = np.nonzero(~inside(at))[0], 0
                    if len(left) == len(at):
                        continue
                    for step in (0.6 * hair, hair):
                        for way in ((1, 0), (0, 1), (1, 1)):          # from the rim toward the middle of the face
                            near = at[left] + np.clip(0.5 - at[left], -step / size, step / size) * way
                            hit = inside(near)
                            thin = at[left[hit]][~inside(near[hit], 0.03 + deep * step)]
                            shallow = max([shallow] + [len(np.unique(thin[:, 1 - k])) for k in (0, 1) if way[k]])
                            left = left[~hit]
                    if not len(left) and shallow * 0.08 < 0.33:
                        e.drop.add(f)

    def _pack(self):
        """Places every face (and its overlay's) on the texture: tallest first, each as high up as it fits."""
        want = []
        for (part, f), (st, e, _) in self.master.items():
            c = [np.array(q, float) for q in CORNERS[f](e.lo, e.hi)]
            w = max(1, round(np.linalg.norm(c[3] - c[0]) * self.d))
            h = max(1, round(np.linalg.norm(c[1] - c[0]) * self.d))
            for layer in ((0, 1) if e.over else (0,)):
                want.append((part, f, layer, w, h))
        self.rect = {}
        sky = np.zeros(self.size, int)
        for part, f, layer, w, h in sorted(want, key=lambda r: (-r[4], -r[3], r[0], r[1], r[2])):
            assert w <= self.size, (part, f, w)
            tops = [int(sky[x:x + w].max()) for x in range(self.size - w + 1)]
            waste = [tops[x] * w - int(sky[x:x + w].sum()) for x in range(len(tops))]
            x = min(range(len(tops)), key=lambda i: (tops[i] + h, waste[i], i))
            y = tops[x]
            assert y + h <= self.size, f"the texture is full at {part} {f}: {sum(r[3] * r[4] for r in want)} texels of {self.size ** 2}"
            self.rect[part, f, layer] = (x, y, w, h)
            sky[x:x + w] = y + h
        self.used = sum(r[3] * r[4] for r in want) / self.size ** 2

    def uv(self, e, f, layer):
        """The texels a face shows (u0, v0, u1, v1): its part's whole place, or as much of it as the part is long now."""
        (part, g), turned = self.place(e, f)
        _, m, _ = self.master[part, g]
        x, y, w, h = self.rect[part, g, layer]
        mc = [np.array(q, float) for q in CORNERS[g](m.lo, m.hi)]
        su, sv = mc[3] - mc[0], mc[1] - mc[0]
        ec = [np.array(q, float) - (e.lo + e.hi) / 2 for q in CORNERS[f](e.lo, e.hi)]
        mid = (m.lo + m.hi) / 2
        out = []
        for q in (ec[0], ec[2]):
            for axis in turned:
                q[axis] = -q[axis]
            q = q + mid - mc[0]
            out.append((min(1.0, max(0.0, q @ su / (su @ su))), min(1.0, max(0.0, q @ sv / (sv @ sv)))))
        (s0, t0), (s1, t1) = out
        return x + s0 * w, y + t0 * h, x + s1 * w, y + t1 * h

    def _paint(self, strength):
        self.img = np.zeros((self.size, self.size, 4), np.uint8)
        painter = al.Painter(None, self.shaders, strength)
        for (part, f), (st, e, _) in self.master.items():
            boxes = [b for b in self.boxes[st] if min(b[4] - b[3]) > 0.05 and not b[0].params.get("open") or b[0] is e]
            i = next(k for k, b in enumerate(boxes) if b[0] is e)
            index = next(k for k, o in enumerate(self.states[st]) if o is e)
            for layer in ((0, 1) if e.over else (0,)):
                x, y, tw, th = self.rect[part, f, layer]
                c = [np.array(q, float) for q in CORNERS[f](e.lo, e.hi)]
                gi, gj = np.meshgrid(np.arange(tw), np.arange(th))
                gi, gj = gi.ravel(), gj.ravel()
                s, t = (gi + 0.5) / tw, (gj + 0.5) / th
                k = al.Ctx()
                k.cube, k.face, k.index = e, f, index
                k.p = c[0] + s[:, None] * (c[3] - c[0]) + t[:, None] * (c[1] - c[0])
                k.pw = e.world(k.p)
                k.n = np.array(NORMALS[f], float)
                k.nw = turn(e.axis, e.ang) @ k.n
                k.s, k.t, k.i, k.j, k.tw, k.th, k.N = s, t, gi, gj, tw, th, len(gi)
                k.lo, k.hi, k.params = e.lo, e.hi, e.params
                k.ao, k.buried = painter._ao(k.pw, k.nw, boxes[i][1], f, i, boxes)
                k.raw = k
                rgb, a, _ = self.shaders[e.over if layer else e.mat](k if self.up == "y" else self._turned(k))
                self.img[y + gj, x + gi, :3] = np.clip(np.broadcast_to(rgb, (k.N, 3)), 0, 255).astype(np.uint8)
                self.img[y + gj, x + gi, 3] = np.broadcast_to(np.asarray(a), (k.N,)).astype(np.uint8)
        # An overlay or decal face with nothing on it is not drawn.
        self.blank = {k for k, (x, y, w, h) in self.rect.items() if not self.img[y:y + h, x:x + w, 3].any()}

    @staticmethod
    def _turned(k):
        """The Ctx with +Z up: x stays, y' = z, z' = -y; its texels' rows and columns run as that frame's side faces do."""
        c = al.Ctx()
        c.__dict__.update(k.__dict__)
        w = lambda v: np.stack([v[..., 0], v[..., 2], -v[..., 1]], -1)
        c.p, c.pw, c.n, c.nw = w(k.p), w(k.pw), w(k.n), w(k.nw)
        a, b = w(k.lo), w(k.hi)
        c.lo, c.hi = np.minimum(a, b), np.maximum(a, b)
        c.face = {"south": "up", "north": "down", "up": "north", "down": "south"}.get(k.face, k.face)
        if k.face == "up":
            c.j, c.t = k.th - 1 - k.j, 1 - k.t
        elif k.face in ("east", "west"):
            flip = k.face == "west"
            c.i, c.s, c.tw, c.th = k.j, k.t, k.th, k.tw
            c.j, c.t = (k.tw - 1 - k.i, 1 - k.s) if flip else (k.i, k.s)
        return c

    def quads(self, state):
        """What is drawn of a state, in order: (element, face, corners in the model, texels, tint, light)."""
        for e in self.states[state]:
            for layer in ((0, 1) if e.over else (0,)):
                for f, c in e.faces():
                    if (*self.place(e, f)[0], layer) in self.blank:
                        continue
                    yield e, layer, f, e.world(c), self.uv(e, f, layer), None if layer else e.tint, e.light

    def model(self, state, texture, display, glow):
        """A state's model file: its body, or what glows on it."""
        k = 16 / self.size
        els = {}
        for e, layer, f, _, uv, tint, light in self.quads(state):
            if light != glow:
                continue
            d = els.get((id(e), layer))
            if d is None:
                d = {"from": [num(v) for v in e.lo], "to": [num(v) for v in e.hi]}
                if e.ang:
                    d["rotation"] = {"angle": num(e.ang), "axis": e.axis, "origin": [num(v) for v in e.org]}
                if light:
                    d["light_emission"] = 15
                    d["neoforge_data"] = {"block_light": 15, "sky_light": 15}
                d["faces"] = {}
                els[id(e), layer] = d
            q = {"uv": [num(v * k) for v in uv], "texture": "#t"}
            if tint is not None:
                q["tintindex"] = tint
            d["faces"][f] = q
        return {"textures": {"t": texture, "particle": texture}, "display": display, "elements": list(els.values())}


def num(v):
    v = round(float(v), 4)
    return int(v) if v.is_integer() else v


def write_png(path, im):
    """The picture, with a palette if it has at most 256 colours and that is smaller: texel for texel the same, and the game reads both."""
    im = im.convert("RGBA")
    pictures = [(im, {})]
    argb = np.asarray(im).reshape(-1, 4)[:, [3, 0, 1, 2]]          # the clear colours first: only they need their alpha written down
    colours, at = np.unique(argb, axis=0, return_inverse=True)
    if len(colours) <= 256:
        small = Image.fromarray(at.reshape(im.height, im.width).astype(np.uint8))
        small.putpalette(colours[:, 1:].tobytes())
        pictures.append((small, {"optimize": True, "transparency": colours[:, 0].tobytes().rstrip(b"\xff")}))
    files = []
    for picture, how in pictures:
        b = io.BytesIO()
        picture.save(b, "PNG", **how)
        assert Image.open(io.BytesIO(b.getvalue())).convert("RGBA").tobytes() == im.tobytes(), path
        files.append(b.getvalue())
    with open(path, "wb") as f:
        f.write(min(files, key=len))


def write_model(path, m):
    """One element a line: the files stay small and their changes readable."""
    os.makedirs(os.path.dirname(path), exist_ok=True)
    c = lambda v: json.dumps(v, separators=(",", ":"))
    disp = ",\n".join(f"  {json.dumps(k)}:{c(v)}" for k, v in m["display"].items())
    els = ",\n".join("  " + c(e) for e in m["elements"])
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(f'{{\n"textures":{c(m["textures"])},\n"display":{{\n{disp}\n}},\n"elements":[\n{els}\n]\n}}\n')


# ============================================================================================ checks

def coplanar(parts, sheet, state, gap=0.025, wide=0.08):
    """Faces of two parts that look the same way, lie within ``gap`` of one plane and overlap: they would flicker in the
    game. An overlay is meant to lie on its part (the same corners), and the pieces of one line look the same: neither counts."""
    q = [(e, f, c, np.cross(c[1] - c[0], c[3] - c[0])) for e, layer, f, c, _, _, _ in sheet.quads(state) if layer == 0]
    out = []
    n = np.array([v[3] / np.linalg.norm(v[3]) for v in q])
    o = np.array([v[2][0] for v in q])
    for i in range(len(q)):
        same = (n[i + 1:] @ n[i] > 0.9995) & (np.abs((o[i + 1:] - o[i]) @ n[i]) < gap)
        for j in np.nonzero(same)[0] + i + 1:
            a, b = q[i], q[j]
            if a[0] is b[0] or a[0].share and a[0].share == b[0].share:
                continue
            u = a[2][3] - a[2][0]
            u = u / np.linalg.norm(u)
            v = np.cross(n[i], u)
            pa, pb = [np.stack([w[2] @ u, w[2] @ v], 1) for w in (a, b)]
            depth = 9.0
            for poly in (pa, pb):                                 # separating axes: how deep the two overlap
                for k in range(4):
                    e = poly[(k + 1) % 4] - poly[k]
                    ax = np.array([-e[1], e[0]]) / np.linalg.norm(e)
                    sa, sb = pa @ ax, pb @ ax
                    depth = min(depth, min(sa.max(), sb.max()) - max(sa.min(), sb.min()))
            if depth > wide:
                out.append((a[0].name, a[1], b[0].name, b[1], round(depth, 2)))
    return out


def check(sheet, label, stage):
    """The rules every weapon keeps; returns its counts for each state."""
    counts = {}
    most, most_quads = BUDGET.get(stage, BUDGET_ELSE)
    for st, parts in sheet.states.items():
        quads = list(sheet.quads(st))
        drawn = len({(id(q[0]), q[1]) for q in quads})
        assert len({e.name for e in parts}) == len(parts), f"{label} {st}: a name twice"
        assert len(parts) <= most, f"{label} {st}: {len(parts)} elements"
        assert len(quads) <= most_quads, f"{label} {st}: {len(quads)} quads"
        fights = coplanar(parts, sheet, st)
        assert not fights, f"{label} {st}: faces in one plane: {fights[:8]} ({len(fights)})"
        counts[st] = (len(parts), drawn, len(quads))
    return counts


# ============================================================================================ display transforms

def middle(parts):
    """The middle of what a state fills."""
    p = np.concatenate([e.corners() for e in parts])
    return (p.min(0) + p.max(0)) / 2


def bow_display(mid, first=0.68, third=0.9, ground=0.42, frame=0.82):
    """Vanilla's bow, 45 less about z (more in the left hand, whose y and z turn the other way). In a frame and on the ground
    it is smaller, as it is almost twice as long as a sprite, and its own middle (``mid``) is in the middle there. It lies lower
    on the ground, as the game lifts a model that is picked by its perspective twice as high."""
    s = lambda k: [k] * 3

    def centred(rotation, scale, up=0.0):
        v = R(*rotation)[:3, :3] @ ((np.array(mid) - 8) * -scale)
        return {"rotation": rotation, "translation": [round(float(k), 2) + 0.0 for k in (v[0], v[1] + up, v[2])], "scale": s(scale)}
    return {"thirdperson_righthand": {"rotation": [-80, 260, -85], "translation": [-1, -2, 2.5], "scale": s(third)},
            "thirdperson_lefthand": {"rotation": [-80, -280, 85], "translation": [-1, -2, 2.5], "scale": s(third)},
            "firstperson_righthand": {"rotation": [0, -90, -20], "translation": [1.13, 3.2, 1.13], "scale": s(first)},
            "firstperson_lefthand": {"rotation": [0, 90, 20], "translation": [1.13, 3.2, 1.13], "scale": s(first)},
            "ground": centred([0, 0, -45], ground, 0.5),
            "head": {"rotation": [0, 180, -45], "translation": [0, 13, 7], "scale": s(1)},
            "fixed": centred([0, 180, -45], frame)}


def crossbow_display(mid, first=0.68, third=0.9, ground=0.42, frame=0.82, low=0.0):
    """``low``: how much lower it is held in first person, for one whose tips reach far."""
    d = bow_display(mid, first, third, ground, frame)
    # A crossbow with a real stock would stand in the fist: it is pushed back and lifted, so that the hand lies at the trigger
    # and the stock on the forearm, where vanilla's flat one lies.
    d["thirdperson_righthand"].update(rotation=[-90, 0, -105], translation=[1.1, 2.1, 0.4])
    d["thirdperson_lefthand"].update(rotation=[-90, 0, 75], translation=[1.1, 2.1, 0.4])
    held = [1.13, round(3.2 - low, 2), 1.13]
    d["firstperson_righthand"].update(rotation=[-90, 0, -100], translation=held)
    d["firstperson_lefthand"].update(rotation=[-90, 0, 80], translation=held)
    return d


# ============================================================================================ a renderer as the game draws

def T(x, y, z):
    m = np.eye(4)
    m[:3, 3] = (x, y, z)
    return m


def R(*xyz):
    m = np.eye(4)
    m[:3, :3] = turn("x", xyz[0]) @ turn("y", xyz[1]) @ turn("z", xyz[2])
    return m


def S(x, y=None, z=None):
    return np.diag([x, x if y is None else y, x if z is None else z, 1.0])


def shown(d, left=False):
    """An item's display transform (ItemTransform.apply): model blocks about the middle -> the hand."""
    k = -1 if left else 1
    x, y, z = (v / 16 for v in d.get("translation", (0, 0, 0)))
    a, b, c = d["rotation"]
    return T(k * x, y, z) @ R(a, k * b, k * c) @ S(*d["scale"])


def first_person(kind, pull=None, charged=False, left=False):
    """The hand's transform (ItemInHandRenderer.renderArmWithItem), a full draw or load at ``pull`` 1."""
    k = -1 if left else 1
    m = T(k * 0.56, -0.52, -0.72)
    if pull is None:
        return T(k * -0.641864, 0, 0) @ m @ R(0, k * 10, 0) if charged else m
    if kind == "bow":
        m = m @ T(k * -0.2785682, 0.18344387, 0.15731531) @ R(-13.935, 0, 0) @ R(0, k * 35.3, 0)
        f = min(1, (pull * pull + 2 * pull) / 3)
    else:
        m = m @ T(k * -0.4785682, -0.094387, 0.05731531) @ R(-11.935, 0, 0) @ R(0, k * 65.3, 0)
        f = min(1, pull)
    return m @ R(0, 0, k * -9.785) @ T(0, 0, f * 0.04) @ S(1, 1, 1 + f * 0.2) @ R(0, k * -45, 0)


LIGHTS = [np.array(v) / np.linalg.norm(v) for v in ((0.2, 1.0, -0.7), (-0.2, 1.0, 0.7))]


def light_of(n):
    return min(1.0, 0.4 + 0.6 * sum(max(0.0, float(v @ n)) for v in LIGHTS))


def quads_of(sheet, state, tint):
    """A state's quads for ``render``: corners in blocks about the middle, texture, texels, colour."""
    col = np.array(tint, float) / 255
    return [(c / 16 - 0.5, sheet.img, uv, col if t is not None else np.ones(3), lit) for _, _, _, c, uv, t, lit in sheet.quads(state)]


def box_quads(lo, hi, colour):
    """A plain box (blocks), for an arm or a wall beside the weapon."""
    tex = np.zeros((1, 1, 4), np.uint8)
    tex[0, 0] = (*colour, 255)
    return [(np.array(CORNERS[f](lo, hi), float), tex, (0, 0, 1, 1), np.ones(3), False) for f in FACES]


def sprite_quads(name, colour=None):
    """A vanilla item sprite as the game extrudes it (one box for each pixel), for comparison."""
    im = vanilla(name)
    out = []
    for y in range(16):
        for x in range(16):
            if im[y, x, 3] > 25:
                for f in FACES:
                    c = np.array(CORNERS[f]((x, 15 - y, 7.5), (x + 1, 16 - y, 8.5)), float) / 16 - 0.5
                    out.append((c, im, (x, y, x + 1, y + 1), np.ones(3), False))
    return out


def vanilla(name):
    import io
    import zipfile
    jar = os.path.expanduser("~/.gradle/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar")
    with zipfile.ZipFile(jar) as z:
        return np.array(Image.open(io.BytesIO(z.read(f"assets/minecraft/textures/item/{name}.png"))).convert("RGBA"))


def render(quads, view, w, h, focal=None, scale=None, bg=(104, 118, 140, 255), ss=1, flat=False, dark=1.0):
    """Quads (corners, texture, texels, colour, glows) through ``view`` (4x4, blocks; the eye at 0 looks to -z) as the game
    draws an item: sorted by the distance of their middles, each blended over what is there and written to the depth
    buffer. ``focal`` in pixels, or ``scale`` in pixels for a block without perspective. ``dark``: the world's light on what
    does not glow. ``flat``: no light by direction."""
    w, h = w * ss, h * ss
    focal, scale = focal and focal * ss, scale and scale * ss
    col = np.zeros((h, w, 4))
    col[:] = np.array(bg, float) if len(bg) == 4 else (*bg, 255)
    col[..., 3] /= 255
    depth = np.full((h, w), np.inf)
    todo = []
    for c, tex, uv, tint, lit in quads:
        v = np.asarray(c) @ view[:3, :3].T + view[:3, 3]
        d = np.linalg.norm(v.mean(0)) if focal else -v.mean(0)[2]
        todo.append((d, v, tex, uv, tint, lit))
    for _, v, tex, uv, tint, lit in sorted(todo, key=lambda q: -q[0]):
        if focal and (v[:, 2] > -0.05).any():
            continue
        iz = 1 / -v[:, 2] if focal else np.ones(4)
        k = focal * iz if focal else np.full(4, scale)
        sx, sy = w / 2 + v[:, 0] * k, h / 2 - v[:, 1] * k
        n = np.cross(v[1] - v[0], v[2] - v[0])
        n = n / (np.linalg.norm(n) + 1e-12)
        sh = 1.0 if lit else (1.0 if flat else light_of(n)) * dark
        u0, v0, u1, v1 = uv
        us, vs = np.array([u0, u0, u1, u1], float), np.array([v0, v1, v1, v0], float)
        zz = -v[:, 2]
        for tr in ([0, 1, 2], [0, 2, 3]):
            x, y = sx[tr], sy[tr]
            den = (y[1] - y[2]) * (x[0] - x[2]) + (x[2] - x[1]) * (y[0] - y[2])
            if den > -1e-9:                                       # turned away (the screen's y runs down)
                continue
            x0, x1 = int(max(0, x.min())), int(min(w - 1, x.max() + 1))
            y0, y1 = int(max(0, y.min())), int(min(h - 1, y.max() + 1))
            if x0 > x1 or y0 > y1:
                continue
            gy, gx = np.mgrid[y0:y1 + 1, x0:x1 + 1]
            px, py = gx + 0.5, gy + 0.5
            a = ((y[1] - y[2]) * (px - x[2]) + (x[2] - x[1]) * (py - y[2])) / den
            b = ((y[2] - y[0]) * (px - x[2]) + (x[0] - x[2]) * (py - y[2])) / den
            ins = (a >= -1e-6) & (b >= -1e-6) & (a + b <= 1 + 1e-6)
            if not ins.any():
                continue
            wt = np.stack([a, b, 1 - a - b], -1) * iz[tr]
            s = wt.sum(-1)
            wt = wt / np.where(np.abs(s) < 1e-12, 1, s)[..., None]
            z = wt @ zz[tr]
            tx = np.clip((wt @ us[tr]).astype(int), 0, tex.shape[1] - 1)
            ty = np.clip((wt @ vs[tr]).astype(int), 0, tex.shape[0] - 1)
            tx = np.clip(tx, int(min(u0, u1)), max(int(min(u0, u1)), math.ceil(max(u0, u1)) - 1))
            ty = np.clip(ty, int(min(v0, v1)), max(int(min(v0, v1)), math.ceil(max(v0, v1)) - 1))
            q = tex[ty, tx].astype(float)
            al_ = q[..., 3] / 255
            sub = depth[y0:y1 + 1, x0:x1 + 1]
            ok = ins & (al_ >= 0.1) & (z <= sub * (1 + 1e-7))
            sub[ok] = z[ok]
            dst = col[y0:y1 + 1, x0:x1 + 1]
            rgb = q[..., :3] * tint * sh
            t = al_[ok][:, None]
            old, olda = dst[ok][:, :3], dst[ok][:, 3:]
            na = t + olda * (1 - t)
            dst[ok] = np.concatenate([(rgb[ok] * t + old * olda * (1 - t)) / na, na], 1)
    out = col.copy()
    out[..., 3] *= 255
    if ss > 1:
        a = out[..., 3:] / 255
        p = np.concatenate([out[..., :3] * a, a], -1).reshape(h // ss, ss, w // ss, ss, 4).mean((1, 3))
        out = np.concatenate([p[..., :3] / np.maximum(p[..., 3:], 1e-6), p[..., 3:] * 255], -1)
    return Image.fromarray(out.clip(0, 255).round().astype(np.uint8), "RGBA")


FOV = 70


def in_hand(sheet, state, display, kind, tint, w=480, h=270, pull=None, charged=False, left=False, extra=(), **kw):
    """A state in first person at a screen of w by h."""
    side = "firstperson_lefthand" if left else "firstperson_righthand"
    m = first_person(kind, pull, charged, left) @ shown(display[side], left)
    return render(quads_of(sheet, state, tint) + list(extra), m, w, h, focal=h / 2 / math.tan(FOV / 2 * RAD), **kw)


def on_arm(quads, display, w=300, h=340, yaw=0, pitch=0, arm=(0, 0, 0), left=False, scale=150, body=True, **kw):
    """Quads of a weapon in the hand of a standing player (ItemInHandLayer), the arm turned by ``arm`` (radians as the
    player model's xRot, yRot, zRot), seen from ``yaw`` (0 the player's front) and ``pitch`` degrees."""
    k = 1 if left else -1
    limb = T(k * 5 / 16, 2 / 16, 0) @ R(0, 0, arm[2] / RAD) @ R(0, arm[1] / RAD, 0) @ R(arm[0] / RAD, 0, 0)
    hand = limb @ R(-90, 0, 0) @ R(0, 180, 0) @ T((-1 if left else 1) / 16, 0.125, -0.625)
    m = hand @ shown(display["thirdperson_lefthand" if left else "thirdperson_righthand"], left)
    out = [(np.asarray(q[0]) @ m[:3, :3].T + m[:3, 3], *q[1:]) for q in quads]
    skin, shirt = (150, 110, 88), (0, 128, 128)
    x0 = -1 if left else -3
    parts = [(limb, (x0, -2, -2), (x0 + 4, 10, 2), skin)]
    if body:
        other = T(-k * 5 / 16, 2 / 16, 0)
        parts += [(other, (-1 if not left else -3, -2, -2), (3 if not left else 1, 10, 2), skin),
                  (np.eye(4), (-4, 0, -2), (4, 12, 2), shirt), (np.eye(4), (-4, -8, -4), (4, 0, 4), (110, 78, 60))]
    for t, lo, hi, c in parts:
        for q in box_quads(np.array(lo) / 16, np.array(hi) / 16, c):
            out.append((np.asarray(q[0]) @ t[:3, :3].T + t[:3, 3], *q[1:]))
    # the player model hangs upside down (scale -1, -1, 1): two mirrors, so the faces keep their winding
    view = T(0, 0, -4) @ R(pitch, 0, 0) @ R(0, yaw + 180, 0) @ np.diag([-1.0, -1.0, 1.0, 1.0]) @ T(0, -0.35, 0)
    return render(out, view, w, h, scale=scale, **kw)


# ============================================================================================ inventory icons

def icon(sheet, state, yaw=0, fill=1.0, size=32, fine=16, outline=(16, 14, 18), contrast=1.35, lift=14):
    """The flat icon of a state, lying on the diagonal as vanilla's sprites do, turned a little about its own upright axis by
    ``yaw``, as large as fits, or ``fill`` of that: (what is not tinted, what the element tints in grey). Each icon pixel belongs to what covers
    most of it, a dark line runs round the whole."""
    n = size * fine
    view = R(0, 0, -45) @ R(0, yaw, 0)
    p = np.concatenate([q[0] for q in quads_of(sheet, state, (0, 0, 0))]) @ view[:3, :3].T
    lo, hi = p.min(0), p.max(0)
    scale = (size - 2.6) * fill * fine / max(hi[:2] - lo[:2])
    view = T(-(lo[0] + hi[0]) / 2, -(lo[1] + hi[1]) / 2, -8) @ view
    shot = lambda tint: np.array(render(quads_of(sheet, state, [tint] * 3), view, n, n, scale=scale, bg=(0, 0, 0, 0)),
                                 float).reshape(size, fine, size, fine, 4).transpose(0, 2, 1, 3, 4).reshape(size, size, -1, 4)
    full, dark = shot(255), shot(0)
    solid = full[..., 3] > 127
    glow = solid & ((full[..., :3] - dark[..., :3]).sum(-1) > 0.5 * full[..., :3].sum(-1))
    cover, share = solid.mean(-1), glow.sum(-1) / np.maximum(solid.sum(-1), 1)
    on, lit = cover >= 0.42, share >= 0.42
    mean = lambda m: (full[..., :3] * m[..., None]).sum(-2) / np.maximum(m.sum(-1), 1)[..., None]
    base, gem = np.zeros((size, size, 4)), np.zeros((size, size, 4))
    body = mean(solid & ~glow)
    grey = mean(glow).mean(-1)
    b, g = on & ~lit, on & lit
    base[b, :3] = (body[b] - 100) * contrast + 100 + lift
    gem[g, :3] = np.clip((grey[g][:, None] - 190) * contrast + 190 + lift, 90, 255)
    base[b, 3] = gem[g, 3] = 255
    near = np.zeros_like(on)
    for dy, dx in ((0, 1), (0, -1), (1, 0), (-1, 0)):
        near |= np.roll(np.roll(on, dy, 0), dx, 1)
    line = near & ~on
    base[line] = (*outline, 255)
    assert not (on[0].any() or on[-1].any() or on[:, 0].any() or on[:, -1].any()), f"{state}: the icon runs into its edge"
    return [Image.fromarray(v.clip(0, 255).round().astype(np.uint8), "RGBA") for v in (base, gem)]


def tinted(base, gem, tint):
    """An icon as the inventory shows it."""
    g = np.array(gem, float)
    g[..., :3] *= np.array(tint, float) / 255
    out = base.copy()
    out.alpha_composite(Image.fromarray(g.round().astype(np.uint8), "RGBA"))
    return out


# ============================================================================================ previews

def label(im, text, colour=(255, 255, 255, 255)):
    ImageDraw.Draw(im).text((6, 4), text, fill=colour)
    return im


def grid(rows, pad=4, bg=(30, 32, 40, 255)):
    """Rows of pictures on one sheet."""
    w = max(sum(i.width + pad for i in r) for r in rows) + pad
    h = sum(max(i.height for i in r) + pad for r in rows) + pad
    out = Image.new("RGBA", (w, h), bg)
    y = pad
    for r in rows:
        x = pad
        for i in r:
            out.alpha_composite(i, (x, y))
            x += i.width + pad
        y += max(i.height for i in r) + pad
    return out


# ============================================================================================ more to build with

def toward(deg):
    """A direction in the x-y plane, ``deg`` from +Y toward -X (any multiple of 22.5): a box's own axis and its legal turn."""
    deg = (deg + 180) % 360 - 180
    if -45 <= deg <= 45:
        return (0, 1, 0), deg
    if 45 < deg <= 135:
        return (-1, 0, 0), deg - 90
    if -135 <= deg < -45:
        return (1, 0, 0), deg + 90
    return (0, -1, 0), deg - 180 if deg > 0 else deg + 180


def slat(P, p, deg, run, side, z, mat, **kw):
    """A box in the x-y plane that runs from ``p`` toward ``deg``: ``run`` = (from, to) along that way, ``side`` = (from, to)
    across it (at 0 degrees from -X to +X, the string's side), ``z`` = (from, to). It knows which way it grows (``grow``; None: it
    does not)."""
    along, ang = toward(deg)
    k, sign = (0, along[0]) if along[0] else (1, along[1])
    lo, hi = np.array([p[0], p[1], z[0]], float), np.array([p[0], p[1], z[1]], float)
    a, b = np.array(run, float) * sign, np.array(side, float) * (sign if k else -sign)
    lo[k], hi[k] = p[k] + a.min(), p[k] + a.max()
    lo[1 - k], hi[1 - k] = p[1 - k] + b.min(), p[1 - k] + b.max()
    if kw.setdefault("grow", (k, sign)) is None:
        del kw["grow"]
    return P.box(lo, hi, mat, ang=ang + 0.0, org=(p[0], p[1], (z[0] + z[1]) / 2), axis="z", **kw)


def recoloured(shader, old, new):
    """A shader of another set in this one's colours: each colour of its palette ``old`` becomes ``new``'s of the same rank."""
    def painted(c):
        rgb, a, g = shader(c)
        rgb = np.broadcast_to(rgb, (c.N, 3))
        i = np.abs(rgb[:, None] - np.asarray(old)[None]).sum(-1).argmin(1)
        return np.asarray(new, float)[np.round(i * (len(new) - 1) / (len(old) - 1)).astype(int)], a, g
    return painted


# ============================================================================================ swords and tools

# Upright as the bows are: the point or the head at +Y, an axe's edge toward -X (in the hand that is forward), the broad sides
# +-Z. Vanilla's own display (item/handheld), for a sprite on its diagonal:
HANDHELD = {"thirdperson_righthand": {"rotation": [0, -90, 55], "translation": [0, 4, 0.5], "scale": [0.85] * 3},
            "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": [0.68] * 3}}
GRIP = 0.8                                                        # how high the middle of a vanilla sword's grip is, set upright


def euler(m):
    """The display rotation [x, y, z] of a matrix (x about the outside, z first), in degrees."""
    y = math.asin(max(-1.0, min(1.0, m[0, 2])))
    if abs(m[0, 2]) > 1 - 1e-9:                                   # a quarter turn about y: x and z turn about one axis
        x, z = 0.0, math.atan2(m[1, 0], m[1, 1])
    else:
        x, z = math.atan2(-m[1, 2], m[2, 2]), math.atan2(-m[0, 1], m[0, 0])
    return [round(v / RAD, 2) + 0.0 for v in (x, y, z)]


def lying_middle(parts):
    """The middle of what a weapon fills when it lies on its diagonal, as it does in a frame and on the ground."""
    m = R(0, 0, -45)[:3, :3]
    p = np.concatenate([e.corners() for e in parts]) @ m.T
    return (p.min(0) + p.max(0)) / 2 @ m


def handheld_display(mid, grip, first=0.68, third=0.85, ground=0.42, frame=0.82, turned=0.0, lean=0.0, move=(0, 0, 0)):
    """Vanilla's handheld display, 45 less about z, for a weapon of any length: the middle of its grip (at the height ``grip``)
    lies in the hand where a vanilla sword's does. In first person ``turned`` turns it about its own length, so that the broad side
    faces the player more than the edge does, ``lean`` leans its top toward the middle of the screen, and ``move`` shifts it
    (right, up, toward the player). The left hand is the right one's mirror image. Ground and frame as the bows, ``mid`` in the
    middle there."""
    d = bow_display(mid, first, third, ground, frame)

    def pose(name, scale, turned=0.0, lean=0.0, by=(0, 0, 0)):
        van = HANDHELD[name + "_righthand"]
        r = R(0, 0, lean) @ R(*van["rotation"]) @ R(0, 0, -45) @ R(0, turned, 0)
        at = np.array(van["translation"]) + (R(*van["rotation"]) @ R(0, 0, -45))[:3, 1] * (GRIP - 8) * van["scale"][0]
        at = [round(float(v), 2) + 0.0 for v in at - r[:3, 1] * (grip - 8) * scale + np.array(by)]
        left = np.diag([-1.0, 1, 1, 1]) @ r @ np.diag([1.0, 1, -1, 1])
        x, y, z = euler(left)
        d[name + "_righthand"] = {"rotation": euler(r), "translation": at, "scale": [scale] * 3}
        d[name + "_lefthand"] = {"rotation": [x, 0.0 - y, 0.0 - z], "translation": at, "scale": [scale] * 3}
    pose("thirdperson", third)
    pose("firstperson", first, turned, lean, move)
    return d


def swing(t, left=False):
    """The hand's transform at ``t`` of a swing, 0 to 1 (ItemInHandRenderer: applyItemArmTransform, applyItemArmAttackTransform)."""
    k, q = -1 if left else 1, math.sqrt(t) * math.pi
    f, g = math.sin(t * t * math.pi), math.sin(q)
    return (T(k * -0.4 * g, 0.2 * math.sin(2 * q), -0.2 * math.sin(t * math.pi)) @ T(k * 0.56, -0.52, -0.72)
            @ R(0, k * (45 - 20 * f), 0) @ R(0, 0, k * -20 * g) @ R(-80 * g, 0, 0) @ R(0, k * -45, 0))


def held(quads, display, w=480, h=270, t=0.0, left=False, **kw):
    """Quads of a weapon (or of a vanilla sprite) in first person at ``t`` of a swing."""
    m = swing(t, left) @ shown(display["firstperson_lefthand" if left else "firstperson_righthand"], left)
    return render(quads, m, w, h, focal=h / 2 / math.tan(FOV / 2 * RAD), **kw)


def point(P, tip, deg, length, w, z, mat, name, fine=None, square=0.6, **kw):
    """The point of a blade in the x-y plane, its ``tip`` toward ``deg`` (a multiple of 90): two slats of the width ``w`` whose
    outer edges run back 22.5 degrees to either side, ``length`` from where they would meet, and a square on its corner before
    them. ``fine``: a narrower pair of slats of that width before the first, for a sharper point. ``z`` = (from, to); the second slat of
    a pair shows the first one's texels, and each part is a hair thinner than the last. The slats grow outward, so their light
    lies on the edge. The square has two such edges, +X and +Y in its own frame (``corner``); half its diagonal is ``square`` widths
    of the slats behind it, at sin 22.5 its corners lie on their edges and stand out nowhere. What lies between the slats is for the
    blade's ridge. Returns half the width at their ends."""
    way = lambda g: turn("z", g) @ np.array([0.0, 1, 0])
    k = 22.5 * RAD
    last = fine or w
    root = np.array([tip[0], tip[1], 0]) + way(deg) * last * (math.cos(k) - math.sin(k))     # where the two edges would meet
    t = 0.0
    for width, end, part in ((w, length, ""), (fine, w, " fine"))[:2 if fine else 1]:
        for s in (1, -1):
            along, _ = toward(deg + 180 + 22.5 * s)
            a = 0 if along[0] else 1
            out = 1 if (along[a] > 0) == (s < 0) else -1          # the side of the slat that looks outward
            slat(P, root, deg + 180 + 22.5 * s, (width, end), (0, width) if s > 0 else (-width, 0), (z[0] + t, z[1] - t), mat,
                 grow=(1 - a, out if a else -out), name=name + part + " b" * (s < 0), twin=None if s > 0 else (name + part, (1 - a,)), **kw)
            t += 0.04
    r = square * last
    c = np.array([tip[0], tip[1], (z[0] + z[1]) / 2]) - way(deg) * r
    P.mid(c, (r * math.sqrt(2), r * math.sqrt(2), z[1] - z[0] - 2 * t), mat, ang=45, name=name + " tip", grow=(1, 1), corner=True,
          **{**kw, "rise": (0.5, 1)})
    return length * math.sin(k)


def tooth(P, base, run, w, z, mat, name, side=1, **kw):
    """A shallow tooth on an edge that runs along the y axis: ``base`` its middle on the edge, ``run`` its length, ``side`` 1 for
    +X, -1 for -X; its two flanks lie 22.5 degrees off the edge and are ``w`` wide. The second flank shows the first one's texels."""
    out, leg = run / 2 * math.tan(22.5 * RAD), run / 2 / math.cos(22.5 * RAD)
    apex = (base[0] + side * out, base[1])
    for t, way in ((0, 22.5 * side), (0.04, 180 - 22.5 * side)):  # up and back to the edge, down and back to it
        across = (-w, 0) if (t == 0) == (side > 0) else (0, w)
        slat(P, apex, way, (-0.04, leg), across, (z[0] + t, z[1] - t), mat, grow=(0, side), name=name + " b" * (t > 0),
             twin=(name, (1,)) if t else None, **kw)
