"""B2a: the Ascension items and the trophy's block textures (deterministic).

Writes (under the mod's assets):
  textures/item/ascension_seal.png             a gold seal with a pale star
  textures/item/ascension_splitter.png         the splitter's gold setting (layer0, untinted)
  textures/item/ascension_splitter_crystal.png its crystal in greys (layer1, tinted with the boss's colour)
  textures/block/ascension_trophy_plinth.png   the trophy's dark starstone plinth
  textures/block/ascension_trophy_frame.png    its frame band in greys (tinted bronze, silver, gold or starlight)
Run from tools/art: python gen_ascension.py
"""
import math
import random

from common import Canvas, ramp

GOLD = ramp(['#6b430e', '#b97f22', '#e9c257', '#fff0b3'], 4)
OUTLINE = '#2e1d07'

def seal():
    cv = Canvas()
    for y in range(16):
        for x in range(16):
            dx, dy = x + 0.5 - 8, y + 0.5 - 8
            r = math.hypot(dx, dy)
            if r > 7.0:
                continue
            if r > 6.2:
                cv.put(x, y, OUTLINE)
            elif r > 5.2:
                cv.put(x, y, GOLD[2] if dx + dy < 0 else GOLD[1])
            elif abs(dx) + abs(dy) <= 3.2 or (abs(dx) < 0.9 and abs(dy) < 4.6) or (abs(dy) < 0.9 and abs(dx) < 4.6):
                cv.put(x, y, '#eef7ff' if dx + dy < 0 else '#b8d4f0')
            else:
                cv.put(x, y, GOLD[2] if dx + dy < -2 else GOLD[1] if dx + dy < 3 else GOLD[0])
    return cv

SPLITTER = [
    "................",
    "............cc..",
    "...........cccc.",
    "..........ccccc.",
    ".........ccccc..",
    "........ccccc...",
    ".......ccccc....",
    "......ccccc.....",
    ".....ccccc......",
    "....ccccc.......",
    "...gcccc........",
    "..gggcc.........",
    ".ggggg..........",
    ".gggg...........",
    "..gg............",
    "................",
]

def splitter():
    base, crystal = Canvas(), Canvas()

    def at(x, y):
        return SPLITTER[y][x] if 0 <= x < 16 and 0 <= y < 16 else '.'

    for y in range(16):
        assert len(SPLITTER[y]) == 16, y
        for x in range(16):
            ch = at(x, y)
            edge = any(at(x + dx, y + dy) == '.' for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            if ch == 'g':
                base.put(x, y, OUTLINE if edge else GOLD[2] if x + y < 14 else GOLD[1])
            elif ch == 'c':
                ridge = abs((x + y) - 14) <= 0
                v = 108 if edge else 238 if ridge else 196 if x + y < 14 else 156
                crystal.put(x, y, (v, v, v, 255))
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
