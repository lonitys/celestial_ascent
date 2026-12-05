"""B2a: the Ascension items and the trophy's block textures (deterministic).

Writes (under the mod's assets):
  textures/item/ascension_seal.png             a gold seal: embossed rim, a pale eight-point star
  textures/item/ascension_splitter.png         the splitter's white glints (layer0, untinted)
  textures/item/ascension_splitter_crystal.png its faceted crystal shard in greys (layer1, tinted with the boss's colour)
  textures/block/ascension_trophy_plinth.png   the trophy's dark starstone plinth
  textures/block/ascension_trophy_frame.png    its frame band in greys (tinted bronze, silver, gold or starlight)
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

def plinth():
    cv = Canvas()
    rnd = random.Random(7)
    for y in range(16):
        for x in range(16):
            v = 44 + rnd.randint(-7, 7) + (6 if y == 0 else -6 if y == 15 else 0)
            cv.put(x, y, (v, v + 3, v + 16, 255))
    return cv

def frame():
    cv = Canvas()
    for y in range(16):
        for x in range(16):
            v = 236 if y % 4 == 0 else 150 if y % 4 == 3 else 205
            if x % 4 == 0:
                v -= 14
            cv.put(x, y, (v, v, v, 255))
    return cv

if __name__ == '__main__':
    seal().save('textures/item/ascension_seal.png')
    b, c = splitter()
    b.save('textures/item/ascension_splitter.png')
    c.save('textures/item/ascension_splitter_crystal.png')
    plinth().save('textures/block/ascension_trophy_plinth.png')
    frame().save('textures/block/ascension_trophy_frame.png')
    print('wrote the five Ascension textures')
