"""Sun fire: the Sun Herald's burning ground (Bosses 2.0), the mod's own non-spreading fire.

Writes, all hand-authored here (datagen writes no state or model for it):
  textures/block/sun_fire_0.png, sun_fire_1.png   animated strips, 16 x 16*32 (32 frames, one a tick), + .mcmeta
  models/block/sun_fire_floor0/1, _side0/1, _side_alt0/1   on vanilla's fire templates, cutout
  blockstates/sun_fire.json                      vanilla soul fire's multipart (a floor and four sides)
and the previews sun_fire_frames.png (every other frame of both strips) and sun_fire_patch.png (a 3x3 patch drawn
as the game lays the planes, at three moments) in tools/art/wave2/preview.

The look: sunlight burning, not wood fire. White-gold hearts and pale gold tongues over amber roots, licking up in
three or four tongues that rise and part as they climb; the strips tile left to right (the side planes of
neighbouring cells meet) and loop in time (every motion has a whole number of periods over the 32 frames).

usage: python gen_sun_fire.py      (from tools/art/wave2)
"""
import json
import math
import os

import numpy as np
from PIL import Image, ImageDraw

from w2common import ASSETS, PREVIEW, sheet, write_json

FRAMES = 32
# amber roots to a white-gold heart (sunlight: paler and yellower than vanilla's orange fire, so it reads as the boss's)
PAL = np.array([[int(h[i:i + 2], 16) for i in (1, 3, 5)] for h in
                ('#8a3a00', '#c06a00', '#e8960e', '#ffbe22', '#ffd84a', '#ffe97a', '#fff6b4', '#fffce6')], dtype=float)
TAU = 2 * math.pi


def field(x, y, t, seed):
    """A smooth field over the tile, periodic in x (16) and in t (1): several waves rising at whole speeds."""
    r = np.random.RandomState(seed)
    v = np.zeros_like(x)
    for kx, ky, kt, amp in ((1, 1, 2, 0.55), (2, 2, 3, 0.35), (3, 1, 4, 0.25), (1, 3, 5, 0.2), (4, 2, 6, 0.12)):
        ph = r.uniform(0, TAU)
        v += amp * np.sin(TAU * (kx * x / 16.0 + ky * y / 16.0 + kt * t) + ph)
    return v


def frame(k, seed, tongues):
    """One frame: 16x16 RGBA. y = 0 at the top."""
    t = k / FRAMES
    y, x = np.mgrid[0:16, 0:16].astype(float)
    h = (15.5 - y) / 16.0                                     # 0 at the bottom, 1 at the top
    n = field(x, y, t, seed)
    # the tongues: bright columns that sway and part as they rise
    sway = 0.9 * np.sin(TAU * (h * 1.2 + 2 * t) + seed) + 0.6 * np.sin(TAU * (h * 0.7 - 3 * t + 0.3 * seed))
    col = 0.5 + 0.5 * np.cos(TAU * tongues * (x + sway) / 16.0)
    heat = (1 - h) ** 1.5 * 0.95 + 0.75 * col * (1 - 0.3 * h) + 0.3 * n - 0.45 * h - 0.32
    # flickering tips: little flames breaking off near the top
    tip = (h > 0.62) & (np.sin(TAU * (x / 4.0 + 4 * t) + n * 2 + seed) > 0.55) & (heat > 0.08)
    heat = np.where(tip, heat + 0.18, heat)
    alpha = heat > 0.22
    v = np.clip((heat - 0.22) / 1.05, 0, 1) ** 1.05
    idx = np.clip(v * (len(PAL) - 1), 0, len(PAL) - 1.001)
    i0 = np.floor(idx).astype(int)
    f = (idx - i0)[..., None]
    rgb = PAL[i0] * (1 - f) + PAL[np.minimum(i0 + 1, len(PAL) - 1)] * f
    bayer = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) / 16.0 - 0.5
    rgb = rgb + bayer[(y % 4).astype(int), (x % 4).astype(int)][..., None] * 10
    out = np.zeros((16, 16, 4), dtype=np.uint8)
    out[..., :3] = np.clip(rgb, 0, 255).astype(np.uint8)
    out[..., 3] = np.where(alpha, 255, 0)
    return out


def strip(seed, tongues):
    return np.concatenate([frame(k, seed, tongues) for k in range(FRAMES)], axis=0)


def models():
    out = []
    for n in (0, 1):
        tex = f"celestialascent:block/sun_fire_{n}"
        for kind, parent in (("floor", "template_fire_floor"), ("side", "template_fire_side"), ("side_alt", "template_fire_side_alt")):
            name = f"sun_fire_{kind}{n}"
            write_json(f"models/block/{name}.json", {
                "parent": f"minecraft:block/{parent}",
                "render_type": "minecraft:cutout",
                "textures": {"particle": tex, "fire": tex},
            })
            out.append(name)
    sides = [{"model": f"celestialascent:block/sun_fire_{k}{n}"} for k in ("side", "side_alt") for n in (0, 1)]
    parts = [{"apply": [{"model": "celestialascent:block/sun_fire_floor0"}, {"model": "celestialascent:block/sun_fire_floor1"}]}]
    for rot in (0, 90, 180, 270):
        parts.append({"apply": [dict(s, **({"y": rot} if rot else {})) for s in sides]})
    write_json("blockstates/sun_fire.json", {"multipart": parts})
    return out


def patch_preview(strips):
    """A 3x3 patch of sun fire seen from above and in front, its floor and side planes as the templates lay them
    (crossed and leaning), at three moments of the loop."""
    W, H = 300, 220
    shots = []
    for k in (0, 10, 21):
        im = Image.new("RGBA", (W, H), (44, 46, 58, 255))
        d = ImageDraw.Draw(im)
        d.polygon([(30, 170), (270, 170), (300, 215), (0, 215)], fill=(96, 92, 110, 255))  # the ground
        tiles = []
        for gz in range(3):
            for gx in range(3):
                s = strips[(gx + gz) % 2]
                tile = Image.fromarray(s[k * 16:(k + 1) * 16]).resize((64, 64), Image.NEAREST)
                tiles.append((gz, gx, tile))
        for gz, gx, tile in sorted(tiles, key=lambda q: -q[0]):
            x0 = 52 + gx * 64 - gz * 12
            y0 = 112 - gz * 10
            im.alpha_composite(tile, (int(x0), int(y0)))
        shots.append((f"t{k}", im))
    out = Image.new("RGBA", (W * 3 + 40, H + 30), (24, 24, 30, 255))
    d = ImageDraw.Draw(out)
    for i, (n, im) in enumerate(shots):
        out.alpha_composite(im, (10 + i * (W + 10), 24))
        d.text((10 + i * (W + 10), 4), n, fill=(220, 220, 220, 255))
    path = os.path.join(PREVIEW, "sun_fire_patch.png")
    out.save(path)
    return path


def main():
    strips = [strip(1701, 3.0), strip(1709, 4.0)]
    for n, s in enumerate(strips):
        Image.fromarray(s).save(os.path.join(ASSETS, "textures", "block", f"sun_fire_{n}.png"))
        with open(os.path.join(ASSETS, "textures", "block", f"sun_fire_{n}.png.mcmeta"), "w", newline="\n") as f:
            f.write('{\n  "animation": {\n    "frametime": 1\n  }\n}\n')
    print("models", models())
    frames = [(f"{n}:{k}", Image.fromarray(strips[n][k * 16:(k + 1) * 16])) for n in (0, 1) for k in range(0, FRAMES, 2)]
    print(sheet(frames, "sun_fire_frames.png", cols=16, bg=(40, 40, 52)))
    print(patch_preview(strips))


if __name__ == "__main__":
    main()
