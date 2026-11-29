"""Euler triples that take the short way (animkit.euler):

- the other branch is the same rotation, also over a rest rotation;
- ``nearest`` unwraps across +-180 and across the branch;
- ``continuous`` turns a solver's wrapped samples into a smooth track that depends on t only;
- ``anchor_end`` and ``settle`` bring a track that winds, or comes back over the lock on the other branch, to end on
  the solver's own triple, settle with a seam where it shows next to nothing, sampled by the bake;
- ``sample_finer`` samples a fast twirl until the per-axis lerp keeps to its path;
- ``long_way``/``check`` flag the Sun Herald's long-way keys (its staff in the eclipse, a foot in the kneel), and leave
  step keys, real big turns and short ones alone.

    cd tools/art && python -m unittest animkit.test_euler -v
"""
import math
import unittest

import numpy as np

from animkit import euler


def _rx(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])


def _ry(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])


def _rz(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


def rot(e, signs=(-1, 1, -1)):
    """Bedrock Euler degrees to a matrix, z then y then x (the families' geo_preview.rot_b: signs (-1, 1, -1))."""
    x, y, z = (math.radians(v) for v in e)
    sx, sy, sz = signs
    return _rz(sz * z) @ _ry(sy * y) @ _rx(sx * x)


def from_matrix(m):
    """The inverse of rot, in (-180, 180] as the solvers return it (geo_preview.euler_from_matrix)."""
    b = math.asin(max(-1.0, min(1.0, -m[2, 0])))
    c = math.atan2(m[2, 1], m[2, 2])
    a = math.atan2(m[1, 0], m[0, 0])
    return np.array([-math.degrees(c), math.degrees(b), -math.degrees(a)])


def angle(A, B):
    return math.degrees(math.acos(max(-1.0, min(1.0, (np.trace(A.T @ B) - 1) / 2))))


STAFF_REST = (45.6454, 6.2386, -6.4998)   # the Sun Herald's staff


def anim(bone, keys, name="clip"):
    """An animation file with one rotation channel: keys [(tick, [x, y, z])]."""
    ch = {repr(round(t * euler.TICK, 5)): list(v) for t, v in keys}
    return {"format_version": "1.8.0", "animations": {name: {"bones": {bone: {"rotation": ch}}}}}


class Branches(unittest.TestCase):
    def test_other_branch_is_the_same_rotation(self):
        rng = np.random.default_rng(3)
        for _ in range(200):
            e = rng.uniform(-180, 180, 3)
            for rest in ((0, 0, 0), STAFF_REST):
                a, b = euler.branches(e, rest)
                np.testing.assert_allclose(a, e)
                for signs in ((-1, 1, -1), (1, 1, 1), (-1, -1, 1)):
                    R0 = rot(np.add(rest, a), signs)
                    R1 = rot(np.add(rest, b), signs)
                    self.assertLess(angle(R0, R1), 1e-4)


class Nearest(unittest.TestCase):
    def test_across_the_wrap(self):
        np.testing.assert_allclose(euler.nearest((170, 0, 0), (-175, 0, 0)), (185, 0, 0))
        np.testing.assert_allclose(euler.nearest((-350, 10, 0), (5, 10, 0)), (-355, 10, 0))

    def test_across_the_branch(self):
        # the herald's eclipse, clip ticks 10 -> 11: 13.6 deg apart in the world, 173 deg apart per axis
        prev, e = np.array([-120.395, 45.168, 180.0]), np.array([52.275, 44.708, 14.926])
        got = euler.nearest(prev, e, STAFF_REST)
        self.assertLess(angle(rot(np.add(STAFF_REST, got)), rot(np.add(STAFF_REST, e))), 1e-4)
        self.assertLess(euler.distance(prev, got), 80.0)
        self.assertGreater(euler.distance(prev, e), 170.0)

    def test_ties_keep_the_own_branch(self):
        np.testing.assert_allclose(euler.nearest((0, 0, 0), (10, 20, 30)), (10, 20, 30))


class Continuous(unittest.TestCase):
    def setUp(self):
        # a smooth Euler track (x through the wrap, y clear of the lock) and a solver's samples of it: each the same
        # rotation, but on either branch and wrapped by whole turns, as a matrix decomposition hands them out
        self.E = lambda t: np.array([-170 + 300 * t, 40 + 30 * math.sin(3 * t), 170 - 250 * t])

        def raw(t):
            k = int(round(t * 1e6)) * 2654435761 % 2 ** 32
            e = euler.branches(self.E(t), STAFF_REST)[k % 2]
            return e + 360.0 * np.array([(k >> 1) % 3 - 1, (k >> 3) % 3 - 1, (k >> 5) % 3 - 1])
        self.raw = raw

    def test_smooth_and_the_same_rotation(self):
        g = euler.continuous(self.raw, STAFF_REST)
        ts = [k * 0.01 for k in range(201)]
        vals = [g(t) for t in ts]
        raw_jump = max(euler.distance(self.raw(a), self.raw(b)) for a, b in zip(ts, ts[1:]))
        self.assertGreater(raw_jump, 90.0)                  # the raw samples do jump
        smooth = max(euler.distance(self.E(a), self.E(b)) for a, b in zip(ts, ts[1:]))
        for t, v in zip(ts, vals):
            self.assertLess(angle(rot(np.add(STAFF_REST, v)), rot(np.add(STAFF_REST, self.E(t)))), 1e-4)
        for a, b in zip(vals, vals[1:]):
            self.assertLess(euler.distance(a, b), smooth + 1e-6)

    def test_order_does_not_matter(self):
        ts = [k * 0.017 for k in range(118)]
        fwd = [euler.continuous(self.raw, STAFF_REST)(t) for t in ts]
        g = euler.continuous(self.raw, STAFF_REST)
        back = [g(t) for t in reversed(ts)][::-1]
        np.testing.assert_allclose(fwd, back)


def solver(E):
    """A solver's samples of a smooth Euler track E(t): the rotation, decomposed in (-180, 180]."""
    return lambda t: from_matrix(rot(E(t)))


class Settle(unittest.TestCase):
    def test_a_whole_turn_anchored_at_the_end(self):
        g = euler.continuous(solver(lambda t: np.array([360.0 * t, 20.0, 0.0])))
        self.assertAlmostEqual(g(1.0)[0], 360.0, places=6)            # the lift winds once
        g.anchor_end(1.0)
        np.testing.assert_allclose(g(1.0), [0.0, 20.0, 0.0], atol=1e-6)
        np.testing.assert_allclose(g(0.0), [-360.0, 20.0, 0.0], atol=1e-6)
        ts = [k / 100 for k in range(101)]
        self.assertLess(max(euler.distance(g(a), g(b)) for a, b in zip(ts, ts[1:])), 4.0)

    def test_over_the_lock_and_back_on_the_other_branch(self):
        # up through the lock (y = 90) to 115, then on to (180, 180, 180), the rest pose on the other branch
        def E(t):
            if t <= 0.5:
                return np.array([0.0, 230.0 * t, 0.0])
            return np.array([0.0, 115.0, 0.0]) + (t - 0.5) / 0.5 * np.array([180.0, 65.0, 180.0])
        g = euler.continuous(solver(E))
        self.assertTrue(euler.Map.between(g(1.0), [0.0, 0.0, 0.0], (0, 0, 0)).branch)
        seams = g.settle(1.0)
        self.assertEqual(len(seams), 1)
        t0, t1 = seams[0]
        self.assertAlmostEqual(t0, 90.0 / 230.0, delta=0.01)         # where the path passes the lock
        self.assertLess(euler.window(g(t0), g(t1)), 2.0)              # so the switch shows next to nothing
        np.testing.assert_allclose(g(1.0), [0.0, 0.0, 0.0], atol=1e-6)
        np.testing.assert_allclose(g(0.0), [0.0, 0.0, 0.0], atol=1e-6)
        ts = sorted(set([k / 200 for k in range(201)]) - {t1})
        for a, b in zip(ts, ts[1:]):
            if a < t1 <= b:
                continue
            self.assertLess(angle(rot(g(a)), rot(g(b))), 3.0)
            self.assertLess(euler.distance(g(a), g(b)), 30.0)

    def test_settle_on_a_clip_samples_the_seams(self):
        from animkit.clip import Clip
        c = Clip("test", 1.0)

        def E(t):
            if t <= 0.5:
                return np.array([0.0, 230.0 * t, 0.0])
            return np.array([0.0, 115.0, 0.0]) + (t - 0.5) / 0.5 * np.array([180.0, 65.0, 180.0])
        euler.track(c, "arm", solver(E))
        seams = euler.settle(c, "both")
        self.assertEqual(len(seams), 1)
        st = set(c.sample_times().values())
        self.assertTrue(set(seams[0]) <= st)
        ch = c.bake()["bones"]["arm"]["rotation"]
        self.assertEqual(ch["1.0"], [0.0, 0.0, 0.0])


class SampleFiner(unittest.TestCase):
    def test_a_fast_twirl_about_a_tilted_axis(self):
        from animkit.clip import Clip
        n = np.array([0.6, 0.8, 0.0])

        def R(t):
            a = math.radians(2400.0 * t)              # 120 deg a tick
            K = np.array([[0, -n[2], n[1]], [n[2], 0, -n[0]], [-n[1], n[0], 0]])
            return np.eye(3) + math.sin(a) * K + (1 - math.cos(a)) * K @ K
        c = Clip("twirl", 0.5)
        euler.track(c, "staff", lambda t: from_matrix(R(t)))
        euler.track(c, "hand", lambda t: np.zeros(3))
        added = euler.sample_finer(c, ["hand", "staff"], {})
        self.assertGreater(len(added), 0)
        self.assertEqual(euler.sample_finer(c, ["hand", "staff"], {}), [])   # nothing left to add


class LongWay(unittest.TestCase):
    def test_flags_the_herald_staff_and_foot(self):
        staff = anim("staff", [(10, [-120.395, 45.168, 180]), (11, [52.275, 44.708, 14.926])], "attack.eclipse")
        hits = euler.long_way(staff, {"staff": STAFF_REST})
        self.assertEqual([h[:4] for h in hits], [("attack.eclipse", "staff", 10.0, 11.0)])
        foot = anim("left_foot", [(19, [150.3, 0, 0]), (20, [-173.0, 0, 0])], "intro")
        self.assertEqual(len(euler.long_way(foot)), 1)
        with self.assertRaises(AssertionError) as e:
            euler.check(foot, label="sun_herald")
        self.assertIn("intro left_foot", str(e.exception))

    def test_leaves_step_keys_real_turns_and_short_ones(self):
        seam = {"0.13248": [22.231, 23.28, 180], "0.13258": [22.231, 23.28, -180], "0.15": [3.2, 48.2, -124.4]}
        data = {"animations": {"c": {"bones": {"staff": {"rotation": seam}}}}}
        self.assertEqual(euler.long_way(data, {"staff": STAFF_REST}), [])        # the 0.1 ms seam is a step
        self.assertEqual(euler.long_way(anim("arm", [(0, [0, 0, 0]), (4, [-120, 0, 0])])), [])   # a real 120 deg swing
        self.assertEqual(euler.long_way(anim("arm", [(0, [0, 0, 0]), (4, [80, 0, 0])])), [])     # under 90
        # a whole turn between two keys spins the bone round once, for nothing
        self.assertEqual(len(euler.long_way(anim("arm", [(0, [10, 0, 0]), (1, [370, 0, 0])]))), 1)

    def test_leaves_a_pass_by_the_lock(self):
        # next to the lock x and z swing together (here z - x stays put) while the bone barely turns: the other branch
        # is close by too, but the lerp does not go the long way
        data = anim("arm", [(0, [0, 88, 0]), (1, [126, 88, 126])])
        self.assertEqual(euler.long_way(data, long=-1)[0][:4], ("clip", "arm", 0.0, 1.0))   # the raw rule fires
        self.assertEqual(euler.long_way(data), [])
        path, direct = euler.lerp_path([0, 88, 0], [126, 88, 126])
        self.assertLess(path - direct, 10.0)

    def test_rest_rotation_changes_the_branch(self):
        # the same pair, read without the staff's rest, would not see the branch quite as close
        a, b = [-120.395, 45.168, 180], [52.275, 44.708, 14.926]
        data = anim("staff", [(10, a), (11, b)])
        with_rest = euler.long_way(data, {"staff": STAFF_REST})[0][5]
        without = euler.long_way(data)[0][5]
        self.assertNotEqual(with_rest, without)

    def test_rests_of_a_geo(self):
        geo = {"minecraft:geometry": [{"bones": [{"name": "staff", "rotation": list(STAFF_REST)}, {"name": "body"}]}]}
        self.assertEqual(euler.rests_of(geo), {"staff": STAFF_REST})


if __name__ == "__main__":
    unittest.main()
