"""Animation clips for every boss family (titans/titanlib.py and bosses/bosslib.py both export these): eased key tracks
and procedural functions summed per bone and channel, baked to dense linear keyframes and simplified.

The rules every clip follows, in one place:

* **The head's x and y rotation belong to the look** (GeckoLib's head turn, client.HeadLookModel) in every clip that
  plays while the head looks: ``bake`` refuses such keys outside ``Clip.HEAD_FREE`` (the scene and stagger clips, a
  minion's spawn and death), so they can't be lost silently. Key that motion on the neck.
* **Key reduction**: dense samples (every tick, plus every authored key time) simplified by a linear tolerance per
  channel; GeckoLib interpolates linearly between keys, so the reduced clip plays what was authored. A ``Chain``
  (``Clip.chains``) judges some channels together, in world space: a planted sole keeps to the ground within its
  tolerance, which the per-channel 0.35 degrees did not do across a leg's three bones.
* **Retime** (``Clip.retime``, a ``Retime``): a clip authored in server ticks (impact on the windup tick) is baked so
  that it shows on time although GeckoLib shows it ``lead`` ticks late: every beat from ``anchor`` on moves ``lead``
  ticks earlier, the opening before it is squeezed (the impact is never moved off its tick), and the clip keeps its
  length, holding its last pose at the end.
"""
import math
from collections import OrderedDict, defaultdict

import numpy as np

TICK = 0.05


def tk(n):
    """Game ticks to clip seconds."""
    return round(n * TICK, 6)


def ease(kind, f):
    f = min(max(f, 0.0), 1.0)
    if kind in (None, "lin"):
        return f
    if kind == "in":
        return f * f
    if kind == "in3":
        return f * f * f
    if kind == "out":
        return 1 - (1 - f) ** 2
    if kind == "out3":
        return 1 - (1 - f) ** 3
    if kind == "snap":
        return 1 - (1 - f) ** 5
    if kind == "io":
        return f * f * (3 - 2 * f)
    if kind == "io3":
        return 4 * f ** 3 if f < 0.5 else 1 - (-2 * f + 2) ** 3 / 2
    if kind == "back":
        c1 = 1.70158
        c3 = c1 + 1
        return 1 + c3 * (f - 1) ** 3 + c1 * (f - 1) ** 2
    if kind == "hold":
        return 0.0 if f < 1 else 1.0
    raise ValueError(kind)


class Track:
    def __init__(self, keys):
        ks = []
        for k in keys:
            t, val = k[0], k[1]
            e = k[2] if len(k) > 2 else "io"
            ks.append((float(t), np.array(val, dtype=float), e))
        ks.sort(key=lambda x: x[0])
        self.keys = ks

    def __call__(self, t):
        ks = self.keys
        if t <= ks[0][0]:
            return ks[0][1]
        if t >= ks[-1][0]:
            return ks[-1][1]
        for (t0, a, _), (t1, b, e) in zip(ks, ks[1:]):
            if t0 <= t <= t1:
                f = 0 if t1 == t0 else (t - t0) / (t1 - t0)
                return a + (b - a) * ease(e, f)
        return ks[-1][1]


def env(t, t0, t1, t2, t3, e_in="io", e_out="io"):
    """Trapezoid envelope 0->1 (t0..t1), hold, 1->0 (t2..t3)."""
    if t <= t0 or t >= t3:
        return 0.0
    if t < t1:
        return ease(e_in, (t - t0) / (t1 - t0))
    if t <= t2:
        return 1.0
    return 1 - ease(e_out, (t - t2) / (t3 - t2))


def shake(t, freq=18.0, amp=1.0, seed=0):
    """Deterministic jitter in [-amp, amp]."""
    return amp * (math.sin(t * freq * 6.283 + seed) * 0.6 + math.sin(t * freq * 1.7 * 6.283 + seed * 3.1) * 0.4)


class Retime:
    """Authored (server) ticks to clip ticks for a clip GeckoLib shows ``lead`` ticks late: from ``anchor`` on every tick
    moves ``lead`` earlier; the opening [0, anchor] is squeezed into [0, anchor - lead] (the windup starts a little
    faster, the impact and everything after it land on their server tick). Ticks past the authored end map past the
    clip's end: the clip holds its last pose there."""

    def __init__(self, lead, anchor):
        assert lead >= 0, lead
        assert lead == 0 or anchor > lead, f"anchor {anchor} must come after the lead {lead}"
        self.lead, self.anchor = lead, float(anchor)

    def clip_tick(self, s):
        if not self.lead:
            return s
        return s * (self.anchor - self.lead) / self.anchor if s <= self.anchor else s - self.lead

    def server_tick(self, c):
        if not self.lead:
            return c
        a = self.anchor - self.lead
        return c * self.anchor / a if c <= a else c + self.lead

    def to_clip(self, s_sec):
        return self.clip_tick(s_sec / TICK) * TICK

    def to_server(self, c_sec):
        return self.server_tick(c_sec / TICK) * TICK


class Clip:
    # Clips that play while GeckoLib's look turns the "head" bone (client.HeadLookModel sets the head's x and y
    # rotation every frame, after the animations) cannot rotate the head about x or y: only scene and stagger clips,
    # during which the look is off, and a minion's spawn and death may. Key such motion on the neck (the head's parent).
    HEAD_FREE = ("intro", "phase2", "phase3", "phase4", "phase5", "death", "stagger", "spawn")
    # Samples every authored key time too, so snaps and events (a release frame) stay exact.
    SAMPLE_KEYS = True
    TOL = {"rotation": 0.35, "position": 0.04, "scale": 0.006}

    def __init__(self, name, length, loop=False):
        self.name = name
        self.length = float(length)
        self.loop = loop
        self.parts = defaultdict(list)
        self.retime = None

    def k(self, bone, chan, keys):
        self.parts[(bone, chan)].append(Track(keys))
        return self

    def f(self, bone, chan, fn):
        self.parts[(bone, chan)].append(fn)
        return self

    def rot(self, bone, keys):
        return self.k(bone, "rotation", keys)

    def pos(self, bone, keys):
        return self.k(bone, "position", keys)

    def scl(self, bone, keys):
        return self.k(bone, "scale", keys)

    def eval(self, bone, chan, t):
        """The channel at authored time t (seconds; server time for a retimed clip)."""
        fns = self.parts.get((bone, chan))
        if not fns:
            return None
        if chan == "scale":
            v = np.ones(3)
            for fn in fns:
                v = v * np.asarray(fn(t), dtype=float)
        else:
            v = np.zeros(3)
            for fn in fns:
                v = v + np.asarray(fn(t), dtype=float)
        return v

    def sample_times(self, dt=0.05, extra=()):
        """{clip time: authored time} of the bake: the tick grid of the clip, plus every authored key time, plus ``extra``
        clip times (what a ``Chain`` asks for between two samples)."""
        L = self.length
        n = int(round(L / dt))
        rt = self.retime
        times = {}
        for i in range(n + 1):
            c = round(i * L / n, 4)
            times[c] = c if rt is None else rt.to_server(c)
        if self.SAMPLE_KEYS:
            for fns in self.parts.values():
                for fn in fns:
                    if not isinstance(fn, Track):
                        continue
                    for k in fn.keys:
                        c = k[0] if rt is None else rt.to_clip(k[0])
                        if 0 <= c <= L:
                            times[round(c, 4)] = round(c, 4) if rt is None else k[0]
        for c in extra:
            times[round(c, 4)] = round(c, 4) if rt is None else rt.to_server(c)
        return dict(sorted(times.items()))

    def bake(self, dt=0.05, tol=None):
        tol = tol or self.TOL
        extra = set()
        for _ in range(Chain.PASSES):
            st = self.sample_times(dt, extra)
            times, at = list(st), list(st.values())
            vals, keeps = OrderedDict(), {}
            for (bone, chan) in sorted(self.parts.keys()):
                v = np.array([self.eval(bone, chan, t) for t in at])
                if bone == "head" and chan == "rotation" and self.name not in self.HEAD_FREE:
                    worst = float(np.abs(v[:, :2]).max())
                    assert worst < 1e-6, (f"{self.name}: head rotation x/y (up to {worst:.1f} deg) would be overwritten "
                                          f"by GeckoLib's look; key it on the neck")
                vals[(bone, chan)] = v
                keeps[(bone, chan)] = simplify(times, v, tol[chan])
            # chains that share channels (both legs' with the body they hang from) take turns until none adds a key: keys
            # only grow, so what a later chain adds never undoes an earlier one's (disjoint chains: one turn, as before)
            chains = getattr(self, "chains", [])
            while chains:
                n0 = sum(len(k) for k in keeps.values())
                for chain in chains:
                    chain.refine(times, at, vals, keeps)
                if sum(len(k) for k in keeps.values()) == n0:
                    break
            need = set()
            for chain in chains:
                need |= chain.refine(times, at, vals, keeps, self)
            if not need - extra:
                break
            extra |= need
        bones = OrderedDict()
        for (bone, chan), v in vals.items():
            base = 1.0 if chan == "scale" else 0.0
            if np.all(np.abs(v - base) < 1e-4):
                continue
            ch = OrderedDict()
            for i in keeps[(bone, chan)]:
                ch[tkey(times[i])] = [num(x) for x in v[i]]
            bones.setdefault(bone, OrderedDict())[chan] = ch
        out = OrderedDict()
        if self.loop == "hold":
            out["loop"] = "hold_on_last_frame"
        else:
            out["loop"] = bool(self.loop)
        out["animation_length"] = self.length
        out["bones"] = bones
        return out


class Chain:
    """Channels whose key reduction is judged by what they do together, in world space (a planted sole): ``bake``
    reduces each channel on its own first, then gives the chain's channels one key set (the union of theirs) and adds the
    worst sample to it until ``error`` is within ``tol`` at every sample. Then it looks between every two samples, where
    GeckoLib's frames land too: at every ``PROBES``-th of the way, and, where the error has a ``down`` (which samples it
    judges: a sole on the ground), just inside each place a contact begins or ends between them (bisected to the bake's
    0.1 ms). A contact can end anywhere in there: one that ended between a sample and the half-tick was never looked at,
    its sole straying 0.75 off on a walk. Where a sole strays from the keys there by more than ``tol`` (or, if it moves
    on between the samples, a ``MOVING`` share of that way: the leg turning fast within a tick as the body drops, a snap,
    a foot landing), the bake samples that time too (halfway where it strays there, else the worst) and reduces again
    (``PASSES`` at most, each cutting what is left).
    error(at, vals, approx) -> an error per sample: ``at`` the authored times, ``vals`` and ``approx`` {(bone, chan): (n,
    3) array}, the authored values and the reduced ones (linear between the keys, as GeckoLib plays them); optionally
    error.down(at, vals) -> which samples it judges. animkit.rig.Legs makes one per leg (``planted=``)."""
    PASSES = 5
    # Between two samples it looks at every PROBES-th of the way.
    PROBES = 8
    # Halfway between two samples a sole may stray this share of how far it moves from either sample (a sole sliding in a
    # walk, or landing), or ``tol``, whichever is more.
    MOVING = 0.1

    def __init__(self, channels, error, tol):
        self.channels, self.error, self.tol = tuple(channels), error, tol

    def refine(self, times, at, vals, keeps, clip=None):
        """Refines ``keeps`` in place; returns the clip times between two samples the keys stray at (``clip`` given)."""
        chans = [ch for ch in self.channels if ch in vals]
        if not chans:
            return set()
        keep = set()
        for ch in chans:
            keep.update(keeps[ch])
        T = np.asarray(times, float)
        while True:
            ks = sorted(keep)
            approx = {ch: np.stack([np.interp(T, T[ks], vals[ch][ks, j]) for j in range(3)], axis=1) for ch in chans}
            err = np.asarray(self.error(at, {ch: vals[ch] for ch in chans}, approx), float)
            err[ks] = 0.0
            i = int(np.argmax(err))
            if err[i] <= self.tol:
                break
            keep.add(i)
        for ch in chans:
            keeps[ch] = sorted(keep)
        if clip is None:
            return set()
        rt = clip.retime
        server = lambda ts: [t if rt is None else rt.to_server(t) for t in ts]
        authored = lambda ts: {ch: np.array([clip.eval(ch[0], ch[1], t) for t in server(ts)]) for ch in chans}
        fr = np.arange(1, self.PROBES) / self.PROBES
        idx = [(i, float(T[i] + (T[i + 1] - T[i]) * f)) for i in range(len(T) - 1) for f in fr]   # (interval, clip time)
        down = getattr(self.error, "down", None)
        if down is not None:      # just inside every contact edge between two samples (or between their probes)
            pts = sorted(idx + [(i, float(T[i])) for i in range(len(T))])
            on = np.asarray(down(server([t for _, t in pts]), authored([t for _, t in pts])), bool)
            for (i, a), (_, b), da, db in zip(pts, pts[1:], on, on[1:]):
                if da == db or b - a < 2e-4:
                    continue
                lo, hi = a, b                               # da at lo, db at hi
                while hi - lo > 1e-4:
                    m = (lo + hi) / 2
                    if bool(down(server([m]), authored([m]))[0]) == da:
                        lo = m
                    else:
                        hi = m
                edge = lo if da else hi                     # the side on the ground
                idx.append((min(i, len(T) - 2), edge))
        iv = np.array([i for i, _ in idx])
        mids = np.array([t for _, t in idx])
        mat = server(mids)
        auth = authored(mids)
        ks = sorted(keep)
        approx = {ch: np.stack([np.interp(mids, T[ks], vals[ch][ks, j]) for j in range(3)], axis=1) for ch in chans}
        err = np.asarray(self.error(mat, auth, approx), float)
        # a sole that moves on between the samples (sliding in a walk, landing) may stray a share of that way
        left = {ch: vals[ch][iv] for ch in chans}
        right = {ch: vals[ch][iv + 1] for ch in chans}
        moves = np.maximum(np.asarray(self.error(mat, auth, left), float), np.asarray(self.error(mat, auth, right), float))
        over = err - np.maximum(self.tol, self.MOVING * moves)
        nfr = (len(T) - 1) * len(fr)                        # an edge's probe gets no share: there the sole lands or lifts,
        over[nfr:] = err[nfr:] - self.tol                   # and its interval's far sample may be off the ground
        half = self.PROBES // 2 - 1                         # the probe halfway (each interval's first PROBES - 1 are its own)
        out = set()
        for i in sorted(set(iv[over > 0].tolist())):        # halfway if it strays there, as ever; else its worst probe
            j = i * len(fr) + half
            k = j if over[j] > 0 else max(np.nonzero(iv == i)[0], key=lambda q: over[q])
            m = round(float(mids[k]), 4)
            if m not in times:
                out.add(m)
        return out


def num(x):
    r = round(float(x), 3)
    if r == 0:
        r = 0.0
    if r == int(r):
        return int(r) if abs(r) < 1e9 else r
    return r


def tkey(t):
    return repr(round(t, 4))


def simplify(times, vals, tol):
    """Indices of the samples to keep so that linear interpolation stays within ``tol`` of every sample."""
    n = len(times)
    keep = {0, n - 1}
    T = np.array(times)

    def rec(a, b):
        if b - a < 2:
            return
        f = ((T[a + 1:b] - T[a]) / (T[b] - T[a]))[:, None]
        interp = vals[a] + (vals[b] - vals[a]) * f
        err = np.abs(vals[a + 1:b] - interp).max(axis=1)
        k = int(np.argmax(err))
        if err[k] > tol:
            m = a + 1 + k
            keep.add(m)
            rec(a, m)
            rec(m, b)

    rec(0, n - 1)
    return sorted(keep)
