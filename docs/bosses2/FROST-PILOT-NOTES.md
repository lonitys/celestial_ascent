# Frost Titan pilot: notes for the lanes (Task 11a)

The Frost Titan (`titans/FrostTitan.java`) is the first boss on the 2.0 framework. These notes record:
- the pattern used for each kind of move;
- the pitfalls found on the way;
- the timing table that Task 11b animates to.

Task 12 turns them into `LANE-GUIDE.md`. The tests are in `test/FrostTitanTests.java`.

## Timing table (11b: animate to these)

All times are in ticks (20 per second). The attack starts on tick 0, which is the clip's first frame.

- **Impact:** tick = windup, the first ACTIVE tick. `onImpact` lands the hit there.
- **WINDUP:** the telegraph. The wind-up pose is reached at the end of WINDUP.
- **RECOVERY:** the player's opening. The boss holds still and only turns to its target; ease back to idle here.
- **Clip length:** at least the total. `AnimationTests` checks this once `fullAnimationSet()` returns true.

| Attack | Stages | Windup | Active | Recovery | Total | What happens when (for the clip) |
|---|---|---|---|---|---|---|
| `slam` | 1–2 | 18 | 4 | 16 | 38 | Both fists come down at 18; a ring of spikes; fists stay in the ground through the recovery |
| `slam_triple` | 3 | 16 | 30 | 18 | 64 | Three slams at 16, 29 and 42. Inner circle, then the outer ring (4.5–8.5), then the inner circle again. Suggested: right, left, both fists |
| `ice_spikes` | 1–3 | 14 | 24 | 14 | 52 | Arm drives into the ground at 14. Spikes race out along the line, one segment every 2 ticks, until 36 |
| `frost_breath` | 1–3 | 12 | 36 | 16 | 64 | Rears back 0–12; breathes from 12 to 47 in one fixed direction (it holds its facing from tick 0) |
| `frozen_grasp` | 1–3 | 18 | 22 | 18 | 58 | Crouch 0–7. The entity skates forward 8–17; the clip only poses. Grab at 18. Hold 18–37 while the entity turns 180° (yaw, not the clip). Throw at 38 |
| `icicle_volley` | 1–3 | 12 | 6 | 14 | 32 | Faces the flier and winds up 0–12. Flings icicles up at 12; they arrive at 17 |
| `blizzard` | 2–3 | 16 | 60 | 20 | 96 | Arms up by 16. Storm 16–75: chip every 5 ticks, spikes under players every 12 |
| `glacier_wall` | 2–3 | 20 | 6 | 18 | 44 | Both fists into the ground at 20. Walls rise row by row at 20, 22 and 24 |
| `avalanche` | 2–3 | 20 | 4 | 18 | 42 | Calls the icicles down. They start falling at 12 and land at 20 |
| `absolute_zero` | 3 (ultimate) | 20 | 70 | 10 | 100 | Freeze checks at 20, 40, 60 and 80. A stagger always follows |
| `shatter` | 3 | 20 | 4 | 20 | 44 | Gathers 0–20; every bit of frost bursts at 20 |

**Combo `glacial_shatter`** (stage 3): `slam_triple` → `ice_spikes` → `shatter`, 160 ticks in all.
- No link uses `chainSkipsWindup()`, so no `_chain` clips are needed.
- Weight 10, cooldown 400, range 0–6.

**Stand-in clips until 11b** (`.animation(...)` in the code):

| Clip used | Attacks |
|---|---|
| `attack.ice_spikes` | `frozen_grasp`, `icicle_volley` |
| `attack.slam` | `glacier_wall`, `slam_triple`, `shatter` |
| `attack.blizzard` | `avalanche`, `absolute_zero` |

11b's checklist:
- remove each `.animation(...)` call once its own `attack.<id>` exists;
- then make `fullAnimationSet()` return true.

### Numbers

**Damage** stays within the titan's 1.x range: single hits 6–14, damage over time 2–2.5.

| Attack | Damage |
|---|---|
| `slam` | 14 |
| `slam_triple` | 11, 11, 12 |
| `ice_spikes` | 11 per enemy, once |
| `frost_breath` | 2.5 every 4 ticks |
| `frozen_grasp` | 8 |
| `icicle_volley` | 8 + grounded |
| `blizzard` | chip 2 every 5 ticks; each spike 10 |
| `avalanche` | 10 |
| `absolute_zero` | 7 per check, for a player still in its circle |
| `shatter` | 12 |
| frost line (wall stand-in) | 2 per second |

**Ranges and cooldowns:**

| Attack | Range | Cooldown | Weight | Extra |
|---|---|---|---|---|
| `slam` | 0–5.5 | 70 | 14 | `phases(0, 1)` |
| `slam_triple` | 0–6 | 90 | 14 | `variantOf("slam")`, `phase(2)` |
| `ice_spikes` | 3–18 | 80 | 12 | |
| `frost_breath` | 0–9 | 120 | 10 | |
| `frozen_grasp` | 0–20 | 200 | 8 | `gapCloser()`, `when(isEnemy)` |
| `icicle_volley` | 0–40 | 120 | 10 | `antiAir()`, `when(airborne)` |
| `blizzard` | 0–22 | 200 | 9 | |
| `glacier_wall` | 0–24 | 500 | 7 | |
| `avalanche` | 4–22 | 110 | 10 | |
| `absolute_zero` | 0–24 | 400 | 9 | |
| `shatter` | 0–24 | 160 | 10 | `when(hasFrost)` |

## Patterns, one per kind of move

All attack state that `onStart`, `onTick` and `onImpact` share lives in fields, set in `onStart`. Examples: `aimFrom`, `aimDir`, `aimZone`.
- Anything a delayed callback needs is copied into a local first. A later run must not change what an earlier `later()` sees.
- Per-run sets (for "hit once" checks) are locals created in `onImpact`, never fields.

### 1. Area hit around the boss (`slam`)

```java
.windup(18).active(4).recovery(16)
.onStart((b, t, i) -> { aimZone = Telegraph.circle(floor(position()), 5); telegraph(aimZone); })
.onImpact((b, t, i) -> { for (LivingEntity e : enemiesIn(aimZone)) { hitTarget(e, 14); ... } })
```

- `floor(p)` is `ground(p.x, p.z, getY())`, so origins sit on snow layers and carpets.
- `enemiesIn(Telegraph)` is new. It returns the enemies the zone contains, by their position. What is shown is what hits.
- Never `hitArea(position(), r, ...)` for a telegraphed hit. It measures distance plus width, not the zone.

### 2. Several waves in one attack (`slam_triple`)

- The first wave's zone uses `telegraph(t)` in `onStart`, timed to the impact.
- Each later wave is spawned when the previous one lands:
  - its zone with `telegraph(t, stageColor(), gap)`;
  - its hit with `later(gap, ...)`, with the same `gap`.
- `later` is owned by the attack. A stagger or stage change mid-attack drops the waves still to come, together with their zones.
- ACTIVE covers every wave (`2 * gap + 4`), so no wave lands in the recovery.

### 3. A wave travelling along a line (`ice_spikes`)

- WINDUP shows the whole line, full at the impact.
- At the impact, a second line zone covers the segments still to come. Its life is `step * (n - 1)`.
  - A line zone fills from its origin, so its front is the wave's front. Segment k's far edge fills exactly when segment k bursts.
- Segment 0 hits in `onImpact`; segment k hits via `later(k * step, ...)`.
- Each segment's hit test is its own small `Telegraph.line`.
- A local `Set<UUID>` makes sure each enemy is hit once.

### 4. A channelled cone (`frost_breath`)

- **Aim:** the direction is fixed in `onStart`. `holdFacing(point)` in `onTick` keeps the body and head on it during WINDUP and ACTIVE.
  - It overrides the boss's look-at-target, which the AI step sets before `onTick`.
- **Zones:** WINDUP shows the cone. At the impact, the same telegraph `.steady()` is shown for the ACTIVE ticks.
- **Damage:** in `onTick` every 4 ticks, with `enemiesIn(zone)`. It is attack-scoped, so it stops if the attack is cut.
- **Pitfall:** steady zones stay when their attack is cancelled, which is right for lingering hazards. A channelled zone must go with its attack, so keep it in a field and `discard()` it in `onEnd`.

### 5. Gap closer that moves the boss (`frozen_grasp`)

- **Range:** `gapCloser()` with the range it can close (0–20). The AI's ranged rule starts it for an archer more than 12 blocks away.
- **Target check:** `when((b, t) -> isEnemy(t))`, so it never skates after a creative player it could not grab.
- **Skate:** during WINDUP, `move(MoverType.SELF, step)` with the same step every tick.
  - It is blocked by walls and climbs steps.
  - It keeps no momentum, so the recovery holds still. `setDeltaMovement` would leave the boss drifting into its recovery.
- **Grab zone:** a circle at the destination, `telegraph(t)` in `onStart`. The grab at the impact takes the nearest enemy that is both in the zone and within reach of where the boss actually is. A boss stopped by a wall grabs nothing far away.
- **Hold:** in `onTick` (ACTIVE): `teleportTo` the victim in front of the boss each tick, with zero velocity.
- **Throw:** `later(GRASP_HOLD, ...)`, attack-scoped. If the hold is cut short, the victim is simply released.
- **Victims:** a player first, then any `Mob`. Armour stands are skipped.

### 6. Anti-air (`icicle_volley`)

- `antiAir()`, with a range that covers targets high above (0–40). Distance includes height.
- `when(airborne)`: gliding, flying, or `ai().airTicks() >= BossAi.HIGH_TICKS`.
  - The last condition is what the flying rule waits for. If `when` refused a merely high target, the rule would ask, `canStart` would fail, and the boss would wait forever. See `antiAirAttack` in `BossAi`.
- **Visual:** `Fx.fly(from, to, ...)`, a new helper. An icicle display flies there in N ticks.
- **Hit:** `later(N, ...)` checks that the target is still an enemy, in range and in sight. Then `hitTarget` and `BossAi.groundTarget(this, t)`.
- **Warning:** as an action-bar hint to the target only, like the framework's grounding pulse. There is no ground zone, since the target is in the air.

### 7. A storm with hits inside it (`blizzard`)

- **The storm's radius:** WINDUP shows it, and its chip damage (in `onTick`) tests that zone.
- **No steady zone over the storm:** a 14-block steady disc would tint the whole arena and drown the small spike zones inside it.
- **Spikes:** each spike under a player gets its own zone, `telegraph(circle, color, 14)`, plus `later(14, hit)`. The last volley is spawned so it lands before ACTIVE ends, never in the recovery.

### 8. An arena edit attack (`glacier_wall`)

- **Plan in `onStart`:** lines, zones and the block columns along them. The walls are turned so the target stands between two of them, never on one.
- **At the impact:** each column's bottom block goes through `arena().set(...)`.
  - Only into free space: air or a replaceable cover without fluid, and no living thing in the block.
  - Rows 2 and 3 follow via `later(2 * row)`, each only on its own row below, still standing.
  - Packed ice for the body, blue ice on top. Never plain ice.
- **Melt:** `laterUnlessDead(WALL_TICKS, () -> arena().restore(blocks))`.
  - `ArenaEdits.restore(Collection<BlockPos>)` is new: a partial restore that keeps every rule of the full one. A player's block put over an edit stays.
- **Fallback when `set` refuses:** a wall where some column was free but none could be placed (config off, mob griefing, claims) becomes a frost line.
  - It is a steady line zone (`telegraph(t.steady(), color, ticks)`) for 300 ticks.
  - It hurts 2 and slows once a second, through `laterUnlessDead` pulses. They keep going if the attack is cut, as the zone stays.

### 9. Something falling from the sky onto a line (`avalanche`)

- WINDUP shows the line.
- The falling visuals are scheduled from `onStart` with `later(1 + impactTick - fall, ...)`, so they land on the impact. `onStart` runs one tick before `onTick(0)`.
- The hit is in `onImpact`.

### 10. Ultimate with a zone per player (`absolute_zero`)

- **Zones:** in `onStart`, every player gets a circle where they stand (`telegraph(t)`, full on the impact). Still inside it when it fills means freezing.
- **Checks:** each check runs as `asUltimate(...)`. It then spawns new circles (`telegraph(t, color, 20)`) and the next check (`later(20, ...)`).
- **Timing:** ACTIVE ends after the last check, so no ultimate damage lands in the recovery. The test asserts that `dealingUltimate()` is false there.

### 11. Detonating what the boss left (`shatter` and "frost")

The Frost Titan keeps a list of its **frost**: things it left standing.
- glacier walls (their arena-edit blocks);
- stage-3 ice spikes (`Fx.spike` now returns its display, so it can be discarded early);
- frost lines (the stand-in for refused walls).

Each frost item carries its burst zone: everything within 3 blocks.

**Shatter:**
- `when(hasFrost)`;
- shows every burst zone in WINDUP;
- at the impact, hits each enemy inside one, once;
- then bursts everything: discards the spikes, restores the blocks (with break particles on the top blocks) and discards the frost-line zones.

**Why frozen ground is not frost:**
- the stage-3 freeze covers 16 blocks around the titan;
- if the floor counted, shatter would hit the whole arena, and "stay away from the ice" would be impossible;
- so frost is what the titan raised or left standing, not the ground it froze.

**The combo builds its own frost:** in stage 3, `slam_triple`'s last wave leaves a ring of spikes and `ice_spikes` leaves its line.

### 12. Stage change (`onPhaseChange`)

- **No damage and no push.** The scene's shockwave is the only push.
- **The freeze:** it spreads outward 2 ticks per block (`laterUnlessDead` per ring) during the stage card.
  - Natural ground only: the new tag `celestialascent:arena_natural_ground` (`ArenaEdits.NATURAL_GROUND`).
  - Soil and snow get a snow layer on top, so the top block itself is untouched.
  - Rock, sand and the rest become packed ice.
  - Columns with a flower, water, a build or an existing snow layer stay as they are.
- **The spikes:** a ring of small spikes (1.6–2.6 high) rises where the frost stops (radius + 1.5), well clear of the titan's silhouette. The old ring of 4–6-high spikes at radius 9 hid the titan for 10 s.
- **Fallback:** the first ring with ground to freeze decides. If all its columns are refused, a steady frost field covers the freeze area for 100 ticks.
  - It slows only, without damage: the frozen ground it stands for does not hurt either, and a 16-block field would be unavoidable.

### 13. Hiding

`onTargetHidden(t) { return breakCover(t); }` opens a tunnel through arena edits. It teleports if the cover is refused or too thick.

### 14. Combo and variant

- `slam` uses `phases(0, 1)`; `slam_triple` uses `phase(2)` and `variantOf("slam")`. They share a cooldown lane.
- The combo names `slam_triple`, the form that exists in its stage. `BossCombo.validate` refuses a stage-3 combo with `slam`, since slam stops at phase 1.

## Framework changes made in the pilot

| Class | Change |
|---|---|
| `CelestialBoss` | `enemiesIn(Telegraph)` (targets of a zone). `isEnemy(LivingEntity)` is now public, for single-target moves. |
| `CelestialBoss` (anti-cheese) | **Bug fix:** the "unreachable for 160 ticks" teleport now waits for the running attack. It used to fire mid-attack, which teleported the boss out of its own recovery and away from its zones. Its time counts on meanwhile. |
| `BossAttack` | `allowedIn(phase)`. |
| `ArenaEdits` | `NATURAL_GROUND` tag; `restore(Collection<BlockPos>)` partial restore. |
| `Fx` | `fly(...)`. `spike(...)` returns its display. `marker` is documented as 1.x-only. |
| datagen | `BlockTagGen` writes `arena_natural_ground`. |

## Pitfalls

**Tests**
- **Forcing an attack resets its cooldown** to its own value when it ends, overriding a test's long cooldown. Re-idle after the forced attack ends, not before: its end overwrites the cooldown again. (The glacier walls test saw new walls rise 500 ticks later.)
- **Bosses spawned in the test floor (helper y 1) are sunk into it** and cannot move: step-up fails.
  - Attacks that move the boss (skates, dashes) need the boss on the floor (y 2).
  - Give it `setNoAi(true)` until the forced attack, or it walks to its target first. `setNoAi(false)` right before `forceAttack`.
- **Survival test players** (`Bosses2Tests.survivalPlayer`):
  - they have no physics, so a throw is read from the velocity; `frozenGraspThrowsAPig` measures a real flight with a pig;
  - they cannot be hurt for their first 60 ticks;
  - difficulty must not be peaceful.
- **Reaching past the 16×16 floor:** arena edits and big zones can reach into the neighbouring test (the 16-block freeze, 14-block walls). Give such tests a batch of their own.
- **AI rule tests change** when a boss gets its own gap closer or anti-air:
  - `AiRuleTests.idle` now leaves anti-air moves free, since the flying rule must be able to start them;
  - ward tests put the boss's gap closers on cooldown;
  - `groundingPulseWithoutOwnAntiAir` picks a ground boss without its own anti-air at run time, and forces the pulse once none is left.
- **The anti-cheese teleport** counts while a boss attacks in place. A test target more than 6 blocks away gets the boss teleported after 160 ticks. It now waits for the attack, but positions still change after it: keep long tests' targets close, or expect the teleport.

**Attack code**
- `telegraph(t)` works only in WINDUP, at least 2 ticks before the impact. After that (later waves, hazards), use `telegraph(t, color, ticks)`.
- Use `later(...)` for the hits of an attack's own zones, and `laterUnlessDead(...)` for steady hazards and cleanup. Never `Scheduler.later`.
- A steady zone outlives a cancelled attack. Discard channelled ones in `onEnd`.
- New attacks need a stand-in `.animation(...)` naming an existing clip until their own exists, or `AnimationTests.animationSetsComplete` fails.
- Hint texts go in the boss's own method of `LangGen` / `LangGenDe`, then `runData`.
- **Frost bookkeeping is in memory only.** After a save and reload during a fight, walls no longer melt early or shatter; they are restored with the rest at the fight's end.
- **A candidate framework feature** for the lanes: saved, timed arena edits that survive a reload. Colossus pillars and the Void throne need the same thing.

**Particles**
- Trimmed: the slam burst went from 80 to 24 plus no ring; the breath from 18 to 6 per tick; the blizzard from 12 to 8 per tick; absolute zero from 20 per tick to 6 every other tick; the stage change from 200 to 40.
- Gone: all `Fx.marker`.

## Showcase (`Showcase.frostShots`)

Run it with `-PshowcaseOnly=boss2_frost_titan.*`. Every step is named, setups included, so the filter runs exactly these steps.

**Attack frames**
- Each attack is shot 2 ticks before its impact: the zones are nearly full and the rim pulses. The game is frozen with `/tick freeze` + `/tick step N`.
- Some attacks also get a frame after the impact (`_t<ticks>`): the spike wave, the breath, the grasp's hold, the walls, the storm, the volley in flight.
- Targets are an armour stand, a NoAI pig (for the grasp) and a floating stand with an elytra (for the volley).

**Arena:** `_arena_before`, `_arena_phase2`, `_arena_phase3`, `_arena_after`, on grass with two stone patches. After must match before.

**Stage changes:** `_stage2` and `_stage3`, from in front at eye height. The titan stands clear; the frost-edge spikes are low and far out.

**Not visible:** `blizzard`'s spikes and `absolute_zero`'s circles are made for survival players only, and the camera player is creative. The tests cover both.

## Test list (`FrostTitanTests`)

**Every attack:** one test per attack (`slamRuns` ... `shatterRuns`, `glacierWallRuns`).
- The boss is alive at the end.
- A survival player inside the zone is hurt.
- Through the whole RECOVERY: position unchanged, `currentAttack()` unchanged, `dealingUltimate()` false.
- `everyAttackIsTested` pins the moveset, the flags and the windows.

**Mechanics**

| Test | What it checks |
|---|---|
| `comboRunsItsChain` | the chain runs in order; frost is there at `shatter`; `shatter` hurts |
| `callbacksRunInOrder` | `onStart` / `onTick` / `onImpact` / `onEnd` order through a real boss, one shared log |
| `frozenGraspHoldsAndThrows` | skate, grab, frozen hold in front, throw velocity of about 10 blocks |
| `frozenGraspThrowsAPig` | real flight of 7–13 blocks |
| `rangedCheeseBringsTheGrasp` | the gap closer answers the ranged rule |
| `flierMeetsTheVolley` | the titan's own anti-air answers a flier, not the pulse |
| `glacierWallsRiseAndMelt` | walls through arena edits, melted after 600 ticks |
| `shatterBurstsOnlyTitanIce` | wall shattered and its neighbour hurt; natural ice and its neighbour untouched |
| `stageChangesFreezeTheGround` | radius 8, then 16, exact per column; restored after death |
| `arenaChangesOffFallsBack` | frost field and frost lines appear, hurt and slow; no block changes |
| `hidingTargetLosesItsCover` | the cover is broken, no teleport, the wall comes back |
| `realFightRestoresTheArena` | a full AI fight through all stages, then the arena exactly as before |
