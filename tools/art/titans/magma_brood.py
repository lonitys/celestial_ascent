"""Magma Brood: the Magma Titan's minion, a knee-high lava beetle out of the titan's own rock.

A domed shell of the titan's cracked basalt plates in two wing cases, lava glowing in the seam between them and in the
plates' cracks, a smoking vent on its back; a heavy horned head of obsidian with two burning eyes and a pair of obsidian
mandibles it snaps shut; six basalt legs over a molten belly. Same materials, palette and texel density as the titan
(magma_titan.SHADERS), so it reads as a chip of the titan scuttling beside it.

Run: python magma_brood.py [--preview]
"""
import math
import sys

import titanlib as tl
import magma_titan as mt
from titanlib import Clip, env, ease, shake
from anim_helpers import TAU

NAME = "magma_brood"
HITBOX = (0.9, 0.6)  # narrower than its legs reach: it paths as a one-block mob
FRAME = (44, 30)

LEGS = [("right_leg", -1, -3.0), ("right_leg2", -1, 0.5), ("right_leg3", -1, 4.0),
        ("left_leg", 1, -3.0), ("left_leg2", 1, 0.5), ("left_leg3", 1, 4.0)]
# The tripod gait: these three step together, the other three half a stride later.
TRIPOD_A = ("right_leg", "left_leg2", "right_leg3")
LEG_UP, LEG_OUT = 28, -12

# =============================================================================== geometry


def build_model():
    m = tl.Model(NAME)
    body = m.bone("body", "root", (0, 5, 0.5))
    body.boxb(0, 2.5, 0.5, 9, 2, 12, "lava_limb")                                          # the molten belly
    body.boxb(0, 3.5, 0.5, 10, 2, 13, "basalt")                                            # the body's rim
    # the shell: two wing cases of basalt plates, lava glowing in the seam between them
    body.box((-2.6, 7.0, 1.2), (5, 4, 12), "plate", rot=[0, 0, 10])
    body.box((2.6, 7.0, 1.2), (5, 4, 12), "plate", rot=[0, 0, -10])
    body.box((-1.7, 9.2, 1.4), (3, 1, 10), "plate", rot=[0, 0, 6])                         # the dome's crown
    body.box((1.7, 9.2, 1.4), (3, 1, 10), "plate", rot=[0, 0, -6])
    body.box((0, 9.4, 1.4), (1, 1, 11), "lava")                                            # the glowing seam
    body.box((0, 7.2, 7.2), (8, 3, 1), "plate", rot=[20, 0, 0])                            # the shell's back rim
    body.boxb(1.6, 8.8, 3.6, 3, 1, 3, "vent")                                              # a smoking vent on its back
    body.boxb(1.6, 9.8, 3.6, 2, 1, 2, "vent", crater=True)
    body.boxb(-2.4, 8.6, -1.4, 2, 1, 2, "ember")                                           # embers stuck to the shell
    body.box((0, 6.0, -4.9), (8, 3, 1), "obsidian", rot=[-14, 0, 0])                        # the collar over the head

    # ---- the head: heavy obsidian, a horn curving up and back, two burning eyes
    neck = m.bone("neck", "body", (0, 5.5, -4.6))                                          # bends the head in the bite
    head = m.bone("head", "neck", (0, 5.5, -5.0))
    head.boxb(0, 3.6, -7.6, 7, 4, 5, "basalt")
    head.box((0, 7.3, -7.8), (6, 1, 4), "obsidian")                                        # the brow plate
    head.curve_spike((0, 7.6, -8.6), [(0, 1, -0.5), (0, 1, 0.3), (0, 0.8, 0.9)], [3, 2, 2], [2, 2, 1], "flame")
    head.box((-2.0, 6.0, -10.2), (2, 1, 1), "eye", inflate=0.1)
    head.box((2.0, 6.0, -10.2), (2, 1, 1), "eye", inflate=0.1)

    # ---- the mandibles (its "arms"): obsidian pincers that snap shut before its face
    for nm, s in (("right_arm", -1), ("left_arm", 1)):
        mand = m.bone(nm, "head", (2.2 * s, 4.6, -9.6), rotation=[0, -18 * s, 0])
        mand.box((2.6 * s, 4.6, -11.6), (2, 2, 4), "obsidian")
        mand.spike((2.2 * s, 4.6, -13.2), (-0.7 * s, 0.0, -1.0), 2, 1, "obsidian", segs=[1.0])

    # ---- six basalt legs: up and out from under the shell to a knee above its rim, then down to a molten foot
    for nm, s, z in LEGS:
        leg = m.bone(nm, "body", (4.6 * s, 4.4, z))
        leg.box((6.8 * s, 5.8, z), (5, 1, 1), "basalt", rot=[0, 0, LEG_UP * s])             # upper segment
        leg.box((9.4 * s, 3.2, z), (1, 7, 1), "basalt", rot=[0, 0, LEG_OUT * s])            # lower segment
        leg.box((10.0 * s, 0.5, z), (1, 1, 1), "lava_limb")                                # the glowing foot
    return m

# =============================================================================== shaders
# The titan's own materials.

SHADERS = dict(mt.SHADERS)

# =============================================================================== animations


def legs_gait(c, T, stride=14, lift=16):
    """The tripod gait: each leg swings forward and back (yaw) and lifts (roll up) while it swings forward."""
    for nm, s, z in LEGS:
        off = 0.0 if nm in TRIPOD_A else math.pi
        swing = lambda t, off=off: math.sin(TAU * t / T + off)
        up = lambda t, off=off: max(0.0, math.cos(TAU * t / T + off))
        c.f(nm, "rotation", lambda t, s=s, swing=swing, up=up: (0, stride * swing(t) * -s, lift * up(t) * -s))


def anim_idle():
    T = 2.0
    c = Clip("idle", T, loop=True)
    w = lambda t, ph=0.0, h=1: math.sin(TAU * h * t / T + ph)
    # it breathes heat: the shell lifts a little, the mandibles work, the head turns about (the look adds to this)
    c.f("body", "position", lambda t: (0, -0.25 * (1 - math.cos(TAU * t / T)) / 2, 0))
    c.f("body", "rotation", lambda t: (1.0 * w(t, 0.4), 0, 0.6 * w(t, 1.3)))
    c.f("right_arm", "rotation", lambda t: (0, -6 * max(0.0, w(t, 0.0, 2)) ** 2, 0))
    c.f("left_arm", "rotation", lambda t: (0, 6 * max(0.0, w(t, 0.0, 2)) ** 2, 0))
    for k, (nm, s, z) in enumerate(LEGS):
        c.f(nm, "rotation", lambda t, k=k, s=s: (0, 2 * w(t, k * 1.1), 1.5 * w(t, k * 0.7) * -s))
    return c


def anim_walk():
    T = 0.8
    c = Clip("walk", T, loop=True)
    ph = lambda t: TAU * t / T
    legs_gait(c, T)
    # a quick scuttle: the shell rocks with each tripod, the head low, mandibles open a little
    c.f("body", "position", lambda t: (0, 0.3 * abs(math.sin(ph(t))), 0))
    c.f("body", "rotation", lambda t: (0, 3 * math.sin(ph(t)), 3 * math.sin(ph(t))))
    c.f("right_arm", "rotation", lambda t: (0, -8 + 4 * math.sin(2 * ph(t)), 0))
    c.f("left_arm", "rotation", lambda t: (0, 8 - 4 * math.sin(2 * ph(t)), 0))
    return c


def anim_attack():
    """The bite: it rears up on its back legs, mandibles gaping wide (0..0.32 s), holds trembling (the tell, to 0.37 s),
    then lunges forward and snaps them shut before it (impact 0.45 s, tick 9: the hit), grinds, and settles back.
    0.9 s (18 ticks)."""
    c = Clip("attack", 0.9)
    up, tell, hit, hold = 0.32, 0.37, 0.45, 0.6
    c.rot("body", [(0, (0, 0, 0)), (up, (-20, 0, 0), "io"), (tell, (-22, 0, 0), "out"), (hit, (4, 0, 0), "in"),
                   (hold, (3, 0, 0)), (0.9, (0, 0, 0), "io")])
    c.pos("body", [(0, (0, 0, 0)), (up, (0, 1.4, 1.4)), (tell, (0, 1.5, 1.5)), (hit, (0, 0.2, -2.0), "in"),
                   (hold, (0, 0.2, -1.8)), (0.9, (0, 0, 0), "io")])
    c.rot("neck", [(0, (0, 0, 0)), (up, (-14, 0, 0), "io"), (hit, (4, 0, 0), "in"), (hold, (3, 0, 0)), (0.9, (0, 0, 0), "io")])
    for nm, s in (("right_arm", -1), ("left_arm", 1)):
        c.rot(nm, [(0, (0, 0, 0)), (up, (0, 34 * s, 0), "io"), (tell, (0, 38 * s, 0)), (hit, (0, -8 * s, 0), "snap"),
                   (hold, (0, -6 * s, 0)), (0.9, (0, 0, 0))])
    c.f("neck", "rotation", lambda t: (shake(t, 24, 1.6), 0, shake(t, 19, 1.2, 1)) if up < t < tell else (0, 0, 0))
    # the back legs dig in as it rears, the front ones lift; all brace on the bite
    for nm, s, z in LEGS:
        front = z < 0
        c.rot(nm, [(0, (0, 0, 0)), (up, (0, (8 if front else -6) * -s, (16 if front else -4) * -s)),
                   (hit, (0, (-10 if front else 4) * -s, -6 * -s), "in"), (hold, (0, (-9 if front else 4) * -s, -5 * -s)),
                   (0.9, (0, 0, 0), "io")])
    jolt = lambda t: env(t, hit, hit + 0.02, hit + 0.08, hold + 0.04)
    c.f("body", "rotation", lambda t: (shake(t, 28, 1.8) * jolt(t), 0, 0))
    return c


def anim_spawn():
    """It bursts up out of the ground (root from 9 below, overshooting), legs unfolding from tucked under it, mandibles
    flung wide, then shakes the ash off with a clack. 1.0 s (20 ticks): it stands still meanwhile."""
    c = Clip("spawn", 1.0)
    c.pos("root", [(0, (0, -9, 0)), (0.1, (0, -8.5, 0), "in"), (0.45, (0, 1.4, 0), "out3"), (0.62, (0, -0.3, 0), "io"),
                   (0.78, (0, 0, 0), "io")])
    c.rot("root", [(0, (30, -20, 0)), (0.45, (-6, 4, 0), "out3"), (0.78, (0, 0, 0), "io")])
    c.scl("root", [(0, (0.6, 0.6, 0.6)), (0.1, (0.65, 0.65, 0.65), "in"), (0.45, (1.06, 1.06, 1.06), "out3"),
                   (0.62, (0.98, 0.98, 0.98), "io"), (0.78, (1, 1, 1), "io")])
    for nm, s, z in LEGS:
        c.rot(nm, [(0, (0, 0, -50 * -s)), (0.2, (0, 0, -50 * -s)), (0.55, (0, 0, 8 * -s), "out3"), (0.75, (0, 0, 0), "io")])
    for nm, s in (("right_arm", -1), ("left_arm", 1)):
        c.rot(nm, [(0, (0, 0, 0)), (0.5, (0, 36 * s, 0), "out"), (0.72, (0, -4 * s, 0), "snap"), (1.0, (0, 0, 0))])
    # the head owns its look in the spawn: it lifts and looks round
    c.rot("head", [(0, (20, 0, 0)), (0.5, (10, 0, 0)), (0.7, (-6, 18, 0), "out"), (0.86, (-4, -14, 0), "io"), (1.0, (0, 0, 0), "io")])
    shiver = lambda t: env(t, 0.62, 0.66, 0.8, 0.9)
    c.f("body", "rotation", lambda t: (shake(t, 26, 2.4) * shiver(t), shake(t, 21, 2.0, 2) * shiver(t), shake(t, 23, 2.0, 3) * shiver(t)))
    return c


# The bones this model spins on purpose, spared by the Euler check before every export (titanlib.euler_check): none
# (its death rolls it over and sinks it, no tumble).
SPINS = ()


def anim_death():
    """It rears back (0..0.15 s), its legs curl up under it, it rolls over onto its back (by 0.5 s), the mandibles
    open, and it sinks into the ground and crumbles: gone by 0.95 s (it is removed at 1.0 s). 1.0 s, held."""
    c = Clip("death", 1.0, loop="hold")
    c.rot("body", [(0, (0, 0, 0)), (0.15, (-16, 0, 0), "out"), (0.3, (-8, 0, 30)), (0.55, (-4, 0, 170), "in"), (1.0, (-4, 0, 170))])
    c.pos("body", [(0, (0, 0, 0)), (0.15, (0, 1.0, 0.6), "out"), (0.55, (0, 4.5, 0.6), "in"), (1.0, (0, 4.5, 0.6))])
    c.f("body", "rotation", lambda t: (shake(t, 30, 2.5) * env(t, 0.1, 0.13, 0.22, 0.28), 0, 0))
    for nm, s, z in LEGS:
        c.rot(nm, [(0, (0, 0, 0)), (0.15, (0, 0, 10 * -s), "out"), (0.45, (0, 0, -64 * -s), "in"), (1.0, (0, 0, -68 * -s))])
    for nm, s in (("right_arm", -1), ("left_arm", 1)):
        c.rot(nm, [(0, (0, 0, 0)), (0.15, (0, 30 * s, 0), "out"), (0.45, (0, 40 * s, 0)), (1.0, (0, 40 * s, 0))])
    c.rot("head", [(0, (0, 0, 0)), (0.15, (-20, 0, 0), "out"), (0.5, (24, 0, 0), "in"), (1.0, (24, 0, 0))])
    sink = lambda t: ease("in", (t - 0.5) / 0.45) if t > 0.5 else 0.0
    c.f("root", "position", lambda t: (0, -9 * sink(t), 0))
    c.f("root", "scale", lambda t: (1 - 0.4 * sink(t), max(0.02, 1 - 0.9 * sink(t)), 1 - 0.4 * sink(t)))
    return c


def clips():
    return [anim_idle(), anim_walk(), anim_attack(), anim_spawn(), anim_death()]


POSES = [
    ("idle", [0.0, 0.5, 1.0, 1.5]),
    ("walk", [0.0, 0.2, 0.4, 0.6]),
    ("attack", [0.2, 0.34, 0.41, 0.45, 0.7]),
    ("spawn", [0.08, 0.3, 0.5, 0.7, 0.9]),
    ("death", [0.12, 0.3, 0.5, 0.7, 0.9]),
]


def build(preview=True):
    m = build_model()
    geo, rgba, glow, anims = tl.build(NAME, m, SHADERS, clips(), visible=(2, 2, 0.75))
    out = []
    if preview:
        out += tl.previews(NAME, geo, rgba, glow, anims, HITBOX, POSES, frame=FRAME, scale=12.0)
        out.append(tl.contact_sheet(NAME, geo, rgba, glow, anims, POSES, frame=(40, 30), scale=6.5))
    return out


def main():
    for p in build("--preview" in sys.argv):
        print("preview", p)


if __name__ == "__main__":
    main()
