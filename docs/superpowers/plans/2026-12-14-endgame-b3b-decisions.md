# B3b (the finale): coordinator decisions and architecture contract (2026-12-14)

The spec `docs/superpowers/specs/2026-12-09-endgame-b3-final-boss-design.md` is approved by the user and is the source of truth. This file settles what the spec leaves open for **B3b**, the second of B3's two build parts, and sets the architecture the plan must follow.

**Base:** `feature/bosses-2` at `99a9f86d` (B3a closed, preview12, 1832 tests, final review READY).

**Read as well:**
- the code maps in `scratchpad\b3b\`, all three in full:
  - `codemap_framework.md`: phases, the break, scale, flight, attacks, the shadow, seals, ultimates, look;
  - `codemap_arena.md`: the template, seams, arena edits, falls, `SkyBinding`, the showcase hooks;
  - `codemap_integration.md`: the Great Rush, the bench, lines, the Codex, rewards, art toolkit, tests, versions;
- `docs/bosses2/BALANCE.md` from line 3693 (B3a: its decisions 1–31, "Notes for B3b", "Known limits");
- `docs/bosses2/LANE-GUIDE.md` §3.15;
- the B3a decisions `docs/superpowers/plans/2026-12-09-endgame-b3a-decisions.md`;
- `scratchpad\b3a\progress.md` (its last section: the final review's carry-overs M1–M6);
- `scratchpad\b3a\tasks\after_split.md` (where the knight's code lives).

Section letters continue the B3a decisions' style; numbers in **bold** are binding unless a bench task measures a better value and says so.

## A. What B3b builds

**Spec §4.5, preview 13:**
- The armour break, the ascended form, the islands breaking, the aerial finale with its moves, the giant variants and the Last Ascension.
- His lines, the Codex chapter. JEI is done in B3a; B3b only adds what the finale changes.
- The Great Rush's last act and its unlock change.
- The bench and balance pass, then a final integration review.
- **Carry-overs:**
  - B3a's "Notes for B3b" (BALANCE);
  - the final review's M1–M6 (`b3a/progress.md`, last section).

**The temporary end goes:** `ENDS_AT_BREAK` and its two hooks are removed. `customServerAiStep` keeps `super` and `syncBlade()` (final review M1).
- Every user of the temporary end is rewritten to cross the break or to kill him in stage 5:
  - `ZenithTestKit.defeat` and its callers;
  - `FirstAscendantTests.theBreakEndsTheFight` and `aHealthSetBelowTheBreakEndsHimToo` (they become the break's tests);
  - `AttackSurvey.lastStage`;
  - `RageTests` (his case restored, at stage index 4);
  - `Showcase.b3aDeath`.
- B3a decision 7's loot share for the break's killing blow goes with it: the real death pays by the usual rule.

## B. Framework hooks (small, additive, every other boss byte-identical in behaviour)

1. **The TRANSITION's length per stage.** Add `protected int transitionTicks(int newPhase, boolean cinematic)` to `CelestialBoss`, default `cinematic ? TRANSITION_TICKS : TRANSITION_TICKS_PLAIN` (70/30). The constants stay: about 125 references.
   - Use it in `beginPhase`, `sceneLengthFor` and the load clamp, so a saved break resumes up to 140.
   - **His values:** `newPhase == ASCENDED` → **140** cinematic, **60** plain; else 70/30.
   - **Timings export:** keep `transition` as now. Only a boss whose lengths differ writes an extra `transitionByStage` key, so the other ten timings files stay byte-identical. `contract.expected_lengths` reads it, so `phase5` may be 140.
   - **Test:** for the ten other bosses the hook answers 70/30 for every stage.
2. **Looks: 5 for him.** `lookStages()` returns 5.
   - **His stage-5 loops are `idle_p5` (hover) and `walk_p5` (flight).** The toolkit's names win, as in B3a; the spec's "idle and fly" is satisfied by authoring `walk_p5` as the flight loop. No per-stage move-name hook.
   - `phase5` is the break's clip (140 ticks).
3. **The death clip stays one clip, `death`, re-authored for the ascended form** (140 ticks; he dies in the air in stage 5).
   - A kill by command in stages 1–4 plays the same clip on the knight. This is accepted and goes in "Known limits"; the wings and halo bones are hidden there.
   - No death-variant hook.
4. **Cut pops and seams for stage 5:** his `CUT_POPS` and the art script's seam checks extend to stage 5 (decision 31's rules unchanged).
   - The new scene-cut-by-scene case (B3a note): check it in the art script and pop where no first frame clears; it may need a Java extension of `cutBlendTicks` to scenes cut by scenes, knight-only by hook default.
5. **A poise lock for a charging ultimate:** `protected boolean poiseLocked()` default false. His is true while `final_ascension` charges, so the 160-tick charge cannot be staggered away. The stagger after completion (the framework rule) stays.

## C. Scale: the giant (spec §2.3, §4.3)

- **A synced float `SCALE` on `FirstAscendant`,** default 1, saved as `Scale`.
  - `getDefaultDimensions(pose)` returns the type's dimensions scaled by it. `refreshDimensions()` runs on the server when it changes and in `onSyncedDataUpdated` on the client.
  - `stageScale(pt)` returns the interpolated scale for the renderer; `stageSize()` the current one. `exportStageSize` gets a fifth value.
  - The renderer's shadow radius follows the scale.
- **`GIANT_SCALE = 3.0`** (about 3 → 9 blocks).
  - The scale grows over the break scene (section D's timeline).
  - Before it grows he stands in open air (section D), because vanilla never nudges an entity larger than 4 × 4 out of blocks.
- **Reach follows the scale only where a move says so.** Stage-5 moves carry their own constants, measured for the giant. The knight's kit is not used in stage 5.
- **Telegraph origins in flight:** never `floor(position())` in stage 5, because it searches from his own Y.
  - A stage-5 move takes its ground from the target or from the island geometry. Add a helper `finaleGround(Vec3)`: the island floor under a point on a throne, else `ZoneGround` under the point.
  - Air reach goes through `enemiesInColumn` or 3D beam hits.

## D. The break (spec §2.3): sequence, refusals, safety

**Timeline of the 140-tick cinematic scene.** Plain mode (60) scales every beat by 60/140, rounded. Beats are `laterUnlessDead` keyed to the scene's start.

| Tick | Beat |
|---|---|
| 0 | `beginPhase(4)` → `onPhaseChange` → `tearDownRealm` (as built: realm edits restored, echoes vanish). Then his finale setup: gravity off, motion zero, and he is lifted in place to 2 blocks above his spot, or to C + (0, 3, 0) if his spot is over a seam or within 3 of one (a scripted move, no teleport through blocks). The TRANSITION card shows with line 5 under it (section I) |
| 10–40 | The plates burst: plate bones hide with a shrink, shard particles, sound |
| 40–100 | He grows from 1 to `GIANT_SCALE`, eased. The wings and halo grow in (bone grow-in keyed to the scene time) |
| 68 | Players and his echo-free surroundings: every participant whose feet column is a seam and who is on or near the floor (within 1.5 above the floor top) moves to the nearest island edge (section E) |
| 70–100 | The seams break (section E) |
| 100 | **The sky is free:** the action bar line "The sky is free" / "Der Himmel ist frei" to every participant inside the box, and `SkyBinding` releases from this beat on, not from the scene's start. FA exposes `skyFree()` (true from this beat, saved); `SkyBinding.bound` requires `!boss.skyFree()` in stage 5 |
| 140 | The scene ends and stage 5's AI starts |

- **He never falls in stage 5:**
  - gravity off from tick 0;
  - a finale guard puts him back inside the flight bounds (section F) if he leaves them, checked each AI step and once a second during scenes.
- **A save mid-break:**
  - FA saves `Ascended` (setup done), `SeamsBroken` (done), `SkyFree` and `Scale`.
  - On load at stage 5 the setup re-applies (gravity off, scale, bones) and an unfinished seam break finishes at once, idempotent per column.
  - Only a knight outside a run meets this; a run never survives a reload.
- **The seam break on a refusing arena** (arena changes off, mob griefing off, a claim, or off a throne): **the platform stays whole** (the arena map's option a).
  - Everything else is unchanged: flight frees, the moves still target islands by geometry on a throne, or by position off one.
  - A claimed seam column stays as a bridge.
  - It goes in "Known limits".
  - Test batch `b3b_break_refused`.

## E. Islands and seams

- **Geometry helpers in `ZenithArena`**, pure and tested against `island()`:
  - `islandCentre(k)`, `islandRadius(k)`;
  - `nearestIslandEdge(dx, dz)`: the nearest standing island column 4-adjacent to a seam, excluding `GATE`, by flat distance;
  - `islandOf(dx, dz)` for a point over air: the island whose disc is nearest.
- **The break:**
  - every `SEAM` column's 3 layers go to air through `ArenaEdits.set`, under the plain tag **`finale/seams`**;
  - not fixed, not in `realmTags()`, no expiry: restored by `restoreForGood` at his removal and re-stamped by the next placement;
  - spread over **30 ticks** (ticks 70–100) as rings from C outward, about 140 edits a tick (decision 24's pattern; a consumer that filters `SEAM` and takes 3 layers, as `VoidRealm.openColumn` does);
  - 1406 columns, 4218 edits on a whole template;
  - a test asserts `count()` 0 before and 4218 after, and the restore after his removal.
- **Players on seams at tick 68:**
  - teleport to `nearestIslandEdge`'s standing top, as `FallRescue` does (motion zero, fall distance zero);
  - no cost; spectators and creative fliers are skipped.
  - Items, XP and other mobs are not moved (B3a decision G).
- **The fall rescue lands at the nearest safe floor to the fall point** (final review M6), in every phase:
  - `ZenithArena.safeFloorNear(level, c, x, z)` searches outward from the fall point's column;
  - it rejects a spot inside his bounding box grown by 1.5;
  - it falls back to `safeFloor` from C.
- **The cost is unchanged:** a fifth of the maximum health, never the last point.
- **Creative participants are still rescued for free** (B3a note: kept).
- **Fliers below the rescue line are rescued and pay**, gliding or flying alike. Below the islands is the void, and fliers fight above it. This goes in "Known limits" and the Codex.
- **The box widens for the aerial fight:**
  - `ZenithArena.BOX_RADIUS` 40 → **46**; the top stays C + 72; `ZenithWorldTests` updated.
  - **A soft edge in stage 5:** a participant flying or gliding more than **40** blocks (flat) from C gets a push back toward C and the action-bar line "The Zenith ends here" / "Hier endet der Zenit", at most once every 40 ticks. Past 46 the run's drop rule applies as today (a hold at 42 keeps fliers from it: see "Corrections after planning").

## F. Flight and his AI in stage 5

- **No `FlyingBoss`.** At stage 5:
  - `setNoGravity(true)`;
  - `canFlyToTarget()` true, so no grounding pulse;
  - a `travel` override while ascended: velocity steering, the `FlyingBoss` pattern;
  - `BossChaseGoal` does not run while ascended;
  - a `FinaleMotion` helper (as `KnightMotion`) does the hover and the approach.
- **Flight bounds:**
  - flat distance from C ≤ **28**;
  - feet height from C.y + **2** to C.y + **24**;
  - the zenith is C + (0, **20**, 0), the constant `ZENITH_HEIGHT = 20`.
- **Hover:**
  - he hovers about **5** blocks above his target's island floor, or above the target if it flies, offset about **8** blocks (flat) toward C;
  - he faces the target and drifts at most **0.35** a tick;
  - in recovery and scenes he holds.
- **Off a throne** (bench, survey, `/summon`): home stands in for C, the bounds are the same around home, and the island helpers fall back to positions.

## G. The ascended form's moves (spec §2.4)

- **Ids as in the spec:**
  - `wing_gale`, `crown_dive`, `four_realm_beam`, `shadow_echo`;
  - `final_ascension` (ultimate);
  - `elemental_cascade_giant`, `blink_chain_giant`, `starfall_giant`, `void_grasp_giant`;
  - the combo **`ascended_onslaught`**: `wing_gale` → `crown_dive`.
- **Placement and registration:**
  - all `phases(ASCENDED, ASCENDED)`;
  - each in a new package `ascendant/finale/` (`Finale` holding the shared state and `FinaleMotion`, one class per move group, as the realms);
  - registered in `registerAttacks` after the realms, the combo last.
- **Classes and numbers:**
  - the planner proposes every number within R1–R3 at typical 22, in `AscendantDamage` with a stage-5 column;
  - hazard or blow by PHASE3's rule: a sweeping beam that aims at no player is a **hazard**; the gale, the dive, the giant moves and the shadows' replays are **blows** unless the move is ground-only area damage, which is a hazard (e.g. cascade circles, starfall).
- **`wing_gale`:**
  - a cone from him toward the target, reach about 14;
  - a grounded player's push goes through `SafePush`: never off an island, so the 10 blocks shorten to the ground;
  - a flying or gliding player gets the full push of about 10 blocks;
  - fliers in the cone's column are hit.
- **`crown_dive`:**
  - he rises (the windup), then dives onto the target's island;
  - the warning is a circle of radius **6** at the target's spot on its island floor (a flier's island: `islandOf`);
  - hits reach 6 above the floor (`enemiesInColumn`);
  - "the island shakes": particles on the island's edge columns and a rumble sound, no block change.
- **`four_realm_beam`:**
  - a 3D beam from him in the realms' four colours that sweeps across the islands over about 40 ticks;
  - a moving warning line ahead of it (`telegraph(t.moving(), …)` every few ticks; each segment stands on its hit tick: "the warning is the contract");
  - hits by `Fx2Hits.beamSweepHits` (the air included);
  - it does not copy the pylon beam (final review M4).
- **`shadow_echo`:**
  - a self-buff: his next 3 attacks each leave a shadow;
  - a charge counter on the finale state;
  - `leaveShadow`'s gate becomes "the Void phase, or stage 5 with a charge"; each stage-5 attack calls it with its own pattern;
  - the shadow zones reach fliers by column;
  - the shadow line's hint shows as in B3a;
  - `crownDamage`'s `>= VOID` drift does not matter (the kit is not drawn in stage 5); note it in the docs.
- **The giants:**
  - **`elemental_cascade_giant`:** four island-sized circles (radius = the island's), on the target's island and the three islands nearest it, each in its element, staggered.
  - **`blink_chain_giant`:** three blinks from island to island, each cutting a warned line along the way.
  - **`starfall_giant`:** larger star circles (radius about 3) over the target's island and its neighbours, three waves.
  - **`void_grasp_giant`:**
    - a pull toward him that also pulls fliers: 3D, toward his position, with a vertical part;
    - then a ring slash;
    - the escape margin is fair: a sprinter escapes and a walker does not, decided by the bench;
    - B3a note: the knight's Grasp margin is thin; the giant's must not repeat that.
- **The Last Ascension (`final_ascension`, ultimate):**
  - **Movement:** he rises to the zenith over 20 ticks, then charges for **160** ticks (`.persists()`, poise locked: section B5; over the whole attack since the Task 14 fix, see "Corrections after planning"), drawn from `onStart` as an arena-wide warning in his colour that fills to the blast.
  - **The seals:** four `RealmSeal` entities (one per realm, coloured) orbit him at **6** blocks around his chest height:
    - a `LivingEntity` that is not a Mob and not a `BossMinion`; pickable; no gravity;
    - health **30** at tier I, solo, Standard, scaled by his group-health factor and the tier's health multiplier (now 26 × group × tier × preset: see "Corrections after planning");
    - they refuse boss, minion, ally and seal damage; on his `isAlly`;
    - not saved (an interrupted ultimate leaves none: they are discarded at its end, his death, his removal, and by their own owner check);
    - hint `hint.seals` ("Break the seals!") at the charge's start.
  - **The blast** at the charge's end hits every participant in the box, fliers included:
    - **two waves 12 ticks apart**, each **38.5** × (intact seals / 4) rounded to a tenth (now **42**, 3.5 × m / 2 at m = 24: see "Corrections after planning");
    - each wave ≤ 44 (R1); both together ≤ 77 = 3.5 × 22 (R2) (now each wave ≤ 48 and both 84 = 3.5 × 24, at m = 24);
    - with no seal intact, only a push away from him.
    - It is a blow, dealt as ultimate damage (`asUltimate`), so Steadfast and the one-shot cap apply (now a hazard, still ultimate damage: see "Corrections after planning").
  - **Afterwards:** he is staggered (framework).
  - **When:** cooldown **900** ticks, not before **400** ticks into stage 5, and not while a participant is below 25 % health (B1 fairness) if that rule exists for other ultimates. The planner checks how the ten pace theirs and matches.

## H. Look and art (spec §4.3)

- **The model** (`tools/art/bosses/first_ascendant.py`):
  - the plates (`PLATES`) become toggled: shown in stages 1–4, shrinking away during the break, hidden in stage 5;
  - the wings and halo (`B3B_BONES`) are shown in stage 5 with a grow-in keyed to the break scene;
  - the halo spins slowly (`spinningBones`; no clip keys it);
  - more geometry for the wings is allowed if the cube budget holds;
  - the HD texture and glowmask are extended for the wings and halo in the four realm colours.
- **Clips:**
  - `idle_p5`, `walk_p5`, `phase5` (140);
  - the 10 stage-5 attack clips (5 moves including the ultimate's charge and blast, and the 4 giants);
  - `death` re-authored (140, in the air).
  - All are authored with the B3a toolkit's checks (the played path, blends, seams, cloth), adapted to a flier: no floor clearance in the air, but blade and body checks as before.
- **The toolkit** learns stage 5: `contract.py`, `clip.py` `HEAD_FREE`, `validate.py` SPEC (his 22 attacks), `played.py` seams, the timings' `transitionByStage`.
- **E4h proof for every art change:** every other boss's, minion's and titan's assets byte-identical.
- **Polish (B3a note), optional in the art task:** remove the 11 sub-frame seam windows for him alone with same-time double keys through an export hook.

## I. Lines and texts (spec §2.6)

- **No payload change and no protocol bump.** The client picks the line by `(boss, scene, stage)`, which `BossScenePayload` already carries:

  | (scene, stage) | Line |
  |---|---|
  | INTRO | 1 |
  | TRANSITION, stage 1 | 2 |
  | TRANSITION, stage 2 | 3 |
  | TRANSITION, stage 3 | 4 |
  | TRANSITION, stage 4 | 5 |
  | DEATH | 6 |

  - The table lives in one place, a static map by boss path read by `SceneOverlay`.
  - The keys are `boss.celestialascent.first_ascendant.line.1..6`, with the spec's drafts as the text (EN, DE).
- **The subtitle is a fourth row under the card.** The band grows, and the line wraps at the band's width; a test measures every line in both languages against the width.
  - With cinematic scenes off there is no card and no line (as built; noted).
  - Veterans' and the rush's short intros show line 1.
- **The realm cards `realm.<key>` are dropped:** the keys, and `REALM_CARDS` in the test (B3a decision 12).
- **New keys**, all on `AscendantTextTests`' list:
  - `sky_free`, the soft edge's line, `hint.seals`, the seal entity's name;
  - any finale hint the plan adds (at most one more: `hint.ascended`, "Take to the sky, or leap between the islands", at the break's end).
- **Number rules as in B3a.**
- **The riposte's tell (final review M2):** his blade glows white through `boneTint`, with a reserved `BLADE_ELEMENT` value, during the riposte window; the white chest dust goes.

## J. The Codex chapter (spec §3.7)

- **Chapter id `ascendant_finale`, title "The First Ascendant" / "Der Erste Aufgestiegene".** The id avoids the `AscendantTextTests` sweep.
- **Placement:**
  - after `abyss` and before `ascendant` (the armour);
  - a `NextStep` "Face the First Ascendant" between the Sovereign and `DONE`;
  - `DONE`'s "every constellation shines" becomes true only after his kill.
- **Content:**
  - his story (short), the way in (sigil recipe, the altar, who goes);
  - the bound sky;
  - each realm's signature and its answer;
  - the break and the islands;
  - the Last Ascension and its seals;
  - the fall rescue (and that fliers below the islands are rescued too);
  - the Spark of the First.
- **Numbers mirror code;** the health is written only after the bench.
- **Avoid the forbidden phrase:** no "four phases" / "vier Phasen" anywhere (`GuideTests`). Say "four realms, then his ascended form".
- **A chapter test** like `trialChapter`.
- **The ascendant rung of `GuideUi`** gets him (`bossCount` 11) only if the planner finds it clean; otherwise it is noted.
- **The `trial` chapter's Great Rush text** changes: eleven bosses, his act in the Zenith, the new unlock.

## K. The Great Rush's last act (spec §3.6, §4.2)

- **`Rush.NotYet.IN_GREAT` goes.**
  - Unlock: the three regional rushes won **and** his kill (`Progress`).
  - The condition line and the Codex follow.
  - The costs and rewards follow from `BOSSES` (11 seals, splitters from tier III, his coins).
- **The run's arenas:**
  - `TrialRun` keeps one current `RunArena arena`, no longer final;
  - it adds an optional **`next`** arena, the Zenith one, reserved at the start;
  - the save keeps the flat B2b keys for the current arena and adds a `Next` compound (absent in older saves);
  - `freeSlot`, `arenaAt`, `end` and `abort` cover both while held.
- **The Zenith arena is reserved and placed at the start** (B2b decision 7's rule: no slot or template means a refusal with nothing paid):
  - `TrialStart` gets the Zenith level and grid for a GREAT run; in production `Travel.ZENITH` and `Grid.DEFAULT`, in tests a seam;
  - in tests a second grid id gives the Zenith stage its own place.
- **The move, at the PAUSE deadline before boss 11:**
  1. set `bossIndex` to him and swap `arena ← next` (the swap comes first, so `onChangedDimension` keeps the players);
  2. a new mutator `arriving(deadline)` returns the run to ARRIVING with `now + timings.arrival()`;
  3. teleport every active player who is in the old arena to the Zenith's arrival spots;
  4. sweep, discard and unforce the colosseum.
  - Nobody to move: the usual "nobody active" rule.
  - The beacon, the timer (pauses included), death and respawn at the Trial Altar carry on.
- **Kind gates read the stage's arena** (`run.arena().kind() == ZENITH`) instead of `run.kind()`: `SkyBinding`, `FallRescue`.
  - His own rules (realms on a throne, the break) work because his home is the Zenith C.
  - In the rush he is a rush boss: no loot or records of his own, the rush's short intro, the lines still show.
- **The bar:** a new key, "The Zenith: <boss>" / "Der Zenit: <Boss>", for the last act's arrival.
- **Best times:**
  - `TrialRecords` gets `Version` 2;
  - a load below 2 drops every `great/*` key once, which covers previews 10–12 (the spec names 10 and 11, but preview 12 saved 10-boss times too);
  - a test pins it.
- **Tests:**
  - a Great Rush run with `TrialTimings.FAST` whose eleventh stage moves into a Zenith arena and is won (spec §4.4);
  - plus the move's own unit tests (the swap order, the save, a refusal with no Zenith slot).

## L. Rewards, tiers, fairness

- **Unpaid trophy claims are released** (B3a note):
  - `giveLoot` reports whether it handed over;
  - a refused participant's claim is released (`AscensionProgress.releaseTrophy` or the payout's order);
  - a test pins it.
- **Tiers:**
  - **III:** unchanged in the finale (built);
  - **IV:** no adds in the finale; a lingering stage-5 hazard (the beam's afterglow, if any) goes through `hazardTicks` (×1.5);
  - **V:** rage below 25 % falls in the finale; `RageTests` covers him.
- **The one-shot cap:** a seal deals no damage. The ultimate's damage comes from him, so `OneShotCap` applies with no `bossPath` change.

## M. Bench and balance (spec §3.1–§3.3)

- **The finale works off a throne** (section F; no seams, island targets by position), so the bench floor and the survey run it.
- **`BenchCompat`:**
  - a chore breaks the seals after `REACTION`, as players would;
  - he is hurtable while charging: those ticks count, with a written bias note;
  - the ring follows his grown width.
- **The survey:**
  - `lastStage` reaches stage 5;
  - his 22 attacks are surveyed;
  - the typical hit is re-measured;
  - the row's `typicalHit` follows the median (within the existing pin).
- **The final health:**
  - set from the seeded Standard solo median so the fight lasts about **12,000** hurtable ticks;
  - the bench pins solo within ±10 % of the row's target (the existing pin; the spec's ±20 % is the outer rule);
  - 4 players at ×1.10 to ×1.50 of solo;
  - tiers II–V recorded.
- **The phase shares stay as the spec has them:** 15 % per realm, 40 % for the finale.
- **The B3a balance notes:** the knight's Grasp escape margin and the crescent borrowed through cover may be tuned here if the bench shows a need; otherwise they stay in "Known limits".
- **A BALANCE section "B3b"** holds the tables, as B2b's and B3a's do.

## N. Tests (batches `b3b_*`) and proofs

- **Every attack:** windows, telegraphs standing on their hit ("the warning is the contract"), damage within R1–R3, and the class (hazard or blow).
- **The break:**
  - the timeline beats;
  - the seam removal count and the restore;
  - players on seams moved;
  - the sky freed at its beat with the line;
  - he never falls;
  - the refused arena (`b3b_break_refused`);
  - a resume after a reload.
- **Scale:** the hitbox and the eye height follow `SCALE`.
- **Flight:** the bounds, no grounding pulse in stage 5, the soft edge.
- **The ultimate:**
  - the scaling by broken seals (4, 3, 2, 1, 0 intact);
  - the two waves;
  - the stagger after;
  - the poise lock;
  - the seals' damage rules and cleanup.
- **Arena proofs in the placed template, with a player answering the mechanic** (spec §4.4):
  - the seals broken by a flying player's blows and by an arrow;
  - a flier pushed by the gale and not killed;
  - a grounded player kept on the island;
  - the crown dive dodged by moving islands.
- **End to end:**
  - a Zenith run through the break to his real death and the payout;
  - the Great Rush run (section K).
- **Text, Codex and line tests** as above.

## O. Order, closing, rules

**Suggested order** (the planner may refine):
1. anchors, BALANCE B3b section, carry-overs M1–M5;
2. the framework hooks (B);
3. scale and flight (C, F);
4. the break and the islands (D, E);
5. the moves (G), in groups;
6. the ultimate and the seals;
7. tiers, rewards and fairness (L);
8. the art (model, toolkit, clips: H);
9. lines and texts (I);
10. the Codex (J);
11. the Great Rush (K);
12. bench and balance (M);
13. proofs and end-to-end runs;
14. the showcase in the real Zenith (the coordinator builds the gallery section from its shots);
15. docs (BALANCE B3b section with decisions, "Notes for C/D/E", "Known limits"; LANE-GUIDE §3.16);
16. closing: three suite runs, runData, encodings, preview13 (`./gradlew jar -Pmod_version=2.0.0-preview13`, copied to `C:\modwork\ca_feature\preview\`).

**Rules as in B3a:**
- `context.md`'s hard rules apply.
- Never weaken a proof.
- Each task's tests, then the full suite.
- E4h proofs for art.
- Commit identity and trailer.
- No process references in code comments.

## Corrections after planning

The plan, `docs/superpowers/plans/2026-12-14-endgame-b3b-ascended-form.md`, carries the coordinator's answers in its header. Its section "The coordinator's answers to the open questions" (A1–A10) is binding and overrides this file where the two differ:

- **D (the break's beats).** The beats run from his AI step, keyed to the synced and saved `SCENE_START`, each once and in order. They are not `laterUnlessDead` callbacks, which are not saved. A reload resumes the break and finishes what is left (A4).
- **E (the soft edge).** The push runs every step for fliers past 40. Only the line is gated to once per 40 ticks. Spectators, players outside the box and grounded players are left out (A1).
- **G (the giant grasp).** The pull goes through `SafePush.sprintablePull` at 0.0937 a tick and settles between a walk and a sprint. Gliders are not pulled (A9, adaptation 21).
- **H and M (the counts).** He has 9 stage-5 clips and 21 attacks, not 10 and 22. The ultimate's charge and blast are one attack (A3).
- **I (M2, the riposte).** His blade lights through a toggled, full-bright `blade_glow` bone. The reserved `BLADE_ELEMENT` value is the sync. A white tint multiplies and cannot glow (A2).
- **J (the next step).** `NextStep.FINALE` comes after `ASCEND`, then `DONE` (A5).
- **K (the Great Rush).** The altar's condition line is shortened in both languages, and the Codex keeps the whole rule (A6). A Great Rush refused for its last act tells the Zenith's own lines (A10).

The coordinator's decisions during execution (Tasks 4 to 28), binding as the answers above:

- **G (the seals' health; the Task 13 and 15 fixes).** `RealmSeal.healthFor` is `SEAL_BASE` 26 × his group's factor × his tier's health × his preset's health, nothing else. No gear scaling: Celestial Bane counts in it but does not reach a seal (no boss), so a Bane player's seals would outgrow what they can deal within the charge. No config multipliers: an admin's "bosses ×3" would make the seals unbreakable within the 160-tick window. The hardest case (one player, tier V at the default config's ×1.8, Finale at ×1.25) is 58.5, three hits of his reference gear a seal.
- **G (the blast; the Task 14 and 25 fixes).** The Last Ascension's waves are a hazard, aimed at no one, not a blow: a raised shield cancelled them as a blow, and only the seals are meant to answer them. They stay ultimate damage (`asUltimate`: Steadfast, the one-shot cap). A full wave is half of an ultimate's R2 limit (`AscendantDamage.BLAST` = 3.5 × `TYPICAL` / 2): 42 a wave and 84 for both at m = 24, not 38.5 and 77 (this file's numbers for m = 22, above).
- **B5 and G (the poise lock; the Task 14 fix).** His poise cannot stagger the Last Ascension away at any point of it (`poiseLocked` while it is his current attack: its rise, charge, waves and recovery), not only through its windup and active ticks. The framework staggers him once as it completes, as after every ultimate.
- **H (the wings; the coordinator's choice on the Task 16 review, I3).** The wings are the reviewer's proposal (b): two planes a wing on the same bones and pivots (the primaries raised 45° and swept back 24°, the secondaries nearly level and swept back 34°), a V silhouette with the tips at the crown's height, and a halo set higher, framing the crown. 111 cubes of the 140 budget; the atlas stays 128 × 128 and his trophy keeps its size.
- **M (his group band; the coordinator's decision on the Task 25 review).** His 4-player band is the flat band ×1.2 (×1.32 to ×1.80), an amendment to this decision and to spec §3.3. His reference set (the full Ascendant set, +25 % attack speed) puts one attacker at the boss's hurt-immunity cap, a full hit every 10 ticks, so a group gains no hits on him. The scale is the real-play cadence's: a player's sword every 12 ticks against the ten bosses, the cap's 10 against him. `BossReferenceTests.referenceRowsMatchTheRealItems` pins the premise, and `BenchTests.benchArithmetic` the edges.
- **K (who goes along; the coordinator's decision on the Task 22 review).** In the Great Rush only players who have defeated him may go along (`Rush.mayGo`; spec §3.6: nobody meets him first in a rush); the others are told why (`trial.celestialascent.refuse.left_out`). The other rushes keep B2b's rule.
- **K (a failed move; the Task 23 fix).** If nobody reaches the Zenith at the move (every player's move failed, or the Zenith is gone), the run aborts with its refund: a technical failure, not a lost run. A player whose own move fails goes back to the altar with a line of its own (`trial.celestialascent.move_failed`).
- **K, step 4 (the players' things; the Task 23 fix).** The players' own things in the colosseum (the stacks they threw, their tridents) are handed back to them as owed items at the move, before the teleports, instead of going with the colosseum's sweep.
- **E (the edge's hold; the Task 7 and 9 fixes).** The push replaces only the outward part of a flier's speed (0.8 inward). Past 42 (flat) the server holds a flier on that circle, and above the ceiling hold under it (C + 30 in his ascended form since the final fix, the only stage with a hold: below), by a teleport made where their box fits, the motion sent again after it: a rocket's boost or a client's latency would otherwise carry them to the box's 46, where the run drops them. His run's fliers are held up to 16 past the box too, and the edge runs through his DEATH scene. The edge lives in `ascendant/finale/FinaleEdge`.
- **I (the ascended hint; the Task 20 fix).** `hint.ascended` comes only on a throne (off one there are no islands to leap between), to every player of the arena, at least 40 ticks after the line "The sky is free" (`Finale.HINT_AFTER_SKY`).
- **I (the intro's line; the coordinator's decision after the showcase, the Task 28 fix).** His intro line shows only in the full cinematic intro (`CelestialBoss.INTRO_TICKS`): the veterans' and a rush's 40-tick intro would show a line of a dozen words at a readable strength for under a second. His other five lines are unchanged.

The coordinator's decisions on the final integration review (the final fix), binding as the answers above:

- **E (the ceiling in his stage 5; final review I1).** In his ascended form (stage 5, the sky free) the edge's ceiling hold is C + 30 (`FinaleEdge.ASCENDED_CEILING_HOLD`, his flight's ceiling 24 + 6), under his crown at his ceiling (C + 33), not C + 66: a flier perched over his crown was out of every move's reach but the Last Ascension's (spec §2.4: "fliers are hit as well"; the spec's decisions, item 4: answers to fliers in every phase). The line and the gating are the hold's as before. The edge holds only in his ascended form, so there is no other ceiling's hold: final fix 2 removed the C + 66 that `FinaleEdge.ceilingHold` answered for a knight not yet ascended, never applied (final review m2).
- **E and G (no perch over a low giant; final review m1, final fix 2).** On a throne the columns of the gale and the giant grasp's slash reach at least C + 32 (`FinaleMoves.COLUMN_TOP`: the hold, C + 30, and a flier's height), not only his head, so a flier he does not target cannot perch over his crown while he hovers low over a grounded target.
- **G (the columns under the islands; final review I1).** On a throne the columns of his anti-air moves, the gale's and the giant grasp's slash, and their shadows', reach down to the fall rescue's line (C.y − 13) instead of 3 under the floor, so a flier in the gaps under the islands is struck as one over them is. Their warnings are the same outlines on the floor, drawn over the gaps too (final review I1, the coordinator's choice (b); final fix 2): a synced flag on their zones and their shadows' (`Telegraph.throughGaps`, `WarningZone.isThroughGaps`), set only on a throne, makes the client draw their parts over a gap flat at the floor's height, so a flier in a seam's gap or under an island's edge sees them from below. Every zone without the flag is drawn as before. The Codex says it: hiding under the islands does not escape his gale or his grasp.
- **K (the pets at the move; final review M5).** B2b's sweeps spare the roster's tamed animals while a run goes on, and a pet can be in the colosseum (a parrot on a player's shoulder comes down there), so at the Great Rush's move a tamed animal whose owner reached the Zenith follows them to their arrival spot instead of going with the colosseum's sweep. The pets of a player whose move failed go with the sweep, as at a run's end.
