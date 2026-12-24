# Bosses 2.0, phase 3: integration

The three phase-2 lanes were merged into `feature/bosses-2` on 2026-11-29. This file records how the merge went and
holds the one phase-3 TODO list. It replaces the three lanes' "Open for phase 3" sections
(`LANE-NOTES-titans.md`, `LANE-NOTES-stars.md` under "Sun Herald", `LANE-NOTES-empire.md`) and section 9 of
`LANE-GUIDE.md` as the place to track what is left. The lane notes stay as the record of each lane's decisions.

## How the merge went

| Step | Commit | Conflicts and how they were resolved |
|---|---|---|
| Titans (`feature/bosses-2-titans`, 0e69414) | 86b3b70 (`--no-ff`) | none (it would have fast-forwarded); 482 GameTests pass |
| Stars (`feature/bosses-2-stars`, b1cd221) | ea556c4 | `client/Showcase.java`: both lanes only inserted (diffed with `--patience`, each side is 0 deletions), so every side was kept in full and `build()` calls each lane's tour; `datagen/EntityLootGen.java`: every minion's loot line kept; lang `en_us`/`de_de`: one side taken, then regenerated with `runData`. 661 GameTests pass |
| Empire (`feature/bosses-2-empire`, f91779f) | e3d8ce0 | the same three as above, plus `tools/art/bosses/validate.py` (below). `build()` now calls all nine bosses' tours, Frost to Sovereign |
| Fix | 9cda3c2 | `NebulaLeviathanTests.rimBreaksWithinThePlainStageChange` failed once after the merge (54 boss ticks in its 200 test ticks; see below). Timeout 200 to 500 |

Checked after the merge:
- `CelestialBoss.staggerNow` came identically from Titans and Empire: one copy. No other helper was added by two lanes:
  the only shared framework class two lanes touched is `CelestialBoss` (Titans: `SpinningBone`, `spinningBones`,
  `spinSpeed`; Empire: `arenaZone`, `dieWithParent`), and `bosslib.export_anims` changed identically in Stars and
  Empire. EdgeGuard is gone from both Stars bosses (replaced by the base's `BossKnockback`); what is left of the name
  are the batch hooks `afterEdgeGuard` of their tests, which are real batches. `ZoneGround`'s flat drawing of a zone
  with no ground under it (Stars, render only) is now the base's, as the Stars lane asked.
- `./gradlew runData` writes nothing new: the generated files are committed and current.
- `bosses/validate.py`: 6 bosses, 5 minions, 0 errors, 0 warnings. `titans/validate.py`: 4 titans, 4 minions, 0 errors.
- `python -m unittest animkit.test_attacks animkit.test_euler` (from `tools/art`): 24 tests OK.
- Every art script rebuilt (`titans/build_all.py --no-preview`; each bosses-family boss and minion script, then
  `gen_stages.py`): every animation, geo and texture file byte-identical, `git status` clean.
- Euler scan of every animation file: animkit's own rule (`euler.long_way`, with the lerp path and the 1 ms step rule)
  finds only the minion death tumbles (Crystal Warden, Frost Shardling, Riftling). The coarser scratch scan
  (`euler_wrap2.py`) also lists the 360-degree step pairs (Sentinel, Colossus, Shield Drone) and five Sun Herald staff
  pairs: `settle` seams 0.2-0.4 ms apart and two lock passes (y near 90) whose real turn is 20-27 degrees; none is a bug.
- GameTests: 803, all passing three times in a row after the fix below (the lanes' 482 + 499 + 462 with the base's 320
  counted once: 1443 - 2 x 320).
- The showcase's animation check (`runClient -Pshowcase -PshowcaseOnly="anim_check.*"`): `[AnimCheck] PASS: 6790 frames
  watched`.

**The late-ticking boss.** The GameTest server ticks as fast as it can (a 200-tick test takes well under a second),
while the entity sections of a far, freshly loaded spot of the grid load asynchronously in wall-clock time. A boss can
therefore start ticking a hundred and more test ticks after its test began. A test timed by the test's ticks then sees
a boss that "did nothing". Time such tests by the boss's own `tickCount` and leave the timeout room for a late start
(`rimBreaksWithinThePlainStageChange` does both now). `FailedTestCleanup` did its job in that run: the one failure left
no echo in the batches after it.

*Phase 3, step A (the audit).* `-Dcelestialascent.test.lateBoss=N` (`CelestialBoss.LATE_START`, e.g. through
`JAVA_TOOL_OPTIONS`) makes every boss start ticking N ticks after it was added. With N = 5, 64 tests failed: intros,
stage changes, staggers, combos, channels, the ward, minions on stage changes, the reload tests' first part. They now
schedule through `test/BossClock` (`clock.at(n, r)`: test tick n plus the boss's measured lag, the same tick when there
is none), with 60 ticks more timeout, and so do the Leviathan, Seraph and Storm `arenaChangesOffFallsBack` (seen
flaking) and every Leviathan island test (`rimBreaksAwayAndIsRestored` failed with "stage 3 has begun: 0" in this
step). With N = 5 five reload tests still fail, only because the simulation makes a reloaded boss late again, which a
boss added to a loaded chunk never is. With N = 40, 82 of the first 139 still fail: tests that force attacks or check
deaths and ultimates on fixed test ticks (`*Ultimate`, `death*`, `channelGoes*`, `persistingAttackEnds*`,
`rangedCheese*`, `stageChanges*`, the reload tests). They are left: a lag that long has not been seen outside the island
tests, and each is a mechanical change to `BossClock` when one flakes. `FailedTestCleanupTests.aFailedTestCleansUpAfterItself`
failed twice in a row (its nested test had not started at tick 6: a GameTest starts only once its chunks tick entities)
and now waits for its nested tests.

## The Fx 2.0 merge

`feature/bosses-2-fx` at d516982 (Fx 2.0 through FX-2b: the renderer, painters and backend in `client/fx`, `core/Fx2*`,
`FxClock`, `FxStore`, `BossFx` and `BossFxPayload` (payload registrar "3"), `CelestialBoss.fx`, the client config
`fx.*`, the `fx_*` textures and `tools/art/fx`, the `FxShowcase` gallery with its `fx_perf` gate, `Fx2Tests` and
`Fx2PaintTests`, LANE-GUIDE §3.10) was merged into the base as 91071ca, on top of the step B review (ff807b0). The
branch forked at 4167de6, before the phase-2 lanes; only five files had changed on both sides.

| File | How it went |
|---|---|
| `boss/WarningZone.java` | conflict, the known one: the base's moving zones (388ce16: `DATA_MOVING`, the synced server tick `DATA_BORN`, `takesOverFrom`, `handedOver`) against fx's monotonic client age (21492f6: `age()` on the client reads `FxClock.CLIENT`). Both kept; fx's client field `born` is `clientBorn` now, so it no longer shadows the base's `born()`, the server game time that only a moving zone's handover compares. The clock decides a zone's age and fill on the client, the server ticks decide which step of a sweep is drawn: they never mix |
| `client/Showcase.java` | conflict: every boss tour and `motionShots()` kept, then `FxShowcase.build()` |
| `client/WarningZoneRenderer.java` | merged by itself: the base's handover return and fx's takeover split (base and fill in the entity pass, rim and front after the sheets, `renderOnTop`). Changed in the merge: `FxRenderer.takesOver` is asked only after the linger and handover returns, so a step of a sweep that was handed over never waits in the top pass |
| `boss/CelestialBoss.java` | merged by itself: `fx(...)`, `fxStartedAgo`, `clearFx`, `runningFx`, `fxSent`, the prune every 20 ticks, the clear on death and removal, the late joiner's resend |
| `docs/bosses2/LANE-GUIDE.md` | merged by itself, both sections kept. Where they now meet, §3.10 says: which damage an effect's hit deals is the phase-3 hazard/blow rule (a wave sent at the target or an aimed beam is a blow, `strike`; a pool, a rain or anything from the sky a hazard, `strikeHazard`); a moving zone's handover compares server ticks, not the fx clock; a moving zone takes part in the takeover while it is drawn and not once handed over |

Not conflicting, though expected to: `core/Net.java` (the registrar "3" and `BossFxPayload`) and the client config in
`CelestialAscent.java` changed on the fx side only; the access transformer only on the base (fx added no entry); fx
added no lang or datagen, and `./gradlew runData` writes nothing after the merge.

Checked after the merge:
- GameTests: 912, all passing three times in a row (the base's 847 after the step B review plus fx's 65:
  `Fx2Tests` 42, `Fx2PaintTests` 23).
- `titans/validate.py`: 0 errors, 0 warnings; `bosses/validate.py`: 6 bosses, 5 minions, 44 files, 0 errors, 0 warnings;
  `python -m unittest animkit.test_attacks animkit.test_euler animkit.test_rig` (from `tools/art`): 28 tests OK.
- `tools/art/fx/gen_fx_textures.py` with the pinned numpy 2.5.4 and Pillow 13.0.0 (Python 3.14.7), written to a scratch
  folder: all 25 `fx_*.png` byte-identical to the committed ones.
- Showcase (`run/devworld` copied to `run/saves/devworld` before each run; every shot looked at):
  - `-PshowcaseOnly="fx_gallery.*"`: 153 shots, every shape and material as on the fx branch; the zones under effects
    still draw their lines on top (`fx_gallery_zone_on_lava`, `_zone_under_light`, `_depth_zone_behind_lava`), the line
    zone's fill front still rides on the wave's foot (`fx_gallery_wave_zone_t8/t16/t24`), the flooded zone keeps all of
    itself in the entity pass (`fx_gallery_zone_flooded`). The `fx_perf` gate: `[FxPerf] PASS at HIGH: fx renderer CPU
    p99 1.437 ms (gate 2.0), GPU p99 0.241 ms (gate 2.0), whole frame p99 3.061 ms over the empty view's 1.150 (gate
    +4.0); the Tide stage-3 mix stayed at high (CPU p99 2.287 ms)`. Low 1.171 / medium 1.202 / ultra 5.703 ms CPU p99.
  - `-PshowcaseOnly="anim_check.*"`: `[AnimCheck] PASS: 6782 frames watched` (43 shots).
  - `-PshowcaseOnly="boss2_frost_titan.*"` (the boss tour sanity): 177 shots; every zone (slam and triple slam circles,
    the frost breath's cone, the ice spikes' and avalanche's lines with their fill fronts, the blizzard, the grasp, the
    glacier walls' and shatter's zones) fills and pulses as before on the fx clock, the title cards and stage changes
    unchanged. No boss uses `fx(...)` yet, so no takeover shows in a tour.

The Effects TODO below stays open: the renderer is in the base now, the per-boss effects pass (each boss's particles and
block displays to real effects, through `fx(...)`) comes next.

## The stage-c effects merge

The four reviewed stage-c effect lanes were merged into the base on top of the flake fixes (b221908), one `--no-ff`
merge each, in this order: T2 Storm + Magma (`feature/bosses-2-fx` 0a1a300, ca4ac30), T1 Frost + Tide
(`feature/bosses-2-titans` 33f506d, c545f6f), Stars Seraph + Leviathan + Herald (`feature/bosses-2-stars` ed9a68a,
03c067d), Empire Sentinel + Colossus + Void (`feature/bosses-2-empire` fc1fdbb, 7489f3e). The suite ran after each
merge (931, 955, 990, 1028 tests, all passing).

| Where | How it went |
|---|---|
| `core/Fx2.java` flags | the union on the coordinator's allocation: `SPREAD` 7, `QUALITY_BITS` 8-10 (public), `CLOSING` 11, `TURBULENT` 12, `SHALLOW` 13, `RIM` 15; 14, 16 and 17-18 reserved. `Fx2.FLAGS` lists every flag, `KNOWN_FLAGS` is their OR and the quality; `Fx2Tests.flagBitsAreDistinct` checks the bits, finds every flag constant by reflection and pins each on its bit. Materials: only `CLOUD` (id 6) was appended |
| Daylight | two mechanisms (T2's static `BoltPainter.daylight`, the Stars' `FxPainters.daylight`) made one: see LANE-GUIDE §3.10, Daylight. One curve, worked out once a frame (`FxPainters.skyDaylight`), 0 in a dimension without sky light (the End reads noon under its black sky), scaled by the camera's sky light and a dark fog's gloom; the bolt rim tinted from each bolt's colour |
| `SheetPainter` | the `Mat` reset takes every lane's per-material flag (`rimMode`, `nearFade`, `cloud`, `cloudFunnel`); Empire's upright discs (`uprightDisc`) apply to any short flat funnel, the Nebula Leviathan's intro rift included |
| `DebrisPainter` | the Stars' tinted feathers and T2's tinted rock, one `tint` |
| `Fx2PaintTests`, `Fx2Tests` | T1's Tide/Frost and T2's Storm/Magma hand-written mixes, the Stars' and Empire's moved to their real-mix tests; T1's jet and the Stars' `SPREAD` goldens both kept |
| `BoltPainter`, `FxRenderer` | Empire's re-aimed arcs and drawn ends beside the one daylight: the Sentinel's and the Void's violet arcs get a violet rim |
| `Net` | registrar "4" (Empire's AIM op), higher than every earlier one |
| `CelestialBoss` | one `attackEndedEarly()`, one protected `stageBurst` (every lane made the same change); `FailedTestCleanupTests` has one `farFromEveryTest` |
| LANE-GUIDE §3.10 | every lane's additions kept; one "hit with `handle.spec()`" rule, one Daylight bullet, one budget table (every boss at four players), the flag table bit by bit |

Shared follow-ups done after the merge:
- `CelestialBoss.attackFx(spec)` / `attackFx(handle)` / `stopAttackFx()` / `attackFx()`: the running attack's effects,
  kept on its run and stopped after onEnd when it ends early. Every lane's copy moved onto it (the Stars' `runFx`, T2's
  `attackFx`, T1's `runFx`/`cutFx`, Empire's `EmpireFx.Run`); every lane's start/stop test passes unchanged, and
  `Bosses2Tests.attackFxStopsOnlyWithAnEarlyEnd` pins the helper.
- The Storm's real-mix test plays four players (the lightning call, the chain lightning, the tempest and the eye, a sky
  strike on each player): 61.5k / 38.9k / 25.1k.
- The `fx_perf` gate's Tide scene is the Tide Titan's own stage 3 (its sea storm of radius 32, the risen tide's surface,
  its pre-rolled tsunami with the lip curtain).
- New gallery shots: `fx_gallery_daylight_*` (day, night, a roof, the storm's rain inside and out, the End),
  `fx_gallery_whirlpool_shallow`, `fx_gallery_reaim_t4/_t14`.

Checked: the suite 1029 of 1029 three times after the follow-ups; `titans/validate.py` and `bosses/validate.py` 0 errors;
one showcase run (`anim_check.*|boss2_.*_fx.*|fx_gallery.*`, about 1000 shots): every boss's fx tour matches the lanes'
own shots (the Sentinel's violet laser by day now has its violet band, the violet arcs a violet rim), the gallery renders
(CLOUD, TURBULENT, RIM, SHALLOW, the re-aims, the daylight set), `[AnimCheck] PASS: 24515 frames` at its checkpoint;
the `fx_perf` gate at HIGH passed its CPU (p99 1.47 ms), GPU (0.25 ms) and frame (+1.83 ms) clauses and failed only on
the new Tide scene (two tsunamis overlapping over a standing surface), fixed in 2fe5f48 and 5aadcd3 (the surface stopped
as the tsunami begins, as `settleTide` does) with an AnimCheck false alarm after the End trip. The re-run
(`anim_check.*|fx_gallery_(setup|daylight.*|anim_check_result|perf.*)`): `[AnimCheck] PASS: 28810 frames watched` (no
FAIL), `[FxPerf] PASS at HIGH: fx renderer CPU p99 1.851 ms (gate 2.0), GPU p99 0.356 ms (gate 2.0), whole frame p99
3.983 ms over the empty view's 1.245 (gate +4.0); the Tide stage-3 mix stayed at high (CPU p99 1.284 ms)`; CPU p99 low
1.143, medium 1.318, ultra 6.435 ms. The Nebula Leviathan's intro rift looks as on the Stars lane.

## The unified minion contract (`tools/art/bosses/validate.py`)

The Stars and the Empire lane had each ported the titans' minion check into the bosses family with its own schema
(Stars: `{move, anims: {name: seconds}}`, `check_minion`; Empire: `{anims: {name: (seconds, mode)}}`,
`check_minion_anims` and a `cubes` parameter for `check_geo`). There is one now:

```python
MINIONS = {
    "riftling": {"hitbox": (0.7, 1.0), "move": "walk", "cubes": (12, 70),
                 "anims": {"idle": (2.4, "loop"), "walk": (0.8, "loop"), "attack": (0.9, "once"),
                           "spawn": (1.0, "once"), "death": (1.0, "hold")}},
    ...
}
```

- `move`: the move loop, as the minion's Java class's `moveAnimation()` returns it (`walk` or `fly`).
- `cubes`: the model's cube range.
- `anims`: exactly the five clips of `BossMinion.animationNames()`, each `(seconds, mode)`, the mode `loop` (idle and
  the move loop), `once` (attack, spawn) or `hold` (death, `hold_on_last_frame`).

`check_minion` checks, in this order:
1. The entry (`check_minion_spec`): the five clips and their modes; the move loop against the class's
   `moveAnimation()`; `attack` against its `attackDuration()` (18 ticks unless overridden), `spawn` against
   `BossMinion.SPAWN_TICKS`, `death` against vanilla's 20 ticks before removal.
2. The four files.
3. The geo through the bosses' `check_geo` with the minion's cube range: the format, the identifier, a sound bone tree
   under root, root/body/head, no head rest rotation x/y, box and face UVs inside the atlas.
4. The textures: 2x the declared size, the glowmask on the texture.
5. The clips (`check_minion_anims`): each clip's length and loop mode; keys numeric and inside their clip, on bones
   that exist; head x/y keys only in `spawn` and `death`; loop seams (a warning); any clip outside the contract (a
   warning: it is never played).

It covers every minion of the family: Crystal Warden, Starling and Ember Acolyte (Stars), Shield Drone and Riftling
(Empire). The titans' four minions stay in `titans/validate.py`, which has its own contract in its titans' style.

## Phase-3 TODO

Merged from the three lanes' lists and the lane guide's section 9, with duplicates removed. Each item names its source:
T Titans, S Stars, E Empire, G the lane guide.

### Framework

- [x] **Hazard damage vs shields** (T, S). Done in 3b69494 (`boss_hazard`, `strikeHazard`) and cb646c1 (every boss; the
  table is "Hazards and blows" below). Every hit is `mobAttack`/`strike`, so a raised shield blocks it:
  - the Magma burn clock, streams and pools;
  - the Storm's strikes and the Tide's currents;
  - the Herald's supernova, from anywhere in the open;
  - the Herald's eclipse pillars and rain globs, which fall from above, blocked by a shield raised toward the herald.

  Their knockback also comes from the boss's position. Decide on a damage type of their own (`bypasses_shield`, and
  `no_knockback` for falling ones, as the sun fire's type) or a framework option on `strike`.
- [x] **`passiveTick` during a stagger** (G, T): auras and ambient hazards keep running (Magma heat and burn clock, Storm
  strikes). Decide whether a stagger pauses them. Done in cfe1db5: the boss's own auras and ambient attacks moved to
  `auraTick`, never called while staggered (the Magma heat, the Storm's strikes from the sky, the Void darkness, the
  Herald's kindling); what it placed stays in `passiveTick` and runs on (streams, pools, the burn clock, rods, the
  throne, sun fire, pylons, rifts, choir crystals).
- [x] **The stage-change explosion hides the boss** (S, E): `CelestialBoss` starts every TRANSITION with two
  `EXPLOSION_EMITTER`s at the boss's middle, which cover it for about 12 ticks under the title card (rule 4.6). Shrink or
  replace it, here or in the Fx 2.0 pass. Done in 1ecb40a: `stageBurst`, ground dust out along the ground and a ring of
  the stage colour just outside the body, plus the boom (Fx 2.0 replaces it). Re-shot: the Ender Colossus's
  `phase2_t4` and `_t12` and the Frost Titan's `phase2_t10` show the whole body under the card (the Frost frame had
  white arcs over it before).
- [x] **`SafePush.burns()` names `stars.SunFireBlock`** (S): move unsafe landing ground (lava, fire, magma, sun fire) to a
  block tag so `boss/` names no lane's block. Done in 3cfaeb8: `celestialascent:unsafe_landing` (fire and soul fire,
  campfires while lit, lava, magma, sun fire), filled in `BlockTagGen`.
- [x] **One "ground under a player" helper in `ZoneGround`** (S): `groundY(level, x, z, e.getY(), depth)` starts 2 blocks
  above the feet, so a zone lands on a low roof over the player. Move `SunHerald.groundUnder` (from the feet down, a
  door, ladder or open trapdoor is no wall) to `ZoneGround` and use it wherever a boss puts a zone under a player.
  Done in 4cadbfd: `ZoneGround.groundUnder`, `CelestialBoss.groundUnder` / `groundAtFeet`, used by every zone under or
  right by a creature (Frost, Magma, Storm, Tide, Sentinel mortars, Seraph and Leviathan `aimGround`, Void).
- [ ] **Spinning bones, blends, stage postures** (T, E): move the Void Sovereign's halo and chest star onto the Titans
  lane's `spinningBones`, then blend "main" 5 ticks (its walk cuts stop jumping) and give its stages postures; the same
  for any other boss with blend 0.
- [x] **`groundingPulseWithoutOwnAntiAir` needs a test boss of its own** (G, T): every ground boss has its own anti-air
  now, so the test falls back to forcing the pulse on a Frost Titan and no longer tests the AI rule choosing it. Done in
  d7c05ad: `test/TestBoss`, a ground boss without anti-air registered nowhere (it borrows the Frost Titan's type).
- [x] **Tests timed by test ticks** (merge): check the boss-heavy tests for timing by the test's ticks where a late
  first boss tick would break them (see "The late-ticking boss"); time them by the boss's `tickCount`. Done in b0cd51a
  and ce562d9, see "The late-ticking boss" for what is left.
- [x] **Watch the flakes seen once**: Storm `arenaChangesOffFallsBack`, `stormDashRuns`; Seraph
  `arenaChangesOffFallsBack` ("the well struck the player standing in it after the stage change"); Magma
  `cataclysmEruptsTwoSets` ("fissure hits: expected 2 but was 1"). Watched in step B: none of the four failed in 15 full
  runs (a first loop of 4 just before ac63bf9 and a second of 11 at cb11e03; 10 of the 11 passed all 839). What did fail
  in those runs: `abyssalStoneAndThePits` and `orphanedGuardLeavesAfterAReload` (first loop; fixed in ac63bf9 and
  cb11e03), `devourCircleStaysOnTheIsland` (second loop, run 4: the leviathan in a chunk forced for the test ticked late
  past its timeout; it was on its clock already, the timeouts of it and `tidePullStopsAtTheEdge` got room, 14c7f6e). Two
  more in the closing runs, both tests reaching into each other (5f5860b): `dashGoesPastItsTarget` (a static field of a
  test beside it, whose circles go under every player within 24, gave its player a damage cooldown) and
  `abyssalStoneHoldsInALiveArena` (its point beyond the arena's reach lay in another test's arena); the static field
  tests and the stone test run in batches of their own now. And once, in the closing runs, the Leviathan's
  `arenaChangesOffFallsBack` ("the rim became rifts": none four boss ticks after its health went below stage 3; on its
  clock already, cause not found): its message now tells the phase, scene, health, ticks, lag, rim columns, home and
  position (f3b2f7a). With `-Dcelestialascent.test.lateBoss=5` only the five known reload tests fail
  (`guardsOutliveAnUnloadAndStayLinked`, `lateRodWarningAfterAReloadSkipsTheCycle`, `transitionSurvivesReload`,
  `nextKindleSurvivesAReload`, `ringsDueAfterALoadComeOneAtATime`). After step B the suite (843) passed three times in a
  row.
- [x] **Blink teleports slide on the client** (coordinator): vanilla lerps a teleported mob over 3 client ticks. Done in
  36a390c: `CelestialBoss.lerpTo` snaps a move of more than `SNAP_DISTANCE` (4) blocks, old positions too. The Void
  tour's `shadow_step_m5` (a tick after the step) shows it at its spot behind the target, its puff left behind.
  Step B (166b145): the distance rule snapped fast real moves too (a boss sends its position every 3 ticks, so the
  Storm dash came in 9-block steps and drew as hops). Now only an announced blink snaps: every boss teleport calls
  `announceBlink(to)` (`CelestialBoss.teleportTo` does), which broadcasts `BLINK_EVENT`; the client snaps the next move
  that event flags (`snapsOnLerp`) and glides everything else as vanilla does. The showcase's `boss2_motion_*` steps
  log the client's moves tick by tick (`[MotionCheck]`). Step B review (ae08477): a teleport to where the boss stands
  announces nothing (`blinkMoves`; its flag waited for a move that never came and snapped the next real one), and the
  client's flag logic is the static `blinkLerp`, tested step by step (`blinkFlagIsUsedUpKeptOrDropped`).
- [x] **The Magma Titan's `strike` override** (coordinator) left a refused hit's victim with no damage cooldown. Done in
  d0f002f: the cooldown and the burn's mark are put back (kept as the titan's own override).
- [x] **The void-mode Collapse** (coordinator; Void Sovereign N1): one raised block called the cave-in off over the whole
  circle. Done in e78273a: the collapse circles and `ThroneY` take the most common ground (ties to the higher).
- [x] **A leftover Sentinel Construct** (coordinator) 2 blocks off an old floor after a passing test. Traced in f5f17c4:
  no mob of ours stays loaded at the end of a run, but a boss carried out of its test's loaded ground (a teleport, a
  blink, a throw) into a chunk that is not loaded is unloaded and saved with it at once, past its test's discard and
  succeed()'s sweep (homeTeleportWaitsForTheAttack every run; lowHovererMeetsTheFireGeyser,
  shadowStepComesOutBehindItsTarget, bulletsLandAtMostOneEveryGap in one run), and comes back when a later test or run
  loads that chunk. `FailedTestCleanup.dropLeftovers` drops a mob of ours that loads from disk outside every running
  test's ground; homeTeleportWaitsForTheAttack holds its home chunk loaded.
- [x] **Frozen showcase frames show one tick on** (coordinator): documented in LANE-GUIDE §7 (b780508), not changed (the
  `/tick step` counts are spread over every tour).
- [ ] **B3's final boss joins the tiers** (LANE-GUIDE §3.13, rule 21): stage-gated attacks and its heals and shields
  `cooldownNeverShortened()`, `scaledCap`, `hazardTicks`, its helpers in `OneShotCap.bossPath`, its summoning block a
  `SummoningBlock` with a `Holder`, its `BossReference` row and its id in `BOSSES` (the tier bench then covers it).
- Dropped: `findReady(predicate, target)` (G). No lane wrote that loop.

**Step B: the review fixes of step A** (all done):
- [x] **The blink signal** (above, 166b145).
- [x] **`FailedTestCleanup` and tests that hold ground** (79e5677): `holdGround(GameTestHelper, AABB)` holds an area far
  from a test's floor as its ground while it runs (released as it is done): the island tests (`forceAround` of the
  Leviathan and the Herald), the Colossus's forced chunks (`tickArea`), the home teleport's home chunk; the Ruins 2.0
  tests far away use it next. A mob of this mod loaded from disk whose UUID did not join fresh this server session (an
  earlier run's) is dropped wherever it loads, inside a new test's bounds too. The cheap checks come first.
- [x] **Hazards and blows** (de56fc0): the Storm's `sky_bolt` is a hazard, the Tide's undertow crash a blow (the table
  below), its throw through `SafePush.of`.
- [x] **The Leviathan's burrow burst** (3a2dbc9) throws its victims out of its circle (`BURROW_THROW`, away from the
  middle), no longer straight up onto the Leviathan.
- [x] **The Herald's kindling** (5baf8ce) waits through a stagger as long as it lasted (no catch-up on the first tick).
- [x] **`TestBoss` is never saved; `LATE_START` only in development** (6e4c779). Its doc corrected in the step B
  review (5022d78): never saved also means never unloaded (vanilla stores and unloads only saved entities), so an
  unload keeps it in memory in its section.

**Step B review: the coordinator's review of step B** (all done; the suite, 847, passed after it):
- [x] **The orphaned-tide watch never started on a real chunk unload** (cadd19b). Vanilla's chunk unload ends a
  titan's tracking first (the chunk goes out of reach, `stopTracking`: `onRemovedFromLevel` with no removal reason yet)
  and marks it `UNLOADED_TO_CHUNK` only as it stores it, when that removal ends no tracking; the hand-off waited for
  that reason and only the tests, which set it on a tracked titan, ever saw it. It now hands off as the tracking ends
  without a removal; a titan whose chunk comes back into reach before it unloads (no `onAddedToLevel` then) looks its
  tide up again on its next tick, so no watch is left on its old water. Tested with the real paths: a far held chunk let
  go (`tideOrphanedByARealChunkUnload`) and the entity manager out of reach and back in one tick
  (`tideComesBackWithItsTitanBeforeTheUnload`); both failed without the fix. LANE-GUIDE §6 says why a test's
  `setRemoved(UNLOADED_TO_CHUNK)` does not show what the hooks see.
- [x] **`TestBoss`'s doc** (5022d78, above).
- [x] **The blink flag** (ae08477, above). `isEnemy` has its javadoc back.
- [x] **The Void stone's spare** (0b402e8) holds through short gaps without an enemy player target (`ARENA_GRACE`, 100
  ticks); its set's doc no longer says "ticked lately".
- [x] **`takeBackWater`'s rare case** documented (5022d78): a slab a player waterlogged with their own water where the
  boss's water was is dried too.
- [x] **`StormWeather` with the weather cycle turned off mid-fight** (338d245): the end puts the weather back whatever
  the storm's age while it thunders (`weatherComesBackWithTheCycleTurnedOff`).
- [ ] **B3's final boss joins the Trial** (LANE-GUIDE §3.14, rule 22): its `BossReference` row puts it in the Great
  Rush; an arena test `b2b_arena_<boss>` in `TrialArenaMechanicsTests`; coin loot in its `BossDrops` entry; its own
  death-time drops and records check `inRush()`; its summoning site records the ritual's stake if it pays before a
  delayed spawn.

### Hazards and blows

The coordinator's rule (phase 3): area and environmental hazards pass shields and knock nobody back
(`CelestialBoss.strikeHazard`, damage type `celestialascent:boss_hazard`: `#bypasses_shield`, `#no_knockback`, scaled
like `mob_attack`, credited to the boss, death message "%1$s was caught in the onslaught of %2$s"); directed blows stay
`strike` (`mob_attack`: a shield raised toward the boss blocks them, and they knock back away from the boss). What each
boss's hits are now:

- **hazard**: burns, streams, pools, fire patches, damage over time; what falls from above or rises from below; an
  expanding nova or ring aimed at no one;
- **blow**: melee, charges, thrown or shot projectiles, beams and bolts aimed at a player, a blast round the boss, a wave
  it sends at its target along a line.

A push a hazard gives on purpose (a geyser's lift, a meteor's throw out of its circle) stays the move's own. Minions'
hits stay blows. Tests: `Bosses2Tests.hazardPassesAShieldWithoutKnockback` (the framework: a hazard passes the shield
with no knockback, a blow is still blocked and knocks back), `HazardTests` (one hazard each of the Magma, Storm and
Tide Titans, the Sun Herald, the Astral Seraph and the Void Sovereign, forced on a shielded player; the Storm's sky bolt
on a shielded flier, `stormSkyBoltPassesAShield`; the Tide's undertow crash blocked as a blow, `tideUndertowCrashIsABlow`).

| Boss | Hazards | Blows |
|---|---|---|
| Frost Titan | blizzard's stings and its spikes under creatures; avalanche (falls); absolute_zero's freeze; shatter (the frost bursts); the frost line (fallback) | frost_breath (a cone aimed); frozen_grasp; slam, slam_triple; ice_spikes (a wave run from it at the target); icicle_volley |
| Tide Titan | whirlpool's eye (the current stings); bubble_prison's sting; the tide field (fallback) | trident_throw, trident_volley (projectiles); tidal_wave and tsunami (waves it sends at the target); riptide_lunge; water_jet (aimed); undertow's crash (a blast round it; phase 3 step B) |
| Storm Titan | lightning_call (bolts from the sky on circles); static_field; tempest's ring; eye_of_storm's wall (closing in from outside); the sky's strikes; the rods and storm points; sky_bolt (lightning from the sky on the flier; phase 3 step B) | wind_gust; thunder_clap; thunder_spear (thrown, bursts where it lands); chain_lightning (a bolt aimed at a target, leaping on); storm_dash |
| Magma Titan | the burn clock (streams, pools, crack hazards, the heat); meteor (falls); fire_geyser and lava_geysers (from below); cataclysm's fissures (erupt from below); molten_rain's globs | eruption (a blast round it); flame_breath (a cone aimed); magma_fist's punch and the crack line it runs on |
| Sentinel Construct | mortar_salvo's shells (lobbed, fall on circles); the pylons' zaps | laser, sweep_laser, tracking_laser, overload (beams from it); stomp; charge |
| Ender Colossus | inversion's slam down (gravity); gravity_well's crush | void_slam; ender_beam; rift_blink's blast where it steps out; portal_ambush; sky_inversion (a tether aimed); the shulker bullets (projectiles with their own damage) |
| Void Sovereign | void_meteors (fall); black_hole's core (damage over time); collapse (the ground caves in); the throne's band | void_cleave; abyssal_rend (a wedge aimed); shadow_step; void_snare and void_chains' yank (chains from it); unmaking's blast (round it where it steps out) |
| Astral Seraph | light_lances (fall); radiant_nova (a ring racing out); judgement_beam (from the sky); the choir's burst; the radiant wells (fallback) | wing_gust; dive; halo_disc (thrown); feather_storm (volleys down a cone) |
| Nebula Leviathan | coil's squeezes (from all round, again and again); star_rain (falls); burrow_dive's burst (from below); the rim's rifts (fallback) | void_bite; nebula_breath (aimed); tail_whip; devour's swallow and gravity_tide's crush (its maw) |
| Sun Herald | corona_ring (a ring racing out); eclipse's pillars (from above); supernova (burns everyone in the open); heliacal_rise's rain globs; its sun fire (its own `sun_fire` type, kept: also past shields, no knockback) | solar_flare (a beam aimed); sunburst (a blast round it); dawn_blade; skyward_spears, sunspear_volley (thrown); the heliacal landing |
| First Ascendant (B3a) | starfall (falls); the constellations (lines aimed at no one); imperial_lance's rings (pulsing from the spear standing in the floor); elemental_cascade's circles (erupting from the floor, each with its own element); the pylon beams (from a pylon, not from him, aimed at a player: a shield raised toward him cannot face them) and their afterglow; the magma patch; void_rift's line (the ground caves in); the void holes' edges; the void zones' fall, where the arena refuses a hole (the fall rescue's own `zenith_fall` type: also past shields, armor and effects, no knockback, never the last point) | crown_combo, ascendant_lunge, verdict's slam and its ring (a blast round where he lands), the riposte's counter; elemental_wave (a cone he sends); the storm jump (a bolt leaping on, from his blade or a storm circle); blink_chain's cuts; star_crescent (his slash thrown along a line, out and back); void_grasp's ring slash; his echoes' hits (minions); a shadow repeats its hit's class |

The First Ascendant's tests (B3a, BALANCE.md "B3a" decision 22): `StarsRealmTests.hisHazardsPassAShieldHisBlowsDoNot` (Starfall, a
constellation's line, a cascade circle and a lance ring pass a raised shield with no knockback; the crescent is
blocked), `EnderRealmTests.aShieldTowardHimDoesNotStopTheBeam`, `ElementsRealmTests.aShieldStopsTheRiders` (a blocked
blow carries no blade rider).

### Per boss

- [x] **Tide** (T): `WHIRL_PULL` 0.09 to `SafePush.walkablePull` (the land cap is 0.0733); the drain's edge cases with
  chunks unloaded; a waterlogged slab keeps its water. Done in c7f65ae: the whirl's pull and spin each go through
  walkablePull; the land draw is 0.073, just under the cap (it settles at 0.088 against a walker's 0.098: still strong,
  a walker only just gets out), off land 0.9 of the victim's own push. The undertow keeps its own pull (its design draws
  a walker in); step B, the coordinator's decision (fa4194d): it is "sprint out", not "walk out", in every medium. On
  land it stays as it was (0.09, settling at 0.108 between a walker's 0.098 and a sprinter's 0.127); on ice, in water
  and in the air it was unscaled (in water a tenth of it, which still settled at 0.081 against a sprint-swimmer's
  0.0196) and now goes through `SafePush.sprintablePull`: walkablePull's formula with the victim's own push sprinting
  there (`ownPush(victim, true)`: 1.3 times the walk on the ground, a player's 0.026 in the air, the swim's 0.02 in
  water with the sprint-swimmer's 0.9 friction) and the same 0.9 cap. A sprinter gets away everywhere; on ice and in the
  air the pull settles above a walker's push; in water a swim pushes the same sprinting or not, so a wader gets away too
  (`sprintablePullOnLand`, `sprintablePullStaysSprintableInEveryMedium`, `sprintSwimmerEscapesTheUndertowInTheTide`,
  `undertowCanBeSprintedOutOffLand`; `PULL_IN_WATER` is gone). And 6268ec5: a level's unload lets go of its orphaned
  tides (`levelUnloadLetsGoOfItsOrphanedTides`). And 9ef9110: a titan unloaded with its tide standing hands it to
  `TideWatch` (`ORPHANS`), which drains it through the record when it opens; an early end makes the layers in unloaded
  chunks due at once (`ArenaEditData.expire`); a player's block that took the boss's water in gives it back as the
  record ends (`takeBackWater`), with or without the titan. Corrected in the step B review (cadd19b): the hand-off
  happens as the titan's tracking ends (its chunk out of reach, no removal reason yet), not on `UNLOADED_TO_CHUNK`,
  which a real unload never shows the hook; a titan whose chunk comes back before it unloads takes the tide back on its
  next tick.
- [x] **Storm** (T): the eye pull to `SafePush.walkablePull`; two Storm Titans in one level save each other's storm as
  the weather; a sky strike and a rod strike within 10 ticks: the second is swallowed. Done in 81f9f29 (the eye's pull
  through walkablePull, unchanged on land), 939c193 (`StormWeather`: the weather before the storm is the level's,
  reference-counted by the titans that hold the storm; the last to let go restores it) and 831011f (a sky strike due
  within `STRIKE_GAP` 11 ticks of the rods' strike warns longer and falls after it). Step B review (338d245): with
  `doWeatherCycle` turned off mid-fight the last to let go restores a storm still thundering whatever its age.
- [x] **Magma** (T): the obsidian shell as model parts instead of block displays moved at 20 Hz (with Fx 2.0). Done in
  stage c (7af31f88): eight `shell_*` bones, shown and dropped per the synced shell state (LANE-NOTES-titans).
- [x] **Seraph and Leviathan** (S): the Seraph's lance (`AstralSeraph.java:484`) and the Leviathan's stars
  (`NebulaLeviathan.java:692`) lead by `getDeltaMovement()`, which never holds a player's walking on the server: use
  `getKnownMovement()`, as the Herald's rain does. Done in 438962d (`lanceLead`, `starLead`).
- [x] **Herald** (S): the eclipse misses a player climbing a ladder higher than `Telegraph.REACH_UP` (its circle goes on
  the floor below): a column hit for the pillar, as the anti-air moves have. The supernova does not reach a player more
  than ~40 blocks above its core (accepted unless it plays badly). Done in 501b315: the pillar strikes the column over
  its circle up to `ECLIPSE_HEIGHT` (24); `enemiesInColumn` is one framework method now (it was the Seraph's and the
  Leviathan's own). The supernova stays as accepted.
- [x] **Void Sovereign** (E): the Abyss's own cracking stone sinks under a standing player inside a live arena, outside
  any record (refill by its raw 1200 ticks); only the pits and the holes beside them are spared
  (`AbyssalStoneBlock.pitFloor`). Record or spare the arena's stone. Done in bd73f58 and ac63bf9: spared
  (`AbyssalStoneBlock.sparedByAnArena`, `VoidSovereign.arenaHolds`: within `ArenaEdits.RADIUS` of the home of a
  Sovereign fighting a player, its AI on; an idle one spares nothing, nor do two tests' Sovereigns a grid step apart
  spare each other's floor); a record would race the raw refill. Step B review (0b402e8): "fighting" includes a gap of
  up to `ARENA_GRACE` (100) ticks since its last enemy player target.
- [ ] **Confirm in a real client** (E; test players have no physics): the black hole and the gravity well can be walked
  out of on land, packed ice, water and in the air (a sprint-jump).
- [ ] **Confirm in a real client** (E, B1 Task 31): the solo Unmaking's empty fourth beat reads acceptably. Alone (or
  with every circle taking in the whole group) the fourth blink does not come (no circle, no step), but its clip still
  warps out at about 79 to 80 and strikes the blast pose at 88 where the Sovereign stands.

### Animation

- [x] **Euler for every boss** (S, T): key solved rotations through `animkit.euler.track`, call `euler.settle` (and
  `euler.sample_finer` for a held prop's chain) last in each clip, run `euler.check` after the export, as the Herald's
  build does. Make the shared helper pick the branch with the following fixed keys in view (the Tide's local `near`
  fixes only the two flagged trident keys; applied to all it would lengthen the water jet's turn). T done (9f678b83 and
  the four titans' commits after it): `euler.keys`/`euler.free` with the following keys in view (the Tide's `near` gone),
  the leg IK through `euler.track`, settle and sample_finer, the export's check with each model's explicit `SPINS`.
  S's six bosses done in round C (lane SE): `tools/art/bosses/euler_local.py` (moved into animkit in the fix round) keys the legs' IK
  through `euler.track` (Sentinel, Colossus, Void), every finish settles, `euler_check` with an explicit `SPIN_BONES`
  runs after each anim script's export and each model build; no held prop is solved per sample outside the Herald's
  staff (the Seraph has no lance bone, the Void no blade; the Colossus's fists are solved at their contacts and keyed
  between, where `sample_finer` only brought back sub-tick ease spikes, so it is left out there).
- [x] **The Frost Titan's `_transition`** lifts both feet at once and holds them up until the strike (T): step one foot at
  a time and rear up with the trunk, as the Magma Titan's fix did. Done in 3da1f002 (right 3-7, left 7-11).
- [x] **Walk strides vs `stageSize`** (T): the feet slide 8-16 % in stages 2 and 3 (every titan, the Frost Titan too).
  Done in 30dd95f1: strides from the exported ground speed and stage size (`rig.stride`); they had slid 6-38 %, now
  0.1-0.3 %; validate fails a walk over 3 % (`check.foot_slide`); `TitanAnimTests` measures the speed in game.
- [x] **Move `solve(..., ground=)` and the Magma script's `check_contacts` into `animkit.rig`** (T). Done in 117e74f1
  (with the shrug, and `follow` for it) and used by all four titans (the Storm intro's clap meets now).
- [x] **The bake's 0.35-degree key reduction** lets a planted sole drift up to ~0.07 (T; Magma intro tick 4: 0.05).
  Done in 4bbe73c7 (`clip.Chain`, `Legs.apply(planted=)`): planted soles within 0.005 on samples, 0.007 between.
- [x] **Magma limb overlaps** (T): the shoulder boulders against the chest ("Limb overlaps left in"); a model change if
  wanted. Not a model fix: no boulder placement or size helps (measured, LANE-NOTES-titans "Phase 3"); the chest-beats'
  pose squares the shoulders (a45e3c9b, 8 to 5); the guard and the slumps keep theirs.
- [x] **Spinning bones for the Seraph, the Herald and the Void Sovereign** (S, E): their halos (the Seraph's inner ring,
  the Herald's rays, the Void's chest star) spin in the renderer (`spinningBones`, `spinSpeed`, about their own z),
  keyed by no clip, so "main" blends 5 (`clipLag` 6, the timings files and every `sceneTickOf` beat follow) and each has
  a posture per stage; round C, lane SE (StarsAnimTests, EmpireAnimTests).
- [x] **`boss2_anim_attack_long_*`** (S): retired in round C; no boss has an attack longer than its clip.
- [x] **The quality pass of the Stars and Empire bosses** (S, E): round C, lane SE; picks, changes and verdicts in
  `LANE-NOTES-stars.md` and `LANE-NOTES-empire.md` ("Phase 3, round C").

### Balance (with sub-project B's presets)

All decided in B1 (plan `docs/superpowers/plans/2026-12-02-endgame-b1-difficulty.md`, Tasks 23 to 33); every number,
rule and test is in `docs/bosses2/BALANCE.md` under the task named. The values below are at Standard (the preset's
damage and the gear scaling multiply every hit).

- [x] **Poise vs the 8 % cap** (G, T, S): one capped hit exceeds the 6 % poise, so a single strong hit staggers every
  20 s; while the Seraph is shielded one capped hit (8 % x 0.7) no longer staggers it. Consider 2 hits or a higher share.
  Done in B1 (Task 23, `b3d5da51`, review `b8f9c14c`): `POISE_SHARE` 0.09, between one capped hit (at most 0.0723, the
  Storm Titan's) and two (at least 0.0912, the Void Sovereign's; the shielded Seraph's 0.0959); tests and showcase shots
  top the poise up (`addPoise`).
- [x] **Fight lengths** within ±20 % of 1.1.0 at the same gear (G, T).
  Done in B1 (Tasks 23 to 33, the deciding run in Task 33, `c036f2af`): every Standard fight with a 1.1.0 baseline within
  ±20 % (×0.98 to ×1.19) and every fight ends; changes: the poise share (Task 23) leaves the first three titans' solo
  fights at most one stagger (they land on 1.1.0's length), the Colossus's crystals (Task 28) and every self-heal counted
  without the per-player bonus (Task 28b) brought the Colossus and the 4-player Sentinel within ±20 % and made the
  Colossus's and the Seraph's 4-player fights end, the Seraph's health 1200 → 1550 (Task 33) brought its solo fight in
  (×0.76 → ×1.07), and Task 33 re-pinned the targets (Frost 860, Tide 960, Storm 820, Magma 1840, Colossus 3460, Seraph
  2800; Sentinel 740, Leviathan 2820, Herald 4800, Void 9200 unchanged).
  Task 33's run 3, Standard, fight ticks (2.0 / 1.1.0):

  | Boss | 1 player | Ratio | 4 players | Ratio |
  |---|---|---|---|---|
  | Frost Titan | 861 / 861 | 1.00 | 1663 / 1683 | 0.99 |
  | Tide Titan | 952 / 965 | 0.99 | 1913 / 1933 | 0.99 |
  | Storm Titan | 822 / 835 | 0.98 | 1693 / 1713 | 0.99 |
  | Magma Titan | 1836 / 1615 | 1.14 | 4073 / 3503 | 1.16 |
  | Sentinel Construct | 744 / 627 | 1.19 | 1439 / 1233 | 1.17 |
  | Ender Colossus | 3457 / 3158 | 1.09 | 8093 / 7543 | 1.07 |
  | Astral Seraph | 2798 / 2610 | 1.07 | 6653 / did not end in 1.1.0 | – |
  | Nebula Leviathan | 2811 / 2824 | 1.00 | 7103 / 7133 | 1.00 |
  | Sun Herald | 4800 / 4826 | 0.99 | 10193 / 10233 | 1.00 |
  | Void Sovereign | 9207 / 9259 | 0.99 | 17713 / 17833 | 0.99 |

  The 4-player columns are Task 33's, at +50 % health per extra player. Since the user's decision of 2026-12-04 (+20 %
  under Standard, +15 % Relaxed, +25 % Finale) the 4-player fights are much shorter and no longer compared with 1.1.0:
  a Standard 4-player fight must last ×1.10 to ×1.50 of its solo fight (BALANCE.md, "Group health"; the solo ±20 %
  stays).

- [x] **Magma** (T): the molten rain deals 49 to a player standing still, a lava pool 25, all damage over time at once up
  to 11 a second.
  Done in B1 (Task 24, `b4b1d336`, `413d4507`, review `8940d5bd`, `df01a965`; Task 25, `03084719`, review `0708ba02`,
  `74b035e3`): `BURN_CAP` 6.5, one summed and capped hit a pulse, with the titan's own magma on its clock too (vanilla's
  fire escapes kept, the step record; the shrine's magma rings stay vanilla), so everything at once burns 6.5 a second
  instead of about 13; `GLOB_DAMAGE` 6.5 and `RAIN_HITS` 5 (32.5 to a player standing still), no aimed glob at a player at
  the budget; `POOL_DAMAGE` unchanged (5, 25 a pool).
- [x] **Tide** (T): the tsunami is easier to clear by swimming up than by jumping.
  Done in B1 (Task 26, `a92915af`, review `655be483`): the crest's whole pass decides (`TideTitan.crestPass`: any
  clearing tick of it spares); `TSUNAMI_JUMP` 0.8 → 0.4, so a held jump clears at every phase; `TSUNAMI_SETTLE` 1 (every
  pass at least 3 steps); the retries run past the roll's last step; the tsunami persists.
- [x] **Herald** (S): single hits 7 to 38 with the halved burns (the coordinator's fix round); tune them.
  Done in B1 (Task 27, `be4737bb`, review `83c3d3c4`): every single hit within [7.5, 30] (R1, typical hit 15):
  `FLARE_DAMAGE` 7 → 7.5, `NOVA_DAMAGE` 38 → 30, the others already inside.
- [x] **Colossus** (E):
  - the healing crystals mend 3 % a second, up to 90 % of its health over their 600-tick life;
    Done in B1 (Task 28, `05e111a4`, `a6eee324`, review `b6698eef`, `5a39f949`): `CRYSTAL_HEAL` 0.01 → 0.0025, so all
    three, never broken, mend at most 0.225 of its health, counted without the per-player bonus since Task 28b;
  - the crystals can come back to back (cooldown 500, shorter than their life);
    Done in B1 (Task 28): the cooldown is `CRYSTAL_LIFE` (600), a floor no faster pace shortens
    (`cooldownNeverShortened`), counted from the last crystal gone (`crystalsGone`);
  - overlapping rift_storm bullets can keep a player levitating through the whole 160-tick storm (30 ticks per bullet,
    one every 12 ticks);
    Done in B1 (Task 29, `c6781002`, review `04fe2ba1`): `LEVITATION_REST` 24, so a bullet lifts a creature again only
    54 ticks after its last lift (at most three lifts in a storm), and never one already levitating from any source;
  - five guards plus up to four Riftlings at stage 3.
    Done in B1 (Task 30, `e6890598`, `5990fc8b`, review `44db6e99`): `ADD_CAP` 6 for guards and Riftlings together
    (pending guards counted), the youngest Riftling dismissed when a guard steps out over the cap.
- [x] **Void Sovereign** (E):
  - the throne's band damage, 8 every 20 ticks where the floor is gone;
    Done in B1 (Task 31, `ab9d3f7d`, review `b073c0aa`, `d54f7429`): `THRONE_DAMAGE` stays 8, and one gate for its damage
    over time (`DOT_GATE` 20, `dotStrike`): the band and the black hole's core together hurt a victim at most once a
    second (the black hole 24 a cast, was 40);
  - the Unmaking deals up to 88 to one player in every circle;
    Done in B1 (Task 31): `UNMAKING_HITS` 3 (`UNMAKING_PLAYER_BUDGET` 66.5): whole blasts, at most three a creature a
    cast, no circle at a creature it cannot hurt (66 to a lone player);
  - a possible fifth Void Wraith for up to 20 ticks after an unload.
    Done in B1 (Task 32, `8fc2d894`, review `f07d3901`): an unloaded wraith keeps its slot for `WRAITH_GRACE` (40 ticks),
    a killed or discarded one frees it at once, a returning one over the cap leaves.
- [x] **Self-heals** (G; spec amendment `3f9ffcae` after Task 21: the Seraph's choir stalled 4-player fights).
  Done in B1 (Task 28b, `bb707ac3`, review `279acc28`): the Seraph's choir mends at most a quarter (`CHOIR_HEAL` 0.015 →
  0.0055); every self-heal given as a share of max health counts health without the per-player bonus (`healBase()`: the
  choir, the Colossus's crystals, the Sentinel's self-repair), and so does the damage that breaks the repair off
  (`SentinelConstruct.repairBreakShare()`). Since the final review all three keep their cooldown as a floor at a faster
  pace (`cooldownNeverShortened`; the crystals since Task 28), and so do the shields, the Sentinel's shield_drones and
  the Magma Titan's obsidian_shell: a cooldown that caps a defensive effect keeps its value; threats get faster.
- [x] **Ascension tiers** (B2a, plan `docs/superpowers/plans/2026-12-04-endgame-b2a-ascension.md`): tiers II to V on
  every boss, the one-shot cap, the tier bench. Numbers and decisions in `docs/bosses2/BALANCE.md`, "B2a: Ascension
  tiers". Open:
  - sub-project C re-measures the tier bench with stage IV and V gear (`AscensionBenchTests.goalChecked` turns the
    goal's check on by itself); with stage III gear nine of ten bosses miss the tier V goal (recorded, not tuned).

  Closed: the Ender Colossus's guards came at tier I whatever the Colossus's tier (the plan's file table had them
  inherit it; no task built it). Done in the Task 23 fix (coordinator decision): they hit at the Colossus's tier,
  damage only, like every add (`SentinelConstruct.damageFactor`); their own tier stays I (tier I's health, no
  reinforcement, no win or reward, no numeral), and a guard whose Colossus is not loaded hits at tier I. The Colossus's
  tier bench rows: BALANCE.md, "Tier bench".
- [x] **The boss rush (the Trial)** (B2b, plan `docs/superpowers/plans/2026-12-06-endgame-b2b-trial.md`): four rushes
  in their own colosseum, the rush's rewards and best times; the Nebula Leviathan's ring of rifts where no void edge is
  in reach. Numbers, decisions and the limits accepted ("Known limits") in `docs/bosses2/BALANCE.md`, "B2b: the boss
  rush (the Trial)". Open: a rush's length is not benched (the best times will show it in play).

### Effects (Fx 2.0, `feature/bosses-2-fx`)

The renderer is in the base since the Fx 2.0 merge (91071ca, "The Fx 2.0 merge" above); the per-boss effects pass
(stage c) is merged too, through `CelestialBoss.fx(...)` / `attackFx(...)` and LANE-GUIDE §3.10.

- [x] **All ten bosses** (stage c, merged into the base: "The stage-c effects merge" above): the Storm and Magma Titans
  (T2), the Frost and Tide Titans (T1), the Astral Seraph, the Nebula Leviathan and the Sun Herald (Stars), the Sentinel
  Construct, the Ender Colossus and the Void Sovereign (Empire), each lane's notes "Effects (stage c)".
- [x] **Frost Titan** (stage c, `feature/bosses-2-titans`): FROST-PILOT-NOTES "Effects (stage c)". Accepted deviations
  from the Fx spec §2: the ice spikes (the line, the slam rings, the blizzard's) are crystal walls (ice walls' crystal
  clusters), not solid displays shattering into debris; absolute zero's frost lies only round the titan (radius 5, a frost
  pool costs its square), not over the whole arena (diamond dust fills the arena instead).
- [x] **Tide Titan** (stage c, `feature/bosses-2-titans`): LANE-NOTES-titans "Effects (stage c)". Accepted deviations
  from the Fx spec §2: the whirlpool has no spout (the titan stands in its eye); the waves' foot is on the tide's bed (the
  ground), their lower part hidden by the real water they rise out of.

### Docs

- [x] **`BossKnockback.Ally`** (E; done in 7f1dc7d): document it in LANE-GUIDE §3.6 (allies) and §8 ("Knockback is the framework's" still
  says the Void Sovereign's wraiths are not covered), and in `BossKnockback`'s class javadoc.
- [x] **The Codex** still says "four phases" for the Void Sovereign (E; the guide chapter). Done in e261750: "three
  stages" / "drei Stufen", lang regenerated.

### Port pass (sub-project E)

- [ ] The Fx 2.0 renderer backend per MC version.
- [ ] `VoidWraith.doHurtTarget` copies vanilla's (to send a Knockback weapon's push through `BossKnockback.knockback`);
  its signature changes in 1.21.2 and later (E).
- [ ] The Storm Titan's lightning rod: newer versions add weathering copper parts (T).
- [ ] The sun fire's data-driven damage type needs its JSON in each port's data pack (`SunFireDamage.of` looks it up), and
  so does the boss hazard's (`BossHazardDamage.of`, `celestialascent:boss_hazard`, with its two damage type tags), and the
  block tag `celestialascent:unsafe_landing`.
- [ ] **B2a per version:** the attachment `ascension` and the components `ascension_boss` / `ascension_tier` (1.20.1
  has neither data components nor NeoForge attachments), the trophy's renderer (`TrophyRenderer`, `BossPreview`: the
  entity render dispatcher's signature), JEI's `AscensionCategory` and subtype interpreters (JEI's API per version), the
  sneak listener (`PlayerInteractEvent.RightClickBlock`'s cancellation on Forge), the one-shot cap's two listeners
  (`LivingIncomingDamageEvent` at HIGH and LOWEST: each port's pre-armor damage event, keeping the order trident factor,
  cap, the player's defences, backstop).
- [ ] **B2b per version:** the trial dimension's JSON (dimension type, flat generator, biome), the attachments `trial`
  and `trial_stash` and the rush trophy's block-state item component (1.20.1 has neither attachments nor data
  components), the respawn at the altar (NeoForge 21.1's `PlayerRespawnPositionEvent` and `DimensionTransition`;
  1.21.2 and later `TeleportTransition`), `StructureTemplate.placeInWorld`, the menu's extra data
  (`IMenuTypeExtension`), the no-building listeners and the bucket's right-click, the death's drops (`LivingDropsEvent`)
  and the logout's menu tosses (`ItemTossEvent`).
