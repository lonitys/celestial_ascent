"""The First Ascendant's clips: the 1.x set (idle, walk, phase, death and one clip per attack, the sword arm raised and
lowered) on the knight's bones, until his 2.0 set replaces it. Each attack clip is exactly as long as its attack, read
from his timings file (tools/art/timings/first_ascendant.json, written from ascendant/FirstAscendant.java).

Imported by first_ascendant.py (``clips()``); run that script, not this one.
"""
from animkit import timings
from bosslib import Clip

NAME = "first_ascendant"
# The bones his clips spin on purpose, which animkit.euler.check spares (bosslib.spins_of): none.
SPINS = ()
TICK = 0.05


def attack_seconds():
    """{attack id: its length in seconds}: its windows in FirstAscendant, windup + active + recovery."""
    return {a.id: round(a.duration * TICK, 6) for a in timings.load(NAME).attacks}


def swing(a, period):
    return [(0.0, (a, 0, 0)), (period / 2, (-a, 0, 0)), (period, (a, 0, 0))]


def legacy_base():
    idle = Clip("idle", 2.0, loop=True).pos("body", [(0.0, (0, 0, 0)), (1.0, (0, -0.3, 0)), (2.0, (0, 0, 0))])
    walk = Clip("walk", 1.0, loop=True)
    walk.rot("right_leg", swing(25, 1.0)).rot("left_leg", swing(-25, 1.0))
    walk.rot("right_arm", swing(-20, 1.0)).rot("left_arm", swing(20, 1.0))
    phase = Clip("phase", 3.5)
    for arm in ("right_arm", "left_arm"):
        phase.rot(arm, [(0.0, (0, 0, 0)), (1.0, (-160, 0, 0)), (2.5, (-160, 0, 0)), (3.5, (0, 0, 0))])
    death = Clip("death", 7.0, loop="hold")
    death.rot("body", [(0.0, (0, 0, 0)), (3.0, (25, 0, 0)), (7.0, (25, 0, 0))])
    death.pos("root", [(0.0, (0, 0, 0)), (4.0, (0, 0, 0)), (7.0, (0, -6, 0))])
    return [idle, walk, phase, death]


def legacy_attack(attack, length):
    """The sword arm raised over the first third, held, lowered by the end."""
    c = Clip("attack." + attack, length)
    c.rot("right_arm", [(0.0, (0, 0, 0)), (round(length / 3, 3), (-120, 0, 0)), (round(length - 0.25, 3), (-120, 0, 0)),
                        (length, (0, 0, 0))])
    return c


def clips():
    return legacy_base() + [legacy_attack(a, length) for a, length in attack_seconds().items()]
