"""B2b: the Trial's colosseum (data/celestialascent/structure/trial/colosseum.nbt), placed fresh at every run's start
(trial/TrialArena.place). Decision C, relative to the arena's centre C (the air block over the floor's middle):
  floor    a disc of radius 42.5, three blocks thick under C (the fight floor reaches 40.5: 81 across). Its top is Trial
           Stone (natural ground: the Frost Titan freezes it, the Magma Titan cracks it), the two layers under it Trial
           Bricks. Inlays only outside radius 18 (they are no natural ground): a ring of bricks at radius 20, sixteen lamps
           at radius 34, the arrival pad (3 x 3 bricks) at C + (0, -1, 30)
  wall     radius 40.5 to 42.5, 8 high, Trial Bricks, a lamp every 15 degrees on its inner face, 4 up
  barrier  the wall's outer ring (41.5 to 42.5) of barriers from the wall's top to C + 56: no push or flight throws a
           player out sideways
  pillars  8 cover pillars, 3 x 3, at radius 24, 22.5 degrees off the axes (the arrival pad looks at the middle): 6 bricks
           and a lamp
  beacon   the Return Beacon at C + (0, 0, 36)
Nothing else above the floor: 56 blocks clear. Only solid blocks are written (the void is air); TrialArena.place clears
the space over the floor first (radius 40.5, up to C + 12: coordinator answer 11), so a run's leftovers never stay.
trial/TrialArena's constants match these; the GameTest b2b_arena:colosseumgeometry checks the placed result.
Run from tools: python make_trial_arena.py
"""
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, 'ruins'))
from tpl import Tpl  # noqa: E402
import checks  # noqa: E402

FLOOR_R = 40.5
WALL_R = 42.5
WALL_H = 8
CLEAR = 56
PILLAR_R = 24
PILLARS = 8
PILLAR_H = 7
N = 42                 # C's x and z in the template
CY = 3                 # C's y in the template: the floor is y 0 to 2
W = 2 * N + 1          # 85
H = CY + CLEAR + 1     # 60: the barriers' top at CY + 56
STONE = 'celestialascent:trial_stone'
BRICKS = 'celestialascent:trial_bricks'
LAMP = 'celestialascent:trial_lamp'
BEACON = 'celestialascent:return_beacon'


def pillars():
    """The cover pillars' centres (offsets from C), as TrialArena.pillars() computes them (no value lands on .5)."""
    out = []
    for k in range(PILLARS):
        a = math.radians(22.5 + 45 * k)
        out.append((int(round(PILLAR_R * math.cos(a))), int(round(PILLAR_R * math.sin(a)))))
    return out


def floor_lamps():
    """Sixteen lamps in the floor's top at radius 34, 11.25 degrees off the axes."""
    out = set()
    for k in range(16):
        a = math.radians(22.5 * k + 11.25)
        out.add((int(round(34 * math.cos(a))), int(round(34 * math.sin(a)))))
    return out


def build():
    t = Tpl(W, H, W)
    lamps = floor_lamps()
    for dx in range(-N, N + 1):
        for dz in range(-N, N + 1):
            d = math.hypot(dx, dz)
            if d > WALL_R:
                continue
            x, z = dx + N, dz + N
            t.set(x, 0, z, BRICKS)
            t.set(x, 1, z, BRICKS)
            if d <= FLOOR_R:
                top = STONE
                if (dx, dz) in lamps:
                    top = LAMP
                elif 19.5 < d <= 20.5 or (abs(dx) <= 1 and 29 <= dz <= 31):
                    top = BRICKS
                t.set(x, 2, z, top)
                continue
            t.set(x, 2, z, BRICKS)  # the floor under the wall
            inner = d <= FLOOR_R + 1
            ang = math.degrees(math.atan2(dz, dx)) % 15
            for y in range(CY, CY + WALL_H):
                lamp = inner and y == CY + 3 and (ang < 1.5 or ang > 13.5)
                t.set(x, y, z, LAMP if lamp else BRICKS)
            if d > WALL_R - 1:  # the outer ring: barriers up to C + 56
                for y in range(CY + WALL_H, CY + CLEAR + 1):
                    t.set(x, y, z, 'barrier')
    for (px, pz) in pillars():
        for ox in (-1, 0, 1):
            for oz in (-1, 0, 1):
                for y in range(CY, CY + PILLAR_H - 1):
                    t.set(px + ox + N, y, pz + oz + N, BRICKS)
                t.set(px + ox + N, CY + PILLAR_H - 1, pz + oz + N, LAMP)
    t.set(N, CY, N + 36, BEACON)
    return t


if __name__ == '__main__':
    n = build().write('trial/colosseum')
    checks.run()
    print('wrote structure/trial/colosseum.nbt:', n, 'blocks')
