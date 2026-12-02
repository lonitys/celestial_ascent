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
* ``clip_pose``: a Clip's pose at time t, as geo_preview.bone_matrices takes it.

The checks that use it are in animkit/check.py, the preview sheets in animkit/sheet.py.
"""
import math

import numpy as np
from scipy.optimize import least_squares

from . import euler
from .clip import TICK, tk  # noqa: F401  (re-exported: rig.tk is what the anim scripts write keys with)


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

    def apply(self, clip, hip=None, body_rot=None, feet=None, knee_out=None, hinge_follow=0.5, continuous=False):
        """Writes the body and leg channels of ``clip``. hip(t) -> (x, y, z) pelvis offset; body_rot(t) -> euler;
        feet(t) -> {side: (ankle_offset, foot_euler)}; knee_out(t) -> degrees. All optional (default: rest).

        ``continuous``: the solved leg rotations (thigh, shin, foot) are keyed through ``animkit.euler.track``, so a
        foot that tips past 180 as it kneels, or a solve that comes out on the other branch, never spins a bone the long
        way round between two keys; the clip then calls ``euler.settle`` once it has all its channels."""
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
        at_grid = cached() if continuous else at

        bones = [(self.body, "position"), (self.body, "rotation")]
        for sd in self.sides:
            bones += [(sd["leg"], "position"), (sd["leg"], "rotation"), (sd["shin"], "rotation"), (sd["foot"], "rotation")]
        for b, ch in bones:
            if continuous and ch == "rotation" and b != self.body:
                euler.track(clip, b, lambda t, b=b: at_grid(t)[b]["rotation"], self.rig.rest_rot(b))
            else:
                clip.f(b, ch, lambda t, b=b, ch=ch: at(t)[b][ch])
        return at


class BodyLegs(Legs):
    """``Legs`` for a model whose leg bones hang from the body bone (the Sentinel Construct, the Ender Colossus, the Void
    Sovereign, the Sun Herald): the same pose, written in the body's frame. The body bone's offset and turn already carry
    the hips, so each thigh gets no offset and the rotation that, under the body's, gives the solved thigh; the shins and
    feet are relative to their thighs either way. ``apply`` is ``Legs``'s; ``solve`` runs ``Legs.solve`` and then rewrites
    each thigh in the body's frame.

    It assumes each thigh hangs straight from the body bone and the body bone has no rest rotation: a rig with a bone
    between them (hips) or a rotated body would get wrong IK without a word, so the constructor refuses both."""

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


def world_point(rig, clip, t, bone, p):
    """Where a bind-space point of ``bone`` is at time t of the clip."""
    return rig.point(rig.matrices(clip_pose(clip, t)), bone, p)
