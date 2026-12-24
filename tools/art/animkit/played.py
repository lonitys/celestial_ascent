"""A model's animation file as GeckoLib plays it, measured for many poses at once: what a boss's own checks of its
written file need to sample every clip finely and every seam between clips (bosses/first_ascendant_anims.py's
``played_check``). Each piece does in numpy batches what a scalar original does one pose at a time, and its tests hold
it to that original:

* ``Played(gp, anim)``: a baked clip as geo_preview.sample_anim samples it (each channel's keys parsed once): ``at(times)``
  gives the poses at those clip times, ``frames(per_tick, a, b)`` every 1/per_tick clip tick of a stretch. A pre/post
  key is stepped at its time, here as in geo_preview.sample_channel (its "pre" up to it, its "post" after); GeckoLib
  4.9.3 ramps it over ``euler.PRE_LEAD`` instead, which only euler.seam_windows models. No file of ours has one yet;
  should one come, a seam window there is still caught (first_ascendant_anims.window_wide reads the bone's own turn from
  seam_windows), though the blade's turn ``window_check`` measures through ``Played`` shows no ramp.
* A batch of n poses is {bone: {channel: (n, 3)}}, a channel it lacks at rest. ``stack(poses)`` makes one from poses as
  geo_preview takes them, ``one(batch, k)`` takes a pose back out, ``take(batch, a, b)`` a run of them.
* ``Kin(gp, geo, bones)``: forward kinematics of the named bones (and their ancestors) for a batch, as
  geo_preview.bone_matrices has them (``frames``); on those frames, the lowest corner of a bone's cubes (``lowest``), a
  bind-space direction (``direction``) and the cubes as oriented boxes (``boxes``), as animkit.check.obbs has them.
* ``deepest(*boxes_a, *boxes_b)``: per pose, the deepest overlap of any box of a with any box of b (animkit.check.depth,
  its SAT depth).
* ``blends(batch, m, pose, steps)``: GeckoLib's transitions from m poses into one pose (AnimationController's
  TRANSITIONING: each Euler angle, offset and scale lerped linearly on its own, a channel a pose lacks at rest; the
  path is the same at any blend length).
* ``seam(batch, m, pose, measure, steps)``: each of m poses blended into one pose and measured along the way (the
  model's ``measure``: a prop's lowest corner, its deepest overlap with the body, its direction): the lowest, the
  deepest, and how far the prop's path turns beyond the direct turn between the blend's ends (a twirl).

Tests: ``cd tools/art && python -m unittest animkit.test_played`` (against geo_preview and animkit.check, on synthetic
rigs and on the First Ascendant's committed file).
"""
import numpy as np

from .check import TINY         # a box thinner than this (half size) is scaled away: not there (check.depth's rule)
from .rig import rots           # geo_preview.rot_b for many triples: (n, 3) Bedrock degrees -> (n, 3, 3)

CHANNELS = ("rotation", "position", "scale")


def _rest(ch):
    return np.ones(3) if ch == "scale" else np.zeros(3)


# ------------------------------------------------------------------------------------------------ batches

def stack(poses):
    """Poses ({bone: {channel: vec}}, as geo_preview takes them) as one batch, a channel a pose lacks at rest."""
    keys = {(bn, ch) for p in poses for bn, chans in p.items() for ch, v in chans.items() if v is not None}
    out = {}
    for bn, ch in keys:
        vals = [p.get(bn, {}).get(ch) for p in poses]
        out.setdefault(bn, {})[ch] = np.array([_rest(ch) if v is None else np.asarray(v, float) for v in vals])
    return out


def one(batch, k):
    """The batch's k-th pose."""
    return {bn: {ch: v[k] for ch, v in chans.items()} for bn, chans in batch.items()}


def take(batch, a, b):
    """The batch's poses a to b (b excluded)."""
    return {bn: {ch: v[a:b] for ch, v in chans.items()} for bn, chans in batch.items()}


# ------------------------------------------------------------------------------------------------ sampling

class Played:
    """A baked clip as GeckoLib plays it (geo_preview.sample_anim: each channel lerped between its keys, from a key's
    post to the next one's pre; a loop wraps past its end), each channel's keys parsed once. ``gp`` is the family's
    geo_preview."""

    def __init__(self, gp, anim):
        self.length = float(anim.get("animation_length", 0) or 0)
        self.loop = anim.get("loop") is True
        self.ch = {}
        for bn, chans in anim.get("bones", {}).items():
            for ch in CHANNELS:
                v = chans.get(ch)
                if v is None:
                    continue
                if isinstance(v, (list, int, float)) or (isinstance(v, dict) and ("vector" in v or "post" in v)):
                    x = gp.sample_channel(v, 0.0)
                    self.ch[(bn, ch)] = (np.zeros(1), x[None], x[None])
                    continue
                keys = sorted(((float(k), x) for k, x in v.items()), key=lambda kv: kv[0])
                self.ch[(bn, ch)] = (np.array([k for k, _ in keys]), np.array([gp._kf_vals(x)[0] for _, x in keys]),
                                     np.array([gp._kf_vals(x)[1] for _, x in keys]))

    def at(self, times):
        """The poses at these clip times (seconds), as a batch."""
        times = np.asarray(times, float)
        if self.loop and self.length > 0:
            times = np.where(times == self.length, times, times % self.length)
        out = {}
        for (bn, ch), (ts, pre, post) in self.ch.items():
            if len(ts) == 1:
                v = np.repeat(post, len(times), 0)
            else:
                # the segment that ends on or after t (on a key: the one that ends there, so its pre, as sample_channel)
                i = np.clip(np.searchsorted(ts, times, side="left") - 1, 0, len(ts) - 2)
                f = np.clip((times - ts[i]) / np.maximum(ts[i + 1] - ts[i], 1e-12), 0.0, 1.0)
                v = post[i] + (pre[i + 1] - post[i]) * f[:, None]
                v = np.where((times <= ts[0])[:, None], pre[0], np.where((times >= ts[-1])[:, None], post[-1], v))
            out.setdefault(bn, {})[ch] = v
        return out

    def frames(self, per_tick, a=0.0, b=None):
        """Clip ticks from a to b (default its end), ``per_tick`` a tick, and the poses there."""
        b = self.length * 20 if b is None else b
        n = max(1, int(round((b - a) * per_tick)))
        ticks = a + (b - a) * np.arange(n + 1) / n
        return ticks, self.at(ticks / 20)


# ------------------------------------------------------------------------------------------------ kinematics

class Kin:
    """Forward kinematics of ``bones`` (and their ancestors) of a model (``geo``: its bones, as gp.load_geo returns it)
    for a batch of poses, as geo_preview.bone_matrices has them; ``gp`` is the family's geo_preview."""

    def __init__(self, gp, geo, bones):
        self.gp = gp
        self.bones = {b["name"]: b for b in geo["bones"]}
        self.order = []
        for n in bones:
            assert n in self.bones, f"the model has no bone {n!r}"
            chain = []
            while n in self.bones and n not in self.order and n not in chain:
                chain.append(n)
                n = self.bones[n].get("parent")
            self.order += [b for b in reversed(chain) if b not in self.order]
        self._boxes, self._corners = {}, {}

    def frames(self, pose, n):
        """{bone: (L (n, 3, 3), t (n, 3))}: each bone's linear part and offset in model space, for a batch of n poses."""
        out = {}
        for name in self.order:
            b, bp = self.bones[name], pose.get(name, {})
            piv = np.asarray(b.get("pivot", [0, 0, 0]), float)
            rot = np.asarray(b.get("rotation", [0, 0, 0]), float) + (bp["rotation"] if bp.get("rotation") is not None else 0.0)
            R = rots(np.broadcast_to(rot, (n, 3)))
            if bp.get("scale") is not None:
                R = R * np.asarray(bp["scale"], float)[:, None, :]
            pos = bp["position"] if bp.get("position") is not None else 0.0
            t = pos + piv - R @ piv
            if b.get("parent") in out:
                Lp, tp = out[b["parent"]]
                R, t = Lp @ R, np.einsum("nij,nj->ni", Lp, t) + tp
            out[name] = (R, np.broadcast_to(t, (n, 3)))
        return out

    def corners(self, bone):
        """The corners of a bone's cubes (inflated) in model space at the bind pose: (k, 3)."""
        if bone not in self._corners:
            pts = []
            for cube in self.bones[bone].get("cubes", []):
                o, s = np.asarray(cube["origin"], float), np.asarray(cube["size"], float)
                inf = float(cube.get("inflate", 0))
                cm = self.gp.cube_matrix(np.eye(4), cube)
                for d in np.ndindex(2, 2, 2):
                    pts.append((cm @ np.r_[o - inf + (s + 2 * inf) * np.array(d), 1.0])[:3])
            self._corners[bone] = np.array(pts)
        return self._corners[bone]

    def lowest(self, F, bone):
        """Per pose (``frames``' F), the lowest corner of a bone's cubes (model y)."""
        L, t = F[bone]
        return (np.einsum("nij,kj->nki", L, self.corners(bone)) + t[:, None, :])[..., 1].min(1)

    def direction(self, F, bone, v):
        """Per pose, a bind-space direction of the bone in model space, unit length: (n, 3)."""
        d = F[bone][0] @ np.asarray(v, float)
        return d / np.linalg.norm(d, axis=1)[:, None]

    def _box_table(self, bone):
        """A bone's cubes as boxes at the bind pose: [(centre, axes (columns), half size)]."""
        if bone not in self._boxes:
            out = []
            for cube in self.bones[bone].get("cubes", []):
                cm = self.gp.cube_matrix(np.eye(4), cube)
                o, s = np.asarray(cube["origin"], float), np.asarray(cube["size"], float)
                inf = float(cube.get("inflate", 0))
                out.append(((cm @ np.r_[o - inf + (s + 2 * inf) / 2, 1.0])[:3], cm[:3, :3].copy(), (s + 2 * inf) / 2))
            self._boxes[bone] = out
        return self._boxes[bone]

    def boxes(self, F, bones):
        """Per pose, the cubes of ``bones`` as oriented boxes (animkit.check.obbs): centres (n, k, 3), unit axes as
        columns (n, k, 3, 3), half sizes (n, k, 3)."""
        C, A, H = [], [], []
        for name in bones:
            L, t = F[name]
            for c, a, h in self._box_table(name):
                ax = L @ a
                nn = np.maximum(np.linalg.norm(ax, axis=1), 1e-9)
                C.append(np.einsum("nij,j->ni", L, c) + t)
                A.append(ax / nn[:, None, :])
                H.append(h * nn)
        return np.stack(C, 1), np.stack(A, 1), np.stack(H, 1)


# ------------------------------------------------------------------------------------------------ depth

def sat(ca, aa, ha, cb, ab, hb):
    """animkit.check.depth for pairs of boxes, one pair a row: centres (P, 3), unit axes as columns (P, 3, 3), half sizes
    (P, 3). The SAT depth (> 0 overlapping); -inf where either box is scaled away."""
    T = cb - ca
    axes = [aa[:, :, i] for i in range(3)] + [ab[:, :, j] for j in range(3)]
    axes += [np.cross(aa[:, :, i], ab[:, :, j]) for i in range(3) for j in range(3)]
    best = np.full(len(T), np.inf)
    for ax in axes:
        ln = np.linalg.norm(ax, axis=1)
        ok = ln > 1e-6
        u = ax / np.where(ok, ln, 1.0)[:, None]
        ra = sum(ha[:, i] * np.abs(np.einsum("pk,pk->p", u, aa[:, :, i])) for i in range(3))
        rb = sum(hb[:, j] * np.abs(np.einsum("pk,pk->p", u, ab[:, :, j])) for j in range(3))
        best = np.where(ok, np.minimum(best, ra + rb - np.abs(np.einsum("pk,pk->p", T, u))), best)
    return np.where((ha.min(1) < TINY) | (hb.min(1) < TINY), -np.inf, best)


def deepest(ca, aa, ha, cb, ab, hb):
    """Per pose, the deepest overlap of any box of a with any box of b (``Kin.boxes``' arrays; animkit.check.depth's SAT
    depth), worked out for the pairs whose bounding spheres meet. A pose where none meet gets its narrowest gap between
    spheres, negated: clear either way, so the two agree wherever either is above 0. A box scaled away (``TINY``) meets
    nothing, as in check.depth; a pose with nothing else gets -inf."""
    n = len(ca)
    gap = (np.linalg.norm(cb[:, None] - ca[:, :, None], axis=-1)
           - np.linalg.norm(ha, axis=-1)[:, :, None] - np.linalg.norm(hb, axis=-1)[:, None, :])
    gap = np.where((ha.min(-1) < TINY)[:, :, None] | (hb.min(-1) < TINY)[:, None, :], np.inf, gap)
    out = -gap.reshape(n, -1).min(1)
    k, i, j = np.nonzero(gap < 0)
    if len(k):
        best = np.full(n, -np.inf)
        np.maximum.at(best, k, sat(ca[k, i], aa[k, i], ha[k, i], cb[k, j], ab[k, j], hb[k, j]))
        out = np.where(np.isfinite(best), best, out)
    return out


# ------------------------------------------------------------------------------------------------ blends

def blends(batch, m, pose, steps):
    """GeckoLib's transitions from m poses (a batch) into one pose: each Euler angle, offset and scale lerped linearly on
    its own (AnimationController's TRANSITIONING; the path is the same at any blend length), a channel a pose lacks at
    rest. A batch of m * (steps + 1) poses, source by source, each from its own pose (0) to ``pose`` (steps)."""
    keys = {(bn, ch) for bn, chans in batch.items() for ch in chans} | {(bn, ch) for bn, chans in pose.items() for ch in chans}
    w = np.linspace(0.0, 1.0, steps + 1)[None, :, None]
    out = {}
    for bn, ch in keys:
        va = batch.get(bn, {}).get(ch)
        va = np.broadcast_to(_rest(ch), (m, 3)) if va is None else np.asarray(va, float)
        vb = pose.get(bn, {}).get(ch)
        vb = _rest(ch) if vb is None else np.asarray(vb, float)
        out.setdefault(bn, {})[ch] = (va[:, None] + (vb - va[:, None]) * w).reshape(-1, 3)
    return out


def sweep(d):
    """For blends' directions (m, steps + 1, 3), unit length: how far each path turns (degrees, summed over its steps)
    beyond the direct turn between its ends."""
    path = np.degrees(np.arccos(np.clip(np.einsum("mni,mni->mn", d[:, :-1], d[:, 1:]), -1, 1))).sum(1)
    direct = np.degrees(np.arccos(np.clip(np.einsum("mi,mi->m", d[:, 0], d[:, -1]), -1, 1)))
    return path - direct


def seam(batch, m, pose, measure, steps=20, chunk=300):
    """Each of m poses (a batch) blended into ``pose`` (``blends``) and measured along the way: ``measure(batch, n)``
    gives per pose a prop's lowest corner, its deepest overlap with the body and its direction (unit length). Returns per
    source the lowest, the deepest, and its path's ``sweep``; ``chunk`` sources are blended at a time."""
    lows, deeps, sweeps = [], [], []
    for s in range(0, m, chunk):
        e = min(m, s + chunk)
        low, deep, d = measure(blends(take(batch, s, e), e - s, pose, steps), (e - s) * (steps + 1))
        lows.append(low.reshape(e - s, -1).min(1))
        deeps.append(deep.reshape(e - s, -1).max(1))
        sweeps.append(sweep(d.reshape(e - s, steps + 1, 3)))
    return np.concatenate(lows), np.concatenate(deeps), np.concatenate(sweeps)
