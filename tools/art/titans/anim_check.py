"""Pose checks for a titan's clips, sampled every tick or two:

* limb clipping: how deep each limb's cubes sink into the trunk, the other arm or the legs (oriented-box overlap,
  SAT depth), beyond what the rest pose already has (shoulders and hips overlap by design);
* feet: how far each sole sinks below the ground, lifts and slides (planted feet: no slide, no sink);
* ground: how deep anything else goes below the ground (a fist driven into it may, a little).

python anim_check.py NAME [CLIP ...] [--stage 3] [--depth 1.0] [--every 2]

Prints one line per clip, then the worst offenders. Stage parts are included per --stage (the claws, the spires).
"""
import argparse
import itertools
import math

import numpy as np

import geo_preview as gp
import stage_preview as sp
import titanlib as tl

GROUPS = {
    "trunk": ("body", "chest", "neck", "head", "jaw", "beard", "stage2_crown", "stage3_glacier", "stage3_core"),
    "r_arm": ("right_arm", "right_forearm", "stage2_right_pauldron", "stage3_right_claws"),
    "l_arm": ("left_arm", "left_forearm", "stage2_left_pauldron", "stage3_left_claws"),
    "r_leg": ("right_leg", "right_shin", "right_foot"),
    "l_leg": ("left_leg", "left_shin", "left_foot"),
}
PAIRS = [("r_arm", "trunk"), ("l_arm", "trunk"), ("r_arm", "l_arm"), ("r_leg", "l_leg"),
         ("r_arm", "r_leg"), ("l_arm", "l_leg"), ("r_arm", "l_leg"), ("l_arm", "r_leg")]
FEET = {"right": "right_foot", "left": "left_foot"}


def obbs(geo, pose, bones):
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
    tiny = (ha.min(1) < 0.05)[:, None] | (hb.min(1) < 0.05)[None, :]   # scaled away: not there
    for L in axes:
        ln = np.linalg.norm(L, axis=-1)
        ok = ln > 1e-6
        Ln = np.where(ok[..., None], L / np.where(ok, ln, 1)[..., None], 0)
        ra = sum(ha[:, None, i] * np.abs(np.einsum("abk,ak->ab", Ln, aa[:, :, i])) for i in range(3))
        rb = sum(hb[None, :, j] * np.abs(np.einsum("abk,bk->ab", Ln, ab[:, :, j])) for j in range(3))
        ov = ra + rb - np.abs(np.einsum("abk,abk->ab", T, Ln))
        best = np.where(ok, np.minimum(best, ov), best)
    return np.where(tiny, -np.inf, best)


def soles(geo, pose):
    mats = gp.bone_matrices(geo, pose)
    out = {}
    for side, bone in FEET.items():
        b = next(x for x in geo["bones"] if x["name"] == bone)
        cube = max(b["cubes"], key=lambda c: c["size"][0] * c["size"][2])
        o = np.array(cube["origin"], float)
        s = np.array(cube["size"], float)
        pts = np.array([[o[0] + fx * s[0], o[1], o[2] + fz * s[2]] for fx in (0, 1) for fz in (0, 1)])
        m = gp.cube_matrix(mats[bone], cube)
        out[side] = (m @ np.c_[pts, np.ones(4)].T).T[:, :3]
    return out


def lowest(geo, pose, bones):
    faces = [f for f in gp.collect_faces(geo, pose) if f[0] in bones]
    if not faces:
        return 0.0
    return float(min(f[2][:, 1].min() for f in faces))


def check(name, clips=None, stage=1, depth_tol=1.0, every=2, verbose=True):
    p = tl.asset_paths(name)
    geo = sp.stage_geo(gp.load_geo(p["geo"]), stage)
    anims = gp.load_anims(p["anim"])
    present = {b["name"] for b in geo["bones"]}
    groups = {g: tuple(b for b in bs if b in present) for g, bs in GROUPS.items()}
    rest = {g: obbs(geo, {}, groups[g]) for g in groups}
    base = {pr: depth(*rest[pr[0]][:3], *rest[pr[1]][:3]) for pr in PAIRS}
    rest_soles = soles(geo, {})
    report = {}
    for cn in clips or sorted(anims):
        a = anims[cn]
        L = a.get("animation_length", 0)
        n = max(1, int(round(L * 20)))
        worst = {}
        feet = {s: dict(sink=0.0, lift=0.0, slide=0.0) for s in FEET}
        ground = (0.0, 0)
        for k in range(0, n + 1, every):
            pose = gp.sample_anim(a, k / 20.0)
            cur = {g: obbs(geo, pose, groups[g]) for g in groups}
            for pr in PAIRS:
                da = depth(*cur[pr[0]][:3], *cur[pr[1]][:3])
                ex = da - np.maximum(base[pr], 0)
                idx = np.unravel_index(np.argmax(ex), ex.shape) if ex.size else None
                if idx is not None and ex[idx] > worst.get(pr, (0,))[0]:
                    worst[pr] = (float(ex[idx]), k, cur[pr[0]][3][idx[0]], cur[pr[1]][3][idx[1]])
            so = soles(geo, pose)
            for s in FEET:
                ys = so[s][:, 1]
                feet[s]["sink"] = min(feet[s]["sink"], float(ys.min()))
                feet[s]["lift"] = max(feet[s]["lift"], float(ys.min()))
                dxz = np.linalg.norm((so[s].mean(0) - rest_soles[s].mean(0))[[0, 2]])
                feet[s]["slide"] = max(feet[s]["slide"], float(dxz))
            lo = lowest(geo, pose, set(present) - set(FEET.values()))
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


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("name")
    ap.add_argument("clips", nargs="*")
    ap.add_argument("--stage", type=int, default=1)
    ap.add_argument("--depth", type=float, default=1.0)
    ap.add_argument("--every", type=int, default=2)
    a = ap.parse_args()
    check(a.name, a.clips or None, a.stage, a.depth, a.every)


if __name__ == "__main__":
    main()
