"""Void Sovereign animation set (boss overhaul 2.0), authored to the gameplay timings of abyss/VoidSovereign.java, read
from its timings file (tools/art/timings/void_sovereign.json; ender_colossus_anims.py, the same lane's and family's worked
example; docs/bosses2/FROST-PILOT-NOTES.md "Animations" the workflow).

Attack keys are written in server ticks (``K``/``T``: tick 0 = the attack's first tick, impact = windup ticks);
``attack_clip`` (animkit.attacks, the shared timing contract) checks those windows against Java's and bakes the clip
``lead`` ticks earlier, so on screen every impact lands on the server's impact tick. Every attack clip runs exactly its
attack's ticks.

**A posture per stage.** Its halo and chest star spin in the renderer (``VoidSovereign.spinningBones``, about their own
z: ``SPINNING``), so no clip keys their rotation, and "main" blends 5 ticks (``animTransition()`` 5) like every boss's.
Each stage has its base pose (``POSE``, ``posed``): stage 1 stands at rest, straight-legged; stage 2 is restless (sunk
onto bent knees in a wider stance, leaning in, the arms lifted out and the claws forward); stage 3 ravenous (lower and
wider still, bowed forward, the arms spread). Every loop starts on its stage's pose, the stage changes end on the new
one, and the stage-2/3-only attacks fade it out and back in (``stage_base``, the contract's ``ends``; the legs take
their share through ``legs()``). A stage-1 attack played in stage 3 starts from rest: "attack" blends 4 ticks there,
"main" 5 back, and "main" blends every cut out of an idle or a walk (into the stagger, the death, the walk, the idle).
The idles still stay near their stage's pose (``base_check``: within 10 degrees and 2 pixels of their first frame on
every channel at every frame). A stage also shows in its timing, in how much the upper body moves, in the halo's spin
(``VoidSovereign.spinSpeed``) and in the parts it grows (BossRenderer's stage bones: the void crown and shoulder blades
at stage 2, the spectral arms and the shard wheel at stage 3, which the stage idles move). The walks are a processional
step-and-close whose feet stand together on the first frame and halfway.

The model's legs hang from "body": they go through animkit.rig.BodyLegs (feet planted, or stepping where a key says).
Its head looks (GeckoLib's head turn) in every clip but the scenes and the stagger: the neck, the torso and the chest
star carry the expression there. Its pauldrons float after their arms, and its cloak and tabard hang under gravity
(``secondary``), the cloak's hem kept off the ground (``cloak_clear``).

Scene clips (lengths and beats from the timings file): intro (120: it kneels as it forms out of the void, the crown's
shards lying round it; they rise and gather into its crown, its chest star kindles on "ignite", it stands, shown risen
before the veterans' 40-tick cut, and roars on "roar"), phase2 / phase3 (70: the void surges through it on "surge"), death
(140, held: the star gutters, the halo breaks on "halo" and the crown's shards fall round it, it sinks to its knees,
the star flares one last time and implodes on "collapse", it slumps and fades), stagger (50). They are not retimed: Java
times what it does around them to the clip (CelestialBoss.sceneTickOf).
"""
import math

import numpy as np

import geo_preview as gp
import stage_preview as sp
import bosslib as bl
from animkit import attacks
from animkit import euler
from animkit import rig as rk
from animkit import timings
from animkit.clip import Clip, Track, ease, env, shake
from animkit.family import Family
from animkit.rig import tk

NAME = "void_sovereign"
FAMILY = Family.of(gp, sp, bl)
TIMINGS = timings.load(NAME)
TAU = 2 * math.pi

SIDES = ((-1, "right"), (1, "left"))
CLOAK = (("cloak_right", "cloak_right_low"), ("cloak_mid", "cloak_mid_low"), ("cloak_left", "cloak_left_low"))
_RIG = {}

# How far a fist meant to rest on the ground may miss it (model pixels): asserted.
CONTACT_TOL = 1.0
# How far anything but the feet may go below the ground where a clip keeps it above it (model pixels).
GROUND_TOL = 1.2

# anim_check's bone groups (python tools/art/animkit/check.py void_sovereign --stage N).
CHECK = {
    "groups": {
        "trunk": ("body", "torso", "neck", "head", "spines", "chest_star"),
        "r_arm": ("right_arm", "right_forearm", "right_hand"),
        "l_arm": ("left_arm", "left_forearm", "left_hand"),
        "r_leg": ("right_leg", "right_shin", "right_foot"),
        "l_leg": ("left_leg", "left_shin", "left_foot"),
    },
    "pairs": [("r_arm", "trunk"), ("l_arm", "trunk"), ("r_arm", "l_arm"), ("r_leg", "l_leg"),
              ("r_arm", "r_leg"), ("l_arm", "l_leg"), ("r_arm", "l_leg"), ("l_arm", "r_leg")],
    "feet": {"right": "right_foot", "left": "left_foot"},
}


# The bones this model spins on purpose, as (animation, bone) pairs, which the Euler check spares there
# (bosslib.euler_check, before every export): none. The halo and the chest star spin in the renderer
# (VoidSovereign.spinningBones).
SPINS = ()


def rig():
    if "rig" not in _RIG:
        from void_sovereign import build_model
        _RIG["rig"] = rk.Rig(build_model(), gp)
        _RIG["legs"] = rk.BodyLegs(_RIG["rig"])
    return _RIG["rig"]


class _StageLegs:
    """The legs' IK (animkit.rig.BodyLegs) with the stage poses the clip carries (``posed``: stage, weight) added to the
    pelvis, the lean, the stance and the knees; read as the clip is evaluated, so the order of the calls does not matter."""

    def __init__(self, legs):
        self.legs = legs

    def apply(self, c, hip=None, body_rot=None, feet=None, knee_out=None, hinge_follow=0.5, planted=None):
        zero = lambda t: (0.0, 0.0, 0.0)
        hip0, body0 = hip or zero, body_rot or zero
        feet0, knee0 = feet or (lambda t: {}), knee_out or (lambda t: 0.0)
        poses = lambda: getattr(c, "poses", [])

        def add(t, key):
            return sum((np.asarray(POSE[p][key], float) * w(t) for p, w, _ in poses()), np.zeros(3))

        def feet_s(t):
            f = dict(feet0(t))
            fx = sum(POSE[p]["fx"] * w(t) for p, w, st in poses() if st)
            if fx:
                for side in ("right", "left"):
                    a_off, eul = f.get(side, ((0, 0, 0), (0, 0, 0)))
                    st = stance(fx)[side][0]
                    f[side] = (tuple(np.asarray(a_off, float) + np.asarray(st, float)), eul)
            return f
        return self.legs.apply(c, lambda t: np.asarray(hip0(t), float) + add(t, "hip"),
                               lambda t: np.asarray(body0(t), float) + add(t, "body"),
                               feet_s, lambda t: knee0(t) + sum(POSE[p]["knee"] * w(t) for p, w, _ in poses()), hinge_follow,
                               continuous=True, planted=planted, shared_cache=True)


def legs():
    rig()
    return _StageLegs(_RIG["legs"])


# ------------------------------------------------------------------------------------------------ attack clips

# The stage postures the loops start from and the stage-change clips end in (see the module notes). hip, body: the
# pelvis's offset and lean (through the legs); torso, neck, arm (the right one, mirrored), fore: rotations on top of the
# rest; fx: the feet set out to the sides (pixels); knee: the knees out; cloak: its upper panels swung back.
POSE = {
    0: dict(hip=(0, 0, 0), body=(0, 0, 0), torso=(0, 0, 0), neck=(0, 0, 0), arm=(0, 0, 0), fore=(0, 0, 0), fx=0.0, knee=0.0,
            cloak=0.0),
    1: dict(hip=(0, -1.6, 0.3), body=(3, 0, 0), torso=(4, 0, 0), neck=(-4, 0, 0), arm=(-6, 0, 8), fore=(-14, 0, 0), fx=1.2,
            knee=4.0, cloak=3.0),
    2: dict(hip=(0, -3.2, 0.6), body=(5, 0, 0), torso=(8, 0, 0), neck=(-8, 0, 0), arm=(-12, 0, 16), fore=(-28, 0, 0), fx=2.4,
            knee=8.0, cloak=6.0),
}

# The parts that spin on their own (VoidSovereign.spinningBones): no clip keys their rotation.
SPINNING = ("halo", "chest_star")


def posed(c, p, w=None, stance=True):
    """Stage ``p``'s base pose on clip c, weighted by w(t) (authored seconds; None: in full): the upper body here, the
    pelvis, the lean, the stance and the knees through ``legs()`` (which reads ``c.poses``). ``stance`` False: the feet
    are set by the clip itself (a stage change steps them into the new stance instead of sliding them)."""
    w = w or (lambda t: 1.0)
    c.__dict__.setdefault("poses", []).append((p, w, stance))
    b = POSE[p]
    c.f("torso", "rotation", lambda t, v=np.asarray(b["torso"], float): v * w(t))
    c.f("neck", "rotation", lambda t, v=np.asarray(b["neck"], float): v * w(t))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, v=np.asarray(M(b["arm"], s), float): v * w(t))
        c.f(f"{nm}_forearm", "rotation", lambda t, v=np.asarray(b["fore"], float): v * w(t))
    for up, _ in CLOAK:
        c.f(up, "rotation", lambda t: (b["cloak"] * w(t), 0.0, 0.0))


def stage_base(c):
    """An attack clip's stage pose (the stage-2/3-only attacks), weighted by its stage weight."""
    posed(c, c.stage, c.stage_w)


def ramp(a, b, e="io"):
    """0 before tick a, eased to 1 at tick b, 1 after (authored seconds in)."""
    return lambda t: 0.0 if t <= tk(a) else 1.0 if t >= tk(b) else ease(e, (t - tk(a)) / tk(b - a))


# The timing contract of every attack clip lives in animkit.attacks.
ATTACKS = attacks.Attacks(TIMINGS, stage_base=lambda c: stage_base(c))
attack_clip = ATTACKS.clip
beat = ATTACKS.beat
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


def MP(v, s):
    """A position authored for the right side, mirrored for the left."""
    v = tuple(float(x) for x in v)
    return v if s < 0 else (-v[0], v[1], v[2])


def sym(c, fmt, *keys, pos=False):
    """Keys authored for the right side, written to both sides mirrored (fmt: "{}_arm")."""
    mir = MP if pos else M
    for s, nm in SIDES:
        ks = [(k[0], mir(k[1], s)) + tuple(k[2:]) for k in K(*keys)]
        if pos:
            c.pos(fmt.format(nm), ks)
        else:
            c.rot(fmt.format(nm), ks)


def tremor(t, t0, t1, t2, t3, amp, freq=19.0, seed=0):
    """Shake that fades in over ticks t0..t1, holds, fades out t2..t3."""
    return shake(t, freq, amp, seed) * env(t, tk(t0), tk(t1), tk(t2), tk(t3))


def pulse(t, at, rise=2, fall=8):
    """A kick that peaks ``rise`` ticks after tick ``at`` and decays over about ``fall`` ticks."""
    x = t / 0.05 - at
    if x <= 0:
        return 0.0
    if x < rise:
        return math.sin(0.5 * math.pi * x / rise)
    return math.exp(-(x - rise) / fall * 2.2)


def jit(t, Tl, amp, ks=(19, 29)):
    """A fine shudder that loops in Tl (whole periods) and is 0 at t = 0."""
    return amp * (0.6 * math.sin(TAU * ks[0] * t / Tl) + 0.4 * math.sin(TAU * ks[1] * t / Tl))


def v3(f):
    return lambda t: np.asarray(f(t), float)


def stance(fx=0.0, fz=(0.0, 0.0)):
    """Feet set apart by fx each, right foot fz[0] and left foot fz[1] along z (+ back)."""
    return {"right": ((-fx, 0.0, fz[0]), (0, 0, 0)), "left": ((fx, 0.0, fz[1]), (0, 0, 0))}


def scale_track(c, bone, keys):
    """A uniform scale over tick keys: (tick, s[, ease])."""
    tr = T(*[(k[0], (k[1], 0, 0)) + tuple(k[2:]) for k in keys])
    c.f(bone, "scale", lambda t: (float(tr(t)[0]),) * 3)


def star(c, keys):
    """The chest star's scale by a track over ticks (uniform; 1 = as built)."""
    scale_track(c, "chest_star", keys)


# Bind-space points of a hand (on the hand bone): its palm and the tip of its middle talon (curled in under the palm).
def claw(s, where="tip"):
    return {"tip": (11.6 * s, 20.2, -0.9), "palm": (16.7 * s, 34.0, 0.8), "knuckle": (15.5 * s, 30.0, -1.0)}[where]


def solve(c, t_tick, s, target, guess, where="tip", strict=None, **kw):
    """Arm/forearm rotation that puts that side's claw point on ``target`` at that tick (every other bone as keyed, the
    hand's own turn included)."""
    nm = "right" if s < 0 else "left"
    R = rig()
    hand = c.eval(f"{nm}_hand", "rotation", tk(t_tick))
    p = np.asarray(claw(s, where), float)
    if hand is not None and np.any(hand):
        piv = R.pivot(f"{nm}_hand")
        p = piv + R.rot(hand) @ (p - piv)
    r = rk.reach(R, c, tk(t_tick), f"{nm}_arm", f"{nm}_forearm", p, target, M(guess[:3], s) + (guess[3],), **kw)
    r = rk.reach(R, c, tk(t_tick), f"{nm}_arm", f"{nm}_forearm", p, target, tuple(r.arm) + (r.fore[0],), **kw)
    if strict is not None:
        assert r.err <= strict, f"{c.name} t{t_tick}: the {nm} claw cannot reach its target, misses by {r.err:.2f}"
    elif r.err > 1.5:
        print(f"  ! {c.name} t{t_tick} {nm} claw misses its target by {r.err:.1f}")
    return r


def solved_arm(c, side, keys):
    """Keys an arm and forearm through (tick, rotation-or-Reach) pairs: a Reach gives both, a plain (arm, fore_x) pair
    the arm and the forearm's bend."""
    arm, fore = [], []
    for k in keys:
        t, v = k[0], k[1]
        e = tuple(k[2:])
        if isinstance(v, rk.Reach):
            arm.append((t, tuple(v.arm)) + e)
            fore.append((t, tuple(v.fore)) + e)
        else:
            arm.append((t, tuple(v[0])) + e)
            fore.append((t, (float(v[1]), 0.0, 0.0)) + e)
    c.rot(f"{side}_arm", K(*arm))
    c.rot(f"{side}_forearm", K(*fore))


# ------------------------------------------------------------------------------------------------ the crown's shards

def shard_dir(i):
    from void_sovereign import shard_dir as d
    return d(i)


def shard_count():
    from void_sovereign import SHARDS
    return len(SHARDS)


def shard_name(i):
    return f"shard_{i}"


def shard_floor_spot(i):
    """Where shard i lies on the floor round its body (model pixels; in a fan before it and to its sides, tip out)."""
    from void_sovereign import SHARD_SPEC
    th = math.radians(max(-135.0, min(135.0, SHARD_SPEC[i][0] * 1.7)) + (15 if i == 0 else 0))
    land_r = 15.0 + 4.0 * ((i * 0.61) % 1)
    P1 = np.array([land_r * math.sin(th), SHARD_SPEC[i][2] / 2.0 + 0.1, -1.0 - land_r * math.cos(th)])
    jit_ = (i * 0.37) % 1 - 0.5
    d_tgt = bl.unit(bl.axis_angle([0, 1, 0], jit_ * 40) @ np.array([math.sin(th), -0.03, -math.cos(th)]))
    return P1, d_tgt


def shards_flight(c, legs_of, down=True, t0=None, t1=None, stagger_ticks=1.4, gravity=True):
    """The crown's shards between their hover in the crown and lying on the floor round it. ``down``: they drop from the
    crown (from tick ``t0``, the first lands at tick ``t1`` and the rest one after another) and stay on the floor; else
    they lie on the floor until ``t0`` and rise into the crown by ``t1`` (the last; the first earlier). Positions and
    turns are solved in each shard's moving parent frame (the crown), so a landed shard stays put while the body moves.
    ``legs_of``: the clip's pose source for every bone but the shards (the clip itself)."""
    geo = rig().geo
    exclude = {shard_name(i) for i in range(shard_count())}
    dt = 0.01
    times = np.arange(0.0, c.length + 1e-9, dt)

    def pose_at(t):
        pose = {}
        for (bone, chan) in list(c.parts.keys()):
            if bone in exclude:
                continue
            pose.setdefault(bone, {})[chan] = c.eval(bone, chan, t)
        return pose
    mats = [gp.bone_matrices(geo, pose_at(t)) for t in times]
    bones = {b["name"]: b for b in geo["bones"]}
    order = [0, 2, 1, 4, 3, 6, 5]
    k0 = int(round(tk(t0) / dt))
    for i in range(shard_count()):
        nm = shard_name(i)
        piv = np.array(bones[nm]["pivot"], dtype=float)
        d_loc = shard_dir(i)
        M0 = mats[min(k0, len(mats) - 1)]["crown"]
        P0 = M0[:3, :3] @ piv + M0[:3, 3]
        W0 = M0[:3, :3]
        P1, d_tgt = shard_floor_spot(i)
        W1 = bl.align_y(d_tgt) @ np.linalg.inv(bl.align_y(d_loc))
        Rd = W1 @ W0.T
        ang = math.degrees(math.acos(max(-1.0, min(1.0, (np.trace(Rd) - 1) / 2))))
        axis = np.array([Rd[2, 1] - Rd[1, 2], Rd[0, 2] - Rd[2, 0], Rd[1, 0] - Rd[0, 1]])
        axis = bl.unit(axis) if np.linalg.norm(axis) > 1e-9 else np.array([1.0, 0, 0])
        rank = order.index(i)
        if down:
            a, b = tk(t0), tk(t1) + tk(stagger_ticks) * rank
        else:
            a, b = tk(t0) + tk(stagger_ticks) * (len(order) - 1 - rank), tk(t1)
        pos = np.zeros((len(times), 3))
        rot = np.zeros((len(times), 3))
        for k, t in enumerate(times):
            M_ = mats[k]["crown"]
            R, Tt = M_[:3, :3], M_[:3, 3]
            if down:
                f = 0.0 if t <= a else min(1.0, (t - a) / (b - a))
            else:
                f = 1.0 if t <= a else max(0.0, 1 - (t - a) / (b - a))
            if f <= 0.0:
                continue
            fy = f * f if (gravity and down) else (1 - (1 - f) ** 2 if not down else f)
            bounce = 0.0
            if down and t > b:
                bounce = 1.6 * max(0.0, math.sin(min(1.0, (t - b) / 0.22) * math.pi)) * (1 - min(1.0, (t - b) / 0.22))
            P = np.array([P0[0] + (P1[0] - P0[0]) * f, P0[1] + (P1[1] - P0[1]) * fy + bounce, P0[2] + (P1[2] - P0[2]) * f])
            W = bl.axis_angle(axis, ang * ease("io", f)) @ W0
            pos[k] = R.T @ (P - Tt) - piv
            rot[k] = gp.euler_from_matrix(R.T @ W)
        # keyed relative to the shard's rest in the crown (the hover's ambient comes on top: fade it out as it flies)
        rot = np.degrees(np.unwrap(np.radians(rot), axis=0))
        c.f(nm, "position", lambda t, pos=pos: tuple(np.interp(t, times, pos[:, j]) for j in range(3)))
        c.f(nm, "rotation", lambda t, rot=rot: tuple(np.interp(t, times, rot[:, j]) for j in range(3)))
    return c


# ------------------------------------------------------------------------------------------------ secondary motion

def ambient(c, Tl, amp=1.0, crown=1.0, shards=1.0, star_amp=0.06, star_h=2, hold=None):
    """Layers every clip carries, 0 at t = 0 and whole periods of Tl (loops seamless, attacks back where they began): the
    crown's sway and bob, its shards hovering along their rays, the chest star's pulse (the halo and the star spin in the
    renderer), the pauldrons floating, the cloak's ripple, the tabard's sway. Held past Tl (a retimed attack clip samples
    its last frame ``lead`` ticks past its authored end)."""
    from void_sovereign import shard_dir as sdir
    cl = lambda t: min(max(t, 0.0), Tl)
    m = max(1, int(round(Tl / 2.0)))
    w = lambda t, h, ph: math.sin(TAU * h * cl(t) / Tl + ph) - math.sin(ph)
    c.f("crown", "rotation", lambda t: (0, 0, crown * 2.5 * w(t, m, 0.6)))
    c.f("crown", "position", lambda t: (0, crown * 0.45 * w(t, m, 0.0), 0))
    c.f("chest_star", "scale", lambda t: (1 + star_amp * math.sin(TAU * star_h * m * cl(t) / Tl),) * 3)
    for i in range(shard_count()):
        d = sdir(i)
        c.f(shard_name(i), "position", lambda t, i=i, d=d: tuple(d * (0.6 * shards * w(t, m, i * 1.7))))
        c.f(shard_name(i), "rotation", lambda t, i=i: (0, 0, 3 * shards * w(t, m, i * 2.3)))
    for k, (s, nm) in enumerate(SIDES):
        c.f(f"{nm}_pauldron", "position", lambda t, k=k: (0, 0.6 * amp * w(t, m, k * 2.2), 0))
        c.f(f"{nm}_pauldron", "rotation", lambda t, k=k, s=s: (1.5 * amp * w(t, m, 1 + k), 0, 1.5 * amp * w(t, m, k * 2.2 + 0.8) * s))
    for k, (up, low) in enumerate(CLOAK):
        c.f(up, "rotation", lambda t, k=k: (amp * 1.8 * w(t, m, k * 1.3), 0, amp * 1.2 * w(t, m, k * 2.1 + 0.5)))
        c.f(low, "rotation", lambda t, k=k: (amp * 3.0 * w(t, m, k * 1.3 - 0.9), 0, amp * 2.0 * w(t, m, k * 2.1 - 0.4)))
    c.f("tabard", "rotation", lambda t: (amp * 1.5 * w(t, m, 0.7), 0, 0))


def _ev(c, bone, chan, t):
    v = c.eval(bone, chan, t)
    return np.zeros(3) if v is None else v


def secondary(c):
    """Derived motion on every clip: the pauldrons float after their arms (a third of the swing, lifted with a raised
    arm, so a raised arm keeps its cluster over the shoulder); the cloak and the tabard hang under gravity (they counter
    the lean of the body and the torso); the tabard swings forward with a thigh that comes forward."""
    for s, nm in SIDES:
        arm = f"{nm}_arm"
        c.f(f"{nm}_pauldron", "rotation", lambda t, arm=arm: _ev(c, arm, "rotation", t) * np.array([0.3, 0.2, 0.35]))
        c.f(f"{nm}_pauldron", "position", lambda t, arm=arm: (0, 0.03 * max(0.0, -_ev(c, arm, "rotation", t)[0]), 0))
    lean = lambda t: float(_ev(c, "torso", "rotation", t)[0] + _ev(c, "body", "rotation", t)[0])
    for up, _ in CLOAK:
        c.f(up, "rotation", lambda t: (-0.8 * lean(t), 0, 0))
    thigh = lambda t: min(0.0, float(_ev(c, "right_leg", "rotation", t)[0]), float(_ev(c, "left_leg", "rotation", t)[0]))
    c.f("tabard", "rotation", lambda t: (-0.8 * float(_ev(c, "body", "rotation", t)[0]) + 0.9 * thigh(t), 0, 0))


# Bind-space points on the cloak's hem (each low panel's bottom edge: its middle and corners) and the tabard's.
CLOAK_HEM = {"cloak_mid_low": ((0.0, -0.5, 8.8), (-8.0, -0.5, 8.8), (8.0, -0.5, 8.8)),
             "cloak_right_low": ((-11.5, 1.5, 7.0), (-18.5, 1.5, 7.0), (-4.5, 1.5, 7.0)),
             "cloak_left_low": ((11.5, 1.5, 7.0), (18.5, 1.5, 7.0), (4.5, 1.5, 7.0))}
CLOAK_FLOOR = 0.8
TABARD_HEM = ((0.0, 15.0, -5.4), (-4.5, 15.0, -5.4), (4.5, 15.0, -5.4))
TABARD_FLOOR = 0.5


def hem_clear(c, swing, hem_bone, hem, floor, sign, active=None):
    """Swings ``swing`` about its x axis (``sign``: +1 back, -1 forward) just enough to keep the ``hem`` points of
    ``hem_bone`` at ``floor`` or higher, wherever the pose would put them lower; ``active(t)``: where it applies."""
    R = rig()
    busy, cache = [False], {}

    def lift(t):
        if busy[0] or (active is not None and not active(t)):
            return (0.0, 0.0, 0.0)
        key = round(t, 5)
        if key in cache:
            return cache[key]
        busy[0] = True
        try:
            pose = rk.clip_pose(c, t)
            base = np.asarray(pose.get(swing, {}).get("rotation", np.zeros(3)), float)

            def low(extra):
                p = dict(pose)
                p[swing] = dict(pose.get(swing, {}))
                p[swing]["rotation"] = base + np.array([sign * extra, 0.0, 0.0])
                m = R.matrices(p)
                return min(R.point(m, hem_bone, q)[1] for q in hem)
            need = 0.0
            if low(0.0) < floor:
                lo, hi = 0.0, 110.0
                for _ in range(12):
                    mid = (lo + hi) / 2
                    lo, hi = (mid, hi) if low(mid) < floor else (lo, mid)
                need = sign * hi
        finally:
            busy[0] = False
        cache[key] = (need, 0.0, 0.0)
        return cache[key]
    c.f(swing, "rotation", lift)


def cloak_clear(c, active=None):
    """Keeps the cloak's hem off the ground: where the pose would put a panel's hem lower than ``CLOAK_FLOOR`` (a crouch,
    a bow, a kneel), that panel's lower half folds back just enough, so it trails behind on the floor like a train
    while its upper half still hangs from the shoulders."""
    for up, low in CLOAK:
        hem_clear(c, low, low, CLOAK_HEM[low], CLOAK_FLOOR, 1.0, active)


def tabard_clear(c, active=None):
    """Keeps the tabard's hem off the ground (a kneel): it swings forward just enough, over the knees."""
    hem_clear(c, "tabard", "tabard", TABARD_HEM, TABARD_FLOOR, -1.0, active)


def shrug(c, sides=("right", "left")):
    """Arms raised out and up lift their shoulders out of the trunk: the arm bone moves out and up with such a raise."""
    rest = {s: rig().rest_rot(f"{nm}_arm") for s, nm in SIDES}
    for s, nm in SIDES:
        if nm not in sides:
            continue

        def f(t, s=s, nm=nm):
            a = c.eval(f"{nm}_arm", "rotation", t)
            if a is None:
                return (0.0, 0.0, 0.0)
            d = rig().rot(rest[s] + a) @ np.array([0.0, -1.0, 0.0])
            up = min(1.0, max(0.0, (d[1] + 0.2) / 0.8))
            out = min(1.0, max(0.0, s * d[0] / 0.5))
            k = up * out
            k = k * k * (3 - 2 * k)
            return (s * 2.5 * k, 2.0 * k, 0.0)
        c.f(f"{nm}_arm", "position", f)


def finish(c, cloak=True, active=None, shrugs=("right", "left"), ends="both"):
    """Last in every clip: raised arms shrug, the pauldrons and the cloth follow, then the cloak kept off the ground."""
    shrug(c, shrugs)
    secondary(c)
    if cloak:
        cloak_clear(c, active)
    # the solved rotations (animkit.euler.track) start and end on the triples the clip's neighbours start from:
    # "both", "end" for the intro (its start is free), "start" for the held death
    euler.settle(c, ends)
    return c


def ground_check(c, first, last, skip=()):
    """Nothing but the feet (and ``skip``) below the ground beyond ``GROUND_TOL`` on any tick from ``first`` to ``last``."""
    R = rig()
    worst = (0.0, "", 0)
    for k in range(first, last + 1):
        for f in R.gp.collect_faces(R.geo, rk.clip_pose(c, tk(k))):
            if f[0] in ("right_foot", "left_foot") or f[0].startswith("stage") or f[0] in skip:
                continue
            worst = max(worst, (-float(f[2][:, 1].min()), f[0], k))
    print(f"  {c.name}: lowest below the ground {worst[0]:.2f} ({worst[1]} at tick {worst[2]})")
    assert worst[0] <= GROUND_TOL, f"{c.name}: the {worst[1]} sinks {worst[0]:.2f} into the ground at tick {worst[2]}"


# ------------------------------------------------------------------------------------------------ base pose check

# How far a stage idle may go from its stage's base pose (its first frame) on any channel at any frame, and a walk on its
# feet-together frames (its first, and halfway): the idles stay near their posture, and the walks stand on it with the
# feet together. Degrees for rotations, pixels for positions. Asserted.
BASE_TOL_DEG = 10.0
BASE_TOL_PX = 2.0


def base_check(c, ticks, label):
    """Every rotation of the clip within BASE_TOL_DEG and every position within BASE_TOL_PX of its first frame (its
    stage's base pose) on those clip ticks, and a loop's last frame equal to its first (the seam). Returns the worst
    rotation and position, each (value, bone, axis, tick)."""
    worst = {"rotation": (0.0, "", "", 0), "position": (0.0, "", "", 0)}
    for (bone, chan) in sorted(c.parts):
        if chan not in worst:
            continue
        v0 = c.eval(bone, chan, 0.0)
        for k in ticks:
            v = c.eval(bone, chan, tk(k))
            for i, x in enumerate(v - v0):
                if abs(x) > worst[chan][0]:
                    worst[chan] = (abs(float(x)), bone, "xyz"[i], k)
        if c.loop is True:
            a, b = c.eval(bone, chan, 0.0), c.eval(bone, chan, c.length)
            for i in range(3):
                assert abs(a[i] - b[i]) < 1e-3, f"{c.name}: {bone} {chan} {'xyz'[i]} does not loop ({a[i]:.3f} -> {b[i]:.3f})"
    r, q = worst["rotation"], worst["position"]
    print(f"  {c.name} ({label}): furthest from the base pose {r[0]:.1f} deg ({r[1]} {r[2]} at tick {r[3]}), "
          f"{q[0]:.2f} px ({q[1]} {q[2]} at tick {q[3]})")
    assert r[0] <= BASE_TOL_DEG, f"{c.name}: the {r[1]} turns {r[0]:.1f} deg ({r[2]}) off the base pose at tick {r[3]} ({label})"
    assert q[0] <= BASE_TOL_PX, f"{c.name}: the {q[1]} moves {q[0]:.2f} px ({q[2]}) off the base pose at tick {q[3]} ({label})"
    return r, q


# ------------------------------------------------------------------------------------------------ idles

def anim_idle_p(p):
    """Stand loops, each on its stage's posture and never far from it (module notes, ``base_check``: within 10 degrees and
    2 pixels on every channel at every frame). Within a loop the pelvis only tips and turns (no sink, no roll: either
    would bend the legs further); a stage shows in its posture, its timing, how much the upper body moves and the parts
    it grows. Stage 1: a sovereign at rest, one slow breath a loop, the claws curling, the crown swaying, the star turning.
    Stage 2: restless, two breaths a loop: its shoulders heave, its arms lift out and its claws flex, the crown's shards
    pulse outward, the star throbs, the cloak stirs, its shoulder blades flex. Stage 3: ravenous, two quick breaths:
    each bows it a little forward, the arms spread with the claws twitching, the shards flare, the star blazes and
    pulses fast, a fine shudder of void runs through it, its spectral arms drift and its shard wheel rocks."""
    name = ["idle", "idle_p2", "idle_p3"][p]
    Tl = [4.0, 3.2, 2.4][p]
    c = Clip(name, Tl, loop=True)
    posed(c, p)
    w = lambda t, h=1, ph=0.0: math.sin(TAU * h * t / Tl + ph) - math.sin(ph)
    nb = [1, 2, 2][p]                                               # breaths a loop
    breath = lambda t: (1 - math.cos(TAU * nb * t / Tl)) / 2        # 0 at the ends, 1 at each breath's deepest
    heave = [0.0, 0.7, 1.0][p]
    shudder = lambda t, amp, ks=(37, 53): jit(t, Tl, amp, ks) if p == 2 else 0.0

    # The pelvis only tips and turns (no sink, no roll: either bends the straight legs), the legs stay planted under it.
    legs().apply(c, hip=lambda t: (0.0, 0.0, 0.3 * heave * breath(t)),
                 body_rot=lambda t: ([0.5, 1.4, 1.8][p] * breath(t), [0.6, 0.8, 1.0][p] * w(t, 1, 0.5), 0.0))
    c.f("torso", "rotation", lambda t: ([1.4, 1.0, 1.2][p] * w(t) + heave * [0, 3.5, 4.0][p] * breath(t) + shudder(t, 0.4),
                                        [0.8, 2.0, 2.4][p] * w(t, 1, 1.3) + shudder(t, 0.6), 0))
    c.f("torso", "position", lambda t: (0, [0.35, 0.45, 0.4][p] * breath(t), 0))
    c.f("neck", "rotation", lambda t: (-1.2 * w(t, 1, 0.5) - heave * [0, 2.5, 4.0][p] * breath(t), 1.2 * w(t, 1, 2.0),
                                       0.8 * w(t, 1, 0.9)))
    c.f("spines", "rotation", lambda t: (-0.8 * w(t, 1, 0.4) - [0, 2.0, 3.5][p] * breath(t), 0, 0))
    spread = [0.0, 5.0, 6.0][p]
    for s, nm in SIDES:
        ph = 0.6 + s * 0.4
        c.f(f"{nm}_arm", "rotation", lambda t, s=s, ph=ph: M((2.0 * w(t, 1, ph) - [0, 4.0, 5.0][p] * breath(t), 0,
                                                              1.5 * w(t, 1, 0.3) + spread * breath(t)), s))
        c.f(f"{nm}_forearm", "rotation", lambda t, ph=ph: (-1.5 * w(t, 1, 1.1 + ph) - [0, 4.5, 5.5][p] * breath(t), 0, 0))
        flex = [1, 2, 3][p]
        c.f(f"{nm}_hand", "rotation", lambda t, s=s, flex=flex: M(([4.0, 3.5, 3.0][p] * w(t, 2 * flex, 2 + s) + shudder(t, 1.5, (23, 41)),
                                                                    0, 2.0 * w(t, flex, 1) + [0, 4.0, 5.0][p] * breath(t)), s))
    ambient(c, Tl, amp=[1.0, 1.2, 1.3][p], crown=[1.0, 1.2, 1.4][p], shards=[1.0, 1.1, 1.2][p],
            star_amp=[0.06, 0.09, 0.12][p], star_h=[1, 2, 3][p])
    from void_sovereign import shard_dir as sdir
    flare = [0.0, 0.5, 0.7][p]
    for i in range(shard_count()):
        c.f(shard_name(i), "position", lambda t, d=sdir(i): tuple(d * flare * breath(t)))
    if p:
        c.f("crown", "position", lambda t: (0, [0, 0.5, 0.7][p] * breath(t), 0))
        # the parts it grows: the shoulder blades flex with each breath, the void crown sways (stage 2 on)
        for s, nm in SIDES:
            c.f(f"stage2_shoulder_spike_{nm}", "rotation", lambda t, s=s: M((2.0 * w(t, 1, 0.7 + s), 0, -3.0 * breath(t)), s))
        c.f("stage2_void_crown", "rotation", lambda t: (0, 0, 2.0 * w(t, 1, 1.1)))
    if p == 2:
        # the spectral arms drift beside it, the shard wheel rocks behind it (stage 3)
        for s, nm in SIDES:
            c.f(f"stage3_spectral_arm_{nm}", "rotation", lambda t, s=s: M((4.0 * w(t, 1, 0.4 + s * 0.9) + shudder(t, 0.8, (29, 47)), 0,
                                                                          3.0 * breath(t) + 2.0 * w(t, 1, 1.5 + s)), s))
        c.f("stage3_shard_ring", "rotation", lambda t: (2.0 * w(t, 1, 0.3), 0, 2.0 * w(t, 1, 1.9)))
        c.f("stage3_shard_ring", "position", lambda t: (0, 0.5 * w(t, 1, 0.8), 0))
    finish(c)
    base_check(c, range(int(round(Tl / 0.05)) + 1), "every frame")
    return c


# ------------------------------------------------------------------------------------------------ walks

# Each stage's walk cycle (seconds, whole ticks): two steps and two closes, quick enough for its ground speed.
WALK_CYCLE = [0.9, 1.0, 1.1]
# Within each half of a walk loop: the leading foot's swing, then the closing foot's (shares of the half).
LEAD_SWING, CLOSE_SWING = (0.0, 0.4), (0.5, 0.9)


def step_close(u, vH, lift, swing):
    """One foot's path over half a walk loop (u from 0 to 1) in the processional step: planted (sliding back at the
    ground speed, ``vH`` pixels a half loop) but through its ``swing`` (u from, to), in which it lifts and steps to where
    it lands (the leading foot ahead of the hips, the closing one beside the leading foot); under the hips again at
    u = 1. Returns (z, y, pitch)."""
    a, b = swing
    land = -vH * (1 - b)
    if u <= a:
        return vH * u, 0.0, 0.0
    if u >= b:
        return land + vH * (u - b), 0.0, 0.0
    g = (u - a) / (b - a)
    e = g * g * (3 - 2 * g)
    z = vH * a + (land - vH * a) * e
    y = lift * math.sin(math.pi * g) ** 0.8
    pitch = 14 * math.sin(math.pi * min(1, g * 1.6)) * (1 - g) - 7 * math.sin(math.pi * g) * g
    return z, y, pitch


def anim_walk_p(p):
    """Walk loops: a processional step-and-close. In each half of the loop one foot steps out ahead and the other closes
    up beside it (the right leads in the first half, the left in the second), so both feet stand together under it on
    the first frame and halfway: the base pose there (``base_check``), which "main" cuts into from any idle frame. The
    feet are on IK paths (planted feet slide back at its ground speed; a stepping foot lifts through its swing, rolling on
    its sole; held in the bake: ``planted``), the hips dip as the feet spread. It walks 3.1 blocks a second
    (VoidSovereign's speed, the timings' walk_speed), so each stage's cycle (``WALK_CYCLE``) is as quick as its legs'
    reach asks: the ground passes ``vH`` in a half loop (rig.stride for the whole half), the leading foot lands 0.6 of
    that ahead. Stage 1: a stately procession, the cloak trailing. Stage 2: heavier, the shoulders rolling into each
    step, the arms out. Stage 3: a stalk, lower and longer steps, leaning into each, the arms flung wide and the claws
    spread."""
    name = ["walk", "walk_p2", "walk_p3"][p]
    Tl = WALK_CYCLE[p]
    H = Tl / 2
    # how far a planted foot slides back in a half loop (pixels): the ground's way over it at the stage's speed and size
    vH = 2 * rk.stride(TIMINGS.point("walk_speed")[p], TIMINGS.point("stage_size")[p], 1.0, H)
    lift = [3.0, 3.4, 4.0][p]
    c = Clip(name, Tl, loop=True)
    posed(c, p)
    half = lambda t: (int(t // H) % 2, (t - (t // H) * H) / H)   # (0: the right leads, 1: the left; u in the half)
    stepping = lambda t: math.sin(math.pi * half(t)[1]) ** 2  # 0 with the feet together, 1 at the step's widest

    def feet(t):
        k, u = half(t)
        lead, close = ("right", "left") if k == 0 else ("left", "right")
        out = {}
        for nm, swing, ll in ((lead, LEAD_SWING, lift), (close, CLOSE_SWING, 0.8 * lift)):
            z, y, pt = step_close(u, vH, ll, swing)
            out[nm] = ((0.0, y, z), (pt, 0, 0))
        return out
    dip = [3.5, 3.8, 4.2][p]                      # the hips dip as the feet spread (the legs are straight at rest)
    lean = [0.0, 2.5, 4.0][p]
    side = lambda t: math.sin(TAU * t / Tl)                  # + while the right leads
    # the weight goes over the planted foot: the left while the right steps out, the right while the left closes, and
    # back the other way in the second half
    weight = lambda t: math.sin(TAU * half(t)[1]) * (1 if half(t)[0] == 0 else -1)
    legs().apply(c, hip=lambda t: (0.5 * weight(t), -dip * math.sin(math.pi * half(t)[1]) ** 1.5, 0.0),
                 body_rot=lambda t: ((1.0 + 0.4 * lean) * stepping(t), -[4, 5, 6][p] * side(t), [1.0, 1.3, 1.6][p] * weight(t)),
                 feet=_RIG["legs"].pivoted(feet), knee_out=lambda t: [0.0, 2.0, 4.0][p] * stepping(t), planted=rk.PLANTED_DRIFT)
    c.f("torso", "rotation", lambda t: ((1.5 + lean) * stepping(t), [6, 7, 8][p] * side(t), -1.2 * side(t)))
    c.f("neck", "rotation", lambda t: (-(1.0 + 0.8 * lean) * stepping(t), -[3, 3.5, 4][p] * side(t), 0))
    swing = [12, 13, 15][p]
    spread = [2, 5, 9][p]
    for s, nm in SIDES:
        o = 0.0 if s < 0 else 0.5
        sw = lambda t, o=o: math.sin(TAU * (t / Tl + o))     # + swinging back
        c.f(f"{nm}_arm", "rotation", lambda t, s=s, sw=sw: M((swing * sw(t) - [0, 3, 6][p] * stepping(t), 0, spread * stepping(t)), s))
        c.f(f"{nm}_forearm", "rotation", lambda t, sw=sw: (-[6, 12, 20][p] * stepping(t) * (0.7 + 0.3 * max(0.0, -sw(t))), 0, 0))
        c.f(f"{nm}_hand", "rotation", lambda t, s=s, sw=sw: M((6 * sw(t), 0, [0, 6, 12][p] * stepping(t)), s))
    ambient(c, H, amp=[0.8, 1.1, 1.5][p], crown=[1.0, 1.2, 1.5][p], shards=[1.0, 1.4, 2.0][p],
            star_amp=[0.05, 0.08, 0.12][p], star_h=1)
    # the cloak trails behind each step; the tabard flaps with the thighs (secondary)
    for k, (up, low) in enumerate(CLOAK):
        c.f(up, "rotation", lambda t: ([3, 4, 6][p] * stepping(t), 0, 0))
        c.f(low, "rotation", lambda t, k=k: (3 * (math.cos(2 * TAU * t / Tl - 1.4 + k * 0.5) - math.cos(-1.4 + k * 0.5)), 0,
                                             2.5 * (math.sin(TAU * t / Tl + k) - math.sin(k))))
    finish(c)
    n = int(round(Tl / 0.05))
    base_check(c, (0, n // 2), "the feet together")
    return c


# ------------------------------------------------------------------------------------------------ attack helpers

def shard_burst(c, keys):
    """Every crown shard pushed out along its ray by a track over tick keys (pixels)."""
    from void_sovereign import shard_dir as sdir
    tr = T(*[(k[0], (k[1], 0, 0)) + tuple(k[2:]) for k in keys])
    for i in range(shard_count()):
        c.f(shard_name(i), "position", lambda t, d=sdir(i): tuple(d * float(tr(t)[0])))


def crown_lift(c, keys):
    """The crown raised over the head by a track over tick keys (pixels)."""
    tr = T(*[(k[0], (k[1], 0, 0)) + tuple(k[2:]) for k in keys])
    c.f("crown", "position", lambda t: (0.0, float(tr(t)[0]), 0.0))


def halo_scale(c, keys):
    """The halo's size (x and y; it is a vertical plane) by a track over tick keys."""
    tr = T(*[(k[0], (k[1], 0, 0)) + tuple(k[2:]) for k in keys])
    c.f("halo", "scale", lambda t: (float(tr(t)[0]), float(tr(t)[0]), 1.0))


def warp(c, gone, back):
    """The void's warp on the body as it steps through the shadows: squeezed thin as it is drawn in (by ``gone``), back
    out wide and squat (``back``), then itself again."""
    sx = T((0, (1, 1, 1)), (gone - 3, (1, 1, 1)), (gone, (0.5, 1.05, 0.5), "in"), (back, (1.14, 0.94, 1.14), "snap"),
           (back + 3, (1, 1, 1), "out"))
    prev = c.parts.get(("body", "scale"))
    c.f("body", "scale", lambda t: tuple(float(x) for x in sx(t)))


def warps(c, pairs, L):
    """Several warps (each (gone, back) pair) on the body over one clip of ``L`` ticks."""
    def f(t):
        v = np.ones(3)
        for g, b in pairs:
            sx = T((0, (1, 1, 1)), (g - 3, (1, 1, 1)), (g, (0.5, 1.05, 0.5), "in"), (b, (1.14, 0.94, 1.14), "snap"),
                   (b + 3, (1, 1, 1), "out"), (L, (1, 1, 1)))
            v = v * np.asarray(sx(t), float)
        return tuple(v)
    c.f("body", "scale", f)


def planted(c, hipT, bodyT, feet=None, knee=None, extra_hip=None):
    """The legs on IK under a pelvis track: feet planted (or as ``feet`` says), knees out by ``knee`` (ticks env)."""
    def hip(t):
        v = np.asarray(hipT(t), float)
        if extra_hip:
            v = v + np.asarray(extra_hip(t), float)
        return v
    legs().apply(c, hip=hip, body_rot=v3(bodyT), feet=feet, knee_out=knee)


def widen(r=(-2.0, 0, 1.5), l=(2.0, 0, -1.0), out=(2, 7), back=(22, 28), lift=2.5):
    """Feet that step out to a wider stance (``out`` ticks) and back (``back``)."""
    def feet(t):
        k = t / 0.05
        rr = rk.step_arc(k, out[0], out[1], (0, 0, 0), r, lift)
        ll = rk.step_arc(k, out[0] + 1, out[1] + 1, (0, 0, 0), l, lift)
        if k > back[0] - 1:
            rr = rk.step_arc(k, back[0], back[1], r, (0, 0, 0), lift)
            ll = rk.step_arc(k, back[0] + 1, back[1] + 1, l, (0, 0, 0), lift)
        return {"right": (tuple(rr), (0, 0, 0)), "left": (tuple(ll), (0, 0, 0))}
    return feet


# ------------------------------------------------------------------------------------------------ attacks

def anim_void_cleave():
    """void_cleave 16+4+10 = 30: winds its right claw back behind its shoulder, the torso turned away (0-11), sweeps it
    across before it at 16 (the cone), the left arm flung back against the swing, follows through (to 19), recovers."""
    c = attack_clip("void_cleave", 16, 4, 10)
    hipT = T((0, (0, 0, 0)), (11, (0, -2.0, 0.5)), (16, (0, -3.5, -0.6), "snap"), (20, (0, -3.2, -0.5)), (30, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (11, (0, 9, 0)), (16, (2, -9, 0), "snap"), (20, (2, -10, 0)), (30, (0, 0, 0)))
    planted(c, hipT, bodyT, feet=widen((-2.0, 0, 2.0), (1.5, 0, -1.5), (2, 7), (22, 28)),
            knee=lambda t: 4 * env(t, tk(4), tk(11), tk(20), tk(28)))
    c.rot("torso", K((0, (0, 0, 0)), (11, (-6, 34, 4), "io"), (14, (0, 12, 0), "in"), (16, (8, -32, -4), "lin"),
                     (19, (10, -40, -5), "out"), (30, (0, 0, 0), "io")))
    c.f("torso", "rotation", lambda t: (tremor(t, 16, 16.8, 19, 22, 1.2, 24), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (11, (4, -20, 0)), (16, (-4, 22, 0), "snap"), (19, (-2, 24, 0)), (30, (0, 0, 0))))
    c.rot("right_arm", K((0, (0, 0, 0)), (5, (-40, 40, 20)), (11, (-80, 112, 0), "io"), (14, (-88, 60, 0), "in"),
                         (16, (-100, 14, 14), "lin"), (19, (-88, -10, 12), "out"), (30, (0, 0, 0), "io")))
    c.rot("right_forearm", K((0, (0, 0, 0)), (11, (-38, 0, 0)), (14, (-14, 0, 0)), (16, (-4, 0, 0)), (19, (-10, 0, 0)), (30, (0, 0, 0))))
    c.rot("right_hand", K((0, (0, 0, 0)), (11, (-20, 0, 25)), (16, (10, 0, -10), "snap"), (30, (0, 0, 0))))
    c.rot("left_arm", K((0, (0, 0, 0)), (11, (-34, 0, -12)), (16, (30, 0, -28), "snap"), (19, (32, 0, -30)), (30, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (11, (-40, 0, 0)), (16, (-18, 0, 0)), (30, (0, 0, 0))))
    c.rot("left_hand", K((0, (0, 0, 0)), (16, (0, 0, -20), "snap"), (30, (0, 0, 0))))
    c.rot("spines", K((0, (0, 0, 0)), (11, (-4, 0, 0)), (16, (5, 0, 0), "snap"), (30, (0, 0, 0))))
    star(c, ((0, 1.0), (12, 1.25), (16, 1.6, "snap"), (22, 1.2), (30, 1.0)))
    shard_burst(c, ((0, 0), (12, -0.8), (16, 2.5, "snap"), (30, 0)))
    ambient(c, tk(30), amp=0.6)
    for k, (up, low) in enumerate(CLOAK):
        c.rot(up, K((0, (0, 0, 0)), (11, (-3, 0, 0)), (16, (8, 0, 0), "snap"), (30, (0, 0, 0))))
        c.rot(low, K((0, (0, 0, 0)), (12, (-4, 0, 0)), (17, (12, 0, 0), "snap"), (30, (0, 0, 0))))
    return finish(c)


def anim_void_meteors():
    """void_meteors 12+40+20 = 72: raises both arms to the dark overhead, the crown lifting and its shards flaring (0-10),
    then pulls a meteor down with a thrust of one claw on each launch ("launches": 12, 18, ... 48, the right first),
    lowers its arms (50-66), recovers."""
    c = attack_clip("void_meteors", 12, 40, 20)
    shots = beat("attack.void_meteors", "launches", (12, 18, 24, 30, 36, 42, 48))
    up = lambda t: env(t, 0.0, tk(10), tk(50), tk(66))
    kick = lambda t, ks: sum(pulse(t, k - 1, 1, 4) for k in ks)
    planted(c, T((0, (0, 0, 0)), (72, (0, 0, 0))), T((0, (0, 0, 0)), (72, (0, 0, 0))),
            extra_hip=lambda t: (0.0, -1.5 * up(t) - 0.8 * kick(t, shots), 0.0), knee=lambda t: 3 * up(t))
    c.rot("torso", K((0, (0, 0, 0)), (10, (-12, 0, 0), "io"), (50, (-10, 0, 0)), (66, (0, 0, 0), "io")))
    c.f("torso", "rotation", lambda t: (5 * kick(t, shots), sum((-1) ** i * 4 * pulse(t, k - 1, 1, 4) for i, k in enumerate(shots)), 0))
    c.rot("neck", K((0, (0, 0, 0)), (10, (-12, 0, 0)), (50, (-10, 0, 0)), (66, (0, 0, 0))))
    for s, nm in SIDES:
        mine = [k for i, k in enumerate(shots) if (i % 2 == 0) == (s < 0)]
        c.rot(f"{nm}_arm", K((0, (0, 0, 0)), (5, M((-90, 0, 6), s)), (10, M((-145, 0, -34), s), "out"), (50, M((-141, 0, -36), s)),
                             (66, (0, 0, 0), "io")))
        c.f(f"{nm}_arm", "rotation", lambda t, mine=mine: (sum(70 * pulse(t, k - 1, 1, 4) for k in mine), 0, 0))
        c.rot(f"{nm}_forearm", K((0, (0, 0, 0)), (10, (16, 0, 0)), (50, (14, 0, 0)), (66, (0, 0, 0))))
        c.f(f"{nm}_forearm", "rotation", lambda t, mine=mine: (sum(-30 * pulse(t, k - 1, 1, 4) for k in mine), 0, 0))
        c.rot(f"{nm}_hand", K((0, (0, 0, 0)), (10, M((-20, 0, 15), s)), (50, M((-20, 0, 15), s)), (66, (0, 0, 0))))
    c.rot("spines", K((0, (0, 0, 0)), (10, (-5, 0, 0)), (50, (-5, 0, 0)), (66, (0, 0, 0))))
    crown_lift(c, ((0, 0), (10, 4.0, "out"), (50, 4.0), (66, 0)))
    shard_burst(c, ((0, 0), (10, 2.5), (50, 2.5), (66, 0)))
    star(c, ((0, 1.0), (10, 1.35), (50, 1.35), (66, 1.0)))
    ambient(c, tk(72), amp=0.8)
    for k, (up_, low) in enumerate(CLOAK):
        c.rot(up_, K((0, (0, 0, 0)), (10, (4, 0, 0)), (50, (4, 0, 0)), (66, (0, 0, 0))))
        c.rot(low, K((0, (0, 0, 0)), (10, (6, 0, 0)), (50, (6, 0, 0)), (66, (0, 0, 0))))
    return finish(c)


def anim_black_hole():
    """black_hole 14+60+12 = 86: cups the dark between its claws before its chest star, which swells (0-11), thrusts it
    out at 14 (the vortex opens), and holds the pull with both claws out, straining and shaking (14-72), recovers."""
    c = attack_clip("black_hole", 14, 60, 12)
    gather = lambda t: env(t, 0.0, tk(11), tk(12), tk(14))
    hold = lambda t: env(t, tk(12), tk(15), tk(72), tk(82))
    planted(c, T((0, (0, 0, 0)), (86, (0, 0, 0))), T((0, (0, 0, 0)), (86, (0, 0, 0))),
            feet=widen((-2.0, 0, 2.5), (2.0, 0, -2.5), (1, 6), (74, 80)),
            extra_hip=lambda t: (0.0, -2.0 * gather(t) - 2.5 * hold(t), 0.4 * hold(t)), knee=lambda t: 5 * max(gather(t), hold(t)))
    c.rot("torso", K((0, (0, 0, 0)), (11, (12, 0, 0), "io"), (14, (-6, 0, 0), "snap"), (72, (-4, 0, 0)), (86, (0, 0, 0), "io")))
    c.f("torso", "rotation", lambda t: (tremor(t, 15, 18, 68, 74, 1.0, 21), tremor(t, 15, 18, 68, 74, 0.8, 17, 2), 0))
    c.rot("neck", K((0, (0, 0, 0)), (11, (8, 0, 0)), (14, (-6, 0, 0), "snap"), (72, (-4, 0, 0)), (86, (0, 0, 0))))
    for s, nm in SIDES:
        c.rot(f"{nm}_arm", K((0, (0, 0, 0)), (11, M((-55, -16, 12), s), "io"), (14, M((-86, -12, 0), s), "snap"), (72, M((-84, -14, 0), s)),
                             (86, (0, 0, 0), "io")))
        c.rot(f"{nm}_forearm", K((0, (0, 0, 0)), (11, (-54, 0, 0)), (14, (-6, 0, 0), "snap"), (72, (-8, 0, 0)), (86, (0, 0, 0))))
        c.rot(f"{nm}_hand", K((0, (0, 0, 0)), (11, M((-20, 0, -30), s)), (14, M((-60, 0, 20), s), "snap"), (72, M((-58, 0, 22), s)),
                              (86, (0, 0, 0))))
        c.f(f"{nm}_hand", "rotation", lambda t, s=s: (tremor(t, 15, 18, 68, 74, 3, 26, 1 + s), 0, 0))
    c.rot("spines", K((0, (0, 0, 0)), (11, (4, 0, 0)), (14, (-4, 0, 0), "snap"), (86, (0, 0, 0))))
    star(c, ((0, 1.0), (11, 1.9, "in"), (14, 0.5, "snap"), (20, 1.15), (72, 1.15), (86, 1.0)))
    shard_burst(c, ((0, 0), (11, -1.5), (14, -3.0, "snap"), (72, -3.0), (86, 0)))
    crown_lift(c, ((0, 0), (14, -1.5, "snap"), (72, -1.5), (86, 0)))
    ambient(c, tk(86), amp=0.5)
    for k, (up, low) in enumerate(CLOAK):
        c.rot(up, K((0, (0, 0, 0)), (11, (-2, 0, 0)), (14, (-6, 0, 0), "snap"), (72, (-5, 0, 0)), (86, (0, 0, 0))))
        c.rot(low, K((0, (0, 0, 0)), (14, (-8, 0, 0), "snap"), (72, (-7, 0, 0)), (86, (0, 0, 0))))
    return finish(c)


def anim_abyssal_rend():
    """abyssal_rend 20+4+16 = 40: raises both claws crossed high over its head, arching back (0-16), rakes them down in
    a violent X before it at 20 (the wedge), bowed over them (to 28), straightens."""
    c = attack_clip("abyssal_rend", 20, 4, 16)
    hipT = T((0, (0, 0, 0)), (16, (0, -1.5, 0.5)), (20, (0, -5.0, -0.8), "snap"), (28, (0, -4.6, -0.6)), (40, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (16, (-3, 0, 0)), (20, (6, 0, 0), "snap"), (28, (5, 0, 0)), (40, (0, 0, 0)))
    planted(c, hipT, bodyT, feet=widen((-2.0, 0, 2.0), (2.0, 0, -2.0), (3, 8), (30, 36)),
            knee=lambda t: 6 * env(t, tk(8), tk(20), tk(28), tk(38)))
    c.rot("torso", K((0, (0, 0, 0)), (16, (-20, 0, 0), "io"), (20, (24, 0, 0), "snap"), (28, (22, 0, 0)), (40, (0, 0, 0), "io")))
    c.f("torso", "rotation", lambda t: (tremor(t, 20, 20.8, 26, 30, 1.4, 23), tremor(t, 20, 20.8, 26, 30, 1.0, 19, 2), 0))
    c.rot("neck", K((0, (0, 0, 0)), (16, (-10, 0, 0)), (20, (-14, 0, 0), "snap"), (28, (-12, 0, 0)), (40, (0, 0, 0))))
    for s, nm in SIDES:
        c.rot(f"{nm}_arm", K((0, (0, 0, 0)), (8, M((-100, 0, 20), s)), (16, M((-170, -2, 6), s), "out"),
                            (18, M((-130, -18, 0), s), "in"), (20, M((-80, -28, 0), s), "lin"), (28, M((-76, -26, 2), s)),
                             (40, (0, 0, 0), "io")))
        c.rot(f"{nm}_forearm", K((0, (0, 0, 0)), (16, (2, 0, 0)), (20, (-6, 0, 0), "snap"), (28, (-8, 0, 0)), (40, (0, 0, 0))))
        c.rot(f"{nm}_hand", K((0, (0, 0, 0)), (16, (-25, 0, 0)), (20, (25, 0, 0), "snap"), (28, (22, 0, 0)), (40, (0, 0, 0))))
    c.rot("spines", K((0, (0, 0, 0)), (16, (-6, 0, 0)), (20, (8, 0, 0), "snap"), (40, (0, 0, 0))))
    star(c, ((0, 1.0), (16, 1.3), (20, 1.75, "snap"), (28, 1.5), (40, 1.0)))
    crown_lift(c, ((0, 0), (16, 2.5), (20, -1.0, "snap"), (28, -0.5), (40, 0)))
    shard_burst(c, ((0, 0), (16, -1.0), (20, 3.0, "snap"), (28, 2.5), (40, 0)))
    ambient(c, tk(40), amp=0.6)
    for k, (up, low) in enumerate(CLOAK):
        c.rot(up, K((0, (0, 0, 0)), (16, (-4, 0, 0)), (20, (6, 0, 0), "snap"), (28, (5, 0, 0)), (40, (0, 0, 0))))
        c.rot(low, K((0, (0, 0, 0)), (17, (-5, 0, 0)), (21, (8, 0, 0), "snap"), (40, (0, 0, 0))))
    return finish(c)


def anim_shadow_step():
    """shadow_step 14+4+12 = 30 (the gap closer): sinks into a crouch, its cloak wrapping forward round it and its arms
    drawn in (0-6), is drawn thin into the shadows (6-8), steps out of them behind its target at 8 (the server's step,
    beat "step") wide and low, its left claw already wound back high, and cleaves backhand across before it at 14 (the
    cone toward its target), follows through, recovers."""
    c = attack_clip("shadow_step", 14, 4, 12)
    st = beat("attack.shadow_step", "step", (8,))[0]
    hipT = T((0, (0, 0, 0)), (6, (0, -7.0, 0.8)), (st - 1, (0, -7.5, 0.8)), (st, (0, -4.0, 0.2), "snap"), (12, (0, -2.5, 0.4)),
             (14, (0, -4.5, -0.8), "snap"), (18, (0, -4.0, -0.6)), (30, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (6, (10, 0, 0)), (st - 1, (10, 0, 0)), (st, (4, -10, 0), "snap"), (12, (2, -12, 0)),
              (14, (4, 10, 0), "snap"), (18, (4, 12, 0)), (30, (0, 0, 0)))
    planted(c, hipT, bodyT, feet=lambda t: stance(1.5 * env(t, tk(st), tk(st + 1), tk(22), tk(29)),
                                                  (1.5 * env(t, tk(st), tk(st + 1), tk(22), tk(29)), -1.5 * env(t, tk(st), tk(st + 1), tk(22), tk(29)))),
            knee=lambda t: 6 * env(t, tk(2), tk(6), tk(18), tk(28)))
    c.rot("torso", K((0, (0, 0, 0)), (6, (20, 0, 0)), (st - 1, (22, 0, 0)), (st, (6, -30, 0), "snap"), (12, (4, -36, 2)),
                     (14, (10, 30, -2), "snap"), (18, (12, 36, -3)), (30, (0, 0, 0), "io")))
    c.f("torso", "rotation", lambda t: (tremor(t, 14, 14.8, 17, 20, 1.2, 24), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (6, (-12, 0, 0)), (st, (-6, 22, 0), "snap"), (14, (-6, -22, 0), "snap"), (30, (0, 0, 0))))
    # drawn in before its chest as it sinks (both arms), then out of the shadows: the left wound back high and swept
    # across at the impact, the right thrown out for balance
    inR, inL = M((-60, 30, -4), -1), M((-60, 30, -4), 1)
    c.rot("right_arm", K((0, (0, 0, 0)), (6, M((-58, 28, -2), -1)), (st - 1, inR), (st + 1, (-40, 10, 20), "snap"), (14, (-30, 0, 40), "snap"),
                         (18, (-26, 0, 42)), (30, (0, 0, 0), "io")))
    c.rot("left_arm", K((0, (0, 0, 0)), (6, M((-58, 28, -2), 1)), (st - 1, inL), (st + 1, (-70, -90, 0), "snap"), (12, (-84, -112, 0)),
                        (14, (-100, -14, -14), "lin"), (17, (-86, 24, -8), "out"), (30, (0, 0, 0), "io")))
    c.rot("right_forearm", K((0, (0, 0, 0)), (6, (-96, 0, 0)), (st - 1, (-100, 0, 0)), (st + 1, (-30, 0, 0), "snap"), (14, (-14, 0, 0)),
                             (30, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (6, (-96, 0, 0)), (st - 1, (-100, 0, 0)), (st + 1, (-36, 0, 0), "snap"), (12, (-38, 0, 0)),
                            (14, (-6, 0, 0), "lin"), (17, (-10, 0, 0)), (30, (0, 0, 0))))
    c.rot("left_hand", K((0, (0, 0, 0)), (12, (-20, 0, -25)), (14, (10, 0, 10), "snap"), (30, (0, 0, 0))))
    warp(c, st - 1, st)
    star(c, ((0, 1.0), (6, 0.6), (st - 1, 0.4), (st, 1.5, "snap"), (14, 1.6, "snap"), (20, 1.2), (30, 1.0)))
    halo_scale(c, ((0, 1.0), (st - 2, 1.0), (st - 1, 0.6, "in"), (st, 1.2, "snap"), (st + 3, 1.0, "out"), (30, 1.0)))
    shard_burst(c, ((0, 0), (st - 1, -2.5), (st, 3.0, "snap"), (12, 1.0), (14, 2.5, "snap"), (30, 0)))
    ambient(c, tk(30), amp=0.5)
    for k, (up, low) in enumerate(CLOAK):
        c.rot(up, K((0, (0, 0, 0)), (6, (-14 - 3 * k, 0, 0)), (st - 1, (-16, 0, 0)), (st, (12, 0, 0), "snap"), (14, (8, 0, 0)), (30, (0, 0, 0))))
        c.rot(low, K((0, (0, 0, 0)), (6, (-10, 0, 0)), (st, (14, 0, 0), "snap"), (30, (0, 0, 0))))
    return finish(c)


def anim_void_snare():
    """void_snare 12+6+12 = 30 (anti-air): leans back and raises its right claw to the flier above, open, the chain
    widening from its chest, the left arm back for balance (0-8), clenches it (8-11), and hauls it down to its hip at
    12 with a heave of its whole body (the snare strikes and drags the flier down), holds the haul, straining (12-18),
    recovers."""
    c = attack_clip("void_snare", 12, 6, 12)
    hipT = T((0, (0, 0, 0)), (8, (0, -1.0, 0.6)), (11, (0, -0.5, 0.8)), (12, (0, -4.5, -0.6), "snap"), (18, (0, -4.0, -0.4)), (30, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (8, (-6, 6, 0)), (11, (-7, 6, 0)), (12, (8, -6, 0), "snap"), (18, (7, -6, 0)), (30, (0, 0, 0)))
    planted(c, hipT, bodyT, feet=widen((-1.5, 0, 2.5), (2.0, 0, -2.0), (1, 6), (20, 26)),
            knee=lambda t: 5 * env(t, tk(4), tk(12), tk(18), tk(28)))
    c.rot("torso", K((0, (0, 0, 0)), (8, (-14, 12, 0), "io"), (11, (-16, 14, 0)), (12, (16, -10, 0), "snap"), (18, (14, -10, 0)),
                     (30, (0, 0, 0), "io")))
    c.f("torso", "rotation", lambda t: (tremor(t, 12, 13, 16, 19, 1.2, 22), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (8, (-10, -6, 0)), (12, (-4, 6, 0), "snap"), (30, (0, 0, 0))))
    c.rot("right_arm", K((0, (0, 0, 0)), (8, (-168, -10, 10), "out"), (11, (-160, -8, 8)), (12, (30, 0, 14), "snap"), (18, (28, 0, 14)),
                         (30, (0, 0, 0), "io")))
    c.rot("right_forearm", K((0, (0, 0, 0)), (8, (6, 0, 0)), (11, (-20, 0, 0)), (12, (-30, 0, 0), "snap"), (18, (-28, 0, 0)), (30, (0, 0, 0))))
    c.rot("right_hand", K((0, (0, 0, 0)), (8, (-30, 0, 20)), (11, (30, 0, -10)), (12, (40, 0, -10), "snap"), (30, (0, 0, 0))))
    c.rot("left_arm", K((0, (0, 0, 0)), (8, (30, 0, -24)), (12, (-40, 0, -20), "snap"), (18, (-38, 0, -20)), (30, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (8, (-20, 0, 0)), (12, (-50, 0, 0), "snap"), (30, (0, 0, 0))))
    c.rot("spines", K((0, (0, 0, 0)), (8, (-4, 0, 0)), (12, (6, 0, 0), "snap"), (30, (0, 0, 0))))
    star(c, ((0, 1.0), (8, 1.3), (12, 1.6, "snap"), (18, 1.3), (30, 1.0)))
    crown_lift(c, ((0, 0), (8, 1.5), (12, -1.0, "snap"), (30, 0)))
    ambient(c, tk(30), amp=0.5)
    for k, (up, low) in enumerate(CLOAK):
        c.rot(up, K((0, (0, 0, 0)), (8, (4, 0, 0)), (12, (-6, 0, 0), "snap"), (30, (0, 0, 0))))
    return finish(c, shrugs=("left",))


def anim_wraith_call():
    """wraith_call 15+4+11 = 30 (stage 2): raises its left claw to beckon, the right flung low and wide, the cloak
    billowing up as its wraiths tear free of it at 15, holds (to 21), recovers."""
    c = attack_clip("wraith_call", 15, 4, 11, ends=(2, 28))
    planted(c, T((0, (0, 0, 0)), (12, (0, -2.5, 0.4)), (15, (0, -0.5, 0), "snap"), (30, (0, 0, 0))), T((0, (0, 0, 0)), (12, (3, -6, 0)),
                                                                                                   (15, (-4, 4, 0), "snap"), (21, (-3, 4, 0)), (30, (0, 0, 0))),
            knee=lambda t: 4 * env(t, tk(4), tk(12), tk(14), tk(20)))
    c.rot("torso", K((0, (0, 0, 0)), (12, (6, -12, 4), "io"), (15, (-12, 10, -3), "snap"), (21, (-10, 8, -2)), (30, (0, 0, 0), "io")))
    c.rot("neck", K((0, (0, 0, 0)), (12, (8, 0, 0)), (15, (-20, 0, 6), "snap"), (21, (-18, 0, 5)), (30, (0, 0, 0))))
    c.rot("left_arm", K((0, (0, 0, 0)), (12, (-60, 0, 10)), (15, (-158, 0, 18), "snap"), (21, (-154, 0, 20)), (30, (0, 0, 0), "io")))
    c.rot("left_forearm", K((0, (0, 0, 0)), (12, (-70, 0, 0)), (15, (14, 0, 0), "snap"), (21, (10, 0, 0)), (30, (0, 0, 0))))
    c.rot("left_hand", K((0, (0, 0, 0)), (12, (30, 0, 0)), (15, (-30, 0, -20), "snap"), (30, (0, 0, 0))))
    c.rot("right_arm", K((0, (0, 0, 0)), (12, (20, 0, 10)), (15, (-10, 0, 58), "snap"), (21, (-8, 0, 55)), (30, (0, 0, 0), "io")))
    c.rot("right_forearm", K((0, (0, 0, 0)), (12, (-40, 0, 0)), (15, (-8, 0, 0), "snap"), (30, (0, 0, 0))))
    c.rot("right_hand", K((0, (0, 0, 0)), (15, (0, 0, 25), "snap"), (30, (0, 0, 0))))
    c.rot("spines", K((0, (0, 0, 0)), (12, (4, 0, 0)), (15, (-8, 0, 0), "snap"), (30, (0, 0, 0))))
    star(c, ((0, 1.0), (12, 1.2), (15, 1.55, "snap"), (30, 1.0)))
    crown_lift(c, ((0, 0), (12, 1.5), (15, 4.0, "snap"), (30, 0)))
    ambient(c, tk(30), amp=0.6)
    for k, (up, low) in enumerate(CLOAK):
        c.rot(up, K((0, (0, 0, 0)), (12, (-2, 0, 0)), (15, (12, 0, 0), "snap"), (21, (10, 0, 0)), (30, (0, 0, 0))))
        c.rot(low, K((0, (0, 0, 0)), (13, (-4, 0, 0)), (16, (14, 0, 0), "snap"), (22, (11, 0, 0)), (30, (0, 0, 0))))
    return finish(c)


def anim_collapse():
    """collapse 25+4+11 = 40 (stage 2): rears up with its claws raised high, arching back, the crown lifting (0-20),
    drives both claws down into the ground before it at 25 in a deep crouch (the ground caves in where it showed), holds
    them there, shaking (to 30), rises."""
    c = attack_clip("collapse", 25, 4, 11, ends=(2, 38))
    hipT = T((0, (0, 0, 0)), (20, (0, 0.5, 0.4)), (25, (0, -12.0, -1.0), "in3"), (30, (0, -11.6, -0.8)), (40, (0, 0, 0), "io"))
    bodyT = T((0, (0, 0, 0)), (20, (-6, 0, 0)), (25, (16, 0, 0), "in3"), (30, (15, 0, 0)), (40, (0, 0, 0)))
    planted(c, hipT, bodyT, feet=widen((-2.5, 0, 1.5), (2.5, 0, -1.0), (3, 9), (31, 37)),
            extra_hip=lambda t: (0, tremor(t, 25, 25.5, 28, 32, 0.5, 30), 0), knee=lambda t: 10 * env(t, tk(18), tk(25), tk(30), tk(38)))
    c.rot("torso", K((0, (0, 0, 0)), (20, (-16, 0, 0), "io"), (25, (40, 0, 0), "in3"), (30, (38, 0, 0)), (40, (0, 0, 0), "io")))
    c.f("torso", "rotation", lambda t: (tremor(t, 25, 25.6, 28, 32, 1.5, 24), tremor(t, 25, 25.6, 28, 32, 1.0, 20, 3), 0))
    c.rot("neck", K((0, (0, 0, 0)), (20, (-10, 0, 0)), (25, (-22, 0, 0), "in3"), (30, (-20, 0, 0)), (40, (0, 0, 0))))
    sym(c, "{}_hand", (0, (0, 0, 0)), (20, (-30, 0, 0)), (25, (30, 0, 0), "in3"), (30, (28, 0, 0)), (40, (0, 0, 0)))
    hits = {s: solve(c, 25, s, MP((-13.0, 0.4, -26.0), s), (-75, 0, 6, -10), strict=CONTACT_TOL) for s, _ in SIDES}
    for s, nm in SIDES:
        h = hits[s]
        solved_arm(c, nm, ((0, ((0, 0, 0), 0)), (12, (M((-120, 0, 8), s), -30)), (20, (M((-160, 0, -8), s), -26), "out"),
                           (25, h, "in3"), (30, h), (40, ((0, 0, 0), 0), "io")))
    c.rot("spines", K((0, (0, 0, 0)), (20, (-5, 0, 0)), (25, (8, 0, 0), "in3"), (30, (6, 0, 0)), (40, (0, 0, 0))))
    star(c, ((0, 1.0), (20, 1.25), (25, 1.6, "snap"), (30, 1.4), (40, 1.0)))
    crown_lift(c, ((0, 0), (20, 2.0), (25, -2.0, "snap"), (30, -1.5), (40, 0)))
    shard_burst(c, ((0, 0), (20, -1.0), (25, 3.5, "snap"), (30, 3.0), (40, 0)))
    ambient(c, tk(40), amp=0.6)
    c.rot("tabard", K((0, (0, 0, 0)), (25, (-30, 0, 0), "in3"), (30, (-28, 0, 0)), (40, (0, 0, 0))))
    return finish(c, shrugs=())


def anim_void_chains():
    """void_chains 16+80+12 = 108 (stage 2): sweeps its arms back and out, coiling (0-12), flings them forward with its
    claws open as the chains lash out (12-16), clenches its fists as they lock at 16 and hauls them taut, its fists drawn
    back to its hips, leaning back, heaving and shaking (16-94: the yanks themselves come as the victims stray), lets
    them go and recovers (96-108)."""
    c = attack_clip("void_chains", 16, 80, 12, ends=(2, 106))
    hold = lambda t: env(t, tk(15), tk(18), tk(94), tk(100))
    heave = lambda t: (0.5 - 0.5 * math.cos(TAU * max(0.0, t - tk(16)) / tk(20))) * hold(t)
    planted(c, T((0, (0, 0, 0)), (12, (0, -2.0, 1.0)), (16, (0, -3.0, 0.2), "snap"), (94, (0, -3.0, 0.4)), (108, (0, 0, 0))),
            T((0, (0, 0, 0)), (12, (6, 0, 0)), (16, (-4, 0, 0), "snap"), (94, (-4, 0, 0)), (108, (0, 0, 0))),
            feet=widen((-2.0, 0, 2.5), (2.0, 0, -2.0), (2, 7), (98, 104)),
            extra_hip=lambda t: (0, -1.0 * heave(t), 0.6 * heave(t)), knee=lambda t: 6 * env(t, tk(6), tk(16), tk(94), tk(104)))
    c.rot("torso", K((0, (0, 0, 0)), (12, (14, 0, 0), "io"), (14, (-4, 0, 0)), (16, (-10, 0, 0), "snap"), (94, (-8, 0, 0)), (108, (0, 0, 0), "io")))
    c.f("torso", "rotation", lambda t: (-4 * heave(t) + tremor(t, 18, 22, 90, 96, 0.8, 21), tremor(t, 18, 22, 90, 96, 0.6, 17, 2), 0))
    c.rot("neck", K((0, (0, 0, 0)), (12, (-8, 0, 0)), (16, (6, 0, 0), "snap"), (94, (5, 0, 0)), (108, (0, 0, 0))))
    sym(c, "{}_arm", (0, (0, 0, 0)), (12, (30, 8, 52), "io"), (14, (-80, -10, 18), "in"), (16, (12, -4, 28), "snap"), (94, (14, -4, 26)),
        (108, (0, 0, 0), "io"))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (12, (-30, 0, 0)), (14, (-4, 0, 0)), (16, (-70, 0, 0), "snap"), (94, (-72, 0, 0)), (108, (0, 0, 0)))
    sym(c, "{}_hand", (0, (0, 0, 0)), (12, (20, 0, 0)), (14, (-30, 0, 0)), (16, (40, 0, 20), "snap"), (94, (40, 0, 20)), (108, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((10 * heave(t) + tremor(t, 18, 22, 90, 96, 1.4, 23, s), 0, 0), s))
    c.rot("spines", K((0, (0, 0, 0)), (12, (4, 0, 0)), (16, (-6, 0, 0), "snap"), (108, (0, 0, 0))))
    star(c, ((0, 1.0), (12, 1.2), (16, 1.5, "snap"), (94, 1.4), (108, 1.0)))
    c.f("chest_star", "scale", lambda t: (1 + 0.12 * heave(t),) * 3)
    shard_burst(c, ((0, 0), (12, -1.0), (16, 2.0, "snap"), (94, 2.0), (108, 0)))
    ambient(c, tk(108), amp=0.6)
    for k, (up, low) in enumerate(CLOAK):
        c.rot(up, K((0, (0, 0, 0)), (12, (-4, 0, 0)), (16, (8, 0, 0), "snap"), (94, (6, 0, 0)), (108, (0, 0, 0))))
    return finish(c)


def anim_unmaking():
    """unmaking 20+70+20 = 110 (the ultimate, stage 3): rises off the ground on the void, arms spread, the crown flung
    wide and the star blazing (0-18); four times it is drawn into the void and steps out of it beside one of them
    ("appear": 26, 44, 62, 80, the server's steps), gathers (3 ticks) and blasts it on "blast" (34, 52, 70, 88) with
    its arms thrust out and down; sinks back to the ground and recovers (88-110)."""
    c = attack_clip("unmaking", 20, 70, 20, ends=(3, 106))
    appear = beat("attack.unmaking", "appear", (26, 44, 62, 80))
    blasts = beat("attack.unmaking", "blast", (34, 52, 70, 88))
    up = lambda t: env(t, tk(2), tk(16), tk(92), tk(106))
    bl_ = lambda t: sum(math.exp(-((t / 0.05 - k) / 1.6) ** 2) for k in blasts)
    pre = lambda t: sum(math.exp(-((t / 0.05 - k + 3) / 1.6) ** 2) for k in blasts)
    rise = lambda t: 5.0 * up(t) + 0.8 * math.sin(TAU * t / tk(36)) * up(t)

    def feet(t):
        r = rise(t)
        return {"right": ((0.0, r * 0.95 + 1.5 * up(t), 0.8 * up(t)), (30 * up(t), 0, 0)),
                "left": ((0.0, r * 0.95 + 0.8 * up(t), -0.6 * up(t)), (26 * up(t), 0, 0))}
    planted(c, T((0, (0, 0, 0)), (110, (0, 0, 0))), T((0, (0, 0, 0)), (110, (0, 0, 0))), feet=feet,
            extra_hip=lambda t: (0.0, rise(t), 0.0))
    warps(c, [(a - 1, a) for a in appear], 110)
    c.f("torso", "rotation", lambda t: (-8 * up(t) + 10 * pre(t) - 8 * bl_(t), 0, 0))
    c.f("neck", "rotation", lambda t: (-10 * up(t) + 8 * pre(t) - 6 * bl_(t), 0, 0))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((-10 * up(t) - 55 * pre(t) - 20 * bl_(t), -20 * pre(t), 70 * up(t) - 48 * pre(t) - 10 * bl_(t)), s))
        c.f(f"{nm}_forearm", "rotation", lambda t: (-12 * up(t) - 40 * pre(t) + 10 * bl_(t), 0, 0))
        c.f(f"{nm}_hand", "rotation", lambda t, s=s: M((-15 * up(t) + 20 * bl_(t), 0, 25 * up(t) + 20 * bl_(t)), s))
    c.f("spines", "rotation", lambda t: (-6 * up(t) - 4 * bl_(t), 0, 0))
    c.f("chest_star", "scale", lambda t: (1 + 0.4 * up(t) + 0.6 * bl_(t) - 0.3 * pre(t),) * 3)
    c.f("halo", "scale", lambda t: (1 + 0.4 * up(t) + 0.25 * bl_(t), 1 + 0.4 * up(t) + 0.25 * bl_(t), 1))
    from void_sovereign import shard_dir as sdir
    for i in range(shard_count()):
        c.f(shard_name(i), "position", lambda t, d=sdir(i): tuple(d * (4.0 * up(t) + 2.0 * bl_(t) - 2.0 * pre(t))))
    c.f("crown", "position", lambda t: (0, 2.0 * up(t), 0))
    ambient(c, tk(110), amp=1.0)
    for k, (u, lo) in enumerate(CLOAK):
        c.f(u, "rotation", lambda t: (12 * up(t) + 6 * bl_(t), 0, 0))
        c.f(lo, "rotation", lambda t, k=k: (10 * up(t) + 3 * math.sin(TAU * 2 * t / tk(110) + k) * up(t), 0, 0))
    for s, nm in SIDES:
        c.f(f"cloak_{nm}", "rotation", lambda t, s=s: (0, 0, -s * (9 * up(t) + 6 * bl_(t))))
    c.f("tabard", "rotation", lambda t: (-10 * up(t), 0, 0))
    return finish(c)


def anim_abyssal_throne():
    """abyssal_throne 30+6+14 = 50 (stage 3): spreads its arms wide and low over the floor, palms down, sinking as the
    ground shudders (0-14), rises tall with its arms sweeping up over its head, the crown lifting and the star swelling
    (14-26), brings its claws down and out to its sides at 30, palms down, commanding the floor to fall (the rings begin),
    holds it, its chin raised, imperious (30-36), recovers."""
    c = attack_clip("abyssal_throne", 30, 6, 14, ends=(3, 46))
    hipT = T((0, (0, 0, 0)), (14, (0, -3.0, 0.4)), (26, (0, 0.8, 0)), (30, (0, -2.0, 0), "snap"), (36, (0, -1.8, 0)), (50, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (14, (5, 0, 0)), (26, (-4, 0, 0)), (30, (0, 0, 0), "snap"), (50, (0, 0, 0)))
    planted(c, hipT, bodyT, feet=widen((-2.5, 0, 0.5), (2.5, 0, 0.5), (2, 8), (40, 46)),
            extra_hip=lambda t: (0, tremor(t, 4, 8, 12, 16, 0.4, 30), 0), knee=lambda t: 6 * env(t, tk(4), tk(14), tk(22), tk(26)))
    c.rot("torso", K((0, (0, 0, 0)), (14, (14, 0, 0), "io"), (26, (-12, 0, 0), "io"), (30, (-4, 0, 0), "snap"), (36, (-5, 0, 0)), (50, (0, 0, 0), "io")))
    c.f("torso", "rotation", lambda t: (tremor(t, 30, 30.6, 33, 36, 1.2, 22), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (14, (8, 0, 0)), (26, (-10, 0, 0)), (30, (-14, 0, 0), "snap"), (36, (-14, 0, 0)), (50, (0, 0, 0))))
    sym(c, "{}_arm", (0, (0, 0, 0)), (14, (-30, 0, 60), "io"), (26, (-20, 0, 160), "io"), (30, (-6, 0, 58), "snap"), (36, (-6, 0, 56)),
        (50, (0, 0, 0), "io"))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (14, (-10, 0, 0)), (26, (-16, 0, 0)), (30, (-4, 0, 0), "snap"), (50, (0, 0, 0)))
    sym(c, "{}_hand", (0, (0, 0, 0)), (14, (0, 0, -20)), (26, (0, 0, 10)), (30, (0, 0, -30), "snap"), (36, (0, 0, -28)), (50, (0, 0, 0)))
    c.rot("spines", K((0, (0, 0, 0)), (14, (4, 0, 0)), (26, (-8, 0, 0)), (30, (6, 0, 0), "snap"), (50, (0, 0, 0))))
    star(c, ((0, 1.0), (14, 1.1), (26, 1.8, "in"), (30, 2.0, "snap"), (36, 1.6), (50, 1.0)))
    halo_scale(c, ((0, 1.0), (26, 1.3), (30, 1.5, "snap"), (36, 1.4), (50, 1.0)))
    crown_lift(c, ((0, 0), (26, 4.0), (30, 3.0, "snap"), (36, 3.0), (50, 0)))
    shard_burst(c, ((0, 0), (14, -1.0), (26, 2.0), (30, 5.0, "snap"), (36, 4.5), (50, 0)))
    ambient(c, tk(50), amp=0.8)
    for k, (up, low) in enumerate(CLOAK):
        c.rot(up, K((0, (0, 0, 0)), (14, (-4, 0, 0)), (26, (6, 0, 0)), (30, (14, 0, 0), "snap"), (36, (12, 0, 0)), (50, (0, 0, 0))))
        c.rot(low, K((0, (0, 0, 0)), (31, (16, 0, 0), "snap"), (37, (12, 0, 0)), (50, (0, 0, 0))))
    return finish(c)


# ------------------------------------------------------------------------------------------------ scenes

# A kneeling foot: on its toes, the heel up (its pitch, degrees), the knee just on the ground.
KNEEL_PITCH = 40
KNEEL_ANKLE = (7.0, 10.0)   # how far the ankle steps up and back as the foot tips onto its toes
KNEEL_HIP = -11.0


def kneel_feet(t, right=None, left=None):
    """Feet for kneeling: each side (t0, t1) steps its ankle back and tips the foot onto its toes (the knee comes down
    with the hip), or None to keep it planted; ``(t0, t1, t2, t3)`` also steps back up. A side given as "down" kneels
    from the start."""
    k = t / 0.05
    out = {}
    for nm, spec, sx in (("right", right, -0.5), ("left", left, 0.5)):
        off = (sx, KNEEL_ANKLE[0], KNEEL_ANKLE[1])
        if spec is None:
            out[nm] = ((0, 0, 0), (0, 0, 0))
            continue
        a, b = spec[0], spec[1]
        p = rk.step_arc(k, a, b, (0, 0, 0), off, 2.5)
        pitch = KNEEL_PITCH * min(1.0, max(0.0, (k - a) / (b - a)))
        if len(spec) > 2 and k > spec[2]:
            p = rk.step_arc(k, spec[2], spec[3], off, (0, 0, 0), 2.5)
            pitch = KNEEL_PITCH * (1 - min(1.0, max(0.0, (k - spec[2]) / (spec[3] - spec[2]))))
        out[nm] = (tuple(p), (pitch, 0, 0))
    return out


def anim_stagger():
    """stagger (50): rocked back (0-4), sinks onto its right knee, the left foot stepped forward, leaning over it with its
    right claw on the ground and the left on its knee, head hanging, the star dim, the crown's shards sagging, twitching
    (4-38), pushes back up (38-50)."""
    assert TIMINGS.scene("stagger") == 50, "stagger: authored for 50 ticks"
    c = Clip("stagger", tk(TIMINGS.scene("stagger")))
    hipT = T((0, (0, 0, 0)), (4, (0, -0.8, 2.0), "out"), (12, (0.8, KNEEL_HIP + 1.0, 1.0)), (38, (0.8, KNEEL_HIP + 1.4, 1.0)),
             (48, (0, -0.6, 0)), (50, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (4, (-6, 0, 0), "out"), (12, (12, -6, 2)), (38, (12, -6, 2)), (48, (1, 0, 0)), (50, (0, 0, 0)))
    twitch = lambda t: sum(pulse(t, a, 1, 4) for a in (17, 26, 33))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -0.5 * twitch(t), 0)), body_rot=v3(bodyT),
                 feet=lambda t: {**kneel_feet(t, right=(3, 10, 39, 47)),
                                 "left": (tuple(rk.step_arc(t / 0.05, 3, 9, (0, 0, 0), (1.0, 0, -9.0), 3.0) if t / 0.05 < 39 else
                                                rk.step_arc(t / 0.05, 40, 47, (1.0, 0, -9.0), (0, 0, 0), 3.0)), (0, 0, 0))},
                 knee_out=lambda t: 6 * env(t, tk(4), tk(12), tk(38), tk(48)))
    c.rot("torso", K((0, (0, 0, 0)), (4, (-14, 0, 0), "out"), (12, (38, -6, -1)), (38, (36, -6, -1)), (48, (2, 0, 0)), (50, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (3 * twitch(t), 2 * shake(t, 9, 1.0, 2) * env(t, tk(12), tk(16), tk(34), tk(38)), 0))
    c.rot("neck", K((0, (0, 0, 0)), (4, (-10, 0, 0), "out"), (12, (10, 0, 0)), (38, (10, 0, 0)), (46, (0, 0, 0))))
    c.rot("head", K((0, (0, 0, 0)), (4, (-14, 0, 0), "out"), (12, (20, 0, 6)), (38, (18, 0, 6)), (42, (-4, 0, 0)), (50, (0, 0, 0))))
    c.f("head", "rotation", lambda t: (0, 6 * math.sin(TAU * (t - tk(18)) / 1.1) * env(t, tk(18), tk(24), tk(32), tk(38)), 0))
    claw_r = solve(c, 12, -1, (-16.0, 0.4, -18.0), (-30, 0, 10, -20), strict=CONTACT_TOL)
    c.rot("right_arm", K((0, (0, 0, 0)), (4, (24, 0, 34), "out"), (12, tuple(claw_r.arm)), (38, tuple(claw_r.arm)), (48, (-4, 0, 2)),
                         (50, (0, 0, 0))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (4, (-20, 0, 0)), (12, tuple(claw_r.fore)), (38, tuple(claw_r.fore)), (50, (0, 0, 0))))
    c.rot("left_arm", K((0, (0, 0, 0)), (4, M((24, 0, 34), 1), "out"), (12, (-36, -10, -6)), (38, (-36, -10, -6)), (48, M((-4, 0, 2), 1)),
                        (50, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (4, (-20, 0, 0)), (12, (-40, 0, 0)), (38, (-40, 0, 0)), (50, (0, 0, 0))))
    star(c, ((0, 1.0), (4, 1.35), (12, 0.6), (38, 0.6), (46, 1.0)))
    c.f("chest_star", "scale", lambda t: (1 - 0.3 * twitch(t),) * 3)
    crown_lift(c, ((0, 0), (4, 1.0), (12, -2.0), (38, -2.0), (46, 0)))
    shard_burst(c, ((0, 0), (4, 2.0, "out"), (12, -2.5), (38, -2.5), (46, 0)))
    ambient(c, tk(50), amp=0.8)
    for k, (up, low) in enumerate(CLOAK):
        c.rot(up, K((0, (0, 0, 0)), (4, (8 + 3 * k, 0, 0), "out"), (12, (2, 0, 0)), (38, (2, 0, 0)), (50, (0, 0, 0))))
    finish(c)
    tabard_clear(c)
    return c


def _surge(c, S, a_keys, arms_wide, hunched, to, crown_peak=6.0, star_peak=2.1, jolt=(3, (0, 0.5, 1.2), "out")):
    """The stage changes' shared shape: from the stage before's posture (gone by 4), the lead-in keys ``a_keys`` (torso,
    arms), then the surge on ``S``: arms flung wide, head back, the crown flared and the star blazing; held shaking (to
    44), settling into stage ``to``'s posture by 62. ``jolt``: the pelvis's key as the jolt lands (phase3 drops it).
    The last boss of the modpack: the surge is its biggest pose (arched back, the arms torn up into a V, the crown and
    the star at their widest), held shaking hard."""
    if to > 1:
        posed(c, to - 1, lambda t: 1.0 - ramp(0, 4, "out")(t), stance=False)
    posed(c, to, ramp(44, 62), stance=False)

    def feet(t):
        """The old stage's stance held, then a step into the new one as it settles: the right foot (46-52), the left
        (50-56), each lifted as it moves, so no planted foot slides."""
        out, k = {}, t / 0.05
        for nm, at, sgn in (("right", 46, -1), ("left", 50, 1)):
            f = ease("io", min(1.0, max(0.0, (k - at) / 6.0)))
            fx = POSE[to - 1]["fx"] * (1 - f) + POSE[to]["fx"] * f
            out[nm] = ((sgn * fx, 2.6 * math.sin(math.pi * f), 0.0), (0.0, 0.0, 0.0))
        return out
    trem = lambda t: tremor(t, S + 2, S + 6, 42, 48, 1.6, 20)
    hipT = T((0, (0, 0, 0)), jolt, (S - 2, (0, -4.8, 0.8)), (S, (0, -0.2, 0.2), "snap"), (S + 4, (0, -0.4, 0.2)), (44, (0, -1.0, 0.2)),
             (62, (0, 0, 0)), (70, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (3, (-6, 0, 0), "out"), (S - 2, (hunched * 0.45, 0, 0)), (S, (-9, 0, 0), "snap"), (S + 4, (-7, 0, 0)),
              (44, (-6, 0, 0)), (62, (0, 0, 0)), (70, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, 0.4 * trem(t), 0)), body_rot=v3(bodyT), feet=feet,
                 knee_out=lambda t: float(T((0, (0, 0, 0)), (S - 2, (8, 0, 0)), (44, (4, 0, 0)), (62, (0, 0, 0)))(t)[0]))
    c.rot("torso", K(*a_keys["torso"], (S, (-30, 0, 0), "snap"), (S + 4, (-26, 0, 0)), (44, (-24, 0, 0)), (62, (0, 0, 0)), (70, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (1.4 * trem(t), shake(t, 16, 1.0, 3) * env(t, tk(S + 2), tk(S + 6), tk(42), tk(48)), 0))
    c.rot("neck", K((0, (0, 0, 0)), (3, (-6, 0, 0), "out"), (S - 2, (8, 0, 0)), (S, (-10, 0, 0), "snap"), (44, (-9, 0, 0)), (62, (0, 0, 0))))
    c.rot("head", K((0, (0, 0, 0)), (3, (-12, 0, 0), "out"), (S - 2, (18, 0, 0)), (S, (-32, 0, 0), "snap"), (44, (-28, 0, 0)), (62, (0, 0, 0)),
                    (70, (0, 0, 0))))
    sym(c, "{}_arm", *a_keys["arm"], (S, arms_wide, "snap"), (44, tuple(np.asarray(arms_wide) * 0.95)), (62, (0, 0, 0)), (70, (0, 0, 0)))
    sym(c, "{}_forearm", *a_keys["fore"], (S, (-18, 0, 0), "snap"), (44, (-20, 0, 0)), (62, (0, 0, 0)))
    sym(c, "{}_hand", (0, (0, 0, 0)), (S - 2, (20, 0, 0)), (S, (-20, 0, 30), "snap"), (44, (-18, 0, 28)), (62, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((shake(t, 23, 1.4, s) * env(t, tk(S + 2), tk(S + 6), tk(42), tk(48)), 0, 0), s))
        c.pos(f"{nm}_pauldron", K((0, (0, 0, 0)), (S - 2, MP((0.5, -1.0, 0), s)), (S, MP((-4.0, 5.5, 0), s), "snap"),
                                  (44, MP((-3.6, 4.8, 0), s)), (62, (0, 0, 0), "io")))
    c.rot("spines", K((0, (0, 0, 0)), (S - 2, (6, 0, 0)), (S, (-10, 0, 0), "snap"), (44, (-9, 0, 0)), (62, (0, 0, 0))))
    star(c, ((0, 1.0), (S - 2, 0.55), (S, star_peak, "snap"), (44, star_peak * 0.86), (62, 1.0)))
    halo_scale(c, ((0, 1.0), (S - 2, 0.75), (S, 1.45, "snap"), (44, 1.38), (62, 1.0)))
    crown_lift(c, ((0, 0), (S - 2, -1.5), (S, 4.0, "snap"), (44, 3.5), (62, 0)))
    shard_burst(c, ((0, 0), (S - 2, -2.0), (S, crown_peak, "snap"), (44, crown_peak * 0.83), (62, 0)))
    ambient(c, tk(70), amp=1.2)
    for k, (up, low) in enumerate(CLOAK):
        c.rot(up, K((0, (0, 0, 0)), (S - 2, (-4, 0, 0)), (S, (22, 0, 0), "snap"), (44, (18, 0, 0)), (62, (0, 0, 0))))
        c.rot(low, K((0, (0, 0, 0)), (S - 1, (-6, 0, 0)), (S + 2, (26, 0, 0), "snap"), (44, (20, 0, 0)), (62, (0, 0, 0))))
    return finish(c)


def anim_phase2():
    """phase2 (70): jolted as the void wells up in it (0-3), hunches, crossing its arms over its chest star (3-14), and on
    "surge" (16) flings them wide, chest out, head back, the crown flared, the star blazing, the cloak flung up; holds it,
    shaking (to 44), settles into its stage-2 stance (44-62)."""
    assert TIMINGS.scene("transition", "cinematic") == 70, "phase2: authored for a 70-tick stage change"
    c = Clip("phase2", tk(70))
    S = TIMINGS.beat("phase2", "surge")[0]
    return _surge(c, S, {"torso": ((0, (0, 0, 0)), (3, (-14, 0, 0), "out"), (S - 2, (26, 0, 0))),
                         "arm": ((0, (0, 0, 0)), (3, (10, 0, 30), "out"), (S - 2, (-72, -16, 24))),
                         "fore": ((0, (0, 0, 0)), (3, (-10, 0, 0), "out"), (S - 2, (-62, 0, 0)))},
                  (-10, 0, 128), 22.0, 1, crown_peak=8.0, star_peak=2.6)


def anim_phase3():
    """phase3 (70): doubled over as the void slams through it (0-5), rises with its claws climbing over its head (5-14),
    and on "surge" (16) throws them wide, head back, a roar, the crown flared further, the star blazing; holds it, shaking
    (to 44), settles into its stage-3 stance (44-62; it starts from stage 2's, doubled over out of it by 4)."""
    assert TIMINGS.scene("transition", "cinematic") == 70, "phase3: authored for a 70-tick stage change"
    c = Clip("phase3", tk(70))
    S = TIMINGS.beat("phase3", "surge")[0]
    return _surge(c, S, {"torso": ((0, (0, 0, 0)), (4, (42, 0, 0), "snap"), (S - 2, (-10, 0, 0), "out")),
                         "arm": ((0, (0, 0, 0)), (4, (-50, 0, 10), "snap"), (S - 2, (-14, 0, 150), "out")),
                         "fore": ((0, (0, 0, 0)), (4, (-48, 0, 0), "snap"), (S - 2, (-24, 0, 0), "out"))},
                  (-16, 0, 138), -6.0, 2, crown_peak=10.0, star_peak=3.0, jolt=(4, (0, -2.6, 1.8), "snap"))


def anim_intro():
    """intro (120): it kneels as it forms out of the void (VoidSovereign.onIntro's mist), head bowed, its claws on the
    ground, its halo gone and its star dark, the crown's shards lying on the floor round it; they rise and gather into
    its crown ("rise": 6, the last back by 30), the halo grows back, its star kindles on "ignite" (22, its centre on
    VoidSovereign.INTRO_STAR), it rises off its knees onto its feet (22-33: standing on "stand", which the clip shows on
    scene tick 39, ``lead_scene`` behind it, before the veterans' 40-tick cut), straightens and looks about the arena
    (33-60), gathers (60-68) and roars on "roar" (70: arms flung wide, head back, the crown flared, the star blazing),
    holds it (to 86), settles into the idle's pose (86-108)."""
    assert (TIMINGS.scene("intro", "cinematic"), TIMINGS.scene("intro", "veteran")) == (120, 40), "intro: authored for 120 / 40"
    c = Clip("intro", tk(120))
    RISE = TIMINGS.beat("intro", "rise")[0]
    IGN = TIMINGS.beat("intro", "ignite")[0]
    ST = TIMINGS.beat("intro", "stand")[0]
    ROAR = TIMINGS.beat("intro", "roar")[0]
    VET = TIMINGS.scene("intro", "veteran")
    assert IGN < ST and TIMINGS.scene_tick("intro", "veteran", ST) < VET <= TIMINGS.scene_tick("intro", "veteran", ROAR) and ROAR < 100,         "intro: the beats must fit the clip, and it must show standing before the veterans' cut (the clip lags lead_scene)"
    trem = lambda t: tremor(t, ROAR + 1, ROAR + 4, 84, 90, 1.0, 20)
    hipT = T((0, (0, KNEEL_HIP + 1.0, 1.0)), (IGN, (0, KNEEL_HIP + 1.0, 1.0)), (IGN + 6, (0, KNEEL_HIP + 6.0, 0.6), "io"),
             (ST, (0, 0, 0), "io"), (60, (0, 0, 0)), (ROAR - 2, (0, -3.5, 0.4)), (ROAR, (0, -0.5, 0.2), "snap"), (86, (0, -0.8, 0.2)),
             (108, (0, 0, 0), "io"), (120, (0, 0, 0)))
    bodyT = T((0, (12, 0, 0)), (IGN - 4, (12, 0, 0)), (ST, (0, 0, 0), "io"), (ROAR - 2, (6, 0, 0)), (ROAR, (-5, 0, 0), "snap"), (86, (-4, 0, 0)),
              (108, (0, 0, 0)), (120, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, 0.4 * trem(t), 0)), body_rot=v3(bodyT),
                 feet=lambda t: kneel_feet(t + tk(0), right=(-20, -10, IGN + 2, ST - 4), left=(-20, -10, IGN + 5, ST)),
                 knee_out=lambda t: float(T((0, (5, 0, 0)), (IGN, (5, 0, 0)), (ST, (0, 0, 0)), (ROAR - 2, (6, 0, 0)), (86, (3, 0, 0)), (108, (0, 0, 0)))(t)[0]))
    c.rot("torso", K((0, (38, 0, 0)), (IGN - 4, (38, 0, 0)), (IGN, (16, 0, 0), "out"), (ST, (-4, 0, 0), "io"), (44, (0, 0, 0)),
                     (52, (0, -14, 0), "io"), (60, (0, 10, 0), "io"), (ROAR - 2, (16, 0, 0), "io"), (ROAR, (-18, 0, 0), "snap"),
                     (86, (-16, 0, 0)), (108, (0, 0, 0), "io"), (120, (0, 0, 0))))
    c.f("torso", "rotation", lambda t: (1.4 * trem(t), shake(t, 16, 1.0, 3) * env(t, tk(ROAR + 1), tk(ROAR + 4), tk(84), tk(90)), 0))
    c.rot("neck", K((0, (14, 0, 0)), (IGN, (10, 0, 0)), (ST, (-4, 0, 0)), (44, (0, 0, 0)), (ROAR - 2, (6, 0, 0)), (ROAR, (-10, 0, 0), "snap"),
                    (86, (-9, 0, 0)), (108, (0, 0, 0)), (120, (0, 0, 0))))
    c.rot("head", K((0, (24, 0, 0)), (IGN - 2, (24, 0, 0)), (IGN + 2, (-10, 0, 0), "snap"), (ST, (-6, 0, 0)), (44, (0, 0, 0)),
                    (52, (0, -26, 0), "io"), (60, (0, 22, 0), "io"), (66, (4, 0, 0), "io"), (ROAR, (-24, 0, 0), "snap"), (86, (-22, 0, 0)),
                    (108, (0, 0, 0), "io"), (120, (0, 0, 0))))
    # claws on the ground before it while it kneels (solved, asserted), up at its sides as it stands
    down = {s: solve(c, 0, s, MP((-16.0, 0.4, -18.0), s), (-34, 0, 10, -24), strict=CONTACT_TOL) for s, _ in SIDES}
    for s, nm in SIDES:
        g = down[s]
        solved_arm(c, nm, ((0, g), (IGN - 4, g), (IGN + 2, (M((-30, 0, 30), s), -40), "out"), (ST, (M((-6, 0, 8), s), -10), "io"),
                           (60, ((0, 0, 0), 0)), (ROAR - 2, (M((-72, -16, 24), s), -62), "io"), (ROAR, (M((15, 0, 112), s), -16), "snap"),
                           (86, (M((14, 0, 108), s), -18)), (108, ((0, 0, 0), 0), "io"), (120, ((0, 0, 0), 0))))
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((shake(t, 23, 1.4, s) * env(t, tk(ROAR + 1), tk(ROAR + 4), tk(84), tk(90)), 0, 0), s))
    sym(c, "{}_hand", (0, (20, 0, 0)), (IGN - 4, (20, 0, 0)), (ST, (0, 0, 0)), (ROAR - 2, (20, 0, 0)), (ROAR, (-20, 0, 30), "snap"),
        (86, (-18, 0, 28)), (108, (0, 0, 0)), (120, (0, 0, 0)))
    c.rot("spines", K((0, (8, 0, 0)), (IGN, (8, 0, 0)), (ST, (0, 0, 0)), (ROAR - 2, (6, 0, 0)), (ROAR, (-10, 0, 0), "snap"), (86, (-9, 0, 0)),
                      (108, (0, 0, 0))))
    # the star kindles on "ignite"; the halo grows back as the shards gather
    star(c, ((0, 0.02), (IGN - 1, 0.05), (IGN, 1.6, "snap"), (IGN + 6, 1.0, "out"), (ROAR - 2, 0.7), (ROAR, 2.2, "snap"), (86, 1.9),
             (108, 1.0), (120, 1.0)))
    halo_scale(c, ((0, 0.01), (RISE + 10, 0.01), (30, 1.0, "out"), (ROAR, 1.45, "snap"), (86, 1.38), (108, 1.0), (120, 1.0)))
    crown_lift(c, ((0, 0), (30, 0), (ROAR - 2, -1.0), (ROAR, 4.0, "snap"), (86, 3.5), (108, 0)))
    shard_burst(c, ((0, 0), (32, 0), (ROAR - 2, -2.0), (ROAR, 6.0, "snap"), (86, 5.0), (108, 0)))
    for k, (up, low) in enumerate(CLOAK):
        c.rot(up, K((0, (-6, 0, 0)), (IGN, (-6, 0, 0)), (ST, (0, 0, 0)), (ROAR - 2, (-4, 0, 0)), (ROAR, (14, 0, 0), "snap"), (86, (12, 0, 0)),
                    (108, (0, 0, 0))))
        c.rot(low, K((0, (0, 0, 0)), (ROAR - 1, (-6, 0, 0)), (ROAR + 2, (18, 0, 0), "snap"), (86, (14, 0, 0)), (108, (0, 0, 0))))
    ambient(c, tk(120), amp=1.0, shards=0.0)
    shards_flight(c, c, down=False, t0=RISE, t1=30)
    finish(c, ends="end")
    tabard_clear(c)
    star_point_check(c, flash_ticks("intro", 120, IGN), "intro_star")
    ground_check(c, 0, 120, skip=tuple(shard_name(i) for i in range(shard_count())))
    return c


def flash_ticks(scene, clip_ticks, beat, frames=2):
    """The clip ticks an effect Java fires on a scene clip's beat (``sceneTickOf``) finds the body on: its first
    ``frames`` scene ticks, in both modes of the scene (the death's and a stage change's plain mode plays the clip faster;
    the veterans' intro at 1, as the cinematic one). Sorted, not rounded."""
    modes = {"death": ("cinematic", "plain"), "transition": ("cinematic", "plain"), "intro": ("cinematic", "veteran")}[scene]
    out = set()
    for mode in modes:
        fire = TIMINGS.scene_tick(scene, mode, beat, clip_ticks)
        out |= {round(TIMINGS.clip_tick(scene, mode, fire + k, clip_ticks), 4) for k in range(frames)}
    return sorted(out)


def dome_scale(t, ticks):
    """An Fx2 dome's size at t ticks into its life, a share of its radius (Fx2Hits.domeScale, without SPREAD): it swells
    with an overshoot over its first max(3, 0.15 x ticks) ticks, holds, and swells 12 % more as it pops over its last
    max(2, 0.12 x ticks)."""
    x = min(max(t / min(max(ticks * 0.15, 3), 8), 0.0), 1.0)
    grow = (1 - (1 - x) ** 3) * (1 + 0.08 * math.sin(x * math.pi))
    pop_len = min(max(ticks * 0.12, 2), 6)
    e = min(max((t - (ticks - pop_len)) / pop_len, 0.0), 1.0)
    return grow * (1 + 0.12 * e * e * (3 - 2 * e))


def flash_check(c, beat):
    """The death's flash (VoidSovereign.deathFx's sphere on DEATH_STAR: the point "death_flash", radius and ticks) holds
    the chest star inside it at every quarter tick of its life, in both modes: the flash fired on the scene tick the clip
    shows ``beat`` grows from nothing (the star must be on its middle then) to its radius, drawn at the death's stage size
    (stage 3: model pixels are 1 / 16 block times that size)."""
    from void_sovereign import CAV
    radius, ticks = TIMINGS.point("death_flash")[:2]
    px = radius * 16 / TIMINGS.point("stage_size")[2]
    want = np.array(TIMINGS.point("death_star"))
    for mode in ("cinematic", "plain"):
        fire = TIMINGS.scene_tick("death", mode, beat, 140)
        worst, grown = (-1e9, 0, 0, 0), (-1e9, 0, 0, 0)
        for q in range(int(ticks * 4)):
            t = q / 4
            ct = TIMINGS.clip_tick("death", mode, fire + t, 140)
            d = float(np.linalg.norm(rk.world_point(rig(), c, tk(ct), "chest_star", CAV) - want))
            room = max(px * dome_scale(t, ticks), 0.5)   # half a pixel as it appears
            worst = max(worst, (d - room, t, ct, d))
            if t >= 1:
                grown = max(grown, (d - room, t, ct, d))
        print(f"  {c.name}: the star under the flash ({mode}): {-worst[0]:.2f} px inside its edge at worst (its tick {worst[1]:g}); "
              f"once it has swelled, {grown[3]:.1f} px out at its tick {grown[1]:g} (clip {grown[2]:g}), {-grown[0]:.1f} px inside")
        assert worst[0] <= 0, (f"{c.name}: the star leaves the flash ({mode}) at its tick {worst[1]:g} (clip {worst[2]:g}): "
                               f"{worst[3]:.1f} px from its middle, {worst[0]:.1f} px past its edge")


def star_point_check(c, ticks, point):
    """The chest star's centre on the exported point (VoidSovereign.INTRO_STAR / DEATH_STAR) at each of those ticks of the
    clip (an effect fired on a beat sits there while its first ticks show: ``flash_ticks``)."""
    from void_sovereign import CAV
    want = np.array(TIMINGS.point(point))
    for tick in ([ticks] if np.isscalar(ticks) else ticks):
        now = rk.world_point(rig(), c, tk(tick), "chest_star", CAV)
        d = float(np.linalg.norm(now - want))
        print(f"  {c.name}: the star at tick {tick:g} is at {np.round(now, 1).tolist()} (exported {want.tolist()}, off by {d:.2f})")
        assert d <= 1.0, f"{c.name}: the star is {d:.2f} off {point} at tick {tick:g}: measure it and update the Java constant"


def anim_death():
    """death (140, held): rocked by the blow (0-5); clutches its guttering star with its right claw, reeling back a step
    (5-28); its halo breaks on "halo" (30) and the crown's shards fall to the floor round it (32-58); it sinks onto both
    knees (36-62, kneeling on "kneel"), its claws on the ground before it, head hanging, the star dimming; it shudders as
    the star flares one last time (84-95) and implodes on "collapse" (96), held still in the flare's pose under the flash
    (VoidSovereign.deathFx's sphere of light, on DEATH_STAR) for as long as the flash's first two ticks show in either
    mode (to 99); then the implosion wrenches it back on its knees: its head thrown back and its arms torn up and out
    into a V over it at once, claws splayed, the cloak flung up, while the trunk arches back over 6 ticks (99-105), its
    hips driven forward over its knees, so that the chest (and the star the flash sits on) stays inside the flash for its
    whole life in both modes (``flash_check``: the plain death plays the clip 1.75 times faster), its knees skidding
    forward with them (``KNEE_FOLLOW``: the shins stay out of the ground); shuddering (to 109);
    then the void has it: it slumps forward over its knees, its claws falling to the ground, and fades into the void from
    its claws and crown inward (107-128: "fade"). Removed at 140."""
    assert TIMINGS.scene("death", "cinematic") == 140, "death: authored for 140 ticks"
    c = Clip("death", tk(140), loop="hold")
    H = TIMINGS.beat("death", "halo")[0]
    KN = TIMINGS.beat("death", "kneel")[0]
    C = TIMINGS.beat("death", "collapse")[0]
    F = TIMINGS.beat("death", "fade")[0]
    assert 5 < H < KN < C < F <= 132, "death: the beats must fit the clip"
    # the flash fires on the scene tick the clip shows "collapse" (sceneTickOf), on DEATH_STAR: the star holds still
    # under it on that tick and the next, in both modes (the plain death plays the clip 1.75 times faster), and the
    # implosion wrenches the body back after that
    flash = flash_ticks("death", 140, C)
    A = math.ceil(max(flash) - 1e-9)
    assert A + 8 < F - 16, "death: the arch must be over before it slumps"
    build = lambda t: env(t, tk(84), tk(92), tk(C - 1), tk(C))
    hipT = T((0, (0, 0, 0)), (5, (0, 0.6, 2.0), "out"), (20, (0, -1.5, 2.6)), (36, (0, -3.0, 1.6)), (KN, (0, KNEEL_HIP + 1.4, 0.8)),
             (A, (0, KNEEL_HIP + 1.2, 0.8)), (A + 6, (0, KNEEL_HIP + 1.7, -4.0), "io"), (A + 8, (0, KNEEL_HIP + 1.2, -4.4)),
             (F, (0, KNEEL_HIP + 0.6, 0.8)), (140, (0, KNEEL_HIP + 0.6, 0.8)))
    bodyT = T((0, (0, 0, 0)), (5, (-7, 0, 0), "out"), (20, (-3, 6, 0)), (36, (2, 0, 2)), (KN, (12, 0, 2)), (A, (12, 0, 2)), (A + 6, (12, 0, 0), "io"),
              (A + 8, (12, 0, 0)), (F - 16, (12, 0, 2), "io"), (140, (12, 0, 2)))
    # the knees (and the shins on the ground) go forward with the hips' drive in the arch, a fifth farther: with the
    # knees left behind, the hips driven 4.8 px forward tipped the shins up to 1.6 px into the ground (104-116)
    knees = lambda t: KNEE_FOLLOW * min(0.0, float(hipT(t)[2]) - 0.8)
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 84, 90, 92, C, 0.6, 24), 0)), body_rot=v3(bodyT),
                 feet=lambda t: {**{nm: ((v[0][0], v[0][1], v[0][2] + knees(t)), v[1])
                                    for nm, v in kneel_feet(t, right=(40, 52), left=(48, 60)).items()},
                                 **({} if t / 0.05 >= 46 else {"left": (tuple(rk.step_arc(t / 0.05, 8, 14, (0, 0, 0), (0.5, 0, 4.0), 2.5)
                                                                              if t / 0.05 < 40 else rk.step_arc(t / 0.05, 40, 46, (0.5, 0, 4.0), (0, 0, 0), 2.0)), (0, 0, 0))})},
                 knee_out=lambda t: 6 * min(1.0, t / tk(50)))
    c.rot("torso", K((0, (0, 0, 0)), (5, (-18, 0, -4), "out"), (14, (-6, 10, 4)), (28, (8, -4, 6)), (KN, (38, 0, 2), "io"),
                     (84, (40, 0, 2)), (C - 1, (24, 0, 0), "in"), (A, (24, 0, 0)), (A + 6, (-30, 0, 0), "io"), (A + 8, (-25, 0, 0)), (F - 16, (38, 0, 4), "io"),
                     (140, (38, 0, 4))))
    c.f("torso", "rotation", lambda t: (tremor(t, 5, 8, 26, 32, 1.6, 21) + tremor(t, 84, 90, 92, C, 2.2, 26) + tremor(t, A + 2, A + 3, A + 7, A + 10, 2.6, 27),
                                        tremor(t, 5, 8, 26, 32, 1.0, 17, 3) + tremor(t, 84, 90, 92, C, 1.2, 23, 2) + tremor(t, A + 2, A + 3, A + 7, A + 10, 1.6, 22, 5), 0))
    c.rot("neck", K((0, (0, 0, 0)), (5, (-14, 0, 0), "out"), (28, (6, 0, 0)), (KN, (14, 0, 0)), (C - 1, (16, 0, 0)), (A, (16, 0, 0)), (A + 2, (-24, 0, 0), "snap"),
                    (A + 8, (-20, 0, 0)), (F - 16, (20, 0, 0), "io"), (140, (20, 0, 0))))
    c.rot("head", K((0, (0, 0, 0)), (5, (-16, 0, 0), "out"), (28, (8, 0, 4)), (KN, (22, 0, 6)), (C - 1, (22, 0, 6)), (A, (22, 0, 6)), (A + 2, (-36, 0, 0), "snap"),
                    (A + 8, (-30, 0, 4)), (F - 16, (26, 0, -10), "io"), (140, (26, 0, -10))))
    # the right claw clutches the star; both claws to the ground as it kneels; flung out as the star implodes
    kneel = {s: solve(c, KN, s, MP((-16.0, 0.4, -18.0), s), (-30, 0, 16, -20), strict=CONTACT_TOL) for s, _ in SIDES}
    for s, nm in SIDES:
        g = kneel[s]
        clutch = (M((-56, -26, 12), s), -72) if s < 0 else (M((-24, 0, 26), s), -30)
        solved_arm(c, nm, ((0, ((0, 0, 0), 0)), (5, (M((-30, 0, 36), s), -30), "out"), (14, clutch), (28, clutch), (KN, g, "io"), (84, g),
                           (C - 1, g), (A, g), (A + 3, (M((-20, 0, 135), s), -14), "snap"), (A + 8, (M((-16, 0, 126), s), -22)), (F - 16, g, "io"), (140, g)))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((tremor(t, 84, 90, 92, C, 2.0, 23, s) + tremor(t, A + 2, A + 3, A + 7, A + 10, 3.0, 25, s), 0, 0), s))
    sym(c, "{}_hand", (0, (0, 0, 0)), (5, (-30, 0, 30), "out"), (14, (50, 0, 0)), (28, (46, 0, 0)), (KN, (20, 0, 0)), (A, (20, 0, 0)), (A + 3, (-34, 0, 30), "snap"),
        (A + 8, (-28, 0, 26)), (F - 16, (20, 0, 0), "io"), (140, (20, 0, 0)))
    c.rot("spines", K((0, (0, 0, 0)), (5, (-8, 0, 0), "out"), (28, (2, 0, 0)), (KN, (10, 0, 0)), (A, (10, 0, 0)), (A + 3, (-16, 0, 0), "snap"), (A + 8, (-12, 0, 0)),
                      (F - 16, (10, 0, 0), "io"), (140, (10, 0, 0))))
    # the star gutters, flares one last time and implodes; the halo breaks; the shards fall
    c.f("chest_star", "scale", lambda t: (max(0.0, float(T((0, (1, 0, 0)), (5, (1.8, 0, 0), "out"), (28, (1.1, 0, 0)), (KN, (0.7, 0, 0)),
                                                            (84, (0.55, 0, 0)), (C - 1, (2.2, 0, 0), "in"), (C, (0.0, 0, 0), "snap"), (140, (0.0, 0, 0)))(t)[0])
                                              * (1 + 0.35 * math.sin(t * 61) * env(t, tk(6), tk(10), tk(KN), tk(80)))),) * 3)
    halo_scale(c, ((0, 1.0), (5, 1.3, "out"), (H - 2, 1.1), (H, 1.35, "snap"), (H + 5, 0.0, "in"), (140, 0.0)))
    for k, (up, low) in enumerate(CLOAK):
        c.rot(up, K((0, (0, 0, 0)), (5, (-8, 0, 0), "out"), (28, (2, 0, 0)), (KN, (-10, 0, 0)), (A, (-10, 0, 0)), (A + 3, (18, 0, 0), "snap"), (A + 8, (14, 0, 0)),
                    (F - 16, (-14, 0, 0), "io"), (140, (-14, 0, 0))))
        c.rot(low, K((0, (0, 0, 0)), (6, (-10, 0, 0), "out"), (28, (4, 0, 0)), (KN, (20, 0, 0)), (A, (20, 0, 0)), (A + 3, (8, 0, 0), "snap"), (F - 16, (30 + 4 * k, 0, 0)),
                     (140, (30 + 4 * k, 0, 0))))
    ambient(c, tk(140), amp=0.8, shards=0.0)
    shards_flight(c, c, down=True, t0=H + 2, t1=H + 18)
    finish(c, active=lambda t: t < tk(F - 20), ends="start")
    tabard_clear(c, active=lambda t: t < tk(F - 20))
    star_point_check(c, flash, "death_star")
    flash_check(c, C)
    # it fades into the void, from its claws, crown and cloak inward; the shards on the floor last
    gone = lambda t, a, b: 1.0 if t < tk(a) else max(0.0, 1 - min(1.0, (t - tk(a)) / tk(b - a)) ** 1.5)
    for bn in ("right_hand", "left_hand", "crown", "right_pauldron", "left_pauldron", "cloak_right", "cloak_left", "cloak_mid", "spines"):
        c.f(bn, "scale", lambda t: (gone(t, A + 3, F - 12),) * 3)
    for bn in ("right_forearm", "left_forearm", "head", "tabard"):
        c.f(bn, "scale", lambda t: (gone(t, A + 9, F - 6),) * 3)
    for bn in ("torso", "right_leg", "left_leg"):
        c.f(bn, "scale", lambda t: (gone(t, A + 15, F),) * 3)
    c.f("body", "scale", lambda t: (gone(t, F - 4, F),) * 3)
    # nothing under the ground through the kneel, the arch, the slump and the fade, as shown (a fading part shrinks
    # to its pivot): the shins too, which the hips' drive in the arch had tipped in
    ground_check(c, 0, F, skip=tuple(shard_name(i) for i in range(shard_count())))
    return c


# How far the death's kneeling feet go forward for each pixel its hips are driven forward in the arch.
KNEE_FOLLOW = 1.2


# ------------------------------------------------------------------------------------------------ the set

def anim_phase_legacy():
    """"phase": the 1.x stage-change clip, kept as the fallback the AI's grounding pulse names."""
    from void_sovereign import anim_phase
    c = anim_phase()
    for b in SPINNING:   # they spin on their own; the pulse, should it ever play, must not unwind them
        c.parts.pop((b, "rotation"), None)
    return c


def clips():
    return [anim_idle_p(0), anim_idle_p(1), anim_idle_p(2), anim_walk_p(0), anim_walk_p(1), anim_walk_p(2),
            anim_intro(), anim_phase2(), anim_phase3(), anim_death(), anim_stagger(), anim_phase_legacy(),
            anim_void_cleave(), anim_void_meteors(), anim_black_hole(), anim_abyssal_rend(), anim_shadow_step(),
            anim_void_snare(), anim_wraith_call(), anim_collapse(), anim_void_chains(), anim_unmaking(),
            anim_abyssal_throne()]


SHEETS = {
    "idle": (1, "0:base,20:,40:breath,60:"),
    "idle_p2": (2, "0:base,16:breath,32:,48:breath"),
    "idle_p3": (3, "0:base,12:breath,24:,36:breath"),
    "walk": (1, "0:together,5:R steps,10:R down,15:L closes,24:together,34:L down"),
    "walk_p2": (2, "0:together,4:R steps,8:R down,13:L closes,20:together,28:L down"),
    "walk_p3": (3, "0:together,4:R steps,7:R down,12:L closes,18:together,25:L down"),
    "intro": (1, "0:kneels,6:RISE,14:,22:IGNITE,28:,36:STAND,52:look,60:look,68:gather,70:ROAR,86:hold,100:,120:end"),
    "phase2": (2, "0:start,3:jolt,10:,14:hunched,16:SURGE,24:,40:hold,52:settling,70:end=idle_p2"),
    "phase3": (3, "0:start,4:doubled,10:,14:arms up,16:SURGE,24:,40:hold,52:settling,70:end=idle_p3"),
    "death": (1, "0:blow,5:rocked,16:clutch,30:HALO,40:,50:shards,62:KNEEL,84:,92:flare,96:COLLAPSE,100:,110:fading,120:,128:gone"),
    "stagger": (1, "0:hit,4:rocked,12:kneels,24:twitch,40:rising,50:end"),
    "attack.void_cleave": (1, "0:start,5:,11:wound,14:,16:IMPACT,19:,24:,30:end"),
    "attack.void_meteors": (1, "0:start,5:,10:raised,12:IMPACT R,15:,18:L,24:R,48:last,58:,66:,72:end"),
    "attack.black_hole": (1, "0:start,6:,11:gathered,14:IMPACT,20:,44:hold,72:,79:,86:end"),
    "attack.abyssal_rend": (1, "0:start,8:,16:raised,18:,20:IMPACT,24:,28:,40:end"),
    "attack.shadow_step": (1, "0:start,4:,6:sunk,7:warp,8:STEP out,11:,14:IMPACT,17:,22:,30:end"),
    "attack.void_snare": (1, "0:start,4:,8:raised,11:clench,12:IMPACT haul,15:,18:,24:,30:end"),
    "attack.wraith_call": (2, "0:start,6:,12:,15:IMPACT,18:,21:,26:,30:end"),
    "attack.collapse": (2, "0:start,8:,16:,20:raised,25:IMPACT,28:,34:,40:end"),
    "attack.void_chains": (2, "0:start,8:,12:coiled,14:,16:IMPACT lock,26:heave,50:,94:,100:,108:end"),
    "attack.unmaking": (3, "0:start,10:,18:risen,25:warp,26:STEP,31:gather,34:BLAST,44:,52:BLAST,88:BLAST,98:,110:end"),
    "attack.abyssal_throne": (3, "0:start,8:,14:low,20:,26:raised,30:IMPACT,33:,40:,50:end"),
}


def write(names=None):
    """Exports the animation file only (no texture painting): the quick loop while posing."""
    data = bl.export_anims(clips(), bl.asset_paths(NAME)["anim"], NAME)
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
        if n in RETIMES:
            keys = [(RETIMES[n].clip_tick(k), f"{lab} (s{k:g})") for k, lab in keys]
        out.append(sheet.sheet(FAMILY, NAME, n, keys, stage=stage, views=views, scale=2.2, frame=(140, 120)))
    return out


if __name__ == "__main__":
    import sys
    write()
    for p in sheets(sys.argv[1:] or None):
        print(p)
