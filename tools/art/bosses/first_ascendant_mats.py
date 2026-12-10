"""Materials for first_ascendant: the First Ascendant, the knight of the Zenith.

Pale gold plate with gilded edges over dark steel mail, a closed great helm whose eye slit burns pale gold, a hollow
gold crown cut into points and set with four bezel sockets (the realm gems sit in them), a silver longsword whose
fuller burns with the visor, and midnight cloth: a tabard with the four-pointed star of the Ascendant embroidered in
gold, and a long cape sown with stars, torn to ribbons at the hem.

Accent discipline: the plate carries the figure (bevels, a polished band, a cool top light, ambient occlusion); gold
only for the trim, the emblems, the belt, the crown and the hilt; the cloth is the dark ground the plate stands on.
The glowmask holds only the visor slit, the fuller, the heart of the star on his breastplate, the realm gems, the cape's
brightest stars and the hidden parts B3b grows (the halo and the wing feathers)."""
import math

import numpy as np

from bosslib import fbm, hash3, palette, vnoise
from bossfx import bevel, dither, dramp, edge_dist, mix, plane_xy, smoothstep, spec, sramp

TAU = 2 * math.pi

PLATE = palette("#2a1c09", "#4a3311", "#6e4d1b", "#93692a", "#b5873b", "#d1a651", "#e6c26e", "#f2d58a", "#f9e7b4",
                "#fff7e0")
GOLD = palette("#1f1003", "#3a2006", "#5c340b", "#824d12", "#a8671b", "#c88526", "#e0a53b", "#f0c463", "#fbe09a",
               "#fff4d0")
STEEL = palette("#111319", "#1b1e26", "#272b35", "#353a46", "#464c59", "#5a616f", "#727a88", "#8f97a4", "#aeb5c0")
CLOTH = palette("#020309", "#060914", "#0a0f20", "#0f172e", "#16203d", "#1d2a4e", "#263661", "#314374")
VISOR = palette("#6a4914", "#b88a2e", "#f2d58a", "#fff2cc", "#fffdf5")
BLADE = palette("#373c46", "#545b67", "#78808d", "#a0a8b4", "#c6ccd5", "#e4e8ee", "#fafbfd")
SOCKET = palette("#07060a", "#0f0d14", "#18151f", "#24202d")
LEATHER = palette("#140b07", "#22130b", "#331d10", "#472918")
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


def star4(x, y, r, long=1.0):
    """A four-pointed star (the Ascendant's sign) of radius r around (0, 0), its vertical points ``long`` times the
    horizontal: two crossed diamonds, which keep their points at a few texels. Returns (inside, facet): facet is +1 on
    the lit (upper left) half of each point, -1 on the other, for an embossed look."""
    ax, ay = np.abs(x), np.abs(y)
    vert = ax / (0.34 * r) + ay / (r * long) < 1.0
    horiz = ax / r + ay / (0.34 * r) < 1.0
    inside = vert | horiz
    facet = np.where((x < 0) == (y > 0), 1.0, -1.0) * np.where(ax * long > ay, 1.0, -1.0)
    return inside, facet


# =============================================================================== plate

def plate_value(ctx, polish=1.0):
    """The polished plate's ramp position: a bright band near the top of each side face and a dark reflection below it,
    bevels, the top light, a cool specular, ambient occlusion."""
    v = 0.56 + (fbm(ctx.p, 0.4, 2, 31) - 0.5) * 0.06
    if side_face(ctx):
        t = ctx.t
        v = v + polish * (0.26 * np.exp(-((t - 0.2) / 0.14) ** 2) - 0.2 * np.exp(-((t - 0.64) / 0.13) ** 2)
                          + 0.06 * (t > 0.86))
    else:
        v = v + (0.16 if ctx.face == "up" else -0.2)
    return v + bevel(ctx, 2.2, 0.24, 0.24) + tone(ctx, 0.55) + 0.2 * spec(ctx, 8)


def gilded(ctx, v, width=1.0, line=True):
    """Gold edging along a plate's borders (``width`` texels) with a dark engraved line inside it."""
    d = edge_dist(ctx)
    rim = d < width
    rgb = sramp(PLATE, v + dither(ctx, 0.04))
    rgb[rim] = sramp(GOLD, v[rim] + 0.1 + dither(ctx, 0.04)[rim])
    if line and min(ctx.tw, ctx.th) >= 6:
        groove = (d >= width) & (d < width + 1)
        rgb[groove] = sramp(PLATE, v[groove] - 0.24)
    return rgb


def plate(ctx, polish=1.0, edge=1.0, lace=False, emblem=False):
    """Pale gold plate, gilded at its edges. ``lace``: a second, inset gold line on its big faces (the pauldrons' top
    lame, the backplate); ``emblem``: the four-pointed star embossed at the centre of the front face, over a raised
    ridge down the middle (the breastplate)."""
    v = plate_value(ctx, polish)
    rgb = gilded(ctx, v, edge)
    big = min(ctx.tw, ctx.th) >= 8
    if lace and big and ctx.face in ("north", "south", "up", "east", "west"):
        d = edge_dist(ctx)
        inset = (d >= 3) & (d < 4)
        rgb[inset] = sramp(GOLD, v[inset] + 0.04)
    if emblem and ctx.face == "north":
        x, y = face_units(ctx)
        ridge = np.abs(x) < 0.5
        rgb[ridge] = sramp(PLATE, v[ridge] + 0.14 - 0.2 * (x[ridge] > 0))
        y = y - ctx.params.get("emblem_y", 0.3)
        r = ctx.params.get("emblem_r", 2.4)
        inside, facet = star4(x, y, r, 1.3)
        halo = ~inside & star4(x, y, r + 0.6, 1.3)[0]
        rgb[halo] = sramp(PLATE, v[halo] - 0.24)
        rgb[inside] = sramp(GOLD, v[inside] + 0.16 * facet[inside] + 0.08)
        core = np.maximum(np.abs(x), np.abs(y)) < 0.5
        rgb[core] = VISOR[3]
        return rgb, 255, core
    return rgb, 255, no_glow(ctx)


def pauldron(ctx):
    """A shoulder lame: plate, gilded; the largest lame has a second, inset gold line."""
    return plate(ctx, polish=1.0, edge=1.0, lace=ctx.params.get("lace", False))


def gold(ctx, polish=1.0, bands=False):
    """Polished gold (trim, belt plaques, cuffs, the crossguard)."""
    v = 0.56 + (fbm(ctx.p, 0.45, 2, 33) - 0.5) * 0.08
    if side_face(ctx):
        t = ctx.t
        v = v + polish * (0.22 * np.exp(-((t - 0.22) / 0.18) ** 2) - 0.12 * np.exp(-((t - 0.66) / 0.15) ** 2))
    else:
        v = v + (0.12 if ctx.face == "up" else -0.14)
    v = v + bevel(ctx, 2.0, 0.24, 0.22) + tone(ctx) + 0.16 * spec(ctx, 8)
    if bands and side_face(ctx):
        y = (1 - ctx.t) * ctx.th
        v = v - 0.2 * (np.mod(y, 4) < 1) + 0.08 * (np.mod(y - 1, 4) < 1)
    return sramp(GOLD, v + dither(ctx, 0.05)), 255, no_glow(ctx)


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


def buckle(ctx):
    """The belt's buckle: gold, its front set with the four-pointed star."""
    rgb, a, g = gold(ctx)
    if ctx.face == "north":
        x, y = face_units(ctx)
        inside, facet = star4(x, y, 1.1, 0.9)
        rgb[inside] = sramp(GOLD, 0.82 + 0.1 * facet[inside])
        frame = edge_dist(ctx) < 1
        rgb[frame] = GOLD[7]
    return rgb, a, g


# =============================================================================== steel underlayer

def mail(ctx):
    """Dark steel mail: staggered rings (a bright dot over a dark gap each), darkening downwards and in the occlusion."""
    v = 0.5 + (fbm(ctx.p, 0.6, 2, 37) - 0.5) * 0.1 + tone(ctx, 0.6)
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


# =============================================================================== the helm and the crown

def helm(ctx):
    """The great helm's shell: plate, a gilded rim at the crown line and the neck, a raised ridge over the top."""
    v = plate_value(ctx, 0.9)
    rgb = sramp(PLATE, v + dither(ctx, 0.04))
    if side_face(ctx):
        low = ctx.t > 0.88
        rgb[low] = sramp(GOLD, v[low] + 0.04)
        if ctx.face in ("east", "west"):
            # breathing holes on the cheeks: a few dark dots in two short rows
            x, y = face_units(ctx)
            hole = (np.mod(ctx.i, 3) == 1) & ((ctx.j == int(ctx.th * 0.62)) | (ctx.j == int(ctx.th * 0.62) + 2))
            front = ((ctx.s > 0.6) & (ctx.s < 0.9)) if ctx.face == "west" else np.zeros(ctx.N, dtype=bool)
            rgb[hole & front] = SOCKET[3]
    if ctx.face == "up":
        x, _ = face_units(ctx)
        r = np.abs(x) < 0.5
        rgb[r] = sramp(PLATE, v[r] + 0.2)
    return rgb, 255, no_glow(ctx)


def visor(ctx):
    """The helm's face plate: a burning eye slit across it under a gilded brow, a gilded strip down from it."""
    v = plate_value(ctx, 0.8)
    rgb = sramp(PLATE, v + dither(ctx, 0.04))
    glow = no_glow(ctx)
    if ctx.face == "north":
        x, y = face_units(ctx)
        H = ctx.th / 2.0
        yt = H / 2 - y                                   # units below the plate's top edge
        sy = ctx.params.get("slit", 1.0)
        slit = (np.abs(yt - sy) < 0.5) & (np.abs(x) < ctx.tw / 4.0 - 0.6)
        brow = (np.abs(yt - sy + 0.75) < 0.26) & (np.abs(x) < ctx.tw / 4.0 - 0.3)
        rgb[brow] = sramp(GOLD, v[brow] + 0.1)
        strip = (np.abs(x) < 0.5) & (yt > sy + 0.5)
        rgb[strip] = sramp(GOLD, v[strip] + 0.06 * (x[strip] < 0) - 0.02)
        core = slit & (np.abs(yt - sy) < 0.26) & (np.abs(x) < ctx.tw / 4.0 - 1.0)
        rgb[slit] = VISOR[2]
        rgb[core] = VISOR[4]
        glow = slit
    return rgb, 255, glow


# The gem sockets on the band's front, from his right (-x) to his left: Elements, Ender, Stars, Void (model x, units).
SOCKET_X = (-2.85, -0.95, 0.95, 2.85)
SOCKET_Y = 1.25      # above the band's bottom edge
SOCKET_R = 0.78      # the bezel's half width; the stone's is 0.43
CROWN_BAND = 2.5
CROWN_POINTS = {   # (centre along the face, units from its middle; half width at the base; height above the band)
    "north": [(-4.0, 1.0, 1.9), (-2.0, 1.05, 2.6), (0.0, 1.15, 3.4), (2.0, 1.05, 2.6), (4.0, 1.0, 1.9)],
    "south": [(-4.0, 1.0, 1.9), (-2.0, 1.05, 2.4), (0.0, 1.1, 2.8), (2.0, 1.05, 2.4), (4.0, 1.0, 1.9)],
    "side": [(-4.0, 1.0, 1.9), (-2.0, 1.05, 2.4), (0.0, 1.1, 2.8), (2.0, 1.05, 2.4), (4.0, 1.0, 1.9)],
}
BALL_R = 0.55


def crown(ctx):
    """The crown: a hollow gold box. The lower 2.5 units of each side are the band, raised rims above and below; on
    the front four bezels hold the realm stones, dull until their gem is lit (the gem bones sit over them). Above the band
    the sides are cut into points, each topped by a gold ball, the front's above the stones. Top and bottom are open."""
    if ctx.face in ("up", "down"):
        return np.zeros((ctx.N, 3)), 0, no_glow(ctx)
    H = ctx.th / 2.0
    yb = (1 - ctx.t) * H                                  # units above the band's bottom edge
    if ctx.face in ("north", "south"):
        f, W = lp(ctx, 0), ctx.hi[0] - ctx.lo[0]
    else:
        f, W = lp(ctx, 2), ctx.hi[2] - ctx.lo[2]
    xs = (f - 0.5) * W                                    # units from the face's middle, along the cube's own axis
    band = yb < CROWN_BAND
    inside = band.copy()
    v = 0.58 + (fbm(ctx.pw, 0.5, 2, 41) - 0.5) * 0.06 + tone(ctx, 0.35)
    ball = np.zeros(ctx.N, dtype=bool)
    ball_v = np.zeros(ctx.N)
    for cx, hw, hgt in CROWN_POINTS.get(ctx.face, CROWN_POINTS["side"]):
        top = hgt - BALL_R
        h = (yb - CROWN_BAND) / top
        half = hw * np.clip(1 - h, 0, 1) ** 0.9 + 0.1
        dx = xs - cx
        on = (yb >= CROWN_BAND - 0.01) & (h <= 1.0) & (np.abs(dx) <= half)
        inside |= on
        v = np.where(on, v + 0.18 * (dx < -0.1) - 0.1 * (dx > 0.15) + 0.06 * h, v)
        rr = np.sqrt(dx ** 2 + (yb - CROWN_BAND - top) ** 2)
        b = rr < BALL_R
        ball |= b
        ball_v = np.where(b, 0.97 - 0.3 * ((dx > -0.1) | (yb < CROWN_BAND + top - 0.1)), ball_v)
    inside |= ball
    rgb = sramp(GOLD, v + dither(ctx, 0.04))
    rgb[ball] = sramp(GOLD, ball_v[ball])
    rim_t = band & (yb > CROWN_BAND - 0.5)
    rim_b = band & (yb < 0.5)
    mid = band & ~rim_t & ~rim_b
    rgb[rim_t] = sramp(GOLD, v[rim_t] + 0.2)
    rgb[rim_b] = sramp(GOLD, v[rim_b] + 0.06)
    rgb[mid] = sramp(GOLD, v[mid] - 0.1)
    if ctx.face == "north":
        for k, cx in enumerate(SOCKET_X):
            dx, dy = xs - cx, yb - SOCKET_Y
            d = np.maximum(np.abs(dx), np.abs(dy))
            bez = band & (d < SOCKET_R)
            stone = band & (d < SOCKET_R - 0.35)
            rgb[bez] = sramp(GOLD, v[bez] + 0.26 - 0.22 * ((dx[bez] > 0) | (dy[bez] < 0)))
            c = rgb_of(REALM[REALM_ORDER[k]])
            lit = (dx < 0) & (dy > 0)
            rgb[stone] = c * 0.22 + 10 + (c * 0.18 + 18) * lit[stone][:, None]
    return rgb, np.where(inside, 255, 0), no_glow(ctx)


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
    # the emblem
    ey = ctx.params.get("emblem_y", 3.6)
    sx, sy = x, ey - yd
    inside, facet = star4(sx, sy, 2.0, 1.4)
    m = inside
    rgb[m] = sramp(GOLD, 0.62 + 0.08 * facet[m] + 0.04 * fo[m])
    # the hem: a long ragged point with a few notches; a thin gold line follows the cut
    rag = vnoise(np.c_[x * 1.9 + 7, np.zeros(ctx.N), np.zeros(ctx.N)], 1.0, 51)
    point = H - (1.6 + 1.4 * np.abs(x) / (W / 2)) - 0.9 * rag
    notch = (np.abs(np.mod(x + 0.7, 2.3) - 1.15) < 0.32) & (yd > point - 1.0)
    cut = (yd > point) | notch
    edge = ~cut & (yd > point - 0.55)
    rgb[edge] = sramp(GOLD, 0.48 + 0.05 * fo[edge])
    return rgb, np.where(cut, 0, 255), no_glow(ctx)


def cape(ctx):
    """The cape: midnight cloth in deep pleats, a gold border at the shoulders and down its sides, sown with silver stars
    (the brightest glow), the Ascendant's star faded on the back, and torn: long ragged tails at the hem, rents, moth
    holes and frayed sides, each torn edge lighter where the cloth thins.

    params: v0/v1 (the panel's span of the whole cape, 0 at the shoulders, 1 at the hem), total (the cape's length in
    units), pid (panel id: its own tears), side (-1/0/1: the side panels have no star), x0 (the panel's left edge across
    the whole cape, units, for the emblem)."""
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
    # gold border: along the shoulders and down the outer edges of the whole cape
    side = prm.get("side", 0)
    top = (Y > 0.5) & (Y < 1.3)
    rgb[top] = sramp(GOLD, 0.55 + 0.08 * fold[top] - 0.1 * ctx.ao[top])
    if side:
        outer = (ctx.s > 0.86) if side > 0 else (ctx.s < 0.14)
        sb = outer & (Y > 1.3) & (v < 0.9)
        rgb[sb] = sramp(GOLD, 0.48 + 0.08 * fold[sb] - 0.15 * v[sb])
    # the faded star on the back (centre panel only)
    if not side:
        ex, ey = X, Y - prm.get("emblem_at", 9.0)
        inside, facet = star4(ex, ey, 3.6, 1.45)
        ring = (np.abs(np.sqrt(ex * ex + ey * ey) - 2.0) < 0.22) & ~inside
        m = inside | ring
        rgb[m] = mix(rgb[m], sramp(GOLD, 0.45 + 0.08 * facet[m] + 0.06 * fold[m]), 0.75)
    # stars sown on the cloth: small silver ones, a few bright ones that glow
    h = hash3(ctx.i, ctx.j + int(v0 * 997), np.full(ctx.N, pid * 3 + ctx.index), 67)
    star = (h > 0.986) & (v > 0.12)
    bright = (h > 0.9965) & (v > 0.12)
    rgb[star] = np.array([176.0, 186.0, 214.0])
    rgb[bright] = rgb_of(REALM["stars"])
    glow = bright.copy()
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
    # thinning cloth along the torn edges
    near = ~cut & ((v > hem - 0.035) | (holes > hole_thr - 0.035)) & (v > 0.3)
    rgb[near] = sramp(CLOTH, np.full(int(near.sum()), 0.72)) + 8
    return rgb, np.where(cut, 0, 255), glow & ~cut


# =============================================================================== the sword

def blade(ctx):
    """Silver steel: on the flats (north and south) a fuller down the middle that burns pale gold, bright edges; the
    point's faces taper by their own boxes."""
    v = 0.62 + 0.1 * (fbm(ctx.pw * np.array([0.25, 0.04, 0.25]), 1.0, 2, 43) - 0.5) + tone(ctx, 0.3) + 0.12 * spec(ctx, 6)
    rgb = sramp(BLADE, np.clip(v, 0, 1) + dither(ctx, 0.04))
    glow = no_glow(ctx)
    if ctx.face in ("north", "south"):
        edge = (ctx.i == 0) | (ctx.i == ctx.tw - 1)
        rgb[edge] = BLADE[6]
        if ctx.params.get("fuller", True) and ctx.tw >= 4:
            ful = (np.abs(ctx.s - 0.5) < 0.12) & (ctx.t > 0.03)
            rgb[ful] = sramp(VISOR, np.full(int(ful.sum()), 0.5) + 0.25 * (1 - ctx.t[ful]))
            groove = (np.abs(ctx.s - 0.5) >= 0.12) & (np.abs(ctx.s - 0.5) < 0.3)
            rgb[groove] = sramp(BLADE, np.clip(v[groove] - 0.18, 0, 1))
            glow = ful
    return rgb, 255, glow


def grip(ctx):
    """The grip: dark leather wound in a spiral."""
    v = 0.5 + 0.18 * np.sin((ctx.j + ctx.i * 0.7) * TAU / 4) + tone(ctx, 0.4)
    return dramp(LEATHER, v, ctx, 0.5), 255, no_glow(ctx)


# =============================================================================== B3b's parts (hidden in B3a)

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
    "breastplate": lambda c: plate(c, lace=True, emblem=True),
    "pauldron": pauldron,
    "gold": lambda c: gold(c),
    "gold_bands": lambda c: gold(c, bands=True),
    "belt": belt,
    "buckle": buckle,
    "mail": mail,
    "gauntlet": gauntlet,
    "helm": helm,
    "visor": visor,
    "crown": crown,
    "tabard": tabard,
    "cape": cape,
    "blade": blade,
    "grip": grip,
    "wing": wing,
    "halo": halo,
    "gem_elements": gem(REALM["elements"]),
    "gem_ender": gem(REALM["ender"]),
    "gem_stars": gem(REALM["stars"]),
    "gem_void": gem(REALM["void"]),
}
