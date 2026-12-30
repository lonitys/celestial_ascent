"""The Celestial Oil's sprite and the Steadfast effect's icon. (The weapons' icons come from their models: weapons3d/build.py.)

Outputs textures/item/celestial_oil.png and textures/mob_effect/steadfast.png.
"""
from common import *


def celestial_oil():
    """A round flask of glowing golden oil with a titan-shard stopper."""
    rows = [
        "................",
        "......ss........",
        ".....sSSs.......",
        "......cc........",
        ".....nGGn.......",
        "......GG........",
        ".....GGGG.......",
        "....GoOOoG......",
        "...GoOYYOoG.....",
        "...GOYWYYOG.....",
        "...GOYYYYOG.....",
        "...GoOYYOoG.....",
        "....GoOOoG......",
        ".....GGGG.......",
        "................",
        "................",
    ]
    pal = {'s': '#6fe0fa', 'S': '#e8fdff', 'c': '#8a6a3c', 'n': '#c8a060', 'G': '#cfe8f4', 'o': '#e89a20',
           'O': '#ffc23c', 'Y': '#ffe070', 'W': '#ffffff'}
    cv = Canvas()
    cv.grid(rows, pal, 4, 0)
    cv.put(9, 9, '#fff8d0')
    outline(cv, '#2a2040', '#1a1430')
    return cv


def steadfast_icon():
    """18x18 effect icon: a gold-rimmed blue shield with a white star, readable at half size."""
    cv = Canvas(18, 18)
    shield = [
        "..................",
        "...YYYYYYYYYYYY...",
        "...YOBBBBBBBBOY...",
        "...YBBBBBBBBBBY...",
        "...YBBBBBBBBBBY...",
        "...YBBBBBBBBBBY...",
        "...YBBBBBBBBBBY...",
        "...YbbbbbbbbbbY...",
        "...YbbbbbbbbbbY...",
        "....YbbbbbbbbY....",
        "....YbbbbbbbbY....",
        ".....YbbbbbbY.....",
        "......YbbbbY......",
        ".......YbbY.......",
        "........YY........",
        "..................",
        "..................",
        "..................",
    ]
    cv.grid(shield, {'Y': '#ffd860', 'O': '#ffe9a0', 'B': '#3060c0', 'b': '#1f3f8a'})
    star = [
        "...W...",
        "...W...",
        "WWWWWWW",
        ".WWWWW.",
        "..WWW..",
        ".WW.WW.",
        "W.....W",
    ]
    cv.grid(star, {'W': '#ffffff'}, 5, 3)
    cv.put(8, 5, '#fff4c0')
    outline(cv, '#3a2408', '#22160a')
    return cv


def main():
    celestial_oil().save('textures/item/celestial_oil.png')
    steadfast_icon().save('textures/mob_effect/steadfast.png')


if __name__ == '__main__':
    main()
