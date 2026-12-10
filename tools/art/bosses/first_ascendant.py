"""The First Ascendant: the knight of the Zenith, the ladder's last boss. A tall knight in pale gold plate with gilded
edges over dark steel mail: layered pauldrons, a breastplate embossed with his four-pointed star, a closed great helm
whose eye slit burns pale gold under a hollow gold crown, a broad silver longsword whose fuller burns with it, a
midnight tabard and a long midnight cape sown with stars and torn to ribbons at the hem.

His realm shows in the gem lit on his crown: four bezel sockets on the crown's front, one ``gem_<realm>_lit`` bone in
each, shown only in its realm's phase (FirstAscendant.toggledBones / boneShown, decision E4c); an empty socket stays
dark. The plates B3b breaks off (``PLATES``) are part of him now, and the wings and the halo B3b grows (``HIDDEN``) are
built and always hidden in B3a (decision E11); they and the gems cast no ambient occlusion, so the texture is right
whichever of them shows. One texture for every stage (decision E4c: gen_stages.py has no entry for him).

Writes geo/entity, animations/entity (first_ascendant_anims.py), textures/entity (+ _glowmask) under the mod's assets.
Run: python first_ascendant.py [--preview]
"""
import copy
import sys

import bosslib as tl
import bossfx as fx
import first_ascendant_mats as fm
from rig import sides

NAME = "first_ascendant"
HITBOX = (0.9, 3.0)
REALMS = fm.REALM_ORDER
GEMS = tuple(f"gem_{r}_lit" for r in REALMS)
PLATES = ("plate_chest", "plate_back", "right_pauldron", "left_pauldron", "right_tasset", "left_tasset")
HIDDEN = ("b3b_wing_right", "b3b_wing_left", "b3b_halo")
TOGGLED = GEMS + HIDDEN
# Every bone the Java side and the clips name (FirstAscendant.toggledBones, AscendantLookTests, first_ascendant_anims).
REQUIRED = ("root", "body", "torso", "neck", "head", "crown", "tabard", "cape", "cape_low", "sword",
            "right_arm", "right_forearm", "right_hand", "left_arm", "left_forearm", "left_hand",
            "right_leg", "right_shin", "right_foot", "left_leg", "left_shin", "left_foot") + GEMS + PLATES + HIDDEN
LEG_X = 2.6          # the legs' centres
ARM_X = 6.9          # the arms' centres (bind pose; the arms hang a little outward by their rest turn)
CAPE_Z = 4.5         # where the cape hangs from, behind the backplate
CAPE_TOTAL = 32.0    # the cape's length, shoulders to hem


def build_model():
    m = tl.Model(NAME)
    # ------------------------------------------------------------------ hips and legs (they hang from "body": BodyLegs)
    body = m.bone("body", "root", (0, 21, 0))
    body.boxb(0, 17.5, 0, 9, 5, 6, "mail")                                    # mail skirt over the hips
    body.boxb(0, 21.5, 0, 10, 2, 7, "belt")                                   # sword belt
    body.box((0, 22.5, -3.65), (3, 2, 1), "buckle")                           # its buckle, the star on it
    for s, nm in sides():
        ts = m.bone(f"{nm}_tasset", "body", (4.6 * s, 22, -0.2))
        ts.box((5.0 * s, 19.6, -0.2), (2, 5, 6), "plate", rot=[0, 0, -10 * s], pivot=(4.6 * s, 22, -0.2), no_ao=True)
        ts.box((5.4 * s, 16.3, -0.2), (2, 3, 5), "plate", rot=[0, 0, -14 * s], pivot=(4.6 * s, 22, -0.2), no_ao=True)
        x = LEG_X * s
        leg = m.bone(f"{nm}_leg", "body", (x, 19, 0))
        leg.boxb(x, 10.5, 0, 4, 9, 4, "mail")                                 # thigh
        leg.box((x, 15.0, -0.6), (4, 7, 3), "plate", inflate=0.25)            # cuisse over its front
        shin = m.bone(f"{nm}_shin", f"{nm}_leg", (x, 10.5, 0))
        shin.boxb(x, 2, 0, 4, 9, 4, "plate", inflate=0.1)                    # greave
        shin.box((x, 10.6, -1.9), (4, 3, 2), "plate", inflate=0.2)           # poleyn (knee cop)
        shin.box((x + 2.3 * s, 10.6, -0.9), (1, 3, 3), "gold")               # its fan, on the outside
        foot = m.bone(f"{nm}_foot", f"{nm}_shin", (x, 2, 0))
        foot.boxb(x, 0, -0.8, 4, 2, 6, "plate")                               # sabaton: the sole (its biggest box)
        foot.box((x, 0.5, -4.2), (2, 1, 2), "gold", rot=[0, 45, 0])          # pointed toe cap
    tab = m.bone("tabard", "body", (0, 21.5, -3.2), rotation=[-6, 0, 0])
    tab.plane_from((0, 21.5, -3.2), 5, 15, "tabard", emblem_y=3.2)           # the tabard, to the shins
    # ------------------------------------------------------------------ torso, plates, cape
    torso = m.bone("torso", "body", (0, 23, 0))
    torso.boxb(0, 23, 0.2, 8, 4, 5, "mail")                                   # waist
    torso.boxb(0, 27, 0.2, 10, 8, 6, "mail")                                  # chest
    for s in (-1, 1):
        torso.box((4.3 * s, 34.0, CAPE_Z - 0.2), (2, 2, 1), "gold")           # the cape's clasps
    pc = m.bone("plate_chest", "torso", (0, 31, -3))
    pc.box((0, 32.0, -3.3), (10, 6, 2), "breastplate", inflate=0.2, emblem_y=-0.2, emblem_r=2.2, no_ao=True)
    pc.box((0, 27.5, -3.0), (8, 3, 2), "plate", inflate=0.15, no_ao=True)     # its lower plate, narrower
    pc.box((0, 25.0, -2.7), (6, 2, 1), "plate", inflate=0.1, no_ao=True)      # plackart over the waist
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
        cape.plane_from(a_up, 4, 15, "cape", rot=[0, 30 * s, 0], anchor_st=st, v0=0.0, v1=v_mid, total=CAPE_TOTAL,
                        pid=1 if s < 0 else 2, side=s)
        low.plane_from(a_low, 4, 17, "cape", rot=[0, 30 * s, 0], anchor_st=st, v0=v_mid, v1=1.0, total=CAPE_TOTAL,
                       pid=1 if s < 0 else 2, side=s)
    # ------------------------------------------------------------------ neck, helm, crown, gems
    neck = m.bone("neck", "torso", (0, 35, 0.2))
    neck.boxb(0, 34.5, 0.2, 8, 2, 6, "plate", inflate=0.1)                    # gorget
    neck.boxb(0, 36.0, 0.2, 6, 1, 5, "gold")                                  # its top lame
    head = m.bone("head", "neck", (0, 37, 0.2))
    head.boxb(0, 36.8, 0.2, 7, 8, 7, "helm")                                  # the great helm
    head.box((0, 40.3, -3.6), (7, 5, 1), "visor", inflate=0.12, slit=1.2)     # its face plate, the eye slit burning
    crown = m.bone("crown", "head", (0, 44, 0.2))
    crown.cube((-4.0, 43.4, -3.8), (8, 6, 8), "crown")                        # hollow, cut into points
    # ------------------------------------------------------------------ arms and the sword
    for s, nm in sides():
        x = ARM_X * s
        arm = m.bone(f"{nm}_arm", "torso", (x, 33.5, 0.2), rotation=[0, 0, -6 * s])
        arm.boxb(x, 27, 0.2, 4, 7, 4, "mail")                                 # upper arm
        pd = m.bone(f"{nm}_pauldron", f"{nm}_arm", (x, 34.5, 0.2))
        pd.box((7.2 * s, 34.6, 0.2), (6, 3, 7), "pauldron", rot=[0, 0, 16 * s], lace=True)
        pd.box((9.0 * s, 32.4, 0.2), (4, 2, 7), "pauldron", rot=[0, 0, 30 * s])
        pd.box((9.9 * s, 30.5, 0.2), (3, 2, 6), "pauldron", rot=[0, 0, 44 * s])
        pd.box((6.8 * s, 36.3, 0.2), (3, 1, 6), "gold", rot=[0, 0, 16 * s])  # its raised comb
        fore = m.bone(f"{nm}_forearm", f"{nm}_arm", (x, 27, 0.2), rotation=[-6, 0, 0])
        fore.boxb(x, 20.5, 0.2, 4, 6, 4, "plate", inflate=0.15)               # vambrace
        fore.box((x, 26.6, 1.9), (3, 3, 2), "plate", inflate=0.1)             # couter (elbow cop)
        hand = m.bone(f"{nm}_hand", f"{nm}_forearm", (x, 20.5, 0.2))
        hand.boxb(x, 19.2, 0.2, 5, 2, 5, "gold_bands")                        # flared cuff
        hand.boxb(x, 16.2, -0.1, 4, 3, 4, "gauntlet")                         # fist
    gx, gz = -ARM_X, -0.1
    sword = m.bone("sword", "right_hand", (gx, 17.7, gz))                     # point down at his side, flats front
    sword.box((gx, 18.2, gz), (1, 4, 1), "grip", inflate=0.05)                # grip through the fist
    sword.box((gx, 15.7, gz), (7, 1, 2), "gold")                              # crossguard, under the fist
    for s in (-1, 1):
        sword.box((gx + 3.0 * s, 16.7, gz), (1, 1, 2), "gold")                # its upturned ends
    sword.box((gx, 14.7, gz), (3, 1, 1), "blade", fuller=False)               # ricasso
    sword.box((gx, 8.7, gz), (3, 11, 1), "blade")                             # blade, its fuller burning
    sword.box((gx, 2.2, gz), (2, 2, 1), "blade", fuller=False)                # its taper
    sword.box((gx, 0.7, gz), (1, 1, 1), "blade", fuller=False)                # its point
    # ------------------------------------------------------------------ toggled parts: the gems, B3b's halo and wings
    for realm, x in zip(REALMS, fm.SOCKET_X):
        y = 43.4 + fm.SOCKET_Y
        g = m.bone(f"gem_{realm}_lit", "crown", (x, y, -3.8))
        g.box((x, y, -3.95), (2, 2, 1), f"gem_{realm}", inflate=-0.18, no_ao=True)  # lit in its realm only
    halo = m.bone("b3b_halo", "head", (0, 42, 5.5))
    halo.plane((0, 42, 5.5), 16, 16, "halo", no_ao=True)
    for s, nm in sides():
        root = (2.2 * s, 32.5, CAPE_Z + 0.2)
        w = m.bone(f"b3b_wing_{nm}", "torso", root)
        w.plane_from(root, 18, 14, "wing", rot=tl.axis_angle([0, 1, 0], -28 * s), anchor_st=(0.0 if s > 0 else 1.0, 0.15),
                     side=s, no_ao=True)
    return m


def look(geo, realm=None):
    """The model as the game shows it in a realm phase (FirstAscendant.boneShown): only ``realm``'s gem lit (None: every
    socket dark, as in stage 5) and B3b's parts hidden."""
    g = copy.deepcopy(geo)
    shown = {f"gem_{realm}_lit"} if realm else set()
    for b in g["minecraft:geometry"][0]["bones"]:
        if b["name"] in TOGGLED and b["name"] not in shown:
            b.pop("cubes", None)
    return g


def validate(geo, anims):
    """The model's own checks (bosses/validate.py checks the clips against the timings once he is converted)."""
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
    print("validate ok:", len(names), "bones;", sorted(anims["animations"].keys()))


def main():
    import first_ascendant_anims
    m = build_model()
    geo, rgba, glow, anims = tl.build(NAME, m, fm.SHADERS, first_ascendant_anims.clips(), visible=(4, 4, 1.5))
    validate(geo, anims)
    if "--preview" in sys.argv:
        shown = look(geo, "elements")     # as in his first realm
        print(fx.preview_rest(NAME, shown, rgba, glow, HITBOX))
        print(fx.preview_pose(NAME, shown, rgba, glow, anims, "idle", 0.0))


if __name__ == "__main__":
    main()
