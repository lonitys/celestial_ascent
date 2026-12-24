# B2b (the boss rush): coordinator decisions and architecture contract (2026-12-06)

The spec, Part B2b (`docs/superpowers/specs/2026-12-04-endgame-b2-ascension-design.md` §3 and the B2b parts of §4), is approved by the user and is the source of truth. This file fixes what the spec leaves open, corrects one premise the code maps disproved, and sets the architecture the plan must follow. The two code maps it rests on: `scratchpad\b2b\codemap_infra.md` and `scratchpad\b2b\codemap_bosses.md` (read both fully).

## A. A premise the code disproved, and the fixes

The spec says (§3, "The arena"): "Every boss mechanic works on it, because they all work on the bench's flat floor today." That is false: the bench fights on a 16×16 stone floor, 1 block thick, inside a barrier box with about 9 blocks of headroom (codemap_bosses §6, "What the bench actually has"). So the arena is designed so that every boss mechanic demonstrably works in it, and a test task proves it per boss:

1. **The floor's top layer is a new block, Trial Stone, in `#celestialascent:arena_natural_ground`** (datagen `BlockTagGen`), so the Frost Titan's freeze and the Magma Titan's cracks act on it. Starstone stays out of that tag. The floor is 3 blocks thick (Void Sovereign: at least 2, full blocks, flat, not abyssal stone).
2. **The Nebula Leviathan gets a fallback for "no void edge"**: today `NebulaLeviathan.breakRim` does nothing when `rimColumns()` is empty. From B2b, with ground at home but no void edge within reach, it opens its nebula rifts (`setRifts`) on a ring of floor tops round home where a rim would be (e.g. the ground tops at radius 14 to 20 from home, spaced like a rim batch), with the same hint line. This also improves its fight anywhere off its sanctum. It is a boss behaviour change: small, additive (LANE-GUIDE §1), with tests in the Stars lane's style and a BALANCE.md note.
3. **Cover for the Sun Herald's supernova**: 8 cover pillars in the arena (see C).
4. **A warm biome without precipitation** (the Tide Titan refuses its water where it would snow).
5. **`fixed_time`** in the dimension type (`setDayTime` and weather setters do nothing in a non-overworld level). The Storm Titan's thunderstorm is a harmless no-op there.
6. **The trial counts as a starry night sky** for `stars/StellarAbilities.underNightSky` and `weapons/WeaponAbilities.starrySky` (it shows the Fallen Stars' sky).

## B. The dimension `celestialascent:trial`

- Made by `tools/make_dimensions.py` (a new `trial()`), like the two existing ones: `dimension/trial.json`, `dimension_type/trial.json`, `worldgen/biome/trial.json`.
- Generator `minecraft:flat`, a void (one air layer or an empty layer list, whichever the 1.21.1 codec accepts), no features, no lakes, no structures; biome `celestialascent:trial`.
- Dimension type: `fixed_time` 18000, `has_skylight` true, `has_ceiling` false, `effects` `celestialascent:fallen_stars` (no client code), `ambient_light` about 0.4 (the arena must be readable), `min_y` 0, `height` 256, `logical_height` 256, natural false, beds and respawn anchors off, raids off, monster spawn light 0.
- Biome: temperature 0.8, downfall 0, `has_precipitation` false, no spawners, no features, no carvers, the Fallen Stars' sky and fog colours.
- Key `Travel.TRIAL` next to `Travel.ABYSS`.
- The GameTest server has no mod dimensions (codemap_infra §10). All trial code takes a `ServerLevel` (the run stores its level key), so tests run it in the test overworld; the real dimension is checked in the dev world / showcase. A GameTest can still check the generated JSON through the server's resource manager.

## C. The arena (one structure template, placed per run)

- `tools/make_trial_arena.py` on `tools/ruins/tpl.Tpl` (or `make_shrines.Builder`) writes `structure/trial/colosseum.nbt`. Only solid blocks are written (the void is air). Checked with `tools/ruins/checks.py` where it applies.
- Geometry, relative to the arena centre C (the air block above the floor's centre):
  - floor: a disc of radius 40 (81 across), 3 thick, top layer Trial Stone, lower layers Trial Stone or Trial Bricks, with decorative inlays that are also in the natural-ground tag or not edited (keep inlays out of radius 18 if they are not natural ground);
  - ring wall: radius 40.5 to 42.5, 8 high, Trial Bricks with Trial Lamps;
  - a barrier ring from the wall's top up to C + 56 on the same radii, so no push or flight throws a player out sideways (the spec: "a ring wall the bosses' push can't throw a player over"); 56 blocks of clear height over the floor (the spec asks at least 48);
  - 8 cover pillars, 3×3, 7 high, Trial Bricks with a lamp top, centred at radius 24 (outside every boss's 3-to-18-block edit rings, inside its 32-block reach);
  - the Return Beacon at C + (0, 0, 36) (south), the arrival pad at C + (0, 0, 30); players arrive facing north;
  - no block above the floor within radius 20 except air.
- Boss home = C for every boss (on the floor, so the Herald's patches, the Sentinel's pylons and the Colossus's pillars centre right; edits reach 32, leash 48).
- Instances on a fixed grid: slot `i` has its centre at x = (i mod 32) × 2048, z = (i div 32) × 2048, floor top y = 100 (so C.y = 101). Slots are reused; the template is placed fresh at every run start (this also repairs anything left over).
- Placement: load every covered chunk with `level.getChunk`, place with `StructureTemplate.placeInWorld` (verify the exact 1.21.1 signature), then force-load the covered chunks for the run's life (`setChunkForced`), released at the run's end.
- New blocks (each with a hand-made model JSON and textures from a new `tools/art/gen_trial.py`): `trial_stone`, `trial_bricks`, `trial_lamp` (light 15), `return_beacon` (in `arena_protected`, an interaction block), `trial_altar` (see G). Arena blocks drop themselves; they are not obtainable in survival (players cannot break blocks in the trial, rule D9) and get no EMC: add them to `EmcTests`' no-EMC list like `ascension_trophy`.

## D. The run: rules and flow

1. **Rushes**: enum `Rush` { TITANS, EMPIRE_ABYSS, STARS, GREAT }. Bosses = `BossReference.BOSSES` filtered by membership, in ladder order (so Empire & Abyss is Sentinel, Colossus, Void Sovereign; Stars is Seraph, Leviathan, Herald; the Great Rush is all of `BOSSES`, ending with the Void Sovereign, and takes B3's boss automatically when B3 adds its row).
2. **Unlock, per player** (the player who opens the menu): TITANS when `Progress.has` all four titans; EMPIRE_ABYSS all three; STARS all three; GREAT when that player has won each of the other three rushes at any tier (`TrialProgress`, see F).
3. **Tier** chosen per run in the menu, from I to the starter's cap: the lowest `AscensionProgress.unlocked(p, boss)` among the rush's bosses; I when `AscensionTier.enabled()` is false.
4. **Cost, paid by the starter** at the start: 1 Ascension Seal per boss of the rush at every tier (I included), plus `tier.splitters()` splitters of each boss of the rush. Creative players pay nothing. Refusal names what is missing (as the B2a final fix does for single summons). The count/take helpers of `AscensionAltar` are private: make the generic ones public (an additive change) or put shared ones in a small helper; do not duplicate them.
5. **Who goes**: the starter and every other player within 8 blocks of the altar in the same level who is alive, not a spectator and not in a run. They are the run's roster; all start active.
6. **One run per altar** at a time; runs are keyed by the altar's `GlobalPos`. Many altars can run at once (one slot each).
7. **Flow** (run phases): `ARRIVING` (teleport, 100 ticks; a vanilla `ServerBossEvent` owned by the run reads "First: Frost Titan · 5 s") → per boss `FIGHT` (spawned at C with its tier, the rush flag and home C; the run's clock starts when the first boss spawns) → the boss dies (`LivingDeathEvent` of a rush boss records the death's game time) and plays its death scene → at its removal (`isRemoved()`), `PAUSE` of 300 ticks (15 s, counted from the removal): every active player below 50 % health is set to 50 % (effects stay), the arena is swept, the run's boss bar reads "Next: Tide Titan · 15 s" counting down → the next boss → after the last boss's removal, `WON`: the rewards are paid at once, the time is recorded, then `RETURNING` for 600 ticks (bar "Return in 30 s"), then every player still in the arena is returned to the altar.
8. **The time** = the last boss's death game time − the first boss's spawn game time (pauses included).
9. **No building in the trial**: in the trial dimension, players not in creative cannot break or place blocks (`BlockEvent.BreakEvent`, `BlockEvent.EntityPlaceEvent`, bucket use). Boss arena edits are unaffected (they are not player actions). This protects the instances; the cover pillars replace self-built cover.
10. **The sweep** (pause start, run end): discard every entity in the arena box (radius 48 round C, from the floor − 8 to C + 64) that is not a player, an `ItemEntity` or an `ExperienceOrb`. The dead boss's own `remove()` already restored its arena edits and discarded its minions.
11. **Death in the trial** (a player in an active run): at `LivingDeathEvent` priority LOWEST, only if not cancelled, the player's whole inventory (every slot, armor and offhand, by index) and XP go into a new player attachment `TrialStash` (`copyOnDeath`), the inventory is cleared and XP set to 0, so nothing drops; the player is out of the run. `PlayerRespawnPositionEvent`: if the stash names the run's altar and that block is still a Trial Altar, the player respawns next to it, else at their normal respawn point. On respawn the stash is put back (same slots where free, else added, else dropped at the feet) and cleared. Works for any `keepInventory` gamerule value.
12. **Leaving**: a run's active player who logs out, changes level by any means, or dies is out. A player who logs out during a run gets a pending return (saved, `UUID → altar GlobalPos`); on next login they are put at the altar (or, if it is gone, at their respawn point). Any player who logs in inside the trial dimension without an active run is sent the same way (covers crashes).
13. **Failure**: when no active player is left while bosses remain, the run has failed: the current boss is discarded (its edits restore), the arena swept, chunks released, the slot freed; the costs are spent; the roster gets a chat line.
14. **The Return Beacon**: right-click once → action bar "Use again to give up the trial" (100-tick window); a second use within the window → that player leaves (returned to the altar, out of the run). During `RETURNING` (after a win) one use returns at once. (The spec's "gives up": it is per player; the run fails only when nobody is left.)
15. **Server stop**: `ServerStoppingEvent` aborts every unfinished run: its current boss is discarded, the starter's paid stacks go into the pending refunds (saved, delivered on next login: added to the inventory, the rest dropped at the feet), every rostered player still in the arena gets a pending return. **Crash**: runs still saved at `ServerStartedEvent` are aborted the same way (refund + returns). A rush boss that joins a level while its run is not active (a chunk reloaded after a crash) is discarded on its next tick (`EntityJoinLevelEvent` + a one-tick `Scheduler.later` discard, so `remove()` restores its edits).
16. **Best times**: per rush and tier, the server's best five (ticks and the winners' names), saved with the world (`TrialRecords`, overworld `SavedData`). A win's chat line gives the time and says when it entered the list.
17. **Config**: `ascension.trialEnabled` (true), EN + `DE:` comments, read like `AscensionTier.enabled()`. False: the altar menu shows the trial as off and the start is refused; runs already going finish.

## E. The rush boss (additive hooks in `CelestialBoss`)

- A saved field `rushRun` (UUID, NBT "RushRun", null outside a rush) with `setRushRun(UUID)` (before `addFreshEntity`), `rushRun()` and `inRush()`.
- A rush boss: always the short (veteran) intro when cinematic scenes are on (`introTicks` gets the forced flag; the spec: "each with its short (veteran) intro"); drops nothing (no loot table roll, no splitters, no trophy, no XP; `shouldDropLoot`/`dropAllDeathLoot` path as `diesWithParent` does); records nothing at its death (no `recordAscension` / `recordWin` / trophy claim, no `Progress.recordKill`, no "defeated" broadcast; the rush records at its end). Armor and weapon resonance (`ArmorStages.onKill`) stays: it is not a drop and the players fought.
- Group health is B1's as is: `participants()` (64-block box) sees exactly the players in the arena; the 2048-block grid keeps instances apart. No participants override.

## F. Progress and rewards at a win

- Paid to every player **active at the win** (in the arena and alive when the last boss died; the spec: "per player who was in the run when it was won"); dead or departed players get nothing.
- **Every win**: for each boss of the rush, `floor(1.5 × tier.splitterReward())` splitters of that boss (II 1, III 3, IV 4, V 6; none at I); coins worth `floor(1.5 × Σ the bosses' mean coin loot)`, computed from `BossDrops.of(type)` (coin drops only, mean = (min + max) / 2 × the coin's unit value), paid with `Coins.give` (fixed, not rolled; shown exactly in the menu). Today: Titans 15 900, Empire & Abyss 2 956 500, Stars 585 000, Great Rush 3 557 400 (the tests compute, never copy, these).
- **First win per rush and tier** (per player, tiers I to V): one rush trophy and one Trial Star.
- **Progress**: for each boss in ladder order, `AscensionRewards.recordWin(p, boss, name, tier)` then `Progress.recordKill(p, boss)` (the spec's §2 rule: `min(own + 1, N + 1)` per boss); no boss trophies, no single-fight splitters.
- **`TrialProgress`**: a new player attachment (`copyOnDeath`, codec like `AscensionProgress`): per rush the highest tier won and a bitmask of first wins per tier.
- **Items**:
  - `trial_star`: rarity EPIC, an EMC value above the Void Heart's (500 000 000), a flat item sprite from `gen_trial.py`;
  - `rush_trophy`: a block (facing, a `TIER` property 1–5, a `RUSH` property of the four rushes), its item carrying tier and rush (the vanilla block-state item component or the block entity data, the planner's choice, kept simple), named "Titans Rush Trophy · Tier III" style; frames bronze II, silver III, gold IV, starlight V as B2a's trophy, and a plain starstone frame for tier I; one emblem model per rush (static models, no GeckoLib); blast resistance 1200 and dropped unconditionally (as the B2a final fix does for the boss trophy); no EMC.

## G. The Trial Altar and its menu

- Block `trial_altar` (facing; obsidian-like strength 50 / 1200; pickaxe; `arena_protected`; drops itself), recipe 4 Ascension Seals, 4 obsidian, 1 lodestone (`S O S / O L O / S O S`). No block entity: runs are keyed by its `GlobalPos`.
- Right-click opens a menu (`CAMenu` without slots, like `QuestMenu`): the initial state goes as menu extra data on `openMenu` (no new custom payload, no protocol bump): trial on/off, a run in progress at this altar, and per rush: unlocked, its condition, the starter's tier cap, the first-win flags per tier, the coin reward, the five best times per tier (ticks and names). Costs and splitter rewards are computed client-side from the rush and tier (pure functions shared with the server).
- The screen: the four rushes (locked ones greyed with their condition), a tier selector (I to the cap), the cost, the rewards (first-win items marked), the best times of the selected tier, a Start button. Start sends a menu button id = `rush.ordinal() × 8 + tier`; the server re-validates everything (on/off, unlock, cap, run at this altar, cost) in `clickMenuButton` and closes the menu on success; a refusal is an action-bar line.
- GUI texture from the art script.

## H. B2a's ritual payment (from the B2a final review)

- The summon sites take the payment at the click and spawn the boss from an in-memory `Scheduler` task 60–80 ticks later: a stop or crash in between loses the seal, the splitters and the offering item.
- B2b's pending-refund store covers it: each site that pays before a delayed spawn (the titan altars, the celestial altars, the throne, the Abyssal Beacon; the pylon pays and spawns in the same tick) records a pending ritual (payer, the stacks taken including the offering, a ritual id) when it pays and clears it when the boss spawns. Leftovers at `ServerStoppingEvent` or found at `ServerStartedEvent` become pending refunds. One late, separate task.

## I. Texts

- Codex chapter `trial`: "The Trial" / "Die Prüfung" (the `ascendant` chapter already owns "Ascension"), after `ascension_tiers`: rushes and unlocks, the altar and costs, the flow and the pause, death and leaving, rewards and best times, the no-building rule. `GuideTests` like `ascensionChapter`.
- JEI: info pages for the Trial Star, the rush trophy and the Trial Altar (its recipe shows by itself).
- All strings EN + DE through `LangGen` / `LangGenDe`; German numbers.

## J. Package and files (the contract; the planner may split further, not merge)

`trial/` (new):
- `Rush` (enum: bosses, unlock rule, cost and reward math as pure functions);
- `TrialConfig` or the reader in `Rush`/`TrialRuns` for `trialEnabled`;
- `TrialDimension` (the key lives in `Travel.TRIAL`; the no-building rule's listeners may live here or in `TrialEvents`);
- `TrialArena` (geometry constants, slot → centre, placement, force-loading, the sweep);
- `TrialRun` (one run: roster, active set, rush, tier, boss index, phase, phase deadline, start tick, death tick, current boss UUID, paid stacks and payer, altar, slot, level key; NBT save/load) and `TrialRuns` (overworld `SavedData`: the runs, slot allocation, the pending returns, the server tick that steps every run; public static `load` for reload tests);
- `TrialTimings` (record: arrival 100, pause 300, returning 600, give-up window 100; `DEFAULT` and a test `FAST`);
- `PendingItems` (overworld `SavedData`: UUID → stacks, delivered at login; used by refunds and by H);
- `TrialStash` (player attachment for D11);
- `TrialEvents` (death, respawn position, respawn, login, logout, level change, server stopping/started, entity join, the no-building rule);
- `TrialProgress` (attachment, F);
- `TrialRecords` (overworld `SavedData`, D16);
- `TrialRewards` (F: what a win pays, the progress calls);
- `TrialItems` (registrations: the arena blocks, the Trial Altar, the Return Beacon, the Trial Star, the rush trophy);
- `TrialAltarBlock`, `TrialAltarMenu`, `ReturnBeaconBlock`, `RushTrophyBlock` (+ item class if needed);
- client: `client/TrialAltarScreen`.

Shared files, additive changes only (LANE-GUIDE §1): `CelestialBoss` (E), `NebulaLeviathan` (A2), `AscensionAltar` (public helpers, H hooks), the summon sites (H), `ModConfig`, `Travel`, `StellarAbilities`, `WeaponAbilities`, `BlockTagGen`, `RecipeGen`, `BlockLootGen`, `BlockStateGen`/`ItemModelGen` as needed, `LangGen`/`LangGenDe`, `GuideChapters`, `CelestialJeiPlugin`, `ClientSetup`, `CelestialAscent` (init list), `EmcTests` (no-EMC list), `Showcase`.

## K. Tests (GameTests; batches `b2b_*`)

- Pure: `Rush` membership and order, unlock rules, caps, costs, rewards (coins computed from `BossDrops`), timings.
- Saves: `TrialRun`/`TrialRuns`, `TrialProgress`, `TrialRecords`, `PendingItems`, `TrialStash`, the rush flag on the boss: round trips; a B2a-era save loads with no runs.
- The arena: the template placed in the test overworld at a far, high origin (e.g. x ≥ 20 000, floor y 150; one origin per test so tests never overlap; chunks force-loaded and released in `finally`): floor, wall, barrier ring, pillars, beacon, clear height.
- **Every boss's mechanics in the arena** (one batch per boss, `b2b_arena_<boss>`): the boss at C with home C forced through its edit attacks with the existing test hooks of its own test class: Frost walls and freeze, Tide water, Storm rods, Magma cracks, Sentinel pylons, Colossus pillars and guards, Void throne crumble and collapse, Seraph pillars, Leviathan rifts (the A2 fallback), Herald sun fire and its rise under the open sky; each asserts the edits (or the effect) happened and restore after removal.
- The run, with `TrialTimings.FAST` and kill shortcuts (`genericKill`): start (validation, payment, roster within 8, slot, teleport), the boss sequence with the short intro, pause heal and sweep, the boss bar, the time, win payout once per rush and tier, records; death with kept inventory and respawn at the altar (`PlayerList.respawn`); logout and login return; leaving the level; failure; give-up through the beacon (two uses); server stop and crash refunds (call the handlers directly; a GameTest cannot stop the server); the no-building rule; the stale rush boss discarded on join; trial off.
- The menu's server side: the extra-data content for a player, and `clickMenuButton` validation (no client in GameTests).
- Hygiene per LANE-GUIDE §6: random-UUID players removed in `finally`, config restored in `finally` and `@AfterBatch`, own batches; everything a test puts in another place cleaned in `finally` (`FailedTestCleanup` sweeps only the test's own area).

## L. Order and closing

- Build order as B2a: pure units → saves → the boss hooks and the Leviathan fallback → dimension, blocks, template → the arena mechanics tests → the run (start, flow, death, leaving, stop, beacon) → rewards, items, records → altar, menu, screen → ritual refunds (H) → texts → showcase → docs → closing runs.
- Docs: BALANCE.md B2b section (these decisions, numbered), LANE-GUIDE §3.14 (the trial API and rules), a note in the spec's §3 that the arena premise was corrected (A).
- Closing: the full suite three times in a row, `runData` clean, encodings, a preview jar `2.0.0-preview10` (preview9 is B2a's final-fix jar), the gallery section, as B2a's Task 24.

## M. Things the plan must not do

- No new custom network payload and no protocol bump unless the planner proves one is needed (then say why in the open questions).
- No change to any boss's balance numbers; no change to B2a's tier math.
- No reuse of `Travel.rememberReturn` (it dies with the player).
- No `git stash`, no `gradlew --stop`, no push, no `sed -i`; commits end with exactly `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

---

## Coordinator decisions on the planner's open questions (2026-12-06)

The base is `957ea80c` (B2a final fix and final fix 2 on top of `af29cb30`; 1528 tests). Final fix 2 added to the B2a code: a transient `trophiesPaid` set and `releaseUnpaidTrophies()` called after the payout in `finishDeath` and from `remove()` only when `shouldDestroy() && lootPending`; `TROPHY_ITEM` is `fireResistant()`.

1. **Trial Star EMC:** 500 000 000 stays (the coordinator's "the Void Heart's" figure was wrong; the Heart is 250 000 000, the Star is worth twice that).
2. **Leviathan hint:** approved: a new key `message.celestialascent.hint.nebula_rifts` for the ring only, EN "Nebula rifts tear open in the floor: keep out of them!", DE "Nebelrisse reißen im Boden auf: bleib ihnen fern!".
3. **Arena blocks:** approved: breakable (hardness 2, blast resistance 1200), no recipe, in the creative tab, protected by the no-building rule.
4. **No-building rule** also over a running arena's box in any level: approved.
5. **Barrier ring** one block thick on the wall's outer ring with the per-degree gap check: approved.
6. **A won run aborted while returning** is not refunded (its rewards were paid at the win): approved.
7. **Boss gaps** (a rush boss gone without a death respawns after `MISSING_TICKS`; an unregistered type counts as beaten): approved; log a warning in both cases.
8. **Task 7's batch names** in the Stars lane's style: approved.
9. **Copied private helpers** in the arena tests: approved (tests only).
10. **26 tasks:** approved.
11. **Template placement: changed.** Before placing the template, a clear pass: every non-air block and every fluid within radius 40.5 of C, from the floor's top + 1 up to C.y + 12, is set to air (with `Block.UPDATE_CLIENTS`, no drops); then the template is placed (it puts the pillars and the beacon back). A test: a stray block at floor + 2 and a water source at floor + 1 placed before the run's placement are gone after it, and the pillars and the beacon stand.
12. **Final-fix names:** fine as planned.
13. **Splits** (`TrialStart`, `TrialFlow`; the trophy item's block-state component): approved.
14. **Spec §4 note:** Task 25 also adds a note under the spec's §4 "Network" that the altar menu uses the menu's extra data and its button clicks (decision G), so no custom payload and no protocol bump.

---

## Amendments after implementation (coordinator, 2026-12-08)

The code as built differs from these decisions where reviews found them wrong or incomplete; BALANCE.md's B2b section (decisions 1-42, Known limits, Final fix) is the authoritative record. The changes to the decisions above:

- **D9 (no building):** wrong as written. A non-creative player may break a block that is a boss's arena edit (`ArenaEditData.isBossPlaced`): the Seraph's crystals, the Storm Titan's rods, the Sentinel's pylon end rods and the Tide Titan's reef are the fights' own counterplay. Placing blocks and bucket items stay refused. (Final integration review, Critical.)
- **D10 (the sweep):** the pause and win sweeps spare the roster's projectiles and pets, players' tridents, vehicles, armor stands and hanging entities; a run's end sweeps everything. The arena box reaches C + 72 (above the barrier top at C + 56).
- **C (arrival):** arrival spots are arcs south of C at radius 30, 33 and 27 (151 spots), each facing C; the pad block is at C + (0, -1, 30), the first player stands at C + (0, 0, 30).
- **E (the rush boss):** the Ender Colossus's guards carry the rush flag in a rush and drop nothing; a Void Sovereign's wraiths in a rush drop nothing.
- **D11 (death):** accessory-mod death drops go into the stash too; a second death merges; the restore is exception-safe and sets XP only if the stash holds some.
- **D7/F (flow and rewards):** the clock starts at the first successful spawn; winners are checked as alive and in the arena when the last boss dies; a win without a winner fails; owed rewards are handed over only outside the arena and never to the dead.
