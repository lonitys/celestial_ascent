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
its path. The written file is checked as GeckoLib plays it, by the export before it writes the file and by validate.py
on the committed one (``played_check``, on animkit.played's batches): every clip at 4 samples a clip tick
(``file_check``: the blade against the floor and his body, his cloth's corners against the floor), every seam between
clips (``blend_check``), the bake's own seams (``window_check``), his wings against his body in every clip that shows
them (``wing_check``: first_ascendant.wing_check) and Shadow Echo's left hand against his helm (``hand_check``:
first_ascendant.hand_check).

**Blends between clips.** GeckoLib blends from the frame last shown into the next clip's first frame, each Euler angle,
offset and scale lerped on its own (the same path at any blend length). ``blend_check`` checks, as the file plays: the
postures' blends (rest and each realm's, each realm's and the next one's); every frame of every loop into the first
frame of each clip that can start from it (his grounding pulse's ``PULSE`` too); every frame of every attack, of the
stagger and of ``PULSE`` into the first frame of each scene that can cut it, a realm skipped too; the scenes where their
own state ends them, into the idle and the walk; each attack's last ``lead`` + ``CUT_MARGIN`` ticks, and a frame at 30
frames a second before them (``LATE_FRAME``), into the loops of its realms and into a combo's next link. No blend may
take the blade below the floor or deeper than BODY_TOL into him, and one between postures or out of a loop or an
attack's end may sweep it at most SWEEP_MAX beyond its shortest turn. The postures' sword triples (``POSE``) clear all
of theirs. A cut lands mid-swing, which no single first frame clears from every frame of every attack: the death's and
the change into Ender's lift the blade (``DEATH_SWORD``, ``PHASE_OPEN``), which clears 37 of the 95 cut seams with the
realm changes', the break's and the stagger's own first frames. The other 58 the Java side pops instead of blending
(FirstAscendant.CUT_POPS, CelestialBoss.cutBlendTicks; exported to the timings, ``CUT_POPS`` here): every cut into the
stagger but the knight's Starfall's and the giant's, the pulse's, Wing Gale's, Crown Dive's and Shadow Echo's, and the
worst blend of them would have taken the blade 14.4 below the floor (Blink Chain into the stagger) and 6.2 into him
(the crescent into the stagger). His break's cuts and his ascended moves' cuts into the stagger and the death pop where
the check refuses them. So does an attack that ends early into a loop (the target lost), always, and the pulse at every
end (its clip outlasts it). What that leaves, not checked here:

- a pop, and a scene clip that runs up to 5 ticks ahead of the effects the server times to it, in those cuts only;
- a normal end blends from the frame the client shows as "main" takes over, which it judges by its own clock: a stop
  that arrives late shows a later frame, still in the end window, but below 30 frames a second a client can blend from
  up to a frame before the window (at 20 frames a second the Lunge into idle_p3 and walk_p3 then takes the blade 0.86
  into his body, 0.06 over BODY_TOL);
- a scene that ends on a client more than JITTER ticks before the server's tick blends from frames before its checked
  window (the stagger's and the realm changes' windows run to their clip's end, so a late end stays inside them; the
  intro's runs JITTER either way of its cut, so a later end misses it too);
- a command can end the fight in any realm or skip a realm (FirstAscendant.beginPhase jumps realms when enough of his
  health goes between two of his steps, which the per-hit cap keeps out of reach in survival): every cut of an attack,
  the stagger or the pulse into those scenes is checked and pops where it fails (Imperial Lance into the death would
  take the blade 5.46 below the floor), but the loops' blends into the scenes of a realm they skip are not, and some
  fail: idle_p3 and walk_p3 into the death take the blade 5.8 into his body and sweep it 94 and 97 degrees beyond its
  shortest turn, idle and walk into the death sweep it 32 and 35;
- a scene cut by a scene, which only a command reaches (his health set during a realm change starts the next at once,
  CelestialBoss.customServerAiStep; a kill past the break ends him in any scene, FirstAscendant.customServerAiStep), is
  neither checked nor popped (Java pops a cut into a scene only from an attack, the stagger or the pulse), and some
  fail: phase2 into phase4 takes the blade 5.74 into his body, phase3 into the death 5.75, phase4 into the death 5.73,
  the intro into phase4 2.21, phase3 into phase4 0.82 (just over BODY_TOL); the intro into phase2, phase3 and the death,
  phase2 into phase3 and phase2 into the death clear;
- the bake's own seams (a switch of Euler triple between two keys 0.1 to 0.4 ms apart, ``window_check``) show the blade
  off its path in a frame that lands inside one: up to 174 degrees in phase4 (clip tick 45.56), 130 in Void Grasp, 119 in
  the riposte, 72 in the Verdict, under 15 elsewhere. ``window_check`` holds each to what the bake makes: at most
  euler.SEAM (0.4 ms) wide, and at most euler.TURN_SEAM (0.1 ms) where it shows the bone or the blade more than
  euler.SEAM_MAX (20 degrees) off, as the four above do. So a play shows one in a single frame at most (below 2500
  frames a second), and each play of those four shows it with a chance of 0.1 ms in a frame: 0.6 % at 60 frames a
  second, 1.4 % at 144. Per fight that adds up, because the Verdict and the riposte play in every realm and Void Grasp
  all through the Void realm, each at most once per its cooldown (140, 200 and 160 ticks): over the 12 000 ticks his
  provisional row targets for a fight (the Void realm a quarter of B3a's), that is at most some 85, 60 and 20 plays, so
  about one such frame a fight at 60 frames a second and two or three at 144 (fewer in a real fight, where his other
  moves take their turns), against phase4's once a fight;
- a trigger that replaces a running attack clip never happens for him (his rules start an attack only when he is free,
  and a combo goes on only at its links' normal ends, which are checked).

**His ascended form** (B3b; stage index 4). He flies: ``POSE[4]`` is the Void realm's guard without its crouch (its upper
body exactly ``POSE[3]``'s, so his loops blend into the stagger, the pulse and the death as idle_p4's do), his feet hang
(``HOVER_FEET``, carried with his pelvis, ``hover_feet``) in every clip of stage 5, and those clips are checked as a
flier's (``airborne``, ``floor_until``, ``floors``): the floor under him is not the model's but an island's, at least
``FinaleMotion.FLIGHT_FLOOR`` blocks below his feet (``FLOOR_AIR``, his timings' "flight_floor" at the giant's scale:
Crown Dive lands that low), and neither the blade nor his cloth may go through it; the blade's depth in his body and a
blend's sweep are checked as everywhere. The break (``phase5``, 140 ticks) leaves the floor with the lift and is
checked against the model's floor to ``GROUND_UNTIL``; a seam is checked against the floor under its source frame. The
death is a flier's too, his feet hanging from its first frame.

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
from animkit import played as pl
from animkit import rig as rk
from animkit import timings
from animkit.clip import Clip, Track, ease
from animkit.rig import tk
from first_ascendant import BLADE_BONE, GRIP, REALMS, REST

NAME = "first_ascendant"
TAU = 2 * math.pi
# The bones his clips spin on purpose, which animkit.euler.check spares (bosslib.spins_of): none.
SPINS = ()
TIMINGS = timings.load(NAME)
SIDES = ((-1, "right"), (1, "left"))
_RIG = {}

# The sword's bones: its hilt (``sword``) and its blade, a child of it with no turn and the sword's pivot (first_ascendant's
# ``BLADE_BONE``, the bone the Elements realm tints). Every check of the sword measures both, in this order, so it sees
# the same boxes in the same order as when they were one bone.
SWORD_BONES = ("sword", BLADE_BONE)
# anim_check's bone groups (python tools/art/animkit/check.py first_ascendant): the sword is a group of its own.
CHECK = {
    "groups": {
        "trunk": ("body", "torso", "neck", "head", "plate_chest", "plate_back"),
        "r_arm": ("right_arm", "right_forearm", "right_hand"),
        "l_arm": ("left_arm", "left_forearm", "left_hand"),
        "r_leg": ("right_leg", "right_shin", "right_foot"),
        "l_leg": ("left_leg", "left_shin", "left_foot"),
        "sword": SWORD_BONES,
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

# The realm postures (stage index 0 to 3) and his ascended guard (4). hip, body: the pelvis's offset and lean (through
# the legs); torso, neck, arm, fore (the sword arm; the left one mirrored, at half), sword: rotations on top of the
# rest; knee: the knees out. Over his rest grip (the blade low, sloping back past his right foot): Ender's fist before
# his belly, the blade pointing forward and up at his foe; Stars' fist high by his right shoulder, the blade standing up
# behind it; Void's fist out to his right, the blade pointing out, level and a little forward. GeckoLib blends from one
# posture to another by turning each Euler angle on its own (``POSTURE_BLENDS``: rest and each realm's, a realm's and
# the next one's; and from every frame of a realm's loops into the clips that start from it), so the triple of each
# sword turn decides the blade's path. Each is one whose blends keep the blade above the floor and out of his body and
# sweep it at most SWEEP_MAX beyond its shortest turn (``blend_check``), with the blade rolled about its own length to
# find one: Ender's flats face his right and up, its edges up and down (Ender and Stars on the other Euler branch from
# the rest grip's, so the change into Ender turns the blade in his fist to the lock on the way, ``lock_aim``); Stars'
# flats face his sides, the edges front and back; Void's face back and up, the edges up and forward.
POSE = {
    0: dict(hip=(0, 0, 0), body=(0, 0, 0), torso=(0, 0, 0), neck=(0, 0, 0), arm=(0, 0, 0), fore=(0, 0, 0), sword=(0, 0, 0),
            knee=0.0),
    1: dict(hip=(0, -0.8, 0), body=(2, 0, 0), torso=(3, 0, 0), neck=(-3, 0, 0), arm=(-1, -2, -26), fore=(-50, 0, 0),
            sword=(-13.6, -154.2, -101.4), knee=2.0),
    2: dict(hip=(0, -0.4, 0), body=(-1, 0, 0), torso=(-3, 0, 0), neck=(2, 0, 0), arm=(-32, 2, -31), fore=(-118, 0, 0),
            sword=(-4.8, -234.2, -24.1), knee=1.0),
    3: dict(hip=(0, -1.8, 0.3), body=(4, 0, 0), torso=(6, 0, 0), neck=(-6, 0, 0), arm=(28, 0, 29), fore=(-62, 0, 0),
            sword=(-11.1, -56.9, -61.8), knee=5.0),
    # his ascended guard: the Void realm's upper body, held in the air without its crouch
    4: dict(hip=(0, 0, 0), body=(4, 0, 0), torso=(6, 0, 0), neck=(-6, 0, 0), arm=(28, 0, 29), fore=(-62, 0, 0),
            sword=(-11.1, -56.9, -61.8), knee=0.0),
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


def hold_guard(c):
    """A stage-5 attack keeps his ascended guard under its own keys: the stage pose's fade (``stage_base``, by the clip's
    ``ends``) filled back in, so ``POSE[4]`` stays whole through the clip and the keys (``R0``, ``BASE``: the guard) ride
    on it. Its first and last frames are then idle_p5's (with ``hover_feet``)."""
    posed(c, 4, lambda t: 1 - c.stage_w(t))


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


# His feet in the air (stage 5): drawn up and back, the knees bent a little, the toes pointed (ankle offsets from where
# the feet stand, model units: +y up, +z behind him; the foot's turn, its x tipping the toes down), the right a little
# higher. A clip of stage 5 hangs them from its first frame (``hover_feet``), so every one of them starts and ends on
# idle_p5's.
HOVER_FEET = {"right": ((0.0, 2.4, 2.2), (30.0, 0.0, 0.0)), "left": ((0.0, 1.2, 1.0), (22.0, 0.0, 0.0))}


def hover_feet(w=None, follow=None):
    """``legs``' feet for a flier: HOVER_FEET weighted by w(t) (authored seconds; None: in full), carried with the pelvis
    by follow(t) (its offset, the same weight: nothing holds his feet in the air, they hang from him)."""
    w = w or (lambda t: 1.0)
    follow = follow or (lambda t: (0.0, 0.0, 0.0))

    def f(t):
        k, d = w(t), np.asarray(follow(t), float)
        return {nm: (tuple((np.asarray(off, float) + d) * k), tuple(float(e) * k for e in eul))
                for nm, (off, eul) in HOVER_FEET.items()}
    return f


# His wings (``b3b_wing_*``, shown in stage 5) are keyed for the right one, ``M`` mirroring the left: a positive y swings
# a wing back behind him, a negative one forward; a positive z raises its tip, a negative one lowers it.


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


def other_branch(p):
    """Whether realm ``p``'s sword triple (POSE) is on the other Euler branch from the rest grip's (the sword's own y turn,
    with its rest, beyond +-90): a clip from one to the other must change branch on the way (``lock_aim``)."""
    y = (float(POSE[p]["sword"][1] + SWORD_REST[1]) + 180.0) % 360.0 - 180.0
    return abs(y) > 90.0


def lock_aim(c, tick, d):
    """An Aim at a key that turns the sword in the fist to the lock (its own y turn at +-90: its edges along the fist's z
    axis), where its two Euler branches meet, so a clip between postures on different branches changes branch there
    unseen (animkit.euler.settle seams it at the lock): the blade along ``d`` turned into the plane across the fist's z
    axis, its flats facing across that plane. Write the arm first."""
    hz = _hand(c, tk(tick))[:, 2]
    d = unit(d)
    d = unit(d - np.dot(d, hz) * hz)
    return Aim(d, np.cross(hz, d))


# ------------------------------------------------------------------------------------------------ the checks

# How far any corner of the sword's boxes may go below the floor (model pixels): not at all.
FLOOR = 0.0
# How deep the blade may sink into his trunk, head or legs (model pixels, oriented-box depth): the guard brushing a plate.
BODY_TOL = 0.8
# What the blade must keep out of: his trunk, head and crown, his plates (the pauldrons and tassets too) and his legs. The
# left fist may take the hilt (``hilt``). The cape and the tabard are planes without thickness, which the oriented-box
# depth cannot measure: the blade is not checked against them.
BODY = ("body", "torso", "neck", "head", "crown", "plate_chest", "plate_back", "right_pauldron", "left_pauldron",
        "right_tasset", "left_tasset", "right_leg", "right_shin", "right_foot", "left_leg", "left_shin", "left_foot")
# His cloth. Its planes still have corners, and none may go below the floor (animkit.check's ground check: nothing but a
# sole below y 0).
CLOTH = ("cape", "cape_low", "tabard")
CLOTH_FLOOR = 0.0
# How far a blend between two clips may turn the blade beyond the shortest turn between its ends (degrees): GeckoLib
# turns each Euler angle on its own, and a sword triple whose blends clear the floor can still whip the two-block blade
# most of a circle round him.
SWEEP_MAX = 30.0
# Stage 5: he flies (B3b decision H). The clips that play only in the air (``airborne``: his stage-5 loops, the death,
# he dies in his ascended form, and every attack clip that runs only in stage 5) have no floor under his feet, but an
# island's below them: his flight's bounds hold his feet FinaleMotion.FLIGHT_FLOOR blocks over the islands at the least
# (the timings' "flight_floor"), and Crown Dive lands him exactly that high. At the giant's scale (the timings'
# "stage_size" of stage 5) that is FLOOR_AIR model pixels below the model's floor, which neither his blade nor his cloth
# may go through. The break leaves the floor with its lift: checked against the model's floor to clip tick GROUND_UNTIL
# (it clears it at every tick: the entry exempts nothing that would fail, and keeps a refinement of the frames the lift
# has barely raised him in honest), against FLOOR_AIR after.
AIRBORNE_LOOPS = ("idle_p5", "walk_p5")
GROUND_UNTIL = {"phase5": 10}
FLOOR_AIR = -TIMINGS.point("flight_floor")[0] * 16 / TIMINGS.point("stage_size")[4]
CLOTH_FLOOR_AIR = FLOOR_AIR


def airborne(name):
    """Whether clip ``name`` plays only in the air: his stage-5 loops, the death, an attack clip of stage 5 only."""
    if name in AIRBORNE_LOOPS or name == "death":
        return True
    a = TIMINGS.attack_for_clip(name)
    return a is not None and a.min_stage == 5


def floor_until(name):
    """The clip ticks of ``name`` that have the model's floor under him (from 0): all of a clip played on the ground,
    none of an airborne one, the break's to GROUND_UNTIL."""
    if name in GROUND_UNTIL:
        return GROUND_UNTIL[name]
    return 0.0 if airborne(name) else math.inf


def floors(name, ticks, cloth=False):
    """Per clip tick of ``name`` (``ticks``), the height the blade's lowest corner (``cloth``: his cloth's) must keep:
    the model's floor (FLOOR, CLOTH_FLOOR) while he stands on it (``floor_until``), a flier's (FLOOR_AIR,
    CLOTH_FLOOR_AIR) after."""
    ground = np.asarray(ticks, float) < floor_until(name)
    return np.where(ground, CLOTH_FLOOR if cloth else FLOOR, CLOTH_FLOOR_AIR if cloth else FLOOR_AIR)


# The cut seams the Java side pops instead of blending (FirstAscendant.CUT_POPS, the timings' "cutPops"): {cut clip (an
# attack's, the stagger, the grounding pulse's PULSE): (scene clips)}.
CUT_POPS = {clip: tuple(scenes) for clip, scenes in TIMINGS.data.get("cutPops", {}).items()}
# An attack clip within this many ticks of its content's end counts as played out when "main" takes over, which then blends
# from it at its full length (CelestialBoss.CUT_MARGIN, the timings' "cutMargin"). The client judges by its own clock (how
# long "main" stood aside), so the frames it blends from are the clip's last lead + CUT_MARGIN ticks, and up to a render
# frame before them: GeckoLib starts the clip's own tick on the first frame past its blend, so the clip shows that much
# less than the time judged. The end windows open LATE_FRAME earlier (ticks: a frame at 30 frames a second).
CUT_MARGIN = TIMINGS.data["cutMargin"]
LATE_FRAME = 20 / 30
# The clip his grounding pulse plays (BossAi.GROUNDING_PULSE, the AI's anti-air answer for a boss with no such move of its
# own: "attack.grounding_pulse", else "phase", CelestialBoss.animationChain; he has no clip of his own for it). Any of his
# loops can start it; the stagger, any realm change and the death can cut it at any frame (the clip outlasts the pulse,
# whose stop can arrive late); its normal end always pops into the loop (cut short of its clip).
PULSE = "phase"
# Ticks either way that a scene's end may reach a client off the server's tick (the network): its clip is cut that much
# earlier or later.
JITTER = 2
# The checks measure many poses at once (animkit.played: GeckoLib's sampling, blends and the bones' frames in batches, held
# to geo_preview and animkit.check by its tests).
def _kin():
    """The kinematics of the sword (SWORD_BONES), BODY and CLOTH (and their ancestors)."""
    if "kin" not in _RIG:
        _RIG["kin"] = pl.Kin(gp, rig().geo, SWORD_BONES + BODY + CLOTH)
    return _RIG["kin"]


def _measure(batch, n, blade=False):
    """Per pose of a batch of n: the lowest corner of the sword's boxes, its deepest overlap with BODY (animkit.check's
    depth), and with ``blade`` the blade's direction."""
    k = _kin()
    F = k.frames(batch, n)
    low = np.min(np.stack([k.lowest(F, b) for b in SWORD_BONES]), 0)
    deep = pl.deepest(*k.boxes(F, SWORD_BONES), *k.boxes(F, BODY))
    return (low, deep, k.direction(F, "sword", BLADE)) if blade else (low, deep)


def _cloth_low(batch, n):
    """Per pose of a batch of n, the lowest corner of his cloth's planes (CLOTH's bones together)."""
    k = _kin()
    F = k.frames(batch, n)
    return np.min(np.stack([k.lowest(F, b) for b in CLOTH]), 0)


def _low_and_deep(poses):
    """The lowest corner of the sword's boxes and its deepest overlap with his body, for each of ``poses``."""
    return _measure(pl.stack(poses), len(poses))


def _played(anim):
    """A baked clip as GeckoLib plays it (animkit.played.Played)."""
    return pl.Played(gp, anim)


def _seam(PA, m, pb, steps=20):
    """Each of m sources (a batch) blended into pb as GeckoLib blends (animkit.played.seam): the lowest corner of the
    sword's boxes along its blend, the deepest overlap with his body, and how far the blade's path exceeds the direct
    turn between its ends (degrees)."""
    return pl.seam(PA, m, pb, lambda B, n: _measure(B, n, blade=True), steps)


def _authored(c, step):
    """The clip's poses every ``step`` ticks of its authored length (kept on the clip): (ticks, lowest, deepest)."""
    key = f"_samples_{step}"
    if key not in c.__dict__:
        end = euler.authored_end(c) / 0.05
        ticks = [min(i * step, end) for i in range(int(math.ceil(end / step)) + 1)]
        low, deep = _low_and_deep([rk.clip_pose(c, tk(k)) for k in ticks])
        c.__dict__[key] = (ticks, low, deep)
    return c.__dict__[key]


def blade_check(c, step=0.5):
    """Refuses a clip whose blade goes below the floor under him (``floors``: the model's, or a flier's) at any sample
    (every ``step`` ticks of its authored length). Keeps the worst as the height over that floor."""
    ticks, low, _ = _authored(c, step)
    low = np.asarray(low) - floors(c.name, ticks)
    i = int(np.argmin(low))
    worst = (float(low[i]), ticks[i])
    if STRICT:
        assert worst[0] >= -1e-6, f"{c.name}: the blade goes {-worst[0]:.2f} into the floor at tick {worst[1]:g}"
    c.blade_low = worst
    return worst


def body_check(c, step=0.5):
    """Refuses a clip whose blade sinks deeper than ``BODY_TOL`` into his trunk, head or legs at any sample (every
    ``step`` ticks; oriented-box depth, animkit.check)."""
    ticks, _, deep = _authored(c, step)
    i = int(np.argmax(deep))
    worst = (float(deep[i]), ticks[i])
    if STRICT:
        assert worst[0] <= BODY_TOL, f"{c.name}: the blade goes {worst[0]:.2f} into his body at tick {worst[1]:g}"
    c.body_depth = worst
    return worst


def _blend_check(label, a, b, steps=20):
    """GeckoLib's blend between two poses ({bone: {channel: vec}}): refuses one that takes the blade below the floor or
    into his body at any of ``steps`` points along it, or sweeps it more than SWEEP_MAX beyond its shortest turn.
    Returns (lowest, deepest, sweep)."""
    low, deep, sweep = (float(x[0]) for x in _seam(pl.stack([a]), 1, b, steps))
    assert not STRICT or (low >= FLOOR - 1e-6 and deep <= BODY_TOL and sweep <= SWEEP_MAX), (
        f"{label}: the blend takes the blade {low:.2f} over the floor, {deep:.2f} into his body, and sweeps it "
        f"{sweep:.0f} degrees beyond its shortest turn")
    return low, deep, sweep


def posture(p):
    """Realm ``p``'s posture as a pose (the first frame of its loops)."""
    c = Clip(f"POSE[{p}]", 0.05)
    posed(c, p)
    legs(c)
    return rk.clip_pose(c, 0.0)


# The postures GeckoLib blends between, one Euler angle at a time: rest (the Elements posture) and each realm's (a base-kit
# attack, the stagger and the death start and end at rest), and each realm's and the next one's (at tier III his loops
# carry his realm's posture while the next realm's moves, which he borrows, start and end on theirs).
POSTURE_BLENDS = ((0, 1), (0, 2), (0, 3), (1, 2), (2, 3), (0, 4), (3, 4))
IDLE_NAMES = ("idle", "idle_p2", "idle_p3", "idle_p4", "idle_p5")
WALK_NAMES = ("walk", "walk_p2", "walk_p3", "walk_p4", "walk_p5")


def realms_of(attack):
    """The stage indexes (0 to 4: the realm phases and his ascended form) an attack can run in: those it is allowed in
    and, at tier III, those whose earlier moves borrow it, as Java decides (FirstAscendant.drawPhase, exported next to
    the cut pops as the timings' "tierThreeStages": TimingsTests.timingsFilesAreCurrent fails while the file is stale)."""
    return sorted(s - 1 for s in TIMINGS.data["tierThreeStages"][attack.clip] if s <= 5)


def scene_out(r):
    """The scene that ends stage index ``r``: the realm change into the next (``phase2`` to ``phase4``), from the Void
    realm his break (``phase5``), in his ascended form the death."""
    return f"phase{r + 2}" if r < 4 else "death"


def scenes_after(r):
    """Every scene that can end stage index ``r``: ``scene_out(r)`` and, a stage skipped, every later stage change and
    the death (a command can end the fight anywhere, and FirstAscendant.beginPhase jumps stages when enough of his health
    goes between two of his steps)."""
    return [scene_out(q) for q in range(r, 5)]


def _cut_tick(scene, mode, clip_ticks, stage=None):
    """The clip tick a scene's clip shows on its state's last tick (animkit.timings.clip_tick: the state reaches the
    client a tick late, "main" blends into the clip's first frame, and the clip plays at the scene's speed). ``stage``:
    the stage a transition goes into (his break is a scene of its own length, ``transitionByStage``)."""
    length = TIMINGS.transition(stage, mode) if scene == "transition" and stage is not None else TIMINGS.scene(scene, mode)
    return TIMINGS.clip_tick(scene, mode, length, clip_ticks, stage=stage)


def seams(anims):
    """Every seam GeckoLib can blend across in the written file (``anims``: name -> baked animation) but a loop's into the
    scenes of a realm it skips: [(kind, from clip, (from tick, to tick) or None for every tick, into clip, sweep
    checked)]. The Java side pops the cut seams in ``CUT_POPS`` (CelestialBoss.cutBlendTicks) and every early end of an
    attack, and every end of the grounding pulse, into a loop: those are not here."""
    out = []
    attacks = {a.clip: a for a in TIMINGS.attacks if a.clip in anims}
    first_realm = {n: min(realms_of(a)) for n, a in attacks.items()}
    first_realm.update({PULSE: 0, "stagger": 0})
    end = lambda clip: (anims[clip]["animation_length"] * 20 - TIMINGS.lead_attack - CUT_MARGIN - LATE_FRAME,
                        anims[clip]["animation_length"] * 20)
    for r in range(5):
        starts = [n for n, a in attacks.items() if r in realms_of(a)] + [PULSE]
        for loop, other in ((IDLE_NAMES[r], WALK_NAMES[r]), (WALK_NAMES[r], IDLE_NAMES[r])):
            for into in starts + ["stagger", scene_out(r), other]:
                out.append(("loop", loop, None, into, True))
    for name, r0 in first_realm.items():
        for into in ([] if name == "stagger" else ["stagger"]) + scenes_after(r0):
            if into not in CUT_POPS.get(name, ()):
                out.append(("cut", name, None, into, False))
    for name, a in attacks.items():
        for r in realms_of(a):
            for loop in (IDLE_NAMES[r], WALK_NAMES[r]):
                out.append(("end", name, end(name), loop, True))
    for q in (1, 2, 3, 4):
        L = anims[f"phase{q + 1}"]["animation_length"] * 20
        for loop in (IDLE_NAMES[q], WALK_NAMES[q]):
            out.append(("end", f"phase{q + 1}", (_cut_tick("transition", "plain", L, q + 1) - JITTER, L), loop, False))
    # the stagger's to its clip's end: one a cut popped into starts its clip a blend early, so it ends later in the clip
    L = anims["stagger"]["animation_length"] * 20
    for r in range(5):
        for loop in (IDLE_NAMES[r], WALK_NAMES[r]):
            out.append(("end", "stagger", (_cut_tick("stagger", None, L) - JITTER, L), loop, False))
    for mode in ("veteran", "cinematic"):
        cut = _cut_tick("intro", mode, anims["intro"]["animation_length"] * 20)
        for loop in (IDLE_NAMES[0], WALK_NAMES[0]):
            out.append(("end", "intro", (cut - JITTER, cut + JITTER + 1), loop, False))
    for combo in TIMINGS.data["combos"]:
        clips = [TIMINGS.attack(i).clip for i in combo["links"]]
        for a, b in zip(clips, clips[1:]):
            out.append(("end", a, end(a), b, True))
    return out


def blend_check(anims=None, per_tick=4, steps=20):
    """GeckoLib's blends between clips, as it plays them: from the frame last shown into the next clip's first frame, each
    Euler angle, offset and scale lerped linearly on its own (AnimationController's TRANSITIONING: the same path at any
    blend length, animkit.played.blends). Refuses a blend that takes the blade below the floor (under its source frame,
    ``floors``) or deeper than BODY_TOL into his body, or sweeps it more than SWEEP_MAX beyond its shortest turn:

    - the postures (``POSTURE_BLENDS``, both ways alike), from POSE: the triple of each sword turn decides the path, so
      each is the one of its rotation's Euler triples that clears them all;
    - with ``anims`` (the written file), every seam of ``seams``, each source clip at ``per_tick`` frames a clip tick:
      every frame of each loop into the first frame of every clip that can start from it (the attacks of its realm, the
      next realm's it borrows at tier III, the grounding pulse's ``PULSE``, the stagger, the realm change or the death,
      the realm's other loop); every frame of each attack, of the stagger and of ``PULSE`` into the first frame of each
      scene that can cut it (the stagger, and from the first realm it runs in on every realm change and the death, a
      realm skipped too), but the cut seams the Java side pops (``CUT_POPS``); the scenes where their own state ends
      them, into the idle and the walk (the stagger's to its clip's end); each attack's end (its last ``lead`` +
      ``CUT_MARGIN`` clip ticks, and ``LATE_FRAME`` before them) into the loops of every realm it runs in, and into a
      combo's next link. The sweep is checked where the blend runs its full length between two postures (the loops'
      seams and the ends); a cut seam lands anywhere mid-swing.

    Returns [(kind, from, into, lowest over its floor, its tick, deepest, its tick, sweep, its tick, failed)]."""
    rows = []
    for p, q in POSTURE_BLENDS:
        label = f"POSE[{p}] to POSE[{q}]"
        low, deep, sweep = _blend_check(label, posture(p), posture(q), steps)
        rows.append(("pose", f"POSE[{p}]", f"POSE[{q}]", low, 0.0, deep, 0.0, sweep, 0.0,
                     low < FLOOR - 1e-6 or deep > BODY_TOL or sweep > SWEEP_MAX))
    if anims is None:
        return rows
    played = {n: _played(a) for n, a in anims.items()}
    first = {n: pl.one(p.at([0.0]), 0) for n, p in played.items()}
    for kind, src, window, into, sweep_on in seams(anims):
        ticks, PA = played[src].frames(per_tick, *(window or (0.0,)))
        low, deep, sweep = _seam(PA, len(ticks), first[into], steps)
        low = low - floors(src, ticks)   # over the floor under the source frame: the model's, or a flier's
        i, j, k = int(np.argmin(low)), int(np.argmax(deep)), int(np.argmax(sweep))
        sw = float(sweep[k]) if sweep_on else 0.0
        bad = low[i] < -1e-6 or deep[j] > BODY_TOL or sw > SWEEP_MAX
        rows.append((kind, src, into, float(low[i]), float(ticks[i]), float(deep[j]), float(ticks[j]), sw,
                     float(ticks[k]), bool(bad)))
    bad = [r for r in rows if r[-1]]
    assert not STRICT or not bad, "GeckoLib's blends take the blade into the floor or his body, or whip it round: " + "; ".join(
        f"{r[0]} {r[1]} (clip tick {r[4]:g}) to {r[2]}: lowest {r[3]:.2f}, {r[5]:.2f} deep (tick {r[6]:g}), sweep {r[7]:.0f}"
        for r in bad)
    return rows


def scene_blend_check(intro):
    """The intro's own seam from the bind pose (he appears in it) into its first frame; the rest of the scenes' seams are
    ``blend_check``'s, on the written file."""
    _blend_check("the bind pose to the intro", {}, rk.clip_pose(intro, 0.0))


def file_check(anims, per_tick=4):
    """The clips as GeckoLib plays them: every clip of the written file (``anims``: name -> baked animation, lead and
    finer samples in it) sampled ``per_tick`` times a clip tick, each Euler angle lerped between its keys as GeckoLib does
    (geo_preview.sample_anim). Refuses a clip whose blade goes below the floor under him (``floors``: the model's, or a
    flier's) or deeper than ``BODY_TOL`` into his body anywhere, or one of whose cloth corners goes below its floor;
    returns {name: (lowest over its floor, its clip tick, deepest, its clip tick, lowest cloth corner over its floor,
    its clip tick)}."""
    out, bad = {}, []
    for name, anim in anims.items():
        ticks, B = _played(anim).frames(per_tick)
        low, deep = _measure(B, len(ticks))
        cloth = _cloth_low(B, len(ticks))
        low, cloth = low - floors(name, ticks), cloth - floors(name, ticks, cloth=True)
        i, j, k = int(np.argmin(low)), int(np.argmax(deep)), int(np.argmin(cloth))
        out[name] = (float(low[i]), float(ticks[i]), float(deep[j]), float(ticks[j]), float(cloth[k]), float(ticks[k]))
        if low[i] < -1e-6 or deep[j] > BODY_TOL or cloth[k] < -1e-6:
            bad.append(f"{name}: lowest {low[i]:.2f} (clip tick {ticks[i]:g}), {deep[j]:.2f} into his body (clip tick "
                       f"{ticks[j]:g}), cloth {cloth[k]:.2f} (clip tick {ticks[k]:g})")
    assert not STRICT or not bad, "as GeckoLib plays the file, the blade goes into the floor or his body: " + "; ".join(bad)
    return out


# Slack (seconds) on a seam window's width for the file's 4-decimal key times (``window_wide``): far under their 0.1 ms.
WINDOW_SLACK = 1e-6


def window_wide(t0, t1, shows, blade_off):
    """Whether a seam window (clip seconds, what the bone and the blade show turned within it) is wider than the bake
    makes one (animkit.euler.settle): wider than euler.SEAM, or, showing the bone or the blade more than euler.SEAM_MAX
    off, wider than euler.TURN_SEAM."""
    w = t1 - t0
    return w > euler.SEAM + WINDOW_SLACK or (max(shows, blade_off) > euler.SEAM_MAX and w > euler.TURN_SEAM + WINDOW_SLACK)


def window_check(anims):
    """The bake's seams (animkit.euler.seam_windows: a switch of Euler triple between two neighbouring keys of a bone,
    its whole turns ``TURN_SEAM`` long, a switch of branch at a lock pass): GeckoLib lerps each angle across one, so a
    frame that lands inside its window shows the bone off its path. Refuses a window wider than the bake makes one
    (``window_wide``: euler.SEAM, or euler.TURN_SEAM for one that shows more than euler.SEAM_MAX; clip time, and a scene
    clip plays at its speed or faster): a play then shows a seam in one frame at most, in the share of plays the window
    is of a frame. Returns [(clip, bone, t0, t1, what the bone shows turned, what the blade shows turned off its path)]
    (degrees; the blade's direction in model space against its direction at the window's start)."""
    out, wide = [], []
    for name, bone, t0, t1, shows in euler.seam_windows({"animations": anims}, rig().rests()):
        times = t0 + (t1 - t0) * np.arange(17) / 16
        d = _measure(_played(anims[name]).at(times), len(times), blade=True)[2]
        blade_off = float(np.degrees(np.arccos(np.clip(d @ d[0], -1.0, 1.0))).max())
        out.append((name, bone, t0, t1, shows, blade_off))
        if window_wide(t0, t1, shows, blade_off):
            wide.append(f"{name} {bone}: a seam {1000 * (t1 - t0):.2f} ms wide at clip tick {20 * t0:.3f}, showing the "
                        f"bone {shows:.0f} and the blade {blade_off:.0f} degrees off")
    assert not STRICT or not wide, "seam windows wider than the bake makes them: " + "; ".join(wide)
    return out


# The last checks' results (``played_check``), for the model script's report.
PLAYED = {}


def wing_check(anims):
    """His wings against his body in the file ``anims`` (first_ascendant.wing_check), with the model's geometry and
    texture as written: his build writes both before the animation file, and validate.py reads the committed ones, so a
    hand edit of the committed file is caught too. Returns the check's report lines; refuses a failing file."""
    import json
    from PIL import Image
    import bosslib
    import first_ascendant
    paths = bosslib.asset_paths(NAME)
    with open(paths["geo"], encoding="utf-8") as f:
        geo = json.load(f)
    return first_ascendant.wing_check(geo, anims, np.asarray(Image.open(paths["tex"]).convert("RGBA")))


def hand_check(anims):
    """Shadow Echo's left hand against his helm in the file ``anims`` (first_ascendant.hand_check), with the model's
    geometry as written, as ``wing_check`` reads it. Returns the check's report line; refuses a hand that comes nearer."""
    import json
    import bosslib
    import first_ascendant
    with open(bosslib.asset_paths(NAME)["geo"], encoding="utf-8") as f:
        geo = json.load(f)
    return first_ascendant.hand_check(geo, anims)


def played_check(anims):
    """The written file's own checks, run by the export before it writes the file (bosslib.export_anims) and by
    validate.py on the committed one: ``file_check`` (every clip as played), ``blend_check`` (every seam between clips),
    ``window_check`` (the bake's seam windows), ``wing_check`` (his wings against his body) and ``hand_check`` (Shadow
    Echo's left hand against his helm). Refuses a failing file (STRICT); returns {"clips": file_check's, "blends":
    blend_check's, "windows": window_check's, "wings": wing_check's report, "hand": hand_check's, "failures": what fails,
    one line each (the wings' in one)}."""
    PLAYED["clips"] = file_check(anims)
    PLAYED["blends"] = blend_check(anims)
    PLAYED["windows"] = window_check(anims)
    PLAYED["failures"] = [
        f"{n}: as played, the blade goes {v[0]:.2f} over the floor (clip tick {v[1]:g}) and {v[2]:.2f} into his body (clip "
        f"tick {v[3]:g}), the cloth {v[4]:.2f} over the floor (clip tick {v[5]:g})"
        for n, v in PLAYED["clips"].items() if v[0] < -1e-6 or v[2] > BODY_TOL or v[4] < -1e-6]
    PLAYED["failures"] += [
        f"the {r[0]} seam {r[1]} (clip tick {r[4]:g}) to {r[2]}: the blend takes the blade {r[3]:.2f} over the floor, "
        f"{r[5]:.2f} into his body (clip tick {r[6]:g}), sweeps it {r[7]:.0f} degrees beyond its shortest turn"
        for r in PLAYED["blends"] if r[-1]]
    PLAYED["failures"] += [f"{w[0]} {w[1]}: a seam window {1000 * (w[3] - w[2]):.2f} ms wide (clip tick {20 * w[2]:.3f}), "
                           f"showing the bone {w[4]:.0f} and the blade {w[5]:.0f} degrees off"
                           for w in PLAYED["windows"] if window_wide(*w[2:6])]
    try:
        PLAYED["wings"] = wing_check(anims)
    except AssertionError as e:
        if STRICT:
            raise
        PLAYED["wings"] = []
        PLAYED["failures"].append(str(e))
    try:
        PLAYED["hand"] = hand_check(anims)
    except AssertionError as e:
        if STRICT:
            raise
        PLAYED["hand"] = []
        PLAYED["failures"].append(str(e))
    return dict(PLAYED)


def played_summary(played):
    """``played_check``'s results in a few lines: the worst clip as played (the blade's lowest corner and the cloth's,
    each over the floor under him, ``floors``; the blade's deepest into his body), the worst seam of each kind (the
    lowest, the deepest, the widest sweep), the pops, the bake's seam windows (the widest, and the one that shows the
    blade farthest off its path), the wings' report (``wing_check``) and the echo's hand (``hand_check``)."""
    clips, rows = played["clips"], played["blends"]
    low = min(clips.items(), key=lambda kv: kv[1][0])
    deep = max(clips.items(), key=lambda kv: kv[1][2])
    cloth = min(clips.items(), key=lambda kv: kv[1][4])
    out = [f"as played: blade lowest {low[1][0]:.2f} ({low[0]}), deepest {deep[1][2]:.2f} into his body ({deep[0]}), cloth "
           f"lowest {cloth[1][4]:.2f} ({cloth[0]})"]
    for kind in ("pose", "loop", "cut", "end"):
        rs = [r for r in rows if r[0] == kind]
        if not rs:
            continue
        lo, de, sw = min(rs, key=lambda r: r[3]), max(rs, key=lambda r: r[5]), max(rs, key=lambda r: r[7])
        out.append(f"blends, {kind} ({len(rs)}): lowest {lo[3]:.2f} ({lo[1]} to {lo[2]}), deepest {de[5]:.2f} ({de[1]} to "
                   f"{de[2]}), sweep {sw[7]:.0f} deg over the shortest ({sw[1]} to {sw[2]})")
    pops = sum(len(v) for v in CUT_POPS.values())
    out.append(f"cut seams popped (FirstAscendant.CUT_POPS): {pops}")
    ws = played.get("windows", [])
    if ws:
        w, v = max(ws, key=lambda x: x[3] - x[2]), max(ws, key=lambda x: x[5])
        out.append(f"seam windows ({len(ws)}): the widest {1000 * (w[3] - w[2]):.2f} ms ({w[0]} {w[1]}); the blade at most "
                   f"{v[5]:.0f} deg off its path inside one ({v[0]} {v[1]}, clip tick {20 * v[2]:.3f}), which a play at 60 "
                   f"frames a second shows in a frame {100 * 60 * (v[3] - v[2]):.2f} % of the time")
    return out + list(played.get("wings", [])) + list(played.get("hand", []))


# Whether the checks refuse a clip (a preview tool turns them off to see what it shows).
STRICT = True


# The sword's chain, root first: what GeckoLib lerps per Euler angle between two keys to place the blade
# (animkit.euler.sample_finer).
SWORD_CHAIN = ["body", "torso", "right_arm", "right_forearm", "right_hand", "sword"]


def finish(c, ends="both"):
    """Last in every clip: the solved leg rotations and the sword's turn settle onto the triples the clip's neighbours start
    from (animkit.euler: "both", "end" for the intro, "start" for the held death); the bake samples finer wherever
    GeckoLib's per-angle lerp between two keys would turn the blade off its path (a cut turns it up to 85 degrees in a
    tick), and the blade is checked against the floor and his body. ``played_check`` checks the file as baked."""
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
# The cuts' arcs (the fist's centres, model space): the forehand from high on his right (and its wind-up, forward of the
# sword arm's pauldron), the backhand rising to his right, Crown Strike's last cut straight down from overhead, the
# blade brought down over his right side so the guard clears the crown (the Verdict, Elemental Cascade, Void Rift), the
# level sweep's (and its draw, the pommel under the pauldron).
FORE_C, FORE_C_UP, RISE_C = (-3, 31, -2), (-3, 31, -4), (-3, 30, -2)
OVER_C, SLAM_C = (-6, 32, -2), (-6.5, 31, -2)
LEVEL_C, LEVEL_C_DRAW = (0, 29, 0), (0, 27, 0)


def anim_crown_combo():
    """Three strikes of the crown combo, at its impacts 14, 24 and 34 (FirstAscendant.STRIKE_EVERY 10), a step forward
    each: a forehand cut from high on his right down across to his left, a backhand rising from there up to his right,
    then straight down from overhead; the torso turns into each. Each cut accelerates into its impact (released two
    ticks before it) and follows through. The sword arm is home at the rest grip a tick before the clip's end (47), so
    the frames an end blends from into the Stars posture (``LATE_FRAME`` before the end window) keep the blade out of
    him."""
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
    fc, rc, oc = FORE_C, RISE_C, OVER_C
    arm(c, "right", [(0, R0),
                     (10, fore.fist(FORE_C_UP, 10, -120, (-150, 0, 10, -110))),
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
                     (44, HOME_FIST),
                     (47, R0), (48, R0)])
    blade(c, [(0, BASE), (10, fore.aim(-125)), (12, fore.aim(-40), "in"), (14, fore.aim(30), "lin"),
              (16, fore.aim(52), "out"), (20, rise.aim(-58)), (22, rise.aim(-5), "in"), (24, rise.aim(45), "lin"),
              (26, rise.aim(72), "out"), (30, over.aim(-125)), (32, over.aim(-50), "in"), (34, over.aim(22), "lin"),
              (37, over.aim(32), "out"), (40, over.aim(32)), (42, Aim((-0.55, 0.0, -0.84))),
              (44, HOME_BLADE), (47, BASE), (48, BASE)])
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
    behind him (17), and it comes down before him on the impact (22), its point at the floor as the ring goes out. The
    sword arm is home at the rest grip a tick before the clip's end (43), as in Crown Strike."""
    c = attack_clip("verdict", 22, 4, 18)
    rots(c, {
        "torso": [(0, Z), (10, (-6, 0, 0)), (17, (-12, 0, 0)), (20, (0, 0, 0), "in"), (22, (22, 0, 0), "lin"),
                  (30, (22, 0, 0)), (44, Z)],
        "neck": [(0, Z), (10, (4, 0, 0)), (17, (8, 0, 0)), (22, (-14, 0, 0), "lin"), (30, (-14, 0, 0)), (44, Z)],
    })
    legs(c, hip=T((0, Z), (10, (0, -1.9, 0.4)), (17, (0, 1.4, 0)), (20, (0, -0.4, -0.4), "in"), (22, (0, -3.2, -1.0), "lin"),
                  (30, (0, -3.0, -1.0)), (44, Z)))
    over, oc = Plane((0, 0, -1), (0, -1, 0)), SLAM_C
    arm(c, "right", [(0, R0), (5, At((-11.5, 30, -7.5), (-70, 0, 20, -60))), (10, over.fist(oc, 11, -100, (-170, 0, 0, -60))),
                     (17, over.fist(oc, 12, -108, (-175, 0, 0, -50))), (20, over.fist(oc, 11.4, -30, (-130, 0, 0, -10)), "in"),
                     (22, over.fist(oc, 13, 38, (-70, 0, 0, 0)), "lin"), (30, over.fist(oc, 13, 38, (-70, 0, 0, 0))),
                     (34, At((-10, 28, -11), (-60, 0, 20, -10))), (39, HOME_FIST), (43, R0), (44, R0)])
    blade(c, [(0, BASE), (5, Aim((-0.8, 0.25, 0.55))), (10, over.aim(-140)), (17, over.aim(-155)), (20, over.aim(-60), "in"),
              (22, over.aim(35), "lin"), (30, over.aim(35)), (34, Aim((-0.6, -0.05, -0.8))), (39, HOME_BLADE), (43, BASE),
              (44, BASE)])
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
    over, oc = Plane((0, 0, -1), (0, -1, 0)), SLAM_C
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
    hz, hc, hc_low = Plane((0, -0.1, -1), (1, 0, 0)), LEVEL_C, LEVEL_C_DRAW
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
    hc_draw = (0, 26.5, 0)   # the draw's arc, the pommel under the sword arm's pauldron (the wave's, a little lower)
    rise, rc = Plane((0, 0, -1), (-0.7, 0.7, 0)), RISE_C
    fore, fc = Plane((0, 0, -1), (0.7, -0.7, 0)), FORE_C
    arm(c, "right", [(0, R0), (5, At((-12, 26, -6), (-40, 0, 30, -40))), (10, At((-10.5, 24.5, 3.5), (20, 0, 25, -40))),
                     (20, At((-10, 23.5, 4.5), (25, 0, 25, -40))), (22, hz.fist(hc_draw, 13, -80, (-80, 0, 30, -10)), "in"),
                     (23, hz.fist(hc, 13.5, -32, (-85, 0, 10, 0)), "lin"), (24, hz.fist(hc, 13, 15, (-85, 0, -20, 0)), "lin"), (26, At((5, 25, -10.5), (-70, 0, -50, -10)), "out"),
                     (31, rise.fist(rc, 12.5, -58, (-50, 0, -45, 0))), (32, rise.fist(rc, 10, -5, (-80, 0, -10, 0)), "in"),
                     (34, rise.fist(rc, 10, 45, (-120, 0, 15, -10)), "lin"), (36, rise.fist(rc, 10, 68, (-135, 0, 20, -20)), "out"),
                     (41, fore.fist(FORE_C_UP, 10, -120, (-150, 0, 10, -110))), (42, fore.fist(fc, 10, -40, (-120, 0, 10, -40)), "in"),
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
              (35, Aim((-0.3, 0.72, 0.62), (0.2, 0.6, -0.75))), (40, Aim((-0.2, 0.9, 0.35), (0.93, 0.12, 0.35))), (46, BASE)])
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
                     (50, hz.fist(hc, 13.5, -85, (-80, 0, 30, -10)), "in"), (52, hz.fist(hc, 13.5, 5, (-85, 0, -20, 0)), "lin"),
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
    over, oc = Plane((0, 0, -1), (0, -1, 0)), SLAM_C
    arm(c, "right", [(0, R0), (8, At((-11.5, 34, -8), (-100, 0, 25, -60))), (12, At((-11, 40, -4.5), (-150, 0, 20, -50))),
                     (16, over.fist(oc, 11.5, -100, (-170, 0, 0, -60))),
                     (18, over.fist(oc, 12, -30, (-130, 0, 0, -10)), "in"), (20, over.fist(oc, 13, 40, (-70, 0, 0, 0)), "lin"),
                     (26, over.fist(oc, 13, 40, (-70, 0, 0, 0))), (40, R0)])
    blade(c, [(0, BASE), (8, Aim((-0.72, 0.55, 0.42))), (12, Aim((-0.55, 0.72, 0.42), over.n)), (16, over.aim(-135)), (18, over.aim(-50), "in"), (20, over.aim(37), "lin"),
              (26, over.aim(37)), (33, Aim((-0.75, -0.1, -0.65))), (40, BASE)])
    hilt(c, [(0, R0), (10, ((-150, 0, -10), (-50, 0, 0))), (28, ((-60, 0, 10), (-20, 0, 0))), (40, R0)], (16, 28),
         (-120, 0, 30, -40))
    return finish(c)


ATTACK_CLIPS = (anim_crown_combo, anim_ascendant_lunge, anim_verdict, anim_riposte_stance, anim_elemental_cascade,
                anim_elemental_wave, anim_blink_chain, anim_imperial_lance, anim_starfall, anim_star_crescent,
                anim_void_grasp, anim_void_rift)


# ------------------------------------------------------------------------------------------------ his ascended moves

# The sky over him: the blade held straight up from a fist raised high on his right (the realm changes' surge).
SKY = Aim((0, 1, -0.04), (0, 0, -1))
SKY_FIST = At((-9, 46.4, -2), (-172, 0, 10, -14))


def anim_wing_gale():
    """Wing Gale: he draws his wings up and back and leans back into them (to 14), then beats them forward together on
    the impact (16), the gale leaving them, his chest driven forward and his left arm thrown out; the wings sweep back to
    rest by 32. The guard held through it."""
    c = attack_clip("wing_gale", 16, 4, 16, ends=(4, 32))
    hold_guard(c)
    rots(c, {
        "torso": [(0, Z), (12, (-8, 0, 0)), (14, (-9, 0, 0), "in"), (16, (8, 0, 0), "lin"), (20, (8, 0, 0)), (32, Z), (36, Z)],
        "neck": [(0, Z), (12, (4, 0, 0)), (16, (-6, 0, 0), "lin"), (20, (-6, 0, 0)), (32, Z), (36, Z)],
    })
    hip = T((0, Z), (14, (0, 0.6, 0.6)), (16, (0, -0.4, -0.8), "lin"), (20, (0, -0.4, -0.8)), (32, Z), (36, Z))
    legs(c, hip=hip, feet=hover_feet(follow=hip))
    for s, nm in SIDES:   # drawn up and back (y back, z up), then beaten forward and down, out to his flanks
        rots(c, {f"b3b_wing_{nm}": [(0, Z), (12, M((0, 40, 30), s)), (14, M((0, 44, 34), s), "in"),
                                    (16, M((0, -15, -25), s), "lin"), (20, M((0, -15, -25), s)), (32, Z), (36, Z)]})
    arm(c, "left", [(0, R0), (14, ((-20, 0, -30), (-20, 0, 0))), (16, ((-60, 0, -10), (-30, 0, 0)), "lin"),
                    (24, ((-60, 0, -10), (-30, 0, 0))), (34, R0), (36, R0)])
    return finish(c)


def anim_crown_dive():
    """Crown Dive: as he rises (to 14, Java's beat) the blade goes up overhead, its flats to the front, held there (to
    22); the plunge (22, Java's beat) swings it over and down before him, point first and edge leading, on the impact
    (28) as he drives down onto the island, his feet hanging from his lowered hips; he stays low through the recovery
    and has his guard back by 52. The fist and the blade on the way up (8) and at the plunge's start (26) keep GeckoLib's
    blend into the stagger above the flier's floor, so a stagger cutting the dive blends (no pop)."""
    c = attack_clip("crown_dive", 28, 4, 24, ends=(4, 52))
    ATTACKS.beat(c.name, "rise", (14,))
    ATTACKS.beat(c.name, "plunge", (22,))
    hold_guard(c)
    rots(c, {
        "torso": [(0, Z), (14, (-10, 0, 0)), (22, (-12, 0, 0)), (26, (6, 0, 0), "in"), (28, (12, 0, 0), "lin"),
                  (34, (12, 0, 0)), (52, Z), (56, Z)],
        "neck": [(0, Z), (14, (-4, 0, 0)), (22, (-4, 0, 0)), (28, (-14, 0, 0), "lin"), (34, (-14, 0, 0)), (52, Z), (56, Z)],
    })
    hip = T((0, Z), (28, (0, -1.5, -0.6), "lin"), (34, (0, -1.5, -0.6)), (52, Z), (56, Z))
    legs(c, hip=hip, feet=hover_feet(follow=hip))
    down = Aim((0.0, -0.75, -0.66), (1, 0, 0))
    arm(c, "right", [(0, R0), (8, At((-9, 42.5, -5), (-150, 0, 20, -60))), (14, SKY_FIST), (22, SKY_FIST),
                     (26, At((-5, 35, -13), (-110, 0, 0, -20)), "in"), (28, At((-5, 29, -14), (-80, 0, 0, 0)), "lin"),
                     (34, At((-5, 29, -14), (-80, 0, 0, 0))), (44, At((-11, 28, -10), (-60, 0, 20, -20))), (52, R0),
                     (56, R0)])
    blade(c, [(0, BASE), (8, Aim((-0.55, 0.83, 0.1), (0, 0, -1))), (14, SKY), (22, SKY),
              (26, Aim((0, -0.3, -0.95), (1, 0, 0)), "in"), (28, down, "lin"), (34, down), (44, Aim((-0.75, -0.25, -0.6))),
              (52, BASE), (56, BASE)])
    arm(c, "left", [(0, R0), (14, ((-20, 0, -50), (-10, 0, 0))), (22, ((-20, 0, -50), (-10, 0, 0))),
                    (28, ((30, 0, -30), (-20, 0, 0)), "lin"), (34, ((30, 0, -30), (-20, 0, 0))), (52, R0), (56, R0)])
    return finish(c)


def anim_shadow_echo():
    """Shadow Echo: his left hand rises before him at his shoulder's height, open, held well out in front (10 to 14) as
    the Void's power gathers on it, and is clenched and drawn down to his chest on the impact (16): his next moves leave
    shadows. The guard held through it. The hand stays clear of his helm all the way, by about a pixel (``hand_check``
    refuses less than half of one: the blade's checks do not see his own hands)."""
    c = attack_clip("shadow_echo", 16, 4, 12, ends=(4, 28))
    hold_guard(c)
    rots(c, {
        "torso": [(0, Z), (10, (-4, 8, 0)), (14, (-5, 10, 0), "in"), (16, (6, -4, 0), "lin"), (20, (6, -4, 0)), (30, Z), (32, Z)],
        "neck": [(0, Z), (10, (6, 10, 0)), (16, (-4, 0, 0), "lin"), (22, Z), (32, Z)],
    })
    hip = T((0, Z), (16, (0, -0.4, 0), "lin"), (30, Z), (32, Z))
    legs(c, hip=hip, feet=hover_feet(follow=hip))
    up, held = At((3.5, 34.5, -14), (-80, 0, 10, -30)), At((3, 36.5, -15), (-90, 0, 10, -30))
    chest = At((5, 30.5, -7.5), (-40, 0, 10, -100))
    arm(c, "left", [(0, R0), (10, up), (14, held, "in"), (16, chest, "lin"), (22, chest), (30, R0), (32, R0)])
    return finish(c)


def anim_four_realm_beam():
    """Four Realm Beam: he draws the blade back by his right shoulder (10) and points it forward and down from his chest by
    the windup's end (20); through the sweep (20 to 61) the blade lies along the beam, pointing at its foot, from his
    right across to his left at an even pace, as Java runs the foot (AscendedMoves: from his right to his left; Java's
    quarters at 20, 30, 40, 50: a realm's colour each), his wings spread wide and his trunk turning with it; then the
    guard back by 76. From his hover (5 up, 8 out) the beam leaves his chest dipping some 32 degrees at the sweep's ends
    (some 63 degrees out to his side) and 55 at its middle: the blade's aims."""
    c = attack_clip("four_realm_beam", 20, 41, 20, ends=(4, 76))
    ATTACKS.beat(c.name, "quarters", (20, 30, 40, 50))
    hold_guard(c)
    rots(c, {
        "torso": [(0, Z), (10, (-4, 14, 0)), (20, (4, 16, 0)), (61, (4, -16, 0), "lin"), (68, (2, -8, 0)), (76, Z), (81, Z)],
        "neck": [(0, Z), (20, (2, -8, 0)), (61, (2, 8, 0), "lin"), (76, Z), (81, Z)],
    })
    hip = T((0, Z), (20, (0, -0.3, 0)), (61, (0, -0.3, 0)), (76, Z), (81, Z))
    legs(c, hip=hip, feet=hover_feet(follow=hip))
    right, mid, left = Aim((-0.76, -0.53, -0.38)), Aim((0.0, -0.82, -0.57)), Aim((0.76, -0.53, -0.38))
    arm(c, "right", [(0, R0), (10, At((-12, 33, -4), (-120, 0, 30, -90))), (20, At((-3, 30, -14), (-80, 0, 10, -30))),
                     (40, At((-1.5, 29.5, -14.5), (-80, 0, -5, -25)), "lin"), (61, At((0, 29, -14), (-80, 0, -20, -20)), "lin"),
                     (68, At((-8, 28, -10), (-60, 0, 15, -20))), (76, R0), (81, R0)])
    blade(c, [(0, BASE), (10, Aim((-0.9, 0.3, 0.3))), (20, right), (40, mid, "lin"), (61, left, "lin"),
              (68, Aim((-0.6, -0.3, -0.74))), (76, BASE), (81, BASE)])
    arm(c, "left", [(0, R0), (10, ((20, 0, -30), (-20, 0, 0))), (61, ((20, 0, -30), (-20, 0, 0))), (76, R0), (81, R0)])
    for s, nm in SIDES:   # spread wide: raised, a little forward out of their sweep (clear of his left arm, drawn back)
        rots(c, {f"b3b_wing_{nm}": [(0, Z), (16, M((0, -4, 18), s)), (61, M((0, -4, 18), s)), (72, Z), (81, Z)]})
    return finish(c)


def anim_final_ascension():
    """The Last Ascension: rising to the zenith (to 20, Java's beat) he raises and spreads both arms, the blade carrying
    on his sword arm's line to the sky and his left hand raised open on the other side, his wings spread full and his
    head thrown back: gathering the sky, a pose of its own (Crown Dive's windup holds the blade straight up from one
    fist); he holds it through the charge (20 to 176), a slow tremor running through him. On each wave (180, 192: Java's
    beats) he draws in (2 ticks before) and bursts: the blade thrust straight up from his arm at full stretch, his left
    arm flung out level, his wings flared level and forward out of their raised V, his chest thrown back as he recoils
    up and back; the second wave the bigger. Then he lowers the blade into his guard by 218 (Java staggers him as the
    move ends)."""
    c = attack_clip("final_ascension", 180, 14, 30, ends=(4, 218))
    rise = ATTACKS.beat(c.name, "rise", (20,))[0]
    w1, w2 = ATTACKS.beat(c.name, "waves", (180, 192))
    hold_guard(c)
    # through each draw the trunk stays back (the blade drawn in before his helm)
    rots(c, {
        "torso": [(0, Z), (rise, (-12, 0, 0)), (60, (-13, 2, 0)), (100, (-12, -2, 0)), (140, (-13, 2, 0)), (w1 - 4, (-12, 0, 0)),
                  (w1 - 2, (-4, 0, 0), "in"), (w1, (-18, 0, 0), "snap"), (w1 + 6, (-8, 0, 0)), (w2 - 2, (-4, 0, 0), "in"),
                  (w2, (-22, 0, 0), "snap"), (w2 + 8, (-10, 0, 0)), (218, Z), (224, Z)],
        "neck": [(0, Z), (rise, (-16, 0, 0)), (w1 - 4, (-16, 0, 0)), (w1 - 2, (-6, 0, 0), "in"), (w1, (-14, 0, 0), "snap"),
                 (w1 + 6, (-10, 0, 0)), (w2 - 2, (-6, 0, 0), "in"), (w2, (-16, 0, 0), "snap"), (210, (-6, 0, 0)), (218, Z),
                 (224, Z)],
    })
    hip = T((0, Z), (rise, (0, 0.6, 0)), (w1 - 4, (0, 0.6, 0)), (w1 - 2, (0, -0.6, 0), "in"), (w1, (0, 1.0, 0.8), "snap"),
            (w1 + 6, (0, 0.6, 0.3)), (w2 - 2, (0, -0.6, 0), "in"), (w2, (0, 1.2, 1.0), "snap"), (w2 + 8, (0, 0.6, 0.3)),
            (218, Z), (224, Z))
    legs(c, hip=hip, feet=hover_feet(follow=hip))
    spread, spread_blade = At((-15, 44, -3), (-160, 0, 60, -10)), Aim((-0.62, 0.78, -0.05))
    gather, gather_blade = At((-9, 35, -7), (-100, 0, 0, -80)), Aim((-0.35, 0.85, -0.4))
    thrust = At((-7, 48.5, -2.5), (-178, 0, 10, -4))
    arm(c, "right", [(0, R0), (8, At((-11, 38.5, -4), (-150, 0, 20, -60))), (rise, spread), (w1 - 4, spread),
                     (w1 - 2, gather, "in"), (w1, thrust, "snap"), (w1 + 6, At((-12, 43, -4), (-160, 0, 40, -20))),
                     (w2 - 2, gather, "in"), (w2, thrust, "snap"), (204, At((-8, 40, -6), (-140, 0, 10, -60))),
                     (212, At((-11, 30, -9), (-60, 0, 20, -20))), (218, R0), (224, R0)])
    blade(c, [(0, BASE), (8, Aim((-0.62, 0.78, 0.0))), (rise, spread_blade), (w1 - 4, spread_blade), (w1 - 2, gather_blade, "in"),
              (w1, SKY, "snap"), (w1 + 6, Aim((-0.45, 0.88, -0.1))), (w2 - 2, gather_blade, "in"), (w2, SKY, "snap"),
              (204, Aim(_phase_mid(3))), (212, Aim((-0.7, -0.2, -0.68))), (218, BASE), (224, BASE)])
    raised, drawn = At((15, 44, -3), (-160, 0, -60, -10)), ((-60, 0, -10), (-60, 0, 0))
    arm(c, "left", [(0, R0), (rise, raised), (w1 - 4, raised), (w1 - 2, drawn, "in"), (w1, ((-20, 0, -80), (-4, 0, 0)), "snap"),
                    (w1 + 6, ((-20, 0, -110), (-10, 0, 0))), (w2 - 2, drawn, "in"), (w2, ((-20, 0, -100), (-4, 0, 0)), "snap"),
                    (204, ((-20, 0, -50), (-10, 0, 0))), (218, R0), (224, R0)])
    # his wings spread full, fanned forward out of their sweep and raised (clear of his head thrown back and of his
    # raised fists), drawn back in before each wave, flared level and forward on it (clear of his left arm flung out)
    hold = (0, -8, 14)
    for s, nm in SIDES:
        rots(c, {f"b3b_wing_{nm}": [(0, Z), (rise, M(hold, s)), (w1 - 4, M(hold, s)), (w1 - 2, M((0, 10, -6), s), "in"),
                                    (w1, M((0, -18, 0), s), "snap"), (w1 + 6, M(hold, s)), (w2 - 2, M((0, 10, -6), s), "in"),
                                    (w2, M((0, -22, 4), s), "snap"), (w2 + 8, M(hold, s)), (210, Z), (224, Z)]})
    return finish(c)


FINALE_CLIPS = (anim_wing_gale, anim_crown_dive, anim_shadow_echo, anim_four_realm_beam, anim_final_ascension)


def anim_elemental_cascade_giant():
    """Fourfold Cascade, giant: the blade raised overhead in both hands as his wings draw back (16), then driven down
    before him, point first, on the first circle (24, Java's beats: one every 10) as they beat forward and down; held
    there while the four circles cascade over the islands, his trunk and his wings pulsing down with each (34, 44, 54);
    pulled up and back into his guard by 66."""
    c = attack_clip("elemental_cascade_giant", 24, 32, 14, ends=(4, 66))
    circles = ATTACKS.beat(c.name, "circles", (24, 34, 44, 54))
    hold_guard(c)
    torso = [(0, Z), (16, (-10, 0, 0)), (20, (0, 0, 0), "in"), (24, (10, 0, 0), "lin")]
    hip = [(0, Z), (16, (0, 0.6, 0)), (20, (0, 0, -0.2), "in"), (24, (0, -1.6, -0.6), "lin")]
    for at in circles[1:]:
        torso += [(at - 3, (8, 0, 0)), (at, (12, 0, 0), "out")]
        hip += [(at - 3, (0, -1.2, -0.6)), (at, (0, -1.7, -0.6), "out")]
    rots(c, {"torso": torso + [(58, (8, 0, 0)), (66, Z), (70, Z)],
             "neck": [(0, Z), (16, (8, 0, 0)), (24, (-14, 0, 0), "lin"), (56, (-12, 0, 0)), (66, Z), (70, Z)]})
    hip_t = T(*(hip + [(58, (0, -1.2, -0.6)), (66, Z), (70, Z)]))
    legs(c, hip=hip_t, feet=hover_feet(follow=hip_t))
    over, oc = Plane((0, 0, -1), (0, -1, 0)), SLAM_C
    down = Aim((0.0, -0.75, -0.66), (1, 0, 0))
    arm(c, "right", [(0, R0), (8, At((-11, 37, -7), (-150, 0, 20, -60))), (16, over.fist(oc, 11.5, -105, (-170, 0, 0, -50))),
                     (20, At((-6.5, 36, -13.5), (-120, 0, 0, -20)), "in"),
                     (24, At((-5, 29, -14), (-85, 0, 0, 0)), "lin"), (56, At((-5, 29, -14), (-85, 0, 0, 0))),
                     (60, At((-11, 29, -10), (-60, 0, 20, -20))), (66, R0), (70, R0)])
    blade(c, [(0, BASE), (8, Aim((-0.5, 0.8, -0.3))), (16, over.aim(-110)), (20, Aim((0, -0.3, -0.95)), "in"), (24, down, "lin"),
              (56, down), (60, Aim((-0.75, -0.25, -0.6))), (66, BASE), (70, BASE)])
    hilt(c, [(0, R0), (10, ((-150, 0, -10), (-50, 0, 0))), (56, ((-90, 0, 20), (-30, 0, 0))), (66, R0), (70, R0)], (12, 56),
         (-110, 0, 30, -40))
    # his wings drawn back with the blade (y back), beaten forward and down on the drive (z down), pulsing with each
    # circle
    wing = [(0, Z), (16, (0, 12, 0)), (20, (0, 8, 0), "in"), (24, (0, -6, -10), "lin")]
    for at in circles[1:]:
        wing += [(at - 3, (0, -2, -4)), (at, (0, -6, -10), "out")]
    wing += [(58, (0, -2, -4)), (66, Z), (70, Z)]
    for s, nm in SIDES:
        rots(c, {f"b3b_wing_{nm}": [(k[0], M(k[1], s)) + tuple(k[2:]) for k in wing]})
    return finish(c)


def anim_starfall_giant():
    """Starfall, giant: the blade raised to the sky from 10 through the whole fall; on each wave (18, 32, 46, Java's beats)
    it is pumped skyward as he arches and his wings beat forward, and his open left hand sweeps down toward the marked
    islands, to his left, before him, then to his right (B3a's Starfall's calls), his trunk turning against each: on the
    last it turns to his left, his right wing drawn back clear of the sword arm. The guard back by 58, the fist high
    before him on the way down (54), so a stagger cutting the fall blends (no pop)."""
    c = attack_clip("starfall_giant", 18, 30, 14, ends=(4, 58))
    waves = ATTACKS.beat(c.name, "waves", (18, 32, 46))
    hold_guard(c)
    pump = At((-10, 48, -2), (-178, 0, 12, -4))
    high = At((-10.5, 45, -1.5), (-170, 0, 15, -20))
    right, blades = [(0, R0), (10, high)], [(0, BASE), (10, SKY)]
    torso, hip = [(0, Z), (10, (-6, 0, 0))], [(0, Z), (10, (0, 0.4, 0))]
    raised = ((-150, 0, -30), (-20, 0, 0))
    left = [(0, R0), (10, raised)]
    # the left hand's three calls: B3a's Starfall's spots raised 3 for his guard (to his left, before him, to his right),
    # his trunk turning against each
    calls = (((12, 26, -10), 14), ((5, 26, -13), 0), ((-2, 27, -11), -14))
    for at, (spot, yaw) in zip(waves, calls):
        right += [(at - 3, high), (at, pump, "out"), (at + 6, high)]
        blades += [(at - 3, SKY), (at, SKY, "out"), (at + 6, SKY)]
        torso += [(at - 3, (2, 0, 0)), (at, (-14, 0, 0), "out"), (at + 6, (6, yaw, 0), "out"), (at + 10, (0, yaw * 0.4, 0))]
        hip += [(at - 3, (0, -0.6, 0)), (at, (0, 0.6, 0), "out"), (at + 6, (0, -0.4, 0)), (at + 10, (0, 0, 0))]
        left += [(at - 3, raised), (at + 6, At(spot, (-50, 0, -20, -5)), "out"), (at + 10, raised)]
    rots(c, {"torso": torso + [(58, Z), (62, Z)], "neck": [(0, Z), (10, (6, 0, 0)), (50, (6, 0, 0)), (58, Z), (62, Z)]})
    hip_t = T(*(hip + [(58, Z), (62, Z)]))
    legs(c, hip=hip_t, feet=hover_feet(follow=hip_t))
    arm(c, "right", right + [(54, At((-10, 43, -10), (-140, 0, 10, -60))), (58, R0), (62, R0)])
    blade(c, blades + [(54, Aim(_phase_mid(3))), (58, BASE), (62, BASE)])
    arm(c, "left", left + [(58, R0), (62, R0)])
    # his wings beaten forward on each pump (y forward, z a little up); the right one drawn back instead as his trunk
    # turns to his left on the last call (clear of the sword arm)
    wing = [(0, Z)]
    for at in waves:
        wing += [(at - 3, Z), (at, (0, -12, 4), "out"), (at + 6, Z)]
    turn = [(waves[2] + 4, (0, 12, -4)), (54, (0, 12, -4))]
    for s, nm in SIDES:
        keys = (wing[:-1] + turn if s < 0 else wing) + [(58, Z), (62, Z)]
        rots(c, {f"b3b_wing_{nm}": [(k[0], M(k[1], s)) + tuple(k[2:]) for k in keys]})
    return finish(c)


def anim_blink_chain_giant():
    """Blink Chain, giant: B3a's Blink Chain four ticks earlier (its blinks at 20, 30, 40, Java's beats): from a low draw
    past his right hip a level dash-cut across to his left, a rising cut from there up to his right, then down from high
    on his right across to his left; from his ascended guard, his feet hanging, his wings swept back and lowered
    through the chain, and back to it by 58."""
    c = attack_clip("blink_chain_giant", 20, 24, 18, ends=(6, 58))
    ATTACKS.beat(c.name, "blinks", (20, 30, 40))
    hold_guard(c)
    rots(c, {
        "torso": [(0, Z), (6, (6, 24, 0)), (16, (10, 30, 0)), (18, (10, 12, 0), "in"), (20, (12, -22, 0), "lin"),
                  (22, (12, -26, 0), "out"), (27, (10, -26, 0)), (28, (6, -10, 0), "in"), (30, (-2, 12, 0), "lin"),
                  (32, (-4, 18, 0), "out"), (37, (-4, 22, 0)), (38, (0, 8, 0), "in"), (40, (8, -14, 0), "lin"),
                  (43, (9, -20, 0), "out"), (46, (9, -20, 0)), (58, Z), (62, Z)],
        "neck": [(0, Z), (6, (-6, -8, 0)), (16, (-8, -14, 0)), (20, (-10, 12, 0), "lin"), (27, (-6, 14, 0)),
                 (30, (0, -6, 0), "lin"), (37, (2, -10, 0)), (40, (-6, 6, 0), "lin"), (46, (-6, 10, 0)), (58, Z), (62, Z)],
    })
    hip = T((0, Z), (6, (0, -0.6, 0.2)), (16, (0, -1.0, 0.6)), (20, (0, -1.2, -0.8), "lin"), (27, (0, -0.8, -0.4)),
            (30, (0, -0.6, -0.8), "lin"), (37, (0, -0.4, -0.2)), (40, (0, -1.0, -1.0), "lin"), (46, (0, -1.0, -1.0)), (58, Z),
            (62, Z))
    legs(c, hip=hip, feet=hover_feet(follow=hip))
    hz, hc = Plane((0, -0.15, -1), (1, 0, 0)), (0, 28, -1.5)
    hc_draw = (0, 26.5, -1.5)
    rise, rc = Plane((0, 0, -1), (-0.7, 0.7, 0)), (-3, 30, -4.5)   # the cuts' arcs a little before B3a's (no crouch)
    fore, fc = Plane((0, 0, -1), (0.7, -0.7, 0)), (-3, 31, -5)
    arm(c, "right", [(0, R0), (3, At((-12, 26, -6), (-40, 0, 30, -40))), (6, At((-10.5, 24.5, 3.5), (20, 0, 25, -40))),
                     (16, At((-10, 23.5, 4.5), (25, 0, 25, -40))), (18, hz.fist(hc_draw, 13, -80, (-80, 0, 30, -10)), "in"),
                     (19, hz.fist(hc, 13.5, -32, (-85, 0, 10, 0)), "lin"), (20, hz.fist(hc, 13, 15, (-85, 0, -20, 0)), "lin"),
                     (22, At((5, 25, -10.5), (-70, 0, -50, -10)), "out"),
                     (27, rise.fist(rc, 12.5, -58, (-50, 0, -45, 0))), (28, rise.fist(rc, 10, -5, (-80, 0, -10, 0)), "in"),
                     (30, rise.fist(rc, 10, 45, (-120, 0, 15, -10)), "lin"), (32, rise.fist(rc, 10, 68, (-135, 0, 20, -20)), "out"),
                     (37, fore.fist((-3.5, 31, -7), 10, -120, (-150, 0, 10, -110))), (38, fore.fist(fc, 10, -40, (-120, 0, 10, -40)), "in"),
                     (40, fore.fist(fc, 13.5, 30, (-70, 0, -40, 0)), "lin"), (43, fore.fist(fc, 13.5, 46, (-55, 0, -45, 0)), "out"),
                     (46, fore.fist(fc, 13.5, 46, (-55, 0, -45, 0))), (52, At((-11.5, 28, -11), (-60, 0, 20, -20))), (58, R0),
                     (62, R0)])
    blade(c, [(0, BASE), (3, Aim((-0.95, 0.2, -0.2))), (6, hz.aim(-150)), (16, hz.aim(-155)), (18, hz.aim(-95), "in"),
              (19, hz.aim(-40), "lin"), (20, hz.aim(15), "lin"), (22, hz.aim(62), "out"), (27, rise.aim(-58)), (28, rise.aim(-5), "in"),
              (30, rise.aim(45), "lin"), (32, rise.aim(72), "out"), (37, fore.aim(-125)), (38, fore.aim(-40), "in"),
              (40, fore.aim(30), "lin"), (43, fore.aim(48), "out"), (46, fore.aim(48)), (52, Aim((-0.6, -0.3, -0.74))),
              (58, BASE), (62, BASE)])
    arm(c, "left", [(0, R0), (6, ((-20, 0, -10), (-30, 0, 0))), (20, ((30, 0, -20), (-20, 0, 0)), "lin"),
                    (27, ((24, 0, -16), (-30, 0, 0))), (30, ((-15, 0, -10), (-25, 0, 0)), "lin"), (37, ((-25, 0, -8), (-25, 0, 0))),
                    (40, ((20, 0, -14), (-30, 0, 0)), "lin"), (46, ((20, 0, -14), (-30, 0, 0))), (58, R0), (62, R0)])
    for s, nm in SIDES:   # swept back and lowered for the blinks (y back, z down), clear of the draw
        rots(c, {f"b3b_wing_{nm}": [(0, Z), (6, M((0, 10, -16), s)), (46, M((0, 10, -16), s)), (58, Z), (62, Z)]})
    return finish(c)


def anim_void_grasp_giant():
    """Void Grasp, giant: the left arm swings up and across before him, the hand open, its palm to his foes, and reaches
    on the impact (14); the hand closes (16) and hauls through the whole pull, drawn down and back to his left hip as the
    body coils and the blade is drawn back level past his right side (to 72); then the ring slash round him (74, Java's
    beat). His wings draw back out of his arms' way, the left far back as that arm swings out, the right with the blade
    drawn past his side, and ease out on the slash; the guard back by 88."""
    c = attack_clip("void_grasp_giant", 14, 62, 16, ends=(6, 88))
    ATTACKS.beat(c.name, "slash", (74,))
    hold_guard(c)
    rots(c, {
        "torso": [(0, Z), (12, (4, 26, 0)), (14, (6, 28, 0), "out"), (70, (6, 32, 0)), (72, (6, 14, 0), "in"),
                  (74, (8, -20, 0), "lin"), (77, (8, -30, 0), "out"), (80, (8, -30, 0)), (88, Z), (92, Z)],
        "neck": [(0, Z), (14, (-6, -16, 0)), (70, (-6, -22, 0)), (74, (-8, 10, 0), "lin"), (80, (-8, 14, 0)), (88, Z), (92, Z)],
    })
    hip = T((0, Z), (14, (0, -0.4, 0.2)), (70, (0, -0.8, 0.6)), (74, (0, -1.0, -0.4), "lin"), (80, (0, -1.0, -0.4)), (88, Z),
            (92, Z))
    legs(c, hip=hip, feet=hover_feet(follow=hip))
    hz, hc = Plane((0, -0.05, -1), (1, 0, 0)), (0, 28, -1.5)   # the ring slash's arc (no crouch: clear of his chest)
    arm(c, "right", [(0, R0), (12, At((-10.5, 24.5, 4), (20, 0, 25, -40))), (70, At((-10, 23.5, 5.5), (25, 0, 25, -40))),
                     (72, hz.fist(hc, 13.5, -85, (-80, 0, 30, -10)), "in"), (74, hz.fist(hc, 13.5, 5, (-85, 0, -20, 0)), "lin"),
                     (77, At((5, 25, -10.5), (-70, 0, -50, -10)), "out"), (80, At((5, 25, -10.5), (-70, 0, -50, -10))),
                     (84, At((-11, 28, -11), (-60, 0, 20, -20))), (88, R0), (92, R0)])
    blade(c, [(0, BASE), (12, hz.aim(-158)), (70, hz.aim(-168)), (72, hz.aim(-100), "in"), (74, hz.aim(10), "lin"),
              (77, hz.aim(62), "out"), (80, hz.aim(62)), (84, Aim((-0.6, -0.3, -0.74))), (88, BASE), (92, BASE)])
    arm(c, "left", [(0, R0), (8, At((16, 35.5, -4), (-80, 0, -70, -10))), (12, At((7, 38.5, -13), (-120, 0, 0, -10))),
                    (14, At((2, 39, -15.5), (-130, 0, 25, -5)), "out"), (18, At((3, 37.5, -14.5), (-125, 0, 20, -20))),
                    (44, At((8, 32.5, -10), (-80, 0, 0, -60))), (70, At((9.5, 28.5, -6.5), (-40, 0, 0, -80))),
                    (74, ((30, 0, -20), (-20, 0, 0)), "lin"), (80, ((30, 0, -20), (-20, 0, 0))), (88, R0), (92, R0)])
    c.rot("left_hand", K((0, Z), (8, (-30, 0, 0)), (12, (-60, 0, 0)), (14, (-65, 0, 0), "out"), (15, (-60, 0, 0)),
                        (17, (10, 0, 0), "snap"), (22, Z), (92, Z)))
    # his wings drawn back out of his arms' way (y back): the left far back and lowered as the arm swings out and up,
    # easing in as it reaches across, raised a little over the haul to his hip (z up); the right back and lowered with
    # the blade drawn past his side; both eased out on the ring slash
    rots(c, {"b3b_wing_left": [(0, Z), (8, M((0, 35, -10), 1)), (14, M((0, 10, -4), 1), "out"), (44, M((0, 0, 6), 1)),
                               (70, M((0, 0, 12), 1)), (74, M((0, 4, 4), 1), "lin"), (80, M((0, 4, 4), 1)), (88, Z),
                               (92, Z)],
             "b3b_wing_right": [(0, Z), (8, M((0, 10, -14), -1)), (70, M((0, 10, -14), -1)),
                                (74, M((0, 6, 8), -1), "lin"), (80, M((0, 6, 8), -1)), (88, Z), (92, Z)]})
    return finish(c)


GIANT_CLIPS = (anim_elemental_cascade_giant, anim_starfall_giant, anim_blink_chain_giant, anim_void_grasp_giant)


# ------------------------------------------------------------------------------------------------ loops

IDLE_SECONDS = (4.0, 3.6, 3.2, 2.8, 3.0)
# Each realm's walk cycle (whole ticks): two steps, short enough for his legs at his ground speed; his flight's one beat.
WALK_SECONDS = (0.6, 0.6, 0.65, 0.6, 1.6)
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


def anim_walk_p(p):
    """A walk loop on realm ``p``'s posture: a measured step-and-close (the right leads in the first half, the left in the
    second), the feet on IK paths (planted feet slide back at his ground speed, held in the bake: ``planted``), the hips
    dipping as the feet spread, the free arm swinging, the cape trailing. The ground passes ``vH`` in a half loop
    (rig.stride at the stage's walk_speed and stage_size, the timings' points: one per realm). In
    Elements the low blade rises with each dip of the hips, its point skimming the floor at its rest height."""
    L = WALK_SECONDS[p]
    rig()   # _RIG["legs"] is read below (pivoted), before legs() would set it up
    H = L / 2
    vH = 2 * rk.stride(TIMINGS.point("walk_speed")[p], TIMINGS.point("stage_size")[p], 1.0, H)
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
            z, y, pt = rk.step_close(u, vH, ll, swing)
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


def anim_idle_hover():
    """His ascended idle (stage 5): he hovers in his guard (``POSE[4]``), rising and sinking again on a slow breath (2.5
    units: half a block at the giant's size), his wings beating slowly with it as the flight's do, pressed down as he
    rises and a little behind his rise, the cape stirring, his feet hanging (``hover_feet``, carried with him). Every
    channel is 0 at both ends on top of the posture and the hanging feet."""
    L = IDLE_SECONDS[4]
    c = Clip(IDLE_NAMES[4], L, loop=True)
    posed(c, 4)
    w = lambda t, h=1, ph=0.0: math.sin(TAU * h * t / L + ph) - math.sin(ph)
    breath = lambda t: (1 - math.cos(TAU * t / L)) / 2
    stroke = lambda t: breath(t) - 0.25 * math.sin(TAU * t / L)   # the breath, some 4 ticks late
    rise = lambda t: (0.0, 2.5 * breath(t), 0.0)
    legs(c, hip=rise, body_rot=lambda t: (0.8 * breath(t), 0.6 * w(t, 1, 0.5), 0), feet=hover_feet(follow=rise))
    c.f("torso", "rotation", lambda t: (-1.2 * w(t), 0.8 * w(t, 1, 1.3), 0))
    c.f("neck", "rotation", lambda t: (-1.0 * w(t, 1, 0.5), 1.5 * w(t, 1, 2.0), 0))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((1.5 * w(t, 1, 0.6 + 0.4 * s), 0, 1.0 * breath(t)), s))
        c.f(f"b3b_wing_{nm}", "rotation", lambda t, s=s: M((0, 0, -14 * stroke(t)), s))
    c.f("cape", "rotation", lambda t: (2.0 * w(t, 1, 0.3), 0, 0.8 * w(t, 1, 1.1)))
    c.f("cape_low", "rotation", lambda t: (2.0 * w(t, 1, 1.2), 0, 0))
    return finish(c)


def anim_fly():
    """His flight (stage 5's move loop, which the framework names walk_p5): one full wing beat a loop (the wings swept
    down and a little forward as he rises 2.2 units, some 0.4 blocks at the giant's size, back up as he settles), the
    trunk lifting with each stroke, the cape streaming and snapping, his feet hanging, the guard held. Every channel is
    0 at both ends on top of the posture and the hanging feet."""
    L = WALK_SECONDS[4]
    c = Clip(WALK_NAMES[4], L, loop=True)
    posed(c, 4)
    beat = lambda t: math.sin(TAU * t / L)
    lift = lambda t: (1 - math.cos(TAU * t / L)) / 2
    rise = lambda t: (0.0, 2.2 * lift(t), 0.0)
    legs(c, hip=rise, body_rot=lambda t: (1.0 * lift(t), 0, 0), feet=hover_feet(follow=rise))
    c.f("torso", "rotation", lambda t: (2.0 * lift(t), 1.5 * beat(t), 0))
    c.f("neck", "rotation", lambda t: (-1.5 * lift(t), 0, 0))
    for s, nm in SIDES:
        c.f(f"b3b_wing_{nm}", "rotation", lambda t, s=s: M((0, -6 * beat(t), -28 * lift(t)), s))
    c.f("cape", "rotation", lambda t: (6.0 * lift(t), 0, 1.5 * beat(t)))
    c.f("cape_low", "rotation", lambda t: (4.0 * lift(t), 0, 0))
    return finish(c)


# ------------------------------------------------------------------------------------------------ scenes

def ramp(a, b, e="io"):
    """0 before tick a, eased to 1 at tick b, 1 after (authored seconds in)."""
    return lambda t: 0.0 if t <= tk(a) else 1.0 if t >= tk(b) else ease(e, (t - tk(a)) / tk(b - a))


def kindle(c, realm, at):
    """A realm's gem dark from the scene's first frame and flaring up on tick ``at``, settling to its own size (the gem
    bone's scale; the renderer hides every gem but the realm's, and the glow layer draws the scale the model's pass has).
    The realm's gem shows lit from the scene's start (his phase flips as the scene starts, the old realm's gem hides), so
    GeckoLib's blend into the clip gutters it out."""
    zero, one = (0.0, 0.0, 0.0), (1.0, 1.0, 1.0)
    c.scl(f"gem_{realm}_lit", K((0, zero), (at - 1, zero), (at + 1, (1.35, 1.35, 1.35), "out"), (at + 5, one)))


def anim_intro():
    """The intro (120 ticks, the timings' cinematic intro): he sets his blade point down before him, both hands on its
    hilt, and bows over it in vigil (12 to 24); he straightens and swings it up off the floor and out past his right side
    (32, held through the veterans' cut at 40), the gem of the Elements kindling as he rises (28); he raises it into a
    salute, the hilt before his face (58 to 86), and lowers it out past his right side again to his rest grip by the end.
    He appears at rest, so GeckoLib's blend into the clip is no blend at all (but the gem's, which it gutters)."""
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
    kindle(c, "elements", 28)   # before the veterans' cut (40): they see it kindle too
    return finish(c, "end")


# A realm change's first frame where it is not the old realm's posture: (the sword fist, the sword's own turn as its
# triple). Into Ender, the blade is already lifted up beside him, which more of the Elements realm's attacks reach without
# the blade going under the floor when the change cuts them (blend_check; the rest pop, FirstAscendant.CUT_POPS).
PHASE_OPEN = {1: (At((-11, 31, -10), (-80, 0, 0, -60)), (110.5, -173.9, -163.5))}


def anim_phase_p(p):
    """A realm change into stage index ``p`` (70 ticks, the timings' cinematic transition): from the old realm's posture
    (or ``PHASE_OPEN``'s first frame) the old posture out as he gathers, the fist thrown up high and the blade raised to the sky on the surge (16), the new realm's gem flaring there;
    held (to 32) as the realm's power runs down it, the blade turning in his fist where the two postures' sword triples
    lie on different Euler branches (``lock_aim``, where the hold passes nearest the lock); lowered into the new posture
    by 50, where he stands to the end: the plain 30-tick change (the clip at speed 2) shows the clip to about its tick 53,
    and "main" blends from there into the realm's idle."""
    c = Clip(f"phase{p + 1}", tk(TIMINGS.scene("transition", "cinematic")))
    out, into = ramp(4, 30), ramp(30, 50)
    posed(c, p - 1, lambda t: 1 - out(t))
    posed(c, p, into)
    rots(c, {
        "torso": [(0, Z), (8, (6, 0, 0)), (12, (-8, 0, 0)), (16, (-14, 0, 0), "snap"), (32, (-11, 0, 0)), (50, Z), (70, Z)],
        "neck": [(0, Z), (8, (4, 0, 0)), (16, (-6, 0, 0), "snap"), (32, (-5, 0, 0)), (50, Z), (70, Z)],
        "head": [(0, Z), (8, (6, 0, 0)), (16, (-14, 0, 0), "snap"), (32, (-12, 0, 0)), (48, Z), (70, Z)],
    })
    legs(c, hip=T((0, Z), (8, (0, -1.4, 0.3)), (12, (0, -1.0, 0)), (16, (0, 0.4, 0), "snap"), (32, (0, 0.3, 0)), (50, Z), (70, Z)),
         body_rot=T((0, Z), (8, (3, 0, 0)), (16, (-3, 0, 0), "snap"), (32, (-2, 0, 0)), (50, Z), (70, Z)))
    sky = Aim((0, 1, -0.04), (0, 0, -1))
    fist0, sword0 = PHASE_OPEN.get(p, (R0, BASE))
    arm(c, "right", [(0, fist0), (8, At((-8.5, 33, -9), (-90, 0, 0, -90))), (12, At((-8, 43, -4), (-160, 0, 10, -40))),
                     (16, At((-7.5, 47, -2), (-175, 0, 10, -10)), "snap"), (32, At((-7.5, 46.4, -2), (-172, 0, 10, -14))),
                     (41, At((-8, 40, -6), (-140, 0, 10, -60))), (50, R0), (70, R0)])
    if other_branch(p) != other_branch(p - 1):
        at = min(range(22, 33), key=lambda k: abs(float(np.dot(_hand(c, tk(k))[:, 2], sky.d))))
        hold = [(at, lock_aim(c, at, sky.d))]
    else:
        hold = [(32, sky)]
    blade(c, [(0, sword0), (8, Aim((-0.5, 0.6, -0.62))), (12, Aim((-0.08, 0.96, -0.25), (0, 0, -1))), (16, sky, "snap")]
          + hold + [(41, Aim(_phase_mid(p))), (50, BASE), (70, BASE)])
    arm(c, "left", [(0, R0), (8, ((-30, 0, -10), (-40, 0, 0))), (16, ((-20, 0, -50), (-10, 0, 0)), "snap"),
                    (32, ((-20, 0, -46), (-10, 0, 0))), (50, R0), (70, R0)])
    kindle(c, REALMS[p], 16)
    return finish(c)


def _phase_mid(p):
    """Halfway from the sky down into realm ``p``'s posture: the blade's direction there, in model space."""
    return {1: (-0.1, 0.8, -0.6), 2: (-0.2, 0.95, 0.25), 3: (-0.75, 0.6, -0.25)}[p]


# Java's beats of his break (ascendant/finale/Finale, exported to his timings as "phase5"'s beats in ticks of the
# cinematic scene: the plates crack at 10 and their shards fly to 40, the lift ends at 36, he grows from 40 to 100, the
# sky is free at 100), as the clip ticks the cinematic break shows on them (TIMINGS.clip_tick: the clip's lag, 6 ticks
# earlier). The plain break (60 ticks, its beats at 3/7 of these) plays the clip at speed 2 (capped), so there the clip
# shows them later: the surge a tick or two, the lift's end and the growth's start some 3, the sky's freeing some 8.
BREAK_BEATS = {beat: TIMINGS.clip_tick("transition", "cinematic", TIMINGS.beat("phase5", beat)[0],
                                       TIMINGS.transition(5, "cinematic"), stage=5)
               for beat in ("plates", "lift", "grow", "sky")}


def anim_phase_break():
    """His break (140 ticks: the timings' own transition into stage 5, ``transitionByStage``), keyed to Java's beats as
    the cinematic break shows them (``BREAK_BEATS``). From the Void realm's crouch he gathers (2) and surges up, chest
    and head thrown back, the fist and the blade raised to the sky (6) as his plates crack (``plates``, 4); his feet
    leave the floor with the lift from the first frame and hang by 20, ahead of its end (``lift``, 30); he holds the
    blade to the sky while he grows and his wings swing out from behind him (``grow`` to ``sky``, 34 to 94), his head
    lifting; as the sky is freed (``sky``, 94) he sweeps the blade down and out into his ascended guard by 106 and
    hovers there to the end. The plain 60-tick break shows the clip to about tick 113, past the sweep, before "main"
    blends into idle_p5."""
    c = Clip("phase5", tk(TIMINGS.transition(5, "cinematic")))
    plates, lift, grow, sky_t = BREAK_BEATS["plates"], BREAK_BEATS["lift"], BREAK_BEATS["grow"], BREAK_BEATS["sky"]
    # the arm and the blade halfway up the surge as the plates crack: between the gather (2) and the throw (6)
    assert 2 < plates < 6, f"the plates crack at clip tick {plates:g} (Finale.PLATES_FROM), outside the surge (2 to 6)"
    w = ramp(2, lift)
    posed(c, 3, lambda t: 1 - w(t))
    posed(c, 4, w)
    rots(c, {
        "torso": [(0, Z), (2, (6, 0, 0)), (6, (-14, 0, 0), "snap"), (grow, (-10, 0, 0)), (64, (-12, 0, 0)),
                  (sky_t + 4, (-10, 0, 0)), (sky_t + 12, Z), (140, Z)],
        "neck": [(0, Z), (2, (4, 0, 0)), (6, (-6, 0, 0), "snap"), (sky_t + 4, (-5, 0, 0)), (sky_t + 12, Z), (140, Z)],
        "head": [(0, Z), (2, (6, 0, 0)), (6, (-16, 0, 0), "snap"), (64, (-22, 0, 0)), (sky_t + 4, (-12, 0, 0)),
                 (sky_t + 14, Z), (140, Z)],
    })
    hip = T((0, Z), (2, (0, -1.4, 0.3)), (6, (0, 0.4, 0), "snap"), (lift, Z), (140, Z))
    legs(c, hip=hip, body_rot=T((0, Z), (2, (3, 0, 0)), (6, (-3, 0, 0), "snap"), (lift, Z), (140, Z)),
         feet=hover_feet(ramp(0, 20), follow=hip))
    sky = Aim((0, 1, -0.04), (0, 0, -1))
    arm(c, "right", [(0, R0), (2, At((-9, 34, -10.5), (-90, 0, 0, -90))), (plates, At((-8, 43, -4), (-160, 0, 10, -40))),
                     (6, At((-7.5, 47, -2), (-175, 0, 10, -10)), "snap"),
                     (50, At((-7.5, 46.6, -2), (-173, 0, 10, -12))), (sky_t, At((-7.5, 46.4, -2), (-172, 0, 10, -14))),
                     (sky_t + 6, At((-8, 40, -6), (-140, 0, 10, -60))), (sky_t + 12, R0), (140, R0)])
    blade(c, [(0, BASE), (2, Aim((-0.5, 0.6, -0.62))), (plates, Aim((-0.08, 0.96, -0.25), (0, 0, -1))), (6, sky, "snap"),
              (sky_t, sky), (sky_t + 6, Aim(_phase_mid(3))), (sky_t + 12, BASE), (140, BASE)])
    arm(c, "left", [(0, R0), (2, ((-30, 0, -10), (-40, 0, 0))), (6, ((-20, 0, -50), (-10, 0, 0)), "snap"),
                    (sky_t, ((-20, 0, -46), (-10, 0, 0))), (sky_t + 12, R0), (140, R0)])
    unfurl = ramp(grow, sky_t)
    for s, nm in SIDES:   # folded back behind him while they grow in (the renderer scales them), spread by the sky's freeing
        c.f(f"b3b_wing_{nm}", "rotation", lambda t, s=s: M((0, 50 * (1 - unfurl(t)), -20 * (1 - unfurl(t))), s))
    rots(c, {"cape": [(0, Z), (6, (10, 0, 0), "snap"), (grow, (6, 0, 0)), (sky_t + 12, Z), (140, Z)]})
    return finish(c)


def anim_stagger():
    """The stagger (50 ticks): rocked back by the break (4), the blade flung out wide to his right and the left arm thrown
    back; he sways (14), folds forward over his knees for breath (24), straightens (32) and has the blade at his rest grip
    by 40, ready: the stagger's state ends at 50, as the clip shows about its tick 44, and "main" blends from there into
    the realm's idle."""
    c = Clip("stagger", tk(TIMINGS.scene("stagger")))
    rots(c, {
        "torso": [(0, Z), (4, (-16, 10, 0), "snap"), (14, (-10, 6, 0)), (24, (14, -4, 0)), (32, (3, 0, 0)), (40, Z), (50, Z)],
        "neck": [(0, Z), (4, (-6, 0, 0), "snap"), (14, (-4, 0, 0)), (24, (8, 0, 0)), (36, Z), (50, Z)],
        "head": [(0, Z), (4, (-10, 0, 0), "snap"), (14, (-4, 6, 0)), (24, (10, 0, 0)), (36, Z), (50, Z)],
    })
    legs(c, hip=T((0, Z), (4, (0, -1.0, 1.4), "snap"), (14, (0, -1.2, 1.0)), (24, (0, -2.8, 0.2)), (32, (0, -1.0, 0)), (40, Z),
                  (50, Z)),
         body_rot=T((0, Z), (4, (-5, 4, 0), "snap"), (14, (-3, 2, 0)), (24, (5, 0, 0)), (32, (1, 0, 0)), (40, Z), (50, Z)))
    arm(c, "right", [(0, R0), (4, At((-14.5, 30, 0), (-30, 0, 60, -20)), "snap"), (14, At((-14, 29, -2), (-30, 0, 55, -20))),
                     (24, At((-11, 24.5, -8.5), (-50, 0, 25, -30))), (30, At((-11, 26, -8), (-50, 0, 25, -30))),
                     (35, HOME_FIST), (40, R0), (50, R0)])
    blade(c, [(0, BASE), (4, Aim((-0.92, 0.3, 0.25)), "snap"), (14, Aim((-0.9, 0.2, 0.0))), (24, Aim((-0.75, -0.1, -0.65))),
              (30, Aim((-0.7, -0.1, -0.7))), (35, HOME_BLADE), (40, BASE), (50, BASE)])
    arm(c, "left", [(0, R0), (4, ((30, 0, -40), (-10, 0, 0)), "snap"), (14, ((20, 0, -30), (-20, 0, 0))),
                    (24, ((-30, 0, 10), (-40, 0, 0))), (32, ((-10, 0, 0), (-20, 0, 0))), (42, R0), (50, R0)])
    return finish(c)


# The death's first frame: the blade lifted before him, its point up and back, the fist before his right hip. A blow that
# kills him lands mid-swing, and "main" blends from there into this frame: lifted, the blade clears the floor and his body
# on the way from most of his attacks' frames (blend_check; the rest pop, FirstAscendant.CUT_POPS). The sword's own turn
# is given as its triple, the one of its rotation's that blends cleanest.
DEATH_FIST = At((-11, 27, -12), (-80, 0, 0, -60))
DEATH_SWORD = (87.7, -167.7, -110.8)


def anim_death():
    """The death (140 ticks, held), in the air: he dies in his ascended form. From the blade lifted (``DEATH_SWORD``:
    the first frame the realms' deaths had, so every cut into it blends from the blade as before) and his feet hanging
    as they hang in every clip of stage 5 (his legs never straighten on the way in) he is rocked back by the blow (4),
    the blade flung wide; he doubles forward over the blade (14) and lets it fall point down before him (24), the fist
    slack on its grip; his body sags and curls forward (to 60), his left arm hangs, his wings droop, folding down over
    his back (40 to 90), and he bows his head (to 96). The gems gutter out (110 to 126: only a death in a realm, by a
    command, shows one) and he hangs still. A flier's clip (``airborne``): a command's kill in a realm plays it on the
    ground, the blade then through the floor (a known limit)."""
    c = Clip("death", tk(TIMINGS.scene("death", "cinematic")), loop="hold")
    rots(c, {
        "torso": [(0, Z), (4, (-12, 10, 0), "snap"), (14, (16, -4, 0)), (24, (10, 0, 0)), (60, (18, 0, 0)), (96, (20, 0, 0)),
                  (140, (21, 0, 0))],
        "neck": [(0, Z), (4, (-6, 0, 0), "snap"), (14, (6, 0, 0)), (24, (2, 0, 0)), (66, (2, 0, 0)), (96, (8, -4, 0)),
                 (140, (9, -4, 0))],
        "head": [(0, Z), (4, (-10, 0, 0), "snap"), (14, (8, 0, 0)), (24, Z), (66, (-4, 0, 0)), (96, (12, 0, 0)),
                 (140, (13, 0, 0))],
    })
    hip = T((0, Z), (4, (0, -1.0, 1.6), "snap"), (14, (0, -1.6, 0.2)), (24, (0, -1.8, 0)), (60, (0, -2.4, 0.4)),
            (140, (0, -2.4, 0.4)))
    legs(c, hip=hip, body_rot=T((0, Z), (4, (-4, 6, 0), "snap"), (14, (6, -2, 0)), (24, (4, 0, 0)), (60, (8, 0, 0)),
                                (140, (8, 0, 0))),
         feet=hover_feet(follow=hip))
    slack = At((-6.0, 27.0, -12.0), (-60, 0, 10, -40))
    arm(c, "right", [(0, DEATH_FIST), (4, At((-14.5, 30, 0), (-30, 0, 60, -20)), "snap"), (14, HOME_FIST),
                     (19, At((-10.5, 28.5, -10.5), (-60, 0, 25, -40))), (24, At((-6.0, 30.0, -12.0), (-80, 0, 0, -50))),
                     (60, slack), (140, slack)])
    hang = Aim((0.0, -0.85, -0.53), (0, 0, -1))
    blade(c, [(0, DEATH_SWORD), (4, Aim((-0.92, 0.3, 0.25)), "snap"), (14, HOME_BLADE), (19, Aim((-0.7, -0.35, -0.62))),
              (24, Aim((0.02, -0.93, -0.36), (0, 0, -1))), (60, hang), (140, hang)])
    arm(c, "left", [(0, R0), (4, ((30, 0, -40), (-10, 0, 0)), "snap"), (14, ((-50, 0, 20), (-60, 0, 0))),
                    (40, ((-50, 0, 20), (-60, 0, 0))), (60, ((-10, 0, -8), (-20, 0, 0))), (140, ((-6, 0, -6), (-16, 0, 0)))])
    rots(c, {"cape": [(0, Z), (14, (4, 0, 0)), (60, (8, 0, 0)), (140, (8, 0, 0))],
             "tabard": [(0, Z), (36, Z), (60, (-10, 0, 0)), (140, (-10, 0, 0))]})
    # drooping: the tips lowered past level, the feathers folding down over his back behind the cape (40 to 90); tilted
    # with the cape's swing as he doubles over (14 to 90) and set back a little as they fold, clear of his back
    tilt = T((0, Z), (14, (4, 0, 0)), (50, (7, 0, 0)), (90, Z), (140, Z))
    droop = T((0, Z), (40, Z), (90, (0, 0, -90)), (140, (0, 0, -90)))
    for s, nm in SIDES:
        c.f(f"b3b_wing_{nm}", "rotation", lambda t, s=s: np.asarray(M(np.add(tilt(t), droop(t)), s), float))
        c.pos(f"b3b_wing_{nm}", K((0, Z), (40, Z), (70, (0, 0, 0.4)), (140, (0, 0, 0.4))))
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
    """The 2.0 set: the four realms' loops and his ascended form's (the hover and the flight), the scenes (the break and
    the death in the air with them), the 1.x "phase", and the attacks made to his timings, his ascended moves with them
    (the postures' blends from rest checked first)."""
    blend_check()
    intro = anim_intro()
    scene_blend_check(intro)
    return ([anim_idle_p(p) for p in range(4)] + [anim_idle_hover()] + [anim_walk_p(p) for p in range(4)] + [anim_fly()]
            + [intro] + [anim_phase_p(p) for p in (1, 2, 3)] + [anim_phase_break()]
            + [anim_death(), anim_stagger(), anim_phase_legacy()]
            + [f() for f in ATTACK_CLIPS] + [f() for f in FINALE_CLIPS] + [f() for f in GIANT_CLIPS])
