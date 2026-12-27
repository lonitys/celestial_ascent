"""Status effect icons (18x18, like the Steadfast icon in gen_weapons.py): the boss fights' Grounded and the perks' effects.

Outputs textures/mob_effect/grounded.png, the perks' icons of PERK_ICONS (bleeding.png, armor_broken.png) and preview/effects.png (the
icons at 1x and 8x, next to Steadfast, on a dark
and a light background).
"""
import os

from PIL import Image

from common import *


def grounded_icon():
    """Grounded: a heavy amber arrow driving down onto a slab of earth, readable at half size."""
    cv = Canvas(18, 18)
    arrow = [
        "..................",
        ".......LHHD.......",
        ".......LHHD.......",
        ".......LHHD.......",
        ".......LHHD.......",
        ".......LHHD.......",
        ".......LHHD.......",
        "...LLLLLHHDDDDD...",
        "....LHHHHHHHHD....",
        ".....LHHHHHHD.....",
        "......LHHHHD......",
        ".......LHHD.......",
        "........HD........",
    ]
    cv.grid(arrow, {'L': '#ffe2a0', 'H': '#ffb547', 'D': '#d9781e'})
    cv.put(8, 1, '#fff2cc')  # a glint on the shaft's top
    ground = [
        "..TTTTTTTTTTTTTT..",
        "..EEEEEEEEEEEEEE..",
        "...eeeeeeeeeeee...",
    ]
    cv.grid(ground, {'T': '#c39a63', 'E': '#8a5f36', 'e': '#64421f'}, 0, 14)
    # Impact: the earth cracks where the arrow lands.
    cv.put(8, 15, '#3e2812')
    cv.put(9, 15, '#3e2812')
    cv.put(7, 16, '#3e2812')
    cv.put(10, 16, '#3e2812')
    outline(cv, '#3a2408', '#22160a')
    return cv


def bleeding_icon():
    """Bleeding (the sword's Bleed): a deep red drop of blood lit from the upper left, a droplet falling beside it."""
    cv = Canvas(18, 18)
    drop = [
        "..................",
        "......L...........",
        "......M...........",
        ".....LMD..........",
        ".....LMD..........",
        "....LLMMD.........",
        "....LHMMD.........",
        "...LLMMMMD........",
        "...LHMMMMD........",
        "..LHHLMMMMD.......",
        "..LWHLMMMMD.......",
        "..LHLMMMMDD.......",
        "..LLMMMMMDD....L..",
        "..MMMMMMDDS....M..",
        "...MMMMDDS....LMD.",
        "....MDDDS.....MDS.",
        ".....DSS.......S..",
    ]
    cv.grid(drop, {'W': '#ffe0e0', 'H': '#ff7a82', 'L': '#e23744', 'M': '#b8121f', 'D': '#860a15', 'S': '#5c0610'})
    outline(cv, '#3a0508', '#1e0204')
    return cv


def armor_broken_icon():
    """Armor Broken (the battleaxe's Armorbreaker): a grey chestplate split by a dark crack, a chip knocked out of its side, its shards hot."""
    cv = Canvas(18, 18)
    plate = [
        "..................",
        "...HHHH....HHHH...",
        "..HMMMMH..HMMMMH..",
        "..HMMMMMHHMMMMMD..",
        "..HMMMMMMMMMMMMD..",
        "...DMMMMMMMMMMD...",
        "....HMMMMMMMMD....",
        "....HMMMMMMMMD....",
        "....HMMMMMMMMD....",
        "....HMMMMMMMMD....",
        "....HMMMMMMMMD....",
        "....HMMMMMMMMD....",
        "....DMMMMMMMMD....",
        ".....DDDDDDDD.....",
    ]
    cv.grid(plate, {'H': '#dfe3ea', 'M': '#a9afba', 'D': '#6d7380'}, 0, 1)
    for x, y in ((9, 4), (9, 5), (8, 6), (8, 7), (9, 8), (8, 9), (7, 10), (8, 11), (7, 12), (7, 13), (7, 14)):
        cv.put(x, y, '#0d0e11')      # the crack, from the collar through the hem
    for x, y in ((9, 6), (9, 7), (9, 9), (8, 10), (8, 12)):
        cv.put(x, y, '#0d0e11')      # two pixels wide where it gapes, so it reads at 1x
    for x, y in ((8, 4), (8, 5), (7, 8), (6, 10), (6, 12)):
        cv.put(x, y, '#f2f4f7')      # its lit edge
    for x, y in ((12, 10), (12, 11), (11, 11), (12, 12)):
        cv.put(x, y, TRANSPARENT)    # the chip knocked out
    for x, y, c in ((15, 12, '#ffd27a'), (15, 13, '#f08a2c'), (16, 15, '#ffd27a'), (16, 16, '#f08a2c'), (15, 16, '#d0661c')):
        cv.put(x, y, c)              # its shards flying off, hot from the blow
    outline(cv, '#23262d', '#16181c')
    return cv


# The perks' effect icons: (file name, its painter), in the order the preview shows them after Grounded and Steadfast.
PERK_ICONS = [('bleeding', bleeding_icon), ('armor_broken', armor_broken_icon)]


def preview(icons):
    """Each icon at 8x and 1x on a dark and a light background."""
    S = 8
    w = len(icons) * (18 * S + 40) + 20
    sheet = Image.new('RGBA', (w, 2 * (18 * S + 40)), (0, 0, 0, 255))
    for half, bg in enumerate([(34, 36, 46), (198, 198, 204)]):
        y = half * (18 * S + 40)
        sheet.paste(bg + (255,), (0, y, w, y + 18 * S + 40))
        for i, im in enumerate(icons):
            x = 10 + i * (18 * S + 40)
            sheet.alpha_composite(im.resize((18 * S, 18 * S), Image.NEAREST), (x, y + 20))
            sheet.alpha_composite(im, (x + 18 * S + 8, y + 20))
    os.makedirs(PREVIEW, exist_ok=True)
    path = os.path.join(PREVIEW, 'effects.png')
    sheet.save(path)
    return path


def main():
    icon = grounded_icon()
    icon.save('textures/mob_effect/grounded.png')
    perks = [(name, paint()) for name, paint in PERK_ICONS]
    for name, cv in perks:
        cv.save(f'textures/mob_effect/{name}.png')
    steadfast = Image.open(os.path.join(ASSETS, 'textures', 'mob_effect', 'steadfast.png')).convert('RGBA')
    print(preview([icon.pil(), steadfast] + [cv.pil() for _, cv in perks]))


if __name__ == '__main__':
    main()
