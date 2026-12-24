"""Sentinel Construct animation set (boss overhaul 2.0), authored to the gameplay timings of empire/SentinelConstruct.java,
read from its timings file (tools/art/timings/sentinel_construct.json; the Frost Titan's frost_titan_anims.py is the
worked example, docs/bosses2/FROST-PILOT-NOTES.md "Animations" the workflow).

Attack keys are written in server ticks (``K``/``T``: tick 0 = the attack's first tick, impact = windup ticks);
``attack_clip`` (animkit.attacks, the shared timing contract) checks those windows against Java's and bakes the clip
``lead`` ticks earlier, so on screen every impact lands on the server's impact tick. Every attack clip runs exactly its
attack's ticks and starts and ends on the base pose of the lowest stage it runs in (``POSE``).

The model's legs hang from "body" (not from the root, as on the titans): its legs go through animkit.rig.BodyLegs, which
keeps the feet planted (or stepping where a key says) with the thighs written in the body's frame. Its head looks
(GeckoLib's head turn) in every clip but the scenes and the stagger: there the torso, the visor plates and the eye carry
the expression. Its shoulder plates (pauldrons) float on their rune circles, so they bob, lift and spin freely; their
stage-2 cannons ride on them. The repair's plates hover where SentinelConstruct.REPAIR_* says, beaming into its core
(exported as points; the clip is measured on them through the channel).

Scene clips (lengths and beats from the timings file): intro (120; powered down, it comes online on the "online" beat and
has risen by tick 40, the veterans' cut), phase2 / phase3 (70), death (140, held: short circuits break its parts loose,
its core overloads and it flies apart), stagger (50). They are not retimed: Java times what it does around them to the
clip (CelestialBoss.sceneTickOf).
"""
import math

import numpy as np

import geo_preview as gp
import stage_preview as sp
import bosslib as bl
from animkit import attacks
from animkit import euler
from animkit import rig as rk
from animkit import timings
from animkit.clip import Clip, Track, ease, env, shake
from animkit.family import Family
from animkit.rig import tk

NAME = "sentinel_construct"
FAMILY = Family.of(gp, sp, bl)
TIMINGS = timings.load(NAME)
TAU = 2 * math.pi

SIDES = ((-1, "right"), (1, "left"))
_RIG = {}

# The repair's pose (SentinelConstruct.REPAIR_*, model pixels): the plates' rune circles and the core they beam into.
REPAIR = {"right": np.array(TIMINGS.point("repair_right")), "left": np.array(TIMINGS.point("repair_left"))}
REPAIR_CORE = np.array(TIMINGS.point("repair_core"))
# Where the death's short circuits flash (SentinelConstruct.DEATH_SHORT_AT, model pixels), each on the bind-space point of
# the part it breaks loose (just outside it), 2 ticks after its beat (SentinelConstruct.DeathBeats).
SHORTS = (("left_plate", "left_pauldron", (16.0, 38.0, -2.0)), ("right_plate", "right_pauldron", (-16.0, 38.0, -2.0)),
          ("masts", "masts", (0.0, 38.0, 12.0)), ("head", "head", (0.0, 35.5, -9.5)))
SHORT_FLASH = 2
# A pauldron's rune circle (bind space: the plane under the plate) and the chest point the core is on.
CIRCLE = {"right": (-15.0, 39.6, 0.0), "left": (15.0, 39.6, 0.0)}
CORE_ON_TORSO = (0.0, 30.0, -6.0)

# anim_check's bone groups (python tools/art/animkit/check.py sentinel_construct --stage N).
CHECK = {
    "groups": {
        "trunk": ("body", "torso", "head", "masts", "stage2_right_reactor", "stage2_left_reactor", "stage3_rune_ring",
                  "stage3_antenna"),
        "r_arm": ("right_arm", "right_forearm", "stage2_right_vambrace"),
        "l_arm": ("left_arm", "left_forearm", "stage2_left_vambrace"),
        "r_leg": ("right_leg", "right_shin", "right_foot"),
        "l_leg": ("left_leg", "left_shin", "left_foot"),
    },
    "pairs": [("r_arm", "trunk"), ("l_arm", "trunk"), ("r_arm", "l_arm"), ("r_leg", "l_leg"),
              ("r_arm", "r_leg"), ("l_arm", "l_leg"), ("r_arm", "l_leg"), ("l_arm", "r_leg")],
    "feet": {"right": "right_foot", "left": "left_foot"},
}


# The bones this model spins on purpose, as (animation, bone) pairs, which the Euler check spares there
# (bosslib.euler_check, before every export): its plates spin once round about y in the intro, phase3 and the legacy
# phase, nowhere else (bosslib.SPIN_WRAP folds the whole turn back).
SPINS = tuple((clip, f"{side}_pauldron") for clip in ("intro", "phase3", "phase") for side in ("right", "left"))


def rig():
    if "rig" not in _RIG:
        from sentinel_construct import build_model
        _RIG["rig"] = rk.Rig(build_model(), gp)
        _RIG["legs"] = rk.BodyLegs(_RIG["rig"])
    return _RIG["rig"]


class _StageLegs:
    """The legs' IK, with an attack clip's stage pose added to the pelvis, the stance and the knees (``attack_clip``)."""

    def __init__(self, legs):
        self.legs = legs

    def apply(self, c, hip=None, body_rot=None, feet=None, knee_out=None, hinge_follow=0.5, planted=None):
        p = getattr(c, "stage", 0)
        if not p:
            return self.legs.apply(c, hip, body_rot, feet, knee_out, hinge_follow, continuous=True, planted=planted, shared_cache=True)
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
                               feet_s, lambda t: knee0(t) + b["knee"] * w(t), hinge_follow, continuous=True, planted=planted, shared_cache=True)


def legs():
    rig()
    return _StageLegs(_RIG["legs"])


# ------------------------------------------------------------------------------------------------ attack clips

# The timing contract of every attack clip lives in animkit.attacks; this boss's stage pose comes from stage_base.
ATTACKS = attacks.Attacks(TIMINGS, stage_base=lambda c: stage_base(c))
attack_clip = ATTACKS.clip
beat = ATTACKS.beat
RETIMES = ATTACKS.retimes


def stage_base(c):
    """The clip's stage pose on the torso, arms and plates, weighted (the legs get theirs through ``legs()``)."""
    b, w = POSE[c.stage], c.stage_w
    c.f("torso", "rotation", lambda t, v=np.asarray(b["torso"], float): v * w(t))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, v=np.asarray(M(b["arm"], s)): v * w(t))
        c.f(f"{nm}_forearm", "rotation", lambda t, v=np.asarray(b["fore"], float): v * w(t))
        c.f(f"{nm}_pauldron", "position", lambda t, v=np.asarray(MP(b["pauld"], s)): v * w(t))


# ------------------------------------------------------------------------------------------------ helpers

def K(*keys):
    """Tick keys -> clip keys: (tick, value[, ease])."""
    return [(tk(k[0]), k[1]) + tuple(k[2:]) for k in keys]


def T(*keys):
    """A track over tick keys (called with seconds)."""
    return Track(K(*keys))


def M(v, s):
    """A rotation authored for the right side (s = -1), mirrored for the left (s = 1)."""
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


def jit(t, Tl, amp, ks=(19, 29)):
    """A fine shudder that loops in Tl (whole periods) and is 0 at t = 0."""
    return amp * (0.6 * math.sin(TAU * ks[0] * t / Tl) + 0.4 * math.sin(TAU * ks[1] * t / Tl))


def fist(s, where="bottom"):
    """Bind-space points of a fist: its underside, its knuckles (front), its middle."""
    return {"bottom": (14.0 * s, 6.0, -0.5), "front": (14.0 * s, 10.0, -5.8), "mid": (14.0 * s, 10.0, -0.5)}[where]


def solve(c, t_tick, s, target, guess, where="bottom", strict=None, **kw):
    """Arm/forearm rotation that puts that side's fist point on ``target`` at that tick (other bones as keyed)."""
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


def place(c, t_tick, bone, point, target):
    """The position offset of ``bone`` (in its parent's frame) that puts its bind-space ``point`` on ``target`` (model
    space) at that tick, with every other channel as keyed (the bone's own position left out)."""
    pose = rk.clip_pose(c, tk(t_tick))
    pose.setdefault(bone, {}).pop("position", None)
    mats = rig().matrices(pose)
    now = rig().point(mats, bone, point)
    parent = rig().bones[bone]["parent"]
    R = mats[parent][:3, :3]
    R = R / np.linalg.norm(R, axis=0)
    return R.T @ (np.asarray(target, float) - now)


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


def hover(c, Tl, amp=0.8, base=(0, 0, 0), speed=1, tilt=2.0):
    """The plates bob on their rune circles (looping, 0 at t = 0 beyond ``base``): a whole number of periods in Tl."""
    for k, (s, nm) in enumerate(SIDES):
        ph = 0.0 if s < 0 else math.pi * 0.5
        c.f(f"{nm}_pauldron", "position", lambda t, s=s, ph=ph: np.asarray(MP(base, s), float)
            + np.array([0.0, amp * (math.sin(TAU * speed * t / Tl + ph) - math.sin(ph)), 0.0]))
        c.f(f"{nm}_pauldron", "rotation", lambda t, s=s, ph=ph: M((tilt * (math.sin(TAU * speed * t / Tl + ph + 1.0) - math.sin(ph + 1.0)),
                                                                   0, tilt * (math.sin(TAU * speed * t / Tl + ph) - math.sin(ph))), s))


def visor(c, keys_open):
    """The visor plates by an opening track over ticks (1 = rest, 0 = shut, 1.5 = wide open)."""
    tr = T(*keys_open)

    def top(t):
        o = float(np.asarray(tr(t)).ravel()[0])
        return (0.0, -3.2 * (1 - o) if o < 1 else 1.6 * (o - 1) / 0.5, 0.0)

    def bottom(t):
        o = float(np.asarray(tr(t)).ravel()[0])
        return (0.0, 3.1 * (1 - o) if o < 1 else -1.4 * (o - 1) / 0.5, 0.0)
    c.f("visor_top", "position", top)
    c.f("visor_bottom", "position", bottom)


def eye(c, keys):
    """The eye's scale by a track over ticks (uniform)."""
    tr = T(*keys)
    c.f("eye", "scale", lambda t: (float(np.asarray(tr(t)).ravel()[0]),) * 3)


# ------------------------------------------------------------------------------------------------ base poses

# The stage postures the loops start from and the stage-change clips end in. torso and arm: rotations on top of the
# rest; pauld: the right plate's offset (mirrored); fx, fz: the stance; knee: the knees out.
POSE = {
    0: dict(hip=(0, 0, 0), body=(0, 0, 0), torso=(0, 0, 0), arm=(0, 0, 0), fore=(0, 0, 0), pauld=(0, 0, 0),
            fx=0.0, fz=(0.0, 0.0), knee=0.0),
    1: dict(hip=(0, -1.6, 0.3), body=(2, 0, 0), torso=(3, 0, 0), arm=(-10, 0, 7), fore=(-24, 0, 0), pauld=(-0.8, 1.4, 0),
            fx=1.2, fz=(0.8, -0.8), knee=4.0),
    2: dict(hip=(0, -3.2, 0.6), body=(3, 0, 0), torso=(5, 0, 0), arm=(-18, 0, 13), fore=(-40, 0, 0), pauld=(-1.6, 2.6, 0.4),
            fx=2.2, fz=(1.6, -2.2), knee=8.0),
}


# ------------------------------------------------------------------------------------------------ idles

def anim_idle_p(p):
    """Stand loops. Stage 1: a calm hum, the plates bobbing slowly on their circles, the eye pulsing. Stage 2: braced,
    fists up, the plates higher and quicker, a slow scan of the torso. Stage 3: crouched and wide, overheating: a fine
    shudder through the torso, the plates jittering high, the eye pulsing fast."""
    name = ["idle", "idle_p2", "idle_p3"][p]
    Tl = [3.2, 2.4, 1.6][p]
    c = Clip(name, Tl, loop=True)
    b = POSE[p]
    w = lambda t, h=1, ph=0.0: math.sin(TAU * h * t / Tl + ph) - math.sin(ph)
    bob = [0.3, 0.4, 0.6][p]

    def hip(t):
        return (b["hip"][0] + [0.0, 0.3, 0.4][p] * w(t), b["hip"][1] - bob * (1 - math.cos(TAU * t / Tl)) / 2, b["hip"][2])

    def body(t):
        return (b["body"][0] + [0.4, 0.6, 0.8][p] * w(t), [0.0, 1.0, 1.4][p] * w(t, 1, 0.5), -[0.0, 0.6, 0.8][p] * w(t))
    legs().apply(c, hip=hip, body_rot=body, feet=lambda t: stance(b["fx"], b["fz"]), knee_out=lambda t: b["knee"])
    c.f("torso", "rotation", lambda t: (b["torso"][0] - [1.2, 1.4, 1.6][p] * w(t), [0.0, 4.0, 2.5][p] * w(t, 1, 0.7)
                                        + (jit(t, Tl, 0.5, (37, 53)) if p == 2 else 0), 0))
    c.f("torso", "position", lambda t: (0, [0.25, 0.3, 0.35][p] * w(t), 0))
    for s, nm in SIDES:
        ph = 0.3 if s < 0 else 1.1
        c.f(f"{nm}_arm", "rotation", lambda t, s=s, ph=ph: M((b["arm"][0] + [1.0, 2.0, 2.5][p] * w(t, 1, ph), 0,
                                                              b["arm"][2] + [1.6, 2.0, 2.4][p] * (1 - math.cos(TAU * t / Tl)) / 2), s))
        hh = [1, 2, 2][p]
        c.f(f"{nm}_forearm", "rotation", lambda t, ph=ph, hh=hh: (b["fore"][0] - [2.0, 4.0, 5.0][p] * w(t, hh, ph), 0, 0))
    hover(c, Tl, amp=[0.9, 1.1, 0.8][p], base=b["pauld"], speed=[1, 1, 2][p], tilt=[2.0, 2.5, 3.0][p])
    if p == 2:
        for s, nm in SIDES:
            c.f(f"{nm}_pauldron", "position", lambda t, s=s: (0, jit(t, Tl, 0.25, (29, 41) if s < 0 else (31, 43)), 0))
    eh = [2, 3, 4][p]
    c.f("eye", "scale", lambda t: (1 + [0.05, 0.07, 0.09][p] * math.sin(TAU * eh * t / Tl),) * 3)
    c.f("visor_top", "position", lambda t: (0, 0.25 * w(t, 1, 1.2), 0))
    c.f("visor_bottom", "position", lambda t: (0, -0.25 * w(t, 1, 1.2), 0))
    c.f("masts", "rotation", lambda t: ([1.2, 1.6, 2.0][p] * w(t, 1, 2.0), 0, 0))
    return c


# ------------------------------------------------------------------------------------------------ walks

# Each stage's walk cycle (seconds, whole ticks): its stride (rig.stride) is what the ground passing at its walk_speed,
# its model drawn stage_size, asks of a foot planted for the cycle's duty.
WALK_CYCLE = [0.6, 0.65, 0.8]

def anim_walk_p(p):
    """Walk loops, the feet on IK paths (planted through the stance, sliding back at its ground speed, lifted through
    the swing; held in the bake: ``planted``). It walks 2.9 blocks a second (SentinelConstruct's speed, the timings'
    walk_speed), so each stage's cycle (``WALK_CYCLE``) is as quick as the stride its legs reach needs: the stride is
    rig.stride's for that cycle at the stage's speed and size. Stage 1: a heavy, even march. Stage 2: lower, the fists up,
    a jolt through the torso at each step. Stage 3: crouched, its feet reaching farther from the low hips, arms wide."""
    name = ["walk", "walk_p2", "walk_p3"][p]
    Tl = WALK_CYCLE[p]
    duty = 0.6
    half = rk.stride(TIMINGS.point("walk_speed")[p], TIMINGS.point("stage_size")[p], duty, Tl)
    lift = [3.4, 3.2, 3.8][p]
    b = POSE[p]
    c = Clip(name, Tl, loop=True)
    ph = lambda t: (t / Tl) % 1.0

    def foot(f):
        """Ankle z and lift for a foot at cycle phase f (0 = heel strike in front)."""
        if f < duty:
            return -half + 2 * half * f / duty, 0.0, 0.0
        g = (f - duty) / (1 - duty)
        e = g * g * (3 - 2 * g)
        z = half - 2 * half * e
        y = lift * math.sin(math.pi * g) ** 0.8
        pitch = 16 * math.sin(math.pi * min(1, g * 1.6)) * (1 - g) - 8 * math.sin(math.pi * g) * g
        return z, y, pitch

    def feet(t):
        out = {}
        for s, nm, off in ((-1, "right", 0.0), (1, "left", 0.5)):
            z, y, pt = foot((ph(t) + off) % 1.0)
            out[nm] = ((s * b["fx"] * 0.6, y, z), (pt, 0, 0))
        return out

    strike = lambda t: 0.5 + 0.5 * math.cos(4 * math.pi * (ph(t) - 0.06))
    jolt = lambda t: math.sin(math.pi * min(1.0, ((2 * ph(t)) % 1.0) / 0.2)) * (((2 * ph(t)) % 1.0) < 0.2)

    def hip(t):
        return (-0.7 * math.sin(TAU * (ph(t) - 0.05)), b["hip"][1] - 1.6 - 1.4 * strike(t) - [0, 0.5, 0.3][p] * jolt(t),
                b["hip"][2])

    def body(t):
        return (b["body"][0] + 1.5 * strike(t), -[5, 6, 8][p] * math.sin(TAU * (ph(t) - 0.55)),
                [2.5, 3.0, 3.5][p] * math.sin(TAU * (ph(t) - 0.05)))
    legs().apply(c, hip=hip, body_rot=body, feet=_RIG["legs"].pivoted(feet), knee_out=lambda t: b["knee"] * 0.6,
                 planted=rk.PLANTED_DRIFT)   # the feet roll on their soles, held in the bake
    c.f("torso", "rotation", lambda t: (b["torso"][0] + 2.0 * strike(t) + [0.0, 1.5, 1.0][p] * jolt(t),
                                        [6, 7, 8][p] * math.sin(TAU * (ph(t) - 0.55)),
                                        -1.6 * math.sin(TAU * (ph(t) - 0.05))))
    swing = [16, 14, 18][p]
    for s, nm in SIDES:
        off = 0.0 if s < 0 else 0.5
        c.f(f"{nm}_arm", "rotation", lambda t, s=s, off=off: M(
            (b["arm"][0] - swing * math.sin(TAU * (ph(t) + off - 0.05)), 0,
             b["arm"][2] + 3 + 2.0 * math.sin(TAU * (ph(t) + off)) ** 2 + [0, 1, 2][p] * jolt(t)), s))
        c.f(f"{nm}_forearm", "rotation", lambda t, off=off: (
            b["fore"][0] - 8 - 8 * max(0.0, -math.sin(TAU * (ph(t) + off - 0.15))), 0, 0))
    for k, (s, nm) in enumerate(SIDES):
        c.f(f"{nm}_pauldron", "position", lambda t, s=s: np.asarray(MP(b["pauld"], s), float)
            + np.array([0.0, 0.8 * math.cos(4 * math.pi * ph(t) - 1.2) + 0.6, 0.6]))
        c.f(f"{nm}_pauldron", "rotation", lambda t, s=s: M((3 * math.cos(4 * math.pi * ph(t) - 1.2), 0,
                                                            2.5 * math.sin(TAU * ph(t) - 1.0)), s))
    c.f("masts", "rotation", lambda t: (2.5 * math.cos(4 * math.pi * ph(t) - 0.8), 0, 0))
    c.f("eye", "scale", lambda t: (1 + 0.04 * math.sin(4 * math.pi * ph(t)),) * 3)
    return c


# ------------------------------------------------------------------------------------------------ attacks

def shrug(c):
    """Raised arms lift their shoulders out of the trunk: an arm raised past about 40 degrees would swing its upper arm
    into the chest's flank, so the arm bone moves out and up with the raise (as on the Frost Titan)."""
    rest = {s: rig().rest_rot(f"{nm}_arm") for s, nm in SIDES}
    for s, nm in SIDES:
        def f(t, s=s, nm=nm):
            a = c.eval(f"{nm}_arm", "rotation", t)
            if a is None:
                return (0.0, 0.0, 0.0)
            down = rig().rot(rest[s] + a) @ np.array([0.0, -1.0, 0.0])
            raise_deg = math.degrees(math.acos(max(-1.0, min(1.0, -down[1]))))
            k = min(1.0, max(0.0, (raise_deg - 30.0) / 60.0))
            k = k * k * (3 - 2 * k)
            return (s * 3.4 * k, 1.6 * k, 0.0)
        c.f(f"{nm}_arm", "position", f)


def finish(c, ends="both"):
    """Last in every clip: raised arms shrug out of the chest."""
    shrug(c)
    # the solved rotations (animkit.euler.track) start and end on the triples the clip's neighbours start from:
    # "both", "end" for the intro (its start is free), "start" for the held death
    euler.settle(c, ends)
    return c


def anim_laser():
    """laser 12+23+12 = 47: plants itself, rears back with the visor wide and the eye charging (0-11), the eye flares
    with the sight line (8-11), fires at 12 leaning into the beam, braced and shaking through the beam (to 34),
    recovers."""
    c = attack_clip("laser", 12, 23, 12)
    fl = beat("attack.laser", "flare", (8,))[0]
    end = beat("attack.laser", "fire_end", (34,))[0]
    hipT = T((0, (0, 0, 0)), (fl, (0, -1.4, 0.8)), (11, (0, -1.6, 1.0)), (12, (0, -2.6, -0.4), "snap"), (end, (0, -2.8, -0.2)),
             (47, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (fl, (-3, 0, 0)), (12, (3, 0, 0), "snap"), (end, (3, 0, 0)), (47, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 12, 14, end - 2, end + 1, 0.3, 21), 0)), body_rot=v3(bodyT),
                 knee_out=lambda t: 6 * env(t, tk(2), tk(10), tk(36), tk(45)))
    c.rot("torso", K((0, (0, 0, 0)), (fl, (-10, 0, 0)), (11, (-11, 0, 0)), (12, (8, 0, 0), "snap"), (14, (9, 0, 0), "out"),
                     (end, (7, 0, 0)), (47, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (tremor(t, 12, 13, end - 2, end + 1, 0.9, 26), tremor(t, 12, 13, end - 2, end + 1, 0.6, 21, 2), 0))
    sym(c, "{}_arm", (0, (0, 0, 0)), (fl, (20, 0, 26)), (11, (22, 0, 28)), (12, (-16, 0, 14), "snap"), (end, (-14, 0, 12)),
        (47, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (fl, (-46, 0, 0)), (12, (-24, 0, 0), "snap"), (end, (-26, 0, 0)), (47, (0, 0, 0)))
    sym(c, "{}_pauldron", (0, (0, 0, 0)), (fl, (-1.2, 1.6, 0)), (12, (-2.4, 2.6, 0.8), "snap"), (end, (-2.4, 2.4, 0.8)),
        (47, (0, 0, 0)), pos=True)
    sym(c, "{}_pauldron", (0, (0, 0, 0)), (12, (0, 0, 18), "snap"), (end, (0, 0, 16)), (47, (0, 0, 0)))
    visor(c, ((0, 1.0), (4, 1.0), (fl, 1.5), (end + 3, 1.5), (45, 1.0)))
    eye(c, ((0, 1.0), (fl, 1.25), (11, 1.6, "in"), (12, 1.45, "snap"), (end, 1.45), (45, 1.0)))
    c.f("eye", "scale", lambda t: (1 + 0.06 * math.sin(t * 70) * env(t, tk(12), tk(13), tk(end - 1), tk(end + 1)),) * 3)
    c.rot("masts", K((0, (0, 0, 0)), (fl, (-8, 0, 0)), (12, (12, 0, 0), "snap"), (end, (10, 0, 0)), (47, (0, 0, 0))))
    return finish(c)


def anim_tracking_laser():
    """tracking_laser 12+6+12 = 30 (anti-air): leans back to look up at the flier, the eye charging (0-11) and flaring
    with the sight line (8-11), strikes at 12 with a jolt, holds the beam (to 17), recovers."""
    c = attack_clip("tracking_laser", 12, 6, 12)
    fl = beat("attack.tracking_laser", "flare", (8,))[0]
    hipT = T((0, (0, 0, 0)), (fl, (0, -2.2, 1.2)), (12, (0, -2.8, 1.6), "snap"), (17, (0, -2.6, 1.4)), (30, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (fl, (-5, 0, 0)), (12, (-7, 0, 0), "snap"), (17, (-6, 0, 0)), (30, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 12, 13, 16, 18, 0.3, 21), 0)), body_rot=v3(bodyT),
                 knee_out=lambda t: 6 * env(t, tk(2), tk(10), tk(18), tk(28)))
    c.rot("torso", K((0, (0, 0, 0)), (fl, (-14, 0, 0)), (11, (-15, 0, 0)), (12, (-20, 0, 0), "snap"), (17, (-18, 0, 0)),
                     (30, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (tremor(t, 12, 13, 16, 18, 1.0, 26), 0, 0))
    sym(c, "{}_arm", (0, (0, 0, 0)), (fl, (18, 0, 30)), (12, (26, 0, 36), "snap"), (17, (24, 0, 34)), (30, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (fl, (-36, 0, 0)), (12, (-20, 0, 0), "snap"), (30, (0, 0, 0)))
    sym(c, "{}_pauldron", (0, (0, 0, 0)), (fl, (-1.4, 2.0, 0.6)), (12, (-2.6, 3.2, 1.4), "snap"), (17, (-2.4, 3.0, 1.2)),
        (30, (0, 0, 0)), pos=True)
    sym(c, "{}_pauldron", (0, (0, 0, 0)), (12, (-14, 0, 16), "snap"), (17, (-12, 0, 14)), (30, (0, 0, 0)))
    visor(c, ((0, 1.0), (3, 1.0), (fl, 1.5), (19, 1.5), (28, 1.0)))
    eye(c, ((0, 1.0), (fl, 1.25), (11, 1.6, "in"), (12, 1.5, "snap"), (17, 1.5), (28, 1.0)))
    c.rot("masts", K((0, (0, 0, 0)), (fl, (-12, 0, 0)), (12, (8, 0, 0), "snap"), (17, (6, 0, 0)), (30, (0, 0, 0))))
    return finish(c)


def anim_stomp():
    """stomp 16+4+12 = 32: shifts its weight onto the left leg and hauls the right knee high, arms out for balance
    (0-13), stamps at 16 (the shockwave), sunk into it through the active window, recovers."""
    c = attack_clip("stomp", 16, 4, 12)
    hipT = T((0, (0, 0, 0)), (6, (1.6, 0.2, 0.4)), (13, (1.8, 0.6, 1.0)), (14, (1.8, 0.6, 1.0)), (16, (0.4, -3.0, -0.8), "in3"),
             (18, (0.4, -3.4, -0.9), "out"), (24, (0.4, -2.8, -0.6)), (32, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (6, (0, 0, 4)), (13, (-4, 0, 5)), (16, (6, 0, 0), "in3"), (24, (5, 0, 0)), (32, (0, 0, 0)))
    rT = T((0, (0, 0, 0)), (3, (0, 0.6, 0)), (12, (0, 10.0, -3.0), "out"), (14, (0, 10.4, -3.2)), (16, (0, 0, -1.6), "in3"),
           (26, (0, 0, -1.6)), (31, (0, 0, 0)))
    rP = T((0, (0, 0, 0)), (12, (12, 0, 0)), (14, (14, 0, 0)), (16, (0, 0, 0), "in3"), (32, (0, 0, 0)))

    def feet(t):
        k = t / 0.05
        r = np.array(rT(t), float)
        if 26 < k < 31:
            r[1] += 1.6 * math.sin(math.pi * (k - 26) / 5)
        return {"right": (tuple(r), tuple(rP(t))), "left": ((0, 0, 0), (0, 0, 0))}
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 16, 17, 18, 22, 0.6, 30), 0)), body_rot=v3(bodyT), feet=feet,
                 knee_out=lambda t: 4 * env(t, tk(14), tk(16), tk(24), tk(32)))
    c.rot("torso", K((0, (0, 0, 0)), (6, (-4, 0, 0)), (13, (-10, 0, 0)), (14, (-10, 0, 0)), (16, (11, 0, 0), "in3"),
                     (18, (12, 0, 0), "out"), (24, (10, 0, 0)), (32, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (tremor(t, 16, 16.5, 18, 22, 1.6, 26), tremor(t, 16, 16.5, 18, 22, 0.8, 21, 2), 0))
    sym(c, "{}_arm", (0, (0, 0, 0)), (6, (-14, 0, 20)), (13, (-30, 0, 40)), (14, (-32, 0, 42)), (16, (14, 0, 10), "in3"),
        (24, (12, 0, 8)), (32, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (13, (-50, 0, 0)), (16, (-10, 0, 0), "in3"), (32, (0, 0, 0)))
    sym(c, "{}_pauldron", (0, (0, 0, 0)), (13, (-0.6, 2.2, 0)), (16, (0, -1.6, 0), "in3"), (19, (0, 1.0, 0), "out"),
        (32, (0, 0, 0)), pos=True)
    eye(c, ((0, 1.0), (13, 1.15), (16, 1.35, "snap"), (24, 1.25), (32, 1.0)))
    c.rot("masts", K((0, (0, 0, 0)), (13, (-6, 0, 0)), (16, (14, 0, 0), "in3"), (19, (-4, 0, 0)), (32, (0, 0, 0))))
    return finish(c)


def anim_sweep_laser():
    """sweep_laser 16+20+14 = 50: crouches low and turns its torso to its left, aiming the eye at the ground (0-15),
    fires at 16 and swings the torso round through the half circle as the beam turns (16-35, linear: the beam's 9
    degrees a tick), straightens and recovers."""
    c = attack_clip("sweep_laser", 16, 20, 14)
    end = beat("attack.sweep_laser", "sweep_end", (35,))[0]
    yawT = T((0, (0, 0, 0)), (12, (0, -0.95, 0)), (16, (0, -1.0, 0)), (end, (0, 1.0, 0), "lin"), (end + 3, (0, 1.0, 0)),
             (48, (0, 0, 0)))
    yaw = lambda t: float(yawT(t)[1])
    hipT = T((0, (0, 0, 0)), (12, (0, -4.0, 0.6)), (16, (0, -4.2, 0.4)), (end, (0, -4.2, 0.4)), (48, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 16, 18, end - 2, end, 0.25, 21), 0)),
                 body_rot=v3(lambda t: (5 * env(t, tk(4), tk(12), tk(end + 2), tk(48)), 16 * yaw(t), 0)),
                 knee_out=lambda t: 8 * env(t, tk(4), tk(12), tk(end + 2), tk(48)))
    c.f("torso", "rotation", lambda t: (14 * env(t, tk(4), tk(12), tk(end + 2), tk(48)) + tremor(t, 16, 18, end - 2, end, 0.6, 26),
                                        64 * yaw(t), 0))
    sym(c, "{}_arm", (0, (0, 0, 0)), (12, (-10, 0, 36)), (end, (-10, 0, 34)), (48, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (12, (-34, 0, 0)), (end, (-34, 0, 0)), (48, (0, 0, 0)))
    sym(c, "{}_pauldron", (0, (0, 0, 0)), (12, (-1.6, 2.0, 0.4)), (end, (-1.6, 2.0, 0.4)), (48, (0, 0, 0)), pos=True)
    sym(c, "{}_pauldron", (0, (0, 0, 0)), (12, (-10, 0, 14)), (end, (-10, 0, 14)), (48, (0, 0, 0)))
    visor(c, ((0, 1.0), (6, 1.0), (14, 1.5), (end + 2, 1.5), (46, 1.0)))
    eye(c, ((0, 1.0), (14, 1.35), (16, 1.5, "snap"), (end, 1.45), (46, 1.0)))
    c.f("eye", "scale", lambda t: (1 + 0.05 * math.sin(t * 70) * env(t, tk(16), tk(17), tk(end - 1), tk(end + 1)),) * 3)
    c.rot("masts", K((0, (0, 0, 0)), (12, (-6, 0, 0)), (16, (8, 0, 0), "snap"), (end, (8, 0, 0)), (48, (0, 0, 0))))
    return finish(c)


def anim_mortar_salvo():
    """mortar_salvo 14+41+12 = 67: braces itself, crouching forward with both fists planted on the ground before it and
    its masts tilted back (0-13); a shell leaves its back at each launch (14, 18, ... 34): the masts kick and the body
    jolts; it holds the brace while they land (to 54), pushes up and recovers."""
    c = attack_clip("mortar_salvo", 14, 41, 12)
    launches = beat("attack.mortar_salvo", "launches", (14, 18, 22, 26, 30, 34))
    beat("attack.mortar_salvo", "landings", (34, 38, 42, 46, 50, 54))
    kick = lambda t: sum(pulse(t, k, 1, 3) for k in launches)
    hipT = T((0, (0, 0, 0)), (11, (0, -6.0, 1.6)), (13, (0, -6.2, 1.6)), (54, (0, -6.0, 1.6)), (60, (0, -3.0, 0.8)), (67, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (11, (12, 0, 0)), (54, (12, 0, 0)), (67, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -0.5 * kick(t), 0.3 * kick(t))), body_rot=v3(bodyT),
                 knee_out=lambda t: 10 * env(t, tk(3), tk(11), tk(56), tk(65)))
    c.rot("torso", K((0, (0, 0, 0)), (11, (16, 0, 0)), (54, (16, 0, 0)), (60, (6, 0, 0)), (67, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (1.6 * kick(t), 0, 0))
    hits = {s: solve(c, 13, s, MP((-15.0, 2.2, -13.0), s), (-40, 0, 8, -20)) for s, _ in SIDES}
    for s, nm in SIDES:
        h = hits[s]
        c.rot(f"{nm}_arm", K((0, (0, 0, 0)), (6, M((-34, 0, 14), s)), (13, tuple(h.arm), "in"), (54, tuple(h.arm)),
                             (61, M((-14, 0, 8), s)), (67, (0, 0, 0))))
        c.rot(f"{nm}_forearm", K((0, (0, 0, 0)), (6, (-30, 0, 0)), (13, tuple(h.fore), "in"), (54, tuple(h.fore)),
                                 (61, (-16, 0, 0)), (67, (0, 0, 0))))
    sym(c, "{}_pauldron", (0, (0, 0, 0)), (11, (-1.0, 2.4, 1.6)), (54, (-1.0, 2.4, 1.6)), (67, (0, 0, 0)), pos=True)
    c.rot("masts", K((0, (0, 0, 0)), (11, (-40, 0, 0)), (54, (-40, 0, 0)), (62, (0, 0, 0))))
    c.f("masts", "rotation", lambda t: (14 * kick(t), 0, 0))
    eye(c, ((0, 1.0), (11, 1.2), (54, 1.2), (65, 1.0)))
    return finish(c)


def anim_charge():
    """charge 10+14+14 = 38 (from stage 2): drops into a crouch with its right shoulder forward, the right arm tucked
    against it (0-9), bursts off at 10 and runs the line, leaning into a shoulder bash, legs pumping, the torso
    counter-turning and the left arm driving with each stride (10-23), then brakes: it plants its feet and skids,
    rocked back as they bite (24-25), pitched forward again by its own weight (28), and straightens into the stage-2
    stance (38)."""
    c = attack_clip("charge", 10, 14, 14, ends=(6, 30))
    end = beat("attack.charge", "dash_end", (23,))[0]
    hipT = T((0, (0, 0, 0)), (8, (0, -4.0, 1.4)), (10, (0, -2.6, -2.0), "snap"), (end, (0, -2.8, -2.0)), (end + 2, (0, -4.2, 1.2), "out"),
             (end + 5, (0, -3.4, -0.4), "io"), (30, (0, -2.0, 0.2)), (38, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (8, (10, -10, 0)), (10, (18, -14, 0), "snap"), (end, (18, -12, 0)), (end + 2, (-5, -8, 0), "out"),
              (end + 5, (9, -5, 0), "io"), (30, (3, -2, 0)), (38, (0, 0, 0)))
    run = lambda t: env(t, tk(10), tk(11), tk(end), tk(end + 2))

    def feet(t):
        k = t / 0.05
        r = rk.step_arc(k, 1, 7, (0, 0, 0), (0, 0, 5.0), 2.4)
        lz = rk.step_arc(k, 2, 7, (0, 0, 0), (0, 0, -3.0), 2.0)
        if k > end:
            r = rk.step_arc(k, end + 1, end + 6, (0, 0, 5.0), (0, 0, 0), 2.4)
            lz = rk.step_arc(k, end + 3, end + 8, (0, 0, -3.0), (0, 0, 0), 2.0)
        f = (k - 10) / 7.0
        g = run(t)
        # each foot runs a loop: back along the ground (z rising, planted) and forward through the air (z falling,
        # lifted), up highest as it passes under the hip; a stride of 7 ticks, the feet half a stride apart
        r = np.asarray(r, float) + g * np.array([0, 3.2 * max(0.0, math.cos(TAU * f + 1.2)), -6.0 * math.sin(TAU * f + 1.2) - 5.0])
        lz = np.asarray(lz, float) + g * np.array([0, 3.2 * max(0.0, -math.cos(TAU * f + 1.2)), 6.0 * math.sin(TAU * f + 1.2) + 3.0])
        return {"right": (tuple(r), (0, 0, 0)), "left": (tuple(lz), (0, 0, 0))}
    # the hips lowest over each planted foot's mid-stance (as the other foot passes under them in the air)
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -0.8 * run(t) * abs(math.cos(TAU * (t / 0.05 - 10) / 7.0 + 1.2)), 0)),
                 body_rot=v3(bodyT), feet=feet, knee_out=lambda t: 4 * env(t, tk(2), tk(8), tk(28), tk(36)))
    c.rot("torso", K((0, (0, 0, 0)), (8, (16, -14, 0)), (10, (26, -16, 0), "snap"), (end, (24, -14, 0)), (end + 2, (2, -10, 0), "out"),
                     (end + 5, (15, -6, 0), "io"), (30, (6, -2, 0)), (38, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (tremor(t, 10, 11, end - 1, end + 1, 0.8, 13), 0, 0))
    # the run: the torso counter-turns with each stride and the free arm drives against the legs (the bashing arm stays
    # tucked, pumping a little): stride is 1 as the right foot reaches farthest forward (landing), -1 the left
    stride = lambda t: math.sin(TAU * (t / 0.05 - 10) / 7.0 + 1.2) * run(t)
    c.f("torso", "rotation", lambda t: (1.5 * abs(stride(t)), 6.0 * stride(t), 2.0 * stride(t)))
    c.f("left_arm", "rotation", lambda t: M((-28.0 * stride(t), 0, 0), 1))
    c.f("left_forearm", "rotation", lambda t: (-14.0 * max(0.0, stride(t)), 0, 0))
    c.f("right_arm", "rotation", lambda t: (8.0 * stride(t), 0, 0))
    c.rot("right_arm", K((0, (0, 0, 0)), (8, (-36, 20, 10)), (10, (-58, 22, 16), "snap"), (end, (-54, 20, 14)), (27, (-20, 6, 6)),
                         (38, (0, 0, 0))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (8, (-62, 0, 0)), (10, (-70, 0, 0), "snap"), (end, (-68, 0, 0)), (27, (-30, 0, 0)),
                             (38, (0, 0, 0))))
    c.rot("left_arm", K((0, (0, 0, 0)), (8, M((30, 0, 12), 1)), (10, M((40, -8, 14), 1), "snap"), (end, M((36, -6, 12), 1)),
                        (27, M((10, 0, 6), 1)), (38, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (8, (-40, 0, 0)), (10, (-28, 0, 0), "snap"), (38, (0, 0, 0))))
    c.pos("right_pauldron", K((0, (0, 0, 0)), (8, (0.6, -0.4, -2.0)), (10, (1.0, -1.0, -4.0), "snap"), (end, (1.0, -1.0, -3.6)),
                              (38, (0, 0, 0))))
    c.rot("right_pauldron", K((0, (0, 0, 0)), (10, (24, 0, 6), "snap"), (end, (22, 0, 6)), (38, (0, 0, 0))))
    c.pos("left_pauldron", K((0, (0, 0, 0)), (10, (0, 1.0, 3.0), "snap"), (end, (0, 1.0, 3.0)), (38, (0, 0, 0))))
    eye(c, ((0, 1.0), (8, 1.2), (10, 1.35, "snap"), (end, 1.3), (34, 1.0)))
    c.rot("masts", K((0, (0, 0, 0)), (8, (-6, 0, 0)), (10, (22, 0, 0), "snap"), (end, (18, 0, 0)), (38, (0, 0, 0))))
    return finish(c)


def anim_shield_drones():
    """shield_drones 16+6+12 = 34 (from stage 2): spreads and raises its arms, its masts tipping back, calling (0-13),
    thrusts them up at 16 as two drones rise from its back, holds (to 22), lowers them into the stage-2 stance."""
    c = attack_clip("shield_drones", 16, 6, 12, ends=(8, 24))
    hipT = T((0, (0, 0, 0)), (12, (0, -2.4, 0.4)), (16, (0, 0.6, -0.2), "snap"), (22, (0, 0.4, 0)), (34, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (12, (4, 0, 0)), (16, (-5, 0, 0), "snap"), (22, (-4, 0, 0)), (34, (0, 0, 0)))
    legs().apply(c, hip=v3(hipT), body_rot=v3(bodyT), knee_out=lambda t: 5 * env(t, tk(4), tk(12), tk(16), tk(24)))
    c.rot("torso", K((0, (0, 0, 0)), (12, (8, 0, 0)), (16, (-12, 0, 0), "snap"), (22, (-10, 0, 0)), (34, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (tremor(t, 16, 17, 20, 23, 0.8, 22), 0, 0))
    sym(c, "{}_arm", (0, (0, 0, 0)), (8, (-20, 0, 56)), (12, (-24, 0, 88)), (16, (-30, 0, 112), "snap"), (22, (-28, 0, 108)),
        (34, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (12, (-30, 0, 0)), (16, (-8, 0, 0), "snap"), (22, (-10, 0, 0)), (34, (0, 0, 0)))
    sym(c, "{}_pauldron", (0, (0, 0, 0)), (12, (-3.0, 5.0, -1.0)), (16, (-3.6, 10.0, -2.0), "snap"), (22, (-3.4, 9.4, -1.8)),
        (34, (0, 0, 0)), pos=True)
    sym(c, "{}_pauldron", (0, (0, 0, 0)), (12, (0, 0, -12)), (16, (0, 0, -20), "snap"), (22, (0, 0, -18)), (34, (0, 0, 0)))
    c.rot("masts", K((0, (0, 0, 0)), (12, (-18, 0, 0)), (16, (-30, 0, 0), "snap"), (22, (-26, 0, 0)), (34, (0, 0, 0))))
    eye(c, ((0, 1.0), (12, 1.2), (16, 1.4, "snap"), (22, 1.3), (32, 1.0)))
    visor(c, ((0, 1.0), (12, 1.3), (16, 1.5, "snap"), (24, 1.4), (32, 1.0)))
    return finish(c)


def anim_overload():
    """overload (ultimate) 20+60+16 = 96 (stage 3): hunches and draws its arms in over its core, trembling harder as
    the eye gathers light (0-19), bursts open at 20, arms flung wide, and holds the low beam braced and shaking while
    the beam (and the whole Construct with it) turns once round (20-79), lowers its arms and recovers."""
    c = attack_clip("overload", 20, 60, 16, ends=(14, 84))
    end = beat("attack.overload", "turn_end", (79,))[0]
    hipT = T((0, (0, 0, 0)), (17, (0, -5.0, 0.8)), (20, (0, -4.0, -0.4), "snap"), (end, (0, -4.4, -0.2)), (96, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (17, (8, 0, 0)), (20, (3, 0, 0), "snap"), (end, (4, 0, 0)), (96, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 4, 17, 18, 20, 0.4, 21) + tremor(t, 20, 22, end - 2, end + 1, 0.3, 19), 0)),
                 body_rot=v3(bodyT), knee_out=lambda t: 10 * env(t, tk(4), tk(17), tk(end + 2), tk(92)))
    c.rot("torso", K((0, (0, 0, 0)), (17, (22, 0, 0)), (20, (6, 0, 0), "snap"), (24, (12, 0, 0)), (end, (12, 0, 0)), (96, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (tremor(t, 4, 17, 18, 20, 1.8, 21) + tremor(t, 20, 21, end - 2, end + 1, 0.7, 17, 2),
                                        tremor(t, 4, 17, 18, 20, 1.0, 19, 5), 0))
    sym(c, "{}_arm", (0, (0, 0, 0)), (6, (-30, 0, 12)), (17, (-50, 0, 2)), (20, (-14, 0, 74), "snap"), (24, (-10, 0, 66)),
        (end, (-10, 0, 64)), (96, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (6, (-50, 0, 0)), (17, (-78, 0, 0)), (20, (-8, 0, 0), "snap"), (24, (-16, 0, 0)),
        (end, (-18, 0, 0)), (96, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((tremor(t, 4, 17, 18, 20, 2.0, 23, s), 0, 0), s))
    sym(c, "{}_pauldron", (0, (0, 0, 0)), (17, (0.8, 0.4, -1.0)), (20, (-4.0, 3.4, 0.6), "snap"), (end, (-3.6, 3.0, 0.6)),
        (96, (0, 0, 0)), pos=True)
    sym(c, "{}_pauldron", (0, (0, 0, 0)), (17, (8, 0, -8)), (20, (-6, 0, 24), "snap"), (end, (-4, 0, 20)), (96, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_pauldron", "position", lambda t, s=s: (0, tremor(t, 20, 22, end - 2, end + 1, 0.3, 17, 3 + s), 0))
    visor(c, ((0, 1.0), (10, 1.5), (end + 2, 1.5), (92, 1.0)))
    eye(c, ((0, 1.0), (12, 0.8), (17, 1.3, "in"), (19, 1.6, "in"), (20, 1.7, "snap"), (end, 1.6), (92, 1.0)))
    c.f("eye", "scale", lambda t: (1 + 0.07 * math.sin(t * 60) * env(t, tk(20), tk(21), tk(end - 1), tk(end + 1)),) * 3)
    c.rot("masts", K((0, (0, 0, 0)), (17, (-14, 0, 0)), (20, (16, 0, 0), "snap"), (end, (14, 0, 0)), (96, (0, 0, 0))))
    return finish(c)


def anim_self_repair():
    """self_repair 10+80+14 = 104 (stage 3): drops to its right knee, its right fist on the ground, and sends its
    shoulder plates off its shoulders to hover in front of its chest, their rune circles on the core (0-9); kneels there,
    visor half shut, while they beam into it (10-89: SentinelConstruct.REPAIR_*, measured on every tick of the channel);
    the plates go back and it rises into the stage-3 stance."""
    c = attack_clip("self_repair", 10, 80, 14, ends=(8, 94))
    end = beat("attack.self_repair", "repair_end", (89,))[0]
    hipT = T((0, (0, 0, 0)), (8, (0, -7.6, 1.0)), (end, (0, -7.6, 1.0)), (98, (0, -2.0, 0.4)), (104, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (8, (-2, 0, 0)), (end, (-2, 0, 0)), (104, (0, 0, 0)))

    def feet(t):
        k = t / 0.05
        kf = kneel_feet(t, right=(1, 7, end + 4, 100))
        lz = rk.step_arc(k, 2, 7, (0, 0, 0), (0.6, 0, -5.0), 2.0)
        if k > end + 1:
            lz = rk.step_arc(k, end + 6, 102, (0.6, 0, -5.0), (0, 0, 0), 2.0)
        return {"right": kf["right"], "left": (tuple(lz), (0, 0, 0))}
    legs().apply(c, hip=v3(hipT), body_rot=v3(bodyT), feet=feet, knee_out=lambda t: 6 * env(t, tk(2), tk(8), tk(end + 2), tk(100)))
    c.rot("torso", K((0, (0, 0, 0)), (8, (-4, 0, 0)), (end, (-4, 0, 0)), (104, (0, 0, 0))))
    # the right fist on the ground beside the knee; the left forearm across the left knee
    brace = solve(c, 10, -1, (-16.0, 2.6, -4.0), (-10, 0, 10, -20))
    c.rot("right_arm", K((0, (0, 0, 0)), (8, tuple(brace.arm)), (end, tuple(brace.arm)), (100, (-6, 0, 4)), (104, (0, 0, 0))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (8, tuple(brace.fore)), (end, tuple(brace.fore)), (100, (-10, 0, 0)), (104, (0, 0, 0))))
    c.rot("left_arm", K((0, (0, 0, 0)), (8, M((-12, 0, 22), 1)), (end, M((-12, 0, 22), 1)), (104, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (8, (-26, 0, 0)), (end, (-26, 0, 0)), (104, (0, 0, 0))))
    # the plates: turned to face the core, then placed so their rune circles sit on SentinelConstruct.REPAIR_*
    for s, nm in SIDES:
        c.rot(f"{nm}_pauldron", K((0, (0, 0, 0)), (8, M((-84, -26, 0), s)), (end, M((-84, -26, 0), s)), (end + 8, (0, 0, 0)),
                                 (104, (0, 0, 0))))
    hold = list(range(8, end + 1, 2)) + ([end] if (end - 8) % 2 else [])
    for s, nm in SIDES:
        offs = [(k, tuple(place(c, k, f"{nm}_pauldron", CIRCLE[nm], REPAIR[nm]))) for k in hold]
        c.pos(f"{nm}_pauldron", K((0, (0, 0, 0)), (3, MP((-1.0, 2.0, -1.0), s)), *[(k, o, "out" if k == 8 else "lin") for k, o in offs],
                                  (end + 8, MP((-1.0, 2.0, -1.0), s)), (104, (0, 0, 0))))
    visor(c, ((0, 1.0), (8, 0.45), (end, 0.45), (100, 1.0)))
    eye(c, ((0, 1.0), (8, 0.8), (end, 0.8), (100, 1.0)))
    c.f("eye", "scale", lambda t: (1 + 0.08 * math.sin(TAU * (t - tk(10)) / 0.8) * env(t, tk(10), tk(14), tk(end - 4), tk(end)),) * 3)
    c.rot("masts", K((0, (0, 0, 0)), (8, (-10, 0, 0)), (end, (-10, 0, 0)), (104, (0, 0, 0))))
    repair_check(c, 10, end)
    return finish(c)


# How far the repair's plates and core may be from SentinelConstruct.REPAIR_* through the channel (model pixels).
REPAIR_TOL = 0.8


def repair_check(c, first, last):
    """The plates' rune circles on REPAIR_RIGHT / REPAIR_LEFT and the core on REPAIR_CORE on every tick of the channel."""
    worst = (0.0, "", 0)
    for k in range(first, last + 1):
        for nm in ("right", "left"):
            d = float(np.linalg.norm(rk.world_point(rig(), c, tk(k), f"{nm}_pauldron", CIRCLE[nm]) - REPAIR[nm]))
            worst = max(worst, (d, nm, k))
        d = float(np.linalg.norm(rk.world_point(rig(), c, tk(k), "torso", CORE_ON_TORSO) - REPAIR_CORE))
        worst = max(worst, (d, "core", k))
    print(f"  {c.name}: worst repair point off by {worst[0]:.2f} ({worst[1]} at tick {worst[2]})")
    assert worst[0] <= REPAIR_TOL, f"{c.name}: the {worst[1]} leaves its REPAIR point by {worst[0]:.2f} at tick {worst[2]}"


def short_check(c, shorts):
    """Each short circuit's flash point (SentinelConstruct.DEATH_SHORT_AT, exported) on its part as the clip shows it then."""
    worst = (0.0, "", 0)
    for (part, bone, p), beat in zip(SHORTS, shorts):
        k = beat + SHORT_FLASH
        d = float(np.linalg.norm(rk.world_point(rig(), c, tk(k), bone, p) - np.array(TIMINGS.point("death_short_" + part))))
        worst = max(worst, (d, part, k))
    print(f"  {c.name}: worst short circuit off its part by {worst[0]:.2f} ({worst[1]} at tick {worst[2]})")
    assert worst[0] <= REPAIR_TOL, f"{c.name}: the {worst[1]}'s short circuit flashes {worst[0]:.2f} off it at tick {worst[2]}"


# ------------------------------------------------------------------------------------------------ scenes

# A kneeling foot: on its toes, the heel up (its pitch, degrees), the knee just on the ground with the hip about 7.6 down.
KNEEL_PITCH = 76


def kneel_feet(t, right=None, left=None):
    """Feet for kneeling: each side (t0, t1) steps its ankle back and tips the foot onto its toes (the knee comes down
    with the hip), or None to keep it planted; ``(t0, t1, t2, t3)`` also steps back up."""
    k = t / 0.05
    out = {}
    for nm, spec, off in (("right", right, (-0.4, 5.0, 7.8)), ("left", left, (0.4, 5.0, 7.8))):
        if spec is None:
            out[nm] = ((0, 0, 0), (0, 0, 0))
            continue
        a, b = spec[0], spec[1]
        p = rk.step_arc(k, a, b, (0, 0, 0), off, 2.0)
        pitch = KNEEL_PITCH * min(1.0, max(0.0, (k - a) / (b - a)))
        if len(spec) > 2 and k > spec[2]:
            p = rk.step_arc(k, spec[2], spec[3], off, (0, 0, 0), 2.0)
            pitch = KNEEL_PITCH * (1 - min(1.0, max(0.0, (k - spec[2]) / (spec[3] - spec[2]))))
        out[nm] = (tuple(p), (pitch, 0, 0))
    return out


def anim_stagger():
    """stagger (50): rocked back (0-4), sinks onto its right knee, the right fist on the ground and the left forearm on
    its knee, head hanging, visor half shut, twitching (4-38), pushes back up (38-50)."""
    assert TIMINGS.scene("stagger") == 50, "stagger: authored for 50 ticks"
    c = Clip("stagger", tk(TIMINGS.scene("stagger")))
    hipT = T((0, (0, 0, 0)), (4, (0, -0.6, 2.0), "out"), (12, (0.6, -7.4, 1.0)), (38, (0.6, -7.0, 1.0)), (48, (0, -0.4, 0)),
             (50, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (4, (-6, 0, 0), "out"), (12, (8, -6, 2)), (38, (8, -6, 2)), (48, (1, 0, 0)), (50, (0, 0, 0)))
    twitch = lambda t: sum(pulse(t, a, 1, 4) for a in (17, 26, 33))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -0.4 * twitch(t), 0)), body_rot=v3(bodyT),
                 feet=lambda t: kneel_feet(t, right=(3, 10, 39, 47)),
                 knee_out=lambda t: 6 * env(t, tk(4), tk(12), tk(38), tk(48)))
    c.rot("torso", K((0, (0, 0, 0)), (4, (-14, 0, 0), "out"), (12, (20, -6, 4)), (38, (18, -6, 4)), (48, (2, 0, 0)), (50, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (3 * twitch(t), 2 * shake(t, 9, 1.0, 2) * env(t, tk(12), tk(16), tk(34), tk(38)), 0))
    c.rot("head", K((0, (0, 0, 0)), (4, (-16, 0, 0), "out"), (12, (20, 0, 6)), (38, (18, 0, 6)), (42, (-4, 0, 0)), (50, (0, 0, 0))))
    c.f("head", "rotation", lambda t: (0, 6 * math.sin(TAU * (t - tk(18)) / 1.1) * env(t, tk(18), tk(24), tk(32), tk(38)), 0))
    fist_r = solve(c, 12, -1, (-16.0, 2.2, -9.0), (-20, 0, 8, -20))
    fist_l = solve(c, 12, 1, (18.0, 2.2, -7.0), (-20, 0, 16, -20))
    c.rot("right_arm", K((0, (0, 0, 0)), (4, (24, 0, 34), "out"), (12, tuple(fist_r.arm)), (38, tuple(fist_r.arm)), (48, (-4, 0, 2)),
                         (50, (0, 0, 0))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (4, (-20, 0, 0)), (12, tuple(fist_r.fore)), (38, tuple(fist_r.fore)), (50, (0, 0, 0))))
    c.rot("left_arm", K((0, (0, 0, 0)), (4, M((24, 0, 34), 1), "out"), (12, tuple(fist_l.arm)), (38, tuple(fist_l.arm)),
                        (48, M((-4, 0, 2), 1)), (50, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (4, (-20, 0, 0)), (12, tuple(fist_l.fore)), (38, tuple(fist_l.fore)), (50, (0, 0, 0))))
    sym(c, "{}_pauldron", (0, (0, 0, 0)), (4, (-0.6, 1.4, 0), "out"), (12, (-0.4, -2.4, 0.4)), (38, (-0.4, -2.2, 0.4)), (47, (0, 0, 0)),
        pos=True)
    sym(c, "{}_pauldron", (0, (0, 0, 0)), (12, (6, 0, 16)), (38, (6, 0, 14)), (47, (0, 0, 0)))
    visor(c, ((0, 1.0), (4, 1.4), (12, 0.5), (38, 0.5), (46, 1.0)))
    eye(c, ((0, 1.0), (4, 1.3), (12, 0.6), (38, 0.6), (46, 1.0)))
    c.f("eye", "scale", lambda t: (1 - 0.35 * twitch(t),) * 3)
    c.rot("masts", K((0, (0, 0, 0)), (4, (-10, 0, 0)), (12, (16, 0, 0)), (38, (14, 0, 0)), (48, (0, 0, 0))))
    return finish(c)


def _stage_feet(a, b, step_at=(6, 9)):
    """Feet from stage ``a``'s stance to stage ``b``'s, each foot lifted as it moves (ticks step_at .. + 6)."""
    A, B = POSE[a], POSE[b]
    tr = T((0, (A["fx"],) + tuple(A["fz"])), (step_at[0], (A["fx"],) + tuple(A["fz"])), (step_at[1] + 6, (B["fx"],) + tuple(B["fz"])),
           (70, (B["fx"],) + tuple(B["fz"])))

    def f(t):
        fx, rz, lz = tr(t)
        out = stance(fx, (rz, lz))
        k = t / 0.05
        for nm, o in (("right", step_at[0]), ("left", step_at[1])):
            y = 2.4 * math.sin(math.pi * min(1, max(0, (k - o) / 6)))
            p0 = out[nm][0]
            out[nm] = ((p0[0], y, p0[2]), (0, 0, 0))
        return out
    return f


def _posed(c, p, keys, chan="torso"):
    """Stage ``p``'s base value of a channel (torso, arm, fore, pauld) for the last keys of a stage change."""
    return POSE[p][chan]


def anim_phase2():
    """phase2 (70): jolted by the surge (0-3), hunches with its arms drawn in while the cannons, vambraces and reactors
    grow out (3-10), rears up, chest out, arms flung down and out, the plates and their new cannons rising high (10-18),
    holds it shaking (to 44), settles into the braced stage-2 stance (44-60)."""
    assert TIMINGS.scene("transition", "cinematic") == 70, "phase2: authored for a 70-tick stage change"
    c = Clip("phase2", tk(70))
    a, b = POSE[0], POSE[1]
    trem = lambda t: tremor(t, 16, 20, 42, 48, 1.0, 20)
    hipT = T((0, a["hip"]), (3, (0, 0.4, 1.2), "out"), (10, (0, -4.0, 0.8)), (18, (0, -0.6, 0.2), "out"), (44, (0, -0.8, 0.2)),
             (60, b["hip"]), (70, b["hip"]))
    bodyT = T((0, a["body"]), (3, (-5, 0, 0), "out"), (10, (10, 0, 0)), (18, (-5, 0, 0), "out"), (44, (-4, 0, 0)), (60, b["body"]),
              (70, b["body"]))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, 0.4 * trem(t), 0)), body_rot=v3(bodyT), feet=_stage_feet(0, 1),
                 knee_out=lambda t: float(T((0, (a["knee"], 0, 0)), (10, (8, 0, 0)), (44, (6, 0, 0)), (60, (b["knee"], 0, 0)))(t)[0]))
    c.rot("torso", K((0, a["torso"]), (3, (-10, 0, 0), "out"), (10, (20, 0, 0)), (18, (-14, 0, 0), "out"), (44, (-12, 0, 0)),
                     (60, b["torso"]), (70, b["torso"])))
    c.f("torso", "rotation", lambda t: (1.4 * trem(t), shake(t, 16, 1.0, 3) * env(t, tk(16), tk(20), tk(42), tk(48)), 0))
    c.rot("head", K((0, (0, 0, 0)), (3, (-12, 0, 0), "out"), (10, (14, 0, 0)), (18, (-18, 0, 0), "out"), (44, (-16, 0, 0)),
                    (60, (0, 0, 0)), (70, (0, 0, 0))))
    sym(c, "{}_arm", (0, a["arm"]), (3, (8, 0, 30), "out"), (10, (-36, 0, 0)), (18, (16, 0, 48), "out"), (44, (14, 0, 46)),
        (60, b["arm"]), (70, b["arm"]))
    sym(c, "{}_forearm", (0, a["fore"]), (3, (-10, 0, 0), "out"), (10, (-72, 0, 0)), (18, (-16, 0, 0), "out"), (44, (-18, 0, 0)),
        (60, b["fore"]), (70, b["fore"]))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((shake(t, 23, 1.4, s) * env(t, tk(16), tk(20), tk(42), tk(48)), 0, 0), s))
    sym(c, "{}_pauldron", (0, a["pauld"]), (3, (-0.6, 1.0, 0), "out"), (10, (0.6, -1.0, -1.0)), (18, (-2.4, 4.4, 0.4), "out"),
        (44, (-2.2, 4.0, 0.4)), (60, b["pauld"]), (70, b["pauld"]), pos=True)
    sym(c, "{}_pauldron", (0, (0, 0, 0)), (10, (6, 0, -6)), (18, (-8, 0, 16), "out"), (44, (-6, 0, 14)), (60, (0, 0, 0)))
    visor(c, ((0, 1.0), (3, 1.3), (10, 0.6), (18, 1.5, "snap"), (44, 1.5), (60, 1.0)))
    eye(c, ((0, 1.0), (3, 1.3), (10, 0.6), (18, 1.6, "snap"), (44, 1.5), (60, 1.0)))
    c.rot("masts", K((0, (0, 0, 0)), (3, (-8, 0, 0)), (10, (12, 0, 0)), (18, (-16, 0, 0), "out"), (44, (-14, 0, 0)), (60, (0, 0, 0))))
    return finish(c)


def anim_phase3():
    """phase3 (70): the rune ring flares up behind it and slams it forward (0-4), it rears up and throws its arms up into
    a V, its plates rising and spinning once round on their circles (4-16), drops into a crouched battle stance, fists
    forward (16-24), holds it shaking (to 44), settles into the stage-3 crouch (44-60)."""
    assert TIMINGS.scene("transition", "cinematic") == 70, "phase3: authored for a 70-tick stage change"
    c = Clip("phase3", tk(70))
    a, b = POSE[1], POSE[2]
    trem = lambda t: tremor(t, 20, 24, 42, 48, 1.0, 20)
    hipT = T((0, a["hip"]), (4, (0, -5.0, 0.6), "snap"), (14, (0, -0.8, 0.2), "out"), (22, (0, -4.6, 0.8)), (44, (0, -4.4, 0.8)),
             (60, b["hip"]), (70, b["hip"]))
    bodyT = T((0, a["body"]), (4, (12, 0, 0), "snap"), (14, (-6, 0, 0), "out"), (22, (6, 0, 0)), (44, (6, 0, 0)), (60, b["body"]),
              (70, b["body"]))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, 0.4 * trem(t), 0)), body_rot=v3(bodyT), feet=_stage_feet(1, 2, (8, 11)),
                 knee_out=lambda t: float(T((0, (a["knee"], 0, 0)), (14, (6, 0, 0)), (22, (12, 0, 0)), (44, (12, 0, 0)),
                                            (60, (b["knee"], 0, 0)))(t)[0]))
    c.rot("torso", K((0, a["torso"]), (4, (24, 0, 0), "snap"), (14, (-16, 0, 0), "out"), (22, (10, 0, 0)), (44, (10, 0, 0)),
                     (60, b["torso"]), (70, b["torso"])))
    c.f("torso", "rotation", lambda t: (1.4 * trem(t), shake(t, 16, 1.0, 3) * env(t, tk(20), tk(24), tk(42), tk(48)), 0))
    c.rot("head", K((0, (0, 0, 0)), (4, (16, 0, 0), "snap"), (14, (-24, 0, 0), "out"), (22, (-6, 0, 0)), (44, (-6, 0, 0)),
                    (60, (0, 0, 0)), (70, (0, 0, 0))))
    sym(c, "{}_arm", (0, a["arm"]), (4, (-52, 0, 12), "snap"), (14, (-20, 0, 120), "out"), (22, (-32, 0, 20)), (44, (-30, 0, 18)),
        (60, b["arm"]), (70, b["arm"]))
    sym(c, "{}_forearm", (0, a["fore"]), (4, (-20, 0, 0), "snap"), (14, (-10, 0, 0), "out"), (22, (-54, 0, 0)), (44, (-52, 0, 0)),
        (60, b["fore"]), (70, b["fore"]))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((shake(t, 23, 1.4, s) * env(t, tk(20), tk(24), tk(42), tk(48)), 0, 0), s))
    sym(c, "{}_pauldron", (0, a["pauld"]), (4, (-0.4, -0.6, -0.6), "snap"), (14, (-3.6, 5.4, 0.4), "out"), (22, (-2.2, 3.2, 0.6)),
        (44, (-2.0, 3.0, 0.6)), (60, b["pauld"]), (70, b["pauld"]), pos=True)
    sym(c, "{}_pauldron", (0, (0, 0, 0)), (4, (0, 0, 0)), (16, (0, 360, -10), "io"), (22, (0, 360, 8)), (44, (0, 360, 6)),
        (60, (0, 360, 0)), (70, (0, 360, 0)))
    visor(c, ((0, 1.0), (4, 0.7), (14, 1.5, "snap"), (44, 1.5), (60, 1.0)))
    eye(c, ((0, 1.0), (4, 0.7), (14, 1.7, "snap"), (22, 1.5), (44, 1.5), (60, 1.0)))
    c.rot("masts", K((0, (0, 0, 0)), (4, (14, 0, 0), "snap"), (14, (-20, 0, 0), "out"), (22, (-10, 0, 0)), (44, (-10, 0, 0)),
                     (60, (0, 0, 0))))
    return finish(c)


def anim_intro():
    """intro (120): it stands powered down, slumped, visor shut, its plates sunk on its shoulders (0-19); power surges
    through it twice (8, 14: a jolt, the eye flickering); it comes online at 20: the visor snaps open, the eye blazes, the
    plates rise onto their circles and it straightens (20-36; risen by 40, the veterans' cut); it scans the arena, the
    head turning left and right (40-80), locks on, raises its fists into a guard as its plates spin once round (80-100),
    settles into the idle (100-120)."""
    assert (TIMINGS.scene("intro", "cinematic"), TIMINGS.scene("intro", "veteran")) == (120, 40), "intro: authored for 120 / 40"
    c = Clip("intro", tk(120))
    surges = TIMINGS.beat("intro", "surges")
    B = TIMINGS.beat("intro", "online")[0]
    assert surges[-1] + 4 <= B and B + 16 <= 40, "intro: the surges come before it comes online, risen by the veterans' 40"
    surge = lambda t: sum(pulse(t, k, 1, 4) for k in surges)
    hipT = T((0, (0, -3.0, 0.6)), (B, (0, -3.0, 0.6)), (B + 2, (0, -2.4, 0.4), "snap"), (B + 14, (0, 0.2, 0)), (B + 18, (0, 0, 0)),
             (84, (0, 0, 0)), (90, (0, -1.4, 0.2)), (100, (0, -1.2, 0.2)), (120, (0, 0, 0)))
    bodyT = T((0, (5, 0, 0)), (B, (5, 0, 0)), (B + 14, (-1, 0, 0)), (B + 18, (0, 0, 0)), (120, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -0.6 * surge(t), 0)), body_rot=v3(bodyT),
                 knee_out=lambda t: float(T((0, (5, 0, 0)), (B, (5, 0, 0)), (B + 16, (0, 0, 0)), (120, (0, 0, 0)))(t)[0]))
    c.rot("torso", K((0, (16, 0, 0)), (B, (16, 0, 0)), (B + 2, (12, 0, 0), "snap"), (B + 12, (-5, 0, 0)), (B + 18, (0, 0, 0)),
                     (44, (0, 0, 0)), (52, (0, -8, 0)), (58, (0, -8, 0)), (68, (0, 8, 0)), (74, (0, 8, 0)), (80, (0, 0, 0)),
                     (88, (5, 0, 0)), (100, (4, 0, 0)), (120, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (-5 * surge(t), 0, 0))
    c.rot("head", K((0, (20, 0, 0)), (B, (20, 0, 0)), (B + 3, (8, 0, 0), "snap"), (B + 10, (-6, 0, 0)), (B + 18, (0, 0, 0)),
                    (44, (0, 0, 0)), (52, (0, -32, 0)), (58, (0, -32, 0)), (68, (0, 32, 0)), (74, (0, 32, 0)), (80, (0, 0, 0)),
                    (88, (-4, 0, 0)), (100, (-2, 0, 0)), (120, (0, 0, 0))))
    c.f("head", "rotation", lambda t: (-6 * surge(t), 0, 2 * shake(t, 11, 1.0, 1) * env(t, 0, tk(2), tk(B - 2), tk(B))))
    sym(c, "{}_arm", (0, (-14, 0, 5)), (B, (-14, 0, 5)), (B + 4, (-8, 0, 6), "out"), (B + 16, (0, 0, 0)), (84, (0, 0, 0)),
        (92, (-16, 0, 8)), (100, (-14, 0, 8)), (120, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (-6, 0, 0)), (B, (-6, 0, 0)), (B + 16, (0, 0, 0)), (84, (0, 0, 0)), (92, (-62, 0, 0)), (100, (-58, 0, 0)),
        (120, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((-4 * surge(t), 0, 3 * surge(t)), s))
    sym(c, "{}_pauldron", (0, (0, -3.6, 0)), (B, (0, -3.6, 0)), (B + 6, (-0.4, 1.0, 0), "out"), (B + 10, (0, 0, 0)), (84, (0, 0, 0)),
        (90, (-0.6, 1.6, 0)), (100, (-0.4, 1.2, 0)), (120, (0, 0, 0)), pos=True)
    sym(c, "{}_pauldron", (0, (0, 0, 12)), (B, (0, 0, 12)), (B + 8, (0, 0, -3), "out"), (B + 12, (0, 0, 0)), (84, (0, 0, 0)),
        (96, (0, 360, 0), "io"), (120, (0, 360, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_pauldron", "position", lambda t: (0, 1.4 * surge(t), 0))
    visor(c, ((0, 0.0), (B, 0.0), (B + 2, 1.5, "snap"), (B + 12, 1.3), (B + 20, 1.0), (84, 1.0), (88, 1.4), (100, 1.2), (114, 1.0)))
    c.f("visor_top", "position", lambda t: (0, 1.6 * surge(t) * (t < tk(B)), 0))   # a crack of light at each surge
    c.f("visor_bottom", "position", lambda t: (0, -1.5 * surge(t) * (t < tk(B)), 0))
    eye(c, ((0, 0.35), (B, 0.35), (B + 1, 1.6, "snap"), (B + 14, 1.0), (52, 1.1), (80, 1.1), (88, 1.35), (100, 1.2), (114, 1.0)))
    c.f("eye", "scale", lambda t: (1 + 1.2 * surge(t) * (1 if t < tk(B) else 0),) * 3)
    c.rot("masts", K((0, (16, 0, 0)), (B, (16, 0, 0)), (B + 4, (-10, 0, 0), "out"), (B + 14, (0, 0, 0)), (84, (0, 0, 0)),
                     (88, (-14, 0, 0), "out"), (100, (-8, 0, 0)), (120, (0, 0, 0))))
    c.f("masts", "rotation", lambda t: (-6 * surge(t), 0, 0))
    return finish(c, ends="end")


def anim_death():
    """death (140, held): rocked by the blow (0-5), shaking; a short circuit at each of its shorts breaks a part loose
    (12: the left plate drops onto its shoulder, 24: the right one, 40: the masts snap back, 56: the head jerks, the eye
    flickering); it sinks onto both knees (14-34), slumps forward onto its fists, the eye dimming (60-78), shudders
    harder as its core overloads (80-95) and flies apart at the overload (96), every piece shrinking away (gone by
    112). Removed at 140."""
    assert TIMINGS.scene("death", "cinematic") == 140, "death: authored for 140 ticks"
    c = Clip("death", tk(140), loop="hold")
    SH = TIMINGS.beat("death", "shorts")
    O = TIMINGS.beat("death", "overload")[0]
    assert len(SH) == 4 and SH[-1] + 6 <= 64 and 80 < O and O + 16 < 140, "death: the beats must fit the clip"
    spasm = lambda t: sum(pulse(t, s, 2, 6) for s in SH)
    build = lambda t: env(t, tk(80), tk(94), tk(O), tk(O + 1))
    burst = lambda t: 0.0 if t < tk(O) else 1 - (1 - min(1.0, (t - tk(O)) / tk(12))) ** 2
    hipT = T((0, (0, 0, 0)), (5, (0, 0.6, 1.6), "out"), (14, (0, -1.4, 0.8)), (34, (0, -7.8, 0.8)), (60, (0, -8.0, 0.6)),
             (78, (0, -8.6, -1.0)), (140, (0, -8.6, -1.0)))
    bodyT = T((0, (0, 0, 0)), (5, (-6, 0, 0), "out"), (34, (4, 0, 2)), (60, (6, 0, 2)), (78, (12, 0, 2)), (140, (12, 0, 2)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -0.6 * spasm(t) + tremor(t, 80, 92, 94, O, 0.6, 24), 0)), body_rot=v3(bodyT),
                 feet=lambda t: kneel_feet(t, right=(16, 26), left=(24, 34)),
                 knee_out=lambda t: 5 * min(1.0, t / tk(30)))
    c.rot("torso", K((0, (0, 0, 0)), (5, (-14, 0, 0), "out"), (14, (8, 0, -3)), (34, (10, 0, 4)), (60, (12, 0, 4)),
                     (78, (26, 0, 4), "in"), (140, (26, 0, 4))))
    c.f("torso", "rotation", lambda t: (4 * spasm(t) + tremor(t, 5, 8, 30, 36, 1.2, 21) + tremor(t, 80, 90, 94, O, 2.0, 26),
                                        tremor(t, 5, 8, 30, 36, 0.8, 17, 3) + tremor(t, 80, 90, 94, O, 1.2, 23, 2), 0))
    c.rot("head", K((0, (0, 0, 0)), (5, (-12, 0, 0), "out"), (14, (6, 0, 0)), (SH[3], (8, 0, 4)), (SH[3] + 2, (-14, 10, -8), "snap"),
                    (SH[3] + 8, (10, -4, 6)), (78, (26, 0, 10), "in"), (140, (26, 0, 10))))
    # fists to the ground before it as it slumps
    kneel = {s: solve(c, 34, s, MP((-17.0, 2.4, -5.0), s), (-14, 0, 16, -20)) for s, _ in SIDES}
    fists = {s: solve(c, 78, s, MP((-16.0, 3.0, -18.0), s), (-50, 0, 10, -20)) for s, _ in SIDES}
    for s, nm in SIDES:
        f, g = fists[s], kneel[s]
        c.rot(f"{nm}_arm", K((0, (0, 0, 0)), (5, M((-26, 0, 30), s), "out"), (14, M((-8, 0, 12), s)), (34, tuple(g.arm)),
                             (60, tuple(g.arm)), (78, tuple(f.arm), "in"), (140, tuple(f.arm))))
        c.rot(f"{nm}_forearm", K((0, (0, 0, 0)), (5, (-36, 0, 0)), (14, (-14, 0, 0)), (34, tuple(g.fore)), (60, tuple(g.fore)),
                                 (78, tuple(f.fore), "in"), (140, tuple(f.fore))))
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((tremor(t, 80, 90, 94, O, 2.0, 23, s), 0, 0), s))
    # the plates' levitation fails: the left drops onto its shoulder at the first short, the right at the second
    for s, nm, at in ((1, "left", SH[0]), (-1, "right", SH[1])):
        c.pos(f"{nm}_pauldron", K((0, (0, 0, 0)), (5, MP((-1.0, 1.6, 0), s), "out"), (at, MP((-0.6, 1.0, 0), s)),
                                  (at + 6, MP((-1.4, -4.8, 0.6), s), "in"), (at + 8, MP((-1.4, -4.0, 0.6), s), "out"),
                                  (at + 10, MP((-1.4, -4.8, 0.6), s), "in"), (140, MP((-1.4, -4.8, 0.6), s))))
        c.rot(f"{nm}_pauldron", K((0, (0, 0, 0)), (at, (0, 0, 0)), (at + 6, M((-8, 0, -26), s), "in"), (140, M((-8, 0, -26), s))))
    c.rot("masts", K((0, (0, 0, 0)), (5, (-12, 0, 0)), (SH[2], (4, 0, 0)), (SH[2] + 2, (-46, 0, 0), "snap"), (SH[2] + 6, (-36, 0, 0)),
                     (SH[2] + 10, (-44, 0, 0)), (140, (-44, 0, 0))))
    visor(c, ((0, 1.0), (5, 1.4), (SH[3], 1.2), (78, 0.4), (88, 0.4), (94, 1.5), (140, 1.5)))
    eye(c, ((0, 1.0), (5, 1.4), (14, 1.0), (SH[3], 0.9), (78, 0.3), (86, 0.3), (94, 1.5, "in"), (140, 1.5)))
    c.f("eye", "scale", lambda t: (1 - 0.6 * spasm(t) * (t < tk(70)),) * 3)
    # the overload: everything flies apart, turning, and shrinks away
    fly = {"head": (0, 10, -8), "torso": (0, 5, 3), "masts": (0, 6, 10), "right_pauldron": (-12, 6, 2), "left_pauldron": (12, 7, 1),
           "right_arm": (-9, 3, -1), "left_arm": (9, 3, -2), "right_forearm": (-6, -2, -8), "left_forearm": (6, -1, -7),
           "right_shin": (-3, 0, 3), "left_shin": (3, 0, -3), "visor_top": (0, 4, -3), "visor_bottom": (0, -3, -3)}
    spin = {"head": (-50, 30, 40), "torso": (-20, 25, 10), "masts": (60, 0, 20), "right_pauldron": (-40, 60, 70),
            "left_pauldron": (-30, -50, -80), "right_arm": (-40, 20, 60), "left_arm": (-30, -30, -70), "right_forearm": (70, 0, 30),
            "left_forearm": (60, 0, -40), "right_shin": (30, 0, 20), "left_shin": (20, 0, -30)}
    for bn, fv in fly.items():
        c.f(bn, "position", lambda t, fv=np.asarray(fv, float): fv * burst(t))
    for bn, pv in spin.items():
        c.f(bn, "rotation", lambda t, pv=np.asarray(pv, float): pv * burst(t))
    gone = lambda t, a, b: 1.0 if t < tk(a) else max(0.0, 1 - min(1.0, (t - tk(a)) / tk(b - a)) ** 2)
    for bn in ("head", "right_forearm", "left_forearm", "right_foot", "left_foot", "right_shin", "left_shin", "masts",
               "right_pauldron", "left_pauldron"):
        c.f(bn, "scale", lambda t: (max(0.15, gone(t, O + 1, O + 12)),) * 3)
    for bn in ("torso", "right_arm", "left_arm", "right_leg", "left_leg"):
        c.f(bn, "scale", lambda t: (gone(t, O + 4, O + 14),) * 3)
    c.f("body", "scale", lambda t: (gone(t, O + 8, O + 16),) * 3)
    finish(c, ends="start")
    short_check(c, SH)
    return c


# ------------------------------------------------------------------------------------------------ the set

def anim_phase_legacy():
    """"phase": the 1.x stage-change clip, kept as the fallback the AI's grounding pulse names (unused by this boss)."""
    from sentinel_construct import anim_phase
    return anim_phase()


def clips():
    return [anim_idle_p(0), anim_idle_p(1), anim_idle_p(2), anim_walk_p(0), anim_walk_p(1), anim_walk_p(2),
            anim_intro(), anim_phase2(), anim_phase3(), anim_death(), anim_stagger(), anim_phase_legacy(), anim_laser(), anim_stomp(), anim_sweep_laser(), anim_mortar_salvo(), anim_tracking_laser(),
            anim_charge(), anim_shield_drones(), anim_overload(), anim_self_repair()]


# Key ticks per clip for the sheets (animkit.sheet) and the stage the clip plays in: an attack's in server ticks, shown
# at the clip tick that plays then; a scene's or loop's in clip ticks.
SHEETS = {
    "idle": (1, "0:base,16:,32:,48:"),
    "idle_p2": (2, "0:base,12:,24:,36:"),
    "idle_p3": (3, "0:base,8:,16:,24:"),
    "walk": (1, "0:R strike,4:,8:,12:,16:L strike,24:"),
    "walk_p2": (2, "0:R strike,4:,8:,12:,15:L strike,22:"),
    "walk_p3": (3, "0:R strike,3:,6:,9:,13:L strike,19:"),
    "intro": (1, "0:dormant,9:surge,15:surge,20:ONLINE,24:,32:rising,40:risen (veteran end),52:scan L,68:scan R,90:guard,104:,120:end"),
    "phase2": (2, "0:start,3:jolt,10:hunched,18:rear up,32:hold,52:settling,70:end=idle_p2"),
    "phase3": (3, "0:start,4:slammed,10:,14:rear up,22:crouch,40:hold,56:settling,70:end=idle_p3"),
    "death": (1, "0:blow,5:rocked,14:L plate drops,26:R plate,34:kneels,42:masts snap,58:head,78:slumped,92:overload,98:APART,104:,112:gone"),
    "stagger": (1, "0:hit,4:rocked,12:kneels,24:twitch,40:rising,50:end"),
    "attack.laser": (1, "0:start,8:flare,11:,12:IMPACT fire,24:beam,34:fire end,40:,47:end"),
    "attack.stomp": (1, "0:start,6:,13:knee up,15:,16:IMPACT,20:,26:,32:end"),
    "attack.sweep_laser": (1, "0:start,12:turned,16:IMPACT sweep,21:,26:,31:,35:sweep end,42:,50:end"),
    "attack.mortar_salvo": (1, "0:start,8:,13:braced,14:IMPACT launch,16:,26:launch,40:,54:last lands,61:,67:end"),
    "attack.tracking_laser": (1, "0:start,8:flare,11:,12:IMPACT strike,17:,24:,30:end"),
    "attack.charge": (2, "0:start,8:crouch,10:IMPACT dash,13:,16:,20:,23:dash end,28:,38:end"),
    "attack.shield_drones": (2, "0:start,8:,12:arms up,16:IMPACT,22:,28:,34:end"),
    "attack.overload": (3, "0:start,10:,17:gathered,20:IMPACT burst,30:,50:,79:turn end,88:,96:end"),
    "attack.self_repair": (3, "0:start,4:,8:kneel,10:IMPACT beams,50:,89:repair end,96:,104:end"),
}


def write(names=None):
    """Exports the animation file only (no texture painting): the quick loop while posing."""
    data = bl.export_anims(clips(), bl.asset_paths(NAME)["anim"], NAME)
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
        if n in RETIMES:
            keys = [(RETIMES[n].clip_tick(k), f"{lab} (s{k:g})") for k, lab in keys]
        out.append(sheet.sheet(FAMILY, NAME, n, keys, stage=stage, views=views, scale=3.4, frame=(96, 76)))
    return out


if __name__ == "__main__":
    import sys
    write()
    for p in sheets(sys.argv[1:] or None):
        print(p)
