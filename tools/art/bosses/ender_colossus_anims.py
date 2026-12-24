"""Ender Colossus animation set (boss overhaul 2.0), authored to the gameplay timings of empire/EnderColossus.java, read
from its timings file (tools/art/timings/ender_colossus.json; sentinel_construct_anims.py, the same lane's and family's
worked example, and the Frost Titan's frost_titan_anims.py; docs/bosses2/FROST-PILOT-NOTES.md "Animations" the workflow).

Attack keys are written in server ticks (``K``/``T``: tick 0 = the attack's first tick, impact = windup ticks);
``attack_clip`` (animkit.attacks, the shared timing contract) checks those windows against Java's and bakes the clip
``lead`` ticks earlier, so on screen every impact lands on the server's impact tick. Every attack clip runs exactly its
attack's ticks and starts and ends on the base pose of the lowest stage it runs in (``POSE``).

The model's legs hang from "body": they go through animkit.rig.BodyLegs (feet planted, or stepping where a key says).
Its head looks (GeckoLib's head turn) in every clip but the scenes and the stagger: the neck, the torso and the ender-eye
core carry the expression there. Its pauldrons follow a third of each arm's swing, and its cape and tabard hang under
gravity (``secondary``), the cape kept off the ground (``cape_clear``).

Scene clips (lengths and beats from the timings file): intro (120; it climbs out of an End portal in the ground, crown
first, its fists on the rim on "grip", on both feet by "out", risen by the veterans' 40-tick cut; it roars on "roar"),
phase2 / phase3 (70; the void surges through it on "surge"), death (140, held: cracks of void break its pauldron, spires
and crown off, it kneels, the void opens under it, it collapses into it on "collapse"), stagger (50). They are not
retimed: Java times what it does around them to the clip (CelestialBoss.sceneTickOf).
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

NAME = "ender_colossus"
FAMILY = Family.of(gp, sp, bl)
TIMINGS = timings.load(NAME)
TAU = 2 * math.pi

SIDES = ((-1, "right"), (1, "left"))
CAPES = ("cape_top", "cape_mid", "cape_low")
_RIG = {}

# Where portal_ambush holds its victim (EnderColossus.AMBUSH_GRIP, model pixels): the right fist's middle, through the hold.
AMBUSH_GRIP = np.array(TIMINGS.point("ambush_grip"))
# Where the intro's fists grip the portal's rim (EnderColossus.INTRO_GRIP_*, model pixels, on the ground).
INTRO_GRIP = {"right": np.array(TIMINGS.point("intro_grip_right")), "left": np.array(TIMINGS.point("intro_grip_left"))}
# Where the death's cracks flash (EnderColossus.DEATH_CRACK_AT, model pixels): on the bind-space middle of the part each
# breaks off, 2 ticks after its beat (EnderColossus.DeathBeats), as the clip shows it then.
CRACKS = (("pauldron", "right_pauldron", (-24.0, 76.0, 0.0)), ("spires", "spires", (0.0, 82.0, 17.0)),
          ("crown", "crown", (0.0, 91.0, -1.5)))
CRACK_FLASH = 2
# How far a gameplay point may be from where the clip shows it (model pixels).
POINT_TOL = 1.0
# How far a fist meant to rest on the ground (the slams, the kneels) may miss it (model pixels): asserted, so a pose
# change that lifts a fist off the ground fails the build instead of printing a warning.
CONTACT_TOL = 1.0

# anim_check's bone groups (python tools/art/animkit/check.py ender_colossus --stage N).
CHECK = {
    "groups": {
        "trunk": ("body", "torso", "neck", "head", "core", "spires", "stage2_back_shards", "stage2_right_chest_eye",
                  "stage2_left_chest_eye"),
        "r_arm": ("right_arm", "right_forearm", "right_hand"),
        "l_arm": ("left_arm", "left_forearm", "left_hand"),
        "r_leg": ("right_leg", "right_shin", "right_foot"),
        "l_leg": ("left_leg", "left_shin", "left_foot"),
    },
    "pairs": [("r_arm", "trunk"), ("l_arm", "trunk"), ("r_arm", "l_arm"), ("r_leg", "l_leg"),
              ("r_arm", "r_leg"), ("l_arm", "l_leg"), ("r_arm", "l_leg"), ("l_arm", "r_leg")],
    "feet": {"right": "right_foot", "left": "left_foot"},
}


# The bones this model spins on purpose, as (animation, bone) pairs, which the Euler check spares there
# (bosslib.euler_check, before every export): the legacy phase spins its crown once round (bosslib.SPIN_WRAP folds the
# whole turn back).
SPINS = (("phase", "crown"),)


def rig():
    if "rig" not in _RIG:
        from ender_colossus import build_model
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
    """The clip's stage pose on the torso, neck, arms and cape, weighted (the legs get theirs through ``legs()``)."""
    b, w = POSE[c.stage], c.stage_w
    c.f("torso", "rotation", lambda t, v=np.asarray(b["torso"], float): v * w(t))
    c.f("neck", "rotation", lambda t, v=np.asarray(b["neck"], float): v * w(t))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, v=np.asarray(M(b["arm"], s)): v * w(t))
        c.f(f"{nm}_forearm", "rotation", lambda t, v=np.asarray(b["fore"], float): v * w(t))
    for k, nm in enumerate(CAPES):
        c.f(nm, "rotation", lambda t, k=k: (b["cape"] * CAPE_SHARE[k] * w(t), 0.0, 0.0))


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


def v3(f):
    return lambda t: np.asarray(f(t), float)


def stance(fx=0.0, fz=(0.0, 0.0)):
    """Feet set apart by fx each, right foot fz[0] and left foot fz[1] along z (+ back)."""
    return {"right": ((-fx, 0.0, fz[0]), (0, 0, 0)), "left": ((fx, 0.0, fz[1]), (0, 0, 0))}


def scale_track(c, bone, keys):
    """A uniform scale over tick keys: (tick, s[, ease])."""
    tr = T(*[(k[0], (k[1], 0, 0)) + tuple(k[2:]) for k in keys])
    c.f(bone, "scale", lambda t: (float(tr(t)[0]),) * 3)


def core(c, keys):
    """The ender-eye core's scale by a track over ticks (uniform)."""
    scale_track(c, "core", keys)


def fist(s, where="bottom"):
    """Bind-space points of a fist (on the hand bone): its underside, its knuckles (front), its middle."""
    return {"bottom": (22.5 * s, 26.0, -1.0), "front": (22.5 * s, 32.0, -9.0), "mid": (22.5 * s, 31.5, -1.0)}[where]


def solve(c, t_tick, s, target, guess, where="bottom", strict=None, **kw):
    """Arm/forearm rotation that puts that side's fist point on ``target`` at that tick (every other bone as keyed, the
    hand's own turn included)."""
    nm = "right" if s < 0 else "left"
    if getattr(c, "stage", 0):
        assert c.stage_w(tk(t_tick)) == 0, f"{c.name} t{t_tick}: solve where the stage pose has faded out"
    R = rig()
    hand = c.eval(f"{nm}_hand", "rotation", tk(t_tick))
    p = np.asarray(fist(s, where), float)
    if hand is not None and np.any(hand):
        piv = R.pivot(f"{nm}_hand")
        p = piv + R.rot(hand) @ (p - piv)       # the fist point as the forearm carries it with the hand turned
    r = rk.reach(R, c, tk(t_tick), f"{nm}_arm", f"{nm}_forearm", p, target, M(guess[:3], s) + (guess[3],), **kw)
    # Once more from where the first solve ended: the pull toward the guess no longer costs reach.
    r = rk.reach(R, c, tk(t_tick), f"{nm}_arm", f"{nm}_forearm", p, target, tuple(r.arm) + (r.fore[0],), **kw)
    if strict is not None:
        assert r.err <= strict, f"{c.name} t{t_tick}: the {nm} fist cannot reach its target, misses by {r.err:.2f}"
    elif r.err > 1.5:
        print(f"  ! {c.name} t{t_tick} {nm} fist misses its target by {r.err:.1f}")
    return r


def fist_at(c, t_tick, s, where="bottom"):
    """Where that side's fist point is at that tick of the clip (model pixels)."""
    nm = "right" if s < 0 else "left"
    return rk.world_point(rig(), c, tk(t_tick), f"{nm}_hand", fist(s, where))


def solved_arm(c, side, keys):
    """Keys an arm and forearm through (tick, rotation-or-Reach) pairs: a Reach gives both, a plain tuple the arm only
    (the forearm then gets its own keys)."""
    arm, fore = [], []
    for k in keys:
        t, v = k[0], k[1]
        e = tuple(k[2:])
        if isinstance(v, rk.Reach):
            arm.append((t, tuple(v.arm)) + e)
            fore.append((t, tuple(v.fore)) + e)
        else:
            arm.append((t, tuple(v[0])) + e)
            fore.append((t, (float(v[1]), 0.0, 0.0)) + e)
    c.rot(f"{side}_arm", K(*arm))
    c.rot(f"{side}_forearm", K(*fore))


# ------------------------------------------------------------------------------------------------ secondary motion

# How much of a stage's cape billow each cape segment takes.
CAPE_SHARE = (1.0, 0.5, 0.3)


def ambient(c, Tl, amp=1.0, core_amp=0.05, core_h=2):
    """Layers every clip carries, 0 at t = 0 and whole periods of Tl (loops seamless, attacks back where they began): the
    cape's ripple, the core's pulse, the tabard's sway. Held past Tl (a retimed attack clip samples its last frame
    ``lead`` ticks past its authored end)."""
    w = lambda t, h, ph: math.sin(TAU * h * min(t, Tl) / Tl + ph) - math.sin(ph)
    for k, nm in enumerate(CAPES):
        c.f(nm, "rotation", lambda t, k=k: (amp * (1.6 + 0.8 * k) * w(t, 1, -k * 0.9), amp * 1.2 * w(t, 2, -k * 1.1), 0.0))
    c.f("core", "scale", lambda t: (1 + core_amp * math.sin(TAU * core_h * min(t, Tl) / Tl),) * 3)
    c.f("tabard", "rotation", lambda t: (amp * 1.2 * w(t, 1, -0.6), 0.0, amp * 0.8 * w(t, 2, 0.0)))


def _ev(c, bone, chan, t):
    v = c.eval(bone, chan, t)
    return np.zeros(3) if v is None else v


def secondary(c):
    """Derived motion on every clip: the pauldrons follow a third of each arm's swing (a raised arm keeps its plate
    over the shoulder); the cape and the tabard hang under gravity (they counter the lean); the tabard swings forward
    with a thigh that comes forward, so a stride never kicks through it."""
    for s, nm in SIDES:
        arm = f"{nm}_arm"
        c.f(f"{nm}_pauldron", "rotation", lambda t, arm=arm: _ev(c, arm, "rotation", t) * np.array([0.32, 0.2, 0.4]))
        c.f(f"{nm}_pauldron", "position", lambda t, arm=arm: (0, 0.025 * max(0.0, -_ev(c, arm, "rotation", t)[0]), 0))
    lean = lambda t: float(_ev(c, "torso", "rotation", t)[0] + _ev(c, "body", "rotation", t)[0])
    c.f("cape_top", "rotation", lambda t: (-0.85 * lean(t), 0, 0))
    thigh = lambda t: min(0.0, float(_ev(c, "right_leg", "rotation", t)[0]), float(_ev(c, "left_leg", "rotation", t)[0]))
    c.f("tabard", "rotation", lambda t: (-0.8 * float(_ev(c, "body", "rotation", t)[0]) + 0.9 * thigh(t), 0, 0))


# Bind-space points on the cape's hem (cape_low: its middle and its two outer corners, the lowest points of its planes).
CAPE_HEM = ((0.0, 2.32, 18.81), (-18.26, 2.04, 13.58), (18.26, 2.04, 13.58))
CAPE_FLOOR = 1.0


def cape_clear(c, active=None):
    """Keeps the cape's hem off the ground: where the pose would put it lower than ``CAPE_FLOOR`` (a crouch, a bow, the
    cape hanging under gravity from a lowered back), the cape's top swings back just enough. ``active(t)``: where it
    applies (the intro and the death skip the ticks the Colossus is under the ground)."""
    hem_clear(c, "cape_top", "cape_low", CAPE_HEM, CAPE_FLOOR, 1.0, active)


# Bind-space points on the tabard's hem (its bottom edge: the middle and the two corners).
TABARD_HEM = ((0.0, 9.0, -7.9), (-7.0, 9.0, -7.9), (7.0, 9.0, -7.9))
TABARD_FLOOR = 0.5


def tabard_clear(c, active=None):
    """Keeps the tabard's hem off the ground (the death's kneel, its hip low): it swings forward just enough, over the
    knees, as the cape swings back (``cape_clear``)."""
    hem_clear(c, "tabard", "tabard", TABARD_HEM, TABARD_FLOOR, -1.0, active)


def hem_clear(c, swing, hem_bone, hem, floor, sign, active=None):
    """Swings ``swing`` about its x axis (``sign``: +1 back, -1 forward) just enough to keep the ``hem`` points of
    ``hem_bone`` at ``floor`` or higher, wherever the pose would put them lower; ``active(t)``: where it applies."""
    R = rig()
    busy, cache = [False], {}

    def lift(t):
        if busy[0] or (active is not None and not active(t)):
            return (0.0, 0.0, 0.0)
        key = round(t, 5)
        if key in cache:
            return cache[key]
        busy[0] = True
        try:
            pose = rk.clip_pose(c, t)
            base = np.asarray(pose.get(swing, {}).get("rotation", np.zeros(3)), float)

            def low(extra):
                p = dict(pose)
                p[swing] = dict(pose.get(swing, {}))
                p[swing]["rotation"] = base + np.array([sign * extra, 0.0, 0.0])
                m = R.matrices(p)
                return min(R.point(m, hem_bone, q)[1] for q in hem)
            need = 0.0
            if low(0.0) < floor:
                lo, hi = 0.0, 110.0
                for _ in range(12):
                    mid = (lo + hi) / 2
                    lo, hi = (mid, hi) if low(mid) < floor else (lo, mid)
                need = sign * hi
        finally:
            busy[0] = False
        cache[key] = (need, 0.0, 0.0)
        return cache[key]
    c.f(swing, "rotation", lift)


def shrug(c, sides=("right", "left")):
    """Arms raised out and up lift their shoulders out of the trunk: an arm swung up past the horizontal to its side would
    turn its shoulder orb and upper arm into the chest's top, so the arm bone moves out and up with such a raise. Arms
    raised in front (the bow's fists on the ground, the clasp over the head) are left alone: their fists are solved."""
    rest = {s: rig().rest_rot(f"{nm}_arm") for s, nm in SIDES}
    for s, nm in SIDES:
        if nm not in sides:
            continue

        def f(t, s=s, nm=nm):
            a = c.eval(f"{nm}_arm", "rotation", t)
            if a is None:
                return (0.0, 0.0, 0.0)
            d = rig().rot(rest[s] + a) @ np.array([0.0, -1.0, 0.0])
            up = min(1.0, max(0.0, (d[1] + 0.2) / 0.8))
            out = min(1.0, max(0.0, s * d[0] / 0.5))
            k = up * out
            k = k * k * (3 - 2 * k)
            return (s * 3.0 * k, 2.0 * k, 0.0)
        c.f(f"{nm}_arm", "position", f)


def finish(c, cape=True, active=None, shrugs=("right", "left"), ends="both"):
    """Last in every clip: the derived motion (raised arms shrug, the pauldrons, the cape and the tabard), then the cape
    kept off the ground. ``shrugs``: the arms that shrug (not one whose fist holds a gameplay point)."""
    shrug(c, shrugs)
    secondary(c)
    if cape:
        cape_clear(c, active)
    # the solved rotations (animkit.euler.track) start and end on the triples the clip's neighbours start from:
    # "both", "end" for the intro (its start is free), "start" for the held death
    euler.settle(c, ends)
    return c


# ------------------------------------------------------------------------------------------------ base poses

# The stage postures the loops start from and the stage-change clips end in. torso, neck and arm: rotations on top of the
# rest (arm: the right one, mirrored); fore: the forearms; fx, fz: the stance; knee: the knees out; cape: its billow.
POSE = {
    0: dict(hip=(0, 0, 0), body=(0, 0, 0), torso=(0, 0, 0), neck=(0, 0, 0), arm=(0, 0, 0), fore=(0, 0, 0), fx=0.0,
            fz=(0.0, 0.0), knee=0.0, cape=0.0),
    1: dict(hip=(0, -2.0, 0.4), body=(3, 0, 0), torso=(4, 0, 0), neck=(-3, 0, 0), arm=(-8, 0, 9), fore=(-22, 0, 0), fx=1.8,
            fz=(1.4, -1.4), knee=5.0, cape=7.0),
    2: dict(hip=(0, -4.0, 0.8), body=(5, 0, 0), torso=(6, 0, 0), neck=(-6, 0, 0), arm=(-14, 0, 15), fore=(-36, 0, 0),
            fx=3.2, fz=(2.4, -2.8), knee=9.0, cape=13.0),
}


# ------------------------------------------------------------------------------------------------ idles

def anim_idle_p(p):
    """Stand loops. Stage 1: a king at rest, breathing slowly, the cape rippling, the core's slow pulse. Stage 2: braced,
    the arms out and the fists flexing, the shoulders heaving, a slow turn of the torso, the cape billowing. Stage 3:
    crouched and wide, the void crackling through it: a fine shudder, the core pulsing fast, the cape whipping."""
    name = ["idle", "idle_p2", "idle_p3"][p]
    Tl = [4.0, 3.2, 2.4][p]
    c = Clip(name, Tl, loop=True)
    b = POSE[p]
    w = lambda t, h=1, ph=0.0: math.sin(TAU * h * t / Tl + ph) - math.sin(ph)
    breath = lambda t: (1 - math.cos(TAU * t / Tl)) / 2

    def hip(t):
        return (b["hip"][0] + [0.0, 0.3, 0.4][p] * w(t), b["hip"][1] - [0.4, 0.6, 0.8][p] * breath(t), b["hip"][2])

    def body(t):
        return (b["body"][0] + [0.4, 0.6, 0.8][p] * w(t), [0.0, 1.2, 1.6][p] * w(t, 1, 0.5), -[0.3, 0.5, 0.7][p] * w(t))
    legs().apply(c, hip=hip, body_rot=body, feet=lambda t: stance(b["fx"], b["fz"]), knee_out=lambda t: b["knee"])
    c.f("torso", "rotation", lambda t: (b["torso"][0] - [1.2, 1.8, 2.2][p] * w(t), [0.0, 3.5, 2.5][p] * w(t, 1, 0.7)
                                        + (jit(t, Tl, 0.5, (37, 53)) if p == 2 else 0.0), 0.0))
    c.f("torso", "position", lambda t: (0, [0.35, 0.45, 0.5][p] * w(t), 0))
    c.f("neck", "rotation", lambda t: (b["neck"][0] + [1.0, 1.4, 1.6][p] * w(t, 1, 0.5), 0, 0))
    for s, nm in SIDES:
        ph = 0.7 if s < 0 else 1.3
        c.f(f"{nm}_arm", "rotation", lambda t, s=s, ph=ph: M((b["arm"][0] + [1.5, 2.0, 2.5][p] * w(t, 1, ph), 0,
                                                              b["arm"][2] + [1.5, 2.0, 2.4][p] * breath(t)), s))
        hh = [1, 2, 2][p]
        c.f(f"{nm}_forearm", "rotation", lambda t, ph=ph, hh=hh: (b["fore"][0] - [3.0, 4.0, 5.0][p] * (1 - math.cos(TAU * hh * t / Tl + 0 * ph)) / 2, 0, 0))
        if p:
            c.f(f"{nm}_hand", "rotation", lambda t, s=s, ph=ph: M((-[0, 6, 9][p] * breath(t), 0, [0, 4, 6][p] * w(t, 2, ph)), s))
    ambient(c, Tl, amp=[1.0, 1.3, 1.7][p], core_amp=[0.05, 0.07, 0.1][p], core_h=[2, 3, 4][p])
    for k, nm in enumerate(CAPES):
        c.f(nm, "rotation", lambda t, k=k: (b["cape"] * CAPE_SHARE[k], 0.0, 0.0))
    c.f("crown", "position", lambda t: (0, [0.15, 0.2, 0.25][p] * w(t, 1, 1.5), 0))
    if p == 2:
        for s, nm in SIDES:
            c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((jit(t, Tl, 0.4, (31, 43) if s < 0 else (29, 41)), 0, 0), s))
    return finish(c)


# ------------------------------------------------------------------------------------------------ walks

# Each stage's walk cycle (seconds, whole ticks): its stride (rig.stride) is what the ground passing at its walk_speed,
# its model drawn stage_size, asks of a foot planted for the cycle's duty.
WALK_CYCLE = [0.85, 1.0, 1.15]


def anim_walk_p(p):
    """Walk loops, the feet on IK paths (planted through the stance, sliding back at its ground speed, lifted through
    the swing, rolling on their soles; held in the bake: ``planted``). It walks 2.7 blocks a second (EnderColossus's
    speed, the timings' walk_speed), so each stage's cycle (``WALK_CYCLE``) is as quick as the stride its legs reach
    needs: the stride is rig.stride's for that cycle at the stage's speed and size. Stage 1: a heavy royal march, the
    cape trailing. Stage 2: lower, the arms out, a jolt at each step. Stage 3: crouched, its feet reaching farther from
    the low hips, the arms wide, the cape whipping."""
    name = ["walk", "walk_p2", "walk_p3"][p]
    Tl = WALK_CYCLE[p]
    duty = 0.6
    half = rk.stride(TIMINGS.point("walk_speed")[p], TIMINGS.point("stage_size")[p], duty, Tl)
    lift = [4.5, 4.4, 5.2][p]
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
            out[nm] = ((s * b["fx"] * 0.5, y, z), (pt, 0, 0))
        return out

    strike = lambda t: 0.5 + 0.5 * math.cos(4 * math.pi * (ph(t) - 0.06))
    jolt = lambda t: math.sin(math.pi * min(1.0, ((2 * ph(t)) % 1.0) / 0.2)) * (((2 * ph(t)) % 1.0) < 0.2)

    def hip(t):
        return (-0.8 * math.sin(TAU * (ph(t) - 0.05)), b["hip"][1] - 2.4 - 1.8 * strike(t) - [0, 0.6, 0.4][p] * jolt(t),
                b["hip"][2])

    def body(t):
        return (b["body"][0] + 1.5 * strike(t), -[5, 6, 7][p] * math.sin(TAU * (ph(t) - 0.55)),
                [2.2, 2.6, 3.0][p] * math.sin(TAU * (ph(t) - 0.05)))
    legs().apply(c, hip=hip, body_rot=body, feet=_RIG["legs"].pivoted(feet), knee_out=lambda t: b["knee"] * 0.6,
                 planted=rk.PLANTED_DRIFT)   # the feet roll on their soles, held in the bake
    c.f("torso", "rotation", lambda t: (b["torso"][0] + 2.0 * strike(t) + [0.0, 1.5, 1.0][p] * jolt(t),
                                        [6, 7, 8][p] * math.sin(TAU * (ph(t) - 0.55)),
                                        -1.6 * math.sin(TAU * (ph(t) - 0.05))))
    c.f("neck", "rotation", lambda t: (b["neck"][0] - 1.2 * strike(t), -[3, 3.5, 4][p] * math.sin(TAU * (ph(t) - 0.55)), 0))
    swing = [14, 13, 16][p]
    for s, nm in SIDES:
        off = 0.0 if s < 0 else 0.5
        c.f(f"{nm}_arm", "rotation", lambda t, s=s, off=off: M(
            (b["arm"][0] - swing * math.sin(TAU * (ph(t) + off - 0.05)), 0,
             b["arm"][2] + 2.5 + 1.5 * math.sin(TAU * (ph(t) + off)) ** 2 + [0, 1, 2][p] * jolt(t)), s))
        c.f(f"{nm}_forearm", "rotation", lambda t, off=off: (
            b["fore"][0] - 8 - 7 * max(0.0, -math.sin(TAU * (ph(t) + off - 0.15))), 0, 0))
    ambient(c, Tl / 2, amp=[1.2, 1.4, 1.8][p], core_amp=0.04, core_h=1)
    for k, nm in enumerate(CAPES):
        c.f(nm, "rotation", lambda t, k=k: ((b["cape"] + 6.0) * CAPE_SHARE[k] + 2.0 * k, 0.0, 0.0))
    return finish(c)


# ------------------------------------------------------------------------------------------------ attacks

def anim_void_slam():
    """void_slam 18+4+10 = 32: widens its stance and raises both fists high over its head, clasped (0-12), holds them
    there (12-15), brings them down into the ground before it at 18 (the shockwave), bowed deep over them (to 22),
    straightens."""
    c = attack_clip("void_slam", 18, 4, 10)
    hipT = T((0, (0, 0, 0)), (4, (0, -2.5, 0.6)), (12, (0, 1.0, 1.2)), (15, (0, 1.2, 1.4)), (18, (0, -12.0, -1.0), "in3"),
             (22, (0, -11.5, -0.8)), (32, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (4, (3, 0, 0)), (12, (-5, 0, 0)), (15, (-6, 0, 0)), (18, (20, 0, 0), "in3"), (22, (19, 0, 0)),
              (32, (0, 0, 0)))

    def feet(t):
        k = t / 0.05
        r = rk.step_arc(k, 2, 7, (0, 0, 0), (-3.0, 0, 2.0), 3.0)
        lz = rk.step_arc(k, 3, 8, (0, 0, 0), (3.0, 0, -2.0), 3.0)
        if k > 23:
            r = rk.step_arc(k, 24, 29, (-3.0, 0, 2.0), (0, 0, 0), 3.0)
            lz = rk.step_arc(k, 26, 31, (3.0, 0, -2.0), (0, 0, 0), 3.0)
        return {"right": (tuple(r), (0, 0, 0)), "left": (tuple(lz), (0, 0, 0))}
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 18, 18.5, 20, 25, 0.8, 30), 0)), body_rot=v3(bodyT), feet=feet,
                 knee_out=lambda t: 8 * env(t, tk(15), tk(18), tk(22), tk(30)))
    c.rot("torso", K((0, (0, 0, 0)), (4, (4, 0, 0)), (12, (-12, 0, 0)), (15, (-14, 0, 0)), (18, (40, 0, 0), "in3"),
                     (22, (38, 0, 0)), (32, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (tremor(t, 18, 18.5, 20, 25, 1.6, 26), tremor(t, 18, 18.5, 20, 25, 1.0, 21, 2), 0))
    c.rot("neck", K((0, (0, 0, 0)), (12, (-10, 0, 0)), (15, (-10, 0, 0)), (18, (-14, 0, 0), "in3"), (22, (-14, 0, 0)),
                    (32, (0, 0, 0))))
    for s, nm in SIDES:
        c.rot(f"{nm}_hand", K((0, (0, 0, 0)), (12, M((0, 0, -12), s)), (18, M((0, 0, -10), s), "in3"), (32, (0, 0, 0))))
    hits = _bow_slam(c, 18)
    for s, nm in SIDES:
        h = hits[s]
        solved_arm(c, nm, ((0, ((0, 0, 0), 0)), (4, (M((-40, 0, 10), s), -30)), (12, (M((-162, 0, -9), s), -22)),
                           (15, (M((-166, 0, -9), s), -20)), (18, h, "in3"), (22, h), (32, ((0, 0, 0), 0))))
    core(c, ((0, 1.0), (12, 1.25), (15, 1.3), (18, 1.55, "snap"), (22, 1.35), (32, 1.0)))
    c.rot("crown", K((0, (0, 0, 0)), (18, (0, 0, 0)), (19, (-4, 0, 0), "snap"), (24, (0, 0, 0))))
    ambient(c, tk(32), amp=0.6)
    for k, nm in enumerate(CAPES):
        c.rot(nm, K((0, (0, 0, 0)), (12, (-4, 0, 0)), (18 + k, (12 + 3 * k, 0, 0), "in3"), (25, (6, 0, 0)), (32, (0, 0, 0))))
    return finish(c)


def anim_ender_beam():
    """ender_beam 11+32+12 = 55: plants itself wide and rears back, its arms drawn back and out, the core swelling (0-8),
    flaring (8-10); fires at 11 leaning into the beam, chest presented, shaking, the core blazing, while the beam (and the
    whole Colossus with it) turns through its wedge (11-42): the beam's recoil shoves it back every 8 ticks and it heaves
    itself into it again, arms bracing out, claws working, sinking lower as the strain builds; recovers."""
    c = attack_clip("ender_beam", 11, 32, 12)
    end = beat("attack.ender_beam", "sweep_end", (42,))[0]
    hipT = T((0, (0, 0, 0)), (8, (0, -3.0, 1.2)), (11, (0, -4.0, 0.2), "snap"), (end, (0, -4.0, 0.4)), (55, (0, 0, 0)))
    # the beam's recoil: a shove back every 8 ticks of the hold that it heaves into again, and the strain building
    heave = lambda t: (0.5 - 0.5 * math.cos(TAU * max(0.0, t - tk(13)) / tk(8))) * env(t, tk(12), tk(15), tk(end - 3), tk(end))
    strain = lambda t: env(t, tk(11), tk(end), tk(end), tk(end + 5))
    bodyT = T((0, (0, 0, 0)), (8, (-4, 0, 0)), (11, (4, 0, 0), "snap"), (end, (4, 0, 0)), (55, (0, 0, 0)))

    def feet(t):
        k = t / 0.05
        r = rk.step_arc(k, 1, 6, (0, 0, 0), (-2.5, 0, 3.0), 3.0)
        lz = rk.step_arc(k, 2, 7, (0, 0, 0), (2.5, 0, -2.5), 3.0)
        if k > end + 2:
            r = rk.step_arc(k, end + 4, end + 9, (-2.5, 0, 3.0), (0, 0, 0), 3.0)
            lz = rk.step_arc(k, end + 6, end + 11, (2.5, 0, -2.5), (0, 0, 0), 3.0)
        return {"right": (tuple(r), (0, 0, 0)), "left": (tuple(lz), (0, 0, 0))}
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 11, 13, end - 2, end + 1, 0.35, 21) + 0.4 * heave(t) - 0.9 * strain(t),
                                                0.4 * heave(t))),
                 body_rot=v3(lambda t: bodyT(t) + (-1.5 * heave(t), 0, 0)),
                 feet=feet, knee_out=lambda t: 6 * env(t, tk(2), tk(8), tk(end + 2), tk(53)))
    c.rot("torso", K((0, (0, 0, 0)), (8, (-12, 0, 0)), (10, (-13, 0, 0)), (11, (10, 0, 0), "snap"), (13, (11, 0, 0), "out"),
                     (end, (9, 0, 0)), (55, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (tremor(t, 11, 12, end - 2, end + 1, 0.9, 24), tremor(t, 11, 12, end - 2, end + 1, 0.7, 19, 4), 0))
    c.rot("neck", K((0, (0, 0, 0)), (8, (-6, 0, 0)), (11, (4, 0, 0), "snap"), (end, (4, 0, 0)), (55, (0, 0, 0))))
    sym(c, "{}_arm", (0, (0, 0, 0)), (8, (16, 0, 34)), (10, (18, 0, 36)), (11, (26, 0, 46), "snap"), (end, (24, 0, 44)),
        (55, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (8, (-34, 0, 0)), (11, (-16, 0, 0), "snap"), (end, (-18, 0, 0)), (55, (0, 0, 0)))
    sym(c, "{}_hand", (0, (0, 0, 0)), (8, (10, 0, 14)), (11, (0, 0, 24), "snap"), (end, (0, 0, 22)), (55, (0, 0, 0)))
    c.f("torso", "rotation", lambda t: (-3.5 * heave(t) + 3.0 * strain(t), 0, 0))
    c.f("neck", "rotation", lambda t: (2.5 * heave(t) - 1.5 * strain(t), 0, 0))
    for s_, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s_=s_: M((-5.0 * heave(t), 0, 7.0 * heave(t) + 3.0 * strain(t)), s_))
        c.f(f"{nm}_forearm", "rotation", lambda t: (-9.0 * heave(t), 0, 0))
        c.f(f"{nm}_hand", "rotation", lambda t, s_=s_: M((8.0 * heave(t) * math.sin(TAU * t / tk(5)), 0, 6.0 * strain(t)), s_))
    core(c, ((0, 1.0), (8, 1.3), (10, 1.6, "in"), (11, 1.5, "snap"), (end, 1.45), (52, 1.0)))
    c.f("core", "scale", lambda t: (1 + 0.06 * math.sin(t * 70) * env(t, tk(11), tk(12), tk(end - 1), tk(end + 1)),) * 3)
    c.pos("crown", K((0, (0, 0, 0)), (11, (0, 1.2, 0), "snap"), (end, (0, 1.2, 0)), (55, (0, 0, 0))))
    ambient(c, tk(55), amp=0.7)
    for k, nm in enumerate(CAPES):
        c.rot(nm, K((0, (0, 0, 0)), (8, (-3, 0, 0)), (12, (10 + 4 * k, 0, 0), "out"), (end, (8 + 3 * k, 0, 0)), (55, (0, 0, 0))))
    return finish(c)


def _warp(c, gone, back, keys_in=(0, 1.0)):
    """The rift's warp on the body: squeezed thin as it is pulled into the rift (by ``gone``), back out wide and squat
    (``back``), then itself again."""
    sx = T((0, (1, 1, 1)), (gone - 3, (1, 1, 1)), (gone, (0.55, 1.04, 0.55), "in"), (back, (1.12, 0.95, 1.12), "snap"),
           (back + 3, (1, 1, 1), "out"))
    c.f("body", "scale", lambda t: tuple(float(x) for x in sx(t)))


def anim_rift_blink():
    """rift_blink 16+4+12 = 32 (the gap closer): crouches and wraps its arms about itself, the core dimming (0-9), is pulled
    thin into the rift (9-11), steps out of it at 12 (the server's teleport) high, its right fist raised over its head,
    and hammers it down into the ground before it at 16 (the slam), recovers."""
    c = attack_clip("rift_blink", 16, 4, 12)
    st = beat("attack.rift_blink", "step", (12,))[0]
    hipT = T((0, (0, 0, 0)), (9, (0, -8.0, 0.8)), (11, (0, -8.5, 0.8)), (st, (0, 1.5, 0), "snap"), (14, (0, 1.0, 0)),
             (16, (0, -12.0, -1.0), "in3"), (20, (0, -11.5, -0.8)), (32, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (9, (10, 0, 0)), (11, (10, 0, 0)), (st, (-6, 0, 0), "snap"), (16, (16, 0, 0), "in3"),
              (20, (15, 0, 0)), (32, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 16, 16.5, 18, 22, 0.7, 30), 0)), body_rot=v3(bodyT),
                 feet=lambda t: stance(1.5 * env(t, 0, tk(6), tk(24), tk(31)), (1.5 * env(t, 0, tk(6), tk(24), tk(31)),
                                                                                  -1.5 * env(t, 0, tk(6), tk(24), tk(31)))),
                 knee_out=lambda t: 8 * env(t, tk(2), tk(9), tk(20), tk(30)))
    c.rot("torso", K((0, (0, 0, 0)), (9, (22, 0, 0)), (11, (24, 0, 0)), (st, (-14, -14, 0), "snap"), (16, (36, -20, 0), "in3"),
                     (20, (34, -18, 0)), (32, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (tremor(t, 16, 16.5, 18, 22, 1.4, 26), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (9, (-14, 0, 0)), (st, (-10, 0, 0), "snap"), (16, (-6, 0, 0), "in3"), (32, (0, 0, 0))))
    slam = solve(c, 16, -1, (-12.0, 2.5, -34.0), (-90, 10, 8, -10), strict=CONTACT_TOL)
    solved_arm(c, "right", ((0, ((0, 0, 0), 0)), (9, ((-58, 0, -4), -100)), (11, ((-60, 0, -5), -104)),
                            (st, ((-174, 0, 16), -20), "snap"), (16, slam, "in3"), (20, slam), (32, ((0, 0, 0), 0))))
    solved_arm(c, "left", ((0, ((0, 0, 0), 0)), (9, (M((-58, 0, -4), 1), -100)), (11, (M((-60, 0, -5), 1), -104)),
                           (st, (M((-34, 0, 44), 1), -24), "snap"), (16, (M((10, 0, 32), 1), -14), "in3"), (20, (M((8, 0, 30), 1), -14)),
                           (32, ((0, 0, 0), 0))))
    _warp(c, 11, st)
    core(c, ((0, 1.0), (9, 0.7), (11, 0.6), (st, 1.6, "snap"), (16, 1.45), (20, 1.3), (32, 1.0)))
    ambient(c, tk(32), amp=0.5)
    for k, nm in enumerate(CAPES):
        c.rot(nm, K((0, (0, 0, 0)), (9, (-5 - 2 * k, 0, 0)), (st, (14 + 5 * k, 0, 0), "snap"), (16, (8, 0, 0)), (32, (0, 0, 0))))
    return finish(c)


def anim_portal_ambush():
    """portal_ambush 24+22+16 = 62: crouches, wrapping itself (0-7), is pulled thin into its rift (7-9), steps out behind
    the farthest player at 10 (the teleport), lunges at them with its right hand open (11-23), grabs them at 24 and holds
    them before its chest in its right fist (24-44: EnderColossus.AMBUSH_GRIP, measured on every tick), roaring, its left
    arm thrown back; hurls them at 44 with a fling of the arm to its right, recovers."""
    c = attack_clip("portal_ambush", 24, 22, 16)
    st = beat("attack.portal_ambush", "step", (10,))[0]
    th = beat("attack.portal_ambush", "throw", (44,))[0]
    hold = (0, -3.0, -1.0)
    hipT = T((0, (0, 0, 0)), (7, (0, -8.0, 0.8)), (9, (0, -8.5, 0.8)), (st, (0, 0.5, 0), "snap"), (18, (0, -4.0, -1.5)),
             (22, (0, -5.0, -2.0)), (24, hold, "out"), (th, hold), (th + 3, (0, -4.0, -0.5), "snap"), (52, (0, -2.0, 0)),
             (62, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (7, (10, 0, 0)), (9, (10, 0, 0)), (st, (-4, 0, 0), "snap"), (18, (10, 0, 0)), (22, (12, 0, 0)),
              (24, (1, 0, 0), "out"), (th, (1, 0, 0)), (th + 3, (6, 14, 0), "snap"), (52, (2, 4, 0)), (62, (0, 0, 0)))

    def feet(t):
        k = t / 0.05
        r = rk.step_arc(k, 13, 19, (0, 0, 0), (-1.5, 0, -6.0), 3.5)
        lz = rk.step_arc(k, 17, 22, (0, 0, 0), (2.0, 0, 3.0), 2.5)
        if k > th + 4:
            r = rk.step_arc(k, th + 6, th + 12, (-1.5, 0, -6.0), (0, 0, 0), 3.0)
            lz = rk.step_arc(k, th + 9, th + 15, (2.0, 0, 3.0), (0, 0, 0), 2.5)
        return {"right": (tuple(r), (0, 0, 0)), "left": (tuple(lz), (0, 0, 0))}
    legs().apply(c, hip=v3(hipT), body_rot=v3(bodyT), feet=feet, knee_out=lambda t: 6 * env(t, tk(2), tk(8), tk(th + 4), tk(60)))
    # Through the hold it stands up straight, leaning back a little from its victim: its chest stays clear of the right
    # forearm and fist holding the victim out before it (bowed over it, the forearm sank 4.4 into its chest).
    c.rot("torso", K((0, (0, 0, 0)), (7, (22, 0, 0)), (9, (24, 0, 0)), (st, (-8, 0, 0), "snap"), (18, (16, 0, 0)),
                     (22, (20, 0, 0)), (24, (-2, -4, 0), "out"), (th, (-2, -4, 0)), (th + 3, (10, 22, 0), "snap"),
                     (52, (4, 8, 0)), (62, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (tremor(t, 24, 26, th - 2, th, 0.5, 17), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (7, (-12, 0, 0)), (st, (-6, 0, 0), "snap"), (22, (-10, 0, 0)), (24, (-14, 0, 0)),
                    (28, (-20, 0, 0), "out"), (th - 2, (-18, 0, 0)), (th + 3, (4, 0, 0)), (62, (0, 0, 0))))
    # the right hand: open as it reaches, the grip through the hold, then the fling
    c.rot("right_hand", K((0, (0, 0, 0)), (18, (24, 0, 18)), (23, (26, 0, 20)), (24, (0, 0, -6), "snap"), (th, (0, 0, -6)),
                          (th + 2, (20, 0, 24), "snap"), (62, (0, 0, 0))))
    grip = [solve(c, k, -1, AMBUSH_GRIP, (-50, -20, 70, -90), where="mid", strict=POINT_TOL) for k in (24, 34, th)]
    solved_arm(c, "right", ((0, ((0, 0, 0), 0)), (7, ((-58, 0, -4), -100)), (9, ((-60, 0, -5), -104)),
                            (st, ((-30, 0, 24), -30), "snap"), (18, ((-86, 0, 26), -22)), (23, ((-90, 0, 28), -18)),
                            (24, grip[0], "out"), (34, grip[1]), (th, grip[2]), (th + 3, ((-70, -20, 70), -10), "snap"),
                            (52, ((-20, 0, 24), -10)), (62, ((0, 0, 0), 0))))
    solved_arm(c, "left", ((0, ((0, 0, 0), 0)), (7, (M((-58, 0, -4), 1), -100)), (9, (M((-60, 0, -5), 1), -104)),
                           (st, (M((-20, 0, 30), 1), -26), "snap"), (18, (M((30, 0, 30), 1), -20)), (24, (M((36, 0, 38), 1), -30)),
                           (th, (M((34, 0, 40), 1), -30)), (th + 3, (M((10, 0, 20), 1), -20)), (62, ((0, 0, 0), 0))))
    _warp(c, 9, st)
    core(c, ((0, 1.0), (7, 0.7), (9, 0.6), (st, 1.5, "snap"), (22, 1.3), (24, 1.2, "snap"), (th, 1.2), (th + 3, 1.6, "snap"),
             (58, 1.0)))
    ambient(c, tk(62), amp=0.6)
    for k, nm in enumerate(CAPES):
        c.rot(nm, K((0, (0, 0, 0)), (7, (-5 - 2 * k, 0, 0)), (st, (14 + 5 * k, 0, 0), "snap"), (20, (10 + 3 * k, 0, 0)),
                    (th, (6, 0, 0)), (th + 4, (10 + 4 * k, 0, 0), "snap"), (62, (0, 0, 0))))
    finish(c, shrugs=("left",))     # the right fist holds the victim on EnderColossus.AMBUSH_GRIP
    point_check(c, "right_hand", fist(-1, "mid"), AMBUSH_GRIP, 24, th, "the victim's grip")
    return c


def anim_sky_inversion():
    """sky_inversion 12+6+12 = 30 (anti-air): leans back to look up at the flier and raises its right hand to the sky, open,
    the core swelling (0-6), straining higher as the tether flares (7-11), yanks its fist down at 12 (the flier slammed
    down, grounded), the core flashing, holds (to 17), recovers."""
    c = attack_clip("sky_inversion", 12, 6, 12)
    fl = beat("attack.sky_inversion", "flare", (7,))[0]
    hipT = T((0, (0, 0, 0)), (fl, (0, -1.5, 1.2)), (11, (0, -1.0, 1.4)), (12, (0, -5.0, -0.6), "snap"), (17, (0, -4.5, -0.4)),
             (30, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (fl, (-6, 0, 0)), (11, (-7, 0, 0)), (12, (6, 0, 0), "snap"), (17, (5, 0, 0)), (30, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 7, 9, 10, 12, 0.3, 21), 0)), body_rot=v3(bodyT),
                 feet=lambda t: stance(2.0 * env(t, 0, tk(5), tk(20), tk(28)), (2.0 * env(t, 0, tk(5), tk(20), tk(28)),
                                                                                  -2.0 * env(t, 0, tk(5), tk(20), tk(28)))),
                 knee_out=lambda t: 5 * env(t, tk(2), tk(8), tk(18), tk(28)))
    c.rot("torso", K((0, (0, 0, 0)), (fl, (-14, -8, 0)), (11, (-16, -10, 0)), (12, (12, 4, 0), "snap"), (17, (10, 4, 0)),
                     (30, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (tremor(t, 7, 9, 10, 12, 1.2, 23), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (fl, (-16, 0, 0)), (11, (-18, 0, 0)), (12, (-4, 0, 0), "snap"), (30, (0, 0, 0))))
    c.rot("right_arm", K((0, (0, 0, 0)), (fl, (-150, 0, 22)), (11, (-164, 0, 18)), (12, (-34, 0, 14), "snap"), (17, (-30, 0, 12)),
                         (30, (0, 0, 0))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (fl, (-14, 0, 0)), (11, (-6, 0, 0)), (12, (-40, 0, 0), "snap"), (17, (-36, 0, 0)),
                             (30, (0, 0, 0))))
    c.rot("right_hand", K((0, (0, 0, 0)), (fl, (20, 0, 18)), (11, (24, 0, 22)), (12, (0, 0, -8), "snap"), (30, (0, 0, 0))))
    c.rot("left_arm", K((0, (0, 0, 0)), (fl, M((10, 0, 30), 1)), (12, M((20, 0, 40), 1), "snap"), (17, M((18, 0, 38), 1)),
                        (30, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (fl, (-30, 0, 0)), (12, (-20, 0, 0), "snap"), (30, (0, 0, 0))))
    core(c, ((0, 1.0), (fl, 1.3), (11, 1.55, "in"), (12, 1.65, "snap"), (17, 1.4), (28, 1.0)))
    ambient(c, tk(30), amp=0.6)
    for k, nm in enumerate(CAPES):
        c.rot(nm, K((0, (0, 0, 0)), (11, (-4, 0, 0)), (12 + k, (12 + 4 * k, 0, 0), "snap"), (20, (6, 0, 0)), (30, (0, 0, 0))))
    return finish(c)


def anim_shulker_barrage():
    """shulker_barrage 12+25+12 = 49 (from stage 2): braces itself, hunched, its arms down and out, its shoulders hauled up
    and its pauldrons lifting open like shulker shells (0-11); a bullet leaves a shoulder at each shot (12, 18, ... 36,
    right first): that pauldron kicks up and that shoulder jolts back; settles (37-40) into the stage-2 stance."""
    c = attack_clip("shulker_barrage", 12, 25, 12, ends=(8, 40))
    shots = beat("attack.shulker_barrage", "shots", (12, 18, 24, 30, 36))
    kick = {s: (lambda t, s=s: sum(pulse(t, k, 1, 4) for n, k in enumerate(shots) if (n % 2 == 0) == (s < 0))) for s, _ in SIDES}
    hipT = T((0, (0, 0, 0)), (8, (0, -4.0, 0.6)), (11, (0, -4.5, 0.6)), (37, (0, -4.5, 0.6)), (40, (0, -4.0, 0.6)), (49, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (8, (6, 0, 0)), (37, (6, 0, 0)), (40, (5, 0, 0)), (49, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -0.4 * (kick[-1](t) + kick[1](t)), 0)), body_rot=v3(bodyT),
                 feet=lambda t: stance(1.2 * env(t, tk(1), tk(8), tk(38), tk(46)), (0, 0)),
                 knee_out=lambda t: 6 * env(t, tk(2), tk(8), tk(38), tk(46)))
    c.rot("torso", K((0, (0, 0, 0)), (8, (12, 0, 0)), (37, (12, 0, 0)), (40, (10, 0, 0)), (44, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (-2.0 * (kick[-1](t) + kick[1](t)), 3.0 * (kick[-1](t) - kick[1](t)), 0))
    c.rot("neck", K((0, (0, 0, 0)), (8, (-10, 0, 0)), (37, (-10, 0, 0)), (44, (0, 0, 0))))
    sym(c, "{}_arm", (0, (0, 0, 0)), (8, (16, 0, 30)), (37, (16, 0, 30)), (44, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (8, (-24, 0, 0)), (37, (-24, 0, 0)), (44, (0, 0, 0)))
    sym(c, "{}_hand", (0, (0, 0, 0)), (8, (20, 0, 10)), (37, (20, 0, 10)), (44, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((8 * kick[s](t), 0, 4 * kick[s](t)), s))
        c.pos(f"{nm}_pauldron", K((0, (0, 0, 0)), (8, MP((-1.0, 3.0, 0.5), s)), (37, MP((-1.0, 3.0, 0.5), s)), (44, (0, 0, 0))))
        c.rot(f"{nm}_pauldron", K((0, (0, 0, 0)), (8, M((0, 0, 14), s)), (37, M((0, 0, 14), s)), (44, (0, 0, 0))))
        c.f(f"{nm}_pauldron", "position", lambda t, s=s: (0, 2.6 * kick[s](t), 0))
        c.f(f"{nm}_pauldron", "rotation", lambda t, s=s: M((-8 * kick[s](t), 0, 12 * kick[s](t)), s))
    core(c, ((0, 1.0), (8, 1.3), (37, 1.3), (44, 1.0)))
    c.f("core", "scale", lambda t: (1 + 0.12 * (kick[-1](t) + kick[1](t)),) * 3)
    c.pos("crown", K((0, (0, 0, 0)), (8, (0, 1.0, 0)), (37, (0, 1.0, 0)), (44, (0, 0, 0))))
    ambient(c, tk(49), amp=0.6)
    return finish(c)


def anim_healing_crystals():
    """healing_crystals 16+4+14 = 34 (from stage 2): spreads its arms wide and low, palms up, crouching, the core brightening
    (0-8), lifts them up and out, calling, rising onto its feet (8-15), thrusts them high into a V at 16 as the crystals
    appear on their pillars, holds (to 20), lowers them into the stage-2 stance."""
    c = attack_clip("healing_crystals", 16, 4, 14, ends=(8, 26))
    hipT = T((0, (0, 0, 0)), (8, (0, -4.0, 0.6)), (15, (0, 0.5, 0)), (16, (0, 1.0, -0.2), "snap"), (20, (0, 0.8, 0)), (34, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (8, (6, 0, 0)), (15, (-4, 0, 0)), (16, (-6, 0, 0), "snap"), (20, (-5, 0, 0)), (34, (0, 0, 0)))
    legs().apply(c, hip=v3(hipT), body_rot=v3(bodyT), knee_out=lambda t: 6 * env(t, tk(2), tk(8), tk(12), tk(16)))
    c.rot("torso", K((0, (0, 0, 0)), (8, (10, 0, 0)), (15, (-10, 0, 0)), (16, (-14, 0, 0), "snap"), (20, (-12, 0, 0)),
                     (28, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (tremor(t, 16, 17, 19, 22, 0.8, 22), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (8, (6, 0, 0)), (15, (-14, 0, 0)), (16, (-18, 0, 0), "snap"), (20, (-16, 0, 0)), (28, (0, 0, 0))))
    sym(c, "{}_arm", (0, (0, 0, 0)), (8, (-24, 0, 50)), (15, (-30, 0, 120)), (16, (-14, 0, 150), "snap"), (20, (-14, 0, 146)),
        (28, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (8, (-50, 0, 0)), (15, (-30, 0, 0)), (16, (-10, 0, 0), "snap"), (20, (-12, 0, 0)), (28, (0, 0, 0)))
    sym(c, "{}_hand", (0, (0, 0, 0)), (8, (40, 0, 20)), (15, (30, 0, 20)), (16, (10, 0, 14), "snap"), (28, (0, 0, 0)))
    core(c, ((0, 1.0), (8, 1.25), (15, 1.45), (16, 1.7, "snap"), (20, 1.5), (30, 1.0)))
    c.pos("crown", K((0, (0, 0, 0)), (16, (0, 1.5, 0), "snap"), (20, (0, 1.4, 0)), (28, (0, 0, 0))))
    ambient(c, tk(34), amp=0.6)
    for k, nm in enumerate(CAPES):
        c.rot(nm, K((0, (0, 0, 0)), (15, (2, 0, 0)), (16 + k, (12 + 4 * k, 0, 0), "snap"), (24, (4, 0, 0)), (30, (0, 0, 0))))
    return finish(c)


def _bow_slam(c, at, hip_y=-12.0, s_range=(-1, 1)):
    """Both fists into the ground before it at tick ``at``, bowed deep (the void_slam's impact pose): returns the solves."""
    return {s: solve(c, at, s, MP((-16.0, 2.5, -36.0), s), (-95, 0, 6, -10), strict=CONTACT_TOL) for s in s_range}


def anim_inversion():
    """inversion 20+42+14 = 76 (from stage 2): crouches, pressing its palms down at its sides, the core dimming (0-10),
    sweeps its arms up, palms up, rising (10-19), thrusts them high at 20 (gravity turns: everyone floats), holds them up,
    straining and shaking while they float (20-56), heaves them higher (56-58) and slams both fists into the ground at 60
    (everyone slammed down), bowed over them (to 63), rises into the stage-2 stance."""
    c = attack_clip("inversion", 20, 42, 14, ends=(10, 66))
    sl = beat("attack.inversion", "slam", (60,))[0]
    hipT = T((0, (0, 0, 0)), (10, (0, -5.0, 0.6)), (19, (0, 0.5, 0)), (20, (0, 1.0, 0), "snap"), (56, (0, 0.6, 0)),
             (58, (0, 1.4, 0.6)), (sl, (0, -12.0, -1.0), "in3"), (sl + 3, (0, -11.5, -0.8)), (76, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (10, (6, 0, 0)), (19, (-4, 0, 0)), (20, (-6, 0, 0), "snap"), (56, (-5, 0, 0)), (58, (-7, 0, 0)),
              (sl, (20, 0, 0), "in3"), (sl + 3, (19, 0, 0)), (76, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 20, 24, 54, 57, 0.3, 19) + tremor(t, sl, sl + 0.5, sl + 2, sl + 6, 0.8, 30), 0)),
                 body_rot=v3(bodyT), feet=lambda t: stance(2.5 * env(t, tk(1), tk(8), tk(66), tk(74)),
                                                           (2.0 * env(t, tk(1), tk(8), tk(66), tk(74)), -2.0 * env(t, tk(1), tk(8), tk(66), tk(74)))),
                 knee_out=lambda t: 6 * env(t, tk(2), tk(10), tk(17), tk(20)) + 8 * env(t, tk(57), tk(sl), tk(sl + 3), tk(72)))
    c.rot("torso", K((0, (0, 0, 0)), (10, (10, 0, 0)), (19, (-10, 0, 0)), (20, (-14, 0, 0), "snap"), (56, (-12, 0, 0)),
                     (58, (-15, 0, 0)), (sl, (40, 0, 0), "in3"), (sl + 3, (38, 0, 0)), (70, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (tremor(t, 20, 24, 54, 57, 0.9, 21) + tremor(t, sl, sl + 0.5, sl + 2, sl + 6, 1.6, 26),
                                        tremor(t, 20, 24, 54, 57, 0.6, 17, 3), 0))
    c.rot("neck", K((0, (0, 0, 0)), (10, (8, 0, 0)), (19, (-14, 0, 0)), (20, (-18, 0, 0), "snap"), (56, (-16, 0, 0)),
                    (sl, (-14, 0, 0), "in3"), (sl + 3, (-14, 0, 0)), (70, (0, 0, 0))))
    for s, nm in SIDES:
        c.rot(f"{nm}_hand", K((0, (0, 0, 0)), (10, M((-30, 0, 0), s)), (19, M((30, 0, 16), s)), (20, M((14, 0, 14), s), "snap"),
                              (40, M((0, 0, 4), s)), (56, M((-10, 0, -6), s)), (sl, M((0, 0, -10), s), "in3"), (70, (0, 0, 0))))
    hits = _bow_slam(c, sl)
    for s, nm in SIDES:
        solved_arm(c, nm, ((0, ((0, 0, 0), 0)), (10, (M((-6, 0, 34), s), -40)), (19, (M((-40, 0, 110), s), -24)),
                           (20, (M((-14, 0, 150), s), -10), "snap"), (56, (M((-14, 0, 146), s), -12)), (58, (M((-150, 0, 20), s), -18)),
                           (sl, hits[s], "in3"), (sl + 3, hits[s]), (70, ((0, 0, 0), 0))))
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((tremor(t, 20, 24, 54, 57, 1.6, 23, s), 0, 0), s))
    core(c, ((0, 1.0), (10, 0.75), (19, 1.4), (20, 1.65, "snap"), (56, 1.5), (sl, 1.6, "snap"), (sl + 3, 1.4), (72, 1.0)))
    c.f("core", "scale", lambda t: (1 + 0.06 * math.sin(t * 40) * env(t, tk(20), tk(24), tk(54), tk(57)),) * 3)
    c.pos("crown", K((0, (0, 0, 0)), (20, (0, 1.5, 0), "snap"), (56, (0, 1.5, 0)), (sl, (0, 0, 0)), (76, (0, 0, 0))))
    ambient(c, tk(76), amp=0.7)
    for k, nm in enumerate(CAPES):
        c.rot(nm, K((0, (0, 0, 0)), (19, (4, 0, 0)), (20 + k, (16 + 5 * k, 0, 0), "snap"), (56, (12 + 4 * k, 0, 0)),
                    (sl + k, (14 + 4 * k, 0, 0), "in3"), (68, (2, 0, 0)), (76, (0, 0, 0))))
    return finish(c)


def anim_gravity_well():
    """gravity_well (ultimate) 46+4+10 = 60 (stage 3): plants itself wide, reaching forward with clawed hands (0-10), drags
    the arena toward it, its arms drawing in in slow circles, trembling harder, the core swelling (10-33), snaps its arms
    up over its head at 34 (those close lifted), holds them there shaking (34-43), brings both fists down into the ground
    at 46 (the crush), bowed over them, rises into the stage-3 crouch."""
    c = attack_clip("gravity_well", 46, 4, 10, ends=(10, 52))
    li = beat("attack.gravity_well", "lift", (34,))[0]
    gather = lambda t: env(t, tk(10), tk(14), tk(31), tk(33))
    hipT = T((0, (0, 0, 0)), (10, (0, -6.0, 0.8)), (32, (0, -6.5, 0.8)), (li, (0, 0.8, 0), "snap"), (43, (0, 1.0, 0)),
             (46, (0, -12.0, -1.0), "in3"), (50, (0, -11.5, -0.8)), (60, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (10, (8, 0, 0)), (32, (8, 0, 0)), (li, (-6, 0, 0), "snap"), (43, (-7, 0, 0)), (46, (20, 0, 0), "in3"),
              (50, (19, 0, 0)), (60, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 12, 30, 31, 33, 0.4, 21) + tremor(t, 46, 46.5, 48, 52, 0.8, 30), 0)),
                 body_rot=v3(bodyT), feet=lambda t: stance(3.0 * env(t, tk(1), tk(8), tk(52), tk(59)),
                                                           (2.0 * env(t, tk(1), tk(8), tk(52), tk(59)), -2.0 * env(t, tk(1), tk(8), tk(52), tk(59)))),
                 knee_out=lambda t: 9 * env(t, tk(2), tk(10), tk(31), tk(li)) + 8 * env(t, tk(43), tk(46), tk(50), tk(58)))
    c.rot("torso", K((0, (0, 0, 0)), (10, (12, 0, 0)), (32, (14, 0, 0)), (li, (-14, 0, 0), "snap"), (43, (-15, 0, 0)),
                     (46, (40, 0, 0), "in3"), (50, (38, 0, 0)), (60, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (tremor(t, 12, 30, 31, 33, 1.0, 18) + tremor(t, li, li + 2, 42, 44, 1.0, 22)
                                        + tremor(t, 46, 46.5, 48, 52, 1.6, 26), tremor(t, 12, 30, 31, 33, 0.8, 15, 1), 0))
    c.rot("neck", K((0, (0, 0, 0)), (10, (-6, 0, 0)), (32, (-8, 0, 0)), (li, (-18, 0, 0), "snap"), (43, (-16, 0, 0)),
                    (46, (-14, 0, 0), "in3"), (50, (-14, 0, 0)), (60, (0, 0, 0))))
    for s, nm in SIDES:
        c.rot(f"{nm}_hand", K((0, (0, 0, 0)), (10, M((-34, 0, -20), s)), (32, M((-40, 0, -24), s)), (li, M((10, 0, 10), s), "snap"),
                              (43, M((0, 0, 0), s)), (46, M((0, 0, -10), s), "in3"), (60, (0, 0, 0))))
    hits = _bow_slam(c, 46)
    for s, nm in SIDES:
        solved_arm(c, nm, ((0, ((0, 0, 0), 0)), (10, (M((-80, 0, 36), s), -26)), (32, (M((-70, 0, 28), s), -40)),
                           (li, (M((-10, 0, 156), s), -14), "snap"), (43, (M((-10, 0, 154), s), -16)), (46, hits[s], "in3"),
                           (50, hits[s]), (60, ((0, 0, 0), 0))))
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((10 * math.sin(TAU * (t - tk(10)) * 1.6) * gather(t), 0,
                                                       8 * (1 - math.cos(TAU * (t - tk(10)) * 1.6)) * gather(t)), s))
    core(c, ((0, 1.0), (10, 1.1), (32, 1.6, "in"), (li, 1.7, "snap"), (43, 1.7), (46, 1.9, "snap"), (50, 1.2), (60, 1.0)))
    ambient(c, tk(60), amp=0.6)
    for k, nm in enumerate(CAPES):
        c.rot(nm, K((0, (0, 0, 0)), (10, (-6 - 2 * k, 0, 0)), (32, (-8 - 3 * k, 0, 0)), (li + k, (14 + 4 * k, 0, 0), "snap"),
                    (46 + k, (14 + 4 * k, 0, 0), "in3"), (56, (4, 0, 0)), (60, (0, 0, 0))))
    return finish(c)


def anim_rift_storm():
    """rift_storm 20+6+14 = 40 (stage 3): draws its arms in crossed over its core, hunched, the core gathering (0-8),
    trembling (8-18), throws its arms wide and up at 20 (four rifts tear open round it), head thrown back, chest out,
    holds (to 26), lowers them into the stage-3 crouch."""
    c = attack_clip("rift_storm", 20, 6, 14, ends=(8, 28))
    hipT = T((0, (0, 0, 0)), (8, (0, -6.0, 0.8)), (18, (0, -6.5, 0.8)), (20, (0, 0.5, -0.2), "snap"), (26, (0, 0.2, 0)), (40, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (8, (10, 0, 0)), (18, (11, 0, 0)), (20, (-6, 0, 0), "snap"), (26, (-5, 0, 0)), (40, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 8, 12, 17, 19, 0.4, 21), 0)), body_rot=v3(bodyT),
                 knee_out=lambda t: 9 * env(t, tk(2), tk(8), tk(18), tk(21)))
    c.rot("torso", K((0, (0, 0, 0)), (8, (22, 0, 0)), (18, (24, 0, 0)), (20, (-16, 0, 0), "snap"), (26, (-14, 0, 0)), (32, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (tremor(t, 8, 12, 17, 19, 1.4, 21), tremor(t, 8, 12, 17, 19, 0.8, 18, 5), 0))
    c.rot("neck", K((0, (0, 0, 0)), (8, (-8, 0, 0)), (18, (-8, 0, 0)), (20, (-20, 0, 0), "snap"), (26, (-18, 0, 0)), (32, (0, 0, 0))))
    sym(c, "{}_arm", (0, (0, 0, 0)), (8, (-62, 0, -2)), (18, (-64, 0, -3)), (20, (-16, 0, 112), "snap"), (26, (-16, 0, 108)),
        (32, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (8, (-90, 0, 0)), (18, (-92, 0, 0)), (20, (-10, 0, 0), "snap"), (26, (-12, 0, 0)), (32, (0, 0, 0)))
    sym(c, "{}_hand", (0, (0, 0, 0)), (8, (-20, 0, 0)), (20, (20, 0, 20), "snap"), (32, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((tremor(t, 8, 12, 17, 19, 2.0, 23, s), 0, 0), s))
    core(c, ((0, 1.0), (8, 1.3), (18, 1.6, "in"), (20, 1.8, "snap"), (26, 1.6), (34, 1.0)))
    c.pos("crown", K((0, (0, 0, 0)), (20, (0, 1.6, 0), "snap"), (26, (0, 1.5, 0)), (32, (0, 0, 0))))
    ambient(c, tk(40), amp=0.6)
    for k, nm in enumerate(CAPES):
        c.rot(nm, K((0, (0, 0, 0)), (8, (-4, 0, 0)), (20 + k, (18 + 5 * k, 0, 0), "snap"), (26, (14, 0, 0)), (34, (0, 0, 0))))
    return finish(c)


# ------------------------------------------------------------------------------------------------ checks

def point_check(c, bone, p, target, first, last, what):
    """A bind-space point of ``bone`` on ``target`` (model pixels) on every tick from ``first`` to ``last``."""
    worst = (0.0, 0)
    for k in range(first, last + 1):
        d = float(np.linalg.norm(rk.world_point(rig(), c, tk(k), bone, p) - np.asarray(target, float)))
        worst = max(worst, (d, k))
    print(f"  {c.name}: {what} off by {worst[0]:.2f} at most (tick {worst[1]})")
    assert worst[0] <= POINT_TOL, f"{c.name}: {what} leaves its point by {worst[0]:.2f} at tick {worst[1]}"


# The intro's End portal (EnderColossus.openPortal, model pixels at stage 1): two black squares 45 degrees apart, square to
# the body, PORTAL_RADIUS (2.1 blocks) from the middle to each side, in a rim PORTAL_RIM (0.25) wider.
PORTAL_POOL, PORTAL_RIM_EDGE = 2.1 * 16, 2.35 * 16
# How high over the rim the intro's fists hover a tick before they come down on it (model pixels).
INTRO_HOVER = 6.0


def _in_portal(x, z, r):
    return max(abs(x), abs(z)) <= r + 1e-6 or (abs(x) + abs(z)) / math.sqrt(2) <= r + 1e-6


def pool_check(c, grip, last):
    """The intro's arms come out of the ground only through the portal: until a tick before ``grip`` every point where
    an arm, forearm or hand crosses the ground lies on the black pool, from then to ``last`` (the fists coming down on
    the pool's edge and rim) on the pool or its rim; every half tick."""
    R = rig()
    arms = {f"{nm}_{b}" for nm in ("right", "left") for b in ("arm", "forearm", "hand")}
    worst = (0.0, 0.0)
    for h in range(0, 2 * last + 1):
        k = h / 2
        edge = PORTAL_POOL if k < grip - 1 else PORTAL_RIM_EDGE
        for f in R.gp.collect_faces(R.geo, rk.clip_pose(c, tk(k))):
            if f[0] not in arms:
                continue
            pts = f[2]
            for i in range(4):
                p0, p1 = pts[i], pts[(i + 1) % 4]
                if (p0[1] < 0) == (p1[1] < 0):
                    continue
                q = p0 + p0[1] / (p0[1] - p1[1]) * (p1 - p0)
                if not _in_portal(q[0], q[2], edge):
                    out = min(max(abs(q[0]), abs(q[2])) - edge, (abs(q[0]) + abs(q[2])) / math.sqrt(2) - edge)
                    worst = max(worst, (out, k))
    print(f"  {c.name}: the arms leave the ground past the portal by {worst[0]:.2f} at most (tick {worst[1]:g})")
    assert worst[0] <= 0.5, f"{c.name}: an arm comes out of the ground {worst[0]:.2f} past the portal at tick {worst[1]:g}"


# How far anything but the feet may go below the ground where a clip keeps the Colossus above it (model pixels).
GROUND_TOL = 1.2


def ground_check(c, first, last):
    """Nothing but the feet below the ground (beyond ``GROUND_TOL``) on any tick from ``first`` to ``last``: the knees of
    a kneel rest on it, the tabard and the cape swing clear (``tabard_clear``, ``cape_clear``)."""
    R = rig()
    worst = (0.0, "", 0)
    for k in range(first, last + 1):
        for f in R.gp.collect_faces(R.geo, rk.clip_pose(c, tk(k))):
            if f[0] in ("right_foot", "left_foot") or f[0].startswith("stage"):
                continue
            worst = max(worst, (-float(f[2][:, 1].min()), f[0], k))
    print(f"  {c.name}: lowest below the ground {worst[0]:.2f} ({worst[1]} at tick {worst[2]})")
    assert worst[0] <= GROUND_TOL, f"{c.name}: the {worst[1]} sinks {worst[0]:.2f} into the ground at tick {worst[2]}"


def crack_check(c, cracks):
    """Each crack's flash point (EnderColossus.DEATH_CRACK_AT, exported) on its part as the clip shows it then."""
    worst = (0.0, "", 0)
    for (part, bone, p), at in zip(CRACKS, cracks):
        k = at + CRACK_FLASH
        now = rk.world_point(rig(), c, tk(k), bone, p)
        d = float(np.linalg.norm(now - np.array(TIMINGS.point("death_crack_" + part))))
        print(f"  {c.name}: the {part} is at {np.round(now, 1).tolist()} on tick {k}")
        worst = max(worst, (d, part, k))
    print(f"  {c.name}: worst crack off its part by {worst[0]:.2f} ({worst[1]} at tick {worst[2]})")
    assert worst[0] <= POINT_TOL, f"{c.name}: the {worst[1]}'s crack flashes {worst[0]:.2f} off it at tick {worst[2]}"


# ------------------------------------------------------------------------------------------------ scenes

# A kneeling foot: on its toes, the heel up (its pitch, degrees), the knee just on the ground.
KNEEL_PITCH = 80
KNEEL_ANKLE = (6.5, 18.0)    # how far the ankle steps up and back as the foot tips onto its toes


def kneel_feet(t, right=None, left=None):
    """Feet for kneeling: each side (t0, t1) steps its ankle back and tips the foot onto its toes (the knee comes down
    with the hip), or None to keep it planted; ``(t0, t1, t2, t3)`` also steps back up."""
    k = t / 0.05
    out = {}
    for nm, spec, off in (("right", right, (-0.5, KNEEL_ANKLE[0], KNEEL_ANKLE[1])), ("left", left, (0.5, KNEEL_ANKLE[0], KNEEL_ANKLE[1]))):
        if spec is None:
            out[nm] = ((0, 0, 0), (0, 0, 0))
            continue
        a, b = spec[0], spec[1]
        p = rk.step_arc(k, a, b, (0, 0, 0), off, 2.5)
        pitch = KNEEL_PITCH * min(1.0, max(0.0, (k - a) / (b - a)))
        if len(spec) > 2 and k > spec[2]:
            p = rk.step_arc(k, spec[2], spec[3], off, (0, 0, 0), 2.5)
            pitch = KNEEL_PITCH * (1 - min(1.0, max(0.0, (k - spec[2]) / (spec[3] - spec[2]))))
        out[nm] = (tuple(p), (pitch, 0, 0))
    return out


# How far the hip comes down for a kneel (the knee on the ground).
KNEEL_HIP = -18.0


def anim_stagger():
    """stagger (50): rocked back (0-4), sinks onto its right knee, leaning over it with both fists on the ground (the left
    foot stepped forward), head hanging, the core dim, twitching (4-38), pushes back up (38-50)."""
    assert TIMINGS.scene("stagger") == 50, "stagger: authored for 50 ticks"
    c = Clip("stagger", tk(TIMINGS.scene("stagger")))
    hipT = T((0, (0, 0, 0)), (4, (0, -0.8, 2.0), "out"), (12, (0.8, KNEEL_HIP, 1.0)), (38, (0.8, KNEEL_HIP + 0.4, 1.0)),
             (48, (0, -0.6, 0)), (50, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (4, (-6, 0, 0), "out"), (12, (8, -6, 2)), (38, (8, -6, 2)), (48, (1, 0, 0)), (50, (0, 0, 0)))
    twitch = lambda t: sum(pulse(t, a, 1, 4) for a in (17, 26, 33))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -0.5 * twitch(t), 0)), body_rot=v3(bodyT),
                 feet=lambda t: {**kneel_feet(t, right=(3, 10, 39, 47)),
                                 "left": (tuple(rk.step_arc(t / 0.05, 3, 9, (0, 0, 0), (1.0, 0, -8.0), 3.0) if t / 0.05 < 39 else
                                                rk.step_arc(t / 0.05, 40, 47, (1.0, 0, -8.0), (0, 0, 0), 3.0)), (0, 0, 0))},
                 knee_out=lambda t: 6 * env(t, tk(4), tk(12), tk(38), tk(48)))
    c.rot("torso", K((0, (0, 0, 0)), (4, (-14, 0, 0), "out"), (12, (30, -6, -1)), (38, (28, -6, -1)), (48, (2, 0, 0)), (50, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (3 * twitch(t), 2 * shake(t, 9, 1.0, 2) * env(t, tk(12), tk(16), tk(34), tk(38)), 0))
    c.rot("neck", K((0, (0, 0, 0)), (4, (-10, 0, 0), "out"), (12, (10, 0, 0)), (38, (10, 0, 0)), (46, (0, 0, 0))))
    c.rot("head", K((0, (0, 0, 0)), (4, (-14, 0, 0), "out"), (12, (18, 0, 6)), (38, (16, 0, 6)), (42, (-4, 0, 0)), (50, (0, 0, 0))))
    c.f("head", "rotation", lambda t: (0, 6 * math.sin(TAU * (t - tk(18)) / 1.1) * env(t, tk(18), tk(24), tk(32), tk(38)), 0))
    fist_r = solve(c, 12, -1, (-20.0, 2.5, -14.0), (-30, 0, 10, -20), strict=CONTACT_TOL)
    fist_l = solve(c, 12, 1, (30.0, 2.5, -6.0), (-10, 0, 24, -20), strict=CONTACT_TOL)
    c.rot("right_arm", K((0, (0, 0, 0)), (4, (24, 0, 34), "out"), (12, tuple(fist_r.arm)), (38, tuple(fist_r.arm)), (48, (-4, 0, 2)),
                         (50, (0, 0, 0))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (4, (-20, 0, 0)), (12, tuple(fist_r.fore)), (38, tuple(fist_r.fore)), (50, (0, 0, 0))))
    c.rot("left_arm", K((0, (0, 0, 0)), (4, M((24, 0, 34), 1), "out"), (12, tuple(fist_l.arm)), (38, tuple(fist_l.arm)),
                        (48, M((-4, 0, 2), 1)), (50, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (4, (-20, 0, 0)), (12, tuple(fist_l.fore)), (38, tuple(fist_l.fore)), (50, (0, 0, 0))))
    core(c, ((0, 1.0), (4, 1.35), (12, 0.65), (38, 0.65), (46, 1.0)))
    c.f("core", "scale", lambda t: (1 - 0.3 * twitch(t),) * 3)
    c.rot("crown", K((0, (0, 0, 0)), (4, (-6, 0, 0)), (12, (4, 0, 4)), (38, (4, 0, 4)), (46, (0, 0, 0))))
    ambient(c, tk(50), amp=0.8)
    for k, nm in enumerate(CAPES):
        c.rot(nm, K((0, (0, 0, 0)), (4, (8 + 4 * k, 0, 0), "out"), (12, (2, 0, 0)), (38, (2, 0, 0)), (50, (0, 0, 0))))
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
            y = 2.8 * math.sin(math.pi * min(1, max(0, (k - o) / 6)))
            p0 = out[nm][0]
            out[nm] = ((p0[0], y, p0[2]), (0, 0, 0))
        return out
    return f


def _cape_track(c, keys):
    """The cape's billow over tick keys: (tick, degrees[, ease]) on the top segment, shared down (CAPE_SHARE, a lag)."""
    for k, nm in enumerate(CAPES):
        c.rot(nm, K(*[(kk[0] + (k if 0 < kk[0] < 60 else 0), (kk[1] * (1.0 + 0.4 * k), 0, 0)) + tuple(kk[2:]) for kk in keys]))


def anim_phase2():
    """phase2 (70): jolted as the void wells up in it (0-3), hunches, drawing its arms in about its core as the crystals
    burst from its shoulders and back (3-12), rears up as the void surges through it on "surge" (14): arms flung wide and
    down, chest out, head back, the core and the new chest eyes blazing, the cape flung up (14-20), holds it, shaking with
    power (to 44), settles into the braced stage-2 stance (44-60)."""
    assert TIMINGS.scene("transition", "cinematic") == 70, "phase2: authored for a 70-tick stage change"
    c = Clip("phase2", tk(70))
    S = TIMINGS.beat("phase2", "surge")[0]
    a, b = POSE[0], POSE[1]
    trem = lambda t: tremor(t, S + 2, S + 6, 42, 48, 1.0, 20)
    hipT = T((0, a["hip"]), (3, (0, 0.5, 1.2), "out"), (S - 2, (0, -5.0, 0.8)), (S, (0, -0.5, 0.2), "snap"), (44, (0, -1.0, 0.2)),
             (60, b["hip"]), (70, b["hip"]))
    bodyT = T((0, a["body"]), (3, (-5, 0, 0), "out"), (S - 2, (10, 0, 0)), (S, (-6, 0, 0), "snap"), (44, (-5, 0, 0)), (60, b["body"]),
              (70, b["body"]))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, 0.4 * trem(t), 0)), body_rot=v3(bodyT), feet=_stage_feet(0, 1),
                 knee_out=lambda t: float(T((0, (a["knee"], 0, 0)), (S - 2, (8, 0, 0)), (44, (6, 0, 0)), (60, (b["knee"], 0, 0)))(t)[0]))
    c.rot("torso", K((0, a["torso"]), (3, (-10, 0, 0), "out"), (S - 2, (22, 0, 0)), (S, (-14, 0, 0), "snap"), (44, (-12, 0, 0)),
                     (60, b["torso"]), (70, b["torso"])))
    c.f("torso", "rotation", lambda t: (1.4 * trem(t), shake(t, 16, 1.0, 3) * env(t, tk(S + 2), tk(S + 6), tk(42), tk(48)), 0))
    c.rot("neck", K((0, a["neck"]), (3, (-6, 0, 0), "out"), (S - 2, (6, 0, 0)), (S, (-8, 0, 0), "snap"), (44, (-8, 0, 0)),
                    (60, b["neck"]), (70, b["neck"])))
    c.rot("head", K((0, (0, 0, 0)), (3, (-12, 0, 0), "out"), (S - 2, (12, 0, 0)), (S, (-20, 0, 0), "snap"), (44, (-18, 0, 0)),
                    (60, (0, 0, 0)), (70, (0, 0, 0))))
    sym(c, "{}_arm", (0, a["arm"]), (3, (10, 0, 30), "out"), (S - 2, (-56, 0, -4)), (S, (10, 0, 62), "snap"), (44, (12, 0, 52)),
        (60, b["arm"]), (70, b["arm"]))
    sym(c, "{}_forearm", (0, a["fore"]), (3, (-10, 0, 0), "out"), (S - 2, (-100, 0, 0)), (S, (-14, 0, 0), "snap"), (44, (-16, 0, 0)),
        (60, b["fore"]), (70, b["fore"]))
    sym(c, "{}_hand", (0, (0, 0, 0)), (S - 2, (-20, 0, 0)), (S, (10, 0, 24), "snap"), (44, (8, 0, 20)), (60, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((shake(t, 23, 1.4, s) * env(t, tk(S + 2), tk(S + 6), tk(42), tk(48)), 0, 0), s))
    core(c, ((0, 1.0), (3, 1.3), (S - 2, 0.7), (S, 1.8, "snap"), (44, 1.6), (60, 1.0)))
    c.pos("crown", K((0, (0, 0, 0)), (S, (0, 2.0, 0), "snap"), (44, (0, 1.8, 0)), (60, (0, 0, 0))))
    ambient(c, tk(70), amp=1.0)
    _cape_track(c, ((0, 0), (3, 4, "out"), (S - 2, -4), (S, 18, "snap"), (44, 14), (60, b["cape"]), (70, b["cape"])))
    return finish(c)


def anim_phase3():
    """phase3 (70): doubled over as the void slams through it (0-4), rises, its arms climbing over its head, gathering the
    void as the spike crown grows (4-14), the surge (16): its arms thrown wide, head back, a roar, the core blazing, the
    cape flung up; holds it, shaking (to 44), drops into the crouched stage-3 stance (44-60)."""
    assert TIMINGS.scene("transition", "cinematic") == 70, "phase3: authored for a 70-tick stage change"
    c = Clip("phase3", tk(70))
    S = TIMINGS.beat("phase3", "surge")[0]
    a, b = POSE[1], POSE[2]
    trem = lambda t: tremor(t, S + 2, S + 6, 42, 48, 1.0, 20)
    hipT = T((0, a["hip"]), (4, (0, -6.0, 0.6), "snap"), (S - 3, (0, -0.5, 0.2), "out"), (S, (0, -2.0, 0.2), "snap"), (44, (0, -2.4, 0.4)),
             (60, b["hip"]), (70, b["hip"]))
    bodyT = T((0, a["body"]), (4, (14, 0, 0), "snap"), (S - 3, (-6, 0, 0), "out"), (S, (-4, 0, 0), "snap"), (44, (-3, 0, 0)),
              (60, b["body"]), (70, b["body"]))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, 0.4 * trem(t), 0)), body_rot=v3(bodyT), feet=_stage_feet(1, 2, (8, 11)),
                 knee_out=lambda t: float(T((0, (a["knee"], 0, 0)), (4, (8, 0, 0)), (S - 3, (4, 0, 0)), (44, (8, 0, 0)),
                                            (60, (b["knee"], 0, 0)))(t)[0]))
    c.rot("torso", K((0, a["torso"]), (4, (28, 0, 0), "snap"), (S - 3, (-14, 0, 0), "out"), (S, (-16, 0, 0), "snap"), (44, (-14, 0, 0)),
                     (60, b["torso"]), (70, b["torso"])))
    c.f("torso", "rotation", lambda t: (1.4 * trem(t), shake(t, 16, 1.0, 3) * env(t, tk(S + 2), tk(S + 6), tk(42), tk(48)), 0))
    c.rot("neck", K((0, a["neck"]), (4, (10, 0, 0), "snap"), (S - 3, (-10, 0, 0), "out"), (S, (-12, 0, 0), "snap"), (44, (-10, 0, 0)),
                    (60, b["neck"]), (70, b["neck"])))
    c.rot("head", K((0, (0, 0, 0)), (4, (16, 0, 0), "snap"), (S - 3, (-14, 0, 0), "out"), (S, (-26, 0, 0), "snap"), (44, (-22, 0, 0)),
                    (60, (0, 0, 0)), (70, (0, 0, 0))))
    sym(c, "{}_arm", (0, a["arm"]), (4, (-30, 0, 20), "snap"), (S - 3, (-14, 0, 150), "out"), (S, (-24, 0, 100), "snap"),
        (44, (-36, 0, 88)), (60, b["arm"]), (70, b["arm"]))
    sym(c, "{}_forearm", (0, a["fore"]), (4, (-40, 0, 0), "snap"), (S - 3, (-24, 0, 0), "out"), (S, (-12, 0, 0), "snap"),
        (44, (-14, 0, 0)), (60, b["fore"]), (70, b["fore"]))
    sym(c, "{}_hand", (0, (0, 0, 0)), (S - 3, (10, 0, -10)), (S, (14, 0, 24), "snap"), (44, (12, 0, 20)), (60, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((shake(t, 23, 1.4, s) * env(t, tk(S + 2), tk(S + 6), tk(42), tk(48)), 0, 0), s))
    core(c, ((0, 1.0), (4, 0.6, "snap"), (S - 3, 1.4), (S, 1.9, "snap"), (44, 1.7), (60, 1.0)))
    c.pos("crown", K((0, (0, 0, 0)), (S, (0, 2.4, 0), "snap"), (44, (0, 2.0, 0)), (60, (0, 0, 0))))
    ambient(c, tk(70), amp=1.2)
    _cape_track(c, ((0, a["cape"]), (4, -2, "snap"), (S - 3, 6), (S, 22, "snap"), (44, 18), (60, b["cape"]), (70, b["cape"])))
    return finish(c)


def anim_intro():
    """intro (120): it climbs out of an End portal in the ground (EnderColossus.onIntro opens it as the scene begins):
    under the ground at first (0-4), its hands reach straight up out of the pool, its crown and head after them (4-8), its
    fists swing out over the rim (8-11) and slam onto the pool's edge and rim on "grip" (12: EnderColossus.INTRO_GRIP_*,
    measured; nothing comes out of the ground past the portal: pool_check), it hauls itself up on them (12-20), lets go
    and steps up out of it, the right foot then the left (20-30: on both feet on "out", risen by the veterans' 40-tick
    cut), the portal closes on "close" under it (Java), it straightens and looks about the arena (34-60), gathers (60-66)
    and roars on "roar" (66: arms flung wide, head back, the core blazing), holds it (to 88), settles into the idle
    (88-112)."""
    assert (TIMINGS.scene("intro", "cinematic"), TIMINGS.scene("intro", "veteran")) == (120, 40), "intro: authored for 120 / 40"
    c = Clip("intro", tk(120))
    G = TIMINGS.beat("intro", "grip")[0]
    O = TIMINGS.beat("intro", "out")[0]
    R = TIMINGS.beat("intro", "roar")[0]
    lag = TIMINGS.lead_scene
    assert G < 20 < O and O + lag <= 40 and TIMINGS.beat("intro", "close")[0] >= O, "intro: out of the portal by the veterans' 40"
    rise = T((0, (0, -118.0, 0)), (4, (0, -118.0, 0)), (G, (0, -48.0, 0), "out"), (20, (0, -30.0, 0)), (26, (0, -8.0, 0.6), "out"),
             (O, (0, -1.0, 0.4)), (O + 3, (0, -2.5, 0.4)), (O + 8, (0, 0, 0)), (R - 6, (0, -3.0, 0.6)), (R, (0, 0.5, 0), "snap"),
             (88, (0, 0, 0)), (120, (0, 0, 0)))
    bodyT = T((0, (10, 0, 0)), (G, (10, 0, 0)), (20, (16, 0, 0)), (26, (10, 0, 0)), (O, (3, 0, 0)), (O + 8, (0, 0, 0)),
              (R - 6, (6, 0, 0)), (R, (-6, 0, 0), "snap"), (88, (-5, 0, 0)), (104, (0, 0, 0)), (120, (0, 0, 0)))
    hy = lambda t: float(rise(t)[1])

    def feet(t):
        k = t / 0.05
        hang = (0.0, hy(t) + 3.0, 2.0)       # under the ground the legs hang under it, a little back
        out = {}
        for nm, s, a0, a1, to in (("right", -1, 20, 25, (-1.0, 0, -4.0)), ("left", 1, 24, O, (1.0, 0, 1.5))):
            if k < a0:
                p = np.array(hang)
            else:
                start = np.array((0.0, float(rise(tk(a0))[1]) + 3.0, 2.0))
                p = rk.step_arc(k, a0, a1, start, to, 3.0)
                if k > O + 2:
                    p = rk.step_arc(k, O + 3, O + 8, np.asarray(to, float), (0, 0, 0), 2.0)
            out[nm] = (tuple(p), (0, 0, 0))
        return out
    legs().apply(c, hip=v3(rise), body_rot=v3(bodyT), feet=feet,
                 knee_out=lambda t: 6 * env(t, tk(18), tk(24), tk(O), tk(O + 8)) + 6 * env(t, tk(R - 8), tk(R - 4), tk(R), tk(R + 4)))
    c.rot("torso", K((0, (10, 0, 0)), (G, (10, 0, 0)), (20, (18, 0, 0)), (26, (12, 0, 0)), (O, (4, 0, 0)), (O + 8, (0, 0, 0)),
                     (44, (0, 0, 0)), (50, (0, -10, 0)), (54, (0, -10, 0)), (58, (0, 10, 0)), (60, (0, 4, 0)),
                     (R - 6, (14, 0, 0)), (R, (-16, 0, 0), "snap"), (88, (-14, 0, 0)), (104, (0, 0, 0)), (120, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (tremor(t, R, R + 3, 84, 90, 1.4, 20), shake(t, 15, 0.8, 3) * env(t, tk(R), tk(R + 3), tk(84), tk(90)), 0))
    c.rot("neck", K((0, (-20, 0, 0)), (G, (-20, 0, 0)), (20, (-8, 0, 0)), (O, (0, 0, 0)), (60, (0, 0, 0)), (R - 6, (8, 0, 0)),
                    (R, (-12, 0, 0), "snap"), (88, (-10, 0, 0)), (104, (0, 0, 0))))
    c.rot("head", K((0, (-10, 0, 0)), (G, (-8, 0, 0)), (20, (0, 0, 0)), (O + 8, (0, 0, 0)), (44, (0, 0, 0)), (50, (0, -36, 0)),
                    (54, (0, -36, 0)), (58, (0, 30, 0)), (60, (0, 18, 0)), (R - 6, (10, 0, 0)), (R, (-24, 0, 0), "snap"),
                    (88, (-20, 0, 0)), (104, (0, 0, 0)), (120, (0, 0, 0))))
    # the fists: up out of the pool, onto the rim on "grip" (solved every 2 ticks while it hauls itself up), let go
    # Under the ground the arms reach straight up, so the hands rise through the pool (not the solid ground round it);
    # once above it they swing out to hover over the rim (solved) and come down onto it.
    grips, hover = {}, {}
    for s, nm in SIDES:
        grips[s] = [(k, solve(c, k, s, INTRO_GRIP[nm], (-40, 0, 50, -60), strict=POINT_TOL)) for k in range(G, 21, 2)]
    for s, nm in SIDES:
        hover[s] = solve(c, G - 1, s, INTRO_GRIP[nm] + np.array([0.0, INTRO_HOVER, 0.0]), (-40, 0, 70, -60), strict=POINT_TOL)
    for s, nm in SIDES:
        keys = [(0, (M((14, 0, 176), s), -8)), (8, (M((10, 0, 172), s), -10)), (G - 1, hover[s])]
        keys += [(k, r, "out" if k == G else "lin") for k, r in grips[s]]
        keys += [(24, (M((-30, 0, 40), s), -30)), (O, (M((-10, 0, 14), s), -12)), (O + 8, ((0, 0, 0), 0)), (60, ((0, 0, 0), 0)),
                 (R - 6, (M((-56, 0, -4), s), -100)), (R, (M((-20, 0, 118), s), -12), "snap"), (88, (M((-20, 0, 114), s), -14)),
                 (104, ((0, 0, 0), 0)), (120, ((0, 0, 0), 0))]
        solved_arm(c, nm, keys)
        c.rot(f"{nm}_hand", K((0, (0, 0, 0)), (G - 2, M((20, 0, 10), s)), (G, M((0, 0, 0), s), "snap"), (20, (0, 0, 0)),
                              (R, M((14, 0, 24), s), "snap"), (88, M((12, 0, 20), s)), (104, (0, 0, 0))))
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((shake(t, 23, 1.4, s) * env(t, tk(R), tk(R + 3), tk(84), tk(90)), 0, 0), s))
    core(c, ((0, 0.6), (G, 0.8), (O, 1.1), (60, 1.1), (R - 6, 0.8), (R, 1.9, "snap"), (88, 1.7), (104, 1.0)))
    c.pos("crown", K((0, (0, 0, 0)), (R, (0, 2.0, 0), "snap"), (88, (0, 1.8, 0)), (104, (0, 0, 0))))
    ambient(c, tk(120), amp=1.0)
    _cape_track(c, ((0, 0), (20, 0), (O, 6), (O + 8, 0), (R - 6, -2), (R, 18, "snap"), (88, 14), (104, 0), (120, 0)))
    finish(c, active=lambda t: hy(t) > -12, ends="end")
    for s, nm in SIDES:
        point_check(c, f"{nm}_hand", fist(s), INTRO_GRIP[nm], G, 20, f"the {nm} fist on the rim")
    pool_check(c, G, 20)
    return c


def anim_death():
    """death (140, held): rocked by the blow (0-5), reeling; a crack of void breaks a part off on each crack beat (14: the
    right pauldron bursts off, 26: the spires snap off its back, 38: the crown flies off its head), each tumbling away
    and dissolving; it sinks onto both knees (30-50), fists on the ground, head hanging, the core dimming; the void opens
    under it (64, Java), it shudders as the core flares one last time (84-95) and collapses into the void on "collapse"
    (96), plunging down as its pieces fly apart and dissolve (gone by 116). Removed at 140."""
    assert TIMINGS.scene("death", "cinematic") == 140, "death: authored for 140 ticks"
    c = Clip("death", tk(140), loop="hold")
    CR = TIMINGS.beat("death", "cracks")
    C = TIMINGS.beat("death", "collapse")[0]
    V = TIMINGS.beat("death", "void")[0]
    assert len(CR) == 3 and CR[-1] + 12 <= V < C and C + 20 < 140, "death: the beats must fit the clip"
    spasm = lambda t: sum(pulse(t, s, 2, 6) for s in CR)
    build = lambda t: env(t, tk(84), tk(92), tk(C), tk(C + 1))
    plunge = lambda t: 0.0 if t < tk(C) else ease("in", min(1.0, (t - tk(C)) / tk(20)))
    hipT = T((0, (0, 0, 0)), (5, (0, 0.6, 2.0), "out"), (14, (0, -2.0, 1.2)), (30, (0, -4.0, 1.0)), (50, (0, KNEEL_HIP + 1.4, 0.8)),
             (V, (0, KNEEL_HIP + 1.2, 0.8)), (C, (0, KNEEL_HIP + 1.0, 0.8)), (140, (0, KNEEL_HIP + 1.0, 0.8)))
    bodyT = T((0, (0, 0, 0)), (5, (-7, 0, 0), "out"), (30, (2, 0, 2)), (50, (6, 0, 2)), (V, (8, 0, 2)), (C, (10, 0, 2)), (140, (10, 0, 2)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -0.6 * spasm(t) + tremor(t, 84, 92, 94, C, 0.6, 24) - 100 * plunge(t), 0)),
                 body_rot=v3(bodyT), feet=lambda t: kneel_feet(t, right=(32, 42), left=(40, 50)),
                 knee_out=lambda t: 6 * min(1.0, t / tk(40)))
    # Bowed deep over its fists as it kneels (both on the ground, CONTACT_TOL; the hip high enough that the knees rest on
    # the ground, ground_check); the key at 40 keeps the pose the crown's crack flashes on (EnderColossus.DEATH_CRACK_AT)
    # where it was.
    c.rot("torso", K((0, (0, 0, 0)), (5, (-14, 0, 0), "out"), (14, (6, 0, -4)), (30, (8, 0, 4)), (40, (11, 0, 4)),
                     (50, (33, 0, -2)), (V, (33, 0, -2)), (84, (35, 0, -2), "in"), (C, (14, 0, 2)), (140, (14, 0, 2))))
    c.f("torso", "rotation", lambda t: (4 * spasm(t) + tremor(t, 5, 8, 26, 32, 1.2, 21) + tremor(t, 84, 90, 94, C, 2.2, 26),
                                        tremor(t, 5, 8, 26, 32, 0.8, 17, 3) + tremor(t, 84, 90, 94, C, 1.2, 23, 2), 0))
    c.rot("neck", K((0, (0, 0, 0)), (5, (-10, 0, 0), "out"), (30, (6, 0, 0)), (50, (14, 0, 0)), (C - 1, (18, 0, 0)), (C + 2, (-10, 0, 0), "snap"),
                    (140, (-10, 0, 0))))
    c.rot("head", K((0, (0, 0, 0)), (5, (-14, 0, 0), "out"), (14, (6, 0, 0)), (CR[2], (8, 0, 4)), (CR[2] + 2, (-16, 10, -8), "snap"),
                    (CR[2] + 8, (12, -4, 6)), (84, (24, 0, 8), "in"), (C - 1, (24, 0, 8)), (C + 2, (-20, 0, 0), "snap"), (140, (-20, 0, 0))))
    # fists to the ground before it as it kneels; flung up as it collapses
    kneel = {s: solve(c, 50, s, MP((-24.0, 2.5, -16.0), s), (-20, 0, 20, -20), strict=CONTACT_TOL) for s, _ in SIDES}
    for s, nm in SIDES:
        g = kneel[s]
        solved_arm(c, nm, ((0, ((0, 0, 0), 0)), (5, (M((-26, 0, 30), s), -36), "out"), (14, (M((-8, 0, 14 if s > 0 else 6), s), -14)),
                           (30, (M((-14, 0, 12), s), -18)), (50, g), (C - 1, g), (C + 2, (M((-30, 0, 120), s), -10), "snap"),
                           (140, (M((-30, 0, 120), s), -10))))
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((tremor(t, 84, 90, 94, C, 2.0, 23, s), 0, 0), s))
    # the parts the cracks break off: each bursts away, tumbling, and dissolves
    parts = (("right_pauldron", CR[0], (-10.0, 6.0, 2.0), (-60, 40, 80)), ("spires", CR[1], (0.0, 8.0, 12.0), (70, 0, 20)),
             ("crown", CR[2], (0.0, 10.0, -8.0), (-80, 40, 30)))
    for bone, at, fly, spin in parts:
        fly_t = lambda t, at=at: 0.0 if t < tk(at) else 1 - (1 - min(1.0, (t - tk(at)) / tk(10))) ** 2
        c.f(bone, "position", lambda t, f=np.asarray(fly, float), ft=fly_t: f * ft(t))
        c.f(bone, "rotation", lambda t, r=np.asarray(spin, float), ft=fly_t: r * ft(t))
        c.f(bone, "scale", lambda t, at=at: (1.0 if t < tk(at + 3) else max(0.0, 1 - (t - tk(at + 3)) / tk(9)),) * 3)
    core(c, ((0, 1.0), (5, 1.5), (14, 1.1), (50, 0.7), (84, 0.5), (C - 1, 1.9, "in"), (C + 4, 0.4), (140, 0.4)))
    c.f("core", "scale", lambda t: (1 - 0.5 * spasm(t) * (t < tk(60)),) * 3)
    # the collapse: the rest flies apart a little as it plunges into the void, and dissolves
    fly = {"head": (0, 6, -6), "left_pauldron": (12, 6, 1), "right_arm": (-8, 3, -1), "left_arm": (8, 3, -2), "torso": (0, 3, 2),
           "right_forearm": (-6, -2, -6), "left_forearm": (6, -1, -6)}
    spin = {"head": (-40, 30, 30), "left_pauldron": (-30, -50, -80), "right_arm": (-30, 20, 50), "left_arm": (-30, -30, -60),
            "right_forearm": (60, 0, 30), "left_forearm": (50, 0, -40)}
    burst = lambda t: 0.0 if t < tk(C) else 1 - (1 - min(1.0, (t - tk(C)) / tk(12))) ** 2
    for bn, fv in fly.items():
        c.f(bn, "position", lambda t, fv=np.asarray(fv, float): fv * burst(t))
    for bn, pv in spin.items():
        c.f(bn, "rotation", lambda t, pv=np.asarray(pv, float): pv * burst(t))
    gone = lambda t, a, b: 1.0 if t < tk(a) else max(0.0, 1 - min(1.0, (t - tk(a)) / tk(b - a)) ** 2)
    for bn in ("head", "right_forearm", "left_forearm", "left_pauldron", "right_shin", "left_shin", "cape_top"):
        c.f(bn, "scale", lambda t: (max(0.0, gone(t, C + 2, C + 14)),) * 3)
    for bn in ("torso", "right_leg", "left_leg"):
        c.f(bn, "scale", lambda t: (gone(t, C + 6, C + 18),) * 3)
    c.f("body", "scale", lambda t: (gone(t, C + 10, C + 20),) * 3)
    ambient(c, tk(140), amp=0.8)
    for k, nm in enumerate(CAPES):
        c.rot(nm, K((0, (0, 0, 0)), (5, (10 + 4 * k, 0, 0)), (30, (4, 0, 0)), (C, (6, 0, 0)), (C + 6, (14 + 4 * k, 0, 0), "out"),
                    (140, (14 + 4 * k, 0, 0))))
    finish(c, active=lambda t: t < tk(C + 2), ends="start")
    tabard_clear(c, active=lambda t: t < tk(C + 2))
    crack_check(c, CR)
    ground_check(c, 0, C)
    return c


# ------------------------------------------------------------------------------------------------ the set

def anim_phase_legacy():
    """"phase": the 1.x stage-change clip, kept as the fallback the AI's grounding pulse names."""
    from ender_colossus import anim_phase, secondary as legacy_secondary
    return legacy_secondary(anim_phase())


def clips():
    return [anim_idle_p(0), anim_idle_p(1), anim_idle_p(2), anim_walk_p(0), anim_walk_p(1), anim_walk_p(2),
            anim_intro(), anim_phase2(), anim_phase3(), anim_death(), anim_stagger(), anim_phase_legacy(),
            anim_void_slam(), anim_ender_beam(), anim_rift_blink(), anim_portal_ambush(), anim_sky_inversion(),
            anim_shulker_barrage(), anim_healing_crystals(), anim_inversion(), anim_gravity_well(), anim_rift_storm()]


# Key ticks per clip for the sheets (animkit.sheet) and the stage the clip plays in: an attack's in server ticks, shown
# at the clip tick that plays then; a scene's or loop's in clip ticks.
SHEETS = {
    "idle": (1, "0:base,20:,40:,60:"),
    "idle_p2": (2, "0:base,16:,32:,48:"),
    "idle_p3": (3, "0:base,12:,24:,36:"),
    "walk": (1, "0:R strike,5:,10:,15:,20:L strike,30:"),
    "walk_p2": (2, "0:R strike,4:,9:,14:,18:L strike,27:"),
    "walk_p3": (3, "0:R strike,4:,8:,12:,16:L strike,24:"),
    "intro": (1, "0:under,6:,9:crown up,12:GRIP,16:haul,20:,23:R step,27:L step,30:OUT,34:close (veteran end),52:look,63:gather,66:ROAR,80:,96:,120:end"),
    "phase2": (2, "0:start,3:jolt,12:gather,14:SURGE,24:,40:hold,52:settling,70:end=idle_p2"),
    "phase3": (3, "0:start,4:doubled,13:arms up,16:SURGE,26:,40:hold,52:settling,70:end=idle_p3"),
    "death": (1, "0:blow,5:rocked,16:pauldron,28:spires,40:crown,50:kneels,64:void,80:,92:flare,97:COLLAPSE,102:,108:,116:gone"),
    "stagger": (1, "0:hit,4:rocked,12:kneels,24:twitch,40:rising,50:end"),
    "attack.void_slam": (1, "0:start,4:,9:,12:raised,15:,18:IMPACT,22:,27:,32:end"),
    "attack.ender_beam": (1, "0:start,8:rear,10:flare,11:IMPACT fire,20:,32:,42:sweep end,48:,55:end"),
    "attack.rift_blink": (1, "0:start,6:,9:wrapped,11:warp,12:STEP out,14:,16:IMPACT,20:,26:,32:end"),
    "attack.portal_ambush": (1, "0:start,7:,9:warp,10:STEP out,15:,20:lunge,24:IMPACT grab,34:hold,44:THROW,47:,54:,62:end"),
    "attack.sky_inversion": (1, "0:start,4:,7:flare,11:,12:IMPACT yank,17:,24:,30:end"),
    "attack.shulker_barrage": (2, "0:start,8:braced,12:IMPACT shot R,14:,18:shot L,20:,30:,37:,44:,49:end"),
    "attack.healing_crystals": (2, "0:start,8:low,12:,15:,16:IMPACT,20:,26:,34:end"),
    "attack.inversion": (2, "0:start,10:press,16:,20:IMPACT float,36:,56:,58:,60:SLAM,63:,68:,76:end"),
    "attack.gravity_well": (3, "0:start,10:reach,18:,26:,33:,34:LIFT,40:,44:,46:IMPACT crush,50:,60:end"),
    "attack.rift_storm": (3, "0:start,8:gathered,14:,19:,20:IMPACT tear,26:,32:,40:end"),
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
        out.append(sheet.sheet(FAMILY, NAME, n, keys, stage=stage, views=views, scale=2.4, frame=(150, 120)))
    return out


if __name__ == "__main__":
    import sys
    write()
    for p in sheets(sys.argv[1:] or None):
        print(p)
