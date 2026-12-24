"""B3a: the Zenith's throne (data/celestialascent/structure/zenith/throne.nbt), placed fresh at every ascent's start
(zenith/ZenithArena.place). Decision C, relative to the arena's centre C (the air block over the floor's middle):
  floor    a disc of radius 30.5, three blocks thick under C. Its top is Zenith Stone on the seven islands and the gates'
           pillar footprints, Zenith Seam Stone on every other column (the seams B3b breaks); the two layers under it
           Zenith Bricks; the arrival pad (3 x 3 bricks) in the top at C + (0, -1, 20)
  islands  the central one radius 9 round C; six outer ones radius 8 centred 19 from C at 0, 60, ... 300 degrees from
           south towards east (index 1 south ... 4 north ... 6)
  gates    four arches on the rim at south (Elements), east (Ender), north (Stars), west (Void): two pillars 2 x 3
           (tangential 3 and 4 off the axis, radial 28 to 30), 6 high, a lintel at C.y + 6 over tangential -4 to 4 at
           radial 29, its middle the realm's Zenith Lamp (dark)
  dais     7 x 5 bricks at C.y, x -3 to 3, z -24 to -20 (the north island); the throne on it at C + (0, 1, -23): a quartz
           stair seat facing south, quartz slab arms, a brick back three high and a gold block crown
  beacon   the Return Beacon at C + (0, 0, 24)
No walls, no barriers, open sky; nothing over the floor within radius 19. Only solid blocks are written (the void is
air); ZenithArena.place clears the disc up to C + 12 first. zenith/ZenithArena's constants match these; the GameTest
b3a_zenith_world:templatematchesthegeometry checks the placed result.
Run from tools: python make_zenith_arena.py
"""
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, 'ruins'))
from tpl import Tpl  # noqa: E402
import checks  # noqa: E402

# The template, the disc, its islands and gates. Mirrors ZenithArena (Java): change both;
# ZenithWorldTests.templateMatchesTheGeometry fails on drift.
FLOOR_R = 30.5
HALF = 30              # C's x and z in the template
CY = 3                 # C's y in the template: the floor is y 0 to 2
CLEAR = 56
W = 2 * HALF + 1       # 61
H = CY + CLEAR + 1     # 60
CENTRAL_R, OUTER_R, OUTER_D = 9, 8, 19
SEAM, OUTSIDE, GATE = -1, -2, -3
GATE_H = 6
# The pad, dais, throne and beacon relative to C. Mirrors ZenithArena (Java): change both;
# ZenithWorldTests.templateMatchesTheGeometry fails on drift.
PAD = (0, 20)                           # ZenithArena.ARRIVAL_PAD's x, z: 3 x 3 bricks in the floor's top round it
DAIS_X, DAIS_Z = (-3, 3), (-24, -20)    # the dais at C.y, both ends included (the test's dais loop)
THRONE_Z = -23                          # ZenithArena.THRONE (0, 1, -23): the seat; its back and crown one block north
BEACON_Z = 24                           # ZenithArena.BEACON (0, 0, 24)
STONE = 'celestialascent:zenith_stone'
SEAM_STONE = 'celestialascent:zenith_seam_stone'
BRICKS = 'celestialascent:zenith_bricks'
LAMP = 'celestialascent:zenith_lamp'
BEACON = 'celestialascent:return_beacon'
GATES = [('elements', 'south'), ('ender', 'east'), ('stars', 'north'), ('void', 'west')]


def local(side, dx, dz):
    """A column's gate-local (tangential, radial) coordinates, as ZenithArena.local."""
    return {'south': (dx, dz), 'east': (dz, dx), 'north': (dx, -dz), 'west': (dz, -dx)}[side]


def world(side, t, r):
    """The column (dx, dz) at gate-local (t, r), as ZenithArena.gateBlock."""
    return {'south': (t, r), 'east': (r, t), 'north': (t, -r), 'west': (-r, t)}[side]


def gate_footprint(dx, dz):
    for _, side in GATES:
        t, r = local(side, dx, dz)
        if abs(t) in (3, 4) and 28 <= r <= 30:
            return True
    return False


EDGE = 1e-6            # as ZenithArena.EDGE: a column exactly at an outer island's radius belongs to it


def island(dx, dz):
    """As ZenithArena.island: OUTSIDE, GATE, 0 (central), 1 to 6 (outer), else SEAM."""
    d2 = dx * dx + dz * dz
    if d2 > FLOOR_R * FLOOR_R:
        return OUTSIDE
    if gate_footprint(dx, dz):
        return GATE
    if d2 <= CENTRAL_R * CENTRAL_R:
        return 0
    for k in range(6):
        a = math.radians(60 * k)
        ex, ez = dx - OUTER_D * math.sin(a), dz - OUTER_D * math.cos(a)
        if ex * ex + ez * ez <= OUTER_R * OUTER_R + EDGE:
            return k + 1
    return SEAM


def build():
    t = Tpl(W, H, W)
    for dx in range(-HALF, HALF + 1):
        for dz in range(-HALF, HALF + 1):
            k = island(dx, dz)
            if k == OUTSIDE:
                continue
            x, z = dx + HALF, dz + HALF
            t.set(x, 0, z, BRICKS)
            t.set(x, 1, z, BRICKS)
            top = SEAM_STONE if k == SEAM else STONE
            if abs(dx - PAD[0]) <= 1 and abs(dz - PAD[1]) <= 1:  # the arrival pad
                top = BRICKS
            t.set(x, 2, z, top)
    for dx in range(DAIS_X[0], DAIS_X[1] + 1):
        for dz in range(DAIS_Z[0], DAIS_Z[1] + 1):
            t.set(dx + HALF, CY, dz + HALF, BRICKS)
    t.set(HALF, CY + 1, HALF + THRONE_Z, 'quartz_stairs', facing='north', half='bottom')
    t.set(HALF - 1, CY + 1, HALF + THRONE_Z, 'quartz_slab', type='bottom')
    t.set(HALF + 1, CY + 1, HALF + THRONE_Z, 'quartz_slab', type='bottom')
    for y in (1, 2, 3):
        t.set(HALF, CY + y, HALF + THRONE_Z - 1, BRICKS)
    t.set(HALF, CY + 4, HALF + THRONE_Z - 1, 'gold_block')
    for realm, side in GATES:
        for tt in (-4, -3, 3, 4):
            for r in (28, 29, 30):
                dx, dz = world(side, tt, r)
                for y in range(GATE_H):
                    t.set(dx + HALF, CY + y, dz + HALF, BRICKS)
        for tt in range(-4, 5):
            dx, dz = world(side, tt, 29)
            if tt == 0:
                t.set(dx + HALF, CY + GATE_H, dz + HALF, LAMP, realm=realm, lit='false')
            else:
                t.set(dx + HALF, CY + GATE_H, dz + HALF, BRICKS)
    t.set(HALF, CY, HALF + BEACON_Z, BEACON)
    return t


if __name__ == '__main__':
    n = build().write('zenith/throne')
    checks.run()
    print('wrote structure/zenith/throne.nbt:', n, 'blocks')
