"""B2a: the Ascension items and the trophy's block textures (deterministic).

Writes (under the mod's assets):
  textures/item/ascension_seal.png             a gold seal: embossed rim, a pale eight-point star
  textures/item/ascension_splitter.png         the splitter's white glints (layer0, untinted)
  textures/item/ascension_splitter_crystal.png its faceted crystal shard in greys (layer1, tinted with the boss's colour)
  textures/block/ascension_trophy_plinth.png   the trophy pedestal's starstone: base, foot and cap
  textures/block/ascension_trophy_column.png   its fluted starstone column
  textures/block/ascension_trophy_frame.png    its rim and band in greys (tinted bronze, silver, gold or starlight)
Run from tools/art: python gen_ascension.py
"""
import math
import random

from common import N4, Canvas, light_dot, outline

GOLD = ['#4a2e06', '#7a520e', '#a8761a', '#d29e2a', '#efc140', '#ffe07a', '#fff4c4']   # dark .. light
COIN_EDGE = ('#3a2008', '#241204')   # upper left, lower right
STAR_INK = '#5a3808'                 # the star's engraved outline
STAR_TONES = {'A': '#ffffff', 'B': '#e2eeff', 'C': '#b0c8ec', 'D': '#7f96c8'}
# Eight points: four long ones reaching into the rim, four short diagonal ones. Lit from the upper left:
# A the ridges and the centre, B the lit faces, C the half-lit ones, D the shaded ones.
STAR = [
    ".....A.....",
    ".....A.....",
    "..B.BAD.C..",
    "...BBADC...",
    "..BBAACBB..",
    "BAAAAACCCCC",
    "..DDCCDDD..",
    "...CBCDD...",
    "..C.BCD.D..",
    ".....C.....",
    ".....C.....",
]

def seal():
    """A gold coin with a dark edge, a raised rim (lit upper left), an inner groove (shadowed upper left, lit lower
    right) round a recessed field, and the star with its engraved outline on top. Centred on pixel (7, 7), so every
    point ends in a single pixel."""
    cv = Canvas()
    c = 7
    for y in range(16):
        for x in range(16):
            dx, dy = x - c, y - c
            r = math.hypot(dx, dy)
            if r > 7.3:
                continue
            lit = light_dot(dx, dy)
            if r > 6.4:
                col = COIN_EDGE[0] if lit > -0.2 else COIN_EDGE[1]
            elif r > 5.4:
                col = GOLD[6] if lit > 0.8 else GOLD[5] if lit > 0.1 else GOLD[4] if lit > -0.6 else GOLD[3]
            elif r > 4.6:
                col = GOLD[1] if lit > -0.2 else GOLD[3]
            else:
                col = GOLD[2]
            cv.put(x, y, col)
    h = len(STAR) // 2
    star = {(c + i - h, c + j - h): STAR_TONES[ch]
            for j, row in enumerate(STAR) for i, ch in enumerate(row) if ch != '.'}
    for (x, y) in star:
        for dx, dy in N4:
            p = (x + dx, y + dy)
            if p not in star and math.hypot(p[0] - c, p[1] - c) <= 6.4:
                cv.put(p[0], p[1], STAR_INK)
    for (x, y), col in star.items():
        cv.put(x, y, col)
    return cv

# The splitter: a broken crystal shard, its tip to the upper right, its base snapped off in three teeth.
# H the lit ridge, L the lit left face, U the tip's right face, M the front face, D the shaded right face,
# K cracks at the break, W the tip's white glint (untinted, layer0). Greys only, so the boss's colour tints it.
SHARD = [
    "................",
    "................",
    "................",
    "................",
    "..........W.....",
    ".........HU.....",
    "........LHUD....",
    ".......LLHMD....",
    ".......LHMMD....",
    "......LLHMDD....",
    "......LLHMDD....",
    "......LKHMKD....",
    "......L.HM.D....",
    "................",
    "................",
    "................",
]
SHARD_GREYS = {'H': 255, 'L': 208, 'U': 186, 'M': 152, 'D': 104, 'K': 78, 'W': 255}
SHARD_OUTLINE = (62, 40)   # upper left, lower right: dark shades of the boss's colour once tinted
SPARKLE = (3, 4)           # a glint beside the shard: white core (layer0), arms in the boss's colour

def grey(v):
    return (v, v, v, 255)

def splitter():
    base, crystal = Canvas(), Canvas()
    for y, row in enumerate(SHARD):
        assert len(row) == 16, y
        for x, ch in enumerate(row):
            if ch != '.':
                crystal.put(x, y, grey(SHARD_GREYS[ch]))
    outline(crystal, grey(SHARD_OUTLINE[0]), grey(SHARD_OUTLINE[1]))
    for y, row in enumerate(SHARD):
        for x, ch in enumerate(row):
            if ch == 'W':   # stays white whatever the boss's colour
                crystal.put(x, y, (0, 0, 0, 0))
                base.put(x, y, '#ffffff')
    sx, sy = SPARKLE
    base.put(sx, sy, '#ffffff')
    for dx, dy in N4:
        crystal.put(sx + dx, sy + dy, grey(230))
    return base, crystal

# The trophy's pedestal (models/block/ascension_trophy.json): a starstone base with the tier's metal rim on it, a foot, a
# fluted column, the tier's band and the cap the boss stands on. The Fallen Stars' starstone ramp (textures/block/
# starstone.png), dark .. light, and its stars.
STARSTONE = ['#070a1a', '#121a38', '#19234a', '#212e5c', '#2b3a70', '#384a86', '#4a5e9e']
CAP_STARS = {(4, 4): '#d8e6ff', (11, 5): '#a8c4f4', (5, 11): '#a8c4f4', (10, 10): '#e8cc7a', (7, 3): '#a8c4f4'}

def plinth():
    """Polished starstone for the base, the foot and the cap. Row 0: the lit edge that is the foot's and the cap's 1-pixel
    sides. Rows 2..13 (uv 2..14): the foot's and the cap's tops, bevelled (lit north and west), with a few stars round
    the boss's feet. Row 15: the base's 1-pixel sides, in shade under the rim."""
    cv = Canvas()
    rnd = random.Random(7)
    for y in range(16):
        for x in range(16):
            cv.put(x, y, STARSTONE[2 + (rnd.random() < 0.45) - (rnd.random() < 0.12)])
    for x in range(16):
        cv.put(x, 0, STARSTONE[5] if x % 5 else STARSTONE[6])
        cv.put(x, 15, STARSTONE[2] if (x * 7) % 5 else STARSTONE[1])
    for i in range(2, 14):
        cv.put(i, 2, STARSTONE[4])
        cv.put(2, i, STARSTONE[4])
        cv.put(i, 13, STARSTONE[1])
        cv.put(13, i, STARSTONE[1])
    for (x, y), col in CAP_STARS.items():
        cv.put(x, y, col)
    return cv

# Across a column face (uv 3..13): a shaded corner, three flutes (lit ridge, face) between two grooves, a shaded corner.
COLUMN_FLUTES = '...cRFgRFgRFc...'

def column():
    """The fluted starstone column's sides (uv 3..13 x 0..5): three flutes a face, the band's shadow along the top."""
    cv = Canvas()
    tone = {'c': STARSTONE[2], 'R': STARSTONE[5], 'F': STARSTONE[3], 'g': STARSTONE[1], '.': STARSTONE[2]}
    for y in range(16):
        for x, ch in enumerate(COLUMN_FLUTES):
            cv.put(x, y, tone[ch])
    for x in range(16):
        cv.put(x, 0, STARSTONE[1])
    return cv

def frame():
    """The tier's metal in greys (tinted bronze, silver, gold or starlight). Row 0: the polished strip, with seams, that is
    the rim's and the band's 1-pixel sides. The rest: the rim's top (its outer two pixels show round the foot) and the
    band's underside, a bevelled plate lit north and west, with a stud at each corner."""
    cv = Canvas()
    for y in range(16):
        for x in range(16):
            d = min(x, y, 15 - x, 15 - y)
            if d == 0:
                v = 250 if x == 0 or y == 0 else 190
            elif d == 1:
                v = 222
            else:
                v = 178
            cv.put(x, y, grey(v))
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
        cv.put(x, y, grey(255))
    for x in range(16):
        cv.put(x, 0, grey(214 if x % 4 == 0 else 240))
    return cv

if __name__ == '__main__':
    seal().save('textures/item/ascension_seal.png')
    b, c = splitter()
    b.save('textures/item/ascension_splitter.png')
    c.save('textures/item/ascension_splitter_crystal.png')
    plinth().save('textures/block/ascension_trophy_plinth.png')
    column().save('textures/block/ascension_trophy_column.png')
    frame().save('textures/block/ascension_trophy_frame.png')
    print('wrote the six Ascension textures')
