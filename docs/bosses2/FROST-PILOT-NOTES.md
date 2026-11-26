# Frost Titan pilot: notes for the lanes (Tasks 11a and 11b)

The Frost Titan (`titans/FrostTitan.java`) is the first boss on the 2.0 framework. These notes record:
- the pattern used for each kind of move;
- the pitfalls found on the way;
- the timing table its animations are made to, and how they were made (Task 11b, "Animations").

Task 12 turns them into `LANE-GUIDE.md`. The tests are in `test/FrostTitanTests.java`, `test/BossLifecycleTests.java` and `test/ArenaTimedTests.java`. The notes include the fix round after the 11a reviews: channel zones, saved timed arena edits, and the helpers `Hazard`, `LineWall`, `SpreadingRings` and `BossArtifacts`.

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
| `blizzard` | 2–3 | 16 | 60 | 20 | 96 | Arms up by 16. Storm 16–75: chip every 5 ticks, spikes under the creatures in it every 12 |
| `glacier_wall` | 2–3 | 20 | 6 | 18 | 44 | Both fists into the ground at 20. Walls rise row by row at 20, 22 and 24 |
| `avalanche` | 2–3 | 20 | 4 | 18 | 42 | Calls the icicles down. They start falling at 12 and land at 20 |
| `absolute_zero` | 3 (ultimate) | 20 | 70 | 10 | 100 | Freeze checks at 20, 40, 60 and 80. A stagger always follows |
| `shatter` | 3 | 20 | 4 | 20 | 44 | Gathers 0–20; every bit of frost bursts at 20 |

**Combo `glacial_shatter`** (stage 3): `slam_triple` → `ice_spikes` → `shatter`, 160 ticks in all.
- No link uses `chainSkipsWindup()`, so no `_chain` clips are needed.
- Weight 10, cooldown 400, range 0–6.

**Clips:** since 11b every attack plays its own `attack.<id>`, as long as the attack, and `fullAnimationSet()` is true
(see "Animations"). The 11a stand-ins (`.animation(...)` borrowing another attack's clip) are gone.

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

Framework helpers on `CelestialBoss` (all bosses):
- `floor(p)`: `ground(p.x, p.z, getY())`, the ground under a point. Use it for every telegraph origin, so zones sit on snow layers and carpets.
- `holdFacing(p)`: turns the body and head to a point for this tick. Call it from `onTick` while the aim must hold. It wins over the AI step's turn toward the target, which comes first.
- `enemiesIn(Telegraph)`: the enemies a zone contains, by position, so what is shown is what hits.
- `isEnemy(e)`: the same test for a single target.
- `telegraphChannel(t, ticks)`, `artifacts()`.

### 1. Area hit around the boss (`slam`)

```java
.windup(18).active(4).recovery(16)
.onStart((b, t, i) -> { aimZone = Telegraph.circle(floor(position()), 5); telegraph(aimZone); })
.onImpact((b, t, i) -> { for (LivingEntity e : enemiesIn(aimZone)) { hitTarget(e, 14); ... } })
```

Never use `hitArea(position(), r, ...)` for a telegraphed hit. It measures distance plus width, not the zone.

### 2. Several waves in one attack (`slam_triple`)

- The first wave's zone uses `telegraph(t)` in `onStart`, timed to the impact.
- Each later wave is spawned when the previous one lands:
  - its zone with `telegraph(t, stageColor(), gap)`;
  - its hit with `later(gap, ...)`, with the same `gap`.
- **`later` carries its owner:** a `later()`, or a zone, made inside a `later()` callback belongs to the outer one's attack run. This holds even when the outer callback runs after its attack ended normally. A stagger cuts the whole chain of waves; another attack cut meanwhile does not take it along.
- ACTIVE covers every wave (`2 * gap + 4`), so no wave lands in the recovery.

### 3. A wave travelling along a line (`ice_spikes`)

- WINDUP shows the whole line, full at the impact.
- At the impact, a second line zone covers the segments still to come. Its life is `step * (n - 1)`.
  - A line zone fills from its origin, so its front is the wave's front. Segment k's far edge fills exactly when segment k bursts.
- Segment 0 hits in `onImpact`; segment k hits via `later(k * step, ...)`.
- Each segment's hit test is its own small `Telegraph.line`.
- A local `Set<UUID>` makes sure each enemy is hit once.

### 4. A channelled cone (`frost_breath`)

- **Aim:** the direction is fixed in `onStart`; `holdFacing` holds it through WINDUP and ACTIVE.
- **WINDUP:** the cone, via `telegraph(t)`.
- **At the impact:** `telegraphChannel(aimZone, activeTicks)`, a steady zone owned by the run.
  - It goes the moment the attack ends, on every path: normal end, early end, abort, target lost or dead, stagger, scene, boss death.
  - Nothing to discard by hand.
- **Damage:** in `onTick` every 4 ticks, with `enemiesIn(zone)`. It is attack-scoped, so it stops with the attack.
- **Do not** use a plain steady zone for this. Steady zones stay when their attack is cut, which is right only for hazards left behind (pattern 8).

### 5. Gap closer that moves the boss (`frozen_grasp`)

- **Range:** `gapCloser()` with the range it can close (0–20). The AI's ranged rule starts it for an archer more than 12 blocks away.
- **Target check:** `when((b, t) -> isEnemy(t))`, so it never skates after a creative player it could not grab.
- **Skate:** during WINDUP, `move(MoverType.SELF, step)` with the same step every tick.
  - It is blocked by walls and climbs steps.
  - It keeps no momentum, so the recovery holds still.
  - The slide is shortened so the boss stays within `HOME_LEASH - 4` of home, where the anti-cheese would not pull it back.
- **Grab:** a circle at the destination. At the impact the boss takes the nearest enemy that is both in the zone and within reach of where the boss actually is.
  - A player comes first, then any `Mob`. Armour stands are skipped.
  - The victim is taken off any mount with `stopRiding()`.
- **Hold:** in `onTick`, `teleportTo` the victim in front of the boss each tick, with zero velocity.
  - Lets go of a victim that died, logged out or left the level.
- **Throw:** `later(GRASP_HOLD, ...)`, attack-scoped. If the hold is cut (stagger, stage change, target lost), the victim is let go, not thrown.
  - `onEnd` clears the hold. It runs on every path, also with a null target.

### 6. Anti-air (`icicle_volley`)

- `antiAir()`, with a range that covers targets high above (0–40). Distance includes height.
- `when(airborne)`: gliding, flying, or `ai().airTicks() >= BossAi.HIGH_TICKS`.
  - The last condition is what the flying rule waits for. If `when` refused a merely high target, the rule would ask, `canStart` would fail, and the boss would wait forever. See `antiAirAttack` in `BossAi`.
- **Visual:** `Fx.fly(from, to, ...)`, an icicle display that arrives in N ticks.
- **Hit:** `later(N, ...)` checks the target is still an enemy, in range and in sight, then calls `hitTarget` and `BossAi.groundTarget(this, t)`.
- **Warning:** an action-bar hint to the target only. There is no ground zone, since the target is in the air.

### 7. A storm with hits inside it (`blizzard`)

- **The storm's radius:**
  - WINDUP shows it.
  - At the impact it becomes a channel (`telegraphChannel`) for the storm's ACTIVE ticks.
  - The chip damage in `onTick` tests that zone.
- **Spikes:** each creature in the storm gets a spike under it: players and mobs, not armour stands, at most 8 per volley.
  - Each spike has its own zone, `telegraph(circle, color, 14)`, plus `later(14, hit)`.
  - The last volley lands before ACTIVE ends.
- **Readability** (checked in `boss2_frost_titan_blizzard_t19`): the channel is an even disc. A spike zone on top of it stands out by its dark rim and its filling centre.

### 8. An arena edit attack (`glacier_wall`): `LineWall`, edit groups, `Hazard`

- **Plan in `onStart`:** the wall lines, their zones, and `LineWall.columns(boss, from, to, true)`.
  - Columns are found on the ground; a cover on it is replaced.
  - **Thick:** each column touches the next one by a side, so diagonal walls read as solid lines with no stair gaps.
  - The walls are turned so the target stands between two of them.
- **At the impact:** `LineWall.raise(boss, columns, height, rowState, rowDelay, arena().group(FROST, now + WALL_TICKS))`.
  - Row 0 is placed now, higher rows via `later` (a cut attack raises no more rows).
  - Blocks go only into free space. A creature standing in a column keeps that column free.
  - Packed ice for the body, blue ice on top. Never plain ice.
- **Timed, tagged edits:** `arena().set(pos, state, tag, expiresAt)`, or a `group(tag, expiresAt)`.
  - Tag and expiry are saved in `ArenaEditData`.
  - The level's own tick ends them, so they end on time with the boss unloaded and after a restart.
  - An expiry in an unloaded chunk ends as that chunk loads.
  - Find a group with `arena().positions(tag)`: the blocks still standing, read from the saved record, so it works after a reload.
  - End a group early with `arena().expire(tag)`.
- **Stacking:** the edits at one position are a stack of layers over the original.
  - When a layer ends, the block becomes the layer under it, or the original once none is left. A wall standing in the freeze's snow layer melts back to the snow.
  - The original only comes back at the end of the fight.
  - A plain edit over a plain top replaces it, so nothing piles up.
- **Fallback when the arena refuses:** if `wall.refused()` (some column was free, none could be placed), start a `Hazard`:
  - `Hazard.start(boss, Telegraph.line(a, b, 0.75), 300, 20, e -> { hitTarget(e, 2); chill(e); })`;
  - it is a steady zone with `laterUnlessDead` pulses, so it outlasts a cut attack;
  - its handle offers `discard()` and `gone()`;
  - register it with `artifacts().hazard(FROST, h, reach)` so shatter finds it.

### 9. Something falling from the sky onto a line (`avalanche`)

- WINDUP shows the line.
- The falling visuals are scheduled from `onStart` with `later(1 + impactTick - fall, ...)`, so they land on the impact. `onStart` runs one tick before `onTick(0)`.
- The hit is in `onImpact`.

### 10. Ultimate with a zone per player (`absolute_zero`)

- **Zones:** in `onStart`, every player gets a circle where they stand (`telegraph(t)`, full on the impact).
- **Checks:** each check runs as `asUltimate(...)`. It then spawns new circles (`telegraph(t, color, 20)`) and the next check, a nested `later(20, ...)`, so a cut ultimate checks no more.
- **Timing:** ACTIVE ends after the last check, so no ultimate damage lands in the recovery.

### 11. Detonating what the boss left (`shatter`): `BossArtifacts`

`artifacts()` keeps what a boss leaves standing, by tag. The Frost Titan uses the tag `FROST`.

| Kind | How it is registered | Survives a reload |
|---|---|---|
| Display spikes | `spikes(tag, list, zone, until)`. The list may grow as a wave rises. | No (by design) |
| Hazards | `hazard(tag, hazard, reach)` | No (by design) |
| Edit groups | the arena edits with that tag (`group(tag, …)`), read from the saved record | Yes |

**Calls:**
- `any(tag)`.
- `zones(tag, reach)`:
  - the spikes' and hazards' zones;
  - for edit groups, one zone per connected run of standing columns (`BossArtifacts.zonesAround`), so a partly broken wall only reaches from what is left.
- `burst(tag)`: spikes break, hazards end, edit groups end (`expire`, with break particles on the top blocks).

**Shatter:**
- `when(hasFrost)`;
- shows `zones(FROST, 3)` in WINDUP;
- at the impact, asks again (only frost still there hits);
- hits each enemy once;
- then `burst(FROST)`.

**Zone shape:** `Telegraph.grown(reach)` grows a line by the reach on each side but only half of it past its ends. Its corners sit near 1.1 × reach, not 1.4 ×. A rectangle stands in for the round-ended shape.

**Why frozen ground is not frost:**
- the stage-3 freeze covers 16 blocks around the titan;
- if the floor counted, shatter would hit the whole arena, and "stay away from the ice" would be impossible;
- so frost is what the titan raised or left standing, not the ground it froze. The freeze edits are untagged.

**The combo builds its own frost:** in stage 3, `slam_triple`'s last wave leaves a ring of spikes and `ice_spikes` leaves its line.

### 12. Stage change (`onPhaseChange`): `SpreadingRings`

- **No damage and no push.** The scene's shockwave is the only push.
- **The freeze:** `SpreadingRings.spread(boss, centre, radius, step, minShare, column, onRefused, onDone)`.
  - One ring every `step` ticks.
  - `step = SpreadingRings.step(radius, sceneTicksLeft(), 2)`, so it finishes within the scene: 2 ticks per ring with cinematic scenes, 1 with plain 30-tick ones.
  - The column function freezes natural ground (tag `arena_natural_ground`): a snow layer on soil and snow, packed ice on rock and sand. It reports CHANGED, NOTHING or REFUSED.
- **Refusal is decided for the whole area:**
  - at once if `arena().allowed()` is false (config off, mob griefing);
  - else at the end, if under 25 % of the columns with ground to change could change (claims).
  - Then `onRefused` starts a `Hazard` frost field over the area that slows only, for 100 ticks.
- **The spikes:** `onDone` raises a ring of small spikes (1.6–2.6 high) where the frost stops, well clear of the titan's silhouette.

### 13. Hiding

`onTargetHidden(t) { return breakCover(t); }` opens a tunnel through arena edits. It teleports if the cover is refused or too thick.

### 14. Combo and variant

- `slam` uses `phases(0, 1)`; `slam_triple` uses `phase(2)` and `variantOf("slam")`. They share a cooldown lane.
- The combo names `slam_triple`, the form that exists in its stage. `BossCombo.validate` refuses a stage-3 combo with `slam`.

## Framework changes from the pilot and its fix round

| Class | Change |
|---|---|
| `CelestialBoss` | `floor(p)`, `holdFacing(p)`, `enemiesIn(Telegraph)`, `isEnemy` public, `stageColor()` public, `artifacts()`. |
| `CelestialBoss` (lifecycle) | `telegraphChannel(t, ticks)`: a run-owned steady zone, discarded on every end path. `onEnd` runs on every end path, its target may be **null**. `later` carries its owner into nested calls and the zones they make. |
| `CelestialBoss` (anti-cheese) | The unreachable teleport counts only time without an attack, so a chain held in place never arms it for the opening, and it never fires mid-attack. The home teleport (beyond `HOME_LEASH` = 48) waits for the running attack, at most `HOME_WAIT_MAX` = 60 ticks, then cuts it. |
| `BossAttack` | `allowedIn(phase)`. The `onEnd` doc states that the target may be null. |
| `ArenaEdits` / `ArenaEditData` | Layers (stacked edits) with tag and expiry, saved: `set(pos, state, tag, expiresAt)`, `group(tag, expiresAt)`, `positions(tag)`, `expire(tag)`, `allowed()`. The level tick ends due layers; a chunk load ends the ones that were due while it was unloaded. `restore(positions)` and the `NATURAL_GROUND` tag remain. |
| `Hazard` (new) | A steady zone plus `laterUnlessDead` pulses, with `discard()`, `gone()` and `area()`. |
| `LineWall` (new) | `columns(…, thick)` and `raise(…)` over an edit group, with the entity-free check and `refused()`. |
| `SpreadingRings` (new) | Rings by distance, a step, a column function, a whole-area refusal decision, and `step(radius, within, preferred)`. |
| `BossArtifacts` (new) | Spikes, hazards and edit groups by tag: `any`, `zones`, `burst`, and `zonesAround(blocks, …)`. |
| `Telegraph` | `grown(reach)`. |
| `Fx` | Every display gets the tag `celestialascent_fx`. Such displays are dropped when they load from disk (`Fx.Orphans`, `EntityJoinLevelEvent`), so effects never outlive a reload. Also `fly(...)`; `spike(...)` returns its display. |
| datagen | `arena_natural_ground`, now without terracotta and sandstone. |
| `CelestialBoss` (11b) | `onIntro(ticks)`: called as the INTRO scene starts (the place for what the intro animation needs around the boss). |
| `Fx` (11b) | `block(level, pos, state, shape, life)` and `reshape(display, shape, ticks)`: a display of any shape with its own lifetime, eased into a new shape (a reshape within 2 ticks of the spawn jumps: the client has no first state yet). |
| `CelestialBoss` (11b fix) | `tickHeadTurn`: the body faces where the head does while attacking, staggered or in a scene (body yaw is never synced, see Animations). `headLooks()`. `deathFx(sl, deathTime)`: the DEATH scene's effects, a hook (default: the 1.x smoke). `stageSize()` and `STAGE_GROWTH`. |
| `client.HeadLookModel` (11b fix) | The head follows the look direction only while the entity says so: bosses not in a scene or staggered, minions not while appearing or dying. Used by `BossRenderer` and `MinionRenderer`. |

## Pitfalls

**Tests**
- **Never register tick callbacks from inside a callback.** `onEachTick` or a helper calling it inside `runAfterDelay` changes the test's schedule while it is being read, and crashes the whole GameTest server. Register everything at setup, and keep entities that change mid-test in a holder (`FrostTitan[] boss`).
- **An attack object belongs to the boss instance that made it**, since its callbacks capture that `this`. After a reload, force the new titan's attack by id. The old object would run on the old, removed titan and throw.
- **Forcing an attack resets its cooldown** to its own value when it ends. Re-idle after the forced attack ends.
- **Bosses spawned in the test floor (helper y 1) are sunk into it** and cannot move.
  - Attacks that move the boss need it on the floor (y 2), with `setNoAi(true)` until the forced attack.
- **Survival test players** (`Bosses2Tests.survivalPlayer`):
  - they have no physics, so a throw is read from their velocity, and "not thrown" means the velocity did not change after the cut;
  - they cannot be hurt for their first 60 ticks;
  - difficulty must not be peaceful.
- **A stage change's shockwave sets players' velocity.** Do not mistake it for an attack's push.
- **Poise staggers on the boss's next AI tick,** not inside `hurt`.
- **Reaching past the 16×16 floor:** arena edits and big zones reach into the neighbouring tests. Give such tests their own batch. Walls past the floor stand lower, on whatever ground is there.
- **AI rule tests change** when a boss gets its own gap closer or anti-air:
  - `AiRuleTests.idle` leaves anti-air free;
  - ward tests put gap closers on cooldown;
  - `groundingPulseWithoutOwnAntiAir` picks an unconverted ground boss at run time.
- **Simulating a reload:** for the boss, save its NBT, call `setRemoved(UNLOADED_TO_CHUNK)` (not `remove`, which restores the arena), then load a new instance. For the arena data, `save` then `load` it into the level's data storage.

**Attack code**
- `telegraph(t)` works only in WINDUP, at least 2 ticks before the impact. After that, use `telegraph(t, color, ticks)`, or `telegraphChannel` for the attack's own lasting area.
- Use `later(...)` for an attack's own delayed hits (nested ones too), and `laterUnlessDead(...)` for hazards and cleanup. Never `Scheduler.later`.
- **Survives a reload:** arena edit groups (tag, expiry and stacking).
- **Does not survive a reload, by design:** spikes (Fx displays are dropped as they load), hazards, channels and every zone. Do not build a mechanic that needs them after a reload; tag the arena edits it needs instead.
- New attacks need a stand-in `.animation(...)` until their own clip exists.
- Hint texts go in the boss's own method of `LangGen` / `LangGenDe`, then `runData`.

**Particles**
- Trimmed: the slam burst went from 80 to 24 plus no ring; the breath from 18 to 6 per tick; the blizzard from 12 to 8 per tick; absolute zero from 20 per tick to 6 every other tick; the stage change from 200 to 40.
- Gone: all `Fx.marker`.

## Showcase (`Showcase.frostShots`)

Run it with `-PshowcaseOnly=(hud_)?boss2_frost_titan.*`. Every step is named, setups included, so the filter runs
exactly these steps. 11b extended it to the full tour (see "Animations", Showcase).

**Attack frames**
- Each attack is shot 2 ticks before its impact: the zones are nearly full and the rim pulses. The game is frozen with `/tick freeze` + `/tick step N`.
- Some attacks also get frames after the impact (`_t<ticks>`): the spike wave, the breath's channel, the grasp's hold, the thick walls, the storm with its channel disc and a spike under the pig, the volley in flight.
- Targets: an armour stand, a NoAI pig (for the grasp and the blizzard) and a floating stand with an elytra (for the volley).

**Arena:** `_arena_before`, `_arena_phase2`, `_arena_phase3`, `_arena_after`, on grass with two stone patches. After must match before.

**Stage changes:** `_stage2` and `_stage3`, from in front at eye height.

**Not visible:** `absolute_zero`'s circles are made for survival players only, and the camera player is creative. The tests cover them.

## Tests

**`FrostTitanTests`, every attack:** one test per attack (`slamRuns` ... `shatterRuns`, `glacierWallRuns`).
- The boss is alive at the end.
- A survival player in the zone is hurt.
- Through the whole RECOVERY: position unchanged, `currentAttack()` unchanged, `dealingUltimate()` false.
- `everyAttackIsTested` pins the moveset, the flags and the windows.

**`FrostTitanTests`, mechanics:**

| Test | What it checks |
|---|---|
| `comboRunsItsChain` | the chain runs in order; frost is there at `shatter`; `shatter` hurts |
| `callbacksRunInOrder` | the callback order through a real boss, one shared log |
| `breathConeGoesWithItsTarget` | target killed mid-breath: the cone is gone one tick later |
| `frozenGraspHoldsAndThrows` | skate, grab, frozen hold, throw velocity of about 10 blocks |
| `frozenGraspThrowsAPig` | real flight of 7–13 blocks |
| `graspLetsGoWhenStaggered`, `graspLetsGoAtAStageChange` | the victim is let go, not thrown |
| `graspVictimDiesMidHold`, `graspVictimLeavesMidHold` | the hold ends cleanly |
| `rangedCheeseBringsTheGrasp`, `flierMeetsTheVolley` | the AI rules use the titan's own moves |
| `glacierWallsRiseAndMelt` | freeze, walls over the snow, titan reloaded halfway, the walls still found by tag, melted on time back to the snow, grass back at the end |
| `wallLeavesAStandingPlayersColumnFree` | the player's column stays air; the wall stands on both sides |
| `shatterBurstsOnlyTitanIce` | the wall's neighbour is hurt; natural ice and its neighbour are untouched |
| `shatterAfterAWallPartlyGone` | zones only from the standing part |
| `shatterAfterAReloadFindsTheWalls` | the reloaded titan finds its walls by tag and bursts them |
| `stageChangesFreezeTheGround` | radius 8, then 16, per column; restored after death |
| `arenaChangesOffFallsBack` | a frost field and frost lines (hazards) appear, hurt and slow; no block changes |
| `hidingTargetLosesItsCover` | the cover is broken, no teleport, the wall comes back |
| `realFightRestoresTheArena` | a full AI fight, then the arena exactly as before |

**`BossLifecycleTests`:**
- a channel goes on every end path (target killed, abort, stagger, stage change, death) and with a normal end;
- `onEnd` runs with a null target;
- a nested `later` keeps its attack;
- Fx displays are dropped on a reload;
- the home teleport waits for the attack, at most 60 ticks;
- the unreachable counter does not count during attacks.

**`ArenaTimedTests`:** a timed layer expires; it expires with the boss unloaded; tag and expiry survive a save and reload; layers stack (a wall over snow melts back to the snow, a lower layer ends silently, two timed layers end in turn).

## Animations (Task 11b)

The Frost Titan has the full 2.0 set: `fullAnimationSet()` is true, so `AnimationTests.animationSetsComplete` checks it
strictly (every own clip present, each at least as long as its attack, the whole base set).

| Clip | Ticks | Stage shown in | What it is |
|---|---|---|---|
| `idle`, `idle_p2`, `idle_p3` | 72, 48, 32 (loops) | 1, 2, 3 | calm and heavy, slow breath and a slow look round → tense, knees bent, fists working, weight shifting → crouched forward, wide, claws out, panting and snarling |
| `walk`, `walk_p2`, `walk_p3` | 24, 26, 23 (loops) | 1, 2, 3 | heavy stomp → lower, heavier, a shudder at every step → crouched, longer and quicker strides, arms wide and forward |
| `intro` | 120 | 1 | curled up in its ice shell, straining (0–14), bursts out (15–16), rises into a double-biceps flex (by 40), roars (40–80), fists together, glares (80–106), settles |
| `phase2` | 70 | 2 | jolted, doubles over clutching its core while the crown grows, straightens into a roar at the sky, fists flexed up, sinks into the stage-2 stance |
| `phase3` | 70 | 3 | the back spikes erupt and slam it forward, it rears up chest out (core blazing), drops into a crouched roar, settles into the stage-3 crouch |
| `death` (held) | 140 | 1 | rocked, sinks to its right knee braced on its fist, the armour cracks apart (the bones drift apart with every spasm), collapses, shatters (gone by 112) |
| `stagger` | 50 | any | rocked back a step, slumps to a half-kneel, hand on knee, heaving, pushes back up |
| `phase` | 40 | any | the 1.x clip, kept: the AI's grounding pulse falls back to it (`animationChain`), though this boss has its own anti-air |
| `attack.<id>` | = duration | | one per attack, the impact on the windup tick (table above) |

**Files** (tools/art/titans):
- `frost_titan_anims.py`: every clip, the base postures (`POSE`), the key ticks of each sheet (`SHEETS`). `frost_titan.py`
  keeps the model and shaders byte-identical and only imports `clips()` from it.
- `rigkit.py` (new, for every titan): `tk(ticks)`, forward kinematics on the built model (`Rig`, the maths geo_preview
  uses), `Legs` (two-bone leg IK), `step_arc` (a stepping foot), `reach` (numeric arm IK), `clip_pose`.
- `clip_sheet.py` (new): key-frame sheets (`sheet`) and close multi-view frames (`views_of`), with the stage's parts.
- `anim_check.py` (new): limb clipping (oriented-box overlap depth beyond the rest pose), sole sink/lift/slide, lowest
  point, per clip and stage.
- `validate.py`: the Frost Titan's spec lists the 2.0 set with its lengths; scene clips must not loop.

### How a clip is authored

- **Keys in ticks.** `K((tick, value[, ease]), ...)` and `T(...)` (a Track over ticks) write keys straight from the timing
  table: `(18, pose, "in3")` is the slam's impact. The clip length is `tk(duration)`: exactly the attack.
- **Start and end at rest.** The "attack" controller blends in from whatever idle runs (stage 1, 2 or 3) and "main"
  blends back after, so attack clips start and end on the rest pose (validate.py enforces it). Stage-3-only attacks do
  too: a combo link starts the next clip from the last one.
- **Impact = hardest pose.** The move into the impact eases `in3` or `snap` (fast at the end, a smear in 1–2 ticks), the
  pose overshoots 2 ticks later (`out`), a `tremor(t, a, b, c, d, amp)` shakes it, the body drops (`hip`), the jaw opens.
  Then it holds through ACTIVE, and RECOVERY eases back (`io`).
- **Legs through IK.** `legs().apply(c, hip=, body_rot=, feet=, knee_out=)` owns the body bone and all leg bones: give the
  pelvis offset and turn as functions of t, the feet stay planted and flat (ankle error 0, checked by FK), the knees
  point forward (or out by `knee_out` degrees), the hips follow the pelvis when it turns or tilts. `feet(t)` can move a
  foot (`stance(fx, (rz, lz))`, `feet_track(...)`, `rk.step_arc(k, t0, t1, from, to, lift)` for a step). Don't drop the
  hip further than the legs reach: the solver clamps, the foot would lift.
- **Contacts through reach.** `solve(c, tick, side, target, guess, where="bottom"|"front"|"grip")` gives the arm and
  forearm rotation that puts that fist point on `target` (model units, Bedrock: front is -Z, the model's right is -X) with
  every other bone posed as already keyed. Key the body first, then solve. It prints a warning when the fist misses by
  more than a unit (out of reach: the shoulder moves with the lean). Give a sensible guess: the twist is held hardest
  (`reg`), a free twist is what makes a reached pose look broken.
- **Loops start on their base pose** (`POSE[p]`, deltas that are 0 at t=0), so a stage change's clip can end exactly on
  the new idle's first frame and "main" blends without a jump. Every loop term has a whole number of periods in the
  loop.
- **Secondary motion:** `drag(c, bone, [(src, gain)], lag)` turns a bone against how its sources moved over the last
  `lag` seconds (the beard after the neck and chest, the stage-2 icicle fringe after the arm). It fades out over the last
  4 ticks of a non-looping clip, so the clip still ends at rest.
- **Raised arms shrug:** `shrug(c)` moves each arm bone out and up as the arm rises past 60° (full at 140°): the
  pauldron sits above the shoulder pivot and would otherwise swing into the head and the crown. `finish(c)` adds the
  shrug and the secondary motion; call it last in every clip.

### Bedrock and GeckoLib pitfalls found

- **Overhead arms flip `rz`.** For a hanging right arm `rz > 0` swings the hand out; once the arm points up (`rx` near
  -170), `rz > 0` moves the fist *in*. Fists together overhead: `(-170, 0, +16)` on the right.
- **A biceps flex needs the twist.** The elbow hinges about the arm's local X, so an arm raised to the side bends its
  forearm forward. Twist the upper arm `ry` 80° (mirrored on the left) and the forearm bends upward: the intro's flex is
  `arm (-10, 80, 78)`, `forearm (-100)`.
- **The head's X and Y rotation belong to the look** (GeckoLib's turnsHead sets them every frame, after the clips) in
  every clip that plays while the head looks: the loops, the attacks, `phase` (the grounding pulse). Animate the neck
  there. Scene and stagger clips (and a minion's spawn and death) own the head: `client.HeadLookModel` turns the look
  off then. `titanlib.Clip.bake` refuses head x/y keys outside `Clip.HEAD_FREE` (`intro`, `phase2`, `phase3`, `death`,
  `stagger`, `spawn`), so such a key can't be lost silently.
- **Body yaw is never sent to the client.** Vanilla's `BodyRotationControl` keeps a standing mob's body within 75 degrees
  of its head and closes the rest only after the head has been still for 10 ticks, so a scripted turn (`holdFacing`)
  drew the body up to 75 degrees behind the server's facing (the grasp's victim floated beside the hand).
  `CelestialBoss.tickHeadTurn` sets the body to the head while attacking, staggered or in a scene, on both sides; in the
  base state vanilla's head turn and body smoothing stay (test: `BossLifecycleTests.bodyTurnsWithTheHeadWhileActing`).
- **A gameplay point on the model reads the clip's number.** `FrostTitan.GRASP_GRIP` (model pixels) is where the clip
  holds the right fist through the hold (`frost_titan_anims.py` reads that Java line, `java_vec3`, and solves the fist
  onto it at ticks 18, 34 and 37); `FrostTitan.modelPoint(px)` turns it into the world with `yBodyRot` and `stageSize()`,
  and the victim's chest (`GRASP_HELD_AT` of its height) is pinned there.
- **Stage bones' scale belongs to `StageBones`** (the grow-in sets it every frame). Animate their parents, or rotate them.
- **Clips show behind the server.** An attack clip starts after the "attack" controller's 2-tick blend: its impact frame
  shows 2 ticks after the server's impact (the hit, the sound, the particles). Scene and stagger clips start after
  "main"'s 5-tick blend plus the tick the state takes to arrive: about 6 ticks behind the scene. Anything the server does
  in step with a scene clip must add those 6 ticks (`SHELL_BURST` = 21 for the clip's burst on its tick 15).
- **The veterans' intro is 40 ticks** and cuts the intro clip there: the intro is built so the titan has burst out and
  risen by tick 40, and the shell bursts long before.
- **Death without cinematic scenes is 80 ticks** (`DEATH_TICKS_PLAIN`): the clip is cut mid-collapse there (the titan is
  removed). Only the 140-tick scene shows the shatter.
- **Euler keys interpolate per angle.** A big change in two axes at once (an arm from a twist to a swing) can pass
  through odd in-between poses. Look at the in-between ticks on the sheet, add a key where it twists wrong.
- **The animation file was large** (about 1 MB indented): IK and tremors bake to many keys. `export_anims` writes it
  compact now (350 KB, about 100 KB in the jar); the key reduction stays linear (GeckoLib interpolates linearly).

### Timing tricks

- The windup reaches its pose at the end of WINDUP: hold the last 2–3 windup ticks still (tension) and let the swing
  happen in the last 2 ticks, so the impact frame lands on the tick.
- The skate of `frozen_grasp` moves the entity, not the clip: the clip only poses a gliding lunge (the right foot pushes
  back, then steps under to plant on 18). The half turn of the hold is the entity's yaw too: the clip holds still.
- `frost_breath` holds its facing: the head stays fixed through ACTIVE (a sweep would lie about the cone).
- `slam_triple` puts its three impacts on 16, 29, 42 (right, left reaching further for the outer ring, both).
- `absolute_zero` adds a pulse on every check (40, 60, 80): `pulse(t, tick)` peaks 2 ticks after.

### The intro shell

The shell is Fx displays, not model bones (no hidden-by-default bones, no change to the model or the stage
textures): `CelestialBoss.onIntro(ticks)` (new hook, called as the INTRO scene starts) lets `FrostTitan` build 9 slabs and
3 cap plates round the crouched titan (`Fx.block`, each with its own lifetime), crack them twice (`Fx.reshape`, 2-tick
jolts) and burst them on `SHELL_BURST`: out, up, tumbling, then down and shrunk away within `SHELL_FLIGHT` ticks. Pieces on
the side the titan faces fly sideways and a little back, clear of the players and of the title card under the titan.
The titan keeps its pieces (`shell`) and discards them in `remove()`, so a titan discarded mid-intro leaves nothing
standing (`FrostTitanTests.introShellGoesWithTheTitan`); the cracks and the burst are scheduled to run unless the titan
was removed, so one killed mid-intro still bursts out.

### Death effects

`CelestialBoss.deathFx(sl, deathTime)` is the DEATH scene's effects. The default keeps the 1.x smoke (a vanilla explosion
puff every 4 ticks for 60 ticks), which covered the titan exactly where its armour cracks off. `FrostTitan` overrides it,
timed to its clip's beats plus the scene lag (`DEATH_LAG` = 6): a puff of snow as the blow lands, at each spasm (clip
ticks 34, 44, 52, 58, 64, peaking 2 later) a small crack of packed-ice block particles, ice bits and snowflakes where
that piece comes loose (right shoulder, left shoulder, head, chest, arm: `modelPoint` on the kneeling pose, just
outside the body) with a glass crack, and at the shatter (clip tick 97) ten ice shards (`Fx.fly`) flying outward plus a
burst of ice particles. Lanes: override `deathFx` with effects in step with your own death clip, small and outside the
body; nothing big on the body while it breaks apart.

### Sheet workflow

1. `python frost_titan_anims.py [clip ...]` writes the animation file (no texture painting, a few seconds) and the sheets
   of those clips (all without arguments) to `preview/clips/` (git-ignored): front, 3/4 and side, the stage's parts, at
   the ticks in `SHEETS` (impacts marked).
2. Look at every sheet. For a key pose, `clip_sheet.views_of(name, clip, [ticks], stage, views, scale)` renders it large
   from several sides. Front is -Z: in the side view the titan faces right.
3. `python anim_check.py frost_titan --stage N` for clipping and feet. Arms into the chest at the shoulder show up when
   the arms go overhead; lift the arm bones a little (`pos`) there.
4. `python validate.py` (0 errors), then `python build_all.py` for the full build.
5. In game: `-PshowcaseOnly=(hud_)?boss2_frost_titan.*`.

### Showcase

`Showcase.frostShots` is the full tour now:
- `hud_boss2_frost_titan_intro` and `_de`: the player's Frost Titan kill is forgotten first (`forgetKill`), else the
  showcase player (every boss defeated) gets the 40-tick veterans' intro without a card; a step after the intro shots
  gives it back (`restoreKills`). Camera above, so the titan stands clear of the card.
- `boss2_frost_titan_intro_t<k>`: the intro at clip ticks 4 to 100 (in the shell, cracking, the burst, rising, risen,
  roaring, glaring).
- Every attack: the wide shot 2 ticks before the impact (zones), `_impact` (the clip's impact frame, from a player's eye
  height), named poses (`_pose_t13`, ...) and the wide frames after the impact.
- `_phase2_t<k>`, `_phase3_t<k>`, `_stagger[_t<k>]`, `_death_1/2/3`, `_idles`, `_idle_p1/2/3`, `_walk_p1/2/3`,
  `_antiair`, `_minion`, `_arena_before/phase2/phase3/during/after`.
- Frozen shots step `ATTACK_LAG` (2) or `MAIN_LAG` (6) ticks further, so the frame shown is the clip tick named.
- `boss2_anim_attack_long_*` moved to the Sentinel Construct's overload (84 ticks on a 36-tick clip): the Frost Titan has
  no attack longer than its clip any more.

### Open for Task 12 (not done in 11b)

- A synced scene length plus a speed handler for DEATH and TRANSITION, so a clip can follow a shortened scene (the
  80-tick plain death cuts the 140-tick clip mid-collapse).
- Lead constants for the blend lag (the attack controller's 2 ticks, "main"'s 5 plus a tick), instead of each boss
  adding them by hand (`SHELL_BURST`, `DEATH_LAG`, the showcase's `ATTACK_LAG` / `MAIN_LAG`).
- One toolkit shared by tools/art/titans and tools/art/bosses (rigkit, clip_sheet, anim_check, the head check).
- One timings file exported from Java (windups, impacts, grips), read by the art scripts, instead of copying numbers
  (`java_vec3` reads one constant today).
- Stage-3-only attacks starting from the `idle_p3` base pose instead of the rest pose.
- A 4-tick attack blend (the attack controller's 2 ticks pop out of a crouched idle).
