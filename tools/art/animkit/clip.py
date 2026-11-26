"""Animation clips for every boss family (titans/titanlib.py and bosses/bosslib.py both export these): eased key tracks
and procedural functions summed per bone and channel, baked to dense linear keyframes and simplified.

The rules every clip follows, in one place:

* **The head's x and y rotation belong to the look** (GeckoLib's head turn, client.HeadLookModel) in every clip that
  plays while the head looks: ``bake`` refuses such keys outside ``Clip.HEAD_FREE`` (the scene and stagger clips, a
  minion's spawn and death), so they can't be lost silently. Key that motion on the neck.
* **Key reduction**: dense samples (every tick, plus every authored key time) simplified by a linear tolerance per
  channel; GeckoLib interpolates linearly between keys, so the reduced clip plays what was authored.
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
    HEAD_FREE = ("intro", "phase2", "phase3", "death", "stagger", "spawn")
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

    def sample_times(self, dt=0.05):
        """{clip time: authored time} of the bake: the tick grid of the clip, plus every authored key time."""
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
        return dict(sorted(times.items()))

    def bake(self, dt=0.05, tol=None):
        tol = tol or self.TOL
        st = self.sample_times(dt)
        times, at = list(st), list(st.values())
        bones = OrderedDict()
        for (bone, chan) in sorted(self.parts.keys()):
            vals = np.array([self.eval(bone, chan, t) for t in at])
            if bone == "head" and chan == "rotation" and self.name not in self.HEAD_FREE:
                worst = float(np.abs(vals[:, :2]).max())
                assert worst < 1e-6, (f"{self.name}: head rotation x/y (up to {worst:.1f} deg) would be overwritten by "
                                      f"GeckoLib's look; key it on the neck")
            base = 1.0 if chan == "scale" else 0.0
            if np.all(np.abs(vals - base) < 1e-4):
                continue
            keep = simplify(times, vals, tol[chan])
            ch = OrderedDict()
            for i in keep:
                ch[tkey(times[i])] = [num(x) for x in vals[i]]
            bones.setdefault(bone, OrderedDict())[chan] = ch
        out = OrderedDict()
        if self.loop == "hold":
            out["loop"] = "hold_on_last_frame"
        else:
            out["loop"] = bool(self.loop)
        out["animation_length"] = self.length
        out["bones"] = bones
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
