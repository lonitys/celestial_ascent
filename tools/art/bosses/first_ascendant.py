"""The First Ascendant: the knight of the Zenith, the ladder's last boss. A tall knight in pale gold plate with gilded
edges over dark steel mail: a crested great helm whose T-shaped visor burns white-gold under a tall gold crown, layered
pauldrons with standing neck guards, a breastplate whose four-pointed star burns at its heart, couters and poleyns with
fans, tassets in lames, pointed sabatons, a longsword two blocks from guard to point whose fuller burns with the visor,
a midnight tabard and a long midnight cape sown with burning stars and torn to ribbons at the hem. The blade and its
fuller hang from the sword as a bone of their own (``blade``), which in the Elements realm takes the element's colour
(FirstAscendant.boneTint); the hilt (grip, pommel, guard and its star, ricasso) stays on ``sword`` and stays gold.

His realm shows in the gem lit on his crown: four bezel sockets on the crown's band, one ``gem_<realm>_lit`` bone in
each, shown only in its realm's phase (FirstAscendant.toggledBones / boneShown, decision E4c); an empty socket stays
dark. His plates (``PLATES``) show in his four realms and shrink away in his break; his ascended form's parts
(``ASCENDED_PARTS``: the wings and the halo) grow in over it and show in stage 5 (B3b decision H): two tiers of feathers
on each wing, the primaries raised high in a V to the height of his crown, the secondaries nearly level behind them, and
a nimbus framing the crown; every clip that shows the wings keeps them out of his body (``wing_check``). The riposte's
glow (``RIPOSTE``, a sheath of white light over the blade) shows only in its window (final review M2), every visible
texel of it glow-masked (``validate``), so it burns full-bright. All of them and the gems cast no ambient occlusion, so
the texture is right whichever of them shows. One texture for every stage (decision E4c: gen_stages.py has no entry for
him).

**The rest pose** (``REST``, the bones' rest rotations; every clip keys on top of it): the sword arm hangs a little
forward and out with the forearm bent, the fist before his right hip; the sword (authored point down, its flats to the
front) is turned in the fist 55 degrees point back, then 68 degrees out, so the blade slopes down, out and back past his
right foot, its flats facing front and to his right, its point two units clear of the floor. The left arm hangs relaxed,
the forearm a little bent. Legs, body, torso, neck and head have no rest turn (the legs' IK and GeckoLib's head look
need none).

Writes geo/entity, animations/entity (first_ascendant_anims.py), textures/entity (+ _glowmask) under the mod's assets.
Run: python first_ascendant.py [--preview]
"""
import copy
import os
import sys

import numpy as np

import bosslib as tl
import bossfx as fx
import first_ascendant_mats as fm
import geo_preview as gp
from rig import sides

NAME = "first_ascendant"
HITBOX = (0.9, 3.0)
REALMS = fm.REALM_ORDER
GEMS = tuple(f"gem_{r}_lit" for r in REALMS)
PLATES = ("plate_chest", "plate_back", "right_pauldron", "left_pauldron", "right_tasset", "left_tasset")
# His ascended form's parts (B3b): shown in stage 5, grown in over his break (FirstAscendant.B3B_BONES).
ASCENDED_PARTS = ("b3b_wing_right", "b3b_wing_left", "b3b_halo")
# The riposte's tell (FirstAscendant.BLADE_GLOW): the blade's child, shown only while his riposte window is open.
RIPOSTE = ("blade_glow",)
TOGGLED = GEMS + PLATES + ASCENDED_PARTS + RIPOSTE
# The sword's blade and its burning fuller (FirstAscendant.BLADE): the bone the Elements realm tints.
BLADE_BONE = "blade"
# Every bone the Java side and the clips name (FirstAscendant.toggledBones, AscendantLookTests, first_ascendant_anims).
REQUIRED = ("root", "body", "torso", "neck", "head", "crown", "tabard", "cape", "cape_low", "sword", BLADE_BONE,
            "right_arm", "right_forearm", "right_hand", "left_arm", "left_forearm", "left_hand",
            "right_leg", "right_shin", "right_foot", "left_leg", "left_shin", "left_foot",
            *GEMS, *PLATES, *ASCENDED_PARTS, *RIPOSTE)
LEG_X = 2.6          # the legs' centres
ARM_X = 6.9          # the arms' centres in the bind pose
CAPE_Z = 4.5         # where the cape hangs from, behind the backplate
CAPE_TOTAL = 32.0    # the cape's length, shoulders to hem
GRIP = (-ARM_X, 17.7, -0.1)   # the sword's grip in the right fist (bind pose): the sword bone's pivot
BLADE = 32           # guard to point, model units (two blocks)
# The rest pose: each bone's rest rotation (Bedrock Euler degrees; the clips' keys are added to these).
REST = {
    "right_arm": [-6.0, 0.0, 10.0],
    "right_forearm": [-24.0, 0.0, 0.0],
    "sword": [55.0, 0.0, 68.0],
    "left_arm": [2.0, 0.0, -6.0],
    "left_forearm": [-12.0, 0.0, 0.0],
}


def build_model():
    m = tl.Model(NAME)
    # ------------------------------------------------------------------ hips and legs (they hang from "body": BodyLegs)
    body = m.bone("body", "root", (0, 21, 0))
    body.boxb(0, 17.5, 0, 9, 5, 6, "mail")                                    # mail skirt over the hips
    body.boxb(0, 21.5, 0, 10, 2, 7, "belt")                                   # sword belt
    body.box((0, 22.5, -3.65), (3, 3, 1), "buckle")                           # its buckle, the star on it
    for s, nm in sides():
        piv = (4.6 * s, 22.5, -0.2)
        ts = m.bone(f"{nm}_tasset", "body", piv)                              # tassets in three lames
        for k, (y, h, d, a) in enumerate(((20.4, 4, 6, 9), (17.6, 3, 6, 13), (15.3, 3, 5, 17))):
            ts.box((5.0 * s + 0.35 * k * s, y, -0.2 - 0.15 * k), (2, h, d), "lame", rot=[0, 0, -a * s], pivot=piv,
                   no_ao=True, lame=k)
        x = LEG_X * s
        leg = m.bone(f"{nm}_leg", "body", (x, 19, 0))
        leg.boxb(x, 10.5, 0, 4, 9, 4, "mail")                                 # thigh
        leg.box((x, 15.0, -0.6), (4, 7, 3), "cuisse", inflate=0.25)           # cuisse over its front
        shin = m.bone(f"{nm}_shin", f"{nm}_leg", (x, 10.5, 0))
        shin.boxb(x, 2, 0, 4, 9, 4, "greave", inflate=0.1)                   # greave, a ridge down its front
        shin.boxb(x, 2.2, 0, 4, 1, 4, "gold", inflate=0.25)                  # its gold band at the ankle
        shin.box((x, 10.6, -1.9), (4, 3, 2), "poleyn", inflate=0.22)         # poleyn (knee cop)
        shin.box((x + 2.45 * s, 10.5, -0.9), (1, 4, 3), "fan", rot=[0, 14 * s, 0])   # its fan, on the outside
        foot = m.bone(f"{nm}_foot", f"{nm}_shin", (x, 2, 0))
        foot.boxb(x, 0, -0.8, 4, 2, 6, "sabaton")                             # sabaton: the sole (its biggest box)
        foot.box((x, 2.0, -2.6), (4, 1, 3), "lame", inflate=0.15, lame=1)     # the lame over the instep
        foot.box((x, 0.6, -4.5), (2, 1, 2), "gold", rot=[0, 45, 0])          # its point
    tab = m.bone("tabard", "body", (0, 21.5, -3.2), rotation=[-6, 0, 0])
    tab.plane_from((0, 21.5, -3.2), 5, 15, "tabard", emblem_y=3.2)           # the tabard, to the shins
    # ------------------------------------------------------------------ torso, plates, cape
    torso = m.bone("torso", "body", (0, 23, 0))
    torso.boxb(0, 23, 0.2, 8, 4, 5, "mail")                                   # waist
    torso.boxb(0, 27, 0.2, 10, 8, 6, "mail")                                  # chest
    for s in (-1, 1):
        torso.box((4.3 * s, 34.0, CAPE_Z - 0.2), (2, 2, 1), "clasp")          # the cape's clasps
    pc = m.bone("plate_chest", "torso", (0, 31, -3))
    pc.box((0, 31.0, -3.3), (10, 8, 2), "breastplate", inflate=0.2, no_ao=True)   # breastplate, the star on it
    pc.box((0, 25.5, -2.9), (8, 3, 2), "plackart", inflate=0.15, no_ao=True)  # plackart over the waist
    pc.box((0, 31.2, -4.75), (2, 2, 1), "star_gem", rot=[0, 0, 45], no_ao=True)   # the star's burning heart
    pb = m.bone("plate_back", "torso", (0, 31, 3.4))
    pb.box((0, 31, 3.6), (10, 8, 1), "plate_lace", inflate=0.2, no_ao=True)    # backplate
    cape = m.bone("cape", "torso", (0, 34.5, CAPE_Z), rotation=[5, 0, 0])
    low = m.bone("cape_low", "cape", (0, 19.5, CAPE_Z), rotation=[-2, 0, 0])
    v_mid = 15.0 / CAPE_TOTAL
    cape.plane_from((0, 34.5, CAPE_Z), 12, 15, "cape", v0=0.0, v1=v_mid, total=CAPE_TOTAL, pid=0, emblem_at=8.5)
    low.plane_from((0, 19.5, CAPE_Z), 12, 17, "cape", v0=v_mid, v1=1.0, total=CAPE_TOTAL, pid=0, emblem_at=8.5,
                   rent=2.6)
    for s, nm in sides():                                                     # the side panels wrap round the shoulders
        a_up, a_low = (6.0 * s, 34.5, CAPE_Z), (6.0 * s, 19.5, CAPE_Z)
        st = (0.0 if s > 0 else 1.0, 0.0)
        cape.plane_from(a_up, 5, 15, "cape", rot=[0, 38 * s, 0], anchor_st=st, v0=0.0, v1=v_mid, total=CAPE_TOTAL,
                        pid=1 if s < 0 else 2, side=s)
        low.plane_from(a_low, 5, 17, "cape", rot=[0, 38 * s, 0], anchor_st=st, v0=v_mid, v1=1.0, total=CAPE_TOTAL,
                       pid=1 if s < 0 else 2, side=s)
    # ------------------------------------------------------------------ neck, helm, crown, gems
    neck = m.bone("neck", "torso", (0, 35, 0.2))
    neck.boxb(0, 34.0, 0.2, 9, 2, 7, "plate", inflate=0.1)                    # gorget, three lames
    neck.boxb(0, 35.5, 0.2, 7, 1, 6, "gold")
    neck.boxb(0, 36.2, 0.2, 6, 1, 5, "plate")
    head = m.bone("head", "neck", (0, 37, 0.2))
    head.boxb(0, 36.8, 0.2, 7, 8, 7, "helm")                                  # the great helm
    for s in (-1, 1):                                                         # the face: two plates meeting in a
        head.box((1.75 * s, 40.3, -3.6), (4, 7, 1), "visor", rot=[0, -14 * s, 0], pivot=(0, 40.3, -4.1),
                 inflate=0.12, slit=2.0, side=s)                              # ridge, the T visor burning along it
    head.box((0, 45.3, 0.4), (1, 3, 7), "crest", inflate=0.1)                 # the crest along the crown of the helm
    head.box((0, 41.0, 3.95), (1, 6, 1), "crest", inflate=0.1)                # and down its back
    for s in (-1, 1):
        head.box((3.85 * s, 39.4, -1.4), (1, 5, 4), "cheek", rot=[0, -10 * s, 0], side=s)   # cheek plates
    crown = m.bone("crown", "head", (0, 44, 0.2))
    crown.cube((-4.5, fm.CROWN_Y0, -4.3), (9, 3, 9), "crown_band")           # the band, hollow
    crown.cube((-4.5, fm.CROWN_Y0 + 2.5, -4.3), (9, 4, 9), "crown_fleurons", inflate=-0.06)   # its points, hollow
    crown.box((0, fm.CROWN_Y0 + 2.5 + fm.STAR_Y, -4.4), (2, 2, 1), "crown_star", rot=[0, 0, 45])   # the front one's star
    for x, z, tip in fm.BALLS:                                                # the other broad points' balls
        crown.box((x, fm.CROWN_Y0 + 2.56 + tip + 0.35, z), (1, 1, 1), "finial")
    # ------------------------------------------------------------------ arms and the sword
    for s, nm in sides():
        x = ARM_X * s
        arm = m.bone(f"{nm}_arm", "torso", (x, 33.5, 0.2), rotation=REST[f"{nm}_arm"])
        arm.boxb(x, 27, 0.2, 4, 7, 4, "mail")                                 # upper arm
        arm.box((x, 29.5, 0.2), (4, 3, 4), "lame", inflate=0.3, lame=1)       # rerebrace
        arm.box((x - 1.4 * s, 31.4, -2.5), (2, 2, 1), "clasp", rot=[0, 20 * s, 0])   # besagew before the armpit
        pd = m.bone(f"{nm}_pauldron", f"{nm}_arm", (x, 34.5, 0.2))
        # the pauldron casts no shadow: the arm and the gorget under it show once the break takes it
        pd.box((7.4 * s, 34.8, 0.2), (7, 3, 8), "pauldron", rot=[0, 0, 16 * s], lace=True, no_ao=True)
        pd.box((9.4 * s, 32.4, 0.2), (5, 2, 8), "pauldron", rot=[0, 0, 30 * s], no_ao=True)
        pd.box((10.3 * s, 30.4, 0.2), (3, 2, 7), "pauldron", rot=[0, 0, 44 * s], no_ao=True)
        pd.box((7.0 * s, 36.7, 0.2), (3, 1, 7), "gold", rot=[0, 0, 16 * s], no_ao=True)  # its raised comb
        pd.box((5.9 * s, 37.4, 0.2), (1, 3, 7), "haute", rot=[0, 0, 6 * s], side=s,
               no_ao=True)                                                    # the standing neck guard
        fore = m.bone(f"{nm}_forearm", f"{nm}_arm", (x, 27, 0.2), rotation=REST[f"{nm}_forearm"])
        fore.boxb(x, 20.5, 0.2, 4, 6, 4, "vambrace", inflate=0.15)            # vambrace
        fore.box((x, 26.4, 2.0), (3, 3, 2), "poleyn", inflate=0.12)           # couter (elbow cop)
        fore.box((x + 2.2 * s, 26.2, 1.2), (1, 3, 3), "fan", rot=[0, -14 * s, 0])   # its fan
        hand = m.bone(f"{nm}_hand", f"{nm}_forearm", (x, 20.5, 0.2), rotation=REST.get(f"{nm}_hand"))
        hand.boxb(x, 19.2, 0.2, 5, 2, 5, "gold_bands")                        # flared cuff
        hand.boxb(x, 16.2, -0.1, 4, 3, 4, "gauntlet")                         # fist
        hand.box((x, 18.3, -2.3), (4, 1, 1), "gold", inflate=0.05)            # its knuckle plate
    gx, gy, gz = GRIP
    sword = m.bone("sword", "right_hand", GRIP, rotation=REST["sword"])       # authored point down, flats front
    sword.box((gx, gy, gz), (1, 5, 1), "grip", inflate=0.08)                  # grip through the fist
    sword.box((gx, gy + 3.5, gz), (2, 2, 2), "pommel", rot=[0, 45, 0])        # pommel, faceted
    sword.box((gx, gy + 4.9, gz), (1, 1, 1), "gold")                          # its cap
    guard = gy - 3.0                                                          # the guard's lower face
    sword.box((gx, guard + 0.5, gz), (9, 1, 2), "crossguard")                 # crossguard
    for s in (-1, 1):
        sword.box((gx + 4.0 * s, guard - 0.5, gz), (1, 2, 2), "gold")         # its quillons, turned to the blade
    sword.box((gx, guard + 0.4, gz - 1.25), (2, 2, 1), "hilt_star", rot=[0, 0, 45])   # the star at its centre
    sword.box((gx, guard - 1.0, gz), (3, 2, 1), "blade", fuller=False)        # ricasso
    # The blade below the ricasso is a bone of its own (BLADE_BONE), the sword's child with no turn and the sword's pivot,
    # so it moves exactly as the sword in every pose: only it takes the element's colour (FirstAscendant.boneTint), and the
    # hilt stays gold. Made right after the sword, its cubes keep their place in the atlas's packing order.
    blade = m.bone(BLADE_BONE, "sword", GRIP)
    blade.box((gx, guard - 2.0 - 11.0, gz), (3, 22, 1), "blade")             # blade, its fuller burning
    blade.box((gx, guard - 24.0 - 4.0, gz), (3, 8, 1), "blade_tip")          # the point, tapering
    # ------------------------------------------------------------------ toggled parts: the gems, B3b's halo and wings, the riposte's glow
    for realm, x in zip(REALMS, fm.SOCKET_X):
        y = fm.CROWN_Y0 + fm.SOCKET_Y
        g = m.bone(f"gem_{realm}_lit", "crown", (x, y, -4.3))
        g.box((x, y, -4.45), (2, 2, 1), f"gem_{realm}", inflate=-0.18, no_ao=True)  # lit in its realm only
    # a nimbus framing the crown, behind the helm; its pivot its centre, so the renderer's spin stays in its plane
    halo = m.bone("b3b_halo", "head", (0, 47, 6.5))
    halo.plane((0, 47, 6.5), 22, 22, "halo", no_ao=True)
    for s, nm in sides():
        root = (2.2 * s, 32.5, CAPE_Z + 0.2)                                    # the shoulder blades: the clips turn about it
        st = 0.0 if s > 0 else 1.0
        w = m.bone(f"b3b_wing_{nm}", "torso", root)
        # the primaries: raised 45 degrees and swept back 24, their tips at the height of his crown
        w.plane_from(root, 21, 12, "wing", rot=tl.axis_angle([0, 1, 0], -24 * s) @ tl.axis_angle([0, 0, 1], 45 * s),
                     anchor_st=(st, 0.12), side=s, no_ao=True)
        # the secondaries: under them, nearly level and swept back further (behind the primaries everywhere)
        w.plane_from((2.6 * s, 30.5, CAPE_Z + 0.7), 18, 13, "wing",
                     rot=tl.axis_angle([0, 1, 0], -34 * s) @ tl.axis_angle([0, 0, 1], 8 * s),
                     anchor_st=(st, 0.05), side=s, no_ao=True)
    glow = m.bone(RIPOSTE[0], BLADE_BONE, GRIP)                               # the riposte's sheath of light
    glow.box((gx, guard - 2.0 - 11.0, gz), (3, 22, 1), "blade_glow", inflate=0.3, no_ao=True)
    glow.box((gx, guard - 24.0 - 4.0, gz), (3, 8, 1), "blade_glow_tip", inflate=0.3, no_ao=True)
    return m


def look(geo, realm=None, ascended=False):
    """The model as the game shows it (FirstAscendant.boneShown): in a realm phase only ``realm``'s gem lit (None: every
    socket dark) and his plates on; ``ascended``: stage 5 after the break, the plates gone, the wings and the halo
    grown, no gem. The riposte's glow hidden in both."""
    g = copy.deepcopy(geo)
    shown = set(ASCENDED_PARTS) if ascended else ({f"gem_{realm}_lit"} if realm else set()) | set(PLATES)
    for b in g["minecraft:geometry"][0]["bones"]:
        if b["name"] in TOGGLED and b["name"] not in shown:
            b.pop("cubes", None)
    return g


def validate(geo, anims):
    """The model's own checks (bosses/validate.py checks the clips against his timings and runs his played checks on the
    committed file), and what the export's played checks found (first_ascendant_anims.played_check, run on the file
    before it was written: his blade in every clip and every seam between clips as GeckoLib plays them, and his wings
    against his body, ``wing_check``)."""
    g = geo["minecraft:geometry"][0]
    names = {b["name"] for b in g["bones"]}
    missing = [b for b in REQUIRED if b not in names]
    assert not missing, f"missing bones {missing}"
    for b in g["bones"]:
        if b["name"] == "head":
            assert "rotation" not in b, "the head has no rest rotation (GeckoLib's look)"
    for an, a in anims["animations"].items():
        for b in a.get("bones", {}):
            assert b in names, (an, b)
    from PIL import Image
    paths = tl.asset_paths(NAME)
    for k in ("tex", "glow"):
        im = Image.open(paths[k])
        assert im.size == (g["description"]["texture_width"] * 2, g["description"]["texture_height"] * 2), (k, im.size)
    seen, unlit = glow_unlit(g, np.asarray(Image.open(paths["tex"]).convert("RGBA")),
                             np.asarray(Image.open(paths["glow"]).convert("RGBA")))
    assert seen > 0 and not unlit, (f"the riposte's glow ({RIPOSTE[0]}): {seen} visible texels, {len(unlit)} not glow-masked "
                                    f"(it would not burn full-bright): {unlit[:8]}")
    print(f"riposte glow: {seen} visible texels, every one glow-masked")
    import first_ascendant_anims
    played = first_ascendant_anims.PLAYED
    assert played, "the export ran no played check"
    for line in first_ascendant_anims.played_summary(played):
        print(line)
    print("validate ok:", len(names), "bones;", sorted(anims["animations"].keys()))


def glow_unlit(g, rgba, glow, bones=RIPOSTE):
    """The riposte's glow burns full-bright through the glow layer (BossRenderer's AutoGlowingGeoLayer draws every
    glow-masked texel lit), so every texel of its cubes that shows must be glow-masked. For each cube of ``bones`` in the
    geometry ``g``: its box-UV rect (``k`` (u .. u + 2d + 2w) by ``k`` (v .. v + d + h), the texture drawn at k times the
    atlas), every texel with base alpha > 0 counted as visible, unlit where the glowmask's alpha is 0. Returns (visible,
    [(bone, x, y) unlit])."""
    k = rgba.shape[0] // g["description"]["texture_height"]
    seen, unlit = 0, []
    for b in g["bones"]:
        if b["name"] not in bones:
            continue
        for c in b.get("cubes", []):
            w, h, d = (int(round(x)) for x in c["size"])
            u, v = c["uv"]
            rows, cols = slice(k * v, k * (v + d + h)), slice(k * u, k * (u + 2 * d + 2 * w))
            shows = rgba[rows, cols, 3] > 0
            dark = shows & (glow[rows, cols, 3] == 0)
            seen += int(shows.sum())
            unlit += [(b["name"], int(x) + k * u, int(y) + k * v) for y, x in zip(*np.nonzero(dark))]
    return seen, unlit


# His wings against his body (B3b). The blade's checks do not see them, so his anim script's played checks run this one
# too (first_ascendant_anims.played_check: in his build before the file is written, and in bosses/validate.py on the
# committed file), in every clip that can play with them shown (``winged``), as the file plays (geo_preview's sampling)
# at every WING_STEP clip ticks, both wings, at every opaque feather texel (its centre, corners and edge midpoints), in
# the torso's frame:
# - refused: a feather more than WING_TOL (rounding) inside his head (helm and crown), arms (each arm, forearm and fist),
#   legs (thighs, shins and feet) or tabard (a plane, counted WING_SHEET thick), or inside his trunk (hips, torso, the
#   cape's clasps, gorget) in front of the back of his mail (BACK_Z); behind it, under the cape and unseen, up to
#   WING_BACK_TOL. The plates are gone in stage 5 (``look``);
# - refused: a wing reaching across his centre line in front of the back of his mail: the wings may cross each other
#   behind his back, nowhere else;
# - reported, not refused: feathers in front of the cape's middle panels (between the cape and his back: its keys
#   swing it back past the feathers near the shoulder blades), and feathers through the halo's ring (within WING_HALO
#   of its plane, on its opaque texels; the renderer spins it in that plane).
# GeckoLib's blends between clips are not sampled here. They lerp his trunk, arms and head as well as the wings, so a
# mid-blend pose is not one the check has seen; measured outside the build on every seam that leaves or enters a winged
# clip without a pop (each source frame a tick apart, at a quarter, half and three quarters of the blend: 6120 poses),
# the worst is 0.013 behind his back (Wing Gale cut into the stagger or the death).
WING_PARTS = {"head": ("head", "crown"),
              "arms": ("right_arm", "right_forearm", "right_hand", "left_arm", "left_forearm", "left_hand"),
              "legs": ("right_leg", "right_shin", "right_foot", "left_leg", "left_shin", "left_foot"),
              "tabard": ("tabard",), "trunk": ("body", "torso", "neck")}
WING_TOL = 0.1
WING_BACK_TOL = 0.3
BACK_Z = 3.2             # the back of his mail (the torso's chest box), in the torso's frame
WING_SHEET = 0.5
WING_HALO = 0.25
WING_CAPE_NOTE = 0.5     # a clip's cape is reported where its feathers come this far in front of it
WING_STEP = 0.5


def winged(name):
    """Whether clip ``name`` can play with his wings shown: his stage-5 loops, his break (they grow in over it), the death
    and the stagger (both his ascended form's too), and every attack clip that runs in stage 5 (its timings' stages)."""
    import first_ascendant_anims as an
    if name in an.AIRBORNE_LOOPS or name in ("phase5", "death", "stagger"):
        return True
    a = an.TIMINGS.attack_for_clip(name)
    return a is not None and 4 in an.realms_of(a)


def feathers(g, rgba, bone, patch=6):
    """A wing bone's feathers in its bind space: every opaque texel of its planes' faces (the texture drawn at ``rgba``'s
    size, k texels a unit), at its centre, its corners and its edges' midpoints, each point once; sorted into patches of
    ``patch`` texels square, which the checks cull by their bounds. Returns (points (n, 3), the patches' starts and the
    end)."""
    k = rgba.shape[0] // g["th"]
    pts, keys = [], []
    for f, c in enumerate(next(b for b in g["bones"] if b["name"] == bone).get("cubes", [])):
        for _, pw, _, (u, v, w, h), _ in gp.cube_faces(c, gp.cube_matrix(np.eye(4), c)):
            nx, ny = int(round(abs(w) * k)), int(round(abs(h) * k))
            if nx < 1 or ny < 1:
                continue
            i, j = np.meshgrid(np.arange(nx), np.arange(ny))
            tx = np.clip(np.floor(u * k + (i + 0.5) * np.sign(w)).astype(int), 0, rgba.shape[1] - 1)
            ty = np.clip(np.floor(v * k + (j + 0.5) * np.sign(h)).astype(int), 0, rgba.shape[0] - 1)
            i, j = i[rgba[ty, tx, 3] > 0], j[rgba[ty, tx, 3] > 0]
            half = np.unique(np.concatenate([np.c_[2 * i + a, 2 * j + b] for a in range(3) for b in range(3)]), axis=0)
            s, t = half[:, 0] / (2.0 * nx), half[:, 1] / (2.0 * ny)
            pts.append(((1 - s) * (1 - t))[:, None] * pw[0] + (s * (1 - t))[:, None] * pw[1] + (s * t)[:, None] * pw[2]
                       + ((1 - s) * t)[:, None] * pw[3])
            keys.append((f * 1000 + np.minimum(half[:, 0] // (2 * patch), 31) * 32 + np.minimum(half[:, 1] // (2 * patch), 31)))
    P, key = np.vstack(pts), np.concatenate(keys)
    order = np.argsort(key, kind="stable")
    starts = np.flatnonzero(np.r_[True, np.diff(key[order]) != 0])
    return P[order], np.r_[starts, len(P)]


def _boxes(g, names, sheet=0.0):
    """The cubes of bones ``names`` as (bone, cube, lo, hi) in the cube's frame (inflate included; a plane's missing
    thickness ``sheet``, centred on it)."""
    out = []
    for b in g["bones"]:
        if b["name"] in names:
            for c in b.get("cubes", []):
                inf = float(c.get("inflate", 0.0))
                size = np.asarray(c["size"], float)
                pad = np.where(size == 0, sheet / 2, 0.0) + inf
                lo = np.asarray(c["origin"], float) - pad
                out.append((b["name"], c, lo, lo + size + 2 * pad))
    return out


def _local(m, P):
    """Points P (model space) in the frame of the matrix m."""
    inv = np.linalg.inv(m)
    return P @ inv[:3, :3].T + inv[:3, 3]


def _inside(mats, boxes, P, patches):
    """Per point of P (model space, sorted into ``patches``), how deep it lies inside the deepest of ``boxes`` (0
    outside): each box against the points of the patches whose bounds meet its own."""
    plo = np.minimum.reduceat(P, patches[:-1])
    phi = np.maximum.reduceat(P, patches[:-1])
    deep = np.zeros(len(P))
    for bn, c, lo, hi in boxes:
        m = gp.cube_matrix(mats[bn], c)
        corners = np.array([[x, y, z] for x in (lo[0], hi[0]) for y in (lo[1], hi[1]) for z in (lo[2], hi[2])])
        w = corners @ m[:3, :3].T + m[:3, 3]
        meet = np.flatnonzero(((plo <= w.max(0)) & (phi >= w.min(0))).all(1))
        if not len(meet):
            continue
        idx = np.concatenate([np.arange(patches[i], patches[i + 1]) for i in meet])
        q = _local(m, P[idx])
        deep[idx] = np.maximum(deep[idx], np.minimum(q - lo, hi - q).min(1))
    return deep


def wing_pose(g, parts, wings, pose):
    """One pose: per wing (``wings``: [(side, bone, (its feathers, their patches))]), the deepest feather in each of
    WING_PARTS' groups (the trunk's split at BACK_Z: "trunk" in front of it, "back" behind), the torso-frame z nearest
    his front at which it reaches across his centre line (None: it does not), how far its feathers come in front of the
    cape's middle panels, and whether any lies on the halo's ring."""
    mats = gp.bone_matrices(g, pose)
    out = {}
    for side, bone, (L, patches) in wings:
        m = mats[bone]
        P = L @ m[:3, :3].T + m[:3, 3]
        Q = _local(mats["torso"], P)
        r = {}
        for grp, boxes in parts["body"].items():
            d = _inside(mats, boxes, P, patches)
            if grp == "trunk":
                front = Q[:, 2] < BACK_Z
                r["trunk"], r["back"] = float(d[front].max(initial=0.0)), float(d[~front].max(initial=0.0))
            else:
                r[grp] = float(d.max())
        across = (Q[:, 0] > 0) if side == "right" else (Q[:, 0] < 0)
        r["cross"] = float(Q[across, 2].min()) if across.any() else None
        r["cape"] = 0.0
        for bn, c, lo, hi in parts["cape"]:
            q = _local(gp.cube_matrix(mats[bn], c), P)
            ahead = lo[2] - q[:, 2]             # in front of the panel: toward his back (its -z side)
            over = (q[:, 0] > lo[0]) & (q[:, 0] < hi[0]) & (q[:, 1] > lo[1]) & (q[:, 1] < hi[1]) & (ahead > 0) & (ahead < 8)
            r["cape"] = max(r["cape"], float(ahead[over].max(initial=0.0)))
        (bn, c, lo, hi), (u, v, w, h), k, rgba = parts["halo"]
        q = _local(gp.cube_matrix(mats[bn], c), P)
        on = (np.abs(q[:, 2] - lo[2]) < WING_HALO) & (q[:, 0] > lo[0]) & (q[:, 0] < hi[0]) & (q[:, 1] > lo[1]) & (q[:, 1] < hi[1])
        tx = np.floor((u + (q[on, 0] - lo[0]) / (hi[0] - lo[0]) * w) * k).astype(int)
        ty = np.floor((v + (hi[1] - q[on, 1]) / (hi[1] - lo[1]) * h) * k).astype(int)
        r["halo"] = bool((rgba[np.clip(ty, 0, rgba.shape[0] - 1), np.clip(tx, 0, rgba.shape[1] - 1), 3] > 0).any())
        out[side] = r
    return out


def wing_check(geo, anims, rgba):
    """His wings against his body in every clip that shows them (``winged``), every WING_STEP clip ticks, both wings, as
    the file ``anims`` plays: refuses a feather more than WING_TOL inside his head, arms, legs or tabard or inside his
    trunk in front of the back of his mail (BACK_Z), more than WING_BACK_TOL inside it behind, and a wing across his
    centre line in front of his back. Returns the report's lines: the worst of each, and what is reported (the clips
    whose feathers come WING_CAPE_NOTE or more in front of the cape, those whose feathers pass the halo's ring)."""
    g = gp.load_geo(look(geo, ascended=True))
    halo = _boxes(g, ("b3b_halo",))[0]
    parts = {"body": {grp: _boxes(g, bs, WING_SHEET if grp == "tabard" else 0.0) for grp, bs in WING_PARTS.items()},
             "cape": [b for b in _boxes(g, ("cape", "cape_low"))
                      if not any(b[1].get("rotation") or (0,))],   # the middle panels (the side ones turned round him)
             "halo": (halo, gp.face_uv_rects(halo[1])["north"], rgba.shape[0] // g["th"], rgba)}
    wings = [(nm, f"b3b_wing_{nm}", feathers(g, rgba, f"b3b_wing_{nm}")) for _, nm in sides()]
    names = sorted(n for n in anims if winged(n))
    limits = dict({grp: WING_TOL for grp in WING_PARTS}, back=WING_BACK_TOL)
    where = dict({grp: f"his {grp}" for grp in WING_PARTS}, trunk="his trunk in front of his back",
                 back="his trunk behind his back")
    bad, worst, cross, capes, rings = {}, {grp: (0.0, "none") for grp in limits}, (None, None), [], []

    def refuse(key, value, tick, worse):
        """Keeps each failure (clip, side, what) once: its first and last clip tick and its worst value."""
        first, _, v, at = bad.get(key, (tick, tick, value, tick))
        bad[key] = (first, tick, value, tick) if worse(value, v) else (first, tick, v, at)
    for name in names:
        a = anims[name]
        ticks = np.arange(0.0, float(a["animation_length"]) * 20 + 1e-9, WING_STEP)
        cape, ring = 0.0, 0
        for tick in ticks:
            pose = wing_pose(g, parts, wings, gp.sample_anim(a, tick / 20.0))
            ring += any(r["halo"] for r in pose.values())
            for side, r in pose.items():
                at = f"{name} {side}, clip tick {tick:g}"
                for grp, lim in limits.items():
                    if r[grp] > lim:
                        refuse((name, side, f"a feather {{v:.3f}} inside {where[grp]}"), r[grp], tick, lambda x, y: x > y)
                    if r[grp] > worst[grp][0]:
                        worst[grp] = (r[grp], at)
                if r["cross"] is not None:
                    if r["cross"] < BACK_Z:
                        refuse((name, side, "across his centre line in front of his back (torso-frame z {v:.2f})"),
                               r["cross"], tick, lambda x, y: x < y)
                    if cross[0] is None or r["cross"] < cross[0]:
                        cross = (r["cross"], at)
                cape = max(cape, r["cape"])
        if cape >= WING_CAPE_NOTE:
            capes.append(f"{name} {cape:.2f}")
        if ring:
            rings.append(f"{name} {ring} of {len(ticks)}")
    assert not bad, (f"his wings go into his body (at most {WING_TOL} inside his head, arms, legs, tabard or trunk in "
                     f"front of his back, {WING_BACK_TOL} inside his trunk behind it, across his centre line only behind "
                     f"his back): " + "; ".join(
                         f"{n} {side}: {what.format(v=v)} (clip ticks {t0:g} to {t1:g}, the worst at {at:g})"
                         for (n, side, what), (t0, t1, v, at) in bad.items()))
    return [f"wings: {len(names)} clips that show them, every {WING_STEP:g} tick, both wings, every feather texel: "
            + "; ".join(f"{where[grp]} {v:.2f} ({at})" for grp, (v, at) in worst.items())
            + "; across his centre line only behind his back ("
            + (f"torso-frame z >= {cross[0]:.2f}, {cross[1]})" if cross[0] is not None else "never)"),
            "wings in front of his cape, reported (its keys swing it back past the feathers): " + (", ".join(capes) or "none"),
            "wings through the halo's ring, reported (half ticks): " + (", ".join(rings) or "none")]


# Shadow Echo's open left hand rises before his face and is drawn down to his chest past his helm, which the blade's
# checks do not see: the hand and its forearm (HAND) keep HAND_CLEAR clear of his head and crown (HELM) all the way.
HAND_CLIP = "attack.shadow_echo"
HAND = ("left_hand", "left_forearm")
HELM = ("head", "crown")
HAND_CLEAR = 0.5


def _obbs(mats, boxes):
    """``_boxes``' cubes posed by the bone matrices ``mats``, as oriented boxes in model space (animkit.played's layout):
    centres (k, 3), unit axes as columns (k, 3, 3), half sizes (k, 3)."""
    C, A, H = [], [], []
    for bn, c, lo, hi in boxes:
        m = gp.cube_matrix(mats[bn], c)
        L = m[:3, :3]
        n = np.linalg.norm(L, axis=0)
        C.append(L @ ((lo + hi) / 2) + m[:3, 3])
        A.append(L / n)
        H.append((hi - lo) / 2 * n)
    return np.array(C), np.array(A), np.array(H)


def hand_check(geo, anims):
    """Shadow Echo's left hand against his helm in the file ``anims`` (HAND_CLIP), posed as ``wing_check`` poses the
    model, every WING_STEP clip tick: each cube of the hand and its forearm against each of the head's and the crown's,
    their gap along the axis that parts them most (the separating axis test, animkit.played.sat: never more than their
    true distance) at least HAND_CLEAR. Refuses a hand that comes nearer; returns the report's line (none for a file
    without the clip)."""
    from animkit import played as pl
    if HAND_CLIP not in anims:
        return []
    g = gp.load_geo(look(geo, ascended=True))
    hand, helm = _boxes(g, HAND), _boxes(g, HELM)
    i, j = (k.ravel() for k in np.meshgrid(np.arange(len(hand)), np.arange(len(helm)), indexing="ij"))
    a = anims[HAND_CLIP]
    gap, at = np.inf, 0.0
    for tick in np.arange(0.0, float(a["animation_length"]) * 20 + 1e-9, WING_STEP):
        mats = gp.bone_matrices(g, gp.sample_anim(a, tick / 20.0))
        (ca, aa, ha), (cb, ab, hb) = _obbs(mats, hand), _obbs(mats, helm)
        d = -float(pl.sat(ca[i], aa[i], ha[i], cb[j], ab[j], hb[j]).max())
        if d < gap:
            gap, at = d, float(tick)
    near = f"goes {-gap:.2f} into his helm" if gap < 0 else f"comes within {gap:.2f} of his helm"
    assert gap >= HAND_CLEAR, f"{HAND_CLIP}: his left hand {near} (clip tick {at:g}; at least {HAND_CLEAR} clear)"
    return [f"{HAND_CLIP}: his left hand clears his helm by at least {gap:.2f} (clip tick {at:g}; at least {HAND_CLEAR})"]


def preview_sheet(geo, rgba, glow, pose, views, title, path, hitbox=None, cols=3, px_height=430):
    """bossfx.preview_rest's and preview_pose's sheets, framed round the whole model (his blade reaches far past his
    right side, past their frame round the middle)."""
    from PIL import Image, ImageDraw
    g = gp.load_geo(geo)
    lo, hi = gp.model_extent(g, pose)
    lo = np.minimum(lo, [-HITBOX[0] * 8, 0, -HITBOX[0] * 8])
    hi = np.maximum(hi, [HITBOX[0] * 8, HITBOX[1] * 16, HITBOX[0] * 8])
    reach = max(abs(lo[0]), abs(hi[0]), abs(lo[2]), abs(hi[2]))
    fh, fw = (hi[1] - lo[1]) + 16, 2 * reach * 0.95 + 16
    scale = px_height / fh
    W, H = int(fw * scale), int(fh * scale)
    tiles = []
    for vn, yaw, pitch in views:
        im = gp.render(g, rgba, glow, pose, yaw=yaw, pitch=pitch, scale=scale, size=(W, H),
                       center=(0, (hi[1] + lo[1]) / 2), hitbox=hitbox)
        ImageDraw.Draw(im).text((6, 4), f"{NAME} {vn}", fill=(230, 230, 240))
        tiles.append(im)
    top = 16 if title else 0
    rows = (len(tiles) + cols - 1) // cols
    sheet = Image.new("RGB", (W * min(cols, len(tiles)), H * rows + top), (20, 20, 24))
    for k, im in enumerate(tiles):
        sheet.paste(im, ((k % cols) * W, (k // cols) * H + top))
    if title:
        ImageDraw.Draw(sheet).text((6, 2), title, fill=(255, 255, 255))
    sheet.save(path)
    return path


def main():
    import first_ascendant_anims
    m = build_model()
    geo, rgba, glow, anims = tl.build(NAME, m, fm.SHADERS, first_ascendant_anims.clips(), visible=(5, 4, 1.5))
    validate(geo, anims)
    if "--preview" in sys.argv:
        shown = look(geo, "elements")     # as in his first realm
        print(preview_sheet(shown, rgba, glow, None, fx.REST_VIEWS, None,
                            os.path.join(tl.PREVIEW, f"{NAME}_rest.png"), HITBOX))
        idle = gp.sample_anim(anims["animations"]["idle"], 0.0)
        print(preview_sheet(shown, rgba, glow, idle, [("front", 0, -6), ("3/4", 35, -12), ("3/4 left", -40, -8)],
                            f"{NAME} idle @ 0.00s", os.path.join(tl.PREVIEW, f"{NAME}_pose_idle.png")))
        asc = look(geo, ascended=True)    # stage 5: the plates gone, the wings and the halo grown
        hover = gp.sample_anim(anims["animations"]["idle_p5"], 0.0)
        print(preview_sheet(asc, rgba, glow, hover, fx.REST_VIEWS, f"{NAME} ascended, idle_p5 @ 0.00s (unscaled)",
                            os.path.join(tl.PREVIEW, f"{NAME}_ascended.png")))
        fly = gp.sample_anim(anims["animations"]["walk_p5"], 0.4)
        print(preview_sheet(asc, rgba, glow, fly, [("front", 0, -6), ("3/4", 35, -12), ("side", 90, -4)],
                            f"{NAME} walk_p5 (flight) @ 0.40s", os.path.join(tl.PREVIEW, f"{NAME}_pose_fly.png")))


if __name__ == "__main__":
    main()
