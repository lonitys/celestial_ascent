# Frost Titan pilot: notes for the lanes (Tasks 11a and 11b)

The Frost Titan (`titans/FrostTitan.java`) is the first boss on the 2.0 framework. These notes record:
- the pattern used for each kind of move;
- the pitfalls found on the way;
- the timings its animations are made to, and how they were made (Task 11b, "Animations"), on the shared toolkit and
  timings file of Task 12a ("Animation framework (Task 12a)").

Task 12 turned them into `LANE-GUIDE.md`, the guide the lanes follow. The tests are in `test/FrostTitanTests.java`, `test/BossLifecycleTests.java` and `test/ArenaTimedTests.java`. The notes include the fix round after the 11a reviews: channel zones, saved timed arena edits, and the helpers `Hazard`, `LineWall`, `SpreadingRings` and `BossArtifacts`.

## Timings (animate to these)

**The numbers live in one file: `tools/art/timings/frost_titan.json`** (Task 12a). Java writes it from the registered
attacks (`boss/BossTimings`, `./gradlew runGameTestServer -PwriteTimings`), and `TimingsTests.timingsFilesAreCurrent`
fails while the checked-in file differs from the live values. It holds, per attack, the windup, active and recovery
ticks, the duration, the impact tick and the stages it runs in; the scene lengths in both modes; the blends and the
leads; and the boss's own points and beats (`exportTimings`: the grasp's hand, the slam_triple impacts, the throw, the
absolute_zero checks, the intro's strains and burst, the death's cracks and shatter). `frost_titan_anims.py` and
`validate.py` read it; nothing copies those numbers by hand any more.

All times are in ticks (20 per second). The attack starts on tick 0.

- **Impact:** tick = windup, the first ACTIVE tick. `onImpact` lands the hit there.
- **WINDUP:** the telegraph. The wind-up pose is reached at the end of WINDUP.
- **RECOVERY:** the player's opening. The boss holds still and only turns to its target; ease back to idle here.
- **Clip length:** exactly the attack. `AnimationTests` checks at least the duration, `validate.py` the timings file's.

What happens when in each attack, by the beats the file names:

| Attack | Stages | What happens when (for the clip) |
|---|---|---|
| `slam` | 1–2 | Both fists come down on the impact; a ring of spikes; fists stay in the ground through the recovery |
| `slam_triple` | 3 | Three slams (beat `impacts`): inner circle, then the outer ring (4.5–8.5), then the inner circle again; right, left, both fists |
| `ice_spikes` | 1–3 | Arm drives into the ground on the impact. Spikes race out along the line, one segment every 2 ticks, until `wave_end` |
| `frost_breath` | 1–3 | Rears back in the windup; breathes from the impact to `breath_end` in one fixed direction (it holds its facing from tick 0) |
| `frozen_grasp` | 1–3 | Crouch, then the entity skates forward (the clip only poses). Grab on `grab`, hold while the entity turns 180° (yaw, not the clip), throw on `throw` |
| `icicle_volley` | 1–3 | Faces the flier and winds up. Flings icicles up on the impact; they arrive on `arrive` |
| `blizzard` | 2–3 | Arms up by the impact. Storm to `storm_end`: chip every 5 ticks, spikes under the creatures in it every 12 |
| `glacier_wall` | 2–3 | Both fists into the ground on the impact. Walls rise row by row (`rows`) |
| `avalanche` | 2–3 | Calls the icicles down. They start falling on `fall_start` and land on the impact |
| `absolute_zero` | 3 (ultimate) | Freeze checks on `checks`. A stagger always follows |
| `shatter` | 3 | Gathers in the windup; every bit of frost bursts on the impact |

**Combo `glacial_shatter`** (stage 3): `slam_triple` → `ice_spikes` → `shatter`, 160 ticks in all.
- No link uses `chainSkipsWindup()`, so no `_chain` clips are needed.
- Weight 10, cooldown 400, range 0–6.

**Clips:** since 11b every attack plays its own `attack.<id>`, as long as the attack, and `fullAnimationSet()` is true
(see "Animations"). The 11a stand-ins (`.animation(...)` borrowing another attack's clip) are gone. Since 12a the clips
are baked `lead.attack` ticks early, so on screen each impact pose lands on the server's impact tick.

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
| `CelestialBoss` (12a) | A synced scene length (`sceneLength()`, set in `startScene`, saved). `sceneSpeed`: DEATH and TRANSITION clips play at `clamp(clipTicks / sceneTicks, 1, 2)` on "main" (GeckoLib's speed handler), INTRO at 1. `clipLag()` = "main"'s blend + 1, `attackBlend()` (4 for a converted boss, whose clips are baked early; 2 for a 1.x set) and `attackClipLead()` = the attack blend. `sceneTickOf(scene, clipTick)`: the scene tick that shows a clip tick, lag and speed included. `exportTimings(Extras)`: a boss's points and beats for the timings file. The body closes in on the head at `BODY_TURN` (40) degrees a tick while acting instead of snapping. |
| `BossClips`, `BossTimings` (12a) | The clip lengths from the mod's own animation files (server side too); the timings file per boss. `BossAnimations.length` gives the baked length on the client. |
| `client.HeadLookModel` (12a) | The look fades in and out over 5 ticks per entity, and the head's change markers are cleared after it is set: no pop at a scene's or the stagger's start or end, no reset from a stale snapshot. |
| `ArenaEditData` (12b) | A change to the timed layers recomputes the next expiry from every timed layer: one due on the very next tick is no longer skipped (the `ArenaTimedTests` flake). The expiry index is dirtied only by timed-layer changes. |
| `CelestialBoss` (12b) | `telegraphChannel` only for the attack running now (from a later() of an ended attack it fails in development). The scene's start game time is synced with its length; a late joiner's DEATH/TRANSITION clip speed fits the time left (`joinSpeed`, `LATE_JOIN_GRACE`). `sceneSpeed` is kept per scene. `laterUnlessRemoved` (the intro shell's cracks and burst). `ownMinionType()`. |
| `FrostTitan` (12b) | No raw `Scheduler.later`; `DEATH_CRACKS` is an immutable `List`; `deathFx` works its beats out once (`DeathBeats`). |
| `BossArtifacts`, `SpreadingRings`, `BossClips`, `BossTimings`, `animkit.family` (12b) | `zonesAround` along each run's principal axis (linear); a `SpreadingRings` refusal keeps the changed columns (documented); missing clip files logged once, converted bosses' files read at server start; timings extras stored as doubles; both art families in one process. |
| `guide.GuidePageFlow`, `compat.jei.SummonLayout` (12b) | The codex page rules and the JEI page numbers without the client, checked by `GuideTests`. |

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
- **Keep what a test watches on its floor.** Entities that leave the 16x16 floor can land in a chunk that does not tick
  (it depends on the test's place in the grid, which every new test shifts) and freeze there. A loyalty trident stuck in a
  wall keeps its speed and coasts on through the wall when its loyalty frees it (`loyaltyTridentReturnsToThrower` now
  throws gently, with the wall inside the floor).
- **A test that turns the config off puts it back as soon as it no longer needs it**, not only in `@AfterBatch`: left off,
  it broke the next batch.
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

**`SceneTimingTests`** (12a): the synced scene length for every scene kind and mode (full and veterans' intro, cinematic
and plain stage change and death, a minor boss's plain scenes); the speeds; the lags derived from the blends for every
boss; the Frost Titan's ice shards flying on the shatter's tick in the plain 80-tick death. **`TimingsTests`**: every
boss's timings file matches the live values.

**`ArenaTimedTests`:** a timed layer expires; it expires with the boss unloaded; tag and expiry survive a save and reload; layers stack (a wall over snow melts back to the snow, a lower layer ends silently, two timed layers end in turn).

## Animations (Task 11b)

The Frost Titan has the full 2.0 set: `fullAnimationSet()` is true, so `AnimationTests.animationSetsComplete` checks it
strictly (every own clip present, each at least as long as its attack, the whole base set).

| Clip | Ticks | Stage shown in | What it is |
|---|---|---|---|
| `idle`, `idle_p2`, `idle_p3` | 72, 48, 32 (loops) | 1, 2, 3 | calm and heavy, slow breath and a slow look round → tense, knees bent, fists working, weight shifting → crouched forward, wide, claws out, panting and snarling |
| `walk`, `walk_p2`, `walk_p3` | 17, 20, 24 (loops) | 1, 2, 3 | heavy stomp → lower, heavier, a shudder at every step → crouched, its feet reaching farther from the low hips, arms wide and forward (each stage's cycle and stride from its ground speed and size: `rig.stride`; the feet roll on their soles, `Legs.pivoted`) |
| `intro` | 120 | 1 | curled up in its ice shell, straining (0–14), bursts out (15–16), rises into a double-biceps flex (by 40), roars (40–80), fists together, glares (80–106), settles |
| `phase2` | 70 | 2 | jolted, doubles over clutching its core while the crown grows, straightens into a roar at the sky, fists flexed up, sinks into the stage-2 stance |
| `phase3` | 70 | 3 | the back spikes erupt and slam it forward, it rears up chest out (core blazing), drops into a crouched roar, settles into the stage-3 crouch |
| `death` (held) | 140 | 1 | rocked, sinks to its right knee braced on its fist, the armour cracks apart (the bones drift apart with every spasm), collapses, shatters (gone by 112) |
| `stagger` | 50 | any | rocked back a step, slumps to a half-kneel, hand on knee, heaving, pushes back up |
| `phase` | 40 | any | the 1.x clip, kept: the AI's grounding pulse falls back to it (`animationChain`), though this boss has its own anti-air |
| `attack.<id>` | = duration | | one per attack, the impact on the windup tick (table above) |

**Files:**
- `tools/art/titans/frost_titan_anims.py`: every clip, the base postures (`POSE`), the bone groups of the clipping check
  (`CHECK`), the key ticks of each sheet (`SHEETS`). `frost_titan.py` keeps the model and shaders byte-identical and
  only imports `clips()` from it.
- `tools/art/animkit/` (12a, shared by titans/, bosses/ and every lane): see "Animation framework (Task 12a)".
- `tools/art/timings/frost_titan.json`: the timings (above).
- `validate.py`: the Frost Titan's loops have their lengths there; the attack and scene clips' lengths and the stage
  poses come from the timings file (`animkit.contract`); scene clips must not loop.

### How a clip is authored

- **Keys in server ticks.** `K((tick, value[, ease]), ...)` and `T(...)` (a Track over ticks) write keys straight from
  the timings: `(18, pose, "in3")` is the slam's impact. `attack_clip("slam", 18, 4, 16)` makes the clip: it asserts
  those windows against the timings file (a timing changed in Java fails the build until the clip is retimed by eye),
  makes it exactly as long as the attack and sets its retime (next point). `beat(clip, name, authored)` does the same for
  a beat inside the attack.
- **Placed earlier by the lead.** GeckoLib holds a new attack clip on its first frame for the "attack" controller's blend
  (4 ticks), so the clip shows `lead.attack` ticks late. The bake (`animkit.clip.Retime`) moves every key from the anchor
  (8 ticks before the impact, `OPENING`) on that much earlier and squeezes the opening before it; the impact is never
  moved off its tick, and the clip keeps its length, holding its last pose at the end. Everything is authored and solved
  in server ticks; only the baked file is in clip ticks.
- **Start and end on the stage's base pose.** The "attack" controller blends in from the idle of the stage the boss is
  in, and "main" blends back after. A stage-1 attack starts and ends at rest; an attack that only runs from stage 2 or 3
  (`stages` in the timings: blizzard, glacier_wall, avalanche from 2; slam_triple, absolute_zero, shatter in 3) starts
  and ends on that stage's base pose (`POSE[1]` / `POSE[2]`, idle_p2's / idle_p3's first frame), so the crouch does not
  pop into the attack. `attack_clip(..., ends=(t_in, t_out))` adds the stage pose to the trunk, arms and (through
  `legs()`) the pelvis, stance and knees, fading out by `t_in` and back in from `t_out`; keep IK solves between them
  (`solve` asserts it). validate.py checks each attack against the lowest stage it runs in.
- **Impact = hardest pose.** The move into the impact eases `in3` or `snap` (fast at the end, a smear in 1–2 ticks), the
  pose overshoots 2 ticks later (`out`), a `tremor(t, a, b, c, d, amp)` shakes it, the body drops (`hip`), the jaw opens.
  Then it holds through ACTIVE, and RECOVERY eases back (`io`).
- **Legs through IK.** `legs().apply(c, hip=, body_rot=, feet=, knee_out=)` owns the body bone and all leg bones: give the
  pelvis offset and turn as functions of t, the feet stay planted and flat (ankle error 0, checked by FK), the knees
  point forward (or out by `knee_out` degrees), the hips follow the pelvis when it turns or tilts. `feet(t)` can move a
  foot (`stance(fx, (rz, lz))`, `feet_track(...)`, `rk.step_arc(k, t0, t1, from, to, lift)` for a step). Don't drop the
  hip further than the legs reach: the solver clamps, the foot would lift.
- **Contacts through reach.** `solve(c, tick, side, target, guess, where="bottom"|"front"|"grip", strict=None)` gives the
  arm and forearm rotation that puts that fist point on `target` (model units, Bedrock: front is -Z, the model's right is
  -X) with every other bone posed as already keyed. Key the body first, then solve. A contact the gameplay depends on
  passes `strict` (units): a miss fails the build. A looser one (a fist on the ground) prints a warning past a unit (out
  of reach: the shoulder moves with the lean). Give a sensible guess: the twist is held hardest (`reg`), a free twist is
  what makes a reached pose look broken.
- **Loops start on their base pose** (`POSE[p]`, deltas that are 0 at t=0), so a stage change's clip can end exactly on
  the new idle's first frame and "main" blends without a jump. Every loop term has a whole number of periods in the
  loop.
- **Secondary motion:** `drag(c, bone, [(src, gain)], lag)` turns a bone against how its sources moved over the last
  `lag` seconds (the beard after the neck and chest, the stage-2 icicle fringe after the arm). It fades out over the last
  4 ticks of a non-looping clip, so the clip still ends on its base pose.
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
  off then (12a: it fades). `animkit.clip.Clip.bake` refuses head x/y keys outside `Clip.HEAD_FREE` (`intro`, `phase2`, `phase3`, `death`,
  `stagger`, `spawn`), so such a key can't be lost silently.
- **Body yaw is never sent to the client.** Vanilla's `BodyRotationControl` keeps a standing mob's body within 75 degrees
  of its head and closes the rest only after the head has been still for 10 ticks, so a scripted turn (`holdFacing`)
  drew the body up to 75 degrees behind the server's facing (the grasp's victim floated beside the hand).
  `CelestialBoss.tickHeadTurn` turns the body toward the head at 40 degrees a tick while attacking, staggered or in a
  scene, on both sides (a snap popped up to 75 degrees as an attack started; 40 still keeps up with the grasp's 9 a tick
  and the look control's 30); in the base state vanilla's head turn and body smoothing stay (test:
  `BossLifecycleTests.bodyTurnsWithTheHeadWhileActing`).
- **A gameplay point on the model reads the clip's number.** `FrostTitan.GRASP_GRIP` (model pixels) is where the clip
  holds the right fist through the hold: Java exports it as the point `grasp_grip`, and `frost_titan_anims.py` solves the
  fist onto it on every tick of the hold (18 to 37), strictly, then measures the finished clip on every tick
  (`grip_check`, at most 0.6 units off). `FrostTitan.modelPoint(px)` turns it into the world with `yBodyRot` and
  `stageSize()`, and the victim's chest (`GRASP_HELD_AT` of its height) is pinned there.
- **Stage bones' scale belongs to `StageBones`** (the grow-in sets it every frame). Animate their parents, or rotate them.
- **Clips show behind the server, by the blends** (a GeckoLib bytecode check): while a controller blends into a new
  clip it holds the clip's first frame, then starts it. An attack clip shows `attackClipLead()` = the attack blend
  (4 ticks) late (the trigger goes out a tick before the attack's tick 0 and arrives a tick later); the art scripts bake
  attack clips that much earlier. Scene and stagger clips show `clipLag()` = "main"'s blend + 1 behind the scene (6 on
  every boss since phase 3 round C; the bosses with free-spinning parts had no blend and 1 before their parts moved to
  the renderer's `spinningBones`); the server times what it does in step with a scene clip
  with `sceneTickOf(scene, clipTick)` (the shell's cracks and burst, the death's effects), never with a number of its own.
- **The veterans' intro is 40 ticks** and cuts the intro clip there: the intro is built so the titan has burst out and
  risen by tick 40, and the shell bursts long before. INTRO always plays at speed 1.
- **Short scenes play the clip faster.** Without cinematic scenes, and for a minor boss, the death is 80 ticks and a
  stage change 30. "main" plays the clip at `clamp(clipTicks / sceneTicks, 1, 2)` (the synced scene length; the clip's
  length from the baked file): the plain death shows the 140-tick clip at 1.75, shatter included (gone by scene tick
  ~68, removed at 80); a plain stage change plays the 70-tick clip at 2 and is cut in its last settle. GeckoLib
  multiplies the time since the clip began, blend included, by the speed, so it must stay constant through the scene:
  the scene state and its length arrive in one packet and the scene's first frame restarts the clip
  (`forceAnimationReset`), so it does.
- **The head look fades.** `HeadLookModel` blends the look out over a scene's or the stagger's first 5 ticks and back in
  after; a clip that owns the head (`HEAD_FREE`) takes over smoothly.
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
3 cap plates round the crouched titan (`Fx.block`, each with its own lifetime), crack them twice on the clip's strains
(`Fx.reshape`, 2-tick jolts) and burst them on `shellBurst()` (the clip's `INTRO_BURST`, both exported as the intro's
beats, each at `sceneTickOf(INTRO, tick)`): out, up, tumbling, then down and shrunk away within `SHELL_FLIGHT` ticks. Pieces on
the side the titan faces fly sideways and a little back, clear of the players and of the title card under the titan.
The titan keeps its pieces (`shell`) and discards them in `remove()`, so a titan discarded mid-intro leaves nothing
standing (`FrostTitanTests.introShellGoesWithTheTitan`); the cracks and the burst are scheduled to run unless the titan
was removed, so one killed mid-intro still bursts out.

### Death effects

`CelestialBoss.deathFx(sl, deathTime)` is the DEATH scene's effects. The default keeps the 1.x smoke (a vanilla explosion
puff every 4 ticks for 60 ticks), which covered the titan exactly where its armour cracks off. `FrostTitan` overrides it,
timed to its clip's beats with `deathTime == sceneTickOf(DEATH, beat)`, so they fire on the tick the clip shows the beat
with cinematic scenes on (clip tick + 6) and off (the faster clip): a puff of snow as the blow lands, at each spasm
(`DEATH_CRACKS`, exported as the death's `cracks`, peaking 2 later) a small crack of packed-ice block particles, ice bits
and snowflakes where that piece comes loose (right shoulder, left shoulder, head, chest, arm: `modelPoint` on the
kneeling pose, just outside the body) with a glass crack, and at the shatter (`DEATH_SHATTER` + 1, `deathShatterTick()`)
ten ice shards (`Fx.fly`) flying outward plus a burst of ice particles (`SceneTimingTests.plainScenesFitTheirClips`
checks they fly in the plain death). Lanes: override `deathFx` with effects in step with your own death clip, through
`sceneTickOf`, small and outside the body; nothing big on the body while it breaks apart.

### Sheet workflow

0. After a timing change in Java: `./gradlew runGameTestServer -PwriteTimings` (the timings files), then retime the
   clips it names (their `attack_clip` / `beat` asserts fail until then).
1. `python frost_titan_anims.py [clip ...]` writes the animation file (no texture painting, a few seconds) and the sheets
   of those clips (all without arguments) to `preview/clips/` (git-ignored): front, 3/4 and side, the stage's parts, at
   the ticks in `SHEETS` (impacts marked; an attack's ticks are server ticks, drawn at the clip tick that plays then,
   labelled `t<clip> ... (s<server>)`).
2. Look at every sheet. For a key pose, `animkit.sheet.views_of(FAMILY, name, clip, [clip ticks], stage, views, scale)`
   renders it large from several sides. Front is -Z: in the side view the titan faces right.
3. `python tools/art/animkit/check.py frost_titan [clip ...] --stage N` for clipping and feet (the groups are `CHECK`).
   Arms into the chest at the shoulder show up when the arms go overhead; lift the arm bones a little (`pos`) there.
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
- `_death_1/2/3_plain`: the same clip ticks with cinematic scenes off (the step turns the config off and back on): the
  80-tick death plays the clip at 1.75, the shatter well before the titan is removed.
- `_blend_start_t<k>`, `_blend_end_t<k>`, `_blend_stagger_t<k>` (12a): the frames where a pop would show, a fresh titan
  each: slam_triple forced from the stage-3 crouch (0 = still idle, then 1, 2, 3, 5 ticks), its end back into idle_p3,
  and the head as a stagger starts with the head turned to the camera (the look fades over 5 ticks).
- Frozen shots take their timing from the titan, never from offsets of their own: an attack frozen on its impact tick
  shows the impact pose (the clips lead by the blend), a scene's clip tick is frozen on `sceneTickOf(scene, t)`, the
  stagger's `clipLag()` after it starts.
- `boss2_anim_attack_long_*` moved to the Sentinel Construct's overload (84 ticks on a 36-tick clip): the Frost Titan has
  no attack longer than its clip any more. Retired in phase 3 round C: no boss has an attack longer than its clip.

## Animation framework (Task 12a)

What the pilot taught, made correct by construction for every boss before the lanes convert theirs.

**One toolkit, `tools/art/animkit/`** (titans/titanlib and bosses/bosslib put tools/art on the path):
- `animkit.clip`: `Clip`, `Track`, the eases, `env`, `shake`, and the bake: the head rule (no head x/y keys outside
  `Clip.HEAD_FREE`: intro, phase2, phase3, death, stagger, spawn), the key reduction (dense samples, a linear tolerance per
  channel) and `Retime`. titanlib and bosslib export these; the bosses' 1.x clips keep their old tick-grid bake
  (`SAMPLE_KEYS = False`), so their files stay as they are. A lane's new clips use `animkit.clip.Clip`.
- `animkit.rig`: `tk`, `Rig(model, gp)` (forward kinematics on the family's geo_preview), `Legs` (leg IK), `step_arc`,
  `reach` (arm IK), `clip_pose`, `world_point`.
- `animkit.check` (limb clipping, feet, lowest point) and `animkit.sheet` (key-frame sheets, close views) take the family
  (`animkit.family.Family.of(gp, stage_preview, lib)`); the check's bone groups, pairs and feet are the model's `CHECK`
  in its anim script. Command lines: `python tools/art/animkit/check.py <boss> ...`, `python tools/art/animkit/sheet.py
  <boss> <clip> "<ticks>"` (the family is found by where the boss's script is).
- `animkit.timings`: the boss's timings file. `animkit.contract`: what validate.py checks for a converted boss (both
  families' validate.py use it once the timings say `fullAnimationSet`): attack clips as long as their attacks, scene
  clips as long as their scenes, attacks starting and ending on the base pose of the lowest stage they run in.

**A lane converting a boss:**
1. Write `<boss>_anims.py` next to its model script, on animkit (the structure of `frost_titan_anims.py`: `TIMINGS`,
   `CHECK`, `POSE`, `legs()` with the stage pose, `solve(..., strict=)` for gameplay contacts). Attack clips and beats
   come from `animkit.attacks.Attacks` (12b fix round: the timing contract lives there, the export refuses an attack clip
   of a converted boss without its Retime); the script supplies only its `stage_base`.
2. Override `exportTimings` for the points and beats your clips and gameplay share, set `fullAnimationSet()`, then
   `./gradlew runGameTestServer -PwriteTimings`.
3. Author attacks in server ticks; the lead is applied in the bake. Chained links that skip their windup
   (`_chain` clips) start on the impact, so their first frames show `lead` ticks late: keep their impact pose held for a
   few ticks.
4. Time scene effects with `sceneTickOf`, override `deathFx` the same way.
5. validate.py (both families) switches to the 2.0 rules on the timings file's `fullAnimationSet`.

**Checked here:** every animation file rebuilt and compared as JSON: the ten non-Frost files are identical to before
12a; only the Frost Titan's changed (the lead, the stage poses, the grip).

## Effects (stage c)

The Frost Titan's moves draw real geometry (Fx 2.0, LANE-GUIDE §3.10) instead of snowflake clouds and block displays;
particles stay as accents (a few flakes off the breath and at a crack; the blue-ice and packed-ice block crumbs it threw at a slam, a crack, the shell's burst and the death were dull squares and are gone, the Fx 2.0 ice shards stand for them; its ambient snowflakes stay). The solid icicles of the volley
and the avalanche stay displays (they are thrown things, timed to their hits). An attack's effects go in `runFx`:
`cutFx` in every `onEnd` stops them when the attack is cut short and lets them run out after a normal end. The frost
shatter can burst (the stage-3 spikes and rings, the glacier walls' crystals, the frost lines) goes in `frostFx`, each
with the line it stands along: `shatterShards` stops them and throws ice shards from along them (the 12 biggest
pieces); walls standing without crystals (after a reload) throw shards from their blocks' runs.

| Move | What it draws |
|---|---|
| `blizzard` | a volume of driven snow over its whole reach (`blizzardSpec`: radius 14, `BLIZZARD_HEIGHT` 18, density 2 (the guide's most), on a wind of 11 blocks a second from a side of its own each cast, gusting), drawn from the windup (it fills in as the zone fills) to 10 ticks past the storm: a whiteout fog inside, a wall of haze seen from outside; a frost sheet (`BLIZZARD_FROST` 9) creeping out under it from the impact; the spikes under creatures are clusters of crystal ice (a short ice wall, 3.2 high) |
| `frost_breath` | a jet of ice crystals (an ice tube, 0.3 at the mouth widening to 0.95 where it reaches the ground 8 blocks out; at 1.5 its rounded end read as a snowball from in front) leaving `BREATH_LEAD` (8) ticks before the impact so its head lands as the hits begin, in a mist of snow driven along the cone (a small blizzard, wind 9 along the aim) and a frost sheet under it |
| `ice_spikes` | clusters of crystal ice racing out along the line: an ice wall (2.2 to 3.2 high) over each pair of segments, rising as its first segment bursts; 34 ticks before stage 3, `SPIKE_LINGER` (120) as frost in stage 3 |
| `slam` | a frost sheet over its circle and ice shards flung out from its middle; the ring of spikes is clusters of crystals round it (`spikeRing`: half as many clusters as there were spikes, at least 5, each a short crystal wall across the ring) |
| `slam_triple` | each wave its frost (the wide ring wave: its shards and crystals, no sheet) and its ring of crystal clusters; the last ring lingers as frost in stage 3 |
| `frozen_grasp` | ice shards springing off the hand as it grabs |
| `icicle_volley` | a frost trail (a thin ice tube with its shards) behind each icicle, let go 2 ticks after the arrival |
| `glacier_wall` | crystal ice on each wall (an ice wall `WALL_CRYSTAL_HEIGHT` 1.8 standing on the wall's top along its line for `WALL_TICKS`): crystals jutting up out of the top and leaning out over it, rising as the top row comes and sinking as it melts; a refused wall's frost line a low ridge of crystals. Drawn from the wall's foot, inside the blocks, the crystals took the blocks' light (none) and showed black: an effect is lit by the light at its base and its middle (`FxRenderer.light`), so its base must be in the open |
| `avalanche` | the falling icicles as before (displays timed to land on the impact); where they land, ice shards smash out along the line (3 bursts), two bursts of snow puff up off it and a frost sheet is left under each burst |
| `absolute_zero` | diamond dust over its whole reach (a slow, thin snow volume, radius 24, density 0.7) and a frost sheet round the titan (`ZERO_FROST` 7) through the ultimate; crystals closing in round each still zone until its check (a frost ring at its edge); a player who stayed is encased in crystal ice (an ice dome round them) |
| `shatter` | every piece of frost bursts into ice shards (`shatterShards`) as its crystals stop and its walls end |
| stage change | its own `stageBurst`: a gust of snow whirled up round it on the wind (a blizzard hollow over its body, so the body stays in view under the title card) and a ring of frost bursting out just outside it; the frozen ground's ring of spikes at its edge is a ring of crystal clusters |
| intro | the shell is a dome of crystal ice (`SHELL_RADIUS` 2.3, `SHELL_HEIGHT` 3.5, bristling with shards; at 1.75 the crouched titan's shoulders stuck out) on a ring of frost that hides its foot (the known gap: the ice dome's base read as a glass band on the grass); shards spring off it at each strain; on the burst it is gone, `SHELL_SHARDS` (34) ice shards fly out to the sides and back (clear of the players and the card) and a puff of snow goes up |
| death | at each crack shards spring off the armour piece; at the shatter `DEATH_SHARDS` (44) shards burst out from where it lay, a puff of snow, its frost left on the ground |

**Hits.** No hit changed: the Frost Titan's hits are its zones (circles, a cone, lines, still zones) and none is a
moving front or a shape that is the hit. The breath's jet is drawn along the cone's axis and its mist fills the cone,
so what is drawn covers the cone that hits.

**Tests** (`FrostFxTests`, 7): the blizzard is a volume over its reach on its wind, from the windup, its frost sheet
from the impact, both stopped when cut; the breath is a jet of ice that leaves before the impact and has landed as the
hits begin, widening, in its mist and frost, all stopped when cut; the glacier walls' crystals reach a late joiner part
run and shatter stops them and bursts the frost into shards, no frost left; the ice spikes are six clusters of crystals
that sink soon before stage 3 and linger as frost in stage 3; absolute zero's dust over its reach, its frost, the
crystals at the still zone and the frozen encased; the death leaves no effect and its shards burst on the shatter's tick;
the stage change's gust is hollow over its body with a frost ring. `FrostTitanTests`: the intro shell is an ice dome that
bursts into shards and goes with the titan. `SceneTimingTests.plainScenesFitTheirClips` now finds the death's shards as
its Fx 2.0 debris (`DEATH_SHARDS`).

**Budget** (`Fx2PaintTests.bossStageThreeMixesHoldAtHigh`, estimates at high; every mix with the three glacier walls'
crystals, 5.0k each, standing): "Frost" (the blizzard 12.4k, its frost sheet 25k, two spikes under players 0.7k each,
the stage-3 spike line's six clusters 1.5k each) about 63k; "Frost absolute zero" (the dust 14.6k, its frost 20.9k, two
players' still rings 3.7k each and both encased 1.4k each, the walls and the spike line) about 70k; "Frost triple slam"
(the first wave's frost 9.5k, twelve crystal clusters, the shards) about 38k. All hold at high (lowering starts over
77k); absolute zero with four players still and all the frost standing comes near it. A frost pool costs as much as its square (radius 14: 37k, 10: 27k; a ring as much as its
disc), so the blizzard's sheet stops at 9, absolute zero's at 7, the wide ring wave draws no sheet, and the rings of
spikes are crystal clusters (about 1k each), not ring pools (21k for the second wave's).

**Fix round (the stage-c review).**
- **The real mixes at four players** (`TitansFxMixTests`: the stage-3 change, then glacier walls, the stage-3 spike line,
  absolute zero on all four, blizzard, triple slam, breath, avalanche, shatter; high, medium and low, each within that
  quality's budget): worst 68.4k high (absolute zero with the walls and the spike line standing; 49.2k medium, 14.4k low),
  the blizzard 62.2k, the glacier walls 61.2k, the stage change 46.3k; at most 32 effects of the clients' 64. What brought
  absolute zero down (it was about 80k, 95k at the checks' overlap): the still zones' rings are three crystal clusters
  each (short crystal walls, about 0.7k) living exactly until their check (no overlap with the next), and its frost
  round the titan is 5 (was 7). `frostFx` is pruned of ended pieces as one is added (a long fight's frost list stays
  short; `frostPieces()`).
- **Looks**: the blizzard is 18 high (it towers over the titan from outside: from 36 out at 12 it was a compact puff);
  the breath's snowflakes (they landed in the target's face) are gone; the stage changes leave a ring of frost round it
  and the crystals at the frozen ground's edge standing 40 ticks past the scene, so players see them once the card goes.
- **Ambient accents**: vanilla's snowflakes are gone; every 24 ticks outside scenes (not for a titan without AI) a few
  ice shards break off its crown and fall round its feet (`crownAccent`); its death blow's snowflake puff is shards
  springing off its chest. The crown is the head's top (`CROWN` 0, 66, -11 in model pixels: the head bone runs 48 to 70
  of a 76-pixel model); it was 46, its chest, which `shardsFallOffItsCrown` caught (shards start over 0.8 of its height
  and land on the ground; none once it has no AI). The showcase's `boss2_frost_titan_fx_accent(_2)` freeze 8 ticks into
  its next accent.
- **`attackEndedEarly()`**: copied verbatim from the Stars lane and used by `cutFx`.

**Known limits.**
- Volumes thin out over warning zones (the framework's readability rule): inside the blizzard's own zone its snow
  is thinner within 3 blocks of the ground than above.
- The grasp's victim is not encased (a dome would not follow the hand).
- The volley's and the avalanche's icicles stay block displays (thrown things timed to their hits).

**Effects polish pass.** The crown accent was easy to miss: five shards of 0.3 (were three of 0.2), tossed up over the
crown first (height 1.2, so they show against the sky, not against its own ice), spread 2.6, 26 ticks
(`boss2_frost_titan_fx_accent`, `_accent_2`). `FrostTitan.accent` tells them apart by count and size as before. Second
round (look B4): they are pale cyan-white ice in their own light with a soft glow (`ACCENT_ICE`, a tinted ice shard:
`DebrisPainter`), no longer dark grey slabs against the sky.
