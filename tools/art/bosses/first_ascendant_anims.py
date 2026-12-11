"""The First Ascendant's animation set, authored to the gameplay timings of
ascendant/FirstAscendant.java and its realms (ascendant/realm/), read from its timings file
(tools/art/timings/first_ascendant.json; void_sovereign_anims.py is the worked example this follows).

Attack keys are written in server ticks (``K``/``T``: tick 0 = the attack's first tick, impact = windup ticks);
``attack_clip`` (animkit.attacks) checks those windows against Java's and bakes the clip ``lead`` ticks earlier, so on
screen every impact lands on the server's impact tick. Every attack clip runs exactly its attack's ticks.

**The blade.** His longsword is two blocks from guard to point, held in the right fist; its rest turn (first_ascendant's
``REST``) slopes it down, out and back past his right foot. A clip never keys the sword's Euler angles by hand: it aims
the blade (``blade``: at each key a direction in model space and the side its flats face, ``Aim``), the blade turns the
short way in model space between the keys, and the sword's turn in the fist is solved from the fist's frame at every
tick (made continuous by animkit.euler). A cut is a swing in one plane (``Plane``: its Aims all have the flats facing
across it), so the edge leads; each accelerates into its impact (released two ticks before it, "in", then "lin") and
follows through ("out"), as the Void Sovereign's do. A thrust leads with the point. The fists are placed by IK where a
key gives a place (``At``, animkit.rig.reach): the right one by the grip, the left on the hilt above it for a
two-handed blow (``hilt``). Every clip is checked as it is made (``finish``): no corner of the sword's boxes below the
floor at any half tick (``blade_check``), the blade no deeper than a plate's brush into his trunk, head, plates or legs
(``body_check``). The bake samples finer wherever GeckoLib's per-angle lerp between two keys would turn the blade off
its path, and first_ascendant.validate checks the written file as GeckoLib plays it (``file_check``). GeckoLib's blends
between clips turn each Euler angle on its own: the postures' sword triples are chosen so that every such blend clears
(``blend_check``, ``scene_blend_check``).

**A posture per realm.** Four realm phases (decision E4c; his stage index 0 to 3): Elements stands at rest, Ender holds
the blade in a forward guard, Stars carries it high with the chest lifted, Void sinks low and wide with the blade out
(``POSE``, ``posed``). Every loop starts on its realm's pose, every realm change ends on the new one, and the realm-only
attacks fade it out and back in (``stage_base``, the contract's ``ends``). The pelvis, the lean and the knees go through
animkit.rig.BodyLegs (his legs hang from "body"): the feet stay planted unless a key moves them. His head looks
(GeckoLib's head turn) in every clip but the scenes and the stagger, so the neck carries the head's motion.

Imported by first_ascendant.py (``clips()``); run that script, not this one.
"""
import math

import numpy as np
from scipy.spatial.transform import Rotation, Slerp

import geo_preview as gp
from animkit import attacks
from animkit import euler
from animkit import rig as rk
from animkit import timings
from animkit.clip import Clip, Track, ease
from animkit.rig import tk
from first_ascendant import GRIP, REALMS, REST

NAME = "first_ascendant"
TAU = 2 * math.pi
# The bones his clips spin on purpose, which animkit.euler.check spares (bosslib.spins_of): none.
SPINS = ()
TIMINGS = timings.load(NAME)
SIDES = ((-1, "right"), (1, "left"))
_RIG = {}

# anim_check's bone groups (python tools/art/animkit/check.py first_ascendant): the sword is a group of its own.
CHECK = {
    "groups": {
        "trunk": ("body", "torso", "neck", "head", "plate_chest", "plate_back"),
        "r_arm": ("right_arm", "right_forearm", "right_hand"),
        "l_arm": ("left_arm", "left_forearm", "left_hand"),
        "r_leg": ("right_leg", "right_shin", "right_foot"),
        "l_leg": ("left_leg", "left_shin", "left_foot"),
        "sword": ("sword",),
    },
    "pairs": [("r_arm", "trunk"), ("l_arm", "trunk"), ("r_leg", "l_leg"), ("sword", "trunk"), ("sword", "r_leg"),
              ("sword", "l_leg"), ("sword", "l_arm")],
    "feet": {"right": "right_foot", "left": "left_foot"},
}


def rig():
    if "rig" not in _RIG:
        from first_ascendant import build_model
        _RIG["rig"] = rk.Rig(build_model(), gp)
        _RIG["legs"] = rk.BodyLegs(_RIG["rig"])
    return _RIG["rig"]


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


def unit(*v):
    v = np.asarray(v[0] if len(v) == 1 else v, float)
    return v / np.linalg.norm(v)


Z = (0, 0, 0)

# The realm postures (stage index 0 to 3). hip, body: the pelvis's offset and lean (through the legs); torso, neck, arm,
# fore (the sword arm; the left one mirrored, at half), sword: rotations on top of the rest; knee: the knees out. Over his
# rest grip (the blade low, sloping back past his right foot): Ender's fist before his belly, the blade pointing forward
# and up at his foe; Stars' fist high by his right shoulder, the blade standing up behind it; Void's fist out to his right,
# the blade pointing out, level and a little forward. GeckoLib blends from one posture to another by turning each Euler
# angle on its own (``POSTURE_BLENDS``: rest and each realm's, a realm's and the next one's), so each sword turn is the one
# of its rotation's Euler triples whose blends all keep the blade above the floor and out of his body (``blend_check``):
# Stars' and Void's on the other branch and a turn round of their plain triples (the same rotations), Ender's blade rolled
# 35 degrees about its own length, its flats turned from his sides toward his front, where no triple cleared both its
# blends and its realm change.
POSE = {
    0: dict(hip=(0, 0, 0), body=(0, 0, 0), torso=(0, 0, 0), neck=(0, 0, 0), arm=(0, 0, 0), fore=(0, 0, 0), sword=(0, 0, 0),
            knee=0.0),
    1: dict(hip=(0, -0.8, 0), body=(2, 0, 0), torso=(3, 0, 0), neck=(-3, 0, 0), arm=(-1, -2, -26), fore=(-50, 0, 0),
            sword=(-96.4, -334.2, -101.4), knee=2.0),
    2: dict(hip=(0, -0.4, 0), body=(-1, 0, 0), torso=(-3, 0, 0), neck=(2, 0, 0), arm=(-32, 2, -31), fore=(-118, 0, 0),
            sword=(-84.0, -338.0, -80.0), knee=1.0),
    3: dict(hip=(0, -1.8, 0.3), body=(4, 0, 0), torso=(6, 0, 0), neck=(-6, 0, 0), arm=(28, 0, 29), fore=(-62, 0, 0),
            sword=(-32.0, -346.0, -17.0), knee=5.0),
}


def posed(c, p, w=None):
    """Realm ``p``'s posture on clip c, weighted by w(t) (authored seconds; None: in full): the upper body and the sword
    here, the pelvis, the lean and the knees through ``legs`` (which reads ``c.poses``)."""
    w = w or (lambda t: 1.0)
    c.__dict__.setdefault("poses", []).append((p, w))
    b = POSE[p]
    c.f("torso", "rotation", lambda t, v=np.asarray(b["torso"], float): v * w(t))
    c.f("neck", "rotation", lambda t, v=np.asarray(b["neck"], float): v * w(t))
    c.f("sword", "rotation", lambda t, v=np.asarray(b["sword"], float): v * w(t))
    for s, nm in SIDES:
        k = 1.0 if s < 0 else 0.5
        c.f(f"{nm}_arm", "rotation", lambda t, v=np.asarray(M(b["arm"], s), float) * k: v * w(t))
        c.f(f"{nm}_forearm", "rotation", lambda t, v=np.asarray(b["fore"], float) * k: v * w(t))


def pose_part(c, key, t, side=-1):
    """What the clip's realm postures add to one of POSE's parts at authored time t (the left arm's mirrored, at half)."""
    tot = np.zeros(3)
    for p, w in getattr(c, "poses", []):
        v = np.asarray(POSE[p][key], float)
        if key in ("arm", "fore") and side > 0:
            v = np.asarray(M(v, 1), float) * 0.5
        tot = tot + v * w(t)
    return tot


def stage_base(c):
    """A realm-only attack's posture, weighted by its stage weight (animkit.attacks)."""
    posed(c, c.stage, c.stage_w)


def legs(c, hip=None, body_rot=None, feet=None, knee_out=None, planted=None):
    """The legs' IK (BodyLegs) with the clip's realm postures (``posed``) added to the pelvis, the lean and the knees."""
    rig()
    zero = lambda t: (0.0, 0.0, 0.0)
    hip0, body0, knee0 = hip or zero, body_rot or zero, knee_out or (lambda t: 0.0)
    poses = lambda: getattr(c, "poses", [])

    def add(t, key):
        return sum((np.asarray(POSE[p][key], float) * w(t) for p, w in poses()), np.zeros(3))
    return _RIG["legs"].apply(c, lambda t: np.asarray(hip0(t), float) + add(t, "hip"),
                              lambda t: np.asarray(body0(t), float) + add(t, "body"), feet,
                              lambda t: knee0(t) + sum(POSE[p]["knee"] * w(t) for p, w in poses()),
                              continuous=True, planted=planted)


def rots(c, keys):
    """Plain rotation keys: {bone: tick keys}."""
    for bone, ks in keys.items():
        c.rot(bone, K(*ks))


# ------------------------------------------------------------------------------------------------ the fists (IK)

# Where each fist holds: the right one's grip (the sword's pivot), the left one's fist centre (its bind space).
FIST = {"right": np.array(GRIP, float), "left": np.array([-GRIP[0], GRIP[1] - 1.0, GRIP[2]], float)}
# The left fist on the hilt for a two-handed blow: on the grip above the right fist, in the sword's bind space.
HILT = np.array([GRIP[0], GRIP[1] + 2.4, GRIP[2]], float)


# The IK's pull toward its guess (per angle: arm x, y, z, forearm x; the arm's twist held hardest) and its bounds (keys on
# top of the rest: the forearm straightens to 2 degrees short of its bind pose, from its rest bend of 24).
IK_REG = (0.0001, 0.002, 0.0001, 0.00005)
IK_BOUNDS = ((-230, -70, -130, -150), (90, 70, 130, 22))


class At:
    """A fist placed by IK at a key: its grip (``FIST``) at ``target`` (model space), the arm and forearm solved from
    ``guess`` (arm x, y, z, forearm x: keys on top of the rest), every other bone as the clip has it at that tick."""

    def __init__(self, target, guess):
        self.target, self.guess = np.asarray(target, float), tuple(float(x) for x in guess)


def reach(c, t, side, target, guess):
    """animkit.rig.reach for a fist (``FIST``) with this model's pull and bounds."""
    return rk.reach(rig(), c, t, f"{side}_arm", f"{side}_forearm", FIST[side], target, guess, reg=IK_REG, bounds=IK_BOUNDS)


def arm(c, side, keys):
    """The arm's and the forearm's rotation keys from ``keys`` [(tick, value[, ease])]: a value is (arm, forearm) rotations
    (on top of the rest) or an ``At``, solved at its tick (write the trunk's and the legs' channels first). Whatever the
    realm postures add to the arm at that tick is left to them."""
    s = -1 if side == "right" else 1
    arm_k, fore_k = [], []
    for k in keys:
        tick, val, rest = k[0], k[1], tuple(k[2:])
        t = tk(tick)
        if isinstance(val, At):
            r = reach(c, t, side, val.target, val.guess)
            assert r.err < 0.6, f"{c.name} t{tick}: the {side} fist misses its place by {r.err:.2f}"
            a, f = r.arm - pose_part(c, "arm", t, s), r.fore - pose_part(c, "fore", t, s)
        else:
            a, f = np.asarray(val[0], float), np.asarray(val[1], float)
        arm_k.append((t, tuple(a)) + rest)
        fore_k.append((t, tuple(f)) + rest)
    c.rot(f"{side}_arm", arm_k)
    c.rot(f"{side}_forearm", fore_k)
    return arm_k, fore_k


def _chain(bone):
    """A bone and its ancestors."""
    out, b = [], bone
    bones = rig().bones
    while b in bones:
        out.append(b)
        b = bones[b].get("parent")
    return set(out)


_SKIP = {}


def frame(c, t, bone, skip_self=True):
    """A bone's world matrix at authored time t, from its ancestors' channels only (its own too unless ``skip_self``)."""
    if bone not in _SKIP:
        _SKIP[bone] = set(rig().bones) - _chain(bone)
    skip = _SKIP[bone] | ({bone} if skip_self else set())
    return rig().matrices(rk.clip_pose(c, t, skip=skip))[bone]


def hilt(c, keys, on, guess, fade=2):
    """The left arm: its own keys (``arm``'s values, no At), and from tick ``on[0]`` to ``on[1]`` its fist on the hilt
    (``HILT``), solved every sample by IK from ``guess`` and blended in and out over ``fade`` ticks. Write the right arm
    and the blade first."""
    ka = Track([(tk(k[0]), k[1][0]) + tuple(k[2:]) for k in keys])
    kf = Track([(tk(k[0]), k[1][1]) + tuple(k[2:]) for k in keys])
    t0, t1 = on
    cache = {}

    def weight(t):
        k = t / 0.05
        if k <= t0 - fade or k >= t1 + fade:
            return 0.0
        if k < t0:
            return ease("io", (k - (t0 - fade)) / fade)
        if k > t1:
            return 1 - ease("io", (k - t1) / fade)
        return 1.0

    def solved(t):
        key = round(t, 6)
        if key not in cache:
            w = weight(t)
            a, f = np.asarray(ka(t), float), np.asarray(kf(t), float)
            if w > 0:
                m = frame(c, t, "sword", skip_self=False)
                target = (m @ np.r_[HILT, 1.0])[:3]
                r = reach(c, t, "left", target, guess)
                assert r.err * w < 0.6, f"{c.name} t{t / 0.05:g}: the left fist misses the hilt by {r.err:.2f}"
                a = a + (r.arm - pose_part(c, "arm", t, 1) - a) * w
                f = f + (r.fore - pose_part(c, "fore", t, 1) - f) * w
            cache[key] = (a, f)
        return cache[key]
    c.f("left_arm", "rotation", lambda t: solved(t)[0])
    c.f("left_forearm", "rotation", lambda t: solved(t)[1])


# ------------------------------------------------------------------------------------------------ the blade

SWORD_REST = np.asarray(REST["sword"], float)
# The sword's own axes (its bind space): the blade runs to -y, its flats face +-z (its edges +-x).
BLADE, FLAT = np.array([0.0, -1.0, 0.0]), np.array([0.0, 0.0, 1.0])
# From the grip (the sword's pivot) to the point (model units).
BLADE_LEN = 35.0
BASE = "base"


class Aim:
    """The blade at a key, in model space (+x his left, +y up, -z his front): its direction from guard to point, and the
    side its flats face (``flat``; None: as near the key before as the direction allows)."""

    def __init__(self, d, flat=None):
        self.d = unit(d)
        self.flat = None if flat is None else unit(flat)


class Plane:
    """A cut's plane in model space: blade angle 0 along ``f``, 90 along ``s``. Its normal faces the flats, so every Aim
    in it cuts edge first; ``fist`` places a fist on an arc of it round a centre."""

    def __init__(self, f, s):
        self.f = unit(f)
        s = np.asarray(s, float)
        self.s = unit(s - np.dot(s, self.f) * self.f)
        self.n = np.cross(self.f, self.s)

    def d(self, ang):
        a = math.radians(ang)
        return math.cos(a) * self.f + math.sin(a) * self.s

    def aim(self, ang):
        return Aim(self.d(ang), self.n)

    def fist(self, centre, r, ang, guess):
        return At(np.asarray(centre, float) + r * self.d(ang), guess)


def _R(e):
    return np.asarray(gp.rot_b(e), float)


def _angle(A, B):
    return math.degrees(math.acos(max(-1.0, min(1.0, (np.trace(A.T @ B) - 1) / 2))))


def _frames(aim, prev):
    """The frames (model space) that point the blade along aim.d: with its flats as aim.flat, one per face; with none,
    the one turned the least from ``prev``."""
    if aim.flat is None:
        cur = prev @ BLADE
        axis = np.cross(cur, aim.d)
        sn, cs = np.linalg.norm(axis), float(np.dot(cur, aim.d))
        if sn < 1e-9:
            return [prev if cs > 0 else Rotation.from_rotvec(np.pi * unit(np.cross(cur, [1, 0, 0]))).as_matrix() @ prev]
        return [Rotation.from_rotvec(axis / sn * math.atan2(sn, cs)).as_matrix() @ prev]
    out = []
    for sgn in (1, -1):
        y = -aim.d
        z = unit(aim.flat * sgn - np.dot(aim.flat * sgn, y) * y)
        out.append(np.column_stack([np.cross(y, z), y, z]))
    return out


def _hand(c, t):
    """The right fist's world rotation at authored time t."""
    return frame(c, t, "right_hand", skip_self=False)[:3, :3]


def blade(c, keys):
    """The sword's turn in the fist from ``keys`` [(tick, value[, ease])]: a value is ``BASE`` (the rest grip, with what
    the realm posture adds then), an ``Aim`` (the blade's direction and flats in model space) or a key triple (on top of
    the rest). Between two keys the blade turns the short way in model space, eased as the later key says, and the
    sword's turn in the fist follows from the fist's frame at each tick: two Aims with the same flats sweep the blade in
    one plane, edge first, however the arm gets there. Each Aim's flats face whichever way turns the blade the least over
    the whole clip (a double-edged blade: either face). Keys more than 150 degrees apart need one between them."""
    ks = [(tk(k[0]), k[1], k[2] if len(k) > 2 else "io") for k in keys]
    world, local = [], []

    def other(t):
        return pose_part(c, "sword", t)

    def solve():
        # (cost, frames so far): the cheapest to each frame a key may take; a turn costs its square, so no face flips
        paths = [(0.0, [])]
        step = lambda cost, fr, W: (cost + (_angle(fr[-1], W) ** 2 if fr else 0.0), fr + [W])
        for t, val, _ in ks:
            if isinstance(val, Aim) and val.flat is not None:
                paths = [min((step(cost, fr, W) for cost, fr in paths), key=lambda p: p[0]) for W in _frames(val, None)]
            elif isinstance(val, Aim):
                paths = [step(cost, fr, _frames(val, fr[-1] if fr else _hand(c, t) @ _R(SWORD_REST))[0]) for cost, fr in paths]
            else:
                assert not isinstance(val, str) or val == BASE, val
                W = _hand(c, t) @ _R(SWORD_REST + (other(t) if isinstance(val, str) else np.asarray(val, float)))
                paths = [min((step(cost, fr, W) for cost, fr in paths), key=lambda p: p[0])]
        frames = min(paths, key=lambda p: p[0])[1]
        prev_tot = SWORD_REST
        for i, ((t, val, _), W) in enumerate(zip(ks, frames)):
            if i:
                turn = _angle(frames[i - 1], W)
                assert turn <= 150, f"{c.name} t{t / 0.05:g}: the blade turns {turn:.0f} degrees from the key before: add a key"
            if isinstance(val, Aim):
                tot = euler.nearest(prev_tot, gp.euler_from_matrix(_hand(c, t).T @ W))
            else:
                tot = SWORD_REST + (other(t) if isinstance(val, str) else np.asarray(val, float))
            world.append(W)
            local.append(np.asarray(tot, float))
            prev_tot = tot

    cache = {}

    def solved(t):
        """The sword's turn over its rest at t (with the realm posture's share in it), on the keys' own triples there."""
        if not world:
            solve()
        key = round(t, 6)
        if key in cache:
            return cache[key]
        times = [k[0] for k in ks]
        if t <= times[0]:
            tot = local[0]
        elif t >= times[-1]:
            tot = local[-1]
        else:
            i = max(j for j in range(len(times)) if times[j] <= t)
            u = ease(ks[i + 1][2], (t - times[i]) / (times[i + 1] - times[i]))
            W = Slerp([0, 1], Rotation.from_matrix([world[i], world[i + 1]]))([u]).as_matrix()[0]
            a, b = local[i], local[i + 1]
            tot = euler.nearest(a + (b - a) * u, gp.euler_from_matrix(_hand(c, t).T @ W))
        cache[key] = np.asarray(tot, float) - SWORD_REST
        return cache[key]
    # Made continuous (animkit.euler: no triple flips between samples, settled onto the keys' own triples at the clip's
    # ends by finish), the realm posture's share taken out again: posed adds it.
    g = euler.Continuous(solved, SWORD_REST)
    c.f("sword", "rotation", lambda t: np.asarray(g(t), float) - other(t))
    c.__dict__.setdefault("_euler_tracks", []).append(("sword", g))


# ------------------------------------------------------------------------------------------------ the checks

# How far any corner of the sword's boxes may go below the floor (model pixels): not at all.
FLOOR = 0.0
# How deep the blade may sink into his trunk, head or legs (model pixels, oriented-box depth): the guard brushing a plate.
BODY_TOL = 0.8
_SWORD = {}


def _sword_corners():
    if not _SWORD:
        geo = rig().geo
        b = next(x for x in geo["bones"] if x["name"] == "sword")
        pts = []
        for cube in b["cubes"]:
            o, s = np.asarray(cube["origin"], float), np.asarray(cube["size"], float)
            inf = float(cube.get("inflate", 0))
            cm = gp.cube_matrix(np.eye(4), cube)
            for dx in (0, 1):
                for dy in (0, 1):
                    for dz in (0, 1):
                        p = o - inf + (s + 2 * inf) * np.array([dx, dy, dz])
                        pts.append((cm @ np.r_[p, 1.0])[:3])
        _SWORD["corners"] = np.array(pts)
    return _SWORD["corners"]


def blade_low(c, t):
    """The lowest corner of the sword's boxes at authored time t (model y)."""
    m = rig().matrices(rk.clip_pose(c, t))["sword"]
    return float((_sword_corners() @ m[:3, :3].T + m[:3, 3])[:, 1].min())


def blade_check(c, step=0.5):
    """Refuses a clip whose blade goes below the floor at any sample (every ``step`` ticks of its authored length)."""
    end = euler.authored_end(c) / 0.05
    n = int(math.ceil(end / step))
    worst = min((blade_low(c, tk(min(i * step, end))), i * step) for i in range(n + 1))
    if STRICT:
        assert worst[0] >= FLOOR - 1e-6, f"{c.name}: the blade goes {-worst[0]:.2f} into the floor at tick {worst[1]:g}"
    c.blade_low = worst
    return worst


# What the blade must keep out of: his trunk, head and crown, his plates (the pauldrons and tassets too) and his legs. The
# left fist may take the hilt (``hilt``). The cape and the tabard are planes without thickness, which the oriented-box
# depth cannot measure: they are not checked.
BODY = ("body", "torso", "neck", "head", "crown", "plate_chest", "plate_back", "right_pauldron", "left_pauldron",
        "right_tasset", "left_tasset", "right_leg", "right_shin", "right_foot", "left_leg", "left_shin", "left_foot")


def body_check(c, step=0.5):
    """Refuses a clip whose blade sinks deeper than ``BODY_TOL`` into his trunk, head or legs at any sample (every
    ``step`` ticks; oriented-box depth, animkit.check)."""
    from animkit import check as ck
    geo, end = rig().geo, euler.authored_end(c) / 0.05
    worst = (-math.inf, 0.0)
    for i in range(int(math.ceil(end / step)) + 1):
        tick = min(i * step, end)
        pose = rk.clip_pose(c, tk(tick))
        d = ck.depth(*ck.obbs(gp, geo, pose, ("sword",))[:3], *ck.obbs(gp, geo, pose, BODY)[:3])
        worst = max(worst, (float(d.max()), tick))
    if STRICT:
        assert worst[0] <= BODY_TOL, f"{c.name}: the blade goes {worst[0]:.2f} into his body at tick {worst[1]:g}"
    c.body_depth = worst
    return worst


def _blend_check(label, a, b, steps=20):
    """GeckoLib's blend between two poses ({bone: {channel: vec}}): each Euler angle and offset lerped on its own, a
    channel one pose lacks at rest. Refuses a blend that takes the blade below the floor or into his body at any of
    ``steps`` points along it."""
    from animkit import check as ck
    geo = rig().geo
    keys = {(bn, ch) for pose in (a, b) for bn, chans in pose.items() for ch in chans}
    for i in range(steps + 1):
        w = i / steps
        pose = {}
        for bn, ch in keys:
            base = np.ones(3) if ch == "scale" else np.zeros(3)
            va = np.asarray(a.get(bn, {}).get(ch, base), float)
            vb = np.asarray(b.get(bn, {}).get(ch, base), float)
            pose.setdefault(bn, {})[ch] = va + (vb - va) * w
        m = rig().matrices(pose)["sword"]
        low = float((_sword_corners() @ m[:3, :3].T + m[:3, 3])[:, 1].min())
        deep = float(ck.depth(*ck.obbs(gp, geo, pose, ("sword",))[:3], *ck.obbs(gp, geo, pose, BODY)[:3]).max())
        assert not STRICT or (low >= FLOOR - 1e-6 and deep <= BODY_TOL), (
            f"{label}: the blend takes the blade {low:.2f} over the floor, {deep:.2f} into his body, at {i}/{steps} of the "
            f"way")


def posture(p):
    """Realm ``p``'s posture as a pose (the first frame of its loops)."""
    c = Clip(f"POSE[{p}]", 0.05)
    posed(c, p)
    legs(c)
    return rk.clip_pose(c, 0.0)


# The postures GeckoLib blends between, one Euler angle at a time: rest (the Elements posture) and each realm's (a base-kit
# attack, the stagger and the death start and end at rest), and each realm's and the next one's (at tier III his loops
# carry his realm's posture while the next realm's moves, which he borrows, start and end on theirs).
POSTURE_BLENDS = ((0, 1), (0, 2), (0, 3), (1, 2), (2, 3))


def blend_check(steps=20):
    """Refuses a POSE whose blends (``POSTURE_BLENDS``, both ways alike) take the blade below the floor or into his body:
    the triple of each sword turn decides the path, so each is the one of its rotation's Euler triples that clears them
    all."""
    for p, q in POSTURE_BLENDS:
        _blend_check(f"POSE[{p}] to POSE[{q}]", posture(p), posture(q), steps)


def scene_blend_check(intro):
    """The scenes' own seams GeckoLib blends across: the intro from the bind pose (he appears in it) to its first frame,
    and, for the veterans, cut at their intro's end (the timings' veteran intro, shown up to "main"'s blend late) into
    the idle. The realm changes start and end on their postures, the death and the stagger at rest (POSTURE_BLENDS)."""
    _blend_check("the bind pose to the intro", {}, rk.clip_pose(intro, 0.0))
    cut = TIMINGS.scene("intro", "veteran")
    for k in range(cut - TIMINGS.lead_scene - 2, cut + 1):
        _blend_check(f"the intro at {k} to the idle (the veterans' cut)", rk.clip_pose(intro, tk(k)), posture(0))


def file_check(anims, per_tick=4):
    """The clips as GeckoLib plays them: every clip of the written file (``anims``: name -> baked animation, lead and
    finer samples in it) sampled ``per_tick`` times a clip tick, each Euler angle lerped between its keys as GeckoLib does
    (geo_preview.sample_anim). Refuses a clip whose blade goes below the floor or deeper than ``BODY_TOL`` into his body
    anywhere; returns {name: (lowest, its clip tick, deepest, its clip tick)}."""
    from animkit import check as ck
    geo, out, bad = rig().geo, {}, []
    for name, anim in anims.items():
        L = float(anim["animation_length"])
        n = int(round(L * 20 * per_tick))
        low, deep = (math.inf, 0.0), (-math.inf, 0.0)
        for i in range(n + 1):
            t = L * i / n
            pose = gp.sample_anim(anim, t)
            m = gp.bone_matrices(geo, pose)["sword"]
            low = min(low, (float((_sword_corners() @ m[:3, :3].T + m[:3, 3])[:, 1].min()), t * 20))
            d = ck.depth(*ck.obbs(gp, geo, pose, ("sword",))[:3], *ck.obbs(gp, geo, pose, BODY)[:3])
            deep = max(deep, (float(d.max()), t * 20))
        out[name] = (low[0], low[1], deep[0], deep[1])
        if low[0] < FLOOR - 1e-6 or deep[0] > BODY_TOL:
            bad.append(f"{name}: lowest {low[0]:.2f} (clip tick {low[1]:g}), {deep[0]:.2f} into his body (clip tick {deep[1]:g})")
    assert not STRICT or not bad, "as GeckoLib plays the file, the blade goes into the floor or his body: " + "; ".join(bad)
    return out


# Whether the checks refuse a clip (a preview tool turns them off to see what it shows).
STRICT = True


# The sword's chain, root first: what GeckoLib lerps per Euler angle between two keys to place the blade
# (animkit.euler.sample_finer).
SWORD_CHAIN = ["body", "torso", "right_arm", "right_forearm", "right_hand", "sword"]


def finish(c, ends="both"):
    """Last in every clip: the solved leg rotations and the sword's turn settle onto the triples the clip's neighbours start
    from (animkit.euler: "both", "end" for the intro, "start" for the held death); the bake samples finer wherever
    GeckoLib's per-angle lerp between two keys would turn the blade off its path (a cut turns it up to 85 degrees in a
    tick), and the blade is checked against the floor and his body. first_ascendant.validate checks the file as baked."""
    euler.settle(c, ends)
    euler.sample_finer(c, SWORD_CHAIN, {b: REST.get(b, (0.0, 0.0, 0.0)) for b in SWORD_CHAIN})
    blade_check(c)
    body_check(c)
    return c


# The timing contract of every attack clip lives in animkit.attacks.
ATTACKS = attacks.Attacks(TIMINGS, stage_base=lambda c: stage_base(c))
attack_clip = ATTACKS.clip
RETIMES = ATTACKS.retimes


# ------------------------------------------------------------------------------------------------ the base kit

R0 = (Z, Z)   # an arm at rest (arm, forearm)
# The way back to the rest grip, a few ticks before a base-kit clip ends: the fist lowered by his right hip, the blade
# swung out level past his right side (turned straight from a cut to the rest grip, it would sweep down through the floor).
HOME_FIST = At((-12, 24, -6), (-40, 0, 25, -20))
HOME_BLADE = Aim((-0.88, -0.25, 0.4))


def anim_crown_combo():
    """Three strikes of the crown combo, at its impacts 14, 24 and 34 (FirstAscendant.STRIKE_EVERY 10), a step forward
    each: a forehand cut from high on his right down across to his left, a backhand rising from there up to his right,
    then straight down from overhead; the torso turns into each. Each cut accelerates into its impact (released two
    ticks before it) and follows through."""
    c = attack_clip("crown_combo", 14, 22, 12)
    ATTACKS.beat(c.name, "strikes", (14, 24, 34))
    rots(c, {
        "torso": [(0, Z), (10, (-4, 22, 0)), (12, (0, 8, 0), "in"), (14, (8, -14, 0), "lin"), (16, (9, -20, 0), "out"),
                  (20, (10, -24, 0)), (22, (6, -10, 0), "in"), (24, (-2, 12, 0), "lin"), (26, (-4, 18, 0), "out"),
                  (30, (-8, 4, 0)), (32, (-2, 0, 0), "in"), (34, (12, 0, 0), "lin"), (37, (14, 0, 0), "out"),
                  (40, (14, 0, 0)), (48, Z)],
        "neck": [(0, Z), (10, (2, -10, 0)), (14, (-6, 6, 0)), (16, (-6, 10, 0)), (20, (-6, 12, 0)), (24, (0, -6, 0)),
                 (26, (2, -9, 0)), (30, (4, -2, 0)), (34, (-10, 0, 0)), (40, (-10, 0, 0)), (48, Z)],
    })
    legs(c, hip=T((0, Z), (10, (0, -0.4, 0.3)), (14, (0, -1.0, -0.5), "in"), (16, (0, -1.1, -0.6), "out"),
                  (20, (0, -1.4, -0.6)), (24, (0, -0.6, -0.9), "in"), (26, (0, -0.5, -1.0), "out"),
                  (30, (0, -0.5, -0.9)), (34, (0, -1.6, -1.3), "in"), (37, (0, -1.7, -1.4), "out"),
                  (40, (0, -1.7, -1.4)), (48, Z)))
    fore = Plane((0, 0, -1), (0.7, -0.7, 0))     # high on his right down across to his left
    rise = Plane((0, 0, -1), (-0.7, 0.7, 0))     # low on his left up to his right
    over = Plane((0, 0, -1), (0, -1, 0))         # straight down before him
    fc, rc, oc = (-3, 31, -2), (-3, 30, -2), (-6, 32, -2)
    fc_up = (-3, 31, -4)   # the first wind-up's arc, forward of the sword arm's pauldron
    arm(c, "right", [(0, R0),
                     (10, fore.fist(fc_up, 10, -120, (-150, 0, 10, -110))),
                     (12, fore.fist(fc, 10, -40, (-120, 0, 10, -40)), "in"),
                     (14, fore.fist(fc, 12.5, 30, (-70, 0, -40, 0)), "lin"),
                     (16, fore.fist(fc, 12.5, 50, (-55, 0, -45, 0)), "out"),
                     (20, rise.fist(rc, 12.5, -58, (-50, 0, -45, 0))),
                     (22, rise.fist(rc, 10, -5, (-80, 0, -10, 0)), "in"),
                     (24, rise.fist(rc, 10, 45, (-120, 0, 15, -10)), "lin"),
                     (26, rise.fist(rc, 10, 68, (-135, 0, 20, -20)), "out"),
                     (30, over.fist(oc, 12, -100, (-170, 0, 0, -60))),
                     (32, over.fist(oc, 12, -40, (-130, 0, 0, -20)), "in"),
                     (34, over.fist(oc, 13, 30, (-70, 0, 0, 0)), "lin"),
                     (37, over.fist(oc, 13, 35, (-65, 0, 0, 0)), "out"),
                     (40, over.fist(oc, 13, 35, (-65, 0, 0, 0))),
                     (42, At((-10, 28, -11), (-60, 0, 20, -10))),
                     (45, HOME_FIST),
                     (48, R0)])
    blade(c, [(0, BASE), (10, fore.aim(-125)), (12, fore.aim(-40), "in"), (14, fore.aim(30), "lin"),
              (16, fore.aim(52), "out"), (20, rise.aim(-58)), (22, rise.aim(-5), "in"), (24, rise.aim(45), "lin"),
              (26, rise.aim(72), "out"), (30, over.aim(-125)), (32, over.aim(-50), "in"), (34, over.aim(22), "lin"),
              (37, over.aim(32), "out"), (40, over.aim(32)), (42, Aim((-0.55, 0.0, -0.84))),
              (45, HOME_BLADE), (48, BASE)])
    arm(c, "left", [(0, R0), (10, ((-25, 0, -8), (-25, 0, 0))), (14, ((20, 0, -14), (-30, 0, 0)), "lin"),
                    (20, ((24, 0, -16), (-30, 0, 0))), (24, ((-15, 0, -10), (-25, 0, 0)), "lin"),
                    (30, ((-10, 0, -10), (-20, 0, 0))), (34, ((15, 0, -12), (-35, 0, 0)), "lin"), (40, ((15, 0, -12), (-35, 0, 0))),
                    (48, R0)])
    return finish(c)


def anim_ascendant_lunge():
    """He draws back low, the fist by his right hip and the blade levelled at his foe, then drives the point through on
    the impact (16) as he dashes, the arm thrown out straight; held through the dash (to 22), then recovered."""
    c = attack_clip("ascendant_lunge", 16, 6, 14)
    rots(c, {
        "torso": [(0, Z), (12, (6, 24, 0)), (14, (8, 10, 0), "in"), (16, (12, -14, 0), "lin"), (22, (12, -14, 0)),
                  (28, (4, -4, 0)), (36, Z)],
        "neck": [(0, Z), (12, (-4, -16, 0)), (16, (-10, 10, 0)), (22, (-10, 10, 0)), (36, Z)],
    })
    legs(c, hip=T((0, Z), (12, (0, -2.0, 1.2)), (14, (0, -1.8, 0.2), "in"), (16, (0, -1.6, -1.6), "lin"),
                  (22, (0, -1.6, -1.6)), (36, Z)),
         body_rot=T((0, Z), (12, (6, 0, 0)), (16, (12, 0, 0), "lin"), (22, (12, 0, 0)), (36, Z)))
    level, thrust = Aim((0.03, 0.04, -1), (1, 0, 0)), Aim((0, 0, -1), (1, 0, 0))   # edges up and down: the guard upright
    arm(c, "right", [(0, R0), (6, At((-11, 23, -4), (-30, 0, 15, -40))), (12, At((-8.5, 23, 3), (-20, 0, 20, -100))),
                     (14, At((-7, 24.5, -6), (-50, 0, 10, -60)), "in"), (16, At((-3, 27, -16), (-80, 0, -5, 0)), "lin"),
                     (22, At((-3, 27, -16), (-80, 0, -5, 0))), (28, At((-11, 26, -10), (-50, 0, 20, -20))), (32, HOME_FIST),
                     (36, R0)])
    blade(c, [(0, BASE), (6, Aim((-0.95, -0.15, -0.25))), (12, level), (14, level, "in"), (16, thrust, "lin"),
              (22, thrust), (28, Aim((-0.6, -0.1, -0.8))), (32, HOME_BLADE), (36, BASE)])
    arm(c, "left", [(0, R0), (12, ((-60, 0, -12), (-20, 0, 0))), (16, ((30, 0, -16), (-30, 0, 0)), "lin"),
                    (22, ((30, 0, -16), (-30, 0, 0))), (36, R0)])
    return finish(c)


def anim_verdict():
    """The leap and the slam: both hands take the hilt overhead as he crouches (to 10), he rises with the blade cocked
    behind him (17), and it comes down before him on the impact (22), its point at the floor as the ring goes out."""
    c = attack_clip("verdict", 22, 4, 18)
    rots(c, {
        "torso": [(0, Z), (10, (-6, 0, 0)), (17, (-12, 0, 0)), (20, (0, 0, 0), "in"), (22, (22, 0, 0), "lin"),
                  (30, (22, 0, 0)), (44, Z)],
        "neck": [(0, Z), (10, (4, 0, 0)), (17, (8, 0, 0)), (22, (-14, 0, 0), "lin"), (30, (-14, 0, 0)), (44, Z)],
    })
    legs(c, hip=T((0, Z), (10, (0, -1.9, 0.4)), (17, (0, 1.4, 0)), (20, (0, -0.4, -0.4), "in"), (22, (0, -3.2, -1.0), "lin"),
                  (30, (0, -3.0, -1.0)), (44, Z)))
    over, oc = Plane((0, 0, -1), (0, -1, 0)), (-6.5, 31, -2)   # over his right side: the guard clears the crown
    arm(c, "right", [(0, R0), (5, At((-11.5, 30, -7.5), (-70, 0, 20, -60))), (10, over.fist(oc, 11, -100, (-170, 0, 0, -60))),
                     (17, over.fist(oc, 12, -108, (-175, 0, 0, -50))), (20, over.fist(oc, 11.4, -30, (-130, 0, 0, -10)), "in"),
                     (22, over.fist(oc, 13, 38, (-70, 0, 0, 0)), "lin"), (30, over.fist(oc, 13, 38, (-70, 0, 0, 0))),
                     (35, At((-10, 28, -11), (-60, 0, 20, -10))), (40, HOME_FIST), (44, R0)])
    blade(c, [(0, BASE), (5, Aim((-0.8, 0.25, 0.55))), (10, over.aim(-140)), (17, over.aim(-155)), (20, over.aim(-60), "in"),
              (22, over.aim(35), "lin"), (30, over.aim(35)), (35, Aim((-0.6, -0.05, -0.8))), (40, HOME_BLADE), (44, BASE)])
    hilt(c, [(0, R0), (8, ((-150, 0, -10), (-50, 0, 0))), (32, ((-60, 0, 10), (-20, 0, 0))), (44, R0)], (8, 32),
         (-120, 0, 30, -40))
    return finish(c)


def anim_riposte_stance():
    """The riposte: both hands on the hilt, the blade upright before him through the whole window (8 to 37), its flat
    and its burning fuller to his foes; then the counter's flick, a cut down to his right, on the window's end (37)."""
    c = attack_clip("riposte_stance", 8, 30, 12)
    ATTACKS.beat(c.name, "counter", (37,))
    rots(c, {
        "torso": [(0, Z), (8, (0, -10, 0)), (35, (0, -12, 0)), (37, (8, 16, 0), "lin"), (39, (10, 20, 0), "out"), (50, Z)],
        "neck": [(0, Z), (8, (-4, 10, 0)), (35, (-4, 10, 0)), (37, (-6, -8, 0), "lin"), (50, Z)],
    })
    legs(c, hip=T((0, Z), (8, (0, -1.5, 0.5)), (35, (0, -1.5, 0.5)), (37, (0, -1.8, -0.6), "lin"), (42, (0, -1.8, -0.6)),
                  (50, Z)))
    guard = Aim((-0.04, 0.96, -0.28), (0, 0, -1))
    flick = Plane((-0.04, 0.96, -0.28), (-0.62, -0.3, -0.72))
    arm(c, "right", [(0, R0), (8, At((-2.5, 28, -10), (-80, 0, -20, -80))), (35, At((-2.5, 28.5, -10), (-80, 0, -20, -80))),
                     (36, At((-4, 29.5, -11), (-90, 0, -10, -60)), "in"), (37, At((-8, 27, -15), (-80, 0, 10, -10)), "lin"),
                     (39, At((-9, 26, -14), (-75, 0, 15, -10)), "out"), (43, At((-11, 26, -9), (-50, 0, 20, -20))), (50, R0)])
    blade(c, [(0, BASE), (4, Aim((-0.6, 0.3, -0.75))), (8, guard), (35, guard), (36, flick.aim(30), "in"),
              (37, flick.aim(90), "lin"), (39, flick.aim(102), "out"), (43, Aim((-0.9, -0.1, -0.4))), (50, BASE)])
    hilt(c, [(0, R0), (6, ((-80, 0, 20), (-60, 0, 0))), (35, ((-80, 0, 20), (-60, 0, 0))), (37, ((20, 0, -20), (-30, 0, 0))),
             (42, ((20, 0, -20), (-30, 0, 0))), (50, R0)], (6, 35), (-80, 0, 30, -60))
    return finish(c)


# ------------------------------------------------------------------------------------------------ the realms' moves


def anim_elemental_cascade():
    """Elements (stage 1 only): the blade raised high in both hands (16), then driven down before him on the impact (20),
    its point planted at the floor and held there while the circles cascade outward (to 46); pulled up and back."""
    c = attack_clip("elemental_cascade", 20, 26, 12)
    rots(c, {
        "torso": [(0, Z), (16, (-10, 0, 0)), (18, (0, 0, 0), "in"), (20, (14, 0, 0), "lin"), (46, (12, 0, 0)), (50, (6, 0, 0)),
                  (58, Z)],
        "neck": [(0, Z), (16, (8, 0, 0)), (20, (-14, 0, 0), "lin"), (46, (-12, 0, 0)), (58, Z)],
    })
    legs(c, hip=T((0, Z), (16, (0, 0.6, 0)), (18, (0, 0, -0.2), "in"), (20, (0, -2.6, -0.8), "lin"), (46, (0, -2.4, -0.8)),
                  (58, Z)))
    over, oc = Plane((0, 0, -1), (0, -1, 0)), (-6.5, 31, -2)   # over his right side: the guard clears the crown
    arm(c, "right", [(0, R0), (8, At((-8, 32, -7), (-90, 0, 10, -60))), (16, over.fist(oc, 11, -95, (-170, 0, 0, -50))),
                     (18, over.fist(oc, 10, -50, (-140, 0, 0, -20)), "in"), (20, At((-2.5, 33.5, -12.5), (-100, 0, 0, -20)), "lin"),
                     (46, At((-2.5, 33, -12.5), (-100, 0, 0, -20))), (49, At((-4, 34, -12), (-110, 0, 0, -30))),
                     (52, At((-10, 28, -11), (-60, 0, 20, -10))), (55, HOME_FIST), (58, R0)])
    blade(c, [(0, BASE), (8, Aim((-0.6, 0.55, 0.55))), (16, over.aim(-100)), (18, over.aim(-10), "in"), (20, over.aim(63), "lin"),
              (46, over.aim(63)), (49, over.aim(40)), (52, Aim((-0.6, -0.05, -0.8))), (55, HOME_BLADE), (58, BASE)])
    hilt(c, [(0, R0), (10, ((-150, 0, -10), (-50, 0, 0))), (48, ((-90, 0, 20), (-30, 0, 0))), (58, R0)], (10, 48),
         (-110, 0, 30, -40))
    return finish(c)


def anim_elemental_wave():
    """Elements (stage 1 only): the blade drawn back level past his right side (14), then a wide sweep from his right to
    his left on the impact (18), the wave rolling out of it, followed through to his left."""
    c = attack_clip("elemental_wave", 18, 6, 14)
    rots(c, {
        "torso": [(0, Z), (14, (0, 32, 0)), (16, (2, 14, 0), "in"), (18, (6, -16, 0), "lin"), (21, (8, -30, 0), "out"),
                  (24, (8, -30, 0)), (38, Z)],
        "neck": [(0, Z), (14, (0, -18, 0)), (18, (-4, 10, 0), "lin"), (24, (-4, 16, 0)), (38, Z)],
    })
    legs(c, hip=T((0, Z), (14, (0, -1.4, 0.3)), (18, (0, -1.8, -0.6), "lin"), (24, (0, -1.8, -0.6)), (38, Z)),
         body_rot=T((0, Z), (14, (0, 10, 0)), (18, (0, -8, 0), "lin"), (24, (0, -10, 0)), (38, Z)))
    hz, hc = Plane((0, -0.1, -1), (1, 0, 0)), (0, 29, 0)
    hc_low = (0, 27, 0)    # the wind-up's arc, the pommel under the sword arm's pauldron
    arm(c, "right", [(0, R0), (7, At((-12, 26, -2), (-40, 0, 30, -40))), (14, hz.fist(hc_low, 12, -125, (-50, 30, 60, -40))),
                     (16, hz.fist(hc_low, 13, -85, (-80, 0, 30, -10)), "in"), (17, hz.fist(hc, 13.5, -38, (-85, 0, 10, 0)), "lin"),
                     (18, hz.fist(hc, 13, 10, (-85, 0, -20, 0)), "lin"),
                     (21, At((5, 25, -10.5), (-70, 0, -50, -10)), "out"), (24, At((5, 25, -10.5), (-70, 0, -50, -10))),
                     (30, At((-7, 27, -13), (-70, 0, 0, -10))), (34, HOME_FIST), (38, R0)])
    blade(c, [(0, BASE), (7, Aim((-0.9, 0.0, 0.45))), (14, hz.aim(-145)), (16, hz.aim(-95), "in"), (17, hz.aim(-40), "lin"),
              (18, hz.aim(15), "lin"),
              (21, hz.aim(62), "out"), (24, hz.aim(62)), (30, Aim((-0.5, -0.05, -0.86))), (34, HOME_BLADE), (38, BASE)])
    arm(c, "left", [(0, R0), (14, ((-30, 0, -20), (-30, 0, 0))), (18, ((25, 0, -25), (-20, 0, 0)), "lin"),
                    (24, ((25, 0, -25), (-20, 0, 0))), (38, R0)])
    return finish(c)


def anim_blink_chain():
    """Ender (stage 2 only): three blinks, each a dash-cut on its impact (24, 34, 44, EnderRealm.BLINK_EVERY 10),
    alternating sides: from a low draw past his right hip level across to his left, rising from there up to his right,
    then down from high on his right across to his left; from his forward guard and back to it."""
    c = attack_clip("blink_chain", 24, 22, 16, ends=(10, 50))
    ATTACKS.beat(c.name, "blinks", (24, 34, 44))
    rots(c, {
        "torso": [(0, Z), (10, (6, 24, 0)), (20, (10, 30, 0)), (22, (10, 12, 0), "in"), (24, (12, -22, 0), "lin"),
                  (26, (12, -26, 0), "out"), (31, (10, -26, 0)), (32, (6, -10, 0), "in"), (34, (-2, 12, 0), "lin"),
                  (36, (-4, 18, 0), "out"), (41, (-4, 22, 0)), (42, (0, 8, 0), "in"), (44, (8, -14, 0), "lin"),
                  (47, (9, -20, 0), "out"), (50, (9, -20, 0)), (62, Z)],
        "neck": [(0, Z), (10, (-6, -8, 0)), (20, (-8, -14, 0)), (24, (-10, 12, 0), "lin"), (31, (-6, 14, 0)),
                 (34, (0, -6, 0), "lin"), (41, (2, -10, 0)), (44, (-6, 6, 0), "lin"), (50, (-6, 10, 0)), (62, Z)],
    })
    legs(c, hip=T((0, Z), (10, (0, -1.0, 0.2)), (20, (0, -2.2, 0.6)), (22, (0, -2.2, 0.0), "in"), (24, (0, -2.4, -0.8), "lin"),
                  (31, (0, -2.0, -0.4)), (34, (0, -1.2, -0.8), "lin"), (41, (0, -0.8, -0.2)), (44, (0, -1.8, -1.0), "lin"),
                  (50, (0, -1.8, -1.0)), (62, Z)))
    hz, hc = Plane((0, -0.15, -1), (1, 0, 0)), (0, 28, 0)
    rise, rc = Plane((0, 0, -1), (-0.7, 0.7, 0)), (-3, 30, -2)
    fore, fc = Plane((0, 0, -1), (0.7, -0.7, 0)), (-3, 31, -2)
    arm(c, "right", [(0, R0), (5, At((-12, 26, -6), (-40, 0, 30, -40))), (10, At((-10.5, 24.5, 3.5), (20, 0, 25, -40))),
                     (20, At((-10, 23.5, 4.5), (25, 0, 25, -40))), (22, hz.fist((0, 26.5, 0), 13, -80, (-80, 0, 30, -10)), "in"),
                     (23, hz.fist(hc, 13.5, -32, (-85, 0, 10, 0)), "lin"), (24, hz.fist(hc, 13, 15, (-85, 0, -20, 0)), "lin"), (26, At((5, 25, -10.5), (-70, 0, -50, -10)), "out"),
                     (31, rise.fist(rc, 12.5, -58, (-50, 0, -45, 0))), (32, rise.fist(rc, 10, -5, (-80, 0, -10, 0)), "in"),
                     (34, rise.fist(rc, 10, 45, (-120, 0, 15, -10)), "lin"), (36, rise.fist(rc, 10, 68, (-135, 0, 20, -20)), "out"),
                     (41, fore.fist((-3, 31, -4), 10, -120, (-150, 0, 10, -110))), (42, fore.fist(fc, 10, -40, (-120, 0, 10, -40)), "in"),
                     (44, fore.fist(fc, 13.5, 30, (-70, 0, -40, 0)), "lin"), (47, fore.fist(fc, 13.5, 46, (-55, 0, -45, 0)), "out"),
                     (50, fore.fist(fc, 13.5, 46, (-55, 0, -45, 0))), (62, R0)])
    blade(c, [(0, BASE), (5, Aim((-0.95, 0.2, -0.2))), (10, hz.aim(-150)), (20, hz.aim(-155)), (22, hz.aim(-95), "in"),
              (23, hz.aim(-40), "lin"), (24, hz.aim(15), "lin"), (26, hz.aim(62), "out"), (31, rise.aim(-58)), (32, rise.aim(-5), "in"),
              (34, rise.aim(45), "lin"), (36, rise.aim(72), "out"), (41, fore.aim(-125)), (42, fore.aim(-40), "in"),
              (44, fore.aim(30), "lin"), (47, fore.aim(48), "out"), (50, fore.aim(48)), (62, BASE)])
    arm(c, "left", [(0, R0), (10, ((-20, 0, -10), (-30, 0, 0))), (24, ((30, 0, -20), (-20, 0, 0)), "lin"),
                    (31, ((24, 0, -16), (-30, 0, 0))), (34, ((-15, 0, -10), (-25, 0, 0)), "lin"), (41, ((-25, 0, -8), (-25, 0, 0))),
                    (44, ((20, 0, -14), (-30, 0, 0)), "lin"), (50, ((20, 0, -14), (-30, 0, 0))), (62, R0)])
    return finish(c)


def anim_imperial_lance():
    """Ender (stage 2 only): the blade levelled like a lance as he steps into a long stance, the right foot forward (to
    15); each pulse (18, 30, 42, EnderRealm.LANCE_EVERY 12) a thrust driven from the back foot: the hips surge forward and
    down, the torso turns the right shoulder through, the arm shoots out straight and the left hand pulls back against
    it; between them he draws back over his rear foot, the left hand forward, guiding. The foot steps back home at the
    end, into his forward guard."""
    c = attack_clip("imperial_lance", 18, 26, 12, ends=(8, 48))
    pulses = ATTACKS.beat(c.name, "pulses", (18, 30, 42))
    level, drawn = Aim((0.02, 0.02, -1), (1, 0, 0)), Aim((0.02, 0.12, -1), (1, 0, 0))
    back = At((-8, 23.5, -2.5), (-20, 0, 10, -90))
    guide, pull = ((-72, 0, -12), (-22, 0, 0)), ((25, 0, -22), (-35, 0, 0))
    torso, neck = [(0, Z), (14, (2, 28, 0))], [(0, Z), (14, (-4, -18, 0))]
    hip, lean = [(0, Z), (15, (0, -2.0, -1.0))], [(0, Z), (15, (3, 6, 0))]
    right, blades, left = [(0, R0), (14, back)], [(0, BASE), (14, drawn)], [(0, R0), (14, guide)]
    for at in pulses:
        torso += [(at - 3, (2, 30, 0)), (at - 1, (8, 6, 0), "in"), (at, (13, -20, 0), "lin"), (at + 2, (13, -22, 0), "out"),
                  (at + 7, (2, 28, 0))]
        neck += [(at - 3, (-4, -18, 0)), (at, (-8, 12, 0), "lin"), (at + 2, (-8, 13, 0), "out"), (at + 7, (-4, -18, 0))]
        hip += [(at - 3, (0, -2.0, -0.6)), (at - 1, (0, -2.4, -2.6), "in"), (at, (0, -2.9, -4.6), "lin"),
                (at + 2, (0, -2.9, -4.8), "out"), (at + 7, (0, -2.0, -0.8))]
        lean += [(at - 3, (2, 8, 0)), (at, (9, -8, 0), "lin"), (at + 2, (9, -9, 0), "out"), (at + 7, (2, 8, 0))]
        right += [(at - 1, At((-7.5, 25.5, -9.5), (-55, 0, 15, -60)), "in"), (at, At((-4.5, 28.5, -20), (-88, 0, 0, 0)), "lin"),
                  (at + 2, At((-4.3, 28.5, -20.5), (-88, 0, 0, 0)), "out"), (at + 7, back)]
        blades += [(at - 1, level, "in"), (at, level, "lin"), (at + 2, level, "out"), (at + 7, drawn)]
        left += [(at - 3, guide), (at, pull, "lin"), (at + 3, pull), (at + 8, guide)]
    torso[-1], neck[-1], hip[-1], lean[-1] = (48, (4, 12, 0)), (48, (-4, -8, 0)), (48, (0, -1.8, -1.0)), (48, (2, 4, 0))
    right[-1], blades[-1], left[-1] = (48, At((-9, 27.5, -2.5), (-40, 0, 20, -90))), (48, level), (48, guide)

    def feet(t):
        k = t / 0.05
        if k < 48:
            a = rk.step_arc(k, 8, 15, (0, 0, 0), (-0.4, 0, -7.5), 2.4)
        else:
            a = rk.step_arc(k, 48, 55, (-0.4, 0, -7.5), (0, 0, 0), 2.4)
        return {"right": (tuple(a), (0, 0, 0))}
    rots(c, {"torso": torso + [(56, Z)], "neck": neck + [(56, Z)]})
    legs(c, hip=T(*(hip + [(56, Z)])), body_rot=T(*(lean + [(56, Z)])), feet=feet)
    arm(c, "right", right + [(56, R0)])
    blade(c, blades + [(56, BASE)])
    arm(c, "left", left + [(56, R0)])
    return finish(c)


def anim_starfall():
    """Stars (stage 3 only): the blade raised to the sky through the whole fall, its flat and burning fuller to his foes;
    each wave (16, 30, 44, StarsRealm.STARFALL_EVERY 14) a call of its own: gathered low, the blade pumped skyward on the
    wave as he rises to his full height and arches, then the open left hand sweeps down toward the marked ground (to his
    left, before him, to his right) and the body settles over it."""
    c = attack_clip("starfall", 16, 30, 12, ends=(8, 50))
    waves = ATTACKS.beat(c.name, "waves", (16, 30, 44))
    sky = Aim((0, 1, -0.04), (0, 0, -1))
    high, low = At((-10.5, 45, -1.5), (-170, 0, 15, -20)), At((-10.5, 42.5, -2.5), (-160, 0, 15, -35))
    pump = At((-10, 48, -2), (-178, 0, 12, -4))
    raised = At((11, 45, -3), (-160, 0, -35, -20))
    right, blades = [(0, R0), (12, high)], [(0, BASE), (12, sky)]
    torso, neck, hip = [(0, Z), (12, (-6, 0, 0))], [(0, Z), (12, (6, 0, 0))], [(0, Z), (12, (0, -0.6, 0))]
    left, hand = [(0, R0), (12, raised)], [(0, Z), (12, Z)]
    # where each wave's hand sweeps (the left arm's turn out of its side, the torso's turn after it): his left, before him,
    # his right
    for at, (spot, yaw) in zip(waves, (((12, 23, -10), 14), ((5, 23, -13), 0), ((-2, 24, -11), -14))):
        right += [(at - 3, low), (at, pump, "out"), (at + 5, high), (at + 11, low if at < waves[-1] else high)]
        blades += [(at - 3, sky), (at, sky, "out"), (at + 5, sky), (at + 11, sky)]
        torso += [(at - 3, (2, 0, 0)), (at, (-15, 0, 0), "out"), (at + 4, (2, yaw * 0.5, 0)), (at + 7, (8, yaw, 0), "out"),
                  (at + 11, (2, yaw * 0.4, 0))]
        neck += [(at - 3, (2, 0, 0)), (at, (-8, 0, 0), "out"), (at + 7, (12, yaw * 0.6, 0), "out"), (at + 11, (4, 0, 0))]
        hip += [(at - 3, (0, -1.8, 0.2)), (at, (0, -0.1, 0), "out"), (at + 7, (0, -1.6, -0.4), "out"), (at + 11, (0, -1.4, -0.2))]
        left += [(at - 3, raised), (at + 1, At((10, 47, -4), (-165, 0, -30, -10))), (at + 7, At(spot, (-50, 0, -20, -5)), "out"),
                 (at + 11, At((9, 38, -10), (-120, 0, -30, -30)))]
        hand += [(at + 1, Z), (at + 7, (-35, 0, 0), "out"), (at + 11, (-10, 0, 0))]
    torso[-1], neck[-1], hip[-1] = (55, (-6, 0, 0)), (55, (6, 0, 0)), (55, (0, -0.6, 0))
    left[-1], hand[-1] = (54, At((9, 30, -8), (-70, 0, -20, -30))), (54, Z)
    right[-1], blades[-1] = (52, high), (52, sky)
    rots(c, {"torso": torso + [(58, Z)], "neck": neck + [(58, Z)], "left_hand": hand + [(58, Z)]})
    legs(c, hip=T(*(hip + [(58, Z)])))
    arm(c, "right", right + [(58, R0)])
    blade(c, blades + [(58, BASE)])
    arm(c, "left", left + [(58, R0)])
    return finish(c)


def anim_star_crescent():
    """Stars (stage 3 only): the blade drawn across to his left (12), a crescent thrown out with a backhand sweep to his
    right on the impact (16), followed through; he turns back square and braces, the blade upright before him (31), and
    catches it as it returns (32): the blow rocks him back, turns him a quarter to his right and knocks the blade back
    over his shoulder, a foot sliding back under him (to 36); he shrugs it off into the Stars carry."""
    c = attack_clip("star_crescent", 16, 18, 12, ends=(6, 38))
    ATTACKS.beat(c.name, "catch", (32,))
    rots(c, {
        "torso": [(0, Z), (12, (4, -28, 0)), (14, (4, -12, 0), "in"), (16, (6, 20, 0), "lin"), (19, (6, 28, 0), "out"),
                  (26, (2, 6, 0)), (31, (4, -4, 0)), (32, (-16, 22, 4), "snap"), (35, (-12, 26, 2)), (40, (-4, 10, 0)), (46, Z)],
        "neck": [(0, Z), (12, (-4, 16, 0)), (16, (-4, -12, 0), "lin"), (26, (-2, -4, 0)), (31, (-2, 4, 0)),
                 (32, (-8, -14, 0), "snap"), (36, (-4, -12, 0)), (46, Z)],
    })
    legs(c, hip=T((0, Z), (12, (0, -1.2, 0)), (16, (0, -1.4, -0.4), "lin"), (26, (0, -1.4, -0.2)), (31, (0, -2.0, -0.4)),
                  (32, (0.3, -1.0, 1.6), "snap"), (36, (0.3, -1.1, 2.0)), (40, (0, -1.2, 1.2)), (46, Z)),
         body_rot=T((0, Z), (26, Z), (31, (2, 0, 0)), (32, (-7, 12, 0), "snap"), (36, (-5, 14, 0)), (42, (-1, 4, 0)), (46, Z)),
         feet=lambda t: {"right": (tuple(rk.step_arc(t / 0.05, 32, 35, (0, 0, 0), (-0.5, 0, 3.0), 1.2) if t / 0.05 < 40 else
                                         rk.step_arc(t / 0.05, 40, 45, (-0.5, 0, 3.0), (0, 0, 0), 1.6)), (0, 0, 0))})
    hz, hc = Plane((0, -0.05, -1), (1, 0, 0)), (0, 28, -1)
    catch = Aim((-0.08, 0.96, -0.25), (0, 0, -1))
    arm(c, "right", [(0, R0), (7, At((-1, 30, -10.5), (-90, 0, -20, -40))), (12, At((4.5, 27, -8), (-70, 0, -60, -60))),
                     (14, At((6, 27.5, -11), (-80, 0, -50, -10)), "in"),
                     (16, hz.fist(hc, 13, -20, (-85, 0, 10, 0)), "lin"), (19, hz.fist(hc, 12, -62, (-75, 0, 30, 0)), "out"),
                     (26, At((-10, 28, -8), (-60, 0, 30, -20))), (31, At((-4.5, 30, -11), (-85, 0, -10, -85))),
                     (32, At((-6, 33, -6.5), (-100, 0, 0, -95)), "snap"), (35, At((-7, 33.5, -5.5), (-105, 0, 5, -95))),
                     (40, At((-7, 32, -8), (-95, 0, 0, -90))), (46, R0)])
    blade(c, [(0, BASE), (7, Aim((0.3, 0.3, -0.9))), (12, hz.aim(120)), (14, hz.aim(70), "in"), (16, hz.aim(-25), "lin"),
              (19, hz.aim(-70), "out"), (26, hz.aim(-80)), (31, catch), (32, Aim((-0.25, 0.75, 0.6), (0.2, 0.6, -0.75)), "snap"),
              (35, Aim((-0.3, 0.72, 0.62), (0.2, 0.6, -0.75))), (40, Aim((-0.2, 0.9, 0.35))), (46, BASE)])
    arm(c, "left", [(0, R0), (12, ((20, 0, -10), (-30, 0, 0))), (16, ((-40, 0, -30), (-20, 0, 0)), "lin"),
                    (26, ((-20, 0, -20), (-30, 0, 0))), (31, ((-10, 0, -25), (-30, 0, 0))), (32, ((25, 0, -45), (-15, 0, 0)), "snap"),
                    (36, ((20, 0, -40), (-20, 0, 0))), (46, R0)])
    return finish(c)


def anim_void_grasp():
    """Void (stage 4 only): the left arm swings up and across before him, the hand open, its palm to his foes, and reaches
    on the impact (12); the hand closes (14) and hauls, drawn down and back to his left hip as the body coils and the blade
    is drawn back level past his right side (to 48); then the ring slash round him on the pull's end (52)."""
    c = attack_clip("void_grasp", 12, 42, 14, ends=(6, 58))
    ATTACKS.beat(c.name, "slash", (52,))
    rots(c, {
        "torso": [(0, Z), (10, (4, 26, 0)), (12, (6, 28, 0), "out"), (48, (6, 32, 0)), (50, (6, 14, 0), "in"),
                  (52, (8, -20, 0), "lin"), (55, (8, -30, 0), "out"), (58, (8, -30, 0)), (68, Z)],
        "neck": [(0, Z), (12, (-6, -16, 0)), (48, (-6, -22, 0)), (52, (-8, 10, 0), "lin"), (58, (-8, 14, 0)), (68, Z)],
    })
    legs(c, hip=T((0, Z), (12, (0, -0.6, 0.2)), (48, (0, -1.0, 0.6)), (52, (0, -1.4, -0.4), "lin"), (58, (0, -1.4, -0.4)),
                  (68, Z)))
    hz, hc = Plane((0, -0.05, -1), (1, 0, 0)), (0, 28, 0)
    arm(c, "right", [(0, R0), (10, At((-10.5, 24.5, 4), (20, 0, 25, -40))), (48, At((-10, 23.5, 5.5), (25, 0, 25, -40))),
                     (50, hz.fist(hc, 13, -85, (-80, 0, 30, -10)), "in"), (52, hz.fist(hc, 13, 5, (-85, 0, -20, 0)), "lin"),
                     (55, At((5, 25, -10.5), (-70, 0, -50, -10)), "out"), (58, At((5, 25, -10.5), (-70, 0, -50, -10))),
                     (68, R0)])
    blade(c, [(0, BASE), (10, hz.aim(-158)), (48, hz.aim(-168)), (50, hz.aim(-100), "in"), (52, hz.aim(10), "lin"),
              (55, hz.aim(62), "out"), (58, hz.aim(62)), (68, BASE)])
    arm(c, "left", [(0, R0), (6, At((16, 34, -4), (-80, 0, -70, -10))), (10, At((7, 37, -13), (-120, 0, 0, -10))),
                    (12, At((2, 37.5, -15.5), (-130, 0, 25, -5)), "out"), (16, At((3, 36, -14.5), (-125, 0, 20, -20))),
                    (30, At((8, 31, -10), (-80, 0, 0, -60))), (48, At((9.5, 27, -6.5), (-40, 0, 0, -80))),
                    (52, ((30, 0, -20), (-20, 0, 0)), "lin"), (58, ((30, 0, -20), (-20, 0, 0))), (68, R0)])
    # the open hand: bent back on its wrist, the palm to his foes, from the swing up to the reach; it closes on the pull
    c.rot("left_hand", K((0, Z), (6, (-30, 0, 0)), (10, (-60, 0, 0)), (12, (-65, 0, 0), "out"), (13, (-60, 0, 0)),
                        (15, (10, 0, 0), "snap"), (20, Z), (68, Z)))
    return finish(c)


def anim_void_rift():
    """Void (stage 4 only): both hands raise the blade overhead (16), then an overhead cleave on the impact (20), its point
    driven to the floor before him as the rift tears open along it; from his low wide stance and back to it."""
    c = attack_clip("void_rift", 20, 4, 16, ends=(10, 30))
    rots(c, {
        "torso": [(0, Z), (16, (-12, 0, 0)), (18, (0, 0, 0), "in"), (20, (24, 0, 0), "lin"), (26, (24, 0, 0)), (40, Z)],
        "neck": [(0, Z), (16, (8, 0, 0)), (20, (-14, 0, 0), "lin"), (26, (-14, 0, 0)), (40, Z)],
    })
    legs(c, hip=T((0, Z), (16, (0, 0.8, 0)), (18, (0, 0, -0.2), "in"), (20, (0, -2.0, -0.8), "lin"), (26, (0, -2.0, -0.8)),
                  (40, Z)))
    over, oc = Plane((0, 0, -1), (0, -1, 0)), (-6.5, 31, -2)
    arm(c, "right", [(0, R0), (8, At((-11.5, 34, -8), (-100, 0, 25, -60))), (12, At((-11, 40, -4.5), (-150, 0, 20, -50))),
                     (16, over.fist(oc, 11.5, -100, (-170, 0, 0, -60))),
                     (18, over.fist(oc, 12, -30, (-130, 0, 0, -10)), "in"), (20, over.fist(oc, 13, 40, (-70, 0, 0, 0)), "lin"),
                     (26, over.fist(oc, 13, 40, (-70, 0, 0, 0))), (40, R0)])
    blade(c, [(0, BASE), (8, Aim((-0.72, 0.55, 0.42))), (12, Aim((-0.55, 0.72, 0.42))), (16, over.aim(-135)), (18, over.aim(-50), "in"), (20, over.aim(37), "lin"),
              (26, over.aim(37)), (33, Aim((-0.75, -0.1, -0.65))), (40, BASE)])
    hilt(c, [(0, R0), (10, ((-150, 0, -10), (-50, 0, 0))), (28, ((-60, 0, 10), (-20, 0, 0))), (40, R0)], (16, 28),
         (-120, 0, 30, -40))
    return finish(c)


ATTACK_CLIPS = (anim_crown_combo, anim_ascendant_lunge, anim_verdict, anim_riposte_stance, anim_elemental_cascade,
                anim_elemental_wave, anim_blink_chain, anim_imperial_lance, anim_starfall, anim_star_crescent,
                anim_void_grasp, anim_void_rift)


# ------------------------------------------------------------------------------------------------ loops

IDLE_NAMES = ("idle", "idle_p2", "idle_p3", "idle_p4")
WALK_NAMES = ("walk", "walk_p2", "walk_p3", "walk_p4")
IDLE_SECONDS = (4.0, 3.6, 3.2, 2.8)
# Each realm's walk cycle (whole ticks): two steps, short enough for his legs at his ground speed.
WALK_SECONDS = (0.6, 0.6, 0.65, 0.6)
LEAD_SWING, CLOSE_SWING = (0.0, 0.4), (0.5, 0.9)


def _rest_blade(lift=0.0):
    """The blade as the rest pose holds it, in model space, its point raised by ``lift`` model units (at the point, two
    blocks from the guard): an Aim that keeps it so while the arm moves."""
    m = rig().matrices({})["sword"][:3, :3]
    d = m @ BLADE
    y = min(0.95, d[1] + lift / BLADE_LEN)
    h = np.array([d[0], 0.0, d[2]])
    h = h / np.linalg.norm(h) * math.sqrt(1 - y * y)
    return Aim((h[0], y, h[2]), m @ FLAT)


def held_blade(c, lift, ticks):
    """Elements' low blade held in the rest grip's direction through a loop (an arm or a hip that moves would take its
    point into the floor), its point raised by ``lift(tick)`` model units; the rest grip itself at both ends."""
    n = int(round(ticks))
    blade(c, [(k, BASE) if k in (0, n) else (k, _rest_blade(lift(k))) for k in range(n + 1)])


def anim_idle_p(p):
    """A stand loop on realm ``p``'s posture: one slow breath (Elements), a watchful guard (Ender), the blade high and the
    chest lifted (Stars), a low, restless crouch (Void). Every channel is 0 at both ends on top of the posture; in
    Elements, where the blade's point hangs two units over the floor, the blade keeps its rest direction as he breathes."""
    L = IDLE_SECONDS[p]
    c = Clip(IDLE_NAMES[p], L, loop=True)
    posed(c, p)
    w = lambda t, h=1, ph=0.0: math.sin(TAU * h * t / L + ph) - math.sin(ph)
    breath = lambda t: (1 - math.cos(TAU * t / L)) / 2
    amp = (1.0, 1.2, 1.1, 1.5)[p]
    legs(c, hip=lambda t: (0.0, 0.0, 0.2 * amp * breath(t)), body_rot=lambda t: (0.6 * amp * breath(t), 0.6 * w(t, 1, 0.5), 0))
    c.f("torso", "rotation", lambda t: (1.2 * amp * w(t), 0.8 * w(t, 1, 1.3), 0))
    c.f("torso", "position", lambda t: (0, 0.3 * breath(t), 0))
    c.f("neck", "rotation", lambda t: (-1.0 * w(t, 1, 0.5), 1.5 * w(t, 1, 2.0), 0))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((1.5 * amp * w(t, 1, 0.6 + 0.4 * s), 0, 1.2 * breath(t)), s))
        c.f(f"{nm}_forearm", "rotation", lambda t, s=s: (-1.5 * amp * breath(t), 0, 0))
    c.f("cape", "rotation", lambda t: (1.5 * w(t, 1, 0.3), 0, 0.8 * w(t, 1, 1.1)))
    c.f("cape_low", "rotation", lambda t: (2.0 * w(t, 1, 1.2), 0, 0))
    if p == 0:
        held_blade(c, lambda k: 0.6 * breath(tk(k)), L / 0.05)
    return finish(c)


def step_close(u, vH, lift, swing):
    """One foot's path over half a walk loop (u from 0 to 1): planted, sliding back at the ground speed (``vH`` pixels a
    half loop), but through its ``swing`` (u from, to), in which it lifts and steps to where it lands; under the hips again
    at u = 1. Returns (z, y, pitch). (void_sovereign_anims.step_close.)"""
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
    """A walk loop on realm ``p``'s posture: a measured step-and-close (the right leads in the first half, the left in the
    second), the feet on IK paths (planted feet slide back at his ground speed, held in the bake: ``planted``), the hips
    dipping as the feet spread, the free arm swinging, the cape trailing. The ground passes ``vH`` in a half loop
    (rig.stride at the stage's walk_speed and stage_size, the timings' points; stage index 3 uses stage 3's). In
    Elements the low blade rises with each dip of the hips, its point skimming the floor at its rest height."""
    L = WALK_SECONDS[p]
    rig()   # _RIG["legs"] is read below (pivoted), before legs() would set it up
    H = L / 2
    q = min(p, 2)
    vH = 2 * rk.stride(TIMINGS.point("walk_speed")[q], TIMINGS.point("stage_size")[q], 1.0, H)
    lift = (2.6, 2.6, 2.8, 2.4)[p]
    c = Clip(WALK_NAMES[p], L, loop=True)
    posed(c, p)
    half = lambda t: (int(t // H) % 2, (t - (t // H) * H) / H)
    stepping = lambda t: math.sin(math.pi * half(t)[1]) ** 2

    def feet(t):
        k, u = half(t)
        lead, close = ("right", "left") if k == 0 else ("left", "right")
        out = {}
        for nm, swing, ll in ((lead, LEAD_SWING, lift), (close, CLOSE_SWING, 0.8 * lift)):
            z, y, pt = step_close(u, vH, ll, swing)
            out[nm] = ((0.0, y, z), (pt, 0, 0))
        return out
    dip = (3.4, 3.4, 3.4, 3.6)[p]
    sink = lambda t: dip * math.sin(math.pi * half(t)[1]) ** 1.5
    side = lambda t: math.sin(TAU * t / L)
    weight = lambda t: math.sin(TAU * half(t)[1]) * (1 if half(t)[0] == 0 else -1)
    legs(c, hip=lambda t: (0.4 * weight(t), -sink(t), 0.0),
         body_rot=lambda t: (1.5 * stepping(t), -4 * side(t), 1.0 * weight(t)),
         feet=_RIG["legs"].pivoted(feet), knee_out=lambda t: (0.0, 1.0, 0.5, 3.0)[p] * stepping(t), planted=rk.PLANTED_DRIFT)
    c.f("torso", "rotation", lambda t: (1.5 * stepping(t), 5 * side(t), 0))
    c.f("neck", "rotation", lambda t: (-1.0 * stepping(t), -3 * side(t), 0))
    c.f("left_arm", "rotation", lambda t: M((-14 * math.sin(TAU * t / L), 0, 2 * stepping(t)), 1))
    c.f("right_arm", "rotation", lambda t: (4 * math.sin(TAU * t / L), 0, 0))     # the sword arm steadier
    trail = (12, 12, 20, 12)[p]   # the cape's hem clear of the floor (Stars' posture leans back)
    c.f("cape", "rotation", lambda t: (trail + 4 * stepping(t), 0, 0))
    c.f("cape_low", "rotation", lambda t: (3 * (math.cos(2 * TAU * t / L - 1.4) - math.cos(-1.4)), 0, 0))
    if p == 0:
        held_blade(c, lambda k: 1.3 * sink(tk(k)), L / 0.05)
    return finish(c)


# ------------------------------------------------------------------------------------------------ scenes

def ramp(a, b, e="io"):
    """0 before tick a, eased to 1 at tick b, 1 after (authored seconds in)."""
    return lambda t: 0.0 if t <= tk(a) else 1.0 if t >= tk(b) else ease(e, (t - tk(a)) / tk(b - a))


def kindle(c, realm, at, gutter=4):
    """A realm's gem gutters out over the scene's first ``gutter`` ticks (it shows from the scene's first frame: his
    phase flips as the scene starts) and flares up on tick ``at``, settling to its own size (the bone's scale; the
    renderer hides every gem but the realm's)."""
    zero, one = (0.0, 0.0, 0.0), (1.0, 1.0, 1.0)
    c.scl(f"gem_{realm}_lit", K((0, one), (gutter, zero), (at - 1, zero), (at + 1, (1.35, 1.35, 1.35), "out"),
                                (at + 5, one)))


def anim_intro():
    """The intro (120 ticks, the timings' cinematic intro): he sets his blade point down before him, both hands on its
    hilt, and bows over it in vigil (12 to 24); he straightens and swings it up off the floor and out past his right side
    (32, held through the veterans' cut at 40); he raises it into a salute, the hilt before his face, as the gem of the
    Elements kindles (58 to 86), and lowers it out past his right side again to his rest grip by the end. He appears at
    rest, so GeckoLib's blend into the clip is no blend at all."""
    c = Clip("intro", tk(TIMINGS.scene("intro", "cinematic")))
    rots(c, {
        "torso": [(0, Z), (12, (12, 0, 0)), (24, (12, 0, 0)), (32, (0, 4, 0)), (42, (0, 4, 0)), (58, (-4, 0, 0)),
                  (86, (-4, 0, 0)), (100, (2, 6, 0)), (112, Z), (120, Z)],
        "neck": [(0, Z), (12, (8, 0, 0)), (24, (8, 0, 0)), (32, Z), (120, Z)],
        "head": [(0, Z), (12, (8, 0, 0)), (26, (8, 0, 0)), (32, (0, -10, 0)), (40, (0, 8, 0)), (48, (-4, 0, 0)),
                 (86, (-4, 0, 0)), (104, Z), (120, Z)],
    })
    legs(c, hip=T((0, Z), (12, (0, -1.6, 0.8)), (24, (0, -1.6, 0.8)), (32, Z), (120, Z)),
         body_rot=T((0, Z), (12, (5, 0, 0)), (24, (5, 0, 0)), (32, Z), (120, Z)))
    down, front = Aim((0, -1, 0), (0, 0, -1)), (0, 0, -1)
    vigil = At((-1.5, 36.0, -14.0), (-70, 0, -30, -100))
    arm(c, "right", [(0, R0), (4, At((-10.5, 27, -8), (-50, 0, 25, -40))), (8, At((-5, 33, -13), (-70, 0, 0, -80))),
                     (12, vigil), (24, vigil),
                     (27, At((-3, 37.5, -13), (-70, 0, -10, -90))), (30, At((-8, 32, -11), (-60, 0, 15, -50))),
                     (33, HOME_FIST), (42, HOME_FIST),
                     (50, At((-10, 31, -8), (-80, 0, 20, -60))), (58, At((-1.5, 35.5, -9.5), (-80, 0, -30, -110))),
                     (86, At((-1.5, 35.5, -9.5), (-80, 0, -30, -110))), (94, At((-11, 31, -7), (-80, 0, 30, -40))),
                     (100, HOME_FIST), (120, R0)])
    blade(c, [(0, BASE), (4, Aim((-0.85, -0.15, -0.5))), (8, Aim((-0.35, -0.75, -0.55))), (12, down), (24, down), (27, Aim((-0.25, -0.9, -0.35))),
              (30, Aim((-0.8, -0.3, -0.5))), (33, HOME_BLADE), (42, HOME_BLADE), (50, Aim((-0.75, 0.62, 0.2))), (58, Aim((0, 1, -0.06), front)),
              (86, Aim((0, 1, -0.06), front)), (94, Aim((-0.85, 0.45, -0.25))), (100, HOME_BLADE), (120, BASE)])
    hilt(c, [(0, R0), (8, ((-40, 0, 10), (-50, 0, 0))), (28, ((-40, 0, 10), (-50, 0, 0))), (36, R0), (120, R0)], (10, 26),
         (-80, 0, 30, -90), fade=4)
    kindle(c, "elements", 60)
    return finish(c, "end")


def anim_phase_p(p):
    """A realm change into stage index ``p`` (70 ticks, the timings' cinematic transition): the old posture out as he
    gathers, the fist thrown up high and the blade raised to the sky on the surge (16), the new realm's gem flaring there;
    held (to 40) as the realm's power runs down it; then lowered into the new posture (64)."""
    c = Clip(f"phase{p + 1}", tk(TIMINGS.scene("transition", "cinematic")))
    out, into = ramp(4, 30), ramp(30, 64)
    posed(c, p - 1, lambda t: 1 - out(t))
    posed(c, p, into)
    rots(c, {
        "torso": [(0, Z), (8, (6, 0, 0)), (12, (-8, 0, 0)), (16, (-14, 0, 0), "snap"), (40, (-11, 0, 0)), (64, Z), (70, Z)],
        "neck": [(0, Z), (8, (4, 0, 0)), (16, (-6, 0, 0), "snap"), (40, (-5, 0, 0)), (64, Z), (70, Z)],
        "head": [(0, Z), (8, (6, 0, 0)), (16, (-14, 0, 0), "snap"), (40, (-12, 0, 0)), (60, Z), (70, Z)],
    })
    legs(c, hip=T((0, Z), (8, (0, -1.4, 0.3)), (12, (0, -1.0, 0)), (16, (0, 0.4, 0), "snap"), (40, (0, 0.3, 0)), (64, Z), (70, Z)),
         body_rot=T((0, Z), (8, (3, 0, 0)), (16, (-3, 0, 0), "snap"), (40, (-2, 0, 0)), (64, Z), (70, Z)))
    sky = Aim((0, 1, -0.04), (0, 0, -1))
    arm(c, "right", [(0, R0), (8, At((-8.5, 33, -9), (-90, 0, 0, -90))), (12, At((-8, 43, -4), (-160, 0, 10, -40))),
                     (16, At((-7.5, 47, -2), (-175, 0, 10, -10)), "snap"), (40, At((-7.5, 46.4, -2), (-172, 0, 10, -14))),
                     (52, At((-8, 40, -6), (-140, 0, 10, -60))), (64, R0), (70, R0)])
    blade(c, [(0, BASE), (8, Aim((-0.5, 0.6, -0.62))), (12, Aim((-0.08, 0.96, -0.25), (0, 0, -1))), (16, sky, "snap"),
              (40, sky), (52, Aim(_phase_mid(p))), (64, BASE), (70, BASE)])
    arm(c, "left", [(0, R0), (8, ((-30, 0, -10), (-40, 0, 0))), (16, ((-20, 0, -50), (-10, 0, 0)), "snap"),
                    (40, ((-20, 0, -46), (-10, 0, 0))), (64, R0), (70, R0)])
    kindle(c, REALMS[p], 16)
    return finish(c)


def _phase_mid(p):
    """Halfway from the sky down into realm ``p``'s posture: the blade's direction there, in model space."""
    return {1: (-0.1, 0.8, -0.6), 2: (-0.2, 0.95, 0.25), 3: (-0.75, 0.6, -0.25)}[p]


def anim_stagger():
    """The stagger (50 ticks): rocked back by the break (4), the blade flung out wide to his right and the left arm thrown
    back; he sways (14), folds forward over his knees for breath (24), straightens (34) and lowers the blade to his rest
    grip by 50."""
    c = Clip("stagger", tk(TIMINGS.scene("stagger")))
    rots(c, {
        "torso": [(0, Z), (4, (-16, 10, 0), "snap"), (14, (-10, 6, 0)), (24, (14, -4, 0)), (34, (3, 0, 0)), (44, Z), (50, Z)],
        "neck": [(0, Z), (4, (-6, 0, 0), "snap"), (14, (-4, 0, 0)), (24, (8, 0, 0)), (40, Z), (50, Z)],
        "head": [(0, Z), (4, (-10, 0, 0), "snap"), (14, (-4, 6, 0)), (24, (10, 0, 0)), (40, Z), (50, Z)],
    })
    legs(c, hip=T((0, Z), (4, (0, -1.0, 1.4), "snap"), (14, (0, -1.2, 1.0)), (24, (0, -2.8, 0.2)), (34, (0, -1.0, 0)), (44, Z),
                  (50, Z)),
         body_rot=T((0, Z), (4, (-5, 4, 0), "snap"), (14, (-3, 2, 0)), (24, (5, 0, 0)), (34, (1, 0, 0)), (44, Z), (50, Z)))
    arm(c, "right", [(0, R0), (4, At((-14.5, 30, 0), (-30, 0, 60, -20)), "snap"), (14, At((-14, 29, -2), (-30, 0, 55, -20))),
                     (24, At((-11, 24.5, -8.5), (-50, 0, 25, -30))), (34, At((-11, 26, -8), (-50, 0, 25, -30))),
                     (42, HOME_FIST), (50, R0)])
    blade(c, [(0, BASE), (4, Aim((-0.92, 0.3, 0.25)), "snap"), (14, Aim((-0.9, 0.2, 0.0))), (24, Aim((-0.75, -0.1, -0.65))),
              (34, Aim((-0.7, -0.1, -0.7))), (42, HOME_BLADE), (50, BASE)])
    arm(c, "left", [(0, R0), (4, ((30, 0, -40), (-10, 0, 0)), "snap"), (14, ((20, 0, -30), (-20, 0, 0))),
                    (24, ((-30, 0, 10), (-40, 0, 0))), (34, ((-10, 0, 0), (-20, 0, 0))), (50, R0)])
    return finish(c)


def anim_death():
    """The death (140 ticks, held): rocked back by the blow (4), the blade flung wide; he staggers forward over it (14) and
    plants it point down before him (24); the left foot steps forward and he sinks onto his right knee, leaning on the
    planted blade, his sword hand on its hilt (to 60); his left hand comes to rest on his raised knee (66) and he bows his
    head over the hilt (to 96).
    His realm's gem gutters out (110 to 126) and he is still."""
    c = Clip("death", tk(TIMINGS.scene("death", "cinematic")), loop="hold")
    rots(c, {
        "torso": [(0, Z), (4, (-12, 10, 0), "snap"), (14, (16, -4, 0)), (24, (10, 0, 0)), (60, (12, 0, 0)), (96, (13, 0, 0)),
                  (140, (14, 0, 0))],
        "neck": [(0, Z), (4, (-6, 0, 0), "snap"), (14, (6, 0, 0)), (24, (2, 0, 0)), (66, (2, 0, 0)), (96, (8, -4, 0)),
                 (140, (9, -4, 0))],
        "head": [(0, Z), (4, (-10, 0, 0), "snap"), (14, (8, 0, 0)), (24, Z), (66, (-4, 0, 0)), (96, (12, 0, 0)),
                 (140, (13, 0, 0))],
    })

    def feet(t):
        k = t / 0.05
        left = rk.step_arc(k, 26, 36, (0, 0, 0), (0.4, 0, -7.0), 2.2)
        sink = ease("io", min(1.0, max(0.0, (k - 36) / 24)))
        return {"left": (tuple(left), (0, 0, 0)), "right": ((0.0, 2.4 * sink, 8.0 * sink), (45 * sink, 0, 0))}
    legs(c, hip=T((0, Z), (4, (0, -1.0, 1.6), "snap"), (14, (0, -2.6, 0.2)), (24, (0, -3.0, 0)), (36, (0, -3.4, -0.6)),
                  (60, (0, -7.4, 0.6)), (140, (0, -7.6, 0.6))),
         body_rot=T((0, Z), (4, (-4, 6, 0), "snap"), (14, (6, -2, 0)), (24, (4, 0, 0)), (60, (2, 0, 0)), (140, (3, 0, 0))),
         feet=_RIG["legs"].pivoted(feet) if "legs" in _RIG else feet, knee_out=lambda t: 3.0 * ramp(36, 60)(t))
    # the planted blade stays where it is as he sinks: the fist solved on its grip every few ticks
    planted = At((-5.5, 33.6, -13.0), (-90, 0, 0, -60))
    arm(c, "right", [(0, R0), (4, At((-14.5, 30, 0), (-30, 0, 60, -20)), "snap"), (14, HOME_FIST), (19, At((-10.5, 28.5, -10.5), (-60, 0, 25, -40)))]
        + [(k, planted) for k in range(24, 63, 3)] + [(k, planted) for k in (70, 80, 90, 100, 140)])
    plant = Aim((0.02, -0.93, -0.36), (0, 0, -1))
    blade(c, [(0, BASE), (4, Aim((-0.92, 0.3, 0.25)), "snap"), (14, HOME_BLADE), (19, Aim((-0.7, -0.35, -0.62))),
              (24, plant), (140, plant)])
    arm(c, "left", [(0, R0), (4, ((30, 0, -40), (-10, 0, 0)), "snap"), (14, ((-50, 0, 20), (-60, 0, 0))),
                    (40, ((-50, 0, 20), (-60, 0, 0))), (54, At((5, 20, -7), (-40, 0, -10, -40))),
                    (66, At((3.6, 14.6, -8.2), (-20, 0, -10, -60))), (140, At((3.6, 14.4, -8.2), (-20, 0, -10, -60)))])
    # as he kneels, the cape spreads back behind him and the tabard falls forward over his raised knee: their hems on
    # the floor, not through it
    rots(c, {"cape": [(0, Z), (14, (4, 0, 0)), (36, (6, 0, 0)), (60, (22, 0, 0)), (140, (22, 0, 0))],
             "cape_low": [(0, Z), (36, Z), (60, (15, 0, 0)), (140, (15, 0, 0))],
             "tabard": [(0, Z), (36, Z), (60, (-38, 0, 0)), (140, (-38, 0, 0))]})
    for realm in REALMS:
        c.scl(f"gem_{realm}_lit", K((0, (1.0, 1.0, 1.0)), (110, (1.0, 1.0, 1.0)), (114, (1.2, 1.2, 1.2)),
                                    (126, (0.0, 0.0, 0.0), "in"), (140, (0.0, 0.0, 0.0))))
    return finish(c, "start")


# ------------------------------------------------------------------------------------------------ the 1.x "phase" kept

def anim_phase_legacy():
    """"phase": the 1.x stage-change clip, kept as every fallback chain's last resort (the grounding pulse's), on the tick
    grid as bosslib's 1.x clips are baked: he raises the blade to the sky with both arms and lowers it again past his
    right side (swung with the arm, the blade would go into the floor)."""
    from bosslib import Clip as Clip1
    phase = Clip1("phase", 3.5)
    for s, nm in SIDES:   # raised a little out, so the hilt clears the crown
        phase.rot(f"{nm}_arm", [(0.0, Z), (1.0, M((-160, 0, -24), s)), (2.5, M((-160, 0, -24), s)), (3.5, Z)])
    sky = Aim((0, 1, -0.1), (0, 0, -1))
    blade(phase, [(0, BASE), (8, Aim((-0.55, 0.05, 0.83))), (20, sky), (50, sky), (56, Aim((-0.85, 0.5, -0.15))),
                  (63, Aim((-0.9, -0.05, 0.42))), (70, BASE)])
    return finish(phase)


def clips():
    """The 2.0 set: the four realms' loops, the scenes, the 1.x "phase", and the twelve attacks made to his timings (the
    realm postures' blends from rest checked first)."""
    blend_check()
    intro = anim_intro()
    scene_blend_check(intro)
    return ([anim_idle_p(p) for p in range(4)] + [anim_walk_p(p) for p in range(4)]
            + [intro] + [anim_phase_p(p) for p in (1, 2, 3)] + [anim_death(), anim_stagger(), anim_phase_legacy()]
            + [f() for f in ATTACK_CLIPS])
