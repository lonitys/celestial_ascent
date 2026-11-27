# Stars lane notes (Astral Seraph, Nebula Leviathan, Sun Herald)

Notes of the Stars lane for the phase-3 merge: per boss, what was decided where the spec was open, every shared file
touched and why, and the gotchas. The lane guide (`docs/bosses2/LANE-GUIDE.md`) is the manual; these notes only add.

## Astral Seraph

Stage a (mechanics, minion, texts, tests) is done; stage b (the full animation set, the full showcase tour) is still to
come. Code: `stars/AstralSeraph.java`, `stars/CrystalWarden.java`, `test/AstralSeraphTests.java`; art
`tools/art/bosses/crystal_warden.py`; timings `tools/art/timings/astral_seraph.json`.

### Moveset, numbers and timings

Damage stays in the seraph's 1.x range: single hits 9 (wing gust) to 18 (dive). The seraph had no damage over time in
1.x, so none of its new moves has any: the feather storm is three volleys of single hits, the radiant wells strike once
every 2 s.

| Attack | Stages | Windup / active / recovery | Damage | Range, cooldown, weight | What happens |
|---|---|---|---|---|---|
| `light_lances` | 1-3 | 16 / 22 / 16 | 16 per lance | 0-40, 80, 13 | 5 waves 5 ticks apart, one lance per enemy player (and the target) where it will be in 10 ticks; a circle (r 1.8) fills while the crystal falls (14 ticks); wave 0 lands on the impact |
| `wing_gust` | 1-3 | 14 / 4 / 14 | 9 + push 2.2 | 0-16, 70, 11 | a cone (32 degrees, 16 long) on the ground under it toward the target |
| `dive` | 1-3, gap closer | 16 / 10 / 16 | 18, once | 4-30, 90, 11 | rears up (6 ticks), swoops to the strip's start (there on the impact), skims along it 8 segments of 1.25 blocks, one a tick; the strip starts 2 blocks short of the target; `when(isEnemy)` |
| `halo_disc` | 1-3 | 14 / 20 / 14 | 11 out, 11 back | 4-20, 100, 11 | a lane 16 long from 2 blocks in front of it; the disc flies out 8 ticks, hangs 3, back 8; hits within 1.6 of the disc on the lane, once each way; the lane a channel while it flies |
| `radiant_nova` | 2-3 | 20 / 28 / 16 | 14 | 0-24, 160, 10 | a ring (band 0.9) from under it races out 0.9 blocks a tick to 24; it hits only within 1 block of the ground (jump it) |
| `feather_storm` | 2-3 | 14 / 14 / 16 | 9 per volley | 0-16, 110, 10 | a cone (28 degrees, 14 long), three volleys 6 ticks apart, the cone a channel |
| `crystal_wardens` | 2-3 | 16 / 4 / 14 | - | 0-40, 600, 6 | two Crystal Wardens; `when` minions are on and fewer than 3 are alive (the cap of 4 holds anyway) |
| `judgement_beam` | 3 | 18 / 42 / 16 | 12 per strike | 0-32, 140, 10 | six strikes 8 ticks apart; each strike's circle (r 1.6) appears where the target stands 16 ticks before it lands |
| `crystal_choir` | 3, ultimate | 18 / 6 / 14 | 12 burst (ultimate) | 0-30, 600, 9 | 3 star crystals on pedestals of starlit starstone 9 blocks round it (timed, tagged arena edits); each heals 1.5 % of its health a second; after 300 ticks the unbroken ones burst (reach 4, zones 40 ticks before) |

Combo `falling_light`: `dive` -> `wing_gust` -> `light_lances`, stage 2 and 3, weight 9, cooldown 400, range 4-30. No link
skips its windup (no `_chain` clips).

Arena: as stage 2 begins, 3 crystal pillars rise round the ground under it (radius 8, tried at 6.5 and 9.5 too), 120
degrees apart, a row every 3 ticks: two rows of starstone bricks, starlit starstone, a star crystal on top. Each pillar
is its own tag (`seraph_pillar_0..2`), standing with the fight. While any pillar keeps its crystal, the seraph takes 70 %
of the damage. A pillar without its crystal crumbles (its edits end) within half a second.

### Decisions where the spec was open

- **No variant.** The spec's Seraph entry names none (only the Frost Titan's does), and its nine moves are within the 8-10
  the spec asks for.
- **The combo runs from stage 2** (the spec gives no stage): in stage 1 the seraph has its three links but nothing else of
  weight, and a combo there would make stage 1 harder than the rest.
- **"While a pillar stands"** means while its crystal stands: the crystal (hardness 1.5, breakable by hand, in reach from
  the ground: it sits 3 blocks up) is the part players break, and the rest of the pillar then crumbles. Breaking the
  starstone under it pops the crystal too.
- **The 30 % less damage comes after the 8 % cap** (in `actuallyHurt`), so a capped hit is reduced too.
- **Without arena edits** a refused pillar is a radiant well (a `Hazard`, radius 2.5, 400 ticks, strikes 9 every 40
  ticks), which never strikes during the stage change's scene (rule 4.6) and does not shield the seraph: there is
  nothing to break, so nothing can end a shield. A refused choir crystal is a well too (steady zone, Glowing for whoever
  stands in it), with no healing, and it bursts with the others.
- **The Crystal Warden floats** in look and in fall (no fall damage, no steps, its loop is `fly`), but moves on ground
  paths like every minion: `BossMinion` has no flight AI, and a flying minion that can strand itself over the void is
  worse than one that hovers a hand above the floor. It rams for 6 and weakens (Weakness I, 3 s): a warden saps
  strength. 30 health.
- **"Air: chases fliers"**: a flying target (gliding, flying, or more than 6 blocks above the ground) makes it fly faster
  (0.9 instead of 0.45), closer (orbit 4 instead of 9) and level with it (1.5 above instead of 6). It has no anti-air
  move, and the flying rule never asks a flying boss.
- **Hiding**: it blinks next to the hidden target (the default teleport: it is a creature of light, it does not smash
  walls) and, if its wing gust can start, blows the target out of cover with it (`startAttackInternal`).
- **Rule 4.8, no ground**: zones are placed on the ground under a point looked for from the height of whom the attack
  aims at (`lowGround(p, refY)`: the seraph flies 6 blocks over the ground it strikes); with no ground there, the zone lies
  at that creature's height.
- **Rule 4.12**: its effects never hit its own minions (the default, `enemiesIn`).
- **Lances aim at the attack's target too**, not only at players: in the showcase (an armour stand) and against a mob
  that took its aggro the lances still fall where they should.
- **The choir's crystals stand on pedestals** (starlit starstone): a lone crystal block was too small to read as an
  ultimate's target in the showcase. Breaking the pedestal pops the crystal too.
- **The halo disc** is three thin gold plates turned 30 degrees apart (a twelve-pointed sun disc with a glowing rim),
  spinning; a single plate read as a gold block. **Blade feathers** are flat gold blades, not rods.
- **The judgement beam is warm gold** (yellow stained glass, full bright, a glowing outline in the seraph's colour), not
  a white rod (the user dislikes white rods and flashes).

### Framework additions and shared files touched

No framework class changed (`boss/*`, `core/Fx`). Shared files, all additive:

| File | Change | Why |
|---|---|---|
| `stars/Stars.java` | `CRYSTAL_WARDEN` entity type and its attributes appended | the minion's registration (guide section 1: append) |
| `client/ContentClient.java` | the warden's `MinionRenderer` line | its renderer |
| `datagen/EntityLootGen.java` | one empty loot table line | every monster type needs one (`EntityLootGen.java:63`) |
| `datagen/LangGen.java`, `LangGenDe.java` | only `astralSeraph()`: the warden's name, four hints | texts (then `runData`) |
| `tools/art/bosses/validate.py` | `MINIONS` and `check_minion` (the bosses family's minion contract) | guide section 9: the first lane in ports the titans' minion check; the Empire lane may add theirs to the same dict |
| `client/Showcase.java` | `seraphShots()` and its helpers, one call after `frostShots()` | the showcase |
| `test/AstralSeraphTests.java` | new | the seraph's tests (owned) |

The `-PwriteTimings` run rewrote every timings file, but only `astral_seraph.json` changed in content (the others only
in line endings, put back).

### Borrowed clips (stage a)

`fullAnimationSet()` stays false; the seraph's 1.x clips stay until stage b. Borrowed for the new attacks:

| Attack (ticks) | Plays (clip ticks) |
|---|---|
| `halo_disc` (48) | `attack.wing_gust` (30) |
| `feather_storm` (44) | `attack.wing_gust` (30) |
| `crystal_wardens` (34) | `attack.radiant_nova` (50) |
| `judgement_beam` (76) | `attack.light_lances` (40) |
| `crystal_choir` (38) | `attack.radiant_nova` (50), as in 1.x |

The old attacks keep their own 1.x clips, now shorter than the retimed attacks: `light_lances` 40 of 54, `wing_gust` 30
of 32, `dive` 30 of 42, `radiant_nova` 50 of 64 (stage b replaces them all). For stage b: the halo bone should vanish
(scale) while `halo_disc` flies, and come back on the catch.

### Gotchas

- **NeoForge's `actuallyHurt` ignores the amount it is passed**: the health loss is read from the damage container
  (`damageContainers.peek().getNewDamage()`). A reduction must change the container (`setNewDamage`). The port pass must
  redo this on loaders without containers.
- **A scripted flight must not be `mobile()`**: `FlyingBoss` keeps steering toward its orbit during a mobile attack and
  blends that into the attack's movement. The dive is a locked attack that moves itself with `move(MoverType.SELF, ...)`
  each tick (velocity zero): exact path, no drift into the recovery (which must hold still).
- **A flying boss in GameTests** stands on the floor (helper y 2) with no AI until the forced attack: with AI and a target
  it flies off at once to circle the target, off the floor. Tests that let it fly keep the target in the floor's middle.
- **No static `BlockState` of a mod block in a boss class**: the class may load before the block registry; read it
  lazily (`crystal()`).
- **Amethyst-cluster blocks as arena edits**: `set` does not check that a block can survive, and its flags send no
  neighbour updates. The star crystals always go on a full block placed first in the same group (the pillar's starlit
  starstone, the choir's pedestal), over sturdy ground (`freeSpot`).
- **`arena().positions(tag)` drops a broken block**, which is how "a pillar stands" is read (also after a reload). A pillar
  still rising looks broken (no crystal yet): `pillarsRising` keeps the crumble check off until it is up.
- **A hazard started in `onPhaseChange` pulses during the scene**: guard its pulses with `inScene()` (rule 4.6).
- **`AiRuleTests.flyingBossChasesInstead`** still holds (no grounding, air timer 0) with the faster chase.
