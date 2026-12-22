"""One-sided plane scan: for every zero-thickness armour cube, the opaque texel count of its two big faces in each
texture. GeckoLib bakes both quads; if one face is transparent the plane vanishes from that side, which geo_preview does
not show (it skips texels of low alpha, so the opaque twin always wins). Pairs with one face empty, or whose counts differ
by more than a quarter, are suspicious (a stage IV/V plane too). python -I tools/art/armor/plane_scan.py [ASSETS_DIR]
(run from the repository's root); exit 1 when any pair is suspicious."""
import json
import math
import os
import sys

import numpy as np
from PIL import Image

A = sys.argv[1] if len(sys.argv) > 1 else os.path.join("src", "main", "resources", "assets", "celestialascent")
PAIRS = {0: ("west", "east"), 1: ("up", "down"), 2: ("north", "south")}   # zero axis -> the two faces that remain


def rects(uv, size):
    u, v = uv
    w, h, d = (math.floor(s + 1e-6) for s in size)
    return {"west": (u, v + d, d, h), "north": (u + d, v + d, w, h), "east": (u + d + w, v + d, d, h),
            "south": (u + d + w + d, v + d, w, h), "up": (u + d, v, w, d), "down": (u + d + w, v, w, d)}


bad = total = 0
for key, variants in {"titan": ["", "_frost", "_tide", "_storm", "_magma"], "imperial": [""], "stellar": [""], "void": [""],
                      "ascendant": [""]}.items():
    with open(os.path.join(A, "geo", "item", "armor", f"{key}_armor.geo.json"), encoding="utf-8") as f:
        g = json.load(f)["minecraft:geometry"][0]
    tw = g["description"]["texture_width"]
    for var in variants:
        tex = np.array(Image.open(os.path.join(A, "textures", "item", "armor", f"{key}_armor{var}.png")).convert("RGBA"))
        k = tex.shape[1] // tw
        for b in g["bones"]:
            for i, c in enumerate(b.get("cubes", [])):
                z = [ax for ax in range(3) if math.floor(c["size"][ax] + 1e-6) == 0]
                if not z:
                    continue
                total += 1
                f1, f2 = PAIRS[z[0]]
                r = rects(c["uv"], c["size"])
                n = []
                for face in (f1, f2):
                    u, v, w, h = r[face]
                    n.append(int((tex[int(v * k):int((v + h) * k), int(u * k):int((u + w) * k), 3] > 0).sum()))
                if (n[0] == 0) != (n[1] == 0) or abs(n[0] - n[1]) > 0.25 * max(n):
                    bad += 1
                    print(f"ONE-SIDED? {key}{var} {b['name']}#{i} {f1}={n[0]} {f2}={n[1]}")
print(f"{total} plane faces-pairs checked, {bad} suspicious")
sys.exit(1 if bad else 0)
