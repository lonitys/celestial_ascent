"""B3a: the Zenith's textures (deterministic).

Writes (under the mod's assets):
  textures/block/zenith_stone.png             the throne's floor: pale gold-white polished stone, a faint tile seam, two gold flecks
  textures/block/zenith_seam_stone.png        the same stone with a dark crack across it (where the islands will part)
  textures/block/zenith_bricks.png            four courses of pale gold bricks in dark mortar
  textures/block/zenith_lamp_<realm>.png      a gate lamp, dark: its realm's colour dimmed behind a gold frame
  textures/block/zenith_lamp_<realm>_on.png   the same lamp lit: its realm's colour bright, white at the middle
  textures/item/zenith_sigil.png              a gold seal ring, the four realms' gems set into it, a crown of four points on night
  textures/item/spark_of_the_first.png        a four-pointed star, white-hot at its heart, warm gold to amber at its tips
Run from tools/art: python gen_zenith.py
"""
import math

from common import N4, Canvas, disc_mask, light_dot, mix, outline, ring_depth, tile_noise

PALE = ['#5c5240', '#8a7d5e', '#b4a67e', '#d2c49a', '#e8dcb4', '#f8f0d4']   # dark .. light
GOLD = ['#5a3c0c', '#8a6216', '#b88a24', '#e0b23a', '#f6d674', '#fff2c0']
MORTAR = '#241d12'
REALMS = {'elements': '#4fc3f7', 'ender': '#3ddc97', 'stars': '#fff2c0', 'void': '#9a5cff'}   # as zenith/Realm

# The two item sprites are drawn as the mod's other endgame items (the Ascension Seal, the Aster coins, the Trial Star):
# centred on pixel (7, 7), lit from the upper left, a 1-px dark outline.
SEAL_GOLD = ['#4a2e06', '#7a520e', '#a8761a', '#d29e2a', '#efc140', '#ffe07a', '#fff4c4']   # the seal's, dark .. light
SEAL_EDGE = ('#3a2008', '#241204')   # the outline: upper left, lower right
NIGHT = ['#0c0820', '#150f30', '#1f1844']   # the sigil's field, the Zenith's night: in the rim's shadow .. lit
# The crown on the sigil's field: four points, one per realm, its left lit, its band in shadow.
CROWN = [
    "Y.Y.Y.G",
    "YYYLLGG",
    "YLLLLGG",
    "BBBBBBB",
]
CROWN_TONES = {'Y': SEAL_GOLD[6], 'L': SEAL_GOLD[5], 'G': SEAL_GOLD[3], 'B': SEAL_GOLD[2]}
# Each realm's gem in the ring on its gate's side, north up: its upper left pixel, width and height (oval along the ring).
SIGIL_GEMS = {'stars': (6, 1, 3, 2), 'ender': (12, 6, 2, 3), 'elements': (6, 12, 3, 2), 'void': (1, 6, 2, 3)}
STARS_GEM_SHADE = '#cdb27a'   # the Stars' cream gem shades toward gold, not grey
SPARK = ['#ffffff', '#fff6d6', '#ffe58a', '#ffc845', '#f29a1e', '#c8640e']   # white-hot .. amber
SPARK_EDGE = ('#8a3c06', '#5c2404')   # the spark's outline: upper left, lower right


def zenith_stone(seed=61):
    """Pale polished stone: calm noise between three tones, a darker seam along the top and left edge, its lit bevel, two gold flecks."""
    cv = Canvas()
    n = tile_noise(16, 16, 4, seed=seed, octaves=2)
    for y in range(16):
        for x in range(16):
            v = n[y, x]
            cv.put(x, y, PALE[4] if v > 0.68 else PALE[3] if v > 0.32 else PALE[2])
    for i in range(16):
        cv.put(i, 0, PALE[1])
        cv.put(0, i, PALE[1])
    for i in range(1, 16):
        cv.put(i, 1, PALE[5] if i % 5 else PALE[4])
        cv.put(1, i, PALE[5] if i % 5 else PALE[4])
    cv.put(6, 9, GOLD[4])
    cv.put(12, 5, GOLD[3])
    return cv


def zenith_seam_stone():
    """The stone with a dark crack from the left edge to the right, wandering one pixel, lit on its lower lip."""
    cv = zenith_stone(seed=67)
    ys = [7, 7, 8, 8, 8, 9, 9, 8, 8, 7, 7, 7, 8, 9, 9, 8]
    for x, y in enumerate(ys):
        cv.put(x, y, PALE[0])
        cv.put(x, y + 1, PALE[5])
    return cv


def zenith_bricks():
    """Four courses of bricks, 8 wide and offset by half a brick each course, in dark mortar; each lit on its top and left."""
    cv = Canvas(fill=MORTAR)
    n = tile_noise(16, 16, 8, seed=71)
    for course in range(4):
        y0 = course * 4
        off = 4 if course % 2 else 0
        for b in range(3):
            x0 = b * 8 - off
            for y in range(y0, y0 + 3):
                for xx in range(x0, x0 + 7):
                    x = xx % 16
                    if y == y0 or xx == x0:
                        col = PALE[4]
                    elif y == y0 + 2 or xx == x0 + 6:
                        col = PALE[1]
                    else:
                        col = PALE[3] if n[y, x] > 0.5 else PALE[2]
                    cv.put(x, y, col)
    return cv


def zenith_lamp(realm, lit):
    """A gold frame two pixels wide round a 12-pixel panel of the realm's colour: lit, white at the middle fading to the
    colour; dark, the colour mixed far towards black."""
    colour = REALMS[realm]
    cv = Canvas(fill=GOLD[1])
    for i in range(16):
        cv.put(i, 0, GOLD[3])
        cv.put(0, i, GOLD[3])
        cv.put(i, 15, GOLD[0])
        cv.put(15, i, GOLD[0])
    for y in range(2, 14):
        for x in range(2, 14):
            d = max(abs(x - 7.5), abs(y - 7.5)) / 6.0
            if lit:
                cv.put(x, y, mix('#ffffff', colour, min(1.0, d * 1.3)))
            else:
                cv.put(x, y, mix(colour, '#000000', 0.7 + 0.1 * d))
    return cv


def zenith_sigil():
    """The Zenith Sigil: a gold seal ring, a disc of radius 7.4 round pixel (7, 7) in rings of erosion depth: the 1-px
    outline dark; the raised rim lit from the upper left; the inner wall shadowed there and lit lower right; inside, a
    recessed field of the Zenith's night (in the rim's shadow at its upper left) with a gold crown of four points. The
    four realms' gems are set into the ring on their gates' sides, north up (Stars north, Ender east, Elements south,
    Void west), each in a dark bezel, lit on its upper left pixel and shaded on its lower right."""
    cv = Canvas()
    c = 7
    disc = disc_mask(16, 16, c, c, 7.4)
    depth = ring_depth(disc)
    for y in range(16):
        for x in range(16):
            if not disc[y, x]:
                continue
            d, lit = depth[y, x], light_dot(x - c, y - c)
            if d == 0:
                col = SEAL_EDGE[0] if lit > 0.35 else SEAL_EDGE[1]
            elif d == 1:
                col = (SEAL_GOLD[6] if lit > 0.75 else SEAL_GOLD[5] if lit > 0.2 else SEAL_GOLD[4] if lit > -0.4
                       else SEAL_GOLD[3] if lit > -0.85 else SEAL_GOLD[2])
            elif d == 2:
                col = SEAL_GOLD[2] if lit > 0.3 else SEAL_GOLD[3] if lit > -0.5 else SEAL_GOLD[4]
            else:
                shadowed = lit > 0.2 and math.hypot(x - c, y - c) > 2.5
                col = NIGHT[0] if shadowed else NIGHT[1] if lit > -0.4 else NIGHT[2]
            cv.put(x, y, col)
    for j, row in enumerate(CROWN):
        for i, ch in enumerate(row):
            if ch != '.':
                cv.put(4 + i, 6 + j, CROWN_TONES[ch])
    for realm, (gx, gy, w, h) in SIGIL_GEMS.items():
        for x in range(gx - 1, gx + w + 1):
            for y in range(gy - 1, gy + h + 1):
                inside = gx <= x < gx + w and gy <= y < gy + h
                corner = x in (gx - 1, gx + w) and y in (gy - 1, gy + h)
                if not inside and not corner:
                    cv.put(x, y, SEAL_EDGE[1])
        base = REALMS[realm]
        light = '#ffffff' if realm == 'stars' else mix(base, '#ffffff', 0.55)
        shade = STARS_GEM_SHADE if realm == 'stars' else mix(base, '#000000', 0.35)
        for x in range(gx, gx + w):
            for y in range(gy, gy + h):
                cv.put(x, y, light if (x, y) == (gx, gy) else shade if (x, y) == (gx + w - 1, gy + h - 1) else base)
    return cv


def spark_of_the_first():
    """The Spark of the First: a four-pointed star round pixel (7, 7), its sides drawn in (|dx|^0.65 + |dy|^0.65 <=
    6^0.65), white-hot at its heart and warmer toward its tips: pale gold, gold, amber. Off the ridges, each arm's upper
    or left half is a tone lighter and the other half a tone darker (lit from the upper left). A dark amber outline makes
    it read on light backgrounds too; there is no halo (a translucent glow only greys over dark ones). Beside it, two small
    sparks in realm colours: the Elements' blue upper right, the Void's violet lower left."""
    cv = Canvas()
    for y in range(15):
        for x in range(15):
            dx, dy = x - 7, y - 7
            if abs(dx) ** 0.65 + abs(dy) ** 0.65 > 6 ** 0.65 + 1e-9:
                continue
            d = math.hypot(dx, dy)
            k = 0 if d <= 1.6 else 1 if d < 2.4 else 2 if d < 3.4 else 3 if d < 4.6 else 4
            if dx and dy:
                lit = dx < 0 if abs(dy) >= abs(dx) else dy < 0
                k = max(0, k - 1) if lit else min(len(SPARK) - 1, k + 1)
            elif d > 1.6 and (dx < 0 or dy < 0) and k >= 2:
                k -= 1   # the upper and left arms' ridges, a touch lighter
            cv.put(x, y, SPARK[k])
    outline(cv, SPARK_EDGE[0], SPARK_EDGE[1])
    for (x, y), realm in (((13, 2), 'elements'), ((2, 12), 'void')):
        cv.put(x, y, '#ffffff')
        for ex, ey in N4:
            cv.put(x + ex, y + ey, mix('#ffffff', REALMS[realm], 0.6))
    return cv


if __name__ == '__main__':
    zenith_stone().save('textures/block/zenith_stone.png')
    zenith_seam_stone().save('textures/block/zenith_seam_stone.png')
    zenith_bricks().save('textures/block/zenith_bricks.png')
    for realm in REALMS:
        zenith_lamp(realm, False).save('textures/block/zenith_lamp_%s.png' % realm)
        zenith_lamp(realm, True).save('textures/block/zenith_lamp_%s_on.png' % realm)
    zenith_sigil().save('textures/item/zenith_sigil.png')
    spark_of_the_first().save('textures/item/spark_of_the_first.png')
    print('wrote the Zenith textures')
