"""Lane SE's local Euler helpers (Bosses 2.0, phase 3 round C), on ``animkit.euler`` as it is. They belong in animkit
after the merge (the titans lane owns it this round); every bosses-family anim script uses them.

* ``tracked_legs(legs, c, ...)``: ``animkit.rig.Legs.apply`` (``BodyLegs`` too) with every solved leg rotation keyed
  through ``euler.track``, so GeckoLib's per-axis lerp never turns a thigh, a shin or a foot the long way round where
  the solver's angles wrap or change branch (a foot tipping onto its toes as it kneels passes the lock). The body's own
  offset and turn are not solved (they are the clip's), so they stay plain channels.
* ``check(data, rests, label, spins)``: ``euler.check`` with the model's intended spin bones left out: bones keyed to
  turn whole turns on purpose (the Sentinel's plates spinning once round, the Colossus's crown in the legacy "phase"),
  whose keys may take a long way by design. The list is explicit per model (its anim script's ``SPIN_BONES``), checked
  against the model's bones, and empty for most: a hand-keyed fling takes the short way on purpose and is checked like
  every other bone. Parts that spin all the time spin in the renderer (``CelestialBoss.spinningBones``) and are keyed
  by no clip at all (Java's ``AnimationTests.spinningBonesAreNeverKeyed``).
* ``rests(rig)``: {bone: rest rotation} of a built model, for ``check`` and ``euler.sample_finer``.
"""
import numpy as np

from animkit import euler


def tracked_legs(legs, c, hip=None, body_rot=None, feet=None, knee_out=None, hinge_follow=0.5):
    """``legs.apply(c, ...)`` (animkit.rig.Legs / BodyLegs) with the thighs', shins' and feet's rotations keyed through
    ``euler.track`` (continuous across the solver's wraps). Same arguments and result as ``Legs.apply``; call
    ``euler.settle(c, ends)`` once the clip has all its channels (each script's ``finish``)."""
    zero = lambda t: (0.0, 0.0, 0.0)
    hip = hip or zero
    body_rot = body_rot or zero
    feet = feet or (lambda t: {})
    knee_out = knee_out or (lambda t: 0.0)
    cache = {}

    def at(t):
        key = round(t, 6)
        if key not in cache:
            cache[key] = legs.solve(hip(t), body_rot(t), feet(t), knee_out(t), hinge_follow)
        return cache[key]

    c.f(legs.body, "position", lambda t: at(t)[legs.body]["position"])
    c.f(legs.body, "rotation", lambda t: at(t)[legs.body]["rotation"])
    for sd in legs.sides:
        c.f(sd["leg"], "position", lambda t, b=sd["leg"]: at(t)[b]["position"])
        for b in (sd["leg"], sd["shin"], sd["foot"]):
            euler.track(c, b, lambda t, b=b: at(t)[b]["rotation"], legs.rig.rest_rot(b))
    return at


def rests(rig):
    """{bone: rest rotation} of a built model (animkit.rig.Rig): the bones with a rest rotation."""
    out = {}
    for name in rig.bones:
        r = np.asarray(rig.rest_rot(name), float)
        if np.any(r):
            out[name] = tuple(float(x) for x in r)
    return out


def check(data, rests_, label, spins=(), bones=None):
    """Raises if a key pair of the exported file takes the long way round (animkit.euler.long_way), leaving out the
    model's intended spin bones ``spins``; each of them must be a bone of the model (``bones``, when given). Returns the
    pairs left out."""
    if bones is not None:
        missing = [b for b in spins if b not in bones]
        assert not missing, f"{label}: intended spin bones that are no bones of the model: {missing}"
    hits = euler.long_way(data, rests_)
    kept = [h for h in hits if h[1] not in spins]
    lines = [f"  {n} {b}: ticks {t0:g} -> {t1:g} turn {raw:g} deg on an axis where {best:g} would do (the bone turns "
             f"{path:g} deg for a {direct:g} deg change)" for n, b, t0, t1, raw, best, path, direct in kept]
    assert not kept, f"{label}: {len(kept)} rotation key pair(s) take the long way round:\n" + "\n".join(lines)
    return [h for h in hits if h[1] in spins]
