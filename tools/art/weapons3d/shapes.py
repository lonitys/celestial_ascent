"""Shapes that follow a curve, for weapons whose limbs turn further than 45 degrees (elkit's ``limb``, ``line`` and
``mirror`` stay below that): boxes placed by a direction in the x-y plane, chains of them, a string at any angle, a ring.

A direction is given in degrees from +Y toward -X, in steps of 22.5: 0 is up a bow's upper limb, 90 is where the arrow
flies, -90 toward the string. Its ``out`` side is the one on its left: a bow's back, the inside of a crossbow's jaw."""
import math

import numpy as np

import elkit as K


def direction(deg):
    """The box's own axis and its turn about z for a direction."""
    deg = (deg + 180) % 360 - 180
    if -45 <= deg <= 45:
        return (0, 1, 0), deg
    if 45 < deg <= 135:
        return (-1, 0, 0), deg - 90
    if -135 <= deg < -45:
        return (1, 0, 0), deg + 90
    return (0, -1, 0), deg - 180 if deg > 0 else deg + 180


def lies(deg):
    """Which way a bar's own axis lies, as its name tells it."""
    k = int(np.argmax(np.abs(direction(deg)[0])))
    return "xy"[k] + ("+" if direction(deg)[0][k] > 0 else "-")


def ahead(deg, along=1.0, out=0.0):
    """The step (x, y, 0) of ``along`` in a direction and ``out`` to its left."""
    c, s = math.cos(deg * K.RAD), math.sin(deg * K.RAD)
    return np.array([-s * along - c * out, c * along - s * out, 0.0])


def bar(P, p, deg, a, b, out, inn, z, mat, name, **kw):
    """A box that runs from ``a`` to ``b`` along a direction from ``p`` and reaches ``out`` to its left, ``inn`` to its right.
    ``z``: half its thickness about p's height, or its two ends. Its name tells which way its own axis lies, as the same
    part has other faces when it lies the other way."""
    along, ang = direction(deg)
    A = np.array(along, float)
    N = np.array([-A[1], A[0], 0.0])
    p = np.array(p, float)
    q0, q1 = p + A * a - N * inn, p + A * b + N * out
    q0[2], q1[2] = (p[2] - z, p[2] + z) if np.isscalar(z) else z
    k = int(np.argmax(np.abs(A)))
    kw.setdefault("grow", (k, int(A[k])))
    return P.box(q0, q1, mat, ang=ang, org=tuple(p), name=f"{name} {lies(deg)}", **kw)


def ends(deg):
    """The names of a bar's faces: (behind, in front, on its left, on its right)."""
    k = direction(deg)[0]
    return {(0, 1, 0): ("down", "up", "west", "east"), (0, -1, 0): ("up", "down", "east", "west"),
            (-1, 0, 0): ("east", "west", "down", "up"), (1, 0, 0): ("west", "east", "up", "down")}[k]


def chain(p, segs):
    """The joints of a chain of (length, direction), its start first."""
    p = np.array(p, float)
    out = [p]
    for length, deg in segs:
        p = p + ahead(deg, length)
        out.append(p)
    return out


def point(P, p, segs, name, sink=0.35, last=None, share=None, **kw):
    """Something that grows and tapers, straight or hooked: ``segs`` = [(length, width, depth, direction, material)]. Each piece
    starts a little inside the one before. ``last``: more for the last piece (its light). ``share``: growths of one such name
    show the same texels. Returns the tip."""
    p = np.array(p, float)
    whole, done = sum(s[0] for s in segs), 0.0
    for i, (length, w, d, deg, mat) in enumerate(segs):
        more = last if last and i == len(segs) - 1 else {}
        if share:
            more = dict(more, share=f"{share}{i} {lies(deg)}")
        bar(P, p, deg, -(sink if i == 0 else min(0.3, w * 0.4)), length, w / 2, w / 2, d / 2, mat, f"{name}{i}",
            rise=(done / whole, (done + length) / whole), drop=(ends(deg)[0],), **{**kw, **more})
        p = p + ahead(deg, length)
        done += length
    return p


def cord(P, a, b, z, t, mat, name, sides=(), **kw):
    """A thin line from a to b (x, y) at depth z at any angle: one piece, or two at the format's angles on either side of it."""
    a, b = np.array([*a[:2], z], float), np.array([*b[:2], z], float)
    d = b - a
    true = math.degrees(math.atan2(-d[0], d[1]))
    g = 22.5 * round(true / 22.5)
    if abs(g - true) < 1e-3:
        legs = [(g, float(np.linalg.norm(d)))]
    else:
        two = [22.5 * math.floor(true / 22.5), 22.5 * math.floor(true / 22.5) + 22.5]
        two.sort(key=lambda v: abs((v + 90) % 180 - 90))              # the steeper piece first, on both halves alike
        l0, l1 = np.linalg.solve(np.stack([ahead(v)[:2] for v in two], 1), d[:2])
        legs = [(two[0], float(l0)), (two[1], float(l1))]
    p = a
    for i, (g, length) in enumerate(legs):
        lap = 0.06 if len(legs) > 1 else 0.0
        back, front, _, _ = ends(g)
        bar(P, p, g, -lap, length + lap, t / 2, t / 2, t / 2, mat, f"{name}{i}", drop=(back, front, *sides), **kw)
        p = p + ahead(g, length)


def ring(P, c, r, w, z, mat, name, skip=(), share=None, **kw):
    """A ring of 16 bars about ``c`` in the x-y plane: ``r`` to its middle, ``w`` wide, ``z`` as a bar's. ``skip``: directions
    without a bar. Neighbours differ a little in depth, so that they do not lie in one plane where they meet."""
    side = 2 * (r + w / 2) * math.tan(math.pi / 16) / 2
    for i in range(16):
        at = i * 22.5
        at = at - 360 if at > 180 else at
        if at in skip:
            continue
        p = np.array(c, float) + ahead(at, r)
        h = z - 0.05 * (i % 2)
        bar(P, p, at + 90, -side, side, w / 2, w / 2, h, mat, f"{name}{i}", share=f"{share} {lies(at + 90)[0]}{i % 2}" if share else None,
            drop=ends(at + 90)[:2], **kw)
