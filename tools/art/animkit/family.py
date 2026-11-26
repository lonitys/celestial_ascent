"""A boss family's own modules, handed to the shared toolkit: tools/art/titans (titanlib, its geo_preview and
stage_preview) or tools/art/bosses (bosslib and its own). The two families' geometry maths are the same; their renderers
differ (the bosses' supersampled, with bloom), so a sheet looks like the family's other previews.

An anim script builds its family from what it imports itself (``Family.of(gp, sp, lib)``). A command line tool finds a
model's family by where its script is (``find``) and imports that family's modules (``load``): one family per process,
since both have modules named geo_preview and stage_preview.
"""
import importlib
import os
import sys

ART = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FAMILIES = ("titans", "bosses")


class Family:
    """gp: geo_preview (geometry, sampling, rendering); stage_geo(geo, stage): the model with that stage's parts;
    asset_paths(name): {geo, anim, tex, glow}; preview: the family's preview folder."""

    def __init__(self, name, gp, stage_geo, asset_paths, preview):
        self.name, self.gp, self.stage_geo, self.asset_paths, self.preview = name, gp, stage_geo, asset_paths, preview

    @classmethod
    def of(cls, gp, sp, lib):
        """From a family's geo_preview, stage_preview and lib (titanlib / bosslib) modules."""
        return cls(os.path.basename(os.path.dirname(os.path.abspath(lib.__file__))), gp, sp.stage_geo, lib.asset_paths,
                   lib.PREVIEW)


def find(model):
    """The family (folder name) whose folder has the model's script (``<model>.py`` or ``<model>_anims.py``)."""
    for fam in FAMILIES:
        d = os.path.join(ART, fam)
        if os.path.isfile(os.path.join(d, model + ".py")) or os.path.isfile(os.path.join(d, model + "_anims.py")):
            return fam
    raise SystemExit(f"no boss family has a script for {model} (looked in {', '.join(FAMILIES)})")


def load(fam):
    """Imports a family's modules (its folder first on the path) and returns its Family."""
    d = os.path.join(ART, fam)
    if d not in sys.path:
        sys.path.insert(0, d)
    gp = importlib.import_module("geo_preview")
    sp = importlib.import_module("stage_preview")
    lib = importlib.import_module("titanlib" if fam == "titans" else "bosslib")
    return Family.of(gp, sp, lib)
