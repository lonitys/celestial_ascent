"""Validate the titan assets against the contract the Java side depends on.

python validate.py        -> prints a report, exit code 1 on any error
"""
import json
import math
import os
import sys

import numpy as np
from PIL import Image

import geo_preview as gp

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.append(os.path.dirname(HERE))  # tools/art, for the shared animkit
from animkit import check as anim_check, contract, family, timings  # noqa: E402
ASSETS = os.path.abspath(os.path.join(HERE, "..", "..", "..", "src", "main", "resources", "assets", "celestialascent"))

COMMON_ANIMS = {"idle": 3.0, "walk": 1.6, "death": 2.8, "phase": 2.0}
# A titan converted to the 2.0 set is found by its timings file (tools/art/timings/<titan>.json says fullAnimationSet,
# as the bosses' validate.py decides it): its attack and scene clips are checked against the timings (animkit.contract),
# and its spec's "common" gives only the base loops' lengths, all six of them.
LOOPS_2 = ("idle", "idle_p2", "idle_p3", "walk", "walk_p2", "walk_p3")
TITANS = {
    "frost_titan": {
        # the 2.0 set (frost_titan_anims.py): the loops' lengths are the art's; every attack clip lasts its attack and
        # the scene clips their scene, as the timings file says (animkit.contract), and attacks start and end on the
        # base pose of the lowest stage they run in
        "hitbox": (2.0, 4.0), "legs": True,
        "common": {"idle": 3.6, "idle_p2": 2.4, "idle_p3": 1.6, "walk": 0.85, "walk_p2": 1.0, "walk_p3": 1.2,
                   "phase": 2.0},
        "anims": {},
    },
    "tide_titan": {
        # the 2.0 set (tide_titan_anims.py), as for the Frost Titan: the loops' lengths here, the rest from the timings
        "hitbox": (2.0, 4.2), "legs": True,
        "common": {"idle": 3.2, "idle_p2": 2.4, "idle_p3": 1.6, "walk": 0.8, "walk_p2": 0.95, "walk_p3": 1.15,
                   "phase": 2.0},
        "anims": {},
    },
    "storm_titan": {
        # the 2.0 set (storm_titan_anims.py), as for the Frost Titan: the loops' lengths here, the rest from the timings
        "hitbox": (2.2, 4.5), "legs": False,
        "common": {"idle": 3.0, "idle_p2": 2.4, "idle_p3": 1.6, "walk": 1.6, "walk_p2": 1.4, "walk_p3": 1.2,
                   "phase": 2.0},
        "anims": {},
    },
    "magma_titan": {
        # the 2.0 set (magma_titan_anims.py), as for the Frost Titan: the loops' lengths here, the rest from the timings
        "hitbox": (2.4, 4.6), "legs": True,
        # bones shown and hidden in the fight (MagmaTitan.SHELL_BONES), counted apart from the base cubes
        "toggled": ("shell_",),
        "common": {"idle": 3.0, "idle_p2": 2.4, "idle_p3": 1.6, "walk": 0.95, "walk_p2": 1.1, "walk_p3": 0.9,
                   "phase": 2.0},
        "anims": {},
    },
}
# Boss minions (boss/BossMinion): their own animation contract (client.MinionRenderer), fewer cubes.
MINIONS = {
    "frost_shardling": {
        "hitbox": (0.8, 1.25), "legs": True, "cubes": (25, 70),
        "common": {"idle": 2.4, "walk": 1.0, "death": 1.0},
        "anims": {"attack": 0.9, "spawn": 1.0},
    },
    "brine_crawler": {
        "hitbox": (0.95, 0.7), "legs": True, "cubes": (25, 70),
        "common": {"idle": 2.0, "walk": 0.8, "death": 1.0},
        "anims": {"attack": 0.9, "spawn": 1.0},
    },
    "storm_wisp": {
        # flies: a vortex instead of legs, "fly" for its move loop
        "hitbox": (0.7, 0.9), "legs": False, "cubes": (25, 70),
        "common": {"idle": 2.0, "fly": 1.0, "death": 1.0},
        "anims": {"attack": 0.9, "spawn": 1.0},
    },
    "magma_brood": {
        "hitbox": (0.9, 0.6), "legs": True, "cubes": (25, 70),
        "common": {"idle": 2.0, "walk": 0.8, "death": 1.0},
        "anims": {"attack": 0.9, "spawn": 1.0},
    },
}
LOOPING = {"idle", "walk", "idle_p2", "idle_p3", "walk_p2", "walk_p3", "fly"}
ONCE = {"phase", "spawn", "intro", "phase2", "phase3", "stagger"}


class Report:
    def __init__(self):
        self.errors = []
        self.warnings = []
        self.info = []

    def err(self, m):
        self.errors.append(m)

    def warn(self, m):
        self.warnings.append(m)

    def note(self, m):
        self.info.append(m)


def is_vec3(v):
    return isinstance(v, list) and len(v) == 3 and all(isinstance(x, (int, float)) and math.isfinite(x) for x in v)


def check_titan(name, spec, R):
    paths = {
        "geo": os.path.join(ASSETS, "geo", "entity", f"{name}.geo.json"),
        "anim": os.path.join(ASSETS, "animations", "entity", f"{name}.animation.json"),
        "tex": os.path.join(ASSETS, "textures", "entity", f"{name}.png"),
        "glow": os.path.join(ASSETS, "textures", "entity", f"{name}_glowmask.png"),
    }
    for k, p in paths.items():
        if not os.path.isfile(p):
            R.err(f"{name}: missing {k} file {p}")
            return
    try:
        with open(paths["geo"], encoding="utf-8") as f:
            geo = json.load(f)
        with open(paths["anim"], encoding="utf-8") as f:
            anim = json.load(f)
    except Exception as e:  # noqa
        R.err(f"{name}: JSON parse error {e}")
        return

    # ---------------------------------------------------------------- geometry
    if geo.get("format_version") != "1.12.0":
        R.err(f"{name}: geo format_version {geo.get('format_version')}")
    geos = geo.get("minecraft:geometry", [])
    if len(geos) != 1:
        R.err(f"{name}: expected exactly one geometry, got {len(geos)}")
        return
    g = geos[0]
    desc = g["description"]
    if desc.get("identifier") != f"geometry.{name}":
        R.err(f"{name}: identifier {desc.get('identifier')}")
    tw, th = desc.get("texture_width"), desc.get("texture_height")
    bones = g.get("bones", [])
    names = [b["name"] for b in bones]
    if len(set(names)) != len(names):
        R.err(f"{name}: duplicate bone names")
    bmap = {b["name"]: b for b in bones}
    required = {"root", "body", "head", "right_arm", "left_arm"}  # "head" also turns with the look direction
    required |= {"right_leg", "left_leg"} if spec["legs"] else {"vortex"}
    for r in sorted(required - set(names)):
        R.err(f"{name}: missing required bone '{r}'")
    root = bmap.get("root")
    if root:
        if root.get("parent"):
            R.err(f"{name}: root has a parent")
        if root.get("pivot", [0, 0, 0]) != [0, 0, 0]:
            R.err(f"{name}: root pivot is {root.get('pivot')}")
    for b in bones:
        if b["name"] == "root":
            continue
        seen = set()
        cur = b
        while cur.get("parent"):
            if cur["name"] in seen:
                R.err(f"{name}: parent cycle at {b['name']}")
                break
            seen.add(cur["name"])
            par = cur["parent"]
            if par not in bmap:
                R.err(f"{name}: bone {cur['name']} has unknown parent {par}")
                break
            cur = bmap[par]
        if cur["name"] != "root":
            R.err(f"{name}: bone {b['name']} does not descend from root")
    def in_stage(bone):
        """True for evolution parts: the bone or one of its parents is named stage2_* / stage3_*."""
        cur, guard = bone, 0
        while cur is not None and guard < 64:
            if cur["name"].startswith(("stage2_", "stage3_")):
                return True
            cur = bmap.get(cur.get("parent"))
            guard += 1
        return False

    toggle_prefixes = tuple(spec.get("toggled", ()))

    def in_toggled(bone):
        """True for parts a boss shows and hides in a fight (CelestialBoss.toggledBones): the bone or one of its parents
        starts with one of its spec's "toggled" prefixes (the Magma Titan's "shell_": its obsidian shell)."""
        if not toggle_prefixes:
            return False
        cur, guard = bone, 0
        while cur is not None and guard < 64:
            if cur["name"].startswith(toggle_prefixes):
                return True
            cur = bmap.get(cur.get("parent"))
            guard += 1
        return False

    ncubes = 0
    nstage = 0
    ntoggled = 0
    occupancy = np.zeros((th, tw), dtype=np.int16)
    for b in bones:
        staged = in_stage(b)
        toggled = in_toggled(b)
        for c in b.get("cubes", []):
            if staged:
                nstage += 1
            elif toggled:
                ntoggled += 1
            else:
                ncubes += 1
            if not (is_vec3(c.get("origin")) and is_vec3(c.get("size"))):
                R.err(f"{name}: bad cube in {b['name']}")
                continue
            if any(abs(s - round(s)) > 1e-6 for s in c["size"]):
                R.warn(f"{name}: non-integer cube size {c['size']} in {b['name']} (box UV floors it)")
            uv = c.get("uv")
            if isinstance(uv, list):
                rects = gp.box_uv_rects(uv, c["size"])
                for face, (u, v, w, h) in rects.items():
                    if u < 0 or v < 0 or u + w > tw or v + h > th:
                        R.err(f"{name}: UV of cube in {b['name']} ({face}) outside texture")
                    else:
                        occupancy[int(v):int(v + h), int(u):int(u + w)] += 1
    over = int((occupancy > 1).sum())
    if over:
        R.warn(f"{name}: {over} texture pixels shared by more than one face")
    lo_c, hi_c = spec.get("cubes", (40, 120))
    if not (lo_c <= ncubes <= hi_c):
        R.err(f"{name}: {ncubes} base cubes (want {lo_c}-{hi_c})")
    if nstage > 70:
        R.err(f"{name}: {nstage} stage cubes (want at most 70)")
    if ntoggled > 40:
        R.err(f"{name}: {ntoggled} toggled cubes (want at most 40)")
    head = bmap.get("head")
    if head and head.get("rotation") and any(head["rotation"]):
        R.warn(f"{name}: head bone has a rest rotation {head['rotation']} (look-at code may overwrite it)")

    # textures
    tex = Image.open(paths["tex"])
    glow = Image.open(paths["glow"])
    if tex.size != (tw * 2, th * 2):
        R.err(f"{name}: texture is {tex.size}, expected {(tw * 2, th * 2)} (2x of {tw}x{th})")
    if glow.size != tex.size:
        R.err(f"{name}: glowmask is {glow.size}, texture {tex.size}")
    ta = np.array(tex.convert("RGBA"))
    ga = np.array(glow.convert("RGBA"))
    if ga.shape == ta.shape:
        gl = ga[..., 3] > 0
        if (gl & (ta[..., 3] == 0)).any():
            R.err(f"{name}: glowmask has pixels where the texture is transparent")
        R.note(f"{name}: glow pixels {int(gl.sum())} ({100.0 * gl.sum() / gl.size:.1f}% of atlas)")
    # extents vs hitbox
    gg = gp.load_geo(geo)
    lo, hi = gp.model_extent(gg)
    hbw, hbh = spec["hitbox"]
    width = max(-lo[0], hi[0]) * 2
    R.note(f"{name}: {ncubes} cubes, {len(bones)} bones, texture {tw}x{th} (png {tex.size[0]}x{tex.size[1]}); "
           f"model x {lo[0]:.1f}..{hi[0]:.1f} (width {width:.1f} vs hitbox {hbw * 16:.0f}), "
           f"y {lo[1]:.1f}..{hi[1]:.1f} (hitbox {hbh * 16:.0f}), z {lo[2]:.1f}..{hi[2]:.1f}")
    if lo[1] < -0.5:
        R.warn(f"{name}: model extends below the feet (y min {lo[1]:.1f})")

    # ---------------------------------------------------------------- animations
    if anim.get("format_version") != "1.8.0":
        R.err(f"{name}: animation format_version {anim.get('format_version')}")
    anims = anim.get("animations", {})
    tm = timings.load(name) if timings.exists(name) else None
    converted = tm is not None and tm.converted
    want = dict(spec.get("common", COMMON_ANIMS))
    want.update(spec["anims"])
    if converted:
        fixed = contract.expected_lengths(tm)
        want = {an: L for an, L in want.items() if an not in fixed}   # the timings fix these
        for an in LOOPS_2:
            if an not in want:
                R.err(f"{name}: converted (its timings say fullAnimationSet): give its loop '{an}' a length in 'common'")
    for an, length in want.items():
        if an not in anims:
            R.err(f"{name}: missing animation '{an}'")
            continue
        a = anims[an]
        L = a.get("animation_length")
        if L is None or abs(L - length) > 0.051:
            R.err(f"{name}: {an} length {L}, expected ~{length}")
        loop = a.get("loop", False)
        if an in LOOPING and loop is not True:
            R.err(f"{name}: {an} should loop")
        if an.startswith("attack") or an in ONCE:
            if loop is True:
                R.err(f"{name}: {an} must not loop")
        if an == "death" and loop not in ("hold_on_last_frame", False):
            R.err(f"{name}: death loop is {loop}")
    if converted:
        for an in contract.expected_lengths(tm):
            a = anims.get(an, {})
            if a.get("loop") is True:
                R.err(f"{name}: {an} must not loop")
        for m in contract.check(anims, tm, wrap=lambda bn: bn.startswith("vortex_ring")):
            R.err(f"{name}: {m}")
        if spec.get("legs") and "walk_speed" in tm.data.get("points", {}):
            check_walks(name, tm, anims, R)
    for an, a in anims.items():
        L = a.get("animation_length", 0)
        for bn, bd in a.get("bones", {}).items():
            if bn not in bmap:
                R.err(f"{name}: {an} animates unknown bone '{bn}'")
            for chan, ch in bd.items():
                if chan not in ("rotation", "position", "scale"):
                    R.err(f"{name}: {an}/{bn} unknown channel {chan}")
                    continue
                if isinstance(ch, list):
                    if not is_vec3(ch):
                        R.err(f"{name}: {an}/{bn}/{chan} bad constant value")
                    continue
                for tk, v in ch.items():
                    try:
                        tt = float(tk)
                    except ValueError:
                        R.err(f"{name}: {an}/{bn}/{chan} bad time key {tk}")
                        continue
                    if tt < -1e-6 or tt > L + 1e-6:
                        R.err(f"{name}: {an}/{bn}/{chan} key {tk} outside 0..{L}")
                    if not is_vec3(v):
                        R.err(f"{name}: {an}/{bn}/{chan}@{tk} is not 3 numbers: {v}")
        # attacks/phase start and end near the idle (rest) pose; a converted boss's attacks: its stage's (above)
        if an == "phase" or (an.startswith("attack") and not converted):
            worst = 0.0
            where = ""
            for bn, bd in a.get("bones", {}).items():
                for chan, ch in bd.items():
                    if not isinstance(ch, dict):
                        continue
                    ks = sorted(ch.items(), key=lambda kv: float(kv[0]))
                    for (tk, v) in (ks[0], ks[-1]):
                        base = 1.0 if chan == "scale" else 0.0
                        dev = [abs(x - base) for x in v]
                        if chan == "rotation" and bn.startswith("vortex_ring"):
                            dev = [min(d % 360, 360 - d % 360) for d in dev]
                        lim = 4.0 if chan == "rotation" else (0.6 if chan == "position" else 0.05)
                        d = max(dev) / lim
                        if d > worst:
                            worst, where = d, f"{bn}/{chan}@{tk}={v}"
            if worst > 1.0:
                R.err(f"{name}: {an} does not start/end near rest pose ({where})")
    R.note(f"{name}: animations {sorted(anims)}")


def check_walks(name, tm, anims, R):
    """A converted titan's walks keep their planted feet on the ground: each stage's walk against that stage's ground
    speed and size (the timings' walk_speed and stage_size, CelestialBoss.exportWalk), its worst contact at most
    animkit.check.SLIDE_MAX of the way the ground passes (animkit.check.foot_slide); a walk with no whole contact is an
    error too."""
    fam = family.load("titans")
    speed, size = tm.point("walk_speed"), tm.point("stage_size")
    geo0 = gp.load_geo(os.path.join(ASSETS, "geo", "entity", f"{name}.geo.json"))
    for st, an in enumerate(("walk", "walk_p2", "walk_p3")):
        if an not in anims:
            continue
        try:
            med, worst = anim_check.foot_slide(gp, fam.stage_geo(geo0, st + 1), anims[an],
                                               {"right": "right_foot", "left": "left_foot"}, speed[st], size[st])
        except anim_check.NoContact as e:
            R.err(f"{name}: {an}: {e}")
            continue
        if worst > anim_check.SLIDE_MAX:
            R.err(f"{name}: {an}'s planted feet slide {100 * worst:.1f} % of the ground's way in its worst contact (at most "
                  f"{100 * anim_check.SLIDE_MAX:.0f} %; stride it with animkit.rig.stride, roll the feet with "
                  f"Legs.pivoted)")
        else:
            R.note(f"{name}: {an} planted feet slide {100 * worst:.1f} % at worst (median {100 * med:.1f} %)")


def main():
    R = Report()
    for name, spec in {**TITANS, **MINIONS}.items():
        check_titan(name, spec, R)
    for m in R.info:
        print("  info:", m)
    for m in R.warnings:
        print("  WARN:", m)
    for m in R.errors:
        print("  ERROR:", m)
    print(f"{len(R.errors)} errors, {len(R.warnings)} warnings")
    sys.exit(1 if R.errors else 0)


if __name__ == "__main__":
    main()
