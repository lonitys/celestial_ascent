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
- ``keys(c, bone, keys, rest)`` with ``free(v)``: solved rotations written as keys (a held prop aimed at a few ticks,
  a pose solved once and held): each solved value's triple is chosen with every key of the channel in view, the fixed
  keys before AND after it (and whatever else the clip already sums on the channel, a stage pose), so the whole
  channel turns the least. A solved key nearest to the key before it can still lie on the far side of the fixed key
  after it. Every combination of the Frees' candidates is tried: at most ``KEYS_MAX``, or it refuses.
- ``long_way(data, rests, spins)``: the key pairs of an exported animation file that take the long way. ``check`` raises
  on any. Rule: a pair that turns more than ``RAW_MIN`` on some axis while an equivalent triple of its second key is
  closer than ``RATIO`` times that, and whose lerp turns the bone ``LONG`` degrees farther than the direct turn; pairs
  under ``STEP`` apart are step keys. ``spins`` names the bones that spin on purpose, as (animation, bone) pairs (a
  minion's death tumble, a plate spun once round in a stage change): each model lists its own, explicitly, ``()`` where
  nothing spins, and nothing else is spared. ``check`` refuses a list with anything but such pairs, a bone the model
  lacks or an animation the file lacks (``check_spins``).
- ``seam_windows(data, rests)``: the seams of an exported animation file (two neighbouring keys of one rotation on two
  triples, a pre/post key's two halves as GeckoLib 4.9.3 keys them: ``PRE_LEAD`` apart), each with its window and what
  a frame inside it shows (``window``). A seam is as short as the bake allows, so a frame seldom lands inside it and
  never two; a model's own checks can bound them (the First Ascendant's: every window at most ``SEAM`` wide, and at
  most ``TURN_SEAM`` where it shows more than ``SEAM_MAX``).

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
# ``keys`` tries every combination of its Frees' candidates: at most this many (a channel with more Frees than that allows
# is split, or its poses held as one Free).
KEYS_MAX = 200_000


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


# ------------------------------------------------------------------------------------------------ solved keys

class Free:
    """A solved rotation (a solver's Euler triple) written as a key whose triple ``keys`` may choose. The same instance at
    several keys is one choice, so a pose held between them stays still; ``k * free`` is a share of whatever triple it
    gets (a pose coming in a part of the way)."""

    def __init__(self, v):
        self.v = np.asarray(v, dtype=float)

    def __rmul__(self, k):
        return Scaled(self, float(k))

    __mul__ = __rmul__


class Scaled:
    """``k * free``: k times the triple ``keys`` chooses for that Free."""

    def __init__(self, free, k):
        self.free, self.k = free, k


def free(v):
    """``Free(v)``: a solved rotation, its triple to be chosen by ``keys``."""
    return Free(v)


def _resolve(val, pick):
    if isinstance(val, Free):
        return pick[id(val)]
    if isinstance(val, Scaled):
        return val.k * pick[id(val.free)]
    return np.asarray(val, dtype=float)


def keys(c, bone, ks, rest=(0.0, 0.0, 0.0), chan="rotation"):
    """Rotation keys ``ks`` ([(t, value[, ease]), ...], seconds, as ``Track`` takes them) of which some values are
    solved (``Free``, or ``k * Free``), the rest fixed: returns them with each Free's triple chosen so that the channel
    turns the least over the whole clip, as GeckoLib lerps each axis from key to key (``lerp_path``), with every fixed key
    before AND after it in view. The channel is these keys plus whatever clip c already sums on it at those times (a
    stage pose, written before), so call it after those. A Free keeps its own triple unless another is shorter.

    A key nearest to the key before it (``nearest``) can lie on the far side of the fixed key after it: the Tide Titan's
    water jet turned its trident 119 degrees so, where 71 do. Each Free picks among its family (each axis +-360, and the
    other branch where the channel's other parts are the same at all its keys, so the branch is the same rotation at
    each), every combination of the candidates is tried."""
    ks = [tuple(k) for k in ks]
    other = {}
    for k in ks:
        o = c.eval(bone, chan, k[0])
        other[k[0]] = np.zeros(3) if o is None else np.asarray(o, dtype=float)
    rest = np.asarray(rest, dtype=float)
    frees, at = [], {}
    for k in ks:
        f = k[1].free if isinstance(k[1], Scaled) else k[1]
        if isinstance(f, Free):
            if id(f) not in at:
                frees.append(f)
                at[id(f)] = []
            at[id(f)].append(k[0])
    if not frees:
        return [(k[0], tuple(float(x) for x in k[1])) + tuple(k[2:]) for k in ks]
    refs = [np.asarray(k[1], dtype=float) + other[k[0]] for k in ks if not isinstance(k[1], (Free, Scaled))]
    cands = []
    for f in frees:
        o0 = other[at[id(f)][0]]
        same = all(np.allclose(other[t], o0, atol=1e-6) for t in at[id(f)])
        bases = branches(f.v, rest + o0) if same else (f.v,)
        seen, out = set(), []
        for base in bases:
            for r in refs + [f.v + o0]:
                v = _wrap_to(r - o0, np.asarray(base, dtype=float))
                key = tuple(np.round(v, 6))
                if key not in seen:
                    seen.add(key)
                    out.append(v)
        out.sort(key=lambda v: float(np.abs(v - f.v).max()))    # the solver's own triple first: it wins a tie
        cands.append(out)
    memo = {}

    def turn(a, b):
        key = (tuple(np.round(a, 6)), tuple(np.round(b, 6)))
        if key not in memo:
            memo[key] = lerp_path(a, b, rest)[0]
        return memo[key]

    best = None
    for combo in _product(cands, label=f"{getattr(c, 'name', '?')} {bone}"):
        pick = {id(f): v for f, v in zip(frees, combo)}
        tot = [_resolve(k[1], pick) + other[k[0]] for k in ks]
        cost = sum(turn(a, b) for a, b in zip(tot, tot[1:]))
        if best is None or cost < best[0] - 1e-6:
            best = (cost, pick)
    pick = best[1]
    return [(k[0], tuple(float(x) for x in _resolve(k[1], pick))) + tuple(k[2:]) for k in ks]


def _product(lists, label="keys", limit=None):
    """Every combination of one value from each list, in order; refuses more than ``limit`` (``KEYS_MAX``) of them."""
    limit = KEYS_MAX if limit is None else limit
    n = math.prod(len(v) for v in lists)
    if n > limit:
        raise ValueError(f"{label}: {len(lists)} solved keys with {[len(v) for v in lists]} candidates make {n} combinations "
                         f"to try, over euler.KEYS_MAX ({limit}): hold a pose as one Free, or key the channel in parts")
    return _combos(lists)


def _combos(lists):
    if not lists:
        yield ()
        return
    for v in lists[0]:
        for rest in _combos(lists[1:]):
            yield (v,) + rest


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


def spun(spins, name, bone):
    """Whether ``bone`` spins on purpose in animation ``name``: ``spins`` holds (animation, bone) pairs."""
    return (name, bone) in spins


def check_spins(spins, data, bones=None, label="animation"):
    """Raises unless every entry of ``spins`` is an (animation, bone) pair of the file (``data``, its parsed JSON) and,
    with ``bones`` (the model's bone names), of the model: a bare bone name, which would spare the bone in every clip,
    or a pair written without its trailing comma (``(("death", "head"))`` is two bare names) fails too."""
    bad = []
    names = data["animations"]
    for e in spins:
        if not (isinstance(e, (tuple, list)) and len(e) == 2 and all(isinstance(x, str) for x in e)):
            bad.append(f"{e!r} is no (animation, bone) pair")
            continue
        if e[0] not in names:
            bad.append(f"{tuple(e)}: the file has no animation {e[0]!r}")
        if bones is not None and e[1] not in bones:
            bad.append(f"{tuple(e)}: the model has no bone {e[1]!r}")
    assert not bad, f"{label}: its spin list is wrong:\n  " + "\n  ".join(bad)


def long_way(data, rests=None, raw_min=RAW_MIN, ratio=RATIO, step=STEP, long=LONG, spins=()):
    """Key pairs of an animation file (its parsed JSON) whose interpolation takes the long way: a pair that turns more
    than ``raw_min`` on some axis while an equivalent triple of its second key is closer than ``ratio`` times that, and
    whose lerp really does turn the bone more than ``long`` degrees farther than the direct turn (``lerp_path``). The
    last test spares the keys of a path passing close to the lock (y = +-90): there x and z swing fast together while
    the bone barely turns, and the other branch is close too. rests: {bone: rest rotation} from the geo (bones not in
    it rest at 0). spins: the bones that spin on purpose (``spun``), left out. Returns [(animation, bone, tick0, tick1,
    raw, best, path, direct)]."""
    rests = rests or {}
    spins = set(spins)
    hits = []
    for name, a in data["animations"].items():
        for bone, chs in a.get("bones", {}).items():
            ch = chs.get("rotation") if isinstance(chs, dict) else None
            if not isinstance(ch, dict) or spun(spins, name, bone):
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


def bones_of(geo):
    """The bone names of a geo file (its parsed JSON)."""
    return {b["name"] for b in geo["minecraft:geometry"][0].get("bones", [])}


def check(data, rests=None, label="animation", spins=(), bones=None):
    """Raises if any key pair of the file takes the long way (``long_way``), but on the bones the model spins on purpose
    (``spins``: (animation, bone) pairs, each model's own explicit list, checked first by ``check_spins`` against the file
    and, given ``bones``, the model's bone names)."""
    check_spins(spins, data, bones, label)
    hits = long_way(data, rests, spins=spins)
    lines = [f"  {n} {b}: ticks {t0:g} -> {t1:g} turn {raw:g} deg on an axis where {best:g} would do (the bone turns "
             f"{path:g} deg for a {direct:g} deg change)" for n, b, t0, t1, raw, best, path, direct in hits]
    assert not hits, f"{label}: {len(hits)} rotation key pair(s) take the long way round:\n" + "\n".join(lines)
    return hits


# A seam (``seam_windows``): two neighbouring keys whose triples differ by this much on some axis (degrees) while the
# bone turns no more than SEAM_SAME between them.
SEAM_JUMP = 90.0
SEAM_SAME = 5.0


# GeckoLib 4.9.3 keys a pre/post key's "pre" this long before its time (at it, for a key at 0) and its "post" at its
# time (BakedAnimationsAdapter.addBedrockKeyframes): between the two it lerps each angle, a ramp, not a step.
PRE_LEAD = 0.001


def _points(t, v):
    """A rotation key at time t as GeckoLib 4.9.3 keys it: [(time, triple)], a plain triple (or "vector") at t, a
    pre/post key's "pre" ``PRE_LEAD`` before t (at t, for a key at 0) and its "post" at t; [] for a key that is no
    triple."""
    ok = lambda x: isinstance(x, list) and len(x) == 3 and all(isinstance(c, (int, float)) for c in x)
    if not isinstance(v, dict):
        return [(t, np.asarray(v, dtype=float))] if ok(v) else []
    if "vector" in v:
        return [(t, np.asarray(v["vector"], dtype=float))] if ok(v["vector"]) else []
    out = []
    if ok(v.get("pre")):
        out.append((t if t == 0.0 else t - PRE_LEAD, np.asarray(v["pre"], dtype=float)))
    if ok(v.get("post")):
        out.append((t, np.asarray(v["post"], dtype=float)))
    return out


def seam_windows(data, rests=None, jump=SEAM_JUMP, same=SEAM_SAME):
    """The seams of an animation file (its parsed JSON): each pair of neighbouring rotation keys of a bone whose triples
    differ by ``jump`` degrees or more on some axis while the bone turns less than ``same`` degrees between them, a
    switch of Euler triple (``settle``'s at a lock pass, its whole turns ``TURN_SEAM`` long, the export's spin wraps; a
    whole turn on purpose between two keys far apart shows up too, as a wide window). GeckoLib lerps each angle across
    it, so a frame that lands inside the window shows the bone turned off its path (``window``). The keys are GeckoLib
    4.9.3's (``_points``): a pre/post key is two, ``PRE_LEAD`` apart, so a switch of triple between its halves is a
    window that wide; two keys at the same time are an instant switch (GeckoLib never shows a keyframe that lasts no
    time), no window. rests: {bone: rest rotation} from the geo (bones not in it rest at 0). Returns [(animation, bone,
    t0, t1, shows)]: the window's ends (seconds) and the most the bone shows turned within it (degrees)."""
    rests = rests or {}
    out = []
    for name, a in data["animations"].items():
        for bone, chs in a.get("bones", {}).items():
            ch = chs.get("rotation") if isinstance(chs, dict) else None
            if not isinstance(ch, dict) or "vector" in ch or "post" in ch:
                continue
            rest = np.asarray(rests.get(bone, (0.0, 0.0, 0.0)), dtype=float)
            ks = sorted((p for t, v in ch.items() for p in _points(float(t), v)), key=lambda kv: kv[0])
            for (t0, v0), (t1, v1) in zip(ks, ks[1:]):
                if t1 <= t0 or np.max(np.abs(v1 - v0)) < jump or angle(rot(rest + v0), rot(rest + v1)) >= same:
                    continue
                out.append((name, bone, t0, t1, window(v0, v1, rest)))
    return out
