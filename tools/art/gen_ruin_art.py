"""Ruins 2.0 art: the ancient lore tablet (block model + textures) and the frost shardling's guardian look.

The tablet is a weathered dark stone stele on a plinth; its inscription is carved into the north face and glows
through an emissive overlay (lore_tablet_runes), so the runes read in a dark vault. The guardian look is derived from
the shardling's own texture: rimed over, paler and duller (a husk), its glow dimmed to a cold teal.

usage: python gen_ruin_art.py   (from tools/art)
"""
import colorsys
import os

import numpy as np
from PIL import Image

from blockmodel import T, el, emissive, model
from common import ASSETS, Canvas, contact_sheet, rng
from materials import DEEPSLATE, STONE_DARK, bevel, noise_region

SLATE = ['#1d1f26', '#262931', '#30333c', '#3a3e47', '#464a53', '#545861', '#666a72']
MOSS = ['#3d4a2c', '#4f5f35', '#5f7140']
RUNE_DARK = '#15171c'
RUNE_GLOW = ['#7fe9f2', '#b8fbff', '#effeff']


def weathered(seed, pal=SLATE, cracks=4, lichen=3):
    cv = Canvas()
    noise_region(cv, 0, 0, 15, 15, pal[1:6], seed, cells=3, octaves=2, contrast=1.05, dither=0.6)
    r = rng(seed + 7)
    for _ in range(cracks):
        x, y = int(r.integers(0, 16)), int(r.integers(0, 16))
        for i in range(int(r.integers(2, 5))):
            cv.put((x + i) % 16, (y + (i * 2) // 3) % 16, pal[0])
    for _ in range(lichen):
        x, y = int(r.integers(0, 15)), int(r.integers(0, 15))
        cv.put(x, y, MOSS[1])
        cv.put(x + 1, y, MOSS[0])
        cv.put(x, y + 1, MOSS[2])
    return cv


def glyphs(seed):
    """Rune pixels inside the inscription panel (texture x 3..12, y 2..11): three lines of small carved glyphs."""
    r = rng(seed)
    shapes = [
        ["x.", "xx"], ["xx", "x."], ["x.x", ".x."], [".x", "xx"], ["x", "x"], [".x.", "x.x"], ["xx.", ".xx"],
        ["x.x", "xxx"], ["xx", ".x"], ["x..", "xxx"], ["xxx", ".x."],
    ]
    pts = set()
    for line_y in (3, 6, 9):
        x = 3
        while x <= 12:
            g = shapes[int(r.integers(0, len(shapes)))]
            w = len(g[0])
            if x + w - 1 > 12:
                break
            for dy, row in enumerate(g):
                for dx, ch in enumerate(row):
                    if ch == 'x' and line_y + dy <= 11:
                        pts.add((x + dx, line_y + dy))
            x += w + 1
    return pts


def tablet_face():
    cv = weathered(911, cracks=2, lichen=1)
    # the inscription panel (uv 2..13 x 1..12): a raised frame, a smoothed field inside
    bevel(cv, 2, 1, 13, 12, SLATE[6], SLATE[0])
    noise_region(cv, 3, 2, 12, 11, SLATE[2:5], 913, cells=2, octaves=1, contrast=0.7)
    for x, y in glyphs(917):
        cv.put(x, y, RUNE_DARK)
    # a chipped corner and a crack across the panel: it is old
    for x, y in ((12, 2), (11, 2), (12, 3)):
        cv.put(x, y, SLATE[1])
    for x, y in ((4, 10), (5, 10), (6, 11), (7, 11)):
        cv.put(x, y, SLATE[0])
    return cv


def tablet_runes():
    cv = Canvas()
    pts = glyphs(917)
    for x, y in pts:
        # brighter where the stroke is a crossing (more neighbours): the glow pools in the deeper cuts
        n = sum((x + dx, y + dy) in pts for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        cv.put(x, y, RUNE_GLOW[min(2, n // 2 + (1 if n >= 3 else 0))])
    for x, y in ((4, 10), (5, 10)):
        cv.put(x, y, None)
    return cv


def tablet_base():
    cv = weathered(921, pal=STONE_DARK + ['#6a6c74'], cracks=3, lichen=2)
    cv.hline(0, 15, 0, SLATE[6])
    cv.hline(0, 15, 1, SLATE[4])
    cv.hline(0, 15, 15, SLATE[0])
    for x in range(1, 16, 5):
        cv.put(x, 14, SLATE[1])
    return cv


def tablet_model():
    stone, face, base, runes = '#stone', '#face', '#base', '#runes'
    elements = [
        # plinth, with its lip
        el((1, 0, 3), (15, 2, 13), {'all': base}),
        el((2, 2, 4), (14, 3, 12), {'all': base, 'up': stone}),
        # the standing slab: the inscription on its north face
        el((2, 3, 6), (14, 15, 10), {'all': stone, 'north': (face, [2, 1, 14, 13])}),
        # a worn crown, narrower, and a broken-off shoulder on one side
        el((3, 15, 6.5), (12, 16, 9.5), {'all': stone}),
        # the runes' glow, a hair in front of the face
        el((2, 3, 5.98), (14, 15, 5.98), {'north': emissive({'uv': [2, 1, 14, 13], 'texture': runes})}),
    ]
    tex = {'particle': T('lore_tablet_stone'), 'stone': T('lore_tablet_stone'), 'face': T('lore_tablet_face'), 'base': T('lore_tablet_base'),
           'runes': T('lore_tablet_runes')}
    return model('lore_tablet', tex, elements,
                 render_type='cutout')


def guardian_textures():
    """frost_shardling -> frost_shardling_guardian: rimed, paler, duller; the glow dimmed to a cold teal."""
    src = os.path.join(ASSETS, 'textures', 'entity')
    im = np.array(Image.open(os.path.join(src, 'frost_shardling.png')).convert('RGBA')).astype(float)
    out = im.copy()
    r = rng(931)
    h, w = im.shape[:2]
    for y in range(h):
        for x in range(w):
            a = im[y, x, 3]
            if a == 0:
                continue
            hh, ss, vv = colorsys.rgb_to_hsv(*(im[y, x, :3] / 255))
            ss *= 0.4
            vv = 0.25 + vv * 0.7
            hh = (hh * 0.7 + 0.58 * 0.3)
            rr, gg, bb = colorsys.hsv_to_rgb(hh, ss, vv)
            px = np.array([rr, gg, bb]) * 255
            if r.random() < 0.07:  # rime crystals
                px = px * 0.3 + np.array([236, 246, 255]) * 0.7
            out[y, x, :3] = np.clip(px, 0, 255)
    Image.fromarray(out.astype(np.uint8), 'RGBA').save(os.path.join(src, 'frost_shardling_guardian.png'))
    g = np.array(Image.open(os.path.join(src, 'frost_shardling_glowmask.png')).convert('RGBA')).astype(float)
    teal = np.array([120, 220, 210])
    lum = g[:, :, :3].mean(axis=2, keepdims=True) / 255
    g[:, :, :3] = np.clip(teal * lum * 0.75, 0, 255)
    g[:, :, 3] = g[:, :, 3] * 0.85
    Image.fromarray(g.astype(np.uint8), 'RGBA').save(os.path.join(src, 'frost_shardling_guardian_glowmask.png'))
    return Image.fromarray(out.astype(np.uint8), 'RGBA')


TEXTURES = {'lore_tablet_stone': lambda: weathered(901), 'lore_tablet_face': tablet_face, 'lore_tablet_runes': tablet_runes,
            'lore_tablet_base': tablet_base}
MODEL_NAMES = ['lore_tablet']


def main():
    out = []
    for name, fn in TEXTURES.items():
        cv = fn()
        cv.save(f'textures/block/{name}.png')
        out.append((name, cv.pil()))
    tablet_model()
    out.append(('frost_shardling_guardian', guardian_textures().resize((64, 64))))
    print(contact_sheet(out, 'ruin_textures.png', cols=5))
    from model_preview import model_sheet
    print(model_sheet(MODEL_NAMES, 'ruin_models.png', S=11))


if __name__ == '__main__':
    main()
