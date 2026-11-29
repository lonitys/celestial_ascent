"""Euler angles that take the short way between keys.

GeckoLib interpolates each Euler axis of a rotation key on its own. Two keys of nearly the same rotation, written as
far-apart triples, swing the bone the long way round between them. IK and aim solvers return each sample in (-180, 180]
with no continuity between samples, so their keys do this wherever a sample crosses a wrap. The Sun Herald's staff
flipped upside down for three frames of its eclipse, and its feet spun a full turn as it knelt.

Every rotation has a whole family of Euler triples:

- each axis +-360;
- the other branch (x + 180, 180 - y, z + 180). It holds for GeckoLib's rotation order (z, then y, then x) whatever the
  axis signs.

For a bone with a rest rotation, the family is that of rest + key, since GeckoLib adds the two per axis.

What is here:

- ``nearest(prev, e, rest)``: the triple of e's family closest to prev.
- ``Continuous`` (``continuous``, ``track``): fn(t), a solver's Euler angles, made continuous. Each value is the one
  nearest to the value a grid step before, walked from the start on a fixed grid, so a value depends on t only, not on
  the order the bake asks.
- ``settle(c, ends)``: a continuous track that passes the lock (y = +-90) can come back to its start rotation on another
  triple. A clip whose neighbours blend from its last frame must end on the solver's own triple, so seams switch it
  back: two samples ``SEAM`` apart, placed where the switch shows least.
- ``sample_finer(c, chain, rests)``: more samples where GeckoLib's per-axis lerp of a bone chain between two samples
  strays from the real path (a fast twirl, an arm and a held staff turning against each other within a tick).
- ``long_way(data, rests)``: the key pairs of an exported animation file that take the long way. ``check`` raises on
  any. Rule: a pair that turns more than ``RAW_MIN`` on some axis while an equivalent triple of its second key is closer
  than ``RATIO`` times that, and whose lerp turns the bone ``LONG`` degrees farther than the direct turn; pairs under
  ``STEP`` apart are step keys.

Tests: ``cd tools/art && python -m unittest animkit.test_euler``.
"""
import math

import numpy as np

TICK = 0.05
# A key pair is flagged when it turns more than RAW_MIN degrees on some axis and an equivalent triple of its second key
# is closer than RATIO times that.
RAW_MIN = 90.0
RATIO = 0.6
# ... and its lerp turns the bone, in its own frame, this many degrees farther than the direct turn between the two keys.
LONG = 30.0
# Key pairs closer together than this (seconds) are step keys: a frame seldom lands between them (the export's spin-wrap
# seams are 0.1 ms, settle's SEAM).
STEP = 0.001
# A seam's two samples, this far apart (seconds): GeckoLib lerps between them, so a frame seldom lands inside one, and
# the bake's 4-decimal times keep them apart even in the squeezed opening of a retimed clip.
SEAM = 0.0004
# A lock pass: where the track comes this close (degrees) to the lock. Seams there that show under INVISIBLE degrees
# (``window``) are what settle uses first.
PASS_MAX = 12.0
INVISIBLE = 8.0
# The most a fallback branch seam may show: it sits where the path passes nearest the lock.
SEAM_MAX = 20.0
# A fallback seam of whole turns shows a whole turn within it: as short as the bake allows (outside a squeezed opening).
TURN_SEAM = 0.0001


# ------------------------------------------------------------------------------------------------ the family

def branches(e, rest=(0.0, 0.0, 0.0)):
    """e and its other branch, both as keys over ``rest``."""
    e = np.asarray(e, dtype=float)
    r = np.asarray(rest, dtype=float)
    tot = e + r
    return e, np.array([tot[0] + 180.0, 180.0 - tot[1], tot[2] + 180.0]) - r


def _wrap_to(prev, v):
    """v with each axis moved by whole turns to within 180 of prev."""
    return prev + (v - prev + 180.0) % 360.0 - 180.0


def distance(a, b):
    """The largest per-axis difference, in degrees: how far the slowest-to-arrive axis turns."""
    return float(np.max(np.abs(np.asarray(a, dtype=float) - np.asarray(b, dtype=float))))


def nearest(prev, e, rest=(0.0, 0.0, 0.0)):
    """The triple of e's rotation closest to prev (the largest per-axis difference, then the sum). Ties keep e's own
    branch."""
    prev = np.asarray(prev, dtype=float)
    best, best_key = None, None
    for base in branches(e, rest):
        cand = _wrap_to(prev, base)
        d = np.abs(cand - prev)
        key = (round(float(d.max()), 9), round(float(d.sum()), 9))
        if best_key is None or key < best_key:
            best, best_key = cand, key
    return best


class Map:
    """One member of a rotation's family of triples, as a map on keys: the other branch or not, then whole turns."""

    def __init__(self, branch=False, turns=(0.0, 0.0, 0.0)):
        self.branch, self.turns = branch, np.asarray(turns, dtype=float)

    def __call__(self, v, rest):
        return (branches(v, rest)[1] if self.branch else np.asarray(v, dtype=float)) + self.turns

    @staticmethod
    def between(a, b, rest):
        """The map taking triple a to triple b of the same rotation."""
        for branch in (False, True):
            base = branches(a, rest)[1] if branch else np.asarray(a, dtype=float)
            turns = np.asarray(b, dtype=float) - base
            if np.all(np.abs(turns / 360.0 - np.round(turns / 360.0)) < 1e-6):
                return Map(branch, 360.0 * np.round(turns / 360.0))
        raise AssertionError(f"{a} and {b} are not the same rotation")


# ------------------------------------------------------------------------------------------------ rotations

def rot(e):
    """Bedrock Euler degrees to a matrix, as the families' geo_preview.rot_b has it (z, then y, then x)."""
    x, y, z = (math.radians(v) for v in e)
    cx, sx, cy, sy, cz, sz = math.cos(x), math.sin(x), math.cos(y), math.sin(y), math.cos(z), math.sin(z)
    Rz = np.array([[cz, sz, 0.0], [-sz, cz, 0.0], [0.0, 0.0, 1.0]])         # about z by -z
    Ry = np.array([[cy, 0.0, sy], [0.0, 1.0, 0.0], [-sy, 0.0, cy]])
    Rx = np.array([[1.0, 0.0, 0.0], [0.0, cx, sx], [0.0, -sx, cx]])         # about x by -x
    return Rz @ Ry @ Rx


def angle(A, B):
    """Degrees between two rotation matrices."""
    return math.degrees(math.acos(max(-1.0, min(1.0, (float(np.trace(A.T @ B)) - 1.0) / 2.0))))


def window(a, b, rest=(0.0, 0.0, 0.0), n=16):
    """How far (degrees) the bone turns away from a's rotation while GeckoLib lerps per axis from a to b: what a seam
    between two triples of (nearly) the same rotation shows, if a frame lands inside it."""
    R0 = rot(np.add(rest, a))
    a, b = np.asarray(a, dtype=float), np.asarray(b, dtype=float)
    return max(angle(R0, rot(np.add(rest, a + (b - a) * k / n))) for k in range(1, n))


def _lock(v, rest):
    """How far (degrees) a triple is from the lock (y of rest + key at +-90), where the two branches meet."""
    y = (float(v[1] + rest[1]) + 180.0) % 360.0 - 180.0
    return abs(90.0 - abs(y))


# ------------------------------------------------------------------------------------------------ continuous tracks

class Continuous:
    """fn(t) -> Euler degrees, made continuous: the value at t is the triple of fn(t)'s rotation nearest to the value at
    the grid point before t, the grid walked from ``start`` in ``step`` seconds, each point nearest to the one before.
    So a value depends on t only, not on the order the bake asks. The step must be short enough that the rotation turns
    well under 90 degrees in it.

    It starts on fn(start)'s own triple. A clip that must also end on fn's own triple (the base pose its neighbours
    start from) calls ``settle(end)``; one whose start is free calls ``anchor_end(end)``."""

    def __init__(self, fn, rest=(0.0, 0.0, 0.0), step=TICK / 8, start=0.0):
        self.fn, self.rest, self.step, self.start = fn, np.asarray(rest, dtype=float), step, start
        self.grid = []
        self.shift = Map()
        self.seams = []          # [(t, Map)]: from t on, values pass through the map (after the earlier ones)

    def _grid(self, k):
        while len(self.grid) <= k:
            n = len(self.grid)
            raw = np.asarray(self.fn(self.start + n * self.step), dtype=float)
            self.grid.append(raw if n == 0 else nearest(self.grid[-1], raw, self.rest))
        return self.grid[k]

    def lift(self, t):
        """The continuous value before any shift or seam."""
        k = max(0, int(math.floor((t - self.start) / self.step + 1e-9)))
        return nearest(self._grid(k), np.asarray(self.fn(t), dtype=float), self.rest)

    def __call__(self, t):
        v = self.shift(self.lift(t), self.rest)
        for ts, m in self.seams:
            if t >= ts:
                v = m(v, self.rest)
        return v

    def anchor_end(self, end):
        """Shift the whole track (still continuous) so that it ends on fn(end)'s own triple; its start is then free."""
        self.shift = Map()
        self.shift = Map.between(self(end), np.asarray(self.fn(end), dtype=float), self.rest)

    def settle(self, end, eps=SEAM, after=None):
        """Keep the start, and end on fn(end)'s own triple too. Where the track ends on another triple of that rotation,
        seams switch it over (two samples ``eps`` apart; what one shows, if a frame lands inside it, is its ``window``):

        - at best only where the path passes the lock (y = +-90), with switches that show under ``INVISIBLE`` degrees
          there: the fewest such that add up to the switch needed (``_plan``);
        - else one switch of branch where it shows least (asserted under ``SEAM_MAX``), and the whole turns left over in
          one seam ``TURN_SEAM`` long, where the bone turns fastest (a whole turn shows in full there), not before
          ``after`` (the end of a retimed clip's squeezed opening, so its two samples stay apart in the bake).

        Returns the seams' sample times [(before, at)]: the bake must sample both."""
        want = np.asarray(self.fn(end), dtype=float)
        self.seams = []
        if np.all(np.abs(self(end) - want) < 1e-6):
            return []
        n = int(math.floor((end - self.start) / self.step + 1e-9))
        ts = [self.start + k * self.step for k in range(n + 1)]
        plan = self._plan(self._passes(ts, eps), end, want)
        if plan is not None:
            self.seams = [(t1, m) for t0, t1, m, w in plan]
            out = [(t0, t1) for t0, t1, m, w in plan]
        else:
            out = []
            if Map.between(self(end), want, self.rest).branch:
                best = None
                for t in self._near_lock(ts, eps):
                    t0, t1 = round(t, 4), round(t + eps, 4)
                    a, pre = self(t0), self(t1)
                    for m in self._switches(a, pre, branch=True):
                        w = window(a, m(pre, self.rest), self.rest)
                        if best is None or w < best[0]:
                            best = (w, t0, t1, m)
                w, t0, t1, m = best
                assert w < SEAM_MAX, f"no place for a branch seam: the best one would show {w:.1f} deg"
                self.seams.append((t1, m))
                out.append((t0, t1))
            left = Map.between(self(end), want, self.rest)
            assert not left.branch
            if np.any(np.abs(left.turns) > 1e-6):
                speed = [angle(rot(self.rest + self(a)), rot(self.rest + self(b))) for a, b in zip(ts, ts[1:])]
                busy = [s[0] for s in self.seams]
                lo = self.start if after is None else after
                free = [i for i in range(len(speed)) if ts[i] >= lo and ts[i + 1] <= end - TURN_SEAM
                        and all(abs(ts[i] - b) > 2 * self.step for b in busy)] or [len(speed) - 1]
                k = max(free, key=lambda i: speed[i])
                t0 = round(ts[k] + 0.5 * self.step, 4)
                t1 = round(t0 + TURN_SEAM, 4)
                self.seams.append((t1, left))
                out.append((t0, t1))
        got = self(end)
        assert np.all(np.abs(got - want) < 1e-6), (got, want)
        return out

    def _switches(self, a, pre, branch=None):
        """The seam maps at a lock pass: x and z each by a multiple of 180 (both odd: the other branch), y kept nearest
        to a (a: the value at the seam's first sample, pre: at its second, before the switch)."""
        out = []
        for dx in (-360.0, -180.0, 0.0, 180.0, 360.0):
            for dz in (-360.0, -180.0, 0.0, 180.0, 360.0):
                odd = abs(dx) == 180.0
                if odd != (abs(dz) == 180.0) or (dx == 0.0 and dz == 0.0) or (branch is not None and odd != branch):
                    continue
                base = branches(pre, self.rest)[1] if odd else np.asarray(pre, dtype=float)
                turns = np.array([pre[0] + dx - base[0], _wrap_to(a[1], base[1]) - base[1], pre[2] + dz - base[2]])
                out.append(Map(odd, turns))
        return out

    def _passes(self, ts, eps):
        """[(t0, t1)]: a seam's two samples astride each closest approach of the track to the lock (under PASS_MAX)."""
        lock = [_lock(self(t), self.rest) for t in ts]
        out = []
        for i in range(1, len(ts) - 1):
            if lock[i] > PASS_MAX or lock[i] > lock[i - 1] or lock[i] > lock[i + 1]:
                continue
            lo, hi = ts[i - 1], ts[i + 1]
            for _ in range(3):
                fine = [lo + (hi - lo) * k / 16 for k in range(17)]
                j = min(range(17), key=lambda k: _lock(self(fine[k]), self.rest))
                lo, hi = fine[max(0, j - 1)], fine[min(16, j + 1)]
            t0 = round(fine[j] - eps / 2, 4)
            t1 = round(t0 + eps, 4)
            if ts[0] < t0 and t1 < ts[-1] and (not out or t0 > out[-1][1]):
                out.append((t0, t1))
        return out

    def _plan(self, passes, end, want):
        """The fewest lock-pass seams, each showing under INVISIBLE, that bring the track to end on ``want``, and of those
        the ones that show least: [(t0, t1, Map, window)], or None. A search over the passes in time order, by the map
        the seams so far add up to."""
        probe = np.array([12.3, 34.5, 56.7])

        def key(seams):
            v = probe
            for _, m in seams:
                v = m(v, self.rest)
            m = Map.between(probe, v, self.rest)
            return (m.branch, tuple(int(round(x)) for x in m.turns))

        states = {key([]): (0.0, [])}
        for t0, t1 in passes:
            nxt = dict(states)
            for cost, plan in states.values():
                self.seams = [(b, m) for _, b, m, _ in plan]
                a, pre = self(t0), self(t1)
                for m in self._switches(a, pre):
                    w = window(a, m(pre, self.rest), self.rest)
                    if w >= INVISIBLE:
                        continue
                    p2 = plan + [(t0, t1, m, w)]
                    k2 = key([(b, mm) for _, b, mm, _ in p2])
                    c2 = cost + 1.0 + w / INVISIBLE
                    if k2 not in nxt or c2 < nxt[k2][0]:
                        nxt[k2] = (c2, p2)
            states = nxt
        best = None
        for cost, plan in states.values():
            self.seams = [(b, m) for _, b, m, _ in plan]
            if np.all(np.abs(self(end) - want) < 1e-6) and (best is None or cost < best[0]):
                best = (cost, plan)
        self.seams = []
        return None if best is None else best[1]

    def _near_lock(self, ts, eps):
        """Branch seam candidates: around each grid point where the track comes nearest the lock, two passes finer."""
        lock = [_lock(self(t), self.rest) for t in ts]
        mins = [i for i in range(len(ts)) if lock[i] <= min(lock[max(0, i - 1):i + 2])]
        mins = sorted(mins, key=lambda i: lock[i])[:6]
        hi_end = ts[-1] - 2 * eps
        cands = []
        for i in mins:
            lo, hi = ts[max(0, i - 1)], ts[min(len(ts) - 1, i + 1)]
            fine = [lo + (hi - lo) * k / 32 for k in range(33)]
            j = min(range(len(fine)), key=lambda k: _lock(self(fine[k]), self.rest))
            d = (hi - lo) / 32
            cands += fine + [fine[j] + d * (k / 16 - 1) for k in range(33)]
        return sorted({t for t in cands if self.start <= t <= hi_end})


def continuous(fn, rest=(0.0, 0.0, 0.0), step=TICK / 8, start=0.0):
    """``Continuous(fn, rest, step, start)``: fn(t) made continuous (see there)."""
    return Continuous(fn, rest, step, start)


def track(c, bone, fn, rest=(0.0, 0.0, 0.0), step=TICK / 8):
    """Key bone's rotation on clip c with fn(t) made continuous. ``settle(c, ...)`` settles every such track of c once
    the clip has all its channels. Returns the Continuous."""
    g = Continuous(fn, rest, step)
    c.f(bone, "rotation", g)
    c.__dict__.setdefault("_euler_tracks", []).append((bone, g))
    return g


def authored_end(c):
    """A clip's end in authored time (server time for a retimed clip)."""
    return c.retime.to_server(c.length) if c.retime is not None else c.length


def settle(c, ends="both"):
    """Settle every continuous track of clip c (``track``), once the clip has all its channels. ends:

    - "both": start and end on the solver's own triples, with seams where needed (a loop, an attack, a scene its
      neighbours start from);
    - "end": the start is free, so the whole track shifts to end on it (the intro);
    - "start": the end is free, as it is (a held death).

    The seams' sample times go to the bake (``sample_at``). Returns them."""
    end = authored_end(c)
    after = c.retime.anchor * TICK if c.retime is not None and c.retime.lead else None
    seams = []
    for bone, g in getattr(c, "_euler_tracks", []):
        if ends == "both":
            got = g.settle(end, after=after)
            seams += got
            if got:
                sample_at(c, bone, [t for pair in got for t in pair])
        elif ends == "end":
            g.anchor_end(end)
        else:
            assert ends == "start", ends
    return seams


def sample_at(c, bone, times):
    """Make the bake sample clip c at these authored times too: a zero track on bone's rotation (it adds nothing; the
    bake samples every key time of a track)."""
    from .clip import Track
    c.parts[(bone, "rotation")].append(Track([(t, (0.0, 0.0, 0.0), "lin") for t in sorted(set(times))]))


def sample_finer(c, chain, rests, tol=5.0, min_dt=TICK / 16, probes=4):
    """More samples on clip c where GeckoLib's per-axis lerp between two samples moves the end of a bone chain (root
    first; rests: {bone: rest rotation}) more than ``tol`` degrees off its real path: halving each such interval, down to
    ``min_dt``. Call it last, once the clip has all its channels (and its seams). Returns the added authored times."""
    zero = np.zeros(3)
    cache = {}

    def vals(t):
        key = round(t, 7)
        if key not in cache:
            cache[key] = [np.asarray(v if v is not None else zero, dtype=float)
                          for v in (c.eval(b, "rotation", t) for b in chain)]
        return cache[key]

    def world(vs):
        R = np.eye(3)
        for b, v in zip(chain, vs):
            R = R @ rot(np.add(rests.get(b, zero), v))
        return R

    times = sorted(set(c.sample_times().values()))
    stack = [(a, b) for a, b in zip(times, times[1:]) if b - a >= STEP]
    added = []
    while stack:
        a, b = stack.pop()
        va, vb = vals(a), vals(b)
        worst = 0.0
        for k in range(1, probes):
            f = k / probes
            t = a + (b - a) * f
            worst = max(worst, angle(world(vals(t)), world([x + (y - x) * f for x, y in zip(va, vb)])))
        if worst > tol and (b - a) / 2 >= min_dt:
            m = round((a + b) / 2, 4)
            added.append(m)
            stack += [(a, m), (m, b)]
    if added:
        sample_at(c, chain[-1], added)
    return sorted(added)


# ------------------------------------------------------------------------------------------------ the check

def _keys(ch):
    out = []
    for t, v in ch.items():
        if isinstance(v, dict):
            v = v.get("vector", v.get("post"))
        if isinstance(v, list) and len(v) == 3 and all(isinstance(x, (int, float)) for x in v):
            out.append((float(t), v))
    return sorted(out, key=lambda kv: kv[0])


def lerp_path(v0, v1, rest=(0.0, 0.0, 0.0), n=24):
    """(path, direct): how far (degrees) the bone turns in its own frame while GeckoLib lerps per axis from key v0 to
    v1, and the direct turn between the two."""
    v0, v1 = np.asarray(v0, dtype=float), np.asarray(v1, dtype=float)
    Rs = [rot(np.add(rest, v0 + (v1 - v0) * k / n)) for k in range(n + 1)]
    return sum(angle(a, b) for a, b in zip(Rs, Rs[1:])), angle(Rs[0], Rs[-1])


def long_way(data, rests=None, raw_min=RAW_MIN, ratio=RATIO, step=STEP, long=LONG):
    """Key pairs of an animation file (its parsed JSON) whose interpolation takes the long way: a pair that turns more
    than ``raw_min`` on some axis while an equivalent triple of its second key is closer than ``ratio`` times that, and
    whose lerp really does turn the bone more than ``long`` degrees farther than the direct turn (``lerp_path``). The
    last test spares the keys of a path passing close to the lock (y = +-90): there x and z swing fast together while
    the bone barely turns, and the other branch is close too. rests: {bone: rest rotation} from the geo (bones not in
    it rest at 0). Returns [(animation, bone, tick0, tick1, raw, best, path, direct)]."""
    rests = rests or {}
    hits = []
    for name, a in data["animations"].items():
        for bone, chs in a.get("bones", {}).items():
            ch = chs.get("rotation") if isinstance(chs, dict) else None
            if not isinstance(ch, dict):
                continue
            rest = rests.get(bone, (0.0, 0.0, 0.0))
            ks = _keys(ch)
            for (t0, v0), (t1, v1) in zip(ks, ks[1:]):
                if t1 - t0 < step:
                    continue
                raw = distance(v0, v1)
                if raw <= raw_min:
                    continue
                best = distance(v0, nearest(v0, v1, rest))
                if best >= ratio * raw:
                    continue
                path, direct = lerp_path(v0, v1, rest)
                if path - direct > long:
                    hits.append((name, bone, round(t0 / TICK, 2), round(t1 / TICK, 2), round(raw, 1), round(best, 1),
                                 round(path, 1), round(direct, 1)))
    return hits


def rests_of(geo):
    """{bone: rest rotation} of a geo file (its parsed JSON)."""
    g = geo["minecraft:geometry"][0]
    return {b["name"]: tuple(float(x) for x in b["rotation"]) for b in g.get("bones", []) if b.get("rotation")}


def check(data, rests=None, label="animation"):
    """Raises if any key pair of the file takes the long way (``long_way``)."""
    hits = long_way(data, rests)
    lines = [f"  {n} {b}: ticks {t0:g} -> {t1:g} turn {raw:g} deg on an axis where {best:g} would do (the bone turns "
             f"{path:g} deg for a {direct:g} deg change)" for n, b, t0, t1, raw, best, path, direct in hits]
    assert not hits, f"{label}: {len(hits)} rotation key pair(s) take the long way round:\n" + "\n".join(lines)
    return hits
