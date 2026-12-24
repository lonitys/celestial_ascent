"""Crystal Warden: the Astral Seraph's minion, a floating crystal of the seraph's own star-glass.

A tall faceted crystal (pearl-white glass over an astral-blue heart, glowing white-gold ridges) held at its waist by a
gold setting, a small faceless radiant mask like its mistress's floating in front of it, a golden halo ring round its
waist and three shards drifting about it. Same palettes, materials and texel density as the seraph (astral_seraph.py:
IVORY, GOLD, ASTRAL, PEARL, RADIANT; its gold, pearl and halo shading), so it reads as a piece of her choir.

It floats a hand over the ground (BossMinion: ground paths, no fall damage); its move loop is "fly".

Run: python crystal_warden.py [--preview]
"""
import math
import os
import sys

import numpy as np

import bosslib as tl
import bossfx as fx
import geo_preview as gp
import astral_seraph as aser
from bosslib import env, shake, ease, hash3, fbm
from animkit.clip import Clip
from rig import TAU

NAME = "crystal_warden"
HITBOX = (0.8, 1.4)
WAIST = 13.0          # height of the crystal's waist (the gold setting) over the ground, in model units
SHARDS = [            # (bone, angle round the waist in degrees, height, radius, lean outward in degrees, length, width)
    ("shard_0", 30, 16.5, 7.5, 22, 5, 2.4),
    ("shard_1", 150, 10.5, 8.0, 30, 4, 2.0),
    ("shard_2", 270, 14.0, 7.8, 26, 5, 2.2),
]

# =============================================================================== geometry


def build_model():
    m = tl.Model(NAME)
    m.bone("body", "root", (0, WAIST, 0))
    # the gold setting round the waist: a diamond band with four claws reaching up and down the crystal (its own bone:
    # it falls away when the warden shatters)
    setting = m.bone("setting", "body", (0, WAIST, 0))
    setting.box((0, WAIST, 0), (7, 2, 7), "gold", rot=[0, 45, 0])
    for k in range(4):
        a = math.radians(45 + 90 * k)
        x, z = 3.9 * math.sin(a), 3.9 * math.cos(a)
        setting.box((x, WAIST + 2.2, z), (1, 3, 1), "gold", rot=[0, 45, 0])
        setting.box((x, WAIST - 2.2, z), (1, 3, 1), "gold", rot=[0, 45, 0])

    # the crystal, in two halves (they part when it shatters), turned 45 degrees: a diamond seen from the front
    top = m.bone("crystal_top", "body", (0, WAIST, 0))
    top.spike((0, WAIST + 0.5, 0), (0, 1, 0), 11, 6, "crystal", segs=[0.5, 0.3, 0.2], spin=45)
    bottom = m.bone("crystal_bottom", "body", (0, WAIST, 0))
    bottom.spike((0, WAIST - 0.5, 0), (0, -1, 0), 8, 6, "crystal", segs=[0.55, 0.45], spin=45)

    # the mask: a small faceless radiant oval under a gold brow, floating in front of the crystal; it looks (the head)
    head = m.bone("head", "body", (0, WAIST + 1.5, -4.5))
    head.box((0, WAIST + 1.6, -5.4), (4, 5, 1), "mask")
    head.box((0, WAIST + 4.4, -5.2), (5, 1, 2), "gold")

    # a golden halo behind the crystal's upper half, as the seraph wears hers behind her head
    halo = m.bone("halo", "body", (0, WAIST + 5.5, 3.8))
    halo.plane((0, WAIST + 5.5, 3.8), 16, 16, "halo")

    # three shards drifting round it, each a small crystal leaning out
    orbit = m.bone("orbit", "body", (0, WAIST, 0))
    for nm, ang, y, r, lean, L, w in SHARDS:
        a = math.radians(ang)
        out = np.array([math.sin(a), 0.0, math.cos(a)])
        base = np.array([out[0] * r, y - 1.5, out[2] * r])
        d = out * math.sin(math.radians(lean)) + np.array([0, math.cos(math.radians(lean)), 0])
        b = m.bone(nm, "orbit", tuple(base))
        b.spike(tuple(base), tuple(d), L, w, "shard", segs=[0.6, 0.4], spin=45)
        b.spike(tuple(base + np.array([0, 0.4, 0])), tuple(-d * 0.6 + np.array([0, -0.8, 0])), 2.5, w * 0.8, "shard", segs=[1.0], spin=45)
    return m

# =============================================================================== shaders


def crystal_value(ctx):
    """Faceted glass: each face lit by its world normal (from the upper left front), with a sheen across the face and
    paler toward the tip of a spike."""
    n = ctx.nw
    lit = 0.4 + 0.32 * (-n[0] * 0.55 + n[1] * 0.45 - n[2] * 0.6)
    seg, nseg = ctx.params.get("seg", 0), ctx.params.get("nseg", 1)
    up = 1 - ctx.t if ctx.face not in ("up", "down") else np.full(ctx.N, 0.5)
    u = (seg + up) / max(1, nseg)
    sheen = 0.12 * np.exp(-((ctx.s - 0.3) / 0.22) ** 2) if ctx.face not in ("up", "down") else 0.0
    return lit + 0.14 * u + sheen + (fbm(ctx.pw, 0.35, 2, 3) - 0.5) * 0.06


def shade_crystal(ctx, sparkle=0.012, pale=0.0):
    """The seraph's star-glass: pearl facets where the light falls, astral-blue depth on the shadowed ones, veins of light
    inside, a white-gold glow along the edges of the tip, and a few stars glinting."""
    v = crystal_value(ctx) + pale
    deep = fx.sramp(aser.ASTRAL, 0.35 + 0.6 * v + fx.dither(ctx, 0.04))
    glass = fx.sramp(aser.PEARL, v + fx.dither(ctx, 0.04))
    f = np.clip((v - 0.45) / 0.3, 0, 1)
    rgb = fx.mix(deep, glass, f)
    vein = np.abs(fbm(ctx.pw * np.array([1.0, 0.35, 1.0]), 0.5, 3, 11) - 0.5) < 0.035
    rgb[vein] = fx.mix(rgb[vein], np.array([170.0, 205, 255]), 0.75)
    glow = vein.copy()
    seg, nseg = ctx.params.get("seg", 0), ctx.params.get("nseg", 1)
    if ctx.face not in ("up", "down"):
        edge = (ctx.i == 0) | (ctx.i == ctx.tw - 1)
        if seg == nseg - 1:                                  # the tip: glowing white-gold edges
            rgb[edge] = fx.sramp(aser.RADIANT, np.full(int(edge.sum()), 0.8))
            glow |= edge
        else:
            rgb[edge] = fx.mix(rgb[edge], aser.PEARL[-2], 0.4)
    st = hash3(ctx.i, ctx.j, np.full(ctx.N, ctx.index), 41) < sparkle
    rgb[st] = aser.STAR
    glow |= st
    return rgb, 255, glow


def shade_shard(ctx):
    return shade_crystal(ctx, sparkle=0.03, pale=0.12)


def shade_gold(ctx):
    v = aser.gold_value(ctx) + 0.14
    return fx.sramp(aser.GOLD, v + fx.dither(ctx, 0.05)), 255, False


def shade_mask(ctx):
    """The front: one smooth oval, white-hot in the middle, cooling to gold at the rim, a fine seam and a brow star (the
    seraph's own mask, small). The other faces are pearl."""
    if ctx.face != "north":
        v = aser.pearl_value(ctx) + 0.05
        return aser.pearl_rgb(ctx, v), 255, False
    x = (ctx.s - 0.5) * 2
    y = (0.5 - ctx.t) * 2
    r = np.sqrt((x * 1.0) ** 2 + (y * 0.86) ** 2)
    v = 1.0 - 0.62 * np.clip(r, 0, 1.3) ** 1.6
    seam = (np.abs(x) < 0.12) & (y < 0.2) & (y > -0.75)
    v = np.where(seam, v - 0.18, v)
    rgb = fx.sramp(aser.RADIANT, v + fx.dither(ctx, 0.04))
    star = (np.abs(x) * 3.0 + np.abs(y - 0.55) < 0.32) | (np.abs(x) + np.abs(y - 0.55) * 3.0 < 0.32)
    rgb[star] = np.array([255, 255, 255.0])
    glow = v > 0.55
    cool = ~glow
    rgb[cool] = fx.sramp(aser.GOLD, 0.62 + 0.4 * (v[cool] - 0.3) + fx.dither(ctx, 0.04)[cool])
    return rgb, 255, glow


SHADERS = {
    "crystal": shade_crystal,
    "shard": shade_shard,
    "gold": shade_gold,
    "mask": shade_mask,
    "halo": aser.shade_halo,
}

# =============================================================================== animations
# Rest pose: upright, floating with the crystal's lowest point about 4 units over the ground. The head (the mask) is
# never keyed about x or y (GeckoLib's look turns it); spawn and death may.


def hover(c, L, amp=0.8, n=1, sway=3.0):
    """The float: a bob and a slow sway, whole periods over L; the halo rocks, the shards drift (no spin: the main
    controller blends between loops by lerping the angles)."""
    w = TAU * n / L
    c.f("body", "position", lambda t: (0, amp * math.sin(w * t), 0))
    c.f("body", "rotation", lambda t: (sway * 0.6 * math.sin(w * t + 1.1), 0, sway * math.sin(w * t + 0.4)))
    c.f("halo", "rotation", lambda t: (5 * math.sin(w * t + 2.0), 6 * math.sin(w * t), 4 * math.cos(w * t + 0.7)))
    c.f("orbit", "rotation", lambda t: (0, 24 * math.sin(w * t + 0.3), 0))
    for k, (nm, *_rest) in enumerate(SHARDS):
        c.f(nm, "position", lambda t, k=k: (0, 0.9 * math.sin(w * t * 2 + k * 2.1), 0))
        c.f(nm, "rotation", lambda t, k=k: (6 * math.sin(w * t + k * 1.7), 0, 5 * math.cos(w * t + k)))


def anim_idle():
    L = 3.0
    c = Clip("idle", L, loop=True)
    hover(c, L)
    c.f("crystal_top", "scale", lambda t: (1 + 0.025 * math.sin(TAU * 2 * t / L),) * 3)
    return c


def anim_fly():
    L = 1.6
    c = Clip("fly", L, loop=True)
    hover(c, L, amp=0.5, n=1, sway=2.0)
    c.f("body", "rotation", lambda t: (14, 0, 0))                           # leaning into its glide
    c.f("body", "position", lambda t: (0, 0.4 * math.sin(TAU * 2 * t / L), 0))
    c.f("orbit", "rotation", lambda t: (-12, 0, 0))                        # the shards trail behind
    c.f("halo", "rotation", lambda t: (-8, 0, 0))
    return c


def anim_attack():
    """The ram: it rises and draws back, leaning away, its shards pulled in to the crystal (0..0.32 s), trembles (the
    tell, to 0.37 s), then drives the point of its crystal forward and down (impact 0.45 s, tick 9: the hit), its
    shards flung out round it; it hangs there a moment and floats back. 0.9 s (18 ticks)."""
    c = Clip("attack", 0.9)
    up, tell, hit, hold = 0.32, 0.37, 0.45, 0.6
    c.pos("body", [(0, (0, 0, 0)), (up, (0, 2.6, 3.2), "io"), (tell, (0, 2.8, 3.5), "out"), (hit, (0, -0.8, -5.5), "in3"),
                   (hold, (0, -0.6, -5.0), "lin"), (0.9, (0, 0, 0), "io")])
    c.rot("body", [(0, (0, 0, 0)), (up, (-24, 0, 0), "io"), (tell, (-26, 0, 0), "out"), (hit, (30, 0, 0), "in3"),
                   (hold, (27, 0, 0), "lin"), (0.9, (0, 0, 0), "io")])
    c.f("body", "rotation", lambda t: (shake(t, 24, 2.0) * env(t, up - 0.04, up, tell, tell + 0.02), 0,
                                       shake(t, 19, 1.6, 1) * env(t, up - 0.04, up, tell, tell + 0.02)))
    for k, (nm, ang, y, r, *_rest) in enumerate(SHARDS):
        a = math.radians(ang)
        inward = (-math.sin(a) * r * 0.45, 0, -math.cos(a) * r * 0.45)
        flung = (math.sin(a) * 4.0, 1.5, math.cos(a) * 4.0 - 3.0)
        c.pos(nm, [(0, (0, 0, 0)), (up, inward, "io"), (tell, inward), (hit, flung, "snap"), (hold + 0.05, flung, "lin"),
                   (0.9, (0, 0, 0), "io")])
    c.rot("orbit", [(0, (0, 0, 0)), (up, (0, 40, 0), "io"), (hit, (0, -20, 0), "snap"), (0.9, (0, 0, 0), "io")])
    c.rot("halo", [(0, (0, 0, 0)), (up, (12, 0, 0)), (hit, (-14, 0, 0), "snap"), (0.9, (0, 0, 0), "io")])
    c.scl("crystal_top", [(0, (1, 1, 1)), (up, (0.96, 1.08, 0.96)), (hit, (1.04, 0.95, 1.04), "snap"), (0.9, (1, 1, 1))])
    return c


def anim_spawn():
    """It gathers out of the light: the two halves of the crystal fly together from above and below, the setting and
    its halo grow round them, the shards fly in from round about, the mask appears last; it locks together with a
    shiver at 0.7 s and floats up into its rest pose. 1.0 s (20 ticks): it stands still meanwhile."""
    c = Clip("spawn", 1.0)
    c.scl("body", [(0, (0.3, 0.3, 0.3)), (0.45, (0.9, 0.9, 0.9), "out"), (0.66, (1.05, 1.05, 1.05), "out3"),
                   (0.82, (1, 1, 1), "io")])
    c.pos("body", [(0, (0, -6, 0)), (0.6, (0, 1.2, 0), "out3"), (0.82, (0, 0, 0), "io")])
    c.rot("body", [(0, (0, 60, 0)), (0.66, (0, -8, 0), "out3"), (0.85, (0, 0, 0), "io")])
    c.pos("crystal_top", [(0, (0, 12, 0)), (0.12, (0, 12, 0)), (0.55, (0, 0, 0), "out3")])
    c.pos("crystal_bottom", [(0, (0, -6, 0)), (0.12, (0, -6, 0)), (0.55, (0, 0, 0), "out3")])
    c.rot("crystal_top", [(0, (0, 90, 0)), (0.55, (0, 0, 0), "out3")])
    c.rot("crystal_bottom", [(0, (0, -90, 0)), (0.55, (0, 0, 0), "out3")])
    c.scl("halo", [(0, (0.01, 0.01, 0.01)), (0.3, (0.05, 0.05, 0.05)), (0.62, (1.15, 1.15, 1.15), "out"), (0.8, (1, 1, 1), "io")])
    for k, (nm, ang, *_rest) in enumerate(SHARDS):
        a = math.radians(ang)
        off = (math.sin(a) * 14, 6 + 3 * k, math.cos(a) * 14)
        t0, t1 = 0.15 + 0.05 * k, 0.62 + 0.04 * k
        c.pos(nm, [(0, off), (t0, off), (t1, (0, 0, 0), "out3")])
        c.rot(nm, [(0, (80, 0, 120)), (t0, (80, 0, 120)), (t1, (0, 0, 0), "out3")])
        c.scl(nm, [(0, (0.2, 0.2, 0.2)), (t0, (0.3, 0.3, 0.3)), (t1, (1, 1, 1), "out")])
    c.scl("head", [(0, (0.01, 0.01, 0.01)), (0.5, (0.01, 0.01, 0.01)), (0.72, (1.2, 1.2, 1.2), "out"), (0.86, (1, 1, 1), "io")])
    c.f("body", "rotation", lambda t: (shake(t, 26, 2.2) * env(t, 0.64, 0.68, 0.78, 0.88), 0,
                                       shake(t, 21, 1.8, 2) * env(t, 0.64, 0.68, 0.78, 0.88)))
    return c


# Where each piece flies when it shatters: (bone, velocity x, y, z in units/s, spin deg/s, start delay).
SHATTER = [
    ("crystal_top", (6, 34, 10), (220, 140, 260), 0.0),
    ("crystal_bottom", (-4, -6, 8), (-180, 90, 200), 0.01),
    ("head", (0, 18, -30), (-300, 160, 60), 0.0),
    ("shard_0", (26, 22, -8), (260, 0, 300), 0.02),
    ("shard_1", (-24, 18, 10), (-240, 0, -320), 0.03),
    ("shard_2", (8, 20, 26), (200, 0, -260), 0.025),
    ("halo", (0, -10, 0), (0, 240, 0), 0.0),
    ("setting", (0, -6, 2), (60, 140, 40), 0.015),
]

# The bones this model spins on purpose, as (animation, bone) pairs, which the Euler check spares there
# (bosslib.euler_check, before every export): every piece its death shatters off tumbles as it flies (SHATTER), in that
# clip only.
SPINS = tuple(("death", b) for b, *_ in SHATTER)


def anim_death():
    """It recoils (0..0.14 s), shivers as it cracks, then bursts (0.24 s): the crystal's halves, the mask, the shards and
    the halo fly apart on their own arcs, tumbling and shrinking; all gone by 0.95 s (it is removed at 1.0 s). 1.0 s,
    held."""
    c = Clip("death", 1.0, loop="hold")
    t0 = 0.24
    c.rot("body", [(0, (0, 0, 0)), (0.14, (-18, 0, 6), "out"), (t0, (-12, 0, 8))])
    c.pos("body", [(0, (0, 0, 0)), (0.14, (0, 1.2, 1.0), "out"), (t0, (0, 1.0, 0.8))])
    c.f("body", "rotation", lambda t: (shake(t, 30, 3.0) * env(t, 0.1, 0.13, t0 - 0.02, t0), 0,
                                       shake(t, 27, 2.4, 2) * env(t, 0.1, 0.13, t0 - 0.02, t0)))

    def fly(vel, spin, delay):
        def pos(t):
            u = max(0.0, t - t0 - delay)
            return (vel[0] * u, vel[1] * u - 45 * u * u, vel[2] * u)

        def rot(t):
            u = max(0.0, t - t0 - delay)
            return (spin[0] * u, spin[1] * u, spin[2] * u)
        return pos, rot

    for b, vel, spin, delay in SHATTER:
        pos, rot = fly(vel, spin, delay)
        c.f(b, "position", pos)
        c.f(b, "rotation", rot)
    shrink = lambda t: 1 - ease("in", (t - t0 - 0.12) / 0.55) if t > t0 + 0.12 else 1.0
    for b, _, _, _ in SHATTER:
        c.f(b, "scale", lambda t: (max(0.0, shrink(t)),) * 3)
    c.scl("crystal_top", [(0, (1, 1, 1)), (0.12, (1.06, 1.06, 1.06)), (t0, (1.12, 1.12, 1.12), "in")])
    return c


def clips():
    return [anim_idle(), anim_fly(), anim_attack(), anim_spawn(), anim_death()]


POSES = [
    ("idle", [0.0, 0.75, 1.5, 2.25]),
    ("fly", [0.0, 0.4, 0.8, 1.2]),
    ("attack", [0.2, 0.32, 0.4, 0.45, 0.55, 0.75]),
    ("spawn", [0.05, 0.25, 0.45, 0.6, 0.72, 0.9]),
    ("death", [0.1, 0.22, 0.3, 0.45, 0.65, 0.85]),
]

# =============================================================================== validation


def validate(geo, anims):
    g = geo["minecraft:geometry"][0]
    names = {b["name"] for b in g["bones"]}
    for req in ("root", "body", "head"):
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
    out.append(tl.contact_sheet(NAME, geo, rgba, glow, anims, POSES, frame=(40, 34), scale=6.0))
    return out


def main():
    m = build_model()
    geo, rgba, glow, anims = tl.build(NAME, m, SHADERS, clips(), visible=(1.5, 2, 0.75))
    validate(geo, anims)
    if "--preview" in sys.argv:
        for p in sheets(geo, rgba, glow, anims):
            print("preview", p)


if __name__ == "__main__":
    main()
