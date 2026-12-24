"""A boss's timings as Java has them: tools/art/timings/<boss>.json, written from the registered attacks
(boss/BossTimings.java; ``./gradlew runGameTestServer -PwriteTimings``) and checked against the live values by the
GameTest TimingsTests, so a stale file fails loudly. The art scripts and validate.py read it instead of copying numbers.

    t = timings.load("frost_titan")
    a = t.attack("slam")          # a.windup, a.active, a.recovery, a.duration, a.impact, a.stages, a.min_stage, a.clip
    t.lead_attack                 # ticks an attack clip shows behind the server (the "attack" controller's blend)
    t.lead_scene                  # ticks a scene clip shows behind its scene at speed 1 ("main"'s blend + 1)
    t.scene("death", "plain")     # 80
    t.transition(5, "cinematic")  # 140: the change into stage 5, where the boss's timings give it (transitionByStage)
    t.point("grasp_grip")         # (x, y, z) model pixels
    t.beat("attack.slam_triple", "impacts")   # [16, 29, 42]
    t.scene_tick("death", "plain", 96, 140)   # 59: the scene tick the clip shows its tick 96 on (sceneTickOf)
    t.clip_tick("death", "plain", 60, 140)    # 98.25: what the clip shows on scene tick 60
"""
import json
import math
import os

DIR = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "timings")


class Attack:
    def __init__(self, d):
        self.id = d["id"]
        self.clip = d["clip"]
        self.windup, self.active, self.recovery = d["windup"], d["active"], d["recovery"]
        self.duration, self.impact = d["duration"], d["impact"]
        self.stages = list(d["stages"])
        self.min_stage = min(self.stages)
        self.ultimate = d["ultimate"]
        self.chain_skips_windup = d["chainSkipsWindup"]

    def windows(self):
        return self.windup, self.active, self.recovery

    def __repr__(self):
        return f"Attack({self.id}: {self.windup}+{self.active}+{self.recovery}, stages {self.stages})"


class Timings:
    def __init__(self, data):
        self.data = data
        self.boss = data["boss"]
        self.converted = data["fullAnimationSet"]
        # How many looks the boss has (CelestialBoss.lookStages), where its timings say (only where it is not 3), else None.
        self.look_stages = data.get("lookStages")
        self.blend_main, self.blend_attack = data["blend"]["main"], data["blend"]["attack"]
        self.lead_attack, self.lead_scene = data["lead"]["attack"], data["lead"]["scene"]
        self.attacks = [Attack(a) for a in data["attacks"]]
        self._by_id = {a.id: a for a in self.attacks}
        self._by_clip = {a.clip: a for a in self.attacks if a.clip}

    def attack(self, attack_id):
        if attack_id not in self._by_id:
            raise KeyError(f"{self.boss} has no attack {attack_id} (timings: {sorted(self._by_id)})")
        return self._by_id[attack_id]

    def attack_for_clip(self, clip):
        """The attack that plays this clip ("attack.<id>"), or None."""
        return self._by_clip.get(clip)

    def scene(self, name, mode=None):
        """A scene's length in ticks: intro (cinematic / veteran), transition and death (cinematic / plain), stagger."""
        s = self.data["scenes"][name]
        return s if mode is None else s[mode]

    @property
    def max_speed(self):
        return self.data["scenes"]["maxSpeed"]

    def transition(self, stage, mode):
        """The TRANSITION into ``stage`` (2 up), in ticks: the boss's own length where its timings give one
        (``transitionByStage``: CelestialBoss.transitionTicks, the First Ascendant's break into stage 5), else the common
        pair (``transition``)."""
        by = self.data["scenes"].get("transitionByStage", {})
        return by.get(str(stage), self.data["scenes"]["transition"])[mode]

    def _length(self, name, mode, stage):
        return self.transition(stage, mode) if name == "transition" and stage is not None else self.scene(name, mode)

    def scene_speed(self, name, mode, clip_ticks, stage=None):
        """How fast a scene's clip of ``clip_ticks`` plays (CelestialBoss.sceneSpeed): the death and a stage change
        ("transition") fit their clip into the scene (clip / scene ticks, from 1 to maxSpeed), so the plain 80-tick death
        plays the 140-tick clip at 1.75; the intro (its veterans' cut too) and everything else play at 1. ``stage``: the
        stage a transition goes into, for a boss whose stage changes differ in length (``transition``)."""
        if name not in ("death", "transition"):
            return 1.0
        return min(max(clip_ticks / self._length(name, mode, stage), 1.0), self.max_speed)

    def scene_tick(self, name, mode, clip_tick, clip_ticks=0, stage=None):
        """The scene tick on which the scene's clip shows its tick ``clip_tick`` (CelestialBoss.sceneTickOf: the state
        arrives a tick late, then "main" blends ``blend_main`` ticks, both at the scene's speed). An effect Java fires on
        that tick shows with the beat; the veterans' intro shows a beat only if it comes before its cut."""
        x = 1 + (self.blend_main + clip_tick) / self.scene_speed(name, mode, clip_ticks, stage)
        return int(math.floor(x + 0.5))          # Java's Math.round

    def clip_tick(self, name, mode, scene_tick, clip_ticks=0, stage=None):
        """The clip tick the scene's clip shows on scene tick ``scene_tick`` (scene_tick's inverse, not rounded): where
        an effect fired on that tick finds the body."""
        return (scene_tick - 1) * self.scene_speed(name, mode, clip_ticks, stage) - self.blend_main

    def point(self, name):
        return tuple(float(x) for x in self.data["points"][name])

    def beat(self, clip, name):
        return list(self.data["beats"][clip][name])


def path(boss):
    return os.path.join(DIR, boss + ".json")


def exists(boss):
    return os.path.isfile(path(boss))


def load(boss):
    p = path(boss)
    if not os.path.isfile(p):
        raise SystemExit(f"no timings file {p}: run ./gradlew runGameTestServer -PwriteTimings")
    with open(p, encoding="utf-8") as f:
        return Timings(json.load(f))
