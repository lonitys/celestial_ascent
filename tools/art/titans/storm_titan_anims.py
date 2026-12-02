"""Storm Titan animation set (boss overhaul 2.0), authored to the gameplay timings of titans/StormTitan.java, read from
its timings file (tools/art/timings/storm_titan.json; docs/bosses2/FROST-PILOT-NOTES.md, "Animations", explains the
workflow; tide_titan_anims.py, the titan beside it, is the worked example this script follows).

A floating titan: no legs, a vortex of cloud rings under its waist. The rings and the shoulder shards spin on their own
(StormTitan.spinningBones: client.HeadLookModel turns them after the clips), so **no clip keys their rotation**: a
clip that did would be blended back the long way. That is what lets "main" blend 5 ticks (StormTitan.animTransition)
and the stages have postures of their own (``POSE``), as the titans with legs do.

Attack keys are written in server ticks (``K``/``T``: tick 0 = the attack's first tick, impact = windup ticks), as the
timing table reads; ``attack_clip`` (animkit.attacks, the shared timing contract) checks those windows against Java's
and bakes the clip ``lead`` ticks earlier, so on screen every impact lands on the server's impact tick. Every attack
clip runs exactly its attack's ticks and starts and ends on the base pose of the lowest stage it runs in (``POSE``,
``stage_base``). Hands the gameplay depends on are solved with animkit.rig.reach (the spear's release, the chain's
hand, the clap).

Base loops start on their stage's base pose, so a stage change's clip ends exactly where the new idle begins. Scene
clips (their lengths and beats from the timings file too): intro (120 ticks: dormant in a knot of its storm, struck by
lightning, bursts up, risen by tick 40 for the veterans' 40-tick intro, then calls the storm and claps the thunder),
phase2/phase3 (70: it calls the lightning down on the clip's beat, the rods rise there), death (140, held: struck one
last time, its vortex blows apart), stagger (50). They are not retimed: Java times what it does around them to the clip
(CelestialBoss.sceneTickOf).
"""
import math

import numpy as np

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

NAME = "storm_titan"
FAMILY = Family.of(gp, sp, tl)
# Java's timings (tools/art/timings/storm_titan.json, exported from StormTitan and checked by TimingsTests).
TIMINGS = timings.load(NAME)

SIDES = ((-1, "right"), (1, "left"))
_RIG = {}

# Where the right hand lets the thunder spear go (model pixels; StormTitan.SPEAR_HAND, exported as a point): the spear
# flies from there. Where the right hand is as the chain lightning leaves it (StormTitan.CHAIN_HAND).
SPEAR_HAND = TIMINGS.point("spear_hand")
CHAIN_HAND = TIMINGS.point("chain_hand")
RINGS = ("vortex_ring1", "vortex_ring2", "vortex_ring3", "vortex_ring4")

# anim_check's bone groups for this model (python tools/art/animkit/check.py storm_titan --stage N). No feet: it floats.
CHECK = {
    "groups": {
        "trunk": ("body", "chest", "neck", "head", "jaw", "shard_right", "shard_left", "stage2_rod_crown", "stage3_storm_halo"),
        "vortex": ("vortex",) + RINGS,
        "r_arm": ("right_arm", "right_forearm", "stage2_right_shoulder_rods", "stage3_right_thunder"),
        "l_arm": ("left_arm", "left_forearm", "stage2_left_shoulder_rods", "stage3_left_thunder"),
    },
    "pairs": [("r_arm", "trunk"), ("l_arm", "trunk"), ("r_arm", "l_arm"), ("r_arm", "vortex"), ("l_arm", "vortex")],
    "feet": {},
}


def rig():
    if "rig" not in _RIG:
        from storm_titan import build_model
        _RIG["rig"] = rk.Rig(build_model(), gp)
    return _RIG["rig"]


# ------------------------------------------------------------------------------------------------ attack clips

# The timing contract of every attack clip lives in animkit.attacks (the windows asserted against Java's, the lead,
# the stage pose): this boss's Attacks, its stage pose supplied by stage_base below.
ATTACKS = attacks.Attacks(TIMINGS, stage_base=lambda c: stage_base(c))
attack_clip = ATTACKS.clip
beat = ATTACKS.beat
# Retime of every attack clip by its name, for the sheets (their ticks are server ticks).
RETIMES = ATTACKS.retimes

# The bones a stage pose owns besides the arms (rotation), and the body's lift.
_STAGE_ROT = ("body", "vortex", "chest", "neck", "jaw")


def stage_base(c):
    """The clip's stage pose on the trunk, the vortex, the head and the arms, weighted (``c.stage_w``)."""
    b, w = POSE[c.stage], c.stage_w
    for bone in _STAGE_ROT:
        c.f(bone, "rotation", lambda t, v=np.asarray(b[bone], float): v * w(t))
    c.f("body", "position", lambda t, v=np.asarray(b["lift"], float): v * w(t))
    c.f("vortex", "scale", lambda t, v=np.asarray(b["swirl"], float) - 1: 1 + v * w(t))
    for (s, nm), arm, fore in (((-1, "right"), "rarm", "rfore"), ((1, "left"), "larm", "lfore")):
        c.f(f"{nm}_arm", "rotation", lambda t, v=np.asarray(M(b[arm], s)): v * w(t))
        c.f(f"{nm}_forearm", "rotation", lambda t, v=np.asarray(b[fore], float): v * w(t))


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


def arms_to(c, keys_r, keys_l, fore_r, fore_l):
    """Right and left arm keys, the left's values authored as for the right (mirrored)."""
    c.rot("right_arm", K(*keys_r))
    c.rot("left_arm", K(*[(k[0], M(k[1], 1)) + tuple(k[2:]) for k in keys_l]))
    c.rot("right_forearm", K(*fore_r))
    c.rot("left_forearm", K(*fore_l))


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


def crackle(t, Tl, amp):
    """A loop's crackling jitter: high whole harmonics of the loop (seamless, 0 at its start)."""
    return amp * (0.5 * math.sin(TAU * 13 * t / Tl) + 0.3 * math.sin(TAU * 19 * t / Tl + 1.1) - 0.3 * math.sin(1.1)
                  + 0.2 * math.sin(TAU * 29 * t / Tl))


def drag(c, bone, srcs, lag=0.12, clamp=18.0, loop=False, axes=(1.0, 1.0, 1.0)):
    """Overlapping action: ``bone`` turns against how its sources moved over the last ``lag`` seconds (the vortex after
    the body). srcs: [(bone, channel, gain)] with gains per axis (3-vectors) for a position source."""
    L = c.length
    ax = np.asarray(axes, float)

    def f(t):
        t0 = (t - lag) % L if loop else max(0.0, t - lag)
        acc = np.zeros(3)
        for sb, chan, g in srcs:
            a, b = c.eval(sb, chan, t0), c.eval(sb, chan, t)
            if a is not None:
                acc += np.asarray(g, float) * (a - b)
        fade = 1.0 if loop else min(1.0, max(0.0, (L - t) / 0.2), max(0.0, t / 0.1))
        return np.clip(acc * ax, -clamp, clamp) * fade
    c.f(bone, "rotation", f)


def secondary(c, loop=False):
    """The vortex trails the body: it swings against the body's turn and against its travel (forward travel sweeps the
    funnel back, a lift squashes it a little)."""
    drag(c, "vortex", [("body", "rotation", 0.8), ("body", "position", (0.0, 0.0, -2.2))], lag=0.15, loop=loop,
         axes=(1.0, 0.4, 0.8))


# How far a raised arm's shoulder moves out and up (animkit.rig.shrug_pos), in full at 140 degrees.
SHRUG = (3.0, 2.5)


def shrug(c):
    """Raised arms lift their shoulders out of the trunk: the pauldron and the shoulder's thunderhead sit above the
    shoulder pivot, so an arm raised past about 60 degrees would swing them into the head and the mane. The arm bone
    moves out and up with it."""
    rk.shrug(rig(), c, SIDES, *SHRUG)


def solved(c, ends="both"):
    """The rotations keyed through animkit.euler.track settled on the triples the clip's neighbours start from
    (``ends``: "both", "end" for the intro, whose start is free, "start" for the held death; animkit.euler.settle).
    The last step of every clip. The titan floats (no leg IK) and its hands are solved once per key, so none is keyed
    so yet: it settles nothing today, and a clip that adds such a track is settled with the rest."""
    euler.settle(c, ends)
    return c


def finish(c, loop=False, ends="both"):
    shrug(c)
    secondary(c, loop)
    rk.check_contacts(rig(), c)
    return solved(c, ends)


def fist(s, where="palm"):
    """Bind-space points of a hand (on the forearm): its palm (underside), its knuckles (front)."""
    x = 17.0 * s
    return {"palm": (x, 17.0, -0.5), "front": (x, 21.0, -5.0), "heel": (x, 19.0, -4.5)}[where]


def solve(c, t_tick, s, target, guess, where="palm", strict=None, verify=True, **kw):
    """Arm/forearm rotation that puts that side's hand point on ``target`` at that tick, every other bone as keyed: a
    contact through ``animkit.rig.solve``. A contact the gameplay depends on passes ``strict`` (units): missing it by
    more fails the build. Every contact is measured again in the finished clip (``finish``: animkit.rig.check_contacts);
    ``verify`` False for a hand ``aimed`` solves off its point on purpose (it measures the finished hand itself)."""
    nm = "right" if s < 0 else "left"
    if getattr(c, "stage", 0):
        assert c.stage_w(tk(t_tick)) == 0, f"{c.name} t{t_tick}: solve where the stage pose has faded out"
    return rk.solve(rig(), c, tk(t_tick), f"{nm}_arm", f"{nm}_forearm", fist(s, where), target, M(guess[:3], s) + (guess[3],),
                    strict=strict, verify=verify, label=f"{nm} hand",
                    follow=lambda a: rk.shrug_pos(rig(), f"{nm}_arm", s, a, *SHRUG), **kw)


def hand_at(c, t_tick, s, where="palm"):
    """Where that side's hand point is at that tick (model pixels)."""
    nm = "right" if s < 0 else "left"
    return rk.world_point(rig(), c, tk(t_tick), f"{nm}_forearm", fist(s, where))


def v3(f):
    return lambda t: np.asarray(f(t), float)


def body_to(c, lift, rot):
    """The body's lift (position) and turn over tick keys: lift (tick, (x, y, z)[, ease]), rot the same."""
    c.pos("body", K(*lift))
    c.rot("body", K(*rot))


def swirl(c, *keys):
    """The vortex's scale over tick keys (tick, (sx, sy, sz)[, ease]): it swells and squashes with the effort."""
    c.scl("vortex", K(*keys))


# ------------------------------------------------------------------------------------------------ base poses

# The stage postures the loops start from and the stage-change clips end in. rarm/rfore authored for the right arm,
# larm/lfore for the left as if it were the right (mirrored). lift: the body's position (it hovers higher each stage);
# swirl: the vortex's scale (wider each stage).
POSE = {
    0: dict(lift=(0, 0, 0), body=(0, 0, 0), vortex=(0, 0, 0), swirl=(1, 1, 1), chest=(0, 0, 0), neck=(0, 0, 0),
            jaw=(0, 0, 0), rarm=(0, 0, 0), rfore=(0, 0, 0), larm=(0, 0, 0), lfore=(0, 0, 0)),
    # "Gathering Storm": risen a little, leaning in, fists raised and clenched before it, crackling
    1: dict(lift=(0, 2.0, 0), body=(5, 0, 0), vortex=(-5, 0, 0), swirl=(1.08, 1.0, 1.08), chest=(6, 0, 0), neck=(-10, 0, 0),
            jaw=(6, 0, 0), rarm=(-24, 0, 14), rfore=(-44, 0, 0), larm=(-24, 0, 14), lfore=(-44, 0, 0)),
    # "Tempest": risen high, hunched forward over the storm, arms spread wide and forward as if holding it
    2: dict(lift=(0, 4.0, 0.6), body=(9, 0, 0), vortex=(-9, 0, 0), swirl=(1.18, 1.04, 1.18), chest=(10, 0, 0), neck=(-18, 0, 0),
            jaw=(12, 0, 0), rarm=(-40, 0, 42), rfore=(-48, 0, 0), larm=(-40, 0, 42), lfore=(-48, 0, 0)),
}


def pose_rot(c, p, bone, extra):
    """A loop's rotation of a stage-pose bone: the stage's value plus ``extra(t)``."""
    base = np.asarray(POSE[p][bone], float)
    c.f(bone, "rotation", lambda t: base + np.asarray(extra(t), float))


# ------------------------------------------------------------------------------------------------ idles

def anim_idle_p(p):
    """Hover loops. Stage 1: calm, upright, a slow bob and breath, a slow look round, the arms swaying loose. Stage 2:
    risen, leaning in, fists raised and clenching, a faster bob. Stage 3: risen high, hunched over the storm, arms spread
    and trembling with charge, panting, the vortex wide."""
    name = ["idle", "idle_p2", "idle_p3"][p]
    Tl = [3.0, 2.4, 1.6][p]
    c = Clip(name, Tl, loop=True)
    b = POSE[p]
    w = lambda t, h=1, ph=0.0: math.sin(TAU * h * t / Tl + ph)
    w0 = lambda t, h=1, ph=0.0: w(t, h, ph) - math.sin(ph)          # 0 at t = 0
    bob = [1.4, 1.6, 1.8][p]
    c.f("body", "position", lambda t: np.asarray(b["lift"], float) + (0, bob * w(t), 0))
    pose_rot(c, p, "body", lambda t: ([0.8, 1.0, 1.4][p] * w(t, 1, 0.0), [0.0, 1.5, 1.2][p] * w(t), [0.6, 0.8, 1.0][p] * w0(t, 1, 0.7)))
    pose_rot(c, p, "vortex", lambda t: (2.5 * w0(t, 1, 1.0), 0, 2.0 * w(t)))
    sw = np.asarray(b["swirl"], float)
    c.f("vortex", "scale", lambda t: sw * (1 + 0.03 * w(t, 2), 1 - 0.02 * w(t, 2), 1 + 0.03 * w(t, 2)))
    pose_rot(c, p, "chest", lambda t: (-[1.5, 2.0, 2.6][p] * w(t, 1, 0.0) + crackle(t, Tl, [0, 0.3, 0.6][p]), [0.0, 1.0, 1.4][p] * w(t), 1.0 * w(t, 1)))
    if p == 0:
        pose_rot(c, p, "neck", lambda t: (1.5 * w0(t, 1, 1.0), 4.0 * w(t), 0.6 * w(t, 2)))
    elif p == 1:
        pose_rot(c, p, "neck", lambda t: (1.8 * w(t, 2), 6.0 * w(t) + 1.4 * w(t, 3), 1.0 * w(t, 2)))
    else:
        pose_rot(c, p, "neck", lambda t: (2.2 * w(t, 2) + crackle(t, Tl, 0.8), 5.0 * w(t) + 2.0 * w(t, 4), 1.2 * w(t, 2)))
    jaw = [(2.0, 2.0), (4.0, 3.0), (6.0, 5.0)][p]
    pose_rot(c, p, "jaw", lambda t: (jaw[1] * w0(t, 1, -0.5) + (1.4 * w(t, 8) if p == 2 else 0), 0, 0))
    for s, nm in SIDES:
        arm = np.asarray(M(b["rarm"], s), float)
        fore = np.asarray(b["rfore"], float)
        ph = 0.0 if s < 0 else 0.6
        sway = [3.0, 2.4, 2.0][p]
        c.f(f"{nm}_arm", "rotation", lambda t, arm=arm, s=s, ph=ph: arm + np.asarray(M((sway * w0(t, 1, ph) + crackle(t, Tl, [0, 0.4, 1.0][p]),
                                                                                      0, 2.0 * w(t)), s), float))
        if p == 0:
            c.f(f"{nm}_forearm", "rotation", lambda t, fore=fore, ph=ph: fore + (-4.0 * w0(t, 1, ph + 0.5), 0, 0))
        else:
            # the fists clench and loosen, a beat apart (stage 3: twice a loop)
            c.f(f"{nm}_forearm", "rotation", lambda t, fore=fore, ph=ph: fore + (-[0, 5.0, 4.0][p] * w0(t, [1, 1, 2][p], ph + 0.5)
                                                                                   + crackle(t, Tl, [0, 0.5, 1.2][p]), 0, 0))
    for sh, ph in (("shard_right", 0.0), ("shard_left", 2.2)):
        c.f(sh, "position", lambda t, ph=ph: (0, 1.4 * w0(t, 1, ph), 0))
    shrug(c)
    return solved(c)


# ------------------------------------------------------------------------------------------------ walks

def anim_walk_p(p):
    """Glide loops (its move loop): it leans into the way it floats, the vortex swept back under it, the arms swinging
    a little against each other, a bob each half stride. Stage 2: lower over it, fists forward. Stage 3: hunched far
    forward, arms spread, quicker."""
    name = ["walk", "walk_p2", "walk_p3"][p]
    Tl = [1.6, 1.4, 1.2][p]
    c = Clip(name, Tl, loop=True)
    b = POSE[p]
    w = lambda t, h=1, ph=0.0: math.sin(TAU * h * t / Tl + ph)
    lean = [10, 9, 8][p]
    c.f("body", "position", lambda t: np.asarray(b["lift"], float) + (0.6 * w(t), 1.0 * w(t, 2, -0.8), 0))
    pose_rot(c, p, "body", lambda t: (lean + 1.5 * w(t, 2), 4 * w(t), -3 * w(t)))
    pose_rot(c, p, "vortex", lambda t: (-16 + 3 * w(t, 2, 0.6), -4 * w(t), 4 * w(t, 1, 0.5)))
    sw = np.asarray(b["swirl"], float)
    c.f("vortex", "scale", lambda t: sw * (1.04, 1.06, 1.04))
    pose_rot(c, p, "chest", lambda t: (2 + 1.0 * w(t, 2), -6 * w(t), 2 * w(t)))
    pose_rot(c, p, "neck", lambda t: (-lean - 1.5 * w(t, 2), 4 * w(t), 0))
    pose_rot(c, p, "jaw", lambda t: ([2, 4, 8][p] + 1.0 * w(t, 2), 0, 0))
    sw_arm = [12, 9, 6][p]
    for s, nm in SIDES:
        arm = np.asarray(M(b["rarm"], s), float)
        fore = np.asarray(b["rfore"], float)
        ph = 0.0 if s < 0 else math.pi
        c.f(f"{nm}_arm", "rotation", lambda t, arm=arm, s=s, ph=ph: arm + np.asarray(M((14 + sw_arm * w(t, 1, ph), 0, 6 + 2 * w(t, 1, ph)), s), float))
        c.f(f"{nm}_forearm", "rotation", lambda t, fore=fore, ph=ph: fore + (-10 - 6 * w(t, 1, ph + 0.9), 0, 0))
    for sh, ph in (("shard_right", 0.0), ("shard_left", 2.0)):
        c.f(sh, "position", lambda t, ph=ph: (0, 1.2 * w(t, 1, ph), 1.5))
    shrug(c)
    return solved(c)


# ------------------------------------------------------------------------------------------------ attacks

def anim_lightning_call():
    """lightning_call 25+3+12 = 40: rises and lifts both arms to the sky, spread, the vortex swelling (0-18), holds them
    there trembling as the storm gathers (19-24), drags them down and out before it at 25 (the bolts fall on the
    circles), leaning into the call, holds it (25-29), recovers."""
    c = attack_clip("lightning_call", 25, 3, 12)
    body_to(c, [(0, (0, 0, 0)), (18, (0, 3.2, 0.8)), (24, (0, 3.6, 0.8)), (25, (0, 0.4, -1.2), "snap"), (30, (0, 0.3, -1.0)), (40, (0, 0, 0))],
            [(0, (0, 0, 0)), (18, (-6, 0, 0)), (24, (-7, 0, 0)), (25, (8, 0, 0), "snap"), (30, (7, 0, 0)), (40, (0, 0, 0))])
    swirl(c, (0, (1, 1, 1)), (18, (1.14, 0.93, 1.14)), (24, (1.18, 0.91, 1.18)), (25, (1.32, 0.85, 1.32), "snap"), (32, (1.08, 0.97, 1.08)),
          (40, (1, 1, 1)))
    c.rot("chest", K((0, (0, 0, 0)), (18, (-14, 0, 0)), (24, (-16, 0, 0)), (25, (14, 0, 0), "snap"), (30, (12, 0, 0)), (40, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 16, 19, 24, 25, 1.2, 22), tremor(t, 16, 19, 24, 25, 0.8, 17, 2), 0))
    c.rot("neck", K((0, (0, 0, 0)), (18, (-24, 0, 0)), (24, (-26, 0, 0)), (25, (-12, 0, 0), "snap"), (30, (-10, 0, 0)), (40, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (18, (12, 0, 0)), (24, (16, 0, 0)), (25, (34, 0, 0), "snap"), (30, (24, 0, 0)), (40, (0, 0, 0))))
    sym(c, "{}_arm", (0, (0, 0, 0)), (18, (-156, 0, -20), "io"), (24, (-160, 0, -22)), (25, (-58, 0, 30), "snap"), (30, (-54, 0, 28)),
        (40, (0, 0, 0), "io"))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (18, (-18, 0, 0)), (24, (-14, 0, 0)), (25, (-6, 0, 0), "snap"), (40, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((tremor(t, 16, 19, 24, 25, 2.0, 24, s), 0, tremor(t, 16, 19, 24, 25, 1.6, 21, s + 3)), s))
    return finish(c)


def anim_wind_gust():
    """wind_gust 14+4+12 = 30: draws both arms back and wide, swelling its chest and leaning back, the vortex leaning
    forward (0-11), holds the breath (12-13), thrusts both palms forward at 14 and roars the wind out, leaning into it
    (14-17: the gust), recovers."""
    c = attack_clip("wind_gust", 14, 4, 12)
    body_to(c, [(0, (0, 0, 0)), (11, (0, 1.2, 3.0)), (13, (0, 1.3, 3.2)), (14, (0, -0.8, -3.2), "snap"), (18, (0, -0.8, -3.0)), (30, (0, 0, 0))],
            [(0, (0, 0, 0)), (11, (-8, 0, 0)), (13, (-9, 0, 0)), (14, (10, 0, 0), "snap"), (18, (9, 0, 0)), (30, (0, 0, 0))])
    swirl(c, (0, (1, 1, 1)), (11, (0.92, 1.06, 0.92)), (13, (0.9, 1.07, 0.9)), (14, (1.22, 0.9, 1.22), "snap"), (20, (1.06, 0.98, 1.06)),
          (30, (1, 1, 1)))
    c.rot("chest", K((0, (0, 0, 0)), (11, (-14, 0, 0)), (13, (-15, 0, 0)), (14, (16, 0, 0), "snap"), (18, (14, 0, 0)), (30, (0, 0, 0))))
    c.rot("neck", K((0, (0, 0, 0)), (11, (-4, 0, 0)), (14, (-16, 0, 0), "snap"), (18, (-14, 0, 0)), (30, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (11, (2, 0, 0)), (13, (0, 0, 0)), (14, (32, 0, 0), "snap"), (18, (28, 0, 0)), (22, (14, 0, 0)), (30, (0, 0, 0))))
    sym(c, "{}_arm", (0, (0, 0, 0)), (11, (36, 0, 34), "io"), (13, (38, 0, 36)), (14, (-84, -6, 6), "snap"), (18, (-82, -6, 6)),
        (30, (0, 0, 0), "io"))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (11, (-48, 0, 0)), (13, (-50, 0, 0)), (14, (-6, 0, 0), "snap"), (18, (-8, 0, 0)), (30, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((tremor(t, 9, 11, 13, 14, 1.4, 23, s) - 3 * pulse(t, 16, 1, 3), 0, 0), s))
    return finish(c)




def anim_thunder_clap():
    """thunder_clap 16+3+11 = 30: rises, spreading its arms wide (0-12), holds them, crackling (13-15), claps its hands
    together before its chest at 16 (the thunder: the shock ring round it), drops a little with the blow, holds it
    shaking (16-19), recovers."""
    c = attack_clip("thunder_clap", 16, 3, 11)
    body_to(c, [(0, (0, 0, 0)), (12, (0, 2.6, 0.4)), (15, (0, 2.8, 0.4)), (16, (0, -1.2, -0.6), "snap"), (19, (0, -1.0, -0.5)), (30, (0, 0, 0))],
            [(0, (0, 0, 0)), (12, (-6, 0, 0)), (15, (-7, 0, 0)), (16, (6, 0, 0), "snap"), (19, (5, 0, 0)), (30, (0, 0, 0))])
    swirl(c, (0, (1, 1, 1)), (12, (1.06, 0.98, 1.06)), (16, (1.3, 0.88, 1.3), "snap"), (22, (1.06, 0.98, 1.06)), (30, (1, 1, 1)))
    c.rot("chest", K((0, (0, 0, 0)), (12, (-10, 0, 0)), (15, (-11, 0, 0)), (16, (12, 0, 0), "snap"), (19, (10, 0, 0)), (30, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 16, 16.5, 19, 23, 2.0, 26), tremor(t, 16, 16.5, 19, 23, 1.4, 22, 3), 0))
    c.rot("neck", K((0, (0, 0, 0)), (12, (-12, 0, 0)), (16, (-8, 0, 0), "snap"), (19, (-8, 0, 0)), (30, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (12, (18, 0, 0)), (15, (20, 0, 0)), (16, (6, 0, 0), "snap"), (18, (28, 0, 0)), (22, (18, 0, 0)), (30, (0, 0, 0))))
    # the hands meet before its chest on the impact (solved: the inner side of each hand on the middle)
    hands = {s: rk.solve(rig(), c, tk(16), f"{nm}_arm", f"{nm}_forearm", (13.5 * s, 21.0, -1.0), (1.6 * s, 43.0, -24.0),
                         M((-70, 0, -8), s) + (-24,), strict=1.5, label=f"{nm} hand",
                         follow=lambda a, s=s, nm=nm: rk.shrug_pos(rig(), f"{nm}_arm", s, a, *SHRUG)) for s, nm in SIDES}
    for s, nm in SIDES:
        r = hands[s]
        arm, fore = tuple(r.arm), tuple(r.fore)
        c.rot(f"{nm}_arm", K((0, (0, 0, 0)), (12, M((-28, 0, 84), s), "io"), (15, M((-30, 0, 86), s)), (16, arm, "snap"), (19, arm),
                             (30, (0, 0, 0), "io")))
        c.rot(f"{nm}_forearm", K((0, (0, 0, 0)), (12, (-16, 0, 0)), (15, (-18, 0, 0)), (16, fore, "snap"), (19, fore), (30, (0, 0, 0))))
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((tremor(t, 11, 13, 15, 16, 1.6, 24, s), 0, tremor(t, 11, 13, 15, 16, 1.4, 21, s + 2)), s))
    return finish(c)


def aimed(build, t_tick, point, s=-1, where="front", strict=1.0):
    """A clip whose hand point lands on ``point`` at that tick in its finished pose: ``build(shift)`` makes the clip with
    its hand solved to ``point + shift``; the shrug (``finish``) moves the shoulder after the solve, so it is built once,
    measured, and built again with the miss taken off the target. Missing by more than ``strict`` fails the build."""
    c = build(np.zeros(3))
    miss = hand_at(c, t_tick, s, where) - np.asarray(point, float)
    c = build(-miss)
    err = float(np.linalg.norm(hand_at(c, t_tick, s, where) - np.asarray(point, float)))
    assert err <= strict, f"{c.name} t{t_tick}: the hand misses its point by {err:.2f}"
    return c


def anim_thunder_spear():
    return aimed(_thunder_spear, 14, SPEAR_HAND)


def _thunder_spear(shift):
    """thunder_spear 14+10+12 = 36: draws the right arm back over its shoulder, the spear of lightning in its fist, the
    left arm pointing at the target, the trunk turned away (0-11), holds it (12-13), hurls it at 14 (it leaves the
    hand at SPEAR_HAND: the arm whips through, the trunk turns into the throw), follows through and watches it fly to
    the burst (22), recovers."""
    c = attack_clip("thunder_spear", 14, 10, 12)
    burst = beat("attack.thunder_spear", "burst", (22,))[0]
    body_to(c, [(0, (0, 0, 0)), (11, (0, 1.0, 2.0)), (13, (0, 1.1, 2.2)), (14, (0, -0.4, -1.6), "snap"), (burst, (0, -0.2, -1.4)), (36, (0, 0, 0))],
            [(0, (0, 0, 0)), (11, (-6, 8, 0)), (13, (-7, 9, 0)), (14, (8, -10, 0), "snap"), (burst, (6, -8, 0)), (36, (0, 0, 0))])
    swirl(c, (0, (1, 1, 1)), (11, (0.95, 1.04, 0.95)), (14, (1.16, 0.92, 1.16), "snap"), (22, (1.04, 0.99, 1.04)), (36, (1, 1, 1)))
    c.rot("chest", K((0, (0, 0, 0)), (11, (-10, 14, -4)), (13, (-11, 15, -4)), (14, (14, -16, 2), "snap"), (19, (12, -12, 2)), (36, (0, 0, 0))))
    c.rot("neck", K((0, (0, 0, 0)), (11, (-4, -18, 0)), (13, (-4, -20, 0)), (14, (-10, 18, 0), "snap"), (burst, (-8, 14, 0)), (36, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (11, (6, 0, 0)), (14, (28, 0, 0), "snap"), (20, (12, 0, 0)), (burst, (18, 0, 0)), (28, (8, 0, 0)), (36, (0, 0, 0))))
    # the release: the right fist on SPEAR_HAND (solved with the trunk as keyed there)
    rel = solve(c, 14, -1, np.asarray(SPEAR_HAND) + shift, (-112, 0, 8, -12), where="front", verify=False)
    c.rot("right_arm", K((0, (0, 0, 0)), (11, (-172, 0, -14)), (13, (-176, 0, -14)), (14, tuple(rel.arm), "snap"), (17, (-48, 0, -6), "out"),
                         (22, (-40, 0, -4)), (36, (0, 0, 0))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (11, (-72, 0, 0)), (13, (-76, 0, 0)), (14, tuple(rel.fore), "snap"), (17, (-12, 0, 0)), (36, (0, 0, 0))))
    c.rot("left_arm", K((0, (0, 0, 0)), (11, M((-80, 0, 16), 1)), (13, M((-82, 0, 16), 1)), (14, M((18, 0, 22), 1), "snap"), (22, M((14, 0, 20), 1)),
                        (36, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (11, (-4, 0, 0)), (14, (-24, 0, 0), "snap"), (36, (0, 0, 0))))
    c.f("right_arm", "rotation", lambda t: (tremor(t, 9, 11, 13, 14, 1.4, 23), 0, 0))
    return finish(c)


def anim_sky_bolt():
    """sky_bolt 25+3+12 = 40 (anti-air): looks up at the flier and points its left arm at it, sinking back, the right
    arm drawn down and back, crackling (0-20), holds it (21-24), thrusts the right fist up past the pointing hand at 25
    (the bolt strikes the flier), both arms raised, arched back roaring (25-29), recovers."""
    c = attack_clip("sky_bolt", 25, 3, 12)
    body_to(c, [(0, (0, 0, 0)), (20, (0, -1.4, 1.2)), (24, (0, -1.6, 1.3)), (25, (0, 2.6, 0.4), "snap"), (30, (0, 2.4, 0.4)), (40, (0, 0, 0))],
            [(0, (0, 0, 0)), (20, (-10, 0, 0)), (24, (-11, 0, 0)), (25, (-14, 0, 0), "snap"), (30, (-12, 0, 0)), (40, (0, 0, 0))])
    swirl(c, (0, (1, 1, 1)), (20, (0.94, 1.04, 0.94)), (25, (1.2, 0.95, 1.2), "snap"), (32, (1.05, 0.99, 1.05)), (40, (1, 1, 1)))
    c.rot("chest", K((0, (0, 0, 0)), (20, (-14, 0, 0)), (24, (-15, 0, 0)), (25, (-20, 0, 0), "snap"), (30, (-18, 0, 0)), (40, (0, 0, 0))))
    c.rot("neck", K((0, (0, 0, 0)), (20, (-30, 0, 0)), (25, (-32, 0, 0)), (30, (-30, 0, 0)), (40, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (20, (10, 0, 0)), (24, (12, 0, 0)), (25, (36, 0, 0), "snap"), (30, (28, 0, 0)), (40, (0, 0, 0))))
    arms_to(c,
            [(0, (0, 0, 0)), (20, (34, 0, 26)), (24, (36, 0, 28)), (25, (-170, 0, 8), "snap"), (30, (-168, 0, 8)), (40, (0, 0, 0))],
            [(0, (0, 0, 0)), (20, (-160, 0, 8)), (24, (-162, 0, 8)), (25, (-166, 0, 14)), (30, (-164, 0, 14)), (40, (0, 0, 0))],
            [(0, (0, 0, 0)), (20, (-64, 0, 0)), (24, (-66, 0, 0)), (25, (-4, 0, 0), "snap"), (40, (0, 0, 0))],
            [(0, (0, 0, 0)), (20, (-6, 0, 0)), (40, (0, 0, 0))])
    c.f("right_arm", "rotation", lambda t: (tremor(t, 17, 20, 24, 25, 1.8, 24), 0, tremor(t, 17, 20, 24, 25, 1.4, 19, 3)))
    return finish(c)


def anim_storm_dash():
    """storm_dash 11+7+14 = 32 (from stage 2): coils back, leaning away, the vortex swung forward under it, both arms
    drawn back (0-9), holds (10), lunges at 11: thrown forward along the dash, the right fist leading, the left arm
    swept back, the vortex streaming behind (11-16: the titan slides to the dash's end), rears up to brake, arms flung
    out (17-21), settles back into its stage-2 stance."""
    c = attack_clip("storm_dash", 11, 7, 14, ends=(8, 24))
    end = beat("attack.storm_dash", "dash_end", (16,))[0]
    body_to(c, [(0, (0, 0, 0)), (9, (0, 1.2, 4.0)), (10, (0, 1.3, 4.2)), (11, (0, -1.0, -7.0), "snap"), (end, (0, -1.2, -7.4)),
                (20, (0, 1.0, -1.0), "out"), (32, (0, 0, 0))],
            [(0, (0, 0, 0)), (9, (-12, 0, 0)), (10, (-13, 0, 0)), (11, (32, 0, 0), "snap"), (end, (34, 0, 0)), (20, (-8, 0, 0), "out"),
             (32, (0, 0, 0))])
    c.rot("vortex", K((0, (0, 0, 0)), (9, (14, 0, 0)), (11, (-30, 0, 0), "snap"), (end, (-32, 0, 0)), (20, (12, 0, 0), "out"), (32, (0, 0, 0))))
    swirl(c, (0, (1, 1, 1)), (9, (1.08, 0.94, 1.08)), (11, (0.88, 1.22, 0.88), "snap"), (end, (0.86, 1.24, 0.86)), (20, (1.12, 0.94, 1.12)),
          (32, (1, 1, 1)))
    c.rot("chest", K((0, (0, 0, 0)), (9, (-8, 0, 0)), (11, (6, 0, 0), "snap"), (end, (6, 0, 0)), (20, (-4, 0, 0)), (32, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 11, 12, end, end + 2, 1.0, 21), tremor(t, 11, 12, end, end + 2, 0.8, 17, 4), 0))
    c.rot("neck", K((0, (0, 0, 0)), (9, (10, 0, 0)), (11, (-30, 0, 0), "snap"), (end, (-32, 0, 0)), (20, (4, 0, 0)), (32, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (9, (6, 0, 0)), (11, (30, 0, 0), "snap"), (end, (28, 0, 0)), (22, (10, 0, 0)), (32, (0, 0, 0))))
    arms_to(c,
            [(0, (0, 0, 0)), (9, (40, 0, 26)), (10, (42, 0, 26)), (11, (-120, 0, 6), "snap"), (end, (-122, 0, 6)), (20, (-40, 0, 52), "out"),
             (32, (0, 0, 0))],
            [(0, (0, 0, 0)), (9, (40, 0, 26)), (10, (42, 0, 26)), (11, (48, 0, 14), "snap"), (end, (50, 0, 14)), (20, (-40, 0, 52), "out"),
             (32, (0, 0, 0))],
            [(0, (0, 0, 0)), (9, (-40, 0, 0)), (11, (-6, 0, 0), "snap"), (end, (-6, 0, 0)), (20, (-30, 0, 0)), (32, (0, 0, 0))],
            [(0, (0, 0, 0)), (9, (-40, 0, 0)), (11, (-20, 0, 0), "snap"), (end, (-20, 0, 0)), (20, (-30, 0, 0)), (32, (0, 0, 0))])
    return finish(c)


def anim_chain_lightning():
    return aimed(_chain_lightning, 16, CHAIN_HAND)


def _chain_lightning(shift):
    """chain_lightning 16+47+12 = 75 (from stage 2): draws the right hand back by its shoulder, fingers spread and
    crackling, the left arm out before it, the trunk turned (0-13), holds (14-15), thrusts the hand out at the target
    at 16 (the bolt leaves it at CHAIN_HAND), holds it out, the hand jolting as the bolt leaps on (the leaps), the trunk
    following the chain round (16-62), recovers into its stage-2 stance."""
    c = attack_clip("chain_lightning", 16, 47, 12, ends=(10, 64))
    leaps = beat("attack.chain_lightning", "leaps", (16, 31, 46, 61))
    kick = lambda t: sum(pulse(t, k, 1, 5) for k in leaps)
    chan = lambda t: env(t, tk(16), tk(20), tk(60), tk(64))
    body_to(c, [(0, (0, 0, 0)), (13, (0, 1.0, 1.6)), (15, (0, 1.1, 1.7)), (16, (0, 0, -1.2), "snap"), (62, (0, 0.4, -1.0)), (75, (0, 0, 0))],
            [(0, (0, 0, 0)), (13, (-6, 16, 0)), (15, (-6, 17, 0)), (16, (6, -10, 0), "snap"), (62, (4, -6, 0)), (75, (0, 0, 0))])
    swirl(c, (0, (1, 1, 1)), (13, (1.04, 0.98, 1.04)), (16, (1.18, 0.92, 1.18), "snap"), (62, (1.1, 0.96, 1.1)), (75, (1, 1, 1)))
    c.rot("chest", K((0, (0, 0, 0)), (13, (-8, 22, 0)), (15, (-8, 23, 0)), (16, (8, -14, 0), "snap"), (62, (6, -10, 0)), (75, (0, 0, 0))))
    # the trunk follows the chain round as it leaps (a sweep from leap to leap) and jolts with each leap
    c.f("chest", "rotation", lambda t: (-3 * kick(t), 8 * math.sin(TAU * (t - tk(16)) / tk(30)) * chan(t), 0))
    c.rot("neck", K((0, (0, 0, 0)), (13, (-6, -24, 0)), (15, (-6, -25, 0)), (16, (-8, 12, 0), "snap"), (62, (-8, 8, 0)), (75, (0, 0, 0))))
    c.f("neck", "rotation", lambda t: (0, -6 * math.sin(TAU * (t - tk(16)) / tk(30)) * chan(t), 0))
    c.rot("jaw", K((0, (0, 0, 0)), (13, (8, 0, 0)), (16, (26, 0, 0), "snap"), (62, (18, 0, 0)), (75, (0, 0, 0))))
    c.f("jaw", "rotation", lambda t: (8 * kick(t), 0, 0))
    out = solve(c, 16, -1, np.asarray(CHAIN_HAND) + shift, (-88, 0, -4, -6), where="front", verify=False)
    c.rot("right_arm", K((0, (0, 0, 0)), (13, (34, 0, 40)), (15, (36, 0, 42)), (16, tuple(out.arm), "snap"), (62, tuple(out.arm)), (75, (0, 0, 0))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (13, (-104, 0, 0)), (15, (-106, 0, 0)), (16, tuple(out.fore), "snap"), (62, tuple(out.fore)),
                             (75, (0, 0, 0))))
    c.f("right_arm", "rotation", lambda t: (-6 * kick(t) + tremor(t, 10, 13, 15, 16, 1.6, 24), 0, tremor(t, 10, 13, 15, 16, 1.2, 19, 2)))
    c.rot("left_arm", K((0, (0, 0, 0)), (13, M((-58, 0, 12), 1)), (16, M((-14, 0, 34), 1), "snap"), (62, M((-12, 0, 32), 1)), (75, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (13, (-48, 0, 0)), (16, (-30, 0, 0), "snap"), (62, (-30, 0, 0)), (75, (0, 0, 0))))
    return finish(c)


def anim_static_field():
    """static_field 25+3+14 = 42 (from stage 2): rises, arms spread low to its sides, palms down, fingers crackling, the
    vortex swelling (0-20), the charge building in a tremor (21-24), slams both palms down at 25 (the fields spark into
    being under the players), drops with them, holds (25-28), recovers into its stage-2 stance."""
    c = attack_clip("static_field", 25, 3, 14, ends=(8, 30))
    body_to(c, [(0, (0, 0, 0)), (20, (0, 3.4, 0)), (24, (0, 3.8, 0)), (25, (0, -1.6, -0.4), "snap"), (28, (0, -1.4, -0.4)), (42, (0, 0, 0))],
            [(0, (0, 0, 0)), (20, (-4, 0, 0)), (24, (-5, 0, 0)), (25, (8, 0, 0), "snap"), (28, (7, 0, 0)), (42, (0, 0, 0))])
    swirl(c, (0, (1, 1, 1)), (20, (1.22, 0.9, 1.22)), (24, (1.26, 0.88, 1.26)), (25, (1.4, 0.8, 1.4), "snap"), (32, (1.1, 0.97, 1.1)),
          (42, (1, 1, 1)))
    c.rot("chest", K((0, (0, 0, 0)), (20, (-6, 0, 0)), (24, (-7, 0, 0)), (25, (16, 0, 0), "snap"), (28, (14, 0, 0)), (42, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 16, 21, 24, 25, 1.4, 22), tremor(t, 16, 21, 24, 25, 1.0, 18, 3), 0))
    c.rot("neck", K((0, (0, 0, 0)), (20, (6, 0, 0)), (25, (-6, 0, 0), "snap"), (28, (-6, 0, 0)), (42, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (20, (10, 0, 0)), (24, (12, 0, 0)), (25, (30, 0, 0), "snap"), (30, (18, 0, 0)), (42, (0, 0, 0))))
    sym(c, "{}_arm", (0, (0, 0, 0)), (20, (-26, 0, 48), "io"), (24, (-28, 0, 50)), (25, (-52, 0, 24), "snap"), (28, (-50, 0, 24)),
        (42, (0, 0, 0), "io"))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (20, (-30, 0, 0)), (24, (-32, 0, 0)), (25, (-12, 0, 0), "snap"), (28, (-12, 0, 0)), (42, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((tremor(t, 14, 20, 24, 25, 1.8, 24, s), 0, tremor(t, 14, 20, 24, 25, 1.4, 21, s + 3)), s))
        c.f(f"{nm}_forearm", "rotation", lambda t, s=s: (tremor(t, 14, 20, 24, 25, 2.4, 27, s + 1), 0, 0))
    return finish(c)


def anim_tempest():
    """tempest (ultimate) 12+70+14 = 96 (stage 3): curls into itself, arms crossed over its chest, the vortex drawn in
    (0-10), bursts open at 12, arms flung wide and up, arched back roaring (the ring spreads), then rides the storm, its
    arms outstretched, the trunk sweeping slowly round as the ring runs out, crackling, a jolt with each volley of bolts
    (every 6 ticks), to the ring's end (81); settles back into its stage-3 stance."""
    c = attack_clip("tempest", 12, 70, 14, ends=(8, 84))
    end = beat("attack.tempest", "ring_end", (81,))[0]
    volleys = list(range(12, end + 1, 6))
    kick = lambda t: sum(pulse(t, k, 1, 4) for k in volleys)
    chan = lambda t: env(t, tk(12), tk(18), tk(end - 4), tk(end))
    om = lambda t: TAU * (t - tk(12)) / tk(24)
    body_to(c, [(0, (0, 0, 0)), (10, (0, -1.6, 0.6)), (11, (0, -1.7, 0.6)), (12, (0, 4.6, 0), "snap"), (end, (0, 5.0, 0)), (96, (0, 0, 0))],
            [(0, (0, 0, 0)), (10, (14, 0, 0)), (11, (15, 0, 0)), (12, (-10, 0, 0), "snap"), (end, (-6, 0, 0)), (96, (0, 0, 0))])
    c.f("body", "rotation", lambda t: (0, 10 * math.sin(om(t)) * chan(t), 3 * math.cos(om(t)) * chan(t)))
    c.f("body", "position", lambda t: (0, 0.6 * math.sin(2 * om(t)) * chan(t), 0))
    swirl(c, (0, (1, 1, 1)), (10, (0.82, 1.08, 0.82)), (11, (0.8, 1.09, 0.8)), (12, (1.45, 1.1, 1.45), "snap"), (end, (1.4, 1.08, 1.4)),
          (96, (1, 1, 1)))
    c.rot("chest", K((0, (0, 0, 0)), (10, (18, 0, 0)), (11, (19, 0, 0)), (12, (-16, 0, 0), "snap"), (end, (-10, 0, 0)), (96, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (-3 * kick(t) + tremor(t, 4, 10, 11, 12, 1.6, 22) + tremor(t, 12, 16, end - 4, end, 0.8, 17, 2), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (10, (8, 0, 0)), (12, (-26, 0, 0), "snap"), (end, (-22, 0, 0)), (96, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (10, (4, 0, 0)), (12, (40, 0, 0), "snap"), (end, (34, 0, 0)), (96, (0, 0, 0))))
    c.f("jaw", "rotation", lambda t: (5 * kick(t), 0, 0))
    sym(c, "{}_arm", (0, (0, 0, 0)), (10, (-72, 0, -18), "io"), (11, (-74, 0, -20)), (12, (-30, 0, 112), "snap"), (20, (-22, 0, 94)),
        (end, (-24, 0, 90)), (96, (0, 0, 0), "io"))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (10, (-96, 0, 0)), (11, (-98, 0, 0)), (12, (-10, 0, 0), "snap"), (20, (-16, 0, 0)), (end, (-18, 0, 0)),
        (96, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((10 * math.sin(om(t) + (0 if s < 0 else math.pi)) * chan(t) - 4 * kick(t)
                                                        + tremor(t, 4, 10, 11, 12, 1.6, 24, s), 0, 4 * math.cos(om(t)) * chan(t)), s))
    return finish(c)


def anim_eye_of_storm():
    """eye_of_storm 15+50+14 = 79 (stage 3): raises both arms high and wide, gathering the storm round it, rising (0-12),
    holds (13-14), sweeps them out wide at 15 (the wall rises at the storm's edge), then draws them slowly in toward
    itself, clawing, as the wall closes on the eye, leaning over it, until its hands come together before it as the
    wall reaches the eye (62); recovers into its stage-3 stance."""
    c = attack_clip("eye_of_storm", 15, 50, 14, ends=(10, 66))
    end = beat("attack.eye_of_storm", "wall_end", (62,))[0]
    claws = list(range(19, end, 8))
    pull = lambda t: sum(pulse(t, k, 2, 5) for k in claws)
    body_to(c, [(0, (0, 0, 0)), (12, (0, 3.2, 0.4)), (14, (0, 3.3, 0.4)), (15, (0, 2.0, 0), "snap"), (end, (0, 0.4, -0.6)), (79, (0, 0, 0))],
            [(0, (0, 0, 0)), (12, (-8, 0, 0)), (14, (-9, 0, 0)), (15, (2, 0, 0), "snap"), (end, (14, 0, 0)), (79, (0, 0, 0))])
    swirl(c, (0, (1, 1, 1)), (12, (1.2, 0.95, 1.2)), (15, (1.5, 0.9, 1.5), "snap"), (end, (1.1, 1.0, 1.1)), (79, (1, 1, 1)))
    c.rot("chest", K((0, (0, 0, 0)), (12, (-12, 0, 0)), (14, (-13, 0, 0)), (15, (4, 0, 0), "snap"), (end, (16, 0, 0)), (79, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (2 * pull(t) + tremor(t, 15, 20, end - 4, end, 0.8, 18), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (12, (-24, 0, 0)), (15, (-10, 0, 0), "snap"), (end, (-22, 0, 0)), (79, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (12, (14, 0, 0)), (15, (34, 0, 0), "snap"), (end, (26, 0, 0)), (end + 2, (36, 0, 0)), (79, (0, 0, 0))))
    sym(c, "{}_arm", (0, (0, 0, 0)), (12, (-150, 0, -30), "io"), (14, (-152, 0, -32)), (15, (-16, 0, 88), "snap"), (38, (-52, 0, 62)),
        (end, (-86, 0, 8)), (79, (0, 0, 0), "io"))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (12, (-14, 0, 0)), (15, (-10, 0, 0), "snap"), (38, (-26, 0, 0)), (end, (-40, 0, 0)), (79, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_forearm", "rotation", lambda t: (-10 * pull(t), 0, 0))
    return finish(c)


# ------------------------------------------------------------------------------------------------ scenes

def anim_stagger():
    """stagger (50): knocked back (0-4), slumps: sinks low, the trunk folded forward, head hanging, arms dangling, the
    vortex sputtering small and lopsided (4-38, heaving), shakes it off and rises back into its hover (38-50)."""
    assert TIMINGS.scene("stagger") == 50, "stagger: authored for 50 ticks"
    c = Clip("stagger", tk(TIMINGS.scene("stagger")))
    breathe = lambda t: math.sin(TAU * (t - tk(12)) / 0.8) * env(t, tk(12), tk(16), tk(34), tk(40))
    body_to(c, [(0, (0, 0, 0)), (4, (0, 1.0, 2.4), "out"), (12, (0, -6.0, 0.6)), (38, (0, -5.6, 0.6)), (48, (0, -0.3, 0)), (50, (0, 0, 0))],
            [(0, (0, 0, 0)), (4, (-12, 0, 0), "out"), (12, (10, 4, 3)), (38, (10, 4, 3)), (48, (1, 0, 0)), (50, (0, 0, 0))])
    c.f("body", "position", lambda t: (0, -0.6 * breathe(t), 0))
    c.rot("vortex", K((0, (0, 0, 0)), (4, (10, 0, 0)), (12, (8, 0, -10)), (38, (6, 0, -8)), (46, (-4, 0, 0)), (50, (0, 0, 0))))
    c.f("vortex", "rotation", lambda t: (4 * math.sin(TAU * t / 0.55) * env(t, tk(10), tk(14), tk(34), tk(40)), 0,
                                         5 * math.sin(TAU * t / 0.7 + 1) * env(t, tk(10), tk(14), tk(34), tk(40))))
    swirl(c, (0, (1, 1, 1)), (4, (1.1, 0.95, 1.1), "out"), (12, (0.78, 0.84, 0.78)), (38, (0.8, 0.86, 0.8)), (46, (1.06, 1.0, 1.06)), (50, (1, 1, 1)))
    c.rot("chest", K((0, (0, 0, 0)), (4, (-16, -6, 0), "out"), (12, (26, 6, -4)), (38, (24, 6, -4)), (48, (2, 0, 0)), (50, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (-4 * breathe(t), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (4, (-18, 0, 0), "out"), (12, (14, 0, -6)), (38, (12, 0, -6)), (42, (-4, 0, 0)), (50, (0, 0, 0))))
    c.rot("head", K((0, (0, 0, 0)), (4, (-6, 0, 0), "out"), (12, (10, 0, 0)), (38, (8, 0, 0)), (44, (0, 0, 0)), (50, (0, 0, 0))))
    c.f("neck", "rotation", lambda t: (2 * breathe(t), 7 * math.sin(TAU * (t - tk(20)) / 1.1) * env(t, tk(20), tk(26), tk(34), tk(40)), 0))
    c.rot("jaw", K((0, (0, 0, 0)), (4, (30, 0, 0), "out"), (12, (16, 0, 0)), (38, (14, 0, 0)), (50, (0, 0, 0))))
    c.f("jaw", "rotation", lambda t: (6 * (0.5 + 0.5 * breathe(t)) * env(t, tk(12), tk(16), tk(34), tk(40)), 0, 0))
    sym(c, "{}_arm", (0, (0, 0, 0)), (4, (30, 0, 40), "out"), (12, (-8, 0, 2)), (38, (-6, 0, 2)), (48, (-4, 0, 0)), (50, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (4, (-20, 0, 0)), (12, (-8, 0, 0)), (38, (-8, 0, 0)), (50, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((3 * breathe(t) * (1 if s < 0 else 0.7), 0, 0), s))
    return finish(c)


def _transition(name, frm, to, call, roar):
    """phase2 / phase3 (70 ticks): from stage ``frm``'s posture into stage ``to``'s. Jolted (0-3), it curls in gathering
    the charge, fists at its chest, the vortex drawn in (3-12), calls the lightning down at ``call``: arms thrust up to
    the sky (StormTitan: stage 2's rods rise round it from here, each with a bolt; stage 3's bolts strike round it),
    holds and roars (``roar``: its keys), and settles into the new posture by 60; the new parts grow out over its first
    second (the renderer), the clip sells it."""
    assert TIMINGS.scene("transition", "cinematic") == 70, f"{name}: authored for a 70-tick stage change"
    c = Clip(name, tk(TIMINGS.scene("transition", "cinematic")))
    a, b = POSE[frm], POSE[to]
    S = call
    up = lambda v, dy: (v[0], v[1] + dy, v[2])
    c.pos("body", K((0, a["lift"]), (3, up(a["lift"], 1.0), "out"), (S - 2, up(a["lift"], -1.6)), (S, up(b["lift"], 3.0), "snap"),
                    *roar["lift"], (60, b["lift"]), (70, b["lift"])))
    for bone, curl, burst in (("body", (10, 0, 0), (-10, 0, 0)), ("vortex", (8, 0, 0), (-6, 0, 0)), ("chest", (16, 0, 0), (-18, 0, 0)),
                              ("neck", (10, 0, 0), (-28, 0, 0)), ("jaw", (4, 0, 0), (38, 0, 0))):
        c.rot(bone, K((0, a[bone]), (3, (24, 0, 0) if bone == "jaw" else (-8, 0, 0), "out"), (S - 2, curl), (S, burst, "snap"), *roar[bone],
                      (60, b[bone]), (70, b[bone])))
    c.rot("head", K((0, (0, 0, 0)), (3, (-6, 0, 0), "out"), (S - 2, (6, 0, 0)), (S, (-8, 0, 0), "snap"), (44, (-6, 0, 0)), (60, (0, 0, 0)), (70, (0, 0, 0))))
    c.scl("vortex", K((0, a["swirl"]), (S - 2, (0.85, 1.05, 0.85)), (S, (1.45, 1.08, 1.45), "snap"), (44, (1.35, 1.06, 1.35)), (60, b["swirl"]),
                      (70, b["swirl"])))
    trem = lambda t: tremor(t, S, S + 1, 44, 50, 1.0, 20)
    c.f("chest", "rotation", lambda t: (1.6 * trem(t) + tremor(t, 3, 8, S - 2, S, 1.2, 23), shake(t, 16, 0.8, 3) * env(t, tk(S), tk(S + 1), tk(42), tk(48)), 0))
    c.f("neck", "rotation", lambda t: (shake(t, 21, 1.2, 5) * env(t, tk(20), tk(24), tk(42), tk(48)), 0,
                                       shake(t, 17, 0.9, 1) * env(t, tk(20), tk(24), tk(42), tk(48))))
    for (s, nm), arm, fore in (((-1, "right"), "rarm", "rfore"), ((1, "left"), "larm", "lfore")):
        c.rot(f"{nm}_arm", K((0, M(a[arm], s)), (3, M((-20, 0, 40), s), "out"), (S - 2, M((-74, 0, -18), s)), (S, M(roar.get("call", (-166, 0, -16)), s), "snap"),
                             *[(k[0], M(k[1], s)) + tuple(k[2:]) for k in roar["arm"]], (60, M(b[arm], s)), (70, M(b[arm], s))))
        c.rot(f"{nm}_forearm", K((0, a[fore]), (3, (-30, 0, 0)), (S - 2, (-112, 0, 0)), (S, (-8, 0, 0), "snap"), *roar["fore"],
                                 (60, b[fore]), (70, b[fore])))
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((1.6 * shake(t, 23, 1.0, s) * env(t, tk(S), tk(S + 2), tk(42), tk(48))
                                                       + tremor(t, 3, 8, S - 2, S, 1.4, 25, s), 0, 0), s))
    return finish(c)


def anim_phase2():
    """phase2: jolted (0-3), curls in gathering the charge (3-12), thrusts both arms to the sky at 14 calling the
    lightning down (the rods rise round it, each with a bolt), holds them there trembling, roaring (14-44), and sinks
    into the stage-2 stance, fists raised before it."""
    S = TIMINGS.beat("phase2", "call")[0]
    return _transition("phase2", 0, 1, S, dict(
        lift=[(24, (0, 4.6, 0)), (44, (0, 4.2, 0))],
        body=[(24, (-8, 0, 0)), (44, (-6, 0, 0))],
        vortex=[(24, (-4, 0, 0)), (44, (-4, 0, 0))],
        chest=[(24, (-16, 0, 0)), (44, (-12, 0, 0))],
        neck=[(24, (-28, 0, 0)), (44, (-24, 0, 0))],
        jaw=[(24, (40, 0, 0)), (42, (36, 0, 0))],
        arm=[(24, (-162, 0, -20)), (44, (-158, 0, -22))],
        fore=[(24, (-10, 0, 0)), (44, (-14, 0, 0))]))


def anim_phase3():
    """phase3: jolted as the halo and the thunderheads break out (0-3), curls in tighter (3-12), flings its arms up at 14
    calling the lightning down round it, then spreads them wide and roars down at the challenger (24-44), and settles
    into the stage-3 posture, hunched over the storm, arms spread."""
    S = TIMINGS.beat("phase3", "call")[0]
    return _transition("phase3", 1, 2, S, dict(
        lift=[(24, (0, 6.0, 0.4)), (44, (0, 5.6, 0.4))],
        body=[(24, (2, 0, 0)), (44, (6, 0, 0))],
        vortex=[(24, (-8, 0, 0)), (44, (-8, 0, 0))],
        chest=[(24, (-6, 0, 0)), (44, (4, 0, 0))],
        neck=[(24, (-30, 0, 0)), (44, (-22, 0, 0))],
        jaw=[(24, (44, 0, 0)), (42, (42, 0, 0))],
        call=(-6, 0, 156),
        arm=[(24, (-26, 0, 92)), (44, (-34, 0, 70))],
        fore=[(24, (-14, 0, 0)), (44, (-30, 0, 0))]))


def anim_intro():
    """intro (120): asleep in a knot of its storm: hunched low, arms wrapped round itself, head bowed, the vortex drawn
    in small (0-11); lightning strikes it at 12 (a jolt), it bursts up out of the cloud at 16 (StormTitan#onIntro flings
    the cloud apart), arms flung wide, chest to the sky (16-26), settles into its hover by 38 (the veterans' 40-tick
    intro ends here), raises both arms high, gathering the storm, roaring (44-80), claps its hands over its head at 84
    (thunder: bolts strike round it), glares down at the challenger (90-108), settles (108-120)."""
    assert (TIMINGS.scene("intro", "cinematic"), TIMINGS.scene("intro", "veteran")) == (120, 40), "intro: authored for 120 / 40"
    c = Clip("intro", tk(TIMINGS.scene("intro", "cinematic")))
    ST = TIMINGS.beat("intro", "strike")[0]
    W = TIMINGS.beat("intro", "wake")[0]
    CL = TIMINGS.beat("intro", "clap")[0]
    assert ST < W < 26 and 80 < CL < 104, "intro: struck, then awake before the rise; the clap after the gathering"
    jolt = lambda t: pulse(t, ST, 1, 4)
    body_to(c, [(0, (0, -8.0, 1.0)), (ST - 1, (0, -8.2, 1.0)), (ST + 1, (0, -7.0, 1.0), "snap"), (W - 1, (0, -7.4, 1.0)), (W + 3, (0, 2.4, -0.4), "out"),
                (30, (0, 1.0, 0)), (38, (0, 0.3, 0)), (44, (0, 0.6, 0)), (78, (0, 2.6, 0)), (CL - 1, (0, 2.8, 0)), (CL, (0, 1.0, 0), "snap"),
                (96, (0, 0.6, -0.4)), (110, (0, 0.2, 0)), (120, (0, 0, 0))],
            [(0, (16, 0, 0)), (W - 1, (16, 0, 0)), (W + 3, (-14, 0, 0), "out"), (30, (-4, 0, 0)), (38, (0, 0, 0)), (44, (-2, 0, 0)), (78, (-6, 0, 0)),
             (CL - 1, (-7, 0, 0)), (CL, (5, 0, 0), "snap"), (96, (7, 0, 0)), (110, (2, 0, 0)), (120, (0, 0, 0))])
    c.rot("vortex", K((0, (26, 0, 0)), (W - 1, (26, 0, 0)), (W + 3, (-10, 0, 0), "out"), (30, (2, 0, 0)), (38, (0, 0, 0)), (120, (0, 0, 0))))
    swirl(c, (0, (0.55, 0.7, 0.55)), (ST - 1, (0.56, 0.7, 0.56)), (ST + 1, (0.66, 0.74, 0.66), "snap"), (W - 1, (0.6, 0.72, 0.6)),
          (W + 3, (1.35, 1.1, 1.35), "out"), (30, (1.05, 1.0, 1.05)), (40, (1, 1, 1)), (78, (1.2, 1.0, 1.2)), (CL, (1.38, 0.92, 1.38), "snap"),
          (100, (1.05, 1.0, 1.05)), (120, (1, 1, 1)))
    c.rot("chest", K((0, (24, 0, 0)), (W - 1, (24, 0, 0)), (W + 3, (-20, 0, 0), "out"), (30, (-6, 0, 0)), (38, (0, 0, 0)), (48, (-10, 0, 0)),
                     (78, (-14, 0, 0)), (CL - 1, (-15, 0, 0)), (CL, (10, 0, 0), "snap"), (96, (8, 0, 0)), (110, (2, 0, 0)), (120, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (-6 * jolt(t) + tremor(t, 44, 52, 76, 80, 1.2, 18), tremor(t, 0, 4, ST - 2, W, 0.8, 9, 2), 0))
    c.rot("neck", K((0, (18, 0, 0)), (W - 1, (18, 0, 0)), (W + 3, (-26, 0, 0), "out"), (30, (-10, 0, 0)), (38, (0, 0, 0)), (48, (-22, 0, 0)),
                    (78, (-26, 0, 0)), (CL, (-8, 0, 0), "snap"), (92, (6, 0, 0)), (108, (4, 0, 0)), (120, (0, 0, 0))))
    c.rot("head", K((0, (10, 0, 0)), (W - 1, (10, 0, 0)), (W + 3, (-8, 0, 0), "out"), (38, (0, 0, 0)), (48, (-6, 0, 0)), (78, (-8, 0, 0)),
                    (CL, (0, 0, 0)), (92, (4, 0, 0)), (108, (2, 0, 0)), (120, (0, 0, 0))))
    c.f("neck", "rotation", lambda t: (tremor(t, 48, 54, 74, 80, 1.4, 21, 5), 0, tremor(t, 48, 54, 74, 80, 1.0, 17, 1)))
    c.rot("jaw", K((0, (0, 0, 0)), (W - 1, (2, 0, 0)), (W + 3, (36, 0, 0), "out"), (26, (20, 0, 0)), (38, (6, 0, 0)), (48, (40, 0, 0)),
                   (76, (38, 0, 0)), (CL - 1, (14, 0, 0)), (CL, (28, 0, 0), "snap"), (96, (10, 0, 0)), (120, (0, 0, 0))))
    # the clap over its head (solved: the inner sides of the hands meet above it)
    claps = {s: rk.solve(rig(), c, tk(CL), f"{nm}_arm", f"{nm}_forearm", (13.5 * s, 21.0, -1.0), (0.3 * s, 75.0, -12.0),
                         M((-168, 0, -4), s) + (-20,), strict=2.0, label=f"{nm} hand",
                         follow=lambda a, s=s, nm=nm: rk.shrug_pos(rig(), f"{nm}_arm", s, a, *SHRUG)) for s, nm in SIDES}
    for s, nm in SIDES:
        r = claps[s]
        arm, fore = tuple(r.arm), tuple(r.fore)
        c.rot(f"{nm}_arm", K((0, M((-52, 0, -34), s)), (ST - 1, M((-52, 0, -36), s)), (W - 1, M((-54, 0, -36), s)), (W + 3, M((-36, 0, 96), s), "out"),
                             (30, M((-16, 0, 40), s)), (38, (0, 0, 0)), (44, M((-30, 0, 30), s)), (56, M((-156, 0, -24), s)), (78, M((-160, 0, -26), s)),
                             (CL - 1, M((-150, 0, -34), s)), (CL, arm, "snap"), (CL + 4, arm), (96, M((-26, 0, 16), s)), (108, M((-6, 0, 4), s)),
                             (120, (0, 0, 0))))
        c.rot(f"{nm}_forearm", K((0, (-112, 0, 0)), (W - 1, (-114, 0, 0)), (W + 3, (-18, 0, 0), "out"), (38, (0, 0, 0)), (56, (-20, 0, 0)),
                                 (78, (-24, 0, 0)), (CL - 1, (-30, 0, 0)), (CL, fore, "snap"), (CL + 4, fore), (96, (-16, 0, 0)), (120, (0, 0, 0))))
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((tremor(t, 56, 62, 76, 80, 1.6, 23, s) + 4 * jolt(t), 0, 0), s))
    return finish(c, ends="end")


def anim_death():
    """death (140, held): rocked by the blow (0-8), reels, the vortex faltering (8-24), lightning arcs out of it at 24 (a
    convulsion), it sinks, slumping, the vortex shrinking and guttering (24-72), rears up with its arms flung to the sky
    as the last bolt strikes it (80), hangs there arching back further as the charge builds, shuddering harder (80-93),
    gathers itself for a heartbeat (93-96: arms and chest drawn in) and blows apart at 96: the vortex rings fly out, the
    arms are flung off tumbling and fall, the head is thrown up and back, and all of it scatters, gone by 112. Removed
    at 140."""
    assert TIMINGS.scene("death", "cinematic") == 140, "death: authored for 140 ticks"
    c = Clip("death", tk(TIMINGS.scene("death", "cinematic")), loop="hold")
    A = TIMINGS.beat("death", "arcs")[0]
    LB = TIMINGS.beat("death", "last")[0]
    B = TIMINGS.beat("death", "burst")[0]
    assert 10 < A < 60 < LB < B and B + 16 < 140, "death: the beats must fit the clip"
    burst = lambda t: 0.0 if t <= tk(B) else tl.ease("out", (t - tk(B)) / tk(10))
    gone = lambda t: 1.0 if t <= tk(B + 4) else max(0.01, 1 - tl.ease("in", (t - tk(B + 4)) / tk(12)))
    body_to(c, [(0, (0, 0, 0)), (6, (0, 2.0, 2.0), "out"), (A - 1, (0, -1.0, 1.0)), (A + 2, (0, 0.8, 1.0), "snap"), (70, (0, -7.0, 0.8)),
                (LB - 2, (0, -7.4, 0.8)), (LB, (0, 1.6, 0), "snap"), (94, (0, 2.4, 0)), (140, (0, 2.4, 0))],
            [(0, (0, 0, 0)), (6, (-14, 0, 0), "out"), (A - 1, (6, 6, 4)), (A + 2, (-10, -4, -2), "snap"), (70, (18, 4, 6)), (LB - 2, (20, 4, 6)),
             (LB, (-16, 0, 0), "snap"), (94, (-14, 0, 0)), (140, (-14, 0, 0))])
    c.f("body", "rotation", lambda t: (tremor(t, LB, LB + 1, 92, 96, 2.0, 24), tremor(t, A, A + 1, A + 6, A + 12, 3.0, 22, 2), 0))
    c.rot("vortex", K((0, (0, 0, 0)), (6, (12, 0, 0), "out"), (A, (-6, 0, 8)), (70, (10, 0, -10)), (LB, (-8, 0, 0), "snap"), (140, (-8, 0, 0))))
    c.f("vortex", "rotation", lambda t: (5 * math.sin(TAU * t / 0.6) * env(t, tk(30), tk(40), tk(70), tk(78)), 0,
                                         6 * math.sin(TAU * t / 0.75 + 1) * env(t, tk(30), tk(40), tk(70), tk(78))))
    swirl(c, (0, (1, 1, 1)), (A, (0.9, 0.95, 0.9)), (70, (0.7, 0.8, 0.7)), (LB - 2, (0.68, 0.78, 0.68)), (LB, (1.12, 1.0, 1.12), "snap"),
          (B, (1.2, 1.0, 1.2)), (140, (1.2, 1.0, 1.2)))
    c.rot("chest", K((0, (0, 0, 0)), (6, (-20, 0, 0), "out"), (A - 1, (8, 0, 0)), (A + 2, (-14, 0, 0), "snap"), (70, (24, 0, 6)), (LB - 2, (26, 0, 6)),
                     (LB, (-20, 0, 0), "snap"), (94, (-18, 0, 0)), (140, (-18, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 30, 36, 64, 70, 0.8, 13) + tremor(t, LB, LB + 1, 92, 96, 2.4, 26), tremor(t, A, A + 1, A + 6, A + 12, 3, 23, 1), 0))
    c.rot("neck", K((0, (0, 0, 0)), (6, (-26, 0, 0), "out"), (A - 1, (2, 0, 0)), (A + 2, (-20, 0, 0), "snap"), (70, (16, 0, -6)), (LB - 2, (18, 0, -6)),
                    (LB, (-30, 0, 0), "snap"), (140, (-30, 0, 0))))
    c.rot("head", K((0, (0, 0, 0)), (6, (-8, 0, 0), "out"), (A + 2, (-6, 0, 0)), (70, (12, 0, 0)), (LB, (-10, 0, 0), "snap"), (140, (-10, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (6, (34, 0, 0), "out"), (A - 1, (12, 0, 0)), (A + 2, (36, 0, 0), "snap"), (70, (20, 0, 0)), (LB, (42, 0, 0), "snap"),
                   (140, (42, 0, 0))))
    sym(c, "{}_arm", (0, (0, 0, 0)), (6, (30, 0, 40), "out"), (A - 1, (-10, 0, 14)), (A + 2, (-60, 0, 70), "snap"), (70, (-8, 0, 8)),
        (LB - 2, (-6, 0, 6)), (LB, (-164, 0, -18), "snap"), (94, (-160, 0, -24)), (140, (-160, 0, -24)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (6, (-20, 0, 0)), (A + 2, (-10, 0, 0), "snap"), (70, (-6, 0, 0)), (LB, (-8, 0, 0), "snap"), (140, (-8, 0, 0)))
    # hung on the last bolt (80-94) it does not hold still: the charge builds, it arches further back, the arms strain
    # wider and the shudder grows; then it gathers itself for a heartbeat (93-96: arms and chest drawn in) and bursts
    strain = lambda t: env(t, tk(LB), tk(B - 3), tk(B - 1), tk(B), "in", "io")
    gather = lambda t: env(t, tk(B - 4), tk(B - 1), tk(B - 0.5), tk(B), "in", "io")
    c.f("chest", "rotation", lambda t: (-8 * strain(t) + 14 * gather(t) + tremor(t, LB, B - 6, B - 1, B, 1.0, 31) * (1 + 2 * strain(t)), 0, 0))
    c.f("neck", "rotation", lambda t: (-10 * strain(t) + 12 * gather(t), 0, 0))
    c.f("jaw", "rotation", lambda t: (10 * strain(t) - 20 * gather(t), 0, 0))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((12 * strain(t) + 70 * gather(t) + tremor(t, LB, B - 6, B - 1, B, 2.0, 29, s) * (1 + strain(t)),
                                                        0, -14 * strain(t) + 30 * gather(t)), s))
        c.f(f"{nm}_forearm", "rotation", lambda t: (-50 * gather(t), 0, 0))
    # blown apart at the burst: the rings fly out and down, the arms are flung off out and up, tumbling, and fall, the
    # head is thrown up and back spinning, the shoulder shards shoot away; everything scales away
    u = lambda t: max(0.0, t - tk(B))                       # seconds since the burst
    for i, nm in enumerate(RINGS):
        c.f(nm, "scale", lambda t, i=i: tuple(np.array([1 + (1.8 - 0.25 * i) * burst(t), 1 - 0.5 * burst(t), 1 + (1.8 - 0.25 * i) * burst(t)]) * gone(t)))
        c.f(nm, "position", lambda t, i=i: (0, -2.0 * i * burst(t), 0))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "position", lambda t, s=s: MP((-40 * u(t), 30 * u(t) - 60 * u(t) ** 2, -8 * u(t)), s))
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((150 * min(1.0, u(t) / 0.8), 0, 120 * min(1.0, u(t) / 0.8)), s))
        c.f(f"{nm}_forearm", "rotation", lambda t: (-80 * min(1.0, u(t) / 0.5), 0, 0))
    c.f("head", "position", lambda t: (0, 36 * u(t) - 50 * u(t) ** 2, 14 * u(t)))
    c.f("head", "rotation", lambda t: (-140 * min(1.0, u(t) / 0.8), 60 * min(1.0, u(t) / 0.8), 0))
    c.f("chest", "rotation", lambda t: (-30 * burst(t), 0, 0))
    c.f("body", "scale", lambda t: (gone(t),) * 3)
    for sh, sx in (("shard_right", -1), ("shard_left", 1)):
        c.pos(sh, K((0, (0, 0, 0)), (6, (0, 4, 0)), (LB, (0, 2, 0)), (B, (0, 2, 0)), (B + 10, (16 * sx, 20, 8), "out"), (140, (16 * sx, 20, 8))))
    return finish(c, ends="start")


# ------------------------------------------------------------------------------------------------ the set

# The bones that spin on their own (StormTitan.spinningBones): no clip keys their rotation.
SPINNING = RINGS + ("shard_right", "shard_left")


def anim_phase_legacy():
    """"phase": the 1.x stage-change clip, kept as the fallback the AI's grounding pulse names (unused by this boss).
    Its rings' whole turns are stripped (the spinning bones' rotation tracks): they spin on their own, and the pulse,
    should it ever play, must not unwind them (AnimationTests.spinningBonesAreNeverKeyed)."""
    from storm_titan import anim_phase
    c = anim_phase()
    for b in SPINNING:
        c.parts.pop((b, "rotation"), None)
    return c


def clips():
    return [anim_idle_p(0), anim_idle_p(1), anim_idle_p(2), anim_walk_p(0), anim_walk_p(1), anim_walk_p(2),
            anim_intro(), anim_phase2(), anim_phase3(), anim_death(), anim_stagger(), anim_phase_legacy(),
            anim_lightning_call(), anim_wind_gust(), anim_thunder_clap(), anim_thunder_spear(), anim_sky_bolt(),
            anim_storm_dash(), anim_chain_lightning(), anim_static_field(), anim_tempest(), anim_eye_of_storm()]


# Key ticks per clip for the sheets (animkit.sheet) and the stage the clip plays in: an attack's in server ticks (the
# timing table's), shown at the clip tick that plays then; a scene's or loop's in clip ticks.
SHEETS = {
    "idle": (1, "0:base,15:,30:,45:"),
    "idle_p2": (2, "0:base,12:,24:,36:"),
    "idle_p3": (3, "0:base,8:,16:,24:"),
    "walk": (1, "0:,8:,16:,24:"),
    "walk_p2": (2, "0:,7:,14:,21:"),
    "walk_p3": (3, "0:,6:,12:,18:"),
    "intro": (1, "0:knot,11:,12:STRIKE,16:WAKE,22:,30:,40:risen (veteran end),60:gather,78:,84:CLAP,96:glare,120:end"),
    "phase2": (2, "0:start,3:jolt,12:curl,14:CALL,20:,30:roar,44:hold,52:,60:settled,70:end=idle_p2"),
    "phase3": (3, "0:start,3:jolt,12:curl,14:CALL,20:,30:roar,44:hold,52:,60:settled,70:end=idle_p3"),
    "death": (1, "0:blow,6:rocked,23:,24:ARCS,30:,50:sinking,72:slumped,80:LAST BOLT,90:,96:BURST,100:,106:,112:gone"),
    "stagger": (1, "0:hit,4:rocked,12:slumped,26:heaving,40:rising,50:end"),
    "attack.lightning_call": (1, "0:start,10:,18:raised,24:,25:IMPACT call,28:,34:,40:end"),
    "attack.wind_gust": (1, "0:start,6:,11:drawn,13:,14:IMPACT gust,17:,24:,30:end"),
    "attack.thunder_clap": (1, "0:start,6:,12:wide,15:,16:IMPACT clap,19:,24:,30:end"),
    "attack.thunder_spear": (1, "0:start,6:,11:drawn,13:,14:IMPACT throw,17:,22:burst,28:,36:end"),
    "attack.sky_bolt": (1, "0:start,10:,20:aim,24:,25:IMPACT bolt,28:,34:,40:end"),
    "attack.storm_dash": (2, "0:start,5:,9:coiled,10:,11:IMPACT lunge,14:,16:dash end,20:brake,26:,32:end"),
    "attack.chain_lightning": (2, "0:start,8:,13:drawn,15:,16:IMPACT,24:,31:leap,40:,46:leap,61:leap,68:,75:end"),
    "attack.static_field": (2, "0:start,10:,20:charged,24:,25:IMPACT slam,28:,34:,42:end"),
    "attack.tempest": (3, "0:start,6:,10:curled,11:,12:IMPACT burst,18:,30:,45:,60:,81:ring end,88:,96:end"),
    "attack.eye_of_storm": (3, "0:start,6:,12:gather,14:,15:IMPACT sweep,25:,38:,50:,62:wall end,70:,79:end"),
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
        out.append(sheet.sheet(FAMILY, NAME, n, keys, stage=stage, views=views, scale=3.0, frame=(110, 100)))
    return out


if __name__ == "__main__":
    import sys
    write()
    for p in sheets(sys.argv[1:] or None):
        print(p)
