"""Magma Titan animation set (boss overhaul 2.0), authored to the gameplay timings of titans/MagmaTitan.java, read from
its timings file (tools/art/timings/magma_titan.json; docs/bosses2/FROST-PILOT-NOTES.md, "Animations", explains the
workflow, and frost_titan_anims.py is the worked example this script follows).

Attack keys are written in server ticks (``K``/``T``: tick 0 = the attack's first tick, impact = windup ticks), as the
timing table reads; ``attack_clip`` (animkit.attacks, the shared timing contract) checks those windows against Java's
and bakes the clip ``lead`` ticks earlier, so on screen every impact lands on the server's impact tick. Every attack
clip runs exactly its attack's ticks and starts and ends on the base pose of the lowest stage it runs in (``POSE``).
Legs go through animkit.rig.Legs (the titan's legs hang from the root), so the feet stay planted or step where a key
says; fists that must touch something (the ground of a slam, the punch, a knuckle stance) are solved with
animkit.rig.reach.

The titan is a hunched, gorilla-like colossus with huge fists: its stage postures sink lower and wider (stage 3 stands
on the edge of a knuckle stance), its moves are slams, punches, a stomp, a breath and calls to the sky. Base loops
start on their stage's base pose, so a stage change's clip ends exactly where the new idle begins. Scene clips (their
lengths and beats from the timings file too): intro (120 ticks: a heap of cooled rock bursting its crust, risen by tick
40 for the veterans' 40-tick intro), phase2/phase3 (70: its fists strike the ground on the beat), death (140, held:
it kneels, slumps onto its fists and crumbles into the ground), stagger (50). They are not retimed: Java times what it
does around them to the clip (CelestialBoss.sceneTickOf).
"""
import math

import numpy as np

import geo_preview as gp
import stage_preview as sp
import titanlib as tl
from titanlib import Clip, Track, env, shake
from anim_helpers import TAU
from animkit import attacks
from animkit import euler
from animkit import rig as rk
from animkit import timings
from animkit.family import Family
from animkit.rig import tk

NAME = "magma_titan"
FAMILY = Family.of(gp, sp, tl)
# Java's timings (tools/art/timings/magma_titan.json, exported from MagmaTitan and checked by TimingsTests).
TIMINGS = timings.load(NAME)

SIDES = ((-1, "right"), (1, "left"))
# The walk, from Java (TitanBoss.exportWalk): the titan's steady ground speed in each stage (model pixels a second) and
# each stage's render scale. The walks' strides follow from them (animkit.rig.stride), so planted feet keep to the
# ground at every stage's size and speed (validate.py measures it: animkit.check.foot_slide).
WALK_SPEED = TIMINGS.point("walk_speed")
STAGE_SIZE = TIMINGS.point("stage_size")
# The walks' cycles (seconds, whole ticks), stages 1-3. The first draft's (1.25, 1.35, 1.15, its strides typed in)
# slid its planted feet 30, 24 and 34 % of the way the ground passed (it walks 2.3 blocks a second, 37 pixels, and
# enraged in stage 3 a quarter faster: 3.6 blocks, its ground speed half again): the steps come quicker now, each as
# long as its crouch lets the legs reach.
WALK_PERIOD = (0.95, 1.1, 0.9)
_RIG = {}

# Where the right fist strikes the ground in the intro's slam and the stage changes (MagmaTitan.SLAM_FIST: its effects
# burst there), and where it punches in magma_fist (MagmaTitan.PUNCH_FIST). Model pixels; the left fist mirrored.
SLAM_FIST = TIMINGS.point("slam_fist")
PUNCH_FIST = TIMINGS.point("punch_fist")
# The death: where its right knee comes down (MagmaTitan.DEATH_KNEE: checked, the leg IK puts it there) and where its
# right fist lands as it slumps (MagmaTitan.DEATH_FIST: solved there); its lava splashes at both, the left mirrored.
DEATH_KNEE = TIMINGS.point("death_knee")
DEATH_FIST = TIMINGS.point("death_fist")

# anim_check's bone groups for this model (python tools/art/animkit/check.py magma_titan --stage N).
CHECK = {
    "groups": {
        "trunk": ("body", "chest", "neck", "head", "jaw", "stage2_horns", "stage3_volcanic_spikes", "stage3_molten_crown"),
        "r_arm": ("right_arm", "right_forearm", "stage2_right_magma_rocks", "stage3_right_fist_plates"),
        "l_arm": ("left_arm", "left_forearm", "stage2_left_magma_rocks", "stage3_left_fist_plates"),
        "r_leg": ("right_leg", "right_shin", "right_foot"),
        "l_leg": ("left_leg", "left_shin", "left_foot"),
    },
    "pairs": [("r_arm", "trunk"), ("l_arm", "trunk"), ("r_arm", "l_arm"), ("r_leg", "l_leg"),
              ("r_arm", "r_leg"), ("l_arm", "l_leg"), ("r_arm", "l_leg"), ("l_arm", "r_leg")],
    "feet": {"right": "right_foot", "left": "left_foot"},
}


def rig():
    if "rig" not in _RIG:
        from magma_titan import build_model
        _RIG["rig"] = rk.Rig(build_model(), gp)
        _RIG["legs"] = rk.Legs(_RIG["rig"])
    return _RIG["rig"]


class _StageLegs:
    """The legs' IK, with an attack clip's stage pose added to the pelvis, the stance and the knees (``attack_clip``)."""

    def __init__(self, legs):
        self.legs = legs

    def apply(self, c, hip=None, body_rot=None, feet=None, knee_out=None, hinge_follow=0.5):
        p = getattr(c, "stage", 0)
        if not p:
            return self.legs.apply(c, hip, body_rot, feet, knee_out, hinge_follow, continuous=True)
        b, w = POSE[p], c.stage_w
        zero = lambda t: (0.0, 0.0, 0.0)
        hip0, body0 = hip or zero, body_rot or zero
        feet0, knee0 = feet or (lambda t: {}), knee_out or (lambda t: 0.0)
        st = stance(b["fx"], b["fz"])

        def feet_s(t):
            f, k = dict(feet0(t)), w(t)
            for side in ("right", "left"):
                a_off, eul = f.get(side, ((0, 0, 0), (0, 0, 0)))
                f[side] = (tuple(np.asarray(a_off, float) + np.asarray(st[side][0], float) * k), eul)
            return f
        return self.legs.apply(c, lambda t: np.asarray(hip0(t), float) + np.asarray(b["hip"], float) * w(t),
                               lambda t: np.asarray(body0(t), float) + np.asarray(b["body"], float) * w(t),
                               feet_s, lambda t: knee0(t) + b["knee"] * w(t), hinge_follow, continuous=True)


def legs():
    rig()
    return _StageLegs(_RIG["legs"])


# ------------------------------------------------------------------------------------------------ attack clips

# The timing contract of every attack clip lives in animkit.attacks (the windows asserted against Java's, the lead,
# the stage pose): this boss's Attacks, its stage pose supplied by stage_base below.
ATTACKS = attacks.Attacks(TIMINGS, stage_base=lambda c: stage_base(c))
attack_clip = ATTACKS.clip
beat = ATTACKS.beat
# Retime of every attack clip by its name, for the sheets (their ticks are server ticks).
RETIMES = ATTACKS.retimes


def stage_base(c):
    """The clip's stage pose on the trunk, head and arms, weighted (the legs get theirs through ``legs()``)."""
    b, w = POSE[c.stage], c.stage_w
    for bone in ("chest", "neck", "jaw"):
        c.f(bone, "rotation", lambda t, v=np.asarray(b[bone], float): v * w(t))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, v=np.asarray(M(b["arm"], s)): v * w(t))
        c.f(f"{nm}_forearm", "rotation", lambda t, v=np.asarray(b["fore"], float): v * w(t))
        c.f(f"{nm}_arm", "position", lambda t, v=np.asarray(MP(b["armpos"], s)): v * w(t))


# ------------------------------------------------------------------------------------------------ helpers

def K(*keys):
    """Tick keys -> clip keys: (tick, value[, ease])."""
    return [(tk(k[0]), k[1]) + tuple(k[2:]) for k in keys]


def T(*keys):
    """A track over tick keys (called with seconds)."""
    return Track(K(*keys))


def M(v, s):
    """A value authored for the right side (s = -1), mirrored for the left (s = 1)."""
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


def fist(s, where="bottom"):
    """Bind-space points of a fist: its underside, its knuckles (the guard's front), its middle."""
    return {"bottom": (20.0 * s, 5.0, 0.0), "front": (20.0 * s, 11.0, -8.9), "mid": (20.0 * s, 12.0, 0.0)}[where]


# The corners of each fist's box (bind space, on the forearm): the lowest of them is where the fist meets the ground.
FIST_CORNERS = {s: [(20.0 * s + dx, y, dz) for dx in (-7.5, 7.5) for y in (5.0, 19.0) for dz in (-7.5, 7.5)] for s, _ in SIDES}


def arm_shift(c, t_tick, nm):
    """How far the clip's own position channel of that side's arm moves the arm at that tick (model space; the
    position keys a clip writes, the stage pose's, the shrug). ``rk.reach`` poses the arm without it, so ``solve``
    aims that much short and the fist lands on its target in the final pose."""
    pos = c.eval(f"{nm}_arm", "position", tk(t_tick))
    if pos is None or not np.any(np.abs(pos) > 1e-9):
        return np.zeros(3)
    pose = rk.clip_pose(c, tk(t_tick), skip=rig().descendants(f"{nm}_arm"))
    piv = rig().pivot(f"{nm}_arm")
    before = rig().point(rig().matrices(pose), f"{nm}_arm", piv)
    pose[f"{nm}_arm"] = {"position": np.asarray(pos, float)}
    return rig().point(rig().matrices(pose), f"{nm}_arm", piv) - before


def fist_low(c, t_tick, s, r):
    """The lowest corner of that side's fist (model y) at that tick, its arm and forearm as ``r`` (a Reach) has them
    and the arm moved by the clip's own position channel."""
    nm = "right" if s < 0 else "left"
    pose = rk.clip_pose(c, tk(t_tick), skip=rig().descendants(f"{nm}_arm"))
    pose[f"{nm}_arm"] = {"rotation": np.asarray(r.arm, float)}
    pos = c.eval(f"{nm}_arm", "position", tk(t_tick))
    if pos is not None:
        pose[f"{nm}_arm"]["position"] = np.asarray(pos, float)
    pose[f"{nm}_forearm"] = {"rotation": np.asarray(r.fore, float)}
    m = rig().matrices(pose)
    return min(rig().point(m, f"{nm}_forearm", p)[1] for p in FIST_CORNERS[s])


# How far a fist set on the ground may end from its depth (units), after solve's iterations and in the final pose; the
# iterations stop within GROUND_STOP of it (8 at most: a turned fist's corner moves as the arm turns, so each settles
# a share of what is left).
GROUND_TOL, GROUND_STOP, GROUND_ITERS = 0.05, 0.02, 8


def solve(c, t_tick, s, target, guess, where="bottom", strict=None, ground=None, verify=True, **kw):
    """Arm/forearm rotation that puts that side's fist point on ``target`` at that tick (other bones as keyed). A
    contact the gameplay depends on passes ``strict`` (units): missing it by more fails the build; a looser contact (a
    fist on the ground) only warns past a unit. With ``ground`` (units) the fist is set on the ground instead: its
    lowest corner ``ground`` units into it (a turned fist's corner reaches lower than its underside's middle), the
    target's height moved to make it so; the corner must end within GROUND_TOL of that. The arm's own position channel
    at that tick (``arm_shift``) is allowed for, so write those keys before the solve. Every solved contact is measured
    again in the finished clip (``check_contacts``, from ``finish``): keys written after the solve must not move it.
    ``verify`` False for a pose solved at one tick and keyed at others (the chest-beats)."""
    nm = "right" if s < 0 else "left"
    if getattr(c, "stage", 0):
        assert c.stage_w(tk(t_tick)) == 0, f"{c.name} t{t_tick}: solve where the stage pose has faded out"
    g = M(guess[:3], s) + (guess[3],)
    shift = arm_shift(c, t_tick, nm)
    goal = np.asarray(target, float)
    aim = lambda: tuple(goal - shift)
    r = rk.reach(rig(), c, tk(t_tick), f"{nm}_arm", f"{nm}_forearm", fist(s, where), aim(), g, **kw)
    for _ in range(GROUND_ITERS if ground is not None else 0):
        low = fist_low(c, t_tick, s, r)
        if abs(low + ground) <= GROUND_STOP:
            break
        goal = goal + np.array([0.0, -ground - low, 0.0])
        r = rk.reach(rig(), c, tk(t_tick), f"{nm}_arm", f"{nm}_forearm", fist(s, where), aim(),
                     tuple(r.arm) + (r.fore[0],), **kw)
    if ground is not None:
        low = fist_low(c, t_tick, s, r)
        assert abs(low + ground) <= GROUND_TOL, \
            f"{c.name} t{t_tick}: the {nm} fist's lowest corner ends at {low:.2f}, not {-ground:.2f}, after the solve"
    if strict is not None:
        assert r.err <= strict, f"{c.name} t{t_tick}: the {nm} fist cannot reach its target, misses by {r.err:.2f}"
    elif r.err > 1.0:
        print(f"  ! {c.name} t{t_tick} {nm} fist misses its target by {r.err:.1f}")
    if verify:
        if not hasattr(c, "contacts"):
            c.contacts = []
        c.contacts.append((t_tick, s, where, goal, strict, ground, r.err))
    return r


def check_contacts(c):
    """Each contact ``solve`` made, measured in the finished clip (every key and function in, the shrug too): a strict
    one must still be within its tolerance, a fist set on the ground within GROUND_TOL of its depth; a loose one that
    moved off its target by more than a unit since the solve warns."""
    for t_tick, s, where, goal, strict, ground, err0 in getattr(c, "contacts", []):
        nm = "right" if s < 0 else "left"
        m = rig().matrices(rk.clip_pose(c, tk(t_tick)))
        err = float(np.linalg.norm(rig().point(m, f"{nm}_forearm", fist(s, where)) - goal))
        if ground is not None:
            low = min(rig().point(m, f"{nm}_forearm", p)[1] for p in FIST_CORNERS[s])
            assert abs(low + ground) <= GROUND_TOL, \
                f"{c.name} t{t_tick}: the finished clip moves the {nm} fist's lowest corner to {low:.2f}, not {-ground:.2f}"
        if strict is not None:
            assert err <= strict, f"{c.name} t{t_tick}: the finished clip moves the {nm} fist {err:.2f} off its target"
        elif err > max(1.0, err0 + 0.25):
            print(f"  ! {c.name} t{t_tick} {nm} fist: {err:.1f} off its target in the finished clip (solved {err0:.1f})")


def solve_both(c, t_tick, target_r, guess, **kw):
    """Both fists on a target (authored for the right, mirrored for the left) at that tick: {side: Reach}."""
    return {s: solve(c, t_tick, s, MP(target_r, s), guess, **kw) for s, _ in SIDES}


# The chest-beat: the fist's knuckles on its chest plates, and drawn back out before it (model px, for the right).
POUND_HIT, POUND_BACK = (-5.0, 44.0, -15.0), (-24.0, 46.0, -34.0)


def pounds_at(c, t_tick):
    """Each side's fist on its chest and drawn back from it, solved at that tick (the trunk as keyed, steady through
    the beats): {side: (hit Reach, back Reach)}."""
    out = {}
    for s, _ in SIDES:
        rs = []
        for target, guess in ((POUND_HIT, (-70, 40, -40, -110)), (POUND_BACK, (-60, 20, -10, -60))):
            r = solve(c, t_tick, s, MP(target, s), guess, where="front", verify=False)
            r = solve(c, t_tick, s, MP(target, s), tuple(M(r.arm, s)) + (r.fore[0],), where="front", verify=False)
            rs.append(r)
        out[s] = tuple(rs)
    return out


def stance(fx=0.0, fz=(0.0, 0.0)):
    """Feet set apart by fx each, right foot fz[0] and left foot fz[1] along z (+ back)."""
    return {"right": ((-fx, 0.0, fz[0]), (0, 0, 0)), "left": ((fx, 0.0, fz[1]), (0, 0, 0))}


def feet_track(*keys):
    """Feet keyed over ticks: (tick, (fx, rz, lz)[, ease]) -> feet(t)."""
    tr = T(*keys)

    def f(t):
        fx, rz, lz = tr(t)
        return stance(fx, (rz, lz))
    return f


def v3(f):
    return lambda t: np.asarray(f(t), float)


# The sole's front edge from the ankle (bind space): the foot pitches about it when it rises onto its toes.
TOE_EDGE = (0.0, -3.5, -10.0)


def tiptoe(deg):
    """The heel lifted by ``deg`` (the foot pitched about the sole's front edge, which stays on the ground): the ankle's
    offset from rest and the foot's rotation, as a Legs foot entry takes them (x left for the stance to add)."""
    v = rig().rot((deg, 0.0, 0.0)) @ np.asarray(TOE_EDGE, float)
    return (0.0, -v[1] + TOE_EDGE[1], TOE_EDGE[2] - v[2]), (deg, 0.0, 0.0)


def shrug(c):
    """Raised arms lift their shoulders out of the trunk: the smouldering boulder sits on the shoulder pivot, so an arm
    raised past about 60 degrees would swing it into the hump and the head. The arm bone moves out and up with it."""
    rest = {s: rig().rest_rot(f"{nm}_arm") for s, nm in SIDES}
    for s, nm in SIDES:
        def f(t, s=s, nm=nm):
            a = c.eval(f"{nm}_arm", "rotation", t)
            if a is None:
                return (0.0, 0.0, 0.0)
            down = rig().rot(rest[s] + a) @ np.array([0.0, -1.0, 0.0])
            raise_deg = math.degrees(math.acos(max(-1.0, min(1.0, -down[1]))))
            k = min(1.0, max(0.0, (raise_deg - 60.0) / 80.0))
            k = k * k * (3 - 2 * k)
            return (s * 3.5 * k, 2.0 * k, 0.0)
        c.f(f"{nm}_arm", "position", f)


def solved(c, ends="both"):
    """The solved rotations (the legs' IK, keyed through animkit.euler.track) settled on the triples the clip's
    neighbours start from (``ends``: "both", "end" for the intro, whose start is free, "start" for the held death;
    animkit.euler.settle). The last step of every clip."""
    euler.settle(c, ends)
    return c


def finish(c, loop=False, ends="both"):
    shrug(c)
    check_contacts(c)
    return solved(c, ends)


# ------------------------------------------------------------------------------------------------ base poses

# The stage postures the loops start from and the stage-change clips end in. Stage 1: the hunched rest the model is
# built in (its fists hang by its knees). Stage 2 "Molten Core": lower and wider, the chest pitched in, the fists
# forward and clenched. Stage 3 "Cataclysm": a deep crouch on the edge of a knuckle stance, the fists low before it,
# the head thrust out, the jaw open.
POSE = {
    0: dict(hip=(0, 0, 0), body=(0, 0, 0), chest=(0, 0, 0), neck=(0, 0, 0), jaw=(0, 0, 0), arm=(0, 0, 0), fore=(0, 0, 0),
            armpos=(0, 0, 0), fx=0.0, fz=(0.0, 0.0), knee=0.0),
    1: dict(hip=(0, -2.6, 0.2), body=(4, 0, 0), chest=(8, 0, 0), neck=(-12, 0, 0), jaw=(6, 0, 0), arm=(-16, 0, 9),
            fore=(-26, 0, 0), armpos=(0, 0.6, 0), fx=1.6, fz=(1.2, -1.2), knee=6.0),
    2: dict(hip=(0, -5.4, -0.4), body=(8, 0, 0), chest=(13, 0, 0), neck=(-22, 0, 0), jaw=(16, 0, 0), arm=(-18, 0, 15),
            fore=(-52, 0, 0), armpos=(0, 1.0, 0), fx=3.0, fz=(2.4, -3.0), knee=12.0),
}


def base_tracks(c, p):
    """Writes stage ``p``'s base posture as constant tracks (loops add their motion on top)."""
    b = POSE[p]
    c.f("chest", "rotation", lambda t: b["chest"])
    c.f("neck", "rotation", lambda t: b["neck"])
    c.f("jaw", "rotation", lambda t: b["jaw"])
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M(b["arm"], s))
        c.f(f"{nm}_forearm", "rotation", lambda t: b["fore"])
        c.f(f"{nm}_arm", "position", lambda t, s=s: MP(b["armpos"], s))


# ------------------------------------------------------------------------------------------------ idles

def anim_idle_p(p):
    """Stand loops. Stage 1: hunched and heavy, a slow deep breath, a slow look round, the jaw smouldering. Stage 2:
    lower, knees bent, the fists forward and working, the weight shifting, faster breath. Stage 3: crouched over its
    fists, panting, trembling with heat, the head jerking, the jaw hanging open."""
    name = ["idle", "idle_p2", "idle_p3"][p]
    Tl = [3.0, 2.4, 1.6][p]
    c = Clip(name, Tl, loop=True)
    b = POSE[p]
    w = lambda t, h=1, ph=0.0: math.sin(TAU * h * t / Tl + ph)
    breath = lambda t: w(t)                                  # 0 at t = 0
    bob = [0.45, 0.6, 0.9][p]
    sway = [0.0, 0.7, 0.5][p]

    def hip(t):
        return (b["hip"][0] + sway * w(t, 1),
                b["hip"][1] - bob * (1 - math.cos(TAU * t / Tl)) / 2 - (0.25 * (1 - math.cos(2 * TAU * t / Tl)) / 2 if p == 2 else 0),
                b["hip"][2])

    def body(t):
        return (b["body"][0] + [0.6, 0.9, 1.2][p] * breath(t), [0.0, 2.0, 1.5][p] * w(t, 1, 0.5) - [0.0, 2.0, 1.5][p] * math.sin(0.5),
                -[0.0, 1.2, 1.0][p] * w(t, 1))
    legs().apply(c, hip=hip, body_rot=body, feet=lambda t: stance(b["fx"], b["fz"]), knee_out=lambda t: b["knee"])
    ch = [(-2.0, 0.8), (-2.4, 1.6), (-3.2, 2.2)][p]
    c.f("chest", "rotation", lambda t: (b["chest"][0] + ch[0] * breath(t), ch[1] * (w(t, 1, 1.0) - math.sin(1.0)), 0))
    c.f("chest", "position", lambda t: (0, [0.45, 0.5, 0.6][p] * breath(t), 0))
    # the head: stage 1 looks round slowly, stage 2 scans, stage 3 jerks and trembles
    if p == 0:
        c.f("neck", "rotation", lambda t: (1.6 * (w(t, 1, 0.9) - math.sin(0.9)), 4.0 * w(t, 1), 0.8 * w(t, 2)))
    elif p == 1:
        c.f("neck", "rotation", lambda t: (b["neck"][0] + 1.8 * w(t, 2), 7.0 * w(t, 1) + 1.5 * w(t, 3), 1.2 * w(t, 2)))
    else:
        c.f("neck", "rotation", lambda t: (b["neck"][0] + 2.5 * w(t, 2) + 0.8 * w(t, 7),
                                           6.0 * w(t, 1) + 2.0 * w(t, 4) + 0.6 * w(t, 9), 1.5 * w(t, 2) + 0.5 * w(t, 6)))
    jaw = [(2.5, 2.5), (6, 2.5), (16, 6.0)][p]
    c.f("jaw", "rotation", lambda t: (jaw[0] + jaw[1] * (w(t, 1, -0.4) - math.sin(-0.4))
                                      + (1.2 * w(t, 8) if p == 2 else 0), 0, 0))
    for s, nm in SIDES:
        ph = 0.2 if s < 0 else 0.6
        a = [2.0, 3.0, 3.0][p]
        c.f(f"{nm}_arm", "rotation", lambda t, s=s, ph=ph: M((b["arm"][0] + a * (w(t, 1, ph) - math.sin(ph)), 0,
                                                              b["arm"][2] + [1.5, 2.0, 2.4][p] * w(t, 1)), s))
        c.f(f"{nm}_arm", "position", lambda t, s=s: MP((0, b["armpos"][1] + [0.3, 0.5, 0.8][p] * breath(t), 0), s))
        # fists: stage 2 works them (two clenches a loop), stage 3 flexes them over the ground
        fa = [3.0, 6.0, 5.0][p]
        hh = [1, 2, 2][p]
        c.f(f"{nm}_forearm", "rotation", lambda t, ph=ph: (b["fore"][0] - fa * (w(t, hh, ph) - math.sin(ph)), 0, 0))
    if p == 2:   # trembling with heat: 40 and 30 cycles a loop (shake's 1.7x term too), so the loop closes
        hz = lambda n: n * TAU / (6.283 * Tl)      # shake turns t * freq * 6.283
        c.f("chest", "rotation", lambda t: (0.5 * shake(t, hz(40), 1.0, 3), 0.4 * shake(t, hz(30), 1.0, 5), 0))
    return finish(c, loop=True)


# ------------------------------------------------------------------------------------------------ walks

def anim_walk_p(p):
    """Walk loops, feet on IK paths: planted through the stance (sliding back at the boss's ground speed), lifted
    through the swing. Stage 1: the heavy gorilla walk, the fists swinging against the legs. Stage 2: lower, heavier,
    a shudder through it at every step. Stage 3 (enraged, a quarter faster): crouched, the longest strides, the fists
    swinging low and wide, the head thrust out."""
    name = ["walk", "walk_p2", "walk_p3"][p]
    Tl = WALK_PERIOD[p]
    duty = 0.62
    half = rk.stride(WALK_SPEED[p], STAGE_SIZE[p], duty, Tl)   # foot travel each side of the hip (model units)
    lift = [3.4, 3.2, 3.8][p]
    base = [-3.6, -4.8, -6.6][p]
    bobA = [2.2, 2.8, 2.4][p]
    b = POSE[p]
    c = Clip(name, Tl, loop=True)
    ph = lambda t: (t / Tl) % 1.0

    def foot(f):
        """Ankle z and lift for a foot at cycle phase f (0 = heel strike in front)."""
        if f < duty:                       # stance: slides back from front to back at constant speed
            z = -half + 2 * half * f / duty
            return z, 0.0, 0.0
        g = (f - duty) / (1 - duty)        # swing: back to front, lifted
        e = g * g * (3 - 2 * g)
        z = half - 2 * half * e
        y = lift * math.sin(math.pi * g) ** 0.8
        pitch = 18 * math.sin(math.pi * min(1, g * 1.6)) * (1 - g) - 10 * math.sin(math.pi * g) * g   # toe-off, toe-up
        return z, y, pitch

    def feet(t):
        out = {}
        for s, nm, off in ((-1, "right", 0.0), (1, "left", 0.5)):
            z, y, pt = foot((ph(t) + off) % 1.0)
            out[nm] = ((-b["fx"] * 0.6 if s < 0 else b["fx"] * 0.6, y, z), (pt, 0, 0))
        return out

    strike = lambda t: 0.5 + 0.5 * math.cos(4 * math.pi * (ph(t) - 0.07))      # 1 just after each heel strike
    shud = lambda t: math.sin(math.pi * min(1.0, ((2 * ph(t)) % 1.0) / 0.22)) * (((2 * ph(t)) % 1.0) < 0.22)

    def hip(t):
        sw = [1.0, 1.2, 1.3][p]
        return (-sw * math.sin(TAU * (ph(t) - 0.05)), base - bobA * strike(t) - [0, 0.6, 0.4][p] * shud(t),
                b["hip"][2])

    def body(t):
        return (b["body"][0] + 2 * strike(t), -[7, 8, 9][p] * math.sin(TAU * (ph(t) - 0.55)),
                [4.0, 4.5, 4.5][p] * math.sin(TAU * (ph(t) - 0.05)))
    legs().apply(c, hip=hip, body_rot=body, feet=feet, knee_out=lambda t: b["knee"] * 0.7)
    lean = [3, 8, 14][p]
    c.f("chest", "rotation", lambda t: (lean + 2.5 * strike(t) + [1.0, 2.0, 1.5][p] * shud(t),
                                        [9, 10, 12][p] * math.sin(TAU * (ph(t) - 0.55)),
                                        -2.5 * math.sin(TAU * (ph(t) - 0.05))))
    c.f("neck", "rotation", lambda t: (-[3, 10, 20][p] - 2.5 * strike(t), -4 * math.sin(TAU * (ph(t) - 0.55)),
                                       2.0 * math.sin(TAU * (ph(t) - 0.05))))
    c.f("jaw", "rotation", lambda t: ([3, 7, 16][p] + 2 * strike(t), 0, 0))
    # gorilla arms: a big, heavy, lagging swing against the legs (stage 3 low and wide)
    swing = [22, 22, 20][p]
    out = [3, 9, 15][p]
    fwd = [-4, -12, -18][p]
    for s, nm in SIDES:
        off = 0.0 if s < 0 else 0.5
        c.f(f"{nm}_arm", "rotation", lambda t, s=s, off=off: M(
            (fwd - swing * math.sin(TAU * (ph(t) + off - 0.06)), 0,
             out + 3.0 * math.sin(TAU * (ph(t) + off)) ** 2 + [0, 1, 3][p] * shud(t)), s))
        c.f(f"{nm}_forearm", "rotation", lambda t, off=off: (
            [-38, -48, -60][p] - 10 * max(0.0, -math.sin(TAU * (ph(t) + off - 0.16))), 0, 0))
        c.f(f"{nm}_arm", "position", lambda t, s=s: MP((0, b["armpos"][1] - 0.4 * strike(t), 0), s))
    return finish(c, loop=True)


# ------------------------------------------------------------------------------------------------ attacks

def anim_meteor():
    """meteor 20+26+12 = 58: rears up and throws both fists to the sky (0-7), calling the meteors down: its fists pump
    up at every call (0, 12, 24) and the trunk jolts as each volley lands (20, 32, 44), arms held high and roaring;
    lowers them (46-58)."""
    c = attack_clip("meteor", 20, 26, 12)
    calls = beat("attack.meteor", "calls", (0, 12, 24))
    lands = beat("attack.meteor", "landings", (20, 32, 44))
    jolt = lambda t: sum(pulse(t, k, 2, 6) for k in lands)
    pump = lambda t: sum(pulse(t, k, 2, 5) for k in calls[1:])
    # it rears up with the trunk, not the hips: the legs are straight at rest, so a raised pelvis lifts the feet
    hipT = T((0, (0, 0, 0)), (3, (0, -1.6, 0.6)), (8, (0, -0.4, 1.0), "out"), (44, (0, -0.5, 1.0)), (50, (0, -0.8, 0.4)),
             (58, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -1.2 * jolt(t), 0)),
                 body_rot=v3(lambda t: T((0, (0, 0, 0)), (3, (4, 0, 0)), (8, (-9, 0, 0), "out"), (44, (-8, 0, 0)), (58, (0, 0, 0)))(t)
                             + np.array([3 * jolt(t), 0, 0])),
                 feet=feet_track((0, (0, 0, 0)), (2, (0, 0, 0)), (7, (1.6, 0, 0)), (48, (1.6, 0, 0)), (56, (0, 0, 0))),
                 knee_out=lambda t: 5 * env(t, tk(1), tk(5), tk(46), tk(56)))
    c.rot("chest", K((0, (0, 0, 0)), (3, (8, 0, 0)), (8, (-26, 0, 0), "out"), (44, (-24, 0, 0)), (50, (-4, 0, 0)), (58, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (4 * jolt(t) + tremor(t, 8, 12, 42, 46, 0.8, 21), tremor(t, 8, 12, 42, 46, 0.6, 17, 3), 0))
    c.rot("neck", K((0, (0, 0, 0)), (3, (6, 0, 0)), (8, (-34, 0, 0), "out"), (44, (-32, 0, 0)), (52, (-6, 0, 0)), (58, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (3, (6, 0, 0)), (8, (36, 0, 0), "out"), (44, (34, 0, 0)), (52, (8, 0, 0)), (58, (0, 0, 0))))
    c.f("jaw", "rotation", lambda t: (6 * jolt(t), 0, 0))
    sym(c, "{}_arm", (0, (0, 0, 0)), (3, (18, 0, 10)), (8, (-170, 0, 2), "out"), (44, (-166, 0, 0)), (50, (-90, 0, -4)),
        (58, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (3, (-30, 0, 0)), (8, (-10, 0, 0), "out"), (44, (-12, 0, 0)), (58, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((-8 * pump(t) + 5 * jolt(t) + tremor(t, 8, 12, 42, 46, 1.6, 23, s), 0, 0), s))
        c.f(f"{nm}_forearm", "rotation", lambda t: (-10 * pump(t), 0, 0))
    return finish(c)


def anim_eruption():
    """eruption 20+11+12 = 43: dips (0-4), rears up and raises both fists high over its head (4-16), holds at the peak
    (17-19), slams them into the ground before it at 20 (the circle erupts round it), keeps them buried while the rings
    of rock burst up (20-31), wrenches them out and recovers (31-43)."""
    c = attack_clip("eruption", 20, 11, 12)
    hipT = T((0, (0, 0, 0)), (4, (0, -1.8, 0.4)), (15, (0, -0.5, 1.4)), (19, (0, -0.6, 1.5)), (20, (0, -5.6, -1.2), "in3"),
             (22, (0, -5.8, -1.3), "out"), (31, (0, -5.6, -1.2)), (43, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (15, (-8, 0, 0)), (19, (-9, 0, 0)), (20, (8, 0, 0), "in3"), (22, (9, 0, 0)), (31, (7, 0, 0)),
              (43, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 20, 21, 23, 30, 0.5, 23), 0)), body_rot=v3(bodyT),
                 feet=feet_track((0, (0, 0, 0)), (3, (0, 0, 0)), (9, (1.8, 0, 0)), (34, (1.8, 0, 0)), (42, (0, 0, 0))),
                 knee_out=lambda t: 9 * env(t, tk(15), tk(20), tk(31), tk(41)))
    c.rot("chest", K((0, (0, 0, 0)), (4, (5, 0, 0)), (15, (-20, 0, 0)), (19, (-22, 0, 0)), (20, (20, 0, 0), "in3"),
                     (22, (21, 0, 0), "out"), (31, (20, 0, 0)), (43, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 20, 20.5, 24, 30, 1.8, 24) + sum(1.6 * pulse(t, k, 1, 4) for k in (23, 26, 29)),
                                        tremor(t, 20, 20.5, 24, 30, 0.8, 21, 3), 0))
    c.rot("neck", K((0, (0, 0, 0)), (15, (-14, 0, 0)), (19, (-15, 0, 0)), (20, (-30, 0, 0), "in3"), (24, (-28, 0, 0)),
                    (31, (-26, 0, 0)), (43, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (15, (22, 0, 0)), (19, (24, 0, 0)), (20, (36, 0, 0), "in3"), (26, (24, 0, 0)),
                   (31, (16, 0, 0)), (43, (0, 0, 0))))
    over = (-170, 0, 6, -34)
    hits = solve_both(c, 20, (-7.0, 0.4, -40.0), (-33, -14, -17, -21), ground=0.5)
    for s, nm in SIDES:
        h = hits[s]
        c.rot(f"{nm}_arm", K((0, (0, 0, 0)), (4, M((14, 0, 6), s)), (15, M(over[:3], s)), (19, M((-174, 0, 8), s)),
                             (20, tuple(h.arm), "in3"), (31, tuple(h.arm)), (43, (0, 0, 0))))
        c.rot(f"{nm}_forearm", K((0, (0, 0, 0)), (4, (-8, 0, 0)), (15, (over[3], 0, 0)), (19, (-38, 0, 0)),
                                 (20, tuple(h.fore), "in3"), (31, tuple(h.fore)), (43, (0, 0, 0))))
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: (tremor(t, 20, 20.5, 22, 28, 1.5, 26, s), 0, 0))
    return finish(c)


def anim_flame_breath():
    """flame_breath 12+26+12 = 50: rears back and draws in a breath, the chest swelling, the fists braced out (0-10),
    holds it (10-11), thrusts its head forward and down at 12, the jaw thrown wide, and breathes fire along the cone it
    showed, head held steady (the cone does not follow), a kick at each burst (12, 24, 36); shuts its jaw (38-42) and
    recovers."""
    c = attack_clip("flame_breath", 12, 26, 12)
    hits = beat("attack.flame_breath", "hits", (12, 24, 36))
    end = hits[0] + 25
    kick = lambda t: sum(pulse(t, k, 1, 5) for k in hits)
    hipT = T((0, (0, 0, 0)), (9, (0, -0.8, 1.4)), (11, (0, -0.8, 1.5)), (12, (0, -3.8, -1.2), "snap"), (end, (0, -4.0, -1.2)),
             (50, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, 0, 0.5 * kick(t))),
                 body_rot=v3(T((0, (0, 0, 0)), (9, (-9, 0, 0)), (11, (-10, 0, 0)), (12, (8, 0, 0), "snap"), (end, (8, 0, 0)), (50, (0, 0, 0)))),
                 feet=feet_track((0, (0, 0, 0)), (2, (0, 0, 0)), (8, (1.4, 3.0, -3.0)), (40, (1.4, 3.0, -3.0)), (48, (0, 0, 0))),
                 knee_out=lambda t: 6 * env(t, tk(4), tk(10), tk(40), tk(48)))
    c.rot("chest", K((0, (0, 0, 0)), (9, (-18, 0, 0)), (11, (-19, 0, 0)), (12, (12, 0, 0), "snap"), (end, (12, 0, 0)), (50, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (-2 * kick(t) + tremor(t, 12, 14, end - 2, end, 0.8, 15), tremor(t, 12, 14, end - 2, end, 0.6, 11, 2), 0))
    c.f("chest", "scale", lambda t: (1 + 0.04 * env(t, tk(2), tk(9), tk(11), tk(13)),) * 3)          # the breath drawn in
    c.rot("neck", K((0, (0, 0, 0)), (9, (-28, 0, 0)), (11, (-30, 0, 0)), (12, (6, 0, 0), "snap"), (end, (6, 0, 0)), (50, (0, 0, 0))))
    c.pos("neck", K((0, (0, 0, 0)), (9, (0, 0.5, 1.5)), (12, (0, -0.5, -2.5), "snap"), (end, (0, -0.5, -2.5)), (50, (0, 0, 0))))
    c.f("neck", "rotation", lambda t: (-3 * kick(t), 0, 0))
    c.rot("jaw", K((0, (0, 0, 0)), (9, (14, 0, 0)), (11, (10, 0, 0)), (12, (42, 0, 0), "snap"), (end, (40, 0, 0)), (end + 4, (10, 0, 0)),
                   (50, (0, 0, 0))))
    c.f("jaw", "rotation", lambda t: (shake(t, 13, 2.2) * env(t, tk(12), tk(13), tk(end - 1), tk(end)), 0, 0))
    # bracing: the fists out and back as it draws in, forward on the knuckles as it breathes
    sym(c, "{}_arm", (0, (0, 0, 0)), (9, (16, 0, 22)), (11, (17, 0, 23)), (12, (-40, 0, 14), "snap"), (end, (-38, 0, 14)), (50, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (9, (-30, 0, 0)), (12, (-34, 0, 0), "snap"), (end, (-34, 0, 0)), (50, (0, 0, 0)))
    return finish(c)


def anim_magma_fist():
    """magma_fist 14+19+14 = 47 (the gap closer): crouches back on its right leg, the right fist drawn back and up over
    its shoulder, the left reaching forward (0-11), coiled (12-13), launches at 14: lunging far forward while the
    titan charges (14-20, the entity slides; the back leg trails), and drives the right fist down into the ground before
    it at 20 (PUNCH_FIST: the punch), keeps it there while the crack line runs on (20-30), rises and recovers."""
    c = attack_clip("magma_fist", 14, 19, 14)
    punch = beat("attack.magma_fist", "punch", (20,))[0]
    cend = beat("attack.magma_fist", "crack_end", (30,))[0]
    hipT = T((0, (0, 0, 0)), (11, (0.6, -4.6, 2.6)), (13, (0.6, -5.0, 2.8)), (14, (0, -5.4, -1.8), "snap"), (punch - 1, (0, -5.6, -2.4)),
             (punch, (0, -6.6, -2.8), "in3"), (punch + 2, (0, -7.0, -3.0), "out"), (cend, (0, -6.6, -2.6)), (40, (0, -3.0, -0.6)),
             (47, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (11, (-2, 12, 0)), (13, (-2, 13, 0)), (14, (12, -4, 0), "snap"), (punch - 1, (13, -6, 0)),
              (punch, (14, -8, 0), "in3"), (cend, (13, -6, 0)), (40, (6, 0, 0)), (47, (0, 0, 0)))

    def feet(t):
        k = t / 0.05
        lz = rk.step_arc(k, 1, 8, (0, 0, 0), (1.2, 0, -8.0), 3.0)
        r = rk.step_arc(k, 13, 15, (0, 0, 0), (-0.8, 2.0, 7.0), 2.0)        # the back leg trails off the ground
        if k > punch - 1:
            r = rk.step_arc(k, punch - 1, punch + 1, (-0.8, 2.0, 7.0), (-0.6, 0, 5.0), 1.0)
        if k > 37:
            r = rk.step_arc(k, 37, 44, (-0.6, 0, 5.0), (0, 0, 0), 2.0)
            lz = rk.step_arc(k, 38, 46, (1.2, 0, -8.0), (0, 0, 0), 2.4)
        pitch = 22 * env(t, tk(13), tk(15), tk(punch - 1), tk(punch + 1))
        return {"right": (tuple(r), (pitch, 0, 0)), "left": (tuple(lz), (0, 0, 0))}
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, punch, punch + 1, punch + 3, cend, 0.4, 23), 0)), body_rot=v3(bodyT),
                 feet=feet, knee_out=lambda t: 6 * env(t, tk(2), tk(10), tk(36), tk(44)))
    c.rot("chest", K((0, (0, 0, 0)), (11, (-6, 22, 0)), (13, (-7, 24, 0)), (14, (8, -6, 0), "snap"), (punch - 1, (10, -10, 0)),
                     (punch, (16, -14, -4), "in3"), (cend, (15, -12, -4)), (40, (6, 0, 0)), (47, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, punch, punch + 0.5, punch + 3, cend, 1.4, 24), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (11, (-12, -18, 0)), (14, (-22, 4, 0), "snap"), (punch, (-34, 10, 0), "in3"), (cend, (-30, 8, 0)),
                    (40, (-8, 0, 0)), (47, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (11, (8, 0, 0)), (14, (24, 0, 0), "snap"), (punch, (38, 0, 0), "in3"), (cend, (20, 0, 0)),
                   (47, (0, 0, 0))))
    hit = solve(c, punch, -1, PUNCH_FIST, (-8, 10, -19, -58), strict=1.0, ground=0.5)
    c.rot("right_arm", K((0, (0, 0, 0)), (11, (-150, 0, -14)), (13, (-156, 0, -12)), (14, (-160, 0, -10)), (punch - 2, (-170, 0, -6)),
                         (punch, tuple(hit.arm), "in3"), (cend, tuple(hit.arm)), (40, (-40, 0, 6)), (47, (0, 0, 0))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (11, (-70, 0, 0)), (13, (-74, 0, 0)), (punch - 2, (-40, 0, 0)), (punch, tuple(hit.fore), "in3"),
                             (cend, tuple(hit.fore)), (47, (0, 0, 0))))
    c.f("right_arm", "rotation", lambda t: (tremor(t, punch, punch + 0.5, punch + 2, punch + 8, 1.6, 26, 1), 0, 0))
    c.rot("left_arm", K((0, (0, 0, 0)), (11, M((-70, 0, -6), 1)), (13, M((-72, 0, -6), 1)), (14, M((-60, 0, -4), 1)),
                        (punch, M((24, 0, 48), 1), "in3"), (cend, M((22, 0, 44), 1)), (40, M((-6, 0, 4), 1)), (47, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (11, (-24, 0, 0)), (punch, (-50, 0, 0), "in3"), (cend, (-48, 0, 0)), (47, (0, 0, 0))))
    return finish(c)


def anim_fire_geyser():
    """fire_geyser 16+3+12 = 31 (anti-air): looks up at the flier, the left fist pointing at it, the right drawn down
    and back low (0-12), coiled (13-15), throws a huge uppercut at the sky at 16 (the geyser bursts up under the
    flier), stretched up on its toes, roaring; holds (16-21), recovers."""
    c = attack_clip("fire_geyser", 16, 3, 12)
    # stretched up on its toes: the heels rise as it coils (12-15) and sink back as it recovers (20-25), the soles' front
    # edges planted; the pelvis rises no more than the raised ankles let the legs reach
    hipT = T((0, (0, 0, 0)), (12, (0, -5.2, 1.2)), (15, (0, -5.4, 1.3)), (16, (0, 0.9, -0.6), "snap"), (20, (0, 0.6, -0.6)),
             (25, (0, -0.5, -0.3)), (31, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (12, (6, 14, 0)), (15, (6, 16, 0)), (16, (-9, -10, 0), "snap"), (21, (-8, -8, 0)), (31, (0, 0, 0)))
    stand = feet_track((0, (0, 0, 0)), (3, (0, 0, 0)), (9, (2.0, 2.0, -2.0)), (25, (2.0, 2.0, -2.0)), (31, (0, 0, 0)))

    def feet(t):
        off, rot = tiptoe(12.0 * env(t, tk(12), tk(15), tk(20), tk(25)))
        return {nm: ((p[0], p[1] + off[1], p[2] + off[2]), rot) for nm, (p, _) in stand(t).items()}
    legs().apply(c, hip=v3(hipT), body_rot=v3(bodyT), feet=feet,
                 knee_out=lambda t: 9 * env(t, tk(3), tk(12), tk(16), tk(22)))
    c.rot("chest", K((0, (0, 0, 0)), (12, (12, 16, 0)), (15, (13, 18, 0)), (16, (-24, -14, 0), "snap"), (21, (-22, -12, 0)), (31, (0, 0, 0))))
    c.rot("neck", K((0, (0, 0, 0)), (12, (-34, -10, 0)), (16, (-30, 8, 0)), (21, (-28, 8, 0)), (31, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (12, (12, 0, 0)), (16, (38, 0, 0), "snap"), (22, (18, 0, 0)), (31, (0, 0, 0))))
    c.rot("right_arm", K((0, (0, 0, 0)), (12, (36, 0, 26)), (15, (38, 0, 26)), (16, (-176, 0, 6), "snap"), (21, (-172, 0, 6)),
                         (26, (-80, 0, 4)), (31, (0, 0, 0))))
    c.rot("right_forearm", K((0, (0, 0, 0)), (12, (-60, 0, 0)), (15, (-64, 0, 0)), (16, (-8, 0, 0), "snap"), (21, (-10, 0, 0)), (31, (0, 0, 0))))
    c.rot("left_arm", K((0, (0, 0, 0)), (12, M((-140, 0, -14), 1)), (15, M((-142, 0, -14), 1)), (16, M((-40, 0, 30), 1), "snap"),
                        (21, M((-38, 0, 28), 1)), (31, (0, 0, 0))))
    c.rot("left_forearm", K((0, (0, 0, 0)), (12, (-10, 0, 0)), (16, (-30, 0, 0), "snap"), (31, (0, 0, 0))))
    c.f("right_arm", "rotation", lambda t: (tremor(t, 16, 16.5, 18, 22, 1.4, 25, 2), 0, 0))
    return finish(c)


def anim_lava_pool():
    """lava_pool 16+3+11 = 30 (from stage 2): lifts its right foot high, arms out for balance, the weight on its left
    (0-12), holds it up (13-15), stomps it down at 16 (the pools well up under the players), dropping with the blow,
    the fists swung down; recovers into the stage-2 stance."""
    c = attack_clip("lava_pool", 16, 3, 11, ends=(8, 20))
    hipT = T((0, (0, 0, 0)), (12, (2.0, 1.4, 0.4)), (15, (2.0, 1.6, 0.4)), (16, (0, -4.0, -0.6), "in3"), (19, (0, -4.4, -0.6), "out"),
             (24, (0, -2.0, 0)), (30, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (12, (-6, 0, 9)), (15, (-7, 0, 9)), (16, (8, 0, -3), "in3"), (20, (7, 0, -2)), (30, (0, 0, 0)))

    def feet(t):
        k = t / 0.05
        r = (0.0, 0.0, 0.0)
        if 2 < k <= 16:
            f = min(1.0, (k - 2) / 10.0)
            e = f * f * (3 - 2 * f)
            r = (-1.0 * e, 13.0 * e, -3.0 * e)
            if k > 15:
                g = (k - 15) / 1.0
                r = (-1.0, 13.0 * (1 - g * g), -3.0)
        elif k > 16:
            r = (-1.0, 0.0, -3.0) if k < 24 else tuple(np.asarray((-1.0, 0, -3.0)) * (1 - min(1, (k - 24) / 5)))
        pitch = -14 * env(t, tk(4), tk(12), tk(15), tk(16))
        return {"right": (tuple(r), (pitch, 0, 0)), "left": ((0, 0, 0), (0, 0, 0))}
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 16, 17, 18, 22, 0.5, 23), 0)), body_rot=v3(bodyT), feet=feet,
                 knee_out=lambda t: 6 * env(t, tk(2), tk(10), tk(18), tk(26)))
    c.rot("chest", K((0, (0, 0, 0)), (12, (-12, 0, 6)), (15, (-13, 0, 6)), (16, (14, 0, -2), "in3"), (20, (12, 0, 0)), (30, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 16, 16.5, 18, 22, 2.0, 24), tremor(t, 16, 16.5, 18, 22, 1.4, 20, 2), 0))
    c.rot("neck", K((0, (0, 0, 0)), (12, (-12, 0, 0)), (16, (-22, 0, 0), "in3"), (30, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (12, (12, 0, 0)), (16, (34, 0, 0), "in3"), (22, (14, 0, 0)), (30, (0, 0, 0))))
    sym(c, "{}_arm", (0, (0, 0, 0)), (12, (-12, 0, 62)), (15, (-12, 0, 64)), (16, (-30, 0, 24), "in3"), (20, (-30, 0, 24)), (30, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (12, (-30, 0, 0)), (16, (-36, 0, 0), "in3"), (20, (-36, 0, 0)), (30, (0, 0, 0)))
    return finish(c)


def anim_obsidian_shell():
    """obsidian_shell 15+3+12 = 30 (from stage 2): hunches over, crossing its forearms before its chest, head down
    (0-10), strains (11-14), throws its arms down and out at 15 with fists clenched, chest thrust out, roaring at the
    sky (the shell of obsidian rises round it), holds the flex shaking (15-20); back into the stage-2 stance."""
    c = attack_clip("obsidian_shell", 15, 3, 12, ends=(7, 20))
    hipT = T((0, (0, 0, 0)), (10, (0, -3.6, 0.8)), (14, (0, -3.8, 0.9)), (15, (0, -1.2, -0.4), "snap"), (20, (0, -1.4, -0.4)),
             (30, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (10, (10, 0, 0)), (14, (11, 0, 0)), (15, (-6, 0, 0), "snap"), (20, (-5, 0, 0)), (30, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 10, 12, 14, 15, 0.3, 21), 0)), body_rot=v3(bodyT),
                 feet=feet_track((0, (0, 0, 0)), (3, (0, 0, 0)), (9, (2.0, 0, 0)), (22, (2.0, 0, 0)), (29, (0, 0, 0))),
                 knee_out=lambda t: 8 * env(t, tk(3), tk(10), tk(15), tk(22)))
    c.rot("chest", K((0, (0, 0, 0)), (10, (22, 0, 0)), (14, (23, 0, 0)), (15, (-18, 0, 0), "snap"), (20, (-16, 0, 0)), (30, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 10, 12, 14, 15, 1.2, 23) + tremor(t, 15, 16, 19, 22, 1.4, 21), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (10, (18, 0, 0)), (14, (18, 0, 0)), (15, (-32, 0, 0), "snap"), (20, (-30, 0, 0)), (30, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (10, (4, 0, 0)), (14, (6, 0, 0)), (15, (42, 0, 0), "snap"), (20, (40, 0, 0)), (26, (8, 0, 0)),
                   (30, (0, 0, 0))))
    # forearms crossed before the chest (the right over the left), then flung down and out
    c.rot("right_arm", K((0, (0, 0, 0)), (10, (-70, -30, -30)), (14, (-72, -30, -30)), (15, (14, 0, 40), "snap"), (20, (12, 0, 38)),
                         (30, (0, 0, 0))))
    c.rot("left_arm", K((0, (0, 0, 0)), (10, M((-64, -30, -34), 1)), (14, M((-66, -30, -34), 1)), (15, M((14, 0, 40), 1), "snap"),
                        (20, M((12, 0, 38), 1)), (30, (0, 0, 0))))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (10, (-90, 0, 0)), (14, (-92, 0, 0)), (15, (-26, 0, 0), "snap"), (20, (-28, 0, 0)), (30, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((tremor(t, 15, 16, 19, 22, 1.4, 25, s), 0, tremor(t, 10, 12, 14, 15, 1.0, 21, s)), s))
    return finish(c)


def anim_lava_geysers():
    """lava_geysers 16+3+12 = 31 (from stage 2): crouches and digs both fists into the ground before it (0-10), tears
    at the ground, straining (11-15), heaves both arms up at 16 as if ripping the lava out of it (the geysers burst up),
    rearing back, roaring; holds (16-21), recovers into the stage-2 stance."""
    c = attack_clip("lava_geysers", 16, 3, 12, ends=(6, 22))
    hipT = T((0, (0, 0, 0)), (10, (0, -6.0, -0.8)), (15, (0, -6.2, -0.8)), (16, (0, -0.5, 0.8), "snap"), (21, (0, -0.6, 0.8)),
             (31, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (10, (10, 0, 0)), (15, (11, 0, 0)), (16, (-10, 0, 0), "snap"), (21, (-9, 0, 0)), (31, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 11, 13, 15, 16, 0.5, 21), 0)), body_rot=v3(bodyT),
                 feet=feet_track((0, (0, 0, 0)), (2, (0, 0, 0)), (8, (2.4, 0, 0)), (24, (2.4, 0, 0)), (30, (0, 0, 0))),
                 knee_out=lambda t: 10 * env(t, tk(2), tk(10), tk(16), tk(22)))
    c.rot("chest", K((0, (0, 0, 0)), (10, (20, 0, 0)), (15, (21, 0, 0)), (16, (-22, 0, 0), "snap"), (21, (-20, 0, 0)), (31, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 11, 13, 15, 16, 1.4, 23) + tremor(t, 16, 16.5, 19, 23, 1.2, 21), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (10, (-16, 0, 0)), (15, (-18, 0, 0)), (16, (-30, 0, 0), "snap"), (21, (-28, 0, 0)), (31, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (10, (14, 0, 0)), (15, (20, 0, 0)), (16, (42, 0, 0), "snap"), (22, (18, 0, 0)), (31, (0, 0, 0))))
    dig = solve_both(c, 10, (-13.0, 0.4, -34.0), (-8, -10, -5, -51), ground=-0.5)
    for s, nm in SIDES:
        d = dig[s]
        c.rot(f"{nm}_arm", K((0, (0, 0, 0)), (10, tuple(d.arm)), (15, tuple(d.arm)), (16, M((-150, 0, -30), s), "snap"),
                             (21, M((-146, 0, -28), s)), (31, (0, 0, 0))))
        c.rot(f"{nm}_forearm", K((0, (0, 0, 0)), (10, tuple(d.fore)), (15, tuple(d.fore)), (16, (-16, 0, 0), "snap"), (21, (-18, 0, 0)),
                                 (31, (0, 0, 0))))
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((tremor(t, 11, 13, 15, 16, 1.4, 25, s), 0, 0), s))
    return finish(c)


def anim_cataclysm():
    """cataclysm (ultimate) 20+32+14 = 66 (stage 3): rears up to its full height, both fists raised high over its head,
    the chest arched, trembling with the gathering heat (0-19), drives them into the ground at 20 (six fissures erupt),
    holds them there shaking (20-30), wrenches them up and rears back roaring as the second set shows (32-46), and slams
    them down again at 50 (the second set erupts), holds; recovers into its stage-3 crouch."""
    c = attack_clip("cataclysm", 20, 32, 14, ends=(10, 58))
    shown = beat("attack.cataclysm", "second_shown", (32,))[0]
    second = beat("attack.cataclysm", "second", (50,))[0]
    hipT = T((0, (0, 0, 0)), (14, (0, -0.7, 1.2)), (19, (0, -0.8, 1.4)), (20, (0, -7.0, -1.4), "in3"), (22, (0, -7.2, -1.5), "out"),
             (shown - 2, (0, -7.0, -1.4)), (shown + 8, (0, -0.6, 1.2)), (second - 1, (0, -0.7, 1.4)), (second, (0, -7.2, -1.6), "in3"),
             (second + 2, (0, -7.4, -1.7), "out"), (58, (0, -7.0, -1.4)), (66, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (14, (-10, 0, 0)), (19, (-11, 0, 0)), (20, (10, 0, 0), "in3"), (shown - 2, (9, 0, 0)), (shown + 8, (-10, 0, 0)),
              (second - 1, (-11, 0, 0)), (second, (11, 0, 0), "in3"), (58, (10, 0, 0)), (66, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, tremor(t, 20, 21, 24, 30, 0.6, 23) + tremor(t, second, second + 1, second + 4, 58, 0.6, 23)
                                                + 0.3 * tremor(t, 6, 12, 18, 20, 1, 19), 0)),
                 body_rot=v3(bodyT),
                 feet=feet_track((0, (0, 0, 0)), (3, (0, 0, 0)), (9, (2.2, 0, 0)), (60, (2.2, 0, 0)), (66, (0, 0, 0))),
                 knee_out=lambda t: 10 * env(t, tk(14), tk(20), tk(shown - 2), tk(shown + 6)) + 10 * env(t, tk(second - 4), tk(second), tk(58), tk(66)))
    c.rot("chest", K((0, (0, 0, 0)), (14, (-24, 0, 0)), (19, (-26, 0, 0)), (20, (22, 0, 0), "in3"), (22, (23, 0, 0), "out"),
                     (shown - 2, (22, 0, 0)), (shown + 8, (-24, 0, 0)), (second - 1, (-26, 0, 0)), (second, (23, 0, 0), "in3"),
                     (second + 2, (24, 0, 0), "out"), (58, (23, 0, 0)), (66, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 20, 20.5, 24, 30, 2.0, 24) + tremor(t, second, second + 0.5, second + 4, 58, 2.2, 24)
                                        + tremor(t, 6, 12, 18, 20, 1.0, 19), tremor(t, 20, 20.5, 24, 30, 0.9, 21, 3), 0))
    c.rot("neck", K((0, (0, 0, 0)), (14, (-30, 0, 0)), (20, (-32, 0, 0), "in3"), (shown - 2, (-28, 0, 0)), (shown + 8, (-36, 0, 0)),
                    (second, (-32, 0, 0), "in3"), (58, (-28, 0, 0)), (66, (0, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (14, (34, 0, 0)), (20, (40, 0, 0), "in3"), (28, (26, 0, 0)), (shown + 8, (44, 0, 0)),
                   (second, (40, 0, 0), "in3"), (58, (26, 0, 0)), (66, (0, 0, 0))))
    first = solve_both(c, 20, (-10.0, 0.4, -40.0), (-19, -12, -13, -49), ground=0.5)
    again = solve_both(c, second, (-10.0, 0.4, -40.0), (-19, -12, -13, -49), ground=0.5)
    over = (-172, 0, 6, -30)
    for s, nm in SIDES:
        f, g = first[s], again[s]
        c.rot(f"{nm}_arm", K((0, (0, 0, 0)), (4, M((16, 0, 8), s)), (14, M(over[:3], s)), (19, M((-176, 0, 8), s)), (20, tuple(f.arm), "in3"),
                             (shown - 2, tuple(f.arm)), (shown + 8, M(over[:3], s)), (second - 1, M((-176, 0, 8), s)),
                             (second, tuple(g.arm), "in3"), (58, tuple(g.arm)), (66, (0, 0, 0))))
        c.rot(f"{nm}_forearm", K((0, (0, 0, 0)), (14, (over[3], 0, 0)), (19, (-36, 0, 0)), (20, tuple(f.fore), "in3"),
                                 (shown - 2, tuple(f.fore)), (shown + 8, (over[3], 0, 0)), (second - 1, (-36, 0, 0)),
                                 (second, tuple(g.fore), "in3"), (58, tuple(g.fore)), (66, (0, 0, 0))))
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: (tremor(t, 20, 20.5, 22, 28, 1.6, 26, s) + tremor(t, second, second + 0.5, second + 2, second + 8, 1.6, 26, s)
                                                     + tremor(t, 6, 12, 18, 20, 1.6, 23, s), 0, 0))
    return finish(c)


def anim_molten_rain():
    """molten_rain 15+102+14 = 131 (stage 3): sweeps both arms down and back, crouching (0-12), flings them up and wide
    at 15, palms to the sky, chest thrown out, roaring (the rain begins), holds them spread while the globs fall, the
    trunk sweeping slowly round, the arms heaving up at every volley (15, 29, ..., 99), to the rain's end (115); lets
    them fall and recovers into its stage-3 crouch."""
    c = attack_clip("molten_rain", 15, 102, 14, ends=(10, 120))
    volleys = beat("attack.molten_rain", "volleys", (15, 29, 43, 57, 71, 85, 99))
    end = beat("attack.molten_rain", "rain_end", (115,))[0]
    heave = lambda t: sum(pulse(t, k, 2, 6) for k in volleys[1:])
    chan = lambda t: env(t, tk(15), tk(22), tk(end - 6), tk(end))
    sweep = lambda t: math.sin(TAU * (t - tk(15)) / tk(56)) * chan(t)        # a slow sweep round and back, twice
    hipT = T((0, (0, 0, 0)), (12, (0, -6.0, 1.0)), (14, (0, -6.2, 1.1)), (15, (0, -0.6, -0.4), "snap"), (end, (0, -1.0, -0.4)),
             (end + 4, (0, -3.0, 0)), (131, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (12, (12, 0, 0)), (14, (13, 0, 0)), (15, (-6, 0, 0), "snap"), (end, (-5, 0, 0)), (131, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -0.8 * heave(t), 0)),
                 body_rot=v3(lambda t: bodyT(t) + np.array([2 * heave(t), 10 * sweep(t), 0])),
                 feet=feet_track((0, (0, 0, 0)), (3, (0, 0, 0)), (9, (2.0, 0, 0)), (122, (2.0, 0, 0)), (130, (0, 0, 0))),
                 knee_out=lambda t: 9 * env(t, tk(3), tk(12), tk(15), tk(22)) + 3 * chan(t))
    c.rot("chest", K((0, (0, 0, 0)), (12, (24, 0, 0)), (14, (25, 0, 0)), (15, (-22, 0, 0), "snap"), (end, (-20, 0, 0)), (end + 6, (6, 0, 0)),
                     (131, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (-3 * heave(t) + tremor(t, 15, 18, end - 4, end, 0.6, 15), 8 * sweep(t), 0))
    c.rot("neck", K((0, (0, 0, 0)), (12, (-12, 0, 0)), (15, (-32, 0, 0), "snap"), (end, (-30, 0, 0)), (end + 6, (-6, 0, 0)), (131, (0, 0, 0))))
    c.f("neck", "rotation", lambda t: (0, -6 * sweep(t), 0))
    c.rot("jaw", K((0, (0, 0, 0)), (12, (10, 0, 0)), (15, (42, 0, 0), "snap"), (30, (30, 0, 0)), (end, (28, 0, 0)), (end + 6, (8, 0, 0)),
                   (131, (0, 0, 0))))
    c.f("jaw", "rotation", lambda t: (8 * heave(t), 0, 0))
    sym(c, "{}_arm", (0, (0, 0, 0)), (12, (40, 0, 40)), (14, (42, 0, 40)), (15, (-150, 0, -40), "snap"), (end, (-146, 0, -38)),
        (end + 4, (-60, 0, 0)), (131, (0, 0, 0)))
    sym(c, "{}_forearm", (0, (0, 0, 0)), (4, (-40, 0, 0)), (12, (-56, 0, 0)), (15, (-24, 0, 0), "snap"), (end, (-22, 0, 0)), (131, (0, 0, 0)))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((-10 * heave(t), 0, 6 * heave(t)), s))
    return finish(c)


# ------------------------------------------------------------------------------------------------ scenes

def anim_stagger():
    """stagger (50): rocked back a step (0-4), slumps forward onto both fists, the knuckles on the ground before it,
    head hanging, heaving (4-38), shoves itself back up (38-50)."""
    assert TIMINGS.scene("stagger") == 50, "stagger: authored for 50 ticks"
    c = Clip("stagger", tk(TIMINGS.scene("stagger")))
    hipT = T((0, (0, 0, 0)), (4, (0, -0.6, 2.4), "out"), (12, (0.4, -5.0, 1.4)), (38, (0.4, -4.6, 1.4)), (48, (0, -0.4, 0)),
             (50, (0, 0, 0)))
    bodyT = T((0, (0, 0, 0)), (4, (-7, 0, 0), "out"), (12, (12, -4, 2)), (38, (12, -4, 2)), (48, (1, 0, 0)), (50, (0, 0, 0)))
    breathe = lambda t: math.sin(TAU * (t - tk(12)) / 0.8) * env(t, tk(12), tk(16), tk(34), tk(40))

    def feet(t):
        k = t / 0.05
        r = rk.step_arc(k, 0, 6, (0, 0, 0), (-0.6, 0, 8.0), 3.0)
        if k > 39:
            r = rk.step_arc(k, 39, 47, (-0.6, 0, 8.0), (0, 0, 0), 2.6)
        return {"right": (tuple(r), (0, 0, 0)), "left": ((0.6, 0, -2.0 * env(t, 0, tk(8), tk(40), tk(48))), (0, 0, 0))}
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -0.7 * breathe(t), 0)), body_rot=v3(bodyT), feet=feet,
                 knee_out=lambda t: 7 * env(t, tk(4), tk(12), tk(38), tk(48)))
    c.rot("chest", K((0, (0, 0, 0)), (4, (-18, 6, 0), "out"), (12, (18, -6, 4)), (38, (16, -6, 4)), (48, (2, 0, 0)), (50, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (-4 * breathe(t), 0, 0))
    c.rot("neck", K((0, (0, 0, 0)), (4, (-24, 0, 0), "out"), (12, (14, 0, 6)), (38, (12, 0, 6)), (42, (-6, 0, 0)), (50, (0, 0, 0))))
    c.rot("head", K((0, (0, 0, 0)), (4, (-6, 0, 0), "out"), (12, (10, 0, 4)), (38, (8, 0, 4)), (44, (0, 0, 0)), (50, (0, 0, 0))))
    c.f("neck", "rotation", lambda t: (2 * breathe(t), 7 * math.sin(TAU * (t - tk(20)) / 1.1) * env(t, tk(20), tk(26), tk(34), tk(40)), 0))
    c.rot("jaw", K((0, (0, 0, 0)), (4, (32, 0, 0), "out"), (12, (20, 0, 0)), (38, (18, 0, 0)), (50, (0, 0, 0))))
    c.f("jaw", "rotation", lambda t: (6 * (0.5 + 0.5 * breathe(t)) * env(t, tk(12), tk(16), tk(34), tk(40)), 0, 0))
    # the knuckles on the ground before it through the slump (solved where it slumps and where it pushes back up)
    slump = solve_both(c, 12, (-17.0, 0.5, -28.0), (0, -4, -8, -50), ground=-0.8)
    rise = {s: solve(c, 38, s, MP((-17.0, 0.5, -28.0), s), tuple(M(slump[s].arm, s)) + (slump[s].fore[0],), ground=-0.8) for s, _ in SIDES}
    for s, nm in SIDES:
        c.rot(f"{nm}_arm", K((0, (0, 0, 0)), (4, M((30, 0, 44), s), "out"), (12, tuple(slump[s].arm)), (38, tuple(rise[s].arm)),
                             (48, M((-4, 0, 0), s)), (50, (0, 0, 0))))
        c.rot(f"{nm}_forearm", K((0, (0, 0, 0)), (4, (-20, 0, 0)), (12, tuple(slump[s].fore)), (38, tuple(rise[s].fore)), (50, (0, 0, 0))))
    return finish(c)


def _transition(name, frm, to, roar):
    """phase2 / phase3 (70 ticks): from stage ``frm``'s posture into stage ``to``'s. Jolted (0-3), it rears up with both
    fists raised over its head (3-10), strikes them onto the ground on the beat (SLAM_FIST, the clip's ``strike``:
    MagmaTitan bursts lava there and the cracks run or the streams flow), holds them there shaking, then rears up into
    its roar (``roar``: its keys) and settles into the new stance by 60; the new parts grow out over its first second
    (the renderer), the clip sells it."""
    assert TIMINGS.scene("transition", "cinematic") == 70, f"{name}: authored for a 70-tick stage change"
    c = Clip(name, tk(TIMINGS.scene("transition", "cinematic")))
    a, b = POSE[frm], POSE[to]
    S = TIMINGS.beat(name, "strike")[0]
    trem = lambda t: tremor(t, S, S + 1, S + 4, S + 10, 1.0, 20) + 0.6 * tremor(t, 24, 28, 42, 48, 1.0, 18)
    # It rears up with the trunk, not the hips (the legs are straight at rest: a raised pelvis lifts the feet), and
    # steps into the new stance one foot after the other (the right 3-7, the left 7-11), the other planted.
    hipT = T((0, a["hip"]), (3, (0, a["hip"][1] - 1.0, 1.4), "out"), (S - 4, (0, -0.9, 1.2)), (S - 1, (0, -0.9, 1.2)),
             (S, (0, -6.4, -1.2), "in3"), (S + 2, (0, -7.0, -1.4), "out"), (S + 8, (0, -6.2, -1.2)), *roar["hip"],
             (60, b["hip"]), (70, b["hip"]))
    bodyT = T((0, a["body"]), (3, (-6, 0, 0), "out"), (S - 4, (-10, 0, 0)), (S - 1, (-11, 0, 0)), (S, (10, 0, 0), "in3"),
              (S + 8, (9, 0, 0)), *roar["body"], (60, b["body"]), (70, b["body"]))
    sa, sb = stance(a["fx"], a["fz"]), stance(b["fx"], b["fz"])
    step = 2.4 if (a["fx"], tuple(a["fz"])) != (b["fx"], tuple(b["fz"])) else 0.0

    def feet_fn(t):
        k = t / 0.05
        return {nm: (tuple(rk.step_arc(k, t0, t0 + 4, sa[nm][0], sb[nm][0], step)), (0, 0, 0))
                for nm, t0 in (("right", 3), ("left", 7))}
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, 0.4 * trem(t), 0)), body_rot=v3(bodyT), feet=feet_fn,
                 knee_out=lambda t: float(T((0, (a["knee"], 0, 0)), (S - 4, (4, 0, 0)), (S, (10, 0, 0)), (S + 8, (10, 0, 0)),
                                            (44, (b["knee"] + 2, 0, 0)), (60, (b["knee"], 0, 0)), (70, (b["knee"], 0, 0)))(t)[0]))
    for bone, up, down in (("chest", (-25, 0, 0), (22, 0, 0)), ("neck", (-24, 0, 0), (-28, 0, 0)), ("jaw", (26, 0, 0), (38, 0, 0))):
        c.rot(bone, K((0, a[bone]), (3, up, "out"), (S - 4, up), (S - 1, up), (S, down, "in3"), (S + 8, down),
                      *roar[bone], (60, b[bone]), (70, b[bone])))
    c.f("chest", "rotation", lambda t: (trem(t) * 1.4, shake(t, 16, 0.8, 3) * env(t, tk(S), tk(S + 1), tk(42), tk(48)), 0))
    c.f("neck", "rotation", lambda t: (shake(t, 21, 1.2, 5) * env(t, tk(24), tk(28), tk(42), tk(48)), 0,
                                       shake(t, 17, 0.9, 1) * env(t, tk(24), tk(28), tk(42), tk(48))))
    # both fists up over its head, struck onto SLAM_FIST and its mirror on the beat (solved strictly: the lava bursts
    # there; the arms' position keys first, so the solve allows for them), then into the roar
    sym(c, "{}_arm", (0, a["armpos"]), (S, (0, 0.4, 0)), (44, (0, 0.8, 0)), (60, b["armpos"]), (70, b["armpos"]), pos=True)
    hits = solve_both(c, S, SLAM_FIST, (-17, -7, -7, -48), strict=1.0, ground=0.0)
    over = (-170, 0, 6, -32)
    if "pounds" in roar:      # the roar's arm keys are chest-beats, solved on this clip's trunk
        beats = pounds_at(c, roar["pounds"][0])
        for s, _ in SIDES:
            hit, back = beats[s]
            roar[("arm", s)] = [(k, tuple(hit.arm if i % 2 else back.arm), "io") for i, k in enumerate(roar["pounds"])]
            roar[("fore", s)] = [(k, tuple(hit.fore if i % 2 else back.fore), "io") for i, k in enumerate(roar["pounds"])]
    for s, nm in SIDES:
        h = hits[s]
        c.rot(f"{nm}_arm", K((0, M(a["arm"], s)), (3, M((-20, 0, 24), s), "out"), (S - 7, M((-110, 0, -10), s)), (S - 4, M(over[:3], s)),
                             (S - 1, M((-174, 0, 8), s)),
                             (S, tuple(h.arm), "in3"), (S + 8, tuple(h.arm)),
                             *(roar[("arm", s)] if ("arm", s) in roar else [(k[0], M(k[1], s)) + tuple(k[2:]) for k in roar["arm"]]),
                             (60, M(b["arm"], s)), (70, M(b["arm"], s))))
        c.rot(f"{nm}_forearm", K((0, a["fore"]), (3, (-30, 0, 0)), (S - 4, (over[3], 0, 0)), (S - 1, (-36, 0, 0)),
                                 (S, tuple(h.fore), "in3"), (S + 8, tuple(h.fore)), *roar.get(("fore", s), roar.get("fore", [])),
                                 (60, b["fore"]), (70, b["fore"])))
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((shake(t, 23, 1.4, s) * env(t, tk(24), tk(28), tk(42), tk(48)), 0, 0), s))
    return finish(c)


def anim_phase2():
    """phase2: jolted (0-3), rears up, fists over its head as the horns and the magma rocks grow (3-10), strikes them onto
    the ground at 14 (the cracks run from them), then rears up and pounds its chest, roaring at the sky (24-44), and
    sinks into the lower stage-2 stance."""
    return _transition("phase2", 0, 1, dict(
        hip=[(24, (0, -0.4, 0.6), "out"), (44, (0, -0.8, 0.6))],
        body=[(24, (-5, 0, 0), "out"), (44, (-4, 0, 0))],
        chest=[(24, (-22, 0, 0), "out"), (44, (-20, 0, 0))],
        neck=[(24, (-30, 0, 0), "out"), (44, (-28, 0, 0))],
        jaw=[(24, (42, 0, 0), "out"), (42, (40, 0, 0))],
        pounds=(24, 28, 32, 36, 40, 44)))


def anim_phase3():
    """phase3: the volcanic spines tear out of its back and slam it forward (0-3), it heaves both fists up (3-10),
    strikes them onto the ground at 14 (the lava streams flow from them), then spreads its arms wide and roars down at
    the challenger (24-44), and settles into the stage-3 crouch."""
    return _transition("phase3", 1, 2, dict(
        hip=[(24, (0, -3.4, 0.4), "out"), (44, (0, -3.8, 0.2))],
        body=[(24, (5, 0, 0), "out"), (44, (6, 0, 0))],
        chest=[(24, (-6, 0, 0), "out"), (44, (4, 0, 0))],
        neck=[(24, (-30, 0, 0), "out"), (44, (-26, 0, 0))],
        jaw=[(24, (46, 0, 0), "out"), (42, (44, 0, 0))],
        arm=[(24, (-12, 0, 84), "out"), (44, (-10, 0, 78))],
        fore=[(24, (-18, 0, 0), "out"), (44, (-24, 0, 0))]))


def anim_intro():
    """intro (120): a heap of cooled rock, curled low under its crust, fists drawn in, head down, heaving as the crust
    cracks (0-15, the heaves), bursts up out of it at 16 (the crust flies apart, MagmaTitan#onIntro), arms flung wide
    and roaring, rising to its full height (16-40: the veterans' 40-tick intro ends here), pounds its chest with both
    fists (44-68), roars at the sky (68-78), raises both fists and strikes them onto the ground at the slam (88: lava
    bursts there), glares (88-106), settles into the idle (106-120)."""
    assert (TIMINGS.scene("intro", "cinematic"), TIMINGS.scene("intro", "veteran")) == (120, 40), "intro: authored for 120 / 40"
    c = Clip("intro", tk(TIMINGS.scene("intro", "cinematic")))
    heaves = TIMINGS.beat("intro", "heaves")
    B = TIMINGS.beat("intro", "burst")[0]
    S = TIMINGS.beat("intro", "slam")[0]
    assert B + 1 < 26 and 78 < S < 106, "intro: the burst before the rise, the slam after the roar"
    heave = lambda t: sum(pulse(t, k, 2, 4) for k in heaves)
    pounds = (46, 51, 56, 61, 66)
    beat_ = lambda t: sum(pulse(t, k, 1, 3) for k in pounds)
    hipT = T((0, (0, -11.0, 0.6)), (B - 1, (0, -11.4, 0.6)), (B + 1, (0, -7.6, 0.2), "snap"), (34, (0, -0.4, 0)),
             (40, (0, -0.4, 0)), (68, (0, -0.6, 0.4)), (78, (0, -0.4, 0.8)), (S - 2, (0, -0.5, 1.0)), (S, (0, -6.4, -1.2), "in3"),
             (S + 2, (0, -7.0, -1.4), "out"), (100, (0, -6.0, -1.0)), (110, (0, -1.6, -0.2)), (120, (0, 0, 0)))
    bodyT = T((0, (14, 0, 0)), (B - 1, (14, 0, 0)), (B + 1, (-4, 0, 0), "snap"), (40, (-3, 0, 0)), (68, (-4, 0, 0)), (78, (-8, 0, 0)),
              (S - 2, (-9, 0, 0)), (S, (10, 0, 0), "in3"), (100, (9, 0, 0)), (120, (0, 0, 0)))
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -0.8 * heave(t) + tremor(t, 0, B - 2, B - 1, B + 1, 0.4, 22)
                                                + tremor(t, S, S + 1, S + 3, S + 8, 0.4, 23), 0)),
                 body_rot=v3(bodyT), feet=feet_track((0, (1.8, 0, 0)), (40, (1.8, 0, 0)), (106, (1.6, 0, 0)), (120, (0, 0, 0))),
                 knee_out=lambda t: float(T((0, (18, 0, 0)), (B + 1, (16, 0, 0)), (40, (4, 0, 0)), (S, (10, 0, 0)), (106, (8, 0, 0)),
                                            (120, (0, 0, 0)))(t)[0]))
    c.rot("chest", K((0, (30, 0, 0)), (B - 1, (31, 0, 0)), (B + 1, (-18, 0, 0), "snap"), (26, (-12, 0, 0)), (40, (-10, 0, 0)),
                     (44, (-16, 0, 0)), (68, (-16, 0, 0)), (72, (-24, 0, 0)), (78, (-20, 0, 0)), (S - 2, (-20, 0, 0)), (S, (22, 0, 0), "in3"),
                     (S + 2, (24, 0, 0), "out"), (100, (20, 0, 0)), (120, (0, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 0, B - 2, B - 1, B + 1, 2.0, 22) + 4 * heave(t) + 2.5 * beat_(t)
                                        + tremor(t, 68, 70, 76, 80, 1.2, 18) + tremor(t, S, S + 0.5, S + 3, S + 8, 1.6, 24),
                                        tremor(t, 0, B - 2, B - 1, B + 1, 1.2, 19, 4), 0))
    c.rot("neck", K((0, (22, 0, 0)), (B - 1, (22, 0, 0)), (B + 1, (-24, 0, 0), "snap"), (40, (-14, 0, 0)), (44, (-14, 0, 0)), (68, (-16, 0, 0)),
                    (72, (-36, 0, 0)), (78, (-30, 0, 0)), (S, (-30, 0, 0), "in3"), (100, (-26, 0, 0)), (106, (-12, 0, 0)), (120, (0, 0, 0))))
    c.rot("head", K((0, (10, 0, 0)), (B - 1, (10, 0, 0)), (B + 1, (-6, 0, 0), "snap"), (40, (0, 0, 0)), (120, (0, 0, 0))))
    c.f("neck", "rotation", lambda t: (tremor(t, 68, 70, 76, 80, 1.4, 21, 5), 0, tremor(t, 68, 70, 76, 80, 1.0, 17, 1)))
    c.rot("jaw", K((0, (0, 0, 0)), (B - 1, (2, 0, 0)), (B + 1, (36, 0, 0), "snap"), (26, (22, 0, 0)), (40, (20, 0, 0)), (44, (14, 0, 0)),
                   (68, (16, 0, 0)), (72, (44, 0, 0)), (78, (40, 0, 0)), (84, (10, 0, 0)), (S, (30, 0, 0), "in3"), (96, (12, 0, 0)),
                   (120, (0, 0, 0))))
    # curled with the fists drawn in under it, flung wide on the burst, pounding its chest (alternating), up for the
    # slam, the fists struck onto SLAM_FIST (solved strictly: the lava bursts there)
    hits = solve_both(c, S, SLAM_FIST, (-17, -7, -7, -48), strict=1.0, ground=0.0)
    beats = pounds_at(c, 56)
    over = (-170, 0, 6, -32)
    for k, (s, nm) in enumerate(SIDES):
        h = hits[s]
        hit, back = beats[s]
        keys = [(0, M((-46, 0, -14), s)), (B - 1, M((-48, 0, -14), s)), (B + 1, M((-12, 0, 96), s), "snap"), (30, M((-6, 0, 82), s)),
                (40, M((-8, 0, 72), s)), (44, tuple(back.arm))]
        fkeys = [(44, tuple(back.fore))]
        for i, tb in enumerate(pounds):
            mine = (i % 2) == k
            keys += [(tb, tuple(hit.arm) if mine else tuple(back.arm), "io")]
            fkeys += [(tb, tuple(hit.fore) if mine else tuple(back.fore), "io")]
        keys += [(68, tuple(back.arm)), (72, M((-10, 0, 84), s), "out"), (78, M((-12, 0, 78), s)), (S - 7, M((-110, 0, -10), s)),
                 (S - 4, M(over[:3], s)), (S - 1, M((-174, 0, 8), s)), (S, tuple(h.arm), "in3"), (100, tuple(h.arm)), (110, M((-20, 0, 4), s)), (120, (0, 0, 0))]
        c.rot(f"{nm}_arm", K(*keys))
        c.rot(f"{nm}_forearm", K((0, (-104, 0, 0)), (B - 1, (-106, 0, 0)), (B + 1, (-20, 0, 0), "snap"), (40, (-26, 0, 0)), *fkeys,
                                 (68, tuple(back.fore)), (72, (-24, 0, 0)), (78, (-30, 0, 0)), (S - 4, (over[3], 0, 0)), (S - 1, (-36, 0, 0)),
                                 (S, tuple(h.fore), "in3"), (100, tuple(h.fore)), (120, (0, 0, 0))))
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((tremor(t, 0, B - 2, B - 1, B + 1, 1.8, 23, s) + tremor(t, S, S + 0.5, S + 2, S + 8, 1.4, 26, s),
                                                       0, 4 * heave(t)), s))
    return finish(c, ends="end")


def anim_death():
    """death (140, held): rocked by the blow, roaring (0-8), staggers and drops onto both knees (24), kneels swaying, its
    head sinking, its fire guttering (24-52), slumps forward onto its fists (60), trembles as the glow fails (60-90),
    then crumbles: it sinks into the ground, breaking apart (96-112). Gone by 112; removed at 140."""
    assert TIMINGS.scene("death", "cinematic") == 140, "death: authored for 140 ticks"
    c = Clip("death", tk(TIMINGS.scene("death", "cinematic")), loop="hold")
    KN = TIMINGS.beat("death", "knees")[0]
    F = TIMINGS.beat("death", "fists")[0]
    D = TIMINGS.beat("death", "crumble")[0]
    assert 10 < KN < 50 < F < D and D + 16 < 140, "death: the beats must fit the clip"
    crumble = lambda t: 0.0 if t < tk(D) else min(1.0, (t - tk(D)) / tk(16))
    hipT = T((0, (0, 0, 0)), (6, (0, -1.0, 2.4), "out"), (16, (0, -6.0, 3.0)), (KN, (0, -13.6, 3.0), "in"), (KN + 3, (0, -13.0, 3.0), "out"),
             (52, (0, -13.4, 3.2)), (F, (0, -14.4, 1.0), "in"), (140, (0, -14.4, 1.0)))
    bodyT = T((0, (0, 0, 0)), (6, (-10, 0, 0), "out"), (KN, (4, 0, 2)), (40, (8, 0, -3)), (52, (10, 0, 2)), (F, (20, 0, 0), "in"),
              (140, (20, 0, 0)))

    def feet(t):
        k = t / 0.05
        f = min(1.0, max(0.0, (k - 10) / (KN - 10)))
        e = f * f * (3 - 2 * f)
        # both feet slide back behind it as it drops onto its knees, the shins down on the ground, the soles up
        return {"right": ((-0.6, 0, 14.0 * e), (150 * e, 0, 0)), "left": ((0.6, 0, 14.0 * e), (150 * e, 0, 0))}
    legs().apply(c, hip=v3(lambda t: hipT(t) + (0, -0.4 * tremor(t, F, F + 4, 86, 94, 1.0, 13), 0)), body_rot=v3(bodyT), feet=feet,
                 knee_out=lambda t: 6 * min(1, t / tk(20)))
    c.rot("chest", K((0, (0, 0, 0)), (6, (-22, 0, 0), "out"), (KN, (10, 0, 0)), (40, (14, -6, 4)), (52, (18, 4, -4)),
                     (F, (18, 0, 0), "in"), (140, (18, 0, 0))))
    c.f("chest", "rotation", lambda t: (tremor(t, 26, 32, 48, 54, 0.8, 13) + tremor(t, F, F + 4, 86, 94, 1.2, 17),
                                        3 * math.sin(TAU * (t - tk(30)) / 1.5) * env(t, tk(30), tk(36), tk(48), tk(54)), 0))
    c.rot("neck", K((0, (0, 0, 0)), (6, (-30, 0, 0), "out"), (KN, (-6, 0, 0)), (40, (6, 0, -6)), (52, (16, 0, 6)), (F, (-10, 0, 0), "in"),
                    (140, (-10, 0, 0))))
    c.rot("head", K((0, (0, 0, 0)), (6, (-8, 0, 0), "out"), (KN, (4, 0, 0)), (52, (10, 0, 0)), (F, (6, 0, 0)), (140, (6, 0, 0))))
    c.rot("jaw", K((0, (0, 0, 0)), (6, (42, 0, 0), "out"), (KN, (18, 0, 0)), (44, (26, 0, 0)), (F, (30, 0, 0)), (140, (30, 0, 0))))
    # its knees come down where MagmaTitan.DEATH_KNEE says (its lava and smoke burst there): the leg IK puts them
    for s, nm in SIDES:
        knee = rk.world_point(rig(), c, tk(KN), f"{nm}_shin", rig().pivot(f"{nm}_shin"))
        want = MP(DEATH_KNEE, s)
        off = math.hypot(knee[0] - want[0], knee[2] - want[2])
        assert off <= 0.5 and abs(knee[1] - want[1]) <= 1.0, f"death t{KN}: the {nm} knee comes down at {np.round(knee, 2)}, not {want}"
    # the arms: flung up by the blow, hanging as it kneels, the fists on the ground before it as it slumps (solved
    # strictly on MagmaTitan.DEATH_FIST, where its lava splashes)
    hands = solve_both(c, F, DEATH_FIST, (-3, -4, 10, -85), strict=1.0, ground=0.0)
    for s, nm in SIDES:
        h = hands[s]
        c.rot(f"{nm}_arm", K((0, (0, 0, 0)), (6, M((34, 0, 46), s), "out"), (KN, M((-34, 0, 14), s)), (52, M((-30, 0, 10), s)),
                             (F, tuple(h.arm), "in"), (140, tuple(h.arm))))
        c.rot(f"{nm}_forearm", K((0, (0, 0, 0)), (6, (-24, 0, 0)), (KN, (-50, 0, 0)), (52, (-46, 0, 0)), (F, tuple(h.fore), "in"), (140, tuple(h.fore))))
    # crumbling: the whole body sinks into the ground, slumping flat and breaking apart; scaled away as it goes
    drop = {"head": (0, -6, -4), "jaw": (0, -4, -3), "right_arm": (-5, -4, 0), "left_arm": (5, -4, 0), "chest": (0, -3, 0),
            "stage2_horns": (0, -2, 0), "stage3_volcanic_spikes": (0, -4, 6)}
    tip = {"head": (30, 0, 20), "right_arm": (0, 0, 30), "left_arm": (0, 0, -30), "chest": (14, 0, 0), "jaw": (20, 0, 0),
           "stage3_volcanic_spikes": (-30, 0, 0)}
    for bn, v in drop.items():
        vv = np.asarray(v, float)
        c.f(bn, "position", lambda t, vv=vv: vv * crumble(t))
    for bn, v in tip.items():
        vv = np.asarray(v, float)
        c.f(bn, "rotation", lambda t, vv=vv: vv * crumble(t))
    c.f("root", "position", lambda t: (0, -12 * (crumble(t) ** 1.5), 0))
    c.f("root", "scale", lambda t: ((1 + 0.3 * crumble(t)) * (1.0 if crumble(t) < 1 else 0.01),
                                    max(0.01, 1 - crumble(t)) if crumble(t) < 1 else 0.01,
                                    (1 + 0.3 * crumble(t)) * (1.0 if crumble(t) < 1 else 0.01)))
    return finish(c, ends="start")


# ------------------------------------------------------------------------------------------------ the set

def anim_phase_legacy():
    """"phase": the 1.x stage-change clip, kept as the fallback the AI's grounding pulse names (unused by this boss)."""
    from magma_titan import anim_phase
    return anim_phase()


def clips():
    return [anim_idle_p(0), anim_idle_p(1), anim_idle_p(2), anim_walk_p(0), anim_walk_p(1), anim_walk_p(2),
            anim_intro(), anim_phase2(), anim_phase3(), anim_death(), anim_stagger(), anim_phase_legacy(),
            anim_meteor(), anim_eruption(), anim_flame_breath(), anim_magma_fist(), anim_fire_geyser(),
            anim_lava_pool(), anim_obsidian_shell(), anim_lava_geysers(), anim_cataclysm(), anim_molten_rain()]


# Key ticks per clip for the sheets (animkit.sheet) and the stage the clip plays in: an attack's in server ticks (the
# timing table's), shown at the clip tick that plays then; a scene's or loop's in clip ticks.
SHEETS = {
    "idle": (1, "0:base,15:breath in,30:,45:breath out"),
    "idle_p2": (2, "0:base,12:,24:,36:"),
    "idle_p3": (3, "0:base,8:,16:,24:"),
    "walk": (1, "0:R strike,2:,5:,7:,9.5:L strike,14:"),
    "walk_p2": (2, "0:R strike,3:,5:,8:,11:L strike,16:"),
    "walk_p3": (3, "0:R strike,2:,4:,7:,9:L strike,13:"),
    "intro": (1, "0:curled,6:heave,11:heave,16:BURST,26:rising,40:risen (veteran end),51:pound,61:pound,72:roar,84:up,88:SLAM,106:glare,120:end"),
    "phase2": (2, "0:start,3:jolt,10:raised,14:STRIKE,20:,30:pound,37:,44:hold,58:settling,70:end=idle_p2"),
    "phase3": (3, "0:start,3:jolt,10:raised,14:STRIKE,20:,30:roar,44:hold,58:settling,70:end=idle_p3"),
    "death": (1, "0:blow,6:rocked,16:,24:KNEES,40:kneels,52:,60:FISTS,80:,96:CRUMBLE,104:,112:gone"),
    "stagger": (1, "0:hit,4:rocked,12:slumped,26:heaving,40:rising,50:end"),
    "attack.meteor": (1, "0:start,4:,8:raised,12:call,20:IMPACT land,24:call,32:land,44:land,50:,58:end"),
    "attack.eruption": (1, "0:start,4:dip,15:fists up,19:peak,20:IMPACT,24:,30:held,36:,43:end"),
    "attack.flame_breath": (1, "0:start,6:,10:drawn in,12:IMPACT breath,24:burst,36:burst,38:,44:,50:end"),
    "attack.magma_fist": (1, "0:start,6:,11:coiled,14:IMPACT launch,17:charge,20:PUNCH,25:,30:crack end,38:,47:end"),
    "attack.fire_geyser": (1, "0:start,6:,12:coiled,15:,16:IMPACT uppercut,21:,26:,31:end"),
    "attack.lava_pool": (2, "0:start,6:,12:foot up,15:,16:IMPACT stomp,20:,24:,30:end"),
    "attack.obsidian_shell": (2, "0:start,6:,10:crossed,14:,15:IMPACT flex,20:,24:,30:end"),
    "attack.lava_geysers": (2, "0:start,6:,10:dug in,15:,16:IMPACT heave,21:,26:,31:end"),
    "attack.cataclysm": (3, "0:start,8:,14:raised,19:,20:IMPACT,28:,32:second shown,40:raised,50:SECOND,58:,66:end"),
    "attack.molten_rain": (3, "0:start,8:,12:low,15:IMPACT fling,29:volley,50:,71:volley,99:,115:rain end,122:,131:end"),
}


def write(names=None):
    """Exports the animation file only (no texture painting): the quick loop while posing."""
    tl.export_anims(clips(), tl.asset_paths(NAME)["anim"])


def sheets(names=None, views=("front", "3/4", "side")):
    """Renders the key-frame sheet of each clip (preview/clips/), stage parts and texture per its stage."""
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
        out.append(sheet.sheet(FAMILY, NAME, n, keys, stage=stage, views=views, scale=3.0, frame=(110, 96)))
    return out


if __name__ == "__main__":
    import sys
    write()
    for p in sheets(sys.argv[1:] or None):
        print(p)
