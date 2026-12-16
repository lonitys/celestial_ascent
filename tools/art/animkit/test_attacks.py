"""The attack-clip timing contract (animkit.attacks) holds: a converted boss's attack clip without the lead, or with
another anchor, fails the export; a clip made with ``Attacks.clip`` passes and carries the lead marker in the file,
which validate's contract check reads (missing or wrong fails); only ``attack.grounding_pulse`` and the ``_chain`` clip
of a chain-skipping attack are exempt (a typo fails); unconverted bosses are left alone; both families' ``export_anims``
run the check before writing and write the marker; and ``contract.stages`` counts the stages a boss's timings give
(``lookStages``), else a fourth only where an attack runs in it, its stage changes and its idles' base poses with them,
and a stage change of its own length (``transitionByStage``).

    cd tools/art && python -m unittest animkit.test_attacks -v
"""
import json
import os
import tempfile
import unittest

from animkit import attacks, contract, family, timings
from animkit.clip import Clip, Retime, tk


def _timings(converted=True):
    """A small boss: slam (18+4+16, stage 1), roar (10+6+10, stage 3), lunge (12+4+8, skips its windup in a chain),
    whip_chain (8+4+8: a real attack whose own id ends in _chain)."""
    def attack(aid, w, a, r, stages=(1, 2, 3), chain=False):
        return {"id": aid, "clip": f"attack.{aid}", "windup": w, "active": a, "recovery": r, "duration": w + a + r,
                "impact": w, "stages": list(stages), "ultimate": False, "chainSkipsWindup": chain}
    return timings.Timings({
        "boss": "test_boss", "fullAnimationSet": converted, "blend": {"main": 5, "attack": 4},
        "lead": {"attack": 4, "scene": 6},
        "scenes": {"intro": {"cinematic": 120, "veteran": 40}, "transition": {"cinematic": 70, "plain": 30},
                   "death": {"cinematic": 140, "plain": 80}, "stagger": 50, "maxSpeed": 2.0},
        "attacks": [attack("slam", 18, 4, 16), attack("roar", 10, 6, 10, stages=(3,)), attack("lunge", 12, 4, 8, chain=True),
                    attack("whip_chain", 8, 4, 8)],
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
        chain = Clip("attack.lunge_chain", tk(12))  # lunge skips its windup in a chain: starts on the impact, no Retime
        pulse = Clip("attack.grounding_pulse", tk(26))   # the AI's own move, in no moveset
        loop = Clip("idle", tk(60), loop=True)
        attacks.check("test_boss", [chain, pulse, loop], self.t)
        attacks.check("test_boss", [Clip("attack.slam", tk(38))], _timings(converted=False))
        with self.assertRaises(AssertionError):
            Retime(4, 4)                            # why a chain clip cannot lead: the anchor must come after it

    def test_only_the_named_exemptions(self):
        for name, length in (("attack.slam_chain", 20),   # slam does not skip its windup: no exemption for its _chain
                             ("attack.whip_chain", 20),   # a real attack whose own id ends in _chain
                             ("attack.slma", 38)):        # a typo (or a stale timings file): no such attack
            with self.assertRaises(AssertionError, msg=name):
                attacks.check("test_boss", [Clip(name, tk(length))], self.t)
        attacks.check("test_boss", [self.a.clip("whip_chain", 8, 4, 8)], self.t)   # made to its timings: fine

    def test_baked_clips_carry_the_lead_marker(self):
        slam = self.a.clip("slam", 18, 4, 16)
        self.assertEqual(attacks.baked(slam)[attacks.MARKER], [4, 10])
        self.assertNotIn(attacks.MARKER, attacks.baked(Clip("idle", tk(60), loop=True)))
        self.assertNotIn(attacks.MARKER, attacks.baked(Clip("attack.lunge_chain", tk(12))))

    def _anims(self, *clips):
        return {c.name: json.loads(json.dumps(attacks.baked(c))) for c in clips}

    def test_contract_reads_the_marker(self):
        """validate's contract check: every attack clip needs the timings' marker; exemptions as at the export."""
        good = self._anims(self.a.clip("slam", 18, 4, 16), self.a.clip("roar", 10, 6, 10, ends=(4, 22)),
                           self.a.clip("lunge", 12, 4, 8), self.a.clip("whip_chain", 8, 4, 8),
                           Clip("attack.lunge_chain", tk(12)), Clip("attack.grounding_pulse", tk(26)))
        self.assertEqual(contract.check_leads(good, self.t), [])
        missing = dict(good, **self._anims(Clip("attack.slam", tk(38))))       # exported unconverted, or by hand
        self.assertEqual(len(contract.check_leads(missing, self.t)), 1)
        self.assertIn("no lead marker", contract.check_leads(missing, self.t)[0])
        wrong = json.loads(json.dumps(good))
        wrong["attack.slam"][attacks.MARKER] = [4, 14]
        self.assertIn("lead marker [4, 14]", contract.check_leads(wrong, self.t)[0])
        stray = dict(good, **self._anims(Clip("attack.slam_chain", tk(20)), Clip("attack.slma", tk(38))))
        self.assertEqual(len(contract.check_leads(stray, self.t)), 2)
        self.assertTrue(any("no lead marker" in e for e in contract.check(missing, self.t)),
                        "contract.check (what validate.py runs) includes the lead check")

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
                # A boss without timings exports as before, the marker written into its retimed attack clip.
                ok = os.path.join(d, "unit_test_boss.animation.json")
                lib.export_anims([self.a.clip("slam", 18, 4, 16), Clip("idle", tk(60), loop=True)], ok)
                with open(ok, encoding="utf-8") as f:
                    written = json.load(f)["animations"]
                self.assertEqual(written["attack.slam"][attacks.MARKER], [4, 10], fam.name)
                self.assertNotIn(attacks.MARKER, written["idle"], fam.name)


def _four_stages():
    """``_timings()`` with one more attack, ``dive`` (8+4+8), that runs only in a fourth stage (a boss whose looks have
    four stages, as the First Ascendant's realms)."""
    t = _timings()
    data = dict(t.data, attacks=t.data["attacks"] + [{"id": "dive", "clip": "attack.dive", "windup": 8, "active": 4,
                                                      "recovery": 8, "duration": 20, "impact": 8, "stages": [4],
                                                      "ultimate": False, "chainSkipsWindup": False}])
    return timings.Timings(data)


class StageCount(unittest.TestCase):
    """``contract.stages``: three stages unless an attack runs in a later one; the scene lengths and base poses follow."""

    def test_three_stages(self):
        t = _timings()
        self.assertEqual(contract.stages(t), 3)
        lengths = contract.expected_lengths(t)
        self.assertEqual((lengths["phase2"], lengths["phase3"]), (3.5, 3.5))
        self.assertNotIn("phase4", lengths)

    def test_four_stages(self):
        t = _four_stages()
        self.assertEqual(contract.stages(t), 4)
        lengths = contract.expected_lengths(t)
        self.assertEqual([lengths[f"phase{p}"] for p in (2, 3, 4)], [3.5, 3.5, 3.5])
        self.assertEqual(lengths["attack.dive"], 1.0)
        self.assertEqual(contract.STAGE_IDLE[4], "idle_p4")

    def test_a_fourth_stage_attack_starts_on_idle_p4(self):
        """The base-pose check takes a stage-4 attack's reference from idle_p4: on it the attack passes; on another pose,
        or with no idle_p4 at all, it fails."""
        t = _four_stages()
        pose = lambda x: {"bones": {"arm": {"rotation": {"0.0": [x, 0, 0], "1.0": [x, 0, 0]}}}}
        anims = {"idle": pose(0), "idle_p2": pose(0), "idle_p3": pose(0), "idle_p4": pose(30), "attack.dive": pose(30)}
        dive = [e for e in contract.check(anims, t) if "attack.dive" in e and "base pose" in e]
        self.assertEqual(dive, [])
        anims["attack.dive"] = pose(0)
        self.assertTrue(any("attack.dive" in e and "idle_p4" in e for e in contract.check(anims, t)))
        del anims["idle_p4"]
        self.assertTrue(any("no idle_p4" in e for e in contract.check(anims, t)))

    def test_a_stage_change_of_its_own_length(self):
        """``transitionByStage`` (a boss whose change into one stage is a scene of its own: the First Ascendant's break into
        stage 5) gives that stage change its own length; the others keep the common pair, and a scene's speed and ticks
        follow the stage asked for."""
        t = _four_stages()
        t = timings.Timings(dict(t.data, scenes=dict(t.data["scenes"], transitionByStage={"4": {"cinematic": 140, "plain": 60}})))
        lengths = contract.expected_lengths(t)
        self.assertEqual([lengths[f"phase{p}"] for p in (2, 3, 4)], [3.5, 3.5, 7.0])
        self.assertEqual((t.transition(4, "cinematic"), t.transition(4, "plain")), (140, 60))
        self.assertEqual((t.transition(3, "cinematic"), t.transition(3, "plain")), (70, 30))
        self.assertEqual(t.scene_speed("transition", "cinematic", 140, stage=4), 1.0)
        self.assertEqual(t.scene_speed("transition", "plain", 140, stage=4), 2.0)    # 140 / 60, held at maxSpeed
        self.assertEqual(t.scene_speed("transition", "cinematic", 140), 2.0)        # no stage: the common 70
        self.assertEqual(t.scene_tick("transition", "cinematic", 100, 140, stage=4), 106)   # 1 + (5 + 100) / 1

    def test_look_stages_from_the_timings(self):
        """``lookStages`` (CelestialBoss.lookStages, written only where it is not 3: the First Ascendant's) sets the stage
        count, so a stage-5 attack of a boss whose looks still have four asks for no "phase5"; raised to 5, phase5 has the
        break's own length (``transitionByStage``), idle_p5 is stage 5's base pose and phase5 a scene (the head free).
        Without ``lookStages`` the last stage an attack runs in counts, as before."""
        t = _four_stages()
        gale = {"id": "gale", "clip": None, "windup": 8, "active": 4, "recovery": 8, "duration": 20, "impact": 8,
                "stages": [5], "ultimate": False, "chainSkipsWindup": False}
        five = dict(t.data, attacks=t.data["attacks"] + [gale],
                    scenes=dict(t.data["scenes"], transitionByStage={"5": {"cinematic": 140, "plain": 60}}))
        t4 = timings.Timings(dict(five, lookStages=4))
        self.assertEqual(contract.stages(t4), 4)
        self.assertNotIn("phase5", contract.expected_lengths(t4))
        t5 = timings.Timings(dict(five, lookStages=5))
        self.assertEqual(contract.stages(t5), 5)
        self.assertEqual(contract.expected_lengths(t5)["phase5"], 7.0)
        self.assertEqual(contract.stages(timings.Timings(five)), 5)
        self.assertEqual(contract.STAGE_IDLE[5], "idle_p5")
        self.assertIn("phase5", Clip.HEAD_FREE)


if __name__ == "__main__":
    unittest.main()
