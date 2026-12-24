"""Starling: the Nebula Leviathan's minion, a small star serpent of its parent's own nebula scales.

A horned head with icy eyes, a glowing magenta maw and two fangs, small fan frills; a short body with a starlit dorsal
sail and two pectoral fins; three tapering segments and a forked tail fluke. The leviathan's shaders, palettes and
texel density (nebula_leviathan_mats: scales, head plates, belly, maw, eye, horn, teeth, membranes), so it reads as a
hatchling of the leviathan, at about a tenth of its length.

It swims through the air a hand over the ground (BossMinion: ground paths, no fall damage); its move loop is "fly".

Rig: root -> body (over the hitbox) -> head -> jaw; body -> seg1 -> seg2 -> seg3 -> tail -> fan; body -> fin_*,
head -> frill_*. The rest pose is straight; the clips add a travelling wave down the chain.

Run: python starling.py [--preview]
"""
import math
import sys

import numpy as np

import bosslib as tl
import bossfx as fx
import nebula_leviathan_mats as nm
from animkit.clip import Clip
from bosslib import env, shake, ease
from rig import TAU

NAME = "starling"
HITBOX = (0.9, 0.7)
YC = 6.0          # body centre line height (units): the belly about a quarter block over the ground
# (bone, z of its pivot, length, width, height, ridge?) along +z (the tail end); the head points to -z
SEGS = [
    ("seg1", 6, 5, 5, 4, True),
    ("seg2", 11, 5, 4, 3, True),
    ("seg3", 16, 5, 3, 3, False),
    ("tail", 21, 4, 2, 2, False),
]
CHAIN = ["body"] + [s[0] for s in SEGS]
SIDES = ((-1, "right"), (1, "left"))


def frame(A, B):
    """Rotation taking plane-local +X to A and plane-local -Y (texture down) to B (as the leviathan's)."""
    A = tl.unit(A)
    B = np.asarray(B, dtype=float)
    B = tl.unit(B - A * float(A @ B))
    ex, ey = A, -B
    return np.column_stack([ex, ey, np.cross(ex, ey)])


def segment(b, z0, L, W, H, ridge, ov=1.5):
    """One body segment along +z from its pivot at z0; the core reaches ov back inside the (larger) one before it."""
    zc = z0 + (L + 0.5 - ov) / 2
    b.box((0, YC, zc), (W, H, L + 0.5 + ov), "scales", P=max(1.2, W * 0.34))
    if ridge:
        b.box((0, YC + H / 2 + 0.2, z0 + L / 2), (max(1, int(round(W * 0.4))), 1, L), "ridge", P=1.2)
    b.box((0, YC - H / 2 - 0.3, z0 + L / 2 + 0.25), (max(1, int(round(W * 0.6))), 1, L), "belly", Pb=1.0)


def build_model():
    m = tl.Model(NAME)
    # ---------------------------------------------------------------- body
    body = m.bone("body", "root", (0, YC, 0))
    body.box((0, YC, 2.5), (6, 5, 9), "scales", P=1.8)
    body.box((0, YC + 2.7, 2.5), (2, 1, 8), "ridge", P=1.3)
    body.box((0, YC - 2.8, 2.5), (4, 1, 8), "belly", Pb=1.0)
    body.plane_from((0, YC + 3.2, -1.5), 8, 5, "fin", rot=[0, -90, 0], anchor_st=(0, 1), kind="dorsal",
                    h0=3, h1=5, sp=1.8, xoff=-1.5)
    for s, nm_ in SIDES:
        fb = m.bone(f"fin_{nm_}", "body", (3.0 * s, YC - 1.5, 0))
        fb.plane_from((3.0 * s, YC - 1.5, 0), 9, 6, "fin", rot=frame((1.0 * s, -0.2, 0.35), (-0.1 * s, -0.12, 1)),
                      anchor_st=(0, 0), kind="pectoral", figure=False)

    # ---------------------------------------------------------------- head (zero rest rotation)
    head = m.bone("head", "body", (0, YC + 0.5, -2))
    mz = (-11.5, -2)
    head.box((0, YC + 1.2, -4.5), (6, 4, 5), "head", palate=True, maw_z=mz)           # cranium
    head.box((0, YC + 0.7, -8.5), (4, 3, 4), "head", palate=True, maw_z=mz)           # snout
    head.box((0, YC + 2.2, -8.0), (2, 1, 4), "head", rot=[10, 0, 0])                    # nasal ridge
    head.box((0, YC - 0.6, -2.6), (3, 2, 1), "maw_deep")                                # glowing throat
    head.plane((0, YC - 1.4, -10.55), 4, 2, "teeth", down=True, fangs=[0.8, 3.2], only_fangs=True, fang_w=0.8)
    for s, nm_ in SIDES:
        head.box((3.1 * s, YC + 1.6, -6.0), (1, 2, 3), "eye", rot=[0, 26 * s, 0], side=s)
        head.curve_spike((2.0 * s, YC + 3.0, -3.5), [(0.25 * s, 0.8, 0.55), (0.3 * s, 0.3, 1.0)], [3, 3], [2, 1],
                         "horn")
        fr = m.bone(f"frill_{nm_}", "head", (3.2 * s, YC + 0.8, -2.8))
        fr.plane_from((3.2 * s, YC + 0.8, -2.8), 6, 9, "fin", rot=frame((0.9 * s, 0.12, 0.42), (0, -1, 0.15)),
                      anchor_st=(0, 0.5), kind="frill")
    jaw = m.bone("jaw", "head", (0, YC - 0.8, -3))
    jaw.box((0, YC - 1.5, -6.5), (4, 1, 8), "jaw", tongue_z=(-10.5, -2.5))
    jaw.plane((0, YC - 0.5, -10.45), 3, 1, "teeth", down=False, fangs=[0.5, 2.5], tw=0.8)

    # ---------------------------------------------------------------- tail chain
    parent = "body"
    for name, z0, L, W, H, ridge in SEGS:
        b = m.bone(name, parent, (0, YC, z0))
        segment(b, z0, L, W, H, ridge)
        parent = name
    fan = m.bone("fan", "tail", (0, YC, 24.5))
    fan.plane_from((0, YC, 24), 10, 15, "fin", rot=frame((0, 0, 1), (1, 0, 0)), anchor_st=(0, 0.5), kind="fluke")
    fan.plane_from((0, YC + 0.4, 23.5), 6, 10, "fin", rot=frame((0, 0.25, 1), (0, -1, 0.25)), anchor_st=(0, 0.5),
                   kind="fan")
    return m


# =============================================================================== animations
# The head is never keyed about x or y outside spawn and death (GeckoLib's look turns it): its motion comes from the
# body and the jaw.


def wave(c, period, yaw=(2.0, 16.0), pitch=1.5, amp=None, phase=0.0):
    """A travelling wave down the chain (yaw growing toward the tail, a little pitch), whole periods over the clip."""
    amp = amp or (lambda t: 1.0)
    n = len(CHAIN)
    for k, b in enumerate(CHAIN):
        a = yaw[0] + (yaw[1] - yaw[0]) * k / (n - 1)
        c.f(b, "rotation", lambda t, k=k, a=a: (pitch * math.sin(TAU * t / period - k * 0.9 + 1.2) * amp(t),
                                               a * math.sin(TAU * t / period - k * 1.1 + phase) * amp(t), 0))
    c.f("fan", "rotation", lambda t: (0, 10 * math.sin(TAU * t / period - n * 1.1 + phase) * amp(t), 0))


def flutter(c, period, k=1.0, fins=10.0, frill=6.0, jaw=(2.0, 2.0), hover=0.6):
    """The secondary motion: a bob, the fins and frills fluttering, the jaw breathing."""
    w = lambda t, h=1, o=0.0: math.sin(TAU * h * t / period + o)
    c.f("root", "position", lambda t: (0, hover * w(t) * k, 0))
    c.f("jaw", "rotation", lambda t: (jaw[0] + jaw[1] * w(t, 1, 0.3) * k, 0, 0))
    for s, nm_ in SIDES:
        c.f(f"fin_{nm_}", "rotation", lambda t, s=s: (3 * w(t, 2, 0.4) * k, -s * (fins * 0.6 + 4 * w(t, 2, 1.0) * k),
                                                     -s * fins * w(t, 2) * k))
        c.f(f"frill_{nm_}", "rotation", lambda t, s=s: (0, -s * frill * w(t, 2, 0.4) * k, -s * 2 * w(t, 2, 1.2) * k))


def anim_idle():
    L = 2.0
    c = Clip("idle", L, loop=True)
    wave(c, L)
    flutter(c, L)
    return c


def anim_fly():
    L = 1.0
    c = Clip("fly", L, loop=True)
    wave(c, L, yaw=(4.0, 26.0), pitch=3.0)
    flutter(c, L, fins=16, frill=4, jaw=(3.0, 1.5), hover=0.35)
    c.f("body", "rotation", lambda t: (8, 0, 0))                     # nosing forward into its swim
    for s, nm_ in SIDES:                                             # fins swept back
        c.f(f"fin_{nm_}", "rotation", lambda t, s=s: (0, -s * 18, 0))
    return c


def anim_attack():
    """The bite: it draws its head back and coils its body into an S, the jaw opening (0..0.34 s), trembles (the tell,
    to 0.38 s), then darts forward and down, snapping the jaw shut on 0.45 s (tick 9: the hit), its body flung
    straight behind; it hangs a moment and swims back. 0.9 s (18 ticks)."""
    c = Clip("attack", 0.9)
    back, tell, hit, hold = 0.34, 0.38, 0.45, 0.6
    c.pos("body", [(0, (0, 0, 0)), (back, (0, 1.5, 4.0), "io"), (tell, (0, 1.6, 4.2)), (hit, (0, -0.6, -6.0), "in3"),
                   (hold, (0, -0.5, -5.5), "lin"), (0.9, (0, 0, 0), "io")])
    c.rot("body", [(0, (0, 0, 0)), (back, (-24, 0, 0), "io"), (tell, (-26, 0, 0)), (hit, (16, 0, 0), "in3"),
                   (hold, (13, 0, 0), "lin"), (0.9, (0, 0, 0), "io")])
    c.pos("root", [(0, (0, 0, 0)), (back, (0, 2.0, 0), "io"), (hit, (0, 0.5, 0), "in3"), (0.9, (0, 0, 0), "io")])
    c.f("body", "rotation", lambda t: (shake(t, 26, 2.0) * env(t, back - 0.04, back, tell, tell + 0.02), 0, 0))
    # the S of the coil; seg1 pitches against the body's rear (and its dart) so the tail stays level behind it
    coil = [(-28, 20, "seg1"), (36, 6, "seg2"), (-30, 0, "seg3"), (20, 0, "tail")]
    for yaw, pitch, b in coil:
        c.rot(b, [(0, (0, 0, 0)), (back, (pitch, yaw, 0), "io"), (tell, (pitch, yaw, 0)),
                  (hit, (-pitch * 0.6, -yaw * 0.15, 0), "in3"), (hold, (-pitch * 0.5, 0, 0), "lin"), (0.9, (0, 0, 0), "io")])
    c.rot("jaw", [(0, (2, 0, 0)), (back, (34, 0, 0), "io"), (tell, (36, 0, 0)), (hit, (0, 0, 0), "snap"),
                  (hold, (4, 0, 0)), (0.9, (2, 0, 0), "io")])
    for s, nm_ in SIDES:
        c.rot(f"frill_{nm_}", [(0, (0, 0, 0)), (back, (0, -s * 26, -s * 8), "io"), (hit, (0, s * 18, s * 6), "snap"),
                               (0.9, (0, 0, 0), "io")])
        c.rot(f"fin_{nm_}", [(0, (0, 0, 0)), (back, (0, -s * 4, -s * 22), "io"), (hit, (0, -s * 30, s * 10), "snap"),
                             (0.9, (0, 0, 0), "io")])
    c.rot("fan", [(0, (0, 0, 0)), (back, (0, -20, 0)), (hit, (0, 24, 0), "snap"), (0.9, (0, 0, 0), "io")])
    return c


def anim_spawn():
    """It gathers out of the nebula: a small curled knot spinning up out of the ground grows and unfurls, the segments
    uncurling one after another from the body to the tail, the head lifting last with its jaw opening in a hiss; it
    settles into its swim by 0.9 s. 1.0 s (20 ticks): it stands still meanwhile."""
    c = Clip("spawn", 1.0)
    c.scl("root", [(0, (0.15, 0.15, 0.15)), (0.4, (0.7, 0.7, 0.7), "out"), (0.7, (1.06, 1.06, 1.06), "out3"),
                   (0.88, (1, 1, 1), "io")])
    c.pos("root", [(0, (0, -5, 0)), (0.55, (0, 1.0, 0), "out3"), (0.85, (0, 0, 0), "io")])
    c.rot("body", [(0, (0, 300, 0)), (0.62, (0, -10, 0), "out3"), (0.85, (0, 0, 0), "io")])
    for k, (b, *_rest) in enumerate(SEGS):
        t0, t1 = 0.2 + 0.08 * k, 0.55 + 0.08 * k
        c.rot(b, [(0, (0, 62, 0)), (t0, (0, 60, 0)), (t1, (0, -6, 0), "out3"), (min(0.95, t1 + 0.18), (0, 0, 0), "io")])
    c.rot("head", [(0, (24, 0, 0)), (0.5, (20, 0, 0)), (0.72, (-14, 0, 0), "out"), (0.9, (0, 0, 0), "io")])
    c.rot("jaw", [(0, (0, 0, 0)), (0.55, (0, 0, 0)), (0.7, (34, 0, 0), "out"), (0.9, (2, 0, 0), "io")])
    for s, nm_ in SIDES:
        c.scl(f"frill_{nm_}", [(0, (0.2, 0.2, 0.2)), (0.5, (0.3, 0.3, 0.3)), (0.72, (1.2, 1.2, 1.2), "out"),
                               (0.88, (1, 1, 1), "io")])
    return c


def anim_death():
    """It recoils with its jaw gaping (0..0.16 s), writhes, its segments thrashing (to 0.4 s), then curls up and fades
    into the nebula it came from: it shrinks and spins away from the tail inward, all gone by 0.95 s (it is removed at
    1.0 s). 1.0 s, held."""
    c = Clip("death", 1.0, loop="hold")
    c.rot("body", [(0, (0, 0, 0)), (0.16, (-30, 0, 10), "out"), (0.4, (-20, 0, -8)), (0.95, (10, 160, 20), "in")])
    c.pos("root", [(0, (0, 0, 0)), (0.16, (0, 1.5, 1.0), "out"), (0.4, (0, 1.0, 0.5)), (0.95, (0, -2.5, 0), "in")])
    c.rot("head", [(0, (0, 0, 0)), (0.16, (-26, 0, 0), "out"), (0.4, (-10, 12, 0)), (0.95, (20, 0, 0), "in")])
    c.rot("jaw", [(0, (2, 0, 0)), (0.12, (44, 0, 0), "snap"), (0.4, (30, 0, 0)), (0.95, (10, 0, 0))])
    for k, (b, *_rest) in enumerate(SEGS):
        c.f(b, "rotation", lambda t, k=k: (0, shake(t, 14 + 3 * k, 22.0, k) * env(t, 0.1, 0.18, 0.36, 0.45)
                                              + 50 * ease("io", (t - 0.4) / 0.4) * (1 if k % 2 == 0 else -0.6), 0))
    c.f("seg1", "rotation", lambda t: (24 * env(t, 0.0, 0.16, 0.4, 0.7), 0, 0))   # the tail stays up as it rears
    shrink = lambda t, d: max(0.0, 1 - ease("in", (t - 0.42 - d) / 0.5))
    c.f("root", "scale", lambda t: (shrink(t, 0.03),) * 3)
    for k, (b, *_rest) in enumerate(reversed(SEGS)):
        c.f(b, "scale", lambda t, k=k: (shrink(t, -0.06 + 0.02 * k) ** 0.5,) * 3)
    return c


# The bones this model spins on purpose, as (animation, bone) pairs, which the Euler check spares there
# (bosslib.euler_check, before every export): none.
SPINS = ()


def clips():
    return [anim_idle(), anim_fly(), anim_attack(), anim_spawn(), anim_death()]


POSES = [
    ("idle", [0.0, 0.5, 1.0, 1.5]),
    ("fly", [0.0, 0.25, 0.5, 0.75]),
    ("attack", [0.2, 0.34, 0.4, 0.45, 0.55, 0.75]),
    ("spawn", [0.05, 0.25, 0.45, 0.6, 0.72, 0.9]),
    ("death", [0.1, 0.25, 0.4, 0.55, 0.7, 0.85]),
]

# =============================================================================== validation


def validate(geo, anims):
    g = geo["minecraft:geometry"][0]
    names = {b["name"] for b in g["bones"]}
    for req in ("root", "body", "head", "jaw", "fan"):
        assert req in names, req
    head = [b for b in g["bones"] if b["name"] == "head"][0]
    assert not any(head.get("rotation", [0, 0, 0])), "head must have zero rest rotation"
    want = {"idle": True, "fly": True, "attack": False, "spawn": False, "death": "hold_on_last_frame"}
    for an, lp in want.items():
        assert an in anims["animations"], an
        assert anims["animations"][an]["loop"] == lp, (an, anims["animations"][an]["loop"])
    ncubes = sum(len(b.get("cubes", [])) for b in g["bones"])
    assert 20 <= ncubes <= 70, ncubes
    print(f"validate ok: {len(names)} bones, {ncubes} cubes")


def sheets(geo, rgba, glow, anims):
    """The rest views, a strip per clip from the front three-quarter and from the side, and the key-frame sheet."""
    out = [fx.preview_rest(NAME, geo, rgba, glow, HITBOX)]
    for an, times in POSES:
        out.append(fx.preview_strip(NAME, geo, rgba, glow, anims, an, times, HITBOX))
        out.append(fx.preview_strip(NAME, geo, rgba, glow, anims, an, times, HITBOX, yaw=90, pitch=-6, tag="_side"))
    out.append(tl.contact_sheet(NAME, geo, rgba, glow, anims, POSES, frame=(46, 26), scale=6.0))
    return out


def main():
    m = build_model()
    geo, rgba, glow, anims = tl.build(NAME, m, nm.SHADERS, clips(), visible=(2.5, 1.5, 0.5))
    validate(geo, anims)
    if "--preview" in sys.argv:
        for p in sheets(geo, rgba, glow, anims):
            print("preview", p)


if __name__ == "__main__":
    main()
