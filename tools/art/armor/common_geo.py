"""Geometry helpers shared by the armor set builders (Bedrock coords: y up, front -Z, model right -X)."""
import numpy as np

import armorlib as al


def mirror_rot(rot):
    if rot is None:
        return None
    return [rot[0], -rot[1], -rot[2]]


def cube(bone, origin, size, mat, inflate=0.0, rot=None, pivot=None, **params):
    return bone.cube(origin, size, mat, inflate, pivot if rot is not None else None, rot, **params)


def mirror_cube(origin, size, rot=None, pivot=None):
    o = [-(origin[0] + size[0]), origin[1], origin[2]]
    pv = None if pivot is None else [-pivot[0], pivot[1], pivot[2]]
    return o, mirror_rot(rot), pv


def mirror_params(params):
    """A part's params for its mirror image on the other side: a ``nudge`` (armorlib.Cube) mirrored in x."""
    if "nudge" not in params:
        return params
    dx, dy, dz = params["nudge"]
    return dict(params, nudge=(-dx, dy, dz))


def sym(br, bl, origin, size, mat, inflate=0.0, rot=None, pivot=None, **params):
    """Add a cube to the right-side bone and its mirror to the left-side bone (a ``nudge`` mirrored too)."""
    if rot is not None and pivot is None:
        pivot = [origin[0] + size[0] / 2, origin[1] + size[1] / 2, origin[2] + size[2] / 2]
    a = cube(br, origin, size, mat, inflate, rot, pivot, side=-1, **params)
    o, r, pv = mirror_cube(origin, size, rot, pivot)
    b = cube(bl, o, size, mat, inflate, r, pv, side=1, **mirror_params(params))
    return a, b


def sym_spike(br, bl, base, direction, length, width, mat, **kw):
    """A spike (armorlib.Bone.spike) on the right-side bone and its mirror on the left-side bone (a ``nudge`` mirrored too)."""
    a = br.spike(base, direction, length, width, mat, side=-1, **kw)
    b = bl.spike([-base[0], base[1], base[2]], [-direction[0], direction[1], direction[2]], length, width, mat,
                 side=1, **mirror_params(kw))
    return a, b


def boxc(bone, center, size, mat, inflate=0.0, rot=None, pivot=None, **params):
    c = np.asarray(center, dtype=float)
    s = np.asarray(size, dtype=float)
    o = c - s / 2
    if rot is not None and pivot is None:
        pivot = c
    return cube(bone, o.tolist(), s.tolist(), mat, inflate, rot, pivot, **params)


def sym_boxc(br, bl, center, size, mat, inflate=0.0, rot=None, pivot=None, **params):
    c = np.asarray(center, dtype=float)
    s = np.asarray(size, dtype=float)
    o = (c - s / 2).tolist()
    if rot is not None and pivot is None:
        pivot = c.tolist()
    return sym(br, bl, o, s.tolist(), mat, inflate, rot, pivot, **params)


def diamond(bone, center, size, mat, spin=(0, 0, 45), **params):
    """A small cube rotated 45 degrees (gem / star point look)."""
    return boxc(bone, center, size, mat, rot=list(spin), **params)


def cross_sprite(bone, base, direction, length, width, mat, spin=0.0, **params):
    """Two crossed zero-thickness planes along `direction` from `base` (amethyst-cluster style shard).
    Plane A lies in the local XY plane (painted on 'north'), plane B in the local ZY plane ('east')."""
    base = np.asarray(base, dtype=float)
    R = al.orient(direction, spin)
    e = al.euler(R)
    w = int(round(width))
    L = int(round(length))
    a = cube(bone, (base + np.array([-w / 2, 0, 0])).tolist(), [w, L, 0], mat, rot=e, pivot=base.tolist(),
             plane="north", spike_base=base.tolist(), spike_len=L, **params)
    b = cube(bone, (base + np.array([0, 0, -w / 2])).tolist(), [0, L, w], mat, rot=e, pivot=base.tolist(),
             plane="east", spike_base=base.tolist(), spike_len=L, **params)
    return a, b


def sym_cross_sprite(br, bl, base, direction, length, width, mat, **params):
    """A cross sprite on the right-side bone and its mirror on the left-side bone (a ``nudge`` mirrored too)."""
    a = cross_sprite(br, base, direction, length, width, mat, side=-1, **params)
    b = cross_sprite(bl, [-base[0], base[1], base[2]], [-direction[0], direction[1], direction[2]], length, width, mat,
                     side=1, **mirror_params(params))
    return a, b


def _corners(c):
    """A cube's eight corners as exported (its nudge and grow applied, rotation and inflate included), model space."""
    j = c.to_json()
    lo = np.array(j["origin"], dtype=float) - j.get("inflate", 0.0)
    hi = lo + np.array(j["size"], dtype=float) + 2 * j.get("inflate", 0.0)
    m = al.gp.cube_matrix(np.eye(4), j)
    return np.array([(m @ np.array([x, y, z, 1.0]))[:3] for x in (lo[0], hi[0]) for y in (lo[1], hi[1])
                     for z in (lo[2], hi[2])])


def check_mirrored():
    """Self-check, run as this module loads (so by every set's build): a nudged, grown pair of each mirrored helper
    (sym, sym_spike, sym_cross_sprite) is mirror-symmetric as exported, each left cube's corners the right one's mirrored
    in x."""
    m = al.Model("mirror_check")
    r, left = m.bone("r", None, (0, 0, 0)), m.bone("l", None, (0, 0, 0))
    moved = dict(nudge=(0.3, -0.2, 0.1), grow=0.05)
    sym(r, left, (-5.0, 1.0, -2.0), (2, 3, 1), "m", rot=[10, 20, 30], **moved)
    sym_spike(r, left, (-3.0, 2.0, 0.5), (-0.4, 1.0, -0.3), 5, 2, "m", **moved)
    sym_cross_sprite(r, left, (-2.0, 4.0, 1.0), (-0.2, 1.0, 0.4), 4, 2, "m", **moved)
    if not len(r.cubes) == len(left.cubes) == 5:   # 1 + 2 segments + 2 planes
        raise AssertionError((len(r.cubes), len(left.cubes)))
    for i, (a, b) in enumerate(zip(r.cubes, left.cubes)):
        a.uv = b.uv = (0, 0)
        want = _corners(a) * np.array([-1.0, 1.0, 1.0])
        got = _corners(b)
        if not all(np.linalg.norm(got - q, axis=1).min() < 1e-3 for q in want):
            raise AssertionError(f"mirrored helper cube {i} not mirrored")


check_mirrored()
