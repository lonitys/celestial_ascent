# C1 "Stages IV–V" Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build C1 of Celestial Ascent 2.0 (Evolution 2.0, part one): stages IV and V for all five armour sets and all 15 weapons (resonance 4000/8000, stage IV at the set's station with two splitters of one of the set's bosses, stage V at the Ascension Altar with a Spark of the First and a Trial Star), their fixed values and weapon-ability rows, the stage IV/V armour parts with a stage V glow and the weapons' IV/V sprites, set bonuses 2.0 (a 2-piece bonus per set and two new full-set abilities per set at set stages IV and V), the display and Codex texts, the tier bench's goal and floor checked at stage V, the showcase, and preview14.

**Architecture:** The stage logic moves out of `ArmorStages` into a new `evolution/` package (`Stages`, `Resonance`, `EvolutionCosts`, `StageValues`, `Numerals`); `ArmorStages` keeps one-line delegates, so every caller compiles unchanged and the component ids stay. One task then raises `MAX_STAGE` to 5 with everything that would otherwise break. Set bonuses 2.0 add a piece-count hook beside the full-set dispatch in `ArmorSets`; the ten new abilities live in each set's ability class, gated by the **actual** worn set, and share two small helpers: `armor/PlayerFx` (Fx 2.0 for player abilities over the existing `BossFxPayload`) and `armor/AbilityTargets` (what a boss is for the limits, what a player's own ally is). The armour art packs stage I–III exactly as today and puts the stage IV/V cubes in a band below the old atlas; every art task proves stages I–III unchanged per set (content) and every other file byte-identical (hashes), with tools that live in `tools/art/`.

**Tech Stack:** NeoForge 21.1.219 (Minecraft 1.21.1), GeckoLib 4.9.3, Java 21, vanilla GameTest (no JUnit; "pure" tests are GameTests that spawn nothing), JEI (compat), Python 3 art tools (`tools/art/`: numpy, Pillow).

---

**Spec:** `docs/superpowers/specs/2026-12-20-evolution-2-design.md` (commit `fb8621d0`), C1's parts: §1, §2, and §6.2 (C1 tests), §6.3 (C1 showcase), §6.4 (the tier bench's goal and floor), §6.6 (C1 row). C2 (perks, sockets, the station's tabs) is out of scope.
**Decisions (binding):** `docs/superpowers/plans/2026-12-20-evolution-c1-decisions.md` (the coordinator's decisions A to H, with this plan's adaptations). Where they and the spec differ, the decisions win; the amendments are listed below.
**Code maps:** `C:\Users\thesk\AppData\Local\Temp\claude\60eb67a2ef544695\5ce1c9a8-253e-414c-a81f-e4fc326e3965\scratchpad\c1\maps\stages.md`, `abilities.md`, `art.md` (written at `fb8621d0`; the abilities map's line numbers inside the ability classes are off, the plan's are checked).
**Planner's notes:** `C:\Users\thesk\AppData\Local\Temp\claude\60eb67a2ef544695\5ce1c9a8-253e-414c-a81f-e4fc326e3965\scratchpad\c1\planner_notes.md` (the questions Q1–Q6, answered in `answers.md` beside it, and the adaptations with their reasons).
**Worktree:** `C:\modwork\ca_feature\bosses2`, branch `feature/bosses-2`.
**Base:** `fb8621d0` (B3b closed, preview13, the Evolution 2.0 spec committed), 1912 GameTests (`All 1912 required tests passed :)`).
**This plan's file in the repo:** `docs/superpowers/plans/2026-12-20-evolution-c1-stages.md` (the coordinator commits it with the decisions file before Task 1).

Paths below are relative to the worktree. `J/` = `src/main/java/com/celestialascent/`, `T/` = `J/test/` (all GameTests live there), `E/` = `J/evolution/` (C1's new package), `A/` = `tools/art/`, `AR/` = `tools/art/armor/`, `S\` = `C:\Users\thesk\AppData\Local\Temp\claude\60eb67a2ef544695\5ce1c9a8-253e-414c-a81f-e4fc326e3965\scratchpad\c1\` (Git Bash: `/c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/`). Every path in a task's commands is written out in full.

## Amendments to the spec (decisions §B)

1. **Stage IV's splitters are 2 of one listed boss, in one slot** (spec §1.2 said "any mix"). Splitters of different bosses do not stack, and the Imperial Forge (3 slots) and the Sky Altar (2 slots) have no room for two splitter stacks. The recipe's splitter slot takes a `CompoundIngredient` of one `DataComponentIngredient` per listed boss, count 2; JEI cycles the listed bosses' splitters in that slot. The titan multitool's slot lists the four titans; titan swords and battleaxes list only their element's titan.
2. **The Ascendant set reuses the lower sets' ability code** (`AscendantAbilities` holds a Titan, Imperial, Stellar and Void instance). The lower sets' new IV/V abilities (Titan Stride, Primal Force, Afterimage, Imperial Command, Daylight Stars, Supernova, Void Rift, Void Shroud) are gated by the **actual** worn set, so they never reach an Ascendant wearer. The Ascendant gets only its own: Crown (IV) and Four Seals (V). The recast formulas (blink and dash cooldowns) do apply at the Ascendant's set stage: they are formulas, not new abilities.
3. **The bench's titan rows** (spec §6.4): from tier II on they wear the Titan set and titan sword and battleaxe at the tier's stage, in an element **neutral** for the boss (neither its weakness nor its resistance): Frost Titan → Tide, Tide Titan → Frost, Storm Titan → Frost, Magma Titan → Tide. Every titan has a fully neutral element (`BossCounters.COUNTERS`). Weakness multipliers stay out of the reference, as in B1.
4. **The bench floor** (ratio ≥ 1.0) is checked at tier V, as the spec says; for tiers II–IV the ratio is logged, not checked.
5. **The `first_ascendant` reference row gains the Ascendant 2-piece bonus** (+4 health: 40 → 44), because set attribute bonuses count (B1). `BossReference` and `BossReferenceTests` change, BALANCE says why. No other row's gear score changes: the other 2-piece bonuses are no scored attributes (Imperial reach; Titan, Stellar and Void are abilities), checked in Task 5 Step 1.

The plan's own adaptations (where the spec and the decisions are silent, or the code forced a choice) are numbered A1 to A26 in the decisions file and in the planner's notes; each task names the ones it carries. The coordinator's answers to Q1–Q6 (`S\answers.md`; the questions in `planner_notes.md`) are folded in: Q1, Q3, Q5, Q6 as recommended; Q2 and Q4 the alternatives (Tasks 8, 11).

### The coordinator's answers and decisions after the review (binding; the decisions file's "Corrections after planning")

- **Q1:** the Titan 2-piece is the worn elements' whole level I, the frost slow on attackers and freeze immunity, water breathing with faster swimming included; no attribute, so the gear score stays (Task 5).
- **Q2:** a boss's minions take the Afterimage: `BossMinion.setTarget` and `canAttack` accept a player's decoy; their boss ignores it (Task 8, its own test; a shared-file change, LANE-GUIDE §3.17).
- **Q3:** the recast follows the spec, stages II and III too (blink 75 → 80, 50 → 64; dash 60 → 64, 40 → 51); BALANCE lists it under "Changed for existing gear" (Tasks 1, 3).
- **Q4:** a boosted Crown hit sends a small gold `PlayerFx` spark at its target, at most once a second per ally (Task 11; the showcase's Crown shot needs a second player, Task 21).
- **Q5:** the tide, storm and magma rows continue their step (Task 3; Task 20 may tune them only within "every row rising").
- **Q6:** the Four Seals' synced attachment plus the render layer (Task 11); the one new synced data in C1.
- **R1 (decision D.2 extended):** the stage IV/V weapon damage may differ per weapon family (titan: sword and battleaxe; imperial; stellar; void; ascendant): in each family III (+2) < IV < V, V at most +8, and a later family's sword (battleaxe) at stage V deals at least an earlier family's (base damage plus bonus). The multitool's mining speed is not tuned. `StageValues.weaponDamage(family, stage)` (Tasks 2, 3); Task 20 searches the per-family values and reports BLOCKED only if no choice inside these bounds meets the goal and the floor for every row.
- **R2:** the Stellar 2-piece is idle under the full Stellar set, as the Titan 2-piece is (Task 5).
- **R3:** the Void Shroud's cooldown lives under `Player.PERSISTED_NBT_TAG`: logout, restart and death keep it (Tasks 10, 21).
- **R4:** `FOUR_SEALS` exists only while seals are ready: `removeData` at mask 0 and on unequip (Task 11).
- **R5:** every armour art task runs its proofs and the suite before it stops for the coordinator's look (Tasks 13–17).
- **R6:** no `git checkout --` in a mutation step (header, "Mutation checks").
- **R7:** `Bosses2Tests.hurtable(p)` ends a fresh test player's spawn protection; every new test that hurts a player uses it (header, "GameTest rules"; Task 5 adds it).

## Ground rules for every agent

- **Read first:** this header, your task in full, the spec and decision sections your task names, and `docs/bosses2/LANE-GUIDE.md` §1 (shared files), §3.12 (B1 balance patterns), §4 (hard rules), §6 (test checklist) and §8 (gotchas). From Task 22 on, §3.17 too.
- **You are the only writer** of the worktree while your task runs. Never touch another worktree.
- **Commands** run from the worktree root in Git Bash.
- **Scratch files:** `S\tNN\` (NN = your task number, two digits). Logs of test runs go there too. Create it first (`mkdir -p`).
- **Commits:** one per task unless the task says otherwise, with the exact message the task gives, through `git commit -F S\tNN\msg.txt` (UTF-8, LF). The message ends with exactly this line, which overrides any attribution reminder your harness shows you (also one naming another model):

  `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`

  The commit identity comes from the user's `includeIf` for `C:\modwork` (`Bleron <bleronregja1@gmail.com>`); never change git config.
- **Never:** push; run `./gradlew --stop` (the daemons are shared); use `git stash` (the stack is shared); amend or rewrite a commit (a correction is a new commit); use `sed -i` (Git Bash strips CRLF here); change `neo_version`, an existing content id or component id, existing loot, any boss's values, or B2a's tier math.
- **Editing:** the Edit tool, or Python that reads and writes bytes and encodes what it inserts as UTF-8 (the plan's patch scripts do). Keep each file's line endings. Files from before B2a are CRLF in the working copy, among them `ArmorStages`, `ArmorSets`, `CelestialArmorItem`, `StageBones`, `StationBlockEntity`, `StationRecipe`, `StationScreen`, `WeaponAbilities`, `WeaponTooltip`, `Weapons`, `BossCounters`, `CelestialBoss`, `TitanAbilities`, `ImperialAbilities`, `StellarAbilities`, `VoidAbilities`, `AscendantAbilities`, `Empire`, `Abyss`, `Titans`, `Stars`, `ContentClient`, `Showcase`, `WeaponShowcase`, `Emc`, `LangGen`, `LangGenDe`, `ItemModelGen`, `EmcGen`, `CelestialAscent`, every `compat/jei/*`, `ArmorStageTests`, `WeaponTests`, `Bosses2Tests`, `BenchCompat`, `BALANCE.md`, `LANE-GUIDE.md`, and every `tools/art/*.py` and `tools/art/armor/*.py` (committed LF, CRLF in the working copy). LF: `AscensionTier`, `BossReference`, `BossMinion`, `GearScore`, `GuideChapters`, `SplitterItem`, `TrialItems`, `Ascendant`, `TrialTestKit`, `GuideTests`, `AscendantTextTests`, `AscensionBenchTests`, `BossReferenceTests`, `GearScoreTests`, and every file created by B2a or later. **New files are LF.** `git ls-files --eol <file>` tells. Check endings with Python byte counts (`b.count(b'\r\n')` against `b.count(b'\n')`), never with `grep -c $'\r$'` (Git Bash's grep strips the CR).
- **Strict UTF-8:** every touched text file must strict-decode as UTF-8 before the commit (the encodings check below).
- **Shared files take small, additive changes only** (LANE-GUIDE §1): `CelestialBoss`, `BossMinion`, `ArmorSets`, `LangGen`, `LangGenDe`, `GuideChapters`, `BossReference`, `BenchCompat`, `compat/jei/*`, `ContentClient`, `Showcase`, the stations, the tests of other parts. Each task names its shared-file changes. Default behaviour stays exactly as built for every boss, every rush and every existing item at stages I–III, except where the spec or the coordinator's answers change it (the recast cooldowns of set stages II and III, Task 3; a boss's minions taking a player's Afterimage, Task 8; the G key's name, the armour's second ability, Task 19; the Ender Strike's tooltip cooldown with its decimals, Task 3).
- **Tests:** the full suite is `./gradlew runGameTestServer` (about 5–6 minutes); look for `All <n> required tests passed :)`. Each task gives the expected count. A subset: `./gradlew runGameTestServer -PtestOnly='<regex>'` (a regex on `batch:name`, names in lower case, quoted in single quotes; `test/TestFilter`). Each task runs its subset, then one full run. If an unrelated test fails, read the FIRST failure in the log and rerun the suite once; the known flakes are `trackinglaserruns` and `afailedtestcleansupafteritself`. Report the passing count. The bench (`-Pbench`, batches `bench_*`) runs only in Task 20.
- **GameTest rules:** `@GameTestHolder(CelestialAscent.MODID)`, `@PrefixGameTestTemplate(false)`, `template = CoreTests.FLOOR`. Anything with costs or damage uses `Bosses2Tests.survivalPlayer(h, rel)` (the mock player reports creative, which auras, the one-shot cap and boss targeting skip); a fresh survival player refuses every hit that does not bypass invulnerability for its first 60 ticks (`ServerPlayer.spawnInvulnerableTime`; LANE-GUIDE §8), and then no hurt event fires: every test that hurts a player calls `Bosses2Tests.hurtable(p)` right after making it (Task 5 adds it: the player's light tick 61 times, which fires no `PlayerTickEvent`; the coordinator's decision R7); `CoreTests.removePlayers` or `CoreTests.cleanUp` removes every player a test made. Tick callbacks are registered at setup as one flat schedule, never from inside a callback (LANE-GUIDE §8). Mock players never tick by themselves: `p.doTick()` fires `PlayerTickEvent` (and so `ArmorSets.onTick`); a key press is `ArmorSets.onKey(p, k)` (0 = H, 1 = G). Tests whose players stand near each other or near another test's (auras: Crown) have a batch of their own (`c1_*`, the task names it). A test that needs far ground uses `TrialTestKit.grid(k)` with ids from **181** (table below); everything put outside the test's own area is cleaned in `TrialTestKit.afterTest`. A test that needs the open sky has `skyAccess = true` with a javadoc saying why (vanilla puts a barrier ceiling over a template).
- **Mutation checks:** each task's "Mutation checks" step breaks the change as it says, runs the named tests, sees them fail with the message given, and restores the code; report each. Restore by undoing the edit, by copying the file aside first and back, or by a patch reversed in memory; never with `git checkout --` (it throws away the file's uncommitted state, approved art among it: the coordinator's decision R6).
- **Datagen:** lang (EN and DE), the Codex, item models go through datagen. After `./gradlew runData`, `git status --short` must show only the files the task lists. `LangGenDe.addTranslations` throws in runData on a missing German key, a different `%` count, or an orphan.
- **German numbers by medium:** a decimal comma and a space before % in lang and Codex text only (`0,5`, `10 %`, `2,55 s`); a thousands dot is German too (`4.000`); config comments and Java write a dot.
- **No process references in code:** comments and javadocs never say "Task N", "C1 Task", "the plan" or "for now"; they say what the code does and why. Docs (BALANCE, LANE-GUIDE) may name tasks.
- **Fx 2.0 guards** (LANE-GUIDE §3.10): no zero-length line (a tube, bolt, arc or beam with from == to), every wave or wall has a horizontal direction, nothing outside the world border. `BossFx.prepare` throws on each in development, so every new ability's effects are exercised by a GameTest (`PlayerFx.sent()` reads what was sent).
- **Art (Tasks 12 to 18):** the cube geometry in Tasks 13–17 and the sprite rules in Task 18 are a working baseline that the planner ran in a scratch copy (validate 0 errors and 0 warnings, the stage proof OK, the plane scan clean; the numbers are in each task). You may refine shapes and colours as long as every bone name and prefix, every proof and every check stays as written; the checks are the contract. The armour tasks run every proof and the full suite first, then stop at the renders and wait for the coordinator's look before their commit (decision E.7; the coordinator's decision R5: the look approves a fully proven state); a change the coordinator asks for is made in the set script `tools/art/armor/<set>_armor.py` (the task's patch script is only the first draft), and the proofs and the suite run again. The weapon task commits and the coordinator's look follows. Tasks 13–17 go to the strongest implementer with a generous budget.
- **The plan's code is a strong draft, reviewed against the code at `fb8621d0` and the earlier tasks' code as written here, but not compiled** (the art scripts and patch scripts were run in a scratch copy). If the real code differs (a name, a signature, a line moved by an earlier task), adapt minimally to the plan's intent and say so in your report. If the plan's intent looks wrong or conflicts with the spec or the decisions, stop and report NEEDS_CONTEXT.
- **Never undo an earlier task's review fix**; merge instead of overwriting.
- **The showcase** (client) runs only in Task 21, through the shared lock (`bash /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/tools/fairlock.sh wait c1 <log>`, then `release c1`; copy `run/devworld` to `run/saves/devworld` first; kill every waiter and runner you started before you report).

### The encodings check (every task, before the commit)

Task 1 copies B3b's tool to `S\tools\encodings.py` (it is unchanged: strict UTF-8, no BOM, no U+FFFD, one line ending per file, committed blobs without CR).

```bash
git diff --name-only HEAD > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/tNN/touched.txt
git ls-files --others --exclude-standard >> /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/tNN/touched.txt
python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/tools/encodings.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/tNN/touched.txt
```

Expected: `<n> text files: strict UTF-8, no BOM, no U+FFFD, no mixed line endings; committed blobs without CR: <m>` and no line starting `BAD`. "Encodings check (header), with `tNN`" in a task means this, with the task's number for `NN`.

### The art proofs (every art task, Tasks 12 to 18)

Task 12 creates the tools in the repo, so the reviews can run them:
- `tools/art/proof/hashes.py OUT`: sha256 of every file under `src/main/resources/assets/celestialascent`, `src/generated/resources` (but datagen's own git-ignored `.cache`, rewritten whenever a provider's output changes), `tools/art/bosses/preview`, `tools/art/titans/preview`, `tools/art/timings`, `tools/art/armor/preview` and `tools/art/preview`, sorted by path (B3b's E4h hash with C1's three more folders).
- `tools/art/proof/regen_all.sh`: every boss and minion script of the bosses family and `gen_stages`, the titans' `build_all.py --no-preview`, the armour's `build_all.py` (assets, previews, validate), and `gen_weapons.py`; one `exit N` line each (16 when all pass). `./gradlew runData` runs after it.
- `tools/art/armor/stage_proof.py BASE [set ...]`: the per-set content proof against `git show BASE:<path>` (the geo without its stage IV/V bones and with its old texture height equals the old geo exactly; the animation without them equals the old one; every texture and glowmask's old region is pixel-identical and nothing lies below it outside the IV/V cubes' footprints).
- `tools/art/armor/plane_scan.py`: the one-sided-plane scan (every zero-thickness cube's two faces painted alike), run after every set's art.

An art task hashes before it changes anything, regenerates everything after, runs runData, hashes again and diffs: only the files the task names may differ. If anything else differs, stop and report it.

## Far-origin grid ids

B3b's ids end at 180 (`K_OVER_GAPS = 179`, `K_LOW_GIANT = 180`, `T/TrialTestKit.java:419`). The task that writes the test adds its constant to `T/TrialTestKit.java` (LF).

| Id | Constant | Task | Test |
|---|---|---|---|
| 181 | `K_C1_SHROUD_RUN` | 10 | `VoidStageTests.voidShroudKeepsAPlayerInTheirRun` |

Every other C1 test stands on `CoreTests.FLOOR`.

## The C1 numbers (spec §1.3, §2.2, decisions §D; the bench may tune only the IV/V values, Task 20)

| What | I | II | III | IV | V |
|---|---|---|---|---|---|
| Resonance for the next stage (`Stages.required`) | 600 | 1800 | 4000 | 8000 | — |
| Armour per piece: armour / toughness / knockback res. (`StageValues`) | 0 / 0 / 0 | +1 / +0.5 / 0 | +2 / +1 / +0.05 | +3 / +1.5 / +0.10 | +4 / +2 / +0.15 |
| Weapons (swords, battleaxes): damage (`StageValues.weaponDamage(family, stage)`, per weapon family; the start values for every family, IV/V tunable per family: R1) | 0 | +1 | +2 | +3 | +4 |
| Multitool mining speed | 0 | +1 | +2 | +3 | +4 |
| `FROST_TICKS` / `TIDE_KNOCKBACK` / `STORM_TARGETS` / `STORM_SHARE` / `MAGMA_SECONDS` | 60 / 1 / 2 / 0.3 / 4 | 80 / 1.5 / 3 / 0.4 / 6 | 100 / 2 / 4 / 0.5 / 8 | 120 / 2.5 / 5 / 0.6 / 10 | 140 / 3 / 6 / 0.7 / 12 |
| `ENDER_RANGE` / `ENDER_COOLDOWN` (floor 60) / `STAR_DAMAGE` | 6 / 160 / 4 | 8 / 140 / 6 | 10 / 120 / 8 | 12 / 100 / 10 | 14 / 85 / 12 |
| `VOID_PIERCE` (cap 0.5) / `VOID_HEAL` / `ORE_RADIUS` | 0.2 / 0.05 / 5 | 0.3 / 0.08 / 7 | 0.4 / 0.12 / 9 | 0.45 / 0.14 / 10 | 0.5 / 0.16 / 11 |
| Imperial blink: range / cooldown (×0.8 a stage, floor 20) | 12 / 100 | 16 / 80 | 20 / 64 | 24 / 51 | 28 / 41 |
| Void dash cooldown (×0.8 a stage, floor 13: above its 12 invulnerable ticks) | 80 | 64 | 51 | 41 | 33 |

The tide, storm and magma rows have no IV/V values in the spec; they continue their step, as §1.3 says every row does (adaptation A3, the coordinator's answer Q5). The blink and dash rows change stages II and III too (spec §2.3, answer Q3: blink 75 → 80, 50 → 64; dash 60 → 64, 40 → 51), listed in BALANCE under "Changed for existing gear".

**Costs** (spec §1.2 with amendment 1; `EvolutionCosts`):

| Set | II, III (as today) | IV: station, slots in order | V: the Ascension Altar, slots in order |
|---|---|---|---|
| Titan armour, titan sword and battleaxe (element e) | Titan Forge: core(e) + 3 shards; 2 core(e) + 6 shards | Titan Forge: 2 splitters of e's titan, 2 core(e) | Spark, Trial Star, 2 core(e) |
| Titan multitool | Titan Forge: any core + 3 shards; 2 any + 6 | Titan Forge: 2 splitters of any one titan, 2 any core | Spark, Trial Star, 2 any core |
| Imperial | Imperial Forge (as today) | Imperial Forge: 2 splitters (Sentinel Construct or Ender Colossus), Colossus Core, 3 Imperial Plating | Spark, Trial Star, Colossus Core |
| Stellar | Sky Altar, night (as today) | Sky Altar, night: 2 splitters (Astral Seraph, Nebula Leviathan or Sun Herald), Star Core | Spark, Trial Star, Star Core |
| Void | Void Infuser (as today) | Void Infuser: 2 splitters (Void Sovereign), Primordial Core | Spark, Trial Star, Primordial Core |
| Ascendant | Ascension Altar (as today) | Ascension Altar: 2 splitters (First Ascendant), Primordial Core, Star Core | Spark, Trial Star, Dragon Heart |

**The new set abilities** (spec §2.2; precisions where the spec is silent are adaptations A10–A17):

| Set | 2-piece (Task 5) | Set stage IV | Set stage V |
|---|---|---|---|
| Titan | the worn pieces' elements at level I (frost walk and freeze immunity, water breathing and swim, +10 % speed, fire resistance; the frost slow on attackers: answer Q1); idle under the full Titan set | **Titan Stride** (Task 7): a sprinting jump's landing (`LivingFallEvent`) strikes every monster within 3 blocks for 2, with each worn element's touch (frost: Slowness II 3 s; tide: a push of 0.6, never a boss; storm: +1 lightning; magma: 3 s of fire), at most once a second | **Primal Force** (G, Task 7): every worn element around you within 6 blocks: 8 damage, frost Slowness II 4 s, tide a push of 1.2 (never a boss), storm +3 lightning, magma 5 s of fire; ice ring, wave, bolts, lava burst; cooldown 45 s |
| Imperial | +0.5 entity reach, +0.5 block reach | **Afterimage** (Task 8): a blink leaves an Ender image at its start for 3 s; non-boss monsters within 16 that target you target it, a boss's minions too (`BossMinion` takes a player's decoy: answer Q2); bosses never | **Imperial Command** (G, Task 8): 2 allied sentinel constructs (1.2 blocks, 30 health, 4 damage) at your side for 20 s; cooldown 90 s |
| Stellar | slow falling while sneaking in the air (not while Grounded; idle under the full Stellar set, whose glide and sneak-to-drop win: R2) | **Daylight Stars** (Task 9): the falling stars strike attackers by day too, at half the night's rate (every 4 s instead of 2 s) | **Supernova** (H, Task 9): 6 damage to monsters within 6 blocks and 3 s of blindness (no new target) for those that are no boss; cooldown 40 s |
| Void | immune to Darkness | **Void Rift** (Task 10): the dash leaves a rift at its start for 2 s that pulls non-boss monsters within 5 blocks in (0.15 a tick, `SafePush`) | **Void Shroud** (Task 10): instead of dying, 3 s intangible and 30 % of max health; once every 5 minutes (under `Player.PERSISTED_NBT_TAG`: logout, restart and death keep it, R3) |
| Ascendant | +4 health | **Crown** (Task 11): other players within 8 blocks deal +10 % damage (on bosses under the 8 % cap, through `BossCounters.bossHit`); a boosted hit sends a small gold spark at its target, at most once a second per ally (answer Q4) | **Four Seals** (Task 11): four realm seals orbit you; each absorbs one hit (a boss's at most up to its one-shot cap) and recharges 30 s after it is spent; drawn from a synced attachment that exists only while seals are ready (R4) |

**Keys:** Primal Force G (Titan), Imperial Command G (Imperial), Supernova H (Stellar). Each set's existing key use stays; Task 19 writes each set's keys into its Codex text.

## File structure

**Created** (`E/` = `src/main/java/com/celestialascent/evolution/`, LF):

| File | Task | Responsibility |
|---|---|---|
| `E/Stages.java` | 2, 3, 12 | stage and resonance components, thresholds, `MAX_STAGE`, evolve/reset/asFirstStage, the stage-modifier ids, a bone's stage by prefix |
| `E/Resonance.java` | 2 | what a kill is worth, resonating worn and held gear, the kill listener |
| `E/EvolutionCosts.java` | 2, 3, 4 | the cost table per set and step (station + materials), the station recipes, JEI samples, the next cost a station shows |
| `E/StageValues.java` | 2, 3, 20 | armour, toughness and knockback per stage, weapon damage per weapon family and stage |
| `E/Numerals.java` | 2 | the numerals I–V (`AscensionTier.roman` delegates) |
| `J/armor/AbilityTargets.java` | 6, 8 | what a boss is for the abilities' limits, a player's own ally, a player's decoy (8), a monster an ability may hit |
| `J/armor/PlayerAlly.java` | 6, 8 | the marker of a player's allied entity (sentinel, image), and whether it is a decoy (8) |
| `J/armor/PlayerFx.java` | 6 | Fx 2.0 sender for player abilities (any owner entity), with a development log |
| (nested) `TitanAbilities.TwoPiece`, `StellarAbilities.TwoPiece`, `VoidAbilities.TwoPiece` | 5 | the 2-piece abilities (Titan: the worn elements at level I) |
| `J/empire/Afterimage.java` | 8 | the Ender image a blink leaves (a decoy `LivingEntity`, not saved, 3 s) |
| `J/empire/AlliedSentinel.java` | 8 | the allied sentinel construct (not `Enemy`, not saved, 20 s) |
| `J/client/AlliedSentinelRenderer.java` | 8 | the sentinel's model at 1.2 blocks, translucent violet |
| `J/client/FourSealsLayer.java` | 11 | the orbiting seals on a player (realm lamps), from a synced attachment |
| `tools/art/proof/hashes.py`, `tools/art/proof/regen_all.sh` | 12 | the byte proof |
| `J/test/TrialTestKit.java` (modified) | 10 | grid id 181 |
| `AR/stage_proof.py`, `AR/plane_scan.py` | 12 | the per-set content proof, the one-sided-plane scan |
| tests (`T/`, LF) | | `EvolutionSplitTests` (2), `StageFiveTests` (3), `StageDisplayTests` (4), `TwoPieceTests` (5), `PlayerFxTests` (6), `TitanStageTests` (7), `ImperialStageTests` (8), `StellarStageTests` (9), `VoidStageTests` (10), `AscendantStageTests` (11), `ArmorLookTests` (12, 17), `WeaponLookTests` (18), `EvolutionCodexTests` (19) |

**Modified** (main ones): `J/armor/ArmorStages.java` (2, 4), `J/armor/ArmorSets.java` (5), `J/armor/CelestialArmorItem.java` (3, 5), `J/core/station/StationRecipe.java` (4), `J/core/station/StationBlockEntity.java` (3), `J/client/StationScreen.java` (4), `J/compat/jei/StationCategory.java`, `CelestialJeiPlugin.java` (4), `J/weapons/WeaponAbilities.java` (3, 8), `J/weapons/WeaponTooltip.java` (3), `J/weapons/Weapons.java` (2), `J/weapons/BossCounters.java` (11), `J/boss/CelestialBoss.java` (8), `J/boss/BossMinion.java` (8; shared: a player's decoy as a target, answer Q2), `J/boss/ascension/AscensionTier.java` (2), `J/boss/ascension/SplitterItem.java`, `J/trial/TrialItems.java`, `J/ascendant/Ascendant.java` (4: tooltips and javadocs), the ability classes (`J/titans/TitanAbilities.java` 5, 7, `J/empire/ImperialAbilities.java` 3, 8, `J/stars/StellarAbilities.java` 5, 9, `J/abyss/VoidAbilities.java` 3, 5, 10, `J/abyss/AscendantAbilities.java` 11), `J/empire/Empire.java` (5, 8), `J/abyss/Abyss.java`, `J/titans/Titans.java`, `J/stars/Stars.java` (5), `J/client/ContentClient.java` (8, 11), `J/client/StageBones.java` (12), `J/client/FourSealsLayer.java` (11; 21 only if the seals' height needs it), `J/boss/difficulty/BossReference.java` (5), `J/datagen/LangGen.java`, `LangGenDe.java` (3, 4, 5, 8, 19), `J/datagen/ItemModelGen.java` (18), `J/guide/GuideChapters.java` (4, 19, 20 if the weapon families are tuned apart, 21), `J/client/Showcase.java`, `WeaponShowcase.java` (21), the tests of other parts (`T/ArmorStageTests.java` 3, `T/GuideTests.java`, `T/AscendantTextTests.java` 4, `T/BossReferenceTests.java` 5, `T/Bosses2Tests.java` 5: `hurtable`, `T/TrialTestKit.java` 10), C1's own tests later tasks change (`T/StageFiveTests.java` 20: the tuned weapon values; `T/ArmorLookTests.java` 17), the bench (`T/AscensionBenchTests.java` 3, 20, `T/BenchCompat.java` 20), the art (`AR/armorlib.py`, `armorkit.py`, `mats.py`, `stage_preview.py`, the five `*_armor.py`: 12–17; `A/gen_weapons.py`, `A/build_all.py`: 18), `docs/bosses2/BALANCE.md` (1, 20, 22, 23), `docs/bosses2/LANE-GUIDE.md` (22).

## Test counts by task

| Task | New | Suite after it |
|---|---|---|
| 1 Anchors, BALANCE "C1", tools | 0 | 1912 |
| 2 `evolution/` split | 1 | 1913 |
| 3 Stages IV and V: the core | 11 | 1924 |
| 4 Display: numerals, station cost, JEI, material texts | 4 | 1928 |
| 5 2-piece bonuses, the reference row | 6 | 1934 |
| 6 `PlayerFx`, `AbilityTargets` | 2 | 1936 |
| 7 Titan IV/V | 3 | 1939 |
| 8 Imperial IV/V (the minions' test of answer Q2 among them) | 7 | 1946 |
| 9 Stellar IV/V | 3 | 1949 |
| 10 Void IV/V | 4 | 1953 |
| 11 Ascendant IV/V | 5 | 1958 |
| 12 Art prep | 2 | 1960 |
| 13 Titan art | 0 | 1960 |
| 14 Imperial art | 0 | 1960 |
| 15 Stellar art | 0 | 1960 |
| 16 Void art | 0 | 1960 |
| 17 Ascendant art | 1 | 1961 |
| 18 Weapon sprites | 1 | 1962 |
| 19 Codex | 2 | 1964 |
| 20 The bench | 1 | 1965 |
| 21 Showcase | 0 | 1965 |
| 22 Docs | 0 | 1965 |
| 23 Closing | 0 | 1965 |

53 new tests: 1912 → 1965.

## The order (decisions §H) and where it changed

The plan follows §H with one split and one merge: the `evolution/` split (Task 2) is a pure move with `MAX_STAGE` still 3, and the task that raises it (Task 3) takes everything that breaks without it, as decision C.1 asks, including the stage IV/V recipes (§H's step 2), so that no commit has a stage IV or V without its costs; JEI's splitter cycling then comes with the display (Task 4). The art prep (Task 12) comes after the abilities, as §H has it, so the art tasks run back to back on one toolchain.

---

## Phase A: anchors

### Task 1: Anchors, BALANCE's section "C1", the scratch tools

**Spec:** §6.6 (C1). **Decisions:** A (scope), G.5 (BALANCE's C1 section), H (order).

The plan's line anchors are from `fb8621d0`. This task records them in a new BALANCE section for C1 with the decisions this plan takes where the spec and the decisions are silent, and copies B3b's encodings tool for C1. No behaviour changes: the suite stays at 1912.

**Files:**
- Modify: `docs/bosses2/BALANCE.md` (CRLF: the new section at the end)
- Create (scratch only): `S\tools\encodings.py` (a copy), `S\t01\anchors.py`, `S\t01\section.py`

- [ ] **Step 1: Confirm the base**

Run: `git log --oneline -3 && git status --short && git diff --stat fb8621d0 HEAD -- src tools`
Expected: HEAD is `fb8621d0 C: the Evolution 2.0 design (stages IV-V for all gear, set bonuses 2.0, perks, sockets)`, or the coordinator's docs-only commit of this plan and its decisions on top of it; an empty status; an empty `--stat`.

- [ ] **Step 2: The encodings tool**

Run: `mkdir -p /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/tools /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t01 && cp /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/tools/encodings.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/tools/encodings.py && head -3 /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/tools/encodings.py`
Expected: the tool's docstring (`"""Encodings check: every text file of a list ...`). If B3b's copy is gone, write it from the B3b plan's header (`docs/superpowers/plans/2026-12-14-endgame-b3b-ascended-form.md`, "The encodings check").

Create `S\tools\to_crlf.py` (used where a task rewrites a CRLF file whole: write it with the Write tool, which writes LF, then run this on it):

```python
"""Rewrites each named file with CRLF line endings throughout (from LF or mixed), strict UTF-8 kept.
python -I to_crlf.py FILE [FILE ...]"""
import pathlib
import sys

for name in sys.argv[1:]:
    p = pathlib.Path(name)
    text = p.read_bytes().decode("utf-8")
    p.write_bytes(text.replace("\r\n", "\n").replace("\n", "\r\n").encode("utf-8"))
    print("CRLF", name)
```

- [ ] **Step 3: The anchor script**

Create `S\t01\anchors.py`:

```python
"""Prints the C1 anchor table: each symbol's first line in its file (1-based), as BALANCE.md's B3b section has it."""
import pathlib
import re

ROOT = pathlib.Path(r"C:\modwork\ca_feature\bosses2")
J = "src/main/java/com/celestialascent/"
T = J + "test/"
ANCHORS = [
    ("ArmorStages.MAX_STAGE", J + "armor/ArmorStages.java", r"public static final int MAX_STAGE = 3;"),
    ("ArmorStages.REQUIRED", J + "armor/ArmorStages.java", r"private static final int\[\] REQUIRED"),
    ("ArmorStages.STAGE", J + "armor/ArmorStages.java", r'registerComponentType\("armor_stage"'),
    ("ArmorStages.Evolution", J + "armor/ArmorStages.java", r"public record Evolution\("),
    ("ArmorStages.titanMats", J + "armor/ArmorStages.java", r"private static List<StationRecipe.Mat> titanMats\("),
    ("ArmorStages.recipes", J + "armor/ArmorStages.java", r"public static void recipes\(\)"),
    ("ArmorStages.onKill", J + "armor/ArmorStages.java", r"public static void onKill\("),
    ("ArmorStages.attributes", J + "armor/ArmorStages.java", r"public static void attributes\(ItemAttributeModifierEvent"),
    ("ArmorStages.tooltip: the numeral", J + "armor/ArmorStages.java", r'String roman = st == 1 \? "I"'),
    ("CelestialArmorItem: the set_stage loop", J + "armor/CelestialArmorItem.java", r"for \(int st = 2; st <= ArmorStages.MAX_STAGE; st\+\+\)"),
    ("StationBlockEntity: the evolved message", J + "core/station/StationBlockEntity.java", r'"message.celestialascent.evolved"'),
    ("StationRecipe.Example", J + "core/station/StationRecipe.java", r"public record Example\("),
    ("StationCategory.setRecipe", J + "compat/jei/StationCategory.java", r"public void setRecipe\("),
    ("CelestialJeiPlugin.registerRecipes", J + "compat/jei/CelestialJeiPlugin.java", r"public void registerRecipes\("),
    ("StationScreen.renderLabels", J + "client/StationScreen.java", r"protected void renderLabels\("),
    ("WeaponAbilities rows", J + "weapons/WeaponAbilities.java", r"private static final int\[\] FROST_TICKS"),
    ("WeaponAbilities.i", J + "weapons/WeaponAbilities.java", r"return Mth.clamp\(stage, 1, 3\) - 1;"),
    ("WeaponAbilities.starfall filter", J + "weapons/WeaponAbilities.java", r"!\(e instanceof Player\) && !p.isAlliedTo\(e\)"),
    ("WeaponAbilities.lookTarget filter", J + "weapons/WeaponAbilities.java", r"!\(e instanceof ArmorStand\) && !player.isAlliedTo\(e\)\);"),
    ("Weapons.attributes", J + "weapons/Weapons.java", r"double total = WeaponTier.of\(w.set\(\)\).damage\(w.kind\(\)\) \+ \(stage - 1\);"),
    ("BossCounters.bossHit", J + "weapons/BossCounters.java", r"public static float bossHit\("),
    ("ImperialAbilities.cooldown", J + "empire/ImperialAbilities.java", r"static int cooldown\(int setStage\)"),
    ("VoidAbilities: the dash cooldown", J + "abyss/VoidAbilities.java", r"DASH_COOLDOWN - 20 \* Math.max\(0, stage - 1\)"),
    ("StellarAbilities.onHurt: the night gate", J + "stars/StellarAbilities.java", r"setStage\(p\) < 3 \|\| !underNightSky\(p\)"),
    ("TitanAbilities.levels", J + "titans/TitanAbilities.java", r"public Map<Element, Integer> levels\(ServerPlayer p\)"),
    ("AscendantAbilities.onKey", J + "abyss/AscendantAbilities.java", r"public void onKey\(ServerPlayer p, int key\)"),
    ("ArmorSets.syncBonuses", J + "armor/ArmorSets.java", r"static void syncBonuses\(ServerPlayer p, SetId set\)"),
    ("ArmorSets.onTick", J + "armor/ArmorSets.java", r"public static void onTick\(PlayerTickEvent.Post e\)"),
    ("Abyss: the set bonuses", J + "abyss/Abyss.java", r'ArmorSets.bonus\(SetId.VOID'),
    ("Empire: the set bonuses", J + "empire/Empire.java", r'ArmorSets.bonus\(SetId.IMPERIAL'),
    ("CelestialBoss.registerGoals", J + "boss/CelestialBoss.java", r"protected void registerGoals\(\)"),
    ("CelestialBoss.hurt: the 8 % cap", J + "boss/CelestialBoss.java", r"amount = Math.min\(amount, getMaxHealth\(\) \* 0.08f \* damageScale\) / damageScale;"),
    ("OneShotCap.cap", J + "boss/ascension/OneShotCap.java", r"public static void cap\(LivingIncomingDamageEvent e\)"),
    ("TrialEvents.onDeath", J + "trial/TrialEvents.java", r"public static void onDeath\(LivingDeathEvent e\)"),
    ("AscensionTier.roman", J + "boss/ascension/AscensionTier.java", r"public static String roman\(int number\)"),
    ("BossReference: the first_ascendant row", J + "boss/difficulty/BossReference.java", r'ref\("first_ascendant"'),
    ("StageBones.visit", J + "client/StageBones.java", r"private static void visit\("),
    ("ItemModelGen.weapons: the stage loop", J + "datagen/ItemModelGen.java", r"for \(int st = 2; st <= 3; st\+\+\)"),
    ("LangGen: set_stage", J + "datagen/LangGen.java", r'"tooltip.celestialascent.set_stage.titan.2"'),
    ("LangGen: the Spark's tooltip", J + "datagen/LangGen.java", r'"tooltip.celestialascent.spark_of_the_first"'),
    ("GuideChapters: the evolution chapter", J + "guide/GuideChapters.java", r'chapter\("evolution"'),
    ("GuideChapters: weapons evolution.text", J + "guide/GuideChapters.java", r'\.p\("evolution.text"'),
    ("AscensionBenchTests.tierProblem", T + "AscensionBenchTests.java", r"static String tierProblem\("),
    ("BenchCompat.prepare", T + "BenchCompat.java", r"static void prepare\(CelestialBoss boss, String preset\)"),
    ("BossReferenceTests: Ascendant 20 + 20", T + "BossReferenceTests.java", r'"Ascendant: 20 \+ 20"'),
    ("AscendantTextTests: the list's length", T + "AscendantTextTests.java", r'CoreTests.eq\(h, 65, KEYS.size\(\)'),
    ("ArmorStageTests: nothing after stage III", T + "ArmorStageTests.java", r'"nothing after stage III"'),
    ("TrialTestKit: last grid id", T + "TrialTestKit.java", r"K_OVER_GAPS = 179, K_LOW_GIANT = 180"),
    ("Showcase: armor_stages", J + "client/Showcase.java", r'"armor_stages_" \+ set\[0\]'),
    ("gen_weapons: the stage loop", "tools/art/gen_weapons.py", r"for stg in \(1, 2, 3\):"),
    ("armorlib.Model.pack", "tools/art/armor/armorlib.py", r"def pack\(self"),
    ("stage_preview.STAGE_LABEL", "tools/art/armor/stage_preview.py", r"^STAGE_LABEL = "),
    ("validate.MARGIN", "tools/art/armor/validate.py", r"^MARGIN = "),
]
missing = []
print("| Symbol | File:line |")
print("|---|---|")
for label, rel, pattern in ANCHORS:
    lines = (ROOT / rel).read_text(encoding="utf-8").splitlines()
    hit = next((i + 1 for i, l in enumerate(lines) if re.search(pattern, l)), None)
    if hit is None:
        missing.append(label)
        continue
    print(f"| {label} | `{rel}:{hit}` |")
if missing:
    print("\nMISSING: " + ", ".join(missing))
```

- [ ] **Step 4: Run it**

Run: `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t01/anchors.py > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t01/anchors.md && grep -c "^| " /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t01/anchors.md && grep MISSING /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t01/anchors.md`
Expected: `54` (the 53 rows and the header), and no `MISSING:` line (grep exits 1). The planner's checks at `fb8621d0`: `ArmorStages.MAX_STAGE` at `:64`, `CelestialBoss.registerGoals` at `:1061`, `TrialTestKit: last grid id` at `:419`. A missing symbol: find it by hand, put its real line in the table and name it in the report.

- [ ] **Step 5: The section "C1" in BALANCE.md**

Create `S\t01\section.py`, which appends the section (CRLF, like the file) with the anchor table of Step 4:

````python
"""Appends BALANCE.md's section C1 (CRLF), with the anchor table of anchors.md."""
import pathlib

ROOT = pathlib.Path(r"C:\modwork\ca_feature\bosses2")
SCRATCH = pathlib.Path(r"C:\Users\thesk\AppData\Local\Temp\claude\60eb67a2ef544695\5ce1c9a8-253e-414c-a81f-e4fc326e3965\scratchpad\c1\t01")
balance = ROOT / "docs/bosses2/BALANCE.md"
anchors = (SCRATCH / "anchors.md").read_text(encoding="utf-8").strip()
text = f"""
## C1: Stages IV–V (Evolution 2.0, part one)

Plan: `docs/superpowers/plans/2026-12-20-evolution-c1-stages.md`. Decisions: `docs/superpowers/plans/2026-12-20-evolution-c1-decisions.md`. Spec: `docs/superpowers/specs/2026-12-20-evolution-2-design.md` (§1, §2; §6.2–6.4 and §6.6 for C1).

### Anchors at the start of C1

Base commit: `fb8621d0` (B3b closed, preview13, the Evolution 2.0 spec). Full suite: 1912 tests.

{anchors}

### Changed for existing gear

- **Set stage II and III cooldowns** (spec §2.3, the coordinator's answer Q3): the Imperial blink 75 → 80 and 50 → 64 ticks (3.75 → 4 s, 2.5 → 3.2 s), the Void dash 60 → 64 and 40 → 51 ticks (3 → 3.2 s, 2 → 2.55 s), and so the Ascendant set's blink and dash at its set stage; stage V still ends shorter than today's stage III (blink 41, dash 33 ticks).

### Decisions taken where the spec was silent

The coordinator's decisions file holds the amendments (its §B) and the architecture; these are the plan's (Task 22 completes the list with the reviews' decisions):

1. **The split first, then stage V** (decision C.1): the stage logic moves into `evolution/` with `MAX_STAGE` still 3 (Task 2); one task then raises it with the thresholds, the values, the weapon rows, the recast cooldowns and the stage IV/V recipes (Task 3), so no commit has a stage IV or V without its costs.
2. **The tide, storm and magma rows continue their step** at IV and V (tide 2.5/3, storm 5/6 targets and 0.6/0.7 of the hit, magma 10/12 s): spec §1.3 says each row does, and gives no numbers for these three (the coordinator's answer Q5).
3. **The recast formulas** (spec-given, §2.3; their change for stages II and III is listed under "Changed for existing gear"): the blink 100/80/64/51/41 ticks and the dash 80/64/51/41/33, each `round(base x 0.8^(stage-1))` with a floor (20, and 13 above the dash's 12 invulnerable ticks); the set-stage texts say the new times.
4. **New ability damage is the player's magic** (`indirectMagic(player, player)`, as the Stellar falling stars): no weapon weakness or resistance applies, and every hit on a boss goes through `CelestialBoss.hurt` and its 8 % cap. Bosses are never pushed by a set ability's push (Titan's tide); the frost slow does reach them, as the Titan set's frost does today.
"""
data = balance.read_bytes()
assert data.endswith(b"\r\n"), "BALANCE.md should end with CRLF"
add = text.replace("\r\n", "\n").replace("\n", "\r\n").encode("utf-8")
balance.write_bytes(data + add)
print("appended", len(add), "bytes")
````

Run: `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t01/section.py && tail -n 3 docs/bosses2/BALANCE.md && python -I -c "b=open('docs/bosses2/BALANCE.md','rb').read(); print(b.count(b'\r\n'), b.count(b'\n'))"`
Expected: `appended <n> bytes`, decision 4's last line, and two equal numbers (every line CRLF).

- [ ] **Step 6: The full suite**

Run: `./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t01/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t01/suite.log`
Expected: `All 1912 required tests passed :)` (the base is green before any change).

- [ ] **Step 7: Encodings check** (header), with `t01`. The tree: `git status --short` shows exactly ` M docs/bosses2/BALANCE.md`.

- [ ] **Step 8: Commit**

Message file `S\t01\msg.txt`:

```
C1 Task 1: anchors, BALANCE's section C1

The anchor table at fb8621d0, what changes for existing gear (the
recast cooldowns of set stages II and III) and the plan's first
decisions where the spec is silent (the split before stage V, the three
weapon rows that continue their step, the recast formulas, ability
damage as the player's magic) in a new BALANCE section.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add docs/bosses2/BALANCE.md && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t01/msg.txt`

---

## Phase B: the stages

### Task 2: The `evolution/` package: the stage logic out of `ArmorStages`, behaviour unchanged

**Spec:** §6.1 (`evolution/`). **Decisions:** C.2 (the split: stage and resonance, thresholds, `MAX_STAGE`, costs, fixed values, numerals; `ArmorStages` keeps one-line delegates; the component ids stay; one numeral helper), A (the package leaves room for `evolution/perk/` and `evolution/socket/`). **Adaptations:** A1 (the split before stage V), A2 (the numerals live in `evolution/Numerals`, `AscensionTier.roman` delegates).

A pure move: every number, recipe, message and modifier id stays as it is, and `MAX_STAGE` stays 3 (Task 3 raises it). `ArmorStages` keeps what is armour-specific (`setStage`, the attribute handler, the tooltip, `pieces`) and one-line delegates for every member another class uses, so no caller changes. Each `@SubscribeEvent` lives in exactly one class: the kill listener moves to `Resonance`, the setup listener to `EvolutionCosts`, the attribute handler stays in `ArmorStages`. The class-loading call in `CelestialAscent` (`ArmorStages.STAGE.getClass()`) keeps the components' registration order: `ArmorStages` reads `Stages.STAGE` in its static initializer, which registers `armor_stage` then `resonance` exactly when it did before.

**Files:**
- Create: `src/main/java/com/celestialascent/evolution/Stages.java` (LF)
- Create: `src/main/java/com/celestialascent/evolution/Resonance.java` (LF)
- Create: `src/main/java/com/celestialascent/evolution/EvolutionCosts.java` (LF)
- Create: `src/main/java/com/celestialascent/evolution/StageValues.java` (LF)
- Create: `src/main/java/com/celestialascent/evolution/Numerals.java` (LF)
- Modify: `src/main/java/com/celestialascent/armor/ArmorStages.java` (CRLF: rewritten whole, 383 → about 190 lines)
- Modify: `src/main/java/com/celestialascent/boss/ascension/AscensionTier.java` (LF: `roman(int)` delegates, lines 51 and 65–68)
- Modify: `src/main/java/com/celestialascent/weapons/Weapons.java` (CRLF: line 203, the stage damage from `StageValues`)
- Test: `src/main/java/com/celestialascent/test/EvolutionSplitTests.java` (new, LF, default batch, 1 test)

- [ ] **Step 1: The failing test**

Create `src/main/java/com/celestialascent/test/EvolutionSplitTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.empire.Empire;
import com.celestialascent.evolution.EvolutionCosts;
import com.celestialascent.evolution.Numerals;
import com.celestialascent.evolution.StageValues;
import com.celestialascent.evolution.Stages;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The stage logic in evolution/ (C1 decision C.2): the same components and numbers, ArmorStages handing them on. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class EvolutionSplitTests {
    private EvolutionSplitTests() {}

    /**
     * The components keep their ids (old saves read them), ArmorStages hands on the very same objects, the numerals come
     * from one helper (AscensionTier's too), and a station step reads as before: an Imperial helmet at stage I evolves at
     * the Imperial Forge with 3 Imperial Plating and 2 Ender Gears; stage II adds 1 armour and 0.5 toughness.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void theSplitKeepsIdsValuesAndNumerals(GameTestHelper h) {
        CoreTests.eq(h, "celestialascent:armor_stage", String.valueOf(BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(Stages.STAGE.get())),
                "the stage component's id");
        CoreTests.eq(h, "celestialascent:resonance", String.valueOf(BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(Stages.RESONANCE.get())),
                "the resonance component's id");
        h.assertTrue(ArmorStages.STAGE == Stages.STAGE && ArmorStages.RESONANCE == Stages.RESONANCE, "ArmorStages hands on the same components");
        CoreTests.eq(h, Stages.MAX_STAGE, ArmorStages.MAX_STAGE, "one MAX_STAGE");
        String[] want = {"I", "II", "III", "IV", "V"};
        for (int n = 1; n <= 5; n++) {
            CoreTests.eq(h, want[n - 1], Numerals.roman(n), "the numeral of " + n);
            CoreTests.eq(h, Numerals.roman(n), AscensionTier.roman(n), "AscensionTier's numeral of " + n);
        }
        CoreTests.eq(h, "I", Numerals.roman(0), "0 reads I");
        CoreTests.eq(h, "V", Numerals.roman(9), "above V reads V");
        ItemStack helm = new ItemStack(Empire.HELMET.get());
        EvolutionCosts.Step step = EvolutionCosts.step(helm);
        h.assertTrue(step != null && step.station() == Empire.FORGE, "a stage I Imperial piece evolves at the Imperial Forge");
        CoreTests.eq(h, 2, step.mats().size(), "two materials");
        h.assertTrue(step.mats().get(0).ingredient().test(new ItemStack(Empire.IMPERIAL_PLATING.get())) && step.mats().get(0).count() == 3,
                "3 Imperial Plating first");
        h.assertTrue(step.mats().get(1).ingredient().test(new ItemStack(Empire.ENDER_GEAR.get())) && step.mats().get(1).count() == 2,
                "then 2 Ender Gears");
        CoreTests.eq(h, 1.0, StageValues.armor(2), "stage II: +1 armour");
        CoreTests.eq(h, 0.5, StageValues.toughness(2), "stage II: +0.5 toughness");
        for (SetId family : SetId.values()) {
            CoreTests.eq(h, 1, StageValues.weaponDamage(family, 2), "stage II: +1 damage, " + family.key);
        }
        h.succeed();
    }
}
```

Run: `./gradlew runGameTestServer -PtestOnly=':thesplitkeepsidsvaluesandnumerals$'`
Expected: compile errors: package `com.celestialascent.evolution` does not exist.

- [ ] **Step 2: `Numerals`**

Create `src/main/java/com/celestialascent/evolution/Numerals.java`:

```java
package com.celestialascent.evolution;

/** The Roman numerals I to V: evolution stages, and the Ascension tiers (boss.ascension.AscensionTier delegates here). */
public final class Numerals {
    private Numerals() {}

    private static final String[] ROMAN = {"I", "II", "III", "IV", "V"};

    /** The numeral of {@code n}, clamped to I..V (0, a stack or save without a number, reads I). */
    public static String roman(int n) {
        return ROMAN[Math.max(1, Math.min(ROMAN.length, n)) - 1];
    }
}
```

In `src/main/java/com/celestialascent/boss/ascension/AscensionTier.java` (Edit tool, LF): delete the line `    private static final String[] ROMAN = {"I", "II", "III", "IV", "V"};` (line 51), and replace the body of `roman(int number)`

```java
        return ROMAN[Math.max(1, Math.min(MAX, number)) - 1];
```

by

```java
        return com.celestialascent.evolution.Numerals.roman(number);
```

- [ ] **Step 3: `Stages`**

Create `src/main/java/com/celestialascent/evolution/Stages.java`:

```java
package com.celestialascent.evolution;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.CelestialArmorItem;
import com.celestialascent.armor.SetId;
import com.celestialascent.core.CAReg;
import com.celestialascent.weapons.CelestialWeapon;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * The evolution stage of every piece of the five armour sets and every weapon and tool of the five tiers: a stage from I to
 * {@link #MAX_STAGE} ({@link #STAGE}), and the resonance fighting fills toward the next one ({@link #RESONANCE},
 * {@link Resonance}). Its costs are {@link EvolutionCosts}', its fixed values {@link StageValues}'. Both components keep the
 * ids they had in armor.ArmorStages, so old saves read unchanged.
 */
public final class Stages {
    private Stages() {}

    public static final int MAX_STAGE = 3;
    /** Resonance needed to leave each stage (index = the stage), up to MAX_STAGE - 1. */
    private static final int[] REQUIRED = {0, 600, 1800};

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> STAGE =
            CAReg.COMPONENTS.registerComponentType("armor_stage", b -> b.persistent(Codec.intRange(1, MAX_STAGE)).networkSynchronized(ByteBufCodecs.VAR_INT));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> RESONANCE =
            CAReg.COMPONENTS.registerComponentType("resonance", b -> b.persistent(Codec.intRange(0, Integer.MAX_VALUE)).networkSynchronized(ByteBufCodecs.VAR_INT));

    public static boolean evolves(ItemStack s) {
        return setOf(s.getItem()) != null;
    }

    /** The set (tier) of an evolving armour piece or weapon, or null. */
    public static SetId setOf(Item item) {
        if (item instanceof CelestialArmorItem a) return a.set;
        if (item instanceof CelestialWeapon w) return w.set();
        return null;
    }

    public static SetId setOf(ItemStack s) {
        return setOf(s.getItem());
    }

    public static int stage(ItemStack s) {
        return evolves(s) ? s.getOrDefault(STAGE.get(), 1) : 0;
    }

    public static int resonance(ItemStack s) {
        return s.getOrDefault(RESONANCE.get(), 0);
    }

    /** Resonance needed for the next stage, or 0 at the last stage. */
    public static int required(ItemStack s) {
        int st = stage(s);
        return st >= MAX_STAGE || st < 1 ? 0 : REQUIRED[st];
    }

    public static boolean ready(ItemStack s) {
        return evolves(s) && stage(s) < MAX_STAGE && resonance(s) >= required(s);
    }

    /** The evolved copy: next stage, resonance spent, fully repaired. */
    public static ItemStack evolve(ItemStack s) {
        ItemStack out = s.copy();
        out.set(STAGE.get(), Math.min(MAX_STAGE, stage(s) + 1));
        out.remove(RESONANCE.get());
        out.remove(DataComponents.DAMAGE);
        return out;
    }

    /** Clears stage and resonance (an armour piece upgraded into the next set starts over). */
    public static void reset(ItemStack s) {
        s.remove(STAGE.get());
        s.remove(RESONANCE.get());
    }

    /**
     * The stack as the boss gear score sees it (B1 spec §2): at stage I. A stage is earned by kills (resonance, bosses above
     * all), like the constellations, and climbing the ladder must never make a boss tougher, so nothing a stage adds counts
     * (the weapons' damage, the armour's armour and toughness, whatever a later stage or another mod's handler reads from
     * it). The stack itself when it carries no stage, else a copy without it: that covers every stage above I.
     * <p>
     * The contract for later stages: stage bonuses come from the STAGE component in an ItemAttributeModifierEvent handler
     * (with ids {@link #isStageModifier} knows), never baked into the stack's ATTRIBUTE_MODIFIERS; otherwise the gear score
     * would count them. A later copy step (perks, sockets) extends this one function.
     */
    public static ItemStack asFirstStage(ItemStack s) {
        if (!s.has(STAGE.get())) return s;
        ItemStack out = s.copy();
        out.remove(STAGE.get());
        return out;
    }

    /** The path prefix of every attribute modifier a stage adds ({@link #modifierId}; {@link #isStageModifier}). */
    private static final String STAGE_MODIFIER = "stage_";

    /** A stage modifier's id: {@code celestialascent:stage_<path>}. */
    public static ResourceLocation modifierId(String path) {
        return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, STAGE_MODIFIER + path);
    }

    /**
     * Whether an attribute modifier id is one a stage adds ({@code celestialascent:stage_...}), as
     * {@code Constellations.isModifier} tells the constellations' ids. The boss gear score drops these from a player's own
     * modifiers even when the item now in the slot no longer provides them (an equipment change applies a tick late). Only
     * an item's stage gives such an id: a later stage's modifiers keep the prefix.
     */
    public static boolean isStageModifier(ResourceLocation id) {
        return id.getNamespace().equals(CelestialAscent.MODID) && id.getPath().startsWith(STAGE_MODIFIER);
    }
}
```

- [ ] **Step 4: `StageValues`**

Create `src/main/java/com/celestialascent/evolution/StageValues.java`:

```java
package com.celestialascent.evolution;

import com.celestialascent.armor.SetId;
import net.minecraft.util.Mth;

import java.util.EnumMap;
import java.util.Map;

/**
 * What a stage adds, read from the STAGE component by the attribute handlers (armor.ArmorStages.attributes,
 * weapons.Weapons.attributes), never baked into a stack. Index = stage - 1; stage I adds nothing.
 */
public final class StageValues {
    private StageValues() {}

    /** Armour per piece. */
    private static final double[] ARMOR = {0, 1, 2};
    /** Armour toughness per piece. */
    private static final double[] TOUGHNESS = {0, 0.5, 1};
    /** Knockback resistance per piece. */
    private static final double[] KNOCKBACK = {0, 0, 0.05};
    /**
     * A sword's or battleaxe's attack damage, per weapon family (the tier it belongs to: titan, imperial, stellar, void,
     * ascendant). Every family adds the same at the stages below the last two; those may differ per family.
     */
    private static final Map<SetId, int[]> WEAPON_DAMAGE = new EnumMap<>(Map.of(
            SetId.TITAN, new int[]{0, 1, 2},
            SetId.IMPERIAL, new int[]{0, 1, 2},
            SetId.STELLAR, new int[]{0, 1, 2},
            SetId.VOID, new int[]{0, 1, 2},
            SetId.ASCENDANT, new int[]{0, 1, 2}));

    private static int i(int stage) {
        return Mth.clamp(stage, 1, Stages.MAX_STAGE) - 1;
    }

    public static double armor(int stage) {
        return ARMOR[i(stage)];
    }

    public static double toughness(int stage) {
        return TOUGHNESS[i(stage)];
    }

    public static double knockback(int stage) {
        return KNOCKBACK[i(stage)];
    }

    /** What a stage adds to a sword's or battleaxe's attack damage in a weapon family (the weapon's tier, CelestialWeapon.set). */
    public static int weaponDamage(SetId family, int stage) {
        return WEAPON_DAMAGE.get(family)[i(stage)];
    }
}
```

Every evolving weapon has a tier (`CelestialWeapon.set()` is never null), so `WEAPON_DAMAGE.get(family)` always finds its row.

- [ ] **Step 5: `Resonance`**

Create `src/main/java/com/celestialascent/evolution/Resonance.java` (the bodies are `ArmorStages`' lines 239–310, moved; `announceFull` now asks `EvolutionCosts.stationFor`):

```java
package com.celestialascent.evolution;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.Enchants;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Resonance: fighting fills it. Monsters give a third of their health to the player who killed them, a boss half of its
 * health to everyone at the fight; the worn armour and the weapon in the main hand resonate (multitools also from ores).
 * Once full, the next stage is completed at a station ({@link EvolutionCosts}).
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class Resonance {
    private Resonance() {}

    /** Resonance a multitool gains per ore block mined. */
    public static final int ORE_RESONANCE = 2;

    /** Resonance a kill is worth: bosses half their (true) health, the dragon 300, monsters a third of theirs. */
    public static int worth(LivingEntity victim) {
        // With the preset's and the gear scaling's health on purpose: a longer fight pays more, about the same per minute.
        if (victim instanceof CelestialBoss boss) return (int) (boss.effectiveMaxHealth() / 2);
        if (victim instanceof EnderDragon) return 300;
        if (victim instanceof Enemy) return Mth.ceil(victim.getMaxHealth() / 3f);
        return 0;
    }

    /** Adds resonance to every worn piece that can still grow. Returns the pieces that just became ready. */
    public static List<ItemStack> addResonance(Player p, int amount) {
        List<ItemStack> ready = new ArrayList<>();
        if (amount <= 0) return ready;
        for (ItemStack s : ArmorSets.pieces(p)) {
            if (resonate(s, amount, p.level())) ready.add(s);
        }
        return ready;
    }

    /**
     * Adds resonance to one evolving stack, up to what its next stage needs; the Resonance enchantment adds 25% per level.
     * True if the stack just became ready to evolve.
     */
    public static boolean resonate(ItemStack s, int amount, Level level) {
        if (amount <= 0 || !Stages.evolves(s) || Stages.stage(s) >= Stages.MAX_STAGE) return false;
        int need = Stages.required(s), before = Stages.resonance(s);
        if (before >= need) return false;
        int gained = Math.round(amount * Enchants.resonanceFactor(s, level));
        int after = Math.min(need, before + gained);
        s.set(Stages.RESONANCE.get(), after);
        return after >= need;
    }

    /** Resonance for a held weapon or tool; tells the player when it is full. */
    public static void resonateHeld(ServerPlayer p, ItemStack s, int amount) {
        if (resonate(s, amount, p.level())) announceFull(p, s);
    }

    private static void announceFull(ServerPlayer p, ItemStack s) {
        ItemStack at = EvolutionCosts.stationFor(s);
        Component station = at == null ? Component.empty() : at.getHoverName();
        p.sendSystemMessage(Component.translatable("message.celestialascent.resonance_full", s.getHoverName(), station).withStyle(ChatFormatting.LIGHT_PURPLE));
        p.level().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1f, 1.2f);
    }

    @SubscribeEvent
    public static void onKill(LivingDeathEvent e) {
        LivingEntity victim = e.getEntity();
        if (victim.level().isClientSide) return;
        if (victim instanceof CelestialBoss b && b.diesWithParent()) return; // a guard dying with its boss: no reward
        int worth = worth(victim);
        if (worth <= 0) return;
        List<ServerPlayer> earners = new ArrayList<>();
        if (victim instanceof CelestialBoss || victim instanceof EnderDragon) {
            // Everyone at the fight resonates, not only the one who landed the last hit.
            earners.addAll(victim.level().getEntitiesOfClass(ServerPlayer.class, victim.getBoundingBox().inflate(64), pl -> pl.isAlive() && !pl.isSpectator()));
        } else if (e.getSource().getEntity() instanceof ServerPlayer killer) {
            earners.add(killer);
        }
        boolean boss = victim instanceof CelestialBoss || victim instanceof EnderDragon;
        for (ServerPlayer p : earners) {
            for (ItemStack s : addResonance(p, worth)) announceFull(p, s);
            // The weapon in the main hand: the one that landed the kill, or for bosses whatever each player fights with.
            ItemStack held = p.getMainHandItem();
            if (held.getItem() instanceof CelestialWeapon && (boss || e.getSource().getDirectEntity() == p)) resonateHeld(p, held, worth);
        }
    }
}
```

- [ ] **Step 6: `EvolutionCosts`**

Create `src/main/java/com/celestialascent/evolution/EvolutionCosts.java` (`ArmorStages`' lines 146–237, as a table of steps; the same recipes in the same order, so every station's `find` answers as before):

```java
package com.celestialascent.evolution;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.armor.SetId;
import com.celestialascent.core.CAReg;
import com.celestialascent.core.station.StationRecipe;
import com.celestialascent.core.station.StationType;
import com.celestialascent.empire.Empire;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.TitanArmorItem;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * What each evolution step costs and where it is done: per set, one {@link Step} for each stage a piece leaves (a station
 * and its materials, one per material slot, in order). Titan pieces and titan swords and battleaxes pay with cores of their
 * own element, the titan multitool with any core ({@link #titanStep}). The station recipes are built from the table in
 * common setup ({@link #recipes}), which datagen calls itself (datagen.EmcGen).
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class EvolutionCosts {
    private EvolutionCosts() {}

    /** One evolution step: the station it is done at (its block, for texts) and its materials, one per slot in order. */
    public record Step(StationType station, Supplier<? extends ItemLike> stationBlock, List<StationRecipe.Mat> mats) {}

    /** The steps of each set but the elemental titan items, index = the stage a piece leaves - 1; filled in common setup. */
    private static final Map<SetId, List<Step>> STEPS = new EnumMap<>(SetId.class);

    static StationRecipe.Mat mat(Supplier<? extends ItemLike> item, int count) {
        return new StationRecipe.Mat(Ingredient.of(item.get()), count);
    }

    /** The step a stack takes next, or null: at its last stage, or for anything that does not evolve. */
    public static @Nullable Step step(ItemStack s) {
        SetId set = Stages.setOf(s);
        int from = Stages.stage(s);
        if (set == null || from < 1 || from >= Stages.MAX_STAGE) return null;
        if (s.getItem() instanceof TitanArmorItem && TitanArmorItem.element(s) != null) return titanStep(TitanArmorItem.element(s), from);
        if (CelestialWeapon.element(s) != null) return titanStep(CelestialWeapon.element(s), from);
        if (set == SetId.TITAN && s.getItem() instanceof CelestialWeapon) return titanStep(null, from);
        List<Step> steps = STEPS.get(set);
        return steps == null || from > steps.size() ? null : steps.get(from - 1);
    }

    /** Materials to evolve this piece from its current stage (titan pieces need cores of their own element). */
    public static List<StationRecipe.Mat> matsFor(ItemStack s) {
        Step st = step(s);
        return st == null ? List.of() : st.mats();
    }

    /** The station block (as an item, for its name) where this piece's next stage is done, or null. */
    public static @Nullable ItemStack stationFor(ItemStack s) {
        Step st = step(s);
        return st == null ? null : new ItemStack(st.stationBlock().get());
    }

    /** A titan step: cores of the element and shards at the Titan Forge; a null element (the titan multitool) takes any core. */
    static Step titanStep(@Nullable Element e, int from) {
        Ingredient core = e == null ? Weapons.anyCore() : Ingredient.of(Titans.CORES.get(e).get());
        List<StationRecipe.Mat> mats = from == 1 ? List.of(new StationRecipe.Mat(core, 1), mat(Titans.TITAN_SHARD, 3))
                : List.of(new StationRecipe.Mat(core, 2), mat(Titans.TITAN_SHARD, 6));
        return new Step(Titans.FORGE, Titans.TITAN_FORGE, mats);
    }

    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent e) {
        e.enqueueWork(EvolutionCosts::recipes);
    }

    public static void recipes() {
        STEPS.put(SetId.TITAN, List.of(new Step(Titans.FORGE, Titans.TITAN_FORGE, List.of()), new Step(Titans.FORGE, Titans.TITAN_FORGE, List.of())));
        STEPS.put(SetId.IMPERIAL, List.of(
                new Step(Empire.FORGE, Empire.IMPERIAL_FORGE, List.of(mat(Empire.IMPERIAL_PLATING, 3), mat(Empire.ENDER_GEAR, 2))),
                new Step(Empire.FORGE, Empire.IMPERIAL_FORGE, List.of(mat(Empire.COLOSSUS_CORE, 1), mat(Empire.ENDER_GEAR, 3), mat(Empire.IMPERIAL_PLATING, 3)))));
        STEPS.put(SetId.STELLAR, List.of(
                new Step(Stars.SKY_ALTAR_TYPE, Stars.SKY_ALTAR, List.of(mat(Stars.STARDUST, 12))),
                new Step(Stars.SKY_ALTAR_TYPE, Stars.SKY_ALTAR, List.of(mat(Stars.STAR_CORE, 1), mat(Stars.STARDUST, 16)))));
        STEPS.put(SetId.VOID, List.of(
                new Step(Abyss.INFUSER, Abyss.VOID_INFUSER, List.of(mat(Abyss.VOID_ESSENCE, 8))),
                new Step(Abyss.INFUSER, Abyss.VOID_INFUSER, List.of(mat(Abyss.PRIMORDIAL_CORE, 1), mat(Abyss.VOID_ESSENCE, 12)))));
        STEPS.put(SetId.ASCENDANT, List.of(
                new Step(Abyss.ASCENSION, Abyss.ASCENSION_ALTAR, List.of(mat(Stars.STAR_CORE, 1), mat(Abyss.VOID_ESSENCE, 16))),
                new Step(Abyss.ASCENSION, Abyss.ASCENSION_ALTAR, List.of(mat(Abyss.PRIMORDIAL_CORE, 1), mat(Stars.STAR_CORE, 1), mat(Empire.DRAGON_HEART, 1)))));

        for (var holder : CAReg.ITEMS.getEntries()) {
            Item piece = holder.get();
            SetId set = Stages.setOf(piece);
            if (set == null) continue;
            boolean elemental = piece instanceof TitanArmorItem || (piece instanceof CelestialWeapon w && set == SetId.TITAN && w.kind().fights());
            boolean anyCore = piece instanceof CelestialWeapon w2 && set == SetId.TITAN && w2.kind() == WeaponKind.MULTITOOL;
            for (int from = 1; from < Stages.MAX_STAGE; from++) {
                int stageFrom = from;
                if (anyCore) {
                    Step st = titanStep(null, stageFrom);
                    st.station().add(StationRecipe.of(s -> s.is(piece) && Stages.stage(s) == stageFrom && Stages.ready(s), st.mats(), Stages::evolve,
                            () -> List.of(sample(piece, null, stageFrom))));
                } else if (elemental) {
                    for (Element el : Element.values()) {
                        Step st = titanStep(el, stageFrom);
                        st.station().add(StationRecipe.of(s -> s.is(piece) && s.get(Titans.ELEMENT.get()) == el && Stages.stage(s) == stageFrom && Stages.ready(s),
                                st.mats(), Stages::evolve, () -> List.of(sample(piece, el, stageFrom))));
                    }
                } else {
                    Step st = STEPS.get(set).get(stageFrom - 1);
                    st.station().add(StationRecipe.of(s -> s.is(piece) && Stages.stage(s) == stageFrom && Stages.ready(s), st.mats(), Stages::evolve,
                            () -> List.of(sample(piece, null, stageFrom))));
                }
            }
        }
    }

    /** A piece at a stage with full resonance, ready to evolve (titan pieces infused with an element): for recipe viewers. */
    public static ItemStack sample(Item piece, @Nullable Element elementOrNull, int stage) {
        ItemStack s = new ItemStack(piece);
        if (elementOrNull != null) s.set(Titans.ELEMENT.get(), elementOrNull);
        s.set(Stages.STAGE.get(), stage);
        s.set(Stages.RESONANCE.get(), Stages.required(s));
        return s;
    }
}
```

The `elemental` titan branch keeps today's order: per item, per stage, per element, so every station's recipe list (and its first match) is as before.

- [ ] **Step 7: `ArmorStages`, rewritten with its delegates**

Replace the whole of `src/main/java/com/celestialascent/armor/ArmorStages.java` (Write tool, then `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/tools/to_crlf.py src/main/java/com/celestialascent/armor/ArmorStages.java` to keep it CRLF) by:

```java
package com.celestialascent.armor;

import com.celestialascent.CelestialAscent;
import com.celestialascent.core.station.StationRecipe;
import com.celestialascent.evolution.EvolutionCosts;
import com.celestialascent.evolution.Numerals;
import com.celestialascent.evolution.Resonance;
import com.celestialascent.evolution.StageValues;
import com.celestialascent.evolution.Stages;
import com.celestialascent.titans.Element;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.WeaponKind;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.ArrayList;
import java.util.List;

/**
 * Armour evolution: what is armour's own (a full set's stage, a piece's stage bonuses, the tooltip, the pieces), and one-line
 * delegates to the stage logic in evolution/ for everything older callers ask this class for. Every piece of the five sets,
 * and every weapon and tool of the five tiers, has a stage ({@link Stages}); fighting fills its resonance
 * ({@link Resonance}); once full, the evolution is completed at a station ({@link EvolutionCosts}). Each armour stage adds
 * armour and toughness ({@link StageValues}), shows new model parts (bones named stage2_ and up) and, for a full set,
 * strengthens the set ability by the lowest stage among the four pieces.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class ArmorStages {
    private ArmorStages() {}

    public static final int MAX_STAGE = Stages.MAX_STAGE;
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> STAGE = Stages.STAGE;
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> RESONANCE = Stages.RESONANCE;
    /** Resonance a multitool gains per ore block mined. */
    public static final int ORE_RESONANCE = Resonance.ORE_RESONANCE;

    public static boolean evolves(ItemStack s) {
        return Stages.evolves(s);
    }

    public static SetId setOf(Item item) {
        return Stages.setOf(item);
    }

    public static SetId setOf(ItemStack s) {
        return Stages.setOf(s);
    }

    public static int stage(ItemStack s) {
        return Stages.stage(s);
    }

    public static int resonance(ItemStack s) {
        return Stages.resonance(s);
    }

    public static int required(ItemStack s) {
        return Stages.required(s);
    }

    public static boolean ready(ItemStack s) {
        return Stages.ready(s);
    }

    public static ItemStack evolve(ItemStack s) {
        return Stages.evolve(s);
    }

    public static void reset(ItemStack s) {
        Stages.reset(s);
    }

    public static ItemStack asFirstStage(ItemStack s) {
        return Stages.asFirstStage(s);
    }

    public static boolean isStageModifier(ResourceLocation id) {
        return Stages.isStageModifier(id);
    }

    public static List<StationRecipe.Mat> matsFor(ItemStack s) {
        return EvolutionCosts.matsFor(s);
    }

    public static void recipes() {
        EvolutionCosts.recipes();
    }

    public static ItemStack sample(Item piece, Element elementOrNull, int stage) {
        return EvolutionCosts.sample(piece, elementOrNull, stage);
    }

    public static int worth(LivingEntity victim) {
        return Resonance.worth(victim);
    }

    public static List<ItemStack> addResonance(Player p, int amount) {
        return Resonance.addResonance(p, amount);
    }

    public static boolean resonate(ItemStack s, int amount, Level level) {
        return Resonance.resonate(s, amount, level);
    }

    public static void resonateHeld(ServerPlayer p, ItemStack s, int amount) {
        Resonance.resonateHeld(p, s, amount);
    }

    /** Lowest stage among a full set's pieces (0 without a full set): the set ability's strength. */
    public static int setStage(LivingEntity e) {
        if (ArmorSets.fullSet(e) == null) return 0;
        int min = MAX_STAGE;
        for (ItemStack s : ArmorSets.pieces(e)) min = Math.min(min, stage(s));
        return min;
    }

    // ------------------------------------------------------------------ stats

    /** Each stage adds armour and toughness to the piece, and from stage III some knockback resistance ({@link StageValues}). */
    @SubscribeEvent
    public static void attributes(ItemAttributeModifierEvent e) {
        ItemStack s = e.getItemStack();
        int st = stage(s);
        if (st < 2 || !(s.getItem() instanceof CelestialArmorItem a)) return;
        EquipmentSlot slot = a.getEquipmentSlot();
        EquipmentSlotGroup group = EquipmentSlotGroup.bySlot(slot);
        String n = slot.getName();
        e.addModifier(Attributes.ARMOR, new AttributeModifier(Stages.modifierId("armor_" + n), StageValues.armor(st), AttributeModifier.Operation.ADD_VALUE), group);
        e.addModifier(Attributes.ARMOR_TOUGHNESS, new AttributeModifier(Stages.modifierId("toughness_" + n), StageValues.toughness(st), AttributeModifier.Operation.ADD_VALUE), group);
        if (StageValues.knockback(st) > 0) {
            e.addModifier(Attributes.KNOCKBACK_RESISTANCE, new AttributeModifier(Stages.modifierId("knockback_" + n), StageValues.knockback(st),
                    AttributeModifier.Operation.ADD_VALUE), group);
        }
    }

    // ------------------------------------------------------------------ tooltip

    /** Stage, resonance bar and what the next evolution needs. */
    public static void tooltip(ItemStack s, List<Component> lines) {
        int st = stage(s);
        if (st < 1) return;
        lines.add(Component.translatable("tooltip.celestialascent.stage", Numerals.roman(st))
                .withStyle(st >= MAX_STAGE ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.AQUA));
        if (st >= MAX_STAGE) {
            lines.add(Component.literal(" ").append(Component.translatable("tooltip.celestialascent.max_stage")).withStyle(ChatFormatting.DARK_PURPLE));
            return;
        }
        int res = resonance(s), need = required(s);
        int filled = Math.round(20f * res / need);
        Component bar = Component.literal("|".repeat(filled)).withStyle(ChatFormatting.LIGHT_PURPLE)
                .append(Component.literal("|".repeat(20 - filled)).withStyle(ChatFormatting.DARK_GRAY));
        lines.add(Component.literal(" ").append(bar).append(Component.literal(" ")).append(
                Component.translatable("tooltip.celestialascent.resonance", res, need).withStyle(ChatFormatting.GRAY)));
        ItemStack station = EvolutionCosts.stationFor(s);
        if (res >= need && station != null) {
            lines.add(Component.literal(" ").append(Component.translatable("tooltip.celestialascent.ready", station.getHoverName())).withStyle(ChatFormatting.GREEN));
            for (StationRecipe.Mat m : matsFor(s)) {
                ItemStack[] options = m.ingredient().getItems();
                if (options.length == 0) continue;
                lines.add(Component.literal("   " + m.count() + " × ").append(options[0].getHoverName()).withStyle(ChatFormatting.GRAY));
            }
        } else {
            String hint = !(s.getItem() instanceof CelestialWeapon w) ? "resonance_hint" : w.kind() == WeaponKind.MULTITOOL ? "resonance_hint_tool" : "resonance_hint_weapon";
            lines.add(Component.literal(" ").append(Component.translatable("tooltip.celestialascent." + hint)).withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    /** All evolvable armour items (for tests and the codex). */
    public static List<Item> pieces() {
        List<Item> out = new ArrayList<>();
        for (var holder : com.celestialascent.core.CAReg.ITEMS.getEntries()) if (holder.get() instanceof CelestialArmorItem) out.add(holder.get());
        return out;
    }
}
```

The tooltip's two changes are output-neutral at `MAX_STAGE` 3: `Numerals.roman(st)` reads I/II/III as the inline ternary did, and `st >= MAX_STAGE` is today's `st == 3`. The station line asked `EVOLUTIONS.containsKey(setOf(s))` and the set's station; `stationFor` gives the same station for every piece below its last stage (`step` is null only at the last stage, where the method returned already).

- [ ] **Step 8: The weapons' stage damage from `StageValues`**

In `src/main/java/com/celestialascent/weapons/Weapons.java` (Edit tool, CRLF), line 203, replace

```java
            double total = WeaponTier.of(w.set()).damage(w.kind()) + (stage - 1);
```

by

```java
            double total = WeaponTier.of(w.set()).damage(w.kind()) + com.celestialascent.evolution.StageValues.weaponDamage(w.set(), stage);
```

and in the javadoc above `attributes` (line 196) replace `(II +1, III +2;` by `(evolution.StageValues, per weapon family: II +1, III +2;`.

- [ ] **Step 9: Compile and run the test**

Run: `./gradlew runGameTestServer -PtestOnly=':thesplitkeepsidsvaluesandnumerals$|^defaultbatch:(killsfillresonance|stationcompletesevolution|titanevolutionneedsitsownelement|stagesaddarmor|tierstatsandmining|weaponresonanceandevolution|titanweaponinfusion)$'`
Expected: `All 8 required tests passed :)` (the new test and seven of `ArmorStageTests` and `WeaponTests`, which pin the moved logic). If the batch name of those tests is not `defaultbatch`, run `grep -n "batch" src/main/java/com/celestialascent/test/ArmorStageTests.java` and adapt the regex (they carry no `batch`, so GameTest puts them in `defaultBatch`; `TestFilter` matches case-insensitively).

- [ ] **Step 10: Mutation checks**

1. In `Numerals`, write `"IIII"` for `"IV"`. Run the new test. Expected: FAIL, `the numeral of 4: expected IV but was IIII`. Restore.
2. In `EvolutionCosts.recipes()`, swap the Imperial step's two materials (`ENDER_GEAR` 2 first). Run the new test. Expected: FAIL, `3 Imperial Plating first`. Restore.
3. In `StageValues`, write `TOUGHNESS = {0, 1, 1}`. Run the new test. Expected: FAIL, `stage II: +0.5 toughness: expected 0.5 but was 1.0`. Restore.
4. In `StageValues`, give the stellar family `new int[]{0, 2, 2}`. Run the new test. Expected: FAIL, `stage II: +1 damage, stellar: expected 1 but was 2`. Restore.

- [ ] **Step 11: The full suite**

Run: `./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t02/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t02/suite.log`
Expected: `All 1913 required tests passed :)`.

- [ ] **Step 12: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: exactly ` M src/main/java/com/celestialascent/armor/ArmorStages.java`, ` M src/main/java/com/celestialascent/boss/ascension/AscensionTier.java`, ` M src/main/java/com/celestialascent/weapons/Weapons.java`, `?? src/main/java/com/celestialascent/evolution/`, `?? src/main/java/com/celestialascent/test/EvolutionSplitTests.java` (runData changes nothing: `EmcGen` builds the same recipes through the `ArmorStages.recipes()` delegate, and evolutions are left out of the EMC conversions).

- [ ] **Step 13: Encodings check** (header), with `t02`. Also: `python -I -c "b=open('src/main/java/com/celestialascent/armor/ArmorStages.java','rb').read(); print(b.count(b'\r\n'), b.count(b'\n'))"`: two equal numbers.

- [ ] **Step 14: Commit**

Message file `S\t02\msg.txt`:

```
C1 Task 2: the evolution package, the stage logic out of ArmorStages

Stages (components, thresholds, MAX_STAGE, evolve, the stage-modifier
ids), Resonance (worth, resonating, the kill listener), EvolutionCosts
(a step per set and stage, the station recipes in their old order),
StageValues (armour, toughness, knockback, and weapon damage per
weapon family, alike in every family at stages I to III) and Numerals
(AscensionTier delegates). ArmorStages keeps the armour's own parts and
one-line delegates; ids, numbers and recipes unchanged, MAX_STAGE 3.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/evolution src/main/java/com/celestialascent/armor/ArmorStages.java src/main/java/com/celestialascent/boss/ascension/AscensionTier.java src/main/java/com/celestialascent/weapons/Weapons.java src/main/java/com/celestialascent/test/EvolutionSplitTests.java && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t02/msg.txt`

---

### Task 3: Stages IV and V: `MAX_STAGE` 5 with its thresholds, values, weapon rows, recast cooldowns, costs and numerals

**Spec:** §1.1 (resonance 4000/8000), §1.2 (costs and stations, amendment 1), §1.3 (fixed values, the weapon rows), §1.4 (old saves), §1.5 (fairness), §1.7 (the numerals in the tooltip, the message and the set-stage lines), §2.3 (the recast formulas), §6.2 (C1 tests). **Decisions:** B.1 (two splitters of one boss in one slot), C.1 (one task raises `MAX_STAGE` with everything that breaks without it), D.1 (the start values), F (numerals I–V everywhere, the set-stage keys .4/.5). **Adaptations:** A3 (the tide, storm and magma rows continue their step), A4 (the Ender cooldown's floor 60, the Void pierce cap 0.5 as named constants), A5 (the recast floors 20 and 13).

The commit that raises `MAX_STAGE` to 5 takes every place that reads a stage: the thresholds, the cost table (stage IV at the set's station with two splitters of one listed boss, stage V at the Ascension Altar for every set), the armour and weapon values, the eleven weapon rows and their clamp, the blink and dash cooldowns (which reached 0 at stage V), the tooltip's numeral and colour, the station's "evolved" message and the set-stage lines (`%s`, from `Numerals`). No stage IV or V ever reads stage III's costs or values.

The recast changes set stages II and III too, as spec §2.3 lists them (the coordinator's answer Q3: follow the spec; BALANCE lists it under "Changed for existing gear", Task 1): the blink every 80 and 64 ticks (was 75 and 50), the dash every 64 and 51 (was 60 and 40). The set-stage texts say the new times.

From this task until Task 19 the Codex's set-stage list ("Void: II dash every 3 s, III every 2 s") and its weapons section ("stage I / II / III") are stale. That is fine inside the branch; build no preview jar in between.

The stage IV/V lines of each set's tooltip name the abilities Tasks 7 to 11 build; until those tasks they describe what is coming (one line per stage, as the stage II/III lines do).

The weapons' stage damage is laid out per weapon family (Task 2's `StageValues.weaponDamage(family, stage)`; the coordinator's decision R1): this task gives every family the spec's +3 and +4, and its test holds the bounds the bench (Task 20) may tune within, so Task 20 changes only numbers.

**Files:**
- Modify: `src/main/java/com/celestialascent/evolution/Stages.java` (LF: `MAX_STAGE`, `REQUIRED`)
- Modify: `src/main/java/com/celestialascent/evolution/StageValues.java` (LF: the IV/V entries, `WEAPON_DAMAGE_CAP`)
- Modify: `src/main/java/com/celestialascent/evolution/EvolutionCosts.java` (LF: the IV/V steps, `splitters`, `stageFive`)
- Modify: `src/main/java/com/celestialascent/weapons/WeaponAbilities.java` (CRLF: lines 72–92, the rows and `i()`)
- Modify: `src/main/java/com/celestialascent/weapons/WeaponTooltip.java` (CRLF: line 48, the Ender Strike's cooldown with its decimals)
- Modify: `src/main/java/com/celestialascent/empire/ImperialAbilities.java` (CRLF: lines 20–33, the recast, public)
- Modify: `src/main/java/com/celestialascent/abyss/VoidAbilities.java` (CRLF: line 26 and line 70, the recast)
- Modify: `src/main/java/com/celestialascent/core/station/StationBlockEntity.java` (CRLF: lines 165–170, `evolvedMessage`)
- Modify: `src/main/java/com/celestialascent/armor/CelestialArmorItem.java` (CRLF: lines 63–68, the numeral argument)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java` (CRLF: lines 344–353), `src/main/java/com/celestialascent/datagen/LangGenDe.java` (CRLF: lines 370–379): every `set_stage` line with `%s`, the .4/.5 lines, the new times
- Modify: `src/main/java/com/celestialascent/test/ArmorStageTests.java` (CRLF: line 73)
- Modify: `src/main/java/com/celestialascent/test/AscensionBenchTests.java` (LF: the class javadoc's lines 38–40 and `gearStage`'s javadoc at line 108 only; Task 20 changes the bench)
- Test: `src/main/java/com/celestialascent/test/StageFiveTests.java` (new, LF, batch `c1_stages`, 11 tests)
- Generated: `src/generated/resources/assets/celestialascent/lang/en_us.json`, `de_de.json`

- [ ] **Step 1: The failing tests**

Create `src/main/java/com/celestialascent/test/StageFiveTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidAbilities;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.SetId;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.difficulty.GearScore;
import com.celestialascent.core.CAReg;
import com.celestialascent.core.station.StationBlockEntity;
import com.celestialascent.core.station.StationRecipe;
import com.celestialascent.core.station.StationType;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.ImperialAbilities;
import com.celestialascent.evolution.EvolutionCosts;
import com.celestialascent.evolution.Resonance;
import com.celestialascent.evolution.StageValues;
import com.celestialascent.evolution.Stages;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.MagmaTitan;
import com.celestialascent.titans.TitanArmorItem;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.TrialItems;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.WeaponAbilities;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.WeaponTier;
import com.celestialascent.weapons.Weapons;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Stages IV and V (C1, spec §1): resonance 4000 and 8000, stage IV at the set's station with two splitters of one of the
 * set's bosses, stage V at the Ascension Altar with a Spark of the First and a Trial Star, the values and weapon rows at
 * IV and V, the recast cooldowns, the gear score, old pieces and the numerals.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class StageFiveTests {
    private StageFiveTests() {}

    static final String STAGES = "c1_stages";

    static ItemStack at(Item item, int stage, int resonance) {
        ItemStack s = new ItemStack(item);
        s.set(Stages.STAGE.get(), stage);
        if (resonance > 0) s.set(Stages.RESONANCE.get(), resonance);
        return s;
    }

    static ItemStack titanAt(Item item, Element e, int stage, int resonance) {
        ItemStack s = at(item, stage, resonance);
        s.set(Titans.ELEMENT.get(), e);
        return s;
    }

    static ItemStack splitters(String boss, int n) {
        return AscensionItems.splitter(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, boss), n);
    }

    static ItemStack of(java.util.function.Supplier<? extends net.minecraft.world.level.ItemLike> item, int n) {
        return new ItemStack(item.get(), n);
    }

    /** The stage a station's recipe for these slots gives, or 0 when the station refuses them. */
    static int evolveAt(StationType station, ItemStack base, ItemStack... mats) {
        StationRecipe r = station.find(base, List.of(mats));
        return r == null ? 0 : Stages.stage(r.result().apply(base.copy()));
    }

    /** Each set's own station: where its stage IV is done (stage V is the Ascension Altar's for every set). */
    static final Map<SetId, StationType> STATION = Map.of(SetId.TITAN, Titans.FORGE, SetId.IMPERIAL, Empire.FORGE, SetId.STELLAR,
            Stars.SKY_ALTAR_TYPE, SetId.VOID, Abyss.INFUSER, SetId.ASCENDANT, Abyss.ASCENSION);

    /**
     * Every evolving item (the 20 armour pieces and the 15 weapons; titan pieces and titan swords and battleaxes in each of
     * the four elements: 53 cases) at stage {@code from} with full resonance: its step is at the right station (its set's
     * at III, the Ascension Altar at IV), and that station takes it one stage on with each slot's first listed material.
     * The problems found, empty when every case holds.
     */
    static List<String> everyItemsStep(int from) {
        List<String> problems = new ArrayList<>();
        int cases = 0;
        for (var holder : CAReg.ITEMS.getEntries()) {
            Item item = holder.get();
            SetId set = Stages.setOf(item);
            if (set == null) continue;
            boolean elemental = item instanceof TitanArmorItem || (item instanceof CelestialWeapon w && set == SetId.TITAN && w.kind().fights());
            for (Element el : elemental ? Element.values() : new Element[]{null}) {
                cases++;
                String name = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getPath() + (el == null ? "" : "/" + el);
                ItemStack base = EvolutionCosts.sample(item, el, from);
                EvolutionCosts.Step step = EvolutionCosts.step(base);
                StationType want = from >= 4 ? Abyss.ASCENSION : STATION.get(set);
                if (step == null || step.station() != want) {
                    problems.add(name + ": not at its station");
                    continue;
                }
                ItemStack[] mats = step.mats().stream().map(m -> m.ingredient().getItems()[0].copyWithCount(m.count())).toArray(ItemStack[]::new);
                if (evolveAt(want, base, mats) != from + 1) problems.add(name + ": its own materials do not take it to stage " + (from + 1));
            }
        }
        if (cases != 53) problems.add(cases + " cases, not 53");
        return problems;
    }

    /** Spec §1.1: 600, 1800, 4000, 8000; full resonance stops at what the next stage needs; stage V is the last. */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void resonanceLeadsToStagesFourAndFive(GameTestHelper h) {
        CoreTests.eq(h, 5, Stages.MAX_STAGE, "five stages");
        int[] need = {600, 1800, 4000, 8000, 0};
        for (int st = 1; st <= 5; st++) {
            CoreTests.eq(h, need[st - 1], Stages.required(at(Empire.HELMET.get(), st, 0)), "resonance to leave stage " + st);
        }
        ItemStack three = at(Empire.HELMET.get(), 3, 0);
        Resonance.resonate(three, 100_000, h.getLevel());
        CoreTests.eq(h, 4000, Stages.resonance(three), "a stage III piece fills up to stage IV's 4000");
        h.assertTrue(Stages.ready(three), "and is ready");
        ItemStack four = at(Empire.HELMET.get(), 4, 7999);
        h.assertFalse(Stages.ready(four), "7999 of 8000 is not ready");
        ItemStack five = Stages.evolve(at(Empire.HELMET.get(), 4, 8000));
        CoreTests.eq(h, 5, Stages.stage(five), "IV evolves into V");
        h.assertFalse(Stages.ready(five) || Resonance.resonate(five, 1000, h.getLevel()), "nothing grows past stage V");
        CoreTests.eq(h, 5, Stages.stage(Stages.evolve(five)), "V stays V");
        h.succeed();
    }

    /**
     * Spec §1.4: the stage codec reads 1 to 5 (old saves' 2 and 3 unchanged), refuses 0 and 6; a stage III piece with
     * stage IV's resonance evolves on at its station, a stage II piece still evolves with stage III's old materials.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void oldPiecesReadAndEvolveOn(GameTestHelper h) {
        var codec = Stages.STAGE.get().codecOrThrow();
        for (int st = 1; st <= 5; st++) {
            CoreTests.eq(h, st, codec.parse(NbtOps.INSTANCE, IntTag.valueOf(st)).getOrThrow(), "stage " + st + " reads");
        }
        h.assertTrue(codec.parse(NbtOps.INSTANCE, IntTag.valueOf(6)).error().isPresent(), "stage 6 is refused");
        h.assertTrue(codec.parse(NbtOps.INSTANCE, IntTag.valueOf(0)).error().isPresent(), "stage 0 is refused");
        ItemStack two = at(Abyss.VOID_HELMET.get(), 2, 1800);
        CoreTests.eq(h, 3, evolveAt(Abyss.INFUSER, two, of(Abyss.PRIMORDIAL_CORE, 1), of(Abyss.VOID_ESSENCE, 12)), "II to III as before");
        ItemStack three = at(Abyss.VOID_HELMET.get(), 3, 4000);
        CoreTests.eq(h, 4, evolveAt(Abyss.INFUSER, three, splitters("void_sovereign", 2), of(Abyss.PRIMORDIAL_CORE, 1)), "an old stage III piece goes on to IV");
        CoreTests.eq(h, 0, evolveAt(Abyss.INFUSER, at(Abyss.VOID_HELMET.get(), 3, 3999), splitters("void_sovereign", 2), of(Abyss.PRIMORDIAL_CORE, 1)),
                "not without full resonance");
        CoreTests.eq(h, 0, evolveAt(Abyss.INFUSER, three, of(Abyss.PRIMORDIAL_CORE, 1), of(Abyss.VOID_ESSENCE, 12)), "never with stage III's materials");
        h.succeed();
    }

    /**
     * Spec §1.2 with amendment 1: stage IV at the set's own station, two splitters of one listed boss in the first slot,
     * then the set's material; another set's boss, a single splitter, a plain splitter and the wrong station are refused;
     * and every evolving item's stage IV at its set's station ({@link #everyItemsStep}).
     */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void stageFourAtTheSetStations(GameTestHelper h) {
        ItemStack imp = at(Empire.CHESTPLATE.get(), 3, 4000);
        for (String boss : List.of("sentinel_construct", "ender_colossus")) {
            CoreTests.eq(h, 4, evolveAt(Empire.FORGE, imp, splitters(boss, 2), of(Empire.COLOSSUS_CORE, 1), of(Empire.IMPERIAL_PLATING, 3)), "Imperial with " + boss);
        }
        CoreTests.eq(h, 0, evolveAt(Empire.FORGE, imp, splitters("ender_colossus", 1), of(Empire.COLOSSUS_CORE, 1), of(Empire.IMPERIAL_PLATING, 3)), "one splitter is not two");
        CoreTests.eq(h, 0, evolveAt(Empire.FORGE, imp, splitters("astral_seraph", 2), of(Empire.COLOSSUS_CORE, 1), of(Empire.IMPERIAL_PLATING, 3)), "a Celestial's splitter is not the Empire's");
        CoreTests.eq(h, 0, evolveAt(Empire.FORGE, imp, of(AscensionItems.SPLITTER, 2), of(Empire.COLOSSUS_CORE, 1), of(Empire.IMPERIAL_PLATING, 3)), "a plain splitter names no boss");
        ItemStack stel = at(Stars.LEGGINGS.get(), 3, 4000);
        for (String boss : List.of("astral_seraph", "nebula_leviathan", "sun_herald")) {
            CoreTests.eq(h, 4, evolveAt(Stars.SKY_ALTAR_TYPE, stel, splitters(boss, 2), of(Stars.STAR_CORE, 1)), "Stellar with " + boss);
        }
        CoreTests.eq(h, 0, evolveAt(Stars.SKY_ALTAR_TYPE, stel, splitters("void_sovereign", 2), of(Stars.STAR_CORE, 1)), "the Sovereign's splitter is the Void set's");
        ItemStack vd = at(Abyss.VOID_BOOTS.get(), 3, 4000);
        CoreTests.eq(h, 4, evolveAt(Abyss.INFUSER, vd, splitters("void_sovereign", 2), of(Abyss.PRIMORDIAL_CORE, 1)), "Void with the Sovereign's");
        CoreTests.eq(h, 0, evolveAt(Abyss.INFUSER, vd, splitters("first_ascendant", 2), of(Abyss.PRIMORDIAL_CORE, 1)), "the First Ascendant's is the Ascendant set's");
        ItemStack asc = at(Abyss.ASC_HELMET.get(), 3, 4000);
        CoreTests.eq(h, 4, evolveAt(Abyss.ASCENSION, asc, splitters("first_ascendant", 2), of(Abyss.PRIMORDIAL_CORE, 1), of(Stars.STAR_CORE, 1)), "Ascendant at the altar");
        CoreTests.eq(h, 0, evolveAt(Abyss.ASCENSION, imp, splitters("sentinel_construct", 2), of(Empire.COLOSSUS_CORE, 1), of(Empire.IMPERIAL_PLATING, 3)),
                "an Imperial piece's stage IV is not done at the altar");
        ItemStack sword = at(Weapons.get(SetId.STELLAR, WeaponKind.SWORD).get(), 3, 4000);
        CoreTests.eq(h, 4, evolveAt(Stars.SKY_ALTAR_TYPE, sword, splitters("sun_herald", 2), of(Stars.STAR_CORE, 1)), "a Stellar sword like its set");
        CoreTests.eq(h, List.of(), everyItemsStep(3), "every evolving item's stage IV");
        h.succeed();
    }

    /** Titan items follow their element: its titan's splitters and its cores; the titan multitool takes any titan's and any core. */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void titanStageFourFollowsTheElement(GameTestHelper h) {
        ItemStack frost = titanAt(Titans.HELMET.get(), Element.FROST, 3, 4000);
        CoreTests.eq(h, 4, evolveAt(Titans.FORGE, frost, splitters("frost_titan", 2), of(Titans.CORES.get(Element.FROST), 2)), "frost: the Frost Titan's and frost cores");
        CoreTests.eq(h, 0, evolveAt(Titans.FORGE, frost, splitters("tide_titan", 2), of(Titans.CORES.get(Element.FROST), 2)), "frost: not the Tide Titan's");
        CoreTests.eq(h, 0, evolveAt(Titans.FORGE, frost, splitters("frost_titan", 2), of(Titans.CORES.get(Element.MAGMA), 2)), "frost: not magma cores");
        CoreTests.eq(h, 0, evolveAt(Titans.FORGE, frost, splitters("frost_titan", 2), of(Titans.CORES.get(Element.FROST), 1)), "frost: two cores");
        ItemStack axe = titanAt(Weapons.get(SetId.TITAN, WeaponKind.BATTLEAXE).get(), Element.STORM, 3, 4000);
        CoreTests.eq(h, 4, evolveAt(Titans.FORGE, axe, splitters("storm_titan", 2), of(Titans.CORES.get(Element.STORM), 2)), "a storm battleaxe: the Storm Titan's");
        CoreTests.eq(h, 0, evolveAt(Titans.FORGE, axe, splitters("magma_titan", 2), of(Titans.CORES.get(Element.STORM), 2)), "a storm battleaxe: not the Magma Titan's");
        ItemStack tool = at(Weapons.get(SetId.TITAN, WeaponKind.MULTITOOL).get(), 3, 4000);
        CoreTests.eq(h, 4, evolveAt(Titans.FORGE, tool, splitters("magma_titan", 2), of(Titans.CORES.get(Element.TIDE), 2)), "the multitool: any titan's, any core");
        CoreTests.eq(h, 0, evolveAt(Titans.FORGE, tool, splitters("sentinel_construct", 2), of(Titans.CORES.get(Element.TIDE), 2)), "the multitool: only a titan's");
        h.succeed();
    }

    /**
     * Stage V at the Ascension Altar for every set: a Spark, a Trial Star, then the set's material; never at a set's own
     * station; and every evolving item's stage V there ({@link #everyItemsStep}).
     */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void stageFiveAtTheAscensionAltar(GameTestHelper h) {
        ItemStack spark = of(Ascendant.SPARK_OF_THE_FIRST, 1), star = of(TrialItems.TRIAL_STAR, 1);
        Map<Item, ItemStack> material = Map.of(Empire.HELMET.get(), of(Empire.COLOSSUS_CORE, 1), Stars.HELMET.get(), of(Stars.STAR_CORE, 1),
                Abyss.VOID_HELMET.get(), of(Abyss.PRIMORDIAL_CORE, 1), Abyss.ASC_HELMET.get(), of(Empire.DRAGON_HEART, 1));
        for (var e : material.entrySet()) {
            ItemStack four = at(e.getKey(), 4, 8000);
            CoreTests.eq(h, 5, evolveAt(Abyss.ASCENSION, four, spark, star, e.getValue()), e.getKey() + ": V at the altar");
            CoreTests.eq(h, 0, evolveAt(Abyss.ASCENSION, four, spark, e.getValue()), e.getKey() + ": not without the Trial Star");
        }
        ItemStack imp = at(Empire.HELMET.get(), 4, 8000);
        CoreTests.eq(h, 0, evolveAt(Empire.FORGE, imp, spark, star, of(Empire.COLOSSUS_CORE, 1)), "not at the Imperial Forge");
        ItemStack frost = titanAt(Titans.CHESTPLATE.get(), Element.FROST, 4, 8000);
        CoreTests.eq(h, 5, evolveAt(Abyss.ASCENSION, frost, spark, star, of(Titans.CORES.get(Element.FROST), 2)), "titan: two cores of its element");
        CoreTests.eq(h, 0, evolveAt(Abyss.ASCENSION, frost, spark, star, of(Titans.CORES.get(Element.TIDE), 2)), "titan: not another element's");
        ItemStack tool = at(Weapons.get(SetId.TITAN, WeaponKind.MULTITOOL).get(), 4, 8000);
        CoreTests.eq(h, 5, evolveAt(Abyss.ASCENSION, tool, spark, star, of(Titans.CORES.get(Element.MAGMA), 2)), "the titan multitool: any two cores");
        CoreTests.eq(h, 0, evolveAt(Abyss.ASCENSION, at(Empire.HELMET.get(), 4, 7999), spark, star, of(Empire.COLOSSUS_CORE, 1)), "not without full resonance");
        CoreTests.eq(h, List.of(), everyItemsStep(4), "every evolving item's stage V");
        h.succeed();
    }

    private static double sum(ItemStack s, EquipmentSlot slot, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr) {
        double[] out = {0};
        s.forEachModifier(slot, (a, mod) -> {
            if (a.is(attr)) out[0] += mod.amount();
        });
        return out[0];
    }

    /**
     * Spec §1.3: per piece +3 armour, +1.5 toughness, +0.10 knockback resistance at IV; +4, +2, +0.15 at V, on top of what
     * the piece has at stage I (the Imperial set's own 0.2 knockback resistance a piece among it); stage modifier ids.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void armourValuesAtStagesFourAndFive(GameTestHelper h) {
        double[] armor = {0, 1, 2, 3, 4}, tough = {0, 0.5, 1, 1.5, 2}, kb = {0, 0, 0.05, 0.10, 0.15};
        ItemStack one = new ItemStack(Empire.CHESTPLATE.get());
        double a1 = sum(one, EquipmentSlot.CHEST, Attributes.ARMOR), t1 = sum(one, EquipmentSlot.CHEST, Attributes.ARMOR_TOUGHNESS),
                k1 = sum(one, EquipmentSlot.CHEST, Attributes.KNOCKBACK_RESISTANCE);
        for (int st = 1; st <= 5; st++) {
            ItemStack s = at(Empire.CHESTPLATE.get(), st, 0);
            GearScoreTests.near(h, a1 + armor[st - 1], sum(s, EquipmentSlot.CHEST, Attributes.ARMOR), 1e-9, "armour at stage " + st);
            GearScoreTests.near(h, t1 + tough[st - 1], sum(s, EquipmentSlot.CHEST, Attributes.ARMOR_TOUGHNESS), 1e-9, "toughness at stage " + st);
            GearScoreTests.near(h, k1 + kb[st - 1], sum(s, EquipmentSlot.CHEST, Attributes.KNOCKBACK_RESISTANCE), 1e-9, "knockback resistance at stage " + st);
            CoreTests.eq(h, armor[st - 1], StageValues.armor(st), "StageValues.armor(" + st + ")");
        }
        boolean[] ids = {false};
        at(Empire.CHESTPLATE.get(), 5, 0).forEachModifier(EquipmentSlot.CHEST, (a, mod) -> {
            // Every modifier is visited (the piece's own knockback resistance too): any one of them with the stage id will do.
            if (a.is(Attributes.KNOCKBACK_RESISTANCE)) ids[0] |= Stages.isStageModifier(mod.id()) && mod.id().getPath().equals("stage_knockback_chest");
        });
        h.assertTrue(ids[0], "stage V's knockback resistance has a stage modifier id");
        h.succeed();
    }

    /** A weapon family's damage over its stage I, stage by stage I to V ({@link StageValues#weaponDamage}). */
    static List<Integer> damageRow(SetId family) {
        return IntStream.rangeClosed(1, 5).mapToObj(st -> StageValues.weaponDamage(family, st)).toList();
    }

    /**
     * Spec §1.3 and decision D.2 as extended (the coordinator's decision R1): swords and battleaxes of every weapon family
     * get what StageValues gives them, the spec's +3 and +4 to start with; in each family III's +2 < IV < V, V at most
     * {@link StageValues#WEAPON_DAMAGE_CAP}; a later family's sword (battleaxe) at stage V deals at least an earlier one's
     * (titan, imperial, stellar, void, ascendant; base damage plus bonus). The multitool +3 and +4 mining speed (never
     * tuned); Tide's knockback 2.5 and 3.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void weaponValuesAtStagesFourAndFive(GameTestHelper h) {
        // The start values (spec §1.3, decision D.1): +1 a stage in every family; only the tier bench's tuning moves IV and V.
        for (SetId family : SetId.values()) CoreTests.eq(h, List.of(0, 1, 2, 3, 4), damageRow(family), family.key + "'s weapon damage by stage");
        List<String> problems = new ArrayList<>();
        for (SetId family : SetId.values()) {
            List<Integer> d = damageRow(family);
            if (!d.subList(0, 3).equals(List.of(0, 1, 2)) || d.get(3) <= d.get(2) || d.get(4) <= d.get(3) || d.get(4) > StageValues.WEAPON_DAMAGE_CAP) {
                problems.add(family.key + " " + d);
            }
            for (WeaponKind kind : List.of(WeaponKind.SWORD, WeaponKind.BATTLEAXE)) {
                Item weapon = Weapons.get(family, kind).get();
                double d1 = sum(new ItemStack(weapon), EquipmentSlot.MAINHAND, Attributes.ATTACK_DAMAGE);
                for (int st = 1; st <= 5; st++) {
                    double applied = sum(at(weapon, st, 0), EquipmentSlot.MAINHAND, Attributes.ATTACK_DAMAGE);
                    if (Math.abs(applied - (d1 + StageValues.weaponDamage(family, st))) > 1e-9) problems.add(family.key + " " + kind.key + " at stage " + st + ": " + applied);
                }
            }
        }
        for (WeaponKind kind : List.of(WeaponKind.SWORD, WeaponKind.BATTLEAXE)) {
            for (int f = 1; f < SetId.values().length; f++) {
                SetId earlier = SetId.values()[f - 1], later = SetId.values()[f];
                int a = WeaponTier.of(earlier).damage(kind) + StageValues.weaponDamage(earlier, 5), b = WeaponTier.of(later).damage(kind) + StageValues.weaponDamage(later, 5);
                if (b < a) problems.add(later.key + " " + kind.key + " at stage V (" + b + ") below " + earlier.key + "'s (" + a + ")");
            }
        }
        CoreTests.eq(h, List.of(), problems, "the weapon families' stage damage and its bounds");
        Item tool = Weapons.get(SetId.VOID, WeaponKind.MULTITOOL).get();
        float m1 = new ItemStack(tool).getDestroySpeed(Blocks.STONE.defaultBlockState());
        for (int st = 1; st <= 5; st++) {
            GearScoreTests.near(h, m1 + (st - 1), at(tool, st, 0).getDestroySpeed(Blocks.STONE.defaultBlockState()), 1e-6, "mining speed at stage " + st);
        }
        ItemStack tide = titanAt(Weapons.get(SetId.TITAN, WeaponKind.SWORD).get(), Element.TIDE, 5, 0);
        GearScoreTests.near(h, 3, sum(tide, EquipmentSlot.MAINHAND, Attributes.ATTACK_KNOCKBACK), 1e-9, "Tide's knockback at stage V");
        h.succeed();
    }

    /** Spec §1.3: every weapon row has five entries, each rising (the Ender cooldown falling to its floor), at the design values. */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void weaponRowsRiseWithTheirFloors(GameTestHelper h) {
        List<String> problems = new ArrayList<>();
        for (int st = 2; st <= 5; st++) {
            int p = st - 1;
            if (WeaponAbilities.frostTicks(st) <= WeaponAbilities.frostTicks(p)) problems.add("frost at " + st);
            if (WeaponAbilities.tideKnockback(st) <= WeaponAbilities.tideKnockback(p)) problems.add("tide at " + st);
            if (WeaponAbilities.stormTargets(st) <= WeaponAbilities.stormTargets(p)) problems.add("storm targets at " + st);
            if (WeaponAbilities.stormShare(st) <= WeaponAbilities.stormShare(p)) problems.add("storm share at " + st);
            if (WeaponAbilities.magmaSeconds(st) <= WeaponAbilities.magmaSeconds(p)) problems.add("magma at " + st);
            if (WeaponAbilities.enderRange(st) <= WeaponAbilities.enderRange(p)) problems.add("ender range at " + st);
            if (WeaponAbilities.enderCooldown(st) >= WeaponAbilities.enderCooldown(p)) problems.add("ender cooldown at " + st);
            if (WeaponAbilities.starDamage(st) <= WeaponAbilities.starDamage(p)) problems.add("star damage at " + st);
            if (WeaponAbilities.voidPierce(st) <= WeaponAbilities.voidPierce(p)) problems.add("void pierce at " + st);
            if (WeaponAbilities.voidHeal(st) <= WeaponAbilities.voidHeal(p)) problems.add("void heal at " + st);
            if (WeaponAbilities.oreRadius(st) <= WeaponAbilities.oreRadius(p)) problems.add("ore radius at " + st);
            if (WeaponAbilities.enderCooldown(st) < WeaponAbilities.ENDER_COOLDOWN_FLOOR) problems.add("ender cooldown below its floor at " + st);
            if (WeaponAbilities.voidPierce(st) > WeaponAbilities.VOID_PIERCE_CAP + 1e-6) problems.add("void pierce above its cap at " + st);
        }
        CoreTests.eq(h, List.of(), problems, "rows that do not rise");
        CoreTests.eq(h, List.of(120, 140), List.of(WeaponAbilities.frostTicks(4), WeaponAbilities.frostTicks(5)), "frost IV/V");
        CoreTests.eq(h, List.of(12, 14, 100, 85), List.of(WeaponAbilities.enderRange(4), WeaponAbilities.enderRange(5),
                WeaponAbilities.enderCooldown(4), WeaponAbilities.enderCooldown(5)), "ender IV/V");
        CoreTests.eq(h, List.of(10f, 12f), List.of(WeaponAbilities.starDamage(4), WeaponAbilities.starDamage(5)), "star damage IV/V");
        CoreTests.eq(h, List.of(0.45f, 0.5f, 0.14f, 0.16f), List.of(WeaponAbilities.voidPierce(4), WeaponAbilities.voidPierce(5),
                WeaponAbilities.voidHeal(4), WeaponAbilities.voidHeal(5)), "void IV/V");
        CoreTests.eq(h, List.of(10, 11), List.of(WeaponAbilities.oreRadius(4), WeaponAbilities.oreRadius(5)), "ore radius IV/V");
        CoreTests.eq(h, WeaponAbilities.frostTicks(5), WeaponAbilities.frostTicks(9), "a stage above V reads V");
        h.succeed();
    }

    /** Spec §2.3: the blink 100/80/64/51/41 and the dash 80/64/51/41/33 ticks, never at or below their floors; the blink's range rises by 4. */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void recastCooldownsKeepTheirFloors(GameTestHelper h) {
        CoreTests.eq(h, List.of(100, 80, 64, 51, 41), List.of(ImperialAbilities.cooldown(1), ImperialAbilities.cooldown(2), ImperialAbilities.cooldown(3),
                ImperialAbilities.cooldown(4), ImperialAbilities.cooldown(5)), "the blink's cooldown by set stage");
        CoreTests.eq(h, List.of(12.0, 16.0, 20.0, 24.0, 28.0), List.of(ImperialAbilities.range(1), ImperialAbilities.range(2), ImperialAbilities.range(3),
                ImperialAbilities.range(4), ImperialAbilities.range(5)), "the blink's range by set stage");
        CoreTests.eq(h, List.of(80, 64, 51, 41, 33), List.of(VoidAbilities.dashCooldown(1), VoidAbilities.dashCooldown(2), VoidAbilities.dashCooldown(3),
                VoidAbilities.dashCooldown(4), VoidAbilities.dashCooldown(5)), "the dash's cooldown by set stage");
        for (int st = 1; st <= 5; st++) {
            h.assertTrue(ImperialAbilities.cooldown(st) > ImperialAbilities.COOLDOWN_FLOOR, "the blink above its floor at " + st);
            h.assertTrue(VoidAbilities.dashCooldown(st) > VoidAbilities.DASH_INVULNERABLE, "the dash above its 12 invulnerable ticks at " + st);
        }
        CoreTests.eq(h, ImperialAbilities.COOLDOWN_FLOOR, ImperialAbilities.cooldown(9), "the blink's floor holds past V");
        CoreTests.eq(h, VoidAbilities.DASH_FLOOR, VoidAbilities.dashCooldown(9), "the dash's floor holds past V");
        h.succeed();
    }

    /** Spec §1.5: a Titan set and a frost sword at stage V score exactly as at stage I; the applied values grew. */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void theGearScoreLeavesStagesFourAndFiveOut(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        FrostTitan frost = Titans.FROST_TITAN.get().create(h.getLevel());
        MagmaTitan magma = Titans.MAGMA_TITAN.get().create(h.getLevel());
        try {
            p.getInventory().clearContent();
            for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
                ItemStack s = BenchGear.enchanted(h.getLevel(), "celestialascent:titan_" + piece, Enchantments.PROTECTION, 0);
                p.setItemSlot(p.getEquipmentSlotForItem(s), s);
            }
            ItemStack sword = BenchGear.enchanted(h.getLevel(), "celestialascent:titan_sword", Enchantments.SHARPNESS, 0);
            sword.set(Titans.ELEMENT.get(), Element.FROST);
            p.getInventory().setItem(0, sword);
            p.getInventory().selected = 0;
            BenchGear.applyEquipment(p);
            double offense = GearScore.offense(p, magma), defense = GearScore.defense(p, frost, 9);
            double armor = GearScore.armor(p), toughness = GearScore.toughness(p);
            for (int st : new int[]{4, 5}) {
                for (EquipmentSlot slot : EquipmentSlot.values()) {
                    if (Stages.evolves(p.getItemBySlot(slot))) p.getItemBySlot(slot).set(Stages.STAGE.get(), st);
                }
                p.getInventory().getItem(0).set(Stages.STAGE.get(), st);
                BenchGear.applyEquipment(p);
                GearScoreTests.near(h, 9 + StageValues.weaponDamage(SetId.TITAN, st), p.getAttributeValue(Attributes.ATTACK_DAMAGE), 1e-6,
                        "applied: stage " + st + "'s damage is on the player");
                GearScoreTests.near(h, offense, GearScore.offense(p, magma), 0, "stage " + st + ": offense as at stage I");
                GearScoreTests.near(h, armor, GearScore.armor(p), 0, "stage " + st + ": armour as at stage I");
                GearScoreTests.near(h, toughness, GearScore.toughness(p), 0, "stage " + st + ": toughness as at stage I");
                GearScoreTests.near(h, defense, GearScore.defense(p, frost, 9), 0, "stage " + st + ": defense as at stage I");
            }
        } finally {
            frost.discard();
            magma.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Spec §1.7: the numerals I–V from one helper: the tooltip's stage line, the station's message, the set-stage lines'
     * argument; stage V is the last ("fully evolved"); every set-stage line has one %s in both languages and no lone %
     * (a line with an argument writes a percent sign as %%; a lone one makes the game show the raw template).
     */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void theNumeralsReadIToV(GameTestHelper h) {
        String[] want = {"I", "II", "III", "IV", "V"};
        for (int st = 1; st <= 5; st++) {
            List<Component> lines = new ArrayList<>();
            ArmorStages.tooltip(at(Empire.HELMET.get(), st, 0), lines);
            TranslatableContents t = (TranslatableContents) lines.get(0).getContents();
            CoreTests.eq(h, "tooltip.celestialascent.stage", t.getKey(), "the stage line at " + st);
            CoreTests.eq(h, want[st - 1], t.getArgs()[0], "the stage line's numeral at " + st);
        }
        List<Component> five = new ArrayList<>();
        ArmorStages.tooltip(at(Empire.HELMET.get(), 5, 0), five);
        h.assertTrue(five.get(1).getSiblings().stream()
                .anyMatch(c -> c.getContents() instanceof TranslatableContents tc && tc.getKey().equals("tooltip.celestialascent.max_stage")), "stage V is fully evolved");
        Component msg = StationBlockEntity.evolvedMessage(at(Empire.HELMET.get(), 4, 0));
        CoreTests.eq(h, "IV", ((TranslatableContents) msg.getContents()).getArgs()[1], "the station's message names stage IV");
        List<Component> item = new ArrayList<>();
        Empire.HELMET.get().appendHoverText(at(Empire.HELMET.get(), 5, 0), Item.TooltipContext.EMPTY, item, TooltipFlag.NORMAL);
        List<Object> setStageArgs = new ArrayList<>();
        for (Component line : item) {
            for (Component part : line.getSiblings()) {
                if (part.getContents() instanceof TranslatableContents tc && tc.getKey().startsWith("tooltip.celestialascent.set_stage.")) setStageArgs.add(tc.getArgs()[0]);
            }
        }
        CoreTests.eq(h, List.of("II", "III", "IV", "V"), setStageArgs, "the set-stage lines' numerals");
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        for (SetId set : SetId.values()) {
            for (int st = 2; st <= 5; st++) {
                String key = "tooltip.celestialascent.set_stage." + set.key + "." + st;
                String e = en.getOrDefault(key, ""), d = de.getOrDefault(key, "");
                h.assertTrue(e.startsWith("Set stage %s: ") && countArgs(e) == 1, "English " + key + ": " + e);
                h.assertTrue(d.startsWith("Set-Stufe %s: ") && countArgs(d) == 1, "German " + key + ": " + d);
                h.assertFalse(e.replace("%%", "").replace("%s", "").contains("%"), "no lone % in English " + key + ": " + e);
                h.assertFalse(d.replace("%%", "").replace("%s", "").contains("%"), "no lone % in German " + key + ": " + d);
            }
        }
        h.succeed();
    }

    private static int countArgs(String s) {
        return s.split("%s", -1).length - 1;
    }
}
```

Run: `./gradlew runGameTestServer -PtestOnly='^c1_stages:'`
Expected: compile errors: `cannot find symbol` for `StationBlockEntity.evolvedMessage`, `WeaponAbilities.ENDER_COOLDOWN_FLOOR`, `VOID_PIERCE_CAP`, `ImperialAbilities.cooldown` and `ImperialAbilities.range` (both package-private today), `COOLDOWN_FLOOR`, `VoidAbilities.dashCooldown`, `DASH_INVULNERABLE`, `DASH_FLOOR`, `StageValues.WEAPON_DAMAGE_CAP`.

- [ ] **Step 2: `Stages` and `StageValues` to five**

In `src/main/java/com/celestialascent/evolution/Stages.java` replace

```java
    public static final int MAX_STAGE = 3;
    /** Resonance needed to leave each stage (index = the stage), up to MAX_STAGE - 1. */
    private static final int[] REQUIRED = {0, 600, 1800};
```

by

```java
    public static final int MAX_STAGE = 5;
    /** Resonance needed to leave each stage (index = the stage), up to MAX_STAGE - 1: spec §1.1. */
    private static final int[] REQUIRED = {0, 600, 1800, 4000, 8000};
```

The codec's range (`Codec.intRange(1, MAX_STAGE)`) becomes 1–5 with it; old values read unchanged.

In `src/main/java/com/celestialascent/evolution/StageValues.java` replace the three armour arrays and the `WEAPON_DAMAGE` map (with its javadoc) by:

```java
    /** Armour per piece. */
    private static final double[] ARMOR = {0, 1, 2, 3, 4};
    /** Armour toughness per piece. */
    private static final double[] TOUGHNESS = {0, 0.5, 1, 1.5, 2};
    /** Knockback resistance per piece. */
    private static final double[] KNOCKBACK = {0, 0, 0.05, 0.10, 0.15};
    /**
     * A sword's or battleaxe's attack damage, per weapon family (the tier it belongs to: titan, imperial, stellar, void,
     * ascendant). Stages I to III add the same in every family; IV and V may differ per family (the tier bench tunes them,
     * decision D.2), each family rising (III < IV < V, V at most {@link #WEAPON_DAMAGE_CAP}), and a later family's weapon
     * at stage V never dealing less than an earlier family's (its base damage plus this).
     */
    private static final Map<SetId, int[]> WEAPON_DAMAGE = new EnumMap<>(Map.of(
            SetId.TITAN, new int[]{0, 1, 2, 3, 4},
            SetId.IMPERIAL, new int[]{0, 1, 2, 3, 4},
            SetId.STELLAR, new int[]{0, 1, 2, 3, 4},
            SetId.VOID, new int[]{0, 1, 2, 3, 4},
            SetId.ASCENDANT, new int[]{0, 1, 2, 3, 4}));
    /** The most stage V may add to a weapon's damage (decision D.2's bound). */
    public static final int WEAPON_DAMAGE_CAP = 8;
```

- [ ] **Step 3: The cost table's stages IV and V**

In `src/main/java/com/celestialascent/evolution/EvolutionCosts.java`:

1. Add the imports `com.celestialascent.ascendant.Ascendant`, `com.celestialascent.boss.ascension.AscensionItems`, `com.celestialascent.trial.TrialItems`, `net.minecraft.resources.ResourceLocation`, `net.neoforged.neoforge.common.crafting.CompoundIngredient`, `net.neoforged.neoforge.common.crafting.DataComponentIngredient`.
2. After `mat(...)` add:

```java
    /** Each titan element's titan: whose splitters stage IV of an item of that element takes. */
    static final Map<Element, String> TITAN_OF = Map.of(Element.FROST, "frost_titan", Element.TIDE, "tide_titan",
            Element.STORM, "storm_titan", Element.MAGMA, "magma_titan");

    /**
     * {@code count} splitters of any one of {@code bosses} in one slot (amendment 1: splitters of different bosses do not
     * stack, so one slot holds one boss's): an ingredient per boss that tests the splitter's boss component, put together.
     * Its items (JEI, the tooltip) are each boss's splitter.
     */
    static StationRecipe.Mat splitters(int count, String... bosses) {
        Ingredient[] each = new Ingredient[bosses.length];
        for (int i = 0; i < bosses.length; i++) {
            each[i] = DataComponentIngredient.of(false, AscensionItems.BOSS, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, bosses[i]),
                    AscensionItems.SPLITTER.get());
        }
        return new StationRecipe.Mat(each.length == 1 ? each[0] : CompoundIngredient.of(each), count);
    }

    /** Stage V, for every set at the Ascension Altar: a Spark of the First, a Trial Star, then the set's material. */
    static Step stageFive(StationRecipe.Mat material) {
        return new Step(Abyss.ASCENSION, Abyss.ASCENSION_ALTAR, List.of(mat(Ascendant.SPARK_OF_THE_FIRST, 1), mat(TrialItems.TRIAL_STAR, 1), material));
    }
```

3. Replace `titanStep` by:

```java
    /**
     * A titan step. II and III: cores of the element and shards at the Titan Forge. IV: two splitters of the element's
     * titan and two of its cores there. V: the Ascension Altar's Spark and Trial Star with two cores. A null element (the
     * titan multitool) takes any core, and at IV any one titan's splitters.
     */
    static Step titanStep(@Nullable Element e, int from) {
        Ingredient core = e == null ? Weapons.anyCore() : Ingredient.of(Titans.CORES.get(e).get());
        return switch (from) {
            case 1 -> new Step(Titans.FORGE, Titans.TITAN_FORGE, List.of(new StationRecipe.Mat(core, 1), mat(Titans.TITAN_SHARD, 3)));
            case 2 -> new Step(Titans.FORGE, Titans.TITAN_FORGE, List.of(new StationRecipe.Mat(core, 2), mat(Titans.TITAN_SHARD, 6)));
            case 3 -> new Step(Titans.FORGE, Titans.TITAN_FORGE, List.of(e == null
                    ? splitters(2, "frost_titan", "tide_titan", "storm_titan", "magma_titan") : splitters(2, TITAN_OF.get(e)), new StationRecipe.Mat(core, 2)));
            default -> stageFive(new StationRecipe.Mat(core, 2));
        };
    }
```

4. In `recipes()` replace the five `STEPS.put` calls by:

```java
        Step none = new Step(Titans.FORGE, Titans.TITAN_FORGE, List.of());
        STEPS.put(SetId.TITAN, List.of(none, none, none, new Step(Abyss.ASCENSION, Abyss.ASCENSION_ALTAR, List.of())));
        STEPS.put(SetId.IMPERIAL, List.of(
                new Step(Empire.FORGE, Empire.IMPERIAL_FORGE, List.of(mat(Empire.IMPERIAL_PLATING, 3), mat(Empire.ENDER_GEAR, 2))),
                new Step(Empire.FORGE, Empire.IMPERIAL_FORGE, List.of(mat(Empire.COLOSSUS_CORE, 1), mat(Empire.ENDER_GEAR, 3), mat(Empire.IMPERIAL_PLATING, 3))),
                new Step(Empire.FORGE, Empire.IMPERIAL_FORGE, List.of(splitters(2, "sentinel_construct", "ender_colossus"), mat(Empire.COLOSSUS_CORE, 1),
                        mat(Empire.IMPERIAL_PLATING, 3))),
                stageFive(mat(Empire.COLOSSUS_CORE, 1))));
        STEPS.put(SetId.STELLAR, List.of(
                new Step(Stars.SKY_ALTAR_TYPE, Stars.SKY_ALTAR, List.of(mat(Stars.STARDUST, 12))),
                new Step(Stars.SKY_ALTAR_TYPE, Stars.SKY_ALTAR, List.of(mat(Stars.STAR_CORE, 1), mat(Stars.STARDUST, 16))),
                new Step(Stars.SKY_ALTAR_TYPE, Stars.SKY_ALTAR, List.of(splitters(2, "astral_seraph", "nebula_leviathan", "sun_herald"), mat(Stars.STAR_CORE, 1))),
                stageFive(mat(Stars.STAR_CORE, 1))));
        STEPS.put(SetId.VOID, List.of(
                new Step(Abyss.INFUSER, Abyss.VOID_INFUSER, List.of(mat(Abyss.VOID_ESSENCE, 8))),
                new Step(Abyss.INFUSER, Abyss.VOID_INFUSER, List.of(mat(Abyss.PRIMORDIAL_CORE, 1), mat(Abyss.VOID_ESSENCE, 12))),
                new Step(Abyss.INFUSER, Abyss.VOID_INFUSER, List.of(splitters(2, "void_sovereign"), mat(Abyss.PRIMORDIAL_CORE, 1))),
                stageFive(mat(Abyss.PRIMORDIAL_CORE, 1))));
        STEPS.put(SetId.ASCENDANT, List.of(
                new Step(Abyss.ASCENSION, Abyss.ASCENSION_ALTAR, List.of(mat(Stars.STAR_CORE, 1), mat(Abyss.VOID_ESSENCE, 16))),
                new Step(Abyss.ASCENSION, Abyss.ASCENSION_ALTAR, List.of(mat(Abyss.PRIMORDIAL_CORE, 1), mat(Stars.STAR_CORE, 1), mat(Empire.DRAGON_HEART, 1))),
                new Step(Abyss.ASCENSION, Abyss.ASCENSION_ALTAR, List.of(splitters(2, "first_ascendant"), mat(Abyss.PRIMORDIAL_CORE, 1), mat(Stars.STAR_CORE, 1))),
                stageFive(mat(Empire.DRAGON_HEART, 1))));
```

The recipe loop (`from = 1; from < Stages.MAX_STAGE`) now registers III → IV and IV → V for every item, each at its step's station. The stage IV and V recipes put a splitter or the Spark in the first slot, which no upgrade or re-infusion recipe of these stations does, so the first match stays each recipe's own (`StationType.find`).

- [ ] **Step 4: The weapon rows and their clamp**

In `src/main/java/com/celestialascent/weapons/WeaponAbilities.java` (Edit tool, CRLF) replace lines 72–92 (from `    // ---- values per stage (I, II, III) ---...` to the end of `i(int stage)`) by:

```java
    // ---- values per stage (I to V; spec §1.3: each row continues its step, cooldowns shrink to a floor) -------------
    private static final int[] FROST_TICKS = {60, 80, 100, 120, 140};
    private static final double[] TIDE_KNOCKBACK = {1, 1.5, 2, 2.5, 3};
    public static final float TIDE_WET_BONUS = 2;
    public static final float STORM_CHANCE = 0.2f;
    private static final int[] STORM_TARGETS = {2, 3, 4, 5, 6};
    private static final float[] STORM_SHARE = {0.3f, 0.4f, 0.5f, 0.6f, 0.7f};
    private static final int[] MAGMA_SECONDS = {4, 6, 8, 10, 12};
    private static final int[] ENDER_RANGE = {6, 8, 10, 12, 14};
    private static final int[] ENDER_COOLDOWN = {160, 140, 120, 100, 85};
    /** The Ender Strike's cooldown never goes below this (ticks). */
    public static final int ENDER_COOLDOWN_FLOOR = 60;
    private static final float[] STAR_DAMAGE = {4, 6, 8, 10, 12};
    public static final int STAR_COOLDOWN = 60;
    public static final double STAR_RADIUS = 2;
    private static final float[] VOID_PIERCE = {0.2f, 0.3f, 0.4f, 0.45f, 0.5f};
    /** The share of a hit that ignores armour never goes above this. */
    public static final float VOID_PIERCE_CAP = 0.5f;
    private static final float[] VOID_HEAL = {0.05f, 0.08f, 0.12f, 0.14f, 0.16f};
    private static final int[] ORE_RADIUS = {5, 7, 9, 10, 11};
    public static final int ORE_GLOW_TICKS = 100;

    private static int i(int stage) {
        return Mth.clamp(stage, 1, com.celestialascent.evolution.Stages.MAX_STAGE) - 1;
    }
```

(Keep the lines exactly as they were otherwise: the old block holds the same constants `TIDE_WET_BONUS`, `STORM_CHANCE`, `STAR_COOLDOWN`, `STAR_RADIUS`, `ORE_GLOW_TICKS` in these places; check with `git diff` that only the rows, the two new constants, the comment and `i()` changed.)

In `src/main/java/com/celestialascent/weapons/WeaponTooltip.java` (Edit tool, CRLF), line 48, replace `WeaponAbilities.enderCooldown(st) / 20)` by `num(WeaponAbilities.enderCooldown(st) / 20.0))`: stage V's 85 ticks are 4.25 s (an integer division showed "4 s"); stages I to IV still read 8, 7, 6 and 5 (`num` drops a ".0").

- [ ] **Step 5: The recast cooldowns**

In `src/main/java/com/celestialascent/empire/ImperialAbilities.java` (Edit tool, CRLF) replace the class javadoc's `(12/16/20 blocks, 5/3.75/2.5 s)` by `(12/16/20/24/28 blocks; 5, 4, 3.2, 2.55, 2.05 s)`, and replace

```java
    public static final double RANGE = 12;
    public static final int COOLDOWN = 100;

    static double range(int setStage) {
        return RANGE + 4 * Math.max(0, setStage - 1);
    }

    static int cooldown(int setStage) {
        return COOLDOWN - 25 * Math.max(0, setStage - 1);
    }
```

by

```java
    public static final double RANGE = 12;
    public static final int COOLDOWN = 100;
    /** The blink's cooldown never goes below this (ticks). */
    public static final int COOLDOWN_FLOOR = 20;

    /** The blink's range at a set stage: 4 blocks more a stage (spec §2.3: ranges keep growing evenly). */
    public static double range(int setStage) {
        return RANGE + 4 * Math.max(0, setStage - 1);
    }

    /** The blink's cooldown at a set stage: a fifth less a stage, rounded, at least {@link #COOLDOWN_FLOOR} (100, 80, 64, 51, 41). */
    public static int cooldown(int setStage) {
        return Math.max(COOLDOWN_FLOOR, (int) Math.round(COOLDOWN * Math.pow(0.8, Math.max(0, setStage - 1))));
    }
```

In `src/main/java/com/celestialascent/abyss/VoidAbilities.java` (Edit tool, CRLF) replace

```java
    public static final int DASH_COOLDOWN = 80;
```

by

```java
    public static final int DASH_COOLDOWN = 80;
    /** Ticks the dash makes the wearer invulnerable. */
    public static final int DASH_INVULNERABLE = 12;
    /** The dash's cooldown never goes below this: above its invulnerable ticks. */
    public static final int DASH_FLOOR = DASH_INVULNERABLE + 1;

    /** The dash's cooldown at a set stage: a fifth less a stage, rounded, at least {@link #DASH_FLOOR} (80, 64, 51, 41, 33). */
    public static int dashCooldown(int setStage) {
        return Math.max(DASH_FLOOR, (int) Math.round(DASH_COOLDOWN * Math.pow(0.8, Math.max(0, setStage - 1))));
    }
```

and in `onKey` replace `if (now - lastDash.getOrDefault(p.getUUID(), -1000L) < DASH_COOLDOWN - 20 * Math.max(0, stage - 1)) return;` by `if (now - lastDash.getOrDefault(p.getUUID(), -1000L) < dashCooldown(stage)) return;` and `invulnerableUntil.put(p.getUUID(), now + 12);` by `invulnerableUntil.put(p.getUUID(), now + DASH_INVULNERABLE);`.

- [ ] **Step 6: The station's message**

In `src/main/java/com/celestialascent/core/station/StationBlockEntity.java` (Edit tool, CRLF) replace

```java
                    int newStage = com.celestialascent.armor.ArmorStages.stage(result);
                    var msg = net.minecraft.network.chat.Component.translatable("message.celestialascent.evolved", result.getHoverName(), newStage == 2 ? "II" : "III")
                            .withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE);
```

by

```java
                    var msg = evolvedMessage(result);
```

and add after `serverTick`:

```java

    /** The message to the players near a station whose piece just evolved: its name and its new stage's numeral. */
    public static net.minecraft.network.chat.MutableComponent evolvedMessage(ItemStack result) {
        return net.minecraft.network.chat.Component.translatable("message.celestialascent.evolved", result.getHoverName(),
                com.celestialascent.evolution.Numerals.roman(com.celestialascent.armor.ArmorStages.stage(result))).withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE);
    }
```

- [ ] **Step 7: The set-stage lines take the numeral**

In `src/main/java/com/celestialascent/armor/CelestialArmorItem.java` (Edit tool, CRLF) replace

```java
        // What the set ability gains at set stages II and III (the lowest stage of the four pieces counts).
        for (int st = 2; st <= ArmorStages.MAX_STAGE; st++) {
            boolean active = ArmorStages.stage(stack) >= st;
            lines.add(Component.literal(" ").append(Component.translatable("tooltip.celestialascent.set_stage." + set.key + "." + st))
                    .withStyle(active ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY));
        }
```

by

```java
        // What the set ability gains at set stages II to V (the lowest stage of the four pieces counts).
        for (int st = 2; st <= ArmorStages.MAX_STAGE; st++) {
            boolean active = ArmorStages.stage(stack) >= st;
            lines.add(Component.literal(" ").append(Component.translatable("tooltip.celestialascent.set_stage." + set.key + "." + st,
                            com.celestialascent.evolution.Numerals.roman(st)))
                    .withStyle(active ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY));
        }
```

In `src/main/java/com/celestialascent/datagen/LangGen.java` (Edit tool, CRLF) replace lines 344–353 (the ten `set_stage` lines) by:

```java
        add("tooltip.celestialascent.set_stage.titan.2", "Set stage %s: every element counts one level higher");
        add("tooltip.celestialascent.set_stage.titan.3", "Set stage %s: permanent Resistance I");
        add("tooltip.celestialascent.set_stage.titan.4", "Set stage %s: Titan Stride - a sprinting jump lands with a shockwave of your elements");
        add("tooltip.celestialascent.set_stage.titan.5", "Set stage %s: Primal Force (G) - strike with all your elements at once");
        add("tooltip.celestialascent.set_stage.imperial.2", "Set stage %s: blink 16 blocks, every 4 s");
        add("tooltip.celestialascent.set_stage.imperial.3", "Set stage %s: blink 20 blocks, every 3.2 s, shockwave on arrival");
        add("tooltip.celestialascent.set_stage.imperial.4", "Set stage %s: blink 24 blocks, every 2.55 s; Afterimage - monsters chase the image you leave");
        add("tooltip.celestialascent.set_stage.imperial.5", "Set stage %s: blink 28 blocks, every 2.05 s; Imperial Command (G) - two allied sentinels");
        add("tooltip.celestialascent.set_stage.stellar.2", "Set stage %s: Regeneration II under the night sky");
        add("tooltip.celestialascent.set_stage.stellar.3", "Set stage %s: falling stars strike your attackers at night");
        add("tooltip.celestialascent.set_stage.stellar.4", "Set stage %s: Daylight Stars - the falling stars strike by day too, half as often");
        add("tooltip.celestialascent.set_stage.stellar.5", "Set stage %s: Supernova (H) - a ring of starlight that blinds monsters");
        add("tooltip.celestialascent.set_stage.void.2", "Set stage %s: Void Dash every 3.2 s");
        add("tooltip.celestialascent.set_stage.void.3", "Set stage %s: Void Dash every 2.55 s, tears through monsters");
        add("tooltip.celestialascent.set_stage.void.4", "Set stage %s: Void Dash every 2.05 s; Void Rift - the dash leaves a rift that pulls monsters in");
        add("tooltip.celestialascent.set_stage.void.5", "Set stage %s: Void Dash every 1.65 s; Void Shroud - cheat death once every 5 minutes");
        add("tooltip.celestialascent.set_stage.ascendant.2", "Set stage %s: farther blink, faster dash");
        add("tooltip.celestialascent.set_stage.ascendant.3", "Set stage %s: allies near you regenerate");
        add("tooltip.celestialascent.set_stage.ascendant.4", "Set stage %s: Crown - allies within 8 blocks deal +10%% damage");
        add("tooltip.celestialascent.set_stage.ascendant.5", "Set stage %s: Four Seals - four realm seals each absorb a hit");
```

In `src/main/java/com/celestialascent/datagen/LangGenDe.java` (Edit tool, CRLF) replace lines 370–379 by:

```java
        de("tooltip.celestialascent.set_stage.titan.2", "Set-Stufe %s: Jedes Element zählt eine Stufe höher");
        de("tooltip.celestialascent.set_stage.titan.3", "Set-Stufe %s: dauerhaft Resistenz I");
        de("tooltip.celestialascent.set_stage.titan.4", "Set-Stufe %s: Titanenschritt – ein Sprintsprung landet mit einer Druckwelle deiner Elemente");
        de("tooltip.celestialascent.set_stage.titan.5", "Set-Stufe %s: Urgewalt (G) – schlag mit all deinen Elementen zugleich zu");
        de("tooltip.celestialascent.set_stage.imperial.2", "Set-Stufe %s: Blink 16 Blöcke, alle 4 s");
        de("tooltip.celestialascent.set_stage.imperial.3", "Set-Stufe %s: Blink 20 Blöcke, alle 3,2 s, Druckwelle bei der Ankunft");
        de("tooltip.celestialascent.set_stage.imperial.4", "Set-Stufe %s: Blink 24 Blöcke, alle 2,55 s; Nachbild – Monster jagen das Bild, das du zurücklässt");
        de("tooltip.celestialascent.set_stage.imperial.5", "Set-Stufe %s: Blink 28 Blöcke, alle 2,05 s; Kaiserlicher Befehl (G) – zwei verbündete Wächter");
        de("tooltip.celestialascent.set_stage.stellar.2", "Set-Stufe %s: Regeneration II unter dem Nachthimmel");
        de("tooltip.celestialascent.set_stage.stellar.3", "Set-Stufe %s: Sternschnuppen treffen nachts deine Angreifer");
        de("tooltip.celestialascent.set_stage.stellar.4", "Set-Stufe %s: Taghelle Sterne – die Sternschnuppen treffen auch am Tag, halb so oft");
        de("tooltip.celestialascent.set_stage.stellar.5", "Set-Stufe %s: Supernova (H) – ein Ring aus Sternenlicht, der Monster blendet");
        de("tooltip.celestialascent.set_stage.void.2", "Set-Stufe %s: Leerensprint alle 3,2 s");
        de("tooltip.celestialascent.set_stage.void.3", "Set-Stufe %s: Leerensprint alle 2,55 s, reißt Monster mit");
        de("tooltip.celestialascent.set_stage.void.4", "Set-Stufe %s: Leerensprint alle 2,05 s; Leerenriss – der Sprint hinterlässt einen Riss, der Monster hineinzieht");
        de("tooltip.celestialascent.set_stage.void.5", "Set-Stufe %s: Leerensprint alle 1,65 s; Leerenschleier – entgehe alle 5 Minuten einmal dem Tod");
        de("tooltip.celestialascent.set_stage.ascendant.2", "Set-Stufe %s: weiterer Blink, schnellerer Sprint");
        de("tooltip.celestialascent.set_stage.ascendant.3", "Set-Stufe %s: Verbündete in deiner Nähe regenerieren");
        de("tooltip.celestialascent.set_stage.ascendant.4", "Set-Stufe %s: Krone – Verbündete im Umkreis von 8 Blöcken verursachen +10 %% Schaden");
        de("tooltip.celestialascent.set_stage.ascendant.5", "Set-Stufe %s: Vier Siegel – vier Reichssiegel fangen je einen Treffer ab");
```

Both ascendant.4 lines write the percent sign as `%%` (English `+10%%`, German `+10 %%`): a translatable string with an argument needs `%%` for a literal percent sign, and a lone `%` makes the game show the raw template, `%s` included. Nothing else catches a lone one: `LangGenDe` counts format arguments (it ignores `%%` and a lone `%`), and `countArgs` splits on `%s`; `theNumeralsReadIToV`'s "no lone %" check does.

- [ ] **Step 8: Tests pinning the old last stage**

1. In `src/main/java/com/celestialascent/test/ArmorStageTests.java` (Edit tool, CRLF) line 73 replace `        CoreTests.eq(h, 0, ArmorStages.required(three), "nothing after stage III");` by `        CoreTests.eq(h, 4000, ArmorStages.required(three), "stage III goes on to IV: 4000 resonance");`.
2. In `src/main/java/com/celestialascent/test/AscensionBenchTests.java` (Edit tool, LF) replace the class javadoc's three wrapped lines 38–40
```
 * within 10 % of the median). Until Evolution 2.0 (sub-project C) adds stages IV and V, tiers III to V are fought with
 * stage III gear ({@link #gearStage}) and tier V's ratio is recorded, not checked ({@link #goalChecked}); C re-measures,
 * and the check turns itself on once a stage V exists. Every tier is held to {@link #STRETCH}: its fight may grow no more
```
by
```
 * within 10 % of the median). Each tier is fought with gear of its own stage ({@link #gearStage}: tier V with stage V
 * gear), and tier V's ratio is checked against the goal ({@link #goalChecked}). Every tier is held to {@link #STRETCH}:
 * its fight may grow no more
```
(line 41, ` * than its health does ...`, follows unchanged), and `gearStage`'s javadoc (line 108) `/** The gear stage a player realistically has at a tier: the tier's own, at most the highest there is (III until C). */` by `/** The gear stage a player realistically has at a tier: the tier's own (tier V: stage V), at most the highest there is. */`. Task 20 changes the bench itself.

- [ ] **Step 9: Run the tests**

Run: `./gradlew runData && ./gradlew runGameTestServer -PtestOnly='^c1_stages:|:(stationcompletesevolution|thesplitkeepsidsvaluesandnumerals|tierbencharithmetic|tierpresetstagesthegear|scoreleavesthestagesout|enderstrikedashesandcoolsdown)$'`
Expected: `All 17 required tests passed :)` (the 11 new ones, `stationCompletesEvolution` with its new line, Task 2's test, the bench's two pure tests, B1's stage test, and the Ender Strike test). The two sweeps (`everyItemsStep` in `stageFourAtTheSetStations` and `stageFiveAtTheAscensionAltar`) report every case that fails by its item id and element.

`tierBenchArithmetic` passes as it is: with `MAX_STAGE` 5, `gearStage(V)` is 5 and `goalChecked(V)` true, and its `goalChecked(V) || ...` line holds. Task 20 gives it explicit goal and floor cases. `enderStrikeDashesAndCoolsDown` (WeaponTests:473) pins the rows I–III (6/8/10, 160/140/120): they are unchanged.

- [ ] **Step 10: Mutation checks**

1. In `Stages`, write `REQUIRED = {0, 600, 1800, 1800, 8000}`. Run `^c1_stages:resonance`. Expected: FAIL, `resonance to leave stage 3: expected 4000 but was 1800`. Restore.
2. In `EvolutionCosts.recipes()`, give Imperial's stage IV `splitters(2, "sentinel_construct")` only. Run `^c1_stages:stagefour`. Expected: FAIL, `Imperial with ender_colossus: expected 4 but was 0`. Restore.
3. In `EvolutionCosts.titanStep`, give case 3 `splitters(2, "frost_titan", "tide_titan", "storm_titan", "magma_titan")` for every element. Run `^c1_stages:titanstagefour`. Expected: FAIL, `frost: not the Tide Titan's: expected 0 but was 4`. Restore.
4. In `WeaponAbilities.i`, put back `Mth.clamp(stage, 1, 3) - 1`. Run `^c1_stages:weaponrows`. Expected: FAIL, `rows that do not rise: expected [] but was [frost at 4, ...]`. Restore.
5. In `VoidAbilities`, write `DASH_FLOOR = DASH_INVULNERABLE` (12). Run `^c1_stages:recast`. Expected: FAIL, `the dash's floor holds past V: expected 12 but was 13` (80 x 0.8^8 rounds to 13, above a floor of 12; with the floor 13 both agree). Restore.
6. In `StageValues`, write `KNOCKBACK = {0, 0, 0.05, 0.05, 0.15}`. Run `^c1_stages:armourvalues`. Expected: FAIL, `knockback resistance at stage 4`. Restore.
7. In `StationBlockEntity.evolvedMessage`, pass `String.valueOf(stage)`. Run `^c1_stages:thenumerals`. Expected: FAIL, `the station's message names stage IV: expected IV but was 4`. Restore.
8. In `LangGen`, write the English ascendant.4 line's `+10%%` as `+10%`; `./gradlew runData`; run `^c1_stages:thenumerals`. Expected: FAIL, `no lone % in English tooltip.celestialascent.set_stage.ascendant.4`. Restore; runData again.
9. In `StageValues`, give the imperial family `new int[]{0, 1, 2, 3, 3}`. Run `^c1_stages:weaponvalues`. Expected: FAIL, `imperial's weapon damage by stage: expected [0, 1, 2, 3, 4] but was [0, 1, 2, 3, 3]`. Then drop the start-value loop's line for that run only and run it again: FAIL, `the weapon families' stage damage and its bounds: expected [] but was [imperial [0, 1, 2, 3, 3]]` (IV is not below V). Restore both.
10. At the top of the item loop in `EvolutionCosts.recipes()` add `if (piece == Weapons.get(SetId.TITAN, WeaponKind.BATTLEAXE).get()) continue;` (the titan battleaxe gets no station recipe). Run `^c1_stages:stagefour` and `^c1_stages:stagefive`. Expected: FAIL each, `every evolving item's stage IV: expected [] but was [titan_battleaxe/FROST: its own materials do not take it to stage 4, ...]` and the same for stage V and `stage 5` (no explicit check of these two tests names the titan battleaxe: only the sweep sees it). Restore.

- [ ] **Step 11: The full suite**

Run: `./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t03/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t03/suite.log`
Expected: `All 1924 required tests passed :)`. If a test elsewhere pins a stage II/III blink or dash time (the planner found none: `grep -rn "DASH_COOLDOWN\|ImperialAbilities\." src/main/java/com/celestialascent/test`), report it with the line.

- [ ] **Step 12: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: exactly ` M` for `src/generated/resources/assets/celestialascent/lang/de_de.json`, `src/generated/resources/assets/celestialascent/lang/en_us.json`, `src/main/java/com/celestialascent/abyss/VoidAbilities.java`, `src/main/java/com/celestialascent/armor/CelestialArmorItem.java`, `src/main/java/com/celestialascent/core/station/StationBlockEntity.java`, `src/main/java/com/celestialascent/datagen/LangGen.java`, `src/main/java/com/celestialascent/datagen/LangGenDe.java`, `src/main/java/com/celestialascent/empire/ImperialAbilities.java`, `src/main/java/com/celestialascent/evolution/EvolutionCosts.java`, `src/main/java/com/celestialascent/evolution/StageValues.java`, `src/main/java/com/celestialascent/evolution/Stages.java`, `src/main/java/com/celestialascent/test/ArmorStageTests.java`, `src/main/java/com/celestialascent/test/AscensionBenchTests.java`, `src/main/java/com/celestialascent/weapons/WeaponAbilities.java`, `src/main/java/com/celestialascent/weapons/WeaponTooltip.java`, and `?? src/main/java/com/celestialascent/test/StageFiveTests.java`. The projecte EMC file stays as it was (evolutions keep their item).

- [ ] **Step 13: Encodings check** (header), with `t03`.

- [ ] **Step 14: Commit**

Message file `S\t03\msg.txt`:

```
C1 Task 3: stages IV and V

MAX_STAGE 5 with everything that reads a stage: resonance 4000 and
8000; stage IV at the set's station with two splitters of one listed
boss (titans: their element's titan), stage V at the Ascension Altar
with a Spark, a Trial Star and the set's material; +3/+4 armour,
+1.5/+2 toughness, +0.10/+0.15 knockback, +3/+4 weapon damage in every
weapon family (per family, within the bounds the bench may tune to);
the eleven weapon rows to V with their clamp, floor and cap; the blink
and dash cooldowns recast (x0.8 a stage, with floors); the numerals
I-V in the tooltip, the station's message and the set-stage lines (with
%s, no lone %); the Ender Strike's cooldown in the tooltip with its
decimals.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add -A src/main/java/com/celestialascent src/generated/resources/assets/celestialascent/lang && git status --short && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t03/msg.txt`
Expected before the commit: the same list as Step 12, all staged.

---

### Task 4: The display: the station's next cost, JEI's splitter slot, every choice in the tooltip, what the materials are for

**Spec:** §1.7 (the station shows the next cost; JEI: stage IV in the set stations' categories, stage V in the Ascension Altar's; the Splitter's, Trial Star's and Spark's tooltips and JEI info; "once Evolution 2.0 arrives" goes). **Decisions:** B.1 (JEI cycles the listed bosses' splitters in that slot), F. **Adaptations:** A6 (a station recipe's example carries every item each slot takes, so JEI cycles every multi-item slot, the titan multitool's "any core" too), A7 (the tooltip names every choice of a slot, joined by " / "), A8 (the station shows the next stage's materials as dimmed ghost items in its empty slots, cycling through a slot's choices once a second), A9 (the splitter and the Trial Star get a tooltip line, the Spark a JEI page).

JEI's stage IV and V recipes appear by themselves (each recipe is registered on its step's station type, and `CelestialJeiPlugin` lists every station type's examples); what JEI needs is the slot's choices. `StationRecipe.Example` gains them, filled from each material's ingredient; `StationCategory` shows them. The footer's resonance line already reads `Stages.required` (4000, 8000).

**Files:**
- Modify: `src/main/java/com/celestialascent/core/station/StationRecipe.java` (CRLF: the `Example` record, `from`)
- Modify: `src/main/java/com/celestialascent/compat/jei/StationCategory.java` (CRLF: `setRecipe`, shared)
- Modify: `src/main/java/com/celestialascent/evolution/EvolutionCosts.java` (LF: `ghosts`)
- Modify: `src/main/java/com/celestialascent/client/StationScreen.java` (CRLF: `renderLabels`, `drawGhosts`)
- Modify: `src/main/java/com/celestialascent/armor/ArmorStages.java` (CRLF: the tooltip's materials line)
- Modify: `src/main/java/com/celestialascent/boss/ascension/SplitterItem.java` (LF: `appendHoverText`, the class javadoc)
- Modify: `src/main/java/com/celestialascent/trial/TrialItems.java` (LF: the Trial Star's own class and javadoc)
- Modify: `src/main/java/com/celestialascent/ascendant/Ascendant.java` (LF: the Spark's javadoc, line 31)
- Modify: `src/main/java/com/celestialascent/compat/jei/CelestialJeiPlugin.java` (CRLF: the Spark's page, after line 141; shared)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java`, `LangGenDe.java` (CRLF: the Spark's tooltip (613–614 / 627–628), `info.ascension_splitter` (701 / 709), `info.trial_star` (772 / 780), `info.armor` (463 / 482), `info.weapons` (418 / 444), three new keys; the line numbers are `fb8621d0`'s: Task 3's set-stage lines put every one of them 10 lower, so find each line by its key)
- Modify: `src/main/java/com/celestialascent/guide/GuideChapters.java` (LF: the Trial chapter's rewards sentence at line 376, the First Ascendant's loot at 720–721; shared)
- Modify: `src/main/java/com/celestialascent/test/GuideTests.java` (LF: lines 1019–1021 and 1052–1053), `src/main/java/com/celestialascent/test/AscendantTextTests.java` (LF: the list's length 65 → 66 and its new key)
- Test: `src/main/java/com/celestialascent/test/StageDisplayTests.java` (new, LF, batch `c1_display`, 4 tests)
- Generated: `src/generated/resources/assets/celestialascent/lang/en_us.json`, `de_de.json`, and the Codex's strings in them

- [ ] **Step 1: The failing tests**

Create `src/main/java/com/celestialascent/test/StageDisplayTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.SetId;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.core.station.StationRecipe;
import com.celestialascent.core.station.StationType;
import com.celestialascent.empire.Empire;
import com.celestialascent.evolution.EvolutionCosts;
import com.celestialascent.evolution.Stages;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.TrialItems;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What C1 shows (spec §1.7): the next cost at the station, JEI's choices, the tooltip's choices, the materials' texts. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class StageDisplayTests {
    private StageDisplayTests() {}

    static final String DISPLAY = "c1_display";

    private static String boss(ItemStack s) {
        ResourceLocation b = AscensionItems.bossOf(s);
        return b == null ? "none" : b.getPath();
    }

    /** Every translation key in a component, its siblings and its arguments. */
    static void keys(Component c, Set<String> out) {
        if (c.getContents() instanceof TranslatableContents t) {
            out.add(t.getKey());
            for (Object a : t.getArgs()) if (a instanceof Component ac) keys(ac, out);
        }
        for (Component s : c.getSiblings()) keys(s, out);
    }

    /**
     * Decision F, adaptation A8: the station shows the next stage's materials in its empty slots, a slot's choices taking
     * turns each second; a filled slot shows nothing, and so does a piece whose next stage is another station's.
     */
    @GameTest(template = CoreTests.FLOOR, batch = DISPLAY)
    public static void theStationShowsTheNextCost(GameTestHelper h) {
        ItemStack imp = StageFiveTests.at(Empire.CHESTPLATE.get(), 3, 100);
        List<ItemStack> empty = List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        List<ItemStack> at0 = EvolutionCosts.ghosts(Empire.FORGE, imp, empty, 0);
        CoreTests.eq(h, "sentinel_construct", boss(at0.get(0)), "the first listed boss's splitters first");
        CoreTests.eq(h, 2, at0.get(0).getCount(), "two of them");
        h.assertTrue(at0.get(1).is(Empire.COLOSSUS_CORE.get()) && at0.get(2).is(Empire.IMPERIAL_PLATING.get()) && at0.get(2).getCount() == 3,
                "then the Colossus Core and 3 Imperial Plating");
        CoreTests.eq(h, "ender_colossus", boss(EvolutionCosts.ghosts(Empire.FORGE, imp, empty, 20).get(0)), "a second later the other boss's");
        List<ItemStack> filled = EvolutionCosts.ghosts(Empire.FORGE, imp, List.of(StageFiveTests.splitters("ender_colossus", 2), ItemStack.EMPTY, ItemStack.EMPTY), 0);
        h.assertTrue(filled.get(0).isEmpty() && filled.get(1).is(Empire.COLOSSUS_CORE.get()), "a filled slot shows nothing, the others still do");
        h.assertTrue(EvolutionCosts.ghosts(Empire.FORGE, StageFiveTests.titanAt(Titans.HELMET.get(), Element.FROST, 3, 0), empty, 0).stream().allMatch(ItemStack::isEmpty),
                "a titan piece's stage IV is the Titan Forge's");
        h.assertTrue(EvolutionCosts.ghosts(Abyss.ASCENSION, StageFiveTests.at(Empire.HELMET.get(), 5, 0), empty, 0).stream().allMatch(ItemStack::isEmpty),
                "nothing after stage V");
        List<ItemStack> five = EvolutionCosts.ghosts(Abyss.ASCENSION, StageFiveTests.at(Empire.HELMET.get(), 4, 0), empty, 0);
        h.assertTrue(five.get(0).is(Ascendant.SPARK_OF_THE_FIRST.get()) && five.get(1).is(TrialItems.TRIAL_STAR.get()) && five.get(2).is(Empire.COLOSSUS_CORE.get()),
                "stage V at the altar: Spark, Trial Star, Colossus Core");
        h.succeed();
    }

    /** Amendment 1, adaptation A6: JEI's examples carry each slot's choices: the listed bosses' splitters, two each. */
    @GameTest(template = CoreTests.FLOOR, batch = DISPLAY)
    public static void jeiCyclesTheListedBosses(GameTestHelper h) {
        CoreTests.eq(h, Set.of("sentinel_construct", "ender_colossus"), firstSlotBosses(Empire.FORGE, Empire.CHESTPLATE.get(), 3), "the Imperial Forge's stage IV");
        CoreTests.eq(h, Set.of("astral_seraph", "nebula_leviathan", "sun_herald"), firstSlotBosses(Stars.SKY_ALTAR_TYPE, Stars.HELMET.get(), 3), "the Sky Altar's stage IV");
        CoreTests.eq(h, Set.of("frost_titan", "tide_titan", "storm_titan", "magma_titan"),
                firstSlotBosses(Titans.FORGE, Weapons.get(SetId.TITAN, WeaponKind.MULTITOOL).get(), 3), "the titan multitool: any titan's");
        Set<SetId> atTheAltar = new HashSet<>();
        for (StationRecipe r : Abyss.ASCENSION.recipes) {
            for (StationRecipe.Example ex : r.examples().get()) {
                if (Stages.stage(ex.base()) == 4 && Stages.stage(ex.result()) == 5) atTheAltar.add(Stages.setOf(ex.base()));
            }
        }
        CoreTests.eq(h, Set.of(SetId.values()), atTheAltar, "every set's stage V is the Ascension Altar's");
        h.succeed();
    }

    private static Set<String> firstSlotBosses(StationType station, Item piece, int from) {
        Set<String> out = new HashSet<>();
        for (StationRecipe r : station.recipes) {
            for (StationRecipe.Example ex : r.examples().get()) {
                if (!ex.base().is(piece) || Stages.stage(ex.base()) != from) continue;
                for (ItemStack s : ex.choices().get(0)) if (s.getCount() == 2) out.add(boss(s));
            }
        }
        return out;
    }

    /** Adaptation A7: a ready piece's tooltip names every choice of a slot (both Imperial bosses' splitters). */
    @GameTest(template = CoreTests.FLOOR, batch = DISPLAY)
    public static void theTooltipNamesEveryChoice(GameTestHelper h) {
        List<Component> lines = new ArrayList<>();
        ArmorStages.tooltip(StageFiveTests.at(Empire.CHESTPLATE.get(), 3, 4000), lines);
        Set<String> found = new HashSet<>();
        for (Component line : lines) keys(line, found);
        h.assertTrue(found.contains("entity.celestialascent.sentinel_construct") && found.contains("entity.celestialascent.ender_colossus"),
                "both bosses' splitters are named: " + found);
        h.succeed();
    }

    /**
     * Spec §1.7, adaptation A9: the splitter, the Trial Star and the Spark say what stage they are for, in their tooltips and
     * JEI pages, in both languages; "Evolution 2.0" is said nowhere any more.
     */
    @GameTest(template = CoreTests.FLOOR, batch = DISPLAY)
    public static void theMaterialsSayWhatTheyAreFor(GameTestHelper h) {
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        for (String key : List.of("tooltip.celestialascent.ascension_splitter", "jei.celestialascent.info.ascension_splitter")) {
            h.assertTrue(en.get(key).contains("stage IV") && de.get(key).contains("Stufe IV"), "the splitter is for stage IV: " + key);
        }
        for (String key : List.of("tooltip.celestialascent.trial_star", "jei.celestialascent.info.trial_star", "tooltip.celestialascent.spark_of_the_first",
                "jei.celestialascent.info.spark_of_the_first")) {
            h.assertTrue(en.get(key).contains("stage V") && de.get(key).contains("Stufe V"), "for stage V: " + key);
        }
        for (var e : en.entrySet()) h.assertFalse(e.getValue().contains("Evolution 2.0"), "English still says Evolution 2.0: " + e.getKey());
        for (var e : de.entrySet()) h.assertFalse(e.getValue().contains("Evolution 2.0"), "German still says Evolution 2.0: " + e.getKey());
        Map<Item, String> lineOf = Map.of(AscensionItems.SPLITTER.get(), "tooltip.celestialascent.ascension_splitter", TrialItems.TRIAL_STAR.get(),
                "tooltip.celestialascent.trial_star", Ascendant.SPARK_OF_THE_FIRST.get(), "tooltip.celestialascent.spark_of_the_first");
        for (var e : lineOf.entrySet()) {
            List<Component> lines = new ArrayList<>();
            e.getKey().appendHoverText(new ItemStack(e.getKey()), Item.TooltipContext.EMPTY, lines, TooltipFlag.NORMAL);
            Set<String> found = new HashSet<>();
            for (Component l : lines) keys(l, found);
            h.assertTrue(found.contains(e.getValue()), e.getKey() + "'s tooltip line");
        }
        h.succeed();
    }
}
```

Run: `./gradlew runGameTestServer -PtestOnly='^c1_display:'`
Expected: compile errors: `EvolutionCosts.ghosts` and `StationRecipe.Example.choices()` do not exist.

- [ ] **Step 2: The examples carry each slot's choices**

In `src/main/java/com/celestialascent/core/station/StationRecipe.java` (Edit tool, CRLF) replace

```java
    /** One concrete case for recipe viewers: a base stack, the material stacks and the result. */
    public record Example(ItemStack base, List<ItemStack> mats, ItemStack result) {}

    /** Examples built from sample base stacks: the materials are the first item of each ingredient. */
    public static Supplier<List<Example>> from(List<Mat> mats, UnaryOperator<ItemStack> result, Supplier<List<ItemStack>> bases) {
        return Suppliers.memoize(() -> bases.get().stream().map(b -> {
            List<ItemStack> ms = mats.stream().map(m -> m.ingredient().getItems()[0].copyWithCount(m.count())).toList();
            return new Example(b, ms, result.apply(b.copy()));
        }).toList());
    }
```

by

```java
    /**
     * One concrete case for recipe viewers: a base stack, the material stacks (each slot's first choice) and the result;
     * {@code choices} holds every item each material slot takes, with its count (recipe viewers cycle them: any titan's
     * splitters, any core).
     */
    public record Example(ItemStack base, List<ItemStack> mats, ItemStack result, List<List<ItemStack>> choices) {
        /** An example whose slots each take only their material. */
        public Example(ItemStack base, List<ItemStack> mats, ItemStack result) {
            this(base, mats, result, mats.stream().map(List::of).toList());
        }
    }

    /** Examples built from sample base stacks: the materials are the first item of each ingredient, the choices all of them. */
    public static Supplier<List<Example>> from(List<Mat> mats, UnaryOperator<ItemStack> result, Supplier<List<ItemStack>> bases) {
        return Suppliers.memoize(() -> bases.get().stream().map(b -> {
            List<ItemStack> ms = mats.stream().map(m -> m.ingredient().getItems()[0].copyWithCount(m.count())).toList();
            List<List<ItemStack>> cs = mats.stream().map(m -> java.util.Arrays.stream(m.ingredient().getItems())
                    .map(i -> i.copyWithCount(m.count())).toList()).toList();
            return new Example(b, ms, result.apply(b.copy()), cs);
        }).toList());
    }
```

In `src/main/java/com/celestialascent/compat/jei/StationCategory.java` (Edit tool, CRLF) replace

```java
            builder.addSlot(RecipeIngredientRole.INPUT, station.mats[i][0] - U, station.mats[i][1] - V).addItemStack(ex.mats().get(i));
```

by

```java
            // Every item the slot takes, cycling (two splitters of any listed boss, any core).
            builder.addSlot(RecipeIngredientRole.INPUT, station.mats[i][0] - U, station.mats[i][1] - V).addItemStacks(ex.choices().get(i));
```

(JEI's `IRecipeSlotBuilder.addItemStacks(List<ItemStack>)`; a slot with one choice shows as before.)

- [ ] **Step 3: The next cost at the station**

In `src/main/java/com/celestialascent/evolution/EvolutionCosts.java` add after `stationFor`:

```java
    /**
     * What a station shows in its material slots for the piece in its base slot (decision F: the next stage's cost): the
     * next step's materials, if that step is this station's, in each slot still empty, a slot's choices taking turns each
     * second ({@code gameTime / 20}); empty stacks where nothing shows. As many entries as the station has material slots.
     */
    public static List<ItemStack> ghosts(StationType here, ItemStack base, List<ItemStack> slots, long gameTime) {
        List<ItemStack> out = new java.util.ArrayList<>();
        Step st = base.isEmpty() ? null : step(base);
        for (int i = 0; i < here.mats.length; i++) {
            ItemStack show = ItemStack.EMPTY;
            if (st != null && st.station() == here && i < st.mats().size() && (i >= slots.size() || slots.get(i).isEmpty())) {
                ItemStack[] options = st.mats().get(i).ingredient().getItems();
                if (options.length > 0) show = options[(int) Math.floorMod(gameTime / 20, (long) options.length)].copyWithCount(st.mats().get(i).count());
            }
            out.add(show);
        }
        return out;
    }
```

In `src/main/java/com/celestialascent/client/StationScreen.java` (Edit tool, CRLF): in `renderLabels`, after the `drawCondition` line add `        drawGhosts(g);`, and after `drawCondition`'s method add:

```java

    /**
     * The next stage's cost (EvolutionCosts.ghosts): each still-empty material slot shows what it takes, dimmed, with its
     * count, so a player sees what to bring; the choices of a slot (any listed boss's splitters) take turns.
     */
    private void drawGhosts(GuiGraphics g) {
        if (minecraft == null || minecraft.level == null) return;
        List<net.minecraft.world.item.ItemStack> slots = new java.util.ArrayList<>();
        for (int i = 1; i <= menu.type.mats.length; i++) slots.add(menu.getSlot(i).getItem());
        List<net.minecraft.world.item.ItemStack> ghosts = com.celestialascent.evolution.EvolutionCosts.ghosts(menu.type, menu.getSlot(0).getItem(), slots,
                minecraft.level.getGameTime());
        for (int i = 0; i < ghosts.size(); i++) {
            net.minecraft.world.item.ItemStack s = ghosts.get(i);
            if (s.isEmpty()) continue;
            int x = menu.type.mats[i][0], y = menu.type.mats[i][1];
            g.renderFakeItem(s, x, y);
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            g.fill(x, y, x + 16, y + 16, 0x99403A30);           // dimmed: a cost, not an item in the slot
            if (s.getCount() > 1) {
                String n = String.valueOf(s.getCount());
                g.drawString(font, n, x + 17 - font.width(n), y + 9, 0xFFE0D6B8, true);
            }
            g.pose().popPose();
        }
    }
```

- [ ] **Step 4: The tooltip names every choice**

In `src/main/java/com/celestialascent/armor/ArmorStages.java` (Edit tool, CRLF), in `tooltip`, replace

```java
            for (StationRecipe.Mat m : matsFor(s)) {
                ItemStack[] options = m.ingredient().getItems();
                if (options.length == 0) continue;
                lines.add(Component.literal("   " + m.count() + " × ").append(options[0].getHoverName()).withStyle(ChatFormatting.GRAY));
            }
```

by

```java
            for (StationRecipe.Mat m : matsFor(s)) {
                ItemStack[] options = m.ingredient().getItems();
                if (options.length == 0) continue;
                // Every item the slot takes (two splitters of any listed boss, any core), each named once.
                net.minecraft.network.chat.MutableComponent line = Component.literal("   " + m.count() + " × ");
                List<String> named = new ArrayList<>();
                for (ItemStack o : options) {
                    String key = o.getHoverName().getString();
                    if (named.contains(key)) continue;
                    if (!named.isEmpty()) line.append(" / ");
                    line.append(o.getHoverName());
                    named.add(key);
                }
                lines.add(line.withStyle(ChatFormatting.GRAY));
            }
```

- [ ] **Step 5: The materials' own lines**

1. In `src/main/java/com/celestialascent/boss/ascension/SplitterItem.java` (LF) replace the class javadoc's last two lines
```
 * after it ("Ascension Splitter (Frost Titan)") and tinted in its colour (client.AscensionClient). What higher tiers cost
 * and what Evolution 2.0 (sub-project C) will consume; B2 only makes and drops it.
```
by
```
 * after it ("Ascension Splitter (Frost Titan)") and tinted in its colour (client.AscensionClient). What higher tiers cost,
 * and two of one boss take a piece of that boss's set to stage IV (evolution.EvolutionCosts).
```
add the imports `net.minecraft.ChatFormatting`, `net.minecraft.world.item.TooltipFlag`, `java.util.List`, and after `getName`:

```java

    /** What it is for: tier III to V summons of its boss, and two of one boss take a piece of that boss's set to stage IV. */
    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.celestialascent.ascension_splitter").withStyle(ChatFormatting.GRAY));
    }
```

2. In `src/main/java/com/celestialascent/trial/TrialItems.java` (LF) replace the Trial Star's javadoc (line 48) `/** The Trial Star (decision F): the rare material Evolution 2.0's highest stage needs; a first win per rush and tier pays one. */` by `/** The Trial Star (decision F): with a Spark of the First it takes a piece of gear to stage V at the Ascension Altar; a first win per rush and tier pays one. */`, replace `() -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));` (line 49, the Trial Star) by `() -> new TrialStar(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));`, and add as the class's last member:

```java

    /** The Trial Star: one tooltip line on what it is for (stage V of a piece of gear). */
    public static final class TrialStar extends Item {
        public TrialStar(Properties props) {
            super(props);
        }

        @Override
        public void appendHoverText(ItemStack stack, Item.TooltipContext context, java.util.List<net.minecraft.network.chat.Component> lines,
                                    net.minecraft.world.item.TooltipFlag flag) {
            lines.add(net.minecraft.network.chat.Component.translatable("tooltip.celestialascent.trial_star").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }
```

(`TRIAL_STAR` keeps its type `DeferredItem<Item>` and its id.)

   In `src/main/java/com/celestialascent/ascendant/Ascendant.java` (LF) replace the Spark's javadoc (line 31) `/** His main drop (spec §3.5): the material Evolution 2.0 will use for stage V; collected until then. */` by `/** His main drop (spec §3.5): with a Trial Star it takes a piece of gear to stage V at the Ascension Altar (evolution.EvolutionCosts). */`.

3. In `src/main/java/com/celestialascent/compat/jei/CelestialJeiPlugin.java` (Edit tool, CRLF) after the line `        info(registration, List.of(new ItemStack(com.celestialascent.trial.TrialItems.TRIAL_STAR.get())), "trial_star");` add:

```java
        // C1: the Spark of the First, stage V's cost.
        info(registration, List.of(new ItemStack(com.celestialascent.ascendant.Ascendant.SPARK_OF_THE_FIRST.get())), "spark_of_the_first");
```

- [ ] **Step 6: The texts**

In `src/main/java/com/celestialascent/datagen/LangGen.java` (Edit tool, CRLF):

1. Line 614 (in `firstAscendant()`) replace `"Used for stage V of your gear once Evolution 2.0 arrives."` by `"With a Trial Star it takes a piece of gear to stage V at the Ascension Altar."`, and after it add only the Spark's JEI page (it belongs to his texts: `AscendantTextTests` requires every key `firstAscendant()` writes on its list):

```java
        add("jei.celestialascent.info.spark_of_the_first", "Dropped by the First Ascendant for everyone who fought him.\n\nWith one Trial Star and the set's material it takes a piece of gear to stage V at the Ascension Altar: a Colossus Core (Imperial), a Star Core (Stellar), a Primordial Core (Void), a Dragon Heart (Ascendant), two cores of the piece's element (Titan; the titan multitool any two).");
```

2. Line 701 (`info.ascension_splitter`, in `ascension()`): append to the string, before its closing quote, `\n\nTwo splitters of one boss take a piece of that boss's set to stage IV at the set's station: a titan's for Titan gear of its element (the titan multitool: any titan's), the Sentinel Construct's or the Ender Colossus's for Imperial, a Celestial's for Stellar, the Void Sovereign's for Void, the First Ascendant's for Ascendant.`, and right after that line add:

```java
        add("tooltip.celestialascent.ascension_splitter", "Ascension tiers III to V cost splitters of their boss; two of one boss take a piece of that boss's set to stage IV");
```

3. Line 772 (`info.trial_star`, in `trial()`): replace ` Your gear's coming highest stage will need it.` by ` With a Spark of the First and the set's material it takes a piece of gear to stage V at the Ascension Altar.`, and right after that line add:

```java
        add("tooltip.celestialascent.trial_star", "With a Spark of the First it takes a piece of gear to stage V at the Ascension Altar");
```

   (Not after the Spark's lines: those are in `firstAscendant()`, and `AscendantTextTests.everyLineOfHisIsInBothLanguages` requires each key that method writes on its 66-key list, which these two are not.)
4. Line 463 (`info.armor`): replace the whole string by `"This armor evolves through five stages. Fight while wearing it: every monster you defeat adds a third of its health as resonance, a boss half of its health.\n\nWith full resonance (600 for stage II, 1,800 for III, 4,000 for IV, 8,000 for V) complete the evolution: stages II to IV at the set's station (IV with two splitters of one of the set's bosses), stage V at the Ascension Altar with a Spark of the First and a Trial Star. Each stage adds armor and toughness, from III also knockback resistance."`
5. Line 418 (`info.weapons`): replace `Like armor, weapons evolve through three stages: defeat monsters with them to fill their resonance (600, then 1,800), then complete the evolution at the tier's station.` by `Like armor, weapons evolve through five stages: defeat monsters with them to fill their resonance (600, 1,800, 4,000, then 8,000), then complete the evolution where the tier's armor does (stage V at the Ascension Altar).`

In `src/main/java/com/celestialascent/datagen/LangGenDe.java` (Edit tool, CRLF) the same, in German:

1. Line 628 replace `"Für Stufe V deiner Ausrüstung, sobald Evolution 2.0 kommt."` by `"Bringt mit einem Prüfungsstern ein Ausrüstungsteil am Aufstiegsaltar auf Stufe V."`, and after it add the Spark's JEI page:

```java
        de("jei.celestialascent.info.spark_of_the_first", "Der Erste Aufgestiegene lässt ihn für jeden fallen, der gegen ihn gekämpft hat.\n\nStufe V jedes Ausrüstungsteils kostet einen Funken des Ersten, einen Prüfungsstern und das Material des Sets, am Aufstiegsaltar: einen Kolosskern (Imperial), einen Sternkern (Stellar), einen Urkern (Leere), ein Drachenherz (Aufgestiegen), zwei Kerne vom Element des Teils (Titan; das Titanen-Multiwerkzeug zwei beliebige).");
```

2. Line 709 (`info.ascension_splitter`): append `\n\nZwei Aufstiegssplitter eines Bosses bringen ein Teil seines Sets an der Station des Sets auf Stufe IV: die eines Titanen für Titanenausrüstung seines Elements (das Titanen-Multiwerkzeug: die eines beliebigen Titanen), die des Wächterkonstrukts oder des Ender-Kolosses für Imperial, die eines Himmlischen für Stellar, die des Leerenherrschers für Leere, die des Ersten Aufgestiegenen für Aufgestiegen.`, and right after that line add:

```java
        de("tooltip.celestialascent.ascension_splitter", "Aufstiegsstufen III bis V kosten Aufstiegssplitter ihres Bosses; zwei eines Bosses bringen ein Teil seines Sets auf Stufe IV");
```

3. Line 780 (`info.trial_star`): replace ` Die kommende höchste Entwicklungsstufe der Ausrüstung wird ihn brauchen.` by ` Mit einem Funken des Ersten und dem Material des Sets bringt er ein Ausrüstungsteil am Aufstiegsaltar auf Stufe V.`, and right after that line add:

```java
        de("tooltip.celestialascent.trial_star", "Bringt mit einem Funken des Ersten ein Ausrüstungsteil am Aufstiegsaltar auf Stufe V");
```

   (The same places as in `LangGen`, for symmetry.)
4. Line 482 (`info.armor`): replace the whole string by `"Diese Rüstung entwickelt sich in fünf Stufen. Kämpfe damit: Jedes besiegte Monster bringt ein Drittel seiner Lebenspunkte als Resonanz, ein Boss die Hälfte seiner Lebenspunkte.\n\nMit voller Resonanz (600 für Stufe II, 1.800 für III, 4.000 für IV, 8.000 für V) schließt du die Entwicklung ab: Stufe II bis IV an der Station des Sets (IV mit zwei Aufstiegssplittern eines der Bosse des Sets), Stufe V am Aufstiegsaltar mit einem Funken des Ersten und einem Prüfungsstern. Jede Stufe bringt mehr Rüstung und Härte, ab III auch Rückstoßresistenz."`
5. Line 444 (`info.weapons`): replace `Wie Rüstung entwickeln sich Waffen in drei Stufen: Besiege Monster damit, um ihre Resonanz zu füllen (600, dann 1.800), und schließe die Entwicklung an der Station ihrer Stufe ab.` by `Wie Rüstung entwickeln sich Waffen in fünf Stufen: Besiege Monster damit, um ihre Resonanz zu füllen (600, 1.800, 4.000, dann 8.000), und schließe die Entwicklung dort ab, wo es die Rüstung ihrer Stufe tut (Stufe V am Aufstiegsaltar).`

Check the German names against the file before you write them (`grep -n '"entity.celestialascent.sentinel_construct"\|"entity.celestialascent.ender_colossus"\|"entity.celestialascent.void_sovereign"\|"item.celestialascent.colossus_core"\|"item.celestialascent.star_core"\|"item.celestialascent.primordial_core"\|"item.celestialascent.dragon_heart"' src/main/java/com/celestialascent/datagen/LangGenDe.java`) and use the file's own names, declined for the sentence.

In `src/main/java/com/celestialascent/guide/GuideChapters.java` (Edit tool, LF):

1. Line 376 (the Trial chapter's `rewards.text`, English): replace `a Trial Star, a rare material your gear's coming highest stage will need.` by `a Trial Star, a rare material that, with a Spark of the First, takes a piece of gear to stage V.`; the German string on the next line: replace `das die kommende höchste Entwicklungsstufe der Ausrüstung brauchen wird` by `das mit einem Funken des Ersten ein Ausrüstungsteil auf Stufe V bringt`.
2. Lines 720–721 (the First Ascendant's `loot.text`): replace `which your gear's stage V will need once Evolution 2.0 arrives, and coins.` by `which with a Trial Star takes a piece of gear to stage V at the Ascension Altar, and coins.`, and `den die Entwicklungsstufe V deiner Ausrüstung brauchen wird, sobald Evolution 2.0 kommt, und Münzen.` by `der mit einem Prüfungsstern ein Ausrüstungsteil am Aufstiegsaltar auf Stufe V bringt, und Münzen.`

- [ ] **Step 7: The tests that pinned the old wording**

1. `src/main/java/com/celestialascent/test/GuideTests.java` (LF), lines 1019–1021: replace the comment and the assertion by

```java
        // The Trial Star takes a piece of gear to stage V, with a Spark of the First (C1).
        h.assertTrue(rewards.contains("a rare material that, with a Spark of the First, takes a piece of gear to stage V")
                && rewardsDe.contains("das mit einem Funken des Ersten ein Ausrüstungsteil auf Stufe V bringt"), "the Trial Star's use: " + rewards + " / " + rewardsDe);
```

   and lines 1052–1053 by

```java
        h.assertTrue(star.contains("it takes a piece of gear to stage V at the Ascension Altar.")
                && starDe.contains("bringt er ein Ausrüstungsteil am Aufstiegsaltar auf Stufe V."), "the star is for stage V: " + star + " / " + starDe);
```

2. `src/main/java/com/celestialascent/test/AscendantTextTests.java` (LF): add `"jei.celestialascent.info.spark_of_the_first",` to `KEYS` after `"tooltip.celestialascent.spark_of_the_first",` (line 67), and change `CoreTests.eq(h, 65, KEYS.size(), "the list's length");` to `CoreTests.eq(h, 66, KEYS.size(), "the list's length");`. The test's own sweep (every key naming `spark_of_the_first` on the list) now finds the new page.

- [ ] **Step 8: Run the tests**

Run: `./gradlew runData && ./gradlew runGameTestServer -PtestOnly='^c1_display:|^c1_stages:|:(trialchapter|trialjeitexts|everylineofhisisinbothlanguages|ascensionjeitexts|finalechapter)$'`
Expected: `All 20 required tests passed :)`: the 4 new ones, Task 3's 11, `GuideTests.trialChapter` and `trialJeiTexts` (the Trial Star's pinned wording), `AscendantTextTests.everyLineOfHisIsInBothLanguages` (the 66-key list), `GuideTests.ascensionJeiTexts` (the splitter's JEI page keeps its pinned sentences) and `FinaleCodexTests.finaleChapter` (the First Ascendant's `loot.text` this task rewrites).

- [ ] **Step 9: Mutation checks**

1. In `EvolutionCosts.ghosts`, drop the `st.station() == here` condition. Run `^c1_display:thestation`. Expected: FAIL, `a titan piece's stage IV is the Titan Forge's`. Restore.
2. In `StationRecipe.from`, build `cs` from `ms` (`ms.stream().map(List::of).toList()`). Run `^c1_display:jeicycles`. Expected: FAIL, `the Imperial Forge's stage IV: expected [...] but was [sentinel_construct]`. Restore.
3. In `ArmorStages.tooltip`, append only `options[0]`'s name again. Run `^c1_display:thetooltip`. Expected: FAIL, `both bosses' splitters are named`. Restore.
4. In `LangGenDe`, leave the old Spark tooltip (with "Evolution 2.0"); `./gradlew runData`; run `^c1_display:thematerials`. Expected: FAIL, `German still says Evolution 2.0: tooltip.celestialascent.spark_of_the_first` (or its stage V check). Restore; runData again.
5. In `LangGen`, move `add("tooltip.celestialascent.trial_star", ...)` back up into `firstAscendant()`, after the Spark's JEI page; `./gradlew runData`; run `:everylineofhisisinbothlanguages$`. Expected: FAIL, `on the list (LangGen.firstAscendant() writes it): tooltip.celestialascent.trial_star`. Restore; runData again.

- [ ] **Step 10: The full suite**

Run: `./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t04/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t04/suite.log`
Expected: `All 1928 required tests passed :)`. `JeiDataTests` and `EmcTests` read the examples; the examples' `mats` are unchanged, so they pass as before.

- [ ] **Step 11: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: ` M` for both generated lang files, `ArmorStages.java`, `SplitterItem.java`, `Ascendant.java`, `StationScreen.java`, `CelestialJeiPlugin.java`, `StationCategory.java`, `StationRecipe.java`, `LangGen.java`, `LangGenDe.java`, `EvolutionCosts.java`, `GuideChapters.java`, `AscendantTextTests.java`, `GuideTests.java`, `TrialItems.java`, and `?? src/main/java/com/celestialascent/test/StageDisplayTests.java`.

- [ ] **Step 12: Encodings check** (header), with `t04`.

- [ ] **Step 13: Commit**

Message file `S\t04\msg.txt`:

```
C1 Task 4: the station's next cost, JEI's choices, the materials' texts

A station shows the next stage's materials as dimmed ghosts in its
empty slots (a slot's choices take turns); a station recipe's example
carries every item each slot takes, so JEI cycles the listed bosses'
splitters (and any core); the tooltip names every choice. The splitter
and the Trial Star get a tooltip line, the Spark a JEI page; the
armour and weapon pages count five stages; "once Evolution 2.0
arrives" is gone.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add -A src/main/java/com/celestialascent src/generated/resources/assets/celestialascent/lang && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t04/msg.txt`

---

## Phase C: set bonuses 2.0

### Task 5: The 2-piece bonuses, and the `first_ascendant` reference row at 44 health

**Spec:** §2.1 (the 2-piece bonus with 2 or more pieces; mixed sets get both; a full set has its 2-piece too), §2.4 (the 2-piece bonuses' attributes count in the gear score), §1.5. **Decisions:** C.3 (a piece-count helper and a 2-piece hook in `ArmorSets`; attribute 2-piece bonuses through `syncBonuses`; `onTick` reacts to piece-count changes; mixed sets get both), B.5 (the reference row 40 → 44; no other row changes). **Adaptations:** A10 (the Titan 2-piece is the worn elements' whole level I: frost walk and freeze immunity, water breathing and swim, +10 % speed, fire resistance, and the frost slow on attackers; confirmed by the coordinator's answer Q1: no attribute, so the gear score stays the same), A24 (each piece's tooltip names its set's 2-piece bonus). **The coordinator's decisions:** R2 (the Stellar 2-piece is idle under the full Stellar set, as the Titan 2-piece is), R7 (`Bosses2Tests.hurtable`: a test that hurts a fresh player first ends its spawn protection).

`ArmorSets` counts the worn pieces of each set. Every set worn with two or more pieces gets its 2-piece abilities ticked and its 2-piece attribute bonuses (ids `celestialascent:set2_<set>_<name>`), which `syncBonuses(ServerPlayer)` puts on together with the full set's, so `BenchGear` and `GearScore` see them as they see the full set's. The player tick compares the sets worn in pairs with the last tick's and unequips what dropped below two, so a change of pieces that changes no full set is noticed. The Titan 2-piece is `TitanAbilities` with every element capped at level I, idle while the full Titan set is worn (whose own levels include it, and which writes the same modifiers). The Stellar 2-piece is idle while the full Stellar set is worn too: the full set glides while not sneaking, so sneaking is how its wearer drops fast ("sneak to drop", its tooltip and the Codex), and the 2-piece's slow fall while sneaking would take that away.

The Titan 2-piece's frost slows an attacker from the hurt hook (`onHurt`), which a test reaches only by hurting a player. A fresh survival player refuses every hit that does not bypass invulnerability for its first 60 ticks (`ServerPlayer.spawnInvulnerableTime`, LANE-GUIDE §8), and no `LivingIncomingDamageEvent` fires: this task adds `Bosses2Tests.hurtable(p)`, which runs those ticks at once, and every later test that hurts a player calls it (header, GameTest rules).

**Check of decision B.5** (done by the planner at `fb8621d0`; Step 1's test pins it): the scored attributes are damage, attack speed, max health, armour, toughness and protection (`GearScore` :222–260). The 2-piece bonuses: Titan (abilities and `titan_storm_speed`, movement speed: not scored), Imperial (entity and block reach: not scored), Stellar and Void (abilities), Ascendant (+4 max health: scored). The reference rows (`BossReference.ROWS`): the four titans' netherite or one Titan chestplate (no pair), the Sentinel's and Colossus's full Titan set (abilities only), the Seraph's and Leviathan's full Imperial set and the Herald's three Imperial pieces (reach only), the Sovereign's full Stellar set (an ability), the First Ascendant's full Ascendant set (+4 health). Only that row's numbers change: `maxHealth` 40 → 44. `OneShotCap.limit` reads `BASE_HEALTH`, unchanged.

**Files:**
- Modify: `src/main/java/com/celestialascent/armor/ArmorSets.java` (CRLF: the pair maps, `pairAbility`, `pairBonus`, `pieceCounts`, `pairedSets`, `syncBonuses`, `onTick`, `onInvulnerabilityCheck`, `onHurt`, `onLogout`; shared)
- Modify: `src/main/java/com/celestialascent/titans/TitanAbilities.java` (CRLF: the nested `TwoPiece`)
- Modify: `src/main/java/com/celestialascent/stars/StellarAbilities.java` (CRLF: the nested `TwoPiece`)
- Modify: `src/main/java/com/celestialascent/abyss/VoidAbilities.java` (CRLF: the nested `TwoPiece`)
- Modify: `src/main/java/com/celestialascent/titans/Titans.java` (CRLF: line 230), `src/main/java/com/celestialascent/empire/Empire.java` (CRLF: after line 208), `src/main/java/com/celestialascent/stars/Stars.java` (CRLF: after line 172), `src/main/java/com/celestialascent/abyss/Abyss.java` (CRLF: after lines 178 and 189): the registrations
- Modify: `src/main/java/com/celestialascent/armor/CelestialArmorItem.java` (CRLF: the 2-piece line)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java`, `LangGenDe.java` (CRLF: five `set2` keys after the set lines)
- Modify: `src/main/java/com/celestialascent/boss/difficulty/BossReference.java` (LF: the `first_ascendant` row, its comment, the class javadoc's bonus sentence; shared)
- Modify: `src/main/java/com/celestialascent/test/BossReferenceTests.java` (LF: `fullSetBonusesCount`, lines 252–266)
- Modify: `src/main/java/com/celestialascent/test/Bosses2Tests.java` (CRLF: `hurtable`, after `survivalPlayer`; a shared test helper)
- Test: `src/main/java/com/celestialascent/test/TwoPieceTests.java` (new, LF, batch `c1_two_piece`, 6 tests)

- [ ] **Step 1: The failing tests**

In `src/main/java/com/celestialascent/test/Bosses2Tests.java` (Edit tool, CRLF) add after `survivalPlayer(...)` (it ends at line 2214):

```java

    /**
     * Ends a fresh test player's spawn protection now: a ServerPlayer refuses every hit that does not bypass
     * invulnerability for its first 60 ticks (ServerPlayer.spawnInvulnerableTime, counted down by ServerPlayer.tick, which
     * the level runs once a tick; LANE-GUIDE §8), so a test that hurts one at once runs those ticks here first. That tick
     * is the light one (game mode, container sync, criteria; it also counts the hurt cooldown down): it fires no
     * PlayerTickEvent and moves nothing.
     */
    static void hurtable(ServerPlayer p) {
        for (int i = 0; i <= 60; i++) p.tick();
    }
```

Create `src/main/java/com/celestialascent/test/TwoPieceTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.GearScore;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;

/** Set bonuses 2.0 (spec §2.1): two pieces of a set bring its 2-piece bonus, mixed sets both, a full set its own too. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TwoPieceTests {
    private TwoPieceTests() {}

    static final String TWO = "c1_two_piece";

    static void wear(ServerPlayer p, String set, String... pieces) {
        for (String piece : pieces) {
            ItemStack s = BenchGear.enchanted(p.serverLevel(), "celestialascent:" + set + "_" + piece, null, 0);
            p.setItemSlot(p.getEquipmentSlotForItem(s), s);
        }
    }

    /** One player tick's set dispatch (ArmorSets.onTick), without the movement a doTick() would also run. */
    static void tick(ServerPlayer p) {
        ArmorSets.onTick(new PlayerTickEvent.Post(p));
    }

    static boolean has(ServerPlayer p, Holder<Attribute> attr, String id) {
        return p.getAttribute(attr).getModifier(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id)) != null;
    }

    /**
     * The Titan 2-piece (the coordinator's answer Q1: each worn element's whole level I): frost's freeze immunity and its
     * slow on an attacker, storm's +10 % speed, tide's water breathing and faster swimming, magma's fire resistance; one
     * piece gives none of it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TWO)
    public static void titanTwoPieceGivesItsElementsAtLevelOne(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Zombie zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(6, 2, 4));
        try {
            Bosses2Tests.hurtable(p);
            ItemStack helm = new ItemStack(Titans.HELMET.get()), chest = new ItemStack(Titans.CHESTPLATE.get());
            helm.set(Titans.ELEMENT.get(), Element.FROST);
            chest.set(Titans.ELEMENT.get(), Element.STORM);
            p.setItemSlot(EquipmentSlot.HEAD, helm);
            tick(p);
            h.assertFalse(p.isInvulnerableTo(p.damageSources().freeze()), "one piece: nothing");
            p.setItemSlot(EquipmentSlot.CHEST, chest);
            tick(p);
            CoreTests.eq(h, Map.of(SetId.TITAN, 2), ArmorSets.pieceCounts(p), "two titan pieces");
            h.assertTrue(p.isInvulnerableTo(p.damageSources().freeze()), "frost I: freeze immunity");
            GearScoreTests.near(h, 0.10, p.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(
                    ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "titan_storm_speed")).amount(), 1e-9, "storm I: +10 % speed");
            p.hurt(p.damageSources().mobAttack(zombie), 1);
            MobEffectInstance slow = zombie.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            h.assertTrue(slow != null && slow.getAmplifier() == 1, "frost I: the attacker slowed (Slowness II)");
            ItemStack tideBoots = new ItemStack(Titans.BOOTS.get());
            tideBoots.set(Titans.ELEMENT.get(), Element.TIDE);
            p.setItemSlot(EquipmentSlot.FEET, tideBoots);
            tick(p);
            h.assertTrue(p.hasEffect(MobEffects.WATER_BREATHING), "tide I: water breathing");
            h.assertTrue(has(p, NeoForgeMod.SWIM_SPEED, "titan_tide_swim"), "tide I: faster swimming");
            GearScoreTests.near(h, 0.35, p.getAttribute(NeoForgeMod.SWIM_SPEED).getModifier(
                    ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "titan_tide_swim")).amount(), 1e-9, "tide I: swimming +35 %");
            ItemStack magmaBoots = new ItemStack(Titans.BOOTS.get());
            magmaBoots.set(Titans.ELEMENT.get(), Element.MAGMA);
            p.setItemSlot(EquipmentSlot.FEET, magmaBoots);
            tick(p);
            h.assertTrue(p.hasEffect(MobEffects.FIRE_RESISTANCE), "magma I (magma boots, still three pieces): fire resistance");
            h.assertFalse(has(p, NeoForgeMod.SWIM_SPEED, "titan_tide_swim"), "no tide piece left: the faster swimming goes");
            p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
            tick(p);
            h.assertFalse(has(p, Attributes.MOVEMENT_SPEED, "titan_storm_speed"), "down to one piece: the speed goes");
            h.assertFalse(p.isInvulnerableTo(p.damageSources().freeze()), "and the freeze immunity");
        } finally {
            CoreTests.removePlayers(h, p);
            zombie.discard();
        }
        h.succeed();
    }

    /** The Imperial 2-piece: +0.5 entity and block reach; the full set's +1 and the 2-piece's +0.5 together. */
    @GameTest(template = CoreTests.FLOOR, batch = TWO)
    public static void imperialTwoPieceReaches(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            double entity = p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE), block = p.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE);
            wear(p, "imperial", "helmet", "boots");
            ArmorSets.syncBonuses(p);
            GearScoreTests.near(h, entity + 0.5, p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE), 1e-9, "two pieces: +0.5 reach");
            GearScoreTests.near(h, block + 0.5, p.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE), 1e-9, "two pieces: +0.5 block reach");
            h.assertTrue(has(p, Attributes.ENTITY_INTERACTION_RANGE, "set2_imperial_reach"), "by its own id");
            wear(p, "imperial", "chestplate", "leggings");
            ArmorSets.syncBonuses(p);
            GearScoreTests.near(h, entity + 1.5, p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE), 1e-9, "the full set: +1 and +0.5");
            p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
            ArmorSets.syncBonuses(p);
            GearScoreTests.near(h, entity, p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE), 1e-9, "one piece: none");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * The Stellar 2-piece: slow falling while sneaking in the air and falling; not while Grounded, not without sneaking;
     * idle under the full Stellar set (the coordinator's decision R2), which glides while not sneaking and whose wearer
     * sneaks to drop fast.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TWO)
    public static void stellarTwoPieceSlowFallsWhileSneaking(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            wear(p, "stellar", "leggings", "boots");
            p.setOnGround(false);
            p.setDeltaMovement(0, -0.5, 0);
            p.setShiftKeyDown(false);
            tick(p);
            h.assertFalse(p.hasEffect(MobEffects.SLOW_FALLING), "two pieces, not sneaking: no slow falling (the glide is the full set's)");
            p.setShiftKeyDown(true);
            tick(p);
            h.assertTrue(p.hasEffect(MobEffects.SLOW_FALLING), "sneaking in the air: slow falling");
            p.removeEffect(MobEffects.SLOW_FALLING);
            p.addEffect(new MobEffectInstance(GroundedEffect.GROUNDED, 100));
            tick(p);
            h.assertFalse(p.hasEffect(MobEffects.SLOW_FALLING), "never while Grounded");
            p.removeEffect(GroundedEffect.GROUNDED);
            wear(p, "stellar", "helmet", "chestplate");
            p.setDeltaMovement(0, -0.5, 0);
            tick(p);
            h.assertFalse(p.hasEffect(MobEffects.SLOW_FALLING), "the full set, sneaking: it drops fast (its glide and sneak-to-drop win)");
            p.setShiftKeyDown(false);
            tick(p);
            h.assertTrue(p.hasEffect(MobEffects.SLOW_FALLING), "the full set, not sneaking: its own glide");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** The Void 2-piece: immune to Darkness. */
    @GameTest(template = CoreTests.FLOOR, batch = TWO)
    public static void voidTwoPieceIgnoresDarkness(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            wear(p, "void", "helmet");
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200));
            tick(p);
            h.assertTrue(p.hasEffect(MobEffects.DARKNESS), "one piece: Darkness stays");
            wear(p, "void", "chestplate");
            tick(p);
            h.assertFalse(p.hasEffect(MobEffects.DARKNESS), "two pieces: Darkness goes");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** The Ascendant 2-piece: +4 health, scored like the full set's (B1); a full set has 20 + 20 + 4; the reference row says 44. */
    @GameTest(template = CoreTests.FLOOR, batch = TWO)
    public static void ascendantTwoPieceHealthCounts(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            wear(p, "ascendant", "helmet", "chestplate");
            BenchGear.applyEquipment(p);
            GearScoreTests.near(h, 24, p.getAttributeValue(Attributes.MAX_HEALTH), 1e-9, "two pieces: +4 health");
            GearScoreTests.near(h, 24, GearScore.maxHealth(p), 1e-9, "the gear score counts it");
            wear(p, "ascendant", "leggings", "boots");
            BenchGear.applyEquipment(p);
            GearScoreTests.near(h, 44, GearScore.maxHealth(p), 1e-9, "the full set: 20 + 20 + 4");
            GearScoreTests.near(h, 44, BossReference.row("first_ascendant").maxHealth(), 1e-9, "the First Ascendant's reference row (decision B.5)");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** Decision C.3: two Imperial and two Void pieces get both 2-piece bonuses; a piece taken off, no full set changing, drops one. */
    @GameTest(template = CoreTests.FLOOR, batch = TWO)
    public static void mixedSetsGetBothAndLoseOneWithAPiece(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            wear(p, "imperial", "helmet", "chestplate");
            wear(p, "void", "leggings", "boots");
            tick(p);
            CoreTests.eq(h, Map.of(SetId.IMPERIAL, 2, SetId.VOID, 2), ArmorSets.pieceCounts(p), "two and two");
            h.assertTrue(has(p, Attributes.ENTITY_INTERACTION_RANGE, "set2_imperial_reach"), "the Imperial 2-piece");
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200));
            tick(p);
            h.assertFalse(p.hasEffect(MobEffects.DARKNESS), "the Void 2-piece");
            p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.NETHERITE_BOOTS));
            p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
            tick(p);
            h.assertFalse(has(p, Attributes.ENTITY_INTERACTION_RANGE, "set2_imperial_reach"), "one Imperial piece left: its bonus goes at the next tick");
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200));
            tick(p);
            h.assertTrue(p.hasEffect(MobEffects.DARKNESS), "one Void piece left: Darkness stays");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }
}
```

`BenchGear.enchanted(level, id, null, 0)` adds no enchantment for level 0 (`if (lvl > 0)`), so the `null` key is never read.

Run: `./gradlew runGameTestServer -PtestOnly='^c1_two_piece:'`
Expected: compile errors: `ArmorSets.pieceCounts` does not exist, `ArmorSets.onTick` is used with a constructed event (it is public: that compiles).

- [ ] **Step 2: The piece count and the 2-piece hook in `ArmorSets`**

In `src/main/java/com/celestialascent/armor/ArmorSets.java` (Edit tool, CRLF):

1. Add the imports `java.util.EnumSet` and `java.util.Set`. Replace the class javadoc `/** Full-set detection, set attribute bonuses and ability dispatch. */` by

```java
/**
 * Set detection, set attribute bonuses and ability dispatch: a full set's (all four pieces), and each set's 2-piece bonus
 * (two or more of its pieces; a full set has it too, and two sets of two pieces each have both).
 */
```

2. After `private static final Map<UUID, SetId> WORN = new HashMap<>();` add:

```java
    /** 2-piece abilities and attribute bonuses per set (spec §2.1). */
    private static final Map<SetId, List<ArmorAbility>> PAIR_ABILITIES = new EnumMap<>(SetId.class);
    private static final Map<SetId, List<AttrBonus>> PAIR_BONUSES = new EnumMap<>(SetId.class);
    /** The sets each player wore two or more pieces of at its last tick. */
    private static final Map<UUID, Set<SetId>> PAIRED = new HashMap<>();
    /** How many pieces of a set bring its 2-piece bonus. */
    public static final int PAIR = 2;
```

3. After `bonus(...)` add:

```java

    /** A set's 2-piece ability: ticked (and asked as {@link #ability}s are) while two or more of its pieces are worn. */
    public static void pairAbility(SetId set, ArmorAbility ability) {
        PAIR_ABILITIES.computeIfAbsent(set, s -> new ArrayList<>()).add(ability);
    }

    /** A set's 2-piece attribute bonus, id {@code celestialascent:set2_<set>_<name>}: on while two or more of its pieces are worn. */
    public static void pairBonus(SetId set, Holder<Attribute> attr, String name, double amount, AttributeModifier.Operation op) {
        PAIR_BONUSES.computeIfAbsent(set, s -> new ArrayList<>())
                .add(new AttrBonus(attr, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "set2_" + set.key + "_" + name), amount, op));
    }

    /** How many pieces of each set are worn (sets with none left out). */
    public static Map<SetId, Integer> pieceCounts(LivingEntity e) {
        Map<SetId, Integer> out = new EnumMap<>(SetId.class);
        for (EquipmentSlot slot : SLOTS) {
            if (e.getItemBySlot(slot).getItem() instanceof CelestialArmorItem a) out.merge(a.set, 1, Integer::sum);
        }
        return out;
    }

    /** The sets worn with {@link #PAIR} or more pieces. */
    public static Set<SetId> pairedSets(LivingEntity e) {
        Set<SetId> out = EnumSet.noneOf(SetId.class);
        pieceCounts(e).forEach((set, n) -> {
            if (n >= PAIR) out.add(set);
        });
        return out;
    }

    private static List<ArmorAbility> pairAbilities(Set<SetId> sets) {
        List<ArmorAbility> out = new ArrayList<>();
        for (SetId s : sets) out.addAll(PAIR_ABILITIES.getOrDefault(s, List.of()));
        return out;
    }
```

4. Replace `syncBonuses(ServerPlayer p)`'s body and javadoc:

```java
    /**
     * Applies or removes set attribute bonuses so they match the sets the player wears: the full set's ({@link #fullSet})
     * and every 2-piece bonus of a set worn with two or more pieces ({@link #pairedSets}), as the player tick does when they
     * change; calling it again changes nothing. For test.BenchGear: mock players never tick.
     */
    public static void syncBonuses(ServerPlayer p) {
        syncBonuses(p, fullSet(p));
        syncPairBonuses(p, pairedSets(p));
    }
```

and after `syncBonuses(ServerPlayer p, SetId set)` add:

```java

    /** Applies or removes 2-piece attribute bonuses so they match {@code sets}. */
    static void syncPairBonuses(ServerPlayer p, Set<SetId> sets) {
        for (Map.Entry<SetId, List<AttrBonus>> e : PAIR_BONUSES.entrySet()) {
            for (AttrBonus b : e.getValue()) {
                AttributeInstance inst = p.getAttribute(b.attribute());
                if (inst == null) continue;
                if (sets.contains(e.getKey())) inst.addOrUpdateTransientModifier(new AttributeModifier(b.id(), b.amount(), b.op()));
                else inst.removeModifier(b.id());
            }
        }
    }
```

5. Replace `onTick` by:

```java
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        // 2-piece: a change of pieces that changes no full set still changes the pairs (decision C.3).
        Set<SetId> pairs = pairedSets(p);
        Set<SetId> pairsBefore = PAIRED.getOrDefault(p.getUUID(), Set.of());
        if (!pairs.equals(pairsBefore)) {
            Set<SetId> dropped = EnumSet.noneOf(SetId.class);
            for (SetId s : pairsBefore) if (!pairs.contains(s)) dropped.add(s);
            for (ArmorAbility a : pairAbilities(dropped)) a.onUnequip(p);
            syncPairBonuses(p, pairs);
            if (pairs.isEmpty()) PAIRED.remove(p.getUUID());
            else PAIRED.put(p.getUUID(), EnumSet.copyOf(pairs));
        }
        SetId set = fullSet(p);
        SetId before = WORN.get(p.getUUID());
        if (set != before) {
            for (ArmorAbility a : abilities(before)) a.onUnequip(p);
            syncBonuses(p, set);
            if (set == null) WORN.remove(p.getUUID());
            else WORN.put(p.getUUID(), set);
            // Losing creative flight mid-air: stop flying (the attribute alone does not do this).
            if (!p.isCreative() && !p.isSpectator() && !p.mayFly() && p.getAbilities().flying) {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
            }
        }
        for (ArmorAbility a : abilities(set)) a.tick(p);
        for (ArmorAbility a : pairAbilities(pairs)) a.tick(p);
    }
```

6. In `onInvulnerabilityCheck` replace `for (ArmorAbility a : abilities(fullSet(p))) {` by `for (ArmorAbility a : allAbilities(p)) {`; in `onHurt` replace `for (ArmorAbility a : abilities(fullSet(victim))) a.onHurt(victim, e);` by `for (ArmorAbility a : allAbilities(victim)) a.onHurt(victim, e);`; and add after `abilities(SetId)`:

```java

    /** The full set's abilities, then the 2-piece abilities of every set worn in pairs: what the hurt and invulnerability hooks ask. */
    private static List<ArmorAbility> allAbilities(ServerPlayer p) {
        List<ArmorAbility> out = new ArrayList<>(abilities(fullSet(p)));
        out.addAll(pairAbilities(pairedSets(p)));
        return out;
    }
```

7. In `onLogout` add `        PAIRED.remove(e.getEntity().getUUID());`.

`onKey` stays the full set's: no 2-piece bonus has a key.

- [ ] **Step 3: The three 2-piece abilities**

1. In `src/main/java/com/celestialascent/titans/TitanAbilities.java` (Edit tool, CRLF) add as the class's last member:

```java

    /**
     * The Titan 2-piece (spec §2.1): each element of the worn titan pieces at level I, whatever the count (frost: freeze
     * immunity, frost walk, the slow on attackers; tide: water breathing, swim; storm: +10 % speed; magma: fire resistance).
     * Idle while the full Titan set is worn: its own levels hold these, and it writes the same modifiers.
     */
    public static class TwoPiece extends TitanAbilities {
        private static boolean full(ServerPlayer p) {
            return ArmorSets.fullSet(p) == com.celestialascent.armor.SetId.TITAN;
        }

        @Override
        public Map<Element, Integer> levels(ServerPlayer p) {
            Map<Element, Integer> out = super.levels(p);
            out.replaceAll((e, n) -> Math.min(1, n));
            return out;
        }

        @Override
        public void tick(ServerPlayer p) {
            if (!full(p)) super.tick(p);
        }

        @Override
        public boolean invulnerableTo(ServerPlayer p, DamageSource source) {
            return !full(p) && super.invulnerableTo(p, source);
        }

        @Override
        public void onHurt(ServerPlayer p, LivingIncomingDamageEvent e) {
            if (!full(p)) super.onHurt(p, e);
        }

        @Override
        public void onUnequip(ServerPlayer p) {
            if (!full(p)) super.onUnequip(p);
        }
    }
```

2. In `src/main/java/com/celestialascent/stars/StellarAbilities.java` (Edit tool, CRLF) add as the class's last member:

```java

    /**
     * The Stellar 2-piece (spec §2.1): slow falling while sneaking in the air and falling. Never while Grounded
     * (GroundedEffect removes slow falling on every refresh, so it would flicker) nor in creative flight. Idle while the
     * full Stellar set is worn: its glide works while not sneaking, so sneaking is how its wearer drops fast, which the slow
     * fall would take away (the set's tooltip and the Codex say "sneak to drop").
     */
    public static class TwoPiece implements ArmorAbility {
        @Override
        public void tick(ServerPlayer p) {
            if (com.celestialascent.armor.ArmorSets.fullSet(p) == com.celestialascent.armor.SetId.STELLAR) return;
            if (!p.onGround() && p.isShiftKeyDown() && p.getDeltaMovement().y < 0 && !p.getAbilities().flying
                    && !p.hasEffect(com.celestialascent.effects.GroundedEffect.GROUNDED)) {
                p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 10, 0, true, false, true));
            }
        }
    }
```

3. In `src/main/java/com/celestialascent/abyss/VoidAbilities.java` (Edit tool, CRLF) add as the class's last member:

```java

    /** The Void 2-piece (spec §2.1): immune to Darkness (removed each tick, as the full set does). */
    public static class TwoPiece implements ArmorAbility {
        @Override
        public void tick(ServerPlayer p) {
            if (p.hasEffect(MobEffects.DARKNESS)) p.removeEffect(MobEffects.DARKNESS);
        }
    }
```

- [ ] **Step 4: The registrations**

1. `src/main/java/com/celestialascent/titans/Titans.java` (CRLF), after line 230 (`ArmorSets.ability(SetId.TITAN, new TitanAbilities());`): `        ArmorSets.pairAbility(SetId.TITAN, new TitanAbilities.TwoPiece());`
2. `src/main/java/com/celestialascent/empire/Empire.java` (CRLF), after line 208:

```java
        ArmorSets.pairBonus(SetId.IMPERIAL, Attributes.ENTITY_INTERACTION_RANGE, "reach", 0.5, AttributeModifier.Operation.ADD_VALUE);
        ArmorSets.pairBonus(SetId.IMPERIAL, Attributes.BLOCK_INTERACTION_RANGE, "block_reach", 0.5, AttributeModifier.Operation.ADD_VALUE);
```

3. `src/main/java/com/celestialascent/stars/Stars.java` (CRLF), after line 172: `        ArmorSets.pairAbility(SetId.STELLAR, new StellarAbilities.TwoPiece());`
4. `src/main/java/com/celestialascent/abyss/Abyss.java` (CRLF), after line 178 (the Void bonuses): `        ArmorSets.pairAbility(SetId.VOID, new VoidAbilities.TwoPiece());`, and after line 189 (the Ascendant bonuses): `        ArmorSets.pairBonus(SetId.ASCENDANT, Attributes.MAX_HEALTH, "health", 4, AttributeModifier.Operation.ADD_VALUE);`

- [ ] **Step 5: The tooltip's 2-piece line**

In `src/main/java/com/celestialascent/armor/CelestialArmorItem.java` (Edit tool, CRLF), before `        // What the set ability gains at set stages II to V` add:

```java
        // The 2-piece bonus: any two pieces of this set.
        lines.add(Component.literal(" ").append(Component.translatable("tooltip.celestialascent.set2." + set.key)).withStyle(ChatFormatting.GRAY));
```

In `LangGen.java` (CRLF), after `add("tooltip.celestialascent.set.ascendant.5", ...)` (line 241) add:

```java
        add("tooltip.celestialascent.set2.titan", "Any 2 pieces: each worn element at level I");
        add("tooltip.celestialascent.set2.imperial", "Any 2 pieces: +0.5 reach");
        add("tooltip.celestialascent.set2.stellar", "Any 2 pieces: slow falling while sneaking in the air");
        add("tooltip.celestialascent.set2.void", "Any 2 pieces: immune to darkness");
        add("tooltip.celestialascent.set2.ascendant", "Any 2 pieces: +2 hearts");
```

In `LangGenDe.java` (CRLF), after the German `set.ascendant.5` line:

```java
        de("tooltip.celestialascent.set2.titan", "2 beliebige Teile: jedes getragene Element auf Stufe I");
        de("tooltip.celestialascent.set2.imperial", "2 beliebige Teile: +0,5 Reichweite");
        de("tooltip.celestialascent.set2.stellar", "2 beliebige Teile: sanft fallen beim Schleichen in der Luft");
        de("tooltip.celestialascent.set2.void", "2 beliebige Teile: immun gegen Dunkelheit");
        de("tooltip.celestialascent.set2.ascendant", "2 beliebige Teile: +2 Herzen");
```

- [ ] **Step 6: The reference row**

In `src/main/java/com/celestialascent/boss/difficulty/BossReference.java` (Edit tool, LF):

1. In the class javadoc replace the two wrapped lines 44–45
```
 * set's 4 x 6 counts as 20), and a full armor set's bonuses (ArmorSets), which no reference set has for the score yet
 * (Titan: none; Imperial: reach; Stellar: none); a row wearing the Void set would have 24 health. Elements change no
```
by
```
 * set's 4 x 6 counts as 20), and a set's attribute bonuses (ArmorSets: the full set's and the 2-piece bonus of every set
 * worn with two or more pieces), which no reference set but the Ascendant has for the score (Titan: none; Imperial:
 * reach, not scored; Stellar: none; the Ascendant's 2-piece +4 health is scored); a row wearing the Void set would have
 * 24 health. Elements change no
```
(line 46, ` * number. Pure data ...`, follows unchanged).
2. Replace the comment `// set; the set's +20 health; armor 6 + 9 + 12 + 6, capped at 30.` by `// set; the set's +20 health and its 2-piece +4 (C1); armor 6 + 9 + 12 + 6, capped at 30.`, and in that row `BASE_HEALTH + 20` by `BASE_HEALTH + 24`.

In `src/main/java/com/celestialascent/test/BossReferenceTests.java` (Edit tool, LF), in `fullSetBonusesCount`:

1. Replace `GearScoreTests.near(h, 40, GearScore.maxHealth(p), 1e-9, "Ascendant: 20 + 20");` by `GearScoreTests.near(h, 44, GearScore.maxHealth(p), 1e-9, "Ascendant: 20 + 20 + its 2-piece's 4");`.
2. Replace the comment `// Three pieces are no set: swapping the boots for Stellar ones takes the bonuses off.` by `// Three pieces are no full set: swapping the boots for Stellar ones takes the full set's bonuses off; three pieces keep the 2-piece +4 health.`
3. Replace `GearScoreTests.near(h, 20, GearScore.maxHealth(p), 1e-9, "no set: 20");` by `GearScoreTests.near(h, 24, GearScore.maxHealth(p), 1e-9, "no full set: 20 + the 2-piece's 4");`.

The Void set's own +4 (`set_void_health`) and its 24 stay as they were: the Void 2-piece is no attribute.

- [ ] **Step 7: Run the tests**

Run: `./gradlew runData && ./gradlew runGameTestServer -PtestOnly='^c1_two_piece:|^b1_items:|:(boundonarrival|releasedoneverywayout|titanelementlevels|voiddashleavesnostaledamage)$'`
Expected: `All 38 required tests passed :)`: the 6 new ones, the `b1_items` batch (GearScoreTests and BossReferenceTests: 28 tests at `fb8621d0`), the two `SkyTests` that wear the Ascendant set (`boundOnArrival`, `releasedOnEveryWayOut`; `SkyTests.ascendantSet` is their helper, no test), `TitanTests.titanElementLevels` and `BossKnockbackTests.voidDashLeavesNoStaleDamage`. If the count differs, compare the `b1_items` lines of the base log and report the number.

- [ ] **Step 8: Mutation checks**

1. In `ArmorSets.syncBonuses(ServerPlayer)`, drop the `syncPairBonuses` line. Run `^c1_two_piece:ascendant`. Expected: FAIL, `two pieces: +4 health: expected 24 but was 20`. Restore.
2. In `ArmorSets.onTick`, drop the pairs block (keep the pairs' tick). Run `^c1_two_piece:mixed`. Expected: FAIL, `the Imperial 2-piece` (no bonus ever applied). Restore.
3. In `ArmorSets.PAIR`, write 3. Run `^c1_two_piece:`. Expected: FAIL in all six (the titan test at `frost I: freeze immunity`, before its third piece goes on; the others at their two-piece checks). Restore.
4. In `StellarAbilities.TwoPiece.tick`, drop the Grounded check. Run `^c1_two_piece:stellar`. Expected: FAIL, `never while Grounded`. Restore.
5. In `StellarAbilities.TwoPiece.tick`, drop the full-set line. Run `^c1_two_piece:stellar`. Expected: FAIL, `the full set, sneaking: it drops fast (its glide and sneak-to-drop win)`. Restore.
6. In `ArmorSets.onHurt`, put back `for (ArmorAbility a : abilities(fullSet(victim))) a.onHurt(victim, e);` (the full set's only). Run `^c1_two_piece:titan`. Expected: FAIL, `frost I: the attacker slowed (Slowness II)`. Restore.
7. In the titan test, drop `Bosses2Tests.hurtable(p);` for one run. Expected: FAIL, `frost I: the attacker slowed (Slowness II)` (the fresh player refuses the zombie's blow, no hurt hook runs). Restore.

- [ ] **Step 9: The full suite**

Run: `./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t05/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t05/suite.log`
Expected: `All 1934 required tests passed :)`. A test elsewhere that pins an Ascendant wearer's 40 health (the planner found only `BossReferenceTests`) or a 3-piece Imperial reach: report it with its line before changing it.

- [ ] **Step 10: runData and the tree; Encodings check** (header), with `t05`.

Run: `./gradlew runData && git status --short`
Expected: ` M` for both generated lang files, `ArmorSets.java`, `CelestialArmorItem.java`, `TitanAbilities.java`, `StellarAbilities.java`, `VoidAbilities.java`, `Titans.java`, `Empire.java`, `Stars.java`, `Abyss.java`, `LangGen.java`, `LangGenDe.java`, `BossReference.java`, `BossReferenceTests.java`, `Bosses2Tests.java`, and `?? src/main/java/com/celestialascent/test/TwoPieceTests.java`.

- [ ] **Step 11: Commit**

Message file `S\t05\msg.txt`:

```
C1 Task 5: the 2-piece bonuses, the First Ascendant's row at 44

ArmorSets counts each set's worn pieces; two or more bring the set's
2-piece abilities and attribute bonuses (set2_<set>_<name>), a full set
its own too, two sets of two both. syncBonuses puts them on with the
full set's, so the gear score and the bench see them; the player tick
notices a pair dropping without any full set changing. Titan: the worn
elements at level I (the slow on attackers and faster swimming too);
Imperial: +0.5 reach; Stellar: slow falling while sneaking (not
Grounded, idle under the full set, whose sneak drops); Void: no
Darkness; Ascendant: +4 health, so the first_ascendant reference row
is 44. Bosses2Tests.hurtable ends a test player's spawn protection.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add -A src/main/java/com/celestialascent src/generated/resources/assets/celestialascent/lang && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t05/msg.txt`

---

### Task 6: `PlayerFx`, `AbilityTargets`, `PlayerAlly`: what every new ability shares

**Spec:** §2.2 (drawn with the 2.0 effect geometry, not particles; the limits against bosses). **Decisions:** C.4 (a server-side sender for player abilities reusing `BossFx.prepare` and `BossFxPayload`, no new payload; to the players tracking the entity and the player themselves; the development guards, each effect with a test that would have thrown), C.5 (one helper decides what a boss is: `instanceof CelestialBoss`, minor bosses and guards included; minions are no bosses).

`PlayerFx.send(owner, spec)` checks a spec as a boss's is checked (`BossFx.prepare`: a problem or a spot outside the world border throws in development, is fixed or dropped in production), seeds it, and sends `BossFxPayload.start` under the owner's entity id to every player tracking the owner (`ChunkMap.getPlayersWatching`, NeoForge's) and to the owner if it is a player, each only if its connection has the channel, as `BossFx.send` does. The client stores and draws an effect under any entity (`FxRenderer.accept` casts to nothing). Development runs keep the last 256 sent effects for the tests (`PlayerFx.sent()`), including those no mock player could receive. A player's effects are short (at most 60 ticks), so a player who starts tracking later is not sent the running ones (bosses' long effects are; `BossFx.LONG`).

`AbilityTargets` is the one place that says what a boss is for the abilities' limits (`boss`), what a player's own ally is (`ally`: a `PlayerAlly`, Task 8's sentinel and image), and which monsters an ability hits (`monster`, `monstersNear`).

**Files:**
- Create: `src/main/java/com/celestialascent/armor/PlayerFx.java` (LF)
- Create: `src/main/java/com/celestialascent/armor/AbilityTargets.java` (LF)
- Create: `src/main/java/com/celestialascent/armor/PlayerAlly.java` (LF)
- Test: `src/main/java/com/celestialascent/test/PlayerFxTests.java` (new, LF, batch `c1_fx`, 2 tests)

- [ ] **Step 1: The failing tests**

Create `src/main/java/com/celestialascent/test/PlayerFxTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.core.Fx2;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.empire.ShieldDrone;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The shared parts of the set abilities 2.0 (decisions C.4, C.5): player Fx and the boss limits' helper. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class PlayerFxTests {
    private PlayerFxTests() {}

    static final String FX = "c1_fx";

    /** Whether sending this spec throws (development's guard), as BossFx.prepare does for a boss's effect. */
    static boolean refused(ServerPlayer p, Fx2.Spec spec) {
        try {
            PlayerFx.send(p, spec);
            return false;
        } catch (IllegalArgumentException expected) {
            return true;
        }
    }

    /**
     * Decision C.4: an effect goes out under the player's entity id, seeded, logged with the player among its receivers (a
     * mock player has no channel, so nothing is really sent); a wave with no horizontal direction, a bolt of no length and
     * an effect outside the world border are refused as a boss's are.
     */
    @GameTest(template = CoreTests.FLOOR, batch = FX)
    public static void playerFxSendsToTheOwnerAndKeepsTheGuards(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            int before = PlayerFx.sentBy(p).size();
            Fx2.Spec sent = PlayerFx.send(p, Fx2.pool(p.position(), 3, 20).material(Fx2.Material.LIGHT));
            h.assertTrue(sent != null && sent.seed() != 0, "sent, with a seed");
            List<PlayerFx.Sent> mine = PlayerFx.sentBy(p);
            CoreTests.eq(h, before + 1, mine.size(), "one effect more under the player");
            PlayerFx.Sent last = mine.get(mine.size() - 1);
            h.assertTrue(last.to().contains(p.getUUID()), "the player gets its own effect");
            CoreTests.eq(h, sent, last.spec(), "as it was sent");
            Vec3 at = p.position();
            h.assertTrue(refused(p, Fx2.wave(at, at.add(0, 4, 0), 1, 1, 20)), "a wave with no horizontal direction");
            h.assertTrue(refused(p, Fx2.bolt(at, at, 8)), "a bolt of no length");
            Vec3 out = new Vec3(h.getLevel().getWorldBorder().getMaxX() + 10, at.y, at.z);
            h.assertTrue(refused(p, Fx2.pool(out, 3, 20)), "an effect outside the world border");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** Decision C.5: every CelestialBoss is a boss for the limits, minor or not; minions and zombies are not; who is a monster. */
    @GameTest(template = CoreTests.FLOOR, batch = FX)
    public static void abilityTargetsTellBossesAndMonsters(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        SentinelConstruct boss = Empire.SENTINEL.get().create(h.getLevel());
        SentinelConstruct guard = Empire.SENTINEL.get().create(h.getLevel());
        ShieldDrone drone = Empire.SHIELD_DRONE.get().create(h.getLevel());
        Zombie zombie = h.spawn(EntityType.ZOMBIE, new BlockPos(8, 2, 8));
        Villager villager = h.spawn(EntityType.VILLAGER, new BlockPos(10, 2, 8));
        try {
            guard.setMinorBoss(true);
            h.assertTrue(AbilityTargets.boss(boss) && AbilityTargets.boss(guard), "a boss and a minor boss are bosses");
            h.assertFalse(AbilityTargets.boss(drone) || AbilityTargets.boss(zombie) || AbilityTargets.boss(p), "a minion, a zombie, a player are not");
            h.assertTrue(AbilityTargets.monster(p, zombie) && AbilityTargets.monster(p, drone), "a zombie and a minion are monsters");
            h.assertFalse(AbilityTargets.monster(p, villager) || AbilityTargets.monster(p, p), "a villager and the player are not");
            h.assertTrue(AbilityTargets.monstersNear(p, h.absoluteVec(new Vec3(8.5, 2, 8.5)), 2).contains(zombie), "the zombie is near its own spot");
            h.assertFalse(AbilityTargets.monstersNear(p, h.absoluteVec(new Vec3(8.5, 2, 8.5)), 2).contains(villager), "the villager never");
        } finally {
            boss.discard();
            guard.discard();
            drone.discard();
            zombie.discard();
            villager.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }
}
```

(`CelestialBoss.setMinorBoss(boolean)` and its getter `minorBoss()` exist: `CelestialBoss.java:1144` and `:1157`.)

Run: `./gradlew runGameTestServer -PtestOnly='^c1_fx:'`
Expected: compile errors: `PlayerFx`, `AbilityTargets` do not exist.

- [ ] **Step 2: `PlayerAlly`**

Create `src/main/java/com/celestialascent/armor/PlayerAlly.java`:

```java
package com.celestialascent.armor;

import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * An entity fighting for a player (a set ability's ally: the Imperial set's allied sentinels, its Ender image). Players'
 * abilities never hit it, bosses never target it (boss.CelestialBoss), and it never counts as a player.
 */
public interface PlayerAlly {
    /** The player it fights for, or null. */
    @Nullable UUID allyOwner();
}
```

- [ ] **Step 3: `AbilityTargets`**

Create `src/main/java/com/celestialascent/armor/AbilityTargets.java`:

```java
package com.celestialascent.armor;

import com.celestialascent.boss.CelestialBoss;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Who a set ability may touch (C1 decision C.5). A boss is never pulled (Void Rift), blinded (Supernova), pushed (a titan's
 * tide) or fooled by a decoy (Afterimage); every ability's damage reaches it through its own hurt, under its 8 % cap. A
 * player's ally ({@link PlayerAlly}) is never hit.
 */
public final class AbilityTargets {
    private AbilityTargets() {}

    /** Whether {@code e} is a boss for the abilities' limits: every CelestialBoss, minor bosses and guards too; minions are not. */
    public static boolean boss(@Nullable Entity e) {
        return e instanceof CelestialBoss;
    }

    /** Whether {@code e} fights for a player (a PlayerAlly). */
    public static boolean ally(@Nullable Entity e) {
        return e instanceof PlayerAlly;
    }

    /** Whether one of {@code p}'s abilities may hit {@code e}: a living Enemy (bosses and minions too), not {@code p}, no ally. */
    public static boolean monster(ServerPlayer p, @Nullable Entity e) {
        return e != p && e instanceof LivingEntity le && le.isAlive() && !le.isSpectator() && e instanceof Enemy && !ally(e);
    }

    /** The monsters ({@link #monster}) whose body is within {@code r} blocks of {@code centre}. */
    public static List<LivingEntity> monstersNear(ServerPlayer p, Vec3 centre, double r) {
        AABB box = new AABB(centre, centre).inflate(r + 2);
        return p.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> monster(p, e) && e.getBoundingBox().distanceToSqr(centre) <= r * r);
    }
}
```

`AABB.distanceToSqr(Vec3)` is 0 inside the box, so a big monster is hit when its body reaches the circle, not only its feet.

- [ ] **Step 4: `PlayerFx`**

Create `src/main/java/com/celestialascent/armor/PlayerFx.java`:

```java
package com.celestialascent.armor;

import com.celestialascent.boss.BossFx;
import com.celestialascent.boss.BossFxPayload;
import com.celestialascent.core.Fx2;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A player ability's real effects (Fx 2.0) on the server: a spec checked as a boss's is ({@link BossFx#prepare}: a problem
 * or a spot outside the world border throws in development, is fixed or dropped in production), seeded, and sent with
 * {@link BossFxPayload#start} under the owner's entity id (the player, or an entity of its ability: a decoy, an ally) to
 * every player tracking the owner and to the owner if it is a player, each only if its connection has the channel. No
 * payload of its own. The effects are short (at most a few seconds): a player who starts tracking the owner later is not
 * sent the running ones. Development runs keep the last ones sent for the tests ({@link #sent}).
 */
public final class PlayerFx {
    private PlayerFx() {}

    /** One effect a player ability sent (or would have sent: mock players have no channel), and to whom. */
    public record Sent(int owner, int id, Fx2.Spec spec, List<UUID> to) {}

    private static final int LOG_SIZE = 256;
    private static final ArrayDeque<Sent> LOG = FMLEnvironment.production ? null : new ArrayDeque<>();
    /** Effect ids: one counter for every owner, so no two of an owner's effects share one (the client keys by both). */
    private static int nextId = 1;

    /** Starts {@code spec} under {@code owner}; returns the spec as sent, or null when it is not sent. */
    public static @Nullable Fx2.Spec send(Entity owner, Fx2.Spec spec) {
        if (!(owner.level() instanceof ServerLevel sl) || owner.isRemoved() || spec == null) return null;
        spec = BossFx.prepare(spec, sl.getWorldBorder(), FMLEnvironment.production);
        if (spec == null) return null;
        if (spec.seed() == 0) spec = spec.seed(owner.getRandom().nextLong() | 1L);
        int id = nextId++;
        if (nextId == Integer.MAX_VALUE) nextId = 1;
        BossFxPayload msg = BossFxPayload.start(owner.getId(), id, spec, 0);
        List<ServerPlayer> to = new ArrayList<>(sl.getChunkSource().chunkMap.getPlayersWatching(owner));
        if (owner instanceof ServerPlayer self && !to.contains(self)) to.add(self);
        List<UUID> names = new ArrayList<>(to.size());
        for (ServerPlayer p : to) {
            names.add(p.getUUID());
            if (p.connection != null && p.connection.hasChannel(BossFxPayload.TYPE)) PacketDistributor.sendToPlayer(p, msg);
        }
        if (LOG != null) {
            if (LOG.size() >= LOG_SIZE) LOG.removeFirst();
            LOG.addLast(new Sent(owner.getId(), id, spec, List.copyOf(names)));
        }
        return spec;
    }

    /** Development runs: the last effects sent, oldest first; empty in production. */
    public static List<Sent> sent() {
        return LOG == null ? List.of() : List.copyOf(LOG);
    }

    /** Development runs: the last effects sent under {@code owner}, oldest first. */
    public static List<Sent> sentBy(Entity owner) {
        return sent().stream().filter(s -> s.owner() == owner.getId()).toList();
    }
}
```

- [ ] **Step 5: Run the tests**

Run: `./gradlew runGameTestServer -PtestOnly='^c1_fx:'`
Expected: `All 2 required tests passed :)`.

- [ ] **Step 6: Mutation checks**

1. In `PlayerFx.send`, skip `BossFx.prepare`. Run `^c1_fx:playerfx`. Expected: FAIL, `a wave with no horizontal direction`. Restore.
2. In `AbilityTargets.boss`, write `e instanceof CelestialBoss b && !b.minorBoss()`. Run `^c1_fx:abilitytargets`. Expected: FAIL, `a boss and a minor boss are bosses`. Restore.

- [ ] **Step 7: The full suite**

Run: `./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t06/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t06/suite.log`
Expected: `All 1936 required tests passed :)`.

- [ ] **Step 8: The tree; Encodings check** (header), with `t06`.

Run: `git status --short`
Expected: exactly `?? src/main/java/com/celestialascent/armor/AbilityTargets.java`, `?? src/main/java/com/celestialascent/armor/PlayerAlly.java`, `?? src/main/java/com/celestialascent/armor/PlayerFx.java`, `?? src/main/java/com/celestialascent/test/PlayerFxTests.java`.

- [ ] **Step 9: Commit**

Message file `S\t06\msg.txt`:

```
C1 Task 6: PlayerFx, AbilityTargets, PlayerAlly

PlayerFx sends a player ability's Fx 2.0 effects under any owner entity
through BossFxPayload, checked by BossFx.prepare (the development
guards), to the owner's trackers and the owner, with a development log
for the tests. AbilityTargets says what a boss is for the abilities'
limits (every CelestialBoss), what a player's ally is (PlayerAlly) and
which monsters an ability hits.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/armor/AbilityTargets.java src/main/java/com/celestialascent/armor/PlayerAlly.java src/main/java/com/celestialascent/armor/PlayerFx.java src/main/java/com/celestialascent/test/PlayerFxTests.java && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t06/msg.txt`

---

## Phase D: the new set abilities

The five tasks of this phase share their rules (decisions C.4, C.5, amendment 2, adaptations A11, A12, A25, A26):
- each ability is gated by the **actual** worn set (`ArmorSets.fullSet(p) == <its set>`) and the set stage (`ArmorStages.setStage(p) >= 4` or `>= 5`), so it never reaches an Ascendant wearer through `AscendantAbilities`' embedded instances;
- its damage is the player's magic (`p.damageSources().indirectMagic(p, p)`), dealt once per target and hit (two hurts in a tick would meet the target's invulnerable ticks), through the target's own `hurt` (a boss's 8 % cap applies);
- its targets come from `AbilityTargets` (no allies; bosses never pulled, blinded, pushed or fooled);
- its look goes through `PlayerFx` (a test reads `PlayerFx.sentBy(...)`), never particles alone;
- its listeners are static `@SubscribeEvent` methods of the set's ability class, which becomes an `@EventBusSubscriber(modid = CelestialAscent.MODID)` (no instance listener: the embedded instances stay plain objects).

### Task 7: Titan IV and V: Titan Stride and Primal Force

**Spec:** §2.2 (Titan Stride at set stage IV: while sprinting, each jump's landing sends a small shockwave of the worn elements, 2 damage and each element's effect, 3 blocks, at most once a second; Primal Force (G) at V: a strike of all worn elements around you, ice ring, wave, lightning, lava burst, 8 damage, 6 blocks, cooldown 45 s). **Decisions:** C.10 (Primal Force on G), amendment 2. **Adaptations:** A11 (each element's touch: frost Slowness II, 3 s (Stride) or 4 s (Primal Force); tide a push of 0.6 or 1.2, never a boss; storm +1 or +3 damage as lightning, with a bolt; magma 3 or 5 s of fire), A26.

The landing is NeoForge's `LivingFallEvent` (fired by `causeFallDamage`, which a real server runs from the move packet on every landing with a fall distance, a jump's too); the test calls `causeFallDamage` itself, the same path. A player who may fly gets no `LivingFallEvent` (`Player.causeFallDamage` sends `EventHooks.onPlayerFall` instead), and the Ascendant set gives creative flight (`NeoForgeMod.CREATIVE_FLIGHT`, `Abyss.java:180`): so the test asks the stride's gate for an Ascendant wearer directly, with a constructed `LivingFallEvent`. The worn elements are the pieces' own (`TitanArmorItem.element`); a full Titan set wears at least one.

A strike's hurt (`indirectMagic`, not `#minecraft:no_knockback`) knocks a zombie back by 0.4 already, so the tide checks look for more than that: the tide's push of 0.6 (1.2) comes on top.

**Files:**
- Modify: `src/main/java/com/celestialascent/titans/TitanAbilities.java` (CRLF: `@EventBusSubscriber`, the stride listener, `onKey`, `strike`, `strikeFx`)
- Test: `src/main/java/com/celestialascent/test/TitanStageTests.java` (new, LF, batch `c1_titan`, 3 tests)

- [ ] **Step 1: The failing tests**

Create `src/main/java/com/celestialascent/test/TitanStageTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.core.Fx2;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.Stages;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.TitanAbilities;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** The Titan set's stage IV and V abilities (spec §2.2): Titan Stride and Primal Force, and their limits. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TitanStageTests {
    private TitanStageTests() {}

    static final String TITAN = "c1_titan";

    /** A full Titan set at a stage, its pieces infused helmet first with {@code elements}. */
    static void wearTitan(ServerPlayer p, int stage, Element... elements) {
        List<ItemStack> set = List.of(new ItemStack(Titans.HELMET.get()), new ItemStack(Titans.CHESTPLATE.get()),
                new ItemStack(Titans.LEGGINGS.get()), new ItemStack(Titans.BOOTS.get()));
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) {
            ItemStack s = set.get(i);
            s.set(Titans.ELEMENT.get(), elements[i % elements.length]);
            s.set(Stages.STAGE.get(), stage);
            p.setItemSlot(slots[i], s);
        }
    }

    /** A full Ascendant set at a stage. */
    static void wearAscendant(ServerPlayer p, int stage) {
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
            ItemStack s = BenchGear.enchanted(p.serverLevel(), "celestialascent:ascendant_" + piece, null, 0);
            s.set(Stages.STAGE.get(), stage);
            p.setItemSlot(p.getEquipmentSlotForItem(s), s);
        }
    }

    static Zombie zombie(GameTestHelper h, double x, double z) {
        Zombie z1 = h.spawn(EntityType.ZOMBIE, new BlockPos((int) x, 2, (int) z));
        z1.setNoAi(true);
        return z1;
    }

    /** A sprint-jump's landing: the fall the server runs from the move packet (LivingFallEvent). */
    static void land(ServerPlayer p) {
        p.causeFallDamage(1.25f, 1f, p.damageSources().fall());
    }

    /**
     * Titan Stride (set stage IV): a sprinting landing hits every monster within 3 blocks for 2 with each worn element's touch
     * (frost slows, tide pushes, magma burns); at most once a second; never without a sprint, below stage IV, or for an
     * Ascendant wearer (amendment 2).
     */
    @GameTest(template = CoreTests.FLOOR, batch = TITAN)
    public static void titanStrideLandsWithTheWornElements(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer ascendant = Bosses2Tests.survivalPlayer(h, new Vec3(5.5, 2, 4.5));
        Zombie near = zombie(h, 6, 4), far = zombie(h, 12, 4);
        try {
            wearTitan(p, 3, Element.FROST, Element.MAGMA, Element.FROST, Element.TIDE);
            p.setSprinting(true);
            land(p);
            CoreTests.eq(h, 20f, near.getHealth(), "set stage III: no stride");
            wearTitan(p, 4, Element.FROST, Element.MAGMA, Element.FROST, Element.TIDE);
            p.setSprinting(false);
            land(p);
            CoreTests.eq(h, 20f, near.getHealth(), "no sprint: no stride");
            p.setSprinting(true);
            int fx = PlayerFx.sentBy(p).size();
            land(p);
            GearScoreTests.near(h, 18, near.getHealth(), 1e-4, "the stride: 2 (magic, through armour)");
            h.assertTrue(near.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && near.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getAmplifier() == 1, "frost: Slowness II");
            h.assertTrue(near.isOnFire(), "magma: on fire");
            h.assertTrue(near.getDeltaMovement().horizontalDistance() > 0.45, "tide: pushed away, past the hit's own knockback (0.4): " + near.getDeltaMovement());
            CoreTests.eq(h, 20f, far.getHealth(), "a monster 8 blocks off is untouched");
            h.assertTrue(PlayerFx.sentBy(p).size() >= fx + 3, "a shockwave ring per worn element (frost, magma, tide)");
            near.invulnerableTime = 0;
            land(p);
            GearScoreTests.near(h, 18, near.getHealth(), 1e-4, "at most once a second");
            // Another player (its own gap), in the Ascendant set at stage V: the Titan's abilities are not the Ascendant's.
            wearAscendant(ascendant, 5);
            ArmorSets.syncBonuses(ascendant);
            ascendant.setSprinting(true);
            near.invulnerableTime = 0;
            // An Ascendant wearer flies (the set's creative flight): vanilla sends a flier's landing no LivingFallEvent, so the gate is asked directly.
            TitanAbilities.onLand(new LivingFallEvent(ascendant, 1.25f, 1f));
            GearScoreTests.near(h, 18, near.getHealth(), 1e-4, "an Ascendant wearer has no stride");
        } finally {
            CoreTests.removePlayers(h, p, ascendant);
        }
        h.succeed();
    }

    /**
     * Primal Force (G at set stage V): every monster within 6 blocks takes 8, plus 3 as lightning for a storm piece, and each
     * worn element's touch; its look is the ice ring, the wave, the bolts and the lava burst; 45 s of cooldown; nothing at IV.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TITAN)
    public static void primalForceStrikesEveryWornElement(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Zombie near = zombie(h, 9, 4), far = zombie(h, 13, 4);
        try {
            wearTitan(p, 4, Element.FROST, Element.TIDE, Element.STORM, Element.MAGMA);
            ArmorSets.onKey(p, 1);
            CoreTests.eq(h, 20f, near.getHealth(), "set stage IV: G does nothing");
            wearTitan(p, 5, Element.FROST, Element.TIDE, Element.STORM, Element.MAGMA);
            int fx = PlayerFx.sentBy(p).size();
            ArmorSets.onKey(p, 1);
            GearScoreTests.near(h, 9, near.getHealth(), 1e-4, "8, and 3 as lightning (storm)");
            h.assertTrue(near.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && near.isOnFire(), "frost slows, magma burns");
            h.assertTrue(near.getDeltaMovement().horizontalDistance() > 0.45, "tide: pushed away, past the hit's own knockback (0.4): " + near.getDeltaMovement());
            CoreTests.eq(h, 20f, far.getHealth(), "a monster 9 blocks off is untouched");
            List<PlayerFx.Sent> sent = PlayerFx.sentBy(p).subList(fx, PlayerFx.sentBy(p).size());
            Set<Fx2.Material> mats = sent.stream().map(s -> s.spec().material()).collect(Collectors.toSet());
            h.assertTrue(mats.containsAll(Set.of(Fx2.Material.ICE, Fx2.Material.WATER, Fx2.Material.LAVA)), "ice, water, lava: " + mats);
            h.assertTrue(sent.stream().anyMatch(s -> s.spec().kind() == Fx2.Kind.BOLT), "and lightning");
            int after = PlayerFx.sentBy(p).size();
            near.invulnerableTime = 0;
            ArmorSets.onKey(p, 1);
            GearScoreTests.near(h, 9, near.getHealth(), 1e-4, "cooldown: no second strike");
            CoreTests.eq(h, after, PlayerFx.sentBy(p).size(), "and no second look");
            CoreTests.eq(h, 900, TitanAbilities.PRIMAL_COOLDOWN, "45 s");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** The limits (decision C.5): Primal Force hits a boss through its own hurt (under its 8 % cap) and never pushes it. */
    @GameTest(template = CoreTests.FLOOR, batch = TITAN)
    public static void primalForceSparesABossItsLimits(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(9, 2, 4));
        try {
            boss.setNoAi(true);
            boss.skipIntro();
            wearTitan(p, 5, Element.TIDE);
            float before = boss.getHealth();
            ArmorSets.onKey(p, 1);
            float lost = before - boss.getHealth();
            h.assertTrue(lost > 0 && lost <= boss.getMaxHealth() * 0.08f + 1e-3, "the boss took the strike through its hurt, under its cap: " + lost);
            h.assertTrue(boss.getDeltaMovement().horizontalDistance() < 1e-6, "the tide never pushes a boss: " + boss.getDeltaMovement());
        } finally {
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }
}
```

Run: `./gradlew runGameTestServer -PtestOnly='^c1_titan:'`
Expected: compile error: `TitanAbilities.PRIMAL_COOLDOWN` does not exist.

- [ ] **Step 2: Titan Stride and Primal Force**

In `src/main/java/com/celestialascent/titans/TitanAbilities.java` (Edit tool, CRLF):

1. Add the imports `com.celestialascent.armor.AbilityTargets`, `com.celestialascent.armor.ArmorStages`, `com.celestialascent.armor.PlayerFx`, `com.celestialascent.armor.SetId`, `com.celestialascent.boss.SafePush`, `com.celestialascent.core.Fx2`, `net.minecraft.sounds.SoundEvents`, `net.minecraft.sounds.SoundSource`, `net.minecraft.world.phys.Vec3`, `net.neoforged.bus.api.SubscribeEvent`, `net.neoforged.fml.common.EventBusSubscriber`, `net.neoforged.neoforge.event.entity.living.LivingFallEvent`, `java.util.EnumSet`, `java.util.HashMap`, `java.util.List`, `java.util.Set`, `java.util.UUID`.
2. Annotate the class `@EventBusSubscriber(modid = CelestialAscent.MODID)` and add to its javadoc: ` At set stage IV a sprinting jump's landing strikes with the worn elements (Titan Stride); at V the G key strikes with all of them at once (Primal Force).`
3. After the `SWIM` constant add:

```java
    /** Titan Stride (set stage IV): its reach, damage and the least gap between two strides (ticks). */
    public static final double STRIDE_RADIUS = 3;
    public static final float STRIDE_DAMAGE = 2;
    public static final int STRIDE_GAP = 20;
    /** Primal Force (set stage V, G): its reach, damage and cooldown (ticks). */
    public static final double PRIMAL_RADIUS = 6;
    public static final float PRIMAL_DAMAGE = 8;
    public static final int PRIMAL_COOLDOWN = 900;
    private static final Map<UUID, Long> LAST_STRIDE = new HashMap<>(), LAST_PRIMAL = new HashMap<>();
```

4. Add before `onUnequip`:

```java
    /** Primal Force: G at set stage V of a worn Titan set (never an Ascendant wearer's: the gate is the worn set). */
    @Override
    public void onKey(ServerPlayer p, int key) {
        if (key != 1 || ArmorSets.fullSet(p) != SetId.TITAN || ArmorStages.setStage(p) < 5) return;
        long now = p.level().getGameTime();
        if (now - LAST_PRIMAL.getOrDefault(p.getUUID(), -100_000L) < PRIMAL_COOLDOWN) return;
        LAST_PRIMAL.put(p.getUUID(), now);
        strike(p, worn(p), PRIMAL_RADIUS, PRIMAL_DAMAGE, true);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 1.2f, 0.8f);
    }

    /**
     * Titan Stride: a sprinting jump's landing (the fall a real server runs from the move packet) at set stage IV of a worn
     * Titan set, at most once every {@link #STRIDE_GAP} ticks.
     */
    @SubscribeEvent
    public static void onLand(LivingFallEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !p.isSprinting() || e.getDistance() < 0.5f) return;
        if (ArmorSets.fullSet(p) != SetId.TITAN || ArmorStages.setStage(p) < 4) return;
        long now = p.level().getGameTime();
        if (now - LAST_STRIDE.getOrDefault(p.getUUID(), -1000L) < STRIDE_GAP) return;
        LAST_STRIDE.put(p.getUUID(), now);
        strike(p, worn(p), STRIDE_RADIUS, STRIDE_DAMAGE, false);
    }

    /** The elements of the worn titan pieces. */
    static Set<Element> worn(ServerPlayer p) {
        Set<Element> out = EnumSet.noneOf(Element.class);
        for (ItemStack s : ArmorSets.pieces(p)) {
            Element el = TitanArmorItem.element(s);
            if (el != null) out.add(el);
        }
        return out;
    }

    /**
     * Strikes every monster within {@code radius} of the player once: {@code damage} as the player's magic (a storm piece adds
     * 1, at Primal Force 3, as lightning), frost Slowness II (3 s, 4 s), tide a push away (0.6, 1.2; never a boss), magma
     * fire (3 s, 5 s). Bosses take it through their own hurt (under their 8 % cap). Returns those struck.
     */
    static List<LivingEntity> strike(ServerPlayer p, Set<Element> elements, double radius, float damage, boolean primal) {
        Vec3 c = p.position();
        List<LivingEntity> hit = AbilityTargets.monstersNear(p, c, radius);
        float total = damage + (elements.contains(Element.STORM) ? (primal ? 3 : 1) : 0);
        for (LivingEntity e : hit) {
            e.hurt(p.damageSources().indirectMagic(p, p), total);
            if (elements.contains(Element.FROST)) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, primal ? 80 : 60, 1), p);
            if (elements.contains(Element.MAGMA) && !e.fireImmune()) e.igniteForSeconds(primal ? 5 : 3);
            if (elements.contains(Element.TIDE) && !AbilityTargets.boss(e)) {
                Vec3 away = new Vec3(e.getX() - c.x, 0, e.getZ() - c.z);
                away = away.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : away.normalize();
                double s = primal ? 1.2 : 0.6;
                Vec3 v = SafePush.of(e, new Vec3(away.x * s, 0.3, away.z * s));
                e.push(v.x, v.y, v.z);
                e.hurtMarked = true;
            }
        }
        strikeFx(p, elements, radius, primal, hit);
        return hit;
    }

    /** The strike's look: per element a ring on the ground (ice, water, lava; light for storm) and, at Primal Force, debris and bolts. */
    private static void strikeFx(ServerPlayer p, Set<Element> elements, double radius, boolean primal, List<LivingEntity> hit) {
        Vec3 g = p.position();
        int ticks = primal ? 16 : 10;
        for (Element el : elements) {
            Fx2.Material m = switch (el) {
                case FROST -> Fx2.Material.ICE;
                case TIDE -> Fx2.Material.WATER;
                case STORM -> Fx2.Material.LIGHT;
                case MAGMA -> Fx2.Material.LAVA;
            };
            PlayerFx.send(p, Fx2.pool(g, radius, ticks).inner(Math.max(0.5, radius - 1.4)).height(el == Element.TIDE ? 0.45 : 0.12)
                    .material(m).color(el.color).with(Fx2.SPREAD));
            if (!primal) continue;
            switch (el) {
                case FROST -> PlayerFx.send(p, Fx2.debris(g.add(0, 0.6, 0), g, radius * 0.8, Fx2.Piece.ICE_SHARD, ticks + 4).count(18).height(2.2));
                case MAGMA -> PlayerFx.send(p, Fx2.debris(g.add(0, 0.6, 0), g, radius * 0.8, Fx2.Piece.LAVA_BOMB, ticks + 4).count(10).height(2.5));
                case STORM -> {
                    // a bolt onto each monster struck (at most six), or onto the ring when there is none
                    List<Vec3> spots = hit.isEmpty() ? List.of(g.add(radius * 0.7, 0, 0), g.add(-radius * 0.7, 0, 0))
                            : hit.stream().limit(6).map(LivingEntity::position).toList();
                    for (Vec3 at : spots) PlayerFx.send(p, Fx2.bolt(at.add(0, 26, 0), at, 8).color(0x9FC4FF));
                }
                default -> { }
            }
        }
    }
```

Check the builders against `src/main/java/com/celestialascent/core/Fx2.java` (`pool` :584, `debris` :663, `bolt` :594, `Spec.with` :365, `Spec.count` :360, `Spec.inner`, `Spec.height`, `Material`, `Piece`); the titans' own uses are templates (`FrostTitan.frostBurst` :471, `TideTitan.stageBurst` :1795, `StormTitan.bolt` :504).

- [ ] **Step 3: Run the tests**

Run: `./gradlew runGameTestServer -PtestOnly='^c1_titan:|^c1_two_piece:|:titanelementlevels$'`
Expected: `All 10 required tests passed :)` (3 new, Task 5's six, `titanElementLevels`).

- [ ] **Step 4: Mutation checks**

1. In `onLand`, drop `!p.isSprinting() ||`. Run `^c1_titan:titanstride`. Expected: FAIL, `no sprint: no stride: expected 20.0 but was 18.0`. Restore.
2. In `onLand` and `onKey`, gate by `ArmorStages.setStage(p)` only (drop the `fullSet` check). Run `^c1_titan:titanstride`. Expected: FAIL, `an Ascendant wearer has no stride`. Restore.
3. In `strike`, push bosses too (drop `&& !AbilityTargets.boss(e)`). Run `^c1_titan:primalforcespares`. Expected: FAIL, `the tide never pushes a boss`. Restore.
4. In `strike`, hurt twice (`damage`, then the storm's 3 as `p.damageSources().lightningBolt()`). Run `^c1_titan:primalforcestrikes`. Expected: FAIL, `8, and 3 as lightning (storm): expected 9.0 but was 12.0` (the second hurt meets the zombie's invulnerable ticks). Restore.
5. In `strike`, drop the tide block (the `if (elements.contains(Element.TIDE) ...)` push). Run `^c1_titan:titanstride`. Expected: FAIL, `tide: pushed away, past the hit's own knockback (0.4)` (only the hit's 0.4 is left). Restore.

- [ ] **Step 5: The full suite**

Run: `./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t07/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t07/suite.log`
Expected: `All 1939 required tests passed :)`.

- [ ] **Step 6: The tree; Encodings check** (header), with `t07`.

Run: `git status --short`
Expected: exactly ` M src/main/java/com/celestialascent/titans/TitanAbilities.java` and `?? src/main/java/com/celestialascent/test/TitanStageTests.java`.

- [ ] **Step 7: Commit**

Message file `S\t07\msg.txt`:

```
C1 Task 7: Titan Stride and Primal Force

Set stage IV: a sprinting jump's landing (LivingFallEvent) strikes the
monsters within 3 blocks for 2 with each worn element's touch (frost
slows, tide pushes but never a boss, storm adds lightning, magma
burns), once a second. Set stage V: G strikes within 6 for 8 with all
worn elements, its ice ring, wave, bolts and lava burst through
PlayerFx, every 45 s. Both only for a worn Titan set; bosses take the
damage through their own hurt.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/titans/TitanAbilities.java src/main/java/com/celestialascent/test/TitanStageTests.java && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t07/msg.txt`

---

### Task 8: Imperial IV and V: Afterimage and Imperial Command, and bosses never target a player's ally

**Spec:** §2.2 (Afterimage at set stage IV: a blink leaves an Ender image for 3 s that monsters target instead of you; Imperial Command (G) at V: 2 allied sentinel constructs fight at your side for 20 s, cooldown 90 s), §2.2's limits (bosses are not fooled by the image; the constructs don't count as players for group health and hit bosses with their own small damage). **Decisions:** C.6 (`AlliedSentinel`: the Sentinel Construct's model and animations through a new `GeoEntityRenderer`, about 1.2 blocks, a translucent tint; not `Enemy`; follows its owner and attacks what attacks the owner or monsters targeting the owner; never targets players, no loot or XP, not saved, removed on unload and on its owner's logout, lives 20 s; a `canAttack`/`setTarget` guard in `CelestialBoss` that refuses it, tested for every boss; boss zone attacks may still hit it; the owner's own abilities never hit it), C.7 (Afterimage: a decoy `LivingEntity`, not saved, 3 s; nearby non-boss `Mob`s that target the owner retarget it; bosses keep their target), C.10 (Imperial Command on G). **Adaptations:** A13 (the image's look is a violet nebula pillar through `PlayerFx`, its renderer draws nothing; it takes no damage and cannot be picked, so neither a monster's blow nor a player's Ender Strike ends it early), A14 (the sentinel: 30 health, 4 attack damage, 4 armour, speed 0.3; any player's damage is refused, so no player ability, sweep or arrow of anyone's hurts it). A boss's minions are monsters, no bosses (decision C.5, the coordinator's answer Q2): `BossMinion` takes a player's decoy (`AbilityTargets.decoy`: the Afterimage) as a target besides players, in `setTarget` and in `canAttack` (vanilla's target goals drop a target `canAttack` refuses), so the image lures them; their boss keeps its own target; a sentinel is no decoy, so no minion targets it.

The retargeting runs in the image's own tick: each tick, every non-boss `Mob` within 16 blocks whose target is the owner is set onto the image (a mob that picks the owner again within the 3 s is set back the next tick). Vanilla's target goals keep a living target that `canAttack` accepts; the image is alive, visible and never invulnerable (`canBeSeenAsEnemy`), only its `hurt` refuses everything.

The guard in `CelestialBoss` (shared, two small overrides): a boss never takes a player's ally as its target, whatever picks it (its hurt-by goal when a sentinel strikes it, its AI). Its zone attacks still hit allies (`isEnemy` is unchanged), as decision C.6 allows.

The friendly-fire filters (decision C.6): the Imperial shockwave and the Void dash hit `Enemy`s, and the weapon arc `Enemy`s not allied: the sentinel is no `Enemy` and the image no monster, so they are unchanged. The Stellar weapons' starfall and the Ender Strike's look target hit any living non-player: both gain `!AbilityTargets.ally(e)`.

**Files:**
- Create: `src/main/java/com/celestialascent/empire/Afterimage.java` (LF)
- Create: `src/main/java/com/celestialascent/empire/AlliedSentinel.java` (LF)
- Create: `src/main/java/com/celestialascent/client/AlliedSentinelRenderer.java` (LF)
- Modify: `src/main/java/com/celestialascent/empire/ImperialAbilities.java` (CRLF: `@EventBusSubscriber`, the image on a stage IV blink, `onKey`'s G at V, the logout listener)
- Modify: `src/main/java/com/celestialascent/empire/Empire.java` (CRLF: two entity types after line 113, their attributes in `attributes` at line 121; shared)
- Modify: `src/main/java/com/celestialascent/client/ContentClient.java` (CRLF: two renderers after line 41; shared)
- Modify: `src/main/java/com/celestialascent/boss/CelestialBoss.java` (CRLF: `canAttack`, `setTarget` after `registerGoals` at line 1068; shared)
- Modify: `src/main/java/com/celestialascent/boss/BossMinion.java` (LF: `canAttack`, `setTarget` take a player's decoy; shared)
- Modify: `src/main/java/com/celestialascent/armor/PlayerAlly.java`, `src/main/java/com/celestialascent/armor/AbilityTargets.java` (LF: `decoy`)
- Modify: `src/main/java/com/celestialascent/weapons/WeaponAbilities.java` (CRLF: the starfall filter at line 226, `lookTarget`'s at 273, `strikeable` at 409)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java`, `LangGenDe.java` (CRLF: two entity names in `sentinelConstruct()` after the Shield Drone's, line 518 / its German line 537 at `fb8621d0`, lower by then: find them by their text)
- Test: `src/main/java/com/celestialascent/test/ImperialStageTests.java` (new, LF, batch `c1_imperial`, 7 tests)

- [ ] **Step 1: The failing tests**

Create `src/main/java/com/celestialascent/test/ImperialStageTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.empire.Afterimage;
import com.celestialascent.empire.AlliedSentinel;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.ImperialAbilities;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.empire.ShieldDrone;
import com.celestialascent.evolution.Stages;
import com.celestialascent.weapons.WeaponAbilities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** The Imperial set's stage IV and V abilities (spec §2.2): the Afterimage, Imperial Command, and their limits. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ImperialStageTests {
    private ImperialStageTests() {}

    static final String IMPERIAL = "c1_imperial";

    static void wearImperial(ServerPlayer p, int stage) {
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
            ItemStack s = BenchGear.enchanted(p.serverLevel(), "celestialascent:imperial_" + piece, null, 0);
            s.set(Stages.STAGE.get(), stage);
            p.setItemSlot(p.getEquipmentSlotForItem(s), s);
        }
    }

    static List<AlliedSentinel> sentinelsOf(GameTestHelper h, ServerPlayer p) {
        return h.getLevel().getEntitiesOfClass(AlliedSentinel.class, new AABB(p.blockPosition()).inflate(16), s -> p.getUUID().equals(s.allyOwner()));
    }

    static List<Afterimage> imagesOf(GameTestHelper h, ServerPlayer p) {
        return h.getLevel().getEntitiesOfClass(Afterimage.class, new AABB(p.blockPosition()).inflate(16), s -> p.getUUID().equals(s.allyOwner()));
    }

    /**
     * Afterimage (set stage IV): a blink leaves an image at its start; a monster that targets the player targets the image
     * from its next tick, for 3 s; the image is not saved and leaves its look through PlayerFx. The steps are registered
     * at setup, one flat schedule (LANE-GUIDE §8: never a callback registered inside a callback).
     */
    @GameTest(template = CoreTests.FLOOR, batch = IMPERIAL, timeoutTicks = 160)
    public static void afterimageLuresMonstersForThreeSeconds(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Zombie zombie = h.spawn(EntityType.ZOMBIE, new BlockPos(3, 2, 3));
        zombie.setNoAi(true);
        wearImperial(p, 3);
        p.setXRot(90); // looking at the floor: the blink lands about where it starts
        ArmorSets.onKey(p, 0);
        h.assertTrue(imagesOf(h, p).isEmpty(), "set stage III: no image");
        wearImperial(p, 4);
        zombie.setTarget(p);
        int fx = PlayerFx.sentBy(p).size(), blink = ImperialAbilities.cooldown(3) + 1; // the stage III blink's cooldown waited out
        Afterimage[] image = {null};
        h.runAfterDelay(blink, () -> {
            ArmorSets.onKey(p, 0);
            List<Afterimage> images = imagesOf(h, p);
            CoreTests.eq(h, 1, images.size(), "set stage IV: one image");
            h.assertFalse(Empire.AFTERIMAGE.get().canSerialize(), "never saved");
            h.assertTrue(PlayerFx.sentBy(p).size() > fx, "its look");
            image[0] = images.get(0);
        });
        h.runAfterDelay(blink + 2, () -> CoreTests.eq(h, image[0], zombie.getTarget(), "the zombie targets the image"));
        h.runAfterDelay(blink + 2 + Afterimage.LIFE, () -> {
            h.assertTrue(image[0].isRemoved(), "gone after 3 s");
            h.assertFalse(zombie.getTarget() instanceof Afterimage && zombie.getTarget().isAlive(), "the zombie lost it");
            CoreTests.removePlayers(h, p);
            zombie.discard();
            h.succeed();
        });
    }

    /**
     * The coordinator's answer Q2: a boss's minion is a monster, no boss (decision C.5): it takes the image as its target,
     * and its target goals keep it (canAttack); its boss keeps its own; an allied sentinel is no decoy, so no minion takes it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = IMPERIAL)
    public static void aBossMinionTakesTheAfterimage(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(3, 2, 12));
        boss.setNoAi(true);
        boss.skipIntro();
        ShieldDrone minion = Empire.SHIELD_DRONE.get().create(h.getLevel());
        minion.setBoss(boss);
        minion.moveTo(h.absoluteVec(new Vec3(4.5, 2, 4.5)));
        h.getLevel().addFreshEntity(minion);
        minion.setNoAi(true);
        wearImperial(p, 4);
        boss.setTarget(p);
        minion.setTarget(p);
        Afterimage image = Afterimage.leave(p);
        h.assertTrue(minion.canAttack(image), "its target goals keep the image (canAttack)");
        h.runAfterDelay(2, () -> {
            CoreTests.eq(h, image, minion.getTarget(), "the minion targets the image");
            CoreTests.eq(h, p, boss.getTarget(), "its boss keeps its target");
            minion.setTarget(null);
            minion.setTarget(Empire.ALLIED_SENTINEL.get().create(h.getLevel()));
            h.assertTrue(minion.getTarget() == null, "an allied sentinel is no decoy");
            minion.discard();
            image.discard();
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    /** The limits: a boss keeps its target; the image is no ally the owner can strike; an Ascendant wearer's blink leaves none. */
    @GameTest(template = CoreTests.FLOOR, batch = IMPERIAL)
    public static void afterimageNeverFoolsABoss(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer asc = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 2, 10.5));
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(3, 2, 12));
        boss.setNoAi(true);
        boss.skipIntro();
        wearImperial(p, 4);
        boss.setTarget(p);
        Afterimage image = Afterimage.leave(p);
        TitanStageTests.wearAscendant(asc, 5);
        asc.setXRot(90);
        ArmorSets.onKey(asc, 0);
        h.runAfterDelay(2, () -> {
            CoreTests.eq(h, p, boss.getTarget(), "the boss keeps its target");
            h.assertFalse(WeaponAbilities.strikeable(p, image), "the owner's Ender Strike never picks the image");
            h.assertFalse(image.hurt(p.damageSources().mobAttack(boss), 50), "nothing hurts the image");
            h.assertTrue(imagesOf(h, asc).isEmpty(), "an Ascendant wearer's blink leaves no image (amendment 2)");
            CoreTests.cleanUp(h, boss, p);
            CoreTests.removePlayers(h, asc);
            image.discard();
            h.succeed();
        });
    }

    /**
     * Imperial Command (G at set stage V): two allied sentinels beside the owner, its own, never saved; 90 s of cooldown;
     * each lives 20 s; one goes when its owner dies (its own tick sees it), one at once when its owner logs out (the
     * logout listener). A flat schedule, registered at setup.
     */
    @GameTest(template = CoreTests.FLOOR, batch = IMPERIAL)
    public static void imperialCommandCallsTwoSentinels(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Bosses2Tests.hurtable(p);
        wearImperial(p, 4);
        ArmorSets.onKey(p, 1);
        h.assertTrue(sentinelsOf(h, p).isEmpty(), "set stage IV: G calls none");
        wearImperial(p, 5);
        ArmorSets.onKey(p, 1);
        List<AlliedSentinel> two = sentinelsOf(h, p);
        CoreTests.eq(h, 2, two.size(), "two sentinels");
        ArmorSets.onKey(p, 1);
        CoreTests.eq(h, 2, sentinelsOf(h, p).size(), "cooldown: no more");
        CoreTests.eq(h, 1800, ImperialAbilities.COMMAND_COOLDOWN, "90 s");
        CoreTests.eq(h, 400, AlliedSentinel.LIFE, "20 s");
        h.assertFalse(Empire.ALLIED_SENTINEL.get().canSerialize(), "never saved");
        h.assertTrue(two.get(0).getBbHeight() < 1.3f, "about 1.2 blocks tall");
        two.get(0).setLifeLeft(1);
        h.runAfterDelay(3, () -> {
            h.assertTrue(two.get(0).isRemoved(), "its life over, it goes");
            h.assertFalse(two.get(1).isRemoved(), "the other one still fights");
            p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE); // dead, not logged out: the sentinel's own tick sees it
        });
        h.runAfterDelay(6, () -> {
            h.assertTrue(two.get(1).isRemoved(), "its owner dead, it goes");
            ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
            AlliedSentinel s = Empire.ALLIED_SENTINEL.get().create(h.getLevel());
            s.setUp(q);
            s.moveTo(q.getX(), q.getY(), q.getZ());
            h.getLevel().addFreshEntity(s);
            CoreTests.removePlayers(h, p, q);
            h.assertTrue(s.isRemoved(), "its owner logged out: gone at once (the logout listener)");
            h.succeed();
        });
    }

    /**
     * The sentinel fights for its owner: a monster that targets the owner is a threat, the last mob that hurt the owner
     * comes first, and its target goal takes that one; never a player; no XP; its blow on a boss goes through the boss's
     * hurt; it is no participant of a boss's fight (the boss's group health stays as it was).
     */
    @GameTest(template = CoreTests.FLOOR, batch = IMPERIAL, timeoutTicks = 100)
    public static void theSentinelsDefendTheirOwner(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Zombie zombie = h.spawn(EntityType.ZOMBIE, new BlockPos(4, 2, 8)), attacker = h.spawn(EntityType.ZOMBIE, new BlockPos(8, 2, 12));
        zombie.setNoAi(true);
        attacker.setNoAi(true);
        zombie.setTarget(p);
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(12, 2, 12));
        boss.setNoAi(true);
        boss.skipIntro();
        boss.rescaleNow();
        float groupHealth = boss.getMaxHealth();
        AlliedSentinel s = Empire.ALLIED_SENTINEL.get().create(h.getLevel());
        s.setUp(p);
        s.moveTo(p.getX() + 1, p.getY(), p.getZ());
        h.getLevel().addFreshEntity(s);
        s.setTarget(p);
        h.assertTrue(s.getTarget() == null && !s.canAttack(p), "never a player");
        h.assertFalse(s.shouldDropExperience(), "no XP");
        CoreTests.eq(h, zombie, s.threat(), "a monster that targets its owner is a threat");
        p.setLastHurtByMob(attacker);
        CoreTests.eq(h, attacker, s.threat(), "what last hurt its owner comes first");
        float before = boss.getHealth();
        s.doHurtTarget(boss);
        float lost = before - boss.getHealth();
        h.assertTrue(lost > 0 && lost <= boss.getMaxHealth() * 0.08f + 1e-3, "its blow on a boss, through the boss's hurt: " + lost);
        boss.rescaleNow();
        GearScoreTests.near(h, groupHealth, boss.getMaxHealth(), 1e-4, "no participant of the fight: the boss's group health as it was");
        h.succeedWhen(() -> {
            CoreTests.eq(h, attacker, s.getTarget(), "it takes on what attacked its owner");
            CoreTests.cleanUp(h, boss, p);
            zombie.discard();
            attacker.discard();
            s.discard();
        });
    }

    /** Decision C.6: every boss of the ladder refuses a player's ally as its target (sentinel and image alike). */
    @GameTest(template = CoreTests.FLOOR, batch = IMPERIAL)
    public static void bossesNeverTargetAnAlly(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        AlliedSentinel s = Empire.ALLIED_SENTINEL.get().create(h.getLevel());
        s.setUp(p);
        Afterimage image = Empire.AFTERIMAGE.get().create(h.getLevel());
        image.setUp(p);
        List<String> problems = new ArrayList<>();
        int checked = 0;
        for (String id : BossReference.BOSSES) {
            var type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id));
            if (!(type.create(h.getLevel()) instanceof CelestialBoss boss)) {
                problems.add(id + ": no boss");
                continue;
            }
            if (boss.canAttack(s) || boss.canAttack(image)) problems.add(id + " may attack an ally");
            boss.setTarget(s);
            boss.setTarget(image);
            if (boss.getTarget() != null) problems.add(id + " took an ally as its target");
            boss.discard();
            checked++;
        }
        CoreTests.eq(h, List.of(), problems, "bosses and allies");
        CoreTests.eq(h, 11, checked, "every boss of the ladder");
        CoreTests.removePlayers(h, p);
        s.discard();
        image.discard();
        h.succeed();
    }

    /** The owner's own abilities never hit its sentinel (decision C.6); a boss's blow may (its zone attacks hit allies). */
    @GameTest(template = CoreTests.FLOOR, batch = IMPERIAL, timeoutTicks = 60)
    public static void playersNeverHitTheSentinels(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        SentinelConstruct boss = Empire.SENTINEL.get().create(h.getLevel());
        AlliedSentinel s = Empire.ALLIED_SENTINEL.get().create(h.getLevel());
        s.setUp(p);
        s.moveTo(h.absoluteVec(new Vec3(4.5, 2, 4.5)));
        s.setNoAi(true); // it stays in the star's spot: its FollowOwner goal would walk it toward its owner
        h.getLevel().addFreshEntity(s);
        h.assertFalse(AbilityTargets.monster(p, s), "no monster to the abilities");
        h.assertFalse(WeaponAbilities.strikeable(p, s), "no Ender Strike target");
        h.assertFalse(s.hurt(p.damageSources().playerAttack(p), 5), "a player's blow is refused");
        WeaponAbilities.starfall(p, s.position(), 12);
        h.runAfterDelay(15, () -> {
            CoreTests.eq(h, s.getMaxHealth(), s.getHealth(), "a falling star spares it");
            h.assertTrue(s.hurt(p.damageSources().mobAttack(boss), 5), "a boss's blow lands");
            CoreTests.removePlayers(h, p);
            s.discard();
            boss.discard();
            h.succeed();
        });
    }
}
```

`afterimageLuresMonstersForThreeSeconds` waits out the stage III blink's cooldown (`ImperialAbilities.cooldown(3)`, 64 ticks) before the stage IV blink; its last check is at tick 127 (65 + 2 + 60), inside its 160-tick timeout. `imperialCommandCallsTwoSentinels` kills its owner with `genericKill`, which spawn protection does not refuse; it calls `Bosses2Tests.hurtable` all the same, as every test that hurts a player does (header).

Run: `./gradlew runGameTestServer -PtestOnly='^c1_imperial:'`
Expected: compile errors: `Afterimage`, `AlliedSentinel`, `Empire.AFTERIMAGE`, `Empire.ALLIED_SENTINEL`, `ImperialAbilities.COMMAND_COOLDOWN` do not exist.

`aBossMinionTakesTheAfterimage` is the one that also fails on the real code once the rest compiles: `BossMinion.setTarget` refuses anything but a player today (`BossMinion.java:418`), so the minion keeps its player (Step 5b).

- [ ] **Step 2: `Afterimage`**

Create `src/main/java/com/celestialascent/empire/Afterimage.java`:

```java
package com.celestialascent.empire;

import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.PlayerAlly;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.core.Fx2;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * The Imperial set's Afterimage (set stage IV, spec §2.2): an Ender image a blink leaves where it started, for
 * {@link #LIFE} ticks. Each tick, every monster within {@link #LURE_RADIUS} blocks that targets its owner targets the image
 * instead, a boss's minions too (it is a decoy, {@link #decoy}: boss.BossMinion takes it); bosses keep their target
 * ({@link AbilityTargets#boss}). Nothing hurts it, not even /kill (a kill is a hurt), and nothing can pick it: it ends
 * only with its life or its owner. It is never saved. Its look is a violet nebula pillar ({@link PlayerFx}); its renderer
 * draws nothing else.
 */
public class Afterimage extends LivingEntity implements PlayerAlly {
    /** Its life in ticks: 3 s. */
    public static final int LIFE = 60;
    /** How far from it a monster is lured. */
    public static final double LURE_RADIUS = 16;
    public static final int COLOR = 0xB57CFF;

    private @Nullable UUID owner;
    private int life = LIFE;

    public Afterimage(EntityType<? extends Afterimage> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return LivingEntity.createLivingAttributes().add(Attributes.MAX_HEALTH, 20);
    }

    /** Leaves an image of {@code owner} where it stands now, with its look; returns it. */
    public static Afterimage leave(ServerPlayer owner) {
        Afterimage image = Empire.AFTERIMAGE.get().create(owner.serverLevel());
        image.setUp(owner);
        owner.serverLevel().addFreshEntity(image);
        PlayerFx.send(owner, Fx2.volume(owner.position(), 0.45, 1.9, LIFE).material(Fx2.Material.NEBULA).color(COLOR));
        return image;
    }

    /** Its owner and its spot: where the owner stands, facing as it does. */
    public void setUp(ServerPlayer owner) {
        this.owner = owner.getUUID();
        moveTo(owner.getX(), owner.getY(), owner.getZ(), owner.getYRot(), 0);
    }

    @Override
    public @Nullable UUID allyOwner() {
        return owner;
    }

    /** Monsters take it as a target in its owner's place: a decoy. */
    @Override
    public boolean decoy() {
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel sl)) return;
        ServerPlayer o = owner == null ? null : (ServerPlayer) sl.getPlayerByUUID(owner);
        if (o == null || --life <= 0) {
            discard();
            return;
        }
        List<Mob> lured = sl.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(LURE_RADIUS),
                m -> m.isAlive() && m.getTarget() == o && !AbilityTargets.boss(m));
        for (Mob m : lured) m.setTarget(this);
    }

    /** Tests: its life shortened. */
    public void setLifeLeft(int ticks) {
        life = ticks;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void knockback(double strength, double x, double z) {}

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return false;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public Iterable<ItemStack> getArmorSlots() {
        return List.of();
    }

    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public void setItemSlot(EquipmentSlot slot, ItemStack stack) {}

    @Override
    public HumanoidArm getMainArm() {
        return HumanoidArm.RIGHT;
    }
}
```

- [ ] **Step 3: `AlliedSentinel`**

Create `src/main/java/com/celestialascent/empire/AlliedSentinel.java`:

```java
package com.celestialascent.empire;

import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.PlayerAlly;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.UUID;

/**
 * The Imperial set's allied sentinel construct (Imperial Command, set stage V, spec §2.2): a small construct that fights at
 * its owner's side for {@link #LIFE} ticks. It follows its owner and attacks what attacked the owner or a monster that
 * targets the owner; it never targets a player, refuses every player's damage, drops no loot and no XP, and is never saved
 * (it goes on unload, on its owner's logout or death, and at the end of its life). It is no {@code Enemy}, so the players'
 * abilities pass over it, and no player, so no boss counts it at its fight; bosses never target it (boss.CelestialBoss),
 * though their zone attacks hit it. It wears the Sentinel Construct's model at {@link #HEIGHT} blocks
 * (client.AlliedSentinelRenderer).
 */
public class AlliedSentinel extends PathfinderMob implements GeoEntity, PlayerAlly {
    /** Its life in ticks: 20 s. */
    public static final int LIFE = 400;
    public static final float HEIGHT = 1.2f, HEALTH = 30, DAMAGE = 4;
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle"), WALK = RawAnimation.begin().thenLoop("walk"),
            STOMP = RawAnimation.begin().thenPlay("attack.stomp");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private @Nullable UUID owner;
    private int life = LIFE;

    public AlliedSentinel(EntityType<? extends AlliedSentinel> type, Level level) {
        super(type, level);
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, HEALTH).add(Attributes.ATTACK_DAMAGE, DAMAGE)
                .add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ARMOR, 4).add(Attributes.FOLLOW_RANGE, 24);
    }

    /** Its owner. */
    public void setUp(ServerPlayer owner) {
        this.owner = owner.getUUID();
    }

    @Override
    public @Nullable UUID allyOwner() {
        return owner;
    }

    private @Nullable ServerPlayer ownerPlayer() {
        return owner == null || !(level() instanceof ServerLevel sl) || !(sl.getPlayerByUUID(owner) instanceof ServerPlayer p) ? null : p;
    }

    /** Tests: its life shortened. */
    public void setLifeLeft(int ticks) {
        life = ticks;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.2, true));
        goalSelector.addGoal(2, new FollowOwner(this));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new DefendOwner(this));
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        ServerPlayer o = ownerPlayer();
        if (o == null || !o.isAlive() || --life <= 0) discard();
    }

    /** Who threatens its owner: the last mob that hurt the owner, else the nearest monster within 12 blocks that targets the owner. */
    public @Nullable LivingEntity threat() {
        ServerPlayer o = ownerPlayer();
        if (o == null) return null;
        LivingEntity by = o.getLastHurtByMob();
        if (by != null && by.isAlive() && !(by instanceof Player) && !AbilityTargets.ally(by) && by.distanceToSqr(this) < 24 * 24) return by;
        return level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(12), m -> m.isAlive() && m.getTarget() == o && !AbilityTargets.ally(m))
                .stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return !(target instanceof Player) && !AbilityTargets.ally(target) && super.canAttack(target);
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target instanceof Player || AbilityTargets.ally(target)) return;
        super.setTarget(target);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit) triggerAnim("main", "stomp");
        return hit;
    }

    /** Every player's damage is refused (no ability, sweep or arrow of anyone's hurts it); what bypasses invulnerability still does. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof Player && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        return super.hurt(source, amount);
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        return (other instanceof Player p && p.getUUID().equals(owner)) || AbilityTargets.ally(other) || super.isAlliedTo(other);
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 4, state -> state.setAndContinue(state.isMoving() ? WALK : IDLE))
                .triggerableAnim("stomp", STOMP));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    /** Back to its owner: walks when more than 3 blocks off, comes over when more than 24 off; only without a target. */
    static final class FollowOwner extends Goal {
        private final AlliedSentinel s;

        FollowOwner(AlliedSentinel s) {
            this.s = s;
            setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            ServerPlayer o = s.ownerPlayer();
            return s.getTarget() == null && o != null && s.distanceToSqr(o) > 9;
        }

        @Override
        public boolean canContinueToUse() {
            return canUse() && !s.getNavigation().isDone();
        }

        @Override
        public void tick() {
            ServerPlayer o = s.ownerPlayer();
            if (o == null) return;
            if (s.distanceToSqr(o) > 24 * 24) s.moveTo(o.getX() + 1, o.getY(), o.getZ() + 1, s.getYRot(), 0);
            else s.getNavigation().moveTo(o, 1.1);
        }
    }

    /** Its target: {@link #threat}. */
    static final class DefendOwner extends TargetGoal {
        private final AlliedSentinel s;
        private @Nullable LivingEntity pick;

        DefendOwner(AlliedSentinel s) {
            super(s, false);
            this.s = s;
            setFlags(EnumSet.of(Goal.Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            pick = s.threat();
            return pick != null && pick != s.getTarget();
        }

        @Override
        public void start() {
            s.setTarget(pick);
            super.start();
        }
    }
}
```

- [ ] **Step 4: The registrations, the renderer, the names**

In `src/main/java/com/celestialascent/empire/Empire.java` (Edit tool, CRLF), after the `HEALING_CRYSTAL` entity type (the statement that starts at line 112) add:

```java
    /** C1: the Imperial set's allies (set stages IV and V): its Ender image and its allied sentinel construct. Never saved. */
    public static final DeferredHolder<EntityType<?>, EntityType<Afterimage>> AFTERIMAGE = CAReg.ENTITIES.register("afterimage",
            () -> EntityType.Builder.<Afterimage>of(Afterimage::new, MobCategory.MISC).sized(0.6f, 1.8f).noSave().noSummon().fireImmune()
                    .clientTrackingRange(8).build("afterimage"));
    public static final DeferredHolder<EntityType<?>, EntityType<AlliedSentinel>> ALLIED_SENTINEL = CAReg.ENTITIES.register("allied_sentinel",
            () -> EntityType.Builder.of(AlliedSentinel::new, MobCategory.MISC).sized(0.6f, AlliedSentinel.HEIGHT).noSave().noSummon()
                    .clientTrackingRange(8).build("allied_sentinel"));
```

and in `attributes(EntityAttributeCreationEvent e)` (line 116) add `        e.put(AFTERIMAGE.get(), Afterimage.attributes().build());` and `        e.put(ALLIED_SENTINEL.get(), AlliedSentinel.attributes().build());`.

Create `src/main/java/com/celestialascent/client/AlliedSentinelRenderer.java`:

```java
package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.empire.AlliedSentinel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.util.Color;

/**
 * The allied sentinel construct (empire.AlliedSentinel): the Sentinel Construct's model, textures and clips at
 * {@link AlliedSentinel#HEIGHT} blocks (it is 3.2 tall), in its stage I look, drawn translucent and tinted violet as an
 * echo is ({@link EchoLook#ALPHA}), so it reads as a summoned image of the boss, not the boss.
 */
public class AlliedSentinelRenderer extends GeoEntityRenderer<AlliedSentinel> {
    private static final int TINT = 0xC9A0FF;

    public AlliedSentinelRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<>(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "sentinel_construct")));
        withScale(AlliedSentinel.HEIGHT / 3.2f);
        this.shadowRadius = 0.4f;
    }

    @Override
    public void preRender(PoseStack poseStack, AlliedSentinel animatable, BakedGeoModel model, @Nullable MultiBufferSource bufferSource,
                          @Nullable VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight, int packedOverlay, int colour) {
        super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender, partialTick, packedLight, packedOverlay, colour);
        StageBones.apply(model, 1, 1, 1, !isReRender); // the boss's stage parts stay hidden
    }

    @Override
    public RenderType getRenderType(AlliedSentinel animatable, ResourceLocation texture, @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public Color getRenderColor(AlliedSentinel animatable, float partialTick, int packedLight) {
        return new Color((EchoLook.ALPHA << 24) | TINT);
    }
}
```

In `src/main/java/com/celestialascent/client/ContentClient.java` (Edit tool, CRLF), after line 41 add:

```java
        e.registerEntityRenderer(com.celestialascent.empire.Empire.ALLIED_SENTINEL.get(), AlliedSentinelRenderer::new);
        e.registerEntityRenderer(com.celestialascent.empire.Empire.AFTERIMAGE.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
```

In `src/main/java/com/celestialascent/datagen/LangGen.java` (Edit tool, CRLF), in `sentinelConstruct()` after `add(com.celestialascent.empire.Empire.SHIELD_DRONE.get(), "Shield Drone");` (line 518 at `fb8621d0`) add `add(com.celestialascent.empire.Empire.ALLIED_SENTINEL.get(), "Allied Sentinel");` and `add(com.celestialascent.empire.Empire.AFTERIMAGE.get(), "Afterimage");`. In `src/main/java/com/celestialascent/datagen/LangGenDe.java` (Edit tool, CRLF) after `de("entity.celestialascent.shield_drone", "Schilddrohne");` (line 537 at `fb8621d0`) add `de("entity.celestialascent.allied_sentinel", "Verbündeter Wächter");` and `de("entity.celestialascent.afterimage", "Nachbild");`. Not after `realm_seal`: that line is in `firstAscendant()`, whose keys `AscendantTextTests.everyLineOfHisIsInBothLanguages` requires on its list.

- [ ] **Step 5: The bosses' guard**

In `src/main/java/com/celestialascent/boss/CelestialBoss.java` (Edit tool, CRLF), after `registerGoals()` (ends at line 1068) add:

```java

    /** A player's ally (a set ability's sentinel or image, armor.AbilityTargets.ally) is never a boss's target. */
    @Override
    public boolean canAttack(LivingEntity target) {
        return !com.celestialascent.armor.AbilityTargets.ally(target) && super.canAttack(target);
    }

    /** As {@link #canAttack}: whatever picks a player's ally (the hurt-by goal when an allied sentinel strikes), it is refused. */
    @Override
    public void setTarget(@org.jetbrains.annotations.Nullable LivingEntity target) {
        if (com.celestialascent.armor.AbilityTargets.ally(target)) return;
        super.setTarget(target);
    }
```

(No boss subclass overrides either method: `grep -rln "public void setTarget(\|public boolean canAttack(LivingEntity" src/main/java` finds only `BossMinion`.)

- [ ] **Step 5b: A boss's minions take the image (the coordinator's answer Q2)**

In `src/main/java/com/celestialascent/armor/PlayerAlly.java` (Edit tool, LF) add after `allyOwner()`, and add to the interface's javadoc ` A decoy among them ({@link #decoy}: the Ender image) is what monsters, a boss's minions too, take as a target in its owner's place.`:

```java

    /** Whether monsters take it as a target in its owner's place (a decoy: the Afterimage); an allied fighter is none. */
    default boolean decoy() {
        return false;
    }
```

In `src/main/java/com/celestialascent/armor/AbilityTargets.java` (Edit tool, LF) add after `ally(...)`:

```java

    /** Whether {@code e} is a player's decoy ({@link PlayerAlly#decoy}): a boss's minions may take it as their target. */
    public static boolean decoy(@Nullable Entity e) {
        return e instanceof PlayerAlly a && a.decoy();
    }
```

In `src/main/java/com/celestialascent/boss/BossMinion.java` (Edit tool, LF; shared) replace `canAttack` and `setTarget` with their javadocs (lines 410–421)

```java
    /** It targets players only (vanilla's own rules then leave out creative and spectator players). */
    @Override
    public boolean canAttack(LivingEntity target) {
        return target instanceof Player && super.canAttack(target);
    }

    /** Only a player can be its target: never its boss, other minions or other bosses. */
    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target != null && !(target instanceof Player)) return;
        super.setTarget(target);
    }
```

by

```java
    /**
     * It targets players only (vanilla's own rules then leave out creative and spectator players), and a player's decoy
     * (armor.AbilityTargets.decoy: the Imperial set's Afterimage, which a minion, a monster and no boss, falls for).
     */
    @Override
    public boolean canAttack(LivingEntity target) {
        return (target instanceof Player || com.celestialascent.armor.AbilityTargets.decoy(target)) && super.canAttack(target);
    }

    /**
     * Only a player or a player's decoy can be its target: never its boss, other minions, other bosses or a player's allied
     * sentinel. canAttack agrees: vanilla's target goals drop a target canAttack refuses.
     */
    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target != null && !(target instanceof Player) && !com.celestialascent.armor.AbilityTargets.decoy(target)) return;
        super.setTarget(target);
    }
```

The image's own tick (`Afterimage.tick`) sets every non-boss `Mob` that targets its owner onto it, so a minion now follows; its boss stays on its target (the lure skips bosses, and `CelestialBoss`' guard refuses every ally).

- [ ] **Step 6: The image and the command in `ImperialAbilities`**

In `src/main/java/com/celestialascent/empire/ImperialAbilities.java` (Edit tool, CRLF):

1. Add the imports `com.celestialascent.CelestialAscent`, `com.celestialascent.armor.ArmorSets`, `com.celestialascent.armor.PlayerFx`, `com.celestialascent.armor.SetId`, `com.celestialascent.core.Fx2`, `net.neoforged.bus.api.SubscribeEvent`, `net.neoforged.fml.common.EventBusSubscriber`, `net.neoforged.neoforge.event.entity.player.PlayerEvent`, `net.minecraft.world.phys.AABB`. Annotate the class `@EventBusSubscriber(modid = CelestialAscent.MODID)` and add to its javadoc: ` At set stage IV a blink leaves an Afterimage; at V the G key calls two allied sentinels (Imperial Command), every 90 s.`
2. After `COOLDOWN_FLOOR` add:

```java
    /** Imperial Command's cooldown (ticks): 90 s. */
    public static final int COMMAND_COOLDOWN = 1800;
    private static final Map<UUID, Long> LAST_COMMAND = new HashMap<>();
```

3. In `onKey`, replace `        if (key != 0) return;` by

```java
        if (key == 1) {
            command(p);
            return;
        }
        if (key != 0) return;
```

   and after `lastBlink.put(p.getUUID(), now);` add:

```java
        // Set stage IV of a worn Imperial set: the blink leaves an Ender image where it started (never an Ascendant wearer's).
        if (stage >= 4 && ArmorSets.fullSet(p) == SetId.IMPERIAL) Afterimage.leave(p);
```

4. Add after `onKey`:

```java
    /** Imperial Command: G at set stage V of a worn Imperial set calls two allied sentinels beside the player, every 90 s. */
    private static void command(ServerPlayer p) {
        if (ArmorSets.fullSet(p) != SetId.IMPERIAL || com.celestialascent.armor.ArmorStages.setStage(p) < 5) return;
        long now = p.level().getGameTime();
        if (now - LAST_COMMAND.getOrDefault(p.getUUID(), -100_000L) < COMMAND_COOLDOWN) return;
        LAST_COMMAND.put(p.getUUID(), now);
        Vec3 side = Vec3.directionFromRotation(0, p.getYRot() + 90).scale(1.6);
        for (Vec3 at : new Vec3[]{p.position().add(side), p.position().subtract(side)}) {
            AlliedSentinel s = Empire.ALLIED_SENTINEL.get().create(p.serverLevel());
            if (s == null) continue;
            s.setUp(p);
            Vec3 spot = p.level().noCollision(s, s.getType().getDimensions().makeBoundingBox(at)) ? at : p.position();
            s.moveTo(spot.x, spot.y, spot.z, p.getYRot(), 0);
            p.serverLevel().addFreshEntity(s);
            PlayerFx.send(p, Fx2.volume(spot, 0.6, AlliedSentinel.HEIGHT + 0.4, 20).material(Fx2.Material.NEBULA).color(Afterimage.COLOR));
        }
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 0.7f);
    }

    /** A player who logs out takes its sentinels and images with it (they also check for their owner every tick). */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        AABB around = p.getBoundingBox().inflate(64);
        for (AlliedSentinel s : p.serverLevel().getEntitiesOfClass(AlliedSentinel.class, around, s -> p.getUUID().equals(s.allyOwner()))) s.discard();
        for (Afterimage a : p.serverLevel().getEntitiesOfClass(Afterimage.class, around, a -> p.getUUID().equals(a.allyOwner()))) a.discard();
    }
```

`ImperialAbilities` instances are also embedded in `AscendantAbilities` (its blink on H): the image and the command check the worn set themselves, so an Ascendant wearer gets neither (amendment 2); the recast cooldown and range apply at the Ascendant's set stage as before.

- [ ] **Step 7: The players' own filters**

In `src/main/java/com/celestialascent/weapons/WeaponAbilities.java` (Edit tool, CRLF):
1. `starfall` (line 226): replace `e -> e.isAlive() && !(e instanceof Player) && !p.isAlliedTo(e)` by `e -> e.isAlive() && !(e instanceof Player) && !p.isAlliedTo(e) && !com.celestialascent.armor.AbilityTargets.ally(e)`.
2. `lookTarget` (line 273): replace `&& !(e instanceof ArmorStand) && !player.isAlliedTo(e));` by `&& !(e instanceof ArmorStand) && !player.isAlliedTo(e) && !com.celestialascent.armor.AbilityTargets.ally(e));`.
3. `strikeable` (line 409): replace `return e instanceof LivingEntity le && le.isAlive() && !(e instanceof ArmorStand) && !p.isAlliedTo(e);` by `return e instanceof LivingEntity le && le.isAlive() && !(e instanceof ArmorStand) && !p.isAlliedTo(e) && !com.celestialascent.armor.AbilityTargets.ally(e);`.

- [ ] **Step 8: Run the tests**

Run: `./gradlew runData && ./gradlew runGameTestServer -PtestOnly='^c1_imperial:|^c1_fx:|:(enderstrikedashesandcoolsdown|variantsnameanattackoftheirboss|animationsetscomplete)$'`
Expected: `All 12 required tests passed :)` (7 new, Task 6's two, the Ender Strike test, and two sweeps that create every mod entity type: the two new types construct without an owner).

- [ ] **Step 9: Mutation checks**

1. In `Afterimage.tick`, comment out the `for` loop that lures. Run `^c1_imperial:afterimagelures`. Expected: FAIL, `the zombie targets the image: expected Afterimage[...] but was ServerPlayer[...]`. Restore. (The lure's `!AbilityTargets.boss(m)` and the bosses' own guard each keep a boss on its target; mutation 3 tests the guard.)
2. In `ImperialAbilities.onKey`, drop `&& ArmorSets.fullSet(p) == SetId.IMPERIAL`. Run `^c1_imperial:afterimagenever`. Expected: FAIL, `an Ascendant wearer's blink leaves no image (amendment 2)`. Restore.
3. In `CelestialBoss.canAttack`, return `super.canAttack(target)`. Run `^c1_imperial:bossesnever`. Expected: FAIL, `bosses and allies: expected [] but was [frost_titan may attack an ally, ...]`. Restore.
4. In `AlliedSentinel.hurt`, accept every source. Run `^c1_imperial:playersnever`. Expected: FAIL, `a player's blow is refused`. Restore.
5. In `WeaponAbilities.starfall`, drop the ally check (and make `AlliedSentinel.hurt` accept magic for the run). Run `^c1_imperial:playersnever`. Expected: FAIL, `a falling star spares it`. Restore both.
6. In `AlliedSentinel.tick`, drop `o == null || !o.isAlive() ||`. Run `^c1_imperial:imperialcommand`. Expected: FAIL, `its owner dead, it goes`. Restore.
7. In `ImperialAbilities.onLogout`, drop the sentinels' loop. Run `^c1_imperial:imperialcommand`. Expected: FAIL, `its owner logged out: gone at once (the logout listener)`. Restore.
8. In `BossMinion.setTarget`, drop the decoy clause (`&& !...AbilityTargets.decoy(target)`). Run `^c1_imperial:abossminion`. Expected: FAIL, `the minion targets the image`. Restore.
9. In `BossMinion.canAttack`, drop the decoy clause. Run `^c1_imperial:abossminion`. Expected: FAIL, `its target goals keep the image (canAttack)`. Restore.
10. In `AlliedSentinel.threat`, drop the first branch (the owner's last attacker). Run `^c1_imperial:thesentinels`. Expected: FAIL, `what last hurt its owner comes first`. Restore.

- [ ] **Step 10: The full suite**

Run: `./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t08/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t08/suite.log`
Expected: `All 1946 required tests passed :)`. The guard changes no boss's behaviour toward players, minions or other bosses (`AbilityTargets.ally` is false for all of them), and a minion's only new target is a player's decoy (no existing test leaves one): every boss and minion test passes unchanged.

- [ ] **Step 11: runData and the tree; Encodings check** (header), with `t08`.

Run: `./gradlew runData && git status --short`
Expected: ` M` for both generated lang files, `CelestialBoss.java`, `BossMinion.java`, `PlayerAlly.java`, `AbilityTargets.java`, `ContentClient.java`, `Empire.java`, `ImperialAbilities.java`, `LangGen.java`, `LangGenDe.java`, `WeaponAbilities.java`; `??` for `client/AlliedSentinelRenderer.java`, `empire/Afterimage.java`, `empire/AlliedSentinel.java`, `test/ImperialStageTests.java`.

- [ ] **Step 12: Commit**

Message file `S\t08\msg.txt`:

```
C1 Task 8: Afterimage and Imperial Command

Set stage IV: a blink leaves an Ender image for 3 s; non-boss monsters
within 16 that target the owner target it; nothing hurts it, nothing
saves it. Set stage V: G calls two allied sentinels (the Sentinel
Construct's model at 1.2 blocks, translucent violet) for 20 s, every
90 s: they follow their owner and fight what threatens it, never a
player, refuse every player's damage, drop nothing, are never saved,
go with their owner. Bosses never target a player's ally (a guard in
CelestialBoss); a boss's minions take the image too (BossMinion: a
player's decoy besides players); the starfall and the Ender Strike pass
over allies.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add -A src/main/java/com/celestialascent src/generated/resources/assets/celestialascent/lang && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t08/msg.txt`

---

### Task 9: Stellar IV and V: Daylight Stars and Supernova

**Spec:** §2.2 (Daylight Stars at set stage IV: the falling stars strike attackers by day too, at half the night's rate; Supernova (H) at V: a ring of starlight, 6 damage within 6 blocks, blinding monsters for 3 s, cooldown 40 s), the limits (bosses are not blinded). **Decisions:** C.5, C.10 (Supernova on H: the Stellar set's G is its night-vision toggle). **Adaptations:** A15 (a blinded monster gets Blindness for 3 s, loses its target, and takes no new one for those 3 s: vanilla's Blindness alone does little to a mob's targeting, so the Supernova cancels the monster's target changes, `LivingChangeTargetEvent`, until it ends).

Daylight Stars widens the existing set stage III ability: away from the night sky (by day, or under a roof) a worn Stellar set at set stage IV still calls a star onto an attacker, at most once every 80 ticks instead of 40; the star is the same (`Fx.fall`, 8 damage). The Ascendant set never calls them (its `onHurt` asks only the Titan part), and the gate checks the worn set too.

**Files:**
- Modify: `src/main/java/com/celestialascent/stars/StellarAbilities.java` (CRLF: `@EventBusSubscriber`, `onHurt`'s gate and gap, `onKey`'s H, `nova`, the blindness listener)
- Test: `src/main/java/com/celestialascent/test/StellarStageTests.java` (new, LF, batch `c1_stellar`, 3 tests)

- [ ] **Step 1: The failing tests**

Create `src/main/java/com/celestialascent/test/StellarStageTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.core.Fx2;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.Stages;
import com.celestialascent.stars.StellarAbilities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The Stellar set's stage IV and V abilities (spec §2.2): Daylight Stars and Supernova, and their limits. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class StellarStageTests {
    private StellarStageTests() {}

    static final String STELLAR = "c1_stellar";

    static void wearStellar(ServerPlayer p, int stage) {
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
            ItemStack s = BenchGear.enchanted(p.serverLevel(), "celestialascent:stellar_" + piece, null, 0);
            s.set(Stages.STAGE.get(), stage);
            p.setItemSlot(p.getEquipmentSlotForItem(s), s);
        }
    }

    /**
     * Daylight Stars (set stage IV): the test sets noon (the template's barrier ceiling lets the sky light through, so the
     * night sky is the time of day's), so no night sky reaches the player: set stage III calls no star; IV calls one onto
     * the attacker (8 after 10 ticks), then none for 80 ticks (a second hit 45 ticks later, past the night's 40, calls
     * none), then one again. The attacker is a husk, which the sun does not burn. One flat schedule, registered at setup.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STELLAR, timeoutTicks = 160)
    public static void daylightStarsStrikeByDayAtHalfTheRate(GameTestHelper h) {
        long time = h.getLevel().getDayTime();
        h.getLevel().setDayTime(6000);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Bosses2Tests.hurtable(p);
        Husk zombie = h.spawn(EntityType.HUSK, new BlockPos(6, 2, 8));
        zombie.setNoAi(true);
        h.assertFalse(StellarAbilities.underNightSky(p), "noon: no night sky");
        wearStellar(p, 3);
        p.hurt(p.damageSources().mobAttack(zombie), 1);
        h.runAfterDelay(12, () -> {
            CoreTests.eq(h, 20f, zombie.getHealth(), "set stage III: no star by day");
            wearStellar(p, 4);
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(zombie), 1);
        });
        h.runAfterDelay(24, () -> GearScoreTests.near(h, 12, zombie.getHealth(), 1e-4, "set stage IV: a star by day, 8"));
        h.runAfterDelay(57, () -> {
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(zombie), 1);
        });
        h.runAfterDelay(69, () -> GearScoreTests.near(h, 12, zombie.getHealth(), 1e-4, "45 ticks later: none (by day every 80)"));
        h.runAfterDelay(99, () -> {
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(zombie), 1);
        });
        h.runAfterDelay(111, () -> {
            GearScoreTests.near(h, 4, zombie.getHealth(), 1e-4, "past 80 ticks: the next star");
            CoreTests.removePlayers(h, p);
            zombie.discard();
            h.getLevel().setDayTime(time);
            h.succeed();
        });
    }

    /**
     * Supernova (H at set stage V): 6 to every monster within 6 blocks, 3 s of Blindness and no target, none taken meanwhile;
     * a LIGHT ring of starlight; 40 s of cooldown; nothing at IV.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STELLAR, timeoutTicks = 100)
    public static void supernovaBlindsTheMonstersAround(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Zombie near = h.spawn(EntityType.ZOMBIE, new BlockPos(5, 2, 8)), far = h.spawn(EntityType.ZOMBIE, new BlockPos(0, 2, 8));
        near.setNoAi(true);
        far.setNoAi(true);
        near.setTarget(p);
        wearStellar(p, 4);
        ArmorSets.onKey(p, 0);
        CoreTests.eq(h, 20f, near.getHealth(), "set stage IV: H does nothing");
        wearStellar(p, 5);
        int fx = PlayerFx.sentBy(p).size();
        ArmorSets.onKey(p, 0);
        GearScoreTests.near(h, 14, near.getHealth(), 1e-4, "6 within 6 blocks");
        CoreTests.eq(h, 20f, far.getHealth(), "8 blocks off: untouched");
        h.assertTrue(near.hasEffect(MobEffects.BLINDNESS) && near.getTarget() == null, "blinded: Blindness, no target");
        near.setTarget(p);
        h.assertTrue(near.getTarget() == null, "no new target while blinded");
        h.assertTrue(PlayerFx.sentBy(p).subList(fx, PlayerFx.sentBy(p).size()).stream()
                .anyMatch(s -> s.spec().material() == Fx2.Material.LIGHT && s.spec().kind() == Fx2.Kind.DOME), "a dome of starlight");
        int after = PlayerFx.sentBy(p).size();
        near.invulnerableTime = 0;
        ArmorSets.onKey(p, 0);
        GearScoreTests.near(h, 14, near.getHealth(), 1e-4, "cooldown: no second nova");
        CoreTests.eq(h, after, PlayerFx.sentBy(p).size(), "and no second look");
        CoreTests.eq(h, 800, StellarAbilities.NOVA_COOLDOWN, "40 s");
        h.runAfterDelay(StellarAbilities.NOVA_BLIND + 1, () -> {
            near.setTarget(p);
            CoreTests.eq(h, p, near.getTarget(), "after 3 s it may target again");
            CoreTests.removePlayers(h, p);
            near.discard();
            far.discard();
            h.succeed();
        });
    }

    /** The limits: a boss takes the nova's damage through its hurt but is never blinded and keeps its target; no nova for an Ascendant wearer. */
    @GameTest(template = CoreTests.FLOOR, batch = STELLAR)
    public static void supernovaNeverBlindsABoss(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer asc = Bosses2Tests.survivalPlayer(h, new Vec3(11.5, 2, 11.5));
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(4, 2, 8));
        try {
            boss.setNoAi(true);
            boss.skipIntro();
            boss.setTarget(p);
            wearStellar(p, 5);
            float before = boss.getHealth();
            ArmorSets.onKey(p, 0);
            float lost = before - boss.getHealth();
            h.assertTrue(lost > 0 && lost <= boss.getMaxHealth() * 0.08f + 1e-3, "the boss took the nova through its hurt: " + lost);
            h.assertFalse(boss.hasEffect(MobEffects.BLINDNESS), "never blinded");
            CoreTests.eq(h, p, boss.getTarget(), "and keeps its target");
            TitanStageTests.wearAscendant(asc, 5);
            asc.setXRot(90);
            int fx = PlayerFx.sentBy(asc).size();
            ArmorSets.onKey(asc, 0);
            h.assertFalse(PlayerFx.sentBy(asc).subList(fx, PlayerFx.sentBy(asc).size()).stream()
                    .anyMatch(s -> s.spec().kind() == Fx2.Kind.DOME), "an Ascendant wearer's H blinks, no nova (amendment 2)");
        } finally {
            CoreTests.cleanUp(h, boss, p);
            CoreTests.removePlayers(h, asc);
        }
        h.succeed();
    }
}
```

Run: `./gradlew runGameTestServer -PtestOnly='^c1_stellar:'`
Expected: compile errors: `StellarAbilities.NOVA_COOLDOWN`, `NOVA_BLIND` do not exist.

- [ ] **Step 2: Daylight Stars, Supernova**

In `src/main/java/com/celestialascent/stars/StellarAbilities.java` (Edit tool, CRLF):

1. Add the imports `com.celestialascent.CelestialAscent`, `com.celestialascent.armor.AbilityTargets`, `com.celestialascent.armor.ArmorSets`, `com.celestialascent.armor.ArmorStages`, `com.celestialascent.armor.PlayerFx`, `com.celestialascent.armor.SetId`, `com.celestialascent.core.Fx2`, `net.minecraft.world.entity.LivingEntity`, `net.minecraft.world.entity.Mob`, `net.minecraft.world.phys.Vec3`, `net.neoforged.bus.api.SubscribeEvent`, `net.neoforged.fml.common.EventBusSubscriber`, `net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent`, `java.util.HashMap`, `java.util.Map`. Annotate the class `@EventBusSubscriber(modid = CelestialAscent.MODID)` and replace its javadoc by `/** Stellar set: star glide while falling, regeneration under the night sky, toggleable night vision (G); falling stars on attackers at set stage III (by night), IV (by day too, half as often); the Supernova on H at V. */`.
2. After the `nightVisionOff` field add:

```java
    /** Falling stars: the least gap between two (ticks), under the night sky and by day (set stage IV, Daylight Stars). */
    public static final int STAR_GAP = 40, STAR_GAP_DAY = 80;
    /** Supernova (set stage V, H): reach, damage, blindness and cooldown (ticks). */
    public static final double NOVA_RADIUS = 6;
    public static final float NOVA_DAMAGE = 6;
    public static final int NOVA_BLIND = 60, NOVA_COOLDOWN = 800;
    private static final int NOVA_COLOR = 0xFFF6DC;
    private static final Map<UUID, Long> LAST_NOVA = new HashMap<>();
    /** Monsters a Supernova blinded, and until when (game time): they take no new target meanwhile. */
    private static final Map<UUID, Long> BLINDED = new HashMap<>();
```

3. Replace `onKey` by:

```java
    @Override
    public void onKey(ServerPlayer p, int key) {
        if (key == 0) {
            nova(p);
            return;
        }
        if (key != 1) return;
        if (!nightVisionOff.remove(p.getUUID())) {
            nightVisionOff.add(p.getUUID());
            p.removeEffect(MobEffects.NIGHT_VISION);
            p.displayClientMessage(Component.translatable("message.celestialascent.night_vision_off"), true);
        } else {
            p.displayClientMessage(Component.translatable("message.celestialascent.night_vision_on"), true);
        }
    }

    /**
     * Supernova: H at set stage V of a worn Stellar set. A ring of starlight: {@link #NOVA_DAMAGE} to every monster within
     * {@link #NOVA_RADIUS} blocks, and those that are no boss blinded for {@link #NOVA_BLIND} ticks (Blindness, their target
     * dropped, no new one taken: {@link #blind}); every {@link #NOVA_COOLDOWN} ticks.
     */
    static void nova(ServerPlayer p) {
        if (ArmorSets.fullSet(p) != SetId.STELLAR || ArmorStages.setStage(p) < 5) return;
        long now = p.level().getGameTime();
        if (now - LAST_NOVA.getOrDefault(p.getUUID(), -100_000L) < NOVA_COOLDOWN) return;
        LAST_NOVA.put(p.getUUID(), now);
        BLINDED.values().removeIf(until -> until <= now);
        Vec3 c = p.position();
        for (LivingEntity e : AbilityTargets.monstersNear(p, c, NOVA_RADIUS)) {
            e.hurt(p.damageSources().indirectMagic(p, p), NOVA_DAMAGE);
            if (AbilityTargets.boss(e)) continue; // a boss is never blinded
            e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, NOVA_BLIND, 0), p);
            if (e instanceof Mob m) {
                m.setTarget(null);
                BLINDED.put(m.getUUID(), now + NOVA_BLIND);
            }
        }
        PlayerFx.send(p, Fx2.dome(c, NOVA_RADIUS, 6).height(NOVA_RADIUS * 0.5).material(Fx2.Material.LIGHT).color(NOVA_COLOR).with(Fx2.SPREAD));
        PlayerFx.send(p, Fx2.pool(c, NOVA_RADIUS, 14).inner(NOVA_RADIUS - 1.5).material(Fx2.Material.LIGHT).color(NOVA_COLOR).with(Fx2.SPREAD));
        p.serverLevel().playSound(null, p.blockPosition(), net.minecraft.sounds.SoundEvents.BEACON_ACTIVATE, net.minecraft.sounds.SoundSource.PLAYERS, 1.2f, 1.6f);
    }

    /** A monster a Supernova blinded takes no new target until its blindness ends (vanilla's Blindness alone does little to a mob). */
    @SubscribeEvent
    public static void blind(LivingChangeTargetEvent e) {
        Long until = BLINDED.get(e.getEntity().getUUID());
        if (until == null) return;
        if (e.getEntity().level().getGameTime() >= until) {
            BLINDED.remove(e.getEntity().getUUID());
            return;
        }
        if (e.getNewAboutToBeSetTarget() != null) e.setCanceled(true);
    }
```

4. In `onHurt`, replace

```java
        if (com.celestialascent.armor.ArmorStages.setStage(p) < 3 || !underNightSky(p)) return;
```

by

```java
        int stage = ArmorStages.setStage(p);
        boolean night = underNightSky(p);
        // Daylight Stars: from set stage IV a worn Stellar set calls them away from the night sky too, half as often.
        if (stage < 3 || (!night && (stage < 4 || ArmorSets.fullSet(p) != SetId.STELLAR))) return;
```

   and `        if (now - lastStar.getOrDefault(p.getUUID(), -1000L) < 40) return;` by `        if (now - lastStar.getOrDefault(p.getUUID(), -1000L) < (night ? STAR_GAP : STAR_GAP_DAY)) return;`, and the method's javadoc by `/** Set stage III: under the night sky, a falling star strikes whoever hurts you (every 2 s at most); from IV by day too (every 4 s at most). */`.

The `TwoPiece` class from Task 5 stays as it is.

- [ ] **Step 3: Run the tests**

Run: `./gradlew runGameTestServer -PtestOnly='^c1_stellar:|^c1_two_piece:'`
Expected: `All 9 required tests passed :)`.

- [ ] **Step 4: Mutation checks**

1. In `onHurt`, write `(night ? STAR_GAP : STAR_GAP)`. Run `^c1_stellar:daylight`. Expected: FAIL, `45 ticks later: none (by day every 80)`. Restore.
2. In `nova`, drop `if (AbilityTargets.boss(e)) continue;`. Run `^c1_stellar:supernovanever`. Expected: FAIL, `never blinded`. Restore.
3. In `blind`, never cancel. Run `^c1_stellar:supernovablinds`. Expected: FAIL, `no new target while blinded`. Restore.

- [ ] **Step 5: The full suite**

Run: `./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t09/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t09/suite.log`
Expected: `All 1949 required tests passed :)`.

- [ ] **Step 6: The tree; Encodings check** (header), with `t09`.

Run: `git status --short`
Expected: exactly ` M src/main/java/com/celestialascent/stars/StellarAbilities.java` and `?? src/main/java/com/celestialascent/test/StellarStageTests.java`.

- [ ] **Step 7: Commit**

Message file `S\t09\msg.txt`:

```
C1 Task 9: Daylight Stars and Supernova

Set stage IV: the falling stars strike attackers away from the night
sky too, every 80 ticks instead of 40. Set stage V: H sets off a ring
of starlight, 6 to every monster within 6 blocks; those that are no
boss are blinded for 3 s (Blindness, no target, no new one); a dome
and a ring of light through PlayerFx; every 40 s. Both only for a worn
Stellar set; bosses take the damage through their own hurt.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/stars/StellarAbilities.java src/main/java/com/celestialascent/test/StellarStageTests.java && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t09/msg.txt`

---

### Task 10: Void IV and V: Void Rift and Void Shroud

**Spec:** §2.2 (Void Rift at set stage IV: the dash leaves a rift for 2 s that pulls monsters in; Void Shroud at V: instead of dying you become intangible for 3 s and heal 30 % of your health, once every 5 minutes), the limits (bosses are not pulled). **Decisions:** C.5, C.8 (the Shroud cancels `LivingDeathEvent` at HIGH, sets the health to 30 % of maximum, 3 s of intangibility through the Void set's `invulnerableTo`; never for `BYPASSES_INVULNERABILITY` damage; a held totem fires first; the 5-minute cooldown in the player's persistent data, surviving logout and restart; tested in a Trial run: the player stays in the run, nothing is stashed, `rescueUndoneDeaths` is not involved). **Adaptations:** A16 (the rift pulls non-boss monsters within 5 blocks of its spot 0.15 a tick toward it, made safe by `SafePush`; it is the dashing player's own state, run by its set tick; its look a void vortex through `PlayerFx`).

The Shroud's listener runs at HIGH: the Trial's own (`TrialEvents.onDeath`, LOWEST, skipped for a cancelled event) never sees a death the Shroud undid, so the player keeps everything and stays in the run. The intangibility is the dash's path (`invulnerableTo`, refused before the damage is taken), never a cancelled hurt (`ArmorAbility`'s rule).

The cooldown's time lives under the player's persisted data (`Player.PERSISTED_NBT_TAG`, "PlayerPersisted", inside its persistent data): NeoForge saves it with the player and copies it to the respawned player (`ServerPlayer.restoreFrom`), so a logout, a restart and a death all keep it (the coordinator's decision R3; decision C.8 named logout and restart). A key at the persistent data's top level would be lost on a death.

Every test here that hurts a player calls `Bosses2Tests.hurtable(p)` first (header): a fresh player refuses every hit that does not bypass invulnerability for its first 60 ticks, and no death would come.

**Files:**
- Modify: `src/main/java/com/celestialascent/abyss/VoidAbilities.java` (CRLF: `@EventBusSubscriber`, the rift, the Shroud listener, `invulnerableTo`)
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (LF: `K_C1_SHROUD_RUN = 181` after line 419)
- Test: `src/main/java/com/celestialascent/test/VoidStageTests.java` (new, LF, batches `c1_void` (3 tests) and `c1_void_run` (1 test))

- [ ] **Step 1: The failing tests**

In `src/main/java/com/celestialascent/test/TrialTestKit.java` (Edit tool, LF), after `    static final int K_OVER_GAPS = 179, K_LOW_GIANT = 180;` add:

```java
    /** C1: a Void Shroud in a run (the player stays in it, nothing stashed). */
    static final int K_C1_SHROUD_RUN = 181;
```

Create `src/main/java/com/celestialascent/test/VoidStageTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.VoidAbilities;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.core.Fx2;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.Stages;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialStash;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The Void set's stage IV and V abilities (spec §2.2): the Void Rift and the Void Shroud, and their limits. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class VoidStageTests {
    private VoidStageTests() {}

    static final String VOID = "c1_void", VOID_RUN = "c1_void_run";

    static void wearVoid(ServerPlayer p, int stage) {
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
            ItemStack s = BenchGear.enchanted(p.serverLevel(), "celestialascent:void_" + piece, null, 0);
            s.set(Stages.STAGE.get(), stage);
            p.setItemSlot(p.getEquipmentSlotForItem(s), s);
        }
        ArmorSets.syncBonuses(p);
    }

    static void tick(ServerPlayer p) {
        ArmorSets.onTick(new PlayerTickEvent.Post(p));
    }

    /** The player's persisted data (Player.PERSISTED_NBT_TAG), where the Void Shroud keeps its time. */
    static CompoundTag persisted(ServerPlayer p) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
    }

    /**
     * Void Rift (set stage IV): the dash leaves a rift at its start for 2 s; each of the player's set ticks pulls a monster
     * within 5 blocks toward it, never a boss; its look is a void vortex; none for an Ascendant wearer's dash.
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 100)
    public static void voidRiftPullsMonstersIn(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer asc = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 12.5));
        Zombie zombie = h.spawn(EntityType.ZOMBIE, new BlockPos(5, 2, 8));
        zombie.setNoAi(true);
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(8, 2, 4));
        boss.setNoAi(true);
        boss.skipIntro();
        wearVoid(p, 4);
        int fx = PlayerFx.sentBy(p).size();
        ArmorSets.onKey(p, 0);
        Vec3 rift = VoidAbilities.riftAt(p);
        h.assertTrue(rift != null, "the dash left a rift");
        h.assertTrue(PlayerFx.sentBy(p).subList(fx, PlayerFx.sentBy(p).size()).stream().anyMatch(s -> s.spec().material() == Fx2.Material.VOID), "its void look");
        zombie.setDeltaMovement(Vec3.ZERO);
        boss.setDeltaMovement(Vec3.ZERO);
        tick(p);
        Vec3 toward = rift.subtract(zombie.position());
        h.assertTrue(zombie.getDeltaMovement().horizontalDistance() > 0.1 && zombie.getDeltaMovement().dot(toward) > 0, "the zombie is pulled toward it");
        h.assertTrue(boss.getDeltaMovement().horizontalDistance() < 1e-6, "a boss is never pulled");
        TitanStageTests.wearAscendant(asc, 5);
        asc.setShiftKeyDown(true);
        ArmorSets.onKey(asc, 0);
        h.assertTrue(VoidAbilities.riftAt(asc) == null, "an Ascendant wearer's dash leaves no rift (amendment 2)");
        h.runAfterDelay(VoidAbilities.RIFT_TICKS + 1, () -> {
            zombie.setDeltaMovement(Vec3.ZERO);
            tick(p);
            h.assertTrue(VoidAbilities.riftAt(p) == null && zombie.getDeltaMovement().horizontalDistance() < 1e-6, "after 2 s it is gone");
            CoreTests.cleanUp(h, boss, p);
            CoreTests.removePlayers(h, asc);
            zombie.discard();
            h.succeed();
        });
    }

    /**
     * Void Shroud (set stage V): a death becomes 30 % of max health and 3 s of intangibility (all but what bypasses
     * invulnerability); once every 5 minutes, kept in the player's persisted data (saved with the player, copied to a
     * respawned one); a second death within those minutes is a death; /kill is never undone.
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 100)
    public static void voidShroudCheatsDeathOnceInFiveMinutes(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer four = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 12.5));
        ServerPlayer killed = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Bosses2Tests.hurtable(p);
        Bosses2Tests.hurtable(four);
        Bosses2Tests.hurtable(killed);
        wearVoid(four, 4);
        four.hurt(four.damageSources().generic(), 1000);
        h.assertTrue(four.isDeadOrDying(), "set stage IV: a death");
        wearVoid(p, 5);
        long when = h.getLevel().getGameTime();
        p.hurt(p.damageSources().generic(), 1000);
        h.assertTrue(p.isAlive(), "set stage V: alive");
        GearScoreTests.near(h, p.getMaxHealth() * 0.3, p.getHealth(), 1e-3, "30 % of max health");
        h.assertTrue(p.isInvulnerableTo(p.damageSources().generic()), "intangible");
        h.assertFalse(p.isInvulnerableTo(p.damageSources().genericKill()), "but not to what bypasses invulnerability");
        CoreTests.eq(h, when, persisted(p).getLong(VoidAbilities.SHROUD_KEY), "the time kept in its persisted data (a death keeps it too)");
        h.assertFalse(p.getPersistentData().contains(VoidAbilities.SHROUD_KEY), "not at the persistent data's top level (a death would lose it)");
        CompoundTag saved = new CompoundTag();
        p.saveWithoutId(saved);
        CoreTests.eq(h, when, saved.getCompound("NeoForgeData").getCompound(Player.PERSISTED_NBT_TAG).getLong(VoidAbilities.SHROUD_KEY),
                "saved with the player: a logout keeps it");
        wearVoid(killed, 5);
        killed.hurt(killed.damageSources().genericKill(), Float.MAX_VALUE);
        h.assertTrue(killed.isDeadOrDying(), "/kill is never undone");
        h.runAfterDelay(VoidAbilities.SHROUD_TICKS + 1, () -> {
            h.assertFalse(p.isInvulnerableTo(p.damageSources().generic()), "3 s later: tangible again");
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().generic(), 1000);
            h.assertTrue(p.isDeadOrDying(), "a second death within 5 minutes is a death");
            CoreTests.removePlayers(h, p, four, killed);
            h.succeed();
        });
    }

    /** Decision C.8: a held totem fires first (vanilla's order) and the Shroud stays ready for the next death. */
    @GameTest(template = CoreTests.FLOOR, batch = VOID)
    public static void voidShroudLetsTheTotemGoFirst(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        try {
            Bosses2Tests.hurtable(p);
            wearVoid(p, 5);
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
            p.hurt(p.damageSources().generic(), 1000);
            h.assertTrue(p.isAlive() && p.getOffhandItem().isEmpty(), "the totem saved it");
            h.assertFalse(persisted(p).contains(VoidAbilities.SHROUD_KEY), "the Shroud was not used");
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().generic(), 1000);
            h.assertTrue(p.isAlive() && persisted(p).contains(VoidAbilities.SHROUD_KEY), "the next death: the Shroud");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Decision C.8 in a Trial run: the Shroud's player stays in the run with everything; nothing is stashed, also a server
     * tick later (the Trial's rescue of undone deaths, rescueUndoneDeaths, has nothing to do).
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID_RUN, timeoutTicks = 100)
    public static void voidShroudKeepsAPlayerInTheirRun(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        Bosses2Tests.hurtable(p);
        TrialRun run = TrialRuleTests.runWithFriend(h, altar, p, friend, TrialTestKit.K_C1_SHROUD_RUN);
        wearVoid(p, 5);
        p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        p.hurt(p.damageSources().generic(), 1000);
        h.assertTrue(p.isAlive(), "the Shroud undid the death");
        h.assertTrue(persisted(p).contains(VoidAbilities.SHROUD_KEY), "the Shroud took it");
        h.assertTrue(run.isActive(p.getUUID()), "still in the run");
        h.assertTrue(p.getInventory().getItem(0).is(Items.DIAMOND_SWORD) && !p.hasData(TrialStash.TYPE), "nothing stashed, the sword in hand");
        long t0 = h.getLevel().getGameTime();
        h.succeedWhen(() -> {
            h.assertTrue(h.getLevel().getGameTime() > t0, "a server tick later");
            h.assertTrue(run.isActive(p.getUUID()) && p.getInventory().getItem(0).is(Items.DIAMOND_SWORD) && !p.hasData(TrialStash.TYPE),
                    "still in the run, nothing moved or stashed");
        });
    }
}
```

The run test leaves its players and run to `TrialTestKit`'s cleanup, as `TrialRuleTests.deathAnotherListenerCancelsLosesNothing` does (check that test's end and copy what it calls if it removes anything itself).

Run: `./gradlew runGameTestServer -PtestOnly='^c1_void(_run)?:'`
Expected: compile errors: `VoidAbilities.riftAt`, `RIFT_TICKS`, `SHROUD_KEY`, `SHROUD_TICKS` do not exist.

- [ ] **Step 2: The rift and the Shroud**

In `src/main/java/com/celestialascent/abyss/VoidAbilities.java` (Edit tool, CRLF):

1. Add the imports `com.celestialascent.CelestialAscent`, `com.celestialascent.armor.AbilityTargets`, `com.celestialascent.armor.ArmorSets`, `com.celestialascent.armor.ArmorStages`, `com.celestialascent.armor.PlayerFx`, `com.celestialascent.armor.SetId`, `com.celestialascent.boss.SafePush`, `com.celestialascent.core.Fx2`, `net.minecraft.nbt.CompoundTag`, `net.minecraft.world.entity.LivingEntity`, `net.minecraft.world.entity.player.Player`, `net.neoforged.bus.api.EventPriority`, `net.neoforged.bus.api.SubscribeEvent`, `net.neoforged.fml.common.EventBusSubscriber`, `net.neoforged.neoforge.event.entity.living.LivingDeathEvent`, `org.jetbrains.annotations.Nullable`. Annotate the class `@EventBusSubscriber(modid = CelestialAscent.MODID)` and add to its javadoc: ` At set stage IV the dash leaves a rift that pulls monsters in (Void Rift); at V a death becomes 3 s of intangibility (Void Shroud), once every 5 minutes.`
2. After `DASH_FLOOR`/`dashCooldown` (Task 3) add:

```java
    /** Void Rift (set stage IV): its life (ticks), reach and pull a tick. */
    public static final int RIFT_TICKS = 40;
    public static final double RIFT_RADIUS = 5, RIFT_PULL = 0.15;
    /** Void Shroud (set stage V): the health it leaves (share of max), its intangibility and cooldown (ticks: 5 minutes). */
    public static final float SHROUD_HEALTH = 0.3f;
    public static final int SHROUD_TICKS = 60, SHROUD_COOLDOWN = 6000;
    /**
     * The key of the game time of a player's last Shroud, in its persisted data (Player.PERSISTED_NBT_TAG inside the
     * persistent data): saved with the player and copied to the respawned one, so a logout, a restart and a death all keep it.
     */
    public static final String SHROUD_KEY = CelestialAscent.MODID + ":void_shroud";
    private static final int VOID_COLOR = 0x8A2BE2;

    private record Rift(ResourceKey<Level> level, Vec3 at, long until) {}

    /** Each player's open rift (one at a time: a new dash moves it). */
    private static final Map<UUID, Rift> RIFTS = new HashMap<>();
    /** Each Shrouded player's intangibility, until (game time). */
    private static final Map<UUID, Long> SHROUDED = new HashMap<>();

    /** The spot of the player's open rift, or null. */
    public static @Nullable Vec3 riftAt(ServerPlayer p) {
        Rift r = RIFTS.get(p.getUUID());
        return r == null || r.until() <= p.level().getGameTime() || r.level() != p.level().dimension() ? null : r.at();
    }
```

3. In `tick`, add at its start:

```java
        Rift rift = RIFTS.get(p.getUUID());
        if (rift != null) {
            if (rift.until() <= p.level().getGameTime() || rift.level() != p.level().dimension()) RIFTS.remove(p.getUUID());
            else pull(p, rift.at());
        }
```

   and add after `tick`:

```java
    /** The rift's pull: each monster within {@link #RIFT_RADIUS} of its spot, never a boss, drawn {@link #RIFT_PULL} toward it, made safe. */
    private static void pull(ServerPlayer p, Vec3 at) {
        for (LivingEntity e : AbilityTargets.monstersNear(p, at, RIFT_RADIUS)) {
            if (AbilityTargets.boss(e)) continue;
            Vec3 to = new Vec3(at.x - e.getX(), 0, at.z - e.getZ());
            if (to.lengthSqr() < 0.36) continue;
            Vec3 v = SafePush.of(e, to.normalize().scale(RIFT_PULL));
            e.push(v.x, v.y, v.z);
            e.hurtMarked = true;
        }
    }
```

4. In `onKey`, after `invulnerableUntil.put(p.getUUID(), now + DASH_INVULNERABLE);` add:

```java
        // Set stage IV of a worn Void set: the dash leaves a rift where it started (never an Ascendant wearer's).
        if (stage >= 4 && ArmorSets.fullSet(p) == SetId.VOID) {
            RIFTS.put(p.getUUID(), new Rift(p.level().dimension(), p.position(), now + RIFT_TICKS));
            PlayerFx.send(p, Fx2.volume(p.position(), 1.2, 2.4, RIFT_TICKS).material(Fx2.Material.VOID).color(VOID_COLOR).with(Fx2.VORTEX));
            PlayerFx.send(p, Fx2.pool(p.position(), RIFT_RADIUS, RIFT_TICKS).inner(RIFT_RADIUS - 0.8).material(Fx2.Material.NEBULA).color(VOID_COLOR));
        }
```

5. Replace `invulnerableTo` by:

```java
    /**
     * Invulnerable for a moment after the dash, as vanilla's invulnerability is: to everything but what bypasses it (falling
     * out of the world, {@code /kill}) and a creative player's hits; and so for 3 s after a Void Shroud.
     */
    @Override
    public boolean invulnerableTo(ServerPlayer p, DamageSource source) {
        long now = p.level().getGameTime();
        boolean dash = now < invulnerableUntil.getOrDefault(p.getUUID(), 0L), shroud = now < SHROUDED.getOrDefault(p.getUUID(), 0L);
        return (dash || shroud) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !source.isCreativePlayer();
    }

    /**
     * Void Shroud: at set stage V of a worn Void set, a death (not by damage that bypasses invulnerability, and only once a
     * held totem has had its turn: vanilla checks it before the death) becomes {@link #SHROUD_HEALTH} of max health and
     * {@link #SHROUD_TICKS} of intangibility ({@link #invulnerableTo}), once every {@link #SHROUD_COOLDOWN} ticks, the time
     * kept in the player's persisted data ({@link #SHROUD_KEY}). HIGH: before the Trial's own listener (LOWEST, which skips
     * a cancelled death), so a player in a run stays in it with everything.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void shroud(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (ArmorSets.fullSet(p) != SetId.VOID || ArmorStages.setStage(p) < 5) return;
        long now = p.level().getGameTime();
        // The persisted part of the player's data, which NeoForge copies to the respawned player (ServerPlayer.restoreFrom).
        CompoundTag data = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (data.contains(SHROUD_KEY)) {
            long since = now - data.getLong(SHROUD_KEY);
            if (since >= 0 && since < SHROUD_COOLDOWN) return;
        }
        data.putLong(SHROUD_KEY, now);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, data);
        e.setCanceled(true);
        p.setHealth(p.getMaxHealth() * SHROUD_HEALTH);
        SHROUDED.put(p.getUUID(), now + SHROUD_TICKS);
        PlayerFx.send(p, Fx2.dome(p.position().add(0, 0.1, 0), 1.6, SHROUD_TICKS).material(Fx2.Material.VOID).color(VOID_COLOR));
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 0.4f);
    }
```

- [ ] **Step 3: Run the tests**

Run: `./gradlew runGameTestServer -PtestOnly='^c1_void(_run)?:|^b2b_death_|:voiddashleavesnostaledamage$'`
Expected: `All 17 required tests passed :)`: the 4 new ones, B2b's twelve death tests (the `b2b_death_*` batches, two of them in `b2b_death_keep_rule`), and `voidDashLeavesNoStaleDamage`.

- [ ] **Step 4: Mutation checks**

1. In `shroud`, comment out `e.setCanceled(true);`. Run `^c1_void_run:`. Expected: FAIL, `still in the run` (the death goes on: the Trial's LOWEST listener stashes the player and takes it out of the run; the health the Shroud set keeps it alive). Restore. (LOWEST is no usable mutation: at one priority the order is registration order, and `VoidAbilities` registers before `TrialEvents`, so the Shroud would most likely still come first.)
2. In `shroud`, drop the `BYPASSES_INVULNERABILITY` check. Run `^c1_void:voidshroudcheats`. Expected: FAIL, `/kill is never undone`. Restore.
3. In `shroud`, drop the cooldown check. Run `^c1_void:voidshroudcheats`. Expected: FAIL, `a second death within 5 minutes is a death`. Restore.
4. In `pull`, drop `if (AbilityTargets.boss(e)) continue;`. Run `^c1_void:voidrift`. Expected: FAIL, `a boss is never pulled`. Restore.
5. In `onKey`, drop `&& ArmorSets.fullSet(p) == SetId.VOID`. Run `^c1_void:voidrift`. Expected: FAIL, `an Ascendant wearer's dash leaves no rift (amendment 2)`. Restore.
6. In `shroud`, keep the time at the persistent data's top level (`CompoundTag data = p.getPersistentData();`, and drop the `put`). Run `^c1_void:voidshroudcheats`. Expected: FAIL, `the time kept in its persisted data (a death keeps it too)`. Restore.
7. In `voidShroudCheatsDeathOnceInFiveMinutes`, drop `Bosses2Tests.hurtable(four);` for one run. Expected: FAIL, `set stage IV: a death` (the fresh player refuses the hit). Restore.

- [ ] **Step 5: The full suite**

Run: `./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t10/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t10/suite.log`
Expected: `All 1953 required tests passed :)`.

- [ ] **Step 6: The tree; Encodings check** (header), with `t10`.

Run: `git status --short`
Expected: exactly ` M src/main/java/com/celestialascent/abyss/VoidAbilities.java`, ` M src/main/java/com/celestialascent/test/TrialTestKit.java`, `?? src/main/java/com/celestialascent/test/VoidStageTests.java`.

- [ ] **Step 7: Commit**

Message file `S\t10\msg.txt`:

```
C1 Task 10: Void Rift and Void Shroud

Set stage IV: the dash leaves a rift at its start for 2 s that pulls
non-boss monsters within 5 blocks in (SafePush), drawn as a void
vortex. Set stage V: a death (not /kill, after a held totem) becomes
30 % of max health and 3 s of intangibility through the dash's
invulnerableTo, once every 5 minutes, the time in the player's
persisted data (logout, restart and death keep it); at HIGH, so a
player in a Trial run stays in it with everything. Both only for a worn
Void set.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/abyss/VoidAbilities.java src/main/java/com/celestialascent/test/TrialTestKit.java src/main/java/com/celestialascent/test/VoidStageTests.java && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t10/msg.txt`

---

### Task 11: Ascendant IV and V: Crown and Four Seals

**Spec:** §2.2 (Crown at set stage IV: allied players within 8 blocks deal +10 % damage; Four Seals at V: four realm seals orbit you, like the First Ascendant's; each absorbs one hit and recharges in 30 s), the limits (the seals absorb a hit only up to the one-shot cap a boss's hit already has). **Decisions:** amendment 2 (the Ascendant gets only these two), C.5 (Crown's +10 % through `BossCounters.bossHit`, under the cap, for the allies' hits, not the wearer's), C.9 (no `RealmSeal` entity: a state per player plus visuals; each seal absorbs one hit in a `LivingIncomingDamageEvent` listener at LOW, after the one-shot cap at HIGH, at most `capOf(rowOf(src))` for a boss-side hit and the whole hit otherwise, by lowering the amount, never cancelling; each recharges 30 s after it is spent; a test pins whether a 0-amount hit still knocks back). **Adaptations:** A17 (the seals the client draws come from a synced attachment, `celestialascent:four_seals`, a 4-bit mask of the ready seals; a render layer on the player draws each as its realm's lit Zenith lamp orbiting the chest, as `RealmSealRenderer` draws a seal; a spent seal flashes through `PlayerFx`), A18 (Crown: any damage another player deals while within 8 blocks of a worn Ascendant set at set stage IV or more, except damage that bypasses invulnerability and except on players; it does not stack with a second wearer; on a mod boss inside `bossHit`, on anything else in a NORMAL `LivingIncomingDamageEvent` listener; a boosted hit sends a small gold spark at its target through `PlayerFx`, at most once a second per ally: the coordinator's answer Q4).

**The Crown's spark** is drawn at the struck target but goes out under the wearer (the owner entity of its `PlayerFx.send`): the wearer and every player who sees the wearer, the ally among them, get it. Not under the target: the client keys effects by owner entity and id (`FxStore`), and a boss's own effects (`BossFx`, its own id counter) are keyed by the boss, so a spark under a boss could replace one of them; not under the ally: a fake player (the showcase's) is tracked by nobody. The gap is kept per ally (`LAST_SPARK`). It is sent from the one NORMAL listener for every victim: a mod boss's factor is applied inside its hurt (`bossHit`), so the listener only sparks there; `crownFactor` itself stays a pure query (`BossCounters.bossHit` is asked as one by `WeaponShowcase` and tests), and `crownWearer` says whose Crown a hit takes.

**The seals' attachment exists only while seals are ready** (the coordinator's decision R4): `syncSeals` removes it at mask 0 and `onUnequip` removes it. NeoForge's initial sync (login, respawn, a change of dimension: `AttachmentSync.syncInitialAttachments`) sends every synced attachment a player holds without asking the sync predicate, and a connection without NeoForge's attachment channel (a GameTest player's) throws on that packet; `getData` would store the default and so give every Ascendant wearer the attachment. The tests read it with `getExistingData(...).orElse(0)`.

**The 0-amount knockback** (decision C.9, checked in NeoForge 21.1.219's `LivingEntity.hurt`): the incoming-damage event lowers the container's amount; `hurt` then still marks the hit, plays it and calls `knockback(0.4, ...)` unless the source is `NO_KNOCKBACK`: vanilla's path runs on for a 0-amount hit. A full Ascendant set's own knockback resistance (0.5 a piece, capped at 1) takes that knockback in play. The test pins both: a mock player never ticks, so its armour's attributes are on only after `BenchGear.applyEquipment`; before it the absorbed blow knocks it back, after it nothing does.

Every test here that hurts a player calls `Bosses2Tests.hurtable(p)` first (header).

**Files:**
- Modify: `src/main/java/com/celestialascent/abyss/AscendantAbilities.java` (CRLF: `@EventBusSubscriber`, `FOUR_SEALS`, the seals' listener and tick, `crownFactor`, the Crown's listener, `onUnequip`)
- Modify: `src/main/java/com/celestialascent/weapons/BossCounters.java` (CRLF: `bossHit` multiplies by the Crown)
- Create: `src/main/java/com/celestialascent/client/FourSealsLayer.java` (LF)
- Modify: `src/main/java/com/celestialascent/client/ContentClient.java` (CRLF: the layer on both player renderers; shared)
- Test: `src/main/java/com/celestialascent/test/AscendantStageTests.java` (new, LF, batches `c1_crown`, `c1_crown_cap` (one test each: a Crown wearer's aura must not reach another test's players) and `c1_seals` (3 tests))

- [ ] **Step 1: The failing tests**

Create `src/main/java/com/celestialascent/test/AscendantStageTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.AscendantAbilities;
import com.celestialascent.abyss.VoidAbilities;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.boss.ascension.OneShotCap;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.core.Fx2;
import com.celestialascent.empire.Afterimage;
import com.celestialascent.empire.AlliedSentinel;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.titans.TitanAbilities;
import com.celestialascent.weapons.BossCounters;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Ascendant set's stage IV and V abilities (spec §2.2): the Crown and the Four Seals, and only these (amendment 2). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendantStageTests {
    private AscendantStageTests() {}

    static final String CROWN = "c1_crown", CROWN_CAP = "c1_crown_cap", SEALS = "c1_seals";

    static void tick(ServerPlayer p) {
        ArmorSets.onTick(new PlayerTickEvent.Post(p));
    }

    static Zombie zombie(GameTestHelper h, int x, int z) {
        Zombie z1 = h.spawn(EntityType.ZOMBIE, new BlockPos(x, 2, z));
        z1.setNoAi(true);
        return z1;
    }

    /**
     * Crown (set stage IV): another player within 8 blocks of the wearer deals +10 % (11 for 10, as magic past armour), and
     * the boosted hit sparks at its target, at most once a second per ally (the coordinator's answer Q4); the wearer's own
     * hits stay 10; a player 9 blocks off gets nothing; set stage III has no Crown and no spark.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CROWN)
    public static void crownBoostsOtherPlayersNotTheWearer(GameTestHelper h) {
        ServerPlayer wearer = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer ally = Bosses2Tests.survivalPlayer(h, new Vec3(9.5, 2, 4.5));
        ServerPlayer far = Bosses2Tests.survivalPlayer(h, new Vec3(13.5, 2, 4.5));
        Zombie a = zombie(h, 9, 8), b = zombie(h, 4, 8), c = zombie(h, 13, 8), d = zombie(h, 9, 12), e = zombie(h, 4, 12);
        try {
            TitanStageTests.wearAscendant(wearer, 3);
            ArmorSets.syncBonuses(wearer);
            int sparks = PlayerFx.sentBy(wearer).size();
            d.hurt(ally.damageSources().indirectMagic(ally, ally), 10);
            GearScoreTests.near(h, 10, d.getHealth(), 1e-4, "set stage III: no Crown");
            CoreTests.eq(h, sparks, PlayerFx.sentBy(wearer).size(), "no Crown, no spark");
            TitanStageTests.wearAscendant(wearer, 4);
            a.hurt(ally.damageSources().indirectMagic(ally, ally), 10);
            GearScoreTests.near(h, 9, a.getHealth(), 1e-4, "an ally within 8 blocks: 11");
            CoreTests.eq(h, sparks + 1, PlayerFx.sentBy(wearer).size(), "the boosted hit's spark, under the wearer (a mock player has no channel: logged, nothing thrown)");
            e.hurt(ally.damageSources().indirectMagic(ally, ally), 10);
            GearScoreTests.near(h, 9, e.getHealth(), 1e-4, "boosted again");
            CoreTests.eq(h, sparks + 1, PlayerFx.sentBy(wearer).size(), "at most one spark a second per ally");
            b.hurt(wearer.damageSources().indirectMagic(wearer, wearer), 10);
            GearScoreTests.near(h, 10, b.getHealth(), 1e-4, "the wearer's own hit: 10");
            c.hurt(far.damageSources().indirectMagic(far, far), 10);
            GearScoreTests.near(h, 10, c.getHealth(), 1e-4, "9 blocks off: 10");
        } finally {
            CoreTests.removePlayers(h, wearer, ally, far);
            a.discard();
            b.discard();
            c.discard();
            d.discard();
            e.discard();
        }
        h.succeed();
    }

    /** Decision C.5: on a mod boss the Crown is part of bossHit, before the 8 % cap: an ally's blow is x1.1 there, and capped after. */
    @GameTest(template = CoreTests.FLOOR, batch = CROWN_CAP)
    public static void crownStaysUnderTheBossCap(GameTestHelper h) {
        ServerPlayer wearer = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer ally = Bosses2Tests.survivalPlayer(h, new Vec3(6.5, 2, 4.5));
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(8, 2, 10));
        try {
            boss.setNoAi(true);
            boss.skipIntro();
            TitanStageTests.wearAscendant(wearer, 4);
            GearScoreTests.near(h, 1.1, BossCounters.bossHit(boss, ally.damageSources().indirectMagic(ally, ally)), 1e-6, "the ally's hit x1.1 in bossHit");
            GearScoreTests.near(h, 1.0, BossCounters.bossHit(boss, wearer.damageSources().indirectMagic(wearer, wearer)), 1e-6, "the wearer's x1");
            float before = boss.getHealth();
            boss.hurt(ally.damageSources().indirectMagic(ally, ally), 100_000);
            h.assertTrue(before - boss.getHealth() <= boss.getMaxHealth() * 0.08f + 1e-2, "and the 8 % cap after it");
        } finally {
            CoreTests.cleanUp(h, boss, wearer);
            CoreTests.removePlayers(h, ally);
        }
        h.succeed();
    }

    /**
     * Four Seals (set stage V): four hits absorbed whole (a boss's capped one too, up to its cap), the fifth lands. Decision
     * C.9's pin: vanilla's hurt path runs on for a hit a seal takes whole, so it knocks back while the armour's attributes
     * are not on (a mock player never ticks); once they are (as a real tick applies them), the full set's knockback
     * resistance takes it all.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SEALS)
    public static void fourSealsAbsorbHits(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Zombie zombie = zombie(h, 6, 8);
        SentinelConstruct boss = Empire.SENTINEL.get().create(h.getLevel());
        try {
            Bosses2Tests.hurtable(p);
            BossReference.Row row = BossReference.row("sentinel_construct");
            GearScoreTests.near(h, OneShotCap.capOf(row), AscendantAbilities.absorbs(p.damageSources().mobAttack(boss), 1e6f), 1e-3, "a boss's hit: at most its cap");
            GearScoreTests.near(h, 1e6, AscendantAbilities.absorbs(p.damageSources().mobAttack(zombie), 1e6f), 1e-3, "any other: the whole hit");
            TitanStageTests.wearAscendant(p, 5);
            ArmorSets.syncBonuses(p);
            float full = p.getHealth();
            p.setDeltaMovement(Vec3.ZERO);
            p.hurt(p.damageSources().mobAttack(zombie), 5);
            CoreTests.eq(h, full, p.getHealth(), "the first seal took the zombie's blow");
            h.assertTrue(p.getDeltaMovement().horizontalDistance() > 0.05,
                    "vanilla's path runs on: the armour's attributes not applied, the absorbed blow still knocks back: " + p.getDeltaMovement());
            BenchGear.applyEquipment(p); // the armour's own attributes, as a real tick applies them
            p.setDeltaMovement(Vec3.ZERO);
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(zombie), 5);
            CoreTests.eq(h, full, p.getHealth(), "the second seal took the next blow");
            h.assertTrue(p.getDeltaMovement().horizontalDistance() < 1e-6, "in play the full set's knockback resistance takes it all: " + p.getDeltaMovement());
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(zombie), 5);
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(boss), 1000);
            CoreTests.eq(h, full, p.getHealth(), "the fourth took a boss's blow, capped first and then whole");
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(zombie), 5);
            h.assertTrue(p.getHealth() < full, "the fifth hit lands");
        } finally {
            CoreTests.removePlayers(h, p);
            zombie.discard();
            boss.discard();
        }
        h.succeed();
    }

    /** The synced mask of a player's ready seals, 0 when the player holds no attachment (it exists only while seals are ready). */
    static int seals(ServerPlayer p) {
        return p.getExistingData(AscendantAbilities.FOUR_SEALS).orElse(0);
    }

    /**
     * Each seal recharges 30 s after it was spent; the synced mask shows the ready ones; off with the set, and then the
     * player holds no attachment at all (the coordinator's decision R4: NeoForge's initial sync sends whatever a player holds).
     */
    @GameTest(template = CoreTests.FLOOR, batch = SEALS, timeoutTicks = 700)
    public static void fourSealsRechargeAndShow(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Bosses2Tests.hurtable(p);
        Zombie zombie = zombie(h, 6, 8);
        TitanStageTests.wearAscendant(p, 4);
        tick(p);
        h.assertFalse(p.hasData(AscendantAbilities.FOUR_SEALS), "set stage IV: no seals, no attachment");
        TitanStageTests.wearAscendant(p, 5);
        tick(p);
        CoreTests.eq(h, 0b1111, seals(p), "four seals ready");
        p.hurt(p.damageSources().mobAttack(zombie), 5);
        CoreTests.eq(h, 0b1110, seals(p), "the first spent");
        CoreTests.eq(h, 600, AscendantAbilities.SEAL_RECHARGE, "30 s");
        h.runAfterDelay(AscendantAbilities.SEAL_RECHARGE + 1, () -> {
            tick(p);
            CoreTests.eq(h, 0b1111, seals(p), "back after 30 s");
            p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            tick(p);
            CoreTests.eq(h, 0, seals(p), "no full set: no seals");
            h.assertFalse(p.hasData(AscendantAbilities.FOUR_SEALS), "and no attachment left");
            CoreTests.removePlayers(h, p);
            zombie.discard();
            h.succeed();
        });
    }

    /**
     * Amendment 2: an Ascendant wearer at set stage V has the Crown and the seals but none of the lower sets' stage IV/V
     * abilities: a sprinting landing does nothing (no Titan Stride), G toggles night vision (no Primal Force, no Imperial
     * Command), H blinks (no Supernova, no Afterimage), sneak + H dashes (no rift). The near zombie (2 blocks off, inside
     * the stride's 3) is checked before any H, whose stage III blink shockwave may strike it; the far one (5 blocks off:
     * outside the shockwave's 3 and the dash's reach, inside Primal Force's and the Supernova's 6) after.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SEALS)
    public static void anAscendantWearerGetsOnlyItsOwn(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Zombie near = zombie(h, 6, 8), far = zombie(h, 3, 8);
        try {
            TitanStageTests.wearAscendant(p, 5);
            ArmorSets.syncBonuses(p);
            // An Ascendant wearer flies (the set's creative flight): vanilla sends a flier's landing no LivingFallEvent, so the stride's gate is asked directly.
            p.setSprinting(true);
            TitanAbilities.onLand(new LivingFallEvent(p, 1.25f, 1f));
            ArmorSets.onKey(p, 1); // G: night vision
            CoreTests.eq(h, 20f, near.getHealth(), "no Titan Stride, no Primal Force");
            CoreTests.eq(h, 20f, far.getHealth(), "no Primal Force");
            h.assertTrue(h.getLevel().getEntitiesOfClass(AlliedSentinel.class, new AABB(p.blockPosition()).inflate(16)).isEmpty(), "no Imperial Command");
            int fx = PlayerFx.sentBy(p).size();
            p.setXRot(90);
            ArmorSets.onKey(p, 0); // H: the blink (its stage III shockwave may strike the near zombie)
            p.setShiftKeyDown(true);
            ArmorSets.onKey(p, 0); // sneak + H: the dash
            p.setShiftKeyDown(false);
            CoreTests.eq(h, 20f, far.getHealth(), "no Supernova");
            h.assertFalse(PlayerFx.sentBy(p).subList(fx, PlayerFx.sentBy(p).size()).stream().anyMatch(s -> s.spec().kind() == Fx2.Kind.DOME), "no Supernova's dome");
            h.assertTrue(VoidAbilities.riftAt(p) == null, "no Void Rift");
            h.assertTrue(h.getLevel().getEntitiesOfClass(Afterimage.class, new AABB(p.blockPosition()).inflate(16)).isEmpty(), "no Afterimage");
        } finally {
            CoreTests.removePlayers(h, p);
            near.discard();
            far.discard();
        }
        h.succeed();
    }
}
```

Run: `./gradlew runGameTestServer -PtestOnly='^c1_(crown|crown_cap|seals):'`
Expected: compile errors: `AscendantAbilities.absorbs`, `FOUR_SEALS`, `SEAL_RECHARGE` do not exist.

- [ ] **Step 2: The Crown and the seals in `AscendantAbilities`**

In `src/main/java/com/celestialascent/abyss/AscendantAbilities.java` (Edit tool, CRLF):

1. Add the imports `com.celestialascent.CelestialAscent`, `com.celestialascent.armor.ArmorSets`, `com.celestialascent.armor.ArmorStages`, `com.celestialascent.armor.PlayerFx`, `com.celestialascent.armor.SetId`, `com.celestialascent.boss.CelestialBoss`, `com.celestialascent.boss.ascension.OneShotCap`, `com.celestialascent.boss.difficulty.BossReference`, `com.celestialascent.core.CAReg`, `com.celestialascent.core.Fx2`, `net.minecraft.network.codec.ByteBufCodecs`, `net.minecraft.world.entity.player.Player`, `net.neoforged.bus.api.EventPriority`, `net.neoforged.bus.api.SubscribeEvent`, `net.neoforged.fml.common.EventBusSubscriber`, `net.neoforged.neoforge.attachment.AttachmentType`, `org.jetbrains.annotations.Nullable`, `java.util.Arrays`, `java.util.HashMap`, `java.util.UUID`, `java.util.function.Supplier`. Annotate the class `@EventBusSubscriber(modid = CelestialAscent.MODID)` and add to its javadoc: ` Its own stage IV and V abilities: the Crown (other players near the wearer deal +10 %) and the Four Seals (four hits absorbed, each seal back 30 s after); the lower sets' stage IV and V abilities never reach it (they check the worn set).`
2. Before the `titan` field add:

```java
    /** Crown (set stage IV): its reach and factor. */
    public static final double CROWN_RADIUS = 8;
    public static final float CROWN_FACTOR = 1.1f;
    /** The Crown's spark on a boosted hit: at most one per ally every this many ticks, and its colour. */
    public static final int SPARK_GAP = 20;
    private static final int SPARK_COLOR = 0xFFD24A;
    private static final Map<UUID, Long> LAST_SPARK = new HashMap<>();
    /** Four Seals (set stage V): each seal's recharge after it is spent (ticks: 30 s). */
    public static final int SEAL_RECHARGE = 600;
    private static final int SEAL_COLOR = 0xFFF2C0;
    /**
     * The ready seals of a player, a bit each (realms ELEMENTS, ENDER, STARS, VOID: bits 0 to 3), synced to the players who see
     * it (client.FourSealsLayer draws them); not saved: the server's state is {@link #SPENT}. A player holds it only while it
     * has ready seals ({@link #syncSeals} removes it at 0, {@link #onUnequip} too): NeoForge's initial sync (login, respawn,
     * a change of dimension) sends every synced attachment a player holds without asking {@link #seesSeals}.
     */
    public static final Supplier<AttachmentType<Integer>> FOUR_SEALS = CAReg.ATTACHMENTS.register("four_seals",
            () -> AttachmentType.builder(() -> 0).sync(AscendantAbilities::seesSeals, ByteBufCodecs.VAR_INT).build());

    /**
     * To whom the seals sync: every player whose connection has NeoForge's attachment channel (a real client). A connection
     * without it (the GameTests' players) would make NeoForge's send throw ("may not be sent to the client"). It covers
     * updates only: NeoForge's initial sync (login, respawn, a change of dimension) sends every synced attachment a player
     * holds without asking, so a GameTest player holds this one only while it has ready seals.
     */
    private static boolean seesSeals(net.neoforged.neoforge.attachment.IAttachmentHolder holder, ServerPlayer to) {
        return to.connection != null && to.connection.hasChannel(net.neoforged.neoforge.network.payload.SyncAttachmentsPayload.TYPE);
    }
    /** When each of a player's four seals was spent (game time), or Long.MIN_VALUE while ready. */
    private static final Map<UUID, long[]> SPENT = new HashMap<>();
```

3. In `tick`, after `for (ArmorAbility a : parts) a.tick(p);` add `        syncSeals(p);`, and in `onUnequip` add `        p.removeData(FOUR_SEALS);`.
4. Add before `onHurt`:

```java
    // ------------------------------------------------------------------ Four Seals (set stage V)

    private static long[] spent(ServerPlayer p) {
        return SPENT.computeIfAbsent(p.getUUID(), u -> {
            long[] s = new long[4];
            Arrays.fill(s, Long.MIN_VALUE);
            return s;
        });
    }

    private static boolean ready(long spentAt, long now) {
        return spentAt == Long.MIN_VALUE || now - spentAt >= SEAL_RECHARGE;
    }

    /**
     * The synced mask of ready seals: a bit per ready seal while a worn Ascendant set is at set stage V; no attachment at
     * all at 0 (see {@link #FOUR_SEALS}). Reads with getExistingData: getData would store the default on every wearer.
     */
    static void syncSeals(ServerPlayer p) {
        int mask = 0;
        if (ArmorSets.fullSet(p) == SetId.ASCENDANT && ArmorStages.setStage(p) >= 5) {
            long[] s = spent(p);
            long now = p.level().getGameTime();
            for (int i = 0; i < 4; i++) if (ready(s[i], now)) mask |= 1 << i;
        }
        if (p.getExistingData(FOUR_SEALS).orElse(0) == mask) return;
        if (mask == 0) p.removeData(FOUR_SEALS);
        else p.setData(FOUR_SEALS, mask);
    }

    /** How much of a hit a seal takes: a boss-side hit's at most its one-shot cap (OneShotCap.rowOf, capOf), any other whole. */
    public static float absorbs(DamageSource src, float amount) {
        BossReference.Row row = OneShotCap.rowOf(src);
        return row == null ? amount : Math.min(amount, (float) OneShotCap.capOf(row));
    }

    /**
     * Four Seals: a ready seal takes the hit ({@link #absorbs}) by lowering its amount, never cancelling it; LOW, after the
     * one-shot cap (HIGH) and the player's defences (NORMAL). Damage that bypasses invulnerability passes. The seal is spent
     * and back {@link #SEAL_RECHARGE} ticks later.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void seals(LivingIncomingDamageEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getAmount() <= 0 || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (ArmorSets.fullSet(p) != SetId.ASCENDANT || ArmorStages.setStage(p) < 5) return;
        long now = p.level().getGameTime();
        long[] s = spent(p);
        int seal = -1;
        for (int i = 0; i < 4 && seal < 0; i++) if (ready(s[i], now)) seal = i;
        if (seal < 0) return;
        s[seal] = now;
        e.setAmount(e.getAmount() - absorbs(e.getSource(), e.getAmount()));
        syncSeals(p);
        PlayerFx.send(p, Fx2.dome(p.position().add(0, 1, 0), 1.1, 8).material(Fx2.Material.LIGHT).color(SEAL_COLOR).with(Fx2.FLASH));
    }

    // ------------------------------------------------------------------ Crown (set stage IV)

    /**
     * Whose Crown a hit takes: a player in a worn Ascendant set at set stage IV or more within {@link #CROWN_RADIUS} blocks
     * of the hit's source, the source being another player (the first such wearer: the Crown counts once, however many wear
     * it), else null. Damage that bypasses invulnerability takes none.
     */
    static @Nullable ServerPlayer crownWearer(DamageSource src) {
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !(src.getEntity() instanceof ServerPlayer ally)) return null;
        for (ServerPlayer q : ally.serverLevel().players()) {
            if (q != ally && q.isAlive() && q.distanceToSqr(ally) <= CROWN_RADIUS * CROWN_RADIUS
                    && ArmorSets.fullSet(q) == SetId.ASCENDANT && ArmorStages.setStage(q) >= 4) return q;
        }
        return null;
    }

    /**
     * The Crown's factor on a hit: {@link #CROWN_FACTOR} when it takes a wearer's Crown ({@link #crownWearer}), else 1.
     * weapons.BossCounters.bossHit multiplies a mod boss's hit by it before the boss's 8 % cap; {@link #crown} raises every
     * other victim's but a player's. A pure query: it sends nothing.
     */
    public static float crownFactor(DamageSource src) {
        return crownWearer(src) == null ? 1f : CROWN_FACTOR;
    }

    /**
     * The Crown on everything but a player: a mod boss already took the factor inside its hurt (BossCounters.bossHit, before
     * its 8 % cap), every other victim takes it here; either way the boosted hit sparks ({@link #spark}).
     */
    @SubscribeEvent
    public static void crown(LivingIncomingDamageEvent e) {
        LivingEntity victim = e.getEntity();
        if (victim instanceof Player || victim.level().isClientSide) return;
        ServerPlayer wearer = crownWearer(e.getSource());
        if (wearer == null) return;
        if (!(victim instanceof CelestialBoss)) e.setAmount(e.getAmount() * CROWN_FACTOR);
        if (e.getSource().getEntity() instanceof ServerPlayer ally) spark(wearer, ally, victim);
    }

    /**
     * The Crown's look: a small gold spark at a boosted hit's target, at most once every {@link #SPARK_GAP} ticks per ally.
     * Its owner entity is the wearer, so the wearer and every player who sees the wearer get it; never the target, whose
     * own effects (a boss's) the client keys by that entity too.
     */
    static void spark(ServerPlayer wearer, ServerPlayer ally, LivingEntity target) {
        long now = ally.level().getGameTime();
        if (now - LAST_SPARK.getOrDefault(ally.getUUID(), -1000L) < SPARK_GAP) return;
        LAST_SPARK.put(ally.getUUID(), now);
        PlayerFx.send(wearer, Fx2.dome(target.position().add(0, target.getBbHeight() * 0.6, 0), 0.5, 8)
                .material(Fx2.Material.LIGHT).color(SPARK_COLOR).with(Fx2.FLASH));
    }
```

- [ ] **Step 3: The Crown inside `bossHit`**

In `src/main/java/com/celestialascent/weapons/BossCounters.java` (Edit tool, CRLF), replace

```java
    public static float bossHit(CelestialBoss boss, DamageSource src) {
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return 1f;
        ItemStack weapon = meleeWeapon(src);
        if (weapon.isEmpty()) return 1f;
        float m = multiplier(boss.bossId().getPath(), weapon);
        if (Consumables.oiled(weapon, boss.level().getGameTime())) m *= OIL_BONUS;
        m *= Enchants.stageBreaker(boss, weapon);
        return m;
    }
```

by

```java
    public static float bossHit(CelestialBoss boss, DamageSource src) {
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return 1f;
        // An Ascendant set's Crown (C1): another player near its wearer hits harder, any hit, still under the cap.
        float crown = com.celestialascent.abyss.AscendantAbilities.crownFactor(src);
        ItemStack weapon = meleeWeapon(src);
        if (weapon.isEmpty()) return crown;
        float m = multiplier(boss.bossId().getPath(), weapon);
        if (Consumables.oiled(weapon, boss.level().getGameTime())) m *= OIL_BONUS;
        m *= Enchants.stageBreaker(boss, weapon);
        return m * crown;
    }
```

and add to its javadoc: `, and the Ascendant set's Crown (abyss.AscendantAbilities.crownFactor) on any hit of a player near a wearer`.

- [ ] **Step 4: The seals on the client**

Create `src/main/java/com/celestialascent/client/FourSealsLayer.java`:

```java
package com.celestialascent.client;

import com.celestialascent.abyss.AscendantAbilities;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithBlocks;
import com.celestialascent.zenith.ZenithLampBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Ascendant set's Four Seals (set stage V) on a player: each ready seal (the synced mask
 * abyss.AscendantAbilities.FOUR_SEALS) as its realm's lit Zenith lamp, small, full bright and turning, circling the chest,
 * as the First Ascendant's realm seals are drawn (RealmSealRenderer).
 */
public class FourSealsLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final double ORBIT = 1.1;
    private static final float SIZE = 0.3f;

    public FourSealsLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        int mask = player.getExistingData(AscendantAbilities.FOUR_SEALS).orElse(0);
        if (mask == 0 || player.isInvisible()) return;
        Realm[] realms = Realm.values();
        for (int i = 0; i < 4 && i < realms.length; i++) {
            if ((mask & (1 << i)) == 0) continue;
            BlockState lamp = ZenithBlocks.ZENITH_LAMP.get().defaultBlockState().setValue(ZenithLampBlock.REALM, realms[i]).setValue(ZenithLampBlock.LIT, true);
            double a = Math.toRadians(ageInTicks * 3 + i * 90);
            pose.pushPose();
            // the model's space: y down from about the neck; the chest is a little below it
            pose.translate(Math.cos(a) * ORBIT, 0.35, Math.sin(a) * ORBIT);
            pose.mulPose(Axis.YP.rotationDegrees(ageInTicks * 4f));
            pose.mulPose(Axis.XP.rotationDegrees(25f));
            pose.scale(SIZE, SIZE, SIZE);
            pose.translate(-0.5, -0.5, -0.5);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(lamp, pose, buffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
    }
}
```

In `src/main/java/com/celestialascent/client/ContentClient.java` (Edit tool, CRLF) add after `entityRenderers(...)`:

```java

    /** C1: the Ascendant set's Four Seals on both player models. */
    @SubscribeEvent
    public static void playerLayers(net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers e) {
        for (net.minecraft.client.resources.PlayerSkin.Model skin : e.getSkins()) {
            if (e.getSkin(skin) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer r) r.addLayer(new FourSealsLayer(r));
        }
    }
```

(If `ContentClient` imports `EntityRenderersEvent` already, use the short name. The client side is exercised in Task 21's showcase, not by a GameTest.)

A render layer draws in the model's space, which the player renderer flips (`scale(-1, -1, 1)`): y points down from about the neck, so `0.35` puts the orbit a little below it, at the chest, and each lamp block is drawn upside down (a cube does not mind). Task 21's look checks the orbit's height; if the seals sit at the head or the feet there, that task adjusts the `0.35`.

- [ ] **Step 5: Run the tests**

Run: `./gradlew runGameTestServer -PtestOnly='^c1_(crown|crown_cap|seals|imperial|titan|stellar|void):|^b1_items:'`
Expected: `All 49 required tests passed :)`: the 5 new ones; `c1_imperial` 7, `c1_titan` 3, `c1_stellar` 3 and `c1_void` 3 (the regex leaves out `c1_void_run`); and the `b1_items` batch (28 tests at `fb8621d0`, Task 5 changed some, added none), which calls `bossHit`. The count is a read-off of those batches: if it differs, compare their lines in the log and report the number.

- [ ] **Step 6: Mutation checks**

1. In `crownWearer`, drop `q != ally &&`. Run `^c1_crown:crownboosts`. Expected: FAIL, `the wearer's own hit: 10` (a wearer near itself). Restore.
2. In `BossCounters.bossHit`, return `1f` again for an empty weapon. Run `^c1_crown_cap:crownstays`. Expected: FAIL, `the ally's hit x1.1 in bossHit: expected 1.1 but was 1.0`. Restore.
3. In `absorbs`, return `amount` always. Run `^c1_seals:foursealsabsorb`. Expected: FAIL, `a boss's hit: at most its cap`. Restore.
4. In `seals`, cancel the event instead of lowering it (`e.setCanceled(true)`). Run `^c1_seals:foursealsabsorb`. Expected: FAIL, `vanilla's path runs on: the armour's attributes not applied, the absorbed blow still knocks back` (a cancelled hurt does nothing at all). Restore.
5. In `ready`, write `SEAL_RECHARGE * 2`. Run `^c1_seals:foursealsrecharge`. Expected: FAIL, `back after 30 s: expected 15 but was 14`. Restore.
6. In `spark`, drop the gap check (the `if (now - LAST_SPARK...) return;` line). Run `^c1_crown:`. Expected: FAIL, `at most one spark a second per ally`. Restore.
7. In `crown`, drop the `spark(wearer, ally, victim)` call. Run `^c1_crown:`. Expected: FAIL, `the boosted hit's spark, under the wearer`. Restore.
8. In `syncSeals`, write the old `if (p.getData(FOUR_SEALS) != mask) p.setData(FOUR_SEALS, mask);` for the last three lines. Run `^c1_seals:foursealsrecharge`. Expected: FAIL, `set stage IV: no seals, no attachment` (getData stored the default). Restore.
9. In `anAscendantWearerGetsOnlyItsOwn`, the gates hold the lower sets' abilities off: in `TitanAbilities.onLand` drop the `fullSet` check. Run `^c1_seals:anascendant`. Expected: FAIL, `no Titan Stride, no Primal Force: expected 20.0 but was 18.0`. Restore.

- [ ] **Step 7: The full suite**

Run: `./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t11/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t11/suite.log`
Expected: `All 1958 required tests passed :)`. The Crown changes no hit unless an Ascendant wearer at set stage IV stands near the attacker: no existing test has one.

- [ ] **Step 8: The tree; Encodings check** (header), with `t11`.

Run: `git status --short`
Expected: ` M` for `AscendantAbilities.java`, `ContentClient.java`, `BossCounters.java`; `??` for `client/FourSealsLayer.java`, `test/AscendantStageTests.java`.

- [ ] **Step 9: Commit**

Message file `S\t11\msg.txt`:

```
C1 Task 11: the Crown and the Four Seals

Set stage IV: other players within 8 blocks of a worn Ascendant set
deal +10 % (on a mod boss inside bossHit, under the 8 % cap; elsewhere
at NORMAL; never the wearer's own hits, never stacking); a boosted hit
sends a gold spark at its target (under the wearer), once a second per
ally. Set stage V:
four realm seals, each taking one hit by lowering it (a boss's at most
its one-shot cap) at LOW, back 30 s after; a synced mask (held only
while seals are ready: NeoForge's initial sync asks no predicate) and a
player render layer draw them as orbiting realm lamps. A hit a seal
takes whole runs vanilla's hurt on, its knockback taken by the full
set's own knockback resistance.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add -A src/main/java/com/celestialascent && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t11/msg.txt`

---

## Phase E: the look

### Task 12: Art prep: one copy of the stage helpers, the banded packer, the lit trim, `StageBones` and the previews to stage V, the proof tools

**Spec:** §1.6 (the `stage4_`/`stage5_` bones, `StageBones` learns the prefixes, the art scripts keep stages I–III byte-identical, every other asset proven byte-identical), §6.2 (an art proof). **Decisions:** E.1 (the band approach: I–III packed exactly as today, the IV/V cubes in a band below the old atlas, the new bones after all existing ones; a glowmask the size of its texture), E.2 (the per-set content proof and the byte proof with tools in `tools/art/`), E.3 (`stage_level` fixed once, in `armorlib`, every output proven byte-identical before any new cube), E.4 (`StageBones`, `stage_preview` and the plane scan learn stages 4–5). **Adaptations:** A19 (the stage V glow is the existing `AutoGlowingGeoLayer` and `_glowmask`: stage V parts carry glowing texels, and `mats.edge_glow` gives any material a lit trim for them), A20 (the band always starts below the old atlas, whose height doubles, even where free rows were left inside it: the old region's pixels are then the whole old image), A21 (`StageBones` reads a bone's stage from `Stages.boneStage`; stages IV and V show at once, without a grow-in), A22 (a set's stage sheet grows to five columns only once it has stage IV/V bones; the titan's stage III variant sheet hides them).

The planner ran every script of this task in a scratch copy of `tools/art/armor` and the armour assets at `fb8621d0`: with the move, the banded packer (no IV/V cubes yet: it is `pack()`), the lit trim and the five-column sheets in place, `build_all.py` (assets, every preview, validate) rewrote every file byte-identical, and `validate.py` ended `0 error(s), 0 warning(s)`. The armour build takes about 90 s; the whole regen about 6 minutes.

**Files:**
- Create: `tools/art/proof/hashes.py`, `tools/art/proof/regen_all.sh` (LF)
- Create: `tools/art/armor/stage_proof.py`, `tools/art/armor/plane_scan.py` (LF)
- Modify: `tools/art/armor/armorlib.py`, `armorkit.py`, `mats.py`, `stage_preview.py`, `titan_armor.py`, `imperial_armor.py`, `stellar_armor.py`, `void_armor.py`, `ascendant_armor.py` (CRLF in the working copy: through the patch scripts below, which keep it)
- Modify: `src/main/java/com/celestialascent/evolution/Stages.java` (LF: `boneStage`)
- Modify: `src/main/java/com/celestialascent/client/StageBones.java` (CRLF: `visit`)
- Test: `src/main/java/com/celestialascent/test/ArmorLookTests.java` (new, LF, batch `c1_look`, 2 tests)
- Create (scratch): `S\t12\stage_move.py`, `S\t12\mats_patch.py`, `S\t12\preview_patch.py`

- [ ] **Step 1: The proof tools, and the hashes before anything changes**

Create `tools/art/proof/hashes.py`:

```python
"""C1 art proof (bytes): sha256 of every file under the mod's assets, the generated resources, both boss families'
previews, the armour and weapon previews and the timings, bytes as on disk, sorted by path; one "hash  path" line each.
B3b's E4h hash with C1's three more folders (tools/art/armor/preview, tools/art/preview, src/generated/resources).
Datagen's own cache (src/generated/resources/.cache) is left out: git-ignored and shipped nowhere, it is rewritten with
a new timestamp whenever a provider's output changes, and the outputs it describes are hashed anyway.
python -I tools/art/proof/hashes.py OUT"""
import hashlib
import os
import sys

REPO = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", ".."))
DIRS = [r"src\main\resources\assets\celestialascent", r"src\generated\resources", r"tools\art\bosses\preview",
        r"tools\art\titans\preview", r"tools\art\timings", r"tools\art\armor\preview", r"tools\art\preview"]
out = []
for d in DIRS:
    for root, dirs, files in os.walk(os.path.join(REPO, d)):
        dirs[:] = [x for x in dirs if x != ".cache"]   # datagen's own cache: git-ignored, rewritten when a provider's output changes
        for f in files:
            p = os.path.join(root, f)
            with open(p, "rb") as fh:
                out.append(f"{hashlib.sha256(fh.read()).hexdigest()}  {os.path.relpath(p, REPO)}")
out.sort(key=lambda s: s.split("  ", 1)[1])
with open(sys.argv[1], "w", encoding="utf-8", newline="\n") as fh:
    fh.write("\n".join(out) + "\n")
print(len(out), "files")
```

Create `tools/art/proof/regen_all.sh` (LF):

```bash
#!/bin/bash
# C1 art proof (bytes): regenerates every generated art file. The bosses family (every boss and minion script and the
# stage textures), the titans' build, the armour's build (assets, previews, validate) and the weapon sprites; one
# "exit N" line each (16 when all pass). ./gradlew runData follows it (item models, lang). Run from anywhere.
set -u
ART="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ART/bosses"
for f in sentinel_construct ender_colossus astral_seraph nebula_leviathan sun_herald void_sovereign first_ascendant crystal_warden ember_acolyte riftling shield_drone starling gen_stages; do
  echo "=== $f"
  python -B $f.py 2>&1 | tail -3
  echo "exit ${PIPESTATUS[0]}"
done
cd "$ART/titans"
echo "=== titans build_all --no-preview"
python -B build_all.py --no-preview 2>&1 | tail -4
echo "exit ${PIPESTATUS[0]}"
cd "$ART/armor"
echo "=== armor build_all"
python -B build_all.py 2>&1 | tail -4
echo "exit ${PIPESTATUS[0]}"
cd "$ART"
echo "=== gen_weapons"
python -B gen_weapons.py 2>&1 | tail -2
echo "exit ${PIPESTATUS[0]}"
echo DONE
```

Run (before any other edit of this task): `mkdir -p /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t12 && python -I tools/art/proof/hashes.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t12/before.sha`
Expected: `<n> files`. Then the baseline determinism (art.md §4: never proven for the previews before): `bash tools/art/proof/regen_all.sh > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t12/regen0.log 2>&1; grep -c "exit 0" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t12/regen0.log && ./gradlew runData && python -I tools/art/proof/hashes.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t12/regen0.sha && diff /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t12/before.sha /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t12/regen0.sha && echo IDENTICAL && git status --short -- src tools`
Expected: `16`, then `IDENTICAL`, and the status shows one line, `?? tools/art/proof/` (this task's two new files, an untracked folder shown once). The planner found the armour build and `gen_weapons.py` (with its preview) deterministic in a scratch copy; the bosses' and titans' regen is B3b's, proven there. If anything differs on the unchanged base, stop and report it: the byte proof needs a deterministic baseline.

- [ ] **Step 2: The content proof and the plane scan**

Create `tools/art/armor/stage_proof.py` (the planner ran it in the scratch copy against every set with stage IV/V parts: `STAGE PROOF OK (28 checks)`):

```python
"""Stage I-III proof for the armour sets (C1): what a set's geo, animation, textures and glowmasks show at stages I to III
is exactly what they showed at a base commit, however many stage IV/V parts were added since.

For each set named (default: all five), against `git show <base>:<path>`:
  - geo: the bones named stage4_*/stage5_* removed and texture_height set back to the base's, the JSON equals the base
    geo exactly (as parsed, and as written by armorkit.export_geo: json.dumps(indent=1));
  - animation: those bones' channels removed from every clip, the JSON equals the base animation exactly;
  - every texture and its glowmask (titan: all five themes): the base image's region of the new image, pixel for pixel,
    equals the base image (same width, the new one at least as tall), and the new rows below it are transparent wherever no
    stage IV/V cube's UV footprint lies.
Prints one line per check and "STAGE PROOF OK (<n> checks)"; exits 1 on any failure.

python -I stage_proof.py BASE [set ...]      (run from the repository's root)
"""
import io
import json
import math
import subprocess
import sys

import numpy as np
from PIL import Image

A = "src/main/resources/assets/celestialascent"
SETS = {"titan": ["", "_frost", "_tide", "_storm", "_magma"], "imperial": [""], "stellar": [""], "void": [""],
        "ascendant": [""]}


def late(name):
    return name.startswith("stage4_") or name.startswith("stage5_")


def blob(base, path):
    r = subprocess.run(["git", "show", f"{base}:{path}"], capture_output=True)
    if r.returncode != 0:
        raise SystemExit(f"git show {base}:{path} failed: {r.stderr.decode('utf-8', 'replace').strip()}")
    return r.stdout


def text(data):
    return data.decode("utf-8").replace("\r\n", "\n")


def footprints(geo, tw, th, k):
    """A mask of the texels the stage IV/V cubes' box-UV footprints cover (2 (d + w) by d + h, times the scale k)."""
    mask = np.zeros((th * k, tw * k), dtype=bool)
    for b in geo["bones"]:
        if not late(b["name"]):
            continue
        for c in b.get("cubes", []):
            w, h, d = (math.floor(s + 1e-6) for s in c["size"])
            u, v = c["uv"]
            mask[int(v * k):int((v + d + h) * k), int(u * k):int((u + 2 * (d + w)) * k)] = True
    return mask


def main(argv):
    base, keys = argv[0], argv[1:] or list(SETS)
    fails, checks = [], 0
    for key in keys:
        gpath = f"{A}/geo/item/armor/{key}_armor.geo.json"
        apath = f"{A}/animations/item/armor/{key}_armor.animation.json"
        old_geo_text = text(blob(base, gpath))
        new_geo = json.loads(open(gpath, encoding="utf-8").read())
        old_geo = json.loads(old_geo_text)
        g = new_geo["minecraft:geometry"][0]
        g_old = old_geo["minecraft:geometry"][0]
        tw, th = g["description"]["texture_width"], g["description"]["texture_height"]
        th_old = g_old["description"]["texture_height"]
        stripped = json.loads(json.dumps(new_geo))
        sg = stripped["minecraft:geometry"][0]
        sg["bones"] = [b for b in sg["bones"] if not late(b["name"])]
        sg["description"]["texture_height"] = th_old
        n_late = sum(1 for b in g["bones"] if late(b["name"]))
        ok = stripped == old_geo and json.dumps(stripped, indent=1) == old_geo_text
        checks += 1
        print(f"{key}: geo without its {n_late} stage IV/V bones, height {th} -> {th_old}: {'SAME' if ok else 'DIFF'}")
        if not ok:
            fails.append(f"{key} geo")
        old_anim = json.loads(text(blob(base, apath)))
        new_anim = json.loads(open(apath, encoding="utf-8").read())
        for clip in new_anim.get("animations", {}).values():
            clip["bones"] = {n: v for n, v in clip.get("bones", {}).items() if not late(n)}
        ok = new_anim == old_anim
        checks += 1
        print(f"{key}: animation without the stage IV/V bones: {'SAME' if ok else 'DIFF'}")
        if not ok:
            fails.append(f"{key} animation")
        for var in SETS[key]:
            for suffix in ("", "_glowmask"):
                tpath = f"{A}/textures/item/armor/{key}_armor{var}{suffix}.png"
                old = np.array(Image.open(io.BytesIO(blob(base, tpath))).convert("RGBA"))
                new = np.array(Image.open(tpath).convert("RGBA"))
                k = new.shape[1] // tw
                same_w = new.shape[1] == old.shape[1] and new.shape[0] >= old.shape[0]
                region = same_w and np.array_equal(new[:old.shape[0], :old.shape[1]], old)
                below = new[old.shape[0]:] if same_w else None
                foot = footprints(new_geo["minecraft:geometry"][0], tw, th, k)[old.shape[0]:] if same_w else None
                stray = int(((below[..., 3] > 0) & ~foot).sum()) if same_w else -1
                ok = region and stray == 0
                checks += 1
                print(f"{key}{var}{suffix}: {old.shape[1]}x{old.shape[0]} -> {new.shape[1]}x{new.shape[0]}; "
                      f"old region {'SAME' if region else 'DIFF'}; texels below it outside the IV/V footprints: {stray}")
                if not ok:
                    fails.append(f"{key}{var}{suffix} texture")
    if fails:
        print("STAGE PROOF FAILED: " + ", ".join(fails))
        sys.exit(1)
    print(f"STAGE PROOF OK ({checks} checks)")


if __name__ == "__main__":
    main(sys.argv[1:])
```

Create `tools/art/armor/plane_scan.py` (the art map's probe, run from the repository's root; at `fb8621d0` it reports `120 plane faces-pairs checked, 0 suspicious`, on B3b's pre-fix assets 120 of 120 flagged):

```python
"""One-sided plane scan: for every zero-thickness armour cube, the opaque texel count of its two big faces in each
texture. GeckoLib bakes both quads; if one face is transparent the plane vanishes from that side, which geo_preview does
not show (it skips texels of low alpha, so the opaque twin always wins). Pairs with one face empty, or whose counts differ
by more than a quarter, are suspicious (a stage IV/V plane too). python -I tools/art/armor/plane_scan.py [ASSETS_DIR]
(run from the repository's root); exit 1 when any pair is suspicious."""
import json
import math
import os
import sys

import numpy as np
from PIL import Image

A = sys.argv[1] if len(sys.argv) > 1 else os.path.join("src", "main", "resources", "assets", "celestialascent")
PAIRS = {0: ("west", "east"), 1: ("up", "down"), 2: ("north", "south")}   # zero axis -> the two faces that remain


def rects(uv, size):
    u, v = uv
    w, h, d = (math.floor(s + 1e-6) for s in size)
    return {"west": (u, v + d, d, h), "north": (u + d, v + d, w, h), "east": (u + d + w, v + d, d, h),
            "south": (u + d + w + d, v + d, w, h), "up": (u + d, v, w, d), "down": (u + d + w, v, w, d)}


bad = total = 0
for key, variants in {"titan": ["", "_frost", "_tide", "_storm", "_magma"], "imperial": [""], "stellar": [""], "void": [""],
                      "ascendant": [""]}.items():
    with open(os.path.join(A, "geo", "item", "armor", f"{key}_armor.geo.json"), encoding="utf-8") as f:
        g = json.load(f)["minecraft:geometry"][0]
    tw = g["description"]["texture_width"]
    for var in variants:
        tex = np.array(Image.open(os.path.join(A, "textures", "item", "armor", f"{key}_armor{var}.png")).convert("RGBA"))
        k = tex.shape[1] // tw
        for b in g["bones"]:
            for i, c in enumerate(b.get("cubes", [])):
                z = [ax for ax in range(3) if math.floor(c["size"][ax] + 1e-6) == 0]
                if not z:
                    continue
                total += 1
                f1, f2 = PAIRS[z[0]]
                r = rects(c["uv"], c["size"])
                n = []
                for face in (f1, f2):
                    u, v, w, h = r[face]
                    n.append(int((tex[int(v * k):int((v + h) * k), int(u * k):int((u + w) * k), 3] > 0).sum()))
                if (n[0] == 0) != (n[1] == 0) or abs(n[0] - n[1]) > 0.25 * max(n):
                    bad += 1
                    print(f"ONE-SIDED? {key}{var} {b['name']}#{i} {f1}={n[0]} {f2}={n[1]}")
print(f"{total} plane faces-pairs checked, {bad} suspicious")
sys.exit(1 if bad else 0)
```

Run: `python -I tools/art/armor/plane_scan.py`
Expected: `120 plane faces-pairs checked, 0 suspicious`.

- [ ] **Step 3: The stage helpers in `armorlib`, the banded packer, `paint_staged` in `armorkit`**

The five scripts each copy the same seven definitions (`STAGE_PREFIXES` to `paint_staged`; the planner compared them: identical). The script below moves them into `armorlib` (with `stage_level` knowing levels 2 to 5, and `check_stage_bones` asserting that the stage IV/V bones come after every stage II/III bone too) and `armorkit` (`paint_staged`), gives `Model.pack` an optional cube list and adds `Model.pack_banded`, and switches each script's `m.pack()` to `m.pack_banded()` (which is `pack()` while a set has no IV/V cubes). Create `S\t12\stage_move.py`:

```python
"""Moves the stage helpers the five armour scripts each copy (STAGE_PREFIXES .. paint_staged) into armorlib and armorkit,
teaches them stages 4 and 5, and gives armorlib the banded packer. Bytes in, bytes out, CRLF kept.
python -I stage_move.py ARMOR_DIR"""
import pathlib
import sys

ARM = pathlib.Path(sys.argv[1])
SETS = ["titan", "imperial", "stellar", "void", "ascendant"]


def read(p):
    b = p.read_bytes()
    assert b.count(b"\r\n") == b.count(b"\n"), f"{p} is not CRLF throughout"
    return b.decode("utf-8").replace("\r\n", "\n")


def write(p, s):
    p.write_bytes(s.replace("\n", "\r\n").encode("utf-8"))


OLD_NOTE = '''# Evolving armor: bones named "stage2_*" are shown when the piece is stage 2 or 3, "stage3_*" only at
# stage 3 (the renderer toggles them by that prefix). They are created after every base bone, so base
# cubes keep their cube index (texel hashes), and StagedPainter keeps them out of the base AO: with the
# stage bones hidden every piece renders exactly as it did before.
'''
NEW_NOTE = '''# Evolving armor: bones named "stage<k>_*" (k = 2 to 5) are shown from stage k on (the renderer toggles them
# by that prefix, client.StageBones). They are created after every base bone, so base cubes keep their cube
# index (texel hashes), and armorlib.StagedPainter keeps them out of the AO of lower stages: with the stage
# bones hidden every piece renders exactly as it did before. The stage IV/V cubes are packed in a band below
# the stage I-III atlas (armorlib.Model.pack_banded), so the I-III texels keep their place.
'''
IMPORT_OLD = "from armorlib import Clip, fbm, hash3, worley\n"
IMPORT_NEW = ("from armorlib import Clip, fbm, hash3, worley\n"
              "from armorlib import STAGE_PREFIXES, stage_level, stage_bone, stage_pair, check_stage_bones  # noqa: F401\n"
              "from armorkit import paint_staged\n")

for key in SETS:
    p = ARM / f"{key}_armor.py"
    s = read(p)
    a = s.index("STAGE_PREFIXES = (")
    b = s.index("def paint_staged(")
    b = s.index("\n\n\n", b) + 3            # the end of paint_staged and the two blank lines after it
    s = s[:a] + s[b:]
    assert s.count(OLD_NOTE) == 1, key
    s = s.replace(OLD_NOTE, NEW_NOTE)
    assert s.count(IMPORT_OLD) == 1, key
    s = s.replace(IMPORT_OLD, IMPORT_NEW)
    assert s.count("    W, H = m.pack()\n") == 1, key
    s = s.replace("    W, H = m.pack()\n", "    W, H = m.pack_banded()\n")
    write(p, s)
    print("moved", key)

# ---------------------------------------------------------------- armorlib: the helpers and the banded packer
p = ARM / "armorlib.py"
s = read(p)
PACK_OLD = '''    def pack(self, sizes=((64, 64), (128, 64), (128, 128), (256, 128), (256, 256), (512, 256), (512, 512))):
        cubes = list(self.cubes())
'''
PACK_NEW = '''    def pack(self, sizes=((64, 64), (128, 64), (128, 128), (256, 128), (256, 256), (512, 256), (512, 512)), cubes=None):
        """Skyline-packs the cubes' box UVs (all of them, or ``cubes``) into the smallest atlas of ``sizes`` they fit."""
        cubes = list(self.cubes()) if cubes is None else list(cubes)
'''
assert s.count(PACK_OLD) == 1
s = s.replace(PACK_OLD, PACK_NEW)
EXPORT_ANCHOR = "    # -------------------------------------------------------------- export\n"
BANDED = '''    def pack_banded(self):
        """The stage I-III cubes exactly as :meth:`pack` lays them out on their own (the sort is stable, so leaving the
        others out moves nothing), then the stage IV/V cubes (bones ``stage4_``/``stage5_``, :func:`stage_level`) in a
        band below that atlas: the atlas height doubles (quadruples if the band needs it), its width stays. GeckoLib
        divides every UV by the declared texture size, so the old UVs keep their texels in the grown atlas. Without
        stage IV/V cubes it is :meth:`pack`."""
        early = [c for c in self.cubes() if stage_level(c.bone.name) < 4]
        late = [c for c in self.cubes() if stage_level(c.bone.name) >= 4]
        W, H0 = self.pack(cubes=early)
        if not late:
            return W, H0
        order = sorted(late, key=lambda c: (c.footprint()[1], c.footprint()[0]), reverse=True)
        for H in (2 * H0, 4 * H0):
            sky = np.full(W, H0, dtype=int)
            ok = True
            for c in order:
                fw, fh = c.footprint()
                if fw > W:
                    ok = False
                    break
                best = None
                for x in range(0, W - fw + 1):
                    y = int(sky[x:x + fw].max())
                    if best is None or y < best[1]:
                        best = (x, y)
                x, y = best
                if y + fh > H:
                    ok = False
                    break
                c.uv = (x, y)
                sky[x:x + fw] = y + fh
            if ok:
                self.th = H
                return W, H
        raise RuntimeError("UV packing failed: the stage IV/V band does not fit")

'''
assert s.count(EXPORT_ANCHOR) == 1
s = s.replace(EXPORT_ANCHOR, BANDED + EXPORT_ANCHOR, 1)
PAINTER_ANCHOR = "# --------------------------------------------------------------------------- shading helpers\n"
HELPERS = '''# --------------------------------------------------------------------------- evolution stages

STAGE_PREFIXES = ("stage2_", "stage3_", "stage4_", "stage5_")


def stage_level(name):
    """The stage from which a bone shows: k for a bone named ``stage<k>_*`` (k = 2 to 5, client.StageBones), else 1."""
    for k in (5, 4, 3, 2):
        if name.startswith(f"stage{k}_"):
            return k
    return 1


def stage_bone(m, name, parent, pivot):
    assert name.startswith(STAGE_PREFIXES), name
    return m.bone(name, parent, [round(float(x), 4) for x in pivot])


def stage_pair(m, name, limb, pivot_r):
    """Mirrored stage bones <name>R / <name>L under armorRight<limb> / armorLeft<limb>."""
    x, y, z = pivot_r
    return (stage_bone(m, name + "R", "armorRight" + limb, (x, y, z)),
            stage_bone(m, name + "L", "armorLeft" + limb, (-x, y, z)))


class StagedPainter(Painter):
    """AO that follows stage visibility: a cube only receives occlusion from cubes that are visible
    whenever it is (base <- base, stage k <- base and stages up to k)."""

    def _ao(self, pw, nw, cm, face, ci, boxes):
        lvl = stage_level(boxes[ci][0].bone.name)
        far = (np.full(3, 1e9), np.full(3, -1e9))       # empty bounds: skipped by the AO loop
        boxes = [b if b[0] is None or stage_level(b[0].bone.name) <= lvl else b[:5] + far for b in boxes]
        return super()._ao(pw, nw, cm, face, ci, boxes)


def check_stage_bones(m):
    names = list(m.bones)
    first = next((i for i, n in enumerate(names) if stage_level(n) > 1), len(names))
    assert all(stage_level(n) > 1 for n in names[first:]), "stage bones must come after every base bone"
    late = next((i for i, n in enumerate(names) if stage_level(n) > 3), len(names))
    assert all(stage_level(n) > 3 for n in names[late:]), "stage IV/V bones must come after every stage II/III bone"
    for b in m.bones.values():
        if b.parent and stage_level(b.parent) > 1:
            assert stage_level(b.name) == stage_level(b.parent), f"{b.name} needs its parent's stage prefix"


'''
assert s.count(PAINTER_ANCHOR) == 1
s = s.replace(PAINTER_ANCHOR, HELPERS + PAINTER_ANCHOR, 1)
write(p, s)
print("armorlib: helpers and pack_banded")

# ---------------------------------------------------------------- armorkit: paint_staged
p = ARM / "armorkit.py"
s = read(p)
OLD = '''def paint(model, shaders, ao=0.85):
    return al.Painter(model, shaders, ao_strength=ao, occluders=BODY_BOXES).paint()
'''
NEW = OLD + '''

def paint_staged(m, shaders, ao=0.85):
    """Paints a staged model: the stage bones checked (al.check_stage_bones), the AO following stage visibility."""
    al.check_stage_bones(m)
    return al.StagedPainter(m, shaders, ao_strength=ao, occluders=BODY_BOXES).paint()
'''
assert s.count(OLD) == 1
s = s.replace(OLD, NEW)
write(p, s)
print("armorkit: paint_staged")
```

Run: `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t12/stage_move.py tools/art/armor`
Expected: `moved titan` … `moved ascendant`, `armorlib: helpers and pack_banded`, `armorkit: paint_staged`.

- [ ] **Step 4: The lit trim in `mats`**

Create `S\t12\mats_patch.py`:

```python
"""mats.py gains edge_glow, the stage V lit trim. CRLF kept. python -I mats_patch.py MATS_PY"""
import pathlib
import sys

p = pathlib.Path(sys.argv[1])
b = p.read_bytes()
assert b.count(b"\r\n") == b.count(b"\n")
s = b.decode("utf-8").replace("\r\n", "\n")
ADD = '''

def edge_glow(shader, color, width=1):
    """Stage V's lit trim: ``shader`` with each face's border, ``width`` texels wide, in ``color`` and glowing (the glow
    layer draws it full bright, AutoGlowingGeoLayer). Texels the shader leaves transparent stay transparent."""
    def lit(ctx):
        rgb, alpha, glow = shader(ctx)
        rgb = np.array(rgb, dtype=float)
        glow = np.array(np.broadcast_to(np.asarray(glow, dtype=bool), (ctx.N,)))
        edge = emin(ctx) < width
        rgb[edge] = color
        return rgb, alpha, glow | edge
    return lit
'''
assert s.endswith("\n")
s = s + ADD
p.write_bytes(s.replace("\n", "\r\n").encode("utf-8"))
print("mats: edge_glow")
```

Run: `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t12/mats_patch.py tools/art/armor/mats.py`
Expected: `mats: edge_glow`. No script uses it yet.

- [ ] **Step 5: The stage sheets to stage V**

Create `S\t12\preview_patch.py`:

```python
"""stage_preview.py learns stages 4 and 5: a sheet has a column per stage the set's geo has (3 until a set has stage IV/V
bones, so its sheet stays as it was), and the titan's stage-III variant sheet hides the stage IV/V bones. CRLF kept.
python -I preview_patch.py STAGE_PREVIEW_PY"""
import pathlib
import sys

p = pathlib.Path(sys.argv[1])
b = p.read_bytes()
assert b.count(b"\r\n") == b.count(b"\n")
s = b.decode("utf-8").replace("\r\n", "\n")
EDITS = [
    ('Stage bones: names starting with "stage2_" are shown when the piece is stage 2 or 3, "stage3_" only\n'
     'at stage 3 (the Java renderer toggles them per piece by that prefix).\n',
     'Stage bones: names starting with "stage<k>_" (k = 2 to 5) are shown from stage k on (the Java renderer\n'
     'toggles them per piece by that prefix, client.StageBones).\n'),
    ("  -> preview/<set>_stages.png: columns stage 1 (stage bones hidden) / stage 2 / stage 3,\n",
     "  -> preview/<set>_stages.png: columns stage 1 (stage bones hidden) / stage 2 / ... up to the set's last\n"
     "     stage (3, or 5 once it has stage4_/stage5_ bones),\n"),
    ("  -> also preview/titan_stage3_variants.png (every titan element texture at stage 3).\n",
     "  -> also preview/titan_stage3_variants.png (every titan element texture at stage 3: stage IV/V bones hidden).\n"),
    ('STAGE_LABEL = {1: "stage 1 (stage bones hidden)", 2: "stage 2", 3: "stage 3"}\n',
     'STAGE_LABEL = {1: "stage 1 (stage bones hidden)", 2: "stage 2", 3: "stage 3", 4: "stage 4", 5: "stage 5"}\n'),
    ('def stage_hidden(geo, stage):\n    """Bones (incl. descendants) the renderer hides for a piece at `stage` (1..3)."""\n'
     '    roots = []\n    if stage < 2:\n        roots += stage_bones(geo, "stage2_")\n    if stage < 3:\n'
     '        roots += stage_bones(geo, "stage3_")\n    return ak.descendants(geo, roots)\n',
     'def stage_hidden(geo, stage):\n    """Bones (incl. descendants) the renderer hides for a piece at `stage` (1..5)."""\n'
     '    roots = []\n    for k in range(stage + 1, 6):\n        roots += stage_bones(geo, f"stage{k}_")\n'
     '    return ak.descendants(geo, roots)\n\n\n'
     'def last_stage(geo):\n    """The set\'s last stage on its sheets: 5 once it has stage4_/stage5_ bones, else 3."""\n'
     '    return 5 if stage_bones(geo, "stage4_") or stage_bones(geo, "stage5_") else 3\n'),
    ("    tiles = []\n    for r, rlabel in rows:\n        line = []\n        for st in (1, 2, 3):\n",
     "    top = last_stage(geo)\n    tiles = []\n    for r, rlabel in rows:\n        line = []\n        for st in range(1, top + 1):\n"),
    ('    sheet = Image.new("RGB", (W * 3, H * len(tiles) + 18), (22, 22, 28))\n',
     '    sheet = Image.new("RGB", (W * top, H * len(tiles) + 18), (22, 22, 28))\n'),
    ('    s2 = stage_bones(geo, "stage2_")\n    s3 = stage_bones(geo, "stage3_")\n'
     '    ak._label(sheet, f"{key} armor{variant}: stage parts  ({len(s2)} stage2_ bones, {len(s3)} stage3_ bones)",\n'
     '              (6, 3), (255, 255, 255))\n',
     '    counts = ", ".join(f"{len(stage_bones(geo, f\'stage{k}_\'))} stage{k}_" for k in range(2, top + 1))\n'
     '    label = (f"{key} armor{variant}: stage parts  ({len(stage_bones(geo, \'stage2_\'))} stage2_ bones, "\n'
     '             f"{len(stage_bones(geo, \'stage3_\'))} stage3_ bones)") if top == 3 else f"{key} armor{variant}: stage parts  ({counts} bones)"\n'
     '    ak._label(sheet, label, (6, 3), (255, 255, 255))\n'),
    ('        geo, tex, glow = load_set(key, v)\n        entries.append((f"{key}{v or \' neutral\'} stage 3", geo, tex, glow))\n',
     '        geo, tex, glow = load_set(key, v)\n'
     '        geo = dict(geo, bones=[b for b in geo["bones"] if al.stage_level(b["name"]) < 4])   # stage 3: no IV/V bones\n'
     '        entries.append((f"{key}{v or \' neutral\'} stage 3", geo, tex, glow))\n'),
]
for old, new in EDITS:
    assert s.count(old) == 1, old[:90]
    s = s.replace(old, new)
p.write_bytes(s.replace("\n", "\r\n").encode("utf-8"))
print("patched", len(EDITS), "edits")
```

Run: `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t12/preview_patch.py tools/art/armor/stage_preview.py`
Expected: `patched 9 edits`.

- [ ] **Step 6: The armour regen proves the move**

Run: `cd tools/art/armor && python -B build_all.py > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t12/armor1.log 2>&1; echo exit $?; cd ../../.. && grep "error(s)" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t12/armor1.log && git status --short -- src tools`
Expected: `exit 0`, `0 error(s), 0 warning(s)`, and the status lists only the edited scripts (`armorlib.py`, `armorkit.py`, `mats.py`, `stage_preview.py`, the five `*_armor.py`) and this task's new tools: every geo, animation, texture, glowmask and preview rewrote byte-identical (decision E.3).

- [ ] **Step 7: The failing tests**

Create `src/main/java/com/celestialascent/test/ArmorLookTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.evolution.Stages;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The armour's stage parts (C1 decision E): the bones' prefixes, the stage IV/V band of the atlas, the stage V glow. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ArmorLookTests {
    private ArmorLookTests() {}

    static final String LOOK = "c1_look";
    static final String ASSETS = "/assets/" + CelestialAscent.MODID + "/";
    static final Map<String, List<String>> SETS = Map.of("titan", List.of("", "_frost", "_tide", "_storm", "_magma"), "imperial", List.of(""),
            "stellar", List.of(""), "void", List.of(""), "ascendant", List.of(""));

    static InputStream open(GameTestHelper h, String path) {
        InputStream in = ArmorLookTests.class.getResourceAsStream(path);
        h.assertTrue(in != null, path + " exists");
        return in;
    }

    static JsonObject geo(GameTestHelper h, String set) {
        try (InputStream in = open(h, ASSETS + "geo/item/armor/" + set + "_armor.geo.json")) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject()
                    .getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static BufferedImage png(GameTestHelper h, String path) {
        try (InputStream in = open(h, path)) {
            return ImageIO.read(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** client.StageBones' rule, from Stages.boneStage: stage<k>_ shows from stage k (2 to 5); every other bone is base. */
    @GameTest(template = CoreTests.FLOOR, batch = LOOK)
    public static void boneStagesFollowTheirPrefix(GameTestHelper h) {
        CoreTests.eq(h, List.of(2, 3, 4, 5, 1, 1, 1), List.of(Stages.boneStage("stage2_horn"), Stages.boneStage("stage3_crown"),
                Stages.boneStage("stage4_crownPoints"), Stages.boneStage("stage5_crystalHalo"), Stages.boneStage("stage6_x"),
                Stages.boneStage("armorHead"), Stages.boneStage("stage4")), "each bone's stage");
        h.succeed();
    }

    /**
     * Decision E.1, for every set that has stage IV/V bones: they come after every other bone, their cubes' UVs lie below
     * every stage I-III cube's footprint (the band), and each texture and its glowmask are twice the declared atlas.
     */
    @GameTest(template = CoreTests.FLOOR, batch = LOOK)
    public static void stagePartsLiveInTheBand(GameTestHelper h) {
        List<String> problems = new ArrayList<>();
        for (var e : SETS.entrySet()) {
            JsonObject g = geo(h, e.getKey());
            int tw = g.getAsJsonObject("description").get("texture_width").getAsInt(), th = g.getAsJsonObject("description").get("texture_height").getAsInt();
            boolean late = false;
            double earlyBottom = 0, lateTop = Double.MAX_VALUE;
            for (JsonElement be : g.getAsJsonArray("bones")) {
                JsonObject b = be.getAsJsonObject();
                int stage = Stages.boneStage(b.get("name").getAsString());
                if (stage >= 4) late = true;
                else if (late) problems.add(e.getKey() + ": " + b.get("name").getAsString() + " after a stage IV/V bone");
                if (!b.has("cubes")) continue;
                for (JsonElement ce : b.getAsJsonArray("cubes")) {
                    JsonObject c = ce.getAsJsonObject();
                    double v = c.getAsJsonArray("uv").get(1).getAsDouble();
                    double hh = Math.floor(c.getAsJsonArray("size").get(1).getAsDouble() + 1e-6) + Math.floor(c.getAsJsonArray("size").get(2).getAsDouble() + 1e-6);
                    if (stage >= 4) lateTop = Math.min(lateTop, v);
                    else earlyBottom = Math.max(earlyBottom, v + hh);
                }
            }
            if (late && lateTop < earlyBottom) problems.add(e.getKey() + ": a stage IV/V cube at v " + lateTop + " above the I-III atlas's end " + earlyBottom);
            for (String variant : e.getValue()) {
                BufferedImage tex = png(h, ASSETS + "textures/item/armor/" + e.getKey() + "_armor" + variant + ".png");
                BufferedImage glow = png(h, ASSETS + "textures/item/armor/" + e.getKey() + "_armor" + variant + "_glowmask.png");
                if (tex.getWidth() != tw * 2 || tex.getHeight() != th * 2) problems.add(e.getKey() + variant + ": texture not twice the atlas");
                if (glow.getWidth() != tex.getWidth() || glow.getHeight() != tex.getHeight()) problems.add(e.getKey() + variant + ": glowmask not the texture's size");
            }
        }
        CoreTests.eq(h, List.of(), problems, "the armour's band");
        h.succeed();
    }
}
```

Run: `./gradlew runGameTestServer -PtestOnly='^c1_look:'`
Expected: compile error: `Stages.boneStage` does not exist.

- [ ] **Step 8: `Stages.boneStage` and `StageBones`**

In `src/main/java/com/celestialascent/evolution/Stages.java` add after `isStageModifier`:

```java

    /**
     * The stage from which a model bone shows (client.StageBones, the art's armorlib.stage_level): k for a bone named
     * {@code stage<k>_...} with k from 2 to {@link #MAX_STAGE}, else 1 (always shown).
     */
    public static int boneStage(String bone) {
        if (bone.length() > 7 && bone.startsWith("stage") && bone.charAt(6) == '_') {
            int k = bone.charAt(5) - '0';
            if (k >= 2 && k <= MAX_STAGE) return k;
        }
        return 1;
    }
```

In `src/main/java/com/celestialascent/client/StageBones.java` (Edit tool, CRLF) replace the class javadoc's two wrapped lines 7–8
```
 * Evolution parts of boss and armor models: bones named {@code stage2_*} are shown from stage 2 on,
 * {@code stage3_*} only in stage 3 (see tools/art). Newly shown parts can be scaled in (grow).
```
by
```
 * Evolution parts of boss and armor models: bones named {@code stage<k>_*} are shown from stage k on (2 to 5,
 * evolution.Stages.boneStage; see tools/art). Newly shown parts can be scaled in (grow).
```
and replace `visit` by:

```java
    private static void visit(GeoBone b, int stage, float grow2, float grow3, boolean scale) {
        int from = com.celestialascent.evolution.Stages.boneStage(b.getName());
        // stages II and III grow in (a boss's stage change); IV and V (armour only) show at once
        if (from >= 2) show(b, stage >= from, from == 2 ? grow2 : from == 3 ? grow3 : 1, scale);
        for (GeoBone child : b.getChildBones()) visit(child, stage, grow2, grow3, scale);
    }
```

For every boss this is what it was: no boss geo has a `stage4_` or `stage5_` bone (art.md §2, checked), and `stage2_`/`stage3_` keep their grow factors.

- [ ] **Step 9: Run the tests**

Run: `./gradlew runGameTestServer -PtestOnly='^c1_look:|:animationsetscomplete$'`
Expected: `All 3 required tests passed :)` (the two new ones: `stagePartsLiveInTheBand` checks no set's band yet, as none has stage IV/V bones, but every texture's size; and the bosses' animation sweep).

- [ ] **Step 10: Mutation checks**

1. In `Stages.boneStage`, return 1 for `k == 4`. Run `^c1_look:bonestages`. Expected: FAIL, `each bone's stage: expected [2, 3, 4, 5, 1, 1, 1] but was [2, 3, 1, 5, 1, 1, 1]`. Restore.
2. In `armorlib.stage_level`, drop the loop's `4` (`for k in (5, 3, 2)`), then run `cd tools/art/armor && python -B -c "import armorlib as al; print(al.stage_level('stage4_x'))"`. Expected: `1`, and Task 13's build would fail `check_stage_bones` ("stage bones must come after every base bone"). Restore; the same command prints `4`.

- [ ] **Step 11: The byte proof**

Run: `bash tools/art/proof/regen_all.sh > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t12/regen.log 2>&1; grep -c "exit 0" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t12/regen.log && ./gradlew runData && python -I tools/art/proof/hashes.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t12/after.sha && diff /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t12/before.sha /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t12/after.sha && echo IDENTICAL && python -I tools/art/armor/plane_scan.py`
Expected: `16`, `IDENTICAL` (every asset, preview, timing and generated file as at the base), and the scan's `120 plane faces-pairs checked, 0 suspicious`. (Datagen's cache under `src/generated/resources/.cache/` is not in the hash: `hashes.py` prunes it.)

- [ ] **Step 12: The full suite**

Run: `./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t12/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t12/suite.log`
Expected: `All 1960 required tests passed :)`.

- [ ] **Step 13: The tree; Encodings check** (header), with `t12`. Also the endings: `python -I -c "import sys;[print(f, open(f,'rb').read().count(b'\r\n'), open(f,'rb').read().count(b'\n')) for f in sys.argv[1:]]" tools/art/armor/armorlib.py tools/art/armor/armorkit.py tools/art/armor/mats.py tools/art/armor/stage_preview.py tools/art/armor/titan_armor.py tools/art/armor/imperial_armor.py tools/art/armor/stellar_armor.py tools/art/armor/void_armor.py tools/art/armor/ascendant_armor.py src/main/java/com/celestialascent/client/StageBones.java`: the two numbers equal on every line.

Run: `git status --short`
Expected: ` M` for the nine armour scripts, `StageBones.java`, `Stages.java`; `??` for `tools/art/proof/` (one line for the folder), `tools/art/armor/plane_scan.py`, `tools/art/armor/stage_proof.py`, `src/main/java/com/celestialascent/test/ArmorLookTests.java`. No `__pycache__` (git-ignored).

- [ ] **Step 14: Commit**

Message file `S\t12\msg.txt`:

```
C1 Task 12: the art's stage helpers, the band, StageBones to stage V

The stage helpers the five armour scripts each copied live once in
armorlib and armorkit, knowing stages 4 and 5; Model.pack_banded packs
stages I-III exactly as pack() and the IV/V cubes in a band below,
doubling the atlas height; mats.edge_glow gives a material a lit trim;
the stage sheets grow to five columns once a set has IV/V bones.
StageBones reads a bone's stage from Stages.boneStage. The proof tools
live in tools/art (hashes, regen_all, stage_proof, plane_scan); every
asset, preview and generated file regenerated byte-identical (the hash
leaves datagen's git-ignored cache out).

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add tools/art/proof tools/art/armor src/main/java/com/celestialascent/evolution/Stages.java src/main/java/com/celestialascent/client/StageBones.java src/main/java/com/celestialascent/test/ArmorLookTests.java && git status --short && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t12/msg.txt`

---

### Task 13: Titan armour art: the stage IV and V parts and the stage V glow

**Spec:** §1.6 (`stage4_*` and `stage5_*` bones that grow in like stages II and III: bigger shoulder plates, crown points, wing roots; at stage V parts glow in the set's colour, a full-bright layer). **Decisions:** E.1 (the band), E.2 (the content proof and the byte proof), E.4 (the plane scan after every set's art), E.5 (one task per set: its IV and V parts, the stage V glow, renders of every stage front and back for the coordinator, the proofs), E.7 (**this task runs every proof and the suite, then stops at the renders and waits for the coordinator's look before its commit**; the coordinator's decision R5: the look approves a fully proven state). **Adaptations:** A19, A20.

The Titan set: dark steel and carved stone with glowing elemental crystals (five textures, one per element and neutral). Its parts follow the set's own stage II/III patterns (the helpers and materials its script already has), and every piece grows at both stages, so a single piece at IV or V shows something new wherever it is worn:
- **Stage IV:** three tall crystal crown points in stone sockets on the crown's front band (`stage4_crownPoints`); a great outer bulwark over each pauldron, a tall stone shield with its rune, a riveted steel cap and an element gem (`stage4_bulwarkR/L`); two more gems in the stage III core's setting (`stage4_coreGems`); stone greaves on the outer thighs with an element gem (`stage4_greaveR/L`); riveted steel toe caps with an instep gem (`stage4_toeCapR/L`).
- **Stage V:** a crown of six crystal shards circling above the head, spinning in the idle clip (`stage5_crystalHalo`); the bulwarks' rims lit and a cluster of three crystals bursting up from each (`stage5_bulwarkCrystalsR/L`); a blazing chest core, a larger crystal heart in a lit stone frame, pulsing (`stage5_coreBlaze`); four crystals rising behind the shoulders (`stage5_crystalMantle`); the greaves' edges lit and a crystal growing from each knee guard (`stage5_litGreaveR/L`); the boot cuffs lit (`stage5_litCuffR/L`).
- **The glow:** the element's crystal colour (`CRYS[6]` of each theme): `steel5` and `stone5`, `mats.edge_glow` on the set's steel and stone; the crystals and gems glow whole as all titan crystals do. They land in the glowmask's band; GeckoLib's `AutoGlowingGeoLayer` (on every armour renderer already) draws them full bright, and only while their bones show (the layer re-renders the same visible bones). No Java is needed.

The planner ran this task's script in a scratch copy of `tools/art/armor` and the armour assets (on top of the earlier sets' tasks): `titan_armor.py --preview` printed `titan_armor: 261 cubes, uv 256x256, png 512x512`; `validate.py` ended `0 error(s), 0 warning(s)` with the set's max non-wing reach [6.61, 6.65, 4.41] px (limits 7.5); the stage proof printed `STAGE PROOF OK (12 checks)`; the plane scan found none suspicious. Cubes 190 → 261, bones 31 → 48 (17 of them stage IV/V), atlas 256×128 → 256×256 (PNG 512×256 → 512×512), 6054 → 10701 glow texels (magma 8056 → 13260). `titan_stage3_variants.png` stays byte-identical: its sheet hides the stage IV/V bones (Task 12).

The coordinates are a working baseline (header, "Art"): refine shapes and colours freely if the renders call for it, keeping every bone name and prefix, the bones' order (all IV/V bones after every other), the reach limits (`validate.py`: 7.5 px beyond the body box, wings excepted only for bones named `wing*`), and every proof.

**Files:**
- Modify: `tools/art/armor/titan_armor.py` (CRLF in the working copy: through the patch script below)
- Regenerated: `src/main/resources/assets/celestialascent/geo/item/armor/titan_armor.geo.json`, `animations/item/armor/titan_armor.animation.json`, `textures/item/armor/titan_armor.png`, `textures/item/armor/titan_armor_glowmask.png`, `textures/item/armor/titan_armor_frost.png`, `textures/item/armor/titan_armor_frost_glowmask.png`, `textures/item/armor/titan_armor_tide.png`, `textures/item/armor/titan_armor_tide_glowmask.png`, `textures/item/armor/titan_armor_storm.png`, `textures/item/armor/titan_armor_storm_glowmask.png`, `textures/item/armor/titan_armor_magma.png`, `textures/item/armor/titan_armor_magma_glowmask.png`
- Regenerated previews: `tools/art/armor/preview/titan_details.png`, `tools/art/armor/preview/titan_frost_views.png`, `tools/art/armor/preview/titan_magma_views.png`, `tools/art/armor/preview/titan_neutral_views.png`, `tools/art/armor/preview/titan_stages.png`, `tools/art/armor/preview/titan_storm_views.png`, `tools/art/armor/preview/titan_texture.png`, `tools/art/armor/preview/titan_tide_views.png`, `tools/art/armor/preview/titan_variants.png`, `tools/art/armor/preview/lineup_all_sets.png`, `tools/art/armor/preview/first_person_arms.png` (these two render every set with every bone)
- Create (scratch): `S\t13\titan45.py`

- [ ] **Step 1: The hashes before**

Run: `mkdir -p /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t13 && python -I tools/art/proof/hashes.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t13/before.sha`
Expected: `<n> files` (the same count as Task 12's last hash, plus whatever earlier art tasks added: none add files but Task 18).

- [ ] **Step 2: The parts**

Create `S\t13\titan45.py`:

```python
"""Titan armour stages IV and V: the parts, their lit trim and the crystal crown's spin. CRLF kept.
python -I titan45.py TITAN_ARMOR_PY"""
import pathlib
import sys

p = pathlib.Path(sys.argv[1])
b = p.read_bytes()
assert b.count(b"\r\n") == b.count(b"\n")
s = b.decode("utf-8").replace("\r\n", "\n")

PARTS = '''

def build_stage45_parts(m):
    """Stages IV and V (created after every stage II/III bone, packed in the band below the I-III atlas). IV: crown
    points of crystal, a great outer bulwark on each shoulder, thigh greaves and steel toe caps, each set with an element
    gem. V: the element breaks through - a spinning crown of crystal shards, crystal clusters on the bulwarks and the
    back, a blazing chest core, and every new plate trimmed with glowing crystal (steel5/stone5)."""
    # ------------------------------------------------------------------ helmet
    # stage 4: three tall crystal crown points rising from the crown's front band, in stone sockets
    cp = stage_bone(m, "stage4_crownPoints", "armorHead", (0, 33.4, -5.6))
    for x, d, L, w in ((0.0, (0.0, 1.0, -0.2), 5, 3), (-3.6, (-0.3, 1.0, -0.15), 4, 2), (3.6, (0.3, 1.0, -0.15), 4, 2)):
        boxc(cp, (x, 33.9, -6.1), (w + 1, 1, 2), "stone")
        cp.spike((x, 34.2, -6.1), d, L, w, "crystal", segs=[0.62, 0.45])
    # stage 5: a crown of six crystal shards circling above the head (it spins in the idle clip)
    ch = stage_bone(m, "stage5_crystalHalo", "armorHead", (0, 36.6, 0))
    for k in range(6):
        a = math.radians(k * 60.0 + 30.0)
        cx, cz = round(5.2 * math.sin(a), 3), round(5.2 * math.cos(a), 3)
        ch.spike((cx, 35.6, cz), (0.12 * math.sin(a), 1.0, 0.12 * math.cos(a)), 3, 2, "crystal", segs=[0.6, 0.45])

    # ------------------------------------------------------------------ chestplate
    # stage 4: a great outer bulwark over each pauldron - a tall stone shield with its rune, a riveted steel cap and an
    # element gem in its face
    br, bl = stage_pair(m, "stage4_bulwark", "Arm", (-12.4, 26.4, 0))
    sym(br, bl, (-13.0, 18.6, -5.5), (1, 8, 11), "stone", rune="pauldron", rot=[0, 0, 12], pivot=[-12.5, 26.4, 0])
    sym(br, bl, (-12.8, 26.0, -4.5), (3, 1, 9), "steel", panel=False, rivets=True)
    sym_boxc(br, bl, (-14.0, 22.0, 0.0), (1, 2, 2), "gem", rot=[45, 0, 0], inflate=0.1)
    # stage 5: the bulwarks' rims lit and a crystal cluster bursting up from each
    lr, ll = stage_pair(m, "stage5_bulwarkCrystals", "Arm", (-12.4, 26.6, 0))
    sym(lr, ll, (-12.9, 26.2, -4.6), (3, 1, 9), "steel5", inflate=0.12, panel=False)
    for z, dz, L in ((-2.6, -0.35, 3), (0.0, 0.0, 4), (2.6, 0.35, 3)):
        for bone, sd in ((lr, -1), (ll, 1)):
            bone.spike((11.6 * sd, 27.0, z), (0.35 * sd, 1.0, dz), L, 2, "crystal", segs=[0.62, 0.45], side=sd)
    # stage 4: a second, heavier gem set into the stage III core's setting, chest and back
    cg = stage_bone(m, "stage4_coreGems", "armorBody", (0, 20.2, -6.0))
    for x in (-2.6, 2.6):
        boxc(cg, (x, 17.6, -5.6), (1, 1, 1), "gem", rot=[0, 0, 45], inflate=0.12)
    # stage 5: the core blazes - a larger crystal heart, a lit stone frame, and crystals rising behind the shoulders
    cb = stage_bone(m, "stage5_coreBlaze", "armorBody", (0, 20.2, -6.4))
    cube(cb, (-3.0, 17.2, -6.0), (6, 6, 1), "stone5", rot=[0, 0, 45], pivot=[0, 20.2, -5.5])
    boxc(cb, (0, 20.2, -6.9), (2, 2, 1), "gem", rot=[0, 0, 45], inflate=0.25)
    mb = stage_bone(m, "stage5_crystalMantle", "armorBody", (0, 23.4, 4.6))
    for x, d, L in ((-2.6, (-0.3, 1.0, 0.55), 5), (2.6, (0.3, 1.0, 0.55), 5), (-0.8, (-0.1, 1.0, 0.7), 4),
                    (0.8, (0.1, 1.0, 0.7), 4)):
        mb.spike((x, 22.6, 4.6), d, L, 2, "crystal", segs=[0.62, 0.45])

    # ------------------------------------------------------------------ leggings
    # stage 4: stone greaves on the outer thighs with an element gem
    gr, gl = stage_pair(m, "stage4_greave", "Leg", (-5.6, 8.0, 0))
    sym(gr, gl, (-5.9, 4.6, -2.4), (1, 6, 5), "stone")
    sym_boxc(gr, gl, (-6.2, 7.6, 0.1), (1, 2, 2), "gem", rot=[45, 0, 0], inflate=0.08)
    # stage 5: the greaves' edges lit, a crystal growing from each knee guard
    lgr, lgl = stage_pair(m, "stage5_litGreave", "Leg", (-5.6, 8.0, 0))
    sym(lgr, lgl, (-6.1, 4.4, -2.6), (1, 1, 5), "stone5", inflate=0.1)
    sym(lgr, lgl, (-6.1, 10.2, -2.6), (1, 1, 5), "stone5", inflate=0.1)
    sym_spike(lgr, lgl, (-4.4, 4.6, -4.4), (-0.6, 0.35, -1.0), 3, 2, "crystal", segs=[0.62, 0.45])

    # ------------------------------------------------------------------ boots
    # stage 4: riveted steel toe caps with a gem on the instep
    tr, tl = stage_pair(m, "stage4_toeCap", "Boot", (-2.4, 0.7, -4.4))
    sym(tr, tl, (-4.9, -0.4, -5.0), (5, 2, 2), "steel", panel=False, rivets=True, inflate=0.05)
    sym_boxc(tr, tl, (-2.4, 1.9, -4.6), (1, 1, 1), "gem", rot=[0, 0, 45], inflate=0.1)
    # stage 5: the boot cuffs lit
    cr, cl = stage_pair(m, "stage5_litCuff", "Boot", (-2.4, 6.4, 0))
    sym(cr, cl, (-5.2, 5.4, -3.6), (5, 2, 7), "steel5", inflate=0.18, panel=False)
'''

EDITS = [
    ("    build_stage_parts(m)\n    return m\n", "    build_stage_parts(m)\n    build_stage45_parts(m)\n    return m\n"),
    ("\n\n# =============================================================================== themes\n",
     PARTS + "\n\n# =============================================================================== themes\n"),
    ('    return {"steel": steel, "helm": helm, "faceplate": faceplate, "stone": stone, "crystal": crystal,\n'
     '            "gem": gem}\n',
     '    lit = CRYS[6]                                   # stage V: trims glowing in the element\'s crystal colour\n'
     '    return {"steel": steel, "helm": helm, "faceplate": faceplate, "stone": stone, "crystal": crystal,\n'
     '            "gem": gem, "steel5": M.edge_glow(steel, lit), "stone5": M.edge_glow(stone, lit)}\n'),
    ('    c.f("stage3_coreBack", "scale", pulse(0.05, 0.3))\n    return [c]\n',
     '    c.f("stage3_coreBack", "scale", pulse(0.05, 0.3))\n'
     '    c.f("stage5_crystalHalo", "rotation", lambda t: [0, 360.0 * t / T, 0])  # the shard crown circles the head\n'
     '    c.f("stage5_coreBlaze", "scale", pulse(0.06, 0.3))\n'
     '    return [c]\n'),
]
for old, new in EDITS:
    assert s.count(old) == 1, old[:80]
    s = s.replace(old, new)
p.write_bytes(s.replace("\n", "\r\n").encode("utf-8"))
print("titan: stages IV and V")
```

Run: `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t13/titan45.py tools/art/armor/titan_armor.py`
Expected: `titan: stages IV and V`.

- [ ] **Step 3: Build, validate, prove**

Run: `cd tools/art/armor && python -B titan_armor.py --preview 2>&1 | grep -v "^wrote" ; python -B validate.py | tail -1 ; python -B validate.py | grep "  titan" ; cd ../../.. && python -I tools/art/armor/stage_proof.py HEAD titan && python -I tools/art/armor/plane_scan.py`
Expected: `titan_armor: 261 cubes, uv 256x256, png 512x512`; `0 error(s), 0 warning(s)`; the set's info lines (its PNG sizes, glow texels, the bones its idle clip animates: the new spinning or swaying stage V bone among them, its max reach); `STAGE PROOF OK (12 checks)` (the geo without its 17 stage IV/V bones and with its old texture height equals the old geo; the animation without them equals the old one; every texture's and glowmask's old region is pixel-identical, nothing below it outside the IV/V cubes' footprints); `120 plane faces-pairs checked, 0 suspicious`.

If `validate.py` warns about a reach, pull the part in (or shorten it) and rebuild; if the proof fails, a stage IV/V bone was created before an older bone or a base cube's parameters changed: fix the script, never the proof.

- [ ] **Step 4: The renders for the coordinator**

The committed sheets show every stage: `tools/art/armor/preview/titan_stages.png` (five columns: stage 1 with the stage bones hidden, then 2 to 5; rows front 3/4, back 3/4, side, helm 3/4, first-person arm) and `tools/art/armor/preview/titan_neutral_views.png` with the four `titan_<element>_views.png` (`frost`, `tide`, `storm`, `magma`; every bone shown). For the element textures, render the four themes' stage sheets into the scratch folder (not the repo): `cd tools/art/armor && python -B -c "import stage_preview as s; [s.stage_sheet('titan', v, out=r'C:\\Users\\thesk\\AppData\\Local\\Temp\\claude\\60eb67a2ef544695\\5ce1c9a8-253e-414c-a81f-e4fc326e3965\\scratchpad\\c1\\t13\\titan' + v + '_stages.png') for v in ('_frost', '_tide', '_storm', '_magma')]" && cd ../../..` (four `wrote ...` lines). The in-game day and night shots follow in Task 21.

Run: `python -I -c "from PIL import Image; im=Image.open('tools/art/armor/preview/titan_stages.png'); print(im.size)"`
Expected: `(1875, 1743)` (five columns of 375).

- [ ] **Step 5: The byte proof**

Run: `bash tools/art/proof/regen_all.sh > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t13/regen.log 2>&1; grep -c "exit 0" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t13/regen.log && ./gradlew runData && python -I tools/art/proof/hashes.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t13/after.sha && diff /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t13/before.sha /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t13/after.sha | grep "^[<>]" | sed 's/^. [0-9a-f]*  //' | sort -u`
Expected: `16`, then exactly these paths (in Windows form, as `hashes.py` writes them): the set's geo and animation, 10 textures and glowmasks, the 9 previews named in **Files**, `tools\art\armor\preview\lineup_all_sets.png` and `tools\art\armor\preview\first_person_arms.png`. Nothing else: no other set's file, no boss's, no weapon's, no generated file. If anything else differs, stop and report it.

- [ ] **Step 6: The suite**

Run: `./gradlew runGameTestServer -PtestOnly='^c1_look:' && ./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t13/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t13/suite.log`
Expected: `All 2 required tests passed :)` (`stagePartsLiveInTheBand` now checks the Titan set's band), then `All 1960 required tests passed :)`.

- [ ] **Step 7: The coordinator's look (stop here)**

Every proof and the suite have passed (Steps 3, 5 and 6), so the coordinator looks at a fully proven state (the coordinator's decision R5). Report status DONE_WITH_CONCERNS with the render paths (Step 4), the build line, validate's last line and the set's reach, the proof's and the scan's last lines, the byte proof's path list (Step 5) and the suite's count (Step 6), and wait for the coordinator's OK. A change the coordinator asks for: make it in `tools/art/armor/titan_armor.py` (the patch script `S\t13\titan45.py` is only the first draft; never run it again over the changed script), rerun Steps 3 to 6, report again. Do not commit before the OK.

- [ ] **Step 8: The tree; Encodings check** (header), with `t13`.

Run: `git status --short`
Expected: ` M` for `tools/art/armor/titan_armor.py` and every file of Step 5's list.

- [ ] **Step 9: Commit**

Message file `S\t13\msg.txt`:

```
C1 Task 13: the Titan armour's stage IV and V parts

Stage IV: crystal crown points, great stone bulwarks, core gems, greaves, toe caps. Stage V: a spinning crown of crystal shards, crystal clusters, a blazing core and mantle, lit greaves and cuffs; the glow in each element's crystal colour
(lit trims and glowing parts in the glowmask's band, drawn full bright
by the armour's AutoGlowingGeoLayer). Packed in the band below the
stage I-III atlas (256x128 to 256x256): stages I-III proven unchanged
(stage_proof), every other file byte-identical (hashes), no one-sided
plane.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add -A tools/art/armor src/main/resources/assets/celestialascent && git status --short && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t13/msg.txt`

---

### Task 14: Imperial armour art: the stage IV and V parts and the stage V glow

**Spec:** §1.6 (`stage4_*` and `stage5_*` bones that grow in like stages II and III: bigger shoulder plates, crown points, wing roots; at stage V parts glow in the set's colour, a full-bright layer). **Decisions:** E.1 (the band), E.2 (the content proof and the byte proof), E.4 (the plane scan after every set's art), E.5 (one task per set: its IV and V parts, the stage V glow, renders of every stage front and back for the coordinator, the proofs), E.7 (**this task runs every proof and the suite, then stops at the renders and waits for the coordinator's look before its commit**; the coordinator's decision R5: the look approves a fully proven state). **Adaptations:** A19, A20.

The Imperial set: purpur-violet and gold Ender Empire plate with ender eyes and a violet energy cape. Its parts follow the set's own stage II/III patterns (the helpers and materials its script already has), and every piece grows at both stages, so a single piece at IV or V shows something new wherever it is worn:
- **Stage IV:** two tall stepped gold spires on the circlet's front corners, each crowned by an ender eye (`stage4_crownSpireR/L`); great pauldrons, a wide purpur plate with a gold rim, two hanging lames and an ender eye (`stage4_greatPauldronR/L`); gold-framed purpur cuisses on the outer thighs with an ender eye (`stage4_cuisseR/L`); gold shin guards with an ender eye (`stage4_shinGuardR/L`).
- **Stage V:** a ring of ten violet energy segments circling above the crest, spinning and bobbing in the idle clip (`stage5_enderRing`); the great pauldrons' rims lit and a fan of three energy plumes rising from each (`stage5_pauldronPlumesR/L`); the cuisses' frames lit (`stage5_litCuisseR/L`); the shin guards' frames lit (`stage5_litShinR/L`); the cape's hem lit, swaying with the cape (`stage5_capeHem`, a child of `capeLower`).
- **The glow:** ender violet (`ECORE[4]`): `gold5`, `mats.edge_glow` on the set's gold; the plumes glow along their edges as the crest does. They land in the glowmask's band; GeckoLib's `AutoGlowingGeoLayer` (on every armour renderer already) draws them full bright, and only while their bones show (the layer re-renders the same visible bones). No Java is needed.

The planner ran this task's script in a scratch copy of `tools/art/armor` and the armour assets (on top of the earlier sets' tasks): `imperial_armor.py --preview` printed `imperial_armor: 186 cubes, uv 128x256, png 256x512`; `validate.py` ended `0 error(s), 0 warning(s)` with the set's max non-wing reach [5.82, 6.7, 5.24] px; the stage proof printed `STAGE PROOF OK (4 checks)`; the plane scan found none suspicious. Cubes 135 → 186, bones 28 → 44 (16 of them stage IV/V, `stage5_litShinR/L` among them), atlas 128×128 → 128×256 (PNG 256×256 → 256×512), 3056 → 4986 glow texels. 

The coordinates are a working baseline (header, "Art"): refine shapes and colours freely if the renders call for it, keeping every bone name and prefix, the bones' order (all IV/V bones after every other), the reach limits (`validate.py`: 7.5 px beyond the body box, wings excepted only for bones named `wing*`), and every proof.

**Files:**
- Modify: `tools/art/armor/imperial_armor.py` (CRLF in the working copy: through the patch script below)
- Regenerated: `src/main/resources/assets/celestialascent/geo/item/armor/imperial_armor.geo.json`, `animations/item/armor/imperial_armor.animation.json`, `textures/item/armor/imperial_armor.png`, `textures/item/armor/imperial_armor_glowmask.png`
- Regenerated previews: `tools/art/armor/preview/imperial_details.png`, `tools/art/armor/preview/imperial_idle.png`, `tools/art/armor/preview/imperial_stages.png`, `tools/art/armor/preview/imperial_texture.png`, `tools/art/armor/preview/imperial_views.png`, `tools/art/armor/preview/lineup_all_sets.png`, `tools/art/armor/preview/first_person_arms.png` (these two render every set with every bone)
- Create (scratch): `S\t14\imperial45.py`

- [ ] **Step 1: The hashes before**

Run: `mkdir -p /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t14 && python -I tools/art/proof/hashes.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t14/before.sha`
Expected: `<n> files` (the same count as Task 12's last hash, plus whatever earlier art tasks added: none add files but Task 18).

- [ ] **Step 2: The parts**

Create `S\t14\imperial45.py`:

```python
"""Imperial armour stages IV and V: the parts, their lit trim and the ender crown's spin. CRLF kept.
python -I imperial45.py IMPERIAL_ARMOR_PY"""
import pathlib
import sys

p = pathlib.Path(sys.argv[1])
b = p.read_bytes()
assert b.count(b"\r\n") == b.count(b"\n")
s = b.decode("utf-8").replace("\r\n", "\n")

PARTS = '''

def build_stage45_parts(m):
    """Stages IV and V (created after every stage II/III bone, packed in the band below the I-III atlas). IV: tall gold
    crown spires with ender eyes, great layered pauldrons, gold-framed cuisses and shin guards. V: ender energy takes
    over - a spinning ring of violet light above the crest, energy plumes rising from the pauldrons, and the great
    pauldrons, cuisses, shin guards and the cape's hem trimmed with glowing violet (gold5)."""
    # ------------------------------------------------------------------ helmet
    # stage 4: two tall stepped gold spires on the circlet's front corners, each crowned by an ender eye
    for side, nm in ((-1, "R"), (1, "L")):
        sp = stage_bone(m, f"stage4_crownSpire{nm}", "armorHead", (4.9 * side, 31.2, -4.9))
        for k, (w, h) in enumerate(((2, 2), (2, 2), (1, 2))):
            boxc(sp, (4.9 * side + 0.25 * k * side, 32.2 + 2 * k, -4.9), (w, h, w), "gold", rot=[0, 0, -8 * side],
                 pivot=[4.9 * side, 31.2, -4.9])
        boxc(sp, (4.9 * side + 0.8 * side, 37.6, -4.9), (1, 1, 1), "eye", inflate=0.1, rot=[0, 0, -8 * side],
             pivot=[4.9 * side, 31.2, -4.9])
    # stage 5: a ring of violet ender light above the crest (it spins in the idle clip)
    rg = stage_bone(m, "stage5_enderRing", "armorHead", (0, 38.2, 0))
    R = 4.4
    for k in range(10):
        a = k * 36.0
        cx, cz = R * math.sin(math.radians(a)), R * math.cos(math.radians(a))
        cube(rg, (cx - 1.0, 37.7, cz - 0.5), (2, 1, 1), "plume", rot=[0, a + 90.0, 0], pivot=[cx, 38.2, cz], tier=2, y0=36.0)

    # ------------------------------------------------------------------ chestplate
    # stage 4: great pauldrons - a wide upper plate with a gold rim and two hanging lames, an ender eye in its face
    gr, gl = stage_pair(m, "stage4_greatPauldron", "Arm", (-8.0, 25.4, 0))
    sym(gr, gl, (-11.6, 24.4, -5.0), (7, 2, 10), "purpur", trim=("bottom",), plate="pauldron")
    sym(gr, gl, (-11.6, 23.8, -5.0), (7, 1, 10), "gold", band=True, inflate=0.25)
    sym(gr, gl, (-12.0, 21.6, -4.5), (2, 3, 9), "purpur", rot=[0, 0, 14], pivot=[-11.0, 24.0, 0], trim=("bottom",))
    sym(gr, gl, (-12.4, 19.2, -4.0), (2, 3, 8), "purpur", rot=[0, 0, 20], pivot=[-11.4, 21.6, 0], trim=("bottom",))
    sym(gr, gl, (-12.65, 24.9, -1.0), (1, 2, 2), "eye")
    # stage 5: the great pauldrons' rims lit, and a fan of energy plumes rising from each
    lr, ll = stage_pair(m, "stage5_pauldronPlumes", "Arm", (-8.0, 26.4, 0))
    sym(lr, ll, (-11.6, 23.8, -5.0), (7, 1, 10), "gold5", band=True, inflate=0.33)
    for (z, L, rx) in ((-2.0, 6, -28), (0.0, 7, -8), (2.0, 6, 14)):
        sym(lr, ll, (-10.6, 26.4, z - 0.5), (1, L, 1), "plume", rot=[rx, 0, 18], pivot=[-10.1, 26.4, z], tier=1,
            y0=26.4)

    # ------------------------------------------------------------------ leggings
    # stage 4: gold-framed purpur cuisses on the outer thighs, an ender eye in each
    cr, cl = stage_pair(m, "stage4_cuisse", "Leg", (-5.4, 9.0, 0))
    sym(cr, cl, (-5.6, 6.2, -2.6), (1, 4, 5), "purpur", trim=("left", "right", "bottom"))
    sym(cr, cl, (-5.85, 7.4, -0.6), (1, 2, 1), "eye")
    # stage 5: the cuisses' frames lit
    fr, fl = stage_pair(m, "stage5_litCuisse", "Leg", (-5.4, 9.0, 0))
    sym(fr, fl, (-5.6, 9.2, -2.6), (1, 1, 5), "gold5", inflate=0.08)
    sym(fr, fl, (-5.6, 6.2, -2.6), (1, 1, 5), "gold5", inflate=0.08)

    # ------------------------------------------------------------------ boots
    # stage 4: gold shin guards with an ender eye, over the boot's front
    sr, sl = stage_pair(m, "stage4_shinGuard", "Boot", (-2.4, 4.0, -4.2))
    sym(sr, sl, (-4.4, 1.8, -4.4), (4, 3, 1), "gold", trim=("top", "bottom"))
    sym(sr, sl, (-2.9, 2.4, -4.9), (1, 2, 1), "eye")
    # stage 5: the shin guards' frames lit
    lsr, lsl = stage_pair(m, "stage5_litShin", "Boot", (-2.4, 4.0, -4.2))
    sym(lsr, lsl, (-4.4, 1.8, -4.4), (4, 3, 1), "gold5", inflate=0.12)
    # stage 5: the cape's hem lit (it sways with the cape)
    hem = stage_bone(m, "stage5_capeHem", "capeLower", (0, 3.0, 4.85))
    cube(hem, (-5.5, 3.0, 4.35), (11, 1, 1), "gold5", band=True, inflate=0.12)
'''

EDITS = [
    ("    build_stage_parts(m)\n    return m\n", "    build_stage_parts(m)\n    build_stage45_parts(m)\n    return m\n"),
    ("\n\n# =============================================================================== shaders\n",
     PARTS + "\n\n# =============================================================================== shaders\n"),
    ('    return {"purpur": purpur, "gold": gold, "eye": eye, "helm": helm, "plume": plume, "cape": cape, "dark": dark,\n'
     '            "crown": crown, "feather": feather, "ecore": ecore, "ecage": ecage}\n',
     '    lit = ECORE[4]                                  # stage V: trims glowing in ender violet\n'
     '    return {"purpur": purpur, "gold": gold, "eye": eye, "helm": helm, "plume": plume, "cape": cape, "dark": dark,\n'
     '            "crown": crown, "feather": feather, "ecore": ecore, "ecage": ecage,\n'
     '            "gold5": M.edge_glow(gold, lit)}\n'),
    ('    c.f("stage2_plumeTail", "rotation", lambda t: [2.0 * math.sin(w * t + 1.2), 0, 1.5 * math.sin(w * t + 2.0)])\n'
     '    return [c]\n',
     '    c.f("stage2_plumeTail", "rotation", lambda t: [2.0 * math.sin(w * t + 1.2), 0, 1.5 * math.sin(w * t + 2.0)])\n'
     '    c.f("stage5_enderRing", "rotation", lambda t: [0, -360.0 * t / T, 0])  # the ender ring circles the crest\n'
     '    c.f("stage5_enderRing", "position", lambda t: [0, 0.25 * math.sin(w * t), 0])\n'
     '    return [c]\n'),
]
for old, new in EDITS:
    assert s.count(old) == 1, old[:80]
    s = s.replace(old, new)
p.write_bytes(s.replace("\n", "\r\n").encode("utf-8"))
print("imperial: stages IV and V")
```

Run: `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t14/imperial45.py tools/art/armor/imperial_armor.py`
Expected: `imperial: stages IV and V`.

- [ ] **Step 3: Build, validate, prove**

Run: `cd tools/art/armor && python -B imperial_armor.py --preview 2>&1 | grep -v "^wrote" ; python -B validate.py | tail -1 ; python -B validate.py | grep "  imperial" ; cd ../../.. && python -I tools/art/armor/stage_proof.py HEAD imperial && python -I tools/art/armor/plane_scan.py`
Expected: `imperial_armor: 186 cubes, uv 128x256, png 256x512`; `0 error(s), 0 warning(s)`; the set's info lines (its PNG sizes, glow texels, the bones its idle clip animates: the new spinning or swaying stage V bone among them, its max reach); `STAGE PROOF OK (4 checks)` (the geo without its 16 stage IV/V bones and with its old texture height equals the old geo; the animation without them equals the old one; every texture's and glowmask's old region is pixel-identical, nothing below it outside the IV/V cubes' footprints); `120 plane faces-pairs checked, 0 suspicious`.

If `validate.py` warns about a reach, pull the part in (or shorten it) and rebuild; if the proof fails, a stage IV/V bone was created before an older bone or a base cube's parameters changed: fix the script, never the proof.

- [ ] **Step 4: The renders for the coordinator**

The committed sheets show every stage: `tools/art/armor/preview/imperial_stages.png` (five columns: stage 1 with the stage bones hidden, then 2 to 5; rows front 3/4, back 3/4, side, helm 3/4, first-person arm) and `tools/art/armor/preview/imperial_views.png` (every bone shown). The in-game day and night shots follow in Task 21.

Run: `python -I -c "from PIL import Image; im=Image.open('tools/art/armor/preview/imperial_stages.png'); print(im.size)"`
Expected: `(1875, 1743)` (five columns of 375).

- [ ] **Step 5: The byte proof**

Run: `bash tools/art/proof/regen_all.sh > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t14/regen.log 2>&1; grep -c "exit 0" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t14/regen.log && ./gradlew runData && python -I tools/art/proof/hashes.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t14/after.sha && diff /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t14/before.sha /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t14/after.sha | grep "^[<>]" | sed 's/^. [0-9a-f]*  //' | sort -u`
Expected: `16`, then exactly these paths (in Windows form, as `hashes.py` writes them): the set's geo and animation, 2 texture and glowmask, the 5 previews named in **Files**, `tools\art\armor\preview\lineup_all_sets.png` and `tools\art\armor\preview\first_person_arms.png`. Nothing else: no other set's file, no boss's, no weapon's, no generated file. If anything else differs, stop and report it.

- [ ] **Step 6: The suite**

Run: `./gradlew runGameTestServer -PtestOnly='^c1_look:' && ./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t14/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t14/suite.log`
Expected: `All 2 required tests passed :)` (`stagePartsLiveInTheBand` now checks the Imperial set's band), then `All 1960 required tests passed :)`.

- [ ] **Step 7: The coordinator's look (stop here)**

Every proof and the suite have passed (Steps 3, 5 and 6), so the coordinator looks at a fully proven state (the coordinator's decision R5). Report status DONE_WITH_CONCERNS with the render paths (Step 4), the build line, validate's last line and the set's reach, the proof's and the scan's last lines, the byte proof's path list (Step 5) and the suite's count (Step 6), and wait for the coordinator's OK. A change the coordinator asks for: make it in `tools/art/armor/imperial_armor.py` (the patch script `S\t14\imperial45.py` is only the first draft; never run it again over the changed script), rerun Steps 3 to 6, report again. Do not commit before the OK.

- [ ] **Step 8: The tree; Encodings check** (header), with `t14`.

Run: `git status --short`
Expected: ` M` for `tools/art/armor/imperial_armor.py` and every file of Step 5's list.

- [ ] **Step 9: Commit**

Message file `S\t14\msg.txt`:

```
C1 Task 14: the Imperial armour's stage IV and V parts

Stage IV: gold crown spires with ender eyes, great pauldrons, cuisses, shin guards. Stage V: a spinning ender ring, energy plumes, lit pauldrons, cuisses, shins and cape hem; the glow in ender violet
(lit trims and glowing parts in the glowmask's band, drawn full bright
by the armour's AutoGlowingGeoLayer). Packed in the band below the
stage I-III atlas (128x128 to 128x256): stages I-III proven unchanged
(stage_proof), every other file byte-identical (hashes), no one-sided
plane.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add -A tools/art/armor src/main/resources/assets/celestialascent && git status --short && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t14/msg.txt`

---

### Task 15: Stellar armour art: the stage IV and V parts and the stage V glow

**Spec:** §1.6 (`stage4_*` and `stage5_*` bones that grow in like stages II and III: bigger shoulder plates, crown points, wing roots; at stage V parts glow in the set's colour, a full-bright layer). **Decisions:** E.1 (the band), E.2 (the content proof and the byte proof), E.4 (the plane scan after every set's art), E.5 (one task per set: its IV and V parts, the stage V glow, renders of every stage front and back for the coordinator, the proofs), E.7 (**this task runs every proof and the suite, then stops at the renders and waits for the coordinator's look before its commit**; the coordinator's decision R5: the look approves a fully proven state). **Adaptations:** A19, A20.

The Stellar set: midnight-navy plate scattered with tiny stars, white-gold trims, star wings, a floating star crown. Its parts follow the set's own stage II/III patterns (the helpers and materials its script already has), and every piece grows at both stages, so a single piece at IV or V shows something new wherever it is worn:
- **Stage IV:** two pairs of tall white-gold rays rising from the temples behind the diadem (`stage4_crownRays`); armoured white-gold wing roots over the wing mount with star gems (`stage4_wingRoots`); great eight-point star plates on the pauldrons, outside the stage II stars (`stage4_greatStarR/L`); star plates on the outer thighs (`stage4_thighStarR/L`); a star cross of rays on each shin (`stage4_shinCrossR/L`).
- **Stage V:** a second, wider constellation ring behind the stage III halo, six star sprites and twelve ring links, turning the other way (`stage5_constellation`); stars at the wing tips, flapping with the wings (`stage5_wingStarR/L`, children of `wingR`/`wingL`); the pauldron ridges, the belt, the leg belts and the boot cuffs glowing white-gold (`stage5_litRidgeR/L`, `stage5_litBelt`, `stage5_litLegBeltR/L`, `stage5_litCuffR/L`).
- **The glow:** starlight (`STAR`, 255/248/222): `wgold5`, `mats.edge_glow` on the set's white gold; the star sprites glow as the halo's do. They land in the glowmask's band; GeckoLib's `AutoGlowingGeoLayer` (on every armour renderer already) draws them full bright, and only while their bones show (the layer re-renders the same visible bones). No Java is needed.

The planner ran this task's script in a scratch copy of `tools/art/armor` and the armour assets (on top of the earlier sets' tasks): `stellar_armor.py --preview` printed `stellar_armor: 210 cubes, uv 128x256, png 256x512`; `validate.py` ended `0 error(s), 0 warning(s)` with the set's max non-wing reach [4.9, 7.2, 4.9] px; the stage proof printed `STAGE PROOF OK (4 checks)`; the plane scan found none suspicious. Cubes 155 → 210, bones 26 → 44 (18 of them stage IV/V), atlas 128×128 → 128×256 (PNG 256×256 → 256×512), 5860 → 8708 glow texels. The constellation's star sprites and the wing stars are zero-thickness planes (the set's `sprite` shader paints both faces, `mats.plane_face`): the plane scan's count rises from 120 to 130, none suspicious.

The coordinates are a working baseline (header, "Art"): refine shapes and colours freely if the renders call for it, keeping every bone name and prefix, the bones' order (all IV/V bones after every other), the reach limits (`validate.py`: 7.5 px beyond the body box, wings excepted only for bones named `wing*`), and every proof.

**Files:**
- Modify: `tools/art/armor/stellar_armor.py` (CRLF in the working copy: through the patch script below)
- Regenerated: `src/main/resources/assets/celestialascent/geo/item/armor/stellar_armor.geo.json`, `animations/item/armor/stellar_armor.animation.json`, `textures/item/armor/stellar_armor.png`, `textures/item/armor/stellar_armor_glowmask.png`
- Regenerated previews: `tools/art/armor/preview/stellar_details.png`, `tools/art/armor/preview/stellar_idle.png`, `tools/art/armor/preview/stellar_stages.png`, `tools/art/armor/preview/stellar_texture.png`, `tools/art/armor/preview/stellar_views.png`, `tools/art/armor/preview/lineup_all_sets.png`, `tools/art/armor/preview/first_person_arms.png` (these two render every set with every bone)
- Create (scratch): `S\t15\stellar45.py`

- [ ] **Step 1: The hashes before**

Run: `mkdir -p /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t15 && python -I tools/art/proof/hashes.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t15/before.sha`
Expected: `<n> files` (the same count as Task 12's last hash, plus whatever earlier art tasks added: none add files but Task 18).

- [ ] **Step 2: The parts**

Create `S\t15\stellar45.py`:

```python
"""Stellar armour stages IV and V: the parts, their lit trim and the constellation ring's spin. CRLF kept.
python -I stellar45.py STELLAR_ARMOR_PY"""
import pathlib
import sys

p = pathlib.Path(sys.argv[1])
b = p.read_bytes()
assert b.count(b"\r\n") == b.count(b"\n")
s = b.decode("utf-8").replace("\r\n", "\n")

PARTS = '''

def build_stage45_parts(m):
    """Stages IV and V (created after every stage II/III bone, packed in the band below the I-III atlas). IV: white-gold
    crown rays at the temples, armoured wing roots, great star plates on the pauldrons, star plates on the thighs and
    star crosses on the shins. V: starlight - a second, wider constellation ring behind the halo, stars at the wing tips,
    and the pauldron ridges, the belt and the boot cuffs glowing white-gold (wgold5)."""
    # ------------------------------------------------------------------ helmet
    # stage 4: two tall white-gold rays rising from the temples, behind the diadem
    cr = stage_bone(m, "stage4_crownRays", "armorHead", (0, 31.0, -2.6))
    for side in (-1, 1):
        cr.spike((4.6 * side, 31.0, -2.6), (0.42 * side, 1.0, 0.12), 6, 2, "ray", segs=[0.5, 0.6], taper=0.5)
        cr.spike((3.0 * side, 32.4, -3.6), (0.2 * side, 1.0, 0.0), 4, 2, "ray", segs=[0.5, 0.6], taper=0.5)
    # stage 5: a second constellation ring, wider than the stage III halo, of six star sprites (it turns the other way)
    cn = stage_bone(m, "stage5_constellation", "armorHead", (0, 31.5, 7.6))
    R = 6.4
    for k in range(6):
        a = math.radians(k * 60.0 + 30.0)
        cx, cy = round(R * math.sin(a), 3), round(31.5 + R * math.cos(a), 3)
        cube(cn, (cx - 1.5, cy - 1.5, 7.6), (3, 3, 0), "sprite", plane="north", tier=1)
    for k in range(12):
        a = k * 30.0
        cx, cy = R * math.sin(math.radians(a)), 31.5 + R * math.cos(math.radians(a))
        cube(cn, (cx - 0.5, cy - 0.5, 7.3), (1, 1, 1), "ring", rot=[0, 0, a], pivot=[cx, cy, 7.8])

    # ------------------------------------------------------------------ chestplate
    # stage 4: armoured wing roots - white-gold plates over the wing mount, a star gem in each
    wr = stage_bone(m, "stage4_wingRoots", "armorBody", (0, 21.0, 4.4))
    sym(wr, wr, (-3.6, 18.2, 3.6), (2, 5, 2), "wgold")
    sym_boxc(wr, wr, (-2.6, 21.0, 5.7), (1, 1, 1), "gem", rot=[0, 0, 45], inflate=0.12)
    # stage 4: great star plates on the pauldrons, outside the stage II stars
    gr, gl = stage_pair(m, "stage4_greatStar", "Arm", (-11.6, 23.0, 0))
    sym_octagram(gr, gl, (-11.7, 23.0, 0.0), 6, "x")
    # stage 5: the pauldron ridges and the belt glow white-gold; stars ride the wing tips (they flap with the wings)
    lr, ll = stage_pair(m, "stage5_litRidge", "Arm", (-7.5, 25.3, 0))
    sym(lr, ll, (-8.0, 24.8, -3.5), (1, 1, 7), "wgold5", inflate=0.16)
    lb = stage_bone(m, "stage5_litBelt", "armorBody", (0, 12.8, 0))
    cube(lb, (-5, 12.3, -3.6), (10, 1, 7), "wgold5", inflate=0.14)
    for side, nm in ((-1, "R"), (1, "L")):
        ws = stage_bone(m, f"stage5_wingStar{nm}", f"wing{nm}", (8.6 * side, 29.6, 4.6))
        sprite_star(ws, (8.6 * side, 29.6, 4.6), 3, tier=0)

    # ------------------------------------------------------------------ leggings
    # stage 4: star plates on the outer thighs
    tr, tl = stage_pair(m, "stage4_thighStar", "Leg", (-5.6, 7.6, 0))
    sym_octagram(tr, tl, (-5.7, 7.6, 0.0), 3, "x", gem=False)
    # stage 5: the leg belts glow white-gold
    lgr, lgl = stage_pair(m, "stage5_litLegBelt", "Leg", (-2.5, 11.4, 0))
    sym(lgr, lgl, (-5.0, 10.4, -3.5), (5, 2, 7), "wgold5", inflate=0.12)

    # ------------------------------------------------------------------ boots
    # stage 4: a star cross of rays on each shin guard
    sr, sl = stage_pair(m, "stage4_shinCross", "Boot", (-2.5, 3.2, -4.3))
    sym_boxc(sr, sl, (-2.5, 3.1, -4.3), (1, 4, 1), "ray")
    sym_boxc(sr, sl, (-2.5, 3.1, -4.3), (3, 1, 1), "ray", inflate=0.05)
    # stage 5: the boot cuffs glow white-gold
    cr5, cl5 = stage_pair(m, "stage5_litCuff", "Boot", (-2.5, 5.7, 0))
    sym(cr5, cl5, (-5.1, 5.2, -3.5), (5, 1, 7), "wgold5", inflate=0.18)
'''

EDITS = [
    ("    build_stage_parts(m)\n    return m\n", "    build_stage_parts(m)\n    build_stage45_parts(m)\n    return m\n"),
    ("\n\n# =============================================================================== shaders\n",
     PARTS + "\n\n# =============================================================================== shaders\n"),
    ('    return {"navy": navy, "helm": helm, "visor": visor, "wgold": wgold, "gem": gem, "star": star, "ray": ray,\n'
     '            "blade": blade, "sprite": sprite, "ring": ring, "wingplane": wingplane}\n',
     '    return {"navy": navy, "helm": helm, "visor": visor, "wgold": wgold, "gem": gem, "star": star, "ray": ray,\n'
     '            "blade": blade, "sprite": sprite, "ring": ring, "wingplane": wingplane,\n'
     '            "wgold5": M.edge_glow(wgold, STAR)}           # stage V: trims glowing in starlight\n'),
    ('    c.f("stage3_halo", "rotation", lambda t: [0, 0, 60.0 * t / T])         # 6-fold halo: seamless loop\n'
     '    return [c]\n',
     '    c.f("stage3_halo", "rotation", lambda t: [0, 0, 60.0 * t / T])         # 6-fold halo: seamless loop\n'
     '    c.f("stage5_constellation", "rotation", lambda t: [0, 0, -60.0 * t / T])  # the wider ring turns the other way\n'
     '    return [c]\n'),
]
for old, new in EDITS:
    assert s.count(old) == 1, old[:80]
    s = s.replace(old, new)
p.write_bytes(s.replace("\n", "\r\n").encode("utf-8"))
print("stellar: stages IV and V")
```

Run: `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t15/stellar45.py tools/art/armor/stellar_armor.py`
Expected: `stellar: stages IV and V`.

- [ ] **Step 3: Build, validate, prove**

Run: `cd tools/art/armor && python -B stellar_armor.py --preview 2>&1 | grep -v "^wrote" ; python -B validate.py | tail -1 ; python -B validate.py | grep "  stellar" ; cd ../../.. && python -I tools/art/armor/stage_proof.py HEAD stellar && python -I tools/art/armor/plane_scan.py`
Expected: `stellar_armor: 210 cubes, uv 128x256, png 256x512`; `0 error(s), 0 warning(s)`; the set's info lines (its PNG sizes, glow texels, the bones its idle clip animates: the new spinning or swaying stage V bone among them, its max reach); `STAGE PROOF OK (4 checks)` (the geo without its 18 stage IV/V bones and with its old texture height equals the old geo; the animation without them equals the old one; every texture's and glowmask's old region is pixel-identical, nothing below it outside the IV/V cubes' footprints); `130 plane faces-pairs checked, 0 suspicious`.

If `validate.py` warns about a reach, pull the part in (or shorten it) and rebuild; if the proof fails, a stage IV/V bone was created before an older bone or a base cube's parameters changed: fix the script, never the proof.

- [ ] **Step 4: The renders for the coordinator**

The committed sheets show every stage: `tools/art/armor/preview/stellar_stages.png` (five columns: stage 1 with the stage bones hidden, then 2 to 5; rows front 3/4, back 3/4, side, helm 3/4, first-person arm) and `tools/art/armor/preview/stellar_views.png` (every bone shown). The in-game day and night shots follow in Task 21.

Run: `python -I -c "from PIL import Image; im=Image.open('tools/art/armor/preview/stellar_stages.png'); print(im.size)"`
Expected: `(1875, 1743)` (five columns of 375).

- [ ] **Step 5: The byte proof**

Run: `bash tools/art/proof/regen_all.sh > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t15/regen.log 2>&1; grep -c "exit 0" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t15/regen.log && ./gradlew runData && python -I tools/art/proof/hashes.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t15/after.sha && diff /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t15/before.sha /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t15/after.sha | grep "^[<>]" | sed 's/^. [0-9a-f]*  //' | sort -u`
Expected: `16`, then exactly these paths (in Windows form, as `hashes.py` writes them): the set's geo and animation, 2 texture and glowmask, the 5 previews named in **Files**, `tools\art\armor\preview\lineup_all_sets.png` and `tools\art\armor\preview\first_person_arms.png`. Nothing else: no other set's file, no boss's, no weapon's, no generated file. If anything else differs, stop and report it.

- [ ] **Step 6: The suite**

Run: `./gradlew runGameTestServer -PtestOnly='^c1_look:' && ./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t15/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t15/suite.log`
Expected: `All 2 required tests passed :)` (`stagePartsLiveInTheBand` now checks the Stellar set's band), then `All 1960 required tests passed :)`.

- [ ] **Step 7: The coordinator's look (stop here)**

Every proof and the suite have passed (Steps 3, 5 and 6), so the coordinator looks at a fully proven state (the coordinator's decision R5). Report status DONE_WITH_CONCERNS with the render paths (Step 4), the build line, validate's last line and the set's reach, the proof's and the scan's last lines, the byte proof's path list (Step 5) and the suite's count (Step 6), and wait for the coordinator's OK. A change the coordinator asks for: make it in `tools/art/armor/stellar_armor.py` (the patch script `S\t15\stellar45.py` is only the first draft; never run it again over the changed script), rerun Steps 3 to 6, report again. Do not commit before the OK.

- [ ] **Step 8: The tree; Encodings check** (header), with `t15`.

Run: `git status --short`
Expected: ` M` for `tools/art/armor/stellar_armor.py` and every file of Step 5's list.

- [ ] **Step 9: Commit**

Message file `S\t15\msg.txt`:

```
C1 Task 15: the Stellar armour's stage IV and V parts

Stage IV: crown rays, armoured wing roots, great star plates, thigh stars, shin crosses. Stage V: a second constellation ring, wing-tip stars, lit ridges, belts and cuffs; the glow in starlight
(lit trims and glowing parts in the glowmask's band, drawn full bright
by the armour's AutoGlowingGeoLayer). Packed in the band below the
stage I-III atlas (128x128 to 128x256): stages I-III proven unchanged
(stage_proof), every other file byte-identical (hashes), no one-sided
plane.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add -A tools/art/armor src/main/resources/assets/celestialascent && git status --short && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t15/msg.txt`

---

### Task 16: Void armour art: the stage IV and V parts and the stage V glow

**Spec:** §1.6 (`stage4_*` and `stage5_*` bones that grow in like stages II and III: bigger shoulder plates, crown points, wing roots; at stage V parts glow in the set's colour, a full-bright layer). **Decisions:** E.1 (the band), E.2 (the content proof and the byte proof), E.4 (the plane scan after every set's art), E.5 (one task per set: its IV and V parts, the stage V glow, renders of every stage front and back for the coordinator, the proofs), E.7 (**this task runs every proof and the suite, then stops at the renders and waits for the coordinator's look before its commit**; the coordinator's decision R5: the look approves a fully proven state). **Adaptations:** A19, A20.

The Void set: near-black void plate with glowing magenta cracks, a hood, obsidian shards and spectral plates. Its parts follow the set's own stage II/III patterns (the helpers and materials its script already has), and every piece grows at both stages, so a single piece at IV or V shows something new wherever it is worn:
- **Stage IV:** a crown of four obsidian shards rising from the back of the hood (`stage4_shardCrown`); great cracked rift pauldrons hanging over each shoulder with a void eye (`stage4_riftPauldronR/L`); rift plates on the outer thighs with a void eye (`stage4_riftThighR/L`); obsidian shard blades rising from the shins (`stage4_shinBladeR/L`).
- **Stage V:** a ring of eight spectral shards circling the head, spinning in the idle clip (`stage5_shardRing`); the rift pauldrons rimmed with magenta light (`stage5_litRiftR/L`); spectral wings, ghost plates fanning back from the shoulder blades and swaying (`stage5_spectralWingR/L`); the thigh plates and the boot cuffs rimmed with magenta light (`stage5_litThighR/L`, `stage5_litCuffR/L`).
- **The glow:** void magenta (`CRACK[3]`): `vplate5`, `mats.edge_glow` on the set's void plate; the spectral shards' ridges and tips glow as the crest's do. They land in the glowmask's band; GeckoLib's `AutoGlowingGeoLayer` (on every armour renderer already) draws them full bright, and only while their bones show (the layer re-renders the same visible bones). No Java is needed.

The planner ran this task's script in a scratch copy of `tools/art/armor` and the armour assets (on top of the earlier sets' tasks): `void_armor.py --preview` printed `void_armor: 185 cubes, uv 128x256, png 256x512`; `validate.py` ended `0 error(s), 0 warning(s)` with the set's max non-wing reach [6.52, 6.69, 4.93] px; the stage proof printed `STAGE PROOF OK (4 checks)`; the plane scan found none suspicious. Cubes 137 → 185, bones 27 → 43 (16 of them stage IV/V), atlas 128×128 → 128×256 (PNG 256×256 → 256×512), 4809 → 7548 glow texels. The shard ring's spectral shards are crossed planes (`cross_sprite`, the `sshard` shader paints both faces): the plane scan's count rises from 130 to 146, none suspicious.

The coordinates are a working baseline (header, "Art"): refine shapes and colours freely if the renders call for it, keeping every bone name and prefix, the bones' order (all IV/V bones after every other), the reach limits (`validate.py`: 7.5 px beyond the body box, wings excepted only for bones named `wing*`), and every proof.

**Files:**
- Modify: `tools/art/armor/void_armor.py` (CRLF in the working copy: through the patch script below)
- Regenerated: `src/main/resources/assets/celestialascent/geo/item/armor/void_armor.geo.json`, `animations/item/armor/void_armor.animation.json`, `textures/item/armor/void_armor.png`, `textures/item/armor/void_armor_glowmask.png`
- Regenerated previews: `tools/art/armor/preview/void_details.png`, `tools/art/armor/preview/void_idle.png`, `tools/art/armor/preview/void_stages.png`, `tools/art/armor/preview/void_texture.png`, `tools/art/armor/preview/void_views.png`, `tools/art/armor/preview/lineup_all_sets.png`, `tools/art/armor/preview/first_person_arms.png` (these two render every set with every bone)
- Create (scratch): `S\t16\void45.py`

- [ ] **Step 1: The hashes before**

Run: `mkdir -p /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t16 && python -I tools/art/proof/hashes.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t16/before.sha`
Expected: `<n> files` (the same count as Task 12's last hash, plus whatever earlier art tasks added: none add files but Task 18).

- [ ] **Step 2: The parts**

Create `S\t16\void45.py`:

```python
"""Void armour stages IV and V: the parts, their lit trim and the shard ring's spin. CRLF kept.
python -I void45.py VOID_ARMOR_PY"""
import pathlib
import sys

p = pathlib.Path(sys.argv[1])
b = p.read_bytes()
assert b.count(b"\r\n") == b.count(b"\n")
s = b.decode("utf-8").replace("\r\n", "\n")

PARTS = '''

def build_stage45_parts(m):
    """Stages IV and V (created after every stage II/III bone, packed in the band below the I-III atlas). IV: a crown of
    obsidian shards on the hood, great cracked rift pauldrons with a void eye, rift plates on the thighs and shard blades
    on the shins. V: the void opens - a ring of spectral shards circling the head, spectral wings at the shoulder blades,
    and the rift pauldrons, thigh plates and boot cuffs rimmed with glowing magenta (vplate5)."""
    # ------------------------------------------------------------------ helmet
    # stage 4: a crown of obsidian shards rising from the back of the hood
    vc = stage_bone(m, "stage4_shardCrown", "armorHead", (0, 33.0, 1.6))
    for x, z, d, L in ((-3.8, 0.6, (-0.4, 1.0, 0.2), 4), (3.8, 0.6, (0.4, 1.0, 0.2), 4), (-1.9, 2.6, (-0.2, 1.0, 0.45), 5),
                       (1.9, 2.6, (0.2, 1.0, 0.45), 5)):
        vc.spike((x, 32.8, z), d, L, 2, "shard", segs=[0.62, 0.45], side=-1 if x < 0 else 1)
    # stage 5: a ring of spectral shards circling the head (it spins in the idle clip)
    rg = stage_bone(m, "stage5_shardRing", "armorHead", (0, 34.2, 0))
    for k in range(8):
        a = math.radians(k * 45.0 + 22.5)
        sa, ca = math.sin(a), math.cos(a)
        cross_sprite(rg, (round(6.2 * sa, 3), 33.4, round(6.2 * ca, 3)), (0.2 * sa, 1.0, 0.2 * ca), 4, 2, "sshard")

    # ------------------------------------------------------------------ chestplate
    # stage 4: great rift pauldrons - a cracked void plate hanging over each shoulder with a void eye in its face
    pr, pl = stage_pair(m, "stage4_riftPauldron", "Arm", (-10.8, 25.4, 0))
    sym(pr, pl, (-12.4, 20.6, -5.0), (2, 5, 10), "vplate", rot=[0, 0, 10], pivot=[-10.8, 25.4, 0])
    sym(pr, pl, (-11.4, 25.2, -4.2), (4, 1, 8), "vplate")
    sym_boxc(pr, pl, (-13.0, 23.0, 0.0), (1, 2, 2), "core", inflate=0.08)
    # stage 5: the rift pauldrons rimmed with magenta light
    lr, ll = stage_pair(m, "stage5_litRift", "Arm", (-10.8, 25.4, 0))
    sym(lr, ll, (-12.4, 20.6, -5.0), (2, 5, 10), "vplate5", rot=[0, 0, 10], pivot=[-10.8, 25.4, 0], inflate=0.14)
    # stage 5: spectral wings - ghost plates fanning back from the shoulder blades
    for side, nm in ((-1, "R"), (1, "L")):
        wb = stage_bone(m, f"stage5_spectralWing{nm}", "armorBody", (2.4 * side, 22.6, 3.2))
        wb.rotation = [-12.0, -34.0 * side, 0.0]
        x0 = 2.4 if side > 0 else 2.4 * side - 7
        cube(wb, (x0, 14.6, 3.2), (7, 8, 1), "spectral")
        cube(wb, (x0 + (1 if side > 0 else 2), 11.6, 3.2), (4, 3, 1), "spectral")

    # ------------------------------------------------------------------ leggings
    # stage 4: rift plates on the outer thighs, a void eye set in each
    tr, tl = stage_pair(m, "stage4_riftThigh", "Leg", (-5.4, 9.0, 0))
    sym(tr, tl, (-5.7, 5.4, -2.5), (1, 5, 5), "vplate")
    sym_boxc(tr, tl, (-5.95, 8.0, 0.0), (1, 2, 2), "core", inflate=0.06)
    # stage 5: their rims lit
    ltr, ltl = stage_pair(m, "stage5_litThigh", "Leg", (-5.4, 9.0, 0))
    sym(ltr, ltl, (-5.7, 5.4, -2.5), (1, 5, 5), "vplate5", inflate=0.12)

    # ------------------------------------------------------------------ boots
    # stage 4: obsidian shard blades rising from the shins
    sr, sl = stage_pair(m, "stage4_shinBlade", "Boot", (-2.4, 3.4, -3.8))
    sym_spike(sr, sl, (-2.4, 3.6, -3.9), (0, 0.55, -1.0), 3, 2, "shard", segs=[0.62, 0.45])
    # stage 5: the boot cuffs rimmed with magenta light
    cr, cl = stage_pair(m, "stage5_litCuff", "Boot", (-2.4, 5.6, 0))
    sym(cr, cl, (-5.15, 5.0, -3.6), (5, 1, 7), "vplate5", inflate=0.16)
'''

EDITS = [
    ("    build_stage_parts(m)\n    return m\n", "    build_stage_parts(m)\n    build_stage45_parts(m)\n    return m\n"),
    ("\n\n# =============================================================================== shaders\n",
     PARTS + "\n\n# =============================================================================== shaders\n"),
    ('    return {"vplate": vplate, "hood": hood, "shard": shard, "core": core, "sshard": sshard, "spectral": spectral}\n',
     '    return {"vplate": vplate, "hood": hood, "shard": shard, "core": core, "sshard": sshard, "spectral": spectral,\n'
     '            "vplate5": M.edge_glow(vplate, CRACK[3])}  # stage V: rims glowing in void magenta\n'),
    ('        c.f(f"stage3_spectralTasset{s}", "position", lambda t: [0, 0, -0.3 - 0.3 * math.sin(w * t + 0.8)])\n'
     '    return [c]\n',
     '        c.f(f"stage3_spectralTasset{s}", "position", lambda t: [0, 0, -0.3 - 0.3 * math.sin(w * t + 0.8)])\n'
     '        c.f(f"stage5_spectralWing{s}", "rotation", lambda t, sd=side: [0, sd * -4.0 * (0.5 + 0.5 * math.sin(w * t)), 0])\n'
     '    c.f("stage5_shardRing", "rotation", lambda t: [0, 360.0 * t / T, 0])  # the shard ring circles the head\n'
     '    return [c]\n'),
]
for old, new in EDITS:
    assert s.count(old) == 1, old[:80]
    s = s.replace(old, new)
p.write_bytes(s.replace("\n", "\r\n").encode("utf-8"))
print("void: stages IV and V")
```

Run: `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t16/void45.py tools/art/armor/void_armor.py`
Expected: `void: stages IV and V`.

- [ ] **Step 3: Build, validate, prove**

Run: `cd tools/art/armor && python -B void_armor.py --preview 2>&1 | grep -v "^wrote" ; python -B validate.py | tail -1 ; python -B validate.py | grep "  void" ; cd ../../.. && python -I tools/art/armor/stage_proof.py HEAD void && python -I tools/art/armor/plane_scan.py`
Expected: `void_armor: 185 cubes, uv 128x256, png 256x512`; `0 error(s), 0 warning(s)`; the set's info lines (its PNG sizes, glow texels, the bones its idle clip animates: the new spinning or swaying stage V bone among them, its max reach); `STAGE PROOF OK (4 checks)` (the geo without its 16 stage IV/V bones and with its old texture height equals the old geo; the animation without them equals the old one; every texture's and glowmask's old region is pixel-identical, nothing below it outside the IV/V cubes' footprints); `146 plane faces-pairs checked, 0 suspicious`.

If `validate.py` warns about a reach, pull the part in (or shorten it) and rebuild; if the proof fails, a stage IV/V bone was created before an older bone or a base cube's parameters changed: fix the script, never the proof.

- [ ] **Step 4: The renders for the coordinator**

The committed sheets show every stage: `tools/art/armor/preview/void_stages.png` (five columns: stage 1 with the stage bones hidden, then 2 to 5; rows front 3/4, back 3/4, side, helm 3/4, first-person arm) and `tools/art/armor/preview/void_views.png` (every bone shown). The in-game day and night shots follow in Task 21.

Run: `python -I -c "from PIL import Image; im=Image.open('tools/art/armor/preview/void_stages.png'); print(im.size)"`
Expected: `(1875, 1743)` (five columns of 375).

- [ ] **Step 5: The byte proof**

Run: `bash tools/art/proof/regen_all.sh > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t16/regen.log 2>&1; grep -c "exit 0" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t16/regen.log && ./gradlew runData && python -I tools/art/proof/hashes.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t16/after.sha && diff /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t16/before.sha /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t16/after.sha | grep "^[<>]" | sed 's/^. [0-9a-f]*  //' | sort -u`
Expected: `16`, then exactly these paths (in Windows form, as `hashes.py` writes them): the set's geo and animation, 2 texture and glowmask, the 5 previews named in **Files**, `tools\art\armor\preview\lineup_all_sets.png` and `tools\art\armor\preview\first_person_arms.png`. Nothing else: no other set's file, no boss's, no weapon's, no generated file. If anything else differs, stop and report it.

- [ ] **Step 6: The suite**

Run: `./gradlew runGameTestServer -PtestOnly='^c1_look:' && ./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t16/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t16/suite.log`
Expected: `All 2 required tests passed :)` (`stagePartsLiveInTheBand` now checks the Void set's band), then `All 1960 required tests passed :)`.

- [ ] **Step 7: The coordinator's look (stop here)**

Every proof and the suite have passed (Steps 3, 5 and 6), so the coordinator looks at a fully proven state (the coordinator's decision R5). Report status DONE_WITH_CONCERNS with the render paths (Step 4), the build line, validate's last line and the set's reach, the proof's and the scan's last lines, the byte proof's path list (Step 5) and the suite's count (Step 6), and wait for the coordinator's OK. A change the coordinator asks for: make it in `tools/art/armor/void_armor.py` (the patch script `S\t16\void45.py` is only the first draft; never run it again over the changed script), rerun Steps 3 to 6, report again. Do not commit before the OK.

- [ ] **Step 8: The tree; Encodings check** (header), with `t16`.

Run: `git status --short`
Expected: ` M` for `tools/art/armor/void_armor.py` and every file of Step 5's list.

- [ ] **Step 9: Commit**

Message file `S\t16\msg.txt`:

```
C1 Task 16: the Void armour's stage IV and V parts

Stage IV: an obsidian shard crown, great rift pauldrons, rift thighs, shin blades. Stage V: a spinning ring of spectral shards, spectral wings, lit rifts, thighs and cuffs; the glow in void magenta
(lit trims and glowing parts in the glowmask's band, drawn full bright
by the armour's AutoGlowingGeoLayer). Packed in the band below the
stage I-III atlas (128x128 to 128x256): stages I-III proven unchanged
(stage_proof), every other file byte-identical (hashes), no one-sided
plane.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add -A tools/art/armor src/main/resources/assets/celestialascent && git status --short && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t16/msg.txt`

---

### Task 17: Ascendant armour art: the stage IV and V parts and the stage V glow

**Spec:** §1.6 (`stage4_*` and `stage5_*` bones that grow in like stages II and III: bigger shoulder plates, crown points, wing roots; at stage V parts glow in the set's colour, a full-bright layer). **Decisions:** E.1 (the band), E.2 (the content proof and the byte proof), E.4 (the plane scan after every set's art), E.5 (one task per set: its IV and V parts, the stage V glow, renders of every stage front and back for the coordinator, the proofs), E.7 (**this task runs every proof and the suite, then stops at the renders and waits for the coordinator's look before its commit**; the coordinator's decision R5: the look approves a fully proven state). **Adaptations:** A19, A20.

The Ascendant set: pearl and gold plate, a halo, element gems, many feathered and luminous wings. Its parts follow the set's own stage II/III patterns (the helpers and materials its script already has), and every piece grows at both stages, so a single piece at IV or V shows something new wherever it is worn:
- **Stage IV:** stepped gold spires on the crown's four corners, each tipped with its element's gem, and a tall gold spire with a prism gem at its front (`stage4_crownSpires`); grand pauldrons, a wide pearl plate with a gold rim and an element gem (`stage4_grandPauldronR/L`); the four element gems set into the belt's front (`stage4_beltGems`); pearl greaves on the outer thighs (`stage4_greaveR/L`); gold sabaton crests with a prism gem (`stage4_sabatonCrestR/L`).
- **Stage V:** a wide ring of twelve light segments circling above the halo, spinning in the idle clip (`stage5_radiantRing`); the grand pauldrons' rims glowing (`stage5_litPauldronR/L`); a ring of eight lights turning round the heart gem (`stage5_sunRing`); the greaves' rims and the boot cuffs glowing (`stage5_litGreaveR/L`, `stage5_litCuffR/L`).
- **The glow:** the halo's light (`LIGHT[5]`): `gold5`, `mats.edge_glow` on the set's gold; the ring segments use the halo's own glowing shader. They land in the glowmask's band; GeckoLib's `AutoGlowingGeoLayer` (on every armour renderer already) draws them full bright, and only while their bones show (the layer re-renders the same visible bones). No Java is needed.

The planner ran this task's script in a scratch copy of `tools/art/armor` and the armour assets (on top of the earlier sets' tasks): `ascendant_armor.py --preview` printed `ascendant_armor: 243 cubes, uv 256x256, png 512x512`; `validate.py` ended `0 error(s), 0 warning(s)` with the set's max non-wing reach [5.0, 7.45, 7.19] px (the front spire's prism gem sits 7.45 px above the head box, inside the 7.5 limit); the stage proof printed `STAGE PROOF OK (4 checks)`; the plane scan found none suspicious. Cubes 178 → 243, bones 33 → 49 (16 of them stage IV/V), atlas 256×128 → 256×256 (PNG 512×256 → 512×512), 8860 → 11336 glow texels. 

The coordinates are a working baseline (header, "Art"): refine shapes and colours freely if the renders call for it, keeping every bone name and prefix, the bones' order (all IV/V bones after every other), the reach limits (`validate.py`: 7.5 px beyond the body box, wings excepted only for bones named `wing*`), and every proof.

**Files:**
- Modify: `tools/art/armor/ascendant_armor.py` (CRLF in the working copy: through the patch script below)
- Regenerated: `src/main/resources/assets/celestialascent/geo/item/armor/ascendant_armor.geo.json`, `animations/item/armor/ascendant_armor.animation.json`, `textures/item/armor/ascendant_armor.png`, `textures/item/armor/ascendant_armor_glowmask.png`
- Regenerated previews: `tools/art/armor/preview/ascendant_details.png`, `tools/art/armor/preview/ascendant_idle.png`, `tools/art/armor/preview/ascendant_stages.png`, `tools/art/armor/preview/ascendant_texture.png`, `tools/art/armor/preview/ascendant_views.png`, `tools/art/armor/preview/lineup_all_sets.png`, `tools/art/armor/preview/first_person_arms.png` (these two render every set with every bone)
- Create (scratch): `S\t17\ascendant45.py`

- [ ] **Step 1: The hashes before**

Run: `mkdir -p /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t17 && python -I tools/art/proof/hashes.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t17/before.sha`
Expected: `<n> files` (the same count as Task 12's last hash, plus whatever earlier art tasks added: none add files but Task 18).

- [ ] **Step 2: The parts**

Create `S\t17\ascendant45.py`:

```python
"""Ascendant armour stages IV and V: the parts, their lit trim and the radiant ring's spin. CRLF kept.
python -I ascendant45.py ASCENDANT_ARMOR_PY"""
import pathlib
import sys

p = pathlib.Path(sys.argv[1])
b = p.read_bytes()
assert b.count(b"\r\n") == b.count(b"\n")
s = b.decode("utf-8").replace("\r\n", "\n")

PARTS = '''

def build_stage45_parts(m):
    """Stages IV and V (created after every stage II/III bone, packed in the band below the I-III atlas). IV: tall gold
    spires on the crown's corners and a prism spire at its front, grand pearl-and-gold pauldrons with an element gem, the
    four element gems on the belt, pearl greaves. V: radiance - a wide ring of light circling above the halo, a ring of
    light round the heart gem, and the grand pauldrons, greaves and boot cuffs trimmed with glowing light (gold5)."""
    # ------------------------------------------------------------------ helmet
    # stage 4: stepped gold spires on the crown's four corners, prism-tipped, and a tall prism spire at its front
    sp = stage_bone(m, "stage4_crownSpires", "armorHead", (0, 33.2, 0))
    for (x, z, el) in ((-5.9, -4.4, "magma"), (5.9, -4.4, "frost"), (-5.9, 5.6, "tide"), (5.9, 5.6, "storm")):
        for k, w in enumerate((2, 1, 1)):
            sp.boxb(x, 33.4 + k, z, w, 1, w, "gold")
        gem(sp, (x, 36.9, z), (1, 1, 1), el, rot=(0, 45, 0), inflate=0.15)
    for k, w in enumerate((3, 2, 2, 1)):
        sp.boxb(0, 34.4 + k, -6.0, w, 1, 1, "gold")
    gem(sp, (0, 38.8, -6.0), (1, 1, 1), "prism", rot=(0, 45, 0), inflate=0.15)
    # stage 5: a wide ring of light circling above the halo (it spins in the idle clip)
    rr = stage_bone(m, "stage5_radiantRing", "armorHead", (0, 37.4, 0))
    R = 7.0
    for k in range(12):
        a = k * 30.0
        cx, cz = R * math.sin(math.radians(a)), -R * math.cos(math.radians(a))
        cube(rr, (cx - 1.5, 36.9, cz - 0.5), (3, 1, 1), "halo", rot=[0, -a, 0], pivot=[cx, 37.4, cz])

    # ------------------------------------------------------------------ chestplate
    # stage 4: grand pauldrons - a wide pearl plate with a gold rim over each shoulder, an element gem on its face
    gr, gl = stage_pair(m, "stage4_grandPauldron", "Arm", (-8.0, 26.0, 0))
    sym(gr, gl, (-11.8, 25.2, -5.0), (7, 2, 10), "pearl", trim=("bottom",))
    sym(gr, gl, (-11.8, 24.6, -5.0), (7, 1, 10), "gold", band=True, inflate=0.25)
    gem(gr, (-12.4, 25.9, 0.0), (1, 2, 2), "magma", rot=(45, 0, 0), inflate=0.1)
    gem(gl, (12.4, 25.9, 0.0), (1, 2, 2), "frost", rot=(45, 0, 0), inflate=0.1)
    # stage 4: the four element gems set into the belt's front
    bg = stage_bone(m, "stage4_beltGems", "armorBody", (0, 12.8, -3.9))
    for x, el in ((-3.3, "magma"), (-1.1, "frost"), (1.1, "tide"), (3.3, "storm")):
        gem(bg, (x, 12.8, -3.95), (1, 1, 1), el, inflate=0.12)
    # stage 5: the grand pauldrons' rims glow; a ring of light round the heart gem
    lr, ll = stage_pair(m, "stage5_litPauldron", "Arm", (-8.0, 26.0, 0))
    sym(lr, ll, (-11.8, 24.6, -5.0), (7, 1, 10), "gold5", band=True, inflate=0.33)
    sr = stage_bone(m, "stage5_sunRing", "armorBody", (0, 19.8, -5.0))
    for k in range(8):
        a = k * 45.0
        cx, cy = 3.0 * math.sin(math.radians(a)), 19.8 + 3.0 * math.cos(math.radians(a))
        cube(sr, (cx - 0.5, cy - 0.5, -5.4), (1, 1, 1), "halo", rot=[0, 0, a], pivot=[cx, cy, -4.9])

    # ------------------------------------------------------------------ leggings
    # stage 4: pearl greaves on the outer thighs with a gold rim
    tr, tl = stage_pair(m, "stage4_greave", "Leg", (-5.4, 9.0, 0))
    sym(tr, tl, (-5.8, 5.2, -2.6), (1, 5, 5), "pearl", trim=("left", "right", "bottom"))
    # stage 5: the greaves' rims glow
    ltr, ltl = stage_pair(m, "stage5_litGreave", "Leg", (-5.4, 9.0, 0))
    sym(ltr, ltl, (-5.8, 5.2, -2.6), (1, 5, 5), "gold5", inflate=0.12)

    # ------------------------------------------------------------------ boots
    # stage 4: gold sabaton crests with a prism gem
    cr, cl = stage_pair(m, "stage4_sabatonCrest", "Boot", (-2.4, 1.2, -3.6))
    sym_rows(cr, cl, -2.9, [(1.4, -5.0, -1.0), (2.4, -4.2, -1.0)], "gold")
    gem(cr, (-2.4, 2.0, -4.6), (1, 1, 1), "prism", inflate=0.1)
    gem(cl, (2.4, 2.0, -4.6), (1, 1, 1), "prism", inflate=0.1)
    # stage 5: the boot cuffs glow
    lc, lcl = stage_pair(m, "stage5_litCuff", "Boot", (-2.4, 5.8, 0))
    sym(lc, lcl, (-5.1, 5.2, -3.5), (5, 1, 7), "gold5", inflate=0.18)
'''

EDITS = [
    ("    build_stage_parts(m)\n    return m\n", "    build_stage_parts(m)\n    build_stage45_parts(m)\n    return m\n"),
    ("\n\n# =============================================================================== shaders\n",
     PARTS + "\n\n# =============================================================================== shaders\n"),
    ('    return {"pearl": pearl, "gold": gold, "helm": helm, "mask": mask, "gem": gemsh, "halo": halo, "ray": ray,\n'
     '            "wing": wing, "hwing": hwing, "lwing": lwing}\n',
     '    return {"pearl": pearl, "gold": gold, "helm": helm, "mask": mask, "gem": gemsh, "halo": halo, "ray": ray,\n'
     '            "wing": wing, "hwing": hwing, "lwing": lwing,\n'
     '            "gold5": M.edge_glow(gold, LIGHT[5])}       # stage V: trims glowing with the halo\'s light\n'),
    ('    c.f("stage2_haloRays", "position", lambda t: [0, 0.35 * math.sin(w * t), 0])\n    return [c]\n',
     '    c.f("stage2_haloRays", "position", lambda t: [0, 0.35 * math.sin(w * t), 0])\n'
     '    c.f("stage5_radiantRing", "rotation", lambda t: [0, -120.0 * t / T, 0])  # 12-fold ring: seamless loop\n'
     '    c.f("stage5_sunRing", "rotation", lambda t: [0, 0, 90.0 * t / T])        # 8-fold: seamless loop\n'
     '    return [c]\n'),
]
for old, new in EDITS:
    assert s.count(old) == 1, old[:80]
    s = s.replace(old, new)
p.write_bytes(s.replace("\n", "\r\n").encode("utf-8"))
print("ascendant: stages IV and V")
```

Run: `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t17/ascendant45.py tools/art/armor/ascendant_armor.py`
Expected: `ascendant: stages IV and V`.

- [ ] **Step 3: Build, validate, prove**

Run: `cd tools/art/armor && python -B ascendant_armor.py --preview 2>&1 | grep -v "^wrote" ; python -B validate.py | tail -1 ; python -B validate.py | grep "  ascendant" ; cd ../../.. && python -I tools/art/armor/stage_proof.py HEAD ascendant && python -I tools/art/armor/plane_scan.py`
Expected: `ascendant_armor: 243 cubes, uv 256x256, png 512x512`; `0 error(s), 0 warning(s)`; the set's info lines (its PNG sizes, glow texels, the bones its idle clip animates: the new spinning or swaying stage V bone among them, its max reach); `STAGE PROOF OK (4 checks)` (the geo without its 16 stage IV/V bones and with its old texture height equals the old geo; the animation without them equals the old one; every texture's and glowmask's old region is pixel-identical, nothing below it outside the IV/V cubes' footprints); `146 plane faces-pairs checked, 0 suspicious`.

If `validate.py` warns about a reach, pull the part in (or shorten it) and rebuild; if the proof fails, a stage IV/V bone was created before an older bone or a base cube's parameters changed: fix the script, never the proof.

- [ ] **Step 4: The renders for the coordinator**

The committed sheets show every stage: `tools/art/armor/preview/ascendant_stages.png` (five columns: stage 1 with the stage bones hidden, then 2 to 5; rows front 3/4, back 3/4, side, helm 3/4, first-person arm) and `tools/art/armor/preview/ascendant_views.png` (every bone shown). The in-game day and night shots follow in Task 21.

Run: `python -I -c "from PIL import Image; im=Image.open('tools/art/armor/preview/ascendant_stages.png'); print(im.size)"`
Expected: `(1875, 1743)` (five columns of 375).

- [ ] **Step 5: The byte proof**

Run: `bash tools/art/proof/regen_all.sh > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t17/regen.log 2>&1; grep -c "exit 0" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t17/regen.log && ./gradlew runData && python -I tools/art/proof/hashes.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t17/after.sha && diff /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t17/before.sha /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t17/after.sha | grep "^[<>]" | sed 's/^. [0-9a-f]*  //' | sort -u`
Expected: `16`, then exactly these paths (in Windows form, as `hashes.py` writes them): the set's geo and animation, 2 texture and glowmask, the 5 previews named in **Files**, `tools\art\armor\preview\lineup_all_sets.png` and `tools\art\armor\preview\first_person_arms.png`. Nothing else: no other set's file, no boss's, no weapon's, no generated file. If anything else differs, stop and report it.

- [ ] **Step 6: The strict test: every set has its stage IV and V parts and its stage V glow**

With the fifth set done, add to `src/main/java/com/celestialascent/test/ArmorLookTests.java`:

```java

    /** The armour's main bones per piece, for "every piece grows" (GeckoLib's GeoArmorRenderer bone contract). */
    static final Map<String, List<String>> PIECES = Map.of("helmet", List.of("armorHead"), "chestplate", List.of("armorBody", "armorRightArm", "armorLeftArm"),
            "leggings", List.of("armorRightLeg", "armorLeftLeg"), "boots", List.of("armorRightBoot", "armorLeftBoot"));

    /** The main bone a bone hangs under (itself for a main bone), following its parents. */
    static String mainOf(Map<String, JsonObject> bones, String name) {
        for (int depth = 0; depth < 64 && name != null; depth++) {
            for (List<String> mains : PIECES.values()) if (mains.contains(name)) return name;
            JsonObject b = bones.get(name);
            name = b == null || !b.has("parent") ? null : b.get("parent").getAsString();
        }
        return null;
    }

    /**
     * Spec §1.6, decision E.5: each of the five sets has stage IV and stage V bones on every piece (helmet, chestplate,
     * leggings, boots: a single piece at IV or V shows something new), and every texture's glowmask lights texels inside its
     * stage V cubes' footprints (the stage V glow, drawn full bright by AutoGlowingGeoLayer).
     */
    @GameTest(template = CoreTests.FLOOR, batch = LOOK)
    public static void everySetGrowsAndGlowsAtStagesFourAndFive(GameTestHelper h) {
        List<String> problems = new ArrayList<>();
        for (var e : SETS.entrySet()) {
            JsonObject g = geo(h, e.getKey());
            int tw = g.getAsJsonObject("description").get("texture_width").getAsInt();
            Map<String, JsonObject> bones = new java.util.HashMap<>();
            for (JsonElement be : g.getAsJsonArray("bones")) bones.put(be.getAsJsonObject().get("name").getAsString(), be.getAsJsonObject());
            for (int stage : new int[]{4, 5}) {
                for (var piece : PIECES.entrySet()) {
                    boolean found = bones.keySet().stream().anyMatch(n -> Stages.boneStage(n) == stage && piece.getValue().contains(mainOf(bones, n)));
                    if (!found) problems.add(e.getKey() + ": no stage " + stage + " part on the " + piece.getKey());
                }
            }
            for (String variant : e.getValue()) {
                BufferedImage glow = png(h, ASSETS + "textures/item/armor/" + e.getKey() + "_armor" + variant + "_glowmask.png");
                int k = glow.getWidth() / tw, lit = 0;
                for (JsonObject b : bones.values()) {
                    if (Stages.boneStage(b.get("name").getAsString()) != 5 || !b.has("cubes")) continue;
                    for (JsonElement ce : b.getAsJsonArray("cubes")) {
                        JsonObject c = ce.getAsJsonObject();
                        int u = c.getAsJsonArray("uv").get(0).getAsInt(), v = c.getAsJsonArray("uv").get(1).getAsInt();
                        int w = (int) Math.floor(c.getAsJsonArray("size").get(0).getAsDouble() + 1e-6), hh = (int) Math.floor(c.getAsJsonArray("size").get(1).getAsDouble() + 1e-6),
                                d = (int) Math.floor(c.getAsJsonArray("size").get(2).getAsDouble() + 1e-6);
                        for (int y = v * k; y < (v + d + hh) * k && y < glow.getHeight(); y++) {
                            for (int x = u * k; x < (u + 2 * (d + w)) * k && x < glow.getWidth(); x++) if ((glow.getRGB(x, y) >>> 24) == 0xFF) lit++;
                        }
                    }
                }
                if (lit == 0) problems.add(e.getKey() + variant + ": no stage V glow");
            }
        }
        CoreTests.eq(h, List.of(), problems, "the five sets at stages IV and V");
        h.succeed();
    }
```

- [ ] **Step 7: The suite**

Run: `./gradlew runGameTestServer -PtestOnly='^c1_look:' && ./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t17/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t17/suite.log`
Expected: `All 3 required tests passed :)` (`stagePartsLiveInTheBand` now checks every set's band, and Step 6's test), then `All 1961 required tests passed :)`.

Mutation check. Never `git checkout --` a set script here: it throws away the script's uncommitted state, refinements included (the coordinator's decision R6). Copy the script aside, rename the part in it, rebuild, see the strict test fail, copy it back:

```bash
cp tools/art/armor/ascendant_armor.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t17/ascendant_armor.kept.py
python -I -c "import pathlib,sys;p=pathlib.Path(sys.argv[1]);b=p.read_bytes();assert b.count(b'stage5_litCuff')==1;p.write_bytes(b.replace(b'stage5_litCuff',b'stage4_litCuff'))" tools/art/armor/ascendant_armor.py
```

Rerun Step 3 and run `./gradlew runGameTestServer -PtestOnly='^c1_look:everyset'`. Expected: FAIL, `ascendant: no stage 5 part on the boots`. Then `cp /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t17/ascendant_armor.kept.py tools/art/armor/ascendant_armor.py` and rerun Steps 3 and 5 (the byte proof lists the same paths as before the mutation, and `git diff --stat -- tools/art/armor/ascendant_armor.py` is what it was).

- [ ] **Step 8: The coordinator's look (stop here)**

Every proof, the strict test and the suite have passed (Steps 3, 5, 6 and 7), so the coordinator looks at a fully proven state (the coordinator's decision R5). Report status DONE_WITH_CONCERNS with the render paths (Step 4), the build line, validate's last line and the set's reach, the proof's and the scan's last lines, the byte proof's path list (Step 5) and the suite's count (Step 7), and wait for the coordinator's OK. A change the coordinator asks for: make it in `tools/art/armor/ascendant_armor.py` (the patch script `S\t17\ascendant45.py` is only the first draft; never run it again over the changed script), rerun Steps 3 to 7 (the mutation check once more only if the change touches a stage V bone of the boots), report again. Do not commit before the OK.

- [ ] **Step 9: The tree; Encodings check** (header), with `t17`.

Run: `git status --short`
Expected: ` M` for `tools/art/armor/ascendant_armor.py`, `src/main/java/com/celestialascent/test/ArmorLookTests.java` and every file of Step 5's list.

- [ ] **Step 10: Commit**

Message file `S\t17\msg.txt`:

```
C1 Task 17: the Ascendant armour's stage IV and V parts

Stage IV: gem-tipped crown spires, grand pauldrons, belt gems, greaves, sabaton crests. Stage V: a wide ring of light, a sun ring round the heart, lit pauldrons, greaves and cuffs; the glow in the halo's light
(lit trims and glowing parts in the glowmask's band, drawn full bright
by the armour's AutoGlowingGeoLayer). Packed in the band below the
stage I-III atlas (256x128 to 256x256): stages I-III proven unchanged
(stage_proof), every other file byte-identical (hashes), no one-sided
plane.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add -A tools/art/armor src/main/resources/assets/celestialascent src/main/java/com/celestialascent/test/ArmorLookTests.java && git status --short && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t17/msg.txt`

---

### Task 18: The weapons' stage IV and V sprites, their models to stage 5

**Spec:** §1.6 (weapons: 30 new 2D sprites, `<id>_4` and `<id>_5`, and the titan weapons' gem layers for IV and V; the model overrides up to stage 5). **Decisions:** E.6 (fix `gen_weapons.py`: its `KeyError` at stage 4, its `== 3` checks become "stage ≥ 3" where stage III's features stay; draw `_4`/`_5` for all 15 weapons and the titan sword's and battleaxe's gem layers, 4 files; `ItemModelGen.weapons()` loops to 5; stages 1–3 byte-identical; one task, with a contact sheet for the coordinator), E.7 (**this task commits; the coordinator's look follows on the contact sheet**). **Adaptations:** A23 (what IV and V add on 16 by 16 pixels: stage IV a second glowing edge line (the sword's dark side, the battleaxe's inner edge), gems at the sword guard's tips, the battleaxe spike's glowing tip, the multitool's glowing pick and spade tips, one more sparkle, stronger tier ornaments (a fourth Stellar star, the Void cracks' bright cores, the Imperial inlay in glowing gold, a third titan facet); stage V a bright tip and a soft glow ring round the whole silhouette (`Roles.halo`, which the generator had but never used, now with the diagonals), in the tier's aura colour; on titan blades the ring sits on the tinted gem layer, so it takes the element's colour in game).

The planner ran the patch in a scratch copy at `fb8621d0`: every stage I–III sprite and gem layer and `celestial_oil.png` and `steadfast.png` rewrote byte-identical, the 34 new files appeared, and `tools/art/preview/weapons.png` grew to five columns per kind. The sprites stay 16 by 16 (D replaces them with 3D).

**Files:**
- Modify: `tools/art/gen_weapons.py` (CRLF in the working copy: through the patch script)
- Modify: `tools/art/build_all.py` (CRLF: `validate`'s stage loop, line 89)
- Modify: `src/main/java/com/celestialascent/datagen/ItemModelGen.java` (CRLF: line 51)
- Create: 30 sprites `src/main/resources/assets/celestialascent/textures/item/weapons/<tier>_<kind>_{4,5}.png` and 4 gem layers `titan_{sword,battleaxe}_gem_{4,5}.png`
- Modify: `tools/art/preview/weapons.png`
- Generated: `src/generated/resources/assets/celestialascent/models/item/`: the 15 weapons' base models (two more overrides each) and 30 new `<id>_stage4.json`/`<id>_stage5.json`
- Test: `src/main/java/com/celestialascent/test/WeaponLookTests.java` (new, LF, batch `c1_look`, 1 test)
- Create (scratch): `S\t18\weapons_patch.py`, `S\t18\tints.py`

- [ ] **Step 1: The hashes before**

Run: `mkdir -p /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t18 && python -I tools/art/proof/hashes.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t18/before.sha`
Expected: `<n> files`.

- [ ] **Step 2: The failing test**

Create `src/main/java/com/celestialascent/test/WeaponLookTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.Weapons;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** The weapons' look at stages IV and V (spec §1.6): a sprite per stage, the titan blades' gem layers, the models' overrides. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class WeaponLookTests {
    private WeaponLookTests() {}

    /**
     * Every one of the 15 weapons has a 16 by 16 sprite for each of the five stages (the titan sword and battleaxe a gem
     * layer too), and its item model overrides stage 2, 3, 4 and 5 in that order (the last match wins), each with its
     * stage's model.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ArmorLookTests.LOOK)
    public static void everyWeaponHasItsFiveSprites(GameTestHelper h) {
        List<String> problems = new ArrayList<>();
        int weapons = 0;
        for (Item item : Weapons.all()) {
            String id = BuiltInRegistries.ITEM.getKey(item).getPath();
            boolean gem = CelestialWeapon.infusable(new ItemStack(item));
            JsonObject model;
            try (InputStream in = ArmorLookTests.open(h, ArmorLookTests.ASSETS + "models/item/" + id + ".json")) {
                model = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            List<Integer> stages = new ArrayList<>();
            for (JsonElement o : model.getAsJsonArray("overrides")) {
                JsonObject ov = o.getAsJsonObject();
                int st = ov.getAsJsonObject("predicate").get(CelestialAscent.MODID + ":stage").getAsInt();
                stages.add(st);
                if (!ov.get("model").getAsString().equals(CelestialAscent.MODID + ":item/" + id + "_stage" + st)) problems.add(id + ": stage " + st + "'s model");
            }
            if (!stages.equals(List.of(2, 3, 4, 5))) problems.add(id + ": overrides " + stages);
            for (int st = 1; st <= 5; st++) {
                for (String layer : gem ? List.of(id + "_" + st, id + "_gem_" + st) : List.of(id + "_" + st)) {
                    BufferedImage im = ArmorLookTests.png(h, ArmorLookTests.ASSETS + "textures/item/weapons/" + layer + ".png");
                    if (im.getWidth() != 16 || im.getHeight() != 16) problems.add(layer + ": not 16 by 16");
                }
            }
            weapons++;
        }
        CoreTests.eq(h, List.of(), problems, "the weapons' sprites and models");
        CoreTests.eq(h, 15, weapons, "the 15 weapons");
        h.succeed();
    }
}
```

Run: `./gradlew runGameTestServer -PtestOnly='^c1_look:everyweapon'`
Expected: FAIL: `titan_sword_4.png exists` (the sprite is missing), or the overrides list `[2, 3]`.

- [ ] **Step 3: The generator's stages IV and V**

Create `S\t18\weapons_patch.py`:

```python
"""Stage IV/V for gen_weapons.py: every stage-III feature kept from III on, IV/V additions. CRLF kept.
python -I weapons_patch.py GEN_WEAPONS_PY"""
import pathlib
import sys

p = pathlib.Path(sys.argv[1])
b = p.read_bytes()
assert b.count(b"\r\n") == b.count(b"\n")
s = b.decode("utf-8").replace("\r\n", "\n")

EDITS = [
    # ---- docstring
    ('"""Weapons and tools: sword, battleaxe and multitool for the five tiers, three evolution stages each.\n',
     '"""Weapons and tools: sword, battleaxe and multitool for the five tiers, five evolution stages each.\n'),
    ("Outputs textures/item/weapons/<tier>_<kind>_<stage>.png (+ _gem_<stage> for titan sword/battleaxe),\n",
     "Stage IV adds a second glowing edge line, gems at the guard's tips and a fourth sparkle; stage V a bright tip and a\n"
     "soft glow ring round the whole silhouette (Roles.halo, the tier's aura colour; on titan blades it sits on the tinted\n"
     "layer, so it takes the element's colour). Stages I-III are drawn exactly as before.\n\n"
     "Outputs textures/item/weapons/<tier>_<kind>_<stage>.png (+ _gem_<stage> for titan sword/battleaxe),\n"),
    # ---- sword
    ("    gl = {1: 3, 2: 4, 3: 5}[stage]\n", "    gl = {1: 3, 2: 4}.get(stage, 5)\n"),
    ("            if stage == 3:\n                R.at(s + side * -1, 0, 'T') if tier != 'void' else R.at(s, -4, 't')\n",
     "            if stage >= 3:\n                R.at(s + side * -1, 0, 'T') if tier != 'void' else R.at(s, -4, 't')\n"),
    ("    if stage == 3:\n        R.paint(lambda s, t: 'E' if s == AXIS - 1 and 2 <= t <= blade_top else None)\n"
     "        R.at(AXIS - 1, -12, 'g')  # pommel gem\n        R.at(AXIS, -11, 'G')\n",
     "    if stage >= 3:\n        R.paint(lambda s, t: 'E' if s == AXIS - 1 and 2 <= t <= blade_top else None)\n"
     "        R.at(AXIS - 1, -12, 'g')  # pommel gem\n        R.at(AXIS, -11, 'G')\n"
     "    if stage >= 4:\n"
     "        # a second glowing edge line on the dark side, gems at the guard's tips\n"
     "        R.paint(lambda s, t: 'E' if s == AXIS + 1 and 3 <= t <= blade_top - 1 else None)\n"
     "        R.at(AXIS - gl, -2, 'g')\n        R.at(AXIS + gl, -2, 'g')\n"
     "    if stage >= 5:\n        R.at(AXIS, blade_top + 2, 'G')  # a bright tip\n"),
    # ---- battleaxe
    ("    if stage == 3:\n        span.update({8: (0, 5)})\n", "    if stage >= 3:\n        span.update({8: (0, 5)})\n"),
    ("            return 'e' if s == far else 'm' if s == far - 1 else 'd'\n",
     "            return ('E' if stage >= 4 else 'e') if s == far else 'm' if s == far - 1 else 'd'\n"),
    ("    if stage == 3:\n        def edge(s, t):\n", "    if stage >= 3:\n        def edge(s, t):\n"),
    ("        R.paint(edge)\n        for t in (-6, -9):\n            R.at(AXIS + (t % 2 == 0), t, 'T')\n    R.outline()\n    return R\n\n\ndef multitool",
     "        R.paint(edge)\n        for t in (-6, -9):\n            R.at(AXIS + (t % 2 == 0), t, 'T')\n"
     "    if stage >= 4:\n"
     "        # a second glowing line inside the cutting edge\n"
     "        def inner(s, t):\n"
     "            if s in span and span[s][0] <= t <= span[s][1]:\n"
     "                outer = min(ss for ss, (a, b) in span.items() if a <= t <= b)\n"
     "                if s == outer + 3 and 1 <= t <= 6:\n"
     "                    return 'E'\n"
     "            return None\n\n"
     "        R.paint(inner)\n"
     "    if stage >= 5:\n        R.at(AXIS, haft_top + 1, 'G')  # a bright spike tip\n"
     "    R.outline()\n    return R\n\n\ndef multitool"),
    # ---- multitool
    ("    if stage == 3:\n        R.paint(lambda s, t: 'E' if (s == max(bit) - 1 and 1 <= t <= 7) or (t == 12 and s == AXIS) else None)\n",
     "    if stage >= 3:\n        R.paint(lambda s, t: 'E' if (s == max(bit) - 1 and 1 <= t <= 7) or (t == 12 and s == AXIS) else None)\n"),
    ("        for t in (-6, -9):\n            R.at(AXIS + (t % 2 == 0), t, 'T')\n    R.outline()\n    return R\n\n\nSHAPES",
     "        for t in (-6, -9):\n            R.at(AXIS + (t % 2 == 0), t, 'T')\n"
     "    if stage >= 4:\n"
     "        # the pick's point and the spade's tip glow\n"
     "        R.at(14, 6, 'E')\n        R.at(13, 5, 'E')\n        R.at(AXIS, 13, 'E')\n"
     "    if stage >= 5:\n        R.at(AXIS - 1, 12, 'G')\n"
     "    R.outline()\n    return R\n\n\nSHAPES"),
    # ---- ornament
    ("        for i, (s, t) in enumerate(stars[:stage + 1]):\n            if on_blade(s, t):\n                R.at(s, t, 'x')\n",
     "        if stage >= 4:\n"
     "            stars = stars + {'sword': [(AXIS, 10)], 'battleaxe': [(11, 2)], 'multitool': [(13, 6)]}[kind]\n"
     "        for i, (s, t) in enumerate(stars[:stage + 1]):\n            if on_blade(s, t):\n                R.at(s, t, 'x')\n"),
    ("        n = {1: 3, 2: 5, 3: 6}[stage]\n", "        n = {1: 3, 2: 5}.get(stage, 6)\n"),
    ("        if stage == 3:\n            for s, t in cracks[:2]:\n                R.at(s, t, 'y')\n",
     "        if stage >= 3:\n            for s, t in cracks[:2 if stage == 3 else 4]:\n                R.at(s, t, 'y')\n"),
    ("        for s, t in inlay[: {1: 2, 2: 4, 3: 5}[stage]]:\n            if on_blade(s, t):\n                R.at(s, t, 'T')\n",
     "        for s, t in inlay[: {1: 2, 2: 4}.get(stage, 5)]:\n            if on_blade(s, t):\n                R.at(s, t, 'f' if stage >= 4 else 'T')\n"),
    ("        for s, t in facets[: stage - 1]:\n            if on_blade(s, t):\n                R.at(s, t, 'x')\n",
     "        if stage >= 4:\n"
     "            facets = facets + {'sword': [(AXIS, 10)], 'battleaxe': [(11, 7)], 'multitool': [(12, 6)]}[kind]\n"
     "        for s, t in facets[: stage - 1]:\n            if on_blade(s, t):\n                R.at(s, t, 'x')\n"),
    # ---- sparkles
    ('    """Stage III: a few sparkle pixels outside the silhouette, near the business end."""\n',
     '    """From stage III: a few sparkle pixels outside the silhouette, near the business end (a fourth from IV)."""\n'),
    ("    spots = {'sword': [(11, 0), (15, 4), (9, 3)], 'battleaxe': [(4, 1), (2, 5), (8, 0)], 'multitool': [(5, 1), (15, 10), (6, 4)]}[kind]\n",
     "    spots = {'sword': [(11, 0), (15, 4), (9, 3)], 'battleaxe': [(4, 1), (2, 5), (8, 0)], 'multitool': [(5, 1), (15, 10), (6, 4)]}[kind]\n"
     "    if stage >= 4:\n        spots = spots + {'sword': [(14, 7)], 'battleaxe': [(1, 9)], 'multitool': [(12, 14)]}[kind]\n"),
    # ---- render: the glow ring
    ("    R = SHAPES[kind](stage, tier)\n    ornament(R, tier, kind, stage)\n    sparkles(R, tier, kind, stage)\n",
     "    R = SHAPES[kind](stage, tier)\n    ornament(R, tier, kind, stage)\n    sparkles(R, tier, kind, stage)\n"
     "    if stage >= 5:\n        R.halo()\n"),
    ("            c = colour(tier, role, s, t, stage)\n            if tinted and role in GEM_ROLES:\n",
     "            c = colour(tier, role, s, t, stage)\n"
     "            if tinted and role == 'a':\n"
     "                gem.put(x, y, (255, 255, 255, 110))  # the glow ring takes the element's colour\n"
     "                continue\n"
     "            if tinted and role in GEM_ROLES:\n"),
    ('    """Soft glow ring outside the outline (stage III)."""\n', '    """Soft glow ring outside the outline, diagonals too (stage V)."""\n'),
    ("                if any(self.get(x + dx, y + dy) == 'o' for dx, dy in N4):\n",
     "                if any(self.get(x + dx, y + dy) == 'o' for dx, dy in N8):\n"),
    # ---- preview and main
    ("    cols = len(KINDS) * 3\n", "    cols = len(KINDS) * 5\n"),
    ("            d.text((8 + ki * (3 * cell + 12), y0 + 6), kind + \"  I / II / III\", fill=(128, 128, 128, 255), font=f)\n",
     "            d.text((8 + ki * (5 * cell + 12), y0 + 6), kind + \"  I / II / III / IV / V\", fill=(128, 128, 128, 255), font=f)\n"),
    ("                for stg in (1, 2, 3):\n                    im = sprites[(tier, kind, stg)]\n                    x = 8 + ki * (3 * cell + 12) + (stg - 1) * cell\n",
     "                for stg in (1, 2, 3, 4, 5):\n                    im = sprites[(tier, kind, stg)]\n                    x = 8 + ki * (5 * cell + 12) + (stg - 1) * cell\n"),
    ("            for stg in (1, 2, 3):\n                base, gem = render(tier, kind, stg)\n",
     "            for stg in (1, 2, 3, 4, 5):\n                base, gem = render(tier, kind, stg)\n"),
]
for old, new in EDITS:
    assert s.count(old) == 1, old[:80]
    s = s.replace(old, new)
p.write_bytes(s.replace("\n", "\r\n").encode("utf-8"))
print("patched", len(EDITS), "edits")
```

Run: `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t18/weapons_patch.py tools/art/gen_weapons.py && cd tools/art && python -B gen_weapons.py && cd ../.. && git status --short -- src/main/resources tools/art`
Expected: `patched 26 edits`, the preview's path, and the status: ` M tools/art/gen_weapons.py`, ` M tools/art/preview/weapons.png`, and `??` for the 34 new PNGs under `textures/item/weapons/` (30 `_4`/`_5` sprites, 4 `titan_{sword,battleaxe}_gem_{4,5}`). No stage I–III sprite, gem layer, `celestial_oil.png` or `steadfast.png` changed.

In `tools/art/build_all.py` (Edit tool, CRLF) line 89 replace `            for st in (1, 2, 3):` by `            for st in (1, 2, 3, 4, 5):`, then run its checks alone (not the whole build, which regenerates every 16x art): `cd tools/art && python -B -c "import build_all, sys; e = build_all.validate(); print(e or 'OK'); sys.exit(1 if e else 0)" && cd ../..`
Expected: `OK`.

- [ ] **Step 4: The models to stage 5**

In `src/main/java/com/celestialascent/datagen/ItemModelGen.java` (Edit tool, CRLF) replace `            for (int st = 2; st <= 3; st++) {` by `            for (int st = 2; st <= com.celestialascent.evolution.Stages.MAX_STAGE; st++) {`, and in the method's javadoc (above line 45) say stages 2 to 5 where it says 2 and 3 (if it names them).

Run: `./gradlew runData && git status --short -- src/generated`
Expected: ` M` for the 15 weapons' base models (`titan_sword.json` ... `ascendant_multitool.json`), `??` for 30 new `*_stage4.json`/`*_stage5.json`. The `_stage2`/`_stage3` models are unchanged.

- [ ] **Step 5: Run the test**

Run: `./gradlew runGameTestServer -PtestOnly='^c1_look:'`
Expected: `All 4 required tests passed :)`.

- [ ] **Step 6: The contact sheet for the coordinator**

The committed `tools/art/preview/weapons.png` shows every tier and kind at stages I to V on a dark and a light background. Its bottom row shows the titan tints at stage III only (it would not fit wider); render the tints at IV and V into the scratch folder. Create `S\t18\tints.py`:

```python
"""The titan sword's and battleaxe's element tints at stages III to V, 8x, for the coordinator's look (not committed).
python -B tints.py OUT (run from tools/art)."""
import sys

from PIL import Image

import gen_weapons as gw

S = 8
tiles = []
for kind in ("sword", "battleaxe"):
    for st in (3, 4, 5):
        base, gem = gw.render("titan", kind, st)
        for rgb in list(gw.ELEMENTS.values()) + [gw.NEUTRAL]:
            tiles.append(gw.tint(base, gem, rgb).resize((16 * S, 16 * S), Image.NEAREST))
cols = 5
sheet = Image.new("RGBA", (cols * (16 * S + 8) + 8, (len(tiles) // cols) * (16 * S + 8) + 8), (34, 36, 46, 255))
for i, t in enumerate(tiles):
    sheet.alpha_composite(t, (8 + (i % cols) * (16 * S + 8), 8 + (i // cols) * (16 * S + 8)))
sheet.save(sys.argv[1])
print("wrote", sys.argv[1])
```

Run: `cd tools/art && python -B /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t18/tints.py "C:/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t18/titan_tints.png" && cd ../..`
Expected: `wrote .../titan_tints.png` (six rows: sword III, IV, V, battleaxe III, IV, V; frost, tide, storm, magma, neutral). Report both sheets' paths; the coordinator's look follows the commit (decision E.7).

- [ ] **Step 7: The byte proof**

Run: `bash tools/art/proof/regen_all.sh > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t18/regen.log 2>&1; grep -c "exit 0" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t18/regen.log && ./gradlew runData && python -I tools/art/proof/hashes.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t18/after.sha && diff /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t18/before.sha /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t18/after.sha | grep "^[<>]" | sed 's/^. [0-9a-f]*  //' | sort -u | wc -l`
Expected: `16`, then `80`: `tools\art\preview\weapons.png`, the 34 new sprites and gem layers, the 15 base models and the 30 new stage models. List them (drop `| wc -l`) and check that every one is of those four kinds; anything else: stop and report. (The item models' datagen cache under `src/generated/resources/.cache/` changes too, but `hashes.py` leaves that folder out, so it is not among the 80.)

- [ ] **Step 8: The full suite**

Run: `./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t18/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t18/suite.log`
Expected: `All 1962 required tests passed :)`. (`ItemModelGen`'s strict texture check passed in Step 4: every override's sprite exists.)

- [ ] **Step 9: The tree; Encodings check** (header), with `t18`.

Run: `git status --short`
Expected: ` M` for `tools/art/gen_weapons.py`, `tools/art/build_all.py`, `tools/art/preview/weapons.png`, `ItemModelGen.java` and the 15 base models; `??` for the 34 PNGs, the 30 stage models and `WeaponLookTests.java`.

- [ ] **Step 10: Commit**

Message file `S\t18\msg.txt`:

```
C1 Task 18: the weapons' stage IV and V sprites

gen_weapons draws stages IV and V for every tier and kind: stage III's
features kept from III on, a second glowing edge, guard gems and
glowing tips at IV, a bright tip and a glow ring round the silhouette
at V (on titan blades in the tinted layer, so in the element's colour);
the titan sword's and battleaxe's gem layers for IV and V. Stages I-III
byte-identical. The item models override stages 2 to 5; the preview
sheet shows five stages; build_all checks them.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add -A tools/art src/main/resources/assets/celestialascent/textures/item/weapons src/generated/resources/assets/celestialascent/models/item src/main/java/com/celestialascent/datagen/ItemModelGen.java src/main/java/com/celestialascent/test/WeaponLookTests.java && git status --short && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t18/msg.txt`

---

## Phase F: the Codex, the bench, the showcase, the docs

### Task 19: The Codex: the evolution chapter, the weapons' evolution, each set's keys

**Spec:** §1.7 (Codex EN/DE: the "Armor Evolution" chapter and the weapons chapter's evolution section cover stages IV and V, their costs and the Ascension Altar, the 2-piece bonuses, the new set abilities). **Decisions:** F (every number tested against the code, as B3b's Codex task did), C.10 (write the key each set uses into its Codex text).

Every number of the new texts comes from a constant or a formula of the code, and `EvolutionCodexTests` reads both languages' generated texts and finds each number there, formatted for its language (German: a decimal comma, a thousands dot, a space before %), in its own paragraph and with the words around it: a bare "3 s" would also be found in the wrong sentence (the Supernova's blindness, the Shroud's intangibility and the Afterimage all last 3 s). The stage IV and V materials it reads from `EvolutionCosts`. It also checks the formats over every key it reads and that both language files are current (`GuideBook.strings()`, as `FinaleCodexTests` does). The bench (Task 20) may tune the stage IV/V weapon damage per weapon family (the coordinator's decision R1): the texts quote no armour value per stage, and the weapons' damage per stage only in `weapons.evolution.gains`, whose check reads `StageValues.weaponDamage` per family (one row while every family has the same; each family named with its own row once they differ).

The G key (`key.celestialascent.toggle`, "Armor Toggle") now also fires Primal Force and Imperial Command, so its name and the Codex's key paragraph say it is the armour's second ability key, not only a toggle.

**Files:**
- Modify: `src/main/java/com/celestialascent/guide/GuideChapters.java` (LF; shared): the `intro` chapter's `keys.text` (line 93); the `evolution` chapter (lines 766–792: `intro`, `resonance.text`, `complete.text`, `complete.list`, a new `complete.five`, a new `pairs` heading and text, `sets.text`); the `weapons` chapter (lines 826–838: `abilities.list`, `abilities.multitool`, `evolution.text`, `evolution.gains`); a new `armor.stages` paragraph in the Titan (after `armor.elements`, line 448), Imperial (after `armor.set`, 538), Stellar (after `armor.set`, 607) and Void (after `armor.set`, 661) sections, and `powers.stages` in the Ascendant chapter (after `powers.keys`, 759)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java`, `LangGenDe.java` (CRLF: the G key's name, `key.celestialascent.toggle`, line 63 of each)
- Generated: `src/generated/resources/assets/celestialascent/lang/en_us.json`, `de_de.json`
- Test: `src/main/java/com/celestialascent/test/EvolutionCodexTests.java` (new, LF, batch `c1_codex`, 2 tests)

- [ ] **Step 1: The failing tests**

Create `src/main/java/com/celestialascent/test/EvolutionCodexTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.AscendantAbilities;
import com.celestialascent.abyss.VoidAbilities;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.SetId;
import com.celestialascent.core.station.StationRecipe;
import com.celestialascent.empire.Afterimage;
import com.celestialascent.empire.AlliedSentinel;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.ImperialAbilities;
import com.celestialascent.evolution.EvolutionCosts;
import com.celestialascent.evolution.StageValues;
import com.celestialascent.evolution.Stages;
import com.celestialascent.guide.GuideBook;
import com.celestialascent.stars.Stars;
import com.celestialascent.stars.StellarAbilities;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.TitanAbilities;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.WeaponAbilities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * The Codex's C1 texts (decision F): every number the code decides, in both languages, as the code has it, each looked
 * for in its own paragraph with the words around it (a bare "3 s" could be any of several); both languages' formats; both
 * language files current.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class EvolutionCodexTests {
    private EvolutionCodexTests() {}

    static final String CODEX = "c1_codex";
    static final String G = "guide.celestialascent.";
    /** The stages II to V, as the texts write them. */
    static final String[] ROMAN = {"II", "III", "IV", "V"};

    /** A number as the English text writes it: no trailing ".0", a thousands comma. */
    static String en(double v) {
        if (v == Math.rint(v)) return String.format(java.util.Locale.ROOT, "%,d", (long) v);
        return new java.math.BigDecimal(v).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    /** As German writes it: a decimal comma, a thousands dot. */
    static String de(double v) {
        return en(v).replace(",", "\u0000").replace(".", ",").replace("\u0000", ".");
    }

    /** "a / b / c / d / e" over the five stages. */
    static String row(IntFunction<Double> value, boolean german) {
        return IntStream.rangeClosed(1, 5).mapToObj(st -> german ? de(value.apply(st)) : en(value.apply(st))).collect(Collectors.joining(" / "));
    }

    /** One key's text, or "<missing key>" (so a missing key fails its checks and never throws). */
    static String one(Map<String, String> lang, String key) {
        String v = lang.get(G + key);
        return v == null ? "<missing " + key + ">" : v;
    }

    /** The paragraph of a text that starts with {@code start} ("Imperial:"), or "" when none does. */
    static String paragraph(String text, String start) {
        for (String p : text.split("\n\n")) if (p.startsWith(start)) return p;
        return "";
    }

    private static void need(List<String> problems, String text, String what, String... parts) {
        for (String p : parts) if (!text.contains(p)) problems.add(what + ": \"" + p + "\"");
    }

    /** A count as the texts write it before a material: "a" (German "ein") for one, else the number. */
    static String n(int count, boolean german) {
        return count == 1 ? (german ? "ein" : "a") : german ? de(count) : en(count);
    }

    /** The material counts, slot by slot, of a piece's step from {@code stage} (EvolutionCosts). */
    static int[] counts(Item piece, @Nullable Element el, int stage) {
        EvolutionCosts.Step step = EvolutionCosts.step(EvolutionCosts.sample(piece, el, stage));
        return step == null ? new int[0] : step.mats().stream().mapToInt(StationRecipe.Mat::count).toArray();
    }

    /** A sword's and battleaxe's damage at stages II to V in a weapon family, as the texts write it: "+1 / +2 / +3 / +4". */
    static String damageRow(SetId family) {
        return IntStream.rangeClosed(2, 5).mapToObj(st -> "+" + StageValues.weaponDamage(family, st)).collect(Collectors.joining(" / "));
    }

    /**
     * The formats (as FinaleCodexTests checks its chapter): German a decimal comma (a thousands dot is German) and a space
     * before %, English neither; and both language files as GuideBook.strings() has them (a forgotten runData).
     */
    static void formats(List<String> problems, Map<String, String> enL, Map<String, String> deL, String... keys) {
        Map<String, String[]> strings = GuideBook.strings();
        for (String k : keys) {
            String key = G + k, e = enL.get(key), d = deL.get(key);
            String[] gen = strings.get(key);
            if (e == null || d == null || gen == null) {
                problems.add("missing " + key);
                continue;
            }
            if (!gen[0].equals(e)) problems.add("en_us out of date for " + key + " (run runData)");
            if (!gen[1].equals(d)) problems.add("de_de out of date for " + key + " (run runData)");
            if (d.matches("(?s).*\\d\\.\\d{1,2}(?!\\d).*")) problems.add("a decimal point in German: " + key);
            if (d.matches("(?s).*\\d%.*")) problems.add("no space before % in German: " + key);
            if (e.matches("(?s).*\\d %.*")) problems.add("a space before % in English: " + key);
        }
    }

    /**
     * The evolution chapter and the sets' stage paragraphs: the resonance per stage; each set's stage IV and V materials
     * from EvolutionCosts; the blink's and the dash's range and cooldown per set stage, in their sets' lines; the 2-piece
     * bonuses as a worn pair gives them; each new ability's numbers from its constants, in its own paragraph.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CODEX)
    public static void theEvolutionChapterSaysTheCodesNumbers(GameTestHelper h) {
        Map<String, String> enL = GuideTests.langFile("en_us"), deL = GuideTests.langFile("de_de");
        List<String> problems = new ArrayList<>();
        formats(problems, enL, deL, "intro.keys.text", "evolution.intro", "evolution.resonance.text", "evolution.complete.text",
                "evolution.complete.list", "evolution.complete.five", "evolution.pairs.text", "evolution.sets.text", "titans.armor.stages",
                "empire.armor.stages", "stars.armor.stages", "abyss.armor.stages", "ascendant.powers.stages");

        // evolution.resonance.text: what each stage needs
        int[] need = {600, 1800, 4000, 8000};
        String resE = one(enL, "evolution.resonance.text"), resD = one(deL, "evolution.resonance.text");
        for (int st = 1; st <= 4; st++) {
            int r = Stages.required(StageFiveTests.at(Empire.HELMET.get(), st, 0));
            CoreTests.eq(h, need[st - 1], r, "the code's resonance at stage " + st);
            need(problems, resE, "English resonance", (st == 1 ? "Stage II needs " : "stage " + ROMAN[st - 1] + " ") + en(r));
            need(problems, resD, "German resonance", "Stufe " + ROMAN[st - 1] + (st == 1 ? " braucht " : " ") + de(r));
        }

        // evolution.complete.list: each set's paragraph, its last clause stage IV's materials; evolution.complete.five: stage V's
        int[] t4 = counts(Titans.HELMET.get(), Element.FROST, 3), i4 = counts(Empire.HELMET.get(), null, 3), s4 = counts(Stars.HELMET.get(), null, 3),
                v4 = counts(Abyss.VOID_HELMET.get(), null, 3), a4 = counts(Abyss.ASC_HELMET.get(), null, 3);
        int[] t5 = counts(Titans.HELMET.get(), Element.FROST, 4), i5 = counts(Empire.HELMET.get(), null, 4), s5 = counts(Stars.HELMET.get(), null, 4),
                v5 = counts(Abyss.VOID_HELMET.get(), null, 4), a5 = counts(Abyss.ASC_HELMET.get(), null, 4);
        CoreTests.eq(h, List.of(2, 3, 2, 2, 3, 3, 3, 3, 3, 3), List.of(t4.length, i4.length, s4.length, v4.length, a4.length,
                t5.length, i5.length, s5.length, v5.length, a5.length), "the slots of stage IV and V per set");
        String listE = one(enL, "evolution.complete.list"), listD = one(deL, "evolution.complete.list");
        need(problems, paragraph(listE, "Titan ("), "English Titan stage IV",
                "then " + n(t4[0], false) + " Ascension Splitters of the titan of that element and " + n(t4[1], false) + " cores");
        need(problems, paragraph(listE, "Imperial ("), "English Imperial stage IV", n(i4[0], false) + " splitters of the Sentinel Construct or of the Ender Colossus, "
                + n(i4[1], false) + " Colossus Core and " + n(i4[2], false) + " Plating");
        need(problems, paragraph(listE, "Stellar ("), "English Stellar stage IV",
                n(s4[0], false) + " splitters of one of the three Celestials and " + n(s4[1], false) + " Star Core");
        need(problems, paragraph(listE, "Void ("), "English Void stage IV", n(v4[0], false) + " splitters of the Void Sovereign and " + n(v4[1], false) + " Primordial Core");
        need(problems, paragraph(listE, "Ascendant ("), "English Ascendant stage IV", n(a4[0], false) + " splitters of the First Ascendant, "
                + n(a4[1], false) + " Primordial Core and " + n(a4[2], false) + " Star Core");
        need(problems, paragraph(listD, "Titan ("), "German Titan stage IV",
                "danach " + n(t4[0], true) + " Aufstiegssplitter des Titanen dieses Elements und " + n(t4[1], true) + " Kerne");
        need(problems, paragraph(listD, "Imperial ("), "German Imperial stage IV", n(i4[0], true) + " Aufstiegssplitter des Wächterkonstrukts oder des Ender-Kolosses, "
                + n(i4[1], true) + " Kolosskern und " + n(i4[2], true) + " Platten");
        need(problems, paragraph(listD, "Stellar ("), "German Stellar stage IV",
                n(s4[0], true) + " Aufstiegssplitter eines der drei Himmlischen und " + n(s4[1], true) + " Sternkern");
        need(problems, paragraph(listD, "Leere ("), "German Void stage IV", n(v4[0], true) + " Aufstiegssplitter des Leerenherrschers und " + n(v4[1], true) + " Urkern");
        need(problems, paragraph(listD, "Aufgestiegen ("), "German Ascendant stage IV", n(a4[0], true) + " Aufstiegssplitter des Ersten Aufgestiegenen, "
                + n(a4[1], true) + " Urkern und " + n(a4[2], true) + " Sternkern");
        String fiveE = one(enL, "evolution.complete.five"), fiveD = one(deL, "evolution.complete.five");
        need(problems, fiveE, "English stage V", n(i5[0], false) + " Spark of the First", n(i5[1], false) + " Trial Star",
                n(t5[2], false) + " cores of the piece's element (Titan", n(i5[2], false) + " Colossus Core (Imperial)", n(s5[2], false) + " Star Core (Stellar)",
                n(v5[2], false) + " Primordial Core (Void)", n(a5[2], false) + " Dragon Heart (Ascendant)");
        need(problems, fiveD, "German stage V", n(i5[0], true) + " Funke des Ersten", n(i5[1], true) + " Prüfungsstern",
                n(t5[2], true) + " Kerne vom Element des Teils (Titan", n(i5[2], true) + " Kolosskern (Imperial)", n(s5[2], true) + " Sternkern (Stellar)",
                n(v5[2], true) + " Urkern (Leere)", n(a5[2], true) + " Drachenherz (Aufgestiegen)");

        // evolution.sets.text: the blink in the Imperial line, the dash in the Void line, per set stage
        String setsE = one(enL, "evolution.sets.text"), setsD = one(deL, "evolution.sets.text");
        String impE = paragraph(setsE, "Imperial:"), impD = paragraph(setsD, "Imperial:"), voidE = paragraph(setsE, "Void:"), voidD = paragraph(setsD, "Leere:");
        for (int st = 2; st <= 5; st++) {
            String r = ROMAN[st - 2];
            need(problems, impE, "English blink", r + (st == 2 ? " blink " : " ") + en(ImperialAbilities.range(st)) + " every " + en(ImperialAbilities.cooldown(st) / 20.0) + " s");
            need(problems, impD, "German blink", r + (st == 2 ? " Blink " : " ") + de(ImperialAbilities.range(st)) + " alle " + de(ImperialAbilities.cooldown(st) / 20.0) + " s");
            need(problems, voidE, "English dash", r + (st == 2 ? " dash every " : " every ") + en(VoidAbilities.dashCooldown(st) / 20.0) + " s");
            need(problems, voidD, "German dash", r + (st == 2 ? " Sprint alle " : " alle ") + de(VoidAbilities.dashCooldown(st) / 20.0) + " s");
        }

        // evolution.pairs.text: the 2-piece bonuses as a worn pair gives them
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        double pairReach, pairHearts;
        try {
            double reach = p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE), health = p.getAttributeValue(Attributes.MAX_HEALTH);
            TwoPieceTests.wear(p, "imperial", "helmet", "boots");
            ArmorSets.syncBonuses(p);
            pairReach = p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE) - reach;
            p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
            TwoPieceTests.wear(p, "ascendant", "helmet", "boots");
            ArmorSets.syncBonuses(p);
            pairHearts = (p.getAttributeValue(Attributes.MAX_HEALTH) - health) / 2;
        } finally {
            CoreTests.removePlayers(h, p);
        }
        String pairsE = one(enL, "evolution.pairs.text"), pairsD = one(deL, "evolution.pairs.text");
        need(problems, pairsE, "English 2-piece", "Imperial: +" + en(pairReach) + " reach", "Ascendant: +" + en(pairHearts) + " hearts");
        need(problems, pairsD, "German 2-piece", "Imperial: +" + de(pairReach) + " Reichweite", "Aufgestiegen: +" + de(pairHearts) + " Herzen");

        // each set's stage IV and V paragraph, its numbers in their own words
        CoreTests.eq(h, 20, TitanAbilities.STRIDE_GAP, "the text's \"once a second\"");
        CoreTests.eq(h, 2 * StellarAbilities.STAR_GAP, StellarAbilities.STAR_GAP_DAY, "the text's \"half as often\"");
        need(problems, one(enL, "titans.armor.stages"), "English Titan",
                "(" + en(TitanAbilities.STRIDE_DAMAGE) + " damage and each element's touch within " + en(TitanAbilities.STRIDE_RADIUS) + " blocks, once a second)",
                en(TitanAbilities.PRIMAL_DAMAGE) + " damage within " + en(TitanAbilities.PRIMAL_RADIUS) + " blocks",
                "(every " + en(TitanAbilities.PRIMAL_COOLDOWN / 20.0) + " s)");
        need(problems, one(deL, "titans.armor.stages"), "German Titan",
                "(" + de(TitanAbilities.STRIDE_DAMAGE) + " Schaden und die Wirkung jedes Elements im Umkreis von " + de(TitanAbilities.STRIDE_RADIUS) + " Blöcken, einmal pro Sekunde)",
                de(TitanAbilities.PRIMAL_DAMAGE) + " Schaden im Umkreis von " + de(TitanAbilities.PRIMAL_RADIUS) + " Blöcken",
                "(alle " + de(TitanAbilities.PRIMAL_COOLDOWN / 20.0) + " s)");
        need(problems, one(enL, "empire.armor.stages"), "English Imperial", "instead of you for " + en(Afterimage.LIFE / 20.0) + " s",
                "for " + en(AlliedSentinel.LIFE / 20.0) + " s (every " + en(ImperialAbilities.COMMAND_COOLDOWN / 20.0) + " s)");
        need(problems, one(deL, "empire.armor.stages"), "German Imperial", "jagen es " + de(Afterimage.LIFE / 20.0) + " s lang statt dich",
                de(AlliedSentinel.LIFE / 20.0) + " s lang an deiner Seite kämpfen (alle " + de(ImperialAbilities.COMMAND_COOLDOWN / 20.0) + " s)");
        need(problems, one(enL, "stars.armor.stages"), "English Stellar", "(every " + en(StellarAbilities.STAR_GAP_DAY / 20.0) + " s at most)",
                en(StellarAbilities.NOVA_DAMAGE) + " damage within " + en(StellarAbilities.NOVA_RADIUS) + " blocks",
                "blinded for " + en(StellarAbilities.NOVA_BLIND / 20.0) + " s", "every " + en(StellarAbilities.NOVA_COOLDOWN / 20.0) + " s)");
        need(problems, one(deL, "stars.armor.stages"), "German Stellar", "(höchstens alle " + de(StellarAbilities.STAR_GAP_DAY / 20.0) + " s)",
                de(StellarAbilities.NOVA_DAMAGE) + " Schaden im Umkreis von " + de(StellarAbilities.NOVA_RADIUS) + " Blöcken",
                de(StellarAbilities.NOVA_BLIND / 20.0) + " s lang geblendet", "alle " + de(StellarAbilities.NOVA_COOLDOWN / 20.0) + " s)");
        need(problems, one(enL, "abyss.armor.stages"), "English Void", "pulls monsters in for " + en(VoidAbilities.RIFT_TICKS / 20.0) + " s",
                "intangible for " + en(VoidAbilities.SHROUD_TICKS / 20.0) + " s", "with " + en(VoidAbilities.SHROUD_HEALTH * 100) + "%% of your max health",
                "once every " + en(VoidAbilities.SHROUD_COOLDOWN / 1200.0) + " minutes");
        need(problems, one(deL, "abyss.armor.stages"), "German Void", "der " + de(VoidAbilities.RIFT_TICKS / 20.0) + " s lang Monster hineinzieht",
                de(VoidAbilities.SHROUD_TICKS / 20.0) + " s lang unverwundbar", "mit " + de(VoidAbilities.SHROUD_HEALTH * 100) + " %% deiner maximalen Lebenspunkte",
                "einmal alle " + de(VoidAbilities.SHROUD_COOLDOWN / 1200.0) + " Minuten");
        need(problems, one(enL, "ascendant.powers.stages"), "English Ascendant",
                "within " + en(AscendantAbilities.CROWN_RADIUS) + " blocks of you deal +" + en(Math.round((AscendantAbilities.CROWN_FACTOR - 1) * 100)) + "%% damage",
                "comes back " + en(AscendantAbilities.SEAL_RECHARGE / 20.0) + " s after");
        need(problems, one(deL, "ascendant.powers.stages"), "German Ascendant",
                "im Umkreis von " + de(AscendantAbilities.CROWN_RADIUS) + " Blöcken um dich verursachen +" + de(Math.round((AscendantAbilities.CROWN_FACTOR - 1) * 100)) + " %% Schaden",
                "kehrt " + de(AscendantAbilities.SEAL_RECHARGE / 20.0) + " s danach zurück");
        CoreTests.eq(h, List.of(), problems, "the evolution texts against the code");
        h.succeed();
    }

    /**
     * The weapons chapter: every ability row I to V and the resonance per stage, as the code has them; the swords' and
     * battleaxes' stage damage per weapon family (StageValues.weaponDamage): one row while every family has the same, else
     * each family's own, named as the chapter names the tiers.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CODEX)
    public static void theWeaponsEvolutionSaysTheCodesNumbers(GameTestHelper h) {
        Map<String, String> enL = GuideTests.langFile("en_us"), deL = GuideTests.langFile("de_de");
        List<String> problems = new ArrayList<>();
        formats(problems, enL, deL, "weapons.abilities.list", "weapons.abilities.multitool", "weapons.evolution.text", "weapons.evolution.gains");
        for (boolean german : new boolean[]{false, true}) {
            Map<String, String> lang = german ? deL : enL;
            String list = one(lang, "weapons.abilities.list"), tool = one(lang, "weapons.abilities.multitool"), text = one(lang, "weapons.evolution.text");
            String pc = german ? " %%" : "%%", what = german ? "German" : "English";
            need(problems, list, what + " rows",
                    row(st -> WeaponAbilities.frostTicks(st) / 20.0, german) + " s",
                    row(WeaponAbilities::tideKnockback, german),
                    row(st -> (double) WeaponAbilities.stormTargets(st), german),
                    row(st -> (double) Math.round(WeaponAbilities.stormShare(st) * 100), german) + pc,
                    row(st -> (double) WeaponAbilities.magmaSeconds(st), german) + " s",
                    row(st -> (double) WeaponAbilities.enderRange(st), german),
                    row(st -> WeaponAbilities.enderCooldown(st) / 20.0, german) + " s",
                    row(st -> (double) WeaponAbilities.starDamage(st), german),
                    row(st -> (double) Math.round(WeaponAbilities.voidPierce(st) * 100), german) + pc,
                    row(st -> (double) Math.round(WeaponAbilities.voidHeal(st) * 100), german) + pc);
            need(problems, tool, what + " ore radius", row(st -> (double) WeaponAbilities.oreRadius(st), german));
            for (int st = 1; st <= 4; st++) {
                int r = Stages.required(StageFiveTests.at(Empire.HELMET.get(), st, 0));
                need(problems, text, what + " resonance", german ? "Stufe " + ROMAN[st - 1] + (st == 1 ? " braucht " : " ") + de(r)
                        : (st == 1 ? "Stage II needs " : "stage " + ROMAN[st - 1] + " ") + en(r));
            }
        }
        // The stage damage per weapon family (decision D.2 as extended, the coordinator's decision R1).
        Map<SetId, String[]> names = Map.of(SetId.TITAN, new String[]{"Titan", "Titan"}, SetId.IMPERIAL, new String[]{"Imperial", "Imperial"},
                SetId.STELLAR, new String[]{"Stellar", "Stellar"}, SetId.VOID, new String[]{"Void", "Leere"}, SetId.ASCENDANT, new String[]{"Ascendant", "Aufstieg"});
        boolean alike = Arrays.stream(SetId.values()).map(EvolutionCodexTests::damageRow).distinct().count() == 1;
        String gainsE = one(enL, "weapons.evolution.gains"), gainsD = one(deL, "weapons.evolution.gains");
        for (SetId f : SetId.values()) {
            need(problems, gainsE, "English gains", alike ? damageRow(f) + " damage at stages II / III / IV / V" : names.get(f)[0] + " " + damageRow(f));
            need(problems, gainsD, "German gains", alike ? "Stufe II / III / IV / V " + damageRow(f) + " Schaden" : names.get(f)[1] + " " + damageRow(f));
        }
        CoreTests.eq(h, List.of(), problems, "the weapons' texts against the code");
        h.succeed();
    }
}
```

Run: `./gradlew runGameTestServer -PtestOnly='^c1_codex:'`
Expected: FAIL: `the evolution texts against the code: expected [] but was [missing guide.celestialascent.evolution.complete.five, ..., English resonance: "stage IV 4,000", ...]`.

If Step 2 or 3 adapts a German name to the file's own (`LangGenDe`), adapt the same words in the test's needles.

- [ ] **Step 2: The keys, and the evolution chapter**

In `src/main/java/com/celestialascent/datagen/LangGen.java` (Edit tool, CRLF), line 63, replace `"Armor Toggle"` by `"Second Armor Ability"`; in `src/main/java/com/celestialascent/datagen/LangGenDe.java` (Edit tool, CRLF), line 63, replace `"Rüstungseffekt umschalten"` by `"Zweite Rüstungsfähigkeit"` (the key's id stays).

In `src/main/java/com/celestialascent/guide/GuideChapters.java` (Edit tool, LF), in `chapter("intro", ...)`, replace `keys.text`'s two strings by English `"%s uses your armor's ability. %s is its second key: it switches an effect on or off (for example night vision), and at set stage V it calls a set's second power (Primal Force, Imperial Command). You can change both under Options, Controls."` and German `"%s löst die Fähigkeit deiner Rüstung aus. %s ist ihre zweite Taste: Sie schaltet einen Effekt ein oder aus (zum Beispiel Nachtsicht) und ruft auf Set-Stufe V die zweite Kraft eines Sets (Urgewalt, Kaiserlicher Befehl). Du kannst beide unter Optionen, Steuerung ändern."` (the arguments `ABILITY, TOGGLE` stay).

Then in `chapter("evolution", ...)`:

1. `intro`: English `"Every piece of Celestial armor grows with you through five stages. Each stage adds armor and toughness, new parts appear on the armor (at stage V some of them glow), and a full set's ability gets stronger. Two pieces of a set already bring a small bonus."`; German `"Jedes Teil der Himmelsrüstungen wächst in fünf Stufen mit dir. Jede Stufe bringt mehr Rüstung und Härte, neue Teile erscheinen an der Rüstung (auf Stufe V leuchten manche davon), und die Fähigkeit eines vollen Sets wird stärker. Schon zwei Teile eines Sets bringen einen kleinen Bonus."`
2. `resonance.text`: English: replace `Stage II needs 600 resonance, stage III 1,800.` by `Stage II needs 600 resonance, stage III 1,800, stage IV 4,000 and stage V 8,000.`; German: replace `Stufe II braucht 600 Resonanz, Stufe III 1.800.` by `Stufe II braucht 600 Resonanz, Stufe III 1.800, Stufe IV 4.000 und Stufe V 8.000.`
3. `complete.text`: English `"Put the resonating piece into its set's station with the materials below (first for stage II, then for stage III, then for stage IV):"`; German `"Leg das resonierende Teil mit den folgenden Materialien in die Station seines Sets (zuerst für Stufe II, dann für Stufe III, dann für Stufe IV):"`
4. `complete.list` (the five `i(...)` stations stay): English

   `"Titan (%s): a core of the piece's own element and 3 Titan Shards; then 2 cores and 6 shards; then 2 Ascension Splitters of the titan of that element and 2 cores (the multitool: any titan's, any cores).\n\nImperial (%s): 3 Imperial Plating and 2 Ender Gears; then a Colossus Core, 3 Gears and 3 Plating; then 2 splitters of the Sentinel Construct or of the Ender Colossus, a Colossus Core and 3 Plating.\n\nStellar (%s, at night): 12 Stardust; then a Star Core and 16 Stardust; then 2 splitters of one of the three Celestials and a Star Core.\n\nVoid (%s): 8 Void Essence; then a Primordial Core and 12 Void Essence; then 2 splitters of the Void Sovereign and a Primordial Core.\n\nAscendant (%s): a Star Core and 16 Void Essence; then a Primordial Core, a Star Core and a Dragon Heart; then 2 splitters of the First Ascendant, a Primordial Core and a Star Core."`

   German

   `"Titan (%s): ein Kern vom eigenen Element des Teils und 3 Titanensplitter; danach 2 Kerne und 6 Splitter; danach 2 Aufstiegssplitter des Titanen dieses Elements und 2 Kerne (das Multiwerkzeug: die eines beliebigen Titanen, beliebige Kerne).\n\nImperial (%s): 3 Imperiale Panzerplatten und 2 Enderzahnräder; danach ein Kolosskern, 3 Zahnräder und 3 Platten; danach 2 Aufstiegssplitter des Wächterkonstrukts oder des Ender-Kolosses, ein Kolosskern und 3 Platten.\n\nStellar (%s, nachts): 12 Sternenstaub; danach ein Sternkern und 16 Sternenstaub; danach 2 Aufstiegssplitter eines der drei Himmlischen und ein Sternkern.\n\nLeere (%s): 8 Leerenessenz; danach ein Urkern und 12 Leerenessenz; danach 2 Aufstiegssplitter des Leerenherrschers und ein Urkern.\n\nAufgestiegen (%s): ein Sternkern und 16 Leerenessenz; danach ein Urkern, ein Sternkern und ein Drachenherz; danach 2 Aufstiegssplitter des Ersten Aufgestiegenen, ein Urkern und ein Sternkern."`

   (Use the file's own German names for the bosses and items: `grep` them in `LangGenDe.java` as Task 4 did.)
5. After `complete.list`, before `.tip("complete.reset", ...)`, add:

```java
                    .p("complete.five",
                            "Stage V is done at the %s for every set: a Spark of the First, a Trial Star, then the set's material: 2 cores of the piece's element (Titan; the multitool any two), a Colossus Core (Imperial), a Star Core (Stellar), a Primordial Core (Void) or a Dragon Heart (Ascendant). The two splitters of stage IV must be of one boss: splitters of different bosses do not stack.",
                            "Stufe V wird für jedes Set am %s abgeschlossen: ein Funke des Ersten, ein Prüfungsstern, dann das Material des Sets: 2 Kerne vom Element des Teils (Titan; das Multiwerkzeug zwei beliebige), ein Kolosskern (Imperial), ein Sternkern (Stellar), ein Urkern (Leere) oder ein Drachenherz (Aufgestiegen). Die zwei Aufstiegssplitter von Stufe IV müssen von einem Boss sein: Splitter verschiedener Bosse lassen sich nicht stapeln.",
                            i(Abyss.ASCENSION_ALTAR))
```

6. Before `.h("sets", ...)` add:

```java
                    .h("pairs", "Two pieces", "Zwei Teile")
                    .p("pairs.text",
                            "Two or more pieces of a set bring its 2-piece bonus, inside a full set too; two pieces each of two sets bring both:\n\nTitan: each worn element at level I.\n\nImperial: +0.5 reach.\n\nStellar: slow falling while you sneak in the air (with all four pieces the full set's glide takes over: sneak to drop).\n\nVoid: immune to darkness.\n\nAscendant: +2 hearts.",
                            "Zwei oder mehr Teile eines Sets bringen seinen Zwei-Teile-Bonus, auch in einem vollen Set; je zwei Teile zweier Sets bringen beide:\n\nTitan: jedes getragene Element auf Stufe I.\n\nImperial: +0,5 Reichweite.\n\nStellar: sanft fallen, während du in der Luft schleichst (mit allen vier Teilen übernimmt das Gleiten des vollen Sets: schleichen, um zu fallen).\n\nLeere: immun gegen Dunkelheit.\n\nAufgestiegen: +2 Herzen.")
```

7. `sets.text`: replace the call by (now with three key arguments):

```java
                    .p("sets.text",
                            "A full set counts as the lowest stage among its four pieces:\n\nTitan: II every element one level higher, III permanent Resistance, IV Titan Stride (a sprinting jump lands with a shockwave of your elements), V Primal Force (%s: all your elements at once).\n\nImperial: II blink 16 every 4 s, III 20 every 3.2 s with a shockwave, IV 24 every 2.55 s, leaving an Afterimage that monsters chase, V 28 every 2.05 s, and %s calls two allied sentinels.\n\nStellar: II Regeneration II at night, III falling stars strike attackers, IV by day too, V the Supernova (%s).\n\nVoid: II dash every 3.2 s, III every 2.55 s, tearing through monsters, IV every 2.05 s, leaving a Void Rift, V every 1.65 s, and the Void Shroud.\n\nAscendant: II farther blink and faster dash, III allies near you regenerate, IV the Crown, V the Four Seals.",
                            "Ein volles Set zählt als die niedrigste Stufe seiner vier Teile:\n\nTitan: II jedes Element eine Stufe höher, III dauerhaft Resistenz, IV Titanenschritt (ein Sprintsprung landet mit einer Druckwelle deiner Elemente), V Urgewalt (%s: alle deine Elemente zugleich).\n\nImperial: II Blink 16 alle 4 s, III 20 alle 3,2 s mit Druckwelle, IV 24 alle 2,55 s mit einem Nachbild, das Monster jagen, V 28 alle 2,05 s, und %s ruft zwei verbündete Wächter.\n\nStellar: II Regeneration II bei Nacht, III Sternschnuppen treffen Angreifer, IV auch am Tag, V die Supernova (%s).\n\nLeere: II Sprint alle 3,2 s, III alle 2,55 s, reißt Monster mit, IV alle 2,05 s mit einem Leerenriss, V alle 1,65 s, und der Leerenschleier.\n\nAufgestiegen: II weiterer Blink und schnellerer Sprint, III Verbündete in deiner Nähe regenerieren, IV die Krone, V die Vier Siegel.",
                            TOGGLE, TOGGLE, ABILITY)
```

The test looks in the Imperial line for `II blink 16 every 4 s`, `III 20 every 3.2 s`, `IV 24 every 2.55 s`, `V 28 every 2.05 s` (stage, range, cooldown) and in the Void line for `II dash every 3.2 s`, `III every 2.55 s`, `IV every 2.05 s`, `V every 1.65 s`; in German `II Blink 16 alle 4 s` and `II Sprint alle 3,2 s` and so on. Each set's line starts with its name and a colon (`Imperial:`, `Void:` / `Leere:`), as the text above has it.

- [ ] **Step 3: The sets' own stage paragraphs, with their keys**

1. Titan section (chapter `titans`), after the `.p("armor.elements", ...)` call:

```java
                    .p("armor.stages",
                            "Set stage IV, Titan Stride: while you sprint, each jump lands with a shockwave of your elements (2 damage and each element's touch within 3 blocks, once a second). Set stage V, Primal Force: %s strikes with all your elements at once, 8 damage within 6 blocks, with each element's touch (every 45 s).",
                            "Set-Stufe IV, Titanenschritt: Während du sprintest, landet jeder Sprung mit einer Druckwelle deiner Elemente (2 Schaden und die Wirkung jedes Elements im Umkreis von 3 Blöcken, einmal pro Sekunde). Set-Stufe V, Urgewalt: %s schlägt mit all deinen Elementen zugleich zu, 8 Schaden im Umkreis von 6 Blöcken, mit der Wirkung jedes Elements (alle 45 s).",
                            TOGGLE)
```

2. Imperial section (chapter `empire`), after its `.p("armor.set", ...)`:

```java
                    .p("armor.stages",
                            "Set stage IV, Afterimage: each blink leaves an Ender image where it started; monsters chase it instead of you for 3 s (bosses are not fooled). Set stage V, Imperial Command: %s calls two allied sentinel constructs that fight at your side for 20 s (every 90 s).",
                            "Set-Stufe IV, Nachbild: Jeder Blink hinterlässt ein Enderbild, wo er begann; Monster jagen es 3 s lang statt dich (Bosse fallen nicht darauf herein). Set-Stufe V, Kaiserlicher Befehl: %s ruft zwei verbündete Wächterkonstrukte, die 20 s lang an deiner Seite kämpfen (alle 90 s).",
                            TOGGLE)
```

3. Stellar section (chapter `stars`), after its `.p("armor.set", ...)`:

```java
                    .p("armor.stages",
                            "Set stage IV, Daylight Stars: the falling stars strike your attackers by day too, half as often (every 4 s at most). Set stage V, Supernova: %s sets off a ring of starlight, 6 damage within 6 blocks, and monsters in it are blinded for 3 s (not bosses; every 40 s).",
                            "Set-Stufe IV, Taghelle Sterne: Die Sternschnuppen treffen deine Angreifer auch am Tag, halb so oft (höchstens alle 4 s). Set-Stufe V, Supernova: %s löst einen Ring aus Sternenlicht aus, 6 Schaden im Umkreis von 6 Blöcken, und Monster darin sind 3 s lang geblendet (keine Bosse; alle 40 s).",
                            ABILITY)
```

4. Void section (chapter `abyss`), after its `.p("armor.set", ...)`:

```java
                    .p("armor.stages",
                            "Set stage IV, Void Rift: your dash leaves a rift where it started that pulls monsters in for 2 s (not bosses). Set stage V, Void Shroud: instead of dying you become intangible for 3 s and come back with 30%% of your max health, once every 5 minutes (not against /kill or the void).",
                            "Set-Stufe IV, Leerenriss: Dein Sprint hinterlässt dort, wo er begann, einen Riss, der 2 s lang Monster hineinzieht (keine Bosse). Set-Stufe V, Leerenschleier: Statt zu sterben, wirst du 3 s lang unverwundbar und kommst mit 30 %% deiner maximalen Lebenspunkte davon, einmal alle 5 Minuten (nicht gegen /kill oder die Leere).")
```

5. Ascendant chapter, after `.p("powers.keys", ...)`:

```java
                    .p("powers.stages",
                            "Set stage IV, Crown: other players within 8 blocks of you deal +10%% damage (a gold spark marks a boosted hit). Set stage V, Four Seals: four realm seals orbit you; each takes one hit (a boss's up to its one-shot cap) and comes back 30 s after. The lower sets' own stage IV and V powers are theirs alone.",
                            "Set-Stufe IV, Krone: Andere Spieler im Umkreis von 8 Blöcken um dich verursachen +10 %% Schaden (ein goldener Funke zeigt einen verstärkten Treffer). Set-Stufe V, Vier Siegel: Vier Reichssiegel umkreisen dich; jedes fängt einen Treffer ab (bei einem Boss höchstens so viel, wie die Schutzregel gegen tödliche Einzeltreffer zulässt) und kehrt 30 s danach zurück. Die eigenen Kräfte der niedrigeren Sets auf Stufe IV und V gelten nur für diese Sets.")
```

(The German Codex calls the one-shot cap the `Schutzregel gegen tödliche Einzeltreffer`, `GuideChapters.java:321`.)

- [ ] **Step 4: The weapons' evolution**

In the `weapons` chapter:

1. `abilities.list`: English

   `"Swords and battleaxes (values for stage I / II / III / IV / V):\n\nTitan, by element: Frost slows (Slowness II, 3 / 4 / 5 / 6 / 7 s). Tide knocks back further (+1 / 1.5 / 2 / 2.5 / 3) and does +2 damage in water or rain. Storm: 20%% chance that lightning arcs to 2 / 3 / 4 / 5 / 6 enemies for 30 / 40 / 50 / 60 / 70%% of the damage. Magma burns (4 / 6 / 8 / 10 / 12 s).\n\nImperial: Ender Strike. Right-click to dash up to 6 / 8 / 10 / 12 / 14 blocks to the enemy you look at and strike it (cooldown 8 / 7 / 6 / 5 / 4.25 s).\n\nStellar: a critical hit at night, or anywhere in the Fallen Stars, calls a falling star onto the target: 4 / 6 / 8 / 10 / 12 damage around it (every 3 s at most).\n\nVoid: 20 / 30 / 40 / 45 / 50%% of each hit ignores armor, and you heal 5 / 8 / 12 / 14 / 16%% of the damage you deal.\n\nAscendant: Frost's slow, Magma's fire, Ender Strike, falling stars by day too, and the Void's pierce and healing."`

   German

   `"Schwerter und Kampfäxte (Werte für Stufe I / II / III / IV / V):\n\nTitan, je nach Element: Frost verlangsamt (Langsamkeit II, 3 / 4 / 5 / 6 / 7 s). Gezeiten stößt weiter zurück (+1 / 1,5 / 2 / 2,5 / 3) und macht in Wasser oder Regen +2 Schaden. Sturm: Mit 20 %% Chance springt ein Blitz auf 2 / 3 / 4 / 5 / 6 Gegner über (30 / 40 / 50 / 60 / 70 %% des Schadens). Magma setzt in Brand (4 / 6 / 8 / 10 / 12 s).\n\nImperial: Enderstoß. Rechtsklick, um bis zu 6 / 8 / 10 / 12 / 14 Blöcke zum anvisierten Gegner zu sprinten und zuzuschlagen (Abklingzeit 8 / 7 / 6 / 5 / 4,25 s).\n\nStellar: Ein kritischer Treffer bei Nacht, oder überall in den Gefallenen Sternen, ruft eine Sternschnuppe auf das Ziel: 4 / 6 / 8 / 10 / 12 Schaden um es herum (höchstens alle 3 s).\n\nLeere: 20 / 30 / 40 / 45 / 50 %% jedes Treffers ignorieren Rüstung, und du heilst 5 / 8 / 12 / 14 / 16 %% des verursachten Schadens.\n\nAufstieg: die Verlangsamung von Frost, das Feuer von Magma, Enderstoß, Sternschnuppen auch am Tag und Durchschlag und Heilung der Leere."`
2. `abilities.multitool`: replace `5 / 7 / 9` by `5 / 7 / 9 / 10 / 11` in both strings.
3. `evolution.text`: English `"Weapons evolve through five stages like armor. Defeat monsters with the weapon in your main hand to fill its resonance (a boss counts for everyone at the fight; a multitool also gains 2 per ore). Stage II needs 600, stage III 1,800, stage IV 4,000, stage V 8,000. Then complete the evolution where the tier's armor does, with the same materials (titan weapons: cores of their own element and splitters of its titan; stage V at the Ascension Altar)."`; German `"Waffen entwickeln sich wie Rüstung in fünf Stufen. Besiege Monster mit der Waffe in deiner Haupthand, um ihre Resonanz zu füllen (ein Boss zählt für alle, die mitkämpfen; ein Multiwerkzeug bekommt außerdem 2 pro Erz). Stufe II braucht 600, Stufe III 1.800, Stufe IV 4.000, Stufe V 8.000. Schließ die Entwicklung dann dort ab, wo es die Rüstung ihrer Stufe tut, mit denselben Materialien (Titanenwaffen: Kerne ihres eigenen Elements und Aufstiegssplitter seines Titanen; Stufe V am Aufstiegsaltar)."`
4. `evolution.gains`: English `"Swords and battleaxes gain +1 / +2 / +3 / +4 damage at stages II / III / IV / V (the multitool: +1 mining speed a stage); each stage strengthens the ability and changes the weapon's look; at stage V it glows."`; German `"Schwerter und Kampfäxte bekommen auf Stufe II / III / IV / V +1 / +2 / +3 / +4 Schaden (das Multiwerkzeug: +1 Abbautempo je Stufe); jede Stufe stärkt die Fähigkeit und verändert das Aussehen der Waffe; auf Stufe V leuchtet sie."`. The row is every weapon family's while they share their values; Task 20 rewrites the sentence if the bench gives a family its own.

- [ ] **Step 5: Run the tests**

Run: `./gradlew runData && ./gradlew runGameTestServer -PtestOnly='^c1_codex:|:(codextextiscomplete|codexheadingskeeptheirtext|codexisgivenonce|codexrecipesexist|finalechapter)$'`
Expected: `All 7 required tests passed :)`: the 2 new ones and the Codex's own tests (`GuideTests.codexTextIsComplete`: both languages and the same arguments for every key; `codexHeadingsKeepTheirText`, `codexIsGivenOnce`, `codexRecipesExist`; `FinaleCodexTests.finaleChapter`). If a Codex test has a page-count or text-length bound a longer `sets.text` breaks, split `sets.text` into `sets.text` (Titan, Imperial) and `sets.text2` (Stellar, Void, Ascendant), add `evolution.sets.text2` to the test's `formats` keys, and read the Void line from it (`paragraph(one(enL, "evolution.sets.text2"), "Void:")`, German `"Leere:"`).

- [ ] **Step 6: Mutation checks**

1. In `VoidAbilities.dashCooldown`, write `0.75` for `0.8`. Run `^c1_codex:theevolution`. Expected: FAIL, `English dash: "II dash every 3 s"` and more (the code's 60 ticks; the text still says 3.2 s). Restore.
2. In `WeaponAbilities`, write `ORE_RADIUS = {5, 7, 9, 10, 12}`. Run `^c1_codex:theweapons`. Expected: FAIL, `English ore radius: "5 / 7 / 9 / 10 / 12"`. Restore.
3. In `EvolutionCosts.recipes()`, give the Imperial stage IV `mat(Empire.COLOSSUS_CORE, 2)`. Run `^c1_codex:theevolution`. Expected: FAIL, `English Imperial stage IV: "2 splitters of the Sentinel Construct or of the Ender Colossus, 2 Colossus Core and 3 Plating"`. Restore.
4. In `GuideChapters`, write the German Shroud's `30 %%` as `30%%`; `./gradlew runData`; run `^c1_codex:theevolution`. Expected: FAIL, `no space before % in German: guide.celestialascent.abyss.armor.stages`. Restore; runData again.
5. In `StageValues`, give the titan family `new int[]{0, 1, 2, 3, 5}`. Run `^c1_codex:theweapons`. Expected: FAIL, `English gains: "Titan +1 / +2 / +3 / +5"` (the families now differ, the sentence still gives one row). Restore.
6. Change `evolution.intro`'s English text by a word without running runData; run `^c1_codex:theevolution`. Expected: FAIL, `en_us out of date for guide.celestialascent.evolution.intro (run runData)`. Restore.

- [ ] **Step 7: The full suite**

Run: `./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t19/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t19/suite.log`
Expected: `All 1964 required tests passed :)`.

- [ ] **Step 8: runData and the tree; Encodings check** (header), with `t19`.

Run: `./gradlew runData && git status --short`
Expected: ` M` for `GuideChapters.java`, `LangGen.java`, `LangGenDe.java` and both generated lang files; `?? src/main/java/com/celestialascent/test/EvolutionCodexTests.java`.

- [ ] **Step 9: Commit**

Message file `S\t19\msg.txt`:

```
C1 Task 19: the Codex's evolution to stage V

The evolution chapter: five stages, 4,000 and 8,000 resonance, stage
IV's splitters per set, stage V at the Ascension Altar, the 2-piece
bonuses, every set stage II to V with the recast times; the weapons
chapter's rows I to V; each set's stage IV and V powers with their
keys (Primal Force and Imperial Command on G, the Supernova on H); the
G key named the second armour ability. EvolutionCodexTests reads every
number from the code in both languages, each in its own paragraph, the
stage IV/V materials from EvolutionCosts, the weapons' damage per
family from StageValues, and checks both languages' formats.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/guide/GuideChapters.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/generated/resources/assets/celestialascent/lang src/main/java/com/celestialascent/test/EvolutionCodexTests.java && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t19/msg.txt`

---

### Task 20: The tier bench at stage V: the goal checked, the floor added, the titan rows on Titan gear, the tuning

**Spec:** §6.4 (with gear at the tier's stage, a tier V fight lasts at most x1.5 its tier I fight for all 11 bosses, Standard, solo; the titan rows from tier II on Titan gear at the tier's stage; STRETCH keeps passing; a new floor: tier V at least x1.0; if the goal is missed, the stage IV/V values are tuned, never the bosses; the B1 bench unaffected). **Decisions:** B.3 (the titan rows: the Titan set and titan sword and battleaxe at the tier's stage, in an element neutral for the boss), B.4 (the floor checked at tier V; II–IV logged), D.2 (only the stage IV/V values are tuned: §1.3's armour and weapon numbers, the `WeaponAbilities` IV/V entries, §2.2's ability numbers where they bear on fight length; bounds: weapons at most +8 damage at stage V, armour at most +6 armour a piece at V; every row keeps rising; **if the goal cannot be met inside the bounds, stop and report to the coordinator with each boss's ratio**; bosses never change; the final values and every ratio in BALANCE), D.3 (the bench is not deterministic across contexts: the numbers come from one full run; its wall time; the B1 bench rerun once at the end against BALANCE's last B1 table).

**The coordinator's decision R1: a second lever.** Decision D.2 is extended: the stage IV/V weapon damage may differ per weapon family (titan: its sword and battleaxe; imperial; stellar; void; ascendant). In each family the values keep rising (III's +2 < IV < V), V is at most +8 (`StageValues.WEAPON_DAMAGE_CAP`), and a later family's sword (battleaxe) at stage V still deals at least as much as an earlier family's, base damage plus bonus (titan < imperial < stellar < void < ascendant). The multitool's mining speed is not tuned. Task 3 laid the values out per family with the spec's +3/+4 everywhere, and `StageFiveTests.weaponValuesAtStagesFourAndFive` holds every bound, so this task changes only numbers.

**For the coordinator: BLOCKED is still possible.** If no per-family choice inside these bounds meets the goal (x1.5) and the floor (x1.0) for every row, this task stops before its commit and reports every ratio (decision D.2). Have the follow-up decision ready (whether the bounds or other IV/V numbers may move; D.2 forbids touching the bosses).

**Where the tuning bites.** A fight's length is the boss's health over the bench's damage per second: of the stage values only the weapons' damage moves it, armour does not (the bench measures the boss's death, not the player's). Which family a row's fight takes its bonus from (`BossReference.ROWS`, and amendment 3 for the titans): **titan** for the four titans (Titan gear from tier II) and for the Sentinel Construct and the Ender Colossus (titan frost weapons); **imperial** for the Astral Seraph, the Nebula Leviathan and the Sun Herald; **stellar** for the Void Sovereign and the First Ascendant. No row fights with a void or ascendant weapon: those two families move only as the order needs. The gear score counts every item at stage I, but a titan sword is still a better weapon than the netherite reference: offense (9 + 2.5) x 1.6 = 18.4 against the Frost and Tide Titans' rows' 16.8 (x1.095), so from tier II Standard's gear scaling (0.5, `Preset`) gives these two titans about x1.048 health (`GearScaling.health`; `BenchCompat.prepare` rescales at once, and the ratchet keeps the higher ratio); the Storm and Magma rows already hold a titan sword and stay x1. So the titan rows gain only the stage bonus, less that health. Rough estimates from the plan's review (linear damage per second over B2a's stage III ratios): the Seraph about x1.77 at +4, x1.51 at +7, x1.44 at +8; the Magma Titan x1.04 at +7, x0.99 at +8; the Frost Titan x1.07 at +7. With one global value the window was one value wide at best; per family the imperial rows and the titan rows move apart, but the order bound ties them (titan 9 + V_titan ≤ imperial 10 + V_imperial). The abilities on the bench's rows: the Stellar set's Daylight Stars (the Void Sovereign's row wears it; the bench fights at noon) adds damage; no row presses a key, sprints or stands near a second player, so Primal Force, Imperial Command, the Supernova, Titan Stride and the Crown never act; Four Seals and the Void Shroud keep the player alive, which does not shorten a fight.

**Files:**
- Modify: `src/main/java/com/celestialascent/test/AscensionBenchTests.java` (LF: `FLOOR`, `tierProblem`'s floor, the log's `floor=`, `tierBenchArithmetic`'s explicit cases)
- Modify: `src/main/java/com/celestialascent/test/BenchCompat.java` (CRLF; shared: the titan rows' gear in `prepare`'s tier branch)
- Modify (tuning, if the run calls for it): `src/main/java/com/celestialascent/evolution/StageValues.java` (LF: the IV and V entries of the per-family `WEAPON_DAMAGE` rows), and with a weapon change `src/main/java/com/celestialascent/test/StageFiveTests.java` (LF: the start-value pin of `weaponValuesAtStagesFourAndFive` becomes the tuned table) and, if two families then differ, the Codex's `weapons.evolution.gains` in `GuideChapters.java` (LF; Step 6)
- Modify: `docs/bosses2/BALANCE.md` (CRLF: the C1 bench section)
- Test: `src/main/java/com/celestialascent/test/AscensionBenchTests.java`: `titanRowsWearTitanGearFromTierII` (new, batch `c1_bench_gear`, 1 test; not a bench batch: it runs in the suite)

- [ ] **Step 1: The failing test**

Add to `src/main/java/com/celestialascent/test/AscensionBenchTests.java` (Edit tool, LF) after `tierPresetStagesTheGear`:

```java

    /** The batch of {@link #titanRowsWearTitanGearFromTierII}: a boss and a player of its own. */
    static final String TITAN_GEAR = "c1_bench_gear";

    /**
     * C1 amendment 3: from tier II a titan's row fights in the Titan set and with a titan sword and battleaxe, all of an
     * element neutral for that titan (the Frost Titan: tide), at the tier's stage, with the row's Sharpness and Protection;
     * a plain preset (tier I, B1's bench) keeps the row's netherite.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TITAN_GEAR)
    public static void titanRowsWearTitanGearFromTierII(GameTestHelper h) {
        BossReference.Row row = BossReference.row("frost_titan");
        com.celestialascent.titans.FrostTitan boss = h.spawn(com.celestialascent.titans.Titans.FROST_TITAN.get(), DifficultyWiringTests.AT);
        boss.setNoAi(true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        try {
            BenchGear.equip(p, row);
            BenchCompat.prepare(boss, "standard");
            h.assertTrue(p.getItemBySlot(EquipmentSlot.CHEST).is(net.minecraft.world.item.Items.NETHERITE_CHESTPLATE), "tier I: the row's netherite");
            BenchGear.equip(p, row);
            BenchCompat.prepare(boss, BenchCompat.tierPreset(AscensionTier.II));
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                ItemStack s = p.getItemBySlot(slot);
                h.assertTrue(s.getItem() instanceof com.celestialascent.titans.TitanArmorItem, slot + ": a titan piece");
                CoreTests.eq(h, com.celestialascent.titans.Element.TIDE, com.celestialascent.titans.TitanArmorItem.element(s), slot + ": tide, neutral for the Frost Titan");
                CoreTests.eq(h, 2, ArmorStages.stage(s), slot + ": at the tier's stage");
            }
            ItemStack sword = p.getInventory().getItem(0), axe = p.getInventory().getItem(1);
            h.assertTrue(sword.is(com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.TITAN, com.celestialascent.weapons.WeaponKind.SWORD).get())
                    && axe.is(com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.TITAN, com.celestialascent.weapons.WeaponKind.BATTLEAXE).get()),
                    "a titan sword and battleaxe");
            CoreTests.eq(h, com.celestialascent.titans.Element.TIDE, com.celestialascent.weapons.CelestialWeapon.element(sword), "the sword: tide");
            CoreTests.eq(h, 2, ArmorStages.stage(sword), "the sword at the tier's stage");
            CoreTests.eq(h, row.sharpness(), sword.getEnchantmentLevel(h.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                    .getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS)), "the row's Sharpness");
            CoreTests.eq(h, Map.of(com.celestialascent.titans.Element.FROST, com.celestialascent.titans.Element.TIDE,
                    com.celestialascent.titans.Element.TIDE, com.celestialascent.titans.Element.FROST), Map.of(
                    com.celestialascent.titans.Element.FROST, BenchCompat.neutralElement("frost_titan"),
                    com.celestialascent.titans.Element.TIDE, BenchCompat.neutralElement("tide_titan")), "frost's and tide's neutral elements");
            CoreTests.eq(h, List.of(com.celestialascent.titans.Element.FROST, com.celestialascent.titans.Element.TIDE),
                    List.of(BenchCompat.neutralElement("storm_titan"), BenchCompat.neutralElement("magma_titan")), "storm's and magma's");
        } finally {
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }
```

(Add `import java.util.Map;` to the file's imports.)

Run: `./gradlew runGameTestServer -PtestOnly='^c1_bench_gear:'`
Expected: compile error: `BenchCompat.neutralElement` does not exist.

- [ ] **Step 2: The titan rows' gear**

In `src/main/java/com/celestialascent/test/BenchCompat.java` (Edit tool, CRLF), in `prepare`, replace

```java
        if (tier != null) {
            int stage = AscensionBenchTests.gearStage(tier);
            for (Player p : boss.participants()) if (p instanceof ServerPlayer sp) stageGear(sp, stage);
```

by

```java
        if (tier != null) {
            int stage = AscensionBenchTests.gearStage(tier);
            Element neutral = neutralElement(boss.bossId().getPath());
            for (Player p : boss.participants()) {
                if (!(p instanceof ServerPlayer sp)) continue;
                if (neutral != null && tier.number >= 2) titanGear(sp, BossReference.row(boss.bossId().getPath()), neutral);
                stageGear(sp, stage);
            }
```

and add after `prepare`:

```java

    /**
     * A titan's element neutral for it (neither its weakness nor its resistance, BossCounters.COUNTERS): the element its row
     * fights in on Titan gear from tier II (C1 amendment 3); null for a boss that is no titan.
     */
    static Element neutralElement(String boss) {
        return switch (boss) {
            case "frost_titan", "magma_titan" -> Element.TIDE;
            case "tide_titan", "storm_titan" -> Element.FROST;
            default -> null;
        };
    }

    /**
     * A titan row's gear from tier II on (C1 amendment 3): the Titan set and a titan sword and battleaxe, all of the neutral
     * element, with the row's Sharpness and Protection (the gear its own drops build); the stage comes after
     * ({@link #stageGear}).
     */
    static void titanGear(ServerPlayer p, BossReference.Row row, Element element) {
        List<BossReference.Gear> weapons = List.of(new BossReference.Gear("celestialascent:titan_sword", element),
                new BossReference.Gear("celestialascent:titan_battleaxe", element));
        List<BossReference.Gear> armor = new ArrayList<>();
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) armor.add(new BossReference.Gear("celestialascent:titan_" + piece, element));
        BenchGear.equip(p, new BossReference.Row(row.boss(), weapons, row.sharpness(), armor, row.protection(), row.offense(), row.armorPoints(),
                row.toughness(), row.protectionPoints(), row.maxHealth(), row.typicalHit(), row.targetTicks()));
    }
```

(Add the imports `com.celestialascent.boss.difficulty.BossReference`, `com.celestialascent.titans.Element` and `java.util.ArrayList`; `java.util.List` is there. `BenchCompat` imports `BossTuning` and `Preset` from `boss.difficulty`, not `BossReference`.) Update `prepare`'s javadoc: `A tier preset (B2a) also puts the boss at its tier and every attacker's evolving gear at the stage a player realistically has there ({@link AscensionBenchTests#gearStage}); a titan's row first changes into Titan gear of a neutral element ({@link #titanGear}, C1).`

- [ ] **Step 3: The floor**

In `AscensionBenchTests.java` (Edit tool, LF):

1. After `STRETCH` add:

```java
    /** The floor (C1, spec §6.4): a tier V fight with stage V gear lasts at least this many times its tier I fight. */
    static final double FLOOR = 1.0;
```

2. In `check`, after the `goal` line add `        String floor = tier != AscensionTier.V ? "-" : (ratio >= FLOOR ? "ok" : "under") + (goalChecked(tier) ? "" : "(recorded)");`, extend the format string with ` floor=%s` at its end and pass `floor` as the last argument; in the class javadoc's log line add ` floor=&lt;-|ok|under&gt;` after the goal.
3. In `tierProblem`, after the goal's `if` add:

```java
        if (goalChecked(t) && ratio < FLOOR - 1e-9) {
            return String.format(Locale.ROOT, "%d fight ticks against tier I's %d (x%.2f): the floor is at least x%.2f",
                    ticks, target, ratio, FLOOR);
        }
```

4. In `tierBenchArithmetic` replace

```java
        h.assertTrue(goalChecked(AscensionTier.V) || tierProblem(2000, 1000, AscensionTier.V, 1.8) == null,
                "x2.0 at x1.8 health: within the stretch, the goal recorded until stage V");
```

by

```java
        h.assertTrue(goalChecked(AscensionTier.V), "the goal and the floor are checked at tier V (stage V exists)");
        h.assertTrue(tierProblem(1500, 1000, AscensionTier.V, 1.8) == null, "x1.5 at tier V: the goal's edge, inside");
        h.assertTrue(tierProblem(1501, 1000, AscensionTier.V, 1.8) != null, "past the goal");
        h.assertTrue(tierProblem(1000, 1000, AscensionTier.V, 1.8) == null, "x1.0 at tier V: the floor's edge, inside");
        h.assertTrue(tierProblem(999, 1000, AscensionTier.V, 1.8) != null, "under the floor");
        h.assertTrue(tierProblem(999, 1000, AscensionTier.IV, 1.6) == null && tierProblem(1700, 1000, AscensionTier.IV, 1.6) == null,
                "tier IV: neither the goal nor the floor (logged only, amendment 4)");
```

- [ ] **Step 4: The suite's tests**

Run: `./gradlew runGameTestServer -PtestOnly='^c1_bench_gear:|:(tierbencharithmetic|tierpresetstagesthegear)$'`
Expected: `All 3 required tests passed :)`.

Mutation checks: (1) in `tierProblem` write `ratio < FLOOR - 0.1`: run `:tierbencharithmetic$`: FAIL, `under the floor`. Restore. (2) Make `neutralElement` return `Element.STORM` for the Frost Titan: run `^c1_bench_gear:`: FAIL, `HEAD: tide, neutral for the Frost Titan`. Restore. (3) In `prepare`, skip `titanGear`: run `^c1_bench_gear:`: FAIL, `HEAD: a titan piece`. Restore.

- [ ] **Step 5: The bench run, with the spec's values**

Commit nothing yet. Run (about 15–25 minutes; time it):

`date +%T > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t20/run1.time; ./gradlew runGameTestServer -Pbench -PtestOnly='^bench_(tier_|fight_[a-z_]+_standard_1:)' > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t20/run1.log 2>&1; date +%T >> /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t20/run1.time; grep "\[BenchTier\]" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t20/run1.log | grep "tier=V "`

Expected: 11 `[BenchTier] boss=... tier=V stage=5 ... goal=<met|missed> floor=<ok|under>` lines, and the run's tests pass only if every boss meets both. Write the 11 ratios down (boss, V/I, goal, floor, the four tiers' stretches from the other `[BenchTier]` lines).

- [ ] **Step 6: Tune, if a ratio is out of [1.0, 1.5]**

Only these values move (decision D.2 as extended by the coordinator's decision R1); every row keeps rising; the bosses never change:
- **The weapon damage at stages IV and V, per weapon family** (`StageValues.WEAPON_DAMAGE`: the IV and V entries of the titan, imperial, stellar, void and ascendant rows). This is the lever: a fight shortens with its row's family's bonus ("Where the tuning bites" names each row's family). In each family III's +2 < IV < V, V at most +8 (`WEAPON_DAMAGE_CAP`); a later family's sword (battleaxe) at stage V deals at least an earlier one's, base damage plus bonus (sword base 9, 10, 11, 12, 14 for titan, imperial, stellar, void, ascendant; the battleaxe 2 more each): titan V ≤ imperial V + 1, imperial V ≤ stellar V + 1, stellar V ≤ void V + 1, void V ≤ ascendant V + 2. IV follows V: IV = 2 + ⌈(V − 2) / 2⌉ (V 4 → IV 3, 5 → 4, 6 → 4, 7 → 5, 8 → 5); tier IV is only logged (amendment 4), and STRETCH holds there with any IV above III's.
- `StageValues.ARMOR`/`TOUGHNESS`/`KNOCKBACK[3..4]`: armour does not shorten a fight; leave them unless the coordinator asks.
- `WeaponAbilities`' IV/V entries: only `STAR_DAMAGE` and `VOID_PIERCE`/`VOID_HEAL` reach a boss in a bench fight (no row uses Ender Strike), and no reference row holds a Stellar or Void weapon but the Sovereign's and the First Ascendant's Stellar swords (falling stars need critical hits, which the bench does not land): leave them.
- The multitool's mining speed is not tuned.

The search, smallest changes first, from the one global value Run 1 used (the spec's +3/+4 in every family). A round:
1. For each family with a bench row (titan, imperial, stellar): if one of its rows is over x1.5 and none under x1.0, its V goes up by 1; if one is under x1.0 and none over x1.5, its V goes down by 1 (not below +4); if it has rows on both sides, no value of that family helps: that is BLOCKED. Move at most these three values a round, each by 1, and the worst row's family first if two moves would break the order.
2. Then the order: raise void and ascendant only as far as the order needs (never below their +3/+4); if a bench family's move would break the order with another bench family's (for example titan V above imperial V + 1), move the lower family up instead if its rows allow it (every one of its rows stays at or over x1.0), else that is BLOCKED.
3. Rerun only tier V and tier I (about 5–8 minutes):

`./gradlew runGameTestServer -Pbench -PtestOnly='^bench_(tier_[a-z_]+_5|fight_[a-z_]+_standard_1):' > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t20/tune<k>.log 2>&1; grep "\[BenchTier\]" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t20/tune<k>.log`

Repeat until every row is in [x1.0, x1.5], or a family reaches its bound with a row still out (V +8 and a row over x1.5; V +4 and a row under x1.0): BLOCKED. **On BLOCKED, stop: report to the coordinator with every boss's V/I at each set of values tried, the stretch lines and the reason (the family and the bound), and do not commit.** Bosses are never changed in C1. A row that crosses an edge between two runs at the same values is the bench's noise (D.3): decide by the next run, never by retuning on one.

With weapon values other than the spec's:
- `StageFiveTests.weaponValuesAtStagesFourAndFive`'s first line pins the start values (`List.of(0, 1, 2, 3, 4)` for every family): replace it by the tuned table, for example `Map<SetId, List<Integer>> tuned = Map.of(SetId.TITAN, List.of(0, 1, 2, 4, 6), SetId.IMPERIAL, List.of(0, 1, 2, 5, 8), ...); for (SetId family : SetId.values()) CoreTests.eq(h, tuned.get(family), damageRow(family), family.key + "'s weapon damage by stage");` with the real values. Its bounds checks and `theGearScoreLeavesStagesFourAndFiveOut` (`9 + StageValues.weaponDamage(SetId.TITAN, st)`) read `StageValues` already.
- The Codex's `weapons.evolution.gains`: while every family has the same values, Task 19's sentence with the new row (`+1 / +2 / +<IV> / +<V>`); once they differ, one row per family, named as the weapons chapter names the tiers: English `"Swords and battleaxes gain, at stages II / III / IV / V: Titan +1 / +2 / +a / +b, Imperial +1 / +2 / +c / +d, Stellar +1 / +2 / +e / +f, Void +1 / +2 / +g / +h, Ascendant +1 / +2 / +i / +j damage (the multitool: +1 mining speed a stage); each stage strengthens the ability and changes the weapon's look; at stage V it glows."`, German `"Schwerter und Kampfäxte bekommen auf Stufe II / III / IV / V: Titan +1 / +2 / +a / +b, Imperial +1 / +2 / +c / +d, Stellar +1 / +2 / +e / +f, Leere +1 / +2 / +g / +h, Aufstieg +1 / +2 / +i / +j Schaden (das Multiwerkzeug: +1 Abbautempo je Stufe); jede Stufe stärkt die Fähigkeit und verändert das Aussehen der Waffe; auf Stufe V leuchtet sie."` `EvolutionCodexTests.theWeaponsEvolutionSaysTheCodesNumbers` looks for exactly these `<Family> +1 / +2 / +x / +y` rows (it needs no change); run `./gradlew runData` and `^c1_codex:` after the edit.
- The header's "C1 numbers" table is the plan's; BALANCE gets the final values (Step 8).

- [ ] **Step 7: The full tier run and the surveys, with the final values**

Run (time it): `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_(tier_|fight_[a-z_]+_standard_1:)' > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t20/final.log 2>&1; grep "required tests passed\|\[BenchTier\]" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t20/final.log`
Expected: `All 55 required tests passed :)` (44 tier fights and 11 tier I fights; report the real count) and 44 `[BenchTier]` lines, every tier V one `goal=met floor=ok`, every stretch at most 1.15. If this run misses where the tuning runs met (the bench is not deterministic across contexts, D.3), do not retune on this one run: report BLOCKED with both runs' ratios.

Then: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_survey_tier5_' > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t20/survey.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t20/survey.log`
Expected: `All 11 required tests passed :)` (no hit above a boss's one-shot cap at tier V's worst case; the gear's stage changes no boss hit before armour).

Then the B1 bench, once (decision D.3; about 15 minutes: B3b Task 25's whole `^bench_` run, 132 tests, took 20 minutes (BALANCE, "Bench (B3b Task 25)"), so do not take it for hung before 30): `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_fight_' > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t20/b1.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t20/b1.log`
Expected: every `bench_fight_*` test passes (B1's checks: each median within 10 % of its target, the groups within their bands). Compare its Standard solo medians with BALANCE's last B1 table (the "Bench (B3b Task 25)" run and the B2a tier I columns) and write each row's difference down: stage I gear has no C1 change but the First Ascendant's row's +4 health (decision B.5), which moves no fight's length (a player's health is not a boss's).

- [ ] **Step 8: BALANCE's C1 bench section**

Append to `docs/bosses2/BALANCE.md`'s C1 section (CRLF; a `S\t20\bench.py` like Task 1's `section.py` that appends text with CRLF), headed `### Tier bench at stage V (C1 Task 20)`:
- the commands, the commit the runs were on, each run's wall time (`run1.time`, the final run's);
- the setup: Standard, solo, gear at the tier's stage (tier V: stage V), the titan rows on Titan gear of their neutral element from tier II (amendment 3), the goal and the floor at tier V only (amendment 4);
- the table `| Boss | Family | I (target) | I (run) | II | III | IV | V | V/I | gearH (V) | Goal | Floor |` from the final run (`Family`: the weapon family whose bonus the row's fight takes; `gearH`: the gear scaling's health multiplier the `[Bench]` line logs for the tier V fight, about x1.05 for the Frost and Tide Titans on Titan gear), and the stretch table `| Boss | II (x1.2) | III (x1.4) | IV (x1.6) | V (x1.8) |`;
- why the titan rows gain only the stage bonus: the gear scaling Titan gear triggers ("Where the tuning bites": a titan sword over the netherite reference raises the Frost and Tide Titans' health about x1.048 from tier II);
- the tuning: the values tried per family, each round with its highest and lowest V/I, and the final `StageValues` IV/V values of every family (or "the spec's values, unchanged"), with the order bound checked;
- the B1 rerun: its result and each row's difference against the last B1 table.

- [ ] **Step 9: The suite**

Run: `./gradlew runData && ./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t20/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t20/suite.log`
Expected: `All 1965 required tests passed :)`.

- [ ] **Step 10: The tree; Encodings check** (header), with `t20`.

Run: `git status --short`
Expected: ` M` for `AscensionBenchTests.java`, `BenchCompat.java`, `BALANCE.md`, and, if tuned, `StageValues.java` and `StageFiveTests.java`, and if two families then differ also `GuideChapters.java` and the generated lang files.

- [ ] **Step 11: Commit**

Message file `S\t20\msg.txt` (fill the brackets from the run):

```
C1 Task 20: the tier bench at stage V, its goal and floor

The tier bench checks its goal at tier V with stage V gear (x1.5 its
tier I fight) and a new floor (at least x1.0); the titan rows fight in
the Titan set and titan weapons of an element neutral for their titan
from tier II. One full run on [commit], [wall time]: every boss within
[lowest]..[highest]; [the spec's IV/V values | the weapons' IV/V per
family: titan +[IV]/+[V], imperial ..., stellar ..., void ...,
ascendant ...]. The tier V survey and B1's bench pass unchanged.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add -A src/main/java/com/celestialascent src/generated/resources/assets/celestialascent/lang docs/bosses2/BALANCE.md && git status --short && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t20/msg.txt`

---

### Task 21: The showcase: every set at IV and V by day and night, the ten abilities, the weapons, the Codex in both languages

**Spec:** §6.3 (C1: every set at IV and V, front and back, in daylight and at night for the glow; the 10 new abilities; the weapons' new sprites; the Codex pages EN/DE; a gallery section). **Decisions:** G.6 (the shots go through the shared showcase lock; the coordinator builds the gallery section from them), E.7 (the coordinator's look after the showcase).

New steps only (the old shots stay comparable, art.md §5): `Showcase.c1Shots()` after `b3bShots()`, and `WeaponShowcase.c1Build()` called from it. Every shot is named `c1_*`, so `-PshowcaseOnly='c1_.*'` runs them (setup steps without a shot run in any filtered tour, as before).

Nine Codex anchors are added (no text changes): `evolution_costs`, `evolution_pairs`, `evolution_sets` in the evolution chapter, `weapon_evolution` in the weapons chapter, and `titan_stages`, `imperial_stages`, `stellar_stages`, `void_stages`, `ascendant_stages` right before Task 19's stage paragraphs, so each shot opens its spread.

The Crown's look (the coordinator's answer Q4) is a gold spark on another player's boosted hit: its shot adds a second player, a NeoForge `FakePlayer` beside the wearer, who hits a zombie. Task 11 sends the spark under the wearer (drawn at the struck zombie), and the wearer is the camera's player, so it sees it; a `FakePlayer` is in no level's player list and nobody tracks it, so a spark sent under the ally would never reach the client.

The Daylight Stars and Afterimage shots run without the tour's Resistance (Resistance V takes the whole hit, and the star must come from a hit that lands), and the blink aims at the floor about 7 blocks ahead: a blink straight down may not move, and then the image is hard to see.

**Files:**
- Modify: `src/main/java/com/celestialascent/client/Showcase.java` (CRLF; shared: one call after line 244, `c1Shots()` and its helpers)
- Modify: `src/main/java/com/celestialascent/client/WeaponShowcase.java` (CRLF: `c1Build()`)
- Modify: `src/main/java/com/celestialascent/guide/GuideChapters.java` (LF; shared: the nine anchors)
- Modify, only if the Four Seals shot shows the seals at the head or the feet: `src/main/java/com/celestialascent/client/FourSealsLayer.java` (LF: the orbit's `0.35`, Task 11)
- Generated: none (anchors write no text)

- [ ] **Step 1: The anchors**

In `src/main/java/com/celestialascent/guide/GuideChapters.java` (Edit tool, LF) insert `.anchor("<id>")` lines (same indentation as the chapter's other calls):
- in `chapter("evolution", ...)`: `.anchor("evolution_costs")` before `.h("complete", ...)`, `.anchor("evolution_pairs")` before `.h("pairs", ...)`, `.anchor("evolution_sets")` before `.h("sets", ...)`;
- in `chapter("weapons", ...)`: `.anchor("weapon_evolution")` before `.h("evolution", ...)`;
- `.anchor("titan_stages")` before the Titan section's `.p("armor.stages", ...)`, `imperial_stages`, `stellar_stages`, `void_stages` before theirs, `ascendant_stages` before `.p("powers.stages", ...)`.

Check no anchor id is taken: `grep -n 'anchor("' src/main/java/com/celestialascent/guide/GuideChapters.java | grep -c "evolution_\|weapon_evolution\|_stages"` before the edit: `0`.

- [ ] **Step 2: The steps**

In `src/main/java/com/celestialascent/client/Showcase.java` (Edit tool, CRLF), after the line `        b3bShots();` (244) add `        c1Shots();`, and add before `b3bShots`' method (line 8476):

```java
    // ------------------------------------------------------------------ C1: stages IV and V, set bonuses 2.0

    private static final String[][] C1_SETS = {{"titan", "frost"}, {"imperial", null}, {"stellar", null}, {"void", null}, {"ascendant", null}};

    /** The player's own armour: a full set at a stage (titan pieces infused with one element each, helmet first). */
    private static void c1Wear(ServerPlayer p, String set, int stage, String... elements) {
        String[] pieces = {"helmet", "chestplate", "leggings", "boots"};
        net.minecraft.world.entity.EquipmentSlot[] slots = {net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) {
            net.minecraft.world.item.ItemStack s = new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, set + "_" + pieces[i])));
            s.set(com.celestialascent.evolution.Stages.STAGE.get(), stage);
            if (elements.length > 0) s.set(com.celestialascent.titans.Titans.ELEMENT.get(), com.celestialascent.titans.Element.valueOf(elements[i % elements.length].toUpperCase(java.util.Locale.ROOT)));
            p.setItemSlot(slots[i], s);
        }
    }

    /** Three still zombies before the player (an ability's targets). */
    private static void c1Zombies(ServerPlayer p) {
        for (int k = -1; k <= 1; k++) cmd(p, "summon zombie " + (k * 2.5) + " 200 -2 {NoAI:1b,Rotation:[180f,0f],PersistenceRequired:1b}");
    }

    private static void c1Shots() {
        step(60, null, 0, 0, "kill @e[type=!minecraft:player]", "fill -24 200 -12 24 212 24 minecraft:air",
                "fill -24 199 -12 24 199 24 minecraft:polished_deepslate", "time set 6000", "weather clear", "tp @s 0 202 -8 0 0");
        // Every set at stages III, IV and V, front and back, by day and at night (the stage V glow)
        for (String time : new String[]{"6000", "18000"}) {
            String suffix = time.equals("6000") ? "" : "_night";
            for (String[] set : C1_SETS) {
                step(40, "c1_armor_" + set[0] + "_345" + suffix, 0, 8, CLEAR, "time set " + time, stagedStand(-2.2, set[0], set[1], 3),
                        stagedStand(0, set[0], set[1], 4), stagedStand(2.2, set[0], set[1], 5), "tp @s 0 201.3 -8.6 0 8");
                step(25, "c1_armor_" + set[0] + "_345_back" + suffix, 180, 8, "tp @s 0 201.3 -1.4 180 8");
            }
            // the titan's four elements at stage V
            step(40, "c1_armor_titan_elements_5" + suffix, 0, 8, CLEAR, "time set " + time, stagedStand(-3.3, "titan", "frost", 5),
                    stagedStand(-1.1, "titan", "tide", 5), stagedStand(1.1, "titan", "storm", 5), stagedStand(3.3, "titan", "magma", 5),
                    "tp @s 0 201.3 -9.4 0 8");
        }
        // The ten abilities, each on the player (third person, from the front), by day but for the Four Seals
        step(20, null, 0, 0, CLEAR, "time set 6000", "gamemode survival", "effect give @s minecraft:resistance 600 4 true", "tp @s 0 200 -6 180 10");
        step(30, null, 0, 0, CameraType.THIRD_PERSON_FRONT, p -> {
            c1Wear(p, "titan", 4, "frost", "tide", "storm", "magma");
            c1Zombies(p);
        });
        step(4, "c1_ability_titan_stride", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> {
            p.setSprinting(true);
            p.causeFallDamage(1.25f, 1f, p.damageSources().fall());
        });
        step(6, "c1_ability_primal_force", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> {
            c1Wear(p, "titan", 5, "frost", "tide", "storm", "magma");
            com.celestialascent.armor.ArmorSets.onKey(p, 1);
        });
        step(20, null, 0, 0, CameraType.THIRD_PERSON_FRONT, p -> {
            cmd(p, CLEAR);
            cmd(p, "effect clear @s minecraft:resistance"); // the Imperial and Stellar shots: a hit must land (Daylight Stars)
            c1Wear(p, "imperial", 4);
            c1Zombies(p);
            for (var z : p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class, p.getBoundingBox().inflate(12))) z.setTarget(p);
        });
        step(8, "c1_ability_afterimage", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> {
            p.setXRot(13); // the floor about 7 blocks ahead: the image stays at the start, the player lands beyond it
            com.celestialascent.armor.ArmorSets.onKey(p, 0);
            p.setXRot(10);
        });
        step(14, "c1_ability_imperial_command", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> {
            c1Wear(p, "imperial", 5);
            com.celestialascent.armor.ArmorSets.onKey(p, 1);
        });
        step(20, null, 0, 0, CameraType.THIRD_PERSON_FRONT, p -> {
            cmd(p, CLEAR);
            c1Wear(p, "stellar", 4);
            c1Zombies(p);
        });
        step(7, "c1_ability_daylight_stars", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> {
            var z = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class, p.getBoundingBox().inflate(12)).stream().findFirst();
            z.ifPresent(zz -> p.hurt(p.damageSources().mobAttack(zz), 1));
        });
        step(4, "c1_ability_supernova", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> {
            c1Wear(p, "stellar", 5);
            com.celestialascent.armor.ArmorSets.onKey(p, 0);
        });
        step(20, null, 0, 0, CameraType.THIRD_PERSON_FRONT, p -> {
            cmd(p, CLEAR);
            cmd(p, "tp @s 0 200 -6 180 10");
            cmd(p, "effect give @s minecraft:resistance 600 4 true");
            c1Wear(p, "void", 4);
            c1Zombies(p);
        });
        step(6, "c1_ability_void_rift", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> {
            p.setXRot(-10);
            com.celestialascent.armor.ArmorSets.onKey(p, 0);
        });
        step(5, "c1_ability_void_shroud", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> {
            cmd(p, "tp @s 0 200 -6 180 10");
            c1Wear(p, "void", 5);
            com.celestialascent.armor.ArmorSets.syncBonuses(p);
            p.removeEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE);
            p.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG).remove(com.celestialascent.abyss.VoidAbilities.SHROUD_KEY);
            p.hurt(p.damageSources().generic(), 1000);
        });
        step(20, null, 0, 0, CameraType.THIRD_PERSON_FRONT, p -> {
            cmd(p, CLEAR);
            c1Wear(p, "ascendant", 4);
            c1Zombies(p);
        });
        // The Crown: a second player (a FakePlayer) beside the wearer hits a zombie; the gold spark shows at the zombie (sent under the wearer).
        step(3, "c1_ability_crown", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> {
            var ally = net.neoforged.neoforge.common.util.FakePlayerFactory.get(p.serverLevel(),
                    new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("c1_crown_ally".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "c1_crown_ally"));
            ally.moveTo(p.getX() + 1.5, p.getY(), p.getZ());
            p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class, p.getBoundingBox().inflate(12)).stream().findFirst()
                    .ifPresent(z -> z.hurt(ally.damageSources().playerAttack(ally), 4));
        });
        step(30, "c1_ability_four_seals", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> {
            cmd(p, "time set 18000");
            c1Wear(p, "ascendant", 5);
        });
        step(10, "c1_ability_four_seals_hit", 180, 10, CameraType.THIRD_PERSON_FRONT, p -> {
            c1Zombies(p);
            var z = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class, p.getBoundingBox().inflate(12)).stream().findFirst();
            z.ifPresent(zz -> p.hurt(p.damageSources().mobAttack(zz), 5));
        });
        step(10, null, 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, CLEAR);
            for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[]{net.minecraft.world.entity.EquipmentSlot.HEAD,
                    net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
                p.setItemSlot(slot, net.minecraft.world.item.ItemStack.EMPTY);
            }
            cmd(p, "gamemode creative");
            cmd(p, "effect clear @s");
            cmd(p, "time set 6000");
        });
        // The weapons' stages III to V and the wall of every stage
        WeaponShowcase.c1Build();
        // The Codex, English then German
        for (String[] sp : new String[][]{{"evolution", null}, {"evolution", "evolution_costs"}, {"evolution", "evolution_pairs"}, {"evolution", "evolution_sets"},
                {"weapons", "weapon_evolution"}, {"titans", "titan_stages"}, {"empire", "imperial_stages"}, {"stars", "stellar_stages"},
                {"abyss", "void_stages"}, {"ascendant", "ascendant_stages"}}) {
            codex("c1_codex_" + (sp[1] == null ? sp[0] : sp[1]), null, sp[0], sp[1]);
        }
        for (String[] sp : new String[][]{{"evolution", null}, {"evolution", "evolution_costs"}, {"evolution", "evolution_pairs"}, {"evolution", "evolution_sets"},
                {"weapons", "weapon_evolution"}, {"ascendant", "ascendant_stages"}}) {
            germanCodex("c1_codex_" + (sp[1] == null ? sp[0] : sp[1]) + "_de", () -> GuideScreen.open(sp[0], sp[1]));
        }
        STEPS.add(new Step(10, p -> client(() -> {
            if (languageBefore != null) language(languageBefore);
            languageBefore = null;
        }), null, 0, 0, CameraType.FIRST_PERSON));
        STEPS.add(new Step(10, p -> Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(null)), null, 0, 0, CameraType.FIRST_PERSON));
    }
```

In `src/main/java/com/celestialascent/client/WeaponShowcase.java` (Edit tool, CRLF) add after `build()`:

```java

    /** C1: each tier's three weapons at stages III, IV and V on stands, and the wall of every sprite at every stage I to V. */
    static void c1Build() {
        step(40, null, 0, 0, "kill @e[type=!minecraft:player]", "time set 6000", "weather clear");
        for (String tier : TIERS) {
            List<String> cmds = new ArrayList<>(List.of(CLEAR));
            for (int k = 0; k < 3; k++) {
                for (int st = 3; st <= 5; st++) {
                    double z = -6.4 + (k * 3 + st - 3) * 1.6;
                    cmds.add(stand(4, z, tier, KINDS[k], st, tier.equals("titan") && k < 2 ? "frost" : null));
                }
            }
            cmds.add("tp @s -2.9 201.6 0 -90 9");
            step(50, "c1_weapons_lineup_" + tier, -90, 9, cmds.toArray(String[]::new));
        }
        STEPS.add(new Showcase.Step(60, p -> {
            cmd(p, CLEAR);
            cmd(p, "kill @e[type=item_frame]");
            cmd(p, "fill -10 199 9 14 206 9 minecraft:smooth_quartz");
            for (int t = 0; t < TIERS.length; t++) {
                for (int k = 0; k < 3; k++) {
                    for (int st = 1; st <= 5; st++) {
                        int x = 9 - (k * 6 + st - 1);
                        String el = TIERS[t].equals("titan") && k < 2 ? "frost" : null;
                        cmd(p, frame(x, 205 - t, 8, item(TIERS[t] + "_" + KINDS[k], st, el)));
                    }
                }
            }
            cmd(p, "tp @s 0 202.6 1.4 0 4");
        }, "c1_weapons_wall", 0, 4, CameraType.FIRST_PERSON));
    }
```

(`step`, `stand`, `item`, `frame`, `TIERS`, `KINDS`, `CLEAR`, `cmd` are `WeaponShowcase`'s own or `Showcase`'s statics it already uses; adapt the names if they differ. The wall is 17 columns wide, from x 9 to -9; the camera stands farther back than the old wall's.)

- [ ] **Step 3: Compile and the suite**

Run: `./gradlew compileJava && ./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t21/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t21/suite.log`
Expected: `BUILD SUCCESSFUL`, then `All 1965 required tests passed :)` (the anchors change no text: `./gradlew runData` then `git status --short src/generated` shows nothing).

- [ ] **Step 4: The showcase run, through the lock**

Run (Git Bash; one run, about 15 minutes for the filtered tour):

```bash
mkdir -p /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t21/shots
bash /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/tools/fairlock.sh wait c1 /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t21/lock.log
rm -rf run/saves/devworld && cp -r run/devworld run/saves/devworld
./gradlew runClient -Pshowcase -PshowcaseOnly='c1_.*' > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t21/client.log 2>&1
bash /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/tools/fairlock.sh release c1
cp run/screenshots/ca_c1_*.png /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t21/shots/ && ls /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t21/shots | wc -l
```

Expected: the client exits by itself at the tour's end; `55` shots: 22 armour shots (2 times of day × (5 sets × front and back + the titan's elements)), 11 ability shots (the ten abilities, the Four Seals twice), 6 weapon shots (5 lineups and the wall), 10 English and 6 German Codex shots. Report the real count and any missing shot's name. Kill every waiter and client you started before you report (`ps`; `taskkill //PID <pid> //F` for a stray `java` of this run only).

Look at each shot yourself first: a set's stage IV and V parts visible, the night shots showing the stage V glow, each ability's effect on screen (the ring, the strike, the image, the sentinels, the star, the dome, the rift, the shroud's dome, the Crown's gold spark at the struck zombie, the seals around the player), the weapons' sprites, the Codex spreads readable in both languages. The seals must circle at chest height: the layer draws in the model's flipped space (y down from the neck, `FourSealsLayer`'s `0.35`); if they sit at the head or the feet, change that number, rebuild, and rerun only `c1_ability_four_seals` and `c1_ability_four_seals_hit`. A shot that missed its moment (an effect already over, a camera inside a stand): change its step's wait or camera and rerun only it (`-PshowcaseOnly='c1_ability_supernova'`), through the lock again.

- [ ] **Step 5: The coordinator's look**

Report the shots' folder and the list, and wait for the coordinator's OK (decision E.7); the coordinator builds the gallery's C1 section from them (decision G.6). Then commit.

- [ ] **Step 6: The tree; Encodings check** (header), with `t21`.

Run: `git status --short`
Expected: ` M` for `Showcase.java`, `WeaponShowcase.java`, `GuideChapters.java` (the screenshots under `run/` are not tracked).

- [ ] **Step 7: Commit**

Message file `S\t21\msg.txt`:

```
C1 Task 21: the showcase's stages IV and V

New c1_* steps: every set at stages III, IV and V front and back by
day and at night (the stage V glow), the titan's elements at V, the
ten new set abilities on the player (the Crown's spark from a second,
fake player's hit), the weapons at III to V and the
wall of every sprite at every stage, the Codex's evolution, weapons
and set stage pages in English and German (nine new anchors).

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/client/Showcase.java src/main/java/com/celestialascent/client/WeaponShowcase.java src/main/java/com/celestialascent/guide/GuideChapters.java && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t21/msg.txt`

---

### Task 22: The docs: BALANCE's C1 section complete, LANE-GUIDE §3.17 and two hard rules

**Decisions:** G.5 (BALANCE: decisions, tuned values, the bench table, known limits, notes for C2/D/E; LANE-GUIDE: the stage-4/5 rules and the art band rule; the decisions file records the amendments).

**Files:**
- Modify: `docs/bosses2/BALANCE.md` (CRLF: the C1 section's decisions 5 to 26, the coordinator's answers and decisions after the review, "What C1 built", "Tests", "Notes for C2, D and E", "Known limits")
- Modify: `docs/bosses2/LANE-GUIDE.md` (CRLF: §3.17 after §3.16; hard rules 24 and 25; the contents' rule count)
- Create (scratch): `S\t22\docs.py`

- [ ] **Step 1: The texts**

Create `S\t22\docs.py`, which inserts both texts with CRLF (as Task 1's `section.py` did; the anchors it inserts before are quoted in it):

````python
"""C1's docs: BALANCE's C1 section completed (appended), LANE-GUIDE §3.17 and hard rules 24 and 25 (inserted). CRLF kept."""
import pathlib

ROOT = pathlib.Path(r"C:\modwork\ca_feature\bosses2")


def crlf(text):
    return text.replace("\r\n", "\n").replace("\n", "\r\n").encode("utf-8")


BALANCE = """
### Decisions taken where the spec was silent (continued)

5. **The numerals** live in `evolution/Numerals`; `AscensionTier.roman` delegates (decision C.2: one helper).
6. **The Ender Strike's cooldown floor (60 ticks) and the Void pierce's cap (0.5)** are named constants, pinned with every row at every stage.
7. **JEI cycles every multi-item slot** (`StationRecipe.Example.choices`): the listed bosses' splitters, and the titan multitool's any core, which showed one core before.
8. **The tooltip names every choice** of a slot, joined by " / " (both Imperial bosses' splitters; any core).
9. **The station's next cost** is dimmed ghosts of the next stage's materials in its empty slots, a slot's choices taking turns each second, only for a piece whose next step is that station's (`EvolutionCosts.ghosts`).
10. **The splitter and the Trial Star got a tooltip line, the Spark a JEI page**; the armour and weapon pages count five stages (`AscendantTextTests`' list grew to 66).
11. **The Titan 2-piece is the worn elements' whole level I**, the frost slow on attackers and the freeze immunity included, water breathing with faster swimming too (the coordinator's answer Q1; none of it is an attribute, so the gear score stays), idle while the full Titan set is worn.
12. **The Titan abilities' touches**: frost Slowness II (3 s Stride, 4 s Primal Force), tide a push of 0.6 or 1.2 (never a boss), storm +1 or +3 damage as lightning (dealt in the same hit: two hurts in one tick would meet the target's invulnerable ticks), magma 3 or 5 s of fire.
13. **The Afterimage's look** is a violet nebula pillar (`PlayerFx`); the image takes no damage (not even `/kill`: only its life or its owner ends it) and cannot be picked. A boss's minions take it as their target too (`BossMinion.setTarget` and `canAttack` accept a player's decoy, `AbilityTargets.decoy`; the coordinator's answer Q2); bosses never do.
14. **The allied sentinel**: 30 health, 4 attack damage, 4 armour, speed 0.3; it refuses every player's damage, so no ability, sweep or arrow of anyone's hurts it.
15. **The Supernova's blindness** is Blindness for 3 s, the target dropped, and no new target taken until it ends (`LivingChangeTargetEvent` cancelled): vanilla's Blindness alone does little to a mob.
16. **The Void Rift** pulls non-boss monsters within 5 blocks of its spot 0.15 a tick (made safe by `SafePush`), run by its owner's set tick; one rift a player.
17. **The Four Seals' look** is a synced 4-bit attachment (`celestialascent:four_seals`, synced only to connections with NeoForge's attachment channel) and a player render layer drawing each ready seal as its realm's lit Zenith lamp; a spent seal flashes (the coordinator's answer Q6). The attachment exists only while seals are ready (removed at 0 and when the set comes off; the coordinator's decision R4): NeoForge's initial sync (login, respawn, a change of dimension) sends every synced attachment a player holds without asking the predicate, and a connection without the channel throws on it.
18. **The Crown** raises any damage another player deals within 8 blocks of a worn Ascendant set at set stage IV or more, once however many wear it, never the wearer's own, never on a player, never damage that bypasses invulnerability; on a mod boss inside `bossHit` (under the cap). A boosted hit sends a small gold crown spark at its target (`PlayerFx`, under the wearer: the wearer and whoever sees the wearer get it; never under the target, whose own effects, a boss's, the client keys by that entity), at most once a second per ally (the coordinator's answer Q4).
19. **The stage V glow** is the existing `AutoGlowingGeoLayer` and `_glowmask`: stage V parts with glowing texels, and `mats.edge_glow` for lit trims; no Java.
20. **The band always starts below the old atlas**, whose height doubles, even where free rows were left in it: the old image is then the new one's top region, pixel for pixel.
21. **`StageBones` reads a bone's stage from `Stages.boneStage`**; stages IV and V show at once (no grow-in: only bosses grow parts in, and no boss has them).
22. **The previews**: a set's stage sheet has five columns once it has stage IV/V bones; the titan's stage III variant sheet hides them; the other sheets show every bone, stage V.
23. **The weapons' IV and V sprites** (16 by 16): IV a second glowing edge, guard gems, glowing tips, one more sparkle, stronger tier ornaments; V a bright tip and a glow ring round the silhouette (`Roles.halo`, now with the diagonals), on titan blades in the tinted layer.
24. **Each piece names its set's 2-piece bonus** in its tooltip (`tooltip.celestialascent.set2.<set>`).
25. **The ability classes are event subscribers** for their own listeners (static), so the instances `AscendantAbilities` embeds stay plain objects.
26. **The bench's titan rows' armour** wears the same neutral element as their weapons.

### The coordinator's answers and decisions after the plan's review

- **Q1** the Titan 2-piece is the whole level I (decision 11). **Q2** a boss's minions take the Afterimage (decision 13). **Q3** the recast follows the spec, stages II and III too ("Changed for existing gear" above). **Q4** the Crown's gold spark (decision 18). **Q5** the tide, storm and magma rows continue their step (decision 2). **Q6** the Four Seals' synced attachment and render layer (decision 17).
- **R1** the stage IV/V weapon damage may differ per weapon family (titan, imperial, stellar, void, ascendant), each family rising (III < IV < V, V at most +8) and a later family's sword (battleaxe) at stage V never below an earlier one's; the multitool's mining speed is not tuned. `StageValues.weaponDamage(family, stage)`; the tier bench (above) searched the values.
- **R2** the Stellar 2-piece is idle under the full Stellar set, as the Titan 2-piece is: the full set's glide and its sneak-to-drop win.
- **R3** the Void Shroud's cooldown lives under `Player.PERSISTED_NBT_TAG` ("PlayerPersisted"): a logout, a restart and a death all keep it.
- **R4** `celestialascent:four_seals` exists only while seals are ready (decision 17).
- **R5** every armour art task ran its proofs and the full suite before the coordinator's look.
- **R6** no mutation step restores a file with `git checkout --`: it copies the file aside and back, or patches and reverses in memory.
- **R7** a fresh survival test player refuses every hit for its first 60 ticks: every new test that hurts a player first calls `Bosses2Tests.hurtable(p)` (the player's light tick, 61 times).
- **Four Seals and knockback** (decision C.9's pin): a hit a seal takes whole runs vanilla's hurt on and so knocks back; in play the full Ascendant set's own knockback resistance (0.5 a piece, capped at 1) takes that knockback (`fourSealsAbsorbHits` pins both).
- **The G key** (`key.celestialascent.toggle`) is named the second armour ability ("Second Armor Ability", "Zweite Rüstungsfähigkeit"): at set stage V it fires Primal Force and Imperial Command.
- **The Ender Strike's tooltip** shows its cooldown with decimals (stage V: 4.25 s, the integer division showed 4 s).

### What C1 built

- `evolution/`: `Stages` (the components with their old ids, `MAX_STAGE` 5, 600/1800/4000/8000, `boneStage`), `Resonance`, `EvolutionCosts` (a step per set and stage; stage IV at the set's station with two splitters of one listed boss, stage V at the Ascension Altar with a Spark of the First, a Trial Star and the set's material; `ghosts`), `StageValues`, `Numerals`; `ArmorStages` keeps the armour's own parts and one-line delegates (Tasks 2, 3).
- The weapon rows to stage V with their clamp, floor and cap; the blink and dash cooldowns recast (x0.8 a stage, with floors) (Task 3).
- The display: the numerals I-V, the station's next cost, JEI's choices, the tooltip's choices, the materials' texts (Tasks 3, 4).
- Set bonuses 2.0: a 2-piece hook in `ArmorSets` (abilities and attribute bonuses, `set2_<set>_<name>`), the five 2-piece bonuses; the First Ascendant's reference row at 44 health (Task 5).
- `PlayerFx`, `AbilityTargets`, `PlayerAlly` (Task 6); the ten abilities: Titan Stride and Primal Force (7), Afterimage and Imperial Command with `Afterimage`, `AlliedSentinel` and its renderer, the bosses' guard against a player's ally, a boss's minions taking the image (`BossMinion`, `AbilityTargets.decoy`) (8), Daylight Stars and the Supernova (9), the Void Rift and the Void Shroud (10), the Crown with its spark and the Four Seals (11).
- The art: the stage helpers in `armorlib`, `Model.pack_banded`, `mats.edge_glow`, `StageBones` and the stage sheets to stage V, the proof tools in `tools/art/` (12); each set's stage IV and V parts and glow (13 to 17); the weapons' IV/V sprites and models (18).
- The Codex (19), the tier bench's goal and floor at stage V with the titan rows on Titan gear (20), the showcase's `c1_*` steps (21).

### Tests

| Class | Batch | Tests | Task |
|---|---|---|---|
| `EvolutionSplitTests` | default | 1 | 2 |
| `StageFiveTests` | `c1_stages` | 11 | 3 |
| `StageDisplayTests` | `c1_display` | 4 | 4 |
| `TwoPieceTests` | `c1_two_piece` | 6 | 5 |
| `PlayerFxTests` | `c1_fx` | 2 | 6 |
| `TitanStageTests` | `c1_titan` | 3 | 7 |
| `ImperialStageTests` | `c1_imperial` | 7 | 8 |
| `StellarStageTests` | `c1_stellar` | 3 | 9 |
| `VoidStageTests` | `c1_void`, `c1_void_run` (grid 181) | 4 | 10 |
| `AscendantStageTests` | `c1_crown`, `c1_crown_cap`, `c1_seals` | 5 | 11 |
| `ArmorLookTests` | `c1_look` | 3 | 12, 17 |
| `WeaponLookTests` | `c1_look` | 1 | 18 |
| `EvolutionCodexTests` | `c1_codex` | 2 | 19 |
| `AscensionBenchTests.titanRowsWearTitanGearFromTierII` | `c1_bench_gear` | 1 | 20 |

53 new tests: the suite went from 1912 to 1965. Changed: `ArmorStageTests` (stage III goes on to IV), `BossReferenceTests` (44 health; three pieces keep the 2-piece +4), `GuideTests` (the Trial Star's use), `AscendantTextTests` (66 keys), `AscensionBenchTests` (its javadoc, the floor, the explicit goal and floor cases), `Bosses2Tests` (`hurtable`, R7). The shared `BossMinion` changed (a player's decoy as a target), tested by `ImperialStageTests.aBossMinionTakesTheAfterimage`.

### Notes for C2, D and E

- **C2 (perks, sockets, the station's tabs):** `evolution/perk/` and `evolution/socket/` sit beside `evolution/`; `Stages.asFirstStage` is the one copy the gear score takes, to be extended to drop `perks` and `sockets`. The station's ghosts (`EvolutionCosts.ghosts`) belong to the Evolve tab. `StationRecipe.Example.choices` serves a Sockets category too. The 2-piece hook (`ArmorSets.pairAbility`, `pairBonus`) shows how a per-piece hook can tick; the perks' own dispatch is C2's (spec §6.1).
- **D (3D arsenal):** the weapons' 2D sprites of stages I to V (and the titan blades' gem layers) are what it replaces; `ItemModelGen.weapons()` overrides stages 2 to `MAX_STAGE`.
- **E (the port pass):** no new data component; one new synced attachment, the only new synced data of C1 (`celestialascent:four_seals`, NeoForge 21.1's `AttachmentType.Builder.sync` with a per-player predicate; held only while seals are ready, because NeoForge's initial sync asks no predicate: a port with another sync must keep that rule or its own) and one persisted-data key (`celestialascent:void_shroud` under `PlayerPersisted`, which survives a death); two new entity types (`afterimage`, `allied_sentinel`, MISC, never saved); `DataComponentIngredient`/`CompoundIngredient` for the splitters; `LivingFallEvent`, `LivingChangeTargetEvent` and `EntityRenderersEvent.AddLayers` per loader version; the armour textures' heights doubled (titan and ascendant 512 by 512); the stage V glow through each GeckoLib version's glowing layer; `AbilityKey` stays 0/1 (H/G).

### Known limits

- The Afterimage is a pillar of violet nebula, not a copy of the player's model.
- A Void Rift and the Four Seals' timers are the server's memory: a restart clears a rift and readies every seal (the Void Shroud's cooldown is kept in the player's persisted data: logout, restart and death keep it).
- The Trial's sweeps (arrival, pause, win) discard everything but players, items, XP orbs and the players' own things: allied sentinels and images go at a rush's pause.
- After a respawn with the gear kept (keepInventory), a worn full set's and 2-piece's attribute bonuses come back only when a piece changes: the sets a player wears are remembered by its UUID, and the new player object starts without the transient modifiers (as the full sets' bonuses have since 1.x).
- Daylight Stars uses the falling stars' existing look (`Fx.fall`), as stage III's stars do.
- The station shows the next cost only for a piece whose next step is that station's (a Titan piece at the Imperial Forge shows none).
"""

LANE = """### 3.17 Evolution 2.0, part one (C1: `evolution/`, set bonuses 2.0)

Spec: `docs/superpowers/specs/2026-12-20-evolution-2-design.md` (§1, §2); decisions:
`docs/superpowers/plans/2026-12-20-evolution-c1-decisions.md`; numbers and the plan's decisions: `docs/bosses2/BALANCE.md`,
"C1: Stages IV–V". Five stages for every armour piece and weapon; a 2-piece bonus per set; two new full-set abilities per
set at set stages IV and V. No payload or protocol change.

| Piece | What it gives |
|---|---|
| `evolution/Stages` | `MAX_STAGE` (5), `STAGE` and `RESONANCE` (ids `armor_stage`, `resonance`), `required` (600/1800/4000/8000), `evolve`, `asFirstStage` (the gear score's copy), `modifierId`/`isStageModifier` (`celestialascent:stage_*`), `boneStage` (a model bone's stage by its prefix) |
| `evolution/EvolutionCosts` | `Step(station, stationBlock, mats)` per set and stage; `step`, `matsFor`, `stationFor`, `ghosts`; `splitters(count, bosses...)` (one slot, one boss's, any of the listed), `stageFive(material)` (the Ascension Altar for every set) |
| `evolution/StageValues` | armour, toughness and knockback per stage; weapon damage per weapon family and stage (`weaponDamage(family, stage)`); the attribute handlers read them; the bench tunes only IV/V (weapons per family: each rising, V at most `WEAPON_DAMAGE_CAP` +8, a later family's never below an earlier one's at V) |
| `evolution/Resonance`, `Numerals` | what a kill is worth and the kill listener; I-V |
| `armor/ArmorSets` | `pieceCounts`, `pairedSets`, `pairAbility`, `pairBonus` (`set2_<set>_<name>`): a set's 2-piece bonus with two or more pieces, a full set's too; `syncBonuses` puts them on with the full set's |
| `armor/AbilityTargets` | `boss` (every CelestialBoss), `ally` (a `PlayerAlly`), `decoy` (an ally monsters take as a target: the Afterimage), `monster`, `monstersNear` |
| `armor/PlayerAlly` | `allyOwner`, `decoy`: a player's sentinel or image |
| `armor/PlayerFx` | `send(owner, spec)`: a player ability's Fx 2.0 effect under any owner entity, checked by `BossFx.prepare`; `sent()`/`sentBy()` for tests |

Rules:
- a new stage value comes from the `STAGE` component through an attribute handler, never baked into a stack (§3.12);
- a set's stage IV/V ability checks the worn set (`ArmorSets.fullSet(p) == <set>`), not only `ArmorStages.setStage` (rule 25);
- its damage is the player's magic (`indirectMagic(p, p)`), once a target and hit; bosses take it through their hurt (the 8 % cap); it never pulls, pushes, blinds or fools a boss (`AbilityTargets.boss`);
- its look goes through `PlayerFx` (a test reads `sentBy`); a listener of it is a static method of the set's ability class;
- a player's decoy: `BossMinion.setTarget` and `canAttack` take a player's decoy (`AbilityTargets.decoy`: the Afterimage) as well as a player or null, so a boss's minions chase the image (a shared-file change of C1); a boss never targets a player's ally (`CelestialBoss`' guard, rule 25's neighbour);
- a synced attachment of player state exists only while it has something to show (`removeData` otherwise; `AscendantAbilities.FOUR_SEALS`): NeoForge's initial sync (login, respawn, a change of dimension) sends every synced attachment a player holds without asking the sync predicate, and a connection without the attachment channel (a GameTest player's) throws on it;
- a test that hurts a fresh survival player calls `Bosses2Tests.hurtable(p)` first (§8: unhurtable for its first 60 ticks);
- a stage IV/V armour part follows rule 24: bones `stage4_`/`stage5_` after every other bone, packed by `Model.pack_banded` (stages I–III exactly as `pack()`, the IV/V cubes in a band below, the atlas height doubled), its glow through `_glowmask` (`mats.edge_glow` for lit trims); every art change runs `tools/art/armor/stage_proof.py <base>` (I–III unchanged per set), `tools/art/proof/hashes.py` before and after `tools/art/proof/regen_all.sh` and runData (every other file byte-identical), and `tools/art/armor/plane_scan.py` (no one-sided plane).

"""

RULES = """24. **A stage IV or V armour part never moves a stage I–III texel** (C1). Its bones are named `stage4_`/`stage5_`, come
    after every other bone (`armorlib.check_stage_bones`), and the script packs with `Model.pack_banded`; the proof is
    `tools/art/armor/stage_proof.py` against the base, with the hash proof for every other file. A naive `pack()` over
    the new cubes moves almost every UV of the set.
25. **A set's stage IV/V ability checks the worn set**, not only the set stage. `AscendantAbilities` holds its own Titan,
    Imperial, Stellar and Void instances, and `ArmorStages.setStage` is the Ascendant set's stage there: a lower set's
    new ability gated by the stage alone reaches every Ascendant wearer.
"""

balance = ROOT / "docs/bosses2/BALANCE.md"
data = balance.read_bytes()
assert data.endswith(b"\r\n")
balance.write_bytes(data + crlf(BALANCE))

lane = ROOT / "docs/bosses2/LANE-GUIDE.md"
s = lane.read_bytes().decode("utf-8")
anchor = "\r\n---\r\n\r\n## 4. Hard rules"
assert s.count(anchor) == 1
s = s.replace(anchor, "\r\n" + LANE.replace("\n", "\r\n").rstrip("\r\n") + "\r\n" + anchor, 1)
rule23_end = "    are safe.\r\n"
i = s.index("23. **No boss places a block that a tool or wax can change in place**")
j = s.index(rule23_end, i) + len(rule23_end)
s = s[:j] + RULES.replace("\n", "\r\n") + s[j:]
assert s.count("4. [Hard rules](#4-hard-rules) (22)") == 1
s = s.replace("4. [Hard rules](#4-hard-rules) (22)", "4. [Hard rules](#4-hard-rules) (25)")
lane.write_bytes(s.encode("utf-8"))
print("BALANCE and LANE-GUIDE updated")
````

Check before running: the bench section of Task 20 already sits at BALANCE's end (this appends after it); in LANE-GUIDE, §3.16 ends right before `---` and `## 4. Hard rules`, and rule 23 ends with `are safe.` (`grep -n "are safe\.\|^## 4\. Hard rules" docs/bosses2/LANE-GUIDE.md`). The coordinator's answers Q1–Q6 and decisions R1–R7 are written in already (decisions 11, 13, 17, 18 and their own list); if the bench (Task 20) tuned the weapon families apart, check that R1's line and the LANE row match its final values.

Run: `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t22/docs.py && python -I -c "import sys;[print(f, open(f,'rb').read().count(b'\r\n'), open(f,'rb').read().count(b'\n')) for f in sys.argv[1:]]" docs/bosses2/BALANCE.md docs/bosses2/LANE-GUIDE.md`
Expected: `BALANCE and LANE-GUIDE updated` and two equal numbers on each line.

- [ ] **Step 2: Check the numbers against the repo**

The tests table's counts against the suite: `grep -c "@GameTest(" src/main/java/com/celestialascent/test/{EvolutionSplitTests,StageFiveTests,StageDisplayTests,TwoPieceTests,PlayerFxTests,TitanStageTests,ImperialStageTests,StellarStageTests,VoidStageTests,AscendantStageTests,ArmorLookTests,WeaponLookTests,EvolutionCodexTests}.java` (with the parenthesis: a bare `@GameTest` also counts the class's `@GameTestHolder` line): 1, 11, 4, 6, 2, 3, 7, 3, 4, 5, 3, 1, 2 (52, and the bench test's 1: 53). A count that differs (a review's added test): correct the table and the total.

- [ ] **Step 3: The suite and the tree; Encodings check** (header), with `t22`.

Run: `./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t22/suite.log 2>&1; grep "required tests passed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t22/suite.log && git status --short`
Expected: `All 1965 required tests passed :)`; ` M docs/bosses2/BALANCE.md`, ` M docs/bosses2/LANE-GUIDE.md`.

- [ ] **Step 4: Commit**

Message file `S\t22\msg.txt`:

```
C1 Task 22: BALANCE's C1 section, LANE-GUIDE 3.17, rules 24 and 25

BALANCE: the plan's decisions 5 to 26, the coordinator's answers and
decisions after the review, what C1 built, its tests, notes for C2, D
and E, the known limits. LANE-GUIDE: section 3.17 (the
evolution package, the 2-piece hook, AbilityTargets, PlayerFx, the
abilities' rules, the art band) and hard rules 24 (a stage IV/V part
never moves a stage I-III texel) and 25 (a stage IV/V ability checks
the worn set).

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add docs/bosses2/BALANCE.md docs/bosses2/LANE-GUIDE.md && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t22/msg.txt`

---

### Task 23: The closing: three suite runs, runData, encodings, the commit list, preview14

**Decisions:** G.5 (the closing task: three full runs, runData, encodings, the commit list, `./gradlew jar -Pmod_version=2.0.0-preview14` copied to `C:\modwork\ca_feature\preview\`), A (C1 ends with preview14).

**Files:**
- Modify: `docs/bosses2/BALANCE.md` (CRLF: the C1 section's "Runs")
- Built (not committed): `build/libs/celestialascent-2.0.0-preview14.jar`, copied to `C:\modwork\ca_feature\preview\`

- [ ] **Step 1: Three full suite runs in a row**

Run, three times one after another (each its own log):

```bash
mkdir -p /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t23
for n in 1 2 3; do
  ./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t23/suite_$n.log 2>&1
  grep -n "required tests passed\|tests failed\|BUILD SUCCESSFUL in" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t23/suite_$n.log
done
```

Expected: `All 1965 required tests passed :)` three times (more if a later review added tests: the number Task 22's table says). Write each run's wall time down. A failure in any run is a finding: read its log, find the cause (a flaky wait, a test leaking into its neighbour: the auras' batches, the abilities' maps keyed by player; a real defect), fix it with its own failing test where it can have one, commit the fix (its own message), and start the three runs again.

- [ ] **Step 2: runData**

Run: `./gradlew runData && git status --short`
Expected: nothing.

- [ ] **Step 3: Encodings over everything C1 changed**

```bash
git diff --name-only fb8621d0..HEAD > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t23/files.txt
python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/tools/encodings.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t23/files.txt
```

Expected: `<n> text files: strict UTF-8, no BOM, no U+FFFD, no mixed line endings; committed blobs without CR: <n>` and no line starting `BAD` (PNGs are skipped by extension). Also: `git diff fb8621d0..HEAD -- gradle.properties` prints nothing.

- [ ] **Step 4: The art, one last time**

Run: `python -I tools/art/armor/stage_proof.py fb8621d0 && python -I tools/art/armor/plane_scan.py && (cd tools/art/armor && python -B validate.py | tail -1)`
Expected: `STAGE PROOF OK (28 checks)` (all five sets against C1's base: stages I–III as they were), `146 plane faces-pairs checked, 0 suspicious`, `0 error(s), 0 warning(s)`.

- [ ] **Step 5: The commit list**

Run: `git log --oneline fb8621d0..HEAD > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t23/commits.txt; wc -l < /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t23/commits.txt`
Expected: the coordinator's docs commit, one commit per task (22 before this one) and one per fix the reviews asked for; `git log fb8621d0..HEAD --format=%B | grep -c "^Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>$"` equals the count of commits made by the tasks and fixes; `git log fb8621d0..HEAD --format="%an %ae" | sort -u` prints only `Bleron bleronregja1@gmail.com`.

- [ ] **Step 6: preview14**

Run: `./gradlew jar -Pmod_version=2.0.0-preview14 && unzip -p build/libs/celestialascent-2.0.0-preview14.jar META-INF/neoforge.mods.toml | grep -n "^version"`
Expected: `BUILD SUCCESSFUL` and `version="2.0.0-preview14"`.

Run: `cp build/libs/celestialascent-2.0.0-preview14.jar /c/modwork/ca_feature/preview/ && ls -la /c/modwork/ca_feature/preview/ | grep preview14 && git status --short`
Expected: the jar there; an empty status (the jar lives in `build/`, which is ignored). Nothing else is copied anywhere (no CurseForge profile, no server).

- [ ] **Step 7: "Runs" in BALANCE**

Append to BALANCE's C1 section (CRLF; the Edit tool at the file's end keeps it):

```markdown
### Runs

- **The full suite:** three times in a row, "All 1965 required tests passed" each time (1912 and the 53 new tests), in <a>, <b> and <c> minutes.
- **runData** left the tree clean.
- **Encodings:** every text file C1 changed (<n> files) decodes as strict UTF-8, with no byte order mark and no U+FFFD. No working copy mixes line endings, and no committed blob has a CR.
- **The art:** the stage proof against `fb8621d0` OK for all five sets (28 checks), 146 planes and none one-sided, the armour validator clean.
- **The preview jar:** `./gradlew jar -Pmod_version=2.0.0-preview14` built `build/libs/celestialascent-2.0.0-preview14.jar` (its `neoforge.mods.toml` says version 2.0.0-preview14), copied to `C:\modwork\ca_feature\preview\` (`gradle.properties` unchanged).
```

with `<a>`, `<b>`, `<c>`, `<n>` from Steps 1 and 3.

Message file `S\t23\msg.txt`:

```
C1 Task 23: the closing runs

Three full suite runs in a row (1965 each), runData clean, every text
file C1 changed checked for its encoding and line endings, the art's
stage proof against the base for all five sets; the preview14 jar built
from the closed tree and copied to the preview folder.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add docs/bosses2/BALANCE.md && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/c1/t23/msg.txt`

- [ ] **Step 8: The report**

The three runs' times, the encodings line, the art's three lines, the commit count and list (`t23/commits.txt`), the jar's path and size, and every finding of Step 1 with its fix commit.

---


---

## Self-review (the planner's, at `fb8621d0`; revised after the plan's three reviews and the coordinator's answers Q1–Q6 and decisions R1–R7)

### Spec coverage (C1's parts)

| Spec | What | Task(s) |
|---|---|---|
| §1.1 | thresholds 600/1800/4000/8000, full resonance before the station, `worth` and the Resonance enchantment unchanged | 2 (split, values kept), 3 (`resonanceLeadsToStagesFourAndFive`) |
| §1.2 | stage IV at the set stations (splitters, cores, plating), stage V at the Ascension Altar, titan element rules, weapons follow their set | 3 (`stageFourAtTheSetStations`, `titanStageFourFollowsTheElement`, `stageFiveAtTheAscensionAltar`), amendment 1 |
| §1.3 | armour and weapon values at IV/V, multitool mining speed, `WeaponAbilities` rows to V with floors | 3 (`armourValuesAtStagesFourAndFive`, `weaponValuesAtStagesFourAndFive`, `weaponRowsRiseWithTheirFloors`), 20 (tuning) |
| §1.4 | old saves' stages I–III read and evolve on, codec 1–5, upgrades reset to I | 3 (`oldPiecesReadAndEvolveOn`) |
| §1.5 | the gear score's stage-I copy (one function, `Stages.asFirstStage`), set bonuses counted, the bench goal checked | 2, 3 (`theGearScoreLeavesStagesFourAndFiveOut`), 5 (2-piece attributes), 20 |
| §1.6 | armour `stage4_`/`stage5_` bones, stage V glow, `StageBones`, I–III and every other asset proven unchanged; 30 weapon sprites, gem layers, overrides to 5 | 12 (tools, `StageBones`, band), 13–17 (one set each), 18 (weapons) |
| §1.7 | numerals I–V in tooltip, message and lang; the station's next cost; JEI (IV in set stations, V in the altar, the splitter slot cycling); material tooltips and JEI info; Codex EN/DE | 2 (`Numerals`), 3 (`theNumeralsReadIToV`, lang), 4 (station, JEI, tooltips, text tests), 19 (Codex) |
| §2.1 | the five 2-piece bonuses, mixed sets, a full set has its 2-piece too | 5 |
| §2.2 | the ten abilities, keys, 2.0 effect geometry, the limits against bosses | 6 (`PlayerFx`, `AbilityTargets`), 7 (Titan), 8 (Imperial), 9 (Stellar), 10 (Void), 11 (Ascendant) |
| §2.3 | blink and dash recast, floors, nothing at or below 0 | 3 (`recastCooldownsKeepTheirFloors`) |
| §2.4 | 2-piece attributes in the gear score, abilities not | 5 (`ascendantTwoPieceHealthCounts`, B.5 check), 3 |
| §6.1 | `evolution/` (stage/resonance, thresholds, costs, values, numerals); `ArmorStages` delegates; abilities in each set's class; the 2-piece hook in `ArmorSets` | 2, 3, 5, 7–11 |
| §6.2 | every C1 test line | 3 (resonance, recipes, values, rows, recasts, gear score, old saves, numerals), 4 (display), 5 (2-piece incl. mixed), 7–11 (each ability and its boss limits), 12, 17, 18 (art proofs and looks) |
| §6.3 | every set at IV and V front/back day/night, the 10 abilities, the weapons' sprites, the Codex EN/DE; the gallery section | 21 (the coordinator builds the gallery from the shots, G.6) |
| §6.4 | tier bench goal ×1.5 and floor ≥1.0 at tier V, titan rows on Titan gear, STRETCH kept, tuning values not bosses, B1 unaffected | 20 (amendments 3, 4) |
| §6.6 | three full runs, then preview14 | 23 |

Decisions: A (scope; `evolution/` leaves room for `perk/` and `socket/`, Task 2's layout) · B.1–B.5 (header amendments; Tasks 3, 4, 5, 7–11, 20) · C.1 (Task 3 is the one commit that raises `MAX_STAGE`) · C.2 (Task 2) · C.3 (Task 5) · C.4, C.5 (Task 6, used in 7–11) · C.6 (Task 8, `CelestialBoss` guard tested for all 11 bosses) · C.7 (Task 8) · C.8 (Task 10, incl. the Trial run on grid 181) · C.9 (Task 11, incl. the 0-amount knockback pin) · C.10 (Tasks 7–9, Codex keys in 19) · D.1–D.3 (Task 20, stop-and-report rule in Step 6) · E.1–E.7 (Tasks 12–18; each set task runs its proofs and the suite, then stops at its renders for the coordinator's OK (R5), the weapons task commits first and the look follows) · F (Tasks 2–4, 19) · G.1–G.6 (every task; docs 22; closing 23; showcase lock 21).

### Placeholder scan
Searched every part for "TBD", "TODO", "fill in", "similar to Task", "implement later": none. The `<n>`/`<k>`/`<IV>`/`<V>` left are values the implementer reads off a run (a file count, a tuning round's number, the tuned bonuses, Task 23's run times), each with the rule that gives it; every subset run now names its expected count (the read-offs of Tasks 4, 5, 10 and 11 are counted).

### Type consistency (checked by a cross-reference script over all parts)
- Test helpers used outside their task are package-private statics in `com.celestialascent.test`, defined before their first use: `Bosses2Tests.hurtable` (Task 5; used in 5, 8, 9, 10, 11: every new test that hurts a player, R7), `StageFiveTests.at/titanAt/splitters` (Task 3; used in 4, 19), `StageFiveTests.damageRow` (3; its start-value pin is Task 20's to change), `TwoPieceTests.wear` (5; used in 19), `TitanStageTests.wearAscendant` (7; used in 8–11), `ArmorLookTests.LOOK/ASSETS/open/png` (12; used in 17, 18). Tasks 7 and 11 ask an Ascendant wearer's stride gate through `TitanAbilities.onLand(new LivingFallEvent(...))` (a flier gets no fall event); `TitanStageTests.land` stays Task 7's.
- Constants named in the Codex test (Task 19) exist where their task defines them: `TitanAbilities.STRIDE_DAMAGE/STRIDE_RADIUS/STRIDE_GAP/PRIMAL_RADIUS/PRIMAL_DAMAGE/PRIMAL_COOLDOWN` (7), `ImperialAbilities.COMMAND_COOLDOWN` and the public `range/cooldown` (3, 8), `StellarAbilities.STAR_GAP/STAR_GAP_DAY/NOVA_RADIUS/NOVA_DAMAGE/NOVA_BLIND/NOVA_COOLDOWN` (9), `VoidAbilities.RIFT_TICKS/SHROUD_HEALTH/SHROUD_TICKS/SHROUD_COOLDOWN/dashCooldown` (3, 10), `AscendantAbilities.CROWN_RADIUS/CROWN_FACTOR/SEAL_RECHARGE` (11), `Afterimage.LIFE`, `AlliedSentinel.LIFE` (8), `StageValues.weaponDamage(SetId, int)` (2, 3) and the stage IV/V materials through `EvolutionCosts.step` (3).
- Names added by the revision, defined before their use: `AbilityTargets.decoy` and `PlayerAlly.decoy` (8, used by `BossMinion` and `Afterimage`), `AlliedSentinel.threat` public (8), `AscendantAbilities.SPARK_GAP`/`spark`/`crownWearer` (11), `StageValues.WEAPON_DAMAGE_CAP` (3, used in 3 and 20), `VoidStageTests.persisted` (10), `AscendantStageTests.seals` (11).
- `VoidAbilities.riftAt` (10) is the one used by Task 11's mixed-wearer test; `StellarAbilities.underNightSky` exists at `fb8621d0` (`stars/StellarAbilities.java:17`).
- `StageValues`' arrays are private; Task 20 names the per-family `WEAPON_DAMAGE` rows as the values to edit, and the tests read them through `StageValues.weaponDamage(family, stage)`.
- Planned tests: 1 + 11 + 4 + 6 + 2 + 3 + 7 + 3 + 4 + 5 + 2 + 1 + 1 + 2 + 1 = 53 (Task 8's seventh: `aBossMinionTakesTheAfterimage`, answer Q2), matching each task's `@GameTest(` count and the header's table: 1912 → 1965. The review's other additions (the every-item recipe sweep, the Crown's spark, the Shroud's death-proof key, the seals' attachment rule, the per-family weapon bounds) went into existing tests.

### What the planner could not prove
The Java is written against `fb8621d0`'s code and NeoForge 21.1.219's sources, not compiled (the brief kept the repo read-only and the suite out of the worktree). The art steps were run in a scratch copy and are proven there (validate 0/0, content proof 28 checks, plane scan 146 pairs, 0 suspicious; weapon stages 1–3 byte-identical). The bench numbers in Task 20 are estimates from BALANCE; the run decides.
