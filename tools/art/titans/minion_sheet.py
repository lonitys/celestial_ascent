"""Key-frame sheet of a built minion (or any titan-pipeline model): one row per time, one column per view.

python minion_sheet.py NAME ANIM t1,t2,... [--views front,3/4,side] [--scale 9] [--frame 44,52] [--out PATH]
"""
import argparse
import os

from PIL import Image, ImageDraw

import geo_preview as gp
import titanlib as tl

VIEWS = {"front": (0, -8), "3/4": (35, -14), "side": (90, -6), "back": (180, -10), "3/4l": (-35, -14),
         "3/4b": (145, -14), "low": (25, 10), "top": (20, -50)}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("name")
    ap.add_argument("anim")
    ap.add_argument("times")
    ap.add_argument("--views", default="front,3/4,side")
    ap.add_argument("--scale", type=float, default=9)
    ap.add_argument("--frame", default="44,52")
    ap.add_argument("--cy", type=float, default=None, help="model height at the frame's centre")
    ap.add_argument("--out")
    a = ap.parse_args()
    p = tl.asset_paths(a.name)
    geo = gp.load_geo(p["geo"])
    tex = gp.load_rgba(p["tex"])
    glow = gp.load_rgba(p["glow"])
    anim = gp.load_anims(p["anim"])[a.anim]
    fw, fh = (float(x) for x in a.frame.split(","))
    W, H = int(fw * a.scale), int(fh * a.scale)
    cy = a.cy if a.cy is not None else fh / 2 - 12
    times = [float(t) for t in a.times.split(",")]
    views = a.views.split(",")
    sheet = Image.new("RGB", (W * len(views), H * len(times)), (18, 18, 22))
    for r, t in enumerate(times):
        pose = gp.sample_anim(anim, t)
        for c, v in enumerate(views):
            yaw, pitch = VIEWS[v]
            im = gp.render(geo, tex, glow, pose, yaw=yaw, pitch=pitch, scale=a.scale, size=(W, H), center=(0, cy))
            ImageDraw.Draw(im).text((5, 4), f"{a.anim} t={t:.2f} {v}", fill=(230, 230, 240))
            sheet.paste(im, (c * W, r * H))
    out = a.out or os.path.join(tl.PREVIEW, f"{a.name}_{a.anim}_keys.png")
    sheet.save(out)
    print(out, sheet.size)


if __name__ == "__main__":
    main()
