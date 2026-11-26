"""Frost Titan animation set (boss overhaul 2.0), authored to the gameplay timings of titans/FrostTitan.java, read
from its timings file (tools/art/timings/frost_titan.json; docs/bosses2/FROST-PILOT-NOTES.md, "Animations", explains
the workflow).

Attack keys are written in server ticks (``K``/``T``: tick 0 = the attack's first tick, impact = windup ticks), as the
timing table reads; ``attack_clip`` checks those windows against Java's and bakes the clip ``lead`` ticks earlier
(animkit.clip.Retime), since GeckoLib shows an attack clip that late, so on screen every impact lands on the server's
impact tick. Every attack clip runs exactly its attack's ticks, starts and ends on the base pose of the lowest stage it
runs in (``POSE``: rest for stage 1, the stage-2 or stage-3 posture for an attack that only runs from there), and the
impact frame is the hardest pose of the clip. Legs go through animkit.rig.Legs, so the feet stay planted (or step where
a key says); fists that must touch something are solved with animkit.rig.reach.

Base loops start on their stage's base pose (``POSE``), so a stage change's clip can end exactly where the new idle
begins. Scene clips (their lengths and beats from the timings file too): intro (120 ticks, risen by tick 40 for the
veterans' 40-tick intro), phase2/phase3 (70), death (140, held), stagger (50). They are not retimed: Java times what
it does around them to the clip (CelestialBoss.sceneTickOf).
"""
import math

import numpy as np

import geo_preview as gp
import stage_preview as sp
import titanlib as tl
from titanlib import Clip, Retime, Track, ease, env, shake
from anim_helpers import TAU
from animkit import rig as rk
from animkit import timings
from animkit.family import Family
from animkit.rig import tk

NAME = "frost_titan"
FAMILY = Family.of(gp, sp, tl)
# Java's timings (tools/art/timings/frost_titan.json, exported from FrostTitan and checked by TimingsTests).
TIMINGS = timings.load(NAME)

SIDES = ((-1, "right"), (1, "left"))
_RIG = {}

# The grasp's hand (model pixels): the victim is pinned there in game (FrostTitan.GRASP_GRIP, exported as a point).
GRASP_GRIP = TIMINGS.point("grasp_grip")

# anim_check's bone groups for this model (python tools/art/animkit/check.py frost_titan --stage N).
CHECK = {
    "groups": {
        "trunk": ("body", "chest", "neck", "head", "jaw", "beard", "stage2_crown", "stage3_glacier", "stage3_core"),
        "r_arm": ("right_arm", "right_forearm", "stage2_right_pauldron", "stage3_right_claws"),
        "l_arm": ("left_arm", "left_forearm", "stage2_left_pauldron", "stage3_left_claws"),
        "r_leg": ("right_leg", "right_shin", "right_foot"),
        "l_leg": ("left_leg", "left_shin", "left_foot"),
    },
    "pairs": [("r_arm", "trunk"), ("l_arm", "trunk"), ("r_arm", "l_arm"), ("r_leg", "l_leg"),
              ("r_arm", "r_leg"), ("l_arm", "l_leg"), ("r_arm", "l_leg"), ("l_arm", "r_leg")],
    "feet": {"right": "right_foot", "left": "left_foot"},
}


def rig():
    if "rig" not in _RIG:
        from frost_titan import build_model
        _RIG["rig"] = rk.Rig(build_model(), gp)
        _RIG["legs"] = rk.Legs(_RIG["rig"])
    return _RIG["rig"]


class _StageLegs:
    """The legs' IK, with an attack clip's stage pose added to the pelvis, the stance and the knees (``attack_clip``)."""

    def __init__(self, legs):
        self.legs = legs

    def apply(self, c, hip=None, body_rot=None, feet=None, knee_out=None, hinge_follow=0.5):
        p = getattr(c, "stage", 0)
        if not p:
            return self.legs.apply(c, hip, body_rot, feet, knee_out, hinge_follow)
        b, w = POSE[p], c.stage_w
        zero = lambda t: (0.0, 0.0, 0.0)
        hip0, body0 = hip or zero, body_rot or zero
        feet0, knee0 = feet or (lambda t: {}), knee_out or (lambda t: 0.0)
        st = stance(b["fx"], b["fz"])

        def feet_s(t):
            f, k = dict(feet0(t)), w(t)
            for side in ("right", "left"):
                a_off, eul = f.get(side, ((0, 0, 0), (0, 0, 0)))
                f[side] = (tuple(np.asarray(a_off, float) + np.asarray(st[side][0], float) * k), eul)
            return f
        return self.legs.apply(c, lambda t: np.asarray(hip0(t), float) + np.asarray(b["hip"], float) * w(t),
                               lambda t: np.asarray(body0(t), float) + np.asarray(b["body"], float) * w(t),
                               feet_s, lambda t: knee0(t) + b["knee"] * w(t), hinge_follow)


def legs():
    rig()
    return _StageLegs(_RIG["legs"])


# ------------------------------------------------------------------------------------------------ attack clips

# The last ticks before an attack's (first) impact keep their spacing when the clip is baked earlier by the lead; the
# opening before them is squeezed instead (Retime's anchor).
OPENING = 8
# Retime of every attack clip by its name, for the sheets (their ticks are server ticks).
RETIMES = {}


def attack_clip(attack_id, windup, active, recovery, ends=None):
    """The clip of an attack, made to Java's timings: written in server ticks for these windows (a changed timing in
    Java fails here: retime the clip by eye), as long as the attack, baked ``lead`` ticks earlier (Retime: the impact
    and everything after it on their server tick, the opening squeezed). An attack that runs only from stage 2 or 3
    starts and ends on that stage's base pose: ``ends`` = (tick its pose has faded out by, tick it fades back in from);
    keep IK solves between them."""
    a = TIMINGS.attack(attack_id)
    assert a.windows() == (windup, active, recovery), (
        f"{attack_id}: the clip is authored for {windup}+{active}+{recovery}, Java has "
        f"{a.windup}+{a.active}+{a.recovery}: retime it")
    c = Clip(a.clip, tk(a.duration))
    lead = TIMINGS.lead_attack
    c.retime = Retime(lead, max(lead + 2, a.impact - OPENING))
    RETIMES[a.clip] = c.retime
    c.stage = a.min_stage - 1
    if c.stage:
        assert ends, f"{attack_id} runs from stage {a.min_stage}: give the ticks its stage pose fades out by and back in from"
        c.stage_w = stage_weight(ends[0], ends[1], a.duration)
        stage_base(c)
    else:
        assert not ends, f"{attack_id} runs in stage 1: it starts and ends at rest"
    return c


def beat(clip, name, authored):
    """A beat of a clip from Java's timings (several impacts, a throw, the death's cracks), checked against the ticks the
    clip is authored to: a beat moved in Java fails here instead of drifting off the clip."""
    got = TIMINGS.beat(clip, name)
    assert got == list(authored), f"{clip} {name}: the clip is authored for {list(authored)}, Java has {got}: retime it"
    return got


def stage_weight(t_in, t_out, end):
    """Weight of the stage pose: 1 at the start, eased to 0 by tick t_in, 0 until t_out, eased back to 1 at the clip's
    end (and on through the hold the retime adds)."""
    def w(t):
        k = t / 0.05
        if k <= t_in:
            return 1 - ease("io", k / t_in)
        if k < t_out:
            return 0.0
        return ease("io", (k - t_out) / (end - t_out))
    return w


def stage_base(c):
    """The clip's stage pose on the trunk, head and arms, weighted (the legs get theirs through ``legs()``)."""
    b, w = POSE[c.stage], c.stage_w
    for bone in ("chest", "neck", "jaw"):
        c.f(bone, "rotation", lambda t, v=np.asarray(b[bone], float): v * w(t))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, v=np.asarray(M(b["arm"], s)): v * w(t))
        c.f(f"{nm}_forearm", "rotation", lambda t, v=np.asarray(b["fore"], float): v * w(t))
        c.f(f"{nm}_arm", "position", lambda t, v=np.asarray(MP(b["armpos"], s)): v * w(t))


# ------------------------------------------------------------------------------------------------ helpers

def K(*keys):
    """Tick keys -> clip keys: (tick, value[, ease])."""
    return [(tk(k[0]), k[1]) + tuple(k[2:]) for k in keys]


def T(*keys):
    """A track over tick keys (called with seconds)."""
    return Track(K(*keys))


def M(v, s):
    """A value authored for the right side (s = -1), mirrored for the left (s = 1)."""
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


def drag(c, bone, srcs, lag=0.12, clamp=24.0, loop=False, axes=(1.0, 1.0, 1.0)):
    """Overlapping action: ``bone`` turns against how its sources moved over the last ``lag`` seconds (a beard, an
    icicle fringe). srcs: [(bone, gain)]."""
    L = c.length
    ax = np.asarray(axes, float)

    def f(t):
        t0 = (t - lag) % L if loop else max(0.0, t - lag)
        acc = np.zeros(3)
        for sb, g in srcs:
            a, b = c.eval(sb, "rotation", t0), c.eval(sb, "rotation", t)
            if a is not None:
                acc += g * (a - b)
        fade = 1.0 if loop else min(1.0, max(0.0, (L - t) / 0.2))   # settled on the last frame (rest pose)
        return np.clip(acc * ax, -clamp, clamp) * fade
    c.f(bone, "rotation", f)


def secondary(c, loop=False):
    """Beard and stage-2 icicle fringe follow the motion."""
    drag(c, "beard", [("neck", 1.0), ("chest", 0.7), ("body", 0.4)], lag=0.12, loop=loop, axes=(1, 0.3, 1))
    for _, nm in SIDES:
        drag(c, f"stage2_{nm}_pauldron", [(f"{nm}_arm", 0.35), ("chest", 0.3)], lag=0.1, clamp=18, loop=loop,
             axes=(1, 0, 1))


def fist(s, where="bottom"):
    """Bind-space points of a fist: its underside, its knuckles (front), its grip."""
    return {"bottom": (18.5 * s, 12.5, -1.0), "front": (18.5 * s, 17.0, -7.0), "grip": (18.5 * s, 15.0, -5.0)}[where]


def solve(c, t_tick, s, target, guess, where="bottom", strict=None, **kw):
    """Arm/forearm rotation that puts that side's fist point on ``target`` at that tick (other bones as keyed). A
    contact the gameplay depends on passes ``strict`` (units): missing it by more fails the build; a looser contact (a
    fist on the ground) only warns past a unit."""
    nm = "right" if s < 0 else "left"
    if getattr(c, "stage", 0):
        assert c.stage_w(tk(t_tick)) == 0, f"{c.name} t{t_tick}: solve where the stage pose has faded out"
    r = rk.reach(rig(), c, tk(t_tick), f"{nm}_arm", f"{nm}_forearm", fist(s, where), target, M(guess[:3], s) + (guess[3],),
                 **kw)
    if strict is not None:
        assert r.err <= strict, f"{c.name} t{t_tick}: the {nm} fist cannot reach its target, misses by {r.err:.2f}"
    elif r.err > 1.0:
        print(f"  ! {c.name} t{t_tick} {nm} fist misses its target by {r.err:.1f}")
    return r


def stance(fx=0.0, fz=(0.0, 0.0)):
    """Feet set apart by fx each, right foot fz[0] and left foot fz[1] along z (+ back)."""
    return {"right": ((-fx, 0.0, fz[0]), (0, 0, 0)), "left": ((fx, 0.0, fz[1]), (0, 0, 0))}


def feet_track(*keys):
    """Feet keyed over ticks: (tick, (fx, rz, lz)[, ease]) -> feet(t)."""
    tr = T(*keys)

    def f(t):
        fx, rz, lz = tr(t)
        return stance(fx, (rz, lz))
    return f


def v3(f):
    return lambda t: np.asarray(f(t), float)


# ------------------------------------------------------------------------------------------------ base poses

# The stage postures the loops start from and the stage-change clips end in.
POSE = {
    0: dict(hip=(0, 0, 0), body=(0, 0, 0), chest=(0, 0, 0), neck=(0, 0, 0), jaw=(0, 0, 0), arm=(0, 0, 0), fore=(0, 0, 0),
            armpos=(0, 0, 0), fx=0.0, fz=(0.0, 0.0), knee=0.0),
    1: dict(hip=(0, -2.2, 0), body=(3, 0, 0), chest=(7, 0, 0), neck=(-9, 0, 0), jaw=(5, 0, 0), arm=(-12, 0, 10),
            fore=(-24, 0, 0), armpos=(0, 0.6, 0), fx=1.6, fz=(1.2, -1.2), knee=6.0),
    2: dict(hip=(0, -5.0, -0.6), body=(7, 0, 0), chest=(14, 0, 0), neck=(-20, 0, 0), jaw=(15, 0, 0), arm=(-26, 0, 19),
            fore=(-38, 0, 0), armpos=(0, 1.2, 0), fx=3.2, fz=(2.6, -3.2), knee=13.0),
}


def base_tracks(c, p, extra=None):
    """Writes stage ``p``'s base posture as constant tracks (loops add their motion on top)."""
    b = POSE[p]
    c.f("chest", "rotation", lambda t: b["chest"])
    c.f("neck", "rotation", lambda t: b["neck"])
    c.f("jaw", "rotation", lambda t: b["jaw"])
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M(b["arm"], s))
        c.f(f"{nm}_forearm", "rotation", lambda t: b["fore"])
        c.f(f"{nm}_arm", "position", lambda t, s=s: MP(b["armpos"], s))


# ------------------------------------------------------------------------------------------------ idles

def anim_idle_p(p):
    """Stand loops. Stage 1: calm and heavy, slow breath, a slow look round. Stage 2: tense, knees bent, fists
    working, weight shifting, faster breath. Stage 3: crouched forward, wide, claws out, panting, snarling."""
    name = ["idle", "idle_p2", "idle_p3"][p]
    Tl = [3.6, 2.4, 1.6][p]
    c = Clip(name, Tl, loop=True)
    b = POSE[p]
    w = lambda t, h=1, ph=0.0: math.sin(TAU * h * t / Tl + ph)
    breath = lambda t: w(t)                                  # 0 at t = 0
    bob = [0.35, 0.55, 0.9][p]
    sway = [0.0, 0.7, 0.5][p]

    def hip(t):
        return (b["hip"][0] + sway * w(t, 1),
                b["hip"][1] - bob * (1 - math.cos(TAU * t / Tl)) / 2 - (0.25 * (1 - math.cos(2 * TAU * t / Tl)) / 2 if p == 2 else 0),
                b["hip"][2])

    def body(t):
        return (b["body"][0] + [0.5, 0.8, 1.2][p] * breath(t), [0.0, 2.0, 1.5][p] * w(t, 1, 0.5), -[0.0, 1.2, 1.0][p] * w(t, 1))
    legs().apply(c, hip=hip, body_rot=body, feet=lambda t: stance(b["fx"], b["fz"]), knee_out=lambda t: b["knee"])
    ch = [(-1.6, 0.8), (-2.2, 1.6), (-3.2, 2.2)][p]
    c.f("chest", "rotation", lambda t: (b["chest"][0] + ch[0] * breath(t), ch[1] * w(t, 1, 1.0), 0))
    c.f("chest", "position", lambda t: (0, [0.35, 0.45, 0.6][p] * breath(t), 0))
    # the head: stage 1 looks round slowly, stage 2 scans, stage 3 jerks and trembles
    if p == 0:
        c.f("neck", "rotation", lambda t: (1.3 * w(t, 1, 0.9) - 1.3 * math.sin(0.9), 5.0 * w(t, 1), 0.8 * w(t, 2)))
    elif p == 1:
        c.f("neck", "rotation", lambda t: (b["neck"][0] + 1.8 * w(t, 2), 7.0 * w(t, 1) + 1.5 * w(t, 3), 1.2 * w(t, 2)))
    else:
        c.f("neck", "rotation", lambda t: (b["neck"][0] + 2.5 * w(t, 2) + 0.8 * w(t, 7),
                                           6.0 * w(t, 1) + 2.0 * w(t, 4) + 0.6 * w(t, 9), 1.5 * w(t, 2) + 0.5 * w(t, 6)))
    jaw = [(1.5, 1.5), (5, 2.0), (15, 6.0)][p]
    c.f("jaw", "rotation", lambda t: (jaw[0] + jaw[1] * (w(t, 1, -0.4) - math.sin(-0.4))
                                      + (1.2 * w(t, 8) if p == 2 else 0), 0, 0))
    for s, nm in SIDES:
        ph = 0.2 if s < 0 else 0.6
        a = [2.0, 3.0, 4.0][p]
        c.f(f"{nm}_arm", "rotation", lambda t, s=s, ph=ph: M((b["arm"][0] + a * (w(t, 1, ph) - math.sin(ph)), 0,
                                                              b["arm"][2] + [1.6, 2.0, 3.0][p] * w(t, 1)), s))
        c.f(f"{nm}_arm", "position", lambda t, s=s: MP((0, b["armpos"][1] + [0.25, 0.5, 1.0][p] * breath(t), 0), s))
        # fists: stage 2 works them (two clenches a loop), stage 3 flexes the claws
        fa = [2.5, 6.0, 7.0][p]
        hh = [1, 2, 2][p]
        c.f(f"{nm}_forearm", "rotation", lambda t, ph=ph: (b["fore"][0] - fa * (w(t, hh, ph) - math.sin(ph)), 0, 0))
    secondary(c, loop=True)
    return c


# ------------------------------------------------------------------------------------------------ walks

def anim_walk_p(p):
    """Walk loops, feet on IK paths: planted through the stance (sliding back at the boss's ground speed), lifted
    through the swing. Stage 1: heavy stomp. Stage 2: heavier, lower, a shudder through it at every step. Stage 3:
    crouched, longer and quicker strides, arms wide and forward, the head thrust out."""
    name = ["walk", "walk_p2", "walk_p3"][p]
    Tl = [1.2, 1.3, 1.15][p]
    half = [10.0, 10.5, 11.5][p]            # foot travel each side of the hip (model units)
    lift = [3.2, 3.0, 3.8][p]
    base = [-3.8, -4.8, -6.6][p]
    bobA = [2.0, 2.6, 2.2][p]
    duty = 0.62
    b = POSE[p]
    c = Clip(name, Tl, loop=True)
    ph = lambda t: (t / Tl) % 1.0

    def foot(f):
        """Ankle z and lift for a foot at cycle phase f (0 = heel strike in front)."""
        if f < duty:                       # stance: slides back from front to back at constant speed
            z = -half + 2 * half * f / duty
            return z, 0.0, 0.0
        g = (f - duty) / (1 - duty)        # swing: back to front, lifted
        e = g * g * (3 - 2 * g)
        z = half - 2 * half * e
        y = lift * math.sin(math.pi * g) ** 0.8
        pitch = 18 * math.sin(math.pi * min(1, g * 1.6)) * (1 - g) - 10 * math.sin(math.pi * g) * g   # toe-off, toe-up
        return z, y, pitch

    def feet(t):
        out = {}
        for s, nm, off in ((-1, "right", 0.0), (1, "left", 0.5)):
            z, y, pt = foot((ph(t) + off) % 1.0)
            out[nm] = ((-b["fx"] * 0.6 if s < 0 else b["fx"] * 0.6, y, z), (pt, 0, 0))
        return out

    strike = lambda t: 0.5 + 0.5 * math.cos(4 * math.pi * (ph(t) - 0.07))      # 1 just after each heel strike
    shud = lambda t: math.sin(math.pi * min(1.0, ((2 * ph(t)) % 1.0) / 0.22)) * (((2 * ph(t)) % 1.0) < 0.22)

    def hip(t):
        sw = [0.9, 1.1, 1.3][p]
        return (-sw * math.sin(TAU * (ph(t) - 0.05)), base - bobA * strike(t) - [0, 0.6, 0.4][p] * shud(t),
                b["hip"][2])

    def body(t):
        return (b["body"][0] + 2 * strike(t), -[6, 7, 9][p] * math.sin(TAU * (ph(t) - 0.55)),
                [3.5, 4, 4.5][p] * math.sin(TAU * (ph(t) - 0.05)))
    legs().apply(c, hip=hip, body_rot=body, feet=feet, knee_out=lambda t: b["knee"] * 0.7)
    lean = [4, 9, 17][p]
    c.f("chest", "rotation", lambda t: (lean + 2.5 * strike(t) + [1.0, 2.0, 1.5][p] * shud(t),
                                        [8, 10, 12][p] * math.sin(TAU * (ph(t) - 0.55)),
                                        -2.0 * math.sin(TAU * (ph(t) - 0.05))))
    c.f("neck", "rotation", lambda t: (-[3, 9, 20][p] - 2.5 * strike(t), -4 * math.sin(TAU * (ph(t) - 0.55)),
                                       2.0 * math.sin(TAU * (ph(t) - 0.05))))
    c.f("jaw", "rotation", lambda t: ([2, 6, 16][p] + 2 * strike(t), 0, 0))
    swing = [20, 24, 26][p]
    out = [3, 9, 20][p]
    fwd = [0, -8, -22][p]
    for s, nm in SIDES:
        off = 0.0 if s < 0 else 0.5
        c.f(f"{nm}_arm", "rotation", lambda t, s=s, off=off: M(
            (fwd - swing * math.sin(TAU * (ph(t) + off - 0.05)), 0,
             out + 2.5 * math.sin(TAU * (ph(t) + off)) ** 2 + [0, 1, 3][p] * shud(t)), s))
        c.f(f"{nm}_forearm", "rotation", lambda t, off=off: (
            [-10, -24, -38][p] - 10 * max(0.0, -math.sin(TAU * (ph(t) + off - 0.15))), 0, 0))
        c.f(f"{nm}_arm", "position", lambda t, s=s: MP((0, b["armpos"][1] - 0.4 * strike(t), 0), s))
    secondary(c, loop=True)
    return c


# ------------------------------------------------------------------------------------------------ attacks

def shrug(c):
    """Raised arms lift their shoulders out of the trunk: the pauldron sits above the shoulder pivot, so an arm raised
    past about 60 degrees would swing it into the head and the crown. The arm bone moves out and up with the raise."""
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
            return (s * 3.5 * k, 2.0 * k, 0.0)
        c.f(f"{nm}_arm", "position", f)


def finish(c, loop=False):
    shrug(c)
    secondary(c, loop)
    return c


def anim_slam():
    """slam 18+4+16 = 38: both fists overhead (13-16), down at 18, in the ground through the recovery, up 31-38."""
    c = attack_clip("slam", 18, 4, 16)
    hipT = T((0, (0, 0, 0)), (4, (0, -1.6, 0.4)), (13, (0, -0.2, 1.4)), (16, (0, -0.4, 1.5)),
             (18, (0, -6.4, -1.0), "in3"), (20, (0, -7.4, -1.2), "out"), (30, (0, -6.4, -1.0)), (38, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (13, (-5, 0, 0)), (16, (-6, 0, 0)), (18, (9, 0, 0), "in3"), (20, (10, 0, 0)),
              (30, (8, 0, 0)), (38, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 18, 19, 21, 25, 0.5, 23), 0)), body_rot=v3(bodyT),
                 knee_out=lambda t: 9 * env(t, tk(14), tk(18), tk(30), tk(38)))
    c.rot("chest", K((0, (0, 0, 0)), (4, (4, 0, 0)), (13, (-17, 0, 0)), (16, (-19, 0, 0)), (18, (24, 0, 0), "in3"),
                     (20, (28, 0, 0), "out"), (26, (25, 0, 0)), (31, (23, 0, 0)), (38, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 18, 18.5, 21, 26, 1.8, 24), tremor(t, 18, 18.5, 21, 26, 0.8, 21, 3), 0))
    c.rot("neck", K((0, (0, 0, 0)), (13, (-12, 0, 0)), (16, (-13, 0, 0)), (18, (-32, 0, 0), "in3"), (22, (-30, 0, 0)),
                    (31, (-28, 0, 0)), (38, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (13, (10, 0, 0)), (16, (8, 0, 0)), (18, (30, 0, 0), "in3"), (24, (22, 0, 0)),
                   (31, (14, 0, 0)), (38, (0, 0, 0))))
    over = (-168, 0, 16, -36)
    hits = {s: solve(c, 18, s, MP((-5.5, 0.4, -31.0), s), (-70, 0, -8, -12)) for s, _ in SIDES}
    for s, nm in SIDES:
        h = hits[s]
        c.rot(f"{nm}_arm", K((0, (0, 0, 0)), (4, M((12, 0, 6), s)), (13, M(over[:3], s)), (16, M((-172, 0, 18), s)),
                             (18, tuple(h.arm), "in3"), (31, tuple(h.arm)), (38, (0, 0, 0))))
        c.rot(f"{nm}_forearm", K((0, (0, 0, 0)), (4, (-8, 0, 0)), (13, (over[3], 0, 0)), (16, (-40, 0, 0)),
                                 (18, tuple(h.fore), "in3"), (31, tuple(h.fore)), (38, (0, 0, 0))))
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: (tremor(t, 18, 18.5, 20, 24, 1.5, 26, s), 0, 0))
        c.pos(f"{nm}_arm", K((0, (0, 0, 0)), (13, (0, 1.8, 0)), (16, (0, 2.0, 0)), (18, (0, 0, 0), "in3"), (38, (0, 0, 0))))
    return finish(c)


def anim_slam_triple():
    """slam_triple 16+30+18 = 64: right fist down at 16, left (a reach further, the outer ring) at 29, both at 42."""
    c = attack_clip("slam_triple", 16, 30, 18, ends=(12, 56))
    beat("attack.slam_triple", "impacts", (16, 29, 42))
    hipT = T((0, (0, 0, 0)), (12, (0.8, -1.0, 1.0)), (16, (-1.2, -7.0, -1.8), "in3"), (19, (-1.2, -7.4, -1.8), "out"),
             (26, (1.0, -2.6, 0.2)), (29, (1.6, -7.6, -3.6), "in3"), (32, (1.4, -7.8, -3.6), "out"),
             (39, (0, -2.0, 0.8)), (42, (0, -9.6, -2.4), "in3"), (45, (0, -10.2, -2.6), "out"), (56, (0, -8.2, -2.0)),
             (64, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (12, (-4, 10, 0)), (16, (8, -10, 0), "in3"), (26, (-3, -10, 0)), (29, (10, 10, 0), "in3"),
              (39, (-5, 0, 0)), (42, (10, 0, 0), "in3"), (45, (11, 0, 0)), (56, (8, 0, 0)), (64, (0, 0, 0)))
    feet = feet_track((0, (0, 0, 0)), (20, (0, 0, 0)), (25, (0.6, 0, -6.0)), (34, (0.6, 0, -6.0)), (38, (0.8, 0, 0)),
                      (64, (0, 0, 0)))
    base_feet = feet

    def feet_fn(t):
        f = base_feet(t)
        # the left foot lifts as it steps out (20-25) and back (34-38)
        y = 3.0 * math.sin(math.pi * min(1, max(0, (t / 0.05 - 20) / 5))) + 2.5 * math.sin(math.pi * min(1, max(0, (t / 0.05 - 34) / 4)))
        lz = f["left"][0]
        f["left"] = ((lz[0], y, lz[2]), (0, 0, 0))
        return f
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 16, 17, 18, 21, 0.4, 23) + tremor(t, 29, 30, 31, 34, 0.4, 23)
                                                + tremor(t, 42, 43, 45, 50, 0.6, 23), 0)),
                 body_rot=v3(bodyT), feet=feet_fn, knee_out=lambda t: 8 * env(t, tk(10), tk(16), tk(54), tk(64)))
    c.rot("chest", K((0, (0, 0, 0)), (12, (-12, 24, 4)), (16, (22, -22, -4), "in3"), (19, (24, -22, -4)),
                     (26, (-10, -26, -4)), (29, (24, 24, 4), "in3"), (32, (26, 22, 4)), (39, (-16, 0, 0)),
                     (42, (24, 0, 0), "in3"), (45, (28, 0, 0), "out"), (52, (26, 0, 0)), (56, (23, 0, 0)), (64, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 16, 16.5, 18, 22, 1.4, 24) + tremor(t, 29, 29.5, 31, 35, 1.4, 24)
                                        + tremor(t, 42, 42.5, 45, 50, 2.0, 24), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (12, (-10, -10, 0)), (16, (-22, 10, 0), "in3"), (26, (-8, 10, 0)),
                    (29, (-24, -10, 0), "in3"), (39, (-12, 0, 0)), (42, (-26, 0, 0), "in3"), (56, (-22, 0, 0)),
                    (64, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (12, (8, 0, 0)), (16, (24, 0, 0), "in3"), (26, (10, 0, 0)), (29, (26, 0, 0), "in3"),
                   (39, (12, 0, 0)), (42, (34, 0, 0), "in3"), (52, (22, 0, 0)), (64, (0, 0, 0))))
    r16 = solve(c, 16, -1, (-11.0, 0.4, -32.0), (-70, 0, -4, -12))
    l29 = solve(c, 29, 1, (12.0, 0.4, -38.0), (-80, 0, -4, -6))
    b42 = {s: solve(c, 42, s, MP((-5.5, 0.4, -31.0), s), (-70, 0, -8, -12)) for s, _ in SIDES}
    rr = b42[-1]
    c.rot("right_arm", K((0, (0, 0, 0)), (12, (-166, 0, -6)), (16, tuple(r16.arm), "in3"), (19, tuple(r16.arm)),
                         (26, (-60, 0, 12)), (29, (-30, 0, 18)), (32, (-40, 0, 14)), (39, (-170, 0, 16)),
                         (42, tuple(rr.arm), "in3"), (56, tuple(rr.arm)), (64, (0, 0, 0))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (12, (-30, 0, 0)), (16, tuple(r16.fore), "in3"), (19, tuple(r16.fore)),
                             (26, (-40, 0, 0)), (29, (-30, 0, 0)), (39, (-36, 0, 0)), (42, tuple(rr.fore), "in3"),
                             (56, tuple(rr.fore)), (64, (0, 0, 0))))
    ll = b42[1]
    c.rot("left_arm", K((0, (0, 0, 0)), (12, M((-34, 0, 12), 1)), (16, M((-44, 0, 16), 1)), (19, M((-60, 0, 10), 1)),
                        (26, M((-166, 0, -6), 1)), (29, tuple(l29.arm), "in3"), (32, tuple(l29.arm)),
                        (39, M((-170, 0, 16), 1)), (42, tuple(ll.arm), "in3"), (56, tuple(ll.arm)), (64, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (12, (-28, 0, 0)), (19, (-30, 0, 0)), (26, (-30, 0, 0)),
                            (29, tuple(l29.fore), "in3"), (32, tuple(l29.fore)), (39, (-36, 0, 0)),
                            (42, tuple(ll.fore), "in3"), (56, tuple(ll.fore)), (64, (0, 0, 0))))
    for s, nm in SIDES:
        c.pos(f"{nm}_arm", K((0, (0, 0, 0)), (12, (0, 1.6 if s < 0 else 0.4, 0)), (16, (0, 0, 0), "in3"),
                             (26, (0, 1.6 if s > 0 else 0.3, 0)), (29, (0, 0, 0), "in3"), (39, (0, 2.0, 0)),
                             (42, (0, 0, 0), "in3"), (64, (0, 0, 0))))
    return finish(c)


def anim_ice_spikes():
    """ice_spikes 14+24+14 = 52: winds the right arm back (0-10), drives the fist into the ground ahead at 14, holds
    it there while the spikes race out (to 36), rips it out (36-41) and recovers."""
    c = attack_clip("ice_spikes", 14, 24, 14)
    beat("attack.ice_spikes", "wave_end", (36,))
    hipT = T((0, (0, 0, 0)), (9, (0.6, -2.4, 1.6)), (14, (-1.2, -7.6, -3.4), "in3"), (16, (-1.2, -8.2, -3.6), "out"),
             (36, (-1.4, -8.8, -4.2)), (41, (-0.6, -4.0, -1.5)), (52, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (9, (-3, 14, 0)), (14, (10, -12, 0), "in3"), (36, (12, -12, 0)), (41, (4, -4, 0)),
              (52, (0, 0, 0)))

    def feet(t):
        k = t / 0.05
        lz = rk.step_arc(k, 1, 8, (0, 0, 0), (1.0, 0, -7.0), 3.2)
        if k > 42:
            lz = rk.step_arc(k, 42, 50, (1.0, 0, -7.0), (0, 0, 0), 2.6)
        return {"right": ((0, 0, 0), (0, 0, 0)), "left": (tuple(lz), (0, 0, 0))}
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 14, 15, 16, 19, 0.4, 23), 0)), body_rot=v3(bodyT),
                 feet=feet, knee_out=lambda t: 6 * env(t, tk(8), tk(14), tk(40), tk(50)))
    c.rot("chest", K((0, (0, 0, 0)), (9, (-6, 28, 2)), (14, (26, -24, -4), "in3"), (16, (28, -24, -4), "out"),
                     (36, (31, -22, -4)), (41, (12, -8, 0)), (52, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 14, 14.5, 16, 20, 1.5, 24) + tremor(t, 16, 18, 34, 37, 0.5, 13, 2), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (9, (-6, -14, 0)), (14, (-14, 14, 0), "in3"), (24, (-22, 10, 0)), (36, (-28, 8, 0)),
                    (41, (-10, 2, 0)), (52, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (9, (6, 0, 0)), (14, (26, 0, 0), "in3"), (20, (18, 0, 0)), (36, (16, 0, 0)),
                   (41, (8, 0, 0)), (52, (0, 0, 0))))
    hit = solve(c, 14, -1, (-10.0, -1.2, -33.0), (-72, 0, -6, -10))
    hold = solve(c, 36, -1, (-10.0, -1.2, -34.0), tuple(hit.arm) + (hit.fore[0],))
    c.rot("right_arm", K((0, (0, 0, 0)), (9, (56, 0, 24)), (11, (10, 0, 22)), (14, tuple(hit.arm), "in3"),
                         (36, tuple(hold.arm)), (40, (-96, 0, 14), "out"), (52, (0, 0, 0))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (9, (-44, 0, 0)), (11, (-30, 0, 0)), (14, tuple(hit.fore), "in3"),
                             (36, tuple(hold.fore)), (40, (-62, 0, 0), "out"), (52, (0, 0, 0))))
    c.f("right_arm", "rotation", lambda t: (tremor(t, 14, 15, 34, 36, 1.2, 17), tremor(t, 14, 15, 34, 36, 0.8, 13, 2), 0))
    c.rot("left_arm", K((0, (0, 0, 0)), (9, M((-46, 0, 10), 1)), (14, M((34, 0, 34), 1), "in3"), (36, M((30, 0, 32), 1)),
                        (41, M((10, 0, 14), 1)), (52, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (9, (-36, 0, 0)), (14, (-18, 0, 0)), (36, (-20, 0, 0)), (52, (0, 0, 0))))
    c.pos("right_arm", K((0, (0, 0, 0)), (9, (0, 1.2, 0)), (14, (0, -0.6, 0), "in3"), (36, (0, -0.8, 0)), (52, (0, 0, 0))))
    return finish(c)


def anim_frost_breath():
    """frost_breath 12+36+16 = 64: rears back and draws breath (0-11), thrusts the head forward and opens at 12,
    holds the breath steady in its one direction (12-47), closes, shakes it off and recovers."""
    c = attack_clip("frost_breath", 12, 36, 16)
    beat("attack.frost_breath", "breath_end", (47,))
    hipT = T((0, (0, 0, 0)), (10, (0, -0.8, 1.8)), (12, (0, -3.2, -2.0), "snap"), (47, (0, -3.8, -2.4)),
             (53, (0, -1.4, -0.6)), (64, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (10, (-5, 0, 0)), (12, (3, 0, 0), "snap"), (47, (4, 0, 0)), (64, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 13, 16, 44, 47, 0.25, 15), 0)), body_rot=v3(bodyT),
                 knee_out=lambda t: 7 * env(t, tk(10), tk(13), tk(48), tk(58)))
    c.rot("chest", K((0, (0, 0, 0)), (10, (-22, 0, 0)), (12, (12, 0, 0), "snap"), (30, (13, 0, 0)), (47, (14, 0, 0)),
                     (53, (2, 0, 0)), (64, (0, 0, 0))))
    c.pos("chest", K((0, (0, 0, 0)), (10, (0, 0.8, 0.4)), (12, (0, -0.2, 0), "snap"), (47, (0, -0.2, 0)), (64, (0, 0, 0))))
    c.rot("neck", K((0, (0, 0, 0)), (10, (-24, 0, 0)), (12, (-8, 0, 0), "snap"), (47, (-7, 0, 0)), (50, (-12, -8, 0)),
                    (53, (-8, 8, 0)), (56, (-5, -4, 0)), (64, (0, 0, 0))))
    c.pos("neck", K((0, (0, 0, 0)), (10, (0, 0.6, 1.2)), (12, (0, -0.2, -3.4), "snap"), (47, (0, -0.2, -3.6)),
                    (53, (0, 0, 0)), (64, (0, 0, 0))))
    c.f("neck", "rotation", lambda t: (tremor(t, 12, 14, 45, 47, 0.8, 11, 1), tremor(t, 12, 14, 45, 47, 0.6, 9, 4), 0))
    c.rot("jaw", K((0, (0, 0, 0)), (8, (2, 0, 0)), (10, (8, 0, 0)), (12, (40, 0, 0), "snap"), (47, (38, 0, 0)),
                   (51, (6, 0, 0)), (64, (0, 0, 0))))
    c.f("jaw", "rotation", lambda t: (tremor(t, 12, 13, 45, 47, 1.6, 15), 0, 0))
    sym(c, "{}_arm", (0, (0, 0, 0)), (10, (28, 0, 30)), (12, (-28, 0, 36), "snap"), (47, (-30, 0, 36)),
        (53, (-6, 0, 18)), (64, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (10, (-34, 0, 0)), (12, (-56, 0, 0), "snap"), (47, (-58, 0, 0)),
        (53, (-20, 0, 0)), (64, (0, 0, 0)))
    sym(c, "{}_arm", (0, (0, 0, 0)), (10, (0, 1.6, 0.4)), (12, (0, 0.4, 0), "snap"), (47, (0, 0.4, 0)), (64, (0, 0, 0)),
        pos=True)
    return finish(c)


def anim_frozen_grasp():
    """frozen_grasp 18+22+18 = 58: crouches (0-7), skates in (8-17, the entity slides), grabs at 18 with the right
    hand, holds the victim out at chest height, leaning back against its weight, while the entity turns (18-37),
    hurls it forward at 38."""
    c = attack_clip("frozen_grasp", 18, 22, 18)
    grab_t = beat("attack.frozen_grasp", "grab", (18,))[0]
    throw_t = beat("attack.frozen_grasp", "throw", (38,))[0]
    hipT = T((0, (0, 0, 0)), (7, (0, -6.4, 0.6)), (12, (0, -6.0, -1.0)), (16, (0, -5.0, -1.4)), (18, (0, -3.6, 0.4), "out"),
             (34, (0, -3.2, 0.8)), (37, (0, -3.7, 0.2)), (38, (0, -3.0, -1.6), "snap"), (44, (0, -3.4, -1.8)),
             (58, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (7, (12, 6, 0)), (16, (12, -4, 0)), (18, (-2, -10, 0), "out"), (34, (-4, -8, 0)),
              (37, (-4, -3, 0)), (38, (8, -16, 0), "snap"), (44, (10, -14, 0)), (58, (0, 0, 0)))

    def feet(t):
        k = t / 0.05
        r = rk.step_arc(k, 1, 7, (0, 0, 0), (-0.6, 0, 6.0), 2.4)
        if k > 9:
            r = rk.step_arc(k, 9, 13, (-0.6, 0, 6.0), (-0.8, 0, 9.0), 0.0)         # the skating push
        if k > 14:
            r = rk.step_arc(k, 14, 18, (-0.8, 0, 9.0), (-0.6, 0, 3.0), 3.0)        # brings the foot under to plant
        if k > 46:
            r = rk.step_arc(k, 46, 54, (-0.6, 0, 3.0), (0, 0, 0), 2.0)
        lz = rk.step_arc(k, 2, 7, (0, 0, 0), (0.8, 0, -5.0), 2.6)
        if k > 46:
            lz = rk.step_arc(k, 48, 56, (0.8, 0, -5.0), (0, 0, 0), 2.0)
        return {"right": (tuple(r), (0, 0, 0)), "left": (tuple(lz), (0, 0, 0))}
    legs().apply(c, hip=v3(hipT), body_rot=v3(bodyT), feet=feet, knee_out=lambda t: 8 * env(t, tk(3), tk(7), tk(44), tk(54)))
    c.rot("chest", K((0, (0, 0, 0)), (7, (24, 14, 0)), (12, (27, 4, 0)), (16, (20, -10, 0)), (18, (-4, -18, 0), "out"),
                     (34, (-8, -16, 0)), (37, (-9, -10, 0)), (38, (16, -24, 0), "snap"), (44, (20, -22, 0)), (58, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 18, 19, 34, 36, 0.8, 13), tremor(t, 18, 19, 34, 36, 0.6, 11, 3), 0))
    c.rot("neck", K((0, (0, 0, 0)), (7, (-24, 0, 0)), (16, (-22, 6, 0)), (18, (2, 10, 0)), (34, (4, 8, 0)),
                    (38, (-14, 6, 0)), (44, (-12, 4, 0)), (58, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (7, (10, 0, 0)), (16, (14, 0, 0)), (18, (30, 0, 0), "out"), (30, (16, 0, 0)),
                   (37, (10, 0, 0)), (38, (34, 0, 0), "snap"), (46, (10, 0, 0)), (58, (0, 0, 0))))
    # The hand holds still at FrostTitan.GRASP_GRIP from the grab to the throw: the victim is pinned there in game. The
    # IK is solved on every tick of the hold (the chest trembles under it at 13 Hz, too fast for keys 2 ticks apart, and
    # the torso winds up for the throw at the end), so the fist stays on the grip between keys too; a grip out of reach
    # fails the build, and the finished clip is measured on every tick of the hold (grip_check). The arm itself does not
    # tremble: it holds.
    hold = list(range(grab_t, throw_t))
    grip, guess = [], (5, -5, -16, -80)
    for k in hold:
        r = solve(c, k, -1, GRASP_GRIP, guess, where="grip", strict=GRIP_TOL)
        grip.append((k, r))
        guess = tuple(r.arm) + (r.fore[0],)
    c.rot("right_arm", K((0, (0, 0, 0)), (7, (48, 0, 24)), (12, (-20, 0, 16)), (16, (-86, 0, 4)),
                         *[(k, tuple(r.arm), "out" if k == grab_t else "lin") for k, r in grip],
                         (throw_t, (-128, 0, -4), "snap"), (44, (-84, 0, -8)), (58, (0, 0, 0))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (7, (-30, 0, 0)), (12, (-20, 0, 0)), (16, (-8, 0, 0)),
                             *[(k, tuple(r.fore), "out" if k == grab_t else "lin") for k, r in grip],
                             (throw_t, (-4, 0, 0), "snap"), (44, (-12, 0, 0)), (58, (0, 0, 0))))
    c.rot("left_arm", K((0, (0, 0, 0)), (7, M((-52, 0, 12), 1)), (16, M((-30, 0, 18), 1)), (18, M((20, 0, 30), 1), "out"),
                        (34, M((18, 0, 28), 1)), (38, M((40, 0, 26), 1), "snap"), (44, M((26, 0, 20), 1)), (58, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (7, (-34, 0, 0)), (18, (-46, 0, 0)), (34, (-48, 0, 0)), (38, (-20, 0, 0)),
                            (58, (0, 0, 0))))
    finish(c)
    grip_check(c, grab_t, throw_t - 1)
    return c


# How far the grasp's fist may be from FrostTitan.GRASP_GRIP through the hold (model pixels).
GRIP_TOL = 0.6


def grip_check(c, first, last):
    """The grasp's fist (its grip point) on GRASP_GRIP on every tick of the hold, the finished clip measured."""
    worst = max((float(np.linalg.norm(rk.world_point(rig(), c, tk(k), "right_forearm", fist(-1, "grip")) - GRASP_GRIP)), k)
                for k in range(first, last + 1))
    assert worst[0] <= GRIP_TOL, f"{c.name}: the fist leaves GRASP_GRIP by {worst[0]:.2f} at tick {worst[1]}"


def anim_icicle_volley():
    """icicle_volley 12+6+14 = 32: gathers both arms down and back (0-9), flings them up at 12 (the icicles leave
    from head height in front), follows through as they fly (to 18), recovers."""
    c = attack_clip("icicle_volley", 12, 6, 14)
    beat("attack.icicle_volley", "arrive", (17,))
    hipT = T((0, (0, 0, 0)), (9, (0, -5.2, 1.0)), (12, (0, -0.6, -0.8), "snap"), (18, (0, -0.8, -0.6)), (32, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (9, (10, 0, 0)), (12, (-6, 0, 0), "snap"), (18, (-5, 0, 0)), (32, (0, 0, 0)))
    legs().apply(c, hip=v3(hipT), body_rot=v3(bodyT), knee_out=lambda t: 8 * env(t, tk(3), tk(9), tk(12), tk(20)))
    c.rot("chest", K((0, (0, 0, 0)), (9, (20, 0, 0)), (12, (-20, 0, 0), "snap"), (18, (-18, 0, 0)), (32, (0, 0, 0))))
    c.rot("neck", K((0, (0, 0, 0)), (9, (-14, 0, 0)), (12, (-18, 0, 0)), (18, (-16, 0, 0)), (32, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (9, (6, 0, 0)), (12, (30, 0, 0), "snap"), (20, (16, 0, 0)), (32, (0, 0, 0))))
    sym(c, "{}_arm", (0, (0, 0, 0)), (9, (52, 0, 14)), (10, (30, 0, 14)), (12, (-158, 0, -10), "snap"),
        (18, (-166, 0, -12)), (24, (-120, 0, 4)), (32, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (9, (-26, 0, 0)), (12, (-6, 0, 0), "snap"), (18, (-4, 0, 0)), (24, (-14, 0, 0)),
        (32, (0, 0, 0)))
    sym(c, "{}_arm", (0, (0, 0, 0)), (9, (0, -0.4, 0)), (12, (0, 2.0, 0), "snap"), (18, (0, 2.0, 0)), (32, (0, 0, 0)),
        pos=True)
    return finish(c)


def anim_blizzard():
    """blizzard 16+60+20 = 96: crosses its arms and crouches (0-12), throws them up into a V at 16 and calls the
    storm, channels it with circling hands and a slow turning torso (16-75), lowers its arms and recovers."""
    c = attack_clip("blizzard", 16, 60, 20, ends=(12, 75))
    beat("attack.blizzard", "storm_end", (75,))
    chan = lambda t: env(t, tk(16), tk(24), tk(70), tk(76))
    hipT = T((0, (0, 0, 0)), (12, (0, -5.4, 0.4)), (16, (0, -1.4, 0), "snap"), (75, (0, -1.6, 0)), (84, (0, -3.0, 0)),
             (96, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -0.6 * math.sin(TAU * 2 * t) * chan(t), 0)),
                 body_rot=v3(lambda t: (T((0, (0, 0, 0)), (12, (8, 0, 0)), (16, (-4, 0, 0), "snap"), (75, (-4, 0, 0)),
                                          (84, (4, 0, 0)), (96, (0, 0, 0)))(t)
                                        + np.array([0, 9 * math.sin(TAU * (t - tk(16)) / 2.0) * chan(t), 0]))),
                 knee_out=lambda t: 8 * env(t, tk(4), tk(12), tk(78), tk(92)))
    c.rot("chest", K((0, (0, 0, 0)), (12, (20, 0, 0)), (16, (-16, 0, 0), "snap"), (75, (-14, 0, 0)), (84, (10, 0, 0)),
                     (96, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (2 * math.sin(TAU * 2 * t) * chan(t), 22 * math.sin(TAU * (t - tk(16)) / 2.0) * chan(t),
                                        3 * math.sin(TAU * (t - tk(16)) / 1.0) * chan(t)))
    c.rot("neck", K((0, (0, 0, 0)), (12, (12, 0, 0)), (16, (-26, 0, 0), "snap"), (75, (-22, 0, 0)), (84, (-4, 0, 0)),
                    (96, (0, 0, 0))))
    c.f("neck", "rotation", lambda t: (0, -10 * math.sin(TAU * (t - tk(16)) / 2.0) * chan(t), 0))
    c.rot("jaw", K((0, (0, 0, 0)), (12, (4, 0, 0)), (16, (34, 0, 0), "snap"), (24, (24, 0, 0)), (75, (22, 0, 0)),
                   (84, (6, 0, 0)), (96, (0, 0, 0))))
    sym(c, "{}_arm", (0, (0, 0, 0)), (12, (-72, 0, -38)), (16, (-12, 0, 150), "snap"), (75, (-12, 0, 148)),
        (84, (14, 0, 30)), (96, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (12, (-84, 0, 0)), (16, (-16, 0, 0), "snap"), (75, (-22, 0, 0)), (84, (-16, 0, 0)),
        (96, (0, 0, 0)))
    for s, nm in SIDES:
        ph = 0.0 if s < 0 else math.pi
        c.f(f"{nm}_arm", "rotation", lambda t, s=s, ph=ph: M((16 * math.sin(TAU * (t - tk(16)) / 1.0 + ph) * chan(t), 0,
                                                              10 * math.cos(TAU * (t - tk(16)) / 1.0 + ph) * chan(t)), s))
        c.f(f"{nm}_forearm", "rotation", lambda t, ph=ph: (-12 * (0.5 + 0.5 * math.sin(TAU * (t - tk(16)) / 1.0 + ph)) * chan(t), 0, 0))
    sym(c, "{}_arm", (0, (0, 0, 0)), (12, (1.0, 0.4, -0.6)), (16, (-1.6, 3.0, 0), "snap"), (75, (-1.6, 3.0, 0)),
        (84, (0, 0.6, 0)), (96, (0, 0, 0)), pos=True)
    return finish(c)


def anim_glacier_wall():
    """glacier_wall 20+6+18 = 44: spreads and raises both arms (0-14), drops into a wide squat and drives both fists
    into the ground at its sides at 20, then heaves its arms up as the walls rise row by row (20-26), holds them high,
    fists clenched (to 34), recovers."""
    c = attack_clip("glacier_wall", 20, 6, 18, ends=(14, 34))
    beat("attack.glacier_wall", "rows", (20, 22, 24))
    hipT = T((0, (0, 0, 0)), (14, (0, -0.6, 0.6)), (20, (0, -11.6, 0.4), "in3"), (22, (0, -12.2, 0.4), "out"),
             (26, (0, -4.4, 0.2)), (34, (0, -4.0, 0.2)), (44, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (14, (-4, 0, 0)), (20, (6, 0, 0), "in3"), (26, (-4, 0, 0)), (34, (-3, 0, 0)), (44, (0, 0, 0)))
    feet = feet_track((0, (0, 0, 0)), (6, (0, 0, 0)), (11, (3.4, 0, 0)), (36, (3.4, 0, 0)), (42, (0, 0, 0)))

    def feet_fn(t):
        f = feet(t)
        k = t / 0.05
        for nm, a0, b0 in (("right", 6, 11), ("left", 8, 13)):
            o = f[nm][0]
            y = 2.6 * math.sin(math.pi * min(1, max(0, (k - a0) / (b0 - a0))))
            y += 2.0 * math.sin(math.pi * min(1, max(0, (k - 36 - (2 if nm == "left" else 0)) / 5)))
            f[nm] = ((o[0], y, o[2]), (0, 0, 0))
        return f
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 20, 21, 22, 25, 0.5, 23), 0)), body_rot=v3(bodyT),
                 feet=feet_fn, knee_out=lambda t: 20 * env(t, tk(12), tk(20), tk(24), tk(34)) + 6 * env(t, tk(24), tk(26), tk(34), tk(42)))
    c.rot("chest", K((0, (0, 0, 0)), (14, (-14, 0, 0)), (20, (18, 0, 0), "in3"), (22, (20, 0, 0), "out"), (26, (-12, 0, 0)),
                     (34, (-12, 0, 0)), (44, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 20, 20.5, 22, 26, 1.6, 24) + tremor(t, 26, 27, 32, 35, 0.8, 15, 2), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (14, (-12, 0, 0)), (20, (-20, 0, 0), "in3"), (26, (-18, 0, 0)), (34, (-16, 0, 0)),
                    (44, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (14, (10, 0, 0)), (20, (24, 0, 0), "in3"), (26, (38, 0, 0)), (34, (30, 0, 0)),
                   (44, (0, 0, 0))))
    hits = {s: solve(c, 20, s, MP((-28.0, -0.6, -7.0), s), (-30, 0, 30, -10)) for s, _ in SIDES}
    for s, nm in SIDES:
        h = hits[s]
        c.rot(f"{nm}_arm", K((0, (0, 0, 0)), (8, M((0, 0, 96), s)), (14, M((-24, 0, 136), s)), (16, M((-22, 0, 140), s)),
                             (20, tuple(h.arm), "in3"), (22, tuple(h.arm)), (26, M((-112, 0, 4), s), "out"),
                             (34, M((-116, 0, 4), s)), (44, (0, 0, 0))))
        c.rot(f"{nm}_forearm", K((0, (0, 0, 0)), (14, (-10, 0, 0)), (16, (-12, 0, 0)), (20, tuple(h.fore), "in3"),
                                 (22, tuple(h.fore)), (26, (-22, 0, 0), "out"), (34, (-26, 0, 0)), (44, (0, 0, 0))))
        c.pos(f"{nm}_arm", K((0, (0, 0, 0)), (14, MP((-1.4, 2.8, 0), s)), (20, (0, 0, 0), "in3"), (26, MP((-0.8, 2.4, 0), s)),
                             (34, MP((-0.8, 2.4, 0), s)), (44, (0, 0, 0))))
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: (tremor(t, 20, 20.5, 22, 25, 1.4, 26, s) + tremor(t, 26, 27, 32, 35, 1.2, 17, s), 0, 0))
    return finish(c)


def anim_avalanche():
    """avalanche 20+4+18 = 42: raises the right arm to the sky and calls the icicles (0-12; they start falling at
    12), chops the arm down to point along the line as they land at 20, holds, recovers."""
    c = attack_clip("avalanche", 20, 4, 18, ends=(10, 30))
    beat("attack.avalanche", "fall_start", (12,))
    hipT = T((0, (0, 0, 0)), (12, (0.6, -0.4, 1.2)), (20, (-0.6, -5.2, -3.0), "in3"), (22, (-0.6, -5.6, -3.2), "out"),
             (30, (-0.6, -5.0, -2.8)), (42, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (12, (-4, 10, 0)), (20, (8, -10, 0), "in3"), (30, (7, -9, 0)), (42, (0, 0, 0)))

    def feet(t):
        k = t / 0.05
        lz = rk.step_arc(k, 13, 19, (0, 0, 0), (0.8, 0, -6.0), 3.0)
        if k > 32:
            lz = rk.step_arc(k, 32, 40, (0.8, 0, -6.0), (0, 0, 0), 2.4)
        return {"right": ((0, 0, 0), (0, 0, 0)), "left": (tuple(lz), (0, 0, 0))}
    legs().apply(c, hip=v3(hipT), body_rot=v3(bodyT), feet=feet, knee_out=lambda t: 5 * env(t, tk(14), tk(20), tk(30), tk(40)))
    c.rot("chest", K((0, (0, 0, 0)), (12, (-14, 18, 2)), (20, (22, -18, -2), "in3"), (22, (24, -18, -2), "out"),
                     (30, (21, -16, -2)), (42, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 20, 20.5, 22, 25, 1.0, 22), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (12, (-18, -10, 0)), (20, (-18, 10, 0), "in3"), (30, (-16, 8, 0)), (42, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (12, (16, 0, 0)), (20, (26, 0, 0), "in3"), (30, (14, 0, 0)), (42, (0, 0, 0))))
    c.rot("right_arm", K((0, (0, 0, 0)), (10, (-178, 0, 8)), (12, (-182, 0, 8)), (20, (-78, 0, -6), "in3"),
                         (22, (-74, 0, -6), "out"), (30, (-76, 0, -6)), (42, (0, 0, 0))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (10, (-2, 0, 0)), (12, (-10, 0, 0)), (20, (-2, 0, 0), "in3"), (30, (-4, 0, 0)),
                             (42, (0, 0, 0))))
    c.pos("right_arm", K((0, (0, 0, 0)), (10, (0, 2.6, 0)), (12, (0, 2.8, 0)), (20, (0, 0.4, -0.6), "in3"), (42, (0, 0, 0))))
    c.rot("left_arm", K((0, (0, 0, 0)), (12, M((22, 0, 20), 1)), (20, M((40, 0, 26), 1), "in3"), (30, M((36, 0, 24), 1)),
                        (42, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (12, (-30, 0, 0)), (20, (-20, 0, 0)), (42, (0, 0, 0))))
    return finish(c)


def anim_absolute_zero():
    """absolute_zero (ultimate) 20+70+10 = 100: draws its arms in over its core, hunched and trembling harder
    (0-17), bursts open at 20 (the first freeze), channels with arms out over the ground, a pulse at every check
    (40, 60, 80), lets go (90-100). A stagger follows."""
    c = attack_clip("absolute_zero", 20, 70, 10, ends=(17, 90))
    checks = beat("attack.absolute_zero", "checks", (20, 40, 60, 80))
    chan = lambda t: env(t, tk(20), tk(26), tk(86), tk(92))
    kick = lambda t: sum(pulse(t, k) for k in checks[1:])
    hipT = T((0, (0, 0, 0)), (6, (0, 0, 0.4)), (17, (0, -3.6, 0.8)), (20, (0, -6.0, -0.4), "snap"), (90, (0, -6.4, -0.4)),
             (100, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -1.6 * kick(t) + tremor(t, 4, 17, 18, 20, 0.5, 21), 0)),
                 body_rot=v3(lambda t: T((0, (0, 0, 0)), (17, (8, 0, 0)), (20, (-3, 0, 0), "snap"), (90, (-2, 0, 0)),
                                         (100, (0, 0, 0)))(t)),
                 feet=feet_track((0, (0, 0, 0)), (3, (0, 0, 0)), (9, (2.8, 0, 0)), (92, (2.8, 0, 0)), (99, (0, 0, 0))),
                 knee_out=lambda t: 15 * env(t, tk(4), tk(20), tk(90), tk(99)))
    c.rot("chest", K((0, (0, 0, 0)), (6, (-6, 0, 0)), (17, (24, 0, 0)), (20, (-18, 0, 0), "snap"), (30, (-12, 0, 0)),
                     (90, (-10, 0, 0)), (100, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (-7 * kick(t) + tremor(t, 4, 17, 18, 20, 2.2, 21) + tremor(t, 20, 21, 88, 92, 0.6, 17, 2),
                                        tremor(t, 4, 17, 18, 20, 1.2, 19, 5), 0))
    c.rot("neck", K((0, (0, 0, 0)), (6, (-8, 0, 0)), (17, (20, 0, 0)), (20, (-26, 0, 0), "snap"), (30, (-18, 0, 0)),
                    (90, (-16, 0, 0)), (100, (0, 0, 0))))
    c.f("neck", "rotation", lambda t: (-6 * kick(t), 0, 0))
    c.rot("jaw", K((0, (0, 0, 0)), (14, (0, 0, 0)), (17, (4, 0, 0)), (20, (38, 0, 0), "snap"), (30, (26, 0, 0)),
                   (90, (24, 0, 0)), (100, (0, 0, 0))))
    c.f("jaw", "rotation", lambda t: (10 * kick(t), 0, 0))
    sym(c, "{}_arm", (0, (0, 0, 0)), (6, (-30, 0, 20)), (17, (-64, 0, -48)), (20, (-14, 0, 100), "snap"),
        (30, (-8, 0, 78)), (90, (-6, 0, 76)), (100, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (6, (-40, 0, 0)), (17, (-112, 0, 0)), (20, (-6, 0, 0), "snap"), (30, (-14, 0, 0)),
        (90, (-16, 0, 0)), (100, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((tremor(t, 4, 17, 18, 20, 2.0, 23, s), 0, -12 * kick(t)), s))
    sym(c, "{}_arm", (0, (0, 0, 0)), (17, (0.6, -0.4, -0.6)), (20, (-1.0, 1.6, 0), "snap"), (90, (-1.0, 1.4, 0)),
        (100, (0, 0, 0)), pos=True)
    return finish(c)


def anim_shatter():
    """shatter 20+4+20 = 44: reaches out with open claws towards all of its frost and slowly closes them (0-14),
    draws back (14-18), crushes both fists together in front of it at 20 (every bit of frost bursts), recovers."""
    c = attack_clip("shatter", 20, 4, 20, ends=(6, 30))
    hipT = T((0, (0, 0, 0)), (14, (0, -3.0, 0.4)), (18, (0, -2.0, 1.4)), (20, (0, -6.4, -1.4), "in3"), (22, (0, -6.8, -1.6), "out"),
             (30, (0, -6.0, -1.2)), (44, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (14, (4, 0, 0)), (18, (-4, 0, 0)), (20, (9, 0, 0), "in3"), (30, (8, 0, 0)), (44, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 20, 21, 22, 26, 0.5, 23), 0)), body_rot=v3(bodyT),
                 feet=feet_track((0, (0, 0, 0)), (2, (0, 0, 0)), (7, (1.8, 0, 0)), (36, (1.8, 0, 0)), (42, (0, 0, 0))),
                 knee_out=lambda t: 10 * env(t, tk(4), tk(14), tk(32), tk(42)))
    c.rot("chest", K((0, (0, 0, 0)), (14, (8, 0, 0)), (18, (-10, 0, 0)), (20, (24, 0, 0), "in3"), (22, (26, 0, 0), "out"),
                     (30, (23, 0, 0)), (44, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 2, 14, 17, 19, 1.0, 21) + tremor(t, 20, 20.5, 26, 32, 1.6, 24), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (14, (-8, 0, 0)), (18, (-14, 0, 0)), (20, (-12, 0, 0), "in3"), (30, (-10, 0, 0)),
                    (44, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (14, (14, 0, 0)), (18, (10, 0, 0)), (20, (34, 0, 0), "in3"), (28, (22, 0, 0)),
                   (44, (0, 0, 0))))
    sym(c, "{}_arm", (0, (0, 0, 0)), (6, (-50, 0, 52)), (14, (-56, 0, 46)), (18, (-48, 0, 70)), (20, (-86, 0, -26), "in3"),
        (22, (-84, 0, -28)), (30, (-80, 0, -24)), (44, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (6, (-14, 0, 0)), (14, (-42, 0, 0)), (18, (-30, 0, 0)), (20, (-36, 0, 0), "in3"),
        (30, (-40, 0, 0)), (44, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((tremor(t, 2, 14, 17, 19, 1.4, 22, s) + tremor(t, 20, 20.5, 24, 30, 1.6, 26, s),
                                                       0, tremor(t, 20, 20.5, 24, 30, 1.0, 19, 2 + s)), s))
    sym(c, "{}_arm", (0, (0, 0, 0)), (14, (0, 0.6, 0)), (18, (-0.6, 1.4, 0)), (20, (0, 0.2, -0.8), "in3"), (44, (0, 0, 0)),
        pos=True)
    return finish(c)


# ------------------------------------------------------------------------------------------------ scenes

def _to_pose(p):
    """The values of stage p's base posture, for the last key of a clip that ends in it."""
    return POSE[p]


def anim_stagger():
    """stagger (50): rocked back (0-4, a step back), slumps to a half-kneel, one hand on its knee, head hanging,
    heaving (4-38), shakes it off and pushes back up (38-50)."""
    assert TIMINGS.scene("stagger") == 50, "stagger: authored for 50 ticks"
    c = Clip("stagger", tk(TIMINGS.scene("stagger")))
    hipT = T((0, (0, 0, 0)), (4, (0, -0.6, 2.2), "out"), (12, (0.6, -9.6, 1.0)), (38, (0.6, -9.2, 1.0)), (48, (0, -0.4, 0)),
             (50, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (4, (-6, 0, 0), "out"), (12, (12, -6, 2)), (38, (12, -6, 2)), (48, (1, 0, 0)), (50, (0, 0, 0)))
    breathe = lambda t: math.sin(TAU * (t - tk(12)) / 0.8) * env(t, tk(12), tk(16), tk(34), tk(40))

    def feet(t):
        k = t / 0.05
        r = rk.step_arc(k, 0, 6, (0, 0, 0), (-0.6, 0, 8.0), 3.0)
        if k > 39:
            r = rk.step_arc(k, 39, 47, (-0.6, 0, 8.0), (0, 0, 0), 2.6)
        return {"right": (tuple(r), (0, 0, 0)), "left": ((0.6, 0, -2.0 * env(t, 0, tk(8), tk(40), tk(48))), (0, 0, 0))}
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -0.7 * breathe(t), 0)), body_rot=v3(bodyT), feet=feet,
                 knee_out=lambda t: 6 * env(t, tk(4), tk(12), tk(38), tk(48)))
    c.rot("chest", K((0, (0, 0, 0)), (4, (-16, 6, 0), "out"), (12, (30, -6, 4)), (38, (28, -6, 4)), (48, (2, 0, 0)),
                     (50, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (-4 * breathe(t), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (4, (-22, 0, 0), "out"), (12, (18, 0, 6)), (38, (16, 0, 6)), (42, (-4, 0, 0)),
                    (50, (0, 0, 0))))
    c.f("neck", "rotation", lambda t: (2 * breathe(t), 7 * math.sin(TAU * (t - tk(20)) / 1.1) * env(t, tk(20), tk(26), tk(34), tk(40)), 0))
    c.rot("jaw", K((0, (0, 0, 0)), (4, (30, 0, 0), "out"), (12, (18, 0, 0)), (38, (16, 0, 0)), (50, (0, 0, 0))))
    c.f("jaw", "rotation", lambda t: (6 * (0.5 + 0.5 * breathe(t)) * env(t, tk(12), tk(16), tk(34), tk(40)), 0, 0))
    c.rot("right_arm", K((0, (0, 0, 0)), (4, (30, 0, 44), "out"), (12, (-24, 0, -6)), (38, (-22, 0, -4)), (48, (-4, 0, 0)),
                         (50, (0, 0, 0))))
    c.f("right_arm", "rotation", lambda t: (5 * math.sin(TAU * (t - tk(12)) / 1.6) * env(t, tk(12), tk(18), tk(34), tk(40)), 0, 0))
    c.rot("right_forearm", K((0, (0, 0, 0)), (4, (-20, 0, 0)), (12, (-8, 0, 0)), (38, (-8, 0, 0)), (50, (0, 0, 0))))
    c.rot("left_arm", K((0, (0, 0, 0)), (4, M((30, 0, 44), 1), "out"), (12, M((-34, 0, 2), 1)), (38, M((-32, 0, 2), 1)),
                        (48, M((-4, 0, 0), 1)), (50, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (4, (-20, 0, 0)), (12, (-34, 0, 0)), (38, (-34, 0, 0)),
                            (50, (0, 0, 0))))
    return finish(c)


def _transition(name, frm, to, burst):
    """phase2 / phase3 (70 ticks): from stage ``frm``'s posture into stage ``to``'s; the new parts grow out over its
    first second (the renderer), the clip sells it."""
    assert TIMINGS.scene("transition", "cinematic") == 70, f"{name}: authored for a 70-tick stage change"
    c = Clip(name, tk(TIMINGS.scene("transition", "cinematic")))
    a, b = POSE[frm], POSE[to]
    trem = lambda t: tremor(t, 16, 20, 42, 48, 1.0, 20)
    hipT = T((0, a["hip"]), *burst["hip"], (44, burst["hold"]["hip"]), (60, b["hip"]), (70, b["hip"]))
    bodyT = T((0, a["body"]), *burst["body"], (44, burst["hold"]["body"]), (60, b["body"]), (70, b["body"]))
    feet = feet_track((0, (a["fx"],) + tuple(a["fz"])), (6, (a["fx"],) + tuple(a["fz"])),
                      (14, (b["fx"],) + tuple(b["fz"])), (70, (b["fx"],) + tuple(b["fz"])))

    def feet_fn(t):
        f = feet(t)
        k = t / 0.05
        for nm, o in (("right", 6), ("left", 9)):
            y = 2.4 * math.sin(math.pi * min(1, max(0, (k - o) / 5))) if (a["fx"] != b["fx"]) else 0.0
            p0 = f[nm][0]
            f[nm] = ((p0[0], y, p0[2]), (0, 0, 0))
        return f
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, 0.4 * trem(t), 0)), body_rot=v3(bodyT), feet=feet_fn,
                 knee_out=lambda t: float(T((0, (a["knee"], 0, 0)), (14, (burst["knee"], 0, 0)), (44, (burst["knee"], 0, 0)),
                                            (60, (b["knee"], 0, 0)), (70, (b["knee"], 0, 0)))(t)[0]))
    for bone in ("chest", "neck", "jaw"):
        c.rot(bone, K((0, a[bone]), *burst[bone], (44, burst["hold"][bone]), (60, b[bone]), (70, b[bone])))
    c.f("chest", "rotation", lambda t: (trem(t) * 1.6, shake(t, 16, 1.0, 3) * env(t, tk(16), tk(20), tk(42), tk(48)), 0))
    c.f("neck", "rotation", lambda t: (shake(t, 21, 1.4, 5) * env(t, tk(16), tk(20), tk(42), tk(48)), 0,
                                       shake(t, 17, 1.0, 1) * env(t, tk(16), tk(20), tk(42), tk(48))))
    sym(c, "{}_arm", (0, a["arm"]), *burst["arm"], (44, burst["hold"]["arm"]), (60, b["arm"]), (70, b["arm"]))
    sym(c, "{}_forearm", (0, a["fore"]), *burst["fore"], (44, burst["hold"]["fore"]), (60, b["fore"]), (70, b["fore"]))
    sym(c, "{}_arm", (0, a["armpos"]), *burst["armpos"], (44, burst["hold"]["armpos"]), (60, b["armpos"]), (70, b["armpos"]),
        pos=True)
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((shake(t, 23, 1.6, s) * env(t, tk(16), tk(20), tk(42), tk(48)), 0, 0), s))
    return finish(c)


def anim_phase2():
    """phase2: jolted (0-3), doubles over clutching its core as the crown and icicles grow (3-10), straightens into
    a roar at the sky, arms out, fists clenched (10-18), holds it shaking (to 44), sinks into the tense stage-2 stance."""
    hold = dict(hip=(0, -2.0, 0.4), body=(-4, 0, 0), chest=(-18, 0, 0), neck=(-26, 0, 0), jaw=(40, 0, 0), arm=(-12, 76, 82),
                fore=(-96, 0, 0), armpos=(-0.6, 2.2, 0))
    return _transition("phase2", 0, 1, dict(
        hip=[(3, (0, -1.0, 1.6), "out"), (10, (0, -6.4, 0.6)), (18, hold["hip"], "out")],
        body=[(3, (-6, 0, 0), "out"), (10, (14, 0, 0)), (18, hold["body"], "out")],
        chest=[(3, (-22, 0, 0), "out"), (10, (32, 0, 0)), (18, hold["chest"], "out")],
        neck=[(3, (-26, 0, 0), "out"), (10, (18, 0, 0)), (18, hold["neck"], "out")],
        jaw=[(3, (30, 0, 0), "out"), (10, (6, 0, 0)), (18, hold["jaw"], "out")],
        arm=[(3, (16, 0, 46), "out"), (10, (-46, 0, -22)), (18, hold["arm"], "out")],
        fore=[(3, (-10, 0, 0), "out"), (10, (-74, 0, 0)), (18, hold["fore"], "out")],
        armpos=[(3, (0, 0.6, 0)), (10, (0, -0.4, 0)), (18, hold["armpos"], "out")],
        knee=8.0, hold=hold))


def anim_phase3():
    """phase3: the back spikes erupt and slam it forward (0-4), it rears up and spreads its claws, chest out, the
    core blazing (4-14), drops into a crouched roar at the player (14-44), settles into the stage-3 crouch."""
    hold = dict(hip=(0, -6.6, -0.8), body=(10, 0, 0), chest=(16, 0, 0), neck=(-26, 0, 0), jaw=(44, 0, 0), arm=(-40, 0, 44),
                fore=(-52, 0, 0), armpos=(-0.4, 1.6, 0))
    return _transition("phase3", 1, 2, dict(
        hip=[(4, (0, -7.4, 0.8), "snap"), (14, (0, -2.0, 0.6), "out"), (22, hold["hip"])],
        body=[(4, (16, 0, 0), "snap"), (14, (-6, 0, 0), "out"), (22, hold["body"])],
        chest=[(4, (34, 0, 0), "snap"), (14, (-14, 0, 0), "out"), (22, hold["chest"])],
        neck=[(4, (16, 0, 0), "snap"), (14, (-28, 0, 0), "out"), (22, hold["neck"])],
        jaw=[(4, (20, 0, 0), "snap"), (14, (38, 0, 0), "out"), (22, hold["jaw"])],
        arm=[(4, (34, 0, 44), "snap"), (14, (-24, 0, 80), "out"), (22, hold["arm"])],
        fore=[(4, (-20, 0, 0), "snap"), (14, (-26, 0, 0), "out"), (22, hold["fore"])],
        armpos=[(4, (0, 0.4, 0)), (14, (-0.6, 2.0, 0), "out"), (22, hold["armpos"])],
        knee=16.0, hold=hold))


def anim_intro():
    """intro (120): curled up inside its ice shell, trembling harder (0-14), bursts out at 15-16 (the shell flies
    apart, FrostTitan#onIntro), rises to its full height into a double flex (16-40: the veterans' 40-tick intro ends
    here), roars at the sky (40-80), brings its fists together and glares (80-106), settles into the idle (106-120)."""
    assert (TIMINGS.scene("intro", "cinematic"), TIMINGS.scene("intro", "veteran")) == (120, 40), "intro: authored for 120 / 40"
    c = Clip("intro", tk(TIMINGS.scene("intro", "cinematic")))
    # The shell cracks on the strains and bursts on the burst (FrostTitan.onIntro, in step with these ticks).
    strains = TIMINGS.beat("intro", "strains")
    B = TIMINGS.beat("intro", "burst")[0]
    assert B + 1 < 26, "intro: the burst must come before the rise (tick 26)"
    strain = lambda t: sum(pulse(t, k, 2, 4) for k in strains)
    hipT = T((0, (0, -11.0, 0.6)), (B - 1, (0, -11.4, 0.6)), (B + 1, (0, -8.4, 0.2), "snap"), (40, (0, -0.4, 0)),
             (80, (0, -0.6, 0.4)), (92, (0, -2.4, -0.4)), (106, (0, -2.2, -0.4)), (120, (0, 0, 0)))
    bodyT = T((0, (10, 0, 0)), (B - 1, (10, 0, 0)), (B + 1, (-6, 0, 0), "snap"), (40, (-2, 0, 0)), (80, (-3, 0, 0)),
              (92, (4, 0, 0)), (106, (4, 0, 0)), (120, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 0, B - 2, B - 1, B + 1, 0.5, 22) + 0.3 * tremor(t, 44, 50, 74, 80, 1, 18), 0)),
                 body_rot=v3(bodyT), feet=feet_track((0, (1.6, 0, 0)), (40, (1.6, 0, 0)), (120, (0, 0, 0))),
                 knee_out=lambda t: float(T((0, (20, 0, 0)), (B + 1, (18, 0, 0)), (40, (4, 0, 0)), (120, (0, 0, 0)))(t)[0]))
    c.rot("chest", K((0, (26, 0, 0)), (B - 1, (27, 0, 0)), (B + 1, (-18, 0, 0), "snap"), (26, (-10, 0, 0)), (40, (-8, 0, 0)),
                     (48, (-16, 0, 0)), (80, (-14, 0, 0)), (92, (12, 0, 0)), (106, (11, 0, 0)), (120, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 0, B - 2, B - 1, B + 1, 2.2, 22) - 4 * strain(t) + tremor(t, 44, 50, 74, 80, 1.2, 18),
                                        tremor(t, 0, B - 2, B - 1, B + 1, 1.4, 19, 4), 0))
    c.rot("neck", K((0, (26, 0, 0)), (B - 1, (26, 0, 0)), (B + 1, (-24, 0, 0), "snap"), (40, (-12, 0, 0)), (48, (-26, 0, 0)),
                    (80, (-24, 0, 0)), (92, (-8, 0, 0)), (106, (-8, 0, 0)), (120, (0, 0, 0))))
    c.f("neck", "rotation", lambda t: (tremor(t, 44, 50, 74, 80, 1.4, 21, 5), 0, tremor(t, 44, 50, 74, 80, 1.0, 17, 1)))
    c.rot("jaw", K((0, (0, 0, 0)), (B - 1, (2, 0, 0)), (B + 1, (36, 0, 0), "snap"), (26, (20, 0, 0)), (40, (24, 0, 0)),
                   (48, (42, 0, 0)), (78, (40, 0, 0)), (86, (8, 0, 0)), (106, (10, 0, 0)), (120, (0, 0, 0))))
    sym(c, "{}_arm", (0, (-44, 0, -30)), (B - 1, (-46, 0, -28)), (B + 1, (-44, 0, 112), "snap"), (26, (-24, 40, 92)),
        (36, (-10, 80, 78)), (48, (-8, 84, 82)), (80, (-10, 80, 78)), (92, (-72, 0, -22)), (106, (-70, 0, -20)),
        (120, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (-112, 0, 0)), (B - 1, (-110, 0, 0)), (B + 1, (-10, 0, 0), "snap"), (26, (-60, 0, 0)), (36, (-100, 0, 0)),
        (48, (-108, 0, 0)), (80, (-102, 0, 0)), (92, (-58, 0, 0)), (106, (-60, 0, 0)), (120, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((tremor(t, 0, B - 2, B - 1, B + 1, 2.0, 23, s), 0,
                                                       6 * strain(t) + 4 * pulse(t, 52, 2, 6) + 4 * pulse(t, 64, 2, 6)), s))
        c.f(f"{nm}_forearm", "rotation", lambda t: (-6 * pulse(t, 52, 2, 6) - 6 * pulse(t, 64, 2, 6), 0, 0))
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((0, tremor(t, 94, 96, 104, 106, 1.5, 9, s), 0), s))
    sym(c, "{}_arm", (0, (1.0, 0.6, -1.0)), (B - 1, (1.0, 0.6, -1.0)), (B + 1, (-1.4, 2.6, 0), "snap"), (36, (-0.8, 1.6, 0)),
        (80, (-0.8, 1.6, 0)), (92, (0, 0.4, 0)), (120, (0, 0, 0)), pos=True)
    return finish(c)


def anim_death():
    """death (140, held): rocked by the blow (0-8), sinks to its right knee bracing on its right fist (8-30), its ice
    armour cracks apart, the pieces drifting off it with every spasm (30-70), collapses forward (70-86), lies still,
    then shatters: every piece flies apart and vanishes (96-112). Gone by tick 112; removed at 140."""
    assert TIMINGS.scene("death", "cinematic") == 140, "death: authored for 140 ticks"
    c = Clip("death", tk(TIMINGS.scene("death", "cinematic")), loop="hold")
    # Where the armour cracks off and where it shatters: FrostTitan.deathFx fires its effects on these beats.
    CR = TIMINGS.beat("death", "cracks")
    S = TIMINGS.beat("death", "shatter")[0]
    assert len(CR) == 5 and CR[0] > 30 and CR[-1] + 6 <= 70 and 86 < S and S + 16 < 140, "death: the beats must fit the clip"
    crack = lambda t: sum(0.2 * pulse(t, a, 2, 10) for a in CR)
    apart = T((0, (0, 0, 0)), (CR[0] - 4, (0, 0, 0)), *[(a, (0.2 * (i + 1), 0, 0)) for i, a in enumerate(CR)],
              (140, (1.0, 0, 0)))
    gap = lambda t: float(apart(t)[0])
    burst = lambda t: 0.0 if t < tk(S) else 1 - (1 - min(1.0, (t - tk(S)) / tk(12))) ** 2
    hipT = T((0, (0, 0, 0)), (6, (0, -1.0, 2.4), "out"), (20, (0.4, -8.0, 1.4)), (30, (0.6, -10.4, 0.8)),
             (70, (0.6, -10.8, 0.6)), (86, (0.6, -13.0, -1.6), "in"), (140, (0.6, -13.0, -1.6)))
    bodyT = T((0, (0, 0, 0)), (6, (-8, 0, 0), "out"), (30, (10, -8, 3)), (70, (12, -8, 3)), (86, (30, -4, 2), "in"),
              (140, (30, -4, 2)))

    def feet(t):
        k = t / 0.05
        r = rk.step_arc(k, 8, 18, (0, 0, 0), (-0.8, 0, 9.0), 2.0)
        return {"right": (tuple(r), (20 * min(1, max(0, (k - 10) / 10)), 0, 0)),
                "left": ((0.8, 0, -5.0 * min(1, max(0, (k - 10) / 12))), (0, 0, 0))}
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -0.8 * crack(t) * 5, 0)), body_rot=v3(bodyT), feet=feet,
                 knee_out=lambda t: 8 * min(1, t / tk(20)))
    c.rot("chest", K((0, (0, 0, 0)), (6, (-22, 0, 0), "out"), (30, (14, -6, 4)), (70, (26, -6, 6)), (86, (56, 0, 4), "in"),
                     (140, (56, 0, 4))))
    c.f("chest", "rotation", lambda t: (6 * crack(t) * 5 * 0.4 + tremor(t, 30, 34, 66, 72, 0.9, 21),
                                        tremor(t, 30, 34, 66, 72, 0.7, 17, 3), 0))
    c.rot("neck", K((0, (0, 0, 0)), (6, (-28, 0, 0), "out"), (30, (-8, 0, -6)), (50, (2, 0, -8)), (70, (20, 0, -10)),
                    (86, (30, 0, -12), "in"), (140, (30, 0, -12))))
    c.rot("jaw", K((0, (0, 0, 0)), (6, (40, 0, 0), "out"), (30, (20, 0, 0)), (62, (30, 0, 0)), (70, (36, 0, 0)),
                   (86, (30, 0, 0)), (140, (30, 0, 0))))
    brace = solve(c, 30, -1, (-15.0, 0.4, -12.0), (-40, 0, 6, -10))
    c.rot("right_arm", K((0, (0, 0, 0)), (6, (34, 0, 50), "out"), (20, (-30, 0, 12)), (30, tuple(brace.arm)),
                         (70, tuple(brace.arm)), (86, (-70, 0, 26), "in"), (140, (-70, 0, 26))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (6, (-24, 0, 0)), (30, tuple(brace.fore)), (70, tuple(brace.fore)),
                             (86, (-60, 0, 0), "in"), (140, (-60, 0, 0))))
    c.rot("left_arm", K((0, (0, 0, 0)), (6, M((34, 0, 50), 1), "out"), (30, M((-18, 0, 4), 1)), (70, M((-26, 0, 10), 1)),
                        (86, M((-62, 0, 30), 1), "in"), (140, M((-62, 0, 30), 1))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (6, (-24, 0, 0)), (30, (-12, 0, 0)), (86, (-40, 0, 0), "in"), (140, (-40, 0, 0))))
    # the armour cracking off: each spasm opens the gaps between the pieces a little more
    sep = {"head": (0, 2.6, -2.4), "neck": (0, 1.2, -0.9), "right_arm": (-3.6, 1.4, 0.4), "left_arm": (3.6, 1.4, 0.4),
           "right_forearm": (-2.0, -1.6, -1.0), "left_forearm": (2.0, -1.6, -1.0), "chest": (0, 1.6, 0.8),
           "jaw": (0, -1.4, -1.2), "beard": (0, -1.2, -1.2)}
    wob = {"head": (0, 0, 6), "right_arm": (4, 0, 6), "left_arm": (4, 0, -6), "right_forearm": (-6, 0, 4),
           "left_forearm": (-6, 0, -4), "chest": (2, 3, 0), "jaw": (6, 0, 0)}
    # the shatter: everything flies apart, turning, and shrinks away
    fly = {"head": (0, 12, -10), "jaw": (0, -2, -8), "beard": (0, -4, -6), "neck": (0, 6, -4), "chest": (0, 7, 4),
           "right_arm": (-12, 4, -2), "left_arm": (12, 5, -1), "right_forearm": (-10, -2, -10), "left_forearm": (10, -1, -9),
           "right_shin": (-4, 0, 3), "left_shin": (4, 0, -3), "right_foot": (-3, 0, 4), "left_foot": (3, 0, 2)}
    spin = {"head": (-50, 30, 40), "jaw": (60, 0, 0), "neck": (30, 0, -20), "chest": (-24, 30, 10),
            "right_arm": (-40, 20, 60), "left_arm": (-30, -30, -70), "right_forearm": (70, 0, 30),
            "left_forearm": (60, 0, -40), "right_shin": (30, 0, 20), "left_shin": (20, 0, -30)}
    for bn in set(sep) | set(fly):
        sv, fv = np.asarray(sep.get(bn, (0, 0, 0)), float), np.asarray(fly.get(bn, (0, 0, 0)), float)
        c.f(bn, "position", lambda t, sv=sv, fv=fv: sv * gap(t) + fv * burst(t))
    for bn in set(wob) | set(spin):
        wv, pv = np.asarray(wob.get(bn, (0, 0, 0)), float), np.asarray(spin.get(bn, (0, 0, 0)), float)
        c.f(bn, "rotation", lambda t, wv=wv, pv=pv: wv * gap(t) * (1 + 0.4 * math.sin(t * 9)) * (t < tk(S)) + pv * burst(t)
            + wv * (t >= tk(S)))
    gone = lambda t, a, b: 1.0 if t < tk(a) else max(0.0, 1 - min(1.0, (t - tk(a)) / tk(b - a)) ** 2)
    leaf = ("head", "jaw", "right_forearm", "left_forearm", "right_foot", "left_foot", "right_shin", "left_shin")
    for bn in leaf:
        c.f(bn, "scale", lambda t: (max(0.15, gone(t, S + 1, S + 12)),) * 3)
    for bn in ("chest", "right_arm", "left_arm", "right_leg", "left_leg", "neck"):
        c.f(bn, "scale", lambda t: (gone(t, S + 4, S + 14),) * 3)
    c.f("body", "scale", lambda t: (gone(t, S + 8, S + 16),) * 3)
    return finish(c)


# ------------------------------------------------------------------------------------------------ the set

def anim_phase_legacy():
    """"phase": the 1.x stage-change clip, kept as the fallback the AI's grounding pulse names (unused by this boss)."""
    from frost_titan import anim_phase
    return anim_phase()


def clips():
    return [anim_idle_p(0), anim_idle_p(1), anim_idle_p(2), anim_walk_p(0), anim_walk_p(1), anim_walk_p(2),
            anim_intro(), anim_phase2(), anim_phase3(), anim_death(), anim_stagger(), anim_phase_legacy(),
            anim_slam(), anim_slam_triple(), anim_ice_spikes(), anim_frost_breath(), anim_frozen_grasp(),
            anim_icicle_volley(), anim_blizzard(), anim_glacier_wall(), anim_avalanche(), anim_absolute_zero(),
            anim_shatter()]


# Key ticks per clip for the sheets (animkit.sheet) and the stage the clip plays in: an attack's in server ticks (the
# timing table's), shown at the clip tick that plays then; a scene's or loop's in clip ticks.
SHEETS = {
    "idle": (1, "0:base,18:breath in,36:,54:breath out"),
    "idle_p2": (2, "0:base,12:,24:,36:"),
    "idle_p3": (3, "0:base,8:,16:,24:"),
    "walk": (1, "0:R strike,3:,6:,9:,12:L strike,18:"),
    "walk_p2": (2, "0:R strike,3:,6:,9:,13:L strike,19:"),
    "walk_p3": (3, "0:R strike,3:,6:,9:,11:L strike,17:"),
    "intro": (1, "0:in shell,12:straining,15:BURST,24:rising,40:risen (veteran end),60:roar,90:fists,106:glare,120:end"),
    "phase2": (2, "0:start,3:jolt,10:doubled over,18:roar,40:hold,58:settling,70:end=idle_p2"),
    "phase3": (3, "0:start,4:spikes erupt,14:rears up,24:crouch roar,44:hold,58:settling,70:end=idle_p3"),
    "death": (1, "0:blow,6:rocked,24:sinking,30:kneels,46:cracking,64:apart,80:collapse,98:SHATTER,104:,110:gone"),
    "stagger": (1, "0:hit,4:rocked,12:slumped,26:heaving,40:rising,50:end"),
    "attack.slam": (1, "0:start,4:dip,13:fists up,16:peak,17:swing,18:IMPACT,22:,30:held,38:end"),
    "attack.slam_triple": (3, "0:start,12:R up,16:IMPACT R,26:L up,29:IMPACT L,39:both up,42:IMPACT both,54:held,64:end"),
    "attack.ice_spikes": (1, "0:start,9:wound,12:drive,14:IMPACT,26:wave,36:wave end,40:rip out,52:end"),
    "attack.frost_breath": (1, "0:start,10:rear back,12:IMPACT breath,30:breath,47:breath end,52:shake off,64:end"),
    "attack.frozen_grasp": (1, "0:start,7:crouch,12:skate,16:reach,18:IMPACT grab,28:hold,36:,38:THROW,44:follow,58:end"),
    "attack.icicle_volley": (1, "0:start,9:gather,11:,12:IMPACT fling,17:arrive,24:,32:end"),
    "attack.blizzard": (2, "0:start,12:gather,16:IMPACT storm,30:channel,46:,62:,75:storm end,84:,96:end"),
    "attack.glacier_wall": (2, "0:start,8:,14:arms up,18:,20:IMPACT,24:heave,30:hold,44:end"),
    "attack.avalanche": (2, "0:start,12:call (fall),16:chop,20:IMPACT land,30:hold,42:end"),
    "attack.absolute_zero": (3, "0:start,10:,17:gathered,20:IMPACT burst,40:check 2,42:,60:check 3,80:check 4,95:,100:end"),
    "attack.shatter": (3, "0:start,10:reach,18:draw back,20:IMPACT crush,26:,44:end"),
}


def write(names=None):
    """Exports the animation file only (no texture painting): the quick loop while posing."""
    cs = clips()
    if names:   # keep the other clips as they are in the file
        import json
        p = tl.asset_paths(NAME)["anim"]
        old = json.load(open(p, encoding="utf-8"))["animations"]
        keep = [n for n in old if n not in {c.name for c in cs}]
        assert not keep, keep
    tl.export_anims(cs, tl.asset_paths(NAME)["anim"])


def sheets(names=None, views=("front", "3/4", "side")):
    """Renders the key-frame sheet of each clip (preview/clips/), stage parts and texture per its stage."""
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
        out.append(sheet.sheet(FAMILY, NAME, n, keys, stage=stage, views=views, scale=3.0, frame=(100, 90)))
    return out


if __name__ == "__main__":
    import sys
    write()
    for p in sheets(sys.argv[1:] or None):
        print(p)
