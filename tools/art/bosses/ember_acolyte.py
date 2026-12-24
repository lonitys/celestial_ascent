"""Ember Acolyte: the Sun Herald's minion, a small robed fire spirit in its master's colours.

A flared saffron robe of eight hanging panels with the herald's embroidered flame hem (no feet under it), a crimson
sash, an ivory upper robe with a gold collar and a sun-gem brooch, wide ivory bell sleeves with a flame burning in
each instead of a hand, and a deep ivory hood whose opening holds no face but an ember: a dark glowing hollow with two
slanted burning eyes, a flame wisp rising from the hood's crown. The herald's shaders, palettes and texel density
(sun_herald_mats: robe, sleeve, sash, cloth_dark, gold, sun_gem), so it reads as one of the herald's own, at about a
third of its height.

It glides over the ground (BossMinion: ground paths; no steps, no fall damage); its move loop is "walk".

Rig: root -> body (the hips, over the hitbox) -> robe_* (eight panels, swaying); body -> torso -> head (zero rest
rotation; the look turns it) -> crest; torso -> right_arm / left_arm -> right_flame / left_flame.

Run: python ember_acolyte.py [--preview]
"""
import math
import sys

import numpy as np

import bosslib as tl
import bossfx as fx
import sun_herald_mats as sm
from animkit.clip import Clip
from bosslib import env, shake, ease, fbm
from bossfx import dramp, sramp, plane_xy, edge_dist
from rig import TAU

NAME = "ember_acolyte"
HITBOX = (0.7, 1.5)
HIP = 13.0            # the hips (body pivot) over the ground, model units
ROBE_TOP = 15.5       # where the robe panels hang from
ROBE_RX, ROBE_RZ = 3.5, 2.9
# robe panels: (bone, theta deg (0 = front, +90 = the model's left), width, height, flare deg, taper)
ROBE = [
    ("robe_front", 0, 6, 14.5, 10, 0.34),
    ("robe_fl", 45, 5, 15.0, 13, 0.36),
    ("robe_l", 90, 5, 15.0, 14, 0.34),
    ("robe_bl", 135, 5, 15.5, 15, 0.36),
    ("robe_back", 180, 6, 15.5, 15, 0.34),
    ("robe_br", -135, 5, 15.5, 15, 0.36),
    ("robe_r", -90, 5, 15.0, 14, 0.34),
    ("robe_fr", -45, 5, 15.0, 13, 0.36),
]
SIDES = ((-1, "right"), (1, "left"))
HEAD_Y = 22.5         # head pivot (the neck)
FLAME_Y = 11.5        # the flames in the sleeves (their base), relative to the arm's hanging end

# =============================================================================== shaders


def ivory_hood_base(ctx):
    """The herald's ivory hood cloth: soft folds, darker toward the bottom."""
    fo = np.sin(ctx.s * TAU * 1.3 + np.sin((1 - ctx.t) * 3.0 + ctx.index) * 0.8)
    v = 0.72 + 0.11 * fo - 0.07 * (fo < -0.7) - 0.1 * ctx.t + sm.tone(ctx, 0.5) + fx.bevel(ctx, 2.0, 0.06, 0.1)
    return dramp(sm.IVORY, v, ctx, 0.5)


def acolyte_hood(ctx):
    """Its hood: the herald's ivory hood on the sides, back and top; on the front (north) a dark glowing hollow under
    a gold hem where a face would be: embers smouldering low in it and two slanted burning eyes."""
    if ctx.face != "north":
        rgb, glow = sm.hood(ctx)
        return rgb, 255, glow
    rgb = ivory_hood_base(ctx)
    glow = np.zeros(ctx.N, dtype=bool)
    x, y = sm.face_units(ctx)
    e = (x / 2.45) ** 2 + ((y + 0.3) / 3.0) ** 2
    inside = e < 1.0
    rgb[inside] = sramp(sm.CRIMSON, 0.12 + 0.12 * np.clip(1 - e[inside], 0, 1))
    # embers glowing up from the bottom of the hollow
    ember = np.exp(-(x ** 2 / 2.6 + (y + 2.2) ** 2 / 1.3)) + (fbm(ctx.p * 2.0, 0.9, 2, 9) - 0.5) * 0.3
    hot = inside & (ember > 0.32)
    rgb[hot] = sramp(sm.SUN, 0.12 + 0.6 * np.clip(ember[hot], 0, 1))
    glow |= hot & (ember > 0.45)
    # two slanted eyes, burning
    eye = inside & (np.abs(y - 0.45 - 0.35 * (np.abs(x) - 0.5)) < 0.5) & (np.abs(x) > 0.4) & (np.abs(x) < 1.75)
    rgb[eye] = sramp(sm.SUN, 0.6 + 0.16 * (np.abs(x[eye]) < 1.1))
    glow |= eye
    rim = (e >= 1.0) & (e < 1.2)
    rgb[rim] = sramp(sm.GOLD, (0.64 - 0.2 * (e - 1.0) + sm.tone(ctx, 0.3))[rim])
    d = edge_dist(ctx)
    hem = (d <= 1) & (ctx.j > 1)
    rgb[hem] = sramp(sm.GOLD, (0.6 + 0.08 * (d == 0) + sm.tone(ctx, 0.3))[hem])
    return rgb, 255, glow


def flame(ctx):
    """A flame (plane): three licking tongues from a wide base, white-gold at its heart, deep orange at its edges;
    all of it glows. Outside the tongues it is clear."""
    x, y = plane_xy(ctx)
    h = (y + 1) / 2                                           # 0 at the base, 1 at the tip
    wob = 0.12 * np.sin(h * 7.0 + ctx.index * 1.3) + (fbm(ctx.p * 1.6, 0.8, 2, 21) - 0.5) * 0.25
    xs = x + wob * h
    width = (1 - h) ** 0.75 * 0.95
    tongues = 0.22 * np.abs(np.sin(xs * 4.2 + ctx.index)) * h
    alpha = np.abs(xs) < np.clip(width - tongues, 0, 1)
    heat = np.clip(1 - np.abs(xs) / np.maximum(width, 1e-3), 0, 1) * (1 - 0.65 * h)
    rgb = sramp(sm.SUN, 0.28 + 0.7 * heat + fx.dither(ctx, 0.04))
    return rgb, np.where(alpha, 255, 0), alpha.copy()


def robe(ctx):
    """The herald's robe panel at its own size: the hem's flame tongues smaller, the dye graded over its height."""
    ctx.params.setdefault("tongue", 2.2)
    ctx.params.setdefault("depth", 1.6)
    ctx.params.setdefault("top_y", 21.0)
    return sm.robe(ctx)


SHADERS = dict(sm.SHADERS)
SHADERS.update({"acolyte_hood": acolyte_hood, "flame": flame, "acolyte_robe": robe})

# =============================================================================== geometry


def build_model():
    m = tl.Model(NAME)
    body = m.bone("body", "root", (0, HIP, 0))
    body.boxb(0, 11.5, 0.2, 6, 4, 5, "cloth_dark")                                 # hips under the robe
    body.boxb(0, 14.5, 0.2, 7, 2, 6, "sash")                                       # crimson sash
    for nm, th, w, hgt, fl, tp in ROBE:
        st, ct = math.sin(math.radians(th)), math.cos(math.radians(th))
        anchor = (ROBE_RX * st, ROBE_TOP, 0.2 - ROBE_RZ * ct)
        b = m.bone(nm, "body", anchor)
        b.plane_from(anchor, w, hgt, "acolyte_robe", rot=[-fl, -th, 0], taper=tp, top_y=21.0)

    torso = m.bone("torso", "body", (0, 16, 0.2))
    torso.boxb(0, 16, 0.2, 6, 6, 5, "sleeve")                                      # ivory upper robe
    torso.box((0, 21.7, 0.2), (7, 1, 6), "gold_soft")                              # gold collar
    torso.box((0, 19.0, -2.75), (2, 2, 1), "sun_gem", rot=[0, 0, 45])              # sun brooch

    head = m.bone("head", "torso", (0, HEAD_Y, 0.2))
    head.boxb(0, 22, 0.4, 6, 7, 6, "acolyte_hood")                                 # the hood (an ember for a face)
    head.box((0, 29.4, 0.9), (4, 1, 4), "hood", no_ao=True)                        # its rounded crown
    crest = m.bone("crest", "head", (0, 29.5, 1.2))
    crest.plane((0, 32.5, 1.2), 5, 7, "flame")                                     # a flame wisp over the hood
    crest.plane((0, 32.5, 1.2), 5, 7, "flame", rot=[0, 90, 0])

    for s, nm in SIDES:
        arm = m.bone(f"{nm}_arm", "torso", (3.6 * s, 21, 0.2), rotation=[-8, 0, -10 * s])
        arm.boxb(4.0 * s, 15.5, 0.2, 2, 6, 3, "sleeve")                            # upper sleeve
        arm.boxb(4.2 * s, 12.5, 0.2, 4, 3, 4, "sleeve")                            # bell cuff
        arm.box((4.2 * s, 15.4, 0.2), (3, 1, 3), "gold_soft")                      # gold band
        fl = m.bone(f"{nm}_flame", f"{nm}_arm", (4.2 * s, FLAME_Y + 1.0, 0.2))
        fl.plane((4.2 * s, FLAME_Y, 0.2), 5, 6, "flame")                            # a flame for a hand, licking up
        fl.plane((4.2 * s, FLAME_Y, 0.2), 5, 6, "flame", rot=[0, 90, 0])           # round the cuff
    return m


# =============================================================================== animations
# The head is never keyed about x or y outside spawn and death (GeckoLib's look turns it): its motion comes from the
# torso. Its flames flicker in every clip (scale), its robe sways.


def flicker(c, k=1.0, period=None):
    """The flames in its sleeves and over its hood flicker (scale), never in step."""
    L = c.length if period is None else period
    for b, ph in (("right_flame", 0.0), ("left_flame", 1.7), ("crest", 3.1)):
        c.f(b, "scale", lambda t, ph=ph: (1 + 0.08 * k * math.sin(TAU * 3 * t / L + ph),
                                          1 + 0.16 * k * math.sin(TAU * 4 * t / L + ph * 1.3) + 0.06 * k * math.sin(TAU * 7 * t / L + ph),
                                          1 + 0.08 * k * math.sin(TAU * 3 * t / L + ph + 1)))


def sway(c, period, amp=4.0, trail=0.0):
    """The robe panels sway one after another round it; {trail}: all of them blown back (a glide)."""
    for k, (b, th, *_rest) in enumerate(ROBE):
        ct, st = math.cos(math.radians(th)), math.sin(math.radians(th))
        c.f(b, "rotation", lambda t, k=k, ct=ct, st=st: (amp * math.sin(TAU * t / period - k * 0.8) - trail * ct,
                                                         0, trail * 0.3 * st))


def anim_idle():
    L = 2.0
    c = Clip("idle", L, loop=True)
    w = lambda t, hh=1, o=0.0: math.sin(TAU * hh * t / L + o)
    c.f("root", "position", lambda t: (0, 0.5 * w(t), 0))
    c.f("torso", "rotation", lambda t: (1.5 * w(t, 1, 0.6), 0, 0))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: (3 * w(t, 1, 0.4 + s), 0, -2 * s * w(t, 1, 1.0)))
    sway(c, L, 3.0)
    flicker(c)
    return c


def anim_walk():
    L = 1.0
    c = Clip("walk", L, loop=True)
    w = lambda t, hh=1, o=0.0: math.sin(TAU * hh * t / L + o)
    c.f("root", "position", lambda t: (0, 0.35 * w(t, 2), 0))
    c.f("body", "rotation", lambda t: (8, 0, 1.5 * w(t)))                       # gliding, leaning into it
    c.f("torso", "rotation", lambda t: (4 + 1.5 * w(t, 2, 0.5), 2 * w(t), 0))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: (14 * s * w(t) + 10, 0, -4 * s))   # sleeves swinging, a little back
    sway(c, L, 3.0, trail=10.0)
    flicker(c, 1.2)
    return c


def anim_attack():
    """The searing touch: it draws its right sleeve back and up, its flame swelling (0..0.34 s), trembles (the tell,
    to 0.38 s), then lunges and thrusts the flame forward and down on 0.45 s (tick 9: the hit), the flame flaring to
    twice its size; holds a moment and draws back. 0.9 s (18 ticks)."""
    c = Clip("attack", 0.9)
    back, tell, hit, hold = 0.34, 0.38, 0.45, 0.6
    c.rot("body", [(0, (0, 0, 0)), (back, (-6, 12, 0), "io"), (tell, (-6, 12, 0)), (hit, (14, -10, 0), "in3"),
                   (hold, (12, -8, 0), "lin"), (0.9, (0, 0, 0), "io")])
    c.pos("body", [(0, (0, 0, 0)), (back, (0, 0.5, 1.5), "io"), (hit, (0, -0.3, -3.0), "in3"), (hold, (0, -0.2, -2.6)),
                   (0.9, (0, 0, 0), "io")])
    c.rot("torso", [(0, (0, 0, 0)), (back, (-8, 14, 0), "io"), (tell, (-8, 14, 0)), (hit, (10, -12, 0), "in3"),
                    (hold, (8, -10, 0), "lin"), (0.9, (0, 0, 0), "io")])
    c.f("torso", "position", lambda t: (shake(t, 24, 0.25) * env(t, back - 0.04, back, tell, tell + 0.02), 0, 0))
    c.rot("right_arm", [(0, (0, 0, 0)), (back, (-130, 0, -20), "io"), (tell, (-134, 0, -22)), (hit, (-78, 0, 6), "in3"),
                        (hold, (-74, 0, 4), "lin"), (0.9, (0, 0, 0), "io")])
    c.rot("left_arm", [(0, (0, 0, 0)), (back, (20, 0, 12), "io"), (hit, (34, 0, 18), "in3"), (0.9, (0, 0, 0), "io")])
    c.scl("right_flame", [(0, (1, 1, 1)), (back, (1.3, 1.4, 1.3), "io"), (tell, (1.35, 1.5, 1.35)),
                          (hit, (2.0, 2.1, 2.0), "snap"), (hold, (1.6, 1.7, 1.6)), (0.9, (1, 1, 1), "io")])
    c.scl("crest", [(0, (1, 1, 1)), (hit, (1.3, 1.5, 1.3), "snap"), (0.9, (1, 1, 1), "io")])
    sway(c, 0.9, 3.0)
    return c


def anim_spawn():
    """It kindles out of the ground: a spark that swells into a whirl of flame, the robe unfolding round it as it
    rises and spins, the hood lifting last with its eyes kindling; it settles by 0.9 s. 1.0 s (20 ticks): it stands
    still meanwhile."""
    c = Clip("spawn", 1.0)
    c.scl("root", [(0, (0.1, 0.1, 0.1)), (0.35, (0.55, 0.75, 0.55), "out"), (0.65, (1.06, 1.06, 1.06), "out3"),
                   (0.85, (1, 1, 1), "io")])
    c.pos("root", [(0, (0, -6, 0)), (0.55, (0, 1.0, 0), "out3"), (0.85, (0, 0, 0), "io")])
    c.rot("body", [(0, (0, 360, 0)), (0.65, (0, -12, 0), "out3"), (0.88, (0, 0, 0), "io")])
    for k, (b, th, *_rest) in enumerate(ROBE):
        t0 = 0.25 + 0.03 * k
        c.rot(b, [(0, (-60, 0, 0)), (t0, (-55, 0, 0)), (min(0.85, t0 + 0.35), (4, 0, 0), "out3"), (0.95, (0, 0, 0), "io")])
    c.rot("head", [(0, (34, 0, 0)), (0.5, (30, 0, 0)), (0.72, (-10, 0, 0), "out"), (0.9, (0, 0, 0), "io")])
    for s, nm in SIDES:
        c.rot(f"{nm}_arm", [(0, (0, 0, -40 * s)), (0.45, (-20, 0, -50 * s), "out"), (0.8, (0, 0, 0), "io")])
    for b in ("right_flame", "left_flame", "crest"):
        c.scl(b, [(0, (0.2, 0.2, 0.2)), (0.5, (0.4, 0.4, 0.4)), (0.72, (1.4, 1.5, 1.4), "out"), (0.9, (1, 1, 1), "io")])
    return c


def anim_death():
    """It recoils, its flames flaring (0..0.15 s), shudders as the fire in it gutters (to 0.4 s), then burns out: the
    robe sinks in on itself to the ground while the hood bows and its flames die away, all gone by 0.95 s (it is
    removed at 1.0 s). 1.0 s, held."""
    c = Clip("death", 1.0, loop="hold")
    c.rot("body", [(0, (0, 0, 0)), (0.15, (-16, 0, 6), "out"), (0.4, (-10, 0, -4)), (0.95, (10, 30, 0), "in")])
    c.rot("head", [(0, (0, 0, 0)), (0.15, (-24, 0, 0), "out"), (0.4, (-12, 10, 0)), (0.8, (40, 0, 0), "in")])
    c.f("torso", "rotation", lambda t: (shake(t, 16, 6.0) * env(t, 0.1, 0.18, 0.36, 0.45), 0, 0))
    for s, nm in SIDES:
        c.rot(f"{nm}_arm", [(0, (0, 0, 0)), (0.15, (-40, 0, -30 * s), "out"), (0.45, (-20, 0, -20 * s)), (0.9, (10, 0, 10 * s), "in")])
    for b in ("right_flame", "left_flame", "crest"):
        c.scl(b, [(0, (1, 1, 1)), (0.15, (1.8, 2.0, 1.8), "out"), (0.4, (0.9, 0.8, 0.9)), (0.75, (0, 0, 0), "in")])
    shrink = lambda t: max(0.0, 1 - ease("in", (t - 0.42) / 0.53))
    c.f("root", "scale", lambda t: (0.6 + 0.4 * shrink(t), shrink(t), 0.6 + 0.4 * shrink(t)))
    c.f("root", "position", lambda t: (0, -1.5 * ease("in", (t - 0.42) / 0.53), 0))
    for k, (b, th, *_rest) in enumerate(ROBE):
        c.f(b, "rotation", lambda t, k=k: (-30 * ease("io", (t - 0.45) / 0.4) + shake(t, 12 + k, 5.0, k) * env(t, 0.1, 0.2, 0.36, 0.45), 0, 0))
    return c


# The bones this model spins on purpose, as (animation, bone) pairs, which the Euler check spares there
# (bosslib.euler_check, before every export): none.
SPINS = ()


def clips():
    return [anim_idle(), anim_walk(), anim_attack(), anim_spawn(), anim_death()]


POSES = [
    ("idle", [0.0, 0.5, 1.0, 1.5]),
    ("walk", [0.0, 0.25, 0.5, 0.75]),
    ("attack", [0.2, 0.34, 0.4, 0.45, 0.55, 0.75]),
    ("spawn", [0.05, 0.25, 0.45, 0.6, 0.72, 0.9]),
    ("death", [0.1, 0.25, 0.4, 0.55, 0.7, 0.85]),
]

# =============================================================================== validation


def validate(geo, anims):
    g = geo["minecraft:geometry"][0]
    names = {b["name"] for b in g["bones"]}
    for req in ("root", "body", "torso", "head", "right_flame", "left_flame", "crest"):
        assert req in names, req
    head = [b for b in g["bones"] if b["name"] == "head"][0]
    assert not any(head.get("rotation", [0, 0, 0])), "head must have zero rest rotation"
    want = {"idle": True, "walk": True, "attack": False, "spawn": False, "death": "hold_on_last_frame"}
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
    out.append(tl.contact_sheet(NAME, geo, rgba, glow, anims, POSES, frame=(40, 46), scale=5.5))
    return out


def main():
    m = build_model()
    geo, rgba, glow, anims = tl.build(NAME, m, SHADERS, clips(), visible=(1.5, 2.2, 0.5))
    validate(geo, anims)
    if "--preview" in sys.argv:
        for p in sheets(geo, rgba, glow, anims):
            print("preview", p)


if __name__ == "__main__":
    main()
