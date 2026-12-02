"""Brine Crawler: the Tide Titan's minion, a knee-high crab under a carapace the titan's reef has grown over.

A crusted shell plate for a back (the titan's barnacle plate, its glowing gill slits along the sides), a pink scallop
hump with coral branching out of it, eyes glowing on stalks, six teal legs and one great scallop-shell claw it brings
down in a snap. Same materials, palette and texel density as the titan (tide_titan.SHADERS), so it reads as a piece of
its reef walking beside it.

Run: python brine_crawler.py [--preview]
"""
import math
import sys

import titanlib as tl
import tide_titan as tt
from titanlib import Clip, env, ease, shake
from anim_helpers import TAU

NAME = "brine_crawler"
HITBOX = (0.95, 0.7)  # narrower than the legs reach: it paths as a one-block mob
FRAME = (44, 30)

LEGS = [("right_leg", -1, -2.5), ("right_leg2", -1, 0.5), ("right_leg3", -1, 3.5),
        ("left_leg", 1, -2.5), ("left_leg2", 1, 0.5), ("left_leg3", 1, 3.5)]
# The tripod gait: these three step together, the other three half a stride later.
TRIPOD_A = ("right_leg", "left_leg2", "right_leg3")
LEG_UP, LEG_OUT = 31, -11

# =============================================================================== geometry


def build_model():
    m = tl.Model(NAME)
    body = m.bone("body", "root", (0, 5, 0.5))
    body.boxb(0, 4.5, 0.5, 12, 4, 10, "carapace")                                       # the crusted carapace
    body.boxb(0, 3.5, 0.5, 9, 1, 8, "belly_scales")                                       # belly plate
    body.boxb(0, 8.5, 1.0, 8, 2, 7, "shell")                                              # scallop hump
    body.box((0, 7.4, -4.9), (10, 2, 1), "shell", rot=[-12, 0, 0])                        # brow over the eyes
    body.box((-6.25, 6.3, 0.8), (1, 3, 8), "shell", rot=[0, 0, 10])                       # flank rims
    body.box((6.25, 6.3, 0.8), (1, 3, 8), "shell", rot=[0, 0, -10])
    # the reef on its back: coral branching from the hump, a brain-coral lump, barnacles
    body.spike((-2.2, 10.2, 2.0), (-0.35, 1.0, 0.45), 7, 2, "coral_pink", segs=[0.6, 0.4])
    body.spike((-3.6, 12.6, 3.4), (-1.0, 0.6, 0.3), 3, 1, "coral_pink", segs=[1.0])
    body.spike((2.4, 10.2, 3.0), (0.5, 1.0, 0.3), 6, 2, "coral_orange", segs=[0.6, 0.4])
    body.spike((0.6, 10.2, -0.6), (0.15, 1.0, -0.3), 4, 2, "coral_pink", segs=[1.0])
    body.box((3.4, 10.9, -0.8), (2, 1, 2), "coral_lump_o")
    body.boxb(-4.6, 8.4, 3.6, 2, 1, 2, "barnacle")
    body.boxb(4.2, 8.4, 4.0, 1, 1, 1, "barnacle")

    # ---- the head: eyes on stalks over the brow, mouth plates under it (the stalks are their own bones)
    head = m.bone("head", "body", (0, 7.5, -4.4))
    head.box((0, 5.3, -5.4), (4, 2, 1), "claw")                                           # mouth plates
    for nm, s in (("right_eye", -1), ("left_eye", 1)):
        eye = m.bone(nm, "head", (1.7 * s, 8.4, -4.6))
        eye.boxb(1.7 * s, 8.0, -4.6, 1, 3, 1, "scales")                                   # stalk
        eye.box((1.7 * s, 11.6, -4.6), (2, 2, 2), "eye")                                   # the glowing eye

    # ---- the great claw (its right): a scallop-shell arm, a heavy palm and a pincer that snaps
    arm = m.bone("right_arm", "body", (-5.0, 5.8, -3.6), rotation=[0, 18, 0])
    arm.box((-6.2, 5.8, -5.8), (2, 2, 5), "shell", rot=[0, 12, 0])                        # arm
    claw = m.bone("right_claw", "right_arm", (-7.2, 5.8, -8.2))
    claw.box((-7.4, 6.2, -10.0), (5, 5, 4), "shell")                                      # the palm
    claw.box((-7.6, 4.6, -13.2), (3, 2, 3), "claw")                                       # fixed finger
    claw.spike((-8.6, 8.6, -10.0), (-0.6, 1.0, 0.2), 3, 2, "coral_orange", segs=[1.0])    # coral on the palm
    claw.boxb(-5.6, 8.6, -11.0, 1, 1, 1, "barnacle")
    pincer = m.bone("right_pincer", "right_claw", (-7.4, 8.0, -11.8))
    pincer.box((-7.4, 8.0, -13.6), (3, 2, 4), "claw", rot=[8, 0, 0])                       # the moving finger

    # ---- the small claw (its left)
    arm = m.bone("left_arm", "body", (5.2, 5.6, -3.4), rotation=[0, -16, 0])
    arm.box((6.0, 5.6, -5.0), (1, 1, 4), "shell")
    claw = m.bone("left_claw", "left_arm", (6.3, 5.6, -7.0))
    claw.box((6.4, 5.8, -8.4), (3, 3, 3), "shell")
    claw.box((6.4, 5.0, -10.6), (2, 1, 2), "claw")
    pincer = m.bone("left_pincer", "left_claw", (6.4, 6.8, -9.6))
    pincer.box((6.4, 6.9, -10.8), (2, 1, 3), "claw", rot=[8, 0, 0])

    # ---- six teal legs: up and out from under the carapace to a knee above its rim, then down to a pointed foot
    for nm, s, z in LEGS:
        leg = m.bone(nm, "body", (5.0 * s, 5.4, z))
        leg.box((7.4 * s, 7.0, z), (5, 1, 1), "scales", rot=[0, 0, LEG_UP * s])            # upper segment
        leg.box((10.3 * s, 4.3, z), (1, 8, 1), "scales", rot=[0, 0, LEG_OUT * s])          # lower segment
        leg.box((11.0 * s, 0.5, z), (1, 1, 1), "claw")                                    # the foot's point
    return m

# =============================================================================== shaders
# The titan's own materials.

def shade_carapace(ctx):
    """The titan's crusted barnacle plate with its glowing gill slits along the sides only (on a plate this broad the
    slit of its narrow edges would be a glowing slab)."""
    face = ctx.face
    if face in ("north", "south"):
        ctx.face = "up"
    try:
        return tt.shade_barn_plate(ctx)
    finally:
        ctx.face = face


SHADERS = dict(tt.SHADERS)
SHADERS["carapace"] = shade_carapace

# =============================================================================== animations


def legs_gait(c, T, stride=14, lift=16, phase=lambda t: 0.0):
    """The tripod gait: each leg swings forward and back (yaw) and lifts (roll up) while it swings forward."""
    for nm, s, z in LEGS:
        off = 0.0 if nm in TRIPOD_A else math.pi
        swing = lambda t, off=off: math.sin(TAU * t / T + off + phase(t))
        up = lambda t, off=off: max(0.0, math.cos(TAU * t / T + off + phase(t)))
        c.f(nm, "rotation", lambda t, s=s, swing=swing, up=up: (0, stride * swing(t) * -s, lift * up(t) * -s))


def anim_idle():
    T = 2.0
    c = Clip("idle", T, loop=True)
    w = lambda t, ph=0.0, h=1: math.sin(TAU * h * t / T + ph)
    c.f("body", "position", lambda t: (0, -0.2 * (1 - math.cos(TAU * t / T)) / 2, 0))
    c.f("body", "rotation", lambda t: (1.2 * w(t, 0.4), 0, 0.8 * w(t, 1.3)))
    # the great claw rests half raised, opening and shutting a little; the small one picks at the ground
    c.f("right_arm", "rotation", lambda t: (-6 + 3 * w(t, 0.6), 2 * w(t, 0.2), 0))
    c.f("right_pincer", "rotation", lambda t: (-8 - 8 * max(0.0, w(t, 0.0, 2)), 0, 0))
    c.f("left_arm", "rotation", lambda t: (6 * max(0.0, w(t, 1.1, 2)) ** 2, 0, 0))
    c.f("left_pincer", "rotation", lambda t: (-14 * max(0.0, w(t, 1.6, 2)) ** 2, 0, 0))
    # eyes twitch about on their stalks (the head turn from the look direction adds to this)
    c.f("right_eye", "rotation", lambda t: (5 * w(t, 0.3, 2), 0, -6 + 4 * w(t, 1.0)))
    c.f("left_eye", "rotation", lambda t: (5 * w(t, 2.1, 2), 0, 6 + 4 * w(t, 2.4)))
    for k, (nm, s, z) in enumerate(LEGS):
        c.f(nm, "rotation", lambda t, k=k, s=s: (0, 2 * w(t, k * 1.1), 1.5 * w(t, k * 0.7) * -s))
    return c


def anim_walk():
    T = 0.8
    c = Clip("walk", T, loop=True)
    ph = lambda t: TAU * t / T
    legs_gait(c, T)
    # a quick scuttle: the shell rocks with each tripod, claws held up in front
    c.f("body", "position", lambda t: (0, 0.35 * abs(math.sin(ph(t))), 0))
    c.f("body", "rotation", lambda t: (0, 4 * math.sin(ph(t)), 3 * math.sin(ph(t))))
    c.f("right_arm", "rotation", lambda t: (-10 + 4 * math.sin(2 * ph(t)), 0, 0))
    c.f("right_pincer", "rotation", lambda t: (-6, 0, 0))
    c.f("left_arm", "rotation", lambda t: (-8 + 5 * math.sin(2 * ph(t) + 1.0), 0, 0))
    c.f("right_eye", "rotation", lambda t: (-4 * math.sin(2 * ph(t)), 0, -4))
    c.f("left_eye", "rotation", lambda t: (-4 * math.sin(2 * ph(t) + 0.5), 0, 4))
    return c


def anim_attack():
    """The claw snap: it rears up, the great claw rising and gaping (0..0.32 s), holds trembling (the tell, to 0.37 s),
    then lunges forward and slams the claw shut in front of it (impact 0.45 s, tick 9: the hit), grinds there, and
    settles back down. 0.9 s (18 ticks)."""
    c = Clip("attack", 0.9)
    up, tell, hit, hold = 0.32, 0.37, 0.45, 0.6
    c.rot("body", [(0, (0, 0, 0)), (up, (-16, 6, 0), "io"), (tell, (-18, 7, 0), "out"), (hit, (10, -4, 0), "in"),
                   (hold, (9, -4, 0)), (0.9, (0, 0, 0), "io")])
    c.pos("body", [(0, (0, 0, 0)), (up, (0, 1.2, 1.2)), (tell, (0, 1.3, 1.3)), (hit, (0, -0.8, -2.0), "in"),
                   (hold, (0, -0.7, -1.8)), (0.9, (0, 0, 0), "io")])
    c.rot("right_arm", [(0, (0, 0, 0)), (up, (-58, 14, 0), "io"), (tell, (-62, 15, 0), "out"), (hit, (10, -6, 0), "in"),
                        (hold, (8, -6, 0)), (0.9, (0, 0, 0), "io")])
    c.f("right_arm", "rotation", lambda t: (shake(t, 24, 2.0), 0, shake(t, 19, 1.4, 1)) if up < t < tell else (0, 0, 0))
    c.rot("right_claw", [(0, (0, 0, 0)), (up, (-20, 0, 0)), (hit, (12, 0, 0), "in"), (0.9, (0, 0, 0))])
    c.rot("right_pincer", [(0, (0, 0, 0)), (up, (-48, 0, 0), "io"), (tell, (-52, 0, 0)), (hit, (4, 0, 0), "snap"),
                           (hold, (2, 0, 0)), (0.9, (0, 0, 0))])
    c.rot("left_arm", [(0, (0, 0, 0)), (up, (-30, -10, 0)), (hit, (8, 4, 0), "in"), (0.9, (0, 0, 0))])
    c.rot("left_pincer", [(0, (0, 0, 0)), (up, (-30, 0, 0)), (hit, (0, 0, 0), "snap"), (0.9, (0, 0, 0))])
    c.rot("right_eye", [(0, (0, 0, 0)), (up, (-14, 0, -10)), (hit, (12, 0, -4), "in"), (0.9, (0, 0, 0))])
    c.rot("left_eye", [(0, (0, 0, 0)), (up, (-14, 0, 10)), (hit, (12, 0, 4), "in"), (0.9, (0, 0, 0))])
    # the back legs dig in as it rears, the front ones lift; all brace on the snap
    for nm, s, z in LEGS:
        front = z < 0
        c.rot(nm, [(0, (0, 0, 0)), (up, (0, (8 if front else -6) * -s, (14 if front else -4) * -s)),
                   (hit, (0, (-10 if front else 4) * -s, -6 * -s), "in"), (hold, (0, (-9 if front else 4) * -s, -5 * -s)),
                   (0.9, (0, 0, 0), "io")])
    jolt = lambda t: env(t, hit, hit + 0.02, hit + 0.08, hold + 0.04)
    c.f("body", "rotation", lambda t: (shake(t, 28, 1.8) * jolt(t), 0, 0))
    return c


def anim_spawn():
    """It bursts up out of the ground (root from 10 below, overshooting), legs unfolding from tucked under it, claws flung
    wide, then shakes the sand off with a clack. 1.0 s (20 ticks): it stands still meanwhile."""
    c = Clip("spawn", 1.0)
    c.pos("root", [(0, (0, -10, 0)), (0.1, (0, -9.5, 0), "in"), (0.45, (0, 1.4, 0), "out3"), (0.62, (0, -0.3, 0), "io"),
                   (0.78, (0, 0, 0), "io")])
    c.rot("root", [(0, (-30, 20, 0)), (0.45, (6, -4, 0), "out3"), (0.78, (0, 0, 0), "io")])
    c.scl("root", [(0, (0.6, 0.6, 0.6)), (0.1, (0.65, 0.65, 0.65), "in"), (0.45, (1.06, 1.06, 1.06), "out3"),
                   (0.62, (0.98, 0.98, 0.98), "io"), (0.78, (1, 1, 1), "io")])
    for nm, s, z in LEGS:
        c.rot(nm, [(0, (0, 0, -50 * -s)), (0.2, (0, 0, -50 * -s)), (0.55, (0, 0, 8 * -s), "out3"), (0.75, (0, 0, 0), "io")])
    for nm, s in (("right_arm", -1), ("left_arm", 1)):
        c.rot(nm, [(0, (-30, 0, 0)), (0.45, (-40, 30 * s, 0), "out"), (0.7, (-20, 20 * s, 0), "io"), (1.0, (0, 0, 0), "io")])
    c.rot("right_pincer", [(0, (0, 0, 0)), (0.5, (-40, 0, 0), "out"), (0.72, (4, 0, 0), "snap"), (1.0, (0, 0, 0))])
    c.rot("left_pincer", [(0, (0, 0, 0)), (0.5, (-30, 0, 0), "out"), (0.74, (2, 0, 0), "snap"), (1.0, (0, 0, 0))])
    # the head owns its look in the spawn: the eyes pop up out of the shell and look round
    c.rot("head", [(0, (20, 0, 0)), (0.5, (12, 0, 0)), (0.7, (-6, 18, 0), "out"), (0.86, (-4, -14, 0), "io"), (1.0, (0, 0, 0), "io")])
    for nm in ("right_eye", "left_eye"):
        c.scl(nm, [(0, (0.3, 0.3, 0.3)), (0.4, (0.4, 0.4, 0.4)), (0.6, (1.2, 1.2, 1.2), "out"), (0.8, (1, 1, 1), "io")])
    shiver = lambda t: env(t, 0.62, 0.66, 0.8, 0.9)
    c.f("body", "rotation", lambda t: (shake(t, 26, 2.4) * shiver(t), shake(t, 21, 2.0, 2) * shiver(t), shake(t, 23, 2.0, 3) * shiver(t)))
    return c


# The bones this model spins on purpose, spared by the Euler check before every export (titanlib.euler_check): none
# (its death rolls it over and sinks it, no tumble).
SPINS = ()


def anim_death():
    """It reels back (0..0.15 s), its claws drop and its legs curl up under it, it keels over onto its side (by 0.5 s)
    and sinks into the ground, shrinking like foam: gone by 0.95 s (it is removed at 1.0 s). 1.0 s, held."""
    c = Clip("death", 1.0, loop="hold")
    c.rot("body", [(0, (0, 0, 0)), (0.15, (-14, 0, 0), "out"), (0.3, (-8, 0, 10)), (0.55, (-6, 0, 96), "in"), (1.0, (-6, 0, 96))])
    c.pos("body", [(0, (0, 0, 0)), (0.15, (0, 0.8, 0.6), "out"), (0.55, (2.0, 1.5, 0.6), "in"), (1.0, (2.0, 1.5, 0.6))])
    c.f("body", "rotation", lambda t: (shake(t, 30, 2.5) * env(t, 0.1, 0.13, 0.22, 0.28), 0, 0))
    for nm, s, z in LEGS:
        c.rot(nm, [(0, (0, 0, 0)), (0.15, (0, 0, 10 * -s), "out"), (0.45, (0, 0, -60 * -s), "in"), (1.0, (0, 0, -64 * -s))])
    for nm in ("right_arm", "left_arm"):
        c.rot(nm, [(0, (0, 0, 0)), (0.15, (-30, 0, 0), "out"), (0.45, (30, 0, 0), "in"), (1.0, (32, 0, 0))])
    c.rot("right_pincer", [(0, (0, 0, 0)), (0.15, (-40, 0, 0), "out"), (0.4, (-20, 0, 0)), (1.0, (-20, 0, 0))])
    for nm, s in (("right_eye", -1), ("left_eye", 1)):
        c.rot(nm, [(0, (0, 0, 0)), (0.15, (-20, 0, 12 * s), "out"), (0.5, (40, 0, 30 * s), "in"), (1.0, (40, 0, 30 * s))])
    sink = lambda t: ease("in", (t - 0.5) / 0.45) if t > 0.5 else 0.0
    c.f("root", "position", lambda t: (0, -9 * sink(t), 0))
    c.f("root", "scale", lambda t: (1 - 0.5 * sink(t), max(0.02, 1 - 0.9 * sink(t)), 1 - 0.5 * sink(t)))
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
