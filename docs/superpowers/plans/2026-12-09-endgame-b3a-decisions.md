# B3a (the Zenith and the knight): coordinator decisions and architecture contract (2026-12-09)

The spec `docs/superpowers/specs/2026-12-09-endgame-b3-final-boss-design.md` is approved by the user (2026-12-09) and is the source of truth. This file fixes what the spec leaves open for **B3a**, the first of B3's two build parts, and sets the architecture the plan must follow. The code maps it rests on are in `scratchpad\b3a\`; read all three fully:
- `codemap_framework.md`: the boss framework;
- `codemap_integration.md`: what a new boss must be added to, and the art pipeline;
- `codemap_zenith.md`: the Trial's runs, the dimensions, the Ascension Altar, flight.

## A. What B3a builds, and what it leaves to B3b

**B3a (spec §4.5, preview 12):**
- The Zenith: dimension, arena template, Zenith Sigil, the start at the Ascension Altar, the run kind, the bound sky, the fall rescue, death and return, the victory flow.
- The First Ascendant as a knight: entity, model, animations, the base kit with the riposte, the four realm phases with their arena changes and signature mechanics, the echoes.
- Everything that joining `BossReference.BOSSES` requires (section F).
- The texts the fight needs (section J).

**Left to B3b:**
- The armour break, the ascended form, the islands breaking, the aerial finale, the Last Ascension.
- His spoken lines and the subtitle line.
- The Codex chapter.
- The Great Rush's last act and its unlock change.
- The bench and balance pass, then a final review.

**Temporary end (spec §4.5):**
- One constant, `FirstAscendant.ENDS_AT_BREAK = true`. While it is true, reaching the 40 % threshold (the start of phase 5) kills him instead of starting a TRANSITION.
- He dies with the normal DEATH scene and his full loot, credited to the player who dealt the blow. The plan picks the cleanest hook (codemap_framework §3).
- A test pins the behaviour, and a comment names B3b as the place that removes it.

## B. The dimension `celestialascent:zenith`

- **Files:** `tools/make_dimensions.py` gets a new `zenith()` like `trial()`: `dimension/zenith.json`, `dimension_type/zenith.json`, `worldgen/biome/zenith.json`.
- **Settings:** the same as the trial: a flat void, `fixed_time` 18000, the Fallen Stars' effects, ambient light about 0.4, a warm biome without precipitation, no spawners, beds and anchors off.
- **Key:** `Travel.ZENITH` next to `Travel.TRIAL`.
- **Starry night:** the Zenith counts as a starry night sky wherever the trial does (`StellarAbilities.underNightSky`, `WeaponAbilities.starrySky`, and any helper codemap_zenith §2 names).
- **Tests:** the GameTest server has no mod dimensions. All Zenith code takes a `ServerLevel` (the run stores its level key), the tests run in the test overworld at far origins, and the real dimension is checked in the showcase.

## C. The arena: one template, `structure/zenith/throne.nbt`

- **Generator:** `tools/make_zenith_arena.py` on `tools/ruins/tpl.Tpl`, as `make_trial_arena.py` does. Only solid blocks are written.
- **Geometry**, relative to the arena centre C (the air block above the floor's centre):
  - **floor:** a disc of radius 30 (61 across), 3 thick. The top layer is Zenith Stone, a new block in `#celestialascent:arena_natural_ground`, so realm edits act on it. The lower layers are Zenith Stone or Zenith Bricks;
  - **islands (planned now, broken in B3b):** the central island is a disc of radius 9 round C. Six outer islands are discs of radius 8 centred at radius 19, at 0°, 60°, … 300° (0° = south, +z), so they reach radius 27. Every other floor column of the disc is a **seam**, except the gate footprints (next bullets). Gaps are 2 blocks centre-to-outer and 3 blocks outer-to-outer; no gap is wider than 3 (spec §1.3);
  - **realm gates:** four arches about 7 high on the rim (radius 28 to 30) at the cardinal points: south, east, north, west. Each gate carries a Zenith Lamp in its realm's colour (south Elements, east Ender, north Stars, west Void); a lamp is lit only while its realm is active (decision E8).
    - The gates' pillar footprints are **not** seams: in B3b they stay and float as ruins after the break.
    - The north gate's arch stands behind the throne, so the throne sits in its frame;
  - **geometry in code:** one pure function `ZenithArena.island(int dx, int dz)` returns the island index 0–6, `GATE` (−3) for a gate footprint, `SEAM` (−1) for a seam, or `OUTSIDE` (−2) beyond the disc. The Python generator uses the same numbers, and a test compares the placed template against the function;
  - **seam look:** seam columns get a slightly cracked variant of Zenith Stone in the top layer, so players can see the planned breaks. Its id is `zenith_seam_stone`; it is a member of the natural-ground tag;
  - **throne:** a dais 7 wide and 5 deep, its top 1 above the floor, at z −24 to −20 on the north island (180°). The throne itself stands on the dais at C + (0, 1, −23). Dais and throne lie inside the island (radius ≤ 26), so they survive the break;
  - **arrival pad** at C + (0, −1, 20) (a floor block) and the **return beacon** at C + (0, 0, 24), both on the south island (0°);
  - **no walls, no barriers, open sky.** No block above the floor within radius 19 except air (the dais starts at radius 20);
  - **clear height:** 56 above the floor for the box.
- **Boss home and spawn:** home = C. He spawns standing on the dais at C + (0, 1, −21), in front of the throne and facing south, and his intro ("he rises from the throne") plays there.
- **Grid:** slot `i` has its centre at x = (i mod 32) × 2048, z = (i div 32) × 2048, floor top y = 100 (C.y = 101), as the trial, in its own dimension. The Trial's slot allocation must become **per arena kind** (decision D2), so a Zenith slot never blocks a colosseum slot.
- **Placement and reuse:** the template is placed fresh at every run start through the trial's placement path, with the same steps: chunks loaded, stale arena-edit records forgotten, the clear pass, force-loading for the run's life.
- **The arena box** (`inside`, the sweep, leaving the area): radius 40 round C, from the floor − 24 to C + 72.
  - The box is per arena kind, carried by `RunArena`; the colosseum's box stays exactly as built.
  - Its bottom lies below the rescue line (floor − 12, decision G), so `TrialFlow.dropTheGone` never sends a falling player home before the rescue catches them.
  - The rescue runs in the player tick, and player ticks run before `ServerTickEvent.Post`, where `TrialFlow` steps the runs (codemap_zenith §5). A test pins both: a player falling below the floor is rescued and stays in the run.
- **New blocks:**
  - `zenith_stone`, `zenith_seam_stone`, `zenith_bricks`;
  - `zenith_lamp` with a property `realm` (elements, ender, stars, void) and `lit`, light 15 when lit, 4 when not;
  - each with a model JSON and textures from a new `tools/art/gen_zenith.py`.
  
  They are not obtainable in survival (no building in the Zenith), drop themselves, and get no EMC (`EmcTests`' no-EMC list).
- **Return Beacon:** the existing `return_beacon` block is reused.

## D. The run kind (the Trial's runs, extended)

1. **`TrialRun.Kind`** { `RUSH`, `ZENITH` }, saved; a save without it loads as RUSH.
   - The Zenith is not a value of `Rush`: that would spread into the trophy block states, the menu buttons, the creative tab and JEI (codemap_zenith §1).
   - `TrialRun.load` today drops a run without a readable `Rush`. It must keep a ZENITH run.
   
   A ZENITH run has:
   - one boss, `first_ascendant`, at the chosen tier;
   - no rush flag: normal loot, normal records, `Progress`, tiers and constellation as for any boss kill;
   - no pause, no best times, no Trial rewards;
   - its altar is the Ascension Altar;
   - what it paid is the Zenith Sigil plus the B2a tier costs.
   
   `TrialRun.rush` is null for a ZENITH run, and every reader of `rush` is guarded (codemap_zenith §1 lists them).
2. **`RunArena`:** a record of the arena's kind (the template id), level key, slot and centre. It replaces the loose `level`/`slot`/`centre` of `TrialRun`; a save with the loose fields loads into one. B3a gives each run exactly one `RunArena`. B3b turns it into one per stage for the Great Rush's last act, and B3a must not build that list. Slot allocation in `TrialRuns` is per arena kind (`colosseum`, `zenith`).
3. **Timings:** a ZENITH run uses the trial's `arrival` (100) and `giveUpWindow` (100), and a `returning` of 400 (20 s, spec §1.5). `TrialTimings` gets a `ZENITH` constant (and the tests' `ZENITH_FAST`).
4. **Flow of a ZENITH run:**
   - **ARRIVING:** 100 ticks; the run's bar reads "The First Ascendant · 5 s".
   - **FIGHT:** he spawns on the dais with the tier and home C; the run stores his UUID and he stores the run's id (decision E9). The run's bar hides during the fight, because his own boss bar shows.
   - **His death:** his DEATH scene plays, and his loot is handed to every participant through the give/owe path at the scene's end (decision H). At his removal the run goes to RETURNING for 400 ticks, then everyone still in the arena goes back to the Ascension Altar.
     - The countdown "Return in 20 s" / "Rückkehr in 20 s" is an action-bar line once a second (spec §1.5). The run's own bar stays hidden in a ZENITH run outside ARRIVING.
     - `TrialFlow.end` discards the items left in an arena. That is harmless here, because his loot is never dropped (decision H).
   - **No pause:** with a one-boss list, `lastBoss()` is already true, so the run never enters PAUSE (codemap_zenith §1).
   - **The run link:** the boss's `rushRun` field is both the run link (the death noted, the stale boss discarded) and the rush's no-loot, no-records flag. A ZENITH run must not set it; he carries his own link (E9). Every place that uses `rushRun` as the link (the death tick, `onBossDeath`, the stale-boss discard) also recognises his `runId`. B3b will need the split for the Great Rush, where he is in a rush too: B3a's helper is `TrialRuns.runOf(CelestialBoss)`, which answers for both links.
   - **No active player left before his death:** FAILED, as the trial's failure: he is discarded (his edits restore), the arena is swept, the slot is freed and the costs are spent.
5. **Shared and unchanged:** death stash, respawn at the run's altar, logout/login returns, stop and crash settling with refunds of what was paid, owed items, the stale-boss discard, leaving the area, the beacon's give-up and the no-building rule all work for ZENITH runs.
   - The places that check "the block is still a Trial Altar" check the run's altar block for its kind: a Trial Altar for RUSH, the Ascension Altar for ZENITH.
   - The places that check "in the trial dimension" check the arena's level, or the trial and Zenith dimensions.
6. **The switch:** `ascension.trialEnabled` does **not** gate the Zenith. The final boss must stay reachable on a server that turns the Trial off.
7. **Never break B2b:** all 1673 tests must pass after every task of this refactor. The refactor tasks come early and alone, and each has a mutation check.

## E. The First Ascendant (knight, phases 1–4)

1. **Identity:**
   - id `first_ascendant`, package `ascendant`, registry class `ascendant/Ascendant.java` (like `abyss/Abyss.java`);
   - EntityType size 0.9 × 3.0;
   - accent colour: pale gold `0xF2D58A`;
   - base health 4000, the other attributes as the Void Sovereign's.
2. **Phases:** thresholds 0.85 / 0.70 / 0.55 / 0.40, stages 1–5 (stage 5 = the ascended form, B3b).
   - Realm changes are TRANSITION scenes of 70 ticks, or 30 with `cinematicScenes` off.
   - Each card's key is `boss.celestialascent.first_ascendant.realm.<elements|ender|stars|void>`: "Realm of the Elements" / "Reich der Elemente", and so on. The intro card shows the epithet as every boss's does.
3. **Moves replace each other per realm** (spec §2.1).
   - The base kit (`crown_combo`, `ascendant_lunge`, `verdict`, `riposte_stance`) has phases 1–4.
   - Each realm's two moves have only their phase.
   - The combo `ascendant_lunge` → `crown_combo` → `verdict` has phases 1–4.
4. **Tier III (earlier moves) is a union for him:**
   - In stage *n* ≤ 3 he draws from stage *n*'s list and the next realm's two moves. Phase 4 gets nothing extra. Signature mechanics and arena changes stay in their own phase.
   - The framework moves the whole list to stage *n* + 1 (`attackPhase()`, codemap_framework G3). Applied to him, that would drop the realm's own moves, and in phase 4 it would pull in the finale.
   - He overrides the public `phaseFor(BossAttack)` and `phaseFor(BossCombo)` (sketch in codemap_framework §2.4), for this boss only, with tests.
   - B2a's general rule and its pinning tests for the other ten bosses stay untouched.
4b. **Skipped stages:** one big hit can cross more than one threshold, and the framework then runs the stage-change hook only for the final stage (codemap_framework, gaps).
   - His realm change therefore goes "from the realm in place to the realm of the new stage": tear down the current realm's arena changes, mechanics and echoes, then set up the new realm. Realms in between are skipped.
   - A hit that crosses 40 % (B3a) ends the fight at once (the temporary end).
   - A test forces a jump from stage 1 to stage 3.
4c. **Per-stage looks beyond stage 3:** the framework's main animation controller clamps to stages 0–2 and `phaseVariant` caps at `_p3`. It has 3 stage textures and `stage2_`/`stage3_` bones (G4).
   - He gets his own mapping through one small, additive, overridable hook in `CelestialBoss` (the default is unchanged): idle and walk per realm phase, `idle_p1`…`idle_p4` and `walk_p1`…`walk_p4`.
   - He uses one texture. His realm look is bone visibility: `gem_<realm>_lit` per realm, shown only in that realm's phase, through the renderer's existing stage-bone path or an equally small hook.
   - B3b extends the same hook for stage 5.
4d. **Accent colour:** `CelestialBoss.ACCENT` is a private map with no entry for him, so he would show white (G12). Add his entry, `0xF2D58A`; this is additive.
    - The map is a `Map.of` that already holds the maximum of 10 pairs, so it becomes `Map.ofEntries`, with the same ten values (codemap_integration §1).
4h. **Other three-stage assumptions** (codemap_integration §4). Each gets an additive, per-boss override; the default stays unchanged for the ten:
    - **The boss bar's notches and gems** come from the static `STAGES`. His bar shows his four thresholds (B3a has five stages; the fifth notch is the break).
    - **Minion counts per stage and stage growth:** his echoes are handled by his own code, and he takes no part in the framework's stage growth.
    - **The art toolkit** (`animkit` `contract.py`/`HEAD_FREE`, `gen_stages.py`, `validate.py`) learns his four realm phases (and stage 5 in B3b) without changing any other boss's output. The plan proves that by regenerating one other boss and checking a byte-identical result, or by a test.
    - **`AttackSurvey`** covers stages 0–2 only, so it would never survey his attacks in phases 3 and 4. It must cover every stage of a boss with more than three.
4e. **One damage-over-time clock:** only the Void Sovereign has one, the private `dotStrike` (G11). Move its gate into a small shared helper (for example `boss/DotGate`) that the Sovereign then uses, with its behaviour and numbers unchanged (its tests prove it). He uses the same helper for the magma patches, the void-hole and rift damage, and the beam afterglow. If moving it proves risky, copy it into his class and say so.
4f. **Helpers that are not `BossMinion`s:** any entity he spawns that can deal damage and is not a `BossMinion` (a lance, a star, a shadow carrier) must be added to `OneShotCap` and to his `isAlly` check (codemap_framework §7).
4g. **Notes for B3b**, not built in B3a: the TRANSITION length is fixed in a private method (G2); `FlyingBoss` is a separate base class (G6); there is no hitbox growth (G5); the scene payload has no free field (G10), so the lines need a new payload or codec and a protocol bump.
5. **Damage:**
   - The typical hit `m` is 22, so R1 is [11, 44], R2 ≤ 55 per attack (ultimate 77), and R3 ≤ 11 a second.
   - Every number is a constant per attack, inside R1–R3, and a test checks R1 and R2 per attack from the constants.
   - **The shadow (phase 4)** repeats one hit's area: the attack's last hit pattern, never all hits of a multi-hit attack. Its damage is that hit's.
   - **In phase 4** each attack's own hits are lowered as needed so that the attack plus its shadow stays within R2. No hit may fall below 11 (R1).
   - The plan lists the numbers. A test checks attack plus shadow ≤ 55 for every attack that can have a shadow.
6. **Riposte (`riposte_stance`):**
   - The active window is 30 ticks with the blade lit.
   - In that window `hurt` from a source with a player attacker (melee, or a projectile's owner) is refused: no damage, no poise, a parry sound. The attacker is recorded once.
   - At the window's end each recorded player within 16 blocks takes the counter, one hit of 36 with knockback, and a slash fx line is drawn from him to the player.
   - It is never chosen twice in a row and never inside a combo.
   - Damage without a player attacker is not refused (environment, his own echoes' friendly fire is impossible anyway).
7. **Signature mechanics** run on their own clocks inside their phase and stop at the phase's end:
   - **Elemental Blade:** 240 ticks per element, in the order frost → tide → storm → magma, starting with frost at the phase start.
   - **Pylons:** the beam every 160 ticks.
   - **Constellation:** every 300 ticks, 6 to 8 stars, warning 60 ticks, then −5 per repetition, never under 40.
   - **Void holes:** a new pattern every 120 ticks, warning 40, open 120.
   
   Per B1 they keep their rhythm on every preset; under Finale they hit harder through the damage multiplier. B2a tier IV lengthens the lingering ones ×1.5: the burning patches, the open holes and the beams' afterglow.
8. **Arena changes per realm** go through `ArenaEdits`, are made at the end of the realm's TRANSITION (phase 1: at the intro's end) and restored at the start of the next TRANSITION.
   - If `ArenaEdits` has no per-phase restore, the plan adds a small, additive one (codemap_framework §5).
   - The gate lamps light with their realm. They are arena edits too: a state change on a protected template block must be allowed for the lamp only. If the framework refuses protected blocks, the lamps go into no protected tag; they are boss edits restored like the rest.
9. **His run link:** a saved field on `FirstAscendant` (not on `CelestialBoss`), `runId`.
   - A First Ascendant whose `runId` names no active run is discarded on join, by the trial's stale-boss path generalised.
   - One summoned with `/summon` has no run and fights anywhere, as other bosses do. The bound sky and the fall rescue are arena features and do not apply outside a Zenith arena.
10. **Echoes:**
    - The existing minion entities, with a synced flag on the entity (an attachment or a data parameter, as codemap_framework §6 shows is cleanest), its realm colour, a lifetime of 400 ticks and half health. They drop nothing (the B2b no-loot path).
    - `BossMinion` has none of these today (G8): the plan adds them additively, active only for an echo.
    - The Void Wraith works only with the Void Sovereign. Its owner is generalised to any `CelestialBoss`, additively, with the Sovereign's behaviour unchanged. If that proves entangled, the plan reports it and the Void echo becomes the Riftling.
    - `MoreAddsTests` asserts that only the Void Sovereign has no minions. It gets him added in whatever form his echoes require. The test's intent stays: no boss loses its adds' tier IV scaling silently.
    - The render is translucent and tinted. If the minion renderers do not share one base, the plan adds one small client hook that every relevant renderer calls; GeckoLib minions get their tint through the renderer's colour.
    - 2 or 3 per realm start, cap 3, tier IV ×1.5 (rounded down: 4).
    - At the end of the realm's phase they vanish without a death and without loot.
11. **Size and the growth:** B3a's model already contains the hidden bones B3b grows (wings, halo, the armour plates that break off), so B3b only adds clips and scaling. The synced scale value and `refreshDimensions` are B3b's.
12. **B1 and B2a:**
    - his `BossReference` row is provisional: the Ascendant set and Stellar weapons, typical hit 22, target 12 000 ticks. B3b measures it;
    - his config section comes from `BOSSES`;
    - tiers, seals, his splitter variant and his trophies (the knight miniature) work as for every boss.

## F. Joining `BOSSES` (spec §3)

- `first_ascendant` joins `BossReference.BOSSES` after `void_sovereign`, with:
  - the provisional row;
  - a `BossDrops` row: the Spark of the First ×1 fixed, Void Aster 2–3 fixed;
  - the constellation "The Crown": +4 maximum health, a gold colour, stars placed where none of the ten overlap;
  - a B2a splitter variant and trophies;
  - a summon entry: Ascension Altar + Zenith Sigil, "in the Zenith";
  - every other per-boss thing codemap_integration §1 lists, so every test that walks `BOSSES` passes.
- **Manual entries** (codemap_integration §1.5 is the checklist):
  - `CelestialBoss.ACCENT` (4d);
  - `BossDrops`, with a Book if the pattern has one;
  - `BossSummons`;
  - `WeaponTagGen.Entities` (the boss tag);
  - `Constellations.ALL`;
  - `Emc.set` for his two items;
  - the EN/DE lang.
  
  Everything else that reads `BOSSES` picks him up on its own.
- **Tests that change when he joins `BOSSES`**, each kept to its intent:
  - `BossReferenceTests` (the ten-id list);
  - `OneShotCapTests` (it would fail on his row until the row exists);
  - `EarlierMovesTests` (it assumes three stages; he gets his own union test, E4);
  - `AscensionItemsTests`, `AscensionProgressTests`;
  - `JeiDataTests` (10 → 11, 11 → 12);
  - `GearScoreTests` (24 → 28 health with The Crown);
  - `GuideTests` (it indexes the last line as the Void Sovereign, and asserts that the Ascension Altar is not a summoning block, which decision I changes);
  - `MoreAddsTests` (E10);
  - `RageTests`: rage below 25 % lies past his temporary end in B3a, so his case is skipped with a reason and B3b restores it.
  
  The plan lists the exact edit of each.
- **The Great Rush in B3a:** one explicit filter in `Rush`'s constructor (`trial/Rush.java`, the bosses' list) leaves him out, and its unlock stays as built. Cost, coins, run length and the Codex text all follow from that list.
  - B3b removes the filter when it builds the Zenith act.
  - `TrialPureTests.rushesAndTheirBosses` pins that the Great Rush still has the ten bosses in B3a.
  - Note for B3b: the Trial's best-time records have no version field, so dropping the old Great Rush times once (spec §3.6) needs a small new mechanism there.
- **Items:**
  - `zenith_sigil`, rare, shaped `T S T / V G V / I S I` (spec §1.1). EMC: what the recipe gives, through the mod's EMC generation.
  - `spark_of_the_first`, epic, with a tooltip line saying it is used for stage V once Evolution 2.0 arrives. EMC 600 000 000, above the Trial Star's 500 000 000.
  - Both get flat item sprites from `gen_zenith.py`.

## G. The bound sky and the fall rescue

- **`ascendant/SkyBinding`**, one class with one idempotent server tick check per player:
  - **bound** = the player is in an active ZENITH run's arena (`inArena`), is not creative or spectator, and the run's boss has not reached stage 5 (or has not spawned yet), and the fight is not over (his death or the return frees the sky, spec §2.5);
  - **bound:** a transient modifier of −1 `ADD_MULTIPLIED_TOTAL` on `NeoForgeMod.CREATIVE_FLIGHT` (a `BooleanAttribute`; this force-disables it without touching the set's own modifier, codemap_zenith §5), `flying` set false with `onUpdateAbilities` when it was true, and the glide stopped. `effects/GroundedEffect` already stops gliding and flying every tick on both sides: reuse its logic (a shared helper) rather than writing a second version. Do not apply the Grounded effect itself: milk would clear it, and its icon means something else;
  - **not bound:** the modifier is removed if present.
  
  The check runs every tick, so leaving by any path (death, return, logout, the run's end) releases at once, and a login never carries the modifier (transient).
- **Messages:** "The First Ascendant binds the sky." / "Der Erste Aufgestiegene bindet den Himmel." in the action bar when binding starts for that player, and again when a glide is stopped, at most once every 40 ticks.
- **Fall rescue (in `zenith/`):** a player in a ZENITH run's arena box, or in the Zenith dimension, whose y is below floor − 12 is moved to the nearest safe floor block of the arena: a 2-high air space on a solid block, searched outward from C, the central island first.
  - The rescue costs `min(maxHealth / 5, health − 1)` as damage of a new damage type `celestialascent:zenith_fall` that bypasses armour, enchantments and effects. It never kills.
  - It triggers far above the void, so it runs before any void damage and the sets' void teleport. The codemap confirms where those trigger.
  - A rescued player is not knocked back again for 10 ticks (no double rescue).
  - Pets and items are not rescued.
- **Not B1 damage:** neither counts as boss damage for R1–R3, and the rescue does not go through `BossTuning`.

## H. Loot and victory in a ZENITH run

- **Loot:** his per-participant loot (`BossDrops`, the B2a tier rewards, his trophy) is handed to each participant through the same give/owe path `TrialRewards` uses: the inventory first, then owed through `PendingItems` and delivered outside the arena, never to the dead. It is not dropped on the floor.
  - The plan finds the loot payout in `CelestialBoss` (codemap_framework, "Death, loot and progress") and adds one small, additive hook, for example `protected void giveLoot(ServerPlayer, ItemStack)`, which by default drops at the feet as today. `FirstAscendant` overrides it while it has a `runId`.
- **Recording and XP:** progress, tiers and the constellation are recorded as for any boss kill. The experience orbs are as for any boss.
- **Participants who died earlier** get nothing; the B1 participant rule plus "alive and in the arena at the payout" applies, as the Trial's.

## I. The start at the Ascension Altar

- **The Ascension Altar station** also becomes a B2a `SummoningBlock` for `first_ascendant` (codemap_zenith §4):
  - **block:** a `StationBlock` subclass that implements `SummoningBlock`, registered through `Stations.register`, so it keeps its block entity type and its floating renderer. It overrides `useItemOn` for the sigil check, as `titans/AltarBlock` does;
  - **selection:** the shared `StationBlockEntity` takes a `TierSelections` and implements `AscensionAltar.Holder`. Old saves still load (a test);
  - **sneak + right-click** on the Ascension Altar cycles the tier with the action-bar text, as at every summoning block. It no longer opens the station menu; that is accepted.
- **A right-click with a Zenith Sigil in the main hand** starts a ZENITH run through `TrialStart`, generalised with a kind. Any other right-click opens the station menu as today.
- **Refusals** (action bar, nothing taken):
  - the starter has not beaten the Void Sovereign;
  - the starter is already in a run;
  - a run at this altar;
  - no free Zenith slot;
  - the template is missing;
  - the tier not unlocked;
  - the cost not met, naming what is missing as B2a does.
- **Who goes:** the starter and every other player within 8 blocks who is alive, not a spectator, not in a run and has beaten the Void Sovereign. Players near the altar who have not beaten it get "Only those who defeated the Void Sovereign may ascend." / DE.
- **Payment:** 1 Zenith Sigil plus `AscensionAltar`'s cost for the tier. The taken stacks are kept for a refund. Creative pays nothing.
- **Tier I only** when tiers are off.

## J. Texts (B3a)

- **EN/DE through `LangGen`/`LangGenDe`**, one method per boss (`firstAscendant()`):
  - name, epithet, the four realm cards;
  - hint lines for the mechanics a player must answer: hold back (riposte), spread out (storm blade), break the rods (pylons), stand in the gaps (constellation), dodge twice (shadow), run against the pull (void grasp);
  - the sky messages;
  - the refusals and the qualification message;
  - the item names and the Spark's tooltip.
- **German numbers:** the B2b rules.
- **No Codex chapter in B3a** (B3b), but the boss appears wherever the Codex lists all bosses, if a test requires it.
- **JEI:** his summon entry, and the sigil's recipe (automatic).

## K. Model and animations

- **The knight:** a humanoid, armoured, crowned, with a long sword and a tattered cape.
  - The pale gold armour has realm-coloured gems on the chest (frost blue, tide teal, storm yellow, magma orange); the gem of the active realm glows.
  - The hidden bones are for B3b (E11).
  - The model and an HD texture are built with the project's rig toolkit; the cleanest humanoid boss script is the template (codemap_integration §3).
- **B3a clips:**
  - `idle` and `walk`, one each per realm phase (four);
  - `intro`: he rises from the throne;
  - the three realm transitions (`phase2`, `phase3`, `phase4`);
  - `death`: the knight's, used by the temporary end; B3b adds the giant's;
  - `stagger`;
  - `attack.<id>` for the 12 knight attacks, each at least as long as its attack;
  - any chain clip the combo needs.
- **Checking:** each clip is checked with the project's preview renders, and the showcase takes in-game shots.

## L. Tests (GameTests; batches `b3a_*`)

- **Far origins:** they come from `TrialTestKit`'s grid. The free grid ids are 33–39, 64, 69 and 81 upward (codemap_zenith §2). The plan assigns each test its own id, and amendments carry collisions forward.

- **Pure tests:** island geometry, timings, costs, damage constants against R1/R2 (with shadows), the tier III union, the move lists per phase, the Great Rush still ten.
- **Saves:** `TrialRun` with kind and `RunArena` (round trip; an old B2b save loads as a RUSH with one arena), his `runId`, the echo flag.
- **The arena:** the template placed at a far origin. Checks: the floor, the islands against `ZenithArena.island`, throne, gates, lamps, the beacon, the pad, clear height.
- **The run with `TrialTimings.ZENITH_FAST`:**
  - start: refusals take nothing, who goes, the qualification;
  - arrival, his spawn on the dais;
  - the bound sky on arrival, released on death, giving up, logout and the run's end;
  - the fall rescue (never kills, lands on the floor);
  - death and respawn at the Ascension Altar;
  - the lost fight;
  - the win: the temporary end at 40 %, loot once, owed items delivered outside;
  - refunds on stop and crash;
  - logout inside;
  - the stale boss discarded.
- **Arena proofs, one per realm, with a player answering the mechanic:** spread against the storm blade; break both pylons' rods; stand in a constellation's gaps; take a shadow's second hit by standing still and dodge it by moving. Plus each realm's arena changes made at its start and restored at the next transition.
- **Attacks:** each attack's windows, telegraphs and damage; the riposte refuses hits and counters each hitter once; the echoes' caps, lifetime, half health and no loot.
- **The B2b suite unchanged.**

## M. Order, closing, rules

- **Order:**
  1. anchors and the BALANCE section;
  2. the run refactor (kind, `RunArena`, per-kind slots, generalised altar and dimension checks), alone;
  3. the dimension, the blocks and the template;
  4. the boss skeleton joining `BOSSES` (with the Great Rush filter, the temporary end and a placeholder model);
  5. the Zenith start and flow, the loot hook;
  6. the bound sky and the fall rescue;
  7. the base kit and the riposte;
  8. the four realms, one task each;
  9. the echoes;
  10. tier III/IV for him;
  11. the model, then the clips (two tasks or more);
  12. the arena proofs;
  13. the end-to-end run tests;
  14. texts and JEI;
  15. showcase in the real Zenith and the gallery;
  16. docs (BALANCE "B3a" section, LANE-GUIDE §3.15);
  17. closing runs.
- **Closing:** the full suite three times in a row, `runData` clean, encodings, the preview jar `2.0.0-preview12` copied to `C:\modwork\ca_feature\preview\` with its version checked.
- **Rules (as B2b):**
  - no new custom network payload and no protocol bump unless the planner proves one is needed;
  - no change to any other boss's balance numbers or to B2a's tier math;
  - additive changes to shared files only;
  - never `git stash`, never `gradlew --stop`, never push, never `sed -i`, never amend;
  - strict UTF-8;
  - commits end with exactly `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Corrections after planning (2026-12-09)

The plan `2026-12-09-endgame-b3a-zenith-knight.md` carries the coordinator's answers to the planner's open questions in its header. Two of them change this file:

- **Decision K, the gems (answer 6):** the list "frost blue, tide teal, storm yellow, magma orange" was an error; those are the Elemental Blade's element colours. The binding version is E4c's: four realm gems `gem_<realm>_lit` (Elements, Ender, Stars, Void) in his crown, in the realm colours of the `Realm` enum, only the active realm's gem lit. The blade's colour shows the current element.
- **The Stars realm's sky (answer 11):** the sky darkens as the spec says, client-side from the synced `CelestialBoss.PHASE`, with no new payload (`ascendant/StarsSky`, `client/ZenithSky`, `SkyRenderer`). The rule "no new payload without proof" (decision M) is kept.
