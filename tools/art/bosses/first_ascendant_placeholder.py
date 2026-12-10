"""B3a Task 6: the First Ascendant's placeholder (Tasks 17 to 19 replace it with first_ascendant.py and its clips).

A plain knight of boxes, 50 px tall (his box is 3 blocks), so the boss can be registered, rendered and tested before his
model exists. Writes under the mod's assets:
  geo/entity/first_ascendant.geo.json
  animations/entity/first_ascendant.animation.json   idle, walk, phase, death: the 1.x set every fallback leads to;
                                                     attack.<id> for his attacks (ATTACKS, Task 10 on)
  textures/entity/first_ascendant.png               64 x 64: pale gold plates on dark steel
  textures/entity/first_ascendant_glowmask.png      64 x 64, transparent
Run from tools/art/bosses: python first_ascendant_placeholder.py
"""
import json
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
from common import ASSETS, Canvas  # noqa: E402

STEEL = '#2e323b'
GOLD = '#d8b860'
LIGHT = '#f2d58a'

# name, parent, pivot, cubes as (origin, size, uv); box UV, 64 x 64
BONES = [
    ('root', None, [0, 0, 0], []),
    ('body', 'root', [0, 26, 0], [([-5, 26, -3], [10, 16, 6], [0, 0])]),
    ('head', 'body', [0, 42, 0], [([-4, 42, -4], [8, 8, 8], [32, 0])]),
    ('right_arm', 'body', [-7, 40, 0], [([-9, 26, -2], [4, 15, 4], [0, 22])]),
    ('left_arm', 'body', [7, 40, 0], [([5, 26, -2], [4, 15, 4], [16, 22])]),
    ('right_leg', 'root', [-2.5, 26, 0], [([-5, 0, -2.5], [5, 26, 5], [32, 22])]),
    ('left_leg', 'root', [2.5, 26, 0], [([0, 0, -2.5], [5, 26, 5], [32, 22])]),
]


def geo():
    bones = []
    for name, parent, pivot, cubes in BONES:
        b = {'name': name, 'pivot': pivot}
        if parent:
            b['parent'] = parent
        if cubes:
            b['cubes'] = [{'origin': o, 'size': s, 'uv': uv} for o, s, uv in cubes]
        bones.append(b)
    return {'format_version': '1.12.0', 'minecraft:geometry': [{
        'description': {'identifier': 'geometry.first_ascendant', 'texture_width': 64, 'texture_height': 64,
                        'visible_bounds_width': 3, 'visible_bounds_height': 4, 'visible_bounds_offset': [0, 1.5, 0]},
        'bones': bones}]}


def swing(a, period):
    half = round(period / 2, 3)
    return {'0.0': [a, 0, 0], str(half): [-a, 0, 0], str(float(period)): [a, 0, 0]}


# attack.<id>: length in seconds (each at least its attack: windup + active + recovery ticks / 20), Task 10 on; Tasks 11
# to 14 add their realms' moves; Task 19's first_ascendant_anims.py replaces them all.
ATTACKS = {
    'crown_combo': 2.4,
    'ascendant_lunge': 1.8,
    'verdict': 2.2,
    'riposte_stance': 2.5,
    'elemental_cascade': 2.9,
    'elemental_wave': 1.9,
    'blink_chain': 3.1,
    'imperial_lance': 2.8,
    'starfall': 2.9,
    'star_crescent': 2.3,
    'void_grasp': 3.4,
    'void_rift': 2.0,
}


def attack_clip(length):
    """The sword arm raised over the first third, held, lowered by the end."""
    third = round(length / 3, 3)
    hold = round(length - 0.25, 3)
    return {'animation_length': length,
            'bones': {'right_arm': {'rotation': {'0.0': [0, 0, 0], str(third): [-120, 0, 0], str(hold): [-120, 0, 0],
                                                 str(float(length)): [0, 0, 0]}}}}


def anims():
    clips = {
        'idle': {'loop': True, 'animation_length': 2.0,
                 'bones': {'body': {'position': {'0.0': [0, 0, 0], '1.0': [0, -0.3, 0], '2.0': [0, 0, 0]}}}},
        'walk': {'loop': True, 'animation_length': 1.0,
                 'bones': {'right_leg': {'rotation': swing(25, 1.0)}, 'left_leg': {'rotation': swing(-25, 1.0)},
                           'right_arm': {'rotation': swing(-20, 1.0)}, 'left_arm': {'rotation': swing(20, 1.0)}}},
        'phase': {'animation_length': 3.5,
                  'bones': {'right_arm': {'rotation': {'0.0': [0, 0, 0], '1.0': [-160, 0, 0], '2.5': [-160, 0, 0], '3.5': [0, 0, 0]}},
                            'left_arm': {'rotation': {'0.0': [0, 0, 0], '1.0': [-160, 0, 0], '2.5': [-160, 0, 0], '3.5': [0, 0, 0]}}}},
        'death': {'animation_length': 7.0,
                  'bones': {'body': {'rotation': {'0.0': [0, 0, 0], '3.0': [25, 0, 0], '7.0': [25, 0, 0]}},
                            'root': {'position': {'0.0': [0, 0, 0], '4.0': [0, 0, 0], '7.0': [0, -6, 0]}}}},
    }
    for attack, length in ATTACKS.items():
        clips['attack.' + attack] = attack_clip(length)
    return {'format_version': '1.8.0', 'animations': clips}


def texture():
    """Every cube's box-UV area pale gold with a light top row and a steel outline; the rest dark steel."""
    cv = Canvas(64, 64, fill=STEEL)
    for _, _, _, cubes in BONES:
        for _, (w, hgt, d), (u, v) in cubes:
            for y in range(v, v + d + hgt):
                for x in range(u, u + 2 * (d + w)):
                    edge = y in (v, v + d + hgt - 1) or x in (u, u + 2 * (d + w) - 1)
                    cv.put(x, y, STEEL if edge else LIGHT if y == v + 1 else GOLD)
    return cv


def write_json(rel, data):
    path = os.path.join(ASSETS, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        json.dump(data, f, indent=2)
        f.write('\n')


if __name__ == '__main__':
    write_json('geo/entity/first_ascendant.geo.json', geo())
    write_json('animations/entity/first_ascendant.animation.json', anims())
    texture().save('textures/entity/first_ascendant.png')
    Canvas(64, 64).save('textures/entity/first_ascendant_glowmask.png')
    print('wrote the First Ascendant placeholder')
