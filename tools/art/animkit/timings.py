"""A boss's timings as Java has them: tools/art/timings/<boss>.json, written from the registered attacks
(boss/BossTimings.java; ``./gradlew runGameTestServer -PwriteTimings``) and checked against the live values by the
GameTest TimingsTests, so a stale file fails loudly. The art scripts and validate.py read it instead of copying numbers.

    t = timings.load("frost_titan")
    a = t.attack("slam")          # a.windup, a.active, a.recovery, a.duration, a.impact, a.stages, a.min_stage, a.clip
    t.lead_attack                 # ticks an attack clip shows behind the server (the "attack" controller's blend)
    t.lead_scene                  # ticks a scene clip shows behind its scene at speed 1 ("main"'s blend + 1)
    t.scene("death", "plain")     # 80
    t.point("grasp_grip")         # (x, y, z) model pixels
    t.beat("attack.slam_triple", "impacts")   # [16, 29, 42]
"""
import json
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
