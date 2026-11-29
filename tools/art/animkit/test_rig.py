"""Leg IK for a model whose legs hang from the body bone (animkit.rig.BodyLegs): with the pelvis moved and turned, each
ankle lands where it is told and the foot stays flat, measured by forward kinematics on the posed model (the family's
geometry maths, as the preview and the game draw it); the root-hung Legs on the same pose would be off.

    cd tools/art && python -m unittest animkit.test_rig -v
"""
import unittest

import numpy as np

from animkit import family, rig as rk


def _geo(hips=False, body_rot=None):
    """A body with two legs hanging from it (hip 19, knee 11, ankle 2), as the Sentinel Construct's. hips: the legs hang
    from a "hips" bone under the body instead; body_rot: the body bone's rest rotation."""
    bone = lambda name, parent, pivot: {"name": name, "parent": parent, "pivot": list(pivot), "cubes": []}
    bones = [{"name": "root", "pivot": [0, 0, 0], "cubes": []}, bone("body", "root", (0, 19, 0))]
    if body_rot is not None:
        bones[1]["rotation"] = list(body_rot)
    if hips:
        bones.append(bone("hips", "body", (0, 19, 0)))
    for s, nm in ((-1, "right"), (1, "left")):
        bones += [bone(f"{nm}_leg", "hips" if hips else "body", (5.5 * s, 19, 0)),
                  bone(f"{nm}_shin", f"{nm}_leg", (5.5 * s, 11, 0)), bone(f"{nm}_foot", f"{nm}_shin", (5.5 * s, 2, -0.5))]
    return {"bones": bones}


class BodyLegsTest(unittest.TestCase):
    def setUp(self):
        self.gp = family.load("bosses").gp
        self.rig = rk.Rig(_geo(), self.gp)

    def _check(self, legs_cls, hip, body, feet):
        pose = legs_cls(self.rig).solve(hip, body, feet)
        mats = self.rig.matrices(pose)
        out = {}
        for nm, s in (("right", -1), ("left", 1)):
            ankle0 = np.array([5.5 * s, 2, -0.5])
            want = ankle0 + np.asarray(feet.get(nm, ((0, 0, 0), (0, 0, 0)))[0], float)
            got = self.rig.point(mats, f"{nm}_foot", ankle0)
            up = mats[f"{nm}_foot"][:3, :3] @ np.array([0.0, 1.0, 0.0])
            out[nm] = (float(np.linalg.norm(got - want)), float(up[1] / np.linalg.norm(up)))
        return out

    def test_feet_planted_under_a_moving_pelvis(self):
        feet = {"right": ((0, 0, 3.0), (0, 0, 0)), "left": ((0, 1.0, -4.0), (0, 0, 0))}
        for hip, body in (((0, -4.0, 1.0), (8, 0, 0)), ((1.5, -2.0, -0.5), (-4, 14, 3)), ((0, -7.0, 0), (0, -20, -2))):
            res = self._check(rk.BodyLegs, hip, body, feet)
            for nm, (err, flat) in res.items():
                self.assertLess(err, 1e-3, f"{nm} ankle off by {err} (hip {hip}, body {body})")
                self.assertGreater(flat, 0.9999, f"{nm} foot not flat (hip {hip}, body {body})")

    def test_refuses_legs_not_hung_from_the_body(self):
        with self.assertRaisesRegex(AssertionError, "hangs from 'hips'"):
            rk.BodyLegs(rk.Rig(_geo(hips=True), self.gp))

    def test_refuses_a_rotated_body(self):
        with self.assertRaisesRegex(AssertionError, "body has a rest rotation"):
            rk.BodyLegs(rk.Rig(_geo(body_rot=(0, 15, 0)), self.gp))

    def test_root_legs_do_not_fit_a_body_hung_model(self):
        res = self._check(rk.Legs, (0, -4.0, 1.0), (8, 10, 0), {})
        self.assertGreater(max(e for e, _ in res.values()), 0.5)


if __name__ == "__main__":
    unittest.main()
