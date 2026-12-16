"""Materials for first_ascendant: the First Ascendant, the knight of the Zenith.

Pale gold plate with gilded edges over dark steel mail, a crested great helm whose T-shaped visor burns white-gold, a
tall gold crown on a pearled band set with four bezel sockets (the realm gems sit in them), its points tipped with balls
and the front one with a burning star, a longsword whose fuller burns with the visor and whose hilt carries the star,
and midnight cloth: a tabard with the four-pointed star of the Ascendant embroidered in gold, and a long cape sown with
burning stars, torn to ribbons at the hem.

Accent discipline: the pale plate carries the figure (bevels, a polished band, a cool top light, ambient occlusion);
rich gold only for the trim, the emblems, the belt, the fans, the crown and the hilt; the cloth is the dark ground the
plate stands on. Light is white-gold and kept to a few places: the visor, the fuller, the breastplate's star (its heart
and its rays), the stars on the crown and the hilt, thin filigree lines along the pauldrons', the breastplate's and the
crown's edges, the cape's stars, the realm gems, and the hidden parts B3b grows (the halo and the wing feathers). The
only realm colour on him is the lit gem."""
import math

import numpy as np

from bosslib import fbm, hash3, palette, vnoise
from bossfx import bevel, border_coords, dither, dramp, edge_dist, mix, plane_xy, smoothstep, spec, sramp

TAU = 2 * math.pi

PLATE = palette("#2a1d0a", "#4b3818", "#6f572b", "#957a41", "#b59a58", "#cfb472", "#e2cb8f", "#efdcae", "#f8edcf",
                "#fffaee")
GOLD = palette("#1f1003", "#3a2006", "#5c340b", "#824d12", "#a8671b", "#c88526", "#e0a53b", "#f0c463", "#fbe09a",
               "#fff4d0")
STEEL = palette("#08090e", "#0f1118", "#171a24", "#21252f", "#2c313d", "#3a404d", "#4d5462", "#69717f", "#8a92a0")
CLOTH = palette("#020309", "#060914", "#0a0f20", "#0f172e", "#16203d", "#1d2a4e", "#263661", "#314374")
LIGHT = palette("#6a4914", "#b88a2e", "#f2d58a", "#fff2cc", "#fffdf5")
BLADE = palette("#33383f", "#4f5661", "#737b88", "#9ba3af", "#c3c9d2", "#e2e6ec", "#fafbfd")
SOCKET = palette("#07060a", "#0f0d14", "#18151f", "#24202d")
LEATHER = palette("#140b07", "#22130b", "#331d10", "#472918")
STAR_WHITE = np.array([238.0, 242.0, 255.0])
STAR_WARM = np.array([255.0, 246.0, 222.0])
# The four realms' colours (zenith.Realm): the gems on his crown and their dull stones, B3b's wings and halo.
REALM = {"elements": 0x4FC3F7, "ender": 0x3DDC97, "stars": 0xFFF2C0, "void": 0x9A5CFF}
REALM_ORDER = ("elements", "ender", "stars", "void")


def rgb_of(c):
    return np.array([(c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF], dtype=float)


def tone(ctx, ao=0.5):
    n = ctx.nw
    return 0.06 * max(0.0, n[1]) - 0.12 * max(0.0, -n[1]) - ctx.ao * ao


def side_face(ctx):
    return ctx.plane or ctx.face not in ("up", "down")


def face_units(ctx):
    """Face coordinates in model units, origin at the face centre, x right, y up (as the texture shows it)."""
    return (ctx.s - 0.5) * ctx.tw / 2.0, (0.5 - ctx.t) * ctx.th / 2.0


def lp(ctx, axis):
    """0..1 position of each texel along a cube-local axis (before the cube's rotation)."""
    return np.clip((ctx.p[:, axis] - ctx.lo[axis]) / max(ctx.hi[axis] - ctx.lo[axis], 1e-6), 0, 1)


def no_glow(ctx):
    return np.zeros(ctx.N, dtype=bool)


def star4(x, y, r, long=1.0, waist=0.34):
    """A four-pointed star (the Ascendant's sign) of radius r around (0, 0), its vertical points ``long`` times the
    horizontal: two crossed diamonds, which keep their points at a few texels. Returns (inside, facet): facet is +1 on
    the lit (upper left) half of each point, -1 on the other, for an embossed look."""
    ax, ay = np.abs(x), np.abs(y)
    vert = ax / (waist * r) + ay / (r * long) < 1.0
    horiz = ax / r + ay / (waist * r) < 1.0
    inside = vert | horiz
    facet = np.where((x < 0) == (y > 0), 1.0, -1.0) * np.where(ax * long > ay, 1.0, -1.0)
    return inside, facet


def sparkle(x, y, rx, ry, p=0.6):
    """The Ascendant's four-pointed star drawn as a sparkle: concave sides curving into four sharp points, ``rx`` and
    ``ry`` its half width and half height."""
    return (np.abs(x) / rx) ** p + (np.abs(y) / ry) ** p < 1.0


def filigree_line(ctx, d, faces, min_side=6, dash=(3, 2)):
    """A thin line of light ``d`` texels in from a face's borders (the filigree along an edge), on ``faces`` only and
    only on faces big enough to carry it: dashed (``dash``: texels lit, texels dark), and broken at the corners, so it
    reads as inlay, not as an outline."""
    if ctx.face not in faces or min(ctx.tw, ctx.th) < min_side:
        return no_glow(ctx)
    a, e = border_coords(ctx)
    i, j, tw, th = ctx.i, ctx.j, ctx.tw, ctx.th
    corner = (np.minimum(i, tw - 1 - i) < d + 2) & (np.minimum(j, th - 1 - j) < d + 2)
    on = np.mod(a, dash[0] + dash[1]) < dash[0]
    return (e == d) & ~corner & on


# =============================================================================== plate

def plate_value(ctx, polish=1.0):
    """The polished plate's ramp position: a bright band near the top of each side face and a dark reflection below it,
    bevels, the top light, a cool specular, ambient occlusion."""
    v = 0.55 + (fbm(ctx.p, 0.4, 2, 31) - 0.5) * 0.06
    if side_face(ctx):
        t = ctx.t
        v = v + polish * (0.27 * np.exp(-((t - 0.18) / 0.13) ** 2) - 0.22 * np.exp(-((t - 0.62) / 0.13) ** 2)
                          + 0.07 * (t > 0.86))
    else:
        v = v + (0.18 if ctx.face == "up" else -0.22)
    return v + bevel(ctx, 2.2, 0.26, 0.26) + tone(ctx, 0.55) + 0.2 * spec(ctx, 8)


def gilded(ctx, v, width=1.0, line=True):
    """Gold edging along a plate's borders (``width`` texels) with a dark engraved line inside it; the gold's top edge
    catches the light."""
    d = edge_dist(ctx)
    rim = d < width
    rgb = sramp(PLATE, v + dither(ctx, 0.04))
    gv = v + 0.08 + 0.16 * (ctx.j == 0) - 0.12 * (ctx.j == ctx.th - 1) + dither(ctx, 0.04)
    rgb[rim] = sramp(GOLD, gv[rim])
    if line and min(ctx.tw, ctx.th) >= 6:
        groove = (d >= width) & (d < width + 1)
        rgb[groove] = sramp(PLATE, v[groove] - 0.26)
    return rgb


def light_on(rgb, mask, v=0.55, pal=LIGHT):
    """Paint light (white-gold, or ``pal``) onto ``mask``."""
    rgb[mask] = sramp(pal, np.full(int(mask.sum()), v))
    return rgb


def plate(ctx, polish=1.0, edge=1.0, lace=False, glow_faces=()):
    """Pale gold plate, gilded at its edges. ``lace``: a second, inset gold line on its big faces (the pauldrons' top
    lame, the backplate); ``glow_faces``: the faces whose engraved line is filigree of light."""
    v = plate_value(ctx, polish)
    rgb = gilded(ctx, v, edge)
    big = min(ctx.tw, ctx.th) >= 8
    if lace and big and ctx.face in ("north", "south", "up", "east", "west"):
        d = edge_dist(ctx)
        inset = (d >= 3) & (d < 4)
        rgb[inset] = sramp(GOLD, v[inset] + 0.04)
    glow = filigree_line(ctx, int(edge), glow_faces)
    rgb = light_on(rgb, glow, 0.78, GOLD)
    return rgb, 255, glow


def breastplate(ctx):
    """The breastplate: plate, gilded, a raised ridge down its middle, and the Ascendant's four-pointed star large on
    its front as a sparkle, burning: faceted white-gold (its lit facets brighter) inside a gold rim and a dark sunk
    outline, a thin ring of light behind it, its heart a burning stone (its own cube). A dashed filigree line of light
    runs along the front's top and sides inside the gilding."""
    v = plate_value(ctx, 1.0)
    rgb = gilded(ctx, v, 1.0)
    glow = no_glow(ctx)
    if ctx.face == "north":
        x, y = face_units(ctx)
        ridge = np.abs(x) < 0.5
        rgb[ridge] = sramp(PLATE, v[ridge] + 0.14 - 0.2 * (x[ridge] > 0))
        y = y - 0.1
        inside = sparkle(x, y, 3.45, 3.9, 0.74)
        core = sparkle(x, y, 2.95, 3.4, 0.74)
        outline = ~inside & sparkle(x, y, 4.0, 4.45, 0.74)
        rgb[outline] = sramp(PLATE, v[outline] - 0.34)
        r = np.sqrt(x * x + y * y)
        ring = (np.abs(r - 2.45) < 0.3) & ~inside & ~outline
        rgb[ring] = sramp(GOLD, np.full(int(ring.sum()), 0.86))
        facet = np.where((x < 0) == (y > 0), 1.0, -1.0) * np.where(np.abs(x) * 1.17 > np.abs(y), 1.0, -1.0)
        rim = inside & ~core
        rgb[rim] = sramp(GOLD, 0.74 + 0.14 * facet[rim])
        rgb[core] = sramp(LIGHT, 0.72 + 0.16 * facet[core])
        fil = filigree_line(ctx, 1, ("north",), dash=(5, 2)) & ~outline & ~inside & (ctx.j < ctx.th - 3)
        rgb = light_on(rgb, fil, 0.7, GOLD)
        glow = core | fil | ring
    return rgb, 255, glow


def plackart(ctx):
    """The plackart over the waist: plate, gilded, the breastplate's ridge continued."""
    v = plate_value(ctx, 0.9)
    rgb = gilded(ctx, v, 1.0, line=False)
    if ctx.face == "north":
        x, _ = face_units(ctx)
        ridge = np.abs(x) < 0.5
        rgb[ridge] = sramp(PLATE, v[ridge] + 0.14 - 0.2 * (x[ridge] > 0))
    return rgb, 255, no_glow(ctx)


def pauldron(ctx):
    """A shoulder lame: plate, gilded; the largest lame has a second, inset gold line, and on its top its engraved line
    is a dashed filigree line of light."""
    lace = ctx.params.get("lace", False)
    return plate(ctx, polish=1.0, edge=1.0, lace=lace, glow_faces=("up",) if lace else ())


def haute(ctx):
    """The standing neck guard on a pauldron: plate with a heavy gold top edge, a line of light under it on the outer
    face."""
    v = plate_value(ctx, 0.9)
    rgb = gilded(ctx, v, 1.0, line=False)
    top = side_face(ctx) & (ctx.j < 2)
    rgb[top] = sramp(GOLD, v[top] + 0.12 + 0.1 * (ctx.j[top] == 0))
    outer = "west" if ctx.params.get("side", -1) < 0 else "east"
    glow = (ctx.j == 2) & (ctx.i > 0) & (ctx.i < ctx.tw - 1) & (np.mod(ctx.i, 5) < 3)
    glow &= np.full(ctx.N, ctx.face == outer)
    rgb = light_on(rgb, glow, 0.78, GOLD)
    return rgb, 255, glow


def lame(ctx):
    """A lame (tassets, the rerebrace, the instep): plate whose lower edge is a band of gold, an engraved line above it."""
    v = plate_value(ctx, 0.8) - 0.03 * ctx.params.get("lame", 0)
    rgb = sramp(PLATE, v + dither(ctx, 0.04))
    if side_face(ctx):
        hb = ctx.th - 1 - ctx.j
        band = hb < 2
        rgb[band] = sramp(GOLD, v[band] + 0.06 + 0.12 * (hb[band] == 1))
        groove = hb == 2
        rgb[groove] = sramp(PLATE, v[groove] - 0.24)
        top = ctx.j == 0
        rgb[top] = sramp(PLATE, v[top] + 0.16)
    return rgb, 255, no_glow(ctx)


def cuisse(ctx):
    """The thigh plate: plate, gilded at the bottom and the sides, a soft ridge down its front."""
    v = plate_value(ctx, 0.9)
    if ctx.face == "north":
        x, _ = face_units(ctx)
        v = v + 0.1 * (np.abs(x) < 0.5) - 0.08 * ((x > 0.5) & (x < 1.0))
    return gilded(ctx, v, 1.0, line=False), 255, no_glow(ctx)


def greave(ctx):
    """The greave: plate, gilded; a sharp ridge down the shin, lit on its left, shaded on its right."""
    v = plate_value(ctx, 0.9)
    if ctx.face == "north":
        x, _ = face_units(ctx)
        v = v + 0.16 * ((x > -0.5) & (x <= 0)) - 0.16 * ((x > 0) & (x < 0.5))
    return gilded(ctx, v, 1.0, line=False), 255, no_glow(ctx)


def poleyn(ctx):
    """A poleyn or couter: a domed plate, gilded, with a gold boss in the middle of its front."""
    v = plate_value(ctx, 0.7)
    rgb = gilded(ctx, v, 1.0, line=False)
    if ctx.face in ("north", "south"):
        x, y = face_units(ctx)
        r = np.sqrt(x * x + y * y)
        boss = r < 0.85
        rgb[boss] = sramp(GOLD, 0.62 + 0.25 * (x[boss] < 0) * (y[boss] > 0) - 0.18 * (x[boss] > 0.2))
    return rgb, 255, no_glow(ctx)


def fan(ctx):
    """The fan of a poleyn or couter: gold, fluted with grooves, its rim bright."""
    v = 0.56 + (fbm(ctx.p, 0.45, 2, 33) - 0.5) * 0.08 + bevel(ctx, 1.5, 0.22, 0.22) + tone(ctx, 0.35) + 0.14 * spec(ctx, 8)
    if side_face(ctx):
        v = v - 0.2 * (np.mod(ctx.i, 2) == 1) * (edge_dist(ctx) > 0)
    return sramp(GOLD, v + dither(ctx, 0.05)), 255, no_glow(ctx)


def sabaton(ctx):
    """The sabaton's sole: plate in lames across the foot, a dark sole edge."""
    v = plate_value(ctx, 0.5)
    rgb = sramp(PLATE, v + dither(ctx, 0.04))
    if ctx.face == "up":
        lines = np.mod(ctx.j, 3) == 0
        rgb[lines] = sramp(GOLD, v[lines] - 0.02)
    if side_face(ctx):
        sole = ctx.j >= ctx.th - 1
        rgb[sole] = sramp(PLATE, v[sole] - 0.35)
    return rgb, 255, no_glow(ctx)


def cheek(ctx):
    """A cheek plate of the helm: plate, gilded, a row of breathing slits on its outer face."""
    v = plate_value(ctx, 0.8)
    rgb = gilded(ctx, v, 1.0, line=False)
    outer = "west" if ctx.params.get("side", -1) < 0 else "east"
    if ctx.face == outer:
        x, _ = face_units(ctx)
        slit = (np.mod(ctx.j, 3) == 1) & (ctx.j > 2) & (ctx.j < ctx.th - 3) & (np.abs(x) < 1.0)
        rgb[slit] = SOCKET[2]
    return rgb, 255, no_glow(ctx)


# =============================================================================== gold

def gold_value(ctx, polish=1.0):
    v = 0.56 + (fbm(ctx.p, 0.45, 2, 33) - 0.5) * 0.08
    if side_face(ctx):
        t = ctx.t
        v = v + polish * (0.22 * np.exp(-((t - 0.22) / 0.18) ** 2) - 0.12 * np.exp(-((t - 0.66) / 0.15) ** 2))
    else:
        v = v + (0.12 if ctx.face == "up" else -0.14)
    return v + bevel(ctx, 2.0, 0.24, 0.22) + tone(ctx) + 0.16 * spec(ctx, 8)


def gold(ctx, polish=1.0, bands=False):
    """Polished gold (trim, plaques, cuffs, quillons)."""
    v = gold_value(ctx, polish)
    if bands and side_face(ctx):
        y = (1 - ctx.t) * ctx.th
        v = v - 0.2 * (np.mod(y, 4) < 1) + 0.08 * (np.mod(y - 1, 4) < 1)
    return sramp(GOLD, v + dither(ctx, 0.05)), 255, no_glow(ctx)


def crest(ctx):
    """The crest along the crown of the helm: gold, a bright ridge along its top."""
    v = gold_value(ctx, 0.5)
    rgb = sramp(GOLD, v + dither(ctx, 0.05))
    if ctx.face == "up":
        x, _ = face_units(ctx)
        rgb[x < 0] = sramp(GOLD, v[x < 0] + 0.2)
    return rgb, 255, no_glow(ctx)


def belt(ctx):
    """The sword belt: dark leather with square gold plaques, each with a raised centre."""
    v = 0.5 + (fbm(ctx.p, 0.5, 2, 35) - 0.5) * 0.12 + bevel(ctx, 1.5, 0.1, 0.12) + tone(ctx)
    rgb = dramp(LEATHER, v, ctx, 0.5)
    if side_face(ctx):
        u = (ctx.s * ctx.tw)
        cell = np.mod(u + 2, 7)
        plaque = (cell > 1) & (np.abs(ctx.t - 0.5) < 0.36)
        gv = 0.62 + 0.12 * (ctx.t < 0.4) - 0.1 * (ctx.t > 0.7) + tone(ctx, 0.3)
        gv = gv + 0.14 * ((np.abs(cell - 4) < 1) & (np.abs(ctx.t - 0.5) < 0.16))
        rgb[plaque] = sramp(GOLD, gv[plaque] + dither(ctx, 0.04)[plaque])
    return rgb, 255, no_glow(ctx)


def emblem_gold(ctx, r, long):
    """Gold with the four-pointed star raised on its front, framed."""
    rgb, a, g = gold(ctx)
    if ctx.face == "north":
        x, y = face_units(ctx)
        inside, facet = star4(x, y, r, long)
        rgb[inside] = sramp(GOLD, 0.84 + 0.1 * facet[inside])
        frame = edge_dist(ctx) < 1
        rgb[frame] = GOLD[7]
    return rgb, a, g


# =============================================================================== steel underlayer

def mail(ctx):
    """Dark steel mail: staggered rings (a bright dot over a dark gap each), darkening downwards and in the occlusion."""
    v = 0.48 + (fbm(ctx.p, 0.6, 2, 37) - 0.5) * 0.1 + tone(ctx, 0.6)
    if side_face(ctx):
        v = v + 0.1 * (0.5 - ctx.t)
    i, j = ctx.i, ctx.j
    row = (j // 2) % 2
    ring = ((i + 2 * row) % 4)
    v = v + np.where(j % 2 == 0, np.where(ring == 0, 0.2, np.where(ring == 2, -0.08, 0.06)),
                     np.where(ring == 1, -0.14, 0.02))
    return sramp(STEEL, v + 0.04 + bevel(ctx, 1.5, 0.06, 0.08)), 255, no_glow(ctx)


def gauntlet(ctx):
    """Plate gauntlet: a knuckle ridge across the upper third and finger lames below, gilded at the cuff."""
    v = plate_value(ctx, 0.5)
    if side_face(ctx):
        v = v + 0.16 * (np.abs(ctx.t - 0.3) < 0.08) - 0.18 * (np.abs(ctx.t - 0.4) < 0.05)
        lames = (ctx.t > 0.45) & (np.mod(ctx.j, 2) == 0)
        v = v - 0.1 * lames
    rgb = sramp(PLATE, v + dither(ctx, 0.04))
    cuff = side_face(ctx) & (ctx.t < 0.12)
    rgb[cuff] = sramp(GOLD, v[cuff] + 0.05)
    return rgb, 255, no_glow(ctx)


def vambrace(ctx):
    """The vambrace: plate, gilded at its ends, a raised ridge down its outer face."""
    v = plate_value(ctx, 0.9)
    rgb = sramp(PLATE, v + dither(ctx, 0.04))
    if side_face(ctx):
        ends = (ctx.j < 1) | (ctx.j >= ctx.th - 2)
        rgb[ends] = sramp(GOLD, v[ends] + 0.06)
        mid = (np.abs(ctx.s - 0.5) < 0.13) & ~ends
        rgb[mid] = sramp(PLATE, v[mid] + 0.12)
    return rgb, 255, no_glow(ctx)


# =============================================================================== the helm and the crown

def helm(ctx):
    """The great helm's shell: plate, a gilded rim at the neck."""
    v = plate_value(ctx, 0.9)
    rgb = sramp(PLATE, v + dither(ctx, 0.04))
    if side_face(ctx):
        low = ctx.t > 0.9
        rgb[low] = sramp(GOLD, v[low] + 0.04)
    return rgb, 255, no_glow(ctx)


def visor(ctx):
    """One half of the helm's face (``side`` -1 his right, 1 his left; the halves meet in a ridge down the middle): a
    gilded brow band at the top, the eye slit under it running out from the ridge, the breathing slot down the ridge,
    together a burning T framed by a gilded lip; above the slit the ridge is a raised gold strip, and below it a few
    breathing holes."""
    v = plate_value(ctx, 0.8)
    rgb = gilded(ctx, v, 1.0, line=False)
    glow = no_glow(ctx)
    if ctx.face == "north":
        W = ctx.tw / 2.0
        H = ctx.th / 2.0
        xi = (1 - ctx.s if ctx.params.get("side", -1) < 0 else ctx.s) * W - 0.25   # units out from the ridge
        yt = ctx.t * H                                   # units below the plate's top edge
        sy = ctx.params.get("slit", 1.0)
        brow = yt < 1.0
        rgb[brow] = sramp(GOLD, v[brow] + 0.1 + 0.12 * (ctx.j[brow] == 0) - 0.12 * (ctx.j[brow] == 1))
        slit = (np.abs(yt - sy) < 0.5) & (xi < W - 1.05)
        slot = (xi < 0.5) & (yt > sy) & (yt < H - 1.0)
        t_mask = slit | slot
        lip = ~t_mask & ~brow & (((np.abs(yt - sy) < 1.0) & (xi < W - 0.55)) | ((xi < 1.0) & (yt > sy) & (yt < H - 0.5)))
        rgb[lip] = sramp(GOLD, v[lip] + 0.04 + 0.12 * (yt[lip] < sy))
        ridge = (xi < 0.5) & ~brow & (yt < sy - 0.5)
        rgb[ridge] = sramp(GOLD, v[ridge] + 0.22)
        holes = ~lip & ~t_mask & (yt > sy + 1.5) & (yt < H - 1.2) & (xi > 1.4) & (xi < W - 0.9)
        holes &= (np.mod(ctx.i, 2) == 0) & (np.mod(ctx.j, 2) == 1)
        rgb[holes] = SOCKET[2]
        core = (slit & (np.abs(yt - sy) < 0.26) & (xi < W - 1.4)) | (slot & (xi < 0.26))
        rgb[t_mask] = LIGHT[1]
        rgb[core] = LIGHT[3]
        glow = t_mask
    return rgb, 255, glow


# The crown: a hollow band (its lower edge at CROWN_Y0, head space) and a hollow box on it (the points' box: 9 x 4 x 9,
# drawn 0.06 inside the band) whose faces are cut into points: a broad one in the middle of each side, half a broad one
# at each end (the halves of two sides meet round the corner as one point) and a small one between. The broad points
# carry balls (their own cubes, ``BALLS``), the front's middle one a burning star (its own cube, STAR_Y above the box's
# lower edge). Points per face: (centre, units from the face's middle; half width at the base; height of the tip above
# the box's lower edge).
CROWN_Y0 = 43.6
CROWN_HALF = 4.44                   # half the points' box's width (it is 9 wide, drawn 0.06 in)
CORNER_TIP, MID_TIP, FRONT_TIP = 2.5, 2.7, 2.85
POINTS = {
    "north": ((-CROWN_HALF, 1.6, CORNER_TIP), (-2.2, 0.6, 1.3), (0.0, 1.5, FRONT_TIP), (2.2, 0.6, 1.3),
              (CROWN_HALF, 1.6, CORNER_TIP)),
    "side": ((-CROWN_HALF, 1.6, CORNER_TIP), (-2.2, 0.6, 1.3), (0.0, 1.5, MID_TIP), (2.2, 0.6, 1.3),
             (CROWN_HALF, 1.6, CORNER_TIP)),
}
STAR_Y = 3.45
# The balls on the broad points: (x, z, the tip's height above the points' box's lower edge), head space.
BALLS = tuple((x, z, CORNER_TIP) for x in (-CROWN_HALF, CROWN_HALF) for z in (-4.24, 4.64)) + (
    (-CROWN_HALF, 0.2, MID_TIP), (CROWN_HALF, 0.2, MID_TIP), (0.0, 4.64, MID_TIP))
# The gem sockets on the band's front, from his right (-x) to his left: Elements, Ender, Stars, Void (model x, units).
SOCKET_X = (-2.85, -0.95, 0.95, 2.85)
SOCKET_Y = 1.5       # above the band's bottom edge
SOCKET_R = 0.78      # the bezel's half width; the stone's is 0.43


def crown_band(ctx):
    """The crown's band: a hollow gold box, its top and bottom open. A pearled rim along the top, a raised rim below,
    the face between them recessed, and a filigree line of light under the pearls; on the front four bezels hold the
    realm stones, dull until their gem is lit (the gem bones sit over them)."""
    if ctx.face in ("up", "down"):
        return np.zeros((ctx.N, 3)), 0, no_glow(ctx)
    H = ctx.th / 2.0
    yb = (1 - ctx.t) * H                                  # units above the band's bottom edge
    if ctx.face in ("north", "south"):
        f, W = lp(ctx, 0), ctx.hi[0] - ctx.lo[0]
    else:
        f, W = lp(ctx, 2), ctx.hi[2] - ctx.lo[2]
    xs = (f - 0.5) * W                                    # units from the face's middle, along the cube's own axis
    v = 0.58 + (fbm(ctx.pw, 0.5, 2, 41) - 0.5) * 0.06 + tone(ctx, 0.35)
    rgb = sramp(GOLD, v - 0.1 + dither(ctx, 0.04))
    pearl = ctx.j < 2
    k = np.mod(ctx.i, 3)
    pv = np.where(k == 2, 0.3, np.where((k == 0) & (ctx.j == 0), 0.98, np.where((k == 1) & (ctx.j == 1), 0.55, 0.78)))
    rgb[pearl] = sramp(GOLD, pv[pearl])
    rim_b = ctx.j >= ctx.th - 2
    rgb[rim_b] = sramp(GOLD, v[rim_b] + 0.08 + 0.12 * (ctx.j[rim_b] == ctx.th - 2))
    glow = ctx.j == 2
    rgb[glow] = GOLD[8]
    if ctx.face == "north":
        for k, cx in enumerate(SOCKET_X):
            dx, dy = xs - cx, yb - SOCKET_Y
            d = np.maximum(np.abs(dx), np.abs(dy))
            bez = d < SOCKET_R
            stone = d < SOCKET_R - 0.35
            rgb[bez] = sramp(GOLD, v[bez] + 0.26 - 0.22 * ((dx[bez] > 0) | (dy[bez] < 0)))
            c = rgb_of(REALM[REALM_ORDER[k]])
            lit = (dx < 0) & (dy > 0)
            rgb[stone] = c * 0.22 + 10 + (c * 0.18 + 18) * lit[stone][:, None]
            glow &= ~bez
    return rgb, 255, glow


def crown_fleurons(ctx):
    """The crown's points: a hollow gold box, top and bottom open, each side cut into its points (``POINTS``), each lit
    on its left half and shaded on its right with a dark line along its edges."""
    if ctx.face in ("up", "down"):
        return np.zeros((ctx.N, 3)), 0, no_glow(ctx)
    H = ctx.th / 2.0
    yb = (1 - ctx.t) * H                                  # units above the box's lower edge
    if ctx.face in ("north", "south"):
        f, W = lp(ctx, 0), ctx.hi[0] - ctx.lo[0]
    else:
        f, W = lp(ctx, 2), ctx.hi[2] - ctx.lo[2]
    xs = (f - 0.5) * W
    pts = POINTS["north"] if ctx.face == "north" else POINTS["side"]
    v = gold_value(ctx, 0.3)
    inside = yb < 0.55
    shade = np.zeros(ctx.N)
    edge = np.zeros(ctx.N, dtype=bool)
    for cx, hw, tip in pts:
        dx = xs - cx
        h = np.clip(yb / tip, 0, 1)
        half = hw * (1 - h) ** 0.85 + 0.2
        on = (yb <= tip) & (np.abs(dx) <= half)
        inside |= on
        lit = (dx < 0) if abs(cx) < 1 else (dx * np.sign(cx) < 0)     # a corner half: lit on the face's inner side
        shade = np.where(on, np.where(lit, 0.16, -0.12) + 0.2 * h, shade)
        edge |= on & (half - np.abs(dx) < 0.5) & (h > 0.1)
    rgb = sramp(GOLD, v + shade + dither(ctx, 0.05))
    rgb[edge] = sramp(GOLD, (v + shade)[edge] - 0.2)
    return rgb, np.where(inside, 255, 0), no_glow(ctx)


def finial(ctx):
    """A ball on a crown point: gold, bright at its upper left and dark at its lower right."""
    x, y = plane_xy(ctx)
    k = 0.66 + 0.2 * (y - x) * 0.5 + (0.14 if ctx.face == "up" else 0.0) - (0.3 if ctx.face == "down" else 0.0)
    return sramp(GOLD, k + tone(ctx, 0.2)), 255, no_glow(ctx)


def burning_star(ctx):
    """A star-cut stone (a diamond, its cube turned 45 degrees): white-gold, burning, its heart white, a gold rim."""
    x, y = plane_xy(ctx)
    r = np.maximum(np.abs(x), np.abs(y))
    rgb = sramp(LIGHT, 0.95 - 0.5 * r + 0.15 * (y - x) * 0.5)
    glow = np.ones(ctx.N, dtype=bool)
    if min(ctx.tw, ctx.th) >= 4:
        edge = edge_dist(ctx) < 1
        rgb[edge] = sramp(GOLD, np.full(int(edge.sum()), 0.8))
        glow = ~edge
    return rgb, 255, glow


# =============================================================================== gems

def gem(colour):
    """A realm gem, lit: a cabochon of its colour, bright in the middle and towards the upper left, deeper at its rim,
    with a white glint."""
    c = rgb_of(colour)
    deep = c * 0.45
    light = np.minimum(c * 1.06 + 30, 255)

    def shade(ctx):
        x, y = plane_xy(ctx)
        r = np.maximum(np.abs(x), np.abs(y))
        k = np.clip(0.75 - 0.55 * r + 0.25 * (y - x) * 0.5, 0, 1)
        if ctx.face not in ("north", "up"):
            k = k * 0.6
        rgb = deep[None, :] * (1 - k[:, None]) + light[None, :] * k[:, None]
        if ctx.face == "north":
            rgb[(ctx.i == 1) & (ctx.j == 1)] = np.array([255.0, 255.0, 255.0])
        return np.clip(rgb, 0, 255), 255, np.ones(ctx.N, dtype=bool)
    return shade


# =============================================================================== cloth

def folds(ctx, period=2.6, seed=0.0):
    """Hanging cloth folds across a plane (s), wavering down it (t): -1..1."""
    u = ctx.s * ctx.tw / 2.0
    w = ctx.t * ctx.th / 2.0
    return np.sin(TAU * u / period + 0.8 * np.sin(w * 0.21 + seed) + 0.5 * np.sin(u * 0.41 + seed * 2.3))


def cloth_v(ctx, fo, depth=0.0):
    return 0.5 + 0.13 * fo - 0.07 * (fo < -0.7) + 0.05 * np.clip(np.cos(fo * 2.2), 0, 1) - depth + tone(ctx, 0.4)


def tabard(ctx):
    """The midnight tabard: soft folds, a gold border down its sides, the Ascendant's four-pointed star embroidered in
    gold, cut to a ragged point at the hem."""
    fo = folds(ctx, 2.2, 3.0)
    W, H = ctx.tw / 2.0, ctx.th / 2.0
    x = (ctx.s - 0.5) * W
    yd = ctx.t * H                                         # units below the top edge
    v = cloth_v(ctx, fo, 0.1 * ctx.t) + 0.08 * (ctx.t < 0.08)
    rgb = dramp(CLOTH, v + 0.18, ctx, 0.5)
    side = W / 2 - np.abs(x)
    border = (side < 0.95) & (side > 0.3)
    rgb[border] = sramp(GOLD, (0.56 + 0.06 * fo + tone(ctx, 0.3) - 0.04 * ctx.t)[border])
    ey = ctx.params.get("emblem_y", 3.6)
    sx, sy = x, ey - yd
    inside, facet = star4(sx, sy, 2.0, 1.4)
    rgb[inside] = sramp(GOLD, 0.62 + 0.08 * facet[inside] + 0.04 * fo[inside])
    rag = vnoise(np.c_[x * 1.9 + 7, np.zeros(ctx.N), np.zeros(ctx.N)], 1.0, 51)
    point = H - (1.6 + 1.4 * np.abs(x) / (W / 2)) - 0.9 * rag
    notch = (np.abs(np.mod(x + 0.7, 2.3) - 1.15) < 0.32) & (yd > point - 1.0)
    cut = (yd > point) | notch
    edge = ~cut & (yd > point - 0.55)
    rgb[edge] = sramp(GOLD, 0.48 + 0.05 * fo[edge])
    return rgb, np.where(cut, 0, 255), no_glow(ctx)


def cape(ctx):
    """The cape: midnight cloth in deep pleats, a gold border at the shoulders and down its sides, sown with stars that
    burn as pinpoints (a few larger, with a four-rayed twinkle), the Ascendant's star faded on the back, and torn: long
    ragged tails at the hem, rents, moth holes and frayed sides, each torn edge lighter where the cloth thins.

    params: v0/v1 (the panel's span of the whole cape, 0 at the shoulders, 1 at the hem), total (the cape's length in
    units), pid (panel id: its own tears), side (-1/0/1: the side panels have no star)."""
    prm = ctx.params
    v0, v1, pid = prm.get("v0", 0.0), prm.get("v1", 1.0), prm.get("pid", 0)
    total = prm.get("total", 30.0)
    v = v0 + (v1 - v0) * ctx.t                         # 0 at the shoulders, 1 at the hem
    W = ctx.tw / 2.0
    X = (ctx.s - 0.5) * W                              # units across the panel
    Y = v * total
    P = np.c_[X + pid * 31.0, Y, np.full(ctx.N, pid * 7.0)]
    warp = fbm(P * np.array([0.14, 0.04, 1]), 1.0, 3, 61)
    ph = X * 0.95 + warp * 5.0
    fold = np.sin(ph)
    lit = np.clip(np.cos(ph), 0, 1) ** 3
    base = 0.48 + 0.2 * fold + 0.2 * lit + (fbm(P, 0.35, 3, 63) - 0.5) * 0.06 - 0.12 * v
    base += ((ctx.i + ctx.j) % 2) * 0.008 - ctx.ao * 0.3 + 0.1 * np.clip(1 - Y / 2.5, 0, 1)
    rgb = dramp(CLOTH, base, ctx, 0.35)
    side = prm.get("side", 0)
    top = (Y > 0.5) & (Y < 1.3)
    rgb[top] = sramp(GOLD, 0.55 + 0.08 * fold[top] - 0.1 * ctx.ao[top])
    if side:
        outer = (ctx.s > 0.86) if side > 0 else (ctx.s < 0.14)
        sb = outer & (Y > 1.3) & (v < 0.9)
        rgb[sb] = sramp(GOLD, 0.48 + 0.08 * fold[sb] - 0.15 * v[sb])
    if not side:
        ex, ey = X, Y - prm.get("emblem_at", 9.0)
        inside, facet = star4(ex, ey, 3.6, 1.45)
        ring = (np.abs(np.sqrt(ex * ex + ey * ey) - 2.0) < 0.22) & ~inside
        m = inside | ring
        rgb[m] = mix(rgb[m], sramp(GOLD, 0.45 + 0.08 * facet[m] + 0.06 * fold[m]), 0.75)
    # the stars, burning pinpoints; the largest twinkle with four short rays
    seed = np.full(ctx.N, pid * 3 + ctx.index)
    jj = ctx.j + int(v0 * 997)
    h = hash3(ctx.i, jj, seed, 67)
    star = (h > 0.981) & (v > 0.1) & (Y > 1.5)
    big = np.zeros(ctx.N, dtype=bool)
    for di, dj in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        hn = hash3(ctx.i + di, jj + dj, seed, 67)
        big |= (hn > 0.997)
    big &= (v > 0.1) & (Y > 1.5) & ~star
    rgb[star] = np.where((h[star] > 0.993)[:, None], STAR_WARM[None, :], STAR_WHITE[None, :])
    rgb[big] = STAR_WHITE * 0.62 + rgb[big] * 0.2
    glow = star | big
    # the tears (binary alpha)
    sx = np.abs(ctx.s - 0.5) * 2
    tails = vnoise(np.c_[X * 0.7 + pid * 13, np.zeros(ctx.N), np.zeros(ctx.N)], 1.0, 71)
    tails2 = vnoise(np.c_[X * 2.3 + pid * 5, np.zeros(ctx.N), np.zeros(ctx.N)], 1.0, 72)
    hem = 1.0 - (0.03 + 0.2 * tails ** 1.4 + 0.07 * tails2)       # where the hem is, along v
    holes = fbm(P * np.array([0.8, 0.4, 1.0]), 0.22, 3, 73)
    hole_thr = 0.82 - 0.16 * smoothstep(0.35, 1.0, v)
    rent_x = prm.get("rent")
    rent = np.zeros(ctx.N, dtype=bool)
    if rent_x is not None:
        rw = 0.35 * smoothstep(0.55, 1.0, v) + 0.12 * vnoise(np.c_[np.zeros(ctx.N), Y * 0.9 + pid, np.zeros(ctx.N)], 1.0, 74)
        rent = (np.abs(X - rent_x - 0.4 * np.sin(Y * 0.5)) < rw) & (v > 0.55)
    fray = 1.0 - (0.015 + 0.16 * smoothstep(0.3, 1.0, v) * vnoise(np.c_[np.zeros(ctx.N), Y * 0.5 + pid * 9 + 3 * (ctx.s > 0.5),
                                                                       np.zeros(ctx.N)], 1.0, 75))
    cut = (v > hem) | (holes > hole_thr) | (sx > fray) | rent
    near = ~cut & ((v > hem - 0.035) | (holes > hole_thr - 0.035)) & (v > 0.3)
    rgb[near] = sramp(CLOTH, np.full(int(near.sum()), 0.72)) + 8
    return rgb, np.where(cut, 0, 255), glow & ~cut & ~near


# =============================================================================== the sword

def blade(ctx):
    """Silver steel: on the flats (north and south) a fuller down the middle that burns white-gold between dark grooves,
    bright edges."""
    v = 0.62 + 0.1 * (fbm(ctx.pw * np.array([0.25, 0.04, 0.25]), 1.0, 2, 43) - 0.5) + tone(ctx, 0.3) + 0.12 * spec(ctx, 6)
    rgb = sramp(BLADE, np.clip(v, 0, 1) + dither(ctx, 0.04))
    glow = no_glow(ctx)
    if ctx.face in ("north", "south"):
        edge = (ctx.i == 0) | (ctx.i == ctx.tw - 1)
        rgb[edge] = BLADE[6]
        if ctx.params.get("fuller", True) and ctx.tw >= 4:
            ful = (np.abs(ctx.s - 0.5) < 0.17) & (ctx.t > 0.01)
            rgb[ful] = sramp(LIGHT, np.full(int(ful.sum()), 0.62) + 0.25 * (1 - ctx.t[ful]))
            groove = (np.abs(ctx.s - 0.5) >= 0.17) & (np.abs(ctx.s - 0.5) < 0.34)
            rgb[groove] = sramp(BLADE, np.clip(v[groove] - 0.2, 0, 1))
            glow = ful
    elif ctx.face in ("east", "west"):
        rgb[:] = sramp(BLADE, np.clip(v + 0.2, 0, 1))
    return rgb, 255, glow


def blade_tip(ctx):
    """The blade's point: its flats cut to a taper (wide at the top, a point at the bottom), the fuller running out a
    third of the way down, bright edges; the narrow sides and the ends open."""
    if ctx.face not in ("north", "south"):
        return np.zeros((ctx.N, 3)), 0, no_glow(ctx)
    x = (ctx.s - 0.5) * 2
    half = np.clip(1 - ctx.t, 0, 1) + 1.1 / ctx.tw
    inside = np.abs(x) <= half
    v = 0.66 + 0.1 * (fbm(ctx.pw * np.array([0.25, 0.04, 0.25]), 1.0, 2, 43) - 0.5) + tone(ctx, 0.3) + 0.12 * spec(ctx, 6)
    rgb = sramp(BLADE, np.clip(v + 0.06 * (x < 0) - 0.06 * (x > 0), 0, 1) + dither(ctx, 0.04))
    edge = inside & (half - np.abs(x) < 1.0 / ctx.tw * 2.0) & (ctx.t < 0.8)
    rgb[edge] = BLADE[6]
    ful = inside & (np.abs(ctx.s - 0.5) < 0.17) & (ctx.t < 0.3)
    rgb[ful] = sramp(LIGHT, np.full(int(ful.sum()), 0.6))
    return rgb, np.where(inside, 255, 0), ful


def grip(ctx):
    """The grip: dark leather wound with gold wire."""
    v = 0.5 + 0.18 * np.sin((ctx.j + ctx.i * 0.7) * TAU / 4) + tone(ctx, 0.4)
    rgb = dramp(LEATHER, v, ctx, 0.5)
    wire = np.mod(ctx.j + ctx.i, 4) == 0
    rgb[wire] = sramp(GOLD, np.full(int(wire.sum()), 0.6))
    return rgb, 255, no_glow(ctx)


def crossguard(ctx):
    """The crossguard: gold, an engraved line along it, its ends bright."""
    v = gold_value(ctx, 0.6)
    rgb = sramp(GOLD, v + dither(ctx, 0.05))
    if side_face(ctx) and ctx.tw >= 8:
        line = (ctx.j == ctx.th // 2) & (edge_dist(ctx) > 1)
        rgb[line] = sramp(GOLD, v[line] - 0.24)
    return rgb, 255, no_glow(ctx)


def pommel(ctx):
    """The pommel: faceted gold, each facet lit by its own side."""
    v = gold_value(ctx, 0.4) + 0.1 * (ctx.s < 0.5) - 0.06 * (ctx.s >= 0.5)
    return sramp(GOLD, v + dither(ctx, 0.05)), 255, no_glow(ctx)


def blade_glow(ctx, tip=False):
    """The riposte's tell (FirstAscendant.BLADE_GLOW: shown only while his riposte window is open): a sheath of white
    light a little over the blade, brightest down its middle, every texel lit. ``tip``: over the point, cut to its taper
    as blade_tip (its narrow sides and ends open); the blade's sheath has its ends open."""
    flats = ctx.face in ("north", "south")
    if ctx.face in ("up", "down") or (tip and not flats):
        return np.zeros((ctx.N, 3)), 0, no_glow(ctx)
    x = (ctx.s - 0.5) * 2
    inside = np.abs(x) <= np.clip(1 - ctx.t, 0, 1) + 1.1 / ctx.tw if tip else np.ones(ctx.N, dtype=bool)
    core = 1 - np.abs(x) if flats else np.full(ctx.N, 0.5)
    rgb = STAR_WHITE[None, :] * (0.86 + 0.14 * core)[:, None]
    return np.clip(rgb, 0, 255), np.where(inside, 255, 0), inside


# =============================================================================== his ascended form's parts (B3b)

def wing(ctx):
    """B3b's wings: pale feathers of light, each row tinted from white-gold into a realm's colour at its tip; the tips
    glow. The plane is cut into layered pointed feathers."""
    prm = ctx.params
    s = ctx.s if prm.get("side", 1) > 0 else 1 - ctx.s     # 0 at the root, 1 at the wing's tip
    y = 1 - ctx.t                                         # 0 at the bottom, 1 at the top
    rows = 4
    k = np.clip(np.floor((1 - y) * rows), 0, rows - 1)
    fy = (1 - y) * rows - k                               # 0..1 down a row
    length = 1.0 - 0.18 * k
    n = 7 - k
    fx = s * n
    cell = fx - np.floor(fx)
    tip = 1 - np.abs(cell - 0.5) * 2
    feather = (s < length) & (fy < 0.55 + 0.45 * tip ** 0.6)
    col = np.array([rgb_of(REALM[REALM_ORDER[int(q)]]) for q in k])
    base = sramp(PLATE, 0.85 - 0.25 * fy)
    f = np.clip((s - 0.35) / 0.65, 0, 1)[:, None]
    rgb = base * (1 - f) + col * f
    rim = feather & ((fy > 0.5 + 0.45 * tip ** 0.6 - 0.12) | (np.abs(cell - 0.5) > 0.44))
    rgb[rim] = rgb[rim] * 0.7
    glow = feather & (s > 0.6) & ~rim
    return rgb, np.where(feather, 255, 0), glow


def halo(ctx):
    """B3b's halo: a ring of light behind his head in four quarters, the four realms' colours, joined by gold."""
    x, y = plane_xy(ctx)
    r = np.sqrt(x * x + y * y)
    a = np.arctan2(y, x)
    ring = (r > 0.62) & (r < 0.86)
    q = (np.floor((a + math.pi / 4) / (math.pi / 2)) % 4).astype(int)
    col = np.array([rgb_of(REALM[REALM_ORDER[(1 - qq) % 4]]) for qq in q])
    rgb = col * (0.8 + 0.25 * (np.abs(r - 0.74) < 0.05)[:, None])
    joint = ring & (np.abs(np.mod(a + math.pi / 4, math.pi / 2) - math.pi / 4) > math.pi / 4 - 0.12)
    rgb[joint] = GOLD[7]
    spikes = (np.abs(np.mod(a, math.pi / 2)) < 0.08) & (r >= 0.86) & (r < 0.98)
    m = ring | spikes
    rgb[spikes] = GOLD[8]
    return np.clip(rgb, 0, 255), np.where(m, 255, 0), m


SHADERS = {
    "plate": lambda c: plate(c),
    "plate_lace": lambda c: plate(c, lace=True),
    "breastplate": breastplate,
    "plackart": plackart,
    "pauldron": pauldron,
    "haute": haute,
    "lame": lame,
    "cuisse": cuisse,
    "greave": greave,
    "poleyn": poleyn,
    "fan": fan,
    "sabaton": sabaton,
    "cheek": cheek,
    "vambrace": vambrace,
    "gold": lambda c: gold(c),
    "gold_bands": lambda c: gold(c, bands=True),
    "crest": crest,
    "belt": belt,
    "buckle": lambda c: emblem_gold(c, 1.1, 1.0),
    "clasp": lambda c: emblem_gold(c, 0.8, 1.0),
    "mail": mail,
    "gauntlet": gauntlet,
    "helm": helm,
    "visor": visor,
    "crown_band": crown_band,
    "crown_fleurons": crown_fleurons,
    "finial": finial,
    "crown_star": burning_star,
    "star_gem": burning_star,
    "hilt_star": burning_star,
    "tabard": tabard,
    "cape": cape,
    "blade": blade,
    "blade_tip": blade_tip,
    "grip": grip,
    "crossguard": crossguard,
    "pommel": pommel,
    "blade_glow": lambda c: blade_glow(c),
    "blade_glow_tip": lambda c: blade_glow(c, tip=True),
    "wing": wing,
    "halo": halo,
    "gem_elements": gem(REALM["elements"]),
    "gem_ender": gem(REALM["ender"]),
    "gem_stars": gem(REALM["stars"]),
    "gem_void": gem(REALM["void"]),
}
