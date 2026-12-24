"""Frost Shardling: the Frost Titan's minion, a knee-high golem of glacial ice broken off the titan.

A hunched body of the titan's ice over its dark frozen stone, its heart a sliver of the titan's blazing core, a
spray of crystals on its back, and for a right arm one great glowing shard it brings down overhead. Same materials,
palette and texel density as the titan (frost_titan.SHADERS), so it reads as a piece of it standing beside it.

Run: python frost_shardling.py [--preview]
"""
import math
import sys

import numpy as np

import titanlib as tl
import frost_titan as ft
from titanlib import Clip, edge_term, env, fbm, ease, ramp, shake, vgrad, worley
from anim_helpers import TAU

NAME = "frost_shardling"
HITBOX = (0.8, 1.25)
FRAME = (40, 48)

# =============================================================================== geometry


def build_model():
    m = tl.Model(NAME)
    # ---- legs: short stone thighs in ice greaves, broad ice feet
    for s, nm in ((-1, "right"), (1, "left")):
        leg = m.bone(f"{nm}_leg", "root", (2.3 * s, 6.5, 0.4))
        leg.boxb(2.3 * s, 2.5, 0.4, 3, 4, 3, "stone")                                     # thigh
        leg.box((2.4 * s, 4.3, -1.3), (3, 4, 1), "ice", rot=[-10, 0, 0])                  # greave
        leg.boxb(2.4 * s, 0, -0.5, 4, 3, 5, "ice")                                        # foot

    body = m.bone("body", "root", (0, 7, 0.4))
    body.boxb(0, 5.5, 0.4, 7, 3, 5, "stone")                                              # pelvis
    body.box((0, 6.4, -2.3), (5, 2, 1), "ice", rot=[-8, 0, 0])                            # belt plate

    # ---- torso: the titan's dark frozen stone under plates of its ice, hunched forward
    chest = m.bone("chest", "body", (0, 8, 0.4), rotation=[16, 0, 0])
    chest.boxb(0, 8, 0.6, 8, 6, 6, "stone", heart_cracks=True)                            # stone body, cracked open
    chest.boxb(0, 13.6, 0.6, 10, 3, 7, "ice")                                             # ice yoke over the shoulders
    chest.box((-4.25, 10.6, 0.2), (1, 5, 4), "ice", rot=[0, 0, 6])                        # flank plates
    chest.box((4.25, 10.6, 0.2), (1, 5, 4), "ice", rot=[0, 0, -6])
    chest.box((0, 11.2, 3.95), (7, 5, 1), "ice", rot=[8, 0, 0])                           # back plate

    heart = m.bone("heart", "chest", (0, 10.6, -3.0))                                     # a sliver of the titan's core
    heart.box((0, 10.6, -3.0), (3, 3, 1), "core_frame", rot=[0, 0, 45])
    heart.box((0, 10.6, -3.55), (2, 2, 1), "core", rot=[0, 0, 45], inflate=0.05)

    # ---- the crystals on its back, one towering (each its own bone: they burst apart when it shatters)
    for nm, base, d, L, w, mat, segs in (
            ("back_shard", (0.4, 13.2, 3.4), (0.1, 1.0, 0.8), 13, 4.4, "glacier", None),
            ("back_shard_r", (-3.0, 12.6, 3.0), (-0.75, 1.0, 0.65), 7, 3, "crystal", [0.6, 0.4]),
            ("back_shard_l", (3.2, 12.0, 3.0), (0.8, 0.8, 0.7), 6, 2.6, "crystal", [0.6, 0.4])):
        m.bone(nm, "chest", base).spike(base, d, L, w, mat, segs=segs)

    # ---- head: sunk low between the shoulders, a stone skull behind a glowing visor, an ice brow and crown crystal
    neck = m.bone("neck", "chest", (0, 15.4, -0.8), rotation=[-18, 0, 0])
    head = m.bone("head", "neck", (0, 15.6, -1.4))
    head.boxb(0, 14.6, -2.4, 5, 4, 5, "stone")                                            # skull
    head.box((0, 16.4, -5.15), (5, 3, 1), "face")                                         # visor plate
    head.box((0, 18.35, -4.4), (6, 1, 3), "ice", rot=[14, 0, 0])                          # brow ridge
    head.box((0, 14.9, -4.75), (4, 1, 2), "ice", rot=[-6, 0, 0])                          # jaw plate
    head.spike((0.3, 18.4, -2.2), (0.1, 1.0, 0.5), 6, 2.4, "crystal", segs=[0.6, 0.4])    # crown crystal
    head.spike((-1.9, 18.2, -1.4), (-0.6, 1.0, 0.4), 3, 2, "crystal", segs=[1.0])

    # ---- right arm: the shard. A stone arm under an ice pauldron, the forearm one great glowing shard
    arm = m.bone("right_arm", "chest", (-5.6, 14.8, 0.6), rotation=[-18, 0, 10])
    arm.boxb(-6.3, 10.6, 0.6, 3, 5, 3, "stone")                                           # upper arm
    arm.box((-6.7, 15.0, 0.6), (5, 3, 5), "ice", rot=[0, 0, -16])                         # pauldron
    arm.spike((-7.8, 16.2, 1.2), (-0.7, 1.0, 0.25), 7, 3, "crystal", segs=[0.6, 0.4])    # pauldron cluster
    arm.spike((-6.4, 16.8, -0.9), (-0.25, 1.0, -0.45), 4, 2, "crystal", segs=[0.6, 0.4])
    fore = m.bone("right_forearm", "right_arm", (-6.3, 10.9, 0.6), rotation=[-22, 0, 0])
    fore.boxb(-6.4, 7.4, 0.6, 4, 4, 4, "fist")                                            # cracked bracer
    fore.spike((-6.4, 8.6, 0.6), (0.0, -1.0, -0.22), 10, 5, "glacier", segs=[0.42, 0.33, 0.25])  # the shard
    fore.spike((-8.5, 9.0, 0.6), (-1.0, -0.5, 0.05), 3, 2, "crystal", segs=[1.0])         # a splinter

    # ---- left arm: smaller, an ice fist
    arm = m.bone("left_arm", "chest", (5.4, 14.6, 0.6), rotation=[-10, 0, -8])
    arm.boxb(5.9, 11.0, 0.6, 3, 4, 3, "stone")                                            # upper arm
    arm.box((6.3, 15.0, 0.6), (4, 2, 4), "ice", rot=[0, 0, 14])                           # shoulder plate
    fore = m.bone("left_forearm", "left_arm", (5.9, 11.2, 0.6), rotation=[-14, 0, 0])
    fore.boxb(6.0, 7.6, 0.6, 3, 4, 3, "stone")                                            # forearm
    fore.boxb(6.1, 4.2, 0.4, 4, 4, 4, "fist")                                             # ice fist
    return m

# =============================================================================== shaders
# The titan's own materials; only the visor is new.


def shade_face(ctx):
    """The visor plate: dark frozen stone with one glowing slit across it, its light spilling onto the stone."""
    rgb, _, _ = ft.shade_stone(ctx)
    rgb = rgb * 0.78
    glow = np.zeros(ctx.N, dtype=bool)
    if ctx.face == "north":
        x = (ctx.s - 0.5) * 2
        y = (0.5 - ctx.t) * 2
        slit = (np.abs(y - 0.05) < 0.2) & (np.abs(x) < 0.78)
        core = (np.abs(y - 0.05) < 0.08) & (np.abs(x) < 0.62)
        halo = (np.abs(y - 0.05) < 0.42) & (np.abs(x) < 0.92) & ~slit
        rgb[halo] = rgb[halo] * 0.45 + np.array([40, 170, 240]) * 0.55
        rgb[slit] = ft.EYE[1]
        rgb[core] = ft.EYE[2]
        glow = slit | halo
    return rgb, 255, glow


# glowing fractures running out from the heart over the belly and flanks (heart centre and rays in the torso's front)
HEART = (0.0, 10.6)
HEART_RAYS = [(-96, 2.6), (-40, 3.2), (-142, 3.0), (28, 2.6), (148, 2.4), (88, 1.8)]


def _heart_crack_lines():
    rng = np.random.RandomState(7)
    lines = []
    for ang, length in HEART_RAYS:
        a = math.radians(ang)
        d = np.array([math.cos(a), math.sin(a)])
        n = np.array([-d[1], d[0]])
        pts = []
        for k in range(4):
            r = 1.6 + length * k / 3
            off = 0 if k == 0 else rng.uniform(-0.5, 0.5)
            q = np.array(HEART) + d * r + n * off
            pts.append((q[0], q[1]))
        lines.append(pts)
    return lines


HEART_LINES = _heart_crack_lines()


def shade_stone(ctx):
    """The titan's dark frozen stone at the shardling's size: the same palette, rime and glowing cracks, the grain
    finer and the rime sparser, so the small body stays dark and the ice and glow read against it. The torso's front
    is cracked open around the heart."""
    p = ctx.p
    n1 = fbm(p, 0.21, 3, seed=1)
    f1, f2, cid = worley(p, 0.24, seed=3)
    v = 0.44 + (n1 - 0.5) * 0.42 + (cid - 0.5) * 0.2
    v -= ((f2 - f1) < 0.07) * 0.2
    v += (ft._texel_hash(ctx, 5) - 0.5) * 0.07
    v += edge_term(ctx, 0.16, 0.16, 0.05) + vgrad(ctx, 0.14) - ctx.ao * 0.6
    v += 0.1 * max(0, ctx.nw[1]) - 0.1 * max(0, -ctx.nw[1])
    rgb = ramp(ft.STONE, v)
    rime = (fbm(p, 0.32, 3, seed=8) + max(0, ctx.nw[1]) * 0.5 - ctx.ao * 0.3) > 0.8
    rv = 0.35 + (fbm(p, 0.6, 2, 2) - 0.5) * 0.8 + edge_term(ctx, 0.3)
    rgb[rime] = ramp(ft.FROST, rv[rime])
    heart = ctx.params.get("heart_cracks") and ctx.face == "north"
    glow = np.zeros(ctx.N, dtype=bool) if heart else ft._crack_layer(ctx, rgb, freq=0.12, seed=11, density=0.55)
    if heart:
        x, y = p[:, 0], p[:, 1]
        d = np.full(ctx.N, 9.0)
        for line in HEART_LINES:
            d = np.minimum(d, tl.polyline_dist(x, y, line))
        r = np.hypot(x - HEART[0], y - HEART[1])
        taper = np.clip(1.2 - r / 6.0, 0.45, 1.0)
        halo = d < 1.0 * taper
        line_ = d < 0.55 * taper
        core = d < 0.28 * taper
        rgb[halo & ~line_] = rgb[halo & ~line_] * 0.55 + np.array([24, 90, 210]) * 0.45
        rgb[line_] = ft.CRACK[2]
        rgb[core] = ft.CRACK[4]
        glow = glow | line_ | halo
    return rgb, 255, glow


SHADERS = dict(ft.SHADERS)
SHADERS["stone"] = shade_stone
SHADERS["face"] = shade_face

# =============================================================================== animations

ARM_BONES = ("right_arm", "right_forearm", "left_arm", "left_forearm")


def anim_idle():
    T = 2.4
    c = Clip("idle", T, loop=True)
    w = lambda t, ph=0.0, h=1: math.sin(TAU * h * t / T + ph)
    c.f("body", "position", lambda t: (0, -0.22 * (1 - math.cos(TAU * t / T)) / 2, 0))
    c.f("chest", "rotation", lambda t: (-1.8 * w(t), 1.2 * w(t, 1.1), 0))
    c.f("right_arm", "rotation", lambda t: (2.5 * w(t, 0.6), 0, 1.5 * w(t, 0.2)))
    c.f("right_forearm", "rotation", lambda t: (-2.0 * w(t, 1.2), 0, 0))
    c.f("left_arm", "rotation", lambda t: (3.0 * w(t, 0.9), 0, -2.0 * w(t, 0.3)))
    c.f("left_forearm", "rotation", lambda t: (-3.0 * w(t, 1.5), 0, 0))
    # it looks about, a little twitchy (the head turn from the look direction adds to this)
    c.f("neck", "rotation", lambda t: (1.5 * w(t, 0.9), 7 * w(t, 0.0) + 2 * w(t, 1.0, 3), 1.5 * w(t, 2.0)))
    for k, b in enumerate(("back_shard", "back_shard_r", "back_shard_l")):
        c.f(b, "rotation", lambda t, k=k: (1.2 * w(t, k * 2.1, 2), 0, 1.0 * w(t, k * 1.3)))
    c.f("heart", "scale", lambda t: (1 + 0.08 * max(0.0, w(t, 0.0, 2)) ** 3,) * 3)
    return c


def anim_walk():
    T = 1.0
    c = Clip("walk", T, loop=True)
    ph = lambda t: TAU * t / T
    c.f("right_leg", "rotation", lambda t: (-30 * math.sin(ph(t)), 0, 0))
    c.f("left_leg", "rotation", lambda t: (30 * math.sin(ph(t)), 0, 0))
    # a lurching stomp: drop as each foot strikes, roll onto the planted leg
    c.f("body", "position", lambda t: (0, 0.5 - 1.3 * math.sin(ph(t)) ** 4, 0))
    c.f("body", "rotation", lambda t: (0, 6 * math.sin(ph(t)), -4 * math.sin(ph(t))))
    c.f("chest", "rotation", lambda t: (3 + 3 * math.sin(ph(t)) ** 4, -8 * math.sin(ph(t)), 2 * math.sin(ph(t))))
    # the heavy shard arm swings less and later than the fist
    c.f("right_arm", "rotation", lambda t: (14 * math.sin(ph(t) - 0.5), 0, 3 + 2 * math.sin(ph(t)) ** 2))
    c.f("right_forearm", "rotation", lambda t: (-6 - 6 * max(0.0, -math.sin(ph(t) - 0.9)), 0, 0))
    c.f("left_arm", "rotation", lambda t: (-24 * math.sin(ph(t) - 0.25), 0, -2 - 2 * math.sin(ph(t)) ** 2))
    c.f("left_forearm", "rotation", lambda t: (-10 - 10 * max(0.0, math.sin(ph(t) - 0.6)), 0, 0))
    c.f("neck", "rotation", lambda t: (-3 * math.sin(ph(t)) ** 4, 4 * math.sin(ph(t)), 3 * math.sin(ph(t))))
    for k, b in enumerate(("back_shard", "back_shard_r", "back_shard_l")):
        c.f(b, "rotation", lambda t, k=k: (2.5 * math.sin(2 * ph(t) - 0.8 - k), 0, 1.5 * math.sin(ph(t) - k)))
    return c


def anim_attack():
    """Overhead slam: the shard rises up behind its head as it leans back and twists (0..0.32 s), hangs there with a
    tremble (the tell, to 0.37 s), crashes down in front (impact 0.45 s, tick 9: the hit), shivers there, then it
    hauls the shard back up. 0.9 s (18 ticks)."""
    c = Clip("attack", 0.9)
    up, tell, hit, hold = 0.32, 0.37, 0.45, 0.6
    c.rot("right_arm", [(0, (0, 0, 0)), (up, (-140, 4, 10), "io"), (tell, (-146, 4, 12), "out"),
                        (hit, (-30, 0, 4), "in"), (hold, (-26, 0, 4), "lin"), (0.9, (0, 0, 0), "io")])
    c.rot("right_forearm", [(0, (0, 0, 0)), (up, (8, 0, 0)), (tell, (4, 0, 0), "out"),
                            (hit, (12, 0, 0), "in"), (hold, (10, 0, 0)), (0.9, (0, 0, 0))])
    c.f("right_arm", "rotation", lambda t: (shake(t, 22, 1.6), 0, shake(t, 17, 1.2, 1)) if up < t < tell else (0, 0, 0))
    c.rot("left_arm", [(0, (0, 0, 0)), (up, (-40, 0, -24)), (tell, (-42, 0, -26)), (hit, (16, 0, -18), "in"),
                       (hold, (14, 0, -18)), (0.9, (0, 0, 0))])
    c.rot("left_forearm", [(0, (0, 0, 0)), (up, (-34, 0, 0)), (hit, (-14, 0, 0), "in"), (0.9, (0, 0, 0))])
    c.rot("chest", [(0, (0, 0, 0)), (up, (-20, 22, -4)), (tell, (-22, 24, -4), "out"), (hit, (26, -14, 4), "in"),
                    (hold, (24, -12, 4)), (0.9, (0, 0, 0))])
    c.rot("neck", [(0, (0, 0, 0)), (up, (6, -14, 0)), (hit, (-20, 8, 0), "in"), (hold, (-18, 8, 0)), (0.9, (0, 0, 0))])
    c.rot("body", [(0, (0, 0, 0)), (up, (-6, 10, 0)), (tell, (-7, 11, 0)), (hit, (8, -8, 0), "in"), (hold, (8, -8, 0)),
                   (0.9, (0, 0, 0))])
    c.pos("body", [(0, (0, 0, 0)), (up, (0, 0.4, 0.9)), (tell, (0, 0.5, 1.0)), (hit, (0, -1.4, -1.6), "in"),
                   (hold, (0, -1.3, -1.5)), (0.9, (0, 0, 0))])
    c.rot("right_leg", [(0, (0, 0, 0)), (up, (10, 0, 0)), (hit, (-22, 0, 0), "in"), (hold, (-20, 0, 0)), (0.9, (0, 0, 0))])
    c.rot("left_leg", [(0, (0, 0, 0)), (up, (-8, 0, 0)), (hit, (16, 0, 0), "in"), (hold, (14, 0, 0)), (0.9, (0, 0, 0))])
    # the impact jolts through it; the back crystals whip forward and ring; its heart flares through the tell
    jolt = lambda t: env(t, hit, hit + 0.02, hit + 0.08, hold + 0.04)
    c.f("chest", "rotation", lambda t: (shake(t, 26, 2.2) * jolt(t), 0, 0))
    for k, b in enumerate(("back_shard", "back_shard_r", "back_shard_l")):
        c.rot(b, [(0, (0, 0, 0)), (up, (-8, 0, 0)), (tell, (-9, 0, 0)), (hit, (14, 0, (k - 1) * 4), "in"),
                  (hit + 0.12, (-5, 0, 0)), (0.9, (0, 0, 0))])
    c.f("heart", "scale", lambda t: (1 + 0.4 * env(t, up - 0.12, up, tell, hold + 0.1),) * 3)
    return c


def anim_spawn():
    """It bursts up out of the ice (root from 15 below the ground, overshooting), while its loose crystals and limbs
    fly in from around it and lock into place with a shiver. 1.0 s (20 ticks): it stands still meanwhile."""
    c = Clip("spawn", 1.0)
    c.pos("root", [(0, (0, -15, 0)), (0.12, (0, -14, 0), "in"), (0.5, (0, 1.2, 0), "out3"), (0.66, (0, -0.4, 0), "io"),
                   (0.8, (0, 0, 0), "io")])
    c.rot("root", [(0, (0, 25, 0)), (0.5, (0, -6, 0), "out3"), (0.8, (0, 0, 0), "io")])
    c.scl("root", [(0, (0.55, 0.4, 0.55)), (0.12, (0.6, 0.5, 0.6), "in"), (0.5, (1.04, 1.08, 1.04), "out3"),
                   (0.66, (1.02, 0.95, 1.02), "io"), (0.8, (1, 1, 1), "io")])
    # loose pieces arrive late, from outside, each from its own direction
    for b, off, spin, t0, t1 in (
            ("back_shard", (2, 12, 9), (40, 0, 30), 0.15, 0.62), ("back_shard_r", (-9, 7, 6), (30, 0, 60), 0.2, 0.66),
            ("back_shard_l", (9, 8, 6), (-30, 0, -50), 0.22, 0.7), ("right_forearm", (-8, -4, -6), (-60, 0, 30), 0.1, 0.6),
            ("left_forearm", (7, -3, -5), (-50, 0, -25), 0.12, 0.6), ("head", (0, 7, -4), (25, 40, 0), 0.25, 0.7)):
        c.pos(b, [(0, off), (t0, off), (t1, (0, 0, 0), "out3")])
        c.rot(b, [(0, spin), (t0, spin), (t1, (0, 0, 0), "out3")])
        c.scl(b, [(0, (0.2, 0.2, 0.2)), (t0, (0.25, 0.25, 0.25)), (t1, (1, 1, 1), "out")])
    # it rises hunched, then straightens and shakes the frost off; its heart flares as it locks together
    c.rot("chest", [(0, (24, 0, 0)), (0.5, (14, 0, 0)), (0.72, (-10, 0, 0), "out"), (1.0, (0, 0, 0), "io")])
    c.f("chest", "rotation", lambda t: (shake(t, 24, 2.0) * env(t, 0.66, 0.7, 0.8, 0.9), shake(t, 19, 1.8, 2) * env(t, 0.66, 0.7, 0.8, 0.9), 0))
    for s, nm in ((-1, "right"), (1, "left")):
        c.rot(f"{nm}_arm", [(0, (-40, 0, -50 * s)), (0.5, (-20, 0, -30 * s), "out"), (0.72, (-30, 0, -40 * s), "out"),
                            (1.0, (0, 0, 0), "io")])
    c.rot("neck", [(0, (20, 0, 0)), (0.6, (10, 0, 0)), (0.75, (-16, 0, 0), "out"), (1.0, (0, 0, 0), "io")])
    c.scl("heart", [(0, (0.2, 0.2, 0.2)), (0.62, (0.4, 0.4, 0.4)), (0.72, (1.7, 1.7, 1.7), "out"), (1.0, (1, 1, 1), "io")])
    return c


# Where each piece flies when it shatters: (bone, velocity x, y, z in units/s, spin deg/s, start delay).
SHATTER = [
    ("back_shard", (4, 40, 30), (260, 80, 160), 0.0),
    ("back_shard_r", (-34, 30, 18), (200, -120, 360), 0.015),
    ("back_shard_l", (34, 28, 18), (-220, 110, -340), 0.025),
    ("head", (0, 36, -28), (-280, 200, 80), 0.0),
    ("right_forearm", (-36, 16, -18), (-220, 0, 340), 0.03),
    ("left_forearm", (30, 12, -20), (-260, 0, -300), 0.035),
    ("right_arm", (-22, 22, 6), (90, 0, 260), 0.045),
    ("left_arm", (22, 18, 6), (90, 0, -240), 0.045),
]


# The bones this model spins on purpose, spared by the Euler check before every export (titanlib.euler_check): every
# piece its death bursts apart tumbles as it flies (SHATTER), in that clip only.
SPINS = tuple(("death", b) for b, *_ in SHATTER)


def anim_death():
    """It recoils (0..0.14 s), cracks with a shiver as its heart swells, then bursts apart (0.24 s): the heart pops,
    every crystal and limb flies out on its own arc, tumbling and shrinking, the torso and legs crumble into the
    ground; all gone by 0.95 s (it is removed at 1.0 s). 1.0 s, held."""
    c = Clip("death", 1.0, loop="hold")
    t0 = 0.24  # the burst
    c.rot("chest", [(0, (0, 0, 0)), (0.14, (-18, 0, 4), "out"), (t0, (-12, 0, 6)), (0.6, (40, 0, 20), "in"), (1.0, (40, 0, 20))])
    c.f("chest", "rotation", lambda t: (shake(t, 30, 3.0) * env(t, 0.12, 0.14, t0 - 0.02, t0), 0, shake(t, 27, 2.0, 2) * env(t, 0.12, 0.14, t0 - 0.02, t0)))
    for s, nm in ((-1, "right"), (1, "left")):
        c.rot(f"{nm}_arm", [(0, (0, 0, 0)), (0.14, (-30, 0, -36 * s), "out"), (t0, (-24, 0, -30 * s))])
    c.rot("neck", [(0, (0, 0, 0)), (0.14, (-22, 0, 0), "out"), (t0, (-18, 0, 6))])

    def fly(vel, spin, delay):
        def pos(t):
            u = max(0.0, t - t0 - delay)
            return (vel[0] * u, vel[1] * u - 110 * u * u, vel[2] * u)

        def rot(t):
            u = max(0.0, t - t0 - delay)
            return (spin[0] * u, spin[1] * u, spin[2] * u)
        return pos, rot

    for b, vel, spin, delay in SHATTER:
        pos, rot = fly(vel, spin, delay)
        c.f(b, "position", pos)
        c.f(b, "rotation", rot)
    # the loose pieces shrink away as they fly; the torso and legs slump and crumble into the ground
    shrink = lambda t: 1 - ease("in", (t - t0 - 0.2) / 0.5) if t > t0 + 0.2 else 1.0
    for b, _, _, _ in SHATTER:
        c.f(b, "scale", lambda t: (shrink(t),) * 3)
    # its heart swells as it cracks and bursts at the shatter: gone in two ticks
    c.scl("heart", [(0, (1, 1, 1)), (0.1, (1.15, 1.15, 1.15)), (t0, (2.0, 2.0, 2.0), "in"), (t0 + 0.1, (0, 0, 0), "out")])
    crumble = lambda t: 1 - ease("in", (t - t0 - 0.05) / 0.62) if t > t0 + 0.05 else 1.0
    for b in ("body", "right_leg", "left_leg"):
        c.f(b, "scale", lambda t: (crumble(t) ** 0.6, crumble(t), crumble(t) ** 0.6))
    c.pos("body", [(0, (0, 0, 0)), (0.14, (0, 0.6, 0.8), "out"), (t0, (0, 0.2, 0.6)), (0.8, (0, -3.5, 0.6), "in")])
    c.rot("right_leg", [(0, (0, 0, 0)), (t0, (6, 0, 4)), (0.8, (18, 0, 16), "in")])
    c.rot("left_leg", [(0, (0, 0, 0)), (t0, (-4, 0, -4)), (0.8, (-14, 0, -18), "in")])
    return c


def clips():
    return [anim_idle(), anim_walk(), anim_attack(), anim_spawn(), anim_death()]


POSES = [
    ("idle", [0.0, 0.6, 1.2, 1.8]),
    ("walk", [0.0, 0.25, 0.5, 0.75]),
    ("attack", [0.2, 0.34, 0.41, 0.45, 0.7]),
    ("spawn", [0.08, 0.3, 0.5, 0.7, 0.9]),
    ("death", [0.12, 0.3, 0.45, 0.65, 0.85]),
]


def build(preview=True):
    m = build_model()
    geo, rgba, glow, anims = tl.build(NAME, m, SHADERS, clips(), visible=(2, 2, 0.75))
    out = []
    if preview:
        out += tl.previews(NAME, geo, rgba, glow, anims, HITBOX, POSES, frame=FRAME, scale=10.0)
        out.append(tl.contact_sheet(NAME, geo, rgba, glow, anims, POSES, frame=(44, 40), scale=5.5))
    return out


def main():
    for p in build("--preview" in sys.argv):
        print("preview", p)


if __name__ == "__main__":
    main()
