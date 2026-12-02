"""Leg IK for a model whose legs hang from the body bone (animkit.rig.BodyLegs): with the pelvis moved and turned, each
ankle lands where it is told and the foot stays flat, measured by forward kinematics on the posed model (the family's
geometry maths, as the preview and the game draw it); the root-hung Legs on the same pose would be off. And
``Legs.apply(..., continuous=True)``: a foot tipped past 180 (a kneel) keys its solved rotation without a jump. And a walk
strided by ``stride`` for its stage's speed and size keeps its planted feet on the ground (``check.foot_slide``), over
the whole contact: a toe dragged along the ground as the foot swings off it fails, the same foot rolled on its sole
(``Legs.pivoted``) passes, and a clip with no whole contact is refused. And the
contacts (``solve``: a fist set on the ground by its lowest corner, a strict one, the shrug allowed for with ``follow``)
and their check in the finished clip (``check_contacts``). And the bake's planted soles (``Legs.apply(..., planted=)``, a
``clip.Chain`` per leg): within 0.01 of where they are authored, on the samples and between them, also where the legs
hang from the body (``BodyLegs``: the body's channels carry the soles, and both legs' chains share them).

    cd tools/art && python -m unittest animkit.test_rig -v
"""
import unittest

import numpy as np

from animkit import family, rig as rk


def _geo(hips=False, body_rot=None, root=False, soles=None):
    """A body with two legs hanging from it (hip 19, knee 11, ankle 2), as the Sentinel Construct's. hips: the legs hang
    from a "hips" bone under the body instead; body_rot: the body bone's rest rotation; root: the legs hang from the root
    (the titans); soles (default: root): each foot gets a box from the ground up to its ankle."""
    bone = lambda name, parent, pivot: {"name": name, "parent": parent, "pivot": list(pivot), "cubes": []}
    bones = [{"name": "root", "pivot": [0, 0, 0], "cubes": []}, bone("body", "root", (0, 19, 0))]
    if body_rot is not None:
        bones[1]["rotation"] = list(body_rot)
    if hips:
        bones.append(bone("hips", "body", (0, 19, 0)))
    for s, nm in ((-1, "right"), (1, "left")):
        bones += [bone(f"{nm}_leg", "root" if root else "hips" if hips else "body", (5.5 * s, 19, 0)),
                  bone(f"{nm}_shin", f"{nm}_leg", (5.5 * s, 11, 0)), bone(f"{nm}_foot", f"{nm}_shin", (5.5 * s, 2, -0.5))]
        if root if soles is None else soles:   # a sole: a foot box from the ground up to the ankle
            bones[-1]["cubes"] = [{"origin": [5.5 * s - 2.5, 0, -5.5], "size": [5, 2, 8], "uv": [0, 0]}]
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


class ContinuousLegsTest(unittest.TestCase):
    def setUp(self):
        self.gp = family.load("titans").gp
        self.rig = rk.Rig(_geo(root=True), self.gp)

    def _foot_keys(self, continuous):
        from animkit import euler
        from animkit.clip import Clip
        c = Clip("kneel", 1.0)
        # the right foot tips over as it kneels, until it turns past 180 against the bent shin (146 -> 216 degrees)
        feet = lambda t: {"right": ((0, 4.0, 6.0), (240.0 + 70.0 * t, 0, 0))}
        rk.Legs(self.rig).apply(c, hip=lambda t: (0, -6.0, 0), feet=feet, continuous=continuous)
        if continuous:
            euler.settle(c, "start")
        ch = c.bake()["bones"]["right_foot"]["rotation"]
        return [(float(t), v) for t, v in sorted(ch.items(), key=lambda kv: float(kv[0]))]

    def test_a_foot_past_180_keys_without_a_jump(self):
        from animkit import euler
        raw = self._foot_keys(False)
        self.assertGreater(max(euler.distance(a, b) for (_, a), (_, b) in zip(raw, raw[1:])), 180.0)   # the solver wraps
        got = self._foot_keys(True)
        self.assertLess(max(euler.distance(a, b) for (_, a), (_, b) in zip(got, got[1:])), 70.0 + 1e-3)   # its real turn
        self.assertEqual(euler.long_way({"animations": {"kneel": {"bones": {"right_foot": {"rotation": {
            repr(t): v for t, v in got}}}}}}), [])


class StrideTest(unittest.TestCase):
    """A walk loop as the titans' (each foot planted for ``duty`` of the cycle, sliding back from +half to -half
    ahead of the hip, then swung forward lifted), its stride from ``rk.stride`` for a stage's speed and size."""

    def setUp(self):
        self.gp = family.load("titans").gp
        self.geo = _geo(root=True)
        self.rig = rk.Rig(self.geo, self.gp)

    def _walk(self, half, period=1.4, duty=0.62, toe=0.0, pivot=False, lift=3.0, heel=0.0, wobble=0.0, left_half=None):
        """toe: the foot tips toe-down by up to that many degrees as it swings off (the titans' toe-off); heel: it comes
        down heel first, toe up by that many degrees, and rolls flat over the first quarter of its stance; both about its
        ankle unless ``pivot`` rolls it on its sole. wobble: a planted foot slides that far forward and back again in its
        stance. left_half: the left foot's own stride (the right keeps ``half``)."""
        import math
        from animkit.clip import Clip

        def foot(f, h):
            if f < duty:
                roll = -heel * max(0.0, 1 - f / (0.25 * duty)) ** 2
                return -h + 2 * h * f / duty - wobble * math.sin(math.pi * f / duty) ** 2, 0.0, roll
            g = (f - duty) / (1 - duty)
            pitch = toe * math.sin(math.pi * min(1, g * 1.6)) * (1 - g) - heel * max(0.0, 2 * g - 1) ** 2
            return h - 2 * h * g * g * (3 - 2 * g), lift * math.sin(math.pi * g), pitch

        def feet(t):
            out = {}
            for nm, off in (("right", 0.0), ("left", 0.5)):
                z, y, pitch = foot((t / period + off) % 1.0, left_half if nm == "left" and left_half is not None else half)
                out[nm] = ((0, y, z), (pitch, 0, 0))
            return out
        c = Clip("walk", period, loop=True)
        legs = rk.Legs(self.rig)
        legs.apply(c, hip=lambda t: (0, -3.0, 0), feet=legs.pivoted(feet) if pivot else feet,
                   planted=rk.PLANTED_DRIFT if toe or heel else None)     # as the walks: the soles held in the bake
        return c.bake()

    def _slide(self, anim, speed=21.7, size=1.16):
        from animkit import check
        geo = self.gp.load_geo({"minecraft:geometry": [{"description": {}, "bones": self.geo["bones"]}]})
        return check.foot_slide(self.gp, geo, anim, {"right": "right_foot", "left": "left_foot"}, speed, size)

    def test_a_stride_for_the_stage_keeps_the_feet_planted(self):
        from animkit import check
        speed, size, duty, period = 21.7, 1.16, 0.62, 1.4
        half = rk.stride(speed, size, duty, period)
        self.assertAlmostEqual(half, speed / size * duty * period / 2)
        feet = {"right": "right_foot", "left": "left_foot"}
        geo = self.gp.load_geo({"minecraft:geometry": [{"description": {}, "bones": self.geo["bones"]}]})
        med, worst = check.foot_slide(self.gp, geo, self._walk(half, period, duty), feet, speed, size)
        self.assertLess(med, 0.01)
        # the stage-1 stride drawn 16 % bigger slides 16 %: the check sees it
        med, _ = check.foot_slide(self.gp, geo, self._walk(rk.stride(speed, 1.0, duty, period), period, duty), feet, speed, size)
        self.assertAlmostEqual(med, 0.16, delta=0.01)
        self.assertGreater(med, check.SLIDE_MAX)

    def test_the_whole_contact_is_measured(self):
        # the foot tips toe-down as it swings off: about its ankle the toe stays on the ground for a while and is dragged
        # along it (the middle of the contact is clean: a check of its middle half passed it); rolled on its sole, the
        # toe pivots off where it stood
        from animkit import check
        half = rk.stride(21.7, 1.16, 0.62, 1.4)
        _, dragged = self._slide(self._walk(half, toe=24.0))
        self.assertGreater(dragged, check.SLIDE_MAX)
        _, rolled = self._slide(self._walk(half, toe=24.0, pivot=True))
        self.assertLess(rolled, 0.01)

    def test_the_worst_foot_counts(self):
        # only the left foot slides (its stride half again too long, 50 %): two of the four contacts, so the median says
        # 25 %; the check fails on the worst
        from animkit import check
        half = rk.stride(21.7, 1.16, 0.62, 1.4)
        med, worst = self._slide(self._walk(half, left_half=1.5 * half))
        self.assertAlmostEqual(worst, 0.5, delta=0.03)
        self.assertLess(med, worst - 0.15)
        self.assertGreater(worst, check.SLIDE_MAX)

    def test_a_slide_that_comes_back(self):
        # a planted foot slides 2 px forward and back to where it stood within its stance: no net way, but a slide
        from animkit import check
        half = rk.stride(21.7, 1.16, 0.62, 1.4)
        _, worst = self._slide(self._walk(half, wobble=2.0))
        self.assertGreater(worst, 2.0 * 1.16 / (21.7 * 0.62 * 1.4) - 0.01)       # the 2 px, of the contact's way
        self.assertGreater(worst, check.SLIDE_MAX)

    def test_every_corner_counts(self):
        # the foot comes down heel first and rolls flat: about its ankle, the heel corners (not the first corner, a toe
        # one) are dragged along the ground as they land; rolled on the sole, the heel lands where it stays, the toe
        # corners touch down after it (corners down at different times: the toe's move while it is still up is no slide)
        from animkit import check
        half = rk.stride(21.7, 1.16, 0.62, 1.4)
        _, dragged = self._slide(self._walk(half, heel=30.0))
        self.assertGreater(dragged, check.SLIDE_MAX)
        _, rolled = self._slide(self._walk(half, heel=30.0, pivot=True))
        self.assertLess(rolled, 0.01)

    def test_a_clip_with_no_whole_contact_is_refused(self):
        from animkit import check
        with self.assertRaises(check.NoContact):     # both feet held up off the ground all through
            self._slide(self._float())

    def _float(self):
        from animkit.clip import Clip
        c = Clip("walk", 1.0, loop=True)
        rk.Legs(self.rig).apply(c, hip=lambda t: (0, -1.0, 0), feet=lambda t: {nm: ((0, 2.0, 0), (0, 0, 0)) for nm in ("right", "left")})
        return c.bake()


def _arm_geo():
    """A trunk with a right arm (shoulder at 30, elbow 14 below it) and a fist box at the forearm's end (20 below)."""
    bone = lambda name, parent, pivot: {"name": name, "parent": parent, "pivot": list(pivot), "cubes": []}
    bones = [{"name": "root", "pivot": [0, 0, 0], "cubes": []}, bone("chest", "root", (0, 20, 0)),
             bone("right_arm", "chest", (-12, 30, 0)), bone("right_forearm", "right_arm", (-12, 16, 0))]
    bones[-1]["cubes"] = [{"origin": [-16, -4, -4], "size": [8, 8, 8], "uv": [0, 0]}]
    return {"bones": bones}


FIST = [(-16.0 + dx, y, dz) for dx in (0, 8) for y in (-4.0, 4.0) for dz in (-4.0, 4.0)]


class ContactTest(unittest.TestCase):
    def setUp(self):
        from animkit.clip import Clip
        self.gp = family.load("titans").gp
        self.rig = rk.Rig(_arm_geo(), self.gp)
        self.Clip = Clip

    def _solve(self, c, target, guess, **kw):
        return rk.solve(self.rig, c, 0.5, "right_arm", "right_forearm", (-12.0, -4.0, 0.0), target, guess, **kw)

    def test_ground_sets_the_lowest_corner(self):
        c = self.Clip("slam", 1.0)
        c.rot("chest", [(0, (0, 0, 0)), (1.0, (20, 0, 0))])
        r = self._solve(c, (-12.0, 0.0, -14.0), (-30, 0, 0, -10), ground=0.5, corners=FIST)
        self.assertAlmostEqual(rk.lowest(self.rig, c, 0.5, "right_arm", "right_forearm", r, FIST), -0.5, delta=rk.GROUND_TOL)
        c.rot("right_arm", [(0.5, tuple(r.arm))])
        c.rot("right_forearm", [(0.5, tuple(r.fore))])
        rk.check_contacts(self.rig, c)                       # keyed as solved: the corner stays
        c.f("right_arm", "position", lambda t: (0, 1.0, 0))  # a key written after the solve lifts the fist
        with self.assertRaisesRegex(AssertionError, "lowest corner"):
            rk.check_contacts(self.rig, c)

    def test_a_strict_contact_moved_later_fails(self):
        c = self.Clip("grip", 1.0)
        r = self._solve(c, (-12.0, 10.0, -26.0), (-38, 0, 0, -25), strict=0.3)
        c.rot("right_arm", [(0.5, tuple(r.arm))])
        c.rot("right_forearm", [(0.5, tuple(r.fore))])
        self.assertLess(rk.check_contacts(self.rig, c)[0], 0.3)
        c.f("right_arm", "rotation", lambda t: (6.0, 0, 0))
        with self.assertRaisesRegex(AssertionError, "off its target"):
            rk.check_contacts(self.rig, c)

    def test_follow_allows_for_the_shrug(self):
        target, guess = (-8.0, 60.0, -6.0), (-165, 0, 0, -10)      # overhead, where the shrug is in full
        follow = lambda a: rk.shrug_pos(self.rig, "right_arm", -1, a, 3.5, 2.0)
        for kw, ok in (({}, False), ({"follow": follow}, True)):
            c = self.Clip("clap", 1.0)
            r = self._solve(c, target, guess, strict=1.0, **kw)
            c.rot("right_arm", [(0.5, tuple(r.arm))])
            c.rot("right_forearm", [(0.5, tuple(r.fore))])
            rk.shrug(self.rig, c, ((-1, "right"),), 3.5, 2.0)
            if ok:
                self.assertLess(rk.check_contacts(self.rig, c)[0], 0.1)
            else:
                with self.assertRaises(AssertionError):    # the shrug moves the hand off by its 4 units
                    rk.check_contacts(self.rig, c)


class PlantedTest(unittest.TestCase):
    """A crouch that drops the pelvis hard (a snap), both feet planted: the per-channel 0.35 degrees let the soles drift
    off the floor; the planted chain holds them."""

    def setUp(self):
        self.gp = family.load("titans").gp

    def _drift(self, planted, hung=False):
        from animkit import check
        from animkit.clip import Clip, Track
        bones = _geo(root=not hung, soles=True)["bones"]
        rig = rk.Rig({"bones": bones}, self.gp)
        c = Clip("crouch", 2.0)
        hip = Track([(0.0, (0, -2.0, 0)), (0.6, (0, -3.0, 0.5)), (0.65, (0, -7.0, -1.0), "snap"), (2.0, (0, -3.0, 0))])
        body = Track([(0.0, (0, 0, 0)), (0.65, (14, 6, 0), "snap"), (2.0, (4, 0, 0))])
        (rk.BodyLegs if hung else rk.Legs)(rig).apply(c, hip=hip, body_rot=body, feet=lambda t: {"left": ((0, 0, -3.0), (0, 0, 0))},
                                                     planted=planted)
        anim = c.bake()
        feet = {"right": "right_foot", "left": "left_foot"}
        geo = self.gp.load_geo({"minecraft:geometry": [{"description": {}, "bones": bones}]})
        worst = 0.0
        for k in range(0, 161):            # quarter ticks: GeckoLib's frames land between the samples too
            t = k * 0.0125
            a = check.soles(self.gp, geo, rk.clip_pose(c, t), feet)
            b = check.soles(self.gp, geo, self.gp.sample_anim(anim, t), feet)
            for sd in feet:
                self.assertLess(a[sd][:, 1].min(), rk.PLANTED_Y)  # planted as authored, all through
                worst = max(worst, float(np.linalg.norm(a[sd] - b[sd], axis=1).max()))
        return worst

    def test_planted_soles_stay_within_a_hundredth(self):
        self.assertGreater(self._drift(None), 0.02)                 # the bake alone lets them drift
        self.assertLess(self._drift(rk.PLANTED_DRIFT), 0.01)

    def test_a_contact_that_ends_between_two_samples(self):
        # the left foot stands while the pelvis drops and turns, and lifts off at ticks 12.15 and 12.2, between the
        # sample at 12 and the half-tick the chain used to look at only: there the sole had already left the ground, so
        # its planted end strayed up to 0.22 from where it stands; the chain finds the contact's edge and holds it
        import math
        from animkit import check
        from animkit.clip import Clip, Track
        bones = _geo(root=True)["bones"]
        rig = rk.Rig({"bones": bones}, self.gp)
        geo = self.gp.load_geo({"minecraft:geometry": [{"description": {}, "bones": bones}]})
        feet_b = {"right": "right_foot", "left": "left_foot"}
        for lift in (0.6075, 0.61):
            c = Clip("lift", 1.2)
            hip = Track([(0.0, (0, -2.0, 0)), (0.5, (0, -3.0, 0.5)), (0.7, (0, -6.0, -1.0), "in"), (1.2, (0, -3.0, 0))])
            body = Track([(0.0, (0, 0, 0)), (0.7, (12, 8, 0), "in"), (1.2, (4, 0, 0))])

            def feet(t, lift=lift):
                g = min(1.0, max(0.0, (t - lift) / 0.15))
                return {"left": ((0, 4.0 * math.sin(0.5 * math.pi * g), -3.0 - 6.0 * g * g), (0, 0, 0))}
            rk.Legs(rig).apply(c, hip=hip, body_rot=body, feet=feet, planted=rk.PLANTED_DRIFT)
            anim = c.bake()
            worst = 0.0
            for k in range(0, 24 * 32 + 1):                # 32 frames a tick
                t = k / 640
                a = check.soles(self.gp, geo, rk.clip_pose(c, t), feet_b)
                b = check.soles(self.gp, geo, self.gp.sample_anim(anim, t), feet_b)
                for sd in feet_b:
                    if a[sd][:, 1].min() < rk.PLANTED_Y:
                        worst = max(worst, float(np.linalg.norm(a[sd] - b[sd], axis=1).max()))
            self.assertLess(worst, rk.PLANTED_DRIFT, f"lifting at {lift}")

    def test_a_sole_that_trembles_between_two_samples(self):
        # the left foot trembles on the ground at the tick rate (a quake under it), on its rest at every sample and
        # every half-tick: only the chain's probes between those (its eighths) see the 0.3 px it strays; the bake samples
        # there, and the sole keeps to a tenth of its tremor (the share a moving sole may stray)
        import math
        from animkit import check
        from animkit.clip import Clip
        bones = _geo(root=True)["bones"]
        rig = rk.Rig({"bones": bones}, self.gp)
        geo = self.gp.load_geo({"minecraft:geometry": [{"description": {}, "bones": bones}]})
        feet_b = {"right": "right_foot", "left": "left_foot"}
        amp = 0.3
        quake = lambda t: amp * math.sin(2 * math.pi * 20 * t) * (1.0 if 0.3 <= t <= 0.7 else 0.0)
        c = Clip("quake", 1.0)
        rk.Legs(rig).apply(c, hip=lambda t: (0, -3.0 + 0.5 * math.sin(3 * t), 0), feet=lambda t: {"left": ((0, 0, quake(t)), (0, 0, 0))},
                           planted=rk.PLANTED_DRIFT)
        anim = c.bake()
        worst = 0.0
        for k in range(0, 20 * 32 + 1):
            t = k / 640
            a = check.soles(self.gp, geo, rk.clip_pose(c, t), feet_b)
            b = check.soles(self.gp, geo, self.gp.sample_anim(anim, t), feet_b)
            worst = max(worst, float(np.linalg.norm(a["left"] - b["left"], axis=1).max()))
        self.assertLess(worst, 0.1 * amp)

    def test_body_hung_soles_too(self):
        # the legs under the body (BodyLegs): the body's offset and turn carry the soles, so the chain must reduce the
        # body with each leg; without it no sole ever counted as down and they drifted 0.22 either way
        self.assertGreater(self._drift(None, hung=True), 0.02)
        self.assertLess(self._drift(rk.PLANTED_DRIFT, hung=True), 0.01)


if __name__ == "__main__":
    unittest.main()
