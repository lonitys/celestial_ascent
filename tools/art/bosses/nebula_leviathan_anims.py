"""Nebula Leviathan animation set (boss overhaul 2.0), authored to the gameplay timings of stars/NebulaLeviathan.java,
read from its timings file (tools/art/timings/nebula_leviathan.json; docs/bosses2/FROST-PILOT-NOTES.md, "Animations",
explains the workflow; the Astral Seraph's astral_seraph_anims.py is the worked example of a flier).

A flier with a serpent body: no legs. Its loops hover ("idle", "idle_p2", "idle_p3") and swim through the air ("fly",
"fly_p2", "fly_p3"). The body is a chain of ten elements (``CHAIN``: body, seg1 ... seg8, tail) under which hang the
neck, head and jaw at the front and the fan at the back. Every chain rotation here is an **offset from the rest pose**
(the model's bones carry the rest S-curve), so 0 is the rest pose; a travelling wave is written as its offset from its
own phase 0 (``rel_wave``), so every loop starts exactly on its stage's base pose.

Attack keys are written in server ticks (``K``/``T``: tick 0 = the attack's first tick, impact = windup ticks), as the
timing table reads; ``attack_clip`` (animkit.attacks, the shared timing contract) checks those windows against Java's and
bakes the clip ``lead`` ticks earlier (animkit.clip.Retime), since GeckoLib shows an attack clip that late.

**A posture per stage.** The leviathan's "main" controller blends 5 ticks (``animTransition()`` 5), so unlike the
seraph it can change posture with the stage (spec section 3): stage 1 hovers in its rest S-curve; stage 2 is alert, the
front of its body raised, its frills and fins spread, its jaw parted; stage 3 enraged, reared higher, its jaw open in a
snarl, frills and fins flared wide (``POSE``). Loops start on their stage's base pose, the stage changes end on the new
one, and the stage-2/3-only attacks start and end on theirs (``stage_base``, weighted by the contract's stage weight).

Scene clips (their lengths and beats from the timings file too): intro (120 ticks: it uncoils out of a nebula rift;
near the base pose by tick 38, before the veterans' 40-tick intro cuts it), phase2/phase3 (70: its star-pattern scales
flare on the beat ``flare``), death (140, held: death throes, it goes slack and unravels into stardust, tail first, each
part on its ``unravel`` beat, where Java's dust points say), stagger (50). They are not retimed: Java times what it does
around them to the clip (CelestialBoss.sceneTickOf).
"""
import math
import os

import numpy as np

import geo_preview as gp
import stage_preview as sp
import bosslib as tl
import nebula_leviathan as nl
import euler_local
from animkit import attacks
from animkit import euler
from animkit import rig as rk
from animkit import timings
from animkit.clip import Clip, Track, ease, env, shake, tk
from animkit.family import Family

NAME = "nebula_leviathan"
FAMILY = Family.of(gp, sp, tl)
# Java's timings (tools/art/timings/nebula_leviathan.json, exported from NebulaLeviathan and checked by TimingsTests).
TIMINGS = timings.load(NAME)

TAU = 2 * math.pi
SIDES = ((-1, "right"), (1, "left"))
CHAIN = nl.CHAIN
NCH = nl.NCH
IDLE_YA, IDLE_PA = nl.IDLE_YA, nl.IDLE_PA
# Each chain element's length along its axis (model pixels): the body's box reaches 8 forward and back of its pivot,
# a segment's from its pivot back.
SEG_LEN = {"body": 16, **{s[0]: s[2] for s in nl.SEGS}}
# How much of a curl (a yaw that coils the body round to one side) each chain element takes: more toward the tail.
CURL_W = [0.0, 0.75, 0.85, 0.95, 1.0, 1.05, 1.1, 1.15, 1.2, 1.25]
_RIG = {}

# animkit.check's bone groups for this model (python tools/art/animkit/check.py nebula_leviathan): a coiling body can
# pass through itself, so the head is checked against the body further back, and the front against the back.
CHECK = {
    "groups": {
        "head": ("neck", "head", "jaw"),
        "front": ("body", "seg1", "seg2"),
        "middle": ("seg4", "seg5", "seg6"),
        "back": ("seg7", "seg8", "tail"),
    },
    "pairs": [("head", "middle"), ("head", "back"), ("front", "middle"), ("front", "back")],
    "feet": {},
}


# The bones keyed to turn whole turns on purpose, which the Euler check leaves out (euler_local.check): no bone is
# keyed to spin.
SPIN_BONES = ()


def rig():
    if "rig" not in _RIG:
        _RIG["rig"] = rk.Rig(nl.build_model(), gp)
    return _RIG["rig"]


def _rests():
    """{bone: rest rotation} of the built model (euler_local.rests), for the Euler check and sample_finer."""
    if "rests" not in _RIG:
        _RIG["rests"] = euler_local.rests(rig())
    return _RIG["rests"]


# ------------------------------------------------------------------------------------------------ the base poses

# The stage postures the loops start from, the stage changes end in, and the stage-2/3-only attacks start and end on:
# offsets from the rest pose. Side bones ("frill", "fin", "whisker") as (pitch, sweep, raise) of the right side, the
# left mirrored; "root" is a position.
POSE = {
    0: {},
    1: {"body": (-6, 0, 0), "seg1": (4, 0, 0), "seg2": (2, 0, 0), "neck": (-8, 0, 0), "jaw": (5, 0, 0),
        "frill": (0, -12, 4), "fin": (0, -6, 8), "whisker": (-4, 6, 2), "root": (0, 1.0, 0)},
    2: {"body": (-10, 0, 0), "seg1": (6, 0, 0), "seg2": (4, 0, 0), "seg3": (1, 0, 0), "neck": (-14, 0, 0),
        "jaw": (12, 0, 0), "frill": (0, -24, 8), "fin": (0, -10, 14), "whisker": (-6, 10, 4), "root": (0, 2.0, 0)},
}
SIDE_BONES = ("frill", "fin", "whisker")


def mirror(v, s):
    """A side bone's rotation authored for the right side (s = -1), mirrored for the left (s = 1)."""
    v = tuple(float(x) for x in v)
    return v if s < 0 else (v[0], -v[1], -v[2])


def base_pose(c, p, w=lambda t: 1.0):
    """Stage ``p``'s posture on the bones it names, weighted by ``w(t)``."""
    for bone, v in POSE[p].items():
        v = np.asarray(v, float)
        if bone == "root":
            c.f("root", "position", lambda t, v=v: v * w(t))
        elif bone in SIDE_BONES:
            for s, nm in SIDES:
                c.f(f"{bone}_{nm}", "rotation", lambda t, v=v, s=s: np.asarray(mirror(v, s)) * w(t))
        else:
            c.f(bone, "rotation", lambda t, v=v: v * w(t))


def stage_base(c):
    """An attack clip's stage pose (the contract's ``stage_base``): stage ``c.stage``'s posture, weighted."""
    base_pose(c, c.stage, c.stage_w)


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


def S(*keys):
    """A scalar track over tick keys (tick, value[, ease]), called with seconds."""
    tr = T(*[(k[0], (k[1], 0, 0)) + tuple(k[2:]) for k in keys])
    return lambda t: float(tr(t)[0])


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


def E(t0, t1, t2, t3, e_in="io", e_out="io"):
    """An envelope over ticks (called with seconds)."""
    return lambda t: env(t, tk(t0), tk(t1), tk(t2), tk(t3), e_in, e_out)


def rel_wave(k, ph, ya, pa):
    """Chain element k's offset for a travelling wave at phase ph, from the same wave at phase 0 (so 0 at ph = 0)."""
    return nl.wave_joint(k, ph, ya, pa) - nl.wave_joint(k, 0.0, ya, pa)


def wave(c, ph, amp, ya=IDLE_YA, pa=IDLE_PA):
    """A travelling wave through the chain (``ph(t)`` its phase in radians, ``amp(t)`` its strength), the neck turning
    against the body so the head stays aimed; 0 wherever ph is 0 or amp is 0."""
    for k, b in enumerate(CHAIN):
        c.f(b, "rotation", lambda t, k=k: rel_wave(k, ph(t), ya, pa) * amp(t))
    c.f("neck", "rotation", lambda t: np.array([0.0, -0.85 * nl.heading(0, ph(t), ya[0], ya[1], nl.PHI_Y), 0.0]) * amp(t))


def side(c, prefix, *keys):
    """Tick keys of a side bone pair, (pitch, sweep, raise) of the right side, the left mirrored."""
    for s, nm in SIDES:
        c.rot(f"{prefix}_{nm}", K(*[(k[0], mirror(k[1], s)) + tuple(k[2:]) for k in keys]))


def sidef(c, prefix, fn):
    """A function of t for a side bone pair, (pitch, sweep, raise) of the right side, the left mirrored."""
    for s, nm in SIDES:
        c.f(f"{prefix}_{nm}", "rotation", lambda t, s=s: np.asarray(mirror(fn(t), s)))


def curl(c, amount, deg, pitch=0.0, front=1.0):
    """A coil of the chain to its right (yaw: the tail end swings toward its right, round a centre there):
    ``deg(t)`` degrees per element at the tail end (``CURL_W`` shares it out), times ``amount(t)``; ``pitch`` degrees of
    droop per element (the tail end lower); the body element takes ``front`` of the first segment's share."""
    deg_f = deg if callable(deg) else (lambda t, d=deg: d)
    for k in range(1, NCH):
        c.f(CHAIN[k], "rotation", lambda t, k=k: np.array([-pitch * amount(t), -CURL_W[k] * deg_f(t) * amount(t), 0.0]))
    if front:
        c.f("body", "rotation", lambda t: np.array([0.0, -front * CURL_W[1] * deg_f(t) * amount(t) * 0.5, 0.0]))


def lash(c, sign, amount, deg, lag=0.0):
    """A whip of the back half of the chain to one side (``sign`` +1: the tail end to its left), each element ``lag``
    ticks behind the one before it: ``amount(t)`` (a function of ticks, already lagged per element) times ``deg``."""
    for k in range(2, NCH):
        g = (k - 1) / (NCH - 2)
        c.f(CHAIN[k], "rotation", lambda t, k=k, g=g: np.array([0.0, sign * deg * g * amount(t - tk(lag * (k - 2))), 0.0]))


def drag(c, bone, srcs, lag=0.12, clamp=20.0, loop=False, axes=(1.0, 1.0, 1.0)):
    """Overlapping action: ``bone`` turns against how its sources moved over the last ``lag`` seconds (whiskers after
    the head, the fan after the tail). srcs: [(bone, gain)]. Settled on a non-looping clip's first and last frame."""
    L = c.length
    ax = np.asarray(axes, float)

    def f(t):
        t0 = (t - lag) % L if loop else max(0.0, t - lag)
        acc = np.zeros(3)
        for sb, g in srcs:
            a, b = c.eval(sb, "rotation", t0), c.eval(sb, "rotation", t)
            if a is not None:
                acc += g * (a - b)
        fade = 1.0 if loop else min(1.0, max(0.0, (L - t) / 0.2), max(0.0, t / 0.2))
        return np.clip(acc * ax, -clamp, clamp) * fade
    c.f(bone, "rotation", f)


def finish(c, loop=False, ends="both"):
    """Secondary motion: the fan trails the tail's turns, the whiskers the neck's."""
    drag(c, "fan", [("tail", 0.6), ("seg8", 0.4)], lag=0.12, clamp=18, loop=loop, axes=(0.6, 1, 0))
    for _, nm in SIDES:
        drag(c, f"whisker_{nm}", [("neck", 0.5)], lag=0.1, clamp=14, loop=loop)
    # the solved rotations (animkit.euler.track) start and end on the triples the clip's neighbours start from:
    # "both", "end" for the intro (its start is free), "start" for the held death
    euler.settle(c, ends)
    return c


def zero_at(fn, t0=0.0):
    """``fn`` minus its value at t0 (a loop term that starts at 0)."""
    v0 = np.asarray(fn(t0), float)
    return lambda t: np.asarray(fn(t), float) - v0


# ------------------------------------------------------------------------------------------------ loops

def anim_idle_p(p):
    """Hover loops, starting on their stage's base pose. Stage 1: calm, a slow wave travelling down its body, the jaw
    breathing, frills and fins drifting (the 1.x idle's motion). Stage 2: alert, front raised, a stronger and quicker
    wave, fins working, frills flicking. Stage 3: enraged, reared, a fast wave, the jaw snapping in its snarl, the frills
    shivering."""
    name = ["idle", "idle_p2", "idle_p3"][p]
    Lt = [80, 60, 40][p]
    L = tk(Lt)
    c = Clip(name, L, loop=True)
    base_pose(c, p)
    w = TAU / L
    o = lambda t, h=1, ph=0.0: math.sin(h * w * t + ph) - math.sin(ph)      # 0 at t = 0, whole periods per loop
    ya = [IDLE_YA, (4.0, 30.0), (5.0, 34.0)][p]
    pa = [IDLE_PA, (1.0, 9.0), (1.5, 11.0)][p]
    wave(c, lambda t: w * t, lambda t: 1.0, ya, pa)
    c.f("root", "position", lambda t: (0, [1.2, 1.4, 1.6][p] * o(t, [1, 2, 2][p]), 0))
    c.f("body", "rotation", lambda t: ([1.2, 1.6, 2.0][p] * o(t, 2, 2.0), 0, [1.5, 1.8, 2.0][p] * o(t, 1, 0.5)))
    shiver = (lambda t: 0.8 * o(t, 7, 0.3) + 0.5 * o(t, 11, 1.1)) if p == 2 else (lambda t: 0.0)
    c.f("neck", "rotation", lambda t: (-[1.5, 2.0, 2.5][p] * o(t, 2, 2.4) + shiver(t), 0, 0))
    snap = (lambda t: 7.0 * max(0.0, math.sin(4 * w * t)) ** 6) if p == 2 else (lambda t: 0.0)
    c.f("jaw", "rotation", lambda t: ([2.0, 2.5, 3.0][p] * o(t, 2, 0.3) + snap(t), 0, 0))
    c.f("head", "rotation", lambda t: (0, 0, [2.0, 2.5, 3.0][p] * o(t, 1, 1.0)))
    flick = (lambda t: 1.5 * o(t, 8, 0.2)) if p == 2 else ((lambda t: 1.0 * o(t, 4, 0.7)) if p == 1 else (lambda t: 0.0))
    sidef(c, "frill", lambda t: (0, [4.0, 5.0, 6.0][p] * o(t, 2, 0.4) + flick(t), 1.5 * o(t, 2, 1.2)))
    sidef(c, "fin", lambda t: (2 * o(t, 2, 0.4), 3 * o(t, 2, 1.0), [6.0, 8.0, 10.0][p] * o(t, 2, 0.0)))
    sidef(c, "whisker", lambda t: (3 * o(t, 2, -1.2), 5 * o(t, 2, -0.8), 2 * o(t, 2, -1.6)))
    return finish(c, loop=True)


def anim_fly_p(p):
    """Swim loops (it flies as it swims), starting on their stage's base pose, one stroke a loop with weight in it: a
    wave travels down the body, sideways and (more than the hover's) up and down, so the serpent rides it like a sea
    serpent; the body surges forward and lifts as the wave leaves the front and sinks back as the next gathers, and rolls
    into each sideways swing of the front (it banks with the wave); the pectoral fins drive down and back hard and
    recover slowly forward and up, twice a loop; the frills and whiskers stream back, flicking a beat behind the strokes.
    Stage 2: quicker, stronger strokes. Stage 3: fast and deep, the jaw open and snapping."""
    name = ["fly", "fly_p2", "fly_p3"][p]
    Lt = [40, 32, 24][p]
    L = tk(Lt)
    c = Clip(name, L, loop=True)
    base_pose(c, p)
    w = TAU / L
    o = lambda t, h=1, ph=0.0: math.sin(h * w * t + ph) - math.sin(ph)
    rock = lambda t, h=1: (1 - math.cos(h * w * t)) / 2                      # 0 at t = 0, 1 mid-stroke
    ya = [(4.0, 31.0), (4.5, 33.0), (5.0, 35.0)][p]
    pa = [(3.0, 15.0), (3.5, 17.0), (4.0, 19.0)][p]
    wave(c, lambda t: w * t, lambda t: 1.0, ya, pa)

    def stroke(t, h=2, a=0.5):
        """A fin stroke's phase (radians), h strokes a loop: the drive (down and back) quick, the recovery slow."""
        f = (h * t / L) % 1.0
        return TAU * (f - a * math.sin(TAU * f) / TAU)
    # the surge: forward and up as the wave leaves the front, back and down as the next gathers (0 at t = 0)
    c.f("root", "position", lambda t: (0, -[1.4, 1.7, 2.0][p] * o(t, 1, 0.6), -[0.8, 1.0, 1.2][p] * o(t, 1, 1.6)))
    # pitching with the vertical wave and rolling into each sideways swing of the front (the bank)
    c.f("body", "rotation", lambda t: ([3.5, 4.0, 4.5][p] * rock(t, 2), 0, [6.0, 7.0, 8.0][p] * o(t, 1, 0.4)))
    c.f("neck", "rotation", lambda t: (-[3.5, 4.0, 4.5][p] * rock(t, 2) - 1.5 * o(t, 2, 1.4), 0, -[3.0, 3.5, 4.0][p] * o(t, 1, 0.4)))
    snap = (lambda t: 10.0 * max(0.0, math.sin(2 * w * t)) ** 4) if p == 2 else (lambda t: 0.0)
    c.f("jaw", "rotation", lambda t: (1.5 * o(t, 2, 0.3) + snap(t), 0, 0))
    c.f("head", "rotation", lambda t: (0, 0, 2.0 * o(t, 1, 1.0)))
    A = [16.0, 19.0, 22.0][p]
    sidef(c, "fin", lambda t: (3 * (math.cos(stroke(t)) - 1), [12.0, 14.0, 16.0][p] * rock(t, 2) + 5 * (1 - math.cos(stroke(t))) / 2,
                               A * math.sin(stroke(t))))
    lagged = lambda t: stroke(t - tk(3))
    sidef(c, "frill", lambda t: (0, [12.0, 14.0, 16.0][p] * rock(t) + 3 * (math.sin(lagged(t)) - math.sin(stroke(-tk(3)))), 2.0 * o(t, 2, 1.2)))
    sidef(c, "whisker", lambda t: (2 * o(t, 2, -1.2), [10.0, 12.0, 14.0][p] * rock(t) + 4 * o(t, 2, -0.8), 3 * o(t, 2, -1.6)))
    return finish(c, loop=True)


def anim_void_bite():
    """void_bite 14+4+14 = 32 (Java rears it back a block to tick 8, then lunges it so its jaws are over the circle on
    the impact): it rears back, the front of its body folding into a striking S, the jaw gaping (0-8); lunges, the body
    whipping straight, the head thrust down at the circle, jaw wide (8-13); snaps shut on 14, a shake of the head as it
    bites; stays low through the recovery and draws back into its hover by 32."""
    c = attack_clip("void_bite", 14, 4, 14)
    LU = beat("attack.void_bite", "lunge", (8,))[0]
    wave(c, lambda t: TAU * t / tk(32), E(0, 4, 6, 10), IDLE_YA, IDLE_PA)
    zz = nl.joints_from_headings([0, 26, 36, 8, -26, -34, -12, 14, 24, 12])
    S_ = S((0, 0), (LU, 1.0, "io"), (12, 0.0, "in3"), (14, -0.3, "out"), (20, -0.1), (32, 0.0, "io"))
    for k in range(1, NCH):
        c.f(CHAIN[k], "rotation", lambda t, k=k: np.array([0.0, zz[k] * S_(t), 0.0]))
    c.rot("body", K((0, (0, 0, 0)), (LU, (-10, 0, 0), "io"), (12, (8, 0, 0), "in3"), (14, (10, 0, 0)), (20, (7, 0, 0)), (32, (0, 0, 0), "io")))
    c.pos("body", K((0, (0, 0, 0)), (LU, (0, 1.0, 5.0), "io"), (12, (0, -1.0, -8.0), "in3"), (14, (0, -1.2, -9.0)), (22, (0, -1.0, -6.0)),
                    (32, (0, 0, 0), "io")))
    c.rot("neck", K((0, (0, 0, 0)), (LU, (-24, 0, 0), "io"), (12, (14, 0, 0), "in3"), (14, (18, 0, 0)), (20, (12, 0, 0)), (32, (0, 0, 0), "io")))
    c.pos("neck", K((0, (0, 0, 0)), (LU, (0, 1.0, 1.5), "io"), (12, (0, -0.5, -2.5), "in3"), (14, (0, -0.6, -3.0)), (22, (0, -0.4, -2.0)),
                    (32, (0, 0, 0), "io")))
    c.f("neck", "rotation", lambda t: (tremor(t, 14, 15, 18, 22, 2.0, 22), tremor(t, 14, 15, 18, 22, 3.0, 17, 2), 0))
    c.rot("jaw", K((0, (0, 0, 0)), (3, (6, 0, 0)), (LU, (34, 0, 0), "out"), (13, (44, 0, 0)), (14, (-2, 0, 0), "in3"), (20, (1, 0, 0)),
                   (32, (0, 0, 0), "io")))
    c.f("head", "rotation", lambda t: (0, 0, tremor(t, 14, 15, 18, 22, 4.0, 15, 5)))
    side(c, "frill", (0, (0, 0, 0)), (LU, (0, -28, 6), "io"), (12, (0, 22, -2), "in3"), (16, (0, 18, 0)), (32, (0, 0, 0), "io"))
    side(c, "fin", (0, (0, 0, 0)), (LU, (0, -10, 14), "io"), (12, (0, 30, -6), "in3"), (18, (0, 20, 0)), (32, (0, 0, 0), "io"))
    return finish(c)


def anim_nebula_breath():
    """nebula_breath 14+26+16 = 56, pulses on 14, 26, 38: it rears its head back, the jaw shut and the throat glowing,
    the frills folding back (0-12), thrusts its head forward and opens its maw wide on 14, breathes, the head sweeping a
    little across the cone, recoiling on each pulse; shuts its jaw (40-46), shakes its head and settles by 56."""
    c = attack_clip("nebula_breath", 14, 26, 16)
    P = beat("attack.nebula_breath", "pulses", (14, 26, 38))
    wave(c, lambda t: TAU * t / tk(28), E(0, 6, 46, 56), IDLE_YA, IDLE_PA)
    kick = lambda t: sum(pulse(t, a, 1, 6) for a in P)
    c.rot("neck", K((0, (0, 0, 0)), (10, (-18, 0, 0), "io"), (13, (-20, 0, 0)), (14, (6, 0, 0), "snap"), (40, (4, 0, 0)), (48, (-2, 0, 0)),
                    (56, (0, 0, 0), "io")))
    c.f("neck", "rotation", lambda t: (-4 * kick(t), 8 * math.sin(TAU * (t - tk(14)) / tk(26)) * env(t, tk(14), tk(18), tk(36), tk(40))
                                       + tremor(t, 44, 45, 48, 52, 4.0, 14, 3), 0))
    c.pos("neck", K((0, (0, 0, 0)), (10, (0, 1.0, 2.5), "io"), (14, (0, -0.4, -3.0), "snap"), (40, (0, -0.4, -2.4)), (56, (0, 0, 0), "io")))
    c.rot("body", K((0, (0, 0, 0)), (10, (-6, 0, 0), "io"), (14, (2, 0, 0), "snap"), (40, (1, 0, 0)), (56, (0, 0, 0), "io")))
    c.pos("body", K((0, (0, 0, 0)), (10, (0, 0.4, 2.0), "io"), (14, (0, 0, -1.5), "snap"), (40, (0, 0, -1.0)), (56, (0, 0, 0), "io")))
    c.f("body", "position", lambda t: (0, 0, 1.0 * kick(t)))
    c.rot("jaw", K((0, (0, 0, 0)), (10, (8, 0, 0)), (13, (10, 0, 0)), (14, (40, 0, 0), "snap"), (40, (36, 0, 0)), (46, (0, 0, 0), "in"),
                   (56, (0, 0, 0))))
    c.f("jaw", "rotation", lambda t: (6 * kick(t) + tremor(t, 15, 17, 38, 40, 1.5, 17), 0, 0))
    c.f("head", "rotation", lambda t: (0, 0, tremor(t, 15, 17, 38, 40, 1.5, 13, 5)))
    side(c, "frill", (0, (0, 0, 0)), (10, (0, 18, -4), "io"), (14, (0, -32, 8), "snap"), (40, (0, -28, 6)), (56, (0, 0, 0), "io"))
    sidef(c, "frill", lambda t: (0, 3 * math.sin(t * 95) * env(t, tk(15), tk(17), tk(38), tk(40)), 0))
    side(c, "fin", (0, (0, 0, 0)), (10, (0, 4, 6)), (14, (0, -8, 12), "snap"), (40, (0, -6, 10)), (56, (0, 0, 0), "io"))
    return finish(c)


def anim_coil():
    """coil 20+38+14 = 72 (Java swoops it to the ring's edge from tick 6 and laps it round its target from the impact,
    its body turned along the ring): it gathers, head raised, rising and rolling away a little (0-6); swoops into the
    turn, banking to its right into the curl (its right side down, toward the ring's middle, 13-16 degrees) as its body
    curls round to its right, riding up as it banks so the curled tail stays over the ground, the head turned in and
    down at its prey (6-20); squeezes on 20, 32, 44, 56: the coil clenches tighter, the bank deepens with each clench and
    the jaw snaps; uncoils, rolling level, into its hover by 72. Nothing of it goes below the ground Java coils it over
    (``coil_ground_check``)."""
    c = attack_clip("coil", 20, 38, 14)
    SW = beat("attack.coil", "swoop", (6,))[0]
    SQ = beat("attack.coil", "squeezes", (20, 32, 44, 56))
    held = S((0, 0), (SW, 0.15, "io"), (20, 1.0, "io"), (58, 1.0), (72, 0.0, "io"))
    clench = lambda t: sum(pulse(t, a, 2, 6) for a in SQ)
    curl(c, held, lambda t: 18.0 * (1 + 0.24 * clench(t)), pitch=0.8)
    wave(c, lambda t: TAU * t / tk(18), E(18, 24, 54, 60), (2.0, 10.0), (0.0, 3.0))
    # the bank: z < 0 rolls its right side down, into the turn round the ring's middle on its right; the body rides up
    # as it banks (the curled tail on that side would go under the ground: 22-26 degrees put it 1.2 blocks under)
    c.rot("body", K((0, (0, 0, 0)), (SW, (-8, 0, 4), "io"), (14, (10, 0, -13), "in"), (20, (5, 0, -16), "out"), (58, (4, 0, -14)),
                    (66, (0, 0, -4), "io"), (72, (0, 0, 0), "io")))
    c.f("body", "rotation", lambda t: (0, 0, -3 * clench(t) * env(t, tk(18), tk(20), tk(58), tk(62))))
    c.pos("body", K((0, (0, 0, 0)), (SW, (0, 4.5, 0), "io"), (14, (0, 3.0, 0), "in"), (20, (0, 5.5, 0), "out"), (58, (0, 5.5, 0)),
                    (66, (0, 1.5, 0), "io"), (72, (0, 0, 0), "io")))
    c.rot("neck", K((0, (0, 0, 0)), (SW, (-14, 0, 0), "io"), (14, (6, 18, 10), "in"), (20, (12, 28, 12), "io"), (58, (12, 28, 12)),
                    (72, (0, 0, 0), "io")))
    c.f("neck", "rotation", lambda t: (5 * clench(t), 0, 0))
    c.rot("jaw", K((0, (0, 0, 0)), (SW, (10, 0, 0)), (18, (26, 0, 0)), (58, (22, 0, 0)), (66, (0, 0, 0), "io"), (72, (0, 0, 0))))
    c.f("jaw", "rotation", lambda t: (-22 * sum(pulse(t, a, 1, 5) for a in SQ) * env(t, tk(18), tk(19), tk(58), tk(60)), 0, 0))
    c.f("head", "rotation", lambda t: (0, 0, 8 * env(t, tk(SW), tk(20), tk(58), tk(70))))
    side(c, "frill", (0, (0, 0, 0)), (SW, (0, -10, 2)), (14, (0, -30, 8), "in"), (20, (0, -26, 6)), (58, (0, -24, 6)), (72, (0, 0, 0), "io"))
    sidef(c, "frill", lambda t: (0, -8 * clench(t), 3 * clench(t)))
    side(c, "fin", (0, (0, 0, 0)), (SW, (0, -6, 14), "io"), (14, (0, 30, -12), "in"), (20, (0, 26, -8)), (58, (0, 24, -8)), (72, (0, 0, 0), "io"))
    finish(c)
    coil_ground_check(c, SW, TIMINGS.attack("coil").duration)
    return c


# The coil: Java moves it onto the ring from the swoop (NebulaLeviathan.coilPoint: its position COIL_HOVER blocks over
# the ground from the impact to the end, coming down to it before), and draws it RENDER_SCALE times its model (the
# renderer's scale, ContentClient), grown STAGE_GROWTH a stage (CelestialBoss.STAGE_GROWTH): asserted for the largest.
COIL_HOVER, RENDER_SCALE, STAGE_GROWTH = 0.4, 1.2, 0.08


def coil_ground_check(c, first, last):
    """No part of the coiling body (the stage parts of the last stage it coils in included) below the ground Java holds
    it over, at that stage's size, on any server tick from ``first`` (the swoop: it comes down from its hover, taken as
    already on the ring) to ``last``."""
    top = max(TIMINGS.attack("coil").stages)
    size = RENDER_SCALE * (1 + STAGE_GROWTH * (top - 1))
    ground = -COIL_HOVER * 16 / size
    geo = FAMILY.stage_geo(rig().geo, top)
    worst = (float("inf"), "", 0)
    for k in range(first, last + 1):
        for f in gp.collect_faces(geo, rk.clip_pose(c, tk(k))):
            worst = min(worst, (float(f[2][:, 1].min()), f[0], k))
    print(f"  {c.name}: lowest {worst[0]:.2f} ({worst[1]} at tick {worst[2]}), the ground {ground:.2f} (stage {top})")
    assert worst[0] >= ground, (f"{c.name}: the {worst[1]} goes {ground - worst[0]:.2f} px below the ground Java coils it over "
                                f"at tick {worst[2]}")


def anim_tail_whip():
    """tail_whip 16+4+14 = 34 (Java turns it away from its target and backs it toward it by tick 12): it cocks its
    tail far round to its left, the head looking back over its shoulder (0-12), holds, trembling (12-16), lashes the
    tail across to its right through the cone behind it on 16 (the front leading, the tail end a tick behind, overshooting),
    swings back and settles by 34."""
    c = attack_clip("tail_whip", 16, 4, 14)
    TU = beat("attack.tail_whip", "turn", (12,))[0]
    cock = S((0, 0), (TU, 1.0, "io"), (14, 1.05), (15, 0.6, "in"), (16.5, -1.2, "out"), (19, -1.35), (23, 0.35, "io"), (28, -0.12, "io"),
             (34, 0.0, "io"))
    lash(c, +1, cock, 34.0, lag=0.4)
    c.f("tail", "rotation", lambda t: (0, 10 * cock(t - tk(2.0)), 0))
    c.rot("body", K((0, (0, 0, 0)), (TU, (0, 12, 6), "io"), (16, (0, -10, -6), "in3"), (20, (0, -8, -4)), (34, (0, 0, 0), "io")))
    c.rot("neck", K((0, (0, 0, 0)), (TU, (-6, 28, 0), "io"), (16, (-4, 20, 0)), (22, (-2, 10, 0)), (34, (0, 0, 0), "io")))
    c.f("body", "rotation", lambda t: (tremor(t, 11, 12, 15, 16, 1.0, 21), 0, 0))
    c.rot("jaw", K((0, (0, 0, 0)), (TU, (14, 0, 0)), (16, (24, 0, 0), "snap"), (22, (6, 0, 0)), (34, (0, 0, 0), "io")))
    side(c, "frill", (0, (0, 0, 0)), (TU, (0, -16, 4)), (16, (0, 16, -2), "in3"), (34, (0, 0, 0), "io"))
    side(c, "fin", (0, (0, 0, 0)), (TU, (0, -8, 16)), (16, (0, 20, -10), "in3"), (34, (0, 0, 0), "io"))
    return finish(c)


def anim_star_rain():
    """star_rain 22+26+16 = 64 (stage 2 on), stars landing on 22, 34, 46: it rears up into an arch, the head thrown back
    to the sky, roaring, the frills and fins flared (0-10), holds the roar as the stars fall, its tail lashing, the
    body jolting as each wave lands, the jaw snapping wider; settles back into its stage-2 hover by 64."""
    c = attack_clip("star_rain", 22, 26, 16, ends=(6, 54))
    W = beat("attack.star_rain", "waves", (22, 34, 46))
    jolt = lambda t: sum(pulse(t, a, 1, 6) for a in W)
    wave(c, lambda t: TAU * t / tk(16), E(8, 14, 46, 54), (3.0, 30.0), (0.0, 4.0))
    c.rot("body", K((0, (0, 0, 0)), (10, (-24, 0, 0), "io"), (48, (-22, 0, 0)), (64, (0, 0, 0), "io")))
    c.f("body", "rotation", lambda t: (5 * jolt(t), 0, 0))
    for bone, v in (("seg1", 14), ("seg2", 9), ("seg3", 4)):
        c.rot(bone, K((0, (0, 0, 0)), (10, (v, 0, 0), "io"), (48, (v, 0, 0)), (64, (0, 0, 0), "io")))
    c.rot("neck", K((0, (0, 0, 0)), (10, (-26, 0, 0), "io"), (48, (-24, 0, 0)), (64, (0, 0, 0), "io")))
    c.f("neck", "rotation", lambda t: (-4 * jolt(t) + tremor(t, 11, 13, 46, 50, 1.4, 21), tremor(t, 11, 13, 46, 50, 1.0, 17, 3), 0))
    c.pos("root", K((0, (0, 0, 0)), (10, (0, 3, 1), "io"), (48, (0, 3, 1)), (64, (0, 0, 0), "io")))
    c.rot("jaw", K((0, (0, 0, 0)), (6, (10, 0, 0)), (10, (38, 0, 0), "snap"), (48, (34, 0, 0)), (56, (0, 0, 0), "io"), (64, (0, 0, 0))))
    c.f("jaw", "rotation", lambda t: (8 * jolt(t) + tremor(t, 12, 14, 46, 48, 1.6, 15), 0, 0))
    c.f("head", "rotation", lambda t: (0, 0, tremor(t, 11, 13, 46, 50, 2.5, 13, 5)))
    side(c, "frill", (0, (0, 0, 0)), (6, (0, 8, 0)), (10, (0, -30, 10), "snap"), (48, (0, -26, 8)), (64, (0, 0, 0), "io"))
    sidef(c, "frill", lambda t: (0, 3 * math.sin(t * 80) * env(t, tk(12), tk(14), tk(46), tk(48)), 0))
    side(c, "fin", (0, (0, 0, 0)), (10, (0, -10, 22), "io"), (48, (0, -8, 20)), (64, (0, 0, 0), "io"))
    sidef(c, "fin", lambda t: (0, 0, 6 * math.sin(TAU * (t - tk(10)) / tk(8)) * env(t, tk(10), tk(14), tk(44), tk(48))))
    return finish(c)


def anim_burrow_dive():
    """burrow_dive 30+6+16 = 52 (stage 2 on; Java rears it up to tick 4, plunges it under the ground to tick 10, swims it
    under to below the circle, raises it from 26 so its head is at the surface on the impact, and lifts it 3 blocks
    over the circle through the active ticks): it rears up (0-4), plunges head first, the body arching over after it
    (4-10), swims under the ground with fast strokes (10-26), turns its head straight up (26-30), bursts out on 30, the
    head thrown back, jaw and frills wide, rising nearly upright (30-36), levels out into its stage-2 hover by 52."""
    c = attack_clip("burrow_dive", 30, 6, 16, ends=(3, 44))
    RE = beat("attack.burrow_dive", "rear", (4,))[0]
    MK = beat("attack.burrow_dive", "mark", (10,))[0]
    RI = beat("attack.burrow_dive", "rise", (26,))[0]
    wave(c, lambda t: TAU * t / tk(8), E(MK, MK + 3, RI - 2, RI + 1), (6.0, 34.0), (0.0, 4.0))
    c.rot("body", K((0, (0, 0, 0)), (RE, (-24, 0, 0), "io"), (MK, (58, 0, 0), "in"), (MK + 4, (22, 0, 0), "io"), (RI, (18, 0, 0)),
                    (29, (-66, 0, 0), "io"), (30, (-70, 0, 0)), (36, (-58, 0, 0)), (52, (0, 0, 0), "io")))
    for k, (dive, rise) in enumerate(((-8, 10), (-8, 10), (-6, 9), (-5, 7), (-4, 5)), 1):
        c.rot(CHAIN[k], K((0, (0, 0, 0)), (RE, (6 if k == 1 else 0, 0, 0), "io"), (MK, (dive, 0, 0), "in"), (MK + 4, (0, 0, 0), "io"),
                          (RI, (0, 0, 0)), (30, (rise, 0, 0), "io"), (36, (rise * 0.9, 0, 0)), (52, (0, 0, 0), "io")))
    c.rot("neck", K((0, (0, 0, 0)), (RE, (-16, 0, 0), "io"), (MK, (12, 0, 0), "in"), (RI, (6, 0, 0)), (29, (-10, 0, 0), "io"),
                    (30, (-22, 0, 0), "snap"), (36, (-18, 0, 0)), (52, (0, 0, 0), "io")))
    c.f("neck", "rotation", lambda t: (tremor(t, 30, 31, 34, 38, 2.0, 21), tremor(t, 30, 31, 34, 38, 1.5, 17, 3), 0))
    c.rot("jaw", K((0, (0, 0, 0)), (RE, (12, 0, 0)), (MK, (4, 0, 0)), (RI, (6, 0, 0)), (29, (34, 0, 0), "out"), (30, (44, 0, 0), "snap"),
                   (36, (38, 0, 0)), (44, (4, 0, 0), "io"), (52, (0, 0, 0))))
    side(c, "frill", (0, (0, 0, 0)), (RE, (0, -10, 2)), (MK, (0, 30, -8), "in"), (RI, (0, 30, -8)), (30, (0, -36, 12), "snap"),
         (36, (0, -32, 10)), (52, (0, 0, 0), "io"))
    side(c, "fin", (0, (0, 0, 0)), (RE, (0, -6, 14)), (MK, (0, 34, -12), "in"), (RI, (0, 30, -10)), (30, (0, -12, 28), "snap"),
         (36, (0, -10, 24)), (52, (0, 0, 0), "io"))
    return finish(c)


def anim_starspawn():
    """starspawn 16+4+14 = 34 (stage 2 on): it curls in on itself, the head bowed, frills folded, gathering (0-12),
    trembling (12-16), bursts open on 16 as the Starlings appear, the head thrown back with a roar, the frills and fins
    spread wide, the body uncurling past straight; settles into its stage-2 hover by 34."""
    c = attack_clip("starspawn", 16, 4, 14, ends=(4, 26))
    held = S((0, 0), (12, 1.0, "io"), (16, 1.05), (17, -0.4, "snap"), (24, -0.3), (34, 0.0, "io"))
    curl(c, held, 12.0)
    c.rot("neck", K((0, (0, 0, 0)), (12, (14, 10, 0), "io"), (16, (16, 10, 0)), (17, (-26, 0, 0), "snap"), (24, (-22, 0, 0)), (34, (0, 0, 0), "io")))
    c.f("neck", "rotation", lambda t: (tremor(t, 10, 12, 15, 16, 1.5, 22) + tremor(t, 17, 18, 22, 26, 1.5, 19, 2), 0, 0))
    c.rot("body", K((0, (0, 0, 0)), (12, (6, 0, 0), "io"), (17, (-12, 0, 0), "snap"), (24, (-10, 0, 0)), (34, (0, 0, 0), "io")))
    c.rot("jaw", K((0, (0, 0, 0)), (12, (4, 0, 0)), (16, (6, 0, 0)), (17, (38, 0, 0), "snap"), (24, (32, 0, 0)), (32, (0, 0, 0), "io"),
                   (34, (0, 0, 0))))
    side(c, "frill", (0, (0, 0, 0)), (12, (0, 24, -6), "io"), (17, (0, -38, 12), "snap"), (24, (0, -32, 10)), (34, (0, 0, 0), "io"))
    side(c, "fin", (0, (0, 0, 0)), (12, (0, 28, -10), "io"), (17, (0, -14, 30), "snap"), (24, (0, -12, 26)), (34, (0, 0, 0), "io"))
    return finish(c)


def anim_devour():
    """devour 50+4+20 = 74 (stage 3, the ultimate; Java sinks it low by tick 12 and inhales from 6): it rears back a
    little (0-6), lowers its head toward the ground and opens its maw wider and wider (6-12), inhales, the maw gaping,
    the frills flared forward, the body straining and trembling, the throat pumping (12-44), lunges forward (44-49) and
    snaps its jaws shut on 50, gulps, shakes, and rises back into its stage-3 hover by 74."""
    c = attack_clip("devour", 50, 4, 20, ends=(8, 66))
    PL = beat("attack.devour", "pull", (6,))[0]
    SK = beat("attack.devour", "sink", (12,))[0]
    pump = lambda t: math.sin(TAU * (t - tk(SK)) / tk(8)) * env(t, tk(SK), tk(SK + 4), tk(42), tk(45))
    c.rot("neck", K((0, (0, 0, 0)), (PL, (-12, 0, 0), "io"), (SK, (16, 0, 0), "io"), (44, (12, 0, 0)), (49, (26, 0, 0), "in"),
                    (50, (24, 0, 0)), (56, (16, 0, 0)), (74, (0, 0, 0), "io")))
    c.pos("neck", K((0, (0, 0, 0)), (PL, (0, 0.8, 1.5), "io"), (SK, (0, -0.4, -1.5), "io"), (44, (0, -0.2, 0.5)), (49, (0, -0.8, -5.0), "in"),
                    (52, (0, -0.6, -4.0)), (74, (0, 0, 0), "io")))
    c.f("neck", "position", lambda t: (0, 0.5 * pump(t) - 1.0 * pulse(t, 52, 2, 4), 0))
    c.f("neck", "rotation", lambda t: (tremor(t, 16, 22, 40, 44, 1.2, 21) + tremor(t, 50, 51, 54, 58, 2.5, 17, 2),
                                       tremor(t, 50, 51, 54, 58, 4.0, 13, 4), 0))
    c.rot("body", K((0, (0, 0, 0)), (PL, (-4, 0, 0), "io"), (SK, (6, 0, 0), "io"), (44, (4, 0, 0)), (49, (8, 0, 0), "in"), (74, (0, 0, 0), "io")))
    c.pos("body", K((0, (0, 0, 0)), (SK, (0, 0, 1.0), "io"), (44, (0, 0, 2.0)), (49, (0, 0, -6.0), "in"), (54, (0, 0, -5.0)), (74, (0, 0, 0), "io")))
    c.f("body", "rotation", lambda t: (tremor(t, 16, 22, 40, 44, 1.0, 23), tremor(t, 16, 22, 40, 44, 0.8, 19, 3), 0))
    curl(c, E(SK, 20, 40, 48), lambda t: 6.0, front=0.0)
    c.rot("jaw", K((0, (0, 0, 0)), (PL, (12, 0, 0)), (SK, (34, 0, 0), "out"), (44, (44, 0, 0)), (49, (50, 0, 0)), (50, (-2, 0, 0), "in3"),
                   (56, (0, 0, 0)), (74, (0, 0, 0))))
    c.f("jaw", "rotation", lambda t: (3 * pump(t), 0, 0))
    c.f("head", "rotation", lambda t: (0, 0, tremor(t, 50, 51, 54, 58, 5.0, 15, 5)))
    side(c, "frill", (0, (0, 0, 0)), (PL, (0, 8, 0)), (SK, (0, -36, 6), "io"), (44, (0, -38, 6)), (49, (0, 24, -4), "in"), (56, (0, 18, -2)),
         (74, (0, 0, 0), "io"))
    sidef(c, "frill", lambda t: (0, -4 * pump(t), 0))
    side(c, "fin", (0, (0, 0, 0)), (SK, (0, -22, 10), "io"), (44, (0, -24, 12)), (49, (0, 26, -6), "in"), (74, (0, 0, 0), "io"))
    return finish(c)


def anim_gravity_tide():
    """gravity_tide 16+122+16 = 154 (stage 3): it coils round into a ring, the head raised over it (0-16); six waves of
    20 ticks from 16, pull, push in turn: as a pull draws everything in, the ring clenches and the maw gapes, and snaps
    shut as its core crushes (35, 75, 115); as a push drives everything out, the ring loosens, the frills and fins flare
    and it roars; uncoils into its stage-3 hover by 154."""
    c = attack_clip("gravity_tide", 16, 122, 16, ends=(6, 146))
    W = beat("attack.gravity_tide", "waves", (16, 36, 56, 76, 96, 116))
    CR = beat("attack.gravity_tide", "crushes", (35, 75, 115))
    held = S((0, 0), (16, 1.0, "io"), (138, 1.0), (154, 0.0, "io"))
    # +1 through a pull wave (tightening toward its crush), -1 through a push wave (loosening, then back)
    pull = lambda t: sum(env(t, tk(a), tk(a + 14), tk(a + 18), tk(a + 20), "io", "snap") for a in W[0::2])
    push = lambda t: sum(math.sin(math.pi * min(1.0, max(0.0, (t / 0.05 - a) / 20.0))) for a in W[1::2])
    curl(c, held, lambda t: 22.0 * (1 + 0.18 * pull(t) - 0.22 * push(t)), pitch=0.4)
    c.rot("neck", K((0, (0, 0, 0)), (16, (-10, 18, 0), "io"), (138, (-10, 18, 0)), (154, (0, 0, 0), "io")))
    crush = lambda t: sum(pulse(t, a, 1, 5) for a in CR)
    c.f("neck", "rotation", lambda t: (8 * crush(t) - 6 * push(t), 0, 0))
    c.rot("body", K((0, (0, 0, 0)), (16, (-4, 0, -6), "io"), (138, (-4, 0, -6)), (154, (0, 0, 0), "io")))
    c.f("body", "rotation", lambda t: (tremor(t, 16, 20, 134, 138, 0.8, 21), 0, 0))
    c.rot("jaw", K((0, (0, 0, 0)), (16, (14, 0, 0), "io"), (138, (14, 0, 0)), (150, (0, 0, 0), "io"), (154, (0, 0, 0))))
    c.f("jaw", "rotation", lambda t: (26 * pull(t) * (1 - min(1.0, 4 * crush(t))) + 18 * push(t), 0, 0))
    side(c, "frill", (0, (0, 0, 0)), (16, (0, -20, 6), "io"), (138, (0, -20, 6)), (154, (0, 0, 0), "io"))
    sidef(c, "frill", lambda t: (0, -18 * push(t) + 10 * pull(t), 6 * push(t)))
    side(c, "fin", (0, (0, 0, 0)), (16, (0, -6, 10), "io"), (138, (0, -6, 10)), (154, (0, 0, 0), "io"))
    sidef(c, "fin", lambda t: (0, -10 * push(t) + 12 * pull(t), 18 * push(t) - 8 * pull(t)))
    return finish(c)


# ------------------------------------------------------------------------------------------------ scenes

def anim_stagger():
    """stagger (50): knocked back, its head jerking up (0-4), slumps, the head drooping, the body sagging and sinking, the
    jaw hanging open, the frills and fins limp (4-12), hangs there with feeble twitches (12-38), shakes its head and
    lifts itself back into its hover (38-50, the rest pose at 50)."""
    assert TIMINGS.scene("stagger") == 50, "stagger: authored for 50 ticks"
    c = Clip("stagger", tk(TIMINGS.scene("stagger")))
    twitch = lambda t: math.sin(TAU * (t - tk(12)) / tk(18)) * env(t, tk(12), tk(16), tk(34), tk(38))
    sag = S((0, 0), (4, -0.3, "out"), (12, 1.0, "io"), (38, 1.0), (46, 0.0, "io"), (50, 0.0))
    for k in range(1, NCH):
        droop = -2.0 if k < 4 else -4.0
        c.f(CHAIN[k], "rotation", lambda t, d=droop: np.array([d * sag(t), 0.0, 0.0]))
    wave(c, lambda t: TAU * t / tk(18), lambda t: 0.35 * env(t, tk(12), tk(16), tk(34), tk(38)), IDLE_YA, IDLE_PA)
    c.rot("body", K((0, (0, 0, 0)), (4, (-12, 0, 4), "out"), (12, (12, 0, -4), "io"), (38, (10, 0, -4)), (46, (-2, 0, 0), "out"), (50, (0, 0, 0))))
    c.pos("body", K((0, (0, 0, 0)), (4, (0, 1.0, 3.0), "out"), (12, (0, -1.0, 1.0)), (38, (0, -1.0, 1.0)), (50, (0, 0, 0), "io")))
    c.pos("root", K((0, (0, 0, 0)), (4, (0, 1.0, 0)), (12, (0, -5.0, 0), "io"), (38, (0, -6.0, 0)), (46, (0, 1.0, 0), "out"), (50, (0, 0, 0))))
    c.rot("neck", K((0, (0, 0, 0)), (4, (-20, 0, 0), "out"), (12, (28, 0, 0), "io"), (38, (26, 0, 0)), (43, (-6, 0, 0), "io"), (50, (0, 0, 0))))
    c.f("neck", "rotation", lambda t: (3 * twitch(t), tremor(t, 38, 39, 42, 45, 6.0, 12, 2), 0))
    c.rot("head", K((0, (0, 0, 0)), (4, (-8, 0, 0), "out"), (12, (10, 6, -8)), (38, (10, 4, -8)), (45, (0, 0, 0), "io"), (50, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (4, (30, 0, 0), "out"), (12, (18, 0, 0)), (38, (16, 0, 0)), (46, (0, 0, 0), "io"), (50, (0, 0, 0))))
    side(c, "frill", (0, (0, 0, 0)), (4, (0, -24, 8), "out"), (12, (0, 22, -10)), (38, (0, 20, -10)), (46, (0, -4, 2)), (50, (0, 0, 0)))
    side(c, "fin", (0, (0, 0, 0)), (4, (0, -10, 20), "out"), (12, (0, 14, -18)), (38, (0, 12, -18)), (44, (0, -6, 10)), (50, (0, 0, 0)))
    sidef(c, "fin", lambda t: (0, 0, 5 * twitch(t)))
    return finish(c)


def _transition(c, frm, to):
    """phase2 / phase3 (70): from stage ``frm``'s posture, a jolt (0-3), it coils in, the head bowed, frills and fins
    folded (3-12), bursts out straight and stretched, the head up, the jaw wide, frills, fins and fan spread (12-16,
    the flare: its scales blaze), holds it roaring and shimmering (16-44), settles into stage ``to``'s posture by 60."""
    assert TIMINGS.scene("transition", "cinematic") == 70, "stage change: authored for 70 ticks"
    F = TIMINGS.beat("phase", "flare")[0]
    assert F == 16, "stage change: the flare is authored on 16"
    a, b = POSE[frm], POSE[to]
    # The postures: from frm's (all of it at 0) to to's (all of it from 60), through the burst.
    base_pose(c, frm, S((0, 1.0), (12, 0.0, "io"), (70, 0.0)))
    base_pose(c, to, S((0, 0.0), (44, 0.0), (60, 1.0, "io"), (70, 1.0)))
    coil_in = S((0, 0), (3, 0.1), (12, 1.0, "io"), (14, 0.0, "snap"), (70, 0.0))
    curl(c, coil_in, 16.0)
    trem = lambda t, amp, seed=0: tremor(t, F, F + 3, 40, 46, amp, 20, seed)
    wave(c, lambda t: TAU * t / tk(14), E(F, F + 4, 40, 48), (2.0, 14.0), (0.0, 3.0))
    c.rot("body", K((0, (0, 0, 0)), (3, (6, 0, 0), "out"), (12, (8, 0, 0)), (F, (-12, 0, 0), "snap"), (44, (-10, 0, 0)), (60, (0, 0, 0), "io"),
                    (70, (0, 0, 0))))
    c.rot("seg1", K((0, (0, 0, 0)), (12, (0, 0, 0)), (F, (6, 0, 0), "snap"), (44, (5, 0, 0)), (60, (0, 0, 0), "io"), (70, (0, 0, 0))))
    c.rot("neck", K((0, (0, 0, 0)), (3, (10, 0, 0), "out"), (12, (18, 0, 0), "io"), (F, (-24, 0, 0), "snap"), (44, (-22, 0, 0)), (60, (0, 0, 0), "io"),
                    (70, (0, 0, 0))))
    c.f("neck", "rotation", lambda t: (trem(t, 1.6), trem(t, 1.2, 3), 0))
    c.rot("jaw", K((0, (0, 0, 0)), (3, (6, 0, 0)), (12, (0, 0, 0)), (F, (42, 0, 0), "snap"), (44, (38, 0, 0)), (56, (0, 0, 0), "io"), (70, (0, 0, 0))))
    c.f("jaw", "rotation", lambda t: (trem(t, 2.0, 1), 0, 0))
    c.f("head", "rotation", lambda t: (0, 0, trem(t, 2.5, 5)))
    side(c, "frill", (0, (0, 0, 0)), (12, (0, 26, -8), "io"), (F, (0, -40, 14), "snap"), (44, (0, -36, 12)), (60, (0, 0, 0), "io"), (70, (0, 0, 0)))
    sidef(c, "frill", lambda t: (0, 3 * math.sin(t * 90) * env(t, tk(F), tk(F + 2), tk(40), tk(44)), 0))
    for _, nm in SIDES:
        c.scl(f"frill_{nm}", K((0, (1, 1, 1)), (12, (1, 1, 1)), (F, (1.2, 1.2, 1.2), "snap"), (44, (1.16, 1.16, 1.16)), (60, (1, 1, 1), "io"),
                               (70, (1, 1, 1))))
    side(c, "fin", (0, (0, 0, 0)), (12, (0, 28, -10), "io"), (F, (0, -14, 30), "snap"), (44, (0, -12, 26)), (60, (0, 0, 0), "io"), (70, (0, 0, 0)))
    c.scl("fan", K((0, (1, 1, 1)), (12, (1, 0.9, 0.9)), (F, (1, 1.15, 1.1), "snap"), (44, (1, 1.12, 1.08)), (60, (1, 1, 1), "io"), (70, (1, 1, 1))))
    return finish(c)


def anim_phase2():
    c = Clip("phase2", tk(TIMINGS.scene("transition", "cinematic")))
    return _transition(c, 0, 1)


def anim_phase3():
    c = Clip("phase3", tk(TIMINGS.scene("transition", "cinematic")))
    return _transition(c, 1, 2)


def anim_intro():
    """intro (120): coiled tight in a ball inside the nebula rift that opens behind it, its head tucked in, breathing,
    trembling (0-12); uncoils out of the rift from 12, the head first, each element of its body unwinding a tick after
    the one before, drawing out of the rift toward the players (12-28: Java's rift closes behind it from 28); settles
    into its hover (28-38: near the base pose before the veterans' 40-tick intro cuts it); rears up and roars, the jaw
    wide, frills and fins flared, the tail lashing (44-60, the roar at 60), holds it, then sweeps its body through a
    great S (60-96) and settles into its hover (96-112, the rest pose by 112)."""
    assert (TIMINGS.scene("intro", "cinematic"), TIMINGS.scene("intro", "veteran")) == (120, 40), "intro: authored for 120 / 40"
    c = Clip("intro", tk(TIMINGS.scene("intro", "cinematic")))
    U = TIMINGS.beat("intro", "uncoil")[0]
    CL = TIMINGS.beat("intro", "close")[0]
    R = TIMINGS.beat("intro", "roar")[0]
    assert U == 12 and CL == 28 and R == 60, "intro: the clip is authored for the beats 12, 28, 60"
    breathe = lambda t: math.sin(TAU * t / tk(14)) * env(t, 0, tk(2), tk(U - 2), tk(U))
    # the coil: each element unwinds over 8 ticks, a tick after the one before (the head first)
    for k in range(1, NCH):
        un = S((0, 1.0), (U + k - 1, 1.0), (U + k + 7, 0.0, "io"), (120, 0.0))
        c.f(CHAIN[k], "rotation", lambda t, k=k, un=un: np.array([-2.0 * un(t), -CURL_W[k] * 38.0 * un(t) * (1 + 0.06 * breathe(t)), 0.0]))
    c.f("body", "rotation", lambda t, un=S((0, 1.0), (U, 1.0), (U + 8, 0.0, "io"), (120, 0.0)): np.array([0.0, -16.0 * un(t), 0.0]))
    c.pos("root", K((0, (0, 0, 32)), (U, (0, 0, 32)), (CL - 2, (0, 0, 0), "io"), (44, (0, 0, 0)), (60, (0, 3, 0), "io"), (88, (0, 3, 0)),
                    (104, (0, 0, 0), "io"), (120, (0, 0, 0))))
    c.f("root", "position", lambda t: (0, 0.6 * breathe(t), 0))
    c.rot("neck", K((0, (20, 30, 0)), (U, (20, 30, 0)), (U + 8, (-16, 0, 0), "io"), (CL, (-6, 0, 0)), (38, (0, 0, 0), "io"), (44, (0, 0, 0)),
                    (R, (-24, 0, 0), "io"), (80, (-20, 0, 0)), (96, (-8, 0, 0)), (112, (0, 0, 0), "io"), (120, (0, 0, 0))))
    c.f("neck", "rotation", lambda t: (tremor(t, 4, 8, U - 1, U, 1.5, 22) + tremor(t, R - 2, R, 76, 82, 1.6, 21),
                                       tremor(t, R - 2, R, 76, 82, 1.2, 17, 3), 0))
    c.rot("head", K((0, (12, 0, 0)), (U, (12, 0, 0)), (U + 8, (0, 0, 0), "io"), (120, (0, 0, 0))))
    c.rot("body", K((0, (0, 0, 0)), (44, (0, 0, 0)), (R, (-22, 0, 0), "io"), (80, (-18, 0, 0)), (100, (0, 0, 0), "io"), (120, (0, 0, 0))))
    for bone, v in (("seg1", 12), ("seg2", 8), ("seg3", 3)):
        c.rot(bone, K((0, (0, 0, 0)), (44, (0, 0, 0)), (R, (v, 0, 0), "io"), (80, (v * 0.8, 0, 0)), (100, (0, 0, 0), "io"), (120, (0, 0, 0))))
    wave(c, lambda t: TAU * (t - tk(44)) / tk(18), E(46, 56, 96, 108), (6.0, 44.0), (1.0, 8.0))
    c.rot("jaw", K((0, (0, 0, 0)), (U + 4, (4, 0, 0)), (U + 10, (22, 0, 0), "out"), (CL + 2, (6, 0, 0)), (38, (0, 0, 0), "io"), (48, (6, 0, 0)),
                   (R, (46, 0, 0), "out"), (80, (40, 0, 0)), (92, (8, 0, 0), "io"), (104, (0, 0, 0)), (120, (0, 0, 0))))
    c.f("jaw", "rotation", lambda t: (tremor(t, R - 1, R + 1, 76, 82, 2.5, 15), 0, 0))
    side(c, "frill", (0, (0, 30, -10)), (U, (0, 30, -10)), (U + 8, (0, -20, 6), "out"), (38, (0, 0, 0), "io"), (48, (0, 0, 0)),
         (R, (0, -40, 14), "snap"), (80, (0, -34, 12)), (104, (0, 0, 0), "io"), (120, (0, 0, 0)))
    sidef(c, "frill", lambda t: (0, 3 * math.sin(t * 85) * env(t, tk(R), tk(R + 2), tk(76), tk(82)), 0))
    side(c, "fin", (0, (0, 30, -12)), (U, (0, 30, -12)), (U + 8, (0, -10, 18), "out"), (38, (0, 0, 0), "io"), (48, (0, 0, 0)),
         (R, (0, -14, 30), "out"), (80, (0, -12, 26)), (104, (0, 0, 0), "io"), (120, (0, 0, 0)))
    for _, nm in SIDES:
        c.scl(f"frill_{nm}", K((0, (1, 1, 1)), (48, (1, 1, 1)), (R, (1.2, 1.2, 1.2), "snap"), (80, (1.15, 1.15, 1.15)), (104, (1, 1, 1), "io"),
                               (120, (1, 1, 1))))
    return finish(c, ends="end")


# The middle of its head (bind space; NebulaLeviathan.HEAD_AT): where its last stardust bursts from.
HEAD_POINT = (0.0, 25.5, -18.0)


def death_part_centre(rg, mats, part):
    """The middle of a chain element (model pixels) under the pose ``mats``: halfway along its box."""
    piv = rg.pivot(part)
    off = 0.0 if part == "body" else SEG_LEN[part] / 2.0
    return rg.point(mats, part, piv + np.array([0.0, 0.0, off]))


def anim_death():
    """death (140, held), in the air: the blow rears it up in agony, jaw wide (0-6), death throes: great thrashing waves
    down its body, the jaw snapping, the head twisting (6-40), weakening, sagging and sinking (40-70), goes slack on 70
    with a last shudder and hangs in a loose curve, head drooping (70-80), and unravels into stardust from the tail
    inward, each part shrinking away over 4 ticks on its beat (82 ... 106), as its head lifts in a last look up; its
    body and head go last (110, gone by 114). Removed at 140."""
    assert TIMINGS.scene("death", "cinematic") == 140, "death: authored for 140 ticks"
    c = Clip("death", tk(TIMINGS.scene("death", "cinematic")), loop="hold")
    BL = TIMINGS.beat("death", "blow")[0]
    SL = TIMINGS.beat("death", "slack")[0]
    UN = TIMINGS.beat("death", "unravel")
    assert BL < 6 and 40 < SL and SL + 10 < UN[0] and len(UN) == NCH and UN[-1] + 4 < 140, "death: the beats must fit the clip"
    throes = lambda t: env(t, tk(6), tk(12), tk(36), tk(SL), "io", "io") * (1.0 - 0.6 * ease("io", (t / 0.05 - 36) / (SL - 36)))
    wave(c, lambda t: TAU * t / tk(14), throes, (8.0, 46.0), (2.0, 12.0))
    # the slack curve it hangs in once dead: a lazy C to its left, sagging in the middle (a U: the front tilted up, the
    # back half rising again toward the tail), the head hanging from it
    lazy = nl.joints_from_headings([0, 6, 12, 14, 10, 4, -2, -6, -6, -4])
    sag = nl.joints_from_headings([-12, -10, -7, -3, 1, 5, 8, 11, 13, 14])
    slack = S((0, 0), (SL, 0.0), (SL + 10, 1.0, "io"), (140, 1.0))
    for k in range(1, NCH):
        c.f(CHAIN[k], "rotation", lambda t, k=k: np.array([sag[k] * slack(t), lazy[k] * slack(t), 0.0])
            + np.array([1.5 * shake(t, 10 + k, 1.0, k) * env(t, tk(SL), tk(SL + 1), tk(SL + 2), tk(SL + 5)), 0.0, 0.0]))
    c.rot("body", K((0, (0, 0, 0)), (BL + 3, (-16, 0, 0), "out"), (14, (-6, 0, 0)), (40, (2, 0, 0)), (SL, (0, 0, 6), "io"), (SL + 10, (sag[0], 0, 10), "io"),
                    (140, (sag[0], 0, 10))))
    c.f("body", "rotation", lambda t: (tremor(t, 8, 12, 34, 40, 2.0, 18), tremor(t, 8, 12, 34, 40, 1.5, 15, 2), 0))
    c.pos("root", K((0, (0, 0, 0)), (BL + 3, (0, 1.5, 2.0), "out"), (40, (0, 0, 0)), (SL, (0, -4.0, 0), "io"), (SL + 10, (0, -9.0, 0), "in"),
                    (SL + 13, (0, -8.0, 0), "out"), (SL + 16, (0, -9.0, 0)), (140, (0, -9.0, 0))))
    c.rot("neck", K((0, (0, 0, 0)), (BL + 3, (-26, 0, 0), "out"), (14, (-10, 10, 0)), (24, (-16, -14, 0)), (34, (-8, 12, 0)), (44, (4, 0, 0)),
                    (SL, (16, 0, 0), "io"), (SL + 10, (28, 0, 0), "io"), (96, (28, 0, 0)), (106, (-6, 0, 0), "io"), (140, (-6, 0, 0))))
    c.f("neck", "rotation", lambda t: (tremor(t, 6, 10, 36, 44, 3.0, 21, 1), tremor(t, 6, 10, 36, 44, 2.5, 16, 3), 0))
    c.rot("head", K((0, (0, 0, 0)), (BL + 3, (-10, 0, 0), "out"), (SL, (0, 0, -6)), (SL + 10, (6, 0, -16), "io"), (96, (6, 0, -16)),
                    (106, (-8, 0, -4), "io"), (140, (-8, 0, -4))))
    spasm = lambda t: max(0.0, math.sin(TAU * t / tk(9))) ** 3 * env(t, tk(8), tk(12), tk(36), tk(46))
    c.rot("jaw", K((0, (0, 0, 0)), (BL + 2, (44, 0, 0), "snap"), (10, (30, 0, 0)), (40, (24, 0, 0)), (SL, (14, 0, 0)), (SL + 10, (22, 0, 0), "io"),
                   (140, (22, 0, 0))))
    c.f("jaw", "rotation", lambda t: (-14 * spasm(t), 0, 0))
    side(c, "frill", (0, (0, 0, 0)), (BL + 3, (0, -34, 10), "out"), (40, (0, -10, 2)), (SL, (0, 10, -4)), (SL + 10, (0, 24, -12), "io"), (140, (0, 24, -12)))
    side(c, "fin", (0, (0, 0, 0)), (BL + 3, (0, -14, 26), "out"), (40, (0, 0, 6)), (SL, (0, 10, -6)), (SL + 10, (0, 18, -22), "io"), (140, (0, 18, -22)))
    sidef(c, "fin", lambda t: (0, 0, 12 * math.sin(TAU * t / tk(7)) * env(t, tk(8), tk(12), tk(34), tk(42))))
    c.rot("fan", K((0, (0, 0, 0)), (SL, (0, 0, 0)), (SL + 10, (8, 6, 0), "io"), (140, (8, 6, 0))))
    # the unravelling: each part shrinks away over 4 ticks from its beat, the tail (with its fan) first; the body last,
    # its head and fins with it (children go with their parent)
    gone = lambda t, a: 1.0 if t < tk(a) else max(0.0, 1.0 - ease("in", (t - tk(a)) / tk(4)))
    for k, part in enumerate(reversed(CHAIN)):
        c.f(part, "scale", lambda t, a=UN[k]: (gone(t, a),) * 3)
    finish(c, ends="start")
    return c


def death_check(c):
    """Asserts each part's middle, as it starts to unravel, is where Java's dust points (``dust_0`` .. ``dust_9``, tail
    first) say, and its head, as the last part goes, where ``death_head`` says: the stardust comes from there
    (NebulaLeviathan.DEATH_DUST, DEATH_HEAD). Prints the measured points on failure."""
    UN = TIMINGS.beat("death", "unravel")
    got, bad = [], []
    for k, part in enumerate(reversed(CHAIN)):
        mats = rig().matrices(rk.clip_pose(c, tk(UN[k])))
        p = death_part_centre(rig(), mats, part)
        got.append(p)
        want = np.asarray(TIMINGS.point(f"dust_{k}"), float)
        if np.linalg.norm(p - want) > 1.5:
            bad.append(k)
    mats = rig().matrices(rk.clip_pose(c, tk(UN[-1])))
    head = rig().point(mats, "head", HEAD_POINT)
    if bad or np.linalg.norm(head - np.asarray(TIMINGS.point("death_head"), float)) > 1.5:
        pts = ", ".join(f"new Vec3({p[0]:.1f}, {p[1]:.1f}, {p[2]:.1f})" for p in got)
        raise AssertionError(f"death: parts {bad} unravel away from Java's dust points (or its head from death_head); the clip "
                             f"has: {pts}; head new Vec3({head[0]:.1f}, {head[1]:.1f}, {head[2]:.1f})")
    return got


def lowest_point(c, t):
    """The lowest pivot of the model (model pixels over its feet) at clip time t: what its sagging body needs under it."""
    mats = rig().matrices(rk.clip_pose(c, t))
    return min(rig().point(mats, b, rig().pivot(b))[1] for b in rig().bones)


def anim_phase_legacy():
    """"phase": the 1.x stage-change clip, kept as the fallback the AI's grounding pulse names (unused: a flier never gets
    the pulse)."""
    return nl.anim_phase()


# ------------------------------------------------------------------------------------------------ the set

def clips():
    return [anim_idle_p(0), anim_idle_p(1), anim_idle_p(2), anim_fly_p(0), anim_fly_p(1), anim_fly_p(2),
            anim_intro(), anim_phase2(), anim_phase3(), anim_death(), anim_stagger(), anim_phase_legacy(),
            anim_void_bite(), anim_nebula_breath(), anim_coil(), anim_tail_whip(), anim_star_rain(), anim_burrow_dive(),
            anim_starspawn(), anim_devour(), anim_gravity_tide()]


# Key ticks per clip for the sheets (animkit.sheet) and the stage the clip plays in: an attack's in server ticks (the
# timing table's), shown at the clip tick that plays then; a scene's or loop's in clip ticks.
SHEETS = {
    "idle": (1, "0:base,20:,40:,60:"),
    "idle_p2": (2, "0:base,15:,30:,45:"),
    "idle_p3": (3, "0:base,10:,20:,30:"),
    "fly": (1, "0:base,10:,20:,30:"),
    "fly_p2": (2, "0:base,8:,16:,24:"),
    "fly_p3": (3, "0:base,6:,12:,18:"),
    "intro": (1, "0:coiled,14:UNCOIL,18:,24:,30:,40:veteran end,60:ROAR,80:,96:,120:settled"),
    "phase2": (2, "0:start,12:coiled,16:FLARE,30:,52:,70:end"),
    "phase3": (3, "0:start,12:coiled,16:FLARE,30:,52:,70:end"),
    "stagger": (1, "0:hit,4:reels,12:slumped,26:hanging,42:shakes,50:end"),
    "death": (1, "4:blow,26:throes,60:weakening,80:SLACK,90:unravel,100:,106:,112:"),
    "attack.void_bite": (1, "0:start,8:reared,11:lunge,14:IMPACT bite,22:,32:end"),
    "attack.nebula_breath": (1, "0:start,10:reared,14:IMPACT pulse 1,26:pulse 2,46:,56:end"),
    "attack.coil": (1, "0:start,6:swoop,13:,20:IMPACT squeeze,32:squeeze,66:"),
    "attack.tail_whip": (1, "0:start,12:cocked,16:IMPACT lash,18:,22:,34:end"),
    "attack.star_rain": (2, "0:start,10:roar,22:IMPACT wave 1,34:wave 2,56:,64:end"),
    "attack.burrow_dive": (2, "4:reared,10:plunged,18:under,27:,30:IMPACT burst,40:"),
    "attack.starspawn": (2, "0:start,12:curled,16:IMPACT,18:,24:,34:end"),
    "attack.devour": (3, "6:,12:sunk,30:inhale,48:lunge,50:IMPACT swallow,62:"),
    "attack.gravity_tide": (3, "0:start,16:IMPACT pull,35:crush,44:push,138:,154:end"),
}


def euler_check(data):
    """No rotation key pair of the exported file turns the long way round (animkit.euler, through euler_local.check:
    ``SPIN_BONES`` left out), over the model's rest rotations. Both builds run it: this script's ``write`` and
    nebula_leviathan.py's ``main``."""
    return euler_local.check(data, _rests(), NAME, SPIN_BONES, rig().bones)


def write(names=None):
    """Exports the animation file only (no texture painting): the quick loop while posing."""
    cl = clips()
    death_check(next(c for c in cl if c.name == "death"))
    data = tl.export_anims(cl, tl.asset_paths(NAME)["anim"], NAME)
    euler_check(data)
    return data


# Sheet framing: the serpent is long (its head 2 blocks before its hitbox, its tail 6 behind), so each view is centred
# on the rest pose's middle in that view (fixed for the whole sheet: the clip's own motion shows).
SHEET_VIEWS = (("3/4", 35, -12), ("side", 90, -6), ("top", 90, -78))


def _sheet(n, keys, stage, views=SHEET_VIEWS, scale=1.7, frame=(180, 110), cols=6):
    """animkit.sheet's key-frame sheet with a centre per view (the rest pose's middle in that view)."""
    from PIL import Image, ImageDraw
    from animkit import sheet
    geo, tex, glow, anims = sheet._assets(FAMILY, NAME, stage)
    anim = anims[n]
    fw, fh = frame
    W, H = int(fw * scale), int(fh * scale)
    faces = gp.collect_faces(geo, {})
    allp = np.concatenate([f[2] for f in faces])
    centres = {}
    for v, yaw, pitch in views:
        q = allp @ gp.view_matrix(yaw, pitch).T
        centres[v] = ((q[:, 0].max() + q[:, 0].min()) / 2, (q[:, 1].max() + q[:, 1].min()) / 2 - 4)
    ncol = min(cols, len(keys))
    blocks = (len(keys) + ncol - 1) // ncol
    top = 18
    img = Image.new("RGB", (W * ncol, (H * len(views) + 4) * blocks + top), (18, 18, 22))
    d = ImageDraw.Draw(img)
    L = anim.get("animation_length", 0)
    d.text((6, 3), f"{NAME} {n} (stage {stage}, {L:.2f}s = {round(L * 20)} ticks)", fill=(255, 255, 255))
    for i, (tick, label) in enumerate(keys):
        pose = gp.sample_anim(anim, tick / 20.0)
        for r, (v, yaw, pitch) in enumerate(views):
            im = gp.render(geo, tex, glow, pose, yaw=yaw, pitch=pitch, scale=scale, size=(W, H), center=centres[v])
            dd = ImageDraw.Draw(im)
            dd.text((5, 4), f"t{tick:g} {label}", fill=(255, 236, 140) if "IMPACT" in label.upper() else (230, 230, 240))
            if i == 0:
                dd.text((5, H - 14), v, fill=(150, 150, 165))
            img.paste(im, ((i % ncol) * W, top + (i // ncol) * (H * len(views) + 4) + r * H))
    os.makedirs(sheet.out_dir(FAMILY), exist_ok=True)
    out = os.path.join(sheet.out_dir(FAMILY), f"{NAME}_{n.replace('.', '_')}_s{stage}.png")
    img.save(out)
    return out


def sheets(names=None):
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
        out.append(_sheet(n, keys, stage))
    return out


if __name__ == "__main__":
    import sys
    write()
    for p in sheets(sys.argv[1:] or None):
        print(p)
