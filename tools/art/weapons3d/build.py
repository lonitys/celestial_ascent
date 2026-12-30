"""Writes the 3D weapons at every stage: every set's bow and crossbow, and the sword, battleaxe and multitool of the sets that
have them in 3D.

    python build.py [set ...]       (all sets without an argument)

A set's bow and crossbow are drawn by the module <set>.py, its melee weapons by <set>_melee.py beside it; a set without that one
keeps the flat sprites of tools/art/gen_weapons.py.

For a set, a kind and a stage:
- models/item/weapon3d/<set>_<kind>/<stage>_<state>.json and ..._glow.json: the body and the glow of each draw or load state (a
  melee weapon has the idle one only);
- textures/item/weapon3d/<set>_<kind>_<stage>.png: the one texture of them all;
- textures/item/weapons/<set>_<kind>_<stage>[_arrow].png and <set>_<kind>_gem_<stage>[_arrow].png: the inventory's flat icon
  (the crossbow's second one is the loaded one), what the element tints on a layer of its own;
- preview/<set>_<kind>.png: a sheet to look at, beside vanilla's.
The models that pick a state and a perspective (models/item/<set>_<kind>*.json) are datagen's (ItemModelGen), which needs these
files to be there. The output is the same every time."""
import importlib
import os
import sys

sys.dont_write_bytecode = True
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [HERE]
import numpy as np  # noqa: E402
from PIL import Image  # noqa: E402

import elkit as K  # noqa: E402

SETS = ("titan", "imperial", "stellar", "void", "ascendant")
LOOK = (0x6A, 0xC8, 0xFF)                                         # the previews' element colour
VANILLA = {"bow": {"idle": "bow", "pull0": "bow_pulling_0", "pull1": "bow_pulling_1", "pull2": "bow_pulling_2"},
           "crossbow": {"idle": "crossbow_standby", "pull0": "crossbow_pulling_0", "pull1": "crossbow_pulling_1",
                        "pull2": "crossbow_pulling_2", "arrow": "crossbow_arrow"},
           "sword": {"idle": "netherite_sword"}, "battleaxe": {"idle": "netherite_axe"}, "multitool": {"idle": "netherite_pickaxe"}}
PULL = {"idle": None, "pull0": 0.4, "pull1": 0.75, "pull2": 1.0, "arrow": None}
SWING = {"rest": 0.0, "swing 0.2": 0.2, "swing 0.5": 0.5}         # what a melee weapon's sheet shows in first person


def modules(names=()):
    """(set, module) of the sets named, or of all: each set's own and, if there is one, its melee weapons'."""
    for name in names or SETS:
        for m in (name, name + "_melee"):
            if os.path.exists(os.path.join(HERE, m + ".py")):
                yield name, importlib.import_module(m)


def drawn():
    """The weapons that have a 3D look, and with it an icon from here: {<set>_<kind>}."""
    return {f"{name}_{kind}" for name, m in modules() for kind in m.KINDS}


def save(im, *path):
    p = os.path.join(*path)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    im.save(p)


def weapon(name, kind, spec, stage):
    """Writes one weapon at one stage; returns its sheet and its icons."""
    sheet = K.Sheet({s: spec["make"](stage, s) for s in spec["states"]}, spec["shaders"], up=spec["up"])
    if spec.get("flush"):
        sheet.flush()
    counts = K.check(sheet, f"{name}_{kind} {stage}", stage)
    display = spec["display"](stage)
    texture = f"celestialascent:item/weapon3d/{name}_{kind}_{stage}"
    save(Image.fromarray(sheet.img, "RGBA"), K.ASSETS, "textures", "item", "weapon3d", f"{name}_{kind}_{stage}.png")
    for s in spec["states"]:
        for glow in (False, True):
            m = sheet.model(s, texture, display, glow)
            assert m["elements"], (name, kind, stage, s, glow)
            K.write_model(os.path.join(K.ASSETS, "models", "item", "weapon3d", f"{name}_{kind}", f"{stage}_{s}{'_glow' if glow else ''}.json"), m)
    flat = K.Sheet({s: spec["make"](stage, s, icon=True) for s in spec["icons"].values()}, spec["shaders"], up=spec["up"], size=256)
    icons = {}
    for end, s in spec["icons"].items():
        base, gem = icons[end] = K.icon(flat, s, spec["yaw"], spec["fill"][stage - 1], **({"outline": spec["line"]} if "line" in spec else {}))
        save(base, K.ASSETS, "textures", "item", "weapons", f"{name}_{kind}_{stage}{end}.png")
        layer = os.path.join(K.ASSETS, "textures", "item", "weapons", f"{name}_{kind}_gem_{stage}{end}.png")
        if np.asarray(gem)[..., 3].any():
            save(gem, layer)
        elif os.path.exists(layer):                                # nothing on it is the element's: no such layer, nor an older look's
            os.remove(layer)
    print(f"{name}_{kind} {stage}: texture {sheet.used:.0%}; " + ", ".join(f"{s} {a} elements ({b} drawn) {q} quads" for s, (a, b, q) in counts.items()))
    return sheet, icons


def preview(name, kind, spec, made):
    """The weapon's sheet: each stage from the side, turned, in first person in every state or at some moments of a swing; vanilla's
    the same way; the icons."""
    ranged = kind in ("bow", "crossbow")
    van = {"rotation": [0, -90, 25] if kind == "bow" else [-90, 0, -55], "translation": [1.13, 3.2, 1.13], "scale": [.68] * 3}
    if spec["up"] == "y":                                         # upright: from its side, turned to its string, to its back
        size, views = (270, 420 if ranged else 450), [K.R(10 if a else 0, a, 0) @ K.T(0.1, 0, 0) for a in (0, -40, 40)]
    else:                                                         # lying: from above, from behind, from before
        size, views = (380, 420), [K.R(a - 90, 0, 0) @ K.R(0, 0, b) @ K.T(0.1, 0, 0) for a, b in ((90, 0), (30, -60), (35, 130))]
    rows = []
    for stage, (sheet, icons) in made.items():
        display = spec["display"](stage)
        at = np.eye(4) if ranged else K.T(*(0.5 - K.middle(sheet.states["idle"]) / 16)) @ K.T(-0.1, 0, 0)
        row = [K.label(K.render(K.quads_of(sheet, "idle", LOOK), K.T(0, 0, -4) @ v @ at, *size, scale=220, ss=2), f"{stage}") for v in views]
        for s in spec["states"] if ranged else ():
            row.append(K.label(K.in_hand(sheet, s, display, kind, LOOK, 480, 270, pull=PULL[s], charged=s == "arrow", ss=2), s))
        for s, t in {} if ranged else SWING.items():
            row.append(K.label(K.held(K.quads_of(sheet, "idle", LOOK), display, 480, 270, t=t, ss=2), s))
        box = Image.new("RGBA", (150, 270), (139, 139, 139, 255))
        for n, (base, gem) in enumerate(icons.values()):
            im = K.tinted(base, gem, LOOK)
            box.alpha_composite(im.resize((96, 96), 0), (6, 6 + n * 110))
            box.alpha_composite(im, (110, 6 + n * 110))
        rows.append(row + [box])
    f = 135 / np.tan(K.FOV / 2 * K.RAD)
    rows.append([K.label(K.render(K.sprite_quads(VANILLA[kind][s]), K.first_person(kind, PULL[s], s == "arrow") @ K.shown(van), 480, 270, focal=f), "vanilla " + s)
                 for s in spec["states"]] if ranged else
                [K.label(K.held(K.sprite_quads(VANILLA[kind]["idle"]), K.HANDHELD, 480, 270, t=t), "vanilla " + s) for s, t in SWING.items()])
    save(K.grid(rows), K.PREVIEW, f"{name}_{kind}.png")


def main(names):
    for name, m in modules(names):
        for kind, spec in m.KINDS.items():
            spec = dict(spec, shaders=m.SHADERS)
            preview(name, kind, spec, {stage: weapon(name, kind, spec, stage) for stage in m.STAGES})


if __name__ == "__main__":
    main(sys.argv[1:])
