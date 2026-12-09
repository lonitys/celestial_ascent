"""B3a: the Zenith's textures (deterministic).

Writes (under the mod's assets):
  textures/block/zenith_stone.png             the throne's floor: pale gold-white polished stone, a faint tile seam, two gold flecks
  textures/block/zenith_seam_stone.png        the same stone with a dark crack across it (where the islands will part)
  textures/block/zenith_bricks.png            four courses of pale gold bricks in dark mortar
  textures/block/zenith_lamp_<realm>.png      a gate lamp, dark: its realm's colour dimmed behind a gold frame
  textures/block/zenith_lamp_<realm>_on.png   the same lamp lit: its realm's colour bright, white at the middle
  textures/item/zenith_sigil.png              a gold ring with a pale star and the four realms' colours
  textures/item/spark_of_the_first.png        a white-gold four-pointed spark in a soft glow
Run from tools/art: python gen_zenith.py
"""
from common import Canvas, hexc, mix, tile_noise

PALE = ['#5c5240', '#8a7d5e', '#b4a67e', '#d2c49a', '#e8dcb4', '#f8f0d4']   # dark .. light
GOLD = ['#5a3c0c', '#8a6216', '#b88a24', '#e0b23a', '#f6d674', '#fff2c0']
MORTAR = '#241d12'
REALMS = {'elements': '#4fc3f7', 'ender': '#3ddc97', 'stars': '#fff2c0', 'void': '#9a5cff'}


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
    """A gold ring (radius 6.5 to 4.5) with a pale star at its middle and a dot of each realm's colour at its four
    points: south Elements, east Ender, north Stars, west Void (the gates' sides)."""
    cv = Canvas()
    for y in range(16):
        for x in range(16):
            r = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            if 4.5 <= r <= 6.5:
                cv.put(x, y, GOLD[4] if y < 8 else GOLD[2])
    for x, y in [(7, 6), (8, 6), (6, 7), (7, 7), (8, 7), (9, 7), (6, 8), (7, 8), (8, 8), (9, 8), (7, 9), (8, 9)]:
        cv.put(x, y, GOLD[5])
    for realm, (x, y) in {'elements': (7, 14), 'ender': (14, 7), 'stars': (8, 1), 'void': (1, 8)}.items():
        cv.put(x, y, REALMS[realm])
    return cv


def spark_of_the_first():
    """A four-pointed spark, white at its heart, gold toward its tips, in a faint pale glow."""
    cv = Canvas()
    for y in range(16):
        for x in range(16):
            dx, dy = abs(x - 7.5), abs(y - 7.5)
            if min(dx, dy) < 1 and max(dx, dy) < 7:
                cv.put(x, y, '#ffffff' if max(dx, dy) < 2 else GOLD[5] if max(dx, dy) < 4.5 else GOLD[4])
            elif dx + dy < 4:
                cv.put(x, y, GOLD[5])
            elif (dx * dx + dy * dy) ** 0.5 < 5.5:
                cv.put(x, y, hexc(PALE[5], 90))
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
