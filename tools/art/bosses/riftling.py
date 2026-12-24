"""Riftling: the Ender Colossus's minion, a knee-high imp of the End broken off the Colossus's own empire.

A hunched shell of the Colossus's cracked, gold-trimmed purpur over an obsidian frame, a skull of obsidian with one
teal ender eye under a gold brow, two crystal horns, a crest of the Colossus's purpur crystals along its back, long
obsidian arms ending in gold claws, short legs on broad purpur feet. Same materials, palette and texel density as the
Colossus (ender_colossus.SHADERS), so it reads as a shard of it.

Animations (the minion contract, boss/BossMinion): idle, walk, attack (it rears up and rakes both claws down, the hit on
tick 9 of 18), spawn (it climbs up out of a rift in the ground, 20 ticks) and death (it shudders, its crest flies off and
it crumbles away, 20 ticks).

Run: python riftling.py [--preview]
"""
import math
import sys

import bosslib as tl
import ender_colossus as ec
from animkit.clip import Clip, ease, env, shake  # noqa: F401  (the 2.0 clips: authored key times sampled exactly)
from rig import TAU, sides, tremor

NAME = "riftling"
HITBOX = (0.7, 1.0)
FRAME = (34, 34)
CREST = ("crest_mid", "crest_right", "crest_left")

# =============================================================================== geometry


def build_model():
    m = tl.Model(NAME)
    # ---- legs: short obsidian legs on broad purpur feet with gold toe caps
    for s, nm in sides():
        leg = m.bone(f"{nm}_leg", "root", (2.0 * s, 5.0, 0.8))
        leg.boxb(2.0 * s, 1.5, 0.8, 2, 4, 2, "obsidian")                       # leg
        leg.boxb(2.0 * s, 0, 0.3, 3, 2, 4, "purpur_c")                         # foot
        leg.boxb(2.0 * s, 0, -2.1, 3, 1, 1, "gold")                            # toe cap

    body = m.bone("body", "root", (0, 5.5, 0.8))
    body.boxb(0, 4.0, 0.8, 5, 3, 4, "obsidian_runes")                          # pelvis

    # ---- the shell, hunched well forward: an imp's crouch
    chest = m.bone("chest", "body", (0, 6.5, 0.8), rotation=[30, 0, 0])
    chest.boxb(0, 6.5, 1.0, 7, 5, 5, "purpur_c")                               # shell
    chest.boxb(0, 11.0, 1.0, 8, 2, 6, "purpur_ct")                             # shoulder yoke
    chest.box((0, 8.9, -1.65), (5, 3, 1), "obsidian_runes")                    # chest plate
    chest.box((0, 9.0, -2.25), (2, 2, 1), "gem", rot=[0, 0, 45])               # its heart gem
    chest.box((0, 8.5, 3.65), (5, 4, 1), "obsidian")                           # back plate

    # ---- the crest: the Colossus's purpur crystals along its back (each its own bone: they fly off as it dies)
    for nm, base, d, L, w in (("crest_mid", (0, 11.2, 3.0), (0, 0.8, 1.0), 6, 2.6),
                              ("crest_right", (-2.3, 10.6, 2.8), (-0.6, 0.8, 0.9), 4, 2),
                              ("crest_left", (2.3, 10.6, 2.8), (0.6, 0.8, 0.9), 4, 2)):
        m.bone(nm, "chest", base).spike(base, d, L, w, "crystal", segs=[0.6, 0.45], tip=0.5)

    # ---- the head: thrust forward under the yoke, an obsidian skull with one teal ender eye, crystal horns
    m.bone("neck", "chest", (0, 9.8, -2.5), rotation=[-30, 0, 0])            # sets the head upright again
    head = m.bone("head", "neck", (0, 9.8, -2.5))
    head.boxb(0, 9.2, -4.4, 5, 4, 5, "obsidian")                               # skull
    head.box((0, 13.35, -6.1), (5, 1, 2), "gold", rot=[10, 0, 0])              # brow
    head.box((0, 9.4, -6.8), (4, 1, 1), "purpur_c")                            # jaw plate
    for s in (-1, 1):
        head.spike((1.7 * s, 12.8, -3.6), (0.6 * s, 0.8, 0.6), 4, 1.6, "crystal", segs=[0.6, 0.45], tip=0.5)
    eye = m.bone("eye", "head", (0, 11.3, -7.0))
    eye.box((0, 11.3, -6.95), (3, 2, 1), "eye_core", inflate=0.05)            # the ender eye

    # ---- arms: long, obsidian, purpur forearms, gold claws that reach its shins
    for s, nm in sides():
        arm = m.bone(f"{nm}_arm", "chest", (4.6 * s, 11.0, 1.0), rotation=[-30, 0, -8 * s])
        arm.boxb(5.0 * s, 7.0, 1.0, 2, 4, 2, "obsidian")                       # upper arm
        arm.box((5.1 * s, 11.1, 1.0), (3, 2, 3), "purpur_ct")                  # shoulder pad
        fore = m.bone(f"{nm}_forearm", f"{nm}_arm", (5.0 * s, 7.3, 1.0), rotation=[-20, 0, 0])
        fore.boxb(5.0 * s, 4.0, 1.0, 2, 3, 2, "purpur_c")                      # forearm
        fore.boxb(5.0 * s, 3.5, 1.0, 3, 1, 3, "gold_band")                     # cuff
        for k in (-1, 0, 1):
            fore.box((5.0 * s + 0.8 * k, 2.3, 0.4), (1, 2, 1), "gold_fin", rot=[-14, 0, 6 * k * s])   # claws
    return m


SHADERS = ec.SHADERS

# =============================================================================== animations
ARMS = [(s, f"{nm}_arm", f"{nm}_forearm") for s, nm in sides()]


def anim_idle():
    T = 2.4
    c = Clip("idle", T, loop=True)
    w = lambda t, ph=0.0, h=1: math.sin(TAU * h * t / T + ph)
    c.f("body", "position", lambda t: (0, -0.25 * (1 - math.cos(TAU * t / T)) / 2, 0))
    c.f("chest", "rotation", lambda t: (-2.0 * w(t), 1.5 * w(t, 1.1), 0))
    for s, arm, fore in ARMS:
        c.f(arm, "rotation", lambda t, s=s: (3.0 * w(t, 0.6 + s), 0, 2.0 * w(t, 0.3) * s))
        c.f(fore, "rotation", lambda t, s=s: (-4.0 * w(t, 1.2 + s), 0, 0))
    # it twitches its head sideways (z only: the look turns it) and its eye pulses
    c.f("head", "rotation", lambda t: (0, 0, 4 * w(t, 0.4) + 2 * w(t, 1.0, 3)))
    c.f("eye", "scale", lambda t: (1 + 0.12 * max(0.0, w(t, 0.0, 2)) ** 3,) * 3)
    for k, b in enumerate(CREST):
        c.f(b, "rotation", lambda t, k=k: (2.0 * w(t, k * 2.1, 2), 0, 1.5 * w(t, k * 1.3)))
    return c


def anim_walk():
    T = 0.8
    c = Clip("walk", T, loop=True)
    ph = lambda t: TAU * t / T
    c.f("right_leg", "rotation", lambda t: (-34 * math.sin(ph(t)), 0, 0))
    c.f("left_leg", "rotation", lambda t: (34 * math.sin(ph(t)), 0, 0))
    # a quick scuttle: a hop on each step, swaying, hunched lower
    c.f("body", "position", lambda t: (0, 0.6 * abs(math.sin(ph(t))) - 0.3, 0))
    c.f("body", "rotation", lambda t: (0, 8 * math.sin(ph(t)), -5 * math.sin(ph(t))))
    c.f("chest", "rotation", lambda t: (8 + 2 * math.cos(2 * ph(t)), -6 * math.sin(ph(t)), 2 * math.sin(ph(t))))
    for s, arm, fore in ARMS:
        sg = 1 if s < 0 else -1
        c.f(arm, "rotation", lambda t, sg=sg: (28 * sg * math.sin(ph(t)), 0, 0))
        c.f(fore, "rotation", lambda t, sg=sg: (-12 - 12 * max(0.0, -sg * math.sin(ph(t))), 0, 0))
    c.f("head", "rotation", lambda t: (0, 0, -3 * math.sin(ph(t))))
    for k, b in enumerate(CREST):
        c.f(b, "rotation", lambda t, k=k: (4 * math.sin(2 * ph(t) - 0.8 - k), 0, 2 * math.sin(ph(t) - k)))
    return c


IMPACT = 0.45   # BossMinion.attackImpactTick (9) of 18 ticks


def anim_attack():
    """It rears up, both claws high and back (to 0.3 s), holds with a tremble (the tell, to 0.37 s), rakes them down and
    across in front (the hit at 0.45 s, tick 9), crouches through it and recovers. 0.9 s (18 ticks)."""
    L = 0.9
    c = Clip("attack", L)
    up, tell, hold = 0.3, 0.37, 0.6
    c.rot("chest", [(0, (0, 0, 0)), (up, (-24, 0, 0), "io"), (tell, (-26, 0, 0), "out"), (IMPACT, (26, 0, 0), "in"),
                    (hold, (22, 0, 0)), (L, (0, 0, 0), "io")])
    c.pos("body", [(0, (0, 0, 0)), (up, (0, 0.8, 1.0), "io"), (tell, (0, 0.9, 1.0)), (IMPACT, (0, -1.2, -1.4), "in"),
                   (hold, (0, -1.1, -1.3)), (L, (0, 0, 0), "io")])
    for s, arm, fore in ARMS:
        c.rot(arm, [(0, (0, 0, 0)), (up, (-150, 0, -16 * s), "io"), (tell, (-156, 0, -18 * s), "out"),
                    (IMPACT, (-20, 0, 20 * s), "in"), (hold, (-16, 0, 18 * s)), (L, (0, 0, 0), "io")])
        c.rot(fore, [(0, (0, 0, 0)), (up, (-30, 0, 0)), (IMPACT, (-8, 0, 0), "in"), (hold, (-10, 0, 0)), (L, (0, 0, 0))])
        c.f(arm, "rotation", lambda t, s=s: (shake(t, 22, 2.0, 1 + s), 0, 0) if up < t < tell else (0, 0, 0))
    c.rot("right_leg", [(0, (0, 0, 0)), (up, (8, 0, 0)), (IMPACT, (-20, 0, 0), "in"), (hold, (-18, 0, 0)), (L, (0, 0, 0))])
    c.rot("left_leg", [(0, (0, 0, 0)), (up, (-6, 0, 0)), (IMPACT, (14, 0, 0), "in"), (hold, (12, 0, 0)), (L, (0, 0, 0))])
    c.scl("eye", [(0, (1, 1, 1)), (up, (1.3, 1.3, 1.2), "io"), (IMPACT, (1.45, 1.45, 1.3), "snap"), (hold, (1.1, 1.1, 1.0)),
                  (L, (1, 1, 1), "io")])
    for k, b in enumerate(CREST):
        c.rot(b, [(0, (0, 0, 0)), (up, (-10, 0, 0)), (IMPACT, (14, 0, (k - 1) * 5), "in"), (IMPACT + 0.12, (-5, 0, 0)),
                  (L, (0, 0, 0))])
    return c


def anim_spawn():
    """It climbs up out of a rift in the ground (root from 14 below, overshooting), claws first, its crest snapping in,
    its eye lighting as it stands, and it shakes itself. 1.0 s (20 ticks): it stands still meanwhile."""
    L = 1.0
    c = Clip("spawn", L)
    c.pos("root", [(0, (0, -14, 0)), (0.1, (0, -13, 0), "in"), (0.55, (0, 1.0, 0), "out3"), (0.7, (0, -0.3, 0), "io"),
                   (0.82, (0, 0, 0), "io")])
    c.scl("root", [(0, (0.6, 0.5, 0.6)), (0.12, (0.65, 0.55, 0.65), "in"), (0.55, (1.04, 1.06, 1.04), "out3"),
                   (0.82, (1, 1, 1), "io")])
    c.rot("chest", [(0, (30, 0, 0)), (0.55, (12, 0, 0)), (0.72, (-12, 0, 0), "out"), (L, (0, 0, 0), "io")])
    c.f("chest", "rotation", lambda t: (shake(t, 24, 2.0) * env(t, 0.72, 0.76, 0.86, 0.94), shake(t, 19, 2.0, 2) * env(t, 0.72, 0.76, 0.86, 0.94), 0))
    for s, arm, fore in ARMS:
        c.rot(arm, [(0, (-160, 0, -20 * s)), (0.3, (-150, 0, -20 * s)), (0.55, (-60, 0, -30 * s), "out"), (0.8, (-10, 0, -8 * s), "io"),
                    (L, (0, 0, 0), "io")])
        c.rot(fore, [(0, (-10, 0, 0)), (0.55, (-40, 0, 0)), (L, (0, 0, 0), "io")])
    for k, b in enumerate(CREST):
        t0, t1 = 0.3 + 0.05 * k, 0.65 + 0.04 * k
        c.scl(b, [(0, (0.2, 0.2, 0.2)), (t0, (0.2, 0.2, 0.2)), (t1, (1.1, 1.1, 1.1), "out"), (t1 + 0.1, (1, 1, 1), "io")])
    c.rot("head", [(0, (20, 0, 0)), (0.6, (10, 0, 0)), (0.75, (-14, 10, 0), "out"), (0.88, (-4, -8, 0), "io"), (L, (0, 0, 0), "io")])
    c.scl("eye", [(0, (0.3, 0.3, 0.3)), (0.6, (0.3, 0.3, 0.3)), (0.72, (1.5, 1.5, 1.3), "out"), (L, (1, 1, 1), "io")])
    return c


SHATTER = [   # (bone, velocity x, y, z in units/s, spin deg/s, start delay)
    ("crest_mid", (2, 36, 26), (240, 60, 140), 0.0),
    ("crest_right", (-30, 28, 16), (180, -120, 320), 0.02),
    ("crest_left", (30, 26, 16), (-200, 110, -300), 0.03),
    ("head", (0, 30, -24), (-260, 180, 60), 0.04),
    ("right_forearm", (-30, 12, -14), (-200, 0, 300), 0.05),
    ("left_forearm", (28, 10, -16), (-240, 0, -280), 0.05),
]

# The bones this model spins on purpose, as (animation, bone) pairs, which the Euler check spares there
# (bosslib.euler_check, before every export): every piece its death flings off tumbles as it flies (SHATTER), in that
# clip only.
SPINS = tuple(("death", b) for b, *_ in SHATTER)


def anim_death():
    """It recoils (to 0.14 s), shudders as its eye flares (to 0.26 s), then comes apart: its crest, head and claws fly
    out, tumbling and shrinking, the rest crumbles into the ground; all gone by 0.95 s (removed at 1.0 s). Held."""
    L = 1.0
    c = Clip("death", L, loop="hold")
    t0 = 0.26
    c.rot("chest", [(0, (0, 0, 0)), (0.14, (-22, 0, 6), "out"), (t0, (-14, 0, 8)), (0.6, (40, 0, 20), "in"), (L, (40, 0, 20))])
    c.f("chest", "rotation", lambda t: (tremor(t, 0.1, 0.14, t0 - 0.02, t0, 3.0, 30), 0, tremor(t, 0.1, 0.14, t0 - 0.02, t0, 2.0, 27, 2)))
    for s, arm, fore in ARMS:
        c.rot(arm, [(0, (0, 0, 0)), (0.14, (-40, 0, -40 * s), "out"), (t0, (-30, 0, -34 * s))])
    c.rot("head", [(0, (0, 0, 0)), (0.14, (-24, 0, 0), "out"), (t0, (-18, 8, 6))])
    c.scl("eye", [(0, (1, 1, 1)), (0.12, (1.5, 1.5, 1.3), "out"), (t0, (1.7, 1.7, 1.4)), (t0 + 0.08, (0, 0, 0), "out")])

    def fly(vel, spin, delay):
        def pos(t):
            u = max(0.0, t - t0 - delay)
            return (vel[0] * u, vel[1] * u - 100 * u * u, vel[2] * u)

        def rot(t):
            u = max(0.0, t - t0 - delay)
            return (spin[0] * u, spin[1] * u, spin[2] * u)
        return pos, rot

    for b, vel, spin, delay in SHATTER:
        pos, rot = fly(vel, spin, delay)
        c.f(b, "position", pos)
        c.f(b, "rotation", rot)
    shrink = lambda t: 1 - ease("in", (t - t0 - 0.2) / 0.5) if t > t0 + 0.2 else 1.0
    for b, _, _, _ in SHATTER:
        c.f(b, "scale", lambda t: (shrink(t),) * 3)
    crumble = lambda t: 1 - ease("in", (t - t0 - 0.05) / 0.62) if t > t0 + 0.05 else 1.0
    for b in ("body", "right_leg", "left_leg"):
        c.f(b, "scale", lambda t: (crumble(t) ** 0.6, crumble(t), crumble(t) ** 0.6))
    c.pos("body", [(0, (0, 0, 0)), (0.14, (0, 0.6, 0.8), "out"), (t0, (0, 0.2, 0.6)), (0.8, (0, -3.0, 0.6), "in")])
    return c


def clips():
    return [anim_idle(), anim_walk(), anim_attack(), anim_spawn(), anim_death()]


POSES = [
    ("idle", [0.0, 0.6, 1.2, 1.8]),
    ("walk", [0.0, 0.2, 0.4, 0.6]),
    ("attack", [0.15, 0.3, 0.37, 0.45, 0.7]),
    ("spawn", [0.08, 0.3, 0.55, 0.72, 0.9]),
    ("death", [0.12, 0.26, 0.45, 0.65, 0.85]),
]


def build(preview=True):
    m = build_model()
    geo, rgba, glow, anims = tl.build(NAME, m, SHADERS, clips(), visible=(1.8, 1.8, 0.6))
    out = []
    if preview:
        out += tl.previews(NAME, geo, rgba, glow, anims, HITBOX, POSES, frame=FRAME, scale=12.0)
        out.append(tl.contact_sheet(NAME, geo, rgba, glow, anims, POSES, frame=(30, 30), scale=7.0))
    return out


def main():
    for p in build("--preview" in sys.argv):
        print("preview", p)


if __name__ == "__main__":
    main()
