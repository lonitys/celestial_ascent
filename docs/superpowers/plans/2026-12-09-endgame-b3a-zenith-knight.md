# B3a The Zenith and the Knight Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build B3a of Celestial Ascent 2.0: the Zenith (its own dimension, a throne arena per group, the start at the Ascension Altar with a Zenith Sigil, the bound sky, the fall rescue, death and return) as a second kind of the Trial's runs, and the First Ascendant as a knight through his four realm phases, ending at 40 % with his full loot (the temporary end B3b removes).

**Architecture:** The Trial's run system (`trial/`) is generalised first, alone and test-guarded: a run gets a kind (`TrialRun.Kind` RUSH or ZENITH) and one `RunArena` (arena kind, level, slot, centre) instead of loose fields, slots are counted per arena kind, the start takes `RunTerms` (the rush's or the Zenith's), and the boss link is answered by `TrialRuns.runOf(CelestialBoss)` for both a rush boss's `rushRun` and the knight's own `runId`. On that base the Zenith (`zenith/`) adds its geometry, blocks, template, start, sky binding and rescue, and the knight (`ascendant/`) is a `CelestialBoss` with four realm phases set up lazily in `passiveTick` and torn down in `onPhaseChange`, his damage in one constants table, his echoes on the existing minions behind a small additive echo flag. Every shared change is additive; B2b's 1673 tests pass after every task.

**Tech Stack:** NeoForge 21.1.219 (Minecraft 1.21.1), GeckoLib 4.9.3, Java 21, vanilla GameTest (no JUnit; "pure" tests are GameTests that spawn nothing), Python 3 art and data tools (`tools/art/`, `tools/ruins/tpl.py`, `tools/make_dimensions.py`).

---

**Spec:** `docs/superpowers/specs/2026-12-09-endgame-b3-final-boss-design.md` (b4b5f353), B3a parts: §1, §2.1, §2.2, §2.5, §3 and §4 as §4.5 assigns them.
**Decisions (binding):** `docs/superpowers/plans/2026-12-09-endgame-b3a-decisions.md` (1120fb8d), sections A to M. Where this plan adapts a decision to the code, it says so in the task and in the planner's open questions (`C:\Users\thesk\AppData\Local\Temp\claude\60eb67a2ef544695\5ce1c9a8-253e-414c-a81f-e4fc326e3965\scratchpad\b3a\planner_notes.md`).
**Code maps:** `C:\Users\thesk\AppData\Local\Temp\claude\60eb67a2ef544695\5ce1c9a8-253e-414c-a81f-e4fc326e3965\scratchpad\b3a\codemap_framework.md`, `codemap_integration.md`, `codemap_zenith.md` (written at b4b5f353; the code is unchanged at 1120fb8d).
**Worktree:** `C:\modwork\ca_feature\bosses2`, branch `feature/bosses-2`.
**Base:** `1120fb8d`, 1673 GameTests (`All 1673 required tests passed :)`).

Paths below are relative to the worktree. `J/` = `src/main/java/com/celestialascent/`, `T/` = `J/test/` (all GameTests live there), `R/` = `src/main/resources/assets/celestialascent/`, `D/` = `src/main/resources/data/celestialascent/`, `G/` = `src/generated/resources/`, `A/` = `tools/art/`. Every Java path in a task is written out in full.

## The coordinator's answers to the open questions

The coordinator answered the planner's 37 open questions (`C:\Users\thesk\AppData\Local\Temp\claude\60eb67a2ef544695\5ce1c9a8-253e-414c-a81f-e4fc326e3965\scratchpad\b3a\planner_notes.md`) on 2026-12-09; this section is that answer file, `coordinator_answers.md`, in full. These answers bind every task and override the tasks' text where they differ; the decisions file (`docs/superpowers/plans/2026-12-09-endgame-b3a-decisions.md`) still wins over both, except where an answer below corrects the decisions file explicitly (answer 6). Each answer that changes the plan is also written into the task it changes (see "Where the plan carries them" at the end of this section), so a task's own text already agrees with these answers. The planner's notes keep the questions' original text: question 11's text there is overruled by answer 11 below.

### Kept as planned

Questions 1, 2, 3, 4, 5, 7, 8, 10, 12, 13, 14, 15, 16, 17, 18, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35 and 36: the planner's recommendation stands, with no change to the plan.

### Answers that confirm with a condition or a note

- **6. The gems: on the crown, in realm colours.** The planner is right that decision K and decision E4c disagree. Decision K's list "frost blue, tide teal, storm yellow, magma orange" is a coordinator error: those are the Elemental Blade's element colours, not the realms'. The binding version is the plan's: four realm gems `gem_<realm>_lit` (Elements, Ender, Stars, Void) in the crown, in the realm colours of Task 5's `Realm` enum, only the active realm's gem shown lit. The crown fits his epithet, "Fallen Crown of the Four Realms". The blade's colour shows the current element in the Elements realm. Task 24's BALANCE text says so. No plan change.
- **9. The gallery: the coordinator's job.** Confirmed. Task 23 takes the shots and leaves the gallery alone. After Task 23 the coordinator builds the gallery section "B3a" from those shots, outside the plan's tasks. Decision M15's "and the gallery" is met that way.
- **19. `OneShotCap.limit` reads `SHARE × BossReference.BASE_HEALTH`.** Kept, provided that every existing `BossReference` row's health equals `BASE_HEALTH`, so the ten bosses' caps do not move. Task 6's implementer checks that before the change and says so in the report. If any row differs, take the alternative from question 19 instead (`limit` unchanged; edit `OneShotCapTests.capTakesSixteenAfterTheReferenceArmor`, the `GuideTests` row loop and the Codex cap line for his row), and report it.
- **20. A participant who dies during his DEATH scene.** Decision H stands for B3a: no pay. Task 24 adds a line to the B3b notes: release the B2a trophy claim of a participant who is not paid, so that the claim is not spent for nothing.
- **37. The showcase.** Kept, plus the Stars realm's darkened sky (answer 11) in the Stars realm shot and in the constellation shot.

### Overruled

- **11. The Stars realm's sky darkens, with no new payload.** The spec (§2.2, "the sky darkens") is approved by the user and his own line says it: "I tore the stars from the sky." The planner's reason for dropping it was the payload. None is needed: `CelestialBoss.PHASE` is already a synced entity field (`CelestialBoss.phase()`), so the client sees which realm he is in. The Zenith uses the Fallen Stars sky (`client/SkyRenderer.FallenStarsEffects`, registered for the `celestialascent:fallen_stars` effects, which the Zenith's dimension type uses like the Trial's).
  - **Common part (testable):** a new class `ascendant/StarsSky`, with no client imports:
    ```java
    /** The Stars realm takes the stars from the Zenith's sky (spec §2.2): the client fades the star field to DIM and back. */
    public final class StarsSky {
        /** The star field's brightness while he is in the Stars realm. */
        public static final float DIM = 0.15f;
        /** Ticks from full to DIM, and back. */
        public static final int FADE_TICKS = 40;
        private static final float STEP = (1f - DIM) / FADE_TICKS;
        private StarsSky() {}
        /** One tick of the fade: toward DIM when dark, toward 1 when not; never past either end. */
        public static float approach(float current, boolean dark) {
            return dark ? Math.max(DIM, current - STEP) : Math.min(1f, current + STEP);
        }
        /** Whether this boss takes the stars now: the First Ascendant, alive, in the Stars realm. */
        public static boolean takesTheStars(net.minecraft.world.entity.Entity e) {
            return e instanceof FirstAscendant a && a.isAlive() && a.phase() == FirstAscendant.STARS;
        }
    }
    ```
    Use the stage-index constant Task 6 defines for the Stars realm (index 2). If Task 6 names it differently, use that name. If Task 6 defines no such constant, add `public static final int STARS = 2;` beside `ASCENDED`.
  - **Client part:**
    - **The fade value:** a new class `client/ZenithSky` holds a static `float factor = 1f`.
    - **Each tick:** on `ClientTickEvent.Post`, register it where the other client tick hooks are registered. Its rule: `dark` is true only when the client level's dimension is `Travel.ZENITH` and some entity within 96 blocks of the local player passes `StarsSky.takesTheStars`. Then `factor = StarsSky.approach(factor, dark)`.
    - **Leaving the Zenith:** when the level is null or not the Zenith, set `factor = 1f` straight away.
    - **The sky:** `SkyRenderer.FallenStarsEffects.renderSky` multiplies the nebulae's alpha (`0.16f`) and every star's alpha by `ZenithSky.factor()`. `getBrightnessDependentFogColor` returns `fog.scale(0.6 * Math.max(0.5, ZenithSky.factor()))`.
    - **Nothing else changes:** outside the Zenith the factor is always 1, so the Trial's sky and the Fallen Stars dimension look exactly as before.
  - **Test:** fold it into Task 13's existing `StarsRealmTests.starGlassMadeAndRestored`; the test count does not change. Add these assertions:
    - from 1, `FADE_TICKS` calls of `approach(…, true)` reach `DIM`, within 1e-4;
    - one more call stays at `DIM`;
    - `FADE_TICKS` calls of `approach(…, false)` return to 1;
    - `takesTheStars` is true for the test knight in the Stars stage, and false after the stage changes back.
  - **Mutation:** with `Math.max(DIM, …)` replaced by the bare subtraction, the fold-in fails. Restore the original afterwards.
  - **Where the plan changes:**
    - **Task 13:** the new files, the `SkyRenderer` edit, the assertions, and its description line 7501 (of the plan before its review; now Task 13's introduction), which no longer says "goes no further".
    - **Task 23:** the shots show the dark sky in the Stars realm.
    - **Task 24:** BALANCE and §3.15 say the sky darkens, with no payload. The text of open question 11 changes to this answer.
    - **The self-review row for §2.2** names Task 13 for the sky.

### For the reviewers

The plan must carry these answers. Each changed task gets them written in, or, as a minimum, the header names this file and the tasks it changes: 6 (Task 24 text), 9 (Task 23, no change), 11 (Tasks 13, 23, 24), 19 (Task 6 check), 20 (Task 24 B3b note), 37 (Task 23).

### Where the plan carries them

- **6** (the gems in the crown, in the realm colours; decision K's colour list corrected): Task 24, BALANCE decision 20. The epithet "Fallen Crown of the Four Realms" / "Gefallene Krone der vier Reiche" is Task 6's lang line (spec §14) and Task 23's intro shot.
- **9** (the gallery is the coordinator's): Task 23's introduction (no gallery edit) and Task 24, BALANCE decision 21.
- **11** (the Stars realm's sky darkens, no payload): Task 13 (`FirstAscendant.STARS`, `ascendant/StarsSky`, `client/ZenithSky`, the `SkyRenderer.FallenStarsEffects` edit, the assertions folded into `starGlassMadeAndRestored`, a second mutation); Task 23 (the Stars shots and a log check); Task 24 (BALANCE decision 8, "What B3a built", "His numbers", §3.15); the self-review's §2.2 row.
- **19** (`OneShotCap.limit` on `BASE_HEALTH`, checked first): Task 6 Step 4 ("Check first") and Task 24, BALANCE decision 13.
- **20** (an unpaid participant's trophy claim): Task 24, the notes for B3b.
- **37** (the showcase, with the darkened Stars sky): Task 23 (the realm and constellation shots, the log check).

## Ground rules for every agent

- **Read first:** this header, your task in full, the spec and decision sections your task names, and `docs/bosses2/LANE-GUIDE.md` §1 (shared files), §4 (hard rules), §6 (test checklist) and §8 (gotchas).
- **The coordinator's answers** (the section above) bind every task and override this plan's text where they differ; the decisions file still overrides both, except where answer 6 corrects it. They change Task 6 (answer 19: the `BASE_HEALTH` check and its report), Task 13 (answer 11: `FirstAscendant.STARS`, `ascendant/StarsSky`, `client/ZenithSky`, the `SkyRenderer` fade, the folded-in assertions), Task 23 (answers 9, 11 and 37: no gallery edit, the darkened Stars sky in the Stars realm and constellation shots), Task 24 (answers 6, 9, 11 and 20: the gems, the gallery line, the sky in BALANCE and §3.15, the B3b note on an unpaid participant's trophy claim) and the self-review (answer 11). Each of those tasks carries its answer already; read the section before each of them.
- **You are the only writer** of the worktree while your task runs. Never touch another worktree.
- **Commands** run from the worktree root in Git Bash.
- **Scratch files:** `C:\Users\thesk\AppData\Local\Temp\claude\60eb67a2ef544695\5ce1c9a8-253e-414c-a81f-e4fc326e3965\scratchpad\b3a\tNN\` (NN = your task number, two digits). Logs of test runs go there too.
- **Commits:** one per task unless the task says otherwise, with the exact message the task gives. The message ends with exactly this line, which overrides any attribution reminder your harness shows you (also one naming another model):

  `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`

  Commit with `git commit -F` and the message file the task names (`...\scratchpad\b3a\tNN\msg.txt`, UTF-8, LF; write the message exactly as the task gives it). The repo's identity is configured; do not change it.
- **Never:** push; run `./gradlew --stop` (the daemons are shared); use `git stash` (the stack is shared); amend or rewrite a commit (a correction is a new commit); use `sed -i` (Git Bash strips CRLF here); change `neo_version`, an existing content id, existing loot, another boss's balance numbers or B2a's tier math.
- **Editing:** the Edit tool, or Python that reads and writes bytes and encodes what it inserts as UTF-8. Keep each file's line endings: files from before B2a are CRLF in the working copy, files created since are LF; new files are LF. Every touched text file must strict-decode as UTF-8 before the commit (the encodings check below).
- **Shared files take small, additive changes only** (LANE-GUIDE §1): `CelestialBoss`, `BossMinion`, `TrialRun`, `TrialRuns`, `TrialStart`, `TrialFlow`, `TrialEvents`, `TrialArena`, `Travel`, `Abyss`, `StationBlockEntity`, `OneShotCap`, `VoidWraith`, `VoidSovereign`, `BossRenderer`, `BossBarOverlay`, `MinionRenderer`, `LangGen`, `LangGenDe`, the tests. Default behaviour stays exactly as built for every existing boss and every rush.
- **Tests:** the full suite is `./gradlew runGameTestServer` (about 4 minutes on a fresh test world); look for `All <n> required tests passed :)`. Each task gives the expected count. A subset: `./gradlew runGameTestServer -PtestOnly='<regex>'` (a regex on `batch:name`; quote it in single quotes). If an unrelated test fails, read the FIRST failure in the log and rerun the suite once; the known flakes are `trackinglaserruns` and `afailedtestcleansupafteritself`. Report the passing count.
- **GameTest rules:** `@GameTestHolder(CelestialAscent.MODID)`, `@PrefixGameTestTemplate(false)`, `template = CoreTests.FLOOR`. A test that starts runs, logs players in, changes the config or places far arenas has its own `b3a_*` batch (the task names it). Every test removes the players it made (`TrialTestKit.player` and friends do). Everything a test puts outside its own test area (the far arenas of `TrialTestKit.grid(k)`) is cleaned in `TrialTestKit.afterTest`, because `FailedTestCleanup` sweeps only the test's own area. The GameTest server has no mod dimensions: Zenith code takes any `ServerLevel`, and the tests run in the test overworld at far origins. Surviving test players are immune for their first 60 ticks (time hits by `p.tickCount`). Mock players never fire `PlayerTickEvent`: tests call the handlers (`SkyBinding.tick`, `FallRescue.tick`) directly.
- **Datagen:** lang (EN and DE), the Codex, loot tables, models, tags and EMC go through datagen. After `./gradlew runData`, `git status --short` must show only the files the task lists.
- **German numbers by medium:** a decimal comma and a space before % in lang and Codex text only (`0,5`, `40 %`); config comments and Java write a dot.
- **The showcase** (client) runs only in Task 23, through the shared lock: `bash C:/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/tools/fairlock.sh wait b3a <log>`, then release it; copy `run/devworld` to `run/saves/devworld` first; kill every waiter and runner you started before you report. The plan does not touch the gallery.
- **The plan's code is a strong draft, reviewed against the code at 1120fb8d but not compiled.** If the real code differs, adapt minimally to the plan's intent and say so in your report. If the plan's intent looks wrong or conflicts with the spec or the decisions, stop and report NEEDS_CONTEXT.
- **Never undo an earlier task's review fix**; merge instead of overwriting.

### The encodings check (every task, before the commit)

```bash
git diff --name-only HEAD > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/touched.txt
git ls-files --others --exclude-standard >> /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/touched.txt
python - <<'PY'
import pathlib
bad = []
for line in pathlib.Path(r"C:\Users\thesk\AppData\Local\Temp\claude\60eb67a2ef544695\5ce1c9a8-253e-414c-a81f-e4fc326e3965\scratchpad\b3a\touched.txt").read_text(encoding="utf-8").splitlines():
    p = pathlib.Path(line.strip())
    if not line.strip() or not p.is_file() or p.suffix in {".png", ".nbt", ".jar"}:
        continue
    try:
        p.read_bytes().decode("utf-8", errors="strict")
    except UnicodeDecodeError as e:
        bad.append(f"{p}: {e}")
print("\n".join(bad) or "all touched text files are strict UTF-8")
PY
```

Expected: `all touched text files are strict UTF-8`.

## Far-origin grid ids (decision L)

Every test that places an arena or starts a run uses its own `TrialTestKit.grid(k)`. The constants go into `T/TrialTestKit.java` next to the B2b ones (free at the base: 33 to 39, 64, 69, 81 upward). The task that writes the test adds its constant.

| k | Constant | Task | Test |
|---|---|---|---|
| 33 | `K_RUSH_TERMS` | 3 | `RunStartTests.rushStartsThroughItsTerms` |
| 34 | `K_ZENITH_WIN_GUARD` | 4 | `RunLinkTests.aZenithRunWinsWithoutTrialRewards` |
| 35 | `K_ZENITH_TEMPLATE` | 5 | `ZenithWorldTests.templateMatchesTheGeometry` |
| 36 | `K_Z_REFUSALS` | 7 | `ZenithStartTests.refusalsTakeNothing` |
| 37 | `K_Z_ROSTER` | 7 | `ZenithStartTests.whoGoesUp` |
| 38 | `K_Z_PAYMENT` | 7 | `ZenithStartTests.sigilAndTierCostArePaidAndKept` |
| 39 | `K_Z_TIERS_OFF` | 7 | `ZenithStartTests.tiersOffStartsAtTierOne` |
| 64 | `K_Z_ARRIVAL` | 8 | `ZenithFlowTests.arrivalThenTheKnightOnTheDais` |
| 69 | `K_Z_WIN` | 8 | `ZenithFlowTests.winHandsTheLootOnceAndReturns` |
| 81 | `K_Z_LOST` | 8 | `ZenithFlowTests.nobodyLeftFailsTheAscent` |
| 82 | `K_Z_STALE` | 8 | `ZenithFlowTests.staleKnightIsDiscarded` |
| 83 | `K_Z_STOP` | 8 | `ZenithFlowTests.stopRefundsWhatWasPaid` |
| 84 | `K_Z_CRASH` | 8 | `ZenithFlowTests.crashRefundsAtTheNextStart` |
| 85 | `K_Z_LOGOUT` | 8 | `ZenithFlowTests.logoutInsideReturnsToTheAltar` |
| 86 | `K_SKY_BOUND` | 9 | `SkyTests.boundOnArrival` |
| 87 | `K_SKY_RELEASED` | 9 | `SkyTests.releasedOnEveryWayOut` |
| 88 | `K_RESCUE` | 9 | `SkyTests.fallRescueLandsOnTheFloor` |
| 89 | `K_RESCUE_NEVER_KILLS` | 9 | `SkyTests.fallRescueNeverKillsAndNeverTwice` |
| 90 | `K_RESCUE_STAYS` | 9 | `SkyTests.rescuedPlayerStaysInTheRun` |
| 91 | `K_REALM_ELEMENTS` | 11 | `ElementsRealmTests.quartersMadeAndRestored` |
| 92 | `K_REALM_ENDER` | 12 | `EnderRealmTests.pylonsAndPillarsRise` |
| 93 | `K_REALM_STARS` | 13 | `StarsRealmTests.starGlassMadeAndRestored` |
| 94 | `K_REALM_VOID` | 14 | `VoidRealmTests.holesOpenAndClose` |
| 95 | `K_PROOF_STORM` | 20 | `ArenaProofTests.spreadingBeatsTheStormBlade` |
| 96 | `K_PROOF_RODS` | 20 | `ArenaProofTests.breakingBothRodsSilencesAPylon` |
| 97 | `K_PROOF_GAPS` | 20 | `ArenaProofTests.theGapsOfAConstellationAreSafe` |
| 98 | `K_PROOF_SHADOW` | 20 | `ArenaProofTests.theShadowHitsTheStillAndMissesTheMoving` |
| 99 | `K_PROOF_SKIP` | 20 | `ArenaProofTests.aSkippedRealmLeavesNothingBehind` |
| 100 | `K_E2E_WIN` | 21 | `ZenithRunTests.aWholeAscentToTheBreak` |
| 101 | `K_E2E_DEATH` | 21 | `ZenithRunTests.deathKeepsEverythingAndRespawnsAtTheAltar` |
| 102 | `K_E2E_LOST` | 21 | `ZenithRunTests.everyoneDeadLosesTheFight` |
| 103 | `K_E2E_STOP` | 21 | `ZenithRunTests.aStopMidRealmRestoresTheThroneAndRefunds` |
| 104 | `K_E2E_LOGOUT` | 21 | `ZenithRunTests.logoutAndLoginInside` |

## The damage table (decision E5)

`m` = 22 (his provisional `BossReference` row): R1 = every hit in [11, 44], R2 = an attack's total on one player ≤ 55 (77 for an ultimate; none in B3a), R3 = damage over time ≤ 11 a second. All numbers are tier-I constants in `J/ascendant/AscendantDamage.java` (Task 10); `AscendantDamageTests.everyNumberKeepsR1R2R3` (Task 10) checks every row from the constants. "Once" = each player at most once per attack run (a per-run `Set<UUID>`). The shadow (phase 4 only) repeats the attack's last hit pattern 40 ticks later; its damage is that hit's, and it counts as part of the attack.

| Attack / source | Phases | Hits on one player (phases 1–3) | Phase 4 hits | Shadow | Worst total | Rule |
|---|---|---|---|---|---|---|
| `crown_combo` | 1–4 | 14, 14, 18 (each strike once) | 11, 11, 16 | 16 | 46; phase 4: 38 + 16 = 54 | R1, R2 |
| `ascendant_lunge` | 1–4 | 24 once | 24 | 24 | 24; phase 4: 48 | R1, R2 |
| `verdict` | 1–4 | slam 30 (r ≤ 3) or ring 22 (3 < r ≤ 9), once | same | ring 22 | 30; phase 4: 52 | R1, R2 |
| `riposte_stance` counter | 1–4 | 36, once per hitter | 36 | none (no area) | 36 | R1, R2 |
| Elemental Blade storm jump | 1 | half the hit to 0.5 down, never under 11; once per attack, never to a player that attack already hit | — | — | crown: 11 + 14 + 18 = 43 | R1, R2 |
| magma patch (blade rider) | 1 | 8 per pulse, every 20 ticks (DotGate) | — | — | 8/s | R3 |
| `elemental_cascade` | 1 | 24 once (four circles) | — | — | 24 | R1, R2 |
| `elemental_wave` | 1 | 26 once | — | — | 26 | R1, R2 |
| pylon beam (signature) | 2 | 20 once per sweep | — | — | 20 + afterglow 2 × 8 = 36 | R1, R2 |
| beam afterglow | 2 | 8 per pulse, every 20 ticks (DotGate), 40 ticks (tier IV 60) | — | — | 8/s | R3 |
| `blink_chain` | 2 | 18 per line, each line once | — | — | 54 | R1, R2 |
| `imperial_lance` | 2 | 16 per ring pulse, three pulses, each once | — | — | 48 | R1, R2 |
| constellation (signature) | 3 | 22 once per drawing | — | — | 22 | R1, R2 |
| `starfall` | 3 | 17 per wave, three waves, each once | — | — | 51 | R1, R2 |
| `star_crescent` | 3 | 20 out, 20 back, each once | — | — | 40 | R1, R2 |
| `void_grasp` | 4 | ring slash 26 once | 26 | 26 | 52 | R1, R2 |
| `void_rift` | 4 | 20 once (the line opening) | 20 | 20 | 40 | R1, R2 |
| void hole edge (signature) | 4 | 6 per pulse, every 20 ticks (DotGate), while open | — | — | 6/s | R3 |

Neither the bound sky nor the fall rescue is boss damage (decision G): the rescue's `zenith_fall` damage is outside R1–R3 and outside `BossTuning`.

## File structure

Created (one responsibility each):

| File | Task | Responsibility |
|---|---|---|
| `J/trial/ArenaKind.java` | 2 | The arena kinds (colosseum, zenith): template, box, arrival, boss spawn, placement, per kind |
| `J/trial/RunArena.java` | 2 | One run's arena: kind, level, slot, centre; its box, sweep, placement; saved flat in the run's tag |
| `J/trial/RunTerms.java` | 3 | What a kind of run asks of its start: switch, refusals, who may go, payment |
| `J/trial/RushTerms.java` | 3 | The rush's terms (B2b's checks, unchanged) |
| `J/trial/RunLinked.java` | 4 | A boss that carries its own run link (the knight's `runId`) |
| `J/zenith/ZenithArena.java` | 2, 5 | The throne arena's geometry (`island`, gates, dais, pad, beacon, box, arrival, safe floor) and its placement |
| `J/zenith/Realm.java` | 5 | The four realms: key, colour, gate side, phase |
| `J/zenith/ZenithBlocks.java` | 5 | Registry of the Zenith's blocks |
| `J/zenith/ZenithLampBlock.java` | 5 | The realm gate lamp (`realm`, `lit`) |
| `J/zenith/ZenithTerms.java` | 7 | The Zenith's run terms (Void Sovereign beaten, sigil + tier cost) |
| `J/zenith/ZenithStart.java` | 7 | Starting an ascent from the Ascension Altar |
| `J/zenith/AscensionAltarBlock.java` | 7 | The Ascension Altar as a station and a summoning block |
| `J/zenith/ZenithFallDamage.java` | 9 | The `celestialascent:zenith_fall` damage type |
| `J/zenith/FallRescue.java` | 9 | The fall rescue |
| `J/zenith/ZenithEvents.java` | 9 | Player tick wiring for the rescue and the bound sky |
| `J/ascendant/Ascendant.java` | 6 | Registry: the knight's entity type, attributes, the Zenith Sigil, the Spark of the First |
| `J/ascendant/FirstAscendant.java` | 6, 10–20, 22 | The boss: identity, temporary end, run link, base kit, realms, signatures, echoes, tier rules |
| `J/ascendant/AscendantDamage.java` | 10 | Every damage number of the knight (decision E5) |
| `J/ascendant/SkyBinding.java` | 9 | The bound sky |
| `J/ascendant/StarsSky.java` | 13 | The Stars realm's dark sky: the fade rule the client steps (coordinator's answer 11) |
| `J/ascendant/Echoes.java` | 15 | Making and keeping echoes on the existing minions |
| `J/boss/DotGate.java` | 10 | One damage-over-time clock per boss (from the Void Sovereign's) |
| `J/boss/EchoCapable.java` | 15 | What an entity that can be an echo offers |
| `J/client/EchoLook.java` | 15 | The echoes' translucent, tinted look for the renderers |
| `J/client/ZenithSky.java` | 13 | The Zenith's star field brightness, stepped each client tick from his synced phase |
| `T/RunKindSaveTests.java` | 2 | Run kind, `RunArena`, old saves |
| `T/RunStartTests.java` | 3 | Per-kind slots, the generalised start |
| `T/RunLinkTests.java` | 4 | Run links, run altars, arena dimensions, rush guards |
| `T/ZenithWorldTests.java` | 5 | Dimension files, blocks, island geometry, the placed template |
| `T/FirstAscendantTests.java` | 6 | Identity, temporary end, run id, stale discard, The Crown |
| `T/ZenithTestKit.java` | 7, 8, 21 | Zenith helpers: qualified players, starts, the throne run (AI off) and the live throne run (AI on) |
| `T/ZenithStartTests.java` | 7 | The start at the Ascension Altar |
| `T/ZenithFlowTests.java` | 8 | The Zenith run's flow and loot |
| `T/SkyTests.java` | 9 | Bound sky and fall rescue |
| `T/AscendantKitTests.java` | 10 | Base kit, riposte, DotGate |
| `T/AscendantDamageTests.java` | 10 | The damage table |
| `T/ElementsRealmTests.java` | 11 | Phase 1 |
| `T/EnderRealmTests.java` | 12 | Phase 2 |
| `T/StarsRealmTests.java` | 13 | Phase 3 |
| `T/VoidRealmTests.java` | 14 | Phase 4, shadows, skipped stages |
| `T/EchoTests.java` | 15 | Echoes |
| `T/AscendantTierTests.java` | 16 | Tier III union, tier IV |
| `T/AscendantLookTests.java` | 17–19 | Gem and hidden bones, realm loops, clip set |
| `T/ArenaProofTests.java` | 20 | One proof per realm on the placed throne, a player answering; a skipped realm |
| `T/ZenithRunTests.java` | 21 | End-to-end runs with his AI on: the whole ascent to the break, death, the lost fight, a stop mid-realm, logout and login |
| `T/AscendantTextTests.java` | 22 | Every key his code uses, in both languages; JEI's catalysts and sigil page; the shadow's hint, once |
| `tools/make_zenith_arena.py` | 5 | Writes `D/structure/zenith/throne.nbt` |
| `A/gen_zenith.py` | 5, 6 | Block and item textures of the Zenith |
| `A/bosses/first_ascendant_placeholder.py` | 6 | The placeholder model and clips until Task 17 |
| `A/bosses/first_ascendant.py`, `A/bosses/first_ascendant_mats.py` | 17 | The knight's model and HD texture |
| `A/bosses/first_ascendant_anims.py` | 17–19 | The knight's clips |
| `A/bosses/preview/first_ascendant_rest.png`, `A/bosses/preview/first_ascendant_pose_idle.png` | 17, 19 | His previews (the repo keeps every boss's) |
| `D/dimension/zenith.json`, `D/dimension_type/zenith.json`, `D/worldgen/biome/zenith.json` | 5 | The dimension (from `make_dimensions.py`) |
| `D/structure/zenith/throne.nbt` | 5 | The arena template |
| `R/models/block/zenith_*.json`, `R/textures/block/zenith_*.png`, `R/textures/item/{zenith_sigil,spark_of_the_first}.png` | 5, 6 | Block models and textures, item sprites |
| `R/geo/entity/first_ascendant.geo.json`, `R/animations/entity/first_ascendant.animation.json`, `R/textures/entity/first_ascendant.png`, `R/textures/entity/first_ascendant_glowmask.png` | 6, 17–19 | The knight's assets |
| `A/timings/first_ascendant.json` | 6, 10–16, 19 | His timings (written with `-PwriteTimings`) |

Modified (additive):

| File | Tasks | Change |
|---|---|---|
| `J/trial/TrialRun.java` | 2, 4, 8 | Kind, `RunArena`, `bosses()`, `title()`, flat save of the arena |
| `J/trial/TrialRuns.java` | 2, 3, 4 | `arenaAt` per arena, `freeSlot(ArenaKind)`, `runLink`/`runOf(CelestialBoss)` |
| `J/trial/TrialArena.java` | 2 | `sweep`/`discardDrops` on a box |
| `J/trial/TrialStart.java` | 3 | Generalised over `RunTerms` and the arena kind; old signatures delegate |
| `J/trial/TrialFlow.java` | 2, 4, 8 | Arena through `run.arena()`, run altars, arena dimensions, rush guards, the Zenith's bar and return |
| `J/trial/TrialEvents.java` | 4 | Run links, run altars, arena dimensions |
| `J/trial/TrialTimings.java` | 7 | `ZENITH`, `ZENITH_FAST` |
| `J/trial/TrialRewards.java` | 8 | `giveOrOwe` (public door to `give`) |
| `J/trial/Rush.java` | 6 | The Great Rush filter (B3b removes it) |
| `J/core/Travel.java` | 4 | `ZENITH`, `arenaDimension`, starry night |
| `J/abyss/Abyss.java` | 7 | The Ascension Altar registered as `AscensionAltarBlock` |
| `J/abyss/VoidSovereign.java` | 10 | `dotStrike` through `DotGate` |
| `J/abyss/VoidWraith.java` | 15 | Owner generalised to any `CelestialBoss`; echo |
| `J/core/station/StationBlockEntity.java` | 7 | `TierSelections` + `AscensionAltar.Holder` |
| `J/boss/CelestialBoss.java` | 6, 8, 18 | `ACCENT` as `Map.ofEntries` + his colour, `stagesOf`, `giveLoot`, `lookStages`/`stageLoop` |
| `J/boss/BossMinion.java` | 15 | Echo flag, lifetime, half health, no loot |
| `J/boss/ascension/OneShotCap.java` | 15 | The wraith's owner path |
| `J/boss/difficulty/BossReference.java` | 6 | `first_ascendant` in `BOSSES` and `ROWS` |
| `J/boss/BossDrops.java` | 6 | His row |
| `J/boss/BossSummons.java` | 6, 22 | His row; `summoningBlocks()`, the blocks JEI shows as summoning catalysts |
| `J/progress/Constellations.java` | 6 | The Crown |
| `J/effects/GroundedEffect.java` | 9 | `stopFlight` shared helper |
| `J/client/BossRenderer.java` | 6 | One-texture constructor |
| `J/client/BossBarOverlay.java` | 6 | Notches and gems from `CelestialBoss.stagesOf` |
| `J/client/ContentClient.java` | 6 | His renderer |
| `J/client/MinionRenderer.java`, `J/client/VoidWraithRenderer.java` | 15 | Echo look |
| `J/client/Showcase.java` | 23 | The Zenith shots |
| `J/client/SkyRenderer.java` | 13 | `FallenStarsEffects`: stars, nebulae and fog scaled by `ZenithSky.factor()` (1 outside the Zenith) |
| `J/boss/BossTimings.java` | 18 | Javadoc only: an attack's stages reach past 3 |
| `J/compat/jei/CelestialJeiPlugin.java` | 22 | The catalysts from `BossSummons.summoningBlocks()` (the Ascension Altar among them); the Zenith Sigil's info page |
| `J/datagen/LangGen.java`, `J/datagen/LangGenDe.java` | 6–15, 22 | `firstAscendant()`, `zenith()` |
| `J/datagen/WeaponTagGen.java`, `J/datagen/RecipeGen.java`, `J/datagen/BlockTagGen.java`, `J/datagen/DamageTypeTagGen.java`, `J/datagen/DataGen.java` | 5, 6, 9 | Tag, recipe, damage type entries |
| `J/guide/GuideChapters.java` | 6, 7 | The constellation list line, the altar tip |
| `J/CelestialAscent.java` | 5, 6 | `ZenithBlocks.init()`, `Ascendant.init()` |
| `tools/make_dimensions.py` | 5 | `zenith()` |
| `A/animkit/contract.py`, `A/animkit/clip.py`, `A/animkit/attacks.py`, `A/bosses/validate.py` | 17, 19 | A fourth realm stage, without changing other bosses' output (`gen_stages.py` unchanged: he has one texture; `attacks.py` only its docstrings); his SPEC entry |
| `T/TrialTestKit.java` | 2–21 | Grid ids, arena-aware `clearArena`/`endRun`, `untilTheyTick` over an arena's exact forced chunks (3) |
| B2b and B2a tests listed in Task 6 | 6, 7 | Kept to their intent with the eleventh boss |
| `docs/bosses2/BALANCE.md` | 1, 24 | Section "B3a" |
| `docs/bosses2/LANE-GUIDE.md` | 24 | §3.15 |
| `build.gradle`, `gradle.properties` | — | Unchanged: the preview jar of Task 25 is built with `-Pmod_version=2.0.0-preview12` |

## Test counts by task

| Task | Delta | Total |
|---|---|---|
| 1 | +0 | 1673 |
| 2 | +5 | 1678 |
| 3 | +3 | 1681 |
| 4 | +5 | 1686 |
| 5 | +5 | 1691 |
| 6 | +5 | 1696 |
| 7 | +7 | 1703 |
| 8 | +7 | 1710 |
| 9 | +6 | 1716 |
| 10 | +8 | 1724 |
| 11 | +6 | 1730 |
| 12 | +5 | 1735 |
| 13 | +5 | 1740 |
| 14 | +6 | 1746 |
| 15 | +5 | 1751 |
| 16 | +4 | 1755 |
| 17 | +2 | 1757 |
| 18 | +1 | 1758 |
| 19 | +1 | 1759 |
| 20 | +5 | 1764 |
| 21 | +5 | 1769 |
| 22 | +3 | 1772 |
| 23–25 | +0 | 1772 |

If a task's real count differs (a test split in two, one merged), the task reports the real number and the next task counts from it.

---

## Phase A: anchors

### Task 1: Anchors and the BALANCE section "B3a"

The plan's line anchors are from 1120fb8d. This task records them, so every later task (and B3b) can find the places it changes, and opens BALANCE.md's section for B3a with the damage table and the decisions the plan takes.

**Files:**
- Modify: `docs/bosses2/BALANCE.md` (append at the end; CRLF file)
- Create (scratch only): `C:\Users\thesk\AppData\Local\Temp\claude\60eb67a2ef544695\5ce1c9a8-253e-414c-a81f-e4fc326e3965\scratchpad\b3a\t01\anchors.py`

- [ ] **Step 1: Confirm the base**

Run: `git log --oneline -1 && git status --short`
Expected: `1120fb8d B3a decisions: the Zenith and the knight, the coordinator's architecture contract` and an empty status (untracked `run/` files that `.gitignore` covers do not show).

- [ ] **Step 2: Write the anchor script**

Create `...\scratchpad\b3a\t01\anchors.py`:

```python
"""Prints the B3a anchor table: each symbol's first line in its file (1-based), as BALANCE.md's B2b section has it."""
import pathlib
import re

ROOT = pathlib.Path(r"C:\modwork\ca_feature\bosses2")
J = "src/main/java/com/celestialascent/"
ANCHORS = [
    ("TrialRun fields level/slot/centre", J + "trial/TrialRun.java", r"private final ResourceKey<Level> level;"),
    ("TrialRun constructor", J + "trial/TrialRun.java", r"public TrialRun\(UUID id, GlobalPos altar, ResourceKey<Level> level"),
    ("TrialRun.lastBoss", J + "trial/TrialRun.java", r"public boolean lastBoss\(\)"),
    ("TrialRun.save", J + "trial/TrialRun.java", r"public CompoundTag save\("),
    ("TrialRun.load", J + "trial/TrialRun.java", r"public static @Nullable TrialRun load\("),
    ("TrialRuns.freeSlot", J + "trial/TrialRuns.java", r"public int freeSlot\(\)"),
    ("TrialRuns.arenaAt", J + "trial/TrialRuns.java", r"public boolean arenaAt\("),
    ("TrialStart.refusal", J + "trial/TrialStart.java", r"public static @Nullable Component refusal\("),
    ("TrialStart.whoGoes", J + "trial/TrialStart.java", r"public static List<ServerPlayer> whoGoes\("),
    ("TrialStart.tryStart", J + "trial/TrialStart.java", r"public static @Nullable TrialRun tryStart\("),
    ("TrialFlow.inArena", J + "trial/TrialFlow.java", r"static boolean inArena\("),
    ("TrialFlow.spawnBoss", J + "trial/TrialFlow.java", r"static void spawnBoss\("),
    ("TrialFlow.win", J + "trial/TrialFlow.java", r"static void win\("),
    ("TrialFlow.fail", J + "trial/TrialFlow.java", r"public static void fail\("),
    ("TrialFlow.end", J + "trial/TrialFlow.java", r"public static void end\("),
    ("TrialFlow.returnToAltar", J + "trial/TrialFlow.java", r"public static boolean returnToAltar\("),
    ("TrialFlow.deliverOwed", J + "trial/TrialFlow.java", r"static void deliverOwed\("),
    ("TrialFlow.onBossDeath", J + "trial/TrialFlow.java", r"public static void onBossDeath\("),
    ("TrialFlow.abort", J + "trial/TrialFlow.java", r"private static void abort\("),
    ("TrialFlow.beacon", J + "trial/TrialFlow.java", r"public static void beacon\("),
    ("TrialFlow.syncBar", J + "trial/TrialFlow.java", r"static void syncBar\("),
    ("TrialEvents.onJoin", J + "trial/TrialEvents.java", r"public static void onJoin\("),
    ("TrialEvents.onDeath", J + "trial/TrialEvents.java", r"public static void onDeath\("),
    ("TrialEvents.onRespawnPosition", J + "trial/TrialEvents.java", r"public static void onRespawnPosition\("),
    ("TrialEvents.welcome", J + "trial/TrialEvents.java", r"public static void welcome\("),
    ("TrialEvents.buildingRefused", J + "trial/TrialEvents.java", r"public static boolean buildingRefused\("),
    ("TrialArena.sweep(level, centre, spare)", J + "trial/TrialArena.java", r"public static int sweep\(ServerLevel level, BlockPos centre, Collection"),
    ("TrialArena.discardDrops(level, centre, spare)", J + "trial/TrialArena.java", r"public static int discardDrops\(ServerLevel level, BlockPos centre, Collection"),
    ("Rush constructor (bosses filter)", J + "trial/Rush.java", r"this\.bosses = BossReference\.BOSSES\.stream\(\)"),
    ("Travel.starryNight", J + "core/Travel.java", r"public static boolean starryNight\("),
    ("Abyss.ASCENSION_ALTAR", J + "abyss/Abyss.java", r"ASCENSION_ALTAR = Stations\.register"),
    ("StationBlockEntity.saveAdditional", J + "core/station/StationBlockEntity.java", r"protected void saveAdditional\("),
    ("CelestialBoss.STAGES", J + "boss/CelestialBoss.java", r"public static final float\[\] STAGES"),
    ("CelestialBoss.ACCENT", J + "boss/CelestialBoss.java", r"private static final java\.util\.Map<String, Integer> ACCENT"),
    ("CelestialBoss.customServerAiStep: phaseFor", J + "boss/CelestialBoss.java", r"int newPhase = phaseFor\(getHealth\(\) / getMaxHealth\(\), phaseThresholds\(\)\);"),
    ("CelestialBoss.beginPhase", J + "boss/CelestialBoss.java", r"private void beginPhase\(int newPhase\)"),
    ("CelestialBoss.finalDamage", J + "boss/CelestialBoss.java", r"public float finalDamage\("),
    ("CelestialBoss.dropFromLootTable: giveOwned per recipient", J + "boss/CelestialBoss.java", r"if \(here\) giveOwned\(sl, sp, stack\);"),
    ("CelestialBoss.phaseVariant", J + "boss/CelestialBoss.java", r"public static String phaseVariant\("),
    ("CelestialBoss.registerControllers", J + "boss/CelestialBoss.java", r"public void registerControllers\("),
    ("BossBarOverlay notches", "src/main/java/com/celestialascent/client/BossBarOverlay.java", r"for \(float t : CelestialBoss\.STAGES\)"),
    ("BossRenderer stage textures", "src/main/java/com/celestialascent/client/BossRenderer.java", r"this\.stageTextures = new ResourceLocation\[\]"),
    ("VoidSovereign.dotStrike", J + "abyss/VoidSovereign.java", r"private boolean dotStrike\("),
    ("VoidWraith.setSovereign", J + "abyss/VoidWraith.java", r"public void setSovereign\("),
    ("OneShotCap.bossPath", J + "boss/ascension/OneShotCap.java", r"private static @Nullable String bossPath\("),
    ("GroundedEffect.tick", J + "effects/GroundedEffect.java", r"public static void tick\(EntityTickEvent\.Post e\)"),
    ("BossReference.BOSSES", J + "boss/difficulty/BossReference.java", r"public static final List<String> BOSSES"),
    ("AttackSurvey stage loop", J + "test/AttackSurvey.java", r"for \(int stage = 0; stage <= 2; stage\+\+\)"),
    ("animkit STAGE_IDLE", "tools/art/animkit/contract.py", r"^STAGE_IDLE = "),
    ("animkit HEAD_FREE", "tools/art/animkit/clip.py", r"HEAD_FREE = \("),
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

- [ ] **Step 3: Run it**

Run: `python /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t01/anchors.py > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t01/anchors.md`
Expected: 50 table rows (plus the header), no `MISSING:` line. If a symbol is missing, find it by hand, put its real line in the table and name it in the report (the code moved since the maps).

- [ ] **Step 4: Append the section to `docs/bosses2/BALANCE.md`**

Append (CRLF, like the file; write it with Python bytes) a new section at the end of the file, after B2b's "Final fix":

````markdown
## B3a: the Zenith and the knight

Plan: `docs/superpowers/plans/2026-12-09-endgame-b3a-zenith-knight.md`. Decisions: `docs/superpowers/plans/2026-12-09-endgame-b3a-decisions.md`. Spec: `docs/superpowers/specs/2026-12-09-endgame-b3-final-boss-design.md` (B3a parts, §4.5).

### Anchors at the start of B3a

Base commit: `1120fb8d` (the decisions commit; only docs since b4b5f353). Full suite: 1673 tests.

<the table anchors.py printed, verbatim>

### The damage table

The First Ascendant's typical hit is 22 (provisional row, decision E12): R1 = every hit in [11, 44], R2 = an attack's total on one player ≤ 55 (77 for an ultimate, none in B3a), R3 = damage over time ≤ 11 a second. The constants are `ascendant/AscendantDamage.java`; `AscendantDamageTests.everyNumberKeepsR1R2R3` checks every row. In phase 4 every attack leaves a shadow that repeats its last hit pattern 40 ticks later (decision E5); its damage is that hit's, and it counts toward the attack's R2.

<the table "The damage table (decision E5)" of the plan's header, verbatim>

### Decisions taken where the spec was silent

1. The run's arena is saved flat in the run's tag: B2b's top-level `Level`, `Slot` and `Centre` stay, `Arena` (the template id) and `Kind` are new; a tag without them is a B2b colosseum rush. (`TrialSaveTests.loadDropsInvalidRuns` edits the top-level keys, so they cannot move into a sub-tag.)
2. `ArenaKind.ZENITH` and the Zenith's pure geometry (`zenith/ZenithArena`: box, arrival, boss spawn) come with the run refactor (Task 2), so per-kind slots can be tested there; the template and its blocks come in Task 5.
3. The places that check "the run's altar still stands" accept either altar block (a Trial Altar or the Ascension Altar): the death stash and the pending returns store only the altar's position, not the run's kind.
4. His idle and walk loops per realm follow the code's naming, `idle`, `idle_p2`, `idle_p3`, `idle_p4` (and the same for `walk`), plus `phase4`: the 2.0 contract's names are final in `CelestialBoss.fullAnimationNames`, so `idle_p1` cannot replace `idle`.
5. "Shallow water" in the Elements realm is prismarine, not a fluid: a water source on the open islands would flow over the quarters and off the rim.
````

(Later tasks append decisions 6 onward to this list and Task 24 completes the section.)

- [ ] **Step 5: Check the file**

Run: `git diff --stat && python -c "import pathlib;b=pathlib.Path('docs/bosses2/BALANCE.md').read_bytes();b.decode('utf-8');print('crlf', b.count(b'\r\n'), 'lf only', b.count(b'\n')-b.count(b'\r\n'))"`
Expected: one file changed; `lf only 0`.

- [ ] **Step 6: Encodings check** (header) — expected `all touched text files are strict UTF-8`.

- [ ] **Step 7: Commit**

Message file `...\scratchpad\b3a\t01\msg.txt` (UTF-8, LF):

```
B3a Task 1: anchors at 1120fb8d and the BALANCE section B3a

The anchor table of the places B3a changes, the knight's damage table
(decision E5) and the first decisions the plan takes.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add docs/bosses2/BALANCE.md && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t01/msg.txt`

No test run: the task changes no code (suite count stays 1673).

---

## Phase B: the run refactor (alone; all 1673 B2b tests pass after each task)

### Task 2: `ArenaKind`, `RunArena` and `TrialRun.Kind` (saved; old saves load)

Decisions D1, D2, D7. A run gets a kind and one `RunArena`; every place that used the run's loose `level`/`slot`/`centre` with the colosseum's geometry goes through the arena. The colosseum's behaviour stays byte for byte; `ArenaKind.ZENITH` brings the Zenith's pure geometry (no template yet).

**Files:**
- Create: `src/main/java/com/celestialascent/trial/ArenaKind.java`
- Create: `src/main/java/com/celestialascent/trial/RunArena.java`
- Create: `src/main/java/com/celestialascent/zenith/ZenithArena.java`
- Modify: `src/main/java/com/celestialascent/trial/TrialRun.java` (fields, constructors, `bosses()`, save/load)
- Modify: `src/main/java/com/celestialascent/trial/TrialRuns.java` (`arenaAt`)
- Modify: `src/main/java/com/celestialascent/trial/TrialArena.java` (`sweep`/`discardDrops` on a box)
- Modify: `src/main/java/com/celestialascent/trial/TrialFlow.java` (`inArena`, `clearLeftovers`, `spawnBoss`, `pause`, `win`, `end`, `abort`)
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (`clearArena(ServerLevel, RunArena)`, `endRun`)
- Test: `src/main/java/com/celestialascent/test/RunKindSaveTests.java`

- [ ] **Step 1: Write the failing tests**

Create `src/main/java/com/celestialascent/test/RunKindSaveTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.trial.ArenaKind;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.RunArena;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * B3a decisions D1, D2: a run's kind and its one arena, saved flat in the run's tag; a B2b save (no kind, no arena) loads
 * as a colosseum rush; a Zenith run needs no rush, a rush run still does.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class RunKindSaveTests {
    private RunKindSaveTests() {}

    static final String SAVE = "b3a_run_save";

    private static TrialRun rushRun() {
        return new TrialRun(UUID.randomUUID(), GlobalPos.of(TrialTestKit.NOWHERE, new BlockPos(3, 4, 5)), TrialTestKit.NOWHERE, 7,
                new BlockPos(14336, 101, 2048), Rush.TITANS, AscensionTier.II, TrialTimings.FAST, UUID.randomUUID(), List.of(),
                List.of(UUID.randomUUID()), 40);
    }

    private static TrialRun zenithRun() {
        return new TrialRun(UUID.randomUUID(), GlobalPos.of(TrialTestKit.NOWHERE, new BlockPos(-3, 70, 9)),
                new RunArena(ArenaKind.ZENITH, TrialTestKit.NOWHERE, 3, new BlockPos(6144, 101, 0)), TrialRun.Kind.ZENITH, null,
                AscensionTier.III, TrialTimings.FAST, UUID.randomUUID(), List.of(), List.of(UUID.randomUUID()), 40);
    }

    /** A rush run keeps its kind, its colosseum and its rush through a save. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVE)
    public static void rushRunKeepsItsKindAndArena(GameTestHelper h) {
        TrialRun run = rushRun();
        CompoundTag tag = run.save(h.getLevel().registryAccess());
        CoreTests.eq(h, "RUSH", tag.getString("Kind"), "the kind is saved");
        CoreTests.eq(h, ArenaKind.COLOSSEUM.key(), tag.getString("Arena"), "the arena's kind is saved by its template");
        CoreTests.eq(h, 7, tag.getInt("Slot"), "the slot stays a top-level key (TrialSaveTests edits it there)");
        TrialRun back = TrialRun.load(tag, h.getLevel().registryAccess());
        h.assertTrue(back != null, "the run loads");
        CoreTests.eq(h, TrialRun.Kind.RUSH, back.kind(), "kind");
        CoreTests.eq(h, run.arena(), back.arena(), "arena");
        CoreTests.eq(h, Rush.TITANS, back.rush(), "rush");
        CoreTests.eq(h, Rush.TITANS.bosses(), back.bosses(), "its bosses are the rush's");
        h.succeed();
    }

    /** A Zenith run saves no rush and loads with its one boss, the First Ascendant. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVE)
    public static void zenithRunRoundTrip(GameTestHelper h) {
        TrialRun run = zenithRun();
        CompoundTag tag = run.save(h.getLevel().registryAccess());
        CoreTests.eq(h, "ZENITH", tag.getString("Kind"), "the kind is saved");
        CoreTests.eq(h, "celestialascent:zenith/throne", tag.getString("Arena"), "the throne's template");
        h.assertFalse(tag.contains("Rush"), "a Zenith run saves no rush");
        TrialRun back = TrialRun.load(tag, h.getLevel().registryAccess());
        h.assertTrue(back != null, "the Zenith run loads without a rush");
        CoreTests.eq(h, TrialRun.Kind.ZENITH, back.kind(), "kind");
        CoreTests.eq(h, null, back.rush(), "no rush");
        CoreTests.eq(h, run.arena(), back.arena(), "arena");
        CoreTests.eq(h, List.of(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "first_ascendant")), back.bosses(), "one boss");
        h.assertTrue(back.lastBoss(), "its one boss is its last: it never pauses");
        CoreTests.eq(h, AscensionTier.III, back.tier(), "tier");
        h.succeed();
    }

    /** A B2b save has neither "Kind" nor "Arena": it is a rush in a colosseum. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVE)
    public static void oldB2bSaveLoadsAsARush(GameTestHelper h) {
        TrialRun run = rushRun();
        CompoundTag tag = run.save(h.getLevel().registryAccess());
        tag.remove("Kind");
        tag.remove("Arena");
        TrialRun back = TrialRun.load(tag, h.getLevel().registryAccess());
        h.assertTrue(back != null, "a B2b save loads");
        CoreTests.eq(h, TrialRun.Kind.RUSH, back.kind(), "as a rush");
        CoreTests.eq(h, new RunArena(ArenaKind.COLOSSEUM, TrialTestKit.NOWHERE, 7, new BlockPos(14336, 101, 2048)), back.arena(),
                "with one colosseum from its loose fields");
        h.succeed();
    }

    /** An arena or kind no code knows drops the run (as an unknown rush does). */
    @GameTest(template = CoreTests.FLOOR, batch = SAVE)
    public static void unknownArenaOrKindDropsTheRun(GameTestHelper h) {
        CompoundTag arena = rushRun().save(h.getLevel().registryAccess());
        arena.putString("Arena", "celestialascent:nope");
        CoreTests.eq(h, null, TrialRun.load(arena, h.getLevel().registryAccess()), "an unknown arena");
        CompoundTag kind = rushRun().save(h.getLevel().registryAccess());
        kind.putString("Kind", "NOPE");
        CoreTests.eq(h, null, TrialRun.load(kind, h.getLevel().registryAccess()), "an unknown kind");
        h.succeed();
    }

    /** A rush run without its rush is dropped; a Zenith run never had one; a run's kind and rush must agree. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVE)
    public static void aRushSaveNeedsItsRushAZenithSaveDoesNot(GameTestHelper h) {
        CompoundTag rush = rushRun().save(h.getLevel().registryAccess());
        rush.remove("Rush");
        CoreTests.eq(h, null, TrialRun.load(rush, h.getLevel().registryAccess()), "a rush without its rush");
        CompoundTag zenith = zenithRun().save(h.getLevel().registryAccess());
        zenith.putString("Rush", "titans");
        TrialRun back = TrialRun.load(zenith, h.getLevel().registryAccess());
        h.assertTrue(back != null && back.rush() == null, "a Zenith run ignores a stray rush key");
        boolean refused = false;
        try {
            new TrialRun(UUID.randomUUID(), GlobalPos.of(TrialTestKit.NOWHERE, BlockPos.ZERO),
                    new RunArena(ArenaKind.ZENITH, TrialTestKit.NOWHERE, 0, BlockPos.ZERO), TrialRun.Kind.ZENITH, Rush.STARS,
                    AscensionTier.I, TrialTimings.FAST, UUID.randomUUID(), List.of(), List.of(), 0);
        } catch (IllegalArgumentException e) {
            refused = true;
        }
        h.assertTrue(refused, "a Zenith run with a rush is refused");
        h.succeed();
    }
}
```

- [ ] **Step 2: Run the tests to see them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_run_save:'`
Expected: compilation fails, `cannot find symbol` for `ArenaKind`, `RunArena` and `TrialRun.Kind`.

- [ ] **Step 3: The Zenith's pure geometry**

Create `src/main/java/com/celestialascent/zenith/ZenithArena.java` (Task 5 adds the islands, gates and lamps; Task 9 the safe floor):

```java
package com.celestialascent.zenith;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEditData;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;

/**
 * The Zenith's throne arena (B3a decision C), relative to its centre C, the air block above the floor's centre: a disc of
 * radius 30 three blocks thick (its top at C.y - 1), seven islands planned in it, four realm gates on the rim, the dais and
 * throne on the north island, the arrival pad and the return beacon on the south one, open sky above. Slots lie on the
 * Trial's grid ({@code TrialArena.Grid}) in the Zenith's own dimension. The template is
 * {@code data/celestialascent/structure/zenith/throne.nbt}, written by {@code tools/make_zenith_arena.py}, whose constants
 * mirror these.
 */
public final class ZenithArena {
    private ZenithArena() {}

    private static final Logger LOGGER = LogUtils.getLogger();

    public static final ResourceLocation TEMPLATE = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "zenith/throne");
    /** The disc's radius (a column belongs to it when its centre is within this of C's column centre). */
    public static final double FLOOR_RADIUS = 30.5;
    /** The template's half width: x and z from -30 to 30 round C. */
    public static final int HALF = 30;
    public static final int FLOOR_THICK = 3, CLEAR = 56;
    /** The template's corner relative to C, and its size: 61 x 60 x 61, from the floor's bottom to C + {@link #CLEAR}. */
    public static final BlockPos OFFSET = new BlockPos(-HALF, -FLOOR_THICK, -HALF);
    public static final Vec3i SIZE = new Vec3i(2 * HALF + 1, FLOOR_THICK + CLEAR + 1, 2 * HALF + 1);
    /** The clear pass before a placement: everything over the disc from C up to C + this goes. */
    public static final int CLEAR_PASS_TOP = 12;
    /** The arena's box (inside, the sweep, leaving the area): radius 40 round C's column, from the floor - 24 to C + 72. */
    public static final double BOX_RADIUS = 40;
    public static final int BOX_BELOW = 25, TOP = 72;
    /** Relative to C: the arrival pad (a floor block), the return beacon, the throne, the knight's spawn on the dais. */
    public static final BlockPos ARRIVAL_PAD = new BlockPos(0, -1, 20), BEACON = new BlockPos(0, 0, 24),
            THRONE = new BlockPos(0, 1, -23), BOSS_SPAWN = new BlockPos(0, 1, -21);
    /** The knight faces south (+z), towards the arrival, as he rises from the throne. */
    public static final float BOSS_YAW = 0f;
    /** Arrival spots relative to C's centre: columns 1.5 apart round the pad's axis, rows from the pad towards C, all on the south island. */
    static final double[] ARRIVAL_X = {0, -1.5, 1.5, -3, 3, -4.5, 4.5};
    static final double[] ARRIVAL_Z = {20, 18.5, 17, 15.5, 14};
    /** How many players arrive on spots of their own; a larger roster shares them from the first again. */
    public static final int ARRIVAL_SPOTS = ARRIVAL_X.length * ARRIVAL_Z.length;

    /**
     * Places the arena with C at {@code centre}: the chunks it covers loaded, stale arena-edit records in its footprint
     * forgotten, the clear pass, then the template; false without the template. The same steps as the colosseum's
     * ({@code TrialArena.place}).
     */
    public static boolean place(ServerLevel level, BlockPos centre) {
        StructureTemplate t = level.getStructureManager().get(TEMPLATE).orElse(null);
        if (t == null) return false;
        for (ChunkPos c : chunks(centre)) level.getChunk(c.x, c.z);
        int stale = ArenaEditData.get(level).forgetIn(footprint(centre));
        if (stale > 0) LOGGER.info("Zenith arena at {}: forgot {} stale arena-edit records in its slot", centre, stale);
        clear(level, centre);
        BlockPos origin = centre.offset(OFFSET);
        return t.placeInWorld(level, origin, origin, new StructurePlaceSettings(), level.getRandom(), Block.UPDATE_CLIENTS);
    }

    /** The template's whole box round C. */
    public static BoundingBox footprint(BlockPos centre) {
        BlockPos from = centre.offset(OFFSET);
        return BoundingBox.fromCorners(from, from.offset(SIZE.getX() - 1, SIZE.getY() - 1, SIZE.getZ() - 1));
    }

    /** The clear pass: every non-air block and fluid over the disc from C to C + {@link #CLEAR_PASS_TOP}, to air without drops. */
    static void clear(ServerLevel level, BlockPos c) {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -HALF; dx <= HALF; dx++) {
            for (int dz = -HALF; dz <= HALF; dz++) {
                if (dx * dx + dz * dz > FLOOR_RADIUS * FLOOR_RADIUS) continue;
                for (int y = 0; y <= CLEAR_PASS_TOP; y++) {
                    p.set(c.getX() + dx, c.getY() + y, c.getZ() + dz);
                    BlockState s = level.getBlockState(p);
                    if (s.isAir() && s.getFluidState().isEmpty()) continue;
                    if (s.hasBlockEntity()) Clearable.tryClear(level.getBlockEntity(p));
                    level.setBlock(p, air, Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    /** The chunks the template covers. */
    public static List<ChunkPos> chunks(BlockPos centre) {
        int x0 = (centre.getX() + OFFSET.getX()) >> 4, x1 = (centre.getX() + OFFSET.getX() + SIZE.getX() - 1) >> 4;
        int z0 = (centre.getZ() + OFFSET.getZ()) >> 4, z1 = (centre.getZ() + OFFSET.getZ() + SIZE.getZ() - 1) >> 4;
        List<ChunkPos> out = new ArrayList<>();
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) out.add(new ChunkPos(x, z));
        return out;
    }

    /** Force-loads the covered chunks for a run's life, or lets them go (a set, not a counter). */
    public static void force(ServerLevel level, BlockPos centre, boolean on) {
        for (ChunkPos c : chunks(centre)) level.setChunkForced(c.x, c.z, on);
    }

    /** The arena's box: radius {@link #BOX_RADIUS} round C's column, from C.y - {@link #BOX_BELOW} (the floor - 24) to C + {@link #TOP}. */
    public static AABB box(BlockPos centre) {
        return new AABB(centre.getX() - BOX_RADIUS, centre.getY() - BOX_BELOW, centre.getZ() - BOX_RADIUS,
                centre.getX() + 1 + BOX_RADIUS, centre.getY() + TOP, centre.getZ() + 1 + BOX_RADIUS);
    }

    /** Whether a position is in the arena: within {@link #BOX_RADIUS} of C's column, between C.y - {@link #BOX_BELOW} and C + {@link #TOP}. */
    public static boolean inside(BlockPos centre, Vec3 at) {
        return Math.hypot(at.x - (centre.getX() + 0.5), at.z - (centre.getZ() + 0.5)) <= BOX_RADIUS
                && at.y >= centre.getY() - BOX_BELOW && at.y <= centre.getY() + TOP;
    }

    /** The {@code index}th arriving player's spot: on the south island round the pad, the rows towards C; past the last, round again. */
    public static Vec3 arrival(BlockPos centre, int index) {
        Vec3 at = spot(index);
        return new Vec3(centre.getX() + 0.5 + at.x, centre.getY(), centre.getZ() + 0.5 + at.z);
    }

    /** The yaw from the {@code index}th spot towards C (Minecraft's: 0 south, 180 north): the pad's player faces north. */
    public static float arrivalYaw(int index) {
        Vec3 at = spot(index);
        return (float) Math.toDegrees(Math.atan2(at.x, -at.z));
    }

    private static Vec3 spot(int index) {
        int i = Math.floorMod(index, ARRIVAL_SPOTS);
        return new Vec3(ARRIVAL_X[i % ARRIVAL_X.length], 0, ARRIVAL_Z[i / ARRIVAL_X.length]);
    }

    /** Where the knight spawns: standing on the dais in front of the throne, C + {@link #BOSS_SPAWN}, at the block's centre. */
    public static Vec3 bossSpawn(BlockPos centre) {
        return new Vec3(centre.getX() + BOSS_SPAWN.getX() + 0.5, centre.getY() + BOSS_SPAWN.getY(), centre.getZ() + BOSS_SPAWN.getZ() + 0.5);
    }
}
```

- [ ] **Step 4: `ArenaKind`**

Create `src/main/java/com/celestialascent/trial/ArenaKind.java`:

```java
package com.celestialascent.trial;

import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The kinds of arena a run places (B3a decision D2): the rushes' colosseum ({@link TrialArena}) and the Zenith's throne
 * ({@link ZenithArena}). Each has its own template, box, arrival spots and boss spawn; both lie on the Trial's grid
 * ({@link TrialArena.Grid#DEFAULT}) in their own dimension, and slots are counted per kind (TrialRuns.freeSlot). Saved by
 * its template id ({@link #key()}).
 */
public enum ArenaKind {
    COLOSSEUM, ZENITH;

    public ResourceLocation template() {
        return switch (this) {
            case COLOSSEUM -> TrialArena.TEMPLATE;
            case ZENITH -> ZenithArena.TEMPLATE;
        };
    }

    /** The saved form: the template's id. */
    public String key() {
        return template().toString();
    }

    /** The kind of a saved key, or null for one no code knows. */
    public static @Nullable ArenaKind byKey(String key) {
        for (ArenaKind k : values()) if (k.key().equals(key)) return k;
        return null;
    }

    /** The template's corner relative to C. */
    public Vec3i templateOffset() {
        return this == COLOSSEUM ? TrialArena.OFFSET : ZenithArena.OFFSET;
    }

    /** The template's size. */
    public Vec3i templateSize() {
        return this == COLOSSEUM ? TrialArena.SIZE : ZenithArena.SIZE;
    }

    public boolean place(ServerLevel level, BlockPos centre) {
        return this == COLOSSEUM ? TrialArena.place(level, centre) : ZenithArena.place(level, centre);
    }

    public void force(ServerLevel level, BlockPos centre, boolean on) {
        if (this == COLOSSEUM) TrialArena.force(level, centre, on);
        else ZenithArena.force(level, centre, on);
    }

    public AABB box(BlockPos centre) {
        return this == COLOSSEUM ? TrialArena.box(centre) : ZenithArena.box(centre);
    }

    public boolean inside(BlockPos centre, Vec3 at) {
        return this == COLOSSEUM ? TrialArena.inside(centre, at) : ZenithArena.inside(centre, at);
    }

    public Vec3 arrival(BlockPos centre, int index) {
        return this == COLOSSEUM ? TrialArena.arrival(centre, index) : ZenithArena.arrival(centre, index);
    }

    public float arrivalYaw(int index) {
        return this == COLOSSEUM ? TrialArena.arrivalYaw(index) : ZenithArena.arrivalYaw(index);
    }

    /** Where a run's boss spawns: the colosseum's C (B2b decision E), the throne's dais. */
    public Vec3 bossSpawn(BlockPos centre) {
        return this == COLOSSEUM ? new Vec3(centre.getX() + 0.5, centre.getY(), centre.getZ() + 0.5) : ZenithArena.bossSpawn(centre);
    }

    /** The spawned boss's yaw: 0 (south) for both. */
    public float bossYaw() {
        return this == COLOSSEUM ? 0f : ZenithArena.BOSS_YAW;
    }
}
```

If `TrialArena.OFFSET` is declared as a `BlockPos`, the `Vec3i` return type still holds (a `BlockPos` is a `Vec3i`).

- [ ] **Step 5: `RunArena`**

Create `src/main/java/com/celestialascent/trial/RunArena.java`:

```java
package com.celestialascent.trial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/**
 * A run's arena (B3a decision D2): its kind, the level it stands in, its slot on that kind's grid and its centre C. B3a
 * gives each run exactly one; B3b's Great Rush will hold one per stage. Saved flat in the run's tag ({@link #save}), so a
 * B2b save's loose {@code Level}/{@code Slot}/{@code Centre} load into one ({@link #load}).
 */
public record RunArena(ArenaKind kind, ResourceKey<Level> level, int slot, BlockPos centre) {
    public RunArena {
        centre = centre.immutable();
    }

    public AABB box() {
        return kind.box(centre);
    }

    public boolean inside(Vec3 at) {
        return kind.inside(centre, at);
    }

    public boolean place(ServerLevel l) {
        return kind.place(l, centre);
    }

    public void force(ServerLevel l, boolean on) {
        kind.force(l, centre, on);
    }

    public Vec3 arrival(int index) {
        return kind.arrival(centre, index);
    }

    public float arrivalYaw(int index) {
        return kind.arrivalYaw(index);
    }

    public Vec3 bossSpawn() {
        return kind.bossSpawn(centre);
    }

    public float bossYaw() {
        return kind.bossYaw();
    }

    /** {@link TrialArena#sweep(ServerLevel, AABB, Collection)} in this arena's box, sparing nothing of the players'. */
    public int sweep(ServerLevel l) {
        return TrialArena.sweep(l, box(), Set.of());
    }

    /** The sweep while a run's players are here: their things stay. */
    public int sweep(ServerLevel l, Collection<UUID> spareOwnedBy) {
        return TrialArena.sweep(l, box(), spareOwnedBy);
    }

    public int discardDrops(ServerLevel l) {
        return TrialArena.discardDrops(l, box(), Set.of());
    }

    public int discardDrops(ServerLevel l, Collection<UUID> spareThrownBy) {
        return TrialArena.discardDrops(l, box(), spareThrownBy);
    }

    /** Writes the arena into a run's tag: {@code Arena} (its kind's key), and {@code Level}, {@code Slot}, {@code Centre} as B2b wrote them. */
    public void save(CompoundTag t) {
        t.putString("Arena", kind.key());
        t.putString("Level", level.location().toString());
        t.putInt("Slot", slot);
        t.put("Centre", NbtUtils.writeBlockPos(centre));
    }

    /**
     * The arena of a run's tag, or null when its kind is unknown, its level is missing or empty, its slot lies off the grid
     * ([0, {@link TrialRuns#SLOTS})) or its centre cannot be read. A tag without {@code Arena} (a B2b save) is a colosseum.
     */
    public static @Nullable RunArena load(CompoundTag t) {
        ArenaKind kind = t.contains("Arena") ? ArenaKind.byKey(t.getString("Arena")) : ArenaKind.COLOSSEUM;
        if (kind == null) return null;
        int slot = t.getInt("Slot");
        if (slot < 0 || slot >= TrialRuns.SLOTS) return null;
        ResourceLocation level = ResourceLocation.tryParse(t.getString("Level"));
        if (level == null || level.getPath().isEmpty()) return null; // missing or empty: tryParse reads "" as "minecraft:"
        BlockPos centre = NbtUtils.readBlockPos(t, "Centre").orElse(null);
        if (centre == null) return null;
        return new RunArena(kind, ResourceKey.create(Registries.DIMENSION, level), slot, centre);
    }
}
```

- [ ] **Step 6: `TrialArena`'s sweeps on a box**

In `src/main/java/com/celestialascent/trial/TrialArena.java`, make the two three-argument methods delegate to new box overloads, keeping their javadoc:

```java
    public static int sweep(ServerLevel level, BlockPos centre, Collection<UUID> spareOwnedBy) {
        return sweep(level, box(centre), spareOwnedBy);
    }

    /** {@link #sweep(ServerLevel, BlockPos, Collection)} in any arena's box (B3a: every arena kind's {@code RunArena}). */
    public static int sweep(ServerLevel level, AABB box, Collection<UUID> spareOwnedBy) {
        boolean spare = !spareOwnedBy.isEmpty();
        List<Entity> gone = level.getEntities((Entity) null, box, e -> !(e instanceof Player) && !(e instanceof ItemEntity)
                && !(e instanceof ExperienceOrb) && !(spare && (ownedBy(e, spareOwnedBy) || playersThing(e))));
        for (Entity e : gone) e.discard();
        return gone.size();
    }
```

```java
    public static int discardDrops(ServerLevel level, BlockPos centre, Collection<UUID> spareThrownBy) {
        return discardDrops(level, box(centre), spareThrownBy);
    }

    /** {@link #discardDrops(ServerLevel, BlockPos, Collection)} in any arena's box. */
    public static int discardDrops(ServerLevel level, AABB box, Collection<UUID> spareThrownBy) {
        List<Entity> gone = level.getEntities((Entity) null, box, e -> e instanceof ExperienceOrb
                || e instanceof ItemEntity item && !(item.getOwner() != null && spareThrownBy.contains(item.getOwner().getUUID())));
        for (Entity e : gone) e.discard();
        return gone.size();
    }
```

- [ ] **Step 7: `TrialRun` with a kind and one arena**

In `src/main/java/com/celestialascent/trial/TrialRun.java`:

1. Add the import `import com.celestialascent.CelestialAscent;`.
2. After `public enum Phase { ARRIVING, FIGHT, PAUSE, RETURNING }` add:

```java
    /**
     * What a run is (B3a decision D1): a rush of the Trial, or an ascent to the Zenith (one boss, the First Ascendant, at
     * the Ascension Altar). Saved; a save without it is a rush.
     */
    public enum Kind { RUSH, ZENITH }

    /** The Zenith's one boss. */
    public static final ResourceLocation ZENITH_BOSS = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "first_ascendant");
```

3. Replace the three fields `level`, `slot`, `centre` and the `rush` field by:

```java
    private final RunArena arena;
    private final Kind kind;
    /** The rush of a RUSH run; null for a ZENITH run (every reader checks the kind first). */
    private final @Nullable Rush rush;
```

4. Replace the constructor by the new primary one and keep the old signature as a delegate:

```java
    public TrialRun(UUID id, GlobalPos altar, RunArena arena, Kind kind, @Nullable Rush rush, AscensionTier tier, TrialTimings timings,
                    UUID starter, List<ItemStack> paid, Collection<UUID> roster, long arrivalEnds) {
        if ((kind == Kind.RUSH) != (rush != null)) throw new IllegalArgumentException("a " + kind + " run with rush " + rush);
        this.id = id;
        this.altar = altar;
        this.arena = arena;
        this.kind = kind;
        this.rush = rush;
        this.tier = tier;
        this.timings = timings;
        this.starter = starter;
        this.paid = paid.stream().map(ItemStack::copy).toList();
        this.roster = new LinkedHashSet<>(roster);
        this.active = new LinkedHashSet<>(roster);
        this.deadline = arrivalEnds;
    }

    /** A rush in a colosseum (B2b's constructor): its arena from the loose level, slot and centre. */
    public TrialRun(UUID id, GlobalPos altar, ResourceKey<Level> level, int slot, BlockPos centre, Rush rush, AscensionTier tier,
                    TrialTimings timings, UUID starter, List<ItemStack> paid, Collection<UUID> roster, long arrivalEnds) {
        this(id, altar, new RunArena(ArenaKind.COLOSSEUM, level, slot, centre), Kind.RUSH, rush, tier, timings, starter, paid, roster,
                arrivalEnds);
    }
```

5. Replace the accessors `level()`, `slot()`, `centre()`, `rush()` by:

```java
    public RunArena arena() { return arena; }
    public Kind kind() { return kind; }
    public ResourceKey<Level> level() { return arena.level(); }
    public int slot() { return arena.slot(); }
    public BlockPos centre() { return arena.centre(); }
    /** The rush of a RUSH run, null for a ZENITH run. */
    public @Nullable Rush rush() { return rush; }

    /** The run's bosses in order: the rush's, or the Zenith's one. */
    public List<ResourceLocation> bosses() {
        return kind == Kind.ZENITH ? List.of(ZENITH_BOSS) : rush.bosses();
    }
```

6. In `lastBoss()`, `bossType()`, `nextBossType()` and `nextBoss()` replace every `rush.bosses()` by `bosses()`.
7. In `save`, replace the three lines `t.putString("Level", ...)`, `t.putInt("Slot", slot)`, `t.put("Centre", ...)` and the line `t.putString("Rush", rush.key())` by:

```java
        arena.save(t);
        t.putString("Kind", kind.name());
        if (rush != null) t.putString("Rush", rush.key());
```

8. Replace the body of `load` up to `run.active.clear();` by:

```java
        if (!t.hasUUID("Id") || !t.hasUUID("Starter")) return null;
        RunArena arena = RunArena.load(t);
        GlobalPos altar = readPos(t.getCompound("Altar"));
        if (arena == null || altar == null) return null;
        Kind kind;
        try {
            kind = t.contains("Kind") ? Kind.valueOf(t.getString("Kind")) : Kind.RUSH;
        } catch (IllegalArgumentException e) {
            return null; // a kind no code knows
        }
        Rush rush = kind == Kind.RUSH ? Rush.byKey(t.getString("Rush")) : null;
        if (kind == Kind.RUSH && rush == null) return null;
        TrialRun run = new TrialRun(t.getUUID("Id"), altar, arena, kind, rush, AscensionTier.of(t.getInt("Tier")),
                TrialTimings.of(t.getIntArray("Timings")), t.getUUID("Starter"),
                PendingItems.readStacks(t.getList("Paid", Tag.TAG_COMPOUND), registries), readUuids(t.getList("Roster", Tag.TAG_INT_ARRAY)),
                t.getLong("Deadline"));
```

and in the rest of `load` replace `rush.bosses().size()` by `run.bosses().size()`. Update the javadoc of `load`: "A saved run, or null when its ids, altar, arena (kind, level, slot, centre: RunArena.load) or kind cannot be read, or a RUSH run's rush cannot. Its active set keeps only players on its roster."

- [ ] **Step 8: `TrialRuns.arenaAt` through the arena**

In `src/main/java/com/celestialascent/trial/TrialRuns.java`, in `arenaAt`, replace `TrialArena.inside(r.centre(), at)` by `r.arena().inside(at)` and the javadoc's "(its box, TrialArena.inside)" by "(its arena's box, RunArena.inside)".

- [ ] **Step 9: `TrialFlow` through the arena**

In `src/main/java/com/celestialascent/trial/TrialFlow.java`:
- `inArena`: `return playing(p, level) && run.arena().inside(p.position());`
- `clearLeftovers`: `run.arena().sweep(level, run.roster()); run.arena().discardDrops(level, run.roster());`
- `pause` and `win`: `TrialArena.sweep(level, run.centre(), run.roster())` becomes `run.arena().sweep(level, run.roster())`.
- `end`: the three lines become `run.arena().sweep(level); run.arena().discardDrops(level); run.arena().force(level, false);`
- `abort`: `TrialArena.inside(run.centre(), p.position())` becomes `run.arena().inside(p.position())`.
- `spawnBoss`: replace `BlockPos c = run.centre(); boss.moveTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 0f, 0f);` by

```java
        BlockPos c = run.centre();
        Vec3 at = run.arena().bossSpawn();
        boss.moveTo(at.x, at.y, at.z, run.arena().bossYaw(), 0f);
```

(the colosseum's spawn is the same spot and yaw as before; `setHome(c)` stays).

- [ ] **Step 10: `TrialTestKit` clears any arena kind**

In `src/main/java/com/celestialascent/test/TrialTestKit.java` add, after `clearArena(ServerLevel, BlockPos)`:

```java
    /** Takes any kind of arena away (B3a): every entity in its box but players, every block of its template's box, its chunks let go. */
    static void clearArena(ServerLevel level, RunArena arena) {
        arena.sweep(level);
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, arena.box())) e.discard();
        for (ExperienceOrb o : level.getEntitiesOfClass(ExperienceOrb.class, arena.box())) o.discard();
        BlockPos from = arena.centre().offset(arena.kind().templateOffset());
        Vec3i size = arena.kind().templateSize();
        BlockPos to = from.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1);
        BlockState air = Blocks.AIR.defaultBlockState();
        for (BlockPos p : BlockPos.betweenClosed(from, to)) {
            if (!level.getBlockState(p).isAir()) level.setBlock(p, air, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        arena.force(level, false);
    }
```

with the imports `com.celestialascent.trial.RunArena` and `net.minecraft.core.Vec3i`. In `endRun` replace `clearArena(h.getLevel(), run.centre());` by `clearArena(h.getLevel(), run.arena());`, and in the last `start(GameTestHelper, ServerPlayer, GlobalPos, ServerLevel, Rush, AscensionTier, int, TrialTimings)` replace `FailedTestCleanup.holdGround(h, TrialArena.box(c));` by `FailedTestCleanup.holdGround(h, run.arena().box());` (the same box for a colosseum).

- [ ] **Step 11: Run the new tests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_run_save:'`
Expected: `All 5 required tests passed :)`.

- [ ] **Step 12: Mutation check**

In `TrialRun.load` replace `kind = t.contains("Kind") ? Kind.valueOf(t.getString("Kind")) : Kind.RUSH;` by `kind = Kind.RUSH;`, run `./gradlew runGameTestServer -PtestOnly='^b3a_run_save:'`.
Expected: FAIL in three tests: `zenithRunRoundTrip` ("the Zenith run loads without a rush"), `aRushSaveNeedsItsRushAZenithSaveDoesNot`, and `unknownArenaOrKindDropsTheRun` ("an unknown kind": the "NOPE" kind now loads as a rush). Restore the line, rerun: all 5 pass.

- [ ] **Step 13: The whole B2b suite on the refactor**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_'` then the full suite `./gradlew runGameTestServer`.
Expected: every `b2b_` test passes; full suite `All 1678 required tests passed :)`.

- [ ] **Step 14: runData and the tree**

Run: `./gradlew runData`, then `git status --short`.
Expected: runData changes nothing (the task touches no datagen). The status shows exactly:

```
 M src/main/java/com/celestialascent/test/TrialTestKit.java
 M src/main/java/com/celestialascent/trial/TrialArena.java
 M src/main/java/com/celestialascent/trial/TrialFlow.java
 M src/main/java/com/celestialascent/trial/TrialRun.java
 M src/main/java/com/celestialascent/trial/TrialRuns.java
?? src/main/java/com/celestialascent/test/RunKindSaveTests.java
?? src/main/java/com/celestialascent/trial/ArenaKind.java
?? src/main/java/com/celestialascent/trial/RunArena.java
?? src/main/java/com/celestialascent/zenith/
```

- [ ] **Step 15: Encodings check** (header).

- [ ] **Step 16: Commit**

Message file `...\scratchpad\b3a\t02\msg.txt` (UTF-8, LF):

```
B3a Task 2: a run's kind and its arena (RunArena, ArenaKind)

TrialRun gets a kind (RUSH, ZENITH) and one RunArena instead of loose
level, slot and centre, saved flat so B2b saves load as colosseum
rushes. ArenaKind brings the colosseum and the Zenith's pure geometry;
the flow, the store and the test kit go through the run's arena.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/trial/ArenaKind.java src/main/java/com/celestialascent/trial/RunArena.java src/main/java/com/celestialascent/zenith/ZenithArena.java src/main/java/com/celestialascent/trial/TrialRun.java src/main/java/com/celestialascent/trial/TrialRuns.java src/main/java/com/celestialascent/trial/TrialArena.java src/main/java/com/celestialascent/trial/TrialFlow.java src/main/java/com/celestialascent/test/TrialTestKit.java src/main/java/com/celestialascent/test/RunKindSaveTests.java && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t02/msg.txt`

---

### Task 3: Slots per arena kind and a start with terms (`RunTerms`, `RushTerms`)

Decisions D2, D5, D6, I. `TrialStart` keeps its shared checks (dead, dimension, away, a run at the altar, a player in a run, the slot, the arena) and asks a run kind's terms for the rest: the switch, its own refusals, who may go along, the price. The rush's terms are exactly B2b's checks in B2b's order; the Zenith's come in Task 7.

**Files:**
- Create: `src/main/java/com/celestialascent/trial/RunTerms.java`
- Create: `src/main/java/com/celestialascent/trial/RushTerms.java`
- Modify: `src/main/java/com/celestialascent/trial/TrialRuns.java` (`freeSlot(ArenaKind)`)
- Modify: `src/main/java/com/celestialascent/trial/TrialStart.java` (`refusal`, `whoGoes`, `tryStart` with terms; the old signatures delegate)
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (`K_RUSH_TERMS`, `held`, `untilTheyTick(ServerLevel, List<ChunkPos>)`)
- Test: `src/main/java/com/celestialascent/test/RunStartTests.java`

- [ ] **Step 1: Write the failing tests**

Create `src/main/java/com/celestialascent/test/RunStartTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.trial.ArenaKind;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.RushTerms;
import com.celestialascent.trial.RunArena;
import com.celestialascent.trial.RunTerms;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialStart;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** B3a decisions D2, D5, D6: slots per arena kind; a start asks its kind's terms for the switch, its refusals, the roster and the price. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class RunStartTests {
    private RunStartTests() {}

    static final String START = "b3a_run_start";

    /** A Zenith run never blocks a colosseum slot, nor a colosseum run a Zenith slot; freeSlot() is the colosseum's. */
    @GameTest(template = CoreTests.FLOOR, batch = START)
    public static void slotsAreCountedPerKind(GameTestHelper h) {
        TrialRuns runs = TrialRuns.get(h.getLevel().getServer());
        int colosseum = runs.freeSlot(ArenaKind.COLOSSEUM);
        int zenith = runs.freeSlot(ArenaKind.ZENITH);
        CoreTests.eq(h, colosseum, runs.freeSlot(), "freeSlot() counts the colosseum's slots");
        TrialRun z = new TrialRun(UUID.randomUUID(), GlobalPos.of(TrialTestKit.NOWHERE, new BlockPos(-7, 0, 0)),
                new RunArena(ArenaKind.ZENITH, TrialTestKit.NOWHERE, colosseum, BlockPos.ZERO), TrialRun.Kind.ZENITH, null, AscensionTier.I,
                TrialTimings.FAST, UUID.randomUUID(), List.of(), List.of(), 0);
        h.assertTrue(runs.add(z), "the Zenith run is added");
        try { // the same tick: the flow never steps it
            CoreTests.eq(h, colosseum, runs.freeSlot(ArenaKind.COLOSSEUM), "a Zenith run at the colosseum's free slot leaves it free");
            h.assertTrue(runs.freeSlot(ArenaKind.ZENITH) != colosseum, "but holds that Zenith slot");
        } finally {
            runs.remove(z);
        }
        TrialRun c = new TrialRun(UUID.randomUUID(), GlobalPos.of(TrialTestKit.NOWHERE, new BlockPos(-8, 0, 0)), TrialTestKit.NOWHERE, zenith,
                BlockPos.ZERO, Rush.STARS, AscensionTier.I, TrialTimings.FAST, UUID.randomUUID(), List.of(), List.of(), 0);
        h.assertTrue(runs.add(c), "the colosseum run is added");
        try {
            CoreTests.eq(h, zenith, runs.freeSlot(ArenaKind.ZENITH), "a colosseum run at the Zenith's free slot leaves it free");
            h.assertTrue(runs.freeSlot(ArenaKind.COLOSSEUM) != zenith, "but holds that colosseum slot");
        } finally {
            runs.remove(c);
        }
        h.succeed();
    }

    /** A rush started through its terms (RushTerms) is B2b's: the colosseum, the rush, paid, the starter on the pad. */
    @GameTest(template = CoreTests.FLOOR, batch = START, timeoutTicks = 100)
    public static void rushStartsThroughItsTerms(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer starter = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(starter, Rush.STARS, 0);
        TrialTestKit.seals(starter, 3);
        TrialRun run = TrialStart.tryStart(starter, altar, level, new RushTerms(Rush.STARS), AscensionTier.I,
                TrialTestKit.grid(TrialTestKit.K_RUSH_TERMS), TrialTimings.FAST);
        h.assertTrue(run != null, "the rush started");
        TrialTestKit.held(h, run);
        CoreTests.eq(h, TrialRun.Kind.RUSH, run.kind(), "a rush");
        CoreTests.eq(h, Rush.STARS, run.rush(), "its rush");
        CoreTests.eq(h, ArenaKind.COLOSSEUM, run.arena().kind(), "in a colosseum");
        CoreTests.eq(h, TrialTestKit.grid(TrialTestKit.K_RUSH_TERMS).centre(run.slot()), run.centre(), "at its slot's centre");
        CoreTests.eq(h, 0, AscensionAltar.seals(starter), "three seals paid");
        h.assertTrue(TrialSaveTests.same(List.of(new ItemStack(AscensionItems.SEAL.get(), 3)), run.paid()), "what was paid is kept");
        h.assertTrue(starter.position().distanceTo(run.arena().arrival(0)) < 0.01, "the starter on the first arrival spot");
        h.succeed();
    }

    /** The terms' switch comes first, their own refusal after the shared checks; a player the terms bar stays and is listed apart. */
    @GameTest(template = CoreTests.FLOOR, batch = START)
    public static void termsDecideTheirRefusalAndRoster(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer starter = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer barred = TrialTestKit.playerOnFloor(h, new Vec3(12.5, 2, 8.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(5.5, 2, 8.5));
        Stub off = new Stub(true, null, barred.getUUID());
        CoreTests.eq(h, "test.celestialascent.refuse.off", key(TrialStart.refusal(starter, altar, level, off, AscensionTier.I)),
                "the terms' switch, with their text prefix");
        Stub no = new Stub(false, Component.translatable("test.celestialascent.stub_no"), barred.getUUID());
        CoreTests.eq(h, "test.celestialascent.stub_no", key(TrialStart.refusal(starter, altar, level, no, AscensionTier.I)), "the terms' own refusal");
        CoreTests.eq(h, "test.celestialascent.refuse.dimension", key(TrialStart.refusal(starter, altar, null, no, AscensionTier.I)),
                "the shared checks before the terms' own");
        Stub yes = new Stub(false, null, barred.getUUID());
        h.assertTrue(TrialStart.refusal(starter, altar, level, yes, AscensionTier.I) == null, "no refusal");
        List<ServerPlayer> left = new ArrayList<>();
        List<ServerPlayer> going = TrialStart.whoGoes(starter, altar, yes, left);
        h.assertTrue(going.get(0) == starter, "the starter first");
        CoreTests.eq(h, Set.of(starter, friend), Set.copyOf(going), "the friend goes, the barred player stays");
        CoreTests.eq(h, List.of(barred), left, "the barred player is listed apart (to be told)");
        CoreTests.eq(h, Set.of(starter, friend, barred), Set.copyOf(TrialStart.whoGoes(starter, altar)), "without terms, everyone near goes (B2b)");
        h.succeed();
    }

    private static String key(@Nullable Component c) {
        return c != null && c.getContents() instanceof TranslatableContents t ? t.getKey() : String.valueOf(c);
    }

    /** Terms for the test: a rush of the Stars in a colosseum, switched off or not, refusing or not, barring one player. */
    private record Stub(boolean off, @Nullable Component no, UUID barred) implements RunTerms {
        @Override public TrialRun.Kind kind() { return TrialRun.Kind.RUSH; }
        @Override public Rush rush() { return Rush.STARS; }
        @Override public ArenaKind arenaKind() { return ArenaKind.COLOSSEUM; }
        @Override public String textPrefix() { return "test.celestialascent."; }
        @Override public @Nullable Component refusal(ServerPlayer starter, AscensionTier tier) { return no; }
        @Override public boolean mayGo(ServerPlayer p) { return !p.getUUID().equals(barred); }
        @Override public List<ItemStack> pay(ServerPlayer starter, AscensionTier tier) { return List.of(); }
    }
}
```

In `src/main/java/com/celestialascent/test/TrialTestKit.java`, after the line `static final int K_BUILD_BOSS = 75, ...;` add:

```java
    /**
     * B3a's grids (decision L: 33 to 39, 64, 69 and 81 upward are free): one per test that places an arena, in the plan's
     * order. A test added by an amendment takes the next free id after the highest here.
     */
    static final int K_RUSH_TERMS = 33;
```

- [ ] **Step 2: Run the tests to see them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_run_start:'`
Expected: compilation fails, `cannot find symbol` for `RunTerms`, `RushTerms`, `freeSlot(ArenaKind)`, `TrialTestKit.held`.

- [ ] **Step 3: `RunTerms` and `RushTerms`**

Create `src/main/java/com/celestialascent/trial/RunTerms.java`:

```java
package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionTier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * What a kind of run asks of its start (B3a decisions D1, D6, I): {@link TrialStart} runs the shared checks (dead or
 * spectating, the arena's level, at the altar, a run at the altar, the starter in a run, a free slot of {@link #arenaKind},
 * the arena placed) and asks these terms for the rest. The rushes' are {@link RushTerms}; the Zenith's are
 * {@code zenith.ZenithTerms}.
 */
public interface RunTerms {
    TrialRun.Kind kind();

    /** The rush of a RUSH run; null for any other kind. */
    @Nullable Rush rush();

    ArenaKind arenaKind();

    /** The start of the kind's texts: the shared refusals are {@code <prefix>refuse.<why>} (for example {@code trial.celestialascent.}). */
    String textPrefix();

    /** Whether the start is switched off on this server (checked first). */
    boolean off();

    /** The kind's own refusal of this starter at this tier (checked after the shared ones, before the free slot), or null. */
    @Nullable Component refusal(ServerPlayer starter, AscensionTier tier);

    /** Whether a player near the altar who passes the shared roster checks goes along. */
    default boolean mayGo(ServerPlayer p) {
        return true;
    }

    /** A player near the altar who may not go along is told why (once, as the run starts). */
    default void tellLeftOut(ServerPlayer p) {}

    /** Takes the price from the starter (who passed {@link #refusal}); returns copies of what was taken, kept for a refund. */
    List<ItemStack> pay(ServerPlayer starter, AscensionTier tier);
}
```

Create `src/main/java/com/celestialascent/trial/RushTerms.java`:

```java
package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionTier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A rush's terms (B2b decisions D4, D6, D17): the Trial's switch; the rush unlocked, the tier within its cap, the cost met,
 * in that order; everyone near goes; the rush's price. Exactly B2b's checks: TrialStart's old signatures start rushes
 * through these.
 */
public record RushTerms(Rush rush) implements RunTerms {
    @Override
    public TrialRun.Kind kind() {
        return TrialRun.Kind.RUSH;
    }

    @Override
    public ArenaKind arenaKind() {
        return ArenaKind.COLOSSEUM;
    }

    @Override
    public String textPrefix() {
        return "trial.celestialascent.";
    }

    @Override
    public boolean off() {
        return !TrialConfig.enabled();
    }

    @Override
    public @Nullable Component refusal(ServerPlayer starter, AscensionTier tier) {
        if (!rush.unlocked(starter)) return Component.translatable("trial.celestialascent.refuse.locked", rush.title(), rush.condition());
        if (tier.number > rush.cap(starter).number) return Component.translatable("trial.celestialascent.refuse.tier", tier.title());
        if (!rush.canPay(starter, tier)) return Component.translatable("trial.celestialascent.refuse.missing", rush.missing(starter, tier));
        return null;
    }

    @Override
    public List<ItemStack> pay(ServerPlayer starter, AscensionTier tier) {
        return rush.pay(starter, tier);
    }
}
```

- [ ] **Step 4: Slots per kind**

In `src/main/java/com/celestialascent/trial/TrialRuns.java` replace `freeSlot()` (and its javadoc) by:

```java
    /** The lowest free colosseum slot ({@link #freeSlot(ArenaKind)}): B2b's callers start rushes. */
    public int freeSlot() {
        return freeSlot(ArenaKind.COLOSSEUM);
    }

    /**
     * The lowest slot of this arena kind no run holds, or -1 when all {@link #SLOTS} are taken (B3a decision D2: each kind
     * has its own grid in its own dimension, so a Zenith run never blocks a colosseum). It reserves nothing: a slot is
     * taken only by {@link #add}ing the run that holds it, so call {@code add} before the next {@code freeSlot} (TrialStart
     * does both in one tick).
     */
    public int freeSlot(ArenaKind kind) {
        Set<Integer> used = new HashSet<>();
        for (TrialRun r : runs.values()) if (r.arena().kind() == kind) used.add(r.slot());
        for (int i = 0; i < SLOTS; i++) if (!used.contains(i)) return i;
        return -1;
    }
```

- [ ] **Step 5: `TrialStart` with terms**

In `src/main/java/com/celestialascent/trial/TrialStart.java`:

1. Replace `refusal(ServerPlayer, GlobalPos, ServerLevel, Rush, AscensionTier)` by the delegate and the general check (keep the old javadoc on the general one, adding "the kind's own checks: RunTerms.refusal"):

```java
    /** A rush's refusal ({@link RushTerms}): B2b's callers. */
    public static @Nullable Component refusal(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, Rush rush, AscensionTier tier) {
        return refusal(starter, altar, arena, new RushTerms(rush), tier);
    }

    public static @Nullable Component refusal(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, RunTerms terms, AscensionTier tier) {
        TrialRuns runs = TrialRuns.get(starter.server);
        String why = terms.textPrefix() + "refuse.";
        if (terms.off()) return Component.translatable(why + "off");
        if (!starter.isAlive() || starter.isSpectator()) return Component.translatable(why + "dead_or_spectating");
        if (arena == null) return Component.translatable(why + "dimension");
        if (!altar.dimension().equals(starter.level().dimension())) return Component.translatable(why + "away");
        if (runs.at(altar) != null) return Component.translatable(why + "running");
        if (runs.runOf(starter.getUUID()) != null) return Component.translatable(why + "in_run");
        Component own = terms.refusal(starter, tier);
        if (own != null) return own;
        if (runs.freeSlot(terms.arenaKind()) < 0) return Component.translatable(why + "full");
        return null;
    }
```

2. Replace `whoGoes` by:

```java
    /** {@link #whoGoes(ServerPlayer, GlobalPos, RunTerms, List)} without terms: everyone near goes (B2b). */
    public static List<ServerPlayer> whoGoes(ServerPlayer starter, GlobalPos altar) {
        return whoGoes(starter, altar, null, null);
    }

    /**
     * The roster (decision D5): the starter, then every other player within 8 of the altar in the altar's level (read from
     * its position, not the starter's), alive, no spectator, in no run, whom the terms let go ({@link RunTerms#mayGo}); one
     * they do not is added to {@code leftOut} when given.
     */
    public static List<ServerPlayer> whoGoes(ServerPlayer starter, GlobalPos altar, @Nullable RunTerms terms, @Nullable List<ServerPlayer> leftOut) {
        TrialRuns runs = TrialRuns.get(starter.server);
        List<ServerPlayer> out = new ArrayList<>();
        out.add(starter);
        ServerLevel level = starter.server.getLevel(altar.dimension());
        if (level == null) return out;
        Vec3 c = Vec3.atCenterOf(altar.pos());
        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, new AABB(altar.pos()).inflate(ROSTER_RADIUS))) {
            if (p == starter || !p.isAlive() || p.isSpectator() || p.distanceToSqr(c) > ROSTER_RADIUS * ROSTER_RADIUS) continue;
            if (runs.runOf(p.getUUID()) != null) continue;
            if (terms != null && !terms.mayGo(p)) {
                if (leftOut != null) leftOut.add(p);
                continue;
            }
            out.add(p);
        }
        return out;
    }
```

3. Replace `tryStart(..., Rush rush, ...)` by the delegate and the general start (keep its javadoc on the general one; in it replace "{@link TrialArena#arrivalYaw}" by "{@link RunArena#arrivalYaw}" and "The arena goes at the lowest free slot of {@code grid}" by "The arena of the terms' kind goes at the lowest free slot of that kind on {@code grid}"; add "Players near the altar whom the terms do not let go are told why (RunTerms.tellLeftOut) as the run starts."):

```java
    /** A rush's start ({@link RushTerms}): B2b's callers (the altar's menu, the showcase, the tests). */
    public static @Nullable TrialRun tryStart(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, Rush rush, AscensionTier tier,
                                              TrialArena.Grid grid, TrialTimings timings) {
        return tryStart(starter, altar, arena, new RushTerms(rush), tier, grid, timings);
    }

    public static @Nullable TrialRun tryStart(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, RunTerms terms, AscensionTier tier,
                                              TrialArena.Grid grid, TrialTimings timings) {
        TrialRuns runs = TrialRuns.get(starter.server);
        Component no = refusal(starter, altar, arena, terms, tier);
        int slot = no == null ? runs.freeSlot(terms.arenaKind()) : -1;
        if (no == null && !terms.arenaKind().place(arena, grid.centre(slot))) no = Component.translatable(terms.textPrefix() + "refuse.arena");
        if (no != null) {
            refuse(starter, no);
            return null;
        }
        RunArena where = new RunArena(terms.arenaKind(), arena.dimension(), slot, grid.centre(slot));
        List<ServerPlayer> leftOut = new ArrayList<>();
        List<ServerPlayer> going = whoGoes(starter, altar, terms, leftOut);
        List<ItemStack> paid = terms.pay(starter, tier);
        List<UUID> roster = going.stream().map(Entity::getUUID).toList();
        TrialRun run = new TrialRun(UUID.randomUUID(), altar, where, terms.kind(), terms.rush(), tier, timings, starter.getUUID(), paid, roster,
                arena.getGameTime() + timings.arrival());
        // Before the teleport: a change of level into the run's own is no leaving (TrialEvents). The refusal's check of this
        // altar ran in this very tick, so the store never says no here (no test can reach this branch: nothing runs between
        // that check and this add); if it does, the run already there stays and what was just paid goes back.
        if (!runs.add(run)) {
            giveBack(starter, paid);
            refuse(starter, Component.translatable(terms.textPrefix() + "refuse.running"));
            return null;
        }
        where.force(arena, true);
        for (ServerPlayer p : leftOut) terms.tellLeftOut(p);
        for (int i = 0; i < going.size(); i++) {
            ServerPlayer p = going.get(i);
            try {
                Travel.teleport(p, arena, where.arrival(i), where.arrivalYaw(i), 0f);
            } catch (RuntimeException e) {
                LOGGER.error("Trial run {}: the teleport of {} into the arena failed; the others go on", run.id(), p.getGameProfile().getName(), e);
            }
        }
        if (going.stream().noneMatch(p -> TrialFlow.inArena(starter.server, arena, run, p.getUUID()))) {
            LOGGER.warn("Trial run {}: nobody of its roster reached the arena, called off with its refund", run.id());
            TrialFlow.abortNow(starter.server, run);
            return null;
        }
        return run;
    }
```

Remove the now unused import `net.minecraft.core.BlockPos` if the compiler warns (it is unused after this edit).

- [ ] **Step 6: The kit holds a started run**

In `src/main/java/com/celestialascent/test/TrialTestKit.java`, replace the body of the last `start(...)` overload by:

```java
        TrialRun run = TrialStart.tryStart(starter, altar, arena, rush, tier, grid(k), timings);
        if (run != null) held(h, run);
        return run;
```

and add after it:

```java
    /**
     * A run a test started: its chunks ticking, its ground held, and the run taken away when the test ends (every kind of
     * arena: its own box, B3a).
     */
    static void held(GameTestHelper h, TrialRun run) {
        BlockPos c = run.centre();
        if (run.arena().kind() == com.celestialascent.trial.ArenaKind.ZENITH) {
            untilTheyTick(h.getLevel(), com.celestialascent.zenith.ZenithArena.chunks(c)); // exactly the throne's forced chunks
        } else {
            CoreTests.untilTheyTick(h.getLevel(), c.getX() >> 4, c.getZ() >> 4, 2); // the colosseum's forced chunks
        }
        FailedTestCleanup.holdGround(h, run.arena().box());
        afterTest(h, () -> endRun(h, run));
    }

    /**
     * Waits (at most 10 s) until every one of {@code chunks} is entity-ticking: the exact forced set of a non-square arena.
     * The Zenith's forced chunks are c-2 to c+1 round its centre's chunk c ({@code ZenithArena.chunks}), so the square wait of
     * radius 2 would wait for c+2, which never ticks entities, and stall every Zenith test for the full 10 s.
     */
    static void untilTheyTick(ServerLevel level, List<net.minecraft.world.level.ChunkPos> chunks) {
        long until = net.minecraft.Util.getMillis() + 10_000;
        while (net.minecraft.Util.getMillis() < until) {
            if (chunks.stream().allMatch(c -> level.isPositionEntityTicking(c.getWorldPosition()))) return;
            if (!level.getChunkSource().pollTask()) java.util.concurrent.locks.LockSupport.parkNanos(100_000L);
        }
    }
```

- [ ] **Step 7: Run the new tests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_run_start:'`
Expected: `All 3 required tests passed :)`.

- [ ] **Step 8: Mutation check**

In `TrialRuns.freeSlot(ArenaKind)` replace `if (r.arena().kind() == kind) used.add(r.slot());` by `used.add(r.slot());`; run `./gradlew runGameTestServer -PtestOnly='^b3a_run_start:'`.
Expected: FAIL in `slotsAreCountedPerKind` ("a Zenith run at the colosseum's free slot leaves it free"). Restore; rerun: 3 pass.

- [ ] **Step 9: B2b and the full suite**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_'`, then `./gradlew runGameTestServer`.
Expected: every `b2b_` test passes; `All 1681 required tests passed :)`.

- [ ] **Step 10: runData and the tree**

Run: `./gradlew runData`, then `git status --short`.
Expected: runData changes nothing (the task touches no datagen). The status shows exactly:

```
 M src/main/java/com/celestialascent/test/TrialTestKit.java
 M src/main/java/com/celestialascent/trial/TrialRuns.java
 M src/main/java/com/celestialascent/trial/TrialStart.java
?? src/main/java/com/celestialascent/test/RunStartTests.java
?? src/main/java/com/celestialascent/trial/RunTerms.java
?? src/main/java/com/celestialascent/trial/RushTerms.java
```

- [ ] **Step 11: Encodings check** (header).

- [ ] **Step 12: Commit**

Message file `...\scratchpad\b3a\t03\msg.txt` (UTF-8, LF):

```
B3a Task 3: slots per arena kind, a start with its kind's terms

TrialRuns counts slots per arena kind. TrialStart runs the shared checks
and asks RunTerms for the switch, the kind's own refusals, who goes and
the price; RushTerms are B2b's checks in B2b's order, and the old
signatures start rushes through them.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/trial/RunTerms.java src/main/java/com/celestialascent/trial/RushTerms.java src/main/java/com/celestialascent/trial/TrialRuns.java src/main/java/com/celestialascent/trial/TrialStart.java src/main/java/com/celestialascent/test/TrialTestKit.java src/main/java/com/celestialascent/test/RunStartTests.java && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t03/msg.txt`

---

### Task 4: The run link, either altar, the arena dimensions, and the rush's readers guarded

Decisions B (key, starry night), D1, D4 (the run link), D5 (the altar and dimension checks). Everything a ZENITH run passes through in the shared flow stops assuming a rush: the win pays no Trial rewards and records no best time, the lines name the run by its title, the boss is linked by `rushRun` or by the boss's own `runId` (`RunLinked`), a run's altar may be either altar, and "in the trial dimension" becomes "in an arena dimension".

**Files:**
- Create: `src/main/java/com/celestialascent/trial/RunLinked.java`
- Modify: `src/main/java/com/celestialascent/core/Travel.java` (`ZENITH`, `arenaDimension`, `starryNight`)
- Modify: `src/main/java/com/celestialascent/trial/TrialRun.java` (`title()`)
- Modify: `src/main/java/com/celestialascent/trial/TrialRuns.java` (`runLink`, `runOf(CelestialBoss)`)
- Modify: `src/main/java/com/celestialascent/trial/TrialFlow.java` (`runAltar`, `runLine`, `returnToAltar`, `deliverOwed`, `spawnBoss`, `onBossDeath`, `win`, `fail`, `abort`, `beacon`, `dropTheGone`)
- Modify: `src/main/java/com/celestialascent/trial/TrialEvents.java` (`onJoin`, `onDeath`, `rescueUndoneDeaths`, `onRespawnPosition`, `welcome`, `buildingRefused`)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java`, `src/main/java/com/celestialascent/datagen/LangGenDe.java` (new method `zenith()`)
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (`K_ZENITH_WIN_GUARD`, `ascensionAltar`, `zenithRun`)
- Test: `src/main/java/com/celestialascent/test/RunLinkTests.java`
- Generated: `src/generated/resources/assets/celestialascent/lang/en_us.json`, `de_de.json`

- [ ] **Step 1: Write the failing tests**

In `TrialTestKit.java` extend the B3a grid line to `static final int K_RUSH_TERMS = 33, K_ZENITH_WIN_GUARD = 34;` and add after `altar(GameTestHelper)`:

```java
    /** An Ascension Altar on the test's floor at helper (8, 2, 8); its global position (B3a: a ZENITH run's altar). */
    static GlobalPos ascensionAltar(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 8);
        h.setBlock(rel, Abyss.ASCENSION_ALTAR.get().defaultBlockState());
        return GlobalPos.of(h.getLevel().dimension(), h.absolutePos(rel));
    }

    /**
     * A ZENITH run at slot 0 of test {@code k}'s grid in the test overworld, added as TrialStart adds one, without its
     * template (a test that needs the throne places it: ZenithArena.place); its chunks forced and ticking, its ground held,
     * the players on its arrival spots (the first is the starter), ARRIVING until now + the timings' arrival; taken away
     * when the test ends.
     */
    static TrialRun zenithRun(GameTestHelper h, int k, GlobalPos altar, AscensionTier tier, TrialTimings timings, List<ItemStack> paid,
                              ServerPlayer... players) {
        ServerLevel level = h.getLevel();
        RunArena arena = new RunArena(ArenaKind.ZENITH, level.dimension(), 0, grid(k).centre(0));
        List<UUID> roster = Arrays.stream(players).map(Entity::getUUID).toList();
        TrialRun run = new TrialRun(UUID.randomUUID(), altar, arena, TrialRun.Kind.ZENITH, null, tier, timings, players[0].getUUID(), paid, roster,
                level.getGameTime() + timings.arrival());
        h.assertTrue(TrialRuns.get(level.getServer()).add(run), "the Zenith run is added (no other run at its altar)");
        arena.force(level, true);
        held(h, run);
        for (int i = 0; i < players.length; i++) Travel.teleport(players[i], level, arena.arrival(i), arena.arrivalYaw(i), 0f);
        return run;
    }
```

with the imports `com.celestialascent.abyss.Abyss`, `com.celestialascent.core.Travel`, `com.celestialascent.trial.ArenaKind`, `java.util.Arrays` (add only those the file does not import yet).

Create `src/main/java/com/celestialascent/test/RunLinkTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.Travel;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.ArenaKind;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.RunArena;
import com.celestialascent.trial.TrialFlow;
import com.celestialascent.trial.TrialItems;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** B3a decisions B, D1, D4, D5: the arena dimensions, either altar, the run link, and a ZENITH run through the shared flow without a rush. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class RunLinkTests {
    private RunLinkTests() {}

    static final String LINKS = "b3a_run_links";

    /** The Zenith is an arena dimension under the starry night, as the Trial is; the overworld is neither. */
    @GameTest(template = CoreTests.FLOOR, batch = LINKS)
    public static void zenithIsAnArenaDimension(GameTestHelper h) {
        CoreTests.eq(h, CelestialAscent.MODID + ":zenith", Travel.ZENITH.location().toString(), "the key");
        h.assertTrue(Travel.arenaDimension(Travel.TRIAL) && Travel.arenaDimension(Travel.ZENITH), "both arena dimensions");
        h.assertFalse(Travel.arenaDimension(Level.OVERWORLD) || Travel.arenaDimension(Travel.FALLEN_STARS), "no other");
        h.assertTrue(Travel.starryNight(Travel.ZENITH) && Travel.starryNight(Travel.TRIAL) && Travel.starryNight(Travel.FALLEN_STARS), "starry");
        h.assertFalse(Travel.starryNight(Level.OVERWORLD), "not the overworld");
        h.succeed();
    }

    /** A run's altar is a Trial Altar or the Ascension Altar: a return stands beside either; with neither, the respawn point. */
    @GameTest(template = CoreTests.FLOOR, batch = LINKS)
    public static void eitherAltarIsARunAltar(GameTestHelper h) {
        h.assertTrue(TrialFlow.runAltar(TrialItems.TRIAL_ALTAR.get().defaultBlockState()), "a Trial Altar");
        h.assertTrue(TrialFlow.runAltar(Abyss.ASCENSION_ALTAR.get().defaultBlockState()), "the Ascension Altar");
        h.assertFalse(TrialFlow.runAltar(Blocks.STONE.defaultBlockState()), "not stone");
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(2.5, 2, 2.5));
        h.assertTrue(TrialFlow.returnToAltar(p, altar), "brought beside the Ascension Altar");
        h.assertTrue(p.position().distanceTo(Vec3.atBottomCenterOf(altar.pos())) < 1.6, "beside it: " + p.position());
        h.setBlock(new BlockPos(8, 2, 8), Blocks.STONE.defaultBlockState());
        h.assertFalse(TrialFlow.returnToAltar(p, altar), "its altar gone: the respawn point");
        h.succeed();
    }

    /** A boss's run is its rushRun; a boss with neither link has none; the store finds the run by the link. */
    @GameTest(template = CoreTests.FLOOR, batch = LINKS)
    public static void theRunLinkIsTheRushRun(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        FrostTitan boss = Titans.FROST_TITAN.get().create(level);
        h.assertTrue(boss != null, "a boss to link");
        CoreTests.eq(h, null, TrialRuns.runLink(boss), "no link");
        UUID id = UUID.randomUUID();
        boss.setRushRun(id);
        CoreTests.eq(h, id, TrialRuns.runLink(boss), "its rush's run");
        TrialRuns runs = TrialRuns.get(level.getServer());
        CoreTests.eq(h, null, runs.runOf(boss), "a run the store does not hold");
        TrialRun run = new TrialRun(id, GlobalPos.of(TrialTestKit.NOWHERE, new BlockPos(-10, 0, 0)), TrialTestKit.NOWHERE, TrialRuns.SLOTS - 2,
                BlockPos.ZERO, Rush.STARS, AscensionTier.I, TrialTimings.FAST, UUID.randomUUID(), List.of(), List.of(), 0);
        h.assertTrue(runs.add(run), "the run is added");
        try { // the same tick: the flow never steps it
            h.assertTrue(runs.runOf(boss) == run, "the store finds it by the link");
        } finally {
            runs.remove(run);
        }
        h.succeed();
    }

    /**
     * A ZENITH run won through the flow pays no Trial rewards and sends no rush line; what it paid stays spent; after its
     * return time its player stands beside the Ascension Altar. (Until Task 6 registers the First Ascendant he is "a boss
     * no longer registered", counted as beaten at once; from Task 6 on he spawns and the kit kills him as he comes.)
     */
    @GameTest(template = CoreTests.FLOOR, batch = LINKS, timeoutTicks = 300)
    public static void aZenithRunWinsWithoutTrialRewards(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialRun run = TrialTestKit.zenithRun(h, TrialTestKit.K_ZENITH_WIN_GUARD, altar, AscensionTier.I, TrialTimings.FAST,
                List.of(new ItemStack(Items.DIAMOND)), p);
        TrialTestKit.killBossesAsTheyCome(h, run);
        boolean[] returning = {false};
        h.onEachTick(() -> returning[0] |= run.phase() == TrialRun.Phase.RETURNING);
        h.succeedWhen(() -> {
            h.assertTrue(TrialRuns.get(h.getLevel().getServer()).byId(run.id()) == null, "the run is over");
            h.assertTrue(returning[0], "it was won (RETURNING)");
            h.assertFalse(Bosses2Tests.received(p, "trial.celestialascent.won"), "no rush line");
            h.assertFalse(Bosses2Tests.received(p, "trial.celestialascent.record"), "no best time");
            CoreTests.eq(h, 0, p.getInventory().countItem(Items.DIAMOND), "what it paid stays spent: a win is no refund");
            CoreTests.eq(h, List.of(), com.celestialascent.trial.PendingItems.get(h.getLevel().getServer()).of(p.getUUID()),
                    "and nothing owed back (a refund still owed would not show in the inventory)");
            h.assertTrue(p.level() == h.getLevel() && p.position().distanceTo(Vec3.atBottomCenterOf(altar.pos())) < 1.6,
                    "sent home beside the Ascension Altar: " + p.position());
        });
    }

    /** A ZENITH run fails and is called off with the Zenith's lines (its title, no rush); the call-off refunds what it paid. */
    @GameTest(template = CoreTests.FLOOR, batch = LINKS)
    public static void aZenithRunFailsAndAbortsWithoutARush(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialRuns runs = TrialRuns.get(server);
        TrialRun lost = zenithNowhere(-11, p, Items.GOLD_INGOT);
        TrialRun off = zenithNowhere(-12, p, Items.EMERALD);
        h.assertTrue(runs.add(lost), "the first run is added");
        TrialFlow.fail(server, lost);
        h.assertTrue(runs.byId(lost.id()) == null, "the failed run is over");
        h.assertTrue(Bosses2Tests.received(p, "zenith.celestialascent.failed"), "the Zenith's failure line");
        h.assertFalse(Bosses2Tests.received(p, "trial.celestialascent.failed"), "not the Trial's");
        h.assertTrue(runs.add(off), "the second run is added");
        TrialFlow.abortNow(server, off);
        h.assertTrue(runs.byId(off.id()) == null, "the called-off run is over");
        h.assertTrue(Bosses2Tests.received(p, "zenith.celestialascent.aborted"), "the Zenith's call-off line");
        CoreTests.eq(h, 1, p.getInventory().countItem(Items.EMERALD), "the call-off refunds what it paid");
        CoreTests.eq(h, 0, p.getInventory().countItem(Items.GOLD_INGOT), "the failure keeps it spent");
        h.succeed();
    }

    /** A ZENITH run in a level no server has (no arena, no flow step before its end), with this player and one item paid. */
    private static TrialRun zenithNowhere(int altarX, ServerPlayer p, net.minecraft.world.item.Item paid) {
        return new TrialRun(UUID.randomUUID(), GlobalPos.of(TrialTestKit.NOWHERE, new BlockPos(altarX, 0, 0)),
                new RunArena(ArenaKind.ZENITH, TrialTestKit.NOWHERE, 0, BlockPos.ZERO), TrialRun.Kind.ZENITH, null, AscensionTier.I,
                TrialTimings.FAST, p.getUUID(), List.of(new ItemStack(paid)), List.of(p.getUUID()), 0);
    }
}
```

- [ ] **Step 2: Run the tests to see them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_run_links:'`
Expected: compilation fails, `cannot find symbol` for `Travel.ZENITH`, `Travel.arenaDimension`, `TrialFlow.runAltar`, `TrialRuns.runLink`.

- [ ] **Step 3: `Travel`**

In `src/main/java/com/celestialascent/core/Travel.java`, after `TRIAL` add:

```java
    /** The Zenith's dimension (B3a): the starry void above everything where each ascent places its throne (zenith.ZenithArena). */
    public static final ResourceKey<Level> ZENITH = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "zenith"));

    /**
     * Whether a dimension holds only run arenas, the Trial's and the Zenith's (B3a decision D5): no building there, a player
     * in no run there goes to their respawn point, owed items wait until they are out of it.
     */
    public static boolean arenaDimension(ResourceKey<Level> dimension) {
        return TRIAL.equals(dimension) || ZENITH.equals(dimension);
    }
```

and make `starryNight` read `return FALLEN_STARS.equals(dimension) || TRIAL.equals(dimension) || ZENITH.equals(dimension);` with its javadoc "the Fallen Stars, the Trial (B2b decision A6) and the Zenith (B3a decision B)".

- [ ] **Step 4: `RunLinked`, the run's title, the run link**

Create `src/main/java/com/celestialascent/trial/RunLinked.java`:

```java
package com.celestialascent.trial;

import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * A boss linked to its run by its own field, not by CelestialBoss.rushRun (B3a decisions D4, E9): rushRun is also the
 * rush's no-loot, no-records flag, and the First Ascendant in a ZENITH run keeps his loot and records. The boss saves it.
 * {@link TrialRuns#runLink} answers for both links.
 */
public interface RunLinked {
    @Nullable UUID runId();

    void setRunId(@Nullable UUID run);
}
```

In `TrialRun.java` add (with the imports `net.minecraft.network.chat.Component`, `net.minecraft.network.chat.MutableComponent` if missing):

```java
    /** What the run's lines call it: the rush's title, or the Zenith's boss by name. */
    public MutableComponent title() {
        return kind == Kind.ZENITH ? Component.translatable("entity." + ZENITH_BOSS.getNamespace() + "." + ZENITH_BOSS.getPath()) : rush.title();
    }
```

In `TrialRuns.java` add (import `com.celestialascent.boss.CelestialBoss`):

```java
    /** The id of the run a boss belongs to: its rush's (CelestialBoss.rushRun) or its own link (RunLinked), or null (B3a decision D4). */
    public static @Nullable UUID runLink(CelestialBoss boss) {
        if (boss.rushRun() != null) return boss.rushRun();
        return boss instanceof RunLinked linked ? linked.runId() : null;
    }

    /** The run this store holds for a boss's link ({@link #runLink}), or null. B3b's Great Rush asks it for the First Ascendant too. */
    public @Nullable TrialRun runOf(CelestialBoss boss) {
        return byId(runLink(boss));
    }
```

- [ ] **Step 5: `TrialFlow`**

In `src/main/java/com/celestialascent/trial/TrialFlow.java` (import `com.celestialascent.abyss.Abyss`, `net.minecraft.network.chat.MutableComponent`, `net.minecraft.world.level.block.state.BlockState` if missing):

1. Add:

```java
    /**
     * Whether a block is a run's altar: a Trial Altar or the Ascension Altar (B3a decision D5). Either is accepted where
     * only the altar's position is known (the death stash, the pending returns), not the run's kind.
     */
    public static boolean runAltar(BlockState s) {
        return s.getBlock() instanceof TrialAltarBlock || s.is(Abyss.ASCENSION_ALTAR.get());
    }

    /** A line of the run's kind, with the run's title: {@code trial.celestialascent.<what>} for a rush, {@code zenith.celestialascent.<what>} for an ascent. */
    static MutableComponent runLine(TrialRun run, String what) {
        String prefix = run.kind() == TrialRun.Kind.ZENITH ? "zenith.celestialascent." : "trial.celestialascent.";
        return Component.translatable(prefix + what, run.title());
    }
```

2. `returnToAltar`: `level.getBlockState(altar.pos()).getBlock() instanceof TrialAltarBlock` becomes `runAltar(level.getBlockState(altar.pos()))`; javadoc "beside the run's altar while it stands (a Trial Altar or the Ascension Altar: runAltar)".
3. `deliverOwed` and `beacon`: `Travel.TRIAL.equals(p.level().dimension())` becomes `Travel.arenaDimension(p.level().dimension())`.
4. `beacon`: `Component.translatable("trial.celestialascent.beacon.left")` becomes `runLine(run, "beacon.left")`, `Component.translatable("trial.celestialascent.beacon.confirm")` becomes `runLine(run, "beacon.confirm")`.
5. `dropTheGone`: `Component.translatable("trial.celestialascent.left_arena")` becomes `runLine(run, "left_arena")`.
6. `fail`: `Component.translatable("trial.celestialascent.failed", run.rush().title())` becomes `runLine(run, "failed")`.
7. `abort`: `Component.translatable("trial.celestialascent.aborted", run.rush().title())` becomes `runLine(run, "aborted")`.
8. `win`: after `List<ServerPlayer> winners = online(server, run.winners());` insert

```java
        if (run.kind() == TrialRun.Kind.ZENITH) { // no Trial rewards, no best times (decision D1): his loot came with his death (decision H)
            for (ServerPlayer p : winners) deliverSafely(p, run);
            return;
        }
```

and add to the javadoc: "A ZENITH run (B3a decision D1) only goes to RETURNING, the arena swept: his loot was handed out at his death."
9. `spawnBoss`: replace `boss.setRushRun(run.id());` by

```java
        if (run.kind() == TrialRun.Kind.ZENITH && boss instanceof RunLinked linked) linked.setRunId(run.id()); // his own link, no rush flag (decision D4)
        else boss.setRushRun(run.id());
```

10. `onBossDeath`: `runs.byId(boss.rushRun())` becomes `runs.runOf(boss)`; javadoc "A run's boss died (by either link, TrialRuns.runLink)".

- [ ] **Step 6: `TrialEvents`**

In `src/main/java/com/celestialascent/trial/TrialEvents.java`:

1. `onJoin`: replace the first two lines of the body by

```java
        if (!(e.getLevel() instanceof ServerLevel level) || !(e.getEntity() instanceof CelestialBoss boss) || boss.minorBoss()) return;
        UUID link = TrialRuns.runLink(boss);
        if (link == null) return;
        TrialRun run = TrialRuns.get(level.getServer()).byId(link);
```

and in its javadoc "A rush boss joining" becomes "A run's boss (by either link, TrialRuns.runLink) joining".
2. `onDeath`: `if (e.getEntity() instanceof CelestialBoss boss && boss.inRush())` becomes `if (e.getEntity() instanceof CelestialBoss boss && TrialRuns.runLink(boss) != null)`.
3. `rescueUndoneDeaths`, `welcome`: `Travel.TRIAL.equals(p.level().dimension())` becomes `Travel.arenaDimension(p.level().dimension())`.
4. `buildingRefused`: `if (Travel.TRIAL.equals(l.dimension())) return true;` becomes `if (Travel.arenaDimension(l.dimension())) return true;`; javadoc "in the trial or Zenith dimension".
5. `onRespawnPosition`: `!(level.getBlockState(altar.get().pos()).getBlock() instanceof TrialAltarBlock)` becomes `!TrialFlow.runAltar(level.getBlockState(altar.get().pos()))`.

Import `java.util.UUID` if missing.

- [ ] **Step 7: The Zenith's lines (EN/DE)**

In `LangGen.java` add after `trial();` in `addTranslations` the call `zenith();` and after the method `trial()`:

```java
    /** B3a: the Zenith (the First Ascendant's ascent). Its run's lines; Tasks 7 to 9 and 22 add the rest. */
    private void zenith() {
        add("zenith.celestialascent.failed", "The ascent failed (%s): nobody is left on the Zenith, and its costs are spent.");
        add("zenith.celestialascent.aborted", "The ascent (%s) was called off: it could not go on.");
        add("zenith.celestialascent.left_arena", "You left the Zenith's throne: you are out of the ascent.");
        add("zenith.celestialascent.beacon.confirm", "Use the beacon again to give up the ascent.");
        add("zenith.celestialascent.beacon.left", "You left the ascent.");
    }
```

In `LangGenDe.java` add after `trial();` the call `zenith();` and after its method `trial()`:

```java
    /** B3a: der Zenit (der Aufstieg zum Ersten Aufgestiegenen). */
    private static void zenith() {
        de("zenith.celestialascent.failed", "Der Aufstieg ist gescheitert (%s): Niemand ist mehr auf dem Zenit, und seine Kosten sind verbraucht.");
        de("zenith.celestialascent.aborted", "Der Aufstieg (%s) wurde abgebrochen: Er konnte nicht weitergehen.");
        de("zenith.celestialascent.left_arena", "Du hast den Thron des Zenits verlassen: Du bist aus dem Aufstieg ausgeschieden.");
        de("zenith.celestialascent.beacon.confirm", "Benutze das Feuer noch einmal, um den Aufstieg aufzugeben.");
        de("zenith.celestialascent.beacon.left", "Du hast den Aufstieg verlassen.");
    }
```

(The lines without `%s` get the title as an unused argument: `Component.translatable` ignores it.)

- [ ] **Step 8: Run the new tests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_run_links:'`
Expected: `All 5 required tests passed :)`.

- [ ] **Step 9: Mutation check**

In `TrialFlow.runAltar` replace `|| s.is(Abyss.ASCENSION_ALTAR.get())` by nothing (`return s.getBlock() instanceof TrialAltarBlock;`); run `./gradlew runGameTestServer -PtestOnly='^b3a_run_links:'`.
Expected: FAIL in `eitherAltarIsARunAltar` ("the Ascension Altar") and `aZenithRunWinsWithoutTrialRewards` ("sent home beside the Ascension Altar"). Restore; rerun: 5 pass.

(No mutation of the ZENITH branch in `win`: without it, `TrialRecords.key` throws a NullPointerException on the null rush outside `paySafely`, uncaught in the server tick, and the GameTest server stops with a crash report instead of failing a test. The mutation above already proves the batch.)

- [ ] **Step 10: Datagen**

Run: `./gradlew runData`, then `git status --short`.
Expected besides this task's sources: ` M src/generated/resources/assets/celestialascent/lang/de_de.json` and ` M src/generated/resources/assets/celestialascent/lang/en_us.json`, nothing else.

- [ ] **Step 11: B2b and the full suite**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_'`, then `./gradlew runGameTestServer`.
Expected: every `b2b_` test passes; `All 1686 required tests passed :)`.

- [ ] **Step 12: Encodings check** (header).

- [ ] **Step 13: Commit**

Message file `...\scratchpad\b3a\t04\msg.txt` (UTF-8, LF):

```
B3a Task 4: the run link, either altar, arena dimensions, rush guards

A run's boss is linked by rushRun or its own RunLinked id; a run's altar
is a Trial Altar or the Ascension Altar; the Zenith joins the Trial as an
arena dimension under the starry night. A ZENITH run wins without Trial
rewards or best times and its lines name it by its title.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/trial/RunLinked.java src/main/java/com/celestialascent/core/Travel.java src/main/java/com/celestialascent/trial/TrialRun.java src/main/java/com/celestialascent/trial/TrialRuns.java src/main/java/com/celestialascent/trial/TrialFlow.java src/main/java/com/celestialascent/trial/TrialEvents.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/main/java/com/celestialascent/test/TrialTestKit.java src/main/java/com/celestialascent/test/RunLinkTests.java src/generated/resources/assets/celestialascent/lang/en_us.json src/generated/resources/assets/celestialascent/lang/de_de.json && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t04/msg.txt`

---

## Phase C: the Zenith's world

### Task 5: The dimension, the blocks and the throne template

Decisions B and C. The Zenith's dimension files, the four arena blocks (with textures, models, tags and loot), the realm enum, the throne template from a generator that shares its numbers with `ZenithArena`, and one pure function `ZenithArena.island` that a test compares with the placed template.

**Files:**
- Modify: `tools/make_dimensions.py` (new `zenith()`, called in `__main__`)
- Create: `tools/make_zenith_arena.py`
- Create: `tools/art/gen_zenith.py`
- Create: `src/main/java/com/celestialascent/zenith/Realm.java`
- Create: `src/main/java/com/celestialascent/zenith/ZenithLampBlock.java`
- Create: `src/main/java/com/celestialascent/zenith/ZenithBlocks.java`
- Modify: `src/main/java/com/celestialascent/zenith/ZenithArena.java` (islands, gates, lamps, dais, throne)
- Modify: `src/main/java/com/celestialascent/CelestialAscent.java` (`ZenithBlocks.init()`)
- Modify: `src/main/java/com/celestialascent/datagen/BlockStateGen.java` (the lamp's states), `BlockTagGen.java` (pickaxe, natural ground)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java`, `LangGenDe.java` (`zenith()`: the block names)
- Modify: `src/main/java/com/celestialascent/test/EmcTests.java` (`NO_EMC`)
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (`K_ZENITH_TEMPLATE`, `zenithArena`)
- Create: `src/main/resources/assets/celestialascent/models/block/zenith_stone.json`, `zenith_seam_stone.json`, `zenith_bricks.json`
- Generated by the scripts: `src/main/resources/data/celestialascent/dimension/zenith.json`, `dimension_type/zenith.json`, `worldgen/biome/zenith.json`, `structure/zenith/throne.nbt`, `src/main/resources/assets/celestialascent/textures/block/zenith_stone.png`, `zenith_seam_stone.png`, `zenith_bricks.png`, `zenith_lamp_<realm>.png` and `zenith_lamp_<realm>_on.png` for the four realms
- Test: `src/main/java/com/celestialascent/test/ZenithWorldTests.java`

- [ ] **Step 1: Write the failing tests**

In `TrialTestKit.java` extend the B3a grid line to `static final int K_RUSH_TERMS = 33, K_ZENITH_WIN_GUARD = 34, K_ZENITH_TEMPLATE = 35;` and add after `arena(GameTestHelper, int)`:

```java
    /**
     * The Zenith's throne at slot 0 of test {@code k}'s grid (B3a), force-loaded and ticking, held as the test's ground and
     * taken away when the test ends. Returns its centre C. The floor's top under C is checked to be Zenith Stone.
     */
    static BlockPos zenithArena(GameTestHelper h, int k) {
        BlockPos c = grid(k).centre(0);
        ServerLevel level = h.getLevel();
        h.assertTrue(ZenithArena.place(level, c), "the throne's template placed");
        ZenithArena.force(level, c, true);
        untilTheyTick(level, ZenithArena.chunks(c)); // exactly the forced chunks (Task 3)
        FailedTestCleanup.holdGround(h, ZenithArena.box(c));
        RunArena arena = new RunArena(ArenaKind.ZENITH, level.dimension(), 0, c);
        afterTest(h, () -> clearArena(level, arena));
        h.assertTrue(level.getBlockState(c.below()).is(ZenithBlocks.ZENITH_STONE.get()), "the floor's top under C is Zenith Stone, not "
                + level.getBlockState(c.below()));
        return c;
    }
```

(imports `com.celestialascent.zenith.ZenithArena`, `com.celestialascent.zenith.ZenithBlocks`).

Create `src/main/java/com/celestialascent/test/ZenithWorldTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.core.Travel;
import com.celestialascent.trial.TrialItems;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithBlocks;
import com.celestialascent.zenith.ZenithLampBlock;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;

/** B3a decisions B and C: the Zenith's dimension files, its blocks, the throne's geometry, and the template placed against it. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ZenithWorldTests {
    private ZenithWorldTests() {}

    static final String WORLD = "b3a_zenith_world";

    private static JsonObject data(GameTestHelper h, String path) {
        var res = h.getLevel().getServer().getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, path));
        h.assertTrue(res.isPresent(), path + " exists (run tools/make_dimensions.py)");
        try (var reader = res.get().openAsReader()) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Decision B: the trial's settings under the Zenith's own keys: a void, a fixed night, the Fallen Stars' sky, no beds or anchors. */
    @GameTest(template = CoreTests.FLOOR, batch = WORLD)
    public static void zenithDimensionFiles(GameTestHelper h) {
        JsonObject type = data(h, "dimension_type/zenith.json");
        CoreTests.eq(h, 18000L, type.get("fixed_time").getAsLong(), "a fixed night");
        CoreTests.eq(h, Travel.FALLEN_STARS.location().toString(), type.get("effects").getAsString(), "the Fallen Stars' sky");
        CoreTests.eq(h, 0.4, type.get("ambient_light").getAsDouble(), "readable without torches");
        h.assertFalse(type.get("bed_works").getAsBoolean() || type.get("respawn_anchor_works").getAsBoolean() || type.get("has_raids").getAsBoolean(),
                "no beds, anchors or raids");
        CoreTests.eq(h, 0, type.get("min_y").getAsInt(), "min_y");
        CoreTests.eq(h, 256, type.get("height").getAsInt(), "height");
        JsonObject dim = data(h, "dimension/zenith.json");
        CoreTests.eq(h, "celestialascent:zenith", dim.get("type").getAsString(), "its type");
        JsonObject settings = dim.getAsJsonObject("generator").getAsJsonObject("settings");
        CoreTests.eq(h, "celestialascent:zenith", settings.get("biome").getAsString(), "its biome");
        CoreTests.eq(h, 0, settings.getAsJsonArray("layers").size(), "a void");
        JsonObject biome = data(h, "worldgen/biome/zenith.json");
        h.assertFalse(biome.get("has_precipitation").getAsBoolean(), "no rain or snow");
        for (var e : biome.getAsJsonObject("spawners").entrySet()) CoreTests.eq(h, 0, e.getValue().getAsJsonArray().size(), "no " + e.getKey() + " spawns");
        h.succeed();
    }

    /** Decision C: stone and seam are natural ground, the bricks and the lamp are not; the lamp's light follows its lit state; all breakable. */
    @GameTest(template = CoreTests.FLOOR, batch = WORLD)
    public static void zenithBlocks(GameTestHelper h) {
        BlockState stone = ZenithBlocks.ZENITH_STONE.get().defaultBlockState();
        BlockState seam = ZenithBlocks.ZENITH_SEAM_STONE.get().defaultBlockState();
        BlockState bricks = ZenithBlocks.ZENITH_BRICKS.get().defaultBlockState();
        BlockState lamp = ZenithBlocks.ZENITH_LAMP.get().defaultBlockState();
        h.assertTrue(stone.is(ArenaEdits.NATURAL_GROUND) && seam.is(ArenaEdits.NATURAL_GROUND), "stone and seam are natural ground");
        h.assertFalse(bricks.is(ArenaEdits.NATURAL_GROUND) || lamp.is(ArenaEdits.NATURAL_GROUND), "bricks and lamp are not");
        h.assertFalse(lamp.is(ArenaEdits.PROTECTED), "the lamp is no protected block: the realms light it as an arena edit (decision E8)");
        h.assertFalse(lamp.getValue(ZenithLampBlock.LIT), "a lamp is dark by default");
        CoreTests.eq(h, 4, lamp.getLightEmission(), "a dark lamp glows faintly");
        CoreTests.eq(h, 15, lamp.setValue(ZenithLampBlock.LIT, true).getLightEmission(), "a lit lamp shines");
        for (Realm r : Realm.values()) h.assertTrue(lamp.setValue(ZenithLampBlock.REALM, r).getBlock() == ZenithBlocks.ZENITH_LAMP.get(), "a lamp per realm");
        for (BlockState s : new BlockState[]{stone, seam, bricks, lamp}) {
            CoreTests.eq(h, 2.0f, s.getBlock().defaultDestroyTime(), s + " breaks as the trial's blocks (ArenaEdits refuses unbreakable ones)");
            CoreTests.eq(h, 1200f, s.getBlock().getExplosionResistance(), s + " resists blasts");
            h.assertFalse(s.hasBlockEntity(), s + " has no block entity");
        }
        h.succeed();
    }

    /** Decision C: the islands, the seams between them, the gates' footprints, outside the disc; and the gaps no wider than planned. */
    @GameTest(template = CoreTests.FLOOR, batch = WORLD)
    public static void islandGeometry(GameTestHelper h) {
        CoreTests.eq(h, 0, ZenithArena.island(0, 0), "C is on the central island");
        CoreTests.eq(h, 0, ZenithArena.island(9, 0), "radius 9 still central");
        CoreTests.eq(h, ZenithArena.SEAM, ZenithArena.island(0, 10), "radius 10 on the south axis: a seam");
        CoreTests.eq(h, 1, ZenithArena.island(0, 19), "south (0 degrees) is island 1");
        CoreTests.eq(h, 2, ZenithArena.island(16, 10), "60 degrees towards east is island 2");
        CoreTests.eq(h, 3, ZenithArena.island(16, -10), "120 degrees is island 3");
        CoreTests.eq(h, 4, ZenithArena.island(0, -19), "north (180 degrees) is island 4, the throne's");
        CoreTests.eq(h, 5, ZenithArena.island(-16, -10), "240 degrees is island 5");
        CoreTests.eq(h, 6, ZenithArena.island(-16, 10), "300 degrees is island 6");
        CoreTests.eq(h, 1, ZenithArena.island(0, 27), "the outer island reaches radius 27");
        CoreTests.eq(h, ZenithArena.SEAM, ZenithArena.island(0, 28), "under the south gate's arch: a seam");
        CoreTests.eq(h, ZenithArena.GATE, ZenithArena.island(3, 28), "a gate pillar's footprint");
        CoreTests.eq(h, ZenithArena.GATE, ZenithArena.island(-4, 30), "a gate pillar's footprint at the rim");
        CoreTests.eq(h, ZenithArena.GATE, ZenithArena.island(29, 4), "the east gate");
        CoreTests.eq(h, ZenithArena.GATE, ZenithArena.island(-3, -29), "the north gate");
        CoreTests.eq(h, ZenithArena.GATE, ZenithArena.island(-30, -3), "the west gate");
        CoreTests.eq(h, ZenithArena.SEAM, ZenithArena.island(21, 21), "inside the disc (29.7) between islands: a seam");
        CoreTests.eq(h, ZenithArena.OUTSIDE, ZenithArena.island(22, 22), "radius 31.1: outside");
        CoreTests.eq(h, ZenithArena.OUTSIDE, ZenithArena.island(0, 31), "radius 31: outside");
        int[] counts = new int[7];
        int gates = 0;
        for (int dx = -ZenithArena.HALF; dx <= ZenithArena.HALF; dx++) {
            for (int dz = -ZenithArena.HALF; dz <= ZenithArena.HALF; dz++) {
                int k = ZenithArena.island(dx, dz);
                if (k >= 0) counts[k]++;
                if (k == ZenithArena.GATE) gates++;
            }
        }
        CoreTests.eq(h, 4 * 4 * 3, gates, "four gates of two 2 x 3 pillar footprints");
        CoreTests.eq(h, counts[1], counts[4], "the south and north islands are mirror images (their edge columns at radius 8 on both sides)");
        for (int k : new int[]{3, 5, 6}) CoreTests.eq(h, counts[2], counts[k], "the four slanted islands are mirror images (" + k + ")");
        h.assertTrue(ZenithArena.island(8, -19) == 4 && ZenithArena.island(-8, -19) == 4, "both edge columns of the north island");
        h.assertTrue(counts[0] > counts[1], "the central island is the largest");
        h.succeed();
    }

    /** Decision C: the arrival spots on the south island facing C, the knight's spawn on the dais, the box from the floor - 24 to C + 72. */
    @GameTest(template = CoreTests.FLOOR, batch = WORLD)
    public static void arrivalSpawnAndBox(GameTestHelper h) {
        BlockPos c = new BlockPos(1000, 101, 2000);
        for (int i = 0; i < ZenithArena.ARRIVAL_SPOTS; i++) {
            Vec3 at = ZenithArena.arrival(c, i);
            int dx = Mth.floor(at.x) - c.getX(), dz = Mth.floor(at.z) - c.getZ();
            CoreTests.eq(h, 1, ZenithArena.island(dx, dz), "arrival spot " + i + " stands on the south island");
            CoreTests.eq(h, (double) c.getY(), at.y, "on the floor");
        }
        CoreTests.eq(h, ZenithArena.arrival(c, 0), ZenithArena.arrival(c, ZenithArena.ARRIVAL_SPOTS), "a larger roster shares the spots again");
        h.assertTrue(Math.abs(Mth.wrapDegrees(ZenithArena.arrivalYaw(0) - 180f)) < 0.01f, "the pad's player faces north, the throne ahead");
        Vec3 spawn = ZenithArena.bossSpawn(c);
        CoreTests.eq(h, new Vec3(1000.5, 102, 1979.5), spawn, "on the dais at C + (0, 1, -21)");
        CoreTests.eq(h, 4, ZenithArena.island(0, -21), "the dais lies on the north island");
        h.assertTrue(ZenithArena.inside(c, new Vec3(1000.5, 101 - 25, 2000.5)), "the box reaches the floor (y 100) - 24 (below the rescue line)");
        h.assertFalse(ZenithArena.inside(c, new Vec3(1000.5, 101 - 26, 2000.5)), "not lower");
        h.assertTrue(ZenithArena.inside(c, new Vec3(1000.5 + 40, 120, 2000.5)), "radius 40");
        h.assertFalse(ZenithArena.inside(c, new Vec3(1000.5 + 41, 120, 2000.5)), "not wider");
        h.assertTrue(ZenithArena.inside(c, new Vec3(1000.5, 101 + 72, 2000.5)) && !ZenithArena.inside(c, new Vec3(1000.5, 101 + 73, 2000.5)), "up to C + 72");
        h.succeed();
    }

    /**
     * Decision C: the placed template against ZenithArena: three layers of floor over the disc, the top Zenith Stone on the
     * islands and gates, seam stone on the seams, bricks under it and on the arrival pad; nothing beyond the disc; air over
     * the floor within radius 19 up to C + 56; the dais, the throne, the four gates with their realm's lamp (dark), the beacon.
     */
    @GameTest(template = CoreTests.FLOOR, batch = WORLD, timeoutTicks = 200)
    public static void templateMatchesTheGeometry(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_ZENITH_TEMPLATE);
        Block stone = ZenithBlocks.ZENITH_STONE.get(), seam = ZenithBlocks.ZENITH_SEAM_STONE.get(), bricks = ZenithBlocks.ZENITH_BRICKS.get();
        for (int dx = -ZenithArena.HALF; dx <= ZenithArena.HALF; dx++) {
            for (int dz = -ZenithArena.HALF; dz <= ZenithArena.HALF; dz++) {
                int k = ZenithArena.island(dx, dz);
                BlockPos top = c.offset(dx, -1, dz);
                if (k == ZenithArena.OUTSIDE) {
                    for (int y = -3; y <= -1; y++) h.assertTrue(level.getBlockState(c.offset(dx, y, dz)).isAir(), "nothing outside the disc at " + dx + ", " + dz);
                    continue;
                }
                Block want = ZenithArena.onPad(dx, dz) ? bricks : k == ZenithArena.SEAM ? seam : stone;
                h.assertTrue(level.getBlockState(top).is(want), "the top at " + dx + ", " + dz + " (" + k + ") is " + want + ", not " + level.getBlockState(top));
                h.assertTrue(level.getBlockState(top.below()).is(bricks) && level.getBlockState(top.below(2)).is(bricks), "bricks under " + dx + ", " + dz);
                if (dx * dx + dz * dz <= 19 * 19) {
                    for (int y = 0; y <= ZenithArena.CLEAR; y++) {
                        h.assertTrue(level.getBlockState(c.offset(dx, y, dz)).isAir(), "air over the floor within radius 19 at " + dx + ", " + y + ", " + dz);
                    }
                }
            }
        }
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -24; dz <= -20; dz++) h.assertTrue(level.getBlockState(c.offset(dx, 0, dz)).is(bricks), "the dais at " + dx + ", " + dz);
        }
        h.assertTrue(level.getBlockState(c.offset(ZenithArena.THRONE)).is(Blocks.QUARTZ_STAIRS), "the throne's seat");
        h.assertTrue(level.getBlockState(c.offset(ZenithArena.THRONE).north()).is(bricks), "its back");
        h.assertTrue(level.getBlockState(c.offset(ZenithArena.BOSS_SPAWN)).isAir() && level.getBlockState(c.offset(ZenithArena.BOSS_SPAWN).above()).isAir()
                && level.getBlockState(c.offset(ZenithArena.BOSS_SPAWN).above(2)).isAir(), "room for the knight in front of the throne");
        h.assertTrue(level.getBlockState(c.offset(ZenithArena.BEACON)).is(TrialItems.RETURN_BEACON.get()), "the return beacon");
        for (Realm r : Realm.values()) {
            BlockState lamp = level.getBlockState(c.offset(ZenithArena.lamp(r)));
            h.assertTrue(lamp.is(ZenithBlocks.ZENITH_LAMP.get()) && lamp.getValue(ZenithLampBlock.REALM) == r && !lamp.getValue(ZenithLampBlock.LIT),
                    r + "'s gate carries its dark lamp, not " + lamp);
            for (int t : new int[]{-4, -3, 3, 4}) {
                for (int rad = 28; rad <= 30; rad++) {
                    for (int y = 0; y < ZenithArena.GATE_PILLAR_HEIGHT; y++) {
                        h.assertTrue(level.getBlockState(c.offset(ZenithArena.gateBlock(r, t, y, rad))).is(bricks), r + "'s pillar at " + t + ", " + y + ", " + rad);
                    }
                }
            }
            for (int t = -4; t <= 4; t++) {
                if (t != 0) h.assertTrue(level.getBlockState(c.offset(ZenithArena.gateBlock(r, t, ZenithArena.GATE_PILLAR_HEIGHT, 29))).is(bricks), r + "'s lintel at " + t);
            }
        }
        CoreTests.eq(h, Map.of(Realm.ELEMENTS, Direction.SOUTH, Realm.ENDER, Direction.EAST, Realm.STARS, Direction.NORTH, Realm.VOID, Direction.WEST),
                Map.of(Realm.ELEMENTS, Realm.ELEMENTS.gate(), Realm.ENDER, Realm.ENDER.gate(), Realm.STARS, Realm.STARS.gate(), Realm.VOID, Realm.VOID.gate()),
                "the gates' sides");
        h.succeed();
    }
}
```

In `src/main/java/com/celestialascent/test/EmcTests.java` add `"zenith_stone", "zenith_seam_stone", "zenith_bricks", "zenith_lamp"` to `NO_EMC` after `"rush_trophy"`.

- [ ] **Step 2: Run the tests to see them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_zenith_world:'`
Expected: compilation fails, `cannot find symbol` for `ZenithBlocks`, `Realm`, `ZenithLampBlock`, `ZenithArena.island`.

- [ ] **Step 3: The dimension files**

In `tools/make_dimensions.py` add after `trial()`:

```python
def zenith():
    """B3a: the Zenith's dimension, the trial's settings under its own keys (decision B): a starry void with a fixed night,
    the Fallen Stars' sky, light enough to read the arena, a warm biome without precipitation and no spawners, beds and
    anchors off. Each ascent places its own throne there (zenith/ZenithArena)."""
    dump(os.path.join(ROOT, NS, 'dimension_type', 'zenith.json'), {
        'ultrawarm': False, 'natural': False, 'coordinate_scale': 1.0, 'has_skylight': True, 'has_ceiling': False,
        'ambient_light': 0.4, 'fixed_time': 18000, 'monster_spawn_light_level': 0, 'monster_spawn_block_light_limit': 0,
        'piglin_safe': False, 'bed_works': False, 'respawn_anchor_works': False, 'has_raids': False,
        'logical_height': 256, 'min_y': 0, 'height': 256, 'infiniburn': '#minecraft:infiniburn_end',
        'effects': ns('fallen_stars')})
    dump(os.path.join(ROOT, NS, 'dimension', 'zenith.json'), {
        'type': ns('zenith'),
        'generator': {'type': 'minecraft:flat', 'settings': {
            'biome': ns('zenith'), 'layers': [], 'lakes': False, 'features': False, 'structure_overrides': []}}})
    dump(os.path.join(ROOT, NS, 'worldgen', 'biome', 'zenith.json'), {
        'has_precipitation': False, 'temperature': 0.8, 'downfall': 0.0,
        'effects': {'sky_color': 0x05030F, 'fog_color': 0x140E2E, 'water_color': 0x3F2A8C, 'water_fog_color': 0x1A1040,
                    'particle': {'options': {'type': 'minecraft:end_rod'}, 'probability': 0.0015}},
        'spawners': {k: [] for k in ('monster', 'creature', 'ambient', 'axolotls', 'underground_water_creature',
                                     'water_creature', 'water_ambient', 'misc')},
        'spawn_costs': {}, 'carvers': {}, 'features': [[] for _ in range(11)]})
```

and in `__main__` add `zenith()` after `trial()`.

Run: `cd tools && python make_dimensions.py && cd .. && git status --short src/main/resources/data`
Expected: `dimensions written`; status shows only the three new files `?? src/main/resources/data/celestialascent/dimension/zenith.json`, `?? .../dimension_type/zenith.json`, `?? .../worldgen/biome/zenith.json` (the other dimensions' files rewrite byte-identical; if any other file shows as modified, stop and report).

- [ ] **Step 4: `Realm`, the lamp and the blocks**

Create `src/main/java/com/celestialascent/zenith/Realm.java`:

```java
package com.celestialascent.zenith;

import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;

/**
 * The First Ascendant's four realms (B3a decision E), one per phase in this order, each with its gate on the throne's rim
 * (decision C: south Elements, east Ender, north Stars, west Void), its lamp's colour and its card's key.
 */
public enum Realm implements StringRepresentable {
    ELEMENTS("elements", 0x4FC3F7, Direction.SOUTH),
    ENDER("ender", 0x3DDC97, Direction.EAST),
    STARS("stars", 0xFFF2C0, Direction.NORTH),
    VOID("void", 0x9A5CFF, Direction.WEST);

    private final String key;
    private final int colour;
    private final Direction gate;

    Realm(String key, int colour, Direction gate) {
        this.key = key;
        this.colour = colour;
        this.gate = gate;
    }

    public String key() {
        return key;
    }

    /** The realm's colour (its lamp, its echoes' tint, its gem): 0xRRGGBB. */
    public int colour() {
        return colour;
    }

    /** The side of the rim its gate stands on. */
    public Direction gate() {
        return gate;
    }

    /** The realm of a phase 0 to 3 (the boss's stage index); a later phase keeps the Void's. */
    public static Realm byPhase(int phase) {
        Realm[] all = values();
        return all[Math.max(0, Math.min(all.length - 1, phase))];
    }

    @Override
    public String getSerializedName() {
        return key;
    }
}
```

Create `src/main/java/com/celestialascent/zenith/ZenithLampBlock.java`:

```java
package com.celestialascent.zenith;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** A realm gate's lamp (B3a decision C): its realm's colour, dark (light 4) until its realm is active, then lit (light 15) as a boss edit. */
public class ZenithLampBlock extends Block {
    public static final EnumProperty<Realm> REALM = EnumProperty.create("realm", Realm.class);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    public static final MapCodec<ZenithLampBlock> CODEC = simpleCodec(ZenithLampBlock::new);

    public ZenithLampBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(REALM, Realm.ELEMENTS).setValue(LIT, false));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(REALM, LIT);
    }
}
```

Create `src/main/java/com/celestialascent/zenith/ZenithBlocks.java`:

```java
package com.celestialascent.zenith;

import com.celestialascent.core.Content;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * The Zenith's arena blocks (B3a decision C): breakable as the trial's (the realms edit the floor; ArenaEdits refuses
 * unbreakable blocks), never broken by players there (the no-building rule), dropping themselves, no EMC.
 */
public final class ZenithBlocks {
    private ZenithBlocks() {}

    private static BlockBehaviour.Properties arena(MapColor color) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(2.0f, 1200f).sound(SoundType.DEEPSLATE_BRICKS);
    }

    /** The floor's top on the islands and gates: natural ground, so the realms freeze, flood and crack it. */
    public static final DeferredBlock<Block> ZENITH_STONE = Content.block("zenith_stone", () -> new Block(arena(MapColor.TERRACOTTA_WHITE)));
    /** The floor's top on the seams, a little cracked: where the islands will break apart (B3b). Natural ground too. */
    public static final DeferredBlock<Block> ZENITH_SEAM_STONE = Content.block("zenith_seam_stone", () -> new Block(arena(MapColor.TERRACOTTA_WHITE)));
    public static final DeferredBlock<Block> ZENITH_BRICKS = Content.block("zenith_bricks", () -> new Block(arena(MapColor.TERRACOTTA_YELLOW)));
    public static final DeferredBlock<ZenithLampBlock> ZENITH_LAMP = Content.block("zenith_lamp",
            () -> new ZenithLampBlock(arena(MapColor.GOLD).lightLevel(s -> s.getValue(ZenithLampBlock.LIT) ? 15 : 4)));

    public static void init() {}
}
```

In `CelestialAscent.java` add `com.celestialascent.zenith.ZenithBlocks.init();` after `com.celestialascent.trial.TrialItems.init();`.

- [ ] **Step 5: `ZenithArena`'s islands, gates, dais and throne**

In `src/main/java/com/celestialascent/zenith/ZenithArena.java` add the import `net.minecraft.core.Direction` and, after `ARRIVAL_SPOTS`, these members:

```java
    /** {@link #island}'s answers other than an island index. */
    public static final int SEAM = -1, OUTSIDE = -2, GATE = -3;
    /** The central island's radius; the six outer islands' radius and their centres' distance from C. */
    public static final int CENTRAL_RADIUS = 9, OUTER_RADIUS = 8, OUTER_DISTANCE = 19;
    /** A gate's pillars: 6 high from C.y; the lintel over them at C.y + 6, 9 wide at radial 29; the lamp in its middle. */
    public static final int GATE_PILLAR_HEIGHT = 6;

    /**
     * What the floor column at (dx, dz) from C is (decision C): beyond the disc (radius 30.5) {@link #OUTSIDE}; a gate
     * pillar's footprint {@link #GATE} (not a seam: the gates stay as ruins in B3b); the central island (radius 9) 0; an outer
     * island (radius 8, centred 19 from C at 60 k degrees from south towards east) k + 1, so 1 is south, 4 north (the
     * throne's); any other column of the disc a {@link #SEAM}. tools/make_zenith_arena.py computes the same.
     */
    public static int island(int dx, int dz) {
        int d2 = dx * dx + dz * dz;
        if (d2 > FLOOR_RADIUS * FLOOR_RADIUS) return OUTSIDE;
        if (gateFootprint(dx, dz)) return GATE;
        if (d2 <= CENTRAL_RADIUS * CENTRAL_RADIUS) return 0;
        for (int k = 0; k < 6; k++) {
            double a = Math.toRadians(60 * k);
            double ex = dx - OUTER_DISTANCE * Math.sin(a), ez = dz - OUTER_DISTANCE * Math.cos(a);
            if (ex * ex + ez * ez <= OUTER_RADIUS * OUTER_RADIUS + EDGE) return k + 1;
        }
        return SEAM;
    }

    /**
     * The tolerance on an outer island's edge: a column exactly at radius 8 belongs to it, whatever the last bit of sin and
     * cos say (sin 180 degrees is not 0 in doubles), the same in Java and Python, so both sides agree and the islands are
     * mirror images of each other.
     */
    static final double EDGE = 1e-6;

    /** Whether a column is a gate pillar's footprint: tangential 3 or 4 off the gate's axis, radial 28 to 30, at any of the four gates. */
    public static boolean gateFootprint(int dx, int dz) {
        for (Realm r : Realm.values()) {
            int[] tr = local(r.gate(), dx, dz);
            int t = Math.abs(tr[0]);
            if ((t == 3 || t == 4) && tr[1] >= 28 && tr[1] <= 30) return true;
        }
        return false;
    }

    /** A column's gate-local (tangential, radial) coordinates for the gate on {@code side}. */
    static int[] local(Direction side, int dx, int dz) {
        return switch (side) {
            case SOUTH -> new int[]{dx, dz};
            case EAST -> new int[]{dz, dx};
            case NORTH -> new int[]{dx, -dz};
            case WEST -> new int[]{dz, -dx};
            default -> throw new IllegalArgumentException("no gate on " + side);
        };
    }

    /** The block at gate-local (t, y, r) of a realm's gate, relative to C. */
    public static BlockPos gateBlock(Realm realm, int t, int y, int r) {
        return switch (realm.gate()) {
            case SOUTH -> new BlockPos(t, y, r);
            case EAST -> new BlockPos(r, y, t);
            case NORTH -> new BlockPos(t, y, -r);
            case WEST -> new BlockPos(-r, y, t);
            default -> throw new IllegalArgumentException("no gate on " + realm.gate());
        };
    }

    /** A realm's gate lamp relative to C: the lintel's middle, C.y + 6 at radial 29. */
    public static BlockPos lamp(Realm realm) {
        return gateBlock(realm, 0, GATE_PILLAR_HEIGHT, 29);
    }

    /** Whether a column is the arrival pad's (3 x 3 bricks in the floor's top round C + (0, -1, 20)). */
    public static boolean onPad(int dx, int dz) {
        return Math.abs(dx - ARRIVAL_PAD.getX()) <= 1 && Math.abs(dz - ARRIVAL_PAD.getZ()) <= 1;
    }
```

- [ ] **Step 6: The template generator**

Create `tools/make_zenith_arena.py`:

```python
"""B3a: the Zenith's throne (data/celestialascent/structure/zenith/throne.nbt), placed fresh at every ascent's start
(zenith/ZenithArena.place). Decision C, relative to the arena's centre C (the air block over the floor's middle):
  floor    a disc of radius 30.5, three blocks thick under C. Its top is Zenith Stone on the seven islands and the gates'
           pillar footprints, Zenith Seam Stone on every other column (the seams B3b breaks); the two layers under it
           Zenith Bricks; the arrival pad (3 x 3 bricks) in the top at C + (0, -1, 20)
  islands  the central one radius 9 round C; six outer ones radius 8 centred 19 from C at 0, 60, ... 300 degrees from
           south towards east (index 1 south ... 4 north ... 6)
  gates    four arches on the rim at south (Elements), east (Ender), north (Stars), west (Void): two pillars 2 x 3
           (tangential 3 and 4 off the axis, radial 28 to 30), 6 high, a lintel at C.y + 6 over tangential -4 to 4 at
           radial 29, its middle the realm's Zenith Lamp (dark)
  dais     7 x 5 bricks at C.y, x -3 to 3, z -24 to -20 (the north island); the throne on it at C + (0, 1, -23): a quartz
           stair seat facing south, quartz slab arms, a brick back three high and a gold block crown
  beacon   the Return Beacon at C + (0, 0, 24)
No walls, no barriers, open sky; nothing over the floor within radius 19. Only solid blocks are written (the void is
air); ZenithArena.place clears the disc up to C + 12 first. zenith/ZenithArena's constants match these; the GameTest
b3a_zenith_world:templatematchesthegeometry checks the placed result.
Run from tools: python make_zenith_arena.py
"""
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, 'ruins'))
from tpl import Tpl  # noqa: E402
import checks  # noqa: E402

FLOOR_R = 30.5
HALF = 30              # C's x and z in the template
CY = 3                 # C's y in the template: the floor is y 0 to 2
CLEAR = 56
W = 2 * HALF + 1       # 61
H = CY + CLEAR + 1     # 60
CENTRAL_R, OUTER_R, OUTER_D = 9, 8, 19
SEAM, OUTSIDE, GATE = -1, -2, -3
GATE_H = 6
STONE = 'celestialascent:zenith_stone'
SEAM_STONE = 'celestialascent:zenith_seam_stone'
BRICKS = 'celestialascent:zenith_bricks'
LAMP = 'celestialascent:zenith_lamp'
BEACON = 'celestialascent:return_beacon'
GATES = [('elements', 'south'), ('ender', 'east'), ('stars', 'north'), ('void', 'west')]


def local(side, dx, dz):
    """A column's gate-local (tangential, radial) coordinates, as ZenithArena.local."""
    return {'south': (dx, dz), 'east': (dz, dx), 'north': (dx, -dz), 'west': (dz, -dx)}[side]


def world(side, t, r):
    """The column (dx, dz) at gate-local (t, r), as ZenithArena.gateBlock."""
    return {'south': (t, r), 'east': (r, t), 'north': (t, -r), 'west': (-r, t)}[side]


def gate_footprint(dx, dz):
    for _, side in GATES:
        t, r = local(side, dx, dz)
        if abs(t) in (3, 4) and 28 <= r <= 30:
            return True
    return False


EDGE = 1e-6            # as ZenithArena.EDGE: a column exactly at an outer island's radius belongs to it


def island(dx, dz):
    """As ZenithArena.island: OUTSIDE, GATE, 0 (central), 1 to 6 (outer), else SEAM."""
    d2 = dx * dx + dz * dz
    if d2 > FLOOR_R * FLOOR_R:
        return OUTSIDE
    if gate_footprint(dx, dz):
        return GATE
    if d2 <= CENTRAL_R * CENTRAL_R:
        return 0
    for k in range(6):
        a = math.radians(60 * k)
        ex, ez = dx - OUTER_D * math.sin(a), dz - OUTER_D * math.cos(a)
        if ex * ex + ez * ez <= OUTER_R * OUTER_R + EDGE:
            return k + 1
    return SEAM


def build():
    t = Tpl(W, H, W)
    for dx in range(-HALF, HALF + 1):
        for dz in range(-HALF, HALF + 1):
            k = island(dx, dz)
            if k == OUTSIDE:
                continue
            x, z = dx + HALF, dz + HALF
            t.set(x, 0, z, BRICKS)
            t.set(x, 1, z, BRICKS)
            top = SEAM_STONE if k == SEAM else STONE
            if abs(dx) <= 1 and abs(dz - 20) <= 1:  # the arrival pad
                top = BRICKS
            t.set(x, 2, z, top)
    for dx in range(-3, 4):
        for dz in range(-24, -19):
            t.set(dx + HALF, CY, dz + HALF, BRICKS)
    t.set(HALF, CY + 1, HALF - 23, 'quartz_stairs', facing='north', half='bottom')
    t.set(HALF - 1, CY + 1, HALF - 23, 'quartz_slab', type='bottom')
    t.set(HALF + 1, CY + 1, HALF - 23, 'quartz_slab', type='bottom')
    for y in (1, 2, 3):
        t.set(HALF, CY + y, HALF - 24, BRICKS)
    t.set(HALF, CY + 4, HALF - 24, 'gold_block')
    for realm, side in GATES:
        for tt in (-4, -3, 3, 4):
            for r in (28, 29, 30):
                dx, dz = world(side, tt, r)
                for y in range(GATE_H):
                    t.set(dx + HALF, CY + y, dz + HALF, BRICKS)
        for tt in range(-4, 5):
            dx, dz = world(side, tt, 29)
            if tt == 0:
                t.set(dx + HALF, CY + GATE_H, dz + HALF, LAMP, realm=realm, lit='false')
            else:
                t.set(dx + HALF, CY + GATE_H, dz + HALF, BRICKS)
    t.set(HALF, CY, HALF + 24, BEACON)
    return t


if __name__ == '__main__':
    n = build().write('zenith/throne')
    checks.run()
    print('wrote structure/zenith/throne.nbt:', n, 'blocks')
```

Run: `cd tools && python make_zenith_arena.py`
Expected: `wrote structure/zenith/throne.nbt: <n> blocks` with no check report. Should `checks.run()` report the disc itself (a floating floor is this arena's design; the colosseum stands on its own bottom layer the same way), remove the `checks.run()` call and its import, rerun, and name it in the report.

- [ ] **Step 7: Textures and models**

Create `tools/art/gen_zenith.py`:

```python
"""B3a: the Zenith's textures (deterministic).

Writes (under the mod's assets):
  textures/block/zenith_stone.png             the throne's floor: pale gold-white polished stone, a faint tile seam, two gold flecks
  textures/block/zenith_seam_stone.png        the same stone with a dark crack across it (where the islands will part)
  textures/block/zenith_bricks.png            four courses of pale gold bricks in dark mortar
  textures/block/zenith_lamp_<realm>.png      a gate lamp, dark: its realm's colour dimmed behind a gold frame
  textures/block/zenith_lamp_<realm>_on.png   the same lamp lit: its realm's colour bright, white at the middle
Run from tools/art: python gen_zenith.py
"""
from common import Canvas, mix, tile_noise

PALE = ['#5c5240', '#8a7d5e', '#b4a67e', '#d2c49a', '#e8dcb4', '#f8f0d4']   # dark .. light
GOLD = ['#5a3c0c', '#8a6216', '#b88a24', '#e0b23a', '#f6d674', '#fff2c0']
MORTAR = '#241d12'
REALMS = {'elements': '#4fc3f7', 'ender': '#3ddc97', 'stars': '#fff2c0', 'void': '#9a5cff'}


def zenith_stone(seed=61):
    """Pale polished stone: calm noise between three tones, a darker seam along the top and left edge, its lit bevel, two gold flecks."""
    cv = Canvas()
    n = tile_noise(16, 16, 4, seed=seed, octaves=2)
    for y in range(16):
        for x in range(16):
            v = n[y, x]
            cv.put(x, y, PALE[4] if v > 0.68 else PALE[3] if v > 0.32 else PALE[2])
    for i in range(16):
        cv.put(i, 0, PALE[1])
        cv.put(0, i, PALE[1])
    for i in range(1, 16):
        cv.put(i, 1, PALE[5] if i % 5 else PALE[4])
        cv.put(1, i, PALE[5] if i % 5 else PALE[4])
    cv.put(6, 9, GOLD[4])
    cv.put(12, 5, GOLD[3])
    return cv


def zenith_seam_stone():
    """The stone with a dark crack from the left edge to the right, wandering one pixel, lit on its lower lip."""
    cv = zenith_stone(seed=67)
    ys = [7, 7, 8, 8, 8, 9, 9, 8, 8, 7, 7, 7, 8, 9, 9, 8]
    for x, y in enumerate(ys):
        cv.put(x, y, PALE[0])
        cv.put(x, y + 1, PALE[5])
    return cv


def zenith_bricks():
    """Four courses of bricks, 8 wide and offset by half a brick each course, in dark mortar; each lit on its top and left."""
    cv = Canvas(fill=MORTAR)
    n = tile_noise(16, 16, 8, seed=71)
    for course in range(4):
        y0 = course * 4
        off = 4 if course % 2 else 0
        for b in range(3):
            x0 = b * 8 - off
            for y in range(y0, y0 + 3):
                for xx in range(x0, x0 + 7):
                    x = xx % 16
                    if y == y0 or xx == x0:
                        col = PALE[4]
                    elif y == y0 + 2 or xx == x0 + 6:
                        col = PALE[1]
                    else:
                        col = PALE[3] if n[y, x] > 0.5 else PALE[2]
                    cv.put(x, y, col)
    return cv


def zenith_lamp(realm, lit):
    """A gold frame two pixels wide round a 12-pixel panel of the realm's colour: lit, white at the middle fading to the
    colour; dark, the colour mixed far towards black."""
    colour = REALMS[realm]
    cv = Canvas(fill=GOLD[1])
    for i in range(16):
        cv.put(i, 0, GOLD[3])
        cv.put(0, i, GOLD[3])
        cv.put(i, 15, GOLD[0])
        cv.put(15, i, GOLD[0])
    for y in range(2, 14):
        for x in range(2, 14):
            d = max(abs(x - 7.5), abs(y - 7.5)) / 6.0
            if lit:
                cv.put(x, y, mix('#ffffff', colour, min(1.0, d * 1.3)))
            else:
                cv.put(x, y, mix(colour, '#000000', 0.7 + 0.1 * d))
    return cv


if __name__ == '__main__':
    zenith_stone().save('textures/block/zenith_stone.png')
    zenith_seam_stone().save('textures/block/zenith_seam_stone.png')
    zenith_bricks().save('textures/block/zenith_bricks.png')
    for realm in REALMS:
        zenith_lamp(realm, False).save('textures/block/zenith_lamp_%s.png' % realm)
        zenith_lamp(realm, True).save('textures/block/zenith_lamp_%s_on.png' % realm)
    print('wrote the Zenith textures')
```

Run: `cd tools/art && python gen_zenith.py`
Expected: `wrote the Zenith textures`; 11 new PNGs under `src/main/resources/assets/celestialascent/textures/block/`. Check `mix` accepts two hex strings and a float as `gen_trial.py` uses it; if its signature differs, convert with `common.hexc` first.

Create the three models (LF, no trailing newline difference from the trial's: copy `trial_stone.json`'s form), for example `src/main/resources/assets/celestialascent/models/block/zenith_stone.json`:

```json
{
  "parent": "minecraft:block/cube_all",
  "textures": {
    "all": "celestialascent:block/zenith_stone"
  }
}
```

and the same with `zenith_seam_stone` and `zenith_bricks`.

- [ ] **Step 8: Datagen for the blocks and their names**

In `BlockStateGen.registerStatesAndModels`:
- in the skip check, before `: !ready(name)`, add `: block instanceof com.celestialascent.zenith.ZenithLampBlock ? !ready(null, name + "_elements_on")`;
- before `} else if (block instanceof FacingBlock) {` add:

```java
            } else if (block instanceof com.celestialascent.zenith.ZenithLampBlock) {
                // B3a: one model per realm, dark or lit (a gate's lamp lights with its realm, decision E8); the item shows the Elements' lamp lit
                models().cubeAll(name, modLoc("block/" + name + "_elements_on"));
                getVariantBuilder(block).forAllStates(st -> {
                    String n = name + "_" + st.getValue(com.celestialascent.zenith.ZenithLampBlock.REALM).getSerializedName()
                            + (st.getValue(com.celestialascent.zenith.ZenithLampBlock.LIT) ? "_on" : "");
                    return ConfiguredModel.builder().modelFile(models().cubeAll(n, modLoc("block/" + n))).build();
                });
```

In `BlockTagGen` after line 43 (`NEEDS_DIAMOND_TOOL`) add:

```java
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(com.celestialascent.zenith.ZenithBlocks.ZENITH_STONE.get(), com.celestialascent.zenith.ZenithBlocks.ZENITH_SEAM_STONE.get(),
                com.celestialascent.zenith.ZenithBlocks.ZENITH_BRICKS.get(), com.celestialascent.zenith.ZenithBlocks.ZENITH_LAMP.get()); // B3a
```

and in the `NATURAL_GROUND` line add `, com.celestialascent.zenith.ZenithBlocks.ZENITH_STONE.get(), com.celestialascent.zenith.ZenithBlocks.ZENITH_SEAM_STONE.get()` after `TRIAL_STONE.get()`.

In `LangGen.zenith()` append:

```java
        add("block.celestialascent.zenith_stone", "Zenith Stone");
        add("block.celestialascent.zenith_seam_stone", "Zenith Seam Stone");
        add("block.celestialascent.zenith_bricks", "Zenith Bricks");
        add("block.celestialascent.zenith_lamp", "Zenith Lamp");
```

In `LangGenDe.zenith()` append:

```java
        de("block.celestialascent.zenith_stone", "Zenitstein");
        de("block.celestialascent.zenith_seam_stone", "Zenit-Nahtstein");
        de("block.celestialascent.zenith_bricks", "Zenitziegel");
        de("block.celestialascent.zenith_lamp", "Zenitlampe");
```

Run: `./gradlew runData`, then `git status --short`.
Expected besides this task's sources, scripts, models, textures and data files: in `src/generated/resources/` the new blockstates `zenith_stone.json`, `zenith_seam_stone.json`, `zenith_bricks.json`, `zenith_lamp.json`; the new block models `zenith_lamp.json` and `zenith_lamp_<realm>.json`, `zenith_lamp_<realm>_on.json` (eight); the four new item models; the four new block loot tables; modified `data/minecraft/tags/block/mineable/pickaxe.json`, `data/celestialascent/tags/block/arena_natural_ground.json`, and the two lang files. Nothing else (the EMC file does not change: these blocks have no value).

- [ ] **Step 9: Run the new tests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_zenith_world:'`
Expected: `All 5 required tests passed :)`.

- [ ] **Step 10: Mutation check**

In `make_zenith_arena.py` change `OUTER_D = 19` to `OUTER_D = 18` (only the script), rerun `python make_zenith_arena.py`, run `./gradlew runGameTestServer -PtestOnly='^b3a_zenith_world:templateMatchesTheGeometry$'`.
Expected: FAIL ("the top at ... is ... zenith_stone, not ... zenith_seam_stone" or the reverse). Restore `19`, rerun the script, check `git status --short src/main/resources/data/celestialascent/structure` shows the template as the one from Step 6 (rerun to the same bytes), rerun the test: pass.

- [ ] **Step 11: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1691 required tests passed :)` (the EMC test passes with the four blocks in `NO_EMC`).

- [ ] **Step 12: Encodings check** (header).

- [ ] **Step 13: Commit**

Message file `...\scratchpad\b3a\t05\msg.txt` (UTF-8, LF):

```
B3a Task 5: the Zenith's dimension, its blocks and the throne template

The zenith dimension (the trial's settings), Zenith Stone, Seam Stone,
Bricks and a realm lamp, the realm enum, and the throne template from
make_zenith_arena.py: a disc of seven planned islands, four realm gates,
the dais and throne, the pad and beacon. ZenithArena.island is the one
geometry the generator and a test share.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add tools/make_dimensions.py tools/make_zenith_arena.py tools/art/gen_zenith.py src/main/java/com/celestialascent/zenith src/main/java/com/celestialascent/CelestialAscent.java src/main/java/com/celestialascent/datagen/BlockStateGen.java src/main/java/com/celestialascent/datagen/BlockTagGen.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/main/java/com/celestialascent/test/EmcTests.java src/main/java/com/celestialascent/test/TrialTestKit.java src/main/java/com/celestialascent/test/ZenithWorldTests.java src/main/resources/data/celestialascent/dimension/zenith.json src/main/resources/data/celestialascent/dimension_type/zenith.json src/main/resources/data/celestialascent/worldgen/biome/zenith.json src/main/resources/data/celestialascent/structure/zenith/throne.nbt src/main/resources/assets/celestialascent/models/block/zenith_stone.json src/main/resources/assets/celestialascent/models/block/zenith_seam_stone.json src/main/resources/assets/celestialascent/models/block/zenith_bricks.json src/main/resources/assets/celestialascent/textures/block/zenith_*.png src/generated/resources && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t05/msg.txt`

(`git add src/generated/resources` adds exactly the files Step 8 listed; check `git status --short` shows nothing left over afterwards.)

---

## Phase D: the knight joins the ladder

### Task 6: The First Ascendant's skeleton joins `BOSSES`

Decisions E1, E2, E4d, E4h, E9 (the field), E11 (no growth), E12, F, and A's temporary end. The knight exists as a registered boss with his identity, his five stages, his run link, the temporary end at 40 % and a placeholder model; everything that walks `BossReference.BOSSES` takes him in. He has no attacks yet (Task 10). Every test that assumed ten bosses is kept to its intent (list below, one edit each).

The stage indices, used in every later task: `phase()` 0 = Elements (stage 1), 1 = Ender (stage 2), 2 = Stars (stage 3), 3 = Void (stage 4), 4 = the ascended form (stage 5, B3b; in B3a reaching it ends the fight). His thresholds are 0.85, 0.70, 0.55, 0.40.

**Files:**
- Create: `src/main/java/com/celestialascent/ascendant/Ascendant.java`
- Create: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java`
- Create: `tools/art/bosses/first_ascendant_placeholder.py`
- Modify: `tools/art/gen_zenith.py` (the two item sprites)
- Generated by the scripts: `src/main/resources/assets/celestialascent/geo/entity/first_ascendant.geo.json`, `animations/entity/first_ascendant.animation.json`, `textures/entity/first_ascendant.png`, `textures/entity/first_ascendant_glowmask.png`, `textures/item/zenith_sigil.png`, `textures/item/spark_of_the_first.png`
- Generated by the timings run: `tools/art/timings/first_ascendant.json`
- Modify: `src/main/java/com/celestialascent/CelestialAscent.java` (`Ascendant.init()`)
- Modify: `src/main/java/com/celestialascent/boss/CelestialBoss.java` (`ACCENT` as `Map.ofEntries`, `stagesOf`)
- Modify: `src/main/java/com/celestialascent/client/BossBarOverlay.java` (notches and gems per boss)
- Modify: `src/main/java/com/celestialascent/client/BossRenderer.java` (one-texture constructor)
- Modify: `src/main/java/com/celestialascent/client/ContentClient.java` (his renderer)
- Modify: `src/main/java/com/celestialascent/boss/difficulty/BossReference.java` (`ASCENDANT`, his row; `BOSSES` follows `ROWS`)
- Modify: `src/main/java/com/celestialascent/boss/ascension/OneShotCap.java` (`limit` on the base health; see Step 4)
- Modify: `src/main/java/com/celestialascent/boss/BossDrops.java`, `src/main/java/com/celestialascent/boss/BossSummons.java`
- Modify: `src/main/java/com/celestialascent/progress/Constellations.java` (The Crown)
- Modify: `src/main/java/com/celestialascent/guide/GuideChapters.java` (the constellation list line)
- Modify: `src/main/java/com/celestialascent/trial/Rush.java` (the Great Rush filter)
- Modify: `src/main/java/com/celestialascent/datagen/WeaponTagGen.java`, `RecipeGen.java`, `LangGen.java`, `LangGenDe.java`
- Modify (tests kept to their intent): `BossReferenceTests.java`, `OneShotCapTests.java`, `EarlierMovesTests.java`, `MoreAddsTests.java`, `RageTests.java`, `AscensionItemsTests.java`, `AscensionProgressTests.java`, `JeiDataTests.java`, `GearScoreTests.java`, `GuideTests.java`, `TrialPureTests.java` (all in `src/main/java/com/celestialascent/test/`)
- Test: `src/main/java/com/celestialascent/test/FirstAscendantTests.java` (batch `b3a_skeleton`, 5 tests)

Check first how `BOSSES` is built in `BossReference.java` (codemap_integration §1.0): if it is derived from `ROWS`, appending the row is enough; if it is its own list, append `"first_ascendant"` to it as well. Either way he comes right after `void_sovereign`.

- [ ] **Step 1: Write the failing tests**

Create `src/main/java/com/celestialascent/test/FirstAscendantTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossDrops;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.BossSummons;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.economy.CoinTier;
import com.celestialascent.economy.Economy;
import com.celestialascent.progress.Constellations;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.weapons.Weapons;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** B3a Task 6: the First Ascendant's identity, his stages, the temporary end at 40 %, his run link and The Crown. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class FirstAscendantTests {
    private FirstAscendantTests() {}

    static final String SKELETON = "b3a_skeleton";
    static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "first_ascendant");

    /** Great-circle distance in degrees between two stars given as {azimuth, altitude} in degrees. */
    static double angle(float[] a, float[] b) {
        double az1 = Math.toRadians(a[0]), al1 = Math.toRadians(a[1]), az2 = Math.toRadians(b[0]), al2 = Math.toRadians(b[1]);
        double cos = Math.sin(al1) * Math.sin(al2) + Math.cos(al1) * Math.cos(al2) * Math.cos(az1 - az2);
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, cos))));
    }

    /** He is the ladder's last boss with his provisional row, his drops, his summon, his tag, his colour and The Crown; the Great Rush leaves him out in B3a. */
    @GameTest(template = CoreTests.FLOOR, batch = SKELETON)
    public static void heJoinsTheLadder(GameTestHelper h) {
        List<String> ladder = BossReference.BOSSES;
        CoreTests.eq(h, ladder.size() - 1, ladder.indexOf("first_ascendant"), "the last of the ladder");
        CoreTests.eq(h, ladder.size() - 2, ladder.indexOf("void_sovereign"), "right after the Void Sovereign");
        BossReference.Row row = BossReference.row("first_ascendant");
        h.assertTrue(row != null, "his reference row");
        DifficultyWiringTests.near(h, 22, row.typicalHit(), 1e-9, "typical hit 22 (decision E5)");
        CoreTests.eq(h, 12000, row.targetTicks(), "target length 12 000 ticks, provisional (decision E12)");
        CoreTests.eq(h, "celestialascent:ascendant_chestplate", row.armor().get(1).id(), "the Ascendant set");
        CoreTests.eq(h, "celestialascent:stellar_sword", row.weapons().get(0).id(), "Stellar weapons");

        BossDrops.Entry drops = BossDrops.of(Ascendant.FIRST_ASCENDANT.get()).orElseThrow();
        CoreTests.eq(h, Ascendant.SPARK_OF_THE_FIRST.get(), drops.drops().get(0).item().get().asItem(), "the Spark of the First");
        CoreTests.eq(h, 1, drops.drops().get(0).min(), "one Spark");
        CoreTests.eq(h, 1, drops.drops().get(0).max(), "always one Spark");
        CoreTests.eq(h, Economy.coin(CoinTier.VOID), drops.drops().get(1).item().get().asItem(), "Void Asters");
        CoreTests.eq(h, 2, drops.drops().get(1).min(), "two to three Void Asters");
        CoreTests.eq(h, 3, drops.drops().get(1).max(), "two to three Void Asters");
        h.assertTrue(drops.book() != null, "a book chance as every boss has");

        BossSummons.Summon summon = BossSummons.all().stream().filter(s -> s.type().get() == Ascendant.FIRST_ASCENDANT.get())
                .findFirst().orElseThrow();
        CoreTests.eq(h, List.of(Abyss.ASCENSION_ALTAR.get().asItem(), Ascendant.ZENITH_SIGIL.get()),
                summon.inputs().stream().map(s -> s.get().getItem()).toList(), "the Ascension Altar and a Zenith Sigil");
        CoreTests.eq(h, "jei.celestialascent.where.zenith", summon.whereKey(), "in the Zenith");

        h.assertTrue(Ascendant.FIRST_ASCENDANT.get().is(Weapons.BOSSES), "in the boss tag (Celestial Bane; run runData?)");
        CoreTests.eq(h, 0xF2D58A, CelestialBoss.accentColor("first_ascendant"), "pale gold (decision E4d)");
        CoreTests.eq(h, 0x963CFF, CelestialBoss.accentColor("void_sovereign"), "the ten keep their colours");
        CoreTests.eq(h, 0x7FE6F5, CelestialBoss.accentColor("frost_titan"), "the ten keep their colours");
        h.assertFalse(Rush.GREAT.bosses().contains(ID), "the Great Rush leaves him out in B3a (B3b builds his act)");

        Constellations.Entry crown = Constellations.ALL.stream().filter(c -> c.boss().equals(ID)).findFirst().orElseThrow();
        CoreTests.eq(h, "crown", crown.key(), "The Crown");
        CoreTests.eq(h, Attributes.MAX_HEALTH, crown.attribute(), "maximum health");
        DifficultyWiringTests.near(h, 4, crown.amount(), 1e-9, "+4, two hearts");
        CoreTests.eq(h, AttributeModifier.Operation.ADD_VALUE, crown.op(), "added");
        CoreTests.eq(h, 0xF2D58A, crown.color(), "gold");
        for (Constellations.Entry other : Constellations.ALL) {
            if (other == crown) continue;
            for (float[] a : crown.stars()) {
                for (float[] b : other.stars()) {
                    double d = angle(a, b);
                    h.assertTrue(d >= 5, "The Crown's star " + Arrays.toString(a) + " is " + d + " degrees from " + other.key()
                            + "'s " + Arrays.toString(b) + " (at least 5)");
                }
            }
        }
        h.succeed();
    }

    /** Four thresholds, five stages, his body and colour; the ten keep their two thresholds. */
    @GameTest(template = CoreTests.FLOOR, batch = SKELETON)
    public static void hisStagesAndBar(GameTestHelper h) {
        float[] his = CelestialBoss.stagesOf("first_ascendant");
        CoreTests.eq(h, 4, his.length, "four thresholds, five stages");
        float[] want = {0.85f, 0.70f, 0.55f, 0.40f};
        for (int i = 0; i < 4; i++) DifficultyWiringTests.near(h, want[i], his[i], 1e-6, "threshold " + i);
        h.assertTrue(Arrays.equals(CelestialBoss.STAGES, CelestialBoss.stagesOf("frost_titan")), "the ten keep 66 % and 33 %");
        his[0] = 0.5f;
        DifficultyWiringTests.near(h, 0.85, CelestialBoss.stagesOf("first_ascendant")[0], 1e-6, "a copy: callers cannot change his stages");
        float[] t = CelestialBoss.stagesOf("first_ascendant");
        CoreTests.eq(h, 0, CelestialBoss.phaseFor(0.86f, t), "the Elements above 85 %");
        CoreTests.eq(h, 1, CelestialBoss.phaseFor(0.80f, t), "the Ender below 85 %");
        CoreTests.eq(h, 2, CelestialBoss.phaseFor(0.60f, t), "the Stars below 70 %");
        CoreTests.eq(h, 3, CelestialBoss.phaseFor(0.45f, t), "the Void below 55 %");
        CoreTests.eq(h, 4, CelestialBoss.phaseFor(0.40f, t), "the break at 40 %");

        FirstAscendant k = (FirstAscendant) h.spawn(Ascendant.FIRST_ASCENDANT.get(), new BlockPos(8, 2, 8));
        try {
            k.setNoAi(true);
            DifficultyWiringTests.near(h, 4000, k.getAttributeBaseValue(Attributes.MAX_HEALTH), 1e-9, "base health 4000");
            DifficultyWiringTests.near(h, 4000, k.baseMaxHealth(), 1e-9, "base health 4000");
            DifficultyWiringTests.near(h, 0.9, k.getBbWidth(), 1e-6, "0.9 wide");
            DifficultyWiringTests.near(h, 3.0, k.getBbHeight(), 1e-6, "3 high");
            CoreTests.eq(h, 0xF2D58A, k.stageColor(), "his bar, banner and zones in pale gold");
            CoreTests.eq(h, null, k.ownMinionType(), "no boss minions: his echoes are his own (Task 15)");
            DifficultyWiringTests.near(h, 1, k.stageSize(), 1e-9, "no stage growth (decision E4h)");
            DifficultyWiringTests.near(h, 1, k.stageScale(0), 1e-9, "no stage growth (decision E4h)");
        } finally {
            k.discard();
        }
        h.succeed();
    }

    /** B3a's temporary end: a hit that takes him to 40 % or below kills him with the DEATH scene, credited to its dealer. */
    @GameTest(template = CoreTests.FLOOR, batch = SKELETON, timeoutTicks = 60)
    public static void theBreakEndsTheFight(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5));
        FirstAscendant k = MoreAddsTests.inStage(h, Ascendant.FIRST_ASCENDANT.get(), 3, new BlockPos(8, 2, 8));
        try {
            k.retune(BossTuning.legacy().withPerPlayer(0)); // no safety net to hold the blow back
            k.setHealth(k.getMaxHealth() * 0.60f);
            k.invulnerableTime = 0;
            k.hurt(p.damageSources().playerAttack(p), 1e6f); // the 8 % cap: 60 % to above 50 %
            h.assertFalse(k.isDeadOrDying(), "a hit that stays above 40 % is a hit");
            k.setHealth(k.getMaxHealth() * 0.43f);
            k.invulnerableTime = 0;
            k.hurt(p.damageSources().playerAttack(p), 1e6f); // the 8 % cap: 43 % to below 40 %
            h.assertTrue(k.isDeadOrDying(), "a hit past 40 % kills him (B3a's temporary end); health share "
                    + k.getHealth() / k.getMaxHealth());
            CoreTests.eq(h, BossScene.DEATH, k.scene(), "with the normal DEATH scene");
            CoreTests.eq(h, 3, k.phase(), "no stage 5: no TRANSITION began");
            CoreTests.eq(h, p, k.getKillCredit(), "credited to the player who dealt the blow");
        } finally {
            k.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** Health set below 40 % some other way (a command) ends the fight at his next AI step, without stage 5. */
    @GameTest(template = CoreTests.FLOOR, batch = SKELETON, timeoutTicks = 60)
    public static void aHealthSetBelowTheBreakEndsHimToo(GameTestHelper h) {
        FirstAscendant k = MoreAddsTests.inStage(h, Ascendant.FIRST_ASCENDANT.get(), 3, new BlockPos(8, 2, 8));
        k.setHealth(k.getMaxHealth() * 0.3f);
        k.setNoAi(false);
        h.runAfterDelay(3, () -> {
            h.assertTrue(k.isDeadOrDying(), "his next AI step ends the fight");
            CoreTests.eq(h, BossScene.DEATH, k.scene(), "the DEATH scene, not a TRANSITION");
            CoreTests.eq(h, 3, k.phase(), "never stage 5 (index 4) in B3a");
            k.discard();
            h.succeed();
        });
    }

    /** His run link is his own saved field, not rushRun; a knight whose run is gone is discarded as he joins (decision E9). */
    @GameTest(template = CoreTests.FLOOR, batch = SKELETON, timeoutTicks = 60)
    public static void runIdIsSavedAndAStaleKnightIsDiscarded(GameTestHelper h) {
        UUID id = UUID.randomUUID();
        FirstAscendant k = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        CoreTests.eq(h, null, k.runId(), "a summoned knight has no run");
        CoreTests.eq(h, null, TrialRuns.runLink(k), "and no link");
        k.setRunId(id);
        CoreTests.eq(h, id, TrialRuns.runLink(k), "his own link");
        CoreTests.eq(h, null, k.rushRun(), "not a rush boss: rushRun stays empty");
        h.assertFalse(k.inRush(), "so he keeps his loot and records");
        CompoundTag tag = k.saveWithoutId(new CompoundTag());
        FirstAscendant loaded = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        loaded.load(tag);
        CoreTests.eq(h, id, loaded.runId(), "saved as RunId");
        k.discard();
        loaded.discard();

        FirstAscendant stale = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        stale.setRunId(UUID.randomUUID());
        FirstAscendant free = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        for (FirstAscendant f : List.of(stale, free)) {
            Vec3 at = h.absoluteVec(new Vec3(f == stale ? 5.5 : 11.5, 2, 8.5));
            f.moveTo(at.x, at.y, at.z, 0, 0);
            f.setNoAi(true);
            h.getLevel().addFreshEntity(f);
        }
        h.runAfterDelay(3, () -> {
            h.assertTrue(stale.isRemoved(), "a knight whose run is gone is discarded on join");
            h.assertFalse(free.isRemoved(), "a summoned knight fights anywhere");
            free.discard();
            h.succeed();
        });
    }
}
```

`MoreAddsTests.inStage` loads the stage with `IntroDone` and no AI (see its javadoc). `k.retune`, `BossTuning.legacy().withPerPlayer(0)` are what `RageTests` uses for the same purpose.

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_skeleton:' 2>&1 | tee <scratch>/t06/red.log | tail -20`
Expected: compilation fails with `package com.celestialascent.ascendant does not exist` (and `cannot find symbol` for `CelestialBoss.stagesOf`).

- [ ] **Step 3: `CelestialBoss`: his colour and per-boss stages**

In `src/main/java/com/celestialascent/boss/CelestialBoss.java`:

1. Replace the `ACCENT` map (its ten values unchanged; `Map.of` takes at most ten pairs, decision E4d):

```java
    private static final java.util.Map<String, Integer> ACCENT = java.util.Map.ofEntries(
            java.util.Map.entry("frost_titan", 0x7FE6F5), java.util.Map.entry("tide_titan", 0x5CA0FF),
            java.util.Map.entry("storm_titan", 0xFFE45C), java.util.Map.entry("magma_titan", 0xFF8228),
            java.util.Map.entry("sentinel_construct", 0xC77DFF), java.util.Map.entry("ender_colossus", 0x8E6BFF),
            java.util.Map.entry("astral_seraph", 0xFFECAA), java.util.Map.entry("nebula_leviathan", 0xC86EFF),
            java.util.Map.entry("sun_herald", 0xFFBE32), java.util.Map.entry("void_sovereign", 0x963CFF),
            java.util.Map.entry("first_ascendant", 0xF2D58A));
```

2. After `phaseThresholds()` add:

```java
    /** The First Ascendant's thresholds (B3a decision E2): the Ender at 85 %, the Stars at 70 %, the Void at 55 %, the break at 40 %. */
    private static final float[] ASCENDANT_STAGES = {0.85f, 0.70f, 0.55f, 0.40f};

    /**
     * A boss's stage thresholds by its id path, also where no instance exists (the boss bar draws its notches and gems from
     * them, B3a decision E4h): {@link #STAGES} for the ten, four for the First Ascendant. A copy each time.
     */
    public static float[] stagesOf(String bossPath) {
        return ("first_ascendant".equals(bossPath) ? ASCENDANT_STAGES : STAGES).clone();
    }
```

In the javadoc of `STAGES`, change "Every boss evolves through three stages" to "Every boss but the First Ascendant ({@link #stagesOf}) evolves through three stages".

- [ ] **Step 4: The reference row and the one-shot cap**

In `src/main/java/com/celestialascent/boss/difficulty/BossReference.java`:

1. Extend the tier constants: `private static final String NETHERITE = "netherite", TITAN = "titan", IMPERIAL = "imperial", STELLAR = "stellar", ASCENDANT = "ascendant";`
2. Append to `ROWS`, after the Void Sovereign's row (put a comma after that row):

```java
            // B3a: provisional (decision E12): the Ascendant set and Stellar weapons, typical hit 22, target 12 000 ticks.
            // B3b measures it. Offense: (11 + 6 set + 3) x 1.6 x 1.25 set; the set's +20 health; armor 6 + 9 + 12 + 6, capped at 30.
            ref("first_ascendant", weapons(STELLAR, null), 5, armor(ASCENDANT), 40.0, 30, 20, BASE_HEALTH + 20, 22.0, 12000));
```

3. If `BOSSES` is its own list, append `"first_ascendant"` after `"void_sovereign"`.

`BossReferenceTests.referenceRowsMatchTheRealItems` computes each number from the items (`BenchGear.equip` applies the set bonuses): **the computed value is the truth**. If it reports drift for `first_ascendant`, put the computed numbers into the row, and if `armorPoints` or `toughness` changed, take his new cap for `OneShotCapTests` (Step 9) from that test's failure message.

**Check first (coordinator's answer 19):** confirm that every existing row in `BossReference.ROWS` has `maxHealth == BASE_HEALTH` (at 1120fb8d all ten pass `BASE_HEALTH`), and say so in the report. Only then change `limit`. If any row differs, leave `limit` unchanged and take the alternative instead (edit `OneShotCapTests.capTakesSixteenAfterTheReferenceArmor`, the `GuideTests` row loop and the Codex cap line for his row), and report that.

In `src/main/java/com/celestialascent/boss/ascension/OneShotCap.java` replace `limit` (the ten rows have exactly `BASE_HEALTH`, so their limits and caps do not change; the Codex promises 16 health, 8 hearts, for every boss, and his set's +20 health would make his 32):

```java
    /**
     * The most a single hit may take after the row's gear: {@link #SHARE} of a full health without set bonuses
     * ({@link BossReference#BASE_HEALTH}), 16 for every row (B2a spec §1: 8 hearts, as the Codex says). The ten rows of B2a
     * have exactly that health; the First Ascendant's reference set adds 20 (B3a), which the cap does not follow.
     */
    public static double limit(BossReference.Row row) {
        return SHARE * BossReference.BASE_HEALTH;
    }
```

(Planner's open question 19: the alternative keeps `limit` as it was and edits `OneShotCapTests.capTakesSixteenAfterTheReferenceArmor`, the `GuideTests` row loop and the Codex cap line for a limit of 32 for him.)

- [ ] **Step 5: The registry and the boss**

Create `src/main/java/com/celestialascent/ascendant/Ascendant.java`:

```java
package com.celestialascent.ascendant;

import com.celestialascent.CelestialAscent;
import com.celestialascent.compat.Emc;
import com.celestialascent.core.CAReg;
import com.celestialascent.core.Content;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.List;

/** B3: the First Ascendant, the Zenith Sigil that opens his ascent and the Spark of the First he drops. */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class Ascendant {
    private Ascendant() {}

    /** The cost of one ascent (spec §1.1): crafted from the four realms' materials, used up at the start. */
    public static final DeferredItem<Item> ZENITH_SIGIL = Content.item("zenith_sigil", () -> new Item(new Item.Properties().rarity(Rarity.RARE)));
    /** His main drop (spec §3.5): the material Evolution 2.0 will use for stage V; collected until then. */
    public static final DeferredItem<Spark> SPARK_OF_THE_FIRST = Content.item("spark_of_the_first",
            () -> new Spark(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));

    public static final DeferredHolder<EntityType<?>, EntityType<FirstAscendant>> FIRST_ASCENDANT = CAReg.ENTITIES.register("first_ascendant",
            () -> EntityType.Builder.of(FirstAscendant::new, MobCategory.MONSTER).sized(0.9f, 3.0f).fireImmune().clientTrackingRange(12)
                    .build("first_ascendant"));

    @SubscribeEvent
    public static void attributes(EntityAttributeCreationEvent e) {
        e.put(FIRST_ASCENDANT.get(), FirstAscendant.attributes().build());
    }

    /** Loads the registry entries (from the mod's constructor) and sets the Spark's EMC above the Trial Star's (decision F). */
    public static void init() {
        Emc.set(SPARK_OF_THE_FIRST, 600_000_000L);
    }

    /** The Spark of the First: one tooltip line on what it is for. */
    public static final class Spark extends Item {
        public Spark(Properties props) {
            super(props);
        }

        @Override
        public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("tooltip.celestialascent.spark_of_the_first").withStyle(ChatFormatting.GRAY));
        }
    }
}
```

The Zenith Sigil gets its EMC from its recipe (decision F); `EmcTests.craftingNeverCreatesEmc` resolves it. If `Emc.set` takes a `Supplier` rather than an `ItemLike` in this codebase, pass what `Abyss.init` passes for `VOID_HEART`.

Create `src/main/java/com/celestialascent/ascendant/FirstAscendant.java`:

```java
package com.celestialascent.ascendant;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossTimings;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.trial.RunLinked;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The First Ascendant (B3 spec §2, B3a decisions E and F), the knight of the Zenith and the ladder's eleventh boss. Five
 * stages: the four realm phases, Elements, Ender, Stars and Void ({@code phase()} 0 to 3), and the ascended form (4, B3b).
 * In B3a the fight ends at the break, 40 % ({@link #ENDS_AT_BREAK}). He is linked to his Zenith run by his own saved
 * {@link #runId()} (decision E9), never by rushRun: he keeps his loot and records. Tasks 10 to 16 give him his kit, his
 * realms and his echoes.
 */
public class FirstAscendant extends CelestialBoss implements RunLinked {
    public static final double BASE_HEALTH = 4000;
    /**
     * B3a's temporary end (decision A): reaching the break kills him instead of starting stage 5's TRANSITION, with the
     * normal DEATH scene and his full loot, credited to the player who dealt the blow. B3b removes this constant and the two
     * places that read it ({@link #finalDamage}, {@link #customServerAiStep}) when it builds the armour break.
     */
    public static final boolean ENDS_AT_BREAK = true;
    /** The break: the share of his max health where stage 5 begins (his last threshold). */
    public static final float BREAK = 0.40f;
    /** His echoes at a time (decision E10), x1.5 from tier IV on through {@link #scaledCap}. */
    public static final int ECHO_CAP = 3;

    private static final float[] THRESHOLDS = CelestialBoss.stagesOf("first_ascendant");

    private @Nullable UUID runId;

    public FirstAscendant(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 6000;
    }

    /** As the Void Sovereign's (decision E1), with his health. */
    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, BASE_HEALTH).add(Attributes.ATTACK_DAMAGE, 24)
                .add(Attributes.MOVEMENT_SPEED, 0.27).add(Attributes.ARMOR, 25).add(Attributes.ARMOR_TOUGHNESS, 15)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.FOLLOW_RANGE, 64).add(Attributes.STEP_HEIGHT, 2.0);
    }

    @Override public ResourceLocation bossId() { return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "first_ascendant"); }
    @Override public double baseMaxHealth() { return BASE_HEALTH; }
    @Override protected BossEvent.BossBarColor barColor() { return BossEvent.BossBarColor.YELLOW; }
    @Override protected float[] phaseThresholds() { return THRESHOLDS; }

    /** Task 10 fills his base kit; Tasks 11 to 14 his realms' moves. */
    @Override
    protected void registerAttacks() {
    }

    /** His echoes are his own (Task 15): the framework's stage-change minions stay off. */
    @Override protected boolean minionsOnStageChange() { return false; }

    /** No stage growth (decision E4h): B3b's ascended form scales him its own way. */
    @Override public float stageSize() { return 1; }
    @Override public float stageScale(float partialTick) { return 1; }
    @Override protected void exportStageSize(BossTimings.Extras x) { x.point("stage_size", 1.0, 1.0, 1.0); }

    /** The most echoes alive at his tier: 3, from tier IV on 4. */
    public int echoCap() {
        return scaledCap(ECHO_CAP);
    }

    // ---- the run link (decision E9) ----------------------------------------------------------

    @Override public @Nullable UUID runId() { return runId; }
    @Override public void setRunId(@Nullable UUID run) { this.runId = run; }

    // ---- the temporary end (decision A) ------------------------------------------------------

    /** Whether his health is at or below the break while the temporary end holds. */
    public boolean pastTheBreak() {
        return ENDS_AT_BREAK && getHealth() / getMaxHealth() <= BREAK + PHASE_EPSILON;
    }

    /**
     * A hit that would take him to the break or below takes all his health instead (B3a): he dies of that hit, so the
     * kill, the DEATH scene and the loot are the blow's, and no TRANSITION to stage 5 begins.
     */
    @Override
    public float finalDamage(DamageSource src, float damage) {
        float lost = super.finalDamage(src, damage);
        if (ENDS_AT_BREAK && !level().isClientSide && lost > 0 && (getHealth() - lost) / getMaxHealth() <= BREAK + PHASE_EPSILON) {
            return getHealth();
        }
        return lost;
    }

    /** Health set below the break some other way (a command): the fight ends at the next AI step, before any stage change. */
    @Override
    protected void customServerAiStep() {
        if (pastTheBreak() && !isDeadOrDying()) {
            hurt(damageSources().genericKill(), Float.MAX_VALUE);
            return;
        }
        super.customServerAiStep();
    }

    // ---- saving ------------------------------------------------------------------------------

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (runId != null) tag.putUUID("RunId", runId);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        runId = tag.hasUUID("RunId") ? tag.getUUID("RunId") : null;
    }
}
```

In `src/main/java/com/celestialascent/CelestialAscent.java`, after `com.celestialascent.zenith.ZenithBlocks.init();` (Task 5) add `com.celestialascent.ascendant.Ascendant.init();`.

- [ ] **Step 6: The client: bar, renderer, registration**

In `src/main/java/com/celestialascent/client/BossRenderer.java` replace the constructor with two:

```java
    public BossRenderer(EntityRendererProvider.Context ctx, String name, float shadow) {
        this(ctx, name, shadow, true);
    }

    /**
     * @param stageTextures false for a boss with one texture for every stage (the First Ascendant: his realm look is bone
     *                      visibility, B3a decision E4c): &lt;name&gt;.png for all three
     */
    public BossRenderer(EntityRendererProvider.Context ctx, String name, float shadow, boolean stageTextures) {
        super(ctx, new HeadLookModel<>(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, name), CelestialBoss::headLooks));
        this.shadowRadius = shadow;
        addRenderLayer(new AutoGlowingGeoLayer<>(this)); // glow masks follow the stage texture (<texture>_glowmask.png)
        ResourceLocation base = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "textures/entity/" + name + ".png");
        this.stageTextures = stageTextures ? new ResourceLocation[]{base,
                ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "textures/entity/" + name + "_stage2.png"),
                ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "textures/entity/" + name + "_stage3.png")}
                : new ResourceLocation[]{base, base, base};
    }
```

In `src/main/java/com/celestialascent/client/ContentClient.java`, after the Void Sovereign's renderer line add:

```java
        e.registerEntityRenderer(com.celestialascent.ascendant.Ascendant.FIRST_ASCENDANT.get(), ctx -> new BossRenderer<>(ctx, "first_ascendant", 0.7f, false));
```

In `src/main/java/com/celestialascent/client/BossBarOverlay.java`:

1. The notches: `for (float t : CelestialBoss.STAGES) g.blit(...)` becomes `for (float t : stages) g.blit(...)` (same arguments), with, before it, `float[] stages = CelestialBoss.stagesOf(info.boss().getPath()); int gems = stages.length + 1;`.
2. `int rowW = 3 * 11 + 2 * 3 + textW + tagW, ...` becomes `int rowW = gems * 11 + (gems - 1) * 3 + textW + tagW, ...`.
3. `for (int i = 0; i < 3; i++) {` (the gems) becomes `for (int i = 0; i < gems; i++) {`.
4. Both `rx + 3 * 14 + 4` (the stage name and the exhaustion tag) become `rx + gems * 14 + 4`.
5. In the class javadoc "three stage gems" becomes "a gem per stage (three; the First Ascendant's five)".

- [ ] **Step 7: Drops, summon, tag, constellation, Codex line, the Great Rush filter, recipe**

`src/main/java/com/celestialascent/boss/BossDrops.java`, after the Void Sovereign's entry (import `com.celestialascent.ascendant.Ascendant`):

```java
        out.add(new Entry(Ascendant.FIRST_ASCENDANT, List.of(
                fixed(Ascendant.SPARK_OF_THE_FIRST, 1, 1),
                fixed(coin(CoinTier.VOID), 2, 3)), BOOK));
```

`src/main/java/com/celestialascent/boss/BossSummons.java`, after the Void Sovereign's summon (import `com.celestialascent.ascendant.Ascendant`):

```java
        out.add(new Summon(Ascendant.FIRST_ASCENDANT, List.of(stack(Abyss.ASCENSION_ALTAR, 1), stack(Ascendant.ZENITH_SIGIL, 1)), WHERE + "zenith"));
```

`src/main/java/com/celestialascent/datagen/WeaponTagGen.java`, in `Entities.addTags`: after `Abyss.VOID_SOVEREIGN.get(),` insert `com.celestialascent.ascendant.Ascendant.FIRST_ASCENDANT.get(),` (before `EntityType.ENDER_DRAGON`).

`src/main/java/com/celestialascent/progress/Constellations.java`: put a comma after the Void Sovereign's entry and append:

```java
            // B3a: The Crown, a ring of five round the zenith, at least 6 degrees from every other star (FirstAscendantTests).
            new Entry(id("first_ascendant"), "crown", Attributes.MAX_HEALTH, 4, AttributeModifier.Operation.ADD_VALUE, 0xF2D58A,
                    new float[][]{{0, 84}, {72, 84}, {144, 84}, {216, 84}, {288, 84}}, new int[][]{{0, 1}, {1, 2}, {2, 3}, {3, 4}, {4, 0}})
```

`src/main/java/com/celestialascent/guide/GuideChapters.java`, the constellations chapter's `"list"` paragraph: append `\n%s: +2 hearts` to the EN string, `\n%s: +2 Herzen` to the DE string, and `e(com.celestialascent.ascendant.Ascendant.FIRST_ASCENDANT)` after `e(Abyss.VOID_SOVEREIGN)` (planner's open question 16: the line ships in B3a because The Crown does).

`src/main/java/com/celestialascent/trial/Rush.java`:

1. Add inside the enum, after the `REWARD` constant:

```java
    /**
     * B3a decision F: bosses the Great Rush leaves out until B3b builds their act: the First Ascendant, whose fight needs
     * the Zenith. A holder class, because an enum's own static fields are not yet set while its constants are made.
     */
    private static final class NotYet {
        static final Set<String> IN_GREAT = Set.of("first_ascendant");
    }
```

2. In the constructor: `.filter(id -> members == null || members.contains(id))` becomes `.filter(id -> members == null ? !NotYet.IN_GREAT.contains(id) : members.contains(id))`.
3. In the enum's javadoc, "so they come in ladder order and the Great Rush takes B3's boss as soon as B3 adds its row" becomes "so they come in ladder order; the Great Rush takes every boss but those B3a leaves out until B3b builds the Zenith act ({@code NotYet})".

`src/main/java/com/celestialascent/datagen/RecipeGen.java`, at the end of `buildRecipes` (spec §1.1):

```java
        // B3a: the Zenith Sigil, the cost of one ascent: materials of the four realms.
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, com.celestialascent.ascendant.Ascendant.ZENITH_SIGIL.get())
                .pattern("TST").pattern("VGV").pattern("ISI")
                .define('T', Titans.TITAN_SHARD).define('S', com.celestialascent.stars.Stars.STARDUST)
                .define('V', com.celestialascent.abyss.Abyss.VOID_ESSENCE).define('G', Items.GOLD_INGOT)
                .define('I', com.celestialascent.empire.Empire.IMPERIAL_PLATING)
                .unlockedBy("has_void_essence", has(com.celestialascent.abyss.Abyss.VOID_ESSENCE)).save(out);
```

- [ ] **Step 8: His texts**

In `src/main/java/com/celestialascent/datagen/LangGen.java`, after the call `voidSovereign();` add `firstAscendant();`, and after the method `voidSovereign()` add:

```java
    /** B3a: the First Ascendant. Tasks 9 to 15 and 22 add his fight's lines. */
    private void firstAscendant() {
        add("entity.celestialascent.first_ascendant", "First Ascendant");
        add("boss.celestialascent.first_ascendant.the", "The First Ascendant");
        add("boss.celestialascent.first_ascendant.epithet", "Fallen Crown of the Four Realms");
        add("boss.celestialascent.first_ascendant.stage2", "Realm of the Ender");
        add("boss.celestialascent.first_ascendant.stage3", "Realm of the Stars");
        add("boss.celestialascent.first_ascendant.stage4", "Realm of the Void");
        add("boss.celestialascent.first_ascendant.stage5", "Ascended");
        add("boss.celestialascent.first_ascendant.realm.elements", "Realm of the Elements");
        add("boss.celestialascent.first_ascendant.realm.ender", "Realm of the Ender");
        add("boss.celestialascent.first_ascendant.realm.stars", "Realm of the Stars");
        add("boss.celestialascent.first_ascendant.realm.void", "Realm of the Void");
        add("item.celestialascent.zenith_sigil", "Zenith Sigil");
        add("item.celestialascent.spark_of_the_first", "Spark of the First");
        add("tooltip.celestialascent.spark_of_the_first", "Used for stage V of your gear once Evolution 2.0 arrives.");
        add("constellation.celestialascent.crown", "The Crown");
        add("jei.celestialascent.where.zenith", "Use a Zenith Sigil on the Ascension Altar once you have beaten the Void Sovereign: the ascent leads up to the Zenith's throne.");
    }
```

In `src/main/java/com/celestialascent/datagen/LangGenDe.java`, after the call `voidSovereign();` add `firstAscendant();`, and after its method `voidSovereign()` add:

```java
    /** B3a: der Erste Aufgestiegene. */
    private void firstAscendant() {
        de("entity.celestialascent.first_ascendant", "Erster Aufgestiegener");
        de("boss.celestialascent.first_ascendant.the", "Der Erste Aufgestiegene");
        de("boss.celestialascent.first_ascendant.epithet", "Gefallene Krone der vier Reiche");
        de("boss.celestialascent.first_ascendant.stage2", "Reich des Enders");
        de("boss.celestialascent.first_ascendant.stage3", "Reich der Sterne");
        de("boss.celestialascent.first_ascendant.stage4", "Reich der Leere");
        de("boss.celestialascent.first_ascendant.stage5", "Aufgestiegen");
        de("boss.celestialascent.first_ascendant.realm.elements", "Reich der Elemente");
        de("boss.celestialascent.first_ascendant.realm.ender", "Reich des Enders");
        de("boss.celestialascent.first_ascendant.realm.stars", "Reich der Sterne");
        de("boss.celestialascent.first_ascendant.realm.void", "Reich der Leere");
        de("item.celestialascent.zenith_sigil", "Zenitsiegel");
        de("item.celestialascent.spark_of_the_first", "Funke des Ersten");
        de("tooltip.celestialascent.spark_of_the_first", "Für Stufe V deiner Ausrüstung, sobald Evolution 2.0 kommt.");
        de("constellation.celestialascent.crown", "Die Krone");
        de("jei.celestialascent.where.zenith", "Benutze ein Zenitsiegel am Aufstiegsaltar, sobald du den Leerenherrscher besiegt hast: der Aufstieg führt hinauf zum Thron des Zenits.");
    }
```

(The stage names `stage2` to `stage5` are the bar's and the TRANSITION card's, read by `CelestialBoss` and `BossBarOverlay` as `stage<phase + 1>`; the `realm.<key>` cards are decision E2's keys, which Task 11 shows. Planner's open question 18.)

- [ ] **Step 9: The tests that assumed ten bosses**

Each edit keeps its test's intent (decision F):

1. `BossReferenceTests.referenceCoversTheTenBosses`: the expected ladder gets `"first_ascendant"` after `"void_sovereign"`.
2. `OneShotCapTests.capsOfTheTenRows`: `Map.of(...)` becomes `Map.ofEntries(Map.entry("frost_titan", 63.08), ...)` with the same ten values and `Map.entry("first_ascendant", 107.41)` (armor 30: the set's 33 points, capped by the ARMOR attribute's range; toughness 20, Protection IV, limit 16; if Step 4's drift check changed his armor or toughness, use the value its failure message prints).
3. `EarlierMovesTests`: add `/** Bosses with their own tier III rule (B3a decision E4: the First Ascendant's union, AscendantTierTests). */ static final Set<String> OWN_RULE = Set.of("first_ascendant");` next to `NEXT_STAGE`, and as the first line inside the `for (String boss : BossReference.BOSSES)` loops of `attackPhaseOfEveryBoss`, `everyBossDrawsItsNextStageAtTierThree` and `everyFlooredAttackKeepsItsRealStage`: `if (OWN_RULE.contains(boss)) continue;`.
4. `MoreAddsTests.everyBossMinionCapAtItsTier`: replace the `if (b.ownMinionType() == null) { ... }` block with:

```java
                if (b instanceof com.celestialascent.ascendant.FirstAscendant k) {
                    CoreTests.eq(h, null, b.ownMinionType(), "the First Ascendant calls no boss minions: his echoes");
                    b.setAscensionTier(AscensionTier.III);
                    CoreTests.eq(h, 3, k.echoCap(), "his echo cap at III (decision E10)");
                    b.setAscensionTier(AscensionTier.IV);
                    CoreTests.eq(h, 4, k.echoCap(), "his echo cap at IV: x1.5, rounded down");
                    continue;
                }
                if (b.ownMinionType() == null) {
                    CoreTests.eq(h, "void_sovereign", boss, "only the Void Sovereign has no minions");
                    continue;
                }
```

5. `RageTests.everyBossRagesBelowAQuarterAtTierFive`: first line inside the loop: `if (boss.equals("first_ascendant")) continue; // B3a: below 25 % lies past his temporary end at 40 %; B3b restores his case`.
6. `AscensionItemsTests.tabShowsTheTenSplitters`: `CoreTests.eq(h, 10, extras.size(), "one per boss")` becomes `CoreTests.eq(h, BossReference.BOSSES.size(), extras.size(), "one per boss")`, and `i < 10` becomes `i < BossReference.BOSSES.size()`; javadoc "the ten splitters" becomes "a splitter per boss".
7. `AscensionProgressTests` (:117): `CoreTests.eq(h, 10, AscensionProgress.wonByBoss(p).size(), "all ten bosses")` becomes `CoreTests.eq(h, BossReference.BOSSES.size(), AscensionProgress.wonByBoss(p).size(), "every boss of the ladder")` (import `com.celestialascent.boss.difficulty.BossReference` if missing).
8. `JeiDataTests.bossDropsMatchLootTables`: `BossDrops.all().size() == 10, "ten bosses have drop tables, got "` becomes `== 11, "eleven bosses have drop tables, got "`; `BossSummons.all().size() == 11, "ten bosses and the Ender Dragon can be summoned, got "` becomes `== 12, "eleven bosses and the Ender Dragon can be summoned, got "`.
9. `GearScoreTests.scoreLeavesTheConstellationsOut` (:290): `near(h, 24, ..., "the constellations are on the player: dragon and herald +2 health each")` becomes `near(h, 28, ..., "the constellations are on the player: dragon and herald +2 health each, The Crown +4")`.
10. `GuideTests.frontPageTierLines` (:609): `lines.get(BossReference.BOSSES.size())` becomes `lines.get(BossReference.BOSSES.indexOf("void_sovereign") + 1)`.
11. `GuideTests.shownMinionsMatchTheBosses`: after the `if (b instanceof VoidSovereign) { ... }` block, before its `else`, insert:

```java
            } else if (b instanceof com.celestialascent.ascendant.FirstAscendant) {
                CoreTests.eq(h, null, own, "the First Ascendant calls no boss minions: his echoes are his own (decision E10)");
                CoreTests.eq(h, null, shown, "and shows none");
```

(so the chain reads `if (VoidSovereign) {...} else if (FirstAscendant) {...} else {...}`; Task 19 relies on it when his full set makes `fullAnimationSet()` true).
12. `TrialPureTests.rushesAndTheirBosses` (:52): the expected Great Rush becomes `BossReference.BOSSES.stream().filter(id -> !id.equals("first_ascendant")).map(TrialPureTests::id).toList()` with the message `"the Great Rush: the whole ladder but the First Ascendant (B3a; B3b adds his act)"`.

- [ ] **Step 10: The placeholder model and the item sprites**

Create `tools/art/bosses/first_ascendant_placeholder.py`:

```python
"""B3a Task 6: the First Ascendant's placeholder (Tasks 17 to 19 replace it with first_ascendant.py and its clips).

A plain knight of boxes, 50 px tall (his box is 3 blocks), so the boss can be registered, rendered and tested before his
model exists. Writes under the mod's assets:
  geo/entity/first_ascendant.geo.json
  animations/entity/first_ascendant.animation.json   idle, walk, phase, death: the 1.x set every fallback leads to
  textures/entity/first_ascendant.png               64 x 64: pale gold plates on dark steel
  textures/entity/first_ascendant_glowmask.png      64 x 64, transparent
Run from tools/art/bosses: python first_ascendant_placeholder.py
"""
import json
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
from common import ASSETS, Canvas  # noqa: E402

STEEL = '#2e323b'
GOLD = '#d8b860'
LIGHT = '#f2d58a'

# name, parent, pivot, cubes as (origin, size, uv); box UV, 64 x 64
BONES = [
    ('root', None, [0, 0, 0], []),
    ('body', 'root', [0, 26, 0], [([-5, 26, -3], [10, 16, 6], [0, 0])]),
    ('head', 'body', [0, 42, 0], [([-4, 42, -4], [8, 8, 8], [32, 0])]),
    ('right_arm', 'body', [-7, 40, 0], [([-9, 26, -2], [4, 15, 4], [0, 22])]),
    ('left_arm', 'body', [7, 40, 0], [([5, 26, -2], [4, 15, 4], [16, 22])]),
    ('right_leg', 'root', [-2.5, 26, 0], [([-5, 0, -2.5], [5, 26, 5], [32, 22])]),
    ('left_leg', 'root', [2.5, 26, 0], [([0, 0, -2.5], [5, 26, 5], [32, 22])]),
]


def geo():
    bones = []
    for name, parent, pivot, cubes in BONES:
        b = {'name': name, 'pivot': pivot}
        if parent:
            b['parent'] = parent
        if cubes:
            b['cubes'] = [{'origin': o, 'size': s, 'uv': uv} for o, s, uv in cubes]
        bones.append(b)
    return {'format_version': '1.12.0', 'minecraft:geometry': [{
        'description': {'identifier': 'geometry.first_ascendant', 'texture_width': 64, 'texture_height': 64,
                        'visible_bounds_width': 3, 'visible_bounds_height': 4, 'visible_bounds_offset': [0, 1.5, 0]},
        'bones': bones}]}


def swing(a, period):
    half = round(period / 2, 3)
    return {'0.0': [a, 0, 0], str(half): [-a, 0, 0], str(float(period)): [a, 0, 0]}


def anims():
    return {'format_version': '1.8.0', 'animations': {
        'idle': {'loop': True, 'animation_length': 2.0,
                 'bones': {'body': {'position': {'0.0': [0, 0, 0], '1.0': [0, -0.3, 0], '2.0': [0, 0, 0]}}}},
        'walk': {'loop': True, 'animation_length': 1.0,
                 'bones': {'right_leg': {'rotation': swing(25, 1.0)}, 'left_leg': {'rotation': swing(-25, 1.0)},
                           'right_arm': {'rotation': swing(-20, 1.0)}, 'left_arm': {'rotation': swing(20, 1.0)}}},
        'phase': {'animation_length': 3.5,
                  'bones': {'right_arm': {'rotation': {'0.0': [0, 0, 0], '1.0': [-160, 0, 0], '2.5': [-160, 0, 0], '3.5': [0, 0, 0]}},
                            'left_arm': {'rotation': {'0.0': [0, 0, 0], '1.0': [-160, 0, 0], '2.5': [-160, 0, 0], '3.5': [0, 0, 0]}}}},
        'death': {'animation_length': 7.0,
                  'bones': {'body': {'rotation': {'0.0': [0, 0, 0], '3.0': [25, 0, 0], '7.0': [25, 0, 0]}},
                            'root': {'position': {'0.0': [0, 0, 0], '4.0': [0, 0, 0], '7.0': [0, -6, 0]}}}},
    }}


def texture():
    """Every cube's box-UV area pale gold with a light top row and a steel outline; the rest dark steel."""
    cv = Canvas(64, 64, fill=STEEL)
    for _, _, _, cubes in BONES:
        for _, (w, hgt, d), (u, v) in cubes:
            for y in range(v, v + d + hgt):
                for x in range(u, u + 2 * (d + w)):
                    edge = y in (v, v + d + hgt - 1) or x in (u, u + 2 * (d + w) - 1)
                    cv.put(x, y, STEEL if edge else LIGHT if y == v + 1 else GOLD)
    return cv


def write_json(rel, data):
    path = os.path.join(ASSETS, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        json.dump(data, f, indent=2)
        f.write('\n')


if __name__ == '__main__':
    write_json('geo/entity/first_ascendant.geo.json', geo())
    write_json('animations/entity/first_ascendant.animation.json', anims())
    texture().save('textures/entity/first_ascendant.png')
    Canvas(64, 64).save('textures/entity/first_ascendant_glowmask.png')
    print('wrote the First Ascendant placeholder')
```

Run: `cd tools/art/bosses && python first_ascendant_placeholder.py`
Expected: `wrote the First Ascendant placeholder`; four new files under `src/main/resources/assets/celestialascent/`.

In `tools/art/gen_zenith.py` add to the docstring's list `textures/item/zenith_sigil.png` ("a gold ring with a pale star and the four realms' colours") and `textures/item/spark_of_the_first.png` ("a white-gold four-pointed spark in a soft glow"), and before `if __name__ == '__main__':`:

```python
def zenith_sigil():
    """A gold ring (radius 6.5 to 4.5) with a pale star at its middle and a dot of each realm's colour at its four
    points: south Elements, east Ender, north Stars, west Void (the gates' sides)."""
    cv = Canvas()
    for y in range(16):
        for x in range(16):
            r = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            if 4.5 <= r <= 6.5:
                cv.put(x, y, GOLD[4] if y < 8 else GOLD[2])
    for x, y in [(7, 6), (8, 6), (6, 7), (7, 7), (8, 7), (9, 7), (6, 8), (7, 8), (8, 8), (9, 8), (7, 9), (8, 9)]:
        cv.put(x, y, GOLD[5])
    for realm, (x, y) in {'elements': (7, 14), 'ender': (14, 7), 'stars': (8, 1), 'void': (1, 8)}.items():
        cv.put(x, y, REALMS[realm])
    return cv


def spark_of_the_first():
    """A four-pointed spark, white at its heart, gold toward its tips, in a faint pale glow."""
    cv = Canvas()
    for y in range(16):
        for x in range(16):
            dx, dy = abs(x - 7.5), abs(y - 7.5)
            if min(dx, dy) < 1 and max(dx, dy) < 7:
                cv.put(x, y, '#ffffff' if max(dx, dy) < 2 else GOLD[5] if max(dx, dy) < 4.5 else GOLD[4])
            elif dx + dy < 4:
                cv.put(x, y, GOLD[5])
            elif (dx * dx + dy * dy) ** 0.5 < 5.5:
                cv.put(x, y, hexc(PALE[5], 90))
    return cv
```

and in `__main__`, before the final `print`: `zenith_sigil().save('textures/item/zenith_sigil.png')` and `spark_of_the_first().save('textures/item/spark_of_the_first.png')`. Extend the import line to `from common import Canvas, hexc, mix, tile_noise` (check `Canvas.put` accepts the RGBA tuple `hexc` returns, as `gen_trial.py` uses it; if it takes hex strings only, use `PALE[4]` for the glow).

Run: `cd tools/art && python gen_zenith.py`
Expected: `wrote the Zenith textures`; `git status --short src/main/resources/assets/celestialascent/textures` shows exactly the two new item PNGs (the eleven block textures rewrite byte-identical: same seeds).

- [ ] **Step 11: Datagen**

Run: `./gradlew runData`, then `git status --short`.
Expected besides this task's sources, the script and its assets: in `src/generated/resources/` modified `assets/celestialascent/lang/en_us.json`, `assets/celestialascent/lang/de_de.json`, `data/celestialascent/pe_custom_conversions/celestialascent.json`, `data/celestialascent/tags/entity_type/bosses.json`; new `assets/celestialascent/models/item/zenith_sigil.json`, `assets/celestialascent/models/item/spark_of_the_first.json`, `data/celestialascent/recipe/zenith_sigil.json`, `data/celestialascent/advancement/recipes/misc/zenith_sigil.json`, `data/celestialascent/loot_table/entities/first_ascendant.json`. Nothing else.

- [ ] **Step 12: His timings file**

Run: `./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent' 2>&1 | tail -5`
Expected: passes; `git status --short tools/art/timings` shows only `?? tools/art/timings/first_ascendant.json` (the other ten rewrite byte-identical; if one changed, stop and report).

- [ ] **Step 13: Run the new tests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_skeleton:'`
Expected: `All 5 required tests passed :)`.

- [ ] **Step 14: Mutation check**

Set `ENDS_AT_BREAK = false` in `FirstAscendant`, run `./gradlew runGameTestServer -PtestOnly='^b3a_skeleton:'`.
Expected: FAIL in `theBreakEndsTheFight` ("a hit past 40 % kills him") and `aHealthSetBelowTheBreakEndsHimToo`. Restore `true`; rerun: pass.

- [ ] **Step 15: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1696 required tests passed :)`. The ones this task edited must pass with him in: `BossReferenceTests`, `OneShotCapTests`, `BalanceTests.oneCappedHitNoLongerStaggers`, `TuningTests`, `DifficultyVisibilityTests.chatLineIsTranslated`, `AnimationTests`, `TimingsTests`, `EmcTests`, `GuideTests`, `JeiDataTests`, `TrialPureTests`. If `AnimationTests.missingAnimations` names a clip, add it to the placeholder's `anims()` (the chain of each of `fullAnimationNames()` and of the grounding pulse must end in `idle`, `walk`, `phase` or `death`) and rerun Step 10.

- [ ] **Step 16: Encodings check** (header).

- [ ] **Step 17: Commit**

Message file `...\scratchpad\b3a\t06\msg.txt` (UTF-8, LF):

```
B3a Task 6: the First Ascendant joins the ladder

The knight as the eleventh boss: his registry, five stages (0.85, 0.70,
0.55, 0.40), the temporary end at 40 % (ENDS_AT_BREAK), his own run link
(RunId), a placeholder model, the Zenith Sigil and the Spark of the
First. His row, drops, summon, tag, accent colour and The Crown; the
boss bar draws his notches and gems; the Great Rush leaves him out
until B3b. The tests that assumed ten bosses are kept to their intent.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant src/main/java/com/celestialascent/CelestialAscent.java src/main/java/com/celestialascent/boss/CelestialBoss.java src/main/java/com/celestialascent/client/BossBarOverlay.java src/main/java/com/celestialascent/client/BossRenderer.java src/main/java/com/celestialascent/client/ContentClient.java src/main/java/com/celestialascent/boss/difficulty/BossReference.java src/main/java/com/celestialascent/boss/ascension/OneShotCap.java src/main/java/com/celestialascent/boss/BossDrops.java src/main/java/com/celestialascent/boss/BossSummons.java src/main/java/com/celestialascent/progress/Constellations.java src/main/java/com/celestialascent/guide/GuideChapters.java src/main/java/com/celestialascent/trial/Rush.java src/main/java/com/celestialascent/datagen src/main/java/com/celestialascent/test tools/art/bosses/first_ascendant_placeholder.py tools/art/gen_zenith.py tools/art/timings/first_ascendant.json src/main/resources/assets/celestialascent/geo/entity/first_ascendant.geo.json src/main/resources/assets/celestialascent/animations/entity/first_ascendant.animation.json src/main/resources/assets/celestialascent/textures/entity/first_ascendant.png src/main/resources/assets/celestialascent/textures/entity/first_ascendant_glowmask.png src/main/resources/assets/celestialascent/textures/item/zenith_sigil.png src/main/resources/assets/celestialascent/textures/item/spark_of_the_first.png src/generated/resources && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t06/msg.txt`

(Check `git status --short` shows nothing left over afterwards.)

---

## Phase E: the ascent

### Task 7: The start at the Ascension Altar

Decisions I, D3, D6. The Ascension Altar becomes a B2a summoning block for the First Ascendant (a `StationBlock` subclass, still the station), its block entity keeps each player's tier, and a right-click with a Zenith Sigil in the main hand starts a ZENITH run through `TrialStart` with the Zenith's terms: the Void Sovereign beaten, the tier unlocked, a sigil plus the tier's cost; creative pays nothing; tier I with tiers off. The Trial's switch does not gate it.

**Files:**
- Create: `src/main/java/com/celestialascent/zenith/ZenithTerms.java`
- Create: `src/main/java/com/celestialascent/zenith/ZenithStart.java`
- Create: `src/main/java/com/celestialascent/zenith/AscensionAltarBlock.java`
- Modify: `src/main/java/com/celestialascent/abyss/Abyss.java` (`ASCENSION_ALTAR` built as `AscensionAltarBlock`)
- Modify: `src/main/java/com/celestialascent/core/station/StationBlockEntity.java` (`TierSelections`, `AscensionAltar.Holder`)
- Modify: `src/main/java/com/celestialascent/trial/TrialTimings.java` (`ZENITH`, `ZENITH_FAST`)
- Modify: `src/main/java/com/celestialascent/guide/GuideChapters.java` (the `choose.altar` tip)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java`, `LangGenDe.java` (`zenith()`: the refusals)
- Modify: `src/main/java/com/celestialascent/test/GuideTests.java` (the altar is now a summoning block)
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (`K_Z_REFUSALS`, `K_Z_ROSTER`, `K_Z_PAYMENT`, `K_Z_TIERS_OFF`)
- Create: `src/main/java/com/celestialascent/test/ZenithTestKit.java`
- Test: `src/main/java/com/celestialascent/test/ZenithStartTests.java` (batch `b3a_start`, 7 tests)

- [ ] **Step 1: Write the failing tests**

In `TrialTestKit.java` add below the B3a grid line: `static final int K_Z_REFUSALS = 36, K_Z_ROSTER = 37, K_Z_PAYMENT = 38, K_Z_TIERS_OFF = 39;`

Create `src/main/java/com/celestialascent/test/ZenithTestKit.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.progress.Progress;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialTimings;
import com.celestialascent.zenith.ZenithStart;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** B3a: helpers for the Zenith's tests (players who may ascend, sigils, starts held by the test). */
final class ZenithTestKit {
    private ZenithTestKit() {}

    static final ResourceLocation KNIGHT = TrialRun.ZENITH_BOSS;
    static final ResourceLocation SOVEREIGN = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "void_sovereign");

    /** A survival player standing at {@code rel} who has beaten the Void Sovereign, with {@code sigils} Zenith Sigils. */
    static ServerPlayer worthy(GameTestHelper h, Vec3 rel, int sigils) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, rel);
        Progress.recordKill(p, SOVEREIGN);
        if (sigils > 0) p.getInventory().add(new ItemStack(Ascendant.ZENITH_SIGIL.get(), sigils));
        return p;
    }

    static int sigils(ServerPlayer p) {
        return AscensionAltar.count(p, s -> s.is(Ascendant.ZENITH_SIGIL.get()));
    }

    /** A Zenith start from {@code altar} at test {@code k}'s grid in the test level (ZENITH_FAST), held by the test if it starts. */
    static @Nullable TrialRun start(GameTestHelper h, int k, ServerPlayer starter, GlobalPos altar, AscensionTier tier) {
        TrialRun run = ZenithStart.start(starter, altar, h.getLevel(), tier, TrialTestKit.grid(k), TrialTimings.ZENITH_FAST);
        if (run != null) TrialTestKit.held(h, run);
        return run;
    }

    /** The translation key of a component (a refusal), or "" for a literal one. */
    static String key(@Nullable Component c) {
        return c != null && c.getContents() instanceof TranslatableContents t ? t.getKey() : "";
    }
}
```

Create `src/main/java/com/celestialascent/test/ZenithStartTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.ModConfig;
import com.celestialascent.core.station.StationBlockEntity;
import com.celestialascent.trial.ArenaKind;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialStart;
import com.celestialascent.zenith.ZenithTerms;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** B3a Task 7 (decision I): the start of an ascent at the Ascension Altar. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ZenithStartTests {
    private ZenithStartTests() {}

    static final String START = "b3a_start";

    /** Every refusal of the Zenith's own terms, in order, takes nothing and starts nothing. */
    @GameTest(template = CoreTests.FLOOR, batch = START, timeoutTicks = 100)
    public static void refusalsTakeNothing(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 6.5));
        p.getInventory().add(new ItemStack(Ascendant.ZENITH_SIGIL.get(), 2));
        CoreTests.eq(h, "zenith.celestialascent.refuse.not_worthy",
                ZenithTestKit.key(TrialStart.refusal(p, altar, h.getLevel(), ZenithTerms.INSTANCE, AscensionTier.I)), "the Void Sovereign not beaten");
        com.celestialascent.progress.Progress.recordKill(p, ZenithTestKit.SOVEREIGN);
        CoreTests.eq(h, "zenith.celestialascent.refuse.tier",
                ZenithTestKit.key(TrialStart.refusal(p, altar, h.getLevel(), ZenithTerms.INSTANCE, AscensionTier.II)), "tier II not unlocked");
        AscensionProgress.recordWin(p, ZenithTestKit.KNIGHT, AscensionTier.I);
        CoreTests.eq(h, "zenith.celestialascent.refuse.missing",
                ZenithTestKit.key(TrialStart.refusal(p, altar, h.getLevel(), ZenithTerms.INSTANCE, AscensionTier.II)), "tier II's seal missing");
        p.getInventory().clearContent();
        CoreTests.eq(h, "zenith.celestialascent.refuse.sigil",
                ZenithTestKit.key(TrialStart.refusal(p, altar, h.getLevel(), ZenithTerms.INSTANCE, AscensionTier.I)), "no sigil");
        CoreTests.eq(h, "zenith.celestialascent.refuse.dimension",
                ZenithTestKit.key(TrialStart.refusal(p, altar, null, ZenithTerms.INSTANCE, AscensionTier.I)), "no Zenith level");
        p.getInventory().add(new ItemStack(Ascendant.ZENITH_SIGIL.get(), 1));
        CoreTests.eq(h, null, ZenithTestKit.start(h, TrialTestKit.K_Z_REFUSALS, p, altar, AscensionTier.II), "a refused start starts nothing");
        CoreTests.eq(h, 1, ZenithTestKit.sigils(p), "and takes nothing");
        CoreTests.eq(h, null, TrialRuns.get(h.getLevel().getServer()).runOf(p.getUUID()), "no run holds the player");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** The starter and those near who beat the Void Sovereign go up; the others are told why and stay. */
    @GameTest(template = CoreTests.FLOOR, batch = START, timeoutTicks = 100)
    public static void whoGoesUp(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer starter = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 1);
        ServerPlayer friend = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 8.5), 0);
        ServerPlayer stranger = TrialTestKit.playerOnFloor(h, new Vec3(10.5, 2, 8.5));
        Vec3 strangerAt = stranger.position();
        TrialRun run = ZenithTestKit.start(h, TrialTestKit.K_Z_ROSTER, starter, altar, AscensionTier.I);
        h.assertTrue(run != null, "the ascent starts");
        CoreTests.eq(h, List.of(starter.getUUID(), friend.getUUID()), List.copyOf(run.roster()), "the starter and the friend go");
        h.assertTrue(run.arena().inside(friend.position()), "the friend stands in the Zenith's arena");
        CoreTests.eq(h, strangerAt, stranger.position(), "the stranger stays");
        h.assertTrue(Bosses2Tests.received(stranger, "zenith.celestialascent.refuse.left_out"), "and is told why");
        CoreTests.removePlayers(h, starter, friend, stranger);
        h.succeed();
    }

    /** One sigil and the tier's cost are taken and kept for a refund; the run is a ZENITH run in a Zenith arena. */
    @GameTest(template = CoreTests.FLOOR, batch = START, timeoutTicks = 100)
    public static void sigilAndTierCostArePaidAndKept(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 2);
        AscensionProgress.recordWin(p, ZenithTestKit.KNIGHT, AscensionTier.I);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get(), 1));
        TrialRun run = ZenithTestKit.start(h, TrialTestKit.K_Z_PAYMENT, p, altar, AscensionTier.II);
        h.assertTrue(run != null, "the ascent starts at tier II");
        CoreTests.eq(h, TrialRun.Kind.ZENITH, run.kind(), "a ZENITH run");
        CoreTests.eq(h, ArenaKind.ZENITH, run.arena().kind(), "in a Zenith arena");
        CoreTests.eq(h, null, run.rush(), "no rush");
        CoreTests.eq(h, AscensionTier.II, run.tier(), "at tier II");
        CoreTests.eq(h, 1, ZenithTestKit.sigils(p), "one sigil used");
        CoreTests.eq(h, 0, AscensionAltar.seals(p), "the seal paid");
        CoreTests.eq(h, 2, run.paid().size(), "both kept for a refund");
        h.assertTrue(run.paid().stream().anyMatch(s -> s.is(Ascendant.ZENITH_SIGIL.get()) && s.getCount() == 1), "the sigil kept");
        h.assertTrue(run.paid().stream().anyMatch(s -> s.is(AscensionItems.SEAL.get()) && s.getCount() == 1), "the seal kept");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** With tiers off an ascent is at tier I and costs the sigil only. */
    @GameTest(template = CoreTests.FLOOR, batch = START, timeoutTicks = 100)
    public static void tiersOffStartsAtTierOne(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 1);
        AscensionProgress.recordWin(p, ZenithTestKit.KNIGHT, AscensionTier.II);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get(), 3));
        TrialRun run;
        try {
            ModConfig.ASCENSION_ENABLED.set(false);
            run = ZenithTestKit.start(h, TrialTestKit.K_Z_TIERS_OFF, p, altar, AscensionTier.III);
        } finally {
            AscensionWiringTests.restoreConfig(h.getLevel());
        }
        h.assertTrue(run != null, "the ascent starts");
        CoreTests.eq(h, AscensionTier.I, run.tier(), "tiers off: tier I");
        CoreTests.eq(h, 3, AscensionAltar.seals(p), "no seal taken");
        CoreTests.eq(h, 0, ZenithTestKit.sigils(p), "the sigil taken");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** The Zenith's terms: their kind, arena and texts; not gated by the Trial's switch; creative passes without a sigil and pays nothing. */
    @GameTest(template = CoreTests.FLOOR, batch = START)
    public static void zenithTermsAndCreative(GameTestHelper h) {
        ZenithTerms t = ZenithTerms.INSTANCE;
        CoreTests.eq(h, TrialRun.Kind.ZENITH, t.kind(), "a ZENITH run");
        CoreTests.eq(h, null, t.rush(), "no rush");
        CoreTests.eq(h, ArenaKind.ZENITH, t.arenaKind(), "the throne");
        CoreTests.eq(h, "zenith.celestialascent.", t.textPrefix(), "its own texts");
        h.assertFalse(t.off(), "the Trial's switch does not gate the Zenith (decision D6)");
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 6.5));
        h.assertFalse(t.mayGo(p), "a player who has not beaten the Void Sovereign may not go");
        com.celestialascent.progress.Progress.recordKill(p, ZenithTestKit.SOVEREIGN);
        h.assertTrue(t.mayGo(p), "one who has may");
        p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        CoreTests.eq(h, null, t.refusal(p, AscensionTier.I), "creative needs no sigil");
        CoreTests.eq(h, List.of(), t.pay(p, AscensionTier.I), "and pays nothing");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** The altar is the knight's summoning block: its entity keeps tier choices and its items, and an old save loads. */
    @GameTest(template = CoreTests.FLOOR, batch = START)
    public static void altarIsASummoningBlock(GameTestHelper h) {
        h.assertTrue(Abyss.ASCENSION_ALTAR.get() instanceof AscensionAltar.SummoningBlock, "a summoning block");
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        BlockState state = h.getLevel().getBlockState(altar.pos());
        CoreTests.eq(h, ZenithTestKit.KNIGHT, ((AscensionAltar.SummoningBlock) state.getBlock()).ascensionBoss(state), "for the First Ascendant");
        StationBlockEntity be = (StationBlockEntity) h.getLevel().getBlockEntity(altar.pos());
        h.assertTrue(be instanceof AscensionAltar.Holder, "its entity keeps the players' tiers");
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 6.5));
        ((AscensionAltar.Holder) be).tierSelections().set(p.getUUID(), 3);
        be.items.setItem(0, new ItemStack(Ascendant.ZENITH_SIGIL.get()));
        CompoundTag tag = be.saveWithoutMetadata(h.getLevel().registryAccess());
        StationBlockEntity fresh = new StationBlockEntity(altar.pos(), state);
        fresh.loadWithComponents(tag, h.getLevel().registryAccess());
        CoreTests.eq(h, 3, ((AscensionAltar.Holder) fresh).tierSelections().get(p.getUUID()), "the choice saved");
        h.assertTrue(fresh.items.getItem(0).is(Ascendant.ZENITH_SIGIL.get()), "the items saved");
        CompoundTag old = tag.copy();
        old.remove(com.celestialascent.boss.ascension.TierSelections.KEY);
        StationBlockEntity before = new StationBlockEntity(altar.pos(), state);
        before.loadWithComponents(old, h.getLevel().registryAccess());
        CoreTests.eq(h, 1, ((AscensionAltar.Holder) before).tierSelections().get(p.getUUID()), "an old save loads with no choice (tier I)");
        h.assertTrue(before.items.getItem(0).is(Ascendant.ZENITH_SIGIL.get()), "and its items");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** A right-click with a sigil in the main hand goes to the start (here refused: no Zenith level in tests); without one, the station opens. */
    @GameTest(template = CoreTests.FLOOR, batch = START)
    public static void altarHandsTheSigilToTheStart(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        BlockPos abs = altar.pos();
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ItemStack sigil = new ItemStack(Ascendant.ZENITH_SIGIL.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, sigil);
        BlockState state = h.getLevel().getBlockState(abs);
        ItemInteractionResult r = state.useItemOn(sigil, h.getLevel(), p, InteractionHand.MAIN_HAND, hit);
        h.assertTrue(r.consumesAction(), "the sigil's click is the altar's");
        h.assertTrue(Bosses2Tests.received(p, "zenith.celestialascent.refuse.dimension"), "the start answered (no Zenith level in tests)");
        CoreTests.eq(h, 1, p.getMainHandItem().getCount(), "nothing taken");
        ItemStack other = new ItemStack(net.minecraft.world.item.Items.STICK);
        p.setItemInHand(InteractionHand.MAIN_HAND, other);
        CoreTests.eq(h, ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION,
                state.useItemOn(other, h.getLevel(), p, InteractionHand.MAIN_HAND, hit), "anything else: the station as before");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }
}
```

Check before running: `TrialStart.refuse` shows a refusal on the action bar (`displayClientMessage(..., true)`), which `Bosses2Tests.received` sees (it reads what a mock player was sent; confirm in `Bosses2Tests` that it covers action-bar lines, as B2b's start tests rely on). `BlockEntity.saveWithoutMetadata(HolderLookup.Provider)` and `loadWithComponents(CompoundTag, HolderLookup.Provider)` are 1.21.1's names; `StationBlockEntity.items` is public.

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_start:' 2>&1 | tee <scratch>/t07/red.log | tail -20`
Expected: compilation fails, `cannot find symbol` for `ZenithTerms`, `ZenithStart`, `TrialTimings.ZENITH_FAST`.

- [ ] **Step 3: Timings**

In `src/main/java/com/celestialascent/trial/TrialTimings.java` add after `FAST`:

```java
    /** A ZENITH run (B3a decision D3): the trial's arrival and give-up window, no pause (one boss), a 20 s return (spec §1.5). */
    public static final TrialTimings ZENITH = new TrialTimings(100, 300, 400, 100);
    /** The Zenith's tests: a few ticks each; the return long enough for one "Return in 1 s" line. */
    public static final TrialTimings ZENITH_FAST = new TrialTimings(5, 10, 20, 100);
```

- [ ] **Step 4: The terms and the start**

Create `src/main/java/com/celestialascent/zenith/ZenithTerms.java`:

```java
package com.celestialascent.zenith;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.progress.Progress;
import com.celestialascent.trial.ArenaKind;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.RunTerms;
import com.celestialascent.trial.TrialRun;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Zenith's terms (B3a decision I): never switched off (decision D6: the Trial's switch does not gate the final boss);
 * the Void Sovereign beaten, the tier unlocked, a Zenith Sigil and the tier's cost, in that order; only those who beat the
 * Void Sovereign go along; the price is one sigil plus AscensionAltar's cost for the tier, nothing in creative.
 */
public final class ZenithTerms implements RunTerms {
    public static final ZenithTerms INSTANCE = new ZenithTerms();
    public static final ResourceLocation BOSS = TrialRun.ZENITH_BOSS;
    public static final ResourceLocation SOVEREIGN = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "void_sovereign");
    public static final String PREFIX = "zenith.celestialascent.";

    private ZenithTerms() {}

    private static boolean sigil(ItemStack s) {
        return s.is(Ascendant.ZENITH_SIGIL.get());
    }

    @Override public TrialRun.Kind kind() { return TrialRun.Kind.ZENITH; }
    @Override public @Nullable Rush rush() { return null; }
    @Override public ArenaKind arenaKind() { return ArenaKind.ZENITH; }
    @Override public String textPrefix() { return PREFIX; }
    @Override public boolean off() { return false; }

    @Override
    public @Nullable Component refusal(ServerPlayer starter, AscensionTier tier) {
        if (!Progress.has(starter, SOVEREIGN)) return Component.translatable(PREFIX + "refuse.not_worthy");
        if (tier.number > AscensionProgress.unlocked(starter, BOSS).number) return Component.translatable(PREFIX + "refuse.tier", tier.title());
        if (starter.getAbilities().instabuild) return null;
        if (AscensionAltar.count(starter, ZenithTerms::sigil) < 1) return Component.translatable(PREFIX + "refuse.sigil");
        if (!AscensionAltar.canPay(starter, BOSS, tier)) {
            int seals = Math.max(0, tier.seals() - AscensionAltar.seals(starter));
            int splitters = Math.max(0, tier.splitters() - AscensionAltar.splitters(starter, BOSS));
            return Component.translatable(PREFIX + "refuse.missing", tier.title(), AscensionTier.costText(seals, splitters));
        }
        return null;
    }

    @Override
    public boolean mayGo(ServerPlayer p) {
        return Progress.has(p, SOVEREIGN);
    }

    @Override
    public void tellLeftOut(ServerPlayer p) {
        p.displayClientMessage(Component.translatable(PREFIX + "refuse.left_out").withStyle(ChatFormatting.RED), true);
    }

    @Override
    public List<ItemStack> pay(ServerPlayer starter, AscensionTier tier) {
        if (starter.getAbilities().instabuild) return List.of();
        List<ItemStack> paid = new ArrayList<>(AscensionAltar.take(starter, ZenithTerms::sigil, 1));
        paid.addAll(AscensionAltar.take(starter, s -> s.is(AscensionItems.SEAL.get()), tier.seals()));
        paid.addAll(AscensionAltar.take(starter, s -> s.is(AscensionItems.SPLITTER.get()) && BOSS.equals(AscensionItems.bossOf(s)), tier.splitters()));
        return paid;
    }
}
```

If `AscensionTier.costText(int, int)` is not public, make it public (a one-word change; its javadoc already describes it as a shared format).

Create `src/main/java/com/celestialascent/zenith/ZenithStart.java`:

```java
package com.celestialascent.zenith;

import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.Travel;
import com.celestialascent.trial.TrialArena;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialStart;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/** Starting an ascent (B3a decision I): a ZENITH run through TrialStart with the Zenith's terms. */
public final class ZenithStart {
    private ZenithStart() {}

    /** From the Ascension Altar at {@code altarPos}: the Zenith dimension, its grid, its timings, the tier the starter chose there. */
    public static @Nullable TrialRun start(ServerPlayer starter, BlockPos altarPos) {
        ServerLevel here = starter.serverLevel();
        AscensionTier tier = here.getBlockEntity(altarPos) instanceof AscensionAltar.Holder holder
                ? AscensionAltar.selected(holder.tierSelections(), starter, ZenithTerms.BOSS) : AscensionTier.I;
        return start(starter, GlobalPos.of(here.dimension(), altarPos), starter.server.getLevel(Travel.ZENITH), tier,
                TrialArena.Grid.DEFAULT, TrialTimings.ZENITH);
    }

    /** The start in any level and grid (the tests use the test level); tier I whenever tiers are off. */
    public static @Nullable TrialRun start(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, AscensionTier tier,
                                           TrialArena.Grid grid, TrialTimings timings) {
        return TrialStart.tryStart(starter, altar, arena, ZenithTerms.INSTANCE, AscensionTier.enabled() ? tier : AscensionTier.I, grid, timings);
    }
}
```

- [ ] **Step 5: The altar block and its entity**

Create `src/main/java/com/celestialascent/zenith/AscensionAltarBlock.java`:

```java
package com.celestialascent.zenith;

import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.core.station.StationBlock;
import com.celestialascent.core.station.StationType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/**
 * The Ascension Altar (B3a decision I): still the Ascendant armor's station, and the First Ascendant's summoning block. A
 * right-click with a Zenith Sigil in the main hand starts an ascent; sneak + right-click cycles his tier
 * (AscensionAltar.sneakCycle, before this); any other right-click opens the station's menu.
 */
public class AscensionAltarBlock extends StationBlock implements AscensionAltar.SummoningBlock {
    public AscensionAltarBlock(Properties props, Supplier<StationType> type) {
        super(props, type);
    }

    @Override
    public @Nullable ResourceLocation ascensionBoss(BlockState state) {
        return ZenithTerms.BOSS;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                                              BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || !stack.is(Ascendant.ZENITH_SIGIL.get())) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide && player instanceof ServerPlayer sp) ZenithStart.start(sp, pos);
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
```

In `src/main/java/com/celestialascent/abyss/Abyss.java`, `ASCENSION_ALTAR` keeps its field type and properties; its supplier builds the new block:

```java
    public static final DeferredBlock<StationBlock> ASCENSION_ALTAR = Stations.<StationBlock>register("ascension_altar",
            () -> new com.celestialascent.zenith.AscensionAltarBlock(BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).strength(8f, 3600000f)
                    .sound(SoundType.AMETHYST).requiresCorrectToolForDrops().noOcclusion().lightLevel(s -> 15), () -> ASCENSION));
```

In `src/main/java/com/celestialascent/core/station/StationBlockEntity.java`:
1. `public class StationBlockEntity extends BlockEntity` becomes `public class StationBlockEntity extends BlockEntity implements com.celestialascent.boss.ascension.AscensionAltar.Holder`.
2. Add the field and accessor after `private boolean conditionOk = true;`:

```java
    /** Each player's tier at this station, used where the station is a summoning block (the Ascension Altar, B3a decision I). */
    private final com.celestialascent.boss.ascension.TierSelections tiers = new com.celestialascent.boss.ascension.TierSelections();

    @Override
    public com.celestialascent.boss.ascension.TierSelections tierSelections() {
        return tiers;
    }
```

3. In `saveAdditional` after `tag.putInt("Progress", progress);` add `tiers.save(tag);`; in `loadAdditional` after `active = tag.getBoolean("Active");` add `tiers.load(tag);` (a save without the key loads with no choices: check `TierSelections.load` tolerates the missing key, as `SummonAltarBlock.AltarEntity`'s old saves rely on).

- [ ] **Step 6: Texts, the Codex tip and its test**

In `LangGen.zenith()` (Task 4) add:

```java
        add("zenith.celestialascent.refuse.dead_or_spectating", "You cannot ascend while dead or spectating.");
        add("zenith.celestialascent.refuse.dimension", "This server has no Zenith dimension.");
        add("zenith.celestialascent.refuse.away", "You are not at this altar: ascend from beside it.");
        add("zenith.celestialascent.refuse.running", "An ascent is already under way from this altar.");
        add("zenith.celestialascent.refuse.in_run", "You are already in a Trial or an ascent.");
        add("zenith.celestialascent.refuse.full", "Every throne of the Zenith is in use.");
        add("zenith.celestialascent.refuse.arena", "The Zenith's throne could not be built.");
        add("zenith.celestialascent.refuse.not_worthy", "Only those who defeated the Void Sovereign may ascend.");
        add("zenith.celestialascent.refuse.left_out", "Only those who defeated the Void Sovereign may ascend.");
        add("zenith.celestialascent.refuse.tier", "%s is not unlocked for the First Ascendant yet.");
        add("zenith.celestialascent.refuse.sigil", "You need a Zenith Sigil to ascend.");
        add("zenith.celestialascent.refuse.missing", "%s – missing: %s");
```

In `LangGenDe.zenith()` add:

```java
        de("zenith.celestialascent.refuse.dead_or_spectating", "Tot oder als Zuschauer kannst du nicht aufsteigen.");
        de("zenith.celestialascent.refuse.dimension", "Dieser Server hat keine Zenitdimension.");
        de("zenith.celestialascent.refuse.away", "Du bist nicht an diesem Altar: Steig direkt neben ihm auf.");
        de("zenith.celestialascent.refuse.running", "Von diesem Altar aus läuft bereits ein Aufstieg.");
        de("zenith.celestialascent.refuse.in_run", "Du bist bereits in einer Prüfung oder einem Aufstieg.");
        de("zenith.celestialascent.refuse.full", "Alle Throne des Zenits sind belegt.");
        de("zenith.celestialascent.refuse.arena", "Der Thron des Zenits konnte nicht gebaut werden.");
        de("zenith.celestialascent.refuse.not_worthy", "Nur wer den Leerenherrscher besiegt hat, darf aufsteigen.");
        de("zenith.celestialascent.refuse.left_out", "Nur wer den Leerenherrscher besiegt hat, darf aufsteigen.");
        de("zenith.celestialascent.refuse.tier", "%s ist für den Ersten Aufgestiegenen noch nicht freigeschaltet.");
        de("zenith.celestialascent.refuse.sigil", "Zum Aufsteigen brauchst du ein Zenitsiegel.");
        de("zenith.celestialascent.refuse.missing", "%s – fehlt: %s");
```

(`refuse.off` is never built: `ZenithTerms.off()` is always false.)

In `src/main/java/com/celestialascent/guide/GuideChapters.java` replace the `choose.altar` tip's two strings:

EN: `"The Ascension Altar is the Ascendant armor's station and the First Ascendant's summoning block: sneak and right-click it to choose his tier, use a Zenith Sigil on it to ascend, and right-click it with anything else to open the station."`

DE: `"Der Aufstiegsaltar ist die Station der Aufgestiegenen Rüstung und der Beschwörungsblock des Ersten Aufgestiegenen: Schleiche und klicke mit Rechts darauf, um seine Stufe zu wählen, benutze ein Zenitsiegel darauf, um aufzusteigen, und klicke mit allem anderen mit Rechts darauf, um die Station zu öffnen."`

In `GuideTests` (:442-448) replace the comment, the `assertFalse` and the two `startsWith` checks by:

```java
        // The Ascension Altar, the Ascendant armor's station, is the First Ascendant's summoning block (B3a decision I): a tip says so.
        h.assertTrue(Abyss.ASCENSION_ALTAR.get() instanceof com.celestialascent.boss.ascension.AscensionAltar.SummoningBlock, "the Ascension Altar is a summoning block");
        String altar = en.get(p + "choose.altar"), altarDe = de.get(p + "choose.altar");
        h.assertTrue(altar != null && altar.startsWith("The " + en.get("block.celestialascent.ascension_altar")
                + " is the Ascendant armor's station and the First Ascendant's summoning block"), "the altar's tip: " + altar);
        h.assertTrue(altarDe != null && altarDe.startsWith("Der " + de.get("block.celestialascent.ascension_altar")
                + " ist die Station der Aufgestiegenen Rüstung und der Beschwörungsblock des Ersten Aufgestiegenen"), "the German altar's tip: " + altarDe);
```

- [ ] **Step 7: Datagen**

Run: `./gradlew runData`, then `git status --short`.
Expected besides this task's sources: only `src/generated/resources/assets/celestialascent/lang/en_us.json` and `de_de.json` modified.

- [ ] **Step 8: Run the new tests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_start:'`
Expected: `All 7 required tests passed :)`.

- [ ] **Step 9: Mutation check**

In `ZenithTerms.mayGo` return `true`; run `./gradlew runGameTestServer -PtestOnly='^b3a_start:'`.
Expected: FAIL in `whoGoesUp` ("the starter and the friend go") and `zenithTermsAndCreative`. Restore; rerun: pass.

- [ ] **Step 10: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1703 required tests passed :)` (the `AscensionAltarTests` of the other summoning blocks pass unchanged; `GuideTests` with the new tip).

- [ ] **Step 11: Encodings check** (header).

- [ ] **Step 12: Commit**

Message file `...\scratchpad\b3a\t07\msg.txt` (UTF-8, LF):

```
B3a Task 7: the ascent starts at the Ascension Altar

The Ascension Altar becomes the First Ascendant's summoning block and
keeps being the station: its entity keeps each player's tier (old saves
load), sneak + right-click cycles it, a Zenith Sigil in the main hand
starts a ZENITH run through TrialStart with the Zenith's terms (the Void
Sovereign beaten, the tier unlocked, a sigil plus the tier's cost, free
in creative, tier I with tiers off). Only those who beat the Sovereign
go up; the Trial's switch does not gate it.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/zenith src/main/java/com/celestialascent/abyss/Abyss.java src/main/java/com/celestialascent/core/station/StationBlockEntity.java src/main/java/com/celestialascent/trial/TrialTimings.java src/main/java/com/celestialascent/guide/GuideChapters.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/main/java/com/celestialascent/test src/generated/resources src/main/java/com/celestialascent/boss/ascension/AscensionTier.java && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t07/msg.txt`

(`AscensionTier.java` only if Step 4 made `costText` public; check `git status --short` shows nothing left over.)

---

### Task 8: The Zenith run's flow and his loot

Decisions D4, H. A ZENITH run arrives with its own bar ("The First Ascendant · 5 s"), spawns the knight on the dais facing south with his run id, hides its bar in the fight and after it, counts the return down on the action bar once a second, and fails, stops, crashes and logs out as the Trial's runs do. His loot goes to each participant still alive and in the arena at the payout, through the give/owe path, never onto the floor; the rest of `CelestialBoss` keeps dropping as before (a small hook).

**Files:**
- Modify: `src/main/java/com/celestialascent/boss/CelestialBoss.java` (`giveLoot`)
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (`giveLoot` in a Zenith run)
- Modify: `src/main/java/com/celestialascent/trial/TrialRewards.java` (`giveOrOwe`)
- Modify: `src/main/java/com/celestialascent/trial/TrialFlow.java` (`syncBar` for ZENITH)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java`, `LangGenDe.java` (the bar and the return line)
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (`K_Z_ARRIVAL`, `K_Z_WIN`, `K_Z_LOST`, `K_Z_STALE`, `K_Z_STOP`, `K_Z_CRASH`, `K_Z_LOGOUT`)
- Test: `src/main/java/com/celestialascent/test/ZenithFlowTests.java` (batches `b3a_flow` (6 tests) and `b3a_flow_crash` (1 test): the crash test aborts every run on the server, so it runs alone, as B2b's `b2b_crash`)

- [ ] **Step 1: Write the failing tests**

In `TrialTestKit.java` add: `static final int K_Z_ARRIVAL = 64, K_Z_WIN = 69, K_Z_LOST = 81, K_Z_STALE = 82, K_Z_STOP = 83, K_Z_CRASH = 84, K_Z_LOGOUT = 85;`

Add to `ZenithTestKit.java` (imports `com.celestialascent.boss.CelestialBoss`, `com.celestialascent.boss.difficulty.BossTuning`, `com.celestialascent.ascendant.FirstAscendant`, `net.minecraft.core.BlockPos`, `java.util.List`):

```java
    /**
     * A ZENITH run on the placed throne at test {@code k}'s grid (ZENITH_FAST), the players on the pad, held by the test. The
     * knight, once he comes, has no AI: the tests drive him, and from Task 10 on his attacks would hit the test players once
     * their own 60 unhurtable ticks are over. Call it at the test's start (it registers a tick callback).
     */
    static TrialRun throneRun(GameTestHelper h, int k, GlobalPos altar, List<net.minecraft.world.item.ItemStack> paid, ServerPlayer... players) {
        TrialTestKit.zenithArena(h, k);
        TrialRun run = TrialTestKit.zenithRun(h, k, altar, AscensionTier.I, TrialTimings.ZENITH_FAST, paid, players);
        h.onEachTick(() -> {
            FirstAscendant knight = knight(h, run);
            if (knight != null && !knight.isNoAi()) knight.setNoAi(true);
        });
        return run;
    }

    /** The run's knight once he stands in the arena, or null. */
    static @Nullable FirstAscendant knight(GameTestHelper h, TrialRun run) {
        CelestialBoss b = run.currentBoss(h.getLevel());
        return b instanceof FirstAscendant k ? k : null;
    }

    /** Each player hits him once (the 8 % cap, after his armor), then the first strikes past the break: he dies, every
     *  player has a share. Raw damage and no safety net first (legacy tuning, as AscendantKitTests.knight): the run's
     *  knight keeps the Standard preset's net, which would hold all but ~2 % of these same-tick hits back. */
    static void defeat(FirstAscendant k, ServerPlayer... players) {
        k.retune(BossTuning.legacy().withPerPlayer(0));
        k.skipIntro();
        k.setHealth(k.getMaxHealth() * (0.40f + 0.065f * players.length + 0.02f));
        for (ServerPlayer p : players) {
            k.invulnerableTime = 0;
            k.hurt(p.damageSources().playerAttack(p), 1e6f);
        }
        k.invulnerableTime = 0;
        k.hurt(players[0].damageSources().playerAttack(players[0]), 1e6f);
    }
```

Create `src/main/java/com/celestialascent/test/ZenithFlowTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.trial.TrialEvents;
import com.celestialascent.trial.TrialFlow;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** B3a Task 8 (decisions D4, H): a ZENITH run from arrival to return, its failure, stop, crash and logout, and his loot. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ZenithFlowTests {
    private ZenithFlowTests() {}

    static final String FLOW = "b3a_flow";

    /** ARRIVING shows the Zenith's bar; then the knight stands on the dais facing south, linked by his run id, and the bar hides. */
    @GameTest(template = CoreTests.FLOOR, batch = FLOW, timeoutTicks = 200)
    public static void arrivalThenTheKnightOnTheDais(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_Z_ARRIVAL, altar, List.of(), p);
        TrialFlow.tick(h.getLevel().getServer());
        h.assertTrue(run.bar().isVisible(), "the bar shows while arriving");
        CoreTests.eq(h, "zenith.celestialascent.bar.arrival", ZenithTestKit.key(run.bar().getName()), "the Zenith's own bar");
        h.succeedWhen(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            h.assertTrue(k != null, "the knight came");
            CoreTests.eq(h, TrialRun.Phase.FIGHT, run.phase(), "the fight");
            Vec3 want = run.arena().bossSpawn();
            h.assertTrue(k.position().distanceTo(want) < 0.6, "on the dais in front of the throne: " + k.position() + " / " + want);
            CoreTests.eq(h, 0f, net.minecraft.util.Mth.wrapDegrees(k.getYRot()), "facing south");
            CoreTests.eq(h, run.id(), k.runId(), "his own run link");
            CoreTests.eq(h, null, k.rushRun(), "no rush flag");
            h.assertFalse(run.bar().isVisible(), "the run's bar hides in the fight");
        });
    }

    /** His death hands each participant his loot once (inventory, nothing on the floor), no Trial reward; the return counts down and sends them home. */
    @GameTest(template = CoreTests.FLOOR, batch = FLOW, timeoutTicks = 500)
    public static void winHandsTheLootOnceAndReturns(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer a = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer b = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_Z_WIN, altar, List.of(), a, b);
        boolean[] struck = {false}, returning = {false};
        h.onEachTick(() -> {
            if (run.phase() == TrialRun.Phase.RETURNING) {
                // Checked before the return: TrialFlow.end discards whatever lies in the arena (decision D4).
                returning[0] = true;
                CoreTests.eq(h, 0, level.getEntitiesOfClass(ItemEntity.class, run.arena().box(),
                        e -> e.getItem().is(Ascendant.SPARK_OF_THE_FIRST.get())).size(), "no Spark on the floor while returning");
            }
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (struck[0] || k == null || k.tickCount < 1) return;
            struck[0] = true;
            ZenithTestKit.defeat(k, a, b);
        });
        h.succeedWhen(() -> {
            h.assertTrue(struck[0], "the knight came and fell");
            h.assertTrue(TrialRuns.get(level.getServer()).byId(run.id()) == null, "the run ended after the return");
            for (ServerPlayer p : List.of(a, b)) {
                CoreTests.eq(h, 1, sparks(p), p.getGameProfile().getName() + " has one Spark of the First");
                h.assertTrue(Bosses2Tests.received(p, "zenith.celestialascent.return"), "the return counted down on the action bar");
                h.assertFalse(Bosses2Tests.received(p, "trial.celestialascent.won"), "no Trial win line");
                h.assertTrue(p.position().distanceTo(Vec3.atCenterOf(altar.pos())) < 4, "back beside the altar");
            }
            h.assertTrue(returning[0], "the floor was checked for Sparks while returning");
        });
    }

    private static int sparks(ServerPlayer p) {
        return com.celestialascent.boss.ascension.AscensionAltar.count(p, s -> s.is(Ascendant.SPARK_OF_THE_FIRST.get()));
    }

    /** Nobody left in the arena before his death: the ascent fails, he is discarded, the slot is free, the costs are spent. */
    @GameTest(template = CoreTests.FLOOR, batch = FLOW, timeoutTicks = 200)
    public static void nobodyLeftFailsTheAscent(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        List<ItemStack> paid = List.of(new ItemStack(Ascendant.ZENITH_SIGIL.get()));
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_Z_LOST, altar, paid, p);
        FirstAscendant[] k = {null};
        h.onEachTick(() -> {
            if (k[0] != null || ZenithTestKit.knight(h, run) == null) return;
            k[0] = ZenithTestKit.knight(h, run);
            p.teleportTo(h.getLevel(), altar.pos().getX() + 0.5, altar.pos().getY() + 1, altar.pos().getZ() + 0.5, 0, 0); // out of the arena
        });
        h.succeedWhen(() -> {
            h.assertTrue(k[0] != null && k[0].isRemoved(), "the knight is discarded");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run is over");
            h.assertTrue(Bosses2Tests.received(p, "zenith.celestialascent.left_arena") || Bosses2Tests.received(p, "zenith.celestialascent.failed"),
                    "the player is told");
            CoreTests.eq(h, List.of(), PendingItems.get(server).of(p.getUUID()), "the sigil is spent");
        });
    }

    /** A knight whose run is gone (a chunk loaded after the run ended) is discarded as he joins. */
    @GameTest(template = CoreTests.FLOOR, batch = FLOW, timeoutTicks = 200)
    public static void staleKnightIsDiscarded(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_Z_STALE, altar, List.of(), p);
        CompoundTag[] saved = {null};
        FirstAscendant[] back = {null};
        h.onEachTick(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (saved[0] == null && k != null) {
                saved[0] = k.saveWithoutId(new CompoundTag());
                TrialFlow.fail(level.getServer(), run); // the run ends while his chunk is away
                FirstAscendant again = Ascendant.FIRST_ASCENDANT.get().create(level);
                again.load(saved[0]);
                again.setUUID(java.util.UUID.randomUUID());
                level.addFreshEntity(again);
                back[0] = again;
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(back[0] != null, "the knight came back");
            CoreTests.eq(h, run.id(), back[0].runId(), "with his old run id");
            h.assertTrue(back[0].isRemoved(), "and is discarded on join");
        });
    }

    /** A server stop during the fight: the run aborted, the knight gone, what was paid owed back once, a return at the next login. */
    @GameTest(template = CoreTests.FLOOR, batch = FLOW, timeoutTicks = 200)
    public static void stopRefundsWhatWasPaid(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        List<ItemStack> paid = List.of(new ItemStack(Ascendant.ZENITH_SIGIL.get()), new ItemStack(AscensionItems.SEAL.get()));
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_Z_STOP, altar, paid, p);
        FirstAscendant[] k = {null};
        h.onEachTick(() -> {
            if (k[0] != null || ZenithTestKit.knight(h, run) == null) return;
            k[0] = ZenithTestKit.knight(h, run);
            TrialFlow.abortAtStop(server, run);
        });
        h.succeedWhen(() -> {
            h.assertTrue(k[0] != null && k[0].isRemoved(), "the knight is gone");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run was aborted");
            h.assertTrue(TrialSaveTests.same(paid, PendingItems.get(server).of(p.getUUID())), "the sigil and the seal owed back");
            CoreTests.eq(h, altar, TrialRuns.get(server).pendingReturns().get(p.getUUID()), "a return at the next login");
        });
    }

    /**
     * A crash: the ZENITH run saved on disk comes back at the start and is aborted there, once, with its refund. In its own
     * batch: TrialEvents.started aborts every run on the server (as B2b's b2b_crash).
     */
    @GameTest(template = CoreTests.FLOOR, batch = FLOW + "_crash", timeoutTicks = 200)
    public static void crashRefundsAtTheNextStart(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        List<ItemStack> paid = List.of(new ItemStack(Ascendant.ZENITH_SIGIL.get()));
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_Z_CRASH, altar, paid, p);
        FirstAscendant[] k = {null};
        h.onEachTick(() -> {
            if (k[0] != null || ZenithTestKit.knight(h, run) == null) return;
            k[0] = ZenithTestKit.knight(h, run);
            CompoundTag saved = TrialRuns.get(server).save(new CompoundTag(), level.registryAccess());
            server.overworld().getDataStorage().set(TrialRuns.NAME, TrialRuns.load(saved, level.registryAccess()));
            TrialEvents.started(server);
            TrialEvents.started(server);
        });
        h.succeedWhen(() -> {
            h.assertTrue(k[0] != null && k[0].isRemoved(), "the knight is gone");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the saved ZENITH run was found and aborted");
            CoreTests.eq(h, 1, PendingItems.get(server).of(p.getUUID()).stream().mapToInt(ItemStack::getCount).sum(), "the sigil owed back, once");
        });
    }

    /** A logout inside the arena: out of the run, and the next login puts the player beside the Ascension Altar. */
    @GameTest(template = CoreTests.FLOOR, batch = FLOW, timeoutTicks = 200)
    public static void logoutInsideReturnsToTheAltar(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer friend = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_Z_LOGOUT, altar, List.of(), p, friend);
        boolean[] out = {false};
        h.onEachTick(() -> {
            if (out[0] || ZenithTestKit.knight(h, run) == null) return;
            out[0] = true;
            TrialEvents.onLogout(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent(p));
        });
        h.succeedWhen(() -> {
            h.assertTrue(out[0], "the logout came in the fight");
            h.assertFalse(run.isActive(p.getUUID()), "out of the run");
            CoreTests.eq(h, altar, TrialRuns.get(server).pendingReturns().get(p.getUUID()), "a return at the next login");
            h.assertTrue(run.isActive(friend.getUUID()), "the friend fights on");
        });
    }
}
```

Before running, check three names against the B2b tests that do the same for rushes (`TrialRuleTests`, `TrialRunTests`), and use theirs if they differ: `TrialSaveTests.same`, `TrialEvents.started`, and the logout handler `TrialEvents.onLogout` (B2b's logout test shows how it fires the logout for a mock player). The win test's 500 ticks cover the DEATH scene (140), the arrival (5) and the return (20).

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_flow' 2>&1 | tee <scratch>/t08/red.log | tail -30` (no colon: the regex also matches `b3a_flow_crash:`)
Expected: `arrivalThenTheKnightOnTheDais` fails on "the Zenith's own bar" (the bar reads `trial.celestialascent.bar.first`), `winHandsTheLootOnceAndReturns` on "has one Spark" or "the return counted down"; the other five may already pass (Tasks 2 to 4 built them); report which.

- [ ] **Step 3: The loot hook**

In `src/main/java/com/celestialascent/boss/CelestialBoss.java`, in `dropFromLootTable`, both

```java
                if (here) giveOwned(sl, sp, stack);
                else hold(dropOwned(sl, id, dropSpot.pos(), stack), dropSpot).lifespan = OWNED_AT_BOSS_LIFESPAN;
```

(the loot table's loop and the tier rewards' loop) become `giveLoot(sl, id, sp, here, stack);`, and after the method add:

```java
    /**
     * Hands one stack of a loot recipient's share over (B3a decision H): at the feet of a recipient here and alive
     * ({@link #giveOwned}), else at the drop spot, owned by them, as every boss has always done. The First Ascendant
     * overrides it in a Zenith run: his loot goes through the Trial's give/owe path, never onto the floor.
     */
    protected void giveLoot(ServerLevel sl, UUID id, @Nullable ServerPlayer sp, boolean here, ItemStack stack) {
        if (here) giveOwned(sl, sp, stack);
        else hold(dropOwned(sl, id, dropSpot.pos(), stack), dropSpot).lifespan = OWNED_AT_BOSS_LIFESPAN;
    }
```

(`@Nullable` is the annotation the file already imports; use the fully qualified `org.jetbrains.annotations.Nullable` if it does not.)

In `src/main/java/com/celestialascent/trial/TrialRewards.java` add:

```java
    /**
     * {@link #give} for code outside the Trial: the First Ascendant's loot in a Zenith run (B3a decision H): the inventory
     * first, the rest owed (PendingItems), delivered outside the arena; a dead player's all owed.
     */
    public static void giveOrOwe(ServerPlayer p, ItemStack stack) {
        give(p, stack);
    }
```

In `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` add (imports `com.celestialascent.trial.TrialRewards`, `com.celestialascent.trial.TrialRun`, `com.celestialascent.trial.TrialRuns`, `net.minecraft.server.level.ServerLevel`, `net.minecraft.server.level.ServerPlayer`, `net.minecraft.world.item.ItemStack`):

```java
    /**
     * In a Zenith run (B3a decision H) each participant's loot goes through the Trial's give/owe path: only to one still
     * active in the run, alive and inside the arena at the payout; never onto the floor. Summoned outside a run: as every boss.
     */
    @Override
    protected void giveLoot(ServerLevel sl, UUID id, @Nullable ServerPlayer sp, boolean here, ItemStack stack) {
        if (runId == null) {
            super.giveLoot(sl, id, sp, here, stack);
            return;
        }
        TrialRun run = TrialRuns.get(sl.getServer()).byId(runId);
        if (run == null || sp == null || !sp.isAlive() || !run.isActive(id) || !sp.level().dimension().equals(run.arena().level())
                || !run.arena().inside(sp.position())) {
            return;
        }
        TrialRewards.giveOrOwe(sp, stack);
    }
```

- [ ] **Step 4: The bar and the return line**

In `src/main/java/com/celestialascent/trial/TrialFlow.java`, `syncBar`: after `int seconds = (int) ((left + 19) / 20);` insert:

```java
        if (run.kind() == TrialRun.Kind.ZENITH) { // B3a decision D4: its bar only while arriving; the return on the action bar
            if (run.phase() == TrialRun.Phase.ARRIVING) {
                show(bar, Component.translatable("zenith.celestialascent.bar.arrival",
                        Component.translatable("boss." + TrialRun.ZENITH_BOSS.getNamespace() + "." + TrialRun.ZENITH_BOSS.getPath() + ".the"), seconds),
                        left, run.timings().arrival());
            } else {
                bar.setVisible(false);
            }
            if (run.phase() == TrialRun.Phase.RETURNING && left > 0 && left % 20 == 0) {
                Component line = Component.translatable("zenith.celestialascent.return", seconds).withStyle(ChatFormatting.GOLD);
                for (ServerPlayer p : online(server, run.active())) p.displayClientMessage(line, true);
            }
            return;
        }
```

and in its javadoc add "; a ZENITH run's only while arriving, its return counted down on the action bar once a second".

In `LangGen.zenith()` add `add("zenith.celestialascent.bar.arrival", "%s · %s s");` and `add("zenith.celestialascent.return", "Return in %s s");`; in `LangGenDe.zenith()` add `de("zenith.celestialascent.bar.arrival", "%s · %s s");` and `de("zenith.celestialascent.return", "Rückkehr in %s s");`.

- [ ] **Step 5: Datagen**

Run: `./gradlew runData`, then `git status --short`.
Expected besides this task's sources: only the two lang files modified.

- [ ] **Step 6: Run the new tests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_flow'` (both batches, `b3a_flow` and `b3a_flow_crash`)
Expected: `All 7 required tests passed :)`.

- [ ] **Step 7: Mutation check**

In `FirstAscendant.giveLoot` call `super.giveLoot(sl, id, sp, here, stack)` instead of `TrialRewards.giveOrOwe(sp, stack)`; run `./gradlew runGameTestServer -PtestOnly='winhandsthelootonceandreturns'`.
Expected: FAIL in `winHandsTheLootOnceAndReturns` ("no Spark on the floor while returning" or "has one Spark of the First"): the default drops it at the player's feet (`giveOwned`), and test players never pick items up (they run no `Player.tick`). Restore the call; rerun: pass.

- [ ] **Step 8: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1710 required tests passed :)` (every boss's own loot tests unchanged: the hook's default is the old code).

- [ ] **Step 9: Encodings check** (header).

- [ ] **Step 10: Commit**

Message file `...\scratchpad\b3a\t08\msg.txt` (UTF-8, LF):

```
B3a Task 8: the Zenith run's flow and his loot

A ZENITH run arrives with its own bar, spawns the knight on the dais
with his run id, hides its bar in the fight and counts the return down
on the action bar. His loot goes to each participant still in the run,
alive and in the arena, through the Trial's give/owe path (a small
giveLoot hook in CelestialBoss; the default is the old drop). Tests for
failure, stop, crash, logout and the stale knight.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/boss/CelestialBoss.java src/main/java/com/celestialascent/ascendant/FirstAscendant.java src/main/java/com/celestialascent/trial/TrialRewards.java src/main/java/com/celestialascent/trial/TrialFlow.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/main/java/com/celestialascent/test src/generated/resources && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t08/msg.txt`

---

### Task 9: The bound sky and the fall rescue

Decision G and C's box rule. One idempotent tick per player binds the sky inside an active ZENITH run's arena (a transient −1 `ADD_MULTIPLIED_TOTAL` modifier on `NeoForgeMod.CREATIVE_FLIGHT`, flight and glide stopped through one helper shared with Grounded) and releases it on every way out. Below the floor − 12 the fall rescue puts a player on the nearest safe floor, central island first, for `min(maxHealth / 5, health − 1)` of a new damage type that never kills, and not twice in 10 ticks. The rescue runs in the player's tick before the run's step, so a rescued player stays in the run.

**Files:**
- Create: `src/main/java/com/celestialascent/ascendant/SkyBinding.java`
- Create: `src/main/java/com/celestialascent/zenith/FallRescue.java`
- Create: `src/main/java/com/celestialascent/zenith/ZenithFallDamage.java`
- Create: `src/main/java/com/celestialascent/zenith/ZenithEvents.java`
- Modify: `src/main/java/com/celestialascent/zenith/ZenithArena.java` (`safeFloor`, `RESCUE_BELOW`)
- Modify: `src/main/java/com/celestialascent/effects/GroundedEffect.java` (`stopFlight`)
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (`ASCENDED`)
- Modify: `src/main/java/com/celestialascent/datagen/DataGen.java` (the damage type), `DamageTypeTagGen.java`, `LangGen.java`, `LangGenDe.java`
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (`K_SKY_BOUND` … `K_RESCUE_STAYS`)
- Test: `src/main/java/com/celestialascent/test/SkyTests.java` (batch `b3a_sky`, 6 tests)

- [ ] **Step 1: Write the failing tests**

In `TrialTestKit.java` add: `static final int K_SKY_BOUND = 86, K_SKY_RELEASED = 87, K_RESCUE = 88, K_RESCUE_NEVER_KILLS = 89, K_RESCUE_STAYS = 90;`

Create `src/main/java/com/celestialascent/test/SkyTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.SkyBinding;
import com.celestialascent.trial.TrialFlow;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialTimings;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.zenith.FallRescue;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** B3a Task 9 (decision G): the bound sky and the fall rescue. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class SkyTests {
    private SkyTests() {}

    static final String SKY = "b3a_sky";

    /** A player in the full Ascendant set (its flight bonus applied as its tick would). */
    static void ascendantSet(ServerPlayer p) {
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Abyss.ASC_HELMET.get()));
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Abyss.ASC_CHESTPLATE.get()));
        p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Abyss.ASC_LEGGINGS.get()));
        p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Abyss.ASC_BOOTS.get()));
        ArmorSets.syncBonuses(p);
    }

    static boolean mayFly(ServerPlayer p) {
        return p.getAttributeValue(NeoForgeMod.CREATIVE_FLIGHT) > 0;
    }

    /** Arriving in the arena binds the sky: the Ascendant set's flight is off, a flight is stopped, the player is told once. */
    @GameTest(template = CoreTests.FLOOR, batch = SKY, timeoutTicks = 100)
    public static void boundOnArrival(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer creative = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        ascendantSet(p);
        h.assertTrue(mayFly(p), "the Ascendant set flies");
        TrialRun run = TrialTestKit.zenithRun(h, TrialTestKit.K_SKY_BOUND, altar, AscensionTier.I, TrialTimings.ZENITH_FAST, List.of(), p, creative);
        creative.setGameMode(GameType.CREATIVE);
        p.getAbilities().flying = true;
        SkyBinding.tick(p);
        SkyBinding.tick(creative);
        h.assertTrue(SkyBinding.bound(p), "bound in the arena");
        h.assertFalse(mayFly(p), "the set's flight is off");
        h.assertFalse(p.getAbilities().flying, "the flight stopped");
        h.assertTrue(Bosses2Tests.received(p, "message.celestialascent.zenith.sky_bound"), "told so");
        SkyBinding.tick(p);
        h.assertTrue(SkyBinding.bound(p), "a second tick changes nothing");
        h.assertFalse(SkyBinding.bound(creative), "creative players are never bound");
        h.assertTrue(creative.getAttribute(NeoForgeMod.CREATIVE_FLIGHT).getModifier(SkyBinding.MODIFIER) == null, "and carry no modifier");
        CoreTests.removePlayers(h, p, creative);
        h.succeed();
    }

    /** Leaving the arena, leaving the run and his stage 5 each release the sky at the next tick. */
    @GameTest(template = CoreTests.FLOOR, batch = SKY, timeoutTicks = 200)
    public static void releasedOnEveryWayOut(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer q = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        ascendantSet(p);
        ascendantSet(q);
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_SKY_RELEASED, altar, List.of(), p, q);
        Vec3 in = p.position();
        SkyBinding.tick(p);
        h.assertFalse(mayFly(p), "bound");
        p.teleportTo(level, in.x + 60, in.y, in.z, 0, 0);
        SkyBinding.tick(p);
        h.assertTrue(mayFly(p), "out of the box: free");
        p.teleportTo(level, in.x, in.y, in.z, 0, 0);
        SkyBinding.tick(p);
        h.assertFalse(mayFly(p), "back in: bound again");
        TrialFlow.leave(p, false);
        SkyBinding.tick(p);
        h.assertTrue(mayFly(p), "out of the run: free");
        boolean[] checked = {false};
        h.onEachTick(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (checked[0] || k == null) return;
            checked[0] = true;
            SkyBinding.tick(q);
            h.assertFalse(mayFly(q), "bound while he fights in his realms");
            CompoundTag t = k.saveWithoutId(new CompoundTag());
            t.putInt("Phase", FirstAscendant.ASCENDED);
            k.load(t);
            SkyBinding.tick(q);
            h.assertTrue(mayFly(q), "his stage 5 frees the sky (B3b)");
        });
        h.succeedWhen(() -> h.assertTrue(checked[0], "the knight came"));
    }

    /** Below the floor - 12 a player lands on the central island's floor and pays a fifth of their health. */
    @GameTest(template = CoreTests.FLOOR, batch = SKY, timeoutTicks = 200)
    public static void fallRescueLandsOnTheFloor(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_RESCUE, altar, List.of(), p);
        BlockPos c = run.centre();
        p.teleportTo(level, c.getX() + 12.5, c.getY() - 14, c.getZ() + 3.5, 0, 0);
        p.fallDistance = 14;
        h.succeedWhen(() -> {
            h.assertTrue(p.tickCount > 60, "past the test player's own 60 unhurtable ticks");
            h.assertTrue(FallRescue.tick(p), "rescued");
            CoreTests.eq(h, (double) c.getY(), p.getY(), "standing on the floor's top");
            h.assertTrue(Math.hypot(p.getX() - c.getX() - 0.5, p.getZ() - c.getZ() - 0.5) <= ZenithArena.CENTRAL_RADIUS, "on the central island");
            DifficultyWiringTests.near(h, 16, p.getHealth(), 1e-4, "a fifth of 20 health paid");
            CoreTests.eq(h, 0f, p.fallDistance, "no fall damage carried");
        });
    }

    /** The rescue never kills, and a second fall within 10 ticks is not caught; after that it is, for no health left to pay. */
    @GameTest(template = CoreTests.FLOOR, batch = SKY, timeoutTicks = 200)
    public static void fallRescueNeverKillsAndNeverTwice(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_RESCUE_NEVER_KILLS, altar, List.of(), p);
        BlockPos c = run.centre();
        long[] first = {-1};
        h.onEachTick(() -> {
            if (p.tickCount <= 60) return;
            long now = level.getGameTime();
            if (first[0] < 0) {
                p.setHealth(3);
                p.teleportTo(level, c.getX() + 0.5, c.getY() - 14, c.getZ() + 0.5, 0, 0);
                h.assertTrue(FallRescue.tick(p), "the first fall caught");
                DifficultyWiringTests.near(h, 1, p.getHealth(), 1e-4, "never below 1 health");
                p.teleportTo(level, c.getX() + 0.5, c.getY() - 14, c.getZ() + 0.5, 0, 0);
                h.assertFalse(FallRescue.tick(p), "not twice within 10 ticks");
                first[0] = now;
            } else if (now - first[0] == FallRescue.GUARD + 1) {
                h.assertTrue(FallRescue.tick(p), "caught again after the guard");
                h.assertTrue(p.isAlive(), "alive");
                DifficultyWiringTests.near(h, 1, p.getHealth(), 1e-4, "nothing left to pay");
                h.succeed();
            }
        });
    }

    /** A rescued player is still in the run after the run's step; one who falls out of the box unrescued is out of it. */
    @GameTest(template = CoreTests.FLOOR, batch = SKY, timeoutTicks = 200)
    public static void rescuedPlayerStaysInTheRun(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer q = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_RESCUE_STAYS, altar, List.of(), p, q);
        BlockPos c = run.centre();
        h.succeedWhen(() -> {
            h.assertTrue(p.tickCount > 60 && run.phase() == TrialRun.Phase.FIGHT, "the fight is on");
            p.teleportTo(level, c.getX() + 0.5, c.getY() - ZenithArena.RESCUE_BELOW - 2, c.getZ() + 0.5, 0, 0);
            q.teleportTo(level, c.getX() + 0.5, c.getY() - ZenithArena.BOX_BELOW - 2, c.getZ() + 0.5, 0, 0);
            FallRescue.tick(p); // the player tick (PlayerTickEvent.Pre) comes before the run's step (ServerTickEvent.Post)
            TrialFlow.tick(level.getServer());
            h.assertTrue(run.isActive(p.getUUID()), "the rescued player is still in the run");
            h.assertFalse(run.isActive(q.getUUID()), "one below the box is out of it");
        });
    }

    /** The geometry: the rescue line lies inside the box and below the floor; outside every run nothing is rescued. */
    @GameTest(template = CoreTests.FLOOR, batch = SKY)
    public static void theRescueLineLiesInsideTheBox(GameTestHelper h) {
        BlockPos c = new BlockPos(0, 101, 0);
        double line = c.getY() - ZenithArena.RESCUE_BELOW;
        h.assertTrue(ZenithArena.box(c).minY < line, "the box reaches below the rescue line");
        CoreTests.eq(h, 12.0, (c.getY() - 1) - line, "the line is the floor - 12");
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 6.5));
        Vec3 at = p.position().add(0, -30, 0);
        p.teleportTo(h.getLevel(), at.x, at.y, at.z, 0, 0);
        h.assertFalse(FallRescue.tick(p), "no run, not the Zenith: nothing happens");
        CoreTests.eq(h, at, p.position(), "the player stays");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }
}
```

If `Abyss.ASC_HELMET` and friends or `ArmorSets.syncBonuses(ServerPlayer)` are named differently, use the names `BenchGear.equip` uses.

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_sky:' 2>&1 | tee <scratch>/t09/red.log | tail -20`
Expected: compilation fails, `cannot find symbol` for `SkyBinding`, `FallRescue`, `ZenithArena.RESCUE_BELOW`, `FirstAscendant.ASCENDED`.

- [ ] **Step 3: The shared flight stop**

In `src/main/java/com/celestialascent/effects/GroundedEffect.java` add:

```java
    /**
     * Stops a player's glide and flight (either side), as Grounded does every tick; true if either was on. The bound sky of
     * the Zenith (B3a, ascendant.SkyBinding) uses it too, without the effect itself (milk would clear it).
     */
    public static boolean stopFlight(Player p) {
        boolean was = false;
        if (p.isFallFlying()) {
            p.stopFallFlying();
            was = true;
        }
        if (p.getAbilities().flying) {
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            was = true;
        }
        return was;
    }
```

and in `tick` replace the block

```java
            if (living instanceof Player p) {
                if (p.isFallFlying()) p.stopFallFlying();
                if (p.getAbilities().flying) {
                    p.getAbilities().flying = false;
                    p.onUpdateAbilities();
                }
            }
```

by `if (living instanceof Player p) stopFlight(p);` (the same behaviour; `GroundedTests` prove it).

- [ ] **Step 4: The damage type**

Create `src/main/java/com/celestialascent/zenith/ZenithFallDamage.java`:

```java
package com.celestialascent.zenith;

import com.celestialascent.CelestialAscent;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageScaling;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.level.Level;

/**
 * The fall rescue's cost, {@code celestialascent:zenith_fall} (B3a decision G): no blow of the boss (outside R1 to R3 and
 * BossTuning), never scaled by the difficulty; it passes armor, enchantments and effects and knocks nobody back (its
 * tags: datagen/DamageTypeTagGen). FallRescue never lets it kill.
 */
public final class ZenithFallDamage {
    private ZenithFallDamage() {}

    public static final ResourceKey<DamageType> TYPE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "zenith_fall"));

    /** Datagen: the damage type (its death message, never shown: {@code death.attack.celestialascent.zenith_fall}). */
    public static void bootstrap(BootstrapContext<DamageType> ctx) {
        ctx.register(TYPE, new DamageType(CelestialAscent.MODID + ".zenith_fall", DamageScaling.NEVER, 0.0f));
    }

    public static DamageSource of(Level level) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(TYPE));
    }
}
```

In `src/main/java/com/celestialascent/datagen/DataGen.java`, in the `DAMAGE_TYPE` bootstrap lambda, after `com.celestialascent.stars.SunFireDamage.bootstrap(ctx);` add `com.celestialascent.zenith.ZenithFallDamage.bootstrap(ctx);` (and "the Zenith's fall" in the comment's list).

In `src/main/java/com/celestialascent/datagen/DamageTypeTagGen.java`, in `addTags` (import `com.celestialascent.zenith.ZenithFallDamage`): add `ZenithFallDamage.TYPE` to the `NO_KNOCKBACK` and `BYPASSES_SHIELD` lines, and add:

```java
        // B3a: the fall rescue's cost passes armor, enchantments and effects (decision G).
        tag(DamageTypeTags.BYPASSES_ARMOR).add(ZenithFallDamage.TYPE);
        tag(DamageTypeTags.BYPASSES_ENCHANTMENTS).add(ZenithFallDamage.TYPE);
        tag(DamageTypeTags.BYPASSES_EFFECTS).add(ZenithFallDamage.TYPE);
```

- [ ] **Step 5: The safe floor**

In `src/main/java/com/celestialascent/zenith/ZenithArena.java` add (imports `net.minecraft.core.Direction`, `net.minecraft.server.level.ServerLevel`, `org.jetbrains.annotations.Nullable` if missing):

```java
    /** The fall rescue's line (decision G): a player below C.y - this (the floor - 12) is rescued. Above the box's bottom. */
    public static final int RESCUE_BELOW = 13;

    /**
     * The nearest standing spot of the arena (decision G): a solid top under two blocks of air, from the floor's top up to
     * six above, searched outward from C in square rings (the central island first), lowest first in each column; null if
     * the arena has none (it was never placed).
     */
    public static @Nullable Vec3 safeFloor(ServerLevel l, BlockPos centre) {
        for (int r = 0; r <= HALF; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    for (int dy = 0; dy <= 6; dy++) {
                        BlockPos feet = centre.offset(dx, dy, dz);
                        if (l.getBlockState(feet.below()).isFaceSturdy(l, feet.below(), Direction.UP) && l.getBlockState(feet).isAir()
                                && l.getBlockState(feet.above()).isAir()) {
                            return Vec3.atBottomCenterOf(feet);
                        }
                    }
                }
            }
        }
        return null;
    }
```

- [ ] **Step 6: The rescue, the binding, the events**

Create `src/main/java/com/celestialascent/zenith/FallRescue.java`:

```java
package com.celestialascent.zenith;

import com.celestialascent.core.Travel;
import com.celestialascent.trial.TrialFlow;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Zenith's fall rescue (B3a decision G): a player of an active ZENITH run inside its box, below the floor - 12, goes
 * to the arena's nearest safe floor (ZenithArena.safeFloor) and pays {@code min(maxHealth / 5, health - 1)} of
 * {@code zenith_fall}: never a death. Not twice within {@link #GUARD} ticks. A player in the Zenith dimension outside any
 * run (a stale chunk, a command) goes to their respawn point instead (planner's open question 8). It runs in the
 * player's tick, before the run's step (ZenithEvents), far above the void and the armor sets' void rescue. Pets and items
 * are not rescued.
 */
public final class FallRescue {
    private FallRescue() {}

    /** Ticks after a rescue in which the same player is not rescued again. */
    public static final int GUARD = 10;
    private static final Map<UUID, Long> LAST = new ConcurrentHashMap<>();

    /** One check of a player; true if it rescued them now. */
    public static boolean tick(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator()) return false;
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        Long last = LAST.get(p.getUUID());
        if (last != null && now - last <= GUARD && now >= last) return false;
        TrialRun run = TrialRuns.get(p.server).runOf(p.getUUID());
        if (run != null && run.kind() == TrialRun.Kind.ZENITH && run.isActive(p.getUUID()) && level.dimension().equals(run.arena().level())
                && run.arena().inside(p.position())) {
            if (p.getY() >= run.centre().getY() - ZenithArena.RESCUE_BELOW) return false;
            Vec3 to = ZenithArena.safeFloor(level, run.centre());
            if (to == null) return false;
            LAST.put(p.getUUID(), now);
            p.teleportTo(level, to.x, to.y, to.z, p.getYRot(), p.getXRot());
            p.setDeltaMovement(Vec3.ZERO);
            p.fallDistance = 0;
            p.hurtMarked = true;
            pay(p);
            return true;
        }
        if (Travel.ZENITH.equals(level.dimension()) && p.getY() < ZenithArena.FLOOR_TOP - ZenithArena.RESCUE_BELOW + 1) {
            LAST.put(p.getUUID(), now);
            TrialFlow.toRespawnPoint(p);
            return true;
        }
        return false;
    }

    /** The rescue's cost: a fifth of the max health, never the last point. */
    static void pay(ServerPlayer p) {
        float cost = Math.min(p.getMaxHealth() / 5f, p.getHealth() - 1f);
        if (cost <= 0) return;
        p.invulnerableTime = 0;
        p.hurt(ZenithFallDamage.of(p.level()), cost);
    }

    /** Forgets a player (logout). */
    public static void forget(UUID id) {
        LAST.remove(id);
    }
}
```

In `ZenithArena.java` add next to `RESCUE_BELOW`: `/** The floor's top in the Zenith dimension (C.y - 1 of every slot, decision C). */ public static final int FLOOR_TOP = 100;`

Create `src/main/java/com/celestialascent/ascendant/SkyBinding.java`:

```java
package com.celestialascent.ascendant;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.neoforged.neoforge.common.NeoForgeMod;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The bound sky (B3a decision G): one idempotent server check per player and tick. Bound = in an active ZENITH run's
 * arena, neither creative nor spectator, his stage 5 not reached (or he has not come yet). Bound: a transient
 * {@code -1 ADD_MULTIPLIED_TOTAL} on CREATIVE_FLIGHT (it overrides every set's flight without touching their
 * modifiers), and any flight or glide stopped (GroundedEffect.stopFlight); not bound: the modifier goes. So every way
 * out (death, the return, a logout, the run's end) releases at once, and a login never carries it (transient).
 */
public final class SkyBinding {
    private SkyBinding() {}

    public static final ResourceLocation MODIFIER = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "zenith_bound_sky");
    /** At most one sky line per player in this many ticks. */
    public static final int MESSAGE_GAP = 40;
    private static final Set<UUID> BOUND = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Long> TOLD = new ConcurrentHashMap<>();

    public static void tick(ServerPlayer p) {
        AttributeInstance flight = p.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        if (flight == null) return;
        if (!bound(p)) {
            if (flight.getModifier(MODIFIER) != null) flight.removeModifier(MODIFIER);
            BOUND.remove(p.getUUID());
            return;
        }
        if (flight.getModifier(MODIFIER) == null) {
            flight.addTransientModifier(new AttributeModifier(MODIFIER, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        boolean stopped = GroundedEffect.stopFlight(p);
        boolean fresh = BOUND.add(p.getUUID());
        if (fresh || stopped) tell(p);
    }

    public static boolean bound(ServerPlayer p) {
        if (p.isCreative() || p.isSpectator()) return false;
        TrialRun run = TrialRuns.get(p.server).runOf(p.getUUID());
        if (run == null || run.kind() != TrialRun.Kind.ZENITH || !run.isActive(p.getUUID())) return false;
        if (!p.level().dimension().equals(run.arena().level()) || !run.arena().inside(p.position())) return false;
        ServerLevel level = p.server.getLevel(run.arena().level());
        CelestialBoss boss = level == null ? null : run.currentBoss(level);
        return boss == null || boss.phase() < FirstAscendant.ASCENDED;
    }

    private static void tell(ServerPlayer p) {
        long now = p.serverLevel().getGameTime();
        Long last = TOLD.get(p.getUUID());
        if (last != null && now - last < MESSAGE_GAP && now >= last) return;
        TOLD.put(p.getUUID(), now);
        p.displayClientMessage(Component.translatable("message.celestialascent.zenith.sky_bound")
                .withColor(CelestialBoss.accentColor("first_ascendant")), true);
    }

    /** Forgets a player (logout). */
    public static void forget(UUID id) {
        BOUND.remove(id);
        TOLD.remove(id);
    }
}
```

In `FirstAscendant.java` add next to `BREAK`: `/** Stage 5's index, the ascended form (B3b); the bound sky ends there. */ public static final int ASCENDED = 4;`

Create `src/main/java/com/celestialascent/zenith/ZenithEvents.java`:

```java
package com.celestialascent.zenith;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.SkyBinding;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * The Zenith's player ticks (B3a decision G): the fall rescue first in the tick (before vanilla's void check and every
 * mod's normal-priority listener), the bound sky at its end. Player ticks run before ServerTickEvent.Post, where the
 * Trial steps its runs, so a rescued player is back in the box before the run looks.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class ZenithEvents {
    private ZenithEvents() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void rescue(PlayerTickEvent.Pre e) {
        if (e.getEntity() instanceof ServerPlayer p) FallRescue.tick(p);
    }

    @SubscribeEvent
    public static void sky(PlayerTickEvent.Post e) {
        if (e.getEntity() instanceof ServerPlayer p) SkyBinding.tick(p);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        FallRescue.forget(e.getEntity().getUUID());
        SkyBinding.forget(e.getEntity().getUUID());
    }
}
```

- [ ] **Step 7: Texts**

In `LangGen.firstAscendant()` add `add("message.celestialascent.zenith.sky_bound", "The First Ascendant binds the sky.");` and in `LangGen.zenith()` add `add("death.attack.celestialascent.zenith_fall", "%1$s fell from the Zenith");`. In `LangGenDe` the same keys: `"Der Erste Aufgestiegene bindet den Himmel."` and `"%1$s stürzte vom Zenit"`.

- [ ] **Step 8: Datagen**

Run: `./gradlew runData`, then `git status --short`.
Expected besides this task's sources: in `src/generated/resources/` modified: the two lang files, `data/minecraft/tags/damage_type/no_knockback.json`, `data/minecraft/tags/damage_type/bypasses_shield.json`; new: `data/celestialascent/damage_type/zenith_fall.json`, `data/minecraft/tags/damage_type/bypasses_armor.json`, `bypasses_enchantments.json`, `bypasses_effects.json`. Nothing else.

- [ ] **Step 9: Run the new tests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_sky:'`
Expected: `All 6 required tests passed :)`.

- [ ] **Step 10: Mutation checks**

1. In `FallRescue.pay` drop the `- 1f` (cost `min(max / 5, health)`); run `-PtestOnly='^b3a_sky:'`: `fallRescueNeverKillsAndNeverTwice` fails ("never below 1 health"). Restore.
2. In `ZenithArena` set `RESCUE_BELOW = 26`; run: `theRescueLineLiesInsideTheBox` and `rescuedPlayerStaysInTheRun` fail. Restore; rerun: pass.

- [ ] **Step 11: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1716 required tests passed :)` (`GroundedTests` pass with the shared helper).

- [ ] **Step 12: Encodings check** (header).

- [ ] **Step 13: Commit**

Message file `...\scratchpad\b3a\t09\msg.txt` (UTF-8, LF):

```
B3a Task 9: the bound sky and the fall rescue

SkyBinding: one idempotent check per player tick; inside an active
ZENITH run's arena flight is off (a transient -1 total modifier on
CREATIVE_FLIGHT) and any glide or flight stopped through GroundedEffect's
shared stopFlight; every way out releases it. FallRescue: below the
floor - 12 a player goes to the nearest safe floor, central island
first, for min(max/5, health-1) of the new zenith_fall damage, never
twice in 10 ticks, before the run's step.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant src/main/java/com/celestialascent/zenith src/main/java/com/celestialascent/effects/GroundedEffect.java src/main/java/com/celestialascent/datagen src/main/java/com/celestialascent/test src/generated/resources && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t09/msg.txt`

---

## Phase F: the knight's kit

### Task 10: The base kit, the riposte, one damage-over-time clock, the damage table

**Spec:** §2.1 (attacks), §2.2 (base kit, combo), §3.2. **Decisions:** E3, E4e, E4h (`AttackSurvey`), E5, E6, M7.

The four base attacks on phases 0 to 3 (the four realm phases), the combo lunge → crown → verdict, the riposte as a `hurt` interception before `super`, his damage numbers in one class with a pure test, the Void Sovereign's private damage-over-time gate moved into `boss/DotGate` (its behaviour and numbers unchanged: its own tests prove it), and `AttackSurvey` walking every stage of a boss with more than three. Phase indices: 0 Elements, 1 Ender, 2 Stars, 3 Void, 4 ascended (B3b).

**Files:**
- Create: `src/main/java/com/celestialascent/ascendant/AscendantDamage.java`
- Create: `src/main/java/com/celestialascent/boss/DotGate.java`
- Modify: `src/main/java/com/celestialascent/abyss/VoidSovereign.java` (`dotHits` becomes a `DotGate`; `dotStrike` delegates)
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (base kit, combo, riposte, hits, the clock)
- Modify: `src/main/java/com/celestialascent/test/AttackSurvey.java` (`lastStage`)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java`, `LangGenDe.java` (the riposte's hint)
- Modify: `tools/art/bosses/first_ascendant_placeholder.py` (attack clips); regenerated `src/main/resources/assets/celestialascent/animations/entity/first_ascendant.animation.json`
- Modify: `tools/art/timings/first_ascendant.json` (regenerated)
- Test: `src/main/java/com/celestialascent/test/AscendantDamageTests.java` (new, 2 tests), `src/main/java/com/celestialascent/test/AscendantKitTests.java` (new, 6 tests)

- [ ] **Step 1: The failing tests**

Create `src/main/java/com/celestialascent/test/AscendantDamageTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.difficulty.BossReference;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.Set;

/** B3a decision E5: the First Ascendant's damage table, checked from its constants. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendantDamageTests {
    static final String KIT = "b3a_kit";

    private static float ceilTo(double v, double step) { return (float) (Math.ceil(v / step - 1e-9) * step); }
    private static float floorTo(double v, double step) { return (float) (Math.floor(v / step + 1e-9) * step); }

    private static float max(float[] xs) {
        float m = 0;
        for (float x : xs) m = Math.max(m, x);
        return m;
    }

    /**
     * Every hit in R1 [11, 44], every attack in R2 (55), phase 4's lowered hits plus the shadow in R2, every damage over
     * time in R3 (11 a second), the storm jump never under 11 and never pushing an attack past R2, the beam with its
     * afterglow (tier IV's longer one too) in R2.
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT)
    public static void everyNumberKeepsR1R2R3(GameTestHelper h) {
        double m = BossReference.row("first_ascendant").typicalHit();
        CoreTests.eq(h, (double) AscendantDamage.TYPICAL, m, "the table's m is his row's typical hit");
        float low = ceilTo(0.5 * m, 0.5), high = floorTo(2 * m, 0.5), r2 = (float) (2.5 * m), r3 = (float) (0.5 * m);
        CoreTests.eq(h, 11f, low, "R1's low end at m 22");
        CoreTests.eq(h, 44f, high, "R1's high end at m 22");
        Set<String> ids = new HashSet<>();
        for (AscendantDamage.Attack a : AscendantDamage.ATTACKS) {
            h.assertTrue(ids.add(a.id()), "one row per attack: " + a.id());
            h.assertTrue(a.hits().length > 0, a.id() + " has hits");
            for (float x : a.hits()) h.assertTrue(x >= low && x <= high, a.id() + ": hit " + x + " outside R1");
            h.assertTrue(a.total() <= r2, a.id() + ": " + a.total() + " over R2 " + r2);
            for (int k = 0; k < a.hits().length; k++) {
                float jump = AscendantDamage.stormJump(a.hits()[k]);
                h.assertTrue(jump >= low, a.id() + ": a storm jump of " + jump + " under R1");
                float rest = 0;
                for (int j = k + 1; j < a.hits().length; j++) rest += a.hits()[j];
                h.assertTrue(jump + rest <= r2, a.id() + ": a jump from hit " + k + " and the hits after it: " + (jump + rest) + " over R2");
            }
            if (a.phase4().length > 0) {
                CoreTests.eq(h, a.hits().length, a.phase4().length, a.id() + ": one phase 4 number per hit");
                for (float x : a.phase4()) h.assertTrue(x >= low && x <= high, a.id() + ": phase 4 hit " + x + " outside R1");
                if (a.shadow() > 0) {
                    h.assertTrue(a.shadow() >= low && a.shadow() <= max(a.phase4()), a.id() + ": the shadow repeats one hit, never more");
                }
                h.assertTrue(a.phase4Total() + a.shadow() <= r2, a.id() + ": phase 4 " + a.phase4Total() + " + shadow " + a.shadow() + " over R2");
            } else {
                CoreTests.eq(h, 0f, a.shadow(), a.id() + ": a shadow only in the Void realm");
            }
        }
        CoreTests.eq(h, 12, ids.size(), "the knight's 12 attacks (decision K)");
        for (float dot : new float[]{AscendantDamage.MAGMA_PULSE, AscendantDamage.AFTERGLOW, AscendantDamage.HOLE_EDGE}) {
            h.assertTrue(dot * 20f / AscendantDamage.DOT_GATE <= r3, "a damage over time of " + dot + " per pulse over R3");
        }
        for (float sig : new float[]{AscendantDamage.BEAM, AscendantDamage.CONSTELLATION, AscendantDamage.RIPOSTE}) {
            h.assertTrue(sig >= low && sig <= high, "a signature hit of " + sig + " outside R1");
        }
        for (int glow : new int[]{AscendantDamage.AFTERGLOW_TICKS, AscendantDamage.AFTERGLOW_TICKS * 3 / 2}) {
            float beam = AscendantDamage.BEAM + AscendantDamage.AFTERGLOW * (glow / AscendantDamage.DOT_GATE);
            h.assertTrue(beam <= r2, "beam and afterglow over " + glow + " ticks: " + beam + " over R2");
        }
        CoreTests.eq(h, 11f, AscendantDamage.stormJump(14), "half of 14 is under 11: 11");
        CoreTests.eq(h, 15f, AscendantDamage.stormJump(30), "half of 30");
        CoreTests.eq(h, 11.5f, AscendantDamage.stormJump(23), "half of 23 to 0.5 down");
        h.succeed();
    }

    /** Every attack he has has its row: no number of his lives outside the table. */
    @GameTest(template = CoreTests.FLOOR, batch = KIT)
    public static void everyAttackOfHisHasARow(GameTestHelper h) {
        FirstAscendant k = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        for (BossAttack a : k.moveset()) h.assertTrue(AscendantDamage.row(a.id) != null, a.id + " has no row in AscendantDamage");
        k.discard();
        h.succeed();
    }
}
```

Create `src/main/java/com/celestialascent/test/AscendantKitTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** B3a Task 10: the First Ascendant's base kit, his riposte and his damage-over-time clock (decisions E3, E4e, E6). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendantKitTests {
    static final String KIT = AscendantDamageTests.KIT;
    /** In the floor, so he cannot walk (VoidSovereignTests.AT); he faces north, towards lower z. */
    static final BlockPos AT = new BlockPos(8, 1, 12);
    /** Two blocks north of him: in every melee cone of his. */
    static final Vec3 FRONT = new Vec3(8.5, 2, 10.5);
    /** The first tick a survival test player can be hurt, with a margin. */
    static final int START = 65;

    // ------------------------------------------------------------------ helpers (Tasks 11 to 16 use them too)

    /**
     * A knight loaded straight into {@code phase} (no stage change, no intro) at {@code at}, home there, raw damage
     * (legacy tuning, no per-player scaling), every move cooled ({@link AiRuleTests#idle}): tests force what he does.
     * Discarded when the test ends, however it ends.
     */
    static FirstAscendant knight(GameTestHelper h, BlockPos at, int phase) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true); // peaceful would cancel his damage to players
        FirstAscendant k = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", phase);
        tag.putBoolean("IntroDone", true);
        k.load(tag);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        k.moveTo(pos.x, pos.y, pos.z, 180, 0);
        k.setHome(h.absolutePos(at));
        k.retune(BossTuning.legacy().withPerPlayer(0));
        h.getLevel().addFreshEntity(k);
        AiRuleTests.idle(k);
        TrialTestKit.afterTest(h, k::discard);
        return k;
    }

    /** A sturdy (100 health) survival player standing still at {@code rel}, removed when the test ends. */
    static ServerPlayer victim(GameTestHelper h, Vec3 rel) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, rel);
        TrialArenaMechanicsTests.sturdy(p);
        TrialArenaMechanicsTests.stand(p);
        TrialTestKit.afterTest(h, () -> CoreTests.removePlayers(h, p));
        return p;
    }

    /** Pins the knight on the player, each tick. */
    static void target(GameTestHelper h, CelestialBoss boss, ServerPlayer p) {
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(p);
        });
        TrialTestKit.afterTest(h, () -> AiRuleTests.unpin(boss));
    }

    static void near(GameTestHelper h, float expected, float actual, String what) {
        if (Math.abs(expected - actual) > 0.01f) h.fail(what + ": expected " + expected + " but was " + actual);
    }

    /** The registered boss type of a ladder id. */
    static net.minecraft.world.entity.EntityType<?> type(String boss) {
        return BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, boss));
    }

    // ------------------------------------------------------------------ tests

    /**
     * The base kit on every realm phase and never in stage 5, the lunge his gap closer, the combo, and the survey walking
     * his four realm phases while the other ten keep their three stages (decision E4h).
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT)
    public static void baseKitInEveryRealmAndTheCombo(GameTestHelper h) {
        FirstAscendant k = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        for (String id : FirstAscendant.BASE_KIT) {
            BossAttack a = k.attack(id);
            h.assertTrue(a != null, id + " registered");
            for (int p = 0; p <= 3; p++) h.assertTrue(a.allowedIn(p), id + " in realm phase " + p);
            h.assertFalse(a.allowedIn(FirstAscendant.ASCENDED), id + " stays out of stage 5 (B3b's finale)");
        }
        h.assertTrue(k.attack("ascendant_lunge").isGapCloser(), "the lunge answers ranged play");
        h.assertTrue(k.combo(FirstAscendant.COMBO) != null, "lunge, crown, verdict as a combo");
        CoreTests.eq(h, 3, AttackSurvey.lastStage(k), "the survey walks his four realm phases (0 to 3), not his break");
        for (String boss : BossReference.BOSSES) {
            if (boss.equals("first_ascendant")) continue;
            CelestialBoss b = (CelestialBoss) type(boss).create(h.getLevel());
            CoreTests.eq(h, 2, AttackSurvey.lastStage(b), boss + " keeps its three stages in the survey");
            b.discard();
        }
        k.discard();
        h.succeed();
    }

    /** Crown Strike: three strikes on a player before him, 14, 14 and 18, each once. */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void crownComboStrikesThreeTimes(GameTestHelper h) {
        FirstAscendant k = knight(h, AT, 0);
        ServerPlayer p = victim(h, FRONT);
        target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> k.forceAttack("crown_combo", p));
        h.runAfterDelay(START + 60, () -> {
            near(h, AscendantDamage.CROWN_1 + AscendantDamage.CROWN_2 + AscendantDamage.CROWN_3, dealt[0], "three strikes");
            h.succeed();
        });
    }

    /** Verdict: he lands on his target; the slam hits there (30), the ring wave a player 5 blocks off (22), each once. */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void verdictSlamsAndRings(GameTestHelper h) {
        FirstAscendant k = knight(h, AT, 0);
        ServerPlayer a = victim(h, new Vec3(8.5, 2, 7.5));
        ServerPlayer b = victim(h, new Vec3(8.5, 2, 2.5));
        target(h, k, a);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        h.runAfterDelay(START, () -> k.forceAttack("verdict", a));
        h.runAfterDelay(START + 60, () -> {
            near(h, AscendantDamage.VERDICT_SLAM, onA[0], "the slam on his landing spot");
            near(h, AscendantDamage.VERDICT_RING, onB[0], "the ring wave");
            h.assertTrue(k.position().distanceTo(a.position()) < 1.5, "he landed on his target: " + k.position());
            h.succeed();
        });
    }

    /** Ascendant Lunge: a player 8 blocks before him on the warning line takes 24 once. */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void lungeHitsAlongItsLine(GameTestHelper h) {
        FirstAscendant k = knight(h, AT, 0);
        ServerPlayer p = victim(h, new Vec3(8.5, 2, 4.5));
        target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> k.forceAttack("ascendant_lunge", p));
        h.runAfterDelay(START + 50, () -> {
            near(h, AscendantDamage.LUNGE, dealt[0], "the lunge");
            h.succeed();
        });
    }

    /**
     * Riposte (decision E6): in the 30-tick window a player's hit is refused (no health lost) and its attacker recorded
     * once; at the window's end each recorded player within 16 blocks takes 36 once, one farther away nothing; damage
     * without a player attacker still lands; and the stance never comes twice in a row.
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 300)
    public static void riposteRefusesHitsAndCountersEachHitterOnce(GameTestHelper h) {
        FirstAscendant k = knight(h, AT, 0);
        ServerPlayer a = victim(h, FRONT);
        ServerPlayer b = victim(h, new Vec3(6.5, 2, 11.5));
        ServerPlayer far = victim(h, new Vec3(8.5, 2, -10.5));
        target(h, k, a);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        float[] onFar = TrialArenaMechanicsTests.tracker(h, k, far);
        BossAttack riposte = k.attack("riposte_stance");
        h.runAfterDelay(START, () -> k.forceAttack(riposte, a));
        h.runAfterDelay(START + FirstAscendant.RIPOSTE_WINDUP + 6, () -> {
            h.assertTrue(k.riposteOpen(), "the window is open");
            float before = k.getHealth();
            k.invulnerableTime = 0;
            h.assertFalse(k.hurt(a.damageSources().playerAttack(a), 10), "a's blow is refused");
            k.invulnerableTime = 0;
            h.assertFalse(k.hurt(b.damageSources().playerAttack(b), 10), "b's blow is refused");
            k.invulnerableTime = 0;
            h.assertFalse(k.hurt(b.damageSources().playerAttack(b), 10), "b's second blow too");
            k.invulnerableTime = 0;
            h.assertFalse(k.hurt(far.damageSources().playerAttack(far), 10), "the far player's blow too");
            near(h, before, k.getHealth(), "no health lost to refused blows");
            k.invulnerableTime = 0;
            h.assertTrue(k.hurt(h.getLevel().damageSources().magic(), 4), "damage without a player attacker lands");
        });
        h.runAfterDelay(START + FirstAscendant.RIPOSTE_WINDUP + FirstAscendant.RIPOSTE_WINDOW + 10, () -> {
            near(h, AscendantDamage.RIPOSTE, onA[0], "a's counter, once");
            near(h, AscendantDamage.RIPOSTE, onB[0], "b's counter, once for two blows");
            near(h, 0, onFar[0], "no counter beyond 16 blocks");
            h.assertFalse(k.riposteOpen(), "the window closed");
        });
        h.runAfterDelay(START + 80, () -> {
            k.setCooldown(riposte, 0);
            h.assertFalse(k.canStart(riposte, a), "never twice in a row");
            k.forceAttack("crown_combo", a);
        });
        h.runAfterDelay(START + 140, () -> {
            k.setCooldown(riposte, 0);
            h.assertTrue(k.canStart(riposte, a), "after another attack it may come again");
            h.succeed();
        });
    }

    /**
     * One damage-over-time clock (decision E4e): a pulse lands, a second one in the same 20 ticks does not, from any
     * source of his; after 20 ticks one lands again.
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void dotGateSharesOneClock(GameTestHelper h) {
        FirstAscendant k = knight(h, AT, 0);
        ServerPlayer p = victim(h, new Vec3(2.5, 2, 2.5));
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> {
            p.invulnerableTime = 0;
            h.assertTrue(k.dot().strike(k, p, AscendantDamage.MAGMA_PULSE), "the first pulse lands");
            p.invulnerableTime = 0;
            h.assertFalse(k.dot().strike(k, p, AscendantDamage.HOLE_EDGE), "another source in the same second does not");
        });
        h.runAfterDelay(START + AscendantDamage.DOT_GATE - 5, () -> {
            p.invulnerableTime = 0;
            h.assertFalse(k.dot().strike(k, p, AscendantDamage.MAGMA_PULSE), "still inside the gate");
        });
        h.runAfterDelay(START + AscendantDamage.DOT_GATE + 1, () -> {
            p.invulnerableTime = 0;
            h.assertTrue(k.dot().strike(k, p, AscendantDamage.AFTERGLOW), "past the gate a pulse lands again");
        });
        h.runAfterDelay(START + AscendantDamage.DOT_GATE + 4, () -> {
            near(h, AscendantDamage.MAGMA_PULSE + AscendantDamage.AFTERGLOW, dealt[0], "two pulses landed");
            h.succeed();
        });
    }
}
```

- [ ] **Step 2: Run them and watch them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_kit:'`
Expected: compile errors: `AscendantDamage`, `FirstAscendant.BASE_KIT`, `COMBO`, `combo`, `riposteOpen`, `dot`, `RIPOSTE_WINDUP`, `RIPOSTE_WINDOW`, `AttackSurvey.lastStage` do not exist.

- [ ] **Step 3: `AscendantDamage`**

Create `src/main/java/com/celestialascent/ascendant/AscendantDamage.java`:

```java
package com.celestialascent.ascendant;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Every damage number of the First Ascendant (B3a decision E5): tier-I constants at his typical hit m = 22, so R1 is
 * [11, 44], R2 55 an attack, R3 11 a second. Damage goes through CelestialBoss.strike, so presets, gear and tiers scale it
 * as every boss's. AscendantDamageTests checks every row. "Once" = each player at most once per hit pattern of one attack
 * run; the shadow (the Void realm, phase index 3) repeats the attack's last hit pattern 40 ticks later with that hit's
 * damage and counts as part of the attack, so phase 4's hits are lowered where attack plus shadow would pass R2.
 */
public final class AscendantDamage {
    private AscendantDamage() {}

    /** m: his provisional typical hit (BossReference's row; B3b measures it). */
    public static final float TYPICAL = 22f;
    /** The one damage-over-time clock (decision E4e): at most one pulse a victim every this many ticks. */
    public static final int DOT_GATE = 20;

    // the base kit (phases 1 to 4)
    public static final float CROWN_1 = 14f, CROWN_2 = 14f, CROWN_3 = 18f;
    public static final float CROWN_1_P4 = 11f, CROWN_2_P4 = 11f, CROWN_3_P4 = 16f;
    public static final float LUNGE = 24f;
    public static final float VERDICT_SLAM = 30f, VERDICT_RING = 22f;
    public static final float RIPOSTE = 36f;
    // the Elements realm
    public static final float STORM_MIN = 11f;
    public static final float MAGMA_PULSE = 8f;
    public static final float CASCADE = 24f, WAVE = 26f;
    // the Ender realm
    public static final float BEAM = 20f, AFTERGLOW = 8f;
    /** The beam's afterglow at tier I; tier IV's lingering x1.5 (CelestialBoss.hazardTicks) makes 60. */
    public static final int AFTERGLOW_TICKS = 40;
    public static final float BLINK = 18f, LANCE = 16f;
    // the Stars realm
    public static final float CONSTELLATION = 22f, STARFALL = 17f, CRESCENT = 20f;
    // the Void realm
    public static final float GRASP = 26f, RIFT = 20f, HOLE_EDGE = 6f;

    /**
     * One attack's numbers: its hits on one player in phases 1 to 3 (each pattern once), its hits in phase 4 (empty: not a
     * phase 4 attack) and its shadow's hit (0: none).
     */
    public record Attack(String id, float[] hits, float[] phase4, float shadow) {
        public float total() {
            float t = 0;
            for (float x : hits) t += x;
            return t;
        }

        public float phase4Total() {
            float t = 0;
            for (float x : phase4) t += x;
            return t;
        }
    }

    private static final float[] NONE = {};

    public static final List<Attack> ATTACKS = List.of(
            new Attack("crown_combo", new float[]{CROWN_1, CROWN_2, CROWN_3}, new float[]{CROWN_1_P4, CROWN_2_P4, CROWN_3_P4}, CROWN_3_P4),
            new Attack("ascendant_lunge", new float[]{LUNGE}, new float[]{LUNGE}, LUNGE),
            // slam or ring, once: the worst of the two; the shadow repeats the ring wave only
            new Attack("verdict", new float[]{VERDICT_SLAM}, new float[]{VERDICT_SLAM}, VERDICT_RING),
            // no area to repeat: no shadow
            new Attack("riposte_stance", new float[]{RIPOSTE}, new float[]{RIPOSTE}, 0f),
            new Attack("elemental_cascade", new float[]{CASCADE}, NONE, 0f),
            new Attack("elemental_wave", new float[]{WAVE}, NONE, 0f),
            new Attack("blink_chain", new float[]{BLINK, BLINK, BLINK}, NONE, 0f),
            new Attack("imperial_lance", new float[]{LANCE, LANCE, LANCE}, NONE, 0f),
            new Attack("starfall", new float[]{STARFALL, STARFALL, STARFALL}, NONE, 0f),
            new Attack("star_crescent", new float[]{CRESCENT, CRESCENT}, NONE, 0f),
            new Attack("void_grasp", new float[]{GRASP}, new float[]{GRASP}, GRASP),
            new Attack("void_rift", new float[]{RIFT}, new float[]{RIFT}, RIFT));

    public static @Nullable Attack row(String id) {
        for (Attack a : ATTACKS) if (a.id().equals(id)) return a;
        return null;
    }

    /** The storm blade's jump (spec §2.2): half the hit, to 0.5 down, never under R1's 11. */
    public static float stormJump(float hit) {
        return Math.max(STORM_MIN, (float) Math.floor(hit) / 2f);
    }
}
```

- [ ] **Step 4: `DotGate`, and the Void Sovereign on it**

Create `src/main/java/com/celestialascent/boss/DotGate.java`:

```java
package com.celestialascent.boss;

import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * One damage-over-time clock per boss (B1, rule R3; B3a decision E4e, moved from the Void Sovereign's private dotStrike
 * unchanged): a pulse on a victim is passed over, with nothing of strike, when a pulse of any source of that boss landed on
 * it less than {@link #gate()} ticks ago. Only a pulse that landed counts; one swallowed by the victim's damage immunity
 * or refused leaves the gate open. Vanilla's immunity alone would not do: it swallows only hits less than 10 ticks after
 * the last, so two sources would land two a second. Server side only.
 */
public final class DotGate {
    private final int gate;
    /** The game time a pulse last landed on each victim, by UUID. */
    private final Map<UUID, Long> hits = new HashMap<>();

    public DotGate(int gate) {
        this.gate = gate;
    }

    public int gate() {
        return gate;
    }

    /** One pulse of {@code damage} on {@code e} from {@code boss} as a hazard (CelestialBoss.strikeHazard); whether it landed. */
    public boolean strike(CelestialBoss boss, LivingEntity e, float damage) {
        long now = boss.level().getGameTime();
        hits.values().removeIf(t -> now - t >= gate);
        if (hits.containsKey(e.getUUID())) return false;
        if (!boss.strikeHazard(e, damage)) return false;
        hits.put(e.getUUID(), now);
        return true;
    }
}
```

In `src/main/java/com/celestialascent/abyss/VoidSovereign.java`:

1. Replace the field at :315-318 (its javadoc stays, with "({@link #DOT_GATE}, {@link #dotStrike})" kept):

```java
    private final Map<UUID, Long> dotHits = new HashMap<>();
```

by

```java
    private final com.celestialascent.boss.DotGate dot = new com.celestialascent.boss.DotGate(DOT_GATE);
```

2. Replace the body of `dotStrike` (:1523-1530) by

```java
    private boolean dotStrike(LivingEntity e, float damage) {
        return dot.strike(this, e, damage);
    }
```

and add to its javadoc: "The clock itself is {@link com.celestialascent.boss.DotGate} (B3a), shared with the First Ascendant's."

If `Map`, `HashMap` or `UUID` imports become unused, leave them only if other code of the class uses them (check with a compile; remove an unused import, nothing else). `DOT_GATE` stays 20 and public.

- [ ] **Step 5: The kit in `FirstAscendant`**

In `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` add the imports

```java
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.BossKnockback;
import com.celestialascent.boss.DotGate;
import com.celestialascent.boss.Telegraph;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
```

(keep the ones Task 6 has; add only the missing). Replace the empty `registerAttacks()` (and its "Task 10 fills" javadoc) by:

```java
    /** His base kit (decision E3: phases 1 to 4, indices 0 to 3) and its combo; Tasks 11 to 14 add each realm's two moves. */
    @Override
    protected void registerAttacks() {
        registerBaseKit();
        combos.add(BossCombo.of(COMBO, "ascendant_lunge", "crown_combo", "verdict").weight(8).cooldown(300).range(6, 24));
    }
```

After `echoCap()` add:

```java
    // ---- the base kit (Task 10, decisions E3, E5, E6) -----------------------------------------

    /** The four attacks of every realm phase. */
    public static final List<String> BASE_KIT = List.of("crown_combo", "ascendant_lunge", "verdict", "riposte_stance");
    /** Lunge, crown, verdict (spec §2.2). */
    public static final String COMBO = "ascendant_onslaught";
    /** His gold: the base kit's warning zones and sparks. */
    public static final int GOLD = 0xF2D58A;

    /** Crown Strike: three cones before him, the first at the impact, then one every STRIKE_EVERY ticks, a step forward each. */
    public static final int CROWN_WINDUP = 14, CROWN_ACTIVE = 22, CROWN_RECOVERY = 12, STRIKE_EVERY = 10;
    public static final double CROWN_REACH = 4.5, CROWN_HALF_ANGLE = 60, CROWN_STEP = 0.6;
    /** Ascendant Lunge: up to 12 blocks along its warning line, short of the leash and of a drop. */
    public static final int LUNGE_WINDUP = 16, LUNGE_ACTIVE = 6, LUNGE_RECOVERY = 14;
    public static final double LUNGE_LENGTH = 12, LUNGE_HALF_WIDTH = 1.0;
    /** Verdict: a leap of at most 8 blocks onto his target, the slam's circle (3) and the ring wave's outer edge (9). */
    public static final int VERDICT_WINDUP = 22, VERDICT_ACTIVE = 4, VERDICT_RECOVERY = 18;
    public static final double VERDICT_LEAP = 8, SLAM_RADIUS = 3, RING_RADIUS = 9;
    /** Riposte: the window (decision E6: 30 ticks) and the counter's reach. */
    public static final int RIPOSTE_WINDUP = 8, RIPOSTE_WINDOW = 30, RIPOSTE_RECOVERY = 12;
    public static final double COUNTER_REACH = 16;
    /** How far from home his own moves may take him (CelestialBoss's leash 48, less LANE-GUIDE §8's 4). */
    static final double LEASH_SAFE = 44;

    /** One attack run: who any of its hits landed on, and whether its storm jump (Task 11) was spent. */
    public static final class Strikes {
        final Set<java.util.UUID> struck = new HashSet<>();
        boolean jumped;
    }

    private final DotGate dot = new DotGate(AscendantDamage.DOT_GATE);
    private Strikes strikes = new Strikes();
    /** The running attack's flat direction, start and end (a lunge's line, a verdict's landing). */
    private Vec3 aim = new Vec3(0, 0, 1), aimFrom = Vec3.ZERO, aimTo = Vec3.ZERO;
    private boolean riposteOpen, riposteLast;
    private final Set<java.util.UUID> riposteHitters = new LinkedHashSet<>();

    /** His damage-over-time clock, shared by every pulse of his (decision E4e). */
    public DotGate dot() {
        return dot;
    }

    /** Whether the riposte's window is open now. */
    public boolean riposteOpen() {
        return riposteOpen;
    }

    /** A combo of his by id, or null. */
    public @Nullable BossCombo combo(String id) {
        for (BossCombo c : combos) if (c.id.equals(id)) return c;
        return null;
    }

    /** A fresh record for an attack run: every attack's onStart calls it (tests may too). */
    public void freshStrikes() {
        strikes = new Strikes();
    }

    /**
     * His hit on {@code e} for one hit pattern (a strike, a wave, a line): once per pattern ({@code pattern} records who it
     * hit), through strike, then what the blade carries in the Elements realm ({@link #afterHit}). Whether it landed.
     */
    public boolean hit(LivingEntity e, float damage, Set<java.util.UUID> pattern) {
        if (!pattern.add(e.getUUID())) return false;
        if (!strike(e, damage)) return false;
        strikes.struck.add(e.getUUID());
        afterHit(e, damage);
        return true;
    }

    /** Every enemy in a zone, each once: one hit pattern. How many it landed on. */
    public int hitAll(Telegraph zone, float damage) {
        Set<java.util.UUID> pattern = new HashSet<>();
        int n = 0;
        for (LivingEntity e : enemiesIn(zone)) if (hit(e, damage, pattern)) n++;
        return n;
    }

    /** What a landed hit carries beyond its damage: in the base kit nothing (Task 11 adds the Elemental Blade's riders). */
    protected void afterHit(LivingEntity e, float damage) {
    }

    /** Crown Strike's n-th strike (0 to 2), lowered in the Void realm so that the attack and its shadow keep R2. */
    public float crownDamage(int n) {
        boolean lowered = phase() >= 3;
        return switch (n) {
            case 0 -> lowered ? AscendantDamage.CROWN_1_P4 : AscendantDamage.CROWN_1;
            case 1 -> lowered ? AscendantDamage.CROWN_2_P4 : AscendantDamage.CROWN_2;
            default -> lowered ? AscendantDamage.CROWN_3_P4 : AscendantDamage.CROWN_3;
        };
    }

    private void registerBaseKit() {
        // Three sword strikes, stepping forward: melee.
        attacks.add(BossAttack.of("crown_combo").phases(0, 3).range(0, 5).cooldown(80).weight(14)
                .windup(CROWN_WINDUP).active(CROWN_ACTIVE).recovery(CROWN_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    aim = flat(position(), t.position());
                    telegraph(crownCone(position()), GOLD);
                })
                .onImpact((b, t, i) -> crownStrike(0))
                .onTick((b, t, i) -> {
                    int k = i - CROWN_WINDUP;
                    if (k > 0 && k % STRIKE_EVERY == 0 && k / STRIKE_EVERY <= 2) crownStrike(k / STRIKE_EVERY);
                    else holdFacing(position().add(aim));
                }));

        // He rushes 12 blocks along a warning line at his target: his gap closer.
        attacks.add(BossAttack.of("ascendant_lunge").phases(0, 3).range(4, 24).cooldown(120).weight(10).gapCloser()
                .windup(LUNGE_WINDUP).active(LUNGE_ACTIVE).recovery(LUNGE_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    aim = flat(position(), t.position());
                    aimFrom = position();
                    aimTo = lungeEnd(aimFrom, aim);
                    telegraph(lungeLine(), GOLD);
                })
                .onImpact((b, t, i) -> {
                    hitAll(lungeLine(), AscendantDamage.LUNGE);
                    playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 2f, 0.6f);
                })
                .onTick((b, t, i) -> {
                    if (i < LUNGE_WINDUP) {
                        holdFacing(position().add(aim));
                        return;
                    }
                    Vec3 at = aimFrom.lerp(aimTo, (i - LUNGE_WINDUP + 1) / (double) LUNGE_ACTIVE);
                    moveTo(at.x, at.y, at.z, getYRot(), getXRot());
                    dust(at.add(0, 1.2, 0), GOLD, 6, 0.3);
                }));

        // He leaps onto his target and slams down; a ring wave runs outward.
        attacks.add(BossAttack.of("verdict").phases(0, 3).range(0, 12).cooldown(140).weight(9)
                .windup(VERDICT_WINDUP).active(VERDICT_ACTIVE).recovery(VERDICT_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    aimTo = verdictLanding(t);
                    telegraph(Telegraph.circle(floor(aimTo), SLAM_RADIUS), GOLD);
                    telegraph(Telegraph.ring(floor(aimTo), SLAM_RADIUS, RING_RADIUS), GOLD);
                    playSound(SoundEvents.RAVAGER_ROAR, 1.5f, 1.2f);
                })
                .onTick((b, t, i) -> {
                    if (i == VERDICT_WINDUP / 2) dust(position().add(0, 2, 0), GOLD, 20, 0.6);
                })
                .onImpact((b, t, i) -> {
                    moveTo(aimTo.x, aimTo.y, aimTo.z, getYRot(), getXRot());
                    verdictHits(aimTo, true);
                    playSound(SoundEvents.ANVIL_LAND, 2f, 0.5f);
                }));

        // He raises his blade, glowing white: every blow he takes is refused, and each who struck him is answered.
        attacks.add(BossAttack.of("riposte_stance").phases(0, 3).range(0, COUNTER_REACH).cooldown(200).weight(6)
                .windup(RIPOSTE_WINDUP).active(RIPOSTE_WINDOW).recovery(RIPOSTE_RECOVERY)
                .when((b, t) -> !riposteLast)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    riposteHitters.clear();
                    hint("riposte_stance");
                    playSound(SoundEvents.BEACON_ACTIVATE, 2f, 1.6f);
                })
                .onImpact((b, t, i) -> riposteOpen = true)
                .onTick((b, t, i) -> {
                    if (riposteOpen) dust(position().add(0, 2.2, 0), 0xFFFFFF, 3, 0.2);
                    if (i == RIPOSTE_WINDUP + RIPOSTE_WINDOW - 1) counter();
                })
                .onEnd((b, t, i) -> {
                    riposteOpen = false; // cut short (a stagger, a scene): the window closes without a counter
                    riposteHitters.clear();
                    riposteLast = true;
                }));
    }

    private Telegraph crownCone(Vec3 from) {
        return Telegraph.cone(floor(from), aim, CROWN_HALF_ANGLE, CROWN_REACH);
    }

    private void crownStrike(int n) {
        if (n > 0) stepForward(CROWN_STEP);
        hitAll(crownCone(position()), crownDamage(n));
        if (n < 2) telegraphChannel(crownCone(position().add(aim.scale(CROWN_STEP))), STRIKE_EVERY);
        for (int a = -60; a <= 60; a += 20) {
            Vec3 d = aim.yRot((float) Math.toRadians(a));
            particles(ParticleTypes.SWEEP_ATTACK, position().add(d.scale(CROWN_REACH * 0.7)).add(0, 1.2, 0), 1, 0);
        }
        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 2f, 0.7f + 0.1f * n);
    }

    /** A step forward, only where his box fits (in a test floor he stays). */
    private void stepForward(double d) {
        Vec3 by = aim.scale(d);
        if (level().noCollision(this, getBoundingBox().move(by))) setPos(getX() + by.x, getY(), getZ() + by.z);
    }

    private Telegraph lungeLine() {
        return Telegraph.line(floor(aimFrom), floor(aimTo), LUNGE_HALF_WIDTH);
    }

    /** Where a lunge from {@code from} along {@code dir} ends: up to 12 blocks, within the leash, over something solid. */
    Vec3 lungeEnd(Vec3 from, Vec3 dir) {
        for (double len = LUNGE_LENGTH; len >= 1; len -= 1) {
            Vec3 to = from.add(dir.scale(len));
            if (standable(to)) return to;
        }
        return from;
    }

    /** Verdict's landing: on his target, or 8 blocks towards it, within the leash, over something solid; else where he stands. */
    Vec3 verdictLanding(LivingEntity t) {
        Vec3 to = new Vec3(t.getX(), getY(), t.getZ());
        if (to.distanceTo(position()) > VERDICT_LEAP) to = position().add(flat(position(), to).scale(VERDICT_LEAP));
        return standable(to) ? to : position();
    }

    /** Within the leash, and a block at his feet or under them (a void hole or the rim's edge is no landing). */
    private boolean standable(Vec3 to) {
        if (to.distanceTo(Vec3.atBottomCenterOf(home())) > LEASH_SAFE) return false;
        BlockPos feet = BlockPos.containing(to.x, to.y + 0.01, to.z);
        return !level().getBlockState(feet).isAir() || !level().getBlockState(feet.below()).isAir();
    }

    /** The slam (30) inside 3 and the ring wave (22) out to 9, one pattern: each player once. */
    private void verdictHits(Vec3 at, boolean slam) {
        Set<java.util.UUID> pattern = new HashSet<>();
        if (slam) for (LivingEntity e : enemiesIn(Telegraph.circle(floor(at), SLAM_RADIUS))) hit(e, AscendantDamage.VERDICT_SLAM, pattern);
        for (LivingEntity e : enemiesIn(Telegraph.ring(floor(at), SLAM_RADIUS, RING_RADIUS))) hit(e, AscendantDamage.VERDICT_RING, pattern);
        for (int a = 0; a < 360; a += 15) {
            Vec3 d = new Vec3(0, 0, 1).yRot((float) Math.toRadians(a));
            dust(at.add(d.scale(RING_RADIUS)).add(0, 0.3, 0), GOLD, 2, 0.1);
        }
    }

    /** The riposte's counter (decision E6): each recorded hitter within 16 blocks, once: 36, knockback, a slash line. */
    private void counter() {
        riposteOpen = false;
        Set<java.util.UUID> pattern = new HashSet<>();
        for (java.util.UUID id : List.copyOf(riposteHitters)) {
            if (!(level().getPlayerByUUID(id) instanceof Player p) || !p.isAlive() || p.isSpectator() || p.isCreative()
                    || p.distanceTo(this) > COUNTER_REACH) continue;
            if (hit(p, AscendantDamage.RIPOSTE, pattern)) {
                BossKnockback.knockback(p, 1.4, getX() - p.getX(), getZ() - p.getZ());
                Vec3 from = position().add(0, 1.6, 0), to = p.position().add(0, 1, 0);
                for (int s = 0; s <= 10; s++) dust(from.lerp(to, s / 10.0), 0xFFFFFF, 1, 0);
            }
        }
        riposteHitters.clear();
        playSound(SoundEvents.PLAYER_ATTACK_STRONG, 2f, 0.6f);
    }

    /**
     * The riposte (decision E6, CelestialBoss has no API for it: the Storm Colossus's pattern, before super): in the
     * window a blow whose attacker is a player (melee, or a projectile's owner) is refused, no damage and no poise, its
     * attacker recorded once, the projectile stopped. Damage without a player attacker, and anything that bypasses
     * invulnerability, goes on as ever.
     */
    @Override
    public boolean hurt(DamageSource src, float amount) {
        if (riposteOpen && !level().isClientSide && !src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !inScene()
                && !isDeadOrDying() && src.getEntity() instanceof Player p && !isAlly(p)) {
            riposteHitters.add(p.getUUID());
            if (src.getDirectEntity() instanceof Projectile shot) shot.discard();
            playSound(SoundEvents.SHIELD_BLOCK, 1.5f, 1.4f);
            return false;
        }
        return super.hurt(src, amount);
    }

    /** Every AI tick outside scenes: another attack running ends "the riposte was the last" (never twice in a row). */
    @Override
    protected void passiveTick(LivingEntity target) {
        BossAttack a = currentAttack();
        if (a != null && !a.id.equals("riposte_stance")) riposteLast = false;
    }

    /** The flat unit direction from a to b (south when they stand on one spot). */
    static Vec3 flat(Vec3 a, Vec3 b) {
        Vec3 d = new Vec3(b.x - a.x, 0, b.z - a.z);
        return d.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : d.normalize();
    }

    /** Coloured dust (0xRRGGBB) for the players near, the look of his hits until Task 19's clips carry them. */
    void dust(Vec3 at, int colour, int count, double spread) {
        Vector3f c = new Vector3f(((colour >> 16) & 255) / 255f, ((colour >> 8) & 255) / 255f, (colour & 255) / 255f);
        particles(new DustParticleOptions(c, 1.6f), at, count, spread);
    }

    void particles(ParticleOptions type, Vec3 at, int count, double spread) {
        if (level() instanceof ServerLevel sl) sl.sendParticles(type, at.x, at.y, at.z, count, spread, spread * 0.5, spread, 0.02);
    }
```

`registerAttacks` runs from `CelestialBoss`'s constructor, before the subclass's field initialisers: the lambdas read the fields only when they run, after construction, so this is safe. If the compiler reports `@Nullable` missing, it is `org.jetbrains.annotations.Nullable` (Task 6 imports it). If `BossCombo.id` is not public, read the id through the accessor `BossCombo` has (check `BossCombo.java:27`) and say so.

- [ ] **Step 6: `AttackSurvey` walks every stage**

In `src/main/java/com/celestialascent/test/AttackSurvey.java`, in `cappedHit` replace `for (int stage = 0; stage <= 2; stage++) {` by `for (int stage = 0; stage <= lastStage(first); stage++) {` and add after `cappedHit`:

```java
    /**
     * The last stage the survey walks (B3a decision E4h): every stage of the boss, its stage list's length, so a boss with
     * more than three is surveyed in all of them. The First Ascendant stops before his break while B3a's temporary end
     * holds: loaded past it he ends the fight at his first AI step. The ten others: 2, as before.
     */
    static int lastStage(CelestialBoss boss) {
        int last = CelestialBoss.stagesOf(boss.bossId().getPath()).length;
        if (boss instanceof com.celestialascent.ascendant.FirstAscendant && com.celestialascent.ascendant.FirstAscendant.ENDS_AT_BREAK) {
            last = Math.min(last, com.celestialascent.ascendant.FirstAscendant.ASCENDED - 1);
        }
        return last;
    }
```

Change the two log-format javadoc lines `stage=&lt;0-2&gt;` to `stage=&lt;0-3&gt;`.

- [ ] **Step 7: The riposte's hint**

In `LangGen.firstAscendant()` add `add("message.celestialascent.hint.riposte_stance", "His blade is raised: hold back, every blow is answered");` and in `LangGenDe.firstAscendant()` `de("message.celestialascent.hint.riposte_stance", "Seine Klinge ist erhoben: haltet euch zurück, jeder Schlag wird beantwortet");`.

- [ ] **Step 8: Placeholder clips for his attacks**

`AnimationTests.animationSetsComplete` wants a clip `attack.<id>` for every animated attack. In `tools/art/bosses/first_ascendant_placeholder.py` add after `swing`:

```python
# attack.<id>: length in seconds (each at least its attack: windup + active + recovery ticks / 20), Task 10 on; Tasks 11
# to 14 add their realms' moves; Task 19's first_ascendant_anims.py replaces them all.
ATTACKS = {
    'crown_combo': 2.4,
    'ascendant_lunge': 1.8,
    'verdict': 2.2,
    'riposte_stance': 2.5,
}


def attack_clip(length):
    """The sword arm raised over the first third, held, lowered by the end."""
    third = round(length / 3, 3)
    hold = round(length - 0.25, 3)
    return {'animation_length': length,
            'bones': {'right_arm': {'rotation': {'0.0': [0, 0, 0], str(third): [-120, 0, 0], str(hold): [-120, 0, 0],
                                                 str(float(length)): [0, 0, 0]}}}}
```

and change `anims()` to build its dict first and add the attacks:

```python
def anims():
    clips = {
        'idle': {'loop': True, 'animation_length': 2.0,
                 'bones': {'body': {'position': {'0.0': [0, 0, 0], '1.0': [0, -0.3, 0], '2.0': [0, 0, 0]}}}},
        'walk': {'loop': True, 'animation_length': 1.0,
                 'bones': {'right_leg': {'rotation': swing(25, 1.0)}, 'left_leg': {'rotation': swing(-25, 1.0)},
                           'right_arm': {'rotation': swing(-20, 1.0)}, 'left_arm': {'rotation': swing(20, 1.0)}}},
        'phase': {'animation_length': 3.5,
                  'bones': {'right_arm': {'rotation': {'0.0': [0, 0, 0], '1.0': [-160, 0, 0], '2.5': [-160, 0, 0], '3.5': [0, 0, 0]}},
                            'left_arm': {'rotation': {'0.0': [0, 0, 0], '1.0': [-160, 0, 0], '2.5': [-160, 0, 0], '3.5': [0, 0, 0]}}}},
        'death': {'animation_length': 7.0,
                  'bones': {'body': {'rotation': {'0.0': [0, 0, 0], '3.0': [25, 0, 0], '7.0': [25, 0, 0]}},
                            'root': {'position': {'0.0': [0, 0, 0], '4.0': [0, 0, 0], '7.0': [0, -6, 0]}}}},
    }
    for attack, length in ATTACKS.items():
        clips['attack.' + attack] = attack_clip(length)
    return {'format_version': '1.8.0', 'animations': clips}
```

Run: `cd tools/art/bosses && python first_ascendant_placeholder.py`
Expected: `wrote the First Ascendant placeholder`; `git status --short` shows the animation file modified (the geo and the two textures unchanged: the script writes them byte-identically).

- [ ] **Step 9: Run the batch**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_kit:'`
Expected: `All 8 required tests passed :)`.

- [ ] **Step 10: Timings**

Run: `./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'`
Expected: `tools/art/timings/first_ascendant.json` rewritten with his four attacks' windows; then `./gradlew runGameTestServer -PtestOnly='timingsfilesarecurrent'` passes.

- [ ] **Step 11: Mutation checks**

1. In `FirstAscendant.hurt` change `riposteOpen &&` to `false &&`. Run the batch. Expected: FAIL in `riposteRefusesHitsAndCountersEachHitterOnce` ("a's blow is refused"). Restore.
2. In `AscendantDamage` set `CROWN_3_P4 = 18f`. Run the batch. Expected: FAIL in `everyNumberKeepsR1R2R3` ("crown_combo: phase 4 40.0 + shadow 18.0 over R2"). Restore.
3. In `DotGate.strike` change `now - t >= gate` to `now - t >= gate * 2`. Run the batch. Expected: FAIL in `dotGateSharesOneClock` ("past the gate a pulse lands again"). Restore; rerun: 8 pass.

- [ ] **Step 12: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1724 required tests passed :)`. The Void Sovereign's tests (its throne band and black hole on `DotGate`) must pass unchanged.

- [ ] **Step 13: runData**

Run: `./gradlew runData`, then `git status --short`.
Expected, besides this task's source files: ` M src/generated/resources/assets/celestialascent/lang/en_us.json` and ` M src/generated/resources/assets/celestialascent/lang/de_de.json` only.

- [ ] **Step 14: Encodings check** (header).

- [ ] **Step 15: Commit**

Message file `...\scratchpad\b3a\t10\msg.txt` (UTF-8, LF):

```
B3a Task 10: the knight's base kit, riposte and damage table

Crown Strike, Ascendant Lunge, Verdict and the Riposte on his four
realm phases, the combo lunge, crown, verdict, every number of his in
AscendantDamage with a pure R1/R2/R3 test (phase 4 plus shadow
included), the Void Sovereign's damage-over-time gate moved into
DotGate unchanged, and AttackSurvey walking every stage.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant src/main/java/com/celestialascent/boss/DotGate.java src/main/java/com/celestialascent/abyss/VoidSovereign.java src/main/java/com/celestialascent/test/AscendantDamageTests.java src/main/java/com/celestialascent/test/AscendantKitTests.java src/main/java/com/celestialascent/test/AttackSurvey.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java tools/art/bosses/first_ascendant_placeholder.py tools/art/timings/first_ascendant.json src/main/resources/assets/celestialascent/animations/entity/first_ascendant.animation.json src/generated/resources && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t10/msg.txt`

---

## Phase G: the four realms (one task each)

How every realm works (decisions E4b, E7, E8), built in Task 11 and extended by Tasks 12 to 14:
- **Set up lazily** in `passiveTick`, the first AI tick outside a scene in a realm phase: the end of the intro (phase index 0) or of the TRANSITION (indices 1 to 3), or the first tick after a reload. A knight loaded straight into a phase (the tests) sets that realm up the same way.
- **Torn down** in `onPhaseChange`, at the start of the next TRANSITION: every realm arena-edit tag is expired (a skipped realm's too), its lingering zones are discarded, and a counter (`realmEpoch`) makes every scheduled beat of the old realm do nothing. One hit across two thresholds tears down the realm in place and sets up the new stage's realm; the realms in between never stand.
- **Arena changes only on a Zenith throne:** his home is the arena's centre C (`TrialFlow.spawnBoss` keeps `setHome(c)`), and `throne()` answers C only when the floor under it is Zenith Stone. Floor reskins touch only the Zenith floor's top blocks (stone, seam stone); holes take the floor's three layers (its top and the two brick layers under it). A knight summoned elsewhere fights with his kit and signature timing but changes no blocks (planner's open question 21).
- **The gate lamp** of the realm is lit as an arena edit with its own tag, so the teardown darkens it (decision E8: the lamp is no protected block, Task 5's test proves it).
- **Signature clocks** count from the realm's setup (`realmSince`) and run in `passiveTick`, so they keep their rhythm on every preset (decision E7).

### Task 11: The Elements realm

**Spec:** §2.1 (realm changes), §2.2 phase 1. **Decisions:** E3, E4b, E7 (Elemental Blade), E8, E5.

**Files:**
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (the realm machinery, `Element`, the Elements realm, `elemental_cascade`, `elemental_wave`)
- Modify: `src/main/java/com/celestialascent/test/AscendantKitTests.java` (`knightOnThrone`; both knight helpers hold the signature beats)
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (`K_REALM_ELEMENTS`)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java`, `LangGenDe.java` (the blade's four hints)
- Modify: `tools/art/bosses/first_ascendant_placeholder.py` (two clips); regenerated `.../animations/entity/first_ascendant.animation.json`
- Modify: `tools/art/timings/first_ascendant.json` (regenerated)
- Test: `src/main/java/com/celestialascent/test/ElementsRealmTests.java` (new, 6 tests)

- [ ] **Step 1: The failing tests**

In `TrialTestKit.java` add: `static final int K_REALM_ELEMENTS = 91;`

In `AscendantKitTests.java` add after `knight(...)`:

```java
    /**
     * A knight on a placed Zenith throne (absolute centre {@code c}, from TrialTestKit.zenithArena), home C, loaded into
     * {@code phase}, raw damage, every move cooled; discarded when the test ends (his arena edits are restored then).
     */
    static FirstAscendant knightOnThrone(GameTestHelper h, BlockPos c, int phase) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        FirstAscendant k = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", phase);
        tag.putBoolean("IntroDone", true);
        k.load(tag);
        k.moveTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 0, 0);
        k.setHome(c);
        k.retune(BossTuning.legacy().withPerPlayer(0));
        h.getLevel().addFreshEntity(k);
        AiRuleTests.idle(k);
        k.quiet(true);
        TrialTestKit.afterTest(h, k::discard);
        return k;
    }
```

In `knight(...)` add `k.quiet(true);` after `AiRuleTests.idle(k);` and extend its javadoc: "his realm's signature beats held (`FirstAscendant.quiet`): a test calls the one it checks". (Task 13's constellation clock would otherwise draw over a test's players at random.)

Create `src/main/java/com/celestialascent/test/ElementsRealmTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.FirstAscendant.Element;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithLampBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;

/** B3a Task 11: the Elements realm (spec §2.2 phase 1; decisions E7, E8). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ElementsRealmTests {
    static final String ELEMENTS = "b3a_elements";
    private static final int START = AscendantKitTests.START;

    private static boolean lit(ServerLevel level, BlockPos c, Realm r) {
        BlockState s = level.getBlockState(c.offset(ZenithArena.lamp(r)));
        return s.hasProperty(ZenithLampBlock.LIT) && s.getValue(ZenithLampBlock.LIT);
    }

    /**
     * On a placed throne the four quarters within 26 turn to ice (south), prismarine (east), oxidized copper (north) and
     * cracked blackstone (west), the Elements lamp lights; beyond 26 nothing changes. At the stage change all of it is
     * restored at once, and after the TRANSITION the Ender lamp lights.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 300)
    public static void quartersMadeAndRestored(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_ELEMENTS);
        BlockPos s = c.offset(0, -1, 14), e = c.offset(14, -1, 0), n = c.offset(0, -1, -14), w = c.offset(-14, -1, 0), out = c.offset(0, -1, 28);
        BlockState[] before = {level.getBlockState(s), level.getBlockState(e), level.getBlockState(n), level.getBlockState(w), level.getBlockState(out)};
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 0);
        h.runAfterDelay(5, () -> {
            CoreTests.eq(h, 0, k.realmUp(), "the Elements realm stands");
            h.assertTrue(level.getBlockState(s).is(Blocks.PACKED_ICE), "south: ice, not " + level.getBlockState(s));
            h.assertTrue(level.getBlockState(e).is(Blocks.PRISMARINE), "east: the tide's stone, not " + level.getBlockState(e));
            h.assertTrue(level.getBlockState(n).is(Blocks.OXIDIZED_COPPER), "north: storm stone, not " + level.getBlockState(n));
            h.assertTrue(level.getBlockState(w).is(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS), "west: magma cracks, not " + level.getBlockState(w));
            CoreTests.eq(h, before[4], level.getBlockState(out), "beyond 26 the floor stays");
            h.assertTrue(lit(level, c, Realm.ELEMENTS), "the Elements lamp is lit");
            k.setHealth(k.getMaxHealth() * 0.80f);
        });
        h.runAfterDelay(9, () -> {
            CoreTests.eq(h, 1, k.phase(), "stage 2 began");
            CoreTests.eq(h, -1, k.realmUp(), "torn down at the TRANSITION's start");
            CoreTests.eq(h, before[0], level.getBlockState(s), "south restored");
            CoreTests.eq(h, before[1], level.getBlockState(e), "east restored");
            CoreTests.eq(h, before[2], level.getBlockState(n), "north restored");
            CoreTests.eq(h, before[3], level.getBlockState(w), "west restored");
            h.assertFalse(lit(level, c, Realm.ELEMENTS), "the Elements lamp went dark");
        });
        h.runAfterDelay(9 + 80, () -> {
            CoreTests.eq(h, 1, k.realmUp(), "after the TRANSITION the Ender realm stands");
            h.assertTrue(lit(level, c, Realm.ENDER), "the Ender lamp is lit");
            h.succeed();
        });
    }

    /** The blade's order and rhythm (decision E7): frost, tide, storm, magma, 240 ticks each, from frost at the setup. */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS)
    public static void bladeTurnsEvery240Ticks(GameTestHelper h) {
        CoreTests.eq(h, 240, FirstAscendant.ELEMENT_TICKS, "12 seconds an element");
        CoreTests.eq(h, Element.FROST, FirstAscendant.elementAt(0), "frost first");
        CoreTests.eq(h, Element.FROST, FirstAscendant.elementAt(239), "frost for 240 ticks");
        CoreTests.eq(h, Element.TIDE, FirstAscendant.elementAt(240), "then tide");
        CoreTests.eq(h, Element.STORM, FirstAscendant.elementAt(480), "then storm");
        CoreTests.eq(h, Element.MAGMA, FirstAscendant.elementAt(720), "then magma");
        CoreTests.eq(h, Element.FROST, FirstAscendant.elementAt(960), "and round again");
        CoreTests.eq(h, Element.FROST, Element.quarter(0, 10), "south is frost's quarter");
        CoreTests.eq(h, Element.TIDE, Element.quarter(10, 0), "east is the tide's");
        CoreTests.eq(h, Element.STORM, Element.quarter(0, -10), "north is the storm's");
        CoreTests.eq(h, Element.MAGMA, Element.quarter(-10, 0), "west is magma's");
        h.succeed();
    }

    /** Frost slows (Slowness II, 3 s); tide throws the player back, away from him. */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 200)
    public static void frostSlowsAndTideThrowsBack(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0);
        ServerPlayer p = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        h.runAfterDelay(START, () -> {
            k.forceElement(Element.FROST);
            k.freshStrikes();
            h.assertTrue(k.hit(p, AscendantDamage.CROWN_1, new HashSet<>()), "the frost hit lands");
            MobEffectInstance slow = p.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            h.assertTrue(slow != null && slow.getAmplifier() == 1 && slow.getDuration() <= FirstAscendant.FROST_TICKS, "Slowness II for 3 s: " + slow);
        });
        h.runAfterDelay(START + 25, () -> {
            p.removeAllEffects();
            p.setDeltaMovement(Vec3.ZERO);
            k.forceElement(Element.TIDE);
            k.freshStrikes();
            h.assertTrue(k.hit(p, AscendantDamage.CROWN_1, new HashSet<>()), "the tide hit lands");
            Vec3 v = p.getDeltaMovement();
            h.assertTrue(v.horizontalDistance() > 0.5, "thrown back hard: " + v);
            h.assertTrue(v.z < 0, "away from him (he stands south of the player): " + v);
            h.assertTrue(p.getEffect(MobEffects.MOVEMENT_SLOWDOWN) == null, "tide does not slow");
            h.succeed();
        });
    }

    /**
     * Storm: the hit jumps once per attack to the nearest other player within 6 blocks at half damage (never under 11),
     * never to one the attack already hit; a farther player gets nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 200)
    public static void stormJumpsToTheNearestOtherPlayerOnce(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0);
        ServerPlayer a = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        ServerPlayer b = AscendantKitTests.victim(h, new Vec3(10.5, 2, 10.5));
        ServerPlayer c = AscendantKitTests.victim(h, new Vec3(8.5, 2, 6.5));
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        float[] onC = TrialArenaMechanicsTests.tracker(h, k, c);
        h.runAfterDelay(START, () -> {
            k.forceElement(Element.STORM);
            k.freshStrikes();
            k.hit(a, AscendantDamage.VERDICT_SLAM, new HashSet<>());
        });
        h.runAfterDelay(START + 3, () -> {
            AscendantKitTests.near(h, AscendantDamage.VERDICT_SLAM, onA[0], "a: the hit");
            AscendantKitTests.near(h, AscendantDamage.stormJump(AscendantDamage.VERDICT_SLAM), onB[0], "b, 2 blocks off: the jump at half");
            AscendantKitTests.near(h, 0, onC[0], "c, 4 blocks off: no second jump target");
            k.hit(c, AscendantDamage.CROWN_2, new HashSet<>()); // the same attack run: its jump is spent
        });
        h.runAfterDelay(START + 6, () -> {
            AscendantKitTests.near(h, AscendantDamage.CROWN_2, onC[0], "c: only its own hit");
            AscendantKitTests.near(h, AscendantDamage.VERDICT_SLAM, onA[0], "a: no jump back");
            AscendantKitTests.near(h, AscendantDamage.stormJump(AscendantDamage.VERDICT_SLAM), onB[0], "b: one jump an attack");
            h.succeed();
        });
    }

    /** Magma: a burning 3 x 3 patch for 6 s on the one clock: 8 a pulse, one a second. */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 200)
    public static void magmaLeavesABurningPatch(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0);
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(4.5, 2, 4.5));
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> {
            CoreTests.eq(h, 120, k.magmaTicks(), "6 s at tier I");
            k.forceElement(Element.MAGMA);
            k.freshStrikes();
            k.hit(p, AscendantDamage.CROWN_1, new HashSet<>());
        });
        h.runAfterDelay(START + 45, () -> {
            AscendantKitTests.near(h, AscendantDamage.CROWN_1 + 2 * AscendantDamage.MAGMA_PULSE, dealt[0], "the hit and two pulses in 45 ticks");
            h.succeed();
        });
    }

    /**
     * The realm's moves only in its phase; Fourfold Cascade hits a player in one of its four circles once (24) and Elemental
     * Wave in its cone (26).
     */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 300)
    public static void cascadeAndWaveHitOnce(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0);
        for (String id : FirstAscendant.ELEMENTS_MOVES) {
            h.assertTrue(k.attack(id).allowedIn(0), id + " in the Elements realm");
            for (int p = 1; p <= 4; p++) h.assertFalse(k.attack(id).allowedIn(p), id + " only there, not in phase " + p);
        }
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 6.5));
        AscendantKitTests.target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> k.forceAttack("elemental_cascade", p));
        h.runAfterDelay(START + 75, () -> {
            AscendantKitTests.near(h, AscendantDamage.CASCADE, dealt[0], "one circle, once");
            k.forceAttack("elemental_wave", p);
        });
        h.runAfterDelay(START + 130, () -> {
            AscendantKitTests.near(h, AscendantDamage.CASCADE + AscendantDamage.WAVE, dealt[0], "and the wave");
            h.succeed();
        });
    }
}
```

- [ ] **Step 2: Run them and watch them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_elements:'`
Expected: compile errors: `FirstAscendant.Element`, `realmUp`, `quiet`, `ELEMENT_TICKS`, `elementAt`, `forceElement`, `FROST_TICKS`, `magmaTicks`, `ELEMENTS_MOVES` do not exist.

- [ ] **Step 3: The realm machinery and the Elements realm**

In `FirstAscendant.java` add the imports `com.celestialascent.boss.ArenaEditData`, `com.celestialascent.boss.ArenaEdits`, `com.celestialascent.boss.Hazard`, `com.celestialascent.zenith.Realm`, `com.celestialascent.zenith.ZenithArena`, `com.celestialascent.zenith.ZenithBlocks`, `com.celestialascent.zenith.ZenithLampBlock`, `net.minecraft.world.effect.MobEffectInstance`, `net.minecraft.world.effect.MobEffects`, `net.minecraft.world.level.block.Blocks`, `net.minecraft.world.level.block.state.BlockState`, `java.util.ArrayList`.

In `registerAttacks()` add `registerElements();` after `registerBaseKit();`.

Replace Task 10's `afterHit` and `passiveTick` by the versions below, and add after `passiveTick`:

```java
    /** What a landed hit carries: in the Elements realm the blade's element (a cascade circle's own element over it). */
    @Override
    protected void afterHit(LivingEntity e, float damage) {
        Element el = rider != null ? rider : element();
        if (el != null) bladeRider(el, e, damage);
    }

    /**
     * Every AI tick outside scenes: "the riposte was the last" ends with another attack; the realm of the phase is set up
     * when it is not (decision E8: after the intro or the TRANSITION, or after a reload) and its signature ticks.
     */
    @Override
    protected void passiveTick(LivingEntity target) {
        BossAttack a = currentAttack();
        if (a != null && !a.id.equals("riposte_stance")) riposteLast = false;
        int p = phase();
        if (p < ASCENDED && realmUp != p) setUpRealm(p);
        if (realmUp >= 0 && !quiet) realmTick(target);
    }

    /** The next TRANSITION begins: the realm in place goes, whichever it is (decision E4b: skipped realms never stood). */
    @Override
    protected void onPhaseChange(int newPhase) {
        tearDownRealm();
    }

    // ---- the realms (Tasks 11 to 14, decisions E4b, E7, E8) ------------------------------------

    /** Arena-edit tags of the realms: every teardown expires all of them. */
    public static final String TAG_ELEMENTS = "realm_elements", TAG_PILLARS = "realm_pillars", TAG_STARS = "realm_stars",
            TAG_CRACKS = "realm_cracks", TAG_HOLES = "realm_holes", TAG_LAMPS = "realm_lamps";
    /** The two Ender pylons' columns and their end rods (Task 12). */
    public static final int PYLON_COUNT = 2;

    public static String pylonTag(int k) {
        return "realm_pylon" + k;
    }

    public static String rodTag(int k) {
        return "realm_rods" + k;
    }

    static List<String> realmTags() {
        List<String> tags = new ArrayList<>(List.of(TAG_ELEMENTS, TAG_PILLARS, TAG_STARS, TAG_CRACKS, TAG_HOLES, TAG_LAMPS));
        for (int k = 0; k < PYLON_COUNT; k++) {
            tags.add(pylonTag(k));
            tags.add(rodTag(k));
        }
        return tags;
    }

    /** The realm phase whose arena and signature stand: -1 none. Not saved: after a reload the realm is set up again. */
    private int realmUp = -1;
    /** Bumped at every teardown: a realm's scheduled beats check it, so none outlives its realm. */
    private int realmEpoch;
    /** The game time the standing realm was set up: the signature clocks count from it. */
    private long realmSince;
    /** The standing realm's lingering zones (patches, afterglows, hole edges), discarded at its teardown. */
    private final List<Hazard> realmHazards = new ArrayList<>();
    /** The realms set up, in order (a skipped realm never is). */
    private final List<Integer> realmLog = new ArrayList<>();

    public int realmUp() {
        return realmUp;
    }

    /**
     * Tests: the realm's signature beats held (pylon beams, constellations, hole patterns, the blade's hints), so only what
     * a test calls happens; the arena changes and the blade's element stay. Not saved.
     */
    private boolean quiet;

    public void quiet(boolean q) {
        quiet = q;
    }

    public List<Integer> realmLog() {
        return List.copyOf(realmLog);
    }

    /** Ticks since the standing realm was set up (0 with none). */
    public long realmTicks() {
        return realmUp < 0 ? 0 : level().getGameTime() - realmSince;
    }

    /** The Zenith throne he fights on: his home C when the floor under it is Zenith Stone; else null (a /summon elsewhere). */
    public @Nullable BlockPos throne() {
        BlockPos c = home();
        return level().getBlockState(c.below()).is(ZenithBlocks.ZENITH_STONE.get()) ? c : null;
    }

    private void setUpRealm(int p) {
        if (realmUp >= 0) tearDownRealm();
        clearRealmTags(); // a reload's layers from before
        realmUp = p;
        realmSince = level().getGameTime();
        realmLog.add(p);
        lightLamp(Realm.byPhase(p));
        switch (p) {
            case 0 -> setUpElements();
            default -> { }
        }
    }

    private void tearDownRealm() {
        realmEpoch++;
        for (Hazard z : realmHazards) z.discard();
        realmHazards.clear();
        clearRealmTags();
        realmUp = -1;
    }

    private void clearRealmTags() {
        for (String tag : realmTags()) arena().expire(tag);
    }

    private void realmTick(@Nullable LivingEntity target) {
        switch (realmUp) {
            case 0 -> elementsTick();
            default -> { }
        }
    }

    /** A realm's gate lamp lit, as an arena edit (decision E8), when the throne's lamp of that realm stands there. */
    private void lightLamp(Realm realm) {
        BlockPos c = throne();
        if (c == null) return;
        BlockPos at = c.offset(ZenithArena.lamp(realm));
        BlockState s = level().getBlockState(at);
        if (s.is(ZenithBlocks.ZENITH_LAMP.get()) && s.getValue(ZenithLampBlock.REALM) == realm) {
            arena().set(at, s.setValue(ZenithLampBlock.LIT, true), TAG_LAMPS, ArenaEditData.FOREVER);
        }
    }

    /** The Zenith floor's top blocks (stone, seam stone) from {@code inner} to {@code outer} blocks of C. */
    List<BlockPos> floorTop(BlockPos c, double inner, double outer) {
        List<BlockPos> out = new ArrayList<>();
        int r = (int) Math.ceil(outer);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double d2 = dx * dx + dz * dz;
                if (d2 > outer * outer || d2 < inner * inner) continue;
                BlockPos pos = c.offset(dx, -1, dz);
                if (zenithFloor(level().getBlockState(pos))) out.add(pos);
            }
        }
        return out;
    }

    static boolean zenithFloor(BlockState s) {
        return s.is(ZenithBlocks.ZENITH_STONE.get()) || s.is(ZenithBlocks.ZENITH_SEAM_STONE.get());
    }

    // ---- the Elements realm (Task 11) -------------------------------------------------------

    /** The blade's four elements in their order, with their colour and their quarter's block (themed, harmless). */
    public enum Element {
        FROST(0x9ED8FF, Blocks.PACKED_ICE), TIDE(0x2FB6B0, Blocks.PRISMARINE), STORM(0xF5E26B, Blocks.OXIDIZED_COPPER),
        MAGMA(0xFF7A2E, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS);

        public final int colour;
        private final net.minecraft.world.level.block.Block floor;

        Element(int colour, net.minecraft.world.level.block.Block floor) {
            this.colour = colour;
            this.floor = floor;
        }

        public BlockState floor() {
            return floor.defaultBlockState();
        }

        /** The quarter of a column (dx, dz from C): south frost, east tide, north storm, west magma. */
        public static Element quarter(int dx, int dz) {
            if (dz >= Math.abs(dx)) return FROST;
            if (dx > Math.abs(dz)) return TIDE;
            if (-dz >= Math.abs(dx)) return STORM;
            return MAGMA;
        }
    }

    public static final List<String> ELEMENTS_MOVES = List.of("elemental_cascade", "elemental_wave");
    /** The quarters' reach from C. */
    public static final double ELEMENTS_RADIUS = 26;
    /** Decision E7: 12 seconds an element, frost first. */
    public static final int ELEMENT_TICKS = 240;
    /** Frost's slowness (Slowness II, 3 s), tide's throw, storm's jump reach, magma's patch (6 s, 3 x 3). */
    public static final int FROST_TICKS = 60, MAGMA_TICKS = 120;
    public static final double TIDE_KNOCKBACK = 1.8, STORM_REACH = 6, MAGMA_HALF = 1.5;
    /** Fourfold Cascade: four circles, one every 8 ticks from the impact, at the target and 5 blocks round it. */
    public static final int CASCADE_WINDUP = 20, CASCADE_EVERY = 8, CASCADE_ACTIVE = 26, CASCADE_RECOVERY = 12;
    public static final double CASCADE_RADIUS = 3.5, CASCADE_OFFSET = 5;
    /** Elemental Wave: a cone of the blade's element. */
    public static final int WAVE_WINDUP = 18, WAVE_ACTIVE = 6, WAVE_RECOVERY = 14;
    public static final double WAVE_HALF_ANGLE = 35, WAVE_REACH = 14;

    /** A cascade circle's own element while its hits land; null otherwise. */
    private @Nullable Element rider;
    private final Vec3[] cascade = new Vec3[4];

    /** The element at {@code ticks} after the realm's setup. */
    public static Element elementAt(long ticks) {
        return Element.values()[(int) ((ticks / ELEMENT_TICKS) % 4)];
    }

    /** The blade's element now; null outside the Elements realm. */
    public @Nullable Element element() {
        return realmUp == 0 ? elementAt(realmTicks()) : null;
    }

    /** Tests: the blade turned to {@code e} now (the clock moved, so its rhythm goes on from there). */
    public void forceElement(Element e) {
        if (realmUp != 0) return;
        realmSince = level().getGameTime() - (long) e.ordinal() * ELEMENT_TICKS;
    }

    /** The burning patches' life: 6 s, x1.5 from tier IV on (decision E7). */
    public int magmaTicks() {
        return hazardTicks(MAGMA_TICKS);
    }

    private void setUpElements() {
        BlockPos c = throne();
        if (c == null) return;
        ArenaEdits.Group g = arena().group(TAG_ELEMENTS, ArenaEditData.FOREVER);
        for (BlockPos pos : floorTop(c, 0, ELEMENTS_RADIUS)) g.set(pos, Element.quarter(pos.getX() - c.getX(), pos.getZ() - c.getZ()).floor());
    }

    private void elementsTick() {
        long t = realmTicks();
        Element el = elementAt(t);
        if (t % ELEMENT_TICKS == 0) hint("blade_" + el.name().toLowerCase(java.util.Locale.ROOT));
        if (t % 5 == 0) dust(position().add(getLookAngle().scale(0.8)).add(0, 1.8, 0), el.colour, 4, 0.25);
    }

    private void bladeRider(Element el, LivingEntity e, float damage) {
        switch (el) {
            case FROST -> e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, FROST_TICKS, 1), this);
            case TIDE -> BossKnockback.knockback(e, TIDE_KNOCKBACK, getX() - e.getX(), getZ() - e.getZ());
            case STORM -> stormJump(e, damage);
            case MAGMA -> magmaPatch(e.position());
        }
    }

    /** Storm (spec §2.2): once an attack, to the nearest other player within 6 the attack has not hit, at half (never under 11). */
    private void stormJump(LivingEntity from, float damage) {
        if (strikes.jumped) return;
        Player next = null;
        double best = STORM_REACH * STORM_REACH;
        for (Player p : level().players()) {
            if (p == from || !isEnemy(p) || strikes.struck.contains(p.getUUID())) continue;
            double d = p.distanceToSqr(from);
            if (d <= best) {
                best = d;
                next = p;
            }
        }
        if (next == null) return;
        strikes.jumped = true;
        strikes.struck.add(next.getUUID());
        if (strike(next, AscendantDamage.stormJump(damage))) {
            Vec3 a = from.position().add(0, 1, 0), b = next.position().add(0, 1, 0);
            for (int s = 0; s <= 8; s++) particles(ParticleTypes.ELECTRIC_SPARK, a.lerp(b, s / 8.0), 2, 0.05);
        }
    }

    /** Magma (spec §2.2): a burning 3 x 3 patch at the victim's feet, on the one damage-over-time clock (R3). */
    private void magmaPatch(Vec3 at) {
        Telegraph patch = Telegraph.square(floor(at), new Vec3(0, 0, 1), MAGMA_HALF);
        int epoch = realmEpoch;
        realmHazards.add(Hazard.start(this, patch, magmaTicks(), AscendantDamage.DOT_GATE, v -> {
            if (epoch == realmEpoch) dot.strike(this, v, AscendantDamage.MAGMA_PULSE);
        }));
        particles(ParticleTypes.LAVA, floor(at).add(0, 0.2, 0), 6, 0.8);
    }

    private void registerElements() {
        // Four warning circles strike one after another, one per element, each with its rider.
        attacks.add(BossAttack.of("elemental_cascade").phases(0, 0).range(0, 20).cooldown(140).weight(10)
                .windup(CASCADE_WINDUP).active(CASCADE_ACTIVE).recovery(CASCADE_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    aim = flat(position(), t.position());
                    Vec3 at = floor(t.position());
                    cascade[0] = at;
                    for (int k = 1; k < 4; k++) cascade[k] = floor(at.add(aim.yRot((float) Math.toRadians(90 * k)).scale(CASCADE_OFFSET)));
                    for (int k = 0; k < 4; k++) {
                        telegraph(Telegraph.circle(cascade[k], CASCADE_RADIUS), Element.values()[k].colour, CASCADE_WINDUP + k * CASCADE_EVERY);
                    }
                })
                .onImpact((b, t, i) -> cascadeCircle(0, new HashSet<>()))
                .onTick((b, t, i) -> {
                    int k = i - CASCADE_WINDUP;
                    if (k > 0 && k % CASCADE_EVERY == 0 && k / CASCADE_EVERY < 4) cascadeCircle(k / CASCADE_EVERY, null);
                }));

        // A wave of the blade's element along a cone.
        attacks.add(BossAttack.of("elemental_wave").phases(0, 0).range(0, WAVE_REACH).cooldown(120).weight(10)
                .windup(WAVE_WINDUP).active(WAVE_ACTIVE).recovery(WAVE_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    aim = flat(position(), t.position());
                    Element el = element();
                    telegraph(Telegraph.cone(floor(position()), aim, WAVE_HALF_ANGLE, WAVE_REACH), el != null ? el.colour : GOLD);
                })
                .onTick((b, t, i) -> holdFacing(position().add(aim)))
                .onImpact((b, t, i) -> {
                    hitAll(Telegraph.cone(floor(position()), aim, WAVE_HALF_ANGLE, WAVE_REACH), AscendantDamage.WAVE);
                    Element el = element();
                    for (int s = 2; s <= (int) WAVE_REACH; s += 2) {
                        for (int a = -30; a <= 30; a += 15) {
                            dust(position().add(aim.yRot((float) Math.toRadians(a)).scale(s)).add(0, 0.5, 0), el != null ? el.colour : GOLD, 1, 0.1);
                        }
                    }
                    playSound(SoundEvents.GENERIC_SPLASH, 2f, 0.6f);
                }));
    }

    /** One cascade circle with its element as the rider: each player once over all four circles. */
    private Set<java.util.UUID> cascadeHits = new HashSet<>();

    private void cascadeCircle(int k, @Nullable Set<java.util.UUID> fresh) {
        if (fresh != null) cascadeHits = fresh;
        Element el = Element.values()[k];
        rider = el;
        try {
            for (LivingEntity e : enemiesIn(Telegraph.circle(cascade[k], CASCADE_RADIUS))) hit(e, AscendantDamage.CASCADE, cascadeHits);
        } finally {
            rider = null;
        }
        dust(cascade[k].add(0, 0.3, 0), el.colour, 30, CASCADE_RADIUS * 0.5);
    }
```

The cascade's four circles share one pattern set (decision E5: "24 once (four circles)"), so a player standing where two circles overlap is hit once.

- [ ] **Step 4: The blade's hints**

`LangGen.firstAscendant()`:

```java
        add("message.celestialascent.hint.blade_frost", "His blade turns to frost: its hits slow");
        add("message.celestialascent.hint.blade_tide", "His blade turns to tide: its hits throw you back");
        add("message.celestialascent.hint.blade_storm", "His blade turns to storm: spread out, its hits jump");
        add("message.celestialascent.hint.blade_magma", "His blade turns to magma: its hits leave burning ground");
```

`LangGenDe.firstAscendant()`:

```java
        de("message.celestialascent.hint.blade_frost", "Seine Klinge wird zu Frost: ihre Treffer verlangsamen");
        de("message.celestialascent.hint.blade_tide", "Seine Klinge wird zur Flut: ihre Treffer werfen zurück");
        de("message.celestialascent.hint.blade_storm", "Seine Klinge wird zum Sturm: verteilt euch, ihre Treffer springen über");
        de("message.celestialascent.hint.blade_magma", "Seine Klinge wird zu Magma: ihre Treffer hinterlassen brennenden Boden");
```

- [ ] **Step 5: Placeholder clips**

In `first_ascendant_placeholder.py` add to `ATTACKS`: `'elemental_cascade': 2.9,` and `'elemental_wave': 1.9,`. Run `cd tools/art/bosses && python first_ascendant_placeholder.py`. Expected: `wrote the First Ascendant placeholder`; only the animation file changes.

- [ ] **Step 6: Run the batch**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_elements:'`
Expected: `All 6 required tests passed :)`. Then `-PtestOnly='^b3a_kit:'`: 8 pass (the base kit in phase 0 now carries the blade's riders: Task 10's damage tests strike in phase 0 with frost, which slows but adds no damage).

- [ ] **Step 7: Timings** — `./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'`, then the same without `-PwriteTimings`: passes.

- [ ] **Step 8: Mutation checks**

1. In `onPhaseChange` remove `tearDownRealm();`. Run the batch. Expected: FAIL in `quartersMadeAndRestored` ("torn down at the TRANSITION's start"). Restore.
2. In `stormJump` remove `if (strikes.jumped) return;`. Run the batch. Expected: FAIL in `stormJumpsToTheNearestOtherPlayerOnce` ("a: no jump back" or "b: one jump an attack"). Restore; rerun: 6 pass.

- [ ] **Step 9: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1730 required tests passed :)`.

- [ ] **Step 10: runData**

Run: `./gradlew runData`, then `git status --short`.
Expected, besides this task's source files: ` M src/generated/resources/assets/celestialascent/lang/en_us.json`, ` M src/generated/resources/assets/celestialascent/lang/de_de.json` only.

- [ ] **Step 11: Encodings check** (header).

- [ ] **Step 12: Commit**

Message file `...\scratchpad\b3a\t11\msg.txt` (UTF-8, LF):

```
B3a Task 11: the Elements realm

The realm machinery (set up lazily after the intro or TRANSITION, torn
down at the next one, skipped realms never stand, the gate lamp as an
arena edit), the four quarters on the Zenith floor, the Elemental
Blade's clock and riders (frost, tide, storm jump, magma patch on the
one clock), Fourfold Cascade and Elemental Wave.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant/FirstAscendant.java src/main/java/com/celestialascent/test/ElementsRealmTests.java src/main/java/com/celestialascent/test/AscendantKitTests.java src/main/java/com/celestialascent/test/TrialTestKit.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java tools/art/bosses/first_ascendant_placeholder.py tools/art/timings/first_ascendant.json src/main/resources/assets/celestialascent/animations/entity/first_ascendant.animation.json src/generated/resources && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t11/msg.txt`

---

### Task 12: The Ender realm

**Spec:** §2.2 phase 2. **Decisions:** E3, E4f, E7 (pylons), E8, E5.

Four broken purpur pillars (2 × 2) inside the platform, two purpur pylons on the rim (24 blocks east and west of C), each with two end rods on top, all raised with `LineWall` as arena edits. A standing pylon (one rod left at least) sweeps a beam at a player every 160 ticks, warned 30 ticks by a line; the beam is a chest-high ray from the pylon, so the pillars (3 to 5 high) block it. The lance is no entity: the spot and its rings are his own zones (decision E4f needs no `OneShotCap` change).

**Files:**
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (the Ender realm, `blink_chain`, `imperial_lance`)
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (`K_REALM_ENDER`)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java`, `LangGenDe.java` (the pylons' hint)
- Modify: `tools/art/bosses/first_ascendant_placeholder.py`; regenerated animation file; `tools/art/timings/first_ascendant.json`
- Test: `src/main/java/com/celestialascent/test/EnderRealmTests.java` (new, 5 tests)

- [ ] **Step 1: The failing tests**

In `TrialTestKit.java` add: `static final int K_REALM_ENDER = 92;`

Create `src/main/java/com/celestialascent/test/EnderRealmTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithLampBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** B3a Task 12: the Ender realm (spec §2.2 phase 2; decisions E7, E8). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class EnderRealmTests {
    static final String ENDER = "b3a_ender";
    private static final int START = AscendantKitTests.START;

    /**
     * On a placed throne the four pillars and the two pylons rise, each pylon with its two end rods, and the Ender lamp
     * lights; at the next stage change every block of them is restored and the lamp goes dark.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 200)
    public static void pylonsAndPillarsRise(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_ENDER);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 1);
        h.runAfterDelay(40, () -> {
            for (int[] s : FirstAscendant.PILLARS) {
                for (int y = 0; y < s[2]; y++) {
                    h.assertTrue(level.getBlockState(c.offset(s[0], y, s[1])).is(Blocks.PURPUR_PILLAR), "pillar at " + s[0] + "," + s[1] + " row " + y);
                }
            }
            for (int p = 0; p < FirstAscendant.PYLON_COUNT; p++) {
                BlockPos base = c.offset(FirstAscendant.PYLONS[p][0], 0, FirstAscendant.PYLONS[p][1]);
                h.assertTrue(level.getBlockState(base).is(Blocks.PURPUR_BLOCK), "pylon " + p + " stands");
                CoreTests.eq(h, 2, k.rods(p).size(), "pylon " + p + " carries two rods");
                h.assertTrue(level.getBlockState(base.above(FirstAscendant.PYLON_HEIGHT)).is(Blocks.END_ROD), "a rod on pylon " + p);
            }
            h.assertTrue(level.getBlockState(c.offset(ZenithArena.lamp(Realm.ENDER))).getValue(ZenithLampBlock.LIT), "the Ender lamp is lit");
            k.setHealth(k.getMaxHealth() * 0.65f);
        });
        h.runAfterDelay(44, () -> {
            CoreTests.eq(h, 2, k.phase(), "stage 3 began");
            for (int[] s : FirstAscendant.PILLARS) h.assertTrue(level.getBlockState(c.offset(s[0], 0, s[1])).isAir(), "pillar gone at " + s[0] + "," + s[1]);
            for (int p = 0; p < FirstAscendant.PYLON_COUNT; p++) {
                BlockPos base = c.offset(FirstAscendant.PYLONS[p][0], 0, FirstAscendant.PYLONS[p][1]);
                h.assertTrue(level.getBlockState(base).isAir() && level.getBlockState(base.above(FirstAscendant.PYLON_HEIGHT)).isAir(), "pylon " + p + " and its rods gone");
            }
            h.assertFalse(level.getBlockState(c.offset(ZenithArena.lamp(Realm.ENDER))).getValue(ZenithLampBlock.LIT), "the Ender lamp went dark");
            h.succeed();
        });
    }

    /** A beam: warned 30 ticks, then 20 to a player in the open on its line; one behind a pillar takes nothing. */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 200)
    public static void beamHitsInTheOpenAndPillarsBlockIt(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 1);
        for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(6, y, 4), Blocks.STONE);
        ServerPlayer open = AscendantKitTests.victim(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer behind = AscendantKitTests.victim(h, new Vec3(10.5, 2, 4.5));
        float[] onOpen = TrialArenaMechanicsTests.tracker(h, k, open);
        float[] onBehind = TrialArenaMechanicsTests.tracker(h, k, behind);
        h.runAfterDelay(START, () -> k.beam(h.absoluteVec(new Vec3(2.5, 2, 4.5)), new Vec3(1, 0, 0)));
        h.runAfterDelay(START + FirstAscendant.BEAM_WARNING - 2, () -> AscendantKitTests.near(h, 0, onOpen[0], "nothing during the warning"));
        h.runAfterDelay(START + FirstAscendant.BEAM_WARNING + 3, () -> {
            AscendantKitTests.near(h, AscendantDamage.BEAM, onOpen[0], "the beam in the open");
            AscendantKitTests.near(h, 0, onBehind[0], "the pillar blocks it");
            h.succeed();
        });
    }

    /** Blink Chain: he blinks through three marked points; a player at the first point is cut by the two lines meeting there, each once. */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 200)
    public static void blinkChainCutsEachLineOnce(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 1);
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.5));
        AscendantKitTests.target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> k.forceAttack("blink_chain", p));
        h.runAfterDelay(START + 70, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.BLINK, dealt[0], "the line to the first point and the line from it");
            h.assertTrue(k.position().distanceTo(p.position()) > 4, "he blinked on through: " + k.position());
            h.succeed();
        });
    }

    /** Imperial Lance: three rings pulse round its spot; a player at the spot and one 4 blocks off each take one ring (16). */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 200)
    public static void imperialLancePulsesThreeRings(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 1);
        ServerPlayer a = AscendantKitTests.victim(h, new Vec3(8.5, 2, 6.5));
        ServerPlayer b = AscendantKitTests.victim(h, new Vec3(8.5, 2, 2.5));
        AscendantKitTests.target(h, k, a);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        h.runAfterDelay(START, () -> k.forceAttack("imperial_lance", a));
        h.runAfterDelay(START + 70, () -> {
            AscendantKitTests.near(h, AscendantDamage.LANCE, onA[0], "the first ring at the spot");
            AscendantKitTests.near(h, AscendantDamage.LANCE, onB[0], "the second ring, 4 blocks off");
            h.succeed();
        });
    }

    /** The realm's moves only in its phase; the pillars inside the platform, the pylons on its rim, none on a gate. */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER)
    public static void enderMovesAndPlacesOnlyInTheirRealm(GameTestHelper h) {
        FirstAscendant k = com.celestialascent.ascendant.Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        for (String id : FirstAscendant.ENDER_MOVES) {
            for (int p = 0; p <= 4; p++) CoreTests.eq(h, p == 1, k.attack(id).allowedIn(p), id + " in phase " + p);
        }
        for (int[] s : FirstAscendant.PILLARS) {
            for (int[] d : new int[][]{{0, 0}, {1, 0}, {0, 1}, {1, 1}}) {
                int x = s[0] + d[0], z = s[1] + d[1];
                h.assertTrue(x * x + z * z <= 14 * 14, "pillars inside the platform: " + x + "," + z);
                h.assertTrue(ZenithArena.island(x, z) != ZenithArena.OUTSIDE && ZenithArena.island(x, z) != ZenithArena.GATE, "on the floor: " + x + "," + z);
            }
        }
        for (int[] p : FirstAscendant.PYLONS) {
            double r = Math.sqrt(p[0] * p[0] + p[1] * p[1]);
            h.assertTrue(r >= 20 && r <= 26, "a pylon on the rim: " + r);
            h.assertTrue(ZenithArena.island(p[0], p[1]) != ZenithArena.OUTSIDE && ZenithArena.island(p[0], p[1]) != ZenithArena.GATE, "on the floor");
        }
        k.discard();
        h.succeed();
    }
}
```

- [ ] **Step 2: Run them and watch them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_ender:'`
Expected: compile errors: `PILLARS`, `PYLONS`, `PYLON_HEIGHT`, `rods`, `beam`, `BEAM_WARNING`, `ENDER_MOVES` do not exist.

- [ ] **Step 3: The Ender realm**

In `FirstAscendant.java` add the imports `com.celestialascent.boss.LineWall`, `net.minecraft.world.level.ClipContext`, `net.minecraft.world.level.block.EndRodBlock`, `net.minecraft.core.Direction`, `net.minecraft.world.phys.HitResult`. In `registerAttacks()` add `registerEnder();` after `registerElements();`. In `setUpRealm`'s switch add `case 1 -> setUpEnder();` and in `realmTick`'s switch `case 1 -> enderTick(target);`. Add:

```java
    // ---- the Ender realm (Task 12) ----------------------------------------------------------

    public static final List<String> ENDER_MOVES = List.of("blink_chain", "imperial_lance");
    /** The four broken pillars: (dx, dz) of a 2 x 2 column's north-west corner from C, and its height. */
    public static final int[][] PILLARS = {{11, 0, 4}, {-12, 0, 5}, {0, 11, 3}, {0, -12, 4}};
    /** The two pylons on the rim: (dx, dz) from C; a column of 4 purpur, two end rods on top. */
    public static final int[][] PYLONS = {{24, 0}, {-24, 0}};
    public static final int PYLON_HEIGHT = 4, ROW_DELAY = 3;
    /** Decision E7: a beam every 160 ticks a pylon (the second half a beat later), warned 30 ticks, first 40 ticks in. */
    public static final int BEAM_FIRST = 40, BEAM_EVERY = 160, BEAM_WARNING = 30;
    public static final double BEAM_LENGTH = 52, BEAM_HALF_WIDTH = 1.0, BEAM_HEIGHT = 1.2;
    /** Blink Chain: three points, a blink every 6 ticks from the impact. */
    public static final int BLINK_WINDUP = 24, BLINK_EVERY = 6, BLINK_ACTIVE = 14, BLINK_RECOVERY = 16;
    public static final double BLINK_STEP = 6, BLINK_HALF_WIDTH = 1.0;
    /** Imperial Lance: three rings 3 wide round its spot, one every 12 ticks from the impact. */
    public static final int LANCE_WINDUP = 18, LANCE_EVERY = 12, LANCE_ACTIVE = 26, LANCE_RECOVERY = 12;
    public static final double LANCE_RING = 3;

    private static final BlockState ROD = Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP);
    private final Vec3[] blink = new Vec3[3];
    private Vec3 lanceAt = Vec3.ZERO;

    /** A pylon's end rods standing now (boss-placed blocks; broken ones are gone from the list). */
    public List<BlockPos> rods(int k) {
        return arena().positions(rodTag(k));
    }

    /** The beam's afterglow: 40 ticks, x1.5 from tier IV on (decision E7). */
    public int afterglowTicks() {
        return hazardTicks(AscendantDamage.AFTERGLOW_TICKS);
    }

    private void setUpEnder() {
        BlockPos c = throne();
        if (c == null) return;
        ArenaEdits.Group pillars = arena().group(TAG_PILLARS, ArenaEditData.FOREVER);
        for (int[] s : PILLARS) {
            List<BlockPos> bases = List.of(c.offset(s[0], 0, s[1]), c.offset(s[0] + 1, 0, s[1]), c.offset(s[0], 0, s[1] + 1), c.offset(s[0] + 1, 0, s[1] + 1));
            LineWall.raise(this, bases, s[2], r -> Blocks.PURPUR_PILLAR.defaultBlockState(), ROW_DELAY, pillars);
        }
        int epoch = realmEpoch;
        for (int k = 0; k < PYLON_COUNT; k++) {
            BlockPos base = c.offset(PYLONS[k][0], 0, PYLONS[k][1]);
            LineWall.raise(this, List.of(base), PYLON_HEIGHT, r -> Blocks.PURPUR_BLOCK.defaultBlockState(), ROW_DELAY,
                    arena().group(pylonTag(k), ArenaEditData.FOREVER));
            int pylon = k;
            laterUnlessDead(PYLON_HEIGHT * ROW_DELAY + 2, () -> {
                if (epoch != realmEpoch) return;
                ArenaEdits.Group rods = arena().group(rodTag(pylon), ArenaEditData.FOREVER);
                rods.set(base.above(PYLON_HEIGHT), ROD);
                rods.set(base.above(PYLON_HEIGHT + 1), ROD);
            });
        }
        hint("ender_pylons");
    }

    /** Each pylon with a rod left fires on its clock at a player (his target first). */
    private void enderTick(@Nullable LivingEntity target) {
        BlockPos c = throne();
        if (c == null) return;
        long t = realmTicks();
        for (int k = 0; k < PYLON_COUNT; k++) {
            long since = t - BEAM_FIRST - (long) k * (BEAM_EVERY / 2);
            if (since < 0 || since % BEAM_EVERY != 0 || rods(k).isEmpty()) continue;
            Vec3 base = Vec3.atBottomCenterOf(c.offset(PYLONS[k][0], 0, PYLONS[k][1]));
            LivingEntity at = target != null && isEnemy(target) && target.distanceTo(this) < 48 ? target : null;
            if (at == null) for (Player p : playersNear(48)) if (isEnemy(p)) { at = p; break; }
            if (at != null) beam(base, flat(base, at.position()));
        }
    }

    /**
     * A pylon's beam from {@code from} (floor level at the pylon) along {@code dir}: a warning line for 30 ticks, then 20 to
     * each player on the line whom a chest-high ray from the pylon reaches (pillars block it), and an afterglow on the line,
     * 8 a pulse on the one clock, for 40 ticks (tier IV 60). Public for tests.
     */
    public void beam(Vec3 from, Vec3 dir) {
        Telegraph line = Telegraph.line(from, from.add(dir.scale(BEAM_LENGTH)), BEAM_HALF_WIDTH);
        arenaZone(line, Realm.ENDER.colour(), BEAM_WARNING);
        int epoch = realmEpoch;
        laterUnlessDead(BEAM_WARNING, () -> {
            if (epoch != realmEpoch) return;
            Vec3 eye = from.add(dir).add(0, BEAM_HEIGHT, 0);
            for (LivingEntity e : enemiesIn(line)) if (clearShot(eye, e)) strike(e, AscendantDamage.BEAM);
            realmHazards.add(Hazard.start(this, line, afterglowTicks(), AscendantDamage.DOT_GATE, v -> {
                if (epoch == realmEpoch && clearShot(eye, v)) dot.strike(this, v, AscendantDamage.AFTERGLOW);
            }));
            for (double s = 1; s < BEAM_LENGTH; s += 1) particles(ParticleTypes.END_ROD, eye.add(dir.scale(s)), 1, 0);
            playSound(SoundEvents.BEACON_DEACTIVATE, 2f, 1.6f);
        });
    }

    /** Whether a chest-high ray from {@code eye} reaches {@code e} without a block between. */
    private boolean clearShot(Vec3 eye, LivingEntity e) {
        Vec3 to = e.position().add(0, BEAM_HEIGHT, 0);
        return level().clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    private void registerEnder() {
        // He marks three points with warning lines, then blinks through all three, cutting along the lines.
        attacks.add(BossAttack.of("blink_chain").phases(1, 1).range(0, 24).cooldown(140).weight(10)
                .windup(BLINK_WINDUP).active(BLINK_ACTIVE).recovery(BLINK_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    aim = flat(position(), t.position());
                    aimFrom = position();
                    blink[0] = new Vec3(t.getX(), getY(), t.getZ());
                    blink[1] = blink[0].add(aim.yRot((float) Math.toRadians(60)).scale(BLINK_STEP));
                    blink[2] = blink[1].add(aim.yRot((float) Math.toRadians(-60)).scale(BLINK_STEP));
                    for (int k = 0; k < 3; k++) {
                        if (!standable(blink[k])) blink[k] = k == 0 ? aimFrom : blink[k - 1];
                        telegraph(blinkLine(k), Realm.ENDER.colour(), BLINK_WINDUP + k * BLINK_EVERY);
                    }
                })
                .onImpact((b, t, i) -> blinkTo(0))
                .onTick((b, t, i) -> {
                    int k = i - BLINK_WINDUP;
                    if (k > 0 && k % BLINK_EVERY == 0 && k / BLINK_EVERY < 3) blinkTo(k / BLINK_EVERY);
                }));

        // He throws a spear of ender energy into the floor; three warning rings pulse round it.
        attacks.add(BossAttack.of("imperial_lance").phases(1, 1).range(0, 24).cooldown(120).weight(10)
                .windup(LANCE_WINDUP).active(LANCE_ACTIVE).recovery(LANCE_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    lanceAt = floor(t.position());
                    for (int k = 0; k < 3; k++) telegraph(lanceRing(k), Realm.ENDER.colour(), LANCE_WINDUP + k * LANCE_EVERY);
                })
                .onImpact((b, t, i) -> lancePulse(0))
                .onTick((b, t, i) -> {
                    int k = i - LANCE_WINDUP;
                    if (k >= 0 && k % 4 == 0) for (int y = 0; y < 3; y++) particles(ParticleTypes.END_ROD, lanceAt.add(0, y, 0), 1, 0);
                    if (k > 0 && k % LANCE_EVERY == 0 && k / LANCE_EVERY < 3) lancePulse(k / LANCE_EVERY);
                }));
    }

    private Telegraph blinkLine(int k) {
        Vec3 from = k == 0 ? aimFrom : blink[k - 1];
        return Telegraph.line(floor(from), floor(blink[k]), BLINK_HALF_WIDTH);
    }

    /** The k-th blink (announced: CelestialBoss.teleportTo) and its line's cut, each player once a line. */
    private void blinkTo(int k) {
        teleportTo(blink[k].x, blink[k].y, blink[k].z);
        hitAll(blinkLine(k), AscendantDamage.BLINK);
        playSound(SoundEvents.ENDERMAN_TELEPORT, 1.5f, 0.8f);
    }

    /** Ring k round the lance: the circle of 3 first, then 3 to 6, then 6 to 9. */
    private Telegraph lanceRing(int k) {
        return k == 0 ? Telegraph.circle(lanceAt, LANCE_RING) : Telegraph.ring(lanceAt, LANCE_RING * k, LANCE_RING * (k + 1));
    }

    private void lancePulse(int k) {
        hitAll(lanceRing(k), AscendantDamage.LANCE);
        for (int a = 0; a < 360; a += 20) {
            Vec3 d = new Vec3(0, 0, 1).yRot((float) Math.toRadians(a));
            dust(lanceAt.add(d.scale(LANCE_RING * (k + 1))).add(0, 0.3, 0), Realm.ENDER.colour(), 1, 0.05);
        }
        playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 2f, 0.6f + 0.2f * k);
    }
```

`LineWall.raise`'s signature is `raise(CelestialBoss, List<BlockPos> bases, int height, IntFunction<BlockState> rowState, int rowDelay, ArenaEdits.Group group)` (`boss/LineWall.java:101`); a base is the lowest block of a column (the Storm Colossus's pylon passes its base so). If it is the floor block instead, pass `base.below()` and keep the tests' row checks (`c.offset(dx, y, dz)` for `y` from 0) by adjusting them by one, and say so. If the realm is torn down while a raise is still climbing (a stage change within 15 ticks), the next realm's `setUpRealm` expires the tags again once those rows stand.

- [ ] **Step 4: The pylons' hint**

`LangGen.firstAscendant()`: `add("message.celestialascent.hint.ender_pylons", "Pylons rise: hide behind the pillars, break both end rods to silence one");`
`LangGenDe.firstAscendant()`: `de("message.celestialascent.hint.ender_pylons", "Pylonen erheben sich: deckt euch hinter den Säulen, zerbrecht beide Endstäbe, um einen zum Schweigen zu bringen");`

- [ ] **Step 5: Placeholder clips** — add `'blink_chain': 2.7,` and `'imperial_lance': 2.8,` to `ATTACKS`; run the script (only the animation file changes).

- [ ] **Step 6: Run the batch**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_ender:'`
Expected: `All 5 required tests passed :)`.

- [ ] **Step 7: Timings** — `./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'`, then the same without `-PwriteTimings`: passes.

- [ ] **Step 8: Mutation check**

In `beam` replace `if (clearShot(eye, e))` by `if (true)`. Run the batch. Expected: FAIL in `beamHitsInTheOpenAndPillarsBlockIt` ("the pillar blocks it"). Restore; rerun: 5 pass.

- [ ] **Step 9: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1735 required tests passed :)`.

- [ ] **Step 10: runData** — `git status --short` after `./gradlew runData`: besides the source files, only the two lang files modified.

- [ ] **Step 11: Encodings check** (header).

- [ ] **Step 12: Commit**

Message file `...\scratchpad\b3a\t12\msg.txt` (UTF-8, LF):

```
B3a Task 12: the Ender realm

Four broken pillars and two rim pylons rise as arena edits, each pylon
with two boss-placed end rods; a standing pylon sweeps a beam every 160
ticks (warned 30, a chest-high ray the pillars block, an afterglow on
the one clock); Blink Chain and Imperial Lance.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant/FirstAscendant.java src/main/java/com/celestialascent/test/EnderRealmTests.java src/main/java/com/celestialascent/test/TrialTestKit.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java tools/art/bosses/first_ascendant_placeholder.py tools/art/timings/first_ascendant.json src/main/resources/assets/celestialascent/animations/entity/first_ascendant.animation.json src/generated/resources && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t12/msg.txt`

---

### Task 13: The Stars realm

**Spec:** §2.2 phase 3. **Decisions:** E3, E7 (constellation), E8, E5.

The floor within 26 turns to star glass (black stained glass, a sea lantern in the brick layer under every eleventh column as the stars below), and the sky darkens: the client reads his synced phase (`CelestialBoss.PHASE`, no payload) and fades the Zenith's stars and nebulae to 15 % over 40 ticks while a living knight in the Stars realm is within 96 blocks, and back after (coordinator's answer 11, overruling planner's open question 11). The constellation is drawn round his home on every preset and anywhere (no blocks), every 300 ticks from 60 ticks in: 6, 7, then 8 stars on a ring 6 to 22 blocks out, joined in a closed loop with one chord more each time, warned 60 ticks, 5 less each time, never under 40.

**Files:**
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (the Stars realm, `Constellation`, `starfall`, `star_crescent`, `STARS`)
- Create: `src/main/java/com/celestialascent/ascendant/StarsSky.java` (the dark sky's rule, no client imports; coordinator's answer 11)
- Create: `src/main/java/com/celestialascent/client/ZenithSky.java` (the star field's brightness, stepped each client tick)
- Modify: `src/main/java/com/celestialascent/client/SkyRenderer.java` (`FallenStarsEffects`: stars, nebulae and fog scaled by `ZenithSky.factor()`; CRLF file)
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (`K_REALM_STARS`)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java`, `LangGenDe.java` (the constellation's hint)
- Modify: `tools/art/bosses/first_ascendant_placeholder.py`; regenerated animation file; `tools/art/timings/first_ascendant.json`
- Test: `src/main/java/com/celestialascent/test/StarsRealmTests.java` (new, 5 tests)

- [ ] **Step 1: The failing tests**

In `TrialTestKit.java` add: `static final int K_REALM_STARS = 93;`

Create `src/main/java/com/celestialascent/test/StarsRealmTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.FirstAscendant.Constellation;
import com.celestialascent.ascendant.StarsSky;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithLampBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** B3a Task 13: the Stars realm (spec §2.2 phase 3; decisions E7, E8). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class StarsRealmTests {
    static final String STARS = "b3a_stars";
    private static final int START = AscendantKitTests.START;

    /**
     * On a placed throne the floor within 26 turns to star glass with lanterns under it, the Stars lamp lights; all restored
     * at the next stage; while he is in the Stars realm the sky's rule darkens it (coordinator's answer 11).
     */
    @GameTest(template = CoreTests.FLOOR, batch = STARS, timeoutTicks = 200)
    public static void starGlassMadeAndRestored(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_STARS);
        BlockPos top = c.offset(3, -1, 10), star = c.offset(0, -2, 0), out = c.offset(0, -1, 28);
        BlockState[] before = {level.getBlockState(top), level.getBlockState(star), level.getBlockState(out)};
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 2);
        h.runAfterDelay(5, () -> {
            h.assertTrue(level.getBlockState(top).is(Blocks.BLACK_STAINED_GLASS), "star glass, not " + level.getBlockState(top));
            h.assertTrue(level.getBlockState(c.offset(0, -1, 0)).is(Blocks.BLACK_STAINED_GLASS), "glass over the centre too");
            h.assertTrue(level.getBlockState(star).is(Blocks.SEA_LANTERN), "a star under the glass at (0, 0): 0 * 7 + 0 * 13 is a multiple of 11");
            CoreTests.eq(h, before[2], level.getBlockState(out), "beyond 26 the floor stays");
            h.assertTrue(level.getBlockState(c.offset(ZenithArena.lamp(Realm.STARS))).getValue(ZenithLampBlock.LIT), "the Stars lamp is lit");
            // The dark sky (coordinator's answer 11): the rule the client steps each tick, from his synced phase.
            h.assertTrue(StarsSky.takesTheStars(k), "in the Stars realm he takes the stars from the sky");
            float f = 1f;
            for (int i = 0; i < StarsSky.FADE_TICKS; i++) f = StarsSky.approach(f, true);
            h.assertTrue(Math.abs(f - StarsSky.DIM) < 1e-4, "the sky dims to DIM in FADE_TICKS ticks, not " + f);
            f = StarsSky.approach(f, true);
            h.assertTrue(Math.abs(f - StarsSky.DIM) < 1e-4, "and stays at DIM, not " + f);
            for (int i = 0; i < StarsSky.FADE_TICKS; i++) f = StarsSky.approach(f, false);
            h.assertTrue(Math.abs(f - 1f) < 1e-4, "and comes back to full in FADE_TICKS ticks, not " + f);
            k.setHealth(k.getMaxHealth() * 0.50f);
        });
        h.runAfterDelay(9, () -> {
            CoreTests.eq(h, 3, k.phase(), "stage 4 began");
            h.assertFalse(StarsSky.takesTheStars(k), "out of the Stars realm the stars come back");
            CoreTests.eq(h, before[0], level.getBlockState(top), "the glass restored");
            CoreTests.eq(h, before[1], level.getBlockState(star), "the lantern restored");
            h.succeed();
        });
    }

    /**
     * Pure: the n-th constellation has 6, 7, then 8 stars on the ring 6 to 22, at least 6 apart, 6 + n lines, warned 60, 55,
     * 50, 45, then 40 and never less; and most of the platform lies in its gaps. The realm's moves only in its phase.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STARS)
    public static void constellationsGrowAndShortenTheirWarning(GameTestHelper h) {
        int[] warn = {60, 55, 50, 45, 40, 40, 40};
        for (int n = 0; n < warn.length; n++) {
            CoreTests.eq(h, warn[n], FirstAscendant.constellationWarning(n), "warning of constellation " + n);
            Constellation k = Constellation.draw(1234L + n, n);
            CoreTests.eq(h, 6 + Math.min(2, n), k.stars().size(), "stars of constellation " + n);
            CoreTests.eq(h, 6 + n, k.lines().size(), "one line more each time, constellation " + n);
            for (int a = 0; a < k.stars().size(); a++) {
                Vec3 s = k.stars().get(a);
                double r = s.horizontalDistance();
                h.assertTrue(r >= 6 - 1e-6 && r <= FirstAscendant.CONSTELLATION_REACH + 1e-6, "a star on the ring: " + r);
                for (int b = a + 1; b < k.stars().size(); b++) {
                    h.assertTrue(s.distanceTo(k.stars().get(b)) >= FirstAscendant.STAR_SPACING - 1e-6, "stars apart");
                }
            }
            List<Telegraph> zones = k.zones(Vec3.ZERO);
            int in = 0, all = 0;
            for (int x = -24; x <= 24; x += 2) {
                for (int z = -24; z <= 24; z += 2) {
                    if (x * x + z * z > 24 * 24) continue;
                    all++;
                    Vec3 p = new Vec3(x, 0, z);
                    for (Telegraph t : zones) if (t.contains(p)) { in++; break; }
                }
            }
            h.assertTrue(in * 10 < all * 6, "gaps to stand in: " + in + " of " + all + " sample points under a line");
        }
        FirstAscendant knight = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        for (String id : FirstAscendant.STARS_MOVES) {
            for (int p = 0; p <= 4; p++) CoreTests.eq(h, p == 2, knight.attack(id).allowedIn(p), id + " in phase " + p);
        }
        knight.discard();
        h.succeed();
    }

    /** A constellation ignites after its warning: 22 once to a player under two of its lines, nothing to one in a gap. */
    @GameTest(template = CoreTests.FLOOR, batch = STARS, timeoutTicks = 200)
    public static void constellationHitsTheLinesOnce(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 2);
        ServerPlayer under = AscendantKitTests.victim(h, AscendantKitTests.FRONT);   // (0, -2) from his home's middle
        ServerPlayer gap = AscendantKitTests.victim(h, new Vec3(8.5, 2, 6.5));        // (0, -6)
        float[] onUnder = TrialArenaMechanicsTests.tracker(h, k, under);
        float[] onGap = TrialArenaMechanicsTests.tracker(h, k, gap);
        Constellation two = new Constellation(
                List.of(new Vec3(-6, 0, -2), new Vec3(6, 0, -2), new Vec3(-4, 0, -6), new Vec3(4, 0, 2)),
                List.of(new int[]{0, 1}, new int[]{2, 3}));
        h.runAfterDelay(START, () -> k.constellation(two, 40));
        h.runAfterDelay(START + 38, () -> AscendantKitTests.near(h, 0, onUnder[0], "nothing during the warning"));
        h.runAfterDelay(START + 44, () -> {
            AscendantKitTests.near(h, AscendantDamage.CONSTELLATION, onUnder[0], "under two lines: once");
            AscendantKitTests.near(h, 0, onGap[0], "in a gap: nothing");
            h.succeed();
        });
    }

    /** Starfall: three waves of falling stars, each following every player; a player standing still takes each wave once (17 x 3). */
    @GameTest(template = CoreTests.FLOOR, batch = STARS, timeoutTicks = 200)
    public static void starfallFollowsEachPlayer(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 2);
        ServerPlayer a = AscendantKitTests.victim(h, new Vec3(8.5, 2, 6.5));
        ServerPlayer b = AscendantKitTests.victim(h, new Vec3(3.5, 2, 9.5));
        AscendantKitTests.target(h, k, a);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        h.runAfterDelay(START, () -> k.forceAttack("starfall", a));
        h.runAfterDelay(START + 70, () -> {
            AscendantKitTests.near(h, 3 * AscendantDamage.STARFALL, onA[0], "three waves on his target");
            AscendantKitTests.near(h, 3 * AscendantDamage.STARFALL, onB[0], "and on the other player");
            h.succeed();
        });
    }

    /** Light Crescent: out along its line and back; a player on it takes 20 twice. */
    @GameTest(template = CoreTests.FLOOR, batch = STARS, timeoutTicks = 200)
    public static void crescentGoesOutAndBack(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 2);
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 4.5));
        AscendantKitTests.target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> k.forceAttack("star_crescent", p));
        h.runAfterDelay(START + FirstAscendant.CRESCENT_WINDUP + 4, () -> AscendantKitTests.near(h, AscendantDamage.CRESCENT, dealt[0], "out"));
        h.runAfterDelay(START + 60, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.CRESCENT, dealt[0], "out and back");
            h.succeed();
        });
    }
}
```

- [ ] **Step 2: Run them and watch them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_stars:'`
Expected: compile errors: `Constellation`, `constellationWarning`, `CONSTELLATION_REACH`, `STAR_SPACING`, `STARS_MOVES`, `constellation(...)`, `CRESCENT_WINDUP`, `StarsSky` do not exist.

- [ ] **Step 3: The Stars realm**

In `FirstAscendant.java`, in `registerAttacks()` add `registerStars();` after `registerEnder();`; in `setUpRealm`'s switch `case 2 -> setUpStars();`; in `realmTick`'s switch `case 2 -> starsTick();`. Add:

```java
    // ---- the Stars realm (Task 13) ----------------------------------------------------------

    public static final List<String> STARS_MOVES = List.of("starfall", "star_crescent");
    public static final double STARS_RADIUS = 26;
    /** Decision E7: a constellation every 300 ticks, the first 60 ticks in; warned 60, 5 less each, never under 40. */
    public static final int CONSTELLATION_FIRST = 60, CONSTELLATION_EVERY = 300, CONSTELLATION_WARNING = 60, CONSTELLATION_MIN_WARNING = 40;
    /** Its stars on the ring 6 to 22 from his home, at least 6 apart; its lines 1.5 wide; a star's own circle. */
    public static final double CONSTELLATION_INNER = 6, CONSTELLATION_REACH = 22, STAR_SPACING = 6, CONSTELLATION_HALF_WIDTH = 0.75, STAR_RADIUS = 1.0;
    /** Starfall: three waves, one every 14 ticks from the impact, a circle following each player. */
    public static final int STARFALL_WINDUP = 16, STARFALL_EVERY = 14, STARFALL_ACTIVE = 30, STARFALL_RECOVERY = 12;
    public static final double STARFALL_RADIUS = 2.5, STARFALL_REACH = 32;
    /** Light Crescent: out along its line at the impact, back along it 16 ticks later. */
    public static final int CRESCENT_WINDUP = 16, CRESCENT_BACK = 16, CRESCENT_ACTIVE = 18, CRESCENT_RECOVERY = 12;
    public static final double CRESCENT_LENGTH = 18, CRESCENT_HALF_WIDTH = 1.5;

    /** A constellation: its stars (offsets from his home's middle, y 0) and its lines as pairs of star indices. */
    public record Constellation(List<Vec3> stars, List<int[]> lines) {
        /** The n-th of a realm (0 first): 6 stars, then 7, then 8, in a closed loop round the middle, and chords up to 6 + n lines. */
        public static Constellation draw(long seed, int n) {
            java.util.Random r = new java.util.Random(seed);
            int count = 6 + Math.min(2, n);
            List<Vec3> stars = new ArrayList<>();
            for (int tries = 0; stars.size() < count && tries < 5000; tries++) {
                double a = r.nextDouble() * Math.PI * 2, d = CONSTELLATION_INNER + r.nextDouble() * (CONSTELLATION_REACH - CONSTELLATION_INNER);
                Vec3 s = new Vec3(Math.sin(a) * d, 0, Math.cos(a) * d);
                boolean apart = true;
                for (Vec3 o : stars) apart &= o.distanceTo(s) >= STAR_SPACING;
                if (apart) stars.add(s);
            }
            stars.sort(java.util.Comparator.comparingDouble(s -> Math.atan2(s.x, s.z)));
            List<int[]> lines = new ArrayList<>();
            for (int k = 0; k < stars.size(); k++) lines.add(new int[]{k, (k + 1) % stars.size()});
            int want = Math.min(6 + n, stars.size() * (stars.size() - 1) / 2);
            for (int tries = 0; lines.size() < want && tries < 5000; tries++) {
                int a = r.nextInt(stars.size()), b = r.nextInt(stars.size());
                if (Math.abs(a - b) <= 1 || Math.abs(a - b) == stars.size() - 1) continue; // a loop line already
                boolean known = false;
                for (int[] l : lines) known |= (l[0] == Math.min(a, b) && l[1] == Math.max(a, b));
                if (!known) lines.add(new int[]{Math.min(a, b), Math.max(a, b)});
            }
            return new Constellation(List.copyOf(stars), List.copyOf(lines));
        }

        /** Its warning zones round {@code middle}: each line, and each star's own small circle. */
        public List<Telegraph> zones(Vec3 middle) {
            List<Telegraph> out = new ArrayList<>();
            for (int[] l : lines) out.add(Telegraph.line(middle.add(stars.get(l[0])), middle.add(stars.get(l[1])), CONSTELLATION_HALF_WIDTH));
            for (Vec3 s : stars) out.add(Telegraph.circle(middle.add(s), STAR_RADIUS));
            return out;
        }
    }

    /** The n-th constellation's warning: 60, 5 less each, never under 40. */
    public static int constellationWarning(int n) {
        return Math.max(CONSTELLATION_MIN_WARNING, CONSTELLATION_WARNING - 5 * n);
    }

    private final List<Vec3> starfallSpots = new ArrayList<>();
    private int starfallWaves;

    private void setUpStars() {
        hint("stars_constellation"); // constellations come anywhere (no blocks), so the hint does not wait for a throne
        BlockPos c = throne();
        if (c == null) return;
        ArenaEdits.Group g = arena().group(TAG_STARS, ArenaEditData.FOREVER);
        for (BlockPos pos : floorTop(c, 0, STARS_RADIUS)) {
            g.set(pos, Blocks.BLACK_STAINED_GLASS.defaultBlockState());
            int dx = pos.getX() - c.getX(), dz = pos.getZ() - c.getZ();
            // The lantern goes into the brick layer under the floor's top (Task 5: the two layers under the top are bricks).
            if (Math.floorMod(dx * 7 + dz * 13, 11) == 0 && level().getBlockState(pos.below()).is(ZenithBlocks.ZENITH_BRICKS.get())) {
                g.set(pos.below(), Blocks.SEA_LANTERN.defaultBlockState());
            }
        }
    }

    private void starsTick() {
        long t = realmTicks() - CONSTELLATION_FIRST;
        if (t < 0 || t % CONSTELLATION_EVERY != 0) return;
        int n = (int) (t / CONSTELLATION_EVERY);
        constellation(Constellation.draw(getRandom().nextLong(), n), constellationWarning(n));
    }

    /**
     * A constellation round his home's middle: its lines and stars warned for {@code warning} ticks, then 22 once to each
     * player under any of them (decision E5). Public for tests.
     */
    public void constellation(Constellation k, int warning) {
        Vec3 middle = Vec3.atBottomCenterOf(home());
        List<Telegraph> zones = k.zones(middle);
        for (Telegraph z : zones) arenaZone(z, Realm.STARS.colour(), warning);
        int epoch = realmEpoch;
        laterUnlessDead(warning, () -> {
            if (epoch != realmEpoch) return;
            Set<java.util.UUID> pattern = new HashSet<>();
            for (Telegraph z : zones) for (LivingEntity e : enemiesIn(z)) if (pattern.add(e.getUUID())) strike(e, AscendantDamage.CONSTELLATION);
            for (Vec3 s : k.stars()) particles(ParticleTypes.FIREWORK, middle.add(s).add(0, 0.5, 0), 8, 0.3);
            playSound(SoundEvents.FIREWORK_ROCKET_TWINKLE, 2f, 1f);
        });
    }

    private void registerStars() {
        // Stars fall into warning circles, one following each player, three waves.
        attacks.add(BossAttack.of("starfall").phases(2, 2).range(0, STARFALL_REACH).cooldown(140).weight(10).persists()
                .windup(STARFALL_WINDUP).active(STARFALL_ACTIVE).recovery(STARFALL_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    starfallWaves = 0;
                    markStarfall(true);
                })
                .onImpact((b, t, i) -> starfallWave())
                .onTick((b, t, i) -> {
                    int k = i - STARFALL_WINDUP;
                    if (k > 0 && k % STARFALL_EVERY == 0 && k / STARFALL_EVERY < 3) starfallWave();
                }));

        // A crescent of starlight flies out along its line and comes back along it.
        attacks.add(BossAttack.of("star_crescent").phases(2, 2).range(0, CRESCENT_LENGTH).cooldown(110).weight(10)
                .windup(CRESCENT_WINDUP).active(CRESCENT_ACTIVE).recovery(CRESCENT_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    aim = flat(position(), t.position());
                    aimFrom = position();
                    telegraph(crescentLine(), Realm.STARS.colour());
                })
                .onImpact((b, t, i) -> {
                    hitAll(crescentLine(), AscendantDamage.CRESCENT);
                    telegraphChannel(crescentLine(), CRESCENT_BACK);
                })
                .onTick((b, t, i) -> {
                    int k = i - CRESCENT_WINDUP;
                    if (k < 0) {
                        holdFacing(aimFrom.add(aim));
                        return;
                    }
                    double along = k <= CRESCENT_BACK / 2 ? k / (CRESCENT_BACK / 2.0) : (CRESCENT_BACK - k) / (CRESCENT_BACK / 2.0);
                    dust(aimFrom.add(aim.scale(CRESCENT_LENGTH * Math.max(0, along))).add(0, 1.2, 0), Realm.STARS.colour(), 4, 0.4);
                    if (k == CRESCENT_BACK) hitAll(crescentLine(), AscendantDamage.CRESCENT);
                }));
    }

    private Telegraph crescentLine() {
        return Telegraph.line(floor(aimFrom), floor(aimFrom.add(aim.scale(CRESCENT_LENGTH))), CRESCENT_HALF_WIDTH);
    }

    /** The next wave's circles on every player near: shown until the impact in the windup, then as a channel 14 ticks ahead. */
    private void markStarfall(boolean windup) {
        starfallSpots.clear();
        for (Player p : playersNear(STARFALL_REACH)) {
            if (!isEnemy(p)) continue;
            Vec3 spot = floor(p.position());
            starfallSpots.add(spot);
            if (windup) telegraph(Telegraph.circle(spot, STARFALL_RADIUS), Realm.STARS.colour());
            else telegraphChannel(Telegraph.circle(spot, STARFALL_RADIUS), STARFALL_EVERY);
        }
    }

    /** One wave: each marked circle strikes, each player once a wave; then the next wave is marked where the players stand now. */
    private void starfallWave() {
        Set<java.util.UUID> pattern = new HashSet<>();
        for (Vec3 spot : starfallSpots) {
            for (LivingEntity e : enemiesIn(Telegraph.circle(spot, STARFALL_RADIUS))) hit(e, AscendantDamage.STARFALL, pattern);
            particles(ParticleTypes.END_ROD, spot.add(0, 3, 0), 10, 0.4);
        }
        playSound(SoundEvents.FIREWORK_ROCKET_BLAST, 2f, 0.8f);
        if (++starfallWaves < 3) markStarfall(false);
    }
```

The dark sky (coordinator's answer 11). Add to `FirstAscendant.java`, next to `ASCENDED`:

```java
    /** The Stars realm's stage index (stage 3): the client darkens the Zenith's sky while he is in it (coordinator's answer 11). */
    public static final int STARS = 2;
```

Create `src/main/java/com/celestialascent/ascendant/StarsSky.java`:

```java
package com.celestialascent.ascendant;

import net.minecraft.world.entity.Entity;

/**
 * The Stars realm takes the stars from the Zenith's sky (spec §2.2, coordinator's answer 11): the client fades the star
 * field to DIM and back. Common code with no client imports, so the tests check the rule the client steps.
 */
public final class StarsSky {
    /** The star field's brightness while he is in the Stars realm. */
    public static final float DIM = 0.15f;
    /** Ticks from full to DIM, and back. */
    public static final int FADE_TICKS = 40;
    private static final float STEP = (1f - DIM) / FADE_TICKS;

    private StarsSky() {}

    /** One tick of the fade: toward DIM when dark, toward 1 when not; never past either end. */
    public static float approach(float current, boolean dark) {
        return dark ? Math.max(DIM, current - STEP) : Math.min(1f, current + STEP);
    }

    /** Whether this entity takes the stars now: the First Ascendant, alive, in the Stars realm (his synced phase). */
    public static boolean takesTheStars(Entity e) {
        return e instanceof FirstAscendant a && a.isAlive() && a.phase() == FirstAscendant.STARS;
    }
}
```

Create `src/main/java/com/celestialascent/client/ZenithSky.java` (the client tick pattern of `client/fx/FxClockTicker.java`: an `@EventBusSubscriber` for the client registers itself):

```java
package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.StarsSky;
import com.celestialascent.core.Travel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * The Zenith's star field brightness (coordinator's answer 11): it fades to {@link StarsSky#DIM} while a First Ascendant
 * in the Stars realm is within 96 blocks of the local player (read from his synced phase: no payload), and back after.
 * Outside the Zenith it is 1 at once, so the Trial's and the Fallen Stars' sky never change. {@code FallenStarsEffects}
 * scales its stars, nebulae and fog by it.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class ZenithSky {
    private static final double REACH = 96;
    private static float factor = 1f;

    private ZenithSky() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || !Travel.ZENITH.equals(level.dimension())) {
            factor = 1f;
            return;
        }
        if (mc.isPaused()) return;
        boolean dark = false;
        for (Entity en : level.entitiesForRendering()) {
            if (StarsSky.takesTheStars(en) && en.distanceToSqr(mc.player) < REACH * REACH) {
                dark = true;
                break;
            }
        }
        factor = StarsSky.approach(factor, dark);
    }

    /** The star field's brightness now, from DIM to 1. */
    public static float factor() {
        return factor;
    }
}
```

In `src/main/java/com/celestialascent/client/SkyRenderer.java` (CRLF: edit with Python bytes), inside `FallenStarsEffects` only (`AbyssEffects` keeps its `fog.scale(0.2)`):

- `getBrightnessDependentFogColor`: `return fog.scale(0.6);` becomes `return fog.scale(0.6 * Math.max(0.5, ZenithSky.factor())); // half the fog in the Stars realm (coordinator's answer 11)`.
- In `renderSky`, add `float dim = ZenithSky.factor(); // 1 everywhere but the Zenith in the Stars realm` before the `// Nebulae: large faint overlapping glows.` line.
- The nebula glow's alpha `0.16f` (in `glow(b, m, dir(n[0] + k * 5f, ...), 26f + k * 6f, n[2], 0.16f)`) becomes `0.16f * dim`.
- The star's alpha `Math.min(1f, 0.55f + size[i]) * tw` becomes `Math.min(1f, 0.55f + size[i]) * tw * dim`.

- [ ] **Step 4: The constellation's hint**

`LangGen.firstAscendant()`: `add("message.celestialascent.hint.stars_constellation", "He draws constellations: stand in the gaps between the lines");`
`LangGenDe.firstAscendant()`: `de("message.celestialascent.hint.stars_constellation", "Er zeichnet Sternbilder: stellt euch in die Lücken zwischen den Linien");`

- [ ] **Step 5: Placeholder clips** — add `'starfall': 2.9,` and `'star_crescent': 2.3,` to `ATTACKS`; run the script (only the animation file changes).

- [ ] **Step 6: Run the batch** — `./gradlew runGameTestServer -PtestOnly='^b3a_stars:'`. Expected: `All 5 required tests passed :)`.

- [ ] **Step 7: Timings** — `./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'`, then the same without `-PwriteTimings`: passes.

- [ ] **Step 8: Mutation check**

1. In `constellationWarning` return `CONSTELLATION_WARNING - 5 * n` (no floor). Run the batch. Expected: FAIL in `constellationsGrowAndShortenTheirWarning` ("warning of constellation 5"). Restore; rerun: 5 pass.
2. In `StarsSky.approach`, `Math.max(DIM, current - STEP)` becomes `current - STEP`. Run `-PtestOnly='starglassmadeandrestored'`. Expected: FAIL "and stays at DIM". Restore; rerun the batch: 5 pass.

- [ ] **Step 9: The full suite** — `./gradlew runGameTestServer`. Expected: `All 1740 required tests passed :)`.

- [ ] **Step 10: runData and the tree** — run `./gradlew runData`, then `git status --short`. Expected: the files of this task's `git add` (Step 12) and nothing else; of the generated files only the two lang files are modified. `SkyRenderer.java` stays CRLF only (`python -c "import pathlib;b=pathlib.Path('src/main/java/com/celestialascent/client/SkyRenderer.java').read_bytes();print('lf only', b.count(b'\n')-b.count(b'\r\n'))"` prints `lf only 0`).

- [ ] **Step 11: Encodings check** (header).

- [ ] **Step 12: Commit**

Message file `...\scratchpad\b3a\t13\msg.txt` (UTF-8, LF):

```
B3a Task 13: the Stars realm

Star glass on the Zenith floor, the constellation every 300 ticks (6 to
8 stars, one line more and 5 ticks less warning each time, never under
40, players safe in the gaps), Starfall and Light Crescent.
The Stars realm darkens the Zenith's sky on the client, from his synced
phase (no payload; coordinator's answer 11).

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant/FirstAscendant.java src/main/java/com/celestialascent/ascendant/StarsSky.java src/main/java/com/celestialascent/client/ZenithSky.java src/main/java/com/celestialascent/client/SkyRenderer.java src/main/java/com/celestialascent/test/StarsRealmTests.java src/main/java/com/celestialascent/test/TrialTestKit.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java tools/art/bosses/first_ascendant_placeholder.py tools/art/timings/first_ascendant.json src/main/resources/assets/celestialascent/animations/entity/first_ascendant.animation.json src/generated/resources && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t13/msg.txt`

---

### Task 14: The Void realm, the shadow trail and skipped realms

**Spec:** §2.2 phase 4, §2.1 (realm changes). **Decisions:** E3, E4b (the skip test), E5 (shadow), E7 (holes), E8.

The outer ring (22 to 30) cracks; every 120 ticks from 40 ticks in, four 3 × 3 holes in the ring 23 to 27 are warned 40 ticks, then opened through the floor's three layers as arena edits that expire by themselves after 120 ticks (tier IV 180); their edges burn 6 a pulse on the one clock. A player who drops through is the fall rescue's (Task 9). Each hit pattern's zone in this realm strikes again 40 ticks later in the same place and facing (the shadow, with that hit's damage); phase 4's lowered numbers (Task 10) keep attack plus shadow within R2. If he drops through a hole himself, he is put back on his home.

**Files:**
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (the Void realm, `leaveShadow`, `void_grasp`, `void_rift`, the base kit's shadows, the fall guard)
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (`K_REALM_VOID`)
- Modify: `src/main/java/com/celestialascent/test/AscendantDamageTests.java` (`everyAttackOfHisHasARow`: every row is an attack of his, now that all 12 exist)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java`, `LangGenDe.java` (two hints)
- Modify: `tools/art/bosses/first_ascendant_placeholder.py`; regenerated animation file; `tools/art/timings/first_ascendant.json`
- Test: `src/main/java/com/celestialascent/test/VoidRealmTests.java` (new, 6 tests)

- [ ] **Step 1: The failing tests**

In `TrialTestKit.java` add: `static final int K_REALM_VOID = 94;`

In `AscendantDamageTests.everyAttackOfHisHasARow` add before `k.discard();`:

```java
        for (AscendantDamage.Attack row : AscendantDamage.ATTACKS) h.assertTrue(k.attack(row.id()) != null, row.id() + " is a row but no attack of his");
```

and change its javadoc to "Every attack he has has its row, and every row is an attack of his."

Create `src/main/java/com/celestialascent/test/VoidRealmTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** B3a Task 14: the Void realm, the shadow trail, skipped realms (spec §2.2 phase 4; decisions E4b, E5, E7, E8). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class VoidRealmTests {
    static final String VOID = "b3a_void";
    private static final int START = AscendantKitTests.START;

    /**
     * On a placed throne the outer ring cracks; a hole is warned 40 ticks, then open through all three floor layers, and
     * closes by itself 120 ticks later, the cracked top back in place.
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 300)
    public static void holesOpenAndClose(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_VOID);
        BlockPos hole = c.offset(0, 0, 25);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 3);
        BlockState[] layers = new BlockState[3];
        h.runAfterDelay(5, () -> {
            h.assertTrue(level.getBlockState(c.offset(0, -1, 25)).is(Blocks.CRACKED_DEEPSLATE_TILES), "the outer ring cracked, not " + level.getBlockState(c.offset(0, -1, 25)));
            h.assertFalse(level.getBlockState(c.offset(0, -1, 10)).is(Blocks.CRACKED_DEEPSLATE_TILES), "inside 22 it stays whole");
            for (int y = 1; y <= 3; y++) layers[y - 1] = level.getBlockState(hole.below(y));
            CoreTests.eq(h, 120, k.holeOpenTicks(), "open 6 s at tier I");
            k.openHoles(List.of(hole));
        });
        h.runAfterDelay(5 + FirstAscendant.HOLE_WARNING - 2, () -> h.assertFalse(level.getBlockState(hole.below()).isAir(), "still warned, not open"));
        h.runAfterDelay(5 + FirstAscendant.HOLE_WARNING + 3, () -> {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int y = 1; y <= 3; y++) h.assertTrue(level.getBlockState(hole.offset(dx, -y, dz)).isAir(), "open at " + dx + "," + (-y) + "," + dz);
                }
            }
        });
        h.runAfterDelay(5 + FirstAscendant.HOLE_WARNING + 120 + 5, () -> {
            for (int y = 1; y <= 3; y++) CoreTests.eq(h, layers[y - 1], level.getBlockState(hole.below(y)), "closed again, layer " + y);
            h.succeed();
        });
    }

    /** The shadow (decision E5): Verdict's ring wave strikes again 40 ticks later, where it was; a still player in it takes 22 twice. */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 200)
    public static void shadowRepeatsTheVerdictsRing(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 3);
        ServerPlayer a = AscendantKitTests.victim(h, new Vec3(8.5, 2, 7.5));
        ServerPlayer b = AscendantKitTests.victim(h, new Vec3(8.5, 2, 2.5));
        AscendantKitTests.target(h, k, a);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        h.runAfterDelay(START, () -> k.forceAttack("verdict", a));
        h.runAfterDelay(START + FirstAscendant.VERDICT_WINDUP + 5, () -> AscendantKitTests.near(h, AscendantDamage.VERDICT_RING, onB[0], "the ring wave"));
        h.runAfterDelay(START + FirstAscendant.VERDICT_WINDUP + FirstAscendant.SHADOW_DELAY + 5, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.VERDICT_RING, onB[0], "and its shadow");
            AscendantKitTests.near(h, AscendantDamage.VERDICT_SLAM, onA[0], "the slam's player is not in the ring's shadow");
            h.succeed();
        });
    }

    /** Crown Strike in the Void realm: 11, 11, 16 and the last strike's shadow 16: 54, within R2. */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 200)
    public static void crownAndItsShadowStayWithinR2(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 3);
        ServerPlayer p = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        AscendantKitTests.target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> k.forceAttack("crown_combo", p));
        h.runAfterDelay(START + 100, () -> {
            float want = AscendantDamage.CROWN_1_P4 + AscendantDamage.CROWN_2_P4 + 2 * AscendantDamage.CROWN_3_P4;
            AscendantKitTests.near(h, want, dealt[0], "three lowered strikes and the shadow");
            h.assertTrue(dealt[0] <= 2.5f * AscendantDamage.TYPICAL, "within R2");
            h.succeed();
        });
    }

    /** Void Grasp: 2 s of pull, then the ring slash (26) and its shadow (26) on a player inside 7 who stays. */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 250)
    public static void voidGraspPullsThenSlashes(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 3);
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 7.5));
        AscendantKitTests.target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> k.forceAttack("void_grasp", p));
        h.runAfterDelay(START + FirstAscendant.GRASP_WINDUP + FirstAscendant.GRASP_PULL - 3, () -> AscendantKitTests.near(h, 0, dealt[0], "the pull deals nothing"));
        h.runAfterDelay(START + FirstAscendant.GRASP_WINDUP + FirstAscendant.GRASP_PULL + FirstAscendant.SHADOW_DELAY + 6, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.GRASP, dealt[0], "the slash and its shadow");
            h.succeed();
        });
    }

    /** Rift of the Void: 20 to a player on its line, and its shadow 20; the realm's moves only in its phase. */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 200)
    public static void voidRiftCutsItsLine(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 3);
        for (String id : FirstAscendant.VOID_MOVES) {
            for (int p = 0; p <= 4; p++) CoreTests.eq(h, p == 3, k.attack(id).allowedIn(p), id + " in phase " + p);
        }
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 4.5));
        AscendantKitTests.target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> k.forceAttack("void_rift", p));
        h.runAfterDelay(START + FirstAscendant.RIFT_WINDUP + FirstAscendant.SHADOW_DELAY + 6, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.RIFT, dealt[0], "the rift and its shadow");
            h.succeed();
        });
    }

    /** Decision E4b: one blow from the Elements realm into stage 3 tears down the Elements realm and sets up the Stars; the Ender realm never stands. */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 200)
    public static void aJumpFromElementsToStarsSkipsEnder(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0);
        h.runAfterDelay(5, () -> {
            CoreTests.eq(h, List.of(0), k.realmLog(), "the Elements realm stands");
            k.setHealth(k.getMaxHealth() * 0.60f);
        });
        h.runAfterDelay(8, () -> {
            CoreTests.eq(h, 2, k.phase(), "two thresholds at once: stage 3");
            CoreTests.eq(h, -1, k.realmUp(), "the Elements realm is gone");
        });
        h.runAfterDelay(8 + 80, () -> {
            CoreTests.eq(h, List.of(0, 2), k.realmLog(), "then the Stars realm; the Ender realm never stood");
            CoreTests.eq(h, 2, k.realmUp(), "the Stars realm stands");
            h.succeed();
        });
    }
}
```

- [ ] **Step 2: Run them and watch them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_void:'`
Expected: compile errors: `holeOpenTicks`, `openHoles`, `HOLE_WARNING`, `SHADOW_DELAY`, `GRASP_WINDUP`, `GRASP_PULL`, `RIFT_WINDUP`, `VOID_MOVES` do not exist.

- [ ] **Step 3: The Void realm and the shadow**

In `FirstAscendant.java` add the import `com.celestialascent.boss.SafePush`. In `registerAttacks()` add `registerVoid();` after `registerStars();`; in `setUpRealm`'s switch `case 3 -> setUpVoid();`; in `realmTick`'s switch `case 3 -> voidTick();`. In `passiveTick` add as its last line:

```java
        if (p == 3 && getY() < home().getY() - 2) teleportTo(home().getX() + 0.5, home().getY(), home().getZ() + 0.5); // dropped through a hole
```

The base kit's shadows (Task 10's code):
- In `crownStrike` replace `hitAll(crownCone(position()), crownDamage(n));` by

```java
        Telegraph cone = crownCone(position());
        hitAll(cone, crownDamage(n));
        if (n == 2) leaveShadow(cone, crownDamage(2));
```

- In `ascendant_lunge`'s `onImpact` add after `hitAll(lungeLine(), AscendantDamage.LUNGE);`: `leaveShadow(lungeLine(), AscendantDamage.LUNGE);`
- In `verdict`'s `onImpact` add after `verdictHits(aimTo, true);`: `leaveShadow(Telegraph.ring(floor(aimTo), SLAM_RADIUS, RING_RADIUS), AscendantDamage.VERDICT_RING); // the ring wave only (decision E5)`

Add:

```java
    // ---- the Void realm (Task 14) -----------------------------------------------------------

    public static final List<String> VOID_MOVES = List.of("void_grasp", "void_rift");
    /** The outer ring that cracks. */
    public static final double CRACKS_INNER = 22, CRACKS_OUTER = 30;
    /** Decision E7: a pattern every 120 ticks, the first 40 ticks in; four holes, warned 40, open 120 (tier IV 180). */
    public static final int HOLES_FIRST = 40, HOLES_EVERY = 120, HOLE_WARNING = 40, HOLE_OPEN = 120, HOLES_PER_PATTERN = 4;
    /** A hole 3 x 3; its burning edge 5 x 5; their centres in the ring 23 to 27. */
    public static final double HOLE_HALF = 1.5, HOLE_EDGE_HALF = 2.5, HOLE_RING_INNER = 23, HOLE_RING_OUTER = 27;
    /** Shadow Trail: 40 ticks after its hit, in a dark violet. */
    public static final int SHADOW_DELAY = 40, SHADOW_COLOUR = 0x2B1C44;
    /** Void Grasp: 2 s of pull from the impact, then the ring slash. */
    public static final int GRASP_WINDUP = 12, GRASP_PULL = 40, GRASP_ACTIVE = 42, GRASP_RECOVERY = 14;
    public static final double GRASP_RADIUS = 7, GRASP_REACH = 16, GRASP_LAND_PULL = 0.09;
    /** Rift of the Void: its line, and the holes it opens along it on a throne. */
    public static final int RIFT_WINDUP = 20, RIFT_ACTIVE = 4, RIFT_RECOVERY = 16;
    public static final double RIFT_LENGTH = 16, RIFT_HALF_WIDTH = 1.0;

    /** The open holes' life: 6 s, x1.5 from tier IV on (decision E7). */
    public int holeOpenTicks() {
        return hazardTicks(HOLE_OPEN);
    }

    private void setUpVoid() {
        BlockPos c = throne();
        if (c == null) return;
        ArenaEdits.Group g = arena().group(TAG_CRACKS, ArenaEditData.FOREVER);
        for (BlockPos pos : floorTop(c, CRACKS_INNER, CRACKS_OUTER)) g.set(pos, Blocks.CRACKED_DEEPSLATE_TILES.defaultBlockState());
        hint("void_holes");
    }

    private void voidTick() {
        BlockPos c = throne();
        if (c == null) return;
        long t = realmTicks() - HOLES_FIRST;
        if (t < 0 || t % HOLES_EVERY != 0) return;
        List<BlockPos> centres = new ArrayList<>();
        double base = getRandom().nextDouble() * 90;
        for (int k = 0; k < HOLES_PER_PATTERN; k++) {
            double a = Math.toRadians(base + 90 * k + getRandom().nextDouble() * 40 - 20);
            double r = HOLE_RING_INNER + getRandom().nextDouble() * (HOLE_RING_OUTER - HOLE_RING_INNER);
            centres.add(c.offset((int) Math.round(Math.sin(a) * r), 0, (int) Math.round(Math.cos(a) * r)));
        }
        openHoles(centres);
    }

    /**
     * A block a hole may take: the Zenith floor's stone and seam stone, the cracked ring over them, and the bricks of its
     * two lower layers (the holes and the rift reach only the floor's three layers under C.y; the dais at C.y is never
     * in their columns).
     */
    static boolean holeable(BlockState s) {
        return zenithFloor(s) || s.is(Blocks.CRACKED_DEEPSLATE_TILES) || s.is(ZenithBlocks.ZENITH_BRICKS.get());
    }

    /**
     * Holes at {@code centres} (floor level, the air block above the floor's top): each warned 40 ticks, then its 3 x 3
     * columns open through the floor's three layers as arena edits that expire by themselves (open 120 ticks, tier IV 180),
     * its 5 x 5 edge burning 6 a pulse on the one clock while open. Only on a throne's floor. Public for tests.
     */
    public void openHoles(List<BlockPos> centres) {
        if (throne() == null) return;
        int epoch = realmEpoch;
        for (BlockPos centre : centres) {
            Vec3 middle = Vec3.atBottomCenterOf(centre);
            arenaZone(Telegraph.square(middle, new Vec3(0, 0, 1), HOLE_HALF), com.celestialascent.zenith.Realm.VOID.colour(), HOLE_WARNING);
            laterUnlessDead(HOLE_WARNING, () -> {
                if (epoch != realmEpoch) return;
                long until = level().getGameTime() + holeOpenTicks();
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        for (int y = 1; y <= 3; y++) {
                            BlockPos pos = centre.offset(dx, -y, dz);
                            if (holeable(level().getBlockState(pos))) arena().set(pos, Blocks.AIR.defaultBlockState(), TAG_HOLES, until);
                        }
                    }
                }
                realmHazards.add(Hazard.start(this, Telegraph.square(middle, new Vec3(0, 0, 1), HOLE_EDGE_HALF), holeOpenTicks(), AscendantDamage.DOT_GATE, v -> {
                    if (epoch == realmEpoch) dot.strike(this, v, AscendantDamage.HOLE_EDGE);
                }));
                particles(ParticleTypes.REVERSE_PORTAL, middle, 30, 1.2);
            });
        }
    }

    /**
     * Shadow Trail (spec §2.2 phase 4): in the Void realm a hit pattern's zone strikes again 40 ticks later in the same place
     * and facing, with that hit's damage, each player once; shown dark in the meantime. Counts as part of the attack.
     */
    void leaveShadow(Telegraph zone, float damage) {
        if (phase() != 3) return;
        arenaZone(zone, SHADOW_COLOUR, SHADOW_DELAY);
        laterUnlessDead(SHADOW_DELAY, () -> {
            Set<java.util.UUID> pattern = new HashSet<>();
            for (LivingEntity e : enemiesIn(zone)) if (pattern.add(e.getUUID())) strike(e, damage);
            particles(ParticleTypes.SQUID_INK, zone.origin().add(0, 0.6, 0), 20, 1.0);
        });
    }

    private void registerVoid() {
        // He pulls every player towards him for 2 seconds, then slashes round him.
        attacks.add(BossAttack.of("void_grasp").phases(3, 3).range(0, GRASP_REACH).cooldown(160).weight(10)
                .windup(GRASP_WINDUP).active(GRASP_ACTIVE).recovery(GRASP_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    aimFrom = position();
                    telegraph(Telegraph.ring(floor(aimFrom), GRASP_REACH - 0.4, GRASP_REACH), com.celestialascent.zenith.Realm.VOID.colour());
                    hint("void_grasp");
                })
                .onImpact((b, t, i) -> telegraphChannel(graspCircle(), GRASP_PULL + 1))
                .onTick((b, t, i) -> {
                    int k = i - GRASP_WINDUP;
                    if (k < 0) return;
                    if (k < GRASP_PULL) pull();
                    if (k == GRASP_PULL) {
                        hitAll(graspCircle(), AscendantDamage.GRASP);
                        leaveShadow(graspCircle(), AscendantDamage.GRASP);
                        for (int a = 0; a < 360; a += 15) {
                            dust(aimFrom.add(new Vec3(0, 0, 1).yRot((float) Math.toRadians(a)).scale(GRASP_RADIUS)).add(0, 1, 0), com.celestialascent.zenith.Realm.VOID.colour(), 2, 0.1);
                        }
                        playSound(SoundEvents.WARDEN_ATTACK_IMPACT, 2f, 0.6f);
                    }
                }));

        // A line of void holes runs across the floor from him outward, shown by a warning line.
        attacks.add(BossAttack.of("void_rift").phases(3, 3).range(0, RIFT_LENGTH).cooldown(120).weight(10)
                .windup(RIFT_WINDUP).active(RIFT_ACTIVE).recovery(RIFT_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    aim = flat(position(), t.position());
                    aimFrom = position();
                    telegraph(riftLine(), com.celestialascent.zenith.Realm.VOID.colour());
                })
                .onTick((b, t, i) -> {
                    if (i < RIFT_WINDUP) holdFacing(aimFrom.add(aim));
                })
                .onImpact((b, t, i) -> {
                    hitAll(riftLine(), AscendantDamage.RIFT);
                    leaveShadow(riftLine(), AscendantDamage.RIFT);
                    riftHoles();
                    playSound(SoundEvents.END_PORTAL_SPAWN, 1.5f, 1.4f);
                }));
    }

    private Telegraph graspCircle() {
        return Telegraph.circle(floor(aimFrom), GRASP_RADIUS);
    }

    private Telegraph riftLine() {
        return Telegraph.line(floor(aimFrom), floor(aimFrom.add(aim.scale(RIFT_LENGTH))), RIFT_HALF_WIDTH);
    }

    /** One tick of the grasp's pull on every player within 16: a sprinter gets away, a walker is drawn in (SafePush.sprintablePull). */
    private void pull() {
        for (LivingEntity e : enemiesIn(aimFrom, GRASP_REACH)) {
            Vec3 dir = flat(e.position(), aimFrom);
            double s = SafePush.sprintablePull(e, GRASP_LAND_PULL);
            Vec3 v = SafePush.of(e, new Vec3(dir.x * s, 0, dir.z * s));
            e.setDeltaMovement(e.getDeltaMovement().add(v.x, 0, v.z));
            e.hurtMarked = true;
        }
    }

    /** The rift's holes on a throne: the columns along its line through the floor, open as long as a pattern's holes. */
    private void riftHoles() {
        BlockPos c = throne();
        if (c == null) return;
        long until = level().getGameTime() + holeOpenTicks();
        for (int s = 2; s <= (int) RIFT_LENGTH; s++) {
            Vec3 at = aimFrom.add(aim.scale(s));
            BlockPos column = BlockPos.containing(at.x, c.getY(), at.z);
            for (int y = 1; y <= 3; y++) {
                BlockPos pos = column.below(y);
                if (holeable(level().getBlockState(pos))) arena().set(pos, Blocks.AIR.defaultBlockState(), TAG_HOLES, until);
            }
            particles(ParticleTypes.REVERSE_PORTAL, Vec3.atBottomCenterOf(column), 4, 0.3);
        }
    }
```

If `ArenaEdits.set` refuses air (`placeable`), read `ArenaEdits.placeable` and use the state it accepts for a removed block (the Colossus's `breakCover` path shows how the framework clears blocks); say so. Holes start 2 blocks out, so the rift never opens under his own feet.

- [ ] **Step 4: Hints**

`LangGen.firstAscendant()`:

```java
        add("message.celestialascent.hint.void_holes", "The outer ring cracks: void holes open where the floor is marked");
        add("message.celestialascent.hint.void_grasp", "He pulls you in: sprint against the pull");
```

`LangGenDe.firstAscendant()`:

```java
        de("message.celestialascent.hint.void_holes", "Der äußere Ring bricht: Löcher der Leere öffnen sich, wo der Boden markiert ist");
        de("message.celestialascent.hint.void_grasp", "Er zieht euch heran: sprintet gegen den Zug an");
```

- [ ] **Step 5: Placeholder clips** — add `'void_grasp': 3.4,` and `'void_rift': 2.0,` to `ATTACKS`; run the script (only the animation file changes).

- [ ] **Step 6: Run the batches**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_(void|kit|elements|ender|stars):'`
Expected: `All 30 required tests passed :)` (8 + 6 + 5 + 5 + 6).

- [ ] **Step 7: Timings** — `./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'`, then the same without `-PwriteTimings`: passes.

- [ ] **Step 8: Mutation checks**

1. In `leaveShadow` change `if (phase() != 3) return;` to `if (true) return;`. Run `^b3a_void:`. Expected: FAIL in `shadowRepeatsTheVerdictsRing` ("and its shadow"). Restore.
2. In `crownDamage` make `lowered` always false. Run `^b3a_void:`. Expected: FAIL in `crownAndItsShadowStayWithinR2` (64 over R2). Restore; rerun: 6 pass.

- [ ] **Step 9: The full suite** — `./gradlew runGameTestServer`. Expected: `All 1746 required tests passed :)`.

- [ ] **Step 10: runData and the tree** — run `./gradlew runData`, then `git status --short`. Expected: the files of this task's `git add` (Step 12) and nothing else; of the generated files only the two lang files are modified.

- [ ] **Step 11: Encodings check** (header).

- [ ] **Step 12: Commit**

Message file `...\scratchpad\b3a\t14\msg.txt` (UTF-8, LF):

```
B3a Task 14: the Void realm, the shadow trail, skipped realms

The outer ring cracks, hole patterns every 120 ticks (warned 40, open
120 as expiring arena edits, burning edges on the one clock), the
shadow repeating each hit pattern 40 ticks later within R2, Void Grasp
and Rift of the Void, and a jump over a realm proven to skip it.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant/FirstAscendant.java src/main/java/com/celestialascent/test/VoidRealmTests.java src/main/java/com/celestialascent/test/AscendantDamageTests.java src/main/java/com/celestialascent/test/TrialTestKit.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java tools/art/bosses/first_ascendant_placeholder.py tools/art/timings/first_ascendant.json src/main/resources/assets/celestialascent/animations/entity/first_ascendant.animation.json src/generated/resources && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t14/msg.txt`

---

## Phase H: echoes and tiers

### Task 15: Echoes

**Spec:** §2.2 (Echoes). **Decisions:** E10, E4f, E4h (minion counts), L (echo flag saved).

The existing minions as echoes, behind a small additive flag: `boss/EchoCapable` (a synced tint, a lifetime, half health), implemented by `BossMinion` (all eight echo minions are `BossMinion`s) and by `VoidWraith`, whose owner is generalised to any `CelestialBoss` (the Sovereign's path unchanged). 2 or 3 arrive with each realm (not while `quiet`), at most 3 alive (tier IV 4), each lives 400 ticks, and all vanish (discarded: no death, no loot, no XP) at the realm's teardown. Clients draw an echo translucent and tinted through one hook (`client/EchoLook`): the GeckoLib minions through the renderer's colour, the vanilla-rendered wraith through a small `VexModel` subclass (vanilla's `LivingEntityRenderer` passes a fixed colour; planner's open question 23).

**Files:**
- Create: `src/main/java/com/celestialascent/boss/EchoCapable.java`, `src/main/java/com/celestialascent/ascendant/Echoes.java`, `src/main/java/com/celestialascent/client/EchoLook.java`
- Modify: `src/main/java/com/celestialascent/boss/BossMinion.java` (echo flag, lifetime, half health, no XP, saved)
- Modify: `src/main/java/com/celestialascent/abyss/VoidWraith.java` (owner any `CelestialBoss`; echo)
- Modify: `src/main/java/com/celestialascent/boss/ascension/OneShotCap.java` (`bossPath`: the wraith's owner)
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (arrival, vanish, `isAlly`)
- Modify: `src/main/java/com/celestialascent/client/MinionRenderer.java`, `src/main/java/com/celestialascent/client/VoidWraithRenderer.java`
- Test: `src/main/java/com/celestialascent/test/EchoTests.java` (new, 5 tests)

- [ ] **Step 1: The failing tests**

Create `src/main/java/com/celestialascent/test/EchoTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.VoidWraith;
import com.celestialascent.ascendant.Echoes;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.EchoCapable;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.OneShotCap;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.titans.Titans;
import com.celestialascent.zenith.Realm;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** B3a Task 15: the knight's echoes (spec §2.2; decision E10). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class EchoTests {
    static final String ECHOES = "b3a_echoes";

    private static FirstAscendant live(GameTestHelper h, int phase) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, phase);
        k.quiet(false); // before his first AI tick: the realm's echoes come
        return k;
    }

    /** With the realm 2 or 3 echoes arrive: Elements minions, flagged, tinted in the realm's colour, at half health, without XP. */
    @GameTest(template = CoreTests.FLOOR, batch = ECHOES, timeoutTicks = 100)
    public static void echoesArriveWithTheRealm(GameTestHelper h) {
        FirstAscendant k = live(h, 0);
        Set<EntityType<?>> elements = Set.of(Titans.FROST_SHARDLING.get(), Titans.BRINE_CRAWLER.get(), Titans.STORM_WISP.get(), Titans.MAGMA_BROOD.get());
        h.runAfterDelay(5, () -> {
            List<LivingEntity> echoes = Echoes.of(k);
            h.assertTrue(echoes.size() >= 2 && echoes.size() <= 3, "2 or 3 echoes: " + echoes.size());
            for (LivingEntity e : echoes) {
                h.assertTrue(elements.contains(e.getType()), "an Elements minion: " + e.getType());
                EchoCapable c = (EchoCapable) e;
                h.assertTrue(c.isEcho(), "flagged");
                CoreTests.eq(h, Realm.ELEMENTS.colour(), c.echoTint(), "tinted in the realm's colour");
                AttributeInstance a = e.getAttribute(Attributes.MAX_HEALTH);
                AttributeModifier half = a.getModifier(EchoCapable.ECHO_HEALTH);
                h.assertTrue(half != null && half.amount() == -0.5 && half.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, "half health: " + half);
                AscendantKitTests.near(h, e.getMaxHealth(), e.getHealth(), "at its full (halved) health");
                h.assertFalse(((BossMinion) e).shouldDropExperience(), "no XP");
            }
            h.succeed();
        });
    }

    /** An echo lives 400 ticks, then goes: discarded, no death, nothing dropped. */
    @GameTest(template = CoreTests.FLOOR, batch = ECHOES, timeoutTicks = 100)
    public static void echoesLiveFourHundredTicks(GameTestHelper h) {
        FirstAscendant k = live(h, 0);
        LivingEntity[] one = {null};
        h.runAfterDelay(5, () -> {
            one[0] = Echoes.of(k).get(0);
            int left = ((EchoCapable) one[0]).echoTicksLeft();
            h.assertTrue(left > 390 && left <= Echoes.LIFETIME, "400 ticks of life: " + left);
            ((EchoCapable) one[0]).setEchoTicksLeft(3);
        });
        h.runAfterDelay(11, () -> {
            h.assertTrue(one[0].isRemoved() && one[0].getRemovalReason() == Entity.RemovalReason.DISCARDED, "gone, discarded");
            h.assertFalse(one[0].isDeadOrDying(), "no death");
            CoreTests.eq(h, 0, h.getLevel().getEntitiesOfClass(ExperienceOrb.class, one[0].getBoundingBox().inflate(4)).size(), "no XP");
            CoreTests.eq(h, 0, h.getLevel().getEntitiesOfClass(ItemEntity.class, one[0].getBoundingBox().inflate(4)).size(), "no loot");
            h.succeed();
        });
    }

    /** At most 3 alive, from tier IV on 4 (decision E10: x1.5 rounded down). */
    @GameTest(template = CoreTests.FLOOR, batch = ECHOES, timeoutTicks = 100)
    public static void echoCapAndTierFour(GameTestHelper h) {
        FirstAscendant k = live(h, 0);
        h.runAfterDelay(5, () -> {
            while (Echoes.spawn(k, 0) != null) {
                h.assertTrue(Echoes.of(k).size() <= 3, "never past 3");
            }
            CoreTests.eq(h, 3, Echoes.of(k).size(), "3 at tier I");
            k.setAscensionTier(AscensionTier.IV);
            h.assertTrue(Echoes.spawn(k, 0) != null, "a fourth at tier IV");
            h.assertTrue(Echoes.spawn(k, 0) == null, "no fifth");
            CoreTests.eq(h, 4, Echoes.of(k).size(), "4 at tier IV");
            h.succeed();
        });
    }

    /** The realm ends: its echoes vanish without a death. */
    @GameTest(template = CoreTests.FLOOR, batch = ECHOES, timeoutTicks = 100)
    public static void echoesVanishAtTheRealmsEnd(GameTestHelper h) {
        FirstAscendant k = live(h, 0);
        List<LivingEntity> before = new ArrayList<>();
        h.runAfterDelay(5, () -> {
            before.addAll(Echoes.of(k));
            h.assertFalse(before.isEmpty(), "echoes came");
            k.setHealth(k.getMaxHealth() * 0.80f); // his next AI tick begins the change to the Ender realm
        });
        h.runAfterDelay(9, () -> {
            for (LivingEntity e : before) {
                h.assertTrue(e.isRemoved() && e.getRemovalReason() == Entity.RemovalReason.DISCARDED && !e.isDeadOrDying(), "vanished: " + e);
            }
            for (LivingEntity e : Echoes.of(k)) { // none in the TRANSITION; if it is already over, only the Ender realm's
                CoreTests.eq(h, Realm.ENDER.colour(), ((EchoCapable) e).echoTint(), "no Elements echo left: " + e.getType());
            }
            h.succeed();
        });
    }

    /**
     * The Void realm's echoes are Void Wraiths serving him: his allies, fighting for him (his row in the per-hit cap), at half
     * of 40; and a minion's echo flag and life survive a save.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ECHOES, timeoutTicks = 100)
    public static void echoFlagIsSavedAndAWraithServesHim(GameTestHelper h) {
        FirstAscendant k = live(h, 3);
        h.runAfterDelay(5, () -> {
            List<LivingEntity> echoes = Echoes.of(k);
            h.assertFalse(echoes.isEmpty(), "Void echoes came");
            for (LivingEntity e : echoes) {
                h.assertTrue(e instanceof VoidWraith, "a Void Wraith: " + e.getType());
                VoidWraith w = (VoidWraith) e;
                h.assertTrue(w.isEcho() && w.fightsForBoss(), "an echo fighting for a boss");
                h.assertTrue(k.isAlly(w), "his ally");
                h.assertTrue(OneShotCap.rowOf(w.damageSources().mobAttack(w)) == BossReference.row("first_ascendant"), "its hits are his in the per-hit cap");
                AscendantKitTests.near(h, 20f, w.getMaxHealth(), "half of 40");
            }
            BossMinion m = (BossMinion) Titans.FROST_SHARDLING.get().create(h.getLevel());
            m.makeEcho(Realm.ELEMENTS.colour(), 123);
            CompoundTag tag = m.saveWithoutId(new CompoundTag());
            BossMinion again = (BossMinion) Titans.FROST_SHARDLING.get().create(h.getLevel());
            again.load(tag);
            CoreTests.eq(h, Realm.ELEMENTS.colour(), again.echoTint(), "the tint saved");
            CoreTests.eq(h, 123, again.echoTicksLeft(), "the life saved");
            h.assertTrue(again.getAttribute(Attributes.MAX_HEALTH).hasModifier(EchoCapable.ECHO_HEALTH), "the half health saved");
            m.discard();
            again.discard();
            h.succeed();
        });
    }
}
```

- [ ] **Step 2: Run them and watch them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_echoes:'`
Expected: compile errors: `EchoCapable`, `Echoes`, `makeEcho`, `echoTint`, `isEcho` do not exist.

- [ ] **Step 3: `EchoCapable`**

Create `src/main/java/com/celestialascent/boss/EchoCapable.java`:

```java
package com.celestialascent.boss;

import com.celestialascent.CelestialAscent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * An entity that can be a boss's echo (B3a decision E10): a spectral copy with a synced tint (clients draw it translucent
 * and tinted, client.EchoLook), a lifetime after which it is discarded (no death, no loot, no XP), and half its max health.
 * Off unless {@link #makeEcho} was called: every other use of the entity is unchanged.
 */
public interface EchoCapable {
    /** The half-health modifier on an echo's max health (saved with its attributes). */
    ResourceLocation ECHO_HEALTH = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "echo_half_health");

    /** Its tint 0xRRGGBB, or -1 when it is no echo. Synced. */
    int echoTint();

    default boolean isEcho() {
        return echoTint() >= 0;
    }

    /** Makes it an echo: tinted, discarded after {@code lifetime} ticks, its max health halved. Call before it joins the level. */
    void makeEcho(int tint, int lifetime);

    /** Ticks left of an echo's life (0 for none). */
    int echoTicksLeft();

    /** Tests: an echo's life shortened. */
    void setEchoTicksLeft(int ticks);

    /** Halves {@code e}'s max health once and fills it up. */
    static void halve(LivingEntity e) {
        AttributeInstance a = e.getAttribute(Attributes.MAX_HEALTH);
        if (a != null && !a.hasModifier(ECHO_HEALTH)) {
            a.addPermanentModifier(new AttributeModifier(ECHO_HEALTH, -0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        e.setHealth(e.getMaxHealth());
    }
}
```

- [ ] **Step 4: `BossMinion` as an echo**

In `src/main/java/com/celestialascent/boss/BossMinion.java`:

1. The class declaration gets `, EchoCapable` after `GeoEntity`.
2. After `GUARDIAN` (:71) add `private static final EntityDataAccessor<Integer> ECHO = SynchedEntityData.defineId(BossMinion.class, EntityDataSerializers.INT);` and after the field `bossId` add `/** Ticks left of an echo's life (B3a). */ private int echoTicks;`
3. In `defineSynchedData` add `b.define(ECHO, -1);`
4. In `tick()` add as its last line (after the client early return, so only the server counts): `if (isEcho() && !isRemoved() && --echoTicks <= 0) discard(); // an echo's life is over: no death, no loot (B3a)`
5. `shouldDropExperience` returns `!diesWithBoss && !isEcho() && super.shouldDropExperience();` (javadoc: "XP only when it did not die with its boss and is no echo.")
6. In `addAdditionalSaveData` add `if (isEcho()) { tag.putInt("Echo", echoTint()); tag.putInt("EchoTicks", echoTicks); }`; in `readAdditionalSaveData` add `entityData.set(ECHO, tag.contains("Echo") ? tag.getInt("Echo") : -1); echoTicks = tag.getInt("EchoTicks");`
7. Add, after `dieWithBoss()`:

```java
    // ---- an echo (B3a decision E10) --------------------------------------------------------------

    @Override
    public int echoTint() {
        return entityData.get(ECHO);
    }

    @Override
    public void makeEcho(int tint, int lifetime) {
        entityData.set(ECHO, tint & 0xFFFFFF);
        echoTicks = lifetime;
        EchoCapable.halve(this);
    }

    @Override
    public int echoTicksLeft() {
        return isEcho() ? echoTicks : 0;
    }

    @Override
    public void setEchoTicksLeft(int ticks) {
        echoTicks = ticks;
    }
```

- [ ] **Step 5: `VoidWraith` for any boss, and as an echo**

In `src/main/java/com/celestialascent/abyss/VoidWraith.java`:

1. Declaration: `public class VoidWraith extends Vex implements BossKnockback.Ally, com.celestialascent.boss.EchoCapable`.
2. Fields: `private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> ECHO = net.minecraft.network.syncher.SynchedEntityData.defineId(VoidWraith.class, net.minecraft.network.syncher.EntityDataSerializers.INT);`, `private int echoTicks;`, `/** The path of its owner when that is no Void Sovereign (B3a), else null. */ private @Nullable String ownerPath;`
3. Add `@Override protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder b) { super.defineSynchedData(b); b.define(ECHO, -1); }`
4. After `setSovereign` add:

```java
    /**
     * Makes it the wraith of any boss (B3a: the First Ascendant's Void echo). A Void Sovereign takes the Sovereign's own path
     * ({@link #setSovereign}, its cap and bookkeeping); another boss only owns it: its damage factor, its checks, its row in
     * the per-hit cap.
     */
    public void setOwner(com.celestialascent.boss.CelestialBoss b) {
        if (b instanceof VoidSovereign s) {
            setSovereign(s);
            return;
        }
        sovereign = b.getUUID();
        sovereignPos = b.blockPosition();
        missed = 0;
        rush = b.inRush();
        ownerPath = b.bossId().getPath();
    }

    /** Its owner (a Sovereign or another boss) if alive and loaded here, else null. Server only. */
    public @Nullable com.celestialascent.boss.CelestialBoss owner() {
        if (sovereign == null || !(level() instanceof ServerLevel sl)) return null;
        return sl.getEntity(sovereign) instanceof com.celestialascent.boss.CelestialBoss b && b.isAlive() ? b : null;
    }

    /** The reference path of the boss it fights for: its owner's, the Void Sovereign's for a Sovereign's (and an old save's). */
    public String ownerPath() {
        return ownerPath != null ? ownerPath : Abyss.VOID_SOVEREIGN.getId().getPath();
    }
```

5. `bossDamageFactor`: replace its last two lines by

```java
        com.celestialascent.boss.CelestialBoss o = owner();
        return o != null ? o.damageFactor() : BossTuning.forBoss(ownerPath()).damage();
```

(a Sovereign is its own owner: the same factor as before).
6. `checkSovereign`: after the `if (s != null) { ... return; }` block insert

```java
        com.celestialascent.boss.CelestialBoss o = owner();
        if (o != null) { // another boss's wraith (B3a): its leash follows it, no Sovereign bookkeeping
            sovereignPos = o.blockPosition();
            missed = 0;
            return;
        }
```

7. `tick()`: add after the `checkSovereign` line `if (!level().isClientSide && isEcho() && !isRemoved() && --echoTicks <= 0) discard();`
8. `shouldDropLoot` and `shouldDropExperience`: add `&& !isEcho()` before `&& super...`.
9. Save: `if (ownerPath != null) tag.putString("OwnerType", ownerPath); if (isEcho()) { tag.putInt("Echo", echoTint()); tag.putInt("EchoTicks", echoTicks); }`; load: `ownerPath = tag.contains("OwnerType") ? tag.getString("OwnerType") : null; entityData.set(ECHO, tag.contains("Echo") ? tag.getInt("Echo") : -1); echoTicks = tag.getInt("EchoTicks");`
10. The four `EchoCapable` methods exactly as in `BossMinion` (Step 4.7), with `com.celestialascent.boss.EchoCapable.halve(this)`.

`remove` stays as it is: `sovereign()` answers only a Sovereign, so another owner's wraith never touches a Sovereign's slots. The Void Sovereign's tests (wraith cap, grace, rush loot) must pass unchanged.

In `src/main/java/com/celestialascent/boss/ascension/OneShotCap.java`, `bossPath`: `if (by instanceof VoidWraith w && w.fightsForBoss()) return Abyss.VOID_SOVEREIGN.getId().getPath();` becomes `if (by instanceof VoidWraith w && w.fightsForBoss()) return w.ownerPath();` (javadoc: "a boss's wraith (its owner's row)"). Remove the `Abyss` import only if nothing else uses it.

- [ ] **Step 6: `Echoes` and the knight**

Create `src/main/java/com/celestialascent/ascendant/Echoes.java`:

```java
package com.celestialascent.ascendant;

import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidWraith;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.EchoCapable;
import com.celestialascent.empire.Empire;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Titans;
import com.celestialascent.zenith.Realm;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The First Ascendant's echoes (spec §2.2, decision E10): the existing minions of each realm with the echo flag. 2 or 3
 * arrive with a realm, at most {@link FirstAscendant#echoCap()} alive, each for 400 ticks; they vanish with the realm.
 */
public final class Echoes {
    private Echoes() {}

    public static final int LIFETIME = 400;
    static final double SPOT_MIN = 3, SPOT_MAX = 6;

    /** The minions of a realm phase, one picked at random for each echo. */
    static List<EntityType<?>> types(int realm) {
        return switch (realm) {
            case 0 -> List.of(Titans.FROST_SHARDLING.get(), Titans.BRINE_CRAWLER.get(), Titans.STORM_WISP.get(), Titans.MAGMA_BROOD.get());
            case 1 -> List.of(Empire.SHIELD_DRONE.get(), Empire.RIFTLING.get());
            case 2 -> List.of(Stars.STARLING.get(), Stars.CRYSTAL_WARDEN.get());
            default -> List.of(Abyss.VOID_WRAITH.get());
        };
    }

    /** His echoes alive within 48 blocks. */
    public static List<LivingEntity> of(FirstAscendant k) {
        return k.level().getEntitiesOfClass(LivingEntity.class, k.getBoundingBox().inflate(48),
                e -> e.isAlive() && e instanceof EchoCapable c && c.isEcho() && ownedBy(e, k));
    }

    static boolean ownedBy(Entity e, FirstAscendant k) {
        if (e instanceof BossMinion m) return k.getUUID().equals(m.bossId());
        if (e instanceof VoidWraith w) return k.getUUID().equals(w.sovereignId());
        return false;
    }

    /** A realm's arrival: 2 or 3 echoes, never past his cap. How many came. */
    public static int arrive(FirstAscendant k, int realm) {
        int want = 2 + k.getRandom().nextInt(2), came = 0;
        for (int i = 0; i < want; i++) if (spawn(k, realm) != null) came++;
        return came;
    }

    /** One echo of the realm 3 to 6 blocks from him, or null at his cap (or dying). */
    public static @Nullable LivingEntity spawn(FirstAscendant k, int realm) {
        if (!(k.level() instanceof ServerLevel sl) || k.isDeadOrDying() || of(k).size() >= k.echoCap()) return null;
        List<EntityType<?>> types = types(realm);
        Entity made = types.get(k.getRandom().nextInt(types.size())).create(sl);
        if (!(made instanceof LivingEntity e) || !(made instanceof EchoCapable)) return null;
        double a = k.getRandom().nextDouble() * Math.PI * 2, d = SPOT_MIN + k.getRandom().nextDouble() * (SPOT_MAX - SPOT_MIN);
        Vec3 spot = k.ground(k.getX() + Math.sin(a) * d, k.getZ() + Math.cos(a) * d, k.getY());
        if (spot == null || Double.isNaN(spot.y)) spot = k.position();
        e.moveTo(spot.x, spot.y + (made instanceof VoidWraith ? 1.5 : 0), spot.z, k.getRandom().nextFloat() * 360, 0);
        int tint = Realm.byPhase(realm).colour();
        if (e instanceof BossMinion m) {
            m.setBoss(k);
            m.makeEcho(tint, LIFETIME);
            if (k.getTarget() != null) m.setTarget(k.getTarget());
            m.startEmerging();
        } else if (e instanceof VoidWraith w) {
            w.setOwner(k);
            w.makeEcho(tint, LIFETIME);
            if (k.getTarget() != null) w.setTarget(k.getTarget());
        }
        sl.addFreshEntity(e);
        return e;
    }

    /** The realm ends: its echoes go without a death, without loot. */
    public static void vanish(FirstAscendant k) {
        for (LivingEntity e : of(k)) e.discard();
    }
}
```

In `FirstAscendant.java`: in `setUpRealm` after `lightLamp(Realm.byPhase(p));` add `if (!quiet) Echoes.arrive(this, p);`; in `tearDownRealm` after `realmHazards.clear();` add `Echoes.vanish(this);`; extend `quiet`'s javadoc with "and no echoes arrive"; and add

```java
    /** His Void echoes (wraiths, no BossMinions) are his allies too (decision E4f): their blows on him and his on them are refused. */
    @Override
    public boolean isAlly(net.minecraft.world.entity.Entity e) {
        return super.isAlly(e) || (e instanceof com.celestialascent.abyss.VoidWraith w && getUUID().equals(w.sovereignId()));
    }
```

(`CelestialBoss.ground(double, double, double)` is public, :708; if it never answers null, the null check is harmless.)

- [ ] **Step 7: The look**

Create `src/main/java/com/celestialascent/client/EchoLook.java`:

```java
package com.celestialascent.client;

import com.celestialascent.boss.EchoCapable;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/** The echoes' look (B3a decision E10), one hook for every renderer that draws an echo: translucent, tinted in its realm's colour. */
public final class EchoLook {
    private EchoLook() {}

    /** An echo's opacity. */
    public static final int ALPHA = 0x99;

    public static boolean echo(Entity e) {
        return e instanceof EchoCapable c && c.isEcho();
    }

    /** ARGB to draw {@code e} with: its tint at {@link #ALPHA} for an echo, opaque white (no change) otherwise. */
    public static int colour(Entity e) {
        return e instanceof EchoCapable c && c.isEcho() ? (ALPHA << 24) | (c.echoTint() & 0xFFFFFF) : 0xFFFFFFFF;
    }

    /** The render type: translucent for an echo, {@code normal} otherwise. */
    public static RenderType type(Entity e, ResourceLocation texture, RenderType normal) {
        return echo(e) ? RenderType.entityTranslucent(texture) : normal;
    }
}
```

In `src/main/java/com/celestialascent/client/MinionRenderer.java` add the imports `net.minecraft.client.renderer.MultiBufferSource`, `net.minecraft.client.renderer.RenderType`, `org.jetbrains.annotations.Nullable` and `software.bernie.geckolib.util.Color`, and the two overrides (GeckoLib 4.9.3 on 1.21.1: `GeoEntityRenderer.getRenderColor(T, float, int)` returns `software.bernie.geckolib.util.Color`, checked with javap):

```java
    /** An echo (B3a) draws translucent (EchoLook). */
    @Override
    public RenderType getRenderType(T animatable, ResourceLocation texture, @Nullable MultiBufferSource bufferSource, float partialTick) {
        return EchoLook.type(animatable, texture, super.getRenderType(animatable, texture, bufferSource, partialTick));
    }

    /** An echo (B3a) is tinted in its realm's colour at EchoLook.ALPHA. */
    @Override
    public Color getRenderColor(T animatable, float partialTick, int packedLight) {
        if (!EchoLook.echo(animatable)) return super.getRenderColor(animatable, partialTick, packedLight);
        int c = EchoLook.colour(animatable);
        return Color.ofARGB(c >>> 24, (c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF);
    }
```

Replace `src/main/java/com/celestialascent/client/VoidWraithRenderer.java` with:

```java
package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.VexModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.VexRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.monster.Vex;
import org.jetbrains.annotations.Nullable;

/** Void Wraith uses the vex body with its own spectral texture; a boss's echo (B3a) translucent and tinted (EchoLook). */
public class VoidWraithRenderer extends VexRenderer {
    private static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "textures/entity/void_wraith.png");

    public VoidWraithRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.model = new EchoVexModel(ctx.bakeLayer(ModelLayers.VEX)); // the held-item layer reads the model through getModel()
    }

    @Override
    public ResourceLocation getTextureLocation(Vex entity) {
        return TEX;
    }

    /** An echo draws translucent (its alpha comes from {@link EchoVexModel}). */
    @Override
    protected @Nullable RenderType getRenderType(Vex entity, boolean bodyVisible, boolean translucent, boolean glowing) {
        return EchoLook.echo(entity) && bodyVisible ? RenderType.entityTranslucent(getTextureLocation(entity))
                : super.getRenderType(entity, bodyVisible, translucent, glowing);
    }

    /**
     * The vex model drawing an echo in EchoLook's colour: LivingEntityRenderer passes a fixed colour to renderToBuffer,
     * but calls setupAnim with the entity just before, so the model remembers the colour there. Any other wraith: white
     * (no change).
     */
    static final class EchoVexModel extends VexModel {
        private int echo = 0xFFFFFFFF;

        EchoVexModel(ModelPart root) {
            super(root);
        }

        @Override
        public void setupAnim(Vex entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
            super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
            echo = EchoLook.colour(entity);
        }

        @Override
        public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int colour) {
            super.renderToBuffer(pose, buffer, light, overlay, FastColor.ARGB32.multiply(colour, echo));
        }
    }
}
```

- [ ] **Step 8: Run the batches**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_(echoes|kit|elements|ender|stars|void):'`
Expected: `All 35 required tests passed :)`. Then `-PtestOnly='sovereign|wraith|oneshot'`: every Void Sovereign, wraith and one-shot-cap test passes unchanged.

- [ ] **Step 9: Mutation checks**

1. In `BossMinion.tick` remove the echo line. Run `^b3a_echoes:`. Expected: FAIL in `echoesLiveFourHundredTicks` ("gone, discarded"). Restore.
2. In `FirstAscendant.tearDownRealm` remove `Echoes.vanish(this);`. Expected: FAIL in `echoesVanishAtTheRealmsEnd`. Restore; rerun: 5 pass.

- [ ] **Step 10: The full suite** — `./gradlew runGameTestServer`. Expected: `All 1751 required tests passed :)`; `MoreAddsTests` (his branch from Task 6) and `GuideTests` pass.

- [ ] **Step 11: runData** — `./gradlew runData`; `git status --short` shows only this task's source files (no generated change).

- [ ] **Step 12: Encodings check** (header).

- [ ] **Step 13: Commit**

Message file `...\scratchpad\b3a\t15\msg.txt` (UTF-8, LF):

```
B3a Task 15: the knight's echoes

EchoCapable on BossMinion and VoidWraith (a synced tint, 400 ticks of
life, half health, no loot or XP, saved), the wraith's owner any boss
with the Sovereign's path unchanged, the one-shot cap following it, 2
or 3 echoes per realm (cap 3, tier IV 4) vanishing with the realm, and
the translucent tinted look through one client hook.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/boss/EchoCapable.java src/main/java/com/celestialascent/boss/BossMinion.java src/main/java/com/celestialascent/abyss/VoidWraith.java src/main/java/com/celestialascent/boss/ascension/OneShotCap.java src/main/java/com/celestialascent/ascendant src/main/java/com/celestialascent/client/EchoLook.java src/main/java/com/celestialascent/client/MinionRenderer.java src/main/java/com/celestialascent/client/VoidWraithRenderer.java src/main/java/com/celestialascent/test/EchoTests.java && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t15/msg.txt`

---

### Task 16: Tier III's union and tier IV for him

**Spec:** §3.4. **Decisions:** E4 (tier III union), E7 (tier IV lingering x1.5), E10 (echo cap).

He overrides the public `phaseFor(BossAttack)` and `phaseFor(BossCombo)` (codemap_framework §2.4): at tier III and above, in realm phase n below 3, a move of the next realm answers n + 1 (allowed there), everything allowed in n answers n; phase index 3 gets nothing extra; combos keep his phase. B2a's rule and its pinning tests for the ten others stay untouched (`EarlierMovesTests` skips him since Task 6). Tier IV's longer hazards are already `hazardTicks` (Tasks 11, 12, 14); this task pins them.

**Files:**
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (`phaseFor` x2)
- Test: `src/main/java/com/celestialascent/test/AscendantTierTests.java` (new, 4 tests)

- [ ] **Step 1: The failing tests**

Create `src/main/java/com/celestialascent/test/AscendantTierTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.ascension.AscensionTier;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** B3a Task 16: tier III's union and tier IV for the First Ascendant (decision E4, E7, E10). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendantTierTests {
    static final String TIERS = "b3a_tiers";

    private static final List<List<String>> REALMS = List.of(FirstAscendant.ELEMENTS_MOVES, FirstAscendant.ENDER_MOVES,
            FirstAscendant.STARS_MOVES, FirstAscendant.VOID_MOVES);

    private static FirstAscendant at(GameTestHelper h, int phase, AscensionTier tier) {
        return (FirstAscendant) EarlierMovesTests.loaded(h, Ascendant.FIRST_ASCENDANT.get(), phase, tier);
    }

    /** The moves he may draw: those allowed in the stage phaseFor answers for them. */
    private static Set<String> drawable(FirstAscendant k) {
        Set<String> out = new HashSet<>();
        for (BossAttack a : k.moveset()) if (a.allowedIn(k.phaseFor(a))) out.add(a.id);
        return out;
    }

    private static Set<String> expected(int phase, boolean union) {
        Set<String> out = new HashSet<>(FirstAscendant.BASE_KIT);
        out.addAll(REALMS.get(phase));
        if (union && phase < 3) out.addAll(REALMS.get(phase + 1));
        return out;
    }

    /** Tier III: realm n's list plus the next realm's two moves (n below 4); the base kit always; nothing two realms off. */
    @GameTest(template = CoreTests.FLOOR, batch = TIERS)
    public static void tierThreeAddsTheNextRealmsPair(GameTestHelper h) {
        for (int p = 0; p <= 2; p++) {
            FirstAscendant k = at(h, p, AscensionTier.III);
            CoreTests.eq(h, expected(p, true), drawable(k), "tier III, phase " + p);
            k.discard();
        }
        h.succeed();
    }

    /** Phase index 3 (the Void realm) gets nothing extra at tier III; combos keep his phase; tier V as tier III. */
    @GameTest(template = CoreTests.FLOOR, batch = TIERS)
    public static void theVoidRealmGetsNothingExtraAndCombosStay(GameTestHelper h) {
        for (AscensionTier t : new AscensionTier[]{AscensionTier.III, AscensionTier.V}) {
            FirstAscendant k = at(h, 3, t);
            CoreTests.eq(h, expected(3, true), drawable(k), "phase 3 at " + t);
            CoreTests.eq(h, 3, k.phaseFor(k.combo(FirstAscendant.COMBO)), "the combo keeps his phase at " + t);
            k.discard();
            FirstAscendant first = at(h, 0, t);
            CoreTests.eq(h, 0, first.phaseFor(first.combo(FirstAscendant.COMBO)), "phase 0's combo at " + t);
            first.discard();
        }
        h.succeed();
    }

    /** Tiers I and II: his own realm's moves and the base kit only. */
    @GameTest(template = CoreTests.FLOOR, batch = TIERS)
    public static void tiersOneAndTwoKeepTheirRealm(GameTestHelper h) {
        List<String> seen = new ArrayList<>();
        for (AscensionTier t : new AscensionTier[]{AscensionTier.I, AscensionTier.II}) {
            for (int p = 0; p <= 3; p++) {
                FirstAscendant k = at(h, p, t);
                CoreTests.eq(h, expected(p, false), drawable(k), t + ", phase " + p);
                for (BossAttack a : k.moveset()) CoreTests.eq(h, p, k.phaseFor(a), a.id + " answers his phase at " + t);
                seen.add(t + "/" + p);
                k.discard();
            }
        }
        CoreTests.eq(h, 8, seen.size(), "every phase at both tiers");
        h.succeed();
    }

    /** Tier IV: the lingering hazards x1.5 (patches 180, afterglow 60, holes 180) and 4 echoes; tier I: 120, 40, 120, 3. */
    @GameTest(template = CoreTests.FLOOR, batch = TIERS)
    public static void tierFourLengthensTheLingering(GameTestHelper h) {
        FirstAscendant one = at(h, 0, AscensionTier.I);
        CoreTests.eq(h, 120, one.magmaTicks(), "patches at tier I");
        CoreTests.eq(h, 40, one.afterglowTicks(), "afterglow at tier I");
        CoreTests.eq(h, 120, one.holeOpenTicks(), "holes at tier I");
        CoreTests.eq(h, 3, one.echoCap(), "echoes at tier I");
        FirstAscendant four = at(h, 0, AscensionTier.IV);
        CoreTests.eq(h, 180, four.magmaTicks(), "patches at tier IV");
        CoreTests.eq(h, 60, four.afterglowTicks(), "afterglow at tier IV");
        CoreTests.eq(h, 180, four.holeOpenTicks(), "holes at tier IV");
        CoreTests.eq(h, 4, four.echoCap(), "echoes at tier IV");
        one.discard();
        four.discard();
        h.succeed();
    }
}
```

- [ ] **Step 2: Run them and watch them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_tiers:'`
Expected: FAIL in `tierThreeAddsTheNextRealmsPair` (the framework's rule moves the whole list to the next stage: phase 0 at tier III draws Ender's moves without Elements') and in `theVoidRealmGetsNothingExtraAndCombosStay` (phase 3 at tier III answers stage 4: the base kit and the Void moves are lost). The other two pass already (the lingering hazards are Tasks 11 to 14's `hazardTicks`).

- [ ] **Step 3: The overrides**

In `FirstAscendant.java` add after `echoCap()`:

```java
    // ---- tier III's union (Task 16, decision E4) -----------------------------------------------

    /**
     * Tier III's earlier moves for him: in realm phase n below 3 he draws realm n's list and the next realm's two moves;
     * phase index 3 gets nothing extra; the finale is B3b's. A move allowed in his phase answers it (the base kit, his own
     * realm's); one of the next realm's answers n + 1; a floored defence keeps his phase (as CelestialBoss's rule).
     */
    @Override
    public int phaseFor(BossAttack a) {
        int p = phase();
        boolean early = activeTier().earlierMoves() && !a.hasCooldownFloor() && p < 3;
        return early && !a.allowedIn(p) && a.allowedIn(p + 1) ? p + 1 : p;
    }

    /** His combo is the base kit's: always his phase. */
    @Override
    public int phaseFor(BossCombo c) {
        return phase();
    }
```

(`AscensionTier.earlierMoves()` is public, `AscensionTier.java:105`; if it is package-private, use `activeTier().number >= 3` and say so.)

- [ ] **Step 4: Run the batch** — `./gradlew runGameTestServer -PtestOnly='^b3a_tiers:'`. Expected: `All 4 required tests passed :)`. Then `-PtestOnly='earlier|ascension'`: B2a's tier tests pass unchanged.

- [ ] **Step 5: Mutation check**

1. In `phaseFor(BossAttack)` replace `p < 3` by `p < 2`. Run the batch. Expected: FAIL in `tierThreeAddsTheNextRealmsPair` ("tier III, phase 2": the Void moves missing). Restore.
2. Delete the `phaseFor(BossCombo)` override. Expected: FAIL in `theVoidRealmGetsNothingExtraAndCombosStay` ("the combo keeps his phase at III": 4). Restore; rerun: 4 pass.

- [ ] **Step 6: Timings** — `./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'`; if `tools/art/timings/first_ascendant.json` does not change, nothing to add (the export reads windows, not tiers).

- [ ] **Step 7: The full suite** — `./gradlew runGameTestServer`. Expected: `All 1755 required tests passed :)`.

- [ ] **Step 8: runData** — `git status --short` after `./gradlew runData`: only this task's source files.

- [ ] **Step 9: Encodings check** (header).

- [ ] **Step 10: Commit**

Message file `...\scratchpad\b3a\t16\msg.txt` (UTF-8, LF):

```
B3a Task 16: tier III's union and tier IV for the knight

At tier III he draws his realm's moves, the base kit and the next
realm's two moves (none extra in the Void realm), through his own
phaseFor overrides; B2a's rule for the other ten is untouched. Tier
IV's longer patches, afterglow and holes and his fourth echo pinned.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant/FirstAscendant.java src/main/java/com/celestialascent/test/AscendantTierTests.java tools/art/timings/first_ascendant.json && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t16/msg.txt`

---

## Phase I: the knight's model and clips

Three art tasks. Task 17 builds the model and its HD texture and teaches the shared toolkit a fourth stage, with the byte-identical proof on the Void Sovereign; Task 18 adds the Java hook for his four realm looks and makes his twelve attack clips to his timings; Task 19 adds his loops and scenes and converts him (`fullAnimationSet`). The planner ran all three scripts in a scratch copy of `tools/art` (outside the repo) against a timings file written the way `BossTimings` writes it: they run, `validate.py` reports no error for him, and every walk's planted feet slide under 1 % (the limit is 3 %). The cube geometry and the keyframes below are a working baseline: the implementer may refine them (more detail, better poses) as long as every bone name, every clip name and length, and every check stays as written (planner's open question 24).

Run every Python command with the repo's Python (numpy, Pillow, scipy installed, as for every boss script). The scripts write `__pycache__` folders, which `.gitignore` covers (`*.pyc`).

### Task 17: The knight's model, his HD texture, and the toolkit's fourth stage

**Spec:** §2 (the knight), §4.5 (art). **Decisions:** E1 (size 0.9 × 3.0, pale gold), E4c (one texture, `gem_<realm>_lit` per realm), E4h (the toolkit learns four stages, with proof that no other boss changes), E11 (B3b's hidden bones and plates in the model now).

**Files:**
- Create: `tools/art/bosses/first_ascendant.py` (model), `tools/art/bosses/first_ascendant_mats.py` (materials), `tools/art/bosses/first_ascendant_anims.py` (the placeholder's 1.x clips, moved onto the new bones; Tasks 18 and 19 replace it)
- Delete: `tools/art/bosses/first_ascendant_placeholder.py`
- Modify: `tools/art/animkit/contract.py` (`STAGE_IDLE[4]`, `stages(t)`, `expected_lengths`, its docstring), `tools/art/animkit/clip.py` (`HEAD_FREE` + `phase4`), `tools/art/animkit/attacks.py` (docstrings only: a fourth stage), `tools/art/bosses/validate.py` (stage loops and walks by `contract.stages`)
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (`GEMS`, `B3B_BONES`, `toggledBones`, `boneShown`)
- Regenerated: `src/main/resources/assets/celestialascent/geo/entity/first_ascendant.geo.json`, `.../animations/entity/first_ascendant.animation.json`, `.../textures/entity/first_ascendant.png`, `.../textures/entity/first_ascendant_glowmask.png`; new previews `tools/art/bosses/preview/first_ascendant_rest.png`, `tools/art/bosses/preview/first_ascendant_pose_idle.png` (the repo keeps every boss's previews)
- Test: `src/main/java/com/celestialascent/test/AscendantLookTests.java` (new, 2 tests)

`tools/art/bosses/gen_stages.py` does not change: it makes stage textures only for the bosses in its `ACCENT` dict, and he has one texture (decision E4c).

- [ ] **Step 1: The failing tests**

Create `src/main/java/com/celestialascent/test/AscendantLookTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.ascension.AscensionTier;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** B3a Tasks 17 to 19: the First Ascendant's model, his realm look and his clips (decisions E4c, E11). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendantLookTests {
    static final String ART = "b3a_art";
    static final String ASSETS = "/assets/" + CelestialAscent.MODID + "/";

    private static InputStream open(GameTestHelper h, String path) {
        InputStream in = AscendantLookTests.class.getResourceAsStream(path);
        h.assertTrue(in != null, path + " exists");
        return in;
    }

    private static JsonObject json(GameTestHelper h, String path) {
        try (InputStream in = open(h, path)) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** A PNG's width and height, from its IHDR chunk (bytes 16 to 23, big-endian). */
    private static List<Integer> pngSize(GameTestHelper h, String path) {
        try (InputStream in = open(h, path)) {
            byte[] b = in.readNBytes(24);
            h.assertTrue(b.length == 24 && b[12] == 'I' && b[13] == 'H' && b[14] == 'D' && b[15] == 'R', path + " is a PNG");
            int w = ((b[16] & 0xFF) << 24) | ((b[17] & 0xFF) << 16) | ((b[18] & 0xFF) << 8) | (b[19] & 0xFF);
            int ht = ((b[20] & 0xFF) << 24) | ((b[21] & 0xFF) << 16) | ((b[22] & 0xFF) << 8) | (b[23] & 0xFF);
            return List.of(w, ht);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * His model: every bone the Java side and the clips name (the gems, the plates B3b breaks off, B3b's wings and halo, the
     * sword, the cape), the head without a rest turn; an HD texture (an atlas of 128 or more, drawn at twice its size) and
     * its glowmask.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ART)
    public static void modelCarriesHisBonesAndTexture(GameTestHelper h) {
        JsonObject g = json(h, ASSETS + "geo/entity/first_ascendant.geo.json").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        Set<String> bones = new HashSet<>();
        for (JsonElement b : g.getAsJsonArray("bones")) {
            JsonObject o = b.getAsJsonObject();
            bones.add(o.get("name").getAsString());
            if (o.get("name").getAsString().equals("head")) h.assertFalse(o.has("rotation"), "the head has no rest rotation");
        }
        List<String> want = new ArrayList<>(List.of("root", "body", "torso", "neck", "head", "crown", "sword", "cape", "cape_low",
                "right_arm", "right_forearm", "right_hand", "left_arm", "left_forearm", "left_hand",
                "right_leg", "right_shin", "right_foot", "left_leg", "left_shin", "left_foot",
                "plate_chest", "plate_back", "right_pauldron", "left_pauldron", "right_tasset", "left_tasset"));
        want.addAll(FirstAscendant.GEMS);
        want.addAll(FirstAscendant.B3B_BONES);
        List<String> missing = new ArrayList<>();
        for (String b : want) if (!bones.contains(b)) missing.add(b);
        CoreTests.eq(h, List.of(), missing, "bones his model lacks");
        int tw = g.getAsJsonObject("description").get("texture_width").getAsInt();
        int th = g.getAsJsonObject("description").get("texture_height").getAsInt();
        h.assertTrue(tw >= 128 && th >= 128, "an HD atlas: " + tw + " x " + th);
        CoreTests.eq(h, List.of(2 * tw, 2 * th), pngSize(h, ASSETS + "textures/entity/first_ascendant.png"), "the texture at twice the atlas");
        CoreTests.eq(h, List.of(2 * tw, 2 * th), pngSize(h, ASSETS + "textures/entity/first_ascendant_glowmask.png"), "the glowmask too");
        h.succeed();
    }

    /** The gem of a realm shows only in that realm's phase (none in stage 5); B3b's wings and halo never show in B3a. */
    @GameTest(template = CoreTests.FLOOR, batch = ART)
    public static void gemsShowOnlyTheirRealm(GameTestHelper h) {
        for (int p = 0; p <= FirstAscendant.ASCENDED; p++) {
            FirstAscendant k = (FirstAscendant) EarlierMovesTests.loaded(h, Ascendant.FIRST_ASCENDANT.get(), p, AscensionTier.I);
            h.assertTrue(k.toggledBones().containsAll(FirstAscendant.GEMS) && k.toggledBones().containsAll(FirstAscendant.B3B_BONES),
                    "the gems and B3b's bones are toggled");
            for (int g = 0; g < FirstAscendant.GEMS.size(); g++) {
                CoreTests.eq(h, g == p ? 1f : 0f, k.boneShown(FirstAscendant.GEMS.get(g), 0f), FirstAscendant.GEMS.get(g) + " in phase " + p);
            }
            for (String b : FirstAscendant.B3B_BONES) CoreTests.eq(h, 0f, k.boneShown(b, 0f), b + " hidden in phase " + p);
            k.discard();
        }
        h.succeed();
    }
}
```

- [ ] **Step 2: Run them and watch them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_art:'`
Expected: compile errors: `FirstAscendant.GEMS` and `FirstAscendant.B3B_BONES` do not exist.

- [ ] **Step 3: The toolkit learns a fourth stage**

These three edits change nothing for a boss whose attacks run in stages 1 to 3 (every boss but him): `stages(t)` is 3 for them, so the loops, the lengths and the walks checked are exactly the ones checked before. The three files have CRLF line endings in the working tree: keep them (the Edit tool does).

Before the edits, run from `tools/art/titans`: `python validate.py > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t17/titans_before.txt 2>&1` (Step 4 compares the titans' output against it).

In `tools/art/animkit/contract.py`, the module docstring's "Lengths" item:

```python
* **Lengths**: every attack clip as long as its attack (Java's AnimationTests needs at least that; the clips are made
  exactly that long), "intro" the cinematic intro, "phase2"/"phase3" the cinematic stage change, "death" the cinematic
  death, "stagger" the stagger.
```

becomes

```python
* **Lengths**: every attack clip as long as its attack (Java's AnimationTests needs at least that; the clips are made
  exactly that long), "intro" the cinematic intro, "phase2"/"phase3" the cinematic stage change (and "phase4" for a boss
  whose attacks run in a fourth stage, ``stages``: the First Ascendant's realms), "death" the cinematic death, "stagger"
  the stagger.
```

`STAGE_IDLE = {1: "idle", 2: "idle_p2", 3: "idle_p3"}` becomes `STAGE_IDLE = {1: "idle", 2: "idle_p2", 3: "idle_p3", 4: "idle_p4"}`. Before `def expected_lengths(t):` add:

```python
def stages(t):
    """How many stages a boss's looks have: 3, or the last stage any of its attacks runs in when that is later (the First
    Ascendant's four realm phases, B3a decision E4c). Every other boss: 3, so its checks are as they were."""
    return max([3] + [s for a in t.attacks for s in a.stages])


```

and in `expected_lengths` the line `out["phase2"] = out["phase3"] = round(t.scene("transition", "cinematic") * TICK, 6)` becomes

```python
    for p in range(2, stages(t) + 1):
        out[f"phase{p}"] = round(t.scene("transition", "cinematic") * TICK, 6)
```

In `tools/art/animkit/clip.py`: `HEAD_FREE = ("intro", "phase2", "phase3", "death", "stagger", "spawn")` becomes `HEAD_FREE = ("intro", "phase2", "phase3", "phase4", "death", "stagger", "spawn")` (his fourth realm change is a scene: the head look is off there too).

The docs that still say three stages (comments and docstrings only; no output changes):
- `tools/art/animkit/contract.py`, the module docstring's "Stage poses" item: `"idle", "idle_p2", "idle_p3"` becomes `"idle", "idle_p2", "idle_p3", and "idle_p4" for a boss with a fourth stage`.
- `tools/art/animkit/attacks.py` (CRLF): the three places that say "only runs from stage 2 or 3" (the module docstring's "On its stage's base pose" item, the `Attacks` class docstring and `clip`'s docstring) say "only runs from a later stage (2 or 3; 4 for the First Ascendant)"; in the module docstring "(0, 1 or 2: the lowest stage it runs in, from 0)" becomes "(0 to 3: the lowest stage it runs in, from 0)".

In `tools/art/bosses/validate.py`, `check_anims`: `for p in (2, 3):` (the converted branch's stage loops) becomes `for p in range(2, contract.stages(tm) + 1):`. In `check_walks` replace

```python
    for st, an in enumerate(("walk", "walk_p2", "walk_p3")):
        if an not in anims:
            continue
        try:
            med, worst = anim_check.foot_slide(fam.gp, fam.stage_geo(geo0, st + 1), anims[an],
                                               {"right": "right_foot", "left": "left_foot"}, speed[st], size[st])
```

by

```python
    for st, an in enumerate(("walk", "walk_p2", "walk_p3", "walk_p4")[:contract.stages(tm)]):
        if an not in anims:
            continue
        q = min(st, len(speed) - 1)   # a fourth stage walks at the third's speed and size (the points have three)
        try:
            med, worst = anim_check.foot_slide(fam.gp, fam.stage_geo(geo0, min(st, 2) + 1), anims[an],
                                               {"right": "right_foot", "left": "left_foot"}, speed[q], size[q])
```

- [ ] **Step 4: The proof that no other boss changes (decision E4h)**

Run, from `tools/art/bosses`: `python void_sovereign.py`
Expected: it ends with `validate ok: 43 bones; [...]` (23 clips). Then `git status --short src/main/resources tools/art/timings` shows nothing: the Void Sovereign's geo, animation file, texture and glowmask came out byte-identical through the changed contract, clip and export code. (The planner ran exactly this, before and after these three edits, in a scratch copy: all four files identical.)

Run, from `tools/art`: `python -m unittest discover -s animkit -p "test_*.py"`
Expected: `Ran 52 tests` and `OK`.

Run, from `tools/art/bosses`: `python validate.py`
Expected: last line `6 bosses, 5 minions, 44 files checked: 0 errors, 0 warnings` (as before the edits; he joins in Task 19).

Run, from `tools/art/titans`: `python validate.py` (the titans family calls the changed `contract.expected_lengths` and `contract.check` too)
Expected: the same output as `titans_before.txt` (compare with `diff`), last line `0 errors, 0 warnings`.

If any of the four differs, stop and report: the toolkit change touched another boss.

- [ ] **Step 5: The model, the materials and the clips kept from the placeholder**

Create `tools/art/bosses/first_ascendant_mats.py`:

```python
"""Materials for first_ascendant: the First Ascendant, the knight of the Zenith. White-gold plate over pale steel, a gold
crown set with the four realm gems, a closed helm whose visor burns pale gold, a silver longsword whose fuller burns with
it, a tabard in the four realms' colours and a midnight cape sown with stars.

Accent discipline: the body reads as pale steel and white-gold plate, carried by bevels, a cool top light and ambient
occlusion; gold only for the trim, the crown and the hilt. The glowmask holds only the visor, the fuller, the realm
gems, the cape's brightest stars and the hidden B3b halo and wing tips (decision E11)."""
import numpy as np

from bosslib import edge_term, face_light, fbm, hash3, palette, ramp_smooth, vgrad

STEEL = palette("#30353f", "#4a515e", "#666e7c", "#858d9b", "#a5acb9", "#c6ccd6", "#e4e8ee")
PLATE = palette("#57524a", "#7c7668", "#a29a87", "#c6bda6", "#e0d8c2", "#f2ecdd", "#fffaf0")
GOLD = palette("#40300f", "#6e521b", "#9c782b", "#c8a144", "#f2d58a", "#fff0c4")
CAPE = palette("#05081a", "#0a112b", "#111b40", "#192757", "#22346e")
VISOR = palette("#8a6a24", "#f2d58a", "#fff7de")
BLADE = palette("#4f5664", "#7d8696", "#b3bbc8", "#e6eaf1")
SOCKET = palette("#120e16", "#1e1924", "#2c2534")
WING = palette("#9c9688", "#c9c2b0", "#ebe5d6", "#fffcf2")
# The four realms' colours (zenith.Realm): the gems on his crown and the tabard's quarters.
REALM = {"elements": 0x4FC3F7, "ender": 0x3DDC97, "stars": 0xFFF2C0, "void": 0x9A5CFF}


def rgb_of(c):
    return np.array([(c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF], dtype=float)


def light(ctx, ao=0.45):
    """The shared light as a shift of a ramp position: a face term, a soft top-down gradient, the bevel, ambient
    occlusion."""
    return face_light(ctx) + vgrad(ctx, 0.10) + edge_term(ctx) - ao * ctx.ao


def metal(pal, seed, base=0.58, grain=0.10, freq=0.35):
    """Plate or mail: a palette ramp around ``base`` with a little brushed grain along y."""
    def shade(ctx):
        p = ctx.pw * np.array([1.0, 0.25, 1.0])
        v = base + grain * (fbm(p, freq, 3, seed) - 0.5) + light(ctx)
        return ramp_smooth(pal, np.clip(v, 0, 1)), 255, False
    return shade


def glowing(pal, base=0.6, spread=0.35):
    """A lit part: brighter towards its top, every texel in the glowmask."""
    def shade(ctx):
        v = base + spread * (0.5 - ctx.t) + 0.5 * face_light(ctx)
        return ramp_smooth(pal, np.clip(v, 0, 1)), 255, True
    return shade


def gem(colour):
    """A realm gem, lit: its colour with a bright upper facet."""
    c = rgb_of(colour)

    def shade(ctx):
        k = 0.78 + 0.32 * (1 - ctx.t) + 0.1 * (ctx.s < 0.5)
        rgb = np.clip(c[None, :] * k[:, None] + 18, 0, 255)
        return rgb, 255, True
    return shade


def blade(ctx):
    """Silver steel; on the blade's flats (east and west) a fuller down the middle that burns pale gold."""
    v = 0.6 + 0.12 * (fbm(ctx.pw * np.array([0.3, 0.05, 0.3]), 1.0, 2, 41) - 0.5) + light(ctx, 0.3)
    rgb = ramp_smooth(BLADE, np.clip(v, 0, 1))
    glow = np.zeros(ctx.N, dtype=bool)
    if ctx.face in ("east", "west"):
        glow = np.abs(ctx.s - 0.5) < 0.26
        rgb[glow] = ramp_smooth(VISOR, np.full(int(glow.sum()), 0.75))
    return rgb, 255, glow


def cape(ctx):
    """Midnight cloth in soft pleats, sown with stars; the brightest of them glow."""
    v0, v1 = ctx.params.get("v0", 0.0), ctx.params.get("v1", 1.0)
    v = v0 + (v1 - v0) * ctx.t
    x = (ctx.s - 0.5) * ctx.tw / 2.0
    pleat = np.sin(x * 1.1 + 2.0 * fbm(np.c_[x, v * 30, np.zeros(ctx.N)], 0.08, 2, 61))
    base = 0.55 + 0.18 * pleat - 0.25 * v - 0.3 * ctx.ao
    rgb = ramp_smooth(CAPE, np.clip(base, 0, 1))
    h = hash3(ctx.i, ctx.j + int(v0 * 1000), 7, 5)
    star = h > 0.985
    bright = h > 0.996
    rgb[star] = np.array([200.0, 205.0, 225.0])
    rgb[bright] = rgb_of(0xFFF2C0)
    return rgb, 255, bright


def tabard(ctx):
    """Pale cloth quartered in the four realms' colours, a gold hem."""
    q = (ctx.s >= 0.5).astype(int) + 2 * (ctx.t >= 0.5).astype(int)
    cols = np.array([rgb_of(REALM[r]) for r in ("elements", "ender", "stars", "void")])
    rgb = cols[q] * (0.62 + 0.25 * face_light(ctx)) + 30
    hem = ctx.t > 0.9
    rgb[hem] = ramp_smooth(GOLD, np.full(int(hem.sum()), 0.7))
    return np.clip(rgb, 0, 255), 255, False


def wing(ctx):
    """B3b's wings (hidden in B3a): pale feathers whose outer ends glow."""
    v = 0.55 + 0.3 * (0.5 - ctx.t) + light(ctx, 0.3)
    glow = ctx.s > 0.8 if ctx.face in ("north", "south") else np.zeros(ctx.N, dtype=bool)
    return ramp_smooth(WING, np.clip(v, 0, 1)), 255, glow


SHADERS = {
    "steel": metal(STEEL, 1),
    "plate": metal(PLATE, 2, base=0.62, grain=0.08),
    "helm": metal(PLATE, 3, base=0.56, grain=0.08),
    "gold": metal(GOLD, 4, base=0.64, grain=0.12),
    "socket": metal(SOCKET, 5, base=0.5, grain=0.2),
    "visor": glowing(VISOR),
    "halo": glowing(GOLD, base=0.8, spread=0.2),
    "blade": blade,
    "cape": cape,
    "tabard": tabard,
    "wing": wing,
    "gem_elements": gem(REALM["elements"]),
    "gem_ender": gem(REALM["ender"]),
    "gem_stars": gem(REALM["stars"]),
    "gem_void": gem(REALM["void"]),
}
```

Create `tools/art/bosses/first_ascendant.py`:

```python
"""The First Ascendant (B3a Task 17): the knight of the Zenith, the ladder's last boss. A tall knight in white-gold plate
over pale steel, a gold crown set with the four realm gems over a closed helm whose visor burns pale gold, a silver
longsword whose fuller burns with it, a tabard quartered in the realms' colours and a midnight cape sown with stars.

His realm shows in the gem lit on his crown: ``gem_<realm>_lit``, shown only in its realm's phase
(FirstAscendant.toggledBones / boneShown, decision E4c); the sockets stay dark. The plates B3b breaks off (``PLATES``)
are part of him now, and the wings and the halo B3b grows (``HIDDEN``) are built and always hidden in B3a (decision
E11). One texture for every stage (decision E4c: gen_stages.py has no entry for him).

Writes geo/entity, animations/entity (first_ascendant_anims.py), textures/entity (+ _glowmask) under the mod's assets.
Run: python first_ascendant.py [--preview]
"""
import sys

import bosslib as tl
import bossfx as fx
import first_ascendant_mats as fm
from rig import sides

NAME = "first_ascendant"
HITBOX = (0.9, 3.0)
REALMS = ("elements", "ender", "stars", "void")
GEMS = tuple(f"gem_{r}_lit" for r in REALMS)
PLATES = ("plate_chest", "plate_back", "right_pauldron", "left_pauldron", "right_tasset", "left_tasset")
HIDDEN = ("b3b_wing_right", "b3b_wing_left", "b3b_halo")
# Every bone the Java side and the clips name (FirstAscendant.toggledBones, AscendantLookTests, first_ascendant_anims).
REQUIRED = ("root", "body", "torso", "neck", "head", "crown", "tabard", "cape", "cape_low", "sword",
            "right_arm", "right_forearm", "right_hand", "left_arm", "left_forearm", "left_hand",
            "right_leg", "right_shin", "right_foot", "left_leg", "left_shin", "left_foot") + GEMS + PLATES + HIDDEN
# The gems' places on the circlet's front, from his right: Elements, Ender, Stars, Void.
GEM_X = (-3.0, -1.0, 1.0, 3.0)


def build_model():
    m = tl.Model(NAME)
    # ------------------------------------------------------------------ hips and legs (they hang from "body": BodyLegs)
    body = m.bone("body", "root", (0, 22, 0))
    body.boxb(0, 18, 0, 9, 5, 6, "steel")                                    # hips
    body.boxb(0, 22, 0, 10, 2, 7, "gold")                                    # sword belt
    for s, nm in sides():
        ts = m.bone(f"{nm}_tasset", "body", (4.5 * s, 23, 0))
        ts.box((5.0 * s, 19.5, 0), (2, 6, 6), "plate")                       # hip plate (B3b breaks it off)
        leg = m.bone(f"{nm}_leg", "body", (2.5 * s, 19, 0))
        leg.boxb(2.5 * s, 11, 0, 4, 8, 4, "steel")                           # thigh
        shin = m.bone(f"{nm}_shin", f"{nm}_leg", (2.5 * s, 11, 0))
        shin.box((2.5 * s, 10.5, -1.5), (4, 3, 2), "plate")                  # knee cop
        shin.boxb(2.5 * s, 2, 0, 4, 9, 4, "plate")                           # greave
        foot = m.bone(f"{nm}_foot", f"{nm}_shin", (2.5 * s, 2, 0))
        foot.boxb(2.5 * s, 0, -1, 4, 2, 6, "plate")                          # sabaton: the sole (its biggest box)
    # ------------------------------------------------------------------ torso, plates, tabard, cape
    torso = m.bone("torso", "body", (0, 24, 0))
    torso.boxb(0, 24, 0, 10, 11, 6, "steel")                                 # mail and gambeson
    torso.box((0, 25.5, -3.2), (6, 3, 1), "gold")                            # the tabard's clasp
    pc = m.bone("plate_chest", "torso", (0, 30, -3))
    pc.box((0, 30.5, -3.5), (9, 8, 1), "plate")                              # breastplate
    pc.box((0, 31, -4.2), (3, 3, 1), "gold")                                 # its sun boss
    pb = m.bone("plate_back", "torso", (0, 30, 3))
    pb.box((0, 30.5, 3.5), (9, 8, 1), "plate")                               # backplate
    tab = m.bone("tabard", "torso", (0, 24, -3.6))
    tab.plane_from((0, 24, -3.6), 6, 12, "tabard")                           # to the knees
    cape = m.bone("cape", "torso", (0, 34, 3.8))
    cape.plane_from((0, 34, 3.8), 10, 14, "cape", v0=0.0, v1=0.5)
    low = m.bone("cape_low", "cape", (0, 20, 3.8))
    low.plane_from((0, 20, 3.8), 10, 14, "cape", v0=0.5, v1=1.0)
    for s, nm in sides():                                                    # B3b's wings, hidden
        w = m.bone(f"b3b_wing_{nm}", "torso", (2.5 * s, 32, 4.5))
        for dy, length in ((0, 14), (-3, 12), (-6, 9)):
            w.box((2.5 * s + s * length / 2, 32 + dy, 5.0), (length, 2, 1), "wing")
    # ------------------------------------------------------------------ head, crown, gems, halo
    neck = m.bone("neck", "torso", (0, 35, 0))
    neck.boxb(0, 35, 0, 6, 2, 5, "gold")                                     # gorget
    head = m.bone("head", "neck", (0, 37, 0))
    head.boxb(0, 37, 0, 7, 8, 7, "helm")                                     # closed helm
    head.box((0, 41, -3.6), (5, 1, 1), "visor")                              # the visor's slit, burning
    head.box((0, 39, -3.8), (1, 3, 1), "helm")                               # nasal
    crown = m.bone("crown", "head", (0, 45, 0))
    crown.boxb(0, 44.5, 0, 8, 2, 8, "gold")                                  # circlet
    crown.boxb(0, 46.5, -3.5, 1, 3, 1, "gold")                               # its points, the front one tallest
    for s in (-1, 1):
        crown.boxb(2.5 * s, 46.5, -3.5, 1, 2, 1, "gold")
        crown.boxb(3.5 * s, 46.5, 0, 1, 2, 1, "gold")
    crown.boxb(0, 46.5, 3.5, 1, 2, 1, "gold")
    for x in GEM_X:
        crown.box((x, 45.5, -4.1), (1, 1, 1), "socket")                      # the dark sockets
    for realm, x in zip(REALMS, GEM_X):
        g = m.bone(f"gem_{realm}_lit", "crown", (x, 45.5, -4.2))
        g.box((x, 45.5, -4.2), (1, 1, 1), f"gem_{realm}", inflate=0.15)       # lit in its realm only
    halo = m.bone("b3b_halo", "head", (0, 47, 5))                            # B3b's halo, hidden
    halo.box((0, 51.5, 5), (9, 1, 1), "halo")
    halo.box((0, 42.5, 5), (9, 1, 1), "halo")
    for s in (-1, 1):
        halo.box((4.5 * s, 47, 5), (1, 8, 1), "halo")
    # ------------------------------------------------------------------ arms and the sword
    for s, nm in sides():
        arm = m.bone(f"{nm}_arm", "torso", (6.5 * s, 33, 0))
        arm.boxb(6.5 * s, 27, 0, 3, 7, 3, "steel")
        pd = m.bone(f"{nm}_pauldron", f"{nm}_arm", (6.5 * s, 34, 0))
        pd.box((7.0 * s, 33.5, 0), (5, 3, 6), "plate")
        pd.box((7.5 * s, 35.5, 0), (4, 1, 5), "gold")                        # its gold rim
        fore = m.bone(f"{nm}_forearm", f"{nm}_arm", (6.5 * s, 27, 0))
        fore.boxb(6.5 * s, 21, 0, 3, 6, 3, "plate")                          # vambrace
        hand = m.bone(f"{nm}_hand", f"{nm}_forearm", (6.5 * s, 21, 0))
        hand.boxb(6.5 * s, 18, -0.5, 3, 3, 3, "steel")                       # gauntlet
    sword = m.bone("sword", "right_hand", (-6.5, 19.5, -0.5))                # point down at his side
    sword.box((-6.5, 17.5, -0.5), (1, 1, 5), "gold")                         # crossguard
    sword.boxb(-6.5, 1, -0.5, 1, 16, 2, "blade")                             # blade, its fuller burning
    return m


def validate(geo, anims):
    """The model's own checks (bosses/validate.py checks the clips against the timings once he is converted)."""
    g = geo["minecraft:geometry"][0]
    names = {b["name"] for b in g["bones"]}
    missing = [b for b in REQUIRED if b not in names]
    assert not missing, f"missing bones {missing}"
    for b in g["bones"]:
        if b["name"] == "head":
            assert "rotation" not in b, "the head has no rest rotation (GeckoLib's look)"
    for an, a in anims["animations"].items():
        for b in a.get("bones", {}):
            assert b in names, (an, b)
    from PIL import Image
    paths = tl.asset_paths(NAME)
    for k in ("tex", "glow"):
        im = Image.open(paths[k])
        assert im.size == (g["description"]["texture_width"] * 2, g["description"]["texture_height"] * 2), (k, im.size)
    print("validate ok:", len(names), "bones;", sorted(anims["animations"].keys()))


def main():
    import first_ascendant_anims
    m = build_model()
    geo, rgba, glow, anims = tl.build(NAME, m, fm.SHADERS, first_ascendant_anims.clips(), visible=(4, 4, 1.5))
    validate(geo, anims)
    if "--preview" in sys.argv:
        print(fx.preview_rest(NAME, geo, rgba, glow, HITBOX))
        print(fx.preview_pose(NAME, geo, rgba, glow, anims, "idle", 0.0))


if __name__ == "__main__":
    main()
```

Create `tools/art/bosses/first_ascendant_anims.py` (the placeholder's clips on the new bones, until Task 18):

```python
"""The First Ascendant's clips (B3a). Task 17: the 1.x set the placeholder had (idle, walk, phase, death and one clip per
attack, the sword arm raised and lowered), on the knight's bones, until Tasks 18 and 19 replace it with the 2.0 set.

Imported by first_ascendant.py (``clips()``); run that script, not this one.
"""
from bosslib import Clip

NAME = "first_ascendant"
# The bones his clips spin on purpose, which animkit.euler.check spares (bosslib.spins_of): none.
SPINS = ()
# Each attack's length in seconds: its windows in FirstAscendant (Tasks 10 to 14), windup + active + recovery.
ATTACK_SECONDS = {
    "crown_combo": 2.4, "ascendant_lunge": 1.8, "verdict": 2.2, "riposte_stance": 2.5,
    "elemental_cascade": 2.9, "elemental_wave": 1.9, "blink_chain": 2.7, "imperial_lance": 2.8,
    "starfall": 2.9, "star_crescent": 2.3, "void_grasp": 3.4, "void_rift": 2.0,
}


def swing(a, period):
    return [(0.0, (a, 0, 0)), (period / 2, (-a, 0, 0)), (period, (a, 0, 0))]


def legacy_base():
    idle = Clip("idle", 2.0, loop=True).pos("body", [(0.0, (0, 0, 0)), (1.0, (0, -0.3, 0)), (2.0, (0, 0, 0))])
    walk = Clip("walk", 1.0, loop=True)
    walk.rot("right_leg", swing(25, 1.0)).rot("left_leg", swing(-25, 1.0))
    walk.rot("right_arm", swing(-20, 1.0)).rot("left_arm", swing(20, 1.0))
    phase = Clip("phase", 3.5)
    for arm in ("right_arm", "left_arm"):
        phase.rot(arm, [(0.0, (0, 0, 0)), (1.0, (-160, 0, 0)), (2.5, (-160, 0, 0)), (3.5, (0, 0, 0))])
    death = Clip("death", 7.0, loop="hold")
    death.rot("body", [(0.0, (0, 0, 0)), (3.0, (25, 0, 0)), (7.0, (25, 0, 0))])
    death.pos("root", [(0.0, (0, 0, 0)), (4.0, (0, 0, 0)), (7.0, (0, -6, 0))])
    return [idle, walk, phase, death]


def legacy_attack(attack, length):
    """The sword arm raised over the first third, held, lowered by the end."""
    c = Clip("attack." + attack, length)
    c.rot("right_arm", [(0.0, (0, 0, 0)), (round(length / 3, 3), (-120, 0, 0)), (round(length - 0.25, 3), (-120, 0, 0)),
                        (length, (0, 0, 0))])
    return c


def clips():
    return legacy_base() + [legacy_attack(a, length) for a, length in ATTACK_SECONDS.items()]
```

Delete the placeholder: `git rm tools/art/bosses/first_ascendant_placeholder.py`.

Run, from `tools/art/bosses`: `python first_ascendant.py --preview`
Expected output (the paths shortened):

```
first_ascendant: 61 cubes, texture 128x128 (png 256x256)
validate ok: 35 bones; ['attack.ascendant_lunge', 'attack.blink_chain', 'attack.crown_combo', 'attack.elemental_cascade', 'attack.elemental_wave', 'attack.imperial_lance', 'attack.riposte_stance', 'attack.star_crescent', 'attack.starfall', 'attack.verdict', 'attack.void_grasp', 'attack.void_rift', 'death', 'idle', 'phase', 'walk']
...\preview\first_ascendant_rest.png
...\preview\first_ascendant_pose_idle.png
```

Open `tools/art/bosses/preview/first_ascendant_rest.png` and look: a knight in pale plate inside the red 0.9 × 3 box, the crown's four gems lit in their colours, the sword at his right side, the cape behind; the preview draws every bone, so the hidden halo and wings show there (the game hides them, Step 6). The geo, animation, texture and glowmask files are rewritten.

- [ ] **Step 6: The realm look in Java**

In `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` add, after `echoCap()`'s section (before Task 16's `phaseFor`):

```java
    // ---- his look (Task 17, decisions E4c, E11) -------------------------------------------------

    /** The lit gems on his crown, one per realm phase (index = stage index): each shows only in its realm. */
    public static final List<String> GEMS = List.of("gem_elements_lit", "gem_ender_lit", "gem_stars_lit", "gem_void_lit");
    /** The bones B3b grows, its wings and its halo: in the model now, never shown in B3a (decision E11). */
    public static final List<String> B3B_BONES = List.of("b3b_wing_right", "b3b_wing_left", "b3b_halo");
    private static final List<String> TOGGLED = java.util.stream.Stream.concat(GEMS.stream(), B3B_BONES.stream()).toList();

    /** His realm look is bone visibility (BossRenderer's toggled bones): the gems and B3b's parts. */
    @Override
    public List<String> toggledBones() {
        return TOGGLED;
    }

    /** A gem in its realm's phase: shown; every other toggled bone: hidden (stage 5 lights none, B3b decides it). */
    @Override
    public float boneShown(String bone, float partialTick) {
        int gem = GEMS.indexOf(bone);
        return gem >= 0 && gem == phase() ? 1f : 0f;
    }
```

(`List` is imported in `FirstAscendant` since Task 6.)

- [ ] **Step 7: Run the batch** — `./gradlew runGameTestServer -PtestOnly='^b3a_art:'`. Expected: `All 2 required tests passed :)`.

- [ ] **Step 8: Mutation check**

In `boneShown` replace `gem == phase()` by `gem <= phase()`. Run the batch. Expected: FAIL in `gemsShowOnlyTheirRealm` ("gem_elements_lit in phase 1": expected 0.0). Restore; rerun: 2 pass.

- [ ] **Step 9: The full suite** — `./gradlew runGameTestServer`. Expected: `All 1757 required tests passed :)`. `AnimationTests.animationSetsComplete` passes (his file has the 1.x set and every attack's clip); `strictAnimationCheckIsNotVacuous` still finds him unconverted and failing the strict check (no `idle_p2` yet).

- [ ] **Step 10: runData** — `./gradlew runData`; `git status --short` shows exactly:

```
 M src/main/java/com/celestialascent/ascendant/FirstAscendant.java
 M src/main/resources/assets/celestialascent/animations/entity/first_ascendant.animation.json
 M src/main/resources/assets/celestialascent/geo/entity/first_ascendant.geo.json
 M src/main/resources/assets/celestialascent/textures/entity/first_ascendant.png
 M src/main/resources/assets/celestialascent/textures/entity/first_ascendant_glowmask.png
 M tools/art/animkit/attacks.py
 M tools/art/animkit/clip.py
 M tools/art/animkit/contract.py
 M tools/art/bosses/validate.py
D  tools/art/bosses/first_ascendant_placeholder.py
?? src/main/java/com/celestialascent/test/AscendantLookTests.java
?? tools/art/bosses/first_ascendant.py
?? tools/art/bosses/first_ascendant_anims.py
?? tools/art/bosses/first_ascendant_mats.py
?? tools/art/bosses/preview/first_ascendant_pose_idle.png
?? tools/art/bosses/preview/first_ascendant_rest.png
```

(no generated change).

- [ ] **Step 11: Encodings check** (header).

- [ ] **Step 12: Commit**

Message file `...\scratchpad\b3a\t17\msg.txt` (UTF-8, LF):

```
B3a Task 17: the knight's model, his HD texture and a fourth stage

The First Ascendant's own model (61 cubes, 128 atlas drawn at 256): pale
plate, a gold crown with the four realm gems, the sword, the cape, the
plates B3b breaks off and its hidden wings and halo; his realm look as
toggled gem bones. animkit and validate.py learn a fourth stage; the
Void Sovereign regenerates byte-identical through them.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant/FirstAscendant.java src/main/java/com/celestialascent/test/AscendantLookTests.java src/main/resources/assets/celestialascent/animations/entity/first_ascendant.animation.json src/main/resources/assets/celestialascent/geo/entity/first_ascendant.geo.json src/main/resources/assets/celestialascent/textures/entity/first_ascendant.png src/main/resources/assets/celestialascent/textures/entity/first_ascendant_glowmask.png tools/art/animkit/attacks.py tools/art/animkit/clip.py tools/art/animkit/contract.py tools/art/bosses/validate.py tools/art/bosses/first_ascendant.py tools/art/bosses/first_ascendant_anims.py tools/art/bosses/first_ascendant_mats.py tools/art/bosses/preview/first_ascendant_pose_idle.png tools/art/bosses/preview/first_ascendant_rest.png && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t17/msg.txt` (the placeholder's deletion is staged by `git rm`).

---

### Task 18: His four realm looks in Java, and his twelve attack clips

**Spec:** §4.5. **Decisions:** E4c (one small, additive, overridable hook in `CelestialBoss`, the default unchanged; B3b extends it for stage 5), E4h (the ten keep three stages).

`CelestialBoss` gets `lookStages()` (3; his 4), `stageLoop(name, phase)` and `transitionClip(phase)`; the main controller, `fullAnimationNames()`, `animationChain()` and `sceneClipTicks()` read them. For three looks every one of them answers exactly what it answered before (`phaseVariant` stays, for the tests that pin it). His attack clips are then made to his timings with `animkit.attacks` (the lead baked in, each realm-only attack on its realm's posture at both ends). He stays unconverted until Task 19 (`fullAnimationSet()` false), so `strictAnimationCheckIsNotVacuous` still finds his file failing the strict check (no `idle_p2`).

**Files:**
- Modify: `src/main/java/com/celestialascent/boss/CelestialBoss.java` (`lookStages`, `stageLoop`, `transitionClip`; `fullAnimationNames`, `animationChain`, `registerControllers`, `sceneClipTicks`)
- Modify: `src/main/java/com/celestialascent/boss/BossTimings.java` (CRLF; javadoc only: the stages an attack runs in reach past 3)
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (`lookStages()` 4)
- Replace: `tools/art/bosses/first_ascendant_anims.py`
- Regenerated: `src/main/resources/assets/celestialascent/animations/entity/first_ascendant.animation.json`
- Test: `src/main/java/com/celestialascent/test/AscendantLookTests.java` (+1 test)

- [ ] **Step 1: The failing test**

In `AscendantLookTests.java` add the imports `com.celestialascent.boss.CelestialBoss` and `com.celestialascent.titans.Titans`, and the test:

```java
    /**
     * His four realm looks (decision E4c): a loop per realm, "phase4" for the change into the Void realm, his 2.0 set with
     * them, the fallbacks; every other boss keeps three looks and its set exactly as before.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ART)
    public static void realmLoopsAndTransitions(GameTestHelper h) {
        FirstAscendant k = (FirstAscendant) EarlierMovesTests.loaded(h, Ascendant.FIRST_ASCENDANT.get(), 3, AscensionTier.I);
        CoreTests.eq(h, 4, k.lookStages(), "four realm looks");
        CoreTests.eq(h, List.of("idle", "idle_p2", "idle_p3", "idle_p4", "idle_p4"), List.of(k.stageLoop("idle", 0), k.stageLoop("idle", 1),
                k.stageLoop("idle", 2), k.stageLoop("idle", 3), k.stageLoop("idle", 4)), "his idle per realm; stage 5 capped (B3b raises it)");
        CoreTests.eq(h, List.of("phase2", "phase3", "phase4"), List.of(k.transitionClip(1), k.transitionClip(2), k.transitionClip(3)),
                "his realm changes");
        CoreTests.eq(h, List.of("idle", "idle_p2", "idle_p3", "idle_p4", "walk", "walk_p2", "walk_p3", "walk_p4", "intro", "phase2",
                "phase3", "phase4", "death", "stagger"), k.fullAnimationNames(), "his 2.0 set");
        CoreTests.eq(h, List.of("idle_p4", "idle"), k.animationChain("idle_p4"), "the Void realm's idle falls back to idle");
        CoreTests.eq(h, List.of("walk_p4", "walk"), k.animationChain("walk_p4"), "its walk to walk");
        CoreTests.eq(h, List.of("phase4", "phase"), k.animationChain("phase4"), "its change to phase");
        CelestialBoss titan = Titans.FROST_TITAN.get().create(h.getLevel());
        CoreTests.eq(h, 3, titan.lookStages(), "every other boss: three looks");
        CoreTests.eq(h, List.of("idle", "idle_p2", "idle_p3", "walk", "walk_p2", "walk_p3", "intro", "phase2", "phase3", "death", "stagger"),
                titan.fullAnimationNames(), "the ten's set unchanged");
        CoreTests.eq(h, "idle_p3", titan.stageLoop("idle", 3), "capped at its third look, as phaseVariant");
        CoreTests.eq(h, "phase3", titan.transitionClip(3), "no fourth change for the ten");
        CoreTests.eq(h, List.of("phase4"), titan.animationChain("phase4"), "phase4 is nothing of theirs");
        k.discard();
        titan.discard();
        h.succeed();
    }
```

- [ ] **Step 2: Run it and watch it fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_art:'`
Expected: compile errors: `lookStages`, `stageLoop`, `transitionClip` do not exist.

- [ ] **Step 3: The hook in `CelestialBoss`**

In `src/main/java/com/celestialascent/boss/CelestialBoss.java`:

1. After `phaseVariant(String, int)` (:3974-3976) add:

```java
    /**
     * How many stages this boss's looks have (B3a decision E4c): one idle loop, one move loop and (after the first) one stage
     * change per look ({@link #stageLoop}, {@link #transitionClip}). 3 for every boss but the First Ascendant (his four realm
     * phases; B3b raises his to 5). The main controller, the 2.0 set, the fallbacks and the scene clip lengths read it.
     */
    public int lookStages() {
        return 3;
    }

    /**
     * A loop's name in a stage: the plain name in stage 1 (phase 0), "&lt;name&gt;_p&lt;n&gt;" in stage n, the last look's past
     * {@link #lookStages()}. With three looks exactly {@link #phaseVariant}.
     */
    public String stageLoop(String name, int phase) {
        return phase <= 0 ? name : name + "_p" + (Math.min(phase, lookStages() - 1) + 1);
    }

    /** The TRANSITION clip into stage index {@code phase} (1 up to lookStages() - 1, clamped): "phase2", "phase3", ... */
    public String transitionClip(int phase) {
        return "phase" + (Mth.clamp(phase, 1, lookStages() - 1) + 1);
    }
```

2. `fullAnimationNames()` (:3996-4000) becomes:

```java
    public final List<String> fullAnimationNames() {
        String move = moveAnimation();
        List<String> out = new java.util.ArrayList<>();
        for (int p = 0; p < lookStages(); p++) out.add(stageLoop("idle", p));
        for (int p = 0; p < lookStages(); p++) out.add(stageLoop(move, p));
        out.add("intro");
        for (int p = 1; p < lookStages(); p++) out.add(transitionClip(p));
        out.add("death");
        out.add("stagger");
        return List.copyOf(out);
    }
```

and its javadoc's first sentence becomes: "The base and scene animations of the 2.0 set, in this order: the idle of each look ("idle", "idle_p2", "idle_p3", and "idle_p4" for a fourth, {@link #lookStages()}), the move loop of each, "intro", the stage changes ("phase2", "phase3", ...), "death", "stagger"."

3. `animationChain(String)`: replace the loop and the `phase2`/`phase3` line

```java
        for (int p = 1; p <= 2; p++) {
            if (name.equals(phaseVariant("idle", p))) return List.of(name, "idle");
            if (name.equals(phaseVariant(move, p))) return List.of(name, move);
        }
        if (name.equals("intro")) return List.of(name, "idle");
        if (name.equals("phase2") || name.equals("phase3") || name.equals("stagger")
                || name.equals(BossAi.GROUNDING_PULSE.animationName())) return List.of(name, "phase");
```

by

```java
        for (int p = 1; p < lookStages(); p++) {
            if (name.equals(stageLoop("idle", p))) return List.of(name, "idle");
            if (name.equals(stageLoop(move, p))) return List.of(name, move);
            if (name.equals(transitionClip(p))) return List.of(name, "phase");
        }
        if (name.equals("intro")) return List.of(name, "idle");
        if (name.equals("stagger") || name.equals(BossAi.GROUNDING_PULSE.animationName())) return List.of(name, "phase");
```

4. `registerControllers`: replace from `String[] idleName = new String[3];` through `double[] transitionTicks = {0, ...};` (find the block by these two text anchors; both are unique) by:

```java
        int looks = lookStages();
        String[] idleName = new String[looks];
        RawAnimation[] idle = new RawAnimation[looks], move = new RawAnimation[looks], stagger = new RawAnimation[looks],
                transition = new RawAnimation[looks];
        String stag = anim("stagger");
        for (int p = 0; p < looks; p++) {
            idleName[p] = anim(stageLoop("idle", p));
            idle[p] = idleName[p] == null ? null : RawAnimation.begin().thenLoop(idleName[p]);
            String m = anim(stageLoop(moveAnimation(), p));
            move[p] = m == null ? idle[p] : RawAnimation.begin().thenLoop(m);
            stagger[p] = once(stag, idleName[p]);
        }
        RawAnimation intro = once(anim("intro"), idleName[0]);
        for (int p = 1; p < looks; p++) transition[p] = once(anim(transitionClip(p)), idleName[p]);
        String deathName = anim("death");
        RawAnimation death = deathName == null ? null : RawAnimation.begin().thenPlayAndHold(deathName);
        // The baked lengths of the clips a scene may speed up (sceneSpeed): the death, the stage changes.
        double deathTicks = sceneClipTicks(BossScene.DEATH);
        double[] transitionTicks = new double[looks];
        for (int p = 1; p < looks; p++) transitionTicks[p] = BossAnimations.length(this, animationChain(transitionClip(p)));
```

In the "main" controller's lambda `int p = Mth.clamp(phase(), 0, 2);` becomes `int p = Mth.clamp(phase(), 0, looks - 1);`; in the speed handler `transitionTicks[Mth.clamp(b.phase(), 1, 2)]` becomes `transitionTicks[Mth.clamp(b.phase(), 1, looks - 1)]`.

5. `sceneClipTicks`: `case TRANSITION -> BossAnimations.length(this, animationChain(phase() >= 2 ? "phase3" : "phase2"));` becomes `case TRANSITION -> BossAnimations.length(this, animationChain(transitionClip(phase())));` (phase 0 and 1 give "phase2", 2 and later "phase3" for three looks: as before).

6. In `src/main/java/com/celestialascent/boss/BossTimings.java` (CRLF), the class javadoc's list item "every attack: windup, active, recovery, duration, impact tick, the stages it runs in (1 to 3), its clip;" says "(1 to the boss's last stage: 3, the First Ascendant's 5)" instead of "(1 to 3)" (javadoc only).

In `FirstAscendant.java`, after `boneShown` add:

```java
    /** His four realm looks (decision E4c): idle, walk and the realm change per realm phase. B3b raises it to 5. */
    @Override
    public int lookStages() {
        return 4;
    }
```

- [ ] **Step 4: Run the batch** — `./gradlew runGameTestServer -PtestOnly='^b3a_art:'`. Expected: `All 3 required tests passed :)`. Then `-PtestOnly='anim|scene|timing'`: every animation, scene and timings test passes unchanged (`phaseVariantNames`, `strictAnimationCheckIsNotVacuous`, `sceneLengthsAreSynced` among them).

- [ ] **Step 5: Mutation check**

In `fullAnimationNames` replace both `p < lookStages()` of the loops by `p < 3`. Run `^b3a_art:`. Expected: FAIL in `realmLoopsAndTransitions` ("his 2.0 set": no `idle_p4`, `walk_p4`). Restore; rerun: 3 pass.

- [ ] **Step 6: His attack clips**

Replace `tools/art/bosses/first_ascendant_anims.py` with:

```python
"""The First Ascendant's animation set (B3a Tasks 18 and 19), authored to the gameplay timings of
ascendant/FirstAscendant.java, read from its timings file (tools/art/timings/first_ascendant.json; void_sovereign_anims.py
is the worked example this follows).

Attack keys are written in server ticks (``K``/``T``: tick 0 = the attack's first tick, impact = windup ticks);
``attack_clip`` (animkit.attacks) checks those windows against Java's and bakes the clip ``lead`` ticks earlier, so on
screen every impact lands on the server's impact tick. Every attack clip runs exactly its attack's ticks.

**A posture per realm.** Four realm phases (decision E4c; his stage index 0 to 3): Elements stands at rest, Ender holds
the blade in a forward guard, Stars carries it high with the chest lifted, Void sinks low and wide with the blade out
(``POSE``, ``posed``). Every loop starts on its realm's pose, every realm change ends on the new one, and the realm-only
attacks fade it out and back in (``stage_base``, the contract's ``ends``). The pelvis, the lean and the knees go through
animkit.rig.BodyLegs (his legs hang from "body"): the feet stay planted unless a key moves them. His head looks
(GeckoLib's head turn) in every clip but the scenes and the stagger, so the neck carries the head's motion.

Imported by first_ascendant.py (``clips()``); run that script, not this one.
"""
import math

import numpy as np

import geo_preview as gp
from animkit import attacks
from animkit import euler
from animkit import rig as rk
from animkit import timings
from animkit.clip import Clip, Track, ease
from animkit.rig import tk

NAME = "first_ascendant"
# The bones his clips spin on purpose, which animkit.euler.check spares (bosslib.spins_of): none.
SPINS = ()
TIMINGS = timings.load(NAME)
TAU = 2 * math.pi
SIDES = ((-1, "right"), (1, "left"))
_RIG = {}


def rig():
    if "rig" not in _RIG:
        from first_ascendant import build_model
        _RIG["rig"] = rk.Rig(build_model(), gp)
        _RIG["legs"] = rk.BodyLegs(_RIG["rig"])
    return _RIG["rig"]


# ------------------------------------------------------------------------------------------------ helpers

def K(*keys):
    """Tick keys -> clip keys: (tick, value[, ease])."""
    return [(tk(k[0]), k[1]) + tuple(k[2:]) for k in keys]


def T(*keys):
    """A track over tick keys (called with seconds)."""
    return Track(K(*keys))


def M(v, s):
    """A rotation authored for the right side (s = -1), mirrored for the left (s = 1)."""
    v = tuple(float(x) for x in v)
    return v if s < 0 else (v[0], -v[1], -v[2])


# The realm postures (stage index 0 to 3). hip, body: the pelvis's offset and lean (through the legs); torso, neck, arm,
# fore (the sword arm; the left one mirrored, at half), sword: rotations on top of the rest; knee: the knees out.
POSE = {
    0: dict(hip=(0, 0, 0), body=(0, 0, 0), torso=(0, 0, 0), neck=(0, 0, 0), arm=(0, 0, 0), fore=(0, 0, 0), knee=0.0),
    1: dict(hip=(0, -0.8, 0), body=(2, 0, 0), torso=(3, 0, 0), neck=(-3, 0, 0), arm=(-10, 0, 4), fore=(-24, 0, 0), knee=2.0),
    2: dict(hip=(0, -0.4, 0), body=(-1, 0, 0), torso=(-3, 0, 0), neck=(2, 0, 0), arm=(-16, 0, 6), fore=(-38, 0, 0), knee=1.0),
    3: dict(hip=(0, -1.8, 0.3), body=(4, 0, 0), torso=(6, 0, 0), neck=(-6, 0, 0), arm=(-12, 0, 10), fore=(-30, 0, 0), knee=5.0),
}


def posed(c, p, w=None):
    """Realm ``p``'s posture on clip c, weighted by w(t) (authored seconds; None: in full): the upper body here, the pelvis,
    the lean and the knees through ``legs`` (which reads ``c.poses``)."""
    w = w or (lambda t: 1.0)
    c.__dict__.setdefault("poses", []).append((p, w))
    b = POSE[p]
    c.f("torso", "rotation", lambda t, v=np.asarray(b["torso"], float): v * w(t))
    c.f("neck", "rotation", lambda t, v=np.asarray(b["neck"], float): v * w(t))
    for s, nm in SIDES:
        k = 1.0 if s < 0 else 0.5
        c.f(f"{nm}_arm", "rotation", lambda t, v=np.asarray(M(b["arm"], s), float) * k: v * w(t))
        c.f(f"{nm}_forearm", "rotation", lambda t, v=np.asarray(b["fore"], float) * k: v * w(t))


def stage_base(c):
    """A realm-only attack's posture, weighted by its stage weight (animkit.attacks)."""
    posed(c, c.stage, c.stage_w)


def legs(c, hip=None, body_rot=None, feet=None, knee_out=None, planted=None):
    """The legs' IK (BodyLegs) with the clip's realm postures (``posed``) added to the pelvis, the lean and the knees."""
    rig()
    zero = lambda t: (0.0, 0.0, 0.0)
    hip0, body0, knee0 = hip or zero, body_rot or zero, knee_out or (lambda t: 0.0)
    poses = lambda: getattr(c, "poses", [])

    def add(t, key):
        return sum((np.asarray(POSE[p][key], float) * w(t) for p, w in poses()), np.zeros(3))
    return _RIG["legs"].apply(c, lambda t: np.asarray(hip0(t), float) + add(t, "hip"),
                              lambda t: np.asarray(body0(t), float) + add(t, "body"), feet,
                              lambda t: knee0(t) + sum(POSE[p]["knee"] * w(t) for p, w in poses()),
                              continuous=True, planted=planted)


def finish(c, ends="both"):
    """Last in every clip: the solved leg rotations settle onto the triples the clip's neighbours start from (animkit.euler:
    "both", "end" for the intro, "start" for the held death)."""
    euler.settle(c, ends)
    return c


# The timing contract of every attack clip lives in animkit.attacks.
ATTACKS = attacks.Attacks(TIMINGS, stage_base=lambda c: stage_base(c))
attack_clip = ATTACKS.clip


def attack(attack_id, windows, keys, hip=None, body=None, ends=None):
    """An attack clip: ``keys`` {bone: tick keys of its rotation}, the pelvis's offset and lean (tick keys) through the
    legs; every key starts and ends at 0 (the realm posture, added by stage_base, is the base)."""
    c = attack_clip(attack_id, *windows, ends=ends)
    for bone, ks in keys.items():
        c.rot(bone, K(*ks))
    legs(c, hip=T(*hip) if hip else None, body_rot=T(*body) if body else None)
    return finish(c)


Z = (0, 0, 0)

# ------------------------------------------------------------------------------------------------ the base kit (Task 18)


def anim_crown_combo():
    """Three strikes of the crown combo, at its impacts 14, 24 and 34 (FirstAscendant.STRIKE_EVERY 10): down to his left,
    down to his right, then straight down; the torso turns into each."""
    return attack("crown_combo", (14, 22, 12), {
        "right_arm": [(0, Z), (10, (-150, 0, 20)), (14, (-40, 0, -30), "snap"), (19, (-130, 0, 30)), (24, (-40, 0, 30), "snap"),
                      (29, (-170, 0, 0)), (34, (-55, 0, 0), "snap"), (38, (-55, 0, 0)), (48, Z)],
        "sword": [(0, Z), (29, Z), (34, (-35, 0, 0), "snap"), (38, (-35, 0, 0)), (48, Z)],
        "right_forearm": [(0, Z), (10, (-30, 0, 0)), (14, Z), (19, (-30, 0, 0)), (24, Z), (29, (-20, 0, 0)), (34, Z), (48, Z)],
        "torso": [(0, Z), (10, (0, 18, 0)), (14, (6, -16, 0)), (19, (0, 12, 0)), (24, (6, 14, 0)), (29, (-4, 0, 0)),
                  (34, (12, 0, 0)), (38, (12, 0, 0)), (48, Z)],
        "neck": [(0, Z), (14, (-4, 0, 0)), (34, (-8, 0, 0)), (48, Z)],
    }, hip=[(0, Z), (12, (0, -0.6, 0)), (34, (0, -1.2, -0.6)), (40, (0, -1.2, -0.6)), (48, Z)])


def anim_ascendant_lunge():
    """He draws back low, then drives the blade through on the impact (16) as he dashes; held, then recovered."""
    return attack("ascendant_lunge", (16, 6, 14), {
        "right_arm": [(0, Z), (12, (30, 0, 15)), (16, (-90, 0, 0), "snap"), (22, (-90, 0, 0)), (36, Z)],
        "right_forearm": [(0, Z), (12, (-60, 0, 0)), (16, Z, "snap"), (36, Z)],
        "left_arm": [(0, Z), (12, (-30, 0, -10)), (16, (25, 0, -8)), (22, (25, 0, -8)), (36, Z)],
        "torso": [(0, Z), (12, (8, 20, 0)), (16, (14, -10, 0), "snap"), (22, (14, -10, 0)), (36, Z)],
        "neck": [(0, Z), (12, (-6, -10, 0)), (16, (-12, 6, 0)), (22, (-12, 6, 0)), (36, Z)],
    }, hip=[(0, Z), (12, (0, -2.0, 1.2)), (16, (0, -1.4, -1.5), "snap"), (22, (0, -1.4, -1.5)), (36, Z)],
        body=[(0, Z), (12, (6, 0, 0)), (16, (10, 0, 0)), (22, (10, 0, 0)), (36, Z)])


def anim_verdict():
    """The leap and the slam: both hands take the hilt overhead as he crouches, he rises, and the blade comes down on the
    impact (22); the ring goes out from it."""
    return attack("verdict", (22, 4, 18), {
        "right_arm": [(0, Z), (10, (-165, 0, 10)), (18, (-175, 0, 0)), (22, (-60, 0, 0), "snap"), (30, (-60, 0, 0)), (44, Z)],
        "left_arm": [(0, Z), (10, (-160, 0, -12)), (18, (-170, 0, 0)), (22, (-62, 0, 8), "snap"), (30, (-62, 0, 8)), (44, Z)],
        "sword": [(0, Z), (18, Z), (22, (-45, 0, 0), "snap"), (30, (-45, 0, 0)), (44, Z)],
        "right_forearm": [(0, Z), (10, (-20, 0, 0)), (22, Z), (44, Z)],
        "torso": [(0, Z), (10, (-8, 0, 0)), (18, (-12, 0, 0)), (22, (24, 0, 0), "snap"), (30, (24, 0, 0)), (44, Z)],
        "neck": [(0, Z), (18, (6, 0, 0)), (22, (-14, 0, 0)), (30, (-14, 0, 0)), (44, Z)],
    }, hip=[(0, Z), (10, (0, -2.6, 0)), (17, (0, 1.6, 0)), (22, (0, -3.0, -1.0), "snap"), (30, (0, -3.0, -1.0)), (44, Z)])


def anim_riposte_stance():
    """The riposte: the blade upright before him through the whole window (8 to 38), then the counter's flick."""
    keys = {
        "right_arm": [(0, Z), (8, (-60, 0, -25)), (38, (-62, 0, -25)), (41, (-110, 0, -40), "snap"), (44, (-90, 0, -30)), (50, Z)],
        "right_forearm": [(0, Z), (8, (-50, 0, 0)), (38, (-50, 0, 0)), (41, (-10, 0, 0), "snap"), (50, Z)],
        "left_arm": [(0, Z), (8, (-40, 0, 20)), (38, (-40, 0, 20)), (44, (-20, 0, 10)), (50, Z)],
        "torso": [(0, Z), (8, (0, -12, 0)), (38, (0, -12, 0)), (41, (6, 18, 0), "snap"), (50, Z)],
        "neck": [(0, Z), (8, (-4, 10, 0)), (38, (-4, 10, 0)), (41, (-4, -6, 0)), (50, Z)],
    }
    return attack("riposte_stance", (8, 30, 12), keys, hip=[(0, Z), (8, (0, -1.5, 0.5)), (38, (0, -1.5, 0.5)), (50, Z)])


# ------------------------------------------------------------------------------------------------ the realms' moves (Task 18)


def anim_elemental_cascade():
    """Elements (stage 1 only): the blade raised high, then driven into the floor on the impact (20) and held there while
    the circles cascade outward (to 46)."""
    return attack("elemental_cascade", (20, 26, 12), {
        "right_arm": [(0, Z), (16, (-170, 0, 0)), (20, (-20, 0, 0), "snap"), (46, (-22, 0, 0)), (58, Z)],
        "right_forearm": [(0, Z), (16, (-20, 0, 0)), (20, (-10, 0, 0)), (46, (-10, 0, 0)), (58, Z)],
        "left_arm": [(0, Z), (16, (-150, 0, -10)), (20, (-25, 0, 6), "snap"), (46, (-25, 0, 6)), (58, Z)],
        "torso": [(0, Z), (16, (-10, 0, 0)), (20, (22, 0, 0), "snap"), (46, (20, 0, 0)), (58, Z)],
        "neck": [(0, Z), (20, (-12, 0, 0)), (46, (-12, 0, 0)), (58, Z)],
    }, hip=[(0, Z), (16, (0, 0.6, 0)), (20, (0, -2.4, -0.8), "snap"), (46, (0, -2.4, -0.8)), (58, Z)])


def anim_elemental_wave():
    """Elements (stage 1 only): a wide sweep from his right to his left on the impact (18), the wave rolling out of it."""
    return attack("elemental_wave", (18, 6, 14), {
        "right_arm": [(0, Z), (14, (-80, 0, 70)), (18, (-80, 0, -40), "snap"), (24, (-80, 0, -40)), (38, Z)],
        "right_forearm": [(0, Z), (14, (-30, 0, 0)), (18, Z), (38, Z)],
        "torso": [(0, Z), (14, (0, -30, 0)), (18, (6, 30, 0), "snap"), (24, (6, 30, 0)), (38, Z)],
        "neck": [(0, Z), (14, (0, 16, 0)), (18, (0, -14, 0)), (24, (0, -14, 0)), (38, Z)],
    }, hip=[(0, Z), (14, (0, -1.2, 0)), (18, (0, -1.6, -0.6)), (24, (0, -1.6, -0.6)), (38, Z)],
        body=[(0, Z), (14, (0, -10, 0)), (18, (0, 10, 0), "snap"), (24, (0, 10, 0)), (38, Z)])


def anim_blink_chain():
    """Ender (stage 2 only): three blinks, each a low dash-cut on its impact (24, 30, 36), alternating sides."""
    return attack("blink_chain", (24, 14, 16), {
        "right_arm": [(0, Z), (20, (-40, 0, 40)), (24, (-70, 0, -40), "snap"), (27, (-60, 0, 40)), (30, (-80, 0, -35), "snap"),
                      (33, (-150, 0, 10)), (36, (-30, 0, 0), "snap"), (40, (-30, 0, 0)), (54, Z)],
        "right_forearm": [(0, Z), (20, (-40, 0, 0)), (24, Z), (27, (-30, 0, 0)), (30, Z), (33, (-20, 0, 0)), (36, Z), (54, Z)],
        "torso": [(0, Z), (20, (10, -20, 0)), (24, (12, 22, 0), "snap"), (27, (10, -18, 0)), (30, (12, 20, 0), "snap"),
                  (36, (18, 0, 0), "snap"), (40, (18, 0, 0)), (54, Z)],
        "neck": [(0, Z), (20, (-8, 8, 0)), (36, (-12, 0, 0)), (54, Z)],
    }, hip=[(0, Z), (20, (0, -2.2, 0.6)), (36, (0, -2.6, -0.8)), (40, (0, -2.6, -0.8)), (54, Z)], ends=(10, 44))


def anim_imperial_lance():
    """Ender (stage 2 only): the blade levelled like a lance, a thrust on each pulse (18, 30, 42)."""
    keys = {"right_arm": [(0, Z), (14, (-70, 0, 0))], "right_forearm": [(0, Z), (14, (-50, 0, 0))],
            "torso": [(0, Z), (14, (4, 14, 0))]}
    for k, at in enumerate((18, 30, 42)):
        keys["right_arm"] += [(at, (-92, 0, 0), "snap"), (at + 6, (-75, 0, 0))]
        keys["right_forearm"] += [(at, (-4, 0, 0), "snap"), (at + 6, (-40, 0, 0))]
        keys["torso"] += [(at, (10, -8, 0), "snap"), (at + 6, (4, 12, 0))]
    keys["right_arm"].append((56, Z))
    keys["right_forearm"].append((56, Z))
    keys["torso"].append((56, Z))
    keys["left_arm"] = [(0, Z), (14, (-20, 0, -14)), (44, (-20, 0, -14)), (56, Z)]
    return attack("imperial_lance", (18, 26, 12), keys,
                  hip=[(0, Z), (14, (0, -1.4, 0.8)), (44, (0, -1.4, 0.8)), (56, Z)], ends=(8, 48))


def anim_starfall():
    """Stars (stage 3 only): the blade raised to the sky through the whole fall, a pulse on each wave (16, 30, 44)."""
    keys = {"right_arm": [(0, Z), (12, (-172, 0, 4))], "left_arm": [(0, Z), (12, (-60, 0, -30))],
            "torso": [(0, Z), (12, (-10, 0, 0))], "neck": [(0, Z), (12, (10, 0, 0))]}
    for at in (16, 30, 44):
        keys["right_arm"] += [(at, (-178, 0, 0), "snap"), (at + 6, (-170, 0, 4))]
        keys["torso"] += [(at, (-14, 0, 0), "snap"), (at + 6, (-10, 0, 0))]
    keys["right_arm"].append((58, Z))
    keys["torso"].append((58, Z))
    keys["left_arm"] += [(46, (-60, 0, -30)), (58, Z)]
    keys["neck"] += [(46, (10, 0, 0)), (58, Z)]
    return attack("starfall", (16, 30, 12), keys, hip=[(0, Z), (12, (0, 0.4, 0)), (46, (0, 0.4, 0)), (58, Z)], ends=(8, 50))


def anim_star_crescent():
    """Stars (stage 3 only): a crescent thrown out with a backhand sweep on the impact (16) and caught as it returns
    (32)."""
    return attack("star_crescent", (16, 18, 12), {
        "right_arm": [(0, Z), (12, (-90, 0, -50)), (16, (-90, 0, 60), "snap"), (22, (-70, 0, 40)), (30, (-80, 0, 20)),
                      (32, (-95, 0, 0), "snap"), (34, (-95, 0, 0)), (46, Z)],
        "right_forearm": [(0, Z), (12, (-40, 0, 0)), (16, Z), (32, (-20, 0, 0)), (46, Z)],
        "torso": [(0, Z), (12, (0, 26, 0)), (16, (4, -28, 0), "snap"), (30, (2, -6, 0)), (32, (6, 6, 0)), (46, Z)],
        "neck": [(0, Z), (12, (0, -12, 0)), (16, (0, 12, 0)), (46, Z)],
    }, hip=[(0, Z), (12, (0, -1.0, 0)), (34, (0, -1.0, 0)), (46, Z)], ends=(6, 38))


def anim_void_grasp():
    """Void (stage 4 only): the left hand reaches out and hauls (12 to 52) while the blade is drawn back, then the slash
    on the pull's end (52)."""
    return attack("void_grasp", (12, 42, 14), {
        "left_arm": [(0, Z), (10, (-95, 0, -8)), (12, (-100, 0, -8), "snap"), (48, (-60, 0, -20)), (52, (-20, 0, -10)), (68, Z)],
        "left_forearm": [(0, Z), (12, (-10, 0, 0)), (48, (-50, 0, 0)), (52, (-30, 0, 0)), (68, Z)],
        "right_arm": [(0, Z), (12, (30, 0, 30)), (48, (35, 0, 35)), (52, (-80, 0, -40), "snap"), (56, (-80, 0, -40)), (68, Z)],
        "right_forearm": [(0, Z), (12, (-50, 0, 0)), (48, (-55, 0, 0)), (52, Z, "snap"), (68, Z)],
        "torso": [(0, Z), (12, (4, -16, 0)), (48, (8, -22, 0)), (52, (10, 24, 0), "snap"), (56, (10, 24, 0)), (68, Z)],
        "neck": [(0, Z), (12, (-6, 12, 0)), (52, (-8, -10, 0)), (68, Z)],
    }, hip=[(0, Z), (12, (0, -1.6, 0.4)), (48, (0, -2.4, 1.0)), (52, (0, -2.0, -0.6), "snap"), (56, (0, -2.0, -0.6)),
           (68, Z)], ends=(6, 58))


def anim_void_rift():
    """Void (stage 4 only): an overhead cleave on the impact (20) that tears the rift open along the floor."""
    return attack("void_rift", (20, 4, 16), {
        "right_arm": [(0, Z), (16, (-175, 0, 0)), (20, (-55, 0, 0), "snap"), (26, (-55, 0, 0)), (40, Z)],
        "left_arm": [(0, Z), (16, (-170, 0, 0)), (20, (-58, 0, 6), "snap"), (26, (-58, 0, 6)), (40, Z)],
        "sword": [(0, Z), (16, Z), (20, (-45, 0, 0), "snap"), (26, (-45, 0, 0)), (40, Z)],
        "torso": [(0, Z), (16, (-12, 0, 0)), (20, (26, 0, 0), "snap"), (26, (26, 0, 0)), (40, Z)],
        "neck": [(0, Z), (16, (8, 0, 0)), (20, (-14, 0, 0)), (40, Z)],
    }, hip=[(0, Z), (16, (0, 0.8, 0)), (20, (0, -2.8, -0.8), "snap"), (26, (0, -2.8, -0.8)), (40, Z)], ends=(10, 30))


ATTACK_CLIPS = (anim_crown_combo, anim_ascendant_lunge, anim_verdict, anim_riposte_stance, anim_elemental_cascade,
                anim_elemental_wave, anim_blink_chain, anim_imperial_lance, anim_starfall, anim_star_crescent,
                anim_void_grasp, anim_void_rift)


# ------------------------------------------------------------------------------------------------ the 1.x clips kept


def anim_phase_legacy():
    """The 1.x "phase" (every fallback chain's last resort, and the grounding pulse's): both arms raised and lowered."""
    c = Clip("phase", 3.5)
    for s, nm in SIDES:
        c.rot(f"{nm}_arm", [(0.0, Z), (1.0, M((-160, 0, 10), s)), (2.5, M((-160, 0, 10), s)), (3.5, Z)])
    return c


def legacy_base():
    """Until Task 19: the 1.x idle, walk and death the placeholder had."""
    idle = Clip("idle", 2.0, loop=True).pos("body", [(0.0, Z), (1.0, (0, -0.3, 0)), (2.0, Z)])
    walk = Clip("walk", 1.0, loop=True)
    for bone, a in (("right_leg", 25), ("left_leg", -25), ("right_arm", -20), ("left_arm", 20)):
        walk.rot(bone, [(0.0, (a, 0, 0)), (0.5, (-a, 0, 0)), (1.0, (a, 0, 0))])
    death = Clip("death", 7.0, loop="hold")
    death.rot("body", [(0.0, Z), (3.0, (25, 0, 0)), (7.0, (25, 0, 0))])
    return [idle, walk, death]


def clips():
    """Until Task 19: the 1.x idle, walk, death and "phase", and the twelve attacks made to his timings."""
    return legacy_base() + [anim_phase_legacy()] + [f() for f in ATTACK_CLIPS]
```

Run, from `tools/art/bosses`: `python first_ascendant.py`
Expected: `first_ascendant: 61 cubes, texture 128x128 (png 256x256)` and `validate ok: 35 bones; [...]` with the same 16 clip names as in Task 17. Only the animation file changes (`git status --short src/main/resources` shows ` M .../animations/entity/first_ascendant.animation.json` alone): the geo, the texture and the glowmask are rewritten byte-identically. Each attack clip in the file now carries `"celestialascent:lead": [2, ...]`: the lead his timings name while he is unconverted (`CelestialBoss.LEGACY_ATTACK_BLEND`, the 1.x attack blend). Task 19 rebakes them with `[4, ...]` once `fullAnimationSet()` is true and his timings are rewritten (Step 3).

If `attack_clip` raises "the clip is authored for a+b+c, Java has ...", an attack's windows changed since Tasks 10 to 14: stop and report (the clip keys are written for the windows in the header's damage and timing tables).

- [ ] **Step 7: The full suite** — `./gradlew runGameTestServer`. Expected: `All 1758 required tests passed :)`.

- [ ] **Step 8: runData** — `git status --short` after `./gradlew runData`:

```
 M src/main/java/com/celestialascent/ascendant/FirstAscendant.java
 M src/main/java/com/celestialascent/boss/BossTimings.java
 M src/main/java/com/celestialascent/boss/CelestialBoss.java
 M src/main/java/com/celestialascent/test/AscendantLookTests.java
 M src/main/resources/assets/celestialascent/animations/entity/first_ascendant.animation.json
 M tools/art/bosses/first_ascendant_anims.py
```

- [ ] **Step 9: Encodings check** (header).

- [ ] **Step 10: Commit**

Message file `...\scratchpad\b3a\t18\msg.txt` (UTF-8, LF):

```
B3a Task 18: four realm looks and the knight's attack clips

CelestialBoss.lookStages, stageLoop and transitionClip drive the main
controller, the 2.0 set, the fallbacks and the scene clip lengths; 3
for the ten (unchanged), 4 for the First Ascendant. His twelve attack
clips made to his timings with the lead, each realm move on its
realm's posture at both ends.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant/FirstAscendant.java src/main/java/com/celestialascent/boss/CelestialBoss.java src/main/java/com/celestialascent/boss/BossTimings.java src/main/java/com/celestialascent/test/AscendantLookTests.java src/main/resources/assets/celestialascent/animations/entity/first_ascendant.animation.json tools/art/bosses/first_ascendant_anims.py && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t18/msg.txt`

---

### Task 19: His loops and scenes, and the conversion

**Spec:** §4.5. **Decisions:** E4c (idle and walk per realm phase), E4h (`validate.py` checks him with four stages).

The four idles and walks, the intro, the three realm changes, the death and the stagger join his file; `fullAnimationSet()` turns true, so `AnimationTests` requires his whole 2.0 set strictly, the export checks every attack clip's lead, and `validate.py` checks him against his timings (his SPEC entry). His timings gain the walk points (`exportWalk`), which his walks are strided by.

**Files:**
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (`fullAnimationSet`, `exportTimings`)
- Modify: `tools/art/bosses/first_ascendant_anims.py` (loops, scenes, `clips()`), `tools/art/bosses/validate.py` (his SPEC entry)
- Regenerated: `tools/art/timings/first_ascendant.json`, `src/main/resources/assets/celestialascent/animations/entity/first_ascendant.animation.json`, `tools/art/bosses/preview/first_ascendant_pose_idle.png`
- Test: `src/main/java/com/celestialascent/test/AscendantLookTests.java` (+1 test)

- [ ] **Step 1: The failing test**

In `AscendantLookTests.java` add the imports `com.celestialascent.boss.BossAttack`, `com.celestialascent.boss.BossClips` and `java.util.Map`, and:

```java
    /** Converted: his file has every clip of his 2.0 set, the 1.x "phase", and each attack's own clip as long as its attack. */
    @GameTest(template = CoreTests.FLOOR, batch = ART)
    public static void everyClipOfHisSetIsThere(GameTestHelper h) {
        FirstAscendant k = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        h.assertTrue(k.fullAnimationSet(), "converted (the full 2.0 set)");
        Map<String, Float> clips = BossClips.read("first_ascendant");
        List<String> missing = new ArrayList<>();
        for (String n : k.fullAnimationNames()) if (!clips.containsKey(n)) missing.add(n);
        if (!clips.containsKey("phase")) missing.add("phase");
        for (BossAttack a : k.moveset()) {
            Float ticks = clips.get("attack." + a.id);
            if (ticks == null || Math.round(ticks) != a.duration()) missing.add("attack." + a.id + " (" + ticks + " for " + a.duration() + ")");
        }
        CoreTests.eq(h, List.of(), missing, "his clips");
        CoreTests.eq(h, 12, k.moveset().size(), "his twelve attacks");
        k.discard();
        h.succeed();
    }
```

- [ ] **Step 2: Run it and watch it fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_art:'`
Expected: FAIL in `everyClipOfHisSetIsThere`: "converted (the full 2.0 set)".

- [ ] **Step 3: Converted, with his walk points**

In `FirstAscendant.java`, after `lookStages()`:

```java
    /** His full 2.0 set (Task 19): the four realms' loops, the scenes, an own clip per attack. */
    @Override
    public boolean fullAnimationSet() {
        return true;
    }

    /** His walk's points for the timings file (walk_speed per stage, stage_size), which his walk clips are strided by. */
    @Override
    protected void exportTimings(BossTimings.Extras x) {
        exportWalk(x);
    }
```

(import `com.celestialascent.boss.BossTimings` if `FirstAscendant` lacks it; `exportWalk` calls his own `exportStageSize`, all three sizes 1.0 since Task 6.)

Run: `./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'`
Expected: `tools/art/timings/first_ascendant.json` rewritten with `"fullAnimationSet": true` and the point `"walk_speed": [50.3555947136564, 50.3555947136564, 50.3555947136564]` (his movement speed is the Void Sovereign's, 0.27); `git status --short tools/art/timings` shows only that file.

- [ ] **Step 4: His loops and scenes**

In `tools/art/bosses/first_ascendant_anims.py`:

1. Delete the whole function `legacy_base()` (its docstring says "Until Task 19").
2. Replace the last function, `clips()`, by:

```python
# ------------------------------------------------------------------------------------------------ loops (Task 19)

IDLE_NAMES = ("idle", "idle_p2", "idle_p3", "idle_p4")
WALK_NAMES = ("walk", "walk_p2", "walk_p3", "walk_p4")
IDLE_SECONDS = (4.0, 3.6, 3.2, 2.8)
# Each realm's walk cycle (whole ticks): two steps, short enough for his legs at his ground speed.
WALK_SECONDS = (0.6, 0.6, 0.65, 0.6)
LEAD_SWING, CLOSE_SWING = (0.0, 0.4), (0.5, 0.9)


def anim_idle_p(p):
    """A stand loop on realm ``p``'s posture: one slow breath (Elements), a watchful guard (Ender), the blade high and the
    chest lifted (Stars), a low, restless crouch (Void). Every channel is 0 at both ends on top of the posture."""
    L = IDLE_SECONDS[p]
    c = Clip(IDLE_NAMES[p], L, loop=True)
    posed(c, p)
    w = lambda t, h=1, ph=0.0: math.sin(TAU * h * t / L + ph) - math.sin(ph)
    breath = lambda t: (1 - math.cos(TAU * t / L)) / 2
    amp = (1.0, 1.2, 1.1, 1.5)[p]
    legs(c, hip=lambda t: (0.0, 0.0, 0.2 * amp * breath(t)), body_rot=lambda t: (0.6 * amp * breath(t), 0.6 * w(t, 1, 0.5), 0))
    c.f("torso", "rotation", lambda t: (1.2 * amp * w(t), 0.8 * w(t, 1, 1.3), 0))
    c.f("torso", "position", lambda t: (0, 0.3 * breath(t), 0))
    c.f("neck", "rotation", lambda t: (-1.0 * w(t, 1, 0.5), 1.5 * w(t, 1, 2.0), 0))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((1.5 * amp * w(t, 1, 0.6 + 0.4 * s), 0, 1.2 * breath(t)), s))
        c.f(f"{nm}_forearm", "rotation", lambda t, s=s: (-1.5 * amp * breath(t), 0, 0))
    c.f("cape", "rotation", lambda t: (1.5 * w(t, 1, 0.3), 0, 0.8 * w(t, 1, 1.1)))
    c.f("cape_low", "rotation", lambda t: (2.0 * w(t, 1, 1.2), 0, 0))
    return finish(c)


def step_close(u, vH, lift, swing):
    """One foot's path over half a walk loop (u from 0 to 1): planted, sliding back at the ground speed (``vH`` pixels a
    half loop), but through its ``swing`` (u from, to), in which it lifts and steps to where it lands; under the hips again
    at u = 1. Returns (z, y, pitch). (void_sovereign_anims.step_close.)"""
    a, b = swing
    land = -vH * (1 - b)
    if u <= a:
        return vH * u, 0.0, 0.0
    if u >= b:
        return land + vH * (u - b), 0.0, 0.0
    g = (u - a) / (b - a)
    e = g * g * (3 - 2 * g)
    z = vH * a + (land - vH * a) * e
    y = lift * math.sin(math.pi * g) ** 0.8
    pitch = 14 * math.sin(math.pi * min(1, g * 1.6)) * (1 - g) - 7 * math.sin(math.pi * g) * g
    return z, y, pitch


def anim_walk_p(p):
    """A walk loop on realm ``p``'s posture: a measured step-and-close (the right leads in the first half, the left in the
    second), the feet on IK paths (planted feet slide back at his ground speed, held in the bake: ``planted``), the hips
    dipping as the feet spread, the free arm swinging, the cape trailing. The ground passes ``vH`` in a half loop
    (rig.stride at the stage's walk_speed and stage_size, the timings' points; stage index 3 uses stage 3's)."""
    L = WALK_SECONDS[p]
    rig()   # _RIG["legs"] is read below (pivoted), before legs() would set it up
    H = L / 2
    q = min(p, 2)
    vH = 2 * rk.stride(TIMINGS.point("walk_speed")[q], TIMINGS.point("stage_size")[q], 1.0, H)
    lift = (2.6, 2.6, 2.8, 2.4)[p]
    c = Clip(WALK_NAMES[p], L, loop=True)
    posed(c, p)
    half = lambda t: (int(t // H) % 2, (t - (t // H) * H) / H)
    stepping = lambda t: math.sin(math.pi * half(t)[1]) ** 2

    def feet(t):
        k, u = half(t)
        lead, close = ("right", "left") if k == 0 else ("left", "right")
        out = {}
        for nm, swing, ll in ((lead, LEAD_SWING, lift), (close, CLOSE_SWING, 0.8 * lift)):
            z, y, pt = step_close(u, vH, ll, swing)
            out[nm] = ((0.0, y, z), (pt, 0, 0))
        return out
    dip = (3.4, 3.4, 3.4, 3.6)[p]
    side = lambda t: math.sin(TAU * t / L)
    weight = lambda t: math.sin(TAU * half(t)[1]) * (1 if half(t)[0] == 0 else -1)
    legs(c, hip=lambda t: (0.4 * weight(t), -dip * math.sin(math.pi * half(t)[1]) ** 1.5, 0.0),
         body_rot=lambda t: (1.5 * stepping(t), -4 * side(t), 1.0 * weight(t)),
         feet=_RIG["legs"].pivoted(feet), knee_out=lambda t: (0.0, 1.0, 0.5, 3.0)[p] * stepping(t), planted=rk.PLANTED_DRIFT)
    c.f("torso", "rotation", lambda t: (1.5 * stepping(t), 5 * side(t), 0))
    c.f("neck", "rotation", lambda t: (-1.0 * stepping(t), -3 * side(t), 0))
    c.f("left_arm", "rotation", lambda t: M((-14 * math.sin(TAU * t / L), 0, 2 * stepping(t)), 1))
    c.f("right_arm", "rotation", lambda t: (4 * math.sin(TAU * t / L), 0, 0))     # the sword arm steadier
    c.f("cape", "rotation", lambda t: (10 + 4 * stepping(t), 0, 0))
    c.f("cape_low", "rotation", lambda t: (3 * (math.cos(2 * TAU * t / L - 1.4) - math.cos(-1.4)), 0, 0))
    return finish(c)


# ------------------------------------------------------------------------------------------------ scenes (Task 19)


def ramp(a, b, e="io"):
    """0 before tick a, eased to 1 at tick b, 1 after (authored seconds in)."""
    return lambda t: 0.0 if t <= tk(a) else 1.0 if t >= tk(b) else ease(e, (t - tk(a)) / tk(b - a))


def anim_intro():
    """The intro (120 ticks, the timings' cinematic intro): he stands bowed over his blade, rises (to 50), raises it in
    salute (70 to 90) and lowers it to his Elements posture by the end."""
    c = Clip("intro", tk(TIMINGS.scene("intro", "cinematic")))
    rise = ramp(10, 50)
    c.rot("torso", K((0, (28, 0, 0)), (10, (28, 0, 0)), (50, Z), (120, Z)))
    c.rot("neck", K((0, (20, 0, 0)), (10, (20, 0, 0)), (50, Z), (120, Z)))
    c.rot("head", K((0, (12, 0, 0)), (40, (12, 0, 0)), (56, Z), (120, Z)))
    c.rot("right_arm", K((0, (-40, 0, 0)), (50, (-20, 0, 0)), (70, (-150, 0, 10)), (90, (-150, 0, 10)), (110, Z), (120, Z)))
    c.rot("right_forearm", K((0, (-40, 0, 0)), (50, (-20, 0, 0)), (70, (-30, 0, 0)), (90, (-30, 0, 0)), (110, Z)))
    c.rot("left_arm", K((0, (-36, 0, -16)), (50, (-10, 0, -6)), (70, (-10, 0, -6)), (110, Z)))
    legs(c, hip=lambda t: (0.0, -4.0 * (1 - rise(t)), 0.8 * (1 - rise(t))), body_rot=lambda t: (8 * (1 - rise(t)), 0, 0))
    return finish(c, "end")


def anim_phase_p(p):
    """A realm change into stage index ``p`` (70 ticks, the timings' cinematic transition): the blade raised to the sky on
    the surge (16), the old posture out and the new one in, ending on the new realm's posture."""
    c = Clip(f"phase{p + 1}", tk(TIMINGS.scene("transition", "cinematic")))
    out, into = ramp(4, 30), ramp(30, 64)
    posed(c, p - 1, lambda t: 1 - out(t))
    posed(c, p, into)
    c.rot("right_arm", K((0, Z), (12, (-170, 0, 6)), (16, (-178, 0, 0), "snap"), (40, (-174, 0, 4)), (64, Z), (70, Z)))
    c.rot("left_arm", K((0, Z), (12, (-40, 0, -40)), (40, (-40, 0, -40)), (64, Z), (70, Z)))
    c.rot("torso", K((0, Z), (12, (-10, 0, 0)), (16, (-14, 0, 0)), (40, (-10, 0, 0)), (64, Z), (70, Z)))
    c.rot("head", K((0, Z), (16, (-12, 0, 0)), (40, (-12, 0, 0)), (60, Z), (70, Z)))
    legs(c, hip=T((0, Z), (12, (0, -1.2, 0)), (16, (0, 0.4, 0)), (40, (0, 0.4, 0)), (64, Z), (70, Z)))
    return finish(c)


def anim_death():
    """The death (140 ticks, held): staggered by the blow, he sinks to his knees (to 70), the blade slips from his hand to
    the floor (84), he bows over his knees and is still."""
    c = Clip("death", tk(TIMINGS.scene("death", "cinematic")), loop="hold")
    sink = ramp(10, 70)
    c.rot("torso", K((0, Z), (6, (-10, 0, 0)), (30, (12, 0, 0)), (90, (30, 0, 0)), (140, (34, 0, 0))))
    c.rot("neck", K((0, Z), (6, (8, 0, 0)), (90, (20, 0, 0)), (140, (24, 0, 0))))
    c.rot("head", K((0, Z), (90, (14, 0, 0)), (140, (16, 0, 0))))
    c.rot("right_arm", K((0, Z), (6, (20, 0, 20)), (60, (-20, 0, 8)), (84, (-10, 0, 6)), (140, (-8, 0, 6))))
    c.rot("left_arm", K((0, Z), (6, (14, 0, -14)), (60, (-24, 0, -6)), (140, (-26, 0, -6))))
    c.rot("sword", K((0, Z), (80, Z), (84, (0, 0, -70), "in"), (140, (0, 0, -70))))
    legs(c, hip=lambda t: (0.0, -8.0 * sink(t), 1.5 * sink(t)), body_rot=lambda t: (10 * sink(t), 0, 0))
    return finish(c, "start")


def anim_stagger():
    """The stagger (50 ticks): rocked back by the break, the blade swinging wide, he steadies and is ready by 50."""
    c = Clip("stagger", tk(TIMINGS.scene("stagger")))
    c.rot("torso", K((0, Z), (4, (-16, 8, 0), "snap"), (14, (-12, 6, 0)), (30, (6, 0, 0)), (50, Z)))
    c.rot("head", K((0, Z), (4, (-10, 0, 0)), (24, (6, 0, 0)), (50, Z)))
    c.rot("right_arm", K((0, Z), (4, (20, 0, 50), "snap"), (20, (10, 0, 30)), (40, Z), (50, Z)))
    c.rot("left_arm", K((0, Z), (4, (-30, 0, -40), "snap"), (20, (-10, 0, -20)), (40, Z), (50, Z)))
    legs(c, hip=T((0, Z), (4, (0, -2.4, 1.2), "snap"), (20, (0, -2.0, 0.8)), (40, Z), (50, Z)))
    return finish(c)


def clips():
    """The 2.0 set (Task 19): the four realms' loops, the scenes, the twelve attacks, and the 1.x "phase"."""
    return ([anim_idle_p(p) for p in range(4)] + [anim_walk_p(p) for p in range(4)]
            + [anim_intro()] + [anim_phase_p(p) for p in (1, 2, 3)] + [anim_death(), anim_stagger(), anim_phase_legacy()]
            + [f() for f in ATTACK_CLIPS])
```

Run, from `tools/art/bosses`: `python first_ascendant.py --preview`
Expected:

```
first_ascendant: 61 cubes, texture 128x128 (png 256x256)
validate ok: 35 bones; ['attack.ascendant_lunge', 'attack.blink_chain', 'attack.crown_combo', 'attack.elemental_cascade', 'attack.elemental_wave', 'attack.imperial_lance', 'attack.riposte_stance', 'attack.star_crescent', 'attack.starfall', 'attack.verdict', 'attack.void_grasp', 'attack.void_rift', 'death', 'idle', 'idle_p2', 'idle_p3', 'idle_p4', 'intro', 'phase', 'phase2', 'phase3', 'phase4', 'stagger', 'walk', 'walk_p2', 'walk_p3', 'walk_p4']
```

The export now writes the compact 2.0 form and refuses any attack clip without its lead (`animkit.attacks.check`); `first_ascendant_pose_idle.png` changes (the new idle), the rest preview does not. Every attack clip now carries `"celestialascent:lead": [4, ...]` (the riposte's and the grasp's anchors move from 4 to 6).

- [ ] **Step 5: `validate.py` checks him**

In `tools/art/bosses/validate.py`, `SPEC`, after the `"void_sovereign"` entry add:

```python
    # B3a: the First Ascendant (converted: checked against his timings, four realm stages by animkit.contract.stages);
    # the seconds are his attacks' own.
    "first_ascendant": {"hitbox": (0.9, 3.0), "move": "walk",
                        "attacks": {"crown_combo": 2.4, "ascendant_lunge": 1.8, "verdict": 2.2, "riposte_stance": 2.5,
                                    "elemental_cascade": 2.9, "elemental_wave": 1.9, "blink_chain": 2.7,
                                    "imperial_lance": 2.8, "starfall": 2.9, "star_crescent": 2.3, "void_grasp": 3.4,
                                    "void_rift": 2.0}},
```

Run, from `tools/art/bosses`: `python validate.py`
Expected: among the notes `first_ascendant: 35 bones, 61 cubes`, `first_ascendant: 27 animations`, four lines `first_ascendant: walk... planted feet slide ... % at worst` (each under 3 %; the planner measured 0.6 to 0.9 %), and the last line `7 bosses, 5 minions, 48 files checked: 0 errors, 0 warnings`.

- [ ] **Step 6: Run the batch** — `./gradlew runGameTestServer -PtestOnly='^b3a_art:'`. Expected: `All 4 required tests passed :)`.

- [ ] **Step 7: Mutation check**

In `clips()` replace `for p in (1, 2, 3)` by `for p in (1, 2)` and rerun `python first_ascendant.py` and the batch. Expected: FAIL in `everyClipOfHisSetIsThere` ("his clips": `phase4`). Restore, rerun the script (the animation file back to Step 4's: `git diff --stat` on it shows the same as after Step 4) and the batch: 4 pass.

- [ ] **Step 8: The full suite** — `./gradlew runGameTestServer`. Expected: `All 1759 required tests passed :)`. `AnimationTests.animationSetsComplete` checks him strictly now; `strictAnimationCheckIsNotVacuous` finds no unconverted boss (its last loop then checks nothing, as it was meant to once every lane is done); `TimingsTests.timingsRoundTripAndClipsAreWarm` finds his clips warm; `SceneTimingTests` passes (his attack blend is the 2.0 one now).

- [ ] **Step 9: runData** — `git status --short` after `./gradlew runData`:

```
 M src/main/java/com/celestialascent/ascendant/FirstAscendant.java
 M src/main/java/com/celestialascent/test/AscendantLookTests.java
 M src/main/resources/assets/celestialascent/animations/entity/first_ascendant.animation.json
 M tools/art/bosses/first_ascendant_anims.py
 M tools/art/bosses/preview/first_ascendant_pose_idle.png
 M tools/art/bosses/validate.py
 M tools/art/timings/first_ascendant.json
```

- [ ] **Step 10: Encodings check** (header).

- [ ] **Step 11: Commit**

Message file `...\scratchpad\b3a\t19\msg.txt` (UTF-8, LF):

```
B3a Task 19: the knight's loops and scenes; converted

An idle and a walk per realm (planted feet under 1 % slide), the
intro, the three realm changes, the death and the stagger; the First
Ascendant has the full 2.0 set now (strict checks, leads checked at
export), his timings carry the walk points, validate.py checks him.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant/FirstAscendant.java src/main/java/com/celestialascent/test/AscendantLookTests.java src/main/resources/assets/celestialascent/animations/entity/first_ascendant.animation.json tools/art/bosses/first_ascendant_anims.py tools/art/bosses/preview/first_ascendant_pose_idle.png tools/art/bosses/validate.py tools/art/timings/first_ascendant.json && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t19/msg.txt`

---

## Phase J: proofs and end-to-end runs

These two tasks prove what Tasks 2 to 19 built, together and on the real throne. Task 20 adds one small read-only hook (`FirstAscendant.lastConstellation`); Task 21 adds no production code. If a proof or an end-to-end test fails, the failure names a defect in the task that built that part: debug it there (superpowers:systematic-debugging), fix the mechanic in a new commit of this task, and keep the test as written. Never weaken a proof to make it pass; if you believe a proof's expectation is wrong, stop and report NEEDS_CONTEXT.

---

### Task 20: Arena proofs, one per realm

**Spec:** §2.2 (each realm's counterplay), §4.5. **Decisions:** L ("arena proofs, one per realm, with a player answering the mechanic"), E4b (skipped realms), E5 (the shadow), E7.

Each proof stands on the placed throne (`TrialTestKit.zenithArena`) with its own grid id, the knight loaded into the realm with `AscendantKitTests.knightOnThrone`, and a player who answers the mechanic the way a player would: spreads out, breaks the rods with their own blows (`ServerPlayerGameMode.destroyBlock`, the path a mined block takes, BreakEvent included), steps into a gap of a constellation drawn on his own clock, stands still or moves before a shadow. A step is a teleport (mock players have no client to walk with). The fifth test is decision E4b on the throne.

**Files:**
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (`lastConstellation`)
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (`K_PROOF_STORM` … `K_PROOF_SKIP`)
- Test: `src/main/java/com/celestialascent/test/ArenaProofTests.java` (new, batch `b3a_proofs`, 5 tests)

- [ ] **Step 1: Write the proofs**

In `TrialTestKit.java` add below the B3a grid lines: `static final int K_PROOF_STORM = 95, K_PROOF_RODS = 96, K_PROOF_GAPS = 97, K_PROOF_SHADOW = 98, K_PROOF_SKIP = 99;`

Create `src/main/java/com/celestialascent/test/ArenaProofTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.Echoes;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.FirstAscendant.Constellation;
import com.celestialascent.ascendant.FirstAscendant.Element;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithLampBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;

/**
 * B3a Task 20 (decision L): one arena proof per realm on the placed throne, each with a player answering the mechanic,
 * and a skipped realm leaving nothing behind (decision E4b).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaProofTests {
    private ArenaProofTests() {}

    static final String PROOFS = "b3a_proofs";
    private static final int START = AscendantKitTests.START;

    // ------------------------------------------------------------------ helpers (Task 21 uses lit)

    /** The floor point at (dx, dz) from the middle of C's block. */
    static Vec3 at(BlockPos c, double dx, double dz) {
        return new Vec3(c.getX() + 0.5 + dx, c.getY(), c.getZ() + 0.5 + dz);
    }

    /** A sturdy (100 health) survival player standing still on the throne at (dx, dz) from C; removed when the test ends. */
    static ServerPlayer standing(GameTestHelper h, BlockPos c, double dx, double dz) {
        ServerPlayer p = TrialTestKit.player(h, at(c, dx, dz));
        TrialArenaMechanicsTests.sturdy(p);
        TrialArenaMechanicsTests.stand(p);
        return p;
    }

    /** The player's step to {@code to} (no client walks a mock player: a teleport), standing still there. */
    static void step(GameTestHelper h, ServerPlayer p, Vec3 to) {
        p.teleportTo(h.getLevel(), to.x, to.y, to.z, p.getYRot(), p.getXRot());
        TrialArenaMechanicsTests.stand(p);
    }

    /** Whether the throne's gate lamp of that realm (throne centre C) is lit. */
    static boolean lit(ServerLevel level, BlockPos c, Realm r) {
        BlockState s = level.getBlockState(c.offset(ZenithArena.lamp(r)));
        return s.hasProperty(ZenithLampBlock.LIT) && s.getValue(ZenithLampBlock.LIT);
    }

    /** The knight back on his home C, then his attack {@code id} on {@code target} at once. */
    private static void fromHome(FirstAscendant k, BlockPos c, String id, ServerPlayer target) {
        k.moveTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 0, 0);
        k.forceAttack(id, target);
    }

    /** A spot 4 to 16 blocks from {@code middle} (scanning outward, 10 degrees a step) whose 3 x 3 blocks round it lie outside every zone; else null. */
    static @Nullable Vec3 gap(List<Telegraph> zones, Vec3 middle) {
        for (int r = 4; r <= 16; r++) {
            for (int deg = 0; deg < 360; deg += 10) {
                double t = Math.toRadians(deg);
                Vec3 s = middle.add(Math.sin(t) * r, 0, Math.cos(t) * r);
                if (clearOf(zones, s)) return s;
            }
        }
        return null;
    }

    private static boolean clearOf(List<Telegraph> zones, Vec3 s) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Vec3 q = s.add(dx, 0, dz);
                for (Telegraph z : zones) if (z.contains(q)) return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ the proofs

    /**
     * The Elements realm, storm (spec §2.2 phase 1): his lunge hits a, and the blade's storm jumps to b, 3 blocks from a, at
     * half damage. b spreads out to 9 blocks from a; the next lunge's storm finds nobody within 6 to jump to.
     */
    @GameTest(template = CoreTests.FLOOR, batch = PROOFS, timeoutTicks = 300)
    public static void spreadingBeatsTheStormBlade(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_PROOF_STORM);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 0);
        ServerPlayer a = standing(h, c, 0, 8);   // on the lunge's line from C
        ServerPlayer b = standing(h, c, 3, 8);   // 3 off the line: the lunge misses b, the storm does not
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        float jump = AscendantDamage.stormJump(AscendantDamage.LUNGE);
        h.runAfterDelay(START, () -> {
            CoreTests.eq(h, 0, k.realmUp(), "the Elements realm stands");
            k.forceElement(Element.STORM);
            fromHome(k, c, "ascendant_lunge", a);
        });
        h.runAfterDelay(START + 45, () -> {
            AscendantKitTests.near(h, AscendantDamage.LUNGE, onA[0], "a on the lunge's line");
            AscendantKitTests.near(h, jump, onB[0], "b, 3 blocks from a: the storm jumped at half");
            step(h, b, at(c, 9, 8)); // b spreads out: 9 blocks from a
            k.forceElement(Element.STORM);
            fromHome(k, c, "ascendant_lunge", a);
        });
        h.runAfterDelay(START + 90, () -> {
            CoreTests.eq(h, Element.STORM, k.element(), "the blade still carries the storm");
            AscendantKitTests.near(h, 2 * AscendantDamage.LUNGE, onA[0], "a hit again");
            AscendantKitTests.near(h, jump, onB[0], "b, spread out: the storm found nobody");
            h.succeed();
        });
    }

    /**
     * The Ender realm (spec §2.2 phase 2): the player breaks both end rods of pylon 1 and one of pylon 0 with their own
     * blows. Pylon 0, one rod left, still fires at them; pylon 1 falls silent; pylon 0 fires again (they were in reach all
     * along). p stands in the open from both pylons (no pillar on either line). Realm ticks: pylon 0 fires at 40 and 200,
     * pylon 1 at 120; each beam strikes 30 ticks after it fires; the afterglow lasts 40.
     */
    @GameTest(template = CoreTests.FLOOR, batch = PROOFS, timeoutTicks = 300)
    public static void breakingBothRodsSilencesAPylon(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_PROOF_RODS);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 1);
        k.quiet(false); // before his first AI tick: the pylons fire on his clock
        ServerPlayer p = standing(h, c, 6, 8);
        float[] onP = TrialArenaMechanicsTests.tracker(h, k, p);
        float[] base = {0};
        h.runAfterDelay(5, () -> Echoes.vanish(k)); // his echoes sent away: this proof is the pylons'
        h.runAfterDelay(30, () -> {
            CoreTests.eq(h, 2, k.rods(0).size(), "pylon 0 carries two rods");
            CoreTests.eq(h, 2, k.rods(1).size(), "pylon 1 carries two rods");
            for (BlockPos rod : List.copyOf(k.rods(1))) h.assertTrue(p.gameMode.destroyBlock(rod), "p breaks pylon 1's rod at " + rod);
            h.assertTrue(p.gameMode.destroyBlock(k.rods(0).get(0)), "p breaks one of pylon 0's rods");
            CoreTests.eq(h, 0, k.rods(1).size(), "pylon 1 has no rod left");
            CoreTests.eq(h, 1, k.rods(0).size(), "pylon 0 keeps one");
        });
        h.runAfterDelay(120, () -> {
            base[0] = onP[0];
            h.assertTrue(base[0] >= AscendantDamage.BEAM, "pylon 0, one rod left, still fired: " + base[0]);
        });
        h.runAfterDelay(195, () -> AscendantKitTests.near(h, base[0], onP[0], "pylon 1, both rods broken, fired nothing"));
        h.runAfterDelay(250, () -> {
            h.assertTrue(onP[0] >= base[0] + AscendantDamage.BEAM, "pylon 0 fires on: p was in reach all along (" + onP[0] + ")");
            h.succeed();
        });
    }

    /**
     * The Stars realm (spec §2.2 phase 3): his first constellation is drawn on his own clock (60 ticks in, warned 60). While
     * it is warned, a steps into a gap between its lines and b onto its innermost star; at the ignition b takes 22 once and
     * a nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = PROOFS, timeoutTicks = 300)
    public static void theGapsOfAConstellationAreSafe(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_PROOF_GAPS);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 2);
        k.quiet(false); // before his first AI tick: the constellations come on his clock
        ServerPlayer a = standing(h, c, -3, 3);
        ServerPlayer b = standing(h, c, 3, 3);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        h.runAfterDelay(5, () -> Echoes.vanish(k)); // his echoes sent away: this proof is the constellation's
        h.runAfterDelay(FirstAscendant.CONSTELLATION_FIRST + 10, () -> {
            Constellation drawn = k.lastConstellation();
            h.assertTrue(drawn != null, "the first constellation is drawn 60 ticks into the realm");
            Vec3 middle = Vec3.atBottomCenterOf(c);
            List<Telegraph> zones = drawn.zones(middle);
            Vec3 gap = gap(zones, middle);
            h.assertTrue(gap != null, "the constellation leaves a gap within 16 blocks");
            Vec3 star = drawn.stars().stream().min(Comparator.comparingDouble(Vec3::horizontalDistance)).map(middle::add).orElseThrow();
            step(h, a, gap);
            step(h, b, star);
        });
        h.runAfterDelay(FirstAscendant.CONSTELLATION_FIRST + FirstAscendant.CONSTELLATION_WARNING + 10, () -> {
            AscendantKitTests.near(h, 0, onA[0], "a in a gap: nothing");
            AscendantKitTests.near(h, AscendantDamage.CONSTELLATION, onB[0], "b on a star: 22 once");
            h.succeed();
        });
    }

    /**
     * The Void realm (spec §2.2 phase 4, decision E5): Verdict lands on t; its ring wave hits a and b, each 5 blocks from t.
     * b moves away before the shadow, a stands still; 40 ticks later the ring's shadow hits a again and misses b. The slam
     * leaves no shadow.
     */
    @GameTest(template = CoreTests.FLOOR, batch = PROOFS, timeoutTicks = 300)
    public static void theShadowHitsTheStillAndMissesTheMoving(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_PROOF_SHADOW);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 3);
        ServerPlayer t = standing(h, c, 0, 6);
        ServerPlayer a = standing(h, c, 0, 11);
        ServerPlayer b = standing(h, c, -5, 6);
        float[] onT = TrialArenaMechanicsTests.tracker(h, k, t);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        h.runAfterDelay(START, () -> {
            CoreTests.eq(h, 3, k.realmUp(), "the Void realm stands");
            fromHome(k, c, "verdict", t);
        });
        h.runAfterDelay(START + FirstAscendant.VERDICT_WINDUP + 4, () -> {
            AscendantKitTests.near(h, AscendantDamage.VERDICT_SLAM, onT[0], "t under the slam");
            AscendantKitTests.near(h, AscendantDamage.VERDICT_RING, onA[0], "a in the ring wave");
            AscendantKitTests.near(h, AscendantDamage.VERDICT_RING, onB[0], "b in the ring wave");
            step(h, b, at(c, -14, 6)); // b moves out of the ring's shadow; a stands still
        });
        h.runAfterDelay(START + FirstAscendant.VERDICT_WINDUP + FirstAscendant.SHADOW_DELAY + 6, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.VERDICT_RING, onA[0], "a stood still: the shadow struck again");
            AscendantKitTests.near(h, AscendantDamage.VERDICT_RING, onB[0], "b moved: the shadow missed");
            AscendantKitTests.near(h, AscendantDamage.VERDICT_SLAM, onT[0], "the slam leaves no shadow (the ring wave only)");
            h.succeed();
        });
    }

    /**
     * Decision E4b on the placed throne: one blow from the Elements realm to 50 % crosses three thresholds. The Elements
     * quarters go at the TRANSITION's start; after it the Void realm stands, and nothing of the two skipped realms was ever
     * placed: no pillar, no pylon or rod, no star glass, no edit under their tags, their lamps dark.
     */
    @GameTest(template = CoreTests.FLOOR, batch = PROOFS, timeoutTicks = 300)
    public static void aSkippedRealmLeavesNothingBehind(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_PROOF_SKIP);
        BlockPos south = c.offset(0, -1, 14), glass = c.offset(3, -1, 10), crack = c.offset(0, -1, 25);
        BlockState[] before = {level.getBlockState(south), level.getBlockState(glass)};
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 0);
        h.runAfterDelay(5, () -> {
            CoreTests.eq(h, List.of(0), k.realmLog(), "the Elements realm stands");
            h.assertTrue(level.getBlockState(south).is(Blocks.PACKED_ICE), "its frost quarter");
            k.setHealth(k.getMaxHealth() * 0.50f);
        });
        h.runAfterDelay(9, () -> {
            CoreTests.eq(h, 3, k.phase(), "three thresholds at once: stage 4");
            CoreTests.eq(h, -1, k.realmUp(), "the Elements realm is gone at the TRANSITION's start");
            CoreTests.eq(h, before[0], level.getBlockState(south), "its quarter restored");
            h.assertFalse(lit(level, c, Realm.ELEMENTS), "its lamp dark");
        });
        h.runAfterDelay(9 + 80, () -> {
            CoreTests.eq(h, List.of(0, 3), k.realmLog(), "then the Void realm; the Ender and Stars realms never stood");
            h.assertTrue(level.getBlockState(crack).is(Blocks.CRACKED_DEEPSLATE_TILES), "the Void realm's ring cracked");
            CoreTests.eq(h, before[1], level.getBlockState(glass), "no star glass");
            for (int[] s : FirstAscendant.PILLARS) h.assertTrue(level.getBlockState(c.offset(s[0], 0, s[1])).isAir(), "no pillar at " + s[0] + "," + s[1]);
            for (int[] p : FirstAscendant.PYLONS) {
                for (int y = 0; y <= FirstAscendant.PYLON_HEIGHT + 1; y++) {
                    h.assertTrue(level.getBlockState(c.offset(p[0], y, p[1])).isAir(), "no pylon or rod at " + p[0] + "," + p[1] + " row " + y);
                }
            }
            for (String tag : List.of(FirstAscendant.TAG_ELEMENTS, FirstAscendant.TAG_PILLARS, FirstAscendant.TAG_STARS,
                    FirstAscendant.pylonTag(0), FirstAscendant.pylonTag(1), FirstAscendant.rodTag(0), FirstAscendant.rodTag(1))) {
                CoreTests.eq(h, List.of(), k.arena().positions(tag), "no edit left under " + tag);
            }
            for (Realm r : List.of(Realm.ELEMENTS, Realm.ENDER, Realm.STARS)) h.assertFalse(lit(level, c, r), r + "'s lamp dark");
            h.assertTrue(lit(level, c, Realm.VOID), "the Void lamp lit");
            h.succeed();
        });
    }
}
```

Why these positions hold (checked against Tasks 10 to 14's constants): the lunge runs from C along +z, 12 blocks, 1 wide on each side, so a at (0, 8) is on it and b at (3, 8) is not; the storm reaches 6. Pylon 0 stands at (24, 0), pylon 1 at (-24, 0); the chest-high lines from them to p at (6, 8) pass the pillars at (11..12, 0..1), (-12..-11, 0..1) and (0..1, 11..12) at z 5.6 to 7.3, clear of all of them. Verdict leaps at most 8, and t is 6 from C; its ring wave runs 3 to 9 round t; b's step to (-14, 6) is 14 from t. The gap search stays within 16 of C, clear of the dais (z -20 to -24).

- [ ] **Step 2: Run them and watch them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_proofs:' 2>&1 | tee C:/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t20/red.log | tail -30`
Expected: compilation fails with `cannot find symbol` for `lastConstellation()` in `ArenaProofTests`.

- [ ] **Step 3: The constellation hook**

In `src/main/java/com/celestialascent/ascendant/FirstAscendant.java`, in the Stars realm section after `constellationWarning(int)`, add:

```java
    /** The constellation drawn last in the standing realm, or null: what its warning shows (the arena proof of its gaps reads it). */
    private @Nullable Constellation drawn;

    public @Nullable Constellation lastConstellation() {
        return drawn;
    }
```

As the first line of `constellation(Constellation k, int warning)` add `drawn = k;`, and in `tearDownRealm()` after `realmHazards.clear();` add `drawn = null;`.

- [ ] **Step 4: Run the proofs**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_proofs:'`
Expected: `All 5 required tests passed :)`. A failing proof is a defect of its realm's task (11 to 14): read its message, find the cause there, fix it in this task's commit, and say so in your report.

- [ ] **Step 5: Mutation checks** (each against the realm code, each restored before the next)

1. In `stormJump`, `double best = STORM_REACH * STORM_REACH;` becomes `double best = 12 * 12;`. Run `-PtestOnly='spreadingbeatsthestormblade'`. Expected: FAIL "b, spread out: the storm found nobody". Restore.
2. In `enderTick`, delete ` || rods(k).isEmpty()` from the skip condition. Run `-PtestOnly='breakingbothrodssilencesapylon'`. Expected: FAIL "pylon 1, both rods broken, fired nothing" (this also proves p stood in pylon 1's sight). Restore.
3. In `constellation(...)`, the strike line becomes `for (Player e : playersNear(CONSTELLATION_REACH + 4)) if (pattern.add(e.getUUID())) strike(e, AscendantDamage.CONSTELLATION);`. Run `-PtestOnly='thegapsofaconstellationaresafe'`. Expected: FAIL "a in a gap: nothing". Restore.
4. In `leaveShadow`, take the zone's players at the hit and strike those later (a shadow that follows its victims): `List<LivingEntity> marked = enemiesIn(zone);` before `laterUnlessDead`, and inside it `for (LivingEntity e : marked) if (e.isAlive() && pattern.add(e.getUUID())) strike(e, damage);`. Run `-PtestOnly='theshadowhitsthestillandmissesthemoving'`. Expected: FAIL "b moved: the shadow missed". Restore.
5. In `onPhaseChange`, delete `tearDownRealm();`. Run `-PtestOnly='askippedrealmleavesnothingbehind'`. Expected: FAIL "the Elements realm is gone at the TRANSITION's start". Restore.

Rerun the batch: 5 pass.

- [ ] **Step 6: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1764 required tests passed :)`.

- [ ] **Step 7: runData**

Run: `./gradlew runData`, then `git status --short`.
Expected: exactly

```
 M src/main/java/com/celestialascent/ascendant/FirstAscendant.java
 M src/main/java/com/celestialascent/test/TrialTestKit.java
?? src/main/java/com/celestialascent/test/ArenaProofTests.java
```

- [ ] **Step 8: Encodings check** (header).

- [ ] **Step 9: Commit**

Message file `...\scratchpad\b3a\t20\msg.txt` (UTF-8, LF):

```
B3a Task 20: arena proofs, one per realm

On the placed throne a player answers each realm's mechanic: spread
out and the storm finds nobody to jump to; break both rods and that
pylon falls silent while the other fires on; step into a gap of a
constellation drawn on his clock; stand still and the shadow strikes
again, move and it misses. A jump from the Elements to the Void realm
leaves nothing of the two skipped realms behind. FirstAscendant gains
a read-only lastConstellation().

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant/FirstAscendant.java src/main/java/com/celestialascent/test/TrialTestKit.java src/main/java/com/celestialascent/test/ArenaProofTests.java && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t20/msg.txt`

---

### Task 21: End-to-end runs

**Spec:** §2.1, §2.5, §4.5. **Decisions:** D (the run's flow: death and return, the lost fight, stop and crash, logout), G (the bound sky), H (his loot through give/owe), A (the temporary end), E8 (the realms on his own clock), E10 (his echoes), L (the run tests with `TrialTimings.ZENITH_FAST`).

Task 8's flow tests drive a knight without AI. These five run the real thing: a ZENITH run on the placed throne, the knight with his AI on, his realms set up on his own clock with their signatures and echoes, the players sturdy and healed (no blow of his decides a test: every move of his is cooled, `AiRuleTests.idle`, each tick). They cross the seams between the run (Tasks 2 to 4, 7, 8), the sky (Task 9) and the knight (Tasks 10 to 15). No production code is planned.

**Files:**
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (`K_E2E_WIN` … `K_E2E_LOGOUT`)
- Modify: `src/main/java/com/celestialascent/test/ZenithTestKit.java` (`liveThroneRun`)
- Test: `src/main/java/com/celestialascent/test/ZenithRunTests.java` (new, batch `b3a_e2e`, 5 tests)

- [ ] **Step 1: Write the end-to-end tests**

In `TrialTestKit.java` add below the B3a grid lines: `static final int K_E2E_WIN = 100, K_E2E_DEATH = 101, K_E2E_LOST = 102, K_E2E_STOP = 103, K_E2E_LOGOUT = 104;`

Create `src/main/java/com/celestialascent/test/ZenithRunTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.Echoes;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.SkyBinding;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.trial.TrialAltarBlock;
import com.celestialascent.trial.TrialFlow;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialStash;
import com.celestialascent.zenith.Realm;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Optional;

/**
 * B3a Task 21 (decision L): ZENITH runs from start to end with the knight's AI on (ZenithTestKit.liveThroneRun): the
 * whole ascent through his four realms to the break, a death, the lost fight, a stop in the middle of a realm, a logout
 * and the login after it.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ZenithRunTests {
    private ZenithRunTests() {}

    static final String E2E = "b3a_e2e";

    private static int sparks(ServerPlayer p) {
        return AscensionAltar.count(p, s -> s.is(Ascendant.SPARK_OF_THE_FIRST.get()));
    }

    /** Whether the player carries the bound sky's modifier now. */
    private static boolean skyBound(ServerPlayer p) {
        return p.getAttribute(NeoForgeMod.CREATIVE_FLIGHT).getModifier(SkyBinding.MODIFIER) != null;
    }

    private static Vec3 beside(ServerLevel level, GlobalPos altar) {
        return TrialAltarBlock.standBeside(level, altar.pos());
    }

    /**
     * The whole ascent: the knight comes, and each realm in turn stands on his own clock (its lamp lit, the one before dark,
     * 2 or 3 echoes, both players' sky bound); a blow takes him to the next threshold until the Void realm, then past the
     * break (the temporary end). His DEATH scene, then his loot: a's Spark in the inventory, b's (a full inventory) owed in
     * the arena and handed over beside the altar after the return. Both back beside the Ascension Altar, the sky released,
     * his last realm's cracks and every lamp restored.
     */
    @GameTest(template = CoreTests.FLOOR, batch = E2E, timeoutTicks = 1000)
    public static void aWholeAscentToTheBreak(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer a = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer b = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        for (int i = 0; i < 36; i++) b.getInventory().setItem(i, new ItemStack(Items.DIRT, 64)); // no room: b's loot is owed
        TrialRun run = ZenithTestKit.liveThroneRun(h, TrialTestKit.K_E2E_WIN, altar, List.of(), a, b);
        BlockPos c = run.centre();
        BlockState crackBefore = level.getBlockState(c.offset(0, -1, 25));
        float[] push = {0.80f, 0.65f, 0.50f};
        int[] next = {0};
        boolean[] owed = {false};
        h.onEachTick(() -> {
            if (run.phase() == TrialRun.Phase.RETURNING && !owed[0]) {
                owed[0] = PendingItems.get(server).of(b.getUUID()).stream().anyMatch(s -> s.is(Ascendant.SPARK_OF_THE_FIRST.get()));
            }
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (k == null || k.isDeadOrDying() || next[0] > 3 || k.realmUp() != next[0]) return;
            int r = next[0]++;
            Realm realm = Realm.byPhase(r);
            h.assertTrue(ArenaProofTests.lit(level, c, realm), realm + ": its lamp lit");
            if (r > 0) h.assertFalse(ArenaProofTests.lit(level, c, Realm.byPhase(r - 1)), realm + ": the realm before went dark");
            int echoes = Echoes.of(k).size();
            h.assertTrue(echoes >= 2 && echoes <= k.echoCap(), realm + ": 2 or 3 echoes came, not " + echoes);
            for (ServerPlayer p : List.of(a, b)) {
                SkyBinding.tick(p);
                h.assertTrue(skyBound(p), realm + ": the sky bound");
            }
            if (r < 3) k.setHealth(k.getMaxHealth() * push[r]); // the next threshold
            else ZenithTestKit.defeat(k, a, b);                 // past the break: the temporary end
        });
        h.succeedWhen(() -> {
            CoreTests.eq(h, 4, next[0], "all four realms stood, in order");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run ended after the return");
            h.assertTrue(owed[0], "b's Spark was owed while b stood in the arena");
            CoreTests.eq(h, 1, sparks(a), "a holds one Spark of the First");
            h.assertTrue(Bosses2Tests.received(b, "trial.celestialascent.delivered"), "b's owed Spark handed over beside the altar");
            CoreTests.eq(h, List.of(), PendingItems.get(server).of(b.getUUID()), "nothing owed to b any more");
            for (ServerPlayer p : List.of(a, b)) {
                h.assertTrue(p.position().distanceTo(beside(level, altar)) < 0.01, "back beside the Ascension Altar: " + p.position());
                SkyBinding.tick(p);
                h.assertFalse(skyBound(p), "the sky released");
            }
            CoreTests.eq(h, crackBefore, level.getBlockState(c.offset(0, -1, 25)), "the Void realm's cracks went with him");
            for (Realm r : Realm.values()) h.assertFalse(ArenaProofTests.lit(level, c, r), r + "'s lamp dark again");
        });
    }

    /**
     * A death in the Elements realm (decisions D, G): nothing dropped, every slot and the XP kept with the Ascension Altar,
     * out of the run while the friend fights on in his realm; the respawn beside the Ascension Altar brings it all back,
     * and the sky is free.
     */
    @GameTest(template = CoreTests.FLOOR, batch = E2E, timeoutTicks = 300)
    public static void deathKeepsEverythingAndRespawnsAtTheAltar(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer friend = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.liveThroneRun(h, TrialTestKit.K_E2E_DEATH, altar, List.of(), p, friend);
        boolean[] done = {false};
        h.onEachTick(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (done[0] || k == null || k.realmUp() != 0) return;
            done[0] = true;
            Inventory inv = p.getInventory();
            inv.setItem(0, new ItemStack(Items.DIAMOND_SWORD));
            inv.setItem(39, new ItemStack(Items.DIAMOND_HELMET));
            p.experienceLevel = 5;
            p.totalExperience = 55;
            SkyBinding.tick(p);
            h.assertTrue(skyBound(p), "the sky bound in the fight");
            BlockPos died = p.blockPosition();
            p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
            h.assertTrue(p.isDeadOrDying(), "p died in the Elements realm");
            h.assertTrue(inv.isEmpty(), "nothing left in the inventory to drop");
            CoreTests.eq(h, 0, level.getEntitiesOfClass(ItemEntity.class, new AABB(died).inflate(4)).size(), "nothing dropped on the throne");
            CoreTests.eq(h, Optional.of(altar), TrialStash.get(p).altar(), "kept with the Ascension Altar");
            h.assertFalse(run.isActive(p.getUUID()), "out of the run");
            h.assertTrue(run.isActive(friend.getUUID()) && k.realmUp() == 0, "the friend fights on in his realm");
            ServerPlayer back = level.getServer().getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED);
            h.assertTrue(back.level() == level && back.position().distanceTo(beside(level, altar)) < 0.01,
                    "respawned beside the Ascension Altar: " + back.position());
            Inventory now = back.getInventory();
            h.assertTrue(now.getItem(0).is(Items.DIAMOND_SWORD) && now.getItem(39).is(Items.DIAMOND_HELMET), "every stack back in its own slot");
            CoreTests.eq(h, 5, back.experienceLevel, "the XP back");
            SkyBinding.tick(back);
            h.assertFalse(skyBound(back), "the sky free after the respawn");
            h.succeed();
        });
    }

    /**
     * Everyone dead in the Elements realm (decision D): the ascent fails, the knight is discarded and his realm's floor and
     * lamp restored, the run is gone, the roster told, the sigil spent, and each dead player's things wait with the altar.
     */
    @GameTest(template = CoreTests.FLOOR, batch = E2E, timeoutTicks = 300)
    public static void everyoneDeadLosesTheFight(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer a = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer b = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        List<ItemStack> paid = List.of(new ItemStack(Ascendant.ZENITH_SIGIL.get()));
        TrialRun run = ZenithTestKit.liveThroneRun(h, TrialTestKit.K_E2E_LOST, altar, paid, a, b);
        BlockPos c = run.centre();
        BlockPos south = c.offset(0, -1, 14);
        BlockState before = level.getBlockState(south);
        FirstAscendant[] k = {null};
        h.onEachTick(() -> {
            FirstAscendant knight = ZenithTestKit.knight(h, run);
            if (k[0] != null || knight == null || knight.realmUp() != 0) return;
            k[0] = knight;
            h.assertTrue(level.getBlockState(south).is(Blocks.PACKED_ICE), "the Elements realm changed the floor");
            for (ServerPlayer p : List.of(a, b)) p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.succeedWhen(() -> {
            h.assertTrue(k[0] != null && k[0].isRemoved(), "the knight is discarded");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the ascent failed and ended");
            for (ServerPlayer p : List.of(a, b)) {
                h.assertTrue(Bosses2Tests.received(p, "zenith.celestialascent.failed"), "told the ascent failed");
                CoreTests.eq(h, Optional.of(altar), TrialStash.get(p).altar(), "their things wait with the altar");
            }
            CoreTests.eq(h, before, level.getBlockState(south), "his realm's floor restored");
            h.assertFalse(ArenaProofTests.lit(level, c, Realm.ELEMENTS), "the Elements lamp dark");
            CoreTests.eq(h, List.of(), PendingItems.get(server).of(a.getUUID()), "the sigil is spent");
        });
    }

    /**
     * A server stop in the Ender realm, its pillars, pylons and rods standing (decision D): the run aborted, the knight gone
     * and every block of his realm restored, the lamp dark, the sigil owed back, a return to the altar at the next login,
     * and the sky released.
     */
    @GameTest(template = CoreTests.FLOOR, batch = E2E, timeoutTicks = 300)
    public static void aStopMidRealmRestoresTheThroneAndRefunds(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        List<ItemStack> paid = List.of(new ItemStack(Ascendant.ZENITH_SIGIL.get()));
        TrialRun run = ZenithTestKit.liveThroneRun(h, TrialTestKit.K_E2E_STOP, altar, paid, p);
        BlockPos c = run.centre();
        FirstAscendant[] k = {null};
        boolean[] stopped = {false};
        h.onEachTick(() -> {
            FirstAscendant knight = ZenithTestKit.knight(h, run);
            if (stopped[0] || knight == null || knight.isDeadOrDying()) return;
            if (k[0] == null && knight.realmUp() == 0) {
                k[0] = knight;
                knight.setHealth(knight.getMaxHealth() * 0.80f); // on to the Ender realm
                return;
            }
            if (k[0] == null || knight.realmUp() != 1 || knight.rods(1).size() < 2) return;
            stopped[0] = true;
            for (int[] s : FirstAscendant.PILLARS) h.assertTrue(level.getBlockState(c.offset(s[0], 0, s[1])).is(Blocks.PURPUR_PILLAR), "a pillar stands");
            SkyBinding.tick(p);
            h.assertTrue(skyBound(p), "the sky bound in the fight");
            TrialFlow.abortAtStop(server, run);
        });
        h.succeedWhen(() -> {
            h.assertTrue(stopped[0] && k[0].isRemoved(), "stopped in the Ender realm: the knight is gone");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run was aborted");
            for (int[] s : FirstAscendant.PILLARS) {
                for (int y = 0; y < s[2]; y++) h.assertTrue(level.getBlockState(c.offset(s[0], y, s[1])).isAir(), "pillar gone at " + s[0] + "," + s[1] + " row " + y);
            }
            for (int[] py : FirstAscendant.PYLONS) {
                for (int y = 0; y <= FirstAscendant.PYLON_HEIGHT + 1; y++) {
                    h.assertTrue(level.getBlockState(c.offset(py[0], y, py[1])).isAir(), "pylon and rods gone at " + py[0] + "," + py[1] + " row " + y);
                }
            }
            h.assertFalse(ArenaProofTests.lit(level, c, Realm.ENDER), "the Ender lamp dark");
            h.assertTrue(TrialSaveTests.same(paid, PendingItems.get(server).of(p.getUUID())), "the sigil owed back");
            CoreTests.eq(h, altar, TrialRuns.get(server).pendingReturns().get(p.getUUID()), "a return to the altar at the next login");
            SkyBinding.tick(p);
            h.assertFalse(skyBound(p), "the sky released");
        });
    }

    /**
     * A logout in the Elements realm and the login after it (decisions D, G): out of the run with a pending return while
     * the other fights on in his realm; the login puts the player beside the Ascension Altar with the Trial's line, the
     * inventory back, and no bound sky (the modifier is transient: never saved).
     */
    @GameTest(template = CoreTests.FLOOR, batch = E2E, timeoutTicks = 300)
    public static void logoutAndLoginInside(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer friend = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.liveThroneRun(h, TrialTestKit.K_E2E_LOGOUT, altar, List.of(), p, friend);
        boolean[] done = {false};
        h.onEachTick(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (done[0] || k == null || k.realmUp() != 0) return;
            done[0] = true;
            friend.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 3));
            SkyBinding.tick(friend);
            h.assertTrue(skyBound(friend), "the friend's sky bound in the fight");
            GameProfile profile = friend.getGameProfile();
            server.getPlayerList().remove(friend);
            h.assertFalse(run.isActive(profile.getId()), "out of the run");
            CoreTests.eq(h, altar, TrialRuns.get(server).pendingReturns().get(profile.getId()), "a pending return to the Ascension Altar");
            h.assertTrue(run.isActive(p.getUUID()) && k.realmUp() == 0, "p fights on in his realm");
            ServerPlayer again = TrialTestKit.login(h, profile);
            h.assertTrue(again.position().distanceTo(beside(level, altar)) < 0.01, "back beside the Ascension Altar: " + again.position());
            h.assertFalse(TrialRuns.get(server).pendingReturns().containsKey(profile.getId()), "the return is done");
            h.assertTrue(Bosses2Tests.received(again, "trial.celestialascent.returned"), "with the return's line");
            CoreTests.eq(h, 3, again.getInventory().countItem(Items.DIAMOND), "the inventory back with the login");
            h.assertFalse(skyBound(again), "a login carries no bound sky");
            h.succeed();
        });
    }
}
```

(`TrialSaveTests.same`, `TrialStash.get(...).altar()`, `PlayerList.respawn(p, false, Entity.RemovalReason.KILLED)`, `TrialTestKit.login` and the return line `trial.celestialascent.returned` are what B2b's `TrialRuleTests` uses for the same checks; if Task 4 gave the ZENITH run its own login line, use that key and say so.)

- [ ] **Step 2: Run them and watch them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_e2e:' 2>&1 | tee C:/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t21/red.log | tail -30`
Expected: compilation fails with `cannot find symbol` for `ZenithTestKit.liveThroneRun`.

- [ ] **Step 3: The live throne run**

In `src/main/java/com/celestialascent/test/ZenithTestKit.java` add after `throneRun(...)`:

```java
    /**
     * A ZENITH run on the placed throne at test {@code k}'s grid (ZENITH_FAST), held by the test, as it plays: the knight
     * keeps his AI, so his realms come on his own clock with their signatures and his echoes. Once he comes his intro is
     * skipped, and every move of his stays cooled (AiRuleTests.idle, each tick): no blow of his decides a test. The
     * players are sturdy (100 health), healed each tick while alive and online, and stand at C + (3, 0, 6.5), C + (-3, 0,
     * 6.5), C + (3, 0, 7.5), ...: on the central island, out of every void hole's reach. Call it at the test's start (it
     * registers a tick callback).
     */
    static TrialRun liveThroneRun(GameTestHelper h, int k, GlobalPos altar, List<ItemStack> paid, ServerPlayer... players) {
        BlockPos c = TrialTestKit.zenithArena(h, k);
        TrialRun run = TrialTestKit.zenithRun(h, k, altar, AscensionTier.I, TrialTimings.ZENITH_FAST, paid, players);
        for (int i = 0; i < players.length; i++) {
            ServerPlayer p = players[i];
            TrialArenaMechanicsTests.sturdy(p);
            p.teleportTo(h.getLevel(), c.getX() + 0.5 + (i % 2 == 0 ? 3 : -3), c.getY(), c.getZ() + 6.5 + i / 2, 180f, 0f);
            TrialArenaMechanicsTests.stand(p);
        }
        boolean[] seen = {false};
        h.onEachTick(() -> {
            for (ServerPlayer p : players) if (p.isAlive() && !p.isRemoved()) p.setHealth(p.getMaxHealth());
            FirstAscendant knight = knight(h, run);
            if (knight == null || knight.isDeadOrDying()) return;
            if (!seen[0]) {
                seen[0] = true;
                knight.skipIntro();
            }
            AiRuleTests.idle(knight);
        });
        return run;
    }
```

(`ItemStack` is imported in the file since Task 7; `BlockPos`, `List`, `CelestialBoss` and `FirstAscendant` since Task 8.)

- [ ] **Step 4: Run the end-to-end tests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_e2e:'`
Expected: `All 5 required tests passed :)`. A failure here names a seam: the run (Tasks 2 to 4, 7, 8), the sky (Task 9), the realms (11 to 14) or the echoes (15). Fix it at its cause in this task's commit and say so in your report.

- [ ] **Step 5: Mutation checks** (production code, each restored before the next)

1. In `FirstAscendant.giveLoot`, `TrialRewards.giveOrOwe(sp, stack);` becomes `sp.getInventory().add(stack);`. Run `-PtestOnly='awholeascenttothebreak'`. Expected: FAIL "b's Spark was owed while b stood in the arena". Restore.
2. In `TrialEvents.onRespawnPosition`, `!TrialFlow.runAltar(level.getBlockState(altar.get().pos()))` becomes `!(level.getBlockState(altar.get().pos()).getBlock() instanceof TrialAltarBlock)`. Run `-PtestOnly='deathkeepseverythingandrespawnsatthealtar'`. Expected: FAIL "respawned beside the Ascension Altar". Restore.
3. In `CelestialBoss.remove`, delete `arena().restoreForGood();`. Run `-PtestOnly='everyonedeadlosesthefight|astopmidrealmrestoresthethroneandrefunds'`. Expected: both FAIL ("his realm's floor restored"; "pillar gone at ..."): his realm edits are FOREVER layers, and nothing else restores them in time (`FirstAscendant` has no `remove` override; ArenaEditData's safety sweep acts only on a chunk load after 30 minutes). Restore. (Deleting the knight's discard in `TrialFlow.end` would prove nothing: the arena's sweep right after it discards him anyway.)
4. In `SkyBinding.tick`, `flight.addTransientModifier(` becomes `flight.addPermanentModifier(`. Run `-PtestOnly='logoutandlogininside'`. Expected: FAIL "a login carries no bound sky". Restore.

Rerun the batch: 5 pass.

- [ ] **Step 6: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1769 required tests passed :)`.

- [ ] **Step 7: runData**

Run: `./gradlew runData`, then `git status --short`.
Expected: exactly

```
 M src/main/java/com/celestialascent/test/TrialTestKit.java
 M src/main/java/com/celestialascent/test/ZenithTestKit.java
?? src/main/java/com/celestialascent/test/ZenithRunTests.java
```

(plus the files of any fix Step 4 needed, which your report names).

- [ ] **Step 8: Encodings check** (header).

- [ ] **Step 9: Commit**

Message file `...\scratchpad\b3a\t21\msg.txt` (UTF-8, LF):

```
B3a Task 21: end-to-end Zenith runs

ZENITH runs on the placed throne with the knight's AI on: the whole
ascent through his four realms (each on his own clock, with its lamp,
echoes and the bound sky) to the break, his loot given and owed, the
return to the Ascension Altar; a death that keeps everything and
respawns at the altar; everyone dead failing the ascent with his
realm restored; a stop in the Ender realm restoring the throne and
refunding the sigil; a logout and the login after it.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/test/TrialTestKit.java src/main/java/com/celestialascent/test/ZenithTestKit.java src/main/java/com/celestialascent/test/ZenithRunTests.java && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t21/msg.txt`

---

## Phase K: texts, JEI, the showcase, the docs and the closing

### Task 22: His texts in both languages, JEI's summoning blocks, the shadow's hint

**Spec:** §3.7 (JEI). **Decisions:** J (texts, German numbers, JEI), E5 (the shadow), L.

Decision J lists the hints a player needs, and Tasks 10 to 14 wrote all of them but one: the shadow's "dodge twice". This task adds that hint and shows it once a fight, with his first shadow. A test then checks every key B3a's code builds, in both languages, with B2b's number rules. JEI gets two things. First, the Ascension Altar becomes a summoning catalyst: the list of summoning blocks moves from the plugin into `BossSummons.summoningBlocks()`, where a GameTest can read it, because the JEI plugin only loads with JEI. Second, the Zenith Sigil gets an info page, like the Ascension Seal's. The sigil's recipe and his summon entry (Task 6) show by themselves.

**Files:**
- Modify: `src/main/java/com/celestialascent/boss/BossSummons.java` (CRLF; `summoningBlocks()`)
- Modify: `src/main/java/com/celestialascent/compat/jei/CelestialJeiPlugin.java` (CRLF; the catalysts from that list, the sigil's info page)
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (`shadowHinted`, the hint in `leaveShadow`)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java`, `src/main/java/com/celestialascent/datagen/LangGenDe.java` (CRLF; the hint and the info page)
- Generated: `src/generated/resources/assets/celestialascent/lang/en_us.json`, `de_de.json`
- Test: `src/main/java/com/celestialascent/test/AscendantTextTests.java` (new, LF; batch `b3a_texts`, 3 tests)

- [ ] **Step 1: Write the failing tests**

Create `src/main/java/com/celestialascent/test/AscendantTextTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossSummons;
import com.celestialascent.zenith.Realm;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** B3a Task 22: the knight's and the Zenith's lines in both languages, JEI's view of his summon, the shadow's hint (decision J). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendantTextTests {
    private AscendantTextTests() {}

    static final String TEXTS = "b3a_texts";
    private static final int START = AscendantKitTests.START;
    private static final String SHADOW_HINT = "message.celestialascent.hint.void_shadow";

    /** Every key B3a's code builds: the knight's (Tasks 6, 9 to 14, 22) and the Zenith's (Tasks 4, 5, 7 to 9, 22). */
    static final List<String> KEYS = List.of(
            // the knight, his stages, his realm cards, his items, his constellation, his summon (Task 6)
            "entity.celestialascent.first_ascendant",
            "boss.celestialascent.first_ascendant.the",
            "boss.celestialascent.first_ascendant.epithet",
            "boss.celestialascent.first_ascendant.stage2",
            "boss.celestialascent.first_ascendant.stage3",
            "boss.celestialascent.first_ascendant.stage4",
            "boss.celestialascent.first_ascendant.stage5",
            "boss.celestialascent.first_ascendant.realm.elements",
            "boss.celestialascent.first_ascendant.realm.ender",
            "boss.celestialascent.first_ascendant.realm.stars",
            "boss.celestialascent.first_ascendant.realm.void",
            "item.celestialascent.zenith_sigil",
            "item.celestialascent.spark_of_the_first",
            "tooltip.celestialascent.spark_of_the_first",
            "constellation.celestialascent.crown",
            "jei.celestialascent.where.zenith",
            // his hints (Tasks 10 to 14, 22)
            "message.celestialascent.hint.riposte_stance",
            "message.celestialascent.hint.blade_frost",
            "message.celestialascent.hint.blade_tide",
            "message.celestialascent.hint.blade_storm",
            "message.celestialascent.hint.blade_magma",
            "message.celestialascent.hint.ender_pylons",
            "message.celestialascent.hint.stars_constellation",
            "message.celestialascent.hint.void_holes",
            "message.celestialascent.hint.void_grasp",
            SHADOW_HINT,
            // the bound sky and the fall (Task 9)
            "message.celestialascent.zenith.sky_bound",
            "death.attack.celestialascent.zenith_fall",
            // the Zenith's blocks (Task 5)
            "block.celestialascent.zenith_stone",
            "block.celestialascent.zenith_seam_stone",
            "block.celestialascent.zenith_bricks",
            "block.celestialascent.zenith_lamp",
            // the Zenith's run (Tasks 4, 7, 8)
            "zenith.celestialascent.failed",
            "zenith.celestialascent.aborted",
            "zenith.celestialascent.left_arena",
            "zenith.celestialascent.beacon.confirm",
            "zenith.celestialascent.beacon.left",
            "zenith.celestialascent.refuse.dead_or_spectating",
            "zenith.celestialascent.refuse.dimension",
            "zenith.celestialascent.refuse.away",
            "zenith.celestialascent.refuse.running",
            "zenith.celestialascent.refuse.in_run",
            "zenith.celestialascent.refuse.full",
            "zenith.celestialascent.refuse.arena",
            "zenith.celestialascent.refuse.not_worthy",
            "zenith.celestialascent.refuse.left_out",
            "zenith.celestialascent.refuse.tier",
            "zenith.celestialascent.refuse.sigil",
            "zenith.celestialascent.refuse.missing",
            "zenith.celestialascent.bar.arrival",
            "zenith.celestialascent.return",
            // JEI (Task 22)
            "jei.celestialascent.info.zenith_sigil");

    /** The one line whose German is its English: the arrival bar's "%s · %s s" (a name and seconds). */
    private static final Set<String> SAME_IN_GERMAN = Set.of("zenith.celestialascent.bar.arrival");
    private static final Pattern ARGUMENT = Pattern.compile("%(\\d+\\$)?[sd]");

    /**
     * Decision J: each of B3a's lines exists in English and German, the German one of its own, both with the same
     * arguments, the numbers by medium (German: a decimal comma, a space before %); every key of his or the Zenith's in
     * the file is on the list (a line added later gets these checks too), and the keys his code builds from its own
     * constants are on it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TEXTS)
    public static void everyLineOfHisIsInBothLanguages(GameTestHelper h) {
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        CoreTests.eq(h, 52, KEYS.size(), "the list's length (50 lines of Tasks 4 to 15, two of Task 22)");
        for (String key : KEYS) {
            String e = en.getOrDefault(key, ""), d = de.getOrDefault(key, "");
            h.assertFalse(e.isBlank(), "English for " + key + " (run runData?)");
            h.assertFalse(d.isBlank(), "German for " + key);
            if (!SAME_IN_GERMAN.contains(key)) h.assertFalse(e.equals(d), "German of its own for " + key + ": " + d);
            CoreTests.eq(h, arguments(e), arguments(d), "the same arguments in both languages: " + key);
            // "Evolution 2.0" is a version's name, not a number (the Spark's tooltip, Task 6): left out of the number checks.
            String dn = d.replace("Evolution 2.0", ""), ep = e.replace("Evolution 2.0", "");
            h.assertFalse(dn.matches("(?s).*\\d\\.\\d.*") || dn.matches("(?s).*\\d%.*"), "German numbers (a decimal comma, a space before %): " + key + ": " + d);
            h.assertFalse(ep.matches("(?s).*\\d,\\d.*") || ep.matches("(?s).*\\d %.*"), "English numbers (a decimal point, no space before %): " + key + ": " + e);
        }
        for (String key : en.keySet()) {
            if (key.contains("first_ascendant") || key.contains("zenith") || key.contains("spark_of_the_first")
                    || key.equals("constellation.celestialascent.crown")) {
                h.assertTrue(KEYS.contains(key), "on the list: " + key);
            }
        }
        for (Realm r : Realm.values()) {
            h.assertTrue(KEYS.contains("boss.celestialascent.first_ascendant.realm." + r.key()), "the realm card of " + r);
        }
        for (FirstAscendant.Element el : FirstAscendant.Element.values()) {
            h.assertTrue(KEYS.contains("message.celestialascent.hint.blade_" + el.name().toLowerCase(Locale.ROOT)), "the blade's hint for " + el);
        }
        for (int stage = 2; stage <= 5; stage++) {
            h.assertTrue(KEYS.contains("boss.celestialascent.first_ascendant.stage" + stage), "the name of stage " + stage);
        }
        h.succeed();
    }

    /**
     * Decision J: JEI's summon page has the Ascension Altar among its catalysts (the eleventh summoning block), every
     * summon's block is one of them, and the Zenith Sigil's recipe is there (JEI shows it by itself).
     */
    @GameTest(template = CoreTests.FLOOR, batch = TEXTS)
    public static void jeiFindsTheZenithAtTheAscensionAltar(GameTestHelper h) {
        List<Item> catalysts = BossSummons.summoningBlocks().stream().map(ItemLike::asItem).toList();
        CoreTests.eq(h, 11, catalysts.size(), "ten summoning blocks and the Ascension Altar");
        h.assertTrue(catalysts.contains(Abyss.ASCENSION_ALTAR.get().asItem()), "the Ascension Altar summons the First Ascendant");
        for (BossSummons.Summon s : BossSummons.all()) {
            if (s.inputs().isEmpty()) continue; // the Ender Dragon: no block
            Item block = s.inputs().get(0).get().getItem();
            h.assertTrue(catalysts.contains(block), "the summon page's block is a catalyst: " + block);
        }
        var recipe = h.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "zenith_sigil"));
        h.assertTrue(recipe.isPresent(), "the Zenith Sigil's recipe (run runData?)");
        h.assertTrue(recipe.get().value().getResultItem(h.getLevel().registryAccess()).is(Ascendant.ZENITH_SIGIL.get()), "it makes a Zenith Sigil");
        h.succeed();
    }

    /**
     * Decision J ("dodge twice"): in the Void realm his first shadow is announced on the action bar, and only the first:
     * Verdict's shadow brings the line, the lunge's shadow (it strikes: 24 and 24 again) brings none.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TEXTS, timeoutTicks = 320)
    public static void theShadowIsAnnouncedOnce(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 3);
        ServerPlayer p = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        AscendantKitTests.target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        float[] before = {0};
        h.runAfterDelay(START, () -> {
            CoreTests.eq(h, 0, count(p, SHADOW_HINT), "no shadow yet, no line");
            k.forceAttack("verdict", p);
        });
        h.runAfterDelay(START + FirstAscendant.VERDICT_WINDUP + FirstAscendant.VERDICT_ACTIVE + 2,
                () -> CoreTests.eq(h, 1, count(p, SHADOW_HINT), "his first shadow is announced"));
        int lunge = START + FirstAscendant.VERDICT_WINDUP + FirstAscendant.SHADOW_DELAY + 20;
        h.runAfterDelay(lunge, () -> {
            Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(AscendantKitTests.AT)); // back where he started: Verdict leapt to p
            k.moveTo(at.x, at.y, at.z, 180, 0);
            before[0] = dealt[0];
            k.forceAttack("ascendant_lunge", p);
        });
        h.runAfterDelay(lunge + FirstAscendant.LUNGE_WINDUP + FirstAscendant.LUNGE_ACTIVE + FirstAscendant.SHADOW_DELAY + 5, () -> {
            AscendantKitTests.near(h, before[0] + 2 * AscendantDamage.LUNGE, dealt[0], "the lunge and its shadow struck: a second shadow fell");
            CoreTests.eq(h, 1, count(p, SHADOW_HINT), "announced once, not at every shadow");
            h.succeed();
        });
    }

    /** The arguments of a line (%s, %1$s, %d), sorted: both languages must take the same. */
    private static List<String> arguments(String line) {
        List<String> out = new ArrayList<>();
        Matcher m = ARGUMENT.matcher(line);
        while (m.find()) out.add(m.group());
        Collections.sort(out);
        return out;
    }

    /** How many system lines with this key a test player was sent (its connection keeps every packet; Bosses2Tests.received). */
    static int count(ServerPlayer p, String key) {
        if (!(p.connection.getConnection().channel() instanceof EmbeddedChannel channel)) return -1;
        int n = 0;
        for (Object o : channel.outboundMessages()) {
            if (o instanceof ClientboundSystemChatPacket chat && chat.content().getContents() instanceof TranslatableContents t
                    && t.getKey().equals(key)) n++;
        }
        return n;
    }
}
```

Before running, check these names against Tasks 6 to 15 as built, and use the built ones if they differ (and say so in the report):
- `FirstAscendant.Element`;
- `VERDICT_WINDUP`, `VERDICT_ACTIVE`, `LUNGE_WINDUP`, `LUNGE_ACTIVE`, `SHADOW_DELAY`;
- `AscendantDamage.LUNGE`;
- `AscendantKitTests.AT`, `FRONT`, `knight`, `victim`, `target`, `near`;
- `Realm.key()`.

If the list's real length differs, it is because an earlier task added or renamed a line. In that case, put the real keys on the list, fix the expected length and its message, and name the change in the report.

- [ ] **Step 2: Run the batch and watch it fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_texts:' > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t22/fail.log 2>&1; tail -30 /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t22/fail.log`
Expected: the compilation fails with `cannot find symbol` for `summoningBlocks()` in `AscendantTextTests`.

- [ ] **Step 3: `BossSummons.summoningBlocks()`**

In `src/main/java/com/celestialascent/boss/BossSummons.java` (CRLF), after the method `book(Summon s)` add:

```java
    /**
     * The blocks a boss is summoned with (and the Abyssal Beacon, the Void Sovereign's), in ladder order: JEI shows each
     * as a catalyst of the summon and ascension pages. B3a: the Ascension Altar, the First Ascendant's, is the eleventh.
     */
    public static List<ItemLike> summoningBlocks() {
        List<ItemLike> out = new ArrayList<>();
        for (Element e : Element.values()) out.add(Titans.ALTARS.get(e).get());
        out.add(Empire.PYLON.get());
        out.add(Empire.THRONE.get());
        SummonAltarBlock.ALL.forEach(altar -> out.add(altar.get()));
        out.add(Abyss.ABYSSAL_BEACON.get());
        out.add(Abyss.ASCENSION_ALTAR.get());
        return List.copyOf(out);
    }
```

(`SummonAltarBlock` is in the same package; every other name is already imported.)

- [ ] **Step 4: The JEI plugin**

In `src/main/java/com/celestialascent/compat/jei/CelestialJeiPlugin.java` (CRLF), `registerRecipeCatalysts`, replace:

```java
        // The ten summoning blocks (the beacon is the Void Sovereign's) serve the summon page and, as a tier is chosen there, the ascension page.
        List<net.minecraft.world.level.ItemLike> summoning = new ArrayList<>();
        for (var altar : Titans.ALTARS.values()) summoning.add(altar.get());
        summoning.add(Empire.PYLON.get());
        summoning.add(Empire.THRONE.get());
        for (Supplier<? extends Block> altar : SummonAltarBlock.ALL) summoning.add(altar.get());
        summoning.add(com.celestialascent.abyss.Abyss.ABYSSAL_BEACON.get());
        for (var block : summoning) {
            registration.addRecipeCatalyst(block, SummonCategory.TYPE);
            registration.addRecipeCatalyst(block, AscensionCategory.TYPE);
        }
```

with:

```java
        // The summoning blocks (BossSummons.summoningBlocks: the beacon is the Void Sovereign's, the Ascension Altar the
        // First Ascendant's) serve the summon page and, as a tier is chosen there, the ascension page.
        for (ItemLike block : BossSummons.summoningBlocks()) {
            registration.addRecipeCatalyst(block, SummonCategory.TYPE);
            registration.addRecipeCatalyst(block, AscensionCategory.TYPE);
        }
```

Then run `grep -n "SummonAltarBlock\|Titans\b" src/main/java/com/celestialascent/compat/jei/CelestialJeiPlugin.java`. Delete the imports of `com.celestialascent.boss.SummonAltarBlock` and `com.celestialascent.titans.Titans` if nothing else in the file uses them. Keep `Supplier`, `Block` and `ArrayList`: the file still uses them.

In `registerRecipes`, after `info(registration, List.of(new ItemStack(com.celestialascent.trial.TrialItems.TRIAL_ALTAR.get())), "trial_altar");` add:

```java
        // B3a: the Zenith Sigil (its recipe shows by itself).
        info(registration, List.of(new ItemStack(com.celestialascent.ascendant.Ascendant.ZENITH_SIGIL.get())), "zenith_sigil");
```

- [ ] **Step 5: The shadow's hint, once a fight**

In `src/main/java/com/celestialascent/ascendant/FirstAscendant.java`, next to `SHADOW_DELAY` (Task 14), add:

```java
    /** Whether the shadow's line was shown this fight (decision J: "dodge twice"): once, with his first shadow. Not saved. */
    private boolean shadowHinted;
```

In `leaveShadow`, right after `if (phase() != 3) return;`, insert:

```java
        if (!shadowHinted) {
            shadowHinted = true;
            hint("void_shadow");
        }
```

- [ ] **Step 6: The texts**

In `LangGen.firstAscendant()`, after the `void_grasp` hint, add:

```java
        add("message.celestialascent.hint.void_shadow", "Each blow leaves a shadow that strikes again: dodge twice");
```

In `LangGenDe.firstAscendant()`, after the `void_grasp` hint, add:

```java
        de("message.celestialascent.hint.void_shadow", "Jeder Schlag hinterlässt einen Schatten, der erneut zuschlägt: weicht zweimal aus");
```

In `LangGen.zenith()`, add:

```java
        add("jei.celestialascent.info.zenith_sigil", "Opens the way to the Zenith. Use it on the Ascension Altar once you have beaten the Void Sovereign: you and everyone within 8 blocks who has beaten it too ascend to a throne of your own to face the First Ascendant.\n\nEach ascent takes one sigil; from tier II on, the tier's cost is paid as well, as for any summon. A lost fight spends it; an ascent called off by a server stop or crash gives it back.\n\nMade from Titan Shards, Stardust, Void Essence, Imperial Plating and a gold ingot.");
```

In `LangGenDe.zenith()`, add:

```java
        de("jei.celestialascent.info.zenith_sigil", "Öffnet den Weg zum Zenit. Benutze es am Aufstiegsaltar, sobald du den Leerenherrscher besiegt hast: Du und jeder im Umkreis von 8 Blöcken, der ihn ebenfalls besiegt hat, steigt zu einem eigenen Thron auf, um dem Ersten Aufgestiegenen gegenüberzutreten.\n\nJeder Aufstieg kostet ein Siegel; ab Stufe II kommen die Kosten der Stufe hinzu, wie bei jeder Beschwörung. Ein verlorener Kampf verbraucht es, ein durch einen Serverstopp oder Absturz abgebrochener Aufstieg gibt es zurück.\n\nHergestellt aus Titanensplittern, Sternenstaub, Leerenessenz, Imperialer Panzerplatte und einem Goldbarren.");
```

(Like the B2a and B2b info pages: paragraphs separated by `\n\n`. "8 Blöcken" follows the German number rules: it has no decimal and no %.)

- [ ] **Step 7: Datagen**

Run: `./gradlew runData`, then `git status --short`.
Expected besides this task's sources: ` M src/generated/resources/assets/celestialascent/lang/de_de.json` and ` M src/generated/resources/assets/celestialascent/lang/en_us.json`, nothing else.

- [ ] **Step 8: Run the batch and watch it pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_texts:'`
Expected: `All 3 required tests passed :)`.

- [ ] **Step 9: Mutation check**

1. In `BossSummons.summoningBlocks()` delete `out.add(Abyss.ASCENSION_ALTAR.get());`. Run `./gradlew runGameTestServer -PtestOnly='^b3a_texts:'`.
   Expected: FAIL in `jeiFindsTheZenithAtTheAscensionAltar` ("ten summoning blocks and the Ascension Altar": expected 11, was 10). Restore.
2. In `leaveShadow` delete `shadowHinted = true;`. Run the batch.
   Expected: FAIL in `theShadowIsAnnouncedOnce` ("announced once, not at every shadow": expected 1, was 2). Restore.
3. In `LangGenDe.firstAscendant()`, replace the German of `message.celestialascent.hint.void_shadow` with the English line. Run `./gradlew runData`, then the batch.
   Expected: FAIL in `everyLineOfHisIsInBothLanguages` ("German of its own for message.celestialascent.hint.void_shadow"). Restore, then run `./gradlew runData` again. The batch: 3 pass.

- [ ] **Step 10: The full suite**

Run: `./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t22/suite.log 2>&1; grep -n "required tests passed\|tests failed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t22/suite.log`
Expected: `All 1772 required tests passed :)`.

- [ ] **Step 11: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: exactly these, nothing else:

```
 M src/generated/resources/assets/celestialascent/lang/de_de.json
 M src/generated/resources/assets/celestialascent/lang/en_us.json
 M src/main/java/com/celestialascent/ascendant/FirstAscendant.java
 M src/main/java/com/celestialascent/boss/BossSummons.java
 M src/main/java/com/celestialascent/compat/jei/CelestialJeiPlugin.java
 M src/main/java/com/celestialascent/datagen/LangGen.java
 M src/main/java/com/celestialascent/datagen/LangGenDe.java
?? src/main/java/com/celestialascent/test/AscendantTextTests.java
```

- [ ] **Step 12: Encodings check** (header). Expected: `all touched text files are strict UTF-8`. Also check that the four CRLF files are still CRLF only. Run `python -c "import pathlib;[print(f, pathlib.Path(f).read_bytes().count(b'\n')-pathlib.Path(f).read_bytes().count(b'\r\n')) for f in ['src/main/java/com/celestialascent/boss/BossSummons.java','src/main/java/com/celestialascent/compat/jei/CelestialJeiPlugin.java','src/main/java/com/celestialascent/datagen/LangGen.java','src/main/java/com/celestialascent/datagen/LangGenDe.java']]"`. Expected: `0` after each.

- [ ] **Step 13: Commit**

Message file `...\scratchpad\b3a\t22\msg.txt`:

```
B3a Task 22: his texts in both languages, JEI's summoning blocks, the shadow's hint

Decision J: the shadow's "dodge twice" line, shown once a fight with his
first shadow; every key B3a builds checked in English and German (its own
German, the same arguments, the numbers by medium). JEI: the summoning
blocks come from BossSummons.summoningBlocks(), the Ascension Altar the
eleventh; the Zenith Sigil gets an info page.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/test/AscendantTextTests.java src/main/java/com/celestialascent/boss/BossSummons.java src/main/java/com/celestialascent/compat/jei/CelestialJeiPlugin.java src/main/java/com/celestialascent/ascendant/FirstAscendant.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/generated/resources/assets/celestialascent/lang/en_us.json src/generated/resources/assets/celestialascent/lang/de_de.json && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t22/msg.txt`

---

### Task 23: The showcase in the real Zenith

**Spec:** §4.4 (the real dimension is checked in the dev world's showcase). **Decisions:** M (the showcase in the real Zenith), K (checking), B (the dimension's checks a GameTest cannot make).

These shots come from the real dimension, through the real start: the Ascension Altar on the stage, a Zenith Sigil in hand, and `ZenithStart.start`. The section covers:
- the arrival with the Zenith's bar and the bound sky's line;
- his intro card;
- in English and German, the HUD shots of the arrival, the intro card and the items;
- each realm from above, and the knight up close with his gem;
- the Elements blade in its four elements;
- each of his twelve attacks, frozen on its impact tick;
- each realm's signature;
- the three realm changes;
- the break and his death, the return line, the throne after the fight;
- the items (his sigil, his Spark, his splitter and a trophy);
- JEI's summon page and the sigil's info page.

The arrival logs the dev-world checks a GameTest cannot make.

The Stars realm's shots (the realm from above and the constellation) show the darkened sky: the client fades the stars and nebulae once he is in the Stars realm (Task 13; coordinator's answers 11 and 37).

The section leaves out the gallery (the plan does not touch it: the coordinator builds the gallery's section "B3a" from these shots after this task, coordinator's answer 9) and B3b's parts (the break's islands and the ultimate). It also leaves out the per-boss extras of LANE-GUIDE §7 that the preview renders of Tasks 17 to 19 already cover (blends, plain deaths, stagger, walk loops). See the planner's notes.

**Files:**
- Modify: `src/main/java/com/celestialascent/client/Showcase.java` (CRLF: `b3aShots()` and its helpers, its call in `build()`, two JEI steps in `jeiSteps()`)

- [ ] **Step 1: The call**

In `Showcase.build()`, after `b2bShots();` insert `b3aShots();` on its own line (before `FxShowcase.build();`). Add `import com.celestialascent.ascendant.FirstAscendant;` to the imports.

- [ ] **Step 2: The section**

Insert before the line `    // ------------------------------------------------------------------ the Storm Titan (Titans lane)`:

```java
    // ------------------------------------------------------------------ B3a: the Zenith and the knight

    /** Where the B3a shots put the Ascension Altar on the stage (the B2b altar's spot), facing north: the camera stands north of it. */
    private static final BlockPos B3A_ALTAR = new BlockPos(0, 200, 2);
    /** TrialTimings.ZENITH's arrival (the altar's start uses it): the ticks from the start to the knight on the dais. */
    private static final int B3A_ARRIVAL = 100;
    /** From the start to the arrival shot (the bar and the bound sky's line), and from his spawn to the intro shot (the card). */
    private static final int B3A_ARRIVAL_SHOT = 20, B3A_CARD = 50;
    /** The health each push leaves him at: past the Elements', the Ender and the Stars thresholds (0.85, 0.70, 0.55). */
    private static final float[] B3A_PUSH = {0.80f, 0.65f, 0.50f};
    /** How long a frozen attack shot waits: past the latest impact tick of his attacks plus a shadow's half, so its /tick step is done. */
    private static final int B3A_FROZEN_WAIT = 70;
    /** His four realms' keys, in phase order (zenith.Realm). */
    private static final String[] B3A_REALMS = {"elements", "ender", "stars", "void"};
    /** What b3aGrant changed, kept by its first call and given back by b3aGiveBack; null: nothing taken. */
    private static List<ResourceLocation> b3aKillsBefore;
    private static Integer b3aTierBefore;

    /**
     * B3a, in the real Zenith through the real start. In English and German: the Ascension Altar on the stage with a Zenith
     * Sigil in hand; the ascent started as the altar's use starts it (ZenithStart.start); the arrival on the pad with the
     * Zenith's bar and the bound sky's line; the knight rising on the dais with his card; the items. In English, without
     * the HUD (the creative camera flies, nothing targets it, so he stands still and every shot forces what he does): each
     * realm from above and the knight up close with his realm's gem lit; the Elements blade in its four elements; every
     * attack of his frozen on its impact tick; each realm's signature (the pylon beam, a constellation, the void holes, a
     * shadow); in the Stars realm the sky's stars are dimmed (coordinator answers 11 and 37: the client fades them once he
     * is in it, and both Stars shots come long after the fade); the three realm changes with their cards (HUD); the break and his death; the return line (HUD); the throne
     * after the fight. The arrival logs the dev-world checks a GameTest cannot make: the Zenith level is loaded, its sky,
     * the starry sky for the weapons and the Stellar set, the sigil paid, the sky bound on the camera. Every step is
     * named b3a_* or hud_b3a_*, so -PshowcaseOnly="(hud_)?b3a_.*" runs exactly these.
     */
    private static void b3aShots() {
        for (String suffix : new String[]{"", "_de"}) {
            b3aArrival(suffix);
            if (suffix.isEmpty()) b3aTour();
            b3aEndRun(suffix);
            ResourceLocation knight = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "first_ascendant");
            STEPS.add(new Step(25, p -> client(() -> Minecraft.getInstance().setScreen(new WeaponShowcase.TooltipBoard(List.of(
                    new net.minecraft.world.item.ItemStack(com.celestialascent.ascendant.Ascendant.ZENITH_SIGIL.get()),
                    new net.minecraft.world.item.ItemStack(com.celestialascent.ascendant.Ascendant.SPARK_OF_THE_FIRST.get()),
                    com.celestialascent.boss.ascension.AscensionItems.splitter(knight, 1),
                    com.celestialascent.boss.ascension.AscensionItems.trophy(knight, AscensionTier.I))))),
                    "hud_b3a_items" + suffix, 0, 0, CameraType.FIRST_PERSON));
            STEPS.add(new Step(5, p -> client(() -> Minecraft.getInstance().setScreen(null)), "b3a_items_closed" + suffix, 0, 0,
                    CameraType.FIRST_PERSON));
        }
        STEPS.add(new Step(10, p -> {
            b3aGiveBack(p);
            b2aGiveBack(p);
            client(() -> {
                Minecraft.getInstance().setScreen(null);
                Minecraft.getInstance().gameRenderer.setRenderHand(true);
                if (languageBefore != null) language(languageBefore);
                languageBefore = null;
            });
        }, "b3a_give_back", 0, 0, CameraType.FIRST_PERSON));
    }

    /** The stage, the start, the arrival and the intro card (decisions I, D4, G): one ascent per language. */
    private static void b3aArrival(String suffix) {
        // The stage: the Ascension Altar on quartz, the camera north of it facing it, in survival (the sigil is paid) but
        // unhurtable, a Zenith Sigil in its hand; the Void Sovereign's kill (who may ascend), not the knight's (his full
        // intro with its card).
        STEPS.add(new Step(40, p -> {
            cmd(p, "tick unfreeze");
            b2aTake(p);
            p.getInventory().clearContent(); // the English ascent's payout gone (b2aTake kept the player's own inventory at its first call)
            discardBosses(p);
            cmd(p, "execute in minecraft:overworld run tp @s 0.5 200 -0.5 0 20");
            cmd(p, "kill @e[type=!minecraft:player]");
            cmd(p, "fill -24 200 -12 24 212 24 minecraft:air");
            cmd(p, "fill -24 199 -12 24 199 24 minecraft:smooth_quartz");
            cmd(p, "time set 6000");
            b3aGrant(p);
            p.server.overworld().setBlock(B3A_ALTAR, com.celestialascent.abyss.Abyss.ASCENSION_ALTAR.get().defaultBlockState(), 3);
            p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            p.getAbilities().invulnerable = true; // his blows leave the camera be
            p.onUpdateAbilities();
            p.getInventory().setItem(p.getInventory().selected,
                    new net.minecraft.world.item.ItemStack(com.celestialascent.ascendant.Ascendant.ZENITH_SIGIL.get()));
            p.inventoryMenu.broadcastChanges();
            client(() -> {
                Minecraft.getInstance().gameRenderer.setRenderHand(true);
                if (suffix.equals("_de")) {
                    if (languageBefore == null) languageBefore = Minecraft.getInstance().options.languageCode;
                    language("de_de");
                }
            });
        }, "hud_b3a_setup" + suffix, 0, 20, CameraType.FIRST_PERSON));
        // The start, as the altar's use with a sigil starts it: the camera lands on the pad facing the throne; the Zenith's
        // bar counts down to the knight ("The First Ascendant · 4 s"), the bound sky's line on the action bar. No hand in
        // the Zenith's shots (given back at the end). The dev-world checks go to the log.
        step(B3A_ARRIVAL_SHOT, "hud_b3a_arrival" + suffix, 180, 0, CameraType.FIRST_PERSON, p -> {
            client(() -> Minecraft.getInstance().gameRenderer.setRenderHand(false));
            var log = com.mojang.logging.LogUtils.getLogger();
            ServerLevel zenith = p.server.getLevel(Travel.ZENITH);
            log.info("[Showcase] b3a: the Zenith is loaded: {}", zenith != null);
            TrialRun run = com.celestialascent.zenith.ZenithStart.start(p, B3A_ALTAR);
            if (run == null) {
                log.warn("[Showcase] b3a: the ascent did not start (the refusal is on the action bar)");
                return;
            }
            log.info("[Showcase] b3a: the ascent started: kind {}, arena {} at {}; the sigil paid: {}", run.kind(), run.arena().kind(),
                    run.centre(), p.getInventory().countItem(com.celestialascent.ascendant.Ascendant.ZENITH_SIGIL.get()) == 0);
            if (zenith == null) return;
            log.info("[Showcase] b3a: the Zenith's sky: effects {}, fixed time {}, sky light {}; starry sky for the weapons {}, the Stellar set {}; the camera in {} at {}",
                    zenith.dimensionType().effectsLocation(), zenith.dimensionType().fixedTime(), zenith.dimensionType().hasSkyLight(),
                    com.celestialascent.weapons.WeaponAbilities.starrySky(zenith), com.celestialascent.stars.StellarAbilities.underNightSky(p),
                    p.level().dimension().location(), p.position());
        });
        // He rises from the throne on the dais: his intro, 50 ticks in (the card "FIRST ASCENDANT" over "Fallen Crown of
        // the Four Realms"); the camera a few steps up the south island. The bound sky checked on the camera (survival).
        step(B3A_ARRIVAL - B3A_ARRIVAL_SHOT + B3A_CARD, "hud_b3a_intro" + suffix, 180, -2, CameraType.FIRST_PERSON, p -> {
            b2bLook(p, 0.5, 0, 12.5, 180, -2);
            var flight = p.getAttribute(net.neoforged.neoforge.common.NeoForgeMod.CREATIVE_FLIGHT);
            com.mojang.logging.LogUtils.getLogger().info("[Showcase] b3a: the sky bound on the camera: {} (the modifier {}, may fly {})",
                    com.celestialascent.ascendant.SkyBinding.bound(p),
                    flight != null && flight.getModifier(com.celestialascent.ascendant.SkyBinding.MODIFIER) != null, p.getAbilities().mayfly);
        });
    }

    /** His fight on the throne, in English: the camera creative and flying, so neither he nor his echoes target it. */
    private static void b3aTour() {
        // The intro over, the knight on his home (the middle) facing south; his realm's beats and echoes free to come.
        step(20, "b3a_tour_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            b2aMode(p);
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            if (k.inScene()) k.skipIntro();
            k.quiet(false);
            b3aHome(k);
        });
        for (int r = 0; r < B3A_REALMS.length; r++) {
            int realm = r;
            String key = B3A_REALMS[r];
            if (r > 0) {
                // A blow past the threshold: his realm torn down, the TRANSITION (70 ticks) with its card, 35 ticks in.
                step(35, "hud_b3a_transition_" + key, 0, 0, CameraType.FIRST_PERSON, p -> {
                    cmd(p, "tick unfreeze");
                    FirstAscendant k = b3aKnight(p);
                    if (k == null) return;
                    k.quiet(false); // the next realm brings its echoes
                    b3aHome(k);
                    k.setHealth(k.getMaxHealth() * B3A_PUSH[realm - 1]);
                    b3aFront(p, k, 7, 2.5);
                });
            }
            // The realm from above the south rim, inside the run's box, 20 ticks after its TRANSITION (before his first beam and
            // holes at 40, so the step after holds them in time; the Stars sky has faded by then): its floor, its lamp lit,
            // the echoes it brought.
            step(r == 0 ? 40 : 35 + 20, "b3a_realm_" + key, 180, 50, CameraType.FIRST_PERSON, p -> {
                cmd(p, "tick unfreeze");
                b2bLook(p, 0.5, 34, 30.5, 180, 50);
            });
            // Up close at his crown's height: the gem of his realm lit, his realm's idle. Then his scheduled beats held,
            // so the shots below show only what they force.
            step(20, "b3a_knight_" + key, 0, 0, CameraType.FIRST_PERSON, p -> {
                if (realm == 2) client(() -> com.mojang.logging.LogUtils.getLogger().info("[Showcase] b3a: the star field in the Stars realm: {} (StarsSky.DIM {})",
                        ZenithSky.factor(), com.celestialascent.ascendant.StarsSky.DIM));
                FirstAscendant k = b3aKnight(p);
                if (k == null) return;
                b3aHome(k);
                b3aFront(p, k, 4.5, 2.6);
                k.quiet(true);
            });
            switch (realm) {
                case 0 -> b3aBlades();
                case 1 -> b3aBeam();
                case 2 -> b3aConstellation();
                default -> b3aVoid();
            }
            for (String id : b3aMoves(realm)) b3aAttack(id);
        }
        b3aDeath();
    }

    /** The moves of a realm phase: the base kit with the Elements' pair in the first, then each realm's own pair. */
    private static List<String> b3aMoves(int realm) {
        return switch (realm) {
            case 0 -> {
                List<String> moves = new ArrayList<>(FirstAscendant.BASE_KIT);
                moves.addAll(FirstAscendant.ELEMENTS_MOVES);
                yield moves;
            }
            case 1 -> FirstAscendant.ENDER_MOVES;
            case 2 -> FirstAscendant.STARS_MOVES;
            default -> FirstAscendant.VOID_MOVES;
        };
    }

    /** The Elements realm's blade in each of its four elements (spec §2.2 phase 1): the knight up close at his sword's height. */
    private static void b3aBlades() {
        for (FirstAscendant.Element e : FirstAscendant.Element.values()) {
            step(15, "b3a_blade_" + e.name().toLowerCase(java.util.Locale.ROOT), 0, 0, CameraType.FIRST_PERSON, p -> {
                FirstAscendant k = b3aKnight(p);
                if (k == null) return;
                k.forceElement(e);
                b3aHome(k);
                b3aFront(p, k, 4, 1.6);
            });
        }
    }

    /**
     * The Ender realm's pylon beam (spec §2.2 phase 2): from the east pylon at a stand in the open, frozen halfway through
     * its warning (the line), then two ticks after it fires (the beam and its afterglow), seen from behind the stand.
     */
    private static void b3aBeam() {
        step(15, "b3a_ender_beam_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            b3aStand(p, 6, 8);
            b3aAim(p, 4.5, 5, 20.5, 20, 1, 2);
        });
        step(FirstAscendant.BEAM_WARNING + 15, "b3a_ender_beam_warning", 0, 0, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            TrialRun run = b2bRun(p);
            if (k == null || run == null) return;
            BlockPos c = run.centre();
            Vec3 from = new Vec3(c.getX() + FirstAscendant.PYLONS[0][0] + 0.5, c.getY(), c.getZ() + FirstAscendant.PYLONS[0][1] + 0.5);
            Vec3 to = new Vec3(c.getX() + 6.5, c.getY(), c.getZ() + 8.5);
            k.beam(from, to.subtract(from).normalize());
            cmd(p, "tick freeze");
            cmd(p, "tick step " + FirstAscendant.BEAM_WARNING / 2);
        });
        step(FirstAscendant.BEAM_WARNING + 15, "b3a_ender_beam", 0, 0, CameraType.FIRST_PERSON,
                p -> cmd(p, "tick step " + (FirstAscendant.BEAM_WARNING - FirstAscendant.BEAM_WARNING / 2 + 2)));
    }

    /** The Stars realm's constellation (spec §2.2 phase 3): its stars and lines from high above, halfway through its warning. */
    private static void b3aConstellation() {
        step(15, "b3a_stars_constellation_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            b2bLook(p, 0.5, 44, 22.5, 180, 62);
        });
        step(FirstAscendant.CONSTELLATION_WARNING / 2 + 15, "b3a_stars_constellation", 180, 62, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            k.constellation(FirstAscendant.Constellation.draw(7L, 1), FirstAscendant.CONSTELLATION_WARNING);
            cmd(p, "tick freeze");
            cmd(p, "tick step " + FirstAscendant.CONSTELLATION_WARNING / 2);
        });
    }

    /**
     * The Void realm (spec §2.2 phase 4): two holes in the cracked outer ring, frozen 3 ticks after they open; then a
     * shadow: Verdict on a stand, frozen halfway between its slam and its shadow, the ring's shadow dark where the wave ran.
     */
    private static void b3aVoid() {
        step(15, "b3a_void_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            b2bLook(p, 0.5, 20, 36.5, 180, 40);
        });
        step(FirstAscendant.HOLE_WARNING + 20, "b3a_void_holes", 180, 40, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            TrialRun run = b2bRun(p);
            if (k == null || run == null) return;
            BlockPos c = run.centre();
            k.openHoles(List.of(c.offset(-6, 0, 24), c.offset(6, 0, 24)));
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (FirstAscendant.HOLE_WARNING + 3));
        });
        step(15, "b3a_void_shadow_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            b3aHome(k);
            b3aStand(p, 0, 6);
            b2bLook(p, 0.5, 18, 22.5, 180, 50);
        });
        step(B3A_FROZEN_WAIT, "b3a_void_shadow", 180, 50, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            var stand = b3aTarget(p);
            if (k == null || stand == null) return;
            k.setTarget(stand);
            k.forceAttack("verdict", stand);
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (k.attack("verdict").impactTick() + 1 + FirstAscendant.SHADOW_DELAY / 2));
        });
    }

    /**
     * One attack of his frozen on its impact tick (LANE-GUIDE §7: the timing from the boss), at a stand 6 blocks in front
     * of him, seen from a three-quarter view at a little over a player's eye height.
     */
    private static void b3aAttack(String id) {
        step(15, "b3a_attack_" + id + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            b3aHome(k);
            b3aStand(p, 0, 6);
            b3aAim(p, -8.5, 3.5, 11.5, 0.5, 1.5, 3);
        });
        step(B3A_FROZEN_WAIT, "b3a_attack_" + id, 0, 0, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            var stand = b3aTarget(p);
            if (k == null || stand == null) return;
            k.setTarget(stand);
            k.forceAttack(id, stand);
            cmd(p, "tick freeze");
            cmd(p, "tick step " + (k.attack(id).impactTick() + 1));
        });
    }

    /** The break (decision A): a blow past 40 % ends him with his DEATH scene and his loot; the return; the throne after. */
    private static void b3aDeath() {
        step(40, "b3a_death", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            b3aHome(k);
            b3aFront(p, k, 7, 2.5);
            k.setHealth(k.getMaxHealth() * 0.41f);
            k.invulnerableTime = 0;
            k.hurt(p.damageSources().playerAttack(p), 1e6f); // the 8 % cap still takes him past 40 %
        });
        // After his DEATH scene (140 ticks) and the payout: the Spark in the camera's hotbar, the return on the action bar.
        step(160, "hud_b3a_return", 180, 0, CameraType.FIRST_PERSON, p -> b2bLook(p, 0.5, 0, 14.5, 180, 0));
        // The throne after the fight, as before it: the Void realm's cracks gone, every lamp dark, no echo left.
        step(20, "b3a_zenith_after", 180, 50, CameraType.FIRST_PERSON, p -> b2bLook(p, 0.5, 34, 30.5, 180, 50));
    }

    /** The ascent ends (the arena swept, his edits restored, its chunks let go, the slot free); the camera back beside the altar. */
    private static void b3aEndRun(String suffix) {
        step(40, "b3a_end" + suffix, 0, 20, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            TrialRun run = b2bRun(p);
            if (run == null) return;
            TrialFlow.end(p.server, run);
            TrialFlow.returnToAltar(p, run.altar());
            com.mojang.logging.LogUtils.getLogger().info("[Showcase] b3a: the ascent ended; the camera in {} at {}, the sky bound: {}",
                    p.level().dimension().location(), p.position(), com.celestialascent.ascendant.SkyBinding.bound(p));
        });
    }

    /** The camera player's run's knight, or null (no run, or not yet on the dais). */
    private static FirstAscendant b3aKnight(ServerPlayer p) {
        TrialRun run = b2bRun(p);
        ServerLevel level = run == null ? null : p.server.getLevel(run.level());
        return level != null && run.currentBoss(level) instanceof FirstAscendant k ? k : null;
    }

    /** Puts the knight on his home (the arena's middle), facing south, still. */
    private static void b3aHome(FirstAscendant k) {
        BlockPos c = k.home();
        k.moveTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 0, 0);
        k.setYHeadRot(0);
        k.setYBodyRot(0);
        k.setDeltaMovement(Vec3.ZERO);
    }

    /** The camera {@code dist} blocks in front of the knight, {@code up} over his feet, looking at his chest. */
    private static void b3aFront(ServerPlayer p, FirstAscendant k, double dist, double up) {
        double yaw = Math.toRadians(k.getYRot());
        double x = k.getX() - Math.sin(yaw) * dist, z = k.getZ() + Math.cos(yaw) * dist;
        b3aLookAt(p, x, k.getY() + up, z, k.getX(), k.getY() + k.getBbHeight() * 0.7, k.getZ());
    }

    /** The camera at C + (dx, dy, dz) of its run's arena, looking at C + (tx, ty, tz). */
    private static void b3aAim(ServerPlayer p, double dx, double dy, double dz, double tx, double ty, double tz) {
        TrialRun run = b2bRun(p);
        if (run == null) return;
        BlockPos c = run.centre();
        b3aLookAt(p, c.getX() + dx, c.getY() + dy, c.getZ() + dz, c.getX() + tx, c.getY() + ty, c.getZ() + tz);
    }

    /** The camera at (x, y, z) of its own level, looking at (tx, ty, tz) (as {@link #look}, in any level). */
    private static void b3aLookAt(ServerPlayer p, double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x, dy = ty - y, dz = tz - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        p.teleportTo(p.serverLevel(), x, y, z, yaw, pitch);
        p.resetFallDistance();
    }

    /** A plain armor stand at C + (dx, 0, dz), facing north (his target); the one before it is removed. */
    private static void b3aStand(ServerPlayer p, double dx, double dz) {
        TrialRun run = b2bRun(p);
        if (run == null) return;
        ServerLevel level = p.serverLevel();
        BlockPos c = run.centre();
        for (var old : level.getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class,
                new net.minecraft.world.phys.AABB(c).inflate(40))) old.discard();
        var stand = net.minecraft.world.entity.EntityType.ARMOR_STAND.create(level);
        if (stand == null) return;
        stand.moveTo(c.getX() + dx + 0.5, c.getY(), c.getZ() + dz + 0.5, 180, 0);
        level.addFreshEntity(stand);
    }

    /** The stand {@link #b3aStand} put up, or null. */
    private static net.minecraft.world.entity.decoration.ArmorStand b3aTarget(ServerPlayer p) {
        TrialRun run = b2bRun(p);
        if (run == null) return null;
        return p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class,
                new net.minecraft.world.phys.AABB(run.centre()).inflate(40)).stream().findFirst().orElse(null);
    }

    /**
     * For the shots: the Void Sovereign's kill (who may ascend) without the First Ascendant's (his full intro and card), his
     * highest tier as before the shots. The first call keeps what it changes; every call sets it again (the first ascent's
     * win records his kill). {@link #b3aGiveBack} gives it back.
     */
    private static void b3aGrant(ServerPlayer p) {
        ResourceLocation sovereign = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "void_sovereign");
        ResourceLocation knight = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "first_ascendant");
        if (b3aKillsBefore == null) {
            b3aKillsBefore = new ArrayList<>(Progress.get(p).kills());
            b3aTierBefore = AscensionProgress.highest(p, knight);
        }
        List<ResourceLocation> kills = new ArrayList<>(b3aKillsBefore);
        kills.remove(knight);
        if (!kills.contains(sovereign)) kills.add(sovereign);
        setKills(p, kills);
        AscensionProgress.set(p, knight, b3aTierBefore);
    }

    /** Gives back what {@link #b3aGrant} changed and takes the altar away (nothing if it changed nothing). */
    private static void b3aGiveBack(ServerPlayer p) {
        if (b3aKillsBefore == null) return;
        setKills(p, b3aKillsBefore);
        AscensionProgress.set(p, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "first_ascendant"), b3aTierBefore);
        p.server.overworld().setBlock(B3A_ALTAR, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        b3aKillsBefore = null;
        b3aTierBefore = null;
    }
```

Before compiling, check these names against the code as built (Tasks 4 to 19), and use the built ones if they differ (and say so):
- `FirstAscendant`: `BASE_KIT`, `ELEMENTS_MOVES`, `ENDER_MOVES`, `STARS_MOVES`, `VOID_MOVES`, `Element`, `forceElement`, `beam`, `PYLONS`, `BEAM_WARNING`, `constellation`, `Constellation.draw`, `CONSTELLATION_WARNING`, `openHoles`, `HOLE_WARNING`, `SHADOW_DELAY`, `quiet`;
- `TrialRun.kind()`, `arena().kind()`;
- `SkyBinding.bound`, `MODIFIER`;
- `ZenithSky.factor` and `StarsSky.DIM` (Task 13);
- `ZenithStart.start(ServerPlayer, BlockPos)`;
- `AscensionItems.splitter`, `trophy`.

- [ ] **Step 3: JEI's two pages**

In `jeiSteps()`, after the step whose shot is `"jei_b2a_info_trophy"`, insert:

```java
        // B3a: the First Ascendant's summon (the Ascension Altar and a Zenith Sigil, the Ascension Altar among the catalysts
        // on the left) and the Zenith Sigil's info page.
        STEPS.add(new Step(40, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showSummonsOf(new net.minecraft.world.item.ItemStack(
                com.celestialascent.ascendant.Ascendant.SPARK_OF_THE_FIRST.get()))), "jei_b3a_summon", 0, 30, CameraType.FIRST_PERSON));
        STEPS.add(new Step(40, p -> client(() -> com.celestialascent.compat.jei.JeiShowcase.showInfo(new net.minecraft.world.item.ItemStack(
                com.celestialascent.ascendant.Ascendant.ZENITH_SIGIL.get()))), "jei_b3a_info_sigil", 0, 30, CameraType.FIRST_PERSON));
```

- [ ] **Step 4: Compile**

Run: `./gradlew compileJava`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 5: The full suite** (the client code changes no test)

Run: `./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t23/suite.log 2>&1; grep -n "required tests passed\|tests failed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t23/suite.log`
Expected: `All 1772 required tests passed :)`.

- [ ] **Step 6: The showcase, under the lock**

Write `C:\Users\thesk\AppData\Local\Temp\claude\60eb67a2ef544695\5ce1c9a8-253e-414c-a81f-e4fc326e3965\scratchpad\b3a\t23\run_showcase.sh` (LF):

```bash
#!/usr/bin/env bash
# One showcase run of B3a's shots under the shared lock. The lock's heartbeat lives as long as this script.
set -u
T=/c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t23
cd /c/modwork/ca_feature/bosses2 || exit 2
bash C:/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/tools/fairlock.sh wait b3a "$T/lock.log" || exit 1
rm -rf run/saves/devworld && mkdir -p run/saves && cp -r run/devworld run/saves/devworld
mkdir -p "$T/old_shots" && find run/screenshots -maxdepth 1 -name 'ca_*b3a*' -exec mv {} "$T/old_shots/" \; 2>/dev/null
./gradlew runClient -Pshowcase -PshowcaseOnly='(hud_)?b3a_.*|jei_b3a_.*' > "$T/showcase.log" 2>&1
rc=$?
bash C:/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/tools/fairlock.sh release b3a
exit $rc
```

Run it in the background: `bash /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t23/run_showcase.sh` (Bash with `run_in_background`; wait for its notification, do not poll). While it waits for the lock, `fairlock.sh status` shows the queue.

- [ ] **Step 7: The log's checks**

Run: `grep -n "\[Showcase\] b3a" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t23/showcase.log`
Expected, twice (once per language):
- `the Zenith is loaded: true`;
- `the ascent started: kind ZENITH, arena ZENITH at ...; the sigil paid: true`;
- `the Zenith's sky: effects <the Fallen Stars' effects>, fixed time OptionalLong[18000], ...; starry sky for the weapons true, the Stellar set true; the camera in celestialascent:zenith at ...`;
- `the sky bound on the camera: true (the modifier true, may fly false)`;
- `the ascent ended; the camera in minecraft:overworld at ..., the sky bound: false`.

And once (English): `the star field in the Stars realm: 0.15 (StarsSky.DIM 0.15)` (the dark sky of coordinator's answer 11 has faded fully by the knight's Stars shot).

Also check that the log has no `the ascent did not start` warning and no exception from `Showcase`.

- [ ] **Step 8: Look at every shot**

List them: `ls -la --time-style=+%H:%M run/screenshots/ | grep b3a`. Only shots newer than this run count; the folder is never wiped. Read each with the Read tool and check:

| Shot | What it must show |
|---|---|
| `ca_hud_b3a_setup`, `_de` | the Ascension Altar on quartz, the sigil in the hand |
| `ca_hud_b3a_arrival`, `_de` | the throne arena under the starry sky from the pad; the bar "The First Ascendant · 4 s" / "Der Erste Aufgestiegene · 4 s"; the action bar "The First Ascendant binds the sky." / "Der Erste Aufgestiegene bindet den Himmel." |
| `ca_hud_b3a_intro`, `_de` | the letterbox and the card "FIRST ASCENDANT" / "Fallen Crown of the Four Realms" (DE "ERSTER AUFGESTIEGENER" / "Gefallene Krone der vier Reiche"; the card prints his entity name in capitals, `SceneOverlay.upper`), the knight on the dais |
| `ca_b3a_realm_<realm>` (4) | Elements: ice, prismarine, copper and blackstone quarters; Ender: four pillars, two pylons with their rods; Stars: star glass, and the sky's stars and nebulae dimmed (coordinator answer 11: the client fades them over StarsSky.FADE_TICKS = 40 once he is in the Stars realm); Void: the cracked outer ring, the star field back at full brightness. In each, that realm's gate lamp lit and only that one, plus 2 or 3 tinted, translucent echoes |
| `ca_b3a_knight_<realm>` (4) | his realm's gem lit on the crown, the others dark; his realm's idle pose |
| `ca_b3a_blade_<element>` (4) | the blade in frost blue, tide teal, storm yellow, magma orange |
| `ca_b3a_attack_<id>` (12) | the impact pose with its warning zone where the hit lands, nothing clipping the floor |
| `ca_b3a_ender_beam_warning`, `ca_b3a_ender_beam` | the warning line from the east pylon to the stand; then the beam and its afterglow |
| `ca_b3a_stars_constellation` | 7 stars in a closed loop with chords, round the middle, under the darkened sky (answer 37) |
| `ca_b3a_void_holes`, `ca_b3a_void_shadow` | two open 3 × 3 holes in the ring; the dark ring of Verdict's shadow |
| `ca_hud_b3a_transition_<realm>` (3) | his transition clip, the card "Realm of the Ender" / "Realm of the Stars" / "Realm of the Void" |
| `ca_b3a_death` | his DEATH scene |
| `ca_hud_b3a_return` | the Spark of the First in the hotbar, "Return in 19 s" (or 18) on the action bar |
| `ca_b3a_zenith_after` | the floor as at the arrival: no cracks, no hole, no lamp lit, no echo, the star field at full brightness |
| `ca_hud_b3a_items`, `_de` | Zenith Sigil, Spark of the First with its tooltip line, his splitter (in his colour), his tier I trophy (its miniature) |
| `ca_jei_b3a_summon` | his summon: the Ascension Altar and a Zenith Sigil, "in the Zenith" text; the Ascension Altar among the catalysts |
| `ca_jei_b3a_info_sigil` | the sigil's info text, three paragraphs |

The *_setup shots (except hud_b3a_setup), b3a_end, b3a_items_closed and b3a_give_back need no check (the named setup and cleanup steps write shots too).

What to do with a wrong shot:
- If the showcase is wrong (framing, timing, a step that did nothing), fix the section.
- If the game is wrong (a missing line, a lamp that stays lit, an effect where its hit is not), fix it in this task. Where a GameTest can catch the defect, write that test first, so it fails, then fix.
- If a clip or the model is wrong, fix the art script of Tasks 17 to 19, regenerate, and keep that task's checks passing.

After any fix, rerun Step 6 once. If a shot is still wrong after that rerun, report it rather than rerunning again.

When done, kill every waiter and runner you started: `fairlock.sh status` must not show `b3a`, and no `java` process of this worktree's `runClient` may be left. Copy the run's `ca_*b3a*.png` to `...\scratchpad\b3a\t23\shots\` (the report names them).

- [ ] **Step 9: runData and the tree**

Run: `./gradlew runData` (it must change nothing: the task touches no datagen), then `git status --short`.
Expected: ` M src/main/java/com/celestialascent/client/Showcase.java`, plus the files of any fix from Step 8, nothing else. In particular, no `run/` files: `run/` is ignored.

No mutation check: the task adds no test; the shots are its check.

- [ ] **Step 10: Encodings check** (header); `Showcase.java` keeps its CRLF line endings, with no LF-only line.

- [ ] **Step 11: Commit**

Message file `...\scratchpad\b3a\t23\msg.txt`:

```
B3a Task 23: the showcase in the real Zenith

The ascent started from the Ascension Altar with a sigil, in English and
German: the arrival's bar and the bound sky's line, his intro card, the
items. In English: each realm, his gem, the blade's elements, his twelve
attacks frozen on their impact, the beam, a constellation, the holes, a
shadow, the realm changes, his death, the return, the throne after; JEI's
summon and sigil pages. The dev-world checks go to the log.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/client/Showcase.java && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t23/msg.txt` (add the files of any fix to the `git add`).

---

### Task 24: The docs: BALANCE "B3a", LANE-GUIDE §3.15, the notes for B3b

**Decisions:** M (docs), E4g (the notes for B3b), A (what B3b removes).

**Files:**
- Modify: `docs/bosses2/BALANCE.md` (CRLF; append to the end of the section "B3a: the Zenith and the knight" that Task 1 opened, which is the end of the file)
- Modify: `docs/bosses2/LANE-GUIDE.md` (CRLF; a new §3.15 after §3.14)

Write what was built. Before writing:
- read `git log --oneline 1120fb8d..HEAD`;
- read the coordinator's answers in the plan's header (the section "The coordinator's answers to the open questions": answers 6, 9, 11 and 20 change this task's text, and the lines below already carry them) and any `task_NN_amend.md`.

Where a line below differs from the code as built, write what was built and say so in the report. The numbers below are those of the plan.

- [ ] **Step 1: Append to BALANCE.md**

Append with Python (read bytes, append the text with `\r\n` line ends, write bytes). The text continues Task 1's numbered list of decisions, then adds four sections:

````markdown
6. A player in the Zenith outside any run (a stale chunk, a command) goes to their respawn point, from the fall rescue as from a login (planner's open question 8).
7. The temporary end has two hooks: `FirstAscendant.finalDamage` turns the blow that reaches 40 % into his death (its dealer's kill, DEATH scene and loot), and `customServerAiStep` ends him the same way when anything else sets his health below the break; `ENDS_AT_BREAK` switches both (open question 10).
8. The Stars realm turns the floor to star glass and darkens the sky. The client reads his synced phase (`CelestialBoss.PHASE`), so there is no payload. `ascendant/StarsSky` holds the rule: `approach` fades the stars and nebulae to 15 % over 40 ticks and back, and `takesTheStars` is true for a living knight in the Stars realm. `client/ZenithSky` steps it each client tick, in the Zenith, while such a knight is within 96 blocks. `SkyRenderer.FallenStarsEffects` scales its stars, nebulae and fog by it (the fog to half). Outside the Zenith nothing changes (coordinator's answer 11, overruling open question 11).
9. The Zenith's refusals come in B2b's order and speak of the ascent, under keys of their own (`zenith.celestialascent.*`, through `RunTerms.textPrefix`): the shared checks up to "already in a run", then the Zenith's own (the Void Sovereign beaten, the tier unlocked, a sigil, the tier's cost), then a free arena, and at the start the template (open questions 12, 13).
10. The constellation chapter's list names The Crown in B3a, because the constellation ships (open question 16).
11. A Zenith run's returns and deliveries use the Trial's login and delivery lines (`trial.celestialascent.returned`, `trial.celestialascent.delivered`) (open question 17).
12. His bar and TRANSITION card read `stage2` to `stage5`, the realm cards `realm.<key>` (decision E2) (open question 18).
13. `OneShotCap.limit` reads the share of `BossReference.BASE_HEALTH` for every row, so his provisional row keeps the 16-after-armor rule; Task 6 checked first that every earlier row's health is `BASE_HEALTH`, so the ten bosses' caps do not move (open question 19, coordinator's answer 19).
14. A participant who dies during his DEATH scene gets nothing at the payout: decision H pays those alive and in the arena then (open question 20).
15. His arena changes happen only on a Zenith throne (`throne()`: the floor under his home is Zenith Stone); summoned anywhere else he fights with his kit and signatures and changes no block (open question 21).
16. The lit gate shows the realm (one lamp per realm phase); the blade's colour shows the element (open question 22).
17. The echoes' look: the GeckoLib minions through the renderer's colour, the Void Wraith through a small `VexModel` subclass (open question 23).
18. The shadow's line ("dodge twice", decision J) shows once a fight, with his first shadow.
19. JEI's summoning blocks come from one list, `BossSummons.summoningBlocks()`; the Zenith Sigil has an info page like the Ascension Seal's.
20. His crown carries four realm gems (`gem_elements_lit`, `gem_ender_lit`, `gem_stars_lit`, `gem_void_lit`) in the realm colours of `Realm`, and only the active realm's gem shows lit. Decision K's list (frost blue, tide teal, storm yellow, magma orange) named the blade's element colours by mistake. The blade's colour shows the current element in the Elements realm. The crown fits his epithet, "Fallen Crown of the Four Realms" (coordinator's answer 6 to open question 6).
21. The showcase's shots come from the real Zenith (Task 23); the coordinator builds the gallery's section B3a from them, outside the plan (decision M15, coordinator's answer 9).

### What B3a built

- **The run refactor (Tasks 2 to 4):**
  - `TrialRun.Kind`, `RunArena`, `ArenaKind`, slots counted per arena kind;
  - `RunTerms` (the rush's and the Zenith's);
  - run links (`TrialRuns.runOf(CelestialBoss)`, `RunLinked`);
  - either altar is a run's altar, and the Trial and the Zenith are arena dimensions;
  - the rush guards.
  
  B2b's 1673 tests passed after each of these tasks.
- **The Zenith (Tasks 5, 7 to 9):**
  - the dimension (as the Trial's: a flat void, a fixed night, the Fallen Stars' sky);
  - the throne template (`tools/make_zenith_arena.py`) and its blocks (Zenith Stone, Seam Stone, Bricks, the realm lamp);
  - the start at the Ascension Altar with a Zenith Sigil;
  - the flow: an arrival of 100 ticks, his intro on the dais, a return of 400 ticks counted on the action bar;
  - his loot through the give/owe path;
  - the bound sky and the fall rescue.
- **The knight (Tasks 6, 10 to 16):**
  - his row in `BOSSES` (provisional) and the temporary end;
  - the base kit with the riposte;
  - the four realms with their arena changes and signatures, the Stars realm's darkened sky (client-side, no payload), and the shadow trail;
  - the echoes;
  - tier III's union and tier IV's longer hazards.
- **His look (Tasks 17 to 19):**
  - the model and its HD texture, with B3b's wings, halo and plates built and hidden;
  - his realm shown as the lit gem;
  - his loops per realm, the scenes and his twelve attack clips;
  - the toolkit's fourth stage, proven byte-identical on the Void Sovereign.
- **Proofs and runs (Tasks 20, 21):** one arena proof per realm on the placed throne, a player answering; five end-to-end runs with his AI on.
- **Texts and JEI (Task 22), and the showcase in the real Zenith (Task 23).**

### His numbers

| What | Value | Where |
|---|---|---|
| Thresholds | 0.85, 0.70, 0.55, 0.40 (the last ends him in B3a) | `FirstAscendant` |
| Realm changes | TRANSITION 70 ticks (30 with scenes off), the card naming the realm | the framework |
| Elemental Blade | an element every 240 ticks: frost (Slowness II, 3 s), tide (knockback), storm (half to the nearest other player within 6, never under 11), magma (a 3 × 3 patch, 6 s, 8 a pulse) | `ELEMENT_TICKS`, `AscendantDamage` |
| Pylon beams | first at 40 ticks, every 160, the two pylons 80 apart; warned 30; 20 a hit; afterglow 40 ticks (tier IV 60), 8 a pulse | `BEAM_*` |
| Constellations | first at 60 ticks, every 300; 6, 7, then 8 stars, 6 + n lines; warned 60, 5 less each time, never under 40; 22 once | `CONSTELLATION_*` |
| The Stars realm's sky | stars and nebulae to 15 % over 40 ticks, the fog to half; back over 40 ticks | `StarsSky`, `client/ZenithSky` |
| Void holes | first at 40 ticks, every 120; four 3 × 3 holes in the ring 23 to 27; warned 40, open 120 (tier IV 180); their edge 6 a pulse | `HOLES_*`, `HOLE_*` |
| Shadow | 40 ticks after the hit, the hit's damage, part of the attack (R2) | `SHADOW_DELAY` |
| Echoes | 2 or 3 a realm, at most 3 alive (tier IV 4), 400 ticks, half health, no loot | `Echoes`, `echoCap()` |
| Fall rescue | below the floor − 12; `min(maxHealth / 5, health − 1)` of `zenith_fall`; never twice within its guard | `FallRescue` |
| Loot | the Spark of the First 1, Void Asters 2 to 3, the book chance; the tier rewards as every boss's | `BossDrops` |
| The Crown | +4 maximum health | `Constellations` |
| Spark of the First EMC | 600 000 000 (the sigil's from its recipe) | the EMC datagen |

### Tests

99 new GameTests, 1673 → 1772:

| Batch | Tests | Task |
|---|---|---|
| `b3a_run_save` | 5 | 2 |
| `b3a_run_start` | 3 | 3 |
| `b3a_run_links` | 5 | 4 |
| `b3a_zenith_world` | 5 | 5 |
| `b3a_skeleton` | 5 | 6 |
| `b3a_start` | 7 | 7 |
| `b3a_flow` | 6 | 8 |
| `b3a_flow_crash` | 1 | 8 (the crash test alone: it aborts every run on the server) |
| `b3a_sky` | 6 | 9 |
| `b3a_kit` | 8 | 10 |
| `b3a_elements` | 6 | 11 |
| `b3a_ender` | 5 | 12 |
| `b3a_stars` | 5 | 13 |
| `b3a_void` | 6 | 14 |
| `b3a_echoes` | 5 | 15 |
| `b3a_tiers` | 4 | 16 |
| `b3a_art` | 4 | 17 to 19 |
| `b3a_proofs` | 5 | 20 |
| `b3a_e2e` | 5 | 21 |
| `b3a_texts` | 3 | 22 |

### Notes for B3b

- **The temporary end:** `FirstAscendant.ENDS_AT_BREAK` and its `finalDamage` and `customServerAiStep` overrides go. `FirstAscendantTests.theBreakEndsTheFight` and `aHealthSetBelowTheBreakEndsHimToo` become the break's tests.
- **The TRANSITION's length is fixed in a private method of `CelestialBoss`** (decision E4g, G2): the break's 140 ticks need a small hook.
- **`FlyingBoss` is a separate base class** (G6): the ascended form flies on a boss that does not extend it.
- **No hitbox growth** (G5): the synced scale and `refreshDimensions` are B3b's. His model already carries the wings, the halo and the plates, hidden (`AscendantLookTests.gemsShowOnlyTheirRealm`).
- **The scene payload has no free field** (G10): his lines need a new payload or codec field and a protocol bump.
- **Stage 5's look:** `lookStages()` is 4 for him (`stageLoop` caps there). B3b raises it to 5 and adds the ascended form's loops and `phase5` to the clip set and the toolkit (`animkit` `contract.py`, `clip.py` `HEAD_FREE`, `validate.py` SPEC), as B3a added the fourth stage.
- **The bound sky ends at stage 5** (`SkyBinding` checks `FirstAscendant.ASCENDED`; `SkyTests` pins it).
- **The Great Rush:**
  - It leaves him out through one filter in `Rush`; `TrialPureTests.rushesAndTheirBosses` pins ten bosses. B3b removes the filter and changes the unlock.
  - It builds the run's arena list (one `RunArena` per stage).
  - The Trial's best times have no version field, so dropping the old Great Rush times once needs a small mechanism.
- **`RageTests`** skips him, because rage below 25 % lies past the temporary end. B3b restores his case.
- **His `BossReference` row is provisional** (a typical hit of 22, a target of 12 000 ticks for the whole fight): B3b's bench measures it with the finale in.
- **An unpaid participant's trophy claim** (coordinator's answer 20): a participant who dies during his DEATH scene gets nothing at the payout (decision H, decision 14 above), but the B2a trophy claim taken at the kill is spent for them. B3b releases the claim of every participant who is not paid, so that it is not spent for nothing.
````

Check the file: `python -c "import pathlib;b=pathlib.Path('docs/bosses2/BALANCE.md').read_bytes();b.decode('utf-8');print('lf only', b.count(b'\n')-b.count(b'\r\n'))"`. Expected: `lf only 0`.

- [ ] **Step 2: LANE-GUIDE §3.15**

Insert with Python (bytes, `\r\n` line ends) right before the `---` line that precedes `## 4. Hard rules`, after §3.14's last paragraph and one empty line:

````markdown
### 3.15 The Zenith and the First Ascendant (B3a: `zenith/`, `ascendant/`)

Spec: `docs/superpowers/specs/2026-12-09-endgame-b3-final-boss-design.md` (B3a parts, §4.5).
Decisions: `docs/superpowers/plans/2026-12-09-endgame-b3a-decisions.md`.
Numbers and the decisions the plan took: `docs/bosses2/BALANCE.md`, "B3a: the Zenith and the knight".

A Zenith Sigil used on the Ascension Altar sends the starter, and everyone within 8 blocks who has beaten the Void Sovereign, to a throne arena of their own in `celestialascent:zenith`. That is a second kind of the Trial's runs. The First Ascendant fights there through four realm phases and, until B3b, dies at 40 % with his full loot. There is no custom payload, and the protocol is unchanged. (The Stars realm's dark sky reads his synced phase.) The GameTest server has no mod dimension, so every Zenith call takes a `ServerLevel`, and the tests place the throne in the test overworld at far origins.

| Call | Meaning |
|---|---|
| `TrialRun.Kind` (`RUSH`, `ZENITH`), `run.arena()`: `RunArena(kind, level, slot, centre)`, `ArenaKind` (`COLOSSEUM`, `ZENITH`) | A run's kind and its one arena; B3b turns that into one arena per stage for the Great Rush. The arena kind holds the template, box, arrival, boss spawn and placement, and `run.level()`, `slot()` and `centre()` read the arena. Saved flat in the run's tag: B2b's `Level`, `Slot` and `Centre`, plus `Arena` and `Kind`. A tag without them is a B2b colosseum rush. **New code reads a run's geometry through `run.arena()`, never through the colosseum's constants** |
| `RunTerms` (`RushTerms`, `zenith/ZenithTerms`), `TrialStart.tryStart(starter, altar, arena, terms, tier, grid, timings)` | What a kind of run asks of its start: its switch, its refusals (texts under `textPrefix()`: `trial.celestialascent.` or `zenith.celestialascent.`), who may go and who is told why not, and the payment, kept for a refund. The B2b signatures delegate with `RushTerms`. The Zenith has no switch: `ascension.trialEnabled` does not gate it |
| `TrialRuns.freeSlot(ArenaKind)`, `runOf(CelestialBoss)`, `runLink(boss)`, `RunLinked` | Slots are counted per arena kind. A boss's run is found by its rush link (`rushRun`) or by its own (`RunLinked.runId`, the knight's: he has no rush flag, so his loot and records stay). **Every place that asks which run a boss belongs to asks `runOf`** |
| `TrialFlow.runAltar(state)`, `Travel.ZENITH`, `Travel.arenaDimension(key)` | Either altar is a run's altar (for the stash and the respawn). The Trial and the Zenith are arena dimensions: no building, a player in no run goes to their respawn point, owed items wait |
| `ZenithArena` (`place`, `island`, `box`, `inside`, `arrival`, `bossSpawn`, `lamp(realm)`, `safeFloor`, the constants), `ZenithBlocks`, `Realm` | The throne arena: a disc of radius 30 with seven islands planned on seams, four realm gates with lamps, the dais and the throne to the north, the pad and the beacon to the south. One template (`structure/zenith/throne.nbt`, written by `tools/make_zenith_arena.py`, whose constants mirror these) is placed fresh at every start on the Trial's grid in the Zenith. The box is radius 40, from the floor − 24 to C + 72 |
| `ZenithStart.start(player, altarPos)`, `AscensionAltarBlock` | The start: the altar used with a sigil in the main hand. Sneak + use cycles his tier (the altar is a B2a summoning block now); any other use opens the station |
| `ascendant/SkyBinding` (`tick`, `bound`, `forget`, `MODIFIER`), `zenith/FallRescue` (`tick`, `GUARD`), `ZenithEvents` | The bound sky: a transient −1 `ADD_MULTIPLIED_TOTAL` on `CREATIVE_FLIGHT`, flight set down, glides stopped, its line at most every 40 ticks; never for creative or spectator players. The fall rescue: below the floor − 12, the player goes to the nearest safe floor and takes `min(max / 5, health − 1)` of `zenith_fall`, never twice within `GUARD`. Mock players never tick: tests call both by hand |
| `CelestialBoss.giveLoot(level, id, player, here, stack)`, `TrialRewards.giveOrOwe` | The loot payout's one hook. By default the loot goes to the feet, as always. The knight in a run hands it through the Trial's give/owe path, only to a participant who is alive and in the arena |
| `CelestialBoss.stagesOf`, `lookStages()`, `stageLoop(base, phase)` | The bar's notches and gems come from a boss's own thresholds. `lookStages()` is how many looks a boss has (3; his is 4), and `stageLoop` names the loop a stage plays (`idle`, `idle_p2`, ...). The defaults are unchanged for the ten |
| `FirstAscendant.ENDS_AT_BREAK`, `finalDamage`, `customServerAiStep` | The temporary end: the blow that reaches 40 % kills him (the DEATH scene and the loot are its dealer's), and a health set below the break does too. B3b removes all three; `theBreakEndsTheFight` and `aHealthSetBelowTheBreakEndsHimToo` pin them |
| `FirstAscendant`'s realms: `realmUp()`, `realmLog()`, `throne()`, `setUpRealm`, `tearDownRealm`, `realmEpoch`, `quiet(bool)` | A realm is set up lazily in `passiveTick` (the first AI tick outside a scene in a realm phase) and torn down at the next stage change: every realm tag expires, its zones go, and `realmEpoch` kills its scheduled beats. Arena changes happen only on a Zenith throne (`throne()`). `quiet` holds his scheduled beats and his echoes, for tests |
| `ascendant/StarsSky` (`DIM`, `FADE_TICKS`, `approach`, `takesTheStars`), `client/ZenithSky` (`factor()`) | The Stars realm darkens the Zenith's sky with no payload: the client reads his synced phase. In the Zenith, with a living knight in the Stars realm within 96 blocks, `ZenithSky` fades the factor to `DIM` (0.15) over `FADE_TICKS` (40) client ticks and back after. `SkyRenderer.FallenStarsEffects` scales its stars, nebulae and fog by it. Outside the Zenith the factor is 1. `StarsRealmTests.starGlassMadeAndRestored` pins the rule |
| Test hooks: `forceElement`, `beam`, `constellation`, `openHoles`, `lastConstellation`, `rods(i)` | Each realm's signature on demand, for the tests and the showcase |
| `AscendantDamage`, `boss/DotGate` | Every damage number of his in one table, checked against R1–R3 by a pure test. One damage-over-time clock per boss; the Void Sovereign uses it now too |
| `boss/EchoCapable`, `Echoes.of`, `Echoes.vanish`, `client/EchoLook` | The existing minions as echoes: a synced tint, a lifetime, half health, no loot, drawn translucent and tinted. **A minion that serves as an echo implements `EchoCapable`**; every `BossMinion` and the Void Wraith do |
| The tests' helpers | `TrialTestKit.zenithArena(h, k)`, `zenithRun`, `ascensionAltar`. `ZenithTestKit.worthy`, `start`, `throneRun` (his AI off), `liveThroneRun` (his AI on, his moves cooled, the players healed), `knight`, `defeat`. `AscendantKitTests.knight` (any floor), `knightOnThrone` (a placed throne), `victim`, `target`, `near`. `ArenaProofTests.lit` |

The rules he fights by in the Zenith:
- His home is C. He spawns on the dais and rises from the throne.
- His realm edits reach the floor's disc. Only the Zenith floor's own blocks change, and the lamps are lit as edits of their own.
- No player but a creative one builds in the Zenith. Blocks he raises (the pylons' end rods) break as in any fight.
- B1's group health counts the players in the arena.
- Every realm's mechanic is proven on the placed throne by `ArenaProofTests` (`b3a_proofs`), and a whole ascent by `ZenithRunTests` (`b3a_e2e`).
````

Check the file: `python -c "import pathlib;b=pathlib.Path('docs/bosses2/LANE-GUIDE.md').read_bytes();b.decode('utf-8');print('lf only', b.count(b'\n')-b.count(b'\r\n'));print(b.count(b'### 3.15'))"`. Expected: `lf only 0` and `1`.

- [ ] **Step 3: The tree**

Run: `git status --short`
Expected: ` M docs/bosses2/BALANCE.md` and ` M docs/bosses2/LANE-GUIDE.md`, nothing else.

There is no test run and no mutation check: the task changes no code, and the suite count stays 1772.

- [ ] **Step 4: Encodings check** (header).

- [ ] **Step 5: Commit**

Message file `...\scratchpad\b3a\t24\msg.txt`:

```
B3a Task 24: BALANCE B3a, LANE-GUIDE 3.15, the notes for B3b

The decisions the plan took, what B3a built, his numbers and tests in
BALANCE's B3a section, with the notes B3b needs (decision E4g); the Zenith
and the knight's calls in the lane guide's new 3.15.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add docs/bosses2/BALANCE.md docs/bosses2/LANE-GUIDE.md && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t24/msg.txt`

---

### Task 25: The closing: three suite runs, runData, encodings, preview12

**Decisions:** M (closing).

**Files:**
- Modify: `docs/bosses2/BALANCE.md` (CRLF; the section "Runs" at the end)
- Build: `build/libs/celestialascent-2.0.0-preview12.jar`, copied to `C:\modwork\ca_feature\preview\` (not committed)

- [ ] **Step 1: The full suite, three times in a row**

Run, one after the other (a fresh log each):

```bash
for i in 1 2 3; do
  ./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t25/suite$i.log 2>&1
  grep -n "required tests passed\|tests failed\|BUILD SUCCESSFUL in\|BUILD FAILED" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t25/suite$i.log
done
```

Expected: `All 1772 required tests passed :)` three times, and one `BUILD SUCCESSFUL in <time>` for each run.

If a run fails, read its first failure:
- A known flake (`trackinglaserruns`, `afailedtestcleansupafteritself`): note it and run that round again. The three passing runs must still come in a row.
- Anything else: stop and report BLOCKED with the failure.

- [ ] **Step 2: runData**

Run: `./gradlew runData && git status --short`
Expected: an empty tree.

- [ ] **Step 3: Encodings over all of B3a**

Run:

```bash
python - <<'PY'
import pathlib, subprocess
names = subprocess.run(["git", "diff", "--name-only", "1120fb8d", "HEAD"], capture_output=True, text=True, check=True).stdout.split()
bad, n = [], 0
for name in names:
    p = pathlib.Path(name)
    if not p.is_file() or p.suffix in {".png", ".nbt", ".jar"}:
        continue
    n += 1
    b = p.read_bytes()
    try:
        s = b.decode("utf-8", errors="strict")
    except UnicodeDecodeError as e:
        bad.append(f"{name}: {e}")
        continue
    if b.startswith(b"\xef\xbb\xbf"): bad.append(f"{name}: a byte order mark")
    if "\ufffd" in s: bad.append(f"{name}: U+FFFD")
    crlf = b.count(b"\r\n"); lf = b.count(b"\n") - crlf
    if crlf and lf: bad.append(f"{name}: mixed line endings ({crlf} CRLF, {lf} LF)")
    blob = subprocess.run(["git", "show", f"HEAD:{name}"], capture_output=True, check=True).stdout
    if b"\r" in blob: bad.append(f"{name}: a CR in the committed blob")
print(f"{n} text files checked")
print("\n".join(bad) or "all strict UTF-8, no BOM, no U+FFFD, no mixed endings, no CR in a blob")
PY
```

Expected: `all strict UTF-8, no BOM, no U+FFFD, no mixed endings, no CR in a blob`. B2b's closing checked the same. Git converts the line endings at commit (B2b's BALANCE.md is CRLF in the working copy and has no CR in its blob), so a CRLF working copy still leaves no CR in its blob.

- [ ] **Step 4: The preview jar**

Run: `./gradlew jar -Pmod_version=2.0.0-preview12 && ls -la build/libs/`
Expected: `build/libs/celestialascent-2.0.0-preview12.jar`. Then:

```bash
python - <<'PY'
import zipfile
z = zipfile.ZipFile("build/libs/celestialascent-2.0.0-preview12.jar")
toml = z.read("META-INF/neoforge.mods.toml").decode("utf-8")
line = [l for l in toml.splitlines() if l.strip().startswith("version")]
print(line)
assert any('"2.0.0-preview12"' in l for l in line), "the jar's mods.toml does not say 2.0.0-preview12"
print("ok: 2.0.0-preview12")
PY
cp build/libs/celestialascent-2.0.0-preview12.jar /c/modwork/ca_feature/preview/
ls -la /c/modwork/ca_feature/preview/ | grep preview12
```

Expected: `ok: 2.0.0-preview12`, and the jar in `C:\modwork\ca_feature\preview\`. `gradle.properties` is unchanged: `git status --short` stays empty.

- [ ] **Step 5: The runs in BALANCE.md**

Append (Python, bytes, `\r\n` line ends) to the end of `docs/bosses2/BALANCE.md`, filled with what Steps 1 to 4 measured:

````markdown
### Runs

- **The full suite:** three times in a row, "All 1772 required tests passed" each time (1673 and the 99 new tests), in <run 1>, <run 2> and <run 3> minutes.
- **runData** left the tree clean.
- **Encodings:** every text file B3a changed (<n> files) decodes as strict UTF-8, with no byte order mark and no U+FFFD. No working copy mixes line endings, and no committed blob has a CR.
- **The preview jar:** `./gradlew jar -Pmod_version=2.0.0-preview12` built `build/libs/celestialascent-2.0.0-preview12.jar` (its `neoforge.mods.toml` says version 2.0.0-preview12), copied to `C:\modwork\ca_feature\preview\` (`gradle.properties` unchanged).
````

Fill in the placeholders:
- `<run k>` is run k's `BUILD SUCCESSFUL in` time in minutes, with one decimal (`8m 48s` → `8.8`).
- `<n>` is the count Step 3 printed.

If a flake made you run a round again, add one line after the first, naming the test and its message, as B2b's section did.

- [ ] **Step 6: Commit**

Run `git status --short`. Expected: ` M docs/bosses2/BALANCE.md` only. Run the encodings check (header).

Message file `...\scratchpad\b3a\t25\msg.txt`:

```
B3a Task 25: closing runs and preview12

The full suite three times in a row at 1772, runData clean, every file
B3a changed strict UTF-8, the preview jar 2.0.0-preview12 built and
copied to the preview folder.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add docs/bosses2/BALANCE.md && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3a/t25/msg.txt`, then `git log --oneline 1120fb8d..HEAD | wc -l`. Expected: 25 commits, one per task, plus any correction commits. Name the correction commits in the report.

There is no mutation check: the task changes no code.

---

---

## Self-review (the planner's, against the spec and the decisions)

This section is for the reviewer of the plan, not a task. Implementers skip it.

### Spec coverage (B3a's parts of §1–§4)

| Spec | What | Task(s) |
|---|---|---|
| §1.1 | The Zenith Sigil: item, texture, shaped recipe, one used per attempt, tier costs on top, creative free | 6 (item, recipe, texture), 7 (paid at the start, creative free), 22 (recipe and JEI checked) |
| §1.2 | The start at the Ascension Altar: sigil in hand, sneak cycles the tier (a B2a summoning block, saved), who goes (8 blocks, Void Sovereign beaten), refusals take nothing | 7 (`ZenithStartTests`), 3 (start through `RunTerms`) |
| §1.3 | The dimension (starry night, void, no clouds) | 5 |
| §1.3 | The arena: slots 2048 apart, one template, throne on the dais, four gates with lamps, pad and beacon, seven islands on 3-wide seams | 2 (`ArenaKind.ZENITH`, the slots), 5 (`ZenithArena`, `throne.nbt`, `templateMatchesTheGeometry`) |
| §1.3 | No building, except blocks he raised | 4 (`TrialEvents.buildingRefused` in every arena dimension), 5 (his blocks never broken by players) |
| §1.3 | Arrival on the pad, he rises after 5 s (intro 120, veterans 40) | 8 (`arrivalThenTheKnightOnTheDais`) |
| §1.3 | Fall rescue: more than 12 below, the nearest safe floor, a fifth of max health, never kills | 9 (`SkyTests`) |
| §1.4 | Death keeps everything, respawn at the Ascension Altar; all fallen = lost; refunds only for technical ends; the beacon's two clicks; logout, login, stop, crash | 4 (run altar, beacon, events in both arena dimensions), 8 (`ZenithFlowTests`), 21 (`deathKeepsEverythingAndRespawnsAtTheAltar`, `everyoneDeadLosesTheFight`, `aStopMidRealmRestoresTheThroneAndRefunds`, `logoutAndLoginInside`) |
| §1.5 | Death scene 140 with his constellation, loot per participant, the return 20 s later with a countdown, owed items outside, progress recorded | 6 (scene, constellation, drops row), 8 (`giveLoot` hook, `winHandsTheLootOnceAndReturns`), 21 (`aWholeAscentToTheBreak`). The loot goes into the inventory and is owed if full (decision H overrides "at their feet") |
| §2.1 | The framework's rules; phase thresholds 85/70/55/40; realm TRANSITIONs of 70 (30 with `cinematicScenes` off) with a card; restore, make, echoes; moves replace each other | 6 (thresholds, scenes, the `stage2`–`stage5` and realm cards), 10 (base kit), 11–14 (per realm: the moves replace each other, the edits restore and make), 15 (echoes arrive) |
| §2.1 | The temporary end at 40 % (no break, no phase 5 in B3a) | 6 (`ENDS_AT_BREAK`, pinned by a test that names B3b) |
| §2.2 | Base kit and riposte | 10 |
| §2.2 | Elements: blades, storm jump | 11, 20 (`spreadingBeatsTheStormBlade`) |
| §2.2 | Ender: pylons and pillars, rods | 12, 20 (`breakingBothRodsSilencesAPylon`) |
| §2.2 | Stars: star glass, the darkened sky (client-side from the synced phase, no payload: `StarsSky`, `client/ZenithSky`; coordinator's answer 11), constellations with gaps | 13 (the sky's rule in `starGlassMadeAndRestored`), 20 (`theGapsOfAConstellationAreSafe`) |
| §2.2 | Void: holes, the shadow 40 ticks later | 14, 20 (`theShadowHitsTheStillAndMissesTheMoving`), 22 (the shadow's hint) |
| §2.2 | Echoes per realm | 15 |
| §2.3, §2.4, §2.6 | The armour break, the ascended form, his lines | B3b (decision A). Notes in Task 24 |
| §2.5 | The bound sky: creative flight off through a transient modifier, gliding stopped, ender pearls and blinks still allowed, the message, released on every way out | 9 (`SkyBinding`, `SkyTests`), 21 (released at the end of a live run) |
| §3.1 | Health and length (provisional) | 6 (`BossReference` row); the bench that measures them is B3b's (open question 14) |
| §3.2 | Damage R1–R3 with m = 22 | 10 (`AscendantDamage`, `everyNumberKeepsR1R2R3`), 11–14 (each realm's numbers come from the table) |
| §3.3 | Difficulty (B1) | 6 (joins `BOSSES`, the B1 rules apply) |
| §3.4 | Ascension tiers (B2a): the sigil plus the tier costs; tier III's union; tier IV | 7 (payment), 16 (`AscendantTierTests`) |
| §3.5 | Loot per participant | 6 (drops row), 8 (handed once) |
| §3.6 | The Great Rush: he is not in B2b's rush | 6 (the Great Rush filter); the last act is B3b |
| §3.7 | Codex and JEI | 6 (the constellation line, open question 16), 22 (JEI's summoning catalyst and the sigil's info page). The Codex chapter is B3b |
| §4.1 | Packages `ascendant`, `zenith` | 2–6 |
| §4.2 | The Trial's runs, extended | 2, 3, 4, 8 |
| §4.3 | Model and animations | 17, 18, 19 |
| §4.4 | Tests: framework, arena proofs, end-to-end | every test task; 20, 21; the showcase 23 |
| §4.5 | B3a's build part, preview 12 | the whole plan; 25 builds `2.0.0-preview12` |

### Decision coverage (A–M)

| Decision | Task(s) |
|---|---|
| A (scope, the temporary end) | 6 (`ENDS_AT_BREAK`), 24 (what B3a built, the notes for B3b) |
| B (the dimension) | 4 (`Travel.arenaDimension`), 5 (dimension, type, biome) |
| C (one template, `throne.nbt`) | 2 (`ArenaKind`), 5 (template, geometry test) |
| D1–D2 (`TrialRun.Kind`, `RunArena`, saved flat) | 2 |
| D3 (timings: arrival 100, give-up 100, returning 400) | 7 (`TrialTimings.ZENITH`) |
| D4 (the flow of a ZENITH run) | 8 |
| D5 (shared and unchanged: stash, respawn, logout, stop, crash) | 4, 8, 21 |
| D6 (`trialEnabled` does not gate the Zenith) | 3 (`RunTerms`, no switch for the Zenith), 7 |
| D7 (never break B2b) | Phase B (Tasks 2–4) comes first; every task runs the full suite with its count |
| E1, E2 (identity, phases) | 6 |
| E3 (moves replace each other) | 10–14 |
| E4 (tier III union) | 16 |
| E4b (skipped stages) | 14 (realm to realm), 20 (`aSkippedRealmLeavesNothingBehind`) |
| E4c (looks beyond stage 3, one texture, gems by visibility) | 17, 18 (`lookStages`, `stageLoop`), 19 |
| E4d (accent `0xF2D58A`, `Map.ofEntries`) | 6 |
| E4e (one damage-over-time clock) | 10 (`DotGate`, the Void Sovereign moved onto it) |
| E4f (helpers that are not `BossMinion`s) | 12, 15 (`OneShotCap`); open question 27 |
| E4g (notes for B3b) | 24 |
| E4h (three-stage assumptions: bar, minions, toolkit, `AttackSurvey`) | 6 (bar notches), 10 (`AttackSurvey` over every stage), 15 (his echoes outside the minion counts), 17 (toolkit's fourth stage, byte-identical for the ten) |
| E5 (damage) | 10 (table and test), 14 (shadow within R2) |
| E6 (riposte) | 10 |
| E7 (signature mechanics on their own clocks) | 11–14, 20 |
| E8 (arena changes through `ArenaEdits`) | 11–14, 20, 21 (the throne restored after a stop) |
| E9 (`runId` on `FirstAscendant`) | 4 (`RunLinked`), 6 |
| E10 (echoes) | 15 |
| E11 (size and the hidden bones) | 17 |
| E12 (B1 and B2a) | 6, 16 |
| F (joining `BOSSES`) | 6 |
| G (bound sky, fall rescue) | 9 |
| H (loot and victory in a ZENITH run) | 8, 21 |
| I (the start at the Ascension Altar) | 7 |
| J (texts) | 4, 6–15 (each task its own keys), 22 (both languages checked, the shadow's hint) |
| K (model and animations) | 17, 18, 19 (art), 23 (seen in the showcase); K's gem colours corrected by the coordinator's answer 6 (realm colours in the crown: Task 24, decision 20) |
| L (tests, batches `b3a_*`, far-origin grid) | the grid table in the header; every test task; 20; 21 |
| M (order, closing, rules) | the task order (refactor, world, skeleton, flow, kit, realms, echoes, tiers, art, proofs, texts, showcase, docs); 25 |

### Placeholder scan

`grep -n -i "TBD\|TODO\|implement later\|fill in details\|similar to Task\|appropriate error handling\|handle edge cases"` over the parts finds nothing. Every commit step names its message file `...\scratchpad\b3a\tNN\msg.txt` and its exact message. The only deliberate blanks are in Task 25's "### Runs" lines (`<run 1>`, `<run 2>`, `<run 3>`, `<n>`): they are measured values, and the step says how to read each one from the logs.

Step kinds per task, checked with a script over the plan: every task from 2 to 22 has a failing test, a run that fails, the implementation, a run that passes, a mutation check (each one able to fail after the plan's review: Task 21's third mutation now deletes `arena().restoreForGood()` in `CelestialBoss.remove`), the full suite with its count, runData with `git status --short`, the encodings check and a commit with its exact message. Task 23 adds no test: it compiles, runs the suite (1772), takes the shots under the lock and checks each one against a table, then runData, the tree, the encodings and a commit. Tasks 1 and 24 change only `docs/bosses2/`: they have no failing test, no mutation and no suite run (each says so); Task 1 checks its anchors with a script, Task 24 checks the tree. Task 25 runs the suite three times, runData, the encodings over every file B3a changed, and the jar.

### Names used across tasks

| Name | Defined in | Used in |
|---|---|---|
| `ArenaKind`, `RunArena`, `TrialRun.Kind` | 2 | 3, 4, 5, 7, 24 |
| `RunTerms`, `RushTerms` | 3 | 7 (`RunTerms`), 24 |
| `ZenithTerms` | 7 (named ahead in 3's javadoc) | 7, 24 |
| `RunLinked`, `Travel.arenaDimension` | 4 | 4 (flow, events), 6 (`FirstAscendant` is run-linked), 24 |
| `TrialRuns.runOf` | B2b (unchanged) | 3, 4, 7, 9, 24 |
| `ZenithArena` (`place`, `arrival`, `bossSpawn`, `lamp`, `safeFloor`) | 2 (geometry), 5 (placement) | 7, 9, 11–14, 20 |
| `FirstAscendant.ENDS_AT_BREAK` | 6 | 10, 24 |
| `ZenithStart.start` | 7 | 23, 24 |
| `CelestialBoss.giveLoot` (hook), `TrialRewards.giveOrOwe` | 8 | 21, 24 |
| `SkyBinding.tick`, `FallRescue.tick` | 9 | 21 (`SkyBinding.tick`) |
| `AscendantDamage`, `DotGate` | 10 | 11–14 (`AscendantDamage`), 24 |
| `EchoCapable`, `EchoLook` | 15 | 15 (renderers, `VoidWraith`), 24 |
| `CelestialBoss.lookStages`, `stageLoop` | 18 | 19, 24 |
| `FirstAscendant.lastConstellation()` | 20 | 20, 24 |
| `ZenithTestKit.liveThroneRun` | 21 | 21, 24 |
| `BossSummons.summoningBlocks()` | 22 | 22 (JEI plugin) |
| `FirstAscendant.shadowHinted`, `hint.void_shadow` | 22 | 22 |
| `StarsSky`, `ZenithSky`, `FirstAscendant.STARS` | 13 (coordinator's answer 11) | 13 (`SkyRenderer`), 23 (log check), 24 |
| `TrialTestKit.untilTheyTick(level, chunks)` | 3 | 3 (`held`), 5 (`zenithArena`) |
| `TrialTestKit.K_*` grid ids 33–39, 64, 69, 81–104 | the task of each test (header table) | that test only; no id is used twice |

Each name is spelled the same in every task that uses it (checked with grep over the parts). Task 24's tables name them for B3b.

### Counts

1673 at the base (B2b) → 1678 (2) → 1681 (3) → 1686 (4) → 1691 (5) → 1696 (6) → 1703 (7) → 1710 (8) → 1716 (9) → 1724 (10) → 1730 (11) → 1735 (12) → 1740 (13) → 1746 (14) → 1751 (15) → 1755 (16) → 1757 (17) → 1758 (18) → 1759 (19) → 1764 (20) → 1769 (21) → 1772 (22); 23–25 add none. 99 new GameTests in 20 `b3a_*` batches (`b3a_flow_crash` holds Task 8's crash test alone).
