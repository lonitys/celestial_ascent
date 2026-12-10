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
floor at any half tick (``blade_check``), the blade no deeper than a plate's brush into his trunk, head or legs
(``body_check``).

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
from animkit.clip import Track, ease
from animkit.rig import tk
from first_ascendant import GRIP, REST

NAME = "first_ascendant"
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
# and up at his foe, its flats to the sides; Stars' fist high by his right shoulder, the blade standing up behind it; Void's
# fist out to his right, the blade pointing out, level and a little forward. Each sword turn is the one Euler triple of its
# rotation whose blend from rest (GeckoLib's, each angle on its own: a base-kit attack, which starts and ends at rest,
# played in that realm) keeps the blade above the floor and out of his body (``blend_check``); Ender's and Stars' twirl
# the blade into the guard, the plain triples swung it through the floor.
POSE = {
    0: dict(hip=(0, 0, 0), body=(0, 0, 0), torso=(0, 0, 0), neck=(0, 0, 0), arm=(0, 0, 0), fore=(0, 0, 0), sword=(0, 0, 0),
            knee=0.0),
    1: dict(hip=(0, -0.8, 0), body=(2, 0, 0), torso=(3, 0, 0), neck=(-3, 0, 0), arm=(-1, -2, -26), fore=(-50, 0, 0),
            sword=(62, -228, 44), knee=2.0),
    2: dict(hip=(0, -0.4, 0), body=(-1, 0, 0), torso=(-3, 0, 0), neck=(2, 0, 0), arm=(-32, 2, -31), fore=(-118, 0, 0),
            sword=(-264, -202, 100), knee=1.0),
    3: dict(hip=(0, -1.8, 0.3), body=(4, 0, 0), torso=(6, 0, 0), neck=(-6, 0, 0), arm=(28, 0, 29), fore=(-62, 0, 0),
            sword=(-32, 14, -17), knee=5.0),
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


# What the blade must keep out of (the left fist may take the hilt: ``hilt``).
BODY = ("body", "torso", "neck", "head", "crown", "plate_chest", "plate_back", "right_leg", "right_shin", "right_foot",
        "left_leg", "left_shin", "left_foot")


def body_check(c, step=1.0):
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


def blend_check(steps=20):
    """GeckoLib blends from one clip into the next by turning each Euler angle on its own: from a realm's posture to rest
    as a base-kit attack starts in that realm, and back as it ends. Refuses a POSE whose blend takes the blade below the
    floor or into his body at any of ``steps`` points along it (the triple of its sword turn decides the path)."""
    from animkit import check as ck
    from animkit.clip import Clip
    geo = rig().geo
    for p in range(1, len(POSE)):
        for i in range(steps + 1):
            c = Clip(f"blend to POSE[{p}]", 0.05)
            posed(c, p, lambda t, w=i / steps: w)
            legs(c)
            pose = rk.clip_pose(c, 0.0)
            low = blade_low(c, 0.0)
            deep = float(ck.depth(*ck.obbs(gp, geo, pose, ("sword",))[:3], *ck.obbs(gp, geo, pose, BODY)[:3]).max())
            assert not STRICT or (low >= FLOOR - 1e-6 and deep <= BODY_TOL), (
                f"the blend from rest to POSE[{p}] takes the blade {low:.2f} over the floor, {deep:.2f} into his body, at "
                f"{i}/{steps} of the way: choose the sword turn's triple that clears")


# Whether the checks refuse a clip (a preview tool turns them off to see what it shows).
STRICT = True


def finish(c, ends="both"):
    """Last in every clip: the solved leg rotations and the sword's turn settle onto the triples the clip's neighbours start
    from (animkit.euler: "both", "end" for the intro, "start" for the held death), and the blade is checked against the
    floor and his body."""
    euler.settle(c, ends)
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
    arm(c, "right", [(0, R0),
                     (10, fore.fist(fc, 10, -125, (-150, 0, 10, -110))),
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
                     (45, At((-12, 24, -6), (-40, 0, 25, -20))),
                     (48, R0)])
    blade(c, [(0, BASE), (10, fore.aim(-125)), (12, fore.aim(-40), "in"), (14, fore.aim(30), "lin"),
              (16, fore.aim(52), "out"), (20, rise.aim(-58)), (22, rise.aim(-5), "in"), (24, rise.aim(45), "lin"),
              (26, rise.aim(72), "out"), (30, over.aim(-125)), (32, over.aim(-50), "in"), (34, over.aim(22), "lin"),
              (37, over.aim(32), "out"), (40, over.aim(32)), (42, Aim((-0.55, 0.0, -0.84))),
              (45, Aim((-0.88, -0.25, 0.4))), (48, BASE)])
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
    arm(c, "right", [(0, R0), (6, At((-11, 23, -4), (-30, 0, 15, -40))), (12, At((-8.5, 25, 3), (-20, 0, 20, -100))),
                     (14, At((-7, 26.5, -6), (-50, 0, 10, -60)), "in"), (16, At((-3, 27, -16), (-80, 0, -5, 0)), "lin"),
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
    legs(c, hip=T((0, Z), (10, (0, -2.6, 0.4)), (17, (0, 1.4, 0)), (20, (0, -0.4, -0.4), "in"), (22, (0, -3.2, -1.0), "lin"),
                  (30, (0, -3.0, -1.0)), (44, Z)))
    over, oc = Plane((0, 0, -1), (0, -1, 0)), (-6.5, 31, -2)   # over his right side: the guard clears the crown
    arm(c, "right", [(0, R0), (5, At((-10, 30, -6), (-70, 0, 15, -60))), (10, over.fist(oc, 11, -100, (-170, 0, 0, -60))),
                     (17, over.fist(oc, 12, -108, (-175, 0, 0, -50))), (20, over.fist(oc, 12, -30, (-130, 0, 0, -10)), "in"),
                     (22, over.fist(oc, 13, 38, (-70, 0, 0, 0)), "lin"), (30, over.fist(oc, 13, 38, (-70, 0, 0, 0))),
                     (35, At((-10, 28, -11), (-60, 0, 20, -10))), (40, HOME_FIST), (44, R0)])
    blade(c, [(0, BASE), (5, Aim((-0.7, 0.3, 0.65))), (10, over.aim(-140)), (17, over.aim(-155)), (20, over.aim(-60), "in"),
              (22, over.aim(35), "lin"), (30, over.aim(35)), (35, Aim((-0.6, -0.05, -0.8))), (40, HOME_BLADE), (44, BASE)])
    hilt(c, [(0, R0), (8, ((-150, 0, -10), (-50, 0, 0))), (32, ((-60, 0, 10), (-20, 0, 0))), (44, R0)], (8, 32),
         (-120, 0, 30, -40))
    return finish(c)


def anim_riposte_stance():
    """The riposte: both hands on the hilt, the blade upright before him through the whole window (8 to 37), its flat
    and its burning fuller to his foes; then the counter's flick, a cut down to his right, on the window's end (37)."""
    c = attack_clip("riposte_stance", 8, 30, 12)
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
    arm(c, "right", [(0, R0), (7, At((-12, 26, -2), (-40, 0, 30, -40))), (14, hz.fist(hc, 12, -125, (-50, 30, 60, -40))),
                     (16, hz.fist(hc, 13, -85, (-80, 0, 30, -10)), "in"), (17, hz.fist(hc, 13.5, -38, (-85, 0, 10, 0)), "lin"),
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
                     (20, At((-10, 23.5, 4.5), (25, 0, 25, -40))), (22, hz.fist(hc, 13, -80, (-80, 0, 30, -10)), "in"),
                     (23, hz.fist(hc, 13.5, -32, (-85, 0, 10, 0)), "lin"), (24, hz.fist(hc, 13, 15, (-85, 0, -20, 0)), "lin"), (26, At((5, 25, -10.5), (-70, 0, -50, -10)), "out"),
                     (31, rise.fist(rc, 12.5, -58, (-50, 0, -45, 0))), (32, rise.fist(rc, 10, -5, (-80, 0, -10, 0)), "in"),
                     (34, rise.fist(rc, 10, 45, (-120, 0, 15, -10)), "lin"), (36, rise.fist(rc, 10, 68, (-135, 0, 20, -20)), "out"),
                     (41, fore.fist(fc, 10, -125, (-150, 0, 10, -110))), (42, fore.fist(fc, 10, -40, (-120, 0, 10, -40)), "in"),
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
    """Ender (stage 2 only): the blade levelled like a lance, the fist drawn back by his chest, a thrust on each pulse
    (18, 30, 42, EnderRealm.LANCE_EVERY 12); the left hand forward, guiding; from his forward guard and back to it."""
    c = attack_clip("imperial_lance", 18, 26, 12, ends=(8, 48))
    level = Aim((0.02, 0.02, -1), (1, 0, 0))
    torso, hip, right, blades = [(0, Z), (14, (2, 20, 0))], [(0, Z), (14, (0, -1.3, 1.0))], [(0, R0)], [(0, BASE), (14, level)]
    back = At((-9, 28, 0.5), (-30, 0, 20, -100))
    right.append((14, back))
    for at in (18, 30, 42):
        torso += [(at - 2, (6, 8, 0), "in"), (at, (12, -12, 0), "lin"), (at + 2, (12, -14, 0), "out"), (at + 7, (2, 20, 0))]
        hip += [(at - 2, (0, -1.5, 0.3), "in"), (at, (0, -1.8, -1.4), "lin"), (at + 2, (0, -1.8, -1.5), "out"), (at + 7, (0, -1.3, 1.0))]
        right += [(at - 2, At((-7.8, 28.3, -6), (-60, 0, 10, -60)), "in"), (at, At((-5, 28.5, -16), (-85, 0, 0, 0)), "lin"),
                  (at + 2, At((-4.8, 28.5, -16.5), (-85, 0, 0, 0)), "out"), (at + 7, back)]
        blades += [(at - 2, level, "in"), (at, level, "lin"), (at + 2, level, "out"), (at + 7, level)]
    torso[-1], hip[-1], blades[-1] = (48, (4, 10, 0)), (48, (0, -1.4, 0.4)), (48, level)
    right[-1] = (48, At((-9, 27.5, -2.5), (-40, 0, 20, -90)))
    rots(c, {"torso": torso + [(56, Z)],
             "neck": [(0, Z), (14, (-4, -14, 0)), (44, (-4, -10, 0)), (56, Z)]})
    legs(c, hip=T(*(hip + [(56, Z)])))
    arm(c, "right", right + [(56, R0)])
    blade(c, blades + [(56, BASE)])
    arm(c, "left", [(0, R0), (14, ((-70, 0, -14), (-20, 0, 0))), (44, ((-70, 0, -14), (-20, 0, 0))), (56, R0)])
    return finish(c)


def anim_starfall():
    """Stars (stage 3 only): the blade raised to the sky through the whole fall, its flat and burning fuller to his foes,
    the left hand open and raised; a push up on each wave (16, 30, 44, StarsRealm.STARFALL_EVERY 14)."""
    c = attack_clip("starfall", 16, 30, 12, ends=(8, 50))
    sky = Aim((0, 1, -0.04), (0, 0, -1))
    up, push = At((-10.5, 46, -1.5), (-170, 0, 15, -20)), At((-10.5, 47.3, -2), (-175, 0, 15, -10))
    right, blades, torso = [(0, R0), (12, up)], [(0, BASE), (12, sky)], [(0, Z), (12, (-10, 0, 0))]
    for at in (16, 30, 44):
        right += [(at, push, "out"), (at + 6, up)]
        blades += [(at, sky, "out"), (at + 6, sky)]
        torso += [(at, (-14, 0, 0), "out"), (at + 6, (-10, 0, 0))]
    right[-1], blades[-1], torso[-1] = (50, up), (50, sky), (50, (-10, 0, 0))
    rots(c, {"torso": torso + [(58, Z)], "neck": [(0, Z), (12, (12, 0, 0)), (50, (12, 0, 0)), (58, Z)]})
    legs(c, hip=T((0, Z), (12, (0, 0.4, 0)), (50, (0, 0.4, 0)), (58, Z)))
    arm(c, "right", right + [(58, R0)])
    blade(c, blades + [(58, BASE)])
    arm(c, "left", [(0, R0), (12, ((-120, 0, -40), (-20, 0, 0))), (50, ((-120, 0, -40), (-20, 0, 0))), (58, R0)])
    return finish(c)


def anim_star_crescent():
    """Stars (stage 3 only): the blade drawn across to his left (12), a crescent thrown out with a backhand sweep to his
    right on the impact (16), and caught on the upright blade as it returns (32), the catch pushing him back."""
    c = attack_clip("star_crescent", 16, 18, 12, ends=(6, 38))
    rots(c, {
        "torso": [(0, Z), (12, (4, -28, 0)), (14, (4, -12, 0), "in"), (16, (6, 20, 0), "lin"), (19, (6, 28, 0), "out"),
                  (28, (2, 10, 0)), (31, (0, 0, 0)), (32, (-6, 0, 0), "out"), (36, (-2, 0, 0)), (46, Z)],
        "neck": [(0, Z), (12, (-4, 16, 0)), (16, (-4, -12, 0), "lin"), (28, (-2, -6, 0)), (32, (4, 0, 0)), (46, Z)],
    })
    legs(c, hip=T((0, Z), (12, (0, -1.2, 0)), (16, (0, -1.4, -0.4), "lin"), (28, (0, -1.0, 0)), (32, (0, -1.2, 0.6), "out"),
                  (36, (0, -1.0, 0.3)), (46, Z)))
    hz, hc = Plane((0, -0.05, -1), (1, 0, 0)), (0, 28, -1)
    catch = Aim((-0.08, 0.96, -0.25), (0, 0, -1))
    arm(c, "right", [(0, R0), (7, At((-1, 30, -10.5), (-90, 0, -20, -40))), (12, At((4.5, 27, -8), (-70, 0, -60, -60))),
                     (14, At((6, 27.5, -11), (-80, 0, -50, -10)), "in"),
                     (16, hz.fist(hc, 13, -20, (-85, 0, 10, 0)), "lin"), (19, hz.fist(hc, 12, -62, (-75, 0, 30, 0)), "out"),
                     (28, At((-12, 28, -6), (-50, 0, 40, -20))), (31, At((-5, 29.5, -10.5), (-80, 0, -10, -80))),
                     (32, At((-5.5, 31, -9), (-90, 0, -10, -90)), "out"), (36, At((-5, 30, -10), (-85, 0, -10, -85))),
                     (46, R0)])
    blade(c, [(0, BASE), (7, Aim((0.3, 0.3, -0.9))), (12, hz.aim(120)), (14, hz.aim(70), "in"), (16, hz.aim(-25), "lin"),
              (19, hz.aim(-70), "out"),
              (28, hz.aim(-75)), (31, catch), (32, Aim((-0.08, 0.92, 0.1), (0, 0, -1)), "out"), (36, catch), (46, BASE)])
    arm(c, "left", [(0, R0), (12, ((20, 0, -10), (-30, 0, 0))), (16, ((-40, 0, -30), (-20, 0, 0)), "lin"),
                    (28, ((-20, 0, -20), (-30, 0, 0))), (36, ((-20, 0, -20), (-30, 0, 0))), (46, R0)])
    return finish(c)


def anim_void_grasp():
    """Void (stage 4 only): the left hand reaches out on the impact (12) and hauls (to 52), the body coiling as the blade
    is drawn back level past his right side, then the ring slash round him on the pull's end (52)."""
    c = attack_clip("void_grasp", 12, 42, 14, ends=(6, 58))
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
    arm(c, "left", [(0, R0), (10, At((6, 31, -13), (-80, 0, 10, -20))), (12, At((6.5, 31.5, -15), (-85, 0, 10, 0)), "out"),
                    (48, At((8.5, 26.5, -8.5), (-40, 0, 10, -80))), (52, ((30, 0, -20), (-20, 0, 0)), "lin"),
                    (58, ((30, 0, -20), (-20, 0, 0))), (68, R0)])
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
    arm(c, "right", [(0, R0), (8, At((-10, 34, -6), (-100, 0, 20, -60))), (16, over.fist(oc, 11.5, -100, (-170, 0, 0, -60))),
                     (18, over.fist(oc, 12, -30, (-130, 0, 0, -10)), "in"), (20, over.fist(oc, 13, 40, (-70, 0, 0, 0)), "lin"),
                     (26, over.fist(oc, 13, 40, (-70, 0, 0, 0))), (40, R0)])
    blade(c, [(0, BASE), (8, Aim((-0.6, 0.6, 0.5))), (16, over.aim(-135)), (18, over.aim(-50), "in"), (20, over.aim(37), "lin"),
              (26, over.aim(37)), (33, Aim((-0.75, -0.1, -0.65))), (40, BASE)])
    hilt(c, [(0, R0), (10, ((-150, 0, -10), (-50, 0, 0))), (28, ((-60, 0, 10), (-20, 0, 0))), (40, R0)], (10, 28),
         (-120, 0, 30, -40))
    return finish(c)


ATTACK_CLIPS = (anim_crown_combo, anim_ascendant_lunge, anim_verdict, anim_riposte_stance, anim_elemental_cascade,
                anim_elemental_wave, anim_blink_chain, anim_imperial_lance, anim_starfall, anim_star_crescent,
                anim_void_grasp, anim_void_rift)


# ------------------------------------------------------------------------------------------------ the 1.x clips kept

def _rest_blade(lift=0.0):
    """The blade as the rest pose holds it, in model space, its point raised by ``lift`` (a share of its length): an Aim
    that keeps it so while the arm moves."""
    m = rig().matrices({})["sword"][:3, :3]
    return Aim(m @ BLADE + np.array([0.0, lift, 0.0]), m @ FLAT)


def swing(a, period):
    return [(0.0, (a, 0, 0)), (period / 2, (-a, 0, 0)), (period, (a, 0, 0))]


def legacy_base():
    """Until his 2.0 loops and scenes replace them: the 1.x idle, walk, "phase" (every fallback chain's last resort, and
    the grounding pulse's) and death the placeholder had, on the tick grid as bosslib's 1.x clips are baked. The walk's
    sword arm swings less, the blade held as at rest; "phase" raises the blade to the sky with both arms and lowers it
    again past his right side: swung with the arm as it was, the blade went into the floor."""
    from bosslib import Clip as Clip1
    idle = Clip1("idle", 2.0, loop=True).pos("body", [(0.0, Z), (1.0, (0, -0.3, 0)), (2.0, Z)])
    walk = Clip1("walk", 1.0, loop=True)
    walk.rot("right_leg", swing(25, 1.0)).rot("left_leg", swing(-25, 1.0))
    walk.rot("right_arm", swing(-10, 1.0)).rot("left_arm", swing(20, 1.0))
    held = _rest_blade(0.08)
    blade(walk, [(0, held), (10, held), (20, held)])
    phase = Clip1("phase", 3.5)
    for s, nm in SIDES:   # raised a little out, so the hilt clears the crown
        phase.rot(f"{nm}_arm", [(0.0, Z), (1.0, M((-160, 0, -24), s)), (2.5, M((-160, 0, -24), s)), (3.5, Z)])
    sky = Aim((0, 1, -0.1), (0, 0, -1))
    blade(phase, [(0, BASE), (8, Aim((-0.55, 0.05, 0.83))), (20, sky), (50, sky), (56, Aim((-0.85, 0.5, -0.15))),
                  (63, Aim((-0.9, -0.05, 0.42))), (70, BASE)])
    death = Clip1("death", 7.0, loop="hold")
    death.rot("body", [(0.0, Z), (3.0, (25, 0, 0)), (7.0, (25, 0, 0))])
    death.pos("root", [(0.0, Z), (4.0, Z), (7.0, (0, -6, 0))])
    return [finish(idle), finish(walk), finish(phase), finish(death)]


def clips():
    """The 1.x idle, walk, "phase" and death (until his 2.0 loops and scenes replace them), and the twelve attacks made
    to his timings (the realm postures' blends from rest checked first)."""
    blend_check()
    return legacy_base() + [f() for f in ATTACK_CLIPS]
