"""Pose checks for a boss's clips, sampled every tick or two:

* limb clipping: how deep each limb's cubes sink into the trunk, the other arm or the legs (oriented-box overlap,
  SAT depth), beyond what the rest pose already has (shoulders and hips overlap by design);
* feet: how far each sole sinks below the ground, lifts and slides (planted feet: no slide, no sink);
* a walk's planted feet against the ground speed of its stage (``foot_slide``, validate.py's check per stage);
* ground: how deep anything else goes below the ground (a fist driven into it may, a little).

The bone groups, the pairs to test and the feet are the model's own: its anim script defines ``CHECK`` (a dict with
"groups" {group: (bones...)}, "pairs" [(group, group)], "feet" {side: foot bone}; a flier has no feet).

python tools/art/animkit/check.py NAME [CLIP ...] [--stage 3] [--depth 1.0] [--every 2]

Prints one line per clip, then the worst offenders. Stage parts are included per --stage (the claws, the spires).
"""
import argparse
import importlib
import itertools
import os
import sys

import numpy as np


def obbs(gp, geo, pose, bones):
    mats = gp.bone_matrices(geo, pose)
    C, A, Hh, names = [], [], [], []
    for b in geo["bones"]:
        if b["name"] not in bones:
            continue
        for cube in b.get("cubes", []):
            m = gp.cube_matrix(mats[b["name"]], cube)
            o = np.array(cube["origin"], float)
            s = np.array(cube["size"], float)
            inf = float(cube.get("inflate", 0))
            lo, ext = o - inf, s + 2 * inf
            c = (m @ np.r_[lo + ext / 2, 1])[:3]
            ax = m[:3, :3].copy()
            n = np.linalg.norm(ax, axis=0)
            n[n < 1e-9] = 1e-9
            C.append(c)
            A.append(ax / n)
            Hh.append(ext / 2 * n)
            names.append(b["name"])
    return np.array(C), np.array(A), np.array(Hh), names


# A box thinner than this (half size) is scaled away: not there (``depth``; animkit.played shares it).
TINY = 0.05


def depth(ca, aa, ha, cb, ab, hb):
    """SAT penetration depth (>0 overlapping) for every pair: arrays (Na, Nb)."""
    Na, Nb = len(ca), len(cb)
    if not Na or not Nb:
        return np.zeros((Na, Nb))
    T = cb[None, :, :] - ca[:, None, :]                     # (Na, Nb, 3)
    axes = [aa[:, None, :, i].repeat(Nb, 1) for i in range(3)] + [ab[None, :, :, j].repeat(Na, 0) for j in range(3)]
    for i, j in itertools.product(range(3), range(3)):
        cr = np.cross(aa[:, None, :, i], ab[None, :, :, j])
        axes.append(cr)
    best = np.full((Na, Nb), np.inf)
    tiny = (ha.min(1) < TINY)[:, None] | (hb.min(1) < TINY)[None, :]   # scaled away: not there
    for L in axes:
        ln = np.linalg.norm(L, axis=-1)
        ok = ln > 1e-6
        Ln = np.where(ok[..., None], L / np.where(ok, ln, 1)[..., None], 0)
        ra = sum(ha[:, None, i] * np.abs(np.einsum("abk,ak->ab", Ln, aa[:, :, i])) for i in range(3))
        rb = sum(hb[None, :, j] * np.abs(np.einsum("abk,bk->ab", Ln, ab[:, :, j])) for j in range(3))
        ov = ra + rb - np.abs(np.einsum("abk,abk->ab", T, Ln))
        best = np.where(ok, np.minimum(best, ov), best)
    return np.where(tiny, -np.inf, best)


def soles(gp, geo, pose, feet):
    mats = gp.bone_matrices(geo, pose)
    out = {}
    for side, bone in feet.items():
        b = next(x for x in geo["bones"] if x["name"] == bone)
        cube = max(b["cubes"], key=lambda c: c["size"][0] * c["size"][2])
        o = np.array(cube["origin"], float)
        s = np.array(cube["size"], float)
        pts = np.array([[o[0] + fx * s[0], o[1], o[2] + fz * s[2]] for fx in (0, 1) for fz in (0, 1)])
        m = gp.cube_matrix(mats[bone], cube)
        out[side] = (m @ np.c_[pts, np.ones(4)].T).T[:, :3]
    return out


def lowest(gp, geo, pose, bones):
    faces = [f for f in gp.collect_faces(geo, pose) if f[0] in bones]
    if not faces:
        return 0.0
    return float(min(f[2][:, 1].min() for f in faces))


# A walk's planted feet may slide this share of the ground speed at most (validate.py fails a walk whose worst contact
# slides more).
SLIDE_MAX = 0.03


class NoContact(ValueError):
    """A walk in which no foot makes a whole contact with the ground in two cycles (``foot_slide``)."""


def contacts(down, sub):
    """The whole contacts in a sampled run of ``down`` flags (a foot on the ground at each sample): [(first, last)]
    sample indices, each at least ``sub`` samples long and inside the run (one cut by its start or end is no whole
    contact)."""
    out, i = [], 0
    while i < len(down):
        if not down[i]:
            i += 1
            continue
        j = i
        while j + 1 < len(down) and down[j + 1]:
            j += 1
        if i > 0 and j < len(down) - 1 and j - i >= sub:
            out.append((i, j))
        i = j + 1
    return out


def corner_slide(ts, P, down, speed):
    """How far any corner of a sole slides over the ground while it is on it: ``P`` its corners' places (samples, 4, 3;
    model pixels times the stage's size), ``down`` which are on the ground; the ground passes back (+z) at ``speed``. For
    each corner, over each stretch it stays down, the most its place on the ground moves between any two samples of it
    (a sole that slides and comes back counts; a corner a rolling foot pivots on does not move). Pixels."""
    worst = 0.0
    for k in range(P.shape[1]):
        for a, b in contacts(np.r_[False, down[:, k], False], 0):
            seg = P[a - 1:b, k][:, [0, 2]] - np.outer(ts[a - 1:b] - ts[a - 1], [0.0, speed])
            worst = max(worst, float(np.linalg.norm(seg[:, None, :] - seg[None, :, :], axis=2).max()))
    return worst


def foot_slide(gp, geo, anim, feet, speed, size, ground=0.1, sub=4):
    """How much a walk's planted feet slide over the ground, a share of how far the ground passes meanwhile: the boss
    walks forward (-z) at ``speed`` model pixels a second (the timings' ``walk_speed`` of the stage), its model drawn
    ``size`` times its size (``stage_size``), so a planted sole must slide back in the model at speed / size. Each sole
    is sampled ``sub`` times a tick over two cycles of the loop. A contact is the whole time a foot touches the ground
    (any corner of its sole within ``ground`` of the floor), its touch-down and its toe-off included: every corner on
    the ground must stay put there (``corner_slide``: a heel landing and a toe pivoting off stay put, a toe dragged as the
    foot swings does not), its worst slide measured against the ground's way over the contact. Returns (median, worst)
    over the contacts of both feet; raises NoContact for a clip with none (no walk)."""
    L = anim.get("animation_length", 0)
    n = max(1, int(round(L * 20 * sub)))
    dt = L / n
    ts = np.array([dt * i for i in range(2 * n + 1)])
    pts = [soles(gp, geo, gp.sample_anim(anim, t % L if t < 2 * L else L), feet) for t in ts]
    errs = []
    for side in feet:
        P = np.array([p[side] for p in pts]) * size
        down = np.array([p[side][:, 1] <= ground for p in pts])
        for i, j in contacts(down.any(axis=1), sub):
            errs.append(corner_slide(ts[i:j + 1], P[i:j + 1], down[i:j + 1], speed) / (speed * (ts[j] - ts[i])))
    if not errs:
        raise NoContact(f"no whole contact of a foot with the ground in two cycles of {L} s: is it a walk?")
    return float(np.median(errs)), float(max(errs))


def check(fam, name, config, clips=None, stage=1, depth_tol=1.0, every=2, verbose=True):
    """fam: the model's Family; config: its CHECK (groups, pairs, feet). Returns {clip: (bad pairs, feet, ground)}."""
    gp = fam.gp
    groups_cfg, pairs, feet_cfg = config["groups"], config["pairs"], config.get("feet", {})
    p = fam.asset_paths(name)
    geo = fam.stage_geo(gp.load_geo(p["geo"]), stage)
    anims = gp.load_anims(p["anim"])
    present = {b["name"] for b in geo["bones"]}
    unknown = sorted({b for bs in groups_cfg.values() for b in bs} - {b["name"] for b in gp.load_geo(p["geo"])["bones"]})
    assert not unknown, f"{name}: CHECK names bones the model lacks: {unknown}"
    groups = {g: tuple(b for b in bs if b in present) for g, bs in groups_cfg.items()}
    rest = {g: obbs(gp, geo, {}, groups[g]) for g in groups}
    base = {pr: depth(*rest[pr[0]][:3], *rest[pr[1]][:3]) for pr in pairs}
    rest_soles = soles(gp, geo, {}, feet_cfg)
    report = {}
    for cn in clips or sorted(anims):
        a = anims[cn]
        L = a.get("animation_length", 0)
        n = max(1, int(round(L * 20)))
        worst = {}
        feet = {s: dict(sink=0.0, lift=0.0, slide=0.0) for s in feet_cfg}
        ground = (0.0, 0)
        for k in range(0, n + 1, every):
            pose = gp.sample_anim(a, k / 20.0)
            cur = {g: obbs(gp, geo, pose, groups[g]) for g in groups}
            for pr in pairs:
                da = depth(*cur[pr[0]][:3], *cur[pr[1]][:3])
                ex = da - np.maximum(base[pr], 0)
                idx = np.unravel_index(np.argmax(ex), ex.shape) if ex.size else None
                if idx is not None and ex[idx] > worst.get(pr, (0,))[0]:
                    worst[pr] = (float(ex[idx]), k, cur[pr[0]][3][idx[0]], cur[pr[1]][3][idx[1]])
            so = soles(gp, geo, pose, feet_cfg)
            for s in feet_cfg:
                ys = so[s][:, 1]
                feet[s]["sink"] = min(feet[s]["sink"], float(ys.min()))
                feet[s]["lift"] = max(feet[s]["lift"], float(ys.min()))
                dxz = np.linalg.norm((so[s].mean(0) - rest_soles[s].mean(0))[[0, 2]])
                feet[s]["slide"] = max(feet[s]["slide"], float(dxz))
            lo = lowest(gp, geo, pose, set(present) - set(feet_cfg.values()))
            if lo < ground[0]:
                ground = (lo, k)
        bad = {pr: w for pr, w in worst.items() if w[0] > depth_tol}
        report[cn] = (bad, feet, ground)
        if verbose:
            fs = " ".join(f"{s[0]}:sink{f['sink']:.1f}/lift{f['lift']:.1f}/slide{f['slide']:.1f}" for s, f in feet.items())
            print(f"{cn:28s} clip>{depth_tol}: {len(bad):d}  feet {fs}  lowest {ground[0]:.1f}@t{ground[1]}")
            for pr, (d, k, ba, bb) in sorted(bad.items(), key=lambda kv: -kv[1][0]):
                print(f"      {pr[0]}-{pr[1]}: {d:.1f} deep at t{k} ({ba} into {bb})")
    return report


def main(argv=None):
    from animkit import family
    ap = argparse.ArgumentParser(description="limb clipping and feet of a boss's clips")
    ap.add_argument("name")
    ap.add_argument("clips", nargs="*")
    ap.add_argument("--stage", type=int, default=1)
    ap.add_argument("--depth", type=float, default=1.0)
    ap.add_argument("--every", type=int, default=2)
    a = ap.parse_args(argv)
    fam = family.load(family.find(a.name))
    config = importlib.import_module(a.name + "_anims").CHECK
    check(fam, a.name, config, a.clips or None, a.stage, a.depth, a.every)


if __name__ == "__main__":
    # Run as a script: import the package from tools/art, not this folder (a family has a module named rig too).
    sys.path[0] = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    importlib.import_module("animkit.check").main()
