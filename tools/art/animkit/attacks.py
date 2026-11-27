"""Attack clips made to Java's timings, for every converted boss: the one place the timing contract of an attack clip
lives (the windows, the lead, the stage pose), so no anim script keeps a copy of its own.

    from animkit import attacks, timings
    T = timings.load("frost_titan")
    A = attacks.Attacks(T, stage_base=my_stage_base)   # stage_base(c): the model's stage pose, weighted by c.stage_w

    c = A.clip("slam", 18, 4, 16)                  # asserts Java's windows, as long as the attack, baked lead ticks early
    c = A.clip("blizzard", 16, 60, 20, ends=(12, 75))   # a stage-2-only attack: its stage pose fades out by 12, back from 75
    hits = A.beat("attack.slam_triple", "impacts", (16, 29, 42))   # asserts a beat; returns Java's ticks
    A.retimes["attack.slam"].clip_tick(18)         # the clip tick that shows server tick 18 (the sheets)

What a clip made here is:

* **Checked against Java.** ``clip`` asserts the windows the keys were written for against the timings file, ``beat`` a
  beat inside the attack: a timing changed in Java fails the build until the clip is retimed by eye.
* **Exactly as long as the attack**, its keys in server ticks (``animkit.clip.tk``), the impact on the windup tick.
* **Baked ``lead`` ticks earlier** (``animkit.clip.Retime(lead, anchor)``, lead = the timings' ``lead.attack``, the
  "attack" controller's blend): GeckoLib shows an attack clip that late, so on screen every impact lands on the server's
  impact tick. The anchor is ``OPENING`` ticks before the (first) impact: the last ticks before the impact keep their
  spacing, the opening before them is squeezed.
* **On its stage's base pose at both ends.** An attack that only runs from stage 2 or 3 (the timings' ``stages``) starts
  and ends on that stage's base pose: ``ends=(t_in, t_out)``, the stage pose fading out by ``t_in`` and back in from
  ``t_out`` (``stage_weight``). The clip carries ``c.stage`` (0, 1 or 2: the lowest stage it runs in, from 0) and
  ``c.stage_w`` (the weight, a function of authored seconds); the model's ``stage_base(c)`` adds the stage pose to the
  bones it owns, and the model's leg IK reads ``c.stage``/``c.stage_w`` for the pelvis, stance and knees. Keep IK solves
  between ``t_in`` and ``t_out``.

**The check** (``check``, called by both families' ``export_anims``): every ``attack.<id>`` clip of a converted boss (its
timings say ``fullAnimationSet``) must carry exactly this contract's Retime, or the export fails: a clip without the
lead would show every impact ``lead`` ticks late, and nothing else would notice (the lengths and end poses still pass).
Exempt by name: ``attack.<id>_chain`` clips (a chained link that skips its windup starts on its impact, so there is
nothing before the impact to squeeze: ``Retime`` refuses an anchor at or before the lead; hold the impact pose from frame
0 instead) and clips of no attack in the timings (``attack.grounding_pulse``, the AI's own anti-air move).
"""
from . import timings as timings_mod
from .clip import Clip, Retime, ease, tk

# The last ticks before an attack's (first) impact keep their spacing when the clip is baked earlier by the lead; the
# opening before them is squeezed instead (Retime's anchor).
OPENING = 8
# A chained link's clip ("attack.<id>_chain", BossAttack.CHAIN_SUFFIX): exempt from the lead (see the module notes).
CHAIN_SUFFIX = "_chain"


def anchor(attack, lead):
    """The Retime anchor of an attack clip: ``OPENING`` ticks before its impact, at least 2 ticks after the lead."""
    return max(lead + 2, attack.impact - OPENING)


def retime_for(attack, lead):
    """The Retime every attack clip of a converted boss is baked with."""
    return Retime(lead, anchor(attack, lead))


def stage_weight(t_in, t_out, end):
    """Weight of the stage pose over authored seconds: 1 at the start, eased to 0 by tick ``t_in``, 0 until ``t_out``,
    eased back to 1 at the clip's end ``end`` (and on through the hold the retime adds)."""
    def w(t):
        k = t / 0.05
        if k <= t_in:
            return 1 - ease("io", k / t_in)
        if k < t_out:
            return 0.0
        return ease("io", (k - t_out) / (end - t_out))
    return w


class Attacks:
    """A boss's attack clips: ``clip`` and ``beat`` against its timings (``animkit.timings.Timings``). ``stage_base(c)``
    adds the model's stage pose for an attack that only runs from stage 2 or 3 (None: the boss has no such attack).
    ``retimes`` maps each clip name to its Retime, for the sheets (their ticks are server ticks)."""

    def __init__(self, t, stage_base=None):
        self.t = t
        self.stage_base = stage_base
        self.retimes = {}

    def clip(self, attack_id, windup, active, recovery, ends=None):
        """The clip of an attack, written in server ticks for these windows (asserted against Java's), as long as the
        attack, baked ``lead`` ticks earlier, on its stage's base pose at both ends (``ends`` = (t_in, t_out) for an
        attack that only runs from stage 2 or 3; none for a stage-1 attack, which starts and ends at rest)."""
        a = self.t.attack(attack_id)
        assert a.windows() == (windup, active, recovery), (
            f"{attack_id}: the clip is authored for {windup}+{active}+{recovery}, Java has "
            f"{a.windup}+{a.active}+{a.recovery}: retime it")
        c = Clip(a.clip, tk(a.duration))
        c.retime = retime_for(a, self.t.lead_attack)
        self.retimes[a.clip] = c.retime
        c.stage = a.min_stage - 1
        if c.stage:
            assert ends, f"{attack_id} runs from stage {a.min_stage}: give the ticks its stage pose fades out by and back in from"
            assert self.stage_base is not None, f"{attack_id} runs from stage {a.min_stage}: the boss needs a stage_base"
            c.stage_w = stage_weight(ends[0], ends[1], a.duration)
            self.stage_base(c)
        else:
            assert not ends, f"{attack_id} runs in stage 1: it starts and ends at rest"
        return c

    def beat(self, clip, name, authored):
        """A beat of a clip from Java's timings (several impacts, a throw, the death's cracks), checked against the ticks
        the clip is authored to: a beat moved in Java fails here instead of drifting off the clip. Returns Java's ticks."""
        got = self.t.beat(clip, name)
        assert got == list(authored), f"{clip} {name}: the clip is authored for {list(authored)}, Java has {got}: retime it"
        return got


def check(boss, clips, t=None):
    """Refuses the clips of a converted boss (its timings say ``fullAnimationSet``) when an attack clip was not baked with
    the lead: every ``attack.<id>`` clip of an attack in the timings must carry exactly ``retime_for(attack, lead)``
    (``Attacks.clip`` sets it). Exempt: ``attack.<id>_chain`` clips and clips of no attack in the timings (see the module
    notes). Raises AssertionError naming every such clip; does nothing for an unconverted boss or one without timings."""
    if t is None:
        if not timings_mod.exists(boss):
            return
        t = timings_mod.load(boss)
    if not t.converted:
        return
    lead, bad = t.lead_attack, []
    for c in clips:
        if not c.name.startswith("attack.") or c.name.endswith(CHAIN_SUFFIX):
            continue
        a = t.attack_for_clip(c.name)
        if a is None:
            continue
        rt, want = getattr(c, "retime", None), retime_for(a, lead)
        if rt is None or rt.lead != want.lead or rt.anchor != want.anchor:
            got = "no Retime" if rt is None else f"Retime(lead {rt.lead}, anchor {rt.anchor:g})"
            bad.append(f"{c.name} ({got}, the contract is Retime(lead {want.lead}, anchor {want.anchor:g}))")
    assert not bad, (f"{boss} is converted, but these attack clips are not baked with the lead, so every impact would "
                     f"show {lead} ticks late; make them with animkit.attacks.Attacks.clip: " + "; ".join(bad))
