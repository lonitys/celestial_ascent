"""Stage I-III proof for the armour sets (C1): what a set's geo, animation, textures and glowmasks show at stages I to III
is exactly what they showed at a base commit, however many stage IV/V parts were added since.

For each set named (default: all five), against `git show <base>:<path>`:
  - geo: the bones named stage4_*/stage5_* removed and texture_height set back to the base's, the JSON equals the base
    geo exactly (as parsed, and as written by armorkit.export_geo: json.dumps(indent=1));
  - animation: those bones' channels removed from every clip, the JSON equals the base animation exactly;
  - every texture and its glowmask (titan: all five themes): the base image's region of the new image, pixel for pixel,
    equals the base image (same width, the new one at least as tall), and the new rows below it are transparent wherever no
    stage IV/V cube's UV footprint lies.
Prints one line per check and "STAGE PROOF OK (<n> checks)"; exits 1 on any failure. A base whose geo of a set already
has stage IV/V bones is refused for that set (a failure): the proof needs the commit before the set's art. A texture
whose PNG is not its geo's declared size (times the texel scale) is a failure too.

python -I stage_proof.py BASE [set ...]      (run from the repository's root)
"""
import io
import json
import math
import subprocess
import sys

import numpy as np
from PIL import Image

A = "src/main/resources/assets/celestialascent"
SETS = {"titan": ["", "_frost", "_tide", "_storm", "_magma"], "imperial": [""], "stellar": [""], "void": [""],
        "ascendant": [""]}


def late(name):
    return name.startswith("stage4_") or name.startswith("stage5_")


def blob(base, path):
    r = subprocess.run(["git", "show", f"{base}:{path}"], capture_output=True)
    if r.returncode != 0:
        raise SystemExit(f"git show {base}:{path} failed: {r.stderr.decode('utf-8', 'replace').strip()}")
    return r.stdout


def text(data):
    return data.decode("utf-8").replace("\r\n", "\n")


def footprints(geo, tw, th, k):
    """A mask of the texels the stage IV/V cubes' box-UV footprints cover (2 (d + w) by d + h, times the scale k)."""
    mask = np.zeros((th * k, tw * k), dtype=bool)
    for b in geo["bones"]:
        if not late(b["name"]):
            continue
        for c in b.get("cubes", []):
            w, h, d = (math.floor(s + 1e-6) for s in c["size"])
            u, v = c["uv"]
            mask[int(v * k):int((v + d + h) * k), int(u * k):int((u + 2 * (d + w)) * k)] = True
    return mask


def main(argv):
    base, keys = argv[0], argv[1:] or list(SETS)
    fails, checks = [], 0
    for key in keys:
        gpath = f"{A}/geo/item/armor/{key}_armor.geo.json"
        apath = f"{A}/animations/item/armor/{key}_armor.animation.json"
        old_geo_text = text(blob(base, gpath))
        new_geo = json.loads(open(gpath, encoding="utf-8").read())
        old_geo = json.loads(old_geo_text)
        g = new_geo["minecraft:geometry"][0]
        g_old = old_geo["minecraft:geometry"][0]
        base_late = sum(1 for b in g_old["bones"] if late(b["name"]))
        if base_late:
            checks += 1
            print(f"{key}: the base {base}'s geo already has {base_late} stage IV/V bones: REFUSED, use the pre-art base "
                  f"(the commit before this set's stage IV/V art)")
            fails.append(f"{key} base")
            continue
        tw, th = g["description"]["texture_width"], g["description"]["texture_height"]
        th_old = g_old["description"]["texture_height"]
        stripped = json.loads(json.dumps(new_geo))
        sg = stripped["minecraft:geometry"][0]
        sg["bones"] = [b for b in sg["bones"] if not late(b["name"])]
        sg["description"]["texture_height"] = th_old
        n_late = sum(1 for b in g["bones"] if late(b["name"]))
        ok = stripped == old_geo and json.dumps(stripped, indent=1) == old_geo_text
        checks += 1
        print(f"{key}: geo without its {n_late} stage IV/V bones, height {th} -> {th_old}: {'SAME' if ok else 'DIFF'}")
        if not ok:
            fails.append(f"{key} geo")
        old_anim = json.loads(text(blob(base, apath)))
        new_anim = json.loads(open(apath, encoding="utf-8").read())
        for clip in new_anim.get("animations", {}).values():
            clip["bones"] = {n: v for n, v in clip.get("bones", {}).items() if not late(n)}
        ok = new_anim == old_anim
        checks += 1
        print(f"{key}: animation without the stage IV/V bones: {'SAME' if ok else 'DIFF'}")
        if not ok:
            fails.append(f"{key} animation")
        for var in SETS[key]:
            for suffix in ("", "_glowmask"):
                tpath = f"{A}/textures/item/armor/{key}_armor{var}{suffix}.png"
                old = np.array(Image.open(io.BytesIO(blob(base, tpath))).convert("RGBA"))
                new = np.array(Image.open(tpath).convert("RGBA"))
                k = new.shape[1] // tw
                if k < 1 or new.shape[:2] != (th * k, tw * k):
                    checks += 1
                    print(f"{key}{var}{suffix}: the PNG is {new.shape[1]}x{new.shape[0]}, not the geo's declared "
                          f"{tw}x{th} times a scale: SIZE DIFF")
                    fails.append(f"{key}{var}{suffix} size")
                    continue
                same_w = new.shape[1] == old.shape[1] and new.shape[0] >= old.shape[0]
                region = same_w and np.array_equal(new[:old.shape[0], :old.shape[1]], old)
                below = new[old.shape[0]:] if same_w else None
                foot = footprints(new_geo["minecraft:geometry"][0], tw, th, k)[old.shape[0]:] if same_w else None
                stray = int(((below[..., 3] > 0) & ~foot).sum()) if same_w else -1
                ok = region and stray == 0
                checks += 1
                print(f"{key}{var}{suffix}: {old.shape[1]}x{old.shape[0]} -> {new.shape[1]}x{new.shape[0]}; "
                      f"old region {'SAME' if region else 'DIFF'}; texels below it outside the IV/V footprints: {stray}")
                if not ok:
                    fails.append(f"{key}{var}{suffix} texture")
    if fails:
        print("STAGE PROOF FAILED: " + ", ".join(fails))
        sys.exit(1)
    print(f"STAGE PROOF OK ({checks} checks)")


if __name__ == "__main__":
    main(sys.argv[1:])
