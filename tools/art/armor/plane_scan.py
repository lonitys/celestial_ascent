"""Two scans of the armour geos.

One-sided planes: for every zero-thickness armour cube, the opaque texel count of its two big faces in each texture.
GeckoLib bakes both quads; if one face is transparent the plane vanishes from that side, which geo_preview does not show
(it skips texels of low alpha, so the opaque twin always wins). Pairs with one face empty, or whose counts differ by more
than a quarter, are suspicious (a stage IV/V plane too).

Coplanar faces: two faces of different cubes that face the same way, whose planes lie within 0.05 px of each other and
whose polygons overlap with an area (their common part wider than 0.05 px every way: cubes that only touch along a line
do not count), in the rest pose (bone and cube rotations and inflate included: rotated cubes are compared as world-space
polygons). In game the depth buffer cannot tell such faces apart, so they flicker (z-fighting), which the software
previews do not show. Three tiers, by how the two cubes move:
- as one, under the same main bone (the eight armour bones, whose parts move together): always a failure, a rule that
  asks no texel;
- as one, across a leg and its boot (GeckoLib's armour renderer sets both from the same leg of the player model): two
  pieces, drawn together only when both are worn; a failure when both faces have an opaque texel in their overlap (in
  any of the set's textures), a warning otherwise, since a face with nothing to draw there cannot flicker;
- lined up in the rest pose only: the head, the body and both legs, each leg with its boot, as a player standing still
  and looking straight ahead holds them (the body lines up with the legs as the two legs do; on an armour stand GeckoLib
  draws the head 1 px lower); a warning when both faces have an opaque texel in their overlap, nothing otherwise, since
  the parts move apart in play.
Only pairs with a cube of a stage IV/V bone count: stage I-III's own pairs are frozen content. A part is laid more than
0.05 px off its neighbour's plane, the check's threshold (0.1 px where it can; a nudge, armorlib.Cube).

python -I tools/art/armor/plane_scan.py [ASSETS_DIR] (run from the repository's root); exit 1 when any plane pair is
suspicious or any stage IV/V pair is coplanar (warnings aside)."""
import json
import math
import os
import sys
from collections import namedtuple

import numpy as np
from PIL import Image

A = sys.argv[1] if len(sys.argv) > 1 else os.path.join("src", "main", "resources", "assets", "celestialascent")
PAIRS = {0: ("west", "east"), 1: ("up", "down"), 2: ("north", "south")}   # zero axis -> the two faces that remain


def rects(uv, size):
    u, v = uv
    w, h, d = (math.floor(s + 1e-6) for s in size)
    return {"west": (u, v + d, d, h), "north": (u + d, v + d, w, h), "east": (u + d + w, v + d, d, h),
            "south": (u + d + w + d, v + d, w, h), "up": (u + d, v, w, d), "down": (u + d + w, v, w, d)}


SETS = {"titan": ["", "_frost", "_tide", "_storm", "_magma"], "imperial": [""], "stellar": [""], "void": [""],
        "ascendant": [""]}


def texture(key, var):
    return np.array(Image.open(os.path.join(A, "textures", "item", "armor", f"{key}_armor{var}.png")).convert("RGBA"))


bad = total = 0
for key, variants in SETS.items():
    with open(os.path.join(A, "geo", "item", "armor", f"{key}_armor.geo.json"), encoding="utf-8") as f:
        g = json.load(f)["minecraft:geometry"][0]
    tw = g["description"]["texture_width"]
    for var in variants:
        tex = texture(key, var)
        k = tex.shape[1] // tw
        for b in g["bones"]:
            for i, c in enumerate(b.get("cubes", [])):
                z = [ax for ax in range(3) if math.floor(c["size"][ax] + 1e-6) == 0]
                if not z:
                    continue
                total += 1
                f1, f2 = PAIRS[z[0]]
                r = rects(c["uv"], c["size"])
                n = []
                for face in (f1, f2):
                    u, v, w, h = r[face]
                    n.append(int((tex[int(v * k):int((v + h) * k), int(u * k):int((u + w) * k), 3] > 0).sum()))
                if (n[0] == 0) != (n[1] == 0) or abs(n[0] - n[1]) > 0.25 * max(n):
                    bad += 1
                    print(f"ONE-SIDED? {key}{var} {b['name']}#{i} {f1}={n[0]} {f2}={n[1]}")
print(f"{total} plane faces-pairs checked, {bad} suspicious")

# ------------------------------------------------------------------ coplanar faces of the stage IV/V parts
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import geo_preview as gp  # noqa: E402

GAP = 0.05        # planes this close (px) count as one
OVERLAP = 0.05    # the faces' common part must be wider than this (px) every way


def late(name):
    return name.startswith(("stage4_", "stage5_"))


def ccw(poly):
    """The polygon (n, 2) counter-clockwise."""
    x, y = poly[:, 0], poly[:, 1]
    area = 0.5 * float(np.dot(x, np.roll(y, -1)) - np.dot(y, np.roll(x, -1)))
    return poly if area >= 0 else poly[::-1]


def left_of(q, a, e):
    """Whether the point q lies on the left of (or on) the line through a along e."""
    return e[0] * (q[1] - a[1]) - e[1] * (q[0] - a[0]) >= -1e-9


def cut(p, q, a, e):
    """Where the segment p-q crosses the line through a along e."""
    d = q - p
    den = e[0] * d[1] - e[1] * d[0]
    t = (e[1] * (p[0] - a[0]) - e[0] * (p[1] - a[1])) / den if abs(den) > 1e-12 else 0.0
    return p + t * d


def clip(subject, window):
    """Sutherland-Hodgman: the part of the convex polygon subject inside the convex counter-clockwise polygon window."""
    out = list(subject)
    for i in range(len(window)):
        a, e = window[i], window[(i + 1) % len(window)] - window[i]
        pts, out = out, []
        for j in range(len(pts)):
            p, q = pts[j], pts[(j + 1) % len(pts)]
            if left_of(q, a, e):
                if not left_of(p, a, e):
                    out.append(cut(p, q, a, e))
                out.append(q)
            elif left_of(p, a, e):
                out.append(cut(p, q, a, e))
        if not out:
            break
    return np.array(out)


def width(poly):
    """The convex polygon's least width (the least, over its edges, of its extent across that edge); 0 below 3 points."""
    best = math.inf
    for i in range(len(poly) if len(poly) >= 3 else 0):
        e = poly[(i + 1) % len(poly)] - poly[i]
        ln = math.hypot(e[0], e[1])
        if ln > 1e-9:
            across = (poly - poly[i]) @ (np.array([-e[1], e[0]]) / ln)
            best = min(best, float(across.max() - across.min()))
    return 0.0 if best == math.inf else best


# GeckoLib's armour renderer sets each main bone from one part of the player model, the boots from the legs: a boot's
# cubes move with its leg's
PART = {"armorRightBoot": "armorRightLeg", "armorLeftBoot": "armorLeftLeg"}
# The parts that line up in the rest pose only, by group (keyed by part, so a boot goes with its leg; one group, a
# player standing still and looking straight ahead), each group's label, and how far the renderer stands each part off
# the geo's place there, in px along x: the player model's legs stand at x = +-1.9, the armour's at +-2 (the right leg
# on the -x side), so each is drawn 0.1 px nearer the middle.
REST = {"armorHead": "still", "armorBody": "still", "armorRightLeg": "still", "armorLeftLeg": "still"}
REST_LABEL = {"still": "the head, the body and the legs (a player standing still, looking straight ahead)"}
REST_SHIFT = {"armorRightLeg": 0.1, "armorLeftLeg": -0.1}

# A face of a cube: its bone, the cube's index in it, the face's name, its corners (4, 3) in the rest pose, its unit
# normal and plane offset, its main bone and its UV rect
Face = namedtuple("Face", "bone cube face corners normal offset main rect")


def part(main_bone):
    return PART.get(main_bone, main_bone)


def inside(pts, poly):
    """Which of the points (n, 2) lie in the convex counter-clockwise polygon (m, 2) (its border included)."""
    ok = np.ones(len(pts), dtype=bool)
    for i in range(len(poly)):
        a, e = poly[i], poly[(i + 1) % len(poly)] - poly[i]
        ok &= e[0] * (pts[:, 1] - a[1]) - e[1] * (pts[:, 0] - a[0]) >= -1e-9
    return ok


def samples(poly, step=0.02):
    """Points of the convex counter-clockwise polygon (m, 2): a grid of the given step inside it, its corners and its
    centroid (so a sliver narrower than a texel still meets the texels it covers)."""
    lo, hi = poly.min(0), poly.max(0)
    gx, gy = np.meshgrid(np.arange(lo[0], hi[0] + step, step), np.arange(lo[1], hi[1] + step, step))
    grid = np.c_[gx.ravel(), gy.ravel()]
    return np.vstack([grid[inside(grid, poly)], poly, poly.mean(0, keepdims=True)])


def opaque_at(corners, rect, tex, k, pts):
    """Whether the face (its corners in plane coordinates (4, 2), in gp.cube_faces' order, and its UV rect) has an opaque
    texel of tex (k texels a UV unit) at any of the points (n, 2)."""
    u, v, w, h = rect
    nw, nh = int(round(w * k)), int(round(h * k))
    if nw <= 0 or nh <= 0:
        return False
    st = np.linalg.solve(np.c_[corners[1] - corners[0], corners[3] - corners[0]], (pts - corners[0]).T).T
    col = np.clip(np.floor(st[:, 0] * nw).astype(int), 0, nw - 1)
    row = np.clip(np.floor(st[:, 1] * nh).astype(int), 0, nh - 1)
    return bool((tex[int(round(v * k)) + row, int(round(u * k)) + col, 3] > 0).any())


def coplanar(key):
    """The stage IV/V pairs of same-facing, overlapping faces of different cubes, planes within GAP, by tier (see the
    module): (failing pairs, leg/boot warnings, rest-pose warnings), each a list of (face, face, gap, width, what)."""
    geo = gp.load_geo(os.path.join(A, "geo", "item", "armor", f"{key}_armor.geo.json"))
    mats = gp.bone_matrices(geo)
    parent = {b["name"]: b.get("parent") for b in geo["bones"]}
    texes = [texture(key, var) for var in SETS[key]]
    scales = [t.shape[1] // geo["tw"] for t in texes]   # texels a UV unit

    def main(n):
        while parent.get(n) in parent:
            n = parent[n]
        return n

    faces = []
    for b in geo["bones"]:
        mb = main(b["name"])
        shift = np.array([REST_SHIFT.get(part(mb), 0.0), 0.0, 0.0])   # one per part: its own pairs keep their places
        for ci, c in enumerate(b.get("cubes", [])):
            for face, pw, _uv, r, n in gp.cube_faces(c, gp.cube_matrix(mats[b["name"]], c)):
                if np.linalg.norm(np.cross(pw[1] - pw[0], pw[3] - pw[0])) > 1e-9:
                    pw = pw + shift
                    faces.append(Face(b["name"], ci, face, pw, n, float(n @ pw[0]), mb, r))
    normals = np.array([f.normal for f in faces])
    offsets = np.array([f.offset for f in faces])
    hits, warned, rest = [], [], []
    for i, f in enumerate(faces):
        near = np.nonzero((normals @ f.normal > 1 - 1e-6) & (np.abs(offsets - f.offset) <= GAP + 1e-6))[0]
        for j in near:
            g = faces[j]
            if j <= i or (g.bone, g.cube) == (f.bone, f.cube) or not (late(f.bone) or late(g.bone)):
                continue
            one = part(g.main) == part(f.main)
            lined = not one and REST.get(part(f.main)) is not None and REST.get(part(f.main)) == REST.get(part(g.main))
            if not (one or lined):
                continue
            e1 = (f.corners[1] - f.corners[0]) / np.linalg.norm(f.corners[1] - f.corners[0])
            e2 = np.cross(f.normal, e1)
            project = lambda q: np.stack([(q - f.corners[0]) @ e1, (q - f.corners[0]) @ e2], axis=-1)  # noqa: E731
            common = clip(ccw(project(g.corners)), ccw(project(f.corners)))
            wide = width(common)
            if wide <= OVERLAP:
                continue
            gap = abs(g.offset - f.offset)
            if g.main == f.main:
                hits.append((f, g, gap, wide, None))
                continue
            # each face opaque somewhere in the overlap, asked one face at a time: it errs strict (a texel of one face
            # beside, not over, a texel of the other still counts)
            pts = samples(ccw(common))
            both = any(opaque_at(project(f.corners), f.rect, t, k, pts)
                       and opaque_at(project(g.corners), g.rect, t, k, pts) for t, k in zip(texes, scales))
            if one:
                (hits if both else warned).append((f, g, gap, wide, None))
            elif both:
                rest.append((f, g, gap, wide, REST_LABEL[REST[part(f.main)]]))
    return hits, warned, rest


def name(face):
    return f"{face.bone}#{face.cube} {face.face}"


close = warn = 0
for key in SETS:
    hits, warned, rest = coplanar(key)
    for f, g, gap, wide, _ in hits:
        print(f"COPLANAR {key} {name(f)} ~ {name(g)}: {gap:.3f} px apart, {wide:.2f} px wide")
    for f, g, gap, wide, _ in warned:
        print(f"WARNING {key} {name(f)} ~ {name(g)}: {gap:.3f} px apart, {wide:.2f} px wide, a leg and its boot "
              f"with no opaque texel on both faces in the overlap")
    for f, g, gap, wide, what in rest:
        print(f"WARNING {key} {name(f)} ~ {name(g)}: {gap:.3f} px apart, {wide:.2f} px wide, both faces opaque in the "
              f"overlap, lined up in the rest pose only: {what}")
    exact = sum(1 for h in hits if h[2] < 1e-6)
    print(f"{key}: {len(hits)} coplanar stage IV/V face pairs ({exact} exact, {len(hits) - exact} near), "
          f"{len(warned) + len(rest)} warning(s) ({len(warned)} leg/boot, {len(rest)} rest pose)")
    close += len(hits)
    warn += len(warned) + len(rest)
print(f"{close} coplanar stage IV/V face pairs (moving as one, same facing, planes within {GAP} px, overlapping), "
      f"{warn} warning(s)")
sys.exit(1 if bad or close else 0)
