"""B2b: the Trial's textures (deterministic).

Writes (under the mod's assets):
  textures/block/trial_stone.png           the arena floor's top: polished night-blue stone, a faint tile seam, three star flecks
  textures/block/trial_bricks.png          the arena's bricks: four courses of night-blue bricks in dark mortar, two gold specks
  textures/block/trial_lamp.png            a lamp of pale gold starlight in a brick frame, a four-point star in its middle
  textures/block/return_beacon_base.png    the beacon's foot and column: dark fluted stone with a gold band
  textures/block/return_beacon_crystal.png its crystal: pale cyan facets, white at the top
  textures/block/trial_altar_side.png      the altar's sides: obsidian-dark stone with a gold seal socket on the body's face
  textures/block/trial_altar_top.png       its top: a gold compass rose (four long points, four short) on dark stone, a seal in each corner
  textures/item/trial_star.png             the Trial Star: an eight-point star of white gold round a violet core, two glints
  textures/block/rush_trophy_titans.png    the Titans' medallion emblem: four gems (frost, tide, storm, magma) round a centre
  textures/block/rush_trophy_empire_abyss.png the Empire & Abyss's: an Ender eye (green iris, slit pupil) on violet
  textures/block/rush_trophy_stars.png     the Stars': three pale stars on night blue
  textures/block/rush_trophy_great.png     the Great Rush's: a great four-point star of white gold on violet
  textures/block/rush_trophy_bezel.png     the medallion's bezel in greys (tinted with the tier's metal), lit upper left
  textures/gui/trial_altar.png             the altar's menu: gen_gui's night-blue panel with gold trim, insets behind the rushes and the two text columns
Run from tools/art: python gen_trial.py
"""
import math

from common import N4, Canvas, light_dot, mix, outline, tile_noise

NIGHT = ['#0b1026', '#141c3e', '#1c2752', '#253366', '#30407c', '#3d4f92', '#5266aa']   # dark .. light
GOLD = ['#5a3c0c', '#8a6216', '#b88a24', '#e0b23a', '#f6d674', '#fff2c0']
OBSIDIAN = ['#07050d', '#110c1c', '#1b142b', '#271e3c', '#352a51']
CYAN = ['#1d4f66', '#2f7f9e', '#58b8d8', '#9fe6f6', '#e6fbff']
VIOLET = ['#2a0f52', '#5b2aa8', '#9a5cff', '#c79bff']
MORTAR = '#070a18'


def trial_stone():
    """Polished night-blue stone: a calm noise between three tones (the floor must read as a floor under a boss), a
    darker seam along the top and left edge (it tiles into 16-pixel flags), its lit bevel inside it, three star flecks."""
    cv = Canvas()
    n = tile_noise(16, 16, 4, seed=31, octaves=2)
    for y in range(16):
        for x in range(16):
            v = n[y, x]
            cv.put(x, y, NIGHT[4] if v > 0.68 else NIGHT[3] if v > 0.32 else NIGHT[2])
    for i in range(16):
        cv.put(i, 0, NIGHT[1])
        cv.put(0, i, NIGHT[1])
    for i in range(1, 16):
        cv.put(i, 1, NIGHT[5] if i % 5 else NIGHT[4])
        cv.put(1, i, NIGHT[5] if i % 5 else NIGHT[4])
    for (x, y), col in {(5, 6): '#fff4c4', (11, 10): '#d8e6ff', (8, 13): '#a8c4f4'}.items():
        cv.put(x, y, col)
    return cv


def trial_bricks():
    """Four courses of bricks, 8 wide and offset by half a brick each course, in dark mortar; each brick lit on its top
    and left, shaded on its bottom and right, its face a little noisy; two gold specks."""
    cv = Canvas(fill=MORTAR)
    n = tile_noise(16, 16, 8, seed=47)
    for course in range(4):
        y0 = course * 4
        off = 4 if course % 2 else 0
        for b in range(3):
            x0 = b * 8 - off
            for y in range(y0, y0 + 3):
                for xx in range(x0, x0 + 7):
                    x = xx % 16
                    if y == y0 or xx == x0:
                        col = NIGHT[4]
                    elif y == y0 + 2 or xx == x0 + 6:
                        col = NIGHT[1]
                    else:
                        col = NIGHT[3] if n[y, x] > 0.5 else NIGHT[2]
                    cv.put(x, y, col)
    cv.put(3, 1, GOLD[4])
    cv.put(12, 9, GOLD[3])
    return cv


def trial_lamp():
    """A brick-dark frame two pixels wide round a 12-pixel panel of starlight: white at the middle, gold at the edge (a
    radial ramp), a small four-point star in its middle."""
    cv = Canvas(fill=NIGHT[2])
    for i in range(16):
        cv.put(i, 0, NIGHT[4])
        cv.put(0, i, NIGHT[4])
        cv.put(i, 15, NIGHT[1])
        cv.put(15, i, NIGHT[1])
    glow = ['#fffdf2', '#fff2c0', '#f6d674', '#e0b23a']
    for y in range(2, 14):
        for x in range(2, 14):
            d = math.hypot(x - 7.5, y - 7.5) / 8.5
            cv.put(x, y, glow[min(3, int(d * 4))])
    for (x, y) in ((7, 5), (7, 6), (7, 9), (7, 10), (5, 7), (6, 7), (9, 7), (10, 7), (8, 5), (8, 6), (8, 9), (8, 10),
                   (5, 8), (6, 8), (9, 8), (10, 8)):
        cv.put(x, y, '#ffffff')
    return cv


def return_beacon_base():
    """Dark fluted stone (the foot's top and sides, the column's sides): vertical flutes every 3 pixels, lit on their
    left; a gold band across rows 6 and 7 (lit above, shaded below)."""
    cv = Canvas()
    for y in range(16):
        for x in range(16):
            k = x % 3
            cv.put(x, y, NIGHT[3] if k == 0 else NIGHT[2] if k == 1 else NIGHT[1])
    for x in range(16):
        cv.put(x, 6, GOLD[4] if x % 4 else GOLD[5])
        cv.put(x, 7, GOLD[2])
        cv.put(x, 8, NIGHT[0])
    return cv


def return_beacon_crystal():
    """A crystal's facets in pale cyan: diagonal bands lit from the upper left, white along the top rows (it glows)."""
    cv = Canvas()
    for y in range(16):
        for x in range(16):
            band = (x + y) // 3
            col = CYAN[4] if y < 2 else CYAN[3] if band % 3 == 0 else CYAN[2] if band % 3 == 1 else CYAN[1]
            cv.put(x, y, col)
    return cv


def trial_altar_side():
    """Obsidian-dark stone with a little noise, lit along the top slab's edge (row 0) and the base's (row 12), shaded at
    the foot; and in the middle of the body's face (models/block/trial_altar.json: uv rows 4 to 9) a gold socket: a ring
    (lit upper left) round a seal's gold disc, where the four seals of its recipe sit."""
    cv = Canvas()
    n = tile_noise(16, 16, 4, seed=59, octaves=2)
    for y in range(16):
        for x in range(16):
            v = n[y, x]
            cv.put(x, y, OBSIDIAN[3] if v > 0.7 else OBSIDIAN[2] if v > 0.35 else OBSIDIAN[1])
    for x in range(16):
        cv.put(x, 0, OBSIDIAN[4])
        cv.put(x, 12, OBSIDIAN[4] if x % 4 else GOLD[1])
        cv.put(x, 15, OBSIDIAN[0])
    cx, cy = 7.5, 6.5
    for y in range(4, 10):
        for x in range(16):
            r = math.hypot(x - cx, y - cy)
            lit = light_dot(x - cx, y - cy)
            if 2.1 < r <= 3.1:
                cv.put(x, y, GOLD[4] if lit > 0.2 else GOLD[1])
            elif r <= 2.1:
                cv.put(x, y, GOLD[3] if lit > -0.3 else GOLD[2])
    cv.put(7, 5, GOLD[5])
    return cv


def trial_altar_top():
    """Dark stone with a gold compass rose (a lodestone's: four long points to the edges, four short diagonal ones) round a
    violet centre, and a small seal in each corner."""
    cv = Canvas()
    n = tile_noise(16, 16, 4, seed=61)
    for y in range(16):
        for x in range(16):
            cv.put(x, y, OBSIDIAN[2] if n[y, x] > 0.5 else OBSIDIAN[1])
    for i in range(1, 7):
        w = 1 if i > 3 else 2
        for j in range(-w + 1, w):
            for (x, y) in ((7 + j, 7 - i), (8 + j, 8 + i), (7 - i, 8 + j), (8 + i, 7 + j)):
                cv.put(x, y, GOLD[4] if (x + y) % 2 else GOLD[3])
    for i in range(1, 4):
        for (x, y) in ((7 - i, 7 - i), (8 + i, 7 - i), (7 - i, 8 + i), (8 + i, 8 + i)):
            cv.put(x, y, GOLD[2])
    for (x, y) in ((7, 7), (8, 7), (7, 8), (8, 8)):
        cv.put(x, y, VIOLET[2])
    for (x0, y0) in ((1, 1), (13, 1), (1, 13), (13, 13)):
        for dx in range(2):
            for dy in range(2):
                cv.put(x0 + dx, y0 + dy, GOLD[4] if dx == dy == 0 else GOLD[2])
    return cv


# The star, centred on its middle pixel: four long points (6 out) and four short diagonal ones (3 out) round a violet core,
# lit from the upper left: A the ridges facing the light, B the lit faces and the other two ridges, C the half-lit faces,
# D the shaded ones; V the core, W its bright middle.
STAR = [
    "......A......",
    "......A......",
    ".....BAC.....",
    "...B.BAC.C...",
    "....BBACC....",
    "..BBBBVCCCC..",
    "AAAAAVWVBBBBB",
    "..CCCCVDDDD..",
    "....CCBDD....",
    "...C.CBD.D...",
    ".....CBD.....",
    "......B......",
    "......B......",
]
STAR_TONES = {'A': '#ffffff', 'B': '#fff4c4', 'C': '#f6d674', 'D': '#b88a24', 'V': VIOLET[2], 'W': VIOLET[3]}


def trial_star():
    """The Trial Star: an eight-point star of white gold (long points to four sides, short diagonal ones) round a violet
    core, centred on pixel (7, 7), a dark violet outline, and two white glints beside it."""
    cv = Canvas()
    for j, row in enumerate(STAR):
        assert len(row) == 13, j
        for i, ch in enumerate(row):
            if ch != '.':
                cv.put(i + 1, j + 1, STAR_TONES[ch])
    outline(cv, VIOLET[1], VIOLET[0])
    for (x, y) in ((13, 2), (2, 13)):
        cv.put(x, y, '#ffffff')
        for dx, dy in N4:
            cv.put(x + dx, y + dy, mix('#ffffff', VIOLET[3], 0.5))
    return cv


# The rush trophies' medallions (models/block/rush_trophy_base.json): the rush's emblem, 8 x 6 pixels, on a raised plate
# (the face's uv 4..12 x 1..7) in a bezel of the tier's metal (rush_trophy_bezel, tinted like the B2a trophy's frame).
# Lit from the upper left like every Trial texture: a lower-case letter is a lighter tone of its capital.
EMBLEMS = {
    # the four Elemental Titans: their gems round a centre, frost above, tide and storm beside, magma below
    'titans': ([
        "...fF...",
        "...FF...",
        ".tT..sS.",
        ".TT..SS.",
        "...mM...",
        "...MM...",
    ], {'.': NIGHT[1], 'f': '#e2fbff', 'F': '#7fe6f5', 't': '#a8c4ff', 'T': '#4f7cf0', 's': '#fff6b0', 'S': '#f2cf3a',
        'm': '#ffc890', 'M': '#ef7a2a'}),
    # the Empire and the Abyss: the Ender eye of the Colossus and the Void, its green iris round a slit pupil
    'empire_abyss': ([
        "pppppppp",
        "ppwwwwpp",
        "pwEKKewp",
        "pwEKKEwp",
        "ppwwwwpp",
        "pppppppp",
    ], {'p': '#2a1240', 'w': '#d8c8f0', 'E': '#2fbf71', 'e': '#8ff0b4', 'K': '#0b1a12'}),
    # the Fallen Stars: three pale stars on the night sky, each white at its heart
    'stars': ([
        "nYnnnnnn",
        "YWYnnnYn",
        "nYnnnYWY",
        "nnnYnnYn",
        "nnYWYnnn",
        "nnnYnnnn",
    ], {'n': NIGHT[1], 'Y': '#fff4c4', 'W': '#ffffff'}),
    # the Great Rush, all ten: a great star of white gold on violet (its upper left lit), the Trial Star's colours
    'great': ([
        "vvvYCvvv",
        "vvYYCCvv",
        "YYYWWYYY",
        "CCCWWCCC",
        "vvYYCCvv",
        "vvvYCvvv",
    ], {'v': VIOLET[0], 'Y': '#fff4c4', 'C': '#f6d674', 'W': '#ffffff'}),
}


def rush_emblem(key):
    """A medallion's emblem: the 8 x 6 grid at x 4..11, y 1..6 (the plate's face), the rest night stone."""
    rows, pal = EMBLEMS[key]
    cv = Canvas(fill=NIGHT[1])
    assert len(rows) == 6, key
    for j, row in enumerate(rows):
        assert len(row) == 8, (key, j)
        for i, ch in enumerate(row):
            cv.put(4 + i, 1 + j, pal[ch])
    return cv


def grey(v):
    return '#%02x%02x%02x' % (v, v, v)


def rush_bezel():
    """The medallion's bezel in greys (tinted with the tier's metal, as the B2a trophy's frame): the ring the plate leaves
    showing (x 3..12, y 0..7), lit on its top and left edge, shaded on its bottom and right, a bright pixel at its upper
    left corner; mid grey inside, under the plate."""
    cv = Canvas(fill=grey(178))
    for x in range(3, 13):
        cv.put(x, 0, grey(244))
        cv.put(x, 7, grey(140))
    for y in range(1, 7):
        cv.put(3, y, grey(222))
        cv.put(12, y, grey(160))
    cv.put(3, 0, grey(255))
    cv.put(12, 0, grey(206))
    cv.put(3, 7, grey(176))
    cv.put(12, 7, grey(124))
    return cv


def trial_altar_gui():
    """The altar's menu (trial/TrialAltarLayout: 252 x 200 on gen_gui's 256 canvas): gen_gui's panel, a recessed band behind
    the rush buttons, the tier row left clear, two recessed columns side by side for the cost and rewards and the best
    times (each 116 wide text column, from x 8 and x 128, inside its own inset), the row of the running line and the Start
    button left clear, specks."""
    from gen_gui import Gui
    g = Gui(252, 200)
    g.panel()
    g.keep_clear(7, 5, 200, 14)          # the title
    g.inset(5, 15, 246, 63)              # behind the 2 x 2 rush buttons (8..243, 18..61; the chosen one's outline 7..244, 17..62)
    g.keep_clear(7, 65, 245, 81)         # the tier selector (arrows 8..21 and 230..243, 66..79)
    g.inset(5, 85, 125, 161)             # the cost and the rewards (text 8..123, 88..160)
    g.inset(126, 85, 246, 161)           # the best times (text 128..243)
    g.keep_clear(7, 163, 245, 172)       # the line saying a run is going at this altar
    g.keep_clear(7, 173, 245, 195)       # the Start button (8..243, 174..193)
    g.specks(seed=97)
    return g


if __name__ == '__main__':
    trial_stone().save('textures/block/trial_stone.png')
    trial_bricks().save('textures/block/trial_bricks.png')
    trial_lamp().save('textures/block/trial_lamp.png')
    return_beacon_base().save('textures/block/return_beacon_base.png')
    return_beacon_crystal().save('textures/block/return_beacon_crystal.png')
    trial_altar_side().save('textures/block/trial_altar_side.png')
    trial_altar_top().save('textures/block/trial_altar_top.png')
    trial_star().save('textures/item/trial_star.png')
    for key in EMBLEMS:
        rush_emblem(key).save('textures/block/rush_trophy_%s.png' % key)
    rush_bezel().save('textures/block/rush_trophy_bezel.png')
    trial_altar_gui().save('trial_altar')
    print('wrote the Trial textures, the rush emblems and the altar GUI')
