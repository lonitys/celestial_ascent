"""Astral Seraph animation set (boss overhaul 2.0), authored to the gameplay timings of stars/AstralSeraph.java, read
from its timings file (tools/art/timings/astral_seraph.json; docs/bosses2/FROST-PILOT-NOTES.md, "Animations", explains
the workflow; the Frost Titan's titans/frost_titan_anims.py is the worked example).

A flier: no legs, no feet. Its loops hover ("idle", "idle_p2", "idle_p3") and glide ("fly", "fly_p2", "fly_p3").

Attack keys are written in server ticks (``K``/``T``: tick 0 = the attack's first tick, impact = windup ticks), as the
timing table reads; ``attack_clip`` (animkit.attacks, the shared timing contract) checks those windows against Java's
and bakes the clip ``lead`` ticks earlier (animkit.clip.Retime), since GeckoLib shows an attack clip that late, so on
screen every impact lands on the server's impact tick.

**A posture per stage.** The halo and its inner ring spin in the renderer (``AstralSeraph.spinningBones``, about their
own z: ``SPINNING``), so no clip keys their rotation, and "main" blends 5 ticks (``animTransition()`` 5) like every
boss's. Each stage has its base pose (``POSE``): stage 1 hovers at rest, stage 2 is alert (raised, leaning in, the arms
forward and open, the wings half raised), stage 3 fierce (higher, leaning in harder, the arms spread and clawing, the
wings raised high). Every loop starts on its stage's pose, the stage changes end on the new one, and the stage-2/3-only
attacks fade it out and back in (``stage_base``, the contract's ``ends``). A stage-1 attack played in stage 3 starts
from rest: the "attack" controller's 4-tick blend takes it there, "main"'s 5-tick blend back. The stages also differ
in how they move (the wingbeat's size and tempo, the arms, a shiver in stage 3), in the halo's spin
(``AstralSeraph.spinSpeed``) and in the parts the renderer grows in (the veil wings, the crown wings, the crystal halo).
The halo's tilts (the stagger's, the death's) go on ``halo_mount``, the bone both rings hang from.

Scene clips (their lengths and beats from the timings file too): intro (120 ticks; back near the base pose by tick 40,
where the veterans' 40-tick intro cuts it), phase2/phase3 (70), death (140, held), stagger (50). They are not retimed:
Java times what it does around them to the clip (CelestialBoss.sceneTickOf: the intro's feathers, the death's).

The halo thrown by halo_disc: the "halo" bone (and the crystal halo riding on it) is gone from the throw to the catch,
asserted on the baked file (``halo_check``).
"""
import math

import numpy as np

import geo_preview as gp
import stage_preview as sp
import bosslib as tl
import euler_local
from animkit import attacks
from animkit import euler
from animkit import rig as rk
from animkit import timings
from animkit.clip import Clip, Track, ease, env, shake, tk
from animkit.family import Family

NAME = "astral_seraph"
FAMILY = Family.of(gp, sp, tl)
# Java's timings (tools/art/timings/astral_seraph.json, exported from AstralSeraph and checked by TimingsTests).
TIMINGS = timings.load(NAME)

TAU = 2 * math.pi
SIDES = ((-1, "right"), (1, "left"))
WPOS = ("upper", "middle", "lower")
_RIG = {}

# Where its chest is as it dissolves in the death (model pixels; AstralSeraph.DEATH_CORE, exported as a point).
DEATH_CORE = TIMINGS.point("death_core")
# The chest point the death clip puts there (bind space, on the torso): the front of its breastplate.
CHEST = (0.0, 31.0, -4.0)

# animkit.check's bone groups for this model (python tools/art/animkit/check.py astral_seraph --stage N). No feet: it
# flies. Feather planes have no thickness, so only the wing arms of the wings are tested.
CHECK = {
    "groups": {
        "trunk": ("body", "robe", "robe_front", "robe_back", "robe_right", "robe_left", "torso", "neck", "head"),
        "r_arm": ("right_arm", "right_forearm"),
        "l_arm": ("left_arm", "left_forearm"),
        "r_wing": tuple(f"wing_{p}_right{t}" for p in WPOS for t in ("", "_tip")),
        "l_wing": tuple(f"wing_{p}_left{t}" for p in WPOS for t in ("", "_tip")),
    },
    "pairs": [("r_arm", "trunk"), ("l_arm", "trunk"), ("r_arm", "l_arm"), ("r_arm", "r_wing"), ("l_arm", "l_wing")],
    "feet": {},
}


# The bones keyed to turn whole turns on purpose, which the Euler check leaves out (euler_local.check): the halo and
# its inner ring spin in the renderer (AstralSeraph.spinningBones); no bone is keyed to spin.
SPIN_BONES = ()


def rig():
    if "rig" not in _RIG:
        from astral_seraph import build_model
        _RIG["rig"] = rk.Rig(build_model(), gp)
    return _RIG["rig"]


def _rests():
    """{bone: rest rotation} of the built model (euler_local.rests), for the Euler check and sample_finer."""
    if "rests" not in _RIG:
        _RIG["rests"] = euler_local.rests(rig())
    return _RIG["rests"]


# ------------------------------------------------------------------------------------------------ the base pose

# The base pose of each stage (see the module notes): offsets from the rest pose per (bone, channel); "{}" bones are
# authored for the right side and mirrored (wings: twist, back, up). Loops start on it, the stage changes end in it, the
# stage-2/3-only attacks start and end on it. Stage 1 is the rest pose: the intro, the stagger, the death and every
# stage-1 attack start and end there.
POSE = {
    0: {},
    1: {("body", "position"): (0, 1.0, 0.2), ("body", "rotation"): (3, 0, 0), ("torso", "rotation"): (2, 0, 0),
        ("neck", "rotation"): (-4, 0, 0), ("{}_arm", "rotation"): (-12, 0, 10), ("{}_forearm", "rotation"): (-16, 0, 0),
        ("wing_upper_{}", "rotation"): (-3, -6, 8), ("wing_middle_{}", "rotation"): (-2, -5, 5),
        ("wing_lower_{}", "rotation"): (-1, -3, 2), ("robe_back", "rotation"): (4, 0, 0)},
    2: {("body", "position"): (0, 1.8, 0.6), ("body", "rotation"): (7, 0, 0), ("torso", "rotation"): (3, 0, 0),
        ("neck", "rotation"): (-8, 0, 0), ("{}_arm", "rotation"): (-24, 0, 26), ("{}_forearm", "rotation"): (-34, 0, 0),
        ("wing_upper_{}", "rotation"): (-5, -12, 18), ("wing_middle_{}", "rotation"): (-4, -9, 12),
        ("wing_lower_{}", "rotation"): (-2, -6, 5), ("robe_back", "rotation"): (8, 0, 0), ("robe_front", "rotation"): (-3, 0, 0)},
}

# The parts that spin on their own (AstralSeraph.spinningBones): no clip keys their rotation.
SPINNING = ("halo", "halo_inner")


def base(c, p, w=None):
    """Adds stage ``p``'s base pose to clip c, weighted by w(t) (authored seconds; None: in full throughout)."""
    for (bone, chan), v in POSE[p].items():
        for s, nm in (SIDES if "{}" in bone else ((-1, None),)):
            b = bone.format(nm) if nm else bone
            vv = np.asarray((MP if chan == "position" else M)(v, s) if nm else v, float)
            c.f(b, chan, (lambda t, vv=vv: vv) if w is None else (lambda t, vv=vv: vv * w(t)))


def stage_base(c):
    """An attack clip's stage pose (the stage-2/3-only attacks), weighted by its stage weight."""
    base(c, c.stage, c.stage_w)


def ramp(a, b, e="io"):
    """0 before tick a, eased to 1 at tick b, 1 after (authored seconds in)."""
    return lambda t: 0.0 if t <= tk(a) else 1.0 if t >= tk(b) else ease(e, (t - tk(a)) / tk(b - a))


# The timing contract of every attack clip lives in animkit.attacks (the windows asserted against Java's, the lead,
# the stage pose): this boss's Attacks.
ATTACKS = attacks.Attacks(TIMINGS, stage_base=stage_base)
attack_clip = ATTACKS.clip
beat = ATTACKS.beat
# Retime of every attack clip by its name, for the sheets (their ticks are server ticks).
RETIMES = ATTACKS.retimes


# ------------------------------------------------------------------------------------------------ helpers

def K(*keys):
    """Tick keys -> clip keys: (tick, value[, ease])."""
    return [(tk(k[0]), k[1]) + tuple(k[2:]) for k in keys]


def T(*keys):
    """A track over tick keys (called with seconds)."""
    return Track(K(*keys))


def M(v, s):
    """A rotation authored for the right side (s = -1), mirrored for the left (s = 1). Wings: (twist, back, up)."""
    v = tuple(float(x) for x in v)
    return v if s < 0 else (v[0], -v[1], -v[2])


def MP(v, s):
    """A position authored for the right side, mirrored for the left."""
    v = tuple(float(x) for x in v)
    return v if s < 0 else (-v[0], v[1], v[2])


def sym(c, fmt, *keys, pos=False):
    """Keys authored for the right side, written to both sides mirrored (fmt: "{}_arm")."""
    mir = MP if pos else M
    for s, nm in SIDES:
        ks = [(k[0], mir(k[1], s)) + tuple(k[2:]) for k in K(*keys)]
        if pos:
            c.pos(fmt.format(nm), ks)
        else:
            c.rot(fmt.format(nm), ks)


def symf(c, fmt, fn, chan="rotation"):
    """A function of t authored for the right side, on both sides mirrored."""
    mir = MP if chan == "position" else M
    for s, nm in SIDES:
        c.f(fmt.format(nm), chan, lambda t, s=s: mir(fn(t), s))


def tremor(t, t0, t1, t2, t3, amp, freq=19.0, seed=0):
    """Shake that fades in over ticks t0..t1, holds, fades out t2..t3."""
    return shake(t, freq, amp, seed) * env(t, tk(t0), tk(t1), tk(t2), tk(t3))


def pulse(t, at, rise=2, fall=8):
    """A kick that peaks ``rise`` ticks after tick ``at`` and decays over about ``fall`` ticks."""
    x = t / 0.05 - at
    if x <= 0:
        return 0.0
    if x < rise:
        return math.sin(0.5 * math.pi * x / rise)
    return math.exp(-(x - rise) / fall * 2.2)


def lagged(keys, d):
    """Keys with every key between the first and the last moved ``d`` ticks later (a wing pair a little behind)."""
    if not d or len(keys) < 3:
        return list(keys)
    first, last = keys[0][0], keys[-1][0]
    out = [keys[0]]
    for k in keys[1:-1]:
        out.append((min(last - 1, max(first + 1, k[0] + d)),) + tuple(k[1:]))
    out.append(keys[-1])
    return out


def scaled(keys, g):
    return [(k[0], tuple(g * x for x in k[1])) + tuple(k[2:]) for k in keys]


def wings(c, keys, tips=None, gain=(1.0, 0.85, 0.7), lag=(0, 1, 2), tip_gain=None):
    """The three wing pairs from one set of keys (right-wing semantics: twist, back, up), each pair a little smaller and
    later than the one above it; ``tips`` the same for the wing tips."""
    tip_gain = tip_gain or gain
    for k, pos in enumerate(WPOS):
        sym(c, f"wing_{pos}_{{}}", *lagged(scaled(keys, gain[k]), lag[k]))
        if tips:
            sym(c, f"wing_{pos}_{{}}_tip", *lagged(scaled(tips, tip_gain[k]), lag[k]))


def wing(c, pos, keys, tips=None):
    """One wing pair's keys (right-wing semantics), mirrored."""
    sym(c, f"wing_{pos}_{{}}", *keys)
    if tips:
        sym(c, f"wing_{pos}_{{}}_tip", *tips)


def wingf(c, pos, fn, tip_fn=None):
    """One wing pair from functions of t (right-wing semantics), mirrored."""
    symf(c, f"wing_{pos}_{{}}", fn)
    if tip_fn is not None:
        symf(c, f"wing_{pos}_{{}}_tip", tip_fn)


def drag(c, bone, srcs, lag=0.12, clamp=20.0, loop=False, axes=(1.0, 1.0, 1.0)):
    """Overlapping action: ``bone`` turns against how its sources moved over the last ``lag`` seconds (the robe after the
    body, a wing tip after its wing). srcs: [(bone, gain)]. Settled on a non-looping clip's first and last frame."""
    L = c.length
    ax = np.asarray(axes, float)

    def f(t):
        t0 = (t - lag) % L if loop else max(0.0, t - lag)
        acc = np.zeros(3)
        for sb, g in srcs:
            a, b = c.eval(sb, "rotation", t0), c.eval(sb, "rotation", t)
            if a is not None:
                acc += g * (a - b)
        fade = 1.0 if loop else min(1.0, max(0.0, (L - t) / 0.2))
        return np.clip(acc * ax, -clamp, clamp) * fade
    c.f(bone, "rotation", f)


def secondary(c, loop=False):
    """The robe's plates trail the body's turns; each wing tip trails its wing."""
    for nm, g in (("front", 0.5), ("back", 0.8), ("right", 0.6), ("left", 0.6)):
        drag(c, f"robe_{nm}", [("body", g), ("torso", 0.3 * g)], lag=0.15, clamp=16, loop=loop, axes=(1, 0, 0.6))
    for pos in WPOS:
        for _, nm in SIDES:
            drag(c, f"wing_{pos}_{nm}_tip", [(f"wing_{pos}_{nm}", 0.45)], lag=0.1, clamp=14, loop=loop)


def shrug(c):
    """Raised arms lift their shoulders clear of the layered pauldrons: past about 60 degrees the arm bone moves out and
    up with the raise (the pauldrons sit over the shoulder pivot)."""
    rest = {s: rig().rest_rot(f"{nm}_arm") for s, nm in SIDES}
    for s, nm in SIDES:
        def f(t, s=s, nm=nm):
            a = c.eval(f"{nm}_arm", "rotation", t)
            if a is None:
                return (0.0, 0.0, 0.0)
            down = rig().rot(rest[s] + a) @ np.array([0.0, -1.0, 0.0])
            raise_deg = math.degrees(math.acos(max(-1.0, min(1.0, -down[1]))))
            k = min(1.0, max(0.0, (raise_deg - 60.0) / 80.0))
            k = k * k * (3 - 2 * k)
            return (s * 1.6 * k, 1.2 * k, 0.0)
        c.f(f"{nm}_arm", "position", f)


def finish(c, loop=False, ends="both"):
    shrug(c)
    secondary(c, loop)
    # the solved rotations (animkit.euler.track) start and end on the triples the clip's neighbours start from:
    # "both", "end" for the intro (its start is free), "start" for the held death
    euler.settle(c, ends)
    return c


# ------------------------------------------------------------------------------------------------ loops

def anim_idle_p(p):
    """Hover loops, starting on the base pose. Stage 1: serene, a slow breath through the wings, the hands at rest.
    Stage 2: alert, two slow wingbeats a loop, the arms open and close. Stage 3: fierce, two strong beats, the arms
    spread and clawing, a shiver through it, the halo racing."""
    name = ["idle", "idle_p2", "idle_p3"][p]
    Lt = [80, 60, 40][p]
    L = tk(Lt)
    c = Clip(name, L, loop=True)
    w = TAU / L
    o = lambda t, h=1, ph=0.0: math.sin(h * w * t + ph) - math.sin(ph)      # 0 at t = 0, whole periods per loop
    beats = [1, 2, 2][p]
    up = [4.0, 9.0, 15.0][p]
    back = [5.0, 6.0, 8.0][p]
    twist = [0.0, 2.0, 4.0][p]
    for k, pos in enumerate(WPOS):
        ph = -0.55 * k
        g = (1.0, 0.9, 0.75)[k]
        wingf(c, pos, lambda t, ph=ph, g=g: (twist * g * o(t, beats, ph + 1.6), -back * g * o(t, beats, ph + 0.8),
                                             up * g * o(t, beats, ph)),
              lambda t, ph=ph, g=g: (0, -0.6 * back * g * o(t, beats, ph - 0.2), 0.7 * up * g * o(t, beats, ph - 0.7)))
    bob = [1.0, 1.4, 1.8][p]
    shiver = (lambda t: 0.35 * o(t, 7, 0.3) + 0.2 * o(t, 11, 1.1)) if p == 2 else (lambda t: 0.0)
    c.f("body", "position", lambda t: (0, bob * o(t, 2 if p == 0 else beats, -0.6 if p else 0.0), 0))
    c.f("body", "rotation", lambda t: ([1.2, 1.6, 2.0][p] * o(t, 1, 0.4) + shiver(t), 0, [0.8, 1.2, 1.0][p] * o(t, 1)))
    c.f("torso", "rotation", lambda t: ([1.0, 1.4, 1.8][p] * o(t, beats, 1.2), [0.0, 2.0, 1.5][p] * o(t, 1, 0.5), 0))
    c.f("neck", "rotation", lambda t: (-[1.0, 1.2, 1.4][p] * o(t, beats, 1.6), [0.0, 3.0, 4.0][p] * o(t, 1, 2.0), 0))
    if p == 0:   # the hands at rest, barely moving
        arm = lambda t: (2.0 * o(t, 1, 0.8), 0, 1.8 * o(t, 1, 0.3))
        fore = lambda t: (-3.0 * o(t, 1, 1.1), 0, 0)
    elif p == 1:  # the arms open and close once a loop, the hands rise with the beats
        arm = lambda t: (-6.0 * o(t, 1, 0.0) + 2.0 * o(t, 2, 0.6), 4.0 * o(t, 1), 9.0 * (1 - math.cos(w * t)) / 2)
        fore = lambda t: (-8.0 * (1 - math.cos(w * t)) / 2 + 2.0 * o(t, 2, 1.0), 0, 0)
    else:         # spread and clawing, trembling
        arm = lambda t: (-5.0 * o(t, 2, 0.2) + 0.8 * o(t, 9, 0.5), 3.0 * o(t, 1), 16.0 * (1 - math.cos(w * t)) / 2 + 1.0 * o(t, 7))
        fore = lambda t: (-14.0 * (1 - math.cos(w * t)) / 2 + 3.0 * o(t, 4, 0.7), 0, 0)
    symf(c, "{}_arm", arm)
    symf(c, "{}_forearm", fore)
    for k, nm in enumerate(("front", "right", "back", "left")):
        c.f(f"robe_{nm}", "rotation", lambda t, k=k: ([2.0, 2.6, 3.2][p] * o(t, 2, k * 1.3 + 0.6), 0,
                                                       [1.2, 1.5, 1.8][p] * o(t, 2, k * 1.7)))
    c.f("halo", "position", lambda t: (0, [0.35, 0.45, 0.5][p] * o(t, 1, 1.0), 0))
    base(c, p)
    return finish(c, loop=True)


def beat_phase(f, a=0.45):
    """A wingbeat's phase (cycles) at loop share f: the downstroke (phase 0.25 to 0.75, wings from the top to the bottom)
    takes 0.5 - a/pi of the loop and the upstroke the rest, so the wings drive down hard and recover slowly."""
    return f - a * math.sin(TAU * f) / TAU


def anim_fly_p(p):
    """Glide loops: a held glide (the body pitched forward into its flight, the arms and the robe trailing) and one
    wingbeat a loop with weight in it: the wings recover slowly up and back, feathered (the tips trailing), and drive
    down and forward hard; the body is lifted by each downstroke and settles through the upstroke, pitching against the
    beat, the tips and the robe following through a beat behind. Stage 2: bigger, quicker beats; stage 3: fierce, deep
    beats, the arms out, a shiver. Each starts on its stage's posture plus the glide (``base`` and ``GLIDE``); "main"
    blends 5 ticks into and out of it."""
    name = ["fly", "fly_p2", "fly_p3"][p]
    Lt = [28, 24, 20][p]
    L = tk(Lt)
    c = Clip(name, L, loop=True)
    u = lambda t, d=0.0: beat_phase((t / L - d) % 1.0)                    # the beat's phase, d cycles behind
    up = lambda t, d=0.0: math.sin(TAU * u(t, d))                          # +1 wings at the top, -1 at the bottom
    fwd = lambda t, d=0.0: -math.cos(TAU * u(t, d))                        # +1 mid-downstroke (forward), -1 mid-upstroke
    A = [26.0, 30.0, 34.0][p]
    B = [12.0, 14.0, 16.0][p]
    X = [8.0, 9.0, 10.0][p]
    for k, pos in enumerate(WPOS):
        d = 0.05 * k
        g = (1.0, 0.88, 0.72)[k]
        # (twist, back, up): feathered on the way up (twist), swept forward on the way down (back < 0)
        wingf(c, pos, lambda t, d=d, g=g: (g * X * -fwd(t, d), g * -B * fwd(t, d), g * A * up(t, d)),
              lambda t, d=d, g=g: (0.0, g * -0.7 * B * fwd(t, d + 0.1), g * 0.65 * A * up(t, d + 0.1)))
    lean = GLIDE["lean"][p]
    H = [1.6, 1.9, 2.2][p]
    shiver = (lambda t: 0.4 * math.sin(TAU * 5 * t / L) + 0.25 * math.sin(TAU * 9 * t / L)) if p == 2 else (lambda t: 0.0)
    # lifted by the downstroke (highest just after the wings reach the bottom), settling through the upstroke
    c.f("body", "position", lambda t: (0, -H * up(t, 0.12), 0.5 * fwd(t, 0.1)))
    c.f("body", "rotation", lambda t: (lean + 2.5 * up(t, 0.05) + shiver(t), 0, 0))
    c.f("torso", "rotation", lambda t: (1.5 * fwd(t, 0.1), 0, 0))
    c.f("neck", "rotation", lambda t: (-0.75 * lean - 2.0 * up(t, 0.05), 0, 0))
    trail = GLIDE["trail"][p]
    out = [4, 8, 20][p]
    symf(c, "{}_arm", lambda t: (trail + 4 * up(t, 0.2), 0, out + 3 * fwd(t, 0.2) + (1.0 * math.sin(TAU * 7 * t / L) if p == 2 else 0)))
    symf(c, "{}_forearm", lambda t: ([12, 14, -6][p] + 5 * up(t, 0.25), 0, 0))
    flow = {"front": 10, "right": 16, "back": 28, "left": 16}
    for k, nm in enumerate(("front", "right", "back", "left")):
        c.f(f"robe_{nm}", "rotation", lambda t, k=k, nm=nm: ((1 + 0.2 * p) * flow[nm] + 4 * up(t, 0.18 + 0.05 * k), 0,
                                                             2 * math.sin(TAU * (2 * t / L + 0.27 * k))))
    c.f("halo", "position", lambda t: (0, -0.4 * up(t, 0.2), 0.6))
    base(c, p)
    return finish(c, loop=True)


# The glide's own posture on top of the stage's (the fly loops): the body pitched forward into its flight (degrees) and
# the arms trailing back.
GLIDE = {"lean": (14.0, 16.0, 19.0), "trail": (14.0, 16.0, 10.0)}


def anim_light_lances():
    """light_lances 16+26+16 = 58, waves landing on 16, 28, 40: both arms raised to the sky (0-10), held trembling
    (10-14), swept down at the ground on each wave as the crystals strike, raised again between; back to rest 44-58."""
    c = attack_clip("light_lances", 16, 26, 16)
    W = beat("attack.light_lances", "waves", (16, 28, 40))
    up_arm, down_arm = (-158, -6, -22), (-46, 0, -10)
    arm = [(0, (0, 0, 0)), (10, up_arm, "io"), (14, (-162, -6, -24))]
    fore = [(0, (0, 0, 0)), (10, (-6, 0, 0)), (14, (-4, 0, 0))]
    body = [(0, (0, 0, 0)), (10, (-8, 0, 0)), (14, (-9, 0, 0))]
    hip = [(0, (0, 0, 0)), (10, (0, 2.2, 0.6)), (14, (0, 2.4, 0.6))]
    for k, at in enumerate(W):
        arm += [(at, down_arm, "in3"), (at + 6, (-50, 0, -10))]
        fore += [(at, (8, 0, 0), "in3"), (at + 6, (4, 0, 0))]
        body += [(at, (10, 0, 0), "in3"), (at + 6, (8, 0, 0))]
        hip += [(at, (0, 0.6, -1.2), "in3"), (at + 6, (0, 0.8, -1.0))]
        if k < len(W) - 1:
            arm.append((at + 10, (-150, -6, -20), "io"))
            fore.append((at + 10, (-8, 0, 0)))
            body.append((at + 10, (-6, 0, 0)))
            hip.append((at + 10, (0, 2.0, 0.4)))
    arm += [(58, (0, 0, 0), "io")]
    fore += [(58, (0, 0, 0), "io")]
    body += [(58, (0, 0, 0), "io")]
    hip += [(58, (0, 0, 0), "io")]
    sym(c, "{}_arm", *arm)
    sym(c, "{}_forearm", *fore)
    c.rot("body", K(*body))
    c.pos("body", K(*hip))
    c.rot("neck", K((0, (0, 0, 0)), (10, (-10, 0, 0)), (14, (-11, 0, 0)), (16, (6, 0, 0), "in3"), (44, (4, 0, 0)), (58, (0, 0, 0))))
    c.f("body", "rotation", lambda t: (tremor(t, 10, 12, 14, 16, 0.8, 23), 0, tremor(t, 10, 12, 14, 16, 0.6, 19, 2)))
    wk = [(0, (0, 0, 0)), (10, (-6, -8, 16), "io"), (14, (-6, -9, 17))]
    tk_ = [(0, (0, 0, 0)), (10, (0, -6, 10)), (14, (0, -6, 10))]
    for k, at in enumerate(W):
        wk += [(at, (8, 16, -10), "in3"), (at + 6, (6, 12, -6))]
        tk_ += [(at, (0, 14, -10), "in3"), (at + 6, (0, 8, -4))]
        if k < len(W) - 1:
            wk.append((at + 10, (-4, -6, 12), "io"))
            tk_.append((at + 10, (0, -4, 8)))
    wk.append((58, (0, 0, 0), "io"))
    tk_.append((58, (0, 0, 0), "io"))
    wings(c, wk, tk_)
    c.scl("halo", K((0, (1, 1, 1)), (10, (1.15, 1.15, 1)), *[x for at in W for x in ((at, (1.3, 1.3, 1), "snap"), (at + 6, (1.12, 1.12, 1)))],
                    (58, (1, 1, 1), "io")))
    return finish(c)


def anim_wing_gust():
    """wing_gust 14+4+14 = 32: rears back, all six wings drawn forward and up, the arms raised (0-10), held (10-12), one
    great beat down and back on 14, the body thrust forward; held through ACTIVE, back to rest 18-32."""
    c = attack_clip("wing_gust", 14, 4, 14)
    c.pos("body", K((0, (0, 0, 0)), (10, (0, 2.4, 2.0), "io"), (12, (0, 2.6, 2.2)), (14, (0, 0.2, -2.2), "in3"),
                    (18, (0, 0.4, -1.8)), (32, (0, 0, 0), "io")))
    c.rot("body", K((0, (0, 0, 0)), (10, (-12, 0, 0), "io"), (12, (-13, 0, 0)), (14, (14, 0, 0), "in3"), (18, (11, 0, 0)),
                    (32, (0, 0, 0), "io")))
    c.f("body", "position", lambda t: (0, tremor(t, 14, 15, 17, 20, 0.35, 26), 0))
    c.rot("neck", K((0, (0, 0, 0)), (10, (-8, 0, 0)), (14, (8, 0, 0), "in3"), (18, (6, 0, 0)), (32, (0, 0, 0))))
    sym(c, "{}_arm", (0, (0, 0, 0)), (10, (-40, 0, 34), "io"), (12, (-42, 0, 36)), (14, (-58, 0, 10), "in3"), (18, (-54, 0, 12)),
        (32, (0, 0, 0), "io"))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (10, (-20, 0, 0)), (14, (14, 0, 0), "in3"), (18, (12, 0, 0)), (32, (0, 0, 0)))
    wings(c, [(0, (0, 0, 0)), (10, (-10, -40, 18), "io"), (12, (-11, -42, 19)), (14, (14, 44, -14), "in3"), (18, (10, 36, -10)),
              (32, (0, 0, 0), "io")],
          [(0, (0, 0, 0)), (10, (0, -26, 8), "io"), (12, (0, -28, 9)), (14, (0, 34, -10), "in3"), (18, (0, 18, -4)),
           (32, (0, 0, 0), "io")], lag=(0, 0, 1))
    return finish(c)


def anim_dive():
    """dive 16+10+16 = 42 (the seraph itself moves: Java swoops it from tick 6 and skims it 16-23): it rears up and back,
    the wings flung high (0-6, the anticipation); tips over head first and dives, accelerating, the wings folding tight
    back, the arms reaching ahead (6-12: steeper than level); bottoms out into the skim, levelling a little (12-16); skims
    nearly level, the wings swept back, trembling with speed (16-23); pulls up hard: pitches back past upright, the
    wings flung forward and down in a great braking beat, the robe flying up (23-27), a second, smaller beat (27-31),
    and settles into its hover by 42."""
    c = attack_clip("dive", 16, 10, 16)
    S = beat("attack.dive", "swoop", (6,))[0]
    E = beat("attack.dive", "skim_end", (23,))[0]
    c.rot("body", K((0, (0, 0, 0)), (S, (-22, 0, 0), "io"), (S + 1, (-20, 0, 0)), (12, (82, 0, 0), "in"), (16, (70, 0, 0), "out"),
                    (E, (72, 0, 0)), (E + 4, (-32, 0, 0), "out"), (E + 7, (-12, 0, 0), "io"), (E + 9, (-16, 0, 0), "io"),
                    (42, (0, 0, 0), "io")))
    c.f("body", "rotation", lambda t: (tremor(t, 16, 17, E, E + 1, 1.4, 21), 0, tremor(t, 16, 17, E, E + 1, 1.2, 17, 3)))
    c.pos("body", K((0, (0, 0, 0)), (S, (0, 2.6, 1.2), "io"), (12, (0, 3.6, -0.8), "in"), (16, (0, 4.0, 0), "out"), (E, (0, 4.0, 0)),
                    (E + 4, (0, 1.6, 1.8), "out"), (E + 9, (0, 0.8, 0.8), "io"), (42, (0, 0, 0), "io")))
    c.rot("neck", K((0, (0, 0, 0)), (S, (10, 0, 0)), (12, (-38, 0, 0), "in"), (16, (-32, 0, 0)), (E, (-32, 0, 0)), (E + 4, (16, 0, 0), "out"),
                    (E + 9, (6, 0, 0)), (42, (0, 0, 0), "io")))
    sym(c, "{}_arm", (0, (0, 0, 0)), (S, (36, 0, 30), "io"), (12, (-158, 0, 0), "in"), (16, (-166, 0, 0)), (E, (-164, 0, 0)),
        (E + 4, (-56, 0, 66), "out"), (E + 9, (-34, 0, 34), "io"), (42, (0, 0, 0), "io"))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (S, (-34, 0, 0)), (12, (16, 0, 0), "in"), (16, (20, 0, 0)), (E, (18, 0, 0)), (E + 4, (-14, 0, 0)),
        (42, (0, 0, 0)))
    for k, pos in enumerate(WPOS):
        d = k * 0.5
        rear = (40, 26, 12)[k]
        brake = (-34, -18, 4)[k]
        wing(c, pos, [(0, (0, 0, 0)), (S, (6, 30, rear), "io"), (S + 1, (6, 32, rear)), (12 + d, (18, 80, (-30, -12, 14)[k]), "in"),
                      (E, (16, 74, (-26, -10, 12)[k])), (E + 4 + d, (-16, -44, brake), "out"), (E + 6 + d, (-6, -10, rear * 0.8), "io"),
                      (E + 9 + d, (-10, -30, brake * 0.6), "io"), (34, (-2, -6, 6), "io"), (42, (0, 0, 0), "io")],
             [(0, (0, 0, 0)), (S, (0, 22, 8)), (13 + d, (0, 46, -10), "in"), (E, (0, 42, -8)), (E + 5 + d, (0, -30, -12), "out"),
              (E + 7 + d, (0, 6, 14)), (E + 10 + d, (0, -18, -6)), (42, (0, 0, 0), "io")])
    for nm, amt in (("front", 16), ("back", 40), ("right", 26), ("left", 26)):
        c.rot(f"robe_{nm}", K((0, (0, 0, 0)), (S, (-amt * 0.35, 0, 0)), (12, (amt, 0, 0), "in"), (E, (amt, 0, 0)),
                              (E + 4, (-amt * 0.6, 0, 0), "out"), (E + 9, (-amt * 0.2, 0, 0)), (42, (0, 0, 0), "io")))
    c.pos("halo", K((0, (0, 0, 0)), (12, (0, -0.6, 1.8), "in"), (E, (0, -0.5, 1.6)), (E + 4, (0, 0.4, -0.8), "out"), (42, (0, 0, 0))))
    return finish(c)


def anim_halo_disc():
    """halo_disc 14+20+14 = 48: the right hand reaches up behind its head to the halo, the torso winding up (0-9),
    held (9-12), the halo flung forward and down with a whip of the arm on 14 (the "halo" bone is gone from here),
    the open hand follows the disc out, beckons as it turns (24), reaches out for it (26-31) and sweeps it back up
    behind its head on the catch (33: the halo is back), then rest 36-48."""
    c = attack_clip("halo_disc", 14, 20, 14)
    TH = beat("attack.halo_disc", "throw", (14,))[0]
    TU = beat("attack.halo_disc", "turn", (24,))[0]
    CA = beat("attack.halo_disc", "catch", (33,))[0]
    c.rot("torso", K((0, (0, 0, 0)), (9, (-6, 24, 0), "io"), (12, (-7, 26, 0)), (TH, (8, -22, 0), "in3"), (TH + 4, (6, -16, 0)),
                     (TU, (0, -6, 0)), (CA - 2, (2, -4, 0)), (CA, (-4, 10, 0), "in"), (CA + 3, (-3, 8, 0)), (48, (0, 0, 0), "io")))
    c.rot("neck", K((0, (0, 0, 0)), (9, (0, -18, 0), "io"), (12, (0, -20, 0)), (TH, (6, 16, 0), "in3"), (TH + 4, (4, 12, 0)),
                    (TU, (0, 4, 0)), (CA, (-2, -8, 0)), (48, (0, 0, 0), "io")))
    c.rot("body", K((0, (0, 0, 0)), (9, (-6, 0, 0), "io"), (12, (-7, 0, 0)), (TH, (12, 0, 0), "in3"), (TH + 4, (10, 0, 0)),
                    (TU, (4, 0, 0)), (CA - 2, (8, 0, 0)), (CA, (-2, 0, 0)), (48, (0, 0, 0), "io")))
    c.pos("body", K((0, (0, 0, 0)), (9, (0, 1.4, 0.6)), (TH, (0, 0.4, -1.0), "in3"), (CA, (0, 1.0, 0)), (48, (0, 0, 0), "io")))
    # the throwing arm (right): up behind the head, the whip, the open hand out after the disc, the catch
    c.rot("right_arm", K((0, (0, 0, 0)), (9, (-168, -30, -24), "io"), (12, (-172, -32, -26)), (TH, (-70, 20, 6), "in3"),
                         (TH + 4, (-62, 16, 10)), (TU - 2, (-74, 6, 8)), (TU, (-90, 4, 10)), (TU + 2, (-80, 4, 8)),
                         (CA - 2, (-96, 0, 6)), (CA, (-164, -26, -20), "in"), (CA + 3, (-160, -24, -18)), (48, (0, 0, 0), "io")))
    c.rot("right_forearm", K((0, (0, 0, 0)), (9, (-58, 0, 0)), (12, (-62, 0, 0)), (TH, (14, 0, 0), "in3"), (TH + 4, (12, 0, 0)),
                             (TU, (-26, 0, 0)), (TU + 2, (-8, 0, 0)), (CA - 2, (4, 0, 0)), (CA, (-56, 0, 0), "in"),
                             (CA + 3, (-54, 0, 0)), (48, (0, 0, 0), "io")))
    # the other arm balances the throw
    c.rot("left_arm", K((0, (0, 0, 0)), (9, M((-46, 0, 20), 1), "io"), (12, M((-48, 0, 22), 1)), (TH, M((10, 0, 38), 1), "in3"),
                        (TH + 4, M((6, 0, 34), 1)), (CA, M((-20, 0, 22), 1)), (48, (0, 0, 0), "io")))
    c.rot("left_forearm", K((0, (0, 0, 0)), (9, (-30, 0, 0)), (TH, (6, 0, 0), "in3"), (CA, (-14, 0, 0)), (48, (0, 0, 0))))
    wings(c, [(0, (0, 0, 0)), (9, (-4, 12, 12), "io"), (12, (-5, 13, 13)), (TH, (6, -18, -6), "in3"), (TH + 4, (4, -10, 2)),
              (TU, (0, -4, 8)), (CA, (-4, 8, 12), "in"), (48, (0, 0, 0), "io")],
          [(0, (0, 0, 0)), (9, (0, 8, 6)), (TH, (0, -14, -4), "in3"), (TU, (0, -2, 4)), (48, (0, 0, 0), "io")])
    # the halo: spinning up as it is drawn, flashing as it leaves, gone from the throw to the catch, back with a flare
    c.scl("halo", K((0, (1, 1, 1)), (9, (1.1, 1.1, 1)), (TH - 1, (1.2, 1.2, 1)), (TH, (0, 0, 0), "hold"), (CA, (0, 0, 0)),
                    (CA, (0, 0, 0)), (CA + 1, (1.3, 1.3, 1), "snap"), (CA + 4, (1.0, 1.0, 1)), (48, (1, 1, 1))))
    c.pos("halo", K((0, (0, 0, 0)), (9, (-1.0, 0.6, 0)), (TH - 1, (-1.6, 0.2, -1.0)), (TH, (0, 0, 0), "hold"), (48, (0, 0, 0))))
    c.scl("halo_inner", K((0, (1, 1, 1)), (TH, (1.15, 1.15, 1), "snap"), (CA, (1.1, 1.1, 1)), (CA + 1, (1.3, 1.3, 1), "snap"),
                          (48, (1, 1, 1), "io")))
    return finish(c)


def anim_radiant_nova():
    """radiant_nova 20+28+16 = 64 (stage 2 on): curls into its wings, arms crossed, the halo drawn small (0-14),
    trembling (14-18), bursts open on 20, wings flung wide, arms out and down over the ring racing out under it, the
    halo blazing, held (to 46, the ring's end 47), back to rest 48-64."""
    c = attack_clip("radiant_nova", 20, 28, 16, ends=(4, 60))
    R = beat("attack.radiant_nova", "ring_end", (47,))[0]
    c.pos("body", K((0, (0, 0, 0)), (14, (0, -1.6, 0), "io"), (18, (0, -1.8, 0)), (20, (0, 2.6, 0.4), "snap"), (R - 1, (0, 2.2, 0.4)),
                    (64, (0, 0, 0), "io")))
    c.rot("body", K((0, (0, 0, 0)), (14, (10, 0, 0), "io"), (18, (11, 0, 0)), (20, (-12, 0, 0), "snap"), (R - 1, (-9, 0, 0)),
                    (64, (0, 0, 0), "io")))
    c.f("body", "rotation", lambda t: (tremor(t, 12, 17, 18, 20, 1.2, 25) + tremor(t, 21, 23, R - 6, R, 0.9, 22), 0,
                                       tremor(t, 21, 23, R - 6, R, 0.7, 19, 2)))
    c.rot("torso", K((0, (0, 0, 0)), (14, (8, 0, 0)), (20, (-10, 0, 0), "snap"), (R - 1, (-8, 0, 0)), (64, (0, 0, 0), "io")))
    c.rot("neck", K((0, (0, 0, 0)), (14, (16, 0, 0), "io"), (18, (17, 0, 0)), (20, (-8, 0, 0), "snap"), (R - 1, (-6, 0, 0)),
                    (64, (0, 0, 0), "io")))
    sym(c, "{}_arm", (0, (0, 0, 0)), (14, (-72, 34, -34), "io"), (18, (-74, 36, -36)), (20, (-28, 0, 80), "snap"),
        (R - 1, (-24, 0, 75)), (64, (0, 0, 0), "io"))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (14, (-56, 0, 0)), (18, (-58, 0, 0)), (20, (20, 0, 0), "snap"), (R - 1, (18, 0, 0)),
        (64, (0, 0, 0), "io"))
    spread = {"upper": 22, "middle": 6, "lower": -12}
    for k, pos in enumerate(WPOS):
        wing(c, pos, [(0, (0, 0, 0)), (14, (-6, -50, (-10, -4, 12)[k]), "io"), (18, (-6, -52, (-11, -4, 13)[k])),
                      (20 + k // 2, (2, -6, spread[pos]), "snap"), (R - 1, (2, -6, spread[pos] - 3)), (64, (0, 0, 0), "io")],
             [(0, (0, 0, 0)), (14, (0, -36, -12)), (18, (0, -38, -12)), (21, (0, -2, -4), "snap"), (R - 1, (0, -2, -4)),
              (64, (0, 0, 0), "io")])
        wingf(c, pos, lambda t, k=k: (0, 0, tremor(t, 21, 24, R - 6, R, 1.4, 21, k)))
    c.scl("halo", K((0, (1, 1, 1)), (14, (0.75, 0.75, 1), "io"), (18, (0.72, 0.72, 1)), (20, (1.55, 1.55, 1), "snap"),
                    (R - 1, (1.45, 1.45, 1)), (64, (1, 1, 1), "io")))
    c.scl("halo_inner", K((0, (1, 1, 1)), (14, (0.7, 0.7, 1), "io"), (20, (1.9, 1.9, 1), "snap"), (R - 1, (1.7, 1.7, 1)),
                          (64, (1, 1, 1), "io")))
    c.pos("halo", K((0, (0, 0, 0)), (14, (0, 0, 0)), (20, (0, 0, 1.6), "snap"), (R - 1, (0, 0, 1.4)), (64, (0, 0, 0), "io")))
    return finish(c)


def anim_feather_storm():
    """feather_storm 14+26+16 = 56 (stage 2 on), volleys on 14, 26, 38: the wings cocked back and up, the body leaning
    back (0-10), held (10-12), flicked forward and down on each volley (the blade feathers fly), cocked again between
    them, the arms thrust forward with each; back to rest 42-56."""
    c = attack_clip("feather_storm", 14, 26, 16, ends=(4, 52))
    V = beat("attack.feather_storm", "volleys", (14, 26, 38))
    wk = [(0, (0, 0, 0)), (10, (-8, 30, 20), "io"), (12, (-9, 32, 21))]
    tk_ = [(0, (0, 0, 0)), (10, (0, 20, 10)), (12, (0, 22, 10))]
    body = [(0, (0, 0, 0)), (10, (-9, 0, 0), "io"), (12, (-10, 0, 0))]
    arm = [(0, (0, 0, 0)), (10, (-24, 0, 40), "io"), (12, (-26, 0, 42))]
    fore = [(0, (0, 0, 0)), (10, (-30, 0, 0)), (12, (-32, 0, 0))]
    for k, at in enumerate(V):
        wk += [(at, (12, -34, -6), "in3"), (at + 4, (8, -26, -2))]
        tk_ += [(at, (0, -26, -8), "in3"), (at + 4, (0, -14, -2))]
        body += [(at, (9, 0, 0), "in3"), (at + 4, (7, 0, 0))]
        arm += [(at, (-74, 0, 14), "in3"), (at + 4, (-68, 0, 16))]
        fore += [(at, (12, 0, 0), "in3"), (at + 4, (8, 0, 0))]
        if k < len(V) - 1:
            wk.append((at + 10, (-6, 24, 16), "io"))
            tk_.append((at + 10, (0, 16, 8)))
            body.append((at + 10, (-6, 0, 0)))
            arm.append((at + 10, (-30, 0, 36)))
            fore.append((at + 10, (-26, 0, 0)))
    for lst in (wk, tk_, body, arm, fore):
        lst.append((56, (0, 0, 0), "io"))
    wings(c, wk, tk_, lag=(0, 0, 1))
    c.rot("body", K(*body))
    c.pos("body", K((0, (0, 0, 0)), (10, (0, 1.6, 1.4)), (V[0], (0, 0.6, -1.0), "in3"), (V[-1] + 4, (0, 0.6, -0.8)),
                    (56, (0, 0, 0), "io")))
    sym(c, "{}_arm", *arm)
    sym(c, "{}_forearm", *fore)
    c.rot("neck", K((0, (0, 0, 0)), (10, (-6, 0, 0)), (V[0], (6, 0, 0), "in3"), (V[-1] + 4, (5, 0, 0)), (56, (0, 0, 0))))
    return finish(c)


def anim_crystal_wardens():
    """crystal_wardens 16+4+14 = 34 (stage 2 on): both hands raised before it, palms up, calling (0-12), held trembling
    (12-14), flung out to its sides on 16 as the two wardens appear there, the wings flaring; back to rest 20-34."""
    c = attack_clip("crystal_wardens", 16, 4, 14, ends=(4, 30))
    c.pos("body", K((0, (0, 0, 0)), (12, (0, 1.6, 0)), (14, (0, 1.8, 0)), (16, (0, 0.8, 0), "in3"), (20, (0, 0.9, 0)),
                    (34, (0, 0, 0), "io")))
    c.rot("body", K((0, (0, 0, 0)), (12, (-6, 0, 0), "io"), (16, (4, 0, 0), "in3"), (20, (3, 0, 0)), (34, (0, 0, 0), "io")))
    c.rot("neck", K((0, (0, 0, 0)), (12, (-8, 0, 0)), (16, (4, 0, 0), "in3"), (34, (0, 0, 0))))
    sym(c, "{}_arm", (0, (0, 0, 0)), (12, (-70, 0, 34), "io"), (14, (-72, 0, 35)), (16, (-30, 0, 54), "in3"),
        (20, (-28, 0, 52)), (34, (0, 0, 0), "io"))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (12, (-48, 0, 0)), (14, (-50, 0, 0)), (16, (-14, 0, 0), "in3"), (20, (-12, 0, 0)),
        (34, (0, 0, 0), "io"))
    symf(c, "{}_arm", lambda t: (tremor(t, 10, 12, 14, 16, 1.4, 22), 0, 0))
    wings(c, [(0, (0, 0, 0)), (12, (-4, 6, 10), "io"), (14, (-4, 6, 11)), (16, (4, -10, 18), "in3"), (20, (3, -8, 15)),
              (34, (0, 0, 0), "io")],
          [(0, (0, 0, 0)), (12, (0, 4, 4)), (16, (0, -8, 8), "in3"), (34, (0, 0, 0), "io")])
    c.scl("halo_inner", K((0, (1, 1, 1)), (12, (1.25, 1.25, 1), "io"), (16, (1.5, 1.5, 1), "snap"), (34, (1, 1, 1), "io")))
    return finish(c)


def anim_crystal_choir():
    """crystal_choir 18+6+14 = 38 (stage 3, the ultimate): the hands raised high over its head and the wings swept up
    into a crown, singing up at the sky (0-12), held trembling (12-16), the arms swept down and out in one wide arc on 18
    as the crystals rise round it, the wings spread wide, the halo blazing; back to rest 24-38."""
    c = attack_clip("crystal_choir", 18, 6, 14, ends=(4, 34))
    c.pos("body", K((0, (0, 0, 0)), (12, (0, 3.0, 0.4), "io"), (16, (0, 3.2, 0.4)), (18, (0, 1.6, -0.6), "in3"), (24, (0, 1.8, -0.4)),
                    (38, (0, 0, 0), "io")))
    c.rot("body", K((0, (0, 0, 0)), (12, (-9, 0, 0), "io"), (16, (-10, 0, 0)), (18, (6, 0, 0), "in3"), (24, (5, 0, 0)),
                    (38, (0, 0, 0), "io")))
    c.rot("torso", K((0, (0, 0, 0)), (12, (-8, 0, 0)), (18, (-6, 0, 0)), (38, (0, 0, 0))))
    c.rot("neck", K((0, (0, 0, 0)), (12, (-22, 0, 0), "io"), (16, (-24, 0, 0)), (18, (2, 0, 0), "in3"), (24, (0, 0, 0)), (38, (0, 0, 0))))
    c.f("body", "rotation", lambda t: (tremor(t, 10, 13, 16, 18, 0.9, 24) + tremor(t, 18, 19, 22, 26, 0.8, 22), 0,
                                       tremor(t, 10, 13, 16, 18, 0.6, 19, 3)))
    sym(c, "{}_arm", (0, (0, 0, 0)), (12, (-168, 8, 6), "io"), (16, (-170, 8, 4)), (18, (-62, 0, 68), "in3"), (24, (-60, 0, 64)),
        (38, (0, 0, 0), "io"))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (12, (-20, 0, 0)), (16, (-22, 0, 0)), (18, (4, 0, 0), "in3"), (24, (2, 0, 0)),
        (38, (0, 0, 0), "io"))
    for k, pos in enumerate(WPOS):
        wing(c, pos, [(0, (0, 0, 0)), (12 + k, ((-4, -4, -2)[k], (10, 6, 2)[k], (38, 26, 14)[k]), "io"),
                      (16, ((-4, -4, -2)[k], (10, 6, 2)[k], (39, 27, 15)[k])), (18 + k // 2, (4, -14, (-6, -4, -6)[k]), "in3"),
                      (24, (3, -12, (-3, -2, -4)[k])), (38, (0, 0, 0), "io")],
             [(0, (0, 0, 0)), (13, (0, 4, 16)), (16, (0, 4, 17)), (19, (0, -16, -4), "in3"), (38, (0, 0, 0), "io")])
    c.scl("halo", K((0, (1, 1, 1)), (12, (1.12, 1.12, 1), "io"), (16, (1.13, 1.13, 1)), (18, (1.22, 1.22, 1), "snap"), (24, (1.16, 1.16, 1)),
                    (38, (1, 1, 1), "io")))
    c.scl("halo_inner", K((0, (1, 1, 1)), (12, (1.4, 1.4, 1)), (18, (1.8, 1.8, 1), "snap"), (38, (1, 1, 1), "io")))
    return finish(c)


def anim_judgement_beam():
    """judgement_beam 18+38+16 = 72 (stage 3), strikes on 18, 30, 42, 54: the right arm raised straight to the sky, the
    left pointing at its target (0-12), held (12-16), the raised arm brought down like a sentence on each strike and
    raised again between, the halo pulsing; back to rest 56-72."""
    c = attack_clip("judgement_beam", 18, 38, 16, ends=(4, 68))
    S = beat("attack.judgement_beam", "strikes", (18, 30, 42, 54))
    up, down = (-176, -4, -6), (-96, 0, -4)
    arm = [(0, (0, 0, 0)), (12, up, "io"), (16, (-178, -4, -6))]
    fore = [(0, (0, 0, 0)), (12, (-4, 0, 0)), (16, (-4, 0, 0))]
    body = [(0, (0, 0, 0)), (12, (-5, 0, 0), "io"), (16, (-6, 0, 0))]
    for k, at in enumerate(S):
        arm += [(at, down, "in3"), (at + 4, (-100, 0, -4))]
        fore += [(at, (8, 0, 0), "in3"), (at + 4, (6, 0, 0))]
        body += [(at, (7, 0, 0), "in3"), (at + 4, (5, 0, 0))]
        if k < len(S) - 1:
            arm.append((at + 9, (-172, -4, -6), "io"))
            fore.append((at + 9, (-6, 0, 0)))
            body.append((at + 9, (-4, 0, 0)))
    for lst in (arm, fore, body):
        lst.append((72, (0, 0, 0), "io"))
    c.rot("right_arm", K(*arm))
    c.rot("right_forearm", K(*fore))
    c.rot("body", K(*body))
    c.rot("left_arm", K((0, (0, 0, 0)), (12, M((-84, 6, 8), 1), "io"), *[x for at in S for x in ((at, M((-90, 6, 6), 1), "in3"), (at + 4, M((-86, 6, 7), 1)))],
                        (72, (0, 0, 0), "io")))
    c.rot("left_forearm", K((0, (0, 0, 0)), (12, (26, 0, 0), "io"), (S[-1] + 4, (24, 0, 0)), (72, (0, 0, 0), "io")))
    c.pos("body", K((0, (0, 0, 0)), (12, (0, 2.0, 0)), (S[-1] + 4, (0, 1.4, 0)), (72, (0, 0, 0), "io")))
    c.rot("neck", K((0, (0, 0, 0)), (12, (-4, 0, 0)), (S[0], (4, 0, 0), "in3"), (S[-1] + 4, (4, 0, 0)), (72, (0, 0, 0))))
    wk = [(0, (0, 0, 0)), (12, (-4, -4, 14), "io"), (16, (-4, -4, 15))]
    for k, at in enumerate(S):
        wk += [(at, (4, 8, 4), "in3"), (at + 4, (2, 4, 8))]
        if k < len(S) - 1:
            wk.append((at + 9, (-4, -4, 14), "io"))
    wk.append((72, (0, 0, 0), "io"))
    wings(c, wk, [(0, (0, 0, 0)), (12, (0, -2, 8)), (S[-1] + 4, (0, 2, 4)), (72, (0, 0, 0), "io")])
    c.scl("halo", K((0, (1, 1, 1)), (12, (1.05, 1.05, 1)), *[x for at in S for x in ((at, (1.16, 1.16, 1), "snap"), (at + 5, (1.05, 1.05, 1)))],
                    (72, (1, 1, 1), "io")))
    return finish(c)


# ------------------------------------------------------------------------------------------------ scenes

def anim_stagger():
    """stagger (50): knocked back in the air, wings flung forward (0-4), slumps, wings drooping, arms and head hanging,
    the halo tilted and dimmed (4-12), hangs there with feeble beats, sagging (12-38), beats hard and lifts back into its
    hover (38-50, on the base pose at 50)."""
    assert TIMINGS.scene("stagger") == 50, "stagger: authored for 50 ticks"
    c = Clip("stagger", tk(TIMINGS.scene("stagger")))
    sag = lambda t: math.sin(TAU * (t - tk(12)) / 0.65) * env(t, tk(12), tk(16), tk(34), tk(38))
    c.pos("body", K((0, (0, 0, 0)), (4, (0, 1.0, 2.6), "out"), (12, (0, -3.0, 1.0)), (38, (0, -3.6, 1.0)), (42, (0, 1.2, 0), "out"),
                    (50, (0, 0, 0))))
    c.f("body", "position", lambda t: (0, -0.6 * sag(t), 0))
    c.rot("body", K((0, (0, 0, 0)), (4, (-16, 0, 4), "out"), (12, (13, 0, -3)), (38, (12, 0, -3)), (42, (-4, 0, 0), "out"), (50, (0, 0, 0))))
    c.rot("torso", K((0, (0, 0, 0)), (4, (-6, 0, 0), "out"), (12, (8, 0, 0)), (38, (8, 0, 0)), (42, (-2, 0, 0)), (50, (0, 0, 0))))
    c.rot("neck", K((0, (0, 0, 0)), (4, (-14, 0, 0), "out"), (12, (14, 0, 4)), (38, (12, 0, 4)), (42, (-4, 0, 0)), (50, (0, 0, 0))))
    c.rot("head", K((0, (0, 0, 0)), (4, (-12, 0, 0), "out"), (12, (16, -8, 6)), (38, (14, -6, 6)), (43, (-2, 0, 0)), (50, (0, 0, 0))))
    c.f("head", "rotation", lambda t: (2 * sag(t), 5 * math.sin(TAU * (t - tk(18)) / 1.2) * env(t, tk(18), tk(24), tk(32), tk(38)), 0))
    sym(c, "{}_arm", (0, (0, 0, 0)), (4, (-30, 0, 46), "out"), (12, (14, 0, 6)), (38, (12, 0, 5)), (42, (-20, 0, 24), "out"),
        (50, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (4, (-10, 0, 0)), (12, (24, 0, 0)), (38, (22, 0, 0)), (42, (-8, 0, 0)), (50, (0, 0, 0)))
    wings(c, [(0, (0, 0, 0)), (4, (-10, -36, 22), "out"), (12, (8, 20, -38)), (38, (8, 18, -40)), (41, (-8, -20, 26), "out"),
              (44, (6, 14, -10)), (50, (0, 0, 0))],
          [(0, (0, 0, 0)), (4, (0, -20, 10), "out"), (12, (0, 10, -14)), (38, (0, 10, -14)), (42, (0, -16, 12)), (50, (0, 0, 0))])
    for k, pos in enumerate(WPOS):   # feeble twitches of each pair while it hangs
        wingf(c, pos, lambda t, k=k: (0, 0, 5 * math.sin(TAU * (t - tk(14 + 3 * k)) / 0.9) * env(t, tk(14), tk(18), tk(32), tk(37))))
    c.rot("halo_mount", K((0, (0, 0, 0)), (4, (-10, 0, 0)), (12, (14, 0, 0)), (38, (12, 0, 0)), (44, (0, 0, 0), "out"), (50, (0, 0, 0))))
    c.scl("halo", K((0, (1, 1, 1)), (4, (1.15, 1.15, 1), "out"), (12, (0.8, 0.8, 1)), (38, (0.82, 0.82, 1)), (42, (1.12, 1.12, 1), "out"),
                    (50, (1, 1, 1))))
    return finish(c)


def _transition(c, burst, to, hold_end=44, settle=60, out=4):
    """The common frame of a stage change (70 ticks): from the stage before's base pose (gone by ``out``) through
    ``burst`` (each bone's keys between 0 and ``hold_end``, on top of the rest pose), settling into stage ``to``'s base
    pose by ``settle`` and holding it to the end."""
    if to > 1:
        base(c, to - 1, lambda t: 1.0 - ramp(0, out, "out")(t))
    base(c, to, ramp(hold_end, settle))
    end = tk(TIMINGS.scene("transition", "cinematic")) / 0.05
    for (bone, chan), keys in burst.items():
        ks = [(0, (1, 1, 1) if chan == "scale" else (0, 0, 0))] + list(keys)
        rest = (1, 1, 1) if chan == "scale" else (0, 0, 0)
        ks += [(settle, rest, "io"), (end, rest)]
        if bone.startswith("{}"):
            sym(c, bone, *ks, pos=chan == "position")
        else:
            c.k(bone, chan, K(*ks))


def anim_phase2():
    """phase2 (70): jolted (0-3), curls into its wings, arms crossed, head bowed, as the veil wings grow (3-12), bursts
    open, wings flung wide and up, arms out, chest to the sky, the halo flaring (12-16), holds it, beating, shining
    (16-44), settles into its stage-2 hover (44-60, the stage's base pose)."""
    assert TIMINGS.scene("transition", "cinematic") == 70, "phase2: authored for a 70-tick stage change"
    c = Clip("phase2", tk(70))
    trem = lambda t, a=1.0, s=0: tremor(t, 16, 20, 40, 46, a, 20, s)
    _transition(c, {
        ("body", "position"): [(3, (0, 1.0, 1.6), "out"), (12, (0, -1.4, 0.4)), (16, (0, 3.0, 0), "snap"), (44, (0, 3.4, 0))],
        ("body", "rotation"): [(3, (-10, 0, 0), "out"), (12, (12, 0, 0)), (16, (-14, 0, 0), "snap"), (44, (-12, 0, 0))],
        ("torso", "rotation"): [(3, (-4, 0, 0)), (12, (8, 0, 0)), (16, (-8, 0, 0), "snap"), (44, (-6, 0, 0))],
        ("neck", "rotation"): [(3, (-10, 0, 0), "out"), (12, (14, 0, 0)), (16, (-14, 0, 0), "snap"), (44, (-12, 0, 0))],
        ("head", "rotation"): [(3, (-8, 0, 0)), (12, (16, 0, 0)), (16, (-16, 0, 0), "snap"), (44, (-14, 0, 0))],
        ("{}_arm", "rotation"): [(3, (-20, 0, 40), "out"), (12, (-74, 36, -36)), (16, (-20, 0, 112), "snap"), (44, (-18, 0, 106))],
        ("{}_forearm", "rotation"): [(3, (-10, 0, 0)), (12, (-58, 0, 0)), (16, (10, 0, 0), "snap"), (44, (6, 0, 0))],
        ("halo", "scale"): [(3, (1.1, 1.1, 1)), (12, (0.7, 0.7, 1)), (16, (1.6, 1.6, 1), "snap"), (44, (1.5, 1.5, 1))],
        ("halo_inner", "scale"): [(12, (0.7, 0.7, 1)), (16, (1.7, 1.7, 1), "snap"), (44, (1.6, 1.6, 1))],
        ("halo", "position"): [(12, (0, 0, 0)), (16, (0, 0, 2.6), "snap"), (44, (0, 0, 2.4))],
    }, 1)
    spread = {"upper": 26, "middle": 8, "lower": -14}
    for k, pos in enumerate(WPOS):
        wing(c, pos, [(0, (0, 0, 0)), (3, (-6, -26, 18), "out"), (12, (-6, -56, (-10, -4, 12)[k])),
                      (16 + k // 2, (-4, -6, spread[pos]), "snap"), (30, (2, 6, spread[pos] - 14), "io"), (36, (-4, -6, spread[pos])),
                      (44, (-2, -4, spread[pos] - 2)), (60, (0, 0, 0), "io"), (70, (0, 0, 0))],
             [(0, (0, 0, 0)), (3, (0, -14, 8)), (12, (0, -34, -12)), (17, (0, -6, 4), "snap"), (30, (0, 8, -8)), (36, (0, -4, 4)),
              (60, (0, 0, 0), "io"), (70, (0, 0, 0))])
        wingf(c, pos, lambda t, k=k: (0, trem(t, 1.0, k + 4), trem(t, 1.5, k)))
    c.f("body", "rotation", lambda t: (trem(t, 1.2), trem(t, 0.8, 3), 0))
    symf(c, "{}_arm", lambda t: (trem(t, 1.4, 5), 0, 0))
    return finish(c)


def anim_phase3():
    """phase3 (70): struck forward as the crown wings break out behind it (0-4), rears up, arms raised to the sky, wings
    swept up into a crown, head thrown back, the halo spinning up (4-14), brings its arms down and forward in one great
    beat, commanding (14-20), holds it, beating hard (20-44), settles into its stage-3 hover (44-60, the stage's base pose; it starts from stage 2's, struck out of it by 4)."""
    assert TIMINGS.scene("transition", "cinematic") == 70, "phase3: authored for a 70-tick stage change"
    c = Clip("phase3", tk(70))
    trem = lambda t, a=1.0, s=0: tremor(t, 20, 24, 40, 46, a, 21, s)
    _transition(c, {
        ("body", "position"): [(4, (0, -1.2, -1.0), "snap"), (14, (0, 3.4, 0.6), "out"), (20, (0, 1.6, -0.8), "in3"), (44, (0, 2.0, -0.6))],
        ("body", "rotation"): [(4, (14, 0, 0), "snap"), (14, (-14, 0, 0), "out"), (20, (8, 0, 0), "in3"), (44, (6, 0, 0))],
        ("torso", "rotation"): [(4, (6, 0, 0), "snap"), (14, (-10, 0, 0), "out"), (20, (4, 0, 0), "in3"), (44, (3, 0, 0))],
        ("neck", "rotation"): [(4, (10, 0, 0), "snap"), (14, (-20, 0, 0), "out"), (20, (2, 0, 0), "in3"), (44, (0, 0, 0))],
        ("head", "rotation"): [(4, (8, 0, 0), "snap"), (14, (-22, 0, 0), "out"), (20, (-4, 0, 0), "in3"), (44, (-6, 0, 0))],
        ("{}_arm", "rotation"): [(4, (20, 0, 30), "snap"), (14, (-166, 8, 8), "out"), (20, (-84, 0, 20), "in3"), (44, (-80, 0, 22))],
        ("{}_forearm", "rotation"): [(4, (-14, 0, 0)), (14, (-10, 0, 0), "out"), (20, (12, 0, 0), "in3"), (44, (10, 0, 0))],
        ("halo", "scale"): [(4, (0.9, 0.9, 1)), (14, (1.16, 1.16, 1), "out"), (20, (1.1, 1.1, 1)), (44, (1.08, 1.08, 1))],
        ("halo_inner", "scale"): [(4, (0.9, 0.9, 1)), (14, (1.6, 1.6, 1), "out"), (44, (1.4, 1.4, 1))],
    }, 2)
    for k, pos in enumerate(WPOS):
        up = (40, 28, 14)[k]
        wing(c, pos, [(0, (0, 0, 0)), (4, (6, 12, -8), "snap"), (14 + k, (-4, 10, up), "out"), (20, (8, 30, -12), "in3"),
                      (26, (-4, -8, up * 0.5), "io"), (32, (6, 22, -8), "in3"), (38, (-4, -6, up * 0.4), "io"), (44, (2, 4, 0)),
                      (60, (0, 0, 0), "io"), (70, (0, 0, 0))],
             [(0, (0, 0, 0)), (4, (0, 10, -6)), (15 + k, (0, 6, 14)), (21, (0, 24, -10), "in3"), (27, (0, -6, 8)), (33, (0, 18, -6), "in3"),
              (39, (0, -4, 6)), (60, (0, 0, 0), "io"), (70, (0, 0, 0))])
        wingf(c, pos, lambda t, k=k: (0, 0, trem(t, 1.4, k)))
    c.f("body", "rotation", lambda t: (trem(t, 1.0), trem(t, 0.8, 3), 0))
    return finish(c)


def anim_intro():
    """intro (120): wrapped in its six wings, the halo small, breathing, light trembling through it (0-13), the cocoon
    bursts open on 15 (the wings flung wide, the arms out, the halo flaring: AstralSeraph#onIntro's feathers fly off),
    it settles into its hover (19-38: near the base pose by 40, where the veterans' intro ends), rises and proclaims, arms
    lifted and open, wings spread, the halo blazing (44-70), holds it, one slow great beat (70-96), and settles into its
    hover (96-112, the base pose by 112)."""
    assert (TIMINGS.scene("intro", "cinematic"), TIMINGS.scene("intro", "veteran")) == (120, 40), "intro: authored for 120 / 40"
    c = Clip("intro", tk(TIMINGS.scene("intro", "cinematic")))
    U = TIMINGS.beat("intro", "unfurl")[0]
    assert U + 4 < 24, "intro: the cocoon must open well before the veterans' 40 ticks end"
    breathe = lambda t: math.sin(TAU * t / 0.7) * env(t, 0, tk(2), tk(U - 3), tk(U - 1))
    c.pos("body", K((0, (0, 0.5, 0)), (U - 2, (0, 0.3, 0)), (U + 2, (0, 3.0, 0), "snap"), (26, (0, 1.4, 0)), (38, (0, 0, 0), "io"),
                    (44, (0, 0, 0)), (70, (0, 4.0, 0), "io"), (96, (0, 4.4, 0)), (112, (0, 0, 0), "io"), (120, (0, 0, 0))))
    c.f("body", "position", lambda t: (0, 0.4 * breathe(t), 0))
    c.rot("body", K((0, (8, 0, 0)), (U - 2, (8, 0, 0)), (U + 2, (-12, 0, 0), "snap"), (26, (-4, 0, 0)), (38, (0, 0, 0), "io"),
                    (44, (0, 0, 0)), (70, (-8, 0, 0), "io"), (96, (-7, 0, 0)), (112, (0, 0, 0), "io"), (120, (0, 0, 0))))
    c.f("body", "rotation", lambda t: (tremor(t, 4, U - 4, U - 2, U, 1.0, 22), tremor(t, 4, U - 4, U - 2, U, 0.7, 18, 3), 0))
    c.rot("torso", K((0, (10, 0, 0)), (U - 2, (11, 0, 0)), (U + 2, (-8, 0, 0), "snap"), (38, (0, 0, 0), "io"), (44, (0, 0, 0)),
                     (70, (-6, 0, 0), "io"), (96, (-5, 0, 0)), (112, (0, 0, 0), "io"), (120, (0, 0, 0))))
    c.rot("neck", K((0, (12, 0, 0)), (U - 2, (12, 0, 0)), (U + 2, (-12, 0, 0), "snap"), (38, (0, 0, 0), "io"), (44, (0, 0, 0)),
                    (70, (-6, 0, 0), "io"), (96, (-6, 0, 0)), (112, (0, 0, 0), "io"), (120, (0, 0, 0))))
    c.rot("head", K((0, (18, 0, 0)), (U - 2, (18, 0, 0)), (U + 2, (-14, 0, 0), "snap"), (38, (0, 0, 0), "io"), (44, (0, 0, 0)),
                    (70, (-8, 0, 0), "io"), (96, (-8, 0, 0)), (112, (0, 0, 0), "io"), (120, (0, 0, 0))))
    # the arms: crossed over its chest in the cocoon, flung out as it opens, lifted and open as it proclaims
    sym(c, "{}_arm", (0, (-70, 36, -38)), (U - 2, (-72, 38, -40)), (U + 2, (-34, 0, 80), "snap"), (26, (-14, 0, 30)),
        (38, (0, 0, 0), "io"), (44, (0, 0, 0)), (70, (-26, 0, 118), "io"), (96, (-24, 0, 114)), (112, (0, 0, 0), "io"),
        (120, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (-58, 0, 0)), (U - 2, (-60, 0, 0)), (U + 2, (18, 0, 0), "snap"), (26, (4, 0, 0)), (38, (0, 0, 0), "io"),
        (44, (0, 0, 0)), (70, (-22, 0, 0), "io"), (96, (-20, 0, 0)), (112, (0, 0, 0), "io"), (120, (0, 0, 0)))
    # the wings: wrapped round it (the upper pair before its face, the middle round its chest, the lower round its robe),
    # flung open, two slow beats as it settles, spread wide as it proclaims, one great beat, back to rest
    wrap = {"upper": (-14, -96, -14), "middle": (-10, -92, -4), "lower": (-6, -84, 14)}
    wrap_tip = {"upper": (0, -52, -6), "middle": (0, -50, 0), "lower": (0, -44, 6)}
    spread = {"upper": (-6, 14, 22), "middle": (-6, 12, 8), "lower": (-4, 10, -8)}
    for k, pos in enumerate(WPOS):
        sp_ = spread[pos]
        wing(c, pos, [(0, wrap[pos]), (U - 2, tuple(1.03 * x for x in wrap[pos])), (U + 2 + k // 2, sp_, "snap"),
                      (24, (4, -8, sp_[2] - 16), "io"), (30, (-3, 4, sp_[2] * 0.4)), (35, (2, -4, -6), "io"), (40, (0, 0, 0), "io"),
                      (44, (0, 0, 0)), (70, (-4, 10, sp_[2] + 12), "io"), (80, (6, -16, sp_[2] - 14), "in3"), (88, (-4, 8, sp_[2] + 8), "io"),
                      (96, (-3, 8, sp_[2] + 6)), (112, (0, 0, 0), "io"), (120, (0, 0, 0))],
             [(0, wrap_tip[pos]), (U - 2, wrap_tip[pos]), (U + 3, (0, 4, 6), "snap"), (25, (0, -4, -8)), (31, (0, 4, 4)), (40, (0, 0, 0), "io"),
              (44, (0, 0, 0)), (70, (0, 6, 8), "io"), (81, (0, -14, -8), "in3"), (89, (0, 6, 6)), (112, (0, 0, 0), "io"), (120, (0, 0, 0))])
    for nm, amt in (("front", -8), ("back", 10), ("right", 6), ("left", 6)):
        c.rot(f"robe_{nm}", K((0, (amt * -0.5, 0, 0)), (U - 2, (amt * -0.5, 0, 0)), (U + 2, (amt, 0, 0), "snap"), (38, (0, 0, 0), "io"),
                              (120, (0, 0, 0))))
    # the halo: small and dim in the cocoon, flaring as it opens, settling, blazing as it proclaims
    c.scl("halo", K((0, (0.4, 0.4, 1)), (U - 2, (0.5, 0.5, 1)), (U + 2, (1.4, 1.4, 1), "snap"), (30, (1.0, 1.0, 1)), (44, (1, 1, 1)),
                    (70, (1.35, 1.35, 1), "io"), (96, (1.3, 1.3, 1)), (112, (1, 1, 1), "io"), (120, (1, 1, 1))))
    c.scl("halo_inner", K((0, (0.5, 0.5, 1)), (U - 2, (0.6, 0.6, 1)), (U + 2, (1.6, 1.6, 1), "snap"), (30, (1, 1, 1)), (44, (1, 1, 1)),
                          (70, (1.5, 1.5, 1), "io"), (96, (1.4, 1.4, 1)), (112, (1, 1, 1), "io"), (120, (1, 1, 1))))
    return finish(c, ends="end")


def anim_death():
    """death (140, held), in the air: reels from the blow, wings and arms flung out (0-6), hangs shuddering, its wings
    beating out of time, clutching its chest (6-28), each wing pair fails in turn on its beat (upper, middle, lower: a
    spasm, then it hangs limp), a last reach up at the sky (62-70), falls, tumbling forward, the limp wings and arms
    trailing up (72-86: its chest ends at the timings' death_core), hangs (86-96), then dissolves into light from the
    wing tips inward (96-112: AstralSeraph#deathFx's feathers and starlight). Gone by 112, removed at 140."""
    assert TIMINGS.scene("death", "cinematic") == 140, "death: authored for 140 ticks"
    c = Clip("death", tk(TIMINGS.scene("death", "cinematic")), loop="hold")
    BL = TIMINGS.beat("death", "blow")[0]
    WG = TIMINGS.beat("death", "wings")
    F = TIMINGS.beat("death", "fall")[0]
    D = TIMINGS.beat("death", "dissolve")[0]
    assert BL < 6 and len(WG) == 3 and 28 < WG[0] and WG[-1] + 6 < F and F + 14 < D and D + 16 < 140, "death: the beats must fit the clip"
    spasm = lambda t: sum(pulse(t, a, 2, 6) for a in WG)
    falter = lambda t: math.sin(TAU * (t - tk(8)) / 0.55) * env(t, tk(8), tk(12), tk(26), tk(30))
    c.rot("body", K((0, (0, 0, 0)), (BL + 3, (-18, 0, 3), "out"), (14, (-6, 0, 2)), (28, (2, 0, -2)), (WG[-1] + 4, (10, 0, -3)),
                    (64, (8, 0, -2)), (70, (-14, 0, 2), "io"), (F + 2, (-10, 0, 2)), (86, (52, 0, 12), "in"), (D, (54, 0, 12)),
                    (140, (54, 0, 12))))
    c.f("body", "rotation", lambda t: (tremor(t, 4, 8, 24, 30, 2.0, 20) + 3 * spasm(t), tremor(t, 4, 8, 24, 30, 1.4, 17, 2), 0))
    c.rot("torso", K((0, (0, 0, 0)), (BL + 3, (-8, 0, 0), "out"), (14, (10, 0, 0)), (28, (12, 0, 0)), (64, (10, 0, 0)),
                     (70, (-10, 0, 0), "io"), (86, (14, 0, 0), "in"), (140, (14, 0, 0))))
    c.rot("neck", K((0, (0, 0, 0)), (BL + 3, (-16, 0, 0), "out"), (14, (12, 0, 0)), (28, (18, 0, 6)), (64, (22, 0, 6)), (70, (-18, 0, 0), "io"),
                    (86, (24, 0, 8), "in"), (140, (24, 0, 8))))
    c.rot("head", K((0, (0, 0, 0)), (BL + 3, (-20, 0, 0), "out"), (14, (14, -8, 6)), (28, (20, -10, 10)), (64, (26, -10, 12)),
                    (70, (-20, 4, 0), "io"), (86, (30, -10, 14), "in"), (140, (30, -10, 14))))
    c.f("head", "rotation", lambda t: (4 * falter(t), 6 * math.sin(TAU * (t - tk(10)) / 1.3) * env(t, tk(10), tk(14), tk(24), tk(30)), 0))
    # arms: flung out, then the right hand at its chest and the left hanging, a reach up to the sky, trailing behind it
    # (up, as it falls face down)
    c.rot("right_arm", K((0, (0, 0, 0)), (BL + 3, (-60, 0, 60), "out"), (14, (-70, 30, -30)), (28, (-66, 28, -28)), (WG[-1] + 4, (-30, 10, 0)),
                         (64, (-24, 6, 4)), (70, (-168, -10, -10), "io"), (F + 2, (-170, -10, -10)), (86, (56, 0, 48), "in"),
                         (140, (56, 0, 48))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (BL + 3, (10, 0, 0)), (14, (-60, 0, 0)), (28, (-58, 0, 0)), (WG[-1] + 4, (-10, 0, 0)),
                             (70, (-6, 0, 0)), (86, (-12, 0, 0), "in"), (140, (-12, 0, 0))))
    c.rot("left_arm", K((0, (0, 0, 0)), (BL + 3, M((-60, 0, 60), 1), "out"), (14, M((-6, 0, 18), 1)), (28, M((4, 0, 10), 1)),
                        (64, M((8, 0, 6), 1)), (70, M((-30, 0, 40), 1), "io"), (86, M((48, 0, 58), 1), "in"), (140, M((48, 0, 58), 1))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (BL + 3, (10, 0, 0)), (14, (-20, 0, 0)), (64, (10, 0, 0)), (86, (-16, 0, 0), "in"), (140, (-16, 0, 0))))
    # wings: flung up by the blow, beating out of time, each pair failing on its beat (a jerk up, then limp), trailing up
    # as it falls
    limp = {"upper": (10, -14, -90), "middle": (8, -18, -70), "lower": (6, -6, -24)}
    trail = {"upper": (6, 30, -20), "middle": (6, 26, -6), "lower": (4, 20, 10)}
    for k, pos in enumerate(WPOS):
        at = WG[k]
        L_ = limp[pos]
        keys = [(0, (0, 0, 0)), (BL + 3, (-8, -16, 22), "out"), (14, (2, 6, -6)), (28, (0, 4, -4))]
        keys += [(at - 1, (0, 4, -4 - 2 * k)), (at + 1, (-6, -10, 18), "snap"), (at + 6, L_, "in"), (F, L_), (86, trail[pos], "in"),
                 (D, trail[pos]), (140, trail[pos])]
        tips = [(0, (0, 0, 0)), (BL + 3, (0, -10, 12), "out"), (at, (0, 0, -4)), (at + 7, (0, 14, -20), "in"), (F, (0, 14, -20)),
                (86, (0, 10, 6), "in"), (140, (0, 10, 6))]
        wing(c, pos, keys, tips)
        wingf(c, pos, lambda t, k=k: (0, 0, 8 * falter(t) * (1.0 - 0.25 * k) * (1 if k % 2 == 0 else -1)))
    for nm, amt in (("front", -12), ("back", -20), ("right", -14), ("left", -14)):
        c.rot(f"robe_{nm}", K((0, (0, 0, 0)), (BL + 3, (6, 0, 0)), (F, (0, 0, 0)), (86, (amt, 0, 0), "in"), (140, (amt, 0, 0))))
    # the halo: flares on the blow, flickers, tilts and dims as the wings fail, falls behind its head
    c.scl("halo", K((0, (1, 1, 1)), (BL + 3, (1.3, 1.3, 1), "out"), (14, (0.95, 0.95, 1)), (WG[0], (0.85, 0.85, 1)), (WG[-1] + 4, (0.7, 0.7, 1)),
                    (D, (0.6, 0.6, 1))))
    c.f("halo", "scale", lambda t: (1 + 0.08 * math.sin(t * 41) * env(t, tk(8), tk(10), tk(60), tk(70)),) * 2 + (1,))
    c.rot("halo_mount", K((0, (0, 0, 0)), (BL + 3, (0, 0, 0), "out"), (WG[-1] + 6, (14, 6, 0)), (D, (18, 8, 0), "out"), (140, (18, 8, 0))))
    c.pos("halo", K((0, (0, 0, 0)), (WG[-1] + 6, (0, -1.0, 0.6)), (D, (0, -1.6, 1.0))))
    c.scl("halo_inner", K((0, (1, 1, 1)), (BL + 3, (1.4, 1.4, 1), "out"), (20, (0.9, 0.9, 1)), (WG[-1] + 6, (0.5, 0.5, 1)), (D, (0.4, 0.4, 1))))
    # the dissolve: from the wing tips inward, the body last; gone by D + 16
    gone = lambda t, a, b: 1.0 if t < tk(a) else max(0.0, 1 - min(1.0, (t - tk(a)) / tk(b - a)) ** 1.5)
    for pos in WPOS:
        for _, nm in SIDES:
            c.f(f"wing_{pos}_{nm}_tip", "scale", lambda t: (gone(t, D, D + 7),) * 3)
            c.f(f"wing_{pos}_{nm}", "scale", lambda t: (gone(t, D + 2, D + 10),) * 3)
    for _, nm in SIDES:
        c.f(f"{nm}_forearm", "scale", lambda t: (gone(t, D + 3, D + 10),) * 3)
        c.f(f"{nm}_arm", "scale", lambda t: (gone(t, D + 5, D + 12),) * 3)
    for bn in ("robe_front", "robe_back", "robe_right", "robe_left"):
        c.f(bn, "scale", lambda t: (gone(t, D + 4, D + 12),) * 3)
    c.f("halo", "scale", lambda t: (gone(t, D + 1, D + 9),) * 2 + (1,))
    c.f("halo_inner", "scale", lambda t: (gone(t, D, D + 6),) * 2 + (1,))
    c.f("head", "scale", lambda t: (gone(t, D + 6, D + 13),) * 3)
    c.f("torso", "scale", lambda t: (gone(t, D + 7, D + 14),) * 3)
    c.f("body", "scale", lambda t: (gone(t, D + 9, D + 16),) * 3)
    finish(c, ends="start")
    # the fall: the body drops so that its chest ends on death_core (Java's burst comes from there), measured on the
    # posed clip at the dissolve
    at = rk.world_point(rig(), c, tk(D), "torso", CHEST)
    drop = np.asarray(DEATH_CORE, float) - at
    fall = T((0, (0, 0, 0)), (F, (0, 0, 0)), (F + 4, tuple(0.15 * drop), "in"), (86, tuple(drop), "in3"), (89, tuple(drop + (0, 0.8, 0)), "out"),
             (92, tuple(drop)), (140, tuple(drop)))
    c.f("body", "position", lambda t: fall(t) + np.array([0, 0.8 * math.sin(TAU * t / 1.2) * env(t, tk(6), tk(10), tk(64), tk(70)), 0]))
    got = rk.world_point(rig(), c, tk(D), "torso", CHEST)
    assert np.linalg.norm(got - np.asarray(DEATH_CORE)) < 0.3, f"death: the chest ends at {got}, not death_core {DEATH_CORE}"
    return c


def anim_phase_legacy():
    """"phase": the 1.x stage-change clip, kept as the fallback the AI's grounding pulse names (unused: a flier never gets
    the pulse)."""
    from astral_seraph import anim_phase
    c = anim_phase()
    for b in SPINNING:   # they spin on their own; the pulse, should it ever play, must not unwind them
        c.parts.pop((b, "rotation"), None)
    return c


# ------------------------------------------------------------------------------------------------ the set

def clips():
    return [anim_idle_p(0), anim_idle_p(1), anim_idle_p(2), anim_fly_p(0), anim_fly_p(1), anim_fly_p(2),
            anim_intro(), anim_phase2(), anim_phase3(), anim_death(), anim_stagger(), anim_phase_legacy(),
            anim_light_lances(), anim_wing_gust(), anim_dive(), anim_halo_disc(), anim_radiant_nova(), anim_feather_storm(),
            anim_crystal_wardens(), anim_crystal_choir(), anim_judgement_beam()]


# The halo is gone from the throw to the catch: its scale on the baked file at the clip ticks that show those server
# ticks (and whole before the throw and after the catch has settled).
def halo_check(anims):
    a = anims["attack.halo_disc"]
    rt = RETIMES["attack.halo_disc"]
    TH = TIMINGS.beat("attack.halo_disc", "throw")[0]
    CA = TIMINGS.beat("attack.halo_disc", "catch")[0]
    for s in range(0, 48):
        sc = gp.sample_anim(a, rt.clip_tick(s) * 0.05).get("halo", {}).get("scale", np.ones(3))
        if TH <= s < CA:
            assert max(abs(x) for x in sc[:2]) < 0.01, f"halo_disc: the halo shows at server tick {s} ({sc})"
        elif s < TH - 1 or s >= CA + 4:
            assert min(sc[:2]) > 0.9, f"halo_disc: the halo is missing at server tick {s} ({sc})"


# Key ticks per clip for the sheets (animkit.sheet) and the stage the clip plays in: an attack's in server ticks (the
# timing table's), shown at the clip tick that plays then; a scene's or loop's in clip ticks.
SHEETS = {
    "idle": (1, "0:base,20:,40:,60:"),
    "idle_p2": (2, "0:base,15:,30:,45:"),
    "idle_p3": (3, "0:base,10:,20:,30:"),
    "fly": (1, "0:base,7:up,14:,21:down"),
    "fly_p2": (2, "0:base,6:up,12:,18:down"),
    "fly_p3": (3, "0:base,5:up,10:,15:down"),
    "intro": (1, "0:cocoon,12:trembling,16:UNFURL,26:settling,40:veteran end,60:rising,72:proclaims,81:beat,104:settling,120:end"),
    "phase2": (2, "0:start,3:jolt,12:curled,16:BURST,30:beat,44:hold,52:settling,70:end"),
    "phase3": (3, "0:start,4:struck,14:rears up,20:COMMAND,32:beat,44:hold,52:settling,70:end"),
    "stagger": (1, "0:hit,4:reels,12:slumped,26:hanging,40:beat,50:end"),
    "death": (1, "0:blow,5:reels,20:shuddering,33:upper fails,45:middle fails,57:lower fails,68:reach,80:falling,92:hangs,100:DISSOLVE,106:,112:gone"),
    "attack.light_lances": (1, "0:start,10:arms up,16:IMPACT wave 1,24:up,28:wave 2,40:wave 3,48:,58:end"),
    "attack.wing_gust": (1, "0:start,10:rear back,13:,14:IMPACT beat,18:,32:end"),
    "attack.dive": (1, "0:start,6:reared,11:swoop,16:IMPACT skim,23:skim end,26:flare,34:,42:end"),
    "attack.halo_disc": (1, "0:start,9:reach,13:,14:IMPACT throw,20:,24:turn,31:reach,33:catch,40:,48:end"),
    "attack.radiant_nova": (2, "0:start,14:curled,18:,20:IMPACT burst,30:,46:ring end,56:,64:end"),
    "attack.feather_storm": (2, "0:start,10:cocked,14:IMPACT volley 1,22:,26:volley 2,38:volley 3,48:,56:end"),
    "attack.crystal_wardens": (2, "0:start,12:calling,16:IMPACT,20:,34:end"),
    "attack.crystal_choir": (3, "0:start,12:singing,16:,18:IMPACT,24:,38:end"),
    "attack.judgement_beam": (3, "0:start,12:raised,18:IMPACT strike 1,26:up,30:strike 2,42:strike 3,54:strike 4,64:,72:end"),
}


def euler_check(data):
    """No rotation key pair of the exported file turns the long way round (animkit.euler, through euler_local.check:
    ``SPIN_BONES`` left out), over the model's rest rotations. Both builds run it: this script's ``write`` and
    astral_seraph.py's ``main``."""
    return euler_local.check(data, _rests(), NAME, SPIN_BONES, rig().bones)


def write(names=None):
    """Exports the animation file only (no texture painting): the quick loop while posing."""
    data = tl.export_anims(clips(), tl.asset_paths(NAME)["anim"], NAME)
    halo_check(data["animations"])
    data = data
    euler_check(data)
    return data


def sheets(names=None, views=("front", "3/4", "side")):
    """Renders the key-frame sheet of each clip (preview/clips/), stage parts per its stage."""
    from animkit import sheet
    if not RETIMES:
        clips()
    out = []
    for n, (stage, keys) in SHEETS.items():
        if names and n not in names:
            continue
        keys = sheet.parse_keys(keys)
        if n in RETIMES:   # an attack clip's keys are server ticks; the clip shows them lead ticks earlier
            keys = [(RETIMES[n].clip_tick(k), f"{lab} (s{k:g})") for k, lab in keys]
        frame = (130, 120) if n == "death" else (110, 96)
        center = (0, 22) if n == "death" else None
        out.append(sheet.sheet(FAMILY, NAME, n, keys, stage=stage, views=views, scale=2.6, frame=frame, center=center))
    return out


if __name__ == "__main__":
    import sys
    write()
    for p in sheets(sys.argv[1:] or None):
        print(p)
