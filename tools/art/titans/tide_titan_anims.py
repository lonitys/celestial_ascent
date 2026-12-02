"""Tide Titan animation set (boss overhaul 2.0), authored to the gameplay timings of titans/TideTitan.java, read from
its timings file (tools/art/timings/tide_titan.json; docs/bosses2/FROST-PILOT-NOTES.md, "Animations", explains the
workflow, and frost_titan_anims.py is the worked example this script follows).

Attack keys are written in server ticks (``K``/``T``: tick 0 = the attack's first tick, impact = windup ticks), as the
timing table reads; ``attack_clip`` (animkit.attacks, the shared timing contract) checks those windows against Java's
and bakes the clip ``lead`` ticks earlier, so on screen every impact lands on the server's impact tick. Every attack
clip runs exactly its attack's ticks and starts and ends on the base pose of the lowest stage it runs in (``POSE``).
Legs go through animkit.rig.Legs (the titan's legs hang from the root), so the feet stay planted or step where a key
says; fists and the trident's butt that must touch something are solved with animkit.rig.reach, and the trident is
turned to point where a key says (``aim``).

Base loops start on their stage's base pose, so a stage change's clip ends exactly where the new idle begins. Scene
clips (their lengths and beats from the timings file too): intro (120 ticks: crouched in a whirl of water, surging up
out of it, risen by tick 40 for the veterans' 40-tick intro), phase2/phase3 (70: the trident's butt strikes the
ground and the tide surges), death (140, held: it collapses and dissolves into water), stagger (50). They are not
retimed: Java times what it does around them to the clip (CelestialBoss.sceneTickOf).
"""
import math

import numpy as np
from scipy.optimize import least_squares

import geo_preview as gp
import stage_preview as sp
import titanlib as tl
from titanlib import Clip, Track, env, shake
from anim_helpers import TAU
from animkit import attacks
from animkit import euler
from animkit import rig as rk
from animkit import timings
from animkit.family import Family
from animkit.rig import tk

NAME = "tide_titan"
FAMILY = Family.of(gp, sp, tl)
# Java's timings (tools/art/timings/tide_titan.json, exported from TideTitan and checked by TimingsTests).
TIMINGS = timings.load(NAME)

SIDES = ((-1, "right"), (1, "left"))
# The walk, from Java (TitanBoss.exportWalk): the titan's steady ground speed in each stage (model pixels a second) and
# each stage's render scale. The walks' strides follow from them (animkit.rig.stride), so planted feet keep to the
# ground at every stage's size and speed (validate.py measures it: animkit.check.foot_slide).
WALK_SPEED = TIMINGS.point("walk_speed")
STAGE_SIZE = TIMINGS.point("stage_size")
# The walks' cycles (seconds, whole ticks), stages 1-3. The first draft's (1.2, 1.3, 1.15, its strides typed in) slid
# its planted feet 38, 35 and 13 % of the way the ground passed (it walks 2.7 blocks a second, 43 pixels: faster than
# the strides had it): the steps come quicker now, each as long as its crouch lets the legs reach.
WALK_PERIOD = (0.8, 0.95, 1.15)
_RIG = {}

# Where the trident's butt strikes the ground (model pixels): the stage changes, rising_tide and the intro's slam, where
# TideTitan throws up its splash (TideTitan.TRIDENT_BUTT, exported as a point).
TRIDENT_BUTT = TIMINGS.point("trident_butt")
# The trident's butt and tip, in its own bind space (the pommel's underside, the centre prong's point).
BUTT = (-16.0, -0.3, -6.5)
TIP = (-16.0, 77.0, -6.5)

# anim_check's bone groups for this model (python tools/art/animkit/check.py tide_titan --stage N).
CHECK = {
    "groups": {
        "trunk": ("body", "chest", "neck", "head", "jaw", "stage2_crown", "stage3_fin_crest", "stage3_neck_fin"),
        "r_arm": ("right_arm", "right_forearm", "stage2_right_shoulder"),
        "l_arm": ("left_arm", "left_forearm", "stage2_left_shoulder"),
        "trident": ("trident",),
        "r_leg": ("right_leg", "right_shin", "right_foot"),
        "l_leg": ("left_leg", "left_shin", "left_foot"),
    },
    "pairs": [("r_arm", "trunk"), ("l_arm", "trunk"), ("r_arm", "l_arm"), ("r_leg", "l_leg"),
              ("r_arm", "r_leg"), ("l_arm", "l_leg"), ("trident", "trunk"), ("trident", "l_arm"),
              ("trident", "r_leg"), ("trident", "l_leg")],
    "feet": {"right": "right_foot", "left": "left_foot"},
}


def rig():
    if "rig" not in _RIG:
        from tide_titan import build_model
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
            return self.legs.apply(c, hip, body_rot, feet, knee_out, hinge_follow, continuous=True)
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
                               feet_s, lambda t: knee0(t) + b["knee"] * w(t), hinge_follow, continuous=True)


def legs():
    rig()
    return _StageLegs(_RIG["legs"])


# ------------------------------------------------------------------------------------------------ attack clips

# The timing contract of every attack clip lives in animkit.attacks (the windows asserted against Java's, the lead,
# the stage pose): this boss's Attacks, its stage pose supplied by stage_base below.
ATTACKS = attacks.Attacks(TIMINGS, stage_base=lambda c: stage_base(c))
attack_clip = ATTACKS.clip
beat = ATTACKS.beat
# Retime of every attack clip by its name, for the sheets (their ticks are server ticks).
RETIMES = ATTACKS.retimes

# The bones a stage pose owns besides the legs, and how each side's arm values are written (authored for the right).
_STAGE_ROT = ("chest", "neck", "jaw", "trident", "tail", "tail_tip")


def stage_base(c):
    """The clip's stage pose on the trunk, head, arms, trident and tail, weighted (the legs get theirs via ``legs()``)."""
    b, w = POSE[c.stage], c.stage_w
    for bone in _STAGE_ROT:
        c.f(bone, "rotation", lambda t, v=np.asarray(b[bone], float): v * w(t))
    for (s, nm), arm, fore in (((-1, "right"), "rarm", "rfore"), ((1, "left"), "larm", "lfore")):
        c.f(f"{nm}_arm", "rotation", lambda t, v=np.asarray(M(b[arm], s)): v * w(t))
        c.f(f"{nm}_forearm", "rotation", lambda t, v=np.asarray(b[fore], float): v * w(t))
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
    """Overlapping action: ``bone`` turns against how its sources moved over the last ``lag`` seconds (the tail after
    the hips). srcs: [(bone, gain)]."""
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
    """The tail follows the hips and the chest; its tip follows the tail."""
    drag(c, "tail", [("body", 1.0), ("chest", 0.35)], lag=0.15, loop=loop, axes=(0.6, 1.0, 0.5))
    drag(c, "tail_tip", [("tail", 0.8), ("body", 0.5)], lag=0.12, loop=loop, axes=(0.6, 1.0, 0.5))


def fist(s, where="bottom"):
    """Bind-space points of a hand: its underside, its knuckles (front), its grip (the right's: the trident's pivot)."""
    if s < 0:
        return {"bottom": (-16.0, 16.0, -1.0), "front": (-16.0, 19.5, -5.5), "grip": (-16.0, 23.5, -6.5)}[where]
    return {"bottom": (16.0, 15.5, -3.0), "front": (16.0, 18.0, -6.0), "grip": (16.0, 19.5, -4.0)}[where]


def _check(c, t_tick, nm, r, strict, what):
    if strict is not None:
        assert r.err <= strict, f"{c.name} t{t_tick}: the {nm} {what} cannot reach its target, misses by {r.err:.2f}"
    elif r.err > 1.0:
        print(f"  ! {c.name} t{t_tick} {nm} {what} misses its target by {r.err:.1f}")


def solve(c, t_tick, s, target, guess, where="bottom", strict=None, point=None, **kw):
    """Arm/forearm rotation that puts that side's hand point (or ``point``, bind space on the forearm) on ``target`` at
    that tick, every other bone as keyed. A contact the gameplay depends on passes ``strict`` (units): missing it by
    more fails the build; a looser one only warns past a unit."""
    nm = "right" if s < 0 else "left"
    if getattr(c, "stage", 0):
        assert c.stage_w(tk(t_tick)) == 0, f"{c.name} t{t_tick}: solve where the stage pose has faded out"
    p = point if point is not None else fist(s, where)
    r = rk.reach(rig(), c, tk(t_tick), f"{nm}_arm", f"{nm}_forearm", p, target, M(guess[:3], s) + (guess[3],), **kw)
    _check(c, t_tick, nm, r, strict, "hand" if point is None else "trident")
    return r


def butt_point(trot=(0.0, 0.0, 0.0)):
    """The trident's butt in the right forearm's bind space, with the trident turned by ``trot`` against the hand (a
    point that then moves with the forearm, as ``solve`` takes it)."""
    R = rig()
    m = R.matrices({"trident": {"rotation": np.asarray(trot, float)}})
    p = R.point(m, "trident", BUTT)
    return tuple(float(x) for x in (np.linalg.inv(m["right_forearm"]) @ np.r_[p, 1.0])[:3])


def shaft(c, t_tick, along):
    """Where a point of the trident's shaft is at that tick ({along}: model pixels up the shaft from its grip)."""
    return rk.world_point(rig(), c, tk(t_tick), "trident", (-16.0, 23.5 + along, -6.5))


def aim(c, t_tick, direction, guess=(0.0, 0.0, 0.0), arm=None):
    """The trident's rotation (against the hand) that points its prongs along ``direction`` (model space) at that tick,
    the arm as keyed (or as ``arm`` = (arm, forearm) rotations has it); the turn stays near ``guess``."""
    R = rig()
    base = rk.clip_pose(c, tk(t_tick), skip={"trident"})
    if arm is not None:
        base["right_arm"] = dict(base.get("right_arm", {}), rotation=np.asarray(arm[0], float))
        base["right_forearm"] = dict(base.get("right_forearm", {}), rotation=np.asarray(arm[1], float))
    want = np.asarray(direction, float)
    want = want / np.linalg.norm(want)
    g = np.asarray(guess, float)

    def res(x):
        p = dict(base)
        p["trident"] = {"rotation": x}
        m = R.matrices(p)
        d = R.point(m, "trident", TIP) - R.point(m, "trident", BUTT)
        return np.r_[d / np.linalg.norm(d) - want, 0.002 * (x - g)]
    r = least_squares(res, g, diff_step=1e-3)
    return tuple(float(x) for x in r.x)


def trident_keys(c, *keys):
    """The trident's rotation keys over ticks; solved turns (``aim``, ``strike``) passed as ``euler.free(v)`` (or a share
    of one, ``0.8 * free``). GeckoLib interpolates each angle on its own between two keys, so a solved turn written as a
    far triple of the same rotation swings the long way round (the tidal wave's sweep went 260 degrees where 100 do):
    ``animkit.euler.keys`` picks each solved key's triple with every fixed key before and after it in view, the stage
    pose the clip already has on the trident included."""
    c.rot("trident", euler.keys(c, "trident", K(*keys), rig().rest_rot("trident")))


def strike(c, t_tick, target, guess=(25, 0, 4, -60), up=(0.05, 1.0, 0.1), strict=1.0):
    """The trident's butt on ``target`` at that tick, its shaft standing along ``up``: the right arm (solved) and the
    trident's turn against the hand (aimed), worked out together. Returns (arm reach, trident rotation)."""
    trot, g = (0.0, 0.0, 0.0), guess
    for _ in range(5):
        r = rk.reach(rig(), c, tk(t_tick), "right_arm", "right_forearm", butt_point(trot), target, g)
        trot = aim(c, t_tick, up, trot, arm=(r.arm, r.fore))
        g = tuple(r.arm) + (r.fore[0],)
    r = solve(c, t_tick, -1, target, g, point=butt_point(trot), strict=strict)
    return r, trot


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


def shrug(c):
    """Raised arms lift their shoulders out of the trunk: the shell pauldron sits above the shoulder pivot, so an arm
    raised past about 60 degrees would swing it into the head and the crown. The arm bone moves out and up with it."""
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
            return (s * 3.0 * k, 2.0 * k, 0.0)
        c.f(f"{nm}_arm", "position", f)


def solved(c, ends="both"):
    """The solved rotations (the legs' IK) settled on the triples the clip's neighbours start from (``ends``: "both", "end"
    for the intro, whose start is free, "start" for the held death; animkit.euler.settle), and the bake sampled finer
    wherever GeckoLib's per-axis lerp would carry the trident off its path between two samples (``TRIDENT_CHAIN``)."""
    euler.settle(c, ends)
    euler.sample_finer(c, TRIDENT_CHAIN, {b: rig().rest_rot(b) for b in TRIDENT_CHAIN})
    return c


# The trident's chain, root first: what GeckoLib lerps per axis between two samples to place it (euler.sample_finer).
TRIDENT_CHAIN = ["body", "chest", "right_arm", "right_forearm", "trident"]


def finish(c, loop=False, ends="both"):
    shrug(c)
    secondary(c, loop)
    return solved(c, ends)


# ------------------------------------------------------------------------------------------------ base poses

# The stage postures the loops start from and the stage-change clips end in. rarm/rfore: the trident arm; larm/lfore:
# the claw arm (authored as for the right, mirrored); armpos as for the right.
POSE = {
    0: dict(hip=(0, 0, 0), body=(0, 0, 0), chest=(0, 0, 0), neck=(0, 0, 0), jaw=(0, 0, 0), rarm=(0, 0, 0),
            rfore=(0, 0, 0), larm=(0, 0, 0), lfore=(0, 0, 0), trident=(0, 0, 0), tail=(0, 0, 0), tail_tip=(0, 0, 0),
            armpos=(0, 0, 0), fx=0.0, fz=(0.0, 0.0), knee=0.0),
    1: dict(hip=(0, -2.0, 0), body=(3, 0, 0), chest=(6, 0, 0), neck=(-8, 0, 0), jaw=(6, 0, 0), rarm=(-16, 0, 6),
            rfore=(-24, 0, 0), larm=(-10, 0, 14), lfore=(-30, 0, 0), trident=(14, 0, 2), tail=(8, 0, 0),
            tail_tip=(6, 0, 0), armpos=(0, 0.5, 0), fx=1.4, fz=(1.2, -1.2), knee=5.0),
    2: dict(hip=(0, -4.6, -0.6), body=(7, 0, 0), chest=(12, 0, 0), neck=(-19, 0, 0), jaw=(14, 0, 0), rarm=(-30, 0, 12),
            rfore=(-38, 0, 0), larm=(-24, 0, 24), lfore=(-46, 0, 0), trident=(30, 0, 4), tail=(16, 0, 0),
            tail_tip=(10, 0, 0), armpos=(0, 1.0, 0), fx=2.8, fz=(2.4, -2.8), knee=11.0),
}


def _aim_pose(p, direction):
    """The trident's turn against the hand in stage ``p``'s posture that points its prongs along ``direction``."""
    b, R = POSE[p], rig()
    base = {"body": {"rotation": np.asarray(b["body"], float), "position": np.asarray(b["hip"], float)},
            "chest": {"rotation": np.asarray(b["chest"], float)},
            "right_arm": {"rotation": np.asarray(b["rarm"], float), "position": np.asarray(b["armpos"], float)},
            "right_forearm": {"rotation": np.asarray(b["rfore"], float)}}
    want = np.asarray(direction, float) / np.linalg.norm(direction)

    def res(x):
        pose = dict(base)
        pose["trident"] = {"rotation": x}
        m = R.matrices(pose)
        d = R.point(m, "trident", TIP) - R.point(m, "trident", BUTT)
        return np.r_[d / np.linalg.norm(d) - want, 0.002 * x]
    return tuple(round(float(v), 2) for v in least_squares(res, np.array([40.0, 0, 0]), diff_step=1e-3).x)


# Stage 2 holds the trident tilted forward, stage 3 levelled before it like a spear, prongs a little up.
POSE[1]["trident"] = _aim_pose(1, (0.0, 1.0, -0.4))
POSE[2]["trident"] = _aim_pose(2, (0.0, 0.6, -1.0))


def arms_to(c, keys_r, keys_l, fore_r, fore_l):
    """Right (trident) and left (claw) arm keys; the left's values authored as for the right, mirrored."""
    c.rot("right_arm", K(*keys_r))
    c.rot("left_arm", K(*[(k[0], M(k[1], 1)) + tuple(k[2:]) for k in keys_l]))
    c.rot("right_forearm", K(*fore_r))
    c.rot("left_forearm", K(*fore_l))


# ------------------------------------------------------------------------------------------------ idles

def anim_idle_p(p):
    """Stand loops. Stage 1: calm and upright, the trident planted beside it, a slow breath, a slow look round, the
    tail swaying. Stage 2: tense, knees bent, the trident tilted forward, the claws working, faster breath. Stage 3:
    crouched forward, wide, the trident levelled like a spear, panting, the tail lashing."""
    name = ["idle", "idle_p2", "idle_p3"][p]
    Tl = [3.2, 2.4, 1.6][p]
    c = Clip(name, Tl, loop=True)
    b = POSE[p]
    w = lambda t, h=1, ph=0.0: math.sin(TAU * h * t / Tl + ph)
    w0 = lambda t, h=1, ph=0.0: w(t, h, ph) - math.sin(ph)          # 0 at t = 0
    bob = [0.35, 0.55, 0.85][p]
    sway = [0.0, 0.6, 0.5][p]

    def hip(t):
        return (b["hip"][0] + sway * w(t), b["hip"][1] - bob * (1 - math.cos(TAU * t / Tl)) / 2, b["hip"][2])

    def body(t):
        return (b["body"][0] + [0.5, 0.8, 1.2][p] * w(t), [0.0, 1.8, 1.4][p] * w0(t, 1, 0.5), -[0.0, 1.0, 0.9][p] * w(t))
    legs().apply(c, hip=hip, body_rot=body, feet=lambda t: stance(b["fx"], b["fz"]), knee_out=lambda t: b["knee"])
    ch = [(-1.5, 0.8), (-2.2, 1.4), (-3.0, 2.0)][p]
    c.f("chest", "rotation", lambda t: (b["chest"][0] + ch[0] * w(t), ch[1] * w(t), 0))
    c.f("chest", "position", lambda t: (0, [0.3, 0.45, 0.6][p] * w(t), 0))
    if p == 0:
        c.f("neck", "rotation", lambda t: (1.2 * w0(t, 1, 0.9), 5.0 * w(t), 0.8 * w(t, 2)))
    elif p == 1:
        c.f("neck", "rotation", lambda t: (b["neck"][0] + 1.8 * w(t, 2), 7.0 * w(t) + 1.5 * w(t, 3), 1.2 * w(t, 2)))
    else:
        c.f("neck", "rotation", lambda t: (b["neck"][0] + 2.4 * w(t, 2) + 0.8 * w(t, 7),
                                           6.0 * w(t) + 2.0 * w(t, 4) + 0.6 * w(t, 9), 1.4 * w(t, 2) + 0.5 * w(t, 6)))
    jaw = [(2.0, 1.5), (6, 2.0), (14, 5.0)][p]
    c.f("jaw", "rotation", lambda t: (jaw[0] + jaw[1] * w0(t, 1, -0.4) + (1.2 * w(t, 8) if p == 2 else 0), 0, 0))
    # the trident arm holds still against the breath; the claw arm sways and (stage 2, 3) works its claws
    c.f("right_arm", "rotation", lambda t: (b["rarm"][0] + [1.2, 1.8, 2.4][p] * w(t, 1, 0.0), 0,
                                            b["rarm"][2] + [0.8, 1.2, 1.6][p] * w(t)))
    c.f("right_forearm", "rotation", lambda t: (b["rfore"][0] - [1.0, 2.0, 3.0][p] * w(t), 0, 0))
    c.f("trident", "rotation", lambda t: (b["trident"][0] + [0.8, 1.6, 2.4][p] * w(t), b["trident"][1], b["trident"][2] + 0.6 * w(t, 2)))
    c.f("left_arm", "rotation", lambda t: M((b["larm"][0] + [2.0, 3.0, 4.0][p] * w0(t, 1, 0.6), 0,
                                             b["larm"][2] + [1.6, 2.0, 3.0][p] * w(t)), 1))
    c.f("left_forearm", "rotation", lambda t: (b["lfore"][0] - [2.5, 6.0, 7.0][p] * w0(t, [1, 2, 2][p], 0.6), 0, 0))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "position", lambda t, s=s: MP((0, b["armpos"][1] + [0.25, 0.5, 0.9][p] * w(t), 0), s))
    # the tail: a slow sway, the tip a beat behind; stage 3 lashes
    ta = [5.0, 7.0, 10.0][p]
    c.f("tail", "rotation", lambda t: (b["tail"][0] + 1.5 * w(t, 2), ta * w(t), 0))
    c.f("tail_tip", "rotation", lambda t: (b["tail_tip"][0] + 2.0 * w0(t, 2, -0.6), 1.5 * ta * w0(t, 1, -0.9), 0))
    shrug(c)
    return solved(c)


# ------------------------------------------------------------------------------------------------ walks

def anim_walk_p(p):
    """Walk loops, feet on IK paths: planted through the stance (sliding back at the boss's ground speed), lifted
    through the swing. The trident is carried upright beside it, its butt swinging a little; the claw arm swings; the
    tail swings against the hips. Stage 2: lower and heavier, the trident forward. Stage 3: crouched, the longest strides,
    the trident levelled."""
    name = ["walk", "walk_p2", "walk_p3"][p]
    Tl = WALK_PERIOD[p]
    duty = 0.62
    half = rk.stride(WALK_SPEED[p], STAGE_SIZE[p], duty, Tl)   # foot travel each side of the hip (model units)
    lift = [3.2, 3.0, 3.8][p]
    base = [-3.6, -4.8, -6.6][p]
    bobA = [1.8, 2.4, 2.2][p]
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

    def hip(t):
        sw = [0.9, 1.1, 1.3][p]
        return (-sw * math.sin(TAU * (ph(t) - 0.05)), base - bobA * strike(t), b["hip"][2])

    def body(t):
        return (b["body"][0] + 2 * strike(t), -[6, 7, 8][p] * math.sin(TAU * (ph(t) - 0.55)),
                [3.0, 3.5, 4.0][p] * math.sin(TAU * (ph(t) - 0.05)))
    legs().apply(c, hip=hip, body_rot=body, feet=feet, knee_out=lambda t: b["knee"] * 0.7)
    lean = [4, 9, 15][p]
    c.f("chest", "rotation", lambda t: (lean + 2.0 * strike(t), [7, 9, 10][p] * math.sin(TAU * (ph(t) - 0.55)),
                                        -2.0 * math.sin(TAU * (ph(t) - 0.05))))
    c.f("neck", "rotation", lambda t: (-[3, 8, 16][p] - 2.0 * strike(t), -4 * math.sin(TAU * (ph(t) - 0.55)),
                                       2.0 * math.sin(TAU * (ph(t) - 0.05))))
    c.f("jaw", "rotation", lambda t: ([2, 6, 14][p] + 2 * strike(t), 0, 0))
    # the trident arm: a short swing, the trident turned against it so it stays near upright (stage 3: levelled)
    rs = [8, 8, 6][p]
    c.f("right_arm", "rotation", lambda t: (b["rarm"][0] - rs * math.sin(TAU * (ph(t) - 0.05)), 0, b["rarm"][2] + 2))
    lift_r = [14, 8, 4][p]       # the forearm bent a little more, the trident turned back upright: the butt clears the ground
    c.f("right_forearm", "rotation", lambda t: (b["rfore"][0] - lift_r - 4 * max(0.0, -math.sin(TAU * (ph(t) - 0.15))), 0, 0))
    c.f("trident", "rotation", lambda t: (b["trident"][0] + lift_r + 0.8 * rs * math.sin(TAU * (ph(t) - 0.05)), b["trident"][1],
                                          b["trident"][2]))
    # the claw arm swings against the left leg
    swing = [20, 22, 22][p]
    c.f("left_arm", "rotation", lambda t: M((b["larm"][0] - swing * math.sin(TAU * (ph(t) + 0.5 - 0.05)), 0,
                                             b["larm"][2] + 2.5 + 2.0 * math.sin(TAU * (ph(t) + 0.5)) ** 2), 1))
    c.f("left_forearm", "rotation", lambda t: (b["lfore"][0] - 10 - 10 * max(0.0, -math.sin(TAU * (ph(t) + 0.5 - 0.15))), 0, 0))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "position", lambda t, s=s: MP((0, b["armpos"][1] - 0.4 * strike(t), 0), s))
    # the tail swings against the hips, the tip a beat later
    c.f("tail", "rotation", lambda t: (b["tail"][0] + 3 * math.sin(2 * TAU * ph(t)), -14 * math.sin(TAU * (ph(t) - 0.3)), 0))
    c.f("tail_tip", "rotation", lambda t: (b["tail_tip"][0] + 4 * math.sin(2 * TAU * ph(t) - 0.6),
                                           -20 * math.sin(TAU * (ph(t) - 0.45)), 0))
    shrug(c)
    return solved(c)


# ------------------------------------------------------------------------------------------------ attacks

def anim_trident_throw():
    """trident_throw 15+3+12 = 30: the left claw points at the target, the trident is drawn back over the shoulder
    (0-11), held (12-14), hurled at 15: it leaves the hand (the thrown trident flies from there), the arm follows
    through; a new trident forms from water in the hand (22-28)."""
    c = attack_clip("trident_throw", 15, 3, 12)
    hipT = T((0, (0, 0, 0)), (10, (0.8, -2.4, 1.4)), (14, (0.8, -2.6, 1.6)), (15, (-0.6, -3.4, -1.6), "snap"),
             (18, (-0.6, -3.6, -1.8), "out"), (30, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (10, (-4, 16, 0)), (14, (-5, 18, 0)), (15, (6, -14, 0), "snap"), (20, (5, -12, 0)),
              (30, (0, 0, 0)))

    def feet(t):
        k = t / 0.05
        lz = rk.step_arc(k, 2, 8, (0, 0, 0), (1.0, 0, -6.0), 3.0)
        if k > 21:
            lz = rk.step_arc(k, 21, 28, (1.0, 0, -6.0), (0, 0, 0), 2.4)
        return {"right": ((0, 0, 0), (0, 0, 0)), "left": (tuple(lz), (0, 0, 0))}
    legs().apply(c, hip=v3(hipT), body_rot=v3(bodyT), feet=feet, knee_out=lambda t: 5 * env(t, tk(4), tk(10), tk(20), tk(28)))
    c.rot("chest", K((0, (0, 0, 0)), (10, (-12, 22, -4)), (14, (-13, 24, -4)), (15, (16, -24, 2), "snap"),
                     (19, (14, -20, 2), "out"), (30, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 11, 12, 14, 15, 0.8, 21), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (10, (-4, -18, 0)), (14, (-4, -20, 0)), (15, (-10, 16, 0), "snap"), (22, (-8, 12, 0)),
                    (30, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (10, (6, 0, 0)), (14, (8, 0, 0)), (15, (28, 0, 0), "snap"), (22, (10, 0, 0)), (30, (0, 0, 0))))
    arms_to(c,
            [(0, (0, 0, 0)), (10, (-150, 0, 22)), (14, (-156, 0, 24)), (15, (-62, 0, 2), "snap"), (18, (-40, 0, -2), "out"),
             (30, (0, 0, 0))],
            [(0, (0, 0, 0)), (10, (-72, 0, -6)), (14, (-74, 0, -6)), (15, (24, 0, 18), "snap"), (20, (20, 0, 16)), (30, (0, 0, 0))],
            [(0, (0, 0, 0)), (10, (-42, 0, 0)), (14, (-46, 0, 0)), (15, (-4, 0, 0), "snap"), (30, (0, 0, 0))],
            [(0, (0, 0, 0)), (10, (-12, 0, 0)), (15, (-24, 0, 0)), (30, (0, 0, 0))])
    # The trident points forward and up over the shoulder while it is drawn back (a javelin), along the throw at the
    # release; it vanishes as it leaves the hand and forms again from water in the hand.
    back = euler.free(aim(c, 12, (0.15, 0.45, -1.0), (190, 0, 0)))
    trident_keys(c, (0, (0, 0, 0)), (8, 0.8 * back), (12, back), (14, back), (15, back), (20, back), (21, (0, 0, 0), "hold"),
                 (30, (0, 0, 0)))
    c.scl("trident", K((0, (1, 1, 1)), (14.6, (1, 1, 1)), (15, (0.01, 0.01, 0.01), "lin"), (21, (0.01, 0.01, 0.01)),
                       (27, (1.08, 1.08, 1.08), "out"), (30, (1, 1, 1))))
    return finish(c)


def anim_tidal_wave():
    """tidal_wave 16+13+12 = 41: crouches and gathers both arms low on its right, the torso wound round (0-12), holds
    (13-15), sweeps both arms across and up at 16 (the wave rolls out), pushes it on with open hands as the crest runs
    to its end (27), recovers."""
    c = attack_clip("tidal_wave", 16, 13, 12)
    end = beat("attack.tidal_wave", "crest_end", (27,))[0]
    hipT = T((0, (0, 0, 0)), (12, (1.2, -6.0, 1.2)), (15, (1.2, -6.2, 1.3)), (16, (-0.8, -1.6, -1.4), "snap"),
             (end, (-0.6, -2.2, -1.8)), (32, (0, -1.0, -0.6)), (41, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (12, (8, 20, 0)), (15, (8, 22, 0)), (16, (-3, -18, 0), "snap"), (end, (2, -12, 0)),
              (41, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -0.8 * sum(pulse(t, k, 2, 6) for k in (19, 23)), 0)), body_rot=v3(bodyT),
                 feet=feet_track((0, (0, 0, 0)), (4, (0, 0, 0)), (10, (2.2, 0, 0)), (34, (2.2, 0, 0)), (41, (0, 0, 0))),
                 knee_out=lambda t: 9 * env(t, tk(3), tk(12), tk(16), tk(24)))
    c.rot("chest", K((0, (0, 0, 0)), (12, (20, 30, 6)), (15, (21, 32, 6)), (16, (-6, -18, -4), "snap"), (20, (-4, -16, -4)),
                     (end, (4, -10, -2)), (41, (0, 0, 0))))
    c.rot("neck", K((0, (0, 0, 0)), (12, (-12, -18, 0)), (16, (-14, 14, 0), "snap"), (end, (-10, 10, 0)), (41, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (12, (8, 0, 0)), (16, (32, 0, 0), "snap"), (22, (22, 0, 0)), (end, (16, 0, 0)), (41, (0, 0, 0))))
    push = lambda t: sum(pulse(t, k, 2, 6) for k in (19, 23))
    arms_to(c,
            [(0, (0, 0, 0)), (12, (24, 0, 34)), (15, (26, 0, 36)), (16, (-80, 0, 8), "snap"), (20, (-78, 0, 8)),
             (end, (-70, 0, 8)), (41, (0, 0, 0))],
            [(0, (0, 0, 0)), (12, (-40, 0, -18)), (15, (-42, 0, -20)), (16, (-88, 0, 26), "snap"), (20, (-86, 0, 24)),
             (end, (-78, 0, 18)), (41, (0, 0, 0))],
            [(0, (0, 0, 0)), (12, (-30, 0, 0)), (16, (-12, 0, 0), "snap"), (end, (-16, 0, 0)), (41, (0, 0, 0))],
            [(0, (0, 0, 0)), (12, (-50, 0, 0)), (16, (-10, 0, 0), "snap"), (end, (-14, 0, 0)), (41, (0, 0, 0))])
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t: (-8 * push(t), 0, 0))
    # the trident trails low behind, then sweeps round with the arm, prongs leading forward
    trail = euler.free(aim(c, 12, (0.4, -0.5, 0.75), (40, 0, 0)))
    lead = euler.free(aim(c, 16, (0.3, 0.25, -1.0), (180, 0, 0)))
    trident_keys(c, (0, (0, 0, 0)), (12, trail), (15, trail), (16, lead, "snap"), (end, lead), (41, (0, 0, 0)))
    return finish(c)


def anim_whirlpool():
    """whirlpool 10+40+14 = 64: lifts the trident in both hands, prongs down (0-8), plunges it into the water before it
    at 10, then stirs: two slow circles of the shaft while the torso turns with them (10-49), a jolt at every sting of
    the eye (10, 20, 30, 40); pulls it out (50-54) and recovers."""
    c = attack_clip("whirlpool", 10, 40, 14)
    stings = beat("attack.whirlpool", "stings", (10, 20, 30, 40))
    end = beat("attack.whirlpool", "whirl_end", (49,))[0]
    chan = lambda t: env(t, tk(10), tk(14), tk(end - 3), tk(end + 1))
    om = lambda t: TAU * (t - tk(10)) / tk(20)                   # a circle every 20 ticks
    kick = lambda t: sum(pulse(t, k, 2, 5) for k in stings)
    hipT = T((0, (0, 0, 0)), (8, (0, -1.0, 0.6)), (10, (0, -5.6, -0.8), "snap"), (end, (0, -5.8, -0.8)), (55, (0, -2.0, 0)),
             (64, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -0.6 * kick(t), 0)),
                 body_rot=v3(lambda t: T((0, (0, 0, 0)), (8, (-3, 0, 0)), (10, (10, 0, 0), "snap"), (end, (10, 0, 0)),
                                         (64, (0, 0, 0)))(t) + np.array([0, 8 * math.sin(om(t) - 0.5) * chan(t), 0])),
                 feet=feet_track((0, (0, 0, 0)), (3, (0, 0, 0)), (8, (2.4, 0, 0)), (54, (2.4, 0, 0)), (62, (0, 0, 0))),
                 knee_out=lambda t: 8 * env(t, tk(4), tk(10), tk(50), tk(60)))
    c.rot("chest", K((0, (0, 0, 0)), (8, (-10, 0, 0)), (10, (22, 0, 0), "snap"), (end, (20, 0, 0)), (55, (6, 0, 0)), (64, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (3 * kick(t), 16 * math.sin(om(t)) * chan(t), 4 * math.cos(om(t)) * chan(t)))
    c.rot("neck", K((0, (0, 0, 0)), (8, (-8, 0, 0)), (10, (-14, 0, 0)), (end, (-14, 0, 0)), (64, (0, 0, 0))))
    c.f("neck", "rotation", lambda t: (0, -12 * math.sin(om(t)) * chan(t), 0))
    c.rot("jaw", K((0, (0, 0, 0)), (8, (6, 0, 0)), (10, (26, 0, 0), "snap"), (end, (20, 0, 0)), (64, (0, 0, 0))))
    c.f("jaw", "rotation", lambda t: (8 * kick(t), 0, 0))
    # both hands on the shaft, held out before it, circling
    arms_to(c,
            [(0, (0, 0, 0)), (8, (-118, 0, -6)), (10, (-56, 0, -8), "snap"), (end, (-56, 0, -8)), (55, (-30, 0, 0)), (64, (0, 0, 0))],
            [(0, (0, 0, 0)), (8, (-112, 0, -24)), (10, (-62, 0, -26), "snap"), (end, (-62, 0, -26)), (55, (-20, 0, 0)), (64, (0, 0, 0))],
            [(0, (0, 0, 0)), (8, (-30, 0, 0)), (10, (-34, 0, 0), "snap"), (end, (-34, 0, 0)), (64, (0, 0, 0))],
            [(0, (0, 0, 0)), (8, (-40, 0, 0)), (10, (-38, 0, 0), "snap"), (end, (-38, 0, 0)), (64, (0, 0, 0))])
    # both hands on the shaft circle the same way round (the left's values not mirrored)
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t: (18 * math.sin(om(t)) * chan(t), 0, 14 * math.cos(om(t)) * chan(t)))
    down = euler.free(aim(c, 10, (0.05, -1.0, -0.25), (150, 0, 0)))
    lift = euler.free(aim(c, 8, (0.0, -1.0, -0.4), (150, 0, 0)))
    trident_keys(c, (0, (0, 0, 0)), (6, 0.8 * lift), (8, lift), (10, down, "snap"), (end, down), (54, lift), (64, (0, 0, 0)))
    return finish(c)


def anim_riptide_lunge():
    """riptide_lunge 12+7+16 = 35: crouches back, the trident levelled at the hip in both hands, the left foot forward
    (0-9), coiled (10-11), launches at 12: leaning far forward, the trident thrust straight out, the back leg trailing,
    while the titan spears forward (12-17, the entity slides); plants and brakes (18-22), recovers."""
    c = attack_clip("riptide_lunge", 12, 7, 16)
    end = beat("attack.riptide_lunge", "lunge_end", (17,))[0]
    hipT = T((0, (0, 0, 0)), (9, (0, -5.4, 2.4)), (11, (0, -5.8, 2.6)), (12, (0, -6.4, -2.4), "snap"), (end, (0, -6.6, -2.6)),
             (21, (0, -4.0, -0.6), "out"), (35, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (9, (2, 8, 0)), (11, (2, 9, 0)), (12, (22, -4, 0), "snap"), (end, (24, -4, 0)), (21, (8, 0, 0), "out"),
              (35, (0, 0, 0)))

    def feet(t):
        k = t / 0.05
        lz = rk.step_arc(k, 1, 7, (0, 0, 0), (1.2, 0, -8.0), 3.0)
        r = rk.step_arc(k, 11, 13, (0, 0, 0), (-1.0, 2.0, 7.0), 2.0)        # the back leg trails off the ground
        if k > end:
            r = rk.step_arc(k, end, 21, (-1.0, 2.0, 7.0), (-0.6, 0, 3.0), 2.0)
        if k > 26:
            r = rk.step_arc(k, 26, 33, (-0.6, 0, 3.0), (0, 0, 0), 2.0)
            lz = rk.step_arc(k, 27, 34, (1.2, 0, -8.0), (0, 0, 0), 2.4)
        pitch = 24 * env(t, tk(11), tk(13), tk(end), tk(21))
        return {"right": (tuple(r), (pitch, 0, 0)), "left": (tuple(lz), (0, 0, 0))}
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 12, 13, end, end + 2, 0.3, 17), 0)), body_rot=v3(bodyT), feet=feet,
                 knee_out=lambda t: 6 * env(t, tk(2), tk(9), tk(21), tk(30)))
    c.rot("chest", K((0, (0, 0, 0)), (9, (6, 12, 0)), (11, (7, 13, 0)), (12, (10, -6, 0), "snap"), (end, (11, -6, 0)),
                     (22, (4, 0, 0)), (35, (0, 0, 0))))
    c.rot("neck", K((0, (0, 0, 0)), (9, (-14, -10, 0)), (12, (-30, 4, 0), "snap"), (end, (-32, 4, 0)), (22, (-10, 0, 0)),
                    (35, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (9, (6, 0, 0)), (12, (30, 0, 0), "snap"), (end, (28, 0, 0)), (24, (8, 0, 0)), (35, (0, 0, 0))))
    arms_to(c,
            [(0, (0, 0, 0)), (9, (-30, 0, 10)), (11, (-32, 0, 10)), (12, (-96, 0, -4), "snap"), (end, (-98, 0, -4)),
             (22, (-40, 0, 2)), (35, (0, 0, 0))],
            [(0, (0, 0, 0)), (9, (-44, 0, -22)), (11, (-46, 0, -22)), (12, (-86, 0, -22), "snap"), (end, (-88, 0, -22)),
             (22, (-30, 0, 0)), (35, (0, 0, 0))],
            [(0, (0, 0, 0)), (9, (-60, 0, 0)), (11, (-62, 0, 0)), (12, (-6, 0, 0), "snap"), (end, (-6, 0, 0)), (22, (-30, 0, 0)),
             (35, (0, 0, 0))],
            [(0, (0, 0, 0)), (9, (-58, 0, 0)), (12, (-30, 0, 0), "snap"), (end, (-30, 0, 0)), (22, (-20, 0, 0)), (35, (0, 0, 0))])
    level = euler.free(aim(c, 10, (0.0, 0.05, -1.0), (100, 0, 0)))
    thrust = euler.free(aim(c, 13, (0.0, -0.05, -1.0), (180, 0, 0)))
    trident_keys(c, (0, (0, 0, 0)), (7, level), (11, level), (12, thrust, "snap"), (end, thrust), (24, (40, 0, 0)), (35, (0, 0, 0)))
    return finish(c)


def anim_trident_volley():
    """trident_volley 15+7+12 = 34 (anti-air): drops low, the trident drawn down and back, looking up at the flier
    (0-12), holds (13-14), thrusts it up at the sky at 15 (the spears of water leave from its point), holds it there
    while they fly (to the arrival at 20), recovers."""
    c = attack_clip("trident_volley", 15, 7, 12)
    arrive = beat("attack.trident_volley", "arrive", (20,))[0]
    hipT = T((0, (0, 0, 0)), (12, (0, -6.0, 1.4)), (14, (0, -6.2, 1.5)), (15, (0, -0.8, -0.6), "snap"), (arrive, (0, -1.0, -0.6)),
             (34, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (12, (6, 10, 0)), (15, (-6, -4, 0), "snap"), (arrive, (-5, -4, 0)), (34, (0, 0, 0)))
    legs().apply(c, hip=v3(hipT), body_rot=v3(bodyT),
                 feet=feet_track((0, (0, 0, 0)), (3, (0, 0, 0)), (9, (2.0, 0, 0)), (26, (2.0, 0, 0)), (33, (0, 0, 0))),
                 knee_out=lambda t: 9 * env(t, tk(3), tk(12), tk(15), tk(22)))
    c.rot("chest", K((0, (0, 0, 0)), (12, (10, 14, 0)), (15, (-22, -6, 0), "snap"), (arrive, (-20, -6, 0)), (34, (0, 0, 0))))
    c.rot("neck", K((0, (0, 0, 0)), (12, (-26, -6, 0)), (15, (-24, 4, 0)), (arrive, (-22, 4, 0)), (34, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (12, (10, 0, 0)), (15, (30, 0, 0), "snap"), (arrive + 2, (16, 0, 0)), (34, (0, 0, 0))))
    arms_to(c,
            [(0, (0, 0, 0)), (12, (34, 0, 26)), (14, (36, 0, 26)), (15, (-150, 0, 6), "snap"), (arrive, (-152, 0, 6)),
             (26, (-90, 0, 4)), (34, (0, 0, 0))],
            [(0, (0, 0, 0)), (12, (-34, 0, -10)), (15, (-130, 0, 30), "snap"), (arrive, (-128, 0, 30)), (26, (-60, 0, 10)),
             (34, (0, 0, 0))],
            [(0, (0, 0, 0)), (12, (-30, 0, 0)), (15, (-8, 0, 0), "snap"), (arrive, (-8, 0, 0)), (34, (0, 0, 0))],
            [(0, (0, 0, 0)), (12, (-40, 0, 0)), (15, (-14, 0, 0), "snap"), (arrive, (-14, 0, 0)), (34, (0, 0, 0))])
    c.f("right_arm", "rotation", lambda t: (-4 * pulse(t, arrive, 1, 4), 0, 0))
    up = euler.free(aim(c, 15, (0.0, 1.0, -0.35), (180, 0, 0)))
    low = euler.free(aim(c, 12, (0.1, -0.35, -1.0), (60, 0, 0)))
    trident_keys(c, (0, (0, 0, 0)), (12, low), (14, low), (15, up, "snap"), (arrive, up), (26, (60, 0, 0)), (34, (0, 0, 0)))
    return finish(c)


def anim_water_jet():
    """water_jet 12+24+12 = 48 (from stage 2): turns the trident to point ahead and braces it with the left hand on the
    shaft, the right foot back (0-10), fires at 12 with a jolt of recoil, holds the line steady through the spray (it is
    fixed as it starts), a kick at every hit (12, 22, 32), lowers it (36-48)."""
    c = attack_clip("water_jet", 12, 24, 12, ends=(8, 38))
    hits = beat("attack.water_jet", "hits", (12, 22, 32))
    end = beat("attack.water_jet", "jet_end", (35,))[0]
    kick = lambda t: sum(pulse(t, k, 1, 5) for k in hits)
    hipT = T((0, (0, 0, 0)), (8, (0, -3.0, 0.6)), (11, (0, -3.2, 0.8)), (12, (0, -4.0, 1.8), "snap"), (end, (0, -4.0, 1.6)),
             (48, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, 0, 0.8 * kick(t)) + (0, tremor(t, 12, 14, end - 2, end, 0.25, 15), 0)),
                 body_rot=v3(T((0, (0, 0, 0)), (8, (2, 10, 0)), (12, (-2, 8, 0), "snap"), (end, (-1, 8, 0)), (48, (0, 0, 0)))),
                 feet=feet_track((0, (0, 0, 0)), (2, (0, 0, 0)), (8, (1.2, 6.0, -2.0)), (40, (1.2, 6.0, -2.0)), (47, (0, 0, 0))),
                 knee_out=lambda t: 6 * env(t, tk(3), tk(9), tk(38), tk(46)))
    c.rot("chest", K((0, (0, 0, 0)), (8, (4, 14, 0)), (11, (5, 14, 0)), (12, (-4, 12, 0), "snap"), (end, (-3, 12, 0)), (48, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (-3 * kick(t) + tremor(t, 12, 14, end - 2, end, 0.8, 15), tremor(t, 12, 14, end - 2, end, 0.6, 11, 2), 0))
    c.rot("neck", K((0, (0, 0, 0)), (8, (-6, -12, 0)), (12, (-8, -12, 0)), (end, (-8, -12, 0)), (48, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (8, (6, 0, 0)), (12, (24, 0, 0), "snap"), (end, (20, 0, 0)), (40, (6, 0, 0)), (48, (0, 0, 0))))
    c.rot("right_arm", K((0, (0, 0, 0)), (8, (-82, 0, -8)), (11, (-84, 0, -8)), (12, (-80, 0, -8), "snap"), (end, (-80, 0, -8)),
                         (48, (0, 0, 0))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (8, (-6, 0, 0)), (end, (-6, 0, 0)), (48, (0, 0, 0))))
    c.f("right_arm", "rotation", lambda t: (6 * kick(t) + tremor(t, 12, 14, end - 2, end, 1.0, 19, 4), 0, 0))
    ahead = euler.free(aim(c, 12, (0.0, -0.05, -1.0), (180, 0, 0)))
    trident_keys(c, (0, (0, 0, 0)), (8, ahead), (end, ahead), (40, ahead), (48, (0, 0, 0)))
    # the claw held up under the shaft before its chest, steadying the aim
    c.rot("left_arm", K((0, (0, 0, 0)), (8, M((-62, 0, -26), 1)), (12, M((-64, 0, -28), 1)), (end, M((-64, 0, -28), 1)),
                        (40, M((-50, 0, -20), 1)), (48, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (8, (-56, 0, 0)), (12, (-58, 0, 0)), (end, (-58, 0, 0)), (40, (-40, 0, 0)), (48, (0, 0, 0))))
    return finish(c)


def anim_bubble_prison():
    """bubble_prison 14+4+16 = 34 (from stage 2): reaches out with the left claw toward its victim, fingers spread, the
    trident drawn back (0-10), the claw trembling as it gathers the water (11-13), closes it into a fist with a twist at
    14 (the bubble closes round the victim), holds, recovers."""
    c = attack_clip("bubble_prison", 14, 4, 16, ends=(8, 22))
    hipT = T((0, (0, 0, 0)), (10, (0, -2.2, 0.6)), (13, (0, -2.4, 0.6)), (14, (0, -3.4, -0.8), "snap"), (18, (0, -3.4, -0.8)),
             (34, (0, 0, 0)))
    legs().apply(c, hip=v3(hipT), body_rot=v3(T((0, (0, 0, 0)), (10, (2, -6, 0)), (14, (6, -8, 0), "snap"), (18, (6, -8, 0)),
                                               (34, (0, 0, 0)))),
                 feet=feet_track((0, (0, 0, 0)), (2, (0, 0, 0)), (8, (0.8, 3.0, -4.0)), (24, (0.8, 3.0, -4.0)), (32, (0, 0, 0))),
                 knee_out=lambda t: 5 * env(t, tk(3), tk(10), tk(20), tk(30)))
    c.rot("chest", K((0, (0, 0, 0)), (10, (2, -8, 0)), (13, (3, -9, 0)), (14, (10, -10, 0), "snap"), (18, (10, -10, 0)), (34, (0, 0, 0))))
    c.rot("neck", K((0, (0, 0, 0)), (10, (-8, 10, 0)), (14, (-12, 12, 0)), (18, (-12, 12, 0)), (34, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (10, (10, 0, 0)), (14, (26, 0, 0), "snap"), (20, (14, 0, 0)), (34, (0, 0, 0))))
    arms_to(c,
            [(0, (0, 0, 0)), (10, (14, 0, 18)), (14, (20, 0, 20)), (18, (18, 0, 20)), (34, (0, 0, 0))],
            [(0, (0, 0, 0)), (10, (-96, 0, -8)), (13, (-98, 0, -8)), (14, (-86, 0, -14), "snap"), (18, (-86, 0, -14)), (34, (0, 0, 0))],
            [(0, (0, 0, 0)), (10, (-30, 0, 0)), (34, (0, 0, 0))],
            [(0, (0, 0, 0)), (10, (-4, 0, 0)), (13, (-4, 0, 0)), (14, (-40, 0, 0), "snap"), (18, (-40, 0, 0)), (34, (0, 0, 0))])
    c.f("left_arm", "rotation", lambda t: M((tremor(t, 9, 11, 13, 14, 1.6, 23), 0, tremor(t, 9, 11, 13, 14, 1.2, 19, 3)), 1))
    c.f("left_forearm", "rotation", lambda t: (0, -28 * env(t, tk(12), tk(14), tk(18), tk(26)), 0))   # the twist as it closes
    c.rot("trident", K((0, (0, 0, 0)), (10, (-16, 0, 0)), (18, (-16, 0, 0)), (34, (0, 0, 0))))
    return finish(c)


def anim_rising_tide():
    """rising_tide 16+6+18 = 40 (from stage 2): raises the trident high in both hands, arching back, looking up (0-12),
    holds (13-15), drives its butt down into the ground before it at 16, the claw flung out (the tide rises; TideTitan
    throws its splash up at the butt), presses it down again as the second layer rises (22), lifts it and recovers."""
    c = attack_clip("rising_tide", 16, 6, 18, ends=(10, 30))
    second = beat("attack.rising_tide", "second_layer", (22,))[0]
    press = lambda t: pulse(t, second, 2, 6)
    hipT = T((0, (0, 0, 0)), (12, (0, 0.4, 1.0)), (15, (0, 0.4, 1.1)), (16, (0, -6.0, -1.0), "in3"), (18, (0, -6.6, -1.2), "out"),
             (26, (0, -5.8, -1.0)), (40, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (12, (-6, 0, 0)), (15, (-7, 0, 0)), (16, (10, 0, 0), "in3"), (26, (9, 0, 0)), (40, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -1.0 * press(t) + tremor(t, 16, 17, 18, 22, 0.4, 23), 0)), body_rot=v3(bodyT),
                 feet=feet_track((0, (0, 0, 0)), (2, (0, 0, 0)), (8, (1.6, 0, 0)), (30, (1.6, 0, 0)), (38, (0, 0, 0))),
                 knee_out=lambda t: 8 * env(t, tk(12), tk(16), tk(26), tk(36)))
    c.rot("chest", K((0, (0, 0, 0)), (12, (-16, 0, 0)), (15, (-17, 0, 0)), (16, (16, 0, 0), "in3"), (18, (18, 0, 0), "out"),
                     (26, (16, 0, 0)), (40, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (4 * press(t) + tremor(t, 16, 16.5, 18, 22, 1.4, 24), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (12, (-22, 0, 0)), (16, (-20, 0, 0), "in3"), (26, (-18, 0, 0)), (40, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (12, (20, 0, 0)), (16, (36, 0, 0), "in3"), (24, (24, 0, 0)), (40, (0, 0, 0))))
    # overhead in both hands, prongs to the sky, then the butt onto TRIDENT_BUTT at the impact (the right hand and the
    # trident's turn, solved)
    raised = ((-150, 0, 4), (-24, 0, 0))
    up = euler.free(aim(c, 12, (0.0, 1.0, 0.05), (175, 0, 0), arm=raised))
    hit, trot = strike(c, 16, TRIDENT_BUTT)
    trot = euler.free(trot)
    c.rot("right_arm", K((0, (0, 0, 0)), (12, raised[0]), (15, (-154, 0, 4)), (16, tuple(hit.arm), "in3"), (26, tuple(hit.arm)),
                         (40, (0, 0, 0))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (12, raised[1]), (15, (-26, 0, 0)), (16, tuple(hit.fore), "in3"),
                             (26, tuple(hit.fore)), (40, (0, 0, 0))))
    trident_keys(c, (0, (0, 0, 0)), (12, up), (15, up), (16, trot, "in3"), (26, trot), (40, (0, 0, 0)))
    c.rot("left_arm", K((0, (0, 0, 0)), (12, M((-140, 0, -14), 1)), (15, M((-144, 0, -14), 1)), (16, M((14, 0, 48), 1), "in3"),
                        (26, M((12, 0, 46), 1)), (40, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (12, (-40, 0, 0)), (16, (-30, 0, 0), "in3"), (26, (-30, 0, 0)), (40, (0, 0, 0))))
    return finish(c)


def anim_tsunami():
    """tsunami (ultimate) 16+49+14 = 79 (stage 3): sinks into its deepest crouch, both arms swept down and back, the
    trident trailing (0-12), trembling (13-15), heaves both arms up and over at 16 (the wall of water rises and rolls),
    then drives it on with both arms out before it, pushing in heavy surges as it rolls to its end (63); lets go
    (64-79)."""
    c = attack_clip("tsunami", 16, 49, 14, ends=(10, 66))
    end = beat("attack.tsunami", "wave_end", (63,))[0]
    surges = (26, 38, 50)
    push = lambda t: sum(pulse(t, k, 3, 7) for k in surges)
    chan = lambda t: env(t, tk(16), tk(20), tk(end - 4), tk(end))
    hipT = T((0, (0, 0, 0)), (12, (0, -9.6, 1.6)), (15, (0, -9.8, 1.7)), (16, (0, -1.4, -1.2), "snap"), (20, (0, -2.6, -1.8), "out"),
             (end, (0, -3.2, -2.0)), (79, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (12, (16, 0, 0)), (15, (17, 0, 0)), (16, (-6, 0, 0), "snap"), (20, (4, 0, 0)), (end, (6, 0, 0)), (79, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -1.2 * push(t) + tremor(t, 4, 12, 14, 16, 0.5, 21), -0.8 * push(t))),
                 body_rot=v3(lambda t: bodyT(t) + np.array([4 * push(t), 0, 0])),
                 feet=feet_track((0, (0, 0, 0)), (3, (0, 0, 0)), (10, (1.0, 3.0, -5.0)), (68, (1.0, 3.0, -5.0)), (77, (0, 0, 0))),
                 knee_out=lambda t: 12 * env(t, tk(4), tk(12), tk(18), tk(26)) + 4 * chan(t))
    c.rot("chest", K((0, (0, 0, 0)), (12, (30, 0, 0)), (15, (31, 0, 0)), (16, (-22, 0, 0), "snap"), (22, (-6, 0, 0)), (end, (2, 0, 0)),
                     (79, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (6 * push(t) + tremor(t, 4, 12, 14, 16, 1.8, 21) + tremor(t, 16, 18, end - 3, end, 0.6, 15, 2),
                                        tremor(t, 4, 12, 14, 16, 1.0, 19, 5), 0))
    c.rot("neck", K((0, (0, 0, 0)), (12, (-10, 0, 0)), (16, (-30, 0, 0), "snap"), (22, (-20, 0, 0)), (end, (-18, 0, 0)), (79, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (12, (10, 0, 0)), (16, (42, 0, 0), "snap"), (30, (30, 0, 0)), (end, (26, 0, 0)), (79, (0, 0, 0))))
    c.f("jaw", "rotation", lambda t: (6 * push(t), 0, 0))
    sym(c, "{}_arm", (0, (0, 0, 0)), (12, (46, 0, 30)), (15, (48, 0, 30)), (16, (-164, 0, -12), "snap"), (22, (-118, 0, 2)),
        (end, (-100, 0, 6)), (79, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (12, (-20, 0, 0)), (16, (-10, 0, 0), "snap"), (22, (-18, 0, 0)), (end, (-14, 0, 0)), (79, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((-10 * push(t) + tremor(t, 4, 12, 14, 16, 1.6, 23, s), 0, 0), s))
    c.rot("trident", K((0, (0, 0, 0)), (12, (-40, 0, 0)), (16, (150, 0, 0), "snap"), (22, (176, 0, 0)), (end, (178, 0, 0)), (79, (0, 0, 0))))
    return finish(c)


def anim_undertow():
    """undertow 16+44+16 = 76 (stage 3): plants the trident before it and reaches out with the left claw (0-12), grips
    the water and hauls at 16: leaning back, the claw dragged in toward it in heavy pulls as everything is drawn in
    (16-55), then slams the claw down at 56 (the water crashes round it), recovers."""
    c = attack_clip("undertow", 16, 44, 16, ends=(10, 66))
    crash = beat("attack.undertow", "crash", (56,))[0]
    pulls = (16, 26, 36, 46)
    haul = lambda t: sum(pulse(t, k, 3, 7) for k in pulls)
    chan = lambda t: env(t, tk(16), tk(20), tk(crash - 4), tk(crash - 1))
    hipT = T((0, (0, 0, 0)), (12, (0, -3.4, -0.6)), (16, (0, -5.2, 2.0), "snap"), (crash - 3, (0, -4.0, 1.8)), (crash, (0, -8.4, -1.8), "in3"),
             (crash + 2, (0, -9.0, -2.0), "out"), (66, (0, -5.0, -0.8)), (76, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (12, (6, -6, 0)), (16, (-8, 8, 0), "snap"), (crash - 3, (-6, 10, 0)), (crash, (14, -10, 0), "in3"),
              (66, (10, -6, 0)), (76, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -0.8 * haul(t) * chan(t), 1.0 * haul(t) * chan(t))
                           + (0, tremor(t, crash, crash + 1, crash + 2, crash + 6, 0.6, 23), 0)),
                 body_rot=v3(lambda t: bodyT(t) + np.array([-3 * haul(t) * chan(t), 0, 0])),
                 feet=feet_track((0, (0, 0, 0)), (3, (0, 0, 0)), (10, (1.2, 4.0, -5.0)), (68, (1.2, 4.0, -5.0)), (75, (0, 0, 0))),
                 knee_out=lambda t: 8 * env(t, tk(4), tk(12), tk(62), tk(72)) + 6 * env(t, tk(crash - 2), tk(crash), tk(crash + 4), tk(66)))
    c.rot("chest", K((0, (0, 0, 0)), (12, (12, -10, 0)), (16, (-10, 14, 0), "snap"), (crash - 3, (-8, 16, 0)),
                     (crash, (26, -16, 0), "in3"), (crash + 2, (28, -16, 0), "out"), (66, (20, -10, 0)), (76, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (-4 * haul(t) * chan(t) + tremor(t, crash, crash + 0.5, crash + 2, crash + 6, 1.8, 24), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (12, (-10, 6, 0)), (16, (-14, -10, 0)), (crash - 3, (-14, -12, 0)), (crash, (-26, 10, 0), "in3"),
                    (66, (-20, 6, 0)), (76, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (12, (10, 0, 0)), (16, (28, 0, 0), "snap"), (crash - 3, (20, 0, 0)), (crash, (40, 0, 0), "in3"),
                   (crash + 8, (22, 0, 0)), (76, (0, 0, 0))))
    # the trident's butt planted before it, held in the right hand through the haul (solved where it plants and before
    # the crash); up again for the crash
    plant = (-18.0, 0.0, -11.0)
    p0, r0 = strike(c, 16, plant, up=(0.05, 1.0, 0.2), strict=1.5)
    p1, r1 = strike(c, crash - 3, plant, guess=tuple(p0.arm) + (p0.fore[0],), up=(0.05, 1.0, 0.2), strict=1.5)
    c.rot("right_forearm", K((0, (0, 0, 0)), (12, (-30, 0, 0)), (16, tuple(p0.fore)), (crash - 3, tuple(p1.fore)), (crash, (-30, 0, 0)),
                             (76, (0, 0, 0))))
    arms_to(c,
            [(0, (0, 0, 0)), (12, (-40, 0, 4)), (16, tuple(p0.arm)), (crash - 3, tuple(p1.arm)), (crash, (-60, 0, 14), "in3"),
             (66, (-40, 0, 10)), (76, (0, 0, 0))],
            [(0, (0, 0, 0)), (12, (-100, 0, -10)), (16, (-70, 0, 6), "snap"), (crash - 6, (-64, 0, 10)), (crash - 3, (-150, 0, 14)),
             (crash, (-40, 0, 10), "in3"), (crash + 2, (-36, 0, 10), "out"), (66, (-30, 0, 10)), (76, (0, 0, 0))],
            [(0, (0, 0, 0)), (16, (0, 0, 0)), (76, (0, 0, 0))],
            [(0, (0, 0, 0)), (12, (-10, 0, 0)), (16, (-70, 0, 0), "snap"), (crash - 3, (-60, 0, 0)), (crash, (-30, 0, 0), "in3"),
             (76, (0, 0, 0))])
    c.f("left_arm", "rotation", lambda t: M((14 * haul(t) * chan(t), 0, 0), 1))
    c.f("left_forearm", "rotation", lambda t: (-16 * haul(t) * chan(t), 0, 0))
    trident_keys(c, (0, (0, 0, 0)), (12, euler.free(r0)), (crash - 3, euler.free(r1)), (crash, (40, 0, 0), "in3"), (66, (30, 0, 0)),
                 (76, (0, 0, 0)))
    return finish(c)


# ------------------------------------------------------------------------------------------------ scenes

def anim_stagger():
    """stagger (50): rocked back a step (0-4), slumps forward over its trident, the butt planted before it, the left
    hand on its knee, head hanging, heaving (4-38), shakes it off and pushes back up (38-50)."""
    assert TIMINGS.scene("stagger") == 50, "stagger: authored for 50 ticks"
    c = Clip("stagger", tk(TIMINGS.scene("stagger")))
    hipT = T((0, (0, 0, 0)), (4, (0, -0.6, 2.2), "out"), (12, (0.4, -8.4, 0.4)), (38, (0.4, -8.0, 0.4)), (48, (0, -0.4, 0)),
             (50, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (4, (-6, 0, 0), "out"), (12, (12, 6, 2)), (38, (12, 6, 2)), (48, (1, 0, 0)), (50, (0, 0, 0)))
    breathe = lambda t: math.sin(TAU * (t - tk(12)) / 0.8) * env(t, tk(12), tk(16), tk(34), tk(40))

    def feet(t):
        k = t / 0.05
        lz = rk.step_arc(k, 0, 6, (0, 0, 0), (0.6, 0, 7.0), 3.0)
        if k > 39:
            lz = rk.step_arc(k, 39, 47, (0.6, 0, 7.0), (0, 0, 0), 2.6)
        return {"right": ((-0.6, 0, -2.0 * env(t, 0, tk(8), tk(40), tk(48))), (0, 0, 0)), "left": (tuple(lz), (0, 0, 0))}
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -0.7 * breathe(t), 0)), body_rot=v3(bodyT), feet=feet,
                 knee_out=lambda t: 6 * env(t, tk(4), tk(12), tk(38), tk(48)))
    c.rot("chest", K((0, (0, 0, 0)), (4, (-16, -6, 0), "out"), (12, (28, 6, -4)), (38, (26, 6, -4)), (48, (2, 0, 0)),
                     (50, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (-4 * breathe(t), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (4, (-20, 0, 0), "out"), (12, (16, 0, -6)), (38, (14, 0, -6)), (42, (-4, 0, 0)),
                    (50, (0, 0, 0))))
    c.rot("head", K((0, (0, 0, 0)), (4, (-6, 0, 0), "out"), (12, (8, 0, 0)), (38, (6, 0, 0)), (44, (0, 0, 0)), (50, (0, 0, 0))))
    c.f("neck", "rotation", lambda t: (2 * breathe(t), 7 * math.sin(TAU * (t - tk(20)) / 1.1) * env(t, tk(20), tk(26), tk(34), tk(40)), 0))
    c.rot("jaw", K((0, (0, 0, 0)), (4, (30, 0, 0), "out"), (12, (16, 0, 0)), (38, (14, 0, 0)), (50, (0, 0, 0))))
    c.f("jaw", "rotation", lambda t: (6 * (0.5 + 0.5 * breathe(t)) * env(t, tk(12), tk(16), tk(34), tk(40)), 0, 0))
    # the trident's butt planted before it through the slump, its top leaning back toward it (solved where it slumps
    # and where it rises again)
    plant = (-21.0, 0.0, -24.0)
    lean, lrot = strike(c, 12, plant, up=(0.05, 1.0, 0.3), strict=1.0)
    rise, rrot = strike(c, 38, plant, guess=tuple(lean.arm) + (lean.fore[0],), up=(0.05, 1.0, 0.3), strict=1.0)
    trident_keys(c, (0, (0, 0, 0)), (4, (-10, 0, 0), "out"), (12, euler.free(lrot)), (38, euler.free(rrot)), (48, (4, 0, 0)),
                 (50, (0, 0, 0)))
    c.rot("right_arm", K((0, (0, 0, 0)), (4, (24, 0, 30), "out"), (12, tuple(lean.arm)), (38, tuple(rise.arm)), (48, (-4, 0, 0)),
                         (50, (0, 0, 0))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (4, (-14, 0, 0)), (12, tuple(lean.fore)), (38, tuple(rise.fore)), (50, (0, 0, 0))))
    c.f("right_arm", "rotation", lambda t: (2 * breathe(t), 0, 0))
    # the left hand on its knee
    c.rot("left_arm", K((0, (0, 0, 0)), (4, M((30, 0, 44), 1), "out"), (12, M((-30, 0, 4), 1)), (38, M((-28, 0, 4), 1)),
                        (48, M((-4, 0, 0), 1)), (50, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (4, (-20, 0, 0)), (12, (-40, 0, 0)), (38, (-40, 0, 0)), (50, (0, 0, 0))))
    return finish(c)


def _transition(name, frm, to, surge, two_hands, roar):
    """phase2 / phase3 (70 ticks): from stage ``frm``'s posture into stage ``to``'s. Jolted, it raises the trident high
    (3-10) and drives its butt into the ground on ``surge`` (TideTitan's tide surges up there, the clip's beat), holds
    the strike shaking, then roars (``roar``: its keys), and settles into the new stance by 60; the new parts grow out
    over its first second (the renderer), the clip sells it."""
    assert TIMINGS.scene("transition", "cinematic") == 70, f"{name}: authored for a 70-tick stage change"
    c = Clip(name, tk(TIMINGS.scene("transition", "cinematic")))
    a, b = POSE[frm], POSE[to]
    S = surge
    trem = lambda t: tremor(t, S, S + 1, S + 4, S + 10, 1.0, 20) + 0.6 * tremor(t, 22, 26, 42, 48, 1.0, 18)
    hipT = T((0, a["hip"]), (3, (0, a["hip"][1] - 1.0, 1.4), "out"), (S - 4, (0, 0.6, 1.2)), (S - 1, (0, 0.6, 1.2)),
             (S, (0, -6.4, -1.0), "in3"), (S + 2, (0, -7.0, -1.2), "out"), (S + 8, (0, -6.0, -1.0)), *roar["hip"],
             (60, b["hip"]), (70, b["hip"]))
    bodyT = T((0, a["body"]), (3, (-6, 0, 0), "out"), (S - 4, (-6, 0, 0)), (S - 1, (-7, 0, 0)), (S, (12, 0, 0), "in3"),
              (S + 8, (10, 0, 0)), *roar["body"], (60, b["body"]), (70, b["body"]))
    feet = feet_track((0, (a["fx"],) + tuple(a["fz"])), (4, (a["fx"],) + tuple(a["fz"])),
                      (10, (b["fx"],) + tuple(b["fz"])), (70, (b["fx"],) + tuple(b["fz"])))

    def feet_fn(t):
        f = feet(t)
        k = t / 0.05
        for nm, o in (("right", 4), ("left", 6)):
            y = 2.4 * math.sin(math.pi * min(1, max(0, (k - o) / 5))) if a["fx"] != b["fx"] else 0.0
            p0 = f[nm][0]
            f[nm] = ((p0[0], y, p0[2]), (0, 0, 0))
        return f
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, 0.4 * trem(t), 0)), body_rot=v3(bodyT), feet=feet_fn,
                 knee_out=lambda t: float(T((0, (a["knee"], 0, 0)), (S - 4, (4, 0, 0)), (S, (10, 0, 0)), (S + 8, (10, 0, 0)),
                                            (44, (b["knee"] + 2, 0, 0)), (60, (b["knee"], 0, 0)), (70, (b["knee"], 0, 0)))(t)[0]))
    for bone, up, down in (("chest", (-18, 0, 0), (20, 0, 0)), ("neck", (-24, 0, 0), (-14, 0, 0)), ("jaw", (24, 0, 0), (38, 0, 0))):
        c.rot(bone, K((0, a[bone]), (3, up, "out"), (S - 4, up), (S - 1, up), (S, down, "in3"), (S + 8, down),
                      *roar[bone], (60, b[bone]), (70, b[bone])))
    c.f("chest", "rotation", lambda t: (trem(t) * 1.4, shake(t, 16, 0.8, 3) * env(t, tk(S), tk(S + 1), tk(42), tk(48)), 0))
    c.f("neck", "rotation", lambda t: (shake(t, 21, 1.2, 5) * env(t, tk(22), tk(26), tk(42), tk(48)), 0,
                                       shake(t, 17, 0.9, 1) * env(t, tk(22), tk(26), tk(42), tk(48))))
    for bone in ("tail", "tail_tip"):
        c.rot(bone, K((0, a[bone]), (S, (a[bone][0] + 16, 0, 0), "in3"), (S + 10, (a[bone][0] + 10, 0, 0)), (60, b[bone]), (70, b[bone])))
    # the trident: up over its head (the right hand, the left too with two_hands), the butt struck onto TRIDENT_BUTT at
    # the surge (solved), up again as it roars
    raised = ((-152, 0, 6), (-24, 0, 0))
    up = euler.free(aim(c, S - 4, (0.0, 1.0, 0.05), (175, 0, 0), arm=raised))
    hit, trot = strike(c, S, TRIDENT_BUTT)
    trot = euler.free(trot)
    rk_ = {k[0]: k[1] for k in roar["rarm"]}
    rf_ = {k[0]: k[1] for k in roar["rfore"]}
    roar_t = [(k, euler.free(aim(c, k, d, (120, 0, 0), arm=(rk_[k], rf_[k]))), "out" if i == 0 else "io")
              for i, (k, d) in enumerate(roar["aim"])]
    trident_keys(c, (0, a["trident"]), (3, (20, 0, 0), "out"), (S - 4, up), (S - 1, up), (S, trot, "in3"), (S + 8, trot),
                 *roar_t, (60, b["trident"]), (70, b["trident"]))
    c.rot("right_arm", K((0, a["rarm"]), (3, (-30, 0, 20), "out"), (S - 4, raised[0]), (S - 1, (-156, 0, 6)), (S, tuple(hit.arm), "in3"),
                         (S + 8, tuple(hit.arm)), *roar["rarm"], (60, b["rarm"]), (70, b["rarm"])))
    c.rot("right_forearm", K((0, a["rfore"]), (3, (-20, 0, 0)), (S - 4, raised[1]), (S - 1, (-26, 0, 0)), (S, tuple(hit.fore), "in3"),
                             (S + 8, tuple(hit.fore)), *roar["rfore"], (60, b["rfore"]), (70, b["rfore"])))
    if two_hands:      # both arms up, the claw slammed down beside its left foot with the trident
        larm = [(S - 4, M((-146, 0, -14), 1)), (S - 1, M((-150, 0, -14), 1)), (S, M((-34, 0, 26), 1), "in3"), (S + 8, M((-32, 0, 26), 1))]
        lfore = [(S - 4, (-36, 0, 0)), (S, (-16, 0, 0), "in3"), (S + 8, (-16, 0, 0))]
    else:
        larm = [(S - 4, M((-20, 0, 60), 1)), (S, M((10, 0, 50), 1), "in3"), (S + 8, M((8, 0, 48), 1))]
        lfore = [(S - 4, (-50, 0, 0)), (S, (-30, 0, 0), "in3"), (S + 8, (-30, 0, 0))]
    c.rot("left_arm", K((0, M(a["larm"], 1)), (3, M((-20, 0, 40), 1), "out"), *larm,
                        *[(k[0], M(k[1], 1)) + tuple(k[2:]) for k in roar["larm"]], (60, M(b["larm"], 1)), (70, M(b["larm"], 1))))
    c.rot("left_forearm", K((0, a["lfore"]), (3, (-30, 0, 0)), *lfore, *roar["lfore"], (60, b["lfore"]), (70, b["lfore"])))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((shake(t, 23, 1.4, s) * env(t, tk(22), tk(26), tk(42), tk(48)), 0, 0), s))
    sym(c, "{}_arm", (0, a["armpos"]), (S, (0, 0.6, 0)), (44, (0, 0.8, 0)), (60, b["armpos"]), (70, b["armpos"]), pos=True)
    return finish(c)


def anim_phase2():
    """phase2: jolted (0-3), raises its trident high as the crown and barnacle plates grow (3-10), drives the butt into
    the ground at 14 (the tide surges up), then lifts the trident to the sky and roars, the claw flung out (22-44),
    and sinks into the tense stage-2 stance."""
    S = TIMINGS.beat("phase2", "surge")[0]
    return _transition("phase2", 0, 1, S, False, dict(
        hip=[(24, (0, -1.0, 0.4), "out"), (44, (0, -1.4, 0.4))],
        body=[(24, (-4, 0, 0), "out"), (44, (-3, 0, 0))],
        chest=[(24, (-16, 0, 0), "out"), (44, (-14, 0, 0))],
        neck=[(24, (-26, 0, 0), "out"), (44, (-24, 0, 0))],
        jaw=[(24, (40, 0, 0), "out"), (42, (38, 0, 0))],
        rarm=[(24, (-152, 0, 4), "out"), (44, (-148, 0, 4))],
        rfore=[(24, (-8, 0, 0), "out"), (44, (-10, 0, 0))],
        aim=[(24, (0.1, 1.0, 0.0)), (44, (0.1, 1.0, 0.05))],
        larm=[(24, (-30, 0, 80), "out"), (44, (-28, 0, 76))],
        lfore=[(24, (-30, 0, 0), "out"), (44, (-34, 0, 0))]))


def anim_phase3():
    """phase3: the fins tear out of its back and slam it forward (0-3), it heaves both arms up, the trident high
    (3-10), and drives the butt and its claw into the ground at 14 (the tide surges up, higher), then spreads both arms
    wide, the trident held out, and roars down at the player (22-44); settles into the stage-3 crouch."""
    S = TIMINGS.beat("phase3", "surge")[0]
    return _transition("phase3", 1, 2, S, True, dict(
        hip=[(24, (0, -3.6, 0.4), "out"), (44, (0, -4.0, 0.2))],
        body=[(24, (4, 0, 0), "out"), (44, (6, 0, 0))],
        chest=[(24, (-8, 0, 0), "out"), (44, (4, 0, 0))],
        neck=[(24, (-28, 0, 0), "out"), (44, (-24, 0, 0))],
        jaw=[(24, (44, 0, 0), "out"), (42, (42, 0, 0))],
        rarm=[(24, (-60, 0, 70), "out"), (44, (-50, 0, 60))],
        rfore=[(24, (-16, 0, 0), "out"), (44, (-24, 0, 0))],
        aim=[(24, (-0.5, 0.85, -0.2)), (44, (-0.45, 0.85, -0.3))],
        larm=[(24, (-60, 0, 70), "out"), (44, (-50, 0, 60))],
        lfore=[(24, (-20, 0, 0), "out"), (44, (-28, 0, 0))]))


def anim_intro():
    """intro (120): crouched low inside its whirl of water, the trident held upright against it, shuddering as the
    whirl tightens (0-15, the swirls), surges up out of it at 16 (the water flies apart, TideTitan#onIntro), rises to
    its full height, arms flung wide (16-40: the veterans' 40-tick intro ends here), raises the trident to the sky and
    roars (40-76), brings it down and drives the butt into the ground at the slam (88), glares (88-106), settles into
    the idle (106-120)."""
    assert (TIMINGS.scene("intro", "cinematic"), TIMINGS.scene("intro", "veteran")) == (120, 40), "intro: authored for 120 / 40"
    c = Clip("intro", tk(TIMINGS.scene("intro", "cinematic")))
    swirls = TIMINGS.beat("intro", "swirls")
    U = TIMINGS.beat("intro", "surge")[0]
    S = TIMINGS.beat("intro", "slam")[0]
    assert U + 1 < 26 and 76 < S < 106, "intro: the surge before the rise, the slam after the roar"
    shud = lambda t: sum(pulse(t, k, 2, 4) for k in swirls)
    hipT = T((0, (0, -11.0, 0.6)), (U - 1, (0, -11.4, 0.6)), (U + 1, (0, -7.6, 0.2), "snap"), (34, (0, -0.4, 0)),
             (40, (0, -0.4, 0)), (76, (0, -0.6, 0.4)), (S - 2, (0, 0.2, 0.6)), (S, (0, -4.2, -0.6), "in3"), (S + 2, (0, -4.6, -0.6), "out"),
             (106, (0, -2.4, -0.4)), (120, (0, 0, 0)))
    bodyT = T((0, (14, 0, 0)), (U - 1, (14, 0, 0)), (U + 1, (-4, 0, 0), "snap"), (40, (-3, 0, 0)), (76, (-3, 0, 0)),
              (S - 2, (-5, 0, 0)), (S, (8, 0, 0), "in3"), (106, (6, 0, 0)), (120, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -0.8 * shud(t) + tremor(t, 0, U - 2, U - 1, U + 1, 0.4, 22)
                                                + 0.3 * tremor(t, 44, 50, 70, 76, 1, 18), 0)),
                 body_rot=v3(bodyT), feet=feet_track((0, (1.8, 0, 0)), (40, (1.8, 0, 0)), (106, (1.0, 0, 0)), (120, (0, 0, 0))),
                 knee_out=lambda t: float(T((0, (18, 0, 0)), (U + 1, (16, 0, 0)), (40, (4, 0, 0)), (120, (0, 0, 0)))(t)[0]))
    c.rot("chest", K((0, (28, 0, 0)), (U - 1, (29, 0, 0)), (U + 1, (-18, 0, 0), "snap"), (26, (-12, 0, 0)), (40, (-10, 0, 0)),
                     (48, (-16, 0, 0)), (76, (-14, 0, 0)), (S - 2, (-12, 0, 0)), (S, (14, 0, 0), "in3"), (106, (12, 0, 0)),
                     (120, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 0, U - 2, U - 1, U + 1, 2.0, 22) + 4 * shud(t) + tremor(t, 44, 50, 70, 76, 1.2, 18),
                                        tremor(t, 0, U - 2, U - 1, U + 1, 1.2, 19, 4), 0))
    c.rot("neck", K((0, (20, 0, 0)), (U - 1, (20, 0, 0)), (U + 1, (-22, 0, 0), "snap"), (40, (-14, 0, 0)), (48, (-26, 0, 0)),
                    (76, (-24, 0, 0)), (S, (-14, 0, 0), "in3"), (106, (-12, 0, 0)), (120, (0, 0, 0))))
    c.rot("head", K((0, (10, 0, 0)), (U - 1, (10, 0, 0)), (U + 1, (-6, 0, 0), "snap"), (40, (0, 0, 0)), (120, (0, 0, 0))))
    c.f("neck", "rotation", lambda t: (tremor(t, 44, 50, 70, 76, 1.4, 21, 5), 0, tremor(t, 44, 50, 70, 76, 1.0, 17, 1)))
    c.rot("jaw", K((0, (0, 0, 0)), (U - 1, (2, 0, 0)), (U + 1, (34, 0, 0), "snap"), (26, (20, 0, 0)), (40, (22, 0, 0)),
                   (48, (42, 0, 0)), (74, (40, 0, 0)), (82, (8, 0, 0)), (S, (24, 0, 0), "in3"), (96, (10, 0, 0)), (120, (0, 0, 0))))
    for bone in ("tail", "tail_tip"):
        c.rot(bone, K((0, (-14, 0, 0)), (U - 1, (-14, 0, 0)), (U + 1, (14, 0, 0), "snap"), (40, (6, 0, 0)), (S, (14, 0, 0), "in3"),
                      (106, (6, 0, 0)), (120, (0, 0, 0))))
    # crouched with the trident held upright against it, flung wide on the surge, raised to the sky for the roar, the
    # butt struck onto TRIDENT_BUTT on the slam (solved), the claw arm wide
    raised = ((-150, 0, 4), (-8, 0, 0))
    crouch = ((-40, 0, -4), (-70, 0, 0))
    low = euler.free(aim(c, 0, (0.0, 1.0, 0.25), (110, 0, 0), arm=crouch))
    up = euler.free(aim(c, 50, (0.1, 1.0, 0.0), (175, 0, 0), arm=raised))
    down = euler.free(aim(c, S - 2, (0.05, 1.0, 0.0), (120, 0, 0), arm=((-120, 0, 6), (-30, 0, 0))))
    hit, trot = strike(c, S, TRIDENT_BUTT)
    trot = euler.free(trot)
    trident_keys(c, (0, low), (U - 1, low), (U + 1, (10, 0, -10), "snap"), (40, (20, 0, -8)), (50, up), (76, up), (S - 2, down),
                 (S, trot, "in3"), (106, trot), (120, (0, 0, 0)))
    c.rot("right_arm", K((0, crouch[0]), (U - 1, (-42, 0, -4)), (U + 1, (-30, 0, 70), "snap"), (34, (-20, 0, 60)), (40, (-24, 0, 50)),
                         (50, raised[0]), (76, (-148, 0, 4)), (S - 2, (-120, 0, 6)), (S, tuple(hit.arm), "in3"), (106, tuple(hit.arm)),
                         (120, (0, 0, 0))))
    c.rot("right_forearm", K((0, (-70, 0, 0)), (U - 1, (-72, 0, 0)), (U + 1, (-20, 0, 0), "snap"), (40, (-24, 0, 0)), (50, raised[1]),
                             (76, (-10, 0, 0)), (S - 2, (-30, 0, 0)), (S, tuple(hit.fore), "in3"), (106, tuple(hit.fore)),
                             (120, (0, 0, 0))))
    c.rot("left_arm", K((0, M((-50, 0, -20), 1)), (U - 1, M((-52, 0, -20), 1)), (U + 1, M((-30, 0, 96), 1), "snap"),
                        (34, M((-20, 0, 80), 1)), (40, M((-22, 0, 74), 1)), (50, M((-40, 0, 70), 1)), (76, M((-38, 0, 66), 1)),
                        (S, M((-20, 0, 24), 1), "in3"), (106, M((-18, 0, 20), 1)), (120, (0, 0, 0))))
    c.rot("left_forearm", K((0, (-90, 0, 0)), (U - 1, (-92, 0, 0)), (U + 1, (-20, 0, 0), "snap"), (40, (-30, 0, 0)),
                            (76, (-34, 0, 0)), (S, (-40, 0, 0), "in3"), (106, (-40, 0, 0)), (120, (0, 0, 0))))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((tremor(t, 0, U - 2, U - 1, U + 1, 1.8, 23, s), 0, 4 * shud(t)), s))
    return finish(c, ends="end")


def anim_death():
    """death (140, held): rocked by the blow (0-8), staggers and drops onto both knees (24), the trident slipping from
    its hand runs off as water (30-40), kneels swaying, head sinking (40-70), collapses forward onto its hands (80),
    lies still, then dissolves into water: it sinks and spreads into the ground (96-112). Gone by 112; removed at 140."""
    assert TIMINGS.scene("death", "cinematic") == 140, "death: authored for 140 ticks"
    c = Clip("death", tk(TIMINGS.scene("death", "cinematic")), loop="hold")
    KN = TIMINGS.beat("death", "knees")[0]
    TR = TIMINGS.beat("death", "trident")[0]
    F = TIMINGS.beat("death", "fall")[0]
    D = TIMINGS.beat("death", "dissolve")[0]
    assert 10 < KN < TR < 60 < F < D and D + 16 < 140, "death: the beats must fit the clip"
    sink = lambda t: 0.0 if t < tk(D) else min(1.0, (t - tk(D)) / tk(16))
    hipT = T((0, (0, 0, 0)), (6, (0, -1.0, 2.4), "out"), (16, (0, -6.0, 3.0)), (KN, (0, -13.6, 3.0), "in"), (KN + 3, (0, -13.0, 3.0), "out"),
             (70, (0, -13.4, 3.2)), (F, (0, -15.0, 0.0), "in"), (140, (0, -15.0, 0.0)))
    bodyT = T((0, (0, 0, 0)), (6, (-10, 0, 0), "out"), (KN, (4, 0, 2)), (60, (8, 0, -3)), (70, (10, 0, 2)), (F, (40, 0, 0), "in"),
              (140, (40, 0, 0)))

    def feet(t):
        k = t / 0.05
        f = min(1.0, max(0.0, (k - 10) / (KN - 10)))
        e = f * f * (3 - 2 * f)
        # both feet slide back behind it as it drops onto its knees, the shins down on the ground, the soles up
        return {"right": ((-0.6, 0, 14.0 * e), (150 * e, 0, 0)), "left": ((0.6, 0, 14.0 * e), (150 * e, 0, 0))}
    legs().apply(c, hip=v3(hipT), body_rot=v3(bodyT), feet=feet, knee_out=lambda t: 6 * min(1, t / tk(20)))
    c.rot("chest", K((0, (0, 0, 0)), (6, (-20, 0, 0), "out"), (KN, (10, 0, 0)), (50, (14, -6, 4)), (70, (20, 4, -4)),
                     (F, (30, 0, 0), "in"), (140, (30, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 30, 36, 64, 70, 0.8, 13), 3 * math.sin(TAU * (t - tk(40)) / 1.5) * env(t, tk(40), tk(46), tk(64), tk(70)), 0))
    c.rot("neck", K((0, (0, 0, 0)), (6, (-26, 0, 0), "out"), (KN, (-6, 0, 0)), (50, (6, 0, -6)), (70, (18, 0, 6)), (F, (-20, 0, 0), "in"),
                    (140, (-20, 0, 0))))
    c.rot("head", K((0, (0, 0, 0)), (6, (-8, 0, 0), "out"), (KN, (4, 0, 0)), (70, (10, 0, 0)), (F, (-6, 0, 0)), (140, (-6, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (6, (36, 0, 0), "out"), (KN, (16, 0, 0)), (60, (24, 0, 0)), (F, (30, 0, 0)), (140, (30, 0, 0))))
    # the arms: flung up by the blow, hanging as it kneels, out before it as it collapses onto its hands (on the ground:
    # solved)
    hands = {s: solve(c, F, s, MP((-15.0, 0.5, -30.0), s), (-70, 0, 12, -20)) for s, _ in SIDES}
    hr, hl = hands[-1], hands[1]
    c.rot("right_arm", K((0, (0, 0, 0)), (6, (30, 0, 40), "out"), (KN, (-10, 0, 10)), (70, (-6, 0, 6)), (F, tuple(hr.arm), "in"),
                         (140, tuple(hr.arm))))
    c.rot("left_arm", K((0, (0, 0, 0)), (6, M((30, 0, 40), 1), "out"), (KN, M((-14, 0, 10), 1)), (70, M((-8, 0, 8), 1)),
                        (F, tuple(hl.arm), "in"), (140, tuple(hl.arm))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (6, (-20, 0, 0)), (KN, (-10, 0, 0)), (F, tuple(hr.fore), "in"), (140, tuple(hr.fore))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (6, (-20, 0, 0)), (KN, (-12, 0, 0)), (F, tuple(hl.fore), "in"), (140, tuple(hl.fore))))
    # the trident slips from its hand, tips over and runs off as water
    c.rot("trident", K((0, (0, 0, 0)), (6, (0, 0, -8)), (TR - 8, (-20, 0, -30)), (TR + 4, (-70, 0, -40), "in"), (140, (-70, 0, -40))))
    c.pos("trident", K((0, (0, 0, 0)), (TR - 8, (0, 0, 0)), (TR + 4, (-3, -10, -4), "in"), (140, (-3, -10, -4))))
    c.scl("trident", K((0, (1, 1, 1)), (TR - 2, (1, 1, 1)), (TR + 6, (0.01, 0.01, 0.01), "in"), (140, (0.01, 0.01, 0.01))))
    # dissolving: the whole body sinks into the ground and spreads flat like spilled water
    c.f("root", "position", lambda t: (0, -10 * (sink(t) ** 1.5), 0))
    c.f("root", "scale", lambda t: ((1 + 0.35 * sink(t)) * (1.0 if sink(t) < 1 else 0.01), max(0.01, 1 - sink(t)) if sink(t) < 1 else 0.01,
                                    (1 + 0.35 * sink(t)) * (1.0 if sink(t) < 1 else 0.01)))
    return finish(c, ends="start")


# ------------------------------------------------------------------------------------------------ the set

def anim_phase_legacy():
    """"phase": the 1.x stage-change clip, kept as the fallback the AI's grounding pulse names (unused by this boss)."""
    from tide_titan import anim_phase
    return anim_phase()


def clips():
    return [anim_idle_p(0), anim_idle_p(1), anim_idle_p(2), anim_walk_p(0), anim_walk_p(1), anim_walk_p(2),
            anim_intro(), anim_phase2(), anim_phase3(), anim_death(), anim_stagger(), anim_phase_legacy(),
            anim_trident_throw(), anim_tidal_wave(), anim_whirlpool(), anim_riptide_lunge(), anim_trident_volley(),
            anim_water_jet(), anim_bubble_prison(), anim_rising_tide(), anim_tsunami(), anim_undertow()]


# Key ticks per clip for the sheets (animkit.sheet) and the stage the clip plays in: an attack's in server ticks (the
# timing table's), shown at the clip tick that plays then; a scene's or loop's in clip ticks.
SHEETS = {
    "idle": (1, "0:base,16:breath in,32:,48:breath out"),
    "idle_p2": (2, "0:base,12:,24:,36:"),
    "idle_p3": (3, "0:base,8:,16:,24:"),
    "walk": (1, "0:R strike,2:,4:,6:,8:L strike,12:"),
    "walk_p2": (2, "0:R strike,2:,5:,7:,9.5:L strike,14:"),
    "walk_p3": (3, "0:R strike,3:,6:,9:,11.5:L strike,17:"),
    "intro": (1, "0:in whirl,8:swirl,15:,16:SURGE,24:rising,40:risen (veteran end),60:roar,84:,88:SLAM,106:glare,120:end"),
    "phase2": (2, "0:start,3:jolt,10:raised,14:SURGE,20:,30:roar,44:hold,58:settling,70:end=idle_p2"),
    "phase3": (3, "0:start,3:jolt,10:raised,14:SURGE,20:,30:roar,44:hold,58:settling,70:end=idle_p3"),
    "death": (1, "0:blow,6:rocked,16:,24:KNEES,36:TRIDENT,56:kneels,74:,80:FALL,96:DISSOLVE,104:,112:gone"),
    "stagger": (1, "0:hit,4:rocked,12:slumped,26:heaving,40:rising,50:end"),
    "attack.trident_throw": (1, "0:start,8:,12:drawn,14:,15:IMPACT throw,18:,24:reform,30:end"),
    "attack.tidal_wave": (1, "0:start,8:,12:gathered,15:,16:IMPACT sweep,20:,27:crest end,34:,41:end"),
    "attack.whirlpool": (1, "0:start,8:lift,10:IMPACT plunge,15:,20:sting,25:,30:sting,40:,49:end,64:end"),
    "attack.riptide_lunge": (1, "0:start,9:coiled,11:,12:IMPACT launch,15:,17:lunge end,21:plant,35:end"),
    "attack.trident_volley": (1, "0:start,8:,12:low,15:IMPACT thrust,20:arrive,26:,34:end"),
    "attack.water_jet": (2, "0:start,6:,10:braced,12:IMPACT fire,22:hit,32:hit,35:jet end,42:,48:end"),
    "attack.bubble_prison": (2, "0:start,6:,10:reach,13:,14:IMPACT close,18:,26:,34:end"),
    "attack.rising_tide": (2, "0:start,6:,12:raised,15:,16:IMPACT strike,22:second,30:,40:end"),
    "attack.tsunami": (3, "0:start,8:,12:gathered,15:,16:IMPACT heave,22:,30:push,50:push,63:wave end,72:,79:end"),
    "attack.undertow": (3, "0:start,8:,12:reach,16:IMPACT haul,28:pull,40:pull,52:,56:CRASH,64:,76:end"),
}


def write(names=None):
    """Exports the animation file only (no texture painting): the quick loop while posing."""
    tl.export_anims(clips(), tl.asset_paths(NAME)["anim"])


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
        out.append(sheet.sheet(FAMILY, NAME, n, keys, stage=stage, views=views, scale=3.0, frame=(110, 96)))
    return out


if __name__ == "__main__":
    import sys
    write()
    for p in sheets(sys.argv[1:] or None):
        print(p)
