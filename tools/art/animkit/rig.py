"""Rig toolkit for authoring boss clips to gameplay timings (Bedrock conventions as in anim_helpers.py), for every boss
family: the family's geometry module (titans/geo_preview or bosses/geo_preview, same maths) is passed in, never
imported here.

* Ticks: ``tk(n)`` turns game ticks into clip seconds, so keys read like the timing table (impact = windup ticks).
* Forward kinematics on the model as built (``Rig(model, gp)``): the same maths geo_preview uses to mirror GeckoLib, so
  a point solved here lands where the preview and the game draw it.
* ``Legs``: exact two-bone leg IK. The pelvis moves and turns, each foot stays where it is told (planted by default)
  and flat, the knees point forward (or out by ``knee_out``). Leg bones that hang from the root, as on the titans.
  ``apply(..., continuous=True)`` keys the solved rotations through ``animkit.euler.track``.
* ``reach``: numeric arm IK. With every other bone posed as the clip has it at time t, finds the arm and forearm
  angles that put a point of the fist on a target (a fist on the ground, a hand round a victim).
* ``solve``: a contact through ``reach``: strict or loose, or set on the ground by the hand's lowest corner
  (``ground=``), the arm's own position keys allowed for, recorded on the clip; ``check_contacts`` measures every
  recorded contact again in the finished clip (the Magma Titan's, moved here for every titan).
* ``clip_pose``: a Clip's pose at time t, as geo_preview.bone_matrices takes it.

The checks that use it are in animkit/check.py, the preview sheets in animkit/sheet.py.
"""
import math

import numpy as np
from scipy.optimize import least_squares

from . import euler
from .clip import TICK, Chain, tk  # noqa: F401  (re-exported: rig.tk is what the anim scripts write keys with)


def clip_pose(clip, t, skip=()):
    """The clip's pose at t: {bone: {'rotation'|'position'|'scale': vec}} (geo_preview.sample_anim's form)."""
    pose = {}
    for (bone, chan) in clip.parts:
        if bone in skip:
            continue
        pose.setdefault(bone, {})[chan] = clip.eval(bone, chan, t)
    return pose


class Rig:
    """Forward kinematics of a built model (a lib's Model, or a geo dict as gp.load_geo returns it); ``gp`` is the
    family's geo_preview module."""

    def __init__(self, model, gp):
        self.gp = gp
        if hasattr(model, "to_json"):
            if model.tw is None:
                model.pack()
            geo = gp.load_geo(model.to_json())
        else:
            geo = model
        self.geo = geo
        self.bones = {b["name"]: b for b in geo["bones"]}

    def rot(self, e):
        return self.gp.rot_b(e)

    def euler(self, m):
        return np.array(self.gp.euler_from_matrix(m))

    def pivot(self, bone):
        return np.array(self.bones[bone].get("pivot", [0, 0, 0]), dtype=float)

    def rest_rot(self, bone):
        return np.array(self.bones[bone].get("rotation", [0, 0, 0]), dtype=float)

    def rests(self):
        """{bone: rest rotation} of the bones that have one (``euler.sample_finer``'s rests, ``euler.check``'s)."""
        return {name: tuple(float(x) for x in self.rest_rot(name)) for name in self.bones if np.any(self.rest_rot(name))}

    def matrices(self, pose=None):
        return self.gp.bone_matrices(self.geo, pose or {})

    def point(self, mats, bone, p):
        """World (model space) position of a bind-space point that moves with ``bone``."""
        return (mats[bone] @ np.r_[np.asarray(p, dtype=float), 1.0])[:3]

    def descendants(self, bone):
        out = {bone}
        changed = True
        while changed:
            changed = False
            for b in self.geo["bones"]:
                if b.get("parent") in out and b["name"] not in out:
                    out.add(b["name"])
                    changed = True
        return out


# ------------------------------------------------------------------------------------------------ legs


class Legs:
    """Two-bone IK for legs parented to the root (hip -> knee -> ankle -> foot), keeping each foot planted and flat.

    ``apply`` takes over the body bone's position and rotation and every leg bone: pass the pelvis motion as
    functions of t, and optionally where each foot goes (an offset of its ankle from rest, plus the foot's own world
    rotation for a heel lift, a toe-off, a turned foot). The hips follow the pelvis, so the thighs stay under it
    when it turns or tilts.
    """
    # Whether the leg bones hang from the body bone (``BodyLegs``): then the body's turn and offset carry the soles too.
    HUNG = False

    def __init__(self, rig, body="body", sides=(("right", -1), ("left", 1)), names=("{}_leg", "{}_shin", "{}_foot")):
        self.rig = rig
        self.body = body
        self.body_pivot = rig.pivot(body)
        self.sides = []
        for nm, s in sides:
            leg, shin, foot = (n.format(nm) for n in names)
            for b in (leg, shin, foot):
                assert not np.any(rig.rest_rot(b)), f"{b} has a rest rotation; Legs assumes none"
            hip, knee, ankle = rig.pivot(leg), rig.pivot(shin), rig.pivot(foot)
            self.sides.append(dict(name=nm, s=s, leg=leg, shin=shin, foot=foot, hip=hip, ankle=ankle,
                                   thigh=knee - hip, shank=ankle - knee))

    def solve(self, hip_off, body_rot, feet, knee_out=0.0, hinge_follow=0.5):
        """One pose. hip_off: pelvis offset; body_rot: pelvis euler; feet: {side: (ankle_offset, foot_euler)}.
        Returns {bone: {'position': v, 'rotation': v}}."""
        rot, euler = self.rig.rot, self.rig.euler
        out = {self.body: {"position": np.asarray(hip_off, float), "rotation": np.asarray(body_rot, float)}}
        Rb = rot(body_rot)
        pelvis_yaw = math.degrees(math.atan2(-Rb[2, 0], Rb[0, 0]))  # yaw of the pelvis' x axis
        for sd in self.sides:
            H = self.body_pivot + Rb @ (sd["hip"] - self.body_pivot) + np.asarray(hip_off, float)
            a_off, f_eul = feet.get(sd["name"], ((0, 0, 0), (0, 0, 0)))
            A = sd["ankle"] + np.asarray(a_off, float)
            Rf = rot(f_eul)
            foot_yaw = math.degrees(math.atan2(-Rf[2, 0], Rf[0, 0]))
            t_v, s_v = sd["thigh"], sd["shank"]
            v = A - H
            L1, L2 = np.linalg.norm(t_v), np.linalg.norm(s_v)
            d = np.linalg.norm(v)
            d = min(max(d, abs(L1 - L2) + 1e-3), L1 + L2 - 1e-4)
            v = v / np.linalg.norm(v) * d
            # knee bend: rotation about local x by alpha (effective), shin bottom swinging back (+z)
            # |t + Rx(a) s|^2 = |t|^2 + |s|^2 + 2 t.(Rx(a) s)
            ty, tz = t_v[1], t_v[2]
            sy, sz = s_v[1], s_v[2]
            # t.(Rx s) = ty*(c*sy - sn*sz) + tz*(sn*sy + c*sz) = c*(ty*sy + tz*sz) + sn*(tz*sy - ty*sz)
            A1, B1 = ty * sy + tz * sz, tz * sy - ty * sz
            rhs = (d * d - L1 * L1 - L2 * L2) / 2
            K = math.hypot(A1, B1)
            phi = math.atan2(B1, A1)
            c = max(-1.0, min(1.0, rhs / K))
            cands = [phi + math.acos(c), phi - math.acos(c)]

            def shin_back(a):
                Rx = np.array([[1, 0, 0], [0, math.cos(a), -math.sin(a)], [0, math.sin(a), math.cos(a)]])
                return (Rx @ s_v)[2]
            alpha = max(cands, key=lambda a: (shin_back(a), -abs(a)))
            Rx = np.array([[1, 0, 0], [0, math.cos(alpha), -math.sin(alpha)], [0, math.sin(alpha), math.cos(alpha)]])
            u = t_v + Rx @ s_v                       # leg vector in the thigh's frame (x = 0)
            # hinge: world x turned by the blend of pelvis and foot yaw, then swung out by knee_out
            yaw = math.radians(pelvis_yaw * hinge_follow + foot_yaw * (1 - hinge_follow))
            hx = np.array([math.cos(yaw), 0.0, -math.sin(yaw)])
            vh = v / d
            hx = hx - (hx @ vh) * vh
            hx /= np.linalg.norm(hx)
            if knee_out:
                ang = math.radians(knee_out) * sd["s"]     # knee towards its own side
                k = vh
                hx = hx * math.cos(ang) + np.cross(k, hx) * math.sin(ang) + k * (k @ hx) * (1 - math.cos(ang))
            uh = u / np.linalg.norm(u)
            src = np.column_stack([np.array([1.0, 0, 0]), uh, np.cross([1.0, 0, 0], uh)])
            dst = np.column_stack([hx, vh, np.cross(hx, vh)])
            Rl = dst @ src.T
            Rs = Rx
            R_foot = (Rl @ Rs).T @ Rf
            out[sd["leg"]] = {"position": H - sd["hip"], "rotation": euler(Rl)}
            out[sd["shin"]] = {"rotation": euler(Rs)}
            out[sd["foot"]] = {"rotation": euler(R_foot)}
        return out

    def apply(self, clip, hip=None, body_rot=None, feet=None, knee_out=None, hinge_follow=0.5, continuous=False,
              planted=None, shared_cache=False):
        """Writes the body and leg channels of ``clip``. hip(t) -> (x, y, z) pelvis offset; body_rot(t) -> euler;
        feet(t) -> {side: (ankle_offset, foot_euler)}; knee_out(t) -> degrees. All optional (default: rest).

        ``continuous``: the solved leg rotations (thigh, shin, foot) are keyed through ``animkit.euler.track``, so a
        foot that tips past 180 as it kneels, or a solve that comes out on the other branch, never spins a bone the long
        way round between two keys; the clip then calls ``euler.settle`` once it has all its channels. The tracks' grid
        solves are cached apart from the samples' (see below), or with them (``shared_cache``: the bosses family's walkers
        were baked so, by the lane's local helper before it moved here, and their files stay as they are).

        ``planted`` (units): each leg's channels are reduced together in the bake (``animkit.clip.Chain``) so that a sole
        on the ground (its lowest corner within ``PLANTED_Y`` of it, as authored) stays within that of where it was
        authored: the per-channel 0.35 degrees let one drift up to ~0.07 across the leg's three bones."""
        zero = lambda t: (0.0, 0.0, 0.0)
        hip = hip or zero
        body_rot = body_rot or zero
        feet = feet or (lambda t: {})
        knee_out = knee_out or (lambda t: 0.0)
        def cached():
            cache = {}

            def at(t):
                key = round(t, 6)
                if key not in cache:
                    cache[key] = self.solve(hip(t), body_rot(t), feet(t), knee_out(t), hinge_follow)
                return cache[key]
            return at
        at = cached()
        # the continuous tracks walk a grid of their own (euler.Continuous): their solves go to a cache of their own, so
        # the other channels see exactly the times they saw before (a solve cached at a grid time a hair off a sample
        # time would move them by float noise, and the key reduction would then choose other, equally good keys)
        at_grid = cached() if continuous and not shared_cache else at

        bones = [(self.body, "position"), (self.body, "rotation")]
        for sd in self.sides:
            bones += [(sd["leg"], "position"), (sd["leg"], "rotation"), (sd["shin"], "rotation"), (sd["foot"], "rotation")]
        for b, ch in bones:
            if continuous and ch == "rotation" and b != self.body:
                euler.track(clip, b, lambda t, b=b: at_grid(t)[b]["rotation"], self.rig.rest_rot(b))
            else:
                clip.f(b, ch, lambda t, b=b, ch=ch: at(t)[b][ch])
        if planted is not None:
            chains = clip.__dict__.setdefault("chains", [])
            for sd in self.sides:
                chains.append(Chain(self.sole_channels(sd), self.sole_error(sd), planted))
        return at

    def sole_channels(self, sd):
        """The channels a leg's sole hangs from, which its ``Chain`` reduces together: the thigh's offset and turn, the
        shin's and the foot's turns, and the body's offset and turn where the legs hang from it (``HUNG``)."""
        chans = [(sd["leg"], "position"), (sd["leg"], "rotation"), (sd["shin"], "rotation"), (sd["foot"], "rotation")]
        return chans + ([(self.body, "position"), (self.body, "rotation")] if self.HUNG else [])

    def sole_corners(self, sd):
        """The four corners of a leg's sole, bind space: the bottom of its foot's biggest box (``check.soles``'s)."""
        foot = self.rig.bones[sd["foot"]]
        cube = max(foot["cubes"], key=lambda c: c["size"][0] * c["size"][2])
        o, z = np.array(cube["origin"], float), np.array(cube["size"], float)
        cm = self.rig.gp.cube_matrix(np.eye(4), cube)
        return np.array([(cm @ np.r_[o[0] + fx * z[0], o[1], o[2] + fz * z[2], 1.0])[:3] for fx in (0, 1) for fz in (0, 1)])

    def pivoted(self, feet):
        """``feet`` (t -> {side: (ankle offset, foot euler)}) with each foot rolling on its sole: where a foot is turned
        (a toe-off, a heel strike, a foot tipped to its side) its ankle moves so that the sole's lowest corner is where
        that corner is under the flat foot at that offset. A toe then pivots off the ground and a heel lands, where
        turning the foot about its ankle would drag them along it (``check.foot_slide`` measures every corner on the
        ground). A flat foot is left as it is."""
        rel = {sd["name"]: self.sole_corners(sd) - sd["ankle"] for sd in self.sides}

        def f(t):
            out = dict(feet(t))
            for nm, (a_off, eul) in list(out.items()):
                if nm not in rel or not np.any(np.asarray(eul, float)):
                    continue
                turned = rel[nm] @ self.rig.rot(eul).T
                k = int(np.argmin(turned[:, 1]))
                out[nm] = (tuple(np.asarray(a_off, float) + rel[nm][k] - turned[k]), eul)
            return out
        return f

    def sole_error(self, sd):
        """A ``Chain`` error for one leg: at each sample where its sole is on the ground as authored (the lowest corner
        of the foot's biggest box within ``PLANTED_Y``), how far the reduced channels put that sole's corners from the
        authored ones (forward kinematics from the root, as geo_preview's: the legs hang from it, or from the body bone
        under it, ``HUNG``, whose turn about its pivot and offset then carry them)."""
        rig = self.rig
        corners = self.sole_corners(sd)
        piv = [rig.pivot(sd[k]) for k in ("leg", "shin", "foot")]
        chans = [(sd["leg"], "rotation"), (sd["shin"], "rotation"), (sd["foot"], "rotation")]
        body, body_piv = (self.body, "rotation"), self.body_pivot

        def soles(v):
            n = len(next(iter(v.values())))
            pos = v.get((sd["leg"], "position"), np.zeros((n, 3)))
            R = [rots(v[ch]) if ch in v else np.broadcast_to(np.eye(3), (n, 3, 3)) for ch in chans]
            p = np.broadcast_to(corners, (n, 4, 3))
            for k in (2, 1, 0):          # foot, then shin, then thigh: p = pivot + R (p - pivot)
                p = piv[k] + np.einsum("nij,nkj->nki", R[k], p - piv[k])
            p = p + pos[:, None, :]
            if self.HUNG:                # then the body the thighs hang from: its turn about its pivot, its offset
                Rb = rots(v[body]) if body in v else np.broadcast_to(np.eye(3), (n, 3, 3))
                p = body_piv + np.einsum("nij,nkj->nki", Rb, p - body_piv)
                p = p + v.get((self.body, "position"), np.zeros((n, 3)))[:, None, :]
            return p

        def error(at, vals, approx):
            a, b = soles(vals), soles(approx)
            down = a[:, :, 1].min(axis=1) <= PLANTED_Y
            return np.where(down, np.linalg.norm(a - b, axis=2).max(axis=1), 0.0)
        # the samples it judges: the sole on the ground as authored (the chain looks at its contacts' edges)
        error.down = lambda at, vals: soles(vals)[:, :, 1].min(axis=1) <= PLANTED_Y
        return error



# A sole is on the ground, for ``Legs.apply(..., planted=)``, when its lowest corner is within this of it (units).
PLANTED_Y = 0.02
# What ``Legs.apply(..., planted=PLANTED_DRIFT)`` holds a planted sole to (units): half the 0.01 it may drift, so the
# frames GeckoLib shows between the bake's samples stay under that too.
PLANTED_DRIFT = 0.005


def rots(e):
    """(n, 3) Bedrock Euler degrees to (n, 3, 3) matrices, as geo_preview.rot_b: Rz(-z) Ry(y) Rx(-x) (animkit.played
    batches with it too)."""
    x, y, z = (np.radians(np.asarray(e, float)[:, i]) for i in range(3))
    cx, sx, cy, sy, cz, sz = np.cos(-x), np.sin(-x), np.cos(y), np.sin(y), np.cos(-z), np.sin(-z)
    n = len(x)
    o, i1 = np.zeros(n), np.ones(n)
    Rx = np.stack([np.stack([i1, o, o], -1), np.stack([o, cx, -sx], -1), np.stack([o, sx, cx], -1)], -2)
    Ry = np.stack([np.stack([cy, o, sy], -1), np.stack([o, i1, o], -1), np.stack([-sy, o, cy], -1)], -2)
    Rz = np.stack([np.stack([cz, -sz, o], -1), np.stack([sz, cz, o], -1), np.stack([o, o, i1], -1)], -2)
    return Rz @ Ry @ Rx


class BodyLegs(Legs):
    """``Legs`` for a model whose leg bones hang from the body bone (the Sentinel Construct, the Ender Colossus, the Void
    Sovereign, the Sun Herald): the same pose, written in the body's frame. The body bone's offset and turn already carry
    the hips, so each thigh gets no offset and the rotation that, under the body's, gives the solved thigh; the shins and
    feet are relative to their thighs either way. ``apply`` is ``Legs``'s; ``solve`` runs ``Legs.solve`` and then rewrites
    each thigh in the body's frame.

    It assumes each thigh hangs straight from the body bone and the body bone has no rest rotation: a rig with a bone
    between them (hips) or a rotated body would get wrong IK without a word, so the constructor refuses both.

    ``apply(..., planted=)`` reduces the body's channels with each leg's (``HUNG``): the body carries the soles."""
    HUNG = True

    def __init__(self, rig, body="body", sides=(("right", -1), ("left", 1)), names=("{}_leg", "{}_shin", "{}_foot")):
        super().__init__(rig, body, sides, names)
        assert not np.any(rig.rest_rot(body)), f"{body} has a rest rotation; BodyLegs assumes none"
        for sd in self.sides:
            parent = rig.bones[sd["leg"]].get("parent")
            assert parent == body, f"{sd['leg']} hangs from {parent!r}, not {body!r}; BodyLegs needs it under the body"

    def solve(self, hip_off, body_rot, feet, knee_out=0.0, hinge_follow=0.5):
        out = super().solve(hip_off, body_rot, feet, knee_out, hinge_follow)
        Rb = self.rig.rot(body_rot)
        for sd in self.sides:
            leg = out[sd["leg"]]
            leg["rotation"] = self.rig.euler(Rb.T @ self.rig.rot(leg["rotation"]))
            leg["position"] = np.zeros(3)
        return out


def stride(speed, size, duty, period):
    """Half a walk's stride (model units: how far a planted foot slides each side of the hip) for its planted feet to
    keep to the ground. The ground passes under the boss at ``speed`` (model pixels a second: the timings' ``walk_speed``
    of the stage), its model drawn ``size`` times its size (``stage_size``), and a foot stays planted for ``duty`` of a
    ``period``-second cycle, sliding back 2 x half in it: so half = speed / size x duty x period / 2. Scale the stride
    by the stage's size and speed, or choose the cycle (``period``) for the stride wanted; ``check.foot_slide`` measures
    the finished clip."""
    return speed / size * duty * period / 2.0


def step_arc(t, t0, t1, frm, to, lift):
    """An ankle offset that steps from ``frm`` to ``to`` between t0 and t1, lifting ``lift`` units at mid-step."""
    frm, to = np.asarray(frm, float), np.asarray(to, float)
    if t <= t0:
        return frm
    if t >= t1:
        return to
    f = (t - t0) / (t1 - t0)
    e = f * f * (3 - 2 * f)
    p = frm + (to - frm) * e
    p[1] += lift * math.sin(math.pi * f)
    return p


def step_close(u, vH, lift, swing):
    """One foot's path over half of a step-and-close walk loop (u from 0 to 1): planted (sliding back at the ground speed,
    ``vH`` pixels a half loop) but through its ``swing`` (u from, to), in which it lifts ``lift`` and steps to where it
    lands (the leading foot ahead of the hips, the closing one beside the leading foot); under the hips again at u = 1.
    Returns (z, y, pitch). The Void Sovereign's processional walk and the First Ascendant's walks."""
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


# ------------------------------------------------------------------------------------------------ arms


class Reach:
    def __init__(self, arm, fore, err):
        self.arm, self.fore, self.err = arm, fore, err

    def __repr__(self):
        f = lambda v: "(" + ", ".join(f"{x:.1f}" for x in v) + ")"
        return f"Reach(arm={f(self.arm)}, fore={f(self.fore)}, err={self.err:.2f})"


def reach(rig, clip, t, arm, fore, point, target, guess, reg=(0.003, 0.03, 0.004, 0.002), bounds=None, extra=None):
    """Arm and forearm rotations (animation values, on top of the rest pose) that bring ``point`` (bind space, on
    ``fore``) to ``target`` (model space) at time t, with every other bone posed as ``clip`` has it there.

    guess: (arm_rx, arm_ry, arm_rz, fore_rx); the solution stays near it (``reg``, per angle: the arm's twist is
    held hardest, a twist is what makes a reached pose look broken). bounds: ((lo...), (hi...)) for the
    same four. extra: {bone: {chan: vec}} to add to the pose (a track you have not written yet)."""
    skip = rig.descendants(arm)
    base = clip_pose(clip, t, skip=skip)
    if extra:
        for b, chs in extra.items():
            base.setdefault(b, {}).update({k: np.asarray(v, float) for k, v in chs.items()})
    target = np.asarray(target, float)
    guess = np.asarray(guess, float)

    def pose_for(x):
        p = dict(base)
        p[arm] = {"rotation": np.array([x[0], x[1], x[2]])}
        p[fore] = {"rotation": np.array([x[3], 0.0, 0.0])}
        return p

    def res(x):
        m = rig.matrices(pose_for(x))
        e = rig.point(m, fore, point) - target
        return np.r_[e, np.sqrt(np.broadcast_to(np.asarray(reg, float), 4)) * (x - guess)]

    lo, hi = bounds or ((-220, -60, -120, -150), (90, 60, 120, 8))
    g = np.clip(guess, np.asarray(lo) + 1e-6, np.asarray(hi) - 1e-6)
    r = least_squares(res, g, bounds=(lo, hi), diff_step=1e-3)
    x = r.x
    err = float(np.linalg.norm(res(x)[:3]))
    return Reach(np.array([x[0], x[1], x[2]]), np.array([x[3], 0.0, 0.0]), err)


# A hand set on the ground (``solve(..., ground=d)``): its lowest corner must end within GROUND_TOL (units) of its depth,
# after solve's iterations and in the finished clip; the iterations stop within GROUND_STOP of it (GROUND_ITERS at most:
# a turned fist's corner moves as the arm turns, so each settles a share of what is left).
GROUND_TOL, GROUND_STOP, GROUND_ITERS = 0.05, 0.02, 8
# ``solve(..., follow=)``: it repeats until what the later step adds moves less than FOLLOW_STOP (units), at most
# FOLLOW_ITERS times.
FOLLOW_STOP, FOLLOW_ITERS = 0.005, 6


def arm_shift(rig, clip, t, arm, extra=None):
    """How far the clip's own position channel of ``arm`` moves the arm at time t (model space; the position keys a clip
    writes, a stage pose's), plus ``extra`` (a position a later step will add: a shrug). ``reach`` poses the arm without
    it, so ``solve`` aims that much short and the hand lands on its target in the final pose."""
    pos = clip.eval(arm, "position", t)
    if extra is not None:
        pos = (np.zeros(3) if pos is None else pos) + np.asarray(extra, float)
    if pos is None or not np.any(np.abs(pos) > 1e-9):
        return np.zeros(3)
    pose = clip_pose(clip, t, skip=rig.descendants(arm))
    piv = rig.pivot(arm)
    before = rig.point(rig.matrices(pose), arm, piv)
    pose[arm] = {"position": np.asarray(pos, float)}
    return rig.point(rig.matrices(pose), arm, piv) - before


def lowest(rig, clip, t, arm, fore, r, corners, extra=None):
    """The lowest of ``corners`` (bind space, on ``fore``: a fist's box) in model y at time t, the arm and forearm as
    ``r`` (a Reach) has them and the arm moved by the clip's own position channel (plus ``extra``, as ``arm_shift``)."""
    pose = clip_pose(clip, t, skip=rig.descendants(arm))
    pose[arm] = {"rotation": np.asarray(r.arm, float)}
    pos = clip.eval(arm, "position", t)
    if extra is not None:
        pos = (np.zeros(3) if pos is None else pos) + np.asarray(extra, float)
    if pos is not None:
        pose[arm]["position"] = np.asarray(pos, float)
    pose[fore] = {"rotation": np.asarray(r.fore, float)}
    m = rig.matrices(pose)
    return min(rig.point(m, fore, p)[1] for p in corners)


def solve(rig, clip, t, arm, fore, point, target, guess, strict=None, ground=None, corners=None, verify=True, label=None,
          follow=None, **kw):
    """A contact: the arm and forearm rotations (``reach``) that put ``point`` (bind space, on ``fore``) on ``target``
    (model space) at time t, every other bone as the clip has it there.

    - ``strict`` (units): a contact the gameplay depends on; missing it by more fails the build. A looser one (a hand on
      the ground) only warns past a unit.
    - ``ground`` (units): the hand is set on the ground instead, its lowest corner (of ``corners``: a turned fist's
      corner reaches lower than its underside's middle) ``ground`` units into it, the target's height moved until it
      is so; it must end within GROUND_TOL of that.
    - The arm's own position channel at t (``arm_shift``) is allowed for, so write those keys before the solve; and
      ``follow``, what a later step adds to it for the solved arm rotation (a shrug: follow(arm rotation) -> position):
      the solve repeats until that settles.
    - ``verify``: the contact is recorded on the clip (``clip.contacts``) and measured again in the finished clip
      (``check_contacts``): keys written after the solve must not move it. False for a pose solved at one time and keyed
      at others.

    ``label`` names the hand in messages. Returns the Reach."""
    label = label or fore
    tick = t / TICK
    if ground is not None:
        assert corners, f"{clip.name} t{tick:g}: a hand set on the ground needs its corners"
    goal = np.asarray(target, float)
    extra = None
    for _ in range(FOLLOW_ITERS if follow is not None else 1):
        shift = arm_shift(rig, clip, t, arm, extra)
        aim = lambda: tuple(goal - shift)
        r = reach(rig, clip, t, arm, fore, point, aim(), guess, **kw)
        for _ in range(GROUND_ITERS if ground is not None else 0):
            low = lowest(rig, clip, t, arm, fore, r, corners, extra)
            if abs(low + ground) <= GROUND_STOP:
                break
            goal = goal + np.array([0.0, -ground - low, 0.0])
            r = reach(rig, clip, t, arm, fore, point, aim(), tuple(r.arm) + (r.fore[0],), **kw)
        if follow is None:
            break
        nxt = np.asarray(follow(r.arm), float)
        if extra is not None and float(np.abs(nxt - extra).max()) < FOLLOW_STOP:
            break
        extra, guess = nxt, tuple(r.arm) + (r.fore[0],)
    if ground is not None:
        low = lowest(rig, clip, t, arm, fore, r, corners, extra)
        assert abs(low + ground) <= GROUND_TOL,             f"{clip.name} t{tick:g}: the {label}'s lowest corner ends at {low:.2f}, not {-ground:.2f}, after the solve"
    if strict is not None:
        assert r.err <= strict, f"{clip.name} t{tick:g}: the {label} cannot reach its target, misses by {r.err:.2f}"
    elif r.err > 1.0:
        print(f"  ! {clip.name} t{tick:g} {label} misses its target by {r.err:.1f}")
    if verify:
        if not hasattr(clip, "contacts"):
            clip.contacts = []
        clip.contacts.append(dict(t=t, arm=arm, fore=fore, point=point, goal=goal, strict=strict, ground=ground,
                                  corners=corners, err=r.err, label=label))
    return r


def check_contacts(rig, clip):
    """Each contact ``solve`` recorded, measured in the finished clip (every key and function in: call it once the clip
    has them all, a shrug too): a strict one must still be within its tolerance, a hand set on the ground within
    GROUND_TOL of its depth; a loose one that moved off its target by more than a unit since the solve warns. Returns
    the contacts' final errors."""
    out = []
    for k in getattr(clip, "contacts", []):
        tick = k["t"] / TICK
        m = rig.matrices(clip_pose(clip, k["t"]))
        err = float(np.linalg.norm(rig.point(m, k["fore"], k["point"]) - k["goal"]))
        if k["ground"] is not None:
            low = min(rig.point(m, k["fore"], p)[1] for p in k["corners"])
            assert abs(low + k["ground"]) <= GROUND_TOL,                 f"{clip.name} t{tick:g}: the finished clip moves the {k['label']}'s lowest corner to {low:.2f}, not {-k['ground']:.2f}"
        if k["strict"] is not None:
            assert err <= k["strict"], f"{clip.name} t{tick:g}: the finished clip moves the {k['label']} {err:.2f} off its target"
        elif err > max(1.0, k["err"] + 0.25):
            print(f"  ! {clip.name} t{tick:g} {k['label']}: {err:.1f} off its target in the finished clip (solved {k['err']:.1f})")
        out.append(err)
    return out


def shrug_pos(rig, arm, s, a, out, up):
    """The shrug of an arm turned by ``a`` (its rotation channel, on top of its rest): an arm raised past 60 degrees lifts
    its shoulder out of the trunk (``out`` units to its side ``s``, ``up`` units up), in full at 140, so a pauldron over
    the shoulder pivot does not swing into the head. The position its arm bone moves by."""
    down = rig.rot(rig.rest_rot(arm) + a) @ np.array([0.0, -1.0, 0.0])
    raise_deg = math.degrees(math.acos(max(-1.0, min(1.0, -down[1]))))
    k = min(1.0, max(0.0, (raise_deg - 60.0) / 80.0))
    k = k * k * (3 - 2 * k)
    return (s * out * k, up * k, 0.0)


def shrug(rig, clip, sides, out, up):
    """Every arm's shrug (``shrug_pos``) on its position channel, read from its rotation as the clip has it: call it once
    the arms are keyed. sides: ((s, name), ...), the arm bones "{name}_arm". A contact solved before it allows for it
    with ``solve(..., follow=lambda a: shrug_pos(...))``."""
    for s, nm in sides:
        arm = f"{nm}_arm"

        def f(t, s=s, arm=arm):
            a = clip.eval(arm, "rotation", t)
            if a is None:
                return (0.0, 0.0, 0.0)
            return shrug_pos(rig, arm, s, a, out, up)
        clip.f(arm, "position", f)


def world_point(rig, clip, t, bone, p):
    """Where a bind-space point of ``bone`` is at time t of the clip."""
    return rig.point(rig.matrices(clip_pose(clip, t)), bone, p)
