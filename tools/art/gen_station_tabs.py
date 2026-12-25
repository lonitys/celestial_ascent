"""C2: the station tabs' art, textures/gui/station_tabs.png (256x256). The five station GUIs stay as they are.

client.StationScreen draws from it at core.station.StationLayout's ART_* places, so keep both in step. Per station, in
StationLayout's THEMES order (titan_forge, imperial_forge, sky_altar, void_infuser, ascension_altar), one row of 24 px:
  u 0    an inactive tab, 56x17 (it stands above the panel's top edge);
  u 56   the active tab, 56x24 (its last 4 rows lie on the panel's top border, its outline, lit trim, gold row and inner
         shadow, and open it under the tab);
  u 112  a socket frame, 18x18 (a slot's bevel with gold corners), the base slot's frame on the overlays too;
and at u 0, v 120 one greyscale gem, 10x10, which the screen tints with a boss's colour. Each station's palette is its
GUI's (wave2/gen_guis.py's THEMES; the Titan Forge's is 'celestial', as tools/art/gen_gui.py's), so a tab reads as part of
its panel. Deterministic (no noise, no random): a rerun writes the same bytes.
python -B tools/art/gen_station_tabs.py
"""
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, 'wave2'))
from gen_guis import THEMES  # noqa: E402  (wave2's w2common puts tools/art on the path for common)
from common import TRANSPARENT, Canvas, mix, ramp  # noqa: E402

STATIONS = [('titan_forge', 'celestial'), ('imperial_forge', 'imperial'), ('sky_altar', 'sky'),
            ('void_infuser', 'void'), ('ascension_altar', 'ascension')]
ROW, TAB_W, OFF_H, ON_H, FRAME = 24, 56, 17, 24, 18
TAB_OFF_U, TAB_ON_U, FRAME_U = 0, 56, 112
OPEN = 4  # the panel's top border: outline, lit trim, gold row, inner shadow
GEM_U, GEM_V = 0, 120
OUT = 'textures/gui/station_tabs.png'

GEM_ROWS = [
    "....##....",
    "...#hh#...",
    "..#hhll#..",
    ".#hhllmm#.",
    "#hhllmmmd#",
    "#hllmmmdd#",
    ".#lmmmdd#.",
    "..#mmdd#..",
    "...#dd#...",
    "....##....",
]
GEM_PAL = {'#': '#505050', 'h': '#ffffff', 'l': '#e6e6e6', 'm': '#c4c4c4', 'd': '#8e8e8e'}


def tab(cv, x0, y0, t, h, active):
    """A tab with cut top corners, an outline and a lit top-left trim; the active one in the panel's own colours, opening
    into the panel through its last four rows (the panel's outline, lit trim, gold row and inner shadow), its walls ending
    in the gold of the panel's trim."""
    w = TAB_W
    body = h - OPEN if active else h
    stops = ramp([t['top'], t['midp']] if active else [mix(t['midp'], t['bot'], 0.5), t['bot']], body)
    for y in range(h):
        c = stops[min(y, body - 1)]
        for x in range(w):
            cv.put(x0 + x, y0 + y, c)
    o = t['outline']
    cv.hline(x0 + 2, x0 + w - 3, y0, o)
    cv.put(x0 + 1, y0 + 1, o)
    cv.put(x0 + w - 2, y0 + 1, o)
    for x, y in ((0, 0), (1, 0), (0, 1), (w - 1, 0), (w - 2, 0), (w - 1, 1)):
        cv.put(x0 + x, y0 + y, TRANSPARENT)
    cv.vline(x0, y0 + 2, y0 + h - 1, o)
    cv.vline(x0 + w - 1, y0 + 2, y0 + h - 1, o)
    hi, sh = (t['hi'], t['sh']) if active else (t['mid'], t['inner_sh'])
    cv.hline(x0 + 2, x0 + w - 3, y0 + 1, hi)
    cv.vline(x0 + 1, y0 + 2, y0 + h - 1, hi)
    cv.vline(x0 + w - 2, y0 + 2, y0 + h - 1, sh)
    if active:
        for y in range(h - OPEN, h):
            cv.hline(x0 + 2, x0 + w - 3, y0 + y, t['top'])
        for y in (h - 2, h - 1):
            cv.put(x0 + 1, y0 + y, t['gold'])
            cv.put(x0 + w - 2, y0 + y, t['gold'])
    else:
        cv.hline(x0 + 1, x0 + w - 2, y0 + h - 1, t['inner_sh'])  # it sits on the panel's outline


def frame(cv, x0, y0, t):
    """A slot's frame as the station GUIs draw theirs (wave2/gen_guis.py Gui.slot), with gold corners."""
    cv.rect(x0, y0, x0 + FRAME - 1, y0 + FRAME - 1, t['slot_in'])
    cv.hline(x0, x0 + FRAME - 2, y0, t['slot_dark'])
    cv.vline(x0, y0, y0 + FRAME - 2, t['slot_dark'])
    cv.hline(x0 + 1, x0 + FRAME - 1, y0 + FRAME - 1, t['slot_light'])
    cv.vline(x0 + FRAME - 1, y0 + 1, y0 + FRAME - 1, t['slot_light'])
    cv.put(x0 + FRAME - 1, y0, t['slot_mid'])
    cv.put(x0, y0 + FRAME - 1, t['slot_mid'])
    for x, y in ((1, 1), (FRAME - 2, 1), (1, FRAME - 2), (FRAME - 2, FRAME - 2)):
        cv.put(x0 + x, y0 + y, t['gold'])


def main():
    cv = Canvas(256, 256)
    for i, (_station, theme) in enumerate(STATIONS):
        t = THEMES[theme]
        v = i * ROW
        tab(cv, TAB_OFF_U, v, t, OFF_H, False)
        tab(cv, TAB_ON_U, v, t, ON_H, True)
        frame(cv, FRAME_U, v, t)
    cv.grid(GEM_ROWS, GEM_PAL, GEM_U, GEM_V)
    print(cv.save(OUT))


if __name__ == '__main__':
    main()
