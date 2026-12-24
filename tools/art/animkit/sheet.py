"""Key-frame sheets of a boss clip, at clip ticks: one column per key (labelled with its tick and moment), one row per
view, the boss's stage parts and stage texture shown as in the game (the family's stage_preview rules), drawn with the
family's own renderer.

python tools/art/animkit/sheet.py NAME CLIP "0:start,14:peak,18:IMPACT,30:recovery" [--stage 3]
                                  [--views 3/4,side,front] [--scale 3.2] [--frame 120,96] [--out PATH]

From Python: sheet(fam, name, clip, keys, stage=1, views=..., out=None) -> path. Sheets go to the family's
preview/clips/. Ticks are clip ticks: a retimed attack clip's anim script converts its server ticks (Retime.clip_tick).
"""
import argparse
import importlib
import os
import sys

from PIL import Image, ImageDraw

VIEWS = {"front": (0, -6), "3/4": (35, -12), "3/4l": (-35, -12), "side": (90, -6), "sidel": (-90, -6),
         "back": (180, -10), "3/4b": (145, -12), "low": (25, 8), "top": (20, -55)}


def out_dir(fam):
    return os.path.join(fam.preview, "clips")


def _assets(fam, name, stage, stage_tex=False):
    """The model with stage ``stage``'s parts; its stage texture with ``stage_tex`` (busier: veins), else the base one,
    which reads poses better."""
    gp = fam.gp
    p = fam.asset_paths(name)
    geo = fam.stage_geo(gp.load_geo(p["geo"]), stage)
    tex, glow = p["tex"], p["glow"]
    if stage > 1 and stage_tex:
        st = p["tex"].replace(".png", f"_stage{stage}.png")
        if os.path.isfile(st):
            tex, glow = st, st.replace(".png", "_glowmask.png")
    return geo, gp.load_rgba(tex), gp.load_rgba(glow), gp.load_anims(p["anim"])


def parse_keys(keys):
    if isinstance(keys, str):
        keys = [(float(k.split(":")[0]), k.split(":")[1] if ":" in k else "") for k in keys.split(",")]
    return keys


def sheet(fam, name, clip, keys, stage=1, views=("3/4", "side"), scale=3.0, frame=(120, 96), out=None, center=None, cols=5):
    """keys: [(tick, label)] or "tick:label,..." (clip ticks); at most ``cols`` keys per row block; returns the path."""
    gp = fam.gp
    keys = parse_keys(keys)
    geo, tex, glow, anims = _assets(fam, name, stage)
    anim = anims[clip]
    fw, fh = frame
    W, H = int(fw * scale), int(fh * scale)
    top = 18
    ncol = min(cols, len(keys))
    blocks = (len(keys) + ncol - 1) // ncol
    img = Image.new("RGB", (W * ncol, (H * len(views) + 4) * blocks + top), (18, 18, 22))
    d = ImageDraw.Draw(img)
    L = anim.get("animation_length", 0)
    d.text((6, 3), f"{name} {clip} (stage {stage}, {L:.2f}s = {round(L * 20)} ticks)", fill=(255, 255, 255))
    c = center or (0, fh / 2 - 10)
    for i, (tick, label) in enumerate(keys):
        pose = gp.sample_anim(anim, tick / 20.0)
        for r, v in enumerate(views):
            yaw, pitch = VIEWS[v]
            im = gp.render(geo, tex, glow, pose, yaw=yaw, pitch=pitch, scale=scale, size=(W, H), center=c)
            dd = ImageDraw.Draw(im)
            dd.text((5, 4), f"t{tick:g} {label}", fill=(255, 236, 140) if "IMPACT" in label.upper() else (230, 230, 240))
            if r == 0:
                dd.text((5, H - 14), v, fill=(150, 150, 165))
            img.paste(im, ((i % ncol) * W, top + (i // ncol) * (H * len(views) + 4) + r * H))
    os.makedirs(out_dir(fam), exist_ok=True)
    out = out or os.path.join(out_dir(fam), f"{name}_{clip.replace('.', '_')}_s{stage}.png")
    img.save(out)
    return out


def views_of(fam, name, clip, ticks, stage=1, views=("front", "3/4", "side", "3/4l"), scale=4.0, frame=(100, 90), out=None):
    """A few clip ticks of a clip, each as one row of views side by side (close inspection of a key pose)."""
    gp = fam.gp
    if isinstance(ticks, (int, float)):
        ticks = [ticks]
    geo, tex, glow, anims = _assets(fam, name, stage)
    anim = anims[clip]
    fw, fh = frame
    W, H = int(fw * scale), int(fh * scale)
    img = Image.new("RGB", (W * len(views), H * len(ticks)), (18, 18, 22))
    for r, tick in enumerate(ticks):
        pose = gp.sample_anim(anim, tick / 20.0)
        for i, v in enumerate(views):
            yaw, pitch = VIEWS[v]
            im = gp.render(geo, tex, glow, pose, yaw=yaw, pitch=pitch, scale=scale, size=(W, H), center=(0, fh / 2 - 10))
            ImageDraw.Draw(im).text((5, 4), f"{clip} t{tick:g} {v} (stage {stage})", fill=(230, 230, 240))
            img.paste(im, (i * W, r * H))
    os.makedirs(out_dir(fam), exist_ok=True)
    out = out or os.path.join(out_dir(fam), f"{name}_{clip.replace('.', '_')}_views.png")
    img.save(out)
    return out


def main(argv=None):
    from animkit import family
    ap = argparse.ArgumentParser(description="key-frame sheet of a boss clip")
    ap.add_argument("name")
    ap.add_argument("clip")
    ap.add_argument("keys")
    ap.add_argument("--stage", type=int, default=1)
    ap.add_argument("--views", default="3/4,side")
    ap.add_argument("--scale", type=float, default=3.0)
    ap.add_argument("--frame", default="120,96")
    ap.add_argument("--out")
    a = ap.parse_args(argv)
    fam = family.load(family.find(a.name))
    fw, fh = (float(x) for x in a.frame.split(","))
    print(sheet(fam, a.name, a.clip, a.keys, a.stage, a.views.split(","), a.scale, (fw, fh), a.out))


if __name__ == "__main__":
    sys.path[0] = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    importlib.import_module("animkit.sheet").main()
