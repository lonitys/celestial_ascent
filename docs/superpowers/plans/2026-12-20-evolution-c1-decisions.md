# C1 "Stages IV–V": coordinator decisions, amendments and the plan's adaptations (2026-12-20)

The spec `docs/superpowers/specs/2026-12-20-evolution-2-design.md` (approved, `fb8621d0`) is the source of truth for sub-project C. This file settles what it leaves open for **C1**, the first of C's two build parts: sections A to H are the coordinator's decisions, binding; where they and the spec differ, they win, and the plan's header (`docs/superpowers/plans/2026-12-20-evolution-c1-stages.md`) lists each difference as an amendment. Section I records the plan's own adaptations, section J the planner's open questions, and section L, "Corrections after planning", the coordinator's answers to them and the decisions taken after the plan's review: L is binding and wins over J and over any earlier line it changes.

**Base:** `feature/bosses-2` at `fb8621d0` (B3b closed, preview13, 1912 tests). The code facts the decisions cite were taken from the coordinator's code maps (stages, abilities, art) at that base, checked in the code by the planner.

## A. Scope
C1 covers §1 and §2 of the spec, plus §6.2's C1 tests, §6.3's C1 showcase, §6.4's tier bench (goal and floor) and §6.6's C1 row. It ends with preview14.

None of C2 is in C1: no perks, no sockets, no station tabs. The data stays ready for C2 (no `perks`/`sockets` components yet), but nothing in C1 may make C2 harder:
- the `evolution/` package is laid out so that `evolution/perk/` and `evolution/socket/` can sit beside it;
- the gear score's stage-I copy is one function that C2 extends.

## B. Amendments to the spec (list them in the plan header)
1. **Stage IV splitters (§1.2):** the 2 splitters must be **2 of one listed boss**, in one slot, not "any mix". Splitters of different bosses don't stack (their `boss` component differs), and the Imperial Forge (3 slots) and the Sky Altar (2 slots) have no room for two splitter stacks.
   - The recipe's splitter slot takes a `CompoundIngredient` of one `DataComponentIngredient` per listed boss, count 2.
   - JEI cycles the listed bosses' splitters in that slot.
   - The Titan multitool's slot lists the four titans. Titan sword and battleaxe list only their element's titan.
2. **The Ascendant set reuses the lower sets' ability code** (`AscendantAbilities` holds a Titan, Imperial, Stellar and Void instance). The new IV/V abilities of the lower sets (Titan Stride, Primal Force, Afterimage, Imperial Command, Daylight Stars, Supernova, Void Rift, Void Shroud) are gated by the **actual** set, so they never reach an Ascendant wearer.
   - The Ascendant gets only its own: Crown (IV) and Four Seals (V).
   - The recast formulas (blink and dash cooldowns) do apply at the Ascendant's set stage. They are formulas, not new abilities.
3. **The bench's titan rows (§6.4):** from tier II they wear the Titan set and titan sword and battleaxe at the tier's stage. The element is a **neutral** one for the boss: neither its weakness nor its resistance. Weakness multipliers are out of the reference, as in B1. If no fully neutral element exists for a boss, pick the one with the smallest multiplier and say so.
4. **Bench floor (§6.4):** the floor (ratio ≥ 1.0) is checked at tier V, as the spec says. For tiers II–IV the ratio is logged, not checked.
5. **The `first_ascendant` reference row** gains the Ascendant 2-piece bonus (+4 health: 40 → 44), because set attribute bonuses count (B1). Update `BossReference` and `BossReferenceTests` and say why in BALANCE. No other row's gear score changes, since the other 2-piece bonuses are not scored attributes. Verify this in the code and say so.

## C. Architecture
1. **One task raises `MAX_STAGE` to 5 together with everything that breaks without it**: `REQUIRED` (600/1800/4000/8000), the cost lookups, the fixed values per stage, the blink and dash cooldown recasts, the `WeaponAbilities` rows and their clamp `i()`. There is never a commit where stage 4 or 5 reads stage III's costs or values, or a cooldown reaches 0.
2. **`evolution/` split:** the stage logic moves out of `ArmorStages`: stage and resonance, the thresholds, `MAX_STAGE`, the cost tables, the fixed values, and the numerals.
   - `ArmorStages` keeps one-line delegates, so every caller keeps compiling.
   - The component ids `celestialascent:armor_stage` and `celestialascent:resonance` stay, for old saves.
   - Numerals: reuse `AscensionTier.roman(int)`, or move it into `evolution/` and delegate. One helper, not two.
3. **2-piece bonuses:**
   - Add a piece-count helper and a 2-piece hook in `ArmorSets`.
   - Attribute 2-piece bonuses go through `syncBonuses`, so the gear score and the bench see them as they see the full set's.
   - `onTick` must react to changes in the piece count, not only to full-set changes.
   - Mixed sets get both 2-piece bonuses.
4. **Player Fx:** a new server-side sender for player abilities (for example `abilities/PlayerFx` or wherever the map suggests). It reuses `BossFx.prepare` and `BossFxPayload`, with no new payload, and sends to the players tracking the entity and the player themselves.
   - Respect the development guards: no zero-length lines, waves need a horizontal direction, and nothing outside the border.
   - Each effect has a test that would have thrown before the guard.
5. **Boss limits:** one helper decides what "a boss" is for these limits: `instanceof CelestialBoss`, which includes minor bosses and guards.
   - Bosses are never pulled (Void Rift), blinded (Supernova) or fooled by a decoy (Afterimage).
   - Every ability's damage hits bosses through the normal path, so the 8 % per-hit cap applies.
   - Crown's +10 % for allied players goes through `BossCounters.bossHit` so it sits under the cap. It applies to the ally's hits, not the wearer's.
   - Minions are not bosses for these limits; they can be pulled and blinded.
6. **Imperial Command:** a new small allied entity (working name `AlliedSentinel`).
   - It reuses the Sentinel Construct's model and animations through a new `GeoEntityRenderer`, scaled to about 1.2 blocks, with a translucent or tinted look if `client/EchoLook` fits. No new art beyond a tint.
   - It is not `Enemy`; it follows its owner and attacks what attacks the owner, or monsters targeting the owner.
   - It never targets players, gives no loot or XP, is not saved (it is removed on unload and on its owner's logout), and lives 20 s.
   - **Bosses never target it:** add a `canAttack`/`setTarget` guard in `CelestialBoss` that refuses it, as `BossMinion` refuses non-players. This is a shared-file change: keep it minimal and test that every boss refuses it.
   - Boss zone attacks may still hit it.
   - Check the player-side friendly-fire filters (Imperial shockwave, Void dash, weapon arc, starfall) so the owner's own abilities never hit it.
7. **Afterimage:** a decoy `LivingEntity` (not saved, 3 s). Nearby non-boss `Mob`s that target the owner retarget it for its lifetime, through `LivingChangeTargetEvent` or by setting targets each tick, whichever the map shows is reliable. Bosses keep their target.
8. **Void Shroud:**
   - It cancels `LivingDeathEvent` at **HIGH**, sets the health to 30 % of maximum, and gives 3 s of intangibility through the Void set's `invulnerableTo` path. It never applies to `BYPASSES_INVULNERABILITY` damage.
   - A held totem fires first (vanilla order).
   - The 5-minute cooldown is kept per player in the player's persistent data, so it survives logout and restart. This is the one ability with persistence, because otherwise logging out resets it.
   - Test it in a Trial run: the player stays in the run, nothing is stashed, and `rescueUndoneDeaths` is not involved.
9. **Four Seals:**
   - Four seals orbit the player, drawn with the realm seal look as player Fx or a client renderer. No `RealmSeal` entity: they are a state per player plus visuals.
   - Each absorbs one hit in a `LivingIncomingDamageEvent` listener at **LOW**, after the one-shot cap at HIGH. It absorbs at most `capOf(rowOf(src))` for boss-side hits and the full hit otherwise, by lowering the amount, never cancelling.
   - Each seal recharges 30 s after it is spent.
   - Test whether a 0-amount hit still knocks back, and pin the behaviour.
10. **Keys:** Primal Force G (Titan), Imperial Command G (Imperial), Supernova H (Stellar). Each set's existing key use stays. Write the key a set uses into its Codex text.

## D. Values and tuning
1. **Start values** are exactly the spec's §1.3 and §2.2 numbers.
2. **The bench task** runs the full tier bench at stage V and tunes until every boss meets the goal (×1.5) and the floor (≥1.0):
   - only the **stage IV/V values** are tuned: §1.3's armour and weapon numbers, the `WeaponAbilities` IV/V entries, and §2.2's ability numbers if they bear on fight length;
   - **bounds** for tuning: weapons at most +8 damage at stage V, armour at most +6 armour per piece at V;
   - every row must keep rising;
   - if the goal cannot be met inside these bounds, the task stops and reports to the coordinator, with each boss's ratio. Bosses are never changed in C1.
   - The task records the final values and every boss's ratio in BALANCE.
3. **Bench facts:**
   - the bench is not deterministic across contexts, so take the numbers from one full run;
   - give its wall time;
   - the B1 bench (tier I, stage I gear) must be unchanged: rerun it once at the end and compare against BALANCE's last B1 table.

## E. Art
1. **The band approach** (GeckoLib's box UV needs every cube's faces inside the atlas; repacking would move stages I–III):
   - stages I–III are packed exactly as today; the `stage4_`/`stage5_` cubes go in a band below the old atlas;
   - the new bones are created after all existing ones;
   - textures grow in height where needed, and a glowmask stays the same size as its texture (GeckoLib throws otherwise).
   - Stage V's glow uses the existing `AutoGlowingGeoLayer` and `_glowmask`. No new Java is needed for it.
2. **The I–III proof:**
   - **per set (content):** the geo with the new bones removed equals the old geo exactly, the old texture and glowmask region is pixel-identical, and the animation without the new bones is unchanged;
   - **everything else (bytes):** every other file is byte-identical, via an extended B3b hash. Add `tools/art/armor/preview`, `tools/art/preview` and `src/generated` to the hash, and `armor/build_all.py`, `gen_weapons.py` and `runData` to the regen. The tools go in the plan's first art task and live in the repo under `tools/art/` (not only in the scratchpad), so the reviews can run them.
3. **`stage_level` is copied in all five armour scripts.** Fix it once, preferably by moving it into `armorlib` with the scripts calling it, and prove every output byte-identical before any new cube exists.
4. **`StageBones`, `stage_preview` and the one-sided-plane scan** (`tools/art/armor/plane_scan.py`) also learn stages 4–5. The plane scan runs after every set's art.
5. **One task per set** (5 tasks), each with:
   - its IV and V parts (the spec's examples: bigger shoulder plates, crown points, wing roots; each set in its own theme);
   - the stage V glow;
   - renders of every stage, front and back, for the coordinator to look at before the commit (`stage_preview` or `geo_preview`);
   - the content proof and the byte proof.
6. **Weapons:**
   - fix `gen_weapons.py`: the `KeyError` at stage 4 and the `== 3` checks become "stage ≥ 3" where stage III features must stay;
   - draw `_4`/`_5` for all 15 weapons and the titan sword and battleaxe gem layers (4 files);
   - `ItemModelGen.weapons()` loops to 5;
   - stages 1–3 sprites stay byte-identical.
   - One task, with a contact sheet for the coordinator.
7. **The visual check is the coordinator's**, after each art task's renders and after the showcase. The implementer stops at the renders and waits for the coordinator's OK, as B3b's art tasks did, or commits and the coordinator's look follows. State which in each task.

## F. Display
- Numerals I–V everywhere.
- The lang keys `set_stage.<set>.<4,5>` in EN and DE.
- The station shows the next stage's cost.
- JEI: the IV recipes in the set station categories, the V recipes in the Ascension Altar category, and the splitter slot cycling.
- Material tooltips and JEI info rewritten (no "once Evolution 2.0 arrives"). Update the tests that pin the old wording (`ArmorStageTests:73`, `GuideTests:1020,1052`, `AscendantTextTests`' 65-key list).
- Codex EN/DE: the evolution chapter and the weapons evolution section (§1.7), with every number tested against the code, as B3b's Codex task did.

## G. Tests and process
1. Follow the B3b practices:
   - TDD per step;
   - mutations that prove a test bites;
   - `Bosses2Tests.survivalPlayer` for anything with costs or damage;
   - `p.doTick()` for movement;
   - `ArmorSets.onKey(p, k)` to press a key;
   - far grids from **181** up if a test needs one (`TrialTestKit`);
   - `skyAccess` where a test needs the open sky.
2. Give each task its expected new-test count and the running total from **1912**.
3. **The suite:** `./gradlew runGameTestServer`, about 5–6 min. Subsets: `-PtestOnly='<regex>'`, lower-case `batch:name`. Each task runs its subset plus one full run.
4. **Shared files** (LANE-GUIDE §1: `CelestialBoss`, `ArmorSets`, `LangGen`/`LangGenDe`, `GuideChapters`, `BossReference`, `BenchCompat`) get minimal, additive changes, each named in its task.
5. **Docs:**
   - BALANCE gets a C1 section: decisions, tuned values, the bench table, known limits, notes for C2/D/E;
   - LANE-GUIDE gets the stage-4/5 rules and the art band rule;
   - the decisions file in `docs/superpowers/plans/` records the amendments.
   - A final docs task, then the closing task (three full runs, runData, encodings, the commit list, `./gradlew jar -Pmod_version=2.0.0-preview14` copied to `C:\modwork\ca_feature\preview\`).
6. **The showcase task:** every set at IV and V (front and back, day and night for the glow), the 10 abilities, the weapons' sprites and the Codex pages EN/DE. Shots go through the shared showcase lock. The coordinator builds the gallery section from them.

## H. Suggested order (the planner may change it with reasons)
1. `evolution/` split + `MAX_STAGE` 5 core (C.1, C.2).
2. Stage IV/V recipes + JEI (B.1).
3. Display, numerals, tooltips, station cost, text tests (F).
4. 2-piece bonuses + reference row (C.3, B.5).
5. Player Fx sender + boss-limit helper (C.4, C.5).
6. Titan IV/V.
7. Imperial IV/V, including `AlliedSentinel`.
8. Stellar IV/V.
9. Void IV/V, including Void Shroud.
10. Ascendant IV/V, including Four Seals.
11. Art prep: `stage_level` in `armorlib`, `StageBones`/`stage_preview`/plane scan to 5, the proof tools.
12–16. Armour art, one set per task.
17. Weapon sprites.
18. Codex.
19. The bench: floor, titan rows, tuning.
20. Showcase.
21. Docs.
22. Closing.

## I. The plan's adaptations

Where the spec and the decisions are silent, or the code forced a choice. Each task of the plan names the ones it carries; BALANCE's C1 section lists them as its decisions 5 to 26.

- **A1 Order:** the `evolution/` split (Task 2) is its own commit before `MAX_STAGE` 5 (Task 3), with stage III's values unchanged and a test that the ids, values and numerals survive the split. Reason: the split is a pure refactor that the full suite proves; Task 3 then stays the single commit of decision C.1. The suggested order's items 2–3 (recipes and JEI, display) are split by what breaks: recipes, lang `%s` lines and the numerals go into Task 3 (they break without `MAX_STAGE` 5), the JEI/station/tooltip display into Task 4.
- **A2 Numerals:** `evolution/Numerals.roman`; `AscensionTier.roman` delegates (decision C.2's "one helper", moved rather than reused so `evolution/` does not depend on `ascension/`).
- **A3 Tide/storm/magma rows** continue their step (Q5).
- **A4 Floors and caps:** the Ender cooldown's floor 60 and the Void pierce cap 0.5 as named constants (`ENDER_COOLDOWN_FLOOR`, `VOID_PIERCE_CAP`); reason: spec §1.3 says "each has a floor", the code had none named.
- **A5 Recast floors:** blink 20 ticks, dash 13 (one tick above its 12 invulnerable ticks, spec §2.3's "still above").
- **A6 JEI choices:** `StationRecipe.Example` carries every item each slot takes, so every multi-item slot cycles (the titan multitool's "any core" showed one core before). Reason: amendment 1's cycling needs it; one mechanism for all.
- **A7 Tooltip choices** joined by " / " (the station's missing-material line names every listed boss's splitter).
- **A8 The station's next cost:** dimmed ghost items of the next stage's materials in the station's empty slots, a slot's choices taking turns each second, only for a piece whose next step is that station's. Reason: spec §1.7 says "shows what the next stage costs" without a form; ghosts need no new screen space or lang.
- **A9 Material texts:** the splitter and the Trial Star get a tooltip line, the Spark a JEI info page (`AscendantTextTests`' list 65 → 66 keys); "once Evolution 2.0 arrives" goes from the Codex too (`GuideTests` 1019–1021, 1052–1053).
- **A10 Titan 2-piece** = the worn elements' whole level I, idle while the full Titan set is worn (Q1).
- **A11 Elements' touches** in Titan Stride / Primal Force: frost Slowness II 3 s / 4 s, tide push 0.6 / 1.2 (never a boss), storm +1 / +3 added to the magic hit (no lightning damage: two hurts in one tick would meet the target's invulnerable ticks), magma 3 / 5 s of fire. Reason: the spec names "each element's effect" without numbers; these are the level-I/III effects scaled to a 2- and 8-damage strike.
- **A12 Ability damage** is `damageSources().indirectMagic(p, p)`: credited to the player (kills count for resonance and loot), not reduced by armour, through the boss's own hurt (8 % cap).
- **A13 Afterimage:** a violet pillar of light (a pulsing beam) in nebula dust over a lavender ring of void on the ground, via `PlayerFx` (made readable by day after the showcase's first look, which found the planned nebula pillar hard to see: "During execution"; its renderer draws nothing; a player-model copy would need a new renderer and skin handling); it takes no damage and cannot be picked, so neither a monster's blow nor a player's Ender Strike ends it early.
- **A14 Allied sentinel numbers:** 30 health, 4 attack damage, 4 armour, speed 0.3, 1.2 blocks; it refuses every player's damage (one rule covers every player ability, sweep and arrow, decision C.6's friendly-fire check, and also other players' griefing).
- **A15 Supernova's blindness:** Blindness 3 s, the target dropped, and `LivingChangeTargetEvent` cancelled for those 3 s. Reason: vanilla's Blindness does little to a mob's targeting.
- **A16 Void Rift:** pulls non-boss monsters within 5 blocks of its spot at 0.15 a tick (`SafePush`), run by its owner's set tick; one rift per player; a void vortex via `PlayerFx`.
- **A17 Four Seals' look:** synced attachment + render layer (Q6).
- **A18 Crown rules:** any damage another player deals within 8 blocks of a worn Ascendant set at set stage IV+, once however many wear it, never the wearer's own, never on a player, never `BYPASSES_INVULNERABILITY` damage, never a fake player's hit (NeoForge's `FakePlayer`, a machine's: Task 21's review); on a mod boss inside `bossHit` (under the cap), on anything else in a NORMAL `LivingIncomingDamageEvent` listener.
- **A19 Stage V glow:** stage V parts carry glowing texels in the existing `_glowmask`, and `mats.edge_glow` gives a material a lit trim; no Java (decision E.1).
- **A20 The band always starts below the old atlas**, whose height doubles even where free rows were left: the old image is then the new one's top region pixel for pixel, which makes the content proof a plain crop.
- **A21 `StageBones` via `Stages.boneStage`;** stages IV/V show at once (only bosses grow parts in).
- **A22 Previews:** a set's stage sheet has five columns once it has IV/V bones; the titan's stage III variant sheet hides them (stays byte-identical); other sheets show every bone at stage V.
- **A23 Weapon sprites IV/V** (16×16): IV a second glowing edge, guard gems, glowing tips, one more sparkle, stronger tier ornaments; V a bright tip and a glow ring (`Roles.halo`, unused before, now with diagonals); on titan blades in the tinted gem layer.
- **A24 Tooltip line** per piece naming its set's 2-piece bonus (`tooltip.celestialascent.set2.<set>`).
- **A25 Ability classes are `@EventBusSubscriber`s** with static listeners, so the instances `AscendantAbilities` embeds stay plain objects (no double registration).
- **A26 Bench titan rows' armour** wears the same neutral element as their weapons (amendment 3 names the weapons' element only).

## J. Open questions (the planner's; the coordinator's answers are in L)

Each names the planner's recommendation. The coordinator has answered all six: section L (Q1, Q3, Q5, Q6 as recommended; Q2 and Q4 the alternatives).

- **Q1: the Titan 2-piece's scope.** Spec §2.1 lists "frost walk, water breathing, speed, fire resistance". The code's level I of each element (`TitanAbilities.levels`) also has the frost slow on attackers (`onHurt`) and the freeze immunity (with frost walk), and water breathing comes with faster swimming. **Recommendation: yes, the whole level I** (A10): it is one code path (the level-I ability object), splitting it would add a second variant of each element for little gain, and none of these extras is an attribute (the gear score does not change). If no: Task 5's `TitanAbilities.TwoPiece` calls only `tick` (not `onHurt`), and the frost element's freeze immunity needs a flag; `titanTwoPieceGivesItsElementsAtLevelOne` drops two assertions.
- **Q2: the Afterimage and boss minions.** `BossMinion.setTarget` accepts players only (null allowed), so a boss's minions are not lured by the image (they are no bosses, decision C.5 says minions may be pulled and blinded, but it is silent on decoys). **Recommendation: keep it** (no shared-file change; the image still lures every other monster; BALANCE "Known limits" says so). Alternative: a two-line change in `BossMinion.setTarget` to accept an `Afterimage` too (shared file; one more test).
- **Q3: the recast lengthens set stages II and III.** Spec §2.3's ×0.8 a stage gives blink 100/80/64/51/41 and dash 80/64/51/41/33; today's code has blink 100/75/50 and dash 80/60/40. So stages II and III get slightly *longer* cooldowns (blink +5 and +14 ticks, dash +4 and +11). **Recommendation: follow the spec** (its numbers are explicit, and stage V still ends shorter than today's III). Alternative: keep II/III as today and recast only IV/V (blink 40/32 would need a floor check; dash 32/26 stays above 13).
- **Q4: the Crown has no look.** The +10 % is invisible; decision C.4 asks the new abilities to be drawn, but a permanent aura on every allied hit would be noise. **Recommendation: accept** (Codex and tooltip say it; BALANCE "Known limits"). Alternative: a small `PlayerFx` spark on a boosted hit (one line in `AscendantAbilities.crown`, at most once a second per ally).
- **Q5: the tide, storm and magma rows at IV/V.** The spec gives no IV/V values for `TIDE_KNOCKBACK`, `STORM_TARGETS`, `STORM_SHARE`, `MAGMA_SECONDS`; the plan continues each row's step (2.5/3, 5/6, 0.6/0.7, 10/12) as §1.3 says every row does (A3). **Recommendation: accept**; the storm share at 0.7 means a chain bolt deals 70 % of the hit to up to 6 targets, the largest jump. Alternative: storm share capped at 0.5 (one constant, `StageFiveTests.weaponRowsRiseWithTheirFloors` pins it).
- **Q6: the Four Seals' look.** Decision C.9 allows "player Fx or a client renderer". `PlayerFx` effects are short-lived and not re-sent to late trackers, so four permanently orbiting seals would need a resend loop. The plan syncs a 4-bit attachment (`celestialascent:four_seals`, synced only to connections with NeoForge's attachment channel: mock players throw otherwise) and draws the seals in a player render layer; a spent seal flashes via `PlayerFx` (A17). **Recommendation: accept.** It is the one new synced data in C1 (listed for E).

## K. Facts the plan relies on (checked at `fb8621d0`, NeoForge 21.1.219)

- `DataComponentIngredient.of(boolean, Supplier<DataComponentType<T>>, T, ItemLike...)` and `CompoundIngredient.of(Ingredient...)` exist in NeoForge 21.1.219.
- `NetworkRegistry.checkPacket` throws `UnsupportedOperationException` for a payload on a connection without its channel (GameTest mock players): `PlayerFx` checks `hasChannel(BossFxPayload.TYPE)`, the seals' attachment syncs with a `hasChannel(SyncAttachmentsPayload.TYPE)` predicate, which covers updates only: the initial sync asks no predicate, so the attachment exists only while seals are ready (L, R4).
- `LivingFallEvent` fires from `causeFallDamage`; `Mob.setTarget` fires the cancelable `LivingChangeTargetEvent`; `LivingEntity.hurt` still knocks back after a 0-amount hit (`knockback(0.4)` unless `NO_KNOCKBACK`; pinned in `fourSealsAbsorbHits`, where the full set's own knockback resistance then takes it once the armour's attributes are applied); a fresh `ServerPlayer` refuses every hit that does not bypass invulnerability for 60 ticks (`spawnInvulnerableTime`; L, R7); a player who may fly gets no `LivingFallEvent` (the Ascendant set's creative flight); a held totem is checked before `die()` fires `LivingDeathEvent` (the Shroud at HIGH comes after the totem).
- Persistent data is saved under `NeoForgeData`; its `PlayerPersisted` part is copied to a respawned player (`ServerPlayer.restoreFrom`), where the Shroud keeps its time (L, R3; the test reads it back from a saved player tag).
- `TrialEvents.onDeath` runs at LOWEST without `receiveCanceled`, so a Shroud-cancelled death never reaches it.
- Decision B.5: `GearScore` scores damage, attack speed, max health, armour, toughness and protection; only the Ascendant 2-piece (+4 health) is a scored 2-piece bonus; only `first_ascendant`'s row changes (40 → 44).
- Every titan has a fully neutral element in `BossCounters.COUNTERS` (Frost→Tide, Tide→Frost, Storm→Frost, Magma→Tide).

## L. Corrections after planning

The coordinator's answers to the planner's questions (Q1–Q6), the decisions taken after the plan's three reviews (R1–R7) and those taken during execution (R8–R23, "During execution"), binding; the plan (`docs/superpowers/plans/2026-12-20-evolution-c1-stages.md`) carries them, and BALANCE's C1 section lists them.

### The answers

- **Q1 (the Titan 2-piece's scope): yes, the whole level I** (A10 stands): the frost slow on attackers and the freeze immunity included, faster swimming with the water breathing included. No attribute, so the gear score stays the same. Its test hurts the wearer with a zombie's blow and checks the attacker's Slowness II, and checks the water breathing and the swim modifier.
- **Q2 (the Afterimage and boss minions): the alternative.** Spec §2.2 says monsters target the image instead of you; only bosses are exempt, and decision C.5 treats minions as monsters. `BossMinion.setTarget` and `BossMinion.canAttack` accept a player's decoy (`AbilityTargets.decoy`: the Afterimage) besides players and null; `canAttack` too, since vanilla's target goals drop a target it refuses. The boss keeps its own target; a player's allied sentinel is no decoy. One more test (`ImperialStageTests.aBossMinionTakesTheAfterimage`), so 53 new tests and 1965 in all. A shared-file change, named in LANE-GUIDE §3.17.
- **Q3 (the recast lengthens set stages II and III): follow the spec.** Blink 100/80/64/51/41, dash 80/64/51/41/33. BALANCE's C1 section lists the change under "Changed for existing gear": blink 75 → 80 and 50 → 64, dash 60 → 64 and 40 → 51 (the Ascendant set's blink and dash at its set stage too).
- **Q4 (the Crown's look): the alternative.** A boosted hit sends a small gold `PlayerFx` spark at its target, at most once a second per ally (a per-ally game-time stamp). It is drawn at the target but sent under the wearer (the wearer and every player who sees the wearer get it): the client keys effects by owner entity and id, and a boss's own effects are keyed by the boss, so a spark under a boss target could replace one; a fake player is tracked by nobody. It comes from the Crown's one damage listener (`crownFactor` stays a pure query; `crownWearer` names the wearer). No new test: the Crown's test asserts the spark and its rate limit. The showcase's Crown shot uses a second player, a mock `ServerPlayer` as the GameTests make (since Task 21's review a fake player gets no Crown).
- **Q5 (the tide, storm and magma rows at IV/V): accept.** Storm share 0.6/0.7, storm targets 5/6, tide knockback 2.5/3, magma 10/12 s. The bench may tune these only within "every row rising".
- **Q6 (the Four Seals' look): accept** the synced attachment plus the render layer (A17). For E: it is the one new synced data in C1.

### The decisions after the review

- **R1 (bench; decision D.2 extended): a second tuning lever.** The stage IV/V weapon damage may differ per weapon family: titan (sword, battleaxe), imperial, stellar, void, ascendant. In each family the values keep rising (III's +2 < IV < V), V is at most +8, and a later family's sword (battleaxe) at stage V deals at least as much as an earlier family's at stage V (base damage plus bonus; titan < imperial < stellar < void < ascendant). The multitool's mining speed is not tuned. `StageValues.weaponDamage(family, stage)`; the plan lays it out with the spec's +3/+4 in every family and a test of every bound, so the bench task changes only numbers. It searches the per-family values, smallest changes first from the one global value, and reports BLOCKED only if no per-family choice inside these bounds meets the goal (x1.5) and the floor (≥ 1.0) for every row, with every ratio as D.2 says. Its table carries each row's gear-scaling health multiplier, and BALANCE explains the gear scaling Titan gear triggers (a titan sword over the netherite reference raises the Frost and Tide Titans' health about x1.048 from tier II). BLOCKED remains possible.
- **R2: the Stellar 2-piece is idle under the full Stellar set**, as the Titan 2-piece is: the full set's glide and its sneak-to-drop win. The 2-piece's test covers the full set.
- **R3: the Void Shroud's cooldown lives under `Player.PERSISTED_NBT_TAG`** ("PlayerPersisted", inside the persistent data), which NeoForge copies to the respawned player: logout, restart and death all keep it (decision C.8 named logout and restart; a top-level key would be lost on a death).
- **R4: `FOUR_SEALS` exists only while seals are ready**: removed at mask 0 and on unequip. NeoForge's initial attachment sync (login, respawn, a change of dimension) sends every synced attachment a player holds without asking the sync predicate, and a connection without the attachment channel (a GameTest player's) throws on it. Its javadoc, LANE-GUIDE §3.17 and BALANCE's "Notes for E" say why.
- **R5: every armour art task runs its proofs and the full suite before it stops for the coordinator's look**, so the coordinator approves a fully proven state; a change asked for is made in the set script and every proof runs again.
- **R6: no `git checkout --` in a mutation step**, on any file and in any task: a mutation copies the file aside and restores that copy, or patches and reverses in memory.
- **R7: spawn immunity in tests.** A fresh survival test player refuses every hit that does not bypass invulnerability for its first 60 ticks, and no hurt event fires. A shared helper, `Bosses2Tests.hurtable(p)` (the player's light tick 61 times; it fires no `PlayerTickEvent`), added with the first test that needs it; every new test that hurts a player calls it; a header rule says so.

### Decision-level changes from the reviews

- **A boss's minions and `canAttack`** (with Q2): both `BossMinion` methods change, not only `setTarget`.
- **The Four Seals and knockback** (decision C.9's pin): a hit a seal takes whole runs vanilla's hurt on and so knocks back; in play the full Ascendant set's own knockback resistance (0.5 a piece, capped at 1) takes that knockback. The test pins both, with and without the armour's attributes applied.
- **The G key is named the armour's second ability** ("Second Armor Ability", "Zweite Rüstungsfähigkeit"; its id `key.celestialascent.toggle` stays): at set stage V it fires Primal Force and Imperial Command. The Codex's key paragraph says so.
- **The Ender Strike's tooltip shows its cooldown with decimals** (stage V: 4.25 s; the integer division showed 4 s).
- **Datagen's cache is left out of the art byte proof** (`tools/art/proof/hashes.py` prunes `src/generated/resources/.cache`): git-ignored and shipped nowhere, it is rewritten whenever a provider's output changes, so the weapon task's proof would otherwise never match.
- **Every evolving item's stage IV and V recipe is proven**, not a sample (a sweep over the 35 items, titan pieces and titan swords and battleaxes in each element: 53 cases), inside the existing recipe tests.
- **Known limits added to BALANCE**: the Trial's sweeps discard allied sentinels and images at a rush's pause; after a keepInventory respawn, worn set bonuses come back only when a piece changes (pre-existing for full sets). The two limits Q2 and Q4 fixed (minions not lured, the Crown without a look) are gone.

### During execution

The coordinator's decisions taken on the task reviews, binding; BALANCE's C1 section lists them with the numbers.

- **R8 (Task 3's review): the stage ward.** Vanilla caps armour at 30, toughness at 20 and knockback resistance at 1, and every full set reaches the caps by stage III (Stellar, Void and Ascendant at stage I already), so spec §1.3's IV/V armour values give a full set nothing. They stay (they count below the caps, in mixed sets), and stages IV and V also give an uncapped ward: 2 % (IV) and 4 % (V) less incoming damage per worn piece, summed (a full set 8 % and 16 %). `evolution/StageWard` on `LivingIncomingDamageEvent` at NORMAL, players only, skipping damage that bypasses invulnerability and the fixed costs that bypass effects; no attribute, so out of the gear score. Tooltip "Stage ward" / "Stufenschutz". One more test (`StageFiveTests.stageWardShrinksDamageTaken`): 54 new tests, 1966 in all.
- **R9 (Task 3's review): the station warns** when an upgrade would take a piece above stage I back to stage I ("Upgrading resets it to stage I"), since the reset was silent.
- **R10 (Task 5's review): health survives a relog**, and leaving the End: health above the base max is kept in the player's persisted data and restored on the first tick after the set bonuses apply. Ascendant wearers came back with at most 20 health; the bug is older than C1.
- **R11 (Task 6's review): vanilla's and other mods' bosses count for the abilities' limits** (an entity in `celestialascent:bosses`, the Wither and the Ender Dragon, or in `Tags.EntityTypes.BOSSES`): never fooled, pulled, blinded or pushed, since each would take a fight's moves out of its hands. The 8 % cap stays `CelestialBoss`'s own.
- **R12 (Task 7's review): Titan Stride's element touches skip bosses**, which take its 2 damage only: a stride may come every second and would keep a boss slowed or burning. Primal Force keeps its frost and fire on bosses, never its push. Every tide push is horizontal.
- **R13 (Task 7's review): per-player game-time stamps are cleared at logout, and a stamp from a later clock is ignored**, for the Void dash's invulnerability and every set ability's cooldown but the Void Shroud's, which the persisted data keeps (R3) (`armor/PlayerStamps`): one game opens many worlds, and a later clock's stamp locked an ability, or kept a Void wearer invulnerable, in a world with an earlier one.
- **R14 (Task 8's review): one Afterimage every 5 s at most.** The image lasts 3 s and the blink recasts in 51 or 41 ticks at set stages IV and V: without the gap a player could keep monsters and a boss's minions on an image all the time.
- **R15 (Task 10's review): one Void Rift every 5 s at most**, or a rift could stay open all the time (it lasts 2 s, the dash recasts in 41 or 33 ticks).
- **R16 (Task 10's review): the Shroud's 3 s of intangibility let the fixed costs through**: it gives way to `BYPASSES_INVULNERABILITY` and `BYPASSES_EFFECTS`, as the stage ward does.
- **R17 (Task 11's review): a seal absorbs only a hit from another entity**: an attacker, its projectile, or a boss's hazard whose source entity is the boss. Fall, fire, poison, wither, drowning, suffocation, cactus, the wearer's own damage and the fixed costs that bypass effects pass through, and a hit vanilla's hurt cooldown or a raised shield would drop spends no seal.
- **R18 (Task 14's review, the Imperial look): every set's stage V glow is a thin 1-texel line trim** in the set's own glow colour, drawn with the shared trim material in `mats` (`rim_line`, the successor to `rim5`; the Titan set, approved before, has the same 1-texel line on its parts' own faces, `edge_glow`). No thick flat bars. Every stage IV/V part passes the coplanar-face check.
- **R19 (Task 16's review): the Void set's spinning shard ring passes through the crown crystals on purpose.** It is spectral, so the geometry is kept; the showcase looked at it in game.
- **R20 (Task 16's review): the shipped stage I–III leg and boot coplanar pairs stay as they are in C1**, since the spec freezes stages I to III. They are noted for sub-project E (18 pairs, 6 of them exact).
- **R21 (Task 20's review): the Void weapons get +4 / +5 at stages IV / V.** A stage V sword deals 17 and a battleaxe 19, above Imperial and Stellar (16 / 18) and below the Ascendant (18 / 20): the Void set's weapons climb above both. No bench row fights with a Void weapon, so the bench needs no rerun.
- **R22 (Task 22's review): the Void dash's 12 invulnerable ticks let the fixed costs through**, as R16 has the Shroud's do: `VoidAbilities.invulnerableTo` gives way to `BYPASSES_EFFECTS` within the dash's ticks too (the Ascendant set's dash asks the same), and `BYPASSES_INVULNERABILITY` passes as before. Before, a dash timed just before a fall rescue made the rescue's fifth free (and the Void realm's); the hole is older than C1. BALANCE lists it under "Changed for existing gear".
- **R23 (the pre-closing review): `PlayerFx.send` keeps every player ability inside the world border.** It leaves out any part with a spot past the border, and any line with an end past it, before `BossFx.prepare` (`BossFx.insideBorder`'s test; a debug line in development, nothing in production), so no ability checks the border itself: the Crown's spark on a target past the border and Primal Force's fallback bolts threw in development, and an owner standing outside the border had its own spot's parts refused.
- **Readable by day (Task 21's showcase and its review):** every ability's look must read under a bright sky, and the showcase shoots each by day. The first look found three hard to see, so: the Afterimage is a pulsing violet beam in nebula dust over a lavender ring of void (A13); the Void Rift has a dark swirl of void with a rim of twelve short magenta beams over a ring of void, the beams kept only where both their ends lie inside the world border; the Crown's spark is a small crown of five short gold tubes of light and a gold core on the target's head (a rim of light and a beam turn white against the sky, a light tube keeps its colour). LANE-GUIDE §3.10 ("Readable by day") says why each holds.
- **The respawn fix (Task 4's review)** ends the keepInventory limit listed above: `ArmorSets.onRespawn` forgets what a respawned player wore, so its next tick puts every full-set and 2-piece bonus on again (after leaving the End too).
