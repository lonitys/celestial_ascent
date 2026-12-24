"""What a converted boss's animation file must match, from its timings file (animkit/timings.py): both families'
validate.py use it for a boss whose timings say ``fullAnimationSet``.

* **Lengths**: every attack clip as long as its attack (Java's AnimationTests needs at least that; the clips are made
  exactly that long), "intro" the cinematic intro, each stage change ("phase2", "phase3", and "phase4", "phase5" where
  the boss's looks have more stages, ``stages``: the First Ascendant's realms and his ascended form) the cinematic
  transition (its own length where the timings give one, ``transitionByStage``: the First Ascendant's "phase5"),
  "death" the cinematic death, "stagger" the stagger.
* **Stage poses**: an attack clip starts and ends on the base pose of the lowest stage it runs in (that stage's idle at
  its first frame: "idle", "idle_p2", ... "idle_p5"), so the "attack" controller blends in from that stage's idle
  and "main" back to it without a posture pop. A stage-3-only attack starts crouched like idle_p3; a stage-1 attack at
  rest.
* **Leads** (``check_leads``): every attack clip carries the lead marker the export writes (``animkit.attacks.MARKER``,
  ``[lead, anchor]``) with the timings' values, so a clip baked without the lead (exported while the boss was still
  unconverted, or written by hand) fails here; every other ``attack.*`` clip is exempt (``animkit.attacks.exempt``:
  ``attack.grounding_pulse``, the ``_chain`` clip of a chain-skipping attack) or fails as no attack in the timings.
"""
from . import attacks
from .clip import TICK

# Each stage's idle, whose first frame is the stage's base pose ("idle_p4", "idle_p5": the First Ascendant's fourth realm
# and his ascended form, CelestialBoss.lookStages).
STAGE_IDLE = {1: "idle", 2: "idle_p2", 3: "idle_p3", 4: "idle_p4", 5: "idle_p5"}
# How far an attack's first or last frame may be from its stage's base pose, per channel.
LIMITS = {"rotation": 4.0, "position": 0.6, "scale": 0.05}
REST = {"rotation": 0.0, "position": 0.0, "scale": 1.0}


def stages(t):
    """How many stages a boss's looks have: what its timings say (``lookStages``, CelestialBoss.lookStages, written only
    where it is not 3: the First Ascendant's realms and his ascended form), else 3, or the last stage any of its attacks
    runs in when that is later (a timings file from before ``lookStages``). Every other boss: 3, so its checks are as
    they were."""
    if t.look_stages is not None:
        return t.look_stages
    return max([3] + [s for a in t.attacks for s in a.stages])


def expected_lengths(t):
    """{clip: seconds} the timings fix: the attack clips and the scene and stagger clips."""
    out = {}
    for a in t.attacks:
        if a.clip:
            out[a.clip] = max(out.get(a.clip, 0.0), round(a.duration * TICK, 6))
    out["intro"] = round(t.scene("intro", "cinematic") * TICK, 6)
    for p in range(2, stages(t) + 1):
        out[f"phase{p}"] = round(t.transition(p, "cinematic") * TICK, 6)
    out["death"] = round(t.scene("death", "cinematic") * TICK, 6)
    out["stagger"] = round(t.scene("stagger") * TICK, 6)
    return out


def _ends(ch):
    """(first, last) value of a baked channel: a keyframe dict {time: vec} or a constant vec."""
    if isinstance(ch, list):
        return ch, ch
    ks = sorted(((float(k), v) for k, v in ch.items()), key=lambda kv: kv[0])
    first, last = ks[0][1], ks[-1][1]
    pick = lambda v: v.get("post", v.get("vector", v.get("pre"))) if isinstance(v, dict) else v
    return pick(first), pick(last)


def first_pose(anim):
    """{(bone, channel): value} of a baked animation's first frame."""
    return {(bn, chan): _ends(ch)[0] for bn, bd in anim.get("bones", {}).items() for chan, ch in bd.items()}


def ends_deviation(anim, ref, wrap=None):
    """Worst deviation (as a share of LIMITS) of an animation's first and last frame from a reference pose, over every
    channel either has (a channel one lacks is at rest there), and where: (share, "bone/channel@first=...")."""
    worst, where = 0.0, ""
    bones = anim.get("bones", {})
    keys = {(bn, chan) for bn, bd in bones.items() for chan in bd} | set(ref)
    for bn, chan in sorted(keys):
        rest = [REST[chan]] * 3
        base = ref.get((bn, chan), rest)
        ch = bones.get(bn, {}).get(chan)
        ends = _ends(ch) if ch is not None else (rest, rest)
        for label, v in zip(("first", "last"), ends):
            dev = [abs(x - b) for x, b in zip(v, base)]
            if wrap and chan == "rotation" and wrap(bn):
                dev = [min(d % 360, 360 - d % 360) for d in dev]
            d = max(dev) / LIMITS[chan]
            if d > worst:
                worst, where = d, f"{bn}/{chan}@{label}={[round(x, 2) for x in v]} vs {[round(x, 2) for x in base]}"
    return worst, where


def check_leads(anims, t):
    """Errors of the lead markers of a converted boss's attack clips (see the module notes)."""
    errors, lead = [], t.lead_attack
    for name, anim in anims.items():
        if not name.startswith("attack.") or attacks.exempt(name, t):
            continue
        a = t.attack_for_clip(name)
        if a is None:
            errors.append(f"{name}: no attack in the timings (a typo, or a stale timings file)")
            continue
        want, got = [lead, attacks.anchor(a, lead)], anim.get(attacks.MARKER)
        if got is None:
            errors.append(f"{name}: no lead marker ({attacks.MARKER}): not baked with the lead, so its impacts show {lead} "
                          f"ticks late; make it with animkit.attacks, then re-run the anim script")
        elif [float(x) for x in got] != [float(x) for x in want]:
            errors.append(f"{name}: lead marker {got}, the timings want {want}: re-run the anim script")
    return errors


def check(anims, t, wrap=None):
    """Errors of a converted boss's animations (the file's "animations" dict) against its timings."""
    errors = check_leads(anims, t)
    for clip, L in expected_lengths(t).items():
        if clip not in anims:
            errors.append(f"missing animation '{clip}'")
            continue
        got = anims[clip].get("animation_length")
        if got is None or abs(got - L) > 0.051:
            errors.append(f"{clip} length {got}, timings want {L} ({round(L / TICK)} ticks)")
    refs = {s: first_pose(anims[n]) for s, n in STAGE_IDLE.items() if n in anims}
    for a in t.attacks:
        if not a.clip or a.clip not in anims:
            continue
        stage = a.min_stage
        if stage not in refs:
            errors.append(f"{a.clip}: no {STAGE_IDLE[stage]} to take stage {stage}'s base pose from")
            continue
        worst, where = ends_deviation(anims[a.clip], refs[stage], wrap)
        if worst > 1.0:
            errors.append(f"{a.clip} (stages {a.stages}) does not start/end on {STAGE_IDLE[stage]}'s base pose ({where})")
    return errors
