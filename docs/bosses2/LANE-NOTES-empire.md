# Lane notes: Empire and Abyss

The Empire and Abyss lane converts the Sentinel Construct, the Ender Colossus and the Void Sovereign to Bosses 2.0
(worktree `C:\modwork\ca_feature\bosses2-empire`, branch `feature/bosses-2-empire`). One section per boss; the
coordinator merges them in phase 3.

## Sentinel Construct

Stage a (mechanics, minion, texts, tests) and stage b (the full animation set, the strict check, timed death and intro
effects, the full showcase tour) are done. Code: `empire/SentinelConstruct.java`, `empire/ShieldDrone.java`,
`test/SentinelConstructTests.java`, `tools/art/bosses/sentinel_construct_anims.py` (every clip),
`tools/art/bosses/sentinel_construct.py` (model and shaders, byte-identical), `tools/art/bosses/shield_drone.py`.

### Moveset and numbers

Damage stays within its 1.x range: single hits 3.5 to 12 (the 1.x laser's 3.5 the weakest, stomp and charge the
strongest). Windows are windup / active / recovery in ticks. Every number here is before the boss damage multiplier
and the player's armour; the effective totals (what actually lands, damage immunity included) are in the next table.

| Attack | Stages | Windows | Range | Cooldown | Weight | Damage | What it does |
|---|---|---|---|---|---|---|---|
| `laser` | 1-3 | 12 / 23 / 12 | 3-24 | 70 | 12 | 5, three times, 11 ticks apart | a thin sight line follows the target through the windup and widens over its last 4 ticks (0.05 to 0.24 wide, a charge sound); the firing beam turns toward it at 2.5 degrees a tick (a running player outpaces it close up), stops at the first block |
| `stomp` | 1-3 | 16 / 4 / 12 | 0-4.5 | 60 | 12 | 12 | circle 4.5, push 1.3 |
| `sweep_laser` (new) | 1-3 | 16 / 20 / 14 | 0-12 | 140 | 9 | 10, once | front half circle (cone 90 degrees, reach 13); an ankle-high beam turns through it, 9 degrees a tick |
| `mortar_salvo` (new) | 1-3 | 14 / 41 / 12 | 5-24 | 160 | 9 | 10 per shell, at most 2 per creature | 6 shells, one every 4 ticks, each lands 20 ticks after its launch on its own circle (2.5); aimed at up to three creatures in reach (the target, other players, then mobs after it or tamed animals), the first at each right on it, the rest up to 3.5 blocks around |
| `tracking_laser` (new, anti-air) | 1-3 | 12 / 6 / 12 | 0-40 | 120 | 10 | 9 + grounded | the sight locks on to the flier (widening as the laser's); the beam strikes on the first ACTIVE tick with line of sight and reach (the grounding holds even if the flier's immunity swallows the damage) |
| `charge` (gap closer) | 2-3 | 10 / 14 / 14 | 5-22 | 80 | 10 | 12, once each | the line it will run shows in the windup; it dashes 1.4 blocks a tick, up to 19 blocks (1.5 past its target), never past the home leash |
| `shield_drones` (new) | 2-3 | 16 / 6 / 12 | 0-24 | 700 | 8 | none | calls two Shield Drones, linked to its shield |
| `overload` (ult) | 3 | 20 / 60 / 16 | 0-12 | 320 | 9 | 9, once | circle 12.5; the ankle-high beam turns once all the way round (6 degrees a tick) |
| `self_repair` (new) | 3 | 10 / 80 / 14 | 0-24 | 600 | 7 | none | kneels; its shoulder plates hover before its chest and beam into its core; heals 10 % of its max health over the 80 ACTIVE ticks; only below 90 % health and never behind its shield |

**Effective totals.** A creature ignores a hit that is no stronger than one it took in the last 10 ticks, and a weaker
second hit only does the difference. So every move lands its designed hits as follows, for one player standing in it:

| Move | Lands | Total |
|---|---|---|
| `laser` | 3 hits, 11 ticks apart (each past the last one's immunity) | 15 |
| `stomp` | 1 | 12 |
| `sweep_laser` | 1 (counted only once it landed: one swallowed by another hit's immunity is tried again while the beam is on the player) | 10 |
| `mortar_salvo` | at most 2 shells, at least 11 ticks apart (a spread salvo: it denies ground; the cap is the salvo's own record, per run) | 20 |
| `tracking_laser` | 1 | 9 |
| `charge` | 1 (counted once it landed, only on the line shown) | 12 |
| `overload` | 1 (as the sweep) | 9 |
| `siege_protocol` | charge, stomp, sweep: each lands (the links are 38 and 32 ticks long) | 34 |
| pylon zap | 1 per pylon cycle (80 ticks) | 4 |
| Shield Drone | 1 per swing (32-tick cycle) | 4 |

In 1.x the laser's "3.5 every 4 ticks" landed only 2 of its 6 hits (7 damage); it now lands all 3 of its hits (15),
still under 1.x's per-tick value (0.65 a tick against 0.88). `GameTest everyLaserHitLands` pins it with the player's
real immunity, `salvoCatchesAPlayerAtMostTwice` the salvo's cap, `sweepHitLandsAfterAnotherHitsImmunity` the retry
(the player stands 1.3 blocks out, where the beam is on it for 5 ticks, and the test checks that a swallowed attempt
happened: `swallowedStrikes()`, a hook on the base's `strike`, which the Construct overrides to count them).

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
  in 3 s) still staggers it first when the lockout allows. It never starts behind the shield, where it could not be
  broken.
- **Mortar salvo:** a spread salvo, not a 60-damage burst: it covers ground around its targets, and one creature takes
  at most 2 of its shells, at least 11 ticks apart, so each lands in full. Before the fix round the player's damage
  immunity capped it the same way by accident; now it is the salvo's own rule. It aims at the target, then other
  players, then mobs that are after it or tamed animals, never a passing cow or villager.
- **Hits count once they land.** The once-per-run moves (sweep, overload, charge) record a creature only when the hit
  landed (`hurt` returned true), so one swallowed by another hit's immunity is tried again while the move is still on
  it. Every per-entity hit also stays inside the zone the attack showed: the sweep's and overload's hits are gated on
  their zone (the beam's widened slice reached 22 degrees past the cone close up), the charge's on its line.
- **Pylons:** four, 9 blocks out on the diagonals around where the Construct stands as stage 2 begins (stage 3 for
  one that skips stage 2), each three purpur pillars under an end rod, rising row by row during the scene (tag
  `pylons`, with the fight). Planned around its home instead when it stands more than 22 blocks from home (pylons
  around it would fall outside the arena's 32-block reach). Every 80 ticks outside scenes each pylon shows a warning circle (3.5) at its foot for
  20 ticks, then zaps every enemy still inside (4, a short beam from its end rod). The end rod is the emitter: break
  it and that pylon stops (the hint says so). Stage 3 raises broken pylons again. A pylon the arena refuses becomes a
  marked spot (a small steady circle renewed each cycle) that zaps the same way. A stage change takes away the warning
  circles still out (they would fill during the scene) and their zaps with them: each zap goes only where its warning
  was shown and not taken away, so no zap lands in a stage change's scene however short the scene is. A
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
| `datagen/LangGen.java`, `LangGenDe.java` | `sentinelConstruct()` (the drone's name is there too); the 1.x overload hint moved out of the shared hint list into it, with a new text (cover stops its beam now) | texts |
| `datagen/EntityLootGen.java` | one empty loot line for the drone | every monster type needs a table |
| `tools/art/bosses/bosslib.py` | a `SPIN_WRAP` entry for the drone's rune circle | the circle spins: blends must not spin it back |
| `tools/art/bosses/validate.py` | `MINIONS`, `check_minion`, `check_minion_anims`; `check_geo` takes an optional cube range | the minion contract, ported from the titans' validator (guide section 9). The Stars lane may port it too: keep one copy in the merge |
| `tools/art/timings/sentinel_construct.json` | rewritten | the new moveset (the other files rewrite to the same content) |

Stage b added (each also in the stage-b report):

| File | Change | Why |
|---|---|---|
| `tools/art/animkit/rig.py` | `BodyLegs`, a `Legs` whose thighs are written in the body's frame; `animkit/test_rig.py` | the Construct's legs hang from "body" (so do the Ender Colossus's, the Void Sovereign's and the Sun Herald's): `Legs` assumes legs hung from the root, and on this model it would swing the feet with the pelvis |
| `tools/art/bosses/validate.py` | head x/y keys allowed in `animkit.clip.Clip.HEAD_FREE` clips (scenes, stagger) | it refused them in every clip; the titans' validator never checked, the bake already refuses them outside those clips. The Stars lane needs the same once it converts a boss |
| `tools/art/bosses/bosslib.py` | `export_anims` writes a converted boss's file compact (its timings say `fullAnimationSet`); every other file stays indented and byte-identical | the 2.0 set bakes to many keys (IK, tremors): 707 KB indented, 245 KB compact, as `titanlib` writes the Frost Titan's |
| `client/Showcase.java` | the full tour in `sentinelShots()` and its helpers (`sentinelIntroShots`, `sentinelSightShot`, `sentinelSceneShots`, `sentinelDeathShots`, `sentinelBlendShots`, `sentinelSequence`, `sentinelLoopShots`), `sentinelAttackShot` with close frames | the lane's shots; no other step changed |
| `boss/CelestialBoss.java` | none (merged from the base: `strike`, which the Construct now overrides) | the Construct's own `strike` became the base's |

### Borrowed clips (stage a; every attack has its own clip since stage b)

| Attack | Plays |
|---|---|
| `sweep_laser` | `attack.laser` (36 ticks; the attack lasts 50) |
| `overload` | `attack.laser` (as in 1.x; 36 of 96 ticks) |
| `tracking_laser` | `attack.laser` (36; the attack lasts 30) |
| `mortar_salvo` | `attack.stomp` (28 of 67) |
| `shield_drones` | `attack.stomp` (28 of 34) |
| `self_repair` | `attack.stomp` (28 of 104) |

The 1.x clips of `laser` (36), `stomp` (28) and `charge` (26) stay until stage b although their attacks are now 47, 32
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

- **Damage immunity eats repeated hits.** A creature ignores any hit within 10 ticks of one at least as strong (and a
  stronger one only does the difference). Hits of one move on one creature must be 11 ticks or more apart, or the
  move must cap them; a once-per-run move counts a hit only when `hurt` returned true. Test it with the player's own
  immunity left alone (heal it, never reset `invulnerableTime`).
- **A salvo aims at the neighbouring tests' players** within 24 blocks: tests that count its shells have a batch of
  their own.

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
  constructor, and gravity back as it dies (its wreck drops); swap the framework's `WaterAvoidingRandomStrollGoal`
  (it walks it down to the ground) for `WaterAvoidingRandomFlyingGoal`.
- **Showcase cameras:** `tp` places the feet; the eye is 1.62 higher. Small minions need the feet well below them.
- **Unfreeze in every setup step:** a filtered run can reach a step straight after a frozen attack shot (`/tick
  freeze`); without `tick unfreeze` the next shots freeze too (a killed drone stayed on its first, red-tinted frame).
  The minion steps unfreeze now.
- **Frozen frames past an attack's end** show whatever the boss's AI started next on the stand: idle its other attacks
  first.

### Animations (stage b)

`sentinel_construct_anims.py` on animkit, after `frost_titan_anims.py`: `TIMINGS`, `CHECK`, `POSE`, `SHEETS`, `legs()`
with the stage pose, `ATTACKS = attacks.Attacks(TIMINGS, stage_base=...)`, `finish(c)` last (the shrug of raised arms).
`fullAnimationSet()` is true; the strict `AnimationTests`, the export's lead check and validate's contract check pass.

| Clip | Ticks | Stage | What it is |
|---|---|---|---|
| `idle`, `idle_p2`, `idle_p3` | 64, 48, 32 (loops) | 1, 2, 3 | a calm hum, the plates bobbing on their rune circles, the eye pulsing → braced, fists up, the plates higher, a slow scan of the torso → crouched and wide, a fine shudder (overheating), the plates jittering, the eye pulsing fast |
| `walk`, `walk_p2`, `walk_p3` | 32, 30, 26 (loops) | 1, 2, 3 | a heavy march → lower, a jolt at each step → crouched, longer strides, arms wide |
| `intro` | 120 | 1 | powered down, slumped, visor shut, plates sunk (0-19); two power surges (8, 14: a jolt, a crack of light at the visor); online at 20 (visor snaps open, the eye blazes, the plates rise); risen by 36; scans left and right (40-80); a guard as its plates spin once round (80-100); settles |
| `phase2` | 70 | 2 | jolted, hunched while the cannons grow, rears up, arms flung down and out, the plates and cannons high, holds shaking, settles into the braced stance |
| `phase3` | 70 | 3 | slammed forward as the rune ring flares, rears up with its arms wide and its plates spinning once round, drops into the crouch, holds, settles |
| `death` (held) | 140 | 1 | rocked; short circuits at 12, 24, 40, 56 break parts loose (the left plate drops onto its shoulder, the right one, the masts snap back, the head jerks); kneels on both knees (fists down beside them), slumps forward onto its fists, the eye dimming; shudders harder; flies apart at 96 (every piece turning, shrinking away by 112) |
| `stagger` | 50 | any | rocked back, sinks onto its right knee with both fists on the ground, head hanging, visor half shut, twitching; pushes back up |
| `phase` | 40 | any | the 1.x clip, kept: the AI's grounding pulse falls back to it |
| `attack.laser` | 47 | 1 | rears back, visor wide, the eye charging, flaring with the sight line (8-11); fires at 12 leaning into the beam, shaking through it |
| `attack.stomp` | 32 | 1 | weight onto the left leg, the right knee hauled high, arms out; stamps at 16 |
| `attack.sweep_laser` | 50 | 1 | crouches, torso turned 80 degrees to its left, aiming low; swings round to its right with the beam (16-35, linear) |
| `attack.mortar_salvo` | 67 | 1 | braced forward, fists planted on the ground, masts tipped back; the masts kick and the body jolts at each launch |
| `attack.tracking_laser` | 30 | 1 | leans back to look up, the eye flaring; strikes at 12 |
| `attack.charge` | 38 | 2 | crouch, right shoulder forward; bursts off at 10 into a shoulder bash, legs pumping; plants |
| `attack.shield_drones` | 34 | 2 | raises its arms wide, masts tipping back; thrusts up at 16 as the drones rise |
| `attack.overload` | 96 | 3 | hunched, arms drawn in over its core, trembling, the eye gathering; bursts open at 20, arms flung wide, braced and shaking through the turn |
| `attack.self_repair` | 104 | 3 | drops onto its right knee, the right fist on the ground; the plates float off to hover before its chest on `REPAIR_*`; kneels, visor half shut, while they beam into its core; the plates go back, it rises |

- **Legs hung from the body:** `animkit.rig.BodyLegs` (new). The flinch stays on `torso` and `head`.
- **The head looks** in every clip but the scenes and the stagger: the torso, the visor plates (open, shut, a crack of
  light) and the eye's scale carry the expression there. There is no neck bone, so a torso lean also tips the look; the
  stage postures lean at most 8 degrees for that reason.
- **The plates float**, so they bob, lift, spin (360 degrees about y, wrapped by bosslib's `SPIN_WRAP`) and even leave
  the shoulders (the repair). Their stage-2 cannons ride on them.
- **Kneeling** (stagger, death, the repair): the foot tips onto its toes (`KNEEL_PITCH` 76) with its ankle 5 up and 7.8
  back, the hip about 7.6 down: the knee just touches the ground (an ankle lower sinks the toes into it).
- **The repair's pose is gameplay:** `SentinelConstruct.REPAIR_RIGHT`/`_LEFT`/`_CORE` (model pixels) are exported as
  points; the clip places the plates' rune circles on them (solved every 2 ticks of the channel) and `repair_check`
  measures the plates and the core on every tick (at most 0.8 off; 0.03 now). Java aims the mending beams at
  `modelPoint(...)` of the same points (the body's yaw, the stage's size).
- **Beats from Java:** the sight lines' `flare` (impact - 4), the sweep's `sweep_end`, the salvo's `launches` and
  `landings`, the charge's `dash_end`, the overload's `turn_end`, the repair's `repair_end`, the laser's `fire_end`, the
  intro's `surges` and `online`, the death's `shorts` and `overload`.
- **Checks:** `python tools/art/animkit/check.py sentinel_construct --stage N`: feet planted (no sink) in every clip but
  the walks and steps; arm-into-trunk overlaps at most about 1.5 units (raised arms, gathered arms, the slump).

### Intro and death effects (stage b)

- **Intro** (`onIntro`, `laterUnlessRemoved` at `sceneTickOf(INTRO, beat)`): a crackle of sparks at its chest on each
  surge, and on coming online (`introOnlineTick()`) a ring of light round its feet and a beacon sound. Small, outside
  the body; also in the veterans' 40-tick intro (online at scene tick 26).
- **Death** (`deathFx` with `DeathBeats`, after `FrostTitan`): sparks as the blow lands; at each short circuit (2 after
  its clip tick) a crackle of sparks and a wisp of smoke where that part breaks loose, just outside the body (the points,
  `DEATH_SHORT_AT`, are where the clip shows each part then: the Construct has knelt about 8 pixels lower by the masts'
  and the head's; exported as `death_short_<part>`, and `short_check` measures the clip on them); at the
  overload (`deathOverloadTick()`) ten pieces of its armour (purpur, obsidian, crying obsidian) fly out, with a burst of
  violet light and sparks. In the plain 80-tick death the clip plays at 1.75 and the effects follow it (tests
  `deathOverloadFollowsTheClip`, `plainDeathOverloadFollowsTheClip`).
- **self_repair** (stage b): two mending beams (`Fx` beams, re-aimed every tick as it turns, a little flicker) from the
  plates into the core, a few sparks where they meet it, a hum every second and a chime when mended; they go on every
  end path (a broken repair drops them: `repairBreaksAndStaggers` checks).

### Showcase (stage b)

`-PshowcaseOnly='(hud_)?boss2_(sentinel_construct|minion_shield_drone).*'`, shots in `run/screenshots/ca_<step>.png`:
`hud_..._intro`, `_intro_de`, `_intro_t<k>`; every attack's wide frames, `_impact` and `_pose_t<k>`; `_laser_sight`
and `_laser_sight_early` (the sight line from the target's own eyes, flared and thin); `_phase2_t<k>`, `_phase3_t<k>`,
`_stagger[_t<k>]`, `_death_1/2/3[_plain]`; `_blend_start_t<k>`, `_blend_end_t<k>`, `_blend_stagger_t<k>`; `_idles`,
`_idle_p1/2/3`, `_walk_p1/2/3`; `_antiair`, `_minion`; `_arena_before/phase2/during/phase3/after`, `_stage2`,
`_stage3`; the drone's shots; `_death_short_masts` and `_death_short_head` (frozen as those sparks fly).
The blend frames' Construct waits without AI, facing the stand, until the forced attack: the frames show only the pose
blend, no turn.

### Gotchas (stage b)

- **Legs under the body need `BodyLegs`:** `Legs` writes each thigh's offset and rotation in the root's frame; under a
  moving body bone that applies the pelvis twice and the feet swing.
- **`-PwriteTimings` rewrites every timings file with LF line endings:** git shows the others as modified with no
  content change (`git diff --stat` is empty for them); check them out again rather than committing them.
- **The bosses' `preview/clips/` is git-ignored now** (72333e9 on the base).
- **`BodyLegs` refuses a rig it would solve wrong:** a thigh not hung straight from the body bone (a hips bone between
  them) or a body bone with a rest rotation fails its constructor.
- **The shared `boss2_anim_attack_long_*` showcase step** used the Sentinel's overload as an attack longer than its clip;
  with its own 96-tick clip it no longer shows one. Another unconverted boss (the Void Sovereign, now that the Colossus is
  converted too) would do until every boss is converted.

### Effects (stage c)

Fx 2.0 effects in `empire/SentinelConstruct.java` (and the tether in `empire/ShieldDrone.java`), with the lane's shared
helpers in `empire/EmpireFx.java` (a run's effects, instant beams, `touches`, beams of void, rifts, projectiles drawn as
a body and a trail); tests in `test/SentinelFxTests.java`, the real stage-3 mix in `test/EmpireFxMixTests.java`, shots in
`Showcase.sentinelFxShots()` (`-PshowcaseOnly='boss2_sentinel_construct_fx_.*'`). Its colour: violet `0xB06BFF`
(`VIOLET`); the mending beams a paler `0xC9B8FF` (`MEND`); the shells' trail and bursts darker (`SHELL_TRAIL` `0x6A30B8`,
`SHELL_FLASH` `0x7A44C4`). Every block display and every vanilla puff is gone (sparks stay as accents); its lasers, low
beams, tethers and mending beams are Fx 2.0 beams and arcs **re-aimed every tick** (`Fx2.Handle.aim`, added in this
stage, see the guide's 3.10 "Added in stage c").

| Move | What it draws |
|---|---|
| `laser` | a thin violet sight line (`SIGHT_GLOW` 0.07) shooting out from its eye along the aim and following it freely; over the last 4 windup ticks a wider flare beam (0.26) swells along it as the line fades; on the impact the firing laser (glow 0.34, core 0.06: a thin white core in a wide violet glow, pulsing) stands at its full reach at once (`INSTANT`: started 6 ticks in the past) and turns after its target at 2.5 degrees a tick; it dies down on the window's last tick (never left standing unaimed); a spark accent where it strikes |
| `tracking_laser` | the same sight line and flare on the flier; the strike a wider beam (0.46) at once, dying down as its window ends |
| `sweep_laser`, `overload` | the low beam: a pulsing violet beam along the ground from its pivot (its centre at `BEAM_HEIGHT`) to its reach or the first block, and a drop from its eye onto it 2.2 blocks out (looks only), both re-aimed to the turn every tick (the clients ease them round between ticks); it dies down on the last ACTIVE tick. The overload's windup: arcs crackling up from the ground round its feet into its core, more and from farther out as the burst comes; its burst a low shell of light at its feet |
| `stomp` | a low shell of violet light swelling over the 4.5 circle and popping, a ring of light along its edge, chunks of ground thrown out, sparks |
| `mortar_salvo` | each shell a ball of its violet light (`SHELL_BODY` 0.32) flying a mortar's arc out of its back onto its circle (`shellPath`: 6 blocks over the straight line at its top, a quarter block more a block across), a dark violet trail behind it (4 ticks of its path), both re-aimed every tick and sent two ticks ahead of the clients' ease (`EmpireFx.Shot`), so it is drawn reaching its spot on the tick it lands; there a darker violet shell over exactly its 2.5 circle, ground chunks and shards (armour pieces tinted crying obsidian), sparks |
| `charge` | a streak of its violet light (glow 0.55) at chest height trailing it from where the ram began (at most 7 behind), re-aimed as it rams and dying down as the ram ends; its feet scrape the ground every other tick (chunks of it kicked out behind, sparks) |
| `shield_drones` | a bubble of violet light round it as the shield comes up, and again (shorter) when a hit glances off; each linked drone's tether a crackling violet arc from the drone to its chest, the Construct's effect, re-aimed as the drone orbits (the arc keeps its crackle and follows: `BoltPainter`), stopped as the drone dies |
| `self_repair` | two pale pulsing mending beams from the plates' rune circles into its core, re-aimed as it turns; broken off, a flash of its light bursting from its core, arcs flung out of it, sparks |
| pylons | a crackle over a pylon's end rod while its warning circle fills; the zap a violet arc to each one struck; as a pylon stands (risen at stage 2, rebuilt at stage 3) an arc from its core to the rod |
| hidden target | the burn: an instant beam from its eye to the cover, sparks there |
| ambient | no vanilla portal squares (`ambientParticle` null): every 37 ticks a short violet arc jumps across its frame |
| stage change | its own burst (`stageBurst`, the framework's ground ring replaced): a low shell of light round its feet, ground chunks thrown out low, arcs from its shoulders to its core and from its core to the ground; nothing over its body (it stands clear above the card) |
| intro | each power surge an arc across its chest, shoulder to shoulder through the core; online: a ring of light running out round its feet and a low shell popping |
| death | each short circuit an arc from the part breaking loose into its core (sparks as accents); the overload a bubble of violet light bursting from its core and its armour plates (debris tinted purpur, obsidian, crying obsidian) flying off and clattering down round it |

**Hits from the drawn shapes.**
- Every hit that reads an effect reads it as it was sent and last aimed: the handle's `spec()` (its seed filled in by
  `BossFx.start`), never the local spec it was made from.
- The low beams hit through `Fx2Hits.beamSweepHits` between the ground beam's spec the tick before and now, so the hit
  is what the ease the clients draw crossed (a fast sweep never jumps a player between two ticks). The zone gate
  (`zone.contains`) and the cover ray from the pivot stay; the hand-rolled yaw slice and the box-height band are gone.
  The old check was a band of plus or minus 0.15 round `BEAM_HEIGHT` (feet above 0.85 cleared it, 0.15 to each side);
  the drawn beam's radius is 0.2 (`Fx2Hits.beamRadius`: core 0.06 and half the glow), so feet above 0.9 clear it and it
  reaches 0.2 to each side. The drop from the eye does not hit (it is over the heads it passes), so a player hugging the
  Construct is still struck by the ground beam under the drop. `SentinelFxTests.sweepHitsWhatItIsDrawnCrossing`.
- The laser's three hits and the tracking strike read `Fx2Hits.beamHits` on the beam as drawn that tick (radius 0.2,
  the 1.x laser's; stopped at the first block).
- The zaps, the stomp, the shells and the charge stay zone hits (the arcs, shells and streak show them). Damage numbers
  and the hazard/blow classes are unchanged.

**Budget** (`EmpireFxMixTests.sentinelStageThreeHolds`: its real running effects after its stage-3 change, pylons risen,
four players, decided at each quality; budgets 70k high): the worst move was the salvo on all four, 19 effects at once
(cap 64), 14.0k high / 8.7k medium / 5.7k low; the overload 7 effects, 5.1k / 3.3k / 2.3k; the self repair 4.7k, the
charge 4.0k, the sweep 2.4k at high.

**Tests** (`SentinelFxTests`): the laser's sight, flare and firing beam (full reach on its first tick, re-aimed after a
player who steps aside, gone when cut); the lasers die down as their windows end; the sweep's hits on the tick the drawn
beam crosses each player, its step a tick; the overload all the way round, a newcomer gets its low beam as aimed now; the
sweep's hits read the handle's spec, seeded, as drawn (`lowHitSpec`); a staggered sweep stops both beams; the shells fly
as balls of light with their trail, drawn reaching their spot by the tick they land; their shells over their circles
with debris; the charge's streak trails it from where the ram began and dies down with it; the tethers follow the drones
and go with a broken one; the stage change's own burst low at its feet; nothing left after the death.
`SentinelConstructTests`' mending-beam, intro-ring and death checks read the Fx 2.0 effects.

**Known limits.**
- The low beam's ground part starts at its pivot inside its legs: from the side a short stretch shows between its feet
  under the drop.
- A beam re-aimed every tick costs one small packet a tick to each tracking player while it runs.
- Its shells of light (the stomp, the shell bursts, the stage burst, the overload's burst) still read as translucent
  lenses with a glowing rim more than as a blast: after the Stars merge they can take `Fx2.RIM` (bit 15, a rim of light,
  clear face-on) and `Fx2.SPREAD` (bit 7, racing out at a steady speed); no new primitive here.
- Its lasers wash out toward white by day: the Stars lane's daylight boost will help after the merge.
- The coordinator unifies daylight at the merge (T2's daytime bolt rim, storm blue, will apply to its violet arcs).

**Shots** (`run/screenshots/ca_boss2_sentinel_construct_fx_*.png`; the look checked on each): `mortar_salvo_t12` and
`_t12_night` (the shells on their arcs with their trails), `mortar_salvo_t23_high`, `mortar_salvo_t30` (overlapping bursts:
no white blocks left), `mortar_salvo_t25_eye_night`, `charge_t6` and `_t6_high` (the streak behind it, the scrape), `charge_t2`,
`self_repair_break_t3` (the flash and arcs), `laser_t3`, `_t3_eye`, `_t3_night`, `tracking_laser_t1` and `_t1_night`. Look
verdict: the shells read as balls of violet energy on a mortar's arc (by day their trails wash toward white), the charge
as a dash with a streak and a scrape, the beams and arcs as crisp violet energy; the shells of light are still lenses.
The dark specks round the flier in the first round's `tracking_laser_t1` were the earlier mortar shots' smoke trails,
frozen in the air by the showcase's tick freeze: gone with the smoke. The charge shots let the frozen client draw its
body where it is before the frame (`_moving` is the frame as frozen: a client lags a moving body by a few ticks there).

### Effects polish pass (after the four lanes' merge)

Its shells of light are blasts now, not lenses (plain tall domes of its violet light, no rim; by day a band of their
colour under them, `SheetPainter.dayBand`, so they read violet, not as pale glass): `EmpireFx.blast` (the polish pass): a shell over the circle swelling to its size in its first ticks, drawn as a rim
(`Fx2.RIM`) where it is tall enough to read as one from a player's eyes, and a `SPREAD` ring racing out at its foot to
its edge in about half the shell's life (band `FOOT_BAND` 1.1, on its ring grid). A first try spread the shell itself at
a steady speed: it lagged far behind the hit (a tiny shell on the tick the whole circle was struck). Looks only: every
blast's hit is its zone, unchanged.
- the stomp: a shell of violet light 2.6 high (`STOMP_SHELL`: a dome, not a flat lens; `stompIsABlastWithAFootRing`), its ring racing out (its old
  standing rim pool is gone: the blast's foot ring takes its place); no rim: drawn as a rim of light it read as a white
  bubble from a player's eyes (`stomp_t5_eye`, the second showcase run), even with the light rim's colour kept;
- each mortar shell's burst: 2.1 high (`SHELL_BLAST`), its ring, no rim;
- the overload's burst and the stage burst: low (1.3, 1.1), round its feet, no rim (a low rim shell is edge-on all
  over from eye height and turns white), each with its ring.
By day its lasers and shell trails keep the violet band the daylight unification gave them (`laser_t3`,
`mortar_salvo_t12`): no longer washed toward white.

## Ender Colossus

Stage a (mechanics, minion, texts, tests) with its review fix round, and stage b (the full animation set, the strict
check, timed intro, stage-change and death effects, the full showcase tour) with its review fix round are done. Code: `empire/EnderColossus.java`,
`empire/Riftling.java`, `empire/HealingCrystal.java`, `client/HealingCrystalRenderer.java`, `test/EnderColossusTests.java`,
`tools/art/bosses/riftling.py`, `tools/art/bosses/ender_colossus_anims.py` (every clip but the 1.x "phase"); the guard's
side in `empire/SentinelConstruct.java`; `tools/art/bosses/ender_colossus.py` keeps the model and shaders byte-identical
(its geo and textures rebuild unchanged) and takes its clips from the anim script.

### Moveset and numbers

Damage stays within its 1.x range: single hits 4 to 18 (a shulker bullet's 4 the weakest, void_slam's 18 the strongest;
gravity_well's 20 is the ultimate's, as in 1.x). Windows are windup / active / recovery in ticks, numbers before the
boss damage multiplier and armour.

| Attack | Stages | Windows | Range | Cooldown | Weight | Damage | What it does |
|---|---|---|---|---|---|---|---|
| `void_slam` | 1-3 | 18 / 4 / 10 | 0-6.5 | 70 | 13 | 18 | circle 6.5, push 1.5; obsidian and purpur spikes ring it (none over the void) |
| `ender_beam` | 1-3 | 11 / 32 / 12 | 4-24 | 110 | 11 | 10, once | wedge (cone 90 degrees, reach 24) toward its target; a beam from its ender-eye core down to hip height 3.5 blocks out and along the ground turns through it (2.9 degrees a tick), stops at the first block |
| `rift_blink` (gap closer) | 1-3 | 16 / 4 / 12 | 6-30 | 90 | 11 | 15 | its slam's circle (4.5) shows from the start 3 blocks behind its target (its back to where it looks); it steps out of a rift there on tick 12 and slams on the impact |
| `portal_ambush` (new) | 1-3 | 24 / 22 / 16 | 0-30 | 220 | 8 | 12 | the circle (3.5) shows 2.5 blocks behind the farthest player in reach it can get behind; out of the rift there on tick 10 (the spot checked again first); grabs the nearest player in it, holds it 20 ticks before its chest (turning over the last 10 until its right side faces home), throws it toward its home to land on ground at most 6 blocks away |
| `sky_inversion` (new, anti-air) | 1-3 | 12 / 6 / 12 | 0-40 | 120 | 10 | 9 + grounded | a tether from its core to the flier widens through the windup; it strikes on the first ACTIVE tick with sight and reach (the grounding holds even if the flier's immunity swallows the damage) |
| `shulker_barrage` | 2-3 | 12 / 25 / 12 | 0-30 | 120 | 10 | 4 per bullet | a homing shulker bullet every 6 ticks (5 shots) from alternate shoulders, each at the creature in reach it aimed at longest ago, none aimed at in the last 12 ticks (a lone player gets every second shot) |
| `healing_crystals` (new) | 2-3 | 16 / 4 / 14 | 0-30 | 500 | 8 | none | a crystal on each end stone pillar (raised where missing); each mends 1 % of its max health a second until broken; the rest shatter after 600 ticks; only while none stands (since B1: 0.25 % each a second, counted without the per-player bonus, cooldown 600 from the last crystal gone; see BALANCE.md Tasks 28 and 28b) |
| `inversion` (new) | 2-3 | 20 / 42 / 14 | 0-16 | 260 | 8 | 10 + grounded | circle 16: everyone in it floats (Levitation II) for 40 ticks, then is slammed down (`BossAi.groundTarget`) and takes the slam |
| `gravity_well` (ult) | 3 | 46 / 4 / 10 | 0-18 | 160 | 10 | 20 | the 1.x sequence: drags everyone in its circle 16 toward it (0.03 a tick, so one can walk out: see "The pull" below; the circle a channel) until tick 34, lifts those in its circle 7, crushes them on the impact |
| `rift_storm` (new) | 3 | 20 / 6 / 14 | 0-24 | 400 | 8 | 4 per bullet | four rifts open 7 blocks round it, 4 up, and fire for 160 ticks while it fights on: each a bullet every 64 ticks, 16 ticks after the one before (10 bullets), at the nearest enemy it sees |

**Bullets** (both bullet moves): vanilla shulker bullets, but their hit is the Colossus's (`EnderColossus.Bullets`, a
`ProjectileImpactEvent` subscriber in the Colossus's own file): on an enemy 4 damage as a projectile
(`mobProjectile(bullet, colossus)`: a shield blocks it by where the bullet is, Projectile Protection counts) and, only
when the hit landed, 30 ticks of levitation (vanilla's 200 floated a player 9 blocks up). A creature takes at most one of
the Colossus's bullets every 12 ticks (slow homing bullets arrive at random gaps, from up to four rifts at once); one
that comes sooner bursts without effect, so each one that lands lands in full; a blocked or swallowed bullet starts no
gap, so the next one may land. Its allies, its guards, other bosses and its crystals take nothing; blocks as vanilla.
Each bullet carries a mark in its persistent data (`markBullet`, saved with it): one whose Colossus does not resolve
(unloaded, gone, after a restart) bursts on what it reaches without effect, never as vanilla's.

**Effective totals** (what lands on one player standing in it, damage immunity included):

| Move | Lands | Total |
|---|---|---|
| `void_slam` | 1 | 18 |
| `ender_beam` | 1 (counted once it landed: one swallowed by another hit's immunity is tried again while the beam is on the player) | 10 |
| `rift_blink` | 1 | 15 |
| `portal_ambush` | 1 (the grab; tried again each tick of the hold until it lands) | 12 |
| `sky_inversion` | 1 | 9 |
| `shulker_barrage` | 3 bullets on a lone player (shots 0, 12, 24), at least 12 ticks apart | 12 |
| `inversion` | 1 | 10 |
| `gravity_well` | 1 | 20 |
| `rift_storm` | 10 bullets about 16 ticks apart over 8 s, at most one every 12 ticks | up to 40 |
| `rift_ambush` | blink, grab, slam: each lands (their hits are 40 and 56 ticks apart) | 45 |
| Riftling | 1 per swing | 4 |

Combo `rift_ambush` (stage 2 on): rift_blink, portal_ambush, void_slam; weight 10, cooldown 400, range 6-30. No link
skips its windup.

Minion: Riftling, 0.7 x 1.0 blocks, 24 health, armour 2, speed 0.3, a 4-damage claw (the framework's swing, impact on
tick 9 of 18); it blinks behind a target 5 to 14 blocks away in sight, at most every 100 ticks. Two arrive with stage 2,
three with stage 3 (cap 4).

### What I decided where the spec was open

- **Anti-air** ("inversion plus grounded"): a separate attack, `sky_inversion`, from stage 1: an `antiAir()` attack
  must be gated on `airborne` exactly (rule 4.9; `AiRuleTests.idle` leaves anti-air moves free on that understanding),
  and the spec puts `inversion` in stage 2 as a move against everyone around. `inversion` itself also slams down and
  grounds whoever it lifted, so it answers fliers standing in its circle too. Ten attacks: the spec's nine plus the
  anti-air move.
- **The ender beam** runs at hip height (jumping does not clear it): its answer is the wedge it shows (leave it) and
  cover (a block between its pivot and you; the stage-2 pillars are cover). The 1.x beam aimed 10 degrees down from 4.8
  blocks up and passed over anyone closer than about 8 blocks.
- **The rifts** (`rift_blink`, `portal_ambush`, the hiding answer, the Riftling's blink) step out behind the creature,
  its back to where it looks, else at one of the spots round it (40-degree steps), only where there is ground from 2
  blocks above to 3 below that creature's feet and room for the whole body, within the home leash. Without such a spot
  the move does not start (`when`), so it never steps out over the void.
- **Rift spots are checked twice**: planned in `onStart`, and again in `riftTo` as it steps through (10 to 12 ticks
  later): ground within a block of the planned height and room for its body. A spot lost meanwhile (a block set into it,
  its ground broken away) gives the move up (`abortAttack`: the zones go, nothing is hit); the hiding answer just does
  not step.
- **portal_ambush's "vanishes"**: it steps through its rift on windup tick 10 (portal swirls where it was and where it
  comes out); the grab's circle shows under the victim from the start. The grab takes whoever is nearest in the circle
  on the impact (a player first).
- **The throw lands on ground**, toward its home: at most 6 blocks (`THROW_DIST`), never past home. The landing spot
  needs ground from 3 blocks above to 3 below the Colossus's feet; over a gap the throw is a block shorter at a time;
  with no ground on the way the victim is let go where it is held (if there is ground under it) or at the Colossus's
  feet. The horizontal speed comes from vanilla's flight worked out a tick at a time (`throwSpeed`: move, then gravity
  0.08 and drag 0.98 vertical, 0.91 horizontal; up at 0.45). The stage-a throw (speed 1.0 scaled by distance / 6) flew
  about 8.4 blocks from fist height (about 15 ticks of 0.91 drag) and could land 2.5 blocks past home, unchecked.
  It uses `SafePush`'s numbers but not `SafePush.of` (the base's helper, merged in the fix round): that lands a push
  where it comes back to its launch height, right for a push from the ground (it errs on the far side), but the victim
  is let go from the fist about 3 blocks up and comes down some 4 ticks later, about 1.3 blocks farther at full speed.
  Its guess would err toward the void, and it would shorten a throw that arcs over a gap to ground beyond it into the
  gap.
- **The throw goes to its right** (stage-b fix round): the clip flings the victim with a swing of the arm to its right,
  but the throw goes toward home in any direction, so with home behind it the victim flew back through its body. Over
  the last `AMBUSH_TURN` (10) ticks of the hold it now turns (the shorter way, at most 18 degrees a tick, which the
  client's 40-degree body turn keeps up with) until its right side faces home, the victim carried round in its fist
  (`pin` follows the fist); it keeps that facing after the throw. No turn when nothing was grabbed or home is within 1.5
  blocks (no throw goes there). `ambushFlingsToItsRightTowardHome`: home behind it as it grabs; the throw goes to its
  right (dot > 0.7), away from its body and toward home.
- **Knockbacks never push into the void** (lane guide 8, `SafePush`): void_slam's (1.5 a tick out, 0.45 up),
  rift_blink's slam (1.4, 0.4) and the ender beam's shove (0.6 sideways, 0.3 up) are added to the creature's velocity
  and the whole velocity goes through `SafePush.of`: the hit just before has set vanilla's own knockback (0.4 for a
  player), which would carry it on too. gravity_well's pull is no throw (a per-tick pull toward the Colossus, who stands
  on ground) and its crush pushes down; inversion and sky_inversion ground their targets through the framework.
- **The combo** starts at stage 2 (the spec names none; as the Sentinel's).
- **Healing crystals**: the pillars rise with the stage change to 2 (three, 10 blocks out on a third of a circle: since
  stage b one right behind it and two 60 degrees to each side of its front, so none rises between it and the players it
  faces under the card; accepted: a player standing right behind it then has the rear pillar between them and it, as
  cover; end
  stone bricks under an obsidian top, tag `crystal_pillars`, with the fight; row by row through `LineWall`) and stand as
  cover; `healing_crystals` puts a crystal on each (it raises missing pillars at once, and plans them itself for a
  Colossus loaded straight into stage 2). A broken crystal's pillar sinks (its edits restored from the top, a row every
  3 ticks); stage 3 raises sunk pillars again (at once). The crystals mend 1 % a second each, as the spec says, and
  shatter by themselves after 600 ticks (one out of everyone's reach must not mend it for ever).
  - **They are no end crystals** (`HealingCrystal extends Entity`): a living ender dragon heals from the nearest
    `EndCrystal` within 32 blocks (`EnderDragon.checkCrystals`), so a subclass would have mended a dragon nearby. They
    look the same: `client/HealingCrystalRenderer` draws vanilla's end crystal model layer, texture and beam (1.21.1's
    `EndCrystalRenderer` drawing without the bottom; vanilla's renderer is typed to `EndCrystal` and cannot draw them).
  - A hit breaks one with no blast (vanilla's power-6 explosion would tear the arena outside its record), it lights no
    fire under itself in The End, and no boss's or minion's damage breaks it.
  - They are never saved: the Colossus keeps where they stand (NBT, with their end of life) and puts them back when it
    or their chunk loads, first discarding any crystal still in that pillar's column (no doubling after an unload).
  - Each knows its Colossus (a transient owner UUID): every 20 ticks it leaves unless the Colossus is alive and loaded,
    with `BossMinion.checkBoss`'s grace (at once when the 3x3 chunks around where the Colossus was have their entities
    loaded, else on the 5th miss in a row). See trap 11 below.
  - A crystal sits on its pillar's top only when the pillar stands whole; otherwise 1.5 blocks over what stands of it
    (a refused pillar's marked spot, or a pillar a creature kept short), within a sword's reach. The pillars under
    `healing_crystals` rise at once: `LineWall.raise` puts its upper rows through the attack's `later()`, and a stagger
    within 6 ticks of the impact dropped them, leaving a crystal floating over a stump.
- **No-ground fallbacks** (rule 4.8): the rift spots and the guards' spots need ground (else left out); a pillar needs
  ground within 8 blocks (else left out); void_slam's spikes skip spots over the void. Its zones are all centred on
  ground it stands on, or on a rift spot that has ground.
- **Arena refused** (`arenaChanges=false`, mob griefing, claims): a refused pillar becomes a marked spot; its crystal
  floats 1.5 blocks over it (within a sword's reach) with a steady circle under it, and mends and breaks the same way.
  The pillars deal no damage, so their stand-in needs none (rule 4.4's hazard is for edits that do).
- **Guards** (1.x): one more than the new phase steps out during each stage change (2 at stage 2, 3 at stage 3), minor
  Sentinel Constructs, now through `laterUnlessDead` (the raw scheduler is gone), 6-9 blocks away on the side away from
  its target (never between the camera and the Colossus under the card), on ground with room. How they interact with
  the 2.0 Colossus:
  - its zones and pulls never touch them (`enemiesIn` leaves out bosses); its bullets burst on them harmlessly;
  - they raise no pylons, call no drones and play no scenes (minor bosses);
  - they start no attack before the stage-change scene they arrive in is over (`SentinelConstruct.holdAttacks`, set to
    the scene's ticks left: they arrive 10-30 ticks into the 70-tick scene, and their own 40-tick global cooldown ran
    out within it). It overrides `canStart`, which the AI's picks, its combos and its rules (gap closer, anti-air) all
    ask; the hiding answer waits too. The guards of an earlier stage hold the same way through each later stage change
    (`onPhaseChange` holds every guard of the Colossus's for the scene's ticks left); an attack already running when the
    scene begins plays out;
  - their own beams, shells and stomps would hit the Colossus's Riftlings (a Riftling is no ally of theirs): a
    Riftling takes no damage from any boss or boss minion (`Riftling.hurt`), nor does a crystal;
  - **they die with the Colossus** (the coordinator's decision; in 1.x they fought on with their own loot), mirroring
    `BossMinion`'s lifecycle:
    - `callGuard` links each guard (`SentinelConstruct.setGuardOf`: the Colossus's UUID and where it stands, saved as
      `GuardOf` and `GuardOfPos`);
    - the Colossus's `die()`, once it has really died, calls `dieWithParent()` on every guard within 64 blocks
      (`GUARD_REACH`); its `remove()` for good discards the living ones (dying ones finish their death);
    - every 20 ticks a guard looks for its Colossus: alive and loaded, it remembers where; dead or dying (it was out of
      reach, or the Colossus loaded mid-death), it dies with it; not found, it leaves quietly (discarded) at once if
      the 3x3 chunks around where the Colossus was have their entities loaded, else on the 5th miss in a row
      (`BossMinion.checkBoss`'s rule);
    - a chunk unload never kills a guard: both are saved, and whichever loads first waits. But a guard whose Colossus
      unloads while the guard's own chunk stays loaded (a player at the arena's edge) leaves quietly after about 5 s
      (5 missed checks), so the Colossus comes back without those guards. The same as a minion; accepted (they are
      adds, and the Colossus calls new ones at its next stage change);
    - dying with its parent, a guard plays its plain 80-tick death and its arena edits are restored as it is removed,
      but it gives nothing: no loot and no XP, no resonance to the armour and weapons around (`ArmorStages.onKill`
      skips it), no "defeated" broadcast, and it is nobody's kill: no kill record, and no kill credit to whoever hit it
      last (`getKillCredit` is null, so no mob-kill stat, score or `player_killed_entity` trigger). The shared hook,
      `CelestialBoss.diesWithParent` (saved), is below.
  Five guards and up to four Riftlings make a crowded stage 3: one for the phase-3 balance pass.
- **Hiding**: rift_blink when it can start (behind the hidden target and down), else a plain rift to its side; never
  the framework's teleport, whose random spot near the target needs no ground.
- **Its effects never touch its own minions or guards** (rule 4.12).
- **gravity_well** keeps its 1.x sequence and numbers but the pull (0.12 a tick in 1.x, 0.03 now: see "The pull"
  below); the pull area shows as a channel, the crush circle fills.
- **Cleanup only after a real death**: `die()` breaks the crystals, closes the rifts, bursts the bullets and kills the
  guards after `super.die`, and only when the Colossus has really died: an event may cancel the death, and a Colossus
  that lives on keeps them.
- **Interplay of its moves** (trap 7): none takes another's counterplay away. Levitation from inversion and the bullets
  does not set off the flying rule (it ignores height while the target levitates); nothing shields the crystals.

### Framework additions (shared files touched)

| File | Change | Why |
|---|---|---|
| `client/Showcase.java` | `colossusShots()` and its helpers (`colossusStage`, `colossusSummon`, `husk`, `colossusAttackShot`, `colossusForce`, `colossusArenaShots`, `showRiftling`, `showColossus`, `colossusMinionShots`), one call in `build()` | the lane's shots |
| `client/ContentClient.java`, `empire/Empire.java` | the Riftling's renderer, entity type and attributes; the healing crystal's entity type (`MISC`, as vanilla's end crystal) and renderer (`HealingCrystalRenderer`, fix round; stage a registered vanilla's `EndCrystalRenderer`) | registration |
| `client/HealingCrystalRenderer.java` (new, fix round) | draws the healing crystal as vanilla's end crystal: its model layer, texture and beam | the crystal is no `EndCrystal` any more (a dragon healed from it), so vanilla's renderer cannot draw it |
| `boss/CelestialBoss.java` (fix round) | `dieWithParent()` and `diesWithParent()`, a saved flag (`DiesWithParent`): while set, `die()` has no loot recipients and records no kill, `dropAllDeathLoot` drops nothing (no loot, equipment or XP), `getKillCredit()` is null (a new override: vanilla's death would credit whoever hit it last) and the end of the death sends no "defeated" broadcast. Additive: no existing default or signature changed | the Colossus's guards die with it and give nothing, as a minion dies with its boss (`BossMinion.dieWithBoss`); the Sentinel itself is the guard, so the hook sits on the boss class. A minor boss of another lane can use it too |
| `armor/ArmorStages.java` (fix round) | `onKill` skips a `CelestialBoss` that `diesWithParent()` (one line) | it paid every player within 64 blocks resonance worth half the boss's health whenever any `CelestialBoss` died, whatever killed it: about 150 per guard |
| `datagen/LangGen.java`, `LangGenDe.java` | `enderColossus()`: the Riftling's and the crystal's names, seven hints | texts |
| `datagen/EntityLootGen.java` | one empty loot line for the Riftling | every monster type needs a table |
| `tools/art/bosses/validate.py` | a `MINIONS` entry for the Riftling | the minion contract |
| `tools/art/timings/ender_colossus.json` | rewritten | the new moveset |

Stage a changed no framework class; the fix round added the `CelestialBoss` hook and the `ArmorStages` line above.
`client/Showcase.java`: the arena steps kill only the Colossus now (its guards die with it).

Stage b added (each also in the stage-b report):

| File | Change | Why |
|---|---|---|
| `client/Showcase.java` | the full tour in `colossusShots()` and its new helpers (`colossus`, `colossusCard`, `colossusFront`, `colossusEye`, `colossusTarget`, `colossusPoseShot`, `colossusIntroSummon`, `colossusIntroShots`, `colossusSceneShots`, `colossusDeathShots`, `colossusCrackShots`, `colossusBlendShots`, `colossusSequence`, `colossusLoopShots`); `colossusForce` turns the AI on | the lane's shots; no other step changed |
| `tools/art/timings/ender_colossus.json` | rewritten | `fullAnimationSet`, the attacks' own clips, the beats and points (the other files rewrite to the same content) |

No framework class, no animkit module and no shared validator changed in stage b; every other boss's and minion's
animation file (both families) rebuilds byte-identical.

The stage-b review fix round touched one shared file:

| File | Change | Why |
|---|---|---|
| `client/Showcase.java` | in the Colossus's own steps only: `colossusIntroCam` (the intro shots), `colossusFrontDir` and the stand/NoAI path of `colossusSequence` (every blend shot faces the camera, no speed), `colossusCrowdDeathShots` (one call in `colossusSceneShots`), the death shots turn it to the camera before the kill, and a last step `boss2_ender_colossus_anim_check_result` (`AnimCheck.end`) | the review's shots; no other boss's step changed |

Every other boss's and minion's files (both families: geo, textures, animations) rebuild byte-identical; both
validators report 0 errors and 0 warnings.

### The pull (trap 10)

gravity_well drags every enemy in its 16-block circle toward it for its first 34 windup ticks: each tick
`push(0.03 toward it)` and `hurtMarked`, which sends the server's velocity to the player.

- **The model.** The server never receives a player's input. It works a player's velocity out from the push and the
  land drag alone: u' = (u + p) * f, with f = 0.6 * 0.91 = 0.546 on land (end stone, stone). Every tick that velocity
  replaces the client's, so the player's own push counts for one tick only: the player moves u' + a a tick.
- **The numbers.** u settles at p * f / (1 - f) = 1.2 p. A player's own push on land is speed * 0.98 (the forward
  input; on friction 0.6 the friction factor 0.216 / 0.6^3 is 1): 0.098 walking, 0.127 sprinting. The brief's trap
  list gives 0.133 and 0.1725; 1.21.1's `LivingEntity.getFrictionInfluencedSpeed` and the input give 0.098 and 0.127
  (walking speed 0.098 / (1 - 0.546) = 0.216 a tick = 4.3 m/s, vanilla's).
- **Stage a's pull** (0.12) settled at 0.144: walkers (0.098) and sprinters (0.127) both drifted in, and anyone about a
  block inside the 7-block crush circle at the start took 20, though the hint says "get out of the inner circle".
- **Now** 0.03, settling at 0.036. Over the 34 pull ticks a walker gains 0.062 a tick against it: 2.15 blocks, so one
  starting 2 blocks inside the crush circle is out before the lift (tick 34). A sprinter gains 0.091 a tick. Someone
  standing still drifts in about 1.2 blocks (0.5 blocks outside the circle: crushed). A reaction time eats into the
  margin (8 ticks standing: about 0.8 blocks), so with one a walker gets out from about 1.3 blocks inside, a sprinter
  from about 2.
- **Tested** as the model: `gravityWellCanBeWalkedOut` reads the Colossus's real push on each test player every tick,
  replaces the velocity with the server's value and adds one tick of a walker's push (test players have no physics);
  it asserts the settled server velocity too. **To be confirmed by hand in a real client.**
- **Off land** (the Void Sovereign's fix round, I1): the 0.03 tuned on land settled at 0.25 a tick on packed ice and 0.30
  in the air (a sprint-jump), against the player's own 0.023 and 0.020 there. Each victim is now pulled by
  `SafePush.walkablePull(victim, 0.03)`: the same on land, cut until it settles at 0.9 of the victim's own push on ice,
  in water and in the air. The test checks a walker on ice and one in the air, 7.6 blocks off, never drawn into the crush
  circle, and a pig swimming in a pool. **To be confirmed by hand too.**

### Unloads (trap 11)

A chunk unload does not call `remove()`: it goes through `setRemoved(UNLOADED_TO_CHUNK)`, so the
`UNLOADED_TO_CHUNK` branches of a `remove()` override never run (stage a's comment there said otherwise). When the
Colossus's chunk unloads and the chunk of something it spawned stays loaded:

| What | Before the fix round | Now |
|---|---|---|
| healing crystal (never saved) | stayed as an orphan; as the Colossus loaded again it put a second crystal on the same spot, and the orphan soaked up hits, breaking it did nothing | leaves on its own: an owner UUID, checked every 20 ticks with `BossMinion.checkBoss`'s grace; and the Colossus discards any crystal in a pillar's column before it places one |
| rift display (Fx, a lifetime) | doubled up for its remaining lifetime when the Colossus loaded again | the Colossus discards Fx displays at a rift's spot before it shows the rift again |
| bullet (saved, owner by UUID) | hit as vanilla's (200 ticks of levitation) once its owner no longer resolved | marked in its persistent data: one whose owner does not resolve bursts without effect |
| guard (a minor boss, saved) | fought on, unlinked | waits for its Colossus (5 checks, or at once when the chunks around where the Colossus was have their entities loaded), then leaves quietly; never killed by an unload |
| beams, warning zones | | their lifetimes end them (unchanged) |

A crystal in a chunk that is loaded but not ticking never runs its check; it does once the chunk ticks again, and a
Colossus that loads again clears its pillars' columns anyway (the GameTest found one there, see the gotchas).

### Open for phase 3 (balance)

- **Healing crystals:** three crystals mend 3 % a second (1 % each, as the spec says): up to 90 % of its health over
  their 600-tick life if none is broken.
- **The crystals can come back to back:** `healing_crystals`' cooldown (500) is shorter than the crystals' life (600),
  so the move is ready again before ignored crystals have shattered, and renews them the moment they do (it runs only
  while none stands).
- **Overlapping bullets can float a player through a whole rift_storm:** each landed bullet gives 30 ticks of
  levitation and one may land every 12 ticks, so a player hit at that rate stays afloat for the storm's 160 ticks.
- **Five guards and up to four Riftlings** at stage 3 (see the guards above).

Since B1 all four are decided (`CRYSTAL_HEAL` 0.0025, the cooldown floor from the last crystal gone,
`LEVITATION_REST` 24, `ADD_CAP` 6); see BALANCE.md Tasks 28, 29 and 30.

### Borrowed clips (stage a; every attack has its own clip since stage b)

| Attack | Plays |
|---|---|
| `portal_ambush` | `attack.rift_blink` (28 ticks; the attack lasts 62) |
| `sky_inversion` | `attack.void_slam` (32; 30) |
| `healing_crystals` | `attack.shulker_barrage` (40; 34) |
| `inversion` | `phase` (40; 76) |
| `rift_storm` | `attack.shulker_barrage` (40; 40) |

The 1.x clips of `void_slam` (32), `ender_beam` (50), `rift_blink` (28), `shulker_barrage` (40) and `gravity_well` (50)
stay until stage b; the attacks are now 32, 55, 32, 49 and 60 ticks, their impacts within 2 ticks of the 1.x clips'.

### Showcase (stage a)

`Showcase.colossusShots()`, run with `-PshowcaseOnly='boss2_(ender_colossus|minion_riftling).*'`: every attack frozen 2
ticks before its impact (its zone, no suffix), earlier (`_m<k>`) and after it (`_t<k>`), at husks (they float, are
pulled and grabbed) or armour stands; `_arena_before`, `_arena_phase2` (the pillars rising under the card, a guard
stepping out), `_arena_guards`, `_arena_crystals`, `_arena_after` (matches before: the guards died with the Colossus,
leaving nothing); `_minion` (two Riftlings beside it); `boss2_minion_riftling` (close up), `_spawn`, `_death`.

### Gotchas

- **`ZoneGround.groundY` scans from 3 blocks above the height it is given**: pass the creature's own height for "ground
  near its feet". Passing feet + 3 scanned 6 to 1 blocks above them and found nothing (or the GameTest's barrier
  ceiling).
- **GameTest structures have a barrier ceiling** unless `skyAccess = true`: it is ground to `groundY`. Tests about "no
  ground round a target" need sky access.
- **Moves that look for the farthest player** (the ambush) or aim at every player around (bullets) find the
  neighbouring tests' players: each such test has a batch of its own.
- **A free gap closer is picked by the AI itself** before the hiding rule answers: a hiding test keeps it on cooldown,
  and tests the rule's own answer.
- **Vanilla end crystals explode (power 6) and light fire in The End; vanilla shulker bullets levitate for 10 s**: both
  needed their own handling (a subclass, an impact event).
- **NoAI mobs do not move**, so a levitation or a pull on them does not show: the showcase's husks for inversion and the
  well have AI (and are invulnerable).
- **Chunks beside a GameTest floor may be loaded without ticking** (the grid starts anywhere): an entity there never
  acts. A crystal on a pillar 10 blocks out never ran its owner check. `EnderColossusTests.tickArea` forces the chunks
  around such a test and puts them back at its end.
- **A homing shulker bullet does not always reach a player standing still on the floor**: it keeps the axis it chose
  for 10 to 50 ticks, and one heading down beside the player bursts on the floor (vanilla). Tests that waited for the
  bullets to hit (`shulkerBarrageRuns`, `riftStormRuns`, `riftsSurviveAReload`) failed in about a fifth of the runs.
  They now check what the moves fire (the Colossus's own marked bullets, by owner: `trackBullets`), and the hit has a
  test of its own on the real impact path (`bulletReachingAPlayerHits`: a bullet set off just beside the player, moving
  into it; one that starts inside a box never hits it, since a hit is its move clipped against the box).
- **A rift fires only at an enemy it sees**: in the GameTest the two rifts behind the Colossus stand past the
  structure's barrier wall and never fire.
- **A failed test leaves its entities behind**: the next batch may be placed beside it (the Sentinel's intro test
  counted particles from guards still dying in a failed guards test next to it).
- **`staggerNow()` is protected**: a test staggers a boss with one capped player hit (8 % of its health breaks the 6 %
  poise; the stagger comes on its next AI tick).
- **An entity's death can be cancelled** (`LivingDeathEvent`): `cancelledDeathKeepsItsCrystals` adds a listener once
  and cancels the deaths of the entities it names, as a mod that saves a creature would.

### Animations (stage b)

`ender_colossus_anims.py` on animkit, after `sentinel_construct_anims.py`: `TIMINGS`, `CHECK`, `POSE`, `SHEETS`,
`legs()` with the stage pose, `ATTACKS = attacks.Attacks(TIMINGS, stage_base=...)`, `finish(c)` last.
`fullAnimationSet()` is true; the strict `AnimationTests`, the export's lead check and validate's contract check pass.
No attack skips its windup in a chain, so there are no `_chain` clips.

| Clip | Ticks | Stage | What it is |
|---|---|---|---|
| `idle`, `idle_p2`, `idle_p3` | 80, 64, 48 (loops) | 1, 2, 3 | within 10 degrees of the base pose throughout (see below): a sovereign at rest, one slow breath, the claws curling, the crown swaying → restless, two breaths: the shoulders heave, the arms lift out and the claws flex, the shards pulse outward, the star throbs, the shoulder blades flex → ravenous, two quick breaths: each bows it a little forward, the arms spread with the claws twitching, the shards flare, the star blazes, a fine shudder, the spectral arms drift, the shard wheel rocks |
| `walk`, `walk_p2`, `walk_p3` | 40, 36, 32 (loops) | 1, 2, 3 | a heavy royal march, the cape trailing → lower, arms out, a jolt at each step → crouched, longer strides |
| `intro` | 120 | 1 | under the ground in its portal (0-4); its hands reach straight up out of the pool, crown and head after them (4-8); its fists swing out to hover over the rim (8-11) and slam onto the pool's edge and rim on "grip" (12, on `INTRO_GRIP_*`) and it hauls itself up (12-20: the fists solved every 2 ticks, measured on every tick); lets go and steps out, right foot then left (20-30, on both feet on "out"); stands (the portal closes on "close", 34, Java); looks about the arena (44-60); gathers and roars on "roar" (66: arms up and out, head back, core blazing); settles (88-104) |
| `phase2` | 70 | 2 | jolted (0-3), hunches with its arms drawn in before its core as the crystals grow (3-12), the surge on "surge" (14): arms flung wide, chest out, head back, core flaring, cape flung up; holds shaking (to 44); settles into the stage-2 stance |
| `phase3` | 70 | 3 | doubled over (0-4), rises with its arms climbing into a V (4-13), the surge (16): arms thrown wide, head back, a roar; holds shaking; drops into the stage-3 crouch |
| `death` (held) | 140 | 1 | rocked (0-5), reeling; cracks of void break parts off on "cracks" (14: the right pauldron bursts off, 26: the spires snap off its back, 38: the crown flies off), each tumbling away and dissolving; sinks onto both knees (30-50, the knees resting on the ground, the tabard swung forward over them), bowed deep over its fists on the ground, head hanging, the core dimming; the void opens under it (64, Java); shudders as the core flares one last time (84-95); collapses into the void on "collapse" (96): it plunges down, its arms flung out, its pieces flying apart and dissolving (gone by 116) |
| `stagger` | 50 | any | rocked back, drops onto its right knee with both fists on the ground (the left foot stepped forward), head hanging, the core dim, twitching; pushes back up |
| `phase` | 40 | any | the 1.x clip, kept: the AI's grounding pulse falls back to it |
| `attack.void_slam` | 32 | 1 | widens its stance and raises both fists high over its head (0-12), holds (12-15), brings them down into the ground before it at 18, bowed deep over them; straightens |
| `attack.ender_beam` | 55 | 1 | plants wide, rears back with its arms drawn back and out, the core swelling (0-8) and flaring (8-10); fires at 11 leaning into the beam, chest presented, shaking; recovers. The whole Colossus turns with the beam (`holdFacing`), so the torso does not sweep |
| `attack.rift_blink` | 32 | 1 | crouches, forearms drawn in before its chest, the core dimming (0-9); pulled thin into the rift (9-11: the body's x/z squeezed); steps out at 12 (the teleport, beat "step") high, the right fist over its head; hammers it down at 16 |
| `attack.portal_ambush` | 62 | 1 | crouch and warp as rift_blink (0-9), out at 10 ("step"); lunges with its right hand open (11-23); grabs at 24 and holds the victim before its chest (24-44, the right fist's middle on `AMBUSH_GRIP`, measured every tick: 0.26 at most), standing up straight and leaning back a little (its chest clear of the forearm), roaring, the left arm thrown back; flings it at 44 ("throw") with a swing of the arm to its right (Java turns it over the hold's last 10 ticks so its right side faces home) |
| `attack.sky_inversion` | 30 | 1 | leans back to look up, raising its right hand to the sky, the core swelling (0-6), straining as the tether flares ("flare", 7-11); yanks its fist down at 12 |
| `attack.shulker_barrage` | 49 | 2 | braced and hunched, arms down and out, its pauldrons lifted open like shulker shells; at each shot ("shots": 12, 18, ... 36, right first) that pauldron kicks up and that shoulder jolts back |
| `attack.healing_crystals` | 34 | 2 | arms wide and low, palms up, crouching (0-8); lifts them, calling (8-15); thrusts them into a V at 16 as the crystals appear |
| `attack.inversion` | 76 | 2 | presses its palms down at its sides (0-10), sweeps them up (10-19), thrusts them into a V at 20 (everyone floats) and holds them there, straining, shaking (20-56); heaves them higher and slams both fists into the ground at 60 ("slam") |
| `attack.gravity_well` | 60 | 3 | plants wide, reaching forward with clawed hands (0-10), drags the arena in, its arms drawing in in slow circles, trembling, the core swelling (10-33), snaps its arms up at 34 ("lift"), holds them shaking, crushes at 46 (both fists into the ground, bowed) |
| `attack.rift_storm` | 40 | 3 | forearms drawn in before its core, hunched, gathering, trembling (0-18); throws its arms wide and up at 20 (the rifts tear open), head back |

- **Legs hung from the body:** `animkit.rig.BodyLegs` (its asserts pass on this model). The flinch stays on `torso` and
  `head`.
- **The head looks** in every clip but the scenes and the stagger: the neck, the torso and the core's scale carry the
  expression there. The stage postures lean the torso 4 and 6 degrees and take part of it back on the neck.
- **Secondary motion** on every clip (`finish`): raised arms shrug (an arm swung up and out moves its bone out and up, so
  its shoulder orb clears the chest; not an arm whose fist holds a gameplay point: the ambush's right arm), the
  pauldrons follow a third of each arm's swing (as the 1.x clips), the cape and the tabard counter the lean (the tabard
  also swings forward with a thigh that comes forward), and `cape_clear` swings the cape back just enough to keep its
  hem off the ground in every crouch, bow and kneel (the intro and the death only while the Colossus is above ground).
- **Gameplay points measured on the clips** (exported, asserted by the anim script): `ambush_grip` (the victim in its
  fist), `intro_grip_right`/`_left` (its fists on the portal's edge and rim), `death_crack_<part>` (where each crack flashes: on
  the part 2 ticks after its beat, as it flies).
- **Fists on the ground** (void_slam, inversion's slam, gravity_well's crush, rift_blink's hammer blow, the stagger's and
  the death's kneels) are solved (`solve`, twice: from the guess, then from the first answer, so the pull toward the guess
  no longer costs reach) and asserted: every such solve has `strict=CONTACT_TOL` (1 pixel), so a pose change that lifts a
  fist off the ground fails the build. Stage b first had three that missed with only a printed warning, the arm fully
  stretched and the shoulder too high: rift_blink t16 (right fist 4.1 pixels up), the stagger t12 (right 3.8) and the
  death t50 (right 6.0, left 1.15). The fix round lowered the shoulders: rift_blink's hammer blow bows deeper (hip -12,
  body 16, torso 36: 0.39 off), the stagger leans further over its right knee (torso 30, roll -1: 0.36 and 0.48), the
  death bows deep over its fists (torso 30 at 50 and on "void", fists 1.5 blocks out and 1 forward: 0.21 and 0.20; a key
  at 40 keeps the pose the crown's crack flashes on). The bow puts the fists about 2.3 blocks before it, a block to each
  side; a fist sinks up to about a pixel into the ground at the impact.
- **Beats from Java:** the beam's `sweep_end`, the rifts' `step`, the ambush's `throw`, the tether's `flare`, the
  barrage's `shots`, inversion's `slam`, the well's `lift`; the intro's `grip`, `out`, `close`, `roar`; the stage
  changes' `surge`; the death's `cracks`, `void`, `collapse`, `close`.
- **Checks:** `python tools/art/animkit/check.py ender_colossus --stage N`: feet planted (no sink beyond 0.7) in every
  clip but the walks, steps and kneels; arm-into-trunk overlaps at most 2.9 units (rift_blink t4 and phase2 t12, the
  forearms drawn in before the core; the shoulder orb under a raised arm elsewhere). Stage b's notes said about 3.6, but
  `attack.portal_ambush` sank the right forearm 4.4 into the torso at clip tick 30 (the hold, bowed over its victim): the
  fix round stands it up straight through the hold (torso -2, body 1) with the elbow further out (the grip solve's guess),
  and the hold is now at 2.8 at most. Nothing below the ground beyond about a pixel but the fists at their impacts and
  the intro and death (under the ground on purpose), since the warm-up before the Void Sovereign: until then the death's
  kneel sank the tabard 9 to 11 pixels into the ground from clip tick 50 and the shins 2 to 3.6 (the hip kept sinking
  past the kneel's height). Now `tabard_clear` (as `cape_clear`, through the shared `hem_clear`) swings the tabard
  forward over the knees just enough to keep its hem 0.5 pixels up, and the hip stays 1.4 to 1.0 pixels higher (the bow
  deeper, torso 33 and 35, so the fists still reach the ground: 0.78 off at the crown's crack, within its 1.0);
  `ground_check` asserts it on every tick from 0 to the collapse (at most 1.2 pixels; 0.97 now, the left shin in the last
  tremor at 94). The stagger's kneel sinks the right shin 1.4 at tick 18.

### Intro, stage-change and death effects (stage b)

- **Intro** (`onIntro`, at `sceneTickOf(INTRO, beat)`): as the scene begins an End portal opens on the ground under
  it: a black pool (two black concrete squares turned 45 degrees apart, square to its body) in a full-bright violet rim
  and a ring of twelve End portal frames with their eyes, rising out of the ground over 5 ticks (Fx displays, each with
  its own lifetime). A puff of end stone at each fist on "grip", the portal shrinking away and its frames sinking on
  "close" (6 ticks), a ring of void and a growl on "roar".
  - **Each beat only if the scene shows it** (stage-b fix round): the veterans' 40-tick intro cuts the clip at 40, so it
    gets the portal, the grip (scene tick 18) and the closing (40, as it ends), but no roar (72). Stage b scheduled the
    roar for every intro, so in every repeat fight, the common case, a ring of void and a growl at volume 2.5 came some
    32 ticks into the fight for a roar the cut clip never shows. The grip and the roar are the Colossus's own
    (`laterUnlessDead`: one killed mid-intro neither grips nor roars while it dies); the portal's closing and its
    cleanup stay `laterUnlessRemoved` (one killed mid-intro still shuts it), at the end of the scene at the latest.
  - **The fists land on the pool's edge and rim** (fix round): the grips (`INTRO_GRIP_*`, unchanged, so the clip and its exact grip
    check are too) are 2.49 blocks out, 17.5 degrees from its sides toward its front. Stage b's pool (radius 2.4, square
    to the world) had its edge 2.60 to 3.39 blocks out depending on the direction, so the fists came down on the black
    pool, and its frames (0.8 cubes 2.85 out) overlapped them. Now the pool is square to its body (one square's sides
    face its front and sides, the frames start at its right), radius `PORTAL_RADIUS` 2.1 with the rim `PORTAL_RIM` 0.25
    wider: toward the fists its edge is 1.13 times the radius, so they rest on the pool's edge and rim (their grip point
    between 2.37 and 2.65), and the
    frames stand `PORTAL_FRAMES` 3.2 out (from 2.8). Along its front and sides the pool still reaches 2.97 (its body
    rises through it with room). `introFollowsTheClip...` checks it on a Colossus turned 27 degrees off the world's
    axes (`portalEdgesToward`, a GameTest hook on the portal it opened).
  - With no ground under it no portal opens (only the sounds). A Colossus discarded mid-intro takes the portal with it
    (`remove`), and the displays end on their own lifetime too (trap 11). The clip starts on its first frame 6 ticks into
    the scene (`clipLag`): the Colossus is seen standing for those ticks and blends down into the ground; the throne's
    spawn burst (an explosion emitter at its middle) covers most of it.
  - **Framework-pending (the coordinator's):** a player who starts tracking the Colossus mid-intro (a late joiner) or a
    reload mid-intro sees it rise out of solid ground with no portal: the portal is Fx displays made in `onIntro`, which
    neither reaches a late joiner's view as it was nor survives a reload (displays are dropped as they load), and the
    clip restarts for that player. A framework item (scene effects for late joiners and reloads), not fixed per boss.
- **Stage changes** (`onPhaseChange`, `laterUnlessDead` at `surgeTick`): a ring of void round its feet and a beacon sound
  on the clip's surge, outside the body and clear of the card; the pillars and guards as in stage a.
- **Death** (`deathFx` with `DeathBeats`, after `FrostTitan`/`SentinelConstruct`): a burst of void at its core as the blow
  lands; at each crack (2 after its beat) a puff of end stone and void and one end stone fragment flying off where the
  part is (`DEATH_CRACK_AT`, measured on the clip); the void opens under it on "void" (the portal's pool and rim, no
  frames); on the collapse (`deathCollapseTick()`) twelve fragments of end stone, end stone bricks, purpur and obsidian
  fly apart with a burst of void; the void closes on "close". In the plain 80-tick death the clip plays at 1.75 and the
  effects follow it. Nothing pushes anyone (trap 12): particles and displays only. The void's displays go with the
  Colossus at its removal and end on their own lifetime too.
- **Tests:** `introFollowsTheClipInTheFullIntro` / `...VeteransIntro` (the end stone reaches a player on exactly the
  grip's tick; the portal's 16 pieces from the start, the fists on its rim, none left after it closed; run past the
  roar's tick 72: the ring of void, 26 points, and the growl on exactly that tick in the full intro, neither during or
  after the veterans' intro), `colossusKilledMidIntroNeitherGripsNorRoars` (killed at INTRO tick 7: no dust on the
  grip's tick, no growl, the portal shut all the same), `portalGoesWithTheColossus`, `surgeFollowsTheClip` (a real
  stage change: the surge's ring, 28 points 2.6 blocks out at its feet, reaches the player on exactly the surge's
  TRANSITION tick and no other; stage b only compared `surgeTick` with its own formula),
  `deathCollapseFollowsTheClip` / `plainDeathCollapseFollowsTheClip` (the void and the fragments on their DEATH ticks,
  no display left after removal). Each of the new intro and surge tests failed on stage b's code (checked).

### A lost target (rule 20, stage b)

gravity_well, inversion and rift_storm are `.persists()` (the hook merged from the base during stage b): channelled
area moves that read the target only in `when`, so the first death in a group no longer cancels them for everyone.
Their `onTick`/`onImpact` hit through their zones, the lifted list and the rifts. The targeted moves (beam, blink,
ambush, sky_inversion, barrage) and the single-hit ones keep the default. One test per persisting attack (guide §6;
the fix round added the last two):
- `gravityWellOutlivesItsTarget`: the well forced on a pig that dies mid-pull runs to its end and still crushes a second
  player;
- `inversionOutlivesItsTarget`: the pig dies while everyone floats (10 ticks after the impact); the attack runs on and
  its slam, a `later()` 40 ticks after the impact that a lost target would have dropped, still lands on the second
  player it lifted (hurt, grounded, no longer floating);
- `riftStormOutlivesItsTarget`: the pig dies in the windup; the rifts still open on the impact and fire the Colossus's
  bullets at the second player.

### Showcase (stage b)

`-PshowcaseOnly='(hud_)?boss2_(ender_colossus|minion_riftling).*'`, shots in `run/screenshots/ca_<step>.png`:
- `hud_..._intro`, `_intro_de` (letterbox and card, 56 ticks in: out of its portal), `_intro_t<k>` (2: only the portal's
  ring, 8: crown and arms out of the pool, 12: the grip, 17: the haul, 22/27: the steps out, 31: standing in the
  ring, 36: the portal closing, 52: the look about, 66/84: the roar), all from the intro's own camera since the fix
  round (`colossusIntroCam`: 15 blocks out, its eye 6 up, 23 degrees down), so the climb out of the portal, its pool,
  frames and the fists on the rim read above the title card (stage b's card camera at eye height had the card over
  the pool and the fists) and the roaring Colossus stays below the top bar;
- every attack's stage-a wide frames (zones, effects; now with its own clip), and from where a fighter stands
  `_impact` and `_pose_t<k>` / `_pose_m<k>` (the camera set on the Colossus once the frozen frame is reached, so the
  rift moves are framed where they step out);
- `_phase2_t<k>`, `_phase3_t<k>` (the clip ticks of the jolt, the gather, the surge, the hold), `_stage2`, `_stage3`
  (the card camera a second in: the pillars to each side, the guards and Riftlings arriving);
- `_stagger[_t<k>]`, `_death_1/2/3[_plain]` (kneeling after its cracks, over the open void as the core flares, the
  collapse; it is turned to the card camera as it is killed, since its idle may have turned it), `_death_crack_pauldron`,
  `_death_crack_crown` (frozen as their end stone flies);
- `_death_crowd_stage2`, `_stage3`, `_1`, `_3` (fix round): two real stage changes bring the five guards and the
  Riftlings (up to four), then it dies under the card: kneeling at clip tick 50 with the guards crumbling round it,
  and the collapse at 102. The collapse reads; by then the guards' own 80-tick deaths are over and the card has faded,
  so the crowd is only round the kneel (in the plain death the collapse comes at DEATH tick 59, with the guards still
  dying);
- `_blend_start_t<k>`, `_blend_end_t<k>` (inversion from and back into idle_p2), `_blend_stagger_t<k>`: since the fix
  round all three from one angle: it waits without AI facing the camera, its target stand right behind the camera,
  and it has no speed, so neither the attack's start, its end nor the hit turns or walks it (stage b's `blend_end` and
  `blend_stagger` were taken mid-turn: the end let the AI walk and turn it, the stagger had the AI on from the start);
- `_idles`, `_idle_p1/2/3`, `_walk_p1/2/3[_2]`, `_antiair`, `_minion`, the arena and the Riftling as in stage a;
- `boss2_ender_colossus_anim_check_result` (fix round): the animation check's summary ("[AnimCheck] PASS ..." or the
  failure count) at the end of the tour, covering every frame of the run up to there. The framework's own
  `anim_check_result` step comes with the Frost Titan's steps, before this tour, so with `|anim_check.*` in the filter it
  reports only its own steps' frames (stage b's notes recorded no result).

**`[AnimCheck]` result** (fix round, the whole tour with
`-PshowcaseOnly='(hud_)?boss2_(ender_colossus|minion_riftling).*|anim_check.*'`, 239 shots, about 10 minutes):
`[AnimCheck] PASS: 6791 frames watched` at the framework's step, then `[AnimCheck] PASS: 65003 frames watched` at the
tour's end, no `FAIL` line. The run before it (without the end summary) had no `FAIL` line either. Shots backed up in
`run/screenshots_backup/colossus_b_fixround/`.

### Gotchas (stage b)

- **A frozen frame right after a teleport** can show the Colossus where the client had not yet finished easing it to:
  the first run's `rift_blink_impact` showed it a few blocks short of its rift spot, and the camera set on the server's
  position looked at nothing. The rerun showed it in place. The camera of the pose shots is set on the server's
  position after the frozen frame is reached (`colossusEye`), never on a planned spot.
- **The rift warp lasts three ticks** (pulled thin by tick 11, out at 12): a frozen frame on 11 already shows the
  step-out pose (the snap into it), so the warp's shot is frozen on tick 9 (`_pose_m7`).
- **A pillar in front hid the Colossus under the stage change's card** (stage a put one of its three pillars straight
  in front of it, between it and the players it faces): the layout turned by 60 degrees (rule 4.6).
- **The intro's first ticks**: a boss is seen in its idle before the INTRO state reaches the client (`clipLag`), so a
  clip that starts under the ground blends the Colossus down into it over those ticks; the throne's spawn burst covers
  most of it, the showcase's summons do not.
- **`-PwriteTimings` rewrites every timings file with LF line endings**: check the others out again (as for the
  Sentinel).
- **A scene beat scheduled for the full intro also fires in the veterans' one** unless it is gated on the scene's
  length: `onIntro(ticks)` gets it (40 or 120). A beat past the cut belongs to a clip nobody sees, and plays in the
  fight that follows.
- **A portal square to the world is not square to the boss**: the pool's edge along a direction varies by 30 % with
  the angle (two squares 45 degrees apart: 1.08 to 1.41 times the radius), so a point on the model (the fists) lands on
  pool or rim depending on which way the boss faces. Turn such pieces with its body.
- **A poise stagger needs the AI**: it comes on the boss's next AI tick, so a NoAI Colossus hit for a stagger shot gets
  its AI back in the same step (`colossusSequence`'s stagger start), facing the camera already.
- **An idle Colossus with AI turns** (its look goals) before a shot's kill: a death frozen from the card camera showed
  it in profile once; the death shots turn it to the camera as they kill it.
- **The framework's `anim_check_result` comes before this tour** (it is one of the Frost Titan's steps), so its PASS
  in a Colossus run covers only the frames before the Colossus: the tour logs its own summary at its end.

### Effects (stage c)

Fx 2.0 effects in `empire/EnderColossus.java` (and its Riftling's blink in `empire/Riftling.java`), with the lane's
helpers in `empire/EmpireFx.java`; tests in `test/ColossusFxTests.java`, the real stage-3 mix in
`test/EmpireFxMixTests.java`, shots in `Showcase.colossusFxShots()` (`-PshowcaseOnly='boss2_ender_colossus_fx_.*'`). Its
look: void (near-black violet, veins of light, a violet rim) on its end stone; its beams' glow ender violet `0xA64DFF`
(`ENDER`). Every block-display beam and rift and every explosion puff is gone (portal glints stay as accents).

| Move | What it draws |
|---|---|
| `ender_beam` | a beam of void (dark core, violet glow 0.5, core 0.17, pulsing) along the ground from its pivot at hip height to its reach or the first block, a drop from its core onto it 3.5 blocks out (looks only), and its blade: two more pulsing beams of void (glow 0.4) along the same line over it, half way up and `BLADE_HEIGHT` (4.5) over its ground, all re-aimed to the sweep every tick (`Fx2.Handle.aim`); they die down on the last ACTIVE tick. (A sheet of void standing 4.5 high was tried first: it hid the Colossus and, at eye level, filled the view with its texture) |
| `void_slam` | the spikes (obsidian and purpur displays, kept: solid things) and a low shell of void over the 6.5 circle, popping, end stone chunks thrown out |
| `rift_blink`, `portal_ambush`, hiding, its guards, its Riftlings | a rift at both ends of every step: an upright swirling disc of void (`EmpireFx.riftSheet`: a shallow funnel whose axis lies flat), round its body as it sinks in and as it comes out; smaller for a guard stepping out and for a Riftling's blink (the Colossus's effect); rift_blink's slam a low shell of void over its circle with end stone. The clients turn a rift toward the camera when it would be seen edge-on (never under 25 degrees) and fade it out right at the camera |
| `rift_storm` | its four rifts are swirling discs of void hanging where they fire (facing it), for as long as they fire; a flash of void on each shot. Not saved: a Colossus loaded again draws them again for the ticks they have left |
| `shulker_barrage` | the bullets are vanilla's; each that reaches a creature bursts as a small ball of void (no explosion puff) |
| `gravity_well` | a dark funnel: a shallow whirlpool of void (`Fx2.SHALLOW`, added in this stage: its bowl stays 0.4 high, so a player across it stands on it, not in it) over the whole pull (16), its arms spiralling into an eye half the crush's radius, turning; drawn open from its first tick (started as far in the past as it takes to open), closing after the lift. The crush: a shell of void slamming down over the circle (7), end stone bursting up |
| `inversion` | ender-violet star dust (`Fx2.stardust`, density 2, the guide's cap; its colour from its spec: `VolumePainter` now tints star dust with `Spec.color`, a quarter of the motes white-hot) drifting up through its whole circle (16 wide, 7 high) from the windup to the slam: bright enough to read by day, where dark void motes did not; a ring of void under each one it lifts; end stone chunks where each is slammed down |
| `sky_inversion` | a thin tether of void from its core following the flier, a wider beam of void swelling along it over the last 5 windup ticks, the strike a beam of void at its full reach at once, dying down as its window ends; void motes falling round the flier as gravity turns on it |
| ambient | no vanilla portal squares: every 40 ticks a puff of void motes drifting up round it |
| stage change | its own burst (`stageBurst`): a low shell of void round its feet, end stone breaking up, void motes rising; the surge's ring of void (`surgeSpec`, a ring pool out to 3.4) on its clip beat |
| intro | it climbs out of a rift: a whirlpool of void under it (`portalSpec`, 2.7 to its edge) from the start until it has closed; the ring of End portal frames (displays, kept: props) still rises and sinks round it; a burst of end stone at each fist on the grip (dust kept as accent); the roar a ring of void (`roarSpec`) |
| death | the blow a small sphere of void at its core; each crack end stone thrown off the part breaking loose; the void under it a whirlpool of void (`VOID_RADIUS` 3.1) from its beat to the close; the collapse a shell of void folding in over it, end stone, purpur and obsidian fragments flying apart and clattering round the void, void motes rushing up |

**Hits from the drawn shapes.**
- Every hit that reads an effect reads it as it was sent and last aimed: the handle's `spec()` (its seed filled in by
  `BossFx.start`), never the local spec it was made from.
- **The ender beam keeps its old reach (the coordinator's call).** It is its most-used attack and its answers are
  "leave the wedge or take cover", so it strikes everyone in the slice it swept, whatever their height: up to its
  blade's 4.5 over its ground (`enemiesInColumn`; the old zone reached 2.5 up), through `Fx2Hits.beamSweepHits` on the
  ground beam's specs as sent, levelled at the pivot and out to its full reach (`flatReach`), against the creature's box
  flattened to the beam's height: what the clients' ease crossed, seen from above. The cover ray from the pivot stays.
  The blade's top beam at 4.5 shows that a pillar does not help. `ColossusFxTests.enderBeamHitsAPlayerOnAPillar` (two and
  four blocks up, and the blade's top beam along the ground beam's line) replaced the pass-under test.
- gravity_well's pull reaches as far as the funnel is drawn (`wellRadius()`: `Fx2Hits.funnelRadius` at its rim), and
  the funnel is drawn open from its first tick, so one near its rim is pulled in full from the first pull tick; one just
  outside the rim is never pulled (tested). The channel ring still shows 16.
- sky_inversion strikes through `Fx2Hits.beamHits` on the strike beam as drawn (still needing sight and reach).
- Damage numbers and the hazard/blow classes are unchanged.

**Budget** (`EmpireFxMixTests.colossusStageThreeHolds`: its real running effects after its stage-3 change, four
players, its guard sent away; budgets 70k high; the last run of three, the numbers move a little with the random spots):
the gravity well with the storm's rifts still out 12 effects (cap 64), 29.8k high / 19.8k medium / 13.7k low; the rift
storm 22.8k, the barrage 17.0k, the inversion 16.0k, the ender beam with its blade 10.6k at high.

**Tests** (`ColossusFxTests`): the beam struck each player on the tick the drawn beam crossed them, its step a tick,
material void, at hip height; players on pillars two and four up are struck, its blade's top beam runs along the ground beam 4.5 over its ground; rift_blink's
rifts at both ends (and as it steps); rift_storm's discs at the rift spots for as long as they fire; the well's funnel as
wide as the pull, drawn open from its first tick, its reach the drawn rim (in just inside, never just outside), a
newcomer gets it at its age; inversion's star dust over the circle drifting up, gone when cut; sky_inversion's tether and
strike; the stage change's own burst. `EnderColossusTests`' intro, surge and death read the Fx 2.0 effects.

**Known limits.**
- The intro's portal frames are still displays: a late joiner sees the rift (a long effect) but not the frames.
- The stomp-like shells (void_slam, the crush) read as translucent lenses with a violet rim rather than a blast: the
  Stars lane's `Fx2.RIM` (light only) and `SPREAD` after the merge may help the slam's ring; no new primitive here.
- `portalEdgesToward` (a test hook) reports the round rift's lip (`PORTAL_RADIUS - PORTAL_RIM` to `PORTAL_RADIUS`).

**Shots** (`run/screenshots/ca_boss2_ender_colossus_fx_*.png`): `ender_beam_t10`, `_t10_night`, `_t14_eye`, `_t14_high_night`
(the three beams of void sweeping together), `ender_beam_t4_high`, `gravity_well_t-36_high` (the funnel open from the
windup's start), `inversion_t20_eye` and `_t20_eye_night` (violet star dust rising), `rift_blink_t-12_edge` (a rift seen
edge-on opens into an ellipse), `rift_blink_t-12_near` (right at the camera it is faded out), `rift_blink_t-14`,
`rift_storm_t30` and `_t30_eye_night`. Look verdict: the beam's blade reads at once as "it reaches up there too" and hides
nothing; the star dust reads at eye level by day and night, not from 30 blocks up by day; the rifts no longer turn into
spikes or giant pixels. The giant pixels in `rift_blink_t-4_eye_night` are the Colossus's own model stepping out of its
rift right beside the camera, not an effect.

### Effects polish pass (after the four lanes' merge)

Its shells of void are blasts now: `EmpireFx.blast` (the polish pass): a shell over the circle swelling to its size in its first ticks, drawn as a rim
(`Fx2.RIM`) where it is tall enough to read as one from a player's eyes, and a `SPREAD` ring racing out at its foot to
its edge in about half the shell's life (band `FOOT_BAND` 1.1, on its ring grid). A first try spread the shell itself at
a steady speed: it lagged far behind the hit (a tiny shell on the tick the whole circle was struck). Looks only: every
blast's hit is its zone, unchanged.
- void_slam: 3.0 high (`SLAM_SHELL`), a rim of void (clear face-on, dark edge-on, its silhouette glowing violet: RIM on
  void, new in this pass), its ring; the crush: 3.2 (`CRUSH_SHELL`), the same; rift_blink's lower slam (1.2) and the
  stage burst (1.2) plain, each with its ring (`RIM_FROM` 2.4: lower than that, a rim of void is edge-on all over from
  eye height and turns to a dark band);
- the death's folding shell: a rim of void with its glowing edge.
- **The inversion from above**: a ring of its ender-violet light round the circle on the ground (on its ring grid,
  `Fx2.RING`: its band's cost) for as long as the star dust drifts up, so the turned gravity reads from 30 up by day
  (`inversion_t10_high`), where the dust's motes are specks.
- `EnderColossusTests.newRings` leaves a blast's foot ring (spreading) out of the surge's rings.

## Warm-up before the Void Sovereign (Colossus and Sentinel polish from the reviews)

- **Sentinel drone flake** (`shieldHoldsUntilTheDronesFall`, 1 in 7: "a linked drone circles the Construct, 0.899 blocks
  out"). Confirmed with a per-tick log of the drones' distance from the Construct and from their orbit spots: the drones
  spawned 4.8 to 4.9 blocks out, their spots started 5.8 to 7.6 blocks away (the phases were 0 and 180 degrees whatever
  the spawn angles), one drone flew across the Construct (2.5 blocks out and falling at the assert), and the other
  reached its spot and fell behind it again (0.46 to 1.65 blocks behind: the spot moved 0.18 blocks a tick, the drone's
  flying move control tops out at about 0.11). Now (`ShieldDrone`): each linked drone starts at its own spawn angle,
  its spot there as its spawn ends (`startPhases`; two closer than `MIN_GAP` 120 degrees are pushed apart evenly, so
  neither crosses the middle); the spot moves `ORBIT_SPEED` 2 degrees a tick (0.12 blocks); and a linked drone is moved
  to its spot directly (`GuardGoal`: its velocity set toward the spot each tick, at most `GUARD_STEP` 0.4 blocks a
  tick, blocks still stop it), not through its move control. The orbit angle is `floorMod(2 * gameTime, 360)` (the old
  `gameTime % 100000` jumped by 120 degrees every 100,000 ticks). The test waits until each drone has reached its spot
  (within 0.5), then asserts it keeps up (within 0.5), circles 3.4 blocks out (within 0.5) and that the two keep at least
  110 degrees apart.
- **portal_ambush cut mid-hold** (a stagger, a scene, its death, `abortAttack`): `onEnd` now lets the victim go through
  `letGo`, the throw's own fallback: where it is held if there is ground under it, else at the Colossus's feet. Before,
  the victim dropped from the fist about 1.7 blocks out, over the void at an island's edge.
  `ambushCutOverTheVoidDropsAtItsFeet` (a pig on a platform 28 blocks up, the ground under it broken away in the turn,
  the hold aborted) failed on the old code with exactly that (1.72 blocks from its feet) and passes now.
- **The intro's hands** (clip ticks 5-7 crossed the ground 3.4 to 3.8 blocks out, past the portal's rim, the arms
  raised wide): the arms now reach straight up while under the ground (tilted back against the body's lean, so the
  hands rise vertically), the Colossus starts 6 pixels deeper (-118, so the fingertips stay under until tick 4), and the
  fists swing out to hover 6 pixels over their grips at tick 11 (solved) before they come down on "grip". `pool_check`
  asserts it every half tick: until tick 11 every point where an arm crosses the ground lies on the black pool, from
  then to 20 on the pool or its rim (0.00 past it now). The forearms overlap the torso 2.5 units at tick 10 (under the
  ground; 2.4 before).
- **The intro's facing** (superseded): `introFollowsTheClip...` failed 2 runs in 8 here ("a fist on the rim: 2.49 out,
  the pool's edge 2.85"), the portal some 25 degrees off the body by tick 3. The warm-up held the Colossus's facing
  through the INTRO scene with a lane-local `introYaw`; that hold is gone since the Sovereign's fix round 2: the base
  holds every boss's intro facing now (898aa0c, `holdFacing` in `beginIntro`; see "Fix round 2" under the Void
  Sovereign).
- **The death's tabard and shins**: see "Checks" above (`tabard_clear`, the hip, `ground_check`).
- **`blend_stagger` shots**: the frames (1-5 and 7 after the hit) mostly showed the idle. `colossusSequence(...,
  awaitStagger)` now shoots the hit (`_hit`), steps the game a tick at a time with unnamed probe steps until
  `isStaggered()` (at most 12; it logs how many ticks it took), and counts the frames from there. The log says the
  stagger begins 1 tick after the hit; what kept the frames on the idle is that the stagger clip comes on screen
  `clipLag()` (6) ticks after the stagger begins. So the frames are now 1, 4, 5, 6, 7, 8 and 10 ticks after the stagger
  began: still idle at 1 to 5, the clip coming in at 6 (rocked back, arms out), the kneel by 10. The hit's red tint is on
  every frame (the game is frozen within its 10 ticks), as in the stage-b shots. `client/Showcase.java` changed in the
  Colossus's own steps only (`colossusBlendShots`, `colossusSequence`).
- Only `ender_colossus.animation.json` changed among the animation files; every other boss's and minion's file
  rebuilds byte-identical.


## Void Sovereign

Stage a (mechanics, minion, texts, tests), its fix round and stage b (the animation set, the strict check, timed scene
effects, the full tour) are done. Code: `abyss/VoidSovereign.java`, `abyss/VoidWraith.java` (its lifecycle guard and
knockback), `test/VoidSovereignTests.java`, `test/PullMedia.java`; art: `tools/art/bosses/void_sovereign_anims.py` (the
model script `void_sovereign.py` builds its clips). `fullAnimationSet()` is true. The Fx 2.0 effects come in the later
effects pass for every boss (see "Effects for Fx 2.0").

### Moveset and numbers

Damage stays within its 1.x range: single hits 8 to 26 (the black hole's 8 the weakest, void_cleave's 26 the
strongest; the Unmaking's 22 is the ultimate's, as in 1.x). Windows are windup / active / recovery in ticks, numbers
before the boss damage multiplier and armour.

| Attack | Stages | Windows | Range | Cooldown | Weight | Damage | What it does |
|---|---|---|---|---|---|---|---|
| `void_cleave` | 1-3 | 16 / 4 / 10 | 0-6.5 | 60 | 14 | 26 + Wither II 5 s | cone (half angle 70, reach 6.5) before it toward its target; a push of 1.2 |
| `void_meteors` | 1-3 | 12 / 40 / 20 | 0-40 | 110 | 12 | 18 + Wither II 4 s | 7 meteors, one every 6 ticks, each on its own circle (3) round a creature in reach in turn (its target first, then players, then mobs after it or tamed animals), landing 20 ticks after its launch; a creature takes at most one of a run's meteors every 12 ticks |
| `black_hole` | 1-3 | 14 / 60 / 12 | 0-24 | 160 | 10 | 8 every 12 ticks in its core | a vortex on the ground under its target (its core, 2.2, fills in the windup; the pull's reach, 14, shows as a ring line round it); through ACTIVE it pulls everyone within 14 toward it, 0.03 a tick at its edge to 0.072 at its middle (see "The pull") |
| `abyssal_rend` | 1-3 | 20 / 4 / 16 | 0-15 | 100 | 11 | 20 + Darkness 8 s | cone (half angle 30, reach 15) before it |
| `shadow_step` (new, gap closer) | 1-3 | 14 / 4 / 12 | 6-30 | 90 | 11 | 20 + Wither I 3 s | the cleave's cone (half angle 60, reach 5) shows from the start 2.5 blocks behind its target (its back to where it looks), pointing at it; it steps out of the shadows there on tick 8 (the spot checked again first) and cleaves on the impact; a push of 0.6 |
| `void_snare` (new, anti-air) | 1-3 | 12 / 6 / 12 | 0-40 | 120 | 10 | 12 + grounded | a chain of void from its chest to the flier widens through the windup; it strikes on the first ACTIVE tick with sight and reach (the grounding holds even if the flier's immunity swallows the damage) |
| `wraith_call` | 2-3 | 15 / 4 / 11 | 0-40 | 240 | 8 | none | 2 + stage Void Wraiths (3, 4) round it, at most 4 of its own alive |
| `collapse` | 2-3 | 25 / 4 / 11 | 0-30 | 180 | 9 | 12 | a circle (2.5) on the surface round each of up to 6 creatures in reach (chosen as the meteors choose them; the surface: the highest ground in the circle within 1.5 of the ground under it, never a hole's floor); on the impact the ground in each caves in a block deep (timed edits, tag `collapse`, back after 200 ticks) |
| `void_chains` (new) | 2-3 | 16 / 80 / 12 | 0-16 | 300 | 9 | 10 per yank | up to 3 creatures in reach and sight (chosen as the meteors choose them) chained to it, the chains widening through the windup, the leash (8) a channel ring round it; through ACTIVE whoever is more than 8 blocks off (horizontally) is yanked back toward it and hurt, at most once every 20 ticks; a chained flier is dragged down (grounded) as the chains lock |
| `unmaking` (ult) | 3 | 20 / 70 / 20 | 0-40 | 200 | 10 | 22 per blast | `mobile()`: four blinks 18 ticks apart, each at the next creature in reach in turn: a circle (5) on ground beside it shows, it steps out there 6 ticks later and blasts 14 ticks after the circle showed (ultimate damage, a push of 1.6) |
| `abyssal_throne` (new) | 3 | 30 / 6 / 14 | 0-24 | 900 | 8 | 8 every 20 ticks where the floor is gone | arena edit; see "The abyssal throne" |

**Effective totals** (what lands on one player standing in it, damage immunity included):

| Move | Lands | Total |
|---|---|---|
| `void_cleave` | 1 | 26 |
| `void_meteors` | at most 4 (meteors 6 ticks apart: the salvo's own gap of 12 lets every second one land, as 1.x's immunity did) | up to 72 |
| `black_hole` | one core hit every 12 ticks of its 60 ACTIVE ticks (1.x: 8 every 5 ticks, of which immunity let every second land) | up to 40 (since B1: 24, its damage over time at most once a second, BALANCE.md Task 31) |
| `abyssal_rend` | 1 | 20 |
| `shadow_step` | 1 | 20 |
| `void_snare` | 1 | 12 |
| `collapse` | 1 (one per creature, even where two circles overlap) | 12 |
| `void_chains` | one yank every 20 ticks while more than 8 blocks off | up to 40 |
| `unmaking` | 4 blasts 18 ticks apart, if it is in every circle (each blink goes to the next creature in turn) | up to 88 (since B1: 66, at most `UNMAKING_HITS` 3 blasts a creature a cast, BALANCE.md Task 31) |
| `abyssal_throne` | one every 20 ticks while standing where the floor is gone | 8 a second |
| `shadow_rend` | step, cleave, rend: each lands (their hits are 30 and 30 ticks apart) | 66 |
| Void Wraith | vanilla vex | 8 per hit |

Combo `shadow_rend` (stage 2 on): shadow_step, void_cleave, abyssal_rend; weight 10, cooldown 400, range 6-30. No
link skips its windup.

Minion: its own Void Wraith, unchanged in kind (40 health, 8 damage, Darkness 5 s on a hit), not a `BossMinion`
(spec: "the existing Void Wraith, unchanged"; guide 2.4: no `minionType`, `minionsOnStageChange()` false, `shownMinion()`
the wraith). None arrive with the stage changes; wraith_call brings them.

### What I decided where the spec was open

- **Anti-air** ("void chains pull fliers, plus grounded"): a separate attack, `void_snare`, from stage 1: an `antiAir()`
  attack must be gated on `airborne` exactly (rule 4.9), and the spec puts void_chains in stage 2. void_chains itself
  drags a chained flier down too. Eleven attacks: the spec's ten plus the anti-air move (as the Sentinel and the
  Colossus).
- **void_chains' leash** is measured from the Sovereign (it stands through the attack, so the leash is the ring it
  shows), horizontally. The yank throws the victim back toward it, to about 5 blocks from it (speed (d - 5) / 6.9,
  0.4 to 1.4, up 0.4), through `SafePush`.
- **abyssal_throne's "into the void"**: the floor crumbles a block deep, and the zone over what is gone hurts: a pit
  you can step out of, not a drop. A deeper pit (two blocks) cannot be jumped out of, and a player who fell in would
  sit in the hurting zone until the ring came back (up to 20 s). What holds now (fix round): the Sovereign's own
  crumbling never deepens a pit that is open already (its collapse pits, a throne ring, a natural hole: `crumble` skips
  a column whose floor is more than 0.5 below the ground it is measured from, or has a boss edit over it; that ground
  is the surface, never a hole's floor: the throne's measured once as it starts, the collapse's round its victim, see
  "Fix round (stage-b review)"), and the
  Abyss's own cracking stone does not crack under one of its pits, nor under a natural hole beside one, while the pit
  is open (`AbyssalStoneBlock.pitFloor`). What it does not stop: the Abyss cracking its stone elsewhere as in 1.x (a
  player standing still on natural abyssal stone away from the pits sinks a block, then another), so a two-deep hole
  the Abyss made itself can lie in a ring; the ring leaves it as it is, and its zone hurts there as anywhere in the
  ring.
- **The collapse** (1.x: it set the Abyss's crumbling stone under each player crumbling through its own block ticks,
  outside any record, and the block came back through a raw scheduler a minute later, lost on a restart) now caves the
  ground in through timed arena edits, the same block-deep rule, and deals its hit through the circles it showed. It
  caves in nothing while a throne runs (a pit in a trench would be two deep).
- **Wraith cap**: 4 of its own alive at once (the framework's boss-minion cap, spec 1.9); wraith_call needs room and
  `fights.bossMinions` on. 1.x had no cap (3 more every 12 s). It keeps its wraiths' UUIDs (saved), so the cap counts
  one wherever it roams (a vex flies after its target; the stage-a 64-block box missed one that had flown off). A
  wraith in a chunk that is not loaded is out of the fight and not counted; when it comes back, its own 20-tick check
  reports it again, so for up to 20 ticks a fifth could be about.
- **Hiding**: shadow_step when it can start, else a plain step out of the shadows behind the hidden target (or round
  it). Never the framework's teleport. It is a blinker, so no arena edit.
- **The combo** starts at stage 2 (the spec names no stage; as the lane's other two).
- **The black hole's pull** (1.x: 0.09 to 0.17 a tick, nobody could leave it) is now walkable (trap 10): see below.
- **Its effects never touch its own wraiths** (rule 4.12): `isAlly` counts its own Void Wraiths, so `enemiesIn` leaves
  them out (and their damage never reaches it).
- **No-ground fallbacks** (rule 4.8): shadow steps and blinks only to a spot with ground from 2 above to 3 below the
  creature's feet and room for its body, within the home leash (none: the move does not start, or that blink is
  skipped); the vortex stands on the ground under its target, else on its own ground; a collapse circle needs ground
  under its creature (else none there); a meteor over no ground lands at the height of the creature it was aimed at.
- **Stage changes** keep the 1.x burst and message (visual only, rule 4.6); its arena changes only with the throne and
  the collapse, so no stage-change edit.
- **The Codex** still says "four phases" (guide chapter, shared): one for phase 3.

### The pull (trap 10)

black_hole pulls every enemy within 14 blocks of the vortex (horizontally toward it) by p(d) = 0.03 + 0.003 (14 - d) a
tick: 0.03 at its edge, 0.072 at its middle. The server's velocity for a player settles at p * 0.546 / (1 - 0.546) =
1.2 p: at most 0.087, under a walker's 0.098 (sprinting 0.127). So anyone can walk out, slowly near the core (net
0.011 a tick at 1 block off it, 0.024 at 3.5 blocks), and whoever stands still drifts into the core (from 3.5 blocks off
in about 20 ticks). `blackHoleCanBeWalkedOut` models it as the trap says (the server's velocity replaced each tick plus
one tick of a walker's push; test players have no physics): the walker from 3.5 blocks never reaches the core and is
not hurt, the one standing 3.5 blocks off is drawn in and hurt, the settled velocity stays under 0.098. Since the fix
round (I1) each victim is pulled by `SafePush.walkablePull(victim, p(d))`: the same on land, and on packed ice, in water
and in the air (a sprint-jump) cut until it settles at 0.9 of the victim's own push there; the test checks a walker on
ice, one in the air and a pig swimming too (see "Fix round 2"). **To be confirmed by hand in a real client.**

### The abyssal throne

- As it lands (the attack's impact) the throne starts round the ground the Sovereign stands on: six rings of 2 blocks
  from 18 down to 6 blocks out. That ground's height is measured once, there (the surface under its body: the highest
  ground under it within 1.5 of its middle column's, so a hole under its middle does not count), and saved
  (`ThroneY`): never again from the middle column, which may sink while the throne runs. Ring k (0 the outermost) shows a warning ring zone for 40 ticks, then crumbles at
  40 + 72 k ticks (the last at 400: "for 20 s"). 40 ticks after the last, the rings come back one every 20 ticks, the
  innermost first (the last at 540). The floor within 6 blocks never crumbles: stand there, by the Sovereign.
- **A ring crumbles** column by column (`crumble`): the floor block (found by `ZoneGround.groundY`, from 0.5 below to
  1.5 above the throne's ground) becomes air as a timed edit tagged `throne` that ends at that ring's restore time (so
  the level restores it, also with the Sovereign unloaded), only if it is a whole block, nothing stands on it (the block
  above is air, and no boss edit: no snow layer, candle, pot, head, dripstone or plant; a slab or a candle as the floor
  is left), no item frame or painting hangs on it, and a whole block is under it: the drop is one block, never two,
  never into a cave or the void (trap 12). Abyssal stone that has begun to crack (`CRACK` 1-3) is left: it crumbles on
  its own, and the record would have brought it back cracked for good (its crack ticks are gone with the block, and
  `stepOn` cracks only a whole one). Players fall a block; the restore unsticks them (ArenaEdits).
- **The zone over what is gone** (a ring zone from the innermost ring gone out to 18, `Telegraph.moving()` re-made every
  5 ticks with a life of 6, `arenaZone`: it belongs to no attack) hurts every enemy in it every 20 ticks (8). On the
  tick a ring crumbles or comes back the shown zone goes and a new one comes at once (it used to wait up to 4 ticks for
  its next step). Columns that did not crumble (refused, a candle, no floor) are in the zone all the same: one rule for
  the whole ring.
- **Saved** (trap 5): its start, middle, ground height and the rings crumbled are in the Sovereign's NBT;
  `passiveTick` runs it from there, so a reload picks it up. After a load the rings not crumbled yet go in ring order
  (`rescheduleAfterLoad`): each at its time in the schedule, or, if that came while the Sovereign was away (or is so
  soon that its warning would be cut short), after a fresh warning of 40 ticks, and at least 72 ticks (`THRONE_STEP`)
  after the ring before it, so never two at once. A ring that would then be open for less than `THRONE_MIN_OPEN` (60
  ticks, or its own time in the schedule if that is shorter: the innermost ring's is 40) before it comes back does not
  crumble at all, nor do the rings inside it (they come back sooner). Rings crumbled before the unload stay as they are;
  their edits end on their own. A throne saved without `ThroneY` measures it once at its first use. It runs outside scenes and while staggered; a Sovereign that dies stops it (its
  death restores every edit).
- **Arena changes off** (`arenaChanges=false`, mob griefing, claims): nothing crumbles; the warnings and the zone come
  and hurt the same (rule 4.4's stand-in is the zone itself).
- Once at a time (`when`: no throne running), stage 3 only, cooldown 900.

### Its Void Wraiths (trap 11)

`VoidWraith` (a vanilla `Vex` underneath, lane-owned) now knows the Sovereign that called it (UUID and where it was,
saved). Every 20 ticks it looks for its Sovereign alive and loaded (and reports in: the cap counts it); without it, it
leaves (discarded) at once when the 3x3 chunks round where the Sovereign was have their entities loaded, else on the 5th
miss in a row (`BossMinion`'s rule). The Sovereign's `die()`, once it has really died, kills its wraiths with no loot,
no XP and no kill credit (`getKillCredit` null, as the Colossus's guards: no kill stat, score or trigger for the player
who hit it last); its `remove()` for good discards them. Wraiths of the Abyss's own spawning have no Sovereign and are
as before.

### Interplay (trap 7)

void_chains during a throne only while the Sovereign stands on the throne's safe disk (`when`): its leash is 8 round
the Sovereign, the safe disk 6 round the throne's middle, so off the disk the leash could lie over the trenches and
leave no spot both inside it and unhurt for 80 ticks; from the disk the two overlap round the Sovereign itself (fix
round; stage a said the leash kept players on the disk, which held only with the Sovereign at the middle). collapse
caves in nothing during a throne; the Unmaking's blinks may step into a trench (it stands a block lower there); the
black hole may pull players off the safe disk toward the trenches, but the pull is walkable. void_snare starts only at a
flier in sight (`hasLineOfSight` in its `when`: it was wasted through walls). No move takes another's answer away.

### Framework additions (shared files touched)

| File | Change | Why |
|---|---|---|
| `client/Showcase.java` | `sovereignShots()` and its helpers (`sovereignStage`, `sovereignSummon`, `sovereignAttackShot`, `sovereignForce`, `sovereign`, `sovereignArenaShots`, `showWraith`, `showSovereign`, `sovereignMinionShots`), one call in `build()` | the lane's shots |
| `datagen/LangGen.java`, `LangGenDe.java` | `voidSovereign()`: eight hints | texts |
| `tools/art/timings/void_sovereign.json` | rewritten | the new moveset (the other files rewrite to the same content) |

No framework class, no shared validator and no animation file changed in stage a. `abyss/VoidWraith.java` is the
lane's own.

Fix round (after the stage-a review):

| File | Change | Why |
|---|---|---|
| `abyss/AbyssalStoneBlock.java` | `stepOn` does not start cracking where `pitFloor`: an arena edit over the block, or beside the space over it (read through `ArenaEditData.isBossPlaced`) | the Abyss's stone cracked the floor of the Sovereign's pits (and of a natural hole beside one), making them two deep |
| `boss/BossKnockback.java` | `interface Ally { boolean fightsForBoss(); }` and one clause in `bossSide` | the Void Wraiths are no `BossMinion`s: their knockback must count as the boss's (fix round 2) |
| `empire/EnderColossus.java` (the lane's) | gravity_well through `SafePush.walkablePull`; the `introYaw` hold removed; the crush and the throw through `SafePush.of` | I1; the base holds the intro's facing; no raw push on an enemy |
| `empire/SentinelConstruct.java` (the lane's) | the charge's shove, the laser's sweep and `pushAway` through `SafePush.of` on the combined velocity | no raw push on an enemy (guide, base 51a4094) |

Stage b:

| File | Change | Why |
|---|---|---|
| `client/Showcase.java` | the stage-b tour in the Sovereign's own steps: `sovereignTarget`, `sovereignCard`, `sovereignIntroCam`, `sovereignFront`, `sovereignFrontDir`, `sovereignEye`, `sovereignPoseShot`, `sovereignIntroSummon`, `sovereignIntroShots`, `sovereignSceneShots`, `sovereignDeathShots`, `sovereignBlendShots`, `sovereignSequence`, `sovereignLoopShots`, and the calls and the AnimCheck result step in `sovereignShots()` | the tour |
| `tools/art/timings/void_sovereign.json` | rewritten (`-PwriteTimings`) | `fullAnimationSet`, the attack blend 4, the beats and points; the other files rewrite to the same content |

No animkit, bosslib, validator or other boss's file changed in stage b (`bosslib.SPIN_WRAP` already folds the Sovereign's
halo and star).

### Borrowed clips (stage a; every attack has its own clip since stage b)

| Attack | Plays |
|---|---|
| `shadow_step` | `attack.void_cleave` (28 ticks; the attack lasts 30) |
| `void_snare` | `attack.abyssal_rend` (40; 30) |
| `void_chains` | `attack.black_hole` (60; 108) |
| `abyssal_throne` | `attack.collapse` (40; 50) |

The 1.x clips of `void_cleave` (28), `void_meteors` (50), `black_hole` (60), `abyssal_rend` (40), `wraith_call` (30),
`collapse` (40) and `unmaking` (60) stay until stage b; the attacks are now 30, 72, 86, 40, 30, 40 and 110 ticks long
(the base loop takes over after a clip). void_cleave's, abyssal_rend's and wraith_call's impacts are on the 1.x hit
ticks (16, 20, 15); collapse lands at 25 (1.x: its circles at 10, the hit 25 later).

### Effects for Fx 2.0

The user asked for real effects instead of particle clouds. They are not part of stage b (the coordinator moved them to
one effects pass for every boss): stage b keeps the effects at stage a's level (particles, and block-display beams for
the chains and the snare), timed to the clips. What Fx 2.0 should make for the Void Sovereign:
- **the rift**: the shadow step's two ends (a tear of void where it sinks and where it comes out), the Unmaking's
  blinks, the wraiths' arrival, and the intro's forming (it kneels as it forms out of the void: a rift closing round it);
- **the throne's pits as void**: each crumbled ring's trench drawn as a fall into the starry void (a void surface a block
  down, tendrils rising along the zone's edge), not just an air gap over the stone below;
- **the black hole**: the vortex (a turning disc of void with tendrils spiralling in from its reach) instead of reverse
  portal particles;
- **the meteors**: their fall (a streak of crying obsidian and void) and their impact (a crater flash, shards flung);
- **the chains**: real chains or tendrils of void from its chest to each victim (and the snare's) instead of the
  stretched block displays;
- beyond those five: **darkness** (the rend's wedge as a sheet of darkness tearing along the ground, the stage-3 aura,
  the collapse's cracks) and the scene beats now timed to the clips (the star kindling in the intro, the surge's ring,
  the halo's shatter and the star's implosion in the death), which are particle bursts today.

### Showcase (stage a)

`Showcase.sovereignShots()`, run with `-PshowcaseOnly='boss2_(void_sovereign|minion_void_wraith).*'`, shots in
`run/screenshots/ca_<step>.png` (backed up in `run/screenshots_backup/sovereign_a/`), on a stage of abyssal stone over
deepslate (two blocks thick, so the floor can crumble; the second layer is cleared at the end):
- every attack frozen 2 ticks before its impact (its zone, no suffix), earlier (`_m<k>`) and after it (`_t<k>`):
  void_cleave's cone; the meteors (`_t1`, `_t9`, `_t21`: the first circle and its crying obsidian falling, more, the
  first landing); the black hole's core and the ring line of its reach, two husks pulled; abyssal_rend's wedge;
  shadow_step (`_m8`: the cone behind the stand and the smoke where it will come out; then out behind it, the cleave);
  the snare on an elytra stand; wraith_call (close: its wraiths); the collapse's circle and its pit; void_chains (the
  leash ring, the chain to a stand 11 blocks off, then the stand yanked inside the ring); the Unmaking's circles, its
  blink and blast; abyssal_throne's windup;
- `_arena_before`, `_arena_during` (two rings gone, the third's warning), `_arena_throne` (all six gone round the
  floor within 6 blocks), `_arena_ground` (from the floor that remains, the zone over the trench), `_arena_after`
  (matches before: the floor whole, nothing left);
- `boss2_minion_void_wraith` (close up), `_spawn` (wraith_call's arrival in soul fire), `_death`, and
  `boss2_void_sovereign_minion` (two wraiths beside it).

### Gotchas

- **The GameTest floor is one block thick over air**: a floor that crumbles only where the drop is one block crumbles
  nothing there. The crumbling tests lay a second layer under it (`VoidSovereignTests.thickFloor`) and put the old
  blocks back; the showcase's stage is two layers thick for the same reason (and clears the second at the end).
- **Off the 16x16 test floor the ground is two blocks lower** (the superflat world's surface), so the throne's outer
  rings find no floor within 1.5 blocks there and crumble nothing: its tests watch rings 4 and 5, which lie on the floor.
- **A throne loaded from NBT** (`throneTag`) is the quick way to test late rings: a throne begun some 390 ticks ago
  crumbles its innermost ring within ticks. Mind the test players' first 60 ticks of invulnerability when picking the
  start.
- **Rings come back inside out**: a test that waits for its pulses past a ring's restore time sees that ring's player
  out of the zone again (the first version of the arena-off test asserted after ring 5 was back).

### Fix round 2 (the framework's follow-ups, after the stage-a review)

- **Wraith knockback** (the coordinator's item): a Void Wraith is a vex, not a `BossMinion`, so the framework's knockback
  listener (`BossKnockback`, base 96e33eb) ignored its hits, and one could knock a player off an edge of the Abyss.
  `BossKnockback.Ally` (shared, additive: an interface and one clause in `bossSide`) lets an entity fight on a boss's side
  while it says so; `VoidWraith` implements it while it has a Sovereign, so the hit's own knockback (vanilla's 0.4 from
  `LivingEntity.hurt`) is made safe by the listener, and its melee (`doHurtTarget`, vanilla's written out) sends any
  explicit knockback (a Knockback weapon) through `BossKnockback.knockback`. A wild wraith of the Abyss knocks back as
  vanilla. `wraithHitByTheVoidIsMadeSafe`: a player a block from a ledge's edge, the wraith on the far side; vanilla's
  0.4 would land over the void, the Sovereign's wraith's lands on the ledge, a wild wraith's is vanilla's (failed on the
  code before: the full 0.4).
- **I1, walkable pulls** (`SafePush.walkablePull`, base 81d9571): black_hole and the Colossus's gravity_well pull each
  victim by `walkablePull(victim, landPush)` every tick. On land nothing changes (0.03 to 0.072, all under the 0.0733 cap);
  on packed ice, in water and in the air (a sprint-jump) the pull settles at 0.9 of the victim's own push there.
  `blackHoleCanBeWalkedOut` and `gravityWellCanBeWalkedOut` gained a walker on packed ice, one in the air (a jump up,
  held) and a pig swimming in a pool (`PullMedia`, the lane's test helper: trap 10's model with each medium's drag and
  own push; the pig swims for real). On ice and in the air the walkers are never drawn closer than they began (the black
  hole: from 3.5 blocks; the well: from 7.6, just outside its crush circle, never lifted or crushed), their settled pull
  below their own push (0.0203 of 0.0225 on ice, 0.0176 of 0.0196 in the air); the pig settles below a swimmer's push
  (0.0196). The old pulls settled at 0.25 (the well) to 0.62 (the black hole 3.5 blocks out, in the air) a tick there (each test failed on the code before). **To be confirmed
  by hand in a real client** (test players have no physics).
- **The Colossus's intro hold** (`introYaw`) is gone: the base holds the intro's facing now (898aa0c, `holdFacing` in
  `beginIntro`). The full suite ran 10 times in a row with it gone: `introFollowsTheClipInTheFullIntro` and
  `...VeteransIntro` passed every time (all 429 tests in each run).
- **No raw push on an enemy** (the guide's new checklist item, base 51a4094): the lane's code was grepped for `push(` and
  `setDeltaMovement(` on enemies. The Void Sovereign's pushes all went through `SafePush` already (and its pull through
  `walkablePull`); three of the Sentinel Construct's (the charge's shove, the laser's sweep, `pushAway`) were raw
  `e.push` after a hit, and two of the Ender Colossus's (gravity_well's crush, the ambush's throw) set a velocity
  without it: all now `SafePush.of` on the combined velocity (unchanged wherever they land on ground).

### Animations (stage b)

`void_sovereign_anims.py` on animkit, after `ender_colossus_anims.py`: `TIMINGS`, `CHECK`, `POSE`, `SHEETS`, `legs()`
(`animkit.rig.BodyLegs`: its legs hang from "body"), `ATTACKS = attacks.Attacks(TIMINGS, stage_base=...)`, `finish(c)`
last. `fullAnimationSet()` is true; the strict `AnimationTests`, the export's lead check and validate's contract check
pass. No attack skips its windup in a chain, so there are no `_chain` clips. The model script (`void_sovereign.py`)
builds the same set (`clips()` delegates), its geometry and textures byte-identical.

| Clip | Ticks | Stage | What it is |
|---|---|---|---|
| `idle`, `idle_p2`, `idle_p3` | 80, 64, 48 (loops) | 1, 2, 3 | a sovereign at rest, breathing slowly, the claws curling, the crown swaying → restless: the shoulders heave with each breath, the arms lift out and the claws flex, the crown's shards pulse outward, the star throbs → ravenous: each breath bows it forward and sinks it on its knees, the arms spread with the claws twitching, the shards flare wide, the star blazes, a fine shudder |
| `walk`, `walk_p2`, `walk_p3` | 48, 40, 36 (loops) | 1, 2, 3 | a processional step-and-close, the feet together on the first frame and halfway (see below): a slow, stately procession, the cloak trailing → heavier, the shoulders rolling into each step, the arms out → a stalk, quicker and longer steps, leaning into each, the arms flung wide |
| `intro` | 120 | 1 | kneeling as it forms out of the void, head bowed, claws on the ground (solved), its halo gone and its star dark, the crown's shards lying on the floor round it; they rise and gather into the crown ("rise" 6, the last back by 30), the halo grows back; the star kindles on "ignite" (22); it rises onto its feet, standing on "stand" (36, before the veterans' cut at 40); looks about (44-60); gathers (60-68) and roars on "roar" (70: arms flung up and out in a V, head back, the crown flared, the star blazing); settles into the idle's pose (86-108) |
| `phase2` | 70 | 2 | jolted (0-3), hunches with its arms drawn in before its star (3-14), the surge on "surge" (16): arms flung up and out in a V, chest out, head back, the crown flared, the halo grown, the star blazing, the cloak flung up; holds shaking (to 44); back to the base pose by 62 |
| `phase3` | 70 | 3 | doubled over (0-4), rises with its arms climbing over its head (5-14), the surge (16): arms thrown up and out, head back, a roar, the crown flared further; holds shaking; back to the base pose by 62 |
| `death` (held) | 140 | 1 | rocked by the blow (0-5); clutches its guttering star with its right claw, reeling back a step (5-28); the halo breaks on "halo" (30: it flares and shrinks to nothing) and the crown's shards fall to the floor round it (32-58, solved in the crown's moving frame, so a landed shard lies still); sinks onto both knees ("kneel" 62), claws on the ground (solved), head hanging, the star dimming; shudders as the star flares one last time (84-95) and implodes on "collapse" (96): it arches back, arms flung out; slumps and fades into the void from its claws, crown and cloak inward (102-128: "fade"); removed at 140 |
| `stagger` | 50 | any | rocked back (0-4), drops onto its right knee, the left foot stepped forward, its right claw on the ground (solved) and the left on its knee, head hanging, the star dim, the crown's shards sagging, twitching (17, 26, 33); pushes back up (38-50) |
| `phase` | 40 | any | the 1.x clip, kept: the AI's grounding pulse falls back to it |
| `attack.void_cleave` | 30 | 1 | winds its right claw back behind its shoulder, the torso turned away (0-11), sweeps it across before it at 16, the left arm flung back; follows through; recovers |
| `attack.void_meteors` | 72 | 1 | raises both arms to the dark, the crown lifting and its shards flaring (0-10), then a thrust of one claw on each launch ("launches" 12, 18 ... 48, the right first); lowers its arms (50-66) |
| `attack.black_hole` | 86 | 1 | cups the dark before its star, which swells (0-11), thrusts it out at 14, holds the pull with both claws out, straining and shaking (14-72) |
| `attack.abyssal_rend` | 40 | 1 | raises both claws high over its head, arching back (0-16), rakes them down in a violent X at 20, bowed over them |
| `attack.shadow_step` | 30 | 1 | sinks into a crouch, the cloak wrapping forward and the arms drawn in (0-6), drawn thin into the shadows (the body's x/z squeezed, 6-8), steps out of them at 8 ("step", the server's teleport) wide and low, its left claw already wound back, and cleaves backhand across at 14 |
| `attack.void_snare` | 30 | 1 | leans back and raises its right claw to the flier, open (0-8), clenches it (8-11), and hauls it down to its hip at 12 with a heave of its whole body; holds the haul, straining (12-18) |
| `attack.wraith_call` | 30 | 2 | its left claw raised to beckon, the right flung low and wide, the cloak billowing up as its wraiths tear free at 15 |
| `attack.collapse` | 40 | 2 | rears up with its claws raised high (0-20), drives both into the ground before it at 25 in a deep crouch (both claw tips on the ground, solved and asserted: `CONTACT_TOL` 1 pixel), holds them there, shaking |
| `attack.void_chains` | 108 | 2 | sweeps its arms back and out, coiling (0-12), flings them forward, claws open, as the chains lash out (12-16), clenches its fists as they lock at 16 and holds them taut at its waist, leaning back, heaving every 20 ticks and shaking (16-94); lets go (96-108) |
| `attack.unmaking` | 110 | 3 | rises off the ground on the void (its feet hanging, toes down), arms spread, the crown flung wide (0-18); four times drawn thin into the void and out beside one of them ("appear" 26, 44, 62, 80), gathers (3 ticks) and blasts on "blast" (34, 52, 70, 88) with its arms thrust out; sinks back (88-110) |
| `attack.abyssal_throne` | 50 | 3 | spreads its arms wide and low over the floor, sinking as the ground shudders (0-14), rises tall with its arms sweeping up overhead, the crown lifting, the star swelling (14-26), brings its claws down and out to its sides at 30 (the rings begin), palms down, chin raised; holds (30-36) |

- **One base pose for every stage** (a deviation from the spec's "each phase also changes the posture"). Its halo and
  chest star spin (the halo 60 degrees a loop, the star 180: their symmetry steps; `bosslib.SPIN_WRAP` folds them back
  at the export), so "main" blends 0 ticks (guide rule 13). An attack that runs in every stage must start and end on
  stage 1's base pose (the contract), and "main" then cuts straight to the stage's idle: with stage postures every such
  attack's end would pop into the stage-2/3 crouch, and so would the single stagger clip. So all three idles, both
  stage changes' ends, the stagger and every attack start and end on the rest pose.
- **The idles stay near that pose** (since the fix round). "main" also cuts from whatever frame an idle is on into the
  stagger, the death (always from stage 3) and the walk. Stage b's idles sank and crouched mid-loop: idle_p3 at tick
  24 had the shins at 51.8 degrees and the thighs at 32 (idle_p2: 31.6 and 20, the stage-1 idle 18.2 at the shins),
  so those cuts popped by up to 52 degrees (stage b's notes said "3 and 5 degrees of hunch": that was the walks' torso
  only). The legs are straight in the rest pose (thigh 15 and shin 17 pixels in line), so a tenth of a pixel of sink
  bends the knees 10 degrees: no idle sinks or rolls the pelvis now. `base_check` asserts every rotation within 10
  degrees and every position within 2 pixels of the base pose at every frame of each stage idle (now at most 7.4, 8.1
  and 9.1 degrees, 1.1, 1.5 and 1.7 pixels: the stage-1 claws, the cloak in stages 2 and 3, a crown shard). A stage
  shows in its timing (one slow breath a loop; two restless ones; two quick ones with a shudder), in how much the upper
  body moves (the shoulders heave, the arms lift out, the claws flex and twitch, the shards flare, the star throbs) and
  in the parts BossRenderer grows, which the stage idles now move (the shoulder blades flex and the void crown sways
  from stage 2; the spectral arms drift and the shard wheel rocks at stage 3).
- **The walks start on that pose** (since the fix round): a processional step-and-close. In each half of the loop one
  foot steps out ahead and the other closes beside it (the right leads, then the left), so both feet stand together
  under it on the first frame and halfway: 0.0 degrees off the base pose there (stage b's walks began on the passing
  pose, a shin 58, 61 and 65 degrees off). Planted feet slide back at the old stride's ground speeds (12.5, 16.7 and
  20.4 pixels a second), the hips dip as the feet spread (1.6 to 2.3 pixels). `base_check` asserts the feet-together
  frames (and every loop's seam). Mid-step a walk is a walk (the shins bend up to 53 to 61 degrees), so a cut out of
  it there (walk to idle as it stops, walk to stagger or death) still jumps; that waits for phase 3's blends.
- Phase 3 could move the halo and the star onto the Titans lane's `spinningBones` (the Storm Titan's renderer spin,
  lane-local there): with them spun after the clips, "main" could blend 5 ticks (every cut above, the walks' mid-step
  ones too) and the stages could have postures of their own.
- **Halo and star at the attack's start:** the "attack" controller blends 4 ticks from the idle's frame into the
  attack's first; the spin steps fold to within half a step, so the halo turns back up to 30 degrees and the star up to
  90 over those 4 ticks (as with the 1.x clips).
- **The head looks** in every clip but the scenes and the stagger: the neck, the torso and the star carry the expression
  there; the scenes and the stagger key the head.
- **Secondary motion** (`finish`): raised arms shrug, the pauldrons float after their arms (a third of the swing), the
  cloak and the tabard counter the lean, the tabard swings forward with a thigh, and `cloak_clear` folds each cloak
  panel's lower half back just enough to keep its hem 0.8 pixels up, so in a crouch, a bow or a kneel the cloak trails
  behind on the floor like a train (stage b's first try swung the whole panel back from the shoulders: a stiff board
  sticking out behind it, seen on the collapse's and the stagger's sheets). `tabard_clear` keeps the tabard's hem off
  the ground in the kneels.
- **The kneel** (intro, stagger, death): its knee cops, knee spikes and shin guards point down once the shin lies back,
  so a deep kneel (the hip 18 down, as the Colossus's) sank them 9.6 pixels into the ground. It kneels on its knee
  spikes instead: the hip 11 down, the ankle 7 up and 10 back, the foot tipped 40 degrees (shins 0.5, feet 0.8 under the
  ground at most); the torso bows 38 degrees and the pelvis 12 so the claws still reach the ground (solved, asserted).
- **Gameplay points measured on the clips** (exported, asserted by the anim script within a pixel): `intro_star` (where
  the star kindles, tick 22: 0, 45.7, -10.7) and `death_star` (where it implodes, tick 95: 0.6, 43.7, -13.5).
- **Beats from Java:** the shadow step's `step`, the meteors' `launches`, the Unmaking's `appear` and `blast`; the
  intro's `rise`, `ignite`, `stand`, `roar`; the stage changes' `surge`; the death's `halo`, `kneel`, `collapse`, `fade`.
- **Checks** (`python tools/art/animkit/check.py void_sovereign --stage 1`): feet planted (sink at most 0.6) in every clip
  but the walks, steps, kneels and the Unmaking's float; arm-into-trunk overlaps at most 4.4 units (the rend's claws
  raised over its head, the shoulder orbs in the yoke at tick 16) and 4.1 (the shadow step's backhand across at its impact),
  2.8 elsewhere; the 1.x
  `phase` keeps its 5.5. Stage b's first clips had 6.2 (the cleave's sweep across), 7.0 (phase3's arms climbing inward
  through the torso: they now rise outward), 5.5 (phase2's and the intro's crossed arms: now drawn in before the star,
  2.8) and 5.5 (the death's clutch: 3.2). Nothing below the ground beyond about a pixel but the claws at their contacts
  (`ground_check` asserts the intro and the death; 0.65 at most).

### Intro, stage-change and death effects (stage b)

- **Intro** (`onIntro`, at `sceneTickOf(INTRO, beat)`): a mist of void round where it kneels as the scene begins (it
  forms out of the void), a burst of void and a beacon's hum at its star as it kindles ("ignite", at `INTRO_STAR`), a
  ring of void round its feet and a roar on "roar". Each beat only if the scene shows it: the veterans' 40-tick intro
  shows the kindling (scene tick 23) but not the roar (71). The kindling and the roar are its own (`laterUnlessDead`).
  Particles and sounds only, so nothing is left behind by a reload or a death mid-intro.
- **Stage changes** (`onPhaseChange`): the message at once, and on the clip's surge (`surgeTick`, `laterUnlessDead`) a
  ring of void round its feet and a burst of reverse portal at them, outside the body and clear of the card (stage a
  sent 300 void particles over its whole body at the scene's start, hiding it under the card).
- **Death** (`deathFx` with `DeathBeats`, after `FrostTitan`/`EnderColossus`; the default explosions hid the body): a
  burst of void at its chest as the blow lands, a shatter of crying obsidian and void where the halo breaks, a ring of
  dust as its knees reach the ground, void drawn into the star 6 clip ticks before it implodes, then the implosion (a
  ring of void flung out at its feet, an explosion's thud, the wither's death), and a last mist as it fades. In the plain
  80-tick death the clip plays at 1.75 and the effects follow it. Nothing pushes anyone.
- **Tests:** `introFollowsTheClipInTheFullIntro` / `...VeteransIntro` (the kindling on exactly its INTRO tick in both,
  the roar and its ring of 28 points on theirs in the full intro only), `surgeFollowsTheClip` (a real stage change: the
  surge's ring, 30 points 3 blocks out, on exactly the surge's TRANSITION tick), `deathFollowsTheClip` /
  `plainDeathFollowsTheClip` (the halo's shatter on the DEATH tick of `DEATH_HALO`, the implosion's ring and sound on
  `deathCollapseTick()`, once each, in both modes). Sounds count only within 4 blocks of the test's own Sovereign: the
  first version also heard another Sovereign kindling 30 ticks later. Batches run one after another; that one was a
  failed test's Sovereign left ticking (a failed test did not clean up then; the base's `FailedTestCleanup` does now).

### Showcase (stage b)

`-PshowcaseOnly='(hud_)?boss2_(void_sovereign|minion_void_wraith).*|anim_check.*'`, shots in
`run/screenshots/ca_<step>.png`, backed up in `run/screenshots_backup/sovereign_b/` (the whole tour) and
`run/screenshots_backup/sovereign_b_fix/` (the steps re-shot after the first look). The framework's stage-change
shockwave (white explosion puffs round the boss) hides it at the scene's first ticks (`_phase2_t4`, `_phase3_t4`), as
it does the Colossus: framework-owned, for the effects pass.
- `hud_..._intro`, `_intro_de` (letterbox and card, 56 ticks in: standing), `_intro_t<k>` (2: kneeling in its mist with
  its shards on the floor, 12/20: the shards rising, 23: the star kindled, 28: rising, 36: standing, 52: the look about,
  66: the gather, 72: the roar, its ring of void, 86: the hold, 104: settling), from the intro's own camera
  (`sovereignIntroCam`: 10 blocks out, its eye 4.4 up, 21 degrees down; the first run's 14 blocks left the kneeling
  Sovereign too small to read);
- every attack's stage-a wide frames (zones, effects, now with its own clip), and from where a fighter stands `_impact`
  and `_pose_t<k>` / `_pose_m<k>` (the camera set on the Sovereign once the frozen frame is reached, so the shadow step
  and the Unmaking are framed where they step out);
- `_phase2_t<k>`, `_phase3_t<k>` (4, 12, 17, 32: jolted or doubled over, the gather, the surge, the hold), `_stage2`,
  `_stage3` (the card camera a second in: the surge's ring). The first run set the stage change by an absolute health
  (1,800 and 850, the Colossus's way): with the Sovereign's health scaled up in the showcase world nothing happened, so
  the shots showed the idle; they now set its share (`sovereignToStage`: 0.6 and 0.28 of its maximum);
- `_stagger[_t<k>]` (4, 12, 26, 42), `_death_1/2/3[_plain]` (clip ticks 56: on its knees as its shards land, 92: the
  star's last flare, 110: fading after the implosion), `_death_halo` and `_death_collapse` (from in front of it: the
  halo's shatter, the implosion with its ring of void, arched back, arms flung out). The card camera looks down to a
  point under its ground since the fix (the first run's kneel stood behind the card's small "Void Sovereign" line);
- `_blend_start_t<k>`, `_blend_end_t<k>` (abyssal_rend from and back into idle_p2; the first run used void_chains,
  whose chain yanked the target stand into the view and whose beam crossed it), `_blend_stagger_t<k>` (the stagger began
  1 tick after the hit; its clip shows 1 tick later: `clipLag` 1);
- `_idles`, `_idle_p1/2/3` (since the fix round frozen on its breath's deepest frame: 40, 16 and 12, the game stepped a
  tick at a time until "main" shows it), `_walk_p1/2/3[_2]`, `_antiair` (the snare's
  chain hauling the flier down), the arena (before, during, the throne, from the ground, after: matching before) and
  the Void Wraith as in stage a;
- `boss2_void_sovereign_anim_check_result`: `[AnimCheck] PASS: 65537 frames watched` over the whole tour (and `PASS:
  6772` at the framework's own step), no `FAIL` line. The re-shot steps' run: `PASS: 33694 frames watched`, no `FAIL`.

### Gotchas (stage b)

- **Tracks on one channel add up.** A key list split over two `c.rot` calls for one bone (both arms "drawn in" with
  `sym`, then a second list per arm from the step on) adds the second list's first value to every frame before it: the
  shadow step started with its forearms at -100 degrees, which validate's contract check caught (the base pose at its
  first frame). Write each bone's keys in one list.
- **A clip's own `.animation(...)` stand-in names the clip in the timings file**: with shadow_step still borrowing
  `attack.void_cleave` the export's lead check matched void_cleave's clip against shadow_step's windows. The stand-ins
  go as the clips come; then `-PwriteTimings`.
- **Packets reach a test player a tick late**: the effects `deathFx` sends in the boss's tick show in the test's look
  one tick on (`deathTime - 1`), as the scheduled ones do.
- **Test players stand off the ground** unless told: `SafePush.walkablePull` reads `onGround()`, so a pull test's land
  walker must be set on the ground (`PullMedia` does, every tick), or it is pulled as in the air.

### Fix round (stage-b review)

- **I1, crumbling from a hole** (9829b1d). The 0.5 rule (`crumble` leaves a floor more than half a block below the
  ground it is measured from) was measured from heights that could themselves lie in a hole, so two-deep holes still
  came:
  - the collapse measured each circle from the ground under its victim: a player standing in a natural hole a block
    deep (the Abyss's stone cracks away under anyone who stands still for about 2.4 s) had the hole's floor crumble
    too. Each circle now lies on the surface round its victim: the highest ground over the circle's columns that lies
    within 1.5 of the ground under it (a step counts, a wall does not), never below it (`collapseGround`, `surface`).
    The circle is drawn there (a zone reaches 3 blocks under itself, so the player in the hole is hit as before).
    `collapseLeavesAHoleOneDeep`: the player in a hole, the floor round it caves in, the hole's floor stands, no column
    two deep (failed on the old code: "the hole's floor stands").
  - the throne measured its middle column every tick. A middle that sank a block (a player standing there) had the
    rings crumble their natural holes a second block; one that sank two crumbled no floor but the holes': 1x1 shafts two
    deep in the hurting zone, which nobody can jump out of. Its ground is now measured once as it starts (the surface
    under its body, `throneGround`), saved as `ThroneY`. `throneSunkMiddleMakesNoDeepCell`: a real throne with natural
    holes in rings 4 and 5, the middle column sunk a block before ring 4 and a second before ring 5; each ring crumbles
    its floor, both rings' holes stay one deep, no column ends two deep (failed on the old code: "ring 4's hole at 14,
    1, 14 is still one deep").
- **I2, the stage idles' cuts** (be7db96): see "The idles stay near that pose" and "The walks start on that pose" under
  the stage-b animations. Numbers (degrees off the base pose, the worst channel at any frame, from the exported file):

  | Clip | Stage b | Now |
  |---|---|---|
  | `idle` | 18.2 (the shins, tick 40) | 7.4 (a claw) |
  | `idle_p2` | 31.6 (the shins, tick 33; the thighs 20) | 8.1 (the cloak) |
  | `idle_p3` | 51.8 (the shins, tick 24; the thighs 32) | 9.1 (the cloak) |
  | `walk` / `walk_p2` / `walk_p3`, first frame | 58.0 / 60.9 / 65.1 (a shin) | 0.0 (0.4 for the feet's IK, as every clip) |

  Positions now at most 1.1, 1.5 and 1.7 pixels in the idles (the stage-b idle_p3: a shard 5.6, the hips 3.2 down).
  `base_check` in the anim script asserts it (10 degrees, 2 pixels, every loop's seam); `animkit/check.py` finds no
  clipping in the six loops at any stage, the idles' feet planted (0.1 at most).
- **Rings due at once after a load** (9829b1d): several came due together and crumbled on one tick (a band up to 12
  blocks wide), and a ring put back to a tick before its restore dropped for that tick. Now in ring order, a step
  apart, at least 60 ticks open or skipped (see "The abyssal throne"). `ringsDueAfterALoadComeOneAtATime` (rings 0 to 2
  due while away: at 40, 112, 184 ticks after the load, only ring 0 warned at first; rings 3 to 5 skipped) and
  `throneSurvivesAReload` (ring 4 crumbles after its warning; ring 5, due 27 ticks after it before, is never warned and
  never crumbles); both failed on the old code. The load tests that watch ring 5 alone mark the outer five crumbled
  before the load (`OUTER_FIVE`).
- **The surge test in both scene modes**: `surgeFollowsTheClip` sets cinematic scenes, its new twin
  `plainSurgeFollowsTheClip` plain ones (the 30-tick stage change, the clip at 2), each put back as the stage change
  begins and after its batch.
- **The shadow step's step-out** (0cccbb5): it sent 30 large smoke over the body's height where it came out, which hid
  the body at the impact after it. Now a low wisp of smoke and void round its feet (`shadowWisp`, also at the planned
  spot as it starts); the column stays where it sinks in.
- **Stale notes and comments**: "batches run side by side" (here and in `VoidSovereignTests.sounds`) was wrong: batches
  run one after another, and the stray sound came from a failed test's boss left ticking (the base's
  `FailedTestCleanup`, merged in this round, ends that); the warm-up's `introYaw` bullet now says that hold is gone.
- **Shots** (`run/screenshots/ca_boss2_void_sovereign_*.png`, backed up in `run/screenshots_backup/sovereign_b_review/`;
  `client/Showcase.java` changed in the Sovereign's own steps only: `sovereignSeek`, `sovereignMain`, `sovereignLogShot`,
  `sovereignFrontLow`, `sovereignDeathEye`, `sovereignSequence`'s seek, walker and camera, the blend and loop steps):
  - `_blend_stagger_t0` to `_t6`, now from idle_p3: the frozen game is stepped a tick at a time until "main" on the
    client shows the idle's middle (`sovereignSeek`: GeckoLib's animation time less the controller's start; each shot
    logs the clip and frame "main" showed). `_t0` idle_p3 at 22.4, the stagger began a tick after the hit, `_t1` the
    stagger clip at 1.5: upright to upright, the legs straight in both, no jump (stage b's frame there crouched 52
    degrees at the shins).
  - `_blend_death_t0` to `_t6` (new; the death always starts from stage 3): idle_p3 at 23.5, then the death clip at
    0.7 in the same stance (`sovereignFrontLow`: the camera looks a little down, so the DEFEATED card lies under it).
  - `_blend_walk_t0` to `_t8` (new): idle_p3 at 21.4 and 22.4, walk_p3 at 0.7 from `_t2` on, its feet together, then
    the first step; it turns toward where it walks.
  - `_blend_end_t38` to `_t43` from collapse (its circles and cracks lie under the target behind the camera):
    the clip's last frame and idle_p2 at 0.8 match. abyssal_rend's end (stage b) and void_cleave's (this round's first
    try) still had their cones of void across the view.
  - `_blend_start_t0` to `_t6` (abyssal_rend from idle_p2, as in stage b).
  - `_death_halo`, `_death_collapse` from `sovereignDeathEye` (9.5 blocks out, 6.7 degrees down): the whole body
    between the top bar and the card (the first try at 3.6 degrees left the feet on the card's name line).
  - `_idles`, `_idle_p1/2/3` (frozen at 40.4, 16.5 and 11.5: each breath's deepest), `_walk_p1/2/3[_2]`.
  - `_shadow_step`, `_shadow_step_m8` (the low wisp where it will come out, the column where it stands), `_t1`,
    `_shadow_step_impact`, `_pose_m7`, `_pose_m5`, `_void_cleave_impact`, `_abyssal_rend_impact`: the body shows at the
    impacts; what is left round them is each attack's own cone of void (Fx 2.0's to replace).
  - `boss2_void_sovereign_anim_check_result`: `[AnimCheck] PASS: 30019 frames watched` (the re-shoot's: `PASS: 21466`),
    no `FAIL` line.

### Effects (stage c)

Fx 2.0 from the start (it never had a particle pass), in `abyss/VoidSovereign.java` with the lane's helpers in
`empire/EmpireFx.java`; tests in `test/VoidFxTests.java`, the real stage-3 mix in `test/EmpireFxMixTests.java`, shots in
`Showcase.sovereignFxShots()` (at night on its abyssal stone, a few by day: `-PshowcaseOnly='boss2_void_sovereign_fx_.*'`).
Its look: void, deep violet-black with a bright violet rim (`VIOLET` `0xB06BFF` where a colour is set). Every particle
cloud, cone, block-display chain and falling display, every smoke and explosion puff is gone; particles stay as accents
(a few portal sparks, crack dust, souls).

| Move | What it draws |
|---|---|
| `void_cleave`, `shadow_step`'s cleave | its blade: a beam of void (glow 0.42) 1.1 up sweeping the cone from one side to the other over 4 ticks from the impact (re-aimed two ticks ahead of the clients' ease), and behind it, as it passes, the crescent: short sheets of void standing along an arc three quarters out, rising and falling in a flash |
| `abyssal_rend` | the ground tearing open along its wedge: three low sheets of darkness (void walls, 1.5 and 1.0 high) out to its reach (its middle and either side), stone chunks thrown along it |
| `shadow_step`, hiding, the Unmaking's blinks | a rift at both ends of every step (an upright swirling disc of void round its body, `EmpireFx.riftSheet`; turned toward the camera when seen edge-on, faded right at it); where it sinks, a column of void motes rushing up over its body; where it comes out, a pool of shadow and a low wisp of void motes round its feet |
| `void_meteors` | each meteor a ball of void (`METEOR_BODY` 0.9) falling ever faster on a slant (from 24 up, 7 off its spot away from the Sovereign: `meteorPath`) with a pulsing beam of void streaking behind it (4 ticks of its path), both re-aimed every tick and drawn reaching the ground on the tick it lands (`EmpireFx.Shot`); there a shell of void over exactly its 3 circle, crying-obsidian shards and stone chunks bursting out, a flash of violet light at its heart |
| `black_hole` | a shallow whirlpool of void (`Fx2.SHALLOW`) over the whole pull (14), its eye the core (2.2), open by the time it pulls and closing after; a sphere of void hanging over the eye while it pulls; a few portal sparks |
| `void_snare` | a chain of void from its chest following the flier: a pulsing beam of void with a violet arc crackling along it; a thicker beam of void swelling along it over the last 5 windup ticks, the strike a beam of void at its full reach at once, dying down as its window ends |
| `void_chains` | a chain of void from its chest to each chained creature (a pulsing beam of void, glow 0.34, lashing out over the windup, with a violet arc crackling along it: it reads by day and in the dark), following its victim (both re-aimed every tick) for the whole channel; a snap of void where a yank lands |
| `wraith_call` | each wraith comes out of a small rift |
| `collapse` | crack dust through the windup (kept); each circle caves in as a pit drawn as a fall into the void (a pool of void on its floor a block down while it is open), stone chunks thrown up; where nothing caves in (a throne runs) a flash of void |
| `unmaking` | its windup: violet star dust rushing up through a column round it and violet arcs crackling up out of the ground into its chest every 3 ticks, closer as the blink comes (the dust alone was sparse round its big body); each blink's rifts; each blast a shell of void over its 5 circle with stone chunks |
| `abyssal_throne` | its windup: a ring of void spreading round its feet; the open trenches, from the innermost open ring out to the edge: void motes rising out of them (their capped dark fog wraps whoever stands in them), a ring of void along their inner edge (12 pulsing beams of void, re-aimed onto the new edge as the rings crumble and come back) and short violet arcs crackling over the edge every 9 ticks; drawn again after a load. No pool over them (see the budget) |
| stage-3 aura | its darkness as a volume of void motes round it (11 wide, 8 high, density 1.1), wrapping whoever stands in it in the renderer's capped void-dark fog; one volume, made again where it stands once it has moved 4 blocks off or runs low (the Darkness effect stays) |
| ambient | no vanilla dust squares: every 40 ticks a puff of void motes drifting up round it |
| stage change | its own burst (`stageBurst`): a low shell of void round its feet, stone chunks; the surge's ring of void (`SURGE_RING` 3.6) and motes rushing up on its clip beat |
| intro | it forms out of the void: a whirlpool of void under it and void motes rising round it until it stands; its star kindles as a small sphere of violet light; the roar a ring of void (`ROAR_RING`) |
| death | the blow a small sphere of void at its chest; the halo's shatter crying-obsidian shards and glowing star fragments falling round it; stone chunks as its knees land; the void drawn into its star (a sphere of void on it), then its implosion a flash of violet light and a ring of void flung out round its feet (`DEATH_RING`); the last of it void motes drifting up |

**Hits from the drawn shapes.**
- Every hit that reads an effect reads it as it was sent and last aimed: the handle's `spec()` (its seed filled in by
  `BossFx.start`), never the local spec it was made from.
- black_hole's pull reaches as far as its vortex is drawn (`holeRadius()`: `Fx2Hits.funnelRadius` at its rim). The
  vortex opens over its first 12 ticks (by the impact, 14) and closes over the 12 after the pull, so the pull's reach is
  its full 14 throughout, as before; one just outside the drawn rim is never pulled (tested).
- void_snare strikes through `Fx2Hits.beamHits` on the strike beam as drawn (still needing sight and reach).
- The cleaves, the rend, the meteors, the collapse, the Unmaking's blasts and the throne stay zone hits (the cleave's
  blade sweeps after its hit landed: looks only). Damage numbers and the hazard/blow classes are unchanged.

**Budget** (`EmpireFxMixTests.sovereignStageThreeHolds`: its real running effects after its stage-3 change, four
players, its darkness round it, the throne's trenches open under every move after it; budgets 70k high): the worst was
the meteors on all four with the trenches open, 33 effects at once (cap 64), 45.8k high / 30.9k medium / 20.7k low; the
black hole 45.0k, the unmaking 34.8k (29 effects), the chains on all four 33.1k, the collapse 29.8k at high. The throne's trenches no
longer draw a pool: one ring pool 18 wide cost 34.5k of the 70k (a pool's estimate grows with its whole disc, not its
band) and read as a flat notched ring. A ring pool whose cost follows its band is a missing shared primitive (noted,
not built).

**Tests** (`VoidFxTests`): the chains are beams of void with an arc along them that follow their victim and go when cut;
the black hole's vortex is as wide as the pull, open by the impact, its reach the drawn rim (in just inside, never just
outside), a newcomer gets it at its age; the cleave's blade sweeps the cone with the crescent behind it and goes;
shadow_step's rifts at both ends; a meteor falls as a ball of void with its beam, drawn reaching the ground by the tick it
lands, and its shell over its circle with shards; the throne's trenches are motes and a rim of beams (no pool), the same
beams re-aimed onto the next edge; the stage-3 darkness volume where it stands; the stage change's own burst.
`VoidSovereignTests`' intro, surge and death read the rings of void as Fx 2.0 effects (and nothing is left after the
death).

**Known limits.**
- Its chains are a beam of void and an arc, not linked chain geometry; they run straight.
- Its stage-3 darkness barely shows from outside (sparse dark motes); inside, its fog is capped, by design.
- No real-cloud or "starry" sky material: the trenches' "starry void" is the void material, motes and the rim.
- Its shells of void (the meteors', the Unmaking's) read as translucent lenses with a violet rim rather than a blast.

**Shots** (`run/screenshots/ca_boss2_void_sovereign_fx_*.png`, at night unless `_day`): `void_meteors_t22`, `_t22_day`,
`_t12_high` (balls of void streaking down on a slant), `void_chains_t20_eye`, `_t20_eye_day`, `_t20`, `_t20_day`, `_t-6` (the
chains read by day and night), `void_cleave_t2_eye` (the blade at the far edge, the crescent rising behind it),
`void_cleave_t0`, `_t1`, `_t1_day`, `_t2_high`, `throne` and `throne_ground` (the rim of void along the trenches' edge),
`shadow_step_t-12_edge` (its rift edge-on, an ellipse), `shadow_step_t-12`, `_t-5`, `_t1_eye`, `void_snare_t-3`, `_t1`,
`unmaking_t-8` and `_t-8_day` (the windup's arcs), `darkness`, `darkness_inside`. Look verdict: meteors, chains and the
cleave's blade read clearly by day and by night; the throne now reads through its warning zone and the rim's glowing edge
(its motes barely show from above); the unmaking's star dust is sparse round its big body, its arcs carry the windup.
Inside a blast's shell of void (`unmaking_t15_eye`) the camera sees the shell's texture up close.

### Effects polish pass (after the four lanes' merge)

Its shells of void are blasts now: `EmpireFx.blast` (the polish pass): a shell over the circle swelling to its size in its first ticks, drawn as a rim
(`Fx2.RIM`) where it is tall enough to read as one from a player's eyes, and a `SPREAD` ring racing out at its foot to
its edge in about half the shell's life (band `FOOT_BAND` 1.1, on its ring grid). A first try spread the shell itself at
a steady speed: it lagged far behind the hit (a tiny shell on the tick the whole circle was struck). Looks only: every
blast's hit is its zone, unchanged.
- a meteor's burst: 2.5 high (`METEOR_SHELL`), a rim of void, its ring; an Unmaking blast: 3.2 (`UNMAKING_SHELL`), the
  same; the stage burst low (1.2), plain, with its ring. A rim of void writes depth only where it is fairly opaque (the
  second polish round: it cut out the glow behind it, the far half of its foot ring, other meteors' flashes).
- **Inside a shell** (`unmaking_t15_eye`): the shared near fade (funnels, domes and jets thin to clear within 5 blocks
  of the camera, gone by 1.5) and a dome's thinning to 30 % for a camera deep inside it: the camera sees out of the
  blast, not its texture's pixels.
- **The throne from above** stays as it was: violet star dust rising out of the trenches was tried and showed nothing,
  since the throne's warning zone lies over the open trenches and volumes thin to a quarter over a zone and on the line
  of sight to it (the readability rule), and a pool over the trenches' band (up to 12 blocks) costs its rows even on its
  ring grid (about 20k at high over every move). From above the throne reads through its zone and the rim's glowing
  edge (`throne`).
- `VoidSovereignTests`' surge-ring check leaves a blast's foot ring (spreading) out.

**At the merge** (not done here): `Fx2.KNOWN_FLAGS` takes the union with T2's (`CLOSING`, `TURBULENT`) and the Stars
lane's (`SPREAD`, `RIM`); `SHALLOW` joins T2's `Fx2.FLAGS` list and the "13-14 Empire" row of the guide's 3.10 table.

## Open for phase 3

Everything the Empire and Abyss lane leaves for the integration pass, from its spec and quality reviews, in one place
(the Colossus's balance items also stand in its own section).

- **Fx 2.0 for all three Empire bosses.** Their effects are still stage b's particles and block displays. The Sentinel
  Construct's and the Ender Colossus's have no list of their own here (their lasers, cannon fire, rifts, bullets,
  portals and the crystals' beams as the moveset tables describe them); the Void Sovereign's: the rift (shadow step, the
  Unmaking's blinks, the wraiths' arrival, the intro's forming), the throne's pits as void, the black hole's vortex,
  the meteors' fall and impact, the chains and the snare as real chains, darkness (the rend's wedge, the stage-3 aura,
  the collapse's cracks) and the scene beats now timed to the clips (see "Effects for Fx 2.0").
- **The framework's stage-change shockwave hides the boss** in the scene's first ticks (white explosion puffs round it:
  the Colossus's and the Sovereign's `_phase2_t4`, `_phase3_t4`). Framework-owned.
- **Spinning bones, then blends and stage postures.** The Sovereign's halo and star spin, so "main" blends 0 ticks.
  With the Titans lane's `spinningBones` (the spin applied after the clips) "main" could blend 5 ticks: the walks'
  mid-step cuts (walk to idle, walk to stagger or death) would stop jumping, and the stages could take postures of their
  own (the spec's "each phase also changes the posture").
- **Clean-up on a GameTest failure.** A failed test used to leave its boss and its mock players ticking, and the
  batches after it broke (seen: `colossus_ambush_throw`, `colossus_guards`, `sovereign_unmaking_persist`; in this
  round's red run `ambushFlingsToItsRightTowardHome` and `unmakingOutlivesItsTarget` failed beside the four red tests).
  That was the flake cause, not those tests. The base fixed it while this round ran (`FailedTestCleanup`, f1b85d3,
  merged here): phase 3 only has to watch that those neighbours no longer fail after a real failure.
- **Confirm by hand in a real client** (test players have no physics): the black hole and the gravity well can be walked
  out of on land, on packed ice, in water and in the air (a sprint-jump).
- **Balance:**
  - the Colossus's healing crystals: 3 % a second, up to 90 % of its health over their life, and back to back (the
    move's cooldown is shorter than the crystals' life);
  - the Colossus's rift_storm: overlapping bullets can keep a player levitating through the whole storm;
  - five guards plus up to four Riftlings at the Colossus's stage 3;
  - the throne's band damage (8 every 20 ticks where the floor is gone);
  - the Unmaking: up to 88 on one player in every circle (since B1: 66, BALANCE.md Task 31);
  - a possible fifth Void Wraith for up to 20 ticks after an unload (one that comes back reports in on its own check).
  - since B1 all six are decided: PHASE3.md "Balance", BALANCE.md Tasks 28 to 32.
- **The Abyss's own cracking stone inside a live Sovereign arena**: a player standing still sinks a block, then
  another, outside any record, and the block comes back by its raw 1200-tick refill. The pits and the holes beside them
  are spared (`AbyssalStoneBlock.pitFloor`), the rest of the arena is not.
- **LANE-GUIDE: document `BossKnockback.Ally`** in §3.6 (allies), §8 ("Knockback is the framework's": it still says the
  Void Sovereign's wraiths are not covered) and `BossKnockback`'s class javadoc (its list of what it covers).
- **The Codex** still says "four phases" for the Sovereign (the guide chapter, shared).
- **Merge with the Stars lane:** unify `tools/art/bosses/validate.py`'s minion contract (the two lanes wrote different
  schemas); keep both sides' lines in `client/Showcase.java`, the lang files (then regenerate with `runData`) and the
  loot lines.
- **The port pass:** `VoidWraith.doHurtTarget` copies vanilla's (to send a Knockback weapon's push through
  `BossKnockback.knockback`), and its signature changes in 1.21.2 and later.
- **The Colossus's own items** in its "Open for phase 3 (balance)" section.

## Phase 3, round C: animations (lane SE)

### Quality pass: the picks, and why (written before changing them)

Every clip's key-frame sheet of the three bosses was rendered before the round (kept in the round's scratch
`p3c/SE/before/`) and looked at. The Ender Colossus's and the Sentinel's big moves read well already (anticipation,
an impact pose, a follow-through: the Colossus's void_slam, the Sentinel's stomp); the weakest the player sees often:

- **Sentinel Construct, `attack.charge`.** The shoulder bash freezes for the whole dash (server ticks 10 to 23 are one
  pose on the sheet: no running, no bob) and snaps upright in 5 ticks after it, with no skid or brake.
- **Ender Colossus, `attack.ender_beam`.** The beam is held 26 ticks in one pose with only a shake on it (ticks 18,
  28 and 37 are the same frame): no strain, no push against the beam's recoil.
- **Void Sovereign, `phase2` and `phase3` (one shape, `_surge`).** The last boss of the modpack: the jolt at the start
  barely shows from the front (phase3's "doubled over" is almost upright on the front view), and the surge is a
  modest spread of the arms, no bigger than the Colossus's.
- **Void Sovereign, `death`.** Its implosion (ticks 96-100) straightens it from its knees into an upright T pose, arms
  level, which reads as the model's rest pose, not as a sovereign torn apart by its own star.

### The Void Sovereign's halo and star spin in the renderer, "main" blends 5, a posture per stage (round C, item 1)

Supersedes "One base pose for every stage" and "The idles stay near that pose" (the Void's stage-b decisions above;
`base_check` now measures each idle against its own first frame, its stage's pose).

- `halo` (-0.75 deg a tick) and `chest_star` (-2.25) are `spinningBones` about their own z (the halo hangs from
  `crown`, which takes its tilts); `spinSpeed` 1 + 0.6 a stage, x1.6 attacking, 3.5 through a stage change, 1.5 in the
  intro, 0.35 staggered, 2.2 dying (the star races as it gutters). No clip keys them (`ambient`, the turns and the
  legacy phase's tracks gone, the `SPIN_WRAP` entry gone).
- Postures (`POSE`, `posed`): stage 2 sunk onto bent knees (1.6 px) in a wider stance (1.2 each side), leaning in, the
  arms out; stage 3 lower (3.2) and wider (2.4), bowed forward, the arms spread. `_StageLegs` gives the legs their
  share; the stage changes step each foot into the new stance (46-52, 50-56, lifted), so no planted foot slides
  (check.py: lift 1.8-1.9).
- **Scene leads:** `clipLag()` 1 -> 6. Through `sceneTickOf`: the kindling to intro tick 28 (23), the stand to 42 (37),
  so the veterans' 40-tick intro now cuts the intro clip at 34, just before it stands ("main" blends 5 into the idle);
  the intro's rift stays to the stand, capped at the cut (`Math.min(..., ticks)`); the roar to 76 (71), the surge to 22
  (17; plain 12, was 9), the implosion to death tick 102 (97; plain 59, was 56). `VoidSovereignTests`' intro, surge
  and death tests read `sceneTickOf` and pass.
- Test: `EmpireAnimTests.sovereignHaloAndStarSpinOnTheirOwn`.
- Shots: `boss2_void_sovereign_blend_stagger_attack_t*`, `_blend_scene_attack_t*` (new) and the existing cuts out of
  idle_p3 mid-loop (`_blend_stagger`, `_blend_death`, `_blend_walk`).

### Euler (round C, item 2)

The legs' IK keys thighs, shins and feet through `euler_local.tracked_legs` (Sentinel, Colossus, Void; since the P3-C fix
round `animkit.rig.Legs.apply(continuous=True, shared_cache=True)`, euler_local gone), every finish
settles, `euler_check` runs after `write()` and after each model build. `SPIN_BONES`: the Sentinel's two plates (spun
once round in the intro, phase3, the legacy phase), the Colossus's crown (the legacy phase), none on the Void. The files
moved by at most 0.24, 0.25 and 0.33 deg. No `euler.sample_finer` on the IK-solved fists and claws: they are solved
only at their contact ticks and keyed between, and finer samples there brought back sub-tick ease spikes the tick
grid had filtered (71 deg in a tick on the Colossus intro's forearm), so it is left out on purpose.

### `boss2_anim_attack_long_*` retired (round C, item 3)

The shared step used the Sentinel's overload as an attack longer than its clip; with every boss on the full set (each
attack clip exactly as long as its attack, checked strictly by AnimationTests and validate.py, and over all ten timings
files) no attack outlasts its clip, so the step is gone.

### Quality pass: what changed, and a verdict (round C, item 5)

Sheets before and after (round scratch `p3c/SE/before/`, `p3c/SE/after/`); in-game shots from the round's showcase runs.
Timings, impacts, beats and Java's paths unchanged.

- **Sentinel charge:** the dash runs (the torso counter-turning and bobbing with each 7-tick stride, the free arm
  driving, the bashing arm pumping a little) and brakes (plants and skids, rocked back as the feet bite, pitched
  forward by its own weight, then straightens). Verdict: better; the dash is short in game, so mostly the stop shows.
- **Colossus ender_beam:** the hold strains against the beam's recoil (a shove back every 8 ticks that it heaves into
  again, the arms bracing out, the claws working, sinking lower as the strain builds). Verdict: modest; the hold is
  no longer a still frame, but the change is small next to the beam's own effect.
- **Void stage changes (`_surge`):** a harder jolt (phase3 doubled over 42 deg with the pelvis dropping) and the surge as
  its biggest pose: arched back, head thrown back, arms torn up into a V, the pauldrons flung out, crown and star at
  their widest, held shaking harder. Verdict: clearly bigger and reads as the final boss's; the framework's stage-change
  explosion still hides the first ticks (framework-owned, as before).
- **Void death:** the implosion now wrenches it back on its knees, arched, head thrown back, the arms torn up into a V,
  then it slumps forward as it fades (no more upright T pose). Verdict: clearly better.
