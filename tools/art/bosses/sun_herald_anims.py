"""Sun Herald animation set (boss overhaul 2.0), authored to the gameplay timings of stars/SunHerald.java, read from its
timings file (tools/art/timings/sun_herald.json; docs/bosses2/FROST-PILOT-NOTES.md, "Animations", explains the workflow;
the Frost Titan's titans/frost_titan_anims.py is the worked example).

A walker whose legs hang from "body" under a long robe, a staff in its right hand, a halo that spins behind its head (and
an eclipse moon parked behind it). Its loops stand ("idle", "idle_p2", "idle_p3") and walk ("walk", "walk_p2", "walk_p3").

Attack keys are written in server ticks (``K``/``T``: tick 0 = the attack's first tick, impact = windup ticks), as the
timing table reads; ``attack_clip`` (animkit.attacks, the shared timing contract) checks those windows against Java's
and bakes the clip ``lead`` ticks earlier (animkit.clip.Retime), since GeckoLib shows an attack clip that late, so on
screen every impact lands on the server's impact tick.

**A posture per stage.** The flame disc ("halo") and its rays spin in the renderer (``SunHerald.spinningBones``, about
their own z: ``SPINNING``), so no clip keys their rotation, and "main" blends 5 ticks (``animTransition()`` 5) like every
boss's. Each stage has its base pose (``POSE``): stage 1 stands at rest, the staff upright in its right hand; stage 2 is
alert (settled lower on its legs, leaning in, the free hand raised before it); stage 3 fierce (lower still, leaning in
hard, the free hand held out clawing). Every loop starts on its stage's pose (every term of a loop is 0 at its first
frame), the stage changes end on the new one, and the stage-2/3-only attacks fade it out and back in (``stage_base``,
the contract's ``ends``); a stage-1 attack played in stage 3 starts from rest ("attack" blends 4 ticks there, "main" 5
back). The stages also differ in how they move (stage 2: the staff's head swaying, the free hand opening; stage 3:
trembling with heat, the free hand clawing, the robe lifting), in the disc's spin (``SunHerald.spinSpeed``) and in the
parts the renderer grows in (the ring of fire and the sun plates, then the wings of light and the sun crown). The walks
pass through the base pose at their first frame: the passing position (the right foot under its hip, the left swinging
past it at the lowest point of its swing), the body at its highest.

**Legs under the body.** ``BodyLegs`` is animkit.rig's exact two-bone leg IK for legs that hang from "body": whatever the
body does (it drops, leans, turns), each foot stays where it is told (planted and flat by default); the thighs are keyed
relative to the body. ``finish`` applies it to every clip, so a clip only says where the feet go when they move.

Scene clips (their lengths and beats from the timings file too): intro (120 ticks: it kneels in an eclipse, dawn on the
timings' beat, it rises and strikes its staff on the ground, standing on the base pose by tick 40 where the veterans'
40-tick intro cuts it; then it proclaims), phase2/phase3 (70: it bursts open on the beat), death (140, held: it sinks to
its knees on its staff, its moon covers its sun, and it burns out part by part, each part's middle where Java's embers
come from: asserted), stagger (50). They are not retimed: Java times what it does around them to the clip
(CelestialBoss.sceneTickOf).
"""
import math

import numpy as np

import geo_preview as gp
import stage_preview as sp
import bosslib as tl
import sun_herald as sh
from animkit import attacks
from animkit import euler
from animkit import rig as rk
from animkit import timings
from animkit.clip import Clip, Track, ease, env, shake, tk
from animkit.family import Family

NAME = "sun_herald"
FAMILY = Family.of(gp, sp, tl)
# Java's timings (tools/art/timings/sun_herald.json, exported from SunHerald and checked by TimingsTests).
TIMINGS = timings.load(NAME)

TAU = 2 * math.pi
SIDES = ((-1, "right"), (1, "left"))
ROBE = [nm for nm, *_ in sh.ROBE]
_RIG = {}

# animkit.check's bone groups for this model (python tools/art/animkit/check.py sun_herald --stage N). The robe, the mantle
# and the halo are planes (no thickness): left out.
CHECK = {
    "groups": {
        "trunk": ("body", "torso", "neck", "head"),
        "r_arm": ("right_arm", "right_forearm"),
        "l_arm": ("left_arm", "left_forearm"),
        "legs": ("right_leg", "right_shin", "left_leg", "left_shin"),
    },
    "pairs": [("r_arm", "trunk"), ("l_arm", "trunk"), ("r_arm", "l_arm"), ("r_arm", "legs"), ("l_arm", "legs")],
    "feet": {"right": "right_foot", "left": "left_foot"},
}


# The bones this model spins on purpose, as (animation, bone) pairs, which the Euler check spares there
# (bosslib.euler_check, before every export): none. The flame disc and the rays spin in the renderer
# (SunHerald.spinningBones); the staff's twirls are solved and continuous (checked like every bone).
SPINS = ()


def rig():
    if "rig" not in _RIG:
        _RIG["rig"] = rk.Rig(sh.build_model(), gp)
    return _RIG["rig"]


# ------------------------------------------------------------------------------------------------ the base pose

# The base pose of each stage (see the module notes): offsets from the rest pose per (bone, channel). The body's offset
# and lean go to the legs through BodyLegs (the feet stay planted), the robe shortens as the body sinks (``finish``).
# Loops start on it, the stage changes end in it, the stage-2/3-only attacks start and end on it. Stage 1 is the rest
# pose: the intro, the stagger, the death and every stage-1 attack start and end there.
POSE = {
    0: {},
    1: {("body", "position"): (0, -1.0, 0.3), ("body", "rotation"): (2, 0, 0), ("torso", "rotation"): (4, 0, 0),
        ("neck", "rotation"): (-4, 0, 0), ("left_arm", "rotation"): (-12, 0, -8), ("left_forearm", "rotation"): (-18, 0, 0),
        ("right_arm", "rotation"): (-4, 0, 2), ("mantle", "rotation"): (3, 0, 0)},
    2: {("body", "position"): (0, -2.0, 0.6), ("body", "rotation"): (4, 0, 0), ("torso", "rotation"): (8, 0, 0),
        ("neck", "rotation"): (-8, 0, 0), ("left_arm", "rotation"): (-24, 0, -18), ("left_forearm", "rotation"): (-34, 0, 0),
        ("right_arm", "rotation"): (-8, 0, 4), ("mantle", "rotation"): (6, 0, 0), ("mantle_low", "rotation"): (4, 0, 0)},
}

# The parts that spin on their own (SunHerald.spinningBones): no clip keys their rotation.
SPINNING = ("halo", "halo_rays")


def base(c, p, w=None):
    """Adds stage ``p``'s base pose to clip c, weighted by w(t) (authored seconds; None: in full throughout)."""
    for (bone, chan), v in POSE[p].items():
        vv = np.asarray(v, float)
        c.f(bone, chan, (lambda t, vv=vv: vv) if w is None else (lambda t, vv=vv: vv * w(t)))


def stage_base(c):
    """An attack clip's stage pose (the stage-2/3-only attacks), weighted by its stage weight."""
    base(c, c.stage, c.stage_w)


def ramp(a, b, e="io"):
    """0 before tick a, eased to 1 at tick b, 1 after (authored seconds in)."""
    return lambda t: 0.0 if t <= tk(a) else 1.0 if t >= tk(b) else ease(e, (t - tk(a)) / tk(b - a))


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


def M(v, s):
    """A rotation authored for the right side (s = -1), mirrored for the left (s = 1)."""
    v = tuple(float(x) for x in v)
    return v if s < 0 else (v[0], -v[1], -v[2])


def ek(t, a, b, c, d, e_in="io", e_out="io"):
    """animkit's trapezoid envelope over ticks a..b (up), c..d (down)."""
    return env(t, tk(a), tk(b), tk(c), tk(d), e_in, e_out)


def tremor(t, t0, t1, t2, t3, amp, freq=19.0, seed=0):
    """Shake that fades in over ticks t0..t1, holds, fades out t2..t3."""
    return shake(t, freq, amp, seed) * ek(t, t0, t1, t2, t3)


def zero_wave(L, cycles=1):
    """o(t, ph): a wave of whole periods over the clip, 0 at its first and last frame."""
    return lambda t, ph=0.0, k=1: math.sin(TAU * cycles * k * t / L + ph) - math.sin(ph)


def staff(c, *keys, spin_keys=None):
    """The staff's WORLD tilt over tick keys (Bedrock euler, 0 = upright: x > 0 tips its head forward, z < 0 out to its
    right), whatever the body, the torso and the right arm do (sun_herald.staff_world); spin_keys: turns about its shaft."""
    sh.staff_world(c, K(*keys), K(*spin_keys) if spin_keys else None)


STAFF_DIR_MIN = 0.2     # the shortest a blend of staff direction keys may get (keys are about 1 long)
STAFF_DOWN_MIN = 10.0   # degrees the staff's direction keeps from straight down


def staff_dir(c, *keys, spin_keys=None):
    """The staff's WORLD direction over tick keys (tick, (x, y, z)[, ease]): the way its head points from the hand (model
    space: -z its front, -x its right, +y up), the directions blended and normalised (a sweep arcs from one to the next),
    whatever the body, the torso and the right arm do. The spin (degrees about its shaft) is applied first."""
    trk = T(*keys)
    spn = T(*(spin_keys or [(0, 0.0)]))
    rest_s = sh.rest_rot("staff")

    def fn(t):
        R = np.eye(3)
        for b in sh.STAFF_CHAIN:
            a = c.eval(b, "rotation", t)
            R = R @ gp.rot_b(sh.rest_rot(b) + (a if a is not None else 0.0))
        d = np.asarray(trk(t), float)
        n = float(np.linalg.norm(d))
        # two nearly opposite keys blend through nothing (no direction at all), and bosslib.align_y flips the twist about
        # the shaft where the staff points straight down: keep clear of both
        assert n > STAFF_DIR_MIN, f"{c.name}: the staff's direction keys blend to length {n:.2f} at tick {t / tk(1):.2f}"
        down = math.degrees(math.acos(max(-1.0, min(1.0, -d[1] / n))))
        assert down > STAFF_DOWN_MIN, f"{c.name}: the staff points {down:.1f} deg from straight down at tick {t / tk(1):.2f}"
        Rd = tl.orient(d, float(spn(t)))
        return np.array(gp.euler_from_matrix(R.T @ Rd)) - rest_s
    # continuous across the solver's wraps and branch changes (animkit.euler), so no key pair turns the long way round
    euler.track(c, "staff", fn, rest_s)


def robe(c, amp=1.4, cycles=1, flare=None, drag=None, extra=None):
    """The robe's ripple running round the hem (whole cycles per clip, 0 at both ends), plus an outward flare F(t), a
    backward drag D(t) (degrees; +x swings the hem back) and a per-panel extra(theta, t). Held from the clip's length
    on: an attack clip's last ``lead`` ticks play server ticks past it (animkit.clip.Retime)."""
    L = c.length
    for nm, th, *_ in sh.ROBE:
        ph = math.radians(th)

        def fn(t, th=th, ph=ph):
            t = min(t, L)
            a = amp * (math.sin(TAU * cycles * t / L + ph) - math.sin(ph))
            if flare:
                a += flare(t)
            r = list(sh.flare_rot(th, a))
            r[0] += 0.5 * amp * (math.sin(TAU * cycles * t / L + ph + 1.3) - math.sin(ph + 1.3))
            if drag:
                r[0] += drag(t)
            if extra:
                e = extra(th, t)
                r = [r[0] + e[0], r[1] + e[1], r[2] + e[2]]
            return tuple(r)
        c.f(nm, "rotation", fn)


def mantle(c, amp=1.4, cycles=1, lift=None):
    """The mantle's two-segment ripple (0 at both ends); lift(t) -> (upper, lower) degrees swings it back. Held from the
    clip's length on, as the robe's."""
    L = c.length
    o = zero_wave(L, cycles)
    c.f("mantle", "rotation", lambda t: (amp * o(min(t, L), 0.4) + (lift(min(t, L))[0] if lift else 0), 0, 0.5 * amp * o(min(t, L), 1.9)))
    c.f("mantle_low", "rotation",
        lambda t: (1.6 * amp * o(min(t, L), -0.6) + (lift(min(t, L))[1] if lift else 0), 0, 0.8 * amp * o(min(t, L), 0.9)))


class BodyLegs:
    """Exact two-bone leg IK (animkit.rig.Legs) for legs that hang from "body": the body's own position and rotation are
    read from the clip, each foot stays where it is told (feet(t) -> {side: (ankle offset, foot euler)}; planted and flat
    by default) and the thighs are keyed relative to the body (the shins and feet as Legs has them: their rotations do
    not depend on the parent). ``planted``: each leg's channels, with the body's, are reduced together in the bake as
    animkit.rig.BodyLegs's are (its sole kept within that of where it is authored)."""

    def __init__(self):
        self.legs = rk.Legs(rig(), body="body")
        self.hung = rk.BodyLegs(rig(), body="body")      # its soles' kinematics: the body carries them

    def apply(self, c, feet=None, knee_out=None, planted=None):
        legs = self.legs
        zero = np.zeros(3)
        cache = {}

        def at(t):
            key = round(t, 6)
            if key not in cache:
                hip = c.eval("body", "position", t)
                rot = c.eval("body", "rotation", t)
                hip = zero if hip is None else hip
                rot = zero if rot is None else rot
                out = legs.solve(hip, rot, feet(t) if feet else {}, knee_out(t) if knee_out else 0.0)
                Rb = gp.rot_b(rot)
                for sd in legs.sides:
                    Rl = gp.rot_b(out[sd["leg"]]["rotation"])
                    out[sd["leg"]] = {"rotation": np.array(gp.euler_from_matrix(Rb.T @ Rl))}
                cache[key] = out
            return cache[key]

        # the solver's angles wrap (a foot tipping back as it kneels passes 180): keep each channel continuous, so
        # GeckoLib's per-axis interpolation never spins a bone the long way round between two keys (animkit.euler)
        for sd in legs.sides:
            for b in (sd["leg"], sd["shin"], sd["foot"]):
                euler.track(c, b, lambda t, b=b: at(t)[b]["rotation"], sh.rest_rot(b))
        if planted is not None:
            chains = c.__dict__.setdefault("chains", [])
            for sd in self.hung.sides:
                chains.append(rk.Chain(self.hung.sole_channels(sd), self.hung.sole_error(sd), planted))
        return at


_LEGS = {}


def body_legs():
    if "legs" not in _LEGS:
        _LEGS["legs"] = BodyLegs()
    return _LEGS["legs"]


def drop_of(c, t):
    """How far the body is below its rest height at t (0 when it is higher)."""
    p = c.eval("body", "position", t)
    return 0.0 if p is None else max(0.0, -float(p[1]))


def drag(c, bone, srcs, lag=0.12, clamp=20.0, loop=False, axes=(1.0, 1.0, 1.0)):
    """Overlapping action: ``bone`` turns against how its sources moved over the last ``lag`` seconds (the robe after the
    body, the mantle after the torso). srcs: [(bone, gain)]. Settled on a non-looping clip's first and last frame."""
    L = c.length
    ax = np.asarray(axes, float)

    def f(t):
        t0 = (t - lag) % L if loop else max(0.0, t - lag)
        acc = np.zeros(3)
        for sb, g in srcs:
            a, b = c.eval(sb, "rotation", t0), c.eval(sb, "rotation", t)
            if a is not None:
                acc += g * (a - b)
        fade = 1.0 if loop else min(1.0, max(0.0, (L - t) / 0.2)) * min(1.0, t / 0.1)
        return np.clip(acc * ax, -clamp, clamp) * fade
    c.f(bone, "rotation", f)


def finish(c, loop=False, feet=None, knee_out=None, guard=True, ends="both", planted=None):
    """Every clip's last step: the legs (``BodyLegs``: planted and flat unless ``feet`` moves them), the staff slid up
    through the hand wherever its foot would dip below the ground, the robe shortened and flared while the body is lower
    (its hem never under the ground: ``guard``), and the robe and mantle trailing the body's and the torso's turns.
    Then the solved rotations (the staff's, the legs') settle on the triples the clip's neighbours start from (``ends``:
    "both", "end" for the intro, whose start is free, "start" for the held death; animkit.euler.settle), and the bake
    samples finer wherever the staff would stray between two ticks."""
    body_legs().apply(c, feet, knee_out, planted)
    sh.staff_ground(c)
    if guard:
        for nm, th, *_ in sh.ROBE:
            c.f(nm, "scale", lambda t: (1.0, 1.0 - 0.7 * drop_of(c, t) / 26.0, 1.0))
            c.f(nm, "rotation", lambda t, th=th: sh.flare_rot(th, 3.0 * drop_of(c, t)))
    for nm, th, *_ in sh.ROBE:
        g = 0.5 + 0.3 * abs(math.cos(math.radians(th)))
        drag(c, nm, [("body", g)], lag=0.15, clamp=12, loop=loop, axes=(1, 0, 0.6))
    drag(c, "mantle", [("torso", 0.5)], lag=0.12, clamp=10, loop=loop, axes=(1, 0, 0.5))
    drag(c, "mantle_low", [("torso", 0.4), ("mantle", 0.4)], lag=0.12, clamp=12, loop=loop, axes=(1, 0, 0.5))
    euler.settle(c, ends)
    euler.sample_finer(c, STAFF_CHAIN, {b: sh.rest_rot(b) for b in STAFF_CHAIN})
    return c


# The staff's chain, root first: what GeckoLib lerps per axis between two samples to place it (animkit.euler.sample_finer).
STAFF_CHAIN = sh.STAFF_CHAIN + ["staff"]


def kneel_feet(k_fn, lag_right=0.85):
    """Feet for kneeling as the body sinks: the ankles slide back and the feet tip until the shins lie on the ground
    (k_fn(t): 0 standing, 1 knelt; the right knee a little ahead of the left)."""
    def feet(t):
        k = k_fn(t)
        out = {}
        for _, nm in SIDES:
            kk = min(1.0, k / (lag_right if nm == "right" else 1.0))
            out[nm] = ((0.0, 0.8 * kk + 1.2 * math.sin(math.pi * kk), 8.4 * kk),
                       (-150.0 * float(sh.fx.smoothstep(0.35, 1.0, kk)), 0.0, 0.0))
        return out
    return feet


KNEEL_DROP = 11.1   # how far the body sinks as it kneels: the knees on the ground, the shins back


def dangle_feet(w_fn, lift=3.0, back=2.5, toe=32.0, sway=None):
    """Feet hanging in the air (the body off the ground: the rise, the levitating charge): w_fn(t) 0 planted .. 1 hanging,
    the ankles lifted and back, the toes pointing down; sway(t) adds a little swing."""
    def feet(t):
        w = w_fn(t)
        s = sway(t) if sway else 0.0
        out = {}
        for k, (_, nm) in enumerate(SIDES):
            ph = 0.6 if k else 0.0
            out[nm] = ((0.0, w * lift, w * (back + s * math.cos(ph))), (w * (toe + 6 * s * math.sin(ph + 1.0)), 0.0, 0.0))
        return out
    return feet


# ------------------------------------------------------------------------------------------------ loops

def anim_idle_p(p):
    """Stand loops, starting on the base pose. Stage 1: serene, a slow breath, the staff still, the halo turning slowly.
    Stage 2: alert, the staff's head swaying, the free hand opening, a slow look round (the neck), the halo pulsing.
    Stage 3: fierce, trembling with heat, the free hand held out and clawing, the robe lifting in the heat, the halo
    racing."""
    name = ["idle", "idle_p2", "idle_p3"][p]
    Lt = [80, 60, 40][p]
    L = tk(Lt)
    c = Clip(name, L, loop=True)
    o = zero_wave(L)
    w = TAU / L
    cosw = lambda t, k=1: (1 - math.cos(k * w * t)) / 2                       # 0 at t = 0, 1 mid-period
    breaths = [1, 2, 2][p]
    shiver = (lambda t: 0.35 * o(t, 0.3, 7) + 0.25 * o(t, 1.1, 11)) if p == 2 else (lambda t: 0.0)
    c.f("body", "position", lambda t: (0, -[0.35, 0.45, 0.55][p] * cosw(t, breaths), 0))
    c.f("torso", "rotation", lambda t: ([1.3, 1.8, 2.2][p] * o(t, 0.0, breaths) + shiver(t), [0.8, 1.6, 1.2][p] * o(t, 1.2), 0))
    c.f("torso", "position", lambda t: (0, -0.2 * cosw(t, breaths), 0))
    c.f("neck", "rotation", lambda t: (-[1.2, 1.4, 1.8][p] * o(t, 0.5, breaths), [0.0, 5.0, 3.0][p] * o(t, 0.0), 0.6 * o(t, 2.3)))
    if p == 0:   # the free hand at rest, barely moving
        larm = lambda t: (1.5 * o(t, 0.6), 0, -1.4 * o(t, 0.3))
        lfore = lambda t: (-2.5 * o(t, 1.0), 0, 0)
    elif p == 1:  # the free hand opens and rises a little, once a loop
        larm = lambda t: (-7.0 * cosw(t) + 1.2 * o(t, 0.6, 2), 3.0 * o(t, 0.0), -6.0 * cosw(t))
        lfore = lambda t: (-12.0 * cosw(t) + 1.5 * o(t, 1.0, 2), 0, 0)
    else:         # held out, clawing, trembling
        larm = lambda t: (-9.0 * cosw(t) + 0.8 * o(t, 0.5, 9), 2.0 * o(t, 0.0), -14.0 * cosw(t) + 1.0 * o(t, 0.0, 7))
        lfore = lambda t: (-18.0 * cosw(t) + 3.0 * o(t, 0.7, 4), 0, 0)
    c.f("left_arm", "rotation", larm)
    c.f("left_forearm", "rotation", lfore)
    c.f("right_arm", "rotation", lambda t: ([1.2, 1.6, 2.0][p] * o(t, 0.9), 0, [0.8, 1.2, 1.2][p] * o(t, 0.4)))
    c.f("right_forearm", "rotation", lambda t: (-[1.5, 2.0, 2.5][p] * o(t, 1.4), 0, 0))
    if p == 0:
        staff(c, (0, (0, 0, 0)))
    else:
        sway = [0, 2.5, 3.5][p]
        sh.staff_world(c, [(0, (0, 0, 0))])
        c.f("staff", "rotation", lambda t: (sway * 0.6 * o(t, 0.4), 0, sway * o(t, 0.0) + (0.6 * o(t, 0.2, 9) if p == 2 else 0)))
    c.f("halo_mount", "position", lambda t: (0, [0.4, 0.5, 0.6][p] * o(t, 0.8), 0))
    c.f("halo_mount", "rotation", lambda t: (0, 0, [0.8, 1.2, 1.6][p] * o(t, 2.0) + (0.8 * o(t, 0.5, 6) if p == 2 else 0)))
    if p:
        c.f("halo_mount", "scale", lambda t: (1 + [0, 0.05, 0.07][p] * cosw(t, 2),) * 3)
    heat = (lambda t: 4.0 * cosw(t) + 1.2 * o(t, 0.4, 6)) if p == 2 else None
    robe(c, [1.5, 1.8, 2.2][p], [1, 1, 2][p], flare=heat)
    mantle(c, [1.5, 1.8, 2.2][p], [1, 1, 2][p], lift=(lambda t: (3.0 * cosw(t), 4.0 * cosw(t))) if p == 2 else None)
    base(c, p)
    return finish(c, loop=True)


# The walk: one full cycle (two steps) a loop; phase u = 0 is the passing position. It walks 3.1 blocks a second
# (SunHerald's speed, the timings' walk_speed): a long, unhurried stride from a lowered stance, the knees bent under the
# robe (the hips ``sink`` pixels down through the whole walk: hip to ankle about 0.82 of the leg at mid-stance, ``hip``
# more in double support), each foot planted for DUTY of the cycle (Lt ticks), its stride rig.stride's for that cycle
# at the stage's speed and size (``walk_stride``).
LT, SINK, BOB = (18, 19, 20), (4.2, 3.2, 2.2), (1.4, 1.6, 1.8)
WALK = {p: dict(Lt=LT[p], lift=(3.2, 3.4, 3.8)[p], sink=SINK[p], hip=BOB[p]) for p in range(3)}
DUTY = 0.55


def walk_stride(p):
    """Stage p's whole stride (pixels: S/2 ahead of the hip to S/2 behind) for its ground speed and size."""
    return 2 * rk.stride(TIMINGS.point("walk_speed")[p], TIMINGS.point("stage_size")[p], DUTY, tk(WALK[p]["Lt"]))


def walk_foot(u, S, lift):
    """A foot's ankle offset and pitch at gait phase u (0 = this foot under its hip, mid-stance): (dz, dy, pitch). Stance
    from u = -DUTY/2 to DUTY/2, sliding back from S/2 ahead to S/2 behind (heel down at the start, heel lifting at the
    end); swing over the rest, forward, at the lowest point of its swing as it passes the other foot (u = 0.5: flat, on
    the ground), higher just after the toe leaves and just before the heel comes down. The pitched foot rolls on its
    sole (the walk passes these through Legs.pivoted: its lowest corner on the path, a toe or heel not dragged)."""
    u = (u + 0.5) % 1.0 - 0.5                      # -0.5 .. 0.5
    if abs(u) <= DUTY / 2:
        f = (u + DUTY / 2) / DUTY                   # 0 heel strike .. 1 toe-off
        z = -S / 2 + S * f
        F = -9.0 * (1 - float(sh.fx.smoothstep(0.0, 0.22, f))) + 18.0 * float(sh.fx.smoothstep(0.72, 1.0, f))
        return z, 0.0, F
    f = (u - DUTY / 2) / (1 - DUTY) if u > 0 else (u + 1 - DUTY / 2) / (1 - DUTY)   # 0 toe-off .. 1 heel strike
    # forward from S/2 behind to S/2 ahead, leaving and landing at the stance's speed back (a Hermite path): a foot
    # still moving with the hip as its heel nears the ground would skid over it
    m = S * (1 - DUTY) / DUTY
    z = S / 2 * (2 * f ** 3 - 3 * f ** 2 + 1) - S / 2 * (3 * f ** 2 - 2 * f ** 3) + m * (2 * f ** 3 - 3 * f ** 2 + f)
    F = 18.0 * (1 - float(sh.fx.smoothstep(0.0, 0.42, f))) - 9.0 * float(sh.fx.smoothstep(0.62, 1.0, f))
    up = lift * math.sin(TAU * f) ** 2 * (1.0 if f < 0.5 else 0.6)
    return z, up, F


def anim_walk_p(p):
    """Walk loops, one cycle (two steps) a loop, starting on the passing position sunk into its stance ("main" blends
    the 4 px down from the idle), the feet planted at its ground speed (``walk_stride``; held in the bake). Stage 1:
    stately, the staff a walking staff swinging with the hand. Stage 2: purposeful, lower. Stage 3: driving forward, the
    free arm swinging hard, the halo racing, a shiver."""
    name = ["walk", "walk_p2", "walk_p3"][p]
    W = WALK[p]
    L = tk(W["Lt"])
    S = walk_stride(p)
    c = Clip(name, L, loop=True)
    ph = lambda t: TAU * t / L
    phase = {"right": 0.0, "left": 0.5}

    def flat(t):
        out = {}
        for _, nm in SIDES:
            dz, dy, F = walk_foot(t / L + phase[nm], S, W["lift"])
            out[nm] = ((0.0, dy, dz), (F, 0.0, 0.0))
        return out
    feet = body_legs().legs.pivoted(flat)          # the feet roll on their soles
    # the body sunk into its stance, highest at the passing positions (u = 0, 0.5), lowest in double support
    c.f("body", "position", lambda t: (0, -W["sink"] - W["hip"] * (1 - math.cos(2 * ph(t))) / 2, 0))
    c.f("body", "rotation", lambda t: (0, -3.0 * math.sin(ph(t)), 0))
    c.f("torso", "rotation", lambda t: ([1.0, 1.2, 1.6][p] * math.sin(2 * ph(t)), 5.0 * math.sin(ph(t)), -1.0 * math.sin(ph(t))))
    c.f("neck", "rotation", lambda t: (-1.0 * (math.sin(2 * ph(t) - 0.3) + math.sin(0.3)), -2.0 * math.sin(ph(t)), 0))
    swing = [15.0, 18.0, 24.0][p]
    c.f("left_arm", "rotation", lambda t: (swing * math.sin(ph(t)), 0, -[0.0, 1.0, 4.0][p] * (1 - math.cos(2 * ph(t))) / 2))
    c.f("left_forearm", "rotation", lambda t: (-8.0 * max(0.0, -math.sin(ph(t))) - [0, 2, 6][p] * (1 - math.cos(2 * ph(t))) / 2, 0, 0))
    c.f("right_arm", "rotation", lambda t: (-6.0 * math.sin(ph(t)), 0, 0))
    c.f("right_forearm", "rotation", lambda t: (-3.0 * math.sin(ph(t)), 0, 0))
    sh.staff_world(c, [(0, (0, 0, 0))])
    c.f("staff", "rotation", lambda t: (-4.0 * math.sin(ph(t)), 0, 0))
    c.f("halo_mount", "position", lambda t: (0, -0.5 * (1 - math.cos(2 * ph(t))) / 2, 0.3 * math.sin(2 * ph(t))))
    c.f("halo_mount", "rotation", lambda t: (1.0 * math.sin(2 * ph(t)), 0, 1.6 * math.sin(ph(t)) + (0.8 * math.sin(7 * ph(t)) if p == 2 else 0)))

    def thigh(nm, t):
        r = c.eval(f"{nm}_leg", "rotation", t)
        return 0.0 if r is None else float(r[0])

    def walk_robe(th, t):
        r, l = thigh("right", t), thigh("left", t)
        if th == 0:
            return (0.6 * min(r, l, 0.0), 0, 0)
        if abs(th) == 45:
            g = r if th < 0 else l
            return (0.7 * min(g, 0.0) + 0.25 * max(g, 0.0), 0, 0)
        if abs(th) == 90:
            g = r if th < 0 else l
            return (0.45 * g, 0, 0)
        if abs(th) == 135:
            g = r if th < 0 else l
            return (0.6 * max(g, 0.0) + 0.15 * min(g, 0.0), 0, 0)
        return (0.5 * max(r, l, 0.0), 0, 0)
    robe(c, [1.8, 2.0, 2.4][p], 2, extra=walk_robe)
    mantle(c, [1.6, 1.8, 2.2][p], 2, lift=lambda t: ([3, 4, 6][p] * (1 - math.cos(2 * ph(t))) / 2, [3, 5, 8][p] * (1 - math.cos(2 * ph(t) - 0.0)) / 2))
    base(c, p)
    return finish(c, loop=True, feet=feet, planted=rk.PLANTED_DRIFT)


# ------------------------------------------------------------------------------------------------ attacks

def anim_solar_flare():
    """solar_flare 14+26+16 = 56 (the beam burns from 14 to its end, 39): the weight goes back onto its right leg, the
    pelvis turning away and the staff drawn back over its shoulder, coiled (0-9), held (9-12) as the left foot steps
    forward (10-13); thrust forward on 14 as it lunges onto that foot, low, the pelvis driving round, the staff's sun
    down the beam along the ground, the free hand braced under the shaft, overshooting into the lunge (16); held
    trembling while the beam burns (the server turns it after its target), then it draws the staff back, the foot
    steps back (44-50) and it rises to rest by 56. The staff's sun stays on Java's ``FLARE_SUN`` at every tick of the
    beam (``flare_check``): the lunge carries the hand down and forward, so the right arm is solved to keep the sun where
    the beam starts on the thrust (14), the overshoot (16), every 4 ticks of the hold and the beam's end (``FLARE_HOLD``),
    each solve repeated on the clip it made (the staff turns with the hand)."""
    c = _solar_flare()
    held = {}
    for _ in range(3):
        for s_ in FLARE_HOLD:
            sun = rk.world_point(rig(), c, tk(s_), "staff", SUN_PX)
            grip = rk.world_point(rig(), c, tk(s_), "right_forearm", GRIP_PX)
            guess = held[s_][0] + (held[s_][1],) if s_ in held else (-74, -8, 2, 12)
            r = rk.reach(rig(), c, tk(s_), "right_arm", "right_forearm", GRIP_PX, grip - (sun - FLARE_SUN), guess)
            held[s_] = (tuple(float(x) for x in r.arm), float(r.fore[0]))
        c = _solar_flare(held)
    flare_check(c)
    return c


# The ticks the right arm is solved on to hold the staff's sun on FLARE_SUN through the beam (14 to its end, 39).
FLARE_HOLD = (14, 16, 20, 24, 28, 32, 36, 39)


def _solar_flare(held=None):
    """solar_flare's clip; ``held``: the right arm's solved (arm, forearm) on the server ticks of ``FLARE_HOLD``."""
    held = held or {14: ((-74, -8, 2), 12), 16: ((-74, -8, 2), 12), 39: ((-72, -6, 2), 10)}
    mid = [(s_, held[s_]) for s_ in sorted(held) if 16 < s_ < 39]       # the hold's keys, linear between
    c = attack_clip("solar_flare", 14, 26, 16)
    E = beat("attack.solar_flare", "beam_end", (39,))[0]
    c.rot("torso", K((0, (0, 0, 0)), (9, (-8, 16, 0), "io"), (12, (-9, 18, 0)), (14, (10, -10, 0), "snap"), (E, (8, -8, 0)),
                     (56, (0, 0, 0), "io")))
    c.f("torso", "rotation", lambda t: (tremor(t, 14, 16, E - 4, E, 0.8, 24), tremor(t, 14, 16, E - 4, E, 0.6, 19, 2), 0))
    # the pelvis: back and turned away in the windup, driving round and down into the lunge, overshooting a little
    c.rot("body", K((0, (0, 0, 0)), (9, (-4, 12, 0), "io"), (12, (-5, 13, 0)), (14, (7, -8, 0), "snap"), (16, (8, -9, 0), "out"),
                    (E, (6, -7, 0)), (48, (2, -2, 0), "io"), (56, (0, 0, 0), "io")))
    c.pos("body", K((0, (0, 0, 0)), (9, (0.6, -0.8, 1.8), "io"), (12, (0.6, -1.0, 2.0)), (14, (-0.2, -2.8, -1.8), "snap"),
                    (16, (-0.2, -3.2, -2.0), "out"), (E, (-0.2, -2.6, -1.6)), (50, (0, -0.6, -0.2), "io"), (56, (0, 0, 0), "io")))
    c.rot("right_arm", K((0, (0, 0, 0)), (9, (-58, 8, 16), "io"), (12, (-62, 8, 17)), (14, held[14][0], "snap"), (16, held[16][0], "out"),
                         *[(s_, h[0], "lin") for s_, h in mid], (E, held[39][0], "lin" if mid else "io"), (56, (0, 0, 0), "io")))
    c.rot("right_forearm", K((0, (0, 0, 0)), (9, (-26, 0, 0)), (12, (-28, 0, 0)), (14, (held[14][1], 0, 0), "snap"),
                             (16, (held[16][1], 0, 0), "out"), *[(s_, (h[1], 0, 0), "lin") for s_, h in mid],
                             (E, (held[39][1], 0, 0), "lin" if mid else "io"), (56, (0, 0, 0), "io")))
    c.rot("left_arm", K((0, (0, 0, 0)), (9, (22, 0, -26), "io"), (12, (24, 0, -27)), (14, (-58, 20, 16), "snap"), (E, (-56, 18, 15)),
                        (56, (0, 0, 0), "io")))
    c.rot("left_forearm", K((0, (0, 0, 0)), (9, (-46, 0, 0)), (14, (-30, 0, 0), "snap"), (E, (-28, 0, 0)), (56, (0, 0, 0))))
    staff(c, (0, (0, 0, 0)), (9, (-22, 0, -8), "io"), (12, (-24, 0, -8)), (14, (104, 0, 0), "snap"), (E, (100, 0, 0)),
          (48, (30, 0, 0), "io"), (56, (0, 0, 0), "io"))
    c.f("staff", "rotation", lambda t: (tremor(t, 14, 16, E - 4, E, 0.7, 22, 3), 0, tremor(t, 14, 16, E - 4, E, 0.5, 17, 1)))
    c.rot("neck", K((0, (0, 0, 0)), (9, (-7, -10, 0)), (14, (6, 8, 0), "snap"), (E, (5, 6, 0)), (56, (0, 0, 0))))
    c.pos("halo_mount", K((0, (0, 0, 0)), (9, (0, 1.0, 1.5)), (14, (0, -0.4, -2.0), "snap"), (E, (0, -0.3, -1.8)), (56, (0, 0, 0))))
    c.scl("halo_mount", K((0, (1, 1, 1)), (9, (0.9, 0.9, 0.9)), (14, (1.18, 1.18, 1.18), "snap"), (E, (1.12, 1.12, 1.12)),
                          (56, (1, 1, 1), "io")))
    robe(c, 1.3, flare=lambda t: 7 * ek(t, 13, 16, E - 6, 52, "out"), drag=lambda t: -3 * ek(t, 2, 9, 9, 14) + 9 * ek(t, 13, 16, 20, 50, "out"))
    mantle(c, 1.3, lift=lambda t: (12 * ek(t, 13, 16, E - 6, 52, "out"), 16 * ek(t, 14, 18, E - 4, 54, "out")))

    def feet(t):
        """The left foot steps forward into the lunge (10-13) and back (44-50), lifted as it moves."""
        k = t / 0.05
        out_ = rk.step_arc(k, 10, 13, (0, 0, 0), FLARE_STEP, 2.4)
        if k > 43:
            out_ = rk.step_arc(k, 44, 50, FLARE_STEP, (0, 0, 0), 2.0)
        return {"left": (tuple(out_), (0.0, 0.0, 0.0))}
    return finish(c, feet=feet)


# Where the left foot steps to for the flare's lunge (its ankle's offset: forward is -z).
FLARE_STEP = (0.6, 0.0, -5.0)
# Java's FLARE_SUN (SunHerald.java, model pixels): the mean of the staff's sun over the held flare (server ticks 14 to
# 39), where the beam starts. The staff's sun is its bind-space point SUN_PX.
FLARE_SUN = np.array([-5.4, 29.8, -64.9])
SUN_PX = (-11.5, 64.5, -0.2)
# Where the right hand grips the staff (bind space, on the right forearm).
GRIP_PX = (-11.5, 21.5, -0.2)


def flare_check(c, tol=1.5):
    """The staff's sun where Java starts the beam (``FLARE_SUN``) at every tick of the held flare (server ticks 14 to 39),
    within ``tol`` pixels at the worst one."""
    offs = [float(np.linalg.norm(rk.world_point(rig(), c, tk(s), "staff", SUN_PX) - FLARE_SUN)) for s in range(14, 40)]
    worst = max(range(len(offs)), key=lambda i: offs[i])
    print(f"  attack.solar_flare: the staff's sun over the held flare {min(offs):.2f}-{offs[worst]:.2f} from FLARE_SUN "
          f"(worst at tick {14 + worst}, mean {np.mean(offs):.2f})")
    assert offs[worst] <= tol, (f"attack.solar_flare: the staff's sun is {offs[worst]:.2f} from Java's FLARE_SUN {FLARE_SUN} at tick "
                                f"{14 + worst}")


def anim_sunburst():
    """sunburst 18+4+14 = 36: gathers itself, crouched, arms drawn in across its chest, the halo drawn small (0-14),
    trembling (14-18), bursts open on 18, arms and staff flung wide, chest up, the robe and mantle blown out, the halo
    flaring; held through ACTIVE, back to rest 22-36."""
    c = attack_clip("sunburst", 18, 4, 14)
    c.rot("torso", K((0, (0, 0, 0)), (14, (15, 0, 0), "io"), (16, (16, 0, 0)), (18, (-14, 0, 0), "snap"), (22, (-12, 0, 0)),
                     (36, (0, 0, 0), "io")))
    c.f("torso", "rotation", lambda t: (tremor(t, 8, 14, 16, 18, 0.8, 22), 0, tremor(t, 8, 14, 16, 18, 0.6, 18, 3)))
    c.pos("body", K((0, (0, 0, 0)), (14, (0, -2.6, 0.4), "io"), (16, (0, -2.8, 0.4)), (18, (0, -0.4, 0), "snap"), (22, (0, -0.5, 0)),
                    (36, (0, 0, 0), "io")))
    c.rot("left_arm", K((0, (0, 0, 0)), (14, (-52, -12, 30), "io"), (16, (-54, -12, 31)), (18, (-24, 0, -82), "snap"), (22, (-22, 0, -80)),
                        (36, (0, 0, 0), "io")))
    c.rot("left_forearm", K((0, (0, 0, 0)), (14, (-72, 0, 0)), (16, (-74, 0, 0)), (18, (22, 0, 0), "snap"), (22, (20, 0, 0)),
                            (36, (0, 0, 0), "io")))
    c.rot("right_arm", K((0, (0, 0, 0)), (14, (-48, 12, -26), "io"), (16, (-50, 12, -27)), (18, (-24, 0, 72), "snap"), (22, (-22, 0, 70)),
                         (36, (0, 0, 0), "io")))
    c.rot("right_forearm", K((0, (0, 0, 0)), (14, (-30, 0, 0)), (18, (32, 0, 0), "snap"), (22, (30, 0, 0)), (36, (0, 0, 0), "io")))
    staff(c, (0, (0, 0, 0)), (14, (-6, 0, 6), "io"), (16, (-6, 0, 7)), (18, (-4, 0, -22), "snap"), (22, (-4, 0, -20)), (36, (0, 0, 0), "io"))
    c.rot("neck", K((0, (0, 0, 0)), (14, (12, 0, 0)), (18, (-14, 0, 0), "snap"), (22, (-12, 0, 0)), (36, (0, 0, 0))))
    c.pos("halo_mount", K((0, (0, 0, 0)), (14, (0, -1.2, 0.5)), (18, (0, 1.6, 0), "snap"), (22, (0, 1.4, 0)), (36, (0, 0, 0), "io")))
    c.scl("halo_mount", K((0, (1, 1, 1)), (14, (0.8, 0.8, 0.8), "in"), (16, (0.78, 0.78, 0.78)), (18, (1.4, 1.4, 1.4), "snap"),
                          (22, (1.32, 1.32, 1.32)), (36, (1, 1, 1), "io")))
    robe(c, 1.2, flare=lambda t: -3 * ek(t, 4, 14, 16, 18) + 22 * ek(t, 17, 19, 22, 35, "snap", "io"))
    mantle(c, 1.2, lift=lambda t: (20 * ek(t, 17, 19, 22, 36, "snap"), 18 * ek(t, 17, 20, 23, 36, "snap")))
    return finish(c)


def anim_corona_ring():
    """corona_ring 16+41+14 = 71 (the ring races out from 16 to 56): both hands raise the staff high overhead, twirling it
    (0-12), drives it down into the ground on 16, crouched over it as the ring runs out, trembling, then rises slowly as
    the ring reaches its end (56), back to rest 57-71."""
    c = attack_clip("corona_ring", 16, 41, 14)
    R = beat("attack.corona_ring", "ring_end", (56,))[0]
    c.rot("torso", K((0, (0, 0, 0)), (8, (-8, 6, 0), "io"), (13, (-12, 4, 0)), (16, (16, -4, 0), "in3"), (40, (14, -4, 0)),
                     (R, (6, -2, 0), "io"), (71, (0, 0, 0), "io")))
    c.f("torso", "rotation", lambda t: (tremor(t, 4, 8, 12, 14, 0.6, 20), tremor(t, 16, 17, 24, 30, 1.0, 26, 2), 0))
    c.pos("body", K((0, (0, 0, 0)), (8, (0, -0.2, 0.6)), (13, (0, -0.2, 0.8)), (16, (0, -3.4, -1.0), "in3"), (40, (0, -3.0, -0.8)),
                    (R, (0, -1.2, -0.3), "io"), (71, (0, 0, 0), "io")))
    c.rot("right_arm", K((0, (0, 0, 0)), (8, (-150, 0, -4), "io"), (13, (-160, 0, -4)), (16, (-42, 0, 6), "in3"), (40, (-40, 0, 6)),
                         (R, (-24, 0, 4), "io"), (71, (0, 0, 0), "io")))
    c.rot("right_forearm", K((0, (0, 0, 0)), (8, (30, 0, 0)), (13, (30, 0, 0)), (16, (-4, 0, 0), "in3"), (R, (-4, 0, 0)), (71, (0, 0, 0))))
    staff(c, (0, (0, 0, 0)), (8, (0, 0, 0)), (13, (-8, 0, 0)), (16, (2, 0, 0), "in3"), (R, (2, 0, 0)), (71, (0, 0, 0), "io"),
          spin_keys=[(0, 0.0), (2, 0.0), (12, 720.0, "io"), (71, 720.0)])
    c.rot("left_arm", K((0, (0, 0, 0)), (8, (-128, 0, -24), "io"), (13, (-136, 0, -24)), (16, (-12, 0, -46), "in3"), (40, (-10, 0, -44)),
                        (R, (-6, 0, -24), "io"), (71, (0, 0, 0), "io")))
    c.rot("left_forearm", K((0, (0, 0, 0)), (8, (14, 0, 0)), (16, (12, 0, 0), "in3"), (R, (6, 0, 0)), (71, (0, 0, 0))))
    c.rot("neck", K((0, (0, 0, 0)), (8, (-12, 0, 0)), (13, (-14, 0, 0)), (16, (10, 0, 0), "in3"), (40, (8, 0, 0)), (71, (0, 0, 0))))
    c.pos("halo_mount", K((0, (0, 0, 0)), (8, (0, 4.0, 1.0), "io"), (13, (0, 5.0, 1.0)), (16, (0, -0.5, 0), "in3"), (24, (0, 0, 0)),
                          (71, (0, 0, 0))))
    c.scl("halo_mount", K((0, (1, 1, 1)), (8, (1.3, 1.3, 1.3), "io"), (13, (1.36, 1.36, 1.36)), (16, (0.92, 0.92, 0.92), "in3"),
                          (19, (1.32, 1.32, 1.32), "snap"), (40, (1.1, 1.1, 1.1), "io"), (R, (1.0, 1.0, 1.0)), (71, (1, 1, 1))))
    robe(c, 1.4, 2, flare=lambda t: 4 * ek(t, 2, 8, 12, 14) + 24 * ek(t, 15, 17, 20, 46, "snap", "io"),
         drag=lambda t: sh.flutter(t, 2.5 * ek(t, 6, 8, 12, 14), 4.0))
    mantle(c, 1.4, 2, lift=lambda t: (4 * ek(t, 2, 8, 12, 14) + 18 * ek(t, 15, 17, 22, 50, "snap"),
                                      6 * ek(t, 2, 8, 12, 14) + 16 * ek(t, 16, 18, 24, 52, "snap")))
    return finish(c)


def anim_dawn_blade():
    """dawn_blade 14+29+16 = 59, sweeps on 14, 27, 40: the staff swung back up over its right shoulder, coiled (0-10), a
    forehand sweep across to its left on 14, wound back up to its left (23), a backhand sweep across to its right on 27,
    raised overhead in both hands (36), a two-handed slash straight down in front of it on 40, crouched into it; back to
    rest 44-59. The staff's sun leads each sweep."""
    c = attack_clip("dawn_blade", 14, 29, 16)
    S1, S2, S3 = beat("attack.dawn_blade", "sweeps", (14, 27, 40))
    staff_dir(c, (0, (0, 1, 0)), (10, (-0.5, 0.55, 0.65), "io"), (12, (-0.55, 0.55, 0.62)), (S1, (0.75, -0.15, -0.65), "snap"),
              (S1 + 4, (0.92, 0.1, -0.25)), (S2 - 4, (0.6, 0.6, -0.15), "io"), (S2, (-0.8, -0.15, -0.55), "snap"),
              (S2 + 4, (-0.92, 0.05, -0.2)), (S3 - 4, (0.0, 0.55, 0.85), "io"),
              # the overhead slash goes over the top (straight up half a tick in): the two ends alone are nearly opposite
              # and would blend through nothing
              (S3 - 3.5, (0.0, 0.89, -0.45), "lin"), (S3, (0.0, -0.42, -0.9), "snap"),
              (S3 + 4, (0.0, -0.4, -0.9)), (52, (0.0, 0.7, -0.7), "io"), (59, (0, 1, 0), "io"))
    c.rot("right_arm", K((0, (0, 0, 0)), (10, (-112, 0, 30), "io"), (12, (-114, 0, 31)), (S1, (-74, -36, -14), "snap"),
                         (S1 + 4, (-70, -44, -20)), (S2 - 4, (-104, -40, -20), "io"), (S2, (-70, 24, 46), "snap"), (S2 + 4, (-66, 28, 50)),
                         (S3 - 4, (-164, 0, 10), "io"), (S3, (-56, 0, 4), "snap"), (S3 + 4, (-54, 0, 4)), (59, (0, 0, 0), "io")))
    c.rot("right_forearm", K((0, (0, 0, 0)), (10, (-58, 0, 0)), (S1, (-10, 0, 0), "snap"), (S2 - 4, (-40, 0, 0)), (S2, (-8, 0, 0), "snap"),
                             (S3 - 4, (-20, 0, 0)), (S3, (-6, 0, 0), "snap"), (59, (0, 0, 0), "io")))
    c.rot("left_arm", K((0, (0, 0, 0)), (10, (-20, 0, -34), "io"), (S1, (-30, 0, -46), "snap"), (S2 - 4, (-12, 0, -30)),
                        (S2, (-24, 0, -40), "snap"), (S3 - 4, (-158, 0, -12), "io"), (S3, (-50, 0, -6), "snap"), (S3 + 4, (-48, 0, -6)),
                        (59, (0, 0, 0), "io")))
    c.rot("left_forearm", K((0, (0, 0, 0)), (10, (-20, 0, 0)), (S2, (-16, 0, 0)), (S3 - 4, (-22, 0, 0)), (S3, (-8, 0, 0), "snap"),
                            (59, (0, 0, 0), "io")))
    c.rot("torso", K((0, (0, 0, 0)), (10, (-2, 28, 0), "io"), (12, (-2, 30, 0)), (S1, (6, -26, 0), "snap"), (S1 + 4, (5, -30, 0)),
                     (S2 - 4, (0, -32, 0), "io"), (S2, (6, 22, 0), "snap"), (S2 + 4, (4, 26, 0)), (S3 - 4, (-10, 0, 0), "io"),
                     (S3, (18, 0, 0), "snap"), (S3 + 4, (16, 0, 0)), (59, (0, 0, 0), "io")))
    c.pos("body", K((0, (0, 0, 0)), (10, (0, -0.6, 1.0), "io"), (S1, (0, -1.6, -1.4), "snap"), (S2 - 4, (0, -0.8, 0.4)),
                    (S2, (0, -1.6, -1.4), "snap"), (S3 - 4, (0, -0.4, 1.0), "io"), (S3, (0, -3.0, -2.0), "snap"), (S3 + 4, (0, -2.8, -1.8)),
                    (59, (0, 0, 0), "io")))
    c.rot("body", K((0, (0, 0, 0)), (10, (0, 8, 0), "io"), (S1, (0, -8, 0), "snap"), (S2 - 4, (0, -10, 0)), (S2, (0, 6, 0), "snap"),
                    (S3 - 4, (0, 0, 0), "io"), (59, (0, 0, 0))))
    c.rot("neck", K((0, (0, 0, 0)), (10, (-4, -10, 0)), (S1, (4, 10, 0), "snap"), (S2 - 4, (0, 10, 0)), (S2, (4, -8, 0), "snap"),
                    (S3 - 4, (-8, 0, 0)), (S3, (10, 0, 0), "snap"), (59, (0, 0, 0), "io")))
    c.scl("halo_mount", K((0, (1, 1, 1)), *[x for s in (S1, S2, S3) for x in ((s, (1.16, 1.16, 1.16), "snap"), (s + 5, (1.04, 1.04, 1.04)))],
                          (59, (1, 1, 1), "io")))
    robe(c, 1.3, 2, flare=lambda t: sum(10 * ek(t, s - 1, s + 1, s + 3, s + 10, "snap") for s in (S1, S2, S3)),
         extra=lambda th, t: (0, 0, 6 * (ek(t, S1 - 1, S1 + 1, S1 + 3, S1 + 9) - ek(t, S2 - 1, S2 + 1, S2 + 3, S2 + 9)) * math.cos(math.radians(th))))
    mantle(c, 1.3, 2, lift=lambda t: (sum(8 * ek(t, s - 1, s + 2, s + 4, s + 11, "snap") for s in (S1, S2, S3)),
                                      sum(10 * ek(t, s, s + 3, s + 5, s + 12, "snap") for s in (S1, S2, S3))))
    return finish(c)


def anim_skyward_spears():
    """skyward_spears 12+7+14 = 33 (the anti-air; the spears arrive on 18): crouches, its free hand drawn back low, looking
    up (0-9), flings the sunspears up at the sky on 12, the arm thrown up and open, held as they fly (to 18), back to rest
    19-33. The staff stays planted."""
    c = attack_clip("skyward_spears", 12, 7, 14)
    A = beat("attack.skyward_spears", "arrive", (18,))[0]
    c.pos("body", K((0, (0, 0, 0)), (9, (0, -2.0, 0.4), "io"), (12, (0, -0.2, -0.4), "snap"), (A, (0, -0.4, -0.3)), (33, (0, 0, 0), "io")))
    c.rot("torso", K((0, (0, 0, 0)), (9, (8, -16, 0), "io"), (12, (-12, 10, 0), "snap"), (A, (-10, 8, 0)), (33, (0, 0, 0), "io")))
    c.rot("neck", K((0, (0, 0, 0)), (9, (-8, 0, 0)), (12, (-22, 0, 0), "snap"), (A, (-20, 0, 0)), (33, (0, 0, 0), "io")))
    c.rot("left_arm", K((0, (0, 0, 0)), (9, (40, 0, -22), "io"), (12, (-140, 0, -24), "snap"), (A, (-136, 0, -22)), (33, (0, 0, 0), "io")))
    c.rot("left_forearm", K((0, (0, 0, 0)), (9, (-42, 0, 0)), (12, (-6, 0, 0), "snap"), (A, (-8, 0, 0)), (33, (0, 0, 0), "io")))
    c.rot("right_arm", K((0, (0, 0, 0)), (9, (-10, 0, 6)), (12, (4, 0, 4), "snap"), (33, (0, 0, 0), "io")))
    staff(c, (0, (0, 0, 0)), (9, (-4, 0, -2)), (12, (4, 0, -2), "snap"), (33, (0, 0, 0), "io"))
    c.pos("halo_mount", K((0, (0, 0, 0)), (9, (0, -0.6, 0.4)), (12, (0, 1.5, 0), "snap"), (A, (0, 1.3, 0)), (33, (0, 0, 0), "io")))
    c.scl("halo_mount", K((0, (1, 1, 1)), (9, (0.9, 0.9, 0.9)), (12, (1.16, 1.16, 1.16), "snap"), (A, (1.1, 1.1, 1.1)), (33, (1, 1, 1), "io")))
    robe(c, 1.2, flare=lambda t: 10 * ek(t, 11, 13, 16, 30, "snap"), drag=lambda t: -4 * ek(t, 11, 13, 16, 30, "snap"))
    mantle(c, 1.2, lift=lambda t: (-6 * ek(t, 11, 13, 16, 30, "snap"), -4 * ek(t, 11, 14, 17, 31, "snap")))
    return finish(c)


def anim_eclipse():
    """eclipse 16+46+16 = 78 (stage 2 on), strikes on 16, 31, 46, 61: both arms rise wide, the staff held out, as its moon
    rises out of the halo, comes forward and falls over its sun (0-15); on 16 it sweeps its arms down and drives its staff
    down as the darkness falls and the first pillar strikes; drives the staff down again on each strike; its moon leaves
    the sun again (62-75), back to rest by 78."""
    c = attack_clip("eclipse", 16, 46, 16, ends=(4, 74))
    S = beat("attack.eclipse", "strikes", (16, 31, 46, 61))
    c.rot("left_arm", K((0, (0, 0, 0)), (10, (-22, 0, -108), "io"), (14, (-26, 0, -114)), (S[0], (-38, 0, -42), "snap"),
                        (S[-1] + 2, (-36, 0, -40)), (78, (0, 0, 0), "io")))
    c.rot("left_forearm", K((0, (0, 0, 0)), (10, (12, 0, 0)), (14, (14, 0, 0)), (S[0], (-46, 0, 0), "snap"), (S[-1] + 2, (-44, 0, 0)),
                            (78, (0, 0, 0), "io")))
    arm = [(0, (0, 0, 0)), (10, (-22, 0, 100), "io"), (14, (-24, 0, 104)), (S[0], (-34, 0, 36), "snap")]
    st = [(0, (0, 0, 0)), (10, (0, 0, -14), "io"), (14, (0, 0, -16)), (S[0], (6, 0, -4), "snap")]
    drop = [(0, 0.0), (14, 0.0), (S[0], 2.2, "snap")]
    tor = [(0, (0, 0, 0)), (10, (-9, 0, 0)), (14, (-11, 0, 0)), (S[0], (12, 0, 0), "snap")]
    for s in S[1:]:
        arm += [(s - 5, (-44, 0, 34), "io"), (s, (-30, 0, 36), "in3")]
        st += [(s - 5, (2, 0, -4), "io"), (s, (8, 0, -4), "in3")]
        drop += [(s - 5, 1.2, "io"), (s, 2.4, "in3")]
        tor += [(s - 5, (8, 0, 0), "io"), (s, (13, 0, 0), "in3")]
    arm += [(S[-1] + 3, (-32, 0, 34)), (78, (0, 0, 0), "io")]
    st += [(S[-1] + 3, (6, 0, -3)), (78, (0, 0, 0), "io")]
    drop += [(S[-1] + 3, 2.0), (78, 0.0, "io")]
    tor += [(S[-1] + 3, (10, 0, 0)), (78, (0, 0, 0), "io")]
    c.rot("right_arm", K(*arm))
    c.rot("right_forearm", K((0, (0, 0, 0)), (10, (24, 0, 0)), (S[0], (-20, 0, 0), "snap"), (S[-1] + 3, (-18, 0, 0)), (78, (0, 0, 0), "io")))
    staff(c, *st)
    dropt = T(*drop)
    c.f("body", "position", lambda t: (0, -float(dropt(t)), 0))
    c.rot("torso", K(*tor))
    c.f("torso", "rotation", lambda t: (tremor(t, S[0], S[0] + 2, S[-1], S[-1] + 4, 0.6, 23), tremor(t, S[0], S[0] + 2, S[-1], S[-1] + 4, 0.4, 17, 1), 0))
    c.rot("neck", K((0, (0, 0, 0)), (10, (-15, 0, 0)), (14, (-16, 0, 0)), (S[0], (8, 0, 0), "snap"), (S[-1] + 3, (7, 0, 0)), (78, (0, 0, 0), "io")))
    # its moon rises out from between the halo's layers, comes forward and falls over the sun; leaves it again at the end
    c.pos("eclipse", K((0, (0, 0, 0)), (3, (0, 0, 0)), (9, (0, 30, 0), "io"), (11, (0, 30, -1.6), "io"), (15, (0, 0, -1.6), "in"),
                       (S[-1] + 1, (0, 0, -1.6)), (67, (0, 30, -1.6), "out"), (69, (0, 30, 0)), (75, (0, 0, 0), "io"), (78, (0, 0, 0))))
    c.scl("halo_mount", K((0, (1, 1, 1)), (10, (1.1, 1.1, 1.1)), (15, (1.1, 1.1, 1.1)), (S[0], (1.3, 1.3, 1.3), "snap"), (S[0] + 6, (1.16, 1.16, 1.16)),
                          (S[-1] + 3, (1.16, 1.16, 1.16)), (78, (1, 1, 1), "io")))
    c.pos("halo_mount", K((0, (0, 0, 0)), (10, (0, 1.0, 0)), (15, (0, 1.0, 0)), (S[0], (0, 0.2, 0), "snap"), (78, (0, 0, 0))))
    robe(c, 1.4, 2, flare=lambda t: 2 * ek(t, 2, 10, 14, 16) + sum(12 * ek(t, s - 1, s + 1, s + 3, s + 12, "snap") for s in S))
    mantle(c, 1.4, 2, lift=lambda t: (sum(10 * ek(t, s - 1, s + 2, s + 4, s + 12, "snap") for s in S),
                                      sum(10 * ek(t, s, s + 3, s + 5, s + 13, "snap") for s in S)))
    return finish(c)


def anim_sunspear_volley():
    """sunspear_volley 18+15+16 = 49 (stage 2 on): the spears leave on 14, 17, 20, 23, 26 (they land 4 ticks later, left to
    right): the staff swung up and back to its left, coiled (0-10), then one sweep of the staff from its left to its right,
    pointing ahead along the fan of warning lines, flicking a spear off at each line; follow-through (26-30), back to rest
    33-49."""
    c = attack_clip("sunspear_volley", 18, 15, 16, ends=(4, 45))
    TH = beat("attack.sunspear_volley", "throws", (14, 17, 20, 23, 26))
    beat("attack.sunspear_volley", "hits", (18, 21, 24, 27, 30))
    dirs = [(0.75, 0.05, -0.65), (0.38, 0.0, -0.92), (0.0, -0.04, -1.0), (-0.38, 0.0, -0.92), (-0.75, 0.05, -0.65)]
    keys = [(0, (0, 1, 0)), (10, (0.5, 0.75, 0.4), "io"), (12, (0.55, 0.72, 0.4))]
    keys += [(at, d, "lin" if k else "snap") for k, (at, d) in enumerate(zip(TH, dirs))]
    keys += [(30, (-0.86, 0.2, -0.45), "out"), (40, (-0.3, 0.8, -0.5), "io"), (49, (0, 1, 0), "io")]
    staff_dir(c, *keys)
    c.f("staff", "rotation", lambda t: (sum(5 * ek(t, a - 1, a, a, a + 2) for a in TH), 0, 0))
    arms = [(-80, -34, -14), (-80, -16, 2), (-80, 0, 16), (-80, 14, 30), (-78, 26, 42)]
    ak = [(0, (0, 0, 0)), (10, (-118, -30, -20), "io"), (12, (-120, -30, -21))]
    ak += [(at, a, "lin" if k else "snap") for k, (at, a) in enumerate(zip(TH, arms))]
    ak += [(30, (-70, 30, 46), "out"), (49, (0, 0, 0), "io")]
    c.rot("right_arm", K(*ak))
    c.rot("right_forearm", K((0, (0, 0, 0)), (10, (-40, 0, 0)), (TH[0], (-10, 0, 0), "snap"), (30, (-8, 0, 0)), (49, (0, 0, 0), "io")))
    c.rot("torso", K((0, (0, 0, 0)), (10, (-6, -22, 0), "io"), (12, (-6, -23, 0)), (TH[0], (4, -18, 0), "snap"), (TH[2], (6, 0, 0)),
                     (TH[-1], (6, 20, 0)), (30, (4, 24, 0), "out"), (49, (0, 0, 0), "io")))
    c.pos("body", K((0, (0, 0, 0)), (10, (0, -0.8, 0.8), "io"), (TH[0], (0, -1.6, -1.0), "snap"), (TH[-1], (0, -1.8, -1.2)),
                    (30, (0, -1.6, -1.0)), (49, (0, 0, 0), "io")))
    c.rot("left_arm", K((0, (0, 0, 0)), (10, (-30, 0, -50), "io"), (TH[0], (-20, 0, -40), "snap"), (TH[-1], (-36, 0, -30)),
                        (30, (-30, 0, -32)), (49, (0, 0, 0), "io")))
    c.rot("left_forearm", K((0, (0, 0, 0)), (10, (-24, 0, 0)), (30, (-20, 0, 0)), (49, (0, 0, 0), "io")))
    c.rot("neck", K((0, (0, 0, 0)), (10, (-4, 8, 0)), (TH[0], (4, 8, 0), "snap"), (TH[-1], (4, -8, 0)), (49, (0, 0, 0), "io")))
    c.scl("halo_mount", K((0, (1, 1, 1)), (12, (1.1, 1.1, 1.1)), (TH[0], (1.2, 1.2, 1.2), "snap"), (30, (1.12, 1.12, 1.12)), (49, (1, 1, 1), "io")))
    robe(c, 1.3, flare=lambda t: 9 * ek(t, TH[0] - 1, TH[0] + 1, 30, 46, "snap"),
         extra=lambda th, t: (0, 0, -8 * ek(t, TH[0], TH[2], TH[-1], 40) * math.cos(math.radians(th))))
    mantle(c, 1.3, lift=lambda t: (9 * ek(t, TH[0] - 1, TH[0] + 2, 30, 46, "snap"), 11 * ek(t, TH[0], TH[0] + 3, 31, 47, "snap")))
    return finish(c)


def anim_solar_wind():
    """solar_wind 16+4+18 = 38 (stage 2 on, its gap breaker): the staff brought across its chest in both hands, crouched
    and leaning back, the robe drawn in (0-12), trembling (12-16), thrust forward like a bar on 16, lunging into it, the
    robe and mantle blown back, the halo flaring; held through ACTIVE, back to rest 20-38."""
    c = attack_clip("solar_wind", 16, 4, 18, ends=(4, 34))
    staff_dir(c, (0, (0, 1, 0)), (10, (0.97, 0.15, 0.2), "io"), (14, (0.98, 0.12, 0.18)), (16, (0.99, 0.05, -0.1), "snap"),
              (20, (0.99, 0.08, -0.1)), (30, (0.4, 0.9, 0.0), "io"), (38, (0, 1, 0), "io"))
    c.rot("right_arm", K((0, (0, 0, 0)), (10, (-48, -26, -8), "io"), (14, (-50, -27, -9)), (16, (-86, -12, 0), "snap"),
                         (20, (-84, -12, 0)), (38, (0, 0, 0), "io")))
    c.rot("right_forearm", K((0, (0, 0, 0)), (10, (-62, 0, 0)), (14, (-64, 0, 0)), (16, (-8, 0, 0), "snap"), (20, (-8, 0, 0)), (38, (0, 0, 0), "io")))
    c.rot("left_arm", K((0, (0, 0, 0)), (10, (-50, 24, 10), "io"), (14, (-52, 25, 11)), (16, (-86, 12, 2), "snap"),
                        (20, (-84, 12, 2)), (38, (0, 0, 0), "io")))
    c.rot("left_forearm", K((0, (0, 0, 0)), (10, (-58, 0, 0)), (14, (-60, 0, 0)), (16, (-8, 0, 0), "snap"), (20, (-8, 0, 0)), (38, (0, 0, 0), "io")))
    c.pos("body", K((0, (0, 0, 0)), (10, (0, -2.4, 1.6), "io"), (14, (0, -2.6, 1.7)), (16, (0, -1.0, -2.2), "snap"), (20, (0, -1.0, -2.0)),
                    (38, (0, 0, 0), "io")))
    c.rot("torso", K((0, (0, 0, 0)), (10, (-10, 0, 0), "io"), (14, (-11, 0, 0)), (16, (12, 0, 0), "snap"), (20, (11, 0, 0)), (38, (0, 0, 0), "io")))
    c.f("torso", "rotation", lambda t: (tremor(t, 8, 12, 14, 16, 0.9, 24), tremor(t, 8, 12, 14, 16, 0.6, 20, 2), 0))
    c.rot("neck", K((0, (0, 0, 0)), (10, (6, 0, 0)), (14, (7, 0, 0)), (16, (-6, 0, 0), "snap"), (38, (0, 0, 0), "io")))
    c.pos("halo_mount", K((0, (0, 0, 0)), (10, (0, -0.8, 0.8)), (16, (0, 0.8, -0.6), "snap"), (38, (0, 0, 0), "io")))
    c.scl("halo_mount", K((0, (1, 1, 1)), (10, (0.85, 0.85, 0.85)), (14, (0.84, 0.84, 0.84)), (16, (1.35, 1.35, 1.35), "snap"),
                          (20, (1.28, 1.28, 1.28)), (38, (1, 1, 1), "io")))
    robe(c, 1.3, flare=lambda t: -4 * ek(t, 2, 10, 14, 16) + 12 * ek(t, 15, 17, 20, 34, "snap"),
         drag=lambda t: 16 * ek(t, 15, 17, 20, 34, "snap"))
    mantle(c, 1.3, lift=lambda t: (26 * ek(t, 15, 17, 21, 36, "snap"), 24 * ek(t, 16, 18, 22, 37, "snap")))
    return finish(c)


def anim_supernova():
    """supernova 60+4+20 = 84 (stage 3, the ultimate): it rises off the ground (its feet hanging) and spreads its arms and
    staff wide as it charges, trembling harder and harder, its halo swelling and spinning ever faster (12-58); on 60 it
    slams down, crouched, arms swept forward, the halo flashing; back to rest 64-84."""
    c = attack_clip("supernova", 60, 4, 20, ends=(4, 80))
    lev = T((0, 0.0), (12, 0.0), (48, 4.5, "io"), (58, 4.8), (60, -2.6, "in3"), (66, -2.0), (84, 0.0, "io"))
    c.f("body", "position", lambda t: (0, float(lev(t)), 0))
    hang = lambda t: float(sh.fx.smoothstep(0.6, 3.6, float(lev(t))))

    def feet(t):
        up = max(0.0, float(lev(t)))
        h = hang(t)
        out = {}
        for k, (_, nm) in enumerate(SIDES):
            out[nm] = ((0.0, up + 1.5 * h, 2.4 * h + 0.6 * k * h), (30.0 * h, 0.0, 0.0))
        return out
    c.rot("torso", K((0, (0, 0, 0)), (12, (7, 0, 0)), (48, (-12, 0, 0), "io"), (58, (-15, 0, 0)), (60, (20, 0, 0), "in3"),
                     (66, (17, 0, 0)), (84, (0, 0, 0), "io")))
    c.f("torso", "rotation", lambda t: (sh.shake_up(t, tk(12), tk(60), 1.6, 23), sh.shake_up(t, tk(12), tk(60), 1.2, 19, 2),
                                        sh.shake_up(t, tk(12), tk(60), 0.8, 29, 5)))
    c.rot("neck", K((0, (0, 0, 0)), (12, (6, 0, 0)), (48, (-15, 0, 0)), (58, (-18, 0, 0)), (60, (12, 0, 0), "in3"), (84, (0, 0, 0), "io")))
    c.rot("left_arm", K((0, (0, 0, 0)), (12, (-34, 0, 12)), (48, (-30, 0, -98), "io"), (58, (-34, 0, -104)), (60, (-62, 0, -18), "in3"),
                        (66, (-58, 0, -16)), (84, (0, 0, 0), "io")))
    c.rot("left_forearm", K((0, (0, 0, 0)), (12, (-52, 0, 0)), (48, (16, 0, 0)), (60, (22, 0, 0), "in3"), (66, (20, 0, 0)), (84, (0, 0, 0))))
    c.rot("right_arm", K((0, (0, 0, 0)), (12, (-28, 0, -8)), (48, (-30, 0, 90), "io"), (58, (-34, 0, 96)), (60, (-48, 0, 12), "in3"),
                         (66, (-46, 0, 10)), (84, (0, 0, 0), "io")))
    c.rot("right_forearm", K((0, (0, 0, 0)), (12, (-14, 0, 0)), (48, (26, 0, 0)), (60, (8, 0, 0), "in3"), (84, (0, 0, 0))))
    staff(c, (0, (0, 0, 0)), (12, (0, 0, 0)), (48, (0, 0, -12)), (58, (0, 0, -14)), (60, (16, 0, 0), "in3"), (66, (14, 0, 0)), (84, (0, 0, 0), "io"))
    nova = T((0, 1.0), (12, 1.0), (58, 1.5, "in"), (61, 1.85, "snap"), (72, 1.0, "io"), (84, 1.0))
    c.f("halo_mount", "scale", lambda t: (float(nova(t)) + (0.04 * math.sin(TAU * 9 * t) * (t - tk(12)) / tk(46) if tk(12) < t < tk(58) else 0.0),) * 3)
    c.pos("halo_mount", K((0, (0, 0, 0)), (12, (0, 0, 0)), (58, (0, 3.0, 1.5), "io"), (60, (0, -0.5, 0.5), "in3"), (84, (0, 0, 0), "io")))
    c.f("halo_mount", "position", lambda t: (sh.shake_up(t, tk(12), tk(60), 0.55, 31), sh.shake_up(t, tk(12), tk(60), 0.55, 27, 3), 0))
    c.f("halo_mount", "rotation", lambda t: (0, 0, sh.shake_up(t, tk(12), tk(60), 2.0, 13, 7)))
    charge = lambda t: ease("io", (t - tk(12)) / tk(48)) if tk(12) < t < tk(60) else 0.0
    robe(c, 1.4, 4, flare=lambda t: 16 * charge(t) + sh.flutter(t, 3.5 * charge(t), 7.0) + 26 * ek(t, 59, 60, 63, 80, "snap", "io"))
    mantle(c, 1.4, 4, lift=lambda t: (24 * charge(t) + sh.flutter(t, 4 * charge(t), 6.0, 0.5) + 20 * ek(t, 59, 61, 64, 82, "snap"),
                                      16 * charge(t) + sh.flutter(t, 6 * charge(t), 6.0, 1.4) + 18 * ek(t, 60, 62, 65, 84, "snap")))
    return finish(c, feet=feet)


def anim_heliacal_rise():
    """heliacal_rise 20+119+20 = 159 (stage 3, its gap closer; the server lifts it from 6 to 20, holds it 8 blocks up and
    brings it down from 122 to its landing on 136): crouches (0-6), springs up, the staff raised high, its feet leaving
    the ground and hanging (6-20); hovering, it flings fire down at each wave of the rain (20, 42, 64, 86, 108), the staff
    swung down at the ground and raised again; holds the staff ready as it comes down, its feet reaching for the ground
    (122-136); lands crouched on 136, the staff struck down; back to rest 139-159."""
    c = attack_clip("heliacal_rise", 20, 119, 20, ends=(4, 155))
    RISE = beat("attack.heliacal_rise", "rise", (6,))[0]
    WAVES = beat("attack.heliacal_rise", "waves", (20, 42, 64, 86, 108))
    D = beat("attack.heliacal_rise", "descend", (122,))[0]
    LAND = beat("attack.heliacal_rise", "land", (136,))[0]
    c.pos("body", K((0, (0, 0, 0)), (RISE, (0, -3.5, 0.4), "io"), (RISE + 5, (0, 0, 0), "out"), (D, (0, 0, 0)), (LAND, (0, 0, 0)),
                    (LAND + 3, (0, -4.0, -0.6), "out"), (LAND + 6, (0, -3.6, -0.5)), (159, (0, 0, 0), "io")))
    hover = lambda t: ek(t, RISE + 2, RISE + 10, D, LAND, "io", "in")
    c.f("body", "rotation", lambda t: (6 * hover(t) * ek(t, RISE, RISE + 12, D - 6, D + 4) - 6 * ek(t, D, D + 6, LAND - 3, LAND + 2), 0,
                                       1.2 * math.sin(TAU * (t - tk(RISE)) / 2.2) * hover(t)))
    hang = lambda t: ek(t, RISE, RISE + 6, D + 4, LAND, "io", "io")
    sway = lambda t: 0.8 * math.sin(TAU * (t - tk(RISE)) / 1.7) * hang(t)
    feet = dangle_feet(hang, lift=2.6, back=2.6, toe=34.0, sway=sway)
    # the staff and the free arm: raised high on the way up, a fling down at each wave, raised again between them
    up_arm, fling_arm = (-160, 0, 8), (-74, 0, 10)
    arm = [(0, (0, 0, 0)), (RISE, (-30, 0, 6), "io"), (14, up_arm, "out")]
    st = [(0, (0, 0, 0)), (RISE, (6, 0, 0), "io"), (14, (-8, 0, 0), "out")]
    larm = [(0, (0, 0, 0)), (RISE, (20, 0, -14), "io"), (14, (-140, 0, -24), "out")]
    tor = [(0, (0, 0, 0)), (RISE, (10, 0, 0), "io"), (14, (-10, 0, 0), "out")]
    for w in WAVES:
        if w - 6 > 14:
            arm.append((w - 6, up_arm, "io"))
            st.append((w - 6, (-10, 0, 0), "io"))
            larm.append((w - 6, (-140, 0, -24), "io"))
            tor.append((w - 6, (-10, 0, 0), "io"))
        arm += [(w, fling_arm, "snap"), (w + 6, (-84, 0, 10))]
        st += [(w, (115, 0, 0), "snap"), (w + 6, (100, 0, 0))]
        larm += [(w, (-40, 0, -64), "snap"), (w + 6, (-46, 0, -58))]
        tor += [(w, (14, 0, 0), "snap"), (w + 6, (12, 0, 0))]
    arm += [(D, (-62, 0, 8), "io"), (LAND, (-56, 0, 8)), (LAND + 3, (-32, 0, 6), "in3"), (159, (0, 0, 0), "io")]
    st += [(D, (34, 0, 0), "io"), (LAND, (30, 0, 0)), (LAND + 3, (4, 0, 0), "in3"), (159, (0, 0, 0), "io")]
    larm += [(D, (-30, 0, -40), "io"), (LAND, (-34, 0, -44)), (LAND + 3, (-20, 0, -50), "in3"), (159, (0, 0, 0), "io")]
    tor += [(D, (-6, 0, 0), "io"), (LAND, (-4, 0, 0)), (LAND + 3, (16, 0, 0), "in3"), (LAND + 6, (14, 0, 0)), (159, (0, 0, 0), "io")]
    c.rot("right_arm", K(*arm))
    c.rot("right_forearm", K((0, (0, 0, 0)), (RISE, (-20, 0, 0)), (14, (16, 0, 0)), (D, (-6, 0, 0)), (LAND + 3, (-4, 0, 0)), (159, (0, 0, 0), "io")))
    staff(c, *st)
    c.rot("left_arm", K(*larm))
    c.rot("left_forearm", K((0, (0, 0, 0)), (RISE, (-40, 0, 0)), (14, (-10, 0, 0)), (LAND + 3, (-20, 0, 0)), (159, (0, 0, 0), "io")))
    c.rot("torso", K(*tor))
    c.rot("neck", K((0, (0, 0, 0)), (RISE, (6, 0, 0)), (14, (-8, 0, 0)), (24, (10, 0, 0)), (D, (10, 0, 0)), (LAND, (4, 0, 0)),
                    (LAND + 3, (10, 0, 0)), (159, (0, 0, 0), "io")))
    c.scl("halo_mount", K((0, (1, 1, 1)), (RISE, (0.9, 0.9, 0.9)), (14, (1.25, 1.25, 1.25), "out"),
                          *[x for w in WAVES for x in ((w, (1.35, 1.35, 1.35), "snap"), (w + 8, (1.2, 1.2, 1.2)))],
                          (LAND, (1.15, 1.15, 1.15)), (LAND + 3, (1.35, 1.35, 1.35), "snap"), (159, (1, 1, 1), "io")))
    c.pos("halo_mount", K((0, (0, 0, 0)), (RISE, (0, -1.0, 0.4)), (14, (0, 1.5, 0.4), "out"), (D, (0, 1.5, 0.4)), (LAND + 3, (0, -0.4, 0)),
                          (159, (0, 0, 0), "io")))
    robe(c, 1.5, 4, flare=lambda t: -6 * ek(t, RISE, RISE + 2, RISE + 6, RISE + 12) + 8 * hang(t) + sh.flutter(t, 3 * hang(t), 5.0)
         + 14 * ek(t, D, D + 6, LAND, LAND + 2) + 18 * ek(t, LAND, LAND + 2, LAND + 4, 155, "snap", "io"))
    mantle(c, 1.5, 4, lift=lambda t: (-8 * ek(t, RISE, RISE + 3, RISE + 6, RISE + 12) + 6 * hang(t) + 18 * ek(t, D, D + 6, LAND, LAND + 3),
                                      -10 * ek(t, RISE, RISE + 3, RISE + 7, RISE + 13) + 10 * hang(t) + 22 * ek(t, D, D + 7, LAND, LAND + 4)))
    return finish(c, feet=feet)


# ------------------------------------------------------------------------------------------------ scenes

def anim_stagger():
    """stagger (50): knocked back, the staff wobbling out, the halo knocked askew (0-4), sags onto its staff, knees
    giving, its free hand at its chest, head hanging, the halo tilted and flickering (4-12), hangs there, swaying (12-38),
    straightens back up (38-50, on the base pose at 50)."""
    assert TIMINGS.scene("stagger") == 50, "stagger: authored for 50 ticks"
    c = Clip("stagger", tk(TIMINGS.scene("stagger")))
    sag = lambda t: math.sin(TAU * (t - tk(12)) / 0.9) * ek(t, 12, 16, 34, 38)
    c.pos("body", K((0, (0, 0, 0)), (4, (0, -0.6, 1.6), "out"), (12, (0, -3.4, 0.4)), (38, (0, -3.8, 0.4)), (44, (0, -0.4, 0), "out"),
                    (50, (0, 0, 0))))
    c.f("body", "position", lambda t: (0, -0.4 * (sag(t) + 1) * ek(t, 12, 16, 34, 38), 0))
    c.rot("body", K((0, (0, 0, 0)), (4, (-8, 0, 4), "out"), (12, (10, 0, -3)), (38, (9, 0, -3)), (44, (-2, 0, 0), "out"), (50, (0, 0, 0))))
    c.rot("torso", K((0, (0, 0, 0)), (4, (-10, 0, 0), "out"), (12, (14, 0, 4)), (38, (12, 0, 4)), (44, (-2, 0, 0)), (50, (0, 0, 0))))
    c.rot("neck", K((0, (0, 0, 0)), (4, (-12, 0, 0), "out"), (12, (14, 0, 0)), (38, (12, 0, 0)), (44, (-4, 0, 0)), (50, (0, 0, 0))))
    c.rot("head", K((0, (0, 0, 0)), (4, (-14, 0, 0), "out"), (12, (16, -8, 6)), (38, (14, -6, 6)), (43, (-2, 0, 0)), (50, (0, 0, 0))))
    c.f("head", "rotation", lambda t: (2 * sag(t), 5 * math.sin(TAU * (t - tk(18)) / 1.2) * ek(t, 18, 24, 32, 38), 0))
    c.rot("right_arm", K((0, (0, 0, 0)), (4, (-20, 0, 20), "out"), (12, (-36, 0, 6)), (38, (-34, 0, 6)), (44, (-6, 0, 4)), (50, (0, 0, 0))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (4, (10, 0, 0)), (12, (-16, 0, 0)), (38, (-14, 0, 0)), (50, (0, 0, 0))))
    staff(c, (0, (0, 0, 0)), (4, (-8, 0, -12), "out"), (12, (10, 0, -6)), (38, (9, 0, -6)), (44, (0, 0, 0)), (50, (0, 0, 0)))
    c.rot("left_arm", K((0, (0, 0, 0)), (4, (-30, 0, -50), "out"), (12, (-42, 22, 8)), (38, (-40, 22, 8)), (44, (-6, 0, -6)), (50, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (4, (-10, 0, 0)), (12, (-72, 0, 0)), (38, (-70, 0, 0)), (44, (-6, 0, 0)), (50, (0, 0, 0))))
    c.rot("halo_mount", K((0, (0, 0, 0)), (4, (0, 0, 12), "out"), (12, (8, 0, 18)), (38, (6, 0, 16)), (44, (0, 0, -4)), (50, (0, 0, 0))))
    c.pos("halo_mount", K((0, (0, 0, 0)), (4, (0, 0.6, 0)), (12, (0, -1.5, 0.5)), (38, (0, -1.4, 0.5)), (50, (0, 0, 0))))
    c.scl("halo_mount", K((0, (1, 1, 1)), (4, (1.12, 1.12, 1.12), "out"), (12, (0.86, 0.86, 0.86)), (38, (0.88, 0.88, 0.88)),
                          (44, (1.06, 1.06, 1.06), "out"), (50, (1, 1, 1))))
    c.f("halo_mount", "scale", lambda t: (1 + 0.05 * math.sin(t * 37) * ek(t, 12, 14, 34, 38),) * 3)
    robe(c, 1.2, flare=lambda t: 8 * ek(t, 1, 4, 6, 14, "out") + 4 * ek(t, 12, 16, 34, 40), drag=lambda t: -6 * ek(t, 1, 4, 6, 12, "out"))
    mantle(c, 1.2, lift=lambda t: (-8 * ek(t, 1, 4, 6, 12, "out"), -10 * ek(t, 2, 5, 7, 14, "out")))
    return finish(c)


def _transition(c, burst, to, hold_end=44, settle=60, out=4):
    """The common frame of a stage change (70 ticks): from the stage before's base pose (gone by ``out``) through
    ``burst`` (each bone's keys, on top of the rest pose), settling into stage ``to``'s base pose by ``settle`` and
    holding it to the end."""
    if to > 1:
        base(c, to - 1, lambda t: 1.0 - ramp(0, out, "out")(t))
    base(c, to, ramp(hold_end, settle))
    end = TIMINGS.scene("transition", "cinematic")
    for (bone, chan), keys in burst.items():
        rest = (1, 1, 1) if chan == "scale" else (0, 0, 0)
        ks = [(0, rest)] + list(keys) + [(settle, rest, "io"), (end, rest)]
        c.k(bone, chan, K(*ks))


def anim_phase2():
    """phase2 (70): jolted (0-3), gathers itself, crouched, arms drawn in, the halo drawn small, as the ring of fire and
    the sun plates grow (3-12), bursts open on 16, the staff thrust up to the sky, the free arm flung up and out, chest
    and face raised, the halo flaring (Java's burst of light comes on this beat), holds it, blazing (16-44), settles onto
    stage 2's base pose (44-60)."""
    assert TIMINGS.scene("transition", "cinematic") == 70, "phase2: authored for a 70-tick stage change"
    B = TIMINGS.beat("phase", "burst")[0]
    c = Clip("phase2", tk(70))
    trem = lambda t, a=1.0, s=0: tremor(t, B, B + 4, 40, 46, a, 20, s)
    _transition(c, {
        ("body", "position"): [(3, (0, -0.6, 1.4), "out"), (12, (0, -2.8, 0.4)), (B - 2, (0, -3.0, 0.4)), (B, (0, -0.2, 0), "snap"), (44, (0, -0.4, 0))],
        ("torso", "rotation"): [(3, (-6, 0, 0), "out"), (12, (16, 0, 0)), (B - 2, (17, 0, 0)), (B, (-16, 0, 0), "snap"), (44, (-14, 0, 0))],
        ("neck", "rotation"): [(3, (-8, 0, 0)), (12, (14, 0, 0)), (B, (-18, 0, 0), "snap"), (44, (-16, 0, 0))],
        ("head", "rotation"): [(3, (-6, 0, 0)), (12, (12, 0, 0)), (B, (-14, 0, 0), "snap"), (44, (-12, 0, 0))],
        ("left_arm", "rotation"): [(3, (-26, 0, -30), "out"), (12, (-52, -12, 30)), (B - 2, (-54, -12, 31)), (B, (-70, 0, -125), "snap"),
                                   (44, (-66, 0, -120))],
        ("left_forearm", "rotation"): [(12, (-72, 0, 0)), (B - 2, (-74, 0, 0)), (B, (10, 0, 0), "snap"), (44, (8, 0, 0))],
        ("right_arm", "rotation"): [(3, (-10, 0, 14)), (12, (-48, 12, -26)), (B - 2, (-50, 12, -27)), (B, (-162, 0, 24), "snap"), (44, (-158, 0, 22))],
        ("right_forearm", "rotation"): [(12, (-30, 0, 0)), (B, (18, 0, 0), "snap"), (44, (16, 0, 0))],
        ("halo_mount", "scale"): [(3, (1.08, 1.08, 1.08)), (12, (0.8, 0.8, 0.8)), (B - 2, (0.78, 0.78, 0.78)), (B, (1.5, 1.5, 1.5), "snap"),
                                  (44, (1.36, 1.36, 1.36))],
        ("halo_mount", "position"): [(12, (0, -1.2, 0.5)), (B, (0, 2.5, 0.5), "snap"), (44, (0, 2.2, 0.5))],
    }, 1)
    staff(c, (0, (0, 0, 0)), (12, (-6, 0, 6)), (B - 2, (-6, 0, 7)), (B, (-4, 0, -4), "snap"), (44, (-3, 0, -3)), (60, (0, 0, 0), "io"), (70, (0, 0, 0)))
    c.f("torso", "rotation", lambda t: (trem(t, 1.0), trem(t, 0.7, 3), 0))
    c.f("staff", "rotation", lambda t: (trem(t, 0.8, 5), 0, trem(t, 0.6, 7)))
    robe(c, 1.3, flare=lambda t: -3 * ek(t, 3, 12, B - 2, B) + 20 * ek(t, B - 1, B + 1, 40, 58, "snap", "io") + sh.flutter(t, 3 * ek(t, B, B + 4, 40, 46), 6.0))
    mantle(c, 1.3, lift=lambda t: (20 * ek(t, B - 1, B + 2, 40, 60, "snap"), 18 * ek(t, B, B + 3, 42, 60, "snap")))
    return finish(c)


def anim_phase3():
    """phase3 (70): struck forward (0-4), rears up, arms and staff spread wide, face to the sky, as its wings of light and
    its crown grow (4-11), slams its staff down in both hands on 16, crouched over it, the halo flashing (Java's burst),
    holds it, trembling with power (16-44), settles onto stage 3's base pose (44-60; it starts from stage 2's, struck out of it by 4)."""
    assert TIMINGS.scene("transition", "cinematic") == 70, "phase3: authored for a 70-tick stage change"
    B = TIMINGS.beat("phase", "burst")[0]
    c = Clip("phase3", tk(70))
    trem = lambda t, a=1.0, s=0: tremor(t, B, B + 4, 40, 46, a, 21, s)
    _transition(c, {
        ("body", "position"): [(4, (0, -0.8, -1.0), "snap"), (11, (0, -0.2, 0.6), "out"), (B - 2, (0, 0, 0.8)), (B, (0, -3.0, -1.0), "in3"),
                               (44, (0, -2.6, -0.8))],
        ("torso", "rotation"): [(4, (10, 0, 0), "snap"), (11, (-14, 0, 0), "out"), (B - 2, (-15, 0, 0)), (B, (14, 0, 0), "in3"), (44, (12, 0, 0))],
        ("neck", "rotation"): [(4, (8, 0, 0), "snap"), (11, (-18, 0, 0), "out"), (B, (8, 0, 0), "in3"), (44, (6, 0, 0))],
        ("head", "rotation"): [(4, (6, 0, 0), "snap"), (11, (-18, 0, 0), "out"), (B, (4, 0, 0), "in3"), (44, (2, 0, 0))],
        ("left_arm", "rotation"): [(4, (-10, 0, -20), "snap"), (11, (-30, 0, -118), "out"), (B - 2, (-32, 0, -122)), (B, (-50, 20, 18), "in3"),
                                   (44, (-48, 18, 16))],
        ("left_forearm", "rotation"): [(11, (10, 0, 0)), (B, (-40, 0, 0), "in3"), (44, (-38, 0, 0))],
        ("right_arm", "rotation"): [(4, (-10, 0, 14), "snap"), (11, (-30, 0, 108), "out"), (B - 2, (-32, 0, 112)), (B, (-52, 0, 6), "in3"),
                                    (44, (-50, 0, 6))],
        ("right_forearm", "rotation"): [(11, (10, 0, 0)), (B, (-10, 0, 0), "in3"), (44, (-8, 0, 0))],
        ("halo_mount", "scale"): [(4, (0.92, 0.92, 0.92), "snap"), (11, (1.25, 1.25, 1.25), "out"), (B - 2, (1.2, 1.2, 1.2)), (B + 1, (1.5, 1.5, 1.5), "snap"),
                                  (44, (1.3, 1.3, 1.3))],
        ("halo_mount", "position"): [(11, (0, 2.0, 0.5), "out"), (B, (0, -0.4, 0.2), "in3"), (44, (0, 0, 0.2))],
    }, 2)
    staff(c, (0, (0, 0, 0)), (4, (4, 0, 0), "snap"), (11, (0, 0, -22), "out"), (B - 2, (0, 0, -24)), (B, (6, 0, 0), "in3"), (44, (5, 0, 0)),
          (60, (0, 0, 0), "io"), (70, (0, 0, 0)))
    c.f("torso", "rotation", lambda t: (trem(t, 1.2), trem(t, 0.8, 3), 0))
    c.f("halo_mount", "rotation", lambda t: (0, 0, trem(t, 1.5, 9)))
    robe(c, 1.3, flare=lambda t: 6 * ek(t, 4, 11, 13, B) + 24 * ek(t, B - 1, B + 1, 40, 58, "snap", "io") + sh.flutter(t, 3 * ek(t, B, B + 4, 40, 46), 6.0))
    mantle(c, 1.3, lift=lambda t: (8 * ek(t, 4, 11, 13, B) + 20 * ek(t, B - 1, B + 2, 40, 60, "snap"), 10 * ek(t, 4, 11, 13, B) + 18 * ek(t, B, B + 3, 42, 60, "snap")))
    return finish(c)


def anim_intro():
    """intro (120): kneels before its staff in an eclipse, its moon over its sun, head bowed (0-11); dawn on 12 (the moon
    slides off, the halo flares: Java's light), it lifts its head and rises (16-28), lifts its staff and strikes it on the
    ground on 30 (Java's ring of fire; the clip shows it on scene tick 36, ``lead_scene`` behind, before the veterans'
    40-tick cut), standing on the base pose by 40; raises its staff
    to the sky and proclaims, its free hand open, the halo blazing (44-70, Java's blaze on 70), holds it (70-96) and
    lowers it again (96-112, the base pose by 112)."""
    assert (TIMINGS.scene("intro", "cinematic"), TIMINGS.scene("intro", "veteran")) == (120, 40), "intro: authored for 120 / 40"
    DAWN = TIMINGS.beat("intro", "dawn")[0]
    PLANT = TIMINGS.beat("intro", "plant")[0]
    PRO = TIMINGS.beat("intro", "proclaim")[0]
    assert DAWN + 16 < PLANT and TIMINGS.scene_tick("intro", "veteran", PLANT + 3) < TIMINGS.scene("intro", "veteran"), \
        "intro: it must rise and strike its staff (and the robe flare up) before the veterans' cut (the clip lags lead_scene)"
    c = Clip("intro", tk(TIMINGS.scene("intro", "cinematic")))
    knelt = T((0, 1.0), (DAWN + 4, 1.0), (DAWN + 16, 0.0, "io"), (120, 0.0))
    kneel = lambda t: float(knelt(t))
    breathe = lambda t: (1 - math.cos(TAU * t / 0.8)) / 2 * ek(t, 0, 2, DAWN - 2, DAWN)
    c.f("body", "position", lambda t: (0, -KNEEL_DROP * kneel(t) - 0.3 * breathe(t), 0))
    c.rot("torso", K((0, (18, 0, 4)), (DAWN, (18, 0, 4)), (DAWN + 4, (6, 0, 2), "out"), (DAWN + 16, (-4, 0, 0), "io"), (PLANT - 4, (-6, 0, 0)),
                     (PLANT, (6, 0, 0), "in3"), (40, (0, 0, 0), "io"), (44, (0, 0, 0)), (PRO - 4, (-10, 0, 0), "io"), (PRO, (-12, 0, 0), "out"),
                     (96, (-11, 0, 0)), (112, (0, 0, 0), "io"), (120, (0, 0, 0))))
    c.rot("neck", K((0, (22, 0, 0)), (DAWN, (22, 0, 0)), (DAWN + 4, (0, 0, 0), "out"), (DAWN + 16, (-6, 0, 0)), (PLANT, (6, 0, 0), "in3"),
                    (40, (0, 0, 0), "io"), (44, (0, 0, 0)), (PRO, (-12, 0, 0), "out"), (96, (-12, 0, 0)), (112, (0, 0, 0), "io"), (120, (0, 0, 0))))
    c.rot("head", K((0, (14, 0, 0)), (DAWN, (14, 0, 0)), (DAWN + 4, (-10, 0, 0), "out"), (DAWN + 16, (-4, 0, 0)), (PLANT, (4, 0, 0), "in3"),
                    (40, (0, 0, 0), "io"), (44, (0, 0, 0)), (PRO, (-10, 0, 0), "out"), (96, (-10, 0, 0)), (112, (0, 0, 0), "io"), (120, (0, 0, 0))))
    # the staff hand: holding it planted beside it while it kneels, lifting it as it stands, the strike, raised to the sky
    c.rot("right_arm", K((0, (-56, 0, 2)), (DAWN, (-56, 0, 2)), (DAWN + 16, (-24, 0, 4), "io"), (PLANT - 4, (-44, 0, 8), "io"),
                         (PLANT, (-10, 0, 4), "in3"), (40, (0, 0, 0), "io"), (44, (0, 0, 0)), (PRO - 4, (-150, 0, 20), "io"),
                         (PRO, (-160, 0, 24), "out"), (96, (-158, 0, 22)), (112, (0, 0, 0), "io"), (120, (0, 0, 0))))
    c.rot("right_forearm", K((0, (-20, 0, 0)), (DAWN, (-20, 0, 0)), (DAWN + 16, (-10, 0, 0)), (PLANT - 4, (-20, 0, 0)), (PLANT, (0, 0, 0), "in3"),
                             (40, (0, 0, 0), "io"), (44, (0, 0, 0)), (PRO, (20, 0, 0), "out"), (96, (18, 0, 0)), (112, (0, 0, 0), "io"), (120, (0, 0, 0))))
    staff(c, (0, (8, 0, 2)), (DAWN, (8, 0, 2)), (DAWN + 16, (2, 0, 0), "io"), (PLANT - 4, (-4, 0, 0)), (PLANT, (0, 0, 0), "in3"),
          (40, (0, 0, 0)), (44, (0, 0, 0)), (PRO, (0, 0, -4), "out"), (96, (0, 0, -3)), (112, (0, 0, 0), "io"), (120, (0, 0, 0)))
    c.rot("left_arm", K((0, (12, 0, 4)), (DAWN, (12, 0, 4)), (DAWN + 16, (-6, 0, -10), "io"), (PLANT, (-14, 0, -18), "in3"),
                        (40, (0, 0, 0), "io"), (44, (0, 0, 0)), (PRO, (-50, 0, -115), "out"), (96, (-48, 0, -110)), (112, (0, 0, 0), "io"),
                        (120, (0, 0, 0))))
    c.rot("left_forearm", K((0, (12, 0, 0)), (DAWN, (12, 0, 0)), (DAWN + 16, (-12, 0, 0)), (40, (0, 0, 0), "io"), (44, (0, 0, 0)),
                            (PRO, (8, 0, 0), "out"), (96, (6, 0, 0)), (112, (0, 0, 0), "io"), (120, (0, 0, 0))))
    # the eclipse at its back: its moon over its sun until dawn, then away behind the halo again
    c.pos("eclipse", K((0, (0, 0, -1.6)), (DAWN, (0, 0, -1.6)), (DAWN + 4, (0, 30, -1.6), "out"), (DAWN + 5, (0, 30, 0)),
                       (DAWN + 10, (0, 0, 0), "io"), (120, (0, 0, 0))))
    c.scl("halo_mount", K((0, (0.86, 0.86, 0.86)), (DAWN, (0.86, 0.86, 0.86)), (DAWN + 2, (1.35, 1.35, 1.35), "snap"), (DAWN + 12, (1.1, 1.1, 1.1)),
                          (PLANT + 1, (1.22, 1.22, 1.22), "snap"), (40, (1, 1, 1), "io"), (44, (1, 1, 1)), (PRO, (1.4, 1.4, 1.4), "out"),
                          (96, (1.32, 1.32, 1.32)), (112, (1, 1, 1), "io"), (120, (1, 1, 1))))
    c.pos("halo_mount", K((0, (0, -1.0, 0.6)), (DAWN, (0, -1.0, 0.6)), (DAWN + 2, (0, 1.2, 0.4), "snap"), (40, (0, 0, 0), "io"), (44, (0, 0, 0)),
                          (PRO, (0, 2.0, 0.5), "out"), (96, (0, 1.8, 0.5)), (112, (0, 0, 0), "io"), (120, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (tremor(t, PRO, PRO + 4, 92, 98, 0.7, 21), tremor(t, PRO, PRO + 4, 92, 98, 0.5, 17, 2), 0))
    pool = lambda th: 14.0 if abs(th) <= 45 else (4.0 if abs(th) == 90 else 10.0)
    robe(c, 1.2, 2, flare=lambda t: 10 * ek(t, DAWN + 1, DAWN + 3, DAWN + 6, DAWN + 16, "snap") + 8 * ek(t, PLANT - 1, PLANT + 1, PLANT + 3, 40, "snap")
         + 6 * ek(t, PRO - 10, PRO, 96, 112), extra=lambda th, t: sh.flare_rot(th, pool(th) * kneel(t)))
    for nm in ROBE:
        c.f(nm, "scale", lambda t: (1.0, 1.0 - 0.4 * kneel(t), 1.0))
    mantle(c, 1.2, 2, lift=lambda t: (-17 * kneel(t) + 10 * ek(t, DAWN + 1, DAWN + 3, DAWN + 6, DAWN + 16, "snap") + 8 * ek(t, PRO - 10, PRO, 96, 112),
                                      54 * kneel(t) + 8 * ek(t, PRO - 10, PRO, 96, 112)))
    return finish(c, feet=kneel_feet(kneel), guard=False, ends="end")     # it starts knelt: only its end is fixed


# The death's parts in the order they burn out (SunHerald.DEATH_BURNOUT: halo, arms with the staff, head, robe, body)
# and the point of each that its embers come from (bind space on its bone): the halo's middle, the right hand round the
# staff, the head's middle, the robe's middle, the chest.
EMBER_PARTS = [("halo_mount", sh.HALO_C), ("right_forearm", (-11.5, 21.5, 0.3)), ("head", (0.0, 51.0, 0.8)), ("body", (0.0, 16.0, 0.3)),
               ("torso", (0.0, 36.0, 0.3))]


def burn_ticks():
    """Ticks each part takes to burn away in the death, from its beat (SunHerald.DEATH_BURN, through the timings' "gone"
    beats): one for every part, asserted."""
    burnout, gone = TIMINGS.beat("death", "burnout"), TIMINGS.beat("death", "gone")
    assert len(burnout) == len(gone) == len(EMBER_PARTS), (burnout, gone)
    burns = {g - b for b, g in zip(burnout, gone)}
    assert len(burns) == 1 and min(burns) > 0, f"death: every part burns away as fast (SunHerald.DEATH_BURN): {burnout} -> {gone}"
    return burns.pop()


BURN = burn_ticks()


def anim_death():
    """death (140, held): reels from the blow, the staff swinging out, its free hand flung back (0-6), staggers, its hand
    at its chest, the halo flickering (6-30), sinks onto its knees leaning on its staff (30-44: knees down on 44, Java's
    ring of ash), head bowed; its moon rises out of the halo and slides over its sun (48-66: the eclipse, Java's light
    going out), it lifts its face to the sky one last time (70-78) and bows again; then it burns out part by part (Java's
    embers on each beat, from where the timings' ember points are): its halo, its arms and staff, its head, its robe and
    mantle, its body, each gone within a few ticks. Gone by about 118, removed at 140."""
    assert TIMINGS.scene("death", "cinematic") == 140, "death: authored for 140 ticks"
    c = Clip("death", tk(TIMINGS.scene("death", "cinematic")), loop="hold")
    BL = TIMINGS.beat("death", "blow")[0]
    KN = TIMINGS.beat("death", "kneel")[0]
    EC = TIMINGS.beat("death", "eclipse")[0]
    BO = TIMINGS.beat("death", "burnout")
    assert BL < 6 and 30 < KN < EC - 16 and EC + 20 < BO[0] and len(BO) == 5 and BO[-1] + 8 < 140, "death: the beats must fit the clip"
    drop = T((0, 0.0), (BL + 3, 0.0), (20, 0.5), (KN - 14, 1.0), (KN, KNEEL_DROP, "in"), (KN + 2, KNEEL_DROP - 0.6, "out"), (KN + 4, KNEEL_DROP, "in"),
             (140, KNEEL_DROP))
    kneel = lambda t: min(1.0, max(0.0, (float(drop(t)) - 1.0) / (KNEEL_DROP - 1.0)))
    c.f("body", "position", lambda t: (0, -float(drop(t)), 0))
    c.pos("body", K((0, (0, 0, 0)), (BL + 3, (0, 0, 1.2), "out"), (20, (0, 0, 0.6)), (KN, (0, 0, 0)), (140, (0, 0, 0))))
    c.rot("body", K((0, (0, 0, 0)), (BL + 3, (0, 0, 3)), (20, (0, 0, -2)), (KN, (0, 0, 0)), (140, (0, 0, 0))))
    c.rot("torso", K((0, (0, 0, 0)), (BL + 3, (-16, 0, 4), "out"), (20, (-6, 0, 3)), (KN, (14, 0, 4), "io"), (60, (20, 0, 5), "io"),
                     (70, (16, 0, 3)), (78, (4, 0, 2), "io"), (86, (22, 0, 5), "io"), (140, (22, 0, 5))))
    c.f("torso", "rotation", lambda t: (tremor(t, 4, 6, 20, 28, 2.0, 20), tremor(t, 4, 6, 20, 28, 1.6, 17, 2), 0))
    c.rot("neck", K((0, (0, 0, 0)), (BL + 3, (-12, 0, 0), "out"), (24, (-4, 0, 0)), (60, (30, 0, 0), "io"), (70, (26, 0, 0)), (78, (-10, 0, 0), "io"),
                    (86, (30, 0, 0), "io"), (140, (30, 0, 0))))
    c.rot("head", K((0, (0, 0, 0)), (BL + 3, (-12, 0, 0), "out"), (24, (0, 0, 0)), (60, (6, 0, -9), "io"), (70, (6, 0, -8)), (78, (-14, 0, -2), "io"),
                    (86, (8, 0, -9), "io"), (140, (8, 0, -9))))
    # the staff hand: the staff swings out with the blow, then it leans on it, planted ahead of it, as it sinks
    c.rot("right_arm", K((0, (0, 0, 0)), (BL + 3, (-18, 0, 10), "out"), (20, (-10, 0, 4)), (KN, (-56, 0, 2), "io"), (140, (-56, 0, 2))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (BL + 3, (-10, 0, 0)), (KN, (-20, 0, 0)), (140, (-20, 0, 0))))
    staff(c, (0, (0, 0, 0)), (BL + 3, (-6, 0, 5), "out"), (20, (3, 0, -2)), (KN, (8, 0, 2), "io"), (140, (8, 0, 2)))
    # the free hand: flung back, at its chest, on its knee, reaching up a little as it looks up one last time
    c.rot("left_arm", K((0, (0, 0, 0)), (BL + 3, (-26, 0, -34), "out"), (12, (-42, 22, 8)), (28, (-40, 22, 8)), (KN, (12, 0, 4), "io"),
                        (70, (10, 0, 2)), (78, (-36, 0, -14), "io"), (86, (12, 0, 4), "io"), (140, (12, 0, 4))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (BL + 3, (-30, 0, 0)), (12, (-72, 0, 0)), (28, (-70, 0, 0)), (KN, (12, 0, 0)), (78, (-20, 0, 0)),
                            (86, (12, 0, 0)), (140, (12, 0, 0))))
    # the sun dies: the halo falters, the moon covers it, it sinks and tilts
    c.pos("eclipse", K((0, (0, 0, 0)), (KN + 4, (0, 0, 0)), (EC - 10, (0, 30, 0), "io"), (EC - 8, (0, 30, -1.6), "io"), (EC, (0, 0, -1.6), "in"),
                       (140, (0, 0, -1.6))))
    c.pos("halo_mount", K((0, (0, 0, 0)), (BL + 3, (0, 1.0, 0)), (KN, (0, -1.0, 0.3)), (EC + 10, (0, -3.0, 0.6), "io"), (140, (0, -3.0, 0.6))))
    c.rot("halo_mount", K((0, (0, 0, 0)), (BL + 3, (12, 0, 4), "out"), (20, (4, 0, -3)), (KN, (-11, 0, -4), "io"), (EC + 10, (-15, 0, -7), "io"),
                          (140, (-15, 0, -7))))
    c.f("halo_mount", "rotation", lambda t: (0, 0, tremor(t, 2, 4, 20, 30, 3.0, 11)))
    c.scl("halo_mount", K((0, (1, 1, 1)), (BL + 3, (1.12, 1.12, 1.12), "out"), (20, (1.0, 1.0, 1.0)), (EC, (0.9, 0.9, 0.9), "io"), (140, (0.9, 0.9, 0.9))))
    c.f("halo_mount", "scale", lambda t: (1 + 0.06 * math.sin(t * 41) * ek(t, 6, 8, 26, 32),) * 3)
    # the robe pools as it kneels: the panels flare and shorten so the hem stays on the ground
    pool = lambda th: 14.0 if abs(th) <= 45 else (4.0 if abs(th) == 90 else 10.0)
    robe(c, 1.2, flare=lambda t: 3 * ek(t, 0, BL + 3, BL + 4, 18), drag=lambda t: -2 * ek(t, 0, BL + 3, BL + 4, 18),
         extra=lambda th, t: sh.flare_rot(th, pool(th) * kneel(t)))
    for nm in ROBE:
        c.f(nm, "scale", lambda t: (1.0, 1.0 - 0.4 * kneel(t), 1.0))
    mantle(c, 1.2, lift=lambda t: (6 * ek(t, 0, BL + 3, BL + 4, 18) - 17 * kneel(t), 54 * kneel(t)))
    # it burns out part by part: halo, arms (and the staff), head, robe and mantle, body (the torso, then everything)
    gone = lambda t, a: 1.0 if t <= tk(a) else max(0.0, 1 - min(1.0, (t - tk(a)) / tk(BURN)) ** 1.5)
    halo_b, arms_b, head_b, robe_b, body_b = BO
    c.f("halo_mount", "scale", lambda t: (gone(t, halo_b),) * 3)
    for _, nm in SIDES:
        c.f(f"{nm}_arm", "scale", lambda t: (gone(t, arms_b),) * 3)
    c.f("head", "scale", lambda t: (gone(t, head_b),) * 3)
    for nm in ROBE + ["mantle"]:
        c.f(nm, "scale", lambda t: (gone(t, robe_b),) * 3)
    c.f("torso", "scale", lambda t: (gone(t, body_b),) * 3)
    c.f("body", "scale", lambda t: (gone(t, body_b + 2),) * 3)
    return finish(c, feet=kneel_feet(kneel), guard=False, ends="start")   # held on its last frame


def ember_points(c):
    """Each part's ember point on the posed death clip at its burnout beat (model pixels)."""
    BO = TIMINGS.beat("death", "burnout")
    return [rk.world_point(rig(), c, tk(b), bone, p) for (bone, p), b in zip(EMBER_PARTS, BO)]


def ember_check(c):
    """The ember points against Java's (points ember_0 .. ember_4): Java's embers come from where the clip has each part."""
    for k, got in enumerate(ember_points(c)):
        want = np.asarray(TIMINGS.point(f"ember_{k}"), float)
        assert np.linalg.norm(got - want) < 1.0, f"death: ember {k} ({EMBER_PARTS[k][0]}) is at {np.round(got, 1)}, Java has {want}"


def anim_phase_legacy():
    """"phase": the 1.x stage-change clip, kept as the fallback the AI's grounding pulse names (unused: the herald has its
    own anti-air move)."""
    c = sh.anim_phase()
    for b in SPINNING:   # they spin on their own; the pulse, should it ever play, must not unwind them
        c.parts.pop((b, "rotation"), None)
    return c


# ------------------------------------------------------------------------------------------------ the set

def clips():
    death = anim_death()
    ember_check(death)
    return [anim_idle_p(0), anim_idle_p(1), anim_idle_p(2), anim_walk_p(0), anim_walk_p(1), anim_walk_p(2),
            anim_intro(), anim_phase2(), anim_phase3(), death, anim_stagger(), anim_phase_legacy(),
            anim_solar_flare(), anim_sunburst(), anim_corona_ring(), anim_dawn_blade(), anim_skyward_spears(),
            anim_eclipse(), anim_sunspear_volley(), anim_solar_wind(), anim_supernova(), anim_heliacal_rise()]


# Key ticks per clip for the sheets (animkit.sheet) and the stage the clip plays in: an attack's in server ticks (the
# timing table's), shown at the clip tick that plays then; a scene's or loop's in clip ticks.
SHEETS = {
    "idle": (1, "0:base,20:,40:,60:"),
    "idle_p2": (2, "0:base,15:,30:,45:"),
    "idle_p3": (3, "0:base,10:,20:,30:"),
    "walk": (1, "0:base (passing),4:,8:double support,12:,16:passing,20:,24:double support,28:"),
    "walk_p2": (2, "0:base,7:,14:passing,21:"),
    "walk_p3": (3, "0:base,6:,12:passing,18:"),
    "intro": (1, "0:kneels,10:,12:DAWN,16:,24:rising,28:,30:STRIKE,40:veteran end,60:raising,70:PROCLAIM,96:,104:,120:end"),
    "phase2": (2, "0:start,3:jolt,12:gathered,16:BURST,30:,44:hold,52:settling,70:end"),
    "phase3": (3, "0:start,4:struck,11:rears up,16:SLAM,30:,44:hold,52:settling,70:end"),
    "stagger": (1, "0:hit,4:reels,12:sags,26:hanging,40:,44:,50:end"),
    "death": (1, "0:blow,5:reels,16:staggers,36:sinking,44:KNEEL,56:moon rises,66:ECLIPSE,78:looks up,92:halo,96:,98:arms,102:head,106:robe,110:body,118:gone"),
    "attack.solar_flare": (1, "0:start,9:drawn back,12:,14:IMPACT beam,26:,39:beam end,48:,56:end"),
    "attack.sunburst": (1, "0:start,10:,14:gathered,16:,18:IMPACT burst,22:,29:,36:end"),
    "attack.corona_ring": (1, "0:start,8:up,13:drive,16:IMPACT slam,30:,46:,56:ring end,64:,71:end"),
    "attack.dawn_blade": (1, "0:start,10:wound,14:IMPACT sweep 1,18:,23:,27:sweep 2,31:,36:raised,40:sweep 3,48:,59:end"),
    "attack.skyward_spears": (1, "0:start,9:drawn back,12:IMPACT throw,18:arrive,26:,33:end"),
    "attack.eclipse": (2, "0:start,9:moon up,12:,15:covered,16:IMPACT strike 1,26:,31:strike 2,46:strike 3,61:strike 4,68:moon leaves,78:end"),
    "attack.sunspear_volley": (2, "0:start,10:wound,14:spear 1,18:IMPACT,20:spear 3,26:spear 5,30:,40:,49:end"),
    "attack.solar_wind": (2, "0:start,10:gathered,14:,16:IMPACT thrust,20:,28:,38:end"),
    "attack.supernova": (3, "0:start,12:,30:rising,48:charged,58:,60:IMPACT slam,64:,74:,84:end"),
    "attack.heliacal_rise": (3, "0:start,6:crouched,12:,20:IMPACT wave 1,26:,36:,42:wave 2,108:wave 5,122:descend,130:,136:land,140:,159:end"),
}


def write(names=None):
    """Exports the animation file only (no texture painting): the quick loop while posing."""
    data = tl.export_anims(clips(), tl.asset_paths(NAME)["anim"], NAME)
    return data


def sheets(names=None, views=("front", "3/4", "side")):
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
        out.append(sheet.sheet(FAMILY, NAME, n, keys, stage=stage, views=views, scale=2.4, frame=(130, 96), center=(0, 36)))
    return out


if __name__ == "__main__":
    import sys
    write()
    for p in sheets(sys.argv[1:] or None):
        print(p)
