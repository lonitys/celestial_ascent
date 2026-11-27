"""A boss family's own modules, handed to the shared toolkit: tools/art/titans (titanlib, its geo_preview and
stage_preview) or tools/art/bosses (bosslib and its own). The two families' geometry maths are the same; their renderers
differ (the bosses' supersampled, with bloom), so a sheet looks like the family's other previews.

An anim script builds its family from what it imports itself (``Family.of(gp, sp, lib)``). A command line tool finds a
model's family by where its script is (``find``) and imports that family's modules (``load``). Both families have modules
named geo_preview and stage_preview, imported by those plain names (``import geo_preview as gp``), so ``load`` first makes
the family the active one (``activate``): its folder first on the path, the other family's modules moved out of the plain
names (kept under ``animkit_family_<family>_<module>``) and its own put back. Any number of families, in any order, in
one process: each module keeps the modules it imported, and an anim script imported after ``load`` gets its own family's.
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


def _family_of(module):
    """The family whose folder holds a module's file, or None."""
    f = getattr(module, "__file__", None)
    if not f:
        return None
    d = os.path.dirname(os.path.abspath(f))
    for fam in FAMILIES:
        if d == os.path.join(ART, fam):
            return fam
    return None


_STASHED = {}  # family -> {plain module name: module}, while another family is active


def activate(fam):
    """Makes a family the one plain imports find: its folder first on the path (the other's off it), the other family's
    modules out of their plain names (stashed under animkit_family_<family>_<name>), its own stashed ones back."""
    for name, module in list(sys.modules.items()):
        owner = _family_of(module)
        if owner is not None and owner != fam and "." not in name:
            _STASHED.setdefault(owner, {})[name] = module
            del sys.modules[name]
            sys.modules[f"animkit_family_{owner}_{name}"] = module
    for other in FAMILIES:
        d = os.path.join(ART, other)
        while d in sys.path:
            sys.path.remove(d)
    sys.path.insert(0, os.path.join(ART, fam))
    for name, module in _STASHED.pop(fam, {}).items():
        sys.modules[name] = module


def load(fam):
    """Activates a family (``activate``), imports its modules and returns its Family."""
    activate(fam)
    gp = importlib.import_module("geo_preview")
    sp = importlib.import_module("stage_preview")
    lib = importlib.import_module("titanlib" if fam == "titans" else "bosslib")
    return Family.of(gp, sp, lib)
