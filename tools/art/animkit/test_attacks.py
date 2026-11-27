"""The attack-clip timing contract (animkit.attacks) holds: a converted boss's attack clip without the lead, or with
another anchor, fails the export; a clip made with ``Attacks.clip`` passes; ``_chain`` clips, clips of no attack in the
timings and unconverted bosses are left alone; and both families' ``export_anims`` run the check before writing.

    cd tools/art && python -m unittest animkit.test_attacks -v
"""
import os
import tempfile
import unittest

from animkit import attacks, family, timings
from animkit.clip import Clip, Retime, tk


def _timings(converted=True):
    """A small boss: slam (18+4+16, stage 1), roar (10+6+10, stage 3), lunge (12+4+8, skips its windup in a chain)."""
    def attack(aid, w, a, r, stages=(1, 2, 3), chain=False):
        return {"id": aid, "clip": f"attack.{aid}", "windup": w, "active": a, "recovery": r, "duration": w + a + r,
                "impact": w, "stages": list(stages), "ultimate": False, "chainSkipsWindup": chain}
    return timings.Timings({
        "boss": "test_boss", "fullAnimationSet": converted, "blend": {"main": 5, "attack": 4},
        "lead": {"attack": 4, "scene": 6},
        "scenes": {"intro": {"cinematic": 120, "veteran": 40}, "transition": {"cinematic": 70, "plain": 30},
                   "death": {"cinematic": 140, "plain": 80}, "stagger": 50, "maxSpeed": 2.0},
        "attacks": [attack("slam", 18, 4, 16), attack("roar", 10, 6, 10, stages=(3,)), attack("lunge", 12, 4, 8, chain=True)],
        "combos": [], "points": {}, "beats": {"attack.slam": {"hits": [18]}},
    })


class AttackContract(unittest.TestCase):
    def setUp(self):
        self.t = _timings()
        self.staged = []
        self.a = attacks.Attacks(self.t, stage_base=lambda c: self.staged.append(c.name))

    def test_made_clips_pass(self):
        slam = self.a.clip("slam", 18, 4, 16)
        roar = self.a.clip("roar", 10, 6, 10, ends=(4, 22))
        self.assertEqual((slam.retime.lead, slam.retime.anchor), (4, 10.0))   # 8 ticks before the impact
        self.assertEqual(roar.retime.anchor, 6.0)                             # at least 2 after the lead
        self.assertEqual((slam.stage, roar.stage), (0, 2))
        self.assertEqual(self.staged, ["attack.roar"])
        self.assertEqual(slam.length, tk(38))
        attacks.check("test_boss", [slam, roar], self.t)

    def test_windows_and_beats_are_asserted(self):
        with self.assertRaises(AssertionError):
            self.a.clip("slam", 18, 4, 15)
        with self.assertRaises(AssertionError):
            self.a.clip("roar", 10, 6, 10)          # a stage-3 attack needs its stage pose's ticks
        self.assertEqual(self.a.beat("attack.slam", "hits", (18,)), [18])
        with self.assertRaises(AssertionError):
            self.a.beat("attack.slam", "hits", (17,))

    def test_clip_without_the_lead_fails(self):
        bare = Clip("attack.slam", tk(38))          # authored in server ticks, never retimed: impacts 4 ticks late
        with self.assertRaises(AssertionError) as e:
            attacks.check("test_boss", [bare], self.t)
        self.assertIn("attack.slam (no Retime", str(e.exception))

    def test_clip_with_another_anchor_fails(self):
        odd = Clip("attack.slam", tk(38))
        odd.retime = Retime(4, 20)                  # anchored past the impact: the impact would move less than the lead
        with self.assertRaises(AssertionError):
            attacks.check("test_boss", [odd], self.t)
        none = Clip("attack.slam", tk(38))
        none.retime = Retime(0, 10)                 # no lead at all
        with self.assertRaises(AssertionError):
            attacks.check("test_boss", [none], self.t)

    def test_exempt_clips(self):
        chain = Clip("attack.lunge_chain", tk(12))  # starts on the impact: nothing to squeeze, no Retime
        pulse = Clip("attack.grounding_pulse", tk(26))   # the AI's own move, in no moveset
        loop = Clip("idle", tk(60), loop=True)
        attacks.check("test_boss", [chain, pulse, loop], self.t)
        attacks.check("test_boss", [Clip("attack.slam", tk(38))], _timings(converted=False))
        with self.assertRaises(AssertionError):
            Retime(4, 4)                            # why a chain clip cannot lead: the anchor must come after it

    def test_family_exports_refuse_a_bare_attack_clip(self):
        """Both families' export_anims run the check before writing: here for the Frost Titan, which is converted."""
        self.assertTrue(timings.load("frost_titan").converted)
        for fam_name in family.FAMILIES:
            fam = family.load(fam_name)
            lib = __import__("titanlib" if fam_name == "titans" else "bosslib")
            with tempfile.TemporaryDirectory() as d:
                path = os.path.join(d, "frost_titan.animation.json")
                with self.assertRaises(AssertionError, msg=fam.name):
                    lib.export_anims([Clip("attack.slam", tk(38))], path)
                self.assertFalse(os.path.exists(path), f"{fam.name}: nothing written for a refused set")


if __name__ == "__main__":
    unittest.main()
