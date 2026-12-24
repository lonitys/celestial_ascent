"""Shield Drone: the Sentinel Construct's minion, a floating sphere of the Construct's own obsidian and purpur.

An obsidian core in a gold belt, purpur caps above and below, the Construct's violet eye-lens behind two sliding visor
plates (the "head": it turns with the look), two gold-edged purpur fins, a pair of end-rod antennas, and under it the
Construct's levitation rune circle, turning. Same materials, palette and texel density as the Construct
(sentinel_construct.SHADERS), so it reads as one of its parts flying beside it.

Animations (the minion contract, boss/BossMinion): idle, fly, attack (the lens charges, the zap on tick 9 of 18), spawn
(it unfolds on the ground and rises to its hover, 20 ticks) and death (it shorts out, drops and comes apart, 20 ticks).

Run: python shield_drone.py [--preview]
"""
import math
import os
import sys

import bosslib as tl
import sentinel_construct as sc
from animkit.clip import Clip, ease, env, shake  # noqa: F401  (the 2.0 clips: authored key times sampled exactly)
from rig import TAU, sides, tremor

NAME = "shield_drone"
HITBOX = (0.75, 0.75)
FRAME = (30, 30)
HOVER = 6.5   # the core's centre above the entity's feet (model px)

# =============================================================================== geometry


def build_model():
    m = tl.Model(NAME)
    body = m.bone("body", "root", (0, HOVER, 0))
    body.boxb(0, 3, 0, 7, 7, 7, "obsidian_runes")                          # the core
    body.boxb(0, 6, 0, 8, 1, 8, "gold_band")                               # its belt
    body.boxb(0, 10, 0, 6, 1, 6, "purpur_trim")                            # top cap
    body.boxb(0, 11, 0, 4, 1, 4, "gold")                                   # crown boss
    body.boxb(0, 2, 0, 5, 1, 5, "purpur")                                  # bottom cap
    body.box((0, 1.5, 0), (3, 1, 3), "orb")                                # the glowing keel
    body.box((0, 7.0, 3.6), (4, 3, 1), "vent")                             # a vent at the back

    head = m.bone("head", "body", (0, HOVER, -3.5))                        # the lens assembly: turns with the look
    head.box((0, 6.5, -3.9), (5, 5, 1), "obsidian")                        # lens socket
    head.box((0, 6.5, -4.45), (4, 4, 1), "lens", inflate=0.02)             # the lens
    head.plane((0, 6.5, -5.02), 6, 6, "lens_ring")                         # its glowing iris ring
    vt = m.bone("visor_top", "head", (0, 9.0, -4.6))
    vt.box((0, 9.0, -4.8), (6, 1, 1), "visor")
    vb = m.bone("visor_bottom", "head", (0, 4.0, -4.6))
    vb.box((0, 4.0, -4.8), (6, 1, 1), "visor")

    for s, nm in sides():
        fin = m.bone(f"{nm}_fin", "body", (4.0 * s, 7.0, 0))
        fin.box((5.0 * s, 6.8, 0.8), (1, 4, 6), "purpur", rot=[0, 0, -12 * s])        # the fin
        fin.box((5.5 * s, 9.2, 0.8), (1, 1, 7), "gold_fin", rot=[0, 0, -12 * s])      # its gold edge
    ant = m.bone("antenna", "body", (0, 11.5, 1.0))
    for s in (-1, 1):
        sc.rod(ant, (1.5 * s, 11.5, 1.0), (0.35 * s, 1.0, 0.3), 3, 1, "rod", tip=0.4)

    rune = m.bone("rune", "body", (0, 0.4, 0))                             # the levitation circle under it
    rune.plane((0, 0.4, 0), 12, 12, "rune_circle", rot=[90, 0, 0])
    return m


SHADERS = sc.SHADERS

# =============================================================================== animations
FINS = [(s, f"{nm}_fin") for s, nm in sides()]


def spin(c, T, turns=1.0):
    """The rune circle turns {turns} times per loop of T seconds (a whole turn: the loop is seamless)."""
    c.f("rune", "rotation", lambda t: (0, 360 * turns * t / T, 0))


def anim_idle():
    T = 2.0
    c = Clip("idle", T, loop=True)
    w = lambda t, ph=0.0: math.sin(TAU * t / T + ph)
    spin(c, T)
    c.f("body", "position", lambda t: (0, 0.6 * w(t), 0))
    c.f("body", "rotation", lambda t: (2 * w(t, 1.3), 0, 2.5 * w(t, 0.4)))
    for s, fin in FINS:
        c.f(fin, "rotation", lambda t, s=s: (0, 0, 6 * w(t, 0.8) * s))
    c.f("antenna", "rotation", lambda t: (4 * w(t, 2.0), 0, 0))
    c.f("visor_top", "position", lambda t: (0, 0.2 * w(t, 1.0), 0))
    c.f("visor_bottom", "position", lambda t: (0, -0.2 * w(t, 1.0), 0))
    return c


def anim_fly():
    T = 1.0
    c = Clip("fly", T, loop=True)
    w = lambda t, ph=0.0: math.sin(TAU * t / T + ph)
    spin(c, T)
    c.f("body", "position", lambda t: (0, 0.5 * w(t * 2), 0.6))
    c.f("body", "rotation", lambda t: (14 + 2 * w(t, 0.5), 0, 3 * w(t)))     # nose down, rocking
    for s, fin in FINS:
        c.f(fin, "rotation", lambda t, s=s: (0, -22 * s, (10 + 8 * w(t * 2, 0.6)) * s))   # swept back, beating
    c.f("antenna", "rotation", lambda t: (-18 + 3 * w(t * 2), 0, 0))
    return c


IMPACT = 0.45   # BossMinion.attackImpactTick (9) of 18 ticks


def anim_attack():
    L = 0.9
    c = Clip("attack", L)
    spin(c, L, 0.5)
    # rears back as the lens charges, snaps forward on the zap, recoils and settles
    c.rot("body", [(0, (0, 0, 0)), (0.35, (-18, 0, 0), "io"), (IMPACT, (16, 0, 0), "snap"), (0.6, (8, 0, 0)), (L, (0, 0, 0), "io")])
    c.pos("body", [(0, (0, 0, 0)), (0.35, (0, 0.8, 1.2), "io"), (IMPACT, (0, -0.4, -1.6), "snap"), (0.6, (0, 0, 0.6)), (L, (0, 0, 0), "io")])
    for s, fin in FINS:
        c.rot(fin, [(0, (0, 0, 0)), (0.35, (0, 0, 34 * s), "io"), (IMPACT, (0, -10 * s, -8 * s), "snap"), (L, (0, 0, 0), "io")])
    c.pos("visor_top", [(0, (0, 0, 0)), (0.3, (0, 1.4, 0), "io"), (0.7, (0, 1.4, 0)), (L, (0, 0, 0), "io")])
    c.pos("visor_bottom", [(0, (0, 0, 0)), (0.3, (0, -1.4, 0), "io"), (0.7, (0, -1.4, 0)), (L, (0, 0, 0), "io")])
    c.scl("head", [(0, (1, 1, 1)), (0.38, (1.25, 1.25, 1.1), "in"), (IMPACT, (1.4, 1.4, 1.3), "snap"), (0.65, (1.05, 1.05, 1.0)),
                   (L, (1, 1, 1), "io")])
    c.rot("antenna", [(0, (0, 0, 0)), (0.35, (14, 0, 0)), (IMPACT, (-22, 0, 0), "snap"), (L, (0, 0, 0), "io")])
    return c


def anim_spawn():
    L = 1.0
    c = Clip("spawn", L)
    # folded on the ground (fins shut over it, visors closed, the circle not yet lit), unfolds, rises to its hover
    # its keel rests on the ground (the core sits 1 px lower), then it lifts past its hover and settles
    c.pos("body", [(0, (0, -1.0, 0)), (0.3, (0, -1.0, 0)), (0.62, (0, 1.6, 0), "out"), (0.85, (0, -0.3, 0), "io"), (L, (0, 0, 0), "io")])
    c.rot("body", [(0, (0, 0, 0)), (0.25, (-8, 0, 0)), (0.55, (10, 0, 0), "io"), (0.85, (-3, 0, 0), "io"), (L, (0, 0, 0), "io")])
    for s, fin in FINS:
        c.rot(fin, [(0, (0, -80 * s, 0)), (0.2, (0, -80 * s, 0)), (0.5, (0, 10 * s, 6 * s), "back"), (L, (0, 0, 0), "io")])
    c.scl("rune", [(0, (0, 0, 0)), (0.15, (0, 0, 0)), (0.45, (1.15, 1, 1.15), "out"), (0.6, (1, 1, 1), "io"), (L, (1, 1, 1))])
    c.f("rune", "rotation", lambda t: (0, 360 * ease("out", t / L), 0))
    c.pos("visor_top", [(0, (0, -2.0, 0)), (0.5, (0, -2.0, 0)), (0.7, (0, 0.6, 0), "out"), (L, (0, 0, 0), "io")])
    c.pos("visor_bottom", [(0, (0, 2.0, 0)), (0.5, (0, 2.0, 0)), (0.7, (0, -0.6, 0), "out"), (L, (0, 0, 0), "io")])
    c.scl("head", [(0, (0.7, 0.7, 0.7)), (0.55, (0.7, 0.7, 0.7)), (0.7, (1.15, 1.15, 1.1), "out"), (L, (1, 1, 1), "io")])
    c.rot("head", [(0, (0, 0, 0)), (0.65, (0, 0, 0)), (0.8, (0, -14, 0), "io"), (0.92, (0, 10, 0), "io"), (L, (0, 0, 0), "io")])
    c.rot("antenna", [(0, (-60, 0, 0)), (0.35, (-60, 0, 0)), (0.6, (8, 0, 0), "back"), (L, (0, 0, 0), "io")])
    return c


def anim_death():
    L = 1.0
    c = Clip("death", L, loop="hold")
    t0 = 0.35   # it shorts out until here, then drops and comes apart
    c.f("body", "rotation", lambda t: (tremor(t, 0.0, 0.05, 0.3, 0.38, 9, 31), tremor(t, 0.0, 0.05, 0.3, 0.38, 6, 27, 2),
                                       tremor(t, 0.0, 0.05, 0.3, 0.38, 9, 23, 4)))
    # (the entity itself falls once it is dead: its gravity comes back, ShieldDrone.die)
    drop = tl.Track([(0, 0.0), (t0, 0.6), (0.62, -1.0, "in"), (0.7, -0.4, "out"), (0.78, -1.0, "in"), (L, -1.0)])
    c.f("body", "position", lambda t: (0, float(drop(t)), 0))
    c.rot("body", [(0, (0, 0, 0)), (t0, (0, 0, 0)), (0.62, (34, 0, 22), "in"), (L, (38, 0, 26))])
    # the lens flares and goes dark, the visors slam shut
    c.scl("head", [(0, (1, 1, 1)), (0.12, (1.35, 1.35, 1.2), "out"), (t0, (1.2, 1.2, 1.1)), (0.5, (0.6, 0.6, 0.6), "in"), (L, (0.6, 0.6, 0.6))])
    c.pos("visor_top", [(0, (0, 0, 0)), (0.1, (0, 1.4, 0), "out"), (t0, (0, 1.2, 0)), (0.45, (0, -1.6, 0), "in"), (L, (0, -1.6, 0))])
    c.pos("visor_bottom", [(0, (0, 0, 0)), (0.1, (0, -1.4, 0), "out"), (t0, (0, -1.2, 0)), (0.45, (0, 1.6, 0), "in"), (L, (0, 1.6, 0))])
    # the rune circle flickers out; the fins and antennas break off and fly
    c.scl("rune", [(0, (1, 1, 1)), (0.1, (1.2, 1, 1.2)), (0.2, (0.6, 1, 0.6)), (0.28, (1.0, 1, 1.0)), (t0, (0, 0, 0), "in"), (L, (0, 0, 0))])

    def fly(vel, spin_, delay):
        def pos(t):
            u = max(0.0, t - t0 - delay)
            return (vel[0] * u, vel[1] * u - 60 * u * u, vel[2] * u)

        def rot(t):
            u = max(0.0, t - t0 - delay)
            return (spin_[0] * u, spin_[1] * u, spin_[2] * u)
        return pos, rot

    for bone, vel, sp, delay in (("right_fin", (-14, 10, 2), (90, 0, 300), 0.0), ("left_fin", (14, 8, -3), (-60, 0, -280), 0.04),
                                 ("antenna", (2, 16, 6), (-320, 40, 0), 0.02)):
        pos, rot = fly(vel, sp, delay)
        c.f(bone, "position", pos)
        c.f(bone, "rotation", rot)
    gone = lambda t: 1 - ease("in", (t - 0.62) / 0.36) if t > 0.62 else 1.0
    for bone in ("right_fin", "left_fin", "antenna"):
        c.f(bone, "scale", lambda t: (gone(t),) * 3)
    shrink = lambda t: 1 - ease("in", (t - 0.8) / 0.2) if t > 0.8 else 1.0
    c.f("body", "scale", lambda t: (shrink(t),) * 3)
    return c


# The bones this model spins on purpose, as (animation, bone) pairs, which the Euler check spares there
# (bosslib.euler_check, before every export): its rune, spun once round in each of the clips that key it
# (bosslib.SPIN_WRAP folds the turn back).
SPINS = tuple((clip, "rune") for clip in ("idle", "fly", "attack", "spawn"))


def clips():
    return [anim_idle(), anim_fly(), anim_attack(), anim_spawn(), anim_death()]


POSES = [
    ("idle", [0.0, 0.5, 1.0, 1.5]),
    ("fly", [0.0, 0.25, 0.5, 0.75]),
    ("attack", [0.2, 0.35, 0.45, 0.6, 0.85]),
    ("spawn", [0.05, 0.3, 0.5, 0.7, 0.9]),
    ("death", [0.12, 0.35, 0.55, 0.75, 0.95]),
]


def build(preview=True):
    m = build_model()
    geo, rgba, glow, anims = tl.build(NAME, m, SHADERS, clips(), visible=(1.5, 1.5, 0.5))
    out = []
    if preview:
        out += tl.previews(NAME, geo, rgba, glow, anims, HITBOX, POSES, frame=FRAME, scale=14.0)
        out.append(tl.contact_sheet(NAME, geo, rgba, glow, anims, POSES, frame=(26, 26), scale=8.0))
    return out


def main():
    for p in build("--preview" in sys.argv):
        print("preview", p)


if __name__ == "__main__":
    main()
