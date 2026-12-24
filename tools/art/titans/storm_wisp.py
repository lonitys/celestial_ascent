"""Storm Wisp: the Storm Titan's minion, a flying spark torn from its storm.

A slate heart with the titan's glowing bolt for a core, wrapped in a knot of its storm cloud; a small horned head with
one burning eye, two little slate arms in copper bracers ending in claws, two charged shards floating at its shoulders,
and for legs a wisp of dark vortex with a ring of puffs round it. Same materials, palette and texel density as the titan
(storm_titan.SHADERS), so it reads as a piece of its storm flying beside it. It flies: the move loop is "fly".

Run: python storm_wisp.py [--preview]
"""
import math
import sys

import titanlib as tl
import storm_titan as st
from titanlib import Clip, env, ease, shake
from anim_helpers import TAU

NAME = "storm_wisp"
HITBOX = (0.7, 0.9)
FRAME = (40, 40)

PUFFS = ("puff_back", "puff_right", "puff_left", "puff_low", "puff_collar")
SPARKS = ("spark_right", "spark_left")

# =============================================================================== geometry


def build_model():
    m = tl.Model(NAME)
    m.bone("body", "root", (0, 7.5, 0))
    heart = m.bone("heart", "body", (0, 8.0, 0))                                          # its own bone: it flares out at death
    heart.boxb(0, 5.5, 0, 5, 5, 5, "stone")                                               # the slate heart
    heart.box((0, 8.0, -2.75), (3, 3, 1), "core")                                         # its core: the titan's bolt

    # ---- the knot of storm cloud round the heart (each puff its own bone: they breathe, and burst when it dies):
    # a dark storm belly below and behind, light billows at the sides, a collar the head rises out of
    for nm, c, size, mat, rot in (
            ("puff_back", (0, 8.4, 2.9), (7, 5, 3), "cloud_dark", [-10, 0, 0]),
            ("puff_right", (-3.4, 7.0, 0.2), (3, 4, 5), "cloud", [0, 0, 16]),
            ("puff_left", (3.4, 7.0, 0.2), (3, 4, 5), "cloud", [0, 0, -16]),
            ("puff_low", (0, 5.0, 0.6), (6, 2, 6), "cloud_dark", None),
            ("puff_collar", (0, 10.6, 0.8), (6, 2, 5), "cloud", [-8, 0, 0])):
        m.bone(nm, "body", c).box(c, size, mat, mane=True, rot=rot)

    # ---- the head: a horned slate skull, one burning eye slit, a cloud tuft behind (on a neck: the loops turn that)
    neck = m.bone("neck", "body", (0, 10.4, -0.3))
    head = m.bone("head", "neck", (0, 10.6, -0.4))
    head.boxb(0, 10.4, -0.5, 4, 3, 4, "stone")                                            # skull
    head.box((0, 11.9, -2.55), (3, 1, 1), "eye", inflate=0.08)                            # the eye slit
    head.box((0, 13.6, -1.2), (4, 1, 3), "plate", rot=[14, 0, 0])                         # brow
    head.box((0, 12.2, 1.9), (3, 3, 2), "cloud", mane=True, rot=[-20, 0, 0])              # tuft
    for s in (-1, 1):
        head.box((1.7 * s, 14.4, -0.4), (1, 3, 1), "horn", rot=[-24, 0, -26 * s])         # lightning horns, zig-zag
        head.box((2.5 * s, 16.0, 0.5), (1, 2, 1), "horn", rot=[-42, 0, 22 * s], tip=True)

    # ---- arms: little slate arms in copper bracers, three claws each
    for s, nm in ((-1, "right"), (1, "left")):
        arm = m.bone(f"{nm}_arm", "body", (4.6 * s, 9.2, -0.2), rotation=[-12, 0, -10 * s])
        arm.boxb(5.4 * s, 6.4, -0.2, 2, 3, 2, "stone")                                     # upper arm
        arm.boxb(5.4 * s, 4.8, -0.2, 3, 2, 3, "copper")                                    # bracer
        for dx, dz, rx in ((-0.8, -1.0, -20), (0.8, -1.0, -20), (0.0, 0.9, 16)):
            arm.box((5.4 * s + dx, 3.9, -0.2 + dz), (1, 2, 1), "claw", rot=[rx, 0, 0])

    # ---- two charged slivers floating over its shoulders, their tips glowing
    for s, nm in ((-1, "spark_right"), (1, "spark_left")):
        sh = m.bone(nm, "body", (5.0 * s, 12.0, 1.2))
        sh.box((5.0 * s, 12.0, 1.2), (1, 3, 1), "horn", rot=[-10, 0, -18 * s], tip=True)

    # ---- the vortex it rides on: a funnel of dark cloud narrowing to a point, a ring of puffs round it
    vortex = m.bone("vortex", "body", (0, 5.0, 0.3))
    vortex.boxb(0, 2.6, 0.3, 4, 3, 4, "cloud_dark")
    tail = m.bone("tail", "vortex", (0, 2.8, 0.4))
    tail.boxb(0, 1.2, 0.4, 2, 2, 2, "cloud_dark")
    tail.boxb(0, 0, 0.5, 1, 2, 1, "cloud_dark")
    ring = m.bone("vortex_ring", "vortex", (0, 3.6, 0.3), rotation=[8, 0, 5])
    for k in range(3):
        th = 360.0 * k / 3 + 20
        x, z = 3.0 * math.cos(math.radians(th)), 0.3 + 3.0 * math.sin(math.radians(th))
        ring.box((x, 3.6 + (0.4 if k % 2 else -0.2), z), (2, 1, 2), "cloud", rot=[0, -th + 90, 0], ring="vortex_ring")
    return m


SHADERS = st.SHADERS

# =============================================================================== animations
# No bone turns whole turns: the minion's main controller blends 4 ticks between its loops, which would spin a
# turning part backwards. The ring and the shards sway instead.


def hover(c, T, amp=0.8, ph=0.0):
    """Its float: up and down once a loop, the vortex and its tail swaying after the body."""
    w = lambda t, p=0.0: math.sin(TAU * t / T + ph + p)
    c.f("body", "position", lambda t: (0, amp * w(t), 0))
    c.f("vortex", "rotation", lambda t: (5 * w(t, 1.2), 0, 6 * w(t, 0.4)))
    c.f("tail", "rotation", lambda t: (9 * w(t, 2.0), 0, 10 * w(t, 1.2)))
    c.f("vortex_ring", "rotation", lambda t: (6 * w(t, 0.7), 25 * w(t, 0.0), 5 * w(t, 2.4)))


def breathe(c, T, amp=0.06):
    """The cloud knot swells and settles; the shards bob and tilt; the core pulses."""
    w = lambda t, p=0.0, h=1: math.sin(TAU * h * t / T + p)
    for k, nm in enumerate(PUFFS):
        c.f(nm, "scale", lambda t, k=k: (1 + amp * w(t, k * 1.3), 1 + amp * w(t, k * 1.3 + 0.8), 1 + amp * w(t, k * 1.3)))
    for k, nm in enumerate(SPARKS):
        c.f(nm, "position", lambda t, k=k: (0, 0.9 * w(t, k * 2.3), 0))
        c.f(nm, "rotation", lambda t, k=k: (8 * w(t, k * 1.7 + 0.5), 20 * w(t, k * 2.1), 10 * w(t, k * 1.1)))


def anim_idle():
    T = 2.0
    c = Clip("idle", T, loop=True)
    w = lambda t, ph=0.0, h=1: math.sin(TAU * h * t / T + ph)
    hover(c, T)
    breathe(c, T)
    c.f("body", "rotation", lambda t: (2 * w(t, 0.6), 4 * w(t, 0.2), 2 * w(t, 1.4)))
    c.f("right_arm", "rotation", lambda t: (6 * w(t, 0.9), 0, 5 * w(t, 0.3)))
    c.f("left_arm", "rotation", lambda t: (6 * w(t, 1.3), 0, -5 * w(t, 0.3)))
    c.f("neck", "rotation", lambda t: (3 * w(t, 1.0), 8 * w(t, 0.2), 2 * w(t, 2.0)))
    return c


def anim_fly():
    T = 1.0
    c = Clip("fly", T, loop=True)
    w = lambda t, ph=0.0, h=1: math.sin(TAU * h * t / T + ph)
    hover(c, T, amp=0.6)
    breathe(c, T, amp=0.05)
    # leaning into its flight, arms swept back, the vortex streaming out behind
    c.f("body", "rotation", lambda t: (16 + 2 * w(t, 0.5), 3 * w(t), -3 * w(t, 0.3)))
    c.f("vortex", "rotation", lambda t: (14, 0, 0))   # a hanging part swings back with +x: streaming out behind
    c.f("tail", "rotation", lambda t: (12 + 4 * w(t, 1.5), 0, 0))
    c.f("right_arm", "rotation", lambda t: (34 + 6 * w(t, 0.7), 0, 12 + 3 * w(t)))
    c.f("left_arm", "rotation", lambda t: (34 + 6 * w(t, 0.9), 0, -12 - 3 * w(t)))
    c.f("neck", "rotation", lambda t: (-14, 3 * w(t), 0))
    for nm in SPARKS:
        c.f(nm, "position", lambda t: (0, 0, 1.6))
    return c


def anim_attack():
    """The zap: it rears back, both claws raised and crackling, its core swelling (0..0.32 s), holds trembling (the
    tell, to 0.37 s), then lunges and drives both claws forward into the target (impact 0.45 s, tick 9: the hit), its
    core flaring, holds a moment and floats back. 0.9 s (18 ticks)."""
    c = Clip("attack", 0.9)
    up, tell, hit, hold = 0.32, 0.37, 0.45, 0.6
    c.rot("body", [(0, (0, 0, 0)), (up, (-22, 0, 0), "io"), (tell, (-24, 0, 0), "out"), (hit, (26, 0, 0), "in"),
                   (hold, (24, 0, 0)), (0.9, (0, 0, 0), "io")])
    c.pos("body", [(0, (0, 0, 0)), (up, (0, 1.4, 2.2)), (tell, (0, 1.5, 2.4)), (hit, (0, -0.6, -3.2), "in"),
                   (hold, (0, -0.5, -3.0)), (0.9, (0, 0, 0), "io")])
    for s, nm in ((-1, "right"), (1, "left")):
        c.rot(f"{nm}_arm", [(0, (0, 0, 0)), (up, (-150, 0, -20 * s), "io"), (tell, (-156, 0, -22 * s), "out"),
                            (hit, (-82, 0, 8 * s), "in"), (hold, (-78, 0, 6 * s)), (0.9, (0, 0, 0), "io")])
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: (shake(t, 24, 2.4, 2 + s), 0, shake(t, 20, 2.0, 3 + s)) if up < t < tell else (0, 0, 0))
    c.rot("neck", [(0, (0, 0, 0)), (up, (10, 0, 0)), (hit, (-18, 0, 0), "in"), (hold, (-16, 0, 0)), (0.9, (0, 0, 0))])
    c.rot("vortex", [(0, (0, 0, 0)), (up, (18, 0, 0)), (hit, (-30, 0, 0), "in"), (hold, (-26, 0, 0)), (0.9, (0, 0, 0))])
    c.rot("tail", [(0, (0, 0, 0)), (up, (14, 0, 0)), (hit, (-22, 0, 0), "in"), (hold, (-18, 0, 0)), (0.9, (0, 0, 0))])
    c.scl("body", [(0, (1, 1, 1)), (up, (1.08, 1.08, 1.08)), (tell, (1.1, 1.1, 1.1)), (hit, (0.96, 0.96, 0.96), "in"),
                   (hold + 0.05, (1, 1, 1)), (0.9, (1, 1, 1))])
    flare = lambda t: env(t, up - 0.1, tell, hit + 0.02, hold + 0.1)
    for nm in SPARKS:
        c.f(nm, "position", lambda t: (0, 1.5 * flare(t), -1.0 * flare(t)))
        c.f(nm, "scale", lambda t: (1 + 0.5 * flare(t),) * 3)
    jolt = lambda t: env(t, hit, hit + 0.02, hit + 0.08, hold + 0.04)
    c.f("body", "rotation", lambda t: (shake(t, 28, 2.4) * jolt(t), shake(t, 23, 2.0, 1) * jolt(t), 0))
    return c


def anim_spawn():
    """It sparks up out of the ground: a speck that streaks up from below (root from 8 below, tiny), swells into its
    cloud with an overshoot, its arms and shards flung out and drawn in, a crackling shiver; it hangs in the air.
    1.0 s (20 ticks): it neither moves nor attacks meanwhile."""
    c = Clip("spawn", 1.0)
    c.pos("root", [(0, (0, -8, 0)), (0.12, (0, -7, 0), "in"), (0.42, (0, 1.6, 0), "out3"), (0.62, (0, -0.4, 0), "io"),
                   (0.8, (0, 0, 0), "io")])
    c.scl("root", [(0, (0.12, 0.12, 0.12)), (0.12, (0.18, 0.18, 0.18), "in"), (0.42, (1.08, 1.08, 1.08), "out3"),
                   (0.62, (0.97, 0.97, 0.97), "io"), (0.8, (1, 1, 1), "io")])
    c.rot("root", [(0, (0, 140, 0)), (0.42, (0, -12, 0), "out3"), (0.8, (0, 0, 0), "io")])
    for k, nm in enumerate(PUFFS):
        c.scl(nm, [(0, (0.3, 0.3, 0.3)), (0.2 + 0.04 * k, (0.4, 0.4, 0.4)), (0.55 + 0.04 * k, (1.2, 1.2, 1.2), "out"),
                   (0.8, (1, 1, 1), "io")])
    for s, nm in ((-1, "right"), (1, "left")):
        c.rot(f"{nm}_arm", [(0, (-30, 0, -70 * s)), (0.45, (-40, 0, -60 * s), "out"), (0.72, (-10, 0, -20 * s), "io"),
                            (1.0, (0, 0, 0), "io")])
    for k, nm in enumerate(SPARKS):
        s = -1 if k == 0 else 1
        c.pos(nm, [(0, (5 * s, -2, 3)), (0.35, (5 * s, -1, 3)), (0.7, (0, 0, 0), "out3")])
        c.scl(nm, [(0, (0.2, 0.2, 0.2)), (0.35, (0.4, 0.4, 0.4)), (0.7, (1, 1, 1), "out")])
    # the head owns its look in the spawn: it snaps up and looks round
    c.rot("head", [(0, (24, 0, 0)), (0.5, (16, 0, 0)), (0.7, (-8, 20, 0), "out"), (0.86, (-4, -16, 0), "io"), (1.0, (0, 0, 0), "io")])
    shiver = lambda t: env(t, 0.55, 0.6, 0.75, 0.88)
    c.f("body", "rotation", lambda t: (shake(t, 27, 3.0) * shiver(t), shake(t, 21, 3.0, 2) * shiver(t), shake(t, 24, 2.4, 3) * shiver(t)))
    c.f("vortex", "rotation", lambda t: (0, 0, 14 * shake(t, 9, 1.0, 4) * (1 - ease("out", t / 0.8))))
    return c


# Where each piece flies when it bursts: (bone, velocity x, y, z in units/s, spin deg/s, start delay).
BURST = [
    ("puff_back", (0, 18, 30), (120, 40, 0), 0.0),
    ("puff_right", (-30, 10, 4), (0, 60, 160), 0.01),
    ("puff_left", (30, 10, 4), (0, -60, -160), 0.01),
    ("puff_low", (0, -10, 6), (60, 0, 40), 0.02),
    ("puff_collar", (0, 26, 10), (-90, 0, 30), 0.0),
    ("head", (0, 30, -14), (-220, 160, 60), 0.0),
    ("right_arm", (-26, 8, -10), (-140, 0, 240), 0.02),
    ("left_arm", (26, 8, -10), (-140, 0, -240), 0.02),
    ("spark_right", (-34, 26, 6), (200, 300, 0), 0.0),
    ("spark_left", (34, 26, 6), (-200, -300, 0), 0.0),
    ("vortex", (0, -14, 8), (40, 0, 90), 0.03),
]


# The bones this model spins on purpose, spared by the Euler check before every export (titanlib.euler_check): every
# piece its death flings out spins as it flies (BURST), in that clip only.
SPINS = tuple(("death", b) for b, *_ in BURST)


def anim_death():
    """It jolts (0..0.14 s), crackles as its core swells, then bursts (0.24 s): the core flares and goes out, its cloud
    puffs, head, arms and shards fly out on their own arcs, spinning and shrinking, the vortex sinks away; all gone by
    0.95 s (it is removed at 1.0 s). 1.0 s, held."""
    c = Clip("death", 1.0, loop="hold")
    t0 = 0.24
    c.rot("body", [(0, (0, 0, 0)), (0.14, (-20, 0, 8), "out"), (t0, (-14, 0, 10))])
    c.f("body", "rotation", lambda t: (shake(t, 30, 4.0) * env(t, 0.1, 0.13, t0 - 0.02, t0), 0, shake(t, 26, 3.0, 2) * env(t, 0.1, 0.13, t0 - 0.02, t0)))
    c.pos("body", [(0, (0, 0, 0)), (0.14, (0, 1.2, 0.8), "out"), (t0, (0, 1.0, 0.6)), (0.9, (0, -2.0, 0.6), "in")])

    def fly(vel, spin, delay):
        def pos(t):
            u = max(0.0, t - t0 - delay)
            return (vel[0] * u, vel[1] * u - 60 * u * u, vel[2] * u)

        def rot(t):
            u = max(0.0, t - t0 - delay)
            return (spin[0] * u, spin[1] * u, spin[2] * u)
        return pos, rot

    for b, vel, spin, delay in BURST:
        pos, rot = fly(vel, spin, delay)
        c.f(b, "position", pos)
        c.f(b, "rotation", rot)
    shrink = lambda t: 1 - ease("in", (t - t0 - 0.12) / 0.55) if t > t0 + 0.12 else 1.0
    for b, _, _, _ in BURST:
        c.f(b, "scale", lambda t: (max(0.0, shrink(t)),) * 3)
    # the heart swells as it crackles and is gone in a flash at the burst
    c.scl("heart", [(0, (1, 1, 1)), (0.12, (1.1, 1.1, 1.1)), (t0, (1.35, 1.35, 1.35), "in"), (t0 + 0.08, (0.05, 0.05, 0.05), "out"),
                   (1.0, (0.05, 0.05, 0.05))])
    return c


def clips():
    return [anim_idle(), anim_fly(), anim_attack(), anim_spawn(), anim_death()]


POSES = [
    ("idle", [0.0, 0.5, 1.0, 1.5]),
    ("fly", [0.0, 0.25, 0.5, 0.75]),
    ("attack", [0.2, 0.34, 0.41, 0.45, 0.7]),
    ("spawn", [0.08, 0.3, 0.5, 0.7, 0.9]),
    ("death", [0.12, 0.24, 0.4, 0.6, 0.85]),
]


def build(preview=True):
    m = build_model()
    geo, rgba, glow, anims = tl.build(NAME, m, SHADERS, clips(), visible=(2, 2, 0.75))
    out = []
    if preview:
        out += tl.previews(NAME, geo, rgba, glow, anims, HITBOX, POSES, frame=FRAME, scale=12.0)
        out.append(tl.contact_sheet(NAME, geo, rgba, glow, anims, POSES, frame=(36, 36), scale=7.0))
    return out


def main():
    for p in build("--preview" in sys.argv):
        print("preview", p)


if __name__ == "__main__":
    main()
