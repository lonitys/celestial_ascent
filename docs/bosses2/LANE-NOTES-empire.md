# Lane notes: Empire and Abyss

The Empire and Abyss lane converts the Sentinel Construct, the Ender Colossus and the Void Sovereign to Bosses 2.0
(worktree `C:\modwork\ca_feature\bosses2-empire`, branch `feature/bosses-2-empire`). One section per boss; the
coordinator merges them in phase 3.

## Sentinel Construct

Stage a (mechanics, minion, texts, tests) is done; stage b (the full animation set, the strict check, timed death and
intro effects, the full showcase tour) is still to come. Code: `empire/SentinelConstruct.java`,
`empire/ShieldDrone.java`, `test/SentinelConstructTests.java`, `tools/art/bosses/shield_drone.py`.

### Moveset and numbers

Damage stays within its 1.x range: single hits 9 to 12, the laser's 3.5 every 4 ticks (the pylons' 4 sits at the
bottom of it, as the arena's chip damage). Windows are windup / active / recovery in ticks.

| Attack | Stages | Windows | Range | Cooldown | Weight | Damage | What it does |
|---|---|---|---|---|---|---|---|
| `laser` | 1-3 | 12 / 22 / 12 | 3-24 | 70 | 12 | 3.5 every 4 ticks | a thin sight line follows the target through the windup; the firing beam turns toward it at 2.5 degrees a tick (a running player outpaces it close up), stops at the first block |
| `stomp` | 1-3 | 16 / 4 / 12 | 0-4.5 | 60 | 12 | 12 | circle 4.5, push 1.3 |
| `sweep_laser` (new) | 1-3 | 16 / 20 / 14 | 0-12 | 140 | 9 | 10, once | front half circle (cone 90 degrees, reach 13); an ankle-high beam turns through it, 9 degrees a tick |
| `mortar_salvo` (new) | 1-3 | 14 / 41 / 12 | 5-24 | 160 | 9 | 10 per shell | 6 shells, one every 4 ticks, each lands 20 ticks after its launch on its own circle (2.5); the first at each enemy in reach (up to three) right on it, the rest up to 3.5 blocks around |
| `tracking_laser` (new, anti-air) | 1-3 | 12 / 6 / 12 | 0-40 | 120 | 10 | 9 + grounded | the sight locks on to the flier, the beam strikes on the impact (line of sight and reach needed) |
| `charge` (gap closer) | 2-3 | 10 / 14 / 14 | 5-22 | 80 | 10 | 12, once each | the line it will run shows in the windup; it dashes 1.4 blocks a tick, up to 19 blocks (1.5 past its target), never past the home leash |
| `shield_drones` (new) | 2-3 | 16 / 6 / 12 | 0-24 | 700 | 8 | none | calls two Shield Drones, linked to its shield |
| `overload` (ult) | 3 | 20 / 60 / 16 | 0-12 | 320 | 9 | 9, once | circle 12.5; the ankle-high beam turns once all the way round (6 degrees a tick) |
| `self_repair` (new) | 3 | 10 / 80 / 14 | 0-24 | 600 | 7 | none | heals 10 % of its max health over the 80 ACTIVE ticks; only below 90 % health |

Combo `siege_protocol` (stage 2 on): charge, stomp, sweep_laser; weight 10, cooldown 400, range 5-18. No link skips
its windup.

Minion: Shield Drone, 0.75 x 0.75 blocks, 20 health, armour 2, flying speed 0.55, a 4-damage zap (the framework's swing,
impact on tick 9 of 18). Two arrive with stage 2, three with stage 3 (cap 4), as for every boss.

### What I decided where the spec was open

- **Anti-air** ("laser tracks fliers, plus grounded"): a separate attack, `tracking_laser`, since an `antiAir()` attack
  must be gated on `airborne` exactly (rule 4.9) and the plain laser must stay a ground move. That makes nine attacks,
  the spec's eight plus the anti-air move (as the Frost Titan's volley).
- **The laser has no ground zone.** It is a tracked beam, not an area attack: its warning is the thin sight line during
  the windup (and the eye's pose), then the beam itself. It lags a moving target (2.5 degrees a tick), so moving or
  cover answer it.
- **Low beams** (`sweep_laser`, `overload`): a horizontal blade 0.7 blocks above the Construct's feet, 0.3 thick. A
  creature whose feet are above its top (a jump) is missed, so is one with a block between the beam's pivot (the
  Construct's centre at that height) and it (cover). Each creature is hit once per run. "Jump or duck behind cover"
  reads as jump it, or be behind cover. Visually the beam runs from the eye down to ankle height 2.2 blocks out, then
  along the ground to its reach or the first block. The overload now also stops at cover (1.x: jump only).
- **Shield:** only the drones `shield_drones` calls are linked; stage-change drones fight on their own. Linked drones
  orbit at the Construct's chest height, 3.4 blocks out, tethered to it, and do not attack. While one lives, every hit
  that does not bypass invulnerability glances off (no damage, no poise, no ranged evidence; a clang and sparks). The
  spec says "until they are destroyed"; I added a cap: the shield fails after 600 ticks even if a drone lives (a drone
  stuck where no one can reach it must not make the fight unwinnable). The drones then stay as ordinary fighters.
  `shield_drones` needs room under the minion cap, minions on in the config, and no minor boss.
- **Self repair:** "15 % of max health in damage" is counted as health lost to damage since the repair began, healing
  counted back, in shares of max health (max health follows the players around). Breaking it aborts it and staggers
  the Construct through the new `staggerNow()`, also within the poise lockout (like an ultimate). Ordinary poise (6 %
  in 3 s) still staggers it first when the lockout allows.
- **Pylons:** four, 9 blocks out on the diagonals around where the Construct stands as stage 2 begins (stage 3 for
  one that skips stage 2), each three purpur pillars under an end rod, rising row by row during the scene (tag
  `pylons`, with the fight). Every 80 ticks outside scenes each pylon shows a warning circle (3.5) at its foot for
  20 ticks, then zaps every enemy still inside (4, a short beam from its end rod). The end rod is the emitter: break
  it and that pylon stops (the hint says so). Stage 3 raises broken pylons again. A pylon the arena refuses becomes a
  marked spot (a small steady circle renewed each cycle) that zaps the same way. A zap never lands during a scene. A
  minor boss (the Ender Colossus's guard) raises none: the arena is its master's.
- **No-ground fallbacks** (rule 4.8): a pylon column needs ground within 8 blocks (else that pylon is left out); a
  mortar shell over no ground lands at the height of the creature it was aimed at.
- **Hiding:** `breakCover` (the laser burns through, an arena edit), teleport when refused. It is a war machine with a
  laser, not a blinker.
- **Its effects never touch its own drones** (rule 4.12): every per-entity loop uses `enemiesIn`.

### Framework additions (shared files touched)

| File | Change | Why |
|---|---|---|
| `boss/CelestialBoss.java` | `arenaZone(t, color, ticks)` (and a private `ownedZone` overload with an explicit owner); `staggerNow()` | a pylon's warning made from `passiveTick` while an attack runs would belong to that attack and vanish if it is cut; self_repair's break must stagger within the lockout (`stagger()` is private) |
| `core/Fx.java` | `beam(...)`, `aimBeam(...)` | lasers, tethers and zaps as full-bright displays re-aimed every tick |
| `client/Showcase.java` | `sentinelShots()` and its helpers, one call in `build()` | the lane's shots |
| `client/ContentClient.java`, `empire/Empire.java` | the drone's renderer, entity type and attributes | registration |
| `datagen/LangGen.java`, `LangGenDe.java` | only `sentinelConstruct()` (the drone's name is there too) | texts |
| `datagen/EntityLootGen.java` | one empty loot line for the drone | every monster type needs a table |
| `tools/art/bosses/bosslib.py` | a `SPIN_WRAP` entry for the drone's rune circle | the circle spins: blends must not spin it back |
| `tools/art/bosses/validate.py` | `MINIONS`, `check_minion`, `check_minion_anims`; `check_geo` takes an optional cube range | the minion contract, ported from the titans' validator (guide section 9). The Stars lane may port it too: keep one copy in the merge |
| `tools/art/timings/sentinel_construct.json` | rewritten | the new moveset (the other files rewrite to the same content) |

### Borrowed clips (stage a)

| Attack | Plays |
|---|---|
| `sweep_laser` | `attack.laser` (36 ticks; the attack lasts 50) |
| `overload` | `attack.laser` (as in 1.x; 36 of 96 ticks) |
| `tracking_laser` | `attack.laser` (36 of 30) |
| `mortar_salvo` | `attack.stomp` (28 of 67) |
| `shield_drones` | `attack.stomp` (28 of 34) |
| `self_repair` | `attack.stomp` (28 of 104) |

The 1.x clips of `laser` (36), `stomp` (28) and `charge` (26) stay until stage b although their attacks are now 46, 32
and 38 ticks long (the base loop takes over after the clip; `fullAnimationSet()` is false, so nothing checks lengths).

### Showcase (stage a)

`Showcase.sentinelShots()`, run with `-PshowcaseOnly='boss2_(sentinel_construct|minion_shield_drone).*'`:
- every attack frozen 2 ticks before its impact (its zone) and after it (`_t<k>`: the sight line and the beam, the sweep
  at two angles, the shells in flight and landing, the dash, the drones on their orbit, the overload a quarter and
  two thirds round, the repair's sparks); the shot step puts the Construct's other attacks on cooldown, so a frame
  past the forced attack's end shows only what it left;
- `_arena_before`, `_arena_phase2` (pylons risen during the scene), `_arena_during` (the zap warnings out),
  `_arena_after` (matches before), `_stage2` (from in front: the pylons stand clear of the Construct under the card);
- `boss2_minion_shield_drone` (close up), `_shield` (two linked drones and their tethers), `_spawn`, `_death`.

### Gotchas

- **Low beams and the GameTest floor:** a boss sunk into the floor (helper y 1) puts the beam's pivot inside the stone,
  where every cover ray hits at once. Tests of the low beams stand the Construct on the floor (y 2).
- **Max health rescales with the players around** (on the first AI tick, then every 100 ticks): compare shares of max
  health across ticks, never absolute health (self_repair and its test).
- **The AI picks a gap closer by itself** at its first free tick (the initial global cooldown is 40) when it is off
  cooldown and in range. An AI rule test must send its evidence before that, or the rule finds it on cooldown and
  raises the ward.
- **Rebuilding part of a column:** `LineWall.raise` skips a column whose bottom block is not free, so a pylon with only
  its end rod broken is rebuilt row by row (`rebuildPylon`).
- **A flying minion** needs `FLYING_SPEED`, `FlyingMoveControl(.., hoversInPlace)` and `setNoGravity(true)` in its
  constructor, and gravity back as it dies (its wreck drops).
- **Showcase cameras:** `tp` places the feet; the eye is 1.62 higher. Small minions need the feet well below them.
- **Unfreeze in every setup step:** a filtered run can reach a step straight after a frozen attack shot (`/tick
  freeze`); without `tick unfreeze` the next shots freeze too (a killed drone stayed on its first, red-tinted frame).
  The minion steps unfreeze now.
- **Frozen frames past an attack's end** show whatever the boss's AI started next on the stand: idle its other attacks
  first.
