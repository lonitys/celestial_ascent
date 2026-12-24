"""animkit.played against the scalar originals it batches:

* ``Played`` against geo_preview.sample_anim: every clip of the First Ascendant's committed file at random times, at
  some 120 of its key times spread over the clip (every n-th) and past a loop's end; a synthetic clip with pre/post
  keys, a one-key channel and a constant one;
* ``Kin.frames`` against geo_preview.bone_matrices: every bone of a synthetic rig (rest turns, turned and inflated cubes,
  offsets, scales), and every bone of the committed model;
* ``Kin.lowest``, ``Kin.boxes`` and ``deepest`` against animkit.check: 6000 of his poses (frames of every clip, and poses
  part way through GeckoLib's blend from a frame of one clip into another's first frame), his sword against his body:
  the lowest corner the same, the depth the same wherever either is above 0, no pose over his BODY_TOL by one and not
  the other; and a box scaled away meets nothing, as in check.depth;
* ``blends`` and ``seam`` against a pose-by-pose lerp and a pose-by-pose measure.

    cd tools/art && python -m unittest animkit.test_played -v
"""
import math
import unittest

import numpy as np

from animkit import check, family, played as pl

# The First Ascendant's sword, its hilt and its blade (first_ascendant_anims.SWORD_BONES), and his body
# (first_ascendant_anims.BODY), and how deep the one may go into the other.
SWORD = ("sword", "blade")
BODY = ("body", "torso", "neck", "head", "crown", "plate_chest", "plate_back", "right_pauldron", "left_pauldron",
        "right_tasset", "left_tasset", "right_leg", "right_shin", "right_foot", "left_leg", "left_shin", "left_foot")
BODY_TOL = 0.8
EPS = 1e-9
_FAM = {}


def _fam():
    if "fam" not in _FAM:
        _FAM["fam"] = family.load("bosses")
    return _FAM["fam"]


def _knight():
    """His committed model (geo) and animation file (name -> animation)."""
    if "knight" not in _FAM:
        fam = _fam()
        paths = fam.asset_paths("first_ascendant")
        _FAM["knight"] = (fam.gp.load_geo(paths["geo"]), fam.gp.load_anims(paths["anim"]))
    return _FAM["knight"]


def _geo():
    """A small rig: a root, a turned trunk with a turned, inflated cube, an arm under it with an offset cube, a blade under
    the arm, and a thin plate."""
    cube = lambda o, s, **kw: dict({"origin": list(o), "size": list(s), "uv": [0, 0]}, **kw)
    return {"bones": [
        {"name": "root", "pivot": [0, 0, 0], "cubes": []},
        {"name": "trunk", "parent": "root", "pivot": [0, 12, 0], "rotation": [8, -14, 5],
         "cubes": [cube((-4, 12, -2), (8, 12, 4), inflate=0.25, rotation=[0, 20, 10], pivot=[0, 18, 0])]},
        {"name": "arm", "parent": "trunk", "pivot": [-5, 22, 0], "cubes": [cube((-8, 12, -1.5), (3, 10, 3))]},
        {"name": "blade", "parent": "arm", "pivot": [-6.5, 12, 0], "rotation": [0, 0, -30],
         "cubes": [cube((-7, -12, -0.5), (1, 24, 1)), cube((-8.5, 11, -1.5), (4, 1, 3), rotation=[45, 0, 0], pivot=[-6.5, 11.5, 0])]},
        {"name": "plate", "parent": "trunk", "pivot": [0, 16, -2.5], "cubes": [cube((-3, 14, -2.6), (6, 4, 0.04))]},
    ]}


def _random_poses(rng, bones, n, scale=True):
    out = []
    for _ in range(n):
        p = {}
        for b in bones:
            ch = {"rotation": rng.uniform(-180, 180, 3)}
            if rng.random() < 0.5:
                ch["position"] = rng.uniform(-3, 3, 3)
            if scale and rng.random() < 0.3:
                ch["scale"] = rng.uniform(0.5, 1.5, 3)
            p[b] = ch
        out.append(p)
    return out


def _ref_lowest(gp, geo, mats, bone):
    b = next(x for x in geo["bones"] if x["name"] == bone)
    low = math.inf
    for cube in b.get("cubes", []):
        m = gp.cube_matrix(mats[bone], cube)
        o, s = np.asarray(cube["origin"], float), np.asarray(cube["size"], float)
        inf = float(cube.get("inflate", 0))
        for d in np.ndindex(2, 2, 2):
            low = min(low, float((m @ np.r_[o - inf + (s + 2 * inf) * np.array(d), 1.0])[1]))
    return low


def _ref_depth(gp, geo, pose, a, b):
    return float(check.depth(*check.obbs(gp, geo, pose, a)[:3], *check.obbs(gp, geo, pose, b)[:3]).max())


class PlayedTest(unittest.TestCase):
    def _same(self, gp, anim, times, label):
        batch = pl.Played(gp, anim).at(times)
        worst = 0.0
        for k, t in enumerate(times):
            for bn, chans in gp.sample_anim(anim, t).items():
                for ch, v in chans.items():
                    if v is not None:
                        worst = max(worst, float(np.max(np.abs(np.asarray(v, float) - batch[bn][ch][k]))))
        self.assertLess(worst, EPS, label)
        return worst

    def test_every_clip_of_his_file(self):
        gp = _fam().gp
        rng = np.random.default_rng(3)
        for name, anim in _knight()[1].items():
            L = float(anim["animation_length"])
            keys = sorted({float(k) for chans in anim["bones"].values() for v in chans.values()
                           if isinstance(v, dict) and not ("vector" in v or "post" in v) for k in v})
            times = list(rng.random(60) * L) + keys[::max(1, len(keys) // 120)] + [0.0, L]
            if anim.get("loop") is True:
                times += [L * 1.37, L * 2.5, L * 3]
            self._same(gp, anim, times, name)

    def test_pre_post_keys_one_key_and_constant_channels(self):
        gp = _fam().gp
        anim = {"animation_length": 1.0, "loop": True, "bones": {
            "a": {"rotation": {"0.0": [0, 0, 0], "0.25": {"pre": [10, 0, 0], "post": [-10, 5, 0]}, "0.5": [30, 20, 10],
                               "1.0": [0, 0, 0]},
                  "position": {"vector": [1, 2, 3]}},
            "b": {"scale": [1.2, 1.2, 1.2], "rotation": {"0.4": {"post": [0, 90, 0]}}}}}
        self._same(gp, anim, [0.0, 0.1, 0.25, 0.2500001, 0.3, 0.5, 0.75, 1.0, 1.25, 2.0, 2.6], "synthetic")


class KinTest(unittest.TestCase):
    def test_frames_of_a_synthetic_rig(self):
        gp = _fam().gp
        geo = _geo()
        names = [b["name"] for b in geo["bones"]]
        poses = _random_poses(np.random.default_rng(5), ["trunk", "arm", "blade", "plate"], 300)
        kin = pl.Kin(gp, geo, names)
        F = kin.frames(pl.stack(poses), len(poses))
        lows = kin.lowest(F, "blade")
        for k, pose in enumerate(poses):
            mats = gp.bone_matrices(geo, pose)
            for n in names:
                self.assertLess(float(np.max(np.abs(F[n][0][k] - mats[n][:3, :3]))), EPS, n)
                self.assertLess(float(np.max(np.abs(F[n][1][k] - mats[n][:3, 3]))), EPS, n)
            self.assertLess(abs(lows[k] - _ref_lowest(gp, geo, mats, "blade")), EPS)

    def test_depth_of_a_synthetic_rig(self):
        """The blade against the trunk, the arm and the thin plate (a box scaled away: never an overlap)."""
        gp = _fam().gp
        geo = _geo()
        poses = _random_poses(np.random.default_rng(6), ["trunk", "arm", "blade"], 400)
        kin = pl.Kin(gp, geo, ["blade", "trunk", "arm", "plate"])
        F = kin.frames(pl.stack(poses), len(poses))
        deep = pl.deepest(*kin.boxes(F, ("blade",)), *kin.boxes(F, ("trunk", "arm", "plate")))
        overlaps = 0
        for k, pose in enumerate(poses):
            ref = _ref_depth(gp, geo, pose, ("blade",), ("trunk", "arm", "plate"))
            if max(ref, deep[k]) > 0:
                overlaps += 1
                self.assertLess(abs(ref - deep[k]), EPS, f"pose {k}")
            else:
                self.assertLessEqual(deep[k], 0.0)
        self.assertGreater(overlaps, 50, "the poses overlap often enough to test the depth")
        # the plate alone, pressed through the blade: check.depth has it scaled away, so must deepest
        pose = {"blade": {"rotation": np.zeros(3)}, "plate": {"position": np.array([-6.5, -6.0, 2.5])}}
        F = kin.frames(pl.stack([pose]), 1)
        self.assertEqual(_ref_depth(gp, geo, pose, ("blade",), ("plate",)), -math.inf)
        self.assertEqual(float(pl.deepest(*kin.boxes(F, ("blade",)), *kin.boxes(F, ("plate",)))[0]), -math.inf)

    def test_frames_of_his_model(self):
        gp = _fam().gp
        geo, anims = _knight()
        names = [b["name"] for b in geo["bones"]]
        kin = pl.Kin(gp, geo, names)
        rng = np.random.default_rng(9)
        clips = sorted(anims)
        playing = {n: pl.Played(gp, a) for n, a in anims.items()}
        poses = [pl.one(playing[n].at([rng.random() * playing[n].length]), 0)
                 for n in (clips[i] for i in rng.integers(len(clips), size=300))]
        F = kin.frames(pl.stack(poses), len(poses))
        worst = 0.0
        for k, pose in enumerate(poses):
            mats = gp.bone_matrices(geo, pose)
            for n in names:
                worst = max(worst, float(np.max(np.abs(F[n][0][k] - mats[n][:3, :3]))),
                            float(np.max(np.abs(F[n][1][k] - mats[n][:3, 3]))))
        self.assertLess(worst, EPS)

    def test_his_sword_against_his_body_over_6000_poses(self):
        """3000 frames of his clips and 3000 poses part way through a blend from a frame of one clip into another's first
        frame: the lowest corner and the depth as geo_preview with animkit.check have them."""
        gp = _fam().gp
        geo, anims = _knight()
        rng = np.random.default_rng(7)
        names = sorted(anims)
        playing = {n: pl.Played(gp, a) for n, a in anims.items()}
        first = {n: pl.one(p.at([0.0]), 0) for n, p in playing.items()}
        pick = lambda: names[int(rng.integers(len(names)))]
        poses = []
        for _ in range(3000):
            n = pick()
            poses.append(pl.one(playing[n].at([rng.random() * playing[n].length]), 0))
        for _ in range(3000):
            a, b = pick(), pick()
            B = pl.blends(playing[a].at([rng.random() * playing[a].length]), 1, first[b], 10)
            poses.append(pl.one(B, int(rng.integers(11))))
        kin = pl.Kin(gp, geo, SWORD + BODY)
        F = kin.frames(pl.stack(poses), len(poses))
        low = np.min(np.stack([kin.lowest(F, b) for b in SWORD]), 0)
        deep = pl.deepest(*kin.boxes(F, SWORD), *kin.boxes(F, BODY))
        worst_low = worst_deep = 0.0
        one_sided = []
        for k, pose in enumerate(poses):
            mats = gp.bone_matrices(geo, pose)
            worst_low = max(worst_low, abs(low[k] - min(_ref_lowest(gp, geo, mats, b) for b in SWORD)))
            ref = _ref_depth(gp, geo, pose, SWORD, BODY)
            if max(ref, deep[k]) > 0:
                worst_deep = max(worst_deep, abs(ref - deep[k]))
            if (ref > BODY_TOL) != (deep[k] > BODY_TOL):
                one_sided.append(k)
        self.assertLess(worst_low, EPS)
        self.assertLess(worst_deep, EPS)
        self.assertEqual([], one_sided)
        self.assertGreater(int(np.sum(deep > 0)), 300, "the poses overlap often enough to test the depth")


class BlendTest(unittest.TestCase):
    def test_blends_lerp_each_channel_from_rest(self):
        rng = np.random.default_rng(11)
        src = [{"a": {"rotation": rng.uniform(-90, 90, 3)}, "b": {"position": rng.uniform(-2, 2, 3)}} for _ in range(5)]
        src[2]["c"] = {"scale": np.array([0.5, 2.0, 1.0])}
        into = {"a": {"rotation": np.array([10.0, 20.0, 30.0])}, "c": {"rotation": np.array([0.0, 45.0, 0.0])}}
        steps = 8
        B = pl.blends(pl.stack(src), len(src), into, steps)
        for k, s in enumerate(src):
            for j in range(steps + 1):
                w = j / steps
                got = pl.one(B, k * (steps + 1) + j)
                for bn, ch in {(bn, ch) for p in (s, into) for bn, chans in p.items() for ch in chans}:
                    rest = np.ones(3) if ch == "scale" else np.zeros(3)
                    va = np.asarray(s.get(bn, {}).get(ch, rest), float)
                    vb = np.asarray(into.get(bn, {}).get(ch, rest), float)
                    self.assertLess(float(np.max(np.abs(got[bn][ch] - (va + (vb - va) * w)))), EPS, (k, j, bn, ch))

    def test_seam_measures_every_step(self):
        """seam's lowest, deepest and sweep against the blend measured pose by pose (the synthetic rig's blade)."""
        gp = _fam().gp
        geo = _geo()
        kin = pl.Kin(gp, geo, ["blade", "trunk", "arm"])

        def measure(batch, n):
            F = kin.frames(batch, n)
            return (kin.lowest(F, "blade"), pl.deepest(*kin.boxes(F, ("blade",)), *kin.boxes(F, ("trunk",))),
                    kin.direction(F, "blade", (0.0, -1.0, 0.0)))
        rng = np.random.default_rng(13)
        src = _random_poses(rng, ["arm", "blade"], 7, scale=False)
        into = _random_poses(rng, ["arm", "blade"], 1, scale=False)[0]
        steps = 12
        low, deep, sw = pl.seam(pl.stack(src), len(src), into, measure, steps, chunk=3)
        for k, s in enumerate(src):
            B = pl.blends(pl.stack([s]), 1, into, steps)
            lows, deeps, dirs = [], [], []
            for j in range(steps + 1):
                pose = pl.one(B, j)
                mats = gp.bone_matrices(geo, pose)
                lows.append(_ref_lowest(gp, geo, mats, "blade"))
                deeps.append(_ref_depth(gp, geo, pose, ("blade",), ("trunk",)))
                d = mats["blade"][:3, :3] @ np.array([0.0, -1.0, 0.0])
                dirs.append(d / np.linalg.norm(d))
            ang = lambda u, v: math.degrees(math.acos(max(-1.0, min(1.0, float(u @ v)))))
            path = sum(ang(u, v) for u, v in zip(dirs, dirs[1:]))
            self.assertLess(abs(low[k] - min(lows)), EPS)
            if max(deeps) > 0 or deep[k] > 0:
                self.assertLess(abs(deep[k] - max(deeps)), EPS)
            self.assertLess(abs(sw[k] - (path - ang(dirs[0], dirs[-1]))), 1e-6)


if __name__ == "__main__":
    unittest.main()
